package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies embedded TrueType geometry, name fallback and text advances. / 내장 TrueType 기하·이름 대체·텍스트 전진 폭을 검증한다. */
public final class PdfTrueTypeOutlineTest {
    /** Creates a TrueType outline test instance. / TrueType 외곽선 시험 인스턴스를 만든다. */
    public PdfTrueTypeOutlineTest() {
    }

    /** Verifies implied points, repeated point flags and quadratic curve closure. / 암시 점·반복 점 플래그·2차 곡선 닫힘을 확인한다.
     * @throws IOException if a fixture is malformed / 시험 자료에 오류가 있을 때
     */
    public void testSimpleCurvesAndImpliedMidpoints() throws IOException {
        PdfTrueTypeFont font = font(square(8), new byte[0]);
        PathIterator path = PdfTrueTypeOutline.glyph(font, 1, null).outline.getPathIterator(null);
        double[] positions = new double[6];
        Check.equal(PathIterator.SEG_MOVETO, path.currentSegment(positions), "all-off-curve start segment");
        closeTo(0, positions[0], "implicit first position x");
        closeTo(.2, positions[1], "implicit first position y");
        // 네 제어점이 각각 연속하는 암시 중점까지 하나의 2차 곡선을 만든다.
        for (int i = 0; i < 4; i++) {
            path.next();
            Check.equal(PathIterator.SEG_QUADTO, path.currentSegment(positions), "quadratic corner");
        }
        closeTo(0, positions[2], "implicit last segment destination x");
        closeTo(.2, positions[3], "implicit last segment destination y");
        path.next();
        Check.equal(PathIterator.SEG_CLOSE, path.currentSegment(positions), "contour closes");
    }

    /** Verifies transformed compounds, scaled offsets and point attachment. / 변환한 복합 글리프·배율 적용한 오프셋·점 연결을 확인한다.
     * @throws IOException if a fixture is malformed / 시험 자료에 오류가 있을 때
     */
    public void testCompositeTransformsAndPointAttachment() throws IOException {
        PdfTrueTypeFont font = font(square(9), compound(new int[] { 0x23, 1, 0, 0, 0x09, 1, 1, 0, 8192 }));
        Rectangle2D bounds = PdfTrueTypeOutline.glyph(font, 2, null).outline.getBounds2D();
        closeTo(.6, bounds.getWidth(), "attached half-size square width");
        closeTo(.4, bounds.getHeight(), "original square height");
        PdfTrueTypeFont rotated = font(square(9), compound(new int[] { 0x0883, 1, 100, 0, 0, 16384, -16384, 0 }));
        bounds = PdfTrueTypeOutline.glyph(rotated, 2, null).outline.getBounds2D();
        closeTo(-.4, bounds.getMinX(), "rotated glyph left side");
        closeTo(.1, bounds.getMinY(), "component shift rotates with the outline");
        closeTo(.5, bounds.getMaxY(), "rotated glyph top");
    }

    /** Verifies that malformed flag runs and recursive or disconnected components fail. / 잘못된 플래그 반복과 재귀 또는 연결 오류 구성 요소의 실패를 확인한다.
     * @throws IOException if a fixture cannot be written / 시험 자료를 쓸 수 없을 때
     */
    public void testInvalidOutlineRecords() throws IOException {
        byte[] repeated = square(9);
        repeated[15] = 4;
        rejects(font(repeated, new byte[0]), 1, "repeated flags");
        rejects(font(square(9), compound(new int[] { 3, 2, 0, 0 })), 2, "Cyclic");
        rejects(font(square(9), compound(new int[] { 1, 1, 0, 0 })), 2, "point attachment");
    }

