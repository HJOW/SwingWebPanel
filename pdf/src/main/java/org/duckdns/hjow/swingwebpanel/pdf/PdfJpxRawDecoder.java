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
    /** Whether a decision reached past the physical codeword. / 결정이 실제 부호어의 끝을 넘어갔는지 여부. */
    private boolean virtual;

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
                virtual = true;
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

    /** Checks a terminated raw segment's zero-first alternating padding. / 종료된 원시 세그먼트의 0부터 시작하는 교대 패딩을 검사한다.
     * @throws PdfException on noncanonical padding or use of virtual bits / 규칙에 맞지 않는 패딩 또는 가상 비트 사용 시
     */
    void verifyTermination() throws PdfException {
        if (virtual) {
            throw PdfLexer.error("Truncated PDF JPEG 2000 predictable raw termination", offset);
        }
        if (bits == 0 && value == 255) {
            // 마지막 사용 바이트가 FF면 채움 0과 0101010을 담은 바이트가 하나 더 필요하다.
            if (offset == data.length || (data[offset++] & 255) != 0x2A) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 predictable raw termination", offset);
            }
        }
        if (offset != data.length) {
            throw PdfLexer.error("Extra bytes at PDF JPEG 2000 predictable raw termination", offset);
        }
        // 읽지 않은 비트는 상위부터 0과 1이 교대로 나타나야 한다.
        for (int i = bits - 1, expected = 0; i >= 0; i--, expected ^= 1) {
            if (((value >>> i) & 1) != expected) {
                throw PdfLexer.error("Invalid PDF JPEG 2000 predictable raw termination padding", offset - 1);
            }
        }
    }
}
