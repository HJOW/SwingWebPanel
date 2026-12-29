package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;

/** Manages WebGL 2 sampling state independently of texture storage.
 * WebGL 2 표본 설정을 텍스처 저장소와 독립적으로 관리한다. */
final class WebGLSamplers {
    /** Parameters in state order. / 상태 순서대로 나열한 매개변수다. */
    private static final int[] KEYS = { 0x2800, 0x2801, 0x2802, 0x2803, 0x8072, 0x884c, 0x884d, 0x813a, 0x813b };
    /** Current context. / 현재 문맥이다. */
    private final WebGLContext gl;
    /** Bindings by texture unit. / 텍스처 단위별 바인딩이다. */
    private final Sampler[] units;
    /** Number of live device handles. / 살아 있는 장치 핸들 수다. */
    private int count;

    /** A sampler and the settings consulted before each draw.
     * 샘플러와 그리기 전에 확인할 설정이다. */
    static final class Sampler extends JsObject {
        /** Creating namespace. / 생성한 이름 공간이다. */
        final WebGLSamplers owner;
        /** Device name until deletion. / 삭제 전까지 사용할 장치 이름이다. */
        int id;
        /** Filter, wrap, comparison and level of detail values. / 필터·반복·비교·세부 단계 값이다. */
        final float[] values = { 0x2601, 0x2702, 0x2901, 0x2901, 0x2901, 0, 0x203, -1000, 1000 };

        /** Constructs a live handle. / 활성 핸들을 만든다.
         * @param owner namespace / 이름 공간
         * @param proto prototype / 프로토타입
         * @param id device name / 장치 이름 */
        Sampler(WebGLSamplers owner, JsObject proto, int id) {
            super(proto);
            this.owner = owner;
            this.id = id;
        }
    }

    /** Creates empty unit bindings after creation or restoration.
     * 생성 또는 복원 시 빈 단위 바인딩을 만든다.
     * @param gl context / 문맥
     * @param size texture unit count / 텍스처 단위 수 */
    WebGLSamplers(WebGLContext gl, int size) {
        this.gl = gl;
        units = new Sampler[size];
    }

    /** Gets the object on a unit. / 단위에 연결된 객체를 조회한다.
     * @param unit texture unit / 텍스처 단위
     * @return sampler or null / 샘플러 또는 null */
    Sampler bound(int unit) { return units[unit]; }

    /** Handles sampler lifetime, bindings and parameters. / 샘플러 수명·바인딩·설정을 처리한다.
     * @param bridge script environment / 스크립트 환경
     * @param name method / 메소드
     * @param args arguments / 인수
     * @return script result / 스크립트 결과 */
    JsValue call(DomBridge bridge, String name, JsValue[] args) {
        if ("createSampler".equals(name)) {
            if (count >= 4096) {
                gl.fail(0x505);
                return Js.NULL;
            }
            int id = gl.object(137, 0, 0, null);
            if (id == 0) return Js.NULL;
            count++;
            return new Sampler(this, bridge.getInterface("WebGLSampler").getPrototype(), id);
        }
        boolean bind = "bindSampler".equals(name), delete = "deleteSampler".equals(name);
        boolean query = "getSamplerParameter".equals(name), check = "isSampler".equals(name);
        int unit = bind ? Ops.toInt32(args[0]) : 0;
        JsValue object = args[bind ? 1 : 0];
        if (!(object instanceof Sampler) && (!object.isNullOrUndefined() || !bind && !delete && !check)) {
            throw JsException.typeError("Expected WebGLSampler");
        }
        Sampler s = object instanceof Sampler ? (Sampler)object : null;
        if (check) return Js.bool(s != null && s.owner == this && s.id != 0);
        if (s != null && (s.owner != this || s.id == 0 && !delete)) {
            gl.fail(0x502);
            return query ? Js.NULL : Js.UNDEFINED;
        }
        if (bind) {
            if (unit < 0 || unit >= units.length) gl.fail(0x501);
            else if (gl.vertex(139, new int[] { unit, s == null ? 0 : s.id }, null)) units[unit] = s;
        } else if (delete) {
            if (s != null && s.id != 0 && gl.vertex(138, new int[] { s.id, 0 }, null)) {
                s.id = 0;
                count--;
                // 삭제한 객체는 모든 단위에서 즉시 분리된다.
                for (int i = 0; i < units.length; i++) if (units[i] == s) units[i] = null;
            }
        } else {
            int key = Ops.toInt32(args[1]);
            float value = query ? 0 : name.endsWith("f") ? (float)Ops.toNumber(args[2]) : Ops.toInt32(args[2]);
            // 텍스처의 기본 단계나 최대 단계는 샘플러에서 설정할 수 없다.
            for (int i = 0; i < KEYS.length; i++) {
                if (key != KEYS[i]) continue;
                if (query) return Js.num(s.values[i]);
                if (i >= 7) {
                    if (gl.vertex(141, new int[] { s.id, key, Float.floatToIntBits(value) }, null)) s.values[i] = value;
                } else {
                    int v = Math.round(value);
                    boolean valid = i < 2 ? v == 0x2600 || v == 0x2601 || i == 1 && v >= 0x2700 && v <= 0x2703
                            : i < 5 ? v == 0x2901 || v == 0x812f || v == 0x8370
                            : i == 5 ? v == 0 || v == 0x884e : v >= 0x200 && v <= 0x207;
                    if (!valid) gl.fail(0x500);
                    else if (gl.vertex(140, new int[] { s.id, key, v }, null)) s.values[i] = v;
                }
                return Js.UNDEFINED;
            }
            gl.fail(0x500);
            if (query) return Js.NULL;
        }
        return Js.UNDEFINED;
    }
}
