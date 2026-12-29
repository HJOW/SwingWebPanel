package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Keeps ES 1.00 application names independent of newer driver keywords.
 * ES 1.00 응용 프로그램 이름을 최신 드라이버 키워드와 분리한다. */
final class WebGLNames {
    /** Prefix rejected in the public shader before translation. / 변환 전 사용자 소스에서 금지된 접두부다. */
    private static final String PREFIX = "webgl_N";
    /** Complete identifiers only. / 식별자 전체만 선택한다. */
    private static final Pattern WORD = Pattern.compile("\\b[A-Za-z_]\\w*");
    /** Later language and interface keywords that ES 1.00 leaves available.
     * ES 1.00에서는 사용 가능한 후속 판의 키워드와 인터페이스 이름이다. */
    private static final Pattern LATER = Pattern.compile("case|uint|uvec[234]|dmat[234]|d?mat[234]x[234]"
            + "|[iu]sampler(?:[123]D|Cube|2DRect)|[iu]?sampler(?:Buffer|2DMS(?:Array)?|(?:Cube|[12]D)Array(?:Shadow)?)"
            + "|samplerCubeShadow|[iu]?image(?:[123]D|2DRect|Buffer|Cube|2DMS|(?:Cube|[12]D|2DMS)Array)"
            + "|common|partition|active|layout|centroid|smooth|noperspective|precise|patch|sample|subroutine"
            + "|coherent|restrict|readonly|writeonly|atomic_uint|buffer|shared");
    /** A type named length hides the built-in function. / length 형식은 같은 이름의 내장 함수를 가린다. */
    private static final Pattern TYPE = Pattern.compile("\\bstruct\\s+length\\b");
    /** Prevents construction. / 생성을 막는다. */
    private WebGLNames() { }

    /** Translates identifiers without changing numeric tokens or built-in calls.
     * 수치 토큰과 내장 함수 호출을 유지하며 식별자를 치환한다.
     * @param text shader or public lookup path / 셰이더 또는 공개 조회 경로
     * @return driver text / 장치용 문자열 */
    static String driver(String text) {
        return driver(text, false);
    }

    /** Keeps the newer language tokens intact for ES 3.00 shaders.
     * ES 3.00 셰이더에서는 새 언어 토큰을 유지한다.
     * @param text shader text / 셰이더 원문
     * @param es300 version selected by the source / 원문이 지정한 버전
     * @return translated shader / 치환한 셰이더 */
    static String driver(String text, boolean es300) {
        Matcher words = WORD.matcher(text);
        boolean type = TYPE.matcher(text).find();
        StringBuffer result = new StringBuffer();
        // 이름별로 같은 치환을 사용해 링크 전 바인딩과 구조체 필드 경로도 일치시킨다.
        while (words.find()) {
            String value = words.group();
            if (value.startsWith("gl_")) continue;
            if ("length".equals(value)) {
                int at = words.end();
                // ES 3 배열의 length()는 이름을 치환하면 안 된다.
                if (es300) {
                    int before = words.start() - 1;
                    while (before >= 0 && text.charAt(before) <= ' ') before--; // 점 앞의 공백을 건너뛴다.
                    if (before >= 0 && text.charAt(before) == '.') continue;
                }
                // 내장 함수는 이름을 바꾸지 않고 생성자와 사용자 정의 무인수 함수만 별도로 처리한다.
                while (at < text.length() && text.charAt(at) <= ' ') at++;
                if (!type && at < text.length() && text.charAt(at) == '(') {
                    at++;
                    // 인수를 생략한 호출인지는 공백을 건너뛰고 판정한다.
                    while (at < text.length() && text.charAt(at) <= ' ') at++;
                    if (at == text.length() || text.charAt(at) != ')') continue;
                }
            } else if (value.indexOf("__") < 0 && (es300 || !LATER.matcher(value).matches())) continue;
            words.appendReplacement(result, PREFIX + value.replace("X", "XX").replace("_", "Xu"));
        }
        return words.appendTail(result).toString();
    }

    /** Restores a name from an active attribute or uniform path.
     * 활성 속성 또는 uniform 경로에서 원래 이름을 복원한다.
     * @param text driver path / 장치 경로
     * @return original path / 원래 경로 */
    static String original(String text) {
        if (text.indexOf(PREFIX) < 0) return text;
        Matcher words = WORD.matcher(text);
        StringBuffer result = new StringBuffer();
        // 이스케이프한 X와 밑줄을 순서대로 한 번씩만 복원한다.
        while (words.find()) {
            String value = words.group();
            if (!value.startsWith(PREFIX)) continue;
            StringBuilder name = new StringBuilder();
            // 접두부를 제외하고 공개 이름을 복원한다.
            for (int i = PREFIX.length(); i < value.length(); i++) {
                char c = value.charAt(i);
                if (c == 'X' && i + 1 < value.length()) c = value.charAt(++i) == 'u' ? '_' : 'X';
                name.append(c);
            }
            words.appendReplacement(result, name.toString());
        }
        return words.appendTail(result).toString();
    }
}
