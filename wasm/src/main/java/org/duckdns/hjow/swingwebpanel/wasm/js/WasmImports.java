package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.HostFunction;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleLinker;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/**
 * Reads the JS import object for a module (WebAssembly JS Interface §5, "read
 * the imports"). Import entries are visited in module order and each one does
 * {@code Get(importObject, moduleName)} then {@code Get(namespace, fieldName)},
 * so getters run in that exact order and their exceptions propagate unchanged.
 * Functions may be WebAssembly function wrappers or plain JS callables;
 * tables, memories and globals must be wrappers of this agent.
 * <p>
 * 모듈의 JS 가져오기 객체를 읽는다(WebAssembly JS Interface §5, "read the imports").
 * 가져오기 항목은 모듈 순서로 방문하며 각각
 * {@code Get(importObject, moduleName)} 뒤 {@code Get(namespace, fieldName)} 을
 * 수행하므로 getter 가 그 순서대로 실행되고 예외는 그대로 전파된다. 함수는
 * WebAssembly 함수 래퍼 또는 일반 JS 호출 가능 값일 수 있고, 테이블·메모리·전역은
 * 이 에이전트의 래퍼여야 한다.
 */
public final class WasmImports {

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WasmImports() {
    }

    /**
     * Reads every import of a module into a linker.
     * 모듈의 모든 가져오기를 연결기로 읽는다.
     *
     * @param realm        realm of the JS values / JS 값의 realm
     * @param importObject the import object (undefined means an empty object) / 가져오기 객체(undefined 는 빈 객체)
     * @param module       module being instantiated / 인스턴스화할 모듈
     * @param agent        agent owning the wrappers / 래퍼를 소유한 에이전트
     * @return linker with the resolved imports / 해석한 가져오기가 담긴 연결기
     */
    public static ModuleLinker read(JsRealm realm, JsValue importObject, WasmModule module, WasmAgent agent) {
        JsObject imports;
        if (importObject == null || importObject.isUndefined()) {
            imports = realm.newObject();
        } else if (importObject instanceof JsObject) {
            imports = (JsObject) importObject;
        } else if (importObject.isNull()) {
            throw WasmErrors.typeError("Import object is null");
        } else {
            imports = Ops.toObject(realm, importObject);
        }
        ModuleLinker linker = new ModuleLinker();
        for (int index = 0; index < module.getImports().size(); index++) {
            Import entry = module.getImports().get(index);
            String moduleName = entry.getModule();
            String fieldName = entry.getName();
            // 규격 순서: 모듈 이름 속성을 먼저, 필드 이름 속성을 다음에 읽는다.
            JsValue namespaceValue = imports.get(moduleName, imports);
            if (!(namespaceValue instanceof JsObject)) {
                throw WasmErrors.typeError("Import namespace is not an object: " + moduleName);
            }
            JsObject namespace = (JsObject) namespaceValue;
            JsValue fieldValue = namespace.get(fieldName, namespace);
            if (entry.getKind() == Import.FUNCTION) {
                FunctionType type = module.getTypes().get(entry.getTypeIndex());
                linker.addFunction(moduleName, fieldName, toFunction(realm, fieldValue, type, agent));
            } else if (entry.getKind() == Import.TABLE) {
                if (!(fieldValue instanceof JsObject) || agent.tableOf((JsObject) fieldValue) == null) {
                    throw WasmErrors.typeError("Import is not a WebAssembly.Table: " + fieldName);
                }
                linker.addTable(moduleName, fieldName, agent.tableOf((JsObject) fieldValue));
            } else if (entry.getKind() == Import.MEMORY) {
                if (!(fieldValue instanceof JsObject) || agent.memoryOf((JsObject) fieldValue) == null) {
                    throw WasmErrors.typeError("Import is not a WebAssembly.Memory: " + fieldName);
                }
                linker.addMemory(moduleName, fieldName, agent.memoryOf((JsObject) fieldValue));
            } else {
                if (!(fieldValue instanceof JsObject) || agent.globalOf((JsObject) fieldValue) == null) {
                    throw WasmErrors.typeError("Import is not a WebAssembly.Global: " + fieldName);
                }
                linker.addGlobal(moduleName, fieldName, agent.globalOf((JsObject) fieldValue));
            }
        }
        return linker;
    }

