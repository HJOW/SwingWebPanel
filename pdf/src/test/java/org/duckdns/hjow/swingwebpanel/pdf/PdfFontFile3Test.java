package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests PDF integration for compact and OpenType embedded font programs. / 압축 및 OpenType 내장 글꼴 프로그램의 PDF 통합을 시험한다. */
public final class PdfFontFile3Test {
    /** Creates FontFile3 rendering tests. / FontFile3 렌더링 시험을 만든다. */
    public PdfFontFile3Test() {
    }

    /** Uses name-keyed CFF charstrings with PDF differences and widths. / PDF 차이 배열과 폭으로 이름 키 CFF charstring을 사용한다.
     * @throws IOException if a font or page cannot be constructed or rendered / 글꼴이나 쪽을 구성하거나 그릴 수 없을 때
     */
    public void testSimpleType1CAndOpenTypeCff() throws IOException {
        byte[] cff = PdfType2OutlineTest.fontBytes(glyphs(), new byte[0][], new byte[0][], new byte[] { 0, 0, 34, 0, 35 });
        // 압축 CFF와 sfnt CFF에서 같은 이름·폭과 사각형을 확인한다.
        for (int wrapped = 0; wrapped < 2; wrapped++) {
            BufferedImage image = PdfMeshTest.render(simple(wrapped == 0 ? cff : wrap("CFF ", cff),
                    wrapped == 0 ? "Type1C" : "OpenType", "Type1", " /Encoding << /Differences [65 /B /A] >>"), 1);
            pixel(image, 6, 7, Color.BLACK, "small CFF glyph selected by Differences");
            pixel(image, 9, 8, Color.WHITE, "outside the smaller embedded CFF glyph");
            pixel(image, 24, 10, Color.BLACK, "large CFF glyph after declared PDF advance");
        }
        BufferedImage inherited = PdfMeshTest.render(simple(cff, "Type1C", "Type1", ""), 1);
        pixel(inherited, 9, 9, Color.BLACK, "simple font uses its CFF built-in encoding");
    }

    /** Uses a CID-keyed CFF charset and a name-keyed font used as a CID descendant. / CID 키 CFF charset 및 CID 하위 글꼴로 활용한 이름 키 글꼴을 사용한다.
     * @throws IOException if a font or page cannot be constructed or rendered / 글꼴이나 쪽을 구성하거나 그릴 수 없을 때
     */
    public void testCidFontType0CAndOpenType() throws IOException {
        byte[] cid = PdfCffProgramTest.fixture(true, true, false, glyphs());
        // GID와 CID가 다르고 하위 글꼴 행렬을 쓰는 복합 글리프를 확인한다.
        for (int wrapped = 0; wrapped < 2; wrapped++) {
            BufferedImage image = PdfMeshTest.render(composite(wrapped == 0 ? cid : wrap("CFF ", cid),
                    wrapped == 0 ? "CIDFontType0C" : "OpenType", "01900258"), 1);
            pixel(image, 15, 15, Color.BLACK, "mapped CID 400 has the first FD-specific transformed outline");
            pixel(image, 27, 11, Color.BLACK, "mapped CID 600 follows explicit CID width");
            pixel(image, 35, 15, Color.WHITE, "smaller second charstring bounds");
        }
        byte[] simple = PdfType2OutlineTest.fontBytes(glyphs(), new byte[0][], new byte[0][], null);
        BufferedImage direct = PdfMeshTest.render(composite(wrap("CFF ", simple), "OpenType", "00010002"), 1);
        pixel(direct, 9, 9, Color.BLACK, "name-keyed CFF descendant uses CID as its GID");
    }

