package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;

/**
 * Runtime table (Core §4.2.7): a growable vector of reference values of one
 * type. Every range operation checks all bounds before writing, so a failed
 * operation leaves the table unchanged.
 * <p>
 * 실행 중 테이블(Core §4.2.7)이다. 한 타입의 참조 값을 담는 증가 가능한 벡터다.
 * 모든 범위 연산은 쓰기 전에 경계를 모두 확인하므로 실패한 연산은 테이블을 바꾸지 않는다.
 */
public final class TableInstance {
    /** Element reference type. / 원소 참조 타입. */
    private final ValueType elementType;

    /** Maximum element count. / 최대 원소 수. */
    private final int maximum;

    /** Current elements. / 현재 원소. */
    private WasmValue[] elements;

    /**
     * Creates a table with its declared minimum size and null elements.
     * 선언된 최소 크기와 null 원소로 테이블을 만든다.
     *
     * @param type declared table type / 선언된 테이블 타입
     */
    public TableInstance(TableType type) {
        this.elementType = type.getElementType();
        long min = type.getLimits().getMin() & 0xffffffffL;
        long max = type.getLimits().hasMax() ? type.getLimits().getMax() & 0xffffffffL : Integer.MAX_VALUE;
        if (min > Integer.MAX_VALUE || min > Math.min(max, Integer.MAX_VALUE)) {
            throw new WasmTrapException("Table minimum exceeds maximum or Java array size");
        }
        this.maximum = (int) Math.min(max, Integer.MAX_VALUE);
        this.elements = new WasmValue[(int) min];
        // 모든 칸을 null 참조로 초기화한다.
        for (int index = 0; index < elements.length; index++) {
            elements[index] = WasmValue.nullReference(elementType);
        }
    }

    /**
     * Returns the element type.
     * 원소 타입을 반환한다.
     *
     * @return element reference type / 원소 참조 타입
     */
    public ValueType getElementType() {
        return elementType;
    }

    /**
     * Returns the current size.
     * 현재 크기를 반환한다.
     *
     * @return element count / 원소 수
     */
    public int size() {
        return elements.length;
    }

    /**
     * Returns the maximum size.
     * 최대 크기를 반환한다.
     *
     * @return maximum page count / 최대 페이지 수
     */
    public int maximum() {
        return maximum;
    }

    /**
     * Returns one element.
     * 원소 하나를 반환한다.
     *
     * @param index element index / 원소 인덱스
     * @return reference value / 참조 값
     */
    public WasmValue get(int index) {
        if (index < 0 || index >= elements.length) {
            throw new WasmTrapException("Table access out of bounds");
        }
        return elements[index];
    }

    /**
     * Writes one element of the table's type.
     * 테이블 타입의 원소 하나를 쓴다.
     *
     * @param index element index / 원소 인덱스
     * @param value reference value / 참조 값
     */
    public void set(int index, WasmValue value) {
        if (index < 0 || index >= elements.length) {
            throw new WasmTrapException("Table access out of bounds");
        }
        checkType(value);
        elements[index] = value;
    }

    /**
     * Grows the table, filling new elements with a value.
     * 값을 채우며 테이블을 늘린다.
     *
     * @param delta element count / 원소 수
     * @param init initial value of the new elements / 새 원소의 초기 값
     * @return previous size or -1 / 이전 크기 또는 -1
     */
    public int grow(int delta, WasmValue init) {
        checkType(init);
        long count = delta & 0xffffffffL;
        long target = ((long) elements.length) + count;
        if (target > maximum) {
            return -1;
        }
        WasmValue[] grown;
        try {
            grown = new WasmValue[(int) target];
        } catch (OutOfMemoryError exhausted) {
            return -1;
        }
        System.arraycopy(elements, 0, grown, 0, elements.length);
        // 늘어난 칸을 초기값으로 채운다.
        for (int index = elements.length; index < grown.length; index++) {
            grown[index] = init;
        }
        int previous = elements.length;
        elements = grown;
        return previous;
    }

    /**
     * Fills a range with a value.
     * 범위를 값으로 채운다.
     *
     * @param offset start element / 시작 원소
     * @param value fill value / 채울 값
     * @param count element count / 원소 수
     */
    public void fill(int offset, WasmValue value, int count) {
        checkType(value);
        long start = offset & 0xffffffffL;
        long length = count & 0xffffffffL;
        if (start + length > elements.length) {
            throw new WasmTrapException("Table fill out of bounds");
        }
        // 지정한 범위를 같은 참조로 채운다.
        for (long index = 0; index < length; index++) {
            elements[(int) (start + index)] = value;
        }
    }

    /**
     * Copies a range from another table.
     * 다른 테이블에서 범위를 복사한다.
     *
     * @param source source table / 원본 테이블
     * @param destinationOffset destination start / 대상 시작
     * @param sourceOffset source start / 원본 시작
     * @param count element count / 원소 수
     */
    public void copy(TableInstance source, int destinationOffset, int sourceOffset, int count) {
        if (source.elementType != elementType) {
            throw new WasmTrapException("Table copy type mismatch");
        }
        long destination = destinationOffset & 0xffffffffL;
        long from = sourceOffset & 0xffffffffL;
        long length = count & 0xffffffffL;
        if (destination + length > elements.length || from + length > source.elements.length) {
            throw new WasmTrapException("Table copy out of bounds");
        }
        // 같은 테이블에서 겹치는 경우를 위해 임시 배열에 먼저 복사한다.
        WasmValue[] temporary = new WasmValue[(int) length];
        System.arraycopy(source.elements, (int) from, temporary, 0, (int) length);
        System.arraycopy(temporary, 0, elements, (int) destination, (int) length);
    }

    /**
     * Copies a range from an element segment.
     * 요소 세그먼트에서 범위를 복사한다.
     *
     * @param source element segment / 요소 세그먼트
     * @param destinationOffset destination start / 대상 시작
     * @param sourceOffset source start / 원본 시작
     * @param count element count / 원소 수
     */
    public void init(ElementInstance source, int destinationOffset, int sourceOffset, int count) {
        if (source.getType() != elementType) {
            throw new WasmTrapException("Table init type mismatch");
        }
        long destination = destinationOffset & 0xffffffffL;
        long from = sourceOffset & 0xffffffffL;
        long length = count & 0xffffffffL;
        if (destination + length > elements.length || from + length > source.size()) {
            throw new WasmTrapException("Table init out of bounds");
        }
        // 원본 요소를 대상 범위에 복사한다.
        for (long index = 0; index < length; index++) {
            elements[(int) (destination + index)] = source.get((int) (from + index));
        }
    }

    /**
     * Checks that a reference value fits the element type.
     * 참조 값이 원소 타입에 맞는지 확인한다.
     *
     * @param value reference value / 참조 값
     */
    private void checkType(WasmValue value) {
        if (value == null || value.getType() != elementType) {
            throw new WasmTrapException("Table element type mismatch");
        }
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
