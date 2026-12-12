package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads one direct value at a time, including indirect references. / 간접 참조를 포함해 한 번에 직접 값 하나를 읽는다. */
final class PdfObjectReader {

    /** Largest supported indirect object number. / 지원하는 간접 객체 번호의 최댓값. */
    static final int MAX_OBJECT_NUMBER = 1000000;
    /** Highest unsigned 16-bit generation number. / 부호 없는 16비트 세대 번호 최댓값. */
    static final int MAX_GENERATION = 65535;
    /** Maximum nesting of dictionaries and arrays. / 사전과 배열의 중첩 한도. */
    private static final int MAX_DEPTH = 100;
    /** Maximum number of values in one object. / 한 객체가 포함할 수 있는 값 개수. */
    private static final int MAX_VALUES = 131072;
    /** Maximum encoded size of one direct object. / 직접 객체 한 개의 인코딩된 최대 크기. */
    private static final long MAX_OBJECT_BYTES = 8L * 1024 * 1024;
    /** Maximum length of a numeric spelling before conversion. / 변환하기 전 숫자 표기의 최대 길이. */
    private static final int MAX_NUMBER_CHARS = 128;

    /** Token cursor owned by the file or content reader. / 파일 또는 콘텐츠 해석기가 소유하는 토큰 커서. */
    private final PdfLexer lexer;
    /** Whether this grammar accepts file-level indirect references. / 이 문법에서 파일 수준 간접 참조를 허용하는지 여부. */
    private final boolean indirectReferences;
    /** First byte of the current value. / 현재 값의 첫 바이트. */
    private long begin;
    /** Number of values left in the current object's budget. / 현재 객체가 더 포함할 수 있는 값 개수. */
    private int remaining;

    /** Creates an object reader over a positioned lexer. / 위치를 지정한 렉서에서 객체를 읽는 해석기를 만든다.
     * @param lexer character-level lexer / 바이트 단위 렉서
     */
    PdfObjectReader(PdfLexer lexer) {
        this(lexer, true);
    }

    /** Creates a reader for file objects or the direct operands of a content stream. / 파일 객체 또는 콘텐츠 스트림의 직접 피연산자를 읽는 해석기를 만든다.
     * @param lexer character-level lexer / 바이트 단위 렉서
     * @param indirectReferences true when an integer may begin an indirect reference / 정수가 간접 참조의 시작이 될 수 있으면 true
     */
    PdfObjectReader(PdfLexer lexer, boolean indirectReferences) {
        this.lexer = lexer;
        this.indirectReferences = indirectReferences;
    }

    /** Reads a direct object at the current lexer position. / 렉서의 현재 위치에서 직접 객체를 읽는다.
     * @return parsed PDF value / 해석한 PDF 값
     * @throws IOException on invalid syntax, limit or read failure / 형식·한도·읽기 오류 시
     */
    PdfObject read() throws IOException {
        return read(lexer.next());
    }

    /** Reads a direct object whose first token is already available. / 첫 토큰을 이미 확인한 직접 객체를 읽는다.
     * @param token first token / 첫 토큰
     * @return parsed PDF value / 해석한 PDF 값
     * @throws IOException on invalid syntax, limit or read failure / 형식·한도·읽기 오류 시
     */
    PdfObject read(PdfLexer.Token token) throws IOException {
        begin = token.offset;
        remaining = MAX_VALUES;
        return value(token, 0);
    }

