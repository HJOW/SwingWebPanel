package org.duckdns.hjow.swingwebpanel.media.speech;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.media.webaudio.decode.Resampler;

/** Segments captured PCM into isolated commands and scores them on an audio worker. / 오디오 작업 스레드에서 캡처 PCM을 고립 명령어로 분리하고 점수를 계산한다. */
public final class CommandCapture implements Runnable {
    /** Receives audio lifecycle events and recognition outcomes from the capture worker. / 캡처 작업 스레드의 오디오 수명 주기 및 인식 결과를 받는다. */
    public interface Listener {
        /** Checks the current document's microphone grant. / 현재 문서의 마이크 권한을 확인한다. */
        boolean authorized();

        /** Reports one capture lifecycle event. / 캡처 수명 주기 이벤트 하나를 보고한다. */
        void event(String type);

        /** Reports command hypotheses and the utterance times in seconds. / 명령어 후보와 발화 시간(초)을 보고한다. */
        void result(List<KeywordRecognizer.Result> scores, boolean accepted, boolean finished, double start, double end);

        /** Reports a Web Speech error if capture or recognition cannot proceed. / 캡처 또는 인식을 계속할 수 없으면 Web Speech 오류를 보고한다. */
        void error(String code, String message);
    }

    /** Silence duration that separates commands, in 10 ms blocks. / 명령을 나누는 무음 길이(10밀리초 블록 단위). */
    private static final int SILENCE_BLOCKS = 27;
    /** Number of initial quiet blocks before reporting no speech. / 무발화 보고 전 기다리는 초기 무음 블록 수. */
    private static final int NO_SPEECH_BLOCKS = 600;
    /** Maximum number of frames stored as one command. / 명령어 하나로 저장할 수 있는 최대 블록 수. */
    private static final int MAX_COMMAND_BLOCKS = 170;
    /** Capture provider granted by the owning Window. / 소유 Window에서 권한을 받은 캡처 공급자. */
    private final MediaCaptureProvider provider;
    /** Receives callbacks from this worker. / 이 작업 스레드의 콜백을 받는 대상. */
    private final Listener listener;
    /** Continues listening after a result if configured. / 설정하면 결과 뒤에도 계속 수신한다. */
    private final boolean continuous;
    /** Allows one tentative result while each phrase is being recorded. / 발화를 녹음하는 동안 잠정 결과 하나를 허용한다. */
    private final boolean interim;
    /** Thread used for model scoring and blocking device reads. / 모델 계산과 블로킹 장치 읽기를 실행하는 스레드. */
    private final Thread worker;
    /** Input owned and closed by this operation. / 이 작업이 소유하고 닫는 입력. */
    private MediaCaptureProvider.Audio input;
    /** Whether to stop taking in new samples. / 새 표본을 받지 않고 종료하는지 여부. */
    private volatile boolean stopped;
    /** Whether to discard all pending results. / 대기 결과를 모두 버리는지 여부. */
    private volatile boolean aborted;

    /** Records the authorized source, listener and recognition options. / 권한을 확인한 출처, 리스너와 인식 옵션을 저장한다. */
    public CommandCapture(MediaCaptureProvider provider, Listener listener, boolean continuous, boolean interim) {
        this.provider = provider;
        this.listener = listener;
        this.continuous = continuous;
        this.interim = interim;
        worker = new Thread(this, "swingwebpanel-speech-recognition");
        worker.setDaemon(true);
    }

    /** Starts the nonblocking capture operation. / 호출자를 기다리게 하지 않고 캡처 작업을 시작한다. */
    public void start() {
        worker.start();
    }

    /** Stops recording and optionally discards all captured speech. / 녹음을 중지하며 요청하면 캡처한 발화를 버린다. */
    public void stop(boolean discard) {
        if (discard) {
            aborted = true;
        }
        stopped = true;
        closeInput();
    }

    /** Opens an authorized microphone and drives its read/close lifecycle. / 권한을 확인한 마이크를 열고 읽기와 해제 수명 주기를 관리한다. */
    public void run() {
        boolean listening = false;
        try {
            if (stopped) {
                return;
            }
            if (!listener.authorized()) {
                listener.error("not-allowed", "Microphone permission is unavailable");
                return;
            }
            MediaCaptureProvider.Audio opened = provider.openAudio();
            synchronized (this) {
                if (stopped) {
                    if (opened != null) {
                        opened.close();
                    }
                    return;
                }
                input = opened;
            }
            if (opened == null) {
                throw new IOException("No available microphone");
            }
            if (!listener.authorized()) {
                listener.error("not-allowed", "Microphone permission was revoked");
                return;
            }
            AudioFormat format = opened.getFormat();
            int rate = (int) format.getSampleRate();
            if (!AudioFormat.Encoding.PCM_SIGNED.equals(format.getEncoding()) || format.getSampleSizeInBits() != 16
                    || format.getChannels() < 1 || format.getChannels() > 8 || 2 * format.getChannels() != format.getFrameSize()
                    || rate < 8000 || rate > 192000) {
                throw new IOException("Unsupported microphone PCM format");
            }
            listener.event("start");
            listener.event("audiostart");
            listening = true;
            read(opened, format, rate);
        } catch (IOException e) {
            if (!stopped) {
                listener.error("audio-capture", e.getMessage());
            }
        } catch (RuntimeException e) {
            if (!stopped) {
                listener.error("service-not-allowed", e.getMessage());
            }
        } finally {
            closeInput();
            if (listening) {
                listener.event("audioend");
            }
            if (aborted) {
                listener.error("aborted", "Speech recognition aborted");
            }
            listener.event("end");
        }
    }

