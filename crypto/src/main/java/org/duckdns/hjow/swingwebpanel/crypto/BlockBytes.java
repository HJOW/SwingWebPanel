package org.duckdns.hjow.swingwebpanel.crypto;

/** Big-endian word access for block cipher calculations. / 블록 암호 계산용 빅 엔디언 워드 접근. */
public final class BlockBytes {
    /** Uses only static word accessors. / 정적 워드 접근자만 사용한다. */
    private BlockBytes() {
    }

    /** Reads four bytes in big endian order as an int. / 빅 엔디언 순서의 4바이트를 int로 읽는다. */
    public static int read32(byte[] bytes, int offset) {
        return ((bytes[offset] & 255) << 24) | ((bytes[offset + 1] & 255) << 16)
                | ((bytes[offset + 2] & 255) << 8) | (bytes[offset + 3] & 255);
    }

    /** Reads eight bytes in big endian order as a long. / 빅 엔디언 순서의 8바이트를 long으로 읽는다. */
    public static long read64(byte[] bytes, int offset) {
        return ((long) read32(bytes, offset) << 32) | (read32(bytes, offset + 4) & 0xffffffffL);
    }

    /** Writes an int as four bytes in big endian order. / int를 빅 엔디언 순서의 4바이트로 기록한다. */
    public static void write32(int value, byte[] bytes, int offset) {
        bytes[offset] = (byte) (value >>> 24);
        bytes[offset + 1] = (byte) (value >>> 16);
        bytes[offset + 2] = (byte) (value >>> 8);
        bytes[offset + 3] = (byte) value;
    }

    /** Writes a long as eight bytes in big endian order. / long을 빅 엔디언 순서의 8바이트로 기록한다. */
    public static void write64(long value, byte[] bytes, int offset) {
        write32((int) (value >>> 32), bytes, offset);
        write32((int) value, bytes, offset + 4);
    }
}