    /** Tests OpenType with TrueType glyf and explicitly rejects an unsupported CFF2 table. / TrueType glyf를 가진 OpenType과 CFF2 표 명시 거부를 시험한다.
     * @throws IOException on unexpected fixture errors / 예상하지 않은 시험 자료 오류 시
     */
    public void testOpenTypeGlyfAndUnsupportedOutline() throws IOException {
        byte[] glyf = PdfTrueTypeFontTest.sfnt(new byte[][] { new byte[0], PdfTrueTypeOutlineTest.square(9),
            PdfTrueTypeOutlineTest.compound(new int[] { 0x0B, 1, 0, 0, 8192 }) }, true);
        BufferedImage image = PdfMeshTest.render(simple(glyf, "OpenType", "TrueType", " /Encoding /WinAnsiEncoding"), 1);
        pixel(image, 10, 10, Color.BLACK, "OpenType glyf draws the TrueType outline");
        pixel(image, 21, 8, Color.BLACK, "OpenType glyf draws the composite outline");
        try {
            PdfMeshTest.render(simple(wrap("CFF2", new byte[] { 2, 0 }), "OpenType", "Type1", ""), 1);
            Check.fail("accepted an unsupported CFF2 program");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "CFF2", "unsupported outline diagnostic");
        }
    }

    /** Builds a PDF page containing one FontFile3-backed simple font. / FontFile3 기반 단순 글꼴 하나를 담은 PDF 쪽을 만든다.
     * @param program raw CFF or OpenType program / 원시 CFF 또는 OpenType 프로그램
     * @param format stream subtype / 스트림 하위 유형
     * @param subtype font subtype / 글꼴 하위 유형
     * @param encoding optional encoding dictionary entries / 선택 인코딩 사전 항목
     * @return complete fixture / 완성한 시험 자료
     * @throws IOException when writing a fixture fails / 시험 자료 작성 실패 시
     */
    private static byte[] simple(byte[] program, String format, String subtype, String encoding) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 50 35] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Font << /T 5 0 R >> >> >>");
        int content = pdf.streamObject(4, "", PdfPageContentTest.ascii("BT /T 20 Tf 5 6 Td (AB) Tj ET"));
        int font = pdf.object(5, 0, "<< /Type /Font /Subtype /" + subtype + " /BaseFont /TypeTwo /FirstChar 65 /LastChar 66"
                + " /Widths [750 750] /FontDescriptor 6 0 R" + encoding + " >>");
        int descriptor = pdf.object(6, 0, descriptor("TypeTwo", 7));
        int programStream = pdf.streamObject(7, " /Subtype /" + format + " /Filter /FlateDecode", PdfFiltersTest.deflate(program));
        return PdfPageContentTest.complete(pdf, root, pages, page, content, font, descriptor, programStream);
    }

    /** Builds a PDF page containing a Type 0 font and CFF descendant. / Type 0 글꼴과 CFF 하위 글꼴을 담은 PDF 쪽을 만든다.
     * @param program raw CFF or OpenType program / 원시 CFF 또는 OpenType 프로그램
     * @param format stream subtype / 스트림 하위 유형
     * @param characters hexadecimal two-byte CIDs / 16진 두 바이트 CID
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException if building the page fails / 쪽 구성에 실패할 때
     */
    private static byte[] composite(byte[] program, String format, String characters) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 50 35] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Font << /T 5 0 R >> >> >>");
        int content = pdf.streamObject(4, "", PdfPageContentTest.ascii("BT /T 20 Tf 5 6 Td <" + characters + "> Tj ET"));
        int font = pdf.object(5, 0, "<< /Type /Font /Subtype /Type0 /BaseFont /Fixture-Identity-H /Encoding /Identity-H /DescendantFonts [6 0 R] >>");
        int descendant = pdf.object(6, 0, "<< /Type /Font /Subtype /CIDFontType0 /BaseFont /Fixture /FontDescriptor 7 0 R"
                + " /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> /W [400 [1000] 600 [700]] >>");
        int descriptor = pdf.object(7, 0, descriptor("Fixture", 8));
        int programStream = pdf.streamObject(8, " /Subtype /" + format, program);
        return PdfPageContentTest.complete(pdf, root, pages, page, content, font, descendant, descriptor, programStream);
    }

    /** Creates the required fixture font descriptor fields. / 필수 시험 글꼴 설명자 필드를 만든다.
     * @param name PostScript font name / PostScript 글꼴 이름
     * @param program FontFile3 object number / FontFile3 객체 번호
     * @return serialized descriptor / 직렬화한 설명자
     */
    private static String descriptor(String name, int program) {
        return "<< /Type /FontDescriptor /FontName /" + name + " /FontFile3 " + program + " 0 R /Flags 32"
                + " /FontBBox [0 0 1000 1000] /ItalicAngle 0 /CapHeight 500 /StemV 200 /Ascent 800 /Descent -200 >>";
    }

    /** Wraps a compact outline table in a minimal OTTO directory. / 압축 외곽선 표를 최소 OTTO 디렉터리로 감싼다.
     * @param tag Compact outline table tag / 압축 외곽선 표 태그
     * @param data compact outline bytes / 압축 외곽선 바이트
     * @return minimal sfnt program / 최소 sfnt 프로그램
     * @throws IOException when writing the directory fails / 디렉터리 쓰기 실패 시
     */
    private static byte[] wrap(String tag, byte[] data) throws IOException {
        Map<String, byte[]> tables = new LinkedHashMap<String, byte[]>();
        tables.put(tag, data);
        tables.put("cmap", PdfTrueTypeFontTest.cmap());
        byte[] sfnt = PdfTrueTypeFontTest.directory(tables);
        System.arraycopy(PdfPageContentTest.ascii("OTTO"), 0, sfnt, 0, 4);
        return sfnt;
    }

    /** Supplies one empty and two distinct Type 2 glyph shapes. / 빈 글리프 하나와 서로 다른 Type 2 글리프 모양 두 개를 제공한다.
     * @return three valid charstring records / 유효 charstring 레코드 세 개
     */
    private static byte[][] glyphs() {
        return new byte[][] { { 14 }, PdfType2OutlineTest.square(350), PdfType2OutlineTest.square(150) };
    }

    /** Checks a sample pixel in upward page coordinates. / 위로 증가하는 쪽 좌표에서 표본 화소를 확인한다.
     * @param image rendered fixture / 렌더링한 시험 자료
     * @param x horizontal pixel / 가로 화소
     * @param y upward page pixel / 위로 증가하는 쪽 화소
     * @param expected expected solid colour / 기대 단색
     * @param label check description / 검사 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color expected, String label) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), label);
    }
}
