package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies uncoloured tiling fills, line outlines and stencil colour rules. / 무색 타일 채우기, 획 외곽선과 스텐실 색 규칙을 확인한다. */
public final class PdfPatternStencilTest {

    /** Creates the stencil pattern tests. / 스텐실 패턴 시험을 만든다. */
    public PdfPatternStencilTest() {
    }

    /** Checks caller colour, cell opacity and colour inheritance through a form. / 호출자 색, 셀 불투명도와 폼을 거치는 색 상속을 확인한다.
     * @throws Exception if drawing fails / 그리기에 실패했을 때
     */
    public void testStencilColourOpacityAndForm() throws Exception {
        BufferedImage image = render("q /Half gs 0 0 2 4 re f Q /Shape Do",
                "2 0 1 4 re f", "/U cs 1 0 0 /P scn 0 0 8 4 re f "
                + "q /Outer gs 0 0 1 /P scn 8 0 8 4 re f Q "
                + "0 1 0 /P scn 16 0 8 4 re f 0 0 0 rg 24 0 4 4 re f");
        pixel(image, 1, 2, new Color(255, 127, 127), "half-opacity red cell mark");
        pixel(image, 2, 2, Color.RED, "nested form inherits stencil colour");
        pixel(image, 3, 2, Color.WHITE, "pattern gap stays unpainted");
        pixel(image, 9, 2, new Color(191, 191, 255), "outer and inner opacity multiply");
        pixel(image, 10, 2, new Color(127, 127, 255), "form mark uses the caller's paint opacity");
        pixel(image, 18, 2, Color.GREEN, "new stencil colour and opacity after restore");
        pixel(image, 25, 2, Color.BLACK, "solid colour replaces current pattern");
    }

    /** Checks stroked shapes with a positive width and a one-pixel hairline. / 양의 굵기와 한 화소 세선을 사용하는 획 도형을 확인한다.
     * @throws Exception if drawing fails / 그리기에 실패했을 때
     */
    public void testStencilStrokeAndHairline() throws Exception {
        BufferedImage image = render("0 0 2 4 re f", "",
                "/U CS 0 1 0 /P SCN 4 w 2 12 m 28 12 l S 0 w 2 17.5 m 28 17.5 l S");
        pixel(image, 4, 12, Color.GREEN, "pattern inside a stroke outline");
        pixel(image, 7, 12, Color.WHITE, "stroke pattern gap");
        pixel(image, 4, 9, Color.WHITE, "outside the stroke outline");
        pixel(image, 4, 17, Color.GREEN, "one device-pixel patterned hairline");
        pixel(image, 4, 16, Color.WHITE, "hairline does not fill its neighbour");
    }

    /** Rejects colour changes in the stencil, including changes made from a referenced form. / 참조 폼을 포함해 스텐실 안에서 색을 바꾸는 작업을 거부한다.
     * @throws Exception on unexpected failure / 예상 밖 실패 시
     */
    public void testStencilProhibitsColourOperations() throws Exception {
        reject("0 0 1 rg 0 0 4 4 re f", "", "/U cs 1 0 0 /P scn", "Colour operator");
        reject("/Shape Do", "0 g 0 0 4 4 re f", "/U cs 1 0 0 /P scn", "Colour operator");
        reject("/Bad gs", "", "/U cs 1 0 0 /P scn", "Colour graphics state");
        reject("/RelativeColorimetric ri", "", "/U cs 1 0 0 /P scn", "Colour operator");
        reject("0 0 4 4 re f", "", "/Pattern cs /P scn", "PaintType does not match");
    }

    /** Creates a page whose uncoloured pattern can call its own form. / 자체 폼을 호출할 수 있는 무색 패턴을 가진 쪽을 만든다.
     * @param cell content inside the pattern / 패턴 내부의 콘텐츠
     * @param form nested form operators / 중첩 폼의 연산자
     * @param operators main page operators / 주 쪽 연산자
     * @return rendered first page / 그린 첫 쪽
     * @throws IOException on parsing or drawing errors / 해석 또는 그리기 오류 시
     */
    private static BufferedImage render(String cell, String form, String operators) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 32 20] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources"
                + " << /ColorSpace << /U [/Pattern /DeviceRGB] >> /Pattern << /P 5 0 R >> /ExtGState << /Outer << /ca .5 >> >> >> >>");
        int content = fixture.streamObject(4, "", PdfPageContentTest.ascii(operators));
        int pattern = fixture.streamObject(5, "/Type /Pattern /PatternType 1 /PaintType 2 /TilingType 1"
                + " /BBox [0 0 4 4] /XStep 4 /YStep 4 /Resources << /XObject << /Shape 6 0 R >>"
                + " /ExtGState << /Half << /ca .5 >> /Bad << /OP true >> >> >>", PdfPageContentTest.ascii(cell));
        int shape = fixture.streamObject(6, "/Subtype /Form /BBox [0 0 4 4] /Resources << >>", PdfPageContentTest.ascii(form));
        PdfFile file = PdfPageContentTest.document(fixture, root, pages, page, content, pattern, shape);
        try {
            return new PdfPageRenderer(file).render(0, 1);
        } finally {
            file.close();
        }
    }

    /** Checks a rendered pixel in PDF's lower-left coordinates. / PDF 왼쪽 아래 좌표로 그린 화소 하나를 확인한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal pixel / 가로 화소
     * @param y vertical pixel from the bottom / 아래쪽 기준 세로 화소
     * @param expected expected opaque colour / 기대하는 불투명 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color expected, String detail) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), detail);
    }

    /** Verifies invalid stencil drawing fails with a typed diagnostic. / 잘못된 스텐실 그리기가 유형 있는 진단으로 실패함을 확인한다.
     * @param cell pattern operations / 패턴 연산
     * @param form form operations / 폼 연산
     * @param selection page pattern selection / 쪽 패턴 선택
     * @param diagnostic expected diagnostic fragment / 기대하는 진단 일부
     * @throws IOException on unexpected failure / 예상 밖 실패 시
     */
    private static void reject(String cell, String form, String selection, String diagnostic) throws IOException {
        try {
            render(cell, form, selection + " 0 0 4 4 re f");
            Check.fail("Invalid uncoloured pattern accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "stencil pattern failure category");
            Check.contains(e.getMessage(), diagnostic, "stencil pattern failure diagnostic");
        }
    }
}
