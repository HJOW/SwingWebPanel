package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises local page destinations and inert external URI descriptions. / 로컬 쪽 목적지와 실행하지 않는 외부 URI 설명을 검증한다. */
public final class PdfNavigationTest {
    /** Creates the navigation test suite. / 이동 시험 모음을 만든다. */
    public PdfNavigationTest() {
    }

    /** Verifies page order and every destination view with its position parameters. / 쪽 순서와 위치 매개변수를 포함한 모든 목적지 보기를 검증한다.
     * @throws IOException if a fixture cannot be parsed / 시험 자료를 해석할 수 없을 때
     */
    public void testExplicitViews() throws IOException {
        PdfFile file = document("");
        try {
            PdfNavigation navigation = new PdfNavigation(file, new PdfCatalog(file));
            PdfNavigation.Destination pos = destination(navigation, "[3 0 R /XYZ -4 null 0]");
            Check.equal(1, pos.page, "target uses page tree order");
            Check.equal(PdfNavigation.View.POSITION, pos.view, "XYZ view");
            Check.near(-4, pos.left.doubleValue(), 0, "XYZ left coordinate");
            Check.isNull(pos.top, "XYZ retains top");
            Check.isNull(pos.zoom, "zero magnification retains the current magnification");
            Check.near(1.25, destination(navigation, "[3 0 R /XYZ null 8 1.25]").zoom.doubleValue(), 0, "positive XYZ zoom");
            Check.equal(PdfNavigation.View.PAGE, destination(navigation, "[4 0 R /Fit]").view, "fit page");
            Check.equal(PdfNavigation.View.CONTENT, destination(navigation, "[4 0 R /FitB]").view, "fit content");
            Check.near(33, destination(navigation, "[4 0 R /FitH 33]").top.doubleValue(), 0, "fit horizontal top");
            Check.isNull(destination(navigation, "[4 0 R /FitV null]").left, "fit vertical retains left");
            Check.equal(PdfNavigation.View.CONTENT_WIDTH, destination(navigation, "[4 0 R /FitBH null]").view, "fit content width");
            Check.near(18, destination(navigation, "[4 0 R /FitBV 18]").left.doubleValue(), 0, "fit content height left");
            PdfNavigation.Destination box = destination(navigation, "[3 0 R /FitR 1 2 3 4]");
            Check.near(1, box.left.doubleValue(), 0, "rectangle left");
            Check.near(2, box.bottom.doubleValue(), 0, "rectangle bottom");
            Check.near(3, box.right.doubleValue(), 0, "rectangle right");
            Check.near(4, box.top.doubleValue(), 0, "rectangle top");
            Check.isNull(destination(navigation, "[3 1 R /Fit]"), "reference from another generation");
            Check.isNull(destination(navigation, "[2 0 R /Fit]"), "page tree branch has no display index");
            rejectDestination(navigation, "[0 /Fit]", "local destination array");
            rejectDestination(navigation, "[4 0 R /FitV]", "parameter count");
            rejectDestination(navigation, "[4 0 R /XYZ null null -1]", "Negative");
            rejectDestination(navigation, "[4 0 R /FitR 4 2 3 5]", "reversed");
            rejectDestination(navigation, "[4 0 R /FitR null 2 3 4]", "Expected a number");
        } finally {
            file.close();
        }
    }

    /** Verifies exact lookup in each named destination table and the GoTo action. / 이름 목적지 표의 정확한 검색과 GoTo 동작을 검증한다.
     * @throws IOException if a fixture cannot be parsed / 시험 자료를 해석할 수 없을 때
     */
    public void testNamedDestinationsAndActions() throws IOException {
        PdfFile file = document("/Dests << /Dup [4 0 R /Fit] >> /Names << /Dests << /Names "
                + "[(Dup) << /D [3 0 R /FitB] >> <FEFF004B> [4 0 R /FitH 7]] >> >>");
        try {
            PdfNavigation navigation = new PdfNavigation(file, new PdfCatalog(file));
            Check.equal(0, destination(navigation, "/Dup").page, "legacy name object uses the legacy dictionary");
            Check.equal(1, destination(navigation, "(Dup)").page, "byte string uses the named tree");
            Check.near(7, destination(navigation, "<FEFF004B>").top.doubleValue(), 0, "byte-string key is preserved");
            Check.isNull(destination(navigation, "(dup)"), "lookup is case-sensitive");
            PdfNavigation.Target go = target(navigation, "<< /A << /S /GoTo /D (Dup) /Next << /S /URI /URI (https://unused.test/) >> >> >>", true);
            Check.equal(1, go.destination.page, "GoTo resolves local target only");
            Check.isNull(go.uri, "later actions are inert");
            Check.equal(0, target(navigation, "<< /Dest /Dup >>", false).destination.page, "direct destination");
            Check.isNull(target(navigation, "<< /A << /S /GoToR /F (other.pdf) /D [0 /Fit] >> >>", true), "remote action is inert");
        } finally {
            file.close();
        }
    }

