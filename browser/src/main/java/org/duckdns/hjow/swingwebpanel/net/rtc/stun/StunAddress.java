package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;

/** Encodes and decodes STUN IPv4 and IPv6 endpoint attributes. / STUN의 IPv4·IPv6 끝점 속성을 인코딩하고 해석한다. */
public final class StunAddress {
    /** MAPPED-ADDRESS attribute type. / MAPPED-ADDRESS 속성 유형. */
    public static final int MAPPED_ADDRESS = 0x0001;
    /** XOR-MAPPED-ADDRESS attribute type. / XOR-MAPPED-ADDRESS 속성 유형. */
    public static final int XOR_MAPPED_ADDRESS = 0x0020;
    /** Address attribute prefix consisting of reserved byte, family and port. / 예약 바이트와 주소군, 포트로 이루어진 주소 속성 접두부. */
    private static final int PREFIX_SIZE = 4;
    /** Family code for IPv4. / IPv4 주소군 코드. */
    private static final int IPV4 = 1;
    /** Family code for IPv6. / IPv6 주소군 코드. */
    private static final int IPV6 = 2;

    /** Utility class. / 유틸리티 클래스. */
    private StunAddress() {
    }

    /** Encodes a numeric endpoint as a MAPPED-ADDRESS value. / 숫자 끝점을 MAPPED-ADDRESS 값으로 인코딩한다.
     * @param endpoint resolved local or peer endpoint / 해석된 로컬 또는 피어 끝점
     * @return attribute value / 속성 값 */
    public static byte[] encode(InetSocketAddress endpoint) {
        if (endpoint == null || endpoint.isUnresolved()) {
            throw new IllegalArgumentException("STUN requires a numeric endpoint");
        }
        byte[] address = endpoint.getAddress().getAddress();
        ByteBuffer value = ByteBuffer.allocate(PREFIX_SIZE + address.length);
        value.put((byte) 0).put((byte) (address.length == 4 ? IPV4 : IPV6)).putShort((short) endpoint.getPort()).put(address);
        return value.array();
    }

    /** Encodes an endpoint using the STUN cookie and transaction mask. / STUN 쿠키와 트랜잭션 마스크로 끝점을 인코딩한다.
     * @param endpoint resolved numeric endpoint / 해석된 숫자 끝점
     * @param transactionId datagram transaction identifier / 데이터그램 트랜잭션 식별자
     * @return XOR attribute value / XOR 속성 값 */
    public static byte[] encodeXor(InetSocketAddress endpoint, byte[] transactionId) {
        byte[] value = encode(endpoint);
        xor(value, transactionId);
        return value;
    }

    /** Decodes a plain STUN address attribute without DNS resolution. / DNS 해석 없이 평문 STUN 주소 속성을 읽는다.
     * @param value attribute value / 속성 값
     * @return numeric endpoint with the advertised port / 알린 포트를 가진 숫자 끝점 */
    public static InetSocketAddress decode(byte[] value) {
        int family = family(value);
        ByteBuffer input = ByteBuffer.wrap(value);
        int port = input.getShort(2) & 0xffff;
        input.position(PREFIX_SIZE);
        byte[] address = new byte[input.remaining()];
        input.get(address);
        try {
            InetAddress ip = family == IPV4 ? InetAddress.getByAddress(address) : Inet6Address.getByAddress(null, address, -1);
            return new InetSocketAddress(ip, port);
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("Invalid STUN address", e);
        }
    }

    /** Decodes a STUN XOR address, using the message transaction ID for IPv6. / IPv6에서 메시지 트랜잭션 ID를 사용해 STUN XOR 주소를 읽는다.
     * @param value attribute value, preserved by this operation / 이 작업이 변경하지 않는 속성 값
     * @param transactionId datagram transaction identifier / 데이터그램 트랜잭션 식별자
     * @return numeric endpoint / 숫자 끝점 */
    public static InetSocketAddress decodeXor(byte[] value, byte[] transactionId) {
        family(value);
        byte[] decoded = value.clone();
        xor(decoded, transactionId);
        return decode(decoded);
    }

    /** Checks that a value contains exactly the octets required by its address family. / 값에 주소군이 요구하는 정확한 바이트만 있는지 확인한다.
     * @param value received attribute value / 수신한 속성 값
     * @return IPv4 or IPv6 family code / IPv4 또는 IPv6 주소군 코드 */
    private static int family(byte[] value) {
        if (value == null || value.length < PREFIX_SIZE) {
            throw new IllegalArgumentException("Truncated STUN address");
        }
        int family = value[1] & 0xff;
        if ((family == IPV4 && value.length == PREFIX_SIZE + 4) || (family == IPV6 && value.length == PREFIX_SIZE + 16)) {
            return family;
        }
        throw new IllegalArgumentException("Invalid STUN address family or size");
    }

    /** Applies the same XOR to the port and address for encoding and decoding. / 인코딩·해석 모두 포트와 주소에 같은 XOR을 적용한다.
     * @param value valid address attribute value / 유효한 주소 속성 값
     * @param transactionId 96-bit identifier / 96비트 식별자 */
    private static void xor(byte[] value, byte[] transactionId) {
        if (transactionId == null || transactionId.length != StunMessage.TRANSACTION_ID_SIZE) {
            throw new IllegalArgumentException("Invalid STUN transaction identifier");
        }
        byte[] mask = ByteBuffer.allocate(16).putInt(StunMessage.COOKIE).put(transactionId).array();
        value[2] ^= mask[0];
        value[3] ^= mask[1];
        for (int i = PREFIX_SIZE; i < value.length; i++) { // IPv4는 쿠키만, IPv6는 추가 트랜잭션 바이트를 사용한다.
            value[i] ^= mask[i - PREFIX_SIZE];
        }
    }
}
