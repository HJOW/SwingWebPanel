package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises server mapping separately from ICE peer authentication. / 피어 ICE 인증과 별도로 서버 주소 매핑을 검증한다. */
public final class StunBindingTest {
    /** Local server used to identify matching source endpoints. / 일치하는 출처 판단에 사용하는 로컬 서버. */
    private final InetSocketAddress server = new InetSocketAddress("127.0.0.1", 3478);
    /** Transaction used in one test only. / 시험 하나에서만 사용하는 트랜잭션. */
    private final StunBinding binding = new StunBinding(server, new SecureRandom());
    /** Parsed request with the transaction identifier. / 트랜잭션 식별자를 담은 해석된 요청. */
    private final StunMessage request = parse(binding.request());

    /** Checks the bare request and both mapped address families. / 속성 없는 요청과 매핑의 두 주소군을 확인한다.
     * @throws Exception if the transaction or fixture fails / 트랜잭션이나 시험 자료에 문제가 생길 때 */
    public void testBareBindingAndIpv4Ipv6Mappings() throws Exception {
        Check.equal(MessageClass.REQUEST, request.getMessageClass(), "Binding class");
        Check.equal(StunMessage.BINDING, request.getMethod(), "Binding method");
        Check.equal(0, request.getAttributes().size(), "server request contains no ICE credentials");
        Check.isTrue(Arrays.equals(binding.request(), binding.request()), "retry preserves identifier");
        Check.isFalse(Arrays.equals(binding.request(), new StunBinding(server, new SecureRandom()).request()), "new identifier");
        InetSocketAddress ipv4 = new InetSocketAddress(InetAddress.getByName("192.0.2.9"), 44001);
        InetSocketAddress ipv6 = new InetSocketAddress(InetAddress.getByName("2001:db8::10"), 44002);
        Check.equal(ipv4, binding.mappedAddress(server, parse(success(ipv4).encode())), "plain IPv4 response");
        byte[] signed = StunIntegrity.encode(success(ipv6).add(0x8022, new byte[] { 65 }), null, true);
        Check.equal(ipv6, binding.mappedAddress(server, parse(signed)), "IPv6 response with fingerprint and optional software");
    }

    /** Checks source endpoint, class, method, transaction and optional fingerprint. / 출처 끝점, 클래스, 메서드, 트랜잭션과 선택 지문을 확인한다.
     * @throws Exception if a bad datagram ends the transaction / 잘못된 데이터그램이 트랜잭션을 끝내면 */
    public void testUnrelatedResponsesAreIgnored() throws Exception {
        InetSocketAddress mapped = new InetSocketAddress("192.0.2.17", 44001);
        byte[] wire = StunIntegrity.encode(success(mapped), null, true);
        Check.equal(null, binding.mappedAddress(new InetSocketAddress(server.getAddress(), 3479), parse(wire)), "wrong source port");
        Check.equal(null, binding.mappedAddress(new InetSocketAddress("127.0.0.2", 3478), parse(wire)), "wrong source address");
        Check.equal(null, binding.mappedAddress(server, request), "request class");
        StunMessage.Builder wrongMethod = new StunMessage.Builder(3, MessageClass.SUCCESS_RESPONSE, request.getTransactionId());
        Check.equal(null, binding.mappedAddress(server, parse(wrongMethod.encode())), "wrong method");
        wire[wire.length - 1] ^= 1;
        Check.equal(null, binding.mappedAddress(server, parse(wire)), "damaged fingerprint");
        byte[] wrongTransaction = success(mapped).encode();
        wrongTransaction[19] ^= 1;
        Check.equal(null, binding.mappedAddress(server, parse(wrongTransaction)), "different transaction");
    }

    /** Rejects unsuccessful, ambiguous and unusable matching responses. / 실패하거나 모호하고 사용할 수 없는 일치 응답을 거부한다.
     * @throws Exception if fixture construction fails / 시험 자료 생성에 실패할 때 */
    public void testMatchingFailures() throws Exception {
        assertFailure(new StunMessage.Builder(StunMessage.BINDING, MessageClass.ERROR_RESPONSE, request.getTransactionId()));
        assertFailure(new StunMessage.Builder(StunMessage.BINDING, MessageClass.SUCCESS_RESPONSE, request.getTransactionId()));
        assertFailure(success(new InetSocketAddress("192.0.2.19", 0)));
        assertFailure(success(new InetSocketAddress("0.0.0.0", 44001)));
        assertFailure(success(new InetSocketAddress("224.0.0.1", 44001)));
        assertFailure(success(new InetSocketAddress("255.255.255.255", 44001)));
        InetSocketAddress valid = new InetSocketAddress("192.0.2.20", 44001);
        assertFailure(success(valid).add(0x007f, new byte[0]));
        assertFailure(success(valid).add(StunAddress.XOR_MAPPED_ADDRESS, StunAddress.encodeXor(valid, request.getTransactionId())));
        assertFailure(new StunMessage.Builder(StunMessage.BINDING, MessageClass.SUCCESS_RESPONSE, request.getTransactionId())
                .add(StunAddress.XOR_MAPPED_ADDRESS, new byte[4]));
    }

    /** Builds a success template with one mapped address. / 매핑 주소 하나가 있는 성공 메시지 틀을 만든다.
     * @param endpoint address to encode / 인코딩할 주소
     * @return matching success builder / 일치하는 성공 메시지 작성기 */
    private StunMessage.Builder success(InetSocketAddress endpoint) {
        byte[] id = request.getTransactionId();
        return new StunMessage.Builder(StunMessage.BINDING, MessageClass.SUCCESS_RESPONSE, id)
                .add(StunAddress.XOR_MAPPED_ADDRESS, StunAddress.encodeXor(endpoint, id));
    }

    /** Asserts that a matching server failure ends the transaction. / 일치하는 서버 오류가 트랜잭션을 끝내는지 확인한다.
     * @param builder matching failure message / 일치하는 실패 메시지 */
    private void assertFailure(StunMessage.Builder builder) {
        try {
            binding.mappedAddress(server, parse(builder.encode()));
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError("Invalid matching Binding response accepted");
    }

    /** Parses a datagram in its entirety. / 데이터그램 전체를 해석한다.
     * @param wire serialized datagram / 직렬화한 데이터그램
     * @return parsed message / 해석한 메시지 */
    private static StunMessage parse(byte[] wire) {
        return StunMessage.parse(wire, 0, wire.length);
    }
}
