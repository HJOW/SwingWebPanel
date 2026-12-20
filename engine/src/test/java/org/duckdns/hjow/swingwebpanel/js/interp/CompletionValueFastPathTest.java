package org.duckdns.hjow.swingwebpanel.js.interp;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsOptimizations;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks that skipping the unobservable completion values of function bodies (plan item P66-02-d) does not change the
 * completion values of scripts and eval code or the results of functions.
 * <p>
 * 함수 본문의 관찰할 수 없는 완료 값을 건너뛰어도(계획 항목 P66-02-d) 스크립트와 eval 코드의 완료 값, 함수의 결과가 같은지 확인한다.
 */
public class CompletionValueFastPathTest {

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public CompletionValueFastPathTest() {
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
            return Ops.toString(realm.evaluateScript(script, "completion.js"));
        } catch (JsException e) {
            return "thrown " + e.getMessage();
        }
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
     * Completion values of scripts, including compound statements.
     * <p>
     * 복합 문장을 포함한 스크립트의 완료 값.
     */
    public void testScriptCompletionValues() {
        both("2", "1; 2");
        both("3", "var a; if (true) { a = 0; 3; }");
        both("undefined", "4; if (false) { 5; }");
        both("undefined", "6; if (true) {}");
        both("7", "for (var i = 0; i < 3; i++) { i + 5; }");
        both("8", "8; var x = 1;");
        both("9", "do { 9; break; } while (false)");
        both("10", "switch (1) { case 1: 10; }");
        both("11", "try { 11; } finally { 12; }");
        both("13", "try { throw 1; } catch (e) { 13; }");
        both("14", "L: { 14; break L; }");
        both("15", "with ({}) { 15; }");
    }

    /**
     * Completion values of eval code, also when eval is called from inside a function.
     * <p>
     * 함수 안에서 eval 을 호출한 경우를 포함한 eval 코드의 완료 값.
     */
    public void testEvalCompletionValues() {
        both("2,3,", "function f() { return [eval('1; 2'), eval('if (true) 3'), eval('var q = 1')].join(); } f()");
        both("5", "(function () { var i = 0; return eval('while (i < 5) i++; i') })()");
        both("7", "var g = function () { return (0, eval)('6; 7'); }; g()");
        both("8", "(function () { return new Function('return eval(\"8\")')(); })()");
    }

    /**
     * Function bodies return the same values with and without the fast paths, including early returns from nested statements.
     * <p>
     * 함수 본문은 중첩 문장의 조기 return 을 포함해 두 설정에서 같은 값을 돌려준다.
     */
    public void testFunctionResults() {
        both("undefined,1,2,3,4,5", "function a() { 1; } function b() { if (true) return 1; 9; } "
                + "function c() { for (var i = 0; ; i++) { i; if (i === 2) return i; } } "
                + "function d() { switch (1) { case 1: if (1) { return 3; } } } "
                + "function e() { try { 0; return 4; } finally { 9; } } "
                + "function f() { L: for (;;) { if (true) break L; } return 5; } "
                + "[a(), b(), c(), d(), e(), f()].map(String).join()");
        both("1,2,done", "function* g() { 0; yield 1; if (true) { yield 2; } return 'done'; }"
                + "var it = g(); [it.next().value, it.next().value, it.next().value].join()");
        both("6", "class K { static { let v = 1; v; } x = 6; get() { this.x; return this.x; } } new K().get()");
    }
}
