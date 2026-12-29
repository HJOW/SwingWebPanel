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
    /** Array bound accepted by the shader validator. / 셰이더 검사가 허용하는 배열 상한이다. */
    static final int MAX_ARRAY = 256;

    /** Simple declarations in the preprocessed WebGL 1 stage.
     * 전처리를 마친 WebGL 1 단계의 기본 자료형 선언이다. */
    private static final java.util.regex.Pattern DECLARATION = java.util.regex.Pattern.compile(
            "\\buniform\\s+(?:(?:highp|mediump|lowp)\\s+)?(float|bool|u?int|[iub]?vec[234]|mat[234](?:x[234])?|sampler2D|samplerCube)\\s+([^;{}]+);");

    /** Declarator and optional bounded length. / 변수 이름과 선택적인 제한된 배열 길이다. */
    private static final java.util.regex.Pattern VARIABLE = java.util.regex.Pattern.compile(
            "\\s*([A-Za-z_]\\w*)\\s*(?:\\[\\s*([0-9]{1,3})\\s*\\])?\\s*");

    /** Simple vertex uniform access with a single index variable.
     * 인덱스 변수 하나를 쓰는 정점 uniform 접근이다. */
    private static final java.util.regex.Pattern INDEX = java.util.regex.Pattern.compile(
            "\\b([A-Za-z_]\\w*)\\s*\\[\\s*([A-Za-z_]\\w*(?:\\s*[+-]\\s*(?:0|[1-9][0-9]{0,2}))?)\\s*\\]");

    /** Builds a balanced selection using constant array subscripts only.
     * 상수 첨자만 사용하는 균형 선택식을 만든다.
     * @param out bounded expression / 크기가 제한된 식
     * @param name uniform name / uniform 이름
     * @param index integer variable / 정수 변수
     * @param lo first element / 첫 원소
     * @param hi last element / 마지막 원소 */
    private static void select(StringBuilder out, String name, String index, int lo, int hi) {
        if (lo == hi) {
            out.append(name).append('[').append(lo).append(']');
            return;
        }
        // 양 끝을 넘는 입력도 유효한 원소만 읽는다.
        int mid = (lo + hi) / 2;
        out.append('(').append(index).append("<=").append(mid).append('?');
        select(out, name, index, lo, mid);
        out.append(':');
        select(out, name, index, mid + 1, hi);
        out.append(')');
    }

    /** Expands vertex-stage uniform indexing before validating all generated subscripts.
     * 생성한 모든 첨자를 검사하기 전에 정점 단계의 uniform 인덱스를 전개한다.
     * @param source preprocessed shader / 전처리된 셰이더
     * @return translated source or null on excess / 변환한 소스 또는 한도 초과 시 null */
    static String vertexIndices(String source) {
        java.util.regex.Matcher uses = INDEX.matcher(source);
        if (!uses.find()) return source;
        java.util.Map<String, Integer> arrays = new java.util.HashMap<String, Integer>();
        java.util.regex.Matcher declarations = DECLARATION.matcher(source);
        // 샘플러는 동적 인덱스를 허용하지 않는다.
        while (declarations.find()) {
            if (declarations.group(1).startsWith("sampler")) continue;
            // 리터럴 길이가 확인되는 기본 자료형 배열만 선택한다.
            for (String item : declarations.group(2).split(",")) {
                java.util.regex.Matcher value = VARIABLE.matcher(item);
                if (!value.matches() || value.group(2) == null || value.group(2).startsWith("0")) continue;
                int length = Integer.parseInt(value.group(2));
                if (length <= MAX_ARRAY) arrays.put(value.group(1), Integer.valueOf(length));
            }
        }
        int next = 0;
        StringBuilder out = new StringBuilder();
        // 전개된 식은 길이와 첨자 개수 검사를 다시 거친다.
        do {
            String name = uses.group(1);
            Integer length = arrays.get(name);
            if (length == null) return null;
            out.append(source.substring(next, uses.start()));
            String index = uses.group(2);
            if (length.intValue() == 1) {
                // 원소 하나라도 인덱스의 정수형 검사를 생략하지 않는다.
                out.append('(').append(index).append("==0?").append(name).append("[0]:").append(name).append("[0])");
            } else {
                select(out, name, index, 0, length.intValue() - 1);
            }
            if (out.length() > 65523) return null;
            next = uses.end();
        } while (uses.find());
        out.append(source.substring(next));
        return out.length() > 65523 ? null : out.toString();
    }



    /** Returns the smaller of the stage and implementation limits.
     * 단계별 장치 한도와 구현 한도 중 작은 값을 반환한다.
     * @param gl context / 문맥
     * @param key stage parameter / 단계별 조회 키
     * @return available rows / 사용 가능한 행 수 */
    static int vectorLimit(WebGLContext gl, int key) {
        return Math.min(MAX_ARRAY, gl.object(101, key, 0, null));
    }

    /** Checks the declared extent of active uniforms even if the driver optimized trailing elements.
     * 드라이버가 뒤쪽 원소를 생략해도 활성 uniform의 선언 길이를 검사한다.
     * @param bridge realm bridge / 영역 브리지
     * @param p linked program / 링크한 프로그램
     * @return true if within the stage budgets / 단계별 한도 이내이면 참 */
    boolean fits(DomBridge bridge, WebGLPrograms.Program p) {
        java.util.Set<String> names = new java.util.HashSet<String>();
        int count = gl.object(11, p.id, 0x8b86, null);
        // 구조체 필드는 드라이버의 자료형과 위치 검증을 유지한다.
        for (int i = 0; i < count; i++) {
            Active a = active(bridge, p, i, true);
            if (a == null) return false;
            int bracket = a.name.indexOf('[');
            names.add(bracket < 0 ? a.name : a.name.substring(0, bracket));
        }
        // 하나의 uniform이 양쪽 단계에 활성인 경우 각각의 한도에 포함한다.
        for (WebGLPrograms.Shader shader : p.shaders) {
            int limit = vectorLimit(gl, shader.stage == 0x8b31 ? 0x8dfb : 0x8dfd);
            int[] rows = new int[5];
            java.util.regex.Matcher declarations = DECLARATION.matcher(shader.compiledSource);
            // 각 벡터와 행렬의 행 너비를 계산하고 배열 하나가 차지하는 연속 길이도 검사한다.
            while (declarations.find()) {
                String type = declarations.group(1);
                int height = type.startsWith("mat") ? type.charAt(3) - '0' : 1;
                int width = type.startsWith("mat") && type.length() == 6 ? type.charAt(5) - '0'
                        : height > 1 ? (height == 3 ? 3 : 4)
                        : type.indexOf("vec") >= 0 ? type.charAt(type.length() - 1) - '0' : 1;
                // 쉼표로 구분된 개별 선언마다 독립된 길이를 쓴다.
                for (String item : declarations.group(2).split(",")) {
                    java.util.regex.Matcher variable = VARIABLE.matcher(item);
                    if (!variable.matches() || !names.contains(variable.group(1))) continue;
                    int n = variable.group(2) == null ? 1 : Integer.parseInt(variable.group(2));
                    if (n * height > limit) return false;
                    rows[width] += n * height;
                }
            }
            // 세 칸 벡터의 남은 한 칸에는 스칼라만 들어간다.
            int left = limit - rows[4] - rows[3];
            if (left < 0 || rows[2] > 2 * left || rows[1] > rows[3] + 4 * left - 2 * rows[2]) return false;
        }
        return true;
    }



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
        return variable(bridge, p, index, uniform ? 31 : 30);
    }

    /** Reads an attribute, uniform or transform feedback descriptor.
     * 속성, uniform 또는 변환 피드백의 설명자를 읽는다.
     * @param bridge realm / 영역
     * @param p program / 프로그램
     * @param index active index / 활성 색인
     * @param op native query / 장치 질의
     * @return descriptor or null / 설명자 또는 null */
    Active variable(DomBridge bridge, WebGLPrograms.Program p, int index, int op) {
        byte[] bytes = new byte[gl.second ? 4096 : 1024];
        int[] values = { p.id, index };
        if (!gl.vertex(op, values, bytes)) return null;
        StringBuilder name = new StringBuilder();
        // 이름은 ASCII 범위다. 널 문자 전까지만 읽는다.
        for (int i = 0; i < bytes.length && bytes[i] != 0; i++) name.append((char)(bytes[i] & 127));
        return new Active(bridge.getInterface("WebGLActiveInfo").getPrototype(), WebGLNames.original(name.toString()), values[0], values[1]);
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
        p.signedInputs = 0;
        p.unsignedInputs = 0;
        // 드라이버에서 중복 위치를 허용해도 WebGL은 활성 속성의 위치 중복을 금지한다.
        for (int i = 0; i < count; i++) {
            Active a = active(bridge, p, i, false);
            if (a == null) return -1;
            // 내장 ID도 활성 목록에 나타날 수 있으나 정점 배열의 위치를 차지하지 않는다.
            if (gl.second && ("gl_VertexID".equals(a.name) || "gl_InstanceID".equals(a.name))) continue;
            int first = gl.object(15, p.id, 0, WebGLNames.driver(a.name));
            int width = a.type >= 0x8b65 && a.type <= 0x8b6a ? 2 + (a.type - 0x8b65) / 2
                    : a.type >= 0x8b5a && a.type <= 0x8b5c ? a.type - 0x8b58 : 1;
            if (first < 0 || first > limit - width) return -1;
            int mask = ((1 << width) - 1) << first;
            if ((mask & used) != 0) return -1;
            used |= mask;
            if (a.type == 0x1404 || a.type >= 0x8b53 && a.type <= 0x8b55) p.signedInputs |= mask;
            if (a.type == 0x1405 || a.type >= 0x8dc6 && a.type <= 0x8dc8) p.unsignedInputs |= mask;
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
            if (WebGLFormats.sampler(a.type) == 0) continue;
            int length = Ops.toInt32(a.get("size"));
            if (length < 1 || length > (slots.length - next) / 2) return null;
            int pos = a.name.lastIndexOf("[0]");
            // 배열 위치가 연속이라는 가정 없이 개별 조회한다.
            for (int j = 0; j < length; j++) {
                String key = j == 0 ? a.name : pos < 0 ? a.name + "[" + j + "]"
                        : a.name.substring(0, pos) + "[" + j + "]" + a.name.substring(pos + 3);
                int location = gl.object(16, p.id, 0, WebGLNames.driver(key));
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

    /** Looks up active uniform indices or metadata, preserving input order.
     * 입력 순서를 유지하며 활성 uniform 색인 또는 정보를 조회한다.
     * @param bridge owning realm / 소유 영역
     * @param p linked program / 링크한 프로그램
     * @param args arguments / 인수
     * @param byName look up by public name / 공개 이름으로 조회
     * @return array or null / 배열 또는 null */
    private JsValue list(DomBridge bridge, WebGLPrograms.Program p, JsValue[] args, boolean byName) {
        if (!(args[1] instanceof JsObject)) throw JsException.typeError("Expected a uniform sequence");
        JsObject input = (JsObject) args[1];
        double count = Ops.toLength(input.get("length"));
        if (count > 16384) {
            gl.fail(0x501);
            return Js.NULL;
        }
        int key = byName ? 0 : Ops.toInt32(args[2]);
        if (!byName && (key < 0x8a37 || key > 0x8a3e || key == 0x8a39)) {
            gl.fail(0x500);
            return Js.NULL;
        }
        JsValue[] out = new JsValue[(int)count];
        int total = byName ? 0 : gl.object(11, p.id, 0x8b86, null);
        // 이름이 비활성이면 해당 원소만 INVALID_INDEX이고 잘못된 색인은 전체 질의를 무효화한다.
        for (int i = 0; i < out.length; i++) {
            JsValue item = input.get(Integer.toString(i));
            if (byName) {
                String text = Ops.toString(item);
                int index = text.length() > 1024 || text.indexOf("webgl_") >= 0 || text.indexOf(0) >= 0 ? -1
                        : gl.object(115, p.id, 0, WebGLNames.driver(text));
                out[i] = Js.num(index & 0xffffffffL);
            } else {
                int index = Ops.toInt32(item);
                if (index < 0 || index >= total) {
                    gl.fail(0x501);
                    return Js.NULL;
                }
                int[] values = { p.id, index, key };
                if (!gl.vertex(116, values, null)) return Js.NULL;
                out[i] = key == 0x8a3e ? Js.bool(values[0] != 0) : Js.num(values[0]);
            }
        }
        return bridge.getRealm().newArray(out);
    }

    /** Returns a named block index, a block name or one of its layout properties.
     * 이름으로 블록 색인을 찾거나 블록 이름 또는 배치 속성을 반환한다.
     * @param bridge owning realm / 소유 영역
     * @param p linked program / 링크한 프로그램
     * @param name operation / 연산
     * @param args arguments / 인수
     * @return public query result / 공개 질의 결과 */
    private JsValue block(DomBridge bridge, WebGLPrograms.Program p, String name, JsValue[] args) {
        if ("getUniformBlockIndex".equals(name)) {
            String key = Ops.toString(args[1]);
            if (key.length() > 1024 || key.indexOf("webgl_") >= 0 || key.indexOf(0) >= 0) return Js.num(4294967295L);
            return Js.num(gl.object(114, p.id, 0, WebGLNames.driver(key)) & 0xffffffffL);
        }
        int index = Ops.toInt32(args[1]);
        int key = name.endsWith("Name") ? 0 : Ops.toInt32(args[2]);
        // 연결되지 않은 프로그램에는 이름을 조회할 활성 블록이 없다.
        if (name.endsWith("Name") && !p.linked) {
            gl.fail(0x502);
            return Js.NULL;
        }


        if (index < 0 || index >= gl.object(11, p.id, 0x8a36, null)) {
            gl.fail(0x501);
            return Js.NULL;
        }
        if (name.endsWith("Name")) {
            byte[] data = new byte[4096];
            int[] values = { p.id, index };
            if (!gl.vertex(118, values, data)) return Js.NULL;
            StringBuilder text = new StringBuilder();
            // 장치에 전달한 ASCII 식별자의 공개 이름을 복원한다.
            for (int i = 0; i < values[0] && i < data.length; i++) text.append((char)(data[i] & 127));
            return Js.str(WebGLNames.original(text.toString()));
        }
        if (key == 0x8a43) {
            int[] count = { p.id, index, 0x8a42 };
            if (!gl.vertex(117, count, null) || count[0] < 0 || count[0] > 16384) return Js.NULL;
            byte[] bytes = new byte[count[0] * 4];
            if (!gl.vertex(117, new int[] { p.id, index, key }, bytes)) return Js.NULL;
            return TypedArrays.newTypedArray(bridge.getRealm(), ElementType.UINT32,
                    TypedArrays.newArrayBuffer(bridge.getRealm(), bytes), 0, count[0]);
        }
        int[] values = { p.id, index, key };
        if (!gl.vertex(117, values, null)) return Js.NULL;
        return key == 0x8a44 || key == 0x8a46 ? Js.bool(values[0] != 0) : Js.num(values[0]);
    }

    /** Queries an active variable, a location, or the current value.
     * 활성 변수나 위치 또는 현재 값을 조회한다.
     * @param bridge realm bridge / 영역 브리지
     * @param name operation / 명령
     * @param args arguments / 인수
     * @param p program / 프로그램
     * @return script value / 스크립트 값 */
    JsValue query(DomBridge bridge, String name, JsValue[] args, WebGLPrograms.Program p) {
        if (p == null) return "getUniformBlockIndex".equals(name) ? Js.num(4294967295L) : Js.NULL;
        if (name.indexOf("UniformBlock") >= 0) return block(bridge, p, name, args);
        if ("getUniformIndices".equals(name) || "getActiveUniforms".equals(name)) {
            return list(bridge, p, args, "getUniformIndices".equals(name));
        }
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
            if (key.length() > (gl.second ? 1024 : 256) || !key.matches("[a-zA-Z_0-9.\\[\\]]*")) {
                gl.fail(0x501);
                return Js.NULL;
            }
            if (key.startsWith("webgl_") || key.indexOf(".webgl_") >= 0) return Js.NULL;
            int slot = gl.object(16, p.id, 0, WebGLNames.driver(key));
            if (slot < 0) return Js.NULL;
            int count = gl.object(11, p.id, 0x8b86, null);
            // 배열 요소는 드라이버가 보고한 첫 원소와 같은 형식을 사용한다.
            for (int i = 0; i < count; i++) {
                Active a = active(bridge, p, i, true);
                if (a == null) break;
                if (a.name.equals(key) || a.name.equals(key + "[0]") || a.name.equals(key.replaceFirst("\\[[0-9]+\\]$", "[0]"))) {
                    return new Location(bridge.getInterface("WebGLUniformLocation").getPrototype(), p, slot, a.type);
                }
            }
            return Js.NULL;
        }
        Location loc = check(args[1], p);
        if (loc == null) return Js.NULL;
        int t = loc.type;
        boolean unsigned = t == 0x1405 || t >= 0x8dc6 && t <= 0x8dc8;
        boolean bool = t >= 0x8b56 && t <= 0x8b59;
        boolean floating = t == 0x1406 || t >= 0x8b50 && t <= 0x8b52 || t >= 0x8b5a && t <= 0x8b5c;
        int n = bool ? t - 0x8b55 : t >= 0x8b50 && t <= 0x8b55 ? 2 + (t - 0x8b50) % 3 : 1;
        if (t >= 0x8dc6 && t <= 0x8dc8) n = t - 0x8dc4;
        if (t >= 0x8b5a && t <= 0x8b5c) n = (t - 0x8b58) * (t - 0x8b58);
        if (t >= 0x8b65 && t <= 0x8b6a) {
            floating = true;
            n = new int[] { 6, 8, 6, 12, 8, 12 }[t - 0x8b65];
        }
        byte[] data = new byte[64];
        if (!gl.vertex(unsigned ? 37 : floating ? 32 : 33, new int[] { p.id, loc.slot }, data)) return Js.NULL;
        ByteBuffer bytes = ByteBuffer.wrap(data).order(ByteOrder.nativeOrder());
        if (n == 1 && unsigned) return Js.num(bytes.getInt() & 0xffffffffL);
        if (n == 1) return bool ? Js.bool(bytes.getInt() != 0) : Js.num(floating ? (double) bytes.getFloat() : bytes.getInt());
        if (bool) {
            JsValue[] values = new JsValue[n];
            // 부울 벡터는 일반 배열로 반환한다.
            for (int i = 0; i < n; i++) values[i] = Js.bool(bytes.getInt() != 0);
            return bridge.getRealm().newArray(values);
        }
        return TypedArrays.newTypedArray(bridge.getRealm(), floating ? ElementType.FLOAT32 : unsigned ? ElementType.UINT32 : ElementType.INT32,
                TypedArrays.newArrayBufferCopy(bridge.getRealm(), data, 0, n * 4), 0, n);
    }

    /** Sets scalar, vector or matrix values on the current program.
     * 현재 프로그램의 스칼라, 벡터 또는 행렬 값을 설정한다.
     * @param name operation / 명령
     * @param args arguments / 인수 */
    void set(String name, JsValue[] args) {
        boolean matrix = name.startsWith("uniformMatrix");
        boolean unsigned = name.endsWith("ui") || name.endsWith("uiv");
        boolean integer = name.endsWith("i") || name.endsWith("iv");
        int width = name.charAt(matrix ? 13 : 7) - '0';
        int rows = matrix ? name.charAt(14) == 'x' ? name.charAt(15) - '0' : width : 1;
        boolean transpose = matrix && Ops.toBoolean(args[1]);
        int count = width;
        long offset = 0;
        JsObject array = null;
        if (name.endsWith("v")) {
            JsValue input = args[matrix ? 2 : 1];
            if (!(input instanceof JsObject)) throw JsException.typeError("Expected a uniform sequence");
            array = (JsObject) input;
            long length = (long) Ops.toLength(array.get("length"));
            int start = matrix ? 3 : 2;
            if (gl.second && args.length > start) {
                // 오프셋 단위는 바이트가 아닌 배열 원소다. unsigned long long 변환 후 범위를 검사한다.
                double number = Ops.toInteger(args[start]);
                if (!Double.isInfinite(number)) offset = (long) (number % 18446744073709551616.0);
                long requested = args.length > start + 1 ? Ops.toUint32(args[start + 1]) : 0;
                if (offset < 0 || offset > length || requested > length - offset) {
                    gl.fail(0x501);
                    return;
                }
                length = requested == 0 ? length - offset : requested;
            }
            // 선택된 구간만 복사하고 정수 변환 전에 한도를 검사한다.
            if (length > 65536) {
                gl.fail(0x501);
                return;
            }
            count = (int)length;
        }
        if (transpose && !gl.second || count == 0 || count > 65536 || count % (width * rows) != 0) {
            gl.fail(0x501);
            return;
        }
        ByteBuffer data = ByteBuffer.allocate(4 * count).order(ByteOrder.nativeOrder());
        // 변환 중 자바스크립트가 프로그램을 바꿀 수 있으므로 위치는 변환 뒤에 확인한다.
        for (int i = 0; i < count; i++) {
            JsValue v = array == null ? args[i + 1] : array.get(Long.toString(offset + i));
            if (integer) data.putInt(Ops.toInt32(v));
            else if (transpose) {
                // JS 원소는 순서대로 읽고 행 우선 행렬마다 열 우선 저장 위치만 바꾼다.
                int at = i % (width * rows);
                int dest = i - at + (at % width) * rows + at / width;
                data.putFloat(dest * 4, (float) Ops.toNumber(v));
            } else data.putFloat((float) Ops.toNumber(v));
        }
        if (args[0].isNullOrUndefined()) return;
        Location loc = check(args[0], programs.selected());
        if (loc == null) return;
        if (WebGLFormats.sampler(loc.type) != 0) {
            if (!integer || unsigned || width != 1) {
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
        if (matrix && width != rows) gl.vertex(39, new int[] { loc.slot, width * 10 + rows }, data.array());
        else gl.vertex(matrix ? 36 : unsigned ? 38 : integer ? 35 : 34, new int[] { loc.slot, width }, data.array());
    }
}
