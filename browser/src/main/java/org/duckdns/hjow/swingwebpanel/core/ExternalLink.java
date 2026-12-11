package org.duckdns.hjow.swingwebpanel.core;

import java.util.regex.Pattern;
import org.duckdns.hjow.swingwebpanel.css.media.MediaEnvironment;
import org.duckdns.hjow.swingwebpanel.css.media.MediaQueryList;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Reads common HTML external resource link attributes. / HTML 외부 리소스 링크의 공통 속성을 읽는다. */
final class ExternalLink {
    /** ASCII space, tab, LF, FF and CR separate HTML tokens. / HTML 토큰은 ASCII 공백, 탭, LF, FF, CR로 나뉜다. */
    private static final Pattern SPACES = Pattern.compile("[ \t\n\f\r]+");

    /** Attribute parsing only. / 정적 속성 파싱에 사용한다. */
    private ExternalLink() {
    }

    /** Splits a space-separated attribute. / 공백으로 구분된 속성을 나눈다.
     * @param value attribute value or null / 속성 값 또는 null
     * @return tokens, possibly including an initial empty token / 처음 빈 토큰이 있을 수 있는 토큰 배열 */
    static String[] tokens(String value) {
        return value == null ? new String[0] : SPACES.split(value);
    }

    /** Tests for a case-insensitive link relation. / 대소문자를 구분하지 않고 링크 관계를 확인한다.
     * @param link HTML link / HTML link
     * @param relation relation keyword / 관계 키워드
     * @return true if present / 있으면 true */
    static boolean hasRelation(Element link, String relation) {
        // 공백으로 구분된 각 토큰을 확인한다.
        for (String token : tokens(link.getAttribute("rel"))) {
            if (relation.equalsIgnoreCase(token)) {
                return true;
            }
        }
        return false;
    }

    /** Tests the current media against the link's media attribute. / 현재 미디어와 링크의 media 속성을 비교한다.
     * @param link HTML link / HTML link
     * @param environment current media environment / 현재 미디어 환경
     * @return true if applicable / 적용되면 true */
    static boolean matchesMedia(Element link, MediaEnvironment environment) {
        String media = link.getAttribute("media");
        return media == null || MediaQueryList.parse(media).matches(environment);
    }

    /** Resolves a nonempty link URL against the document base. / 비어 있지 않은 링크 주소를 문서 기준 URL에 대해 해석한다.
     * @param link HTML link / HTML link
     * @param base document base URL / 문서 기준 URL
     * @return absolute address or null / 절대 주소 또는 null */
    static String address(Element link, String base) {
        return address(link.getAttribute("href"), base);
    }

    /** Resolves a selected resource reference. / 선택한 리소스 참조를 해석한다.
     * @param href raw address / 원본 주소
     * @param base document base URL / 문서 기준 URL
     * @return absolute address or null / 절대 주소 또는 null */
    static String address(String href, String base) {
        if (href == null || href.trim().length() == 0) {
            return null;
        }
        try {
            return UrlUtil.resolve(base, href.trim());
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    /** Reads the optional CORS settings attribute. / 선택 CORS 설정 속성을 읽는다.
     * @param link HTML external resource link / HTML 외부 리소스 링크
     * @return credentials mode attribute state, or null when absent / 자격 증명 모드의 속성 상태. 속성이 없으면 null */
    static String cors(Element link) {
        String value = link.getAttribute("crossorigin");
        return value == null ? null : "use-credentials".equalsIgnoreCase(value) ? "use-credentials" : "anonymous";
    }
}
