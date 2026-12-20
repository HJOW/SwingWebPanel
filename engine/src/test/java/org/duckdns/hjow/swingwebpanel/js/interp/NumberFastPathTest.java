package org.duckdns.hjow.swingwebpanel.js.interp;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsOptimizations;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks the Number operator fast path (plan item P66-02-b): every operator gives the same result with and without the
 * fast paths for a grid of boundary numbers, and operands of other types still take the general path.
 * <p>
 * Number 연산자 빠른 경로를 확인한다(계획 항목 P66-02-b): 경계 값들의 모든 조합에서 각 연산자가 빠른 경로를 켠 설정과 끈 설정에서
 * 같은 결과를 내고, 다른 형식의 피연산자는 여전히 일반 경로를 탄다.
 */
public class NumberFastPathTest {

    /**
     * Script prelude: the boundary numbers and a formatter that tells -0 from 0.
     * <p>
     * 스크립트 머리말: 경계 값 목록과 -0 과 0 을 구분하는 서식 함수.
     */
    private static final String PRELUDE = "var V = [0, -0, 1, -1, 0.5, -0.5, NaN, Infinity, -Infinity, 3, 31, 32, 33, 255.9, -255.9,"
            + " 2147483647, 2147483648, -2147483648, -2147483649, 4294967295, 4294967296, -4294967297,"
            + " 9007199254740991, 9007199254740992, 1e21, -1e21, 1e-7, 1.7976931348623157e308, 5e-324];"
            + "function fmt(v) { return Object.is(v, -0) ? '-0' : String(v); }";

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public NumberFastPathTest() {
    }

    /**
     * Evaluates a script in a new realm and returns the result text, or the error text of a thrown exception.
     * <p>
     * 새 realm 에서 스크립트를 평가해 결과 문자열을 반환한다. 예외가 나면 그 오류 문자열을 반환한다.
     *
     * @param script the script / 스크립트
     * @param fast   true to enable the fast paths / 빠른 경로를 켜려면 true
     * @return the text / 문자열
     */
    private static String run(String script, boolean fast) {
        JsRealm realm = JsRealm.create();
        realm.getOptimizations().setEnabled(JsOptimizations.ALL, false);
        realm.getOptimizations().setEnabled(JsOptimizations.FAST_PATHS, fast);
        try {
            return Ops.toString(realm.evaluateScript(script, "numbers.js"));
        } catch (JsException e) {
            return "thrown " + e.getMessage();
        }
    }

    /**
     * Checks that a script gives the same text in both settings and returns it.
     * <p>
     * 스크립트가 두 설정에서 같은 문자열을 내는지 확인하고 그 문자열을 반환한다.
     *
     * @param script the script / 스크립트
     * @return the common result / 공통 결과
     */
    private static String same(String script) {
        String slow = run(script, false);
        Check.equal(slow, run(script, true), "same result with fast paths: " + script);
        return slow;
    }

    /**
     * Checks one script against an expected text in both settings.
     * <p>
     * 스크립트 하나를 두 설정에서 기대 문자열과 비교한다.
     *
     * @param expected the expected text / 기대 문자열
     * @param script   the script / 스크립트
     */
    private static void both(String expected, String script) {
        Check.equal(expected, run(script, false), "without fast paths: " + script);
        Check.equal(expected, run(script, true), "with fast paths: " + script);
    }

    /**
     * Every binary operator over every pair of boundary numbers.
     * <p>
     * 경계 값의 모든 쌍에 대한 모든 이항 연산자.
     */
    public void testBinaryOperatorGrid() {
        String[] ops = { "+", "-", "*", "/", "%", "**", "<<", ">>", ">>>", "<", ">", "<=", ">=", "==", "!=", "===", "!==", "&", "|", "^" };
        // 연산자마다 모든 값 쌍의 결과를 한 문자열로 모아 두 설정을 비교한다.
        for (int i = 0; i < ops.length; i++) {
            String script = PRELUDE + "var out = []; for (var a = 0; a < V.length; a++) { for (var b = 0; b < V.length; b++) {"
                    + " out.push(fmt(V[a] " + ops[i] + " V[b])); } } out.join(' ')";
            String result = same(script);
            Check.isFalse(result.startsWith("thrown"), "operator " + ops[i] + " runs: " + result);
            Check.equal(29 * 29, result.split(" ").length, "operator " + ops[i] + " produced every pair");
        }
        // 복합 대입도 같은 연산 경로를 쓴다.
        String[] assign = { "+=", "-=", "*=", "/=", "%=", "**=", "<<=", ">>=", ">>>=", "&=", "|=", "^=" };
        for (int i = 0; i < assign.length; i++) {
            same(PRELUDE + "var out = []; for (var a = 0; a < V.length; a++) { for (var b = 0; b < V.length; b++) {"
                    + " var x = V[a]; x " + assign[i] + " V[b]; out.push(fmt(x)); } } out.join(' ')");
        }
    }

