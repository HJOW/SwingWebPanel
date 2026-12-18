package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmAgent;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.HostFunction;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/** Checks the per-resource wrapper cache of the JS binding. / JS 바인딩의 자원별 래퍼 캐시를 확인한다. */
public final class WasmAgentTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmAgentTest() {
    }

    /** Runs the agent checks. / 에이전트 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        JsRealm otherRealm = JsRealm.create();
        WasmAgent first = new WasmAgent(realm);
        WasmAgent second = new WasmAgent(otherRealm);
        FunctionType type = new FunctionType(new ValueType[0], new ValueType[0]);
        HostFunction function = new HostFunction(type) {
            protected WasmValue[] call(Interpreter caller, WasmValue[] arguments) {
                return new WasmValue[0];
            }
        };
        // 같은 자원의 반복 래핑은 같은 래퍼다.
        if (first.wrapFunction(function) != first.wrapFunction(function)) {
            throw new AssertionError("Repeated wrapper differs");
        }
        // 같은 에이전트의 다른 realm 도 이미 만든 객체를 돌려주고 새 객체는 그 realm 에 만든다.
        if (second.wrapFunction(function) != first.wrapFunction(function)) {
            throw new AssertionError("Realms of one agent do not share the object");
        }
        LinearMemory otherRealmMemory = new LinearMemory(new MemoryType(new Limits(0, -1)));
        Object prototype = ((org.duckdns.hjow.swingwebpanel.js.JsObject) second.wrapMemory(otherRealmMemory))
                .getPrototypeOf();
        if (prototype != otherRealm.getIntrinsic("%WebAssembly.Memory.prototype%")) {
            throw new AssertionError("New objects must use the creating realm");
        }
        // 종류가 다르면 같은 주소라도 래퍼가 다르다.
        LinearMemory memory = new LinearMemory(new MemoryType(new Limits(0, -1)));
        LinearMemory otherMemory = new LinearMemory(new MemoryType(new Limits(0, -1)));
        if (first.wrapMemory(memory) == first.wrapMemory(otherMemory)
                || first.wrapMemory(memory) != first.wrapMemory(memory)) {
            throw new AssertionError("Memory wrapper cache");
        }
        TableInstance table = new TableInstance(new TableType(ValueType.FUNCREF, new Limits(0, -1)));
        GlobalInstance global = new GlobalInstance(new GlobalType(ValueType.I32, true), WasmValue.i32(0));
        if (first.wrapTable(table) != first.wrapTable(table)
                || first.wrapGlobal(global) != first.wrapGlobal(global)) {
            throw new AssertionError("Table or global wrapper cache");
        }
        System.out.println("WebAssembly agent OK");
    }
}
