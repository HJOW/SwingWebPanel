package org.duckdns.hjow.swingwebpanel.net;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy.InlineType;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy.Violation;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies CSP fetch source matching independently of network timing.
 * 네트워크 시점과 별개로 CSP 가져오기 소스를 검증한다. */
public class ContentSecurityPolicyTest {
    /** Test document URL used to resolve self and omitted schemes. / self 및 생략 스킴에 쓰는 시험 문서 URL. */
    private static final String PAGE = "https://owner.example/page";

    /** Creates this suite. / 이 시험 모음을 만든다. */
    public ContentSecurityPolicyTest() {
    }

    /** Tests all applicable dispositions, source fallback, and policy-specific sampling.
     * 적용할 모든 처분, 소스 대체 및 정책별 원문 발췌를 검증한다. */
    public void testPoliciesProduceIndependentViolationsAndSamples() {
        final List<Violation> seen = new ArrayList<Violation>();
        ContentSecurityPolicy.ViolationListener listener = new ContentSecurityPolicy.ViolationListener() {
            /** Records each policy violation. / 각각의 정책 위반을 기록한다.
             * @param violation reported policy violation / 보고된 정책 위반 */
            public void violated(Violation violation) {
                seen.add(violation);
            }
        };
        String sample = "123456789012345678901234567890123456789" + new String(Character.toChars(0x1f642));
        ContentSecurityPolicy both = ContentSecurityPolicy.parse(Arrays.asList("script-src 'nonce-Admit'; style-src 'unsafe-eval'"),
                Arrays.asList(" default-src 'none' 'REPORT-SAMPLE', script-src-elem 'unsafe-inline'; style-src 'none' "), PAGE);
        Check.isFalse(both.checkInline(InlineType.SCRIPT_ELEMENT, sample + "remainder", null, true, listener), "enforced policy blocks inline script");
        Check.equal(2, seen.size(), "one violation per failing policy");
        Check.isFalse(seen.get(0).isReportOnly(), "first policy is enforced");
        Check.equal("", seen.get(0).getSample(), "policy did not include the sampling keyword");
        Check.isTrue(seen.get(1).isReportOnly(), "second violation comes from the report-only fallback");
        Check.equal("script-src-elem", seen.get(1).getEffectiveDirective(), "effective directive identifies the element");
        Check.equal("default-src 'none' 'REPORT-SAMPLE'", seen.get(1).getOriginalPolicy(), "raw policy excludes surrounding whitespace");
        Check.equal("inline", seen.get(1).getResource(), "inline resource marker");
        Check.equal(sample, seen.get(1).getSample(), "forty code points are retained");

        seen.clear();
        Check.isTrue(both.checkInline(InlineType.SCRIPT_ELEMENT, "allowed by nonce", "Admit", true, listener), "report-only cannot block inline code");
        Check.equal(1, seen.size(), "only the reported policy disagreed");
        seen.clear();
        Check.isTrue(both.checkStyleEvaluation("font-size:18px", listener), "report-only cannot block CSSOM strings");
        Check.equal(2, seen.size(), "all CSSOM violations are collected");
        Check.equal("style-src", seen.get(0).getEffectiveDirective(), "CSSOM uses the general style directive");
        Check.equal("eval", seen.get(0).getResource(), "string evaluation marker");
        seen.clear();
        Check.isFalse(both.checkScriptEvaluation("2+3", listener), "enforced script policy requires unsafe-eval");
        Check.equal(2, seen.size(), "element-specific script directive does not generate eval violations");
    }

    /** Verifies that a report-only response cannot change any existing blocking decision.
     * 보고 전용 응답이 기존 차단 판정에 영향을 주지 않음을 확인한다. */
    public void testReportOnlyPolicyDoesNotChangeEnforcement() {
        ContentSecurityPolicy report = ContentSecurityPolicy.parse(Collections.<String>emptyList(),
                Arrays.asList("default-src 'none'; script-src 'strict-dynamic'; frame-ancestors 'none'"), PAGE);
        Check.isTrue(allows(report, RequestPurpose.SCRIPT, "https://cdn.example/script", false), "resource request is not blocked");
        Check.isTrue(report.permitsInline(InlineType.SCRIPT_ELEMENT, "script", null, true), "inline script is not blocked");
        Check.isTrue(report.permitsScriptEvaluation(), "string scripts are not blocked");
        Check.isTrue(report.permitsStyleEvaluation(), "CSSOM strings are not blocked");
        Check.isFalse(report.hasFrameAncestors(), "report-only cannot override X-Frame-Options");
        Check.isTrue(report.permitsFrameAncestor(Origin.of("https://other.example")), "ancestor is not blocked");
        Check.isFalse(report.dependsOnScriptMetadata(), "enforcement does not need report-only nonce metadata");
    }

