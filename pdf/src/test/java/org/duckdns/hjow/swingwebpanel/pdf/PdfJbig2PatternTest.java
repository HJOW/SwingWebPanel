package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Bitmap.Operation;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies T.88 pattern dictionaries with Annex H and clipped pattern composition. / 부속서 H와 클립한 패턴 합성으로 T.88 패턴 사전을 검증한다. */
public final class PdfJbig2PatternTest {
    /** MMR dictionary of Annex H segment 5. / 부속서 H 세그먼트 5의 MMR 사전. */
    static final String MMR = "0104040000000f20d184611845f2f97c8f11c39e45f2f97d42850aaa84622feeec446222352a0a83b9dcee7780";
    /** Arithmetic dictionary of Annex H segment 12. / 부속서 H 세그먼트 12의 산술 사전. */
    static final String ARITHMETIC = "0604040000000f90716b6d99a7aa497df2e5481fdc68bc6e40bbffac";
    /** Black-is-one samples read at the centers of Figure H.7's 64-by-4 cells. / 그림 H.7의 64×4 셀 중심에서 읽은 검정 1 샘플. */
    private static final String FIGURE = "000002222666efff026666eeeeefffff000266667fffffff000000044466667f";

    /** Creates the dictionary test cases. / 패턴 사전 시험 사례를 만든다. */
    public PdfJbig2PatternTest() {
    }

    /** Compares both Annex H encodings with the published bitmap, one pattern at a time. / 부속서 H의 두 부호를 발행한 비트맵과 패턴 하나씩 대조한다.
     * @throws IOException on unexpected bitmap or input errors / 예상 밖 비트맵 또는 입력 오류 시
     */
    public void testAnnexHBothEncodingsAndClippedSpans() throws IOException {
        byte[] expected = PdfJpxTileSamplesTest.hex(FIGURE);
        // MMR과 산술 입력은 같은 사전의 모든 화소와 바이트 경계를 재현해야 한다.
        for (String encoded : new String[] {MMR, ARITHMETIC}) {
            Cursor input = PdfJbig2PageTest.payload(16, PdfJpxTileSamplesTest.hex(encoded));
            PdfJbig2Patterns patterns = PdfJbig2Patterns.read(input, new PdfJbig2Work());
            Check.equal(0, input.remaining(), "bounded dictionary input");
            Check.equal(4, patterns.width, "pattern width");
            Check.equal(4, patterns.height, "pattern height");
            Check.equal(16, patterns.count, "pattern count");
            // 각 패턴을 양쪽 경계로 옮겨 다른 패턴의 비트가 아래쪽 또는 옆으로 새지 않는지 확인한다.
            for (int i = 0; i < patterns.count; i++) {
                for (int left : new int[] {-2, 1, 7}) {
                    PdfJbig2Bitmap rendered = new PdfJbig2Bitmap(9, 5, true);
                    patterns.paint(i, rendered, left, 1, Operation.REPLACE);
                    // 합성으로 바뀌는 범위와 기존 검정으로 남는 행을 별개로 계산한다.
                    for (int y = 0; y < rendered.height; y++) {
                        // 집합 비트맵의 절대 원본 열에서 기대 샘플을 구한다.
                        for (int x = 0; x < rendered.width; x++) {
                            int value = 1;
                            if (y >= 1 && x >= left && x < left + 4) {
                                int column = i * 4 + x - left;
                                value = expected[(y - 1) * 8 + column / 8] >>> (7 - column % 8) & 1;
                            }
                            Check.equal(value, rendered.sample(x, y), "pattern " + i + " at " + left + " sample " + x + "," + y);
                        }
                    }
                }
            }
        }
    }

    /** Rejects reserved flags, missing size and a widened collective bitmap before allocation. / 할당 전에 예약 플래그, 누락 치수와 과대한 공동 비트맵을 거부한다.
     * @throws IOException on unexpected stream errors / 예상 밖 스트림 오류 시
     */
    public void testInvalidDictionaryHeaderAndBody() throws IOException {
        expectFailure("03040400000000", "flags");
        expectFailure("01000400000000", "dimensions");
        expectFailure("01ff04ffffffff", "dimension");
        expectFailure("0604040000000f90716b6d99a7aa497df2e5481fdc68bc6e40bbff", "termination");
    }

    /** Checks a specified dictionary error. / 지정한 사전 오류를 확인한다.
     * @param data raw dictionary payload in hex / 16진수 원시 사전 본문
     * @param diagnostic expected error message fragment / 기대 오류 메시지 조각
     * @throws IOException on unexpected stream errors / 예상 밖 스트림 오류 시
     */
    private static void expectFailure(String data, String diagnostic) throws IOException {
        try {
            PdfJbig2Patterns.read(PdfJbig2PageTest.payload(16, PdfJpxTileSamplesTest.hex(data)), new PdfJbig2Work());
            Check.fail("Accepted malformed JBIG2 pattern dictionary " + data);
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "pattern dictionary diagnostic");
        }
    }
}