    /**
     * Converts one imported function value: a WebAssembly function wrapper is
     * used directly, a plain JS callable becomes a host function.
     * 가져온 함수 값 하나를 변환한다: WebAssembly 함수 래퍼는 그대로 쓰고 일반 JS
     * 호출 가능 값은 호스트 함수로 만든다.
     *
     * @param realm realm / realm
     * @param value JS value / JS 값
     * @param type  declared function type / 선언된 함수 타입
     * @param agent agent / 에이전트
     * @return function instance / 함수 인스턴스
     */
    private static FunctionInstance toFunction(JsRealm realm, JsValue value, FunctionType type, WasmAgent agent) {
        if (value instanceof JsObject) {
            FunctionInstance wrapped = agent.functionOf((JsObject) value);
            if (wrapped != null) {
                return wrapped;
            }
        }
        if (!value.isCallable()) {
            throw WasmErrors.typeError("Import is not a function");
        }
        return new JsImportedFunction(realm, value, type, agent);
    }

    /**
     * Host function that calls a plain JS function, converting arguments and
     * results with the WebAssembly JS conversions. Multi-value results are not
     * connected here.
     * <p>
     * 일반 JS 함수를 호출하는 호스트 함수다. 인수와 결과를 WebAssembly JS 변환으로
     * 바꾼다. 여러 결과는 이 단계에서 연결하지 않는다.
     */
    private static final class JsImportedFunction extends HostFunction {
        /** Realm of the JS function. / JS 함수의 realm. */
        private final JsRealm realm;

        /** The JS function. / JS 함수. */
        private final JsValue function;

        /** Agent for reference conversions. / 참조 변환용 에이전트. */
        private final WasmAgent agent;

        /**
         * Creates the host function.
         * 호스트 함수를 만든다.
         *
         * @param realm    realm / realm
         * @param function JS function / JS 함수
         * @param type     declared type / 선언 타입
         * @param agent    agent / 에이전트
         */
        JsImportedFunction(JsRealm realm, JsValue function, FunctionType type, WasmAgent agent) {
            super(type);
            this.realm = realm;
            this.function = function;
            this.agent = agent;
        }

        /**
         * Converts arguments, calls the JS function and converts its result.
         * 인수를 변환하고 JS 함수를 호출한 뒤 결과를 변환한다.
         *
         * @param interpreter calling interpreter / 호출한 해석기
         * @param arguments   WebAssembly arguments / WebAssembly 인수
         * @return converted results / 변환한 결과
         */
        protected WasmValue[] call(Interpreter interpreter, WasmValue[] arguments) {
            JsValue[] jsArguments = new JsValue[arguments.length];
            for (int index = 0; index < arguments.length; index++) {
                jsArguments[index] = WasmValueConversions.toJs(arguments[index], agent);
            }
            JsValue result = Ops.call(function, org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED, jsArguments);
            if (getType().getResultCount() == 0) {
                return new WasmValue[0];
            }
            if (getType().getResultCount() == 1) {
                return new WasmValue[] { WasmValueConversions.toWasm(result, getType().getResult(0), agent) };
            }
            // 다중 결과: JS 반환값은 iterable 이어야 하고 개수가 맞아야 한다.
            JsObject iterator = org.duckdns.hjow.swingwebpanel.js.IteratorHelper.getIterator(realm, result);
            WasmValue[] values = new WasmValue[getType().getResultCount()];
            for (int index = 0; index < values.length; index++) {
                JsObject next = (JsObject) Ops.invoke(realm, iterator, "next", new JsValue[0]);
                if (Ops.toBoolean(next.get("done", next))) {
                    throw JsException.typeError("Imported function returned too few results");
                }
                values[index] = WasmValueConversions.toWasm(next.get("value", next),
                        getType().getResult(index), agent);
            }
            return values;
        }
    }
}
