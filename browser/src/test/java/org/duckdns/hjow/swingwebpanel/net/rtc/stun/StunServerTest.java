package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies STUN configuration without external DNS. / 외부 DNS 없이 STUN 구성을 검증한다. */
public final class StunServerTest {
    /** Accepts host names and numeric IPv6 and normalizes URI duplicates. / 호스트 이름과 숫자 IPv6를 받고 중복 URI를 정규화한다. */
    public void testHostAndPortForms() {
        StunServer basic = StunServer.parse("stun:Ice.Example.invalid");
        Check.equal("ice.example.invalid", basic.getHost(), "normalized DNS label");
        Check.equal(3478, basic.getPort(), "RFC default");
        StunServer equivalent = StunServer.parse("STUN:ICE.example.invalid:3478");
        Check.equal(basic, equivalent, "explicit default equals implicit default");
        Check.equal(basic.hashCode(), equivalent.hashCode(), "consistent duplicate hash");
        Check.equal(40001, StunServer.parse("stun:127.0.0.1:40001").getPort(), "numeric port");
        Check.equal("[2001:db8::1]", StunServer.parse("stun:[2001:DB8::1]:5000").getHost(), "numeric IPv6 literal");
    }

    /** Rejects credentials, extra URI fields and ambiguous addresses. / 자격 증명, 불필요한 URI 필드와 모호한 주소를 거부한다. */
    public void testInvalidAndUnsupportedForms() {
        reject("stuns:example.invalid");
        reject("turn:example.invalid");
        reject("stun://example.invalid");
        reject("stun:user@example.invalid");
        reject("stun:example.invalid/path");
        reject("stun:example.invalid?transport=udp");
        reject("stun:example.invalid#fragment");
        reject("stun:example.invalid:");
        reject("stun:example.invalid:0");
        reject("stun:example.invalid:65536");
        reject("stun:example.invalid:-1");
        reject("stun:2001:db8::1");
        reject("stun:[fe80::1%3]");
        reject("stun:");
    }

    /** Asserts that one input cannot create a server endpoint. / 입력 하나로 서버 끝점을 만들 수 없는지 확인한다.
     * @param uri malformed or unsupported URI / 잘못됐거나 지원하지 않는 URI */
    private static void reject(String uri) {
        try {
            StunServer.parse(uri);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Accepted invalid STUN URI: " + uri);
    }
}
