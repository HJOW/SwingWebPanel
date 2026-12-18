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

    /**
     * The embedder object of this resource (one per agent), such as a JavaScript wrapper.
     * 이 자원의 임베더 객체(에이전트당 하나)다. 예: JavaScript 래퍼.
     */
    private Object embedderObject;

    /** Returns the cached embedder object. / 캐시한 임베더 객체를 반환한다.
     * @return object or null / 객체 또는 null */
    public Object getEmbedderObject() {
        return embedderObject;
    }

    /** Caches the embedder object. / 임베더 객체를 캐시한다.
     * @param object embedder object / 임베더 객체 */
    public void setEmbedderObject(Object object) {
        embedderObject = object;
    }

    /** Index used as the JavaScript name of the function. / 함수의 JavaScript 이름으로 쓰는 인덱스. */
    private int ordinal;

    /** Returns the function index within its defining module or import list. / 정의 모듈이나 import 목록 안의 함수 인덱스를 반환한다.
     * @return index / 인덱스 */
    public int getOrdinal() {
        return ordinal;
    }

    /** Sets the index once when the function is allocated. / 함수를 할당할 때 인덱스를 한 번 지정한다.
     * @param index function index / 함수 인덱스 */
    public void setOrdinal(int index) {
        ordinal = index;
    }
}
