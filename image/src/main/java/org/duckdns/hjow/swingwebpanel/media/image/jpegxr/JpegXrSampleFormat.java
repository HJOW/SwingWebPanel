package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;

/** Converts reconstructed JPEG XR samples into the browser's eight-bit channels (T.832 §9.10).
 * T.832 9.10절에 따라 복원한 JPEG XR 표본을 브라우저의 8비트 채널로 바꾼다. */
final class JpegXrSampleFormat {
    /** Output bit depth from the image header. / 영상 헤더의 출력 비트 깊이 번호. */
    private final int depth;
    /** Number of bits restored after inverse sample scaling. / 표본 역배율 적용 후 복원하는 비트 수. */
    private final int shift;
    /** True if the coefficient plane uses scaled arithmetic. / 계수 평면의 크기 조정 연산 사용 여부. */
    private final boolean scaled;
    /** Number of mantissa bits before 32-bit float conversion. / 32비트 부동소수점 변환 전의 가수 비트 수. */
    private final int mantissa;
    /** Exponent bias of the coded 32-bit float values. / 부호화 32비트 부동소수점의 지수 바이어스. */
    private final int exponentBias;

    /** Creates a formatter for the output of one color or alpha plane.
     * 한 색 또는 알파 평면의 출력을 위한 변환기를 만든다.
     * @param depth output depth number / 출력 비트 깊이 번호
     * @param plane coefficient plane settings / 계수 평면 설정 */
    JpegXrSampleFormat(int depth, JpegXrPlaneHeader plane) {
        this.depth = depth;
        shift = Math.min(depth == 6 ? 32 : 16, plane.outputShift);
        scaled = plane.scaled;
        mantissa = plane.mantissaBits;
        exponentBias = plane.exponentBias;
    }

    /** Removes scaled arithmetic, adds unsigned bias, then normalizes to an ARGB channel.
     * 크기 조정 연산을 되돌리고 부호 없는 바이어스를 더한 뒤 ARGB 채널 값으로 바꾼다.
     * @param sample signed reconstructed sample / 복원한 부호 있는 표본
     * @param green whether this is the six-bit channel in packed BGR565 / 포장 BGR565의 6비트 녹색 채널인지 여부
     * @return display channel from zero through 255 / 0부터 255까지의 표시 채널 */
    int display(long sample, boolean green) {
        if (depth == 2) {
            return unsigned16(sample) >>> 8;
        }
        // 흑백에는 정수 역배율의 반올림에 4를 쓰고 나머지 여기서 처리하는 깊이는 3을 쓴다.
        long value = scaled ? (sample + (depth == 0 || depth == 15 ? 4 : 3)) >> 3 : sample;
        switch (depth) {
            case 0:
            case 15:
                return value > 0 ? 255 : 0;
            case 8:
                return normalize(value + 16, 31);
            case 9:
                return normalize(value + 512, 1023);
            case 10:
                return green ? normalize(value + 32, 63) : normalize((value + 32) >> 1, 31);
            default:
                return clip(value + 128, 255);
        }
    }

    /** Normalizes a device channel without converting it to an eight-bit display value.
     * 장치 채널을 8비트 표시값으로 바꾸기 전의 정규화 값을 반환한다.
     * @param sample reconstructed sample / 복원한 표본
     * @param green whether this is the green channel of RGB565 / RGB565의 녹색 채널인지 여부
     * @return original normalized device channel / 정규화한 원래 장치 채널 값 */
    double normalized(long sample, boolean green) {
        if (linearOutput()) {
            return linear(sample);
        }
        if (depth == 2) {
            return unsigned16(sample) / 65535.0;
        }
        long value = scaled ? (sample + 3) >> 3 : sample;
        switch (depth) {
            case 8:
                return clip(value + 16, 31) / 31.0;
            case 9:
                return clip(value + 512, 1023) / 1023.0;
            case 10:
                return green ? clip(value + 32, 63) / 63.0 : clip((value + 32) >> 1, 31) / 31.0;
            default:
                return display(sample, green) / 255.0;
        }
    }

