package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

/** Transfer functions for JPEG XR constant-luminance and intensity matrices (T.832 Annex A).
 * JPEG XR 상수 휘도 및 강도 기반 행렬용 전달 함수(T.832 부속서 A). */
final class JpegXrYccTransfer {
    /** First exponent of the ST 2084 PQ transfer function. / ST 2084 PQ 전달 함수의 첫 지수. */
    private static final double PQ_M1 = 2610.0 / 16384;
    /** Second exponent of the ST 2084 PQ transfer function. / ST 2084 PQ 전달 함수의 둘째 지수. */
    private static final double PQ_M2 = 2523.0 / 32;
    /** First constant of the ST 2084 PQ transfer function. / ST 2084 PQ 전달 함수의 첫 상수. */
    private static final double PQ_C1 = 3424.0 / 4096;
    /** Second constant of the ST 2084 PQ transfer function. / ST 2084 PQ 전달 함수의 둘째 상수. */
    private static final double PQ_C2 = 2413.0 / 128;
    /** Third constant of the ST 2084 PQ transfer function. / ST 2084 PQ 전달 함수의 셋째 상수. */
    private static final double PQ_C3 = 2392.0 / 128;
    /** HLG OETF logarithmic scale (BT.2100). / HLG OETF의 로그 배율(BT.2100). */
    private static final double HLG_A = 0.17883277;
    /** HLG OETF logarithmic offset (BT.2100). / HLG OETF의 로그 오프셋(BT.2100). */
    private static final double HLG_B = 1 - 4 * HLG_A;
    /** HLG OETF signal offset (BT.2100). / HLG OETF의 신호 오프셋(BT.2100). */
    private static final double HLG_C = 0.5 - HLG_A * Math.log(4 * HLG_A);
    /** Code of the transfer curve defined by T.832 Table A.9. / T.832 표 A.9의 전달 곡선 코드. */
    private final int code;
    /** Power curve scale of the ordinary piecewise transfer. / 일반 구간별 전달 함수의 거듭제곱 배율. */
    private final double scale;
    /** Joining point of the linear and power curve segments. / 선형 구간과 거듭제곱 구간의 연결점. */
    private final double cutoff;
    /** Slope of the linear segment. / 선형 구간의 기울기. */
    private final double slope;
    /** Exponent of the regular power segment. / 일반 거듭제곱 구간의 지수. */
    private final double power;

    /** Selects an Annex A transfer curve. / 부속서 A의 전달 곡선을 고른다.
     * @param code numeric transfer characteristics / 숫자로 나타낸 전달 특성 */
    JpegXrYccTransfer(int code) {
        this.code = code;
        scale = code == 13 ? 1.055 : code == 7 ? 1.111572195921731 : 1.099296826809442;
        cutoff = code == 13 ? 0.0031308 : code == 7 ? 0.022821585529446 : 0.018053968510807;
        slope = code == 13 ? 12.92 : code == 7 ? 4 : 4.5;
        power = code == 13 ? 1 / 2.4 : 0.45;
    }

    /** Encodes a positive unit-range linear value for matrix coefficients.
     * 행렬 계수를 구하는 데 쓰는 0~1 사이 선형 값을 부호화한다.
     * @param value linear fraction / 선형 비율
     * @return encoded fraction / 부호화한 비율 */
    double encode(double value) {
        switch (code) {
            case 4:
                return Math.pow(value, 1 / 2.2);
            case 5:
                return Math.pow(value, 1 / 2.8);
            case 8:
                return value;
            case 16:
                double p = Math.pow(value, PQ_M1);
                return Math.pow((PQ_C1 + PQ_C2 * p) / (1 + PQ_C3 * p), PQ_M2);
            case 18:
                return value <= 1.0 / 12 ? Math.sqrt(3 * value) : HLG_A * Math.log(12 * value - HLG_B) + HLG_C;
            default:
                return value < cutoff ? slope * value : scale * Math.pow(value, power) - (scale - 1);
        }
    }

    /** Encodes linear reference light in the device range for an embedded ICC lookup.
     * 내장 ICC 조회에 쓸 수 있도록 선형 기준 광을 장치 범위로 부호화한다.
     * @param light linear reference light / 선형 기준 광
     * @return encoded device value / 부호화한 장치 값 */
    double encodeDisplay(double light) {
        double deviceLight = code == 16 ? light * 203 / 10000 : light;
        return encode(Math.max(0, Math.min(1, deviceLight)));
    }

    /** Decodes a signal to linear reference light, using 203 cd/m² as PQ's display reference white.
     * 신호를 선형 기준 광으로 바꾼다. PQ의 표시 기준 백색은 203 cd/m²이다.
     * @param value encoded signal / 부호화한 신호
     * @return linear reference light / 선형 기준 광 */
    double decode(double value) {
        // xvYCC와 BT.1361은 음수 신호 구간도 정의한다.
        if (value < 0 && (code == 11 || code == 12)) {
            double factor = code == 12 ? 4 : 1;
            return -decode(-value * factor) / factor;
        }
        double v = Math.max(0, Math.min(code == 11 || code == 12 ? Double.MAX_VALUE : 1, value));
        switch (code) {
            case 4:
                return Math.pow(v, 2.2);
            case 5:
                return Math.pow(v, 2.8);
            case 8:
                return v;
            case 16:
                double p = Math.pow(v, 1 / PQ_M2);
                double linear = Math.pow(Math.max(0, p - PQ_C1) / (PQ_C2 - PQ_C3 * p), 1 / PQ_M1);
                return linear * 10000 / 203;
            case 18:
                return v <= 0.5 ? v * v / 3 : (Math.exp((v - HLG_C) / HLG_A) + HLG_B) / 12;
            default:
                return v < slope * cutoff ? v / slope : Math.pow((v + scale - 1) / scale, 1 / power);
        }
    }
}
