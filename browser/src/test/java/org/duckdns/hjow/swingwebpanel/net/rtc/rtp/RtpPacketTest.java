package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests RTP parser boundaries and VP8 payload descriptor fields. / RTP 파서 경계와 VP8 페이로드 서술자 필드를 시험한다. */
public final class RtpPacketTest {
    /** RTP version two, CSRC, header extension, media payload and four padding bytes. / RTP 버전 2, CSRC, 헤더 확장, 미디어 페이로드와 4바이트 패딩. */
    private static final byte[] RTP = { (byte) 0xb1, (byte) 0xe0, (byte) 0xff, (byte) 0xff,
            (byte) 0xfe, (byte) 0xdc, (byte) 0xba, (byte) 0x98, (byte) 0x81, 0x23, 0x45, 0x67,
            1, 2, 3, 4, (byte) 0xbe, (byte) 0xde, 0, 1, 0x11, 0x22, 0x33, 0x44, 0x10, 5, 6, 0, 0, 0, 4 };

    /** Creates the suite. / 시험 모음을 만든다. */
    public RtpPacketTest() {
    }

    /** Finds the media payload after CSRC and extension, excluding RTP padding. / CSRC 및 확장 뒤에 있는 패딩 없는 미디어 페이로드를 찾는다. */
    public void testRtpHeaderExtensionAndPadding() {
        byte[] buffer = new byte[RTP.length + 9];
        System.arraycopy(RTP, 0, buffer, 7, RTP.length);
        Check.equal(24, RtpPacket.headerLength(buffer, 7, RTP.length), "fixed header, one CSRC and one extension word");
        RtpPacket packet = RtpPacket.parse(buffer, 7, RTP.length);
        Check.equal(96, packet.getPayloadType(), "dynamic VP8 payload type");
        Check.isTrue(packet.hasMarker(), "end marker");
        Check.equal(65535, packet.getSequence(), "unsigned sequence");
        Check.equal(Long.valueOf(0xfedcba98L), Long.valueOf(packet.getTimestamp()), "unsigned timestamp");
        Check.equal(Long.valueOf(0x81234567L), Long.valueOf(packet.getSsrc()), "unsigned SSRC");
        Check.isTrue(Arrays.equals(new byte[] { 0x10, 5, 6 }, packet.getPayload()), "padding-free independent payload");
        buffer[7 + 24] = 0;
        Check.equal(0x10, packet.getPayload()[0] & 255, "packet preserves media bytes");
    }

    /** Rejects incomplete or inconsistent RTP framing. / 불완전하거나 일관되지 않은 RTP 프레이밍을 거부한다. */
    public void testBadRtpVersionCsrcExtensionAndPadding() {
        badRtp(Arrays.copyOf(RTP, 11));
        badRtp(Arrays.copyOf(RTP, 15));
        badRtp(Arrays.copyOf(RTP, 21));
        byte[] invalid = RTP.clone();
        invalid[invalid.length - 1] = 0;
        badRtp(invalid);
        invalid[invalid.length - 1] = 8;
        badRtp(invalid);
        invalid = RTP.clone();
        invalid[0] = 0x30;
        badRtp(invalid);
    }

    /** Parses extended VP8 fields and preserves actual compressed payload bytes. / 확장 VP8 필드를 읽고 실제 압축 페이로드 바이트를 보존한다. */
    public void testVp8PictureIdsTemporalLayersAndReservedBits() {
        byte[] extended = { (byte) 0xf8, (byte) 0xff, (byte) 0x8f, (byte) 0xab, (byte) 200, (byte) 0xa3, 6, 1 };
        Vp8RtpPayload payload = Vp8RtpPayload.parse(extended);
        Check.isTrue(payload.isPartitionStart(), "partition start bit");
        Check.isTrue(payload.isFrameStart(), "reserved bits do not change the partition zero start");
        Check.isTrue(payload.isNonReference(), "non-reference indication");
        Check.equal(0x0fab, payload.getPictureId(), "15-bit picture ID");
        Check.equal(200, payload.getBaseIndex(), "temporal base index");
        Check.equal(2, payload.getTemporalLayer(), "temporal layer");
        Check.isTrue(payload.isLayerSync(), "layer sync flag");
        Check.equal(3, payload.getKeyIndex(), "key index");
        Check.isTrue(Arrays.equals(new byte[] { 6, 1 }, payload.getData()), "only the compressed bytes remain");
        Vp8RtpPayload simple = Vp8RtpPayload.parse(new byte[] { (byte) 0x97, (byte) 0x80, 127, 5 });
        Check.equal(7, simple.getPartition(), "largest partition index");
        Check.isFalse(simple.isFrameStart(), "beginning of partition seven is not beginning of frame");
        Check.equal(127, simple.getPictureId(), "7-bit PictureID");
        Check.equal(-1, simple.getTemporalLayer(), "absent optional temporal field");
    }

    /** Rejects truncated and inconsistent VP8 descriptors. / 잘렸거나 일관되지 않은 VP8 서술자를 거부한다. */
    public void testInvalidVp8Descriptor() {
        badVp8(new byte[0]);
        badVp8(new byte[] { 0x10 });
        badVp8(new byte[] { (byte) 0x80 });
        badVp8(new byte[] { (byte) 0x80, (byte) 0x80, (byte) 0x80 });
        badVp8(new byte[] { (byte) 0x80, 0x40, 1, 5 });
    }

    /** Requires RTP framing to reject an invalid datagram. / 잘못된 데이터그램을 RTP 프레이밍이 거부하는지 확인한다.
     * @param wire malformed packet / 형식이 잘못된 패킷 */
    private static void badRtp(byte[] wire) {
        try {
            RtpPacket.parse(wire, 0, wire.length);
            throw new AssertionError("invalid RTP packet was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "RTP framing error");
        }
    }

    /** Requires invalid VP8 payload descriptors to be rejected. / 형식이 잘못된 VP8 페이로드 서술자가 거부되는지 확인한다.
     * @param wire malformed payload / 형식이 잘못된 페이로드 */
    private static void badVp8(byte[] wire) {
        try {
            Vp8RtpPayload.parse(wire);
            throw new AssertionError("invalid VP8 descriptor was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "VP8 descriptor error");
        }
    }
}
