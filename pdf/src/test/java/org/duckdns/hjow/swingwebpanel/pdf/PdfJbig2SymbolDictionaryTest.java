package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Huffman.Line;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies direct JBIG2 dictionaries, exports and arithmetic context reuse. / 직접 부호 JBIG2 사전과 내보내기, 산술 문맥 재사용을 검증한다. */
public final class PdfJbig2SymbolDictionaryTest {
    /** Annex H global symbol dictionary with an MMR member. / MMR 멤버를 담은 부속서 H 전역 심벌 사전. */
    static final String MMR = "00010000000100000001e9cbf40026af04bff0782fe00040";
    /** Annex H dictionary of two symbols in a raw shared bitmap. / 원시 공동 비트맵 속 심벌 두 개의 부속서 H 사전. */
    static final String RAW = "00010000000200000002e5cdf80079e0841081f08210861079f00080";
    /** Annex H equivalent arithmetic dictionary. / 같은 부속서 H 산술 사전. */
    static final String ARITHMETIC = "080002ff00000002000000024fe78c200e1dc7cf0111c4b26fffac";
    /** Independently encoded first symbol dictionary, retaining template 2 probabilities. / 템플릿 2 확률을 보관하는 독립 부호화 첫 심벌 사전. */
    private static final String RETAIN = "0a0002ff00000001000000016663338fffac";
    /** Independently encoded second dictionary with imported probabilities and only one new export. / 확률을 가져오고 새 심벌 하나만 내보내는 독립 부호화 둘째 사전. */
    private static final String REUSE = "090002ff000000010000000166daed9fffac";

    /** Creates symbol dictionary tests. / 심벌 사전 시험 사례를 만든다. */
    public PdfJbig2SymbolDictionaryTest() {
    }

    /** Checks black-and-white samples against Annex H.2 and the raw rows of Figure H.3. / 부속서 H.2와 그림 H.3의 원시 행을 기준으로 흑백 샘플을 확인한다.
     * @throws IOException on unexpected decode errors / 예상 밖 디코딩 오류 시
     */
    public void testAnnexHRawArithmeticAndMmrDictionaries() throws IOException {
        PdfJbig2SymbolDictionary mmr = standalone(MMR);
        Check.equal(1, mmr.symbols.length, "global dictionary symbol count");
        checkBitmap(mmr.symbols[0], 5, "0f7777770f7f7f7f");
        // 두 부호 방식은 12비트 공동 행으로 발행한 두 심벌을 동일하게 복원해야 한다.
        for (String encoded : new String[] {RAW, ARITHMETIC}) {
            PdfJbig2SymbolDictionary dictionary = standalone(encoded);
            checkBitmap(dictionary.symbols[0], 6, "877b7f7f7b87");
            checkBitmap(dictionary.symbols[1], 6, "87fb837b7b83");
        }
    }

