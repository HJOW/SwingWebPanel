package org.duckdns.hjow.swingwebpanel.media.audio.vorbis;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/** Encodes PCM as a fixed-block, independently coded mono or stereo Vorbis I stream. / PCM을 고정 블록 및 독립 채널 Vorbis I 스트림으로 인코딩한다. */
public final class VorbisPcmEncoder {
    /** Transform block exponent signalled by both Vorbis block sizes. / Vorbis의 두 블록 크기에 쓰는 변환 블록 지수. */
    private static final int BLOCK_EXPONENT = 9;
    /** Number of time-domain samples in each transform. / 변환 하나의 시간 영역 표본 수. */
    private static final int BLOCK = 1 << BLOCK_EXPONENT;
    /** Newly consumed frames per packet after initialization of the overlap. / 겹침 초기화 후 패킷마다 소비하는 새 프레임 수. */
    public static final int HOP = BLOCK / 2;
    /** Residue partition size measured in coefficients. / 계수 단위 잔차 파티션 크기. */
    private static final int PARTITION = 16;
    /** Bit length of one scalar spectrum coefficient. / 스펙트럼 스칼라 계수 하나의 비트 길이. */
    private static final int COEFFICIENT_BITS = 10;
    /** Quantized coefficient index that reconstructs a zero value. / 0으로 복원하는 양자화 계수 번호. */
    private static final int ZERO = 1 << (COEFFICIENT_BITS - 1);
    /** Vorbis packet magic following the packet type. / 패킷 유형 뒤에 들어가는 Vorbis 서명. */
    private static final byte[] MAGIC = {'v', 'o', 'r', 'b', 'i', 's'};
    /** Vendor name in the comment packet. / 주석 패킷의 공급자 이름. */
    private static final byte[] VENDOR = {'S', 'w', 'i', 'n', 'g', 'W', 'e', 'b', 'P', 'a', 'n', 'e', 'l'};
    /** Precomputed forward MDCT coefficients including the Vorbis analysis window. / Vorbis 분석 창을 포함해 미리 계산한 순방향 MDCT 계수. */
    private static final float[][] ANALYSIS = analysis();
    /** Input sample rate, saved in the identification packet. / 식별 패킷에 기록하는 입력 표본화율. */
    private final int sampleRate;
    /** Number of independent channels. / 독립 채널 수. */
    private final int channels;
    /** Window of overlapped sample values, indexed by channel. / 채널로 색인한 겹침 PCM 표본 창. */
    private final float[][] samples;
    /** Working codebook indices from the current packet. / 현재 패킷의 작업용 코드북 번호. */
    private final int[][] quantized;
    /** Working spectrum buffer, reused for each channel. / 채널마다 재사용하는 스펙트럼 버퍼. */
    private final float[] spectrum = new float[HOP];
    /** Encoded flat floor height for each channel, or -1 for silence. / 채널별 평탄 플로어 높이 또는 무음인 경우 -1. */
    private final int[] heights;
    /** Partition mask for each channel used to skip zero vectors. / 영벡터를 건너뛰도록 채널별 파티션 마스크를 보관한다. */
    private final boolean[][] used;

    /**
     * Creates an encoder with one or two signed PCM16 channels. / 모노 또는 스테레오 signed PCM16 인코더를 만든다.
     *
     * @param sampleRate source rate in hertz / 헤르츠 단위 입력 표본화율
     * @param channels interleaved input channels / 인터리브된 입력 채널 수
     */
    public VorbisPcmEncoder(int sampleRate, int channels) {
        if (sampleRate < 8000 || sampleRate > 48000 || channels < 1 || channels > 2) {
            throw new IllegalArgumentException("Vorbis recording requires mono or stereo PCM at 8–48 kHz");
        }
        this.sampleRate = sampleRate;
        this.channels = channels;
        samples = new float[channels][BLOCK];
        quantized = new int[channels][HOP];
        heights = new int[channels];
        used = new boolean[channels][HOP / PARTITION];
    }

    /** Returns the independent identification, comment, and setup packets. / 독립 식별, 주석, 설정 패킷을 반환한다. */
    public byte[][] headers() {
        Bits id = header(1);
        id.put(0, 32);
        id.put(channels, 8);
        id.put(sampleRate, 32);
        id.put(0, 32);
        id.put(0, 32);
        id.put(0, 32);
        id.put(BLOCK_EXPONENT, 4);
        id.put(BLOCK_EXPONENT, 4);
        id.put(1, 8);
        Bits comments = header(3);
        comments.put(VENDOR.length, 32);
        comments.bytes(VENDOR);
        comments.put(0, 32);
        comments.put(1, 8);
        return new byte[][] {id.result(), comments.result(), setup()};
    }

