package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;

/** Inverts the CIECAM97s lightness and chroma axes of JPX CIEJab. / JPX CIEJab의 CIECAM97s 명도와 채도 축을 역변환한다. */
final class PdfJpxJab extends PdfColorSpace {
    /** Bradford mapping from normalized XYZ to sharpened cone responses. / 정규화 XYZ에서 선명화한 원추 반응으로 가는 Bradford 행렬. */
    private static final double[] BRADFORD = { 0.8951, 0.2664, -0.1614, -0.7502, 1.7135, 0.0367, 0.0389, -0.0685, 1.0296 };
    /** Inverse of the Bradford matrix in row order. / 행 순서로 둔 Bradford 역행렬. */
    private static final double[] BRADFORD_INVERSE = {
        0.986992905466712, -0.147054256420990, 0.159962651663731,
        0.432305269723394, 0.518360271536777, 0.049291228212856,
        -0.008528664575177, 0.040042821654085, 0.968486695787550 };
    /** Product of the Hunt-Pointer-Estevez matrix and the Bradford inverse. / Hunt-Pointer-Estevez 행렬과 Bradford 역행렬의 곱. */
    private static final double[] TO_HPE = {
        0.683161725252232, 0.296680776405842, 0.020099182169402,
        0.284373401262426, 0.649080471357696, 0.066517690039751,
        -0.008528664575177, 0.040042821654085, 0.968486695787550 };
    /** Inverse mapping from Hunt-Pointer-Estevez to sharpened responses. / Hunt-Pointer-Estevez에서 선명화한 원추 반응으로의 역행렬. */
    private static final double[] FROM_HPE = {
        1.808638289669427, -0.827882042265034, 0.019325666212711,
        -0.797406688691709, 1.912199814411706, -0.114785151653111,
        0.048896575799589, -0.086351836060842, 1.037454771295495 };
    /** Unique hue angles in degrees with red repeated after one turn. / 한 바퀴 뒤 빨강을 반복한 고유 색상 각도. */
    private static final double[] UNIQUE_HUES = { 20.14, 90, 164.25, 237.53, 380.14 };
    /** Eccentricity factors of the successive unique hues. / 순서대로 놓인 고유 색상의 편심 계수. */
    private static final double[] ECCENTRICITIES = { 0.8, 0.7, 1, 1.2, 0.8 };
    /** D65 reference and average surround with 20 percent sRGB background. / 20% sRGB 배경의 D65 기준 백색점과 평균 주변 조건. */
    private static final Viewing DISPLAY = new Viewing(new double[] { 0.95047, 1, 1.08883 }, 16, 0.20);

    /** Scales for native integer samples in J, a, b order. / J·a·b 순서 원래 정수 샘플의 배율. */
    private final double[] spans;
    /** Unit-normalized sample values corresponding to zero in each coordinate. / 좌표마다 0에 해당하는 단위 구간 샘플 값. */
    private final double[] zero;

    /** Stores the JPX encoding for a CIECAM97s display conversion. / CIECAM97s 표시 변환에 사용하도록 JPX 부호화를 보관한다.
     * @param spans decoded coordinate ranges / 해석한 좌표 범위
     * @param zero zero locations in sample fractions / 샘플 분수의 영점 위치
     */
    private PdfJpxJab(double[] spans, double[] zero) {
        super(3);
        this.spans = spans;
        this.zero = zero;
    }

