package org.duckdns.hjow.swingwebpanel.net;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.duckdns.hjow.swingwebpanel.js.host.web.SubresourceIntegrity;

/** Content Security Policies of one response, evaluated independently of one another.
 * 응답 하나의 콘텐츠 보안 정책들을 서로 독립적으로 평가한다. */
public final class ContentSecurityPolicy {
    /** CSP scheme and optional host, port and path syntax. / CSP 스킴과 선택 호스트·포트·경로 문법. */
    private static final Pattern HOST = Pattern.compile("(?:([a-z][a-z0-9+.-]*)://)?(\\*|(?:\\*\\.)?[a-z0-9.-]+)"
            + "(?::(\\*|[0-9]+))?(/[^?#]*)?", Pattern.CASE_INSENSITIVE);
    /** The scheme of a scheme-source expression. / 스킴 소스 식의 스킴. */
    private static final Pattern SCHEME = Pattern.compile("[a-z][a-z0-9+.-]*:", Pattern.CASE_INSENSITIVE);
    /** Syntax of a CSP nonce-source expression. / CSP nonce-source 식의 문법. */
    private static final Pattern NONCE_SOURCE = Pattern.compile("'nonce-[a-z0-9+/_-]+={0,2}'", Pattern.CASE_INSENSITIVE);
    /** Syntax and captures for an inline digest expression. / 인라인 다이제스트 식의 문법과 캡처. */
    private static final Pattern HASH_SOURCE = Pattern.compile("'(sha256|sha384|sha512)-([a-z0-9+/_-]+={0,2})'", Pattern.CASE_INSENSITIVE);
    /** Source-list directives enforced by the browser. / 브라우저가 강제하는 소스 목록 지시어. */
    private static final List<String> HOST_DIRECTIVES = Arrays.asList("default-src", "child-src", "connect-src", "font-src",
            "frame-src", "frame-ancestors", "img-src", "media-src", "object-src", "script-src", "script-src-elem",
            "script-src-attr", "style-src", "style-src-elem", "style-src-attr", "worker-src");
    /** Keywords understood by the source-list evaluator. / 소스 목록 판정기가 처리하는 키워드. */
    private static final List<String> SOURCE_KEYWORDS = Arrays.asList("'none'", "'self'", "'unsafe-inline'", "'unsafe-eval'",
            "'unsafe-hashes'", "'strict-dynamic'", "'report-sample'");
    /** Origin against which this policy interprets source expressions. / 이 정책의 소스 식을 해석하는 기준 오리진. */
    private final Origin origin;
    /** Policies in response order within each disposition. / 처분별 응답 순서의 정책 목록. */
    private final List<Policy> policies;
    /** Whether the response included a parsed enforced policy. / 응답에 파싱된 강제 정책이 있었는지 여부. */
    private final boolean hasEnforcedPolicy;
    /** Response endpoint dictionary available to later meta policies. / 나중에 추가하는 meta 정책이 쓸 응답의 목적지 사전. */
    private final Map<String, String> reportingEndpoints;

    /** A serialized response policy with its parsed directives and disposition. / 응답 정책 문자열, 파싱된 지시어 및 처분이다. */
    private static final class Policy {
        /** Serialized header policy. / 정책 헤더의 문자열. */
        private final String serialized;
        /** Parsed source lists and other directive values. / 파싱된 소스 목록과 그 밖의 지시어 값. */
        private final Map<String, List<String>> directives;
        /** True when a violation is reported only. / 보고 전용 정책이면 true. */
        private final boolean reportOnly;
        /** Response address against which the reporting destinations were resolved. / 보고 목적지를 해석한 기준 응답 주소. */
        private final String protectedAddress;
        /** Origin for a host-supplied policy, or null for an author policy. / 호스트 정책 오리진. 작성자 정책이면 null이다. */
        private final Origin hostOrigin;
        /** Whether this policy uses Reporting API delivery. / Reporting API 전송을 사용하는지 여부. */
        private final boolean reportTo;
        /** Resolved report destination addresses. / 해석한 보고 목적지 주소. */
        private final List<String> reportEndpoints;

        /** Keeps the policy's original text and interpreted values. / 정책 원문과 해석 결과를 보관한다.
         * @param serialized serialized policy / 정책 원문
         * @param directives the privately owned directives / 전용 지시어 목록
         * @param reportOnly true for a report-only policy / 보고 전용 정책이면 true
         * @param protectedAddress response address used to resolve reporting endpoints / 보고 목적지를 해석할 응답 주소
         * @param reportingEndpoints Reporting-Endpoints groups from the response / 응답의 Reporting-Endpoints 그룹 */
        Policy(String serialized, Map<String, List<String>> directives, boolean reportOnly, String protectedAddress,
                Map<String, String> reportingEndpoints) {
            this(serialized, directives, reportOnly, protectedAddress, reportingEndpoints, null);
        }

        /** Builds a policy with its optional host origin. / 선택적인 호스트 오리진으로 정책을 구성한다.
         * @param serialized policy text / 정책 문자열
         * @param directives parsed directive map / 파싱한 지시어 맵
         * @param reportOnly report-only disposition / 보고 전용 여부
         * @param protectedAddress protected resource URL / 보호하는 리소스 주소
         * @param reportingEndpoints available reporting groups / 사용 가능한 보고 그룹
         * @param hostOrigin origin for a host policy or null / 호스트 정책의 오리진 또는 null */
        Policy(String serialized, Map<String, List<String>> directives, boolean reportOnly, String protectedAddress,
                Map<String, String> reportingEndpoints, Origin hostOrigin) {
            this.serialized = serialized;
            this.directives = directives;
            this.reportOnly = reportOnly;
            this.protectedAddress = protectedAddress;
            this.hostOrigin = hostOrigin;
            List<String> group = directives.get("report-to");
            reportTo = group != null;
            reportEndpoints = reportTo ? namedEndpoint(group, reportingEndpoints) : legacyEndpoints(directives.get("report-uri"), protectedAddress);
        }
    }

