package org.duckdns.hjow.swingwebpanel.wasm.runtime;

/**
 * Runtime data segment (Core §4.2.11): bytes that can be copied into a memory
 * by {@code memory.init} and dropped by {@code data.drop}. A dropped segment
 * has length zero.
 * <p>
 * 실행 중 데이터 세그먼트(Core §4.2.11)이다. {@code memory.init} 으로 메모리에
 * 복사하고 {@code data.drop} 으로 버릴 수 있는 바이트를 담는다. 버린 세그먼트의
 * 길이는 0 이다.
 */
public final class DataInstance {
    /** Segment bytes. / 세그먼트 바이트. */
    private byte[] data;

    /** Whether the segment was dropped. / 세그먼트를 버렸는지. */
    private boolean dropped;

    /**
     * Creates a data segment.
     * 데이터 세그먼트를 만든다.
     *
     * @param data segment bytes / 세그먼트 바이트
     */
    public DataInstance(byte[] data) {
        this.data = data.clone();
    }

    /**
     * Returns the current length.
     * 현재 길이를 반환한다.
     *
     * @return byte count, zero after drop / 바이트 수, 버린 뒤에는 0
     */
    public int size() {
        return dropped ? 0 : data.length;
    }

    /**
     * Returns a copy of the current bytes.
     * 현재 바이트의 복사본을 반환한다.
     *
     * @return bytes, empty after drop / 바이트, 버린 뒤에는 빈 배열
     */
    public byte[] get() {
        return dropped ? new byte[0] : data.clone();
    }

    /**
     * Drops the segment, which keeps it usable with length zero.
     * 세그먼트를 버린다. 길이 0 으로는 계속 쓸 수 있다.
     */
    public void drop() {
        dropped = true;
        data = new byte[0];
    }
}
