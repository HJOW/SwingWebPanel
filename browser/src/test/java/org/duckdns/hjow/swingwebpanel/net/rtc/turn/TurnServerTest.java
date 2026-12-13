package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies TURN URI parsing without external DNS. / 외부 DNS 없이 TURN URI 해석을 검증한다. */
public final class TurnServerTest {
    /** Checks host normalization, default ports and address literals. / 호스트 정규화와 기본 포트, 주소 리터럴을 확인한다. */
    public void testUdpEndpoints() {
        TurnServer basic = TurnServer.parse("turn:Relay.Example.invalid");
        TurnServer explicit = TurnServer.parse("TURN:relay.example.invalid:3478?Transport=UDP");
        Check.equal("relay.example.invalid", basic.getHost(), "normalized DNS name");
        Check.equal(3478, basic.getPort(), "RFC default port");
        Check.equal(basic, explicit, "explicit UDP equals implicit UDP");
        Check.equal(basic.hashCode(), explicit.hashCode(), "normalized hash code");
        Check.equal(65535, TurnServer.parse("turn:127.0.0.1:65535?transport=udp").getPort(), "high port");
        TurnServer ipv6 = TurnServer.parse("turn:[2001:DB8::7]:4000?transport=udp");
        Check.equal("[2001:db8::7]", ipv6.getHost(), "IPv6 literal");
        Check.equal(4000, ipv6.getPort(), "explicit IPv6 port");
        Check.equal(3478, TurnServer.parse("turn:[::1]").getPort(), "default IPv6 port");
    }

    /** Distinguishes valid unsupported transports from syntax errors. / 유효한 미지원 전송과 구문 오류를 구분한다. */
    public void testUnsupportedTransports() {
        reject("turn:relay.invalid?transport=tcp", UnsupportedOperationException.class);
        reject("turns:relay.invalid", UnsupportedOperationException.class);
        reject("turns:[::1]:5349?transport=tcp", UnsupportedOperationException.class);
        reject("turn:relay.invalid?transport=other-transport", UnsupportedOperationException.class);
        reject("turns:relay.invalid:65536?transport=tcp", IllegalArgumentException.class);
    }

    /** Rejects extra URI fields and unusable destinations. / 불필요한 URI 필드와 사용할 수 없는 목적지를 거부한다. */
    public void testInvalidUris() {
        String[] invalid = {null, "", "stun:relay.invalid", "turn:", "turn://relay.invalid",
            "turn:user:pass@relay.invalid", "turn:relay.invalid/", "turn:relay.invalid#tag",
            "turn:relay.invalid:", "turn:relay.invalid:0", "turn:relay.invalid:-1", "turn:relay.invalid:65536",
            "turn:2001:db8::1", "turn:[fe80::1%3]", "turn:[2001:::1]",
            "turn:relay.invalid?", "turn:relay.invalid?transport=", "turn:relay.invalid?transport=udp#tag",
            "turn:relay.invalid?transport=udp&transport=tcp", "turn:relay.invalid?other=udp"};
        // 잘못된 구문은 전송을 지원하지 않는다는 오류와 구별한다.
        for (String uri : invalid) {
            reject(uri, IllegalArgumentException.class);
        }
    }

    /** Checks how parsing rejects a URI. / URI 해석의 거부 방식을 확인한다.
     * @param uri input URI / 입력 URI
     * @param kind expected error class / 예상 오류 클래스 */
    private static void reject(String uri, Class<? extends RuntimeException> kind) {
        try {
            TurnServer.parse(uri);
        } catch (RuntimeException error) {
            Check.equal(kind, error.getClass(), "rejection for " + uri);
            return;
        }
        throw new AssertionError("Accepted TURN URI: " + uri);
    }
}
