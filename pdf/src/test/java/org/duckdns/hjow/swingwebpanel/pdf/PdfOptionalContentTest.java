package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks PDF layer configuration, marked content and expression limits. / PDF 레이어 설정, 표시 콘텐츠와 식 한도를 확인한다. */
public final class PdfOptionalContentTest {

    /** Creates the optional content tests. / 선택적 콘텐츠 시험을 만든다. */
    public PdfOptionalContentTest() {
    }

    /** Verifies nested visibility while colour and clip still affect later operations. / 중첩 표시 여부를 검증하고 색과 자르기가 후속 작업에 계속 적용되는지 확인한다.
     * @throws Exception if rendering fails / 그리기에 실패했을 때
     */
    public void testMarkedContentKeepsGraphicsState() throws Exception {
        BufferedImage image = render(fixture("/OC /Hidden BDC 1 0 0 rg 0 0 20 10 re f "
                + "/OC /Shown BDC 20 0 15 10 re f EMC "
                + "/Artifact BMC 40 0 10 10 re W n EMC EMC "
                + "38 0 15 10 re f", true, "[/And 6 0 R [/Not 5 0 R]]"));
        pixel(image, 10, 5, Color.WHITE, "off group does not paint");
        pixel(image, 25, 5, Color.WHITE, "visible inner group does not override hidden ancestor");
        pixel(image, 39, 5, Color.WHITE, "clip from hidden block remains");
        pixel(image, 44, 5, Color.RED, "color from hidden block remains");
        pixel(image, 51, 5, Color.WHITE, "clip retains correct upper bound");
    }

    /** Checks policy variants, expressions, irrelevant intents and absent configurations. / 정책 종류, 식, 해당하지 않는 용도와 설정 누락을 확인한다.
     * @throws Exception if rendering fails / 그리기에 실패했을 때
     */
    public void testMembershipAndIntent() throws Exception {
        String commands = "0 0 1 rg /OC /AllOn BDC 0 0 10 10 re f EMC "
                + "/OC /AnyOn BDC 10 0 10 10 re f EMC "
                + "/OC /AnyOff BDC 20 0 10 10 re f EMC "
                + "/OC /AllOff BDC 30 0 10 10 re f EMC "
                + "/OC /WithExpression BDC 40 0 10 10 re f EMC "
                + "/OC /Design BDC 50 0 10 10 re f EMC "
                + "/OC /Empty BDC 60 0 10 10 re f EMC "
                + "/OC /Unrelated BDC 70 0 10 10 re f EMC";
        BufferedImage image = render(fixture(commands, true, "[/And 6 0 R [/Or 5 0 R [/Not 5 0 R]]]"));
        pixel(image, 5, 5, Color.WHITE, "AllOn with one off group");
        pixel(image, 15, 5, Color.BLUE, "any active group passes AnyOn");
        pixel(image, 25, 5, Color.BLUE, "any disabled group passes AnyOff");
        pixel(image, 35, 5, Color.WHITE, "AllOff with one on group");
        pixel(image, 45, 5, Color.BLUE, "VE overrides membership fallback");
        pixel(image, 55, 5, Color.BLUE, "different intent does not change visibility");
        pixel(image, 65, 5, Color.BLUE, "missing and null members are ignored");
        pixel(image, 75, 5, Color.BLUE, "OC tag may also carry another property type");
        image = render(fixture(commands, false, "[/Not 11 0 R]"));
        pixel(image, 5, 5, Color.BLUE, "no OCProperties ignores optional content");
    }

    /** Verifies that hidden form streams are skipped and visible forms resolve their own Properties. / 숨긴 폼 스트림은 생략하고 표시한 폼은 자체 Properties를 사용하는지 확인한다.
     * @throws Exception if rendering fails / 그리기에 실패했을 때
     */
    public void testOptionalForms() throws Exception {
        BufferedImage image = render(fixture("/HiddenForm Do /ShownForm Do"
                + " /OC /Hidden BDC /MissingForm Do EMC", true, "[/Not 5 0 R]"));
        pixel(image, 5, 5, Color.WHITE, "hidden form skipped before parsing invalid BBox");
        pixel(image, 15, 5, Color.RED, "visible form is painted");
        pixel(image, 25, 5, Color.WHITE, "optional mark inside visible form uses its own resources");
    }

