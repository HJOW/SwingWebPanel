package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks nonrepeating shading patterns and gradients inside tiling cells. / 비반복 음영 패턴과 타일 셀 안의 그라데이션을 검증한다. */
public final class PdfShadingPatternTest {

    /** Creates the shading pattern tests. / 음영 패턴 시험을 만든다. */
    public PdfShadingPatternTest() {
    }

    /** Checks pattern background outside the BBox and internal and outer alpha. / BBox 밖 패턴 배경과 내부·외부 알파를 확인한다.
     * @throws Exception when drawing fails / 그리기에 실패했을 때
     */
    public void testPatternBackgroundAndExtGState() throws Exception {
        BufferedImage image = render(fixture());
        pixel(image, 4, 10, Color.WHITE, "painting shape still clips the background");
        pixel(image, 7, 10, new Color(127, 255, 127), "background fills the shape outside BBox");
        pixel(image, 12, 11, new Color(239, 191, 207), "shade knocks out its internal background before outer opacity");
        pixel(image, 21, 11, new Color(127, 255, 127), "end of the shading BBox");
        pixel(image, 32, 10, Color.WHITE, "pattern does not repeat beyond its paint shape");
        pixel(image, 35, 3, Color.BLACK, "pattern alpha does not escape into a later fill");
    }

    /** Checks a nonrepeating axial stroke and a compatible repeated cell calling sh. / 반복하지 않는 축 음영 획과 sh를 호출하는 반복 셀을 확인한다.
     * @throws Exception when drawing fails / 그리기에 실패했을 때
     */
    public void testStrokeAndShadingInsideATile() throws Exception {
        BufferedImage image = render(fixture());
        pixel(image, 41, 28, new Color(217, 0, 38), "stroke uses initial-space shading");
        pixel(image, 51, 28, Color.WHITE, "unextended pattern leaves the stroke outside its axis unpainted");
        pixel(image, 41, 31, Color.WHITE, "stroke outline clips shading");
        pixel(image, 0, 23, new Color(213, 0, 43), "axial shade at first tile");
        pixel(image, 1, 23, new Color(128, 0, 128), "axial shade within a tile");
        pixel(image, 4, 23, new Color(213, 0, 43), "sh reads the next tile's coordinates");
        pixel(image, 3, 23, Color.WHITE, "gap between shaded tiles");
    }

    /** Verifies that shading blends against the actual backdrop before one outer blend. / 음영이 실제 배경에 혼합된 뒤 바깥 혼합을 한 번 적용하는지 확인한다.
     * @throws IOException when drawing fails / 그리기에 실패했을 때
     */
    public void testNonisolatedShadingPatternUsesSeparateBlendModes() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 28 12] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Pattern << /Pat 5 0 R >>"
                + " /ExtGState << /Outer << /BM /Screen /ca .5 >> >> >> >>");
        int content = pdf.streamObject(4, "", PdfPageContentTest.ascii(".5 g 0 0 28 12 re f /Outer gs /Pattern cs /Pat scn 2 1 23 10 re f"));
        int pattern = pdf.object(5, 0, "<< /Type /Pattern /PatternType 2 /ExtGState << /BM /Multiply /ca .5 >>"
                + " /Shading << /ShadingType 2 /ColorSpace /DeviceRGB /Coords [6 0 16 0] /BBox [6 2 16 10] /Background [0 1 0]"
                + " /Function << /FunctionType 2 /Domain [0 1] /C0 [1 0 0] /C1 [1 0 0] /N 1 >> >> >>");
        BufferedImage image = render(PdfPageContentTest.complete(pdf, root, pages, page, content, pattern));
        pixel(image, 1, 5, new Color(128, 128, 128), "outside pattern geometry");
        pixel(image, 4, 5, new Color(128, 191, 128), "one outer Screen over the green-only part");
        pixel(image, 8, 5, new Color(143, 128, 128), "inner Multiply sees page gray and replaces green");
        pixel(image, 18, 5, new Color(128, 191, 128), "background remains outside the shading BBox");
    }

    /** Builds a PDF with indirect and direct shading patterns and a shaded tile. / 간접·직접 음영 패턴과 음영을 칠한 타일을 갖춘 PDF를 만든다.
     * @return complete fixture PDF / 완성한 시험 문서
     * @throws IOException on fixture writing failure / 시험 문서 쓰기 실패 시
     */
    static byte[] fixture() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 65 40] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources"
                + " << /Pattern << /G 5 0 R /S << /PatternType 2 /Shading 6 0 R /Matrix [1 0 0 1 40 26] >>"
                + " /T 7 0 R >> /ExtGState << /Half << /ca .5 >> >> >> >>");
        int content = fixture.streamObject(4, "", PdfPageContentTest.ascii("q 1 0 0 1 5 2 cm /Half gs /Pattern cs /G scn 0 0 26 20 re f Q "
                + "0 g 34 1 6 5 re f /Pattern CS /S SCN 4 w 38 28 m 60 28 l S "
                + "/Pattern cs /T scn 0 22 10 8 re f"));
        int pattern = fixture.object(5, 0, "<< /Type /Pattern /PatternType 2 /Matrix [1 0 0 1 10 6]"
                + " /ExtGState << /ca .5 >> /Shading << /ShadingType 2 /ColorSpace /DeviceRGB"
                + " /Coords [0 0 10 0] /BBox [0 0 10 10] /Background [0 1 0] /Function 8 0 R >> >>");
        int shading = fixture.object(6, 0, "<< /ShadingType 2 /ColorSpace /DeviceRGB /Coords [0 0 10 0] /Function 8 0 R >>");
        int tile = fixture.streamObject(7, "/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 2 /BBox [0 0 3 4]"
                + " /XStep 4 /YStep 4 /Resources << /Shading << /A << /ShadingType 2 /ColorSpace /DeviceRGB"
                + " /Coords [0 0 3 0] /Function 8 0 R >> >> >>", PdfPageContentTest.ascii("/A sh"));
        int function = fixture.object(8, 0, "<< /FunctionType 2 /Domain [0 1] /C0 [1 0 0] /C1 [0 0 1] /N 1 >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, content, pattern, shading, tile, function);
    }

    /** Renders a fixture before releasing its PDF input. / 시험 문서를 그린 후 PDF 입력을 해제한다.
     * @param data complete PDF bytes / 완성한 PDF 바이트
     * @return rendered page / 그린 쪽
     * @throws IOException on read or rendering failure / 읽기 또는 그리기 오류 시
     */
    private static BufferedImage render(byte[] data) throws IOException {
        PdfFile file = PdfFile.open(data);
        try {
            return new PdfPageRenderer(file).render(0, 1);
        } finally {
            file.close();
        }
    }

    /** Checks a rendered pixel against the expected colour with one channel unit of tolerance. / 렌더링 화소를 채널 단위 하나의 오차 범위로 기대 색과 비교한다.
     * @param page rendered page / 그린 쪽
     * @param x horizontal pixel coordinate / 가로 화소 좌표
     * @param y vertical coordinate from the lower edge / 아래쪽 경계 기준 세로 좌표
     * @param expected expected colour / 기대 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void pixel(BufferedImage page, int x, int y, Color expected, String detail) {
        Color actual = new Color(page.getRGB(x, page.getHeight() - 1 - y));
        Check.isTrue(Math.abs(expected.getRed() - actual.getRed()) <= 1 && Math.abs(expected.getGreen() - actual.getGreen()) <= 1
                && Math.abs(expected.getBlue() - actual.getBlue()) <= 1, detail + " expected " + expected + " but got " + actual);
    }
}
