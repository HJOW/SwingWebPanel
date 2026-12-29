package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves bounded array expressions in GLSL ES 3.00.
 * GLSL ES 3.00에서 범위를 확인할 수 있는 배열 식을 해석한다. */
final class WebGLArraySizes {
    /** An empty constructor dimension. / 크기를 생략한 생성자다. */
    private static final Pattern CONSTRUCTOR = Pattern.compile("\\[\\s*\\]\\s*\\(");
    /** A declaration with dimensions on the type. / 형식에 크기를 붙인 선언이다. */
    private static final Pattern DECLARED = Pattern.compile("\\b\\w+\\s*\\[\\s*([0-9]{1,3})\\s*\\]\\s*(\\w+)\\s*(?=[=;,])");
    /** A constant array length query. / 상수 배열 길이 질의다. */
    private static final Pattern LENGTH = Pattern.compile("\\[\\s*(\\w+)\\s*\\.\\s*length\\s*\\(\\s*\\)\\s*\\]");
    /** An integer minimum or maximum. / 정수 최솟값 또는 최댓값이다. */
    private static final Pattern LIMIT = Pattern.compile("(min|max)\\s*\\(\\s*(-?[0-9]{1,4})\\s*,\\s*(-?[0-9]{1,4})\\s*\\)");
    /** Integer arithmetic with no unknown identifiers. / 미확정 식별자가 없는 정수 연산이다. */
    private static final Pattern MATH = Pattern.compile("[0-9\\s()+*/%-]{3,160}");

    /** Scalar components and small offsets for an immediate array read.
     * 임시 배열을 읽는 단일 성분과 작은 오프셋이다. */
    private static final String TERM = "[A-Za-z_]\\w*\\s*\\.\\s*[xyzwrgba]";
    /** Restricted read expressions with no assignments or calls. / 대입과 호출이 없는 제한된 읽기 식이다. */
    private static final Pattern READ = Pattern.compile("\\[\\s*(" + TERM + "(?:\\s*[+-]\\s*(?:" + TERM
            + "|[0-9]{1,3}))?)\\s*\\]");
    /** A generated bound checked against the constructor immediately before it.
     * 바로 앞 생성자와 비교할 자동 삽입 범위다. */
    private static final Pattern GUARDED = Pattern.compile("\\[clamp\\(([^,\\[\\]]{1,160}),0,([0-9]{1,3})\\)\\]");
    /** Explicit array dimensions just before constructor arguments. / 생성자 인수 바로 앞의 명시적 크기다. */
    private static final Pattern SIZE = Pattern.compile("\\[\\s*([0-9]{1,3})\\s*\\]\\s*$");
    /** A case label is required to be a constant expression by the compiler.
     * 컴파일러가 상수식으로 제한하는 case 레이블이다. */
    private static final Pattern CASE = Pattern.compile("\\bcase\\s+[A-Za-z_]\\w*\\s*$");
    /** Identifier in a case label index. / case 레이블의 첨자 식별자다. */
    private static final Pattern LABEL = Pattern.compile("\\[\\s*[A-Za-z_]\\w*\\s*\\](?=\\s*:)");

    /** Gets the dimension of the immediate array constructor before a read.
     * 읽기 바로 앞에 있는 배열 생성자의 크기를 구한다.
     * @param s shader / 셰이더
     * @param at opening bracket / 여는 대괄호
     * @return dimension or zero / 크기 또는 0 */
    private static int dimension(String s, int at) {
        int i = at - 1, depth = 0;
        // 바로 앞 함수의 괄호만 거꾸로 짝짓는다.
        while (i >= 0 && s.charAt(i) <= ' ') i--;
        if (i < 0 || s.charAt(i) != ')') return 0;
        // 탐색 길이를 제한하고 가장 바깥쪽 여는 괄호에서 멈춘다.
        for (; i >= 0 && at - i <= 4096; i--) {
            char c = s.charAt(i);
            if (c == ')') depth++;
            if (c == '(' && --depth == 0) {
                Matcher size = SIZE.matcher(s).region(Math.max(0, i - 48), i);
                return size.find() ? Integer.parseInt(size.group(1)) : 0;
            }
        }
        return 0;
    }

    /** Checks a guarded dynamic read or constant case index in a validated shader.
     * 셰이더의 보호된 동적 읽기 또는 상수 case 첨자를 검사한다.
     * @param text shader / 셰이더
     * @param at opening bracket / 여는 대괄호
     * @return closing bracket or minus one / 닫는 대괄호 또는 -1 */
    static int checkedEnd(String text, int at) {
        Matcher m = GUARDED.matcher(text).region(at, text.length());
        if (m.lookingAt() && READ.matcher("[" + m.group(1) + "]").matches()
                && dimension(text, at) == Integer.parseInt(m.group(2)) + 1) return m.end() - 1;
        m = LABEL.matcher(text).region(at, text.length());
        if (m.lookingAt() && CASE.matcher(text).region(Math.max(0, at - 256), at).find()) return m.end() - 1;
        return -1;
    }

