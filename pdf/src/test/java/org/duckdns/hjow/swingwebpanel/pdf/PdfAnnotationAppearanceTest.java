package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks PDF annotation appearance matrices, visibility and compositing. / PDF 주석 외형의 행렬·가시성·합성을 검증한다. */
public final class PdfAnnotationAppearanceTest {
    /** Creates the annotation appearance test suite. / 주석 외형 시험 모음을 만든다. */
    public PdfAnnotationAppearanceTest() {
    }

    /** Fits a rotated form and composites its appearance with the page and other annotations. / 회전한 폼의 외형을 쪽과 다른 주석에 맞춰 합성한다.
     * @throws IOException if a fixture or render fails / 시험 자료 또는 그리기 실패 시
     */
    public void testPaintAppearanceAbovePageAndPreviousAnnotations() throws IOException {
        PdfFile file = PdfFile.open(appearances());
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            BufferedImage view = renderer.render(0, 1, Locale.ENGLISH, PdfOptionalContent.Event.VIEW);
            PdfTextRenderingTest.near(view, 12, 10, Color.RED, "translated rotated BBox lower region");
            PdfTextRenderingTest.near(view, 12, 15, Color.BLUE, "translated rotated BBox upper region");
            PdfTextRenderingTest.near(view, 20, 10, new Color(127, 0, 0), "normal On appearance multiplies the earlier red annotation");
            PdfTextRenderingTest.near(view, 20, 6, new Color(102, 204, 102), "annotation transparency sees the page backdrop");
            PdfTextRenderingTest.near(view, 38, 10, new Color(204, 204, 204), "Hidden and NoView appearances are not painted");
            PdfTextRenderingTest.near(view, 23, 28, new Color(204, 204, 204), "optional group suppresses appearance");
            PdfTextRenderingTest.near(view, 6, 30, new Color(204, 204, 204), "malformed appearance does not leave partial drawing");
            BufferedImage print = renderer.render(0, 1, Locale.ENGLISH, PdfOptionalContent.Event.PRINT);
            PdfTextRenderingTest.near(print, 20, 10, Color.RED, "widget without Print is excluded");
            PdfTextRenderingTest.near(print, 38, 10, Color.CYAN, "NoView with Print is drawn on paper");
        } finally {
            file.close();
        }
    }

    /** Maintains the screen size and orientation of a fixed annotation across zoom. / 확대율을 바꿔도 고정 주석의 화면 크기와 방향을 유지한다.
     * @throws IOException if a fixture or render fails / 시험 자료 또는 그리기 실패 시
     */
    public void testAppearanceFixedZoomAndRotation() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /MediaBox [0 0 60 45] /Count 1 /Kids [3 0 R] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Rotate 90 /Annots [4 0 R] /Parent 2 0 R >>");
        int annotation = pdf.object(4, 0, "<< /Subtype /Stamp /F 24 /Rect [10 10 20 20] /AP << /N 5 0 R >> >>");
        int form = pdf.streamObject(5, " /Subtype /Form /BBox [0 0 10 10]",
                PdfPageContentTest.ascii("1 0 0 rg 0 0 5 10 re f 0 0 1 rg 5 0 5 10 re f"));
        PdfFile file = PdfFile.open(PdfPageContentTest.complete(pdf, root, pages, page, annotation, form));
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            BufferedImage first = renderer.render(0, 1);
            BufferedImage second = renderer.render(0, 2);
            Check.equal(Color.RED.getRGB(), first.getRGB(22, 15), "upright left side at 1x");
            Check.equal(Color.BLUE.getRGB(), first.getRGB(27, 15), "upright right side at 1x");
            Check.equal(Color.WHITE.getRGB(), first.getRGB(31, 15), "out of bounds at 1x");
            Check.equal(Color.RED.getRGB(), second.getRGB(42, 25), "same upright left side from moved anchor at 2x");
            Check.equal(Color.BLUE.getRGB(), second.getRGB(47, 25), "same upright right side from moved anchor at 2x");
            Check.equal(Color.WHITE.getRGB(), second.getRGB(51, 25), "fixed appearance is not magnified");
        } finally {
            file.close();
        }
    }

    /** Builds a page containing normal, stateful, hidden and malformed appearance streams. / 보통·상태별·숨긴 외형과 잘못된 외형 스트림을 포함한 쪽을 만든다.
     * @return serialized PDF fixture / 직렬화한 PDF 시험 자료
     * @throws IOException if fixture output fails / 시험 자료 출력 실패 시
     */
    static byte[] appearances() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R /AcroForm << /Fields [6 0 R] >>"
                + " /OCProperties << /OCGs [15 0 R] /D << /OFF [15 0 R] >> >> >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /MediaBox [0 0 55 40] /Count 1 /Kids [3 0 R] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Annots [5 0 R 6 0 R 7 0 R 8 0 R 12 0 R 13 0 R] >>");
        int body = pdf.streamObject(4, "", PdfPageContentTest.ascii(".8 g 0 0 55 40 re f 0 0 3 3 re W n 1 0 1 rg"));
        int rotated = pdf.object(5, 0, "<< /Subtype /Stamp /Rect [10 8 30 18] /F 4 /AP << /N 9 0 R >> >>");
        int widget = pdf.object(6, 0, "<< /Subtype /Widget /FT /Btn /T (Sample) /V /On /Rect [18 5 28 15] /AS /On"
                + " /AP << /N << /On 10 0 R /Off 11 0 R >> /R 11 0 R >> >>");
        int hidden = pdf.object(7, 0, "<< /Subtype /Stamp /Rect [33 5 43 15] /F 6 /AP << /N 11 0 R >> >>");
        int print = pdf.object(8, 0, "<< /Subtype /Stamp /Rect [34 5 44 15] /F 36 /AP << /N 11 0 R >> >>");
        int redBlue = pdf.streamObject(9, " /Subtype /Form /BBox [0 0 10 20] /Matrix [0 1 -1 0 5 6]",
                PdfPageContentTest.ascii("1 0 0 rg 0 0 5 20 re f 0 0 1 rg 5 0 5 20 re f"));
        int green = pdf.streamObject(10, " /Subtype /Form /BBox [0 0 10 10] /Resources << /ExtGState << /G << /ca .5 /BM /Multiply >> >> >>",
                PdfPageContentTest.ascii("/G gs 0 1 0 rg 0 0 10 10 re f"));
        int cyan = pdf.streamObject(11, " /Subtype /Form /BBox [0 0 10 10]", PdfPageContentTest.ascii("0 1 1 rg 0 0 10 10 re f"));
        int bad = pdf.object(12, 0, "<< /Subtype /Stamp /Rect [2 25 13 35] /AP << /N 14 0 R >> >>");
        int optional = pdf.object(13, 0, "<< /Subtype /Stamp /Rect [19 24 29 34] /F 4 /OC 15 0 R /AP << /N 11 0 R >> >>");
        int broken = pdf.streamObject(14, " /Subtype /Form /BBox [0 0 10 10]", PdfPageContentTest.ascii("1 0 0 rg 0 0 10 10 re f Q"));
        int group = pdf.object(15, 0, "<< /Type /OCG /Name (Hidden appearance) >>");
        return PdfPageContentTest.complete(pdf, root, pages, page, body, rotated, widget, hidden, print, redBlue, green, cyan, bad, optional, broken, group);
    }
}
