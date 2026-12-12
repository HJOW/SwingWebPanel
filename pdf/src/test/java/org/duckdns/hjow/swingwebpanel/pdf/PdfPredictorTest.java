package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies LZW code transitions and packed TIFF and PNG scan lines. / LZW 코드 전환과 TIFF·PNG의 압축 행을 검증한다. */
public final class PdfPredictorTest {

    /** Creates the decompression regression suite. / 압축 해제 회귀 시험 모음을 만든다. */
    public PdfPredictorTest() {
    }

    /** Exercises dictionary reuse, the forward-reference case and table reset. / 사전 재사용, 다음 슬롯을 미리 가리키는 코드, 사전 초기화를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testLzwDictionaryAndReset() throws Exception {
        Codes codes = new Codes();
        int[] sequence = { 256, 'A', 'B', 258, 260, 256, 'Z', 257 };
        // 문자열 AB를 재사용한 뒤 다음 슬롯을 가리켜 ABA를 만들고 사전을 비운다.
        for (int code : sequence) {
            codes.write(code, 9);
        }
        byte[] decoded = filter(codes.finish(), "/LZWDecode", null, 8);
        Check.equal("ABABABAZ", new String(decoded, "US-ASCII"), "dictionary phrases and reset");
    }

    /** Uses code-width boundaries specified independently for EarlyChange zero and one. / EarlyChange가 0과 1일 때 각각 지정한 코드 너비 경계를 검증한다.
     * @throws Exception on failure / 실패 시
     */
    public void testLzwNineThroughTwelveBitCodes() throws Exception {
        byte[] expected = new byte[2000];
        // 9, 10, 11, 12비트 경계에서 모두 다양한 리터럴 값을 사용한다.
        for (int i = 0; i < expected.length; i++) {
            expected[i] = (byte) (i * 43 + 7);
        }
        byte[] first = encodeLiterals(expected, new int[] { 255, 767, 1791 });
        byte[] early = encodeLiterals(expected, new int[] { 254, 766, 1790 });
        Check.isTrue(Arrays.equals(expected, filter(first, "/LZWDecode", "<< /EarlyChange 0 >>", expected.length)), "normal width");
        Check.isTrue(Arrays.equals(expected, filter(early, "/LZW", null, expected.length)), "early width is default");
    }

    /** Reconstructs five PNG row filters and checks both Flate and LZW integration. / PNG 행 필터 다섯 가지를 복원하고 Flate·LZW 적용을 확인한다.
     * @throws Exception if reconstructed rows differ / 복원한 행이 틀렸을 때
     */
    public void testPngPredictorTagsAndFilterBudget() throws Exception {
        byte[] tagged = { 0, 10, 20, 30, 1, 20, 10, 10, 2, 1, 2, 3, 3, 1, 2, 3, 4, 2, 4, 6 };
        byte[] expected = { 10, 20, 30, 20, 30, 40, 21, 32, 43, 11, 23, 36, 13, 27, 42 };
        String parameters = "<< /Predictor 15 /Columns 3 >>";
        byte[] flate = filter(PdfFiltersTest.deflate(tagged), "/FlateDecode", parameters, expected.length);
        Check.isTrue(Arrays.equals(expected, flate), "Flate with all PNG tags and exact final budget");
        byte[] lzw = filter(encodeLiterals(tagged, new int[] { 254, 766, 1790 }), "/LZWDecode", parameters, expected.length);
        Check.isTrue(Arrays.equals(expected, lzw), "same PNG prediction after LZW");
        byte[] packed = { 1, (byte) 0xC1, 4 };
        byte[] packedExpected = { (byte) 0xC1, (byte) 0xC5 };
        byte[] packedRows = filter(PdfFiltersTest.deflate(packed), "/FlateDecode", "<< /Predictor 11 /BitsPerComponent 1 /Columns 9 >>", 2);
        Check.isTrue(Arrays.equals(packedExpected, packedRows), "PNG prediction is byte based on packed pixels");
    }

    /** Checks TIFF prediction for packed samples and multichannel 16-bit data. / 묶음 비트 샘플과 여러 채널의 16비트 데이터에 TIFF 예측을 확인한다.
     * @throws Exception if reconstructed samples differ / 복원한 샘플이 틀렸을 때
     */
    public void testTiffPredictorPackedAndBigEndianSamples() throws Exception {
        byte[] packed = { 0x6F, (byte) 0x84 };
        byte[] unpacked = filter(PdfFiltersTest.deflate(packed), "/FlateDecode", "<< /Predictor 2 /BitsPerComponent 2 /Columns 3 >>", 2);
        Check.isTrue(Arrays.equals(new byte[] { 0x7B, (byte) 0xAC }, unpacked), "two-bit components, row reset and padding");
        byte[] words = { -1, -1, 0, 2, 0, 2, -1, -1 };
        byte[] result = filter(PdfFiltersTest.deflate(words), "/FlateDecode", "<< /Predictor 2 /BitsPerComponent 16 /Columns 2 /Colors 2 >>", 8);
        Check.isTrue(Arrays.equals(new byte[] { -1, -1, 0, 2, 0, 1, 0, 1 }, result), "sixteen-bit arithmetic wraps each color independently");
    }

