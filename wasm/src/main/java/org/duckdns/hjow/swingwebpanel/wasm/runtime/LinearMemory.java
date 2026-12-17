package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;

/**
 * Runtime linear memory (Core §4.2.8): a growable sequence of 64 KiB pages
 * addressed by an unsigned 32-bit index. Pages are separate arrays so the
 * theoretical 4 GiB space is not limited by the maximum size of one Java
 * array. Failed growth leaves the memory unchanged and returns -1.
 * <p>
 * 실행 중 선형 메모리(Core §4.2.8)이다. 부호 없는 32비트 인덱스로 주소를 매기는
 * 64 KiB 페이지의 증가 가능한 연속이다. 페이지를 따로 둔 배열로 저장해 이론상
 * 4 GiB 공간이 Java 배열 하나의 최대 크기에 제한되지 않는다. 증가 실패는 메모리를
 * 바꾸지 않고 -1 을 반환한다.
 */
public final class LinearMemory {
    /** Page size in bytes. / 바이트 단위 페이지 크기. */
    public static final int PAGE_SIZE = 65536;

    /** Maximum pages of a 32-bit memory. / 32비트 메모리의 최대 페이지 수. */
    public static final int MAX_PAGES = 65536;

    /** Allocated pages. / 할당된 페이지. */
    private final List<byte[]> pages = new ArrayList<byte[]>();

    /** Current size in pages. / 현재 페이지 수. */
    private int size;

    /** Maximum size in pages. / 최대 페이지 수. */
    private final int maximum;

    /**
     * Creates a memory with its declared minimum already allocated.
     * 선언된 최소 크기를 미리 할당해 메모리를 만든다.
     *
     * @param type declared memory type
     */
    public LinearMemory(MemoryType type) {
        if (type == null) {
            throw new IllegalArgumentException("Memory type is null");
        }
        long min = type.getLimits().getMin() & 0xffffffffL;
        long max = type.getLimits().hasMax() ? type.getLimits().getMax() & 0xffffffffL : MAX_PAGES;
        if (min > MAX_PAGES) {
            throw new WasmTrapException("Memory minimum exceeds 65536 pages");
        }
        this.maximum = (int) Math.min(max, MAX_PAGES);
        if (min > maximum) {
            throw new WasmTrapException("Memory minimum exceeds maximum");
        }
        for (int page = 0; page < min; page++) {
            try {
                pages.add(new byte[PAGE_SIZE]);
            } catch (OutOfMemoryError exhausted) {
                // 호스트가 요청한 최소 크기를 할당할 수 없으면 인스턴스화가 실패한다.
                throw new WasmTrapException("Memory allocation failed");
            }
        }
        this.size = (int) min;
    }

    /**
     * Returns the current size in pages.
     * 현재 페이지 수를 반환한다.
     *
     * @return page count / 페이지 수
     */
    public int size() {
        return size;
    }

    /**
     * Returns the current size in bytes as an unsigned long.
     * 현재 바이트 크기를 부호 없는 long 으로 반환한다.
     *
     * @return byte length / 바이트 길이
     */
    public long byteSize() {
        return ((long) size) * PAGE_SIZE;
    }

    /**
     * Returns the maximum size in pages.
     * 최대 페이지 수를 반환한다.
     *
     * @return maximum / 최댓값
     */
    public int maximum() {
        return maximum;
    }

    /**
     * Grows the memory by a page count (Core §4.4.7 memory.grow).
     * If the count is zero or the growth would exceed the maximum or memory,
     * the previous size is returned for success and -1 for failure.
     * <p>
     * 페이지 수만큼 메모리를 증가시킨다(Core §4.4.7 memory.grow).
     * 개수가 0 이거나 최대·메모리를 넘으면 각각 이전 크기 또는 -1 을 반환한다.
     *
     * @param delta zigzag-free unsigned delta held in a Java int / Java int 에 담긴 부호 없는 증가량
     * @return previous page count or -1 / 이전 페이지 수 또는 -1
     */
    public int grow(int delta) {
        long count = delta & 0xffffffffL;
        long target = ((long) size) + count;
        if (target > maximum) {
            return -1;
        }
        int added = 0;
        try {
            for (; added < (int) count; added++) {
                pages.add(new byte[PAGE_SIZE]);
            }
        } catch (OutOfMemoryError exhausted) {
            // 일부만 할당된 페이지를 되돌리고 실패를 알린다.
            for (int index = 0; index < added; index++) {
                pages.remove(pages.size() - 1);
            }
            return -1;
        }
        int previous = size;
        size = (int) target;
        return previous;
    }

