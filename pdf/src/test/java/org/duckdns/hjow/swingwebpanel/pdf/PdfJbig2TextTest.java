package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Collections;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Page.Region;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JBIG2 text strips, dictionary imports and clipped placement directions. / JBIG2 문자 띠와 사전 가져오기, 클립한 배치 방향을 확인한다. */
public final class PdfJbig2TextTest {
    /** Annex H first page Huffman text region from segment 3. / 부속서 H 첫 쪽의 세그먼트 3 허프만 문자 영역. */
    static final String HUFFMAN = "00000025000000080000000400000001000c0900100000000501100000000000000000000000000000000c4007087041d0";
    /** Annex H second page arithmetic text region from segment 10. / 부속서 H 둘째 쪽의 세그먼트 10 산술 문자 영역. */
    static final String ARITHMETIC = "00000025000000080000000400000001000c08000000058d6e5a124085ffac";
    /** The 37-by-8 text region sampled independently from Figure H.1. / 그림 H.1에서 별도로 샘플링한 37×8 문자 영역. */
    static final String FIGURE = "87870f0f0f7bfb77f6f77f837706ff7f7b76f6ff7b7b0ef6f787837f070fffff7fffffffff7fffff";
    /** Independent arithmetic code for two strips with signed increments and one identifier. / 부호 있는 증분과 식별자 하나를 사용하는 두 띠의 독립 산술 부호. */
    private static final String TILTED = "000000038caf6e1fb9ffac";
    /** Independent shared-MQ refinement data for two changed and one unchanged symbol. / 바꾼 심벌 두 개와 그대로 둔 심벌 하나의 독립 공용 MQ 개선 데이터. */
    static final String REFINED_ARITHMETIC = "80120000000393e960e631b24a8cccb7def6c33493ce0907ffac";
    /** The same refinements with aligned MQ members embedded in a Huffman body. / 정렬한 MQ 멤버를 허프만 본문에 넣은 같은 개선 데이터. */
    static final String REFINED_HUFFMAN = "8013010000000003010000000000000000000000000000000000000debd400e60c89519996ffac2debd380aee2a49e6fffac22";
    /** Independently composed samples with refined sizes and the final unchanged symbol. / 개선 치수와 마지막 원래 심벌을 사용해 별도로 합성한 샘플. */
    static final String REFINED_BITMAP = "3c0f6d776977c377960fb67f3c7f697fcbffd3ff96ffffff";

    /** Creates text strip tests. / 문자 띠 시험 사례를 만든다. */
    public PdfJbig2TextTest() {
    }

    /** Checks two differently coded text regions at their shared position on the page. / 다른 방식으로 부호화한 두 문자 영역을 같은 쪽 위치에서 확인한다.
     * @throws IOException on unexpected input errors / 예상 밖 입력 오류 시
     */
    public void testAnnexHTextOnPage() throws IOException {
        byte[] expected = PdfJpxTileSamplesTest.hex(FIGURE);
        String[] local = {PdfJbig2SymbolDictionaryTest.RAW, PdfJbig2SymbolDictionaryTest.ARITHMETIC};
        String[] text = {HUFFMAN, ARITHMETIC};
        // 부속서의 두 본문은 같은 낱말과 너비·높이·바깥 여백을 재현해야 한다.
        for (int variant = 0; variant < text.length; variant++) {
            byte[] globals = segment(0, 0, 0, PdfJbig2SymbolDictionaryTest.MMR);
            byte[] info = PdfJbig2SegmentTest.segment(1, 48, 1, PdfJbig2PageTest.pageInformation(64, 56, 0, 0), 1);
            byte[] data = PdfJpxPacketRoutingTest.join(info, segment(2, 0, 1, local[variant]), segment(3, 7, 1, text[variant], 0, 2));
            byte[] decoded = PdfJbig2.decode(data, globals, 64, 56);
            // 영역의 8행뿐 아니라 그 밖의 쪽 화소도 비교한다.
            for (int y = 0; y < 56; y++) {
                // 쪽 좌표를 규격에 실린 그림의 지역 좌표로 변환한다.
                for (int x = 0; x < 64; x++) {
                    int bit = 1;
                    if (x >= 4 && x < 41 && y >= 1 && y < 9) {
                        bit = sample(expected, 5, x - 4, y - 1);
                    }
                    Check.equal(bit, sample(decoded, 8, x, y), "Annex H text pixel " + x + "," + y);
                }
            }
        }
    }

