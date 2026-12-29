package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ElementType;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;

/** Queries active variables and binds locations to the original program link.
 * 활성 변수를 조회하고 위치를 프로그램의 원래 링크에 연결한다. */
final class WebGLUniforms {
    /** Device owner. / 장치 소유자다. */
    private final WebGLContext gl;
    /** Context program bindings. / 컨텍스트의 프로그램 연결이다. */
    private final WebGLPrograms programs;

    /** Creates the dispatcher. / 처리기를 만든다.
     * @param gl owner / 소유자
     * @param programs program state / 프로그램 상태 */
    WebGLUniforms(WebGLContext gl, WebGLPrograms programs) {
        this.gl = gl;
        this.programs = programs;
    }

    /** Active attribute or uniform. / 활성 속성 또는 uniform이다. */
    static final class Active extends JsObject {
        /** Reported name. / 보고한 이름이다. */
        final String name;
        /** GLSL variable type. / GLSL 변수 형식이다. */
        final int type;
        /** Builds a read-only descriptor. / 읽기 전용 설명자를 만든다.
         * @param proto prototype / 프로토타입
         * @param name variable name / 변수 이름
         * @param size element count / 원소 수
         * @param type variable type / 변수 종류 */
        Active(JsObject proto, String name, int size, int type) {
            super(proto);
            this.name = name;
            this.type = type;
            defineData("name", Js.str(name), false, true, false);
            defineData("type", Js.num(type), false, true, false);
            defineData("size", Js.num(size), false, true, false);
        }
    }

    /** Opaque uniform location. / 내부 값이 노출되지 않는 uniform 위치다. */
    static final class Location extends JsObject {
        /** Program at lookup. / 조회 당시 프로그램이다. */
        final WebGLPrograms.Program program;
        /** Link revision. / 링크 변경 번호다. */
        final int generation;
        /** Actual driver location. / 실제 드라이버 위치다. */
        final int slot;
        /** Active type. / 활성 형식이다. */
        final int type;

        /** Records a successful location lookup. / 성공한 위치 조회를 기록한다.
         * @param proto prototype / 프로토타입
         * @param p program / 프로그램
         * @param slot location / 위치
         * @param type type / 형식 */
        Location(JsObject proto, WebGLPrograms.Program p, int slot, int type) {
            super(proto);
            program = p;
            generation = p.generation;
            this.slot = slot;
            this.type = type;
        }
    }

    /** Reads a single active descriptor. / 활성 변수 하나를 읽는다.
     * @param bridge realm / 영역
     * @param p program / 프로그램
     * @param index variable index / 변수 인덱스
     * @param uniform uniform or attribute / uniform 또는 정점 속성
     * @return descriptor or null / 설명자 또는 null */
    private Active active(DomBridge bridge, WebGLPrograms.Program p, int index, boolean uniform) {
        byte[] bytes = new byte[1024];
        int[] values = { p.id, index };
        if (!gl.vertex(uniform ? 31 : 30, values, bytes)) return null;
        StringBuilder name = new StringBuilder();
        // 이름은 ASCII 범위다. 널 문자 전까지만 읽는다.
        for (int i = 0; i < bytes.length && bytes[i] != 0; i++) name.append((char)(bytes[i] & 127));
        return new Active(bridge.getInterface("WebGLActiveInfo").getPrototype(), name.toString(), values[0], values[1]);
    }

    /** Checks actual attribute slots, counting each matrix column.
     * 행렬의 열을 개별 위치로 세어 실제 활성 정점 속성 위치를 검사한다.
     * @param bridge script bridge / 스크립트 브리지
     * @param p linked program / 링크한 프로그램
     * @return used attribute mask, or minus one on a conflict / 사용 위치 마스크 또는 충돌 시 -1 */
    int attributes(DomBridge bridge, WebGLPrograms.Program p) {
        int count = gl.object(11, p.id, 0x8b89, null);
        int limit = gl.object(25, 0, 0, null);
        int used = 0;
        // 드라이버에서 중복 위치를 허용해도 WebGL은 활성 속성의 위치 중복을 금지한다.
        for (int i = 0; i < count; i++) {
            Active a = active(bridge, p, i, false);
            if (a == null) return -1;
            int first = gl.object(15, p.id, 0, a.name);
            int width = a.type >= 0x8b5a && a.type <= 0x8b5c ? a.type - 0x8b58 : 1;
            if (first < 0 || first > limit - width) return -1;
            int mask = ((1 << width) - 1) << first;
            if ((mask & used) != 0) return -1;
            used |= mask;
        }
        return used;
    }

