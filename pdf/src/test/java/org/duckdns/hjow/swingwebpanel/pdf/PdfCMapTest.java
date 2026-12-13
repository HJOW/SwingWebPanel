package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises variable-width CMaps and inherited CID mappings from PDF streams. / PDF 스트림의 가변 너비 CMap과 상속 CID 매핑을 시험한다. */
public final class PdfCMapTest {
    /** Creates encoding CMap tests. / 인코딩 CMap 시험을 만든다. */
    public PdfCMapTest() {
    }

    /** Decodes one through four bytes, rectangular ranges and notdef substitutions. / 1~4바이트와 직사각형 범위, notdef 대체를 디코딩한다.
     * @throws IOException when parsing the CMap fixture fails / CMap 시험 자료 해석 실패 시
     */
    public void testMixedCodespacesAndSubstitutions() throws IOException {
        PdfCMap map = read("", "4 begincodespacerange <00> <7F> <8140> <82FC> <901010> <902020> <F0010000> <F001FFFF> endcodespacerange"
                + " 3 begincidchar <22> 100 <901312> 101 <F001EEFF> 102 endcidchar"
                + " 1 begincidrange <8140> <8241> 103 endcidrange"
                + " 1 begincidchar <8240> 200 endcidchar"
                + " 1 beginnotdefrange <20> <23> 15 endnotdefrange 1 beginnotdefchar <22> 88 endnotdefchar", null);
        byte[] text = { 0x22, (byte) 0x81, 0x41, (byte) 0x82, 0x40, (byte) 0x82, 0x41,
            (byte) 0x90, 0x13, 0x12, (byte) 0xF0, 1, (byte) 0xEE, (byte) 0xFF, 0x21 };
        int[] lengths = { 1, 2, 2, 2, 3, 4, 1 };
        int[] cids = { 100, 104, 200, 106, 101, 102, -1 };
        int start = 0;
        // 하나의 바이트열에서 길이별 코드가 제 위치에서 소비되는지 확인한다.
        for (int i = 0; i < lengths.length; i++) {
            PdfCMap.Code code = map.next(text, start);
            Check.isTrue(code.valid, "valid code " + i);
            Check.equal(lengths[i], code.length, "code width");
            Check.equal(cids[i], map.cid(code), "CID or unmapped primary");
            start += code.length;
        }
        Check.equal(text.length, start, "all bytes consumed");
        Check.equal(88, map.notdef(map.next(text, 0)), "notdef individual mapping overrides range");
        Check.equal(15, map.notdef(map.next(text, text.length - 1)), "notdef range uses constant CID");
        PdfCMap.Code bad = map.next(new byte[] { (byte) 0x82, 0x10, 0x22 }, 0);
        Check.isTrue(!bad.valid, "second byte is outside the rectangular codespace");
        Check.equal(2, bad.length, "invalid code keeps the best partial width");
        Check.equal(0, map.notdef(bad), "invalid code selects default substitution");
        Check.equal(1, map.next(new byte[] { (byte) 0x90 }, 0).length, "truncated codespace stops at text end");
        PdfCMap partial = read("", "3 begincodespacerange <30> <39> <813040> <81305F> <81405060> <81405F6F> endcodespacerange",
                null);
        byte[] invalid = { (byte) 0x81, 0x40, 0x20, 0x20 };
        Check.equal(4, partial.next(invalid, 0).length, "longest partial match determines the consumed width");
        invalid[1] = 0x20;
        Check.equal(3, partial.next(invalid, 0).length, "shortest of the equally matching prefixes");
        invalid[0] = 0x20;
        Check.equal(1, partial.next(invalid, 0).length, "shortest overall when no prefix matches");
    }

