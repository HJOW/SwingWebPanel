package wasmtest;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.binary.ModuleReader;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;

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
        checkNumbers();
        checkNames();
        checkModuleParser();
        System.out.println("wasmtest self tests OK");
    }

    /** Checks text module parsing and binary re-decoding. / 텍스트 모듈 해석과 바이너리 재해석을 확인한다. */
    private static void checkModuleParser() {
        WasmModule empty = decodeModule("(module)");
        if (!empty.getTypes().isEmpty() || !empty.getExports().isEmpty()) {
            throw new AssertionError("Empty module");
        }
        WasmModule one = decodeModule("(module (func))");
        if (one.getTypes().size() != 1 || one.getFunctions().length != 1 || one.getCodes().size() != 1) {
            throw new AssertionError("One function");
        }
        // 같은 인라인 시그니처는 기존 타입을 재사용한다.
        WasmModule reuse = decodeModule("(module (func (param i32) (result i32)) (func (param i32) (result i32)))");
        if (reuse.getTypes().size() != 1 || reuse.getFunctions().length != 2
                || reuse.getFunctions()[0] != 0 || reuse.getFunctions()[1] != 0) {
            throw new AssertionError("Inline type reuse");
        }
        // 인라인 가져오기는 함수 인덱스 공간의 앞부분을 차지한다.
        WasmModule imported = decodeModule("(module (func $a (import \"m\" \"n\")) (func))");
        if (imported.getImports().size() != 1 || !"m".equals(imported.getImports().get(0).getModule())
                || !"n".equals(imported.getImports().get(0).getName())
                || imported.getImports().get(0).getKind() != 0 || imported.getFunctions().length != 1) {
            throw new AssertionError("Inline import");
        }
        // 명시 타입 사용, 내보내기, 시작 함수
        WasmModule typed = decodeModule("(module (type $t (func (param i32))) (func $f (type $t)) (export \"e\" (func $f)) (start $f))");
        if (typed.getTypes().size() != 1 || typed.getTypes().get(0).getParamCount() != 1
                || typed.getStart() != 0 || typed.getExports().size() != 1
                || !"e".equals(typed.getExports().get(0).getName()) || typed.getExports().get(0).getIndex() != 0) {
            throw new AssertionError("Type use, export and start");
        }
        // 인라인 내보내기는 여러 번 올 수 있다.
        WasmModule inlineExports = decodeModule("(module (func $g (export \"x\") (export \"y\")))");
        if (inlineExports.getExports().size() != 2) {
            throw new AssertionError("Inline exports");
        }
        expectModuleError("(module (func (param nope)))");
        expectModuleError("(module (func (type 5)))");
    }

    /** Parses and binary-decodes one module source. / 모듈 원본 하나를 해석하고 바이너리로 재해석한다. */
    private static WasmModule decodeModule(String source) {
        List<Token> all = tokens(source);
        List<Token> withoutEof = new ArrayList<Token>(all.subList(0, all.size() - 1));
        byte[] binary = ModuleParser.parse(new TokenCursor(withoutEof));
        return new ModuleReader(binary).readModule();
    }

    /** Asserts that text module parsing fails. / 텍스트 모듈 해석이 실패하는지 확인한다. */
    private static void expectModuleError(String source) {
        try {
            decodeModule(source);
            throw new AssertionError("Bad module accepted: " + source);
        } catch (WastParseException expected) {
            return;
        }
    }

    /** Checks numeric literal parsing and range errors. / 숫자 리터럴 해석과 범위 오류를 확인한다. */
    private static void checkNumbers() {
        expectI32("42", 42);
        expectI32("-1", -1);
        expectI32("0xffffffff", -1);
        expectI32("4294967295", -1);
        expectI32("1_000", 1000);
        expectI32("+7", 7);
        expectI32Error("0x100000000");
        expectI32Error("-2147483649");
        expectI32Error("");
        expectI64("0xffffffffffffffff", -1L);
        expectI64("-9223372036854775808", Long.MIN_VALUE);
        expectI64Error("18446744073709551616");
        expectF32("0", 0);
        expectF32("-0", 0x80000000);
        expectF32("inf", 0x7f800000);
        expectF32("-inf", 0xff800000);
        expectF32("nan", 0x7fc00000);
        expectF32("-nan", 0xffc00000);
        expectF32("nan:0x1", 0x7f800001);
        expectF32("1.5", Float.floatToRawIntBits(1.5f));
        expectF32("0x1.8p3", Float.floatToRawIntBits(12.0f));
        expectF32Error("nan:0x800000");
        expectF32Error("1e300");
        expectF32Error("1f");
        expectF64("-nan", 0xfff8000000000000L);
        expectF64("nan:0x1", 0x7ff0000000000001L);
        expectF64("0x1.8p3", Double.doubleToRawLongBits(12.0d));
        if (Numbers.parseValueTypeCode("externref") != 0x6f || Numbers.parseValueTypeCode("nope") != -1) {
            throw new AssertionError("Value type codes");
        }
        if (Numbers.parseIndex("0xffffffff") != -1) {
            throw new AssertionError("Index bits");
        }
        expectIndexError("-1");
    }

    /** Checks name registration, numeric indices and unknown or duplicate names. / 이름 등록, 숫자 인덱스, 미정의·중복 이름을 확인한다. */
    private static void checkNames() {
        NameSpace space = new NameSpace();
        if (space.define("$a") != 0 || space.define(null) != 1 || space.define("$c") != 2 || space.define("$later") != 3) {
            throw new AssertionError("Name definition");
        }
        if (space.resolve("$a") != 0 || space.resolve("$c") != 2 || space.resolve("1") != 1
                || space.resolve("$later") != 3 || space.resolve("0x3") != 3) {
            throw new AssertionError("Name resolution");
        }
        expectNameError(space, "$missing");
        try {
            space.define("$a");
            throw new AssertionError("Duplicate name accepted");
        } catch (WastParseException expected) {
            // 중복 이름은 등록 단계에서 실패한다.
        }
    }

    /** Asserts that a name lookup fails. / 이름 조회가 실패하는지 확인한다. */
    private static void expectNameError(NameSpace space, String token) {
        try {
            space.resolve(token);
            throw new AssertionError("Name accepted: " + token);
        } catch (WastParseException expected) {
            return;
        }
    }

    /** Asserts that an i32 literal is rejected. / i32 리터럴이 거부되는지 확인한다. */
    private static void expectI32Error(String text) {
        try {
            Numbers.parseI32(text);
            throw new AssertionError("i32 accepted: " + text);
        } catch (WastParseException expected) {
            return;
        }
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

    /** Compares an i32 literal. / i32 리터럴을 비교한다. */
    private static void expectI32(String text, int expected) {
        if (Numbers.parseI32(text) != expected) {
            throw new AssertionError("i32 " + text);
        }
    }

    /** Asserts that an i64 literal is rejected. / i64 리터럴이 거부되는지 확인한다. */
    private static void expectI64Error(String text) {
        try {
            Numbers.parseI64(text);
            throw new AssertionError("i64 accepted: " + text);
        } catch (WastParseException expected) {
            return;
        }
    }

    /** Compares an i64 literal. / i64 리터럴을 비교한다. */
    private static void expectI64(String text, long expected) {
        if (Numbers.parseI64(text) != expected) {
            throw new AssertionError("i64 " + text);
        }
    }

    /** Asserts that an f32 literal is rejected. / f32 리터럴이 거부되는지 확인한다. */
    private static void expectF32Error(String text) {
        try {
            Numbers.parseF32Bits(text);
            throw new AssertionError("f32 accepted: " + text);
        } catch (WastParseException expected) {
            return;
        }
    }

    /** Compares f32 raw bits. / f32 원시 비트를 비교한다. */
    private static void expectF32(String text, int expected) {
        if (Numbers.parseF32Bits(text) != expected) {
            throw new AssertionError("f32 " + text + " = 0x" + Integer.toHexString(Numbers.parseF32Bits(text)));
        }
    }

    /** Compares f64 raw bits. / f64 원시 비트를 비교한다. */
    private static void expectF64(String text, long expected) {
        if (Numbers.parseF64Bits(text) != expected) {
            throw new AssertionError("f64 " + text);
        }
    }

    /** Asserts that an index literal is rejected. / 인덱스 리터럴이 거부되는지 확인한다. */
    private static void expectIndexError(String text) {
        try {
            Numbers.parseIndex(text);
            throw new AssertionError("Index accepted: " + text);
        } catch (WastParseException expected) {
            return;
        }
    }
}
