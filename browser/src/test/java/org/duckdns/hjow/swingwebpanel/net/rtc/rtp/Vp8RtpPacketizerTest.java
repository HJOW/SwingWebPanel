package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks VP8 fragment descriptors, transmission clock and recovery. / VP8 조각 설명자, 전송 시계와 회복을 확인한다. */
public final class Vp8RtpPacketizerTest {
    /** Creates the packetizer tests. / 패킷 생성 시험을 만든다. */
    public Vp8RtpPacketizerTest() {
    }

    /** Verifies multi-fragment packetization, wrapping counters and a missing fragment. / 다중 조각 패킷 생성, 카운터 랩과 빠진 조각을 검증한다. */
    public void testFragmentedFrameAndClock() {
        byte[] frame = new byte[2681];
        for (int i = 1; i < frame.length; i++) { // 조각 경계를 가로질러 구분할 수 있는 바이트를 채운다.
            frame[i] = (byte) (i * 11);
        }
        Vp8RtpPacketizer sender = new Vp8RtpPacketizer(101, 8L, 65535, 0xfffffff0L, 32767);
        Vp8RtpAssembler receiver = new Vp8RtpAssembler(101, 8L);
        byte[][] wire = sender.packetize(frame, 500000000L);
        Check.equal(3, wire.length, "splits sufficiently large pictures into three fragments");
        Check.equal(65535, packet(wire[0]).getSequence(), "first unsigned RTP sequence");
        Check.equal(0, packet(wire[1]).getSequence(), "second packet wraps the sequence");
        Check.equal(1, packet(wire[2]).getSequence(), "third fragment continues the sequence");
        Check.equal(null, receiver.offer(packet(wire[0])), "start of incomplete picture");
        Check.equal(null, receiver.offer(packet(wire[2])), "marker alone does not bypass missing bytes");
        Vp8RtpAssembler.Frame recovered = receiver.offer(packet(wire[1]));
        Check.isTrue(Arrays.equals(frame, recovered.getData()), "exact picture after reordered fragments");
        Check.equal(0xfffffff0L, recovered.getTimestamp(), "unsigned RTP timestamp");
        Check.equal(32767, recovered.getPictureId(), "initial long PictureID");

        byte[][] missing = sender.packetize(frame, 520000000L);
        Check.equal(null, receiver.offer(packet(missing[0])), "start of a picture which will be lost");
        Check.equal(null, receiver.offer(packet(missing[2])), "incomplete frame stays unavailable");
        byte[] key = { 0, 11, 20 };
        recovered = receiver.offer(packet(sender.packetize(key, 540000000L)[0]));
        Check.isTrue(recovered.isKeyFrame() && recovered.isDiscontinuous(), "loss recovers at the following key picture");
        Check.isTrue(Arrays.equals(key, recovered.getData()), "missing fragments do not corrupt the following picture");
        Check.equal(1, recovered.getPictureId(), "PictureID wrap and missing picture");
        Check.equal(3584L, recovered.getTimestamp(), "90 kHz clock wraps as capture advances forty milliseconds");
    }

    /** Parses a bounded unprotected RTP packet for the test receiver. / 시험 수신기용 보호 전 RTP 패킷을 범위 내에서 파싱한다.
     * @param wire encoded RTP packet / 부호화 RTP 패킷
     * @return parsed packet / 해석한 패킷 */
    private static RtpPacket packet(byte[] wire) {
        Check.isTrue(wire.length <= 1120, "reserves protection and routing overhead");
        return RtpPacket.parse(wire, 0, wire.length);
    }
}