    /** Records the actual sampler locations, including each active array element.
     * 활성 배열 원소를 포함하여 실제 샘플러 위치를 기록한다.
     * @param bridge realm bridge / 영역 브리지
     * @param p linked program / 링크한 프로그램
     * @return pairs of location and type, or null if unresolved / 위치와 형식 쌍 또는 미확인 시 null */
    int[] samplers(DomBridge bridge, WebGLPrograms.Program p) {
        int count = gl.object(11, p.id, 0x8b86, null);
        int[] slots = new int[64];
        int next = 0;
        // 링크가 바뀌면 활성 변수 목록을 새로 만든다.
        for (int i = 0; i < count; i++) {
            Active a = active(bridge, p, i, true);
            if (a == null) return null;
            if (a.type != 0x8b5e && a.type != 0x8b60) continue;
            int length = Ops.toInt32(a.get("size"));
            if (length < 1 || length > (slots.length - next) / 2) return null;
            int pos = a.name.indexOf("[0]");
            // 배열 위치가 연속이라는 가정 없이 개별 조회한다.
            for (int j = 0; j < length; j++) {
                String key = j == 0 ? a.name : pos < 0 ? a.name + "[" + j + "]"
                        : a.name.substring(0, pos) + "[" + j + "]" + a.name.substring(pos + 3);
                int location = gl.object(16, p.id, 0, key);
                if (location < 0) return null;
                slots[next++] = location;
                slots[next++] = a.type;
            }
        }
        int[] result = new int[next];
        System.arraycopy(slots, 0, result, 0, next);
        return result;
    }

    /** Verifies the location after all script coercions. / 스크립트 변환을 마친 뒤 위치를 확인한다.
     * @param value input / 입력
     * @param p expected program / 기대 프로그램
     * @return current location or null / 유효 위치 또는 null */
    private Location check(JsValue value, WebGLPrograms.Program p) {
        if (!(value instanceof Location)) throw JsException.typeError("Expected WebGLUniformLocation");
        Location loc = (Location) value;
        if (p == null || loc.program != p || !p.linked || loc.generation != p.generation) {
            gl.fail(0x502);
            return null;
        }
        return loc;
    }

