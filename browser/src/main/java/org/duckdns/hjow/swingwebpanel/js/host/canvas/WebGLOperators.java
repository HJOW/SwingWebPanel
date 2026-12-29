package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Filters unsupported GLSL ES 3.00 operands before constant folding.
 * 상수 접기 전에 GLSL ES 3.00에서 허용하지 않는 피연산자를 검사한다. */
final class WebGLOperators {
    /** Tokens after preprocessing. / 전처리를 마친 토큰이다. */
    private static final Pattern TOKEN = Pattern.compile("\\w+|\\S");
    /** Source token sequence. / 소스 토큰 순서다. */
    private final List<String> words = new ArrayList<String>();
    /** Matching delimiter indices. / 짝을 이루는 구분자의 위치다. */
    private final int[] pair;
    /** Structure types with array members. / 배열 필드를 포함하는 구조체 형식이다. */
    private final Set<String> structures = new HashSet<String>();
    /** Names of array variables. / 배열 변수 이름이다. */
    private final Set<String> arrays = new HashSet<String>();
    /** Variables containing array members. / 배열 필드가 있는 변수다. */
    private final Set<String> aggregates = new HashSet<String>();
    /** Functions returning void or an aggregate. / void 또는 복합 형식을 반환하는 함수다. */
    private final Set<String> functions = new HashSet<String>();

    /** Collects words and punctuation. / 단어와 문장 기호를 모은다.
     * @param source preprocessed shader / 전처리한 셰이더 */
    private WebGLOperators(String source) {
        Matcher m = TOKEN.matcher(source);
        // 어휘 경계를 보존하고 공백을 버린다.
        while (m.find()) words.add(m.group());
        pair = new int[words.size()];
    }

    /** Reads a token or an empty sentinel. / 토큰이나 경계의 빈 문자열을 읽는다.
     * @param i index / 위치
     * @return token / 토큰 */
    private String word(int i) {
        return i >= 0 && i < words.size() ? words.get(i) : "";
    }

    /** Checks the beginning of an identifier. / 식별자의 시작을 검사한다.
     * @param i token position / 토큰 위치
     * @return true for a name / 이름이면 참 */
    private boolean name(int i) {
        String s = word(i);
        return s.length() > 0 && (s.charAt(0) == '_' || Character.isLetter(s.charAt(0)));
    }

    /** Pairs brackets and collects aggregate declarations.
     * 괄호의 짝을 찾고 복합 형식 선언을 수집한다.
     * @return false for malformed delimiters / 구분자가 잘못되면 거짓 */
    private boolean declarations() {
        int[] stack = new int[64];
        int depth = 0;
        // 먼저 괄호를 대응시켜 생성자와 함수의 인수 목록을 건너뛸 수 있게 한다.
        for (int i = 0; i < pair.length; i++) {
            String t = word(i);
            if ("([{".contains(t)) {
                if (depth == stack.length) return false;
                stack[depth++] = i;
            } else if (")]}".contains(t)) {
                if (depth == 0) return false;
                int start = stack[--depth];
                if ("([{".indexOf(word(start)) != ")]}".indexOf(t)) return false;
                pair[start] = i;
                pair[i] = start;
            }
        }
        if (depth != 0) return false;
        // 구조체는 먼저 선언한 다른 구조체를 필드로 가질 수 있다.
        for (int i = 0; i < pair.length; i++) {
            String type = word(i);
            if ("struct".equals(type) && name(i + 1) && "{".equals(word(i + 2))) {
                int end = pair[i + 2];
                // 필드의 배열 크기와 이미 등록한 구조체 형식을 찾는다.
                for (int j = i + 3; j < end; j++) {
                    if ("[".equals(word(j)) || structures.contains(word(j))) {
                        structures.add(word(i + 1));
                        if (name(end + 1)) aggregates.add(word(end + 1));
                        break;
                    }
                }
                i = end;
                continue;
            }
            if (!name(i) || "return".equals(type)) continue;
            int next = i + 1;
            boolean array = "[".equals(word(next));
            if (array) next = pair[next] + 1;
            if (!name(next)) continue;
            String key = word(next), suffix = word(next + 1);
            if ("(".equals(suffix)) {
                if ("void".equals(type) || structures.contains(type) || array) functions.add(key);
            } else if (array || "[".equals(suffix)) arrays.add(key);
            else if (structures.contains(type)) aggregates.add(key);
        }
        return true;
    }

    /** Recognizes simple whole aggregate operands, excluding indexing and member selection.
     * 첨자와 필드 선택을 제외한 복합 형식 전체 피연산자를 판별한다.
     * @param start first token / 첫 토큰
     * @return true if unsupported / 미지원 형식이면 참 */
    private boolean forbidden(int start) {
        // 피연산자를 둘러싼 괄호는 형식을 바꾸지 않는다.
        while ("(".equals(word(start))) start++;
        String key = word(start);
        int end = start + 1;
        boolean restricted = arrays.contains(key) || aggregates.contains(key);
        if ("[".equals(word(end))) {
            end = pair[end] + 1;
            if (!"(".equals(word(end))) return false;
            restricted = true;
        }
        if ("(".equals(word(end))) {
            restricted = restricted || functions.contains(key) || structures.contains(key);
            end = pair[end] + 1;
        }
        if (!restricted) return false;
        // 배열 길이·원소·필드 또는 비교식 결과는 원래 형식과 구별한다.
        return word(end).length() > 0 && ",:;)]}".contains(word(end));
    }

    /** Checks ternary and sequence expressions without treating arguments as sequences.
     * 함수 인수 구분과 순차 연산을 구분해 삼항식과 순차식을 검사한다.
     * @return whether the operators are supported / 연산 지원 여부 */
    private boolean check() {
        if (!declarations()) return false;
        int group = -1, constant = -2;
        int[] outer = new int[words.size()];
        // 상수 선언과 배열 크기의 순차식은 상수 접기 전에 거부한다.
        for (int i = 0; i < words.size(); i++) {
            String t = word(i);
            if ("const".equals(t)) constant = group;
            if (";".equals(t) || "{".equals(t) || "}".equals(t)) constant = -2;
            if ("(".equals(t) || "[".equals(t)) {
                outer[i] = group;
                group = i;
            } else if (")".equals(t) || "]".equals(t)) {
                if (constant == group) constant = -2;
                group = outer[group];
            } else if ("?".equals(t)) {
                if (forbidden(i + 1)) return false;
            } else if (",".equals(t) && group >= 0) {
                String previous = word(group - 1);
                if ("(".equals(word(group)) && (name(group - 1) && !"return".equals(previous) || "]".equals(previous))) continue;
                if (constant != -2 || forbidden(i + 1)) return false;
                int parent = group;
                // 배열 선언 크기 안에 중첩한 괄호도 검사한다.
                while (parent >= 0 && !"[".equals(word(parent))) parent = outer[parent];
                if (parent >= 2 && name(parent - 1) && name(parent - 2) && !"return".equals(word(parent - 2))) return false;
            }
        }
        return true;
    }

    /** Checks a preprocessed shader before rewriting its expressions.
     * 전처리한 셰이더 식을 다시 쓰기 전에 검사한다.
     * @param source preprocessed text / 전처리한 본문
     * @return true for supported operators / 지원 연산이면 참 */
    static boolean valid(String source) {
        return source.indexOf('?') < 0 && source.indexOf(',') < 0 || new WebGLOperators(source).check();
    }
}
