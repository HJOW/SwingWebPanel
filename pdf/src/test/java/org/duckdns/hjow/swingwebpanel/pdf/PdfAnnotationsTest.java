package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks annotation hit testing, visibility and metadata bounds. / 주석 좌표 대조·가시성·메타데이터 한도를 검증한다. */
public final class PdfAnnotationsTest {
    /** Creates the annotation test suite. / 주석 시험 모음을 만든다. */
    public PdfAnnotationsTest() {
    }

    /** Checks overlapping links, alternate quad geometry and read-only links. / 겹친 링크·대체 사변형 영역·읽기 전용 링크를 확인한다.
     * @throws IOException on a fixture failure / 시험 자료 오류 시
     */
    public void testLinkHitAreasAndVisibility() throws IOException {
        PdfFile file = PdfCatalogTest.document("<< /Type /Catalog /Pages 2 0 R /OCProperties"
                        + " << /OCGs [13 0 R] /D << /BaseState /ON /OFF [13 0 R] >> >> >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 /MediaBox [0 0 80 80] >>",
                "<< /Type /Page /Rotate 90 /Annots [4 0 R 5 0 R 6 0 R 7 0 R 8 0 R 9 0 R 10 0 R 11 0 R 12 0 R null] >>",
                "<< /Subtype /Link /Rect [27 25 3 3] /Dest [3 0 R /Fit] >>",
                "<< /Subtype /Link /Rect [3 3 27 25] /QuadPoints [3 12 12 12 3 3 12 3 17 14 24 14 24 22 17 22]"
                        + " /A << /S /URI /URI (top.pdf) >> >>",
                "<< /Subtype /Link /Rect [3 3 27 25] /F 64 /A << /S /URI /URI (read-only.pdf) >> >>",
                "<< /Subtype /Link /Rect [3 3 27 25] /F 6 /A << /S /URI /URI (hidden.pdf) >> >>",
                "<< /Subtype /Link /Rect [30 3 47 12] /F 36 /A << /S /URI /URI (print.pdf) >> >>",
                "<< /Subtype /Custom /Rect [3 3 27 25] /F 5 >>",
                "<< /Subtype /Link /Rect [30 30 50 42] /F 24 /A << /S /URI /URI (fixed.pdf) >> >>",
                "<< /Subtype /Link /Rect [30 59 48 70] /QuadPoints [30 60 51 60 48 70 30 70] /A << /S /URI /URI (rect.pdf) >> >>",
                "<< /Subtype /Link /Rect [3 3 27 25] /OC 13 0 R /A << /S /URI /URI (layer.pdf) >> >>",
                "<< /Type /OCG /Name (Hidden links) >>");
        try {
            PdfCatalog catalog = new PdfCatalog(file);
            PdfOptionalContent view = new PdfOptionalContent(file, catalog.entries().get("OCProperties"), 2, Locale.ENGLISH,
                    PdfOptionalContent.Event.VIEW);
            PdfOptionalContent print = new PdfOptionalContent(file, catalog.entries().get("OCProperties"), 1, Locale.ENGLISH,
                    PdfOptionalContent.Event.PRINT);
            PdfAnnotations annotations = new PdfAnnotations(file, catalog);
            List<PdfAnnotations.Annotation> page = annotations.page(0);
            Check.equal(9, page.size(), "malformed member is ignored");
            Check.isTrue(page == annotations.page(0), "parsed annotation page is cached");
            Check.equal("top.pdf", annotations.linkAt(0, 6, 7, 2, view).target.uri.toASCIIString(), "topmost Z-order quad");
            Check.equal("top.pdf", annotations.linkAt(0, 20, 18, 2, view).target.uri.toASCIIString(), "second counterclockwise quad");
            Check.equal(PdfNavigation.View.PAGE, annotations.linkAt(0, 15, 13, 2, view).target.destination.view, "gap reaches rectangle below");
            Check.isNull(annotations.linkAt(0, 35, 7, 2, view), "NoView suppresses click");
            Check.isTrue(page.get(4).visible(PdfOptionalContent.Event.PRINT, print), "NoView does not override Print");
            Check.isTrue(!page.get(3).visible(PdfOptionalContent.Event.PRINT, print), "Hidden suppresses Print");
            Check.isTrue(!page.get(5).visible(PdfOptionalContent.Event.PRINT, print), "Invisible suppresses unknown annotation type");
            Check.equal("fixed.pdf", annotations.linkAt(0, 33, 47, 2, view).target.uri.toASCIIString(), "fixed zoom and rotation");
            Check.isNull(annotations.linkAt(0, 40, 36, 2, view), "fixed link uses the adjusted rectangle");
            Check.equal("rect.pdf", annotations.linkAt(0, 35, 63, 2, view).target.uri.toASCIIString(), "outside quad falls back to Rect");
            Check.isNull(annotations.linkAt(0, 81, 63, 2, view), "outside page crop");
        } finally {
            file.close();
        }
    }

    /** Enforces the page annotation count without resolving every object reference. / 객체 참조를 모두 해석하기 전에 쪽 주석 수를 제한한다.
     * @throws IOException on unexpected fixture failure / 예상하지 못한 시험 자료 오류 시
     */
    public void testPageAnnotationCountLimit() throws IOException {
        StringBuilder list = new StringBuilder();
        // 같은 간접 주석 참조를 허용된 목록보다 많이 기록한다.
        for (int i = 0; i < 2049; i++) {
            list.append("4 0 R ");
        }
        PdfFile file = PdfCatalogTest.document("<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 /MediaBox [0 0 20 20] >>",
                "<< /Type /Page /Annots [" + list + "] >>", "<< /Subtype /Link /Rect [0 0 2 2] >>");
        try {
            new PdfAnnotations(file, new PdfCatalog(file)).page(0);
            Check.fail("accepted over-budget annotation count");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "annotation count budget", "annotation count diagnostic");
        } finally {
            file.close();
        }
    }
}
