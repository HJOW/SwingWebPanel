package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Drives a single SCTP path's congestion and RTT calculations. / SCTP 단일 경로의 혼잡 및 RTT 계산을 검증한다. */
public final class SctpCongestionTest {
    /** Grows only a fully used congestion window and reduces it on loss. / 가득 사용한 혼잡 윈도만 키우고 유실되면 줄인다. */
    public void testSlowStartAndCongestionAvoidance() {
        SctpCongestion path = new SctpCongestion(1000, false);
        Check.equal(Long.valueOf(4000), Long.valueOf(path.window()), "startup");
        path.acknowledge(2000, 1000, 1000, false);
        Check.equal(Long.valueOf(4000), Long.valueOf(path.window()), "partly used window does not grow");
        path.acknowledge(4000, 2000, 2000, true);
        Check.equal(Long.valueOf(4000), Long.valueOf(path.window()), "recovery does not grow the window");
        path.acknowledge(4000, 2000, 2000, false);
        Check.equal(Long.valueOf(5000), Long.valueOf(path.window()), "growth capped to one chunk per ACK");
        path.fastLoss();
        Check.equal(Long.valueOf(4000), Long.valueOf(path.window()), "fast loss reduces the established window");
        path.acknowledge(4000, 1000, 3000, false);
        path.acknowledge(5000, 3000, 2000, false);
        Check.equal(Long.valueOf(5000), Long.valueOf(path.window()), "avoidance waits for a window of new bytes");
        path.acknowledge(5000, 2000, 3000, false);
        Check.equal(Long.valueOf(6000), Long.valueOf(path.window()), "avoidance then allows one additional chunk");
        path.timeout();
        Check.equal(Long.valueOf(1000), Long.valueOf(path.window()), "timeout restarts at one chunk");
    }

    /** Uses RFC smoothing and backs off within the RTO bounds. / RFC 보정으로 RTT를 계산하고 한도 안에서 RTO를 늘린다. */
    public void testRttSmoothingAndBackoff() {
        SctpCongestion path = new SctpCongestion(1200, true);
        Check.equal(Long.valueOf(4344), Long.valueOf(path.window()), "IPv6 initial window");
        Check.equal(Long.valueOf(1000), Long.valueOf(path.rto()), "initial timeout");
        path.sample(500);
        Check.equal(Long.valueOf(1500), Long.valueOf(path.rto()), "first sample");
        path.sample(700);
        Check.equal(Long.valueOf(1475), Long.valueOf(path.rto()), "next sample uses old smoothed RTT for deviation");
        path.timeout();
        Check.equal(Long.valueOf(2950), Long.valueOf(path.rto()), "timer doubled on timeout");
        path.sample(100000);
        Check.equal(Long.valueOf(60000), Long.valueOf(path.rto()), "maximum timeout");
    }
}
