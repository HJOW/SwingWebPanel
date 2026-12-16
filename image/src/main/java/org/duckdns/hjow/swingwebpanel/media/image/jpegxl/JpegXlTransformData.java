package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Custom opsin and upsampling fields following JPEG XL image metadata. / JPEG XL 이미지 메타데이터에 이어지는 사용자 지정 옵신 및 업샘플링 필드. */
final class JpegXlTransformData {
    /** Number of serialized weights for each of the three scaling factors. / 세 확대 배율에 순서대로 저장하는 가중치 개수. */
    private static final int[] WEIGHT_COUNTS = {15, 55, 210};
    /** Coefficient count of the optional 3-by-3 matrix and its biases. / 선택 3×3 행렬과 바이어스의 계수 개수. */
    private static final int OPSIN_COUNT = 9 + 3 + 4;
    /** Matrix and bias values in codestream order, or null for defaults. / 코드스트림 순서의 행렬과 바이어스. 기본값이면 null. */
    final float[] opsin;
    /** Custom kernel coefficients indexed by scaling factor, with absent entries for defaults. / 확대 배율별 사용자 지정 커널 계수. 누락한 항목에는 기본값을 쓴다. */
    final float[][] weights;

    /** Stores the explicitly supplied transform fields. / 명시적으로 제공된 변환 필드를 저장한다. */
    private JpegXlTransformData(float[] opsin, float[][] weights) {
        this.opsin = opsin;
        this.weights = weights;
    }

    /** Reads only fields present under the two default flags and the weight mask. / 두 기본값 플래그와 가중치 마스크에 따라 존재하는 필드만 읽는다. */
    static JpegXlTransformData read(JpegXlBits bits, boolean xyb) throws MediaException {
        float[][] weights = new float[WEIGHT_COUNTS.length][];
        if (bits.read(1) != 0) {
            return new JpegXlTransformData(null, weights);
        }
        float[] opsin = xyb && bits.read(1) == 0 ? values(bits, OPSIN_COUNT) : null;
        int mask = (int) bits.read(3);
        for (int scale = 0; scale < weights.length; scale++) { // 비트가 지정한 배율의 커널 계수만 해석한다.
            if ((mask & (1 << scale)) != 0) {
                weights[scale] = values(bits, WEIGHT_COUNTS[scale]);
            }
        }
        return new JpegXlTransformData(opsin, weights);
    }

    /** Reads the bounded finite coefficients in serialized order. / 한도가 정해진 유한 계수를 저장 순서대로 읽는다. */
    private static float[] values(JpegXlBits bits, int count) throws MediaException {
        float[] coefficients = new float[count];
        for (int i = 0; i < count; i++) { // 각 binary16 값을 유한 수로 검증한다.
            coefficients[i] = JpegXlSampleFormat.readFiniteHalf(bits);
        }
        return coefficients;
    }
}
