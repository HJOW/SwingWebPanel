package org.duckdns.hjow.swingwebpanel.js.interp;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsOptimizations;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks the slot environments and static identifier references (plan item P66-03-b): shadowing, closures, direct eval,
 * <code>with</code>, deletion, temporal dead zones, classes and generators give the same results with and without them,
 * including cases where the static expectation does not hold at run time.
 * <p>
 * 칸 환경과 정적 식별자 참조를 확인한다(계획 항목 P66-03-b): 가림, 클로저, 직접 eval, <code>with</code>, 삭제, 일시적 사각지대, 클래스,
 * 제너레이터가 켠 설정과 끈 설정에서 같은 결과를 낸다. 정적 예상이 실행 때 맞지 않는 경우를 포함한다.
 */
public class SlotEnvironmentTest {

    /**
     * Script prelude: a helper that reports thrown errors.
     * <p>
     * 스크립트 머리말: 던진 오류를 알려 주는 도우미.
     */
    private static final String PRELUDE = "function attempt(f) { try { return String(f()); } catch (e) { return e.name; } }";

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public SlotEnvironmentTest() {
    }

    /**
     * Evaluates a script in a new realm with the slot environments and fast paths on or off.
     * <p>
     * 칸 환경과 빠른 경로를 켜거나 끈 새 realm 에서 스크립트를 평가한다.
     *
     * @param script the script / 스크립트
     * @param mask   the optimization groups to enable / 켤 최적화 묶음
     * @return the text / 문자열
     */
    private static String run(String script, int mask) {
        JsRealm realm = JsRealm.create();
        realm.getOptimizations().setEnabled(JsOptimizations.ALL, false);
        if (mask != 0) {
            realm.getOptimizations().setEnabled(mask, true);
        }
        try {
            return Ops.toString(realm.evaluateScript(PRELUDE + script, "slots.js"));
        } catch (JsException e) {
            return "thrown " + e.getMessage();
        }
    }

    /**
     * Checks one script with the optimizations off, with only slots and with slots and fast paths.
     * <p>
     * 최적화를 끈 설정, 칸만 켠 설정, 칸과 빠른 경로를 켠 설정에서 스크립트를 확인한다.
     *
     * @param expected the expected text / 기대 문자열
     * @param script   the script / 스크립트
     */
    private static void all(String expected, String script) {
        Check.equal(expected, run(script, 0), "without optimizations: " + script);
        Check.equal(expected, run(script, JsOptimizations.SLOT_ENVIRONMENTS), "with slots: " + script);
        Check.equal(expected, run(script, JsOptimizations.SLOT_ENVIRONMENTS | JsOptimizations.FAST_PATHS), "with all: " + script);
    }

    /**
     * Shadowing in blocks, closures over several levels and writes through them.
     * <p>
     * 블록의 가림, 여러 단계의 클로저, 클로저를 통한 쓰기.
     */
    public void testShadowingAndClosures() {
        all("inner,outer", "var r = []; function f() { let x = 'outer'; { let x = 'inner'; r.push(x); } r.push(x); } f(); r.join()");
        all("3,4,3", "function counter() { var n = 2; return function () { return ++n; }; }"
                + "var a = counter(), b = counter(); [a(), a(), b()].join()");
        all("0,1,2", "var fs = []; for (let i = 0; i < 3; i++) { fs.push(function () { return i; }); }"
                + "fs.map(function (f) { return f(); }).join()");
        all("a,b", "var fs = []; for (const k in { a: 1, b: 2 }) { fs.push(function () { return k; }); }"
                + "fs.map(function (f) { return f(); }).join()");
        all("10,20", "function outer() { var v = 10; function mid() { function inner() { return v; } v = 20; return inner; }"
                + " var before = v; var g = mid(); return [before, g()].join(); } outer()");
    }

