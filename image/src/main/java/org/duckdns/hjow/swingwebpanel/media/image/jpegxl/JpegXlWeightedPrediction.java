package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Weighted JPEG XL Modular predictor and its two-row history.
 * <p>
 * JPEG XL Modular 가중 예측과 두 행의 오차 기록을 관리한다.
 */
final class JpegXlWeightedPrediction {

    /** Default predictor parameters and weights in wire order. / 전송 순서의 기본 예측 매개변수 및 가중치. */
    private static final int[] DEFAULT = {16, 10, 7, 7, 7, 0, 0, 13, 12, 12, 12};
    /** Fixed-point fractional precision of the recurrence. / 반복 계산의 고정 소수점 소수 비트 수. */
    private static final int FRACTION = 3;
    /** Rounding constant when the fractional bits are removed. / 소수 비트를 없앨 때의 반올림 상수. */
    private static final int ROUND = 3;
    /** Constant numerator in the format's approximate division. / 형식의 근사 나눗셈에서 사용하는 고정 분자. */
    private static final int RECIPROCAL = 1 << 24;

    /** Channel row width. / 채널의 행 폭. */
    private final int width;
    /** Number of error slots in one row including the guard samples. / 여유 표본을 포함한 한 행의 오차 슬롯 수. */
    private final int stride;
    /** The serialized predictor parameters. / 직렬화한 예측 매개변수. */
    private final int[] parameters;
    /** Previous absolute error for each candidate including contributions from the preceding sample. / 직전 표본 기여분을 포함한 각 후보의 이전 절댓값 오차. */
    private final int[][] errors;
    /** Signed errors of the weighted predictor. / 가중 예측의 부호 있는 오차. */
    private final int[] weightedErrors;
    /** Current candidate predictions in fixed-point form. / 고정 소수점인 현재 후보 예측값. */
    private final long[] estimates = new long[4];
    /** Current temporary weights. / 현재 임시 가중치. */
    private final int[] weights = new int[4];
    /** Current fixed-point weighted prediction. / 현재 고정 소수점 가중 예측값. */
    private long weighted;

    /** Creates zero-initialized predictor history for a channel. / 채널에 대해 0으로 초기화한 예측 기록을 만든다. */
    JpegXlWeightedPrediction(int width, int[] parameters) {
        this.width = width;
        this.stride = width + 2;
        this.parameters = parameters;
        this.errors = new int[4][2 * stride];
        this.weightedErrors = new int[2 * stride];
    }

    /** Reads custom weights or returns the format's default configuration. / 사용자 가중치를 읽거나 형식의 기본 설정을 반환한다. */
    static int[] readParameters(JpegXlBits bits) throws MediaException {
        if (bits.read(1) != 0) {
            return DEFAULT;
        }
        int[] values = new int[DEFAULT.length];
        for (int index = 0; index < values.length; index++) { // 예측 계수 일곱 개 다음에 가중치 네 개가 온다.
            values[index] = (int) bits.read(index < 7 ? 5 : 4);
        }
        return values;
    }

    /** Predicts the sample and fills the weighted-error property of the current position. / 표본을 예측하고 현재 위치의 가중 오차 속성을 채운다. */
    long predict(int[] properties, int x, int y, long north, long west, long northEast, long northWest, long northNorth) {
        int row = (y & 1) == 0 ? stride : 0;
        int previous = stride - row;
        int n = previous + x;
        int ne = x + 1 < width ? n + 1 : n;
        int nw = x == 0 ? n : n - 1;
        int total = 0;
        for (int index = 0; index < weights.length; index++) {
            // 누적 오차를 부호 없는 32비트로 해석하고 형식의 정수 역수로 나눈다.
            long sum = (errors[index][n] + errors[index][ne] + errors[index][nw]) & 0xffffffffL;
            int shift = Math.max(0, 63 - Long.numberOfLeadingZeros(sum + 1) - 5);
            int inverse = RECIPROCAL / (1 + (int) (sum >> shift));
            weights[index] = 4 + ((parameters[index + 7] * inverse) >> shift);
            total += weights[index];
        }
        int shift = 31 - Integer.numberOfLeadingZeros(total) - 4;
        total = 0;
        // 가중치 합이 고정 범위에 들도록 네 가중치를 함께 줄인다.
        for (int index = 0; index < weights.length; index++) {
            weights[index] >>= shift;
            total += weights[index];
        }
        long ew = x == 0 ? 0 : weightedErrors[row + x - 1];
        long en = weightedErrors[n];
        long enw = weightedErrors[nw];
        long ene = weightedErrors[ne];
        long strongest = Math.abs(en) > Math.abs(ew) ? en : ew;
        if (Math.abs(enw) > Math.abs(strongest)) {
            strongest = enw;
        }
        if (Math.abs(ene) > Math.abs(strongest)) {
            strongest = ene;
        }
        properties[JpegXlModularPrediction.WEIGHTED_PROPERTY] = (int) strongest;
        north <<= FRACTION;
        west <<= FRACTION;
        northEast <<= FRACTION;
        northWest <<= FRACTION;
        northNorth <<= FRACTION;
        long sumErrors = en + ew;
        estimates[0] = west + northEast - north;
        estimates[1] = north - (((sumErrors + ene) * parameters[0]) >> 5);
        estimates[2] = west - (((sumErrors + enw) * parameters[1]) >> 5);
        estimates[3] = north - ((enw * parameters[2] + en * parameters[3] + ene * parameters[4]
                + (northNorth - north) * parameters[5] + (northWest - west) * parameters[6]) >> 5);
        long sum = (total >> 1) - 1;
        for (int index = 0; index < weights.length; index++) { // 정규화된 가중치와 고정 소수점 예측값의 곱을 합한다.
            sum += estimates[index] * weights[index];
        }
        weighted = (sum * (RECIPROCAL / total)) >> 24;
        if (((en ^ ew) | (en ^ enw)) <= 0) {
            weighted = Math.max(Math.min(west, Math.min(northEast, north)),
                    Math.min(Math.max(west, Math.max(northEast, north)), weighted));
        }
        return (weighted + ROUND) >> FRACTION;
    }

    /** Updates the candidate and weighted errors after reconstructing a sample. / 표본을 복원한 뒤 개별 및 가중 오차를 갱신한다. */
    void update(int x, int y, int value) {
        int row = (y & 1) == 0 ? stride : 0;
        int previous = stride - row;
        long actual = (long) value << FRACTION;
        weightedErrors[row + x] = (int) (weighted - actual);
        // 하위 예측기마다 이번 오차를 기록해 다음 화소의 가중치에 반영한다.
        for (int index = 0; index < estimates.length; index++) {
            int error = (int) ((Math.abs(estimates[index] - actual) + ROUND) >> FRACTION);
            errors[index][row + x] = error;
            errors[index][previous + x + 1] += error;
        }
    }
}
