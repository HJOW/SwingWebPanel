package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies path painting, clipping and the PDF graphics state with pixel assertions. / 화소 비교로 경로 그리기, 자르기와 PDF 그래픽 상태를 검증한다. */
public final class PdfGraphicsTest {

    /** Creates the graphics tests. / 그래픽 시험을 만든다. */
    public PdfGraphicsTest() {
    }

    /** Checks fill rules, clip boundaries and isolation of a saved graphics state. / 채우기 규칙과 자르기 경계 및 저장한 그래픽 상태의 격리를 확인한다.
     * @throws Exception if drawing fails / 그리기에 실패했을 때
     */
    public void testFillClipAndRotation() throws Exception {
        PdfFile file = PdfFile.open(geometryFixture());
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            BufferedImage upright = renderer.render(0, 1);
            Check.equal(100, upright.getWidth(), "unrotated width");
            Check.equal(90, upright.getHeight(), "unrotated height");
            pixel(upright, 10, 10, Color.RED, "opaque rectangle");
            pixel(upright, 30, 10, Color.GREEN, "inside clip");
            pixel(upright, 25, 10, Color.GREEN, "first column of clip");
            pixel(upright, 24, 10, Color.WHITE, "before clip");
            pixel(upright, 39, 10, Color.GREEN, "last column of clip");
            pixel(upright, 40, 10, Color.WHITE, "beyond clip");
            pixel(upright, 53, 8, Color.BLUE, "after clip restore");
            pixel(upright, 60, 16, Color.WHITE, "even-odd hole");
            pixel(upright, 86, 16, Color.BLACK, "nonzero overlapping fill");
            pixel(upright, 25, 35, Color.MAGENTA, "stroke predates newly specified clip");
            pixel(upright, 27, 41, Color.WHITE, "no fill beyond the new clip");
            BufferedImage rotated = renderer.render(1, 1);
            Check.equal(90, rotated.getWidth(), "rotated width");
            Check.equal(100, rotated.getHeight(), "rotated height");
            Check.equal(Color.GREEN.getRGB(), rotated.getRGB(10, 25), "rotated clip starts at row 25");
            Check.equal(Color.WHITE.getRGB(), rotated.getRGB(10, 24), "row before rotated clip");
            Check.equal(Color.WHITE.getRGB(), rotated.getRGB(15, 60), "rotated even-odd hole");
        } finally {
            file.close();
        }
    }

    /** Verifies transformed stroke width, user-space dashes and external opacity. / 좌표 변환을 적용한 획 두께, 사용자 공간 점선과 외부 투명도를 확인한다.
     * @throws Exception if drawing fails / 그리기에 실패했을 때
     */
    public void testStrokesAndDeviceColors() throws Exception {
        PdfFile file = PdfFile.open(geometryFixture());
        try {
            BufferedImage image = new PdfPageRenderer(file).render(0, 1);
            pixel(image, 20, 56, Color.BLACK, "scaled stroke thickness");
            pixel(image, 20, 59, Color.WHITE, "outside scaled stroke");
            pixel(image, 47, 50, Color.BLACK, "dash stroke");
            pixel(image, 51, 50, Color.WHITE, "dash gap");
            pixel(image, 10, 70, new Color(255, 127, 127), "resource RGB with nonstroking alpha");
            pixel(image, 30, 70, new Color(128, 128, 128), "DeviceGray");
            pixel(image, 50, 70, Color.RED, "DeviceCMYK fallback");
        } finally {
            file.close();
        }
    }

    /** Identifies malformed path and graphics state operations. / 잘못된 경로와 그래픽 상태 연산을 찾아낸다.
     * @throws Exception on unexpected errors / 예상 밖 오류 시
     */
    public void testMalformedPathAndState() throws Exception {
        reject("0 1 l S", "no current point");
        reject("Q", "no saved state");
        reject("[0 0] 0 d", "Empty PDF dash cycle");
    }

    /** Stops excessively fine dashes before invoking Java2D. / 너무 촘촘한 점선을 Java2D에 넘기기 전에 중단한다.
     * @throws Exception on unexpected errors / 예상 밖 오류 시
     */
    public void testDashExpansionLimit() throws Exception {
        PdfFile file = PdfFile.open(fixture("[.000001 .000001] 0 d 0 10 m 100 10 l S"));
        try {
            new PdfPageRenderer(file).render(0, 1);
            Check.fail("Unbounded PDF dash expansion accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, e.getKind(), "dash budget failure category");
        } finally {
            file.close();
        }
    }

    /** Creates a two-page PDF with the same vector geometry in both orientations. / 두 방향의 쪽에 동일한 벡터 영역을 넣어 PDF를 만든다.
     * @return complete PDF bytes / 완성한 PDF 바이트
     * @throws IOException if fixture encoding fails / 시험 문서 인코딩에 실패했을 때
     */
    static byte[] geometryFixture() throws IOException {
        return fixture("1 0 0 rg 5 5 15 15 re f\n"
                + "q 25 5 15 15 re W n 0 1 0 rg 20 0 40 30 re f Q\n"
                + "0 0 1 rg 50 5 25 25 re 57 12 10 10 re f*\n"
                + "0 g 80 5 19 25 re 82 12 10 10 re f\n"
                + "q 1 0 1 RG 4 w 10 36 15 12 re W S 0 g 0 30 28 14 re f Q\n"
                + "q 2 0 0 2 5 45 cm 3 w 0 G 2 5 m 15 5 l S Q\n"
                + "[4 4] 0 d 2 w 0 G 45 50 m 75 50 l S\n"
                + "q /Half gs /MyRGB cs 1 0 0 sc 5 65 10 10 re f Q\n"
                + "0.5 g 25 65 10 10 re f 0 1 1 0 k 45 65 10 10 re f\n");
    }

    /** Creates a PDF with a selectable content stream shared by two pages. / 지정한 콘텐츠 스트림을 두 쪽이 공유하는 PDF를 만든다.
     * @param operators content source / 콘텐츠 원문
     * @return complete PDF bytes / 완성한 PDF 바이트
     * @throws IOException if fixture encoding fails / 시험 문서 인코딩에 실패했을 때
     */
    private static byte[] fixture(String operators) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 2 /Kids [3 0 R 4 0 R] /MediaBox [0 0 100 90]"
                + " /Resources << /ExtGState << /Half << /ca .5 >> >> /ColorSpace << /MyRGB /DeviceRGB >> >> >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 5 0 R >>");
        int rotated = fixture.object(4, 0, "<< /Type /Page /Parent 2 0 R /Rotate 90 /Contents 5 0 R >>");
        int content = fixture.streamObject(5, "", PdfPageContentTest.ascii(operators));
        return PdfPageContentTest.complete(fixture, root, pages, page, rotated, content);
    }

    /** Compares a raster pixel addressed from the lower left. / 왼쪽 아래 기준 화소를 비교한다.
     * @param image page image / 쪽 이미지
     * @param x horizontal coordinate / 가로 좌표
     * @param y vertical coordinate / 세로 좌표
     * @param expected expected opaque colour / 기대하는 불투명 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color expected, String detail) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), detail);
    }

    /** Verifies that malformed drawing instructions raise a typed error. / 잘못된 그리기 지시를 유형이 있는 오류로 보고하는지 확인한다.
     * @param operators malformed content / 잘못된 콘텐츠
     * @param diagnostic expected message fragment / 기대하는 메시지 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    private static void reject(String operators, String diagnostic) throws IOException {
        PdfFile file = PdfFile.open(fixture(operators));
        try {
            new PdfPageRenderer(file).render(0, 1);
            Check.fail("Malformed PDF graphics accepted: " + operators);
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "graphics failure category");
            Check.contains(e.getMessage(), diagnostic, "graphics failure diagnostic");
        } finally {
            file.close();
        }
    }
}