    /**
     * Encodes up to a hop of input and zero pads the rest. The first call supplies overlap without output time.
     * 한 홉 이하의 입력을 인코딩하고 남는 영역을 0으로 채운다. 첫 호출은 출력 시각 없이 겹침 데이터를 공급한다.
     *
     * @param input interleaved PCM16 at the selected sample rate / 지정 표본화율의 인터리브 PCM16
     * @param frames valid input frames, zero for the final overlap / 유효한 입력 프레임 수. 마지막 겹침을 꺼낼 때 0
     * @return Vorbis audio packet / Vorbis 오디오 패킷
     */
    public byte[] encode(short[] input, int frames) {
        if (frames < 0 || frames > HOP || input.length < frames * channels) {
            throw new IllegalArgumentException("Invalid Vorbis input block");
        }
        Bits packet = new Bits();
        packet.put(0, 1);
        for (int channel = 0; channel < channels; channel++) { // 채널마다 분석과 플로어 높이 코딩을 수행한다.
            analyze(channel, input, frames);
            boolean present = heights[channel] >= 0;
            packet.put(present ? 1 : 0, 1);
            if (present) {
                packet.put(heights[channel], 8);
                packet.put(heights[channel], 8);
            }
        }
        for (int p = 0; p < HOP / PARTITION; p++) { // 각 파티션에서 분류 심볼을 모두 쓴 뒤 그 잔차 벡터들을 쓴다.
            for (int c = 0; c < channels; c++) { // 코드북의 0번은 영벡터, 1번은 양자화 계수 벡터를 뜻한다.
                if (heights[c] >= 0) {
                    packet.put(used[c][p] ? 1 : 0, 1);
                }
            }
            for (int c = 0; c < channels; c++) { // 사용한 채널 파티션만 정준 Huffman 부호를 쓴다.
                if (heights[c] >= 0 && used[c][p]) {
                    int first = p * PARTITION;
                    for (int k = first; k < first + PARTITION; k++) { // LSB 비트열에 Huffman의 순방향 부호가 들어가도록 반전한다.
                        packet.put(Integer.reverse(quantized[c][k]) >>> (32 - COEFFICIENT_BITS), COEFFICIENT_BITS);
                    }
                }
            }
        }
        return packet.result();
    }

    /** Forms the lapped MDCT spectrum and quantizes it relative to a flat floor. / 겹치는 MDCT 스펙트럼을 만들고 평탄 플로어를 기준으로 양자화한다. */
    private void analyze(int channel, short[] input, int frames) {
        float[] window = samples[channel];
        System.arraycopy(window, HOP, window, 0, HOP);
        int sample = channel;
        for (int i = 0; i < frames; i++) { // 새 PCM의 현재 채널만 분석 블록 뒷부분에 넣는다.
            window[HOP + i] = input[sample] / 32768.0f;
            sample += channels;
        }
        Arrays.fill(window, HOP + frames, BLOCK, 0.0f);
        float peak = 0;
        for (int k = 0; k < HOP; k++) { // 각 주파수 계수를 구해 플로어에 필요한 최대 진폭을 기록한다.
            float[] basis = ANALYSIS[k];
            double value = 0;
            for (int n = 0; n < BLOCK; n++) { // 미리 계산한 창·코사인 가중치로 시간 표본을 합산한다.
                value += window[n] * basis[n];
            }
            spectrum[k] = (float) value;
            peak = Math.max(peak, Math.abs(spectrum[k]));
        }
        if (peak < 0.00000001f) {
            heights[channel] = -1;
            return;
        }
        int height = Math.min(255, Math.max(0, (int) Math.ceil(255 + Math.log10(peak * ZERO / (ZERO - 1)) * 256 / 7)));
        heights[channel] = height;
        float scale = ZERO / VorbisFloor1.amplitude(height);
        boolean[] partitions = used[channel];
        int[] values = quantized[channel];
        Arrays.fill(partitions, false);
        for (int k = 0; k < HOP; k++) { // 범위에 맞게 반올림하고 모두 0인 파티션은 패킷에서 생략한다.
            int value = Math.min(ZERO - 1, Math.max(-ZERO, Math.round(spectrum[k] * scale)));
            values[k] = value + ZERO;
            partitions[k / PARTITION] |= value != 0;
        }
    }

