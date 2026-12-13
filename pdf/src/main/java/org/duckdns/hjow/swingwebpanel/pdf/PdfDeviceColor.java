package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;

/** PDF device colour spaces for a Java2D RGB output target. / Java2D RGB 출력 대상에 사용하는 PDF 장치 색 공간. */
final class PdfDeviceColor extends PdfColorSpace {
    /** DeviceGray with one component. / 성분 하나의 DeviceGray. */
    static final PdfDeviceColor GRAY = new PdfDeviceColor(1);
    /** DeviceRGB with three components. / 성분 세 개의 DeviceRGB. */
    static final PdfDeviceColor RGB = new PdfDeviceColor(3);
    /** DeviceCMYK with four components. / 성분 네 개의 DeviceCMYK. */
    static final PdfDeviceColor CMYK = new PdfDeviceColor(4);

    /** Creates a device colour space with its component count. / 성분 수를 지정해 장치 색 공간을 만든다.
     * @param components required component count / 필요한 성분 수
     */
    private PdfDeviceColor(int components) {
        super(components);
    }

    /** Returns the initial black in any device colour space. / 장치 색 공간마다 사용하는 초기 검정을 돌려준다.
     * @return opaque black / 불투명 검정
     */
    Color initial() {
        return Color.BLACK;
    }

    /** Sets DeviceCMYK's black channel when selecting it. / DeviceCMYK를 선택할 때 검정 채널을 지정한다.
     * @return starting process components / 처음 프로세스 성분
     */
    double[] initialComponents() {
        double[] values = super.initialComponents();
        if (this == CMYK) {
            values[3] = 1;
        }
        return values;
    }

    /** Permits every built-in device space for blending. / 모든 내장 장치 공간에 혼합을 허용한다.
     * @return this device space / 이 장치 공간
     */
    PdfColorSpace blendingSpace() {
        return this;
    }

    /** Converts sRGB components into this device process space. / sRGB 성분을 이 장치 프로세스 공간으로 바꾼다.
     * @param source encoded RGB triplet / 부호화한 RGB 세 성분
     * @param target separate process components / 별도의 프로세스 성분
     */
    void fromRgb(double[] source, double[] target) {
        RGB.convert(source, this, target);
    }

    /** Converts this device process space into sRGB components. / 이 장치 프로세스 공간을 sRGB 성분으로 바꾼다.
     * @param source normalized process components / 정규화한 프로세스 성분
     * @param target separate RGB triplet / 별도의 RGB 세 성분
     */
    void toRgb(double[] source, double[] target) {
        convert(source, RGB, target);
    }

    /** Computes the device-space luminosity for a soft mask. / 소프트 마스크용 장치 색 공간의 명도를 계산한다.
     * @param values normalized process values / 정규화한 프로세스 값
     * @return weighted DeviceGray luminosity / 가중한 장치 회색 명도
     */
    double luminosity(double[] values) {
        if (this == GRAY) {
            return values[0];
        }
        double luminance = gray(values[0], values[1], values[2]);
        // PDF 11.5.3에서 예시한 검정량과 CMY 보수의 곱을 마스크 계산에 쓴다.
        return this == CMYK ? (1 - luminance) * (1 - values[3]) : luminance;
    }

    /** Recognizes the standard device name and its inline-image alias. / 표준 장치 이름과 인라인 이미지 약어를 알아낸다.
     * @param name decoded PDF name / 해석한 PDF 이름
     * @return corresponding device space, or null for a resource name / 해당 장치 색 공간 또는 리소스 이름이면 null
     */
    static PdfDeviceColor named(String name) {
        if ("DeviceGray".equals(name) || "G".equals(name)) {
            return GRAY;
        }
        if ("DeviceRGB".equals(name) || "RGB".equals(name)) {
            return RGB;
        }
        if ("DeviceCMYK".equals(name) || "CMYK".equals(name)) {
            return CMYK;
        }
        return null;
    }

    /** Maps clamped device components to the RGB output colour. / 범위를 제한한 장치 색 성분을 RGB 출력 색으로 변환한다.
     * @param values components in colour-space order / 색 공간 순서의 성분 값
     * @return RGB output colour / RGB 출력 색
     */
    Color rgb(double[] values) {
        if (this == GRAY) {
            float gray = unit(values[0]);
            return new Color(gray, gray, gray);
        }
        if (this == RGB) {
            return new Color(unit(values[0]), unit(values[1]), unit(values[2]));
        }
        // ISO 32000-1 §10.3.5의 DeviceCMYK에서 DeviceRGB로 가는 각 성분의 변환이다.
        float black = unit(values[3]);
        return new Color(1 - unit(unit(values[0]) + black), 1 - unit(unit(values[1]) + black), 1 - unit(unit(values[2]) + black));
    }

    /** Converts normalized components between two device process spaces. / 두 장치 프로세스 공간 사이에서 정규화한 성분을 변환한다.
     * @param values bounded source components / 범위 안의 원본 성분
     * @param target destination device space / 대상 장치 공간
     * @param result output component storage, separate from the source / 원본과 구분한 출력 성분 저장소
     */
    void convert(double[] values, PdfDeviceColor target, double[] result) {
        // 같은 공간이나 회색 원본에는 RGB를 거치는 손실이 없다.
        if (this == target) {
            System.arraycopy(values, 0, result, 0, components);
            return;
        }
        if (this == GRAY) {
            result[0] = result[1] = result[2] = values[0];
            if (target == CMYK) {
                result[0] = result[1] = result[2] = 0;
                result[3] = 1 - values[0];
            }
            return;
        }
        // PDF의 CMYK에서 Gray로 가는 공식은 개별 RGB 채널의 절단보다 먼저 가중치를 적용한다.
        if (this == CMYK && target == GRAY) {
            result[0] = 1 - unit(gray(values[0], values[1], values[2]) + values[3]);
            return;
        }
        if (this == CMYK) {
            result[0] = 1 - unit(values[0] + values[3]);
            result[1] = 1 - unit(values[1] + values[3]);
            result[2] = 1 - unit(values[2] + values[3]);
        } else if (target == GRAY) {
            result[0] = gray(values[0], values[1], values[2]);
        } else {
            // 비디오 장치에는 동일한 밝기를 유지하는 최대 검정 생성·밑색 제거를 기본으로 쓴다.
            double black = 1 - Math.max(values[0], Math.max(values[1], values[2]));
            result[0] = 1 - values[0] - black;
            result[1] = 1 - values[1] - black;
            result[2] = 1 - values[2] - black;
            result[3] = black;
        }
    }

    /** Calculates the PDF device gray value of three additive or three subtractive components. / 가산 또는 감산 성분 세 개의 PDF 장치 회색 값을 구한다.
     * @param first red or cyan / 빨강 또는 시안
     * @param second green or magenta / 녹색 또는 마젠타
     * @param third blue or yellow / 파랑 또는 노랑
     * @return weighted gray value / 가중한 회색 값
     */
    private static double gray(double first, double second, double third) {
        return 0.3 * first + 0.59 * second + 0.11 * third;
    }

    /** Clamps a component or opacity to its PDF unit interval. / 색 성분 또는 불투명도를 PDF 단위 구간에 맞춘다.
     * @param value component or opacity / 색 성분 또는 불투명도
     * @return value in the range zero to one / 0부터 1까지의 값
     */
    static float unit(double value) {
        return (float) Math.max(0, Math.min(1, value));
    }
}