    /** Closes the owned device exactly once and unblocks any pending read. / 소유한 장치를 한 번 닫아 대기 중인 읽기를 깨운다. */
    private void closeInput() {
        MediaCaptureProvider.Audio current;
        synchronized (this) {
            current = input;
            input = null;
        }
        if (current != null) {
            current.close();
        }
    }

    /** Reads live PCM, normalizes the channel layout and segments a bounded command. / 실시간 PCM을 읽어 채널 배치를 정규화하고 제한된 명령어 범위를 나눈다. */
    private void read(MediaCaptureProvider.Audio source, AudioFormat format, int rate) throws IOException {
        int frames = rate / 100;
        byte[] bytes = new byte[frames * format.getFrameSize()];
        float[] block = new float[frames];
        float[] phrase = new float[frames * (MAX_COMMAND_BLOCKS + 2)];
        float[] previous = new float[frames];
        int length = 0;
        int quiet = 0;
        long blockStart = 0;
        long start = 0;
        int previousLength = 0;
        boolean guessed = false;
        boolean heard = false;
        KeywordFeatures features = new KeywordFeatures();
        KeywordRecognizer recognizer = KeywordRecognizer.installed();
        while (!stopped) { // 발화 길이와 무음 구간으로 고립 명령어 범위를 정한다.
            if (!listener.authorized()) {
                listener.error("not-allowed", "Microphone permission was revoked");
                return;
            }
            int bytesRead;
            try {
                bytesRead = source.read(bytes);
            } catch (IOException e) {
                if (!stopped) {
                    throw e;
                }
                break;
            }
            if (bytesRead < 0) {
                break;
            }
            int count = bytesRead / format.getFrameSize();
            if (count == 0) {
                continue;
            }
            double power = decode(format, bytes, block, count);
            boolean sound = power >= .000065;
            if (sound && length == 0) {
                heard = true;
                start = blockStart;
                System.arraycopy(previous, 0, phrase, 0, previousLength);
                length = previousLength;
                listener.event("soundstart");
                listener.event("speechstart");
            }
            if (sound || length != 0) {
                System.arraycopy(block, 0, phrase, length, count);
                length += count;
                quiet = sound ? 0 : quiet + 1;
                if (!guessed && interim && length > rate * .42 && sound) {
                    guessed = publish(features, recognizer, phrase, length, rate, start, blockStart + count, false);
                }
                if (quiet >= SILENCE_BLOCKS || length >= frames * MAX_COMMAND_BLOCKS) {
                    finishPhrase(features, recognizer, phrase, length, rate, start, blockStart + count);
                    if (!continuous) {
                        return;
                    }
                    length = 0;
                    quiet = 0;
                    guessed = false;
                }
            } else if (++quiet >= NO_SPEECH_BLOCKS) {
                listener.error("no-speech", "No command was heard");
                return;
            }
            blockStart += count;
            System.arraycopy(block, 0, previous, 0, count);
            previousLength = count;
        }
        if (!aborted && length > 0) {
            finishPhrase(features, recognizer, phrase, length, rate, start, blockStart);
        } else if (!aborted && !stopped && !heard) {
            listener.error("no-speech", "No audio samples were captured");
        }
    }

    /** Converts one block of signed PCM to mono and returns its mean squared amplitude. / 부호 있는 PCM 한 블록을 모노로 변환하고 평균 제곱 진폭을 반환한다. */
    private static double decode(AudioFormat format, byte[] bytes, float[] mono, int count) {
        double power = 0;
        int channels = format.getChannels();
        boolean bigEndian = format.isBigEndian();
        int index = 0;
        for (int frame = 0; frame < count; frame++) { // 프레임마다 같은 시점인 채널 값을 평균한다.
            int sum = 0;
            for (int channel = 0; channel < channels; channel++) {
                int hi = bytes[index + (bigEndian ? 0 : 1)];
                int lo = bytes[index + (bigEndian ? 1 : 0)] & 255;
                sum += (short) (hi << 8 | lo);
                index += 2;
            }
            float sample = sum / (32768f * channels);
            mono[frame] = sample;
            power += sample * sample;
        }
        return power / count;
    }

    /** Sends end-of-speech events and final hypotheses in that order. / 발화 종료 이벤트와 최종 후보를 그 순서로 보낸다. */
    private void finishPhrase(KeywordFeatures features, KeywordRecognizer recognizer, float[] phrase, int length, int rate, long start, long end) {
        listener.event("speechend");
        listener.event("soundend");
        publish(features, recognizer, phrase, length, rate, start, end, true);
    }

    /** Resamples to the model rate, then ranks and filters the command hypotheses. / 모델 표본율에 맞춰 다시 샘플링한 뒤 명령어 후보에 순위와 필터를 적용한다. */
    private boolean publish(KeywordFeatures extractor, KeywordRecognizer model, float[] phrase, int length, int rate, long start, long end,
            boolean finished) {
        float[] pcm = Arrays.copyOf(phrase, length);
        if (rate != KeywordFeatures.SAMPLE_RATE) {
            pcm = Resampler.resample(pcm, rate, KeywordFeatures.SAMPLE_RATE);
        }
        short[] input = new short[pcm.length];
        for (int i = 0; i < pcm.length; i++) { // 모노 실수 표본을 모델의 16비트 PCM으로 제한한다.
            input[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(32768f * pcm[i])));
        }
        List<KeywordRecognizer.Result> candidates = model.rank(extractor.extract(input));
        boolean accepted = model.accepts(candidates);
        if (!aborted && (finished || accepted)) {
            listener.result(candidates, accepted, finished, (double) start / rate, (double) end / rate);
        }
        return accepted;
    }
}
