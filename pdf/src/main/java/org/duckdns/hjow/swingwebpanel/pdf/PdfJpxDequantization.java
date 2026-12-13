package org.duckdns.hjow.swingwebpanel.pdf;

/** Applies inverse quantization for one JPEG 2000 sub-band. / JPEG 2000 서브밴드 하나의 역양자화를 적용한다. */
final class PdfJpxDequantization {
    /** Number of unshifted magnitude planes described by the quantization fields. / 양자화 필드가 선언한 이동 전 크기 평면 수. */
    final int planes;
    /** Reconstruction step for one quantized coefficient. / 양자화 계수 하나의 복원 단계 크기. */
    final double step;
    /** Whether coefficients use the reversible integer quantizer. / 계수가 가역 정수 양자화를 쓰는지 여부. */
    private final boolean reversible;

    /** Calculates the sub-band's magnitude range and reconstruction step. / 서브밴드의 크기 범위와 복원 단계를 계산한다.
     * @param quantization effective QCD or QCC parameters / 적용되는 QCD 또는 QCC 매개변수
     * @param precision component bit depth from SIZ / SIZ의 성분 비트 깊이
     * @param band sub-band with its orientation and position in quantization order / 방향과 양자화 순서가 있는 서브밴드
     */
    PdfJpxDequantization(PdfJpxOptions.Quantization quantization, int precision, PdfJpxPacketGrid.Band band) {
        reversible = quantization.mode == 0;
        boolean derived = quantization.mode == 1;
        int word = quantization.steps[derived ? 0 : band.stepIndex];
        int exponent = word >>> 11;
        if (derived && band.stepIndex != 0) {
            // LL 다음의 고주파 서브밴드 세 개가 같은 분해 단계의 지수를 공유한다.
            exponent -= (band.stepIndex - 1) / 3;
        }
        planes = Math.max(0, quantization.guard + exponent - 1);
        int gain = (band.orientation & 1) + (band.orientation >>> 1);
        step = reversible ? 1.0 : Math.scalb(1.0 + (word & 2047) / 2048.0, precision + gain - exponent);
    }

    /** Converts a decoded fixed-point midpoint to a wavelet coefficient. / 해석한 고정소수점 중점을 웨이블릿 계수로 바꾼다.
     * @param midpoint signed twice-midpoint from the code-block decoder / 코드 블록 디코더에서 나온 부호 있는 두 배 중점
     * @return reconstructed integer or real-valued coefficient / 복원한 정수 또는 실수 계수
     */
    double coefficient(long midpoint) {
        // 가역에서는 부호를 보존하며 정수로 자르고 비가역에서는 반 단계 중점을 사용한다.
        return reversible ? midpoint / 2 : midpoint * (0.5 * step);
    }
}
