package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.DcepMessage.Payload;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests DCEP control and WebRTC user payload encodings. / DCEP 제어 및 WebRTC 사용자 페이로드 인코딩을 시험한다. */
public final class DcepMessageTest {
    /** OPEN with unordered lifetime policy, a two-character Korean label and an ASCII protocol. / 비순차 시간 제한 정책, 한글 두 글자 이름과 ASCII 프로토콜의 OPEN. */
    private static final byte[] OPEN = { 3, (byte) 0x82, 1, 0, (byte) 0xe0, 0, 0, -1, 0, 6, 0, 3,
            (byte) 0xec, (byte) 0xb1, (byte) 0x84, (byte) 0xeb, (byte) 0x84, (byte) 0x90, 'x', '/', '1' };

    /** Creates the suite. / 시험 모음을 만든다. */
    public DcepMessageTest() {
    }

    /** Verifies OPEN byte lengths, channel type and unsigned lifetime. / OPEN의 바이트 길이와 채널 유형 및 부호 없는 유효 시간을 검증한다. */
    public void testMultibyteOpen() {
        DcepMessage message = DcepMessage.parseOpen(OPEN);
        Check.equal("채널", message.label, "UTF-8 channel label");
        Check.equal("x/1", message.protocol, "application protocol");
        Check.isFalse(message.ordered, "unordered channel");
        Check.equal(256, message.priority, "network byte order priority");
        Check.equal(DcepMessage.LIFETIME, message.policy, "partial reliability due to lifetime");
        Check.equal(Long.valueOf(0xe00000ffL), Long.valueOf(message.reliability), "unsigned reliability parameter");
        Check.isTrue(Arrays.equals(OPEN, message.encodeOpen()), "exact wire encoding");
        byte[] reliable = OPEN.clone();
        reliable[1] = 0;
        Check.equal(Long.valueOf(0), Long.valueOf(DcepMessage.parseOpen(reliable).reliability), "reliable ignores the received parameter");
        byte[] rexmit = OPEN.clone();
        rexmit[1] = 1;
        Check.equal(DcepMessage.RETRANSMITS, DcepMessage.parseOpen(rexmit).policy, "retransmission-limited channel");
        Check.isTrue(DcepMessage.isAck(DcepMessage.encodeAck()), "single-byte acknowledgement");
        Check.isFalse(DcepMessage.isAck(new byte[] { 2, 0 }), "extra bytes do not form ACK");
    }

    /** Distinguishes text, binary and empty payloads at the SCTP boundary. / SCTP 경계에서 텍스트·바이너리·빈 페이로드를 구분한다. */
    public void testUserPayloadPpids() {
        Payload text = DcepMessage.text("웹\ud800");
        Check.equal(51, text.ppid, "text PPID");
        Check.equal("웹\ufffd", DcepMessage.decodeUser(text.ppid, text.bytes), "surrogates normalize to replacement character");
        byte[] original = { -1, 0, 10 };
        Payload binary = DcepMessage.binary(original);
        original[0] = 0;
        Check.equal(53, binary.ppid, "binary PPID");
        byte[] decoded = (byte[]) DcepMessage.decodeUser(binary.ppid, binary.bytes);
        Check.isTrue(Arrays.equals(new byte[] { -1, 0, 10 }, decoded), "binary bytes remain independent");
        Payload emptyText = DcepMessage.text("");
        Payload emptyBinary = DcepMessage.binary(new byte[0]);
        Check.equal(56, emptyText.ppid, "empty text PPID");
        Check.equal(57, emptyBinary.ppid, "empty binary PPID");
        Check.isTrue(Arrays.equals(new byte[1], emptyText.bytes), "empty text uses one byte on SCTP");
        Check.isTrue(Arrays.equals(new byte[1], emptyBinary.bytes), "empty binary uses one byte on SCTP");
        Check.equal("", DcepMessage.decodeUser(56, new byte[] { 1, 2 }), "ignore receive bytes for empty text");
        Check.equal(0, ((byte[]) DcepMessage.decodeUser(57, new byte[] { 1, 2 })).length, "ignore receive bytes for empty binary");
        try {
            DcepMessage.decodeUser(52, original);
            throw new AssertionError("deprecated PPID was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("protocol identifier"), "unsupported PPID diagnostic");
        }
    }

    /** Rejects unknown types and invalid UTF-8 or message lengths. / 알 수 없는 유형과 잘못된 UTF-8 또는 메시지 길이를 거부한다. */
    public void testInvalidOpens() {
        badOpen(Arrays.copyOf(OPEN, 11));
        badOpen(Arrays.copyOf(OPEN, OPEN.length - 1));
        badOpen(Arrays.copyOf(OPEN, OPEN.length + 1));
        byte[] malformed = OPEN.clone();
        malformed[1] = 0x13;
        badOpen(malformed);
        malformed = OPEN.clone();
        malformed[12] = (byte) 0x81;
        badOpen(malformed);
        malformed = OPEN.clone();
        malformed[12] = (byte) 0xed;
        malformed[13] = (byte) 0xa0;
        malformed[14] = (byte) 0x80;
        badOpen(malformed);
        char[] oversized = new char[21846];
        Arrays.fill(oversized, '채');
        try {
            new DcepMessage(new String(oversized), "", 0, 0, 0, true).encodeOpen();
            throw new AssertionError("DCEP label exceeds 65535 UTF-8 bytes but was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("UTF-8"), "UTF-8 byte limit diagnostic");
        }
    }

    /** Requires the DCEP parser to reject malformed OPEN bytes. / 잘못된 OPEN 바이트가 DCEP 파서에서 거부되는지 확인한다.
     * @param wire malformed DCEP message / 잘못된 DCEP 메시지 */
    private static void badOpen(byte[] wire) {
        try {
            DcepMessage.parseOpen(wire);
            throw new AssertionError("invalid DCEP OPEN was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("DCEP"), "open error diagnostic");
        }
    }
}
