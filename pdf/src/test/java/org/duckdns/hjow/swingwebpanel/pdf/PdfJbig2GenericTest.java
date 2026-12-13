package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks T.88 template contexts, typical prediction and skipped pixels. / T.88 템플릿 문맥, 전형 예측과 건너뛰는 화소를 확인한다. */
public final class PdfJbig2GenericTest {
    /** Signed adaptive coordinates, including moved and overlapping sample positions. / 이동한 위치와 겹치는 위치가 있는 부호 좌표. */
    private static final String[] ADAPTIVE = { "fb0002fdff00fbfe", "f800", "04fe", "fefd" };
    /** Four short arithmetic streams terminated at their own bounds. / 자체 경계에서 각각 끝나는 짧은 산술 스트림 네 개. */
    private static final String[] ARITHMETIC = {
        "6c923a60a48fa745c3b7689ee2ffac",
        "6c923a60a48fa745c3b7689ee2ffac",
        "6c923a60a48fa745c3b7689ee24b7239ffac",
        "6c923a60a48fa745c3ffac"
    };
    /** PDF gray samples independently rendered by Poppler 26.11.0 for each template. / 각 템플릿에 대해 Poppler 26.11.0이 독립 렌더한 PDF 회색 샘플. */
    private static final String[] EXPECTED = {
        "b5b27fb5b27f680c7f680c7f2d717f2d717feefcffeefcff5b0c7f",
        "b3aeffb3aefff7d37ff7d37f3b6c7f3b6c7f6573ff6573ff916dff",
        "b329ff369bff7d69ffdb637f9a6f7f9a6f7f30cb7f30cb7f6fbdff",
        "b5eb7fb5eb7fb5eb7fb5eb7fb5eb7fb5eb7fb5eb7fd7dfff3b917f"
    };

    /** Creates tests for four generic arithmetic templates. / 일반 산술 템플릿 네 종류의 시험을 만든다. */
    public PdfJbig2GenericTest() {
    }

    /** Compares each template, moved adaptive pixels and predicted rows against independent bitmaps. / 각 템플릿과 이동 적응 화소 및 예측 행을 독립 비트맵과 대조한다.
     * @throws IOException if the fixture fails to decode / 시험 자료를 디코딩하지 못할 때
     */
    public void testGenericTemplatesWithMovedAdaptivePixels() throws IOException {
        // 서로 다른 네 템플릿의 유효한 컨텍스트와 행 예측 값을 검증한다.
        for (int template = 0; template < EXPECTED.length; template++) {
            byte[] input = PdfJpxTileSamplesTest.hex(ADAPTIVE[template] + ARITHMETIC[template]);
            PdfJbig2Bitmap result = decode(input, template, true, 17, 9);
            byte[] expected = PdfJpxTileSamplesTest.hex(EXPECTED[template]);
            byte[] actual = result.pdfSamples();
            Check.equal(27, actual.length, "three packed bytes for each of nine rows");
            // Poppler가 각 원본 화소의 셀 내부에서 표시한 샘플과 바이트 단위로 대조한다.
            for (int i = 0; i < expected.length; i++) {
                Check.equal(expected[i], actual[i], "template " + template + " byte " + i);
            }
        }
    }

    /** Checks the Annex H arithmetic region against its independently decoded MMR twin. / 부속서 H 산술 영역을 독립 디코딩한 같은 MMR 영역과 대조한다.
     * @throws Exception if the example or reference digest fails / 예제 또는 참조 다이제스트에 실패할 때
     */
    public void testAnnexHArithmeticGenericRegion() throws Exception {
        byte[] input = PdfJpxTileSamplesTest.hex("03fffdff02fefefe04eeed87fbcb2bffac");
        PdfJbig2MmrTest.checkAnnexHRegion(decode(input, 0, true, 54, 44));
    }

