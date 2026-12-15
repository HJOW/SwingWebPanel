package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads the most-significant bit first within a single JPEG XR coded image.
 * JPEG XR 부호화 영상 하나에서 상위 비트부터 읽는다. */
final class JpegXrBits {
    /** Input file or raw coded image. / 입력 파일 또는 부호화 영상 원문. */
    private final byte[] data;
    /** Bit position of the stream end, exclusive. / 스트림 끝 다음의 비트 위치. */
    private final long end;
    /** Absolute position of the next bit. / 다음 비트의 절대 위치. */
    private long position;

    /** Attaches a reader to one bounded stream. / 한도가 정해진 스트림에 읽기 객체를 연결한다.
     * @param data input bytes / 입력 바이트
     * @param range start and length of the coded image / 부호화 영상의 시작과 길이
     * @throws MediaException when the range goes outside the input / 범위가 입력에서 벗어나면 발생 */
    JpegXrBits(byte[] data, JpegXrContainer.Stream range) throws MediaException {
        if (range.offset < 0 || range.length < 0 || range.offset > data.length - range.length) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: invalid bitstream range");
        }
        this.data = data;
        this.position = 8L * range.offset;
        this.end = position + 8L * range.length;
    }

    /** Reads at most 32 bits and returns them in the low part of an int. / 최대 32비트를 읽어 int의 하위에 반환한다.
     * @param count number of bits from 1 through 32 / 1부터 32까지의 비트 수
     * @return read bits / 읽은 비트
     * @throws MediaException when the field crosses the coded image end / 필드가 부호화 영상의 끝을 넘으면 발생 */
    int read(int count) throws MediaException {
        if (count < 1 || count > 32) {
            throw new IllegalArgumentException("invalid JPEG XR bit count");
        }
        if (count > end - position) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: truncated bit field");
        }
        int value = 0;
        // 현재 바이트에서 남은 비트만 가져오고 필요한 경우 다음 바이트로 넘어간다.
        while (count > 0) {
            int available = 8 - (int) (position & 7);
            int take = Math.min(count, available);
            int bits = (data[(int) (position >>> 3)] >>> (available - take)) & ((1 << take) - 1);
            value = (value << take) | bits;
            position += take;
            count -= take;
        }
        return value;
    }

    /** Reads one flag bit. / 플래그 비트 하나를 읽는다.
     * @return true for one / 1이면 true
     * @throws MediaException if the stream ended / 스트림이 끝났으면 발생 */
    boolean flag() throws MediaException {
        return read(1) != 0;
    }

    /** Returns the absolute bit position of the next field. / 다음 필드의 절대 비트 위치를 반환한다.
     * @return next bit position / 다음 비트 위치 */
    long bitPosition() {
        return position;
    }

    /** Returns the number of whole bytes remaining in the bounded stream. / 한도가 정해진 스트림에 남은 완전한 바이트 수를 반환한다.
     * @return number of complete bytes / 완전한 바이트 수 */
    long remainingBytes() {
        return (end - position) >>> 3;
    }

    /** Skips whole bytes within the bounded stream. / 스트림 범위에서 완전한 바이트를 건너뛴다.
     * @param bytes bytes to skip / 건너뛸 바이트 수
     * @throws MediaException if the skip crosses the stream boundary / 스트림 끝을 넘어가면 발생 */
    void skipBytes(long bytes) throws MediaException {
        if (bytes < 0 || bytes > remainingBytes()) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: byte range exceeds the coded stream");
        }
        position += bytes << 3;
    }
}
