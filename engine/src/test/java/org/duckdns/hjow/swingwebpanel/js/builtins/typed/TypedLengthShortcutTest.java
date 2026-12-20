package org.duckdns.hjow.swingwebpanel.js.builtins.typed;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsOptimizations;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks that reading <code>length</code> of a typed array without calling the built-in getter (plan item P66-04-d) gives the
 * results of the ordinary lookup: own properties, redefined getters, changed prototype chains, proxies, detached and resizable
 * buffers behave the same with and without the shortcut.
 * <p>
 * 형식화 배열의 <code>length</code> 를 내장 getter 호출 없이 읽는 빠른 경로(계획 항목 P66-04-d)가 일반 조회와 같은 결과를 내는지 확인한다:
 * 자체 프로퍼티, 재정의한 getter, 바뀐 프로토타입 체인, 프록시, 분리되거나 크기가 바뀌는 버퍼가 켠 설정과 끈 설정에서 같게 동작한다.
 */
public class TypedLengthShortcutTest {

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public TypedLengthShortcutTest() {
    }

    /**
     * Evaluates a script in a new realm and returns the result text, or the error text of a thrown exception.
     * <p>
     * 새 realm 에서 스크립트를 평가해 결과 문자열을 반환한다. 예외가 나면 그 오류 문자열을 반환한다.
     *
     * @param script the script / 스크립트
     * @param on     true to enable the shortcut / 빠른 경로를 켜려면 true
     * @return the text / 문자열
     */
    private static String run(String script, boolean on) {
        JsRealm realm = JsRealm.create();
        realm.getOptimizations().setEnabled(JsOptimizations.OBJECT_SHAPES, on);
        try {
            return Ops.toString(realm.evaluateScript(script, "length.js"));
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
        Check.equal(expected, run(script, false), "without shortcut: " + script);
        Check.equal(expected, run(script, true), "with shortcut: " + script);
    }

    /**
     * Ordinary reads and changing buffers.
     * <p>
     * 보통 읽기와 바뀌는 버퍼.
     */
    public void testLengthAndBuffers() {
        both("4,2", "var u = new Uint8Array(4), f = new Float64Array(2); [u.length, f.length].join()");
        both("3,1", "var u = new Uint8Array([1, 2, 3, 4]).subarray(1); var s = u.subarray(2); [u.length, s.length].join()");
        both("8,4,0", "var b = new ArrayBuffer(8, { maxByteLength: 16 }); var u = new Uint8Array(b); var a = u.length;"
                + "b.resize(4); var c = u.length; b.transfer(); [a, c, u.length].join()");
        both("6", "class Bytes extends Uint8Array { } String(new Bytes(6).length)");
    }

    /**
     * Redefinitions and unusual prototype chains are honoured.
     * <p>
     * 재정의와 특이한 프로토타입 체인을 따른다.
     */
    public void testRedefinitions() {
        both("9,4", "var u = new Uint8Array(4), v = new Uint8Array(4); Object.defineProperty(u, 'length', { value: 9 }); [u.length, v.length].join()");
        both("sub,4", "class S extends Uint8Array { get length() { return 'sub'; } } [new S(4).length, new Uint8Array(4).length].join()");
        both("4,p", "var u = new Uint8Array(4); var a = u.length; Object.defineProperty(Uint8Array.prototype, 'length',"
                + " { get: function () { return 'p'; }, configurable: true }); [a, u.length].join()");
        both("x,4", "var T = Object.getPrototypeOf(Uint8Array.prototype); var d = Object.getOwnPropertyDescriptor(T, 'length');"
                + "var u = new Uint8Array(4); Object.defineProperty(T, 'length', { value: 'x', configurable: true });"
                + "var a = u.length; Object.defineProperty(T, 'length', d); [a, u.length].join()");
        both("undefined,q", "var u = new Uint8Array(4); Object.setPrototypeOf(u, {}); var a = u.length;"
                + "Object.setPrototypeOf(u, { length: 'q' }); [String(a), u.length].join()");
        both("trap,4", "var u = new Uint8Array(4); Object.setPrototypeOf(u, new Proxy({}, { get: function (t, k) {"
                + " return k === 'length' ? 'trap' : undefined; } })); var a = u.length;"
                + "[a, Reflect.get(Uint8Array.prototype, 'length', new Uint8Array(4))].join()");
        both("TypeError", "var g = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(Uint8Array.prototype), 'length').get;"
                + "try { g.call([]); } catch (e) { e.name; }");
        both("get length,0", "var g = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(Uint8Array.prototype), 'length').get;"
                + "[g.name, g.length].join()");
    }
}
