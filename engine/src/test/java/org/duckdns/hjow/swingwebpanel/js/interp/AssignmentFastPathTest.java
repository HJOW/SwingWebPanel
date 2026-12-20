package org.duckdns.hjow.swingwebpanel.js.interp;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsOptimizations;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks the assignment, update and call fast paths that do not create Reference objects (plan item P66-02-c): the values,
 * the order of getter, setter and conversion calls and the errors are the same with and without the fast paths.
 * <p>
 * Reference 객체를 만들지 않는 대입·갱신·호출 빠른 경로를 확인한다(계획 항목 P66-02-c): 값, getter·setter·변환의 호출 순서, 오류가
 * 빠른 경로를 켠 설정과 끈 설정에서 같다.
 */
public class AssignmentFastPathTest {

    /**
     * Script prelude: a log, an object whose accessor calls are logged and a key object whose conversion is logged.
     * <p>
     * 스크립트 머리말: 로그, 접근자 호출을 기록하는 객체, 변환을 기록하는 키 객체.
     */
    private static final String PRELUDE = "var log = []; var store = { a: 1 };"
            + "var acc = { get p() { log.push('get'); return store.a; }, set p(v) { log.push('set ' + v); store.a = v; } };"
            + "var key = { toString: function () { log.push('key'); return 'p'; } };"
            + "function rhs(v) { log.push('rhs'); return v; }"
            + "function base(o) { log.push('base'); return o; }"
            + "function attempt(f) { try { return String(f()); } catch (e) { return e.name + ':' + e.message; } }";

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public AssignmentFastPathTest() {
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
            return Ops.toString(realm.evaluateScript(PRELUDE + script, "assign.js"));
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
     * Identifier targets: resolution before the right hand side, unresolvable names, constants and the temporal dead zone.
     * <p>
     * 식별자 대상: 오른쪽보다 먼저 해석, 해석할 수 없는 이름, 상수, 일시적 사각지대.
     */
    public void testIdentifierTargets() {
        both("5|5|true", "var r = (q = 5); [r, q, delete globalThis.q].join('|')");
        both("rhs|ReferenceError:u is not defined", "var t = attempt(function () { 'use strict'; u = rhs(1); }); [log.join(), t].join('|')");
        both("|ReferenceError:u is not defined", "var t = attempt(function () { u += rhs(1); }); [log.join(), t].join('|')");
        both("rhs|TypeError:Assignment to constant variable.|1",
                "const c = 1; var t = attempt(function () { c = rhs(2); }); [log.join(), t, c].join('|')");
        both("|ReferenceError:Cannot access 'z' before initialization",
                "var t = attempt(function () { z += rhs(1); }); let z = 0; [log.join(), t].join('|')");
        both("rhs|ReferenceError:Cannot access 'z' before initialization",
                "var t = attempt(function () { z = rhs(1); }); let z = 0; [log.join(), t].join('|')");
        both("7,7|7", "var o = { x: 1 }; var r; with (o) { r = (x = 7); } [o.x, r].join() + '|' + o.x");
        both("f", "var f; f = function () {}; f.name");
        both("undefined,function,7", "var v; [typeof nothing, typeof attempt, v = 7].join()");
        both("1|ReferenceError:Cannot access 'w' before initialization",
                "var n = 1; var t = attempt(function () { return typeof w; }); let w; n + '|' + t");
        both("named|named|named", "var r1 = (function named() { named = 1; return typeof named === 'function' ? 'named' : 'changed'; })();"
                + "var r2 = (function named() { 'use strict'; return attempt(function () { named = 1; }); })();"
                + "[r1, r2.indexOf('TypeError') === 0 ? 'named' : r2, r1].join('|')");
    }

    /**
     * Compound, logical and update operators on identifiers.
     * <p>
     * 식별자의 복합·논리·갱신 연산자.
     */
    public void testCompoundAndUpdate() {
        both("1,0,rhs,2,2,3", "var a = 1, b = 0; var r = [a ||= rhs(9), b &&= rhs(9)]; var c = null; r.push(c ??= rhs(2)); r.push(c);"
                + "var d = 2; d += 1; r.splice(2, 0, log.join()); r.push(d); r.join()");
        both("5,6,7,7,TypeError", "var a = 5; var r = [a++, a, ++a, a--]; var s = Symbol(); var x = attempt(function () { s++; });"
                + "r[3] = a + 1; r.push(x.split(':')[0]); r.join()");
        both("NaN,3,4n", "var u; u++; var s = '2'; s++; var b = 3n; b++; [u, s, b + 'n'].join()");
        both("2|true", "globalThis.g = 1; g++; var had = 'g' in globalThis; g + '|' + had");
        both("ReferenceError:miss is not defined", "attempt(function () { miss++; })");
    }

    /**
     * Member targets: the order of base, key, getter, right hand side and setter, and writes to non-objects.
     * <p>
     * 멤버 대상: 기준 값, 키, getter, 오른쪽, setter 의 순서와 객체가 아닌 대상의 쓰기.
     */
    public void testMemberTargets() {
        both("base,rhs,set 3|3", "var r = base(acc).p = rhs(3); log.join() + '|' + r");
        both("base,get,rhs,set 3|3", "var r = base(acc).p += rhs(2); log.join() + '|' + r");
        both("base,rhs,key,set 3|3", "var r = base(acc)[key] = rhs(3); log.join() + '|' + r");
        both("base,get,set 2|1", "var r = base(acc).p++; log.join() + '|' + r");
        both("base,get,set 2|2", "var r = ++base(acc).p; log.join() + '|' + r");
        both("get|1", "var r = acc.p ||= rhs(5); log.join() + '|' + r");
        both("get,rhs,set 5|5", "var r = acc.p &&= rhs(5); log.join() + '|' + r");
        both("rhs|TypeError:Cannot set property 'x' of undefined", "var t = attempt(function () { var u; u.x = rhs(1); }); log.join() + '|' + t");
        both("|TypeError:Cannot read property 'x' of null", "var t = attempt(function () { var u = null; u.x += rhs(1); }); log.join() + '|' + t");
        both("rhs|TypeError", "var t = attempt(function () { var u; u[key] = rhs(1); }); log.join() + '|' + t.split(':')[0]");
        both("1|TypeError|1", "var f = Object.freeze({ x: 1 }); f.x = 2; var t = attempt(function () { 'use strict'; f.x = 3; });"
                + "f.x + '|' + t.split(':')[0] + '|' + f.x");
        both("2,9|a,b,c", "var arr = [1, 2]; arr[0]++; arr[arr.length] = 9; var s = 'abc'; s[0] = 'z'; s.x = 1; [arr[0], arr[2]].join() + '|' + [s[0], s[1], s[2]].join()");
    }

    /**
     * Calls through identifiers and members: the this value, the order of evaluation and errors.
     * <p>
     * 식별자와 멤버를 통한 호출: this 값, 평가 순서, 오류.
     */
    public void testCalls() {
        both("undefined,object,1", "function sloppyThis() { return typeof this; } function strictThis() { 'use strict'; return typeof this; }"
                + "var o = { m: function () { return this.v; }, v: 1 }; [strictThis(), sloppyThis(), o.m()].join()");
        both("base,key,rhs|7", "var o = { p: function (a) { return a; } }; var r = base(o)[key](rhs(7)); log.join() + '|' + r");
        both("7|undefined", "var w = { v: 7, f: function () { return this.v; } }; var r; with (w) { r = f(); }"
                + "var u = w.f; [r, attempt(function () { return u(); })].join('|')");
        both("|ReferenceError:nothing is not defined", "var t = attempt(function () { nothing(rhs(1)); }); log.join() + '|' + t");
        both("rhs|TypeError:o.q is not a function", "var t = attempt(function () { var o = {}; o.q(rhs(1)); }); log.join() + '|' + t");
        both("|TypeError:Cannot read property 'q' of undefined", "var t = attempt(function () { var o; o.q(rhs(1)); }); log.join() + '|' + t");
        both(",,5", "var o = null; var p = {}; [o?.m(rhs(1)), p.m?.(rhs(1)), ({ m: function () { return 5; } })?.m()].join(',')"
                + " + (log.length ? '|' + log.join() : '')");
        both("2|3", "class A { #x = 2; get() { return this.#x; } #m() { return 3; } call() { return this.#m(); } }"
                + "var a = new A(); a.get() + '|' + a.call()");
        both("done", "function down(n) { 'use strict'; return n === 0 ? 'done' : down(n - 1); } down(100000)");
        both("evaled", "var x = 'evaled'; (function () { return eval('x'); })()");
    }

    /**
     * Assignments inside generators still use the resumable path.
     * <p>
     * 제너레이터 안의 대입은 재개 가능한 경로를 그대로 쓴다.
     */
    public void testGeneratorsKeepTheResumablePath() {
        both("1,11,12,12|get,set 11,get,set 12",
                "function* g() { var a = 1; a += yield a; acc.p += yield a; store.q = ++acc.p; yield store.q; return ++a; }"
                        + "var it = g(); var r = [it.next().value, it.next(10).value]; r.push(it.next(10).value); r.push(it.next().value);"
                        + "r.join() + '|' + log.join()");
    }
}
