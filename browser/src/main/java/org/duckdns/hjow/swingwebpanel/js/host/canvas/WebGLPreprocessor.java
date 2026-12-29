package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Selects WebGL 1 source lines before the bounded shader checks.
 * 제한된 셰이더 검사에 앞서 WebGL 1의 소스 줄을 선택한다. */
final class WebGLPreprocessor {
    /** One identifier or a finite integer literal. / 식별자 하나 또는 제한된 정수 리터럴이다. */
    private static final Pattern TOKEN = Pattern.compile("[a-zA-Z_]\\w{0,255}|0|[1-9][0-9]{0,8}|0[xX][0-9a-fA-F]{1,8}");
    /** Decimal floating literal with a bounded mantissa and exponent.
     * 가수와 지수 길이를 제한한 십진 부동소수점 리터럴이다. */
    private static final Pattern DECIMAL = Pattern.compile(
            "(?:[0-9]{1,20}\\.[0-9]{0,20}|\\.[0-9]{1,20})(?:[eE][+-]?[0-9]{1,3})?|[0-9]{1,20}[eE][+-]?[0-9]{1,3}");
    /** Conditional tests for the available definitions. / 현재 정의를 확인하는 조건식이다. */
    private static final Pattern DEFINED = Pattern.compile("(!?)\\s*defined(?:\\s*\\(\\s*([a-zA-Z_]\\w*)\\s*\\)|\\s+([a-zA-Z_]\\w*))");
    /** Single integer comparison. / 정수 비교 하나다. */
    private static final Pattern COMPARE = Pattern.compile("([a-zA-Z_0-9]+)\\s*(?:(==|!=|>=|<=|<|>)\\s*([a-zA-Z_0-9]+))?");
    /** User macros and built-in constants. / 사용자 매크로와 내장 상수다. */
    private final Map<String, String> values = new HashMap<String, String>();
    /** Single-parameter macros that emit no tokens.
     * 토큰을 내보내지 않는 단일 매개변수 매크로다. */
    private final java.util.Set<String> emptyFunctions = new java.util.HashSet<String>();
    /** Function macro head without a replacement list. / 치환 목록이 없는 함수 매크로 머리다. */
    private static final Pattern EMPTY_FUNCTION = Pattern.compile("([A-Za-z_]\\w{0,255})\\([A-Za-z_]\\w{0,255}\\)");

    /** Driver constants whose values must match the exposed WebGL limits.
     * WebGL에 노출한 상한과 값이 일치해야 하는 드라이버 상수다. */
    private final Map<String, String> limits = new HashMap<String, String>();

    /** Current branch selection. / 현재 분기 선택 상태다. */
    private final boolean[] enabled = new boolean[33];
    /** True if a previous branch matched. / 앞선 분기가 일치한 경우 참이다. */
    private final boolean[] taken = new boolean[33];
    /** Whether an else has already occurred. / else가 이미 나타났는지 표시한다. */
    private final boolean[] terminal = new boolean[33];
    /** Stage-local STDGL output invariance. / 이 단계에만 적용되는 STDGL 출력 불변 지정이다. */
    boolean invariantAll;

    /** Conditional nesting level. / 조건 중첩 깊이다. */
    private int depth;

