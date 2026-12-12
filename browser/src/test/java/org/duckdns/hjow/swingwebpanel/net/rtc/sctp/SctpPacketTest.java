package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.Arrays;
import java.util.Collections;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests SCTP framing and independent CRC32C byte vectors. / SCTP 프레이밍과 독립 CRC32C 바이트 벡터를 시험한다. */
public final class SctpPacketTest {
    /** COOKIE ECHO plus DATA with a CRC32C from JDK 25. / JDK 25의 CRC32C를 적용한 COOKIE ECHO와 DATA. */
    private static final String BUNDLE = "13881b58fedcba9872cb518e0a0000071234560000030011012345670000abcd0000003355000000";
    /** Same chunk values with nonzero padding and a valid CRC. / 같은 청크 값에 0이 아닌 패딩과 유효 CRC를 적용한 벡터. */
    private static final String NONZERO_PADDING = "13881b58fedcba98bde8edb20a000007123456aa00030011012345670000abcd0000003355bbccdd";
    /** INIT packet with a zero verification tag. / 검증 태그가 0인 INIT 패킷. */
    private static final String INIT = "138813880000000051497d4b0100001462fd81060002000001000100edc87650";

    /** Creates the suite. / 시험 모음을 만든다. */
    public SctpPacketTest() {
    }

    /** Matches the independent CRC and padding for two chunks. / 두 청크의 CRC와 패딩을 독립 바이트와 대조한다. */
    public void testIndependentBundleAndOffset() {
        byte[] wire = hex(BUNDLE);
        byte[] buffer = new byte[wire.length + 15];
        Arrays.fill(buffer, (byte) 0x7f);
        System.arraycopy(wire, 0, buffer, 9, wire.length);
        SctpPacket packet = SctpPacket.parse(buffer, 9, wire.length);
        Check.equal(5000, packet.getSourcePort(), "sender port");
        Check.equal(7000, packet.getDestinationPort(), "receiver port");
        Check.equal(Long.valueOf(0xfedcba98L), Long.valueOf(packet.getVerificationTag()), "unsigned verification tag");
        Check.equal(2, packet.getChunks().size(), "two aligned chunks");
        Chunk cookie = packet.getChunks().get(0);
        Chunk data = packet.getChunks().get(1);
        Check.equal(10, cookie.getType(), "first chunk is COOKIE ECHO");
        Check.equal(0, data.getType(), "second chunk is DATA");
        Check.equal(3, data.getFlags(), "DATA flags");
        Check.isTrue(Arrays.equals(hex("123456"), cookie.getValue()), "cookie excludes padding");
        Check.isTrue(Arrays.equals(hex("012345670000abcd0000003355"), data.getValue()), "data excludes padding");
        Check.isTrue(Arrays.equals(wire, SctpPacket.encode(5000, 7000, 0xfedcba98L, packet.getChunks())), "independent checksum bytes");
        Check.isTrue(Arrays.equals(wire, Arrays.copyOfRange(buffer, 9, 9 + wire.length)), "parse leaves receive buffer unchanged");
        buffer[25] = 0;
        cookie.getValue()[0] = 0;
        Check.equal(0x12, cookie.getValue()[0], "packet owns its payload");
    }

    /** Reads an INIT and accepts a peer's valid nonzero padding. / INIT와 유효 체크섬을 가진 상대의 0이 아닌 패딩을 읽는다. */
    public void testInitiationAndUnspecifiedPadding() {
        byte[] init = hex(INIT);
        SctpPacket opening = SctpPacket.parse(init, 0, init.length);
        Check.equal(Long.valueOf(0), Long.valueOf(opening.getVerificationTag()), "INIT verification tag");
        Check.isTrue(Arrays.equals(init, SctpPacket.encode(5000, 5000, 0, opening.getChunks())), "INIT bytes");
        byte[] padded = hex(NONZERO_PADDING);
        SctpPacket packet = SctpPacket.parse(padded, 0, padded.length);
        Check.isTrue(Arrays.equals(hex(BUNDLE), SctpPacket.encode(5000, 7000, 0xfedcba98L, packet.getChunks())),
                "receive ignores padding but sender emits zero padding");
    }

    /** Rejects damaged and truncated packets and valid CRCs over invalid lengths. / 손상·잘림과 유효한 CRC를 가진 잘못된 길이를 거부한다. */
    public void testInvalidLengthsAndChecksum() {
        byte[] corrupted = hex(BUNDLE);
        corrupted[corrupted.length - 1] ^= 1;
        badPacket(corrupted);
        badPacket(hex("13881b58fedcba98c78c89690a00000312345600"));
        badPacket(hex("13881b58fedcba98583ae34d0a000007123456"));
        badPacket(hex("13881b58fedcba980e58ccdc0a00000912345600"));
        badPacket(Arrays.copyOf(corrupted, 12));
        badPacket(hex("13881b58fedcba986d035a190100001462fd81060002000001000100edc87650"));
    }

    /** Checks sender constraints and immutable unknown types. / 송신 제약 및 유형을 모르는 불변 청크를 확인한다. */
    public void testRejectsInvalidBundlesAndPreservesUnknownChunks() {
        byte[] supplied = new byte[] { 7 };
        Chunk unknown = Chunk.of(0x82, 0xff, supplied);
        supplied[0] = 5;
        byte[] wire = SctpPacket.encode(65535, 1, 0xffffffffL, Collections.singletonList(unknown));
        SctpPacket parsed = SctpPacket.parse(wire, 0, wire.length);
        Check.equal(130, parsed.getChunks().get(0).getType(), "unknown chunk type retained for association");
        Check.equal(255, parsed.getChunks().get(0).getFlags(), "raw flags retained");
        Check.equal(7, parsed.getChunks().get(0).getValue()[0], "constructor copies payload");
        try {
            parsed.getChunks().clear();
            throw new AssertionError("mutable SCTP chunks");
        } catch (UnsupportedOperationException expected) {
            Check.equal(1, parsed.getChunks().size(), "receive chunks remain intact");
        }
        try {
            SctpPacket.encode(5000, 65535, 0, Arrays.asList(Chunk.of(1, 0, new byte[16]), unknown));
            throw new AssertionError("bundled INIT was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("bundle"), "bundle diagnostic");
        }
        try {
            SctpPacket.encode(0, 65535, 0, Collections.singletonList(unknown));
            throw new AssertionError("zero SCTP port was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("header"), "header diagnostic");
        }
    }

    /** Ensures a malformed packet is rejected. / 잘못된 패킷이 거부되는지 확인한다.
     * @param wire malformed wire data / 잘못된 전송 데이터 */
    private static void badPacket(byte[] wire) {
        try {
            SctpPacket.parse(wire, 0, wire.length);
            throw new AssertionError("invalid SCTP packet was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "framing diagnostic");
        }
    }

    /** Decodes a fixed hexadecimal test vector. / 고정 16진수 시험 벡터를 읽는다.
     * @param text ASCII hexadecimal digits / ASCII 16진수 숫자
     * @return decoded bytes / 복호한 바이트 */
    private static byte[] hex(String text) {
        byte[] bytes = new byte[text.length() / 2];
        // 두 자리로 한 바이트를 구성한다.
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(text.substring(i * 2, i * 2 + 2), 16);
        }
        return bytes;
    }
}
