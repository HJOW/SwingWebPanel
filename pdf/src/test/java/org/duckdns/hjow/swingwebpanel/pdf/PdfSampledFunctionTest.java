package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks PDF sampled function order, mapping pairs and size limits. / PDF 샘플 함수의 순서, 대응 값 쌍과 크기 한도를 확인한다. */
public final class PdfSampledFunctionTest {

    /** Creates the sampled function tests. / 샘플 함수 시험을 만든다. */
    public PdfSampledFunctionTest() {
    }

    /** Checks a compressed four-bit two-axis table with two output components. / 출력 성분 둘을 가진 압축 4비트 2차원 표를 확인한다.
     * @throws Exception if parsing or sampling fails / 해석 또는 샘플 계산에 실패했을 때
     */
    public void testMultilinearSamplesAndComponentOrder() throws Exception {
        PdfFunction table = sampled("/Domain [0 1 0 1] /Range [0 1 0 1] /Size [2 2] /BitsPerSample 4 /Filter /FlateDecode",
                PdfFiltersTest.deflate(new byte[] { 0x0F, 0x5A, (byte) 0xA5, (byte) 0xF0 }));
        double[] output = new double[2];
        table.evaluate(new double[] { 1, 0 }, output);
        near(1.0 / 3, output[0], "first input axis varies fastest");
        near(2.0 / 3, output[1], "second output follows first in the same sample");
        table.evaluate(new double[] { 0, 1 }, output);
        near(2.0 / 3, output[0], "second input axis varies slower");
        table.evaluate(new double[] { .75, .25 }, output);
        near(5.0 / 12, output[0], "bilinear interpolation");
        near(7.0 / 12, output[1], "bilinear interpolation of second component");
    }

