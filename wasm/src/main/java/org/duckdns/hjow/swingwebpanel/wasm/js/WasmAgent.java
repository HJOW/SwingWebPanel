package org.duckdns.hjow.swingwebpanel.wasm.js;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Store;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance;

/**
 * One JavaScript agent of the WebAssembly JavaScript API (JS §4.1–2): its own
 * {@link Store} and the wrapper cache. A wrapper is created once per store
 * address and kind, so exporting the same function, memory, table or global
 * twice returns the same JS object, while two agents have separate stores and
 * therefore separate wrappers even for the same runtime instance.
 * <p>
 * WebAssembly JavaScript API 의 JavaScript 에이전트 하나(JS §4.1–2)이다. 자기
 * {@link Store} 와 래퍼 캐시를 가진다. 래퍼는 저장소 주소와 종류마다 한 번만 만들므로
 * 같은 함수·메모리·테이블·전역을 두 번 내보내면 같은 JS 객체를 돌려주고, 두 에이전트는
 * 저장소가 달라 같은 실행 인스턴스라도 다른 래퍼를 가진다.
 */
public final class WasmAgent {

    /** Realm that owns the wrappers. / 래퍼를 소유하는 realm. */
    private final JsRealm realm;

    /** This agent's store. / 이 에이전트의 저장소. */
    private final Store store = new Store();

    /** Runtime instance to its store address. / 실행 인스턴스에서 저장소 주소로. */
    private final Map<Object, Integer> addresses = new IdentityHashMap<Object, Integer>();

    /** Kind and address to the cached wrapper. / 종류와 주소에서 캐시한 래퍼로. */
    private final Map<String, JsObject> wrappers = new HashMap<String, JsObject>();

    /** Function wrapper back to its runtime function. / 함수 래퍼에서 실행 함수로. */
    private final Map<JsObject, FunctionInstance> wrappedFunctions = new IdentityHashMap<JsObject, FunctionInstance>();

    /** Memory.prototype of the realm, set by the namespace. / 네임스페이스가 지정하는 realm 의 Memory.prototype. */
    private JsObject memoryPrototype;

    /** Table.prototype of the realm. / realm 의 Table.prototype. */
    private JsObject tablePrototype;

    /** Global.prototype of the realm. / realm 의 Global.prototype. */
    private JsObject globalPrototype;

    /** Memory wrapper back to its runtime memory. / 메모리 래퍼에서 실행 메모리로. */
    private final Map<JsObject, LinearMemory> wrappedMemories = new IdentityHashMap<JsObject, LinearMemory>();

    /** Table wrapper back to its runtime table. / 테이블 래퍼에서 실행 테이블로. */
    private final Map<JsObject, TableInstance> wrappedTables = new IdentityHashMap<JsObject, TableInstance>();

    /** Global wrapper back to its runtime global. / 전역 래퍼에서 실행 전역으로. */
    private final Map<JsObject, GlobalInstance> wrappedGlobals = new IdentityHashMap<JsObject, GlobalInstance>();

    /**
     * Creates an agent for one realm.
     * realm 하나의 에이전트를 만든다.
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
     * Returns this agent's store.
     * 이 에이전트의 저장소를 반환한다.
     *
     * @return store / 저장소
     */
    public Store getStore() {
        return store;
    }

