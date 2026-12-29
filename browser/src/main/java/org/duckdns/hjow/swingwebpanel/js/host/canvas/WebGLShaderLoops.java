package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Validates bounded numeric loops in the supported GLSL ES 1.00 subset.
 * 지원하는 GLSL ES 1.00 범위에서 제한된 숫자 반복문을 검사한다. */
final class WebGLShaderLoops {
    /** Keyword after comment removal. / 주석 제거 후의 키워드다. */
    private static final Pattern LOOP = Pattern.compile("\\bfor\\b");
    /** Qualified counter, short constant expressions and one monotone update.
     * 한정자를 허용하는 제어 변수와 짧은 상수식 및 단조 증감식이다. */
    private static final Pattern HEADER = Pattern.compile("for\\s*\\(\\s*((?:(?:lowp|mediump|highp)\\s+)?(int|float))\\s+"
            + "([a-zA-Z_]\\w*)\\s*=\\s*([^;{}]{1,80});\\s*\\3\\s*(<=|>=|<|>|!=|==)\\s*"
            + "([^;{}]{1,80});\\s*(?:\\3\\s*(\\+\\+|--|(?:\\+=|-=)\\s*[1-9][0-9]{0,3})"
            + "|(\\+\\+|--)\\s*\\3)\\s*\\)\\s*");
    /** Numeric constants whose literal value is available before a loop.
     * 반복문 전에 리터럴 값을 확인할 수 있는 숫자 상수다. */
    private static final Pattern CONSTANT = Pattern.compile("\\bconst\\s+(?:int|float)\\s+([A-Za-z_]\\w*)\\s*=\\s*"
            + "(-?(?:0|[1-9][0-9]{0,3})(?:\\.0*)?)\\s*;");
    /** One literal or name and an optional small offset. / 리터럴이나 이름 하나와 선택적인 작은 차이다. */
    private static final Pattern EXPR = Pattern.compile("(-?[0-9A-Za-z_.]+)(?:\\s*([+-])\\s*([0-9A-Za-z_.]+))?");
    /** Single bracket with a possible constant expression. / 상수식 후보를 담은 첨자 한 쌍이다. */
    private static final Pattern INDEX = Pattern.compile("\\[([a-zA-Z_0-9\\s.,()+*/%-]{1,160})\\]");
    /** Break and continue must retain their parent loop. / break와 continue에는 소속 반복문이 필요하다. */
    private static final Pattern CONTROL = Pattern.compile("\\b(break|continue)\\b");
    /** Total iteration budget across sibling and nested loops.
     * 형제와 중첩 반복문을 합한 전체 반복 한도다. */
    private static final int MAX_TOTAL = 3072;
    /** Bounded work across all levels. / 모든 중첩 단계를 합한 제한 작업량이다. */
    private int total;
    /** Sampler arrays whose ES 3 indices must already be constant before unrolling.
     * 반복문을 펼치기 전부터 첨자가 상수여야 하는 ES 3 샘플러 배열이다. */
    private final java.util.Set<String> samplers = new java.util.HashSet<String>();
    /** Simple array element references. / 단순 배열 원소 참조다. */
    private static final Pattern REFERENCE = Pattern.compile("\\b(\\w+)\\s*\\[([^\\]]{1,160})\\]");
    /** Named numeric literals, excluding repeated declarations.
     * 중복 선언을 제외한 이름 있는 숫자 리터럴이다. */
    private final java.util.Map<String, String> constants = new java.util.HashMap<String, String>();

    /** Collects candidates for constant endpoints. / 상수 경계 후보를 모은다.
     * @param source shader text / 셰이더 소스 */
    private WebGLShaderLoops(String source) {
        Matcher m = CONSTANT.matcher(source);
        // 다른 범위에서 중복되는 상수는 접지 않는다.
        while (m.find()) {
            String key = m.group(1);
            constants.put(key, constants.containsKey(key) ? null : m.group(2));
        }
    }

    /** Reads a small integer, optionally in an integral floating-point spelling.
     * 정수 값인 부동소수점 표기를 선택적으로 허용해 작은 정수를 읽는다.
     * @param token source token / 소스 토큰
     * @param floating floating counter / 부동소수점 제어 변수 여부
     * @return value or null / 값 또는 null */
    private Integer literal(String token, boolean floating) {
        String value = constants.get(token);
        if (value == null) value = token;
        if (floating && value.matches("-?[0-9]+\\.0*")) value = value.substring(0, value.indexOf('.'));
        return value.matches("-?(0|[1-9][0-9]{0,3})") ? Integer.valueOf(value) : null;
    }

