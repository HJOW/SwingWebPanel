package wasmtest;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/**
 * Tokenizer of the WebAssembly text format (Core §6.2). The source is handled
 * as bytes so quoted strings keep arbitrary {@code \hh} escapes, while atoms
 * are decoded as strict UTF-8. Block comments {@code (; ;)} nest and line
 * comments start with {@code ;;}.
 * <p>
 * WebAssembly 텍스트 형식의 토큰화기(Core §6.2)이다. 원본을 바이트로 다루어
 * 따옴표 문자열의 {@code \hh} 이스케이프를 그대로 보존하고, 원자는 엄격한 UTF-8 로
 * 해독한다. 블록 주석 {@code (; ;)} 은 중첩되고 줄 주석은 {@code ;;} 로 시작한다.
 */
public final class Lexer {
    /** Source bytes. / 원본 바이트. */
    private final byte[] input;

    /** Next byte index. / 다음 바이트 위치. */
    private int position;

    /** One-based current line. / 1부터의 현재 줄. */
    private int line = 1;

    /** One-based current column. / 1부터의 현재 열. */
    private int column = 1;

    /**
     * Creates a lexer over one source.
     * 원본 하나에 대한 토큰화기를 만든다.
     *
     * @param input source bytes
     */
    public Lexer(byte[] input) {
        this.input = input;
    }

    /**
     * Returns the next token.
     * 다음 토큰을 반환한다.
     *
     * @return next token, or EOF at the end / 다음 토큰, 끝이면 EOF
     */
    public Token next() {
        // UTF-8 BOM 이 있으면 건너뛴다.
        if (position == 0 && input.length >= 3 && (input[0] & 0xff) == 0xef
                && (input[1] & 0xff) == 0xbb && (input[2] & 0xff) == 0xbf) {
            position = 3;
        }
        skipSpaceAndComments();
        if (position >= input.length) {
            return new Token(Token.Kind.EOF, null, null, line, column);
        }
        int startLine = line;
        int startColumn = column;
        int current = input[position] & 0xff;
        if (current == '(') {
            position++;
            column++;
            return new Token(Token.Kind.LPAREN, null, null, startLine, startColumn);
        }
        if (current == ')') {
            position++;
            column++;
            return new Token(Token.Kind.RPAREN, null, null, startLine, startColumn);
        }
        if (current == '"') {
            Token token = new Token(Token.Kind.STRING, null, readString(), startLine, startColumn);
            checkBoundary();
            return token;
        }
        Token token = new Token(Token.Kind.ATOM, readAtom(), null, startLine, startColumn);
        checkBoundary();
        return token;
    }

    /**
     * Rejects a token that runs directly into another token without a
     * delimiter. Tokens must be separated by space, parentheses or comments.
     * 구분자 없이 다음 토큰에 바로 이어지는 토큰을 거부한다. 토큰은 공백, 괄호,
     * 주석으로 분리되어야 한다.
     */
    private void checkBoundary() {
        if (position >= input.length) {
            return;
        }
        int next = input[position] & 0xff;
        if (next != ' ' && next != '\t' && next != '\r' && next != '\n'
                && next != '(' && next != ')' && next != ';') {
            throw new WastParseException("Missing space between tokens", line, column);
        }
    }

    /**
     * Skips whitespace, line comments and nested block comments.
     * 공백, 줄 주석, 중첩 블록 주석을 건너뛴다.
     */
    private void skipSpaceAndComments() {
        // 공백이나 주석이 아닌 문자가 나올 때까지 위치를 앞으로 옮긴다.
        while (position < input.length) {
            int current = input[position] & 0xff;
            if (current == ' ' || current == '\t' || current == '\r' || current == '\n') {
                advance();
            } else if (current == ';' && position + 1 < input.length && input[position + 1] == ';') {
                // 줄 주석: LF 또는 CR 까지
                int start = position;
                while (position < input.length && (input[position] & 0xff) != '\n' && (input[position] & 0xff) != '\r') {
                    advance();
                }
                validateComment(start, position);
            } else if (current == '(' && position + 1 < input.length && input[position + 1] == '@') {
                skipAnnotation();
            } else if (current == '(' && position + 1 < input.length && input[position + 1] == ';') {
                skipBlockComment();
            } else {
                return;
            }
        }
    }

    /**
     * Skips one block comment, counting nested openings.
     * 열림 수를 세며 블록 주석 하나를 건너뛴다.
     */
    private void skipBlockComment() {
        int startLine = line;
        int startColumn = column;
        int start = position;
        advance();
        advance();
        int depth = 1;
        // 중첩 깊이가 0 이 될 때까지 블록 주석의 여닫음을 따라간다.
        while (depth > 0) {
            if (position >= input.length) {
                throw new WastParseException("Unterminated block comment", startLine, startColumn);
            }
            int current = input[position] & 0xff;
            if (current == '(' && position + 1 < input.length && input[position + 1] == ';') {
                advance();
                advance();
                depth++;
            } else if (current == ';' && position + 1 < input.length && input[position + 1] == ')') {
                advance();
                advance();
                depth--;
            } else {
                advance();
            }
        }
        validateComment(start, position);
    }

