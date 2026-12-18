package org.duckdns.hjow.swingwebpanel.wasm;

import java.util.Arrays;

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
        if (wrapper.getModuleBytes().length != WasmSampleModules.CONST42_EXPORT_MODULE.length
                || wrapper.getValidatedModule() == null) {
            throw new AssertionError("Module content");
        }
        // 원본 버퍼를 바꿔도 모듈은 바뀌지 않는다.
        realm.evaluateScript("moduleBytes[8] = 99", "module.js");
        if (wrapper.getModuleBytes()[8] != WasmSampleModules.CONST42_EXPORT_MODULE[8]) {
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
        // 정적 메타데이터 접근자
        JsValue metadataBytes = buffer(realm, metadataModule());
        realm.getGlobalObject().defineOwnProperty("metadataBytes",
                PropertyDescriptor.data(metadataBytes, true, false, true));
        realm.evaluateScript("var meta = new WebAssembly.Module(metadataBytes)", "module.js");
        expect(realm, "WebAssembly.Module.imports(meta).length", "4");
        expect(realm, "WebAssembly.Module.imports(meta).map(function(e){return e.module+'.'+e.name+':'+e.kind}).join(',')",
                "m.f:function,m.t:table,m.mem:memory,m.g:global");
        expect(realm, "WebAssembly.Module.exports(meta).length", "1");
        expect(realm, "WebAssembly.Module.exports(meta)[0].name + ':' + WebAssembly.Module.exports(meta)[0].kind",
                "f:function");
        expect(realm, "WebAssembly.Module.customSections(meta,'xy').length", "2");
        expect(realm, "new Uint8Array(WebAssembly.Module.customSections(meta,'xy')[0]).join(',')", "1,2,3");
        expect(realm, "new Uint8Array(WebAssembly.Module.customSections(meta,'xy')[1]).join(',')", "9");
        // 반환한 버퍼는 매번 새 사본이다.
        realm.evaluateScript("new Uint8Array(WebAssembly.Module.customSections(meta,'xy')[0])[0] = 99", "module.js");
        expect(realm, "new Uint8Array(WebAssembly.Module.customSections(meta,'xy')[0])[0]", "1");
        expect(realm, "WebAssembly.Module.customSections(meta,'none').length", "0");
        // 빈 모듈은 빈 결과를 준다.
        expect(realm, "WebAssembly.Module.imports(new WebAssembly.Module(new Uint8Array([0,97,115,109,1,0,0,0]))).length", "0");
        expect(realm, "WebAssembly.Module.exports(new WebAssembly.Module(new Uint8Array([0,97,115,109,1,0,0,0]))).length", "0");
        // Module 이 아닌 인수는 TypeError
        if (expectFailure(realm, "WebAssembly.Module.imports(1)").getKind() != ErrorKind.TYPE_ERROR) {
            throw new AssertionError("Metadata without a Module is not a TypeError");
        }
        // compile 은 Promise 를 돌려주고 then 콜백은 마이크로태스크로 실행된다.
        defineBytes(realm, "freshBytes", WasmSampleModules.CONST42_EXPORT_MODULE);
        realm.evaluateScript("var compiled = []; var order = [];"
                + "WebAssembly.compile(freshBytes).then(function(m){ order.push('then');"
                + " compiled.push('ok:' + (m instanceof WebAssembly.Module)); },"
                + " function(e){ compiled.push('error:' + e.name); });"
                + "order.push('sync');"
                + "WebAssembly.compile(new Uint8Array([0,97,115])).then(function(){ compiled.push('bad'); },"
                + " function(e){ compiled.push('bad:' + e.name); });"
                + "WebAssembly.compile(1).then(function(){ compiled.push('num'); },"
                + " function(e){ compiled.push('num:' + e.name); });", "module.js");
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(realm);
        expect(realm, "order.join(',')", "sync,then");
        expect(realm, "compiled.join(',')", "num:TypeError,ok:true,bad:CompileError");
        // Module 은 구조적 복제로 다른 realm 에 전달되고 그 realm 에서 다시 인스턴스화된다.
        JsRealm sourceRealm = JsRealm.create();
        JsRealm targetRealm = JsRealm.create();
        defineBytes(sourceRealm, "cloneBytes", WasmSampleModules.CONST42_EXPORT_MODULE);
        JsValue original = sourceRealm.evaluateScript("new WebAssembly.Module(cloneBytes)", "module.js");
        org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue cloned =
                org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.serialize(sourceRealm, original);
        JsValue restored = org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.deserialize(targetRealm, cloned);
        targetRealm.getGlobalObject().defineOwnProperty("restoredModule",
                PropertyDescriptor.data(restored, true, false, true));
        expect(targetRealm, "restoredModule instanceof WebAssembly.Module", "true");
        expect(targetRealm, "Object.getPrototypeOf(restoredModule) === WebAssembly.Module.prototype", "true");
        expect(targetRealm, "new WebAssembly.Instance(restoredModule, {}).exports.answer()", "42");
        // 저장소용 복제와 전달 목록은 Module 을 금지한다.
        try {
            org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.serializeForStorage(
                    sourceRealm, original, org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.DEFAULT_MAX_BYTES);
            throw new AssertionError("Module was stored");
        } catch (org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredCloneException expected) {
            // DataCloneError 로 이어진다.
        }
        try {
            org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.serialize(sourceRealm, original,
                    org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.DEFAULT_MAX_BYTES,
                    Arrays.asList(new JsObject[] { (JsObject) original }));
            throw new AssertionError("Module was transferred");
        } catch (org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredCloneException expected) {
            // 전달할 수 없다.
        }
        // 다른 에이전트 클러스터로는 받을 수 없고 같은 클러스터는 허용된다.
        sourceRealm.setAgentCluster(new Object());
        targetRealm.setAgentCluster(new Object());
        org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue clusterClone =
                org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.serialize(sourceRealm, original);
        try {
            org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.deserialize(targetRealm, clusterClone);
            throw new AssertionError("Module crossed agent clusters");
        } catch (org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredCloneException expected) {
            // 다른 클러스터는 거부한다.
        }
        Object cluster = new Object();
        sourceRealm.setAgentCluster(cluster);
        targetRealm.setAgentCluster(cluster);
        if (!(org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.deserialize(targetRealm,
                org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.serialize(sourceRealm, original))
                instanceof WasmModuleObject)) {
            throw new AssertionError("Same cluster was rejected");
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
        // 프로토타입 사슬을 따라 찾는다.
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
        // 바이트를 쉼표로 이어 배열 리터럴을 만든다.
        for (int index = 0; index < bytes.length; index++) {
            if (index > 0) {
                source.append(',');
            }
            source.append(bytes[index] & 0xff);
        }
        source.append("])");
        return realm.evaluateScript(source.toString(), "module.js");
    }

    /** Defines a global Uint8Array with bytes. / 바이트로 전역 Uint8Array 를 정의한다.
     * @param realm realm / realm
     * @param name global name / 전역 이름
     * @param bytes bytes / 바이트 */
    private static void defineBytes(JsRealm realm, String name, byte[] bytes) {
        realm.getGlobalObject().defineOwnProperty(name,
                PropertyDescriptor.data(buffer(realm, bytes), true, false, true));
    }

    /** Evaluates an expression and compares its string result. / 식을 실행해 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected text / 기대 텍스트 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = org.duckdns.hjow.swingwebpanel.js.Ops.toString(realm.evaluateScript(source, "module.js"));
        if (!expected.equals(actual)) {
            throw new AssertionError(source + " was " + actual + ", expected " + expected);
        }
    }

    /** Builds a module with four imports, one export and two custom sections. / 가져오기 4개, 내보내기 1개, 사용자 정의 섹션 2개의 모듈을 만든다.
     * @return module bytes / 모듈 바이트 */
    private static byte[] metadataModule() {
        return concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 4, 1, 0x60, 0, 0 },
                new byte[] { 2, 31, 4,
                    1, 'm', 1, 'f', 0, 0,
                    1, 'm', 1, 't', 1, 0x70, 0, 1,
                    1, 'm', 3, 'm', 'e', 'm', 2, 0, 1,
                    1, 'm', 1, 'g', 3, 0x7f, 0 },
                new byte[] { 7, 5, 1, 1, 'f', 0, 0 },
                new byte[] { 0, 6, 2, 'x', 'y', 1, 2, 3 },
                new byte[] { 0, 4, 2, 'x', 'y', 9 });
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
