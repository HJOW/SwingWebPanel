package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;

/** Checks WebAssembly.Table construction and element access. / WebAssembly.Table 생성과 원소 접근을 확인한다. */
public final class WasmTableTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmTableTest() {
    }

    /** Runs the table checks. / 테이블 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        realm.getGlobalObject().defineOwnProperty("const42",
                PropertyDescriptor.data(const42(realm), true, false, true));
        realm.evaluateScript("var instance = new WebAssembly.Instance(new WebAssembly.Module(const42), {});"
                + "var exported = instance.exports.answer;"
                + "var table = new WebAssembly.Table({ element: 'anyfunc', initial: 2, maximum: 3 });", "table.js");
        expect(realm, "table instanceof WebAssembly.Table", "true");
        expect(realm, "table.length", "2");
        expect(realm, "table.get(0)", "null");
        // 함수 참조 저장·조회는 같은 래퍼를 돌려준다.
        realm.evaluateScript("table.set(0, exported)", "table.js");
        expect(realm, "table.get(0) === exported", "true");
        // 내보낸 함수 호출도 된다.
        expect(realm, "table.get(0)()", "42");
        // 일반 JS 함수와 기본값 없는 funcref 쓰기는 거부된다.
        expectThrown(realm, "table.set(1, function(){})", "TypeError");
        // externref 테이블은 아무 값이나 담고 기본값은 null 이다.
        realm.evaluateScript("var externTable = new WebAssembly.Table({ element: 'externref', initial: 1 });", "table.js");
        expect(realm, "externTable.get(0)", "undefined");
        realm.evaluateScript("externTable.set(0, 'x')", "table.js");
        expect(realm, "externTable.get(0)", "x");
        realm.evaluateScript("externTable.set(0)", "table.js");
        expect(realm, "externTable.get(0)", "undefined");
        // 설명자와 인덱스 오류
        expectThrown(realm, "new WebAssembly.Table({ initial: 1 })", "TypeError");
        expectThrown(realm, "new WebAssembly.Table({ element: 'nope', initial: 1 })", "TypeError");
        expectThrown(realm, "new WebAssembly.Table({ element: 'anyfunc' })", "TypeError");
        expectThrown(realm, "new WebAssembly.Table({ element: 'anyfunc', initial: 2, maximum: 1 })", "RangeError");
        expectThrown(realm, "table.get(5)", "RangeError");
        expectThrown(realm, "table.set(5, null)", "RangeError");
        expectThrown(realm, "WebAssembly.Table({ element: 'anyfunc', initial: 1 })", "TypeError");
        expectThrown(realm, "Object.getOwnPropertyDescriptor(WebAssembly.Table.prototype, 'length').get.call({})",
                "TypeError");
        // grow 는 이전 길이를 돌려주고 새 원소를 값(기본 null)으로 채운다.
        expect(realm, "table.grow(1, null)", "2");
        expect(realm, "table.length", "3");
        expect(realm, "table.get(2)", "null");
        expect(realm, "table.grow(0)", "3");
        expectThrown(realm, "table.grow(1)", "RangeError");
        System.out.println("WebAssembly table OK");
    }

    /** Builds the constant 42 module bytes. / 상수 42 모듈 바이트를 만든다.
     * @param realm realm / realm
     * @return Uint8Array value / Uint8Array 값 */
    private static org.duckdns.hjow.swingwebpanel.js.JsValue const42(JsRealm realm) {
        StringBuilder source = new StringBuilder("new Uint8Array([");
        byte[] bytes = WasmSampleModules.CONST42_EXPORT_MODULE;
        // 바이트를 쉼표로 이어 배열 리터럴을 만든다.
        for (int index = 0; index < bytes.length; index++) {
            if (index > 0) {
                source.append(',');
            }
            source.append(bytes[index] & 0xff);
        }
        source.append("])");
        return realm.evaluateScript(source.toString(), "table.js");
    }

    /** Evaluates an expression and compares its string result. / 식을 실행해 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected text / 기대 텍스트 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = Ops.toString(realm.evaluateScript(source, "table.js"));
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
            realm.evaluateScript(source, "table.js");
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