    /** Resolves the Reporting API group selected by the report-to directive.
     * report-to 지시어가 선택한 Reporting API 그룹을 해석한다.
     * @param directive directive tokens / 지시어 토큰들
     * @param reportingEndpoints response endpoint dictionary / 응답 목적지 사전
     * @return the selected address, if the group exists / 그룹이 있다면 선택한 주소를 담은 목록 */
    private static List<String> namedEndpoint(List<String> directive, Map<String, String> reportingEndpoints) {
        String endpoint = reportingEndpoints.get(directive.get(0));
        return endpoint == null ? Collections.<String>emptyList() : Collections.singletonList(endpoint);
    }

    /** Resolves and de-duplicates policy URLs from the legacy report-uri directive.
     * 이전 report-uri 지시어의 정책 URL을 해석하고 중복을 제거한다.
     * @param directive directive tokens or null / 지시어 토큰들 또는 null
     * @param protectedAddress relative address base / 상대 주소 기준
     * @return eligible endpoints in policy order / 정책 순서의 허용 목적지 */
    private static List<String> legacyEndpoints(List<String> directive, String protectedAddress) {
        if (directive == null) {
            return Collections.emptyList();
        }
        Set<String> endpoints = new LinkedHashSet<String>();
        // 같은 목적지 주소를 중복 전송하지 않는다.
        for (String token : directive) {
            String endpoint = CspReportingEndpoints.resolve(protectedAddress, token, false);
            if (endpoint != null) {
                endpoints.add(endpoint);
            }
        }
        return Collections.unmodifiableList(new ArrayList<String>(endpoints));
    }

    /** Details of a single policy's violation, suitable for delivery by a document. / 문서에서 전달할 정책 하나의 위반 내용이다. */
    public static final class Violation {
        /** The policy responsible for this violation. / 위반 결과를 만든 정책. */
        private final Policy policy;
        /** The effective directive name. / 실효 지시어 이름. */
        private final String directive;
        /** The URL or fixed name of the blocked operation. / 차단 동작의 URL 또는 정해진 이름. */
        private final String resource;
        /** The explicitly permitted source sample. / 명시적으로 허용한 원문 발췌. */
        private final String sample;

        /** Captures policy metadata and the source sample allowed by its effective source list.
         * 정책 정보와 실효 소스 목록에서 허용한 원문 발췌를 보관한다.
         * @param policy policy responsible for the violation / 위반 결과를 만든 정책
         * @param directive effective directive / 실효 지시어
         * @param resource URL or name of the blocked operation / 차단 동작의 URL 또는 이름
         * @param sources effective source list / 실효 소스 목록
         * @param source source eligible for sampling, or null / 원문 발췌 대상 또는 null */
        Violation(Policy policy, String directive, String resource, List<String> sources, String source) {
            this.policy = policy;
            this.directive = directive;
            this.resource = resource;
            this.sample = source != null && includes(sources, "'report-sample'")
                    ? source.substring(0, source.offsetByCodePoints(0, Math.min(40, source.codePointCount(0, source.length())))) : "";
        }

        /** Returns the violated policy as received, excluding surrounding header whitespace. / 앞뒤 헤더 공백을 빼고 받은 정책 문자열을 반환한다.
         * @return serialized policy / 직렬화한 정책 */
        public String getOriginalPolicy() {
            return policy.serialized;
        }

        /** Returns the effective directive that would block the operation. / 동작을 막는 실효 지시어를 반환한다.
         * @return directive name / 지시어 이름 */
        public String getEffectiveDirective() {
            return directive;
        }

        /** Returns the URL or fixed name identifying the blocked operation. / 차단한 동작을 나타내는 URL 또는 정해진 이름을 반환한다.
         * @return resource identifier / 리소스 식별자 */
        public String getResource() {
            return resource;
        }

        /** Returns the allowed sample of the source. / 허용된 원문 발췌를 반환한다.
         * @return sample or an empty string / 발췌 또는 빈 문자열 */
        public String getSample() {
            return sample;
        }

        /** Returns whether the policy only reports this violation. / 위반한 정책이 보고 전용인지 확인한다.
         * @return true for a report-only policy / 보고 전용 정책이면 true */
        public boolean isReportOnly() {
            return policy.reportOnly;
        }

        /** Returns the response address used to resolve and scope reporting. / 보고 목적지 해석과 범위 선택에 사용할 응답 주소를 반환한다.
         * @return the protected response address / 보호받는 응답 주소 */
        public String getProtectedAddress() {
            return policy.protectedAddress;
        }

        /** Tells whether the policy uses Reporting API delivery instead of the legacy format. / 정책이 Reporting API 전송을 사용하는지 확인한다.
         * @return true for Reporting API delivery / Reporting API 전송이면 true */
        public boolean usesReportingApi() {
            return policy.reportTo;
        }

        /** Returns the immutable list of eligible report destinations. / 보고할 수 있는 목적지의 불변 목록을 반환한다.
         * @return eligible report endpoints / 허용 보고 목적지 */
        public List<String> getReportEndpoints() {
            return policy.reportEndpoints;
        }

