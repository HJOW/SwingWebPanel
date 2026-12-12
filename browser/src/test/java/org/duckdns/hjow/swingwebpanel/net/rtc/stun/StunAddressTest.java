package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.net.Inet6Address;
import java.net.InetSocketAddress;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks IPv4 and IPv6 STUN address values against the standard responses. / 표준 응답의 IPv4·IPv6 STUN 주소 값을 검사한다. */
public final class StunAddressTest {
    /** RFC 5769 §2.2 response with IPv4 endpoint and signed fields. / IPv4 끝점과 서명한 필드를 담은 RFC 5769 §2.2 응답. */
    private static final String RESPONSE_V4 = "0101003c2112a442b7e7a701bc34d686fa87dfae8022000b7465737420766563746f7220"
            + "002000080001a147e112a643000800142b91f599fd9e90c38c7489f92af9ba53f06be7d780280004c07d4c96";
    /** RFC 5769 §2.3 response with IPv6 endpoint and signed fields. / IPv6 끝점과 서명한 필드를 담은 RFC 5769 §2.3 응답. */
    private static final String RESPONSE_V6 = "010100482112a442b7e7a701bc34d686fa87dfae8022000b7465737420766563746f7220"
            + "002000140002a1470113a9faa5d3f179bc25f4b5bed2b9d900080014a382954e4be67bf11784c97c8292c275bfe3ed4180280004c8fb0b4c";

    /** Creates the suite. / 시험 모음을 만든다. */
    public StunAddressTest() {
    }

    /** Checks both complete RFC answers and the encoded addresses. / RFC 응답 두 개를 모두 검증하고 인코딩 주소를 확인한다. */
    public void testRfc5769MappedAddresses() {
        compare(RESPONSE_V4, "c0000201");
        compare(RESPONSE_V6, "20010db8123456780011223344556677");
    }

    /** Checks the wire family is retained for an IPv4-mapped IPv6 address. / IPv4 매핑 IPv6 주소의 전송 주소군을 유지하는지 검사한다. */
    public void testPlainAddressesAndReservedByte() {
        byte[] v6 = StunMessageTest.bytes("ff02ffff00000000000000000000ffffc0000201");
        InetSocketAddress address = StunAddress.decode(v6);
        Check.isTrue(address.getAddress() instanceof Inet6Address, "explicit IPv6 family retained");
        Check.equal(65535, address.getPort(), "port is unsigned");
        v6[0] = 0;
        Check.isTrue(Arrays.equals(v6, StunAddress.encode(address)), "reserved byte cleared on send");
    }

    /** Rejects mismatching addresses without resolving them through DNS. / 맞지 않는 주소를 DNS에 조회하지 않고 거부한다. */
    public void testRejectsUnavailableAndTruncatedAddresses() {
        invalid("0001ffffc00002");
        invalid("0001ffffc000020100");
        invalid("0003ffffc0000201");
        try {
            StunAddress.encode(InetSocketAddress.createUnresolved("example.invalid", 5001));
            throw new AssertionError("unresolved address was encoded");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "failure identifies unresolved address");
        }
    }

    /** Verifies an authenticated response and compares its address with the expected bytes. / 인증된 응답을 검증하고 주소를 기대 바이트와 비교한다.
     * @param vector RFC response / RFC 응답
     * @param expectedAddress address in hexadecimal / 16진 주소 */
    private static void compare(String vector, String expectedAddress) {
        byte[] wire = StunMessageTest.bytes(vector);
        StunMessage message = StunMessage.parse(wire, 0, wire.length);
        Check.isTrue(StunIntegrity.verifyIntegrity(message, StunIntegrityTest.KEY), "RFC response HMAC");
        Check.isTrue(StunIntegrity.verifyFingerprint(message), "RFC response fingerprint");
        byte[] attribute = StunIntegrity.authenticatedAttribute(message, StunAddress.XOR_MAPPED_ADDRESS).getValue();
        InetSocketAddress address = StunAddress.decodeXor(attribute, message.getTransactionId());
        Check.equal(32853, address.getPort(), "unmasked port");
        Check.isTrue(Arrays.equals(StunMessageTest.bytes(expectedAddress), address.getAddress().getAddress()), "unmasked IP address");
        Check.isTrue(Arrays.equals(attribute, StunAddress.encodeXor(address, message.getTransactionId())), "RFC address round trip");
    }

    /** Requires invalid family or length to be rejected. / 잘못된 주소군이나 길이의 거부를 확인한다.
     * @param value invalid plain STUN address / 잘못된 평문 STUN 주소 */
    private static void invalid(String value) {
        try {
            StunAddress.decode(StunMessageTest.bytes(value));
            throw new AssertionError("invalid address was decoded");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "failure identifies invalid address");
        }
    }
}
