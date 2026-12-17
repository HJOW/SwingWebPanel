package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;

/**
 * JS wrapper of {@code WebAssembly.Memory} (WebAssembly JS Interface §5.3):
 * the Core memory and the cached fixed-length and resizable {@code ArrayBuffer}
 * views that share its storage. Each mode caches one buffer; switching mode
 * detaches the other buffer while the bytes stay in the shared storage.
 * Growing the Core memory detaches both buffers.
 * <p>
 * {@code WebAssembly.Memory} 의 JS 래퍼(WebAssembly JS Interface §5.3)이다. Core
 * 메모리와 그 저장소를 공유하는 캐시한 고정 길이·가변 길이 {@code ArrayBuffer} 뷰를
 * 가진다. 모드마다 버퍼 하나를 캐시하며 모드를 바꾸면 다른 버퍼를 분리하지만 바이트는
 * 공유 저장소에 남는다. Core 메모리가 늘어나면 두 버퍼를 모두 분리한다.
 */
public final class WasmMemoryObject extends JsObject {

    /** Agent owning the wrapper. / 래퍼를 소유한 에이전트. */
    private final WasmAgent agent;

    /** Core memory. / Core 메모리. */
    private final LinearMemory memory;

    /** Cached fixed-length buffer or null. / 캐시한 고정 길이 버퍼 또는 null. */
    private ArrayBufferObject fixedBuffer;

    /** Cached resizable buffer or null. / 캐시한 가변 길이 버퍼 또는 null. */
    private ArrayBufferObject resizableBuffer;

    /** True while this object grows the memory through the buffer resize hook. / 이 객체가 버퍼 크기 변경 훅으로 메모리를 늘리는 동안 true. */
    private boolean internalResize;

    /**
     * Creates a memory wrapper.
     * 메모리 래퍼를 만든다.
     *
     * @param prototype Memory.prototype of the realm / realm 의 Memory.prototype
     * @param agent     owning agent / 소유 에이전트
     * @param memory    Core memory / Core 메모리
     */
    public WasmMemoryObject(JsObject prototype, WasmAgent agent, LinearMemory memory) {
        super(prototype);
        this.agent = agent;
        this.memory = memory;
        // Core 쪽 증가도 캐시한 버퍼를 무효화한다. 가변 버퍼의 resize 가 일으킨
        // 증가는 그 버퍼가 스스로 크기를 갱신하므로 고정 버퍼만 분리한다.
        memory.addGrowListener(new Runnable() {
            public void run() {
                if (internalResize) {
                    if (fixedBuffer != null) {
                        fixedBuffer.detach();
                        fixedBuffer = null;
                    }
                } else {
                    detachAll();
                }
            }
        });
    }

    /**
     * Returns the Core memory.
     * Core 메모리를 반환한다.
     *
     * @return memory / 메모리
     */
    public LinearMemory getMemory() {
        return memory;
    }

    /**
     * Returns the fixed-length buffer, creating it when the storage changed.
     * 저장소가 바뀌었으면 새로 만들어 고정 길이 버퍼를 반환한다.
     *
     * @return fixed-length ArrayBuffer sharing the memory / 메모리를 공유하는 고정 길이 ArrayBuffer
     */
    public ArrayBufferObject getBuffer() {
        return toFixedLengthBuffer();
    }

    /**
     * Returns the cached fixed-length buffer, detaching a cached resizable one.
     * 캐시한 고정 길이 버퍼를 반환하고 캐시한 가변 길이 버퍼를 분리한다.
     *
     * @return fixed-length buffer / 고정 길이 버퍼
     */
    public ArrayBufferObject toFixedLengthBuffer() {
        if (resizableBuffer != null) {
            resizableBuffer.detach();
            resizableBuffer = null;
        }
        if (fixedBuffer == null || fixedBuffer.getByteLength() != memory.byteSize()) {
            fixedBuffer = new ArrayBufferObject(arrayBufferPrototype(), memory.getBufferData());
        }
        return fixedBuffer;
    }

    /**
     * Returns the cached resizable buffer, detaching a cached fixed one.
     * 캐시한 가변 길이 버퍼를 반환하고 캐시한 고정 길이 버퍼를 분리한다.
     *
     * @return resizable buffer with the maximum byte length / 최대 바이트 길이를 가진 가변 버퍼
     */
    public ArrayBufferObject toResizableBuffer() {
        if (fixedBuffer != null) {
            fixedBuffer.detach();
            fixedBuffer = null;
        }
        int maximumBytes = ArrayBufferObject.MAX_BYTE_LENGTH;
        long declared = ((long) memory.maximum()) * LinearMemory.PAGE_SIZE;
        if (declared < maximumBytes) {
            maximumBytes = (int) declared;
        }
        if (resizableBuffer == null || resizableBuffer.getByteLength() != memory.byteSize()
                || resizableBuffer.getMaxByteLength() != maximumBytes) {
            resizableBuffer = new ArrayBufferObject(arrayBufferPrototype(), memory.getBufferData(), maximumBytes);
            resizableBuffer.setResizeHandler(new ArrayBufferObject.ResizeHandler() {
                public byte[] resize(int newLength) {
                    // 크기는 64KiB 배수여야 하고 줄일 수는 없다.
                    if (newLength % LinearMemory.PAGE_SIZE != 0) {
                        throw org.duckdns.hjow.swingwebpanel.js.JsException.rangeError(
                                "WebAssembly.Memory buffer length must be a multiple of 64 KiB");
                    }
                    int pages = newLength / LinearMemory.PAGE_SIZE;
                    if (pages < memory.size()) {
                        throw org.duckdns.hjow.swingwebpanel.js.JsException.rangeError(
                                "WebAssembly.Memory buffer cannot shrink");
                    }
                    internalResize = true;
                    try {
                        if (pages > memory.size() && memory.grow(pages - memory.size()) < 0) {
                            throw org.duckdns.hjow.swingwebpanel.js.JsException.rangeError(
                                    "WebAssembly.Memory grow failed");
                        }
                    } finally {
                        internalResize = false;
                    }
                    return memory.getBufferData();
                }
            });
        }
        return resizableBuffer;
    }

    /**
     * Grows the Core memory; the buffer callbacks detach the cached views.
     * Core 메모리를 늘린다. 버퍼 콜백이 캐시한 뷰를 분리한다.
     *
     * @param delta unsigned page count / 부호 없는 페이지 수
     * @return previous page count or -1 / 이전 페이지 수 또는 -1
     */
    public int grow(int delta) {
        return memory.grow(delta);
    }

    /**
     * Detaches and forgets both cached buffers.
     * 캐시한 두 버퍼를 분리하고 잊는다.
     */
    private void detachAll() {
        if (fixedBuffer != null) {
            fixedBuffer.detach();
            fixedBuffer = null;
        }
        if (resizableBuffer != null) {
            resizableBuffer.detach();
            resizableBuffer = null;
        }
    }

    /**
     * Returns the realm's ArrayBuffer.prototype.
     * realm 의 ArrayBuffer.prototype 을 반환한다.
     *
     * @return prototype object / 프로토타입 객체
     */
    private JsObject arrayBufferPrototype() {
        JsRealm realm = agent.getRealm();
        JsObject global = realm.getGlobalObject();
        JsObject constructor = (JsObject) global.get("ArrayBuffer", global);
        return (JsObject) constructor.get("prototype", constructor);
    }
}
