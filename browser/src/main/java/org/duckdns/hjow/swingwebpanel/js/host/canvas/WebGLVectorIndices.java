package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bounds dynamic GLSL ES 3 vector and matrix subscripts without duplicating the expression.
 * GLSL ES 3 벡터와 행렬의 동적 첨자 식을 중복하지 않고 범위를 제한한다. */
final class WebGLVectorIndices {
    /** Type and declarator name. / 형식과 선언 이름이다. */
    private static final Pattern DECL = Pattern.compile("\\b([biu]?vec[234]|mat[234](?:x[234])?)\\s+([a-zA-Z_]\\w*)\\s*([;=,)\\[])");
    /** Array declarators on the variable or its type. / 변수나 형식에 붙인 배열 선언이다. */
    private static final Pattern ARRAY = Pattern.compile("\\b(?!return\\b|case\\b)\\w+\\s+(\\w+)\\s*\\[|\\]\\s*([a-zA-Z_]\\w*)\\s*[=;,)]");
    /** Integer literal for the existing static bounds check. / 기존 정적 범위 검사를 적용할 정수 리터럴이다. */
    private static final Pattern NUMBER = Pattern.compile("\\s*[+-]?\\s*[0-9]+[uU]?\\s*");
    /** Prevents construction. / 생성을 막는다. */
    private WebGLVectorIndices() { }

    /** Finds the previous non-space character. / 앞의 공백이 아닌 문자를 찾는다.
     * @param text source / 소스
     * @param pos exclusive upper bound / 끝 위치 제외
     * @return position or minus one / 위치 또는 -1 */
    private static int before(String text, int pos) {
        // 어휘 사이의 공백을 건너뛴다.
        while (pos > 0 && text.charAt(pos - 1) <= ' ') pos--;
        return pos - 1;
    }

    /** Wraps direct, unambiguous vector and matrix reads and writes.
     * 형식이 명확한 벡터와 행렬의 직접 읽기와 쓰기에 한도 검사를 씌운다.
     * @param text shader without user webgl_ identifiers / 사용자 webgl_ 식별자가 없는 셰이더
     * @return guarded source, or null for excessive nesting / 검사한 소스 또는 과도한 중첩이면 null */
    static String guard(String text) {
        if (text.indexOf('[') < 0) return text;
        Map<String, String> types = new HashMap<String, String>();
        Matcher m = DECL.matcher(text);
        // 다른 범위에 같은 이름이 있으면 크기를 추정하지 않는다.
        while (m.find()) {
            String key = m.group(2);
            types.put(key, types.containsKey(key) || "[".equals(m.group(3)) ? null : m.group(1));
        }
        if (types.isEmpty()) return text;
        m = ARRAY.matcher(text);
        // 같은 이름의 배열을 벡터로 취급하지 않는다.
        while (m.find()) types.remove(m.group(1) == null ? m.group(2) : m.group(1));
        int[] starts = new int[64], rows = new int[text.length()];
        boolean[] wrapped = new boolean[64];
        int depth = 0, count = 0;
        StringBuilder out = new StringBuilder();
        // 열린 첨자의 깊이별로 독립적인 범위를 유지하고 행렬의 두 번째 첨자는 행 수를 쓴다.
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '[') {
                if (depth == 64 || ++count > 512) return null;
                starts[depth++] = i;
            } else if (ch == ']') {
                if (depth == 0) return null;
                rows[starts[--depth]] = i;
            }
        }
        if (depth != 0) return null;
        // 단일 변수의 직접 첨자만 처리한다. 구조체 필드나 함수 반환값은 기존 검사에 남긴다.
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '[') {
                int pos = before(text, i), size = 0, end = rows[i];
                if (pos >= 0 && text.charAt(pos) == ']') size = rows[pos];
                else if (pos >= 0) {
                    int last = pos + 1;
                    // 왼쪽 피연산자의 전체 이름을 얻는다.
                    while (pos >= 0 && Character.isJavaIdentifierPart(text.charAt(pos))) pos--;
                    int left = before(text, pos + 1);
                    String type = left >= 0 && text.charAt(left) == '.' ? null : types.get(text.substring(pos + 1, last));
                    if (type != null) {
                        size = type.charAt(type.indexOf("vec") >= 0 ? type.length() - 1 : 3) - '0';
                        if (type.startsWith("mat")) rows[end] = type.charAt(type.length() - 1) - '0';
                    }
                }
                // case 레이블의 첨자는 컴파일러가 상수식으로 검증하므로 함수 호출을 삽입하지 않는다.
                boolean dynamic = size >= 2 && size <= 4 && !NUMBER.matcher(text).region(i + 1, end).matches()
                        && WebGLArraySizes.checkedEnd(text, i) != end;
                wrapped[depth++] = dynamic;
                out.append(ch);
                if (dynamic) out.append("webgl_at").append(size).append("((");
                continue;
            }
            if (ch == ']' && wrapped[--depth]) out.append("))");
            out.append(ch);
        }
        return out.length() <= 65523 ? out.toString() : null;
    }

    /** Adds only the signed and unsigned overloads used by the compiled shader.
     * 컴파일할 셰이더가 사용하는 크기의 부호 있는 함수와 없는 함수만 추가한다.
     * @param source device source / 장치 소스
     * @return source with private helpers / 전용 함수를 붙인 소스 */
    static String helpers(String source) {
        if (source.indexOf("webgl_at") < 0) return source;
        StringBuilder out = new StringBuilder();
        if (source.indexOf("webgl_atArray") >= 0) {
            out.append("highp int webgl_atArray(highp int x,highp int n){return clamp(x,0,n-1);}\n");
            out.append("highp uint webgl_atArray(highp uint x,highp int n){return min(x,uint(n-1));}\n");
        }


        // 함수 호출 인수 평가를 한 번으로 유지하며 실수 첨자는 컴파일러가 거부한다.
        for (int n = 2; n <= 4; n++) {
            String name = "webgl_at" + n;
            if (source.indexOf(name) < 0) continue;
            out.append("highp int ").append(name).append("(highp int x){return clamp(x,0,").append(n - 1).append(");}\n");
            out.append("highp uint ").append(name).append("(highp uint x){return min(x,").append(n - 1).append("u);}\n");
        }
        return out.append(source).toString();
    }
}
