package org.duckdns.hjow.swingwebpanel.net;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.duckdns.hjow.swingwebpanel.js.host.web.SubresourceIntegrity;

/** Enforced Content Security Policies of one response, evaluated separately.
 * 응답 하나의 적용 콘텐츠 보안 정책들을 각각 평가한다. */
public final class ContentSecurityPolicy {
    /** CSP scheme and optional host, port and path syntax. / CSP 스킴과 선택 호스트·포트·경로 문법. */
    private static final Pattern HOST = Pattern.compile("(?:([a-z][a-z0-9+.-]*)://)?(\\*|(?:\\*\\.)?[a-z0-9.-]+)"
            + "(?::(\\*|[0-9]+))?(/[^?#]*)?", Pattern.CASE_INSENSITIVE);
    /** The scheme of a scheme-source expression. / 스킴 소스 식의 스킴. */
    private static final Pattern SCHEME = Pattern.compile("[a-z][a-z0-9+.-]*:", Pattern.CASE_INSENSITIVE);
    /** Origin against which this policy interprets source expressions. / 이 정책의 소스 식을 해석하는 기준 오리진. */
    private final Origin origin;
    /** Parsed directives in each enforced policy, privately owned. / 독립적으로 보관한 적용 정책별 파싱 지시어. */
    private final List<Map<String, List<String>>> policies;

    /** Stores the protected origin and parsed policies. / 보호하는 오리진과 파싱한 정책을 보관한다.
     * @param origin protected origin / 보호 오리진
     * @param policies privately owned policies / 독립적으로 보관한 정책들 */
    private ContentSecurityPolicy(Origin origin, List<Map<String, List<String>>> policies) {
        this.origin = origin;
        this.policies = policies;
    }

    /** Parses all Content-Security-Policy fields and their comma-separated policies.
     * 모든 Content-Security-Policy 필드와 쉼표로 구분된 정책을 해석한다.
     * @param headers enforced fields in transmission order / 전송 순서의 적용 필드
     * @param originUrl protected document or information response address / 보호하는 문서 또는 정보 응답 주소
     * @return parsed policies or null for absent policies / 파싱한 정책. 없으면 null */
    public static ContentSecurityPolicy parse(List<String> headers, String originUrl) {
        List<Map<String, List<String>>> result = new ArrayList<Map<String, List<String>>>();
        // 각 헤더의 쉼표 구분 정책은 독립적으로 강제한다. 지시어 값의 공백은 ASCII 공백으로만 나눈다.
        for (String field : headers) {
            for (String serialized : field.split(",")) {
                Map<String, List<String>> directives = new LinkedHashMap<String, List<String>>();
                // 정책 안에 이름이 반복되면 처음 등장한 지시어만 보관한다.
                for (String entry : serialized.split(";")) {
                    String[] tokens = entry.trim().split("[ \t\f\r\n]+", 2);
                    String name = tokens[0].toLowerCase(Locale.ENGLISH);
                    if (name.matches("[a-z0-9-]+") && !directives.containsKey(name)) {
                        String value = tokens.length == 2 ? tokens[1] : "";
                        directives.put(name, Arrays.asList(value.split("[ \t\f\r\n]+")));
                    }
                }
                if (!directives.isEmpty()) {
                    result.add(directives);
                }
            }
        }
        return result.isEmpty() ? null : new ContentSecurityPolicy(Origin.of(originUrl), result);
    }

