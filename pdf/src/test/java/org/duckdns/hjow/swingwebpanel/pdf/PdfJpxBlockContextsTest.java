package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 coefficient contexts from the Annex D neighbor tables. / 부속서 D의 이웃 표를 바탕으로 JPEG 2000 계수 문맥을 검사한다. */
public final class PdfJpxBlockContextsTest {
    /** LL and LH contexts by horizontal count, vertical count and diagonal count. / 가로·세로·대각선 이웃 수에 따른 LL·LH 문맥. */
    private static final int[][][] AXIS_CONTEXTS = {
        { { 0, 1, 2, 2, 2 }, { 3, 3, 3, 3, 3 }, { 4, 4, 4, 4, 4 } },
        { { 5, 6, 6, 6, 6 }, { 7, 7, 7, 7, 7 }, { 7, 7, 7, 7, 7 } },
        { { 8, 8, 8, 8, 8 }, { 8, 8, 8, 8, 8 }, { 8, 8, 8, 8, 8 } }
    };
    /** HH contexts by diagonal count and sum of horizontal and vertical counts. / 대각선 수와 가로·세로 수의 합에 따른 HH 문맥. */
    private static final int[][] DIAGONAL_CONTEXTS = {
        { 0, 1, 2, 2, 2 }, { 3, 4, 5, 5, 5 }, { 6, 7, 7, 7, 7 }, { 8, 8, 8, 8, 8 }, { 8, 8, 8, 8, 8 }
    };
    /** Sign context labels by signed horizontal and vertical contribution from negative to positive. / 음수부터 양수까지 가로·세로 부호 기여에 따른 부호 문맥 번호. */
    private static final int[][] SIGN_CONTEXTS = { { 13, 12, 11 }, { 10, 9, 10 }, { 11, 12, 13 } };

    /** Creates code-block context tests. / 코드 블록 문맥 시험을 만든다. */
    public PdfJpxBlockContextsTest() {
    }

    /** Verifies three significance tables for every possible count of neighbors. / 가능한 모든 이웃 수에 대해 세 가지 유의성 표를 대조한다. */
    public void testSignificanceContextsForAllNeighborCounts() {
        long[] samples = new long[9];
        PdfJpxBlockContexts ll = new PdfJpxBlockContexts(samples, 3, 3, 0, false);
        PdfJpxBlockContexts hl = new PdfJpxBlockContexts(samples, 3, 3, 1, false);
        PdfJpxBlockContexts lh = new PdfJpxBlockContexts(samples, 3, 3, 2, false);
        PdfJpxBlockContexts hh = new PdfJpxBlockContexts(samples, 3, 3, 3, false);
        int[] horizontal = { 3, 5 };
        int[] vertical = { 1, 7 };
        int[] diagonal = { 0, 2, 6, 8 };
        // 가로 이웃 0~2개를 차례대로 적용한다.
        for (int h = 0; h <= 2; h++) {
            // 세로 이웃 0~2개와 조합한다.
            for (int v = 0; v <= 2; v++) {
                // 대각선 이웃 0~4개와 네 서브밴드 문맥을 대조한다.
                for (int d = 0; d <= 4; d++) {
                    Arrays.fill(samples, 0L);
                    mark(samples, horizontal, h);
                    mark(samples, vertical, v);
                    mark(samples, diagonal, d);
                    Check.equal(AXIS_CONTEXTS[h][v][d], ll.significance(1, 1), "LL context");
                    Check.equal(AXIS_CONTEXTS[v][h][d], hl.significance(1, 1), "HL context");
                    Check.equal(AXIS_CONTEXTS[h][v][d], lh.significance(1, 1), "LH context");
                    Check.equal(DIAGONAL_CONTEXTS[d][h + v], hh.significance(1, 1), "HH context");
                }
            }
        }
    }

    /** Verifies sign prediction, cancellation, refinement contexts and initial MQ states. / 부호 예측·상쇄·크기 보정 문맥과 MQ 초기 상태를 검사한다. */
    public void testSignRefinementAndMqInitialization() {
        long[] samples = new long[9];
        PdfJpxBlockContexts model = new PdfJpxBlockContexts(samples, 3, 3, 0, false);
        // 가로·세로 축의 부호 세 가지로 표 D.3의 아홉 항목을 검증한다.
        for (int h = -1; h <= 1; h++) {
            for (int v = -1; v <= 1; v++) {
                samples[3] = h;
                samples[1] = v;
                int sign = model.sign(1, 1);
                Check.equal(SIGN_CONTEXTS[h + 1][v + 1], sign >>> 1, "sign context from the axes");
                Check.equal(h < 0 || (h == 0 && v < 0) ? 1 : 0, sign & 1, "sign prediction bit");
            }
        }
        samples[5] = -3;
        Check.equal(10 << 1, model.sign(1, 1), "opposite horizontal signs cancel");
        Check.equal(15, model.refinement(1, 1, false), "first refinement with significant neighbors");
        Check.equal(16, model.refinement(1, 1, true), "later refinement");
        Arrays.fill(samples, 0L);
        Check.equal(14, model.refinement(1, 1, false), "first isolated refinement");
        byte[] states = new byte[PdfJpxBlockContexts.COUNT];
        Arrays.fill(states, (byte) 95);
        PdfJpxBlockContexts.reset(states);
        Check.equal(8, states[0], "all-zero neighborhood begins at state 4 with MPS zero");
        Check.equal(6, states[PdfJpxBlockContexts.RUN], "run length begins at state 3");
        Check.equal(92, states[PdfJpxBlockContexts.UNIFORM], "uniform begins at state 46");
        Check.equal(0, states[13], "normal contexts are reset to state and MPS zero");
    }

    /** Checks downward context at a stripe boundary and image bounds. / 줄무늬 경계와 이미지 범위에서 아래쪽 문맥을 확인한다. */
    public void testVerticalCausality() {
        long[] samples = new long[18];
        samples[4 * 3 + 1] = -3;
        samples[4 * 3] = 2;
        PdfJpxBlockContexts ordinary = new PdfJpxBlockContexts(samples, 3, 6, 0, false);
        PdfJpxBlockContexts causal = new PdfJpxBlockContexts(samples, 3, 6, 0, true);
        Check.equal(3, ordinary.significance(1, 3), "ordinary context sees significant next-stripe neighbors");
        Check.equal(0, causal.significance(1, 3), "causal context does not see into the next stripe");
        Check.equal((10 << 1) | 1, ordinary.sign(1, 3), "ordinary sign prediction sees a negative coefficient below");
        Check.equal(9 << 1, causal.sign(1, 3), "causal sign context ignores lower stripe");
        Check.equal(14, causal.refinement(1, 3, false), "causal refinement sees no neighbors");
        Check.equal(3, causal.significance(1, 5), "the bottom edge can still see the previous row");
        Check.equal(0, causal.significance(0, 0), "out-of-bounds neighbors are insignificant");
    }

    /** Marks a requested number of neighbors as significant. / 지정한 수만큼 이웃을 유의하게 표시한다.
     * @param samples writable coefficient grid / 쓸 수 있는 계수 격자
     * @param indices neighbor indices / 이웃 색인
     * @param count number of neighbors to mark / 표시할 이웃 수
     */
    private static void mark(long[] samples, int[] indices, int count) {
        // 부호의 유무와 관계없이 유의성 개수에 포함되는지 확인한다.
        for (int i = 0; i < count; i++) {
            samples[indices[i]] = (i & 1) == 0 ? -1 : 1;
        }
    }
}
