package org.duckdns.hjow.swingwebpanel.js.interp;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsOptimizations;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.ast.Node;
import org.duckdns.hjow.swingwebpanel.js.ast.NodeType;
import org.duckdns.hjow.swingwebpanel.js.parser.Parser;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks dropping the trees of functions without inner functions until their first call (plan item P66-06): every function
 * kind behaves the same when its trees are restored, errors keep their positions, and early errors are still reported when
 * the program is parsed.
 * <p>
 * 안에 함수가 없는 함수의 트리를 첫 호출까지 버리는 동작(계획 항목 P66-06)을 확인한다: 트리를 복원한 모든 종류의 함수가 같게 동작하고, 오류의
 * 위치가 같으며, 조기 오류는 프로그램을 파싱할 때 보고한다.
 */
public class LazyParsingTest {

    /**
     * A comment long enough that a function containing it is dropped.
     * <p>
     * 이 주석을 가진 함수는 버릴 만큼 길어진다.
     */
    private static final String PAD = " /* padding so that the function is long enough to be dropped after parsing"
            + " the program, one hundred characters */ ";

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public LazyParsingTest() {
    }

    /**
     * Evaluates a script in a new realm and returns the result text, or the error text of a thrown exception.
     * <p>
     * 새 realm 에서 스크립트를 평가해 결과 문자열을 반환한다. 예외가 나면 그 오류 문자열을 반환한다.
     *
     * @param script the script / 스크립트
     * @param lazy   true to drop trees / 트리를 버리려면 true
     * @return the text / 문자열
     */
    private static String run(String script, boolean lazy) {
        JsRealm realm = JsRealm.create();
        realm.getOptimizations().setEnabled(JsOptimizations.LAZY_FUNCTIONS, lazy);
        try {
            return Ops.toString(realm.evaluateScript(script, "lazy.js"));
        } catch (JsException e) {
            return "thrown " + e.getMessage() + " " + e.getThrowLine() + ":" + e.getThrowColumn();
        }
    }

    /**
     * Checks one script against an expected text in both settings. The word PAD in the script stands for a long comment.
     * <p>
     * 스크립트 하나를 두 설정에서 기대 문자열과 비교한다. 스크립트의 PAD 는 긴 주석을 뜻한다.
     *
     * @param expected the expected text / 기대 문자열
     * @param script   the script / 스크립트
     */
    private static void both(String expected, String script) {
        String full = script.replace("PAD", PAD);
        Check.equal(expected, run(full, false), "eager: " + script);
        Check.equal(expected, run(full, true), "lazy: " + script);
    }

    /**
     * Checks that a script that throws reports the same message and position in both settings, starting as expected.
     * <p>
     * 오류를 던지는 스크립트가 두 설정에서 같은 메시지와 위치를 알리고 기대한 문자열로 시작하는지 확인한다.
     *
     * @param prefix the expected start / 기대하는 앞부분
     * @param script the script / 스크립트
     */
    private static void samePosition(String prefix, String script) {
        String full = script.replace("PAD", PAD);
        String eager = run(full, false);
        Check.isTrue(eager.startsWith(prefix), "eager: " + eager);
        Check.equal(eager, run(full, true), "lazy: " + script);
    }

    /**
     * The trees of a long leaf function are dropped and a short or outer function keeps them.
     * <p>
     * 긴 말단 함수의 트리는 버리고 짧은 함수나 바깥 함수의 트리는 유지한다.
     */
    public void testWhichFunctionsAreDropped() {
        Node program = Parser.parseScript("function leaf(a) {" + PAD + "return a; } function tiny() { return 1; }"
                + " function outer() {" + PAD + "return function () { return 2; }; }", "drop.js", true);
        Check.equal(3, program.scope.functions.length, "three declarations");
        Check.isTrue(program.scope.functions[0].b.fn.isDeferred(), "long leaf is dropped");
        Check.isFalse(program.scope.functions[1].b.fn.isDeferred(), "tiny function keeps its trees");
        Check.isFalse(program.scope.functions[2].b.fn.isDeferred(), "function with an inner function keeps its trees");
        Node leaf = program.scope.functions[0].b;
        leaf.fn.requireBody();
        Check.isFalse(leaf.fn.isDeferred(), "restored");
        Check.equal(NodeType.BLOCK, leaf.fn.body.type, "body is back");
        Check.equal(1, leaf.fn.params.length, "parameters are back");
    }

