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

/** Checks the per-agent store and wrapper cache of the JS binding. / JS 바인딩의 에이전트별 저장소와 래퍼 캐시를 확인한다. */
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
        // 별도 agent 는 같은 주소 번호를 다른 자원에 쓰고 래퍼도 공유하지 않는다.
        if (first.addressOf(function) != 0 || second.addressOf(function) != 0) {
            throw new AssertionError("First address is not zero");
        }
        if (first.getStore() == second.getStore()) {
            throw new AssertionError("Agents share the store");
        }
        // 한 저장소의 할당이 다른 저장소의 주소 공간에 나타나지 않는다.
        LinearMemory addressProbe = new LinearMemory(new MemoryType(new Limits(0, -1)));
        first.wrapMemory(addressProbe);
        if (first.getStore().size() != 2 || second.getStore().size() != 1) {
            throw new AssertionError("Store address spaces are not independent");
        }
        if (first.wrapFunction(function) == second.wrapFunction(function)) {
            throw new AssertionError("Agents share a wrapper");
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
