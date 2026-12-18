package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsArray;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Store;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmStackExhaustedException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmTrapException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/**
 * An Exported Function (WebAssembly JS Interface §5.6): a built-in function, not
 * a constructor, whose {@code name} is the function index and whose
 * {@code length} is the parameter count. Calling it converts the arguments,
 * runs the WebAssembly function and converts its results.
 * <p>
 * Exported Function(WebAssembly JS Interface §5.6)이다. 생성자가 아닌 내장 함수이며
 * {@code name} 은 함수 인덱스, {@code length} 는 매개변수 수다. 호출하면 인수를
 * 변환하고 WebAssembly 함수를 실행한 뒤 결과를 변환한다.
 */
public final class WasmExportedFunction extends NativeFunction {

    /** The WebAssembly function. / WebAssembly 함수. */
    private final FunctionInstance function;

    /**
     * Creates the function object.
     * 함수 객체를 만든다.
     *
     * @param agent realm agent / realm 에이전트
     * @param function WebAssembly function / WebAssembly 함수
     */
    WasmExportedFunction(WasmAgent agent, FunctionInstance function) {
        super(agent.getRealm(), Integer.toString(function.getOrdinal()), function.getType().getParamCount(),
                new Invoke(agent, function));
        this.function = function;
    }

    /** Returns the wrapped function. / 감싼 함수를 반환한다.
     * @return function instance / 함수 인스턴스 */
    public FunctionInstance getFunction() {
        return function;
    }

    /** The [[Call]] behaviour. / [[Call]] 동작. */
    private static final class Invoke implements NativeFunction.Call {
        /** Realm agent. / realm 에이전트. */
        private final WasmAgent agent;
        /** Called function. / 호출할 함수. */
        private final FunctionInstance function;

        /** Creates the behaviour. / 동작을 만든다.
         * @param agent realm agent / realm 에이전트
         * @param function function / 함수 */
        Invoke(WasmAgent agent, FunctionInstance function) {
            this.agent = agent;
            this.function = function;
        }

        /** Calls the WebAssembly function. / WebAssembly 함수를 호출한다. */
        public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
            FunctionType type = function.getType();
            if (hasVector(type)) {
                throw WasmErrors.typeError("Functions with v128 cannot be called from JavaScript");
            }
            WasmValue[] wasmArguments = new WasmValue[type.getParamCount()];
            // 빠진 인수는 undefined 이며 남는 인수는 무시한다.
            for (int index = 0; index < wasmArguments.length; index++) {
                wasmArguments[index] = WasmValueConversions.toWasm(Js.arg(args, index), type.getParam(index), agent);
            }
            WasmValue[] results;
            try {
                results = new Interpreter(new Store(), agent.limits()).invoke(function, wasmArguments);
            } catch (WasmStackExhaustedException exhausted) {
                throw WasmErrors.rangeError("Maximum call stack size exceeded");
            } catch (WasmTrapException trap) {
                throw WasmErrors.runtimeError(r, trap.getMessage());
            } catch (StackOverflowError exhausted) {
                throw WasmErrors.rangeError("Maximum call stack size exceeded");
            }
            if (results.length == 0) {
                return Js.UNDEFINED;
            }
            if (results.length == 1) {
                return WasmValueConversions.toJs(results[0], agent);
            }
            JsValue[] values = new JsValue[results.length];
            // 다중 결과는 배열이 된다.
            for (int index = 0; index < results.length; index++) {
                values[index] = WasmValueConversions.toJs(results[index], agent);
            }
            return new JsArray(r.getArrayPrototype(), values);
        }

        /** Tells whether the signature uses v128. / 시그니처가 v128 을 쓰는지 알려 준다.
         * @param type signature / 시그니처
         * @return true when a parameter or result is v128 / 매개변수나 결과가 v128 이면 true */
        private static boolean hasVector(FunctionType type) {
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
