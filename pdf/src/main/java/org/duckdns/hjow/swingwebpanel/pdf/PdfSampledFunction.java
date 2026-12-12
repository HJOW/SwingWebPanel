package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** PDF type 0 sampled function with bounded tensor interpolation. / 한도 있는 다차원 보간의 PDF 유형 0 샘플 함수. */
final class PdfSampledFunction extends PdfFunction {

    /** Largest number of packed component reads for one function evaluation. / 함수 평가 한 번에 읽는 압축 성분의 최대 수. */
    private static final int MAX_SAMPLE_READS = 65536;

    /** Number of table positions on each input axis. / 입력 축마다 있는 표 위치 수. */
    private final int[] sizes;
    /** Increase in bit offset for one unit step on each axis. / 각 축에서 한 칸 움직일 때 늘어나는 비트 위치. */
    private final long[] strides;
    /** Input remapping pairs. / 입력을 다시 대응시키는 값 쌍. */
    private final double[] encode;
    /** Output remapping pairs. / 출력을 다시 대응시키는 값 쌍. */
    private final double[] decode;
    /** Bit width of each unsigned sample component. / 부호 없는 샘플 성분별 비트 폭. */
    private final int bits;
    /** Whether cubic interpolation was requested. / 3차 보간을 요청했는지 여부. */
    private final boolean cubic;
    /** Largest representable unsigned component. / 표현할 수 있는 가장 큰 부호 없는 성분. */
    private final long maxSample;
    /** Decoded and packed sample table. / 필터를 해제한 압축 샘플 표. */
    private final byte[] samples;

    /** Retains a validated sample table and its interpolation parameters. / 검증한 샘플 표와 보간 인수를 보관한다.
     * @param domain input intervals / 입력 구간
     * @param range output intervals / 출력 구간
     * @param sizes table positions per dimension / 차원별 표 위치 수
     * @param strides bit strides per dimension / 차원별 비트 이동 폭
     * @param encode input mapping pairs / 입력 대응 값 쌍
     * @param decode output mapping pairs / 출력 대응 값 쌍
     * @param bits bits per component / 성분별 비트 수
     * @param cubic whether to use cubic interpolation where supported / 지원하는 경우 3차 보간을 사용할지 여부
     * @param samples packed component bytes / 압축한 성분 바이트
     * @throws PdfException on inconsistent output intervals / 일치하지 않는 출력 구간 시
     */
    private PdfSampledFunction(double[] domain, double[] range, int[] sizes, long[] strides, double[] encode,
            double[] decode, int bits, boolean cubic, byte[] samples) throws PdfException {
        super(domain, range, range.length / 2);
        this.sizes = sizes;
        this.strides = strides;
        this.encode = encode;
        this.decode = decode;
        this.bits = bits;
        this.cubic = cubic;
        this.samples = samples;
        maxSample = (1L << bits) - 1;
    }

