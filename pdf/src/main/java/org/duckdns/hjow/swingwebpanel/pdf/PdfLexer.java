package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;

/** Reads PDF lexical tokens within a fixed byte range. / 지정한 바이트 구간에서 PDF 어휘 토큰을 읽는다. */
final class PdfLexer {

    /** Token types shared by file objects and content operations. / 파일 객체와 콘텐츠 연산이 공유하는 토큰 종류. */
    enum Type {
        /** End of the lexical range. / 어휘 분석 구간의 끝. */
        END,
        /** PDF integer spelling. / PDF 정수 표기. */
        INTEGER,
        /** PDF decimal real spelling. / PDF 십진 실수 표기. */
        REAL,
        /** Slash-prefixed name with decoded # escapes. / 번호 기호 이스케이프를 해석한 슬래시 이름. */
        NAME,
        /** Literal or hexadecimal byte string. / 리터럴 또는 16진 바이트 문자열. */
        STRING,
        /** Array opening bracket. / 배열 시작 괄호. */
        ARRAY_OPEN,
        /** Array closing bracket. / 배열 끝 괄호. */
        ARRAY_CLOSE,
        /** Dictionary opening delimiter. / 사전 시작 구분자. */
        DICT_OPEN,
        /** Dictionary closing delimiter. / 사전 끝 구분자. */
        DICT_CLOSE,
        /** Keyword, operator or reserved delimiter. / 키워드, 연산자 또는 예약 구분자. */
        WORD
    }

    /** A token and the input offset where it begins. / 토큰과 입력에서 시작하는 바이트 오프셋. */
    static final class Token {
        /** Lexical classification. / 어휘 종류. */
        final Type type;
        /** First input byte of this token. / 이 토큰의 첫 입력 바이트. */
        final long offset;
        /** Name bytes represented as characters, or the spelling of a keyword or number. / 이름의 바이트를 문자로 옮긴 값 또는 키워드·숫자의 표기. */
        final String text;
        /** Decoded bytes only for a string token. / 문자열 토큰에서만 쓰는 해석한 바이트. */
        final byte[] data;

        /**
         * Creates a token with the applicable payload.
         * 해당하는 값을 담은 토큰을 만든다.
         * @param type lexical type / 어휘 종류
         * @param offset first byte offset / 첫 바이트 오프셋
         * @param text name or regular spelling, if applicable / 이름 또는 일반 표기
         * @param data decoded string bytes, if applicable / 해석한 문자열 바이트
         */
        Token(Type type, long offset, String text, byte[] data) {
            this.type = type;
            this.offset = offset;
            this.text = text;
            this.data = data;
        }
    }

    /** Bijective mapping of PDF name and keyword bytes to characters. / PDF 이름과 키워드의 바이트를 문자에 일대일로 대응하는 문자셋. */
    private static final Charset BYTE_CHARSET = Charset.forName("ISO-8859-1");
    /** Maximum bytes in one literal, hex string, name or regular token. / 리터럴·16진 문자열·이름·일반 토큰의 최대 바이트 수. */
    private static final int MAX_TOKEN_BYTES = 1024 * 1024;
    /** Maximum unmatched parentheses in a literal string. / 리터럴 문자열에서 짝을 기다리는 괄호의 최대 개수. */
    private static final int MAX_STRING_DEPTH = 100;
    /** Maximum contiguous comment and whitespace span skipped in normal token parsing. / 일반 토큰 해석에서 연속해서 건너뛸 주석과 공백의 최대 범위. */
    private static final long MAX_SPACE_BYTES = 8L * 1024 * 1024;

    /** Random-access PDF input. / 임의 접근을 제공하는 PDF 입력. */
    private final PdfInput input;
    /** First byte in the lexical range. / 어휘 분석 구간의 첫 바이트. */
    private final long start;
    /** First byte beyond the lexical range. / 어휘 분석 구간 다음의 첫 바이트. */
    private final long end;
    /** Next byte to read. / 다음에 읽을 바이트 오프셋. */
    private long offset;

    /**
     * Starts a lexer over a document or one bounded region such as an object stream.
     * 문서 전체 또는 객체 스트림 같은 제한 구간에서 어휘 분석을 시작한다.
     * @param input byte source / 바이트 입력
     * @param start first offset / 시작 오프셋
     * @param end exclusive end offset / 끝 다음 오프셋
     * @throws PdfException if the interval is invalid / 구간이 잘못되었을 때
     */
    PdfLexer(PdfInput input, long start, long end) throws PdfException {
        if (start < 0 || end < start || end > input.length()) {
            throw new PdfException(PdfException.Kind.INVALID_FORMAT, "Invalid PDF lexer range at byte " + start);
        }
        this.input = input;
        this.start = start;
        this.end = end;
        this.offset = start;
    }

