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
    /** Function-like macro header with a separate replacement list.
     * 치환 목록과 분리한 함수형 매크로 머리다. */
    private static final Pattern FUNCTION = Pattern.compile("([A-Za-z_]\\w{0,255})\\(([^()]*)\\)(.*)");
    /** Active function definitions. / 현재 활성 함수 정의다. */
    private final Map<String, Macro> functions = new HashMap<String, Macro>();
    /** Remaining expansion budget shared by all calls in one shader. / 셰이더 전체 호출이 공유하는 남은 전개 한도다. */
    private int remaining = 262144;

    /** Stores unexpanded parameter names and replacement tokens.
     * 전개 전 매개변수 이름과 치환 토큰을 보관한다. */
    private static final class Macro {
        /** Positional parameters. / 순서가 있는 매개변수다. */
        final String[] parameters;
        /** Unexpanded body. / 전개 전 본문이다. */
        final String body;

        /** Captures a validated definition. / 확인한 정의를 보관한다.
         * @param parameters arguments / 인수
         * @param body replacement / 치환 본문 */
        Macro(String[] parameters, String body) {
            this.parameters = parameters;
            this.body = body;
        }
    }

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

    /** Expands calls in complete tokens, keeping nested argument separators intact.
     * 토큰 단위로 호출을 전개하고 중첩 인수 구분자를 보존한다.
     * @param line source after object substitution / 객체 치환 뒤 소스
     * @return text or null on invalid calls or excessive expansion / 전개한 소스 또는 잘못된 호출이나 한도 초과 시 null */
    private String calls(String line) {
        if (functions.isEmpty()) return line;
        // 치환 결과의 호출을 다음 단계에서 처리해 재귀와 증폭의 깊이를 제한한다.
        for (int pass = 0; pass <= 32; pass++) {
            StringBuilder result = new StringBuilder();
            int i = 0, start = 0;
            boolean changed = false;
            // 이름만 등장한 함수는 건드리지 않고 완성된 호출만 치환한다.
            while (i < line.length()) {
                int begin = i;
                // 수치 리터럴 내부의 이름은 별도 토큰으로 분리하지 않는다.
                while (i < line.length() && (Character.isLetterOrDigit(line.charAt(i)) || line.charAt(i) == '_')) i++;
                if (i == begin) {
                    i++;
                    continue;
                }
                Macro macro = functions.get(line.substring(begin, i));
                if (macro == null) continue;
                int next = i;
                // 함수 이름과 여는 괄호 사이의 공백과 개행을 소비한다.
                while (next < line.length() && line.charAt(next) <= ' ') next++;
                if (next == line.length() || line.charAt(next) != '(') continue;
                if (pass == 32) return null;
                int arg = next + 1, level = 1, count = 0;
                Map<String, String> arguments = new HashMap<String, String>();
                i = arg;
                // 호출의 맨 바깥 쉼표만 인수 경계로 사용한다.
                while (i < line.length() && level != 0) {
                    char c = line.charAt(i++);
                    if (c == '(' && ++level > 64 || c == '#') return null;
                    if (c == ')') level--;
                    if (level == 0 || level == 1 && c == ',') {
                        String value = line.substring(arg, i - 1).trim();
                        if (level == 0 && value.length() == 0 && macro.parameters.length == 0) break;
                        if (count >= macro.parameters.length) return null;
                        arguments.put(macro.parameters[count++], value);
                        arg = i;
                    }
                }
                if (level != 0 || count != macro.parameters.length) return null;
                String replacement = expand(macro.body, arguments);
                if (replacement == null) return null;
                remaining -= 1 + replacement.length() + i - begin;
                if (remaining < 0) return null;
                result.append(line, start, begin).append(' ').append(replacement).append(' ');
                if (result.length() > 65523) return null;
                start = i;
                changed = true;
            }
            if (!changed) return line;
            result.append(line, start, line.length());
            if (result.length() > 65523) return null;
            line = expand(result.toString(), values);
            if (line == null) return null;
        }
        return null;
    }

    /** Processes consecutive active lines before a directive changes macro definitions.
     * 지시문이 매크로 정의를 바꾸기 전에 연속된 활성 줄을 처리한다.
     * @param pending active lines / 활성 줄
     * @param output processed lines / 처리한 줄
     * @return true if expansion stayed within bounds / 한도 안에서 전개하면 참 */
    private boolean flush(StringBuilder pending, StringBuilder output) {
        if (pending.length() == 0) return true;
        String expanded = expand(pending.toString(), values);
        pending.setLength(0);
        if (expanded != null) expanded = calls(expanded);
        if (expanded != null && !limits.isEmpty()) expanded = expand(expanded, limits);
        if (expanded == null || expanded.length() + output.length() > 65523) return false;
        output.append(expanded);
        return true;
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
    private boolean defined(String name) { return values.containsKey(name) || functions.containsKey(name); }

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
            Matcher function = FUNCTION.matcher(rest);
            boolean callable = "define".equals(op) && function.matches();
            String key = callable ? function.group(1) : tokens[0];
            if (!key.matches("[A-Za-z_]\\w{0,255}") || key.startsWith("GL_") || key.startsWith("webgl_")
                    || key.startsWith("_webgl_") || key.indexOf("__") >= 0) return false;
            if ("undef".equals(op)) {
                functions.remove(key);
                values.remove(key);
                return tokens.length == 1;
            }
            String value = tokens.length == 1 ? "" : tokens[1];
            if (values.size() + functions.size() >= 131 || defined(key)) return false;
            if (callable) {
                String args = function.group(2).trim(), body = function.group(3).trim();
                if (args.length() > 4096 || body.length() > 4096 || body.indexOf('#') >= 0) return false;
                String[] names = args.length() == 0 ? new String[0] : args.split("\\s*,\\s*", -1);
                if (names.length > 32) return false;
                java.util.Set<String> seen = new java.util.HashSet<String>();
                // 매개변수는 한 정의 안에서만 유효하고 같은 이름은 한 번만 사용한다.
                for (String name : names) {
                    if (!name.matches("[A-Za-z_]\\w{0,255}") || !seen.add(name)) return false;
                }
                functions.put(key, new Macro(names, body));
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
        StringBuilder pending = new StringBuilder();
        boolean first = true;
        String[] lines = source.split("\n", -1);
        // 줄 위치를 유지하면서 활성 분기의 식별자만 치환한다.
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) pending.append('\n');
            String line = lines[i].trim();
            if (enabled[depth] && !valid(lines[i])) return null;
            if (line.startsWith("#")) {
                if (!flush(pending, output) || !directive(line.substring(1).trim(), first)) return null;
            } else if (enabled[depth]) {
                pending.append(lines[i]);
            }
            if (line.length() > 0) first = false;
            if (pending.length() + output.length() > 65523) return null;
        }
        return depth == 0 && flush(pending, output) ? output.toString() : null;
    }
}
