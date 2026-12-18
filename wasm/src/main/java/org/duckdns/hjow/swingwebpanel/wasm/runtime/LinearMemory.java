package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;

/**
 * Runtime linear memory (Core §4.2.8): a growable byte array addressed by an
 * unsigned 32-bit index. The storage is one contiguous Java array that the JS
 * binding shares as its {@code ArrayBuffer}, so script and Core see the same
 * bytes. Java arrays cap the practical size below the 4 GiB address space;
 * growth past that cap returns -1 like any other failed growth.
 * <p>
 * 실행 중 선형 메모리(Core §4.2.8)이다. 부호 없는 32비트 인덱스로 주소를 매기는
 * 증가 가능한 바이트 배열이다. 저장소는 연속한 Java 배열 하나이며 JS 바인딩이
 * {@code ArrayBuffer} 로 공유하므로 스크립트와 Core 가 같은 바이트를 본다. Java 배열
 * 때문에 실제 크기는 4 GiB 주소 공간보다 작을 수 있고, 그 한계를 넘는 증가는 다른
 * 실패와 같이 -1 을 반환한다.
 */
public final class LinearMemory {
    /** Page size in bytes. / 바이트 단위 페이지 크기. */
    public static final int PAGE_SIZE = 65536;

    /** Maximum pages of a 32-bit memory. / 32비트 메모리의 최대 페이지 수. */
    public static final int MAX_PAGES = 65536;

    /** Current storage; its length is the current byte size. / 현재 저장소. 길이가 현재 바이트 크기다. */
    private byte[] data;

    /** Current size in pages. / 현재 페이지 수. */
    private int size;

    /** Maximum size in pages. / 최대 페이지 수. */
    private final int maximum;

    /** Callbacks run after a successful non-zero growth. / 성공한 0이 아닌 증가 뒤 실행하는 콜백. */
    private final java.util.List<Runnable> growListeners = new java.util.ArrayList<Runnable>();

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
        long bytes = min * PAGE_SIZE;
        if (bytes > ArrayBufferObject.MAX_BYTE_LENGTH) {
            throw new WasmTrapException("Memory minimum exceeds the Java array limit");
        }
        try {
            data = new byte[(int) bytes];
        } catch (OutOfMemoryError exhausted) {
            // 호스트가 요청한 최소 크기를 할당할 수 없으면 인스턴스화가 실패한다.
            throw new WasmTrapException("Memory allocation failed");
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
        return data.length;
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
     * Returns the live storage array shared with the JS buffer.
     * JS 버퍼와 공유하는 실제 저장소 배열을 반환한다.
     *
     * @return live bytes / 실제 바이트
     */
    public byte[] getBufferData() {
        return data;
    }

    /**
     * Grows the memory by a page count (Core §4.4.7 memory.grow).
     * If the count is zero or the growth would exceed the maximum or the Java
     * array limit, the previous size is returned for success and -1 for failure.
     * <p>
     * 페이지 수만큼 메모리를 증가시킨다(Core §4.4.7 memory.grow).
     * 개수가 0 이거나 최대·Java 배열 한계를 넘으면 각각 이전 크기 또는 -1 을 반환한다.
     *
     * @param delta zigzag-free unsigned delta held in a Java int / Java int 에 담긴 부호 없는 증가량
     * @return previous page count or -1 / 이전 페이지 수 또는 -1
     */
    public int grow(int delta) {
        long count = delta & 0xffffffffL;
        if (count == 0) {
            // 0 페이지 증가는 저장소를 바꾸지 않는다.
            return size;
        }
        long target = ((long) size) + count;
        if (target > maximum) {
            return -1;
        }
        long targetBytes = target * PAGE_SIZE;
        if (targetBytes > ArrayBufferObject.MAX_BYTE_LENGTH) {
            return -1;
        }
        byte[] grown;
        try {
            grown = new byte[(int) targetBytes];
        } catch (OutOfMemoryError exhausted) {
            return -1;
        }
        System.arraycopy(data, 0, grown, 0, data.length);
        data = grown;
        int previous = size;
        size = (int) target;
        // 저장소가 바뀌었으니 이전 버퍼를 공유하던 쪽에 알린다.
        for (int index = 0; index < growListeners.size(); index++) {
            growListeners.get(index).run();
        }
        return previous;
    }

    /**
     * Registers a callback for successful growth.
     * 성공한 증가를 위한 콜백을 등록한다.
     *
     * @param listener callback / 콜백
     */
    public void addGrowListener(Runnable listener) {
        growListeners.add(listener);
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
        if (address < 0 || address + width > data.length) {
            throw new WasmTrapException("out of bounds memory access: address " + address
                    + " width " + width + " size " + data.length);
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
        return data[(int) address] & 0xff;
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
        data[(int) address] = (byte) value;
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
        // 바이트를 리틀 엔디언 순서로 합친다.
        for (int index = 0; index < width; index++) {
            result |= (data[(int) address + index] & 0xff) << (index * 8);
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
        // 값을 낮은 바이트부터 쓴다.
        for (int index = 0; index < width; index++) {
            data[(int) address + index] = (byte) (value >>> (index * 8));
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
        // 여덟 바이트를 리틀 엔디언 순서로 합친다.
        for (int index = 0; index < 8; index++) {
            result |= ((long) (data[(int) address + index] & 0xff)) << (index * 8);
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
        // 여덟 바이트를 낮은 바이트부터 쓴다.
        for (int index = 0; index < 8; index++) {
            data[(int) address + index] = (byte) (value >>> (index * 8));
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