        /** Returns a stable key for transport state local to this origin policy.
         * 이 정책에 한정된 전송 상태에 쓸 동일 키를 반환한다.
         * @return the policy identity / 정책의 동일성 키 */
        Object reportingScope() {
            return policy;
        }
    }

    /** Receives a violation for each applicable policy, including report-only policies.
     * 보고 전용 정책을 포함해 적용 가능한 정책 각각의 위반을 받는다. */
    public interface ViolationListener {
        /** Receives the violation of one policy. / 정책 하나의 위반을 받는다.
         * @param violation the policy's violation / 정책 위반 */
        void violated(Violation violation);
    }

    /** Connects each inline behavior to its effective Content Security Policy directive.
     * 인라인 동작마다 실효 콘텐츠 보안 정책 지시어를 연결한다. */
    public enum InlineType {
        /** The text of a classic or module script element. / 일반·모듈 스크립트 요소의 텍스트. */
        SCRIPT_ELEMENT("script-src-elem", true, true),
        /** A JavaScript event content attribute. / JavaScript 이벤트 콘텐츠 속성. */
        SCRIPT_ATTRIBUTE("script-src-attr", true, false),
        /** Executable text carried by a javascript URL. / javascript URL의 실행 텍스트. */
        SCRIPT_NAVIGATION("script-src-elem", true, false),
        /** An inline style sheet element. / 인라인 스타일시트 요소. */
        STYLE_ELEMENT("style-src-elem", false, true),
        /** CSS in a style content attribute. / style 콘텐츠 속성의 CSS. */
        STYLE_ATTRIBUTE("style-src-attr", false, false);

        /** The most specific source directive. / 가장 구체적인 소스 지시어. */
        private final String directive;
        /** True for behavior that can execute JavaScript. / JavaScript를 실행할 수 있는 동작이면 true. */
        private final boolean script;
        /** Whether the policy accepts a nonce or bare hash for the element. / 요소에 nonce 또는 단독 해시를 허용하는지 여부. */
        private final boolean element;

        /** Associates the effective directive and inline matching rules.
         * 실효 지시어와 인라인 비교 규칙을 연결한다.
         * @param directive the most specific directive / 가장 구체적인 지시어
         * @param script true for JavaScript behavior / JavaScript 동작이면 true
         * @param element true for element text / 요소 텍스트이면 true */
        InlineType(String directive, boolean script, boolean element) {
            this.directive = directive;
            this.script = script;
            this.element = element;
        }
    }

    /** Stores the protected origin and parsed policies. / 보호하는 오리진과 파싱한 정책을 보관한다.
     * @param origin protected origin / 보호 오리진
     * @param policies privately owned policies / 독립적으로 보관한 정책들
     * @param hasEnforcedPolicy whether an enforced policy was parsed / 강제 정책이 파싱됐는지 여부
     * @param reportingEndpoints response endpoint dictionary / 응답 목적지 사전 */
    private ContentSecurityPolicy(Origin origin, List<Policy> policies, boolean hasEnforcedPolicy, Map<String, String> reportingEndpoints) {
        this.origin = origin;
        this.policies = policies;
        this.hasEnforcedPolicy = hasEnforcedPolicy;
        this.reportingEndpoints = reportingEndpoints;
    }

    /** Parses all Content-Security-Policy fields and their comma-separated policies.
     * 모든 Content-Security-Policy 필드와 쉼표로 구분된 정책을 해석한다.
     * @param headers enforced fields in transmission order / 전송 순서의 적용 필드
     * @param originUrl protected document or information response address / 보호하는 문서 또는 정보 응답 주소
     * @return parsed policies or null for absent policies / 파싱한 정책. 없으면 null */
    public static ContentSecurityPolicy parse(List<String> headers, String originUrl) {
        return parse(headers, Collections.<String>emptyList(), originUrl);
    }

    /** Parses the enforced and report-only fields of one response.
     * 응답 하나의 강제 정책 및 보고 전용 정책 필드를 파싱한다.
     * @param enforced Content-Security-Policy fields / 강제 정책 헤더 필드
     * @param reported Content-Security-Policy-Report-Only fields / 보고 전용 정책 헤더 필드
     * @param originUrl protected response address / 보호하는 응답 주소
     * @return parsed policies or null for absent policies / 파싱한 정책. 없으면 null */
    public static ContentSecurityPolicy parse(List<String> enforced, List<String> reported, String originUrl) {
        return parse(enforced, reported, Collections.<String>emptyList(), originUrl);
    }

    /** Parses response policies with their Reporting-Endpoints header fields.
     * Reporting-Endpoints 헤더 필드와 함께 응답 정책을 파싱한다.
     * @param enforced Content-Security-Policy fields / 강제 정책 헤더 필드
     * @param reported Content-Security-Policy-Report-Only fields / 보고 전용 정책 헤더 필드
     * @param endpoints Reporting-Endpoints fields / Reporting-Endpoints 헤더 필드
     * @param originUrl protected response address / 보호하는 응답 주소
     * @return parsed settings or null when no policy or endpoint was supplied / 파싱한 설정. 정책과 목적지가 없으면 null */
    public static ContentSecurityPolicy parse(List<String> enforced, List<String> reported, List<String> endpoints, String originUrl) {
        if (enforced.isEmpty() && reported.isEmpty() && endpoints.isEmpty()) {
            return null;
        }
        Map<String, String> destinations = CspReportingEndpoints.parse(endpoints, originUrl);
        List<Policy> result = new ArrayList<Policy>();
        parseFields(enforced, false, result, originUrl, destinations);
        boolean hasEnforcedPolicy = !result.isEmpty();
        parseFields(reported, true, result, originUrl, destinations);
        return result.isEmpty() && destinations.isEmpty() ? null : new ContentSecurityPolicy(Origin.of(originUrl), result, hasEnforcedPolicy, destinations);
    }

