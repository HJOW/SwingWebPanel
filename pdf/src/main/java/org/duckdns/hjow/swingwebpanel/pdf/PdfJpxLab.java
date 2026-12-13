package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;

/** Converts JPEG 2000 CIELab values using the specified encoding and illuminant. / 지정한 부호화와 조명체로 JPEG 2000 CIELab 값을 변환한다. */
final class PdfJpxLab extends PdfColorSpace {
    /** T.42 reference D50 white point. / T.42의 기준 D50 백색점. */
    private static final double[] D50 = { 0.96422, 1, 0.82521 };
    /** Second radiation constant in nanometer kelvins. / 나노미터 켈빈 단위의 제2 복사 상수. */
    private static final double RADIATION = 1.438776877E7;

    /** Physical Lab value spans encoded by the three component channels. / 세 성분 채널로 부호화한 Lab 값의 실제 범위. */
    private final double[] spans;
    /** Offset of each zero in unit-normalized sample coordinates. / 단위 구간 샘플 좌표에서 각 영점 오프셋. */
    private final double[] zeros;
    /** Source illuminant normalized to Y of one. / Y를 1로 정규화한 원본 조명체. */
    private final double[] white;
    /** Bradford-adapted transform to display primaries. / 표시 원색으로 갈 때 Bradford 적응하는 변환. */
    private final ColorProfile.XyzTransform display;

    /** Stores one decoded Lab encoding and its reference white. / 해석한 Lab 부호화와 기준 백색점을 저장한다.
     * @param spans range of each Lab component / 각 Lab 성분 범위
     * @param zeros zero locations in unit-range coordinates / 단위 구간 좌표의 영점 위치
     * @param white illuminant XYZ values / 조명체 XYZ 값
     * @param display XYZ to sRGB transform adapted to that illuminant / 해당 조명체에 적응한 XYZ에서 sRGB로의 변환
     */
    private PdfJpxLab(double[] spans, double[] zeros, double[] white, ColorProfile.XyzTransform display) {
        super(3);
        this.spans = spans;
        this.zeros = zeros;
        this.white = white;
        this.display = display;
    }

    /** Parses the optional range, offset and illuminant values of JPX CIELab. / JPX CIELab의 선택 범위·오프셋·조명체 값을 해석한다.
     * @param parameters explicit EP values or an empty range for T.42 defaults / 명시 EP 값 또는 T.42 기본값이면 빈 구간
     * @param channels color channels in lightness, a-star, b-star order / 명도·a*·b* 순서의 색 채널
     * @return conversion or null for unsupported parameter fields / 변환 또는 지원하지 않는 매개변수 필드이면 null
     * @throws PdfException if a declared value cannot be read / 선언한 값을 읽을 수 없을 때
     */
    static PdfJpxLab read(PdfJpxCursor parameters, PdfJpxChannels.Channel[] channels) throws PdfException {
        double[] spans = { 100, 170, 200 };
        int bBits = channels[2].precision;
        double[] offsets = { 0, Math.scalb(1.0, channels[1].precision - 1),
                Math.scalb(1.0, bBits - 2) + Math.scalb(1.0, bBits - 3) };
        double[] white = D50;
        if (parameters.remaining() != 0) {
            if (parameters.remaining() != 28) {
                return null;
            }
            // 각 성분의 범위 다음에 해당 성분의 디지털 영점 위치가 온다.
            for (int c = 0; c < 3; c++) {
                spans[c] = parameters.u32();
                offsets[c] = parameters.u32();
            }
            white = illuminant((int) parameters.u32());
        }
        ColorProfile.XyzTransform display = ColorProfile.fromXyz(white);
        if (display == null) {
            return null;
        }
        // 각 채널의 원래 표현 범위로 디지털 영점을 정규화한다.
        for (int c = 0; c < offsets.length; c++) {
            offsets[c] /= channels[c].maximum - channels[c].minimum;
        }
        return new PdfJpxLab(spans, offsets, white, display);
    }

