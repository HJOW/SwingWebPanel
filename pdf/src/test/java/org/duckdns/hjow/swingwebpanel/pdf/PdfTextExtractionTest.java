package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies Unicode text extraction from the same operators used for page rendering. / 쪽 렌더링과 같은 연산자에서 유니코드 텍스트 추출을 검증한다. */
public final class PdfTextExtractionTest {
    /** Creates page text extraction tests. / 쪽 텍스트 추출 시험을 만든다. */
    public PdfTextExtractionTest() {
    }

    /** Checks explicit Unicode, glyph names, text motion and an invisible OCR layer. / 명시 유니코드·글리프 이름·텍스트 이동과 보이지 않는 OCR 계층을 확인한다.
     * @throws IOException if the fixture cannot be read / 시험 자료를 읽을 수 없을 때
     */
    public void testExtractedOrderSpacingAndInvisibleText() throws IOException {
        String cmap = "begincmap 1 begincodespacerange <00> <FF> endcodespacerange "
                + "2 beginbfchar <41> <AC00> <42> <006600660069> endbfchar endcmap";
        byte[] bytes = simple("BT /T 10 Tf 1 20 Td (AB) Tj [-450 (C)] TJ 0 -12 Td 3 Tr (D) Tj ET", cmap);
        Check.equal("\uAC00ffi C\nD", extract(bytes), "explicit maps override names and hidden text is retained");
        byte[] invalid = simple("BT /T 10 Tf (AB) Tj ET", "begincmap 1 beginbfchar <41> <D800> endbfchar endcmap");
        Check.equal("AB", extract(invalid), "damaged ToUnicode falls back to standard names");
    }

    /** Checks the predefined CID collection and a form's distinct font resources. / 사전 정의 CID 문자 모음과 폼의 독립 글꼴 리소스를 확인한다.
     * @throws IOException if the fixture cannot be read / 시험 자료를 읽을 수 없을 때
     */
    public void testExtractsCidCollectionAndFormText() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 24 10] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources"
                + " << /Font << /T 5 0 R >> /XObject << /Form 8 0 R >> >> >>");
        int contents = pdf.streamObject(4, "", PdfPageContentTest.ascii("BT /T 10 Tf 0 20 Td <AC00AC01> Tj ET /Form Do"));
        int font = pdf.object(5, 0, "<< /Type /Font /Subtype /Type0 /BaseFont /Korean /Encoding /UniKS-UTF16-H /DescendantFonts [6 0 R] >>");
        int descendant = pdf.object(6, 0, "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /Korean /FontDescriptor 7 0 R"
                + " /CIDSystemInfo << /Registry (Adobe) /Ordering (Korea1) /Supplement 2 >> >>");
        int descriptor = pdf.object(7, 0, "<< /Type /FontDescriptor /FontName /Korean /Flags 4 >>");
        int form = pdf.streamObject(8, " /Type /XObject /Subtype /Form /BBox [0 0 20 20] /Matrix [1 0 0 1 0 5]"
                + " /Resources << /Font << /T 9 0 R >> >>", PdfPageContentTest.ascii("0 0 1 rg BT /T 10 Tf (F) Tj ET"));
        int local = pdf.object(9, 0, "<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>");
        byte[] bytes = PdfPageContentTest.complete(pdf, root, pages, page, contents, font, descendant, descriptor, form, local);
        Check.equal("\uAC00\uAC01\nF", extract(bytes), "Korea1 decoding and local form resources stay in content order");
    }

    /** Checks ActualText for nested character replacements and graphics-only marked content. / 중첩 문자 대체와 그림 전용 표시 콘텐츠의 ActualText를 확인한다.
     * @throws IOException if the fixture cannot be read / 시험 자료를 읽을 수 없을 때
     */
    public void testReplacementTextAcrossMarkedContent() throws IOException {
        String cmap = "begincmap 1 begincodespacerange <00> <FF> endcodespacerange "
                + "1 beginbfchar <41> <0058> endbfchar endcmap";
        String body = "BT /T 10 Tf 1 20 Td /Span << /ActualText <FEFFAC00D83DDE42> >> BDC (A) Tj "
                + "/Span << /ActualText (inner) >> BDC (B) Tj EMC EMC "
                + "0 -8 Td /Span /Named BDC (C) Tj EMC /Span << /ActualText <> >> BDC (D) Tj EMC (E) Tj ET "
                + "/Span << /ActualText <EFBBBFED959C> >> BDC 0 0 m 3 4 l S EMC";
        String expected = "\uAC00" + new String(Character.toChars(0x1F642)) + "Z\u2022E\uD55C";
        Check.equal(expected, extract(simple(body, cmap)), "ActualText precedes ToUnicode and consecutive replacements join");
        Check.equal("\u02D8\uFB01\u20AC", PdfTextStrings.decode(new byte[] { 0x18, (byte) 0x93, (byte) 0xA0 }),
                "PDFDocEncoding includes accents, ligatures and euro");
    }

    /** Builds a standalone page showing a font with a ToUnicode stream. / ToUnicode 스트림이 있는 글꼴을 표시하는 독립 쪽을 만든다.
     * @param body page text operators / 쪽 텍스트 연산자
     * @param cmap explicit Unicode mapping source / 명시 유니코드 매핑 원본
     * @return complete fixture / 완성한 시험 자료
     * @throws IOException when writing a fixture fails / 시험 자료 쓰기 실패 시
     */
    static byte[] simple(String body, String cmap) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 24 10] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /UserUnit 1000 /Resources"
                + " << /Font << /T 5 0 R >> /Properties << /Named 7 0 R >> >> >>");
        int contents = pdf.streamObject(4, "", PdfPageContentTest.ascii(body));
        int font = pdf.object(5, 0, "<< /Type /Font /Subtype /Type1 /BaseFont /Courier /ToUnicode 6 0 R >>");
        int mapping = pdf.streamObject(6, "", PdfPageContentTest.ascii(cmap));
        int replacement = pdf.object(7, 0, "<< /ActualText (Z\\200) >>");
        return PdfPageContentTest.complete(pdf, root, pages, page, contents, font, mapping, replacement);
    }

    /** Extracts text from the test document's first page. / 시험 문서의 첫 쪽에서 텍스트를 추출한다.
     * @param bytes document bytes / 문서 바이트
     * @return extracted page text / 추출한 쪽 텍스트
     * @throws IOException on PDF open or extraction errors / PDF 열기 또는 추출 오류 시
     */
    static String extract(byte[] bytes) throws IOException {
        PdfFile file = PdfFile.open(bytes);
        try {
            return new PdfPageRenderer(file).extractText(0);
        } finally {
            file.close();
        }
    }
}
