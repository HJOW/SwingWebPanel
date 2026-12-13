package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies Type 0 text with embedded Type 2 CIDFont outlines and PDF metrics. / 내장 Type 2 CIDFont 외곽선과 PDF 메트릭을 쓰는 Type 0 텍스트를 검증한다. */
public final class PdfCidFontTest {
    /** Creates CIDFont rendering tests. / CIDFont 렌더링 시험을 만든다. */
    public PdfCidFontTest() {
    }

    /** Checks mixed byte lengths, word spacing, CIDToGIDMap and CMap substitution. / 혼합 바이트 길이·단어 간격·CIDToGIDMap·CMap 대체를 확인한다.
     * @throws IOException on fixture or rendering errors / 시험 자료 또는 렌더링 오류 시
     */
    public void testHorizontalCidMappingAndTextSpacing() throws IOException {
        BufferedImage image = PdfMeshTest.render(document(false, false, "BT /T 10 Tf 3 Tc 9 Tw 7 10 Td <41812020418142> Tj ET",
                widths(), gidMap()), 1);
        pixel(image, 8, 11, Color.BLACK, "CID 10 selects the larger glyph");
        pixel(image, 12, 11, Color.WHITE, "outline stops before its PDF advance");
        pixel(image, 19, 11, Color.BLACK, "two-byte CID selects the smaller glyph after W and Tc");
        pixel(image, 21, 11, Color.WHITE, "smaller mapped glyph side");
        pixel(image, 27, 11, Color.BLACK, "two-byte code ending with 0x20 does not add word spacing");
        pixel(image, 44, 11, Color.BLACK, "single-byte 0x20 adds word spacing");
        pixel(image, 55, 12, Color.BLACK, "missing GID uses the CMap notdef CID");
    }

    /** Checks vertical origins, a vertical TJ adjustment and the default vertical metrics. / 세로 원점·세로 TJ 조정·기본 세로 메트릭을 확인한다.
     * @throws IOException on fixture or rendering errors / 시험 자료 또는 렌더링 오류 시
     */
    public void testVerticalMetricsTextAdjustmentAndScaling() throws IOException {
        BufferedImage image = PdfMeshTest.render(document(true, false, "BT /T 10 Tf 200 Tz 40 54 Td [<418120> 200 <8143>] TJ ET",
                widths(), gidMap()), 1);
        pixel(image, 35, 49, Color.BLACK, "first glyph is left and below the writing origin");
        pixel(image, 41, 49, Color.BLACK, "glyph still uses horizontal scale in vertical mode");
        pixel(image, 39, 44, Color.BLACK, "second glyph uses a constant W2 range");
        pixel(image, 35, 31, Color.BLACK, "vertical TJ displacement and default DW2 origin");
        pixel(image, 39, 31, Color.WHITE, "default origin uses half the horizontal width with scale");
        pixel(image, 35, 35, Color.WHITE, "TJ displacement is applied before drawing");
    }

    /** Checks default identity and errors for inconsistent map and metric records. / 기본 항등 매핑과 불일치 매핑·메트릭 레코드 오류를 확인한다.
     * @throws IOException on unexpected fixture errors / 예상하지 않은 시험 자료 오류 시
     */
    public void testIdentityAndInvalidCidData() throws IOException {
        BufferedImage identity = PdfMeshTest.render(document(false, true, "BT /T 10 Tf 7 10 Td <00010002> Tj ET", "", null), 1);
        pixel(identity, 8, 11, Color.BLACK, "implicit identity uses glyph one");
        pixel(identity, 18, 11, Color.BLACK, "default horizontal advance is 1000");
        rejects("", new byte[] { 0, 0, 1 }, "CIDToGIDMap word");
        rejects("/W2 [10 [-800 300]]", gidMap(), "explicit metrics");
        rejects("/W [11 10 300]", gidMap(), "metric range");
    }

    /** Provides explicit horizontal and vertical metrics in both legal array forms. / 두 가지 유효 배열 형식의 명시 가로·세로 메트릭을 제공한다.
     * @return CIDFont metric dictionary entries / CIDFont 메트릭 사전 항목
     */
    private static String widths() {
        return "/DW 650 /W [10 [800] 11 11 500] /DW2 [900 -1000] /W2 [10 [-800 300 650] 11 11 -500 120 300]";
    }

