package org.duckdns.hjow.swingwebpanel.net;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies final-response document embedding rules. / 최종 응답의 문서 삽입 규칙을 검증한다. */
public final class FrameEmbeddingPolicyTest {
    /** Final URL of the protected document. / 보호할 문서의 최종 주소. */
    private static final String TARGET = "https://example.test/child/page";
    /** The protected document's tuple origin. / 보호하는 문서의 튜플 오리진. */
    private static final Origin SELF = Origin.of(TARGET);
    /** A distinct tuple origin that may also be explicitly allowed. / 명시적으로 허용할 수도 있는 별도 튜플 오리진. */
    private static final Origin OTHER = Origin.of("https://host.example.net:8443/parent");

    /** Creates the suite. / 테스트 모음을 만든다. */
    public FrameEmbeddingPolicyTest() {
    }

    /** Verifies DENY, SAMEORIGIN and the full container chain. / DENY, SAMEORIGIN 및 전체 컨테이너 조상 목록을 검증한다. */
    public void testLegacyRulesAndTopLevel() {
        FrameEmbeddingPolicy deny = policy("DENY");
        Check.isTrue(deny.permits(Collections.<Origin>emptyList()), "top navigation");
        Check.isTrue(!deny.permits(Arrays.asList(SELF)), "DENY applies to even same-origin children");
        FrameEmbeddingPolicy same = policy("SAMEORIGIN");
        Check.isTrue(same.permits(Arrays.asList(SELF, SELF)), "all ancestors match final document origin");
        Check.isTrue(!same.permits(Arrays.asList(SELF, OTHER)), "outer ancestor must match");
        Check.isTrue(!same.permits(Arrays.asList(SELF, Origin.opaque())), "opaque ancestor cannot match");
        Check.isTrue(!same.permits(Arrays.asList(Origin.of("https://example.test:8443/"))), "port is part of origin");
    }

    /** Verifies duplicate, conflicting and unsupported header values. / 중복·충돌·미지원 헤더 값을 검증한다. */
    public void testRepeatedAndMalformedFields() {
        List<Origin> same = Arrays.asList(SELF);
        Check.isTrue(policy(" SAMEORIGIN ", "sameorigin").permits(same), "equal repeated values coalesce");
        Check.isTrue(!policy("SAMEORIGIN, deny").permits(same), "conflicting policies fail closed");
        Check.isTrue(!policy("SAMEORIGIN, invalid").permits(same), "valid and invalid policies conflict");
        Check.isTrue(!policy("ALLOWALL", "invalid").permits(same), "legacy allowall participates in a conflict");
        Check.isTrue(policy("invalid", "ALLOW-FROM https://example.test").permits(same), "unsupported values alone are ignored");
        Check.isTrue(policy("\"invalid,DENY\"").permits(same), "comma inside an invalid quoted value is not an option separator");
    }

    /** Checks explicit CSP precedence, independent lists and final destination matching.
     * 명시적 CSP의 우선순위와 독립된 정책 목록 및 최종 문서 주소 비교를 확인한다. */
    public void testCspPrecedenceAndIntersection() {
        ResourceResponse response = new ResourceResponse("https://start.example.net/redirect");
        response.setFinalUrl(TARGET);
        response.addHeader("X-Frame-Options", "DENY");
        response.addHeader("Content-Security-Policy", "frame-ancestors 'self' https://*.example.net:8443; default-src 'none'");
        response.addHeader("Content-Security-Policy", "frame-ancestors https://example.test https://host.example.net:*");
        FrameEmbeddingPolicy csp = FrameEmbeddingPolicy.from(response);
        Check.isTrue(csp.permits(Arrays.asList(SELF, OTHER)), "matching CSP replaces DENY");
        Check.isTrue(!csp.permits(Arrays.asList(SELF, Origin.of("https://other.example.net:8443/"))), "both enforced policies must match");
        Check.isTrue(!csp.permits(Arrays.asList(Origin.opaque())), "opaque ancestors fail source expressions");
        response.addHeader("Content-Security-Policy", "frame-ancestors 'none'");
        Check.isTrue(!FrameEmbeddingPolicy.from(response).permits(Arrays.asList(SELF)), "an additional policy can block");
    }

