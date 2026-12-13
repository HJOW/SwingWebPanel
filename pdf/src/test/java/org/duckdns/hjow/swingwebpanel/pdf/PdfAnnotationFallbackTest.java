package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks read-only widget fallback and simple link outlines. / 읽기 전용 위젯의 대체 외형과 단순 링크 외곽선을 검증한다. */
public final class PdfAnnotationFallbackTest {
    /** Creates the annotation fallback test suite. / 주석 대체 외형 시험 모음을 만든다. */
    public PdfAnnotationFallbackTest() {
    }

    /** Checks fallback ink, background, borders and saved-appearance precedence. / 대체 글자·배경·테두리와 저장 외형 우선순위를 확인한다.
     * @throws IOException if the fixture cannot be rendered / 시험 자료를 그릴 수 없을 때
     */
    public void testFormAndLinkFallback() throws IOException {
        BufferedImage image = PdfMeshTest.render(document(), 1);
        Check.isTrue(ink(image, 33, 43, 53, 54, Color.RED) > 0, "right-aligned text uses DA red");
        Check.equal(0, ink(image, 5, 43, 32, 54, Color.RED), "text does not leak into the left side");
        PdfTextRenderingTest.near(image, 9, 51, new Color(179, 179, 179), "widget MK background");
        PdfTextRenderingTest.near(image, 9, 41, Color.BLUE, "widget underline uses BC colour");
        Check.isTrue(ink(image, 62, 41, 88, 54, Color.BLUE) > 0, "choice label is painted in DA blue");
        Check.isTrue(ink(image, 4, 18, 18, 32, Color.BLACK) > 5, "selected checkbox has a static mark");
        Check.equal(0, ink(image, 20, 18, 34, 32, Color.BLACK), "Off button has no mark");
        PdfTextRenderingTest.near(image, 65, 23, Color.RED, "stored Yes appearance overrides MK fallback");
        int green = ink(image, 4, 3, 33, 5, Color.GREEN);
        Check.isTrue(green > 8 && green < 45, "BS dash pattern takes priority over zero-width Border");
        Check.equal(0, ink(image, 42, 3, 62, 13, Color.BLACK), "zero-width Border hides default link outline");
        Check.isTrue(ink(image, 6, 61, 30, 69, Color.BLACK) > 0, "multiline field paints wrapped rows");
        Check.isTrue(ink(image, 6, 70, 30, 79, Color.BLACK) > 0, "multiline field paints its first row");
    }

    /** Builds a PDF with read-only fallback fields, link borders and one saved appearance. / 읽기 전용 대체 필드·링크 테두리·저장 외형 하나가 있는 PDF를 만든다.
     * @return serialized PDF fixture / 직렬화한 PDF 시험 자료
     * @throws IOException if fixture output fails / 시험 자료 출력 실패 시
     */
    private static byte[] document() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R /AcroForm << /Fields [4 0 R 5 0 R 6 0 R 7 0 R 8 0 R 13 0 R] >> >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /MediaBox [0 0 120 82] /Count 1 /Kids [3 0 R] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Annots [4 0 R 5 0 R 6 0 R 7 0 R 8 0 R 11 0 R 12 0 R 13 0 R] >>");
        int text = pdf.object(4, 0, "<< /Subtype /Widget /FT /Tx /T (Name) /Rect [4 40 55 55] /V (III) /Q 2"
                + " /DA (/Helv 10 Tf 1 0 0 rg /Ignored Do) /MK << /BG [.7] /BC [0 0 1] >> /BS << /W 2 /S /U >> >>");
        int choice = pdf.object(5, 0, "<< /Subtype /Widget /FT /Ch /T (Choice) /Rect [60 40 110 55] /V (A)"
                + " /Opt [[(A) (WWW)]] /DA (/Cour 10 Tf 0 0 1 rg) >>");
        int yes = pdf.object(6, 0, "<< /Subtype /Widget /FT /Btn /T (Yes) /Rect [4 18 18 32] /V /On >>");
        int off = pdf.object(7, 0, "<< /Subtype /Widget /FT /Btn /T (Off) /Rect [20 18 34 32] /V /On /AS /Off >>");
        int stored = pdf.object(8, 0, "<< /Subtype /Widget /FT /Btn /T (Saved) /Rect [60 18 78 32] /V /Yes"
                + " /AP << /N << /Yes 9 0 R /Off 10 0 R >> >> /MK << /BG [0 1 0] >> >>");
        int red = pdf.streamObject(9, " /Subtype /Form /BBox [0 0 10 10]", PdfPageContentTest.ascii("1 0 0 rg 0 0 10 10 re f"));
        int blue = pdf.streamObject(10, " /Subtype /Form /BBox [0 0 10 10]", PdfPageContentTest.ascii("0 0 1 rg 0 0 10 10 re f"));
        int dashed = pdf.object(11, 0, "<< /Subtype /Link /Rect [3 3 34 13] /C [0 1 0] /Border [0 0 0]"
                + " /BS << /S /D /D [3 3] /W 2 >> /Dest [3 0 R /Fit] >>");
        int plain = pdf.object(12, 0, "<< /Subtype /Link /Rect [42 3 62 13] /Border [0 0 0] /Dest [3 0 R /Fit] >>");
        int wrapped = pdf.object(13, 0, "<< /Subtype /Widget /FT /Tx /T (Wrap) /Rect [4 56 38 81] /Ff 4096"
                + " /DA (/Cour 8 Tf 0 g) /V (this text must wrap) >>");
        return PdfPageContentTest.complete(pdf, root, pages, page, text, choice, yes, off, stored, red, blue, dashed, plain, wrapped);
    }

    /** Counts strongly colored pixels inside a rectangle in upward page coordinates. / 위로 증가하는 쪽 좌표의 직사각형에서 진한 지정 색 화소 수를 센다.
     * @param image rendered 1× page / 배율 1로 그린 쪽
     * @param left first horizontal coordinate / 첫 가로 좌표
     * @param bottom first vertical coordinate / 첫 세로 좌표
     * @param right exclusive horizontal edge / 제외하는 가로 경계
     * @param top exclusive vertical edge / 제외하는 세로 경계
     * @param color expected strong color / 기대하는 진한 색
     * @return matching pixel count / 일치하는 화소 수
     */
    private static int ink(BufferedImage image, int left, int bottom, int right, int top, Color color) {
        int count = 0;
        // PDF의 위쪽 증가 좌표를 이미지 행으로 바꾸어 지정한 영역만 확인한다.
        for (int y = bottom; y < top; y++) {
            // 글꼴 가장자리 안티앨리어싱의 변동을 허용한다.
            for (int x = left; x < right; x++) {
                Color found = new Color(image.getRGB(x, image.getHeight() - 1 - y));
                if (Math.abs(found.getRed() - color.getRed()) < 64 && Math.abs(found.getGreen() - color.getGreen()) < 64
                        && Math.abs(found.getBlue() - color.getBlue()) < 64) {
                    count++;
                }
            }
        }
        return count;
    }
}