    /** Verifies directive precedence, first occurrence and independent policies.
     * 지시어 우선순위, 첫 선언 및 독립 정책을 검증한다. */
    public void testFallbackAndEnforcementOfMultiplePolicies() {
        ContentSecurityPolicy policy = policy("default-src 'none'; IMg-src 'self'; img-src *; script-src 'self';"
                + "script-src-elem https:; style-src https:, font-src 'self'", "script-src-elem https://cdn.example;");
        Check.isTrue(allows(policy, RequestPurpose.IMAGE_CORS, "https://owner.example/image", false), "first img-src wins");
        Check.isFalse(allows(policy, RequestPurpose.IMAGE, "https://cdn.example/image", false), "duplicate img-src is ignored");
        Check.isTrue(allows(policy, RequestPurpose.MODULE, "https://cdn.example/module", false), "script-src-elem falls through across both lists");
        Check.isFalse(allows(policy, RequestPurpose.SCRIPT, "https://owner.example/script", false), "both policies must permit the request");
        Check.isTrue(allows(policy, RequestPurpose.STYLESHEET, "https://cdn.example/style", false), "style-src fallback");
        Check.isFalse(allows(policy, RequestPurpose.FONT, "https://owner.example/font", false), "first default-src still applies across policy fields");
        Check.isFalse(allows(policy, RequestPurpose.TRACK, "https://owner.example/track", false), "media-src falls back to default-src");
        Check.isTrue(allows(policy("font-src 'self'"), RequestPurpose.FONT_NO_CORS, "https://owner.example/font", false), "font destination");
        Check.isFalse(allows(policy("connect-src 'none'"), RequestPurpose.OTHER, "https://owner.example/fetch", false), "empty fetch destination");
    }

    /** Tests secure upgrades, same-origin variants and host and port conditions.
     * 보안 스킴 승격, 같은 오리진 변형 및 호스트·포트 조건을 검증한다. */
    public void testSchemeAndHostAndPort() {
        ContentSecurityPolicy policy = policy("default-src http://*.asset.example:* 'self'");
        Check.isTrue(allows(policy, RequestPurpose.IMAGE, "https://a.asset.example:8090/photo.png", false), "scheme upgrade and wildcard port");
        Check.isFalse(allows(policy, RequestPurpose.IMAGE, "https://asset.example/photo.png", false), "wildcard does not match the bare domain");
        Check.isFalse(allows(policy, RequestPurpose.IMAGE, "https://a.asset.example.evil.invalid/img", false), "hostname suffix boundary");
        Check.isFalse(allows(policy, RequestPurpose.IMAGE, "http://owner.example/photo.png", false), "self does not permit insecure downgrade");
        Check.isFalse(allows(policy, RequestPurpose.IMAGE, "blob:https://owner.example/id", false), "self does not match blob URLs");
        ContentSecurityPolicy exact = policy("img-src cdn.example:8443 cdn2.example:443");
        Check.isTrue(allows(exact, RequestPurpose.IMAGE, "https://cdn.example:8443/a", false), "explicit port must match");
        Check.isFalse(allows(exact, RequestPurpose.IMAGE, "https://cdn.example/a", false), "implicit port differs");
        Check.isTrue(allows(exact, RequestPurpose.IMAGE, "https://cdn2.example/a", false), "explicit source matches target default port");
        Check.isFalse(allows(policy("img-src *"), RequestPurpose.IMAGE, "blob:https://owner.example/id", false), "wildcard is not an arbitrary URL scheme");
    }

    /** Compares percent-decoded path segments and differs after a redirect.
     * 퍼센트 디코딩 경로 부분을 비교하고 리디렉션 뒤의 경로 조건을 구분한다. */
    public void testPathsAndRedirects() {
        ContentSecurityPolicy policy = policy("script-src https://cdn.example/assets/ https://files.example/one.js");
        Check.isTrue(allows(policy, RequestPurpose.SCRIPT, "https://cdn.example/%61ssets/js/main.js", false), "percent decoding per segment");
        Check.isFalse(allows(policy, RequestPurpose.SCRIPT, "https://cdn.example/assets%2Fjs/main.js", false), "encoded slash cannot add a segment");
        Check.isTrue(allows(policy, RequestPurpose.SCRIPT, "https://files.example/one.js?key=value", false), "query does not change source path");
        Check.isFalse(allows(policy, RequestPurpose.SCRIPT, "https://files.example/one.js/extra", false), "exact path");
        Check.isTrue(allows(policy, RequestPurpose.SCRIPT, "https://files.example/changed", true), "redirect matching ignores source path");
        Check.isFalse(allows(policy, RequestPurpose.SCRIPT, "https://different.example/assets/main.js", true), "redirect still checks host");
    }

