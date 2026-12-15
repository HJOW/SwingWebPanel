package org.duckdns.hjow.swingwebpanel.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** An HTTP Link preload and its first parameters, parsed as in RFC 8288 Appendix B.
 * RFC 8288 부록 B에 따라 읽은 HTTP Link 선행 요청과 처음 나타난 매개변수. */
final class HttpLinkPreload {
    /** Upper bound on accepted hints from one response, consistent with the document preload cache. / 응답 하나에서 받아들이는 힌트 상한. 문서 선행 캐시와 같다. */
    private static final int MAX_HINTS = 128;
    /** Resolved link target, relative to the HTTP response address. / HTTP 응답 주소에 상대적으로 해석한 링크 대상. */
    final String address;
    /** Link parameters retained privately. / 내부에 보관하는 링크 매개변수. */
    private final Map<String, String> attributes;

    /** Stores a parsed header declaration. / 파싱한 헤더 선언을 보관한다.
     * @param address resolved address / 해석한 주소
     * @param attributes ordered link parameters / 순서대로 읽은 링크 매개변수 */
    private HttpLinkPreload(String address, Map<String, String> attributes) {
        this.address = address;
        this.attributes = attributes;
    }

    /** Reads a first-occurrence link parameter. / 처음 나타난 링크 매개변수를 읽는다.
     * @param name lowercase parameter name / 소문자 매개변수 이름
     * @return the value or null / 값 또는 null */
    String get(String name) {
        return attributes.get(name);
    }

    /** Tests for a relation token in this declaration. / 이 선언에 관계 토큰이 있는지 검사한다. */
    boolean hasRelation(String relation) {
        // 대소문자를 무시하고 완전한 관계 토큰을 찾는다.
        for (String token : ExternalLink.tokens(get("rel"))) {
            if (relation.equalsIgnoreCase(token)) {
                return true;
            }
        }
        return false;
    }

