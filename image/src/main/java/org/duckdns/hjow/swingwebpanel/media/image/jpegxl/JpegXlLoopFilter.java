package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Holds the Gaborish and edge-preserving filter parameters of a JPEG XL frame.
 * <p>
 * JPEG XL 프레임의 Gaborish 및 경계 보존 필터 설정을 보관한다.
 */
final class JpegXlLoopFilter {
    /** Default convolution and edge-filter settings. / 기본 합성곱 및 경계 필터 설정. */
    static final JpegXlLoopFilter DEFAULT = new JpegXlLoopFilter(true, null, 2, null, null, null, 1);
    /** Whether the Gaborish convolution is enabled. / Gaborish 합성곱 사용 여부. */
    final boolean gaborish;
    /** Optional pair of kernel weights for each of three channels. / 세 채널의 선택 커널 가중치 쌍. */
    final float[] kernels;
    /** Edge-preserving filter iterations, zero when disabled. / 경계 보존 필터 반복 횟수. 사용하지 않을 때 0. */
    final int iterations;
    /** Custom sharpness lookup values, or null for defaults. / 사용자 지정 선명도 조회값. 기본값이면 null. */
    final float[] sharpness;
    /** Optional scales and two small-weight cutoffs. / 선택 채널 배율과 낮은 가중치 기준 두 개. */
    final float[] weights;
    /** Optional quantization, pass and border sigma scales. / 선택 양자화, 패스 및 경계 시그마 배율. */
    final float[] sigma;
    /** Sigma for Modular mode. / 모듈러 방식의 시그마. */
    final float modularSigma;

    /** Stores a decoded set of postfilter fields. / 해석한 후처리 필터 필드를 보관한다. */
    private JpegXlLoopFilter(boolean gaborish, float[] kernels, int iterations, float[] sharpness, float[] weights,
            float[] sigma, float modularSigma) {
        this.gaborish = gaborish;
        this.kernels = kernels;
        this.iterations = iterations;
        this.sharpness = sharpness;
        this.weights = weights;
        this.sigma = sigma;
        this.modularSigma = modularSigma;
    }

    /** Reads the optional finite filter fields and reserved extensions. / 선택 유한 필터 필드와 예약 확장을 읽는다. */
    static JpegXlLoopFilter read(JpegXlBits bits, boolean modular) throws MediaException {
        if (bits.read(1) != 0) {
            return DEFAULT;
        }
        boolean gaborish = bits.read(1) != 0;
        float[] kernels = gaborish && bits.read(1) != 0 ? values(bits, 6) : null;
        if (kernels != null) {
            for (int index = 0; index < kernels.length; index += 2) { // 합성곱 정규화의 분모가 0에 가까우면 거부한다.
                if (Math.abs(1 + 4 * (kernels[index] + kernels[index + 1])) < 1e-8) {
                    throw JpegXlFrameHeader.invalid("degenerate Gaborish kernel");
                }
            }
        }
        int iterations = (int) bits.read(2);
        float[] sharpness = null;
        float[] weights = null;
        float[] sigma = null;
        float modularSigma = 1;
        if (iterations != 0) {
            sharpness = !modular && bits.read(1) != 0 ? values(bits, 8) : null;
            weights = bits.read(1) != 0 ? values(bits, 5) : null;
            sigma = bits.read(1) != 0 ? values(bits, modular ? 3 : 4) : null;
            if (modular) {
                modularSigma = JpegXlSampleFormat.readFiniteHalf(bits);
                if (modularSigma < 1e-8) {
                    throw JpegXlFrameHeader.invalid("invalid Modular filter sigma");
                }
            }
        }
        JpegXlImageMetadata.skipExtensions(bits);
        return new JpegXlLoopFilter(gaborish, kernels, iterations, sharpness, weights, sigma, modularSigma);
    }

    /** Reads a group of finite binary16 values. / 유한 binary16 값의 그룹을 읽는다. */
    private static float[] values(JpegXlBits bits, int count) throws MediaException {
        float[] values = new float[count];
        for (int index = 0; index < count; index++) { // 모든 값은 저장 순서로 읽는다.
            values[index] = JpegXlSampleFormat.readFiniteHalf(bits);
        }
        return values;
    }
}
