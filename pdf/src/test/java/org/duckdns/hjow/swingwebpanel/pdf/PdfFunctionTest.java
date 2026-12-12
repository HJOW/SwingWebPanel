package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks PDF function ranges, interpolation and bounded function graphs. / PDF 함수의 구간, 보간과 제한된 함수 그래프를 검증한다. */
public final class PdfFunctionTest {

    /** Creates the PDF function tests. / PDF 함수 시험을 만든다. */
    public PdfFunctionTest() {
    }

    /** Checks default and multicomponent type 2 interpolation, input and output clipping. / 유형 2의 기본·다성분 보간과 입력·출력 범위를 확인한다.
     * @throws Exception if function parsing or evaluation fails / 함수 해석 또는 평가에 실패했을 때
     */
    public void testExponentialInterpolationAndClipping() throws Exception {
        PdfFile file = functions("<< /FunctionType 2 /Domain [0 2] /Range [0 .75 0 1 -1 1]"
                + " /C0 [0 .5 1] /C1 [1 1 0] /N 2 >>",
                "<< /FunctionType 2 /Domain [0 1] /N 1 >>",
                "<< /FunctionType 2 /Domain [-2 -.5] /N -1 >>");
        try {
            PdfFunction multi = function(file, 3);
            double[] output = new double[3];
            multi.evaluate(new double[] { 0.5 }, output);
            near(.25, output[0], "first interpolated color component");
            near(.625, output[1], "second interpolated color component");
            near(.75, output[2], "descending interpolation component");
            multi.evaluate(9, output);
            near(.75, output[0], "input and positive range clipping");
            near(1, output[1], "upper range clip");
            near(-1, output[2], "lower range clip");
            multi.evaluate(-2, output);
            near(.5, output[1], "input lower bound");
            value(function(file, 4), .75, .75, "default C0 and C1");
            value(function(file, 5), -2, -.5, "integer negative exponent on a negative interval");
        } finally {
            file.close();
        }
    }

    /** Checks descending Encode, right-side boundaries and zero-length final segments. / 역방향 Encode, 오른쪽 경계와 길이 없는 마지막 구간을 확인한다.
     * @throws Exception if function parsing or evaluation fails / 함수 해석 또는 평가에 실패했을 때
     */
    public void testStitchingBoundariesAndEncode() throws Exception {
        PdfFile file = functions("<< /FunctionType 3 /Domain [-1 1] /Functions [4 0 R 5 0 R 4 0 R]"
                + " /Bounds [0 1] /Encode [1 0 0 1 .5 1] >>",
                "<< /FunctionType 2 /Domain [0 1] /N 1 >>",
                "<< /FunctionType 2 /Domain [0 1] /C0 [.25] /C1 [.75] /N 1 >>",
                "<< /FunctionType 3 /Domain [0 0] /Functions [4 0 R] /Bounds [] /Encode [.3 .7] >>");
        try {
            PdfFunction stitched = function(file, 3);
            value(stitched, -1, 1, "left endpoint and descending Encode");
            value(stitched, -.5, .5, "descending interval interior");
            value(stitched, 0, .25, "boundary selects the right interval");
            value(stitched, -0.0, .25, "signed zero is numerically equal to the boundary");
            value(stitched, .5, .5, "second interval interior");
            value(stitched, 1, .5, "point-sized final interval uses first Encode component");
            value(function(file, 6), 1, .3, "one function can have a degenerate domain");
        } finally {
            file.close();
        }
    }