    /** Converts the encoded samples to CIELab, then to display sRGB. / 부호화 샘플을 CIELab으로 변환하고 표시 sRGB로 바꾼다.
     * @param values normalized native Lab channel values / 정규화한 원래 Lab 채널 값
     * @return opaque display sRGB color / 불투명 표시 sRGB 색
     */
    Color rgb(double[] values) {
        double lightness = ((component(values, 0) - zeros[0]) * spans[0] + 16) / 116;
        double a = (component(values, 1) - zeros[1]) * spans[1];
        double b = (component(values, 2) - zeros[2]) * spans[2];
        return new Color(display.convert(white[0] * PdfCalibratedColor.labFactor(lightness + a / 500),
                PdfCalibratedColor.labFactor(lightness), white[2] * PdfCalibratedColor.labFactor(lightness - b / 200)));
    }

    /** Looks up an illuminant code from T.801 or computes its Planckian white. / T.801 조명체 부호를 찾거나 플랑크 백색점을 계산한다.
     * @param code four-byte illuminant declaration / 네 바이트 조명체 선언
     * @return relative white XYZ or null for an unrecognized illuminant / 상대 백색 XYZ 또는 모르는 조명체이면 null
     */
    private static double[] illuminant(int code) {
        switch (code) {
            case 0x00443530: return D50;
            case 0x00443635: return new double[] { 0.95047, 1, 1.08883 };
            case 0x00443735: return white(0.29902, 0.31485);
            case 0x00005341: return white(0.44757, 0.40745);
            case 0x00005343: return white(0.31006, 0.31616);
            case 0x00004632: return white(0.37208, 0.37529);
            case 0x00004637: return white(0.31292, 0.32933);
            case 0x00463131: return white(0.38052, 0.37713);
            default:
                int temperature = code & 65535;
                return code >>> 16 == 0x4354 && temperature != 0 ? blackBody(temperature) : null;
        }
    }

    /** Converts CIE chromaticities to XYZ with relative luminance one. / CIE 색도를 상대 휘도 1의 XYZ로 바꾼다.
     * @param x first chromaticity coordinate / 첫 색도 좌표
     * @param y second chromaticity coordinate / 두 번째 색도 좌표
     * @return normalized white point / 정규화한 백색점
     */
    private static double[] white(double x, double y) {
        return new double[] { x / y, 1, (1 - x - y) / y };
    }

    /** Integrates a Planck spectrum against the CIE 1931 analytic observer fit. / 플랑크 스펙트럼과 CIE 1931 관측자의 근사 함수를 적분한다.
     * @param temperature positive black body temperature in kelvins / 켈빈 단위의 양의 흑체 온도
     * @return relative XYZ white point / 상대 XYZ 백색점
     */
    private static double[] blackBody(int temperature) {
        double x = 0;
        double y = 0;
        double z = 0;
        double red = RADIATION / (830.0 * temperature);
        // 스펙트럼을 끝 파장에 상대화해 매우 낮은 온도의 지수 범위를 제한한다.
        for (int wavelength = 360; wavelength <= 830; wavelength++) {
            double exponent = RADIATION / (wavelength * (double) temperature);
            double power = Math.exp(red - exponent) * Math.pow(560.0 / wavelength, 5) / -Math.expm1(-exponent);
            x += power * (0.362 * lobe(wavelength, 442.0, 0.0624, 0.0374) + 1.056 * lobe(wavelength, 599.8, 0.0264, 0.0323)
                    - 0.065 * lobe(wavelength, 501.1, 0.0490, 0.0382));
            y += power * (0.821 * lobe(wavelength, 568.8, 0.0213, 0.0247) + 0.286 * lobe(wavelength, 530.9, 0.0613, 0.0322));
            z += power * (1.217 * lobe(wavelength, 437.0, 0.0845, 0.0278) + 0.681 * lobe(wavelength, 459.0, 0.0385, 0.0725));
        }
        return new double[] { x / y, 1, z / y };
    }

    /** Evaluates one asymmetric Gaussian lobe from the 1931 observer approximation. / 1931 관측자 근사의 비대칭 가우스 함수 하나를 계산한다.
     * @param wavelength input wavelength in nanometers / 나노미터로 표현한 입력 파장
     * @param center center of the lobe / 함수의 중심
     * @param left inverse spread to the left / 왼쪽에서 폭의 역수
     * @param right inverse spread to the right / 오른쪽에서 폭의 역수
     * @return lobe value / 함수 값
     */
    private static double lobe(int wavelength, double center, double left, double right) {
        double distance = (wavelength - center) * (wavelength < center ? left : right);
        return Math.exp(-0.5 * distance * distance);
    }
}