    /** Verifies inherited codespaces, overridden intervals and independent writing mode. / 상속 코드 공간과 덮어쓴 구간·독립 쓰기 모드를 확인한다.
     * @throws IOException when parsing the CMap fixture fails / CMap 시험 자료 해석 실패 시
     */
    public void testUseCMapAndWritingMode() throws IOException {
        String parent = "/CMapName /Parent def /WMode 0 def"
                + " 1 begincodespacerange <20> <7F> endcodespacerange 1 begincidrange <30> <39> 10 endcidrange"
                + " 1 beginnotdefrange <20> <7F> 7 endnotdefrange";
        PdfCMap child = read("/CMapName /Child /UseCMap 5 0 R /WMode 1",
                "/Parent usecmap /CMapName /Child def /WMode 1 def 1 begincidrange <34> <36> 50 endcidrange"
                        + " 1 beginnotdefchar <36> 9 endnotdefchar", parent);
        Check.isTrue(child.vertical, "explicit vertical writing mode");
        byte[] bytes = PdfPageContentTest.ascii("3479");
        Check.equal(13, child.cid(child.next(bytes, 0)), "parent mapping before override");
        Check.equal(50, child.cid(child.next(bytes, 1)), "child mapping replaces parent");
        Check.equal(17, child.cid(child.next(bytes, 2)), "parent mapping after override");
        Check.equal(19, child.cid(child.next(bytes, 3)), "parent mapping interval continues through its end");
        Check.equal(9, child.notdef(child.next(PdfPageContentTest.ascii("6"), 0)), "child notdef replaces parent");
        Check.equal(7, child.notdef(child.next(PdfPageContentTest.ascii("5"), 0)), "unshadowed notdef is inherited");
        PdfCMap identity = read("/UseCMap /Identity-V", "/Identity-V usecmap 1 begincidchar <FFFE> 18 endcidchar", null);
        Check.isTrue(identity.vertical, "named Identity-V supplies vertical mode");
        byte[] high = { (byte) 0xFF, (byte) 0xFE, (byte) 0xFF, (byte) 0xFF };
        Check.equal(18, identity.cid(identity.next(high, 0)), "explicit mapping of high unsigned code");
        Check.equal(65535, identity.cid(identity.next(high, 2)), "identity retains high unsigned code");
    }

    /** Refuses cyclic parents, conflicting widths and malformed counted sections. / 순환 기반·충돌하는 너비·잘못된 개수 구간을 거부한다.
     * @throws IOException when fixture creation fails unexpectedly / 시험 자료 생성이 예상하지 않게 실패할 때
     */
    public void testInvalidCMapRecords() throws IOException {
        rejects("/UseCMap 4 0 R", "", "Cyclic PDF UseCMap");
        rejects("", "1 begincodespacerange <AA> <AABB> endcodespacerange", "code lengths");
        rejects("", "1 begincodespacerange <80FF> <8100> endcodespacerange", "Reversed");
        rejects("", "2 begincodespacerange <00> <80> <7040> <70FC> endcodespacerange", "Overlapping");
        rejects("", "1 begincodespacerange <00> <FF> endcodespacerange 1 begincidrange <30> <39> 65530 endcidrange",
                "exceeds 65535");
        rejects("", "1 begincodespacerange <00> <FF> endcidrange", "endcodespacerange");
        rejects("/WMode 0", "/WMode 1 def 1 begincodespacerange <00> <FF> endcodespacerange", "WMode");
    }

    /** Loads an embedded map from a minimal PDF document. / 최소 PDF 문서에서 내장 매핑을 읽는다.
     * @param entries first stream dictionary entries / 첫 스트림 사전 항목
     * @param operations first map's body / 첫 매핑 본문
     * @param parent optional second map body / 선택 둘째 매핑 본문
     * @return parsed CMap / 해석한 CMap
     * @throws IOException when the fixture cannot be encoded or read / 시험 자료를 부호화하거나 읽을 수 없을 때
     */
    private static PdfCMap read(String entries, String operations, String parent) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 10 10] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R >>");
        int first = pdf.streamObject(4, " /Type /CMap " + entries, PdfPageContentTest.ascii("begincmap " + operations + " endcmap"));
        int second = pdf.streamObject(5, " /Type /CMap", PdfPageContentTest.ascii("begincmap " + parent + " endcmap"));
        PdfFile file = PdfFile.open(PdfPageContentTest.complete(pdf, root, pages, page, first, second));
        try {
            return PdfCMap.read(file, new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(4, 0)), new PdfContent(file), 0);
        } finally {
            file.close();
        }
    }

    /** Verifies the CMap failure diagnostic. / CMap 실패 진단을 확인한다.
     * @param entries first stream dictionary entries / 첫 스트림 사전 항목
     * @param operations invalid program body / 잘못된 프로그램 본문
     * @param message expected diagnostic substring / 기대 진단 일부
     * @throws IOException on unexpected input failure / 예상하지 않은 입력 실패 시
     */
    private static void rejects(String entries, String operations, String message) throws IOException {
        try {
            read(entries, operations, null);
            Check.fail("accepted invalid PDF CMap");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), message, "CMap diagnostic");
        }
    }
}