    /** Enforces a single meta-delivered policy alongside the existing document policies.
     * meta에서 전달한 정책 하나를 문서의 기존 정책과 함께 강제한다.
     * @param current current settings or null / 현재 설정 또는 null
     * @param content content attribute of a meta pragma / meta pragma의 content 속성
     * @param documentUrl URL of the document installing the policy / 정책을 설치하는 문서의 URL
     * @param documentOrigin origin to use if there is no existing policy container / 기존 정책 컨테이너가 없을 때 사용할 문서 오리진
     * @return new immutable policy container or the existing container for empty content / 새 불변 정책 컨테이너. 원문이 비면 현재 컨테이너 */
    public static ContentSecurityPolicy appendMetaPolicy(ContentSecurityPolicy current, String content, String documentUrl, Origin documentOrigin) {
        if (content == null || content.length() == 0) {
            return current;
        }
        Map<String, List<String>> directives = parseDirectives(content);
        // 응답 헤더에만 허용하는 지시어는 meta 정책 목록에서 제거한다.
        directives.remove("report-uri");
        directives.remove("frame-ancestors");
        directives.remove("sandbox");
        if (directives.isEmpty()) {
            return current;
        }
        List<Policy> policies = current == null ? new ArrayList<Policy>() : new ArrayList<Policy>(current.policies);
        Map<String, String> endpoints = current == null ? Collections.<String, String>emptyMap() : current.reportingEndpoints;
        policies.add(new Policy(serializeDirectives(directives), directives, false, documentUrl, endpoints));
        Origin origin = current == null ? documentOrigin : current.origin;
        return new ContentSecurityPolicy(origin, policies, true, endpoints);
    }

    /** Validates a host-supplied list of enforced policies before storing it.
     * 호스트가 입력한 강제 정책 목록을 저장하기 전에 검사한다.
     * @param text policy text, where blank selects the default / 정책 문자열. 공백은 기본값
     * @return trimmed policy text / 양 끝 공백을 제거한 정책 문자열
     * @throws IllegalArgumentException for null or malformed settings / null 또는 잘못된 설정이면 */
    public static String validateHostPolicy(String text) {
        if (text == null || !text.matches("[\\x20-\\x7e\\t\\r\\n]*")) {
            throw new IllegalArgumentException("CSP must contain printable ASCII or whitespace");
        }
        String value = text.trim();
        if (value.length() == 0) {
            return value;
        }
        // 독립 정책마다 지시어 이름과 소스 목록을 검사한다.
        for (String serialized : value.split(",", -1)) {
            Set<String> seen = new LinkedHashSet<String>();
            // 빈 세미콜론 조각은 건너뛰고 같은 정책 안에서 이름 중복을 거부한다.
            for (String field : serialized.split(";")) {
                String directive = field.trim();
                if (directive.length() == 0) {
                    continue;
                }
                String[] tokens = directive.split("\\s+");
                String name = tokens[0].toLowerCase(Locale.ENGLISH);
                if (!HOST_DIRECTIVES.contains(name) || !seen.add(name)) {
                    throw new IllegalArgumentException("Unsupported or repeated CSP directive: " + tokens[0]);
                }
                // 목록은 비워 차단하거나 브라우저가 처리하는 소스 식으로 채울 수 있다.
                for (int i = 1; i < tokens.length; i++) {
                    String source = tokens[i];
                    if (!SOURCE_KEYWORDS.contains(source.toLowerCase(Locale.ENGLISH)) && !SCHEME.matcher(source).matches()
                            && !HOST.matcher(source).matches() && !NONCE_SOURCE.matcher(source).matches() && !HASH_SOURCE.matcher(source).matches()) {
                        throw new IllegalArgumentException("Invalid CSP source: " + source);
                    }
                }
            }
            if (seen.isEmpty()) {
                throw new IllegalArgumentException("Empty CSP policy");
            }
        }
        return value;
    }

    /** Replaces the host layer while retaining all response and meta policies.
     * 응답 및 meta 정책을 보존하면서 호스트가 설정한 정책만 교체한다.
     * @param current inherited or response policies / 상속 또는 응답 정책
     * @param host validated host setting / 검증한 호스트 설정
     * @param url protected document or worker address / 보호하는 문서 또는 워커 주소
     * @param documentOrigin origin used for host source matching / 호스트 소스 비교에 사용할 오리진
     * @return effective policies, or null if absent / 유효 정책. 없으면 null */
    public static ContentSecurityPolicy withHostPolicy(ContentSecurityPolicy current, String host, String url, Origin documentOrigin) {
        if (current == null && host.length() == 0) {
            return null;
        }
        List<Policy> combined = new ArrayList<Policy>();
        boolean enforced = false;
        Map<String, String> endpoints = current == null ? Collections.<String, String>emptyMap() : current.reportingEndpoints;
        if (current != null) {
            // 상속 원문의 이전 호스트 설정을 제외해 뒤로 가기나 초기화 뒤에도 설정을 다시 평가한다.
            for (Policy policy : current.policies) {
                if (policy.hostOrigin == null) {
                    combined.add(policy);
                    enforced |= !policy.reportOnly;
                }
            }
            if (host.length() == 0 && combined.size() == current.policies.size()) {
                return current;
            }
        }
        if (host.length() != 0) {
            // 호스트가 제출한 각 정책을 응답의 정책들과 독립적으로 적용한다.
            for (String policy : host.split(",")) {
                combined.add(new Policy(policy.trim(), parseDirectives(policy), false, url, endpoints, documentOrigin));
            }
            enforced = true;
        }
        return combined.isEmpty() && endpoints.isEmpty() ? null
                : new ContentSecurityPolicy(current == null ? documentOrigin : current.origin, combined, enforced, endpoints);
    }

