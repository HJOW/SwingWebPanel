package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises Type 3 glyph resources, metrics and graphics scope. / Type 3 글리프 리소스·메트릭·그래픽 범위를 시험한다. */
public final class PdfType3FontTest {
    /** Creates Type 3 font tests. / Type 3 글꼴 시험을 만든다. */
    public PdfType3FontTest() {
    }

    /** Checks CharProcs, independent resources, rendering mode and width transformation. / CharProcs·독립 리소스·렌더링 모드·폭 변환을 확인한다.
     * @throws IOException on a fixture or rendering problem / 시험 자료 또는 그리기에 문제가 있을 때
     */
    public void testType3FontMatrixAndResources() throws IOException {
        BufferedImage image = PdfMeshTest.render(reference(true), 1);
        pixel(image, 5, 5, Color.BLUE, "d1 glyph inherits page ink");
        pixel(image, 13, 5, Color.WHITE, "unmapped character leaves no ink");
        pixel(image, 21, 5, Color.GREEN, "d0 glyph uses font-local form");
        pixel(image, 30, 5, Color.BLUE, "glyph colour does not escape to caller");
        pixel(image, 5, 14, Color.WHITE, "text rendering mode three is invisible for Type 3");
        pixel(image, 10, 14, Color.BLUE, "text rendering mode seven shows Type 3 glyphs");
        BufferedImage inherited = PdfMeshTest.render(reference(false), 1);
        pixel(inherited, 21, 5, Color.RED, "font without Resources uses page resources");
    }

    /** Checks d1 bounds, an inline stencil and nested colour suppression. / d1 경계·인라인 스텐실·중첩 색 무시를 확인한다.
     * @throws IOException on a fixture or rendering problem / 시험 자료 또는 그리기에 문제가 있을 때
     */
    public void testShapeOnlyBoundsAndStencil() throws IOException {
        String program = "500 0 0 0 200 200 d1 1 0 0 rg 0 0 100 400 re f /Mark Do "
                + "q 50 0 0 50 120 50 cm BI /W 1 /H 1 /BPC 1 /IM true /D [1 0] /F /AHx ID 80> EI Q";
        byte[] page = document(true, "0 0 1 rg BT /T 10 Tf 3 3 Td (A) Tj ET", program, "500 0 d0",
                "0 1 0 rg 350 0 20 180 re f");
        BufferedImage image = PdfMeshTest.render(page, 4);
        Check.equal(Color.BLUE.getRGB(), image.getRGB(20, 76 - 24), "d1 ignores a local colour");
        Check.equal(Color.WHITE.getRGB(), image.getRGB(20, 76 - 34), "d1 clips to its declared boundary");
        Check.equal(Color.BLUE.getRGB(), image.getRGB(27, 76 - 17), "image mask uses inherited colour");
        byte[] nested = document(true, "0 0 1 rg BT /T 10 Tf 3 3 Td (A) Tj ET",
                "500 0 0 0 200 200 d1 /Mark Do", "500 0 d0", "0 1 0 rg 0 0 200 200 re f");
        pixel(PdfMeshTest.render(nested, 1), 5, 5, Color.BLUE, "nested form cannot set a d1 glyph colour");
    }

    /** Rejects incorrect metrics, invalid d1 images and active CharProcs cycles. / 잘못된 메트릭·허용하지 않는 d1 이미지·활성 CharProcs 순환을 거부한다.
     * @throws IOException on an unexpected fixture error / 예상하지 않은 시험 자료 오류 시
     */
    public void testInvalidType3Programs() throws IOException {
        rejects("0 0 m 500 0 d0", "d0 or d1");
        rejects("500 1 d0", "glyph width");
        rejects("500 0 12 0 1 200 d1", "bounding box");
        rejects("500 0 d0 500 0 d0", "d0 or d1");
        rejects("500 0 d0 BT /T 10 Tf (A) Tj ET", "Cyclic PDF Type 3");
        rejects("500 0 0 0 200 200 d1 BI /W 1 /H 1 /BPC 8 /CS /G /F /AHx ID 00> EI", "shape-only PDF Type 3");
    }

    /** Checks that a knockout text object treats a multi-mark Type 3 glyph as one source. / 녹아웃 텍스트 객체가 여러 표시로 된 Type 3 글리프를 원본 하나로 처리하는지 확인한다.
     * @throws IOException on a fixture or rendering failure / 시험 자료 또는 그리기 실패 시
     */
    public void testType3GlyphHasOneKnockoutShape() throws IOException {
        String glyph = "500 0 d0 /Half gs 1 0 0 rg 0 0 300 200 re f 0 0 1 rg 100 0 200 200 re f";
        byte[] fixture = document(true, "BT /T 10 Tf 3 3 Td [(A) 700 (A)] TJ ET", glyph, "500 0 d0", "");
        BufferedImage image = PdfMeshTest.render(fixture, 1);
        pixel(image, 5, 5, new Color(255, 127, 127), "first glyph red region");
        pixel(image, 8, 5, new Color(255, 127, 127), "second glyph red region knocks out earlier blue");
        PdfTextRenderingTest.near(image, 11, 5, new Color(127, 63, 191), "blue and red portions composite within a glyph");
    }

