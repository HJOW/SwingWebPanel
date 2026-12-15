package org.duckdns.hjow.swingwebpanel.media.speech;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;

/**
 * Synthesizes American English with periodic and noise excitation passed through parallel formant resonators.
 * <p>주기 신호와 잡음을 병렬 포먼트 공진기에 통과시켜 미국 영어를 합성한다.
 */
public final class EnglishSpeech implements PcmSource {
    /** Output sample rate in frames per second. / 초당 출력 프레임 수. */
    public static final int SAMPLE_RATE = 22050;
    /** One UTF-16 word, number, or punctuation token. / UTF-16의 단어, 숫자 또는 문장 부호 토큰 하나. */
    private static final Pattern TOKENS = Pattern.compile("[A-Za-z0-9'\u2019]+|[.,;:!?]");
    /** Amplitudes before placing the resonators on their respective frequency bands. / 각 대역에 공진기를 배치하기 전의 진폭. */
    private static final double[] AMPLITUDES = {.76, .46, .32};
    /** Bandwidths in Hz of the three resonators. / 공진기 세 개의 대역폭(Hz). */
    private static final double[] BANDWIDTHS = {85, 120, 200};

    /** Planned samples in order of production. / 생성 순서에 따라 저장한 음소 구간. */
    private final List<Segment> segments = new ArrayList<Segment>();
    /** Word boundaries in the utterance, ordered by their PCM frame. / PCM 프레임 순서대로 저장한 발화의 단어 경계. */
    private final List<Boundary> boundaries = new ArrayList<Boundary>();
    /** Per-band feedback and filter state. / 대역별 피드백과 필터 상태. */
    private final Resonator[] bands = {new Resonator(BANDWIDTHS[0]), new Resonator(BANDWIDTHS[1]), new Resonator(BANDWIDTHS[2])};
    /** Fundamental frequency before stress and sentence contour. / 강세와 문장 억양을 적용하기 전 기본 주파수. */
    private final double pitch;
    /** Output gain without changing the phone timbre. / 음소의 음색을 바꾸지 않고 적용하는 출력 이득. */
    private final double volume;
    /** Number of frames defined by the segment plan. / 음소 계획이 정의하는 전체 프레임 수. */
    private long frames;
    /** Current segment index. / 현재 구간의 인덱스. */
    private int segment;
    /** Frame position relative to the current segment. / 현재 구간 안에서의 프레임 위치. */
    private int offset;
    /** Frame position relative to the whole utterance. / 발화 전체에서의 현재 프레임 위치. */
    private long position;
    /** Fractional glottal excitation phase. / 성문 여기의 소수 위상. */
    private double phase;
    /** Deterministic noise state, local to each utterance. / 발화마다 독립적인 결정적 잡음 상태. */
    private int random = 0x5da93f71;
    /** Whether the caller has released the source. / 호출자가 소스를 해제했는지 여부. */
    private boolean closed;

    /** Compiles text and prosody into an on-demand mono PCM source. / 텍스트와 운율을 요청에 따라 생성하는 모노 PCM 소스로 구성한다. */
    public EnglishSpeech(String text, double rate, double pitch, double volume) {
        double scale = 1 / clamp(rate, .1, 10);
        this.pitch = 120 * (.5 + .5 * clamp(pitch, 0, 2));
        this.volume = clamp(volume, 0, 1);
        Matcher tokens = TOKENS.matcher(text);
        while (tokens.find()) { // 단어와 문장 부호를 발화 구간으로 변환한다.
            String word = tokens.group();
            char head = word.charAt(0);
            if (".,;:!?".indexOf(head) >= 0) {
                add(null, 0, "!?.".indexOf(head) >= 0 ? 185 : 93, scale);
            } else {
                String[] phones = EnglishPronunciation.phones(word);
                if (phones.length != 0) {
                    boundaries.add(new Boundary(tokens.start(), tokens.end() - tokens.start(), frames));
                    for (String name : phones) { // ARPABET 모음의 강세 숫자를 음소 이름에서 분리한다.
                        char last = name.charAt(name.length() - 1);
                        int stress = last >= '0' && last <= '2' ? 1 + last - '0' : 0;
                        SpeechPhone phone = SpeechPhone.valueOf(stress == 0 ? name : name.substring(0, name.length() - 1));
                        add(phone, stress, phone.milliseconds, scale);
                    }
                    add(null, 0, 30, scale);
                }
            }
        }
    }

