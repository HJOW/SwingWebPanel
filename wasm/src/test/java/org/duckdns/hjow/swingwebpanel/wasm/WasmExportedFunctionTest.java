package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;

/** Checks calling exported WebAssembly functions from JS: arguments, results and traps. / JS에서 내보낸 WebAssembly 함수 호출을 확인한다: 인수, 결과, 트랩. */
public final class WasmExportedFunctionTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmExportedFunctionTest() {
    }

    /** Runs the exported-function checks. / 내보낸 함수 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        realm.getGlobalObject().defineOwnProperty("functionsModule",
                PropertyDescriptor.data(sourceBytes(realm, functionsModule()), true, false, true));
        realm.evaluateScript("var inst = new WebAssembly.Instance(new WebAssembly.Module(functionsModule), {});"
                + "var ex = inst.exports;", "function.js");
        expect(realm, "ex.add(1, 2)", "3");
        // 빠진 인수는 undefined 로 변환되고 남는 인수는 무시된다.
        expect(realm, "ex.add(1)", "1");
        expect(realm, "ex.add(1, 2, 3)", "3");
        expect(realm, "ex.add('1', '2')", "3");
        expect(realm, "ex.add(1.9, 1.1)", "2");
        // 결과 없음·하나·여러 개
        expect(realm, "ex.none()", "undefined");
        expect(realm, "Array.isArray(ex.pair())", "true");
        expect(realm, "ex.pair()[0]", "1");
        expect(realm, "ex.pair()[1]", "2");
        // i64 인수에 Number 를 넘기면 TypeError
        expectThrown(realm, "ex.i64id(5)", "TypeError");
        expect(realm, "ex.i64id(5n).toString()", "5");
        // Core 트랩은 RuntimeError
        expectThrown(realm, "ex.trap()", "RuntimeError");
        System.out.println("WebAssembly exported function OK");
    }

    /** Module with add, none, pair, i64id and trap exports. / add, none, pair, i64id, trap 내보내기가 있는 모듈.
     * @return module bytes / 모듈 바이트 */
    private static byte[] functionsModule() {
        return concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 20, 4, 0x60, 2, 0x7f, 0x7f, 1, 0x7f, 0x60, 0, 0,
                    0x60, 0, 2, 0x7f, 0x7e, 0x60, 1, 0x7e, 1, 0x7e },
                new byte[] { 3, 6, 5, 0, 1, 2, 3, 1 },
                new byte[] { 7, 36, 5,
                    3, 'a', 'd', 'd', 0, 0,
                    4, 'n', 'o', 'n', 'e', 0, 1,
                    4, 'p', 'a', 'i', 'r', 0, 2,
                    5, 'i', '6', '4', 'i', 'd', 0, 3,
                    4, 't', 'r', 'a', 'p', 0, 4 },
                new byte[] { 10, 28, 5,
                    7, 0, 0x20, 0, 0x20, 1, 0x6a, 0x0b,
                    2, 0, 0x0b,
                    6, 0, 0x41, 1, 0x42, 2, 0x0b,
                    4, 0, 0x20, 0, 0x0b,
                    3, 0, 0, 0x0b });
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
        return realm.evaluateScript(source.toString(), "function.js");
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
        String actual = Ops.toString(realm.evaluateScript(source, "function.js"));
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
            realm.evaluateScript(source, "function.js");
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
