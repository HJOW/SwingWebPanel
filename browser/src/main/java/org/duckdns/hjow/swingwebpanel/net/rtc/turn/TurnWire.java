package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunAddress;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunIntegrity;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.Attribute;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;

/** Encodes TURN UDP allocation, permission and datagram attributes. / TURN UDP 할당, 권한과 데이터그램 속성을 인코딩한다. */
final class TurnWire {
    /** Allocates a relay endpoint. / 릴레이 끝점을 할당하는 메서드. */
    static final int ALLOCATE = 0x003;
    /** Extends or deletes an allocation. / 할당을 연장하거나 삭제하는 메서드. */
    static final int REFRESH = 0x004;
    /** Forwards a datagram from the client to a permitted peer. / 클라이언트에서 허용된 피어로 데이터그램을 보내는 메서드. */
    static final int SEND = 0x006;
    /** Relays a received peer datagram to the client. / 받은 피어 데이터그램을 클라이언트에 전달하는 메서드. */
    static final int DATA_INDICATION = 0x007;
    /** Installs a permission for a peer address. / 피어 주소에 대한 권한을 추가하는 메서드. */
    static final int CREATE_PERMISSION = 0x008;
    /** Unsigned lifetime in seconds. / 초 단위 부호 없는 수명 속성. */
    static final int LIFETIME = 0x000d;
    /** Encoded peer address. / 인코딩한 피어 주소 속성. */
    static final int XOR_PEER_ADDRESS = 0x0012;
    /** Contents of a relayed datagram. / 릴레이 데이터그램의 내용 속성. */
    static final int DATA = 0x0013;
    /** Server-assigned relay address. / 서버가 할당한 릴레이 주소 속성. */
    static final int XOR_RELAYED_ADDRESS = 0x0016;
    /** Requested relay IP address family. / 요청한 릴레이 IP 주소군 속성. */
    static final int REQUESTED_ADDRESS_FAMILY = 0x0017;
    /** Requested relay transport protocol. / 요청한 릴레이 전송 프로토콜 속성. */
    static final int REQUESTED_TRANSPORT = 0x0019;
    /** Optional ICMP error in a relayed datagram indication. / 릴레이 데이터그램 통지에서 선택 ICMP 오류 속성. */
    static final int ICMP = 0x8004;
    /** Unsigned 32-bit lifetime limit. / 부호 없는 32비트 수명 한도. */
    private static final long MAX_LIFETIME = 0xffffffffL;
    /** The UDP IP protocol number. / UDP IP 프로토콜 번호. */
    private static final byte UDP = 17;

    /** Utility class. / 유틸리티 클래스. */
    private TurnWire() {
    }

    /** Creates the TURN Allocate request fields prior to authentication. / 인증하기 전 TURN Allocate 요청의 필드를 만든다.
     * @param id transaction identifier / 트랜잭션 식별자
     * @param ipv6 whether an IPv6 relayed endpoint is requested / IPv6 릴레이 끝점을 요청하는지 여부
     * @return mutable request ready for authentication / 인증할 수 있는 가변 요청 작성기 */
    static StunMessage.Builder allocate(byte[] id, boolean ipv6) {
        StunMessage.Builder request = new StunMessage.Builder(ALLOCATE, MessageClass.REQUEST, id)
                .add(REQUESTED_TRANSPORT, new byte[] { UDP, 0, 0, 0 });
        if (ipv6) {
            request.add(REQUESTED_ADDRESS_FAMILY, new byte[] { 2, 0, 0, 0 });
        }
        return request;
    }

    /** Creates a Refresh request, including zero to delete the allocation. / 할당을 삭제하는 0도 지정할 수 있는 Refresh 요청을 만든다.
     * @param id transaction identifier / 트랜잭션 식별자
     * @param seconds requested lifetime in seconds / 요청 수명(초)
     * @return mutable request ready for authentication / 인증할 수 있는 가변 요청 작성기 */
    static StunMessage.Builder refresh(byte[] id, long seconds) {
        if (seconds < 0 || seconds > MAX_LIFETIME) {
            throw new IllegalArgumentException("Invalid TURN allocation lifetime");
        }
        return new StunMessage.Builder(REFRESH, MessageClass.REQUEST, id)
                .add(LIFETIME, ByteBuffer.allocate(4).putInt((int) seconds).array());
    }

