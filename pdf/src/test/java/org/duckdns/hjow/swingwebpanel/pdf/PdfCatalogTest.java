package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks catalog, page inheritance and structure tree lookup. / 카탈로그, 쪽 속성 상속과 구조 트리 검색을 검증한다. */
public final class PdfCatalogTest {

    /** Creates the catalog test suite. / 카탈로그 시험 모음을 만든다. */
    public PdfCatalogTest() {
    }

    /** Checks page order, inherited resources and rotated, clipped rectangles. / 쪽 순서·리소스 상속·회전·잘린 영역을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testPageOrderAndInheritedAttributes() throws Exception {
        PdfFile file = catalogDocument();
        try {
            PdfCatalog catalog = new PdfCatalog(file);
            List<PdfCatalog.Page> pages = catalog.pages();
            Check.equal(2, pages.size(), "leaf count independent of declared Count");
            PdfCatalog.Page first = pages.get(0);
            Check.equal(3, first.reference.number, "depth-first Kids order");
            Check.equal(270, first.rotation, "inherited negative rotation");
            Check.near(-10, first.mediaBox.left, 0, "indirect inherited MediaBox");
            Check.near(-10, first.cropBox.left, 0, "crop intersects media on the left");
            Check.near(600, first.cropBox.right, 0, "crop intersects media on the right");
            Check.near(790, first.cropBox.top, 0, "crop top from intermediate branch");
            Check.near(1.5, first.userUnit, 0, "explicit unit scale");
            Check.equal("Inherited", first.resources.entries().get("Test").name(), "inherited resources");
            PdfCatalog.Page second = pages.get(1);
            Check.equal(5, second.reference.number, "second branch order");
            Check.equal(180, second.rotation, "local rotation overrides ancestor");
            Check.equal("Local", second.resources.entries().get("Test").name(), "local resources replace inherited dictionary");
            Check.near(800, second.cropBox.top, 0, "media default when no crop");
            Check.near(1, second.userUnit, 0, "default unit scale");
        } finally {
            file.close();
        }
    }

    /** Checks exact lookup of byte names and nearest preceding numeric labels. / 바이트 이름의 정확한 검색과 직전 숫자 레이블을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testNameAndNumberTreeLookup() throws Exception {
        PdfFile file = catalogDocument();
        try {
            PdfCatalog catalog = new PdfCatalog(file);
            PdfTree names = catalog.names("Dests");
            PdfObject destination = names.name("Anchor".getBytes("US-ASCII"));
            Check.equal(3, destination.items().get(0).reference().number, "destination page");
            Check.equal("Fit", destination.items().get(1).name(), "destination view");
            Check.equal(5, names.name(new byte[] { (byte) 0xFE, (byte) 0xFF, 0, 'K' }).items().get(0).reference().number,
                    "binary destination key travels unchanged");
            Check.isNull(names.name("anchor".getBytes("US-ASCII")), "names are case-sensitive");
            Check.isNull(catalog.names("Missing").name(new byte[0]), "missing tree is empty");
            PdfTree labels = catalog.numbers("PageLabels");
            Check.equal("D", labels.number(0).entries().get("S").name(), "first number tree leaf");
            Check.equal(0, labels.numberAtOrBefore(3), "previous range start");
            Check.equal(5, labels.numberAtOrBefore(12), "subsequent range start");
            Check.equal(-1, labels.numberAtOrBefore(-1), "below first numeric key");
        } finally {
            file.close();
        }
    }

    /** Verifies all page numbering styles, Unicode prefixes and range transitions. / 모든 쪽 번호 양식·유니코드 접두어·범위 전환을 검증한다.
     * @throws IOException if the fixture cannot be parsed / 시험 자료를 해석할 수 없을 때
     */
    public void testPageLabels() throws IOException {
        PdfFile file = document("<< /Type /Catalog /Pages 2 0 R /PageLabels << /Kids [13 0 R 14 0 R] >> >>",
                "<< /Type /Pages /Kids [3 0 R 4 0 R 5 0 R 6 0 R 7 0 R 8 0 R 9 0 R 10 0 R 11 0 R 12 0 R] /Count 10 /MediaBox [0 0 20 20] >>",
                "<< /Type /Page >>", "<< /Type /Page >>", "<< /Type /Page >>", "<< /Type /Page >>", "<< /Type /Page >>",
                "<< /Type /Page >>", "<< /Type /Page >>", "<< /Type /Page >>", "<< /Type /Page >>", "<< /Type /Page >>",
                "<< /Nums [0 << /S /r /St 3994 >> 2 << /S /R /St 49 >> 3 << /S /D /St 8 /P <FEFFC7A5> >>] /Limits [0 3] >>",
                "<< /Nums [5 << /S /A /St 26 >> 7 << /S /a /St 53 >> 8 << /P <EFBBBFE8A1A8> >> 9 << >>] /Limits [5 9] >>");
        try {
            PdfCatalog catalog = new PdfCatalog(file);
            PdfPageLabels labels = catalog.pageLabels();
            String[] expected = { "mmmcmxciv", "mmmcmxcv", "XLIX", "장8", "장9", "Z", "AA", "aaa", "表", "" };
            // 각 물리적 쪽을 해당 범위에서 정한 문자와 시작값으로 확인한다.
            for (int i = 0; i < expected.length; i++) {
                Check.equal(expected[i], labels.label(i), "document label at physical page " + i);
            }
            Check.isTrue(labels == catalog.pageLabels(), "label ranges are reused");
        } finally {
            file.close();
        }
    }

