package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Validates constant integer loops in the supported GLSL ES 1.00 subset.
 * 지원하는 GLSL ES 1.00 범위에서 정수 상수 반복문을 검사한다. */
final class WebGLShaderLoops {
    /** Keyword after comment removal. / 주석 제거 후의 키워드다. */
    private static final Pattern LOOP = Pattern.compile("\\bfor\\b");
    /** Single integer counter, decimal endpoints and monotone update.
     * 단일 정수 제어 변수, 십진 경계와 단조 증감식이다. */
    private static final Pattern HEADER = Pattern.compile("for\\s*\\(\\s*(?:(?:lowp|mediump|highp)\\s+)?int\\s+"
            + "([a-zA-Z_]\\w*)\\s*=\\s*(-?(?:0|[1-9][0-9]{0,3}))\\s*;\\s*\\1\\s*(<=|>=|<|>|!=|==)\\s*"
            + "(-?(?:0|[1-9][0-9]{0,3}))\\s*;\\s*(?:\\1\\s*(\\+\\+|--|(?:\\+=|-=)\\s*[1-9][0-9]{0,3})"
            + "|(\\+\\+|--)\\s*\\1)\\s*\\)\\s*\\{");
    /** Loop-local control flow cannot be expanded verbatim. / 반복문 제어 흐름을 그대로 펼칠 수 없는 경우다. */
    private static final Pattern CONTROL = Pattern.compile("\\b(break|continue)\\b");

    /** Prevents instantiation. / 인스턴스 생성을 막는다. */
    private WebGLShaderLoops() { }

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

    /** Accepts bounded loops with braced bodies and no nested loops.
     * 중첩하지 않고 중괄호로 본문을 묶은 제한된 반복문을 허용한다.
     * @param source preprocessed input / 전처리한 입력
     * @return validated source or null / 검증한 소스 또는 null */
    static String validate(String source) {
        Matcher loop = LOOP.matcher(source);
        int cursor = 0, total = 0;
        StringBuilder result = new StringBuilder();
        // 독립적인 반복문마다 장치에 전달하기 전에 총 반복 횟수를 확인한다.
        while (loop.find(cursor)) {
            Matcher header = HEADER.matcher(source).region(loop.start(), source.length());
            if (!header.lookingAt()) return null;
            int left = header.end(), right = left, level = 1;
            // 본문 안의 조건문 블록까지 포함한 닫는 위치를 찾는다.
            while (right < source.length() && level > 0) {
                char c = source.charAt(right++);
                if (c == '{') level++;
                if (c == '}') level--;
            }
            if (level != 0) return null;
            String body = source.substring(left, right - 1);
            if (LOOP.matcher(body).find()) return null;
            String id = header.group(1), op = header.group(3), update = header.group(5);
            int begin = Integer.parseInt(header.group(2)), end = Integer.parseInt(header.group(4));
            if (update == null) update = header.group(6);
            int step = update.length() == 2 ? 1 : Integer.parseInt(update.substring(2).trim());
            if (update.charAt(0) == '-') step = -step;
            int count = 0;
            // 잘못된 방향의 증감식과 과도한 요청은 상한에서 중지한다.
            for (int i = begin; test(i, op, end); i += step) {
                if (++count > 512 || ++total > 2048) return null;
            }
            Pattern word = Pattern.compile("\\b" + id + "\\b");
            result.append(source.substring(cursor, loop.start()));
            if (count > 0 && count <= 256 && body.indexOf('[') >= 0 && !CONTROL.matcher(body).find()) {
                // 작은 배열 반복은 상수로 바꾸어 뒤의 인덱스 검사가 각 접근을 확인하도록 한다.
                result.append('{');
                for (int i = begin; test(i, op, end); i += step) {
                    String value = i < 0 ? "(" + i + ")" : Integer.toString(i);
                    result.append('{').append(word.matcher(body).replaceAll(value)).append('}');
                    if (result.length() > 65523) return null;
                }
                result.append('}');
            } else {
                // 본문의 제어 변수를 대입할 수 없는 식으로 유지해 out/inout 인수 사용도 컴파일 단계에서 거부한다.
                result.append(header.group()).append(word.matcher(body).replaceAll("(" + id + " + 0)")).append('}');
            }
            if (result.length() > 65523) return null;
            cursor = right;
        }
        result.append(source.substring(cursor));
        return result.length() <= 65523 ? result.toString() : null;
    }
}