    /** Folds one bounded expression. / 제한된 식 하나를 계산한다.
     * @param text input / 입력
     * @param floating floating counter / 부동소수점 제어 변수 여부
     * @return result or null / 결과 또는 null */
    private Integer number(String text, boolean floating) {
        Matcher m = EXPR.matcher(text.trim());
        if (!m.matches()) return null;
        Integer a = literal(m.group(1), floating);
        if (a == null || m.group(2) == null) return a;
        Integer b = literal(m.group(3), floating);
        return b == null ? null : Integer.valueOf(a.intValue() + ("+".equals(m.group(2)) ? b.intValue() : -b.intValue()));
    }

    /** Constant operands with explicit integer conversions and parenthesized sequences.
     * 명시적 정수 변환과 괄호로 묶은 순차식을 포함한 상수 피연산자다.
     * @param input bracket contents / 괄호 안의 식
     * @param floating permit integral floating literals / 정수 값인 부동 리터럴 허용 여부
     * @param depth expression depth / 식 깊이
     * @return known integer or null / 확정된 정수 또는 null */
    private Integer operand(String input, boolean floating, int depth) {
        if (depth > 12) return null;
        String s = input.trim();
        int start = s.indexOf('(');
        if (start < 0) return number(s, floating);
        if (!s.endsWith(")")) return null;
        String fn = s.substring(0, start).trim();
        boolean sequence = fn.length() == 0, cast = "int".equals(fn);
        boolean min = "min".equals(fn), max = "max".equals(fn);
        if (!sequence && !cast && !min && !max) return null;
        // ES 1.00의 min·max 결과를 정수 크기로 사용할 때에는 명시적 변환이 필요하다.
        if ((min || max) && !floating) return null;
        int level = 0, begin = start + 1, count = 0;
        Integer result = null;
        // 괄호 내부의 쉼표는 자식 식에서만 처리하고 모든 피연산자가 상수인지 확인한다.
        for (int i = begin; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') level++;
            if (c == ')' && level == 0 && i != s.length() - 1) return null;
            if (level == 0 && (c == ')' || c == ',')) {
                String arg = s.substring(begin, i).trim();
                if ((min || max) && !arg.matches("-?(0|[1-9][0-9]{0,3})\\.0*")) return null;
                Integer part = operand(arg, cast || floating, depth + 1);
                if (part == null) return null;
                count++;
                if (result == null || sequence || min && part.compareTo(result) < 0 || max && part.compareTo(result) > 0) result = part;
                begin = i + 1;
            }
            if (c == ')') level--;
        }
        if (level != -1 || cast && count != 1 || (min || max) && count != 2) return null;
        return result;
    }

    /** Evaluates the header condition. / 머리 부분의 조건식을 평가한다.
     * @param n counter / 제어 변수
     * @param op comparison / 비교 연산
     * @param end endpoint / 경계
     * @return whether to execute a step / 반복할지 여부 */
    private static boolean test(int n, String op, int end) {
        if ("<".equals(op)) return n < end;
        if (">".equals(op)) return n > end;
        if ("<=".equals(op)) return n <= end;
        if (">=".equals(op)) return n >= end;
        return "==".equals(op) ? n == end : n != end;
    }

    /** Resolves nested loops, then folds constant array offsets.
     * 중첩 반복문을 처리한 뒤 상수 배열 첨자를 계산한다.
     * @param source preprocessed input / 전처리한 입력
     * @param es300 ES 3 syntax / ES 3 문법 여부
     * @return validated source or null / 검증한 소스 또는 null */
    static String validate(String source, boolean es300) {
        WebGLShaderLoops checker = new WebGLShaderLoops(source);
        if (es300) {
            Matcher m = Pattern.compile("\\b[iu]?sampler\\w+\\s+(\\w+)\\s*\\[").matcher(source);
            // ES 1에서는 허용된 반복 변수 첨자를 ES 3에서는 거부한다.
            while (m.find()) checker.samplers.add(m.group(1));
        }
        // ES 3의 일반 반복문은 최종 토큰에서 별도 실행 한도를 삽입한다.
        String code = es300 && source.indexOf('[') < 0 ? source : checker.translate(source, 0, 1);
        if (code == null && es300) code = source;
        if (code == null || code.indexOf('[') < 0) return code;
        Matcher index = INDEX.matcher(code);
        StringBuffer out = new StringBuffer();
        // 확정할 수 없는 식은 뒤의 배열·동적 인덱스 검사에 맡긴다.
        while (index.find()) {
            Integer value = checker.operand(index.group(1), false, 0);
            if (value == null && es300) value = WebGLArraySizes.constant(index.group(1));
            if (value != null) index.appendReplacement(out, "[" + value + "]");
        }
        index.appendTail(out);
        if (out.length() > 65523) return null;
        return es300 ? WebGLArraySizes.resolve(out.toString()) : out.toString();
    }

