package org.duckdns.hjow.swingwebpanel.wasm;

import java.util.ArrayList;
import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmAgent;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmImports;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleLinker;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Store;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/** Checks import-property reading order, types and error propagation. / 가져오기 속성 읽기 순서, 타입, 오류 전파를 확인한다. */
public final class WasmImportsTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmImportsTest() {
    }

    /** Runs the import checks. / 가져오기 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        WasmAgent agent = new WasmAgent(realm);
        Store store = agent.getStore();
        TableInstance table = new TableInstance(new TableType(ValueType.FUNCREF, new Limits(1, -1)));
        LinearMemory memory = new LinearMemory(new MemoryType(new Limits(1, -1)));
        GlobalInstance global = new GlobalInstance(new GlobalType(ValueType.I32, false), WasmValue.i32(0));
        realm.getGlobalObject().defineOwnProperty("tableWrapper",
                PropertyDescriptor.data(agent.wrapTable(table), true, false, true));
        realm.getGlobalObject().defineOwnProperty("memoryWrapper",
                PropertyDescriptor.data(agent.wrapMemory(memory), true, false, true));
        realm.getGlobalObject().defineOwnProperty("globalWrapper",
                PropertyDescriptor.data(agent.wrapGlobal(global), true, false, true));
        WasmModule module = importModule();
        JsValue importObject = realm.evaluateScript(
                "var log = [];"
                + "var namespace = {};"
                + "Object.defineProperty(namespace, 'f', { get: function() { log.push('f'); return function() {}; } });"
                + "Object.defineProperty(namespace, 't', { get: function() { log.push('t'); return tableWrapper; } });"
                + "Object.defineProperty(namespace, 'mem', { get: function() { log.push('mem'); return memoryWrapper; } });"
                + "Object.defineProperty(namespace, 'g', { get: function() { log.push('g'); return globalWrapper; } });"
                + "var imports = {};"
                + "Object.defineProperty(imports, 'm', { get: function() { log.push('m'); return namespace; } });"
                + "imports", "imports.js");
        ModuleLinker linker = WasmImports.read(realm, importObject, module, agent);
        expect(realm, "log.join(',')", "m,f,m,t,m,mem,m,g");
        if (linker.function("m", "f") == null || linker.table("m", "t") != table
                || linker.memory("m", "mem") != memory || linker.global("m", "g") != global) {
            throw new AssertionError("Resolved imports");
        }
        // 없는 네임스페이스는 TypeError
        expectError(realm, "{}", "TypeError");
        // 필드 타입이 틀리면 TypeError
        expectError(realm, "({ m: { f: 1, t: tableWrapper, mem: memoryWrapper, g: globalWrapper } })", "TypeError");
        // getter 예외는 원래 값을 그대로 전파한다
        JsException thrown = expectThrown(realm, "({ get m() { throw 'boom'; } })");
        if (!"boom".equals(Ops.toString(thrown.getValue(realm)))) {
            throw new AssertionError("Getter exception was changed");
        }
        System.out.println("WebAssembly imports OK");
    }

    /** Builds a module with one import of each kind. / 종류마다 가져오기 하나가 있는 모듈을 만든다.
     * @return module / 모듈 */
    private static WasmModule importModule() {
        return new WasmModule(
                Arrays.asList(new FunctionType[] { new FunctionType(new ValueType[0], new ValueType[0]) }),
                Arrays.asList(new Import[] {
                    Import.function("m", "f", 0),
                    Import.table("m", "t", new TableType(ValueType.FUNCREF, new Limits(1, -1))),
                    Import.memory("m", "mem", new MemoryType(new Limits(1, -1))),
                    Import.global("m", "g", new GlobalType(ValueType.I32, false)) }),
                new int[0], new ArrayList<TableType>(), new ArrayList<MemoryType>(),
                new ArrayList<org.duckdns.hjow.swingwebpanel.wasm.model.Global>(),
                new ArrayList<org.duckdns.hjow.swingwebpanel.wasm.model.Export>(), -1,
                new ArrayList<org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment>(),
                new ArrayList<org.duckdns.hjow.swingwebpanel.wasm.model.FunctionBody>(),
                new ArrayList<org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment>(), -1,
                new ArrayList<org.duckdns.hjow.swingwebpanel.wasm.model.CustomSection>());
    }

    /** Evaluates an expression and compares its string result. / 식을 실행해 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected text / 기대 텍스트 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = Ops.toString(realm.evaluateScript(source, "imports.js"));
        if (!expected.equals(actual)) {
            throw new AssertionError(source + " was " + actual);
        }
    }

    /** Checks that reading imports throws a TypeError. / 가져오기 읽기가 TypeError 를 던지는지 확인한다.
     * @param realm realm / realm
     * @param source import object expression / 가져오기 객체 식
     * @param name expected error name / 기대 오류 이름 */
    private static void expectError(JsRealm realm, String source, String name) {
        try {
            WasmImports.read(realm, realm.evaluateScript(source, "imports.js"), importModule(), new WasmAgent(realm));
            throw new AssertionError("Expected " + name);
        } catch (JsException failure) {
            JsValue value = failure.getValue(realm);
            String actual = value instanceof org.duckdns.hjow.swingwebpanel.js.JsObject
                    ? Ops.toString(((org.duckdns.hjow.swingwebpanel.js.JsObject) value).get("name",
                        (org.duckdns.hjow.swingwebpanel.js.JsObject) value))
                    : Ops.toString(value);
            if (!name.equals(actual)) {
                throw new AssertionError("Expected " + name + " but was " + actual);
            }
        }
    }

    /** Runs a source expected to throw and returns the exception. / 던져야 하는 원본을 실행하고 예외를 반환한다.
     * @param realm realm / realm
     * @param source import object expression / 가져오기 객체 식
     * @return caught exception / 잡은 예외 */
    private static JsException expectThrown(JsRealm realm, String source) {
        WasmAgent agent = new WasmAgent(realm);
        try {
            WasmImports.read(realm, realm.evaluateScript(source, "imports.js"), importModule(), agent);
            throw new AssertionError("Expected a thrown value");
        } catch (JsException expected) {
            return expected;
        }
    }
}