    /** Parses one disposition of response headers into independent policies.
     * 한 처분에 속한 응답 헤더를 독립 정책들로 나누어 파싱한다.
     * @param headers response header values / 응답 헤더 값
     * @param reportOnly true for a reporting disposition / 보고 전용 처분이면 true
     * @param result destination list / 결과 목록
     * @param originUrl protected response address / 보호하는 응답 주소
     * @param endpoints response endpoint dictionary / 응답 목적지 사전 */
    private static void parseFields(List<String> headers, boolean reportOnly, List<Policy> result, String originUrl, Map<String, String> endpoints) {
        // 각 헤더의 쉼표 구분 정책은 독립적으로 판정한다.
        for (String field : headers) {
            for (String serialized : field.split(",")) {
                Map<String, List<String>> directives = parseDirectives(serialized);
                if (!directives.isEmpty()) {
                    result.add(new Policy(serialized.trim(), directives, reportOnly, originUrl, endpoints));
                }
            }
        }
    }

    /** Reads the directive set of one serialized policy. / 직렬화한 정책 하나에서 지시어 집합을 읽는다.
     * @param serialized a single CSP policy / CSP 정책 하나
     * @return its names and values in policy order / 정책 순서의 지시어 이름과 값 */
    private static Map<String, List<String>> parseDirectives(String serialized) {
        Map<String, List<String>> directives = new LinkedHashMap<String, List<String>>();
        // 정책 안에서 처음 등장한 지시어만 보관하며 값은 ASCII 공백으로 나눈다.
        for (String entry : serialized.split(";")) {
            String[] tokens = entry.trim().split("[ \t\f\r\n]+", 2);
            String name = tokens[0].toLowerCase(Locale.ENGLISH);
            if (name.matches("[a-z0-9-]+") && !directives.containsKey(name)) {
                String value = tokens.length == 2 ? tokens[1] : "";
                directives.put(name, Arrays.asList(value.split("[ \t\f\r\n]+")));
            }
        }
        return directives;
    }

    /** Serializes a directive set after removing directives that do not apply to the source.
     * 정책 출처에 적용할 수 없는 지시어를 제거한 뒤 지시어 집합을 직렬화한다.
     * @param directives the directive set / 지시어 집합
     * @return serialized policy / 직렬화한 정책 */
    private static String serializeDirectives(Map<String, List<String>> directives) {
        StringBuilder source = new StringBuilder();
        // 지시어 사이는 세미콜론, 지시어 값 사이는 공백으로 구분한다.
        for (Map.Entry<String, List<String>> directive : directives.entrySet()) {
            if (source.length() > 0) {
                source.append("; ");
            }
            source.append(directive.getKey());
            // 빈 값은 속하지 않은 공백을 만들지 않는다.
            for (String token : directive.getValue()) {
                if (token.length() != 0) {
                    source.append(' ').append(token);
                }
            }
        }
        return source.toString();
    }

    /** Checks an address for the request's destination, including after origin or path changes.
     * 오리진이나 경로가 바뀐 뒤를 포함해 요청 목적에 대한 주소를 확인한다.
     * @param request resource request metadata / 리소스 요청 메타데이터
     * @param address address being checked / 검사하는 주소
     * @param redirected true after at least one redirect / 한 번 이상 리디렉션했으면 true
     * @return true when all enforced policies allow the address / 모든 적용 정책이 주소를 허용하면 true */
    public boolean permits(ResourceRequest request, String address, boolean redirected) {
        return checkRequest(request, address, redirected, null);
    }

    /** Checks a fetch address and offers the violations from all applicable policies to the listener.
     * 가져오기 주소를 확인하고 적용 가능한 각 정책의 위반을 리스너에 전달한다.
     * @param request resource request metadata / 리소스 요청 메타데이터
     * @param address address being checked / 검사하는 주소
     * @param redirected true if the request was redirected / 요청이 리디렉션됐으면 true
     * @param listener request listener, or null for an enforcement-only check / 요청 리스너. 강제 판정만 하면 null
     * @return true when all enforced policies allow the address / 모든 강제 정책이 주소를 허용하면 true */
    boolean checkRequest(ResourceRequest request, String address, boolean redirected, ViolationListener listener) {
        String directive = directive(request.getPurpose());
        if (directive == null || (!hasEnforcedPolicy && listener == null)) {
            return true;
        }
        UrlUtil.Parts target;
        try {
            address = UrlUtil.stripFragment(UrlUtil.normalize(address));
            target = UrlUtil.parse(address);
        } catch (IllegalArgumentException invalid) {
            return !hasEnforcedPolicy;
        }
        if (target.scheme == null) {
            return !hasEnforcedPolicy;
        }
        boolean allowed = true;
        // 차단 판정과 별개로 적용할 각 정책의 보고 정보를 전달한다.
        for (Policy policy : policies) {
            if (policy.reportOnly && listener == null) {
                continue;
            }
            List<String> sources = sources(policy.directives, directive);
            if (sources != null && !allows(sources, directive, request, address, target, redirected, sourceOrigin(policy))) {
                allowed &= policy.reportOnly;
                if (listener != null) {
                    listener.violated(new Violation(policy, directive, address, sources, null));
                }
            }
        }
        return allowed;
    }

