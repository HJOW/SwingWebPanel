package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;

/**
 * Runtime function instance (Core §4.2.1): a function type and an invocation.
 * Defined functions and host functions are the two implementations.
 * <p>
 * 실행 중 함수 인스턴스(Core §4.2.1)이다. 함수 타입과 호출 동작을 가진다.
 * 정의 함수와 호스트 함수가 두 구현이다.
 */
public abstract class FunctionInstance {
    /** Declared function type. / 선언된 함수 타입. */
    private final FunctionType type;

    /**
     * Creates a function instance.
     * 함수 인스턴스를 만든다.
     *
     * @param type declared type / 선언된 타입
     */
    protected FunctionInstance(FunctionType type) {
        if (type == null) {
            throw new IllegalArgumentException("Function type is null");
        }
        this.type = type;
    }

    /**
     * Returns the declared type.
     * 선언된 타입을 반환한다.
     *
     * @return function type / 함수 타입
     */
    public FunctionType getType() {
        return type;
    }

    /**
     * Invokes the function with already converted arguments.
     * 이미 변환된 인수로 함수를 호출한다.
     *
     * @param interpreter calling interpreter / 호출한 해석기
     * @param arguments argument values / 인수 값
     * @return result values / 결과 값
     */
    public abstract WasmValue[] invoke(Interpreter interpreter, WasmValue[] arguments);
}