    /** Returns the next byte offset. / 다음 바이트 오프셋을 반환한다.
     * @return current offset / 현재 오프셋
     */
    long position() {
        return offset;
    }

    /** Restores a mark or jumps to an offset inside the lexical range. / 분석 구간에서 표시한 위치로 돌아가거나 지정 오프셋으로 이동한다.
     * @param position requested offset / 이동할 오프셋
     * @throws PdfException if the offset is outside the range / 구간 밖의 오프셋이면
     */
    void seek(long position) throws PdfException {
        if (position < start || position > end) {
            throw error("PDF lexer position is out of range", position);
        }
        offset = position;
    }

    /** Inspects one byte without advancing. / 위치를 바꾸지 않고 바이트 하나를 확인한다.
     * @return unsigned byte or -1 / 부호 없는 바이트 또는 -1
     * @throws IOException on input failure / 입력 실패 시
     */
    int peek() throws IOException {
        return offset == end ? -1 : input.at(offset);
    }

    /** Reads one byte and advances when available. / 바이트를 읽고 EOF가 아니면 다음 위치로 이동한다.
     * @return unsigned byte or -1 / 부호 없는 바이트 또는 -1
     * @throws IOException on input failure / 입력 실패 시
     */
    int read() throws IOException {
        int c = peek();
        if (c >= 0) {
            offset++;
        }
        return c;
    }

    /** Skips PDF white space and percent comments. / PDF 공백과 백분율 기호 주석을 건너뛴다.
     * @throws IOException on input failure / 입력 실패 시
     */
    void skipSpace() throws IOException {
        long begin = offset;
        // 공백과 주석이 연속으로 이어져도 다음 유효 바이트까지 건너뛴다.
        while (true) {
            int c = peek();
            if (isSpace(c)) {
                offset++;
            } else if (c == '%') {
                // 주석은 LF와 CR 중 먼저 나온 줄 끝으로 종료된다.
                do {
                    c = read();
                    checkSpaceLength(begin);
                } while (c >= 0 && c != '\r' && c != '\n');
            } else {
                return;
            }
            checkSpaceLength(begin);
        }
    }

    /** Bounds a whitespace or comment run without allocating it. / 공백이나 주석 데이터를 할당하지 않고 길이를 제한한다.
     * @param begin first byte skipped / 건너뛴 첫 바이트
     * @throws PdfException if the lexical gap is too long / 어휘 사이 공백 구간이 너무 길 때
     */
    private void checkSpaceLength(long begin) throws PdfException {
        if (offset - begin > MAX_SPACE_BYTES) {
            throw limit("PDF token spacing exceeds 8 MiB", begin);
        }
    }

    /** Reads the next logical token. / 다음 어휘 토큰을 읽는다.
     * @return token, including an end token at EOF / 토큰 또는 EOF일 때 끝 토큰
     * @throws IOException on malformed tokens or input failure / 잘못된 토큰 또는 입력 실패 시
     */
    Token next() throws IOException {
        PdfInput.checkInterrupted();
        skipSpace();
        long begin = offset;
        int first = read();
        switch (first) {
            case -1: return new Token(Type.END, begin, null, null);
            case '[': return new Token(Type.ARRAY_OPEN, begin, null, null);
            case ']': return new Token(Type.ARRAY_CLOSE, begin, null, null);
            case '/': return new Token(Type.NAME, begin, name(begin), null);
            case '(': return new Token(Type.STRING, begin, null, literal(begin));
            case '<':
                // 겹화살괄호는 사전이고, 홑화살괄호는 16진 문자열이다.
                if (peek() == '<') {
                    offset++;
                    return new Token(Type.DICT_OPEN, begin, null, null);
                }
                return new Token(Type.STRING, begin, null, hexString(begin));
            case '>':
                if (peek() == '>') {
                    offset++;
                    return new Token(Type.DICT_CLOSE, begin, null, null);
                }
                return new Token(Type.WORD, begin, ">", null);
            case ')': case '{': case '}':
                return new Token(Type.WORD, begin, String.valueOf((char) first), null);
            default:
                String text = regular(begin, first);
                return new Token(numberType(text), begin, text, null);
        }
    }

