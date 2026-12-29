package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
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
    /** Driver objects awaiting deletion or final detach. / 삭제 또는 마지막 연결 해제를 기다리는 장치 객체다. */
    private final HashSet<Allocation> live = new HashSet<Allocation>();
    /** Collected handles to retire on the owning context. / 소유 문맥에서 정리할 수거된 핸들이다. */
    private final ReferenceQueue<Handle> collected = new ReferenceQueue<Handle>();
    /** Uniform operations for this context. / 이 문맥의 uniform 연산이다. */
    private final WebGLUniforms uniforms;

    /** Creates the context's object table. / 컨텍스트의 객체 표를 만든다.
     * @param gl owner / 소유자 */
    WebGLPrograms(WebGLContext gl) {
        this.gl = gl;
        uniforms = new WebGLUniforms(gl, this);
    }

    /** Tracks driver ownership without retaining script objects or their properties.
     * 스크립트 객체나 속성을 붙잡지 않고 드라이버 자원 소유 관계를 기록한다. */
    private final class Allocation extends WeakReference<Handle> {
        /** Driver name to retire. / 회수할 드라이버 이름이다. */
        final int name;
        /** Attached shader reservations for programs only. / 프로그램에만 있는 셰이더 연결 예약이다. */
        final List<Allocation> stages;
        /** Number of programs using this shader. / 이 셰이더를 사용하는 프로그램 수다. */
        int references;
        /** Driver has received the delete call. / 드라이버가 삭제 요청을 받았는지 나타낸다. */
        boolean pending;

        /** Records a new driver object. / 새 드라이버 객체를 기록한다.
         * @param handle script handle / 스크립트 핸들 */
        Allocation(Handle handle) {
            super(handle, collected);
            name = handle.id;
            stages = handle instanceof Program ? new ArrayList<Allocation>(2) : null;
            live.add(this);
        }

        /** Returns the shader reservation after the final detach.
         * 마지막 연결이 해제되면 셰이더 예약을 돌려준다. */
        void detach() {
            if (--references == 0 && pending) live.remove(this);
        }

        /** Returns all reservations of an inactive program. / 비활성 프로그램의 모든 예약을 돌려준다. */
        void release() {
            // 삭제를 요청한 공유 셰이더는 마지막 프로그램이 놓을 때까지 남겨 둔다.
            for (Allocation stage : stages) stage.detach();
            stages.clear();
            live.remove(this);
        }

        /** Sends deletion once, deferring the current program's release until unbound.
         * 삭제를 한 번만 전송하고 사용 중인 프로그램 해제는 바인딩이 끝날 때까지 미룬다.
         * @param bound currently used program / 현재 사용 중인 프로그램 여부 */
        void delete(boolean bound) {
            if (pending) return;
            gl.object(stages == null ? 3 : 5, name, 0, null);
            pending = true;
            if (stages == null) {
                if (references == 0) live.remove(this);
            } else if (!bound) release();
        }
    }

    /** Drains unreachable handles while the owning graphics context is active.
     * 소유 그래픽 문맥이 활성일 때 도달할 수 없는 핸들을 정리한다. */
    private void reclaim() {
        Allocation item;
        // 큐에 늦게 도착한 명시적 삭제는 재사용된 드라이버 이름을 건드리지 않는다.
        while ((item = (Allocation) collected.poll()) != null) {
            if (live.contains(item)) item.delete(false);
        }
    }

    /** Script handle with an unforgeable Java identity. / 자바 객체로 식별하는 스크립트 핸들이다. */
    static abstract class Handle extends JsObject {
        /** Owner token. / 소유자 식별자다. */
        final WebGLPrograms owner;
        /** Driver object name. / 드라이버 객체 이름이다. */
        final int id;
        /** Device reservation or null for a lost context. / 장치 예약이며 문맥 손실 중에는 null이다. */
        final Allocation allocation;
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
            allocation = id == 0 ? null : owner.new Allocation(this);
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
        /** Interface captured by compilation. / 컴파일 시점에 확보한 인터페이스다. */
        WebGLStage declarations;
        /** Latest compilation status. / 최근 컴파일 상태다. */
        boolean compiled;
        /** Source version at the most recent compilation. / 가장 최근 컴파일 시의 소스 버전이다. */
        boolean es300;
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
        /** Indexed binding for each active uniform block. / 활성 uniform 블록별 색인 바인딩이다. */
        int[] blockBindings = new int[0];
        /** Minimum byte counts at each active block. / 활성 블록별 최소 바이트 크기다. */
        int[] blockSizes = new int[0];
        /** Output bytes per vertex at each capture slot. / 각 기록 슬롯의 정점당 바이트 수다. */
        int[] strides = new int[0];
        /** Active capture count, including paused objects. / 일시정지한 객체를 포함한 활성 기록 수다. */
        int captures;
        /** Linked vertex slots, including matrix columns. / 행렬 열을 포함한 링크된 정점 위치다. */
        int attributes;
        /** Linked fragment output mask. / 링크된 조각 출력 비트다. */
        int colors;
        /** Signed integer fragment outputs. / 부호 있는 정수 조각 출력이다. */
        int signedColors;
        /** Unsigned integer fragment outputs. / 부호 없는 정수 조각 출력이다. */
        int unsignedColors;
        /** Signed integer vertex inputs of the linked program. / 링크한 프로그램의 부호 있는 정수 입력이다. */
        int signedInputs;
        /** Explicit attribute bindings retained across links. / 링크 사이에 유지하는 명시적 속성 바인딩이다. */
        final java.util.Map<String, Integer> bindings = new java.util.HashMap<String, Integer>();
        /** Unsigned integer vertex inputs. / 부호 없는 정수 입력이다. */
        int unsignedInputs;
        /** Creates a program. / 프로그램을 만든다.
         * @param owner context state / 문맥 상태
         * @param proto prototype / 프로토타입
         * @param id name / 이름 */
        Program(WebGLPrograms owner, JsObject proto, int id) { super(owner, proto, id); }

        /** Drops references after the program is no longer current. / 사용을 마친 프로그램의 참조를 제거한다. */
        void release() {
            shaders.clear();
            allocation.release();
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
            if (program ? current != h : h.allocation.references == 0) {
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
     * @param es300 whether initialized implicit arrays are permitted / 초기화한 암시적 크기 배열 허용 여부
     * @return accepted delimiters and indices / 구분자와 인덱스 허용 여부 */
    private boolean bounded(String source, boolean es300) {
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
                if (es300) {
                    // 변환기가 삽입한 범위 검사도 중첩한 모든 첨자와 괄호를 다시 확인한다.
                    if (source.startsWith("webgl_at", i + 1)) {
                        if (depth == stack.length) return false;
                        stack[depth++] = ']';
                        continue;
                    }
                    int end = WebGLArraySizes.checkedEnd(source, i);
                    if (end >= 0) {
                        i = end;
                        continue;
                    }
                }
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
                // ES 3의 초기화된 선언은 생성자 또는 원본 배열에서 크기를 추론한다.
                if (es300 && start == i && i < source.length() && source.charAt(i) == ']'
                        && java.util.regex.Pattern.compile("\\]\\s*(?:[a-zA-Z_]\\w*\\s*)?=(?!=)").matcher(source).region(i, source.length()).lookingAt()) continue;
                if (start == i || i - start > 1 && source.charAt(start) == '0') return false;
                // 닫는 괄호까지 식이 이어지면 거부한다.
                while (i < source.length() && source.charAt(i) <= ' ') i++;
                if (i >= source.length() || source.charAt(i) != ']') return false;
            } else if (ch == ']' && (depth == 0 || stack[--depth] != ']')) return false;
        }
        return depth == 0;
    }

    /** Splices physical lines before tokenizing comments and directives in ES 3.
     * ES 3에서 주석과 지시문을 나누기 전에 물리 줄을 연결한다.
     * @param source normalized source / 줄바꿈을 통일한 소스
     * @return joined text with line count restored at logical boundaries / 논리 줄 경계에서 행 수를 보존한 본문 */
    private String splice(String source) {
        if (!gl.second || source.indexOf("\\\n") < 0
                || !java.util.regex.Pattern.compile("^[ \\t]*#[ \\t]*version[ \\t]+300[ \\t]+es\\b").matcher(source).find()) return source;
        StringBuilder out = new StringBuilder(source.length());
        int skipped = 0;
        // 이어 붙인 뒤 생긴 새 역슬래시와 개행을 다시 처리하지 않는다.
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '\\' && i + 1 < source.length() && source.charAt(i + 1) == '\n') {
                skipped++;
                i++;
                continue;
            }
            out.append(c);
            if (c == '\n') {
                // 이어진 토큰 뒤의 다음 논리 줄이 원래 줄 번호를 갖게 한다.
                while (skipped > 0) {
                    out.append('\n');
                    skipped--;
                }
            }
        }
        return out.toString();
    }

    /** Compiles a bounded GLSL ES source after stripping comments.
     * 길이를 제한한 GLSL ES에서 주석을 제거한 뒤 컴파일한다.
     * @param shader shader / 셰이더 */
    private void compile(Shader shader) {
        shader.compiled = false;
        shader.compiledSource = null;
        shader.log = "Source outside supported GLSL ES subset";
        String source = shader.source;
        if (source.length() > 1048576) return;
        StringBuilder text = new StringBuilder();
        int comment = 0, hiddenLines = 0;
        source = splice(source.replace("\r\n", "\n").replace('\r', '\n'));
        // 줄 번호를 보존하며 주석 속 문자를 드라이버에서 분리한다.
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            char next = i + 1 < source.length() ? source.charAt(i + 1) : 0;
            if (c == '\n') {
                // 블록 주석 안의 줄바꿈은 매크로 정의를 끝내지 않는다. 다음 줄의 실제 번호는 보존한다.
                if (comment == 2) {
                    hiddenLines++;
                    continue;
                }
                // 줄 번호 보정을 위해 이전 주석의 줄바꿈을 내보낸다.
                while (hiddenLines > 0) {
                    text.append('\n');
                    hiddenLines--;
                }
                // 줄 주석 끝의 역슬래시는 다음 줄까지 주석을 이어 간다.
                if (comment == 1 && source.charAt(i - 1) != '\\') comment = 0;
                text.append(c);
            } else if (comment == 2 && c == '*' && next == '/') {
                comment = 0;
                i++;
            } else if (comment == 0 && c == '/' && (next == '/' || next == '*')) {
                comment = next == '/' ? 1 : 2;
                i++;
                text.append(' ');
            } else if (comment == 0) {
                // 긴 수평 공백은 토큰 경계 하나로 줄여 네이티브 전달 한도를 유지한다.
                if (c == ' ' || c == '\t') {
                    if (text.length() == 0 || text.charAt(text.length() - 1) != ' ') text.append(' ');
                } else text.append(c);
            }
        }
        if (comment == 2) return;
        WebGLPreprocessor preprocessor = new WebGLPreprocessor(gl, source);
        String clean = preprocessor.process(text.toString());
        shader.es300 = preprocessor.es300;
        // 전처리로 선택된 본문만 대상으로 정수 반복문과 배열 인덱스를 검사한다.
        if (clean != null && shader.es300 && !WebGLOperators.valid(clean, gl)) return;


        if (clean != null) clean = WebGLShaderLoops.validate(clean, shader.es300);
        if (clean != null && !shader.es300 && shader.stage == 0x8b31) clean = WebGLUniforms.vertexIndices(clean);
        if (clean == null || java.util.regex.Pattern.compile("\\b_?webgl_").matcher(clean).find()) return;
        if (shader.es300) clean = WebGLArraySizes.indices(clean);
        if (clean != null && shader.es300) clean = WebGLVectorIndices.guard(clean);
        if (clean == null || clean.indexOf('#') >= 0 || !bounded(clean, shader.es300)
                || !shader.es300 && java.util.regex.Pattern.compile("\\b(while|do)\\b").matcher(clean).find()) return;
        // 다중 그리기 버퍼 확장을 제공하지 않으므로 출력은 첫 위치만 허용한다.
        if (clean.indexOf("gl_FragData") >= 0
                && java.util.regex.Pattern.compile("\\bgl_FragData\\s*\\[(?!\\s*0\\s*\\])").matcher(clean).find()) return;
        shader.declarations = WebGLStage.read(clean, shader.stage == 0x8b31, preprocessor.invariantAll, shader.es300);
        if (shader.declarations == null) return;
        clean = WebGLDeclarations.initialize(clean, shader.es300);
        if (clean == null || !bounded(clean, shader.es300)) return;

        String prefix = shader.es300 ? "#version 300 es\n" : "#version 100\n";
        if (preprocessor.invariantAll) prefix += "#pragma STDGL invariant(all)\n";
        String driver = WebGLNames.driver(clean, shader.es300);
        if (shader.es300 && gl.textures.radeon()) driver = WebGLDeclarations.alignBooleanArrays(driver);
        if (shader.es300) driver = WebGLShaderLoops.guard(WebGLVectorIndices.helpers(driver));
        if (driver == null || prefix.length() + driver.length() > 65536) return;
        shader.compiled = gl.object(2, shader.id, 0, prefix + driver) == 1;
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
            s.allocation.delete(false);
            s.deleted = true;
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
            p.allocation.stages.add(s.allocation);
            s.allocation.references++;
        } else if (p.shaders.remove(s)) {
            gl.object(7, p.id, s.id, null);
            p.allocation.stages.remove(s.allocation);
            s.allocation.detach();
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
        if (p.shaders.get(0).es300 != p.shaders.get(1).es300) {
            p.log = "Shader versions must match";
            return;
        }
        int vertex = p.shaders.get(0).stage == 0x8b31 ? 0 : 1;
        if (!p.shaders.get(vertex).declarations.accepts(p.shaders.get(1 - vertex).declarations)) {
            p.log = "Shader invariance or uniform precision mismatch";
            return;
        }
        Shader input = p.shaders.get(vertex);
        if (input.es300 && !WebGLStage.disjoint(input.compiledSource, p.bindings, gl.object(25, 0, 0, null))) {
            p.log = "Vertex input locations overlap or exceed available slots";
            return;
        }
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
            if (gl.second) {
                WebGLStage.colors(gl, p, p.shaders.get(1 - vertex));
                if (!outputs(bridge, p)) {
                    p.linked = false;
                    p.log = "Cannot validate transform feedback outputs";
                    return;
                }
                int blocks = gl.object(11, p.id, 0x8a36, null);
                if (blocks < 0 || blocks > 256) {
                    p.linked = false;
                    p.log = "Too many uniform blocks";
                    return;
                }
                p.blockBindings = new int[blocks];
                p.blockSizes = new int[blocks];
                // 새 링크는 블록의 연결 위치와 크기를 다시 설정한다.
                for (int i = 0; i < blocks; i++) {
                    int[] data = { p.id, i, 0x8a40 };
                    if (!gl.vertex(117, data, null) || data[0] < 0 || data[0] > 262144) {
                        p.linked = false;
                        p.log = "Uniform block exceeds available storage";
                        return;
                    }
                    p.blockSizes[i] = data[0];
                }
            }
            p.samplers = uniforms.samplers(bridge, p);
            if (p.samplers == null) {
                p.linked = false;
                p.log = "Cannot validate active samplers";
            }
        }
    }

    /** Computes output byte counts from the linked declarations.
     * 링크된 선언에서 출력 바이트 수를 구한다.
     * @param bridge realm / 영역
     * @param p program / 프로그램
     * @return true for supported outputs / 지원하는 출력이면 참 */
    private boolean outputs(DomBridge bridge, Program p) {
        int n = gl.object(11, p.id, 0x8c83, null);
        if (n < 0 || n > 256) return false;
        boolean separate = n > 0 && gl.object(11, p.id, 0x8c7f, null) == 0x8c8d;
        p.strides = new int[separate ? n : Math.min(n, 1)];
        // 행렬은 열 순서로 연속되며 배열의 모든 원소를 포함한다.
        for (int i = 0; i < n; i++) {
            WebGLUniforms.Active a = uniforms.variable(bridge, p, i, 122);
            if (a == null) return false;
            int type = a.type, size = Ops.toInt32(a.get("size")), width;
            if (type == 0x1404 || type == 0x1405 || type == 0x1406) width = 1;
            else if (type >= 0x8b50 && type <= 0x8b55) width = 2 + (type - 0x8b50) % 3;
            else if (type >= 0x8dc6 && type <= 0x8dc8) width = type - 0x8dc4;
            else if (type >= 0x8b5a && type <= 0x8b5c) width = (type - 0x8b58) * (type - 0x8b58);
            else if (type >= 0x8b65 && type <= 0x8b6a) width = new int[] { 6, 8, 6, 12, 8, 12 }[type - 0x8b65];
            else return false;
            if (size < 1 || size > 16384) return false;
            p.strides[separate ? i : 0] += 4 * size * width;
        }
        return true;
    }

    /** Sends a bounded sequence of output names for the next link.
     * 다음 링크에 사용할 출력 이름 목록을 길이 제한 안에서 전달한다.
     * @param args script arguments / 스크립트 인수 */
    private void varyings(JsValue[] args) {
        if (!(args[1] instanceof JsObject)) throw JsException.typeError("Expected a varying sequence");
        JsObject list = (JsObject)args[1];
        double count = Ops.toLength(list.get("length"));
        int mode = Ops.toInt32(args[2]);
        if (mode != 0x8c8c && mode != 0x8c8d) {
            gl.fail(0x500);
            return;
        }
        if (count > 256 || mode == 0x8c8d && count > gl.object(101, 0x8c8b, 0, null)) {
            gl.fail(0x501);
            return;
        }
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        // 드라이버에 전달할 ASCII 이름을 각각 널 문자로 끝낸다.
        for (int i = 0; i < count; i++) {
            String name = Ops.toString(list.get(Integer.toString(i)));
            if (name.length() > 1024 || !name.matches("[a-zA-Z_0-9.\\[\\]]*")) {
                gl.fail(0x501);
                return;
            }
            name = WebGLNames.driver(name);
            if (bytes.size() + name.length() >= 65536) {
                gl.fail(0x501);
                return;
            }
            // 위에서 확인한 문자만 한 바이트씩 저장한다.
            for (int j = 0; j < name.length(); j++) bytes.write(name.charAt(j));
            bytes.write(0);
        }
        Program p = (Program)handle(args[0], true, false);
        if (p != null) gl.vertex(121, new int[] { p.id, mode }, bytes.toByteArray());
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
        if ("transformFeedbackVaryings".equals(name)) {
            varyings(args);
            return Js.UNDEFINED;
        }
        if ("getTransformFeedbackVarying".equals(name)) {
            int i = Ops.toInt32(args[1]);
            Program p = (Program)handle(args[0], true, false);
            if (p == null) return Js.NULL;
            if (!p.linked || i < 0 || i >= gl.object(11, p.id, 0x8c83, null)) {
                gl.fail(0x501);
                return Js.NULL;
            }
            WebGLUniforms.Active a = uniforms.variable(bridge, p, i, 122);
            return a == null ? Js.NULL : a;
        }
        if ("uniformBlockBinding".equals(name)) {
            int index = Ops.toInt32(args[1]), slot = Ops.toInt32(args[2]);
            Program p = (Program) handle(args[0], true, false);
            if (p == null) return Js.UNDEFINED;
            if (index < 0 || index >= p.blockBindings.length || slot < 0 || slot >= Math.min(256, gl.object(101, 0x8a2f, 0, null))) {
                gl.fail(0x501);
            } else if (gl.vertex(119, new int[] { p.id, index, slot }, null)) {
                p.blockBindings[index] = slot;
            }
            return Js.UNDEFINED;
        }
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
            reclaim();
            if (live.size() >= 2048) {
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
            return Js.bool(h.owner == this && (!h.deleted || (h instanceof Program ? current == h : h.allocation.references > 0)));
        }
        if (name.startsWith("getShader") || "shaderSource".equals(name) || "compileShader".equals(name)
                || "deleteShader".equals(name)) return shader(name, args);
        if ("useProgram".equals(name) && gl.buffers.recording()) {
            gl.fail(0x502);
            return Js.UNDEFINED;
        }
        if ("useProgram".equals(name) && args[0].isNullOrUndefined()) {
            gl.object(9, 0, 0, null);
            if (current != null && current.deleted) current.release();
            current = null;
            return Js.UNDEFINED;
        }
        int param = "getProgramParameter".equals(name) || "bindAttribLocation".equals(name) ? Ops.toInt32(args[1]) : 0;
        boolean fragment = "getFragDataLocation".equals(name);
        String key = fragment || name.endsWith("AttribLocation") ? Ops.toString(args[name.startsWith("bind") ? 2 : 1]) : null;
        Program p = (Program) handle(args[0], true, "deleteProgram".equals(name));
        if (p == null && (fragment || "getAttribLocation".equals(name))) return Js.num(-1);
        if (p == null) return name.startsWith("get") ? Js.NULL : Js.UNDEFINED;
        if (key != null) {
            if (key.length() > (gl.second ? 1024 : 256) || !key.matches("[a-zA-Z_0-9.\\[\\]]*")) gl.fail(0x501);
            else if (name.startsWith("bind")) {
                if (key.startsWith("gl_") || key.startsWith("webgl_") || key.startsWith("_webgl_")) gl.fail(0x502);
                else if (param < 0 || param >= gl.object(25, 0, 0, null)) gl.fail(0x501);
                else if (gl.second && p.bindings.size() >= 4096 && !p.bindings.containsKey(key)) gl.fail(0x505);
                else {
                    gl.object(14, p.id, param, WebGLNames.driver(key));
                    if (gl.second) p.bindings.put(key, Integer.valueOf(param));
                }
            } else if (!p.linked) gl.fail(0x502);
            else if (!key.startsWith("webgl_") && !(fragment && key.startsWith("gl_"))) {
                return Js.num(gl.object(fragment ? 17 : 15, p.id, 0, WebGLNames.driver(key)));
            }
            return name.startsWith("bind") ? Js.UNDEFINED : Js.num(-1);
        }
        if ("deleteProgram".equals(name)) {
            p.allocation.delete(current == p);
            p.deleted = true;
            if (current != p) p.shaders.clear();
        } else if ("attachShader".equals(name) || "detachShader".equals(name)) {
            attach(p, (Shader) handle(args[1], false, false), name.equals("attachShader"));
        } else if ("getAttachedShaders".equals(name)) return bridge.getRealm().newArray(p.shaders);
        else if ("linkProgram".equals(name)) {
            if (p.captures > 0) gl.fail(0x502);
            else link(bridge, p);
        }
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
            if (param == 0x8b86 || param == 0x8b89 || gl.second && (param == 0x8a36 || param == 0x8c83 || param == 0x8c7f)) return Js.num(gl.object(11, p.id, param, null));
            gl.fail(0x500);
            return Js.NULL;
        }
        return Js.UNDEFINED;
    }
}
