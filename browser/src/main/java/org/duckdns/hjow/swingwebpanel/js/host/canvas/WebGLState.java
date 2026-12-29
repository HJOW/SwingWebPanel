package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ElementType;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrayObject;

/** Stores validated drawing state independently of framebuffer bindings.
 * 프레임버퍼 바인딩과 독립적으로 검증한 그리기 상태를 보관한다. */
final class WebGLState {
    /** Owning context. / 소유 컨텍스트다. */
    private final WebGLContext gl;
    /** Supported switch keys. / 활성화 가능한 키다. */
    private static final int[] CAPS = { 0xb44, 0xb71, 0xb90, 0xbd0, 0xbe2, 0x8037, 0x809e, 0x80a0, 0x8c89 };
    /** Only dithering starts enabled. / 초기에는 디더링만 활성화된다. */
    private final boolean[] enabled = { false, false, false, true, false, false, false, false, false };
    /** Current channel masks. / 현재 채널 마스크다. */
    private int[] channels = { 1, 1, 1, 1 };
    /** Depth clear value. / 깊이 초기화 값이다. */
    private float depth = 1;
    /** Depth write flag. / 깊이 쓰기 여부다. */
    private boolean writable = true;
    /** Depth comparison. / 깊이 비교 연산이다. */
    private int comparison = 0x201;
    /** Depth range. / 깊이 범위다. */
    private final float[] range = { 0, 1 };
    /** Front face winding. / 앞면의 감기 방향이다. */
    private int winding = 0x901;
    /** Culled faces. / 제거할 면이다. */
    private int cull = 0x405;
    /** Stencil clear value. / 스텐실 초기화 값이다. */
    private int stencil;
    /** Blend color. / 혼합 상수 색이다. */
    private float[] blend = new float[4];
    /** RGB and alpha equations. / 색과 알파 혼합 식이다. */
    private int rgb = 0x8006;
    /** Alpha equation. / 알파 혼합 식이다. */
    private int alpha = 0x8006;
    /** Source and destination factors for both equations. / 두 식의 원본과 대상 계수다. */
    private int[] factors = { 1, 0, 1, 0 };
    /** Sample coverage fraction. / 표본 적용 비율이다. */
    private float coverage = 1;
    /** Whether to invert sample coverage. / 표본 반전 여부다. */
    private boolean invert;
    /** Polygon offset factor. / 다각형 오프셋 계수다. */
    private float factor;
    /** Polygon offset units. / 다각형 오프셋 단위다. */
    private float units;
    /** Requested line width. / 요청한 선 너비다. */
    private float width = 1;
    /** Mipmap generation hint. / 밉맵 생성 힌트다. */
    private int hint = 0x1100;
    /** ES 3 derivative accuracy hint. / ES 3 미분 정밀도 힌트다. */
    private int derivative = 0x1100;
    /** Function, reference, comparison mask, write mask, and three operations per face.
     * 면별 비교 연산, 기준, 비교 마스크, 쓰기 마스크, 세 결과 연산이다. */
    private final int[][] faces = { { 0x207, 0, -1, -1, 0x1e00, 0x1e00, 0x1e00 },
            { 0x207, 0, -1, -1, 0x1e00, 0x1e00, 0x1e00 } };
    /** Stencil query keys in storage order. / 저장 순서에 따른 스텐실 조회 키다. */
    private static final int[][] KEYS = { { 0xb92, 0xb97, 0xb93, 0xb98, 0xb94, 0xb95, 0xb96 },
            { 0x8800, 0x8ca3, 0x8ca4, 0x8ca5, 0x8801, 0x8802, 0x8803 } };

    /** Uses the WebGL defaults. / WebGL 기본값을 사용한다.
     * @param gl context / 컨텍스트 */
    WebGLState(WebGLContext gl) { this.gl = gl; }

    /** Copies state into an independent typed array. / 독립 형식 배열로 상태를 복사한다.
     * @param realm realm / 영역
     * @param f floating values or null / 실수 값 또는 null
     * @param n integer values or null / 정수 값 또는 null
     * @return copy / 복사본 */
    static JsValue vector(JsRealm realm, float[] f, int[] n) {
        int size = f == null ? n.length : f.length;
        TypedArrayObject result = TypedArrays.newTypedArray(realm, f == null ? ElementType.INT32 : ElementType.FLOAT32,
                TypedArrays.newArrayBuffer(realm, new byte[4 * size]), 0, size);
        // 정수와 실수의 자료형을 유지한다.
        for (int i = 0; i < size; i++) result.setElement(i, f == null ? (double)n[i] : f[i]);
        return result;
    }

