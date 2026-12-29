package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Initializes private WebGL variables before exposing the shader to the device.
 * 장치에 셰이더를 넘기기 전에 WebGL 전용 변수를 초기화한다. */
final class WebGLDeclarations {
    /** Scalar, vector and matrix types. / 스칼라, 벡터 및 행렬 형식이다. */
    private static final Pattern BASIC = Pattern.compile("int|float|bool|[ib]?vec[234]|mat[234]");
    /** ES 3.00 also reserves these numeric types. / ES 3.00에서 추가된 수치 형식을 포함한다. */
    private static final Pattern EXTENDED = Pattern.compile("u?int|float|bool|[iub]?vec[234]|mat[234](?:x[234])?");
    /** Declaration prefix excluding interface variables. / 인터페이스 변수를 제외한 선언 접두부다. */
    private static final Pattern TYPE = Pattern.compile("(?:(?:lowp|mediump|highp)\\s+)?([A-Za-z_]\\w*)\\s+");
    /** Sized arrays declared on a type in ES 3.00. / ES 3.00에서 형식에 크기를 붙인 배열이다. */
    private static final Pattern ARRAY_TYPE = Pattern.compile("(?:(?:lowp|mediump|highp)\\s+)?([A-Za-z_]\\w*)\\s*"
            + "\\[\\s*([0-9]{1,3})\\s*\\]\\s*(?=[A-Za-z_])");
    /** Variable with optional constant size. / 상수 길이를 선택적으로 갖는 변수다. */
    private static final Pattern VARIABLE = Pattern.compile("([A-Za-z_]\\w*)(?:\\s*\\[\\s*([0-9]{1,3})\\s*\\])?");
    /** Struct introduction. / 구조체 도입부다. */
    private static final Pattern STRUCT = Pattern.compile("(?:(uniform|varying|attribute|const)\\s+)?struct(?:\\s+([a-zA-Z_]\\w*))?");
    /** Uniform interface block including optional layout qualifiers.
     * 선택적 배치 한정자를 포함한 uniform 인터페이스 블록이다. */
    private static final Pattern BLOCK = Pattern.compile("\\buniform\\s+[A-Za-z_]\\w*\\s*$");
    /** Block instance identifier followed by an optional array length.
     * 블록 인스턴스 이름과 선택적인 배열 길이다. */
    private static final Pattern INSTANCE = Pattern.compile("\\s*([A-Za-z_]\\w*)\\s*(\\[[^;{}]+\\])?\\s*;");
    /** Disallowed implementation-dependent layouts. / 구현 의존적이므로 금지된 배치다. */
    private static final Pattern NONPORTABLE = Pattern.compile("\\blayout\\s*\\([^()]*\\b(?:shared|packed)\\b");

    /** Boolean record whose trailing scalar can skew a nested array on Radeon.
     * Radeon에서 마지막 스칼라가 중첩 배열의 배치를 어긋나게 하는 부울 구조체다. */
    private static final Pattern BOOLEAN_RECORD = Pattern.compile("\\bstruct\\s+([A-Za-z_]\\w*)\\s*\\{\\s*"
            + "bvec4\\s+\\w+\\s*;\\s*bool\\s+\\w+\\s*;\\s*(?=\\}\\s*;)");
    /** Uniform block declaration independent of instance name. / 인스턴스 이름과 무관한 uniform 블록 선언이다. */
    private static final Pattern UNIFORM_BLOCK = Pattern.compile("\\buniform\\s+\\w+\\s*\\{");

