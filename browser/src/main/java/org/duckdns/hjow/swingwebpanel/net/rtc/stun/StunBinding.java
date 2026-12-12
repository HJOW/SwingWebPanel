package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.Attribute;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;

/** One unauthenticated STUN server Binding transaction for gathering. / 후보 수집을 위한 인증 없는 STUN 서버 Binding 트랜잭션 하나. */
public final class StunBinding {
    /** The configured numeric UDP server endpoint. / 설정으로 지정한 숫자 UDP 서버 끝점. */
    private final InetSocketAddress server;
    /** The fresh identifier shared by all retries of this request. / 이 요청의 모든 재전송이 공유하는 새 식별자. */
    private final byte[] transaction = new byte[StunMessage.TRANSACTION_ID_SIZE];

    /** Creates a transaction for one server and one candidate socket. / 서버 하나와 후보 소켓 하나를 위한 트랜잭션을 만든다.
     * @param server resolved server endpoint / 해석한 서버 끝점
     * @param random unpredictable identifier source / 예측 불가 식별자의 공급자 */
    public StunBinding(InetSocketAddress server, SecureRandom random) {
        if (server == null || server.isUnresolved() || !isUnicast(server) || random == null) {
            throw new IllegalArgumentException("Invalid STUN server endpoint or identifier source");
        }
        this.server = server;
        random.nextBytes(transaction);
    }

    /** Encodes the request, with the same identifier in every retry. / 재전송마다 같은 식별자를 쓰는 요청을 인코딩한다.
     * @return Binding request without ICE credentials / ICE 자격 증명이 없는 Binding 요청 */
    public byte[] request() {
        return new StunMessage.Builder(StunMessage.BINDING, MessageClass.REQUEST, transaction).encode();
    }

    /** Accepts the mapped address from a matching STUN response. / 일치하는 STUN 응답에서 매핑한 주소를 받는다.
     * @param source source of the received datagram / 수신 데이터그램의 출처
     * @param response decoded datagram / 해석한 데이터그램
     * @return mapped endpoint, or null for a datagram outside this transaction or with a damaged fingerprint /
     *         매핑 끝점. 다른 트랜잭션이거나 지문이 손상된 데이터그램이면 null
     * @throws IOException if the matching response reports failure or has no usable mapping / 일치하는 응답이 오류를 알리거나 사용 가능한 매핑이 없을 때 */
    public InetSocketAddress mappedAddress(InetSocketAddress source, StunMessage response) throws IOException {
        MessageClass kind = response.getMessageClass();
        // 출처와 트랜잭션이 일치하는 응답만 서버 조회의 결과로 처리한다.
        if (!server.equals(source) || response.getMethod() != StunMessage.BINDING
                || (kind != MessageClass.SUCCESS_RESPONSE && kind != MessageClass.ERROR_RESPONSE)
                || !Arrays.equals(transaction, response.getTransactionId())
                || (response.getAttribute(StunIntegrity.FINGERPRINT) != null && !StunIntegrity.verifyFingerprint(response))) {
            return null;
        }
        if (kind == MessageClass.ERROR_RESPONSE) {
            throw new IOException("STUN server rejected the Binding request");
        }
        Attribute mapped = null;
        for (Attribute attribute : response.getAttributes()) { // 알려진 주소 속성만 해석하고 알 수 없는 필수 속성은 실패로 처리한다.
            int type = attribute.getType();
            if (type == StunAddress.XOR_MAPPED_ADDRESS) {
                if (mapped != null) {
                    throw new IOException("STUN Binding response has ambiguous mapped addresses");
                }
                mapped = attribute;
            } else if (attribute.isRequired() && type != StunAddress.MAPPED_ADDRESS) {
                throw new IOException("STUN Binding response has an unsupported required attribute");
            }
        }
        if (mapped == null) {
            throw new IOException("STUN Binding response omitted XOR-MAPPED-ADDRESS");
        }
        try {
            InetSocketAddress endpoint = StunAddress.decodeXor(mapped.getValue(), transaction);
            if (isUnicast(endpoint)) {
                return endpoint;
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid STUN mapped address", e);
        }
        throw new IOException("Invalid STUN mapped address");
    }

    /** Checks that a resolved endpoint can represent one UDP peer. / 해석된 끝점이 UDP 피어 하나를 나타내는지 검사한다.
     * @param endpoint resolved endpoint to check / 검사할 해석된 끝점
     * @return true for a concrete unicast address and nonzero port / 구체적인 유니캐스트 주소와 0이 아닌 포트면 true */
    private static boolean isUnicast(InetSocketAddress endpoint) {
        InetAddress address = endpoint.getAddress();
        return endpoint.getPort() > 0 && !address.isAnyLocalAddress() && !address.isMulticastAddress()
                && !"255.255.255.255".equals(address.getHostAddress());
    }
}