    /** Checks an address for the request's destination, including after origin or path changes.
     * 오리진이나 경로가 바뀐 뒤를 포함해 요청 목적에 대한 주소를 확인한다.
     * @param request resource request metadata / 리소스 요청 메타데이터
     * @param address address being checked / 검사하는 주소
     * @param redirected true after at least one redirect / 한 번 이상 리디렉션했으면 true
     * @return true when all enforced policies allow the address / 모든 적용 정책이 주소를 허용하면 true */
    public boolean permits(ResourceRequest request, String address, boolean redirected) {
        String directive = directive(request.getPurpose());
        if (directive == null) {
            return true;
        }
        UrlUtil.Parts target;
        try {
            target = UrlUtil.parse(UrlUtil.normalize(address));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
        if (target.scheme == null) {
            return false;
        }
        // 복수 정책 중 하나라도 리소스를 거부하면 전체 요청을 거부한다.
        for (Map<String, List<String>> policy : policies) {
            List<String> sources = sources(policy, directive);
            if (sources != null && !allows(sources, directive, request, address, target, redirected)) {
                return false;
            }
        }
        return true;
    }

    /** Tells whether an enforced policy explicitly controls embedding ancestors.
     * 적용 정책이 삽입 조상을 명시적으로 제어하는지 확인한다.
     * @return true when frame-ancestors is present / frame-ancestors가 있으면 true */
    boolean hasFrameAncestors() {
        // default-src를 대체 목록으로 적용하지 않고 명시된 지시어만 찾는다.
        for (Map<String, List<String>> policy : policies) {
            if (policy.containsKey("frame-ancestors")) {
                return true;
            }
        }
        return false;
    }

    /** Checks a nested container origin against every explicit frame-ancestors directive.
     * 중첩 컨테이너의 오리진을 모든 명시적 frame-ancestors 지시어와 대조한다.
     * @param ancestor origin of one active container document / 활성 컨테이너 문서 하나의 오리진
     * @return true when all enforced lists permit this origin / 모든 적용 목록이 오리진을 허용하면 true */
    boolean permitsFrameAncestor(Origin ancestor) {
        String address = ancestor.isOpaque() ? null : ancestor.serialize() + "/";
        UrlUtil.Parts target = address == null ? null : UrlUtil.parse(address);
        // 불투명 오리진은 소스 식과 일치하지 않으며 여러 정책은 모두 충족해야 한다.
        for (Map<String, List<String>> policy : policies) {
            List<String> expressions = policy.get("frame-ancestors");
            if (expressions != null && (target == null || !matchesAny(expressions, address, target, false))) {
                return false;
            }
        }
        return true;
    }

    /** Checks a response previously fetched or stored under different request policies.
     * 다른 요청 정책으로 가져왔거나 보관한 응답을 다시 검사한다.
     * @param request current request / 현재 요청
     * @param response existing response / 기존 응답
     * @return original response or a policy failure with no body / 원래 응답 또는 본문 없는 정책 실패 */
    public ResourceResponse checkResponse(ResourceRequest request, ResourceResponse response) {
        if (response.getFailureKind() != FailureKind.NONE) {
            return response;
        }
        if (permitsResponseAddress(request, response.getFinalUrl())) {
            return response;
        }
        return ResourceResponse.failure(request.getUrl(), FailureKind.BLOCKED_CONTENT_SECURITY_POLICY, "Blocked by Content Security Policy");
    }

    /** Checks the request and final response addresses without accessing a response body.
     * 응답 본문에 접근하지 않고 요청 및 최종 응답 주소를 검사한다.
     * @param request current request / 현재 요청
     * @param address effective response address / 유효 응답 주소
     * @return true if both addresses satisfy CSP / 두 주소가 CSP를 충족하면 true */
    public boolean permitsResponseAddress(ResourceRequest request, String address) {
        try {
            String first = UrlUtil.stripFragment(UrlUtil.normalize(request.getUrl()));
            String last = UrlUtil.stripFragment(UrlUtil.normalize(address));
            return permits(request, first, false) && permits(request, last, !first.equals(last));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    /** Tells whether scripts with different element metadata can have different access.
     * 스크립트 요소 메타데이터에 따라 접근 판정이 달라질 수 있는지 알려 준다.
     * @return true for a nonce or strict-dynamic rule / nonce 또는 strict-dynamic 규칙이면 true */
    public boolean dependsOnScriptMetadata() {
        // 각 정책의 스크립트 소스 목록에서 요소 메타데이터와 관련한 규칙을 찾는다.
        for (Map<String, List<String>> policy : policies) {
            List<String> selected = sources(policy, "script-src-elem");
            if (selected != null) {
                // nonce 및 파서 삽입 정보가 없이는 같은 모듈 요청을 안전하게 공유할 수 없다.
                for (String expression : selected) {
                    if (expression.regionMatches(true, 0, "'nonce-", 0, 7) || "'strict-dynamic'".equalsIgnoreCase(expression)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Maps supported Fetch destinations to their most specific directive.
     * 지원 Fetch 목적을 가장 구체적인 지시어에 연결한다.
     * @param purpose requested resource purpose / 요청 리소스 목적
     * @return directive name or null / 지시어 이름 또는 null */
    private static String directive(RequestPurpose purpose) {
        switch (purpose) {
        case SCRIPT:
        case SCRIPT_CORS:
        case MODULE:
            return "script-src-elem";
        case WORKER_MODULE:
            return "worker-src";
        case STYLESHEET:
        case STYLESHEET_CORS:
            return "style-src-elem";
        case IMAGE:
        case IMAGE_CORS:
            return "img-src";
        case FONT:
        case FONT_NO_CORS:
            return "font-src";
        case AUDIO:
        case TRACK:
        case TRACK_CORS:
            return "media-src";
        case XHR:
        case OTHER:
            return "connect-src";
        case PREFETCH:
        case PREFETCH_CORS:
            return "default-src";
        case FRAME:
            return "frame-src";
        case OBJECT:
            return "object-src";
        default:
            return null;
        }
    }

    /** Gets the first specified directive in this destination's fallback order.
     * 이 목적의 대체 순서에서 처음 지정된 지시어의 값을 읽는다.
     * @param policy directives in the policy / 정책의 지시어
     * @param name most specific directive / 가장 구체적인 지시어
     * @return first source list or null / 첫 소스 목록 또는 null */
    private static List<String> sources(Map<String, List<String>> policy, String name) {
        List<String> explicit = policy.get(name);
        if (explicit != null) {
            return explicit;
        }
        // elem용 지시어는 일반 script/style 목록으로, frame과 worker는 child 목록으로 내려간다.
        if ("script-src-elem".equals(name) || "style-src-elem".equals(name)) {
            explicit = policy.get(name.substring(0, name.length() - 5));
        } else if ("frame-src".equals(name) || "worker-src".equals(name)) {
            explicit = policy.get("child-src");
            if (explicit == null && "worker-src".equals(name)) {
                explicit = policy.get("script-src");
            }
        }
        return explicit == null ? policy.get("default-src") : explicit;
    }

    /** Applies nonce, hash and dynamic script rules, then matches source expressions.
     * nonce, 해시 및 동적 스크립트 규칙을 적용한 뒤 소스 식을 비교한다.
     * @param sources the selected source list / 선택한 소스 목록
     * @param directive effective destination directive / 실효 목적 지시어
     * @param request resource request metadata / 리소스 요청 메타데이터
     * @param address normalized target address for origin calculation / 오리진 계산용 대상 주소
     * @param target normalized and parsed target / 정규화해 파싱한 대상
     * @param redirected whether a redirect occurred / 리디렉션 발생 여부
     * @return true if the policy matches / 정책이 일치하면 true */
    private boolean allows(List<String> sources, String directive, ResourceRequest request, String address, UrlUtil.Parts target,
            boolean redirected) {
        boolean script = "script-src-elem".equals(directive);
        if ((script || "style-src-elem".equals(directive)) && matchesNonce(sources, request.getNonce())) {
            return true;
        }
        if (script) {
            if (SubresourceIntegrity.parse(request.getIntegrity()).matchesPolicyHashes(sources)) {
                return true;
            }
            // strict-dynamic은 파서 삽입 스크립트를 URL 목록으로 다시 허용하지 않는다.
            for (String expression : sources) {
                if ("'strict-dynamic'".equalsIgnoreCase(expression)) {
                    return !request.isParserInserted();
                }
            }
        }
        return matchesAny(sources, address, target, redirected);
    }

    /** Matches an address against the URL expressions of one source list.
     * 주소를 소스 목록 하나의 URL 식과 대조한다.
     * @param sources URL expressions / URL 식
     * @param address normalized URL / 정규화된 URL
     * @param target parsed normalized URL / 파싱한 정규 URL
     * @param redirected true after a redirect / 리디렉션 이후이면 true
     * @return true when an expression matches / 일치한 식이 있으면 true */
    private boolean matchesAny(List<String> sources, String address, UrlUtil.Parts target, boolean redirected) {
        // 'none'은 어떤 URL에도 일치하지 않는다. 다른 식이 있으면 그 식을 각각 검사한다.
        for (String expression : sources) {
            if (matches(expression, address, target, redirected)) {
                return true;
            }
        }
        return false;
    }

    /** Compares the nonce's base64 text to a nonce source with a case-insensitive prefix.
     * nonce의 Base64 문자열을 접두사 대소문자를 구분하지 않는 nonce 소스와 비교한다.
     * @param sources the selected source list / 선택한 소스 목록
     * @param nonce request nonce / 요청 nonce
     * @return true if the source list accepts the nonce / 소스 목록이 nonce를 허용하면 true */
    private static boolean matchesNonce(List<String> sources, String nonce) {
        if (nonce == null || !nonce.matches("[A-Za-z0-9+/_-]+={0,2}")) {
            return false;
        }
        // nonce- 접두사만 대소문자를 무시하고 실제 nonce 토큰은 정확히 비교한다.
        for (String source : sources) {
            if (source.regionMatches(true, 0, "'nonce-", 0, 7) && source.substring(7).equals(nonce + "'")) {
                return true;
            }
        }
        return false;
    }

    /** Matches scheme, self, wildcard or a host source. / 스킴, self, 와일드카드 또는 호스트 소스와 비교한다.
     * @param expression policy source expression / 정책의 소스 식
     * @param address target address for origin calculation / 오리진 계산용 대상 주소
     * @param target normalized, parsed target / 정규화해 파싱한 대상
     * @param redirected whether a redirect occurred / 리디렉션 발생 여부
     * @return true if the expression covers the target / 식이 대상을 허용하면 true */
    private boolean matches(String expression, String address, UrlUtil.Parts target, boolean redirected) {
        String scheme = target.scheme;
        if ("*".equals(expression)) {
            return "http".equals(scheme) || "https".equals(scheme) || scheme.equals(origin.getScheme());
        }
        if ("'self'".equalsIgnoreCase(expression)) {
            return matchesSelf(address, target);
        }
        if (SCHEME.matcher(expression).matches()) {
            return matchesScheme(expression.substring(0, expression.length() - 1).toLowerCase(Locale.ENGLISH), scheme);
        }
        Matcher pattern = HOST.matcher(expression);
        if (!pattern.matches() || !matchesHost(pattern.group(2).toLowerCase(Locale.ENGLISH), target.host)) {
            return false;
        }
        String expectedScheme = pattern.group(1);
        expectedScheme = expectedScheme == null ? origin.getScheme() : expectedScheme.toLowerCase(Locale.ENGLISH);
        String path = pattern.group(4);
        return matchesScheme(expectedScheme, scheme) && matchesPort(pattern.group(3), target)
                && (redirected || path == null || matchesPath(path, target.path));
    }

    /** Compares schemes, including the allowed insecure-to-secure upgrades.
     * 허용되는 비보안 스킴의 보안 스킴 승격을 포함해 스킴을 비교한다.
     * @param expected source scheme / 소스 스킴
     * @param actual URL scheme / URL 스킴
     * @return true for a match / 일치하면 true */
    private static boolean matchesScheme(String expected, String actual) {
        return actual.equals(expected) || "https".equals(actual) && "http".equals(expected)
                || "ws".equals(expected) && ("wss".equals(actual) || "http".equals(actual) || "https".equals(actual))
                || "wss".equals(expected) && "https".equals(actual);
    }

    /** Matches the protected origin and its permitted secure variants.
     * 보호 오리진 및 허용된 보안 변형을 비교한다.
     * @param address target address / 대상 주소
     * @param target parsed URL / 파싱한 URL
     * @return true for a match / 일치하면 true */
    private boolean matchesSelf(String address, UrlUtil.Parts target) {
        if ("blob".equals(target.scheme)) {
            return false;
        }
        if (origin.isSameOrigin(Origin.of(address))) {
            return true;
        }
        int port = UrlUtil.effectivePort(target);
        return target.host != null && target.host.equals(origin.getHost())
                && (port == origin.getPort() || port == UrlUtil.defaultPort(target.scheme) && origin.getPort() == UrlUtil.defaultPort(origin.getScheme()))
                && ("https".equals(target.scheme) || "wss".equals(target.scheme)
                        || "http".equals(origin.getScheme()) && ("http".equals(target.scheme) || "ws".equals(target.scheme)));
    }

    /** Compares a host source to a URL domain. / 호스트 소스를 URL 도메인과 비교한다.
     * @param expected source host or wildcard / 소스 호스트 또는 와일드카드
     * @param host URL host / URL 호스트
     * @return true for a match / 일치하면 true */
    private static boolean matchesHost(String expected, String host) {
        if (host == null || host.length() == 0 || host.startsWith("[") || host.matches("[0-9.]+")) {
            return false;
        }
        return "*".equals(expected) || expected.equals(host) || expected.startsWith("*.") && host.endsWith(expected.substring(1));
    }

    /** Compares an explicit, default or wildcard port. / 명시·기본·와일드카드 포트를 비교한다.
     * @param expected source port or null / 소스 포트 또는 null
     * @param target parsed URL / 파싱한 URL
     * @return true for a match / 일치하면 true */
    private static boolean matchesPort(String expected, UrlUtil.Parts target) {
        if (expected == null) {
            return target.port < 0;
        }
        if ("*".equals(expected)) {
            return true;
        }
        try {
            return Integer.parseInt(expected) == UrlUtil.effectivePort(target);
        } catch (NumberFormatException invalid) {
            return false;
        }
    }

    /** Compares percent-decoded URL path segments, using a trailing slash for a directory.
     * 퍼센트 인코딩을 푼 경로 부분을 비교하고 마지막 슬래시를 디렉터리로 해석한다.
     * @param expected policy path / 정책 경로
     * @param path target path / 대상 경로
     * @return true for a match / 일치하면 true */
    private static boolean matchesPath(String expected, String path) {
        if ("/".equals(expected) && path.length() == 0) {
            return true;
        }
        boolean directory = expected.endsWith("/");
        String[] left = expected.split("/", -1);
        String[] right = path.split("/", -1);
        if (left.length > right.length || !directory && left.length != right.length) {
            return false;
        }
        int count = directory ? left.length - 1 : left.length;
        try {
            // 구분 슬래시를 먼저 나누어 %2F가 다음 경로 부분을 가리키지 않게 한다.
            for (int i = 0; i < count; i++) {
                if (!UrlUtil.percentDecode(left[i]).equals(UrlUtil.percentDecode(right[i]))) {
                    return false;
                }
            }
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }
}