    /** Pads a private driver declaration for arrays of boolean records on Radeon.
     * Radeon에서 부울 구조체 배열에만 드라이버용 필드를 덧붙인다.
     * @param source validated driver text / 검사한 드라이버 소스
     * @return source preserving public field names / 공개 필드 이름을 보존한 소스 */
    static String alignBooleanArrays(String source) {
        // 블록의 표준 바이트 배치와 생성자의 매개변수 개수는 변경하지 않는다.
        if (source.indexOf("bvec4") < 0 || source.indexOf("uniform") < 0 || UNIFORM_BLOCK.matcher(source).find()) return source;
        Matcher records = BOOLEAN_RECORD.matcher(source);
        StringBuilder out = new StringBuilder();
        int start = 0, count = 0;
        // 반복 스캔의 상한을 두고 명시적으로 배열 필드에만 쓰인 형식인지 판별한다.
        while (records.find()) {
            if (++count > 32) return source;
            String type = records.group(1);
            Matcher uses = Pattern.compile("\\b" + type + "\\b").matcher(source);
            Matcher array = Pattern.compile("\\s+\\w+\\s*\\[\\s*\\d+\\s*\\]\\s*;").matcher(source);
            Matcher structure = Pattern.compile("\\bstruct\\s+\\w+\\s*\\{[^{}]*\\}").matcher(source);
            boolean found = false, safe = true;
            int from = 0, to = 0;
            // 다른 선언, 인자, 생성자 또는 별칭도 만나면 원래 형식을 유지한다.
            while (uses.find()) {
                if (uses.start() == records.start(1)) continue;
                // 구조체 범위와 형식 사용 지점을 소스 순서로 함께 진행한다.
                while (to <= uses.start() && structure.find()) {
                    from = structure.start();
                    to = structure.end();
                }
                if (uses.start() < from || uses.start() >= to || !array.region(uses.end(), to).lookingAt()) {
                    safe = false;
                    break;
                }
                found = true;
            }
            if (!found || !safe) continue;
            out.append(source, start, records.end()).append("highp vec4 webgl_padding;");
            start = records.end();
        }
        return start == 0 ? source : out.append(source, start, source.length()).toString();
    }

    /** Block expressions must select a field instead of evaluating a whole block.
     * 블록 전체를 값으로 쓰지 않고 멤버를 선택하는지 확인한다.
     * @param source shader text / 셰이더 소스
     * @param from first token after closing brace / 닫는 중괄호 뒤의 시작 위치
     * @return true if every reference selects a field / 모든 참조가 필드를 선택하면 참 */
    private static boolean fields(String source, int from) {
        Matcher instance = INSTANCE.matcher(source).region(from, source.length());
        if (!instance.lookingAt()) return true;
        String name = instance.group(1);
        boolean array = instance.group(2) != null;
        Matcher words = WORD.matcher(source).region(instance.end(), source.length());
        // 장치가 사용하지 않는 식을 버리기 전에 인스턴스 참조의 모양을 검사한다.
        while (words.find()) {
            if (!words.group().equals(name)) continue;
            int pos = words.end();
            while (pos < source.length() && source.charAt(pos) <= ' ') pos++; // 뒤 공백을 건너뛴다.
            if (array) {
                if (pos == source.length() || source.charAt(pos) != '[') return false;
                pos = source.indexOf(']', pos) + 1;
                if (pos == 0) return false;
                while (pos < source.length() && source.charAt(pos) <= ' ') pos++; // 점 앞 공백을 건너뛴다.
            }
            if (pos == source.length() || source.charAt(pos) != '.') return false;
        }
        return true;
    }