    /** Rejects invalid predictor depths and row tags, short rows and broken LZW codes. / 잘못된 예측 깊이·행 태그·짧은 행·LZW 코드를 거부한다.
     * @throws Exception on unexpected failure / 예상 밖의 오류 시
     */
    public void testRejectsInvalidPredictionAndLzw() throws Exception {
        byte[] tag = PdfFiltersTest.deflate(new byte[] { 5, 0, 1 });
        reject(tag, "/FlateDecode", "<< /Predictor 12 /Columns 2 >>", 2, "row tag");
        byte[] shortRow = PdfFiltersTest.deflate(new byte[] { 0, 1 });
        reject(shortRow, "/FlateDecode", "<< /Predictor 10 /Columns 2 >>", 2, "Truncated");
        reject(shortRow, "/FlateDecode", "<< /Predictor 2 /BitsPerComponent 3 >>", 2, "dimensions");
        reject(new byte[0], "/LZWDecode", "<< /EarlyChange 3 >>", 2, "EarlyChange");
        Codes unfinished = new Codes();
        unfinished.write(256, 9);
        unfinished.write('x', 9);
        reject(unfinished.finish(), "/LZWDecode", null, 4, "end code");
        Codes invalid = new Codes();
        invalid.write(256, 9);
        invalid.write(300, 9);
        reject(invalid.finish(), "/LZWDecode", null, 4, "dictionary code");
    }

    /** Generates LZW data using only literals and explicit code-width thresholds. / 리터럴과 명시적 코드 너비 경계만 사용해 LZW 데이터를 만든다.
     * @param source expected decoded output / 예상하는 해제 결과
     * @param thresholds input indices for 10, 11 and 12-bit codes / 10·11·12비트 코드의 시작 입력 인덱스
     * @return encoded LZW bytes / LZW 인코딩 바이트
     */
    private static byte[] encodeLiterals(byte[] source, int[] thresholds) {
        Codes codes = new Codes();
        codes.write(256, 9);
        int width = 9;
        // 너비가 늘어나는 인덱스를 기준으로 고정 폭의 리터럴 코드를 만든다.
        for (int i = 0; i <= source.length; i++) {
            if (width < 12 && i == thresholds[width - 9]) {
                width++;
            }
            codes.write(i == source.length ? 257 : source[i] & 255, width);
        }
        return codes.finish();
    }

    /** Applies one filter with optional fixture parameters. / 선택 시험 매개변수로 필터 한 개를 실행한다.
     * @param data encoded test data / 인코딩한 시험 데이터
     * @param name filter name notation / 필터 이름 표기
     * @param parameters predictor dictionary notation or null / 예측 매개변수 표기 또는 null
     * @param limit output allowance / 출력 허용량
     * @return reconstructed bytes / 복원한 바이트
     * @throws IOException on decode failure / 해제 실패 시
     */
    private static byte[] filter(byte[] data, String name, String parameters, int limit) throws IOException {
        return PdfFilters.decode(data, PdfFiltersTest.object(name), PdfFiltersTest.object(parameters), limit);
    }

    /** Asserts the malformed filter fails with the specified diagnostic. / 잘못된 필터가 지정한 진단 메시지를 반환하는지 확인한다.
     * @param data encoded test data / 인코딩한 시험 데이터
     * @param name filter name notation / 필터 이름 표기
     * @param parameters optional filter parameters / 선택 필터 매개변수
     * @param limit decoded byte allowance / 해제 바이트 허용량
     * @param diagnostic expected message fragment / 예상하는 메시지 일부
     * @throws IOException on unexpected failure / 예상 밖의 오류 시
     */
    private static void reject(byte[] data, String name, String parameters, int limit, String diagnostic) throws IOException {
        try {
            filter(data, name, parameters, limit);
            Check.fail("accepts malformed predictor or LZW: " + diagnostic);
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "failure category");
            Check.contains(e.getMessage(), diagnostic, "failure diagnostic");
        }
    }

    /** Fixture writer that appends one high bit at a time. / 상위 비트부터 하나씩 기록하는 시험 입력 작성기. */
    private static final class Codes {
        /** Finished bytes. / 완성한 바이트. */
        private final ByteArrayOutputStream output = new ByteArrayOutputStream();
        /** Partial output byte. / 작성 중인 출력 바이트. */
        private int pending;
        /** Bits already written to the partial byte. / 작성 중인 바이트에 이미 쓴 비트 수. */
        private int length;

        /** Creates an empty code stream. / 빈 코드 스트림을 만든다. */
        Codes() {
        }

        /** Appends a code using the supplied width. / 지정한 너비로 코드를 추가한다.
         * @param code unsigned code / 부호 없는 코드
         * @param width bits to write / 기록할 비트 수
         */
        void write(int code, int width) {
            // 코드의 상위 비트부터 바이트에 모은다.
            for (int bit = width - 1; bit >= 0; bit--) {
                pending = (pending << 1) | ((code >>> bit) & 1);
                if (++length == 8) {
                    output.write(pending);
                    pending = 0;
                    length = 0;
                }
            }
        }

        /** Returns a closed stream with zero-padding at the final byte. / 마지막 바이트를 0으로 채워 완성한 스트림을 반환한다.
         * @return encoded bytes / 인코딩한 바이트
         */
        byte[] finish() {
            if (length != 0) {
                output.write(pending << (8 - length));
            }
            return output.toByteArray();
        }
    }
}
