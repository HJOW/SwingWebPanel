package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.DataViewObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrayObject;

/**
 * Copies a {@code BufferSource} argument (WebAssembly JS Interface §5): an
 * ArrayBuffer, a typed array or a DataView, using only the bytes the view
 * covers. Any other value, or a detached buffer, is a TypeError.
 * <p>
 * {@code BufferSource} 인수(WebAssembly JS Interface §5)를 복사한다:
 * ArrayBuffer, 타입 배열, DataView 중 하나이며 뷰가 덮는 바이트만 사용한다.
 * 다른 값이나 분리된 버퍼는 TypeError 다.
 */
public final class WasmBufferSource {

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WasmBufferSource() {
    }

    /**
     * Returns an independent copy of the argument's bytes.
     * 인수의 바이트를 독립적으로 복사해 반환한다.
     *
     * @param value BufferSource argument / BufferSource 인수
     * @return copied bytes / 복사한 바이트
     */
    public static byte[] copy(JsValue value) {
        ArrayBufferObject buffer;
        int offset;
        int length;
        if (value instanceof ArrayBufferObject) {
            buffer = (ArrayBufferObject) value;
            offset = 0;
            length = buffer.getByteLength();
        } else if (value instanceof TypedArrayObject) {
            TypedArrayObject view = (TypedArrayObject) value;
            buffer = view.getBuffer();
            offset = view.getByteOffset();
            length = view.getByteLength();
        } else if (value instanceof DataViewObject) {
            DataViewObject view = (DataViewObject) value;
            buffer = view.getBuffer();
            offset = view.getByteOffset();
            length = view.getByteLength();
        } else {
            throw JsException.typeError("Argument is not a BufferSource");
        }
        if (buffer.isDetached()) {
            throw JsException.typeError("Buffer is detached");
        }
        byte[] data = buffer.getData();
        byte[] copy = new byte[length];
        System.arraycopy(data, offset, copy, 0, length);
        return copy;
    }
}
