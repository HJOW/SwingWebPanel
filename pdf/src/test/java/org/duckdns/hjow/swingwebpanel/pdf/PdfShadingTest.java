package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks function and axial shading coordinates, paint behaviour and resource limits. / 함수·축 음영 좌표, 그리기 동작과 자원 한도를 확인한다. */
public final class PdfShadingTest {

    /** Creates the shading tests. / 음영 시험을 만든다. */
    public PdfShadingTest() {
    }

    /** Checks function-domain coordinates, target BBox and the current graphics clip. / 함수 정의역 좌표, 대상 BBox와 현재 그래픽 자르기를 확인한다.
     * @throws Exception if the shading cannot be rendered / 음영을 그릴 수 없을 때
     */
    public void testFunctionMatrixAndClip() throws Exception {
        BufferedImage image = render("/Fn << /ShadingType 1 /ColorSpace /DeviceRGB /Matrix [20 0 0 10 5 10]"
                + " /BBox [8 12 25 18] /Background [0 0 1] /Function 5 0 R >>",
                "9 13 8 5 re W n /Fn sh", "[0 1 0 1]", "[0 1 0 1 0 1]", "{ 0 }", 1);
        pixel(image, 10, 15, new Color(70, 140, 0), "function evaluates inverse-mapped coordinates");
        pixel(image, 9, 13, new Color(57, 89, 0), "function opacity and BBox stay distinct");
        pixel(image, 8, 15, Color.WHITE, "user clip further restricts the shading");
        pixel(image, 17, 15, Color.WHITE, "right edge of user clip");
        pixel(image, 10, 18, Color.WHITE, "upper BBox boundary");
    }

    /** Checks parameter mapping, multiple functions, current CTM and extension flags. / 매개변수 대응, 여러 함수, 현재 CTM과 연장 설정을 확인한다.
     * @throws Exception if the shading cannot be rendered / 음영을 그릴 수 없을 때
     */
    public void testAxialFunctionArrayAndExtend() throws Exception {
        String shade = "/Ax << /ShadingType 2 /ColorSpace /DeviceRGB /Coords [5 0 15 0] /Domain [2 4]"
                + " /BBox [0 0 25 10] /Extend [true false] /Background [0 0 1] /Function ["
                + "<< /FunctionType 2 /Domain [2 4] /N 1 /C0 [-1] /C1 [-.5] >>"
                + "<< /FunctionType 2 /Domain [2 4] /N 1 /C0 [2] /C1 [1.5] >>"
                + "<< /FunctionType 2 /Domain [2 4] /N 1 /C0 [0] /C1 [0] >>] >>";
        BufferedImage image = render(shade, "1 0 0 rg q 1 0 0 1 10 15 cm /Ax sh Q 0 0 5 5 re f",
                "[0 1]", "[0 1]", "{ }", 1);
        pixel(image, 11, 17, Color.GREEN, "starting colour extends toward the left");
        pixel(image, 20, 18, new Color(140, 115, 0), "axis interpolation uses Domain and current CTM");
        pixel(image, 25, 18, Color.WHITE, "unextended end stays unpainted even with a Background");
        pixel(image, 5, 18, Color.WHITE, "BBox is mapped by the current CTM");
        pixel(image, 2, 2, Color.RED, "sh does not change the graphics state colour");
    }

