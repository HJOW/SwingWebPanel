package org.duckdns.hjow.swingwebpanel.wasm.model;

/**
 * Type of a table (Core §2.3.4): an element reference type and limits.
 * <p>
 * 테이블의 타입(Core §2.3.4)이다. 원소 참조 타입과 한도를 담는다.
 */
public final class TableType {
    /** Type stored in each element. / 각 원소에 저장되는 타입. */
    private final ValueType elementType;

    /** Element count limits. / 원소 수 한도. */
    private final Limits limits;

    /**
     * Creates a table type.
     * 테이블 타입을 만든다.
     *
     * @param elementType reference element type / 참조 원소 타입
     * @param limits element limits / 원소 한도
     */
    public TableType(ValueType elementType, Limits limits) {
        if (elementType == null || !elementType.isReference() || limits == null) {
            throw new IllegalArgumentException("Invalid table type");
        }
        this.elementType = elementType;
        this.limits = limits;
    }

    /**
     * Returns the element type.
     * 원소 타입을 반환한다.
     *
     * @return element type / 원소 타입
     */
    public ValueType getElementType() {
        return elementType;
    }

    /**
     * Returns the element limits.
     * 원소 한도를 반환한다.
     *
     * @return limits / 한도
     */
    public Limits getLimits() {
        return limits;
    }

    /**
     * Formats the type.
     * 타입을 문자열로 나타낸다.
     *
     * @return text / 문자열
     */
    public String toString() {
        return "table " + limits + " " + elementType;
    }
}