    /** Creates a permission request for the peer's IP address. / 피어 IP 주소에 대한 권한 요청을 만든다.
     * @param id transaction identifier / 트랜잭션 식별자
     * @param peer concrete peer address / 구체적인 피어 주소
     * @return mutable request ready for authentication / 인증할 수 있는 가변 요청 작성기 */
    static StunMessage.Builder createPermission(byte[] id, InetAddress peer) {
        InetSocketAddress address = new InetSocketAddress(peer, 0);
        return new StunMessage.Builder(CREATE_PERMISSION, MessageClass.REQUEST, id)
                .add(XOR_PEER_ADDRESS, StunAddress.encodeXor(address, id));
    }

    /** Encodes one datagram to transmit through an existing TURN permission. / 기존 TURN 권한을 거쳐 전송할 데이터그램 하나를 인코딩한다.
     * @param id indication identifier / 통지 식별자
     * @param peer destination endpoint / 목적지 끝점
     * @param data UDP payload bytes / UDP 페이로드 바이트
     * @return framed Send indication / 프레이밍한 Send 통지 */
    static byte[] send(byte[] id, InetSocketAddress peer, byte[] data) {
        return new StunMessage.Builder(SEND, MessageClass.INDICATION, id)
                .add(XOR_PEER_ADDRESS, StunAddress.encodeXor(peer, id)).add(DATA, data).encode();
    }

    /** Reads the server's actual granted lifetime. Pass a field covered by response integrity. / 서버가 실제 허용한 수명을 읽는다. 응답 무결성이 보호하는 필드를 전달한다.
     * @param lifetime verified lifetime field / 검증한 수명 필드
     * @return unsigned seconds / 부호 없는 초
     * @throws IllegalArgumentException if the lifetime field is absent or mis-sized / 수명 필드가 없거나 크기가 다르면 */
    static long lifetime(Attribute lifetime) {
        if (lifetime == null || lifetime.getType() != LIFETIME) {
            throw new IllegalArgumentException("TURN response omitted LIFETIME");
        }
        byte[] value = lifetime.getValue();
        if (value.length != 4) {
            throw new IllegalArgumentException("Invalid TURN LIFETIME length");
        }
        return ByteBuffer.wrap(value).getInt() & MAX_LIFETIME;
    }

    /** Decodes a UDP Data indication from the allocation server. / 할당 서버에서 받은 UDP Data 통지를 해석한다.
     * @param message parsed indication from the expected TURN server / 예상 TURN 서버에서 수신해 해석한 통지
     * @return datagram or null for an invalid indication / 데이터그램. 잘못된 통지이면 null */
    static PeerDatagram receive(StunMessage message) {
        if (message.getMethod() != DATA_INDICATION || message.getMessageClass() != MessageClass.INDICATION
                || message.getAttribute(ICMP) != null
                || (message.getAttribute(StunIntegrity.FINGERPRINT) != null && !StunIntegrity.verifyFingerprint(message))) {
            return null;
        }
        Attribute peer = null;
        Attribute data = null;
        for (Attribute field : message.getAttributes()) { // 두 필수 속성을 각각 하나만 받고 알 수 없는 필수 속성은 거부한다.
            if (field.getType() == XOR_PEER_ADDRESS && peer == null) {
                peer = field;
            } else if (field.getType() == DATA && data == null) {
                data = field;
            } else if (field.isRequired()) {
                return null;
            }
        }
        if (peer == null || data == null) {
            return null;
        }
        try {
            InetSocketAddress endpoint = StunAddress.decodeXor(peer.getValue(), message.getTransactionId());
            InetAddress address = endpoint.getAddress();
            if (endpoint.getPort() == 0 || address.isAnyLocalAddress() || address.isMulticastAddress()
                    || "255.255.255.255".equals(address.getHostAddress())) {
                return null;
            }
            return new PeerDatagram(endpoint, data.getValue());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Holds a received datagram and its actual peer address. / 수신한 데이터그램과 실제 피어 주소를 담는다. */
    static final class PeerDatagram {
        /** Source observed by the relay server. / 릴레이 서버가 본 출처. */
        final InetSocketAddress source;
        /** Received application data excluding STUN padding. / STUN 패딩을 뺀 응용 수신 데이터. */
        final byte[] data;

        /** Takes ownership of the decoded datagram. / 해석한 데이터그램을 소유한다.
         * @param source peer endpoint / 피어 끝점
         * @param data owned unpadded payload bytes / 소유한 패딩 없는 페이로드 바이트 */
        PeerDatagram(InetSocketAddress source, byte[] data) {
            this.source = source;
            this.data = data;
        }
    }
}