    /**
     * Known results of the operators at their boundaries.
     * <p>
     * 경계에서 알려진 연산 결과.
     */
    public void testKnownResults() {
        both("-0,0,-0,NaN,NaN,Infinity,-Infinity", PRELUDE + "[fmt(-0 + -0), fmt(-0 + 0), fmt(0 * -1), fmt(0 / 0), fmt(Infinity - Infinity),"
                + " fmt(1 / 0), fmt(1 / -0)].join()");
        both("-1,1,-0,NaN,NaN,0.5", PRELUDE + "[fmt(-1 % 2), fmt(5 % -2), fmt(-4 % 2), fmt(5 % 0), fmt(Infinity % 2), fmt(0.5 % Infinity)].join()");
        both("1,NaN,NaN,1,0.25,-8", PRELUDE + "[fmt(NaN ** 0), fmt(1 ** NaN), fmt((-1) ** Infinity), fmt(7 ** -0), fmt(2 ** -2), fmt((-2) ** 3)].join()");
        both("-2147483648,1,-1,-1,2,0", "[1 << 31, 1 << 32, 2147483648 >> 31, -1 >> 31, 4294967298 >> 0, NaN >> 1].join()");
        both("4294967295,1,0,2147483648,2147483647", "[-1 >>> 0, -1 >>> 31, 1 >>> 33, -2147483648 >>> 0, -1 >>> 33].join()");
        both("0,-1,-2147483648,1,255,-2", "[4294967296 | 0, 4294967295 | 0, 2147483648 | 0, 4294967297 & 3, 255.9 | 0, -255.9 ^ 255].join()");
        both("false,false,false,false,true,true,false,true", "[NaN < 1, NaN >= 1, NaN == NaN, NaN === NaN, NaN != NaN, 0 === -0, 1 > 1, 1 >= 1].join()");
        both("-5,0,-0,-1,-2147483648,-1,0", PRELUDE + "var n = 5, z = -0, p = 0;"
                + "[fmt(-n), fmt(-z), fmt(-p), fmt(~0), fmt(~2147483647), fmt(~4294967296), fmt(~-1)].join()");
        both("5,6,6,7,-0.5,0.5,NaN,9007199254740992", PRELUDE + "var a = 5; var r = [a++, a, ++a - 1, a--]; var h = 0.5; h--; r.push(fmt(h)); h++; r.push(fmt(h));"
                + "var q = NaN; q++; r.push(fmt(q)); var big = 9007199254740992; big++; r.push(fmt(big)); r.join()");
    }

    /**
     * Operands that are not both Numbers keep their conversions, order and errors.
     * <p>
     * 둘 다 Number 가 아닌 피연산자는 변환, 순서, 오류를 유지한다.
     */
    public void testOtherOperandTypes() {
        both("12,3,-1,2,true,false,1,NaN,0", "['1' + 2, '1' * 3, '1' - 2, true + 1, '2' > 1, null >= 1, null + 1, undefined + 1, null | 0].join()");
        both("a,b,7", "var log = []; var x = { valueOf: function () { log.push('a'); return 3; } }, y = { valueOf: function () { log.push('b'); return 4; } };"
                + "var r = x + y; log.push(r); log.join()");
        both("b,a,true", "var log = []; var x = { valueOf: function () { log.push('a'); return 3; } }, y = { valueOf: function () { log.push('b'); return 4; } };"
                + "var r = y > x; log.push(r); log.join()");
        both("3,6,8,1,true,false", "[1n + 2n, 2n * 3n, 2n ** 3n, 3n >> 1n, 1n < 2, 2n == 3].join()");
        Check.contains(same("1n + 1"), "TypeError", "mixing BigInt and Number in +");
        Check.contains(same("1 * 1n"), "TypeError", "mixing Number and BigInt in *");
        Check.contains(same("1n >>> 1n"), "TypeError", "unsigned shift of BigInt");
        Check.contains(same("-Symbol()"), "TypeError", "negating a symbol");
        Check.contains(same("var s = Symbol(); s++"), "TypeError", "incrementing a symbol");
        both("2,-3,-2,11,NaN", "var o = { valueOf: function () { return 2; } }; var s = '10'; s++; [+o, ~o, -o, s, -undefined].join()");
        both("true,false,true,false", "var o = { a: 1 }; function F() { } [0 in [5], 1 in [5], new F() instanceof F, 1 instanceof F].join()");
        Check.contains(same("1 in 2"), "TypeError", "in with a Number on the right");
        Check.contains(same("1 instanceof 2"), "TypeError", "instanceof with a Number on the right");
        both("1,2,3", "var n = new Number(1); var r = [n + 0]; n++; r.push(n); r.push(new Number(1) + new Number(2)); r.join()");
    }
}
