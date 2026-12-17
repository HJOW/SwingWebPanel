package org.duckdns.hjow.swingwebpanel.wasm.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One data segment (Core §2.5.10): active bytes with a memory index and offset
 * expression, or passive bytes for memory.init.
 * <p>
 * 데이터 세그먼트 하나(Core §2.5.10)이다. active 는 메모리 인덱스·오프셋 식과
 * 바이트를, passive 는 memory.init 용 바이트만 가진다.
 */
public final class DataSegment {
    /** Active mode applied at instantiation. / 인스턴스화 때 적용되는 active 모드. */
    public static final int ACTIVE = 0;

    /** Passive mode kept for memory.init. / memory.init 을 위해 보관하는 passive 모드. */
    public static final int PASSIVE = 1;

    /** Segment mode. / 세그먼트 모드. */
    private final int mode;

    /** Target memory for active segments, else -1. / active 세그먼트의 대상 메모리, 아니면 -1. */
    private final int memoryIndex;

    /** Offset expression for active segments, else null. / active 세그먼트의 오프셋 식, 아니면 null. */
    private final List<Instruction> offset;

    /** Segment bytes. / 세그먼트 바이트. */
    private final byte[] data;

    /**
     * Creates a data segment.
     * 데이터 세그먼트를 만든다.
     *
     * @param mode segment mode / 세그먼트 모드
     * @param memoryIndex target memory or -1 / 대상 메모리 또는 -1
     * @param offset offset expression or null / 오프셋 식 또는 null
     * @param data segment bytes / 세그먼트 바이트
     */
    public DataSegment(int mode, int memoryIndex, List<Instruction> offset, byte[] data) {
        this.mode = mode;
        this.memoryIndex = memoryIndex;
        this.offset = offset == null ? null : Collections.unmodifiableList(new ArrayList<Instruction>(offset));
        this.data = data.clone();
    }

    /**
     * Returns the segment mode.
     * 세그먼트 모드를 반환한다.
     *
     * @return {@link #ACTIVE} or {@link #PASSIVE} / 모드 상수
     */
    public int getMode() {
        return mode;
    }

    /**
     * Returns the target memory of an active segment.
     * active 세그먼트의 대상 메모리를 반환한다.
     *
     * @return memory index or -1 / 메모리 인덱스 또는 -1
     */
    public int getMemoryIndex() {
        return memoryIndex;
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
     * Returns a copy of the segment bytes.
     * 세그먼트 바이트의 복사본을 반환한다.
     *
     * @return data bytes / 데이터 바이트
     */
    public byte[] getData() {
        return data.clone();
    }

    /**
     * Returns the number of segment bytes.
     * 세그먼트 바이트 수를 반환한다.
     *
     * @return byte length / 바이트 길이
     */
    public int length() {
        return data.length;
    }
}