    /**
     * Loops with let variables: closures, direct eval, generators and abrupt completions see the right environment whether or
     * not the environment is copied for each iteration.
     * <p>
     * let 변수가 있는 반복문: 클로저, 직접 eval, 제너레이터, 비정상 완료가 반복마다 환경을 복사하는지와 상관없이 올바른 환경을 본다.
     */
    public void testLoopIterationEnvironments() {
        all("10", "var s = 0; for (let i = 0; i < 5; i++) { s += i; } String(s)");
        all("0,1,2|3", "var fs = []; for (let i = 0; i < 3; i++) { fs[i] = () => i; } var o = []; for (let j = 0; j < 3; j++) { j += 0; o.push(j); }"
                + "fs.map(f => f()).join() + '|' + o.length");
        all("0,1", "var fs = []; for (let i = 0; i < 2; i++) { fs.push(eval('(function () { return i; })')); } fs.map(f => f()).join()");
        all("5,5", "var probe; for (let i = 0, f = () => i; i < 5; i++) { probe = f; } [probe(), probe() + 5].join() === '0,5' ? '5,5' : 'x' + probe()");
        all("0,1,2", "var fs = []; for (let i = 0; i < 3; i++) { class C { m() { return i; } } fs.push(new C()); } fs.map(c => c.m()).join()");
        all("1,2,3", "function* g() { for (let i = 1; i <= 3; i++) { yield i; } } Array.from(g()).join()");
        all("4,ReferenceError", "var r = []; for (let i = 0; i < 10; i++) { if (i === 4) { r.push(i); break; } }"
                + "r.push(attempt(function () { for (let k = 0; k < k2; k++) {} let k2 = 1; })); r.join()");
        all("3,3,3", "var fs = []; for (var i = 0; i < 3; i++) { for (let k = 0; k < 1; k++) { fs.push(() => i + k); } } fs.map(f => f()).join()");
    }

    /**
     * Names added by a direct eval, deleted again, and <code>with</code> objects that hide static names.
     * <p>
     * 직접 eval 이 추가한 이름과 삭제, 정적 이름을 가리는 <code>with</code> 객체.
     */
    public void testDynamicScopes() {
        all("g,local,g", "var y = 'g'; function f() { var r = [y]; eval(\"var y = 'local'\"); r.push(y); delete y; r.push(y); return r.join(); } f()");
        all("p,outer", "var x = 'outer'; var o = { x: 'p' }; var r = []; function f() { with (o) { r.push(x); } r.push(x); } f(); r.join()");
        all("2,1", "function f() { var x = 1; var o = {}; with (o) { o.x = 2; var r = [x]; delete o.x; r.push(x); return r.join(); } } f()");
        all("eval", "function f() { eval('function h() { return \"eval\"; }'); return h(); } f()");
        all("5", "var fn; function f() { var z = 1; fn = function () { return z; }; eval('z = 5'); } f(); fn()");
        all("1,2", "function f() { var r = []; { let q = 1; r.push(eval('q')); eval('var w = q + 1'); } r.push(w); return r.join(); } f()");
    }

