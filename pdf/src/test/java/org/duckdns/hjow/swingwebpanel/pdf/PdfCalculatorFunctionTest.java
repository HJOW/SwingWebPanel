package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises the permitted PDF calculator operators, validation and evaluation limits. / 허용한 PDF 계산기 연산자, 검증과 평가 한도를 확인한다. */
public final class PdfCalculatorFunctionTest {

    /** Creates the calculator tests. / 계산기 시험을 만든다. */
    public PdfCalculatorFunctionTest() {
    }

    /** Evaluates the two-input trigonometric example from ISO 32000-1. / ISO 32000-1의 두 입력 삼각함수 예제를 평가한다.
     * @throws Exception if loading or evaluation fails / 읽기 또는 평가에 실패했을 때
     */
    public void testStandardTwoInputFunction() throws Exception {
        PdfFunction function = calculator("{ % the DoubleDot example\n 360 mul sin 2 div exch 360 mul sin 2 div add }",
                "[-1 1 -1 1]", "[-1 1]", true);
        double[] out = new double[1];
        function.evaluate(new double[] { .25, .25 }, out);
        near(1, out[0], "DoubleDot at both peaks");
        function.evaluate(new double[] { .25, .75 }, out);
        near(0, out[0], "DoubleDot cancellation");
        function.evaluate(new double[] { 4, .25 }, out);
        near(.5, out[0], "Domain clips the first input");
    }

    /** Checks arithmetic, integer and real distinctions, angles and rounding. / 산술, 정수·실수 구분, 각도와 반올림을 확인한다.
     * @throws Exception if loading or evaluation fails / 읽기 또는 평가에 실패했을 때
     */
    public void testArithmeticOperators() throws Exception {
        double[] expected = {3, 2, 5, -4, 12, 2.5, -2, -1, 8, 7, 90, 270, 0, 3, .5, 1, 0, -2, -1, -1, -1, 2147483648.0};
        verify("{ pop -3 abs -2 neg 2 3 add 5 9 sub 3 4 mul 5 2 div -7 3 idiv -7 3 mod "
                + "2 3 exp 49 sqrt 1 0 atan -1 0 atan 1 ln 1000 log 60 cos 90 sin -.5 round "
                + "-1.2 floor -1.2 ceiling -1.9 truncate -1.9 cvi cvr 2147483647 1 add }", expected);
    }

    /** Checks conditional branches and the comparison, boolean and bitwise operators. / 조건 분기와 비교·불리언·비트 연산자를 확인한다.
     * @throws Exception if loading or evaluation fails / 읽기 또는 평가에 실패했을 때
     */
    public void testBranchingBooleanAndBitwiseOperators() throws Exception {
        double[] expected = { 1, 2, 3, 4, 5, 6, 7, 8, 9, 2, 7, 5, 2147483647, -2147483648.0, 0, -1 };
        verify("{pop true false xor{1}{0}ifelse 1 1.0 eq{2}if 1 true ne{3}if "
                + "1 2 lt{4}if 2 2 le{5}if 2 1 gt{6}if 2 2 ge{7}if "
                + "true false or true and{8}if false not{true{9}if}if "
                + "6 3 and 6 3 or 6 3 xor -1 -1 bitshift 1 31 bitshift 1 -32 bitshift 0 not }", expected);
    }

    /** Checks all stack operators and output arity. / 모든 스택 연산자와 출력 성분 수를 확인한다.
     * @throws Exception if loading or evaluation fails / 읽기 또는 평가에 실패했을 때
     */
    public void testStackOperators() throws Exception {
        verify("{ pop 1 2 3 3 1 roll 2 copy 4 index 3 -1 roll exch dup pop pop }", new double[] { 3, 1, 2, 2, 1 });
        verify("{0 copy 0 1 roll}", new double[] { .5 });
        PdfFunction clipped = calculator("{ 2 mul }", "[0 1]", "[0 .6]", false);
        double[] output = new double[1];
        clipped.evaluate(.5, output);
        near(.6, output[0], "Range clips the numeric result");
    }

