package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.ErrorKind;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmModuleObject;

/** Checks synchronous WebAssembly.Module creation. / 동기 WebAssembly.Module 생성을 확인한다. */
public final class WasmModuleTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmModuleTest() {
    }

    /** Runs the module checks. / 모듈 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        JsValue input = buffer(realm, WasmSampleModules.CONST42_EXPORT_MODULE);
        realm.getGlobalObject().defineOwnProperty("moduleBytes",
                PropertyDescriptor.data(input, true, false, true));
        JsValue module = realm.evaluateScript("new WebAssembly.Module(moduleBytes)", "module.js");
        if (!(module instanceof WasmModuleObject)) {
            throw new AssertionError("Module wrapper class");
        }
        JsObject prototype = (JsObject) realm.evaluateScript("WebAssembly.Module.prototype", "module.js");
        if (((JsObject) module).getPrototypeOf() != prototype) {
            throw new AssertionError("Module prototype");
        }
        WasmModuleObject wrapper = (WasmModuleObject) module;
        if (wrapper.getBytes().length != WasmSampleModules.CONST42_EXPORT_MODULE.length
                || wrapper.getValidatedModule() == null) {
            throw new AssertionError("Module content");
        }
        // 원본 버퍼를 바꿔도 모듈은 바뀌지 않는다.
        realm.evaluateScript("moduleBytes[8] = 99", "module.js");
        if (wrapper.getBytes()[8] != WasmSampleModules.CONST42_EXPORT_MODULE[8]) {
            throw new AssertionError("Module bytes were not copied");
        }
        // new 없이 호출하면 TypeError
        JsException withoutNew = expectFailure(realm, "WebAssembly.Module(moduleBytes)");
        if (withoutNew.getKind() != ErrorKind.TYPE_ERROR) {
            throw new AssertionError("Module without new is not a TypeError");
        }
        // 잘못된 바이트는 CompileError
        JsException badBytes = expectFailure(realm, "new WebAssembly.Module(new Uint8Array([0,97,115]))");
        expectPrototype(realm, badBytes, "CompileError");
        // BufferSource 가 아니면 TypeError
        JsException notBuffer = expectFailure(realm, "new WebAssembly.Module(1)");
        if (notBuffer.getKind() != ErrorKind.TYPE_ERROR) {
            throw new AssertionError("Number argument is not a TypeError");
        }
        // 인수 없는 생성도 TypeError
        if (expectFailure(realm, "new WebAssembly.Module()").getKind() != ErrorKind.TYPE_ERROR) {
            throw new AssertionError("Missing argument is not a TypeError");
        }
        System.out.println("WebAssembly module OK");
    }

    /** Checks that a thrown error has the named namespace prototype. / 던진 오류가 해당 네임스페이스 프로토타입을 갖는지 확인한다.
     * @param realm realm / realm
     * @param thrown thrown exception / 던진 예외
     * @param name CompileError, LinkError or RuntimeError */
    private static void expectPrototype(JsRealm realm, JsException thrown, String name) {
        JsValue value = thrown.getValue(realm);
        if (!(value instanceof JsObject)) {
            throw new AssertionError(name + " is not an object");
        }
        JsObject expected = (JsObject) realm.evaluateScript("WebAssembly." + name + ".prototype", "module.js");
        JsObject current = ((JsObject) value).getPrototypeOf();
        while (current != null) {
            if (current == expected) {
                return;
            }
            current = current.getPrototypeOf();
        }
        throw new AssertionError("Not a " + name);
    }

    /** Runs a source expected to throw. / 던져야 하는 원본을 실행한다.
     * @param realm realm / realm
     * @param source script / 스크립트
     * @return the caught exception / 잡은 예외 */
    private static JsException expectFailure(JsRealm realm, String source) {
        try {
            realm.evaluateScript(source, "module.js");
            throw new AssertionError("Expected a failure: " + source);
        } catch (JsException expected) {
            return expected;
        }
    }

    /** Builds a Uint8Array from bytes. / 바이트로 Uint8Array 를 만든다.
     * @param realm realm / realm
     * @param bytes bytes / 바이트
     * @return typed array value / 타입 배열 값 */
    private static JsValue buffer(JsRealm realm, byte[] bytes) {
        StringBuilder source = new StringBuilder("new Uint8Array([");
        for (int index = 0; index < bytes.length; index++) {
            if (index > 0) {
                source.append(',');
            }
            source.append(bytes[index] & 0xff);
        }
        source.append("])");
        return realm.evaluateScript(source.toString(), "module.js");
    }
}