    /** Checks script-src or default-src for permission to compile JavaScript strings.
     * JavaScript 문자열을 컴파일할 수 있는지 script-src 또는 default-src로 검사한다.
     * @return true when every applicable policy permits compilation / 적용할 모든 정책에서 컴파일을 허용하면 true */
    public boolean permitsScriptEvaluation() {
        return checkScriptEvaluation(null, null);
    }

    /** Checks style-src or default-src for permission to parse CSSOM rule and declaration strings.
     * CSSOM 규칙과 선언의 문자열 파싱 허용 여부를 style-src 또는 default-src로 검사한다.
     * @return true when every applicable policy permits parsing / 적용할 모든 정책에서 파싱을 허용하면 true */
    public boolean permitsStyleEvaluation() {
        return checkStyleEvaluation(null, null);
    }

    /** Checks JavaScript string compilation and offers each violation to a listener.
     * JavaScript 문자열 컴파일을 확인하고 각 정책 위반을 리스너에 전달한다.
     * @param source source eligible for sampling / 발췌 대상 원문
     * @param listener violation listener, or null / 위반 리스너 또는 null
     * @return true when every applicable enforced policy permits it / 적용할 강제 정책에서 모두 허용하면 true */
    public boolean checkScriptEvaluation(String source, ViolationListener listener) {
        return checkStringEvaluation("script-src", source, listener);
    }

    /** Checks CSSOM string parsing and offers each violation to a listener.
     * CSSOM 문자열 파싱을 확인하고 각 정책 위반을 리스너에 전달한다.
     * @param source source eligible for sampling / 발췌 대상 원문
     * @param listener violation listener, or null / 위반 리스너 또는 null
     * @return true when every applicable enforced policy permits it / 적용할 강제 정책에서 모두 허용하면 true */
    public boolean checkStyleEvaluation(String source, ViolationListener listener) {
        return checkStringEvaluation("style-src", source, listener);
    }

    /** Checks WebAssembly compilation against script-src (CSP Level 3 4.5.1) and offers each violation to a listener.
     * WebAssembly 컴파일을 script-src(CSP Level 3 4.5.1)에 대조하고 각 위반을 리스너에 제공한다.
     * @param listener violation listener, or null / 위반 리스너 또는 null
     * @return true when every applicable enforced policy permits it / 모든 적용 강제 정책이 허용하면 true */
    public boolean checkWebAssemblyCompilation(ViolationListener listener) {
        boolean allowed = true;
        // 정책마다 script-src(없으면 default-src)의 키워드를 확인한다.
        for (Policy policy : policies) {
            List<String> expressions = sources(policy.directives, "script-src");
            if (expressions != null && !includes(expressions, "\u0027unsafe-eval\u0027")
                    && !includes(expressions, "\u0027wasm-unsafe-eval\u0027")) {
                allowed &= policy.reportOnly;
                if (listener != null) {
                    listener.violated(new Violation(policy, "script-src", "wasm-eval", expressions, ""));
                }
            }
        }
        return allowed;
    }

    /** Requires the string evaluation keyword in each applicable policy, independently of element directives.
     * 요소 지시어와 별개로 적용하는 정책마다 문자열 평가 키워드를 요구한다.
     * @param directive generic script or style directive / 일반 스크립트 또는 스타일 지시어
     * @param source source eligible for sampling / 발췌 대상 원문
     * @param listener violation listener, or null / 위반 리스너 또는 null
     * @return true when every applicable enforced policy permits the operation / 적용할 강제 정책에서 모두 허용하면 true */
    private boolean checkStringEvaluation(String directive, String source, ViolationListener listener) {
        boolean allowed = true;
        // 각 정책의 대체 소스 목록을 검사하며 보고 전용 위반은 허용 결과에 포함하지 않는다.
        for (Policy policy : policies) {
            List<String> expressions = sources(policy.directives, directive);
            if (expressions != null && !includes(expressions, "'unsafe-eval'")) {
                allowed &= policy.reportOnly;
                if (listener != null) {
                    listener.violated(new Violation(policy, directive, "eval", expressions, source));
                }
            }
        }
        return allowed;
    }

    /** Finds a quoted CSP keyword by its case-insensitive spelling. / 따옴표를 포함한 CSP 키워드를 대소문자 구분 없이 찾는다.
     * @param expressions the directive values / 지시어 값
     * @param keyword the complete keyword / 키워드 전체
     * @return true when it appears in the list / 목록에 있으면 true */
    private static boolean includes(List<String> expressions, String keyword) {
        // 각 항목 전체를 키워드와 비교한다.
        for (String expression : expressions) {
            if (keyword.equalsIgnoreCase(expression)) {
                return true;
            }
        }
        return false;
    }

    /** Checks inline text against every applicable enforced policy.
     * 인라인 텍스트를 적용 가능한 모든 강제 정책과 대조한다.
     * @param type element or attribute behavior / 요소 또는 속성 동작
     * @param source original inline source after markup decoding / 마크업 디코딩 후 원래 인라인 원문
     * @param nonce nonce of an eligible element, or null / 적용할 수 있는 요소의 nonce 또는 null
     * @param parserInserted whether an inline script was parser-inserted / 인라인 스크립트를 파서가 삽입했는지 여부
     * @return true when all applicable lists allow it / 모든 적용 목록에서 허용하면 true */
    public boolean permitsInline(InlineType type, String source, String nonce, boolean parserInserted) {
        return checkInline(type, source, nonce, parserInserted, null);
    }

