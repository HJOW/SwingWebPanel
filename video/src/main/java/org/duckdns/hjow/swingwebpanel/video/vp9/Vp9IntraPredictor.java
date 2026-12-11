package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.util.Arrays;

/** Predicts intra samples from reconstructed neighboring rows and columns. / 복원한 이웃 행과 열에서 인트라 표본을 예측한다. */
final class Vp9IntraPredictor {

    /** Utility class. / 인트라 예측 유틸리티 클래스. */
    private Vp9IntraPredictor() {
    }

    /** Predicts one square transform block in raster order.
     * 래스터 순서로 정사각형 변환 블록 하나를 예측한다.
     * @param plane already reconstructed samples / 이미 복원한 표본
     * @param stride row stride / 행 간격
     * @param width motion-grid width in samples / 예측 격자의 표본 너비
     * @param height motion-grid height in samples / 예측 격자의 표본 높이
     * @param x first sample column / 첫 표본 열
     * @param y first sample row / 첫 표본 행
     * @param size transform width / 변환 너비
     * @param mode prediction mode number / 예측 모드 번호
     * @param hasLeft whether the left sample column is in this tile / 왼쪽 표본 열이 이 타일에 있는지 여부
     * @param notOnRight whether more samples are available above the block's right edge / 블록 오른쪽 끝 위에 표본이 더 있는지 여부
     * @param depth sample bit depth / 표본 비트 깊이
     * @return one predicted square block / 예측한 정사각형 블록 하나
     */
    static int[] predict(short[] plane, int stride, int width, int height, int x, int y, int size, int mode, boolean hasLeft, boolean notOnRight,
            int depth) {
        int[] above = new int[2 * size];
        int[] left = new int[size];
        int midpoint = 1 << (depth - 1);
        int maximum = (1 << depth) - 1;
        int topLeft = y == 0 ? midpoint - 1 : !hasLeft ? midpoint + 1 : plane[(y - 1) * stride + x - 1];
        for (int i = 0; i < size; i++) { // 왼쪽과 위에서 안쪽 표본을 읽거나 경계의 규격 기본값을 쓴다.
            left[i] = !hasLeft ? midpoint + 1 : plane[Math.min(height - 1, y + i) * stride + x - 1];
            above[i] = y == 0 ? midpoint - 1 : plane[(y - 1) * stride + Math.min(width - 1, x + i)];
        }
        for (int i = size; i < above.length; i++) { // 4×4 우상단을 사용할 때 외에는 위 행의 마지막 값을 늘린다.
            above[i] = y > 0 && notOnRight && size == 4 ? plane[(y - 1) * stride + Math.min(width - 1, x + i)] : above[size - 1];
        }
        int[] predicted = new int[size * size];
        if (mode == 0) {
            Arrays.fill(predicted, dc(above, left, hasLeft, y > 0, size, midpoint));
            return predicted;
        }
        for (int row = 0; row < size; row++) { // 각 좌표에서 선택된 방향 예측식을 적용한다.
            for (int col = 0; col < size; col++) {
                predicted[row * size + col] = directional(above, left, topLeft, mode, row, col, maximum);
            }
        }
        return predicted;
    }

    /** Averages the available neighbors, rounded to the nearest sample. / 사용할 수 있는 이웃의 평균을 표본으로 반올림한다.
     * @param above upper samples / 위쪽 표본
     * @param left left samples / 왼쪽 표본
     * @param hasLeft whether left neighbors exist / 왼쪽 이웃이 있는지 여부
     * @param hasAbove whether upper neighbors exist / 위쪽 이웃이 있는지 여부
     * @param size number of samples on each side / 각 변의 표본 수
     * @param midpoint fallback when neither side is available / 두 변 모두 사용할 수 없을 때의 중간값
     * @return a DC prediction / DC 예측
     */
    private static int dc(int[] above, int[] left, boolean hasLeft, boolean hasAbove, int size, int midpoint) {
        int divisor = (hasLeft ? size : 0) + (hasAbove ? size : 0);
        int sum = 0;
        for (int i = 0; i < size; i++) { // 존재하는 변의 표본만 평균에 포함한다.
            sum += (hasLeft ? left[i] : 0) + (hasAbove ? above[i] : 0);
        }
        return divisor == 0 ? midpoint : (sum + divisor / 2) / divisor;
    }