    /** Builds two complete Huffman books, a floor, a residue configuration and one fixed-block mode. / 완전한 Huffman 코드북 두 개, 플로어, 잔차 설정 및 고정 블록 모드 하나를 만든다. */
    private static byte[] setup() {
        Bits b = header(5);
        b.put(1, 8); // 코드북 두 개
        codebook(b, 1, false);
        codebook(b, COEFFICIENT_BITS, true);
        b.put(0, 6); // 시간 변환 하나
        b.put(0, 16);
        b.put(0, 6); // 플로어 하나
        b.put(1, 16);
        b.put(0, 5); // 두 끝점을 제외한 플로어 파티션 없음
        b.put(0, 2); // 플로어 배수 1
        b.put(BLOCK_EXPONENT - 1, 4);
        b.put(0, 6); // 잔차 하나
        b.put(1, 16);
        b.put(0, 24);
        b.put(HOP, 24);
        b.put(PARTITION - 1, 24);
        b.put(1, 6); // 두 잔차 분류
        b.put(0, 8);
        b.put(0, 4); // 0번 분류에는 잔차 패스가 없다.
        b.put(1, 4); // 1번 분류는 첫 패스에서 스칼라 코드를 쓴다.
        b.put(1, 8);
        b.put(0, 6); // 단일 서브맵과 채널 결합 없는 매핑
        b.put(0, 16);
        b.put(0, 4);
        b.put(0, 8);
        b.put(0, 8);
        b.put(0, 8);
        b.put(0, 6); // 고정 블록 모드 하나
        b.put(0, 1);
        b.put(0, 16);
        b.put(0, 16);
        b.put(0, 8);
        b.put(1, 1);
        return b.result();
    }

    /** Writes an ordered scalar book with optional uniformly spaced signed lookup values. / 선택적 등간격 부호 있는 조회 값으로 순서가 있는 스칼라 코드북을 쓴다. */
    private static void codebook(Bits b, int width, boolean lookup) {
        b.put(0x564342, 24);
        b.put(1, 16);
        int entries = 1 << width;
        b.put(entries, 24);
        b.put(1, 1);
        b.put(width - 1, 5);
        b.put(entries, width + 1);
        b.put(lookup ? 1 : 0, 4);
        if (lookup) {
            b.put(0x80000000 | (788 << 21) | 1, 32);
            b.put(((788 - (width - 1)) << 21) | 1, 32);
            b.put(width - 1, 4);
            b.put(0, 1);
            for (int i = 0; i < entries; i++) { // 동일 간격의 codebook 번호를 스칼라 조회표에 기록한다.
                b.put(i, width);
            }
        }
    }

    /** Computes the power-sine-windowed Vorbis forward transform basis once. / 사인 거듭제곱 창을 적용한 Vorbis 순방향 변환 기저를 한 번 계산한다. */
    private static float[][] analysis() {
        double[] window = new double[BLOCK];
        for (int n = 0; n < BLOCK; n++) { // 분석용 사인 제곱 창의 모든 계수를 만든다.
            double s = Math.sin(Math.PI * (n + 0.5) / BLOCK);
            window[n] = 4.0 / BLOCK * Math.sin(Math.PI * s * s / 2.0);
        }
        float[][] result = new float[HOP][BLOCK];
        for (int k = 0; k < HOP; k++) { // 각 MDCT 출력 번호의 주파수를 계산한다.
            double step = 2.0 * Math.PI * (k + 0.5) / BLOCK;
            for (int n = 0; n < BLOCK; n++) { // 코사인과 시간 창을 같은 계수로 묶어 계산한다.
                result[k][n] = (float) (window[n] * Math.cos(step * (n + 0.5 + BLOCK / 4)));
            }
        }
        return result;
    }

    /** Starts a Vorbis packet with a typed header signature. / 유형이 있는 헤더 서명으로 Vorbis 패킷을 시작한다. */
    private static Bits header(int type) {
        Bits packet = new Bits();
        packet.put(type, 8);
        packet.bytes(MAGIC);
        return packet;
    }

    /** Writes the least-significant-bit-first Vorbis packet bitstream. / 하위 비트 우선 Vorbis 패킷 비트열을 쓴다. */
    private static final class Bits {
        /** Complete bytes already produced. / 완성된 바이트. */
        private final ByteArrayOutputStream data = new ByteArrayOutputStream();
        /** Pending low-order bits. / 대기 중인 하위 비트. */
        private long bits;
        /** Number of bits pending before the next write. / 다음 바이트 쓰기 전 대기 비트 수. */
        private int pending;

        /** Adds a fixed-width numeric field. / 고정 너비 숫자 필드를 추가한다. */
        void put(int value, int width) {
            bits |= (value & ((1L << width) - 1)) << pending;
            pending += width;
            while (pending >= 8) { // 최하위의 완성 바이트부터 내보낸다.
                data.write((int) bits);
                bits >>>= 8;
                pending -= 8;
            }
        }

        /** Adds a byte-aligned fixed array. / 바이트 위치가 맞는 고정 배열을 추가한다. */
        void bytes(byte[] array) {
            data.write(array, 0, array.length);
        }

        /** Completes the final partial byte and returns the packet. / 마지막 일부 바이트를 마치고 패킷을 반환한다. */
        byte[] result() {
            if (pending != 0) {
                data.write((int) bits);
            }
            return data.toByteArray();
        }
    }
}
