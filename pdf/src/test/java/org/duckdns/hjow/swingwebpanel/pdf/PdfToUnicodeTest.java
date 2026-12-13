package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests embedded ToUnicode syntax and bundled CID collection mappings. / 내장 ToUnicode 구문과 동봉 CID 문자 모음 매핑을 시험한다. */
public final class PdfToUnicodeTest {
    /** Creates Unicode mapping tests. / 유니코드 매핑 시험을 만든다. */
    public PdfToUnicodeTest() {
    }

    /** Checks raw code widths, UTF-16BE sequences, arrays and increasing byte-string targets. / 원시 코드 너비·UTF-16BE 수열·배열·증가하는 바이트 문자열 대상을 확인한다.
     * @throws IOException if the mapping fixture cannot be read / 매핑 시험 자료를 읽을 수 없을 때
     */
    public void testExplicitAndSequentialUnicodeMappings() throws IOException {
        PdfToUnicode map = read("", "4 begincodespacerange <20> <7F> <0000> <00FF> <8120> <81FF> <A0000000> <A00000FF> endcodespacerange"
                + " 3 beginbfchar <41> <006600660069> <0041> <0041> <A00000FF> <D83DDE42> endbfchar"
                + " 3 beginbfrange <8140> <8142> <D840DC3E> <50> <51> [<00410301> <>] <52> <53> <00FF> endbfrange", null);
        Check.equal("ffi", map.lookup(0x41, 1), "one code can map to a ligature expansion");
        Check.equal("A", map.lookup(0x41, 2), "leading zeros do not erase the source width");
        Check.equal(new String(Character.toChars(0x1F642)), map.lookup(0xA00000FFL, 4), "four-byte code and surrogate pair");
        Check.equal(new String(Character.toChars(0x20040)), map.lookup(0x8142, 2), "sequential supplementary output");
        Check.equal("A\u0301", map.lookup(0x50, 1), "range array target keeps combining mark");
        Check.equal("", map.lookup(0x51, 1), "explicit empty target is retained");
        Check.equal("\u0100", map.lookup(0x53, 1), "destination range carries between bytes");
        Check.isNull(map.lookup(0x54, 1), "unmapped code remains absent");
    }

    /** Verifies stream inheritance, code overrides and named collection bases. / 스트림 상속·코드 덮어쓰기·이름 문자 모음 기반을 검증한다.
     * @throws IOException if a map cannot be read / 매핑을 읽을 수 없을 때
     */
    public void testUseCMapInheritanceAndOverrides() throws IOException {
        String parent = "/CMapName /Base def 1 begincodespacerange <00> <FF> endcodespacerange"
                + " 1 beginbfrange <41> <43> <0061> endbfrange";
        PdfToUnicode map = read("/UseCMap 5 0 R", "/Base usecmap 1 beginbfchar <42> <0042> endbfchar", parent);
        Check.equal("a", map.lookup(0x41, 1), "base mapping before override");
        Check.equal("B", map.lookup(0x42, 1), "child overrides inherited mapping");
        Check.equal("c", map.lookup(0x43, 1), "rest of base mapping survives override");
        PdfToUnicode named = read("/UseCMap /Adobe-Korea1-UCS2",
                "/Adobe-Korea1-UCS2 usecmap 1 beginbfchar <043F> <0041> endbfchar", null);
        Check.equal("\uAC00", named.lookup(1086, 2), "an inherited named collection uses its CID codespace");
        Check.equal("A", named.lookup(1087, 2), "explicit mapping overrides named collection");
    }