    /** Queries an active variable, a location, or the current value.
     * 활성 변수나 위치 또는 현재 값을 조회한다.
     * @param bridge realm bridge / 영역 브리지
     * @param name operation / 명령
     * @param args arguments / 인수
     * @param p program / 프로그램
     * @return script value / 스크립트 값 */
    JsValue query(DomBridge bridge, String name, JsValue[] args, WebGLPrograms.Program p) {
        if (p == null) return Js.NULL;
        if (name.startsWith("getActive")) {
            int index = Ops.toInt32(args[1]);
            if (p.deleted && p != programs.selected()) {
                gl.fail(0x501);
                return Js.NULL;
            }
            Active a = active(bridge, p, index, name.equals("getActiveUniform"));
            return a == null ? Js.NULL : a;
        }
        if (name.equals("getUniformLocation")) {
            String key = Ops.toString(args[1]);
            if (!p.linked || p.deleted && p != programs.selected()) {
                gl.fail(0x502);
                return Js.NULL;
            }
            if (key.length() > 256 || !key.matches("[a-zA-Z_0-9.\\[\\]]*")) {
                gl.fail(0x501);
                return Js.NULL;
            }
            int slot = gl.object(16, p.id, 0, key);
            if (slot < 0) return Js.NULL;
            int count = gl.object(11, p.id, 0x8b86, null);
            // 배열 요소는 드라이버가 보고한 첫 원소와 같은 형식을 사용한다.
            for (int i = 0; i < count; i++) {
                Active a = active(bridge, p, i, true);
                if (a == null) break;
                if (a.name.equals(key) || a.name.equals(key + "[0]") || a.name.equals(key.replaceFirst("\\[[0-9]+\\]", "[0]"))) {
                    return new Location(bridge.getInterface("WebGLUniformLocation").getPrototype(), p, slot, a.type);
                }
            }
            return Js.NULL;
        }
        Location loc = check(args[1], p);
        if (loc == null) return Js.NULL;
        int t = loc.type;
        boolean bool = t >= 0x8b56 && t <= 0x8b59;
        boolean floating = t == 0x1406 || t >= 0x8b50 && t <= 0x8b52 || t >= 0x8b5a && t <= 0x8b5c;
        int n = bool ? t - 0x8b55 : t >= 0x8b50 && t <= 0x8b55 ? 2 + (t - 0x8b50) % 3 : 1;
        if (t >= 0x8b5a && t <= 0x8b5c) n = (t - 0x8b58) * (t - 0x8b58);
        byte[] data = new byte[64];
        if (!gl.vertex(floating ? 32 : 33, new int[] { p.id, loc.slot }, data)) return Js.NULL;
        ByteBuffer bytes = ByteBuffer.wrap(data).order(ByteOrder.nativeOrder());
        if (n == 1) return bool ? Js.bool(bytes.getInt() != 0) : Js.num(floating ? (double) bytes.getFloat() : bytes.getInt());
        if (bool) {
            JsValue[] values = new JsValue[n];
            // 부울 벡터는 일반 배열로 반환한다.
            for (int i = 0; i < n; i++) values[i] = Js.bool(bytes.getInt() != 0);
            return bridge.getRealm().newArray(values);
        }
        return TypedArrays.newTypedArray(bridge.getRealm(), floating ? ElementType.FLOAT32 : ElementType.INT32,
                TypedArrays.newArrayBufferCopy(bridge.getRealm(), data, 0, n * 4), 0, n);
    }

    /** Sets scalar, vector or matrix values on the current program.
     * 현재 프로그램의 스칼라, 벡터 또는 행렬 값을 설정한다.
     * @param name operation / 명령
     * @param args arguments / 인수 */
    void set(String name, JsValue[] args) {
        boolean matrix = name.startsWith("uniformMatrix");
        boolean integer = name.endsWith("i") || name.endsWith("iv");
        int width = name.charAt(matrix ? 13 : 7) - '0';
        int count = width;
        JsObject array = null;
        if (name.endsWith("v")) {
            JsValue input = args[matrix ? 2 : 1];
            if (!(input instanceof JsObject)) throw JsException.typeError("Expected a uniform sequence");
            array = (JsObject) input;
            double length = Ops.toLength(array.get("length"));
            // 정수 변환에서 큰 길이가 최댓값으로 잘리기 전에 원래 길이를 검사한다.
            if (length > 65536) {
                gl.fail(0x501);
                return;
            }
            count = (int)length;
        }
        if (matrix && Ops.toBoolean(args[1]) || count == 0 || count > 65536 || count % (matrix ? width * width : width) != 0) {
            gl.fail(0x501);
            return;
        }
        ByteBuffer data = ByteBuffer.allocate(4 * count).order(ByteOrder.nativeOrder());
        // 변환 중 자바스크립트가 프로그램을 바꿀 수 있으므로 위치는 변환 뒤에 확인한다.
        for (int i = 0; i < count; i++) {
            JsValue v = array == null ? args[i + 1] : array.get(Integer.toString(i));
            if (integer) data.putInt(Ops.toInt32(v));
            else data.putFloat((float) Ops.toNumber(v));
        }
        if (args[0].isNullOrUndefined()) return;
        Location loc = check(args[0], programs.selected());
        if (loc == null) return;
        if (loc.type == 0x8b5e || loc.type == 0x8b60) {
            if (!integer || width != 1) {
                gl.fail(0x502);
                return;
            }
            // 장치에서 받아들이더라도 노출한 텍스처 단위 범위를 벗어나면 거부한다.
            for (int i = 0; i < count; i++) {
                int unit = data.getInt(4 * i);
                if (unit < 0 || unit >= gl.textures.unitCount()) {
                    gl.fail(0x501);
                    return;
                }
            }
        }
        gl.vertex(matrix ? 36 : integer ? 35 : 34, new int[] { loc.slot, width }, data.array());
    }
}
