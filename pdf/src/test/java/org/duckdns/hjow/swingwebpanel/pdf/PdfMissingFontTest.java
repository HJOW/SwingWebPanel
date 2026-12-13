package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks Unicode substitution when PDF resources lack embedded outlines. / PDF 리소스에 내장 외곽선이 없을 때 유니코드 대체를 확인한다. */
public final class PdfMissingFontTest {
    /** Creates missing font tests. / 누락 글꼴 시험을 만든다. */
    public PdfMissingFontTest() {
    }

    /** Checks simple and CID fallback glyphs against known Latin glyphs at the same PDF advances. / 같은 PDF 전진 위치의 알려진 라틴 글리프로 단순·CID 대체 글리프를 확인한다.
     * @throws IOException if a fixture cannot be rendered / 시험 자료를 그릴 수 없을 때
     */
    public void testMissingGlyphsUseUnicodeAndKeepPdfWidths() throws IOException {
        String body = "BT /T 20 Tf 12 18 Td (AB) Tj ET";
        BufferedImage expected = PdfMeshTest.render(simple(body, "/WinAnsiEncoding", ""), 1);
        String latin = "begincmap 1 begincodespacerange <00> <FF> endcodespacerange"
                + " 2 beginbfchar <41> <0041> <42> <0042> endbfchar endcmap";
        BufferedImage simple = PdfMeshTest.render(simple(body, "<< /Differences [65 /unknownA /unknownB] >>", latin), 1);
        same(expected, simple, "missing simple encoding names choose ToUnicode outlines");
        BufferedImage cid = PdfMeshTest.render(composite("Identity-H", "Identity", "<00010002>", 18, latinCid()), 1);
        same(expected, cid, "missing CID outlines use ToUnicode and original DW");
    }

    /** Checks vertical fallback positioning and named Korean collection substitution. / 세로 대체 위치와 이름 한국어 문자 모음 대체를 확인한다.
     * @throws IOException if a fixture cannot be rendered / 시험 자료를 그릴 수 없을 때
     */
    public void testVerticalOriginAndNamedCollectionSubstitution() throws IOException {
        BufferedImage reference = PdfMeshTest.render(simple("BT /T 20 Tf 12 47 Td (A) Tj 0 -17 Td (B) Tj ET", "/WinAnsiEncoding", ""), 1);
        BufferedImage vertical = PdfMeshTest.render(composite("Identity-V", "Identity", "<00010002>", 47, latinCid()), 1);
        same(reference, vertical, "vertical fallback uses the W2 origin and advance");
        String korean = "begincmap 1 begincodespacerange <0000> <FFFF> endcodespacerange"
                + " 2 beginbfchar <0001> <AC00> <0002> <AC01> endbfchar endcmap";
        BufferedImage text = PdfMeshTest.render(composite("Identity-H", "Identity", "<00010002>", 18, korean), 1);
        BufferedImage collection = PdfMeshTest.render(composite("UniKS-UTF16-H", "Korea1", "<AC00AC01>", 18, ""), 1);
        same(text, collection, "CJK character collection chooses the same outlines as ToUnicode");
        Font logical = new Font(Font.DIALOG, Font.PLAIN, 1000);
        if (logical.canDisplay('\uAC00')) {
            BufferedImage unknown = PdfMeshTest.render(composite("Identity-H", "Identity", "<00010002>", 18, ""), 1);
            Check.isTrue(!equal(unknown, collection), "an available Korean platform font draws distinct Hangul glyphs");
        }
    }

    /** Produces an explicit two-byte Latin Unicode map. / 명시 두 바이트 라틴 유니코드 매핑을 만든다.
     * @return two mapped raw codes / 두 매핑 원시 코드
     */
    private static String latinCid() {
        return "begincmap 1 begincodespacerange <0000> <FFFF> endcodespacerange"
                + " 2 beginbfchar <0001> <0041> <0002> <0042> endbfchar endcmap";
    }

