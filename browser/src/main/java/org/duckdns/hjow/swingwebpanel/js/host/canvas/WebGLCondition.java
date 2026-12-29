package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses the bounded integer grammar used by GLSL preprocessor directives.
 * GLSL 전처리 지시문의 제한된 정수 문법을 해석한다. */
final class WebGLCondition {
    /** Longest operators first, including disallowed increment and decrement tokens.
     * 허용하지 않는 증감 토큰을 포함하여 긴 연산자부터 찾는다. */
    private static final Pattern TOKEN = Pattern.compile("[\\w]+|\\+\\+|--|\\|\\||&&|<<|>>|<=|>=|==|!=|\\S");
    /** Source tokens. / 입력 토큰이다. */
    private final Matcher tokens;
    /** Next token or empty at end. / 다음 토큰이며 끝이면 빈 문자열이다. */
    private String token;
    /** Limits work across the complete expression. / 식 전체의 처리량을 제한한다. */
    private int budget = 1024;

    /** Starts a new expression. / 새 식을 시작한다.
     * @param input expression / 식 */
    private WebGLCondition(String input) {
        tokens = TOKEN.matcher(input);
        advance();
    }

    /** Advances one token. / 한 토큰 진행한다.
     * @return consumed token / 소비한 토큰 */
    private String advance() {
        if (--budget < 0) throw new IllegalArgumentException();
        String current = token;
        token = tokens.find() ? tokens.group() : "";
        return current;
    }

    /** Assigns binding strengths to binary operators. / 이항 연산자의 결합 순서를 정한다.
     * @param op token / 토큰
     * @return priority or zero for other tokens / 우선순위 또는 나머지 토큰이면 0 */
    private static int priority(String op) {
        if ("||".equals(op)) return 1;
        if ("&&".equals(op)) return 2;
        if ("|".equals(op)) return 3;
        if ("^".equals(op)) return 4;
        if ("&".equals(op)) return 5;
        if ("==".equals(op) || "!=".equals(op)) return 6;
        if ("<".equals(op) || "<=".equals(op) || ">".equals(op) || ">=".equals(op)) return 7;
        if ("<<".equals(op) || ">>".equals(op)) return 8;
        if ("+".equals(op) || "-".equals(op)) return 9;
        if ("*".equals(op) || "/".equals(op) || "%".equals(op)) return 10;
        return 0;
    }

    /** Calculates one selected operation. / 선택한 연산 하나를 계산한다.
     * @param a left value / 왼쪽 값
     * @param op operator / 연산자
     * @param b right value / 오른쪽 값
     * @return signed result / 부호 있는 결과 */
    private static int apply(int a, String op, int b) {
        if ("||".equals(op)) return a != 0 || b != 0 ? 1 : 0;
        if ("&&".equals(op)) return a != 0 && b != 0 ? 1 : 0;
        if ("|".equals(op)) return a | b;
        if ("^".equals(op)) return a ^ b;
        if ("&".equals(op)) return a & b;
        if ("==".equals(op)) return a == b ? 1 : 0;
        if ("!=".equals(op)) return a != b ? 1 : 0;
        if ("<".equals(op)) return a < b ? 1 : 0;
        if ("<=".equals(op)) return a <= b ? 1 : 0;
        if (">".equals(op)) return a > b ? 1 : 0;
        if (">=".equals(op)) return a >= b ? 1 : 0;
        if ("+".equals(op)) return a + b;
        if ("-".equals(op)) return a - b;
        if ("*".equals(op)) return a * b;
        if ("/".equals(op)) return a / b;
        if ("%".equals(op)) return a % b;
        if (b < 0 || b >= 32) throw new IllegalArgumentException();
        return "<<".equals(op) ? a << b : a >> b;
    }

    /** Reads a literal, a prefix operator or a parenthesized expression.
     * 리터럴과 전위 연산자 또는 괄호로 묶인 식을 읽는다.
     * @param active whether to evaluate / 평가 여부
     * @param depth recursion depth / 재귀 깊이
     * @return result / 결과 */
    private int operand(boolean active, int depth) {
        if (depth > 48) throw new IllegalArgumentException();
        String value = advance();
        if ("(".equals(value)) {
            int n = expression(1, active, depth + 1);
            if (!")".equals(advance())) throw new IllegalArgumentException();
            return n;
        }
        if ("!".equals(value)) return operand(active, depth + 1) == 0 ? 1 : 0;
        if ("~".equals(value)) return ~operand(active, depth + 1);
        if ("+".equals(value)) return operand(active, depth + 1);
        if ("-".equals(value)) return -operand(active, depth + 1);
        if (!active && value.matches("[a-zA-Z_]\\w*")) return 0;
        if (!value.matches("0[xX][a-fA-F0-9]{1,8}|0[0-7]{0,11}|[1-9][0-9]{0,9}")) throw new IllegalArgumentException();
        long n = Long.decode(value).longValue();
        if (n > 0xffffffffL) throw new IllegalArgumentException();
        return (int) n;
    }

    /** Evaluates left-associative operators in precedence order.
     * 우선순위에 따라 왼쪽 결합 연산자를 평가한다.
     * @param min minimum priority / 최저 우선순위
     * @param active whether to evaluate / 평가 여부
     * @param depth recursion depth / 재귀 깊이
     * @return result / 결과 */
    private int expression(int min, boolean active, int depth) {
        int a = operand(active, depth);
        // 단락 평가로 생략한 피연산자도 구문은 검사하되 미정의 이름과 0 나눗셈은 평가하지 않는다.
        while (priority(token) >= min) {
            String op = advance();
            boolean needed = active && !("&&".equals(op) && a == 0 || "||".equals(op) && a != 0);
            int b = expression(priority(op) + 1, needed, depth + 1);
            if (active) a = apply(a, op, b);
        }
        return a;
    }

    /** Reads the line number and optional source string index for #line.
     * #line의 줄 번호와 선택적인 소스 문자열 번호를 읽는다.
     * @param text expanded operands / 전개한 피연산자
     * @param file previous source index / 이전 소스 번호
     * @return line and file or null for invalid input / 줄·파일 번호 또는 잘못된 입력이면 null */
    static int[] location(String text, int file) {
        if (text == null || text.length() > 4096) return null;
        try {
            WebGLCondition parser = new WebGLCondition(text);
            int line = parser.expression(1, true, 0);
            if (parser.token.length() != 0) file = parser.expression(1, true, 0);
            if (line < 0 || line > Integer.MAX_VALUE - 65536 || file < 0 || parser.token.length() != 0) return null;
            return new int[] { line, file };
        } catch (IllegalArgumentException invalid) {
            return null;
        } catch (ArithmeticException invalid) {
            return null;
        }
    }

    /** Parses a complete expression. / 식 전체를 해석한다.
     * @param text expanded source / 전개한 입력
     * @return computed value or null on failure / 계산 결과 또는 실패 시 null */
    static Integer evaluate(String text) {
        if (text == null || text.length() > 4096) return null;
        try {
            WebGLCondition parser = new WebGLCondition(text);
            int value = parser.expression(1, true, 0);
            return parser.token.length() == 0 ? Integer.valueOf(value) : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        } catch (ArithmeticException invalid) {
            return null;
        }
    }
}