    /** Initializes macros exposed by this device.
     * 이 장치가 노출하는 매크로를 초기화한다.
     * @param gl device / 장치
     * @param source input text / 입력 원문 */
    WebGLPreprocessor(WebGLContext gl, String source) {
        enabled[0] = true;
        if (source.indexOf("gl_Max") >= 0) {
            String[] names = { "gl_MaxVertexAttribs", "gl_MaxVertexUniformVectors", "gl_MaxVaryingVectors",
                    "gl_MaxVertexTextureImageUnits", "gl_MaxCombinedTextureImageUnits", "gl_MaxTextureImageUnits",
                    "gl_MaxFragmentUniformVectors", "gl_MaxDrawBuffers" };
            int[] keys = { 0x8869, 0x8dfb, 0x8dfc, 0x8b4c, 0x8b4d, 0x8872, 0x8dfd, 0x8824 };
            // 원문에 쓰인 상수만 장치와 대조한다.
            for (int i = 0; i < names.length; i++) {
                if (source.indexOf(names[i]) >= 0) limits.put(names[i], Integer.toString(gl.shaderLimit(keys[i])));
            }
        }
        values.put("GL_ES", "1");
        values.put("__VERSION__", "100");
        if (source.indexOf("GL_FRAGMENT_PRECISION_HIGH") >= 0) {
            int[] precision = { 0x8b30, 0x8df2, 0 };
            if (gl.vertex(102, precision, null) && precision[2] != 0) values.put("GL_FRAGMENT_PRECISION_HIGH", "1");
        }
    }

