package org.duckdns.hjow.swingwebpanel.wasm.model;

/**
 * Type of a global (Core §2.3.6): a value type and mutability.
 * <p>
 * 전역의 타입(Core §2.3.6)이다. 값 타입과 가변성을 담는다.
 */
public final class GlobalType {
    /** Stored value type. / 저장되는 값 타입. */
    private final ValueType valueType;

    /** Whether script and code may write the value. / 스크립트와 코드가 값을 쓸 수 있는지. */
    private final boolean mutable;

    /**
     * Creates a global type.
     * 전역 타입을 만든다.
     *
     * @param valueType value type / 값 타입
     * @param mutable mutability / 가변성
     */
    public GlobalType(ValueType valueType, boolean mutable) {
        if (valueType == null) {
            throw new IllegalArgumentException("Global value type is null");
        }
        this.valueType = valueType;
        this.mutable = mutable;
    }

    /**
     * Returns the value type.
     * 값 타입을 반환한다.
     *
     * @return value type / 값 타입
     */
    public ValueType getValueType() {
        return valueType;
    }

    /**
     * Tells whether the global is mutable.
     * 전역이 가변인지 알려 준다.
     *
     * @return true for mutable / 가변이면 true
     */
    public boolean isMutable() {
        return mutable;
    }

    /**
     * Formats the type.
     * 타입을 문자열로 나타낸다.
     *
     * @return text / 문자열
     */
    public String toString() {
        return mutable ? "global (mut " + valueType + ")" : "global " + valueType;
    }
}