    /** Parses and decompresses a function stream with a budget shared by the function graph. / 함수 그래프의 공용 예산 안에서 함수 스트림을 읽고 해제한다.
     * @param file open document / 열린 문서
     * @param stream sample function stream / 샘플 함수 스트림
     * @param domain validated input intervals / 검증한 입력 구간
     * @param range validated output intervals / 검증한 출력 구간
     * @param maximumBytes remaining byte budget / 남은 바이트 예산
     * @return sampled function / 샘플 함수
     * @throws IOException on invalid definitions, decoding errors or budget exhaustion / 정의·해제 오류 또는 예산 초과 시
     */
    static PdfSampledFunction read(PdfFile file, PdfFile.Indirect stream, double[] domain, double[] range, int maximumBytes) throws IOException {
        Map<String, PdfObject> dictionary = stream.value.entries();
        PdfObject size = file.resolve(dictionary.get("Size"));
        int dimensions = domain.length / 2;
        if (size == null || size.type != PdfObject.Type.ARRAY || size.items().size() != dimensions) {
            throw PdfLexer.error("PDF sampled function Size does not match Domain", stream.streamOffset);
        }
        long bitWidth = integer(file.resolve(dictionary.get("BitsPerSample")), "BitsPerSample", 0);
        if (bitWidth != 1 && bitWidth != 2 && bitWidth != 4 && bitWidth != 8 && bitWidth != 12
                && bitWidth != 16 && bitWidth != 24 && bitWidth != 32) {
            throw PdfLexer.error("Invalid PDF sampled function BitsPerSample", stream.streamOffset);
        }
        long order = integer(file.resolve(dictionary.get("Order")), "Order", 1);
        if (order != 1 && order != 3) {
            throw PdfLexer.error("Invalid PDF sampled function Order", stream.streamOffset);
        }
        int[] sizes = new int[dimensions];
        long[] strides = new long[dimensions];
        double[] defaultEncode = new double[domain.length];
        List<PdfObject> axes = size.items();
        long bitsUsed = bitWidth * (range.length / 2);
        long bitBudget = 8L * maximumBytes;
        // 먼저 변하는 입력 축부터 비트 간격을 만들고 각 곱셈 전에 전체 표 한도를 확인한다.
        for (int axis = 0; axis < dimensions; axis++) {
            long count = integer(file.resolve(axes.get(axis)), "Size", 0);
            if (count < 1) {
                throw PdfLexer.error("PDF sampled function Size must be positive", stream.streamOffset);
            }
            if (count > bitBudget / bitsUsed) {
                throw PdfLexer.limit("PDF sample table exceeds its byte budget", stream.streamOffset);
            }
            sizes[axis] = (int) count;
            strides[axis] = bitsUsed;
            defaultEncode[axis * 2 + 1] = count - 1;
            bitsUsed *= count;
        }
        double[] encode = mapping(file, dictionary.get("Encode"), "Encode", defaultEncode);
        double[] decode = mapping(file, dictionary.get("Decode"), "Decode", range);
        int needed = (int) ((bitsUsed + 7) >>> 3);
        byte[] samples = file.decodedStream(stream, needed);
        if (samples.length != needed) {
            throw PdfLexer.error("Truncated PDF sampled function table", stream.streamOffset);
        }
        return new PdfSampledFunction(domain, range, sizes, strides, encode, decode, (int) bitWidth, order == 3, samples);
    }

    /** Returns storage retained from the stream budget. / 스트림 예산에서 사용한 보관 바이트 수를 반환한다.
     * @return total bytes held by the sample table / 샘플 표가 보관하는 전체 바이트 수
     */
    int byteCount() {
        return samples.length;
    }

    /** Estimates the number of sampled components to interpolate at one pixel. / 화소 하나에서 보간할 샘플 성분 수를 추정한다.
     * @return upper estimate within the individual evaluation cap / 단일 평가 한도 내의 상한 추정
     */
    int work() {
        int cost = outputCount;
        // 성분 수에 각 차원의 최대 이웃 수를 곱한다.
        for (int size : sizes) {
            if (size > 1) {
                int neighbors = cubic && size >= 4 ? 4 : 2;
                if (cost > MAX_SAMPLE_READS / neighbors) {
                    return MAX_SAMPLE_READS;
                }
                cost *= neighbors;
            }
        }
        return cost + sizes.length;
    }

    /** Maps input coordinates into the table and interpolates adjacent sample values. / 입력 좌표를 표에 대응시키고 인접 샘플을 보간한다.
     * @param input input coordinates / 입력 좌표
     * @param output result coordinates / 결과 좌표
     * @throws PdfException if a sample lookup exceeds its budget or cannot be read / 샘플 조회가 예산을 넘거나 값을 읽지 못했을 때
     */
    void compute(double[] input, double[] output) throws PdfException {
        double[] encoded = new double[sizes.length];
        int reads = outputCount;
        // 격자에 닿지 않는 축에 대해서만 보간할 이웃 위치와 총 조회량을 계산한다.
        for (int axis = 0; axis < sizes.length; axis++) {
            int pair = axis * 2;
            double position = interpolate(boundedInput(input, axis), domain[pair], domain[pair + 1],
                    encode[pair], encode[pair + 1]);
            encoded[axis] = clamp(position, 0, sizes[axis] - 1);
            if (Double.isNaN(encoded[axis])) {
                throw PdfLexer.error("Undefined PDF sampled function position", 0);
            }
            if (encoded[axis] != Math.floor(encoded[axis])) {
                int neighbors = cubic && sizes[axis] >= 4 ? 4 : 2;
                if (reads > MAX_SAMPLE_READS / neighbors) {
                    throw PdfLexer.limit("PDF sampled function interpolation exceeds its work budget", 0);
                }
                reads *= neighbors;
            }
        }
        Arrays.fill(output, 0);
        accumulate(0, 0, 1, encoded, output);
        // 보간한 부호 없는 샘플을 출력 좌표로 풀고 공통 평가 단계에서 Range를 적용한다.
        for (int i = 0; i < output.length; i++) {
            output[i] = interpolate(output[i], 0, maxSample, decode[i * 2], decode[i * 2 + 1]);
        }
    }