    /** Checks subpixel coverage and protects the shade raster from excessive function work. / 부분 화소 포함 범위를 확인하고 과대 함수 작업으로부터 음영 래스터를 보호한다.
     * @throws Exception on unexpected drawing errors / 예상 밖 그리기 오류 시
     */
    public void testAntialiasAndRasterBudget() throws Exception {
        BufferedImage image = render("/A << /ShadingType 1 /ColorSpace /DeviceGray /Matrix [1 0 0 1 .5 0]"
                + " /AntiAlias true /Function 5 0 R >>", "/A sh", "[0 1 0 1]", "[0 1]", "{ pop pop 0 }", 1);
        pixel(image, 0, 0, new Color(127, 127, 127), "half-pixel left coverage");
        pixel(image, 1, 0, new Color(127, 127, 127), "half-pixel right coverage");
        pixel(image, 2, 0, Color.WHITE, "outside transformed function domain");
        StringBuilder costly = new StringBuilder("{ ");
        // 결과 값은 유지하면서 모든 화소에 반복할 계산 비용을 늘린다.
        for (int i = 0; i < 250; i++) {
            costly.append("dup pop ");
        }
        costly.append('}');
        try {
            render("/A << /ShadingType 2 /ColorSpace /DeviceGray /Coords [0 0 400 0] /Function 5 0 R >>",
                    "/A sh", "[0 1]", "[0 1]", costly.toString(), 4);
            Check.fail("Over-budget PDF shading rendered");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, e.getKind(), "shading work limit");
            Check.contains(e.getMessage(), "shading raster", "shading work limit diagnostic");
        }
    }

    /** Rejects invalid geometry, colour spaces, functions and extensions. / 잘못된 영역, 색 공간, 함수 및 연장 설정을 거부한다.
     * @throws Exception on unexpected read errors / 예상 밖 읽기 오류 시
     */
    public void testMalformedShadings() throws Exception {
        reject("/ShadingType 2 /ColorSpace /DeviceGray /Coords [0 0 0 0] /Function 5 0 R", "Degenerate PDF axial");
        reject("/ShadingType 2 /ColorSpace [/Indexed /DeviceGray 0 <00>] /Coords [0 0 1 0] /Function 5 0 R",
                "Invalid PDF shading colour space");
        reject("/ShadingType 2 /ColorSpace /DeviceGray /Coords [0 0 1 0] /Domain [0 2] /Function 5 0 R",
                "Function does not cover");
        reject("/ShadingType 2 /ColorSpace /DeviceGray /Coords [0 0 1 0] /Extend [1 false] /Function 5 0 R", "boolean PDF shading");
        reject("/ShadingType 1 /ColorSpace /DeviceGray /Function 5 0 R", "function dimensions");
    }

    /** Renders a page with a small reusable type 4 colour function. / 재사용할 작은 유형 4 색 함수로 쪽을 그린다.
     * @param shades Shading resource definitions / Shading 리소스 정의
     * @param operators page commands / 쪽 명령
     * @param domain calculator domain array / 계산기 정의역 배열
     * @param range calculator range array / 계산기 치역 배열
     * @param program calculator program / 계산기 프로그램
     * @param zoom output pixels per point / 포인트당 출력 화소 수
     * @return rendered page / 그린 쪽
     * @throws IOException on invalid content or failed render / 콘텐츠 오류 또는 그리기 실패 시
     */
    private static BufferedImage render(String shades, String operators, String domain, String range, String program, int zoom)
            throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 100 100] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Shading << " + shades + " >> >> >>");
        int commands = fixture.streamObject(4, "", PdfPageContentTest.ascii(operators));
        int function = fixture.streamObject(5, "/FunctionType 4 /Domain " + domain + " /Range " + range, PdfPageContentTest.ascii(program));
        PdfFile file = PdfPageContentTest.document(fixture, root, pages, page, commands, function);
        try {
            return new PdfPageRenderer(file).render(0, zoom);
        } finally {
            file.close();
        }
    }

    /** Compares a sampled page pixel to the expected colour. / 쪽에서 샘플로 고른 화소를 기대 색과 대조한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal coordinate / 가로 좌표
     * @param y vertical coordinate from lower edge / 아래쪽 기준 세로 좌표
     * @param color expected opaque colour / 기대하는 불투명 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color color, String detail) {
        Check.equal(color.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), detail);
    }

    /** Checks a typed error from an invalid shading. / 잘못된 음영이 보고하는 유형 있는 오류를 확인한다.
     * @param entries bad shading dictionary content / 잘못된 음영 사전 내용
     * @param diagnostic expected diagnostic fragment / 기대하는 진단 일부
     * @throws IOException on unexpected I/O failures / 예상 밖 읽기 또는 쓰기 실패 시
     */
    private static void reject(String entries, String diagnostic) throws IOException {
        try {
            render("/S << " + entries + " >>", "/S sh", "[0 1]", "[0 1]", "{ }", 1);
            Check.fail("Invalid PDF shading accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "shading failure category");
            Check.contains(e.getMessage(), diagnostic, "shading failure diagnostic");
        }
    }
}