    /** Checks eight direction and corner combinations with clipping, default black and XOR. / 클립, 기본 검정 및 XOR와 함께 여덟 방향과 모서리 조합을 대조한다.
     * @throws IOException on unexpected decode errors / 예상 밖 디코딩 오류 시
     */
    public void testTextCornerAndAxisCombinations() throws IOException {
        PdfJbig2SymbolDictionary imported = PdfJbig2SymbolDictionaryTest.standalone(PdfJbig2SymbolDictionaryTest.MMR);
        byte[] glyph = PdfJpxTileSamplesTest.hex("0f7777770f7f7f7f");
        // 참조 모서리 네 개마다 일반 방향과 전환 방향을 모두 확인한다.
        for (int variant = 0; variant < 8; variant++) {
            int flags = 0x7b04 | variant << 4;
            String mode = Integer.toHexString(flags);
            byte[] body = PdfJpxPacketRoutingTest.join(PdfJbig2PageTest.regionInformation(9, 11, 0, 0, 0),
                    PdfJpxTileSamplesTest.hex(mode + TILTED));
            Cursor input = PdfJbig2PageTest.payload(16, body);
            Region region = new Region(input);
            PdfJbig2Bitmap bitmap = PdfJbig2Text.read(input, region, Collections.singletonList(imported),
                    Collections.<PdfJbig2Huffman>emptyList(), new PdfJbig2Work());
            boolean transpose = variant >= 4;
            int[] x = transpose ? new int[] {2, 3, 7} : new int[] {-1, 0, 6};
            int[] y = transpose ? new int[] {-1, 3, 6} : new int[] {2, 3, 7};
            // 0,1,2,3과 4,5,6,7은 같은 모서리 순서지만 배치의 T 축이 다르다.
            for (int i = 0; i < x.length; i++) {
                if (transpose && (variant & 2) != 0) {
                    x[i] -= 4;
                }
                if (!transpose && (variant & 1) == 0) {
                    y[i] -= 7;
                }
            }
            // 원본 글리프를 다시 읽어 작은 참조 영상에서 클립과 XOR를 별도로 계산한다.
            for (int row = 0; row < bitmap.height; row++) {
                // 각 화소가 속하는 심벌의 비트를 배치 순서에 따라 적용한다.
                for (int column = 0; column < bitmap.width; column++) {
                    int black = 1;
                    // 배치 외부의 글리프 비트는 기본값에 아무 효과가 없다.
                    for (int i = 0; i < x.length; i++) {
                        int px = column - x[i];
                        int py = row - y[i];
                        if (px >= 0 && px < 5 && py >= 0 && py < 8) {
                            black ^= 1 ^ sample(glyph, 1, px, py);
                        }
                    }
                    Check.equal(black, bitmap.sample(column, row), "text direction " + variant + " pixel " + column + "," + row);
                }
            }
        }
    }

    /** Checks two refined instances followed by an unchanged symbol in each coding variant. / 두 부호 방식에서 개선한 인스턴스 두 개와 원래 심벌 하나를 확인한다.
     * @throws IOException on unexpected decode errors / 예상 밖 디코딩 오류 시
     */
    public void testTextRefinementSizesOffsetsAndBoundaries() throws IOException {
        PdfJbig2SymbolDictionary imported = PdfJbig2SymbolDictionaryTest.standalone(PdfJbig2SymbolDictionaryTest.MMR);
        byte[] expected = PdfJpxTileSamplesTest.hex(REFINED_BITMAP);
        // 같은 부호 있는 치수 차와 변위는 독립 MQ 또는 허프만의 정렬 하위 부호에서도 일치해야 한다.
        for (String encoded : new String[] {REFINED_ARITHMETIC, REFINED_HUFFMAN}) {
            byte[] output = refined(imported, encoded).pdfSamples();
            Check.equal(expected.length, output.length, "refined text byte count");
            // 개선된 너비로 다음 심벌의 위치가 이동한 결과까지 대조한다.
            for (int i = 0; i < output.length; i++) {
                Check.equal(expected[i], output[i], "refined text byte " + i);
            }
        }
        try {
            refined(imported, REFINED_HUFFMAN.replace("9996ffac", "9996ffad"));
            Check.fail("Accepted an unterminated JBIG2 refinement member");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "termination marker", "refinement member boundary");
        }
    }

    /** Runs a bounded 13-by-12 text region with one source symbol. / 원본 심벌 하나를 사용하는 13×12 한정 문자 영역을 실행한다.
     * @param imported source symbol dictionary / 원본 심벌 사전
     * @param encoded text region fields and body in hex / 16진수 문자 영역 필드와 본문
     * @return positioned text region bitmap / 배치한 문자 영역 비트맵
     * @throws IOException on unexpected decode errors / 예상 밖 디코딩 오류 시
     */
    private static PdfJbig2Bitmap refined(PdfJbig2SymbolDictionary imported, String encoded) throws IOException {
        byte[] body = PdfJpxPacketRoutingTest.join(PdfJbig2PageTest.regionInformation(13, 12, 0, 0, 0),
                PdfJpxTileSamplesTest.hex(encoded));
        Cursor input = PdfJbig2PageTest.payload(16, body);
        Region region = new Region(input);
        return PdfJbig2Text.read(input, region, Collections.singletonList(imported),
                Collections.<PdfJbig2Huffman>emptyList(), new PdfJbig2Work());
    }

    /** Builds a short-numbered segment from hexadecimal data. / 16진수 데이터로 짧은 번호의 세그먼트를 만든다.
     * @param number segment identifier / 세그먼트 식별자
     * @param type segment type / 세그먼트 유형
     * @param page associated page / 연결한 쪽
     * @param data payload in hexadecimal / 16진수 본문
     * @param refs short segment reference numbers / 짧은 세그먼트 참조 번호
     * @return complete encoded segment / 완전히 부호화한 세그먼트
     * @throws IOException on fixture encoding errors / 시험 자료 인코딩 오류 시
     */
    static byte[] segment(int number, int type, int page, String data, int... refs) throws IOException {
        return PdfJbig2SegmentTest.segment(number, type, page, PdfJpxTileSamplesTest.hex(data), 1, refs);
    }

    /** Reads a PDF sample from packed rows. / 압축 행에서 PDF 샘플을 읽는다.
     * @param bytes packed samples / 압축한 샘플
     * @param stride bytes per row / 행마다 바이트 수
     * @param x sample column / 샘플 열
     * @param y sample row / 샘플 행
     * @return sample bit / 샘플 비트
     */
    private static int sample(byte[] bytes, int stride, int x, int y) {
        return bytes[y * stride + (x >>> 3)] >>> (7 - (x & 7)) & 1;
    }
}