    /** Loop starts in a comment-free ES 3.00 shader. / 주석이 제거된 ES 3.00의 반복문 시작이다. */
    private static final Pattern ITERATION = Pattern.compile("\\b(for|while|do)\\b");
    /** Counts loop bodies across calls, nested loops and all branches.
     * 함수 호출과 중첩 반복문, 모든 분기의 본문 실행 횟수를 합산한다. */
    private static final String CHARGE =
            // WSLg D3D12에서 단순 감소식이 본문의 별도 정수 카운터와 함께 잘못 최적화되는 것을 피한다.
            "if(webgl_steps<=0)break;webgl_steps=webgl_steps>1?webgl_steps-1:0;";

    /** Skips whitespace between validated tokens. / 검증된 토큰 사이의 공백을 건너뛴다.
     * @param s source / 소스
     * @param at start / 시작 위치
     * @return next position / 다음 위치 */
    private static int skip(String s, int at) {
        // 전처리 뒤 공백과 줄바꿈만 남는다.
        while (at < s.length() && s.charAt(at) <= ' ') at++;
        return at;
    }

    /** Returns the end of a parenthesized header. / 괄호로 묶인 머리부의 끝을 반환한다.
     * @param s source / 소스
     * @param at opening parenthesis / 여는 괄호
     * @return next position or minus one / 다음 위치 또는 -1 */
    private static int conditionEnd(String s, int at) {
        if (at >= s.length() || s.charAt(at) != '(') return -1;
        int level = 1;
        // 조건 안의 함수 호출과 식의 괄호를 구분한다.
        for (int i = at + 1; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') level++;
            if (c == ')' && --level == 0) return i + 1;
        }
        return -1;
    }

    /** Inserts a private iteration limit at every ES 3 loop entry, including continue paths.
     * continue 경로를 포함하여 모든 ES 3 반복문 본문 시작에 전용 실행 한도를 적용한다.
     * @param s validated source after identifier translation / 이름 변환을 마친 검증된 소스
     * @return bounded driver text or null / 실행 한도를 적용한 장치 소스 또는 null */
    static String guard(String s) {
        Matcher m = ITERATION.matcher(s);
        if (!m.find()) return s;
        StringBuilder out = new StringBuilder("highp int webgl_steps=" + MAX_TOTAL + ";\n");
        java.util.Set<Integer> tails = new java.util.HashSet<Integer>();
        int cursor = 0, count = 0;
        // 사용자가 선언할 수 없는 webgl_ 이름으로 모든 함수가 한도를 공유한다.
        do {
            if (tails.remove(Integer.valueOf(m.start()))) continue;
            if (++count > 128 || m.start() < cursor) return null;
            boolean post = "do".equals(m.group(1));
            int at = skip(s, m.end());
            if (!post) {
                at = conditionEnd(s, at);
                if (at < 0) return null;
                at = skip(s, at);
            }
            int end = endOfBody(s, at);
            if (end < 0) return null;
            boolean block = s.charAt(at) == '{';
            if (post) {
                int tail = skip(s, end);
                if (!s.startsWith("while", tail)) return null;
                int finish = conditionEnd(s, skip(s, tail + 5));
                if (finish < 0 || !s.startsWith(";", skip(s, finish))) return null;
                tails.add(Integer.valueOf(tail));
            }
            if (block) {
                out.append(s.substring(cursor, at + 1)).append(CHARGE);
                cursor = at + 1;
            } else {
                // 단일문 안쪽에 제어문이 다시 시작하면 경계가 모호하므로 거부한다.
                if (ITERATION.matcher(s).region(at, end).find()) return null;
                out.append(s.substring(cursor, at)).append('{').append(CHARGE).append(s.substring(at, end)).append('}');
                cursor = end;
            }
        } while (m.find());
        if (!tails.isEmpty()) return null;
        return out.append(s.substring(cursor)).toString();
    }