    /** Ensures that reporting and default fetch directives do not replace the legacy header.
     * 보고 및 기본 가져오기 지시어가 이전 헤더를 대체하지 않음을 확인한다. */
    public void testNoFallbackAndNoReportOnlyEnforcement() {
        ResourceResponse response = new ResourceResponse(TARGET);
        response.addHeader("Content-Security-Policy", "default-src 'none'");
        response.addHeader("Content-Security-Policy-Report-Only", "frame-ancestors 'none'");
        Check.isTrue(FrameEmbeddingPolicy.from(response).permits(Arrays.asList(OTHER)), "neither list controls embedding");
        response.addHeader("X-Frame-Options", "SAMEORIGIN");
        Check.isTrue(FrameEmbeddingPolicy.from(response).permits(Arrays.asList(SELF)), "report-only does not override SAMEORIGIN");
        Check.isTrue(!FrameEmbeddingPolicy.from(response).permits(Arrays.asList(OTHER)), "XFO still blocks nonmatching origin");
    }

    /** Reports a single violation per response policy using the protected URL rather than a container URL.
     * 컨테이너 주소 대신 보호 응답 주소로 정책마다 위반을 한 번 보고한다. */
    public void testEmbeddingViolationsUseTheFinalResponseAndItsDisposition() {
        ResourceResponse redirected = new ResourceResponse("https://start.example.net/redirect");
        redirected.setFinalUrl(TARGET);
        redirected.addHeader("Content-Security-Policy", "frame-ancestors 'self'");
        redirected.addHeader("Content-Security-Policy-Report-Only", "frame-ancestors 'none' 'report-sample'");
        redirected.addHeader("X-Frame-Options", "DENY");
        final List<ContentSecurityPolicy.Violation> violations = new ArrayList<ContentSecurityPolicy.Violation>();
        ContentSecurityPolicy.ViolationListener listener = new ContentSecurityPolicy.ViolationListener() {
            /** Keeps each policy violation for assertions. / 각 정책 위반을 검증용으로 보관한다.
             * @param violation one policy violation / 정책 위반 하나 */
            public void violated(ContentSecurityPolicy.Violation violation) {
                violations.add(violation);
            }
        };
        FrameEmbeddingPolicy policy = FrameEmbeddingPolicy.from(redirected);
        Check.isTrue(policy.check(Arrays.asList(SELF, SELF), listener), "the report-only policy does not affect CSP precedence over XFO");
        Check.equal(1, violations.size(), "report-only disposition produces a report for one independent policy");
        Check.isTrue(violations.get(0).isReportOnly(), "response policy disposition");
        Check.equal(TARGET, violations.get(0).getResource(), "protected final response URL");
        Check.equal("frame-ancestors", violations.get(0).getEffectiveDirective(), "response directive");
        Check.equal("", violations.get(0).getSample(), "ancestors never expose a source sample");

        violations.clear();
        Check.isFalse(policy.check(Arrays.asList(SELF, OTHER, Origin.opaque()), listener), "one failing ancestor is sufficient to block");
        Check.equal(2, violations.size(), "one result from each policy regardless of the number of failing ancestors");
        Check.isFalse(violations.get(0).isReportOnly(), "enforced response policy");
        violations.clear();
        Check.isTrue(policy.check(Collections.<Origin>emptyList(), listener), "top-level responses do not have any embedding violation");
        Check.equal(0, violations.size(), "top-level response does not report");
    }

    /** Creates an embedding policy from one or more legacy header fields. / 이전 헤더 필드들로 삽입 정책을 만든다.
     * @param values X-Frame-Options values / X-Frame-Options 값
     * @return a policy for the test destination / 시험 목적지의 삽입 정책 */
    private static FrameEmbeddingPolicy policy(String... values) {
        ResourceResponse response = new ResourceResponse(TARGET);
        // 응답에서 받은 각 필드를 그대로 추가한다.
        for (String value : values) {
            response.addHeader("X-Frame-Options", value);
        }
        return FrameEmbeddingPolicy.from(response);
    }
}
