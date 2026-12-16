package org.duckdns.hjow.swingwebpanel.media.audio.flac;

import java.io.ByteArrayOutputStream;

/** Writes a lossless variable-block PCM16 FLAC stream with verbatim subframes. / verbatim 서브프레임으로 무손실 가변 블록 PCM16 FLAC 스트림을 쓴다. */
public final class FlacPcmEncoder {
    /** Nominal PCM samples in each frame. / 프레임마다 사용할 기본 PCM 표본 수. */
    public static final int BLOCK = 256;
    /** Highest FLAC variable-block sample number. / FLAC 가변 블록의 최댓값 표본 번호. */
    private static final long MAX_SAMPLE_NUMBER = (1L << 36) - 1;
    /** Input sample rate. / 입력 표본화율. */
    private final int rate;
    /** Number of independent encoded channels. / 독립 인코딩 채널 수. */
    private final int channels;
    /** Index of the next frame's first input sample. / 다음 프레임에서 입력할 첫 표본 번호. */
    private long position;

    /** Creates a lossless encoder for mono or stereo PCM16. / 모노 또는 스테레오 PCM16 무손실 인코더를 만든다. */
    public FlacPcmEncoder(int sampleRate, int channels) {
        if (sampleRate < 8000 || sampleRate > 48000 || channels < 1 || channels > 2) {
            throw new IllegalArgumentException("FLAC recording requires mono or stereo PCM at 8–48 kHz");
        }
        rate = sampleRate;
        this.channels = channels;
    }

    /** Returns the mapping identification and required comment header for Ogg FLAC. / Ogg FLAC의 매핑 식별 및 필수 주석 헤더를 반환한다. */
    public byte[][] oggHeaders() {
        byte[] identification = new byte[51];
        byte[] prefix = {0x7f, 'F', 'L', 'A', 'C', 1, 0, 0, 1, 'f', 'L', 'a', 'C', 0, 0, 0, 34};
        System.arraycopy(prefix, 0, identification, 0, prefix.length);
        put(identification, 17, BLOCK, 2);
        put(identification, 19, BLOCK, 2);
        put(identification, 27, (long) rate << 44 | (long) (channels - 1) << 41 | 15L << 36, 8);
        byte[] vendor = {'S', 'w', 'i', 'n', 'g', 'W', 'e', 'b', 'P', 'a', 'n', 'e', 'l'};
        byte[] comments = new byte[4 + 4 + vendor.length + 4];
        comments[0] = (byte) 0x84;
        put(comments, 1, comments.length - 4, 3);
        comments[4] = (byte) vendor.length;
        System.arraycopy(vendor, 0, comments, 8, vendor.length);
        return new byte[][] {identification, comments};
    }

    /** Encodes one complete or final partial frame of interleaved PCM16. / 인터리브 PCM16의 일반 또는 마지막 부분 프레임을 인코딩한다.
     * @param input interleaved samples / 인터리브한 표본
     * @param frames valid number of PCM frames / 유효 PCM 프레임 수
     * @return complete FLAC frame with both checksums / 두 체크섬을 포함한 완전 FLAC 프레임 */
    public byte[] encode(short[] input, int frames) {
        if (frames < 1 || frames > BLOCK || input.length < frames * channels || position > MAX_SAMPLE_NUMBER - frames) {
            throw new IllegalArgumentException("Invalid FLAC recording block");
        }
        byte[] number = codedNumber(position);
        byte[] frame = new byte[10 + number.length + channels * (1 + 2 * frames)];
        frame[0] = (byte) 0xff;
        frame[1] = (byte) 0xf9;
        frame[2] = 0x6d;
        frame[3] = (byte) ((channels - 1) << 4 | 8);
        System.arraycopy(number, 0, frame, 4, number.length);
        int offset = 4 + number.length;
        frame[offset++] = (byte) (frames - 1);
        put(frame, offset, rate, 2);
        offset += 2;
        frame[offset] = (byte) FlacFrameDecoder.crc8(frame, 0, offset);
        offset++;
        for (int c = 0; c < channels; c++) { // 인터리브된 입력을 채널별 verbatim 서브프레임으로 분리한다.
            frame[offset++] = 2;
            for (int i = 0; i < frames; i++) { // 각 표본을 부호 있는 16비트 네트워크 순서로 기록한다.
                put(frame, offset, input[i * channels + c], 2);
                offset += 2;
            }
        }
        put(frame, offset, FlacFrameDecoder.crc16(frame, 0, offset), 2);
        position += frames;
        return frame;
    }

    /** Returns the exact ending sample position for an Ogg granule. / Ogg 그라뉼의 정확한 마지막 표본 위치를 반환한다. */
    public long position() {
        return position;
    }

    /** Encodes a FLAC positional integer into the frame header's UTF-8-like form. / FLAC 표본 번호를 프레임 헤더의 UTF-8 유사 형식으로 인코딩한다. */
    private static byte[] codedNumber(long number) {
        if (number < 128) {
            return new byte[] {(byte) number};
        }
        int length = 2;
        while (number >= (1L << (length * 5 + 1))) { // 해당 값을 담을 수 있는 가장 짧은 부호 길이를 고른다.
            length++;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(length);
        out.write((0xff << (8 - length)) | (int) (number >>> (6 * (length - 1))));
        for (int remaining = length - 2; remaining >= 0; remaining--) { // 상위 그룹부터 연결 바이트에 6비트씩 기록한다.
            out.write(0x80 | (int) (number >>> (remaining * 6)) & 63);
        }
        return out.toByteArray();
    }

    /** Writes a fixed-width network-order integer. / 고정 폭 네트워크 순서 정수를 기록한다. */
    private static void put(byte[] into, int offset, long value, int width) {
        for (int i = offset + width - 1; i >= offset; i--) { // 최하위 바이트부터 배열의 뒤를 채운다.
            into[i] = (byte) value;
            value >>>= 8;
        }
    }
}