    /**
     * Wraps an exported function, reusing the cached wrapper.
     * 내보낸 함수를 감싸며 캐시한 래퍼를 재사용한다.
     *
     * @param function function instance / 함수 인스턴스
     * @return cached wrapper / 캐시한 래퍼
     */
    public JsObject wrapFunction(final FunctionInstance function) {
        int address = addressOf(function);
        String key = "Function:" + address;
        JsObject wrapper = wrappers.get(key);
        if (wrapper == null) {
            wrapper = new org.duckdns.hjow.swingwebpanel.js.NativeFunction(realm, "",
                    function.getType().getParamCount(), new org.duckdns.hjow.swingwebpanel.js.NativeFunction.Call() {
                public org.duckdns.hjow.swingwebpanel.js.JsValue call(JsRealm r,
                        org.duckdns.hjow.swingwebpanel.js.JsValue thisValue,
                        org.duckdns.hjow.swingwebpanel.js.JsValue[] args) {
                    org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue[] wasmArguments =
                            new org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue[function.getType().getParamCount()];
                    // 빠진 인수는 undefined 로, 남는 인수는 무시하고 변환한다.
                    for (int index = 0; index < wasmArguments.length; index++) {
                        wasmArguments[index] = WasmValueConversions.toWasm(
                                org.duckdns.hjow.swingwebpanel.js.Js.arg(args, index),
                                function.getType().getParam(index), WasmAgent.this);
                    }
                    org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue[] results;
                    try {
                        results = new org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter(getStore(),
                                org.duckdns.hjow.swingwebpanel.wasm.runtime.ExecutionLimits.DEFAULT)
                                .invoke(function, wasmArguments);
                    } catch (org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmTrapException trap) {
                        throw WasmErrors.runtimeError(r, trap.getMessage());
                    }
                    if (results.length == 0) {
                        return org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED;
                    }
                    if (results.length == 1) {
                        return WasmValueConversions.toJs(results[0], WasmAgent.this);
                    }
                    org.duckdns.hjow.swingwebpanel.js.JsValue[] values =
                            new org.duckdns.hjow.swingwebpanel.js.JsValue[results.length];
                    for (int index = 0; index < results.length; index++) {
                        values[index] = WasmValueConversions.toJs(results[index], WasmAgent.this);
                    }
                    return new org.duckdns.hjow.swingwebpanel.js.JsArray(r.getArrayPrototype(), values);
                }
            });
            wrappers.put(key, wrapper);
            wrappedFunctions.put((JsObject) wrapper, function);
        }
        return wrapper;
    }

    /**
     * Returns the runtime function behind a wrapper.
     * 래퍼 뒤의 실행 함수를 반환한다.
     *
     * @param wrapper JS wrapper object / JS 래퍼 객체
     * @return function instance or null / 함수 인스턴스 또는 null
     */
    public FunctionInstance functionOf(JsObject wrapper) {
        return wrappedFunctions.get(wrapper);
    }

    /**
     * Wraps an exported memory, reusing the cached wrapper.
     * 내보낸 메모리를 감싸며 캐시한 래퍼를 재사용한다.
     *
     * @param memory memory instance / 메모리 인스턴스
     * @return cached wrapper / 캐시한 래퍼
     */
    public JsObject wrapMemory(LinearMemory memory) {
        int address = addressOf(memory);
        String key = "Memory:" + address;
        JsObject wrapper = wrappers.get(key);
        if (wrapper == null) {
            wrapper = memoryPrototype != null
                    ? new WasmMemoryObject(memoryPrototype, this, memory)
                    : plainWrapper("Memory");
            wrappers.put(key, wrapper);
            wrappedMemories.put(wrapper, memory);
        }
        return wrapper;
    }

    /**
     * Sets the Memory.prototype used by new memory wrappers.
     * 새 메모리 래퍼가 쓰는 Memory.prototype 을 지정한다.
     *
     * @param prototype prototype object / 프로토타입 객체
     */
    public void setMemoryPrototype(JsObject prototype) {
        this.memoryPrototype = prototype;
    }

    /**
     * Returns the runtime memory behind a wrapper.
     * 래퍼 뒤의 실행 메모리를 반환한다.
     *
     * @param wrapper JS wrapper object / JS 래퍼 객체
     * @return memory instance or null / 메모리 인스턴스 또는 null
     */
    public LinearMemory memoryOf(JsObject wrapper) {
        return wrappedMemories.get(wrapper);
    }

    /**
     * Wraps an exported table, reusing the cached wrapper.
     * 내보낸 테이블을 감싸며 캐시한 래퍼를 재사용한다.
     *
     * @param table table instance / 테이블 인스턴스
     * @return cached wrapper / 캐시한 래퍼
     */
    public JsObject wrapTable(TableInstance table) {
        int address = addressOf(table);
        String key = "Table:" + address;
        JsObject wrapper = wrappers.get(key);
        if (wrapper == null) {
            wrapper = tablePrototype != null ? new WasmTableObject(tablePrototype, this, table) : plainWrapper("Table");
            wrappers.put(key, wrapper);
            wrappedTables.put(wrapper, table);
        }
        return wrapper;
    }

    /**
     * Sets the Table.prototype used by new table wrappers.
     * 새 테이블 래퍼가 쓰는 Table.prototype 을 지정한다.
     *
     * @param prototype prototype object / 프로토타입 객체
     */
    public void setTablePrototype(JsObject prototype) {
        this.tablePrototype = prototype;
    }