    /** Verifies fallback numbering and rejects invalid or excessive labelled ranges. / 기본 쪽 번호와 잘못되거나 한도를 넘는 레이블 범위의 거부를 검증한다.
     * @throws IOException if the fixture cannot be parsed / 시험 자료를 해석할 수 없을 때
     */
    public void testPageLabelLimits() throws IOException {
        PdfFile file = labelDocument("");
        try {
            PdfPageLabels labels = new PdfCatalog(file).pageLabels();
            Check.equal("2", labels.label(1), "ordinary numbering without PageLabels");
        } finally {
            file.close();
        }
        rejectLabels("1 << /S /D >>", 0, "start at page zero");
        rejectLabels("0 << /S /D >> 2 << /S /D >>", 0, "refer to document pages");
        rejectLabels("0 << /S /D /St 0 >>", 0, "starting value");
        rejectLabels("0 << /S /Unknown >>", 0, "numbering style");
        rejectLabels("0 << /S /D /P /Name >>", 0, "prefix");
        rejectLabels("0 << /S /A /St 200000 >>", 0, "length budget");
        rejectLabels("0 << /S /R /St 9000000 >>", 0, "length budget");
        rejectLabels("0 << /S /D /St 9223372036854775807 >>", 1, "number exceeds");
    }

    /** Creates two document pages with optional label tree entries. / 선택 레이블 트리 항목과 쪽 두 개를 만든다.
     * @param labels catalog entry string or empty string for ordinary numbering / 카탈로그 항목 문자열 또는 일반 번호를 쓰는 빈 문자열
     * @return open test PDF / 열린 시험 PDF
     * @throws IOException if the fixture cannot be parsed / 시험 자료를 해석할 수 없을 때
     */
    private static PdfFile labelDocument(String labels) throws IOException {
        return document("<< /Type /Catalog /Pages 2 0 R " + labels + " >>",
                "<< /Type /Pages /Kids [3 0 R 4 0 R] /Count 2 /MediaBox [0 0 20 20] >>", "<< /Type /Page >>", "<< /Type /Page >>");
    }

