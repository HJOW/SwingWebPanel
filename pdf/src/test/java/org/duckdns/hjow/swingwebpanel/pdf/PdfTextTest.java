package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies PDF text positioning through the page rendering entry point. / 쪽 렌더링 진입점에서 PDF 텍스트 위치를 검증한다. */
public final class PdfTextTest {
    /** Creates text rendering tests. / 텍스트 렌더링 시험을 만든다. */
    public PdfTextTest() {
    }

    /** Verifies AFM, adjusted, spaced and explicitly declared glyph advances. / AFM·조정·간격·명시 글리프 전진 폭을 검증한다.
     * @throws IOException on fixture or rendering errors / 시험 자료 또는 렌더링 오류 시
     */
    public void testTextMatricesSpacingAndDeclaredWidths() throws IOException {
        BufferedImage image = PdfMeshTest.render(spacingDocument(), 4);
        gap(image, 0, 55, 62, 9.6, "Courier AFM advance");
        gap(image, 0, 55, 45, 13.6, "TJ extra four points");
        gap(image, 0, 55, 28, 23.36, "Tc and Tw are scaled by Tz");
        Check.equal(1, starts(image, 65, 111, 61).size(), "single quote paints following line");
        gap(image, 65, 111, 44, 12.6, "double quote sets Tc and uses the inherited font size");
        gap(image, 65, 111, 27, 16, "T* uses TL, and the declared Widths entry overrides AFM");
        List<Integer> visible = starts(image, 65, 111, 8);
        Check.equal(1, visible.size(), "invisible text contributes no painted glyph");
        Check.isTrue(visible.get(0).intValue() >= 77 * 4, "invisible text still advances the matrix");
    }

    /** Checks that a real transform is applied to both glyph shapes and advances. / 글리프 모양과 전진에 실제 변환을 적용하는지 확인한다.
     * @throws IOException on fixture or rendering errors / 시험 자료 또는 렌더링 오류 시
     */
    public void testRotatedTextWithRiseAndPageTransform() throws IOException {
        BufferedImage image = PdfMeshTest.render(document("q 1 0 0 1 30 4 cm BT /C 16 Tf 3 Ts 0 1 -1 0 12 5 Tm (HH) Tj ET Q"), 4);
        List<Integer> rows = new ArrayList<Integer>();
        boolean previous = false;
        // 회전한 글리프 두 개의 세로 띠를 찾아 전진 폭을 비교한다.
        for (int y = 0; y < 36 * 4; y++) {
            boolean painted = false;
            // 상승량을 포함한 회전 방향에서 글리프의 잉크를 찾는다.
            for (int x = 25 * 4; x < 40 * 4; x++) {
                painted |= (image.getRGB(x, image.getHeight() - y - 1) & 255) < 128;
            }
            if (painted && !previous) {
                rows.add(Integer.valueOf(y));
            }
            previous = painted;
        }
        Check.equal(2, rows.size(), "rotated glyph count");
        Check.isTrue(Math.abs(rows.get(1).intValue() - rows.get(0).intValue() - 9.6 * 4) <= 1, "rotated text advance");
    }

