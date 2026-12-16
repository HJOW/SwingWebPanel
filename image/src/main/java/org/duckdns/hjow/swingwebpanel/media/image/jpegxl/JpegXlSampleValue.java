package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

/**
 * Converts stored JPEG XL integer and binary floating-point samples to nominal channel values.
 * <p>
 * 저장된 JPEG XL 정수·이진 부동 소수점 표본을 채널의 명목 값으로 바꾼다.
 */
final class JpegXlSampleValue {

    /** Prevents construction of this numeric helper. / 수치 도우미의 인스턴스 생성을 막는다. */
    private JpegXlSampleValue() {
    }

    /** Reads a sample without clamping so blending sees values outside the display range. / 범위를 제한하지 않고 표본을 읽어 합성에 표시 범위 밖의 값도 사용한다. */
    static float value(int sample, JpegXlSampleFormat.Depth depth) {
        if (depth.exponent == 0) {
            return (float) (sample / ((1L << depth.bits) - 1.0));
        }
        if (depth.bits == 32 && depth.exponent == 8) {
            return Float.intBitsToFloat(sample);
        }
        int fractions = depth.bits - depth.exponent - 1;
        int sign = sample & (1 << (depth.bits - 1));
        int encoded = sample & ((1 << (depth.bits - 1)) - 1);
        int exponent = encoded >>> fractions;
        int mantissa = encoded & ((1 << fractions) - 1);
        int bias = (1 << (depth.exponent - 1)) - 1;
        if (depth.exponent == 8) {
            int bits = (sign == 0 ? 0 : 0x80000000) | (exponent << 23) | (mantissa << (23 - fractions));
            return Float.intBitsToFloat(bits);
        }
        // 저정밀 부동 소수점의 비정규 값에는 암시적인 선행 1이 없다.
        double magnitude = exponent == 0 ? Math.scalb((double) mantissa, 1 - bias - fractions)
                : Math.scalb((double) ((1 << fractions) + mantissa), exponent - bias - fractions);
        return (float) (sign == 0 ? magnitude : -magnitude);
    }
}