    /** Builds a page with coloured and shape-only glyphs for reference rendering. / 참조 렌더링용 착색·모양 전용 글리프가 있는 쪽을 만든다.
     * @param local whether the Type 3 font has its own resource dictionary / Type 3 글꼴이 자체 리소스 사전을 가지는지 여부
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture output failure / 시험 자료 출력 실패 시
     */
    static byte[] reference(boolean local) throws IOException {
        return document(local, "0 0 1 rg BT /T 10 Tf 3 3 Td (ACB) Tj ET 29 4 2 2 re f "
                + "BT /T 10 Tf 3 12 Td 3 Tr (A) Tj 7 Tr 5 0 Td (A) Tj ET",
                "500 0 0 0 200 200 d1 0 0 200 200 re f", "500 0 d0 /Mark Do", "0 1 0 rg 0 0 200 200 re f");
    }

    /** Constructs one Type 3 fixture with independent page and font resources. / 독립 쪽 및 글꼴 리소스로 Type 3 시험 자료 하나를 구성한다.
     * @param local whether the font has its own resources / 글꼴에 자체 리소스가 있는지 여부
     * @param pageBody main page operators / 주 쪽 연산자
     * @param first first CharProcs operators / 첫 CharProcs 연산자
     * @param second second CharProcs operators / 둘째 CharProcs 연산자
     * @param formBody font-local form operators / 글꼴 지역 폼 연산자
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture output failure / 시험 자료 출력 실패 시
     */
    private static byte[] document(boolean local, String pageBody, String first, String second, String formBody) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /MediaBox [0 0 40 19] /Count 1 /Kids [3 0 R] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources"
                + " << /Font << /T 5 0 R >> /XObject << /Mark 8 0 R >> >> >>");
        int body = pdf.streamObject(4, "", PdfPageContentTest.ascii(pageBody));
        int type3 = pdf.object(5, 0, "<< /Type /Font /Subtype /Type3 /FontBBox [0 0 0 0]"
                + " /FontMatrix [.002 0 0 .002 .1 0] /FirstChar 65 /LastChar 67 /Widths [500 500 300]"
                + " /Encoding << /Type /Encoding /Differences [65 /one /two /missing] >>"
                + " /CharProcs << /one 6 0 R /two 7 0 R >>"
                + (local ? " /Resources << /Font << /T 5 0 R >> /ExtGState << /Half << /ca .5 >> >> /XObject << /Mark 9 0 R >> >>" : "") + " >>");
        int one = pdf.streamObject(6, "", PdfPageContentTest.ascii(first));
        int two = pdf.streamObject(7, "", PdfPageContentTest.ascii(second));
        String entries = " /Type /XObject /Subtype /Form /BBox [0 0 500 400]";
        int pageForm = pdf.streamObject(8, entries, PdfPageContentTest.ascii("1 0 0 rg 0 0 200 200 re f"));
        int fontForm = pdf.streamObject(9, entries, PdfPageContentTest.ascii(formBody));
        return PdfPageContentTest.complete(pdf, root, pages, page, body, type3, one, two, pageForm, fontForm);
    }

    /** Checks the rendering refusal and diagnostic from an invalid glyph. / 잘못된 글리프의 그리기 거부와 진단을 확인한다.
     * @param body bad CharProcs operators / 잘못된 CharProcs 연산자
     * @param message expected diagnostic substring / 기대 진단 일부
     * @throws IOException on unexpected fixture output failure / 예상하지 않은 시험 자료 출력 실패 시
     */
    private static void rejects(String body, String message) throws IOException {
        byte[] fixture = document(true, "BT /T 10 Tf 3 3 Td (A) Tj ET", body, "500 0 d0", "");
        try {
            PdfMeshTest.render(fixture, 1);
            Check.fail("accepted invalid Type 3 glyph");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), message, "Type 3 diagnostic");
        }
    }

    /** Compares a page pixel in PDF upward coordinates. / 위로 증가하는 PDF 좌표에서 쪽 화소를 비교한다.
     * @param image rendered 1× page / 렌더링한 1× 쪽
     * @param x page horizontal coordinate / 쪽 가로 좌표
     * @param y page vertical coordinate / 쪽 세로 좌표
     * @param color expected pixel colour / 기대 화소 색
     * @param message check description / 검사 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color color, String message) {
        Check.equal(color.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), message);
    }
}
