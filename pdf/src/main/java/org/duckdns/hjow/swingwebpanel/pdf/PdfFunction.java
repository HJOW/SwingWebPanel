package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Immutable PDF function with declared input and output intervals. / 입력과 출력 구간을 선언한 불변 PDF 함수. */
abstract class PdfFunction {

    /** Maximum supported input or output dimensionality. / 지원하는 최대 입력 또는 출력 차원. */
    static final int MAX_DIMENSIONS = 32;
    /** Maximum nested function depth. / 함수의 최대 중첩 깊이. */
    private static final int MAX_DEPTH = 32;
    /** Maximum number of function definitions and branches in a load operation. / 한 번에 읽을 함수 정의와 분기의 최대 수. */
    private static final int MAX_FUNCTIONS = 4096;

    /** Lower and upper bounds for each input coordinate. / 입력 좌표별 하한과 상한. */
    final double[] domain;
    /** Optional lower and upper output bounds, or null when undeclared. / 선택 출력 하한·상한 또는 선언하지 않으면 null. */
    final double[] range;
    /** Number of output components, even when Range is absent. / Range를 생략했을 때에도 확정한 출력 성분 수. */
    final int outputCount;

    /** Constructs a function from validated immutable intervals. / 검증한 불변 구간으로 함수를 만든다.
     * @param domain pairs of input bounds / 입력 범위의 값 쌍
     * @param range pairs of output bounds or null / 출력 범위의 값 쌍 또는 null
     * @param outputs number of output coordinates / 출력 좌표의 수
     * @throws PdfException if the declared range disagrees with the output count / 선언한 범위와 출력 성분 수가 다를 때
     */
    PdfFunction(double[] domain, double[] range, int outputs) throws PdfException {
        this.domain = domain;
        this.range = range;
        outputCount = outputs;
        if (range != null && range.length != 2 * outputs) {
            throw PdfLexer.error("PDF function Range does not match the output dimensions", 0);
        }
    }

    /** Parses an independent function graph from a PDF dictionary or stream. / PDF 사전 또는 스트림에서 독립 함수 그래프를 읽는다.
     * @param file open document / 열린 문서
     * @param object function definition or reference / 함수 정의 또는 참조
     * @return reusable function / 재사용 가능한 함수
     * @throws IOException on invalid, unsupported or oversized functions / 함수 오류, 미지원 또는 크기 초과 시
     */
    static PdfFunction read(PdfFile file, PdfObject object) throws IOException {
        return new Loader(file).load(object, 0);
    }

    /** Loads multiple functions within the same graph and stream budget. / 같은 그래프와 스트림 예산 안에서 함수 여러 개를 읽는다.
     * @param file open document / 열린 문서
     * @param objects function definitions in output order / 출력 순서의 함수 정의
     * @return loaded functions / 읽은 함수
     * @throws IOException on malformed functions or resource exhaustion / 함수 오류 또는 작업 예산 초과 시
     */
    static PdfFunction[] readAll(PdfFile file, List<PdfObject> objects) throws IOException {
        Loader loader = new Loader(file);
        PdfFunction[] functions = new PdfFunction[objects.size()];
        // 음영 성분별 함수가 같은 참조를 사용하면 그래프에서 재사용한다.
        for (int i = 0; i < functions.length; i++) {
            functions[i] = loader.load(objects.get(i), 0);
        }
        return functions;
    }

    /** Estimates the work of evaluating one sample for the shading budget. / 음영 예산 계산을 위해 샘플 평가 한 번의 작업량을 추정한다.
     * @return estimated positive work units per sample / 샘플당 추정한 양의 작업 단위
     */
    int work() {
        return outputCount + 1;
    }

    /** Evaluates the function into caller-owned output storage. / 호출자가 제공한 출력 배열에 함수 결과를 쓴다.
     * @param input source coordinates / 원래 입력 좌표
     * @param output separate output buffer of outputCount elements / outputCount개 원소를 담는 별도 출력 버퍼
     * @throws PdfException if the function yields an invalid result / 함수 결과가 잘못되었을 때
     */
    final void evaluate(double[] input, double[] output) throws PdfException {
        if (input == output || input.length * 2 != domain.length || output.length != outputCount) {
            throw new IllegalArgumentException("PDF function buffer dimensions do not match");
        }
        compute(input, output);
        clipOutputs(output);
    }

