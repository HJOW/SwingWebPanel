package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Restores DC coefficients from neighbouring macroblocks of the same tile (T.832 §9.6.1).
 * T.832 9.6.1절에 따라 같은 타일의 인접 매크로블록에서 DC 계수를 복원한다. */
final class JpegXrDcPrediction {
    /** Predicts from the left macroblock. / 왼쪽 매크로블록에서 예측한다. */
    static final int LEFT = 0;
    /** Predicts from the top macroblock. / 위쪽 매크로블록에서 예측한다. */
    static final int TOP = 1;
    /** Predicts from both neighbouring macroblocks. / 두 인접 매크로블록에서 예측한다. */
    static final int BOTH = 2;
    /** Uses only the residual at the first macroblock of a tile. / 타일의 첫 매크로블록에서 잔차만 사용한다. */
    static final int NONE = 3;

    /** Prevents construction of the stateless predictor. / 상태 없는 예측기의 생성을 막는다. */
    private JpegXrDcPrediction() {
    }

    /** Applies the predicted coefficient to every current DC residual. / 각 현재 DC 잔차에 예측 계수를 적용한다.
     * @param values current residuals, updated in place to coefficients / 현재 잔차. 같은 배열에서 계수로 갱신.
     * @param left restored left neighbour or null on the tile edge / 복원한 왼쪽 인접 값. 타일 가장자리이면 null.
     * @param top restored top neighbour or null on the tile edge / 복원한 위쪽 인접 값. 타일 가장자리이면 null.
     * @param topLeft restored diagonal neighbour or null on the tile edge / 복원한 대각선 인접 값. 타일 가장자리이면 null.
     * @param color internal colour format number / 내부 색 형식 번호
     * @return the direction used for this macroblock / 이 매크로블록에 적용한 방향
     * @throws MediaException if the sum overflows the coefficient range / 합이 계수 범위를 넘으면 발생 */
    static int restore(int[] values, int[] left, int[] top, int[] topLeft, int color) throws MediaException {
        int direction = choose(left, top, topLeft, color);
        if (direction == NONE) {
            return direction;
        }
        // 같은 방향을 모든 성분에 적용하되 가로 색차 서브샘플링에서는 평균을 올림한다.
        for (int i = 0; i < values.length; i++) {
            long coefficient = values[i] + prediction(direction, left, top, i, color);
            if (coefficient < Integer.MIN_VALUE || coefficient > Integer.MAX_VALUE) {
                throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: predicted DC coefficient is out of range");
            }
            values[i] = (int) coefficient;
        }
        return direction;
    }

    /** Returns the predicted DC term for one component. / 성분 하나의 예측 DC 값을 반환한다.
     * @param direction selected prediction direction / 선택한 예측 방향
     * @param left coefficients of the left macroblock / 왼쪽 매크로블록의 계수
     * @param top coefficients of the top macroblock / 위쪽 매크로블록의 계수
     * @param component component number / 성분 번호
     * @param color internal color format / 내부 색 형식
     * @return predicted coefficient or zero at tile origin / 예측 계수. 타일 원점은 0. */
    static long prediction(int direction, int[] left, int[] top, int component, int color) {
        switch (direction) {
            case LEFT:
                return left[component];
            case TOP:
                return top[component];
            case BOTH:
                int rounding = component != 0 && (color == 1 || color == 2) ? 1 : 0;
                return ((long) top[component] + left[component] + rounding) >> 1;
            default:
                return 0;
        }
    }

    /** Selects the prediction direction from tile edges and neighbour differences. / 타일 경계와 인접 값의 차이로 예측 방향을 고른다.
     * @param left restored left neighbour / 복원한 왼쪽 인접 값
     * @param top restored top neighbour / 복원한 위쪽 인접 값
     * @param topLeft restored diagonal neighbour / 복원한 대각선 인접 값
     * @param color internal colour format / 내부 색 형식
     * @return one of LEFT, TOP, BOTH and NONE / LEFT, TOP, BOTH, NONE 중 하나 */
    static int choose(int[] left, int[] top, int[] topLeft, int color) {
        if (left == null) {
            return top == null ? NONE : TOP;
        }
        if (top == null) {
            return LEFT;
        }
        long horizontal = Math.abs((long) topLeft[0] - left[0]);
        long vertical = Math.abs((long) topLeft[0] - top[0]);
        // 회색과 일반 다성분 형식은 첫 성분을, 나머지 형식은 색차 차이도 사용한다.
        if (color != 0 && color != 6) {
            int weight = color == 1 ? 8 : color == 2 ? 4 : 2;
            horizontal = horizontal * weight + Math.abs((long) topLeft[1] - left[1]) + Math.abs((long) topLeft[2] - left[2]);
            vertical = vertical * weight + Math.abs((long) topLeft[1] - top[1]) + Math.abs((long) topLeft[2] - top[2]);
        }
        if (horizontal * 4 < vertical) {
            return TOP;
        }
        return vertical * 4 < horizontal ? LEFT : BOTH;
    }
}