    /**
     * Skips an annotation {@code (@ ... )}, which is lexically treated like a
     * comment, including nested parentheses, strings and comments.
     * 주석처럼 다루는 어노테이션 {@code (@ ... )} 을 건너뛴다. 중첩 괄호, 문자열,
     * 주석을 포함한다.
     */
    private void skipAnnotation() {
        int start = position;
        advance();
        advance();
        int depth = 1;
        // 괄호 깊이가 0 이 될 때까지 어노테이션 내용을 건너뛴다.
        while (depth > 0) {
            if (position >= input.length) {
                throw new WastParseException("Unterminated annotation", line, column);
            }
            int current = input[position] & 0xff;
            if (current == '(' && position + 1 < input.length && input[position + 1] == ';') {
                skipBlockComment();
            } else if (current == '(') {
                depth++;
                advance();
            } else if (current == ')') {
                depth--;
                advance();
            } else if (current == '"') {
                readString();
            } else if (current == ';' && position + 1 < input.length && input[position + 1] == ';') {
                // 어노테이션 안의 줄 주석을 줄 끝까지 넘긴다.
                while (position < input.length && (input[position] & 0xff) != '\n' && (input[position] & 0xff) != '\r') {
                    advance();
                }
            } else {
                advance();
            }
        }
        validateComment(start, position);
    }

    /**
     * Validates that a comment or annotation range is UTF-8.
     * 주석·어노테이션 범위가 UTF-8 인지 확인한다.
     *
     * @param start first byte / 첫 바이트
     * @param end exclusive end / 끝(미포함)
     */
    private void validateComment(int start, int end) {
        try {
            Utf8.decode(input, start, end - start);
        } catch (WastParseException invalid) {
            throw new WastParseException("malformed UTF-8 encoding in comment", line, column);
        }
    }

    /**
     * Reads an atom: a run of non-delimiter bytes decoded as UTF-8.
     * 원자를 읽는다: 구분자가 아닌 바이트 열을 UTF-8 로 해독한다.
     *
     * @return atom text / 원자 텍스트
     */
    private String readAtom() {
        int start = position;
        // 구분 문자를 만날 때까지 원자의 글자를 모은다.
        while (position < input.length) {
            int current = input[position] & 0xff;
            if (current == ' ' || current == '\t' || current == '\r' || current == '\n'
                    || current == '(' || current == ')' || current == '"' || current == ';') {
                break;
            }
            advance();
        }
        if (position == start) {
            throw new WastParseException("Unexpected character", line, column);
        }
        // '$' 바로 뒤에 붙은 문자열은 하나의 이름 토큰이다.
        if (position == start + 1 && input[start] == '$' && position < input.length
                && (input[position] & 0xff) == '"') {
            byte[] name = readString();
            return "$" + Utf8.decode(name, 0, name.length);
        }
        // 원자 바로 뒤에 공백 없이 문자열이 이어지는 것은 허용하지 않는다.
        if (position < input.length && (input[position] & 0xff) == '"') {
            throw new WastParseException("Missing space before string", line, column);
        }
        return decodeUtf8(input, start, position - start);
    }

    /**
     * Reads a quoted string with escapes into raw bytes (Core §6.2).
     * 이스케이프를 포함한 따옴표 문자열을 원시 바이트로 읽는다(Core §6.2).
     *
     * @return decoded bytes / 해독한 바이트
     */
    private byte[] readString() {
        int startLine = line;
        int startColumn = column;
        advance();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // 닫는 따옴표가 나올 때까지 문자열의 바이트를 해독해 모은다.
        while (true) {
            if (position >= input.length) {
                throw new WastParseException("Unterminated string", startLine, startColumn);
            }
            int current = input[position] & 0xff;
            if (current == '"') {
                advance();
                return out.toByteArray();
            }
            if (current == '\\') {
                advance();
                readEscape(out, startLine, startColumn);
            } else if (current < 0x20 || current == 0x7f) {
                throw new WastParseException("Control character in string", line, column);
            } else {
                out.write(current);
                advance();
            }
        }
    }

