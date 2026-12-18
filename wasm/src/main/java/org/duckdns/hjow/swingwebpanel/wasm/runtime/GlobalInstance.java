package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;

/**
 * Runtime global (Core §4.2.4): a type and one mutable value cell.
 * Instances are shared through the store, so two frames that reference the
 * same global address observe each other's writes.
 * <p>
 * 실행 중 전역(Core §4.2.4)이다. 타입과 가변 값 셀 하나를 가진다. 저장소를 통해
 * 공유되므로 같은 전역 주소를 참조하는 두 프레임은 서로의 쓰기를 관찰한다.
 */
public final class GlobalInstance {
    /** Declared type. / 선언된 타입. */
    private final GlobalType type;

    /** Current value. / 현재 값. */
    private WasmValue value;

    /**
     * Creates a global with its initial value.
     * 초기값으로 전역을 만든다.
     *
     * @param type declared type / 선언된 타입
     * @param value initial value / 초기값
     */
    public GlobalInstance(GlobalType type, WasmValue value) {
        if (type == null || value == null || value.getType() != type.getValueType()) {
            throw new IllegalArgumentException("Invalid global initial value");
        }
        this.type = type;
        this.value = value;
    }

    /**
     * Returns the declared type.
     * 선언된 타입을 반환한다.
     *
     * @return global type / 전역 타입
     */
    public GlobalType getType() {
        return type;
    }

    /**
     * Returns the current value.
     * 현재 값을 반환한다.
     *
     * @return value / 값
     */
    public WasmValue get() {
        return value;
    }

    /**
     * Writes a value of the declared type.
     * 선언된 타입의 값을 쓴다.
     *
     * @param newValue new value / 새 값
     */
    public void set(WasmValue newValue) {
        if (newValue == null || newValue.getType() != type.getValueType()) {
            throw new IllegalArgumentException("Global value type mismatch");
        }
        this.value = newValue;
    }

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
}
