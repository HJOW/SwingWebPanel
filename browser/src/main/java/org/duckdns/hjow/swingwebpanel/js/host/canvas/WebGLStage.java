package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Compares the interface of two compiled WebGL 1 shader stages.
 * 컴파일한 두 WebGL 1 셰이더 단계의 인터페이스를 비교한다. */
final class WebGLStage {
    /** Top-level declarations and precision changes. / 최상위 선언과 정밀도 변경이다. */
    private static final Pattern DECL = Pattern.compile("\\b(precision|invariant|varying|uniform)\\s+([^{};]+);");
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
     * @param all global invariance for outputs / 모든 출력의 불변 지정
     * @return stage description or null on invalid invariance / 단계 정보 또는 불변 지정 오류 시 null */
    static WebGLStage read(String text, boolean vertex, boolean all) {
        WebGLStage result = new WebGLStage();
        String floats = vertex ? "highp" : "", integers = vertex ? "highp" : "mediump";
        if (all && vertex) {
            result.invariant.add("gl_Position");
            result.invariant.add("gl_PointSize");
        }
        Matcher d = DECL.matcher(text);
        // 선언 위치보다 뒤에서 바뀐 기본 정밀도는 소급하지 않는다.
        while (d.find()) {
            String qualifier = d.group(1), rest = d.group(2).trim();
            if ("precision".equals(qualifier)) {
                String[] fields = rest.split("\\s+");
                if (fields.length != 2) continue;
                if ("float".equals(fields[1])) floats = fields[0];
                if ("int".equals(fields[1])) integers = fields[0];
                continue;
            }
            boolean explicit = "invariant".equals(qualifier);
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
