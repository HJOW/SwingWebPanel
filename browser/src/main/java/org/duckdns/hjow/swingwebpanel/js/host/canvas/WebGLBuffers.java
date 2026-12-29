package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.DataViewObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ElementType;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrayObject;

/** Maintains bounded buffer copies and validates draws before GPU submission.
 * 제한된 버퍼 복사본을 관리하고 GPU에 전달하기 전에 그리기를 검증한다. */
final class WebGLBuffers {
    /** Owning context. / 소유 컨텍스트다. */
    private final WebGLContext gl;
    /** Attribute slots. / 정점 속성 슬롯이다. */
    private final Attribute[] attributes;
    /** Viewport in drawing buffer coordinates. / 그리기 버퍼 좌표의 뷰포트다. */
    private final int[] viewport;
    /** Current vertex binding. / 현재 정점 바인딩이다. */
    private Buffer vertices;
    /** Current index binding. / 현재 인덱스 바인딩이다. */
    private Buffer indices;
    /** Total bytes reserved by live buffers. / 사용 중인 버퍼의 총 바이트 수다. */
    private int allocated;

    /** One bounded storage object. / 크기를 제한한 저장 객체다. */
    static final class Buffer extends JsObject {
        /** Owning table. / 소유 테이블이다. */
        final WebGLBuffers owner;
        /** Binding target. / 바인딩 대상이다. */
        int target;
        /** Usage hint. / 사용 방식이다. */
        int usage = 0x88e4;
        /** Private bytes, null after deletion. / 비공개 자료이며 삭제 후 null이다. */
        byte[] bytes = new byte[0];
        /** Revision for device uploads. / 장치 업로드를 위한 변경 번호다. */
        long version;
        /** Creates an unbound buffer. / 바인딩 전 버퍼를 만든다.
         * @param proto prototype / 프로토타입
         * @param owner owner / 소유자 */
        Buffer(JsObject proto, WebGLBuffers owner) {
            super(proto);
            this.owner = owner;
        }
    }

    /** One vertex attribute layout. / 정점 속성 하나의 배치다. */
    private static final class Attribute {
        /** Captured binding. / 저장한 바인딩이다. */
        Buffer buffer;
        /** Component count. / 성분 수다. */
        int size = 4;
        /** Element type. / 원소 종류다. */
        int type = 0x1406;
        /** Stride in bytes. / 바이트 단위 간격이다. */
        int stride;
        /** First byte offset. / 첫 바이트 위치다. */
        int offset;
        /** Integer normalization. / 정수 정규화 여부다. */
        boolean normalized;
        /** Array enabled. / 배열 활성 여부다. */
        boolean enabled;
        /** Generic value when the array is disabled. / 배열을 끌 때 사용하는 기본값이다. */
        float[] generic = { 0, 0, 0, 1 };
        /** Last uploaded revision. / 마지막으로 올린 변경 번호다. */
        long uploaded = -1;
    }

    /** Creates the initial viewport and attribute table. / 초기 뷰포트와 속성 표를 만든다.
     * @param gl owner / 소유자
     * @param canvas initial dimensions / 초기 크기 */
    WebGLBuffers(WebGLContext gl, CanvasSurface canvas) {
        this.gl = gl;
        viewport = new int[] { 0, 0, Math.max(1, canvas.getWidth()), Math.max(1, canvas.getHeight()) };
        attributes = new Attribute[Math.max(0, Math.min(16, gl.object(25, 0, 0, null)))];
        // 장치가 지원하는 각 슬롯을 기본값으로 초기화한다.
        for (int i = 0; i < attributes.length; i++) attributes[i] = new Attribute();
    }

    /** Queries vertex state. / 정점 상태를 조회한다.
     * @param r realm / 영역
     * @param key parameter / 조회 항목
     * @return exposed state / 노출한 상태 */
    JsValue parameter(JsRealm r, int key) {
        if (key == 0x8894) return vertices == null ? Js.NULL : vertices;
        if (key == 0x8895) return indices == null ? Js.NULL : indices;
        if (key == 0x8869) return Js.num(attributes.length);
        if (key == 0xba2) {
            TypedArrayObject out = TypedArrays.newTypedArray(r, ElementType.INT32, TypedArrays.newArrayBuffer(r, new byte[16]), 0, 4);
            // 스크립트가 복사본만 바꿀 수 있게 한다.
            for (int i = 0; i < 4; i++) out.setElement(i, viewport[i]);
            return out;
        }
        gl.fail(0x500);
        return Js.NULL;
    }

