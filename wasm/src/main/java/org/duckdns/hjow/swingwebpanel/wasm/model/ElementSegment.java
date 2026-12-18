package org.duckdns.hjow.swingwebpanel.wasm.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One element segment (Core §2.5.9). Flags 0–3 store function indices and
 * flags 4–7 store initialization expressions. Active segments carry a table
 * index and offset expression; passive and declarative segments do not.
 * <p>
 * 요소 세그먼트 하나(Core §2.5.9)이다. flags 0–3 은 함수 인덱스를, 4–7 은 초기화
 * 식을 저장한다. active 세그먼트는 테이블 인덱스와 오프셋 식을 가지며 passive와
 * declarative 는 갖지 않는다.
 */
public final class ElementSegment {
    /** Element mode: applied to a table at instantiation. / 테이블에 인스턴스화 때 적용되는 active 모드. */
    public static final int ACTIVE = 0;

    /** Element mode: kept for table.init. / table.init 을 위해 보관하는 passive 모드. */
    public static final int PASSIVE = 1;

    /** Element mode: only declares functions for ref.func. / ref.func 를 위해 함수만 선언하는 declarative 모드. */
    public static final int DECLARATIVE = 2;

    /** Encoding flags 0–7. / 인코딩 flags 0–7. */
    private final int flags;

    /** Mode derived from the flags. / flags 에서 정한 모드. */
    private final int mode;

    /** Target table for active segments, else -1. / active 세그먼트의 대상 테이블, 아니면 -1. */
    private final int tableIndex;

    /** Offset expression for active segments, else null. / active 세그먼트의 오프셋 식, 아니면 null. */
    private final List<Instruction> offset;

    /** Element reference type. / 원소 참조 타입. */
    private final ValueType elementType;

    /** Function indices for flags 0–3, else null. / flags 0–3 의 함수 인덱스, 아니면 null. */
    private final int[] functionIndices;

    /** Initialization expressions for flags 4–7, else null. / flags 4–7 의 초기화 식, 아니면 null. */
    private final List<Instruction[]> expressions;

    /**
     * Creates an element segment.
     * 요소 세그먼트를 만든다.
     *
     * @param flags encoding flags / 인코딩 flags
     * @param mode element mode / 요소 모드
     * @param tableIndex target table or -1 / 대상 테이블 또는 -1
     * @param offset offset expression or null / 오프셋 식 또는 null
     * @param elementType element reference type / 원소 참조 타입
     * @param functionIndices function indices or null / 함수 인덱스 또는 null
     * @param expressions initialization expressions or null / 초기화 식 또는 null
     */
    public ElementSegment(int flags, int mode, int tableIndex, List<Instruction> offset,
            ValueType elementType, int[] functionIndices, List<Instruction[]> expressions) {
        this.flags = flags;
        this.mode = mode;
        this.tableIndex = tableIndex;
        this.offset = offset == null ? null : Collections.unmodifiableList(new ArrayList<Instruction>(offset));
        this.elementType = elementType;
        this.functionIndices = functionIndices == null ? null : functionIndices.clone();
        if (expressions == null) {
            this.expressions = null;
        } else {
            List<Instruction[]> copy = new ArrayList<Instruction[]>(expressions.size());
            // 바깥에서 바꿀 수 없도록 식을 하나씩 복사한다.
            for (int index = 0; index < expressions.size(); index++) {
                copy.add(expressions.get(index).clone());
            }
            this.expressions = Collections.unmodifiableList(copy);
        }
    }

    /**
     * Returns the encoding flags.
     * 인코딩 flags 를 반환한다.
     *
     * @return flags 0–7 / flags 0–7
     */
    public int getFlags() {
        return flags;
    }

    /**
     * Returns the element mode.
     * 요소 모드를 반환한다.
     *
     * @return {@link #ACTIVE}, {@link #PASSIVE} or {@link #DECLARATIVE} / 모드 상수
     */
    public int getMode() {
        return mode;
    }

    /**
     * Returns the target table of an active segment.
     * active 세그먼트의 대상 테이블을 반환한다.
     *
     * @return table index or -1 / 테이블 인덱스 또는 -1
     */
    public int getTableIndex() {
        return tableIndex;
    }

    /**
     * Returns the offset expression of an active segment.
     * active 세그먼트의 오프셋 식을 반환한다.
     *
     * @return read-only expression or null / 읽기 전용 식 또는 null
     */
    public List<Instruction> getOffset() {
        return offset;
    }

    /**
     * Returns the element reference type.
     * 원소 참조 타입을 반환한다.
     *
     * @return element type / 원소 타입
     */
    public ValueType getElementType() {
        return elementType;
    }

    /**
     * Returns the function indices of an index-form segment.
     * 인덱스 형식 세그먼트의 함수 인덱스를 반환한다.
     *
     * @return copied indices or null / 복사한 인덱스 또는 null
     */
    public int[] getFunctionIndices() {
        return functionIndices == null ? null : functionIndices.clone();
    }

    /**
     * Returns the initialization expressions of an expression-form segment.
     * 식 형식 세그먼트의 초기화 식을 반환한다.
     *
     * @return read-only expressions or null / 읽기 전용 식 목록 또는 null
     */
    public List<Instruction[]> getExpressions() {
        return expressions;
    }
}
