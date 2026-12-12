package org.duckdns.hjow.swingwebpanel.net;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves legacy and Reporting API CSP destinations from the protected response.
 * 보호받는 응답을 기준으로 이전 CSP 및 Reporting API 목적지를 해석한다. */
final class CspReportingEndpoints {
    /** RFC 8941 dictionary key. / RFC 8941 사전 키. */
    private static final String KEY = "[a-z*][a-z0-9_.*-]*";
    /** RFC 8941 string with ASCII literals and escaped quotes or backslashes. / ASCII 리터럴과 이스케이프를 포함한 RFC 8941 문자열. */
    private static final String QUOTED = "\"(?:[\\x20-\\x21\\x23-\\x5B\\x5D-\\x7E]|\\\\[\"\\\\])*+\"";
    /** Bare structured field item, including the items that Reporting-Endpoints ignores. / Reporting-Endpoints에서 무시할 형식까지 포함한 기본 항목. */
    private static final String BARE = "(?:" + QUOTED + "|-?(?:[0-9]{1,12}\\.[0-9]{1,3}|[0-9]{1,15})|"
            + "[A-Za-z*][A-Za-z0-9!#$%&'*+.^_`|~:/-]*|:[A-Za-z0-9+/]*={0,2}:|\\?[01])";
    /** Optional structured field parameters. / 선택 구조화 필드 매개변수. */
    private static final String PARAMETERS = "(?:; *" + KEY + "(?:=" + BARE + ")?)*+";
    /** Member of a structured dictionary, with capture groups for its key and assigned value. / 키와 대입 값을 캡처하는 구조화 사전 멤버. */
    private static final Pattern MEMBER = Pattern.compile("(" + KEY + ")(?:=(" + BARE + "|\\( *(?:" + BARE + PARAMETERS
            + "(?: +" + BARE + PARAMETERS + ")*+ *)?\\)))?" + PARAMETERS);

    /** Static utility constructor. / 정적 도우미 클래스의 생성자. */
    private CspReportingEndpoints() {
    }

    /** Parses the Reporting-Endpoints structured dictionary of a trustworthy response.
     * 신뢰할 수 있는 응답의 Reporting-Endpoints 구조화 사전을 파싱한다.
     * @param fields response field lines / 응답 헤더 필드 줄
     * @param responseUrl the response URL used to resolve relative endpoints / 상대 목적지를 해석할 응답 URL
     * @return eligible endpoints by group name / 그룹 이름별 허용 목적지 */
    static Map<String, String> parse(List<String> fields, String responseUrl) {
        if (fields.isEmpty() || !Origin.of(responseUrl).isPotentiallyTrustworthy()) {
            return Collections.emptyMap();
        }
        StringBuilder input = new StringBuilder();
        boolean first = true;
        // 여러 필드 줄은 하나의 쉼표 구분 사전으로 해석한다.
        for (String field : fields) {
            if (!first) {
                input.append(',');
            }
            input.append(field);
            first = false;
        }
        Matcher member = MEMBER.matcher(input);
        Map<String, String> result = new LinkedHashMap<String, String>();
        int offset = skipOws(input, 0);
        // 하나의 잘못된 멤버나 구분자가 있으면 전체 구조화 필드를 무시한다.
        while (offset < input.length()) {
            member.region(offset, input.length());
            if (!member.lookingAt()) {
                return Collections.emptyMap();
            }
            String group = member.group(1);
            String value = member.group(2);
            String endpoint = value != null && value.startsWith("\"") ? resolve(responseUrl, unquote(value), true) : null;
            // 나중의 동일 키가 이전 값을 덮어쓰므로 문자열이 아니거나 미지원 주소이면 기존 값을 지운다.
            if (endpoint == null) {
                result.remove(group);
            } else {
                result.put(group, endpoint);
            }
            offset = skipOws(input, member.end());
            if (offset == input.length()) {
                return result;
            }
            if (input.charAt(offset) != ',') {
                return Collections.emptyMap();
            }
            offset = skipOws(input, offset + 1);
        }
        return Collections.emptyMap();
    }

    /** Resolves a reporting destination without embedded credentials or a URL fragment.
     * 내장 자격 증명 및 URL 프래그먼트 없이 보고 목적지를 해석한다.
     * @param responseUrl the protected response address / 보호받는 응답 주소
     * @param token relative or absolute endpoint / 상대 또는 절대 목적지
     * @param modern true for the Reporting API's trustworthiness requirement / Reporting API의 신뢰 조건을 적용하면 true
     * @return the eligible HTTP(S) address or null / 허용한 HTTP(S) 주소 또는 null */
    static String resolve(String responseUrl, String token, boolean modern) {
        if (token.length() == 0) {
            return null;
        }
        try {
            String endpoint = UrlUtil.stripFragment(UrlUtil.resolve(responseUrl, token));
            UrlUtil.Parts parts = UrlUtil.parse(endpoint);
            if (parts.userInfo != null || (!"https".equals(parts.scheme) && !"http".equals(parts.scheme))) {
                return null;
            }
            boolean trustworthy = Origin.of(endpoint).isPotentiallyTrustworthy();
            // 보안 응답에서 신뢰할 수 없는 주소로 보고를 전송하지 않는다.
            return (modern || "https".equals(UrlUtil.getScheme(responseUrl))) && !trustworthy ? null : endpoint;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    /** Skips optional HTTP whitespace between dictionary members. / 사전 멤버 사이의 선택 HTTP 공백을 건너뛴다.
     * @param input the dictionary field / 사전 필드
     * @param offset starting position / 시작 위치
     * @return first non-whitespace position / 첫 비공백 위치 */
    private static int skipOws(CharSequence input, int offset) {
        // HTTP OWS의 공백과 탭만 허용한다.
        while (offset < input.length() && (input.charAt(offset) == ' ' || input.charAt(offset) == '\t')) {
            offset++;
        }
        return offset;
    }

    /** Decodes a validated structured field string. / 검증된 구조화 필드 문자열을 디코딩한다.
     * @param value quoted string / 따옴표 있는 문자열
     * @return decoded value / 디코딩한 값 */
    private static String unquote(String value) {
        StringBuilder out = new StringBuilder(value.length() - 2);
        // 문법에서 허용한 역슬래시와 따옴표 이스케이프를 제거한다.
        for (int i = 1; i < value.length() - 1; i++) {
            char ch = value.charAt(i);
            if (ch == '\\') {
                ch = value.charAt(++i);
            }
            out.append(ch);
        }
        return out.toString();
    }
}
