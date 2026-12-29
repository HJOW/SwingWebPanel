package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Selects WebGL 1 source lines before the bounded shader checks.
 * 제한된 셰이더 검사에 앞서 WebGL 1의 소스 줄을 선택한다. */
final class WebGLPreprocessor {
    /** Definedness queries whose operands must not be expanded. / 피연산자를 치환하지 않는 정의 여부 검사다. */
    private static final Pattern DEFINED = Pattern.compile("\\bdefined(?:\\s*\\(\\s*([a-zA-Z_]\\w*)\\s*\\)|\\s+([a-zA-Z_]\\w*))");
    /** User macros and built-in constants. / 사용자 매크로와 내장 상수다. */
    private final Map<String, String> values = new HashMap<String, String>();
    /** Replacement lists before expansion, for checking repeated definitions.
     * 재정의 일치 여부를 확인할 치환 전 목록이다. */
    private final Map<String, String> definitions = new HashMap<String, String>();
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

    /** Built-in tokens tied to a source position. / 소스 위치에 대응하는 내장 토큰이다. */
    private static final Pattern POSITION = Pattern.compile("\\b__(LINE|FILE)__\\b");
    /** Logical source line after #line adjustment. / #line으로 보정한 소스 줄이다. */
    private int lineNumber = 1;
    /** Current source index. / 현재 소스 번호다. */
    private int fileNumber;
    /** Logical position of the pending source block. / 대기 중인 소스 블록의 논리 시작 위치다. */
    private int baseLine = 1;
    /** Current branch selection. / 현재 분기 선택 상태다. */
    private final boolean[] enabled = new boolean[33];
    /** True if a previous branch matched. / 앞선 분기가 일치한 경우 참이다. */
    private final boolean[] taken = new boolean[33];
    /** Whether an else has already occurred. / else가 이미 나타났는지 표시한다. */
    private final boolean[] terminal = new boolean[33];
    /** Stage-local STDGL output invariance. / 이 단계에만 적용되는 STDGL 출력 불변 지정이다. */
    boolean invariantAll;
    /** True when the owner accepts GLSL ES 3.00. / GLSL ES 3.00을 허용하는지 나타낸다. */
    private final boolean allow300;
    /** Source selected GLSL ES 3.00 on the first line. / 첫 줄에서 GLSL ES 3.00을 선택했는지 나타낸다. */
    boolean es300;
    /** True after expansion emitted non-directive tokens. / 지시문 이외의 토큰이 출력되었는지 나타낸다. */
    private boolean bodyStarted;

    /** Conditional nesting level. / 조건 중첩 깊이다. */
    private int depth;