    /** Draws real FontFile2 outlines and uses the PDF-supplied advances and name differences. / 실제 FontFile2 외곽선을 그리며 PDF 선언 전진 폭과 이름 차이를 사용한다.
     * @throws IOException if embedded data or rendering fails / 내장 자료 또는 그리기 실패 시
     */
    public void testEmbeddedTrueTypeOutlineAndPdfWidths() throws IOException {
        byte[][] glyphs = { new byte[0], square(9), compound(new int[] { 0x23, 1, 0, 0, 0x09, 1, 1, 0, 8192 }) };
        byte[] post = post();
        byte[] embedded = PdfTrueTypeFontTest.sfnt(glyphs, false, post);
        PdfTrueTypeFont parsed = new PdfTrueTypeFont(new PdfSfnt(embedded, 0));
        Check.equal(2, parsed.glyphId(66, "customAlt", false), "custom PostScript name fallback");
        Check.equal(1, parsed.glyphId(67, "D", false), "standard PostScript name fallback");
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 40 22] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Font << /T 5 0 R >> >> >>");
        int content = pdf.streamObject(4, "", PdfPageContentTest.ascii("BT /T 20 Tf 6 6 Td (AB) Tj ET"));
        int font = pdf.object(5, 0, "<< /Type /Font /Subtype /TrueType /BaseFont /TestTrueType /FirstChar 65 /LastChar 66"
                + " /Widths [850 850] /Encoding << /BaseEncoding /WinAnsiEncoding /Differences [66 /customAlt] >>"
                + " /FontDescriptor 6 0 R /ToUnicode 8 0 R >>");
        int descriptor = pdf.object(6, 0, "<< /Type /FontDescriptor /FontName /TestTrueType /Flags 32 /FontBBox [0 0 600 400]"
                + " /ItalicAngle 0 /Ascent 400 /Descent 0 /CapHeight 400 /StemV 400 /FontFile2 7 0 R >>");
        int data = pdf.streamObject(7, " /Length1 " + embedded.length, embedded);
        int unicode = pdf.streamObject(8, "", PdfPageContentTest.ascii("begincmap 1 begincodespacerange <00> <FF> endcodespacerange"
                + " 1 beginbfchar <42> <0800> endbfchar endcmap"));
        byte[] source = PdfPageContentTest.complete(pdf, root, pages, page, content, font, descriptor, data, unicode);
        BufferedImage image = PdfMeshTest.render(source, 1);
        Check.equal(Color.BLACK.getRGB(), image.getRGB(8, 12), "first normalized square");
        Check.equal(Color.WHITE.getRGB(), image.getRGB(19, 12), "space from explicit width");
        Check.equal(Color.BLACK.getRGB(), image.getRGB(24, 12), "second glyph starts at the PDF advance");
        Check.equal(Color.BLACK.getRGB(), image.getRGB(33, 13), "second glyph includes the point-attached half");
        Check.equal(Color.WHITE.getRGB(), image.getRGB(33, 10), "past the shorter attached half");
        File fallback = PdfFallbackFontTest.face(new int[] { PdfFallbackFontTest.FIRST }, 650);
        try {
            PdfFallbackFonts fonts = PdfFallbackFonts.load(new File[] { fallback });
            Check.isTrue(PdfMissingFontTest.equal(image, PdfFallbackFontTest.render(source, fonts)),
                    "the embedded program takes precedence over the file matching ToUnicode");
        } finally {
            fallback.delete();
        }
    }

    /** Builds a validated font with two provided outlines. / 제공한 외곽선 두 개로 검증한 글꼴을 만든다.
     * @param first outline for glyph 1 / 글리프 1 외곽선
     * @param second outline for glyph 2 / 글리프 2 외곽선
     * @return parsed TrueType fixture / 해석한 TrueType 시험 자료
     * @throws IOException when the font cannot be parsed / 글꼴을 해석할 수 없을 때
     */
    private static PdfTrueTypeFont font(byte[] first, byte[] second) throws IOException {
        return new PdfTrueTypeFont(new PdfSfnt(PdfTrueTypeFontTest.sfnt(new byte[][] { new byte[0], first, second }, false), 0));
    }

    /** Encodes a square contour using a run of four point flags. / 점 플래그 네 개의 반복으로 정사각형 윤곽을 부호화한다.
     * @param flag repeated point flag / 반복 점 플래그
     * @return encoded simple glyph / 부호화한 단순 글리프
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    static byte[] square(int flag) throws IOException {
        ByteArrayOutputStream target = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(target);
        output.writeShort(1);
        output.writeShort(0);
        output.writeShort(0);
        output.writeShort(400);
        output.writeShort(400);
        output.writeShort(3);
        output.writeShort(0);
        output.writeByte(flag);
        output.writeByte(3);
        // 첫 네 워드는 x 증분이며 마지막 네 워드는 y 증분이다.
        for (int delta : new int[] { 0, 400, 0, -400, 0, 0, 400, 0 }) {
            output.writeShort(delta);
        }
        return target.toByteArray();
    }

    /** Encodes one or more compound component records. / 복합 글리프 성분 레코드를 하나 이상 부호화한다.
     * @param records unsigned or signed component words / 부호 있거나 없는 구성 요소 워드
     * @return encoded compound glyph / 부호화한 복합 글리프
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    static byte[] compound(int[] records) throws IOException {
        ByteArrayOutputStream target = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(target);
        output.writeShort(-1);
        output.write(new byte[8]);
        // 호출자가 구성 요소 플래그·색인·인수·변환을 순서대로 지정한다.
        for (int word : records) {
            output.writeShort(word);
        }
        return target.toByteArray();
    }

    /** Builds a post table with a standard name and one custom name. / 표준 이름과 사용자 이름 하나가 있는 post 표를 만든다.
     * @return encoded post 2.0 table / 부호화한 post 2.0 표
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static byte[] post() throws IOException {
        ByteArrayOutputStream target = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(target);
        output.writeInt(0x00020000);
        output.write(new byte[28]);
        output.writeShort(3);
        output.writeShort(0);
        output.writeShort(39);
        output.writeShort(258);
        output.writeByte("customAlt".length());
        output.writeBytes("customAlt");
        return target.toByteArray();
    }

    /** Checks the diagnostic for a rejected outline. / 거부한 외곽선의 진단을 확인한다.
     * @param font validated font tables / 검증한 글꼴 표
     * @param id glyph under test / 시험할 글리프
     * @param message expected diagnostic substring / 예상 진단 일부
     * @throws IOException if an unexpected input error occurs / 예상하지 않은 입력 오류 시
     */
    private static void rejects(PdfTrueTypeFont font, int id, String message) throws IOException {
        try {
            PdfTrueTypeOutline.glyph(font, id, null);
            Check.fail("accepted malformed TrueType outline");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), message, "TrueType outline diagnostics");
        }
    }

    /** Compares normalized positions with rounding tolerance. / 반올림 오차를 허용해 정규화한 위치를 비교한다.
     * @param expected known position / 기대 위치
     * @param actual measured position / 측정 위치
     * @param message check label / 검사 이름
     */
    private static void closeTo(double expected, double actual, String message) {
        Check.isTrue(Math.abs(expected - actual) < 1e-10, message + " expected " + expected + " got " + actual);
    }
}