    /** Converts a pointer-sized Web IDL number without truncating it to an unrelated offset.
     * 웹의 큰 수가 다른 오프셋으로 잘리지 않게 변환한다.
     * @param value input / 입력
     * @return byte offset or negative on overflow / 위치 또는 범위 초과 시 음수 */
    private static int offset(JsValue value) {
        double n = Ops.toNumber(value);
        return n < 0 || n > Integer.MAX_VALUE ? -1 : (int)n;
    }

    /** Copies an ArrayBuffer or a view's exact byte range. / 버퍼 또는 뷰의 정확한 바이트 범위를 복사한다.
     * @param value source / 원본
     * @param sized whether size-only allocation is accepted / 크기만 지정해도 되는지 여부
     * @return independent bytes or null / 독립 바이트 또는 null */
    private byte[] bytes(JsValue value, boolean sized) {
        ArrayBufferObject raw = null;
        int start = 0;
        int length;
        if (value instanceof TypedArrayObject) {
            TypedArrayObject array = (TypedArrayObject) value;
            if (array.isOutOfBounds()) throw JsException.typeError("Invalid typed array");
            raw = array.getBuffer();
            start = array.getByteOffset();
            length = array.getByteLength();
        } else if (value instanceof DataViewObject) {
            DataViewObject view = (DataViewObject) value;
            if (view.isOutOfBounds()) throw JsException.typeError("Invalid DataView");
            raw = view.getBuffer();
            start = view.getByteOffset();
            length = view.getByteLength();
        } else if (value instanceof ArrayBufferObject) {
            raw = (ArrayBufferObject) value;
            length = raw.getByteLength();
        } else if (!sized) throw JsException.typeError("Expected buffer data");
        else if (!value.isNullOrUndefined()) length = offset(value);
        else {
            gl.fail(0x501);
            return null;
        }
        if (length < 0 || length > 16777216) {
            gl.fail(length < 0 ? 0x501 : 0x505);
            return null;
        }
        byte[] result = new byte[length];
        if (raw != null) {
            if (raw.isDetached() || start < 0 || start > raw.getByteLength() - length) throw JsException.typeError("Invalid buffer");
            System.arraycopy(raw.getData(), start, result, 0, length);
        }
        return result;
    }

    /** Handles buffer allocation, binding and updates. / 버퍼 할당, 바인딩 및 갱신을 처리한다.
     * @param bridge script bridge / 스크립트 브리지
     * @param name method / 메서드
     * @param args parameters / 인수
     * @return result / 결과 */
    private JsValue buffer(DomBridge bridge, String name, JsValue[] args) {
        if ("createBuffer".equals(name)) return new Buffer(bridge.getInterface("WebGLBuffer").getPrototype(), this);
        boolean bind = "bindBuffer".equals(name);
        boolean inspect = "isBuffer".equals(name);
        boolean delete = "deleteBuffer".equals(name);
        int target = inspect || delete ? 0 : Ops.toInt32(args[0]);
        if (bind || inspect || delete) {
            JsValue v = args[bind ? 1 : 0];
            if (!v.isNullOrUndefined() && !(v instanceof Buffer)) throw JsException.typeError("Expected WebGLBuffer");
            Buffer b = v instanceof Buffer ? (Buffer) v : null;
            if (inspect) return Js.bool(b != null && b.owner == this && b.bytes != null && b.target != 0);
            if (b != null && b.owner != this) gl.fail(0x502);
            else if (delete) {
                if (b == null || b.bytes == null) return Js.UNDEFINED;
                allocated -= b.bytes.length;
                b.bytes = null;
                if (vertices == b) vertices = null;
                if (indices == b) indices = null;
                // 삭제한 객체에 연결된 정점 포인터를 모두 무효화한다.
                for (Attribute a : attributes) {
                    if (a.buffer == b) a.buffer = null;
                }
            } else if (target != 0x8892 && target != 0x8893) gl.fail(0x500);
            else if (b != null && (b.bytes == null || b.target != 0 && b.target != target)) gl.fail(0x502);
            else {
                if (b != null) b.target = target;
                if (target == 0x8892) vertices = b;
                else indices = b;
            }
            return Js.UNDEFINED;
        }
        boolean query = "getBufferParameter".equals(name);
        boolean full = "bufferData".equals(name);
        int param = query ? Ops.toInt32(args[1]) : full ? Ops.toInt32(args[2]) : offset(args[1]);
        byte[] data = query ? null : bytes(args[full ? 1 : 2], full);
        Buffer b = target == 0x8892 ? vertices : indices;
        if (target != 0x8892 && target != 0x8893) gl.fail(0x500);
        else if (b == null) gl.fail(0x502);
        else if (query) {
            if (param == 0x8764) return Js.num(b.bytes.length);
            if (param == 0x8765) return Js.num(b.usage);
            gl.fail(0x500);
        } else if (data != null && full) {
            if (param != 0x88e4 && param != 0x88e0 && param != 0x88e8) gl.fail(0x500);
            else if (allocated - b.bytes.length + data.length > 67108864) gl.fail(0x505);
            else {
                allocated += data.length - b.bytes.length;
                b.bytes = data;
                b.usage = param;
                b.version++;
            }
        } else if (data != null) {
            if (param < 0 || param > b.bytes.length - data.length) gl.fail(0x501);
            else {
                System.arraycopy(data, 0, b.bytes, param, data.length);
                b.version++;
            }
        }
        return query ? Js.NULL : Js.UNDEFINED;
    }