    /** Identifier tokens. / 식별자 토큰이다. */
    private static final Pattern WORD = Pattern.compile("\\b[a-zA-Z_]\\w*");
    /** Side effects disallowed in global initialization. / 전역 초기화에서 금지하는 부수 효과다. */
    private static final Pattern WRITE = Pattern.compile("\\+\\+|--|(?<![<>=!])=(?!=)");
    /** Numeric built-ins usable in global initializers. / 전역 초기화에서 사용하는 수치 내장 함수다. */
    private static final Pattern MATH = Pattern.compile("sin|cos|tan|asin|acos|atan|radians|degrees|pow|exp2?|log2?|sqrt|inversesqrt"
            + "|abs|sign|floor|ceil|fract|mod|min|max|clamp|mix|step|smoothstep|length|distance|dot|cross|normalize|faceforward"
            + "|reflect|refract|matrixCompMult|lessThan|lessThanEqual|greaterThan|greaterThanEqual|equal|notEqual|any|all|not");
    /** Main entry point. / 진입 함수다. */
    private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*(?:void\\s*)?\\)");
    /** Primitive fields of structs already declared. / 앞서 선언한 구조체의 기본 형식 필드다. */
    private final Map<String, String> structs = new HashMap<String, String>();
    /** Longest chain of named structure types. / 이름 있는 구조체 형식의 최장 중첩 단계다. */
    private final Map<String, Integer> nesting = new HashMap<String, Integer>();
    /** Parameter names visible in the outer block of a function.
     * 함수의 가장 바깥 블록에서 보이는 매개변수 이름이다. */
    private final Set<String> parameters = new HashSet<String>();
    /** Parameter identifier, skipping an optional fixed dimension.
     * 선택적인 고정 차원을 제외한 매개변수 식별자다. */
    private static final Pattern PARAMETER = Pattern.compile("\\s+([A-Za-z_]\\w*)\\s*(?:\\[\\s*[0-9]+\\s*\\])?$");
    /** Unary operations on a complete structure are not valid.
     * 구조체 전체에는 단항 연산을 허용하지 않는다. */
    private static final Pattern UNARY = Pattern.compile("[-+!~]{1,2}\\s*[A-Za-z_]\\w*");
    /** Names available at this point in global initialization. / 전역 초기화의 현재 위치에서 사용할 수 있는 이름이다. */
    private final Set<String> available = new HashSet<String>();
    /** Ordered statements for the start of main. / main 시작 부분에 넣을 순서 있는 문장이다. */
    private final StringBuilder start = new StringBuilder();
    /** Output shader. / 출력 셰이더다. */
    private final StringBuilder out = new StringBuilder();
    /** Remaining allowance for generated field assignments. / 생성할 필드 대입문의 남은 한도다. */
    private int allowance = 2048;

    /** Creates one stage-local pass. / 셰이더 단계 하나의 처리기를 만든다. */
    private WebGLDeclarations(boolean es300) { basic = es300 ? EXTENDED : BASIC; }

    /** Types in this source version. / 현재 소스 버전에서 사용할 형식이다. */
    private final Pattern basic;

    /** Registers the depth of a structure before a uniform can use it.
     * uniform에서 쓰기 전에 구조체의 중첩 깊이를 등록한다.
     * @param type declared name, possibly empty / 선언한 이름 또는 빈 문자열
     * @param body field declarations / 필드 선언
     * @return true for at most four levels / 네 단계까지이면 참 */
    private boolean register(String type, String body) {
        int depth = 1;
        // 필드의 자료형만 참조하고 변수 이름이 겹치는 경우는 무시한다.
        for (String field : body.split(";")) {
            Matcher spec = TYPE.matcher(field.trim());
            if (!spec.lookingAt()) continue;
            Integer child = nesting.get(spec.group(1));
            if (child != null) depth = Math.max(depth, child.intValue() + 1);
        }
        if (depth > 4) return false;
        if (type.length() != 0) nesting.put(type, Integer.valueOf(depth));
        structs.put(type, body);
        return true;
    }

    /** Collects parameter names for a single function body.
     * 한 함수 본문의 매개변수 이름을 수집한다.
     * @param header text before its opening brace / 여는 중괄호 앞의 텍스트 */
    private void function(String header) {
        parameters.clear();
        int open = header.indexOf('('), close = header.lastIndexOf(')');
        if (open < 0 || close <= open) return;
        // 하위 블록은 같은 이름을 새로 선언할 수 있다.
        for (String arg : header.substring(open + 1, close).split(",")) {
            Matcher name = PARAMETER.matcher(arg.trim());
            if (name.find()) parameters.add(name.group(1));
        }
    }

    /** Checks the references of a global initializer.
     * 전역 초기화 식의 참조를 확인한다.
     * @param expr initializer / 초기화 식
     * @return true if safe to relocate / 위치를 옮겨도 되면 참 */
    private boolean movable(String expr) {
        if (WRITE.matcher(expr).find()) return false;
        Matcher m = WORD.matcher(expr);
        // 진입 함수에서 새로 보이는 이름에 의존하지 않도록 앞에서 선언된 값만 옮긴다.
        while (m.find()) {
            String name = m.group();
            if (m.start() > 0 && expr.charAt(m.start() - 1) == '.') continue;
            int i = m.end();
            // 호출인지 값 참조인지 확인한다.
            while (i < expr.length() && expr.charAt(i) <= ' ') i++;
            if (i < expr.length() && expr.charAt(i) == '(') {
                if (!basic.matcher(name).matches() && !MATH.matcher(name).matches() && !structs.containsKey(name)) return false;
            } else if (!"true".equals(name) && !"false".equals(name) && !available.contains(name)) return false;
        }
        return true;
    }

    /** Emits initialization for a private scalar, array or struct.
     * 전용 스칼라, 배열 또는 구조체의 초기화문을 출력한다.
     * @param target destination / 대상
     * @param type declared type / 선언 형식
     * @param name variable expression / 변수 식
     * @param count array length or zero / 배열 길이 또는 0
     * @param depth nesting depth / 중첩 깊이
     * @return true if within budget / 한도 이내이면 참 */
    private boolean zero(StringBuilder target, String type, String name, int count, int depth) {
        if (depth > 4 || --allowance < 0 || target.length() > 65523) return false;
        if (count > 0) {
            // 배열은 GLSL ES 1.00 생성자를 사용할 수 없어 원소마다 초기화한다.
            for (int i = 0; i < count; i++) {
                if (!zero(target, type, name + "[" + i + "]", 0, depth)) return false;
            }
        } else if (basic.matcher(type).matches()) {
            target.append(name).append('=').append(type).append("(0);");
        } else {
            String fields = structs.get(type);
            if (fields == null) return false;
            // 구조체의 각 필드를 선언 순서대로 초기화한다.
            for (String field : fields.split(";")) {
                if (field.trim().length() == 0) continue;
                Matcher spec = TYPE.matcher(field.trim());
                if (!spec.lookingAt()) return false;
                for (String item : field.trim().substring(spec.end()).split(",")) {
                    // 한 줄에서 함께 선언된 필드도 모두 포함한다.
                    Matcher var = VARIABLE.matcher(item.trim());
                    if (!var.matches() || !zero(target, spec.group(1), name + "." + var.group(1),
                            var.group(2) == null ? 0 : Integer.parseInt(var.group(2)), depth + 1)) return false;
                }
            }
        }
        return target.length() <= 65523;
    }

    /** Splits a private declaration without splitting constructor arguments.
     * 생성자 인수를 분리하지 않고 전용 변수 선언을 나눈다.
     * @param statement original declaration / 원래 선언
     * @param block scope depth / 블록 깊이
     * @param inline named or anonymous inline struct, if present / 인라인 구조체가 있다면 그 이름
     * @return true on success / 성공하면 참 */
    private boolean statement(String statement, int block, String inline) {
        boolean global = block == 0;
        String content = statement.trim();
        // 구조체 뒤의 첫 선언이 비어 있으면 다음 변수부터 초기화한다.
        if (inline != null && content.startsWith(",") && content.length() > 1) content = content.substring(1).trim();
        if (inline == null && global && (content.startsWith("uniform ") || content.startsWith("const "))) {
            Matcher spec = TYPE.matcher(content.substring(content.indexOf(' ') + 1).trim());
            if (spec.lookingAt()) {
                Matcher word = WORD.matcher(content.substring(content.indexOf(' ') + 1).trim());
                if (word.find(spec.end())) available.add(word.group());
            }
        }
        Matcher spec = TYPE.matcher(content);
        int declaredLength = 0;
        if (inline == null && basic == EXTENDED) {
            Matcher array = ARRAY_TYPE.matcher(content);
            if (array.lookingAt()) {
                spec = array;
                declaredLength = Integer.parseInt(array.group(2));
            }
        }
        if (inline == null && (!spec.lookingAt() || !basic.matcher(spec.group(1)).matches() && !structs.containsKey(spec.group(1)))) {
            out.append(statement).append(';');
            return true;
        }
        if (content.length() == 0) {
            out.append(statement).append(';');
            return true;
        }
        String type = inline == null ? spec.group(1) : inline;
        String prefix = inline == null ? content.substring(0, spec.end()) : " ";
        int from = inline == null ? spec.end() : 0;
        int level = 0;
        // 함수 원형은 형식 선언과 구분해 원문으로 유지한다.
        if (inline == null && content.substring(from).matches("(?s)[A-Za-z_]\\w*\\s*\\(.*")) {
            out.append(statement).append(';');
            return true;
        }
        for (int i = from; i <= content.length(); i++) {
            // 최상위 쉼표에서만 선언을 끊고 앞 변수를 초기화한 뒤 다음 식을 평가한다.
            char ch = i == content.length() ? ',' : content.charAt(i);
            if (ch == '(') level++;
            if (ch == ')') level--;
            if (ch != ',' || level != 0) continue;
            String item = content.substring(from, i).trim();
            int assign = item.indexOf('=');
            String key = assign < 0 ? item : item.substring(0, assign).trim();
            Matcher var = VARIABLE.matcher(key);
            if (!var.matches() || inline != null && i < content.length()) return false;
            String name = var.group(1);
            if (block == 1 && parameters.contains(name)) return false;
            if (assign >= 0 && structs.containsKey(type) && UNARY.matcher(item.substring(assign + 1).trim()).matches()) return false;
            out.append(prefix);
            if (assign < 0) {
                out.append(key).append(';');
                if (declaredLength != 0 && var.group(2) != null) return false;
                int length = var.group(2) == null ? declaredLength : Integer.parseInt(var.group(2));
                if (!zero(global ? start : out, type, name, length, 0)) return false;
            } else if (global && movable(item.substring(assign + 1))) {
                // 전역 변수의 런타임 초기화는 모든 지역 변수보다 먼저 실행한다.
                out.append(key).append(';');
                start.append(item).append(';');
            } else {
                out.append(item).append(';');
            }
            if (global) available.add(name);
            from = i + 1;
        }
        return level == 0;
    }

    /** Rewrites private declarations in a prevalidated shader.
     * 구분자를 검증한 셰이더의 전용 변수 선언을 변환한다.
     * @param source bounded source / 제한된 소스
     * @param es300 true for version 300 es / 버전 300 es이면 참
     * @return transformed shader, or null for unsupported declarations / 변환한 소스 또는 미지원 선언이면 null */
    static String initialize(String source, boolean es300) {
        if (es300 && NONPORTABLE.matcher(source).find()) return null;
        WebGLDeclarations pass = new WebGLDeclarations(es300);
        int blocks = 0;
        int from = 0, level = 0, parens = 0, entry = -1;
        String inline = null;
        // 괄호 안의 for 헤더와 함수 인수를 일반 선언으로 오인하지 않는다.
        for (int i = 0; i < source.length(); i++) {
            char ch = source.charAt(i);
            if (ch == '(') parens++;
            if (ch == ')') parens--;
            if (parens > 0 && ch == '{') return null;
            if (parens != 0 || ch != '{' && ch != '}' && ch != ';') continue;
            String before = source.substring(from, i);
            if (ch == ';') {
                if (!pass.statement(before, level, inline)) return null;
                inline = null;
            } else {
                Matcher struct = STRUCT.matcher(before.trim());
                if (es300 && ch == '{' && level == 0 && BLOCK.matcher(before).find()) {
                    if (++blocks > 256) return null;
                    // 블록 멤버는 저장소에서 읽으므로 필드 사이에 초기화 문장을 삽입하지 않는다.
                    int close = source.indexOf('}', i + 1);
                    if (close < 0 || source.substring(i, close).indexOf('{', 1) >= 0) return null;
                    if (!fields(source, close + 1)) return null;
                    // 전역 기본값만 지정하면 일부 장치가 명시한 블록의 멤버 오프셋만 계산한다.
                    if (before.indexOf("std140") < 0) pass.out.append("layout(std140) ");
                    pass.out.append(source.substring(from, close + 1));
                    i = close;
                } else if (ch == '{' && struct.matches()) {
                    int close = source.indexOf('}', i + 1);
                    if (close < 0 || source.substring(i, close).indexOf('{', 1) >= 0) return null;
                    String type = struct.group(2) == null ? "" : struct.group(2);
                    if (!pass.register(type, source.substring(i + 1, close))) return null;
                    // 인터페이스 변수는 호스트가 채우므로 필드 대입을 생성하지 않는다.
                    inline = struct.group(1) == null ? type : null;
                    pass.out.append(source.substring(from, close + 1));
                    i = close;
                } else {
                    pass.out.append(before).append(ch);
                    if (ch == '{' && level == 0) {
                        pass.function(before);
                        if (MAIN.matcher(before.trim()).matches()) entry = pass.out.length();
                    }
                    level += ch == '{' ? 1 : -1;
                }
            }
            from = i + 1;
            if (pass.out.length() + pass.start.length() > 65523) return null;
        }
        pass.out.append(source.substring(from));
        if (entry >= 0 && pass.start.length() != 0) {
            // main 뒤에 전역 변수가 선언되어도 이름을 찾을 수 있게 정의는 파일 끝에 둔다.
            pass.out.insert(entry, "webgl_initialize();");
            pass.out.insert(0, "void webgl_initialize();");
            pass.out.append("\nvoid webgl_initialize(){").append(pass.start).append('}');
        }
        return pass.out.length() > 65523 ? null : pass.out.toString();
    }
}
