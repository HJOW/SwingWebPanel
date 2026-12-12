package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks nested form geometry, inherited state and recursion limits. / 중첩 폼의 영역, 상속한 상태와 재귀 한도를 확인한다. */
public final class PdfFormTest {

    /** Creates the Form XObject tests. / Form XObject 시험을 만든다. */
    public PdfFormTest() {
    }

    /** Checks nested matrices, both clips, resource shadowing and caller state. / 중첩 행렬, 두 자르기 영역, 리소스 가림과 호출자의 상태를 확인한다.
     * @throws Exception if rendering fails / 그리기에 실패했을 때
     */
    public void testNestedFormsAndLegacyResources() throws Exception {
        PdfFile file = PdfFile.open(formsFixture("[0 0 20 15]", "0 0 1 rg /Tint gs -5 -5 40 40 re f "
                + "0 1 0 rg 1 0 0 1 100 0 cm"));
        try {
            BufferedImage image = new PdfPageRenderer(file).render(0, 1);
            pixel(image, 18, 18, Color.WHITE, "page and form translations");
            pixel(image, 26, 18, Color.RED, "form inherits page fill");
            pixel(image, 22, 18, Color.BLACK, "outer drawing resumes after inner transform");
            pixel(image, 43, 30, Color.RED, "inside outer but before inner BBox");
            pixel(image, 46, 22, Color.RED, "inside outer but below inner BBox");
            pixel(image, 46, 27, new Color(127, 0, 128), "inner resource shadows outer and page");
            pixel(image, 46, 39, Color.RED, "outer explicit clip limits inner stroke and fill");
            pixel(image, 61, 27, Color.WHITE, "outer BBox limits both forms");
            pixel(image, 45, 47, Color.WHITE, "past outer upper BBox");
            pixel(image, 4, 55, Color.RED, "page transform, color and clip restored");
            pixel(image, 72, 14, new Color(191, 191, 255), "legacy form uses page resources");
            pixel(image, 72, 29, new Color(191, 191, 255), "same form can be drawn again");
            pixel(image, 83, 15, Color.GREEN, "form opacity does not escape");
        } finally {
            file.close();
        }
    }

    /** Rejects loops passing through two form resource dictionaries. / 두 폼의 리소스 사전을 거치는 순환을 거부한다.
     * @throws Exception on unexpected errors / 예상 밖 오류 시
     */
    public void testCyclicForm() throws Exception {
        reject(formsFixture("[0 0 20 15]", "/Parent Do"), PdfException.Kind.INVALID_FORMAT, "Cyclic PDF Form XObject");
    }

    /** Verifies that a mandatory form BBox contains four coordinates. / 필수 폼 BBox의 좌표가 네 개여야 함을 확인한다.
     * @throws Exception on unexpected errors / 예상 밖 오류 시
     */
    public void testMalformedFormBox() throws Exception {
        reject(formsFixture("[0 0 20]", ""), PdfException.Kind.INVALID_FORMAT, "Form XObject BBox");
    }