    /** Predicts one position under a directional or true-motion mode.
     * 방향 또는 TrueMotion 모드로 하나의 위치를 예측한다.
     * @param above upper samples and right extension / 위 표본과 오른쪽으로 연장한 값
     * @param left left samples / 왼쪽 표본
     * @param topLeft common corner sample / 공통 모서리 표본
     * @param mode prediction mode / 예측 모드
     * @param row row within the block / 블록 내 행
     * @param col column within the block / 블록 내 열
     * @param maximum highest allowed sample at this depth / 이 깊이의 최대 표본 값
     * @return predicted sample / 예측 표본
     */
    private static int directional(int[] above, int[] left, int topLeft, int mode, int row, int col, int maximum) {
        int diagonal;
        switch (mode) {
        case 1: // 수직 예측.
            return above[col];
        case 2: // 수평 예측.
            return left[row];
        case 3: // 45도 방향의 위 표본.
            diagonal = row + col;
            return diagonal + 2 >= above.length ? above[above.length - 1]
                    : average3(above[diagonal], above[diagonal + 1], above[diagonal + 2]);
        case 4: // 135도 방향에서 위·왼쪽을 잇는 경계를 사용한다.
            return averageBorder(above, left, topLeft, col - row);
        case 5: // 117도 방향에서 두 행마다 오른쪽 한 열을 옮긴다.
            int down = Math.min(row / 2, col);
            int r = row - 2 * down;
            int c = col - down;
            if (r == 0) {
                return average2(border(above, left, topLeft, c), above[c]);
            }
            return averageBorder(above, left, topLeft, r == 1 ? c : 1 - r);
        case 6: // 153도 방향에서 두 열마다 아래 한 행을 옮긴다.
            int right = Math.min(col / 2, row);
            int yy = row - right;
            int xx = col - 2 * right;
            if (xx == 0) {
                return average2(border(above, left, topLeft, -yy), left[yy]);
            }
            return averageBorder(above, left, topLeft, xx == 1 ? -yy : xx - 1);
        case 7: // 207도 방향에서 마지막 왼쪽 표본을 연장한다.
            int below = row + col / 2;
            int last = left.length - 1;
            if (below >= last) {
                return left[last];
            }
            return (col & 1) == 0 ? average2(left[below], left[below + 1])
                    : average3(left[below], left[below + 1], left[Math.min(last, below + 2)]);
        case 8: // 63도 방향에서 행의 홀짝으로 보간을 고른다.
            int top = col + row / 2;
            return (row & 1) == 0 ? average2(above[top], above[top + 1])
                    : average3(above[top], above[top + 1], above[top + 2]);
        default: // TrueMotion 예측을 표본 범위로 제한한다.
            return Math.max(0, Math.min(maximum, above[col] + left[row] - topLeft));
        }
    }

    /** Averages three adjacent samples from the joined left and upper borders. / 이어진 왼쪽·위 경계의 세 표본을 평균한다.
     * @param above above samples / 위 표본
     * @param left left samples / 왼쪽 표본
     * @param corner top-left sample / 왼쪽 위 표본
     * @param at center position relative to the corner / 모서리 기준 가운데 위치
     * @return rounded and weighted average / 가중 평균의 반올림
     */
    private static int averageBorder(int[] above, int[] left, int corner, int at) {
        return average3(border(above, left, corner, at - 1), border(above, left, corner, at), border(above, left, corner, at + 1));
    }

    /** Reads one sample from the joined left and upper borders. / 이어진 왼쪽·위 경계에서 표본 하나를 읽는다.
     * @param above above samples / 위 표본
     * @param left left samples / 왼쪽 표본
     * @param corner top-left sample / 왼쪽 위 표본
     * @param at where negative indexes refer to the left border / 음수는 왼쪽 경계를 가리키는 위치
     * @return one neighbor sample / 이웃 표본 하나
     */
    private static int border(int[] above, int[] left, int corner, int at) {
        return at == 0 ? corner : at > 0 ? above[at - 1] : left[-at - 1];
    }

    /** Rounds the mean of two samples. / 두 표본 평균을 반올림한다.
     * @param a first sample / 첫 표본
     * @param b second sample / 둘째 표본
     * @return rounded mean / 반올림 평균
     */
    private static int average2(int a, int b) {
        return (a + b + 1) >> 1;
    }

    /** Rounds the three-sample interpolation with twice the center weight. / 중심 가중치를 두 배 준 세 표본 보간을 반올림한다.
     * @param a first sample / 첫 표본
     * @param b center sample / 중심 표본
     * @param c final sample / 끝 표본
     * @return interpolated sample / 보간 표본
     */
    private static int average3(int a, int b, int c) {
        return (a + 2 * b + c + 2) >> 2;
    }
}
