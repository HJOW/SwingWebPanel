package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises the file grammar on byte arrays and files under Java 6. / Java 6에서 바이트 배열과 파일의 PDF 객체 문법을 검증한다. */
public final class PdfObjectReaderTest {

    /** Creates the object reader suite. / 객체 해석 시험 모음을 만든다. */
    public PdfObjectReaderTest() {
    }

    /** Checks binary names, nested strings, line endings, hexadecimal strings and objects. / 바이너리 이름·겹괄호 문자열·줄 끝·16진 문자열·객체를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testFileAndMemoryReadTheSameObjects() throws Exception {
        String source = "%PDF-1.7\r% comment\r\n<< /Case#2FKey [/Again /#FF / /case#2fkey null true false \000\t"
                + "-45 +17 .5 -.5 1. +0.75 23 % generation follows\r\n 7 R 1 2] /Text (a(b)c\\(\\)\\\\"
                + "\\162\\12\\8\\777\\q\\n\\r\\t\\b\\f\\\r\nX\\\nY\r\nZ\rW) /Hex <Fa 0\f9 3> >> true";
        byte[] bytes = source.getBytes("ISO-8859-1");
        PdfInput memory = new PdfInput(bytes);
        verifyDocument(memory);
        memory.close();

        File file = File.createTempFile("swingwebpanel-pdf-objects-", ".pdf");
        try {
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(bytes);
            } finally {
                out.close();
            }
            PdfInput disk = PdfInput.open(file);
            try {
                verifyDocument(disk);
                Check.isTrue(Arrays.equals(bytes, disk.bytes(0, bytes.length)), "file range bytes");
            } finally {
                disk.close();
            }
        } finally {
            Check.isTrue(file.delete(), "closed file can be deleted");
        }
    }

    /** Checks the same parsed values from either input source. / 두 입력 소스에서 동일한 값을 읽었는지 검사한다.
     * @param input file or array input / 파일 또는 배열 입력
     * @throws IOException when reading fails / 읽기 실패 시
     */
    private static void verifyDocument(PdfInput input) throws IOException {
        PdfLexer lexer = new PdfLexer(input, 0, input.length());
        PdfObjectReader reader = new PdfObjectReader(lexer);
        Map<String, PdfObject> values = reader.read().entries();
        List<PdfObject> array = values.get("Case/Key").items();
        Check.equal("Again", array.get(0).name(), "name without slash");
        Check.equal(String.valueOf((char) 255), array.get(1).name(), "non-ASCII byte in a name");
        Check.equal("", array.get(2).name(), "empty name");
        Check.equal("case/key", array.get(3).name(), "case and name escapes");
        Check.same(PdfObject.NULL, array.get(4), "explicit null distinct from missing");
        Check.isTrue(array.get(5).booleanValue(), "true");
        Check.isFalse(array.get(6).booleanValue(), "false");
        Check.equal(-45L, array.get(7).integerValue(), "negative integer");
        Check.equal(17L, array.get(8).integerValue(), "positive integer with sign");
        Check.near(0.5, array.get(9).numberValue(), 0, "leading decimal point");
        Check.near(-0.5, array.get(10).numberValue(), 0, "negative decimal");
        Check.near(1, array.get(11).numberValue(), 0, "trailing decimal point");
        Check.near(0.75, array.get(12).numberValue(), 0, "signed decimal");
        Check.equal(23, array.get(13).reference().number, "reference number");
        Check.equal(7, array.get(13).reference().generation, "reference generation");
        Check.equal(1, array.get(14).integerValue(), "ordinary adjacent integer");
        Check.equal(2, array.get(15).integerValue(), "lookahead restored after adjacent integer");
        String literal = "a(b)c()\\r\n8" + (char) 255 + "q\n\r\t\b\fXY\nZ\nW";
        Check.equal(literal, new String(values.get("Text").stringBytes(), "ISO-8859-1"), "literal string bytes");
        byte[] hex = values.get("Hex").stringBytes();
        Check.isTrue(Arrays.equals(new byte[] { (byte) 0xFA, 9, 48 }, hex), "hex string and last-nibble padding");
        hex[0] = 0;
        Check.equal(250, values.get("Hex").stringBytes()[0] & 0xFF, "string bytes are isolated");
        Check.isTrue(reader.read().booleanValue(), "read resumes after the dictionary");
        Check.equal(PdfLexer.Type.END, lexer.next().type, "end marker");
    }

