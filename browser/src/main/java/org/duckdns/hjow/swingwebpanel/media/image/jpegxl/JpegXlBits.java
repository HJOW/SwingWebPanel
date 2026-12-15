package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reads least-significant-bit first fields from a JPEG XL codestream (ISO/IEC 18181-1 B.2.1).
 * <p>
 * JPEG XL 코드스트림의 최하위 비트부터 필드를 읽는다(ISO/IEC 18181-1 B.2.1).
 */
final class JpegXlBits {

    /** Encoded bytes. / 인코딩된 바이트. */
    private final byte[] data;

    /** Index of the next unread byte. / 아직 읽지 않은 다음 바이트의 위치. */
    private int offset;

    /** Unread bits in the low part of this word. / 하위 위치에 아직 읽지 않은 비트가 있는 워드. */
    private long buffer;

    /** Number of unread bits in the buffer. / 버퍼에 남아 있는 비트 수. */
    private int buffered;

    /**
     * Creates a reader starting at the beginning of the stream.
     * <p>
     * 스트림 시작에서 읽는 객체를 만든다.
     *
     * @param data codestream bytes / 코드스트림 바이트
     */
    JpegXlBits(byte[] data) {
        this.data = data;
    }

    /**
     * Reads an unsigned field with zero to 32 bits. A zero-bit field returns zero.
     * <p>
     * 0~32비트의 부호 없는 필드를 읽는다. 0비트 필드는 0을 돌려준다.
     *
     * @param size bit count / 비트 수
     * @return unsigned field / 부호 없는 필드 값
     * @throws MediaException if the field is truncated / 필드가 잘렸을 때 발생
     */
    long read(int size) throws MediaException {
        if (size < 0 || size > 32) {
            throw new IllegalArgumentException("JPEG XL field width " + size);
        }
        // 필요한 비트 수만큼 다음 바이트를 상위 위치에 채운다.
        while (buffered < size) {
            if (offset == data.length) {
                throw new MediaException(MediaException.Kind.CORRUPT, "truncated JPEG XL bit field");
            }
            buffer |= (long) (data[offset++] & 255) << buffered;
            buffered += 8;
        }
        long value = buffer & ((1L << size) - 1);
        buffer >>>= size;
        buffered -= size;
        return value;
    }

    /**
     * Reads B.2.2's two-bit selection of one of four unsigned distributions.
     * <p>
     * B.2.2의 2비트 선택값으로 네 부호 없는 값 범위 중 하나를 읽는다.
     *
     * @param bases four starting values / 네 범위의 시작 값
     * @param widths four bit counts, zero for a constant / 네 비트 수. 상수는 0으로 적는다.
     * @return unsigned 32-bit value / 부호 없는 32비트 값
     * @throws MediaException if the field is truncated / 필드가 잘렸을 때 발생
     */
    long readU32(int[] bases, int[] widths) throws MediaException {
        int choice = (int) read(2);
        return (bases[choice] + read(widths[choice])) & 0xffffffffL;
    }
}