    /** Returns a read-only view of the UTF-16 boundaries in display text. / 원래 텍스트의 UTF-16 단어 경계를 읽기 전용 뷰로 반환한다. */
    public List<Boundary> getBoundaries() {
        return Collections.unmodifiableList(boundaries);
    }

    /** Returns the mono PCM sample rate. / 모노 PCM 표본율을 반환한다. */
    public int getSampleRate() {
        return SAMPLE_RATE;
    }

    /** Returns one for mono PCM. / 모노 PCM의 채널 수인 1을 반환한다. */
    public int getChannels() {
        return 1;
    }

    /** Returns the exact number of planned PCM frames. / 계획한 PCM 프레임의 정확한 수를 반환한다. */
    public long getFrameCount() {
        return frames;
    }

    /** Generates whole 16-bit PCM frames on demand. / 요청에 따라 16비트 PCM 프레임을 생성한다. */
    public int read(byte[] target, int start, int length) throws MediaException {
        if (closed) {
            throw new MediaException(MediaException.Kind.ACCESS_FAILED, "speech source closed");
        }
        if (position == frames) {
            return -1;
        }
        int count = (int) Math.min(length / 2, frames - position);
        for (int i = 0; i < count; i++) { // 현재 음소의 PCM 프레임을 리틀 엔디언으로 출력한다.
            Segment current = segments.get(segment);
            double value = current.phone == null ? 0 : wave(current);
            int sample = (int) Math.round(28000 * clamp(value * volume, -1, 1));
            target[start + 2 * i] = (byte) sample;
            target[start + 2 * i + 1] = (byte) (sample >> 8);
            if (++offset == current.frames) {
                offset = 0;
                segment++;
            }
            position++;
        }
        return count * 2;
    }

    /** Reports the sequential nature of speech synthesis. / 음성 PCM을 순차 생성함을 반환한다. */
    public boolean isSeekable() {
        return false;
    }

    /** Rejects seeking on the stateful synthesis source. / 상태를 가지는 음성 소스에서 위치 탐색을 거부한다. */
    public void seekToFrame(long frame) throws MediaException {
        throw new MediaException(MediaException.Kind.ACCESS_FAILED, "speech source is sequential");
    }

    /** Releases dependent state and prevents further reading. / 이후 읽기를 막고 내부 상태를 해제한다. */
    public void close() {
        closed = true;
        segments.clear();
    }

    /** Appends one phone or silence at a scaled duration. / 길이를 조절한 음소 또는 무음 구간을 추가한다. */
    private void add(SpeechPhone phone, int stress, int milliseconds, double scale) {
        double stretch = stress == 2 ? 1.18 : stress == 1 ? .83 : 1;
        int count = Math.max(1, (int) Math.round(SAMPLE_RATE * milliseconds * scale * stretch / 1000));
        segments.add(new Segment(phone, stress, count));
        frames += count;
    }

    /** Excites the current phone's resonators for one sample. / 현재 음소의 공진기에 표본 하나의 여기를 공급한다. */
    private double wave(Segment current) {
        SpeechPhone phone = current.phone;
        double progression = (double) offset / current.frames;
        if ((offset & 31) == 0) { // 음소 경로의 포먼트를 일정한 간격으로 갱신한다.
            for (int i = 0; i < bands.length; i++) { // 세 포먼트의 목표 주파수를 보간한다.
                double source = phone == SpeechPhone.AH && current.stress == 1 && i == 0 ? 470 : phone.start[i];
                double target = phone == SpeechPhone.AH && current.stress == 1 && i == 0 ? 470 : phone.end[i];
                bands[i].frequency(source + (target - source) * progression);
            }
        }
        double f0 = pitch * (1.02 + (current.stress == 2 ? .15 : 0) - .18 * position / Math.max(1, frames));
        double previous = phase;
        phase += f0 / SAMPLE_RATE;
        if (phase >= 1) {
            phase -= 1;
        }
        double periodic = phone.voice * (phase < previous ? 1 : -.02);
        random ^= random << 13;
        random ^= random >>> 17;
        random ^= random << 5;
        double noise = phone.noise * (random / 2147483648.0);
        if (phone.hasBurst()) { // 폐쇄 뒤에 짧은 난류를 통과시킨다.
            noise *= progression < .55 ? 0 : (1.55 - progression);
            periodic *= progression < .45 ? .55 : 1;
        }
        double vowel = bands[0].sample(periodic + .11 * noise) * AMPLITUDES[0]
                + bands[1].sample(.73 * periodic + .32 * noise) * AMPLITUDES[1]
                + bands[2].sample(.55 * periodic + .63 * noise) * AMPLITUDES[2];
        double ramp = Math.max(1, Math.min(SAMPLE_RATE * .009, current.frames * .24));
        double envelope = Math.min(1, Math.min(offset / ramp, (current.frames - 1 - offset) / ramp));
        return Math.tanh((vowel * 3 + .04 * noise) * envelope);
    }