    /** Confirms that an invalid label cannot be returned. / 잘못된 레이블을 반환할 수 없는지 확인한다.
     * @param pairs number tree key and value pairs / 숫자 트리 키와 값의 쌍
     * @param index physical page to request / 요청할 물리 쪽 번호
     * @param diagnostic expected diagnostic fragment / 기대하는 진단 메시지 일부
     * @throws IOException on unexpected fixture failure / 예상하지 못한 시험 자료 실패 시
     */
    private static void rejectLabels(String pairs, int index, String diagnostic) throws IOException {
        PdfFile file = labelDocument("/PageLabels << /Nums [" + pairs + "] >>");
        try {
            new PdfCatalog(file).pageLabels().label(index);
            Check.fail("accepted invalid page labels");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), diagnostic, "invalid page label");
        } finally {
            file.close();
        }
    }

    /** Rejects page cycles, incorrect bounds and overlapping names. / 순환하는 쪽 트리, 잘못된 범위, 겹치는 이름을 거부한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRejectsCyclesAndCorruptTreeBounds() throws Exception {
        PdfFile pages = document("<< /Type /Catalog /Pages 2 0 R >>", "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Pages /Kids [2 0 R] /Count 1 >>");
        try {
            new PdfCatalog(pages);
            Check.fail("page cycle was accepted");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "cyclic PDF page tree", "page cycle diagnostic");
        } finally {
            pages.close();
        }

        rejectNames("<< /Kids [3 0 R] >>", "<< /Kids [4 0 R] >>", "cyclic");
        rejectNames("<< /Kids [4 0 R 5 0 R] >>", "<< /Names [(B) 1] /Limits [(A) (B)] >>", "Limits");
        rejectNames("<< /Kids [4 0 R 5 0 R] >>", "<< /Names [(A) 1] /Limits [(A) (A)] >>", "duplicate");
    }

    /** Builds an example with nested pages and name and number trees. / 중첩된 쪽과 이름·숫자 트리를 가진 예제를 만든다.
     * @return open test document / 열린 시험 문서
     * @throws IOException if parsing fails / 해석에 실패했을 때
     */
    private static PdfFile catalogDocument() throws IOException {
        return document("<< /Type /Catalog /Pages 2 0 R /Names << /Dests 7 0 R >> /PageLabels 10 0 R >>",
                "<< /Type /Pages /Kids [4 0 R 5 0 R] /Count 9 /MediaBox 8 0 R /Resources 9 0 R /Rotate -90 >>",
                "<< /Type /Page /Parent 4 0 R /UserUnit 1.5 >>",
                "<< /Type /Pages /Parent 2 0 R /Kids [3 0 R] /Count 1 /CropBox [610 790 -20 -32] >>",
                "<< /Type /Page /Parent 2 0 R /Rotate 180 /Resources << /Test /Local >> >>",
                "<< /Names [(Anchor) [3 0 R /Fit]] /Limits [(Anchor) (Anchor)] >>",
                "<< /Kids [6 0 R 11 0 R] >>",
                "[-10 -20 600 800]", "<< /Test /Inherited >>",
                "<< /Kids [12 0 R 13 0 R] >>",
                "<< /Names [<FEFF004B> [5 0 R /Fit]] /Limits [<FEFF004B> <FEFF004B>] >>",
                "<< /Nums [0 << /S /D >>] /Limits [0 0] >>",
                "<< /Nums [5 << /P (Appendix) >>] /Limits [5 5] >>");
    }

    /** Opens a document constructed from consecutively numbered fixture objects. / 연속 번호의 시험 객체로 만든 문서를 연다.
     * @param bodies direct object values / 직접 객체의 값들
     * @return open file / 열린 파일
     * @throws IOException if it cannot be parsed / 해석할 수 없을 때
     */
    static PdfFile document(String... bodies) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int[] offsets = new int[bodies.length];
        // 객체 본문과 대응하는 파일 오프셋을 기록한다.
        for (int i = 0; i < offsets.length; i++) {
            offsets[i] = fixture.object(i + 1, 0, bodies[i]);
        }
        int xref = fixture.position();
        int size = offsets.length + 1;
        fixture.append("xref\n0 " + size + "\n");
        fixture.row(0, 65535, 'f');
        // 앞에서 기록한 오프셋으로 표를 만든다.
        for (int offset : offsets) {
            fixture.row(offset, 0, 'n');
        }
        fixture.append("trailer\n<< /Size " + size + " /Root 1 0 R >>\n");
        fixture.footer(xref);
        return PdfFile.open(fixture.data());
    }

    /** Confirms that a malformed destination tree fails during lookup preparation. / 잘못된 목적지 트리가 검색 준비 중 오류가 되는지 확인한다.
     * @param root root tree dictionary / 트리 루트 사전
     * @param child first child dictionary / 첫 자식 사전
     * @param message expected diagnostic fragment / 기대하는 진단 메시지 일부
     * @throws IOException on unexpected input failure / 예상 밖의 입력 실패 시
     */
    private static void rejectNames(String root, String child, String message) throws IOException {
        PdfFile file = document("<< /Type /Catalog /Pages 2 0 R /Names << /Dests 3 0 R >> >>",
                "<< /Type /Pages /Kids [] /Count 0 >>", root, child, "<< /Names [(A) 2] >>");
        try {
            new PdfCatalog(file).names("Dests");
            Check.fail("invalid name tree accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "name tree failure category");
            Check.contains(e.getMessage(), message, "name tree failure diagnostic");
        } finally {
            file.close();
        }
    }
}
