package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the run-length Huffman representation of text region symbol codes. / 문자 영역 심벌 부호의 반복 길이 허프만 표현을 확인한다. */
public final class PdfJbig2SymbolCodesTest {
    /** The 32-symbol example with the missing zero byte restored from the declared run lengths. / 선언한 반복 길이에 맞춰 누락된 0 바이트를 복구한 32심벌 예. */
    private static final String EXAMPLE = "50033532530000000000000000000000350f8b309eb85f1dd28300";

    /** Creates symbol code tests. / 심벌 부호 시험 사례를 만든다. */
    public PdfJbig2SymbolCodesTest() {
    }

    /** Reads the published table then checks every assigned canonical identifier in source order. / 발행한 표를 읽고 원본 순서대로 모든 할당 정준 식별자를 확인한다.
     * @throws IOException on unexpected stream errors / 예상 밖 스트림 오류 시
     */
    public void testPublishedRunLengthExample() throws IOException {
        Cursor cursor = payload(EXAMPLE + "ff71cf5d8456789f5fffef76be33ad9f3e57dfc0");
        PdfJbig2Bits bits = new PdfJbig2Bits(cursor);
        PdfJbig2Huffman symbols = PdfJbig2SymbolCodes.read(bits, 32);
        Check.equal(20, cursor.remaining(), "symbol codes begin at next byte");
        int[] ids = {3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31};
        // 길이 0인 ID를 누락한 상태에서도 나머지 부호가 원래 번호를 반환해야 한다.
        for (int id : ids) {
            Check.equal(id, (int) symbols.decode(bits), "published symbol ID " + id);
        }
        bits.align();
        Check.equal(0, cursor.remaining(), "end of the concatenated identifier codes");
    }

    /** Checks the longest zero run and rejects runs beyond the available symbols. / 가장 긴 0 반복을 확인하고 심벌 수를 넘는 반복을 거부한다.
     * @throws IOException on unexpected stream errors / 예상 밖 스트림 오류 시
     */
    public void testLongZeroRunAndInvalidRepeat() throws IOException {
        StringBuilder header = new StringBuilder();
        // 길이 1과 긴 0 반복에 각각 한 비트 접두어를 부여한다.
        for (int code = 0; code < 35; code++) {
            header.append(code == 1 || code == 34 ? "0001" : "0000");
        }
        byte[] raw = PdfFaxTest.packed(header.toString() + "1111111100" + "00" + "01000000");
        PdfJbig2Bits bits = new PdfJbig2Bits(PdfJbig2PageTest.payload(16, raw));
        PdfJbig2Huffman symbols = PdfJbig2SymbolCodes.read(bits, 140);
        Check.equal(138, (int) symbols.decode(bits), "identifier after 138 omitted lengths");
        Check.equal(139, (int) symbols.decode(bits), "second identifier after the long run");
        expectFailure(raw, 137, "exceeds its dictionary");
        header.setLength(0);
        // 첫 부호에서 직전 길이를 복사하려 해도 복사할 값이 없다.
        for (int code = 0; code < 35; code++) {
            header.append(code == 32 ? "0001" : "0000");
        }
        expectFailure(PdfFaxTest.packed(header.toString() + "000"), 3, "Missing previous");
    }

    /** Reads a bounded symbol code payload from fixture bytes. / 시험 바이트에서 범위를 제한한 심벌 부호 본문을 읽는다.
     * @param data hexadecimal bytes / 16진수 바이트
     * @return bounded cursor / 범위가 있는 커서
     * @throws IOException on unexpected segment errors / 예상 밖 세그먼트 오류 시
     */
    private static Cursor payload(String data) throws IOException {
        return PdfJbig2PageTest.payload(16, PdfJpxTileSamplesTest.hex(data));
    }

    /** Checks malformed run length data. / 잘못된 반복 길이 데이터를 확인한다.
     * @param raw packed run lengths / 압축한 반복 길이
     * @param count number of input symbols / 입력 심벌 개수
     * @param diagnostic expected diagnostic fragment / 기대 진단 조각
     * @throws IOException on unexpected stream errors / 예상 밖 스트림 오류 시
     */
    private static void expectFailure(byte[] raw, int count, String diagnostic) throws IOException {
        try {
            PdfJbig2SymbolCodes.read(new PdfJbig2Bits(PdfJbig2PageTest.payload(16, raw)), count);
            Check.fail("Accepted malformed symbol code runs");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "symbol code diagnostic");
        }
    }
}
