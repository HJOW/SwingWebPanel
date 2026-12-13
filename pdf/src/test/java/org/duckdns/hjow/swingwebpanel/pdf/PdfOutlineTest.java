package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.io.IOException;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests ordered PDF bookmarks with nested display and navigation information. / 중첩 표시·이동 정보가 있는 PDF 책갈피의 순서를 시험한다. */
public final class PdfOutlineTest {
    /** Creates the outline test suite. / 개요 시험 모음을 만든다. */
    public PdfOutlineTest() {
    }

    /** Checks bookmark hierarchy, styling, Unicode titles and supported destinations. / 책갈피 계층·글꼴 양식·유니코드 제목·지원 목적지를 확인한다.
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    public void testOutlineOrderAndProperties() throws IOException {
        PdfFile file = PdfCatalogTest.document("<< /Type /Catalog /Pages 2 0 R /Outlines 4 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 /MediaBox [0 0 20 20] >>", "<< /Type /Page >>",
                "<< /Type /Outlines /First 5 0 R /Last 6 0 R /Count 4 >>",
                "<< /Title <FEFFC81CBAA9> /Parent 4 0 R /Next 6 0 R /First 7 0 R /Last 7 0 R /Count 1 /Dest [3 0 R /FitH 16] /C [1 0 0] /F 3 >>",
                "<< /Title (Appendix) /Parent 4 0 R /Prev 5 0 R /First 8 0 R /Last 8 0 R /Count -1 >>",
                "<< /Title (External) /Parent 5 0 R /A << /S /URI /URI (https://example.test/book) /IsMap true >> >>",
                "<< /Title (Malformed destination) /Parent 6 0 R /Dest [3 0 R /FitR null 0 10 10] >>");
        try {
            PdfCatalog catalog = new PdfCatalog(file);
            List<PdfOutline.Item> outline = catalog.outline();
            Check.equal(2, outline.size(), "two bookmarks at root");
            Check.isTrue(outline == catalog.outline(), "outline is reused");
            PdfOutline.Item first = outline.get(0);
            Check.equal("제목", first.title, "Unicode bookmark title");
            Check.isTrue(first.open && first.bold && first.italic, "initial outline state and flags");
            Check.equal(Color.RED, first.color, "bookmark colour");
            Check.near(16, first.target.destination.top.doubleValue(), 0, "local navigation target");
            Check.equal(1, first.children.size(), "nested child count");
            Check.equal("https://example.test/book", first.children.get(0).target.uri.toASCIIString(), "nested URI target");
            Check.isTrue(!first.children.get(0).target.map, "outline URI does not use coordinates");
            PdfOutline.Item second = outline.get(1);
            Check.equal("Appendix", second.title, "second sibling");
            Check.isTrue(!second.open && second.children.size() == 1, "closed bookmark retains its child");
            Check.isNull(second.target, "outline item without action");
            Check.isNull(second.children.get(0).target, "malformed destination leaves bookmark title available");
        } finally {
            file.close();
        }
    }

    /** Tests cyclic and malformed links plus the nesting limit. / 순환·형식 오류 링크와 중첩 한도를 시험한다.
     * @throws IOException on unexpected fixture errors / 예상 밖의 시험 자료 오류 시
     */
    public void testOutlineLinkAndWorkLimits() throws IOException {
        reject("<< /Title (A) /Parent 4 0 R /Next 5 0 R >>", "cyclic");
        reject("<< /Title (A) /Parent 4 1 R >>", "Parent or Prev");
        reject("<< /Title (A) /Parent 4 0 R /Prev 5 0 R >>", "Parent or Prev");
        reject("<< /Title (A) /Parent 4 0 R /Next 6 0 R >>", "sibling list");
        String[] bodies = new String[69];
        bodies[0] = "<< /Type /Catalog /Pages 2 0 R /Outlines 4 0 R >>";
        bodies[1] = "<< /Type /Pages /Kids [3 0 R] /Count 1 /MediaBox [0 0 20 20] >>";
        bodies[2] = "<< /Type /Page >>";
        bodies[3] = "<< /First 5 0 R /Last 5 0 R >>";
        // 항목마다 자식 하나를 두어서 깊이 제한보다 한 단계 더 긴 경로를 만든다.
        for (int i = 4; i < bodies.length; i++) {
            String next = (i + 2) + " 0 R";
            bodies[i] = "<< /Title (Deep) /Parent " + i + " 0 R"
                    + (i + 1 == bodies.length ? "" : " /First " + next + " /Last " + next + " /Count 1") + " >>";
        }
        PdfFile file = PdfCatalogTest.document(bodies);
        try {
            new PdfCatalog(file).outline();
            Check.fail("accepted over-depth outline");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "depth budget", "outline depth failure");
        } finally {
            file.close();
        }
    }

    /** Checks the diagnostic for a malformed outline sibling chain. / 잘못된 개요 형제 연결의 진단을 확인한다.
     * @param first malformed first item body / 오류가 있는 첫 항목 본문
     * @param message expected error message fragment / 기대 오류 메시지 일부
     * @throws IOException on unexpected fixture errors / 예상하지 못한 시험 자료 오류 시
     */
    private static void reject(String first, String message) throws IOException {
        PdfFile file = PdfCatalogTest.document("<< /Type /Catalog /Pages 2 0 R /Outlines 4 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 /MediaBox [0 0 20 20] >>", "<< /Type /Page >>",
                "<< /First 5 0 R /Last 5 0 R >>", first, "<< /Title (B) /Parent 4 0 R /Prev 5 0 R >>");
        try {
            new PdfCatalog(file).outline();
            Check.fail("accepted a malformed outline link");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), message, "outline link diagnostic");
        } finally {
            file.close();
        }
    }
}