    /** Restricts reads of temporary arrays to the constructor's range.
     * 임시 배열 읽기를 생성자의 유효 범위로 제한한다.
     * @param source shader / 셰이더
     * @return guarded source / 범위 검사한 소스 */
    private static String protect(String source) {
        Matcher m = READ.matcher(source);
        StringBuffer result = new StringBuffer();
        // 한 번만 계산한 첨자를 정수 범위로 제한한다.
        while (m.find()) {
            int size = dimension(source, m.start());
            if (size > 0 && size <= WebGLUniforms.MAX_ARRAY) {
                m.appendReplacement(result, "[clamp(" + m.group(1) + ",0," + (size - 1) + ")]");
            }
        }
        return m.appendTail(result).toString();
    }

    /** Names and dimensions of arrays with explicit sizes. / 크기를 명시한 배열의 형식과 이름이다. */
    private static final Pattern DYNAMIC_ARRAY = Pattern.compile("\\b([a-zA-Z_]\\w*)\\s+([a-zA-Z_]\\w*)\\s*\\[\\s*([1-9][0-9]{0,2})\\s*\\]");
    /** Non-opaque types eligible for variable indexing. / 변수로 첨자를 지정할 수 있는 비불투명 형식이다. */
    private static final Pattern ELEMENT = Pattern.compile("bool|float|int|uint|[biu]?vec[234]|mat[234](?:x[234])?");
    /** Named record types. / 이름 있는 구조체 형식이다. */
    private static final Pattern RECORD = Pattern.compile("\\bstruct\\s+([a-zA-Z_]\\w*)\\s*\\{");
    /** An integer name with an optional arithmetic operation. / 정수 이름과 선택적인 산술 연산이다. */
    private static final Pattern DYNAMIC_USE = Pattern.compile("\\b([a-zA-Z_]\\w*)\\s*\\[\\s*"
            + "([a-zA-Z_]\\w*(?:\\s*[+*/%-]\\s*(?:[a-zA-Z_]\\w*|[0-9]+[uU]?))?"
            + "|[0-9]+[uU]?\\s*[+*/%-]\\s*[a-zA-Z_]\\w*)\\s*\\]");

    /** Skips whitespace to the left of a field. / 필드 왼쪽의 공백을 건너뛴다.
     * @param text source / 소스
     * @param i initial position / 시작 위치
     * @return last non-space index or -1 / 공백이 아닌 마지막 위치 또는 -1 */
    private static int previous(String text, int i) {
        // 점과 배열 첨자 앞의 공백을 제외한다.
        while (i >= 0 && text.charAt(i) <= ' ') i--;
        return i;
    }

    /** Returns a side-effect-free path for querying a member's array length.
     * 필드 배열의 길이를 조회할 때 부수 효과가 없는 경로를 반환한다.
     * @param text source / 소스
     * @param start first letter of the member / 필드의 첫 글자
     * @param name member name / 필드 이름
     * @return path or null for unsupported operands / 경로 또는 지원하지 않는 피연산자면 null */
    private static String path(String text, int start, String name) {
        int i = start - 1;
        // 바깥 배열의 첨자는 다시 계산하지 않고 같은 형식의 첫 원소를 참조한다.
        for (int depth = 0; depth < 32; depth++) {
            i = previous(text, i);
            if (i < 0 || text.charAt(i) != '.') return name;
            i = previous(text, i - 1);
            boolean array = i >= 0 && text.charAt(i) == ']';
            if (array) {
                // 호출 결과나 중첩 첨자는 이 경로에서 처리하지 않는다.
                i--;
                while (i >= 0 && text.charAt(i) != '[') {
                    char c = text.charAt(i--);
                    if (c == ']' || c == '(' || c == ')' || c == ';') return null;
                }
                if (i < 0) return null;
                i = previous(text, i - 1);
            }
            int end = i + 1;
            // 접근 경로에서 바로 왼쪽 이름만 분리한다.
            while (i >= 0 && Character.isJavaIdentifierPart(text.charAt(i))) i--;
            if (end == i + 1 || end - i > 1025) return null;
            name = text.substring(i + 1, end) + (array ? "[0]." : ".") + name;
        }
        return null;
    }

