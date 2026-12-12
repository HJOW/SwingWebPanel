package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.Attribute;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests byte-exact STUN framing, including RFC 5769 packet boundaries. / RFC 5769 패킷 경계를 포함한 바이트 단위 STUN 프레이밍을 시험한다. */
public final class StunMessageTest {
    /** RFC 5769 §2.1 Binding request, retaining its nonzero padding. / 0이 아닌 패딩을 포함한 RFC 5769 §2.1 Binding 요청. */
    static final String REQUEST = "000100582112a442b7e7a701bc34d686fa87dfae802200105354554e207465737420636c69656e74"
            + "002400046e0001ff80290008932ff9b151263b36000600096576746a3a68367659202020000800149aeaa70cbfd8cb56781ef2b5b2d3f249c1b571a2"
            + "80280004e57a3bcf";

    /** Creates the suite. / 시험 모음을 만든다. */
    public StunMessageTest() {
    }

    /** Decodes the RFC Binding request while keeping values separate from padding. / 값과 패딩을 구분해 RFC Binding 요청을 해석한다. */
    public void testRfc5769RequestAndNonzeroPadding() {
        byte[] wire = bytes(REQUEST);
        byte[] buffer = new byte[wire.length + 13];
        System.arraycopy(wire, 0, buffer, 7, wire.length);
        StunMessage message = StunMessage.parse(buffer, 7, wire.length);
        Check.equal(MessageClass.REQUEST, message.getMessageClass(), "class");
        Check.equal(StunMessage.BINDING, message.getMethod(), "method");
        Check.isTrue(Arrays.equals(bytes("b7e7a701bc34d686fa87dfae"), message.getTransactionId()), "transaction ID");
        Check.equal(6, message.getAttributes().size(), "ordered attributes");
        Attribute username = message.getAttribute(0x0006);
        Check.isTrue(username.isRequired(), "required USERNAME");
        Check.equal(60, username.offset(), "offset of the unpadded username header");
        Check.isTrue(Arrays.equals(bytes("6576746a3a68367659"), username.getValue()), "nine bytes, excluding padding");
        Check.isFalse(message.getAttributes().get(0).isRequired(), "optional SOFTWARE");
        Check.isTrue(Arrays.equals(wire, message.getEncoded()), "preserves the entire datagram");
        buffer[7 + 8] = 0;
        username.getValue()[0] = 0;
        message.getEncoded()[8] = 0;
        Check.isTrue(Arrays.equals(wire, message.getEncoded()), "independent receive buffer and return values");
    }

    /** Writes padded values, zero-length attributes and class bits. / 패딩된 값, 빈 속성과 클래스 비트를 쓴다. */
    public void testBuilderRoundTripsEveryClassAndMethodBits() {
        byte[] id = bytes("b7e7a701bc34d686fa87dfae");
        for (MessageClass kind : MessageClass.values()) { // 클래스가 메서드의 높은 비트를 변경하지 않는지 모두 확인한다.
            StunMessage.Builder writer = new StunMessage.Builder(0xabc, kind, id);
            writer.add(0x0025, new byte[0]).add(0x8001, bytes("aabbcc")).add(0x8001, bytes("ff"));
            byte[] wire = writer.encode();
            StunMessage message = StunMessage.parse(wire, 0, wire.length);
            Check.equal(0xabc, message.getMethod(), "method bits");
            Check.equal(kind, message.getMessageClass(), "class bits");
            Check.equal(3, message.getAttributes().size(), "duplicate attributes kept");
            Check.equal(0, message.getAttribute(0x0025).getValue().length, "flag attribute");
            Check.equal(0, wire[31], "padding byte is zero");
            Check.isTrue(Arrays.equals(bytes("aabbcc"), message.getAttribute(0x8001).getValue()), "first matching attribute");
        }
    }

    /** Rejects malformed size, header and individual attribute boundaries. / 잘못된 크기, 헤더와 개별 속성 경계를 거부한다. */
    public void testRejectsInvalidDatagramExtentAndFraming() {
        byte[] wire = bytes(REQUEST);
        for (int length = 0; length < wire.length; length++) { // 모든 잘린 길이를 확인해 데이터그램 끝을 읽지 않게 한다.
            reject(wire, 0, length);
        }
        reject(wire, -1, wire.length);
        reject(wire, 1, wire.length);
        reject(wire, 0, Integer.MAX_VALUE);
        byte[] changed = wire.clone();
        changed[0] = (byte) 0x80;
        reject(changed, 0, changed.length);
        changed = wire.clone();
        changed[4] = 0;
        reject(changed, 0, changed.length);
        changed = wire.clone();
        changed[22] = (byte) 0xff;
        reject(changed, 0, changed.length);
        changed = Arrays.copyOf(wire, wire.length + 1);
        changed[3]++;
        reject(changed, 0, changed.length);
    }

    /** Parses hexadecimal RFC test data. / RFC의 16진 시험 데이터를 해석한다.
     * @param value hexadecimal digits / 16진 숫자
     * @return encoded bytes / 인코딩된 바이트 */
    static byte[] bytes(String value) {
        byte[] result = new byte[value.length() / 2];
        for (int i = 0; i < result.length; i++) { // 두 자리씩 전송 바이트로 변환한다.
            result[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        }
        return result;
    }

    /** Requires a framing failure rather than an out-of-range read. / 범위를 벗어난 읽기 없이 프레이밍 오류를 요구한다.
     * @param packet receive buffer / 수신 버퍼
     * @param offset first byte / 첫 바이트
     * @param length invalid length or packet extent / 잘못된 길이 또는 패킷 범위 */
    private static void reject(byte[] packet, int offset, int length) {
        try {
            StunMessage.parse(packet, offset, length);
            throw new AssertionError("malformed STUN framing was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "failure identifies the framing error");
        }
    }
}