    /** Reads the end of a compound statement or one simple statement.
     * 복합문이나 단순문 하나의 끝을 읽는다.
     * @param text input / 입력
     * @param start body start / 본문 시작점
     * @return exclusive end or minus one / 끝 다음 위치 또는 -1 */
    private static int endOfBody(String text, int start) {
        if (start >= text.length()) return -1;
        if (text.charAt(start) != '{') {
            int end = text.indexOf(';', start);
            if (end < 0) return -1;
            String single = text.substring(start, end);
            if (single.indexOf('{') >= 0 || single.indexOf('}') >= 0 || LOOP.matcher(single).find()) return -1;
            return end + 1;
        }
        int level = 1;
        // 조건문과 안쪽 반복문의 중괄호도 센다.
        for (int i = start + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '{') level++;
            if (c == '}' && --level == 0) return i + 1;
        }
        return -1;
    }

    /** Validates the loop tree with a shared execution and expansion budget.
     * 실행과 전개 한도를 공유하며 반복문 트리를 검사한다.
     * @param source current body / 현재 본문
     * @param depth nesting depth / 중첩 깊이
     * @param scale maximum number of visits / 최대 진입 횟수
     * @return bounded source or null / 제한된 소스 또는 null */
    private String translate(String source, int depth, int scale) {
        Matcher loop = LOOP.matcher(source);
        int cursor = 0;
        StringBuilder result = new StringBuilder();
        // 형제 반복문과 중첩 반복문의 총 실행 수를 함께 제한한다.
        while (loop.find(cursor)) {
            if (depth >= 8) return null;
            Matcher header = HEADER.matcher(source).region(loop.start(), source.length());
            if (!header.lookingAt()) return null;
            int left = header.end(), right = endOfBody(source, left);
            if (right < 0) return null;
            boolean compound = source.charAt(left) == '{';
            String body = compound ? source.substring(left + 1, right - 1) : source.substring(left, right);
            boolean floating = "float".equals(header.group(2));
            String id = header.group(3), op = header.group(5), update = header.group(7);
            Integer first = number(header.group(4), floating), last = number(header.group(6), floating);
            if (first == null || last == null) return null;
            int begin = first.intValue(), end = last.intValue();
            if (update == null) update = header.group(8);
            int step = update.length() == 2 ? 1 : Integer.parseInt(update.substring(2).trim());
            if (update.charAt(0) == '-') step = -step;
            // 정밀도가 낮은 카운터도 정확히 표현할 수 있는 범위 안에서만 증가시킨다.
            int bound = header.group(1).startsWith("lowp") ? (floating ? 2 : 255) : floating ? 512 : 16383;
            if (Math.abs(begin) > bound || Math.abs(end) > bound) return null;
            int count = 0;
            for (int i = begin; test(i, op, end); i += step) {
                // 잘못된 방향의 증감식과 범위를 벗어나는 마지막 갱신을 거부한다.
                if (++count > 512 || (total += scale) > MAX_TOTAL || Math.abs(i + step) > bound) return null;
            }
            String suffix = floating ? ".0" : "";
            Pattern word = Pattern.compile("\\b" + id + "\\b");
            result.append(source.substring(cursor, loop.start()));
            boolean expand = !floating && count > 0 && count <= 256 && body.indexOf('[') >= 0 && word.matcher(body).find();
            if (!samplers.isEmpty()) {
                Matcher ref = REFERENCE.matcher(body);
                // 상수 리터럴로 치환해 잘못된 접근이 통과하기 전에 원래 표현식을 본다.
                while (ref.find()) {
                    if (samplers.contains(ref.group(1)) && word.matcher(ref.group(2)).find()) return null;
                }
            }
            boolean retain = !expand || CONTROL.matcher(body).find();
            if (retain) {
                // 검사한 숫자로 머리를 다시 만들어 같은 이름의 다른 선언이 반복 수를 바꾸지 못하게 한다.
                result.append("for(").append(header.group(1)).append(' ').append(id).append('=').append(begin).append(suffix)
                        .append(';').append(id).append(op).append(end).append(suffix).append(';').append(id).append(update).append(')');
            }
            result.append('{');
            if (expand) {
                if ((long) count * body.length() > 65523) return null;
                if (retain && (total += scale * count * count) > MAX_TOTAL) return null;
                // 제어문이 있으면 원래 반복문에서 해당 회차의 블록만 실행한다.
                for (int i = begin; test(i, op, end); i += step) {
                    if (retain) result.append("if(").append(id).append("==").append(i).append(')');
                    String replaced = word.matcher(body).replaceAll(i < 0 ? "(" + i + ")" : Integer.toString(i));
                    String nested = translate(replaced, depth + 1, scale);
                    if (nested == null) return null;
                    result.append('{').append(nested).append('}');
                    if (result.length() > 65523) return null;
                }
            } else {
                // 대입이나 out/inout 인수로 제어 변수를 변경할 수 없도록 읽기 전용 식으로 치환한다.
                String nested = translate(body, depth + 1, scale * Math.max(1, count));
                if (nested == null) return null;
                result.append(word.matcher(nested).replaceAll("(" + id + " + 0" + suffix + ")"));
            }
            result.append('}');
            if (result.length() > 65523) return null;
            cursor = right;
        }
        result.append(source.substring(cursor));
        return result.length() <= 65523 ? result.toString() : null;
    }
}