    /** Rejects cyclic expressions and marked-content stack errors. / 순환 가시성 식과 표시 콘텐츠 스택 오류를 거부한다.
     * @throws Exception on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    public void testCyclesAndMalformedMarks() throws Exception {
        reject("/OC /WithExpression BDC 0 0 10 10 re f EMC", "[/Or 6 0 R 11 0 R]", "Cyclic PDF visibility expression");
        reject("/OC /WithExpression BDC EMC", "[/Not 6 0 R 5 0 R]", "visibility expression operator");
        reject("/Artifact BMC", "[/Not 5 0 R]", "Unclosed PDF marked content");
        reject("EMC", "[/Not 5 0 R]", "marked content ends without a beginning");
    }

    /** Builds a PDF with named layers, OCMDs and optional forms. / 이름 있는 레이어, OCMD와 선택 폼을 담은 PDF를 만든다.
     * @param operators main page content / 주 쪽 콘텐츠
     * @param hasConfiguration whether to include OCProperties / OCProperties 포함 여부
     * @param expression value for the indirect visibility expression / 간접 가시성 식의 값
     * @return complete one-page PDF / 완성한 단일 쪽 PDF
     * @throws IOException if encoding fails / 인코딩에 실패했을 때
     */
    private static byte[] fixture(String operators, boolean hasConfiguration, String expression) throws IOException {
        PdfFixture fixture = new PdfFixture();
        String configuration = hasConfiguration ? " /OCProperties << /OCGs [5 0 R 6 0 R 7 0 R]"
                + " /D << /OFF [5 0 R 7 0 R] >> >>" : "";
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R" + configuration + " >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 80 20] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << "
                + "/XObject << /HiddenForm 8 0 R /ShownForm 9 0 R >> /Properties << "
                + "/Hidden 5 0 R /Shown 6 0 R /Design 7 0 R /WithExpression 10 0 R /Unrelated << /Type /Metadata >> "
                + "/AllOn << /Type /OCMD /P /AllOn /OCGs [5 0 R 6 0 R] >> "
                + "/AnyOn << /Type /OCMD /OCGs [5 0 R 6 0 R] >> "
                + "/AnyOff << /Type /OCMD /P /AnyOff /OCGs [5 0 R 6 0 R] >> "
                + "/AllOff << /Type /OCMD /P /AllOff /OCGs [5 0 R 6 0 R] >> "
                + "/Empty << /Type /OCMD /P /AnyOn /OCGs [99 0 R null] >> >> >> >>");
        int content = fixture.streamObject(4, "", PdfPageContentTest.ascii(operators));
        int hidden = fixture.object(5, 0, "<< /Type /OCG /Name (Hidden) >>");
        int shown = fixture.object(6, 0, "<< /Type /OCG /Name (Shown) >>");
        int design = fixture.object(7, 0, "<< /Type /OCG /Name (Design) /Intent /Design >>");
        int hiddenForm = fixture.streamObject(8, "/Type /XObject /Subtype /Form /OC 5 0 R", new byte[0]);
        int shownForm = fixture.streamObject(9, "/Type /XObject /Subtype /Form /OC 6 0 R /BBox [10 0 30 10]"
                + " /Resources << /Properties << /Local 5 0 R >> >>",
                PdfPageContentTest.ascii("1 0 0 rg 10 0 10 10 re f /OC /Local BDC 20 0 10 10 re f EMC"));
        int membership = fixture.object(10, 0, "<< /Type /OCMD /OCGs 5 0 R /P /AllOn /VE 11 0 R >>");
        int terms = fixture.object(11, 0, expression);
        return PdfPageContentTest.complete(fixture, root, pages, page, content, hidden, shown, design,
                hiddenForm, shownForm, membership, terms);
    }

    /** Renders the first page and closes the fixture. / 첫 쪽을 그리고 시험 문서를 닫는다.
     * @param bytes fixture PDF bytes / 시험 PDF 바이트
     * @return rendered page / 그린 쪽
     * @throws IOException if the page cannot be rendered / 쪽을 그릴 수 없을 때
     */
    private static BufferedImage render(byte[] bytes) throws IOException {
        PdfFile file = PdfFile.open(bytes);
        try {
            return new PdfPageRenderer(file).render(0, 1);
        } finally {
            file.close();
        }
    }

    /** Reads a point from bottom-left PDF coordinates. / PDF의 왼쪽 아래를 기준으로 화소 하나를 읽는다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal coordinate / 가로 좌표
     * @param y vertical coordinate / 세로 좌표
     * @param expected expected pixel colour / 기대한 화소 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color expected, String detail) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), detail);
    }

    /** Verifies error type and diagnostic for invalid optional content. / 잘못된 선택적 콘텐츠의 오류 유형과 진단을 확인한다.
     * @param operators page content / 쪽 콘텐츠
     * @param expression indirect visibility expression / 간접 가시성 식
     * @param message expected diagnostic fragment / 기대한 진단 일부
     * @throws IOException on unexpected I/O errors / 예상하지 못한 읽기 오류 시
     */
    private static void reject(String operators, String expression, String message) throws IOException {
        try {
            render(fixture(operators, true, expression));
            Check.fail("Malformed PDF optional content accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "optional content failure category");
            Check.contains(e.getMessage(), message, "optional content failure diagnostic");
        }
    }
}
