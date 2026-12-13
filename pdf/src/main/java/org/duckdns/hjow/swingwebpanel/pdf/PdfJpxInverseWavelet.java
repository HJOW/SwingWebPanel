package org.duckdns.hjow.swingwebpanel.pdf;

/** Applies the one-dimensional JPEG 2000 lifting filters to interleaved samples. / 교차 배치한 JPEG 2000 샘플에 1차원 리프팅 필터를 적용한다. */
strictfp final class PdfJpxInverseWavelet {
    /** First high-pass analysis lifting constant, alpha. / 첫 고주파 분석 리프팅 상수 알파. */
    private static final double ALPHA = -1.586134342059924;
    /** First low-pass analysis lifting constant, beta. / 첫 저주파 분석 리프팅 상수 베타. */
    private static final double BETA = -0.052980118572961;
    /** Second high-pass analysis lifting constant, gamma. / 두 번째 고주파 분석 리프팅 상수 감마. */
    private static final double GAMMA = 0.882911075530934;
    /** Second low-pass analysis lifting constant, delta. / 두 번째 저주파 분석 리프팅 상수 델타. */
    private static final double DELTA = 0.443506852043971;
    /** 9/7 low-pass synthesis scale, K. / 9/7 저주파 합성 배율 K. */
    private static final double SCALE = 1.230174104914001;

    /** Prevents construction of this filter utility. / 필터 도우미를 직접 만들지 못하게 한다. */
    private PdfJpxInverseWavelet() {
    }

    /** Applies the specified synthesis filter in place to the useful part of the sample buffer. / 샘플 버퍼의 유효한 구간에 선택 합성 필터를 제자리에서 적용한다.
     * @param signal interleaved low and high band coefficients in sample coordinate order / 샘플 좌표 순서로 교차 배치한 저주파·고주파 계수
     * @param length number of samples to reconstruct / 복원할 샘플 수
     * @param origin absolute sample coordinate of the first entry / 첫 항목의 절대 샘플 좌표
     * @param reversible true for integer 5/3, false for irreversible 9/7 / 정수 5/3이면 true, 비가역 9/7이면 false
     */
    static void synthesize(double[] signal, int length, int origin, boolean reversible) {
        int phase = origin & 1;
        if (length < 2) {
            // 홀수 원점의 고립 샘플은 분해 시 두 배였으므로 두 방식 모두 절반으로 복원한다.
            if (length == 1 && phase != 0) {
                signal[0] *= 0.5;
            }
            return;
        }
        if (reversible) {
            filter53(signal, length, phase);
        } else {
            filter97(signal, length, phase);
        }
    }

    /** Undoes the integer update and prediction steps of the reversible filter. / 가역 필터의 정수 갱신과 예측 단계를 거꾸로 적용한다.
     * @param signal interleaved coefficients / 교차 배치한 계수
     * @param length number of valid coefficients / 유효한 계수 수
     * @param phase local offset of an even absolute coordinate / 짝수 절대 좌표의 구간 내 위치
     */
    private static void filter53(double[] signal, int length, int phase) {
        // 짝수 절대 좌표의 갱신을 먼저 되돌리고 내림으로 음수까지 정확히 처리한다.
        for (int i = phase; i < length; i += 2) {
            signal[i] -= Math.floor((neighborSum(signal, length, i) + 2) * 0.25);
        }
        // 되살린 짝수 계수에서 홀수 절대 좌표의 예측을 복구한다.
        for (int i = 1 - phase; i < length; i += 2) {
            signal[i] += Math.floor(neighborSum(signal, length, i) * 0.5);
        }
    }

    /** Applies the irreversible scaling and four inverse lifting steps. / 비가역 배율과 역방향 리프팅 네 단계를 적용한다.
     * @param signal interleaved coefficients / 교차 배치한 계수
     * @param length number of valid coefficients / 유효한 계수 수
     * @param phase local offset of an even absolute coordinate / 짝수 절대 좌표의 구간 내 위치
     */
    private static void filter97(double[] signal, int length, int phase) {
        // 저주파와 고주파를 서로 역수인 배율로 먼저 정규화한다.
        for (int i = 0; i < length; i++) {
            signal[i] = (i & 1) == phase ? signal[i] * SCALE : signal[i] / SCALE;
        }
        lift(signal, length, phase, DELTA);
        lift(signal, length, 1 - phase, GAMMA);
        lift(signal, length, phase, BETA);
        lift(signal, length, 1 - phase, ALPHA);
    }

    /** Applies one inverse lifting step to all samples of a given parity. / 한 짝홀 위상의 전체 샘플에 역리프팅 한 단계를 적용한다.
     * @param signal interleaved samples / 교차 배치한 샘플
     * @param length number of valid coefficients / 유효한 계수 수
     * @param first local offset of the first updated sample / 처음 갱신할 샘플의 구간 내 위치
     * @param weight analysis lifting coefficient to undo / 되돌릴 분석 리프팅 계수
     */
    private static void lift(double[] signal, int length, int first, double weight) {
        // 이웃의 반대 위상 값은 이 단계 동안 고정돼 있다.
        for (int i = first; i < length; i += 2) {
            signal[i] -= weight * neighborSum(signal, length, i);
        }
    }

    /** Adds the two nearest neighbors with whole-sample symmetric extension. / 샘플 전체 대칭 확장을 적용해 가장 가까운 두 이웃의 합을 얻는다.
     * @param signal interleaved samples / 교차 배치한 샘플
     * @param length number of valid samples, at least two / 유효한 샘플 수, 최소 2
     * @param index current position / 현재 위치
     * @return adjacent samples' sum with the out-of-range neighbor mirrored / 범위 밖 이웃을 반사한 인접 샘플의 합
     */
    private static double neighborSum(double[] signal, int length, int index) {
        int before = index == 0 ? 1 : index - 1;
        int after = index == length - 1 ? index - 1 : index + 1;
        return signal[before] + signal[after];
    }
}
