package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;

/** Checks WebAssembly.Global construction, value access and import/export identity. / WebAssembly.Global 생성, 값 접근, 가져오기·내보내기 동일성을 확인한다. */
public final class WasmGlobalTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmGlobalTest() {
    }

    /** Runs the global checks. / 전역 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        realm.evaluateScript("var g = new WebAssembly.Global({ value: 'i32', mutable: true }, 7);", "global.js");
        expect(realm, "g instanceof WebAssembly.Global", "true");
        expect(realm, "g.valueOf()", "7");
        expect(realm, "g.value", "7");
        realm.evaluateScript("g.value = 9", "global.js");
        expect(realm, "g.valueOf()", "9");
        // 불변 전역 쓰기는 TypeError
        realm.evaluateScript("var fixed = new WebAssembly.Global({ value: 'i32' }, 1);", "global.js");
        expect(realm, "fixed.value", "1");
        expectThrown(realm, "fixed.value = 2", "TypeError");
        // i64 는 BigInt 이고 기본값은 0n 이다.
        expect(realm, "new WebAssembly.Global({ value: 'i64' }, 5n).valueOf()", "5");
        expect(realm, "new WebAssembly.Global({ value: 'i64' }).valueOf()", "0");
        expectThrown(realm, "new WebAssembly.Global({ value: 'i64' }, 5)", "TypeError");
        // f32 는 한 번 반올림한다.
        expect(realm, "new WebAssembly.Global({ value: 'f32' }, 1.1).valueOf()", "1.100000023841858");
        expect(realm, "new WebAssembly.Global({ value: 'f64' }, -0).valueOf()", "0");
        // externref 는 객체 동일성을 유지하고 기본값은 null 이다.
        realm.evaluateScript("var host = { name: 'host' }; var ref = new WebAssembly.Global({ value: 'externref' }, host);",
                "global.js");
        expect(realm, "ref.valueOf() === host", "true");
        expect(realm, "new WebAssembly.Global({ value: 'externref' }).valueOf()", "undefined");
        // 설명자와 수신자 오류
        expectThrown(realm, "new WebAssembly.Global({})", "TypeError");
        expectThrown(realm, "new WebAssembly.Global({ value: 'nope' }, 1)", "TypeError");
        expectThrown(realm, "WebAssembly.Global({ value: 'i32' }, 1)", "TypeError");
        expectThrown(realm, "WebAssembly.Global.prototype.valueOf.call({})", "TypeError");
        // 가져온 전역과 내보낸 전역은 같은 래퍼이고 값이 공유된다.
        realm.getGlobalObject().defineOwnProperty("globalModule",
                PropertyDescriptor.data(sourceBytes(realm, importGlobalModule()), true, false, true));
        realm.evaluateScript("var sharedGlobal = new WebAssembly.Global({ value: 'i32', mutable: true }, 1);"
                + "var globalInstance = new WebAssembly.Instance(new WebAssembly.Module(globalModule),"
                + " { m: { g: sharedGlobal } });", "global.js");
        expect(realm, "globalInstance.exports.g === sharedGlobal", "true");
        realm.evaluateScript("globalInstance.exports.g.value = 5", "global.js");
        expect(realm, "sharedGlobal.value", "5");
        System.out.println("WebAssembly global OK");
    }

    /** Builds a module importing a mutable i32 global and exporting it. / 가변 i32 전역을 가져와 내보내는 모듈을 만든다.
     * @return module bytes / 모듈 바이트 */
    private static byte[] importGlobalModule() {
        return concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 2, 8, 1, 1, 'm', 1, 'g', 3, 0x7f, 1 },
                new byte[] { 7, 5, 1, 1, 'g', 3, 0 });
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
        return realm.evaluateScript(source.toString(), "global.js");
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
        String actual = Ops.toString(realm.evaluateScript(source, "global.js"));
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
            realm.evaluateScript(source, "global.js");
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
