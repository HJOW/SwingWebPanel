package org.duckdns.hjow.swingwebpanel.media.audio.ac3;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads AC-3 and E-AC-3 syncframe headers as defined by ETSI TS 102 366 V1.4.1. / ETSI TS 102 366 V1.4.1의 AC-3·E-AC-3 동기 프레임 헤더를 읽는다. */
final class DolbyDigitalHeader {
    /** Full sample rates in order of the fscod field. / fscod 필드 순서에 따른 기본 표본율. */
    private static final int[] SAMPLE_RATES = {48000, 44100, 32000};
    /** AC-3 bit rates in kilobits per second, indexed by frmsizecod divided by two. / frmsizecod를 2로 나눈 값으로 찾는 AC-3 초당 킬로비트 전송률. */
    private static final int[] BIT_RATES = {32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384, 448, 512, 576, 640};
    /** Full-range channels indexed by acmod, before counting a low-frequency-effects channel. / 저주파 효과 채널을 제외하고 acmod로 색인한 전대역 채널 수. */
    private static final int[] BASE_CHANNELS = {2, 1, 2, 3, 3, 4, 4, 5};
    /** E-AC-3 block counts indexed by numblkscod. / numblkscod로 색인한 E-AC-3 블록 수. */
    private static final int[] BLOCK_COUNTS = {1, 2, 3, 6};
    /** Minimum number of bytes to read the fixed header fields. / 고정 헤더 필드를 읽는 데 필요한 최소 바이트 수. */
    static final int HEADER_BYTES = 7;
    /** Whether this is an enhanced AC-3 frame. / 향상 AC-3 프레임인지 여부. */
    final boolean enhanced;
    /** Number of bytes in the complete syncframe. / 전체 동기 프레임의 바이트 수. */
    final int frameBytes;
    /** PCM sample rate of the frame. / 프레임의 PCM 표본율. */
    final int sampleRate;
    /** Counts the full-range and low-frequency-effects channels. / 전대역과 저주파 효과 채널 수의 합. */
    final int channels;
    /** Channel arrangement code. / 채널 배치 코드. */
    final int channelMode;
    /** Whether a low-frequency-effects channel is present. / 저주파 효과 채널의 존재 여부. */
    final boolean lfe;
    /** Number of audio blocks in the frame. / 프레임의 오디오 블록 수. */
    final int blocks;
    /** Substream identifier, zero for AC-3. / 부스트림 식별자. AC-3이면 0. */
    final int substream;
    /** E-AC-3 stream type, zero for AC-3. / E-AC-3 스트림 종류. AC-3이면 0. */
    final int streamType;
    /** Bitstream identification value. / 비트스트림 식별 값. */
    final int bitstreamId;

    /** Records validated framing and channel information. / 검증한 프레임 및 채널 정보를 기록한다. */
    private DolbyDigitalHeader(boolean enhanced, int size, int sampleRate, int channelMode, boolean lfe, int blocks,
            int substream, int streamType, int bitstreamId) {
        this.enhanced = enhanced;
        this.frameBytes = size;
        this.sampleRate = sampleRate;
        this.channelMode = channelMode;
        this.lfe = lfe;
        this.channels = BASE_CHANNELS[channelMode] + (lfe ? 1 : 0);
        this.blocks = blocks;
        this.substream = substream;
        this.streamType = streamType;
        this.bitstreamId = bitstreamId;
    }

    /** Parses one frame header without consuming or assuming the availability of its coded payload. / 부호화 본문을 소비하거나 존재를 가정하지 않고 프레임 헤더 하나를 해석한다. */
    static DolbyDigitalHeader read(byte[] data, int offset, int length) throws MediaException {
        if (data == null || offset < 0 || length < HEADER_BYTES || offset > data.length - length) {
            throw corrupt("truncated AC-3 or E-AC-3 syncframe header");
        }
        if ((data[offset] & 255) != 0x0b || (data[offset + 1] & 255) != 0x77) {
            throw corrupt("invalid AC-3 or E-AC-3 syncword");
        }
        int id = field(data, offset, 40, 5);
        if (id <= 10) {
            return ac3(data, offset, id);
        }
        if (id <= 16) {
            return eac3(data, offset, id);
        }
        throw corrupt("reserved AC-3 or E-AC-3 bitstream identification");
    }

