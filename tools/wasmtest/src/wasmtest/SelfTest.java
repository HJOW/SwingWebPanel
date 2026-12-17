package wasmtest;

import java.util.ArrayList;
import java.util.List;

/**
 * Self checks of the tool's lexer and parsers. Any failure throws
 * {@link AssertionError}; the developer runs it with {@code --selftest}.
 * 도구의 토큰화기·해석기 자체 검사이다. 실패는 {@link AssertionError} 로 알리며
 * 개발자가 {@code --selftest} 로 실행한다.
 */
public final class SelfTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private SelfTest() {
    }

    /**
     * Runs every self check.
     * 모든 자체 검사를 실행한다.
     */
    public static void run() {
        checkLexer();
        System.out.println("wasmtest self tests OK");
    }

    /** Checks tokens, comments, strings and error cases. / 토큰, 주석, 문자열, 오류 사례를 확인한다. */
    private static void checkLexer() {
        List<Token> tokens = tokens("(module ;; line\n(; nested (; inner ;) ;) (func $f))");
        expectKinds(tokens, new Token.Kind[] { Token.Kind.LPAREN, Token.Kind.ATOM, Token.Kind.LPAREN,
            Token.Kind.ATOM, Token.Kind.ATOM, Token.Kind.RPAREN, Token.Kind.RPAREN, Token.Kind.EOF });
        if (!"module".equals(tokens.get(1).getText()) || !"$f".equals(tokens.get(4).getText())) {
            throw new AssertionError("Lexer atoms");
        }
        Token string = tokens("\"a\\00\\ff\\t\\n\\\"\\\\\\u{1F600}\"").get(0);
        byte[] expected = { 'a', 0, (byte) 0xff, '\t', '\n', '"', '\\',
            (byte) 0xf0, (byte) 0x9f, (byte) 0x98, (byte) 0x80 };
        byte[] actual = string.getBytes();
        if (actual.length != expected.length) {
            throw new AssertionError("String length " + actual.length);
        }
        for (int index = 0; index < expected.length; index++) {
            if (actual[index] != expected[index]) {
                throw new AssertionError("String byte " + index);
            }
        }
        expectLexerError("(; unterminated");
        expectLexerError("\"unterminated");
        expectLexerError("\"\\q\"");
        expectLexerError("\"\u0001\"");
    }

    /** Tokenizes a source completely.
     * 원본을 끝까지 토큰화한다.
     *
     * @param source text / 텍스트
     * @return tokens including EOF / EOF 를 포함한 토큰
     */
    private static List<Token> tokens(String source) {
        Lexer lexer = new Lexer(source.getBytes());
        List<Token> tokens = new ArrayList<Token>();
        while (true) {
            Token token = lexer.next();
            tokens.add(token);
            if (token.isEof()) {
                return tokens;
            }
        }
    }

    /** Compares token kinds.
     * 토큰 종류를 비교한다.
     *
     * @param tokens actual / 실제
     * @param expected expected kinds / 기대 종류
     */
    private static void expectKinds(List<Token> tokens, Token.Kind[] expected) {
        if (tokens.size() != expected.length) {
            throw new AssertionError("Token count " + tokens.size());
        }
        for (int index = 0; index < expected.length; index++) {
            if (tokens.get(index).getKind() != expected[index]) {
                throw new AssertionError("Token kind " + index);
            }
        }
    }

    /** Asserts that tokenizing fails.
     * 토큰화가 실패하는지 확인한다.
     *
     * @param source bad source / 잘못된 원본
     */
    private static void expectLexerError(String source) {
        try {
            tokens(source);
            throw new AssertionError("Bad source accepted: " + source);
        } catch (WastParseException expected) {
            return;
        }
    }
}
