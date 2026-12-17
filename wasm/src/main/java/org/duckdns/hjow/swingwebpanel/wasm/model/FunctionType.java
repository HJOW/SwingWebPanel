package org.duckdns.hjow.swingwebpanel.wasm.model;

import java.util.Arrays;

/**
 * A function type (Core §2.3.3): parameter value types followed by result value
 * types. WebAssembly 2.0 allows any number of results. Two instances are equal
 * when their parameter and result sequences are equal, which is the structural
 * type equivalence used by validation.
 * <p>
 * 함수 타입(Core §2.3.3)이다. 매개변수 값 타입 뒤에 결과 값 타입이 온다.
 * WebAssembly 2.0 은 여러 결과를 허용한다. 매개변수와 결과 순서가 같으면 두
 * 인스턴스는 같으며, 이는 검증에서 쓰는 구조적 타입 동등성이다.
 */
public final class FunctionType {
    /** Parameter types. / 매개변수 타입. */
    private final ValueType[] params;

    /** Result types. / 결과 타입. */
    private final ValueType[] results;

    /**
     * Creates a function type and copies the arrays.
     * 함수 타입을 만들고 배열을 복사한다.
     *
     * @param params parameter types / 매개변수 타입
     * @param results result types / 결과 타입
     */
    public FunctionType(ValueType[] params, ValueType[] results) {
        if (params == null || results == null) {
            throw new IllegalArgumentException("Function type component is null");
        }
        this.params = params.clone();
        this.results = results.clone();
    }

    /**
     * Returns the number of parameters.
     * 매개변수 수를 반환한다.
     *
     * @return parameter count / 매개변수 수
     */
    public int getParamCount() {
        return params.length;
    }

    /**
     * Returns the number of results.
     * 결과 수를 반환한다.
     *
     * @return result count / 결과 수
     */
    public int getResultCount() {
        return results.length;
    }

    /**
     * Returns one parameter type.
     * 매개변수 타입 하나를 반환한다.
     *
     * @param index parameter index / 매개변수 위치
     * @return parameter type / 매개변수 타입
     */
    public ValueType getParam(int index) {
        return params[index];
    }

    /**
     * Returns one result type.
     * 결과 타입 하나를 반환한다.
     *
     * @param index result index / 결과 위치
     * @return result type / 결과 타입
     */
    public ValueType getResult(int index) {
        return results[index];
    }

    /**
     * Returns a copy of the parameter types.
     * 매개변수 타입의 복사본을 반환한다.
     *
     * @return copied parameter array / 복사한 매개변수 배열
     */
    public ValueType[] getParams() {
        return params.clone();
    }

    /**
     * Returns a copy of the result types.
     * 결과 타입의 복사본을 반환한다.
     *
     * @return copied result array / 복사한 결과 배열
     */
    public ValueType[] getResults() {
        return results.clone();
    }

    /**
     * Compares parameter and result sequences.
     * 매개변수와 결과 순서를 비교한다.
     *
     * @param other other object / 다른 객체
     * @return true when both sequences are equal / 두 순서가 모두 같으면 true
     */
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof FunctionType)) {
            return false;
        }
        FunctionType that = (FunctionType) other;
        return Arrays.equals(params, that.params) && Arrays.equals(results, that.results);
    }

    /**
     * Hashes the parameter and result sequences.
     * 매개변수와 결과 순서로 해시한다.
     *
     * @return hash value / 해시 값
     */
    public int hashCode() {
        return Arrays.hashCode(params) * 31 + Arrays.hashCode(results);
    }

    /**
     * Formats the type in specification notation.
     * 규격 표기로 타입을 나타낸다.
     *
     * @return text such as {@code [i32 i32] -> [i32]} / {@code [i32 i32] -> [i32]} 같은 문자열
     */
    public String toString() {
        return Arrays.toString(params) + " -> " + Arrays.toString(results);
    }
}