    /** Creates a simple font fixture with no embedded program. / 내장 프로그램 없는 단순 글꼴 시험 자료를 만든다.
     * @param body page content operations / 쪽 콘텐츠 연산
     * @param encoding PDF Encoding name or dictionary / PDF Encoding 이름 또는 사전
     * @param unicode optional ToUnicode program / 선택 ToUnicode 프로그램
     * @return complete PDF bytes / 완성 PDF 바이트
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static byte[] simple(String body, String encoding, String unicode) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 60 70] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Font << /T 5 0 R >> >> >>");
        int contents = pdf.streamObject(4, "", PdfPageContentTest.ascii(body));
        int font = pdf.object(5, 0, "<< /Type /Font /Subtype /Type1 /BaseFont /SwingFixtureMissing"
                + " /FirstChar 65 /LastChar 66 /Widths [850 850] /Encoding " + encoding
                + (unicode.length() == 0 ? "" : " /ToUnicode 6 0 R") + " >>");
        int mapping = pdf.streamObject(6, "", PdfPageContentTest.ascii(unicode));
        return PdfPageContentTest.complete(pdf, root, pages, page, contents, font, mapping);
    }

    /** Creates a missing Type 2 CIDFont with optional ToUnicode and native metrics. / 선택 ToUnicode와 원래 메트릭으로 누락 Type 2 CIDFont를 만든다.
     * @param encoding predefined CMap name / 사전 정의 CMap 이름
     * @param ordering CID ordering / CID 배열 순서
     * @param input original encoded text string / 원래 부호화한 텍스트 문자열
     * @param y starting text y coordinate / 시작 텍스트 y 좌표
     * @param unicode optional ToUnicode program / 선택 ToUnicode 프로그램
     * @return complete PDF bytes / 완성 PDF 바이트
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static byte[] composite(String encoding, String ordering, String input, int y, String unicode) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 60 70] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Font << /T 5 0 R >> >> >>");
        int contents = pdf.streamObject(4, "", PdfPageContentTest.ascii("BT /T 20 Tf 12 " + y + " Td " + input + " Tj ET"));
        int font = pdf.object(5, 0, "<< /Type /Font /Subtype /Type0 /BaseFont /SwingFixtureMissing /Encoding /"
                + encoding + " /DescendantFonts [6 0 R]" + (unicode.length() == 0 ? "" : " /ToUnicode 8 0 R") + " >>");
        int descendant = pdf.object(6, 0, "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /SwingFixtureMissing /FontDescriptor 7 0 R"
                + " /CIDSystemInfo << /Registry (Adobe) /Ordering (" + ordering + ") /Supplement 0 >>"
                + " /DW 850 /W2 [1 [-850 0 0 -850 0 0]] >>");
        int descriptor = pdf.object(7, 0, "<< /Type /FontDescriptor /FontName /SwingFixtureMissing /Flags 32 >>");
        int mapping = pdf.streamObject(8, "", PdfPageContentTest.ascii(unicode));
        return PdfPageContentTest.complete(pdf, root, pages, page, contents, font, descendant, descriptor, mapping);
    }

    /** Checks that two page rasters are identical. / 두 쪽 래스터가 같은지 확인한다.
     * @param expected reference render / 참조 렌더
     * @param actual fallback render / 대체 렌더
     * @param message check label / 검사 이름
     */
    private static void same(BufferedImage expected, BufferedImage actual, String message) {
        Check.isTrue(equal(expected, actual), message);
    }

    /** Compares every pixel of the fixed-size fixture pages. / 고정 크기 시험 쪽의 모든 화소를 비교한다.
     * @param expected reference render / 참조 렌더
     * @param actual fallback render / 대체 렌더
     * @return whether the rasters match / 래스터가 같은지 여부
     */
    private static boolean equal(BufferedImage expected, BufferedImage actual) {
        // 대체 글꼴의 모양과 PDF 위치를 비교하려고 각 이미지의 모든 화소를 검사한다.
        for (int y = 0; y < expected.getHeight(); y++) {
            // 같은 좌표에서 하나라도 다르면 모양 또는 위치가 달라진 것이다.
            for (int x = 0; x < expected.getWidth(); x++) {
                if (expected.getRGB(x, y) != actual.getRGB(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }
}