    /**
     * Checks that a byte range is inside the memory and traps otherwise.
     * 바이트 범위가 메모리 안인지 확인하고 아니면 트랩한다.
     *
     * @param address unsigned address / 부호 없는 주소
     * @param width access width in bytes / 바이트 단위 접근 폭
     */
    private void checkRange(long address, int width) {
        // 유효 주소는 64비트 수학 정수이다. 2^32 경계에서 되감지 않는다.
        if (address < 0 || address + width > byteSize()) {
            throw new WasmTrapException("out of bounds memory access: address " + address
                    + " width " + width + " size " + byteSize());
        }
    }

    /**
     * Reads one unsigned byte.
     * 부호 없는 바이트 하나를 읽는다.
     *
     * @param address unsigned address / 부호 없는 주소
     * @return byte value / 바이트 값
     */
    public int load8(long address) {
        checkRange(address, 1);
        return pages.get((int) ((address & 0xffffffffL) >>> 16))[(int) (address & 0xffff)] & 0xff;
    }

    /**
     * Writes one byte.
     * 바이트 하나를 쓴다.
     *
     * @param address unsigned address / 부호 없는 주소
     * @param value byte value / 바이트 값
     */
    public void store8(long address, int value) {
        checkRange(address, 1);
        pages.get((int) ((address & 0xffffffffL) >>> 16))[(int) (address & 0xffff)] = (byte) value;
    }

    /**
     * Reads a little-endian integer of 1, 2 or 4 bytes into a signed int.
     * 1·2·4바이트 리틀 엔디언 정수를 부호 있는 int 로 읽는다.
     *
     * @param address unsigned address / 부호 없는 주소
     * @param width 1, 2 or 4 / 1, 2, 4
     * @return loaded bits / 읽은 비트
     */
    public int loadInt(long address, int width) {
        checkRange(address, width);
        int result = 0;
        for (int index = 0; index < width; index++) {
            result |= load8((address & 0xffffffffL) + index) << (index * 8);
        }
        return result;
    }

    /**
     * Writes the low bytes of an int little-endian.
     * int 의 하위 바이트들을 리틀 엔디언으로 쓴다.
     *
     * @param address unsigned address / 부호 없는 주소
     * @param width 1, 2 or 4 / 1, 2, 4
     * @param value value / 값
     */
    public void storeInt(long address, int width, int value) {
        checkRange(address, width);
        for (int index = 0; index < width; index++) {
            store8((address & 0xffffffffL) + index, value >>> (index * 8));
        }
    }

    /**
     * Reads a little-endian 8-byte value.
     * 리틀 엔디언 8바이트 값을 읽는다.
     *
     * @param address unsigned address / 부호 없는 주소
     * @return loaded bits / 읽은 비트
     */
    public long loadLong(long address) {
        checkRange(address, 8);
        long result = 0;
        for (int index = 0; index < 8; index++) {
            result |= ((long) load8((address & 0xffffffffL) + index)) << (index * 8);
        }
        return result;
    }

    /**
     * Writes a little-endian 8-byte value.
     * 리틀 엔디언 8바이트 값을 쓴다.
     *
     * @param address unsigned address / 부호 없는 주소
     * @param value value / 값
     */
    public void storeLong(long address, long value) {
        checkRange(address, 8);
        for (int index = 0; index < 8; index++) {
            store8((address & 0xffffffffL) + index, (int) (value >>> (index * 8)));
        }
    }
}