    /** Converts a token into a value and descends into containers as needed. / 토큰을 값으로 바꾸고 컨테이너이면 하위 값을 읽는다.
     * @param token first token of this value / 이 값의 첫 토큰
     * @param depth number of containing objects / 이 값을 감싼 객체의 수
     * @return parsed value / 해석한 값
     * @throws IOException on invalid syntax, limit or read failure / 형식·한도·읽기 오류 시
     */
    private PdfObject value(PdfLexer.Token token, int depth) throws IOException {
        checkSize();
        if (--remaining < 0) {
            throw PdfLexer.limit("PDF object has too many values", token.offset);
        }
        switch (token.type) {
            case INTEGER:
                if (indirectReferences) {
                    return integerOrReference(token);
                }
                return new PdfObject(PdfObject.Type.INTEGER, Long.valueOf(integer(token)));
            case REAL: return new PdfObject(PdfObject.Type.REAL, Double.valueOf(real(token)));
            case NAME: return new PdfObject(PdfObject.Type.NAME, token.text);
            case STRING: return new PdfObject(PdfObject.Type.STRING, token.data);
            case ARRAY_OPEN:
                checkDepth(token, depth);
                return array(depth + 1);
            case DICT_OPEN:
                checkDepth(token, depth);
                return dictionary(depth + 1);
            case WORD:
                if ("null".equals(token.text)) {
                    return PdfObject.NULL;
                }
                if ("true".equals(token.text)) {
                    return PdfObject.TRUE;
                }
                if ("false".equals(token.text)) {
                    return PdfObject.FALSE;
                }
                break;
            default:
                break;
        }
        throw PdfLexer.error("Expected a PDF object", token.offset);
    }

    /** Checks a container against the nesting limit. / 컨테이너를 중첩 한도와 대조한다.
     * @param token opening delimiter / 시작 구분자
     * @param depth number of containers already open / 이미 연 컨테이너의 수
     * @throws PdfException on excessive nesting / 중첩 한도 초과 시
     */
    private static void checkDepth(PdfLexer.Token token, int depth) throws PdfException {
        if (depth == MAX_DEPTH) {
            throw PdfLexer.limit("PDF object nesting limit exceeded", token.offset);
        }
    }

    /** Checks the encoded length of the direct object. / 직접 객체의 인코딩된 길이를 확인한다.
     * @throws PdfException on excessive size / 크기 한도 초과 시
     */
    private void checkSize() throws PdfException {
        if (lexer.position() - begin > MAX_OBJECT_BYTES) {
            throw PdfLexer.limit("PDF direct object exceeds 8 MiB", begin);
        }
    }

    /** Reads array items after their opening delimiter. / 배열 시작 구분자 뒤의 요소를 읽는다.
     * @param depth current nesting depth / 현재 중첩 깊이
     * @return parsed array / 해석한 배열
     * @throws IOException on invalid syntax, limit or read failure / 형식·한도·읽기 오류 시
     */
    private PdfObject array(int depth) throws IOException {
        List<PdfObject> values = new ArrayList<PdfObject>();
        // 닫는 대괄호까지 값을 읽으며 EOF는 값 오류로 처리한다.
        while (true) {
            PdfLexer.Token token = lexer.next();
            if (token.type == PdfLexer.Type.ARRAY_CLOSE) {
                checkSize();
                return PdfObject.array(values);
            }
            values.add(value(token, depth));
        }
    }

    /** Reads name and value pairs after a dictionary opening delimiter. / 사전 시작 구분자 뒤의 이름과 값 쌍을 읽는다.
     * @param depth current nesting depth / 현재 중첩 깊이
     * @return parsed dictionary / 해석한 사전
     * @throws IOException on invalid syntax, limit or read failure / 형식·한도·읽기 오류 시
     */
    private PdfObject dictionary(int depth) throws IOException {
        Map<String, PdfObject> values = new LinkedHashMap<String, PdfObject>();
        // 이름과 값은 짝으로 읽으며 디코딩한 이름이 중복되면 사전을 거부한다.
        while (true) {
            PdfLexer.Token key = lexer.next();
            checkSize();
            if (key.type == PdfLexer.Type.DICT_CLOSE) {
                return PdfObject.dictionary(values);
            }
            if (key.type != PdfLexer.Type.NAME) {
                throw PdfLexer.error("Expected a PDF dictionary name", key.offset);
            }
            if (values.containsKey(key.text)) {
                throw PdfLexer.error("Duplicate PDF dictionary name", key.offset);
            }
            values.put(key.text, value(lexer.next(), depth));
        }
    }

