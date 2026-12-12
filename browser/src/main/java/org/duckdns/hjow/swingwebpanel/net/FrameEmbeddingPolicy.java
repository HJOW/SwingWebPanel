package org.duckdns.hjow.swingwebpanel.net;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The final HTTP response's document embedding policy, evaluated against the active container chain.
 * 최종 HTTP 응답의 문서 삽입 정책을 활성 컨테이너 조상 목록과 대조한다. */
public final class FrameEmbeddingPolicy {
    /** The legacy X-Frame-Options outcomes when CSP does not control embedding. / CSP가 삽입을 제어하지 않을 때의 이전 X-Frame-Options 결과. */
    private enum Options {
        /** Allows embedding without an origin comparison. / 오리진 비교 없이 삽입을 허용한다. */
        ALLOW,
        /** Denies all nested embedding. / 중첩 삽입을 거부한다. */
        DENY,
        /** Requires each ancestor to be same-origin. / 모든 조상이 동일 오리진이어야 한다. */
        SAME_ORIGIN
    }

    /** No response restrictions. / 응답 제한 없음. */
    private static final FrameEmbeddingPolicy ALLOW = new FrameEmbeddingPolicy(null, null, null, Options.ALLOW);
    /** Policy origin used for the legacy same-origin comparison. / 이전 동일 오리진 비교에 사용할 정책 오리진. */
    private final Origin destination;
    /** CSP from the final response, with independent dispositions. / 강제·보고 전용을 구분한 최종 응답 CSP. */
    private final ContentSecurityPolicy contentSecurityPolicy;
    /** The protected response address used in embedding violation reports. / 삽입 정책 위반을 보고할 때 사용할 보호 응답 주소. */
    private final String responseUrl;
    /** Legacy option to use if there is no explicit CSP directive. / 명시적 CSP 지시어가 없을 때 사용할 이전 옵션. */
    private final Options options;

    /** Captures a response decision for later use by a browsing context.
     * 브라우징 문맥이 나중에 쓸 응답 판정을 보관한다.
     * @param destination response origin / 응답 오리진
     * @param contentSecurityPolicy final response CSP or null / 최종 응답 CSP 또는 null
     * @param responseUrl the protected response address / 보호 응답 주소
     * @param options effective legacy value / 실효 이전 옵션 */
    private FrameEmbeddingPolicy(Origin destination, ContentSecurityPolicy contentSecurityPolicy, String responseUrl, Options options) {
        this.destination = destination;
        this.contentSecurityPolicy = contentSecurityPolicy;
        this.responseUrl = responseUrl;
        this.options = options;
    }

    /** Reads Content-Security-Policy and X-Frame-Options from the final HTTP response.
     * 최종 HTTP 응답에서 Content-Security-Policy와 X-Frame-Options를 읽는다.
     * @param response final response including stored responses / 저장 응답을 포함한 최종 응답
     * @return immutable embedding policy / 불변 삽입 정책 */
    public static FrameEmbeddingPolicy from(ResourceResponse response) {
        String url = response.getFinalUrl();
        String scheme = UrlUtil.getScheme(url);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            return ALLOW;
        }
        ContentSecurityPolicy csp = ContentSecurityPolicy.parse(response.getHeaders("Content-Security-Policy"),
                response.getHeaders("Content-Security-Policy-Report-Only"), response.getHeaders("Reporting-Endpoints"), url);
        // 강제 frame-ancestors는 X-Frame-Options보다 우선한다. Report-Only는 강제 정책에 포함하지 않는다.
        if (csp != null && csp.hasFrameAncestors()) {
            return new FrameEmbeddingPolicy(null, csp, url, Options.ALLOW);
        }
        Options xfo = legacyOptions(response.getHeaders("X-Frame-Options"));
        return csp == null && xfo == Options.ALLOW ? ALLOW : new FrameEmbeddingPolicy(Origin.of(url), csp, url, xfo);
    }

    /** Checks every active ancestor of a proposed nested document. An empty list describes a top-level navigation.
     * 삽입할 문서의 모든 활성 조상을 검사한다. 빈 목록은 최상위 탐색이다.
     * @param ancestors parent through top-level container origins / 부모부터 최상위까지의 컨테이너 오리진
     * @return true when the response may be installed / 응답을 설치할 수 있으면 true */
    public boolean permits(List<Origin> ancestors) {
        return check(ancestors, null);
    }

    /** Checks whether embedding is permitted and offers violations to a response reporting listener.
     * 삽입 허용 여부를 확인하고 응답의 보고 리스너에 위반을 전달한다.
     * @param ancestors parent through top-level container origins / 부모부터 최상위까지의 컨테이너 오리진
     * @param listener the response reporting listener, or null / 응답 보고 리스너 또는 null
     * @return true when the response may be installed / 응답을 설치할 수 있으면 true */
    public boolean check(List<Origin> ancestors, ContentSecurityPolicy.ViolationListener listener) {
        if (ancestors.isEmpty()) {
            return true;
        }
        // 보고 전용 CSP도 확인한 뒤 강제 CSP와 이전 헤더의 실제 허용 결과를 적용한다.
        boolean cspAllows = contentSecurityPolicy == null || contentSecurityPolicy.checkFrameAncestors(ancestors, responseUrl, listener);
        if (!cspAllows || options == Options.DENY) {
            return false;
        }
        if (options == Options.SAME_ORIGIN) {
            // 직접 부모에서 최상위까지 모두 응답 오리진과 같아야 한다.
            for (Origin ancestor : ancestors) {
                if (!destination.isSameOrigin(ancestor)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Applies the HTML rules for repeated and conflicting X-Frame-Options values.
     * 중복되거나 충돌한 X-Frame-Options 값에 HTML 규칙을 적용한다.
     * @param fields response field values in order / 순서대로 받은 응답 필드 값
     * @return effective legacy rule / 실효 이전 규칙 */
    private static Options legacyOptions(List<String> fields) {
        Set<String> values = new LinkedHashSet<String>();
        // 각 필드를 쉼표로 나누고 대소문자만 다른 중복을 합친다.
        for (String field : fields) {
            appendValues(values, field);
        }
        if (values.contains("deny") || values.size() > 1 && (values.contains("sameorigin") || values.contains("allowall"))) {
            return Options.DENY;
        }
        return values.contains("sameorigin") ? Options.SAME_ORIGIN : Options.ALLOW;
    }

    /** Splits the field at unquoted commas, retaining invalid quoted values as distinct entries.
     * 따옴표 바깥 쉼표에서 필드를 나누고 유효하지 않은 인용 값도 별도 항목으로 남긴다.
     * @param values accumulated normalized values / 정규화한 누적 값
     * @param field one field value / 필드 값 하나 */
    private static void appendValues(Set<String> values, String field) {
        int start = 0;
        boolean quoted = false;
        // 인용 문자열에 포함된 쉼표나 이스케이프된 따옴표는 구분자가 될 수 없다.
        for (int i = 0; i < field.length(); i++) {
            char ch = field.charAt(i);
            if (quoted && ch == '\\') {
                i++;
            } else if (ch == '"') {
                quoted = !quoted;
            } else if (!quoted && ch == ',') {
                values.add(field.substring(start, i).trim().toLowerCase(Locale.ENGLISH));
                start = i + 1;
            }
        }
        values.add(field.substring(start).trim().toLowerCase(Locale.ENGLISH));
    }
}