    /** Substitutes validated single-token object macros in complete identifier tokens.
     * 검증한 단일 토큰 매크로를 완전한 식별자 토큰 단위로 치환한다.
     * @param line source line / 소스 한 줄
     * @param constants active macros / 활성 매크로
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
                output.append(n == null ? word : " " + n + " ");
                if (output.length() > 65523) return null;
            }
            if (i < line.length()) output.append(line.charAt(i));
            start = i + 1;
        }
        return output.toString();
    }

    /** Validates only active input and enforces the token length limit.
     * 활성 입력만 검사하고 토큰 길이를 제한한다.
     * @param line active source / 활성 소스
     * @return true for permitted source characters / 허용 문자이면 참 */
    private static boolean valid(String line) {
        int token = 0;
        // 전처리에서 제외한 줄은 드라이버에 보내지 않는다.
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c < 32 && c != '\t' || c > 126 || c == '\\' || c == '"' || c == '\'' || c == '$' || c == '@' || c == 96) return false;
            token = Character.isLetterOrDigit(c) || c == '_' ? token + 1 : 0;
            if (token > 256) return false;
        }
        return true;
    }

    /** Removes calls whose arguments are discarded without invoking further expansion.
     * 인수를 추가로 전개하지 않고 버리는 호출을 제거한다.
     * @param line expanded object macros / 객체 매크로를 치환한 줄
     * @return filtered text or null for a malformed call / 거른 소스 또는 잘못된 호출이면 null */
    private String discardCalls(String line) {
        if (emptyFunctions.isEmpty()) return line;
        StringBuilder result = new StringBuilder();
        int i = 0;
        // 완전한 토큰만 함수 이름으로 인식한다.
        while (i < line.length()) {
            int begin = i;
            // 하나의 식별자 또는 숫자 끝까지 이동한다.
            while (i < line.length() && (Character.isLetterOrDigit(line.charAt(i)) || line.charAt(i) == '_')) i++;
            if (i == begin) {
                result.append(line.charAt(i++));
                continue;
            }
            String name = line.substring(begin, i);
            if (!emptyFunctions.contains(name)) {
                result.append(name);
                continue;
            }
            int next = i;
            // 이름과 여는 괄호 사이 공백을 건너뛴다.
            while (next < line.length() && line.charAt(next) <= ' ') next++;
            if (next == line.length() || line.charAt(next) != '(') {
                result.append(name);
                continue;
            }
            i = next + 1;
            int level = 1;
            // 단일 인수의 괄호 균형을 확인하고 재귀 치환 없이 한 번에 소비한다.
            while (i < line.length() && level != 0) {
                char c = line.charAt(i++);
                if (c == '(' && ++level > 64) return null;
                if (c == ')') level--;
                if (c == ',' && level == 1 || c == '#') return null;
            }
            if (level != 0) return null;
            result.append(' ');
        }
        return result.toString();
    }

    /** Reads a bounded integer macro or literal. / 제한된 정수 매크로나 리터럴을 읽는다.
     * @param id token / 토큰
     * @return integer value or null / 정수 값 또는 null */
    private Long number(String id) {
        String v = values.get(id);
        if (v == null) v = id;
        if (v.matches("0|[1-9][0-9]{0,8}")) return Long.valueOf(v);
        if (v.matches("0[xX][0-9a-fA-F]{1,8}")) return Long.valueOf(v.substring(2), 16);
        return null;
    }

    /** Checks both kinds of definitions. / 두 종류의 정의를 모두 확인한다.
     * @param name macro name / 매크로 이름
     * @return true if present / 존재하면 참 */
    private boolean defined(String name) { return values.containsKey(name) || emptyFunctions.contains(name); }

    /** Tests a conditional directive without evaluating unrestricted expressions.
     * 임의 식을 실행하지 않고 조건 지시문을 판정한다.
     * @param op directive / 지시문
     * @param text condition / 조건
     * @return result or null for malformed expressions / 판정 결과 또는 잘못된 식이면 null */
    private Boolean condition(String op, String text) {
        if ("ifdef".equals(op) || "ifndef".equals(op)) {
            if (!text.matches("[A-Za-z_]\\w*")) return null;
            return Boolean.valueOf(defined(text) == "ifdef".equals(op));
        }
        // 정수 비교를 감싼 괄호를 제거하고 남은 구분자는 식 검사에 맡긴다.
        for (int i = 0; i < 32 && text.startsWith("(") && text.endsWith(")"); i++) {
            text = text.substring(1, text.length() - 1).trim();
        }
        Matcher m = DEFINED.matcher(text);
        if (m.matches()) return Boolean.valueOf(defined(m.group(2) == null ? m.group(3) : m.group(2)) == m.group(1).isEmpty());
        m = COMPARE.matcher(text);
        if (!m.matches()) return null;
        Long left = number(m.group(1));
        if (left == null) return null;
        String cmp = m.group(2);
        if (cmp == null) return Boolean.valueOf(left.longValue() != 0);
        Long right = number(m.group(3));
        if (right == null) return null;
        int diff = left.compareTo(right);
        return Boolean.valueOf("==".equals(cmp) ? diff == 0 : "!=".equals(cmp) ? diff != 0 : "<=".equals(cmp) ? diff <= 0
                : ">=".equals(cmp) ? diff >= 0 : "<".equals(cmp) ? diff < 0 : diff > 0);
    }

    /** Parses one preprocessor directive. / 전처리 지시문 하나를 해석한다.
     * @param line directive without the hash / 우물 정자를 뺀 지시문
     * @param first whether this is the first line / 첫 줄 여부
     * @return whether the directive is supported / 지원하는 지시문이면 참 */
    private boolean directive(String line, boolean first) {
        if (line.startsWith("if(") || line.startsWith("elif(")) {
            int start = line.indexOf('(');
            line = line.substring(0, start) + " " + line.substring(start);
        }
        String[] parts = line.split("\\s+", 2);
        String op = parts[0], rest = parts.length == 1 ? "" : parts[1];
        if ("ifdef".equals(op) || "ifndef".equals(op) || "if".equals(op)) {
            if (depth == 32) return false;
            Boolean pass = enabled[depth] ? condition(op, rest) : Boolean.FALSE;
            if (pass == null) return false;
            depth++;
            terminal[depth] = false;
            taken[depth] = enabled[depth] = pass.booleanValue();
        } else if ("elif".equals(op) || "else".equals(op)) {
            if (depth == 0 || terminal[depth]) return false;
            terminal[depth] = "else".equals(op);
            if (terminal[depth] && rest.length() != 0) return false;
            boolean possible = enabled[depth - 1] && !taken[depth];
            Boolean pass = !possible || terminal[depth] ? Boolean.valueOf(possible) : condition(op, rest);
            if (pass == null) return false;
            enabled[depth] = pass.booleanValue();
            taken[depth] |= enabled[depth];
        } else if ("endif".equals(op)) {
            if (depth == 0 || rest.length() != 0) return false;
            depth--;
        } else if (enabled[depth]) {
            // 활성 상태의 정의만 저장하고 다른 지시문은 드라이버에 전달하지 않는다.
            if ("version".equals(op)) return first && "100".equals(rest);
            if ("pragma".equals(op) && rest.matches("STDGL\\s+invariant\\s*\\(\\s*all\\s*\\)")) {
                invariantAll = true;
                return true;
            }
            if (op.length() == 0) return true;
            if ("extension".equals(op)) {
                // 지원하지 않는 확장의 필수 요청은 거부하고 선택 요청은 드라이버에 전달하지 않는다.
                String[] setting = rest.split("\\s*:\\s*", -1);
                if (setting.length != 2 || !setting[0].matches("[A-Za-z_]\\w*")) return false;
                return "warn".equals(setting[1]) || "disable".equals(setting[1])
                        || "enable".equals(setting[1]) && !"all".equals(setting[0]);
            }
            if (!"define".equals(op) && !"undef".equals(op)) return false;
            String[] tokens = rest.split("\\s+", 2);
            Matcher function = EMPTY_FUNCTION.matcher(rest);
            boolean empty = "define".equals(op) && function.matches();
            String key = empty ? function.group(1) : tokens[0];
            if (!key.matches("[A-Za-z_]\\w{0,255}") || key.startsWith("GL_") || key.startsWith("webgl_")
                    || key.startsWith("_webgl_") || key.indexOf("__") >= 0) return false;
            if ("undef".equals(op)) {
                emptyFunctions.remove(key);
                values.remove(key);
                return tokens.length == 1;
            }
            String value = tokens.length == 1 ? "" : tokens[1];
            if (values.size() + emptyFunctions.size() >= 131 || values.containsKey(key) || emptyFunctions.contains(key)) return false;
            if (empty) {
                emptyFunctions.add(key);
            } else {
                // 숫자 하나를 감싼 괄호는 첨자나 반복 경계의 상수 판정 전에 제거한다.
                if (value.startsWith("(") && value.endsWith(")")) {
                    String inner = value.substring(1, value.length() - 1).trim();
                    if (DECIMAL.matcher(inner).matches() || number(inner) != null) value = inner;
                }
                if (value.length() != 0 && !TOKEN.matcher(value).matches() && !DECIMAL.matcher(value).matches()) {
                    // 먼저 정의된 객체 매크로만 한 번 치환한다. 생성된 본문도 똑같이 반복·첨자 검사를 거친다.
                    if (value.length() > 1024 || value.indexOf('#') >= 0 || value.indexOf("//") >= 0 || value.indexOf("/*") >= 0) return false;
                    value = expand(value, values);
                    if (value == null || value.length() > 4096) return false;
                } else if (key.equals(value)) return false;
                else if (values.containsKey(value)) value = values.get(value);
                values.put(key, value);
            }
        }
        return true;
    }

    /** Selects lines without exposing directives to the native compiler.
     * 지시문을 네이티브 컴파일러에 노출하지 않고 줄을 선택한다.
     * @param source comment-free input / 주석을 지운 입력
     * @return selected shader or null on failure / 선택한 소스 또는 실패 시 null */
    String process(String source) {
        StringBuilder output = new StringBuilder();
        boolean first = true;
        String[] lines = source.split("\n", -1);
        // 줄 위치를 유지하면서 활성 분기의 식별자만 치환한다.
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) output.append('\n');
            String line = lines[i].trim();
            if (enabled[depth] && !valid(lines[i])) return null;
            if (line.startsWith("#")) {
                if (!directive(line.substring(1).trim(), first)) return null;
            } else if (enabled[depth]) {
                String expanded = expand(lines[i], values);
                if (expanded != null) expanded = discardCalls(expanded);
                if (expanded != null && !limits.isEmpty()) expanded = expand(expanded, limits);
                if (expanded == null) return null;
                output.append(expanded);
            }
            if (line.length() > 0) first = false;
            if (output.length() > 65523) return null;
        }
        return depth == 0 ? output.toString() : null;
    }
}