    /** Evaluates a one-input function without requiring an input buffer. / 입력 버퍼 없이 단일 입력 함수를 평가한다.
     * @param coordinate input coordinate / 입력 좌표
     * @param output destination buffer / 출력 버퍼
     * @throws PdfException if the function yields an invalid result / 함수 결과가 잘못되었을 때
     */
    final void evaluate(double coordinate, double[] output) throws PdfException {
        if (domain.length != 2 || output.length != outputCount) {
            throw new IllegalArgumentException("PDF function buffer dimensions do not match");
        }
        computeScalar(clamp(coordinate, domain[0], domain[1]), output);
        clipOutputs(output);
    }

    /** Computes raw outputs from inputs clamped via {@link #boundedInput}. / {@link #boundedInput}으로 조정한 입력에서 원래 결과를 계산한다.
     * @param input source coordinates / 원래 입력 좌표
     * @param output raw destination coordinates / 원래 결과를 쓸 좌표
     * @throws PdfException when the function computation fails / 함수 계산에 실패했을 때
     */
    abstract void compute(double[] input, double[] output) throws PdfException;

    /** Computes raw outputs from one already clamped scalar. / 한도에 맞춘 단일 입력으로 원래 결과를 계산한다.
     * @param input source coordinate / 원래 입력 좌표
     * @param output raw destination coordinates / 원래 결과를 쓸 좌표
     * @throws PdfException when the function computation fails / 함수 계산에 실패했을 때
     */
    void computeScalar(double input, double[] output) throws PdfException {
        compute(new double[] { input }, output);
    }

    /** Reads one coordinate within the function's declared domain. / 함수에서 선언한 정의역 범위 안의 입력 좌표를 읽는다.
     * @param input input coordinates / 입력 좌표
     * @param axis coordinate index / 좌표 번호
     * @return bounded coordinate / 범위를 적용한 좌표
     */
    final double boundedInput(double[] input, int axis) {
        return clamp(input[axis], domain[axis * 2], domain[axis * 2 + 1]);
    }

    /** Clips result coordinates and prevents non-finite colours downstream. / 결과 좌표에 범위를 적용하고 이후에 유한하지 않은 색이 전달되지 않게 한다.
     * @param output raw result array / 원래 결과 배열
     * @throws PdfException if the clipped result is non-finite / 범위를 조정한 결과가 유한하지 않을 때
     */
    private void clipOutputs(double[] output) throws PdfException {
        // 출력마다 선언한 범위를 적용하고 유한한 값만 넘긴다.
        for (int i = 0; i < output.length; i++) {
            if (range != null) {
                output[i] = clamp(output[i], range[i * 2], range[i * 2 + 1]);
            }
            if (Double.isNaN(output[i]) || Double.isInfinite(output[i])) {
                throw PdfLexer.error("Nonfinite PDF function result", 0);
            }
        }
    }

    /** Clamps a number to an inclusive interval. / 수치를 양쪽을 포함하는 범위에 맞춘다.
     * @param value candidate value / 후보 값
     * @param minimum lower bound / 하한
     * @param maximum upper bound / 상한
     * @return nearest value inside the interval / 범위 안의 가장 가까운 값
     */
    static double clamp(double value, double minimum, double maximum) {
        return Math.min(maximum, Math.max(minimum, value));
    }

    /** Maps an interval into an output pair, including descending and degenerate cases. / 내림차순과 길이 없는 구간까지 출력 쌍으로 대응시킨다.
     * @param value in-domain value / 정의역 안의 값
     * @param start source lower bound / 원본 하한
     * @param end source upper bound / 원본 상한
     * @param first result at the lower bound / 하한에서 나오는 결과
     * @param last result at the upper bound / 상한에서 나오는 결과
     * @return interpolated value / 보간한 값
     */
    static double interpolate(double value, double start, double end, double first, double last) {
        if (value == start || start == end) {
            return first;
        }
        if (value == end) {
            return last;
        }
        double length = end - start;
        double factor = Double.isInfinite(length) ? (value * 0.5 - start * 0.5) / (end * 0.5 - start * 0.5)
                : (value - start) / length;
        return first * (1 - factor) + last * factor;
    }