    /** Initializes macros exposed by this device.
     * 이 장치가 노출하는 매크로를 초기화한다.
     * @param gl device / 장치
     * @param source input text / 입력 원문 */
    WebGLPreprocessor(WebGLContext gl, String source) {
        enabled[0] = true;
        allow300 = gl.second;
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
    private boolean valid(String line) {
        int token = 0;
        // 전처리에서 제외한 줄은 드라이버에 보내지 않는다.
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c < 32 && c != '\t' || c > 126 || c == '\\' && !es300 || c == '"' || c == '\'' || c == '$' || c == '@' || c == 96) return false;
            token = Character.isLetterOrDigit(c) || c == '_' ? token + 1 : 0;
            if (token > (allow300 ? 1024 : 256)) return false;
        }
        return true;
    }

    /** Expands calls in complete tokens, keeping nested argument separators intact.
     * 토큰 단위로 호출을 전개하고 중첩 인수 구분자를 보존한다.
     * @param line source after object substitution / 객체 치환 뒤 소스
     * @return text or null on invalid calls or excessive expansion / 전개한 소스 또는 잘못된 호출이나 한도 초과 시 null */
    private String calls(String line) {
        if (functions.isEmpty() && definitions.isEmpty()) return expand(line, values);
        // 치환 결과의 호출을 다음 단계에서 처리해 재귀와 증폭의 깊이를 제한한다.
        for (int pass = 0; pass <= 32; pass++) {
            String expanded = expand(line, values);
            if (expanded == null) return null;
            boolean replaced = !line.equals(expanded);
            line = expanded;
            if (replaced && (remaining -= line.length()) < 0) return null;
            if (functions.isEmpty()) {
                if (!replaced) return line;
                continue;
            }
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
                result.append(line, start, begin);
                // 여러 줄에 걸친 매크로의 치환 본문은 닫는 괄호 위치에 놓는다.
                for (int k = begin; k < i; k++) {
                    if (line.charAt(k) == '\n') result.append('\n');
                }
                result.append(' ').append(replacement).append(' ');
                if (result.length() > 65523) return null;
                start = i;
                changed = true;
            }
            if (!changed) {
                if (!replaced) return line;
                continue;
            }
            result.append(line, start, line.length());
            if (result.length() > 65523) return null;
            line = result.toString();
        }
        return null;
    }

    /** Expands source coordinates at the point of use.
     * 사용 위치에서 소스 좌표를 전개한다.
     * @param text source fragment / 소스 조각
     * @param line first logical line / 첫 논리 줄
     * @return substituted source / 치환한 소스 */
    private String positions(String text, int line) {
        if (text == null || text.indexOf("__") < 0) return text;
        Matcher m = POSITION.matcher(text);
        StringBuffer out = new StringBuffer();
        int cursor = 0;
        // 매크로 인수의 직접 참조는 치환 전에, 치환 본문은 호출이 닫힌 뒤에 위치를 판정한다.
        while (m.find()) {
            // 이미 센 부분은 다시 읽지 않는다.
            while (cursor < m.start()) {
                if (text.charAt(cursor++) == '\n') line++;
            }
            m.appendReplacement(out, " " + ("LINE".equals(m.group(1)) ? line : fileNumber) + " ");
        }
        return m.appendTail(out).toString();
    }

    /** Processes consecutive active lines before a directive changes macro definitions.
     * 지시문이 매크로 정의를 바꾸기 전에 연속된 활성 줄을 처리한다.
     * @param pending active lines / 활성 줄
     * @param output processed lines / 처리한 줄
     * @return true if expansion stayed within bounds / 한도 안에서 전개하면 참 */
    private boolean flush(StringBuilder pending, StringBuilder output) {
        if (pending.length() == 0) return true;
        String expanded = positions(calls(pending.toString()), baseLine);
        pending.setLength(0);
        if (expanded != null && !limits.isEmpty()) expanded = expand(expanded, limits);
        if (expanded == null || expanded.length() + output.length() > 65523) return false;
        // 사용하지 않은 매크로 안에만 역슬래시가 남을 수 있다.
        if (expanded.indexOf('\\') >= 0) return false;
        if (expanded.trim().length() != 0) bodyStarted = true;
        output.append(expanded);
        return true;
    }

    /** Checks both kinds of definitions. / 두 종류의 정의를 모두 확인한다.
     * @param name macro name / 매크로 이름
     * @return true if present / 존재하면 참 */
    private boolean defined(String name) {
        return values.containsKey(name) || functions.containsKey(name) || "__LINE__".equals(name) || "__FILE__".equals(name);
    }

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
        Matcher m = DEFINED.matcher(text);
        StringBuffer prepared = new StringBuffer();
        // defined의 피연산자는 매크로를 풀기 전에 현재 이름 표에서 조회한다.
        while (m.find()) {
            String name = m.group(1) == null ? m.group(2) : m.group(1);
            m.appendReplacement(prepared, defined(name) ? " 1 " : " 0 ");
        }
        Integer result = WebGLCondition.evaluate(positions(calls(m.appendTail(prepared).toString()), lineNumber));
        return result == null ? null : Boolean.valueOf(result.intValue() != 0);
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
            if ("version".equals(op)) {
                if (!first) return false;
                if ("100".equals(rest)) return true;
                // ES 3.00은 첫 물리 줄의 명시적 버전과 es 프로파일을 요구한다.
                if (!allow300 || lineNumber != 1 || !rest.matches("300\\s+es")) return false;
                es300 = true;
                // ES 3에는 이 이름이 없으며 단계별 입력과 출력 한도로 나뉜다.
                limits.remove("gl_MaxVaryingVectors");
                values.put("__VERSION__", "300");
                return true;
            }
            if ("pragma".equals(op) && rest.matches("STDGL\\s+invariant\\s*\\(\\s*all\\s*\\)")) {
                invariantAll = true;
                return true;
            }
            // 구현이 모르는 pragma는 무시하며 원문 지시문은 장치로 넘기지 않는다.
            if ("pragma".equals(op) || op.length() == 0) return true;
            if ("line".equals(op)) {
                int[] location = WebGLCondition.location(positions(calls(rest), lineNumber), fileNumber);
                if (location == null) return false;
                lineNumber = location[0] - 1;
                fileNumber = location[1];
                return true;
            }
            if ("extension".equals(op)) {
                if (es300 && bodyStarted) return false;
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
                    || key.startsWith("_webgl_") || "defined".equals(key) || "__VERSION__".equals(key)
                    || "__LINE__".equals(key) || "__FILE__".equals(key)) return false;
            if ("undef".equals(op)) {
                definitions.remove(key);
                functions.remove(key);
                values.remove(key);
                return tokens.length == 1;
            }
            String value = tokens.length == 1 ? "" : tokens[1];
            if (!defined(key) && values.size() + functions.size() >= 131) return false;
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
                // 재정의는 매개변수 이름과 본문 토큰 사이의 공백 유무가 같아야 한다.
                String sign = java.util.Arrays.toString(names) + body.replaceAll("\\s+", " ");
                if (defined(key)) return functions.containsKey(key) && sign.equals(definitions.get(key));
                definitions.put(key, sign);
                functions.put(key, new Macro(names, body));
            } else {
                if (value.length() > 4096 || value.indexOf('#') >= 0) return false;
                String sign = value.replaceAll("\\s+", " ");
                if (defined(key)) return values.containsKey(key) && sign.equals(definitions.get(key));
                definitions.put(key, sign);
                // 정의 시점에는 원문을 유지하고 사용 시점에 활성 정의를 적용한다.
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
                baseLine = lineNumber;
            } else if (enabled[depth]) {
                pending.append(positions(lines[i], lineNumber));
            }
            lineNumber++;
            if (line.length() > 0) first = false;
            if (pending.length() + output.length() > 65523) return null;
        }
        return depth == 0 && flush(pending, output) ? output.toString() : null;
    }
}
