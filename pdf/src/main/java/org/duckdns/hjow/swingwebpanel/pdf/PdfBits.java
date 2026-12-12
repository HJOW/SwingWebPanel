package org.duckdns.hjow.swingwebpanel.pdf;

/** Reads unsigned fields in PDF's most-significant-bit-first packed data. / PDF의 상위 비트 우선 압축 데이터에서 부호 없는 필드를 읽는다. */
final class PdfBits {

    /** Prevents instantiation of the packed-bit utility. / 비트 도우미의 인스턴스 생성을 막는다. */
    private PdfBits() {
    }

    /** Reads a field of one to 32 bits at an arbitrary bit offset. / 임의의 비트 위치에서 1~32비트 필드를 읽는다.
     * @param bytes source bytes / 원본 바이트
     * @param offset zero-based bit offset / 0부터 시작하는 비트 위치
     * @param width number of bits to read / 읽을 비트 수
     * @return unsigned field value / 부호 없는 필드 값
     * @throws PdfException if the field falls outside the stream / 필드가 스트림 범위를 벗어났을 때
     */
    static long unsigned(byte[] bytes, long offset, int width) throws PdfException {
        if (offset < 0 || width < 1 || width > 32 || offset > (long) bytes.length * 8 - width) {
            throw PdfLexer.error("Truncated PDF packed bit field", offset >>> 3);
        }
        int byteIndex = (int) (offset >>> 3);
        int unusedHighBits = (int) (offset & 7);
        int remaining = width;
        long value = 0;
        // 현재 바이트에서 사용할 비트부터 읽고 경계를 넘으면 다음 바이트 상위 비트에 이어 붙인다.
        while (remaining > 0) {
            int used = Math.min(remaining, 8 - unusedHighBits);
            int shift = 8 - unusedHighBits - used;
            value = (value << used) | (((bytes[byteIndex++] & 255) >>> shift) & ((1 << used) - 1));
            remaining -= used;
            unusedHighBits = 0;
        }
        return value;
    }
}