    /** Verifies relative URI resolution, query preservation and the annotation map flag. / 상대 URI 해석·쿼리 보존·주석 맵 플래그를 검증한다.
     * @throws IOException if a fixture cannot be parsed / 시험 자료를 해석할 수 없을 때
     */
    public void testUriTargets() throws IOException {
        PdfFile file = document("/URI << /Base (https://example.test/ref/input.pdf?old#past) >>");
        try {
            PdfNavigation navigation = new PdfNavigation(file, new PdfCatalog(file));
            String body = "<< /A << /S /URI /URI (../manual%20a.pdf#test) /IsMap true >> >>";
            PdfNavigation.Target link = target(navigation, body, true);
            Check.equal("https://example.test/manual%20a.pdf#test", link.uri.toASCIIString(), "document base for relative link");
            Check.isTrue(link.map, "annotation retains its map flag");
            Check.isTrue(!target(navigation, body, false).map, "outline URI has no map coordinates");
            Check.equal("https://example.test/ref/input.pdf?new", target(navigation, "<< /A << /S /URI /URI (?new) >> >>", true)
                    .uri.toASCIIString(), "query-only link keeps the base path");
            Check.equal("https://other.test/u", target(navigation, "<< /A << /S /URI /URI (https://other.test/u) >> >>", true)
                    .uri.toASCIIString(), "absolute link retains its location");
            try {
                target(navigation, "<< /A << /S /URI /URI <C3A9> >> >>", true);
                Check.fail("non-ASCII PDF URI accepted");
            } catch (PdfException e) {
                Check.contains(e.getMessage(), "ASCII", "invalid URI diagnostic");
            }
        } finally {
            file.close();
        }
        PdfFile noBase = document("");
        try {
            PdfNavigation navigation = new PdfNavigation(noBase, new PdfCatalog(noBase));
            Check.equal("chapter.pdf#topic", target(navigation, "<< /A << /S /URI /URI (chapter.pdf#topic) >> >>", true)
                    .uri.toASCIIString(), "relative link remains relative without a document base");
        } finally {
            noBase.close();
        }
    }

    /** Creates a PDF with two pages and optional navigation metadata. / 쪽 두 개와 선택 이동 메타데이터가 있는 PDF를 만든다.
     * @param metadata additional catalog entries / 추가 카탈로그 항목
     * @return open PDF file / 열린 PDF 파일
     * @throws IOException if the generated PDF cannot be read / 생성한 PDF를 읽을 수 없을 때
     */
    private static PdfFile document(String metadata) throws IOException {
        return PdfCatalogTest.document("<< /Type /Catalog /Pages 2 0 R " + metadata + " >>",
                "<< /Type /Pages /Kids [4 0 R 3 0 R] /Count 2 /MediaBox [0 0 50 50] >>", "<< /Type /Page >>", "<< /Type /Page >>");
    }

    /** Parses and resolves a destination fixture. / 목적지 시험 자료를 읽고 해석한다.
     * @param navigation current document navigation resolver / 현재 문서 이동 해석기
     * @param input PDF syntax of the destination / 목적지의 PDF 구문
     * @return resolved page destination or null / 해석한 쪽 목적지 또는 null
     * @throws IOException if the fixture cannot be parsed or resolved / 시험 자료를 읽거나 해석할 수 없을 때
     */
    private static PdfNavigation.Destination destination(PdfNavigation navigation, String input) throws IOException {
        return navigation.destination(PdfFiltersTest.object(input));
    }

    /** Parses an annotation or outline dictionary for navigation. / 주석 또는 개요 사전을 읽어서 이동을 해석한다.
     * @param navigation current document navigation resolver / 현재 문서 이동 해석기
     * @param input PDF syntax of the item / 항목의 PDF 구문
     * @param annotation whether this is an annotation / 주석인지 여부
     * @return resolved navigation description or null / 해석한 이동 설명 또는 null
     * @throws IOException if the fixture cannot be parsed or resolved / 시험 자료를 읽거나 해석할 수 없을 때
     */
    private static PdfNavigation.Target target(PdfNavigation navigation, String input, boolean annotation) throws IOException {
        return navigation.target(PdfFiltersTest.object(input).entries(), annotation);
    }

    /** Requires a malformed destination to report its format problem. / 잘못된 목적지가 형식 문제를 보고하는지 확인한다.
     * @param navigation current document navigation resolver / 현재 문서 이동 해석기
     * @param input invalid PDF destination / 잘못된 PDF 목적지
     * @param message expected diagnostic substring / 기대하는 진단 메시지 일부
     * @throws IOException on an unexpected fixture problem / 예상하지 못한 시험 자료 오류 시
     */
    private static void rejectDestination(PdfNavigation navigation, String input, String message) throws IOException {
        try {
            destination(navigation, input);
            Check.fail("accepted invalid destination");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), message, "destination diagnostic");
        }
    }
}