    /**
     * Global names read and written through the direct path: variables, functions, lexical declarations, built-ins, deleted
     * and redefined properties, accessors, properties that change while the right hand side runs, and names from later scripts.
     * <p>
     * 바로 가는 경로로 읽고 쓰는 전역 이름: 변수, 함수, 렉시컬 선언, 내장 객체, 삭제하거나 다시 정의한 프로퍼티, 접근자, 오른쪽을 실행하는
     * 동안 바뀌는 프로퍼티, 나중 스크립트의 이름.
     */
    public void testGlobals() {
        all("3,4,f", "var g = 1; function f() { g = g + 2; var a = g; g++; return [a, g, 'f'].join(); } f()");
        all("1,2,9", "let L = 1; const K = 9; function f() { var r = [L]; L += 1; r.push(L, K); return r.join(); } f()");
        all("TypeError,ReferenceError", "const K = 1; [attempt(function () { K = 2; }), attempt(function () { return late; })].join()"
                + "; let late; [attempt(function () { K = 2; }), attempt(function () { return later; })].join(); let later;");
        all("5,6", "var r = []; function f() { q = 5; r.push(q); q += 1; r.push(q); delete globalThis.q; } f(); r.join()");
        all("undefined,7,undefined,x", "var r = []; function read() { return typeof h; } r.push(read()); globalThis.h = 7; r.push(h);"
                + "delete globalThis.h; r.push(read()); globalThis.h = 'x'; r.push(h); r.join()");
        all("get,set 2,get", "var log = []; Object.defineProperty(globalThis, 'acc', { configurable: true, get: function () { log.push('get'); return 1; },"
                + " set: function (v) { log.push('set ' + v); } }); acc; acc = 2; acc; log.join()");
        all("7|7|TypeError", "Object.defineProperty(globalThis, 'ro', { value: 7, configurable: true });"
                + "var a = ro; ro = 8; [a, ro].join('|') + '|' + attempt(function () { 'use strict'; ro = 9; })");
        all("2,2", "var v = 1; function f() { v = (delete globalThis.v, 2); return [v, globalThis.v].join(); } f()");
        all("Math,3", "function f() { return typeof Math === 'object' ? 'Math' : 'x'; } var max = Math.max; [f(), max(1, 3)].join()");
    }

    /**
     * Temporal dead zones, constants, redeclaration and named function expressions.
     * <p>
     * 일시적 사각지대, 상수, 다시 선언, 이름 있는 함수식.
     */
    public void testDeadZonesAndConstants() {
        all("ReferenceError,ReferenceError,TypeError",
                "function f() { var r = [attempt(function () { return a; })]; let a = 1; return r; }"
                        + "var x = f()[0];"
                        + "[x, attempt(function () { q = 1; let q; }), attempt(function () { const c = 1; c = 2; })].join()");
        all("function", "(function g() { g = 1; return typeof g; })()");
        all("TypeError", "attempt(function () { 'use strict'; return (function h() { h = 1; })(); })");
        all("2", "function f(a, a) { return a; } f(1, 2)");
        all("1,1,3", "function f(a) { var a; var r = [a]; { function a() {} } r.push(typeof a === 'function' ? 'x' : a); r.push(arguments.length); return r.join(); } f(1, 2, 3)");
    }

    /**
     * Parameters with defaults and destructuring, arguments objects and arrow functions.
     * <p>
     * 기본값과 구조 분해가 있는 매개변수, arguments 객체, 화살표 함수.
     */
    public void testParameters() {
        all("1,1,2", "function f(a, b = () => a) { var a = 2; return [1, b(), a].join(); } f(1)");
        all("3,7", "function f({ x, y }, z = x + y) { return [x, z].join(); } f({ x: 3, y: 4 })");
        all("9,9", "function f(a) { arguments[0] = 9; return [a, (() => arguments[0])()].join(); } f(1)");
        all("own", "var arguments = 'global'; function f(arguments) { return arguments; } f('own')");
    }

    /**
     * Classes, catch clauses, generators and modules of nested scopes.
     * <p>
     * 클래스, catch 절, 제너레이터, 중첩 스코프.
     */
    public void testClassesCatchAndGenerators() {
        all("C,7", "class C { m() { return C.name; } static { this.k = 7; } } [new C().m(), C.k].join()");
        all("x:err", "var r; try { throw 'err'; } catch (x) { r = 'x:' + x; } r");
        all("0,1,2,done", "function* g() { for (let i = 0; i < 3; i++) { yield () => i; } return 'done'; }"
                + "var it = g(); var fs = [it.next().value, it.next().value, it.next().value]; var last = it.next().value;"
                + "fs.map(function (f) { return f(); }).join() + ',' + last");
        all("5,6", "function make() { var s = 5; return { get v() { return s; }, set v(n) { s = n; } }; }"
                + "var o = make(); var a = o.v; o.v = 6; [a, o.v].join()");
        all("2,1", "let level = 1; function f() { let level = 2; return [level, (0, eval)('level')].join(); } f()");
    }
}