    /**
     * Reads one escape sequence after the backslash.
     * 역슬래시 뒤의 이스케이프 하나를 읽는다.
     *
     * @param out byte sink / 바이트 출력
     * @param startLine string start line / 문자열 시작 줄
     * @param startColumn string start column / 문자열 시작 열
     */
    private void readEscape(ByteArrayOutputStream out, int startLine, int startColumn) {
        if (position >= input.length) {
            throw new WastParseException("Unterminated escape", startLine, startColumn);
        }
        int escaped = input[position] & 0xff;
        advance();
        if (escaped == 't') {
            out.write('\t');
        } else if (escaped == 'n') {
            out.write('\n');
        } else if (escaped == 'r') {
            out.write('\r');
        } else if (escaped == '"' || escaped == '\'' || escaped == '\\') {
            out.write(escaped);
        } else if (isHex(escaped)) {
            int second = readHex();
            out.write((hexValue(escaped) << 4) | hexValue(second));
        } else if (escaped == 'u') {
            if (position >= input.length || (input[position] & 0xff) != '{') {
                throw new WastParseException("Expected { after \\u", line, column);
            }
            advance();
            int codePoint = 0;
            int digits = 0;
            // 닫는 중괄호까지 16진수 자리를 읽어 코드 포인트를 누적한다.
            while (position < input.length && (input[position] & 0xff) != '}') {
                int digit = input[position] & 0xff;
                if (digit == '_') {
                    // 밑줄은 16진수 사이 구분자로만 허용된다.
                    if (digits == 0 || position + 1 >= input.length || !isHex(input[position + 1] & 0xff)) {
                        throw new WastParseException("Invalid \\u escape", line, column);
                    }
                    advance();
                    continue;
                }
                if (!isHex(digit) || digits >= 6) {
                    throw new WastParseException("Invalid \\u escape", line, column);
                }
                codePoint = (codePoint << 4) | hexValue(digit);
                digits++;
                advance();
            }
            if (position >= input.length || digits == 0
                    || codePoint > 0x10ffff || (codePoint >= 0xd800 && codePoint <= 0xdfff)) {
                throw new WastParseException("Invalid \\u escape", line, column);
            }
            advance();
            writeUtf8(out, codePoint);
        } else {
            throw new WastParseException("Unknown escape", line, column);
        }
    }

    /**
     * Reads one hex digit of a byte escape.
     * 바이트 이스케이프의 16진수 한 자리를 읽는다.
     *
     * @return digit value / 자리 값
     */
    private int readHex() {
        if (position >= input.length || !isHex(input[position] & 0xff)) {
            throw new WastParseException("Expected a hex digit", line, column);
        }
        int digit = input[position] & 0xff;
        advance();
        return digit;
    }

    /**
     * Writes a Unicode code point as UTF-8.
     * 유니코드 코드 포인트를 UTF-8 로 쓴다.
     *
     * @param out byte sink / 바이트 출력
     * @param codePoint code point to write / 쓸 코드 포인트
     */
    private static void writeUtf8(ByteArrayOutputStream out, int codePoint) {
        if (codePoint < 0x80) {
            out.write(codePoint);
        } else if (codePoint < 0x800) {
            out.write(0xc0 | (codePoint >> 6));
            out.write(0x80 | (codePoint & 0x3f));
        } else if (codePoint < 0x10000) {
            out.write(0xe0 | (codePoint >> 12));
            out.write(0x80 | ((codePoint >> 6) & 0x3f));
            out.write(0x80 | (codePoint & 0x3f));
        } else {
            out.write(0xf0 | (codePoint >> 18));
            out.write(0x80 | ((codePoint >> 12) & 0x3f));
            out.write(0x80 | ((codePoint >> 6) & 0x3f));
            out.write(0x80 | (codePoint & 0x3f));
        }
    }

    /**
     * Tells whether a byte is an ASCII hex digit.
     * 바이트가 ASCII 16진수인지 알려 준다.
     *
     * @param value byte / 바이트
     * @return true for 0-9, a-f, A-F / 0-9, a-f, A-F 이면 true
     */
    private static boolean isHex(int value) {
        return (value >= '0' && value <= '9') || (value >= 'a' && value <= 'f') || (value >= 'A' && value <= 'F');
    }

    /**
     * Returns the value of a hex digit.
     * 16진수 한 자리의 값을 반환한다.
     *
     * @param value byte / 바이트
     * @return 0..15
     */
    private static int hexValue(int value) {
        if (value >= '0' && value <= '9') {
            return value - '0';
        }
        if (value >= 'a' && value <= 'f') {
            return value - 'a' + 10;
        }
        return value - 'A' + 10;
    }

    /**
     * Advances one byte and keeps the line and column counters.
     * 한 바이트 진행하고 줄·열 카운터를 갱신한다.
     */
    private void advance() {
        if ((input[position] & 0xff) == '\n') {
            line++;
            column = 1;
        } else {
            column++;
        }
        position++;
    }

    /**
     * Decodes a byte range as strict UTF-8.
     * 바이트 범위를 엄격한 UTF-8 로 해독한다.
     *
     * @param bytes source bytes / 원본 바이트
     * @param offset start / 시작
     * @param length byte count / 바이트 수
     * @return decoded text / 해독한 문자열
     */
    private static String decodeUtf8(byte[] bytes, int offset, int length) {
        return Utf8.decode(bytes, offset, length);
    }
}