    /** Limits a prosody or sample value, with a safe result for NaN. / 운율 또는 표본 값을 제한하고 NaN에 안전한 값을 반환한다. */
    private static double clamp(double value, double min, double max) {
        return Double.isNaN(value) ? min : Math.min(max, Math.max(min, value));
    }

    /** One stateful pole pair for a band of the vocal tract. / 성도의 대역 하나를 나타내는 상태 보유 극점 쌍. */
    private static final class Resonator {
        /** Pole radius for the configured bandwidth. / 설정한 대역폭에 대응하는 극점 반지름. */
        private final double radius;
        /** Positive and negative feedback terms. / 양수와 음수의 피드백 항. */
        private double coefficient;
        /** Distance squared of the poles from the origin. / 원점에서 극점까지 거리의 제곱. */
        private final double radiusSquared;
        /** Most recent output. / 가장 최근 출력. */
        private double one;
        /** Output one more sample back. / 그보다 한 표본 앞의 출력. */
        private double two;

        /** Sets the bandwidth at a fixed sample rate. / 고정 표본율에서 대역폭을 설정한다. */
        Resonator(double bandwidth) {
            radius = Math.exp(-Math.PI * bandwidth / SAMPLE_RATE);
            radiusSquared = radius * radius;
        }

        /** Sets the center frequency independently of bandwidth. / 대역폭과 독립적으로 중심 주파수를 설정한다. */
        void frequency(double hz) {
            coefficient = 2 * radius * Math.cos(2 * Math.PI * hz / SAMPLE_RATE);
        }

        /** Filters one excitation sample and advances the delay state. / 여기 표본 하나를 필터링하고 지연 상태를 한 칸 옮긴다. */
        double sample(double input) {
            double result = input * Math.sqrt(1 - radiusSquared) + coefficient * one - radiusSquared * two;
            two = one;
            one = result;
            return result;
        }
    }

    /** A phone with duration and stress, or an interval of silence. / 길이와 강세를 가진 음소 또는 무음 구간. */
    private static final class Segment {
        /** Segment phone or null for silence. / 구간 음소이며 무음이면 null. */
        final SpeechPhone phone;
        /** Stress code where zero indicates a consonant. / 강세 코드이며 0은 자음을 나타낸다. */
        final int stress;
        /** Segment duration in frames. / 프레임 단위의 구간 길이. */
        final int frames;

        /** Captures one planned interval. / 계획한 구간 하나를 저장한다. */
        Segment(SpeechPhone phone, int stress, int frames) {
            this.phone = phone;
            this.stress = stress;
            this.frames = frames;
        }
    }

    /** Relates an utterance's text offset to the onset of the corresponding sound. / 발화의 텍스트 위치와 해당 소리가 시작하는 시점을 연결한다. */
    public static final class Boundary {
        /** UTF-16 offset in the source text. / 원래 텍스트에서 UTF-16 단위의 위치. */
        public final int index;
        /** Length of the word in UTF-16 code units. / UTF-16 코드 단위의 단어 길이. */
        public final int length;
        /** First PCM frame of the word. / 단어의 첫 PCM 프레임. */
        public final long frame;

        /** Stores a boundary before synthesizing its word. / 단어를 합성하기 전에 해당 경계를 저장한다. */
        Boundary(int index, int length, long frame) {
            this.index = index;
            this.length = length;
            this.frame = frame;
        }
    }
}