    /** Checks inline text and offers each violation to a listener.
     * 인라인 원문을 검사하고 각 정책 위반을 리스너에 전달한다.
     * @param type element or attribute behavior / 요소 또는 속성 동작
     * @param source original inline source after markup decoding / 마크업 디코딩 후 원래 인라인 원문
     * @param nonce nonce of an eligible element, or null / 적용할 수 있는 요소의 nonce 또는 null
     * @param parserInserted whether an inline script was parser-inserted / 인라인 스크립트를 파서가 삽입했는지 여부
     * @param listener violation listener, or null / 위반 리스너 또는 null
     * @return true when all applicable enforced policies permit it / 적용할 강제 정책에서 모두 허용하면 true */
    public boolean checkInline(InlineType type, String source, String nonce, boolean parserInserted, ViolationListener listener) {
        Map<String, String> digests = new LinkedHashMap<String, String>();
        boolean allowed = true;
        // 인라인 동작을 제한하는 모든 정책을 만족해야 하며 한 번 계산한 해시는 다음 정책에서 공유한다.
        for (Policy policy : policies) {
            if (policy.reportOnly && listener == null) {
                continue;
            }
            List<String> expressions = sources(policy.directives, type.directive);
            if (expressions != null && !allowsInline(expressions, type, source, nonce, parserInserted, digests)) {
                allowed &= policy.reportOnly;
                if (listener != null) {
                    listener.violated(new Violation(policy, type.directive, "inline", expressions, source));
                }
            }
        }
        return allowed;
    }

    /** Applies the inline matching rules of one directive's source list.
     * 지시어 하나의 소스 목록에 인라인 비교 규칙을 적용한다.
     * @param sources selected source list / 선택한 소스 목록
     * @param type element or attribute behavior / 요소 또는 속성 동작
     * @param source original source text / 원래 원문
     * @param nonce eligible nonce or null / 적용 가능한 nonce 또는 null
     * @param parserInserted true for parser-inserted script / 파서 삽입 스크립트이면 true
     * @param digests computed hashes for this source / 이 원문의 계산한 해시
     * @return true if the list permits the inline behavior / 목록이 인라인 동작을 허용하면 true */
    private static boolean allowsInline(List<String> sources, InlineType type, String source, String nonce, boolean parserInserted,
            Map<String, String> digests) {
        if (type.element && matchesNonce(sources, nonce)) {
            return true;
        }
        boolean nonceOrHash = false;
        boolean unsafeInline = false;
        boolean unsafeHashes = false;
        boolean strictDynamic = false;
        // 유효한 nonce·해시와 스크립트의 strict-dynamic은 unsafe-inline의 일괄 허용을 우선한다.
        for (String expression : sources) {
            nonceOrHash |= NONCE_SOURCE.matcher(expression).matches() || HASH_SOURCE.matcher(expression).matches();
            unsafeInline |= "'unsafe-inline'".equalsIgnoreCase(expression);
            unsafeHashes |= "'unsafe-hashes'".equalsIgnoreCase(expression);
            strictDynamic |= "'strict-dynamic'".equalsIgnoreCase(expression);
        }
        if (unsafeInline && !nonceOrHash && (!type.script || !strictDynamic)) {
            return true;
        }
        if (type == InlineType.SCRIPT_ELEMENT && strictDynamic && !parserInserted) {
            return true;
        }
        return (type.element || unsafeHashes) && matchesInlineHash(sources, source, digests);
    }

    /** Checks UTF-8 inline digests without removing whitespace or Base64 padding.
     * 공백이나 Base64 패딩을 제거하지 않고 UTF-8 인라인 다이제스트를 확인한다.
     * @param sources selected source list / 선택한 소스 목록
     * @param source original inline text / 원래 인라인 텍스트
     * @param digests computed hashes for this source / 이 원문의 계산한 해시
     * @return true if any declared hash matches / 일치하는 선언 해시가 있으면 true */
    private static boolean matchesInlineHash(List<String> sources, String source, Map<String, String> digests) {
        // 알고리즘마다 원문을 한 번만 해시하고 같은 알고리즘의 다른 선언도 확인한다.
        for (String expression : sources) {
            Matcher matcher = HASH_SOURCE.matcher(expression);
            if (!matcher.matches()) {
                continue;
            }
            String algorithm = matcher.group(1).toLowerCase(Locale.ENGLISH);
            if (!digests.containsKey(algorithm)) {
                digests.put(algorithm, SubresourceIntegrity.inlineDigest(algorithm, source));
            }
            String expected = matcher.group(2).replace('-', '+').replace('_', '/');
            if (expected.equals(digests.get(algorithm))) {
                return true;
            }
        }
        return false;
    }