    /** Reads numeric function array fields, including indirectly stored elements. / 간접 원소를 포함한 함수의 수치 배열 항목을 읽는다.
     * @param file open document / 열린 문서
     * @param value array or reference / 배열 또는 참조
     * @param field field name for diagnostics / 진단에 사용할 항목 이름
     * @param minimum minimum array length / 최소 배열 길이
     * @param maximum maximum array length / 최대 배열 길이
     * @return copied numeric values / 복사한 수치 값
     * @throws IOException on invalid or oversized values / 잘못되거나 한도를 넘는 값 시
     */
    static double[] numbers(PdfFile file, PdfObject value, String field, int minimum, int maximum) throws IOException {
        PdfObject resolved = file.resolve(value);
        if (resolved == null || resolved.type != PdfObject.Type.ARRAY) {
            throw PdfLexer.error("Expected array for PDF function " + field, 0);
        }
        List<PdfObject> values = resolved.items();
        if (values.size() < minimum || values.size() > maximum) {
            throw PdfLexer.error("Incorrect array size for PDF function " + field, 0);
        }
        double[] result = new double[values.size()];
        // 배열 원소를 차례로 해석하고 숫자 종류를 확인한다.
        for (int i = 0; i < result.length; i++) {
            result[i] = number(file.resolve(values.get(i)), field);
        }
        return result;
    }

    /** Reads a PDF integer or real numeric value. / PDF 정수 또는 실수 값을 읽는다.
     * @param value resolved PDF value / 해석한 PDF 값
     * @param field field name for diagnostics / 진단에 사용할 항목 이름
     * @return numeric value / 수치 값
     * @throws PdfException if the value is missing or non-numeric / 값이 없거나 숫자가 아닐 때
     */
    static double number(PdfObject value, String field) throws PdfException {
        if (value == null || (value.type != PdfObject.Type.INTEGER && value.type != PdfObject.Type.REAL)) {
            throw PdfLexer.error("Expected number for PDF function " + field, 0);
        }
        return value.numberValue();
    }

    /** Loads shared function definitions with reference and size limits. / 참조와 크기에 한도를 두고 공용 함수 정의를 읽는다. */
    private static final class Loader {
        /** File holding the function objects. / 함수 객체를 가진 파일. */
        private final PdfFile file;
        /** Indirect functions already fully defined. / 정의를 끝낸 간접 함수. */
        private final Map<Long, PdfFunction> loaded = new HashMap<Long, PdfFunction>();
        /** References in the current function expansion path. / 현재 함수 해석 경로의 참조. */
        private final Set<Long> active = new HashSet<Long>();
        /** Remaining definition nodes and links. / 남은 정의 노드와 연결 수. */
        private int remaining = MAX_FUNCTIONS;
        /** Remaining decoded bytes for stream functions in this graph. / 이 그래프의 스트림 함수에 남은 해제 바이트 수. */
        private int streamBytes = PdfFilters.outputLimit();

        /** Starts a function-graph load. / 함수 그래프 읽기를 시작한다.
         * @param file open document / 열린 문서
         */
        Loader(PdfFile file) {
            this.file = file;
        }

        /** Resolves a function definition or a reference into the bounded graph. / 함수 정의 또는 참조를 한도 안에서 읽는다.
         * @param object function value / 함수 값
         * @param depth current path depth / 현재 경로 깊이
         * @return loaded definition / 읽은 함수 정의
         * @throws IOException on invalid references or work limit / 참조 오류 또는 작업 한도 초과 시
         */
        PdfFunction load(PdfObject object, int depth) throws IOException {
            PdfInput.checkInterrupted();
            if (depth == MAX_DEPTH || --remaining < 0) {
                throw PdfLexer.limit("PDF function graph exceeds its budget", 0);
            }
            if (object == null || object.type != PdfObject.Type.REFERENCE) {
                return define(object, null, depth);
            }
            PdfObject.Reference reference = object.reference();
            Long identity = Long.valueOf(((long) reference.number << 16) | reference.generation);
            PdfFunction cached = loaded.get(identity);
            if (cached != null) {
                return cached;
            }
            if (!active.add(identity)) {
                throw PdfLexer.error("Cyclic PDF function references", 0);
            }
            try {
                PdfFile.Indirect indirect = file.object(reference);
                if (indirect == null) {
                    throw PdfLexer.error("Missing indirect PDF function", 0);
                }
                PdfFunction function = indirect.value.type == PdfObject.Type.REFERENCE
                        ? load(indirect.value, depth + 1) : define(indirect.value, indirect, depth);
                loaded.put(identity, function);
                return function;
            } finally {
                active.remove(identity);
            }
        }

