package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Arithmetic.IntegerContext;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Shares bit and arithmetic inputs for interleaved JBIG2 symbol fields. / 섞여 있는 JBIG2 심벌 필드에 비트 및 산술 입력을 공유한다. */
final class PdfJbig2Coding {
    /** Bounded segment data shared with whichever coder is selected. / 선택한 부호기와 공유하는 한정 세그먼트 데이터. */
    private final Cursor input;
    /** Huffman bit input when selected, otherwise null. / 허프만을 선택한 경우 비트 입력, 나머지는 null. */
    final PdfJbig2Bits bits;
    /** Arithmetic input when selected, otherwise null. / 산술을 선택한 경우 입력, 나머지는 null. */
    final PdfMqDecoder mq;

    /** Opens one coding variant on the segment data. / 세그먼트 데이터에서 부호 방식 하나를 연다.
     * @param input position after the segment header / 세그먼트 머리부 다음의 위치
     * @param huffman whether to use Huffman coding / 허프만 부호를 사용할지 여부
     * @throws PdfException if the arithmetic member lacks its terminating marker / 산술 멤버의 종료 표식이 없을 때
     */
    PdfJbig2Coding(Cursor input, boolean huffman) throws PdfException {
        this.input = input;
        bits = huffman ? new PdfJbig2Bits(input) : null;
        mq = huffman ? null : PdfJbig2Arithmetic.open(input);
    }

    /** Reads an integer or OOB using the selected coding variant. / 선택한 부호 방식으로 정수 또는 OOB를 읽는다.
     * @param table field-specific Huffman table when selected / 허프만 방식에서 필드별 표
     * @param context field-specific arithmetic context when selected / 산술 방식에서 필드별 문맥
     * @return decoded integer or OOB / 해석한 정수 또는 OOB
     * @throws PdfException on an invalid code / 부호 오류 시
     */
    long integer(PdfJbig2Huffman table, IntegerContext context) throws PdfException {
        return bits == null ? context.decode(mq) : table.decode(bits);
    }

    /** Reads a required integer field in place of an optional OOB value. / 선택 OOB가 될 수 없는 필수 정수 필드를 읽는다.
     * @param table field-specific Huffman table when selected / 허프만 방식에서 필드별 표
     * @param context field-specific arithmetic context when selected / 산술 방식에서 필드별 문맥
     * @return decoded integer / 해석한 정수
     * @throws PdfException on OOB or an invalid code / OOB 또는 부호 오류 시
     */
    long required(PdfJbig2Huffman table, IntegerContext context) throws PdfException {
        long value = integer(table, context);
        if (value == PdfJbig2.OOB) {
            throw PdfLexer.error("Unexpected PDF JBIG2 out-of-band value", position());
        }
        return value;
    }

    /** Reports a source offset suitable for a field diagnostic. / 필드 진단에 적합한 원본 위치를 보고한다.
     * @return current byte offset / 현재 바이트 위치
     */
    int position() {
        return bits == null ? mq.position() : bits.position();
    }

    /** Aligns Huffman padding or checks the marker of the segment's arithmetic block. / 허프만 채움을 넘기거나 세그먼트의 산술 블록 표식을 확인한다.
     * @throws PdfException on trailing data or an unexpected marker / 뒤에 남은 데이터 또는 예상 밖의 표식 시
     */
    void finish() throws PdfException {
        if (bits == null) {
            PdfJbig2Arithmetic.finish(input, mq);
        } else {
            bits.align();
            if (input.remaining() != 0) {
                throw PdfLexer.error("Trailing data after PDF JBIG2 symbol fields", input.position);
            }
        }
    }
}