    /** Returns the selected capability index. / 활성화 항목의 인덱스를 구한다.
     * @param cap capability / 항목
     * @return index or minus one / 인덱스 또는 -1 */
    private int index(int cap) {
        if (cap == 0x8c89 && !gl.second) return -1;
        // 허용된 열거값만 장치에 전달한다.
        for (int i = 0; i < CAPS.length; i++) if (cap == CAPS[i]) return i;
        return -1;
    }

    /** Gets or updates a capability. / 활성화 항목을 조회하거나 변경한다.
     * @param name operation / 연산
     * @param cap capability / 항목
     * @return script value / 스크립트 값 */
    JsValue capability(String name, int cap) {
        int i = index(cap);
        if (i < 0) gl.fail(0x500);
        if ("isEnabled".equals(name)) return Js.bool(i >= 0 && enabled[i]);
        boolean value = "enable".equals(name);
        if (i >= 0 && send(80, cap, value ? 1 : 0)) enabled[i] = value;
        return Js.UNDEFINED;
    }

    /** Gets the current stencil bit mask. / 현재 스텐실 비트 마스크를 구한다.
     * @return usable bits / 사용 가능한 비트 */
    private int mask() { return (1 << gl.object(73, 0xd57, 0, null)) - 1; }

    /** Checks matching front and back stencil state for a draw. / 그리기 전에 앞뒷면 스텐실 일치를 확인한다.
     * @param program selected executable / 선택한 실행 프로그램
     * @return whether the draw is legal / 그리기 허용 여부 */
    boolean canDraw(WebGLPrograms.Program program) {
        if (gl.second && !enabled[index(0x8c89)] && (channels[0] | channels[1] | channels[2] | channels[3]) != 0
                && !gl.frames.compatible(program)) return false;
        if (!enabled[2]) return true;
        int m = mask();
        int[] a = faces[0], b = faces[1];
        if ((a[2] & m) == (b[2] & m) && (a[3] & m) == (b[3] & m)
                && Math.min(m, Math.max(0, a[1])) == Math.min(m, Math.max(0, b[1]))) return true;
        gl.fail(0x502);
        return false;
    }

    /** Reads state without exposing mutable references. / 변경 가능한 참조를 노출하지 않고 상태를 읽는다.
     * @param r realm / 영역
     * @param key parameter / 항목
     * @return state or Java null / 상태 또는 Java null */
    JsValue get(JsRealm r, int key) {
        int cap = index(key);
        if (cap >= 0) return Js.bool(enabled[cap]);
        if (gl.second) {
            switch (key) {
            case 0x8b8b: return Js.num(derivative);
            case 0x9247: return Js.num(0); // 호출자는 대기 없이 동기화 상태를 확인한다.
            case 0x8073: case 0x88ff: case 0x8a2e: case 0x8a2d: case 0x8a2b:
            case 0x8d57: case 0x8c8a: case 0x8c8b: case 0x8c80: case 0x8a2f:
            case 0x8a34: case 0x80e8: case 0x80e9:
                int limit = gl.object(101, key, 0, null);
                return Js.num(key == 0x8a2f ? Math.min(256, limit) : limit);
            case 0x84fd:
                return Js.num(Float.intBitsToFloat(gl.object(99, key, 0, null)));
            case 0x8d6b: case 0x9111: case 0x8a30: case 0x8a31: case 0x8a33:
                int[] words = { key, 0 };
                if (!gl.vertex(107, words, null)) return Js.NULL;
                // 큰 무부호 인덱스도 음수로 바뀌지 않도록 하위 워드를 마스킹한다.
                double value = words[0] * 4294967296.0 + (words[1] & 0xffffffffL);
                return Js.num(key == 0x8a30 ? Math.min(262144, value) : value);
            default: break;
            }
        }
        switch (key) {
        case 0xc23:
            JsValue[] bits = new JsValue[4];
            // 각 채널을 불리언으로 반환한다.
            for (int i = 0; i < 4; i++) bits[i] = Js.bool(channels[i] != 0);
            return r.newArray(bits);
        case 0xb70: return vector(r, range, null);
        case 0xb72: return Js.bool(writable);
        case 0xb73: return Js.num(depth);
        case 0xb74: return Js.num(comparison);
        case 0xb45: return Js.num(cull);
        case 0xb46: return Js.num(winding);
        case 0xb91: return Js.num(stencil);
        case 0x8005: return vector(r, blend, null);
        case 0x8009: return Js.num(rgb);
        case 0x883d: return Js.num(alpha);
        case 0x80c9: return Js.num(factors[0]);
        case 0x80c8: return Js.num(factors[1]);
        case 0x80cb: return Js.num(factors[2]);
        case 0x80ca: return Js.num(factors[3]);
        case 0x80a8: case 0x80a9:
            int samples = gl.frames.samples(false);
            return Js.num(key == 0x80a8 && samples > 0 ? 1 : samples);
        case 0x80aa: return Js.num(coverage);
        case 0x80ab: return Js.bool(invert);
        case 0x8038: return Js.num(factor);
        case 0x2a00: return Js.num(units);
        case 0xb21: return Js.num(width);
        case 0x8192: return Js.num(hint);
        case 0x846d: case 0x846e:
            int[] v = { key, 0 };
            if (!gl.vertex(99, v, null)) return Js.NULL;
            return vector(r, new float[] { Float.intBitsToFloat(v[0]), Float.intBitsToFloat(v[1]) }, null);
        default: break;
        }
        // 앞면과 뒷면에 같은 조회 변환을 적용한다.
        for (int i = 0; i < 2; i++) {
            // 기준값은 현재 스텐실 폭으로 자르고 마스크는 부호 없이 반환한다.
            for (int j = 0; j < 7; j++) {
                if (key == KEYS[i][j]) {
                    int value = faces[i][j];
                    if (j == 1) return Js.num(Math.min(mask(), Math.max(0, value)));
                    return Js.num(value & 0xffffffffL);
                }
            }
        }
        return null;
    }

