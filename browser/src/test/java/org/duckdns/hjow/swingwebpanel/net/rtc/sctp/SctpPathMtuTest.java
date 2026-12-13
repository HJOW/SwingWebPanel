package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.security.SecureRandom;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies exact SCTP probe sizes and bounded path discovery. / 정확한 SCTP 탐색 크기와 한도 있는 경로 발견을 검증한다. */
public final class SctpPathMtuTest {
    /** Validates a probe nonce and tests upper and lower packet sizes. / 탐색 nonce를 검증하고 상향·하향 패킷 크기를 확인한다. */
    public void testRaiseAndFallback() {
        SctpPathMtu mtu = new SctpPathMtu(new SecureRandom());
        List<Chunk> base = mtu.poll(0);
        Check.equal(SctpPathMtu.BASE, length(base), "base HEARTBEAT and PAD match the requested bytes");
        mtu.acknowledge(SctpPathMtu.reply(base.get(0)), 1);
        List<Chunk> upper = mtu.poll(1);
        int candidate = length(upper);
        Check.isTrue(candidate > SctpPathMtu.BASE && candidate <= SctpPathMtu.MAXIMUM, "starts larger padded probe");
        byte[] wrong = upper.get(0).getValue();
        wrong[4] ^= 1;
        mtu.acknowledge(Chunk.of(SctpPathMtu.HEARTBEAT_ACK, 0, wrong), 2);
        Check.equal(SctpPathMtu.BASE, mtu.packetSize(), "mismatched heartbeat cannot increase the size");
        Check.isTrue(mtu.poll(1000).isEmpty(), "probe timeout has not fired");
        List<Chunk> retry = mtu.poll(1001);
        Check.equal(candidate, length(retry), "lost probe retries at the same size");
        mtu.acknowledge(SctpPathMtu.reply(upper.get(0)), 1002);
        Check.equal(SctpPathMtu.BASE, mtu.packetSize(), "stale first attempt does not confirm the second");
        mtu.acknowledge(SctpPathMtu.reply(retry.get(0)), 1003);
        Check.equal(candidate, mtu.packetSize(), "current echo confirms larger data packets");
        mtu.dataTimeout(1100);
        Check.equal(candidate, mtu.packetSize(), "single loss does not lower the path budget");
        mtu.dataTimeout(1200);
        Check.equal(SctpPathMtu.BASE, mtu.packetSize(), "repeated timeouts restore the base budget");
        Check.equal(SctpPathMtu.BASE, length(mtu.poll(1200)), "starts a new search from the base");
        Check.equal(SctpPathMtu.BASE, length(mtu.poll(2200)), "base probe also gets a retry");
        List<Chunk> small = mtu.poll(3200);
        Check.equal(SctpPathMtu.MINIMUM, length(small), "base loss falls back to a smaller probe");
        mtu.acknowledge(SctpPathMtu.reply(small.get(0)), 3201);
        Check.equal(SctpPathMtu.MINIMUM, mtu.packetSize(), "smaller successful size limits new data");
    }

    /** Rejects invalid HEARTBEAT information and echoes valid peer payloads. / 잘못된 Heartbeat 정보를 거부하고 유효한 상대 값을 돌려준다. */
    public void testPeerHeartbeatParameter() {
        Chunk request = Chunk.of(SctpPathMtu.HEARTBEAT, 0, new byte[] {0, 1, 0, 4});
        Chunk reply = SctpPathMtu.reply(request);
        Check.equal(SctpPathMtu.HEARTBEAT_ACK, reply.getType(), "response type");
        Check.isTrue(java.util.Arrays.equals(request.getValue(), reply.getValue()), "exact parameter echo");
        Check.equal(null, SctpPathMtu.reply(Chunk.of(SctpPathMtu.HEARTBEAT, 0, new byte[] {0, 1, 0, 5})),
                "invalid parameter length is ignored");
    }

    /** Returns the actual encoded datagram length. / 인코딩한 실제 데이터그램 길이를 반환한다.
     * @param chunks probe chunk pair / 탐색 청크 쌍
     * @return SCTP packet length / SCTP 패킷 길이 */
    private static int length(List<Chunk> chunks) {
        Check.equal(2, chunks.size(), "probe contains heartbeat and padding");
        return SctpPacket.encode(5000, 5000, 1, chunks).length;
    }
}