    /** Extracts preload declarations from final response header fields. / 최종 응답 헤더 필드에서 선행 선언을 추출한다.
     * @param fields all Link header fields / 모든 Link 헤더 필드
     * @param responseUrl effective HTTP response address / 유효 HTTP 응답 주소
     * @return immutable preload list / 불변 선행 요청 목록 */
    static List<HttpLinkPreload> parse(List<String> fields, String responseUrl) {
        if (fields.isEmpty()) {
            return Collections.emptyList();
        }
        List<HttpLinkPreload> result = new ArrayList<HttpLinkPreload>();
        // 필드마다 쉼표, 인용 문자열과 URI 경계에 따라 링크를 차례로 읽는다.
        for (String field : fields) {
            Cursor cursor = new Cursor(field);
            // 필드의 유효한 링크를 응답 전체 상한에 도달할 때까지 확인한다.
            while (result.size() < MAX_HINTS && cursor.nextLink()) {
                Map<String, String> attrs = cursor.attributes;
                if (attrs.containsKey("anchor") || !supported(attrs.get("rel")) || cursor.target.length() == 0) {
                    continue;
                }
                String address;
                try {
                    address = UrlUtil.resolve(responseUrl, cursor.target);
                } catch (IllegalArgumentException invalid) {
                    continue;
                }
                result.add(new HttpLinkPreload(address, attrs));
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Checks a relation token without confusing it with a substring. / 부분 문자열과 혼동하지 않고 링크 관계 토큰을 확인한다.
     * @param rel relation parameter value / 관계 매개변수 값
     * @return true for a preload relation / 선행 관계이면 true */
    private static boolean supported(String rel) {
        // 연결 힌트 및 preload 관계 인식은 나머지 매개변수 해석과 독립적으로 수행한다.
        for (String token : ExternalLink.tokens(rel)) {
            if ("preload".equalsIgnoreCase(token) || "dns-prefetch".equalsIgnoreCase(token) || "preconnect".equalsIgnoreCase(token)) {
                return true;
            }
        }
        return false;
    }

    /** Cursor for ordered fields and quote-aware parameters. / 필드 순서와 인용 문자열을 처리하는 커서. */
    private static final class Cursor {
        /** Header field value. / 헤더 필드 값. */
        private final String field;
        /** Current read position. / 현재 읽기 위치. */
        private int offset;
        /** Most recently parsed target. / 마지막으로 파싱한 대상. */
        String target;
        /** Most recently parsed parameters. / 마지막으로 파싱한 매개변수. */
        Map<String, String> attributes;

        /** Creates a cursor for a single field. / 필드 하나의 커서를 만든다.
         * @param field header field value / 헤더 필드 값 */
        Cursor(String field) {
            this.field = field;
        }

        /** Parses one link value, consuming its separator. / 링크 값 하나와 뒤의 구분자를 읽는다.
         * @return true when a link was parsed / 링크를 파싱했으면 true */
        boolean nextLink() {
            skipOws();
            // HTTP 목록 구분자 사이의 빈 항목은 무시한다.
            while (peek() == ',') {
                offset++;
                skipOws();
            }
            if (peek() != '<') {
                return false;
            }
            int end = field.indexOf('>', ++offset);
            if (end < 0) {
                return false;
            }
            target = field.substring(offset, end);
            offset = end + 1;
            attributes = new LinkedHashMap<String, String>();
            skipOws();
            // 매개변수 이름은 대소문자 구분 없이 처음 나타난 값을 쓴다.
            while (peek() == ';') {
                offset++;
                skipOws();
                int start = offset;
                // 이름의 첫 공백 또는 구분자까지 읽는다.
                while (offset < field.length() && !isOws(peek()) && peek() != '=' && peek() != ';' && peek() != ',') {
                    offset++;
                }
                String name = field.substring(start, offset).toLowerCase(Locale.ENGLISH);
                skipOws();
                String value = "";
                if (peek() == '=') {
                    offset++;
                    skipOws();
                    value = parameterValue();
                    if (value == null) {
                        return false;
                    }
                }
                if (name.length() != 0 && !attributes.containsKey(name)) {
                    attributes.put(name, value);
                }
                skipOws();
            }
            return offset == field.length() || peek() == ',';
        }

        /** Reads a parameter value with quoted-pair handling. / quoted-pair를 처리해 매개변수 값을 읽는다.
         * @return decoded parameter, or null for an unterminated quote / 디코딩한 값. 인용이 닫히지 않으면 null */
        private String parameterValue() {
            if (peek() != '"') {
                int start = offset;
                // 인용하지 않은 값은 다음 매개변수나 링크 앞에서 끝난다.
                while (offset < field.length() && peek() != ';' && peek() != ',') {
                    offset++;
                }
                return field.substring(start, offset).trim();
            }
            offset++;
            StringBuilder value = new StringBuilder();
            // 인용 문자열의 쉼표와 세미콜론은 값에 남기고 역슬래시는 바로 뒤 문자만 이스케이프한다.
            while (offset < field.length()) {
                char c = field.charAt(offset++);
                if (c == '"') {
                    return value.toString();
                }
                if (c == '\\' && offset < field.length()) {
                    c = field.charAt(offset++);
                }
                value.append(c);
            }
            return null;
        }

        /** Checks RFC optional whitespace. / RFC 선택 공백인지 확인한다.
         * @param c input character / 입력 문자
         * @return true for SP or HTAB / SP 또는 HTAB이면 true */
        private static boolean isOws(char c) {
            return c == ' ' || c == '\t';
        }

        /** Skips optional HTTP whitespace. / 선택 HTTP 공백을 건너뛴다. */
        private void skipOws() {
            // 스페이스와 가로 탭만 건너뛴다.
            while (isOws(peek())) {
                offset++;
            }
        }

        /** Looks ahead without advancing. / 위치를 옮기지 않고 다음 문자를 본다.
         * @return next character or zero at end / 다음 문자. 끝이면 0 */
        private char peek() {
            return offset == field.length() ? 0 : field.charAt(offset);
        }
    }
}