    /** Returns the supported scalar size. / 지원하는 성분 크기를 반환한다.
     * @param type vertex type / 정점 형식
     * @return byte count or zero / 바이트 수 또는 0 */
    private static int unit(int type) {
        if (type == 0x1406) return 4;
        if (type == 0x1402 || type == 0x1403) return 2;
        return type == 0x1400 || type == 0x1401 ? 1 : 0;
    }

    /** Checks every active layout and uploads modified data. / 활성 배치를 모두 확인하고 바뀐 자료를 올린다.
     * @param last maximum vertex index / 최대 정점 인덱스
     * @param active linked attribute mask / 링크된 속성 마스크
     * @return true when safe to draw / 그려도 되면 참 */
    private boolean prepare(long last, int active) {
        // 크기 계산은 오버플로를 피하도록 long으로 한다.
        for (int i = 0; i < attributes.length; i++) {
            Attribute a = attributes[i];
            if (!a.enabled) continue;
            if (a.buffer == null || a.buffer.bytes == null) {
                gl.fail(0x502);
                return false;
            }
            // 셰이더가 소비하지 않는 배열은 장치에서 비활성화하여 짧은 버퍼를 읽지 않게 한다.
            if ((active & (1 << i)) == 0) {
                if (!gl.vertex(21, new int[] { i, 0 }, null)) return false;
                a.uploaded = -1;
                continue;
            }
            int bytes = unit(a.type) * a.size;
            int stride = a.stride == 0 ? bytes : a.stride;
            if (a.offset + stride * last + bytes > a.buffer.bytes.length) {
                gl.fail(0x502);
                return false;
            }
            if (a.uploaded != a.buffer.version) {
                int[] layout = { i, a.size, a.type, a.normalized ? 1 : 0, a.stride, a.offset };
                if (!gl.vertex(20, layout, a.buffer.bytes)) return false;
                a.uploaded = a.buffer.version;
            }
        }
        return true;
    }

    /** Validates index bytes and the maximum referenced vertex.
     * 인덱스 자료와 참조한 최대 정점을 검증한다.
     * @param indexed use element array / 인덱스 배열 사용
     * @param args parameters / 인수
     * @param programs program table / 프로그램 표 */
    private void draw(boolean indexed, JsValue[] args, WebGLPrograms programs) {
        int mode = Ops.toInt32(args[0]);
        int first = indexed ? 0 : Ops.toInt32(args[1]);
        int count = Ops.toInt32(args[indexed ? 1 : 2]);
        int type = indexed ? Ops.toInt32(args[2]) : 0;
        double start = indexed ? Ops.toNumber(args[3]) : first;
        if (indexed) first = (int) start;
        if (mode < 0 || mode > 6 || indexed && type != 0x1401 && type != 0x1403) {
            gl.fail(0x500);
            return;
        }
        if (first < 0 || count < 0 || !indexed && count > 4194304) {
            gl.fail(0x501);
            return;
        }
        // 양수인 큰 인덱스와 개수는 int로 축소하거나 곱하기 전에 버퍼 범위 오류로 구별한다.
        if (!programs.ready() || indexed && (start > Integer.MAX_VALUE || count > 4194304
                || indices == null || first % unit(type) != 0)) {
            gl.fail(0x502);
            return;
        }
        if (count == 0) return;
        long last = (long) first + count - 1;
        if (!indexed && last > Integer.MAX_VALUE) {
            gl.fail(0x501);
            return;
        }
        byte[] data = null;
        if (indexed) {
            data = indices.bytes;
            int step = unit(type);
            if (first > data.length - step * count) {
                gl.fail(0x502);
                return;
            }
            last = 0;
            // 인덱스는 지원 대상 JVM의 리틀 엔디언 부호 없는 정수다.
            for (int i = 0, pos = first; i < count; i++, pos += step) {
                int index = data[pos] & 255;
                if (step == 2) index |= (data[pos + 1] & 255) << 8;
                if (index > last) last = index;
            }
        }
        if (prepare(last, programs.selected().attributes)) gl.vertex(indexed ? 23 : 22, new int[] { mode, count, first, type }, data);
    }

