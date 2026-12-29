package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;

/** Keeps hardware object names private to one script context.
 * 하드웨어 객체 이름을 스크립트 컨텍스트 하나에 한정한다. */
final class WebGLPrograms {
    /** Owning context. / 소유 컨텍스트다. */
    private final WebGLContext gl;
    /** Currently installed executable. / 현재 사용 중인 실행 프로그램이다. */
    private Program current;
    /** Live object count. / 살아 있는 객체 수다. */
    private int live;
    /** Uniform operations for this context. / 이 문맥의 uniform 연산이다. */
    private final WebGLUniforms uniforms;

    /** Creates the context's object table. / 컨텍스트의 객체 표를 만든다.
     * @param gl owner / 소유자 */
    WebGLPrograms(WebGLContext gl) {
        this.gl = gl;
        uniforms = new WebGLUniforms(gl, this);
    }

    /** Script handle with an unforgeable Java identity. / 자바 객체로 식별하는 스크립트 핸들이다. */
    static abstract class Handle extends JsObject {
        /** Owner token. / 소유자 식별자다. */
        final WebGLPrograms owner;
        /** Driver object name. / 드라이버 객체 이름이다. */
        final int id;
        /** Deletion requested. / 삭제 요청 여부다. */
        boolean deleted;
        /** Driver or input validation log. / 드라이버 또는 입력 검증 로그다. */
        String log = "";

        /** Binds the handle to its original prototype.
         * 원래 프로토타입에 핸들을 연결한다.
         * @param owner object table / 객체 표
         * @param proto prototype / 프로토타입
         * @param id object name / 객체 이름 */
        Handle(WebGLPrograms owner, JsObject proto, int id) {
            super(proto);
            this.owner = owner;
            this.id = id;
            if (id != 0) owner.live++;
        }
    }

    /** One vertex or fragment shader. / 정점 또는 프래그먼트 셰이더다. */
    static final class Shader extends Handle {
        /** Shader stage. / 셰이더 단계다. */
        final int stage;
        /** Original source. / 원래 소스다. */
        String source = "";
        /** Source for the last compiled executable. / 마지막에 컴파일한 실행 코드의 원문이다. */
        String compiledSource;
        /** Latest compilation status. / 최근 컴파일 상태다. */
        boolean compiled;
        /** Attached program count. / 연결된 프로그램 수다. */
        int references;
        /** Creates a shader. / 셰이더를 만든다.
         * @param owner context state / 문맥 상태
         * @param proto prototype / 프로토타입
         * @param id name / 이름
         * @param stage stage / 단계 */
        Shader(WebGLPrograms owner, JsObject proto, int id, int stage) {
            super(owner, proto, id);
            this.stage = stage;
        }
    }

    /** One linked program and its shader references. / 링크한 프로그램과 셰이더 참조다. */
    static final class Program extends Handle {
        /** Attached stages. / 연결한 단계다. */
        final List<Shader> shaders = new ArrayList<Shader>(2);
        /** Latest link result. / 최근 링크 결과다. */
        boolean linked;
        /** Link generation for uniform locations. / uniform 위치를 위한 링크 세대다. */
        int generation;
        /** Active sampler locations and types in pairs. / 활성 샘플러 위치와 형식 쌍이다. */
        int[] samplers = new int[0];
        /** Linked vertex slots, including matrix columns. / 행렬 열을 포함한 링크된 정점 위치다. */
        int attributes;
        /** Creates a program. / 프로그램을 만든다.
         * @param owner context state / 문맥 상태
         * @param proto prototype / 프로토타입
         * @param id name / 이름 */
        Program(WebGLPrograms owner, JsObject proto, int id) { super(owner, proto, id); }

        /** Drops references after the program is no longer current. / 사용을 마친 프로그램의 참조를 제거한다. */
        void release() {
            // 드라이버가 마지막 연결을 해제할 때 Java의 예약도 함께 돌려준다.
            for (Shader s : shaders) {
                if (--s.references == 0 && s.deleted) owner.live--;
            }
            shaders.clear();
            owner.live--;
        }
    }