        /** Reads common intervals and chooses the appropriate function definition. / 공통 구간을 읽고 그 종류의 함수 정의를 선택한다.
         * @param value direct function dictionary / 직접 함수 사전
         * @param indirect owning object, when indirect / 간접인 경우 그 객체
         * @param depth current reference depth / 현재 참조 깊이
         * @return immutable function / 불변 함수
         * @throws IOException on unsupported or invalid function definitions / 함수 정의 미지원 또는 오류 시
         */
        private PdfFunction define(PdfObject value, PdfFile.Indirect indirect, int depth) throws IOException {
            Map<String, PdfObject> entries = PdfCatalog.dictionary(value, "function");
            PdfObject type = file.resolve(entries.get("FunctionType"));
            if (type == null || type.type != PdfObject.Type.INTEGER) {
                throw PdfLexer.error("Expected integer PDF FunctionType", 0);
            }
            double[] domain = intervals(entries.get("Domain"), "Domain");
            PdfObject rangeValue = file.resolve(entries.get("Range"));
            double[] range = PdfCatalog.missing(rangeValue) ? null : intervals(rangeValue, "Range");
            long kind = type.integerValue();
            if (kind == 0) {
                if (indirect == null || indirect.streamOffset < 0 || range == null) {
                    throw PdfLexer.error("Sampled PDF function requires a stream and Range", 0);
                }
                PdfSampledFunction sampled = PdfSampledFunction.read(file, indirect, domain, range, streamBytes);
                streamBytes -= sampled.byteCount();
                return sampled;
            }
            if (kind == 4) {
                if (indirect == null || indirect.streamOffset < 0 || range == null) {
                    throw PdfLexer.error("Calculator PDF function requires a stream and Range", 0);
                }
                PdfCalculatorFunction calculator = PdfCalculatorFunction.read(file, indirect, domain, range, streamBytes);
                streamBytes -= calculator.retainedBytes();
                return calculator;
            }
            if (kind == 2 || kind == 3) {
                if (domain.length != 2 || (indirect != null && indirect.streamOffset >= 0)) {
                    throw PdfLexer.error("Expected a one-input PDF function dictionary", 0);
                }
                if (kind == 2) {
                    return exponential(entries, domain, range);
                }
                return stitch(entries, domain, range, depth);
            }
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF function type " + kind);
        }

        /** Reads ordered lower and upper pairs for Domain or Range. / Domain 또는 Range의 정렬된 하한·상한 쌍을 읽는다.
         * @param value interval array / 구간 배열
         * @param field interval field name / 구간 항목 이름
         * @return validated pairs / 검증한 값 쌍
         * @throws IOException if an interval is invalid / 구간이 잘못되었을 때
         */
        private double[] intervals(PdfObject value, String field) throws IOException {
            double[] pairs = numbers(file, value, field, 2, MAX_DIMENSIONS * 2);
            if ((pairs.length & 1) != 0) {
                throw PdfLexer.error("Unpaired PDF function " + field, 0);
            }
            // 범위 한 쌍마다 하한이 상한 이하인지 확인한다.
            for (int i = 0; i < pairs.length; i += 2) {
                if (pairs[i] > pairs[i + 1]) {
                    throw PdfLexer.error("Reversed PDF function " + field, 0);
                }
            }
            return pairs;
        }

        /** Reads a type 2 function and its interpolation coefficients. / 유형 2 함수와 보간 계수를 읽는다.
         * @param entries function dictionary / 함수 사전
         * @param domain input bounds / 입력 범위
         * @param range optional output bounds / 선택 출력 범위
         * @return exponential interpolation function / 지수 보간 함수
         * @throws IOException on invalid exponent, coefficients or domain / 지수, 계수 또는 정의역 오류 시
         */
        private PdfFunction exponential(Map<String, PdfObject> entries, double[] domain, double[] range) throws IOException {
            PdfObject first = file.resolve(entries.get("C0"));
            PdfObject last = file.resolve(entries.get("C1"));
            double[] c0 = PdfCatalog.missing(first) ? new double[] { 0 } : numbers(file, first, "C0", 1, MAX_DIMENSIONS);
            double[] c1 = PdfCatalog.missing(last) ? new double[] { 1 } : numbers(file, last, "C1", 1, MAX_DIMENSIONS);
            double exponent = number(file.resolve(entries.get("N")), "N");
            if (c0.length != c1.length) {
                throw PdfLexer.error("PDF function C0 and C1 sizes differ", 0);
            }
            // 분수 지수는 음수를 받을 수 없고 음수 지수는 0을 포함할 수 없다.
            if ((Math.rint(exponent) != exponent && domain[0] < 0)
                    || (exponent < 0 && domain[0] <= 0 && domain[1] >= 0)) {
                throw PdfLexer.error("PDF function Domain is invalid for its exponent", 0);
            }
            return new Exponential(domain, range, c0, c1, exponent);
        }

