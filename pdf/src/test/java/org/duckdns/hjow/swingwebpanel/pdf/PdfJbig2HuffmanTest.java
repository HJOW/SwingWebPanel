package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Huffman.Line;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises transmitted tables and canonical prefix decoding. / 전송 표와 정준 접두어 해석을 시험한다. */
public final class PdfJbig2HuffmanTest {
    /** Table B.1 encoded as a type 53 payload in the normative Annex B.4 example. / 부속서 B.4 예에서 유형 53 본문으로 인코딩한 표 B.1. */
    private static final String TABLE_A = "42000000000001011049238180";
    /** One four-value signed range, two escape ranges and an out-of-band code. / 부호 있는 네 값의 범위, 바깥 범위 두 개와 OOB 부호. */
    private static final String SIGNED_TABLE = "13fffffffe000000026fc0";

    /** Creates tests for the JBIG2 Huffman engine. / JBIG2 허프만 엔진의 시험을 만든다. */
    public PdfJbig2HuffmanTest() {
    }

    /** Checks the exact codes and range endpoints from the transmitted Table B.1 example. / 전송한 표 B.1 예제의 정확한 부호와 범위 끝을 확인한다.
     * @throws IOException if the example cannot be decoded / 예제를 디코딩할 수 없을 때
     */
    public void testAnnexBTransmittedTable() throws IOException {
        PdfJbig2Huffman table = table(TABLE_A);
        PdfJbig2Bits bits = words("00000" + "01111" + "1000000000" + "1011111111"
                + "1100000000000000000" + "1101111111111111111" + "11111111111111111111111111111111111");
        long[] expected = { 0, 15, 16, 271, 272, 65807, 4295033103L };
        // 총 7개 접두어와 접미 범위의 양 끝에서 얻은 값을 대조한다.
        for (long value : expected) {
            Check.equal(value, table.decode(bits), "Annex B table example decodes " + value);
        }
    }

    /** Checks signed range endpoints, lower subtraction and the independent out-of-band value. / 부호 범위 끝값, 낮은 범위의 뺄셈과 독립 OOB 값을 확인한다.
     * @throws IOException if the custom table cannot be decoded / 사용자 표를 디코딩하지 못할 때
     */
    public void testSignedAndOutOfBandRanges() throws IOException {
        PdfJbig2Huffman table = table(SIGNED_TABLE);
        PdfJbig2Bits bits = words("000011" + "10011111111111111111111111111111111"
                + "10111111111111111111111111111111111" + "110");
        Check.equal(-2, table.decode(bits), "signed range begins at its lower bound");
        Check.equal(1, table.decode(bits), "signed range covers its upper endpoint");
        Check.equal(-4294967298L, table.decode(bits), "lower escape subtracts an unsigned 32-bit suffix");
        Check.equal(4294967297L, table.decode(bits), "upper escape adds an unsigned 32-bit suffix");
        Check.equal(PdfJbig2Huffman.OOB, table.decode(bits), "OOB stays outside all mathematical ranges");
    }

    /** Compiles canonical assignments longer than machine integers without truncating their prefix. / 정수 기본형보다 긴 정준 접두어를 잘라내지 않고 컴파일한다.
     * @throws IOException if an encoded code cannot be decoded / 인코딩한 부호를 디코딩하지 못할 때
     */
    public void testLongestEncodedPrefix() throws IOException {
        Line[] lines = { new Line(255, 0, 19, false), new Line(1, 0, 20, false) };
        PdfJbig2Huffman table = new PdfJbig2Huffman(lines, 0);
        char[] zeros = new char[254];
        Arrays.fill(zeros, '0');
        PdfJbig2Bits input = words("1" + new String(zeros) + "0");
        Check.equal(19, table.decode(input), "255-bit prefix keeps its leading one");
        Check.equal(20, table.decode(input), "short prefix follows the long code in a shared bitstream");
    }