    /** Checks the kind, origin and lifetime before any device call.
     * 장치 호출 전에 종류와 소유자, 수명을 확인한다.
     * @param v input handle / 입력 핸들
     * @param program expected kind / 기대 종류
     * @param deleting deletion request / 삭제 요청
     * @return live object or null / 유효 객체 또는 null */
    private Handle handle(JsValue v, boolean program, boolean deleting) {
        if (deleting && v.isNullOrUndefined()) return null;
        if (program ? !(v instanceof Program) : !(v instanceof Shader)) throw JsException.typeError("Wrong WebGL object type");
        Handle h = (Handle) v;
        if (h.owner != this) {
            gl.fail(0x502);
            return null;
        }
        if (h.deleted) {
            if (deleting) return null;
            if (program ? current != h : ((Shader) h).references == 0) {
                gl.fail(0x501);
                return null;
            }
        }
        return h;
    }

    /** Limits array declarations and indexing to small decimal constants until
     * dynamic range analysis is available. The ES compiler also checks the actual declared bounds.
     * 동적 범위 분석 전까지 배열 선언과 인덱스를 작은 십진 상수로 제한한다. ES 컴파일러도 선언 범위를 검사한다.
     * @param source comment-free source / 주석을 지운 소스
     * @return accepted delimiters and indices / 구분자와 인덱스 허용 여부 */
    private boolean bounded(String source) {
        char[] stack = new char[64];
        int depth = 0;
        int indices = 0;
        // 주석을 제거한 뒤의 구분자 쌍을 확인하여 서로 다른 종류가 상쇄되지 않게 한다.
        for (int i = 0; i < source.length(); i++) {
            char ch = source.charAt(i);
            if (ch == '(' || ch == '{') {
                if (depth == stack.length) return false;
                stack[depth++] = ch == '(' ? ')' : '}';
            } else if (ch == ')' || ch == '}') {
                if (depth == 0 || stack[--depth] != ch) return false;
            } else if (ch == '[') {
                if (++indices > 512) return false;
                i++;
                // 숫자 앞뒤의 공백만 허용한다.
                while (i < source.length() && source.charAt(i) <= ' ') i++;
                int start = i;
                int number = 0;
                // 드라이버에 큰 배열이나 동적 식을 전달하지 않는다.
                while (i < source.length() && source.charAt(i) >= '0' && source.charAt(i) <= '9') {
                    number = number * 10 + source.charAt(i++) - '0';
                    if (number > WebGLUniforms.MAX_ARRAY) return false;
                }
                if (start == i || i - start > 1 && source.charAt(start) == '0') return false;
                // 닫는 괄호까지 식이 이어지면 거부한다.
                while (i < source.length() && source.charAt(i) <= ' ') i++;
                if (i >= source.length() || source.charAt(i) != ']') return false;
            } else if (ch == ']') return false;
        }
        return depth == 0;
    }

    /** Substitutes validated decimal object macros in complete identifier tokens.
     * 검증한 십진 상수 매크로를 완전한 식별자 토큰 단위로 치환한다.
     * @param line source line / 소스 한 줄
     * @param constants active numeric macros / 활성 숫자 매크로
     * @return substituted line / 치환한 줄 */
    private static String expand(String line, java.util.Map<String, String> constants) {
        if (constants.isEmpty()) return line;
        StringBuilder output = new StringBuilder();
        int start = 0;
        // 토큰의 일부나 지수 표기의 일부가 상수 이름과 같아도 치환하지 않는다.
        for (int i = 0; i <= line.length(); i++) {
            if (i < line.length() && (Character.isLetterOrDigit(line.charAt(i)) || line.charAt(i) == '_')) continue;
            if (i > start) {
                String word = line.substring(start, i);
                String n = constants.get(word);
                output.append(n == null ? word : n);
            }
            if (i < line.length()) output.append(line.charAt(i));
            start = i + 1;
        }
        return output.toString();
    }

