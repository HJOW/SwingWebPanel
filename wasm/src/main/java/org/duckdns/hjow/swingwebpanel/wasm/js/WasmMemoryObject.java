package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;

/**
 * JS wrapper of {@code WebAssembly.Memory} (WebAssembly JS Interface §5.3):
 * the Core memory and the cached fixed-length {@code ArrayBuffer} that shares
 * its storage. Growing the Core memory detaches the old buffer and the next
 * getter call creates a buffer over the new storage.
 * <p>
 * {@code WebAssembly.Memory} 의 JS 래퍼(WebAssembly JS Interface §5.3)이다. Core
 * 메모리와 그 저장소를 공유하는 캐시한 고정 길이 {@code ArrayBuffer} 를 가진다.
 * Core 메모리가 늘어나면 이전 버퍼를 분리하고 다음 getter 호출이 새 저장소 위의
 * 버퍼를 만든다.
 */
public final class WasmMemoryObject extends JsObject {

    /** Agent owning the wrapper. / 래퍼를 소유한 에이전트. */
    private final WasmAgent agent;

    /** Core memory. / Core 메모리. */
    private final LinearMemory memory;

    /** Cached fixed-length buffer over the current storage. / 현재 저장소 위의 캐시한 고정 길이 버퍼. */
    private ArrayBufferObject buffer;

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
        // Core 쪽 증가도 캐시한 버퍼를 무효화한다.
        memory.addGrowListener(new Runnable() {
            public void run() {
                if (buffer != null) {
                    buffer.detach();
                }
                buffer = null;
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
     * Returns the cached buffer, creating it when the storage changed.
     * 저장소가 바뀌었으면 새로 만들어 캐시한 버퍼를 반환한다.
     *
     * @return fixed-length ArrayBuffer sharing the memory / 메모리를 공유하는 고정 길이 ArrayBuffer
     */
    public ArrayBufferObject getBuffer() {
        if (buffer == null || buffer.getByteLength() != memory.byteSize()) {
            JsRealm realm = agent.getRealm();
            JsObject global = realm.getGlobalObject();
            JsObject constructor = (JsObject) global.get("ArrayBuffer", global);
            JsObject prototype = (JsObject) constructor.get("prototype", constructor);
            buffer = new ArrayBufferObject(prototype, memory.getBufferData());
        }
        return buffer;
    }

    /**
     * Grows the Core memory and detaches the old buffer on success.
     * Core 메모리를 늘리고 성공하면 이전 버퍼를 분리한다.
     *
     * @param delta unsigned page count / 부호 없는 페이지 수
     * @return previous page count or -1 / 이전 페이지 수 또는 -1
     */
    public int grow(int delta) {
        // 버퍼 교체는 메모리의 증가 콜백이 처리한다.
        return memory.grow(delta);
    }
}