    /** Reads explicit or default JPX CIEJab quantization. / 명시 또는 기본 JPX CIEJab 양자화를 읽는다.
     * @param parameters EP fields or empty for their defaults / EP 필드 또는 기본값이면 빈 데이터
     * @param channels color channels in J, a, b order / J·a·b 순서의 색 채널
     * @return applicable CIEJab space or null for an unknown parameter structure / 적용할 CIEJab 공간 또는 모르는 매개변수 구조이면 null
     * @throws PdfException when the explicit values cannot be read / 명시 값을 읽을 수 없을 때
     */
    static PdfJpxJab read(PdfJpxCursor parameters, PdfJpxChannels.Channel[] channels) throws PdfException {
        boolean explicit = parameters.remaining() != 0;
        if (explicit && parameters.remaining() != 24) {
            return null;
        }
        double[] spans = { 100, 255, 255 };
        double[] zero = new double[3];
        // 부호 없는 상대색 채널의 기본 영점은 각 채널의 중앙 부호값이다.
        for (int c = 0; c < channels.length; c++) {
            PdfJpxChannels.Channel channel = channels[c];
            long offset = c == 0 || channel.signed ? 0 : 1L << (channel.precision - 1);
            if (explicit) {
                spans[c] = parameters.u32();
                offset = parameters.u32();
            }
            zero[c] = channel.fraction(offset);
        }
        return new PdfJpxJab(spans, zero);
    }

    /** Recovers display color from encoded lightness and chroma axes. / 부호화 명도와 채도 축에서 표시 색을 복원한다.
     * @param values unit-normalized source samples / 단위 구간으로 정규화한 원본 샘플
     * @return opaque display sRGB color / 불투명 표시 sRGB 색
     */
    Color rgb(double[] values) {
        double j = (component(values, 0) - zero[0]) * spans[0];
        double a = (component(values, 1) - zero[1]) * spans[1];
        double b = (component(values, 2) - zero[2]) * spans[2];
        double[] xyz = DISPLAY.inverse(j, a, b);
        return new Color(DISPLAY.transform.convert(xyz[0], xyz[1], xyz[2]));
    }

    /** Accounts for the nonlinear appearance and adaptation work. / 비선형 외관 및 적응 변환의 작업량을 반영한다.
     * @return approximate operation budget per output color / 출력 색마다의 대략적인 연산량
     */
    int work() {
        return 64;
    }

    /** Gets an output of a three-by-three matrix in row order. / 행 순서의 3×3 행렬에서 출력 성분 하나를 계산한다.
     * @param matrix ordered matrix coefficients / 순서대로 둔 행렬 계수
     * @param row row number / 행 번호
     * @param x first vector coordinate / 첫 벡터 좌표
     * @param y second vector coordinate / 두 번째 벡터 좌표
     * @param z third vector coordinate / 세 번째 벡터 좌표
     * @return dot product of the specified row and vector / 지정한 행과 벡터의 내적
     */
    private static double response(double[] matrix, int row, double x, double y, double z) {
        int at = row * 3;
        return matrix[at] * x + matrix[at + 1] * y + matrix[at + 2] * z;
    }

    /** Caches the source-white factors for a CIECAM97s viewing environment. / CIECAM97s 관찰 환경의 원본 백색점 계수를 보관한다. */
    static final class Viewing {
        /** Luminance-dependent adaptation factor. / 휘도에 따른 적응 계수. */
        private final double luminance;
        /** Inverse exponent from lightness to relative achromatic response. / 명도에서 상대 무채색 반응으로의 역지수. */
        private final double lightnessPower;
        /** White achromatic response divided by the background induction factor. / 배경 유도 계수로 나눈 백색 무채색 반응. */
        private final double whiteResponse;
        /** Background correction in the saturation-to-chroma relation. / 포화도에서 채도로 갈 때 사용하는 배경 보정. */
        private final double chromaFactor;
        /** Exponent of normalized lightness in the chroma relation. / 채도 관계식에서 정규화 명도의 지수. */
        private final double chromaPower;
        /** Surround and background weights of the saturation equation. / 포화도 방정식의 주변 및 배경 가중치. */
        private final double saturationWeight;
        /** Inverse adaptation exponents for the nonlinear blue response. / 비선형 파랑 반응의 역적응 지수. */
        private final double bluePower;
        /** Adaptation factors for sharpened red, green and blue responses. / 선명화한 빨강·초록·파랑 반응의 적응 계수. */
        private final double[] adaptation;
        /** Output transform for recovered XYZ in the selected white. / 선택한 백색점에서 복원한 XYZ의 출력 변환. */
        final ColorProfile.XyzTransform transform;