    /** Restores byte alignment for a bounded raw bitmap or arithmetic member. / 한정 원시 비트맵 또는 산술 멤버를 읽기 위해 바이트 정렬을 복원한다.
     * @throws IOException if the alignment fixture cannot be read / 정렬 시험 자료를 읽을 수 없을 때
     */
    public void testAlignAndBoundedMember() throws IOException {
        byte[] payload = PdfJpxTileSamplesTest.hex("e044a062");
        PdfJbig2Bits bits = new PdfJbig2Bits(PdfJbig2PageTest.payload(53, payload));
        Check.equal(0, bits.read(0), "zero-bit fields do not consume the first byte");
        Check.equal(7, bits.read(3), "first field occupies the high bits");
        try {
            bits.take(1);
            Check.fail("Accepted an unaligned byte member");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "Unaligned", "byte member alignment diagnostic");
        }
        bits.align();
        Cursor member = bits.take(2);
        Check.equal(0x44a0, member.read(2), "raw member sees only its bounded bytes");
        Check.equal(0x62, bits.read(8), "reader resumes at the next aligned field");
        Check.equal(0, member.remaining(), "nested member leaves no remaining bytes");
    }

    /** Rejects damaged table fields, overloaded trees and undefined input codes. / 손상 표 필드, 과밀 트리와 정의되지 않은 입력 부호를 거부한다.
     * @throws IOException on unexpected fixture failures / 예상 밖 시험 자료 실패 시
     */
    public void testHuffmanFormatErrors() throws IOException {
        rejectTable("c2000000000001011049238180", "bounds or flags");
        rejectTable("42000000000000000049238180", "bounds or flags");
        rejectTable("42000000000001011049", "Huffman field");
        rejectTable(TABLE_A + "00", "Extra bytes");
        try {
            Line fixed = new Line(1, 0, 1, false);
            new PdfJbig2Huffman(new Line[] { fixed, fixed, fixed }, 0);
            Check.fail("Accepted an oversubscribed JBIG2 Huffman table");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "Oversubscribed", "canonical code limit diagnostic");
        }
        rejectCode(table(SIGNED_TABLE), "111", "Unassigned");
        rejectCode(table(SIGNED_TABLE), "100", "Huffman field");
    }

    /** Parses one hexadecimal custom table fixture. / 16진수 사용자 표 시험 자료 하나를 해석한다.
     * @param hex table bytes in hexadecimal / 16진수의 표 바이트
     * @return compiled table / 컴파일한 표
     * @throws IOException if the table cannot be read / 표를 읽지 못할 때
     */
    private static PdfJbig2Huffman table(String hex) throws IOException {
        return PdfJbig2Huffman.read(PdfJbig2PageTest.payload(53, PdfJpxTileSamplesTest.hex(hex)));
    }

    /** Opens a bit reader for the stated binary code words. / 명시한 이진 부호어의 비트 리더를 연다.
     * @param bitString concatenated code bits / 이어 붙인 부호 비트
     * @return bounded bit reader / 한정 비트 리더
     * @throws IOException if the test range cannot be framed / 시험 구간의 틀을 만들지 못할 때
     */
    static PdfJbig2Bits words(String bitString) throws IOException {
        return new PdfJbig2Bits(PdfJbig2PageTest.payload(53, PdfFaxTest.packed(bitString)));
    }

    /** Verifies rejection of invalid transmitted table data. / 잘못된 전송 표 데이터의 거부를 확인한다.
     * @param encoded hexadecimal table payload / 16진수 표 본문
     * @param expected expected message fragment / 기대 메시지 조각
     * @throws IOException on unexpected fixture failure / 예상 밖 시험 자료 실패 시
     */
    private static void rejectTable(String encoded, String expected) throws IOException {
        try {
            table(encoded);
            Check.fail("Accepted an invalid PDF JBIG2 Huffman table");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), expected, "invalid table diagnostic");
        }
    }

    /** Verifies rejection of an invalid or incomplete Huffman code. / 잘못되었거나 불완전한 허프만 부호의 거부를 확인한다.
     * @param table compiled Huffman code table / 컴파일한 허프만 부호 표
     * @param words leading bits of the invalid code / 잘못된 부호의 선행 비트
     * @param expected expected message fragment / 기대 메시지 조각
     * @throws IOException on unexpected fixture failure / 예상 밖 시험 자료 실패 시
     */
    private static void rejectCode(PdfJbig2Huffman table, String words, String expected) throws IOException {
        try {
            table.decode(words(words));
            Check.fail("Accepted an invalid PDF JBIG2 Huffman code");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), expected, "invalid code diagnostic");
        }
    }
}
