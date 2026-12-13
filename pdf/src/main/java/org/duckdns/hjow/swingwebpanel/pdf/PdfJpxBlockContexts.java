package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.Arrays;

/** Derives the JPEG 2000 MQ contexts from the current code-block coefficients. / 현재 코드 블록 계수에서 JPEG 2000 MQ 문맥을 계산한다. */
final class PdfJpxBlockContexts {
    /** Number of code block contexts in Annex D. / 부속서 D의 코드 블록 문맥 수. */
    static final int COUNT = 19;
    /** MQ context for cleanup run-length decisions. / 정리 패스의 연속 길이 결정 MQ 문맥. */
    static final int RUN = 17;
    /** Uniform probability MQ context. / 일정 확률 MQ 문맥. */
    static final int UNIFORM = 18;

    /** Coefficients with sign, or zero if not yet significant. / 부호 있는 계수, 아직 유의하지 않으면 0. */
    private final long[] coefficients;
    /** Code-block width. / 코드 블록 너비. */
    private final int width;
    /** Code-block height. / 코드 블록 높이. */
    private final int height;
    /** Orientation of the sub-band storing this block. / 이 블록을 담은 서브밴드 방향. */
    private final int orientation;
    /** Whether neighbors from the following stripe must be ignored. / 다음 줄무늬 영역의 이웃을 무시해야 하는지 여부. */
    private final boolean causal;

    /** Makes a context model over the caller's changing code-block buffer. / 호출자가 갱신하는 코드 블록 버퍼로 문맥 모델을 만든다.
     * @param coefficients signed coefficient grid / 부호 있는 계수 격자
     * @param width block width / 블록 너비
     * @param height block height / 블록 높이
     * @param orientation zero for LL, one for HL, two for LH, three for HH / LL은 0, HL은 1, LH는 2, HH는 3
     * @param causal whether to apply vertically causal stripes / 수직 인과 줄무늬를 적용할지 여부
     */
    PdfJpxBlockContexts(long[] coefficients, int width, int height, int orientation, boolean causal) {
        this.coefficients = coefficients;
        this.width = width;
        this.height = height;
        this.orientation = orientation;
        this.causal = causal;
    }

    /** Resets the MQ states for the start of a code block or a code pass with reset enabled. / 코드 블록 또는 초기화 설정이 있는 패스 시작에서 MQ 상태를 초기화한다.
     * @param states context bytes in the MQ decoder's state/polarity format / MQ 디코더의 상태·극성 형식의 문맥 바이트
     */
    static void reset(byte[] states) {
        Arrays.fill(states, (byte) 0);
        states[0] = 4 << 1;
        states[RUN] = 3 << 1;
        states[UNIFORM] = 46 << 1;
    }

    /** Looks up the significance context for a candidate coefficient. / 후보 계수의 유의성 문맥을 구한다.
     * @param x column relative to the code block / 코드 블록 안의 열
     * @param y row relative to the code block / 코드 블록 안의 행
     * @return MQ context index from zero through eight / 0~8의 MQ 문맥 색인
     */
    int significance(int x, int y) {
        int counts = neighbors(x, y);
        int h = counts & 3;
        int v = (counts >>> 2) & 3;
        int diagonal = counts >>> 4;
        if (orientation == 3) {
            // HH에서는 가로·세로를 같은 비중으로 합해 대각선 수를 먼저 적용한다.
            int axes = Math.min(2, h + v);
            return diagonal >= 3 ? 8 : diagonal == 2 ? 6 + Math.min(axes, 1) : 3 * diagonal + axes;
        }
        if (orientation == 1) {
            // HL의 가로·세로 중요도는 LL·LH와 서로 바뀐다.
            int swap = h;
            h = v;
            v = swap;
        }
        if (h == 2) {
            return 8;
        }
        if (h == 1) {
            return v != 0 ? 7 : diagonal != 0 ? 6 : 5;
        }
        return v != 0 ? v + 2 : Math.min(2, diagonal);
    }

