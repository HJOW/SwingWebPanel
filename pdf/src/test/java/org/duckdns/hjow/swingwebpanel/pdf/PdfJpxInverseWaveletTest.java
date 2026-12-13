package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 one-dimensional inverse lifting and symmetric boundaries. / JPEG 2000의 1차원 역리프팅과 대칭 경계를 검사한다. */
public final class PdfJpxInverseWaveletTest {
    /** Low-pass synthesis impulse for distances zero through three from T.800 Table J.2. / T.800 표 J.2에서 거리 0~3의 저주파 합성 임펄스. */
    private static final double[] LOW_IMPULSE = { 1.115087052457000, 0.591271763114250, -0.057543526228500, -0.091271763114250 };
    /** High-pass synthesis impulse for distances zero through four from T.800 Table J.2. / T.800 표 J.2에서 거리 0~4의 고주파 합성 임펄스. */
    private static final double[] HIGH_IMPULSE = { 0.602949018236360, -0.266864118442875, -0.078223266528990,
        0.016864118442875, 0.026748757410811 };

    /** Creates inverse lifting tests. / 역리프팅 시험을 만든다. */
    public PdfJpxInverseWaveletTest() {
    }

    /** Checks even and odd origins, negative updates and two-sample boundaries for 5/3. / 5/3의 짝홀 원점, 음수 갱신과 두 샘플 경계를 검사한다. */
    public void testReversibleOriginsAndNegativeRounding() {
        verify(new double[] { 8, 2, -2, 10, 14 }, 0, true, new double[] { 7, 3, -5, 12, 9 });
        verify(new double[] { 10, 2, 4, 0, 7, -3 }, 7, true, new double[] { 8, -2, 1, -3, 2, -7 });
        verify(new double[] { 1, -17 }, 4, true, new double[] { 9, -8 });
        verify(new double[] { 17, 1 }, 5, true, new double[] { 9, -8 });
    }

    /** Checks both 9/7 synthesis responses against the independent convolution taps. / 독립 컨볼루션 탭과 9/7 합성 임펄스 응답 두 개를 대조한다. */
    public void testIrreversibleImpulseResponses() {
        impulse(LOW_IMPULSE, 8, 0);
        impulse(HIGH_IMPULSE, 9, 0);
        impulse(LOW_IMPULSE, 9, 5);
        impulse(HIGH_IMPULSE, 8, 5);
        verify(new double[] { 0, 2.5, 0, 2.5, 0, 2.5 }, 1, false, new double[] { 2.5, 2.5, 2.5, 2.5, 2.5, 2.5 });
    }

    /** Checks empty and one-sample regions of either parity. / 두 짝홀 조건에서 빈 영역과 한 샘플 영역을 검사한다. */
    public void testEmptyAndSingleSamples() {
        verify(new double[0], 9, true, new double[0]);
        verify(new double[] { 7 }, 2, true, new double[] { 7 });
        verify(new double[] { -14 }, 3, true, new double[] { -7 });
        verify(new double[] { 7.5 }, 2, false, new double[] { 7.5 });
        verify(new double[] { 15.5 }, 3, false, new double[] { 7.75 });
        double[] reused = { 9, 21, 45 };
        PdfJpxInverseWavelet.synthesize(reused, 1, 1, false);
        Check.near(21, reused[1], 0, "scratch beyond active length is untouched");
    }

    /** Applies a sample vector and compares its reconstruction. / 샘플 벡터에 필터를 적용하고 복원 값을 대조한다.
     * @param signal test fixture with interleaved coefficients / 교차 배치한 계수 시험 자료
     * @param origin sample origin / 샘플 원점
     * @param reversible whether to use 5/3 / 5/3 사용 여부
     * @param expected expected reconstructed samples / 기대 복원 샘플
     */
    private static void verify(double[] signal, int origin, boolean reversible, double[] expected) {
        PdfJpxInverseWavelet.synthesize(signal, signal.length, origin, reversible);
        // 각 샘플을 원래 위치의 기대 값과 대조한다.
        for (int i = 0; i < signal.length; i++) {
            Check.near(expected[i], signal[i], reversible ? 0 : 1e-12, "inverse wavelet sample " + i);
        }
    }

    /** Checks an interior impulse response in an even- or odd-origin sample array. / 짝수·홀수 원점의 샘플 배열에서 내부 임펄스 응답을 확인한다.
     * @param response reference taps indexed by distance / 거리를 색인으로 삼는 참조 탭
     * @param position impulse index / 임펄스 색인
     * @param origin sample origin / 샘플 원점
     */
    private static void impulse(double[] response, int position, int origin) {
        double[] input = new double[19];
        double[] expected = new double[input.length];
        input[position] = 1.0;
        // 가운데 임펄스의 좌우에 대칭인 참조 탭을 채운다.
        for (int i = 0; i < response.length; i++) {
            expected[position - i] = response[i];
            expected[position + i] = response[i];
        }
        verify(input, origin, false, expected);
    }
}