    /** Rejects invalid text-object structure and unbounded string glyph work. / 잘못된 텍스트 객체 구조와 무제한 문자열 글리프 작업을 거부한다.
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    public void testMalformedTextAndGlyphBudget() throws IOException {
        reject("BT BT", "Nested PDF text object");
        reject("BT /C 16 Tf (H) Tj", "Unclosed PDF text object");
        reject("(H) Tj", "outside a text object");
        StringBuilder excessive = new StringBuilder("BT /C 16 Tf (");
        // 한 개의 큰 문자열로 연산자 한도와 별개인 글리프 한도를 넘긴다.
        for (int i = 0; i <= 65536; i++) {
            excessive.append('H');
        }
        reject(excessive.append(") Tj ET").toString(), "page glyph budget");
    }

    /** Builds the mixed text-positioning document used by the reference check. / 참조 검증에 사용하는 혼합 텍스트 위치 지정 문서를 만든다.
     * @return complete PDF bytes / 완성한 PDF 바이트
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    static byte[] spacingDocument() throws IOException {
        return document("BT /C 16 Tf 1 0 0 1 8 62 Tm (HH) Tj 0 -17 TD [(H) -250 (H)] TJ"
                + " 1 0 0 1 8 28 Tm 2 Tc 6 Tw 80 Tz (H H) Tj ET"
                + " BT /Stat gs 0 Tc 0 Tw 100 Tz 17 TL 1 0 0 1 68 78 Tm (H) ' 6 3 (HH) \""
                + " T* /W 16 Tf 0 Tc (HH) Tj ET"
                + " BT /C 16 Tf 1 0 0 1 68 8 Tm 3 Tr (H) Tj 0 Tr (H) Tj ET");
    }

    /** Checks the diagnostic of a malformed text stream. / 형식이 잘못된 텍스트 스트림의 진단을 확인한다.
     * @param content PDF drawing operators / PDF 그리기 연산자
     * @param diagnostic expected failure description / 예상 실패 설명
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    private static void reject(String content, String diagnostic) throws IOException {
        try {
            PdfMeshTest.render(document(content), 1);
            Check.fail("accepted invalid PDF text");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), diagnostic, "PDF text diagnostic");
        }
    }

    /** Builds a page with two simple font choices and a graphics-state font. / 두 단순 글꼴과 그래픽 상태 글꼴이 있는 쪽을 만든다.
     * @param content drawing command stream / 그리기 명령 스트림
     * @return complete PDF bytes / 완성한 PDF 바이트
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    private static byte[] document(String content) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 120 80] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Resources << /Font << /C 5 0 R /W 6 0 R >> /ExtGState << /Stat << /Font [5 0 R 16] >> >> >> >>");
        int stream = pdf.streamObject(4, "", PdfPageContentTest.ascii(content));
        int standard = pdf.object(5, 0, "<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>");
        int spacing = pdf.object(6, 0, "<< /Type /Font /Subtype /Type1 /BaseFont /Courier /FirstChar 72 /LastChar 72 /Widths [1000] >>");
        return PdfPageContentTest.complete(pdf, root, pages, page, stream, standard, spacing);
    }

    /** Checks the separation of two identical glyph outlines in one line. / 한 행의 동일 글리프 외곽선 두 개 사이의 거리를 확인한다.
     * @param image rendered at four pixels per point / 포인트당 네 화소로 그린 이미지
     * @param left start of sampled columns in points / 포인트 단위 시작 샘플 열
     * @param right end of sampled columns in points / 포인트 단위 끝 샘플 열
     * @param baseline sampled line baseline in points / 포인트 단위 샘플 행 기준선
     * @param points expected separation in points / 포인트 단위 예상 거리
     * @param detail description for a failed check / 검사 실패에 사용할 설명
     */
    private static void gap(BufferedImage image, int left, int right, int baseline, double points, String detail) {
        List<Integer> glyphs = starts(image, left, right, baseline);
        Check.equal(2, glyphs.size(), detail + " glyph count");
        double gap = glyphs.get(1).intValue() - glyphs.get(0).intValue();
        Check.isTrue(Math.abs(gap - points * 4) <= 1, detail + " expected " + points * 4 + " pixels but found " + gap);
    }

    /** Finds ink starts for solid H glyphs within one text line. / 텍스트 한 행에서 단색 H 글리프의 잉크 시작을 찾는다.
     * @param image rendered at four pixels per point / 포인트당 네 화소로 그린 이미지
     * @param left start of sampled columns in points / 포인트 단위 시작 샘플 열
     * @param right end of sampled columns in points / 포인트 단위 끝 샘플 열
     * @param baseline sampled line baseline in points / 포인트 단위 샘플 행 기준선
     * @return leftmost pixel for each glyph / 글리프마다 가장 왼쪽 화소
     */
    private static List<Integer> starts(BufferedImage image, int left, int right, int baseline) {
        List<Integer> starts = new ArrayList<Integer>();
        boolean previous = false;
        // 세로 획과 가로획을 같은 열에 투영해 글리프 사이의 틈을 찾는다.
        for (int x = left * 4; x < right * 4; x++) {
            boolean painted = false;
            // 각 글리프의 기준선부터 대문자 높이까지를 조사한다.
            for (int y = baseline * 4; y < (baseline + 13) * 4; y++) {
                painted |= (image.getRGB(x, image.getHeight() - y - 1) & 255) < 128;
            }
            if (painted && !previous) {
                starts.add(Integer.valueOf(x));
            }
            previous = painted;
        }
        return starts;
    }
}
