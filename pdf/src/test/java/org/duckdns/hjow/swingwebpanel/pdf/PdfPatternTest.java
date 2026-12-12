package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks coloured tiling geometry, resource scope and bounded repetition. / 색 있는 타일 영역, 리소스 범위와 제한한 반복을 확인한다. */
public final class PdfPatternTest {

    /** Creates the pattern tests. / 패턴 시험을 만든다. */
    public PdfPatternTest() {
    }

    /** Verifies pattern anchors independently of the painting CTM and inside a form. / 그리기 CTM과 별도로 패턴 원점을 적용하고 폼의 원점도 확인한다.
     * @throws Exception if drawing fails / 그리기에 실패했을 때
     */
    public void testPatternGeometryAndFormScope() throws Exception {
        BufferedImage image = render("/Matrix [1 0 0 1 2 3] /BBox [0 0 3 4] /XStep -8 /YStep 10",
                "/Properties << /Hidden 7 0 R >>",
                "1 0 0 rg -10 -10 25 25 re f /OC /Hidden BDC 0 0 1 rg 0 0 3 4 re f EMC",
                "q 1 0 0 1 9 0 cm /Pattern cs /P scn 1 0 30 18 re f Q "
                + "/F Do 0 0 1 rg 65 0 5 5 re f");
        pixel(image, 2, 4, Color.WHITE, "pattern clipped to painting shape");
        pixel(image, 10, 4, Color.RED, "pattern origin ignores the current content translation");
        pixel(image, 13, 4, Color.WHITE, "cell is clipped to its own BBox");
        pixel(image, 18, 4, Color.RED, "negative step repeats in both directions");
        pixel(image, 18, 8, Color.WHITE, "gap between rows");
        pixel(image, 18, 14, Color.RED, "second row keeps its pattern phase");
        pixel(image, 42, 14, Color.WHITE, "form pattern starts at the form-space phase");
        pixel(image, 44, 14, Color.RED, "form matrix joins the local pattern matrix");
        pixel(image, 47, 14, Color.WHITE, "form clip uses the local cell width");
        pixel(image, 52, 14, Color.RED, "form repeats in transformed form coordinates");
        pixel(image, 66, 2, Color.BLUE, "solid colour and opacity can be selected after a pattern");
    }

    /** Verifies an empty pattern selection and restoration after q/Q. / 비어 있는 패턴 선택과 q·Q 이후의 상태 복원을 확인한다.
     * @throws Exception if drawing fails / 그리기에 실패했을 때
     */
    public void testPatternColourState() throws Exception {
        BufferedImage image = render("/BBox [0 0 4 4] /XStep 5 /YStep 5", "", "0 1 0 rg 0 0 4 4 re f",
                "1 0 0 rg q /Pattern cs 0 0 5 5 re f /P scn 5 0 10 5 re f Q 15 0 5 5 re f");
        pixel(image, 2, 2, Color.WHITE, "Pattern selected without a pattern name paints no mark");
        pixel(image, 7, 2, Color.GREEN, "pattern paints within its tile");
        pixel(image, 9, 2, Color.WHITE, "selected pattern does not fill its gap");
        pixel(image, 17, 2, Color.RED, "restores the previous solid colour");
    }

    /** Rejects recursive patterns, zero steps and an excessive tiling grid. / 순환 패턴, 영 간격과 지나치게 큰 타일 격자를 거부한다.
     * @throws Exception on unexpected errors / 예상 밖 오류 시
     */
    public void testPatternLimits() throws Exception {
        reject("/BBox [0 0 2 2] /XStep 2 /YStep 2", "/Pattern << /P 5 0 R >>",
                "/Pattern cs /P scn 0 0 2 2 re f", PdfException.Kind.INVALID_FORMAT, "Cyclic PDF tiling pattern");
        reject("/BBox [0 0 1 1] /XStep 0 /YStep 2", "", "", PdfException.Kind.INVALID_FORMAT, "Zero PDF tiling pattern step");
        reject("/BBox [0 0 1 1] /XStep .01 /YStep .01", "", "1 0 0 rg 0 0 1 1 re f",
                PdfException.Kind.LIMIT_EXCEEDED, "pattern repeat exceeds");
    }

    /** Builds a page with a tiling pattern reusable from a translated form. / 이동한 폼에서 재사용할 타일 패턴을 가진 쪽을 만든다.
     * @param geometry pattern geometry fields / 패턴 영역 필드
     * @param resources pattern resource dictionary entries / 패턴 리소스 사전 항목
     * @param patternContent cell operations / 셀 연산
     * @param pageContent main page operations / 주 쪽 연산
     * @return rendered first page / 그린 첫 쪽
     * @throws IOException on parsing or drawing errors / 해석 또는 그리기 오류 시
     */
    private static BufferedImage render(String geometry, String resources, String patternContent, String pageContent) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R /OCProperties << /OCGs [7 0 R] /D << /OFF [7 0 R] >> >> >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 75 40] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources"
                + " << /Pattern << /P 5 0 R >> /XObject << /F 6 0 R >> >> >>");
        int content = fixture.streamObject(4, "", PdfPageContentTest.ascii(pageContent));
        int pattern = fixture.streamObject(5, "/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 2 " + geometry
                + " /Resources <<" + resources + " >>", PdfPageContentTest.ascii(patternContent));
        int form = fixture.streamObject(6, "/Type /XObject /Subtype /Form /BBox [0 0 20 18] /Matrix [1 0 0 1 42 10]"
                + " /Resources << /Pattern << /P 5 0 R >> >>", PdfPageContentTest.ascii("/Pattern cs /P scn 0 0 20 18 re f"));
        int layer = fixture.object(7, 0, "<< /Type /OCG /Name (Hidden) >>");
        PdfFile file = PdfPageContentTest.document(fixture, root, pages, page, content, pattern, form, layer);
        try {
            return new PdfPageRenderer(file).render(0, 1);
        } finally {
            file.close();
        }
    }

    /** Compares an opaque page pixel from the lower left. / 왼쪽 아래 원점 기준 쪽의 불투명 화소를 비교한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal coordinate / 가로 좌표
     * @param y upward coordinate / 위쪽으로 증가하는 좌표
     * @param expected expected colour / 기대 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color expected, String detail) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), detail);
    }

    /** Checks that a malformed pattern yields a typed failure. / 잘못된 패턴이 유형 있는 오류를 반환하는지 확인한다.
     * @param geometry pattern geometry fields / 패턴 영역 필드
     * @param resources pattern resources / 패턴 리소스
     * @param content pattern cell instructions / 패턴 셀 명령
     * @param kind expected error type / 기대하는 오류 유형
     * @param message expected diagnostic fragment / 기대하는 진단 일부
     * @throws IOException on unexpected failure / 예상 밖 실패 시
     */
    private static void reject(String geometry, String resources, String content, PdfException.Kind kind, String message) throws IOException {
        try {
            render(geometry, resources, content, "/Pattern cs /P scn 0 0 10 10 re f");
            Check.fail("Invalid PDF tiling pattern accepted");
        } catch (PdfException e) {
            Check.equal(kind, e.getKind(), "tiling pattern failure category");
            Check.contains(e.getMessage(), message, "tiling pattern failure diagnostic");
        }
    }
}