    /** Decodes a slash-prefixed PDF name. / 슬래시 뒤 PDF 이름을 해석한다.
     * @param begin initial slash offset / 시작 슬래시의 오프셋
     * @return name without the slash / 슬래시를 제외한 이름
     * @throws IOException on invalid escapes or input failure / 이스케이프 오류 또는 입력 실패 시
     */
    private String name(long begin) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        // 이름 토큰은 다음 공백이나 구분자 앞에서 끝난다.
        while (!endsRegular(peek())) {
            int c = read();
            if (c == '#') {
                int high = hex(read());
                int low = hex(read());
                if (high < 0 || low < 0 || (high == 0 && low == 0)) {
                    throw error("Invalid PDF name escape", offset - 2);
                }
                c = (high << 4) | low;
            }
            append(result, c, begin);
        }
        return new String(result.toByteArray(), BYTE_CHARSET);
    }

    /** Reads a parenthesized string, applying PDF escape and line rules. / PDF 이스케이프와 줄 규칙을 적용해 괄호 문자열을 읽는다.
     * @param begin opening parenthesis offset / 시작 괄호 오프셋
     * @return decoded string bytes / 해석한 문자열 바이트
     * @throws IOException on truncation, limit, or input failure / 잘림·한도·입력 오류 시
     */
    private byte[] literal(long begin) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        int depth = 1;
        // 겹치는 괄호는 내용으로 보존하고 가장 바깥 닫는 괄호에서 반환한다.
        while (true) {
            int c = read();
            if (c < 0) {
                throw error("Unterminated PDF literal string", begin);
            }
            if (c == '(') {
                if (++depth > MAX_STRING_DEPTH) {
                    throw limit("PDF string nesting limit exceeded", begin);
                }
            } else if (c == ')') {
                if (--depth == 0) {
                    return result.toByteArray();
                }
            } else if (c == '\\') {
                c = escapedByte(begin);
                if (c < 0) {
                    continue;
                }
            } else if (c == '\r') {
                // 원문의 CR과 CRLF를 모두 LF 한 개로 바꾼다.
                if (peek() == '\n') {
                    offset++;
                }
                c = '\n';
            }
            append(result, c, begin);
        }
    }

    /** Reads the character following a literal string backslash. / 리터럴 문자열에서 역슬래시 뒤 바이트를 해석한다.
     * @param begin string start offset / 문자열 시작 오프셋
     * @return escaped byte, or -1 for a line continuation / 이스케이프 바이트 또는 줄 연결이면 -1
     * @throws IOException on truncation or input failure / 잘림 또는 입력 실패 시
     */
    private int escapedByte(long begin) throws IOException {
        int c = read();
        switch (c) {
            case -1: throw error("Unterminated PDF string escape", begin);
            case 'n': return '\n';
            case 'r': return '\r';
            case 't': return '\t';
            case 'b': return '\b';
            case 'f': return '\f';
            case '\r':
                if (peek() == '\n') {
                    offset++;
                }
                return -1;
            case '\n': return -1;
            default:
                if (c < '0' || c > '7') {
                    return c;
                }
                int value = c - '0';
                // 시작한 8진 이스케이프는 총 세 자리까지만 읽는다.
                for (int i = 0; i < 2; i++) {
                    int digit = peek();
                    if (digit < '0' || digit > '7') {
                        break;
                    }
                    offset++;
                    value = (value << 3) | (digit - '0');
                }
                return value & 0xFF;
        }
    }

    /** Reads a hexadecimal string, zero-padding a final odd digit. / 16진 문자열을 읽고 홀수 자릿수의 마지막 바이트를 0으로 채운다.
     * @param begin opening delimiter offset / 시작 구분자 오프셋
     * @return decoded string bytes / 해석한 문자열 바이트
     * @throws IOException on invalid hex syntax or input failure / 16진 표기 오류나 입력 실패 시
     */
    private byte[] hexString(long begin) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        int high = -1;
        // 공백을 제외하고 두 16진 숫자씩 바이트로 묶는다.
        while (true) {
            int c = read();
            if (c == '>') {
                if (high >= 0) {
                    append(result, high << 4, begin);
                }
                return result.toByteArray();
            }
            if (isSpace(c)) {
                continue;
            }
            int digit = hex(c);
            if (digit < 0) {
                throw error(c < 0 ? "Unterminated PDF hex string" : "Invalid PDF hex string digit", offset - 1);
            }
            if (high < 0) {
                high = digit;
            } else {
                append(result, (high << 4) | digit, begin);
                high = -1;
            }
        }
    }

    /** Reads contiguous regular bytes such as an operator or number. / 연속한 일반 바이트의 연산자나 숫자를 읽는다.
     * @param begin first byte offset / 첫 바이트 오프셋
     * @param first already consumed byte / 이미 읽은 첫 바이트
     * @return byte-preserving token spelling / 바이트를 보존한 토큰 표기
     * @throws IOException on limit or input failure / 한도 또는 입력 오류 시
     */
    private String regular(long begin, int first) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.write(first);
        // 공백이나 구분자는 다음 토큰 해석을 위해 남긴다.
        while (!endsRegular(peek())) {
            append(result, read(), begin);
        }
        return new String(result.toByteArray(), BYTE_CHARSET);
    }

    /** Classifies decimal numeric spellings and leaves other regular tokens as words. / 십진 숫자의 표기를 분류하고 나머지는 일반 토큰으로 둔다.
     * @param text token spelling / 토큰 표기
     * @return integer, real, or word / 정수, 실수 또는 일반 토큰
     */
    private static Type numberType(String text) {
        char first = text.charAt(0);
        int start = first == '+' || first == '-' ? 1 : 0;
        boolean point = false;
        boolean digit = false;
        // 부호 다음에 소수점 하나와 십진 숫자 한 개 이상을 허용한다.
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') {
                digit = true;
            } else if (c == '.' && !point) {
                point = true;
            } else {
                return Type.WORD;
            }
        }
        if (!digit) {
            return Type.WORD;
        }
        return point ? Type.REAL : Type.INTEGER;
    }

    /** Tests the six PDF white-space byte values. / PDF 공백 바이트 여섯 종류에 해당하는지 검사한다.
     * @param c byte or -1 / 바이트 또는 -1
     * @return true for PDF white space / PDF 공백이면 true
     */
    static boolean isSpace(int c) {
        return c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32;
    }

    /** Tests whether a byte ends a regular token or name. / 일반 토큰 또는 이름을 끝내는 바이트인지 검사한다.
     * @param c byte or -1 / 바이트 또는 -1
     * @return true at a delimiter, white space or EOF / 구분자·공백·EOF면 true
     */
    private static boolean endsRegular(int c) {
        return c < 0 || isSpace(c) || "()<>[]{}/%".indexOf(c) >= 0;
    }

    /** Converts an ASCII hexadecimal byte to its value. / ASCII 16진 숫자 바이트를 값으로 바꾼다.
     * @param c byte or -1 / 바이트 또는 -1
     * @return hexadecimal digit value, or -1 / 16진 숫자 값 또는 -1
     */
    static int hex(int c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        return -1;
    }

    /** Appends one decoded byte after checking the token size. / 토큰 크기 한도를 확인한 뒤 해석한 바이트 하나를 추가한다.
     * @param result accumulated token bytes / 누적한 토큰 바이트
     * @param value next byte / 다음 바이트
     * @param begin token start offset / 토큰 시작 오프셋
     * @throws PdfException when the token is too large / 토큰이 너무 클 때
     */
    private static void append(ByteArrayOutputStream result, int value, long begin) throws PdfException {
        if (result.size() == MAX_TOKEN_BYTES) {
            throw limit("PDF token exceeds 1 MiB", begin);
        }
        result.write(value);
    }

    /** Creates an offset-specific format failure. / 오프셋을 포함한 형식 오류를 만든다.
     * @param message description of the invalid syntax / 잘못된 표기 설명
     * @param offset relevant byte offset / 관련 바이트 오프셋
     * @return format failure / 형식 오류
     */
    static PdfException error(String message, long offset) {
        return new PdfException(PdfException.Kind.INVALID_FORMAT, message + " at byte " + offset);
    }

    /** Creates an offset-specific limit failure. / 오프셋을 포함한 한도 오류를 만든다.
     * @param message description of the limit / 한도 설명
     * @param offset relevant byte offset / 관련 바이트 오프셋
     * @return limit failure / 한도 오류
     */
    static PdfException limit(String message, long offset) {
        return new PdfException(PdfException.Kind.LIMIT_EXCEEDED, message + " at byte " + offset);
    }
}