    /** Verifies that acyclic form chains also have a nesting budget. / 순환하지 않는 폼 연쇄에도 중첩 한도를 적용하는지 확인한다.
     * @throws Exception on unexpected errors / 예상 밖 오류 시
     */
    public void testFormDepthLimit() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int[] offsets = new int[37];
        offsets[0] = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        offsets[1] = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 20 20] >>");
        offsets[2] = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Resources << /XObject << /Next 5 0 R >> >> >>");
        byte[] invoke = PdfPageContentTest.ascii("/Next Do");
        offsets[3] = fixture.streamObject(4, "", invoke);
        // 순환 없이 33개 폼을 연결해 마지막 폼을 읽기 전 중첩 한도에 닿게 한다.
        for (int number = 5; number <= offsets.length; number++) {
            String dictionary = "/Type /XObject /Subtype /Form /BBox [0 0 20 20]";
            if (number < offsets.length) {
                dictionary += " /Resources << /XObject << /Next " + (number + 1) + " 0 R >> >>";
            }
            offsets[number - 1] = fixture.streamObject(number, dictionary, number < offsets.length ? invoke : new byte[0]);
        }
        byte[] pdf = PdfPageContentTest.complete(fixture, offsets);
        reject(pdf, PdfException.Kind.LIMIT_EXCEEDED, "Form XObject traversal");
    }

    /** Writes a page with an outer, an inner and a legacy form. / 바깥 폼, 안쪽 폼 및 구형 폼을 가진 쪽을 만든다.
     * @param outerBox outer form coordinate array / 바깥 폼 좌표 배열
     * @param innerCommands nested form operator stream / 중첩 폼 연산자 스트림
     * @return complete PDF fixture / 완성한 PDF 시험 문서
     * @throws IOException if encoding the fixture fails / 시험 문서를 인코딩하지 못했을 때
     */
    private static byte[] formsFixture(String outerBox, String innerCommands) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 100 80] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources"
                + " << /XObject << /Outer 5 0 R /Legacy 7 0 R >> /ExtGState << /Tint << /ca .25 >> >> >> >>");
        int drawing = fixture.streamObject(4, "", PdfPageContentTest.ascii("0 0 100 75 re W n 1 0 0 rg "
                + "q 2 0 0 2 10 10 cm /Outer Do Q 0 52 10 10 re f "
                + "q 1 0 0 1 70 10 cm /Legacy Do 1 0 0 1 0 15 cm /Legacy Do Q "
                + "0 1 0 rg 82 12 8 8 re f"));
        int outer = fixture.streamObject(5, "/Type /XObject /Subtype /Form /BBox " + outerBox
                + " /Matrix [1 0 0 1 5 3] /Resources << /XObject << /Inner 6 0 R >> /ExtGState << /Tint << /ca .25 >> >> >>",
                PdfPageContentTest.ascii("-5 -5 30 25 re f 0 0 20 9 re W n /Inner Do 0 g 1 1 1 1 re f"));
        int inner = fixture.streamObject(6, "/Type /XObject /Subtype /Form /BBox [0 0 12 10]"
                + " /Matrix [1 0 0 1 12 4] /Resources << /XObject << /Parent 5 0 R >> /ExtGState << /Tint << /ca .5 >> >> >>",
                PdfPageContentTest.ascii(innerCommands));
        int legacy = fixture.streamObject(7, "/Type /XObject /Subtype /Form /BBox [0 0 10 10]",
                PdfPageContentTest.ascii("0 0 1 rg /Tint gs -20 -20 40 40 re f"));
        return PdfPageContentTest.complete(fixture, root, pages, page, drawing, outer, inner, legacy);
    }

    /** Checks a raster pixel at a bottom-left PDF coordinate. / PDF 왼쪽 아래 기준 좌표의 화소를 확인한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal coordinate / 가로 좌표
     * @param y vertical coordinate / 세로 좌표
     * @param color expected opaque colour / 기대하는 불투명 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color color, String detail) {
        Check.equal(color.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), detail);
    }

    /** Verifies a typed form error and its diagnostics. / 폼이 보고한 오류의 분류와 진단을 확인한다.
     * @param bytes complete PDF bytes / 완성한 PDF 바이트
     * @param kind expected failure kind / 기대하는 오류 분류
     * @param message expected diagnostic fragment / 기대하는 진단 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    private static void reject(byte[] bytes, PdfException.Kind kind, String message) throws IOException {
        PdfFile file = PdfFile.open(bytes);
        try {
            new PdfPageRenderer(file).render(0, 1);
            Check.fail("Malformed PDF Form XObject accepted");
        } catch (PdfException e) {
            Check.equal(kind, e.getKind(), "form failure category");
            Check.contains(e.getMessage(), message, "form failure diagnostic");
        } finally {
            file.close();
        }
    }
}
