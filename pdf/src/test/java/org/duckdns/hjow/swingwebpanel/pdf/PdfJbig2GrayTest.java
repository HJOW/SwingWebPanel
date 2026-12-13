package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies halftone indices read from Gray-coded MMR and arithmetic planes. / Gray 부호 MMR 및 산술 평면에서 읽은 하프톤 색인을 검증한다. */
public final class PdfJbig2GrayTest {
    /** MMR planes of the 8-by-9 grid in Annex H segment 6. / 부속서 H 세그먼트 6의 8×9 격자 MMR 평면. */
    static final String MMR = "aaaaaaaa8008008036d5556b5ad40040042ee952d2d2d28aa54a00200223e09524b4928a4a925492d24a292a4940040040";
    /** Arithmetic planes of the same 8-by-9 grid in Annex H segment 13. / 부속서 H 세그먼트 13의 같은 8×9 격자 산술 평면. */
    static final String ARITHMETIC = "87cb821e66a414eb3c4a15faccd6f3b16f4cedbfa7bfffac";

    /** Creates the gray plane test cases. / 회색조 평면 시험 사례를 만든다. */
    public PdfJbig2GrayTest() {
    }

    /** Checks every published index and the last byte of both Annex H encodings. / 부속서 H 두 부호의 모든 발행 색인과 마지막 바이트를 확인한다.
     * @throws IOException on unexpected decode failures / 예상 밖 디코딩 실패 시
     */
    public void testAnnexHGrayIndices() throws IOException {
        String[] sources = {MMR, ARITHMETIC};
        int[] templates = {-1, 1};
        // 두 가지 부호 방식은 같은 격자 색인을 복원해야 한다.
        for (int i = 0; i < sources.length; i++) {
            Cursor input = payload(sources[i]);
            int[] indices = PdfJbig2Gray.read(input, 8, 9, 16, templates[i], null, new PdfJbig2Work());
            Check.equal(72, indices.length, "grid size");
            Check.equal(0, input.remaining(), "end of final plane");
            // 부속서 H의 단계 n에서 각 색인은 행과 열의 합으로 주어진다.
            for (int cell = 0; cell < indices.length; cell++) {
                Check.equal(cell / 8 + cell % 8, indices[cell], "Annex H pattern index at cell " + cell);
            }
        }
    }

    /** Checks an independently encoded three-level grid with a checkerboard skip bitmap. / 바둑판 생략 비트맵과 함께 별도 부호화한 세 단계 격자를 확인한다.
     * @throws IOException on unexpected decode failures / 예상 밖 디코딩 실패 시
     */
    public void testArithmeticSkipAndSinglePattern() throws IOException {
        PdfJbig2Bitmap skip = new PdfJbig2Bitmap(4, 3, false);
        int[] expected = {0, 1, 0, 2, 2, 0, 1, 0, 0, 2, 0, 1};
        // 절반의 결정은 부호 본문에 없으므로 희소 격자의 위치를 같은 마스크로 지정한다.
        for (int i = 0; i < expected.length; i++) {
            skip.set(i % 4, i / 4, (i % 4 + i / 4 + 1) & 1);
        }
        int[] decoded = PdfJbig2Gray.read(payload("0ecfffac"), 4, 3, 3, 2, skip, new PdfJbig2Work());
        int[] singleton = PdfJbig2Gray.read(payload(""), 4, 3, 1, -1, null, new PdfJbig2Work());
        // 생략한 위치를 포함한 모든 색인과 무평면 사전의 묵시적 색인 0을 확인한다.
        for (int i = 0; i < expected.length; i++) {
            Check.equal(expected[i], decoded[i], "sparse index " + i);
            Check.equal(0, singleton[i], "single-pattern index " + i);
        }
    }

    /** Rejects indices beyond the available patterns and a trailing byte after the final EOFB. / 사용 가능한 패턴을 넘는 색인과 마지막 EOFB 뒤의 바이트를 거부한다.
     * @throws IOException on unexpected stream errors / 예상 밖 스트림 오류 시
     */
    public void testInvalidGrayLevelAndTrailingBytes() throws IOException {
        expectFailure(MMR, 15, "exceeds its pattern dictionary");
        expectFailure(MMR + "00", 16, "Trailing data");
    }

    /** Provides an input confined to the bit plane payload. / 비트 평면 본문으로 구간을 제한한 입력을 제공한다.
     * @param hex bit planes in hexadecimal / 16진수 비트 평면
     * @return bounded byte cursor / 한정된 바이트 커서
     * @throws IOException on unexpected segment errors / 예상 밖 세그먼트 오류 시
     */
    private static Cursor payload(String hex) throws IOException {
        return PdfJbig2PageTest.payload(16, PdfJpxTileSamplesTest.hex(hex));
    }

    /** Checks malformed MMR planes. / 형식이 잘못된 MMR 평면을 확인한다.
     * @param hex bit planes in hexadecimal / 16진수 비트 평면
     * @param count dictionary pattern count / 사전 패턴 개수
     * @param diagnostic expected diagnostic fragment / 기대 진단 메시지 조각
     * @throws IOException on unexpected segment errors / 예상 밖 세그먼트 오류 시
     */
    private static void expectFailure(String hex, int count, String diagnostic) throws IOException {
        try {
            PdfJbig2Gray.read(payload(hex), 8, 9, count, -1, null, new PdfJbig2Work());
            Check.fail("Accepted malformed gray planes");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "gray plane diagnostic");
        }
    }
}