    /** Checks reversed mappings, crossing byte boundaries and unsigned 32-bit samples. / 역방향 매핑, 바이트 경계를 넘는 값과 부호 없는 32비트 샘플을 확인한다.
     * @throws Exception if parsing or sampling fails / 해석 또는 샘플 계산에 실패했을 때
     */
    public void testPackedBitsAndRemapping() throws Exception {
        PdfFunction twelve = sampled("/Domain [0 1] /Range [0 4095] /Size [2] /BitsPerSample 12 /Encode [1 0]",
                new byte[] { 0x12, 0x3A, (byte) 0xBC });
        near(0xABC, at(twelve, 0), "the second 12-bit sample begins inside the second byte");
        near(0x123, at(twelve, 9), "reverse Encode applies after domain clipping");
        near((0x123 + 0xABC) * .5, at(twelve, .5), "12-bit interpolation");
        PdfFunction full = sampled("/Domain [-1 1] /Range [0 4294967295] /Size [1] /BitsPerSample 32",
                new byte[] { (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFE });
        near(4294967294.0, at(full, .9), "one-element axis and unsigned 32-bit value");
        PdfFunction decoded = sampled("/Domain [0 1] /Range [0 .75] /Size [2] /BitsPerSample 2 /Decode [1 0]",
                new byte[] { 0x30 });
        near(.75, at(decoded, 0), "reversed Decode clipped to declared Range");
        near(.5, at(decoded, .5), "reversed Decode produces an interior value");
        near(0, at(decoded, 1), "second sample is stored adjacent to the first");
    }

    /** Checks cubic convolution with clamped endpoints and linear small-table fallback. / 끝 샘플을 반복하는 3차 보간과 작은 표의 선형 대체를 확인한다.
     * @throws Exception if parsing or sampling fails / 해석 또는 샘플 계산에 실패했을 때
     */
    public void testCubicInterpolation() throws Exception {
        PdfFunction cubic = sampled("/Domain [0 3] /Range [-1 2] /Decode [0 1] /Size [4] /BitsPerSample 8 /Order 3",
                new byte[] { 0, (byte) 255, 0, 0 });
        near(0, at(cubic, 0), "cubic endpoint");
        near(.5625, at(cubic, .5), "cubic interpolation near lower endpoint");
        near(1, at(cubic, 1), "cubic interpolation passes through a sample");
        near(.5625, at(cubic, 1.5), "cubic interpolation between four samples");
        near(-.0625, at(cubic, 2.5), "cubic overshoot before output clipping");
        PdfFunction fallback = sampled("/Domain [0 2] /Range [0 1] /Size [3] /BitsPerSample 8 /Order 3",
                new byte[] { 0, (byte) 255, 0 });
        near(.5, at(fallback, .5), "fewer than four samples uses linear interpolation");
    }

    /** Rejects oversized and incomplete tables and limits interpolation work. / 과대하거나 불완전한 표를 거부하고 보간 작업량을 제한한다.
     * @throws Exception on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    public void testTableAndInterpolationLimits() throws Exception {
        reject("/Domain [0 1] /Range [0 1] /Size [2] /BitsPerSample 8", new byte[] { 0 },
                PdfException.Kind.INVALID_FORMAT, "Truncated PDF sampled function table");
        reject("/Domain [0 1] /Range [0 1] /Size [999999999] /BitsPerSample 32", new byte[0],
                PdfException.Kind.LIMIT_EXCEEDED, "sample table exceeds");
        reject("/Domain [0 1] /Range [0 1] /Size [2.0] /BitsPerSample 8", new byte[] { 0, 0 },
                PdfException.Kind.INVALID_FORMAT, "Expected integer");
        StringBuilder domain = new StringBuilder();
        StringBuilder sizes = new StringBuilder();
        // 작은 1비트 표라도 17개 축의 절반 지점에서는 131,072곳을 읽어야 한다.
        for (int axis = 0; axis < 17; axis++) {
            domain.append("0 1 ");
            sizes.append("2 ");
        }
        PdfFunction large = sampled("/Domain [" + domain + "] /Range [0 1] /Size [" + sizes + "] /BitsPerSample 1", new byte[16384]);
        double[] midpoint = new double[17];
        Arrays.fill(midpoint, .5);
        try {
            large.evaluate(midpoint, new double[1]);
            Check.fail("Excessive sampled function interpolation accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, e.getKind(), "interpolation budget");
        }
    }

    /** Returns an independent sampled function after closing the underlying document. / 원본 문서를 닫은 뒤 독립된 샘플 함수를 반환한다.
     * @param dictionary fields in the function dictionary / 함수 사전의 필드
     * @param samples encoded stream bytes / 인코딩한 스트림 바이트
     * @return reusable PDF function / 재사용할 PDF 함수
     * @throws IOException if file or function loading fails / 파일 또는 함수 읽기에 실패했을 때
     */
    private static PdfFunction sampled(String dictionary, byte[] samples) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 0 /Kids [] >>");
        int stream = fixture.streamObject(3, "/FunctionType 0 " + dictionary, samples);
        PdfFile file = PdfPageContentTest.document(fixture, root, pages, stream);
        try {
            return PdfFunction.read(file, new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(3, 0)));
        } finally {
            file.close();
        }
    }

    /** Evaluates a one-input, one-output sampled function. / 단일 입력과 출력을 가진 샘플 함수를 평가한다.
     * @param function function to evaluate / 평가할 함수
     * @param input input coordinate / 입력 좌표
     * @return interpolated output coordinate / 보간한 출력 좌표
     * @throws PdfException if sampling fails / 샘플 계산에 실패했을 때
     */
    private static double at(PdfFunction function, double input) throws PdfException {
        double[] output = new double[1];
        function.evaluate(input, output);
        return output[0];
    }

    /** Checks a floating-point interpolation result. / 부동 소수점 보간 결과를 확인한다.
     * @param expected expected result / 기대한 결과
     * @param actual computed result / 계산한 결과
     * @param detail assertion description / 확인 항목 설명
     */
    private static void near(double expected, double actual, String detail) {
        Check.isTrue(Math.abs(expected - actual) < 1.0E-10, detail + " expected " + expected + " but got " + actual);
    }

    /** Checks a typed error from parsing a sampled function stream. / 샘플 함수 스트림 읽기 오류의 유형을 확인한다.
     * @param dictionary fields in the function dictionary / 함수 사전의 필드
     * @param samples encoded stream data / 인코딩한 스트림 데이터
     * @param kind expected error category / 기대하는 오류 유형
     * @param diagnostic expected message fragment / 기대하는 메시지 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    private static void reject(String dictionary, byte[] samples, PdfException.Kind kind, String diagnostic) throws IOException {
        try {
            sampled(dictionary, samples);
            Check.fail("Malformed PDF sampled function accepted");
        } catch (PdfException e) {
            Check.equal(kind, e.getKind(), "sample table failure category");
            Check.contains(e.getMessage(), diagnostic, "sample table failure diagnostic");
        }
    }
}
