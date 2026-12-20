package org.duckdns.hjow.swingwebpanel.js.interp;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsOptimizations;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks the fast write of own writable data properties of ordinary objects (plan item P66-02-e): read only properties,
 * setters, the prototype chain, frozen objects, exotic objects and proxies behave the same with and without it.
 * <p>
 * 일반 객체의 자체 쓰기 가능 데이터 프로퍼티 빠른 쓰기를 확인한다(계획 항목 P66-02-e): 읽기 전용 프로퍼티, setter, 프로토타입 사슬,
 * frozen 객체, 이국적 객체, 프록시가 켠 설정과 끈 설정에서 같게 동작한다.
 */
public class PropertyWriteFastPathTest {

    /**
     * Script prelude: helpers that report a thrown error and describe a property.
     * <p>
     * 스크립트 머리말: 던진 오류를 알려 주는 도우미와 프로퍼티를 설명하는 도우미.
     */
    private static final String PRELUDE = "function attempt(f) { try { return String(f()); } catch (e) { return e.name; } }"
            + "function describe(o, k) { var d = Object.getOwnPropertyDescriptor(o, k);"
            + " return d ? [d.value, d.writable, d.enumerable, d.configurable].join(':') : 'none'; }";

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public PropertyWriteFastPathTest() {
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
            return Ops.toString(realm.evaluateScript(PRELUDE + script, "write.js"));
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
     * Own data properties keep their attributes after a fast write.
     * <p>
     * 빠른 쓰기 뒤에도 자체 데이터 프로퍼티의 속성이 유지된다.
     */
    public void testOwnDataProperties() {
        both("2:true:true:true", "var o = { x: 1 }; o.x = 2; describe(o, 'x')");
        both("3:true:false:false", "var o = {}; Object.defineProperty(o, 'x', { value: 1, writable: true }); o.x = 3; describe(o, 'x')");
        both("a,b|c", "var o = { a: 1, b: 2 }; o.a = 'c'; Object.keys(o).join() + '|' + o.a");
        both("5", "var o = { x: 1 }; var p = Object.create(o); p.x = 4; o.x = 5; String(o.x)");
        both("4:true:true:true", "var o = { x: 1 }; var p = Object.create(o); p.x = 4; describe(p, 'x')");
        both("6", "class C { constructor() { this.v = 1; } } var c = new C(); c.v = 6; String(c.v)");
    }

    /**
     * Rejected writes stay rejected.
     * <p>
     * 거부되는 쓰기는 계속 거부된다.
     */
    public void testRejectedWrites() {
        both("1|TypeError", "var o = Object.freeze({ x: 1 }); o.x = 2; o.x + '|' + attempt(function () { 'use strict'; o.x = 3; })");
        both("1|TypeError", "var o = {}; Object.defineProperty(o, 'x', { value: 1, enumerable: true }); o.x = 2;"
                + "o.x + '|' + attempt(function () { 'use strict'; o.x = 3; })");
        both("1|TypeError", "var o = Object.seal({ x: 1 }); o.y = 2; (o.y === undefined ? o.x : 'added') + '|'"
                + " + attempt(function () { 'use strict'; o.y = 3; })");
        both("1|TypeError", "var p = Object.freeze({ x: 1 }); var o = Object.create(p); o.x = 2;"
                + "o.x + '|' + attempt(function () { 'use strict'; o.x = 3; })");
    }

    /**
     * Setters, inherited setters and exotic objects are not bypassed.
     * <p>
     * setter, 상속한 setter, 이국적 객체를 건너뛰지 않는다.
     */
    public void testAccessorsAndExoticObjects() {
        both("own,inherited", "var log = []; var o = { set x(v) { log.push('own'); } };"
                + "var p = { set y(v) { log.push('inherited'); } }; var c = Object.create(p); o.x = 1; c.y = 2; log.join()");
        both("set:x:9", "var t = { x: 1 }; var log = []; var p = new Proxy(t, { set: function (a, k, v) { log.push('set', k, v); return true; } });"
                + "p.x = 9; log.join(':')");
        both("2|1,2", "var a = [1]; a.length = 2; var b = [1]; b[1] = 2; a.length + '|' + b.join()");
        both("1|2", "function f(a) { arguments[0] = 2; return a; } '1|' + f(1)");
        both("9", "(function (a) { arguments[0] = 9; return String(a); })(1)");
        both("x", "var s = new String('x'); s[0] = 'y'; s.valueOf()");
        both("7,8", "var u = new Uint8Array(1); u.name = 'a'; u[0] = 7; var v = new Uint8Array([8]); [u[0], v[0]].join()");
        both("1,2", "var g = 1; var w = this; w.g = 2; '1,' + g");
        both("TypeError", "attempt(function () { var u; u.x = 1; })");
    }
}
