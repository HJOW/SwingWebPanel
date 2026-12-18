package wasmtest;

/**
 * One lexical token of a .wast source: an opening or closing parenthesis, an
 * atom (keyword, number or name), a quoted string carrying raw bytes, or the
 * end of input.
 * .wast 원본의 어휘 토큰 하나이다: 여는·닫는 괄호, 원자(키워드·숫자·이름), 원시
 * 바이트를 담는 따옴표 문자열, 입력 끝 중 하나다.
 */
public final class Token {
    /** Token kinds of the WebAssembly text format (Core §6.2). / WebAssembly 텍스트 형식의 토큰 종류(Core §6.2). */
    public enum Kind {
        /** {@code (} opening parenthesis / 여는 괄호. */
        LPAREN,
        /** {@code )} closing parenthesis / 닫는 괄호. */
        RPAREN,
        /** Keyword, number or identifier. / 키워드·숫자·식별자. */
        ATOM,
        /** Quoted string with decoded bytes. / 해독한 바이트를 담은 따옴표 문자열. */
        STRING,
        /** End of input. / 입력 끝. */
        EOF
    }

    /** Token kind. / 토큰 종류. */
    private final Kind kind;

    /** Atom text for {@link Kind#ATOM}, else null. / {@link Kind#ATOM} 의 텍스트, 아니면 null. */
    private final String text;

    /** Decoded bytes for {@link Kind#STRING}, else null. / {@link Kind#STRING} 의 해독 바이트, 아니면 null. */
    private final byte[] bytes;

    /** One-based source line. / 1부터의 원본 줄. */
    private final int line;

    /** One-based source column. / 1부터의 원본 열. */
    private final int column;

    /**
     * Creates a token.
     * 토큰을 만든다.
     *
     * @param kind token kind / 토큰 종류
     * @param text atom text or null / 원자 텍스트 또는 null
     * @param bytes string bytes or null / 문자열 바이트 또는 null
     * @param line source line / 원본 줄
     * @param column source column / 원본 열
     */
    Token(Kind kind, String text, byte[] bytes, int line, int column) {
        this.kind = kind;
        this.text = text;
        this.bytes = bytes;
        this.line = line;
        this.column = column;
    }

    /**
     * Returns the token kind.
     * 토큰 종류를 반환한다.
     *
     * @return kind / 종류
     */
    public Kind getKind() {
        return kind;
    }

    /**
     * Returns the atom text.
     * 원자 텍스트를 반환한다.
     *
     * @return text or null / 텍스트 또는 null
     */
    public String getText() {
        return text;
    }

    /**
     * Returns a copy of the string bytes.
     * 문자열 바이트의 복사본을 반환한다.
     *
     * @return bytes or null / 바이트 또는 null
     */
    public byte[] getStringBytes() {
        return bytes == null ? null : bytes.clone();
    }

    /**
     * Returns the source line.
     * 원본 줄을 반환한다.
     *
     * @return line / 줄
     */
    public int getLine() {
        return line;
    }

    /**
     * Returns the source column.
     * 원본 열을 반환한다.
     *
     * @return column / 열
     */
    public int getColumn() {
        return column;
    }

    /**
     * Tells whether this is an end-of-input token.
     * 입력 끝 토큰인지 알려 준다.
     *
     * @return true for EOF / EOF 이면 true
     */
    public boolean isEof() {
        return kind == Kind.EOF;
    }

    /**
     * Formats the token for diagnostics.
     * 진단을 위해 토큰을 문자열로 나타낸다.
     *
     * @return text / 문자열
     */
    public String toString() {
        if (kind == Kind.ATOM) {
            return text;
        }
        if (kind == Kind.STRING) {
            return "string(" + bytes.length + " bytes)";
        }
        return kind.toString();
    }
}
