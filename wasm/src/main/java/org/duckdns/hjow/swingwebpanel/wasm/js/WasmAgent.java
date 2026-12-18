package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.ScriptAbortedException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ExecutionLimits;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance;

/**
 * The JavaScript object caches of the WebAssembly JavaScript API (JS §4). Each
 * runtime function, memory, table and global keeps the one JavaScript object
 * created for it, so exporting it again, also into another realm of the same
 * agent, returns the same object. New objects are created in this realm.
 * <p>
 * WebAssembly JavaScript API 의 JavaScript 객체 캐시(JS §4)다. 실행 함수·메모리·
 * 테이블·전역은 자신의 JavaScript 객체 하나를 보관하므로 같은 에이전트의 다른
 * realm 에 다시 내보내도 같은 객체를 돌려준다. 새 객체는 이 realm 에 만든다.
 */
public final class WasmAgent {

    /** Maximum nested WebAssembly calls started from JavaScript. / JavaScript 에서 시작한 최대 WebAssembly 중첩 호출. */
    private static final int MAX_CALL_DEPTH = 20000;

    /** Realm that creates new wrappers. / 새 래퍼를 만드는 realm. */
    private final JsRealm realm;

    /**
     * Creates an agent view for one realm.
     * realm 하나의 에이전트 보기를 만든다.
     *
     * @param realm owning realm / 소유 realm
     */
    public WasmAgent(JsRealm realm) {
        if (realm == null) {
            throw new IllegalArgumentException("Realm is null");
        }
        this.realm = realm;
    }

    /**
     * Returns the owning realm.
     * 소유 realm 을 반환한다.
     *
     * @return realm / realm
     */
    public JsRealm getRealm() {
        return realm;
    }

    /**
     * Returns the Exported Function of a runtime function.
     * 실행 함수의 Exported Function 을 반환한다.
     *
     * @param function function instance / 함수 인스턴스
     * @return cached function object / 캐시한 함수 객체
     */
    public JsObject wrapFunction(FunctionInstance function) {
        Object cached = function.getEmbedderObject();
        if (cached instanceof WasmExportedFunction) {
            return (WasmExportedFunction) cached;
        }
        WasmExportedFunction wrapper = new WasmExportedFunction(this, function);
        function.setEmbedderObject(wrapper);
        return wrapper;
    }

    /**
     * Returns the Memory object of a runtime memory.
     * 실행 메모리의 Memory 객체를 반환한다.
     *
     * @param memory memory instance / 메모리 인스턴스
     * @return cached Memory / 캐시한 Memory
     */
    public JsObject wrapMemory(LinearMemory memory) {
        Object cached = memory.getEmbedderObject();
        if (cached instanceof WasmMemoryObject) {
            return (WasmMemoryObject) cached;
        }
        return new WasmMemoryObject(realm.getIntrinsic(WebIdl.intrinsicName("Memory")), this, memory);
    }

    /**
     * Returns the Table object of a runtime table.
     * 실행 테이블의 Table 객체를 반환한다.
     *
     * @param table table instance / 테이블 인스턴스
     * @return cached Table / 캐시한 Table
     */
    public JsObject wrapTable(TableInstance table) {
        Object cached = table.getEmbedderObject();
        if (cached instanceof WasmTableObject) {
            return (WasmTableObject) cached;
        }
        return new WasmTableObject(realm.getIntrinsic(WebIdl.intrinsicName("Table")), this, table);
    }

    /**
     * Returns the Global object of a runtime global.
     * 실행 전역의 Global 객체를 반환한다.
     *
     * @param global global instance / 전역 인스턴스
     * @return cached Global / 캐시한 Global
     */
    public JsObject wrapGlobal(GlobalInstance global) {
        Object cached = global.getEmbedderObject();
        if (cached instanceof WasmGlobalObject) {
            return (WasmGlobalObject) cached;
        }
        return new WasmGlobalObject(realm.getIntrinsic(WebIdl.intrinsicName("Global")), this, global);
    }

    /**
     * Returns limits for one invocation that honour the realm's cancellation and task time limit.
     * realm 의 취소와 작업 시간 제한을 따르는 호출 한 번의 한도를 반환한다.
     *
     * @return limits / 한도
     */
    ExecutionLimits limits() {
        final org.duckdns.hjow.swingwebpanel.js.ExecutionLimits script = realm.getLimits();
        final long time = script.getMaxTimeMillis();
        final long deadline = time > 0 ? System.currentTimeMillis() + time : Long.MAX_VALUE;
        return new ExecutionLimits(MAX_CALL_DEPTH, Long.MAX_VALUE, new ExecutionLimits.Monitor() {
            /** Aborts on cancellation or an exceeded time limit. / 취소나 시간 초과 시 중단한다. */
            public void check() {
                if (script.isCancelled()) {
                    throw new ScriptAbortedException(ScriptAbortedException.Reason.CANCELLED,
                            "Script execution was cancelled");
                }
                if (System.currentTimeMillis() > deadline) {
                    throw new ScriptAbortedException(ScriptAbortedException.Reason.TIME_LIMIT,
                            "Script time limit exceeded (" + time + " ms)");
                }
            }
        });
    }
}
