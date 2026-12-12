package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks radial shading intersections, extend flags and degeneracies. / PDF 원 음영의 교차, 연장 설정과 퇴화를 확인한다. */
public final class PdfRadialShadingTest {

    /** Creates the radial shading tests. / 원 음영 시험을 만든다. */
    public PdfRadialShadingTest() {
    }

    /** Checks concentric growing and shrinking circles with independent extensions. / 두 끝의 연장 여부가 다른 동심 확대·축소 원을 확인한다.
     * @throws Exception if rendering fails / 그리기에 실패했을 때
     */
    public void testConcentricRingsAndExtensions() throws Exception {
        BufferedImage image = render(fixture());
        pixel(image, 15, 15, Color.WHITE, "unextended interior is clear");
        pixel(image, 17, 15, Color.RED, "inner circle at starting radius");
        pixel(image, 21, 15, new Color(128, 0, 128), "concentric annulus midpoint");
        pixel(image, 25, 15, Color.BLUE, "outer circle at ending radius");
        pixel(image, 26, 15, Color.WHITE, "unextended exterior is clear");
        pixel(image, 40, 15, Color.BLUE, "extension to the shrinking point uses the end colour");
        pixel(image, 46, 15, new Color(128, 0, 128), "shrinking annulus midpoint");
        pixel(image, 57, 15, Color.RED, "extension beyond the larger starting circle");
        pixel(image, 65, 15, Color.WHITE, "BBox clips the extended region");
    }

    /** Checks the last circle on overlaps and the linear solution for touching circles. / 원이 겹치면 마지막 원을 택하고 접하는 원에서는 일차 해를 사용하는지 확인한다.
     * @throws Exception if rendering fails / 그리기에 실패했을 때
     */
    public void testMovingAndTangentCircles() throws Exception {
        BufferedImage image = render(fixture());
        pixel(image, 20, 30, new Color(64, 0, 191), "larger of two valid roots for moving circles");
        pixel(image, 20, 34, new Color(89, 0, 166), "overlapping roots off the centre line");
        pixel(image, 5, 30, Color.RED, "only the starting root is valid");
        pixel(image, 36, 30, Color.WHITE, "point beyond both unextended circles");
        pixel(image, 18, 55, new Color(191, 0, 64), "linear solution for equal displacement and radius change");
        pixel(image, 10, 55, Color.BLUE, "common apex uses the last circle");
        pixel(image, 5, 55, Color.WHITE, "point outside tangent circles");
    }

    /** Checks point-only gradients and negative radial geometry. / 점으로만 이루어진 그라데이션과 음의 반경 영역을 확인한다.
     * @throws Exception on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    public void testDegenerateAndInvalidRadii() throws Exception {
        BufferedImage image = render(fixture());
        pixel(image, 65, 55, Color.WHITE, "two zero-radius circles do not shade even when extended");
        pixel(image, 75, 55, Color.WHITE, "two identical nonzero circles have no area");
        try {
            render(document("/Bad << /ShadingType 3 /ColorSpace /DeviceRGB /Coords [0 0 1 6 6 -1] /Function 5 0 R >>", "/Bad sh"));
            Check.fail("Negative radial shading radius accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "radial geometry failure category");
            Check.contains(e.getMessage(), "Negative PDF radial", "radial geometry failure diagnostic");
        }
    }

    /** Creates a representative PDF for independent radial shading comparison. / 독립 원 음영 대조에 쓸 대표 PDF를 만든다.
     * @return complete fixture bytes / 완성한 시험 문서 바이트
     * @throws IOException on fixture encoding failure / 시험 문서 인코딩 실패 시
     */
    static byte[] fixture() throws IOException {
        String common = " /ShadingType 3 /ColorSpace /DeviceRGB /Function 5 0 R ";
        String resources = "/Ring <<" + common + "/Coords [15.5 15.5 2 15.5 15.5 10] /BBox [0 0 30 27] >> "
                + "/Reverse <<" + common + "/Coords [40.5 15.5 10 40.5 15.5 2] /Extend [true true] /BBox [31 0 64 28] >> "
                + "/Move <<" + common + "/Coords [10.5 30.5 5 30.5 30.5 5] /BBox [0 25 60 45] >> "
                + "/Touch <<" + common + "/Coords [12.5 55.5 2 20.5 55.5 10] /BBox [0 42 40 70] >> "
                + "/Point <<" + common + "/Coords [60 55 0 70 55 0] /Extend [true true] /BBox [55 45 72 65] >>"
                + "/Same <<" + common + "/Coords [75.5 55.5 3 75.5 55.5 3] /BBox [72 45 80 65] >>";
        return document(resources, "/Ring sh /Reverse sh /Move sh /Touch sh /Point sh /Same sh");
    }

    /** Builds a single-page gradient fixture with red and blue endpoints. / 빨강과 파랑을 양끝으로 하는 단일 쪽 그라데이션 시험 문서를 만든다.
     * @param resources Shading dictionary contents / Shading 사전 내용
     * @param drawing page content / 쪽 콘텐츠
     * @return complete fixture bytes / 완성한 시험 문서 바이트
     * @throws IOException on fixture encoding failure / 시험 문서 인코딩 실패 시
     */
    private static byte[] document(String resources, String drawing) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 95 75] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Shading << "
                + resources + " >> >> >>");
        int commands = fixture.streamObject(4, "", PdfPageContentTest.ascii(drawing));
        int function = fixture.object(5, 0, "<< /FunctionType 2 /Domain [0 1] /C0 [1 0 0] /C1 [0 0 1] /N 1 >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, commands, function);
    }

    /** Draws the first page in a fixture and releases its input. / 시험 문서의 첫 쪽을 그리고 입력을 해제한다.
     * @param bytes complete PDF bytes / 완성한 PDF 바이트
     * @return rendered page / 그린 쪽
     * @throws IOException if loading or rendering fails / 읽거나 그리기에 실패했을 때
     */
    private static BufferedImage render(byte[] bytes) throws IOException {
        PdfFile file = PdfFile.open(bytes);
        try {
            return new PdfPageRenderer(file).render(0, 1);
        } finally {
            file.close();
        }
    }

    /** Checks one opaque pixel from the PDF lower-left origin. / PDF 왼쪽 아래 원점을 기준으로 불투명 화소 하나를 확인한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal coordinate / 가로 좌표
     * @param y vertical coordinate / 세로 좌표
     * @param expected expected colour / 기대 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color expected, String detail) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), detail);
    }
}