        /** Sets average surround, the relative white and the adapting field. / 평균 주변 조건과 상대 백색점 및 적응 시야를 설정한다.
         * @param white relative white normalized to Y of one / Y를 1로 정규화한 상대 백색점
         * @param adapting luminance in candelas per square meter / 제곱미터당 칸델라 단위의 적응 휘도
         * @param background relative background luminance / 상대 배경 휘도
         */
        Viewing(double[] white, double adapting, double background) {
            double k4 = Math.pow(1 / (5 * adapting + 1), 4);
            luminance = k4 * adapting + 0.1 * (1 - k4) * (1 - k4) * Math.cbrt(5 * adapting);
            double degree = 1 - 1 / (1 + 2 * Math.pow(adapting, 0.25) + adapting * adapting / 300);
            double red = response(BRADFORD, 0, white[0], 1, white[2]);
            double green = response(BRADFORD, 1, white[0], 1, white[2]);
            double blue = response(BRADFORD, 2, white[0], 1, white[2]);
            double exponent = Math.pow(blue, 0.0834);
            double blueResponse = Math.pow(blue, exponent);
            adaptation = new double[] { 1 - degree + degree / red, 1 - degree + degree / green,
                    1 - degree + degree / blueResponse };
            double r = adaptation[0] * red;
            double g = adaptation[1] * green;
            double b = adaptation[2] * blueResponse;
            whiteResponse = 2 * compress(response(TO_HPE, 0, r, g, b)) + compress(response(TO_HPE, 1, r, g, b))
                    + 0.05 * compress(response(TO_HPE, 2, r, g, b)) - 2.05;
            lightnessPower = 1 / (0.69 * (1 + Math.sqrt(background)));
            chromaFactor = 2.44 * (1.64 - Math.pow(0.29, background));
            chromaPower = 0.67 * background;
            saturationWeight = (50000.0 / 13) * 0.725 * Math.pow(background, -0.2);
            bluePower = 1 / exponent;
            transform = ColorProfile.fromXyz(white);
        }

        /** Recovers colorimetry from rectangular lightness, chroma and hue. / 직교 좌표의 명도·채도·색상에서 색도를 복원한다.
         * @param lightness CIECAM97s lightness J / CIECAM97s 명도 J
         * @param chromaA chroma times cosine of hue / 채도에 색상 각도의 코사인을 곱한 값
         * @param chromaB chroma times sine of hue / 채도에 색상 각도의 사인을 곱한 값
         * @return XYZ relative to the viewing white / 관찰 백색점 기준 XYZ
         */
        double[] inverse(double lightness, double chromaA, double chromaB) {
            double j = PdfFunction.clamp(lightness, 0, 100) / 100;
            double achromatic = whiteResponse * Math.pow(j, lightnessPower) + 2.05;
            double chroma = Math.hypot(chromaA, chromaB);
            double a = 0;
            double b = 0;
            if (j > 0 && chroma > 0) {
                double cos = chromaA / chroma;
                double sin = chromaB / chroma;
                double hue = Math.toDegrees(Math.atan2(sin, cos));
                double saturation = Math.pow(chroma / (chromaFactor * Math.pow(j, chromaPower)), 1 / 0.69);
                double denominator = saturationWeight * eccentricity(hue) + saturation * (11 * cos + 108 * sin) / 23;
                double opponent = saturation * achromatic / Math.max(1E-9, denominator);
                a = opponent * cos;
                b = opponent * sin;
            }
            double common = 20 * achromatic / 61;
            // 무채색 및 두 반대색 식을 풀어 압축된 원추 반응을 재구성한다.
            double red = expand(common + (451 * a + 288 * b) / 1403);
            double green = expand(common - (891 * a + 261 * b) / 1403);
            double blue = expand(common - (220 * a + 6300 * b) / 1403);
            double r = response(FROM_HPE, 0, red, green, blue) / adaptation[0];
            double g = response(FROM_HPE, 1, red, green, blue) / adaptation[1];
            double sharpBlue = response(FROM_HPE, 2, red, green, blue) / adaptation[2];
            double bScale = Math.copySign(Math.pow(Math.abs(sharpBlue), bluePower), sharpBlue);
            double solvedBlue = recoverBlue(r, g, bScale);
            return new double[] { response(BRADFORD_INVERSE, 0, r, g, solvedBlue),
                    response(BRADFORD_INVERSE, 1, r, g, solvedBlue),
                    response(BRADFORD_INVERSE, 2, r, g, solvedBlue) };
        }

