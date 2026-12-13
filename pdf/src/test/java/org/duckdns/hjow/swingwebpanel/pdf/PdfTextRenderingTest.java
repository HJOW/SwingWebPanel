package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies PDF glyph painting, clipping and text transparency. / PDF 글리프의 그리기·자르기·텍스트 투명도를 검증한다. */
public final class PdfTextRenderingTest {
    /** Creates a text rendering test instance. / 텍스트 렌더링 시험 인스턴스를 만든다. */
    public PdfTextRenderingTest() {
    }

    /** Compares the fill, stroke and deferred clipping of all eight rendering modes. / 여덟 가지 표시 모드의 채우기·획·지연 자르기를 비교한다.
     * @throws IOException if a fixture cannot be written or rendered / 시험 자료를 쓰거나 그릴 수 없을 때
     */
    public void testAllRenderingModes() throws IOException {
        // 같은 글리프로 모드마다 획 바깥, 내부, 자르기 밖, 복원 후 표식을 검사한다.
        for (int mode = 0; mode <= 7; mode++) {
            BufferedImage image = PdfMeshTest.render(document("q 0 0 40 20 re W n 1 0 0 rg 0 0 1 RG 4 w "
                    + "BT /T 25 Tf 8 8 Td " + mode + " Tr (A) Tj ET "
                    + "0 1 0 rg 0 12 40 2 re f Q 0 0 0 rg 0 22 40 2 re f", ""), 1);
            int paint = mode & 3;
            pixel(image, 13, 10, paint == 0 || paint == 2 ? Color.RED : Color.WHITE, "interior Tr " + mode);
            pixel(image, 7, 10, paint == 1 || paint == 2 ? Color.BLUE : Color.WHITE, "stroke Tr " + mode);
            pixel(image, 13, 12, Color.GREEN, "subsequent mark inside Tr " + mode);
            pixel(image, 7, 12, mode < 4 ? Color.GREEN : paint == 1 || paint == 2 ? Color.BLUE : Color.WHITE, "stroke outside clip Tr " + mode);
            pixel(image, 20, 12, mode < 4 ? Color.GREEN : Color.WHITE, "subsequent mark outside Tr " + mode);
            pixel(image, 20, 22, Color.BLACK, "Q restores the original clip Tr " + mode);
        }
    }

    /** Applies a combined glyph clip at ET and preserves the clip for empty text. / ET에서 글리프 결합 클립을 적용하고 빈 텍스트에서 클립을 유지한다.
     * @throws IOException if a fixture cannot be written or rendered / 시험 자료를 쓰거나 그릴 수 없을 때
     */
    public void testCombinedClipAndEmptyOutline() throws IOException {
        BufferedImage image = PdfMeshTest.render(document("q 0 0 30 32 re W n 1 0 0 rg "
                + "BT /T 25 Tf 8 8 Td 4 Tr (A) Tj 16 0 Td (A) Tj ET "
                + "0 1 0 rg 0 12 40 2 re f Q "
                + "BT /T 25 Tf 8 8 Td 7 Tr () Tj <00> Tj ET 0 0 1 rg 20 23 3 3 re f", ""), 1);
        pixel(image, 12, 10, Color.RED, "first mark is painted");
        pixel(image, 26, 10, Color.RED, "second mark uses the clip from before BT");
        pixel(image, 12, 12, Color.GREEN, "clip includes first outline");
        pixel(image, 26, 12, Color.GREEN, "clip includes second outline");
        pixel(image, 20, 12, Color.WHITE, "gap is outside the text clip");
        pixel(image, 31, 12, Color.WHITE, "text clip intersects prior path clip");
        pixel(image, 21, 24, Color.BLUE, "empty glyph clip preserves graphics state");
    }

    /** Checks the default knockout, explicit cumulative mode and restored state. / 기본 녹아웃·명시 누적 모드·복원한 상태를 확인한다.
     * @throws IOException if a fixture cannot be written or rendered / 시험 자료를 쓰거나 그릴 수 없을 때
     */
    public void testTextKnockoutAndSavedState() throws IOException {
        String text = "BT /T 25 Tf 8 8 Td 1 0 0 rg (A) Tj 5 0 Td 0 0 1 rg (A) Tj ET ";
        String resources = "/ExtGState << /Half << /ca .5 >> /Accum << /TK false >> /Knock << /TK true >> >>";
        BufferedImage image = PdfMeshTest.render(document("/Half gs " + text
                + "q /Accum gs 1 0 0 1 0 14 cm q /Knock gs Q " + text + "Q", resources), 1);
        near(image, 10, 13, new Color(255, 127, 127), "first glyph at half opacity");
        near(image, 16, 13, new Color(127, 127, 255), "default knockout overlap");
        near(image, 20, 13, new Color(127, 127, 255), "second glyph alone");
        near(image, 16, 27, new Color(127, 63, 191), "cumulative overlap after TK restore");
        near(image, 20, 27, new Color(127, 127, 255), "cumulative second glyph alone");
    }

