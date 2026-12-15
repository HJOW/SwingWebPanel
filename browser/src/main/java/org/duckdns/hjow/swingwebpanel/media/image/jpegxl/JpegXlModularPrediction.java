package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

/**
 * Computes the neighborhood properties and non-weighted predictors of a Modular plane.
 * <p>
 * Modular 평면에서 이웃 속성과 비가중 예측을 계산한다.
 */
final class JpegXlModularPrediction {

    /** Number of context properties available before corresponding earlier channels. / 이전 채널 참조가 나오기 전의 문맥 속성 수. */
    static final int BASE_PROPERTIES = 16;
    /** Index of the signed weighted prediction error property. / 부호 있는 가중 예측 오차 속성의 인덱스. */
    static final int WEIGHTED_PROPERTY = 15;
    /** Predictor number for the adaptive weighted prediction. / 적응 가중 예측 방식 번호. */
    static final int WEIGHTED = 6;

    /** Immediate left sample. / 바로 왼쪽 표본. */
    long left;
    /** Immediate top sample. / 바로 위 표본. */
    long top;
    /** Top-left diagonal sample. / 왼쪽 위 대각선 표본. */
    long topLeft;
    /** Top-right diagonal sample. / 오른쪽 위 대각선 표본. */
    long topRight;
    /** Sample two positions to the left. / 두 자리 왼쪽 표본. */
    long leftLeft;
    /** Sample two rows above. / 두 행 위 표본. */
    long topTop;
    /** Sample above and two positions to the right. / 위쪽 두 자리 오른쪽 표본. */
    long topRightRight;

    /** Creates reusable neighborhood scratch storage. / 재사용하는 이웃 임시 저장소를 만든다. */
    JpegXlModularPrediction() {
    }

    /** Computes the neighboring pixels with the Modular edge extension rules. / Modular 가장자리 확장 규칙으로 이웃 화소를 계산한다. */
    void neighbors(int[] samples, int width, int x, int y) {
        int index = y * width + x;
        left = x > 0 ? samples[index - 1] : y > 0 ? samples[index - width] : 0;
        top = y > 0 ? samples[index - width] : left;
        topLeft = x > 0 && y > 0 ? samples[index - width - 1] : left;
        topRight = y > 0 && x + 1 < width ? samples[index - width + 1] : top;
        leftLeft = x > 1 ? samples[index - 2] : left;
        topTop = y > 1 ? samples[index - width * 2] : top;
        topRightRight = y > 0 && x + 2 < width ? samples[index - width + 2] : topRight;
    }

    /** Updates the context properties from coordinates and surrounding pixels. / 좌표 및 주변 화소로 문맥 속성을 갱신한다. */
    void properties(int[] values, int x) {
        values[3] = x;
        values[4] = (int) Math.abs(top);
        values[5] = (int) Math.abs(left);
        values[6] = (int) top;
        values[7] = (int) left;
        values[8] = (int) (left - values[9]);
        values[9] = (int) (left + top - topLeft);
        values[10] = (int) (left - topLeft);
        values[11] = (int) (topLeft - top);
        values[12] = (int) (top - topRight);
        values[13] = (int) (top - topTop);
        values[14] = (int) (left - leftLeft);
    }

    /** Returns the configured predictor for the current neighbors. / 현재 이웃에서 설정한 방식의 예측값을 돌려준다. */
    long predict(int predictor, long weighted) {
        switch (predictor) { // 예측 방식 열거 순서는 JPEG XL 코드스트림과 같다.
        case 0: return 0;
        case 1: return left;
        case 2: return top;
        case 3: return (left + top) / 2;
        case 4: return Math.abs(top - topLeft) < Math.abs(left - topLeft) ? left : top;
        case 5: return gradient(left, top, topLeft);
        case WEIGHTED: return weighted;
        case 7: return topRight;
        case 8: return topLeft;
        case 9: return leftLeft;
        case 10: return (left + topLeft) / 2;
        case 11: return (topLeft + top) / 2;
        case 12: return (top + topRight) / 2;
        case 13: return (6 * top - 2 * topTop + 7 * left + leftLeft + topRightRight + 3 * topRight + 8) / 16;
        default: throw new IllegalArgumentException("invalid Modular predictor");
        }
    }

    /** Limits the gradient to the range between the top and left samples. / 경사 예측값을 위쪽·왼쪽 표본 사이로 제한한다. */
    static long gradient(long left, long top, long topLeft) {
        return Math.max(Math.min(top, left), Math.min(Math.max(top, left), top + left - topLeft));
    }

    /** Writes the four properties contributed by an earlier, equally sized channel. / 크기가 동일한 이전 채널이 제공하는 네 속성을 기록한다. */
    static void reference(int[] properties, int offset, int[] samples, int width, int x, int y) {
        int index = y * width + x;
        long value = samples[index];
        long left = x == 0 ? 0 : samples[index - 1];
        long top = y == 0 ? left : samples[index - width];
        long topLeft = x != 0 && y != 0 ? samples[index - width - 1] : left;
        long residual = value - gradient(left, top, topLeft);
        properties[offset] = (int) Math.abs(value);
        properties[offset + 1] = (int) value;
        properties[offset + 2] = (int) Math.abs(residual);
        properties[offset + 3] = (int) residual;
    }
}