    /** Computes the sign context and prediction bit for a newly significant coefficient. / 새로 유의해진 계수에 대해 부호 문맥과 예측 비트를 계산한다.
     * @param x column relative to the code block / 코드 블록 안의 열
     * @param y row relative to the code block / 코드 블록 안의 행
     * @return context in the high bits and sign prediction in the low bit / 상위 비트의 문맥과 하위 비트의 부호 예측값
     */
    int sign(int x, int y) {
        int h = Integer.signum(Long.signum(sample(x - 1, y)) + Long.signum(sample(x + 1, y)));
        int down = seesBelow(y) ? Long.signum(sample(x, y + 1)) : 0;
        int v = Integer.signum(Long.signum(sample(x, y - 1)) + down);
        if (h == 0) {
            return v == 0 ? 9 << 1 : (10 << 1) | (v < 0 ? 1 : 0);
        }
        // 가로 기여가 음수이면 가로·세로 부호를 뒤집어 같은 문맥을 사용한다.
        return ((12 + h * v) << 1) | (h < 0 ? 1 : 0);
    }

    /** Gets the MQ context for a magnitude refinement decision. / 크기 보정 결정의 MQ 문맥을 구한다.
     * @param x column relative to the code block / 코드 블록 안의 열
     * @param y row relative to the code block / 코드 블록 안의 행
     * @param alreadyRefined true after this coefficient's first refinement / 이 계수의 첫 보정 뒤에는 true
     * @return context index from 14 through 16 / 14~16의 문맥 색인
     */
    int refinement(int x, int y, boolean alreadyRefined) {
        if (alreadyRefined) {
            return 16;
        }
        return neighbors(x, y) == 0 ? 14 : 15;
    }

    /** Counts significant neighbors in horizontal, vertical and diagonal groups. / 유의한 이웃을 가로·세로·대각선 그룹마다 센다.
     * @param x center column / 가운데 열
     * @param y center row / 가운데 행
     * @return horizontal in bits 0–1, vertical in 2–3 and diagonal in 4–6 / 가로 수는 비트 0~1, 세로 수는 2~3, 대각선 수는 4~6
     */
    private int neighbors(int x, int y) {
        int h = significant(x - 1, y) + significant(x + 1, y);
        int v = significant(x, y - 1);
        int d = significant(x - 1, y - 1) + significant(x + 1, y - 1);
        if (seesBelow(y)) {
            v += significant(x, y + 1);
            d += significant(x - 1, y + 1) + significant(x + 1, y + 1);
        }
        return h | (v << 2) | (d << 4);
    }

    /** Checks whether the following row is within the current vertical coding context. / 다음 행이 현재 수직 부호화 문맥에 속하는지 확인한다.
     * @param y center row in the code block / 코드 블록에서 가운데 행
     * @return false at the last row of each causal stripe / 인과 줄무늬의 마지막 행에서 false
     */
    private boolean seesBelow(int y) {
        return !causal || (y & 3) != 3;
    }

    /** Gets a neighbor's binary significance state. / 이웃의 이진 유의성 상태를 가져온다.
     * @param x neighbor column / 이웃 열
     * @param y neighbor row / 이웃 행
     * @return one for a significant coefficient, otherwise zero / 유의한 계수이면 1, 아니면 0
     */
    private int significant(int x, int y) {
        return sample(x, y) == 0 ? 0 : 1;
    }

    /** Gets a signed coefficient and treats out-of-bounds coordinates as zero. / 부호 있는 계수를 얻고 범위 밖 좌표는 0으로 처리한다.
     * @param x sample column / 샘플 열
     * @param y sample row / 샘플 행
     * @return decoded coefficient or zero / 복원한 계수 또는 0
     */
    private long sample(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height ? coefficients[y * width + x] : 0;
    }
}