    /**
     * Every kind of function behaves the same after its trees are restored.
     * <p>
     * 모든 종류의 함수가 트리를 복원한 뒤 같게 동작한다.
     */
    public void testFunctionKinds() {
        both("3,3", "function add(a, b) {PAD return a + b; } [add(1, 2), add(2, 1)].join()");
        both("6", "var f = function fact(n) {PAD return n < 2 ? 1 : n * fact(n - 1); }; String(f(3))");
        both("4,5", "var g = x => {PAD return x + 1; }; var h = (y) => y + PAD 2; [g(3), h(3)].join()");
        both("7", "var k = 1; var f = function () {PAD var a = [k, 2, 4]; return a[0] + a[1] + a[2]; }; String(f())");
        both("10,2", "var o = { base: 9, plus(n) {PAD return this.base + n; }, get two() {PAD return 2; } }; [o.plus(1), o.two].join()");
        both("B,A", "class A { name() {PAD return 'A'; } } class B extends A { constructor() {PAD super(); this.x = 1; }"
                + " name() {PAD return 'B'; } base() {PAD return super.name(); } } var b = new B(); [b.name(), b.base()].join()");
        both("5,true", "class C { #v = 5; get() {PAD return this.#v; } static has(o) {PAD return #v in o; } }"
                + " [new C().get(), C.has(new C())].join()");
        both("1,2,3", "function* g() {PAD yield 1; yield 2; return 3; } var it = g(); [it.next().value, it.next().value, it.next().value].join()");
        both("9", "var log = []; async function a() {PAD var v = await 9; log.push(v); } a(); var r; Promise.resolve().then(function () {}).then(function () {}); '9'");
        both("new,plain", "function F() {PAD return new.target ? 'new' : 'plain'; } [new F() instanceof F ? 'new' : 'x', F()].join()");
        both("3,undefined", "function f() {PAD return [arguments.length, arguments[5]].map(String).join(); } f(1, 2, 3)");
        both("11,4", "function f(a, b = a + 1, ...rest) {PAD return (a + b) + ',' + rest.length; } f(5, undefined, 1, 2, 3, 4)");
        both("3,x", "function f({ a, b: [c] }, d = 'x') {PAD return a + c + ',' + d; } f({ a: 1, b: [2] })");
        both("8", "function f() {PAD eval('var z = 8'); return z; } String(f())");
        both("undefined", "function f() {'use strict';PAD return String(this); } f()");
        both("tag:a|b", "function tag(s) {PAD return 'tag:' + s.raw.join('|'); } tag`a${1}b`");
        both("2", "function f() {PAD outer: for (var i = 0; ; i++) { for (;;) { if (i > 1) break outer; continue outer; } } return i; } String(f())");
        both("k", "var f = (function () { return function inner() {PAD return /k/.exec('k')[0]; }; })(); f()");
        both("12", "var total = 0; for (let i = 0; i < 3; i++) { total += i; } function add(n) {PAD return n * 4; } String(add(total))");
        both("5,6", "class S { static { this.a = 5; } static f = x => {PAD return x + 1; }; } [S.a, S.f(5)].join()");
    }

    /**
     * Thrown errors report the same position, source text is unchanged and early errors appear at parse time.
     * <p>
     * 던진 오류가 같은 위치를 알리고, 소스 텍스트가 그대로이며, 조기 오류는 파싱할 때 난다.
     */
    public void testPositionsTextAndEarlyErrors() {
        samePosition("thrown ReferenceError: missing is not defined", "function f() {\n PAD\n    missing();\n}\nf()");
        samePosition("thrown TypeError: Cannot read property 'b' of undefined", "var o = {};\nvar f = function () {PAD return o.a.b; };\nf()");
        samePosition("thrown TypeError: Cannot read property 'z' of null",
                "var g = 0, h = function () {PAD\n  g = 1;\n    return null.z; };\nh()");
        both("function f(a) {" + PAD + " return a; }", "function f(a) {PAD return a; } f(1); f.toString()");
        samePosition("thrown SyntaxError", "'use strict'; function never() {PAD return 010; }");
    }
}
