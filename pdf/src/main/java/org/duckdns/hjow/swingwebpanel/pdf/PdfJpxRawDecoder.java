package org.duckdns.hjow.swingwebpanel.pdf;

/** Reads byte-stuffed raw bits from a selective-bypass JPEG 2000 codeword. / 선택 우회 JPEG 2000 부호어에서 바이트 채움 규칙을 적용해 원시 비트를 읽는다. */
final class PdfJpxRawDecoder {
    /** Physical bytes belonging to this codeword segment. / 이 부호어 세그먼트에 포함되는 실제 바이트. */
    private final byte[] data;
    /** Next physical byte offset. / 다음 실제 바이트의 위치. */
    private int offset;
    /** Most recently loaded byte. / 가장 최근에 읽은 바이트. */
    private int value;
    /** Unread bits in the current byte. / 현재 바이트의 읽지 않은 비트 수. */
    private int bits;

    /** Starts a raw bit reader limited to one codeword. / 부호어 하나로 제한된 원시 비트 읽기를 시작한다.
     * @param data codeword bytes / 부호어 바이트
     */
    PdfJpxRawDecoder(byte[] data) {
        this.data = data;
    }

    /** Reads a literal bit, discarding a physical zero after FF and supplying ones after exhaustion. / FF 뒤 실제 채움 0을 버리고 바이트가 끝나면 1을 공급하며 원시 비트를 읽는다.
     * @return next coefficient or sign bit / 다음 계수 또는 부호 비트
     * @throws PdfException on a nonzero stuffed bit in physical data / 실제 데이터에 0이 아닌 채움 비트가 있을 때
     */
    int bit() throws PdfException {
        if (bits == 0) {
            if (offset == data.length) {
                return 1;
            }
            boolean stuffed = value == 255;
            value = data[offset++] & 255;
            if (stuffed && (value & 128) != 0) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 raw codeword stuffing", offset - 1);
            }
            bits = stuffed ? 7 : 8;
        }
        return value >>> --bits & 1;
    }
}
