package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunAddress;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunIntegrity;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests TURN method codes and address and datagram framing. / TURN 메서드 코드와 주소·데이터그램 프레이밍을 시험한다. */
public final class TurnWireTest {
    /** Nonzero fixture fields for testing the IPv6 transaction mask. / IPv6 트랜잭션 마스크를 시험할 0이 아닌 시험 필드. */
    private static final byte[] ID = { 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12 };

    /** Checks the UDP Allocate wire format and unsigned Refresh lifetimes. / UDP Allocate 전송 형식과 Refresh의 부호 없는 수명을 검사한다. */
    public void testAllocateAndRefreshBytes() {
        byte[] expected = ByteBuffer.allocate(28).putShort((short) 0x0003).putShort((short) 8).putInt(0x2112a442)
                .put(ID).putShort((short) 0x0019).putShort((short) 4).putInt(0x11000000).array();
        Check.isTrue(Arrays.equals(expected, TurnWire.allocate(ID, false).encode()), "UDP Allocate matches the wire registry");
        StunMessage request = parse(TurnWire.allocate(ID, true).encode());
        Check.isTrue(Arrays.equals(new byte[] { 2, 0, 0, 0 }, request.getAttribute(0x0017).getValue()), "IPv6 Allocate carries the family");
        StunMessage refresh = parse(TurnWire.refresh(ID, 0).encode());
        Check.equal(0x004, refresh.getMethod(), "Refresh method");
        Check.equal(Long.valueOf(0), Long.valueOf(TurnWire.lifetime(refresh.getAttribute(0x000d))), "lifetime zero deletes allocation");
        refresh = parse(TurnWire.refresh(ID, 0xffffffffL).encode());
        Check.equal(Long.valueOf(0xffffffffL), Long.valueOf(TurnWire.lifetime(refresh.getAttribute(0x000d))), "unsigned lifetime");
        try {
            TurnWire.lifetime(parse(new StunMessage.Builder(4, MessageClass.SUCCESS_RESPONSE, ID)
                    .add(0x000d, new byte[3]).encode()).getAttribute(0x000d));
            throw new AssertionError("Truncated lifetime accepted");
        } catch (IllegalArgumentException expectedFailure) {
            Check.equal("Invalid TURN LIFETIME length", expectedFailure.getMessage(), "fixed width checked");
        }
    }

    /** Checks the XOR target field, actual peer port and unpadded payload. / XOR 대상 필드와 실제 피어 포트 및 패딩 없는 페이로드를 검사한다.
     * @throws Exception if a fixture address cannot be parsed / 시험 주소를 해석하지 못했을 때 */
    public void testPermissionAndSendEndpoint() throws Exception {
        InetAddress address = InetAddress.getByName("192.0.2.9");
        StunMessage permission = parse(TurnWire.createPermission(ID, address).encode());
        Check.equal(0x008, permission.getMethod(), "CreatePermission method");
        Check.equal(new InetSocketAddress(address, 0), StunAddress.decodeXor(permission.getAttribute(0x0012).getValue(), ID), "permission applies to the IP");
        byte[] payload = { 9, 7, 6, 5, 4 };
        InetSocketAddress destination = new InetSocketAddress("2001:db8::6", 41001);
        StunMessage send = parse(TurnWire.send(ID, destination, payload));
        Check.equal(0x006, send.getMethod(), "Send method");
        Check.equal(MessageClass.INDICATION, send.getMessageClass(), "Send indication has no response");
        Check.equal(destination, StunAddress.decodeXor(send.getAttribute(0x0012).getValue(), ID), "IPv6 peer uses the actual destination port");
        Check.isTrue(Arrays.equals(payload, send.getAttribute(0x0013).getValue()), "padding is outside the payload");
        Check.equal(null, TurnWire.receive(send), "client will not process its own Send indication");
    }

    /** Accepts empty UDP content and rejects malformed attributes. / 빈 UDP 내용을 허용하고 잘못된 속성을 거부한다. */
    public void testDataIndicationFields() {
        InetSocketAddress source = new InetSocketAddress("192.0.2.81", 41000);
        StunMessage.Builder data = indication(source).add(0x0013, new byte[0]);
        byte[] wire = StunIntegrity.encode(data, null, true);
        TurnWire.PeerDatagram decoded = TurnWire.receive(parse(wire));
        Check.equal(source, decoded.source, "indication preserves peer endpoint");
        Check.equal(0, decoded.data.length, "UDP can send an empty payload");
        wire[wire.length - 1] ^= 1;
        Check.equal(null, TurnWire.receive(parse(wire)), "optional damaged fingerprint must be rejected");
        Check.equal(null, TurnWire.receive(parse(indication(source).encode())), "missing DATA");
        Check.equal(null, TurnWire.receive(parse(data.add(0x0013, new byte[4]).encode())), "duplicate DATA");
        Check.equal(null, TurnWire.receive(parse(indication(new InetSocketAddress("224.0.0.1", 41000)).add(0x0013, new byte[0]).encode())),
                "multicast cannot represent a peer");
        byte[] shortAddress = new StunMessage.Builder(0x007, MessageClass.INDICATION, ID)
                .add(0x0012, new byte[] { 0, 1, 2, 3 }).add(0x0013, new byte[0]).encode();
        Check.equal(null, TurnWire.receive(parse(shortAddress)), "invalid XOR address size");
    }

    /** Builds a Data indication with the given source. / 지정한 출처로 Data 통지 작성기를 만든다.
     * @param source observed source address / 관측한 출처 주소
     * @return indication before adding data / 데이터를 추가하기 전 통지 */
    private static StunMessage.Builder indication(InetSocketAddress source) {
        return new StunMessage.Builder(0x007, MessageClass.INDICATION, ID).add(0x0012, StunAddress.encodeXor(source, ID));
    }

    /** Parses a single complete datagram. / 완전한 데이터그램 하나를 해석한다.
     * @param wire serialized STUN packet / 직렬화한 STUN 패킷
     * @return parsed message / 해석한 메시지 */
    private static StunMessage parse(byte[] wire) {
        return StunMessage.parse(wire, 0, wire.length);
    }
}
