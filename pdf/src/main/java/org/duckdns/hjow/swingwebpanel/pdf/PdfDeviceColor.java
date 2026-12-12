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

    /** Clamps a component or opacity to its PDF unit interval. / 색 성분 또는 불투명도를 PDF 단위 구간에 맞춘다.
     * @param value component or opacity / 색 성분 또는 불투명도
     * @return value in the range zero to one / 0부터 1까지의 값
     */
    static float unit(double value) {
        return (float) Math.max(0, Math.min(1, value));
    }
}