    /** Sets a constant vertex attribute without altering its captured buffer.
     * 캡처한 버퍼를 유지한 채 상수 정점 값을 지정한다.
     * @param index attribute index / 속성 인덱스
     * @param name method / 메소드
     * @param args arguments / 인수 */
    private void constant(int index, String name, JsValue[] args) {
        int width = name.charAt(12) - '0';
        float[] next = { 0, 0, 0, 1 };
        JsObject array = null;
        if (name.endsWith("v")) {
            if (!(args[1] instanceof JsObject)) throw JsException.typeError("Expected a vertex sequence");
            array = (JsObject)args[1];
            if (Ops.toLength(array.get("length")) < width) {
                gl.fail(0x501);
                return;
            }
        }
        // 생략한 성분은 이전 값과 무관하게 기본값으로 돌아간다.
        for (int i = 0; i < width; i++) {
            next[i] = (float)Ops.toNumber(array == null ? args[i + 1] : array.get(Integer.toString(i)));
        }
        if (gl.vertex(103, new int[] { index, Float.floatToIntBits(next[0]), Float.floatToIntBits(next[1]),
                Float.floatToIntBits(next[2]), Float.floatToIntBits(next[3]) }, null)) attributes[index].generic = next;
    }

    /** Dispatches buffer and geometry calls. / 버퍼와 도형 호출을 처리한다.
     * @param bridge realm bridge / 영역 브리지
     * @param name method / 메서드
     * @param args parameters / 인수
     * @param programs program table / 프로그램 표
     * @return script result / 스크립트 결과 */
    JsValue call(DomBridge bridge, String name, JsValue[] args, WebGLPrograms programs) {
        if (name.indexOf("Buffer") >= 0 || name.startsWith("buffer")) return buffer(bridge, name, args);
        if (name.startsWith("draw")) {
            draw("drawElements".equals(name), args, programs);
            return Js.UNDEFINED;
        }
        if ("viewport".equals(name)) {
            int[] next = { Ops.toInt32(args[0]), Ops.toInt32(args[1]), Ops.toInt32(args[2]), Ops.toInt32(args[3]) };
            if (next[2] < 0 || next[3] < 0) gl.fail(0x501);
            else if (gl.vertex(24, next.clone(), null)) System.arraycopy(next, 0, viewport, 0, 4);
            return Js.UNDEFINED;
        }
        int index = Ops.toInt32(args[0]);
        if (index < 0 || index >= attributes.length) {
            gl.fail(0x501);
            return name.startsWith("get") ? Js.NULL : Js.UNDEFINED;
        }
        Attribute a = attributes[index];
        if (name.startsWith("get")) {
            int key = Ops.toInt32(args[1]);
            if (name.endsWith("Offset")) {
                if (key == 0x8645) return Js.num(a.offset);
                gl.fail(0x500);
                return Js.num(0);
            }
            if (key == 0x889f) return a.buffer == null ? Js.NULL : a.buffer;
            if (key == 0x8626) return WebGLState.vector(bridge.getRealm(), a.generic, null);
            if (key == 0x8622) return Js.bool(a.enabled);
            if (key == 0x8623) return Js.num(a.size);
            if (key == 0x8624) return Js.num(a.stride);
            if (key == 0x8625) return Js.num(a.type);
            if (key == 0x886a) return Js.bool(a.normalized);
            gl.fail(0x500);
            return Js.NULL;
        }
        if ("vertexAttribPointer".equals(name)) {
            int size = Ops.toInt32(args[1]), type = Ops.toInt32(args[2]);
            boolean normalized = Ops.toBoolean(args[3]);
            int stride = Ops.toInt32(args[4]), start = offset(args[5]);
            int unit = unit(type);
            if (unit == 0) gl.fail(0x500);
            else if (size < 1 || size > 4 || stride < 0 || stride > 255 || start < 0) gl.fail(0x501);
            else if (vertices == null && start != 0 || start % unit != 0 || stride % unit != 0) gl.fail(0x502);
            else {
                a.size = size;
                a.type = type;
                a.stride = stride;
                a.offset = start;
                a.normalized = normalized;
                a.buffer = vertices;
                a.uploaded = -1;
            }
        } else {
            if (name.startsWith("vertexAttrib")) {
                constant(index, name, args);
                return Js.UNDEFINED;
            }
            a.enabled = name.startsWith("enable");
            if (!a.enabled) {
                gl.vertex(21, new int[] { index, 0 }, null);
                a.uploaded = -1;
            }
        }
        return Js.UNDEFINED;
    }
}
