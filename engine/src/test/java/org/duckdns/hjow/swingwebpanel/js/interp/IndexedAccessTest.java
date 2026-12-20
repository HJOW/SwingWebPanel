package org.duckdns.hjow.swingwebpanel.js.interp;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsOptimizations;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyKeys;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks integer index access (plan item P66-02-a): every case gives the expected result both with the fast paths and
 * without them, so the index entry points behave exactly like the decimal string keys.
 * <p>
 * 정수 인덱스 접근을 확인한다(계획 항목 P66-02-a): 모든 사례가 빠른 경로를 켠 설정과 끈 설정에서 같은 기대 결과를 내므로,
 * 인덱스 진입점이 십진 문자열 키와 똑같이 동작한다.
 */
public class IndexedAccessTest {

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public IndexedAccessTest() {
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
            return Ops.toString(realm.evaluateScript(script, "indexed.js"));
        } catch (JsException e) {
            return "thrown " + e.getMessage();
        }
    }

    /**
     * Checks one script in both settings.
     * <p>
     * 스크립트 하나를 두 설정에서 확인한다.
     *
     * @param expected the expected result text / 기대하는 결과 문자열
     * @param script   the script / 스크립트
     */
    private static void both(String expected, String script) {
        Check.equal(expected, run(script, false), "without fast paths: " + script);
        Check.equal(expected, run(script, true), "with fast paths: " + script);
    }

    /**
     * Checks that a script throws the same error in both settings and that its text contains a fragment.
     * <p>
     * 스크립트가 두 설정에서 같은 오류를 던지고 그 문자열에 조각이 들어 있는지 확인한다.
     *
     * @param fragment text that the error must contain / 오류에 들어 있어야 하는 글
     * @param script   the script / 스크립트
     */
    private static void bothThrow(String fragment, String script) {
        String slow = run(script, false);
        Check.isTrue(slow.startsWith("thrown "), "throws without fast paths: " + script + " -> " + slow);
        Check.contains(slow, fragment, "error text: " + script);
        Check.equal(slow, run(script, true), "same error with fast paths: " + script);
    }

    /**
     * Typed array elements of every kind are read and written by number.
     * <p>
     * 모든 종류의 형식화 배열 요소를 숫자로 읽고 쓴다.
     */
    public void testTypedArrayKinds() {
        both("0,255,1,7", "var u = new Uint8Array(4); u[1] = 255; u[2] = 257; u[3] = 7.9; String(u)");
        both("0,255,0", "var u = new Uint8ClampedArray(3); u[1] = 300; u[2] = -5; String(u)");
        both("-1,127,-128", "var a = new Int8Array(3); a[0] = 255; a[1] = 127; a[2] = 128; String(a)");
        both("65535,-1", "var a = new Uint16Array(1), b = new Int16Array(1); a[0] = -1; b[0] = 65535; String([a[0], b[0]])");
        both("4294967295,-1", "var a = new Uint32Array(1), b = new Int32Array(1); a[0] = -1; b[0] = 4294967295; String([a[0], b[0]])");
        both("1.5,0.10000000149011612", "var f = new Float32Array(2); f[0] = 1.5; f[1] = 0.1; String(f)");
        both("0.1,NaN", "var f = new Float64Array(2); f[0] = 0.1; f[1] = 'x'; String(f)");
        both("1.5,65504", "var f = new Float16Array(2); f[0] = 1.5; f[1] = 65504; String(f)");
        both("-1,18446744073709551615", "var a = new BigInt64Array(1), b = new BigUint64Array(1); a[0] = -1n; b[0] = -1n; String([a[0], b[0]])");
        bothThrow("TypeError", "var a = new BigInt64Array(1); a[0] = 1;");
        bothThrow("TypeError", "var a = new Uint8Array(1); a[0] = 1n;");
    }

    /**
     * Indices outside the array, negative, fractional, -0 and NaN keep their meaning.
     * <p>
     * 배열 밖, 음수, 소수, -0, NaN 인덱스가 원래 의미를 유지한다.
     */
    public void testTypedArrayIndexEdges() {
        both("undefined,undefined,undefined,undefined,5,5",
                "var u = new Uint8Array(2); u[0] = 5; String([String(u[2]), String(u[-1]), String(u[0.5]), String(u[NaN]), u[-0], u[0]])");
        both("5,0|false,false,false,true",
                "var u = new Uint8Array(2); u[0] = 5; u[2] = 9; u[-1] = 9; u[1.5] = 9; u[4294967296] = 9;"
                        + "String(u) + '|' + String([2 in u, -1 in u, 1.5 in u, 1 in u])");
        both("1,2,3", "var log = []; var u = new Uint8Array(1);"
                + "u[5] = { valueOf: function () { log.push(1); return 1; } }; log.push(2);"
                + "u[0] = { valueOf: function () { log.push(3); return 1; } }; String(log)");
        both("7,undefined", "'use strict'; var u = new Uint8Array(1); u[0] = 7; u[1] = 8; String([u[0], String(u[1])])");
        both("undefined,1", "var u = new Uint8Array(2); Object.setPrototypeOf(u, { 5: 'proto' }); u[1] = 1; String([String(u[5]), u[1]])");
        both("3", "var u = new Uint8Array(4); var s = 0; for (var i = 0; i < 4; i++) { u[i] = i & 1; } for (var k = 0; k < 6; k++) { s += u[k] || 0; }"
                + " s + (u[2147483647] === undefined ? 1 : 0)");
    }

    /**
     * Detached, shrunk and length-tracking buffers give undefined and ignore writes.
     * <p>
     * 분리된 버퍼, 줄어든 버퍼, 길이를 따르는 뷰는 undefined 를 주고 쓰기를 무시한다.
     */
    public void testDetachedAndResizableBuffers() {
        both("undefined,0", "var b = new ArrayBuffer(4); var u = new Uint8Array(b); u[1] = 9; b.transfer(); u[1] = 3; String([String(u[1]), u.length])");
        both("7,undefined,2|7,0,0,0",
                "var b = new ArrayBuffer(4, { maxByteLength: 8 }); var u = new Uint8Array(b); u[0] = 7; u[3] = 9; b.resize(2); u[3] = 5;"
                        + "var r = String([u[0], String(u[3]), u.length]); b.resize(4); r + '|' + String(u)");
        both("undefined,0", "var b = new ArrayBuffer(8, { maxByteLength: 16 }); var u = new Uint8Array(b, 4, 4); u[0] = 1; b.resize(6); u[0] = 2;"
                + "String([String(u[0]), u.length])");
        both("0,undefined", "var b = new ArrayBuffer(2, { maxByteLength: 8 }); var u = new Uint8Array(b);"
                + "u[1] = { valueOf: function () { b.resize(1); return 9; } }; String([u[0], String(u[1])])");
        both("5,5", "var s = new SharedArrayBuffer(4); var a = new Uint8Array(s), c = new Uint8Array(s); a[2] = 5; String([a[2], c[2]])");
    }

    /**
     * Arguments objects, strings, String objects and ordinary objects with index keys.
     * <p>
     * arguments 객체, 문자열, String 객체, 인덱스 키를 가진 일반 객체.
     */
    public void testOtherIndexedObjects() {
        both("9,2,9,undefined,4",
                "function f(a, b) { arguments[0] = 9; var r = [a, arguments[1], arguments[0], String(arguments[2])]; arguments[3] = 4;"
                        + " r.push(arguments[3]); return String(r); } f(1, 2)");
        both("1,9,1", "function f(a) { 'use strict'; arguments[0] = 9; return String([a, arguments[0], arguments.length]); } f(1)");
        both("b,undefined,b,undefined,abc", "var s = 'abc', o = new String('abc'); o[1] = 'x'; o[5] = 'y';"
                + "String([s[1], String(s[3]), o[1], String(o[3]), o]) ");
        bothThrow("TypeError", "'use strict'; var o = new String('abc'); o[1] = 'x';");
        both("a,b,g:1,undefined|0,1,2,x",
                "var o = { 1: 'b', x: 0 }; o[0] = 'a'; Object.defineProperty(o, 2, { get: function () { return 'g:' + this[9]; }, enumerable: true });"
                        + "o[9] = 1; var r = String([o[0], o[1], o[2], String(o[3])]); delete o[9]; r + '|' + Object.keys(o)");
        both("set 4,undefined", "var log = []; var o = {}; Object.defineProperty(o, 0, { set: function (v) { log.push('set ' + v); } });"
                + "o[0] = 4; log.push(String(o[0])); String(log)");
        bothThrow("Cannot assign to read only property '0'", "'use strict'; var o = Object.freeze({ 0: 1 }); o[0] = 2;");
        both("1", "var o = Object.freeze({ 0: 1 }); o[0] = 2; o[0]");
        bothThrow("TypeError", "'use strict'; var o = Object.preventExtensions({}); o[3] = 1;");
        both("p,own", "var p = { 3: 'p' }; var o = Object.create(p); var a = o[3]; o[3] = 'own'; String([a, o[3]])");
        both("7,7", "var u = new Uint8Array(2); var o = Object.create(u); o[1] = 7; String([o[1], u[1]])");
        both("fn0", "function f() { } f[0] = 'fn0'; f[0]");
        bothThrow("Cannot read", "var o = null; o[0];");
        bothThrow("Cannot set", "var o; o[0] = 1;");
    }

    /**
     * Proxies receive the same string keys, and arrays keep holes, prototype elements and length growth.
     * <p>
     * 프록시는 같은 문자열 키를 받으며, 배열은 빈 칸과 프로토타입 요소와 길이 증가를 유지한다.
     */
    public void testProxiesAndArrays() {
        both("get string 0,set string 1 5,get string 4294967295,x",
                "var log = []; var p = new Proxy({}, {"
                        + " get: function (t, k) { log.push('get ' + typeof k + ' ' + k); return 'x'; },"
                        + " set: function (t, k, v) { log.push('set ' + typeof k + ' ' + k + ' ' + v); return true; } });"
                        + "var v = p[0]; p[1] = 5; p[4294967295]; log.push(v); String(log)");
        bothThrow("TypeError", "'use strict'; var p = new Proxy({}, { set: function () { return false; } }); p[0] = 1;");
        both("proto,undefined,3,5", "var a = [1, , 3]; Array.prototype[1] = 'proto'; var r = [a[1], String(a[7]), a[2]]; delete Array.prototype[1];"
                + "a[4] = 0; r.push(a.length); String(r)");
        both("2,1,undefined", "var a = [1, 2]; Object.defineProperty(a, 'length', { writable: false }); a[5] = 9; a[0] = 2; String([a[0], a.length - 1, String(a[5])])");
        both("0,1,2,3", "var m = new Map(); for (var i = 0; i < 4; i++) { m[i] = i; } Object.keys(m).join()");
    }

    /**
     * The index entry points of an object and the cached small keys agree with the string keys.
     * <p>
     * 객체의 인덱스 진입점과 작은 키 캐시가 문자열 키와 일치한다.
     */
    public void testEntryPointsMatchStringKeys() {
        JsRealm realm = JsRealm.create();
        JsObject plain = (JsObject) realm.evaluateScript("({ 0: 'zero', 1023: 'last', 1024: 'next' })", "entry.js");
        Check.equal("zero", Ops.toString(plain.getIndex(0, plain)), "default entry point reads the string key");
        Check.isTrue(plain.setIndex(7, Ops.toStringValue(realm.evaluateScript("'seven'", "entry.js")), plain), "default entry point writes");
        Check.equal("seven", Ops.toString(plain.get("7")), "the write used the decimal key");
        JsObject typed = (JsObject) realm.evaluateScript("new Int16Array([5, -6])", "entry.js");
        Check.equal("-6", Ops.toString(typed.getIndex(1, typed)), "typed array entry point");
        Check.isTrue(typed.getIndex(2, typed).isUndefined(), "outside the length");
        Check.isTrue(typed.setIndex(2, typed.getIndex(0, typed), typed), "a write outside the length still succeeds");
        Check.equal("5,-6", Ops.toString(realm.evaluateScript("String(new Int16Array([5, -6]))", "entry.js")), "nothing was stored");
        // 캐시 경계 안팎의 키가 십진 문자열과 같은지 확인한다.
        for (long i = 0; i < 2100; i += 7) {
            Check.equal(Long.toString(i), PropertyKeys.fromIndex(i), "key of index " + i);
        }
        Check.equal("1023", PropertyKeys.fromIndex(1023), "last cached key");
        Check.equal("1024", PropertyKeys.fromIndex(1024), "first uncached key");
        Check.equal("4294967294", PropertyKeys.fromIndex(4294967294L), "largest array index");
    }
}