        /** Interpolates eccentricity between the neighboring unique hues. / 이웃한 고유 색상 사이의 편심 계수를 보간한다.
         * @param hue chroma angle in degrees between minus and plus 180 / −180~180도에 놓인 채도 색상 각도
         * @return interpolated eccentricity used for the saturation response / 포화도 반응에 사용하는 보간 편심 계수
         */
        private static double eccentricity(double hue) {
            double angle = hue < UNIQUE_HUES[0] ? hue + 360 : hue;
            int i = 0;
            // 파랑 다음에는 각도 380.14의 빨강을 사용해 원의 경계를 이어 준다.
            while (i < UNIQUE_HUES.length - 2 && angle >= UNIQUE_HUES[i + 1]) {
                i++;
            }
            double portion = (angle - UNIQUE_HUES[i]) / (UNIQUE_HUES[i + 1] - UNIQUE_HUES[i]);
            return ECCENTRICITIES[i] + portion * (ECCENTRICITIES[i + 1] - ECCENTRICITIES[i]);
        }

        /** Solves the blue cone response jointly with luminance. / 파랑 원추 반응과 휘도를 함께 푼다.
         * @param red sharper red cone response after reversing adaptation / 적응을 역변환한 선명한 빨강 원추 반응
         * @param green sharper green cone response after reversing adaptation / 적응을 역변환한 선명한 초록 원추 반응
         * @param factor blue response before reapplying the luminance factor / 휘도 계수를 적용하기 전 파랑 반응
         * @return blue cone response before Bradford inverse / Bradford 역연산 전 파랑 원추 반응
         */
        private double recoverBlue(double red, double green, double factor) {
            if (factor == 0) {
                return 0;
            }
            double base = response(BRADFORD_INVERSE, 1, red, green, 0);
            double blueWeight = BRADFORD_INVERSE[5] * factor;
            double power = 1 - bluePower;
            double y = base + blueWeight;
            // Y를 구해야 파랑의 밝기 정규화를 되돌릴 수 있어 짧은 Newton 반복을 사용한다.
            for (int iteration = 0; iteration < 8 && Math.abs(y) > 1E-12; iteration++) {
                double scaled = blueWeight * Math.pow(Math.abs(y), power);
                double derivative = 1 - power * scaled / y;
                if (Math.abs(derivative) < 1E-9) {
                    break;
                }
                y -= (y - base - scaled) / derivative;
            }
            return factor * Math.pow(Math.max(1E-12, Math.abs(y)), power);
        }

        /** Compresses a linear response around the CIECAM97s noise term. / CIECAM97s 잡음항 중심으로 선형 반응을 압축한다.
         * @param cone linear cone response / 선형 원추 반응
         * @return compressed response / 압축한 반응
         */
        private double compress(double cone) {
            double power = Math.pow(luminance * Math.abs(cone), 0.73);
            return 1 + Math.copySign(40 * power / (power + 2), cone);
        }

        /** Expands a compressed cone response to linear form. / 압축한 원추 반응을 선형으로 복구한다.
         * @param compressed compressed response / 압축한 반응
         * @return recovered linear cone response / 복구한 선형 원추 반응
         */
        private double expand(double compressed) {
            double centered = compressed - 1;
            double magnitude = Math.min(Math.abs(centered), 39.999999);
            double power = Math.pow(2 * magnitude / (40 - magnitude), 1 / 0.73) / luminance;
            return Math.copySign(power, centered);
        }
    }
}
