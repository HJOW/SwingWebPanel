package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;

/**
 * Function implemented by the host (Core §4.2.1). The callback receives the
 * calling interpreter, so it may re-enter the same store, and returns values
 * that the caller checks against the declared result types.
 * <p>
 * 호스트가 구현한 함수(Core §4.2.1)이다. 콜백은 호출한 해석기를 받아 같은 저장소에
 * 다시 들어갈 수 있으며, 돌려준 값은 호출자가 선언된 결과 타입과 대조한다.
 */
public abstract class HostFunction extends FunctionInstance {
    /**
     * Creates a host function.
     * 호스트 함수를 만든다.
     *
     * @param type declared type / 선언된 타입
     */
    protected HostFunction(FunctionType type) {
        super(type);
    }

    /**
     * Invokes the host callback with converted arguments.
     * 변환된 인수로 호스트 콜백을 호출한다.
     *
     * @param interpreter calling interpreter / 호출한 해석기
     * @param arguments argument values / 인수 값
     * @return result values / 결과 값
     */
    public final WasmValue[] invoke(Interpreter interpreter, WasmValue[] arguments) {
        WasmValue[] results = call(interpreter, arguments);
        return results == null ? new WasmValue[0] : results;
    }

    /**
     * Runs the host code.
     * 호스트 코드를 실행한다.
     *
     * @param interpreter calling interpreter / 호출한 해석기
     * @param arguments argument values / 인수 값
     * @return result values or null for none / 결과 값 또는 결과가 없으면 null
     */
    protected abstract WasmValue[] call(Interpreter interpreter, WasmValue[] arguments);
}
