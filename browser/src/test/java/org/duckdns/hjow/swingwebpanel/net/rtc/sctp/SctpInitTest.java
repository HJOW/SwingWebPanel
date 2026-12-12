package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.Arrays;
import java.util.Collections;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpInit.Parameter;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests SCTP initialization fields, TLVs and cookie framing. / SCTP 초기화 필드, TLV와 쿠키 프레이밍을 시험한다. */
public final class SctpInitTest {
    /** Initiate tag, receive window, stream counts and initial TSN. / 초기화 태그·수신 윈도·스트림 수와 최초 TSN. */
    private static final byte[] FIXED = { (byte) 0xf2, (byte) 0xfd, (byte) 0x81, 6, 0, 2, 0, 0,
            (byte) 0xff, (byte) 0xff, 0, 1, (byte) 0xed, (byte) 0xc8, 0x76, 0x50 };

    /** Creates the suite. / 시험 모음을 만든다. */
    public SctpInitTest() {
    }

    /** Parses unsigned fixed fields and round-trips canonical INIT bytes. / 부호 없는 고정 필드를 읽고 정규 INIT 바이트를 왕복한다. */
    public void testFixedInitFields() {
        SctpInit init = SctpInit.parse(Chunk.of(SctpInit.INIT, 255, FIXED));
        Check.equal(SctpInit.INIT, init.type, "INIT");
        Check.equal(Long.valueOf(0xf2fd8106L), Long.valueOf(init.tag), "unsigned initiate tag");
        Check.equal(Long.valueOf(131072), Long.valueOf(init.receiveCredit), "receive window bytes");
        Check.equal(65535, init.outgoingStreams, "unsigned outgoing streams");
        Check.equal(1, init.incomingStreams, "incoming streams");
        Check.equal(Long.valueOf(0xedc87650L), Long.valueOf(init.initialTsn), "unsigned TSN");
        Check.equal(0, init.parameters.size(), "no optional parameters");
        Check.equal(0, init.encode().getFlags(), "reserved flags ignored and sent as zero");
        Check.isTrue(Arrays.equals(FIXED, init.encode().getValue()), "fixed fields use network order");
    }

    /** Preserves ordered parameters and raw state cookie without any padding. / 순서가 있는 매개변수와 패딩 없는 원시 상태 쿠키를 보존한다. */
    public void testInitAckAndRawCookieEcho() {
        byte[] cookie = { 0, 8, 9 };
        SctpInit init = new SctpInit(SctpInit.INIT_ACK, 7, 1500, 4, 7, 0xffffffffL, Arrays.asList(
                new Parameter(0x8008, new byte[] { 0x40 }), new Parameter(SctpInit.STATE_COOKIE, cookie)));
        cookie[0] = 1;
        byte[] value = init.encode().getValue();
        Check.equal(31, value.length, "only intermediate padding is included in chunk length");
        Check.equal(0, value[23], "intermediate parameter has three zero bytes");
        byte[] padded = Arrays.copyOf(value, 32);
        padded[31] = 99;
        SctpInit parsed = SctpInit.parse(Chunk.of(SctpInit.INIT_ACK, 0, padded));
        Check.equal(0x8008, parsed.parameters.get(0).type, "opaque optional parameter type");
        Check.equal(0x40, parsed.parameters.get(0).getValue()[0], "optional value does not include padding");
        byte[] wire = SctpPacket.encode(5000, 5001, 8, Collections.singletonList(parsed.encode()));
        SctpInit decoded = SctpInit.parse(SctpPacket.parse(wire, 0, wire.length).getChunks().get(0));
        Chunk echo = decoded.echo();
        Check.equal(SctpInit.COOKIE_ECHO, echo.getType(), "COOKIE ECHO");
        Check.isTrue(Arrays.equals(new byte[] { 0, 8, 9 }, SctpInit.readEcho(echo)), "echo is exact cookie value");
        SctpInit.checkCookieAck(SctpInit.acknowledgeCookie());
    }

    /** Rejects bad lengths, missing mandatory cookies and invalid fixed values. / 잘못된 길이, 필수 쿠키 누락 및 잘못된 고정 값을 거부한다. */
    public void testInvalidInitiationFieldsAndCookies() {
        badInit(SctpInit.INIT_ACK, FIXED);
        badInit(SctpInit.INIT_ACK, append(FIXED, new byte[] { 0, 7, 0, 4 }));
        badInit(SctpInit.INIT_ACK, append(FIXED, new byte[] { 0, 7, 0, 5, 1, 0, 0, 0, 0, 7, 0, 5, 2 }));
        badInit(SctpInit.INIT, append(FIXED, new byte[] { 0, 7, 0, 5, 1 }));
        badInit(SctpInit.INIT, append(FIXED, new byte[] { 0, 9, 0 }));
        badInit(SctpInit.INIT, append(FIXED, new byte[] { 0, 9, 0, 3 }));
        badInit(SctpInit.INIT, append(FIXED, new byte[] { 0, 9, 0, 6, 1 }));
        badInit(SctpInit.INIT, append(FIXED, new byte[] { 0, 9, 0, 5, 1, 0 }));
        byte[] invalid = FIXED.clone();
        Arrays.fill(invalid, 0, 4, (byte) 0);
        badInit(SctpInit.INIT, invalid);
        invalid = FIXED.clone();
        invalid[10] = 0;
        invalid[11] = 0;
        badInit(SctpInit.INIT, invalid);
        try {
            SctpInit.checkCookieAck(Chunk.of(SctpInit.COOKIE_ACK, 0, new byte[] { 1 }));
            throw new AssertionError("COOKIE ACK accepted a payload");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("COOKIE ACK"), "COOKIE ACK diagnostic");
        }
    }

    /** Appends a parameter encoding to fixed INIT bytes. / 고정 INIT 바이트에 매개변수 바이트를 붙인다.
     * @param fixed fixed fields / 고정 필드
     * @param tail encoded parameters / 인코딩한 매개변수
     * @return combined value / 합친 값 */
    private static byte[] append(byte[] fixed, byte[] tail) {
        byte[] result = Arrays.copyOf(fixed, fixed.length + tail.length);
        System.arraycopy(tail, 0, result, fixed.length, tail.length);
        return result;
    }

    /** Requires the parser to reject malformed initiation bytes. / 파서가 잘못된 초기화 바이트를 거부하는지 확인한다.
     * @param type INIT or INIT ACK / INIT 또는 INIT ACK
     * @param value malformed initiation value / 잘못된 초기화 값 */
    private static void badInit(int type, byte[] value) {
        try {
            SctpInit.parse(Chunk.of(type, 0, value));
            throw new AssertionError("invalid SCTP initiation was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "initiation error diagnostic");
        }
    }
}