    /** Leaves skipped pixels zero and does not consume their decisions. / 건너뛸 화소를 0으로 두고 결정 부호를 소비하지 않는다.
     * @throws IOException if the arithmetic fixture cannot be decoded / 산술 시험 자료를 해석할 수 없을 때
     */
    public void testGenericSkipMaskKeepsArithmeticState() throws IOException {
        PdfJbig2Generic generic = new PdfJbig2Generic(3, new int[] { 2, -1 }, false, 0);
        byte[] input = PdfJpxTileSamplesTest.hex("ffac");
        PdfMqDecoder mq = new PdfMqDecoder(input, 0, input.length);
        byte[] states = generic.newContexts();
        PdfJbig2Bitmap skip = new PdfJbig2Bitmap(3, 1, true);
        skip.set(1, 0, 0);
        PdfJbig2Bitmap result = generic.decode(mq, states, 3, 1, skip);
        Check.equal(0, result.sample(0, 0), "the first bit is skipped without a context update");
        Check.equal(1, result.sample(1, 0), "the first decoded decision is used for the center pixel");
        Check.equal(0, result.sample(2, 0), "the final bit is skipped");
        Check.isTrue(states[0] != 0, "only the center decision updates its state");
        Check.equal(0, states[1], "skipping the last pixel leaves its previous-pixel context unused");
    }

    /** Rejects distorted template fields and skips that have the wrong shape. / 잘못된 템플릿 필드와 크기가 다른 건너뛰기 비트맵을 거부한다.
     * @throws IOException on an unexpected data read error / 예상 밖 데이터 읽기 오류 시
     */
    public void testRejectInvalidAdaptiveLocations() throws IOException {
        rejectAdaptive(0, new int[] { 2, -1 }, "template");
        rejectAdaptive(1, new int[] { 0, 0 }, "adaptive pixel");
        rejectAdaptive(2, new int[] { -1, 1 }, "adaptive pixel");
        PdfJbig2Generic generic = new PdfJbig2Generic(3, new int[] { 2, -1 }, false, 0);
        byte[] input = PdfJpxTileSamplesTest.hex("ffac");
        PdfMqDecoder mq = new PdfMqDecoder(input, 0, input.length);
        try {
            generic.decode(mq, generic.newContexts(), 3, 1, new PdfJbig2Bitmap(3, 2, false));
            Check.fail("Accepted a mismatched JBIG2 skip bitmap");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "skip bitmap", "wrong skip region diagnostic");
        }
    }

    /** Decodes a standalone generic template and arithmetic payload. / 독립 일반 영역 템플릿과 산술 본문을 해석한다.
     * @param input adaptive coordinates followed by arithmetic bytes / 적응 좌표와 그 뒤의 산술 바이트
     * @param template generic template number / 일반 영역 템플릿 번호
     * @param typical whether to enable typical row prediction / 전형 행 예측을 사용하는지 여부
     * @param width expected width / 기대 너비
     * @param height expected height / 기대 높이
     * @return decoded bitmap / 해석한 비트맵
     * @throws IOException on invalid data or failed decoding / 잘못된 데이터 또는 디코딩 실패 시
     */
    private static PdfJbig2Bitmap decode(byte[] input, int template, boolean typical, int width, int height) throws IOException {
        Cursor payload = PdfJbig2PageTest.payload(39, input);
        PdfJbig2Generic generic = PdfJbig2Generic.read(payload, template, typical);
        PdfMqDecoder decoder = new PdfMqDecoder(payload.bytes, payload.position, payload.remaining());
        return generic.decode(decoder, generic.newContexts(), width, height, null);
    }

    /** Verifies rejection of an invalid template selection or adaptive position. / 잘못된 템플릿 선택 또는 적응 위치의 거부를 검증한다.
     * @param template generic template number / 일반 영역 템플릿 번호
     * @param offsets supplied adaptive coordinates / 제공한 적응 좌표
     * @param diagnostic expected error text / 기대 오류 텍스트
     */
    private static void rejectAdaptive(int template, int[] offsets, String diagnostic) {
        try {
            new PdfJbig2Generic(template, offsets, true, 0);
            Check.fail("Accepted an invalid JBIG2 generic template");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "generic template diagnostic");
        }
    }
}