    /** Sends a two-integer command. / 두 정수 명령을 전달한다.
     * @param op operation / 연산
     * @param a first argument / 첫 인수
     * @param b second argument / 둘째 인수
     * @return success / 성공 여부 */
    private boolean send(int op, int a, int b) { return gl.vertex(op, new int[] { a, b }, null); }

    /** Clamps a normalized float. / 정규화한 실수의 범위를 제한한다.
     * @param n number / 수
     * @return unit value / 단위 구간 값 */
    private float clamp(double n) { return n > 0 ? (float)Math.min(1, n) : 0; }

    /** Applies separate or combined stencil state. / 면별 또는 공통 스텐실 상태를 적용한다.
     * @param name operation / 연산
     * @param a arguments / 인수 */
    private void stencil(String name, JsValue[] a) {
        int start = name.endsWith("Separate") ? 1 : 0;
        int face = start == 0 ? 0x408 : Ops.toInt32(a[0]);
        int op = name.startsWith("stencilMask") ? 89 : name.startsWith("stencilFunc") ? 90 : 91;
        int[] v = new int[op == 89 ? 2 : 4];
        v[0] = face;
        // 스크립트의 변환 부작용을 먼저 처리한다.
        for (int i = 1; i < v.length; i++) v[i] = Ops.toInt32(a[start + i - 1]);
        if (face != 0x404 && face != 0x405 && face != 0x408) {
            gl.fail(0x500);
            return;
        }
        if (!gl.vertex(op, v, null)) return;
        int offset = op == 89 ? 3 : op == 90 ? 0 : 4;
        if (face != 0x405) System.arraycopy(v, 1, faces[0], offset, v.length - 1);
        if (face != 0x404) System.arraycopy(v, 1, faces[1], offset, v.length - 1);
    }

    /** Checks a core blending equation. / 기본 혼합 식인지 확인한다.
     * @param value equation / 식
     * @return legal equation / 허용 여부 */
    private boolean equation(int value) { return value == 0x8006 || value == 0x800a || value == 0x800b
            || gl.second && (value == 0x8007 || value == 0x8008); }

    /** Applies color factors after validating WebGL restrictions.
     * WebGL 제약을 확인한 뒤 색상 혼합 계수를 적용한다.
     * @param a arguments / 인수 */
    private void blendFactors(JsValue[] a) {
        int[] f = new int[4];
        // 두 인수만 받는 메소드는 알파에도 같은 계수를 적용한다.
        for (int i = 0; i < 4; i++) f[i] = i >= a.length ? f[i - 2] : Ops.toInt32(a[i]);
        // 상수 색과 상수 알파를 RGB 식에서 함께 쓸 수 없다.
        for (int i = 0; i < 4; i++) {
            int v = f[i];
            if (v != 0 && v != 1 && !(v >= 0x300 && v <= 0x307) && !(v >= 0x8001 && v <= 0x8004)
                    && !(v == 0x308 && (gl.second || i % 2 == 0))) {
                gl.fail(0x500);
                return;
            }
        }
        if (f[0] >= 0x8001 && f[1] >= 0x8001 && (f[0] < 0x8003) != (f[1] < 0x8003)) gl.fail(0x502);
        else if (gl.vertex(94, f.clone(), null)) factors = f;
    }

