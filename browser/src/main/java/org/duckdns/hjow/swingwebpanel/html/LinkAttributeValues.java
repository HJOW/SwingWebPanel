package org.duckdns.hjow.swingwebpanel.html;

import org.duckdns.hjow.swingwebpanel.dom.Namespaces;

/** Enumerated link attribute states and the implemented link relation tokens. / 링크 열거 속성의 상태와 구현된 링크 관계 토큰. */
public final class LinkAttributeValues {
    /** Recognized preload and module preload destinations. / 인식하는 preload 및 modulepreload 목적. */
    private static final String[] DESTINATIONS = { "audioworklet", "fetch", "font", "image", "json", "paintworklet", "script",
        "serviceworker", "sharedworker", "style", "text", "track", "worker" };
    /** Referrer policies from the HTML reflection rules. / HTML 반영 규칙에 따른 참조 정책. */
    private static final String[] REFERRER_POLICIES = { "no-referrer", "no-referrer-when-downgrade", "origin",
        "origin-when-cross-origin", "same-origin", "strict-origin", "strict-origin-when-cross-origin", "unsafe-url" };
    /** Relations with a processing model implemented for link elements. / link 요소의 처리 모델이 구현된 관계. */
    private static final String[] LINK_RELATIONS = { "alternate", "icon", "prefetch", "preload", "stylesheet" };
    /** Relations supported by links that can perform navigation. / 이동할 수 있는 링크에서 지원하는 관계. */
    private static final String[] HYPERLINK_RELATIONS = { "noopener", "noreferrer", "opener" };

    /** Provides static attribute helpers only. / 정적 속성 해석에 사용한다. */
    private LinkAttributeValues() {
    }

    /** Normalizes a link's enumerated <code>as</code> value. / 링크의 열거 속성 as 값을 정규화한다.
     * @param raw author spelling or null / 작성자의 표기 또는 null
     * @return canonical keyword or the empty string / 표준 키워드 또는 빈 문자열 */
    public static String as(String raw) {
        return keyword(raw, DESTINATIONS, "");
    }

    /** Normalizes a referrer policy. / 참조 정책을 정규화한다.
     * @param raw author spelling or null / 작성자의 표기 또는 null
     * @return canonical policy or the empty string / 표준 정책 또는 빈 문자열 */
    public static String referrerPolicy(String raw) {
        return keyword(raw, REFERRER_POLICIES, "");
    }

    /** Normalizes a Fetch priority attribute. / Fetch 우선순위 속성을 정규화한다.
     * @param raw author spelling or null / 작성자의 표기 또는 null
     * @return canonical high, low or auto / 표준 high, low 또는 auto */
    public static String fetchPriority(String raw) {
        String lower = raw == null ? "" : Namespaces.asciiLower(raw);
        return "high".equals(lower) || "low".equals(lower) ? lower : "auto";
    }

    /** Checks a relList token against the owner element's supported relation set.
     * 소유 요소의 지원 관계 목록에 relList 토큰이 있는지 확인한다.
     * @param localName owner tag name / 소유 태그 이름
     * @param token relation token / 관계 토큰
     * @return true or false for a relation list with defined tokens, null otherwise / 지원 토큰을 정의한 관계 목록이면 true 또는 false. 그 외 null */
    public static Boolean supportsRelation(String localName, String token) {
        String[] options;
        if ("link".equals(localName)) {
            options = LINK_RELATIONS;
        } else if ("a".equals(localName) || "area".equals(localName) || "form".equals(localName)) {
            options = HYPERLINK_RELATIONS;
        } else {
            return null;
        }
        return Boolean.valueOf(keyword(token, options, null) != null);
    }

    /** Matches one canonical keyword with ASCII case folding. / ASCII 대소문자를 구분하지 않고 표준 키워드 하나를 비교한다.
     * @param raw original value / 원래 값
     * @param choices allowed tokens / 허용 토큰
     * @param fallback invalid or absent result / 잘못되거나 없을 때의 결과
     * @return canonical choice or fallback / 표준 선택 또는 대체 값 */
    private static String keyword(String raw, String[] choices, String fallback) {
        if (raw != null) {
            String lower = Namespaces.asciiLower(raw);
            // 변환한 값과 키워드를 공백 없이 그대로 비교한다.
            for (String choice : choices) {
                if (choice.equals(lower)) {
                    return choice;
                }
            }
        }
        return fallback;
    }
}
