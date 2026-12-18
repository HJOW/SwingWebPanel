package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;

/**
 * {@code WebAssembly.Memory} (WebAssembly JS Interface §5.3). It holds one
 * [[BufferObject]], an {@code ArrayBuffer} sharing the memory bytes whose detach
 * key prevents scripts from detaching it. A fixed-length buffer is detached and
 * replaced when the memory grows; a resizable buffer keeps its identity.
 * <p>
 * {@code WebAssembly.Memory}(WebAssembly JS Interface §5.3)다. 메모리 바이트를
 * 공유하는 {@code ArrayBuffer} 인 [[BufferObject]] 하나를 가지며, 분리 키 때문에
 * 스크립트는 이 버퍼를 분리할 수 없다. 고정 길이 버퍼는 메모리가 늘면 분리해 새
 * 버퍼로 바꾸고, 가변 길이 버퍼는 같은 객체를 유지한다.
 */
public final class WasmMemoryObject extends JsObject {

    /** Detach key of memory buffers. / 메모리 버퍼의 분리 키. */
    private static final String DETACH_KEY = "WebAssembly.Memory";

    /** Agent creating buffers. / 버퍼를 만드는 에이전트. */
    private final WasmAgent agent;

    /** Core memory. / Core 메모리. */
    private final LinearMemory memory;

    /** [[BufferObject]]. / 메모리를 보여 주는 [[BufferObject]] 버퍼. */
    private ArrayBufferObject buffer;

    /**
     * Creates and caches the Memory object of a runtime memory.
     * 실행 메모리의 Memory 객체를 만들고 캐시한다.
     *
     * @param prototype prototype / 프로토타입
     * @param agent     owning agent / 소유 에이전트
     * @param memory    Core memory / Core 메모리
     */
    WasmMemoryObject(JsObject prototype, WasmAgent agent, LinearMemory memory) {
        super(prototype);
        this.agent = agent;
        this.memory = memory;
        memory.setEmbedderObject(this);
        this.buffer = fixedBuffer();
        memory.addGrowListener(new Runnable() {
            /** Refreshes the buffer after the memory grew. / 메모리가 늘어난 뒤 버퍼를 갱신한다. */
            public void run() {
                refresh();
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
     * Returns the current buffer.
     * 현재 버퍼를 반환한다.
     *
     * @return the [[BufferObject]] / [[BufferObject]]
     */
    public ArrayBufferObject getBuffer() {
        return buffer;
    }

    /**
     * Makes the buffer fixed-length, detaching a resizable one.
     * 버퍼를 고정 길이로 바꾸고 가변 버퍼는 분리한다.
     *
     * @return fixed-length buffer / 고정 길이 버퍼
     */
    public ArrayBufferObject toFixedLengthBuffer() {
        if (!buffer.isResizable()) {
            return buffer;
        }
        ArrayBufferObject replacement = fixedBuffer();
        buffer.detach();
        buffer = replacement;
        return buffer;
    }

    /**
     * Makes the buffer resizable, detaching a fixed-length one.
     * 버퍼를 가변 길이로 바꾸고 고정 버퍼는 분리한다.
     *
     * @return resizable buffer / 가변 버퍼
     */
    public ArrayBufferObject toResizableBuffer() {
        if (buffer.isResizable()) {
            return buffer;
        }
        long declared = ((long) memory.maximum()) * LinearMemory.PAGE_SIZE;
        // Java 배열의 상한을 넘는 maxByteLength 는 실제로 늘 수 있는 크기로 줄인다.
        int maximum = (int) Math.min(declared, ArrayBufferObject.MAX_BYTE_LENGTH
                / LinearMemory.PAGE_SIZE * (long) LinearMemory.PAGE_SIZE);
        ArrayBufferObject replacement = new ArrayBufferObject(arrayBufferPrototype(), memory.getBufferData(), maximum);
        replacement.setDetachKey(DETACH_KEY);
        replacement.setResizeHandler(new ArrayBufferObject.ResizeHandler() {
            /** HostResizeArrayBuffer: grows the memory by whole pages. / HostResizeArrayBuffer: 페이지 단위로 메모리를 늘린다. */
            public byte[] resize(int newLength) {
                long delta = newLength - memory.byteSize();
                if (delta < 0 || delta % LinearMemory.PAGE_SIZE != 0) {
                    throw JsException.rangeError("A memory buffer can only grow by whole 64 KiB pages");
                }
                if (memory.grow((int) (delta / LinearMemory.PAGE_SIZE)) < 0) {
                    throw JsException.rangeError("WebAssembly.Memory grow failed");
                }
                return memory.getBufferData();
            }
        });
        buffer.detach();
        buffer = replacement;
        return buffer;
    }

    /** Creates a fixed-length buffer over the current bytes. / 현재 바이트의 고정 길이 버퍼를 만든다.
     * @return buffer / 버퍼 */
    private ArrayBufferObject fixedBuffer() {
        ArrayBufferObject created = new ArrayBufferObject(arrayBufferPrototype(), memory.getBufferData());
        created.setDetachKey(DETACH_KEY);
        return created;
    }

    /** "Refresh the memory buffer" after growth. / 증가 뒤 "refresh the memory buffer" 를 수행한다. */
    private void refresh() {
        if (buffer.isResizable()) {
            buffer.replaceHostData(memory.getBufferData());
        } else {
            ArrayBufferObject replacement = fixedBuffer();
            buffer.detach();
            buffer = replacement;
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
        JsObject constructor = realm.getIntrinsic("%ArrayBuffer%");
        if (constructor == null) {
            JsObject global = realm.getGlobalObject();
            constructor = (JsObject) global.get("ArrayBuffer", global);
        }
        return (JsObject) constructor.get("prototype", constructor);
    }
}
