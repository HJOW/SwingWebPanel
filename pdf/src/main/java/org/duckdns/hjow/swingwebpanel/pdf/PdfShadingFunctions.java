package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

/** Resolves a single colour function or an ordered array of component functions. / 단일 색 함수 또는 순서가 있는 성분 함수 배열을 해석한다. */
final class PdfShadingFunctions {

    /** Single multi-output function or one function for each colour component. / 다성분 함수 하나 또는 색 성분마다 하나의 함수. */
    private final PdfFunction[] functions;
    /** Whether this definition uses an array of separate functions. / 이 정의가 개별 함수 배열인지 여부. */
    private final boolean separate;
    /** Estimated combined work per evaluated point. / 점 하나를 평가할 총 추정 작업량. */
    final int work;

    /** Stores already verified functions in the colour space's component order. / 검증한 함수를 색 공간의 성분 순서에 맞춰 보관한다.
     * @param functions loaded colour functions / 해석한 색 함수
     * @param separate whether each function produces one component / 개별 함수에서 성분 하나씩 만드는지 여부
     */
    private PdfShadingFunctions(PdfFunction[] functions, boolean separate) {
        this.functions = functions;
        this.separate = separate;
        int cost = 0;
        // 한 화소에서 평가할 함수 전체의 작업량을 합친다.
        for (PdfFunction function : functions) {
            cost += function.work();
        }
        work = cost;
    }

    /** Validates the input dimension, output count and required domain for a shading. / 음영의 입력 차원, 출력 수와 필수 정의역을 검증한다.
     * @param file open PDF / 열린 PDF
     * @param value original Function value / 원래 Function 값
     * @param domain sorted input ranges that all functions must support / 모든 함수가 지원해야 할 정렬한 입력 구간
     * @param components number of colour components / 색 성분 수
     * @return reusable functions / 재사용 가능한 함수
     * @throws IOException on invalid or oversized definitions / 잘못되거나 큰 정의 시
     */
    static PdfShadingFunctions read(PdfFile file, PdfObject value, double[] domain, int components) throws IOException {
        PdfObject resolved = file.resolve(value);
        if (PdfCatalog.missing(resolved)) {
            throw PdfLexer.error("Missing PDF shading Function", 0);
        }
        boolean separate = resolved.type == PdfObject.Type.ARRAY;
        List<PdfObject> definitions = separate ? resolved.items() : Collections.singletonList(value);
        if (separate && definitions.size() != components) {
            throw PdfLexer.error("PDF shading function array does not match colour components", 0);
        }
        PdfFunction[] functions = PdfFunction.readAll(file, definitions);
        // 각 함수가 정의한 입력·출력 차원과 음영의 정의역을 포함하는지 확인한다.
        for (PdfFunction function : functions) {
            if (function.domain.length != domain.length || function.outputCount != (separate ? 1 : components)) {
                throw PdfLexer.error("PDF shading function dimensions do not match", 0);
            }
            // 함수의 각 차원은 음영에서 사용하는 범위 전체를 포함해야 한다.
            for (int i = 0; i < domain.length; i += 2) {
                if (domain[i] < function.domain[i] || domain[i + 1] > function.domain[i + 1]) {
                    throw PdfLexer.error("PDF shading Function does not cover its Domain", 0);
                }
            }
        }
        return new PdfShadingFunctions(functions, separate);
    }

    /** Evaluates source coordinates in the output colour-component order. / 출력 색 성분 순서로 원본 좌표를 평가한다.
     * @param inputs input coordinates / 입력 좌표
     * @param output component result space / 성분 결과 공간
     * @param scratch single scratch component for separate functions / 개별 함수에 사용할 성분 하나의 작업 공간
     * @throws PdfException if function evaluation fails / 함수 평가에 실패했을 때
     */
    void evaluate(double[] inputs, double[] output, double[] scratch) throws PdfException {
        if (separate) {
            // 각 하위 함수의 단일 결과를 같은 색 성분 위치에 복사한다.
            for (int i = 0; i < output.length; i++) {
                evaluate(functions[i], inputs, scratch);
                output[i] = scratch[0];
            }
        } else {
            evaluate(functions[0], inputs, output);
        }
    }

    /** Selects the scalar or multidimensional function entry point. / 단일 또는 다차원 함수 진입점을 선택한다.
     * @param function function to apply / 적용할 함수
     * @param inputs input coordinates / 입력 좌표
     * @param output result values / 결과 값
     * @throws PdfException if the function fails / 함수 평가에 실패했을 때
     */
    private static void evaluate(PdfFunction function, double[] inputs, double[] output) throws PdfException {
        if (inputs.length == 1) {
            function.evaluate(inputs[0], output);
        } else {
            function.evaluate(inputs, output);
        }
    }
}
