package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.util.Arrays;

/** Converts Separation and DeviceN tints into the composite output colour. / Separation과 DeviceN 농도를 합성 출력 색으로 변환한다. */
final class PdfTintColor extends PdfColorSpace {

    /** Alternate space for ordinary tints, or null for the special colourants. / 일반 농도의 대체 공간 또는 특별 색소이면 null. */
    private final PdfColorSpace alternate;
    /** Function from source tints to alternate components. / 원본 농도를 대체 공간 성분으로 바꾸는 함수. */
    private final PdfFunction function;
    /** Whether the special tint applies all output colourants. / 특별 농도가 모든 출력 색소에 적용되는지 여부. */
    private final boolean all;

    /** Creates a tint colour space from the selected conversion. / 선택한 변환으로 농도 색 공간을 만든다.
     * @param components number of source tints / 원본 농도의 수
     * @param alternate display fallback or null for special colourants / 기본 표시 대체 또는 특별 색소이면 null
     * @param function tint transformation or null / 농도 변환 또는 null
     * @param all whether the tint refers to every output colourant / 농도가 모든 출력 색소를 가리키는지 여부
     */
    private PdfTintColor(int components, PdfColorSpace alternate, PdfFunction function, boolean all) {
        super(components);
        this.alternate = alternate;
        this.function = function;
        this.all = all;
    }

    /** Creates a special space that never paints a mark. / 표시를 그리지 않는 특별 색 공간을 만든다.
     * @param components number of None inputs / None 입력의 개수
     * @return nonmarking colour space / 그리지 않는 색 공간
     */
    static PdfTintColor none(int components) {
        return new PdfTintColor(components, null, null, false);
    }

    /** Creates the special Separation space that uses all output colourants. / 모든 출력 색소를 사용하는 특별 Separation 공간을 만든다.
     * @return all-colourant space / 모든 색소를 사용하는 공간
     */
    static PdfTintColor all() {
        return new PdfTintColor(1, null, null, true);
    }

    /** Creates an ordinary tint space with a dimensionally compatible transform. / 차원이 맞는 변환을 사용해 일반 농도 공간을 만든다.
     * @param components number of source tints / 원본 농도의 수
     * @param alternate display fallback colour space / 표시 대체 색 공간
     * @param function tint transformation / 농도 변환 함수
     * @return alternate-based colour space / 대체 공간 기반 색 공간
     * @throws PdfException if transform dimensions do not match / 변환 차원이 맞지 않을 때
     */
    static PdfTintColor converted(int components, PdfColorSpace alternate, PdfFunction function) throws PdfException {
        if (function.domain.length / 2 != components || function.outputCount != alternate.components) {
            throw PdfLexer.error("PDF tint function dimensions do not match the colour space", 0);
        }
        return new PdfTintColor(components, alternate, function, false);
    }

    /** Uses an initial tint of one for every source component. / 각 원본 성분에 초기 농도 1을 사용한다.
     * @return display colour or null if the space does not mark / 표시 색 또는 공간이 그리지 않으면 null
     * @throws PdfException if the initial tints cannot be evaluated / 초기 농도를 평가할 수 없을 때
     */
    Color initial() throws PdfException {
        double[] tints = new double[components];
        Arrays.fill(tints, 1);
        return rgb(tints);
    }

    /** Converts tint components on a composite sRGB target. / 합성 sRGB 대상에 맞게 농도 성분을 변환한다.
     * @param values tint components / 농도 성분
     * @return converted colour or null for None / 변환 색 또는 None이면 null
     * @throws PdfException if the tint transformation fails / 농도 변환에 실패했을 때
     */
    Color rgb(double[] values) throws PdfException {
        if (function == null) {
            if (!all) {
                return null;
            }
            // 합성 RGB 화면에서 모든 색소를 쓰는 표시는 농도에 따라 백색에서 검정까지 변한다.
            float gray = (float) (1 - component(values, 0));
            return new Color(gray, gray, gray);
        }
        double[] output = new double[alternate.components];
        if (components == 1) {
            function.evaluate(component(values, 0), output);
        } else {
            // 대체 함수에는 순서와 None 성분까지 그대로 넘기고 각 농도의 허용 범위만 적용한다.
            function.evaluate(bounded(values), output);
        }
        return alternate.rgb(output);
    }

    /** Accounts for tint evaluation and its alternate conversion when used in a raster. / 이미지에서 농도 평가와 대체 변환의 작업량을 계산한다.
     * @return estimated work units / 추정한 작업 단위
     */
    int work() {
        return function == null ? super.work() : function.work() + alternate.work();
    }
}
