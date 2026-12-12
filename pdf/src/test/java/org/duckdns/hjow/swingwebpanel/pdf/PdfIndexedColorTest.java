package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks palette lookup, component scaling and sample index bounds. / 팔레트 참조, 성분 비례 변환과 색인 한도를 확인한다. */
public final class PdfIndexedColorTest {

    /** Creates the palette tests. / 팔레트 시험을 만든다. */
    public PdfIndexedColorTest() {
    }

    /** Verifies default, fractional and out-of-range indices on a DeviceRGB table. / DeviceRGB 표의 초기 색인, 소수 색인과 범위 밖 색인을 확인한다.
     * @throws Exception if PDF parsing or rendering fails / PDF 해석 또는 그리기에 실패했을 때
     */
    public void testStringPaletteIndices() throws Exception {
        BufferedImage image = render("[/Indexed /DeviceRGB 2 <0000FF00FF00FF0000>]",
                "/P cs 0 0 10 10 re f .49 sc 10 0 10 10 re f .5 scn 20 0 10 10 re f "
                + "9 sc 30 0 10 10 re f -1 sc 40 0 10 10 re f /P CS 2 SC 2 w 52 5 m 58 5 l S", new byte[0]);
        pixel(image, 5, Color.BLUE, "initial palette entry is zero");
        pixel(image, 15, Color.BLUE, "fractional index rounds down");
        pixel(image, 25, Color.GREEN, "half index rounds up");
        pixel(image, 35, Color.RED, "oversized index clips to hival");
        pixel(image, 45, Color.BLUE, "negative index clips to zero");
        pixel(image, 55, Color.RED, "palette applied to stroke");
    }

    /** Verifies the non-unit component ranges of a compressed Lab palette. / 압축 Lab 팔레트의 단위 구간이 아닌 성분 범위를 검증한다.
     * @throws Exception if PDF parsing or rendering fails / PDF 해석 또는 그리기에 실패했을 때
     */
    public void testFilteredLabPalette() throws Exception {
        byte[] table = { (byte) 128, 127, (byte) 128, (byte) 255, 127, (byte) 128 };
        BufferedImage image = render("[/Indexed [/Lab << /WhitePoint [.9642 1 .8249] /Range [-1 1 -1 1] >>] 1 5 0 R]",
                "/P cs 0 0 10 10 re f 1 sc 10 0 10 10 re f", table);
        Color gray = new Color(image.getRGB(5, image.getHeight() - 6));
        Check.isTrue(gray.getRed() >= 118 && gray.getRed() <= 121
                && gray.getRed() == gray.getGreen() && gray.getRed() == gray.getBlue(), "Lab palette near L 50: " + gray);
        pixel(image, 15, Color.WHITE, "maximum palette sample becomes Lab L 100");
    }

    /** Rejects incorrect hival, lookup lengths and recursive Indexed bases. / 잘못된 hival, 참조표 길이와 재귀 색인 기본 공간을 거부한다.
     * @throws Exception on unexpected errors / 예상 밖 오류 시
     */
    public void testInvalidPaletteDefinitions() throws Exception {
        reject("[/Indexed /DeviceRGB 256 <>]", "hival");
        reject("[/Indexed /DeviceRGB 0.0 <FFFFFF>]", "hival");
        reject("[/Indexed /DeviceRGB 1 <000000>]", "lookup length");
        reject("[/Indexed /DeviceRGB 1 5 0 R]", "lookup length");
        reject("[/Indexed [/Indexed /DeviceGray 0 <00>] 0 <00>]", "cannot use an Indexed base");
    }

    /** Builds and renders a page with one palette resource. / 팔레트 리소스 하나를 갖춘 쪽을 만들어 그린다.
     * @param palette colour space definition / 색 공간 정의
     * @param operators page drawing instructions / 쪽 그리기 명령
     * @param table uncompressed lookup stream contents / 압축하지 않은 참조표 스트림 내용
     * @return rendered page / 그린 쪽
     * @throws IOException if writing or rendering the fixture fails / 시험 문서를 쓰거나 그리기에 실패했을 때
     */
    private static BufferedImage render(String palette, String operators, byte[] table) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 60 20] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /ColorSpace << /P "
                + palette + " >> >> >>");
        int drawing = fixture.streamObject(4, "", PdfPageContentTest.ascii(operators));
        int tableStream = fixture.streamObject(5, "/Filter /FlateDecode", PdfFiltersTest.deflate(table));
        PdfFile file = PdfPageContentTest.document(fixture, root, pages, page, drawing, tableStream);
        try {
            return new PdfPageRenderer(file).render(0, 1);
        } finally {
            file.close();
        }
    }

    /** Compares one result pixel at the mid-row of the palette swatches. / 팔레트 색 표본 가운데 행의 결과 화소를 비교한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal pixel coordinate / 가로 화소 좌표
     * @param expected expected opaque colour / 기대하는 불투명 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void pixel(BufferedImage image, int x, Color expected, String detail) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 6), detail);
    }

    /** Verifies an invalid palette returns a typed diagnostic. / 잘못된 팔레트의 진단 유형을 확인한다.
     * @param palette tested palette definition / 시험 팔레트 정의
     * @param diagnostic diagnostic fragment / 진단 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    private static void reject(String palette, String diagnostic) throws IOException {
        try {
            render(palette, "/P cs 0 0 10 10 re f", new byte[] { 0, 0, 0 });
            Check.fail("Invalid PDF Indexed colour space accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "palette failure category");
            Check.contains(e.getMessage(), diagnostic, "palette failure diagnostic");
        }
    }
}