    /** Checks nonce, integrity subset, strict-dynamic and conditional request copying.
     * nonce, 무결성 부분 집합, strict-dynamic 및 조건부 요청 복사를 확인한다. */
    public void testScriptMetadataAndCopies() {
        ContentSecurityPolicy policy = policy("script-src 'strict-dynamic' 'nonce-valid' 'SHA256-AAAA' https:");
        String path = "https://cdn.example/module.js";
        ResourceRequest initial = new ResourceRequest(path).setPurpose(RequestPurpose.SCRIPT).setContentSecurityPolicy(policy)
                .setCspMetadata(null, true).setIntegrity("sha256-AAAA?unknown");
        Check.isTrue(policy.permits(initial.copy(), path, false), "matching hash on a copied parser script");
        Check.isTrue(initial.copy().getContentSecurityPolicy() == policy, "copy carries the enforced policy");
        Check.isFalse(policy.permits(initial.setIntegrity("sha256-AAAA sha512-BBBB"), path, false), "every listed digest must appear in CSP");
        Check.isTrue(policy.permits(initial.setIntegrity("").setCspMetadata("valid", true), path, false), "matching nonce");
        Check.isFalse(policy.permits(initial.setCspMetadata(null, true), path, false), "parser script cannot fall back to URL under strict-dynamic");
        Check.isTrue(policy.permits(initial.setCspMetadata(null, false), path, false), "dynamic script accepted");
        Check.isTrue(policy("style-src 'NONCE-valid'").permits(initial.setPurpose(RequestPurpose.STYLESHEET).setCspMetadata("valid", false),
                path, false), "a stylesheet may have an allowed nonce");
    }

    /** Rejects a previously fetched response whose redirected address fails this policy.
     * 리디렉션 주소가 현재 정책을 통과하지 못하는 기존 응답을 거부한다. */
    public void testStoredFinalAddressStillRequiresPolicyPermission() {
        String url = "https://owner.example/jump";
        ResourceRequest request = new ResourceRequest(url).setPurpose(RequestPurpose.STYLESHEET);
        ResourceResponse first = new ResourceResponse(url);
        first.setFinalUrl("https://other.example/asset");
        first.setBody(new byte[] { 65 });
        ResourceResponse restricted = policy("style-src 'self'").checkResponse(request, first);
        Check.equal(FailureKind.BLOCKED_CONTENT_SECURITY_POLICY, restricted.getFailureKind(), "checked the stored final address");
        Check.equal(0, restricted.getBody().length, "the blocked body was dropped");
    }

    /** Verifies per-kind inline directives, fallback and independent enforced policies.
     * 종류별 인라인 지시어, 대체 및 독립 강제 정책을 검증한다. */
    public void testInlineDirectiveFallbackAndIntersection() {
        ContentSecurityPolicy csp = policy("default-src 'none'; script-src 'unsafe-inline'; script-src-attr 'none'; style-src 'nonce-style'");
        Check.isTrue(csp.permitsInline(InlineType.SCRIPT_ELEMENT, "hello", null, true), "script elements fall back to script-src");
        Check.isFalse(csp.permitsInline(InlineType.SCRIPT_ATTRIBUTE, "hello", null, false), "script-src-attr overrides fallback");
        Check.isTrue(csp.permitsInline(InlineType.STYLE_ELEMENT, "hello", "style", true), "style elements accept their matching nonce");
        Check.isFalse(csp.permitsInline(InlineType.STYLE_ATTRIBUTE, "hello", "style", false), "attributes cannot use a nonce");
        Check.isFalse(policy("default-src 'self'").permitsInline(InlineType.SCRIPT_ELEMENT, "hello", null, true), "self does not permit inline text");
        Check.isTrue(policy("img-src 'none'").permitsInline(InlineType.STYLE_ATTRIBUTE, "hello", null, false), "unrelated directives do not apply");
        Check.isFalse(policy("script-src 'unsafe-inline'", "script-src-elem 'none'")
                .permitsInline(InlineType.SCRIPT_ELEMENT, "hello", null, false), "every policy must permit inline text");
    }