    /**
     * Returns the runtime table behind a wrapper.
     * 래퍼 뒤의 실행 테이블을 반환한다.
     *
     * @param wrapper JS wrapper object / JS 래퍼 객체
     * @return table instance or null / 테이블 인스턴스 또는 null
     */
    public TableInstance tableOf(JsObject wrapper) {
        return wrappedTables.get(wrapper);
    }

    /**
     * Wraps an exported global, reusing the cached wrapper.
     * 내보낸 전역을 감싸며 캐시한 래퍼를 재사용한다.
     *
     * @param global global instance / 전역 인스턴스
     * @return cached wrapper / 캐시한 래퍼
     */
    public JsObject wrapGlobal(GlobalInstance global) {
        int address = addressOf(global);
        String key = "Global:" + address;
        JsObject wrapper = wrappers.get(key);
        if (wrapper == null) {
            wrapper = globalPrototype != null ? new WasmGlobalObject(globalPrototype, this, global)
                    : plainWrapper("Global");
            wrappers.put(key, wrapper);
            wrappedGlobals.put(wrapper, global);
        }
        return wrapper;
    }

    /**
     * Sets the Global.prototype used by new global wrappers.
     * 새 전역 래퍼가 쓰는 Global.prototype 을 지정한다.
     *
     * @param prototype prototype object / 프로토타입 객체
     */
    public void setGlobalPrototype(JsObject prototype) {
        this.globalPrototype = prototype;
    }

    /**
     * Returns the runtime global behind a wrapper.
     * 래퍼 뒤의 실행 전역을 반환한다.
     *
     * @param wrapper JS wrapper object / JS 래퍼 객체
     * @return global instance or null / 전역 인스턴스 또는 null
     */
    public GlobalInstance globalOf(JsObject wrapper) {
        return wrappedGlobals.get(wrapper);
    }

    /**
     * Returns the store address of an instance, allocating it on first use.
     * 인스턴스의 저장소 주소를 반환하며 처음 쓸 때 할당한다.
     *
     * @param instance runtime instance / 실행 인스턴스
     * @return store address / 저장소 주소
     */
    public int addressOf(Object instance) {
        Integer address = addresses.get(instance);
        if (address == null) {
            address = Integer.valueOf(store.allocate(instance));
            addresses.put(instance, address);
        }
        return address.intValue();
    }

    /**
     * Returns the cached wrapper of an instance for one kind, creating it on
     * first use. The placeholder wrappers are plain objects tagged with their
     * kind; the interface rows replace them with real JS interface objects.
     * 종류에 대한 인스턴스의 캐시 래퍼를 반환하며 처음 쓸 때 만든다. 자리 래퍼는
     * 종류를 표시한 보통 객체이며 인터페이스 행에서 실제 JS 인터페이스 객체로 바꾼다.
     *
     * @param instance runtime instance / 실행 인스턴스
     * @param kind     wrapper kind name / 래퍼 종류 이름
     * @return cached wrapper / 캐시한 래퍼
     */
    private JsObject plainWrapper(String kind) {
        JsObject wrapper = new JsObject(realm.getObjectPrototype());
        wrapper.defineOwnProperty(WellKnownSymbols.TO_STRING_TAG,
                PropertyDescriptor.data(JsString.of(kind), false, false, true));
        return wrapper;
    }

    /**
     * Returns the cached plain wrapper of an instance for one kind.
     * 종류에 대한 인스턴스의 캐시한 일반 래퍼를 반환한다.
     *
     * @param instance runtime instance / 실행 인스턴스
     * @param kind     wrapper kind name / 래퍼 종류 이름
     * @return cached wrapper / 캐시한 래퍼
     */
    private JsObject wrap(Object instance, String kind) {
        if (instance == null) {
            throw new IllegalArgumentException("Instance is null");
        }
        int address = addressOf(instance);
        String key = kind + ":" + address;
        JsObject wrapper = wrappers.get(key);
        if (wrapper == null) {
            wrapper = new JsObject(realm.getObjectPrototype());
            wrapper.defineOwnProperty(WellKnownSymbols.TO_STRING_TAG,
                    PropertyDescriptor.data(JsString.of(kind), false, false, true));
            wrappers.put(key, wrapper);
        }
        return wrapper;
    }
}