    /** Rejects malformed domains, mismatched dimensions and circular stitching. / 잘못된 정의역, 다른 차원과 순환 연결을 거부한다.
     * @throws Exception on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    public void testInvalidFunctionGraphs() throws Exception {
        reject("Cyclic PDF function", "<< /FunctionType 3 /Domain [0 1] /Functions [4 0 R] /Bounds [] /Encode [0 1] >>", "3 0 R");
        reject("Domain is invalid", "<< /FunctionType 2 /Domain [-1 1] /N .5 >>");
        reject("Domain is invalid", "<< /FunctionType 2 /Domain [-1 1] /N -1 >>");
        reject("stitching function bounds", "<< /FunctionType 3 /Domain [0 1] /Functions [4 0 R 4 0 R]"
                + " /Bounds [0] /Encode [0 1 0 1] >>", "<< /FunctionType 2 /Domain [0 1] /N 1 >>");
        reject("subfunction dimensions", "<< /FunctionType 3 /Domain [0 1] /Functions [4 0 R 5 0 R]"
                + " /Bounds [.5] /Encode [0 1 0 1] >>", "<< /FunctionType 2 /Domain [0 1] /N 1 >>",
                "<< /FunctionType 2 /Domain [0 1] /N 1 /C0 [0 0] /C1 [1 1] >>");
        reject("Range does not match", "<< /FunctionType 2 /Domain [0 1] /Range [0 1 0 1] /N 1 >>");
    }

    /** Creates indirect functions in a compact PDF. / 간단한 PDF에 간접 함수를 넣는다.
     * @param definitions function object bodies beginning at object three / 3번 객체부터 넣을 함수 객체 본문
     * @return open PDF fixture / 열린 PDF 시험 문서
     * @throws IOException if fixture encoding fails / 시험 문서 인코딩에 실패했을 때
     */
    private static PdfFile functions(String... definitions) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int[] offsets = new int[definitions.length + 2];
        offsets[0] = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        offsets[1] = fixture.object(2, 0, "<< /Type /Pages /Count 0 /Kids [] >>");
        // 함수마다 연속한 간접 객체 번호를 지정한다.
        for (int i = 0; i < definitions.length; i++) {
            offsets[i + 2] = fixture.object(i + 3, 0, definitions[i]);
        }
        return PdfPageContentTest.document(fixture, offsets);
    }

    /** Reads a specific indirect PDF function. / 지정한 간접 PDF 함수를 읽는다.
     * @param file open fixture / 열린 시험 문서
     * @param number function object number / 함수 객체 번호
     * @return ready-to-evaluate function / 평가할 수 있는 함수
     * @throws IOException if function loading fails / 함수 읽기에 실패했을 때
     */
    private static PdfFunction function(PdfFile file, int number) throws IOException {
        return PdfFunction.read(file, new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(number, 0)));
    }

    /** Verifies a scalar value evaluated with the allocation-free input entry point. / 입력 배열 없이 평가한 단일 결과를 확인한다.
     * @param function function to evaluate / 평가할 함수
     * @param input tested input / 시험할 입력
     * @param expected expected output / 기대하는 출력
     * @param description assertion label / 확인 항목 설명
     * @throws PdfException on failed evaluation / 평가에 실패했을 때
     */
    private static void value(PdfFunction function, double input, double expected, String description) throws PdfException {
        double[] output = new double[1];
        function.evaluate(input, output);
        near(expected, output[0], description);
    }

    /** Compares two function values with a double-precision tolerance. / 두 함수 값을 배정밀도 오차 한도에서 비교한다.
     * @param expected expected value / 기대하는 값
     * @param actual actual value / 실제 값
     * @param description assertion label / 확인 항목 설명
     */
    private static void near(double expected, double actual, String description) {
        Check.isTrue(Math.abs(expected - actual) <= 1.0E-12, description + " expected " + expected + " but got " + actual);
    }

    /** Checks an error from loading the first function in a fixture. / 시험 문서의 첫 함수를 읽을 때 받은 오류를 확인한다.
     * @param message expected diagnostic fragment / 기대하는 진단 일부
     * @param definitions indirect function objects / 간접 함수 객체
     * @throws IOException on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    private static void reject(String message, String... definitions) throws IOException {
        PdfFile file = functions(definitions);
        try {
            function(file, 3);
            Check.fail("Malformed PDF function accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "function failure category");
            Check.contains(e.getMessage(), message, "function failure diagnostic");
        } finally {
            file.close();
        }
    }
}
