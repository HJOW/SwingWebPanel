package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.DeflaterOutputStream;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Validates lossless byte filters and the decoded stream budget. / 무손실 바이트 필터와 해제 스트림 예산을 검증한다. */
public final class PdfFiltersTest {

    /** Creates the filter test suite. / 필터 시험 모음을 만든다. */
    public PdfFiltersTest() {
    }

    /** Checks ASCIIHex whitespace, ASCII85 partial groups and repeated-byte runs. / ASCIIHex 공백, ASCII85 부분 그룹과 바이트 반복을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testAsciiAndRunLengthExamples() throws Exception {
        byte[] hex = PdfFilters.decode(bytes("A F 1\0\f0 3>"), object("/ASCIIHexDecode"), null, 3);
        Check.isTrue(Arrays.equals(new byte[] { (byte) 0xAF, 16, 48 }, hex), "odd final hexadecimal digit");
        byte[] ascii85 = PdfFilters.decode(bytes("87cUR D]j7BEbo80~>"), object("/ASCII85Decode"), null, 12);
        Check.equal("Hello world!", new String(ascii85, "US-ASCII"), "complete ASCII85 groups");
        byte[] zeros = PdfFilters.decode(bytes("z!!~>"), object("/A85"), null, 5);
        Check.isTrue(Arrays.equals(new byte[5], zeros), "zero shorthand and short group");
        byte[] runs = { 2, 'A', 'B', 'C', (byte) 254, 'Z', 0, '!', (byte) 128 };
        byte[] literal = PdfFilters.decode(runs, object("/RunLengthDecode"), null, 7);
        Check.equal("ABCZZZ!", new String(literal, "US-ASCII"), "run length literals and repeats");
    }

    /** Checks a Flate stream and an ASCIIHex-to-Flate filter chain with aligned parameters. / Flate와 매개변수를 갖춘 ASCIIHex·Flate 필터 연쇄를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testFlateAndFilterChain() throws Exception {
        byte[] plain = { 117, 0, 37, '\n', (byte) 255 };
        byte[] compressed = deflate(plain);
        byte[] inflated = PdfFilters.decode(compressed, object("/FlateDecode"), object("<< /Predictor 1 >>"), plain.length);
        Check.isTrue(Arrays.equals(plain, inflated), "zlib bytes");
        String text = encodeHex(compressed);
        byte[] combined = PdfFilters.decode(bytes(text), object("[/ASCIIHexDecode /FlateDecode]"),
                object("[null << /Predictor 1 >>]"), plain.length);
        Check.isTrue(Arrays.equals(plain, combined), "decoded size limit applies at the end of the chain");
    }

    /** Checks filtering on a real indirect stream with an indirect Filter value. / 간접 Filter 값을 지정한 실제 간접 스트림의 필터 적용을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testDecodeIndirectStream() throws Exception {
        byte[] original = bytes("Hello PDF stream");
        byte[] compressed = deflate(original);
        PdfFixture fixture = new PdfFixture();
        int payload = fixture.position();
        fixture.append("1 0 obj\n<< /Length " + compressed.length + " /Filter 2 0 R >>\nstream\n");
        fixture.append(compressed);
        fixture.append("\nendstream\nendobj\n");
        int filter = fixture.object(2, 0, "/FlateDecode");
        int xref = fixture.position();
        fixture.append("xref\n0 3\n");
        fixture.row(0, 65535, 'f');
        fixture.row(payload, 0, 'n');
        fixture.row(filter, 0, 'n');
        fixture.append("trailer\n<< /Size 3 /Root 1 0 R >>\n");
        fixture.footer(xref);
        PdfFile file = PdfFile.open(fixture.data());
        try {
            PdfFile.Indirect stream = file.object(new PdfObject.Reference(1, 0));
            Check.isTrue(Arrays.equals(original, file.decodedStream(stream, original.length)), "file resolves indirect Filter");
        } finally {
            file.close();
        }
    }

    /** Checks corrupt endings, unexpected parameters and output expansion. / 잘못된 종료, 예상하지 않은 매개변수와 출력 팽창을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRejectsCorruptOrOversizedStreams() throws Exception {
        PdfException.Kind invalid = PdfException.Kind.INVALID_FORMAT;
        reject(bytes("1234"), "/ASCIIHexDecode", null, 8, invalid);
        reject(bytes("00GG>"), "/ASCIIHexDecode", null, 8, invalid);
        reject(bytes("!~>"), "/ASCII85Decode", null, 8, invalid);
        reject(bytes("!z~>"), "/ASCII85Decode", null, 8, invalid);
        reject(bytes("uuuuu~>"), "/ASCII85Decode", null, 8, invalid);
        reject(new byte[] { 4, 'A' }, "/RunLengthDecode", null, 8, invalid);
        reject(new byte[] { (byte) 129 }, "/RunLengthDecode", null, 8, invalid);
        reject(new byte[] { (byte) 129, 'B', (byte) 128 }, "/RunLengthDecode", null, 127, PdfException.Kind.LIMIT_EXCEEDED);
        reject(bytes("00>"), "[/AHx /Fl]", "[null]", 16, invalid);
        byte[] compressed = deflate(new byte[64 * 1024]);
        reject(Arrays.copyOf(compressed, compressed.length - 1), "/FlateDecode", null, 65536, invalid);
        reject(compressed, "/FlateDecode", null, 4096, PdfException.Kind.LIMIT_EXCEEDED);
        reject(compressed, "/FlateDecode", "<< /Predictor /Wrong >>", 65536, invalid);
    }

    /** Wraps plain bytes in a zlib stream independently of the PDF parser. / PDF 파서와 별도로 원시 바이트를 zlib 스트림으로 감싼다.
     * @param data plain bytes / 압축할 바이트
     * @return compressed bytes / 압축된 바이트
     * @throws IOException on compression failure / 압축 실패 시
     */
    static byte[] deflate(byte[] data) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        DeflaterOutputStream zip = new DeflaterOutputStream(result);
        try {
            zip.write(data);
        } finally {
            zip.close();
        }
        return result.toByteArray();
    }

    /** Generates ASCIIHex fixture input. / ASCIIHex 시험 입력을 만든다.
     * @param data raw bytes / 원시 바이트
     * @return hex spelling with end marker / 종료 표식이 있는 16진 표기
     */
    private static String encodeHex(byte[] data) {
        StringBuilder result = new StringBuilder();
        // 각 바이트를 16진 숫자 두 개로 바꾼다.
        for (byte value : data) {
            result.append(Character.forDigit((value & 0xF0) >>> 4, 16));
            result.append(Character.forDigit(value & 15, 16));
        }
        return result.append('>').toString();
    }

    /** Encodes ASCII test notation. / ASCII 시험 표기를 인코딩한다.
     * @param text ASCII text / ASCII 텍스트
     * @return ASCII bytes / ASCII 바이트
     * @throws IOException when encoding is unavailable / 인코딩을 사용할 수 없을 때
     */
    private static byte[] bytes(String text) throws IOException {
        return text.getBytes("US-ASCII");
    }

    /** Reads a filter declaration from fixture text. / 시험 텍스트에서 필터 선언을 읽는다.
     * @param text PDF object notation / PDF 객체 표기
     * @return decoded object, or null for absent input / 해석한 객체 또는 입력이 없으면 null
     * @throws IOException if the input cannot be parsed / 입력을 해석할 수 없을 때
     */
    private static PdfObject object(String text) throws IOException {
        if (text == null) {
            return null;
        }
        PdfInput input = new PdfInput(bytes(text));
        try {
            return new PdfObjectReader(new PdfLexer(input, 0, input.length())).read();
        } finally {
            input.close();
        }
    }

    /** Confirms the expected stable decoder failure. / 예상한 디코더 실패 종류를 확인한다.
     * @param data encoded test data / 인코딩된 시험 데이터
     * @param filter filter object notation / 필터 객체 표기
     * @param parameters parameter notation or null / 매개변수 표기 또는 null
     * @param limit maximum accepted output size / 허용하는 출력 바이트 한도
     * @param kind expected failure type / 예상한 실패 종류
     * @throws IOException on unexpected input failure / 예상 밖의 입력 실패 시
     */
    private static void reject(byte[] data, String filter, String parameters, int limit, PdfException.Kind kind) throws IOException {
        try {
            PdfFilters.decode(data, object(filter), object(parameters), limit);
            Check.fail("invalid filter stream accepted: " + filter);
        } catch (PdfException e) {
            Check.equal(kind, e.getKind(), "failure category for " + filter);
        }
    }
}
