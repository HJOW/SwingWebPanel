package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Font;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies bundled standard font resources, encoding maps and glyph naming. / 동봉한 표준 글꼴 리소스·인코딩 표·글리프 명명 규칙을 검증한다. */
public final class PdfFontEncodingTest {
    /** Creates PDF font data tests. / PDF 글꼴 자료 시험을 만든다. */
    public PdfFontEncodingTest() {
    }

    /** Checks all standard variants, including both symbolic faces. / 기호 글꼴 둘을 포함한 모든 표준 글꼴 변형을 확인한다.
     * @throws IOException if bundled AFM metrics cannot be read / 동봉 AFM 메트릭을 읽을 수 없을 때
     */
    public void testStandardWidthsAndFallbackFaces() throws IOException {
        String[] faces = { "Courier", "Courier-Bold", "Courier-BoldOblique", "Courier-Oblique",
            "Helvetica", "Helvetica-Bold", "Helvetica-BoldOblique", "Helvetica-Oblique",
            "Times-Roman", "Times-Bold", "Times-BoldItalic", "Times-Italic", "Symbol", "ZapfDingbats" };
        int[] expected = { 600, 600, 600, 600, 667, 722, 722, 667, 722, 722, 667, 611, 722, 974 };
        // 기호 글꼴은 같은 부호에 다른 글리프를 사용하므로 실제 이름으로 폭을 확인한다.
        for (int i = 0; i < faces.length; i++) {
            PdfStandardFonts.Face face = PdfStandardFonts.face(faces[i]);
            String glyph = i == 12 ? "Alpha" : i == 13 ? "a1" : "A";
            Check.equal(expected[i], face.width(glyph), faces[i] + " AFM glyph advance");
            Check.equal(1000, face.fallback.getSize(), "fallback uses thousand-unit design space");
            int code = i == 13 ? 33 : 65;
            Check.equal(glyph, face.encoding()[code], "built-in encoding " + faces[i]);
        }
        Check.equal(Font.BOLD | Font.ITALIC, PdfStandardFonts.face("Helvetica-BoldOblique").fallback.getStyle(), "fallback style");
        Check.isTrue(PdfStandardFonts.face("RemoteFont") == null, "only the standard fourteen names select AFM files");
    }

    /** Checks known Annex D codes and validates indirect Differences and failed ranges. / 알려진 부속서 D 코드·간접 Differences와 잘못된 범위를 확인한다.
     * @throws IOException when parsing or loading the fixture fails / 시험 자료 해석 또는 로딩 실패 시
     */
    public void testPredefinedEncodingsAndDifferences() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 24 10] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R >>");
        int changed = pdf.object(4, 0, "<< /BaseEncoding /WinAnsiEncoding /Differences 5 0 R >>");
        int differences = pdf.object(5, 0, "[65 /Aacute /f_f_i 128 /A 65 /Agrave]");
        int invalid = pdf.object(6, 0, "<< /Differences [255 /A /B] >>");
        PdfFile file = PdfFile.open(PdfPageContentTest.complete(pdf, root, pages, page, changed, differences, invalid));
        try {
            PdfFontEncoding standard = PdfFontEncoding.read(file, null, null, 0);
            Check.equal("quoteright", standard.name(0x27), "StandardEncoding quote");
            Check.equal("fi", standard.name(0xAE), "StandardEncoding fi");
            PdfFontEncoding win = PdfFontEncoding.read(file, new PdfObject(PdfObject.Type.NAME, "WinAnsiEncoding"), null, 0);
            Check.equal("quotesingle", win.name(0x27), "WinAnsi straight quote");
            Check.equal("bullet", win.name(0x81), "WinAnsi explicit unused-code bullet");
            Check.equal("space", win.name(0xA0), "WinAnsi nonbreaking space");
            Check.equal("hyphen", win.name(0xAD), "WinAnsi soft hyphen outline");
            Check.equal("onequarter", win.name(0xBC), "WinAnsi quarter");
            PdfFontEncoding mac = PdfFontEncoding.read(file, new PdfObject(PdfObject.Type.NAME, "MacRomanEncoding"), null, 0);
            Check.equal("currency", mac.name(0xDB), "PDF preserves the former Mac currency code");
            Check.equal("space", mac.name(0xCA), "MacRoman duplicated space");
            Check.isTrue(mac.name(0xF0) == null, "PDF MacRoman leaves the Apple logo unassigned");
            PdfFontEncoding expert = PdfFontEncoding.read(file, new PdfObject(PdfObject.Type.NAME, "MacExpertEncoding"), null, 0);
            Check.equal("Asmall", expert.name(0x61), "MacExpert alphabetic small capital");
            Check.equal("Adieresissmall", expert.name(0x8A), "MacExpert uses the canonical Adobe glyph name");
            Check.equal("hyphensuperior", expert.name(0xD1), "MacExpert superior hyphen");
            Check.isNull(expert.name(0x41), "MacExpert has sparse ASCII glyph assignments");
            PdfFontEncoding doc = PdfFontEncoding.read(file, new PdfObject(PdfObject.Type.NAME, "PDFDocEncoding"), null, 0);
            Check.equal("hungarumlaut", doc.name(0x1C), "PDFDocEncoding low accent");
            Check.equal("Lslash", doc.name(0x95), "PDFDocEncoding high L");
            Check.equal("Euro", doc.name(0xA0), "PDFDocEncoding euro");
            Check.isTrue(doc.name(0xAD) == null, "PDFDocEncoding unused code");
            PdfFontEncoding rewritten = PdfFontEncoding.read(file, new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(4, 0)), null, 0);
            Check.equal("Agrave", rewritten.name(65), "later Difference wins at the same code");
            Check.equal("f_f_i", rewritten.name(66), "names increment a Differences span");
            Check.equal("A", rewritten.name(128), "second numeric start resets the cursor");
            Check.equal("B", win.name(66), "reading differences never mutates the shared base encoding");
            try {
                PdfFontEncoding.read(file, new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(6, 0)), null, 0);
                Check.fail("accepted a Differences span over code 255");
            } catch (PdfException e) {
                Check.contains(e.getMessage(), "Differences", "font encoding range error");
            }
        } finally {
            file.close();
        }
    }

    /** Checks known, suffixed, compound and generated glyph names. / 알려진·접미어·결합·생성 글리프 이름을 확인한다.
     * @throws IOException if bundled glyph data cannot be read / 동봉 글리프 자료를 읽을 수 없을 때
     */
    public void testUnicodeGlyphNamingRules() throws IOException {
        Check.equal("Á", PdfGlyphNames.unicode("Aacute.alt", false), "suffix is ignored for lookup");
        Check.equal("ffi", PdfGlyphNames.unicode("f_f_i", false), "compound name maps each component");
        Check.equal("Á", PdfGlyphNames.unicode("uni00410301", false), "uni may spell multiple BMP scalars");
        Check.equal(new String(Character.toChars(0x1F642)), PdfGlyphNames.unicode("u1F642", false), "u may spell supplementary scalars");
        Check.equal("", PdfGlyphNames.unicode("uniD83DDE42", false), "uni disallows UTF-16 surrogate values");
        Check.equal("", PdfGlyphNames.unicode("u1f642", false), "lowercase hex is outside the Adobe naming rule");
        Check.equal("✁", PdfGlyphNames.unicode("a1", true), "Zapf Dingbats mapping");
        Check.equal("", PdfGlyphNames.unicode("a1", false), "Zapf names do not apply to unrelated faces");
    }
}