        /** Reads a type 3 function and verifies each child dimensionality. / 유형 3 함수와 각 하위 함수의 차원을 검증한다.
         * @param entries function dictionary / 함수 사전
         * @param domain input bounds / 입력 범위
         * @param range optional output bounds / 선택 출력 범위
         * @param depth current reference depth / 현재 참조 깊이
         * @return stitching function / 연결 함수
         * @throws IOException on invalid bounds, dimensions or subfunctions / 경계, 차원 또는 하위 함수 오류 시
         */
        private PdfFunction stitch(Map<String, PdfObject> entries, double[] domain, double[] range, int depth) throws IOException {
            PdfObject functions = file.resolve(entries.get("Functions"));
            if (functions == null || functions.type != PdfObject.Type.ARRAY || functions.items().isEmpty()) {
                throw PdfLexer.error("Missing PDF stitching functions", 0);
            }
            int count = functions.items().size();
            if (count > remaining) {
                throw PdfLexer.limit("Too many PDF stitching functions", 0);
            }
            double[] bounds = numbers(file, entries.get("Bounds"), "Bounds", count - 1, count - 1);
            double[] encode = numbers(file, entries.get("Encode"), "Encode", count * 2, count * 2);
            double previous = domain[0];
            // 마지막 경계가 정의역 끝과 같으면 끝점에만 마지막 함수를 적용할 수 있다.
            for (int i = 0; i < bounds.length; i++) {
                if (bounds[i] <= previous || bounds[i] > domain[1] || (bounds[i] == domain[1] && i + 1 != bounds.length)) {
                    throw PdfLexer.error("Invalid PDF stitching function bounds", 0);
                }
                previous = bounds[i];
            }
            PdfFunction[] children = new PdfFunction[count];
            int outputs = 0;
            // 모든 연결 함수는 입력 하나와 같은 수의 출력 성분이 필요하다.
            for (int i = 0; i < count; i++) {
                PdfFunction child = load(functions.items().get(i), depth + 1);
                if (i == 0) {
                    outputs = child.outputCount;
                }
                if (child.domain.length != 2 || child.outputCount != outputs) {
                    throw PdfLexer.error("Incompatible PDF stitching subfunction dimensions", 0);
                }
                children[i] = child;
            }
            return new Stitch(domain, range, children, bounds, encode, outputs);
        }
    }

    /** Type 2 exponential interpolation between two sets of coefficients. / 두 계수 집합 사이를 잇는 유형 2 지수 보간. */
    private static final class Exponential extends PdfFunction {
        /** Output coefficients at input zero. / 입력 0에서의 출력 계수. */
        private final double[] first;
        /** Output coefficients at input one. / 입력 1에서의 출력 계수. */
        private final double[] last;
        /** Exponent applied to the clamped input. / 범위를 적용한 입력의 지수. */
        private final double exponent;

        /** Builds a type 2 function from validated coefficients. / 검증한 계수로 유형 2 함수를 만든다.
         * @param domain input interval / 입력 구간
         * @param range optional output intervals / 선택 출력 구간
         * @param first coefficients at zero / 0에서의 계수
         * @param last coefficients at one / 1에서의 계수
         * @param exponent interpolation exponent / 보간 지수
         * @throws PdfException if the range dimensions differ from the coefficients / 범위 차원과 계수가 맞지 않을 때
         */
        Exponential(double[] domain, double[] range, double[] first, double[] last, double exponent) throws PdfException {
            super(domain, range, first.length);
            this.first = first;
            this.last = last;
            this.exponent = exponent;
        }

        /** Applies exponentiation to the first coordinate. / 첫 좌표에 거듭제곱을 적용한다.
         * @param input input coordinates / 입력 좌표
         * @param output result coordinates / 결과 좌표
         */
        void compute(double[] input, double[] output) {
            computeScalar(boundedInput(input, 0), output);
        }

