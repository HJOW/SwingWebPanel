package wasmtest;

import java.util.List;

/**
 * Cursor over a token list with the small look-ahead and expectation helpers
 * used by the text parsers.
 * 토큰 목록 위의 커서이다. 텍스트 해석기가 쓰는 작은 미리보기와 기대 도우미를 제공한다.
 */
public final class TokenCursor {
    /** Token source. / 토큰 원본. */
    private final List<Token> tokens;

    /** Index of the next token. / 다음 토큰 위치. */
    private int position;

    /**
     * Creates a cursor at the start of a list.
     * 목록의 처음에서 커서를 만든다.
     *
     * @param tokens tokens / 토큰
     */
    public TokenCursor(List<Token> tokens) {
        this.tokens = tokens;
    }

    /**
     * Returns the next token without consuming it.
     * 소비하지 않고 다음 토큰을 반환한다.
     *
     * @return next token / 다음 토큰
     */
    public Token peek() {
        return tokens.get(position);
    }

    /**
     * Consumes and returns the next token.
     * 다음 토큰을 소비해 반환한다.
     *
     * @return consumed token / 소비한 토큰
     */
    public Token next() {
        return tokens.get(position++);
    }

    /**
     * Tells whether the next token is an atom with the given text.
     * 다음 토큰이 주어진 텍스트의 원자인지 알려 준다.
     *
     * @param text expected atom / 기대 원자
     * @return true on a match / 일치하면 true
     */
    public boolean atAtom(String text) {
        Token token = peek();
        return token.getKind() == Token.Kind.ATOM && text.equals(token.getText());
    }

    /**
     * Tells whether the next token is an opening parenthesis.
     * 다음 토큰이 여는 괄호인지 알려 준다.
     *
     * @return true for {@code (} / {@code (} 이면 true
     */
    public boolean atLparen() {
        return peek().getKind() == Token.Kind.LPAREN;
    }

    /**
     * Tells whether the next token is a closing parenthesis.
     * 다음 토큰이 닫는 괄호인지 알려 준다.
     *
     * @return true for {@code )} / {@code )} 이면 true
     */
    public boolean atRparen() {
        return peek().getKind() == Token.Kind.RPAREN;
    }

    /**
     * Tells whether the next token is an atom that is not one of the given
     * keywords.
     * 다음 토큰이 주어진 키워드가 아닌 원자인지 알려 준다.
     *
     * @param keywords excluded keywords / 제외할 키워드
     * @return true when an atom remains / 원자가 남았으면 true
     */
    public boolean atOtherAtom(String... keywords) {
        Token token = peek();
        if (token.getKind() != Token.Kind.ATOM) {
            return false;
        }
        for (int index = 0; index < keywords.length; index++) {
            if (keywords[index].equals(token.getText())) {
                return false;
            }
        }
        return true;
    }

    /**
     * Consumes an opening parenthesis.
     * 여는 괄호를 소비한다.
     */
    public void expectLparen() {
        Token token = next();
        if (token.getKind() != Token.Kind.LPAREN) {
            fail(token, "expected (");
        }
    }

    /**
     * Consumes a closing parenthesis.
     * 닫는 괄호를 소비한다.
     */
    public void expectRparen() {
        Token token = next();
        if (token.getKind() != Token.Kind.RPAREN) {
            fail(token, "expected )");
        }
    }

    /**
     * Consumes an atom with the given text.
     * 주어진 텍스트의 원자를 소비한다.
     *
     * @param text expected atom / 기대 원자
     */
    public void expectAtom(String text) {
        Token token = next();
        if (token.getKind() != Token.Kind.ATOM || !text.equals(token.getText())) {
            fail(token, "expected " + text);
        }
    }

    /**
     * Consumes and returns any atom.
     * 아무 원자나 소비해 반환한다.
     *
     * @return atom text / 원자 텍스트
     */
    public String expectAtomValue() {
        Token token = next();
        if (token.getKind() != Token.Kind.ATOM) {
            fail(token, "expected a word");
        }
        return token.getText();
    }

    /**
     * Consumes and returns an atom, joining {@code $} with a following quoted
     * name into one identifier token.
     * 원자를 소비해 반환하며, {@code $} 뒤에 따옴표 이름이 오면 하나의 이름 토큰으로
     * 합친다.
     *
     * @return atom text or joined identifier / 원자 텍스트 또는 합친 이름
     */
    public String expectAtomOrQuotedId() {
        String atom = expectAtomValue();
        if (atom.startsWith("$")) {
            String name = atom;
            if ("$".equals(atom) && peek().getKind() == Token.Kind.STRING) {
                byte[] bytes = expectString();
                name = "$" + Utf8.decode(bytes, 0, bytes.length);
            }
            if ("$".equals(name)) {
                throw new WastParseException("empty identifier", peek().getLine(), peek().getColumn());
            }
            return name;
        }
        return atom;
    }

    /**
     * Consumes and returns a quoted string.
     * 따옴표 문자열을 소비해 반환한다.
     *
     * @return decoded bytes / 해독한 바이트
     */
    public byte[] expectString() {
        Token token = next();
        if (token.getKind() != Token.Kind.STRING) {
            fail(token, "expected a string");
        }
        return token.getBytes();
    }

    /**
     * Tells whether the next tokens start {@code ( keyword}.
     * 다음 토큰이 {@code ( keyword} 로 시작하는지 알려 준다.
     *
     * @param keyword field keyword / 필드 키워드
     * @return true on a match / 일치하면 true
     */
    public boolean atLparenAtom(String keyword) {
        Token first = peek();
        if (first.getKind() != Token.Kind.LPAREN || position + 1 >= tokens.size()) {
            return false;
        }
        Token second = tokens.get(position + 1);
        return second.getKind() == Token.Kind.ATOM && keyword.equals(second.getText());
    }

    /**
     * Consumes {@code ( keyword} when present.
     * 있으면 {@code ( keyword} 를 소비한다.
     *
     * @param keyword field keyword / 필드 키워드
     * @return true when consumed / 소비했으면 true
     */
    public boolean acceptLparenAtom(String keyword) {
        if (!atLparenAtom(keyword)) {
            return false;
        }
        next();
        next();
        return true;
    }

    /**
     * Returns the current token position.
     * 현재 토큰 위치를 반환한다.
     *
     * @return position index / 위치 인덱스
     */
    public int position() {
        return position;
    }

    /**
     * Resets the cursor and skips one balanced parenthesized command.
     * 커서를 되돌리고 괄호가 맞는 명령 하나를 건너뛴다.
     *
     * @param start position of the command's opening parenthesis / 명령 여는 괄호의 위치
     */
    public void recover(int start) {
        position = start;
        int depth = 0;
        do {
            Token token = next();
            if (token.getKind() == Token.Kind.LPAREN) {
                depth++;
            } else if (token.getKind() == Token.Kind.RPAREN) {
                depth--;
            }
        } while (depth > 0 && !peek().isEof());
    }

    /**
     * Reports a parse failure at a token.
     * 토큰 위치에서 해석 실패를 보고한다.
     *
     * @param token offending token / 문제 토큰
     * @param message reason / 이유
     */
    public static void fail(Token token, String message) {
        throw new WastParseException(message + " but found " + token, token.getLine(), token.getColumn());
    }
}
