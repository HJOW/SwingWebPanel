package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks alternate tint transformation and the effects of special colourants. / 대체 농도 변환과 특별 색소의 효과를 확인한다. */
public final class PdfTintColorTest {

    /** Creates the tint conversion tests. / 농도 변환 시험을 만든다. */
    public PdfTintColorTest() {
    }

    /** Checks one-channel and multi-channel tint conversion including an Indexed base. / 단일·다성분 농도 변환과 Indexed 기본 공간을 확인한다.
     * @throws Exception on unexpected rendering errors / 예상 밖 그리기 오류 시
     */
    public void testSeparationAndDeviceNTintFunctions() throws Exception {
        BufferedImage image = render("/Spot [/Separation /Logo /DeviceRGB 5 0 R]"
                + " /Multi [/DeviceN [/Spot /None] /DeviceRGB 6 0 R]"
                + " /Palette [/Indexed /Spot 1 <00FF>]"
                + " /NChannel [/DeviceN [/Spot /Another] /DeviceRGB 6 0 R << /Subtype /NChannel >>]",
                "/Spot cs 0 0 10 10 re f .25 scn 10 0 10 10 re f "
                + "/Multi cs 20 0 10 10 re f .3 .75 scn 30 0 10 10 re f "
                + "/Multi CS -1 .5 SCN 2 w 42 5 m 48 5 l S "
                + "/Palette cs 50 0 10 10 re f 1 sc 60 0 10 10 re f "
                + "/NChannel cs .25 .75 scn 70 0 10 10 re f");
        pixel(image, 5, Color.GREEN, "Separation initial tint one");
        pixel(image, 15, new Color(191, 255, 191), "exponential tint function feeds RGB in component order");
        pixel(image, 25, Color.YELLOW, "all DeviceN initial tints equal one");
        pixel(image, 35, new Color(77, 191, 0), "DeviceN passes None tint to its alternate function");
        pixel(image, 45, new Color(0, 128, 0), "DeviceN bounds tints before conversion");
        pixel(image, 55, Color.WHITE, "Indexed entry in Separation at tint zero");
        pixel(image, 65, Color.GREEN, "Indexed entry in Separation at tint one");
        pixel(image, 75, new Color(64, 191, 0), "NChannel uses the composite alternate tint function");
    }

    /** Checks nonmarking None, registration colour All and clip preservation. / 그리지 않는 None, 맞춤표 색 All과 자르기 보존을 확인한다.
     * @throws Exception on unexpected rendering errors / 예상 밖 그리기 오류 시
     */
    public void testNoneAndAllColorants() throws Exception {
        BufferedImage image = render("/N [/Separation /None /Unavailable 99 0 R]"
                + " /A [/Separation /All /Unavailable 99 0 R]"
                + " /D [/DeviceN [/None /None] /Unavailable 99 0 R]",
                "1 0 0 rg 0 0 30 10 re f /N cs 0 0 10 10 re f "
                + "/N CS .5 SCN 2 w 12 5 m 18 5 l S /D cs 20 0 10 10 re f "
                + "/N cs 30 0 5 10 re W f 0 1 0 rg 30 0 10 10 re f "
                + "q Q");
        pixel(image, 5, Color.RED, "None fill keeps existing marks");
        pixel(image, 15, Color.RED, "None stroke keeps existing marks");
        pixel(image, 25, Color.RED, "all-None DeviceN skips the alternate");
        pixel(image, 32, Color.GREEN, "a nonmarking operation still updates its clip");
        pixel(image, 37, Color.WHITE, "clip applies beyond the nonmarking path");
        image = render("/A [/Separation /All /Unavailable 99 0 R]",
                "/A cs 0 0 10 10 re f .25 scn 10 0 10 10 re f 0 scn 20 0 10 10 re f");
        pixel(image, 5, Color.BLACK, "All initial tint uses maximum composite mark");
        pixel(image, 15, new Color(191, 191, 191), "All applies the same tint across the composite");
        pixel(image, 25, Color.WHITE, "All at zero tint");
    }

    /** Rejects an incompatible alternate, tint function and colourant declarations. / 대체 공간·농도 함수·색소 선언이 호환되지 않으면 거부한다.
     * @throws Exception on unexpected rendering errors / 예상 밖 그리기 오류 시
     */
    public void testInvalidTintDefinitions() throws Exception {
        reject("[/Separation /Spot /DeviceCMYK 5 0 R]", "tint function dimensions");
        reject("[/Separation /Spot [/Indexed /DeviceGray 0 <00>] 5 0 R]", "tint alternate");
        reject("[/DeviceN [/Red /Red] /DeviceRGB 6 0 R]", "duplicated PDF DeviceN colourant");
        reject("[/DeviceN [/All /Red] /DeviceRGB 6 0 R]", "Invalid or duplicated");
        reject("[/DeviceN [/None /Red] /DeviceRGB 6 0 R << /Subtype /NChannel >>]", "Invalid PDF DeviceN subtype");
    }

    /** Creates a page using one type 2 spot function and a type 4 two-tint function. / 유형 2 별색 함수와 유형 4 두 농도 함수를 가진 쪽을 만든다.
     * @param resources named colour space definitions / 이름으로 지정한 색 공간 정의
     * @param operators page drawing commands / 쪽 그리기 연산자
     * @return rendered first page / 그린 첫 쪽
     * @throws IOException if fixture rendering fails / 시험 문서 그리기에 실패했을 때
     */
    private static BufferedImage render(String resources, String operators) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 90 20] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /ColorSpace << "
                + resources + " >> >> >>");
        int content = fixture.streamObject(4, "", PdfPageContentTest.ascii(operators));
        int spot = fixture.object(5, 0, "<< /FunctionType 2 /Domain [0 1] /N 1 /C0 [1 1 1] /C1 [0 1 0] >>");
        int multi = fixture.streamObject(6, "/FunctionType 4 /Domain [0 1 0 1] /Range [0 1 0 1 0 1]", PdfPageContentTest.ascii("{ 0 }"));
        PdfFile file = PdfPageContentTest.document(fixture, root, pages, page, content, spot, multi);
        try {
            return new PdfPageRenderer(file).render(0, 1);
        } finally {
            file.close();
        }
    }

    /** Compares one opaque result at the middle of the painted samples. / 그린 색 표본 가운데의 불투명 결과 하나를 비교한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal coordinate / 가로 좌표
     * @param expected expected RGB colour / 기대하는 RGB 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void pixel(BufferedImage image, int x, Color expected, String detail) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 6), detail);
    }

    /** Verifies invalid tint definitions fail during colour selection. / 잘못된 농도 정의는 색 공간을 선택할 때 실패함을 확인한다.
     * @param color colour space definition / 색 공간 정의
     * @param diagnostic expected diagnostic / 기대하는 진단
     * @throws IOException on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    private static void reject(String color, String diagnostic) throws IOException {
        try {
            render("/Bad " + color, "/Bad cs");
            Check.fail("Invalid PDF tint space accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "tint failure category");
            Check.contains(e.getMessage(), diagnostic, "tint failure diagnostic");
        }
    }
}