    /** Returns the number of decoded samples in each channel of this frame. / 이 프레임의 채널별 복호 표본 수를 반환한다. */
    int samples() {
        return blocks * 256;
    }

    /** Reads the legacy syncinfo and BSI fields used to allocate an AC-3 frame. / AC-3 프레임 할당에 필요한 기존 syncinfo 및 BSI 필드를 읽는다. */
    private static DolbyDigitalHeader ac3(byte[] data, int offset, int id) throws MediaException {
        int rate = field(data, offset, 32, 2);
        int sizeCode = field(data, offset, 34, 6);
        if (rate >= SAMPLE_RATES.length || sizeCode >= BIT_RATES.length * 2) {
            throw corrupt("reserved AC-3 sample rate or frame size code");
        }
        int bitRate = BIT_RATES[sizeCode / 2];
        // 표본율에 따라 16비트 워드 수를 계산하고 44.1 kHz의 교차 프레임 길이를 반영한다.
        int words = rate == 0 ? bitRate * 2 : rate == 2 ? bitRate * 3 : (bitRate * 96000) / 44100 + (sizeCode & 1);
        int mode = field(data, offset, 48, 3);
        int lfePosition = 51;
        if ((mode & 1) != 0 && mode != 1) {
            lfePosition += 2;
        }
        if ((mode & 4) != 0) {
            lfePosition += 2;
        }
        if (mode == 2) {
            lfePosition += 2;
        }
        boolean lfe = field(data, offset, lfePosition, 1) != 0;
        return new DolbyDigitalHeader(false, words * 2, SAMPLE_RATES[rate] >> Math.max(0, id - 8), mode, lfe, 6, 0, 0, id);
    }

    /** Reads the enhanced syncframe type, size, sample rate and audio block count. / 향상 동기 프레임의 종류, 크기, 표본율 및 오디오 블록 수를 읽는다. */
    private static DolbyDigitalHeader eac3(byte[] data, int offset, int id) throws MediaException {
        int type = field(data, offset, 16, 2);
        int substream = field(data, offset, 18, 3);
        int size = (field(data, offset, 21, 11) + 1) * 2;
        int rate = field(data, offset, 32, 2);
        int subRateOrBlocks = field(data, offset, 34, 2);
        if (type == 3 || size < HEADER_BYTES || rate == 3 && subRateOrBlocks == 3) {
            throw corrupt("reserved E-AC-3 stream type, frame size or sample rate");
        }
        // fscod가 3이면 이어지는 필드는 절반 표본율 선택이며 블록 수는 여섯으로 고정된다.
        int sampleRate = rate == 3 ? SAMPLE_RATES[subRateOrBlocks] / 2 : SAMPLE_RATES[rate];
        int blocks = rate == 3 ? 6 : BLOCK_COUNTS[subRateOrBlocks];
        int mode = field(data, offset, 36, 3);
        boolean lfe = field(data, offset, 39, 1) != 0;
        return new DolbyDigitalHeader(true, size, sampleRate, mode, lfe, blocks, substream, type, id);
    }

    /** Reads a bounded MSB-first field inside the fixed header. / 고정 헤더 안의 제한된 MSB 우선 필드를 읽는다. */
    private static int field(byte[] data, int offset, int bit, int width) {
        int value = 0;
        for (int i = 0; i < width; i++) { // 스트림의 상위 비트를 먼저 결과에 쌓는다.
            int position = bit + i;
            value = (value << 1) | ((data[offset + (position >>> 3)] >>> (7 - (position & 7))) & 1);
        }
        return value;
    }

    /** Creates a corrupt frame error. / 프레임 손상 오류를 만든다. */
    private static MediaException corrupt(String message) {
        return new MediaException(MediaException.Kind.CORRUPT, message);
    }
}