    /** Checks that an input lexer sees only its own range and can rewind within it. / 렉서가 지정 구간만 읽고 그 안에서 돌아갈 수 있는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRangeAndCursorBoundaries() throws Exception {
        PdfInput input = new PdfInput("prior(/hello)trailing".getBytes("US-ASCII"));
        try {
            PdfLexer lexer = new PdfLexer(input, 5, 13);
            PdfLexer.Token string = lexer.next();
            Check.equal(5L, string.offset, "token position");
            Check.equal("/hello", new String(string.data, "US-ASCII"), "range content");
            Check.equal(PdfLexer.Type.END, lexer.next().type, "bounded EOF");
            lexer.seek(5);
            Check.equal(PdfLexer.Type.STRING, lexer.next().type, "restored mark");
            Check.equal(-1, input.at(input.length()), "physical EOF");
            try {
                input.bytes(Long.MAX_VALUE, 9);
                Check.fail("overflowing range was accepted");
            } catch (PdfException e) {
                Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "invalid read range");
            }
        } finally {
            input.close();
        }
        try {
            input.at(0);
            Check.fail("closed input was readable");
        } catch (IOException e) {
            Check.contains(e.getMessage(), "closed", "closed read diagnostic");
        }
    }

    /** Checks malformed tokens and direct structures. / 형식이 잘못된 토큰과 직접 객체를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testRejectsMalformedEncodingsAndObjects() throws Exception {
        String[] invalid = { "(unfinished", "(escape\\", "<123", "<AX>", "/#x0", "/#00", "/bad#",
            "[true", "<< /Name >>", "<< invalid 2 >>", "<< /A 1 /#41 2 >>", "1e3", "True", ".", "+", "0 0 R", "-1 2 R", "1 -2 R" };
        // 실패한 각 입력은 읽기 예외 원인에서 PDF 형식 오류로 구분된다.
        for (String source : invalid) {
            rejection(source, PdfException.Kind.INVALID_FORMAT);
        }
        PdfInput input = new PdfInput("[1 2 RR]".getBytes("US-ASCII"));
        try {
            PdfLexer lexer = new PdfLexer(input, 1, input.length());
            PdfObjectReader reader = new PdfObjectReader(lexer);
            Check.equal(1, reader.read().integerValue(), "operator beginning with R is not a reference");
            Check.equal(2, reader.read().integerValue(), "second reference probe leaves the operator");
            Check.equal("RR", lexer.next().text, "next operator");
        } finally {
            input.close();
        }
    }

    /** Checks allocation, nesting and numeric limits before exposing partial values. / 부분 값을 내보내기 전에 할당·중첩·수치 한도를 검사하는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testTokenAndObjectLimits() throws Exception {
        rejection("1000001 0 R", PdfException.Kind.LIMIT_EXCEEDED);
        rejection("1 65536 R", PdfException.Kind.LIMIT_EXCEEDED);
        rejection("9223372036854775808", PdfException.Kind.LIMIT_EXCEEDED);
        rejection(repeat('[', 101), PdfException.Kind.LIMIT_EXCEEDED);
        rejection(repeat('(', 101), PdfException.Kind.LIMIT_EXCEEDED);
        rejection("/" + repeat('a', 1024 * 1024 + 1), PdfException.Kind.LIMIT_EXCEEDED);
    }

    /** Constructs a repeatable large or deeply nested input. / 반복 가능한 큰 입력이나 깊게 중첩된 입력을 만든다.
     * @param c repeated character / 반복할 문자
     * @param length repetition count / 반복 횟수
     * @return generated text / 생성한 텍스트
     */
    private static String repeat(char c, int length) {
        char[] text = new char[length];
        Arrays.fill(text, c);
        return new String(text);
    }

    /** Confirms the stable failure category for an object string. / 객체 문자열에서 일정한 실패 종류를 확인한다.
     * @param source input string / 입력 문자열
     * @param expected expected failure kind / 기대한 실패 종류
     * @throws IOException on unexpected input failure / 예상하지 않은 입력 오류 시
     */
    private static void rejection(String source, PdfException.Kind expected) throws IOException {
        PdfInput input = new PdfInput(source.getBytes("US-ASCII"));
        try {
            new PdfObjectReader(new PdfLexer(input, 0, input.length())).read();
            Check.fail("invalid PDF input was accepted, length = " + source.length());
        } catch (PdfException e) {
            Check.equal(expected, e.getKind(), "failure after " + source.substring(0, Math.min(24, source.length())));
            Check.contains(e.getMessage(), "byte", "failure includes a byte offset");
        } finally {
            input.close();
        }
    }
}
