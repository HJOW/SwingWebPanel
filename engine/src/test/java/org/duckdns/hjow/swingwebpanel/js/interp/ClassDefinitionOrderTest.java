package org.duckdns.hjow.swingwebpanel.js.interp;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsOptimizations;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Semantics of ClassDefinitionEvaluation and of names and keys in assignments (ECMA-262 17th edition 15.7.14 and 13.15):
 * static elements run after all methods are defined and the class name is bound, anonymous functions take the names of fields
 * and of logical assignment targets, and compound assignment converts a computed key once.
 * <p>
 * ClassDefinitionEvaluation 과 대입의 이름·키 의미(ECMA-262 17판 15.7.14, 13.15): static 요소는 모든 메서드를 정의하고 클래스 이름을
 * 바인딩한 뒤 실행하며, 익명 함수는 필드와 논리 대입 대상의 이름을 얻고, 복합 대입은 계산된 키를 한 번만 변환한다.
 */
public class ClassDefinitionOrderTest {

    /**
     * Script prelude: a helper that reports thrown errors.
     * <p>
     * 스크립트 머리말: 던진 오류를 알려 주는 도우미.
     */
    private static final String PRELUDE = "function attempt(f) { try { return String(f()); } catch (e) { return e.name || e; } }";

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public ClassDefinitionOrderTest() {
    }

    /**
     * Evaluates a script in a new realm with all optimizations on or off.
     * <p>
     * 최적화를 모두 켜거나 끈 새 realm 에서 스크립트를 평가한다.
     *
     * @param script    the script / 스크립트
     * @param optimized true to enable the optimizations / 최적화를 켜려면 true
     * @return the text / 문자열
     */
    private static String run(String script, boolean optimized) {
        JsRealm realm = JsRealm.create();
        realm.getOptimizations().setEnabled(JsOptimizations.ALL, optimized);
        try {
            return Ops.toString(realm.evaluateScript(PRELUDE + script, "class.js"));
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
        Check.equal(expected, run(script, false), "without optimizations: " + script);
        Check.equal(expected, run(script, true), "with optimizations: " + script);
    }

    /**
     * Static fields and blocks see the class name and methods defined later, and run in source order.
     * <p>
     * static 필드와 블록은 클래스 이름과 뒤에 정의한 메서드를 보며 소스 순서로 실행한다.
     */
    public void testStaticElementsRunAfterDefinition() {
        both("C", "class C { static x = C.name; } C.x");
        both("m", "class C { static x = this.m(); static m() { return 'm'; } } C.x");
        both("2", "class C { static #p() { return 2; } static v = C.#p(); } C.v");
        both("3", "class C { static o = new C(); v() { return 3; } } String(C.o.v())");
        both("k1,k2,k3,v1,b,v3", "var log = []; class C { static [(log.push('k1'), 'a')] = log.push('v1'); [(log.push('k2'), 'm')]() {}"
                + " static { log.push('b'); } static [(log.push('k3'), 'c')] = log.push('v3'); } log.join()");
        both("function,no", "var log = []; try { class C { static x = log.push(typeof C); static y = (function () { throw 'no'; })(); } }"
                + " catch (e) { log.push(e); } log.join()");
        both("2", "class A { static x = 1; static getX() { return this.x; } } class B extends A { static y = super.getX() + 1; } String(B.y)");
    }

    /**
     * A static private field does not exist before its initializer has finished.
     * <p>
     * static private 필드는 초기화 식이 끝나기 전에는 없다.
     */
    public void testStaticPrivateFieldsBeforeInitialization() {
        both("TypeError", "attempt(function () { class C { static a = C.#b; static #b = 1; } return C.a; })");
        both("TypeError", "attempt(function () { class C { static a = (C.#b = 2); static #b = 1; } return C.a; })");
        both("false,true", "class C { static a = #b in C; static #b = 1; static has() { return #b in C; } } [C.a, C.has()].join()");
    }

    /**
     * Anonymous functions and classes take the names of fields and logical assignment targets.
     * <p>
     * 익명 함수와 클래스는 필드와 논리 대입 대상의 이름을 얻는다.
     */
    public void testNames() {
        both("x,y,z,#p", "class C { static x = () => 1; y = function () {}; static z = class {}; #p = () => 1; n() { return this.#p.name; } }"
                + "[C.x.name, new C().y.name, C.z.name, new C().n()].join()");
        both("[s]", "var s = Symbol('s'); class C { [s] = function () {}; } new C()[s].name");
        both("g,a,b,", "var g; g ||= function () {}; var a; a ??= () => 1; var b = 1; b &&= class {}; var p; (p) ||= function () {};"
                + "[g.name, a.name, b.name, p.name].join()");
        both("", "var q; (q) = function () {}; q.name");
        both("kept", "var k = function named() {}; k ||= function () {}; k.name === 'named' ? 'kept' : k.name");
    }

    /**
     * Compound assignment and update convert an object key once.
     * <p>
     * 복합 대입과 갱신은 객체 키를 한 번만 변환한다.
     */
    public void testKeyConversion() {
        both("3,3,2", "var n = 0, k = { toString: function () { n++; return 'x'; } }, o = { x: 1 }; o[k] += 1; o[k]++; o[k] ||= 0;"
                + "[n, o.x, typeof o.x === 'number' ? 2 : 0].join()");
        both("1|1|1", "var n = 0, k = { toString: function () { n++; return 'x'; } }, o = { x: 1 };"
                + "function* g() { o[k] += yield; } var it = g(); it.next(); it.next(1); var a = n; n = 0; o[k] = 3; var b = n; n = 0; --o[k];"
                + "[a, b, n].join('|')");
        both("TypeError|0", "var n = 0, k = { toString: function () { n++; return 'x'; } };"
                + "attempt(function () { var u; u[k] += 1; }) + '|' + n");
    }
}
