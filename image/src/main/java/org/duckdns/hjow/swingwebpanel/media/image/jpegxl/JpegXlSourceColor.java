package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Format constants from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

/**
 * Inverts the JPEG XL channel color transforms before frame presentation.
 * <p>
 * 프레임 표시 전에 JPEG XL 채널 색 변환을 역으로 계산한다.
 */
final class JpegXlSourceColor {

    /** Frozen inverse opsin absorption matrix in row-major order. / 행 우선 순서의 고정 옵신 흡수 역행렬. */
    private static final double[] DEFAULT_MATRIX = {
        11.031566901960783, -9.866943921568629, -0.16462299647058826,
        -3.254147380392157, 4.418770392156863, -0.16462299647058826,
        -3.6588512862745097, 2.7129230470588235, 1.9459282392156863
    };
    /** Negative absorption bias in the default opsin transform. / 기본 옵신 변환의 음의 흡수 바이어스. */
    private static final double DEFAULT_BIAS = -0.0037930732552754493;

    /** Inverse opsin matrix. / 옵신 역행렬. */
    private final double[] matrix;
    /** Three negative absorption bias values. / 음의 흡수 바이어스 값 세 개. */
    private final double[] bias = new double[3];
    /** Cube roots of the absorption biases. / 흡수 바이어스의 세제곱근. */
    private final double[] root = new double[3];
    /** Scale from the codestream intensity target to nominal sRGB. / 코드스트림 밝기 목표에서 명목 sRGB로의 배율. */
    private final double intensity;
    /** Optional HDR adaptation and its reusable linear sample. / 선택 HDR 보정과 재사용하는 선형 표본. */
    private final JpegXlToneMap toneMap;
    /** Temporary RGB triplet used before transfer encoding. / 전달 함수를 적용하기 전에 사용하는 임시 RGB 값 세 개. */
    private final double[] linear = new double[3];

    /** Precomputes the inverse opsin transform for this image. / 이 이미지의 옵신 역변환을 준비한다. */
    JpegXlSourceColor(JpegXlTransformData transform, float maxNits) {
        this(transform, maxNits, null);
    }

    /** Precomputes the opsin inverse together with the original image's tone mapping. / 원본 이미지의 톤 매핑과 함께 옵신 역변환을 준비한다. */
    JpegXlSourceColor(JpegXlTransformData transform, JpegXlImageMetadata image) {
        this(transform, image.tone.maxNits, new JpegXlToneMap(image.tone, image.color.transfer, false, JpegXlToneMap.SRGB_LUMA));
    }

    /** Stores the inverse transform and the optional linear HDR stage. / 역변환과 선택 선형 HDR 단계를 보관한다. */
    private JpegXlSourceColor(JpegXlTransformData transform, float maxNits, JpegXlToneMap tone) {
        float[] custom = transform.opsin;
        if (custom == null) {
            matrix = DEFAULT_MATRIX;
        } else {
            matrix = new double[9];
            // 사용자 지정 역옵신 행렬의 아홉 계수를 복사한다.
            for (int index = 0; index < matrix.length; index++) {
                matrix[index] = custom[index];
            }
        }
        // 성분별 옵신 바이어스와 그 세제곱근을 미리 계산한다.
        for (int index = 0; index < bias.length; index++) {
            bias[index] = custom == null ? DEFAULT_BIAS : custom[9 + index];
            root[index] = Math.cbrt(bias[index]);
        }
        intensity = JpegXlToneMap.DISPLAY_NITS / maxNits;
        toneMap = tone != null && tone.needed() ? tone : null;
    }

    /** Converts Modular Y, X, B-minus-Y samples to the unfiltered XYB planes. / Modular의 Y, X, B-Y 표본을 필터 적용 전 XYB 평면으로 바꾼다. */
    static void modularPlanes(int[][] samples, float[][] output, float[] dc) {
        // Modular의 Y, X, B-Y 정수 평면을 역양자화해 X, Y, B 순서로 바꾼다.
        for (int index = 0; index < output[0].length; index++) {
            output[0][index] = samples[1][index] * dc[0];
            output[1][index] = samples[0][index] * dc[1];
            output[2][index] = (samples[2][index] + (long) samples[0][index]) * dc[2];
        }
    }

    /** Converts complete XYB planes in place to nominal encoded sRGB. / 전체 XYB 평면을 제자리에서 명목 부호화 sRGB로 변환한다. */
    void xyb(float[][] planes) {
        // 모든 화소의 XYB 값을 제자리에서 출력 색으로 변환한다.
        for (int index = 0; index < planes[0].length; index++) {
            xyb(planes[0][index], planes[1][index], planes[2][index], planes, index);
        }
    }

    /** Inverts the XYB mixing and cube-root transfer for one sample. / 표본 하나의 XYB 혼합과 세제곱근 전달을 역으로 계산한다. */
    void xyb(double x, double y, double b, float[][] output, int index) {
        double mixed0 = cube(y + x - root[0]) + bias[0];
        double mixed1 = cube(y - x - root[1]) + bias[1];
        double mixed2 = cube(b - root[2]) + bias[2];
        // 세제곱으로 되돌린 혼합 신호에 역옵신 행렬과 밝기 배율을 적용한다.
        for (int channel = 0; channel < 3; channel++) {
            int offset = channel * 3;
            linear[channel] = (matrix[offset] * mixed0 + matrix[offset + 1] * mixed1 + matrix[offset + 2] * mixed2) * intensity;
        }
        if (toneMap != null) {
            toneMap.map(linear);
        }
        // 선형 성분에 전달 함수를 적용해 출력 평면에 기록한다.
        for (int channel = 0; channel < 3; channel++) {
            output[channel][index] = (float) encode(linear[channel]);
        }
    }

    /** Converts full-range centered JFIF YCbCr, in internal Cb, Y, Cr order. / 내부 Cb, Y, Cr 순서의 전체 범위 중심화 JFIF YCbCr을 변환한다. */
    static void ycbcr(float[][] planes) {
        // 화소마다 중심화된 YCbCr 값을 RGB로 바꾼다.
        for (int index = 0; index < planes[0].length; index++) {
            float luma = planes[1][index] + 128f / 255f;
            float cb = planes[0][index];
            float cr = planes[2][index];
            planes[0][index] = luma + 1.402f * cr;
            planes[1][index] = luma - (0.114f * 1.772f / 0.587f) * cb - (0.299f * 1.402f / 0.587f) * cr;
            planes[2][index] = luma + 1.772f * cb;
        }
    }

    /** Computes the cube of a signed transfer value. / 부호가 있는 전달 값의 세제곱을 구한다. */
    private static double cube(double value) {
        return value * value * value;
    }

    /** Encodes extended linear sRGB without clipping out-of-gamut values before blending. / 합성 전에 색역 밖의 값을 제한하지 않고 확장 선형 sRGB를 부호화한다. */
    private static double encode(double linear) {
        double magnitude = Math.abs(linear);
        double value = magnitude <= 0.0031308 ? 12.92 * magnitude : 1.055 * Math.pow(magnitude, 1.0 / 2.4) - 0.055;
        return Math.copySign(value, linear);
    }
}
