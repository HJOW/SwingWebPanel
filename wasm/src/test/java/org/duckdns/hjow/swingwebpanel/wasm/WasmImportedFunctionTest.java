package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;

/** Checks calling JS-imported functions from Wasm: conversion, multi-value, thrown identity and re-entry. / Wasm에서 JS 가져오기 함수 호출을 확인한다: 변환, 다중 결과, 던진 값 동일성, 재진입. */
public final class WasmImportedFunctionTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmImportedFunctionTest() {
    }

    /** Runs the imported-function checks. / 가져오기 함수 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        realm.getGlobalObject().defineOwnProperty("importedModule",
                PropertyDescriptor.data(sourceBytes(realm, importedModule()), true, false, true));
        realm.evaluateScript("var thrown = { marker: 'thrown' };"
                + "var inst;"
                + "var imports = { m: {"
                + "  f: function(x) { return x + 1; },"
                + "  pair: function() { return [7, 8n]; },"
                + "  thrower: function() { throw thrown; },"
                + "  reenter: function(x) { return inst.exports.addSelf(x, x); }"
                + "} };"
                + "inst = new WebAssembly.Instance(new WebAssembly.Module(importedModule), imports);"
                + "var ex = inst.exports;", "import.js");
        expect(realm, "ex.callF(1)", "2");
        // 다중 결과 iterable
        expect(realm, "Array.isArray(ex.callPair())", "true");
        expect(realm, "ex.callPair()[0]", "7");
        expect(realm, "ex.callPair()[1].toString()", "8");
        // JS 콜백이 Wasm 으로 재진입하고 돌아온다.
        expect(realm, "ex.callReenter(3)", "6");
        // 던진 값의 동일성
        expect(realm, "var caught; try { ex.callThrower(); } catch (e) { caught = e; } caught === thrown", "true");
        // 결과 개수가 모자라면 TypeError
        realm.evaluateScript("var shortInst = new WebAssembly.Instance(new WebAssembly.Module(importedModule),"
                + " { m: { f: function(x) { return x; }, pair: function() { return [1]; },"
                + " thrower: function() {}, reenter: function(x) { return x; } } });", "import.js");
        expectThrown(realm, "shortInst.exports.callPair()", "TypeError");
        System.out.println("WebAssembly imported function OK");
    }

    /** Module importing f, pair, thrower, reenter and exporting callers. / f, pair, thrower, reenter 를 가져와 호출자를 내보내는 모듈.
     * @return module bytes / 모듈 바이트 */
    private static byte[] importedModule() {
        return concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 20, 4,
                    0x60, 1, 0x7f, 1, 0x7f,
                    0x60, 0, 2, 0x7f, 0x7e,
                    0x60, 0, 0,
                    0x60, 2, 0x7f, 0x7f, 1, 0x7f },
                new byte[] { 2, 40, 4,
                    1, 'm', 1, 'f', 0, 0,
                    1, 'm', 4, 'p', 'a', 'i', 'r', 0, 1,
                    1, 'm', 7, 't', 'h', 'r', 'o', 'w', 'e', 'r', 0, 2,
                    1, 'm', 7, 'r', 'e', 'e', 'n', 't', 'e', 'r', 0, 0 },
                new byte[] { 3, 6, 5, 0, 1, 2, 0, 3 },
                new byte[] { 7, 58, 5,
                    5, 'c', 'a', 'l', 'l', 'F', 0, 4,
                    8, 'c', 'a', 'l', 'l', 'P', 'a', 'i', 'r', 0, 5,
                    11, 'c', 'a', 'l', 'l', 'T', 'h', 'r', 'o', 'w', 'e', 'r', 0, 6,
                    11, 'c', 'a', 'l', 'l', 'R', 'e', 'e', 'n', 't', 'e', 'r', 0, 7,
                    7, 'a', 'd', 'd', 'S', 'e', 'l', 'f', 0, 8 },
                new byte[] { 10, 33, 5,
                    6, 0, 0x20, 0, 0x10, 0, 0x0b,
                    4, 0, 0x10, 1, 0x0b,
                    4, 0, 0x10, 2, 0x0b,
                    6, 0, 0x20, 0, 0x10, 3, 0x0b,
                    7, 0, 0x20, 0, 0x20, 1, 0x6a, 0x0b });
    }

    /** Builds a Uint8Array from bytes. / 바이트로 Uint8Array 를 만든다.
     * @param realm realm / realm
     * @param bytes bytes / 바이트
     * @return typed array value / 타입 배열 값 */
    private static org.duckdns.hjow.swingwebpanel.js.JsValue sourceBytes(JsRealm realm, byte[] bytes) {
        StringBuilder source = new StringBuilder("new Uint8Array([");
        // 바이트를 쉼표로 이어 배열 리터럴을 만든다.
        for (int index = 0; index < bytes.length; index++) {
            if (index > 0) {
                source.append(',');
            }
            source.append(bytes[index] & 0xff);
        }
        source.append("])");
        return realm.evaluateScript(source.toString(), "import.js");
    }

    /** Concatenates byte arrays. / 바이트 배열을 잇는다.
     * @param parts parts / 부분
     * @return joined bytes / 이은 바이트 */
    private static byte[] concat(byte[]... parts) {
        int length = 0;
        // 조각들의 전체 길이를 구한다.
        for (int index = 0; index < parts.length; index++) {
            length += parts[index].length;
        }
        byte[] result = new byte[length];
        int position = 0;
        // 조각을 순서대로 이어 붙인다.
        for (int index = 0; index < parts.length; index++) {
            System.arraycopy(parts[index], 0, result, position, parts[index].length);
            position += parts[index].length;
        }
        return result;
    }

    /** Evaluates an expression and compares its string result. / 식을 실행해 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected text / 기대 텍스트 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = Ops.toString(realm.evaluateScript(source, "import.js"));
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
            realm.evaluateScript(source, "import.js");
            throw new AssertionError("Expected " + expected);
        } catch (JsException failure) {
            JsObject value = failure.getValue(realm) instanceof JsObject
                    ? (JsObject) failure.getValue(realm) : null;
            String actual = value != null ? Ops.toString(value.get("name", value)) : Ops.toString(failure.getValue(realm));
            if (!expected.equals(actual)) {
                throw new AssertionError("Expected " + expected + " but was " + actual);
            }
        }
    }
}