    /** Accumulates the weighted tensor support at a single sampled input. / 샘플 입력 한 점의 다차원 가중값을 누적한다.
     * @param axis next input dimension / 다음 입력 차원
     * @param offset bit offset selected by earlier dimensions / 이전 차원이 선택한 비트 위치
     * @param weight combined interpolation weight / 곱한 보간 가중치
     * @param encoded table coordinate on each input axis / 입력 축별 표 좌표
     * @param sums accumulated output components / 누적할 출력 성분
     * @throws PdfException if a stored component cannot be read / 저장 성분을 읽지 못했을 때
     */
    private void accumulate(int axis, long offset, double weight, double[] encoded, double[] sums) throws PdfException {
        if (axis == sizes.length) {
            // 같은 위치의 성분을 Range 순서대로 읽는다.
            for (int component = 0; component < sums.length; component++) {
                sums[component] += weight * PdfBits.unsigned(samples, offset + (long) component * bits, bits);
            }
            return;
        }
        int base = (int) encoded[axis];
        double fraction = encoded[axis] - base;
        long step = strides[axis];
        if (fraction == 0) {
            accumulate(axis + 1, offset + base * step, weight, encoded, sums);
        } else if (cubic && sizes[axis] >= 4) {
            // Catmull–Rom 커널을 적용하고 표의 양 끝에서 바깥 이웃 대신 끝 샘플을 반복한다.
            for (int neighbor = -1; neighbor <= 2; neighbor++) {
                int index = Math.min(sizes[axis] - 1, Math.max(0, base + neighbor));
                double part = cubicWeight(Math.abs(fraction - neighbor));
                accumulate(axis + 1, offset + index * step, weight * part, encoded, sums);
            }
        } else {
            accumulate(axis + 1, offset + base * step, weight * (1 - fraction), encoded, sums);
            accumulate(axis + 1, offset + (base + 1) * step, weight * fraction, encoded, sums);
        }
    }

    /** Evaluates the Keys cubic convolution kernel at parameter -0.5. / 매개변수 -0.5인 Keys 3차 컨볼루션 커널을 계산한다.
     * @param distance nonnegative distance to a nearby sample / 가까운 샘플까지의 음이 아닌 거리
     * @return interpolation weight / 보간 가중치
     */
    private static double cubicWeight(double distance) {
        if (distance < 1) {
            return 1 + distance * distance * (1.5 * distance - 2.5);
        }
        double edge = distance - 2;
        return -0.5 * (distance - 1) * edge * edge;
    }

    /** Reads an optional Encode or Decode array. / 선택 Encode 또는 Decode 배열을 읽는다.
     * @param file open document / 열린 문서
     * @param field array or reference / 배열 또는 참조
     * @param name diagnostic field name / 진단할 필드 이름
     * @param fallback default interval pairs / 기본 구간 값 쌍
     * @return declared or default mapping / 선언하거나 기본인 대응 값
     * @throws IOException on malformed arrays or references / 배열 또는 참조 오류 시
     */
    private static double[] mapping(PdfFile file, PdfObject field, String name, double[] fallback) throws IOException {
        PdfObject value = file.resolve(field);
        return PdfCatalog.missing(value) ? fallback : numbers(file, value, name, fallback.length, fallback.length);
    }

    /** Checks an integer dictionary entry with a default. / 기본값이 있는 사전 정수 항목을 확인한다.
     * @param value resolved PDF value / 해석한 PDF 값
     * @param field diagnostic field name / 진단할 필드 이름
     * @param fallback default value / 기본값
     * @return actual or default integer / 실제 또는 기본 정수
     * @throws PdfException if the field is not an integer / 필드가 정수가 아닐 때
     */
    private static long integer(PdfObject value, String field, long fallback) throws PdfException {
        if (PdfCatalog.missing(value)) {
            return fallback;
        }
        if (value.type != PdfObject.Type.INTEGER) {
            throw PdfLexer.error("Expected integer for PDF sampled function " + field, 0);
        }
        return value.integerValue();
    }
}
