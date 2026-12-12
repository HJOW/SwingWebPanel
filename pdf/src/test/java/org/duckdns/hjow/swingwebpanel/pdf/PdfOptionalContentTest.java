package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Locale;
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

    /** Checks exclusive zoom upper bounds, matching language and repeated event rules. / 배율 상한의 제외, 언어 일치와 같은 이벤트의 여러 규칙을 확인한다.
     * @throws Exception if rendering fails / 그리기에 실패했을 때
     */
    public void testViewUsageZoomAndLocale() throws Exception {
        PdfFile file = PdfFile.open(usageFixture());
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            BufferedImage standard = renderer.render(0, 1, Locale.US, PdfOptionalContent.Event.VIEW);
            pixel(standard, 5, 5, Color.RED, "inclusive Zoom minimum enables a default-off group");
            pixel(standard, 15, 5, Color.RED, "explicit view use");
            pixel(standard, 25, 5, Color.RED, "exact language match");
            pixel(standard, 35, 5, Color.WHITE, "exact match excludes preferred partial match");
            pixel(standard, 45, 5, Color.WHITE, "different language excluded");
            pixel(standard, 55, 5, Color.WHITE, "second view rule contributes OFF");
            BufferedImage enlarged = renderer.render(0, 2, Locale.CANADA, PdfOptionalContent.Event.VIEW);
            pixel(enlarged, 10, 10, Color.WHITE, "exclusive Zoom maximum");
            pixel(enlarged, 50, 10, Color.WHITE, "partial match without preference stays off");
            pixel(enlarged, 70, 10, Color.RED, "preferred partial match applies if no exact match exists");
            BufferedImage smaller = renderer.render(0, 0.5, Locale.KOREA, PdfOptionalContent.Event.VIEW);
            pixel(smaller, 2, 2, Color.WHITE, "below Zoom minimum");
            pixel(smaller, 22, 2, Color.RED, "PDF 2.0 UTF-8 language tag");
        } finally {
            file.close();
        }
    }

    /** Checks temporary print and export usage changes and PDF text string encodings. / 임시 인쇄·내보내기 용도와 PDF 텍스트 문자열 인코딩을 확인한다.
     * @throws Exception if rendering fails / 그리기에 실패했을 때
     */
    public void testOutputUsageAndStringEncoding() throws Exception {
        PdfFile file = PdfFile.open(usageFixture());
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            BufferedImage printing = renderer.render(0, 1, Locale.US, PdfOptionalContent.Event.PRINT);
            pixel(printing, 15, 5, Color.WHITE, "print overrides View ON");
            pixel(printing, 25, 5, Color.RED, "view language persists without a print override");
            BufferedImage export = renderer.render(0, 1, Locale.US, PdfOptionalContent.Event.EXPORT);
            pixel(export, 15, 5, Color.WHITE, "export overrides View ON");
            pixel(export, 55, 5, Color.RED, "export can turn a viewed-off group back on");
            BufferedImage view = renderer.render(0, 1, Locale.US, PdfOptionalContent.Event.VIEW);
            pixel(view, 15, 5, Color.RED, "output usage did not change the next view");
            Check.equal("€•", PdfDocEncoding.text(new byte[] { (byte) 0xA0, (byte) 0x80 }), "PDFDocEncoding text");
            Check.equal("한", PdfDocEncoding.text(new byte[] { (byte) 0xFE, (byte) 0xFF, (byte) 0xD5, 0x5C }), "UTF-16BE text");
            Check.equal("한", PdfDocEncoding.text(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF,
                (byte) 0xED, (byte) 0x95, (byte) 0x9C }), "UTF-8 text");
        } finally {
            file.close();
        }
    }

    /** Builds a PDF with viewing, printing and export usage recommendations. / 보기·인쇄·내보내기 용도 권장 설정이 있는 PDF를 만든다.
     * @return completed usage PDF / 완성한 용도 시험 PDF
     * @throws IOException if fixture encoding fails / 시험 문서 인코딩에 실패했을 때
     */
    private static byte[] usageFixture() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R /OCProperties <<"
                + " /OCGs [5 0 R 6 0 R 7 0 R 8 0 R 9 0 R 10 0 R] /D << /OFF [5 0 R 6 0 R]"
                + " /AS [<< /Event /View /Category [/Zoom] /OCGs [5 0 R 6 0 R 10 0 R] >>"
                + " << /Event /View /Category [/View] /OCGs [6 0 R 10 0 R] >>"
                + " << /Event /View /Category [/Language] /OCGs [7 0 R 8 0 R 9 0 R] >>"
                + " << /Event /Print /Category [/Print] /OCGs [6 0 R 7 0 R] >>"
                + " << /Event /Export /Category [/Export] /OCGs [6 0 R 10 0 R] >>] >> >> >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 60 20] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Properties <<"
                + " /Z 5 0 R /V 6 0 R /En 7 0 R /Alt 8 0 R /Ko 9 0 R /Both 10 0 R >> >> >>");
        int commands = fixture.streamObject(4, "", PdfPageContentTest.ascii("1 0 0 rg "
                + "/OC /Z BDC 0 0 10 10 re f EMC /OC /V BDC 10 0 10 10 re f EMC "
                + "/OC /En BDC 20 0 10 10 re f EMC /OC /Alt BDC 30 0 10 10 re f EMC "
                + "/OC /Ko BDC 40 0 10 10 re f EMC /OC /Both BDC 50 0 10 10 re f EMC"));
        int zoom = fixture.object(5, 0, "<< /Type /OCG /Name (Zoom) /Usage << /Zoom << /min 1 /max 2 >> >> >>");
        int view = fixture.object(6, 0, "<< /Type /OCG /Name (View) /Usage << /View << /ViewState /ON >> "
                + "/Print << /PrintState /OFF >> /Export << /ExportState /OFF >> >> >>");
        int en = fixture.object(7, 0, "<< /Type /OCG /Name (English) /Usage << /Language << /Lang (en-US) >> >> >>");
        int preferred = fixture.object(8, 0, "<< /Type /OCG /Name (Fallback) /Usage"
                + " << /Language << /Lang <FEFF0065006E002D00470042> /Preferred /ON >> >> >>");
        int ko = fixture.object(9, 0, "<< /Type /OCG /Name (Korean) /Usage << /Language << /Lang <EFBBBF6B6F2D4B52> >> >> >>");
        int both = fixture.object(10, 0, "<< /Type /OCG /Name (Both) /Usage << /Zoom << /min .5 >> "
                + "/View << /ViewState /OFF >> /Export << /ExportState /ON >> >> >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, commands, zoom, view, en, preferred, ko, both);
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