    /** Checks per-glyph blend modes and persistence of the final graphics state. / 글리프별 혼합 모드와 최종 그래픽 상태의 유지를 확인한다.
     * @throws IOException if a fixture cannot be written or rendered / 시험 자료를 쓰거나 그릴 수 없을 때
     */
    public void testTextKnockoutUsesPerGlyphTransparency() throws IOException {
        String resources = "/ExtGState << /Half << /ca .5 >> /Multi << /ca .25 /BM /Multiply >> >>";
        BufferedImage image = PdfMeshTest.render(document(".8 g 0 0 48 32 re f /Half gs "
                + "BT /T 25 Tf 8 8 Td 1 0 0 rg (A) Tj /Multi gs 5 0 Td 0 0 1 rg (A) Tj ET "
                + "27 8 10 10 re f", resources), 1);
        near(image, 10, 13, new Color(229, 102, 102), "first glyph uses Normal and one-half opacity");
        near(image, 16, 13, new Color(153, 153, 204), "second glyph multiplies initial grey in overlap");
        near(image, 20, 13, new Color(153, 153, 204), "second glyph alone has the same blend");
        near(image, 30, 13, new Color(153, 153, 204), "ET preserves later colour and ExtGState");
    }

    /** Compares zero-opacity shape and opacity under knockout for fractional positions. / 소수점 위치의 녹아웃에서 알파 0의 모양과 불투명도를 비교한다.
     * @throws IOException if a fixture cannot be written or rendered / 시험 자료를 쓰거나 그릴 수 없을 때
     */
    public void testTextKnockoutAlphaSource() throws IOException {
        String resources = "/ExtGState << /ZeroOpacity << /ca 0 /AIS false >> /ZeroShape << /ca 0 /AIS true >> >>";
        String begin = "q BT /T 25 Tf 8.25 8.25 Td 1 0 0 rg (A) Tj 5 0 Td ";
        BufferedImage image = PdfMeshTest.render(document(begin + "/ZeroOpacity gs (A) Tj ET Q "
                + "1 0 0 1 0 14 cm " + begin + "/ZeroShape gs (A) Tj ET Q", resources), 1);
        pixel(image, 10, 13, Color.RED, "non-overlapping first glyph");
        pixel(image, 16, 13, Color.WHITE, "zero opacity retains shape and knocks out the first glyph");
        pixel(image, 16, 27, Color.RED, "zero shape preserves the first glyph");
        Color edge = new Color(image.getRGB(8, image.getHeight() - 1 - 13));
        Check.isTrue(edge.getGreen() > 0 && edge.getGreen() < 255, "temporary layer preserves fractional left-edge coverage");
    }

    /** Builds a page with a square font and optional extra rendering state. / 사각형 글꼴과 선택 렌더링 상태로 쪽을 만든다.
     * @param body page drawing operators / 쪽 그리기 연산자
     * @param resources additional inline resource entries / 추가 인라인 리소스 항목
     * @return serialized PDF fixture / 직렬화한 PDF 시험 자료
     * @throws IOException if the fixture cannot be written / 시험 자료를 쓸 수 없을 때
     */
    static byte[] document(String body, String resources) throws IOException {
        byte[][] glyphs = { new byte[0], PdfTrueTypeOutlineTest.square(9), new byte[0] };
        byte[] embedded = PdfTrueTypeFontTest.sfnt(glyphs, false);
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 48 32] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Font << /T 5 0 R >> "
                + resources + " >> >>");
        int content = pdf.streamObject(4, "", PdfPageContentTest.ascii(body));
        int font = pdf.object(5, 0, "<< /Type /Font /Subtype /TrueType /BaseFont /TestTrueType /FirstChar 65 /LastChar 65"
                + " /Widths [400] /Encoding /WinAnsiEncoding /FontDescriptor 6 0 R >>");
        int descriptor = pdf.object(6, 0, "<< /Type /FontDescriptor /FontName /TestTrueType /Flags 32 /FontBBox [0 0 400 400]"
                + " /ItalicAngle 0 /Ascent 400 /Descent 0 /CapHeight 400 /StemV 400 /FontFile2 7 0 R >>");
        int data = pdf.streamObject(7, " /Length1 " + embedded.length, embedded);
        return PdfPageContentTest.complete(pdf, root, pages, page, content, font, descriptor, data);
    }

    /** Compares one pixel in upward PDF coordinates at scale one. / 배율 1에서 위로 증가하는 PDF 좌표의 화소 하나를 비교한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal page coordinate / 쪽 가로 좌표
     * @param y vertical page coordinate / 쪽 세로 좌표
     * @param expected expected pixel color / 기대 화소 색
     * @param message check label / 검사 이름
     */
    private static void pixel(BufferedImage image, int x, int y, Color expected, String message) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), message);
    }

    /** Compares composite color while allowing one unit of rounding. / 한 단위 반올림 오차를 허용해 합성 색을 비교한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal page coordinate / 쪽 가로 좌표
     * @param y vertical page coordinate / 쪽 세로 좌표
     * @param expected expected RGB values / 기대 RGB 값
     * @param message check label / 검사 이름
     */
    static void near(BufferedImage image, int x, int y, Color expected, String message) {
        Color received = new Color(image.getRGB(x, image.getHeight() - 1 - y));
        Check.isTrue(Math.abs(expected.getRed() - received.getRed()) <= 1
                && Math.abs(expected.getGreen() - received.getGreen()) <= 1
                && Math.abs(expected.getBlue() - received.getBlue()) <= 1, message + " received " + received);
    }
}
