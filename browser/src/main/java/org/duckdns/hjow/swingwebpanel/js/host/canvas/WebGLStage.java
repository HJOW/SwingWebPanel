package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Compares the interface of two compiled WebGL shader stages.
 * 컴파일한 두 WebGL 셰이더 단계의 인터페이스를 비교한다. */
final class WebGLStage {
    /** Top-level declarations and precision changes. / 최상위 선언과 정밀도 변경이다. */
    private static final Pattern DECL = Pattern.compile("\\b(precision|invariant|varying|uniform)\\s+([^{};]+);"
            + "|\\buniform\\s+([a-zA-Z_]\\w*)\\s*\\{([^{}]*)\\}");
    /** Type and optional precision preceding a list. / 목록 앞에 오는 자료형과 선택 정밀도다. */
    private static final Pattern TYPE = Pattern.compile("(?:(lowp|mediump|highp)\\s+)?([a-zA-Z_]\\w*)\\s+(.+)", Pattern.DOTALL);
    /** Names of the stage inputs or outputs marked invariant. / 불변으로 지정된 단계의 입력 또는 출력 이름이다. */
    private final Set<String> invariant = new HashSet<String>();
    /** Varying names of this shader. / 이 셰이더에 선언된 varying 이름이다. */
    private final Set<String> varyings = new HashSet<String>();
    /** Uniform name to effective precision. / uniform 이름과 적용 정밀도의 대응이다. */
    private final Map<String, String> uniforms = new HashMap<String, String>();

    /** Starts with no interface declarations. / 인터페이스 선언이 없는 상태로 시작한다. */
    private WebGLStage() { }

    /** Parses qualifiers separately for each compilation, before device linking.
     * 장치 링크 전 컴파일마다 독립적으로 한정자를 읽는다.
     * @param text validated shader text / 검사한 셰이더 텍스트
     * @param vertex whether this is the vertex stage / 정점 단계인지 여부
     * @param es300 true for ES 3.00 / ES 3.00 여부
     * @param all global invariance for outputs / 모든 출력의 불변 지정
     * @return stage description or null on invalid invariance / 단계 정보 또는 불변 지정 오류 시 null */
    static WebGLStage read(String text, boolean vertex, boolean all, boolean es300) {
        if (es300 && !vertex && all) return null;
        WebGLStage result = new WebGLStage();
        String floats = vertex ? "highp" : "", integers = vertex ? "highp" : "mediump";
        if (all && vertex) {
            result.invariant.add("gl_Position");
            result.invariant.add("gl_PointSize");
        }
        Matcher d = DECL.matcher(text);
        // 선언 위치보다 뒤에서 바뀐 기본 정밀도는 소급하지 않는다.
        while (d.find()) {
            if (d.group(3) != null) {
                // 블록의 인스턴스 이름과 무관하게 선언 시점의 정밀도를 필드별로 기록한다.
                for (String field : d.group(4).split(";")) {
                    Matcher member = TYPE.matcher(field.trim());
                    if (!member.matches()) continue;
                    String kind = member.group(2), precision = member.group(1);
                    if (precision == null) {
                        if (kind.equals("float") || kind.startsWith("vec") || kind.startsWith("mat")) precision = floats;
                        else if (kind.equals("int") || kind.equals("uint") || kind.startsWith("ivec")
                                || kind.startsWith("uvec")) precision = integers;
                    }
                    if (precision == null) continue;
                    // 같은 형식으로 묶은 멤버도 독립적으로 대조한다.
                    for (String fieldName : member.group(3).split(",")) {
                        int end = fieldName.indexOf('[');
                        String name = (end < 0 ? fieldName : fieldName.substring(0, end)).trim();
                        result.uniforms.put(d.group(3) + "." + name, precision);
                    }
                }
                continue;
            }
            String qualifier = d.group(1), rest = d.group(2).trim();
            if ("precision".equals(qualifier)) {
                String[] fields = rest.split("\\s+");
                if (fields.length != 2) continue;
                if ("float".equals(fields[1])) floats = fields[0];
                if ("int".equals(fields[1])) integers = fields[0];
                continue;
            }
            boolean explicit = "invariant".equals(qualifier);
            if (es300 && explicit) {
                // ES 3.00은 정점 출력만 불변으로 지정하며 프래그먼트 입력과 일치를 요구하지 않는다.
                if (!vertex) return null;
                continue;
            }
            if (explicit) {
                if (!rest.matches("(?s)varying\\s+.*")) {
                    // 단독 선언은 앞서 선언한 varying과 허용된 내장 변수만 사용한다.
                    for (String raw : rest.split(",")) {
                        String name = raw.trim();
                        if ("gl_FrontFacing".equals(name) || !name.startsWith("gl_") && !result.varyings.contains(name)) return null;
                        result.invariant.add(name);
                    }
                    continue;
                }
                rest = rest.substring(7).trim();
            }
            Matcher spec = TYPE.matcher(rest);
            if (!spec.matches()) continue;
            String type = spec.group(2), precision = spec.group(1);
            if (precision == null) {
                if (type.equals("int") || type.startsWith("ivec")) precision = integers;
                else if (type.equals("float") || type.startsWith("vec") || type.startsWith("mat")) precision = floats;
                else if (type.startsWith("sampler")) precision = "lowp";
            }
            // 배열은 동일한 변수 이름으로 비교한다.
            for (String item : spec.group(3).split(",")) {
                int pos = item.indexOf('[');
                String name = (pos < 0 ? item : item.substring(0, pos)).trim();
                if ("uniform".equals(qualifier)) {
                    if (precision != null) result.uniforms.put(name, precision);
                } else {
                    result.varyings.add(name);
                    if (explicit || vertex && all) result.invariant.add(name);
                }
            }
        }
        return result;
    }

