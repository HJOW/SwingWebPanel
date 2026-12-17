package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/** Checks the per-realm WebAssembly namespace installed by the optional provider. / 선택 공급자가 설치하는 realm별 WebAssembly 네임스페이스를 확인한다. */
public final class WasmJsNamespaceTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmJsNamespaceTest() {
    }

    /** Runs the namespace checks. / 네임스페이스 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        expect(realm, "typeof WebAssembly", "object");
        expect(realm, "WebAssembly.Module.name", "Module");
        expect(realm, "WebAssembly.Module.length", "1");
        expect(realm, "WebAssembly.Instance.length", "1");
        expect(realm, "WebAssembly.Memory.length", "0");
        expect(realm, "WebAssembly.Table.length", "1");
        expect(realm, "WebAssembly.Global.length", "1");
        expect(realm, "WebAssembly.Module.prototype.constructor === WebAssembly.Module", "true");
        expect(realm, "WebAssembly.CompileError.prototype instanceof Error", "true");
        expect(realm, "WebAssembly.CompileError.prototype.name", "CompileError");
        expect(realm, "Object.prototype.toString.call(WebAssembly)", "[object WebAssembly]");
        expect(realm, "Object.getOwnPropertyDescriptor(WebAssembly, 'Module').enumerable", "false");
        expect(realm, "Object.getOwnPropertyDescriptor(WebAssembly, 'Module').writable", "true");
        expect(realm, "Object.getOwnPropertyDescriptor(WebAssembly, 'Module').configurable", "true");
        expect(realm, "Object.getOwnPropertyDescriptor(WebAssembly.Module, 'prototype').writable", "false");
        expect(realm, "typeof WebAssembly.Memory.prototype.grow", "function");
        expect(realm, "typeof WebAssembly.Global.prototype.valueOf", "function");
        // 같은 realm 의 반복 조회는 같은 객체다.
        JsValue module = realm.evaluateScript("WebAssembly.Module", "repeat.js");
        if (realm.evaluateScript("WebAssembly.Module", "repeat.js") != module) {
            throw new AssertionError("Repeated lookup returned a different constructor");
        }
        // 별도 realm 은 생성자와 프로토타입을 공유하지 않는다.
        JsRealm other = JsRealm.create();
        if (other.evaluateScript("WebAssembly.Module", "other.js") == module
                || other.evaluateScript("WebAssembly.Module.prototype", "other.js")
                    == realm.evaluateScript("WebAssembly.Module.prototype", "self.js")) {
            throw new AssertionError("Realms share WebAssembly objects");
        }
        // 공급자가 없으면 전역이 없다.
        String previous = System.getProperty(JsRealm.OPTIONAL_PROVIDER_PROPERTY);
        System.setProperty(JsRealm.OPTIONAL_PROVIDER_PROPERTY, "no.such.Provider");
        try {
            expect(JsRealm.create(), "typeof WebAssembly", "undefined");
        } finally {
            if (previous == null) {
                System.clearProperty(JsRealm.OPTIONAL_PROVIDER_PROPERTY);
            } else {
                System.setProperty(JsRealm.OPTIONAL_PROVIDER_PROPERTY, previous);
            }
        }
        System.out.println("WebAssembly namespace OK");
    }

    /** Evaluates an expression and compares its string result. / 식을 실행해 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected text / 기대 텍스트 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = Ops.toString(realm.evaluateScript(source, "namespace.js"));
        if (!expected.equals(actual)) {
            throw new AssertionError(source + " was " + actual + ", expected " + expected);
        }
    }
}