    /** Tells whether an enforced policy explicitly controls embedding ancestors.
     * 적용 정책이 삽입 조상을 명시적으로 제어하는지 확인한다.
     * @return true when frame-ancestors is present / frame-ancestors가 있으면 true */
    boolean hasFrameAncestors() {
        // default-src를 대체 목록으로 적용하지 않고 명시된 지시어만 찾는다.
        for (Policy policy : policies) {
            if (!policy.reportOnly && policy.directives.containsKey("frame-ancestors")) {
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
        return checkFrameAncestors(Collections.singletonList(ancestor), null, null);
    }

    /** Checks nested response policies and reports at most one violation per policy.
     * 중첩 응답 정책을 확인하며 각 정책의 위반을 최대 하나 보고한다.
     * @param ancestors parent through top-level container origins / 부모부터 최상위까지의 컨테이너 오리진
     * @param responseUrl protected response address used as the blocked resource / 차단 리소스로 사용할 보호 응답 주소
     * @param listener reporting listener, or null for an enforcement-only check / 보고 리스너. 강제 판정만 하면 null
     * @return true when all enforced policies allow the nesting / 강제 정책이 모두 중첩을 허용하면 true */
    public boolean checkFrameAncestors(List<Origin> ancestors, String responseUrl, ViolationListener listener) {
        boolean allowed = true;
        // 여러 정책은 독립적으로 검사하고 각 정책에서 처음 만나는 불일치만 보고한다.
        for (Policy policy : policies) {
            List<String> expressions = policy.directives.get("frame-ancestors");
            if (expressions == null || (policy.reportOnly && listener == null)) {
                continue;
            }
            // 불투명 오리진은 소스 식과 일치하지 않는다.
            for (Origin ancestor : ancestors) {
                String address = ancestor.isOpaque() ? null : ancestor.serialize() + "/";
                if (address == null || !matchesAny(expressions, address, UrlUtil.parse(address), false, sourceOrigin(policy))) {
                    allowed &= policy.reportOnly;
                    if (listener != null) {
                        listener.violated(new Violation(policy, "frame-ancestors", responseUrl, expressions, null));
                    }
                    break;
                }
            }
        }
        return allowed;
    }

    /** Returns the effective self origin for the policy. / 정책에서 self를 비교할 오리진을 반환한다.
     * @param policy one active policy / 활성 정책 하나
     * @return policy origin / 정책 오리진 */
    private Origin sourceOrigin(Policy policy) {
        return policy.hostOrigin == null ? origin : policy.hostOrigin;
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
        String first = request.getUrl();
        boolean allowed = checkRequest(request, first, false, request.cspListenerFor(first, false));
        boolean redirected = false;
        // 캐시에 있는 성공 응답도 최초 구간부터 모든 리디렉션을 현재 정책으로 다시 확인한다.
        for (String hop : response.getRedirects()) {
            if (allowed && (redirected || !first.equals(hop))) {
                allowed = checkRequest(request, hop, redirected, request.cspListenerFor(hop, redirected));
            }
            redirected = true;
        }
        String last = response.getFinalUrl();
        if (allowed && (redirected || !first.equals(last))) {
            // HTTPS에서 HTTP로 다시 연결한 경우 일반 리디렉션의 경로 예외를 적용하지 않는다.
            allowed = checkRequest(request, last, redirected, request.cspListenerFor(last, redirected));
        }
        return allowed ? response : ResourceResponse.failure(request.getUrl(), FailureKind.BLOCKED_CONTENT_SECURITY_POLICY,
                "Blocked by Content Security Policy");
    }

    /** Checks the request and final response addresses without accessing a response body.
     * 응답 본문에 접근하지 않고 요청 및 최종 응답 주소를 검사한다.
     * @param request current request / 현재 요청
     * @param address effective response address / 유효 응답 주소
     * @return true if both addresses satisfy CSP / 두 주소가 CSP를 충족하면 true */
    public boolean permitsResponseAddress(ResourceRequest request, String address) {
        if (!hasEnforcedPolicy) {
            return true;
        }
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
        for (Policy policy : policies) {
            if (policy.reportOnly) {
                continue;
            }
            List<String> selected = sources(policy.directives, "script-src-elem");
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
        case WORKER_SCRIPT:
        case WORKER_MODULE:
        case SERVICE_WORKER_SCRIPT:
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
        if (name.endsWith("-elem") || name.endsWith("-attr")) {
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
     * @param origin the protected policy origin / 보호 정책의 오리진
     * @return true if the policy matches / 정책이 일치하면 true */
    private boolean allows(List<String> sources, String directive, ResourceRequest request, String address, UrlUtil.Parts target,
            boolean redirected, Origin origin) {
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
        return matchesAny(sources, address, target, redirected, origin);
    }

    /** Matches an address against the URL expressions of one source list.
     * 주소를 소스 목록 하나의 URL 식과 대조한다.
     * @param sources URL expressions / URL 식
     * @param address normalized URL / 정규화된 URL
     * @param target parsed normalized URL / 파싱한 정규 URL
     * @param redirected true after a redirect / 리디렉션 이후이면 true
     * @param origin the protected policy origin / 보호 정책의 오리진
     * @return true when an expression matches / 일치한 식이 있으면 true */
    private static boolean matchesAny(List<String> sources, String address, UrlUtil.Parts target, boolean redirected, Origin origin) {
        // 'none'은 어떤 URL에도 일치하지 않는다. 다른 식이 있으면 그 식을 각각 검사한다.
        for (String expression : sources) {
            if (matches(expression, address, target, redirected, origin)) {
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
     * @param origin the protected policy origin / 보호 정책의 오리진
     * @return true if the expression covers the target / 식이 대상을 허용하면 true */
    private static boolean matches(String expression, String address, UrlUtil.Parts target, boolean redirected, Origin origin) {
        String scheme = target.scheme;
        if ("*".equals(expression)) {
            return "http".equals(scheme) || "https".equals(scheme) || scheme.equals(origin.getScheme());
        }
        if ("'self'".equalsIgnoreCase(expression)) {
            return matchesSelf(address, target, origin);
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
     * @param origin the protected policy origin / 보호 정책의 오리진
     * @return true for a match / 일치하면 true */
    private static boolean matchesSelf(String address, UrlUtil.Parts target, Origin origin) {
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
