package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the PDF blend functions and straight-alpha output against independent numerical examples. / PDF 혼합 함수와 비사전 곱 알파 출력을 독립 수치 예제로 확인한다. */
public final class PdfBlendModeTest {
    /** Independent separable and nonseparable RGB results in standard mode order. / 표준 모드 순서로 독립 계산한 분리 및 비분리 RGB 결과. */
    private static final double[][] RESULTS = {
        {.85, .15, .4}, {.17, .0975, .36}, {.88, .7025, .94}, {.34, .405, .88},
        {.2, .15, .4}, {.85, .65, .9}, {1, .7647058823529411, 1}, {.0588235294117647, 0, .75},
        {.76, .195, .72}, {.3736, .49075, .882}, {.65, .5, .5}, {.71, .605, .58},
        {1, .3075675675675676, .5548648648648649}, {.2, .65, .9},
        {1, .3075675675675676, .5548648648648649}, {.045, .495, .745}
    };
    /** Cases that distinguish hue from colour even without gamut clipping. / 색역 자르기 없이 색조와 색 모드를 구분하는 사례. */
    private static final double[][] NONSEPARABLE = {
        {.552166666666667, .302166666666667, .468833333333333},
        {.3082, .4282, .4582}, {.4895, .3395, .4395}, {.2605, .4605, .5105}
    };

    /** Creates the blend math tests. / 혼합 수식 시험을 만든다. */
    public PdfBlendModeTest() {
    }

    /** Checks all standard blend modes in RGB and verifies their exact PDF names. / RGB의 모든 표준 혼합과 정확한 PDF 이름을 확인한다. */
    public void testAllStandardModes() {
        PdfBlendMode[] modes = PdfBlendMode.values();
        double[] backdrop = {.2, .65, .9};
        double[] source = {.85, .15, .4};
        double[] result = new double[3];
        Check.equal(16, modes.length, "standard mode count");
        // 각 모드의 세 성분을 독립 계산한 실수 표와 대조한다.
        for (int i = 0; i < modes.length; i++) {
            PdfBlendMode mode = modes[i];
            Check.equal(mode, PdfBlendMode.named(mode.pdfName), "mode name lookup");
            mode.blend(backdrop, source, false, result);
            close(RESULTS[i], result, mode.pdfName);
        }
        Check.equal(PdfBlendMode.NORMAL, PdfBlendMode.named("Compatible"), "legacy blend alias");
        Check.equal(null, PdfBlendMode.named("normal"), "PDF names are case-sensitive");
    }

    /** Checks low and high clipping, hard endpoints, and the upper soft light branch. / 범위 양끝의 클립, 극값 및 소프트 라이트 상단 분기를 확인한다. */
    public void testBlendLimitsAndClipping() {
        double[] values = new double[3];
        PdfBlendMode.COLOR.blend(new double[] {.05, .05, .05}, new double[] {1, 0, 0}, false, values);
        close(new double[] {1.0 / 6, 0, 0}, values, "lower luminosity clipping");
        PdfBlendMode.COLOR_DODGE.blend(new double[] {0, 1, .5}, new double[] {1, 0, .5}, false, values);
        close(new double[] {1, 1, 1}, values, "PDF ColorDodge endpoints");
        PdfBlendMode.COLOR_BURN.blend(new double[] {1, 0, .5}, new double[] {0, 1, .5}, false, values);
        close(new double[] {0, 0, 0}, values, "PDF ColorBurn endpoints");
        PdfBlendMode.SOFT_LIGHT.blend(new double[] {.81, .25, .75}, new double[] {.75, .75, .5}, false, values);
        close(new double[] {.855, .375, .75}, values, "SoftLight square root, cubic limit and unity");
    }

    /** Checks nonseparable complement handling, preserved black ink and single-channel blending. / 비분리 보수 처리, 검정 잉크 보존과 단일 채널 혼합을 확인한다. */
    public void testNonseparableAdditiveAndSubtractiveComponents() {
        double[] rgb = new double[3];
        double[] cmyk = new double[4];
        PdfBlendMode[] modes = {PdfBlendMode.HUE, PdfBlendMode.SATURATION, PdfBlendMode.COLOR, PdfBlendMode.LUMINOSITY};
        // 같은 RGB 성분과 그 CMY 보수를 대조하고 K를 별도로 검증한다.
        for (int i = 0; i < modes.length; i++) {
            PdfBlendMode mode = modes[i];
            mode.blend(new double[] {.25, .45, .5}, new double[] {.5, .35, .45}, false, rgb);
            close(NONSEPARABLE[i], rgb, mode.pdfName + " without clipping");
            mode.blend(new double[] {.75, .55, .5, .15}, new double[] {.5, .65, .55, .6}, true, cmyk);
            close(new double[] {1 - rgb[0], 1 - rgb[1], 1 - rgb[2], i == 3 ? .6 : .15}, cmyk, mode.pdfName + " process inks");
            double[] gray = new double[1];
            mode.blend(new double[] {.25}, new double[] {.75}, false, gray);
            close(new double[] {i == 3 ? .75 : .25}, gray, mode.pdfName + " gray");
        }
        PdfBlendMode.MULTIPLY.blend(new double[] {.25, .5, 0, 1}, new double[] {.5, .125, 0, 0}, true, cmyk);
        close(new double[] {.625, .5625, 0, 1}, cmyk, "separable subtractive blending");
    }

    /** Checks source-over weighting and transparent endpoint behavior. / 소스 우선 가중치와 투명 양끝 동작을 확인한다. */
    public void testStraightAlphaSourceOver() {
        double[] backdrop = {.2, .65, .9};
        double[] source = {.85, .15, .4};
        double[] result = new double[3];
        double alpha = PdfBlendMode.MULTIPLY.composite(backdrop, source, .25, .5, false, result);
        close(new double[] {.584, .2395, .492}, result, "weighted straight RGB");
        Check.isTrue(alpha == .625, "source-over alpha");
        alpha = PdfBlendMode.DARKEN.composite(backdrop, source, 0, .5, false, result);
        close(source, result, "transparent backdrop leaves source RGB");
        Check.isTrue(alpha == .5, "alpha without backdrop");
        alpha = PdfBlendMode.HUE.composite(backdrop, source, .25, 0, false, result);
        close(backdrop, result, "transparent source leaves backdrop RGB");
        Check.isTrue(alpha == .25, "alpha without source");
    }

    /** Compares normalized numeric components within rounding error of the reference values. / 정규화한 수치 성분을 참조 값의 반올림 오차 안에서 대조한다.
     * @param expected independent values / 독립 기대값
     * @param actual observed values / 관찰값
     * @param context assertion description / 확인 내용
     */
    private static void close(double[] expected, double[] actual, String context) {
        Check.equal(expected.length, actual.length, context + " component count");
        // 성분마다 정밀한 부동소수점 허용 오차를 따로 확인한다.
        for (int i = 0; i < actual.length; i++) {
            Check.isTrue(Math.abs(expected[i] - actual[i]) < 1E-13, context + " component " + i + " expected " + expected[i] + " got " + actual[i]);
        }
    }
}