    /** Updates blend and sampling state. / 혼합과 표본 상태를 변경한다.
     * @param name operation / 연산
     * @param a arguments / 인수
     * @return whether recognized / 처리한 메소드 여부 */
    private boolean raster(String name, JsValue[] a) {
        if ("blendColor".equals(name)) {
            float[] rgba = new float[4];
            int[] bits = new int[4];
            // 모든 상수 색을 단위 구간으로 제한한다.
            for (int i = 0; i < 4; i++) {
                rgba[i] = clamp(Ops.toNumber(a[i]));
                bits[i] = Float.floatToIntBits(rgba[i]);
            }
            if (gl.vertex(92, bits, null)) blend = rgba;
        } else if (name.startsWith("blendEquation")) {
            int x = Ops.toInt32(a[0]), y = name.endsWith("Separate") ? Ops.toInt32(a[1]) : x;
            if (!equation(x) || !equation(y)) gl.fail(0x500);
            else if (send(93, x, y)) {
                rgb = x;
                alpha = y;
            }
        } else if (name.startsWith("blendFunc")) {
            blendFactors(name.endsWith("Separate") ? a : new JsValue[] { a[0], a[1] });
        } else if ("sampleCoverage".equals(name)) {
            float value = clamp(Ops.toNumber(a[0]));
            boolean flip = Ops.toBoolean(a[1]);
            if (send(95, Float.floatToIntBits(value), flip ? 1 : 0)) {
                coverage = value;
                invert = flip;
            }
        } else if ("polygonOffset".equals(name)) {
            float x = (float)Ops.toNumber(a[0]), y = (float)Ops.toNumber(a[1]);
            if (send(96, Float.floatToIntBits(x), Float.floatToIntBits(y))) {
                factor = x;
                units = y;
            }
        } else if ("lineWidth".equals(name)) {
            float x = (float)Ops.toNumber(a[0]);
            if (!(x > 0)) gl.fail(0x501);
            else if (send(97, Float.floatToIntBits(x), 0)) width = x;
        } else if ("hint".equals(name)) {
            int key = Ops.toInt32(a[0]), mode = Ops.toInt32(a[1]);
            if (key != 0x8192 && !(gl.second && key == 0x8b8b) || mode < 0x1100 || mode > 0x1102) gl.fail(0x500);
            else if (send(98, key, mode)) {
                if (key == 0x8192) hint = mode;
                else derivative = mode;
            }
        } else if ("finish".equals(name) || "flush".equals(name)) send(100, "finish".equals(name) ? 1 : 0, 0);
        else return false;
        return true;
    }

    /** Handles rasterization methods. / 래스터화 메소드를 처리한다.
     * @param name operation / 연산
     * @param a arguments / 인수
     * @return whether recognized / 처리한 메소드 여부 */
    boolean call(String name, JsValue[] a) {
        if ("clearDepth".equals(name)) {
            float value = clamp(Ops.toNumber(a[0]));
            if (send(81, Float.floatToIntBits(value), 0)) depth = value;
        } else if ("clearStencil".equals(name)) {
            int n = Ops.toInt32(a[0]);
            if (send(82, n, 0)) stencil = n;
        } else if ("colorMask".equals(name)) {
            int[] v = new int[4];
            // 모든 채널을 독립적으로 지정한다.
            for (int i = 0; i < 4; i++) v[i] = Ops.toBoolean(a[i]) ? 1 : 0;
            // 명령 배열의 첫 칸은 장치 반환값으로 덮어쓰므로 복사본만 보낸다.
            if (gl.vertex(83, v.clone(), null)) channels = v;
        } else if ("depthMask".equals(name)) {
            boolean write = Ops.toBoolean(a[0]);
            if (send(84, write ? 1 : 0, 0)) writable = write;
        } else if ("depthFunc".equals(name)) {
            int value = Ops.toInt32(a[0]);
            if (send(85, value, 0)) comparison = value;
        } else if ("depthRange".equals(name)) {
            double near = Ops.toNumber(a[0]), far = Ops.toNumber(a[1]);
            if (near > far) gl.fail(0x502);
            else if (send(86, Float.floatToIntBits(clamp(near)), Float.floatToIntBits(clamp(far)))) {
                range[0] = clamp(near);
                range[1] = clamp(far);
            }
        } else if ("frontFace".equals(name)) {
            int value = Ops.toInt32(a[0]);
            if (send(87, value, 0)) winding = value;
        } else if ("cullFace".equals(name)) {
            int value = Ops.toInt32(a[0]);
            if (send(88, value, 0)) cull = value;
        } else if (name.startsWith("stencil")) stencil(name, a);
        else return raster(name, a);
        return true;
    }
}