    /** Bounds integer subscripts using the actual array length in the shader's scope.
     * 셰이더에서 해당 범위의 실제 배열 길이를 사용해 정수 첨자를 제한한다.
     * @param text source after size folding / 크기 접기 후 소스
     * @return source with guarded accesses / 접근 범위를 제한한 소스 */
    static String indices(String text) {
        if (text.indexOf('[') < 0) return text;
        Map<String, Boolean> arrays = new HashMap<String, Boolean>();
        java.util.Set<String> records = new java.util.HashSet<String>();
        Matcher record = RECORD.matcher(text);
        // 불투명 형식의 동적 인덱싱은 허용하지 않는다.
        while (record.find()) records.add(record.group(1));
        Matcher defs = DYNAMIC_ARRAY.matcher(text);
        // 다른 구조체에 같은 필드 이름이 있어도 길이는 접근 경로마다 따로 조회한다.
        while (defs.find()) {
            if (!ELEMENT.matcher(defs.group(1)).matches() && !records.contains(defs.group(1))) continue;
            String name = defs.group(2);
            boolean valid = !Boolean.FALSE.equals(arrays.get(name)) && Integer.parseInt(defs.group(3)) <= WebGLUniforms.MAX_ARRAY;
            arrays.put(name, Boolean.valueOf(valid));
        }
        if (arrays.isEmpty()) return text;
        Matcher uses = DYNAMIC_USE.matcher(text);
        StringBuffer out = new StringBuffer();
        // 정수 식은 한 번만 평가하고 실제 접근 대상의 길이를 적용한다.
        while (uses.find()) {
            String name = uses.group(1);
            if (!Boolean.TRUE.equals(arrays.get(name))) continue;
            int at = text.indexOf('[', uses.start());
            if (checkedEnd(text, at) == uses.end() - 1) continue;
            String array = path(text, uses.start(), name);
            if (array == null) continue;
            uses.appendReplacement(out, Matcher.quoteReplacement(name + "[webgl_atArray(" + uses.group(2) + "," + array + ".length())]"));
            if (out.length() > 65523) return null;
        }
        return uses.appendTail(out).toString();
    }



    /** Prevents construction. / 인스턴스를 만들지 않는다. */
    private WebGLArraySizes() { }

    /** Folds simple integer operands without accepting floating point conversions.
     * 부동소수점 변환을 허용하지 않고 간단한 정수 피연산자를 계산한다.
     * @param text expression / 식
     * @return constant or null / 상수 또는 null */
    static Integer constant(String text) {
        Matcher limit = LIMIT.matcher(text.trim());
        if (limit.matches()) {
            int a = Integer.parseInt(limit.group(2)), b = Integer.parseInt(limit.group(3));
            return Integer.valueOf("min".equals(limit.group(1)) ? Math.min(a, b) : Math.max(a, b));
        }
        if (!MATH.matcher(text).matches() || text.indexOf("++") >= 0 || text.indexOf("--") >= 0) return null;
        return WebGLCondition.evaluate(text);
    }

    /** Resolves constructor arity and unambiguous length queries before validation.
     * 검증 전에 생성자 원소 수와 이름이 모호하지 않은 길이 질의를 해석한다.
     * @param source shader text / 셰이더 본문
     * @return normalized source or null / 정규화한 소스 또는 null */
    static String resolve(String source) {
        Matcher m = CONSTRUCTOR.matcher(source);
        StringBuffer result = new StringBuffer();
        int scanned = 0;
        // 중첩 생성자의 쉼표는 바로 위의 생성자에서만 센다.
        while (m.find()) {
            int depth = 1, size = 1;
            // 현재 생성자의 깊이에 직접 속하는 인수만 집계한다.
            for (int i = m.end(); i < source.length() && depth > 0; i++) {
                if (++scanned > 262144) return null;
                char c = source.charAt(i);
                if (c == '(') depth++;
                if (c == ')') depth--;
                if (depth == 1 && c == ',' && ++size > WebGLUniforms.MAX_ARRAY) return null;
            }
            if (depth != 0) return null;
            m.appendReplacement(result, "[" + size + "](");
        }
        source = protect(m.appendTail(result).toString());
        if (source.indexOf("length") < 0) return source;
        Map<String, String> sizes = new HashMap<String, String>();
        m = DECLARED.matcher(source);
        // 이름이 중복되면 섀도잉에 의한 잘못된 치환을 피한다.
        while (m.find()) {
            String name = m.group(2);
            sizes.put(name, sizes.containsKey(name) ? null : m.group(1));
        }
        m = LENGTH.matcher(source);
        result.setLength(0);
        // 이미 확정된 배열 선언만 길이로 대체한다.
        while (m.find()) {
            String size = sizes.get(m.group(1));
            if (size != null) m.appendReplacement(result, "[" + size + "]");
        }
        return m.appendTail(result).toString();
    }
}