    /** Distinguishes an ordinary integer from the first number of an indirect reference. / 일반 정수와 간접 참조의 첫 번호를 구분한다.
     * @param first integer token / 정수 토큰
     * @return integer or indirect reference / 정수 또는 간접 참조
     * @throws IOException on invalid syntax, limit or read failure / 형식·한도·읽기 오류 시
     */
    private PdfObject integerOrReference(PdfLexer.Token first) throws IOException {
        long mark = lexer.position();
        lexer.skipSpace();
        int next = lexer.peek();
        // 뒤에 정수 후보와 독립된 R이 모두 있을 때만 참조로 확정한다.
        if ((next >= '0' && next <= '9') || next == '+' || next == '-') {
            PdfLexer.Token second = lexer.next();
            if (second.type == PdfLexer.Type.INTEGER) {
                lexer.skipSpace();
                if (lexer.peek() == 'R' && "R".equals(lexer.next().text)) {
                    checkSize();
                    int number = unsigned(first, MAX_OBJECT_NUMBER, "object number");
                    int generation = unsigned(second, MAX_GENERATION, "generation number");
                    if (number == 0) {
                        throw PdfLexer.error("PDF object number must be positive", first.offset);
                    }
                    return new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(number, generation));
                }
            }
        }
        lexer.seek(mark);
        return new PdfObject(PdfObject.Type.INTEGER, Long.valueOf(integer(first)));
    }

    /** Reads an unsigned decimal number within an object index or generation limit. / 객체나 세대 번호의 한도 안에서 부호 없는 십진수를 읽는다.
     * @param token integer token / 정수 토큰
     * @param maximum accepted unsigned maximum / 허용하는 부호 없는 최댓값
     * @param description number's role in a diagnostic / 오류 메시지의 숫자 역할
     * @return checked integer value / 확인한 정수 값
     * @throws PdfException on syntax or limit failures / 형식이나 범위 오류 시
     */
    static int unsigned(PdfLexer.Token token, int maximum, String description) throws PdfException {
        if (token.type != PdfLexer.Type.INTEGER || token.text.charAt(0) == '-' || token.text.charAt(0) == '+') {
            throw PdfLexer.error("Expected unsigned PDF " + description, token.offset);
        }
        long number = integer(token);
        if (number > maximum) {
            throw PdfLexer.limit("PDF " + description + " is out of range", token.offset);
        }
        return (int) number;
    }

    /** Converts a decimal integer spelling without rounding. / 십진 정수 표기를 반올림 없이 변환한다.
     * @param token integer token / 정수 토큰
     * @return signed value / 부호 있는 정수 값
     * @throws PdfException on representation limits / 표현 범위 초과 시
     */
    private static long integer(PdfLexer.Token token) throws PdfException {
        checkNumericLength(token);
        String text = token.text;
        // Java 6의 정수 변환에 넘길 때 양수 부호를 직접 제거한다.
        if (text.charAt(0) == '+') {
            text = text.substring(1);
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw PdfLexer.limit("PDF integer exceeds signed 64-bit range", token.offset);
        }
    }

    /** Converts a decimal real spelling to finite Java arithmetic. / 십진 실수 표기를 Java의 유한 실수 값으로 변환한다.
     * @param token real number token / 실수 토큰
     * @return number value / 실수 값
     * @throws PdfException on representation limits / 표현 범위 초과 시
     */
    private static double real(PdfLexer.Token token) throws PdfException {
        checkNumericLength(token);
        double number = Double.parseDouble(token.text);
        if (Double.isInfinite(number)) {
            throw PdfLexer.limit("PDF real number exceeds double range", token.offset);
        }
        return number;
    }

    /** Bounds conversion work for an attacker-controlled numeric spelling. / 입력이 제어하는 숫자 표기의 변환 작업량을 제한한다.
     * @param token numeric token / 숫자 토큰
     * @throws PdfException on excessive spelling length / 문자 개수 한도 초과 시
     */
    private static void checkNumericLength(PdfLexer.Token token) throws PdfException {
        if (token.text.length() > MAX_NUMBER_CHARS) {
            throw PdfLexer.limit("PDF number has too many digits", token.offset);
        }
    }
}