    /** Checks two independent consumers of the same saved probabilities and detects a missing dependency. / 같은 저장 확률을 쓰는 독립 소비 작업 두 개를 확인하고 의존성 누락을 감지한다.
     * @throws IOException on unexpected decode errors / 예상 밖 디코딩 오류 시
     */
    public void testContextReuseAndSelectiveExport() throws IOException {
        PdfJbig2SymbolDictionary imported = standalone(RETAIN);
        checkBitmap(imported.symbols[0], 3, "3f9f5f");
        for (int pass = 0; pass < 2; pass++) {
            // 가져온 확률 원본을 수정하지 않으므로 같은 입력을 읽는 두 작업의 결과가 같다.
            PdfJbig2SymbolDictionary dictionary = read(REUSE, Collections.singletonList(imported), Collections.<PdfJbig2Huffman>emptyList());
            Check.equal(1, dictionary.symbols.length, "skipped imported symbol");
            checkBitmap(dictionary.symbols[0], 3, "1fbf9f");
        }
        try {
            standalone(REUSE);
            Check.fail("Accepted missing JBIG2 bitmap context");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "dictionary bitmap context", "context inheritance diagnostic");
        }
    }

    /** Checks user table selection, byte alignment and re-export in original import order. / 사용자 표 선택과 바이트 정렬, 원래 가져오기 순서의 재내보내기를 확인한다.
     * @throws IOException on unexpected decode errors / 예상 밖 디코딩 오류 시
     */
    public void testCustomHeightTableAndReExport() throws IOException {
        PdfJbig2Huffman table = new PdfJbig2Huffman(new Line[] {new Line(1, 0, 6, false)}, 0);
        PdfJbig2SymbolDictionary source = read("000d0000000200000002737e0079e0841081f08210861079f00080",
                Collections.<PdfJbig2SymbolDictionary>emptyList(), Collections.singletonList(table));
        PdfJbig2SymbolDictionary copied = read("000100000001000000000840", Collections.singletonList(source),
                Collections.<PdfJbig2Huffman>emptyList());
        Check.equal(1, copied.symbols.length, "selected one imported symbol");
        Check.equal(true, source.symbols[1] == copied.symbols[0], "re-export shares the imported symbol");
        checkBitmap(copied.symbols[0], 6, "87fb837b7b83");
    }

    /** Checks dictionary execution and reference order through the page decoder. / 쪽 디코더를 통해 사전 실행 및 참조 순서를 확인한다.
     * @throws IOException on unexpected decode errors / 예상 밖 디코딩 오류 시
     */
    public void testGlobalDictionarySegmentAndContextReferences() throws IOException {
        byte[] globals = PdfJbig2SegmentTest.segment(1, 0, 0, PdfJpxTileSamplesTest.hex(RETAIN), 1);
        byte[] info = PdfJbig2SegmentTest.segment(2, 48, 1, PdfJbig2PageTest.pageInformation(1, 1, 0, 0), 1);
        byte[] local = PdfJbig2SegmentTest.segment(3, 0, 1, PdfJpxTileSamplesTest.hex(REUSE), 1, 1);
        byte[] page = PdfJbig2.decode(PdfJpxPacketRoutingTest.join(info, local), globals, 1, 1);
        Check.equal(255, page[0] & 255, "symbol dictionaries alone do not paint the page");
    }

    /** Decodes a dictionary with no reference segments. / 참조 세그먼트가 없는 사전을 해석한다.
     * @param data dictionary contents in hex / 16진수 사전 내용
     * @return decoded symbol dictionary / 해석한 심벌 사전
     * @throws IOException on input errors / 입력 오류 시
     */
    static PdfJbig2SymbolDictionary standalone(String data) throws IOException {
        return read(data, Collections.<PdfJbig2SymbolDictionary>emptyList(), Collections.<PdfJbig2Huffman>emptyList());
    }

    /** Decodes a bounded dictionary with selected imports. / 지정한 가져오기를 사용해 한정 사전을 해석한다.
     * @param data dictionary contents in hex / 16진수 사전 내용
     * @param imports symbol imports / 심벌 가져오기
     * @param tables referred custom tables / 참조 사용자 표
     * @return decoded symbol dictionary / 해석한 심벌 사전
     * @throws IOException on input errors / 입력 오류 시
     */
    static PdfJbig2SymbolDictionary read(String data, List<PdfJbig2SymbolDictionary> imports,
            List<PdfJbig2Huffman> tables) throws IOException {
        Cursor cursor = PdfJbig2PageTest.payload(0, PdfJpxTileSamplesTest.hex(data));
        PdfJbig2SymbolDictionary dictionary = PdfJbig2SymbolDictionary.read(cursor, imports, tables, new PdfJbig2Work());
        Check.equal(0, cursor.remaining(), "dictionary consumes its bounded input");
        return dictionary;
    }

    /** Compares a glyph with high-bit-first PDF samples. / 글리프를 상위 비트 우선 PDF 샘플과 대조한다.
     * @param bitmap reconstructed glyph / 복원한 글리프
     * @param width expected glyph width / 기대 글리프 너비
     * @param hex expected PDF sample rows / 기대 PDF 샘플 행의 16진수
     * @throws IOException on export errors / 내보내기 오류 시
     */
    private static void checkBitmap(PdfJbig2Bitmap bitmap, int width, String hex) throws IOException {
        byte[] expected = PdfJpxTileSamplesTest.hex(hex);
        Check.equal(width, bitmap.width, "symbol width");
        Check.equal(expected.length, bitmap.height, "symbol height");
        byte[] output = bitmap.pdfSamples();
        // 글리프의 교차 화소와 흰색 채움 비트를 바이트별로 확인한다.
        for (int row = 0; row < output.length; row++) {
            Check.equal(expected[row], output[row], "symbol row " + row);
        }
    }
}
