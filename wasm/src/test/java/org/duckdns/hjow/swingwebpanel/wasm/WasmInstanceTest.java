package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;

/** Checks synchronous WebAssembly.Instance creation and its exports object. / 동기 WebAssembly.Instance 생성과 내보내기 객체를 확인한다. */
public final class WasmInstanceTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmInstanceTest() {
    }

    /** Runs the instance checks. / 인스턴스 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        define(realm, "addBytes", addModule());
        define(realm, "startBytes", trappingStartModule());
        define(realm, "importBytes", importModule());
        realm.evaluateScript("var addInstance = new WebAssembly.Instance(new WebAssembly.Module(addBytes), {})",
                "instance.js");
        // 내보낸 함수를 실제로 호출한다.
        expect(realm, "addInstance.exports.a(1, 2)", "3");
        expect(realm, "addInstance.exports.b(-1, 1)", "0");
        // 같은 함수의 두 내보내기는 같은 래퍼이고 exports 객체도 하나다.
        expect(realm, "addInstance.exports.a === addInstance.exports.b", "true");
        expect(realm, "addInstance.exports === addInstance.exports", "true");
        expect(realm, "typeof addInstance.exports.a", "function");
        // 시작 함수가 트랩하면 RuntimeError
        expectThrown(realm, "new WebAssembly.Instance(new WebAssembly.Module(startBytes), {})", "RuntimeError");
        // 없는 가져오기 네임스페이스는 TypeError
        expectThrown(realm, "new WebAssembly.Instance(new WebAssembly.Module(importBytes), {})", "TypeError");
        // 시그니처가 다른 함수를 제공하면 LinkError
        define(realm, "mismatchBytes", mismatchedModule());
        expectThrown(realm, "var mismatched = new WebAssembly.Instance(new WebAssembly.Module(mismatchBytes), {}).exports.f;"
                + "new WebAssembly.Instance(new WebAssembly.Module(importBytes), { m: { f: mismatched } })", "LinkError");
        // Module 이 아닌 인수와 잘못된 수신자는 TypeError
        expectThrown(realm, "new WebAssembly.Instance(1, {})", "TypeError");
        expectThrown(realm,
                "Object.getOwnPropertyDescriptor(WebAssembly.Instance.prototype, 'exports').get.call({})",
                "TypeError");
        // instantiate(bytes) 는 {module, instance} 로 resolve 한다.
        realm.evaluateScript("var pair = null;"
                + "WebAssembly.instantiate(addBytes, {}).then(function(v){ pair = v; });", "instance.js");
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(realm);
        expect(realm, "pair.module instanceof WebAssembly.Module", "true");
        expect(realm, "pair.instance instanceof WebAssembly.Instance", "true");
        expect(realm, "pair.instance.exports.a(2, 3)", "5");
        // instantiate(Module) 은 Instance 로 resolve 한다.
        realm.evaluateScript("var direct = null;"
                + "WebAssembly.instantiate(new WebAssembly.Module(addBytes), {}).then(function(v){ direct = v; });",
                "instance.js");
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(realm);
        expect(realm, "direct instanceof WebAssembly.Instance", "true");
        expect(realm, "direct.exports.a(2, 3)", "5");
        // 거부: 잘못된 바이트 CompileError, 없는 가져오기 TypeError, 시작 트랩 RuntimeError. 가져오기는 호출 때 읽으므로 먼저 거부된다.
        realm.evaluateScript("var rejected = [];"
                + "function record(fail) { return function(e) { rejected.push(e.name); }; }"
                + "WebAssembly.instantiate(new Uint8Array([0,97,115])).then(null, record());"
                + "WebAssembly.instantiate(new WebAssembly.Module(importBytes), {}).then(null, record());"
                + "WebAssembly.instantiate(new WebAssembly.Module(startBytes), {}).then(null, record());",
                "instance.js");
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(realm);
        expect(realm, "rejected.join(',')", "TypeError,CompileError,RuntimeError");
        System.out.println("WebAssembly instance OK");
    }

    /** Defines a global with bytes. / 바이트를 전역으로 정의한다.
     * @param realm realm / realm
     * @param name global name / 전역 이름
     * @param bytes bytes / 바이트 */
    private static void define(JsRealm realm, String name, byte[] bytes) {
        StringBuilder source = new StringBuilder("new Uint8Array([");
        // 바이트를 쉼표로 이어 배열 리터럴을 만든다.
        for (int index = 0; index < bytes.length; index++) {
            if (index > 0) {
                source.append(',');
            }
            source.append(bytes[index] & 0xff);
        }
        source.append("])");
        realm.getGlobalObject().defineOwnProperty(name,
                PropertyDescriptor.data(realm.evaluateScript(source.toString(), "instance.js"), true, false, true));
    }

    /** Evaluates an expression and compares its string result. / 식을 실행해 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected text / 기대 텍스트 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = Ops.toString(realm.evaluateScript(source, "instance.js"));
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
            realm.evaluateScript(source, "instance.js");
            throw new AssertionError("Expected " + expected);
        } catch (JsException failure) {
            JsValue value = failure.getValue(realm);
            String actual = value instanceof JsObject
                    ? Ops.toString(((JsObject) value).get("name", (JsObject) value))
                    : Ops.toString(value);
            if (!expected.equals(actual)) {
                throw new AssertionError("Expected " + expected + " but was " + actual);
            }
        }
    }

    /** Module with one (i32,i32)->i32 function exported as a and b. / (i32,i32)->i32 함수를 a, b 로 내보내는 모듈.
     * @return module bytes / 모듈 바이트 */
    private static byte[] addModule() {
        return concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 7, 1, 0x60, 2, 0x7f, 0x7f, 1, 0x7f },
                new byte[] { 3, 2, 1, 0 },
                new byte[] { 7, 9, 2, 1, 'a', 0, 0, 1, 'b', 0, 0 },
                new byte[] { 10, 9, 1, 7, 0, 0x20, 0, 0x20, 1, 0x6a, 0x0b });
    }

    /** Module whose start function traps. / 시작 함수가 트랩하는 모듈.
     * @return module bytes / 모듈 바이트 */
    private static byte[] trappingStartModule() {
        return concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 4, 1, 0x60, 0, 0 },
                new byte[] { 3, 2, 1, 0 },
                new byte[] { 8, 1, 0 },
                new byte[] { 10, 5, 1, 3, 0, 0, 0x0b });
    }

    /** Module exporting a (i32)->i32 function. / (i32)->i32 함수를 내보내는 모듈.
     * @return module bytes / 모듈 바이트 */
    private static byte[] mismatchedModule() {
        return concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 6, 1, 0x60, 1, 0x7f, 1, 0x7f },
                new byte[] { 3, 2, 1, 0 },
                new byte[] { 7, 5, 1, 1, 'f', 0, 0 },
                new byte[] { 10, 6, 1, 4, 0, 0x20, 0, 0x0b });
    }

    /** Module importing m.f without providing it. / m.f 를 제공하지 않는 모듈.
     * @return module bytes / 모듈 바이트 */
    private static byte[] importModule() {
        return concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 4, 1, 0x60, 0, 0 },
                new byte[] { 2, 7, 1, 1, 'm', 1, 'f', 0, 0 });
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
}
