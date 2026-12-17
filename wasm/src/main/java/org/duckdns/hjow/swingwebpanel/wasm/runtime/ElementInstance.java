package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;

/**
 * Runtime element segment (Core §4.2.10): reference values that can be copied
 * into a table by {@code table.init} and dropped by {@code elem.drop}.
 * A dropped segment has length zero.
 * <p>
 * 실행 중 요소 세그먼트(Core §4.2.10)이다. {@code table.init} 으로 테이블에 복사하고
 * {@code elem.drop} 으로 버릴 수 있는 참조 값을 담는다. 버린 세그먼트의 길이는 0 이다.
 */
public final class ElementInstance {
    /** Element reference type. / 원소 참조 타입. */
    private final ValueType type;

    /** Element values. / 원소 값. */
    private WasmValue[] elements;

    /** Whether the segment was dropped. / 세그먼트를 버렸는지. */
    private boolean dropped;

    /**
     * Creates an element segment.
     * 요소 세그먼트를 만든다.
     *
     * @param type element reference type / 원소 참조 타입
     * @param elements element values / 원소 값
     */
    public ElementInstance(ValueType type, WasmValue[] elements) {
        this.type = type;
        this.elements = elements.clone();
    }

    /**
     * Returns the element reference type.
     * 원소 참조 타입을 반환한다.
     *
     * @return element type / 원소 타입
     */
    public ValueType getType() {
        return type;
    }

    /**
     * Returns the current length.
     * 현재 길이를 반환한다.
     *
     * @return element count, zero after drop / 원소 수, 버린 뒤에는 0
     */
    public int size() {
        return dropped ? 0 : elements.length;
    }

    /**
     * Returns one element.
     * 원소 하나를 반환한다.
     *
     * @param index element index / 원소 인덱스
     * @return reference value / 참조 값
     */
    public WasmValue get(int index) {
        if (index < 0 || index >= size()) {
            throw new WasmTrapException("Element segment access out of bounds");
        }
        return elements[index];
    }

    /**
     * Drops the segment, which keeps it usable with length zero.
     * 세그먼트를 버린다. 길이 0 으로는 계속 쓸 수 있다.
     */
    public void drop() {
        dropped = true;
        elements = new WasmValue[0];
    }
}