    /** Checks whether the stored output is interpreted as linear color or opacity.
     * 저장한 출력이 선형 색 또는 불투명도로 해석되는지 확인한다.
     * @return true for fixed-point and floating-point formats / 고정 또는 부동소수점 형식이면 true */
    boolean linearOutput() {
        return depth == 3 || depth == 4 || depth == 6 || depth == 7;
    }

    /** Encodes a linear color sample as an eight-bit sRGB channel. / 선형 색 표본을 8비트 sRGB 채널로 바꾼다.
     * @param sample signed reconstructed sample / 부호 있는 복원 표본
     * @param divisor premultiplied opacity or one for straight color / 사전 곱셈을 제거할 불투명도. 원래 색이면 1.
     * @return display channel from zero through 255 / 0부터 255까지의 표시 채널 */
    int displayLinear(long sample, double divisor) {
        return divisor > 0 ? ColorProfile.encodeLinearSrgb((float) (linear(sample) / divisor)) : 0;
    }

    /** Converts T.832 table 193's RGBE shared-exponent sample into an opaque ARGB pixel.
     * T.832 표 193의 공유 지수 RGBE 표본을 불투명한 ARGB 화소로 바꾼다.
     * @param red reconstructed red / 복원한 적색
     * @param green reconstructed green / 복원한 녹색
     * @param blue reconstructed blue / 복원한 청색
     * @return opaque sRGB pixel / 불투명한 sRGB 화소 */
    int rgbe(long red, long green, long blue) {
        // RGBE에는 정수 RGB의 128 바이어스를 더하지 않고 역배율만 적용한다.
        if (scaled) {
            red = (red + 3) >> 3;
            green = (green + 3) >> 3;
            blue = (blue + 3) >> 3;
        }
        long peak = Math.max(red, Math.max(green, blue));
        if (peak <= 0) {
            return 0xFF000000;
        }
        long exponent = Math.max(1, peak >>> 7);
        int r = rgbeChannel(red, exponent);
        int g = rgbeChannel(green, exponent);
        int b = rgbeChannel(blue, exponent);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Aligns one RGBE mantissa and evaluates the linear sample before display conversion.
     * RGBE 가수 하나를 정렬하고 표시 변환 전에 선형 표본을 구한다.
     * @param sample reconstructed signed sample / 복원한 부호 있는 값
     * @param sharedExponent exponent shared by the three channels / 세 채널의 공유 지수
     * @return sRGB display channel / sRGB 표시 채널 */
    private static int rgbeChannel(long sample, long sharedExponent) {
        if (sample <= 0) {
            return 0;
        }
        long exponent = Math.max(1, sample >>> 7);
        long fraction = exponent > 1 ? (sample & 127) + 128 : sample;
        // 작은 채널들의 가수를 공유 지수에 맞춰 오른쪽으로 옮긴다.
        fraction >>>= (int) Math.min(8, sharedExponent - exponent);
        return ColorProfile.encodeLinearSrgb(Math.scalb((float) fraction, (int) Math.min(255, sharedExponent) - 136));
    }

    /** Returns the fixed-point or floating-point sample before display normalization.
     * 표시용 정규화 전의 고정 또는 부동소수점 표본을 반환한다.
     * @param sample signed reconstructed coefficient / 부호 있는 복원 표본
     * @return linear value before clipping / 범위를 제한하기 전의 선형 값 */
    double linear(long sample) {
        long value = scaled ? (sample + 3) >> 3 : sample;
        switch (depth) {
            case 3:
                return Math.scalb((double) Math.max(-32768, Math.min(32767, value << shift)), -13);
            case 4:
                return half(value);
            case 6:
                return Math.scalb((double) value, shift - 24);
            default:
                long magnitude = Math.abs(value);
                long exponent = magnitude >>> mantissa;
                long fraction = magnitude & ((1L << mantissa) - 1);
                // 정규수의 선행 1은 생략되어 있고 지수 0은 비정규수다.
                if (exponent != 0) {
                    fraction |= 1L << mantissa;
                }
                int adjusted = (int) Math.min(1024L, Math.max(1L, exponent) - exponentBias - mantissa);
                return Math.scalb(value < 0 ? -fraction : (double) fraction, adjusted);
        }
    }

    /** Converts a normalized alpha value without applying a color transfer function.
     * 색 전달 함수는 적용하지 않고 정규화한 알파 값을 변환한다.
     * @param value linear opacity / 선형 불투명도
     * @return clipped eight-bit opacity / 범위를 제한한 8비트 불투명도 */
    static int linearOpacity(double value) {
        return !(value > 0) ? 0 : value >= 1 ? 255 : (int) (value * 255 + 0.5);
    }

    /** Decodes the sign-magnitude representation of an IEEE half-precision sample.
     * 부호와 크기로 표현한 IEEE 절반 정밀도 표본을 복호한다.
     * @param value signed magnitude of the raw half-float bits / 부호를 분리해 저장한 절반 정밀도 비트의 크기
     * @return floating-point sample / 부동소수점 표본 */
    private static double half(long value) {
        int bits = (int) Math.min(32767L, Math.abs(value));
        int exponent = bits >>> 10;
        int fraction = bits & 1023;
        if (exponent == 31) {
            return fraction == 0 ? (value < 0 ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY) : Double.NaN;
        }
        // 정규수에는 가수의 선행 1을 채우고 최소 지수에서 비정규수를 처리한다.
        int mantissaValue = fraction + (exponent == 0 ? 0 : 1024);
        return Math.scalb(value < 0 ? -mantissaValue : (double) mantissaValue, Math.max(1, exponent) - 25);
    }

    /** Restores and packs four CMYK samples into unsigned sixteen-bit channels.
     * CMYK 표본 네 개를 복원해 부호 없는 16비트 채널로 묶는다.
     * @param y first YUVK plane sample / 첫 YUVK 평면 표본
     * @param u second YUVK plane sample / 두 번째 YUVK 평면 표본
     * @param v third YUVK plane sample / 세 번째 YUVK 평면 표본
     * @param k fourth YUVK plane sample / 네 번째 YUVK 평면 표본
     * @param direct whether to use the CMYKDIRECT output mapping / CMYKDIRECT 출력 배열인지 여부
     * @return four unsigned samples packed as CMYK from the most significant end / 상위 비트부터 CMYK 순서로 담은 부호 없는 표본 네 개 */
    long cmyk(long y, long u, long v, long k, boolean direct) {
        int cyan;
        int magenta;
        int yellow;
        int black;
        int midpoint = (depth == 2 ? 32768 : 128) >>> shift;
        // 직접 색은 성분을 재배열하고, 일반 CMYK에는 정수 역색변환과 채널별 바이어스가 필요하다.
        if (direct) {
            cyan = ink(u, midpoint);
            magenta = ink(v, midpoint);
            yellow = ink(k, midpoint);
            black = ink(y, midpoint);
        } else {
            long rawBlack = k + (y >> 1);
            long rawMagenta = rawBlack - y - (u >> 1);
            long rawCyan = u + rawMagenta + (v >> 1);
            int bias = midpoint >> 1;
            cyan = ink(rawCyan, bias);
            magenta = ink(rawMagenta, bias);
            yellow = ink(rawCyan - v, bias);
            black = ink(rawBlack, -bias);
        }
        return packInk(cyan, magenta, yellow, black);
    }

    /** Restores native CMYK channels already stored in ink order. / 잉크 순서로 이미 저장한 CMYK 채널을 복원한다.
     * @param cyan reconstructed cyan sample / 복원한 시안 표본
     * @param magenta reconstructed magenta sample / 복원한 마젠타 표본
     * @param yellow reconstructed yellow sample / 복원한 노랑 표본
     * @param black reconstructed black sample / 복원한 검정 표본
     * @return four unsigned 16-bit ink values in high-to-low order / 상위 비트부터 나열한 부호 없는 16비트 잉크 값 네 개 */
    long inkChannels(long cyan, long magenta, long yellow, long black) {
        int midpoint = (depth == 2 ? 32768 : 128) >>> shift;
        return packInk(ink(cyan, midpoint), ink(magenta, midpoint), ink(yellow, midpoint), ink(black, midpoint));
    }

    /** Packs four ink channels into a single word. / 잉크 채널 네 개를 한 워드에 담는다.
     * @param cyan unsigned cyan / 부호 없는 시안
     * @param magenta unsigned magenta / 부호 없는 마젠타
     * @param yellow unsigned yellow / 부호 없는 노랑
     * @param black unsigned black / 부호 없는 검정
     * @return packed ink channels / 포장한 잉크 채널 */
    private static long packInk(int cyan, int magenta, int yellow, int black) {
        return (long) cyan << 48 | (long) magenta << 32 | (long) yellow << 16 | black;
    }

    /** Applies the CMYK channel bias and normalizes the restored sample to sixteen bits.
     * CMYK 채널 바이어스를 적용하고 복원한 표본을 16비트로 맞춘다.
     * @param value reconstructed CMYK sample / 복원한 CMYK 표본
     * @param bias channel bias in the coded range / 부호화 범위에서의 채널 바이어스
     * @return unsigned sixteen-bit ink sample / 부호 없는 16비트 잉크 표본 */
    private int ink(long value, int bias) {
        long sample = (scaled ? (value + (depth == 2 ? 4 : 3)) >> 3 : value) + bias;
        return depth == 2 ? clip(sample << shift, 65535) : clip(sample, 255) * 257;
    }

    /** Preserves the original unsigned sixteen-bit precision for opacity calculations.
     * 알파 연산 동안 부호 없는 원래 16비트 정밀도를 유지한다.
     * @param sample signed reconstructed BD16 sample / 복원한 부호 있는 BD16 표본
     * @return clipped native sixteen-bit value / 범위를 제한한 원래 16비트 값 */
    int unsigned16(long sample) {
        long value = scaled ? (sample + 4) >> 3 : sample;
        return clip((value + (32768 >>> shift)) << shift, 65535);
    }

    /** Restores a native unsigned or fixed-point YCC sample before display scaling.
     * 표시 배율 적용 전에 부호 없는 YCC 표본 또는 고정 소수점 YCC 표본을 복원한다.
     * @param sample reconstructed sample / 복원한 표본
     * @return native signed or unsigned YCC value / 원래 부호 표현의 YCC 값 */
    int ycc(long sample) {
        if (depth == 2) {
            return unsigned16(sample);
        }
        long value = scaled ? (sample + 3) >> 3 : sample;
        if (depth == 3) {
            return (int) Math.max(-32768, Math.min(32767, value << shift));
        }
        return depth == 9 ? clip(value + 512, 1023) : clip(value + 128, 255);
    }

    /** Maps an unsigned packed-channel range to the display range. / 포장 채널의 부호 없는 범위를 표시 범위에 대응시킨다.
     * @param value channel sample including bias / 바이어스를 더한 채널 표본
     * @param max maximum representable value / 채널로 나타낼 수 있는 최대 값
     * @return normalized eight-bit channel / 표시 범위에 맞춘 8비트 채널 */
    private static int normalize(long value, int max) {
        return (clip(value, max) * 255 + max / 2) / max;
    }

    /** Clips a reconstructed value to an unsigned output range. / 복원 값을 부호 없는 출력 범위로 제한한다.
     * @param value sample to clip / 범위를 제한할 표본
     * @param max upper bound / 최댓값
     * @return clipped sample / 범위를 제한한 표본 */
    private static int clip(long value, int max) {
        return (int) Math.min(max, Math.max(0, value));
    }
}
