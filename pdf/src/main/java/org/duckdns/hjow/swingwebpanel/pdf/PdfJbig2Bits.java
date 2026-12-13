package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Reads the high-bit-first fields in JBIG2 Huffman segments. / JBIG2 허프만 세그먼트에서 상위 비트 우선 필드를 읽는다. */
final class PdfJbig2Bits {
    /** Encoded range shared by the bit reader and byte-aligned substreams. / 비트 리더와 바이트 정렬 하위 스트림이 공유하는 부호 구간. */
    private final Cursor input;
    /** Number of bits already read in the current byte. / 현재 바이트에서 이미 읽은 비트 수. */
    private int consumed;

    /** Starts reading at the current byte without copying compressed data. / 압축 데이터를 복사하지 않고 현재 바이트에서 읽기를 시작한다.
     * @param input bounded JBIG2 byte cursor / 범위가 있는 JBIG2 바이트 커서
     */
    PdfJbig2Bits(Cursor input) {
        this.input = input;
    }

    /** Reads the next code bit and advances this cursor. / 다음 부호 비트를 읽고 커서를 이동한다.
     * @return zero or one / 0 또는 1
     * @throws PdfException if the code passes the byte range / 부호가 바이트 구간을 벗어날 때
     */
    int bit() throws PdfException {
        if (input.position == input.end) {
            throw PdfLexer.error("Truncated PDF JBIG2 Huffman code", input.position);
        }
        int value = input.bytes[input.position] >>> (7 - consumed) & 1;
        if (++consumed == 8) {
            input.position++;
            consumed = 0;
        }
        return value;
    }

    /** Reads an unsigned field, with a zero-width field taking no bits. / 부호 없는 필드를 읽고 너비 0의 필드에서는 비트를 소비하지 않는다.
     * @param count number of requested bits from zero through 32 / 0~32의 요청 비트 수
     * @return field bits as a long / long의 필드 비트
     * @throws PdfException if the code passes the byte range / 부호가 바이트 구간을 벗어날 때
     */
    long read(int count) throws PdfException {
        if (count == 0) {
            return 0;
        }
        if (count < 0 || count > 32 || count > (long) input.remaining() * 8 - consumed) {
            throw PdfLexer.error("Truncated or invalid PDF JBIG2 Huffman field", input.position);
        }
        long value = PdfBits.unsigned(input.bytes, (long) input.position * 8 + consumed, count);
        int next = consumed + count;
        input.position += next >>> 3;
        consumed = next & 7;
        return value;
    }

    /** Discards the remaining bits before the next byte boundary. / 다음 바이트 경계 앞에 남은 비트를 버린다. */
    void align() {
        if (consumed != 0) {
            input.position++;
            consumed = 0;
        }
    }

    /** Reports the current source byte for diagnostics. / 진단에 쓸 현재 원본 바이트 위치를 반환한다.
     * @return source byte address / 원본 바이트 주소
     */
    int position() {
        return input.position;
    }

    /** Advances at a byte boundary and exposes a bounded range for another decoder. / 바이트 경계에서 이동해 다른 디코더에 한정 구간을 제공한다.
     * @param length byte length of the embedded member / 내장 멤버의 바이트 길이
     * @return separately bounded cursor / 따로 구간을 한정한 커서
     * @throws PdfException if unaligned or truncated / 바이트 경계에 있지 않거나 잘렸을 때
     */
    Cursor take(int length) throws PdfException {
        if (consumed != 0) {
            throw PdfLexer.error("Unaligned PDF JBIG2 Huffman member", input.position);
        }
        return input.take(length);
    }
}