    /** Checks SHA digests over exact UTF-8 text and unsafe-hashes for attributes.
     * 정확한 UTF-8 원문의 SHA 다이제스트와 속성에 대한 unsafe-hashes를 확인한다. */
    public void testInlineHashesUseUtf8AndExactText() {
        String hash = "'SHA256-hQ99xDkQ_4kPiHnA7Sb-aXyToGetk6fVD0ZqcCipv04='";
        ContentSecurityPolicy csp = policy("script-src 'unsafe-inline' 'sha512-valid' " + hash);
        Check.isTrue(csp.permitsInline(InlineType.SCRIPT_ELEMENT, "café", null, true), "URL-safe hash matches without strongest-algorithm selection");
        Check.isFalse(csp.permitsInline(InlineType.SCRIPT_ELEMENT, " café", null, true), "whitespace is included in the digest");
        Check.isFalse(csp.permitsInline(InlineType.SCRIPT_ATTRIBUTE, "café", null, false), "bare hashes do not apply to event content");
        Check.isTrue(policy("script-src 'unsafe-hashes' " + hash).permitsInline(InlineType.SCRIPT_ATTRIBUTE, "café", null, false),
                "unsafe-hashes extends matching to attributes");
        Check.isTrue(policy("style-src-attr 'unsafe-hashes' " + hash).permitsInline(InlineType.STYLE_ATTRIBUTE, "café", null, false),
                "style attributes use their own source list");
        Check.isFalse(policy("style-src " + hash.replace("=", "")).permitsInline(InlineType.STYLE_ELEMENT, "café", null, true),
                "the expected hash must match standard padding");
    }

    /** Distinguishes nonce spelling, malformed expressions and strict-dynamic.
     * nonce 문자열, 잘못된 식 및 strict-dynamic을 구분한다. */
    public void testInlineUnsafeInlineAndStrictDynamic() {
        ContentSecurityPolicy nonce = policy("script-src 'unsafe-inline' 'NONCE-Valid'");
        Check.isTrue(nonce.permitsInline(InlineType.SCRIPT_ELEMENT, "hello", "Valid", true), "nonce source prefix is case-insensitive");
        Check.isFalse(nonce.permitsInline(InlineType.SCRIPT_ELEMENT, "hello", "valid", true), "nonce value is case-sensitive");
        Check.isFalse(nonce.permitsInline(InlineType.SCRIPT_ELEMENT, "hello", null, false), "nonce overrides unsafe-inline");
        Check.isTrue(policy("script-src 'unsafe-inline' 'nonce-!'").permitsInline(InlineType.SCRIPT_ELEMENT, "hello", null, true),
                "invalid nonce expressions do not override unsafe-inline");
        ContentSecurityPolicy strict = policy("default-src 'strict-dynamic' 'unsafe-inline'");
        Check.isFalse(strict.permitsInline(InlineType.SCRIPT_ELEMENT, "hello", null, true), "strict-dynamic does not allow parser content");
        Check.isTrue(strict.permitsInline(InlineType.SCRIPT_ELEMENT, "hello", null, false), "dynamic script follows the pinned draft rule");
        Check.isFalse(strict.permitsInline(InlineType.SCRIPT_ATTRIBUTE, "hello", null, false), "strict-dynamic does not allow event attributes");
        Check.isTrue(strict.permitsInline(InlineType.STYLE_ELEMENT, "hello", null, true), "strict-dynamic does not override style");
    }

    /** Parses test header fields for the same protected page. / 같은 보호 페이지의 시험 헤더 필드를 파싱한다.
     * @param fields header fields / 헤더 필드
     * @return parsed policy / 파싱한 정책 */
    private static ContentSecurityPolicy policy(String... fields) {
        return ContentSecurityPolicy.parse(Arrays.asList(fields), PAGE);
    }

    /** Checks a test request of one destination at the specified address.
     * 지정 주소에서 한 목적의 시험 요청을 검사한다.
     * @param policy applicable policy / 적용 정책
     * @param purpose fetch destination / 가져오기 목적
     * @param url request address / 요청 주소
     * @param redirected whether it follows a redirect / 리디렉션을 따르는지 여부
     * @return true if allowed / 허용되면 true */
    private static boolean allows(ContentSecurityPolicy policy, RequestPurpose purpose, String url, boolean redirected) {
        return policy.permits(new ResourceRequest(url).setPurpose(purpose), url, redirected);
    }
}