    /** Rejects non-calculator syntax and typed runtime errors. / 계산기 구문이 아닌 입력과 실행 오류를 거부한다.
     * @throws Exception on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    public void testInvalidSyntaxAndRuntimeValues() throws Exception {
        reject("2 mul", PdfException.Kind.INVALID_FORMAT, "opening brace");
        reject("{ 2 mul } { 3 mul }", PdfException.Kind.INVALID_FORMAT, "Trailing tokens");
        reject("{ pop false { /x 1 def } if 1 }", PdfException.Kind.INVALID_FORMAT, "calculator token");
        reject("{ .5 { 2 } { 3 } if }", PdfException.Kind.INVALID_FORMAT, "branch syntax");
        reject("{ add }", PdfException.Kind.INVALID_FORMAT, "underflow");
        reject("{ dup }", PdfException.Kind.INVALID_FORMAT, "does not match Range");
        reject("{ pop true }", PdfException.Kind.INVALID_FORMAT, "Numeric operand required");
        reject("{ 0 div }", PdfException.Kind.INVALID_FORMAT, "Undefined numeric result");
        reject("{ .5 idiv }", PdfException.Kind.INVALID_FORMAT, "Integer operand required");
        reject("{ 1 true or }", PdfException.Kind.INVALID_FORMAT, "Integer operand required");
        reject("{ 0 { 1 } if }", PdfException.Kind.INVALID_FORMAT, "requires a boolean");
        reject("{ 5 index }", PdfException.Kind.INVALID_FORMAT, "index out of range");
        reject("{ pop 2147483648 cvi }", PdfException.Kind.INVALID_FORMAT, "conversion out of range");
    }

    /** Stops excessive syntax depth, compiled size, operand storage and evaluation work. / 과도한 문법 깊이, 컴파일 크기, 피연산자 저장 공간과 평가 작업을 중단한다.
     * @throws Exception on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    public void testCalculatorLimits() throws Exception {
        reject("{" + repeat(" true {", 40) + repeat("} if ", 40) + "}", PdfException.Kind.LIMIT_EXCEEDED, "block nesting");
        reject("{" + repeat(" 0 pop", 4200) + "}", PdfException.Kind.LIMIT_EXCEEDED, "instruction count");
        reject("{" + repeat(" dup", 129) + "}", PdfException.Kind.LIMIT_EXCEEDED, "operand stack");
        reject("{ pop" + repeat(" 0", 120) + repeat(" 120 1 roll", 570) + "}",
                PdfException.Kind.LIMIT_EXCEEDED, "execution exceeds");
    }

    /** Builds and compiles a type 4 stream whose file can then be closed. / 유형 4 스트림을 만들고 문서를 닫을 수 있도록 컴파일한다.
     * @param source calculator expression / 계산기 식
     * @param domain input interval array / 입력 구간 배열
     * @param range output interval array / 출력 구간 배열
     * @param compressed whether to deflate the stream / 스트림에 Deflate 압축을 적용할지 여부
     * @return executable function / 실행할 수 있는 함수
     * @throws IOException on invalid function or fixture / 함수 또는 시험 문서에 오류가 있을 때
     */
    private static PdfFunction calculator(String source, String domain, String range, boolean compressed) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 0 /Kids [] >>");
        byte[] code = PdfPageContentTest.ascii(source);
        String filter = compressed ? " /Filter /FlateDecode" : "";
        int stream = fixture.streamObject(3, "/FunctionType 4 /Domain " + domain + " /Range " + range + filter,
                compressed ? PdfFiltersTest.deflate(code) : code);
        PdfFile file = PdfPageContentTest.document(fixture, root, pages, stream);
        try {
            return PdfFunction.read(file, new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(3, 0)));
        } finally {
            file.close();
        }
    }

    /** Compares all outputs of a one-input test program. / 단일 입력 시험 프로그램의 전체 출력을 비교한다.
     * @param program calculator program / 계산기 프로그램
     * @param expected expected result array / 기대하는 결과 배열
     * @throws IOException on unexpected parsing or evaluation errors / 예상 밖 해석 또는 평가 오류 시
     */
    private static void verify(String program, double[] expected) throws IOException {
        double[] actual = new double[expected.length];
        PdfFunction compiled = calculator(program, "[0 1]", "[" + repeat("-3000000000 3000000000 ", expected.length) + "]", false);
        compiled.evaluate(.5, actual);
        // 스택 아래에서 위 순서로 기대한 결과와 비교한다.
        for (int i = 0; i < actual.length; i++) {
            near(expected[i], actual[i], "calculator result " + i);
        }
    }

    /** Compares a computed value with a small floating point tolerance. / 계산 값을 작은 부동 소수점 오차 한도에서 비교한다.
     * @param expected expected result / 기대하는 결과
     * @param actual computed result / 직접 계산한 결과
     * @param detail assertion description / 확인 항목 설명
     */
    private static void near(double expected, double actual, String detail) {
        Check.isTrue(Math.abs(expected - actual) < 1.0E-12, detail + " expected " + expected + " but got " + actual);
    }

    /** Checks a typed error during compilation or execution. / 컴파일 또는 실행에서 나온 유형 있는 오류를 확인한다.
     * @param program tested source / 시험할 원본
     * @param kind expected error category / 기대하는 오류 유형
     * @param diagnostic expected message fragment / 기대하는 메시지 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    private static void reject(String program, PdfException.Kind kind, String diagnostic) throws IOException {
        try {
            calculator(program, "[0 1]", "[0 1]", false).evaluate(.5, new double[1]);
            Check.fail("Malformed PDF calculator program accepted");
        } catch (PdfException e) {
            Check.equal(kind, e.getKind(), "calculator failure category");
            Check.contains(e.getMessage(), diagnostic, "calculator failure diagnostic");
        }
    }

    /** Repeats source text to construct a boundary case or Range array. / 경계 사례 또는 Range 배열을 만들도록 소스 텍스트를 반복한다.
     * @param text text to repeat / 반복할 텍스트
     * @param count repetition count / 반복 횟수
     * @return concatenated source / 이어 붙인 소스
     */
    private static String repeat(String text, int count) {
        StringBuilder source = new StringBuilder(text.length() * count);
        // 시험에 필요한 반복 수만큼 원본 조각을 연결한다.
        for (int i = 0; i < count; i++) {
            source.append(text);
        }
        return source.toString();
    }
}