    /** Vertex input declarations with an optional explicit location.
     * 명시적 위치를 선택적으로 포함하는 정점 입력 선언이다. */
    private static final Pattern INPUT = Pattern.compile(
            "(?:layout\\s*\\(\\s*location\\s*=\\s*([0-9]{1,8})\\s*\\)\\s*)?in\\s+"
            + "(?:(?:lowp|mediump|highp)\\s+)?(\\w+)\\s+([^;()]+)");

    /** Checks input collisions before the device can remove inactive declarations.
     * 장치가 비활성 선언을 제거하기 전에 정점 입력 위치의 충돌을 확인한다.
     * @param text compiled ES 3 vertex source / 컴파일한 ES 3 정점 소스
     * @param bindings API location assignments / API에서 지정한 위치
     * @param limit attribute slots / 정점 위치 개수
     * @return true if disjoint / 겹치지 않으면 참 */
    static boolean disjoint(String text, Map<String, Integer> bindings, int limit) {
        int level = 0, start = 0, used = 0;
        // 최상위 선언만 검사해 함수 매개변수의 in을 제외한다.
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '{') level++;
            if (ch == '}' && --level == 0) start = i + 1;
            if (level != 0 || ch != ';') continue;
            Matcher input = INPUT.matcher(text.substring(start, i).trim());
            start = i + 1;
            if (!input.matches()) continue;
            String type = input.group(2);
            int width = type.startsWith("mat") && type.length() > 3 ? type.charAt(3) - '0' : 1;
            if (width < 1 || width > 4) return false;
            // 셰이더에 명시한 위치를 API 바인딩보다 우선한다.
            for (String name : input.group(3).split(",")) {
                Integer slot = input.group(1) == null ? bindings.get(name.trim()) : Integer.valueOf(input.group(1));
                if (slot == null) continue;
                int first = slot.intValue();
                if (first < 0 || first > limit - width) return false;
                int bits = ((1 << width) - 1) << first;
                if ((bits & used) != 0) return false;
                used |= bits;
            }
        }
        return true;
    }

    /** Fragment output types and declarators. / 조각 출력 형식과 선언자다. */
    private static final Pattern OUTPUT = Pattern.compile("\\bout\\s+(?:(?:lowp|mediump|highp)\\s+)?"
            + "(float|int|uint|[iu]?vec[234])\\s+([^;()]+)$");

    /** Resolves active fragment outputs after link, including array elements.
     * 링크 이후 배열 원소를 포함한 활성 조각 출력을 확인한다.
     * @param gl context / 문맥
     * @param p linked program / 링크한 프로그램
     * @param shader fragment stage / 조각 단계 */
    static void colors(WebGLContext gl, WebGLPrograms.Program p, WebGLPrograms.Shader shader) {
        String source = shader.compiledSource;
        p.colors = p.signedColors = p.unsignedColors = 0;
        if (!shader.es300) {
            if (source.indexOf("gl_FragColor") >= 0 || source.indexOf("gl_FragData") >= 0) p.colors = 1;
            return;
        }
        int depth = 0, start = 0;
        // 함수 본문과 out 매개변수를 제외하고 최상위 출력만 조회한다.
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') depth++;
            if (c == '}' && --depth == 0) start = i + 1;
            if (depth != 0 || c != ';') continue;
            Matcher declaration = OUTPUT.matcher(source.substring(start, i).trim());
            start = i + 1;
            if (!declaration.find()) continue;
            String type = declaration.group(1);
            // 한 선언에 여러 출력 이름을 나열할 수 있다.
            for (String part : declaration.group(2).split(",")) {
                int bracket = part.indexOf('[');
                String name = WebGLNames.driver((bracket < 0 ? part : part.substring(0, bracket)).trim());
                // 배열의 실제 위치를 묻고 활성 원소가 끝나면 멈춘다.
                for (int k = 0; k < (bracket < 0 ? 1 : 16); k++) {
                    int slot = gl.object(17, p.id, 0, bracket < 0 ? name : name + "[" + k + "]");
                    if (slot < 0 || slot >= 16) break;
                    p.colors |= 1 << slot;
                    if (type.startsWith("i")) p.signedColors |= 1 << slot;
                    if (type.startsWith("u")) p.unsignedColors |= 1 << slot;
                }
            }
        }
    }



    /** Matches this vertex stage against the fragment stage.
     * 이 정점 단계를 프래그먼트 단계와 대조한다.
     * @param fragment second stage / 두 번째 단계
     * @return true for compatible declarations / 호환되는 선언이면 참 */
    boolean accepts(WebGLStage fragment) {
        if (fragment.invariant.contains("gl_FragCoord") && !invariant.contains("gl_Position")
                || fragment.invariant.contains("gl_PointCoord") && !invariant.contains("gl_PointSize")) return false;
        // 두 단계의 공통 varying만 비교한다.
        for (String name : fragment.varyings) {
            if (varyings.contains(name) && invariant.contains(name) != fragment.invariant.contains(name)) return false;
        }
        // 공통 uniform의 실제 정밀도가 다른 경우 장치가 허용해도 링크를 거부한다.
        for (String name : fragment.uniforms.keySet()) {
            String value = uniforms.get(name);
            if (value != null && !value.equals(fragment.uniforms.get(name))) return false;
        }
        return true;
    }
}