    /** Resolves conditional precision guards without exposing arbitrary preprocessing to the driver.
     * 드라이버에 임의 전처리를 넘기지 않고 정밀도 조건을 처리한다.
     * @param source comment-free shader / 주석을 지운 셰이더
     * @return selected lines or null for unsupported directives / 선택한 줄 또는 미지원 지시문이면 null */
    private String guards(String source) {
        if (source.indexOf('#') < 0) return source;
        boolean[] enabled = new boolean[33], alternate = new boolean[33];
        enabled[0] = true;
        java.util.Map<String, String> constants = new java.util.HashMap<String, String>();
        int depth = 0;
        StringBuilder output = new StringBuilder();
        String[] lines = source.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        // 내장 조건과 단일 정수 상수만 처리하고 원래의 줄 번호를 유지한다.
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (i > 0) output.append('\n');
            if (!line.startsWith("#")) {
                if (enabled[depth]) output.append(expand(lines[i], constants));
                if (output.length() > 65523) return null;
                continue;
            }
            String[] words = line.substring(1).trim().split("\\s+");
            if (words.length == 3 && "define".equals(words[0])) {
                // 재귀 확장이나 드라이버 전처리 없이 정수 리터럴 한 개만 등록한다.
                if (!enabled[depth]) continue;
                String key = words[1];
                if (constants.size() >= 128 || !key.matches("[A-Za-z_][A-Za-z_0-9]*")
                        || key.startsWith("GL_") || key.startsWith("webgl_") || key.startsWith("_webgl_") || key.indexOf("__") >= 0
                        || !words[2].matches("0|[1-9][0-9]{0,3}") || constants.containsKey(key)) return null;
                constants.put(key, words[2]);
            } else if (words.length == 2 && ("ifdef".equals(words[0]) || "ifndef".equals(words[0]))) {
                if (depth >= 32) return null;
                boolean defined;
                if ("GL_ES".equals(words[1]) || constants.containsKey(words[1])) defined = true;
                else if ("GL_FRAGMENT_PRECISION_HIGH".equals(words[1])) {
                    int[] precision = { 0x8b30, 0x8df2, 0 };
                    defined = gl.vertex(102, precision, null) && precision[2] != 0;
                } else return null;
                enabled[depth + 1] = enabled[depth] && (defined == "ifdef".equals(words[0]));
                alternate[++depth] = false;
            } else if (words.length == 1 && "else".equals(words[0])) {
                if (depth == 0 || alternate[depth]) return null;
                enabled[depth] = enabled[depth - 1] && !enabled[depth];
                alternate[depth] = true;
            } else if (words.length == 1 && "endif".equals(words[0])) {
                if (depth == 0) return null;
                depth--;
            } else if (i != 0 || words.length != 2 || !"version".equals(words[0]) || !"100".equals(words[1])) return null;
        }
        return depth == 0 ? output.toString() : null;
    }

    /** Compiles a bounded GLSL ES source after stripping comments.
     * 길이를 제한한 GLSL ES에서 주석을 제거한 뒤 컴파일한다.
     * @param shader shader / 셰이더 */
    private void compile(Shader shader) {
        shader.compiled = false;
        shader.compiledSource = null;
        shader.log = "Source outside supported GLSL ES 1.00 subset";
        String source = shader.source;
        if (source.length() > 65536 - 13) return;
        StringBuilder text = new StringBuilder();
        int comment = 0;
        int token = 0;
        // 줄 번호를 보존하며 주석 속 문자를 드라이버에서 분리한다.
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            char next = i + 1 < source.length() ? source.charAt(i + 1) : 0;
            if (c == '\n' || c == '\r') {
                if (comment == 1) comment = 0;
                text.append(c);
                token = 0;
            } else if (comment == 2 && c == '*' && next == '/') {
                comment = 0;
                i++;
            } else if (comment == 0 && c == '/' && (next == '/' || next == '*')) {
                comment = next == '/' ? 1 : 2;
                i++;
                token = 0;
                text.append(' ');
            } else if (comment == 0) {
                if (c < 32 && c != '\t' || c > 126 || c == '\\' || c == '"' || c == '\'') return;
                token = Character.isLetterOrDigit(c) || c == '_' ? token + 1 : 0;
                if (token > 256) return;
                text.append(c);
            }
        }
        if (comment == 2) return;
        String clean = guards(text.toString().trim());
        // 전처리로 선택된 본문만 대상으로 정수 반복문과 배열 인덱스를 검사한다.
        if (clean != null) clean = WebGLShaderLoops.validate(clean);
        if (clean != null && shader.stage == 0x8b31) clean = WebGLUniforms.vertexIndices(clean);
        if (clean == null || clean.indexOf('#') >= 0 || !bounded(clean)
                || java.util.regex.Pattern.compile("\\b(while|do|buffer|shared)\\b|\\b_?webgl_").matcher(clean).find()) return;
        shader.compiled = gl.object(2, shader.id, 0, "#version 100\n" + clean) == 1;
        if (shader.compiled) shader.compiledSource = clean;
        shader.log = gl.log(false, shader.id);
    }

    /** Implements shader operations. / 셰이더 연산을 구현한다.
     * @param name operation / 연산
     * @param args parameters / 매개변수
     * @return script result / 스크립트 결과 */
    private JsValue shader(String name, JsValue[] args) {
        int param = "getShaderParameter".equals(name) ? Ops.toInt32(args[1]) : 0;
        String source = "shaderSource".equals(name) ? Ops.toString(args[1]) : null;
        Shader s = (Shader) handle(args[0], false, "deleteShader".equals(name));
        if (s == null) return name.startsWith("get") ? Js.NULL : Js.UNDEFINED;
        if (source != null) s.source = source;
        else if ("compileShader".equals(name)) compile(s);
        else if ("getShaderSource".equals(name)) return Js.str(s.source);
        else if ("getShaderInfoLog".equals(name)) return Js.str(s.log);
        else if ("deleteShader".equals(name)) {
            gl.object(3, s.id, 0, null);
            s.deleted = true;
            if (s.references == 0) live--;
        } else {
            if (param == 0x8b81) return Js.bool(s.compiled);
            if (param == 0x8b4f) return Js.num(s.stage);
            if (param == 0x8b80) return Js.bool(s.deleted);
            gl.fail(0x500);
            return Js.NULL;
        }
        return Js.UNDEFINED;
    }

    /** Attaches or detaches one stage. / 한 단계를 연결하거나 해제한다.
     * @param p program / 프로그램
     * @param s shader / 셰이더
     * @param attach attach or detach / 연결 또는 해제 */
    private void attach(Program p, Shader s, boolean attach) {
        if (s == null) return;
        if (attach) {
            // WebGL에서는 같은 단계의 셰이더 두 개를 연결할 수 없다.
            for (Shader previous : p.shaders) {
                if (previous.stage == s.stage) {
                    gl.fail(0x502);
                    return;
                }
            }
            gl.object(6, p.id, s.id, null);
            p.shaders.add(s);
            s.references++;
        } else if (p.shaders.remove(s)) {
            gl.object(7, p.id, s.id, null);
            if (--s.references == 0 && s.deleted) live--;
        } else gl.fail(0x502);
    }

    /** Links only successfully compiled pairs. / 컴파일에 성공한 쌍만 링크한다.
     * @param bridge realm bridge / 영역 브리지
     * @param p program / 프로그램 */
    private void link(DomBridge bridge, Program p) {
        p.generation++;
        p.linked = false;
        p.log = "A compiled vertex and fragment shader are required";
        if (p.shaders.size() != 2 || !p.shaders.get(0).compiled || !p.shaders.get(1).compiled) return;
        p.linked = gl.object(8, p.id, 0, null) == 1;
        p.log = gl.log(true, p.id);
        if (p.linked) {
            p.attributes = uniforms.attributes(bridge, p);
            if (p.attributes < 0) {
                p.linked = false;
                p.log = "Active attributes overlap or exceed available slots";
                return;
            }
            if (!uniforms.fits(bridge, p)) {
                p.linked = false;
                p.log = "Uniforms exceed the available vector rows";
                return;
            }
            p.samplers = uniforms.samplers(bridge, p);
            if (p.samplers == null) {
                p.linked = false;
                p.log = "Cannot validate active samplers";
            }
        }
    }

    /** Reads the current program. / 현재 프로그램을 읽는다.
     * @return current script value / 현재 스크립트 값 */
    JsValue current() { return current == null ? Js.NULL : current; }

    /** Checks for an executable. / 실행 가능한지 확인한다.
     * @return true if linked / 링크 성공 시 참 */
    boolean ready() { return current != null && current.linked; }

    /** Returns the currently selected program. / 현재 선택한 프로그램을 반환한다.
     * @return bound program or null / 연결 프로그램 또는 null */
    Program selected() { return current; }

    /** Dispatches object operations after argument-count checks.
     * 인수 수 검사 후 객체 연산을 실행한다.
     * @param bridge owning realm / 소유 영역
     * @param name method / 메서드
     * @param args arguments / 인수
     * @return script result / 스크립트 결과 */
    JsValue call(DomBridge bridge, String name, JsValue[] args) {
        if (name.startsWith("uniform")) {
            uniforms.set(name, args);
            return Js.UNDEFINED;
        }
        if (name.startsWith("getActive") || name.startsWith("getUniform")) {
            return uniforms.query(bridge, name, args, (Program) handle(args[0], true, false));
        }
        if ("createShader".equals(name) || "createProgram".equals(name)) {
            boolean program = name.equals("createProgram");
            int stage = program ? 0 : Ops.toInt32(args[0]);
            if (!program && stage != 0x8b30 && stage != 0x8b31) {
                gl.fail(0x500);
                return Js.NULL;
            }
            if (live >= 2048) {
                gl.fail(0x505);
                return Js.NULL;
            }
            int id = gl.object(program ? 4 : 1, stage, 0, null);
            if (id == 0) return Js.NULL;
            return program ? new Program(this, bridge.getInterface("WebGLProgram").getPrototype(), id)
                    : new Shader(this, bridge.getInterface("WebGLShader").getPrototype(), id, stage);
        }
        if ("isProgram".equals(name) || "isShader".equals(name)) {
            if (args[0].isNullOrUndefined()) return Js.FALSE;
            if (name.equals("isProgram") ? !(args[0] instanceof Program) : !(args[0] instanceof Shader)) {
                throw JsException.typeError("Wrong WebGL object type");
            }
            Handle h = (Handle) args[0];
            // 삭제를 요청해도 연결 또는 사용 중인 객체는 마지막 참조가 사라질 때까지 유효하다.
            return Js.bool(h.owner == this && (!h.deleted || (h instanceof Program ? current == h : ((Shader) h).references > 0)));
        }
        if (name.startsWith("getShader") || "shaderSource".equals(name) || "compileShader".equals(name)
                || "deleteShader".equals(name)) return shader(name, args);
        if ("useProgram".equals(name) && args[0].isNullOrUndefined()) {
            gl.object(9, 0, 0, null);
            if (current != null && current.deleted) current.release();
            current = null;
            return Js.UNDEFINED;
        }
        int param = "getProgramParameter".equals(name) || "bindAttribLocation".equals(name) ? Ops.toInt32(args[1]) : 0;
        String key = name.endsWith("AttribLocation") ? Ops.toString(args[name.startsWith("bind") ? 2 : 1]) : null;
        Program p = (Program) handle(args[0], true, "deleteProgram".equals(name));
        if (p == null && "getAttribLocation".equals(name)) return Js.num(-1);
        if (p == null) return name.startsWith("get") ? Js.NULL : Js.UNDEFINED;
        if (key != null) {
            if (key.length() > 256 || !key.matches("[a-zA-Z_0-9.\\[\\]]*")) gl.fail(0x501);
            else if (name.startsWith("bind")) {
                if (key.startsWith("gl_") || key.startsWith("webgl_") || key.startsWith("_webgl_")) gl.fail(0x502);
                else gl.object(14, p.id, param, key);
            } else if (!p.linked) gl.fail(0x502);
            else return Js.num(gl.object(15, p.id, 0, key));
            return name.startsWith("bind") ? Js.UNDEFINED : Js.num(-1);
        }
        if ("deleteProgram".equals(name)) {
            gl.object(5, p.id, 0, null);
            p.deleted = true;
            if (current != p) p.release();
        } else if ("attachShader".equals(name) || "detachShader".equals(name)) {
            attach(p, (Shader) handle(args[1], false, false), name.equals("attachShader"));
        } else if ("getAttachedShaders".equals(name)) return bridge.getRealm().newArray(p.shaders);
        else if ("linkProgram".equals(name)) link(bridge, p);
        else if ("getProgramInfoLog".equals(name)) return Js.str(p.log);
        else if ("validateProgram".equals(name)) gl.object(10, p.id, 0, null);
        else if ("useProgram".equals(name)) {
            if (!p.linked) gl.fail(0x502);
            else {
                gl.object(9, p.id, 0, null);
                if (current != null && current != p && current.deleted) current.release();
                current = p;
            }
        } else {
            if (param == 0x8b82) return Js.bool(p.linked);
            if (param == 0x8b80) return Js.bool(p.deleted);
            if (param == 0x8b85) return Js.num(p.shaders.size());
            if (param == 0x8b83) return Js.bool(gl.object(11, p.id, param, null) != 0);
            if (param == 0x8b86 || param == 0x8b89) return Js.num(gl.object(11, p.id, param, null));
            gl.fail(0x500);
            return Js.NULL;
        }
        return Js.UNDEFINED;
    }
}