    /** Binds CIDs 10 through 12 to two distinct glyph IDs. / CID 10~12를 서로 다른 두 글리프 ID에 연결한다.
     * @return unsigned big-endian mapping bytes / 부호 없는 빅 엔디언 매핑 바이트
     */
    private static byte[] gidMap() {
        byte[] bytes = new byte[26];
        bytes[21] = 1;
        bytes[23] = 2;
        bytes[25] = 2;
        return bytes;
    }

    /** Builds a PDF containing a composite font and an optional explicit GID map. / 복합 글꼴과 선택 명시 GID 매핑을 포함한 PDF를 만든다.
     * @param vertical whether the encoding advances vertically / 인코딩이 세로로 전진하는지 여부
     * @param identity whether to select a predefined Identity map / 사전 정의 항등 매핑을 선택하는지 여부
     * @param body page drawing operations / 쪽 그리기 연산
     * @param metrics CIDFont metric dictionary entries / CIDFont 메트릭 사전 항목
     * @param mapping optional CID-to-GID data / 선택 CID→GID 자료
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException when encoding the fixture fails / 시험 자료 부호화 실패 시
     */
    private static byte[] document(boolean vertical, boolean identity, String body, String metrics, byte[] mapping) throws IOException {
        byte[][] glyphs = { new byte[0], PdfTrueTypeOutlineTest.square(9),
            PdfTrueTypeOutlineTest.compound(new int[] { 0x0B, 1, 0, 0, 8192 }) };
        byte[] embedded = PdfTrueTypeFontTest.sfnt(glyphs, false);
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 75 60] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Font << /T 5 0 R >> >> >>");
        int contents = pdf.streamObject(4, "", PdfPageContentTest.ascii(body));
        String encoding = identity ? (vertical ? "/Identity-V" : "/Identity-H") : "10 0 R";
        int font = pdf.object(5, 0, "<< /Type /Font /Subtype /Type0 /BaseFont /TestCID /Encoding "
                + encoding + " /DescendantFonts [6 0 R] >>");
        int descendant = pdf.object(6, 0, "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /TestCID /FontDescriptor 7 0 R"
                + " /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> "
                + (mapping == null ? "" : "/CIDToGIDMap 9 0 R ") + metrics + " >>");
        int descriptor = pdf.object(7, 0, "<< /Type /FontDescriptor /FontName /TestCID /Flags 32"
                + " /FontBBox [0 0 400 400] /Ascent 400 /Descent 0 /CapHeight 400 /ItalicAngle 0 /StemV 250 /FontFile2 8 0 R >>");
        int fontFile = pdf.streamObject(8, " /Length1 " + embedded.length, embedded);
        int gidMap = pdf.streamObject(9, "", mapping == null ? new byte[0] : mapping);
        String cmap = "begincmap /CMapName /TestCMap def /WMode " + (vertical ? 1 : 0)
                + " def 2 begincodespacerange <00> <7F> <8120> <81FF> endcodespacerange"
                + " 5 begincidchar <41> 10 <8120> 11 <20> 11 <8142> 99 <8143> 12 endcidchar"
                + " 1 beginnotdefchar <8142> 10 endnotdefchar endcmap";
        int cmapStream = pdf.streamObject(10, " /Type /CMap /CMapName /TestCMap "
                + "/CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >>", PdfPageContentTest.ascii(cmap));
        return PdfPageContentTest.complete(pdf, root, pages, page, contents, font, descendant, descriptor, fontFile, gidMap, cmapStream);
    }

    /** Verifies rejection of bad metric values or a truncated map. / 잘못된 메트릭 값 또는 잘린 매핑의 거부를 확인한다.
     * @param metrics metric dictionary entries / 메트릭 사전 항목
     * @param mapping mapping data / 매핑 자료
     * @param message expected diagnostic substring / 기대 진단의 일부
     * @throws IOException on an unexpected fixture error / 예상하지 않은 시험 자료 오류 시
     */
    private static void rejects(String metrics, byte[] mapping, String message) throws IOException {
        try {
            PdfMeshTest.render(document(false, false, "BT /T 10 Tf 7 10 Td (A) Tj ET", metrics, mapping), 1);
            Check.fail("accepted invalid CIDFont metrics or mapping");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), message, "CIDFont diagnostic");
        }
    }

    /** Checks a rendered pixel at page coordinates. / 쪽 좌표의 렌더링한 화소를 확인한다.
     * @param image rendered page / 렌더링한 쪽
     * @param x horizontal pixel index / 가로 화소 색인
     * @param y vertical pixel index in upward page coordinates / 위로 증가하는 쪽 좌표의 세로 화소 색인
     * @param expected expected colour / 기대 색
     * @param label check description / 검사 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color expected, String label) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), label);
    }
}
