package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/** Compares the WebAssembly namespace and interface surface with the IDL. / WebAssembly 네임스페이스와 인터페이스 표면을 IDL과 대조한다. */
public final class WasmIdlTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmIdlTest() {
    }

    /** Runs the IDL checks. / IDL 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        // 네임스페이스 구성원
        String[] namespaceMembers = { "Module", "Instance", "Memory", "Table", "Global",
            "CompileError", "LinkError", "RuntimeError",
            "validate", "compile", "instantiate", "compileStreaming", "instantiateStreaming" };
        // 이름 공간의 모든 연산을 확인한다.
        for (int index = 0; index < namespaceMembers.length; index++) {
            expect(realm, "typeof WebAssembly." + namespaceMembers[index], "function");
            expect(realm, "Object.getOwnPropertyDescriptor(WebAssembly, '" + namespaceMembers[index]
                    + "').enumerable", namespaceMembers[index].charAt(0) <= 'Z' ? "false" : "true");
            expect(realm, "Object.getOwnPropertyDescriptor(WebAssembly, '" + namespaceMembers[index]
                    + "').writable", "true");
        }
        // 생성자 이름과 길이, 프로토타입 기술자
        expect(realm, "WebAssembly.Module.name", "Module");
        expect(realm, "WebAssembly.Module.length", "1");
        expect(realm, "WebAssembly.Instance.length", "1");
        expect(realm, "WebAssembly.Memory.length", "1");
        expect(realm, "WebAssembly.Table.length", "1");
        expect(realm, "WebAssembly.Global.length", "1");
        expect(realm, "Object.getOwnPropertyDescriptor(WebAssembly.Module, 'prototype').writable", "false");
        expect(realm, "Object.getOwnPropertyDescriptor(WebAssembly.Module, 'prototype').enumerable", "false");
        expect(realm, "WebAssembly.Module.prototype.constructor === WebAssembly.Module", "true");
        // 정적·인스턴스 메서드의 이름과 길이
        expect(realm, "WebAssembly.Module.imports.length", "1");
        expect(realm, "WebAssembly.Module.exports.length", "1");
        expect(realm, "WebAssembly.Module.customSections.length", "2");
        expect(realm, "WebAssembly.Memory.prototype.grow.length", "1");
        expect(realm, "WebAssembly.Memory.prototype.toFixedLengthBuffer.length", "0");
        expect(realm, "WebAssembly.Memory.prototype.toResizableBuffer.length", "0");
        expect(realm, "WebAssembly.Table.prototype.get.length", "1");
        expect(realm, "WebAssembly.Table.prototype.set.length", "1");
        expect(realm, "WebAssembly.Table.prototype.grow.length", "1");
        expect(realm, "WebAssembly.Global.prototype.valueOf.length", "0");
        // 접근자 기술자
        expect(realm, "typeof Object.getOwnPropertyDescriptor(WebAssembly.Memory.prototype, 'buffer').get", "function");
        expect(realm, "Object.getOwnPropertyDescriptor(WebAssembly.Memory.prototype, 'buffer').set", "undefined");
        expect(realm, "typeof Object.getOwnPropertyDescriptor(WebAssembly.Table.prototype, 'length').get", "function");
        expect(realm, "typeof Object.getOwnPropertyDescriptor(WebAssembly.Global.prototype, 'value').get", "function");
        expect(realm, "typeof Object.getOwnPropertyDescriptor(WebAssembly.Global.prototype, 'value').set", "function");
        expect(realm, "typeof Object.getOwnPropertyDescriptor(WebAssembly.Instance.prototype, 'exports').get", "function");
        // 오류 형식과 브랜드 검사
        expect(realm, "WebAssembly.CompileError.prototype instanceof Error", "true");
        expect(realm, "WebAssembly.LinkError.prototype instanceof Error", "true");
        expect(realm, "WebAssembly.RuntimeError.prototype instanceof Error", "true");
        expectThrown(realm, "WebAssembly.Memory.prototype.grow.call({}, 0)", "TypeError");
        expectThrown(realm, "WebAssembly.Table.prototype.get.call({}, 0)", "TypeError");
        expectThrown(realm, "WebAssembly.Global.prototype.valueOf.call({})", "TypeError");
        expectThrown(realm, "WebAssembly.Module.imports({})", "TypeError");
        // 다른 realm 의 생성자·프로토타입과 공유하지 않는다.
        JsRealm other = JsRealm.create();
        realm.getGlobalObject().defineOwnProperty("otherCompileError",
                org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor.data(
                    other.evaluateScript("WebAssembly.CompileError", "idl.js"), true, false, true));
        expect(realm, "WebAssembly.CompileError === otherCompileError", "false");
        System.out.println("WebAssembly IDL OK");
    }

    /** Evaluates an expression and compares its string result. / 식을 실행해 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected text / 기대 텍스트 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = Ops.toString(realm.evaluateScript(source, "idl.js"));
        if (!expected.equals(actual)) {
            throw new AssertionError(source + " was " + actual);
        }
    }

    /** Runs a source and checks the name of the thrown error. / 원본을 실행해 던진 오류의 이름을 확인한다.
     * @param realm realm / realm
     * @param source script / 스크립트
     * @param expected expected error name / 기대 오류 이름 */
    private static void expectThrown(JsRealm realm, String source, String expected) {
        try {
            realm.evaluateScript(source, "idl.js");
            throw new AssertionError("Expected " + expected);
        } catch (org.duckdns.hjow.swingwebpanel.js.JsException failure) {
            org.duckdns.hjow.swingwebpanel.js.JsObject value =
                    failure.getValue(realm) instanceof org.duckdns.hjow.swingwebpanel.js.JsObject
                    ? (org.duckdns.hjow.swingwebpanel.js.JsObject) failure.getValue(realm) : null;
            String actual = value != null ? Ops.toString(value.get("name", value))
                    : Ops.toString(failure.getValue(realm));
            if (!expected.equals(actual)) {
                throw new AssertionError("Expected " + expected + " but was " + actual);
            }
        }
    }
}