    /** Parses each bundled collection and verifies known external Unicode mappings. / 동봉한 각 문자 모음을 해석하고 알려진 외부 유니코드 매핑을 비교한다.
     * @throws IOException if a classpath resource is missing or malformed / 클래스패스 리소스가 빠졌거나 잘못되었을 때
     */
    public void testAdobeCollectionUnicodeMappings() throws IOException {
        Check.equal("\u4E00", PdfToUnicode.named("Adobe-CNS1-UCS2").lookup(595, 2), "traditional Chinese CID");
        Check.equal("\u4E00", PdfToUnicode.named("Adobe-GB1-UCS2").lookup(4162, 2), "simplified Chinese CID");
        Check.equal("\u3058", PdfToUnicode.named("Adobe-Japan1-UCS2").lookup(580, 2), "Japanese corrected CID");
        Check.equal("\uAC00", PdfToUnicode.named("Adobe-Korea1-UCS2").lookup(1086, 2), "Korean legacy CID");
        Check.equal("\uB0EC", PdfToUnicode.named("Adobe-KR-UCS2").lookup(595, 2), "Korean Adobe-KR CID");
        Check.equal("A", PdfToUnicode.named("Identity-V").lookup(65, 2), "identity base accepts a two-byte BMP scalar");
        Check.isNull(PdfToUnicode.named("Identity-H").lookup(0xD800, 2), "identity base leaves isolated surrogate unassigned");
        Check.isTrue(PdfToUnicode.class.getResource("cmap/unicode/LICENSE.txt") != null, "Adobe Unicode data licence is bundled");
    }

    /** Rejects invalid code domains, array counts and UTF-16BE pairs and cycles. / 잘못된 코드 구간·배열 개수·UTF-16BE 쌍과 순환을 거부한다.
     * @throws IOException on unexpected fixture creation errors / 예상하지 않은 시험 자료 생성 오류 시
     */
    public void testInvalidUnicodeMaps() throws IOException {
        String space = "1 begincodespacerange <00> <7F> endcodespacerange ";
        rejects("/UseCMap 4 0 R", "", "Cyclic PDF ToUnicode");
        rejects("", space + "1 beginbfchar <41> <FF> endbfchar", "UTF-16BE destination");
        rejects("", space + "1 beginbfchar <41> <D800> endbfchar", "surrogate pair");
        rejects("", space + "1 beginbfchar <81> <0041> endbfchar", "outside its codespace");
        rejects("", space + "1 beginbfrange <41> <42> [<0041> <0042> <0043>] endbfrange", "array size");
        rejects("", space + "1 beginbfrange <41> <42> <FFFF> endbfrange", "Overflowing");
        rejects("", space + "1 beginbfrange <41> <0042> <0041> endbfrange", "source code range");
        rejects("", "1 begincodespacerange <00000000> <FFFFFFFF> endcodespacerange "
                + "1 beginbfrange <00000000> <FFFFFFFF> <0041> endbfrange", "mapping budget");
    }

    /** Loads a Unicode stream and its optional parent in a self-contained PDF fixture. / 독립 PDF 시험 자료의 유니코드 스트림과 선택 기반을 읽는다.
     * @param entries stream dictionary entries / 스트림 사전 항목
     * @param operations main CMap body / 주 CMap 본문
     * @param parent optional parent CMap body / 선택 기반 CMap 본문
     * @return parsed Unicode map / 해석한 유니코드 매핑
     * @throws IOException on invalid fixture or mapping format / 시험 자료 또는 매핑 형식 오류 시
     */
    private static PdfToUnicode read(String entries, String operations, String parent) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 10 10] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R >>");
        int first = pdf.streamObject(4, entries, PdfPageContentTest.ascii("begincmap " + operations + " endcmap"));
        int second = pdf.streamObject(5, "", PdfPageContentTest.ascii("begincmap " + parent + " endcmap"));
        PdfFile file = PdfFile.open(PdfPageContentTest.complete(pdf, root, pages, page, first, second));
        try {
            return PdfToUnicode.read(file, new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(4, 0)), new PdfContent(file), 0);
        } finally {
            file.close();
        }
    }

    /** Asserts an expected failure when loading a Unicode map. / 유니코드 매핑을 읽을 때의 기대 오류를 확인한다.
     * @param entries stream dictionary entries / 스트림 사전 항목
     * @param body malformed CMap body / 잘못된 CMap 본문
     * @param label expected diagnostic substring / 기대 진단 일부
     * @throws IOException on unexpected input errors / 예상하지 않은 입력 오류 시
     */
    private static void rejects(String entries, String body, String label) throws IOException {
        try {
            read(entries, body, null);
            Check.fail("accepted an invalid PDF ToUnicode map");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), label, "ToUnicode diagnostic");
        }
    }
}
