package org.duckdns.hjow.swingwebpanel.net;

import java.util.List;
import java.util.Locale;

/** Parses referrer policies and selects the Referer value for a request hop. / 참조 정책을 해석해 요청 구간의 Referer 값을 선택한다. */
public final class ReferrerPolicy {
    /** The supported policy keywords. / 지원하는 정책 키워드. */
    private static final String[] KEYWORDS = { "no-referrer", "no-referrer-when-downgrade", "origin", "origin-when-cross-origin",
        "same-origin", "strict-origin", "strict-origin-when-cross-origin", "unsafe-url" };

    /** Only static operations are available. / 정적 연산만 제공한다. */
    private ReferrerPolicy() {
    }

    /** Normalizes a policy keyword. / 정책 키워드를 정규화한다.
     * @param raw attribute or header token / 속성 또는 헤더의 토큰
     * @return supported policy or the empty string / 지원하는 정책 또는 빈 문자열 */
    public static String keyword(String raw) {
        String value = raw == null ? "" : raw.toLowerCase(Locale.ENGLISH);
        // 정규화한 토큰을 지원 정책 목록과 대조한다.
        for (String candidate : KEYWORDS) {
            if (candidate.equals(value)) {
                return candidate;
            }
        }
        return "";
    }

    /** Parses the last supported policy in the response header list. / 응답 헤더 목록에서 마지막 지원 정책을 해석한다.
     * @param fields field values in arrival order or null / 도착 순서대로 나열한 필드 값 또는 null
     * @return the selected keyword or the empty string / 선택한 키워드 또는 빈 문자열 */
    public static String fromHeaders(List<String> fields) {
        String policy = "";
        if (fields != null) {
            // 여러 필드와 쉼표 목록에서 알 수 없는 토큰은 넘기고 마지막 유효한 정책을 보존한다.
            for (String field : fields) {
                for (String token : field.split(",")) {
                    String candidate = keyword(token.trim());
                    if (candidate.length() != 0) {
                        policy = candidate;
                    }
                }
            }
        }
        return policy;
    }

    /** Returns the origin referrer for a non-opaque web origin. / 불투명하지 않은 웹 오리진의 참조 주소를 반환한다.
     * @param origin source origin / 출발 오리진
     * @return trailing-slash origin URL or null / 슬래시로 끝나는 오리진 주소 또는 null */
    public static String originReferrer(Origin origin) {
        return origin.isOpaque() || UrlUtil.SCHEME_CLASSPATH.equals(origin.getScheme()) || UrlUtil.SCHEME_FILE.equals(origin.getScheme())
                ? null : origin.serialize() + "/";
    }

    /** Applies a referrer policy to already validated source forms. / 검증한 출발 주소에 참조 정책을 적용한다.
     * @param policy normalized policy keyword, empty for the default / 정규화한 정책 키워드. 빈 문자열이면 기본값
     * @param full full source address / 전체 출발 주소
     * @param origin origin-only address / 오리진 주소
     * @param same whether the destination is same-origin / 목적지가 동일 오리진인지 여부
     * @param downgrade whether the destination downgrades transport / 목적지에서 전송 보안이 낮아지는지 여부
     * @return selected referrer or null / 선택한 참조 주소 또는 null */
    public static String select(String policy, String full, String origin, boolean same, boolean downgrade) {
        if ("no-referrer".equals(policy)) {
            return null;
        } else if ("origin".equals(policy)) {
            return origin;
        } else if ("same-origin".equals(policy)) {
            return same ? full : null;
        } else if ("origin-when-cross-origin".equals(policy)) {
            return same ? full : origin;
        } else if ("strict-origin".equals(policy)) {
            return downgrade ? null : origin;
        } else if ("no-referrer-when-downgrade".equals(policy)) {
            return downgrade ? null : full;
        } else if ("unsafe-url".equals(policy)) {
            return full;
        }
        return same ? full : (downgrade ? null : origin);
    }

    /** Computes the HTTP Referer for a hop, removing credentials and fragments.
     * 자격 증명과 프래그먼트를 제거해 구간의 HTTP Referer를 계산한다.
     * @param source referrer address or null / 참조 주소 또는 null
     * @param target hop address / 구간 주소
     * @param policy selected policy, null for legacy requests / 선택한 정책. 기존 요청은 null
     * @return header value or null / 헤더 값 또는 null */
    static String forRequest(String source, String target, String policy) {
        SchemePolicy.Kind kind = SchemePolicy.classify(source);
        if (kind != SchemePolicy.Kind.HTTP && kind != SchemePolicy.Kind.HTTPS) {
            return null;
        }
        boolean downgrade = kind == SchemePolicy.Kind.HTTPS && target.startsWith("http:");
        try {
            UrlUtil.Parts parsed = UrlUtil.parse(UrlUtil.normalize(source));
            String full = UrlUtil.toString(new UrlUtil.Parts(parsed.scheme, parsed.hasAuthority, null, parsed.host, parsed.port,
                    parsed.path, parsed.query, null));
            if (policy == null) {
                return downgrade ? null : full;
            }
            Origin origin = Origin.of(full);
            return select(policy, full, originReferrer(origin), origin.isSameOrigin(Origin.of(target)), downgrade);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
