package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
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
    private Attribute[] attributes;
    /** Generic constants shared across arrays. / 모든 배열이 공유하는 상수 속성이다. */
    private final float[][] generic;
    /** Integer constants stored without float conversion. / 실수 변환 없이 보관하는 정수 상수다. */
    private final int[][] integers;
    /** Constant kind, zero for floats, one for signed and two for unsigned.
     * 상수 형식으로 0은 실수, 1은 부호 있는 정수, 2는 부호 없는 정수다. */
    private final int[] kinds;
    /** Default array state. / 기본 배열 상태다. */
    private final VertexArray defaults;
    /** Active array state. / 활성 배열 상태다. */
    private VertexArray current;
    /** Enabled extension object. / 활성화한 확장 객체다. */
    private JsObject arrays;
    /** Viewport in drawing buffer coordinates. / 그리기 버퍼 좌표의 뷰포트다. */
    private final int[] viewport;
    /** Current vertex binding. / 현재 정점 바인딩이다. */
    private Buffer vertices;
    /** Current index binding. / 현재 인덱스 바인딩이다. */
    private Buffer indices;
    /** Additional generic ES 3 bindings, indexed by target. / 대상별 ES 3 추가 일반 바인딩이다. */
    private final java.util.Map<Integer, Buffer> extra = new java.util.HashMap<Integer, Buffer>();
    /** Nonempty stores kept alive only by bindings and callers.
     * 바인딩과 호출자가 유지하는 비어 있지 않은 저장소의 약한 목록이다. */
    private final java.util.WeakHashMap<Buffer, Boolean> stores = new java.util.WeakHashMap<Buffer, Boolean>();
    /** Reserved bytes, including collected stores until a recount.
     * 다시 셀 때까지 수거된 저장소도 포함하는 예약 바이트 수다. */
    private int allocated;

    /** Uniform block indexed bindings. / 균일 블록의 색인 바인딩이다. */
    private Binding[] blocks;
    /** Default capture when no script object is bound. / 객체가 연결되지 않았을 때의 기본 기록 상태다. */
    private final Feedback base = new Feedback(null, this);
    /** Currently bound capture. / 현재 바인딩한 기록 상태다. */
    private Feedback capture = base;

    /** Per-object capture state including bindings while paused.
     * 일시정지 중의 바인딩을 포함한 객체별 기록 상태다. */
    static final class Feedback extends JsObject {
        /** Owner of this object. / 객체의 소유자다. */
        final WebGLBuffers owner;
        /** Indexed output ranges. / 색인별 출력 구간이다. */
        Binding[] slots;
        /** Program used on begin. / 시작할 때 사용한 프로그램이다. */
        WebGLPrograms.Program program;
        /** Primitive mode for the capture. / 기록할 기본 도형 형식이다. */
        int mode;
        /** Vertices written since begin. / 시작한 뒤 기록한 정점 수다. */
        int written;
        /** Whether capture is suspended. / 기록을 일시정지했는지 여부다. */
        boolean paused;
        /** Previously bound to the context. / 컨텍스트에 연결한 적이 있는지 여부다. */
        boolean bound;
        /** Deleted by the application. / 응용 프로그램이 삭제했는지 여부다. */
        boolean deleted;

        /** Creates a capture without allocating GPU storage. / GPU 저장소 할당 없이 기록 객체를 만든다.
         * @param proto script prototype / 스크립트 프로토타입
         * @param owner buffer table / 버퍼 표 */
        Feedback(JsObject proto, WebGLBuffers owner) {
            super(proto);
            this.owner = owner;
        }
    }

    /** One indexed range; a zero length represents the whole buffer.
     * 색인 구간 하나이며 길이 0은 버퍼 전체를 뜻한다. */
    static final class Binding {
        /** Captured storage. / 연결한 저장소다. */
        final Buffer buffer;
        /** Byte offset. / 바이트 시작 위치다. */
        final int start;
        /** Explicit size or zero for base binding. / 명시한 크기 또는 전체 바인딩이면 0이다. */
        final int size;
        /** Storage version last copied to this slot. / 이 슬롯에 마지막으로 복사한 저장소 변경 번호다. */
        long uploaded = -1;

        /** Records the requested range independently of future allocations.
         * 이후 할당과 독립적으로 요청한 구간을 보관한다.
         * @param buffer target object / 대상 객체
         * @param start byte offset / 바이트 위치
         * @param size byte count / 바이트 수 */
        Binding(Buffer buffer, int start, int size) {
            this.buffer = buffer;
            this.start = start;
            this.size = size;
        }
    }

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
        /** Vertex and index references in array objects. / 배열 객체의 정점과 인덱스 참조 수다. */
        int refs;
        /** Active indexed capture references. / 활성 기록 객체에 연결한 횟수다. */
        int captures;
        /** Deletion requested. / 삭제 요청 여부다. */
        boolean deleted;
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
        /** Preserves integer components. / 정수 성분을 그대로 보존한다. */
        boolean integer;
        /** Number of instances per element, zero for per-vertex inputs.
         * 원소별 인스턴스 수이며 정점별 입력에서는 0이다. */
        long divisor;
        /** Array enabled. / 배열 활성 여부다. */
        boolean enabled;
        /** Last uploaded revision. / 마지막으로 올린 변경 번호다. */
        long uploaded = -1;
    }

    /** Creates the initial viewport and attribute table. / 초기 뷰포트와 속성 표를 만든다.
     * @param gl owner / 소유자
     * @param canvas initial dimensions / 초기 크기 */
    WebGLBuffers(WebGLContext gl, CanvasSurface canvas) {
        this.gl = gl;
        viewport = new int[] { 0, 0, canvas.drawingWidth(), canvas.drawingHeight() };
        generic = new float[Math.max(0, Math.min(16, gl.object(25, 0, 0, null)))][4];
        integers = new int[generic.length][4];
        kinds = new int[generic.length];
        // 상수 값은 배열 바인딩과 독립적으로 유지한다.
        for (int i = 0; i < generic.length; i++) generic[i][3] = 1;
        defaults = current = new VertexArray(null, this);
        attributes = current.slots;
    }

    /** One set of captured vertex and element bindings. / 정점과 원소 바인딩 한 묶음이다. */
    static final class VertexArray extends JsObject {
        /** Owner namespace. / 소유 이름 공간이다. */
        final WebGLBuffers owner;
        /** Attribute pointers. / 정점 속성 포인터다. */
        final Attribute[] slots;
        /** Index buffer while unbound. / 바인딩 해제 시 저장한 원소 버퍼다. */
        Buffer elements;
        /** Has been bound. / 바인딩한 적이 있는지 여부다. */
        boolean bound;
        /** Was deleted. / 삭제 여부다. */
        boolean deleted;

        /** Creates an empty array. / 빈 배열을 만든다.
         * @param proto script prototype / 스크립트 프로토타입
         * @param owner owning context state / 소유 컨텍스트 상태 */
        VertexArray(JsObject proto, WebGLBuffers owner) {
            super(proto);
            this.owner = owner;
            slots = new Attribute[owner.generic.length];
            // 각 배열의 포인터와 활성 여부를 독립적으로 유지한다.
            for (int i = 0; i < slots.length; i++) slots[i] = new Attribute();
        }
    }

    /** Checks whether replacing a buffer would exceed the live storage limit.
     * 버퍼를 교체할 때 살아 있는 저장소 한도를 초과하는지 검사한다.
     * @param delta change in bytes / 바이트 수 변화
     * @return true if the replacement fits / 교체 가능하면 참 */
    private boolean fits(int delta) {
        if (allocated + delta <= 67108864) return true;
        int total = 0;
        // 한도에 도달할 때만 살아 있는 저장소를 다시 센다. 제품에서 강제 수거를 요청하지 않는다.
        for (Buffer b : stores.keySet()) total += b.bytes.length;
        allocated = total;
        return allocated + delta <= 67108864;
    }

    /** Frees retired storage after the last array releases it. / 마지막 배열이 분리되면 삭제했던 저장 공간을 해제한다.
     * @param b buffer / 버퍼 */
    private void collect(Buffer b) {
        if (b.deleted && b.refs == 0 && b.bytes != null) {
            stores.remove(b);
            allocated -= b.bytes.length;
            b.bytes = null;
        }
    }

    /** Replaces one retained binding. / 저장한 바인딩 하나를 교체한다.
     * @param old former binding / 이전 바인딩
     * @param next new binding / 새 바인딩
     * @return new binding / 새 바인딩 */
    private Buffer reference(Buffer old, Buffer next) {
        if (old == next) return next;
        if (next != null) next.refs++;
        if (old != null) {
            old.refs--;
            collect(old);
        }
        return next;
    }

    /** Selects a new array without changing global attribute constants.
     * 전역 속성 상수를 바꾸지 않고 배열을 전환한다.
     * @param next new array / 새 배열 */
    private void select(VertexArray next) {
        if (current == next) return;
        current.elements = indices;
        current = next;
        current.bound = true;
        indices = next.elements;
        next.elements = null;
        // 장치의 이전 포인터를 해제하고 다음 그리기에 새 배열을 검증해 올린다.
        for (int i = 0; i < attributes.length; i++) {
            if (attributes[i].enabled) gl.vertex(21, new int[] { i, 0 }, null);
            next.slots[i].uploaded = -1;
        }
        attributes = next.slots;
    }

    /** Runs one operation using the appropriate core or extension prototype.
     * 코어 또는 확장의 프로토타입을 적용해 정점 배열 명령 하나를 실행한다.
     * @param bridge document bindings / 문서 바인딩
     * @param op operation prefix / 연산 접두사
     * @param args script input / 스크립트 입력
     * @return result or undefined / 결과 또는 undefined */
    private JsValue array(DomBridge bridge, String op, JsValue[] args) {
        String type = gl.second ? "WebGLVertexArrayObject" : "WebGLVertexArrayObjectOES";
        if ("create".equals(op)) {
            return new VertexArray(bridge.getInterface(type).getPrototype(), this);
        }
        if (args.length == 0 || !args[0].isNullOrUndefined() && !(args[0] instanceof VertexArray)) {
            throw JsException.typeError("Expected " + type);
        }
        VertexArray a = args[0] instanceof VertexArray ? (VertexArray) args[0] : null;
        if (a != null && a.owner.gl.second != gl.second) throw JsException.typeError("Expected " + type);
        if (!gl.active(this)) return "is".equals(op) ? Js.FALSE : Js.UNDEFINED;
        if ("is".equals(op)) return Js.bool(a != null && a.owner == this && a.bound && !a.deleted);
        if (a != null && a.owner != this) gl.fail(0x502);
        else if ("bind".equals(op)) {
            if (a != null && a.deleted) gl.fail(0x502);
            else select(a == null ? defaults : a);
        } else if (a != null && !a.deleted) {
            if (current == a) select(defaults);
            a.deleted = true;
            a.elements = reference(a.elements, null);
            // 쓰지 않게 된 포인터의 버퍼 참조를 반환한다.
            for (Attribute slot : a.slots) slot.buffer = reference(slot.buffer, null);
        }
        return Js.UNDEFINED;
    }

    /** Installs the OES extension on first request. / 첫 요청에 OES 확장을 설치한다.
     * @param bridge script interfaces / 스크립트 인터페이스
     * @return stable extension / 같은 확장 객체 */
    JsObject arrays(final DomBridge bridge) {
        if (arrays != null) return arrays;
        JsRealm r = bridge.getRealm();
        arrays = r.newObject();
        arrays.defineData("VERTEX_ARRAY_BINDING_OES", Js.num(0x85b5), false, true, false);
        // 콜백은 복원 전의 배열 이름 공간에만 연결한다.
        for (final String op : new String[] { "create", "is", "delete", "bind" }) {
            String name = op + "VertexArrayOES";
            arrays.defineData(name, r.newFunction(name, "create".equals(op) ? 0 : 1, new NativeFunction.Call() {
                /** Performs one extension call. / 확장 호출 한 건을 실행한다. */
                public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                    if (self != arrays) throw JsException.typeError("Invalid vertex array extension receiver");
                    return array(bridge, op, args);
                }
            }), true, true, true);
        }
        return arrays;
    }



    /** Queries vertex state. / 정점 상태를 조회한다.
     * @param r realm / 영역
     * @param key parameter / 조회 항목
     * @return exposed state / 노출한 상태 */
    JsValue parameter(JsRealm r, int key) {
        if (key == 0x85b5 && (gl.second || arrays != null)) return current == defaults ? Js.NULL : current;
        if (gl.second) {
            if (key == 0x8e25) return capture == base ? Js.NULL : capture;
            if (key == 0x8e24) return Js.bool(capture.program != null);
            if (key == 0x8e23) return Js.bool(capture.paused);
            int target = key == 0x88ed ? 0x88eb : key == 0x88ef ? 0x88ec : key == 0x8a28 ? 0x8a11
                    : key == 0x8c8f ? 0x8c8e : key == 0x8f36 || key == 0x8f37 ? key : 0;
            if (target != 0) {
                Buffer b = bound(target);
                return b == null ? Js.NULL : b;
            }
        }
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
    static int offset(JsValue value) {
        double n = pointer(value);
        return n < 0 || n > Integer.MAX_VALUE ? -1 : (int)n;
    }

    /** Converts Web IDL signed long long values before checking the implementation limit.
     * 구현 한계를 검사하기 전에 Web IDL 부호 있는 64비트 정수로 변환한다.
     * @param value numeric argument / 수치 인수
     * @return truncated signed value / 소수부를 버린 부호 있는 값 */
    private static double pointer(JsValue value) {
        double n = Ops.toNumber(value);
        if (Double.isNaN(n) || Double.isInfinite(n)) return 0;
        // 부호가 있는 나머지를 사용해 작은 음수의 정밀도를 유지한다.
        n = (n < 0 ? Math.ceil(n) : Math.floor(n)) % 0x1p64;
        return n >= 0x1p63 ? n - 0x1p64 : n < -0x1p63 ? n + 0x1p64 : n;
    }

    /** Captures a validated segment of a script buffer. / 검증한 스크립트 버퍼 구간을 보관한다. */
    private static final class Span {
        /** Underlying script storage. / 스크립트 저장소다. */
        final byte[] bytes;
        /** First byte to transfer. / 전송할 첫 바이트다. */
        final int start;
        /** Transfer size in bytes. / 바이트 단위 전송 크기다. */
        final int length;

        /** Saves the absolute byte range. / 절대 바이트 구간을 저장한다.
         * @param bytes source or destination / 원본 또는 대상
         * @param start first byte / 첫 바이트
         * @param length number of bytes / 바이트 개수 */
        Span(byte[] bytes, int start, int length) {
            this.bytes = bytes;
            this.start = start;
            this.length = length;
        }
    }

    /** Resolves element ranges after the optional arguments have been converted.
     * 선택 인수 변환 뒤 원소 범위를 계산해 뷰의 상대 위치를 반영한다.
     * @param value input or output buffer / 입력 또는 출력 버퍼
     * @param args full argument list / 전체 인수 목록
     * @param readback require a writable view / 쓰기 가능한 뷰 필요 여부
     * @return byte segment or null on error / 바이트 구간 또는 오류 시 null */
    private Span span(JsValue value, JsValue[] args, boolean readback) {
        boolean range = gl.second && args.length > 3;
        long first = range ? Ops.toUint32(args[3]) : 0;
        long count = range && args.length > 4 ? Ops.toUint32(args[4]) : 0;
        ArrayBufferObject raw;
        int start = 0, length, unit = 1;
        if (value instanceof TypedArrayObject) {
            TypedArrayObject array = (TypedArrayObject) value;
            if (array.isOutOfBounds()) throw JsException.typeError("Invalid typed array");
            raw = array.getBuffer();
            start = array.getByteOffset();
            length = array.getByteLength();
            unit = array.getType().getSize();
        } else if (value instanceof DataViewObject) {
            DataViewObject view = (DataViewObject) value;
            if (view.isOutOfBounds()) throw JsException.typeError("Invalid DataView");
            raw = view.getBuffer();
            start = view.getByteOffset();
            length = view.getByteLength();
        } else if (value instanceof ArrayBufferObject && !readback && !range) {
            raw = (ArrayBufferObject) value;
            length = raw.getByteLength();
        } else throw JsException.typeError("Expected buffer view");
        if (raw.isDetached() || start < 0 || length < 0 || start > raw.getByteLength() - length) {
            throw JsException.typeError("Invalid buffer");
        }
        long remaining = length / unit - first;
        if (remaining < 0 || count > remaining) {
            gl.fail(0x501);
            return null;
        }
        if (count == 0) count = remaining;
        return new Span(raw.getData(), start + (int) (first * unit), (int) (count * unit));
    }

    /** Copies a view or allocates explicitly zeroed storage. / 뷰를 복사하거나 0으로 초기화한 영역을 할당한다.
     * @param args full argument list / 전체 인수
     * @param sized whether size-only allocation is accepted / 크기만 지정할 수 있는지 여부
     * @return independent bytes or null / 독립 바이트 또는 null */
    private byte[] bytes(JsValue[] args, boolean sized) {
        JsValue value = args[sized ? 1 : 2];
        Span data = null;
        int length;
        if (value instanceof TypedArrayObject || value instanceof DataViewObject || value instanceof ArrayBufferObject) {
            data = span(value, args, false);
            if (data == null) return null;
            length = data.length;
        } else if (!sized || gl.second && args.length > 3) throw JsException.typeError("Expected buffer data");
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
        if (data != null) System.arraycopy(data.bytes, data.start, result, 0, length);
        return result;
    }

    /** Validates the set of buffer targets for the current version.
     * 현재 버전에서 사용할 버퍼 대상을 확인한다.
     * @param target binding target / 바인딩 대상
     * @return true if supported / 지원하면 참 */
    private boolean valid(int target) {
        return target == 0x8892 || target == 0x8893 || gl.second && (target == 0x8f36 || target == 0x8f37
                || target == 0x88eb || target == 0x88ec || target == 0x8a11 || target == 0x8c8e);
    }

    /** Reads one generic binding, including the current element array.
     * 현재 인덱스 배열을 포함한 일반 바인딩 하나를 읽는다.
     * @param target binding target / 바인딩 대상
     * @return bound buffer or null / 바인딩한 버퍼 또는 null */
    Buffer bound(int target) {
        return target == 0x8892 ? vertices : target == 0x8893 ? indices : extra.get(Integer.valueOf(target));
    }

    /** Preserves the element/non-element distinction across copy targets.
     * 복사용 대상에서도 최초 인덱스 저장소 구분을 유지한다.
     * @param target binding target / 바인딩 대상
     * @param b requested object / 요청한 객체
     * @return valid pairing / 허용할 조합 여부 */
    private boolean accepts(int target, Buffer b) {
        return b == null || b.owner == this && !b.deleted && (b.target == 0 || target == 0x8f36 || target == 0x8f37
                || (b.target == 0x8893) == (target == 0x8893));
    }

    /** Copies non-overlapping byte ranges and invalidates captured GPU uploads.
     * 겹치지 않는 바이트 구간을 복사하고 GPU에 올린 자료를 무효화한다.
     * @param args source, destination and byte ranges / 원본, 대상과 바이트 구간 */
    private void copy(JsValue[] args) {
        int read = Ops.toInt32(args[0]), write = Ops.toInt32(args[1]);
        int from = offset(args[2]), to = offset(args[3]), size = offset(args[4]);
        Buffer a = bound(read), b = bound(write);
        if (!valid(read) || !valid(write)) gl.fail(0x500);
        else if (a == null || b == null || busy(a) || busy(b) || (a.target == 0x8893) != (b.target == 0x8893)) gl.fail(0x502);
        else if (from < 0 || to < 0 || size < 0 || from > a.bytes.length - size || to > b.bytes.length - size
                || a == b && Math.abs(from - to) < size) gl.fail(0x501);
        else if (size > 0) {
            System.arraycopy(a.bytes, from, b.bytes, to, size);
            b.version++;
        }
    }

    /** Tests for running capture on the bound object. / 바인딩한 객체가 기록 중인지 확인한다.
     * @return true when recording / 기록 중이면 참 */
    boolean recording() { return capture.program != null && !capture.paused; }

    /** Tests indexed bindings for a buffer. / 색인 바인딩에 버퍼가 있는지 확인한다.
     * @param slots bindings / 바인딩
     * @param b buffer / 버퍼
     * @return true for a matching slot / 일치하면 참 */
    private static boolean contains(Binding[] slots, Buffer b) {
        if (slots == null || b == null) return false;
        // 일반 바인딩은 색인에 포함하지 않는다.
        for (Binding slot : slots) if (slot != null && slot.buffer == b) return true;
        return false;
    }

    /** Detects conflicting non-feedback uses of one output.
     * 출력 버퍼를 다른 용도로 동시에 사용하는지 확인한다.
     * @param b output / 출력
     * @return true if another target references the buffer / 다른 대상이 참조하면 참 */
    private boolean conflict(Buffer b) {
        if (vertices == b || indices == b || contains(blocks, b)) return true;
        // 피드백 일반 슬롯 자체는 충돌하지 않는다.
        for (Integer key : extra.keySet()) if (key.intValue() != 0x8c8e && extra.get(key) == b) return true;
        // 현재 정점 배열에서 참조하는 속성만 확인한다.
        for (Attribute a : attributes) if (a.buffer == b) return true;
        return false;
    }

    /** Protects captured buffers even when an active object is paused and unbound.
     * 일시정지한 활성 객체의 바인딩이 풀려 있어도 기록 버퍼를 보호한다.
     * @param b buffer / 버퍼
     * @return true if data access must fail / 자료 접근을 거부해야 하면 참 */
    boolean busy(Buffer b) {
        return b.captures > 0 || contains(capture.slots, b) && conflict(b);
    }

    /** Checks conflicts at draw time, including indexed but inactive outputs.
     * 그리기 직전에 사용하지 않는 색인 출력까지 충돌을 확인한다.
     * @return true for safe input and output separation / 입출력이 분리되어 있으면 참 */
    private boolean distinct() {
        if (capture.slots == null) return true;
        // 일반 그리기에서도 실제로 사용하는 입력은 출력 슬롯과 겹칠 수 없다.
        for (int i = 0; i < capture.slots.length; i++) {
            Binding slot = capture.slots[i];
            if (slot == null) continue;
            Buffer b = slot.buffer;
            if (recording()) {
                if (conflict(b)) return false;
            } else {
                if (contains(blocks, b)) return false;
                // 사용 중인 정점 입력을 검사한다.
                for (Attribute a : attributes) if (a.buffer == b && a.enabled) return false;
            }
        }
        return true;
    }

    /** Processes capture object lifetime and transitions. / 기록 객체의 수명과 상태 전이를 처리한다.
     * @param bridge script bridge / 스크립트 브리지
     * @param name method / 메서드
     * @param args parameters / 인수
     * @param p current program / 현재 프로그램
     * @return script result / 스크립트 결과 */
    private JsValue feedback(DomBridge bridge, String name, JsValue[] args, WebGLPrograms.Program p) {
        if (name.startsWith("create")) return new Feedback(bridge.getInterface("WebGLTransformFeedback").getPrototype(), this);
        boolean bind = name.startsWith("bind");
        if (bind || name.startsWith("delete") || name.startsWith("is")) {
            int target = bind ? Ops.toInt32(args[0]) : 0;
            JsValue value = args[bind ? 1 : 0];
            if (!value.isNullOrUndefined() && !(value instanceof Feedback)) throw JsException.typeError("Expected WebGLTransformFeedback");
            Feedback f = value instanceof Feedback ? (Feedback)value : base;
            if (name.startsWith("is")) return Js.bool(f != base && f.owner == this && f.bound && !f.deleted);
            if (bind && target != 0x8e22) gl.fail(0x500);
            else if (f.owner != this || bind && (recording() || f.deleted)) gl.fail(0x502);
            else if (bind) {
                capture = f;
                f.bound = true;
            } else if (f != base && !f.deleted) {
                if (f.program != null) gl.fail(0x502);
                else {
                    if (capture == f) capture = base;
                    f.deleted = true;
                    // 삭제 때 객체가 붙들던 저장소 참조를 돌려준다.
                    if (f.slots != null) {
                        for (Binding slot : f.slots) if (slot != null) reference(slot.buffer, null);
                        f.slots = null;
                    }
                }
            }
        } else if (name.startsWith("begin")) {
            int mode = Ops.toInt32(args[0]);
            if (mode != 0 && mode != 1 && mode != 4) gl.fail(0x500);
            else if (capture.program != null || p == null || !p.linked || p.strides.length == 0
                    || capture.slots == null || capture.slots.length < p.strides.length) gl.fail(0x502);
            else {
                // 출력에 필요한 슬롯 하나라도 빠지면 시작하지 않는다.
                for (int i = 0; i < p.strides.length; i++) {
                    if (capture.slots[i] == null) {
                        gl.fail(0x502);
                        return Js.UNDEFINED;
                    }
                }
                java.util.HashSet<Buffer> outputs = new java.util.HashSet<Buffer>();
                // 출력 변수가 없는 슬롯도 같은 버퍼의 서로 다른 구간을 중복으로 지정할 수 없다.
                for (Binding slot : capture.slots) {
                    if (slot != null && !outputs.add(slot.buffer)) {
                        gl.fail(0x502);
                        return Js.UNDEFINED;
                    }
                }
                capture.program = p;
                capture.mode = mode;
                capture.written = 0;
                p.captures++;
                // 일시정지하거나 바인딩을 바꿔도 참조를 유지한다.
                for (Binding slot : capture.slots) if (slot != null) slot.buffer.captures++;
            }
        } else if (capture.program == null) gl.fail(0x502);
        else if (name.startsWith("end")) {
            capture.program.captures--;
            capture.program = null;
            capture.paused = false;
            // 시작할 때 보존한 참조를 반환한다.
            for (Binding slot : capture.slots) if (slot != null) slot.buffer.captures--;
        } else if (name.startsWith("pause")) {
            if (capture.paused) gl.fail(0x502);
            else capture.paused = true;
        } else if (!capture.paused || capture.program != p) gl.fail(0x502);
        else capture.paused = false;
        return Js.UNDEFINED;
    }



    /** Updates or queries a uniform or feedback slot. / 균일 또는 피드백 슬롯을 변경하거나 조회한다.
     * @param name operation / 연산
     * @param args arguments / 인수
     * @return binding, number or undefined / 바인딩, 수치 또는 undefined */
    private JsValue indexed(String name, JsValue[] args) {
        boolean query = "getIndexedParameter".equals(name), range = "bindBufferRange".equals(name);
        int key = Ops.toInt32(args[0]), index = Ops.toInt32(args[1]);
        int start = range ? offset(args[3]) : 0, size = range ? offset(args[4]) : 0;
        int target = !query ? key : key == 0x8a28 || key == 0x8a29 || key == 0x8a2a ? 0x8a11
                : key == 0x8c8f || key == 0x8c84 || key == 0x8c85 ? 0x8c8e : 0;
        if (target != 0x8a11 && target != 0x8c8e) {
            gl.fail(0x500);
            return query ? Js.NULL : Js.UNDEFINED;
        }
        boolean uniform = target == 0x8a11;
        if (uniform && blocks == null) blocks = new Binding[Math.min(256, gl.object(101, 0x8a2f, 0, null))];
        if (!uniform && capture.slots == null) capture.slots = new Binding[gl.object(101, 0x8c8b, 0, null)];
        Binding[] slots = uniform ? blocks : capture.slots;
        if (index < 0 || index >= slots.length) {
            gl.fail(0x501);
            return query ? Js.NULL : Js.UNDEFINED;
        }
        if (query) {
            Binding slot = slots[index];
            if (key == 0x8a28 || key == 0x8c8f) return slot == null ? Js.NULL : slot.buffer;
            return Js.num(slot == null ? 0 : key == 0x8a29 || key == 0x8c84 ? slot.start : slot.size);
        }
        if (!args[2].isNullOrUndefined() && !(args[2] instanceof Buffer)) throw JsException.typeError("Expected WebGLBuffer");
        Buffer b = args[2] instanceof Buffer ? (Buffer) args[2] : null;
        //  바인딩 뒤 저장소를 할당할 수 있으므로 실제 길이는 소비 시점에 확인한다.
        if (!accepts(target, b) || !uniform && capture.program != null) gl.fail(0x502);
        else if (b != null && range && (start < 0 || size <= 0 || (uniform
                ? start % Math.max(1, gl.object(101, 0x8a34, 0, null)) != 0 : ((start | size) & 3) != 0))) gl.fail(0x501);
        else {
            if (b != null && b.target == 0) b.target = target;
            extra.put(Integer.valueOf(target), b);
            if (!uniform) reference(slots[index] == null ? null : slots[index].buffer, b);
            slots[index] = b == null ? null : new Binding(b, start, size);
        }
        return Js.UNDEFINED;
    }

    /** Clears matching indexed bindings after deletion. / 삭제할 버퍼의 색인 바인딩을 해제한다.
     * @param slots target bindings / 대상 바인딩
     * @param b deleted object / 삭제한 객체 */
    private static void release(Binding[] slots, Buffer b) {
        if (slots == null) return;
        // 한 저장소의 서로 다른 구간이 각각 바인딩될 수 있다.
        for (int i = 0; i < slots.length; i++) if (slots[i] != null && slots[i].buffer == b) slots[i] = null;
    }

    /** Handles buffer allocation, binding and updates. / 버퍼 할당, 바인딩 및 갱신을 처리한다.
     * @param bridge script bridge / 스크립트 브리지
     * @param name method / 메서드
     * @param args parameters / 인수
     * @return result / 결과 */
    private JsValue buffer(DomBridge bridge, String name, JsValue[] args) {
        if ("createBuffer".equals(name)) return new Buffer(bridge.getInterface("WebGLBuffer").getPrototype(), this);
        if ("copyBufferSubData".equals(name)) {
            copy(args);
            return Js.UNDEFINED;
        }
        boolean bind = "bindBuffer".equals(name);
        boolean inspect = "isBuffer".equals(name);
        boolean delete = "deleteBuffer".equals(name);
        int target = inspect || delete ? 0 : Ops.toInt32(args[0]);
        if (bind || inspect || delete) {
            JsValue v = args[bind ? 1 : 0];
            if (!v.isNullOrUndefined() && !(v instanceof Buffer)) throw JsException.typeError("Expected WebGLBuffer");
            Buffer b = v instanceof Buffer ? (Buffer) v : null;
            if (inspect) return Js.bool(b != null && b.owner == this && !b.deleted && b.target != 0);
            if (b != null && b.owner != this) gl.fail(0x502);
            else if (delete) {
                if (b == null || b.deleted) return Js.UNDEFINED;
                if (vertices == b) vertices = null;
                release(blocks, b);
                if (capture.slots != null && capture.program == null) {
                    // 현재 객체의 참조를 해제하고 전환해 둔 객체의 구간은 보존한다.
                    for (int i = 0; i < capture.slots.length; i++) {
                        Binding slot = capture.slots[i];
                        if (slot != null && slot.buffer == b) {
                            reference(b, null);
                            capture.slots[i] = null;
                        }
                    }
                }
                // 한 저장소를 읽기·쓰기 등 여러 대상에 연결할 수 있다.
                while (extra.values().remove(b)) { }
                if (indices == b) indices = reference(indices, null);
                // 현재 배열에서만 분리하고 다른 배열이 참조하는 저장 공간은 유지한다.
                for (Attribute a : attributes) {
                    if (a.buffer == b) a.buffer = reference(a.buffer, null);
                }
                b.deleted = true;
                collect(b);
            } else if (!valid(target)) gl.fail(0x500);
            else if (!accepts(target, b)) gl.fail(0x502);
            else {
                if (b != null && b.target == 0) b.target = target;
                if (target == 0x8892) vertices = b;
                else if (target == 0x8893) indices = reference(indices, b);
                else extra.put(Integer.valueOf(target), b);
            }
            return Js.UNDEFINED;
        }
        boolean query = "getBufferParameter".equals(name);
        boolean full = "bufferData".equals(name);
        int param = query ? Ops.toInt32(args[1]) : full ? Ops.toInt32(args[2]) : offset(args[1]);
        boolean readback = "getBufferSubData".equals(name);
        Span dest = readback ? span(args[2], args, true) : null;
        byte[] data = query || readback ? null : bytes(args, full);
        Buffer b = bound(target);
        if (!valid(target)) gl.fail(0x500);
        else if (b == null || !query && busy(b)) gl.fail(0x502);
        else if (query) {
            if (param == 0x8764) return Js.num(b.bytes.length);
            if (param == 0x8765) return Js.num(b.usage);
            gl.fail(0x500);
        } else if (readback) {
            if (dest != null) {
                if (param < 0 || param > b.bytes.length - dest.length) gl.fail(0x501);
                else System.arraycopy(b.bytes, param, dest.bytes, dest.start, dest.length);
            }
        } else if (data != null && full) {
            if (param != 0x88e4 && param != 0x88e0 && param != 0x88e8
                    && !(gl.second && param >= 0x88e0 && param <= 0x88ea && (param & 3) != 3)) gl.fail(0x500);
            else if (!fits(data.length - b.bytes.length)) gl.fail(0x505);
            else {
                if (data.length == 0) stores.remove(b);
                else stores.put(b, Boolean.TRUE);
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
    private int unit(int type) {
        if (gl.second && (type == 0x1404 || type == 0x1405 || type == 0x8368 || type == 0x8d9f)) return 4;
        if (gl.second && type == 0x140b) return 2;
        if (type == 0x1406) return 4;
        if (type == 0x1402 || type == 0x1403) return 2;
        return type == 0x1400 || type == 0x1401 ? 1 : 0;
    }

    /** Verifies declared block sizes before any shader can read indexed storage.
     * 셰이더가 색인 저장소를 읽기 전에 선언된 블록 크기를 확인한다.
     * @param p linked program / 링크한 프로그램
     * @return true if every required byte is available / 필요한 모든 바이트가 있으면 참 */
    private boolean uniforms(WebGLPrograms.Program p) {
        // 같은 슬롯을 여러 블록에서 읽어도 버전마다 한 번만 복사한다.
        for (int i = 0; i < p.blockBindings.length; i++) {
            int index = p.blockBindings[i];
            Binding b = blocks == null || index >= blocks.length ? null : blocks[index];
            if (b == null || b.buffer.bytes == null) {
                gl.fail(0x502);
                return false;
            }
            int available = b.buffer.bytes.length - b.start;
            if (b.size != 0) available = Math.min(b.size, available);
            if (available < p.blockSizes[i]) {
                gl.fail(0x502);
                return false;
            }
            if (b.uploaded == b.buffer.version) continue;
            byte[] bytes = new byte[Math.min(262144, available)];
            System.arraycopy(b.buffer.bytes, b.start, bytes, 0, bytes.length);
            if (!gl.vertex(120, new int[] { index, 0 }, bytes)) return false;
            b.uploaded = b.buffer.version;
        }
        return true;
    }

    /** Checks every active layout and uploads modified data. / 활성 배치를 모두 확인하고 바뀐 자료를 올린다.
     * @param last maximum vertex index / 최대 정점 인덱스
     * @param instances number of repeated draws / 반복 그리기 개수
     * @param program currently linked inputs / 현재 링크된 입력
     * @return true when safe to draw / 그려도 되면 참 */
    private boolean prepare(long last, int instances, WebGLPrograms.Program program) {
        if (gl.second && !uniforms(program)) return false;
        int active = program.attributes;
        // 크기 계산은 오버플로를 피하도록 long으로 한다.
        for (int i = 0; i < attributes.length; i++) {
            Attribute a = attributes[i];
            if (gl.second && (active & (1 << i)) != 0) {
                int expected = (program.signedInputs & (1 << i)) != 0 ? 1 : (program.unsignedInputs & (1 << i)) != 0 ? 2 : 0;
                int actual = !a.enabled ? kinds[i] : !a.integer ? 0 : (a.type & 1) == 0 ? 1 : 2;
                // 비활성 배열은 현재 상수의 형식을 비교한다.
                if (expected != actual) {
                    gl.fail(0x502);
                    return false;
                }
            }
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
            // 2/10/10/10 형식은 네 성분을 한 워드로 읽는다.
            int bytes = a.type == 0x8368 || a.type == 0x8d9f ? 4 : unit(a.type) * a.size;
            int stride = a.stride == 0 ? bytes : a.stride;
            long end = a.divisor == 0 ? last : (instances - 1) / a.divisor;
            if (a.offset + stride * end + bytes > a.buffer.bytes.length) {
                gl.fail(0x502);
                return false;
            }
            if (a.uploaded != a.buffer.version) {
                int[] layout = { i, a.size, a.type, a.integer ? 2 : a.normalized ? 1 : 0, a.stride, a.offset };
                if (!gl.vertex(20, layout, a.buffer.bytes)) return false;
                if (gl.second && !gl.vertex(112, new int[] { i, (int) a.divisor }, null)) return false;
                a.uploaded = a.buffer.version;
            }
        }
        return true;
    }

    /** Validates index bytes and the maximum referenced vertex.
     * 인덱스 자료와 참조한 최대 정점을 검증한다.
     * @param instanced use a per-instance count / 인스턴스별 개수 사용
     * @param indexed use element array / 인덱스 배열 사용
     * @param args parameters / 인수
     * @param programs program table / 프로그램 표 */
    private void draw(boolean instanced, boolean indexed, JsValue[] args, WebGLPrograms programs) {
        int mode = Ops.toInt32(args[0]);
        int first = indexed ? 0 : Ops.toInt32(args[1]);
        int count = Ops.toInt32(args[indexed ? 1 : 2]);
        int type = indexed ? Ops.toInt32(args[2]) : 0;
        double start = indexed ? pointer(args[3]) : first;
        int instances = instanced ? Ops.toInt32(args[indexed ? 4 : 3]) : 1;
        if (indexed) first = (int) start;
        if (mode < 0 || mode > 6 || indexed && type != 0x1401 && type != 0x1403 && !(gl.second && type == 0x1405)) {
            gl.fail(0x500);
            return;
        }
        if (recording() && count > 0 && instances > 0 && (long)count * instances > 16777216L) {
            gl.fail(0x502);
            return;
        }
        if (first < 0 || count < 0 || instances < 0 || !indexed && count > 4194304 || instanced && (long) count * instances > 16777216L) {
            gl.fail(0x501);
            return;
        }
        // 양수인 큰 인덱스와 개수는 int로 축소하거나 곱하기 전에 버퍼 범위 오류로 구별한다.
        if (!programs.ready() || indexed && (start > Integer.MAX_VALUE || count > 4194304
                || indices == null || first % unit(type) != 0)) {
            gl.fail(0x502);
            return;
        }
        if (!distinct() || recording() && (indexed || mode != capture.mode)) {
            gl.fail(0x502);
            return;
        }
        if (count == 0 || instances == 0) {
            // 정점 자료를 읽지 않더라도 미완성 그리기 대상에 대한 검증은 필요하다.
            if (gl.second) gl.frames.ready(false);
            return;
        }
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
                long index = data[pos] & 255;
                if (step >= 2) index |= (data[pos + 1] & 255) << 8;
                if (step == 4) index |= (data[pos + 2] & 255L) << 16 | (data[pos + 3] & 255L) << 24;
                // 재시작 표지는 정점 메모리를 읽지 않는다.
                if (gl.second && index == (1L << (8 * step)) - 1) continue;
                if (index > last) last = index;
            }
        }
        if (!prepare(last, instances, programs.selected())) return;
        if (recording()) {
            record(first, count, instances, instanced);
            return;
        }
        if (instanced || gl.second && indexed) gl.vertex(indexed ? 111 : 110, new int[] { mode, count, first, type, instances }, data);
        else gl.vertex(indexed ? 23 : 22, new int[] { mode, count, first, type }, data);
    }

    /** Captures one draw with temporary GPU outputs and appends complete primitives.
     * 임시 GPU 출력으로 한 번 그려 완성한 도형만 이어서 저장한다.
     * @param first first vertex / 첫 정점
     * @param count vertex count / 정점 수
     * @param instances instance count / 인스턴스 수
     * @param instanced explicit instanced draw / 명시적인 인스턴스 그리기 여부 */
    private void record(int first, int count, int instances, boolean instanced) {
        int mode = capture.mode, group = mode == 4 ? 3 : mode == 1 ? 2 : 1;
        int verticesWritten = (count - count % group) * instances;
        int[] strides = capture.program.strides;
        // 덧셈이나 곱셈으로 정수 범위를 넘기 전에 각 슬롯을 확인한다.
        for (int i = 0; i < strides.length; i++) {
            Binding b = capture.slots[i];
            int capacity = b.buffer.bytes.length - b.start;
            if (b.size > 0) capacity = Math.min(capacity, b.size);
            if (capacity < 0 || (long)capture.written + verticesWritten > capacity / strides[i]) {
                gl.fail(0x502);
                return;
            }
        }
        if (verticesWritten == 0) return;
        try {
            // 한 번 그릴 분량만 예약하고 나머지 저장소는 그대로 둔다.
            for (int i = 0; i < strides.length; i++) {
                if (!gl.vertex(123, new int[] { i, verticesWritten * strides[i], mode, count }, null)) return;
            }
            if (!gl.vertex(124, new int[] { mode, 0 }, null)) return;
            boolean ok;
            try {
                ok = instanced ? gl.vertex(110, new int[] { mode, count, first, 0, instances }, null)
                        : gl.vertex(22, new int[] { mode, count, first, 0 }, null);
            } finally {
                if (!gl.vertex(125, new int[2], null)) ok = false;
            }
            if (!ok) return;
            // 현재 위치에서 이번 그리기가 출력한 바이트만 갱신한다.
            for (int i = 0; i < strides.length; i++) {
                Binding b = capture.slots[i];
                int position = b.start + capture.written * strides[i];
                if (!gl.vertex(126, new int[] { i, position, verticesWritten * strides[i] }, b.buffer.bytes)) return;
                b.buffer.version++;
            }
            capture.written += verticesWritten;
        } finally {
            gl.vertex(127, new int[2], null);
        }
    }

    /** Sets a constant vertex attribute without altering its captured buffer.
     * 캡처한 버퍼를 유지한 채 상수 정점 값을 지정한다.
     * @param index attribute index / 속성 인덱스
     * @param name method / 메소드
     * @param args arguments / 인수 */
    private void constant(int index, String name, JsValue[] args) {
        if (name.startsWith("vertexAttribI")) {
            boolean unsigned = name.indexOf("ui") >= 0;
            int[] values = { index, 0, 0, 0, 0 };
            JsObject source = null;
            if (name.endsWith("v")) {
                if (!(args[1] instanceof JsObject)) throw JsException.typeError("Expected an integer sequence");
                source = (JsObject) args[1];
                if (Ops.toLength(source.get("length")) < 4) {
                    gl.fail(0x501);
                    return;
                }
            }
            // 부호에 관계없이 하위 32비트를 장치에 전달한다.
            for (int i = 0; i < 4; i++) values[i + 1] = Ops.toInt32(source == null ? args[i + 1] : source.get(Integer.toString(i)));
            if (gl.vertex(unsigned ? 109 : 108, values, null)) {
                System.arraycopy(values, 1, integers[index], 0, 4);
                kinds[index] = unsigned ? 2 : 1;
            }
            return;
        }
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
                Float.floatToIntBits(next[2]), Float.floatToIntBits(next[3]) }, null)) {
            generic[index] = next;
            kinds[index] = 0;
        }
    }

    /** Dispatches buffer and geometry calls. / 버퍼와 도형 호출을 처리한다.
     * @param bridge realm bridge / 영역 브리지
     * @param name method / 메서드
     * @param args parameters / 인수
     * @param programs program table / 프로그램 표
     * @return script result / 스크립트 결과 */
    JsValue call(DomBridge bridge, String name, JsValue[] args, WebGLPrograms programs) {
        if (name.endsWith("TransformFeedback")) return feedback(bridge, name, args, programs.selected());
        if ("getIndexedParameter".equals(name) || "bindBufferRange".equals(name) || "bindBufferBase".equals(name)) {
            return indexed(name, args);
        }
        if (name.endsWith("VertexArray")) return array(bridge, name.substring(0, name.length() - 11), args);
        if (name.indexOf("Buffer") >= 0 || name.startsWith("buffer")) return buffer(bridge, name, args);
        if ("drawRangeElements".equals(name)) {
            int mode = Ops.toInt32(args[0]);
            long start = Ops.toUint32(args[1]), end = Ops.toUint32(args[2]);
            // 범위 힌트에 의존하지 않고 실제 인덱스를 모두 검사한다.
            if (end < start) gl.fail(0x501);
            else draw(false, true, new JsValue[] { Js.num(mode), args[3], args[4], args[5] }, programs);
            return Js.UNDEFINED;
        }
        if (name.startsWith("draw")) {
            draw(name.endsWith("Instanced"), name.startsWith("drawElements"), args, programs);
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
            if (key == 0x88fe && gl.second) return Js.num(a.divisor);
            if (key == 0x88fd && gl.second) return Js.bool(a.integer);
            if (key == 0x8626) {
                JsRealm r = bridge.getRealm();
                if (kinds[index] == 0) return WebGLState.vector(r, generic[index], null);
                if (kinds[index] == 1) return WebGLState.vector(r, null, integers[index]);
                TypedArrayObject out = TypedArrays.newTypedArray(r, ElementType.UINT32, TypedArrays.newArrayBuffer(r, new byte[16]), 0, 4);
                // 원래 상수와 메모리를 공유하지 않는 복사본이다.
                for (int i = 0; i < 4; i++) out.setElement(i, integers[index][i] & 0xffffffffL);
                return out;
            }
            if (key == 0x8622) return Js.bool(a.enabled);
            if (key == 0x8623) return Js.num(a.size);
            if (key == 0x8624) return Js.num(a.stride);
            if (key == 0x8625) return Js.num(a.type);
            if (key == 0x886a) return Js.bool(a.normalized);
            gl.fail(0x500);
            return Js.NULL;
        }
        if ("vertexAttribDivisor".equals(name)) {
            a.divisor = Ops.toUint32(args[1]);
            a.uploaded = -1;
            return Js.UNDEFINED;
        }
        boolean integer = "vertexAttribIPointer".equals(name);
        if (integer || "vertexAttribPointer".equals(name)) {
            int size = Ops.toInt32(args[1]), type = Ops.toInt32(args[2]);
            boolean normalized = !integer && Ops.toBoolean(args[3]);
            int stride = Ops.toInt32(args[integer ? 3 : 4]), start = offset(args[integer ? 4 : 5]);
            int unit = unit(type);
            boolean packed = type == 0x8368 || type == 0x8d9f;
            if (unit == 0 || integer && (type == 0x1406 || type == 0x140b || packed)) gl.fail(0x500);
            else if (size < 1 || size > 4 || stride < 0 || stride > 255 || start < 0) gl.fail(0x501);
            else if (packed && size != 4 || vertices == null && start != 0 || start % unit != 0 || stride % unit != 0) gl.fail(0x502);
            else {
                a.size = size;
                a.type = type;
                a.stride = stride;
                a.offset = start;
                a.normalized = normalized;
                a.integer = integer;
                a.buffer = reference(a.buffer, vertices);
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