        /** Applies the type 2 formula for each component. / 성분마다 유형 2 수식을 적용한다.
         * @param input bounded scalar input / 범위를 적용한 단일 입력
         * @param output result coordinates / 결과 좌표
         */
        void computeScalar(double input, double[] output) {
            double factor = Math.pow(input, exponent);
            // 끝점과 일정한 성분은 그대로 유지한다.
            for (int i = 0; i < outputCount; i++) {
                if (first[i] == last[i] || factor == 0) {
                    output[i] = first[i];
                } else if (factor == 1) {
                    output[i] = last[i];
                } else if (factor > 0 && factor < 1) {
                    output[i] = first[i] * (1 - factor) + last[i] * factor;
                } else {
                    output[i] = first[i] + factor * (last[i] - first[i]);
                }
            }
        }
    }

    /** Type 3 stitching of adjacent one-input functions. / 인접한 단일 입력 함수를 잇는 유형 3 연결 함수. */
    private static final class Stitch extends PdfFunction {
        /** Subfunction for each interval, in ascending interval order. / 구간 오름차순으로 배치한 하위 함수. */
        private final PdfFunction[] functions;
        /** Interior boundaries between subfunctions. / 하위 함수 사이의 내부 경계. */
        private final double[] bounds;
        /** Input remapping pair for each interval. / 구간마다 입력을 다시 대응시키는 값 쌍. */
        private final double[] encode;
        /** Maximum estimated work of a single selected subfunction. / 선택할 수 있는 하위 함수 한 개의 최대 추정 작업량. */
        private final int work;

        /** Constructs a stitching function for validated segments and output dimensions. / 검증한 세그먼트와 출력 차원으로 연결 함수를 만든다.
         * @param domain complete stitched interval / 연결한 전체 구간
         * @param range optional final output intervals / 선택 최종 출력 구간
         * @param functions subfunctions in domain order / 정의역 순서의 하위 함수
         * @param bounds interval boundaries / 구간 경계
         * @param encode input remapping for each interval / 구간별 입력 변환
         * @param outputs common subfunction output dimensions / 하위 함수의 공통 출력 차원
         * @throws PdfException if the declared output intervals do not match / 선언한 출력 구간이 맞지 않을 때
         */
        Stitch(double[] domain, double[] range, PdfFunction[] functions, double[] bounds, double[] encode, int outputs) throws PdfException {
            super(domain, range, outputs);
            this.functions = functions;
            this.bounds = bounds;
            this.encode = encode;
            int maximum = 0;
            // 입력마다 하위 함수 하나만 호출하므로 그중 최대 작업량을 보관한다.
            for (PdfFunction function : functions) {
                maximum = Math.max(maximum, function.work());
            }
            work = maximum + 1;
        }

        /** Estimates the cost of finding and running the selected subfunction. / 하위 함수 선택과 실행 작업량을 추정한다.
         * @return estimated work units / 추정한 작업 단위
         */
        int work() {
            return work;
        }

        /** Evaluates the segment containing the first coordinate. / 첫 좌표를 담은 세그먼트를 평가한다.
         * @param input input coordinates / 입력 좌표
         * @param output result coordinates / 결과 좌표
         * @throws PdfException if the selected subfunction fails / 선택한 하위 함수가 실패했을 때
         */
        void compute(double[] input, double[] output) throws PdfException {
            computeScalar(boundedInput(input, 0), output);
        }

        /** Remaps an input coordinate and evaluates the selected subfunction. / 입력 좌표를 바꾸어 선택한 하위 함수를 평가한다.
         * @param input bounded scalar input / 범위를 적용한 단일 입력
         * @param output result coordinates / 결과 좌표
         * @throws PdfException if the selected subfunction fails / 선택한 하위 함수가 실패했을 때
         */
        void computeScalar(double input, double[] output) throws PdfException {
            int from = 0;
            int to = bounds.length;
            // 수치상 같은 음의 0까지 포함해 경계에 정확히 닿으면 오른쪽 구간을 선택한다.
            while (from < to) {
                int middle = (from + to) >>> 1;
                if (input < bounds[middle]) {
                    to = middle;
                } else {
                    from = middle + 1;
                }
            }
            int index = from;
            double low = index == 0 ? domain[0] : bounds[index - 1];
            double high = index == bounds.length ? domain[1] : bounds[index];
            double encoded = interpolate(input, low, high, encode[index * 2], encode[index * 2 + 1]);
            functions[index].evaluate(encoded, output);
        }
    }
}
