package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.io.ByteArrayOutputStream;

/** Writes JPEG XR packets in most-significant-bit order. / JPEG XR 패킷을 최상위 비트 순서로 쓴다. */
final class JpegXrBitWriter {
    /** Completed bytes of the stream. / 스트림에서 완성한 바이트. */
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    /** Bits of the unfinished byte. / 아직 완성하지 않은 바이트의 비트. */
    private int tail;
    /** Number of occupied bits in the unfinished byte. / 작성 중인 바이트에 사용한 비트의 개수. */
    private int count;

    /** Starts an empty output packet. / 빈 출력 패킷을 시작한다. */
    JpegXrBitWriter() {
    }

    /** Appends the low bits of a value in most-significant-bit order.
     * 값의 하위 비트에서 높은 비트를 먼저 쓴다.
     * @param value field bits / 필드의 비트 값
     * @param width number of bits to write / 쓸 비트 개수 */
    void write(int value, int width) {
        // 한 바이트에 들어갈 분량씩 붙인다.
        while (width > 0) {
            int chunk = Math.min(8 - count, width);
            width -= chunk;
            tail = (tail << chunk) | ((value >>> width) & ((1 << chunk) - 1));
            count += chunk;
            if (count == 8) {
                out.write(tail);
                count = tail = 0;
            }
        }
    }

    /** Pads any unfinished byte with zeros. / 작성 중인 바이트의 나머지를 0으로 채운다. */
    void align() {
        if (count != 0) {
            write(0, 8 - count);
        }
    }

    /** Returns the padded packet bytes. / 여백을 채운 패킷 바이트를 반환한다.
     * @return complete byte sequence / 완전한 바이트 배열 */
    byte[] toByteArray() {
        align();
        return out.toByteArray();
    }
}
