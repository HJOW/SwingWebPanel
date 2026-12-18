package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsBigInt;
import org.duckdns.hjow.swingwebpanel.js.JsNumber;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.HostFunction;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleLinker;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/**
 * "Read the imports" (WebAssembly JS Interface §5). Imports are visited in module
 * order: {@code Get(importObject, moduleName)}, then {@code Get(namespace, name)},
 * so getters run in that order and their exceptions propagate unchanged.
 * A value of the wrong kind is a {@code LinkError}; a missing import object or
 * namespace object is a {@code TypeError}. Type compatibility is checked at
 * instantiation.
 * <p>
 * "read the imports"(WebAssembly JS Interface §5)다. import 를 모듈 순서로 방문해
 * {@code Get(importObject, moduleName)} 뒤 {@code Get(namespace, name)} 을 수행하므로
 * getter 가 그 순서로 실행되고 예외는 그대로 전파된다. 종류가 틀린 값은
 * {@code LinkError}, import 객체나 네임스페이스 객체가 없으면 {@code TypeError} 다.
 * 타입 호환성은 인스턴스화 때 검사한다.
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
     * @param importObject the import object or undefined / 가져오기 객체 또는 undefined
     * @param module       module being instantiated / 인스턴스화할 모듈
     * @param agent        agent of the realm / realm 의 에이전트
     * @return linker with the resolved imports / 해석한 가져오기가 담긴 연결기
     */
    public static ModuleLinker read(JsRealm realm, JsValue importObject, WasmModule module, WasmAgent agent) {
        ModuleLinker linker = new ModuleLinker();
        if (module.getImports().isEmpty()) {
            return linker;
        }
        if (!(importObject instanceof JsObject)) {
            throw WasmErrors.typeError("The import object is required for a module with imports");
        }
        JsObject imports = (JsObject) importObject;
        int functions = 0;
        // 선언 순서대로 읽고 종류를 확인한다.
        for (int index = 0; index < module.getImports().size(); index++) {
            Import entry = module.getImports().get(index);
            JsValue namespaceValue = imports.get(entry.getModule(), imports);
            if (!(namespaceValue instanceof JsObject)) {
                throw WasmErrors.typeError("Import namespace is not an object: " + entry.getModule());
            }
            JsValue value = ((JsObject) namespaceValue).get(entry.getName(), namespaceValue);
            if (entry.getKind() == Import.FUNCTION) {
                FunctionType type = module.getTypes().get(entry.getTypeIndex());
                linker.addAt(index, toFunction(realm, value, type, agent, functions, entry));
                functions++;
            } else if (entry.getKind() == Import.GLOBAL) {
                linker.addAt(index, toGlobal(realm, value, entry.getGlobalType(), agent, entry));
            } else if (entry.getKind() == Import.MEMORY) {
                if (!(value instanceof WasmMemoryObject)) {
                    throw WasmErrors.linkError(realm, "Import is not a WebAssembly.Memory: " + name(entry));
                }
                linker.addAt(index, ((WasmMemoryObject) value).getMemory());
            } else {
                if (!(value instanceof WasmTableObject)) {
                    throw WasmErrors.linkError(realm, "Import is not a WebAssembly.Table: " + name(entry));
                }
                linker.addAt(index, ((WasmTableObject) value).getTable());
            }
        }
        return linker;
    }

    /** Returns the printable import name. / 출력용 import 이름을 반환한다.
     * @param entry import / import
     * @return module and field name / 모듈·필드 이름 */
    private static String name(Import entry) {
        return entry.getModule() + "." + entry.getName();
    }

    /**
     * Converts one imported function: an Exported Function keeps its function, any other callable becomes a host
     * function.
     * 가져온 함수 하나를 변환한다. Exported Function 은 자신의 함수를 쓰고 다른 호출 가능 값은 호스트 함수가 된다.
     *
     * @param realm realm / realm
     * @param value JS value / JS 값
     * @param type  declared function type / 선언된 함수 타입
     * @param agent agent / 에이전트
     * @param ordinal index among imported functions / 가져온 함수 중의 인덱스
     * @param entry import / import
     * @return function instance / 함수 인스턴스
     */
    private static FunctionInstance toFunction(JsRealm realm, JsValue value, FunctionType type, WasmAgent agent,
            int ordinal, Import entry) {
        if (!value.isCallable()) {
            throw WasmErrors.linkError(realm, "Import is not a function: " + name(entry));
        }
        if (value instanceof WasmExportedFunction) {
            return ((WasmExportedFunction) value).getFunction();
        }
        JsImportedFunction function = new JsImportedFunction(realm, value, type, agent);
        function.setOrdinal(ordinal);
        return function;
    }

    /**
     * Converts one imported global: a Number or BigInt creates an immutable global, otherwise a Global object is
     * required.
     * 가져온 전역 하나를 변환한다. Number 나 BigInt 는 불변 전역을 만들고 그 밖에는 Global 객체가 필요하다.
     *
     * @param realm realm / realm
     * @param value JS value / JS 값
     * @param type declared global type / 선언된 전역 타입
     * @param agent agent / 에이전트
     * @param entry import / import
     * @return global instance / 전역 인스턴스
     */
    private static GlobalInstance toGlobal(JsRealm realm, JsValue value, GlobalType type, WasmAgent agent,
            Import entry) {
        if (value instanceof JsNumber || value instanceof JsBigInt) {
            ValueType valueType = type.getValueType();
            if (valueType == ValueType.I64 && value instanceof JsNumber
                    || valueType != ValueType.I64 && value instanceof JsBigInt || valueType == ValueType.V128) {
                throw WasmErrors.linkError(realm, "Import value has the wrong type: " + name(entry));
            }
            WasmValue converted = WasmValueConversions.toWasm(value, valueType, agent);
            return new GlobalInstance(new GlobalType(valueType, false), converted);
        }
        if (value instanceof WasmGlobalObject) {
            return ((WasmGlobalObject) value).getGlobal();
        }
        throw WasmErrors.linkError(realm, "Import is not a WebAssembly.Global: " + name(entry));
    }

    /** A host function that runs a JavaScript function (JS §5.6, "run a host function"). / JavaScript 함수를 실행하는 호스트 함수다(JS §5.6). */
    private static final class JsImportedFunction extends HostFunction {
        /** Realm of the import. / import 가 속한 realm. */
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
            FunctionType type = getType();
            if (usesVector(type)) {
                throw WasmErrors.typeError("Imported JavaScript functions cannot use v128");
            }
            JsValue[] jsArguments = new JsValue[arguments.length];
            // 인수를 JavaScript 값으로 바꾼다.
            for (int index = 0; index < arguments.length; index++) {
                jsArguments[index] = WasmValueConversions.toJs(arguments[index], agent);
            }
            JsValue result = Ops.call(function, Js.UNDEFINED, jsArguments);
            if (type.getResultCount() == 0) {
                return new WasmValue[0];
            }
            if (type.getResultCount() == 1) {
                return new WasmValue[] { WasmValueConversions.toWasm(result, type.getResult(0), agent) };
            }
            return multiple(result, type);
        }

        /** Converts an iterable of multiple results. / 여러 결과의 iterable 을 변환한다.
         * @param result returned value / 반환값
         * @param type signature / 시그니처
         * @return results / 결과 */
        private WasmValue[] multiple(JsValue result, FunctionType type) {
            JsValue method = result instanceof JsObject
                    ? ((JsObject) result).get(WellKnownSymbols.ITERATOR, result) : Js.UNDEFINED;
            if (!method.isCallable()) {
                throw WasmErrors.typeError("Imported function result is not iterable");
            }
            JsValue iterator = Ops.call(method, result, Js.NO_ARGS);
            if (!(iterator instanceof JsObject)) {
                throw WasmErrors.typeError("Imported function result iterator is not an object");
            }
            IteratorRecord record = new IteratorRecord((JsObject) iterator);
            java.util.List<JsValue> values = new java.util.ArrayList<JsValue>();
            // IteratorToList 로 모두 읽은 뒤 변환한다.
            for (JsValue value = record.stepValue(); value != null; value = record.stepValue()) {
                values.add(value);
            }
            if (values.size() != type.getResultCount()) {
                throw WasmErrors.typeError("Imported function returned " + values.size() + " results instead of "
                        + type.getResultCount());
            }
            WasmValue[] converted = new WasmValue[values.size()];
            // 순서대로 결과 타입으로 바꾼다.
            for (int index = 0; index < converted.length; index++) {
                converted[index] = WasmValueConversions.toWasm(values.get(index), type.getResult(index), agent);
            }
            return converted;
        }

        /** Tells whether the signature uses v128. / 시그니처가 v128 을 쓰는지 알려 준다.
         * @param type signature / 시그니처
         * @return true when it does / 쓰면 true */
        private static boolean usesVector(FunctionType type) {
            // 매개변수를 검사한다.
            for (int index = 0; index < type.getParamCount(); index++) {
                if (type.getParam(index) == ValueType.V128) {
                    return true;
                }
            }
            // 결과를 검사한다.
            for (int index = 0; index < type.getResultCount(); index++) {
                if (type.getResult(index) == ValueType.V128) {
                    return true;
                }
            }
            return false;
        }
    }
}
