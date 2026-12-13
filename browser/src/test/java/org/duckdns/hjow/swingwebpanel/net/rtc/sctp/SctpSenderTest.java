package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpSack.Gap;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies SCTP send queues, receive credit and retransmission. / SCTP 송신 대기열·수신 윈도·재전송을 검증한다. */
public final class SctpSenderTest {
    /** Enforces congestion credit, then sends only one packet until timeout recovery is acknowledged. / 혼잡 크레딧을 적용하고 시간 초과 복구 확인 전까지 패킷 하나만 보낸다. */
    public void testCongestionWindowAndTimeoutRecovery() {
        SctpSender sender = new SctpSender(10, 20000, 20000, 20000);
        Check.isTrue(sender.offer(1, 0, 53, false, new byte[6 * SctpSender.FRAGMENT_SIZE]), "six DATA chunks available");
        for (int i = 0; i < 4; i++) { // 초기 네 패킷으로 혼잡 윈도를 채운다.
            Check.equal(Long.valueOf(10 + i), Long.valueOf(sender.poll(100).tsn), "initial flight packet");
        }
        Check.equal(null, sender.poll(100), "initial window bounds the flight");
        sender.acknowledge(new SctpSack(10, 20000, new Gap[0], new long[0]), 120);
        Check.equal(Long.valueOf(14), Long.valueOf(sender.poll(121).tsn), "acknowledgement releases one packet");
        Check.equal(Long.valueOf(15), Long.valueOf(sender.poll(121).tsn), "slow start admits one more packet");
        Check.equal(Long.valueOf(11), Long.valueOf(sender.poll(1100).tsn), "earliest deadline retransmits first");
        Check.equal(null, sender.poll(1101), "timeout recovery waits for the retransmitted packet");
        sender.acknowledge(new SctpSack(11, 20000, new Gap[0], new long[0]), 1102);
        Check.equal(Long.valueOf(12), Long.valueOf(sender.poll(1103).tsn), "acknowledgement permits another pending recovery");
    }

    /** Counts only fresh higher gap acknowledgements toward the fast retransmit threshold. / 새로 확인한 더 높은 간격만 빠른 재전송 한도에 계산한다. */
    public void testFastRetransmissionUsesNewGapInformation() {
        SctpSender sender = new SctpSender(100, 10000, 10000, 10000);
        Check.isTrue(sender.offer(1, 0, 53, false, new byte[4 * SctpSender.FRAGMENT_SIZE]), "four fragments available");
        for (int i = 0; i < 4; i++) { // 첫 조각만 유실되게 네 조각을 모두 보낸다.
            Check.equal(Long.valueOf(100 + i), Long.valueOf(sender.poll(100).tsn), "sent the next fragment");
        }
        SctpSack first = new SctpSack(99, 10000, new Gap[] {new Gap(2, 2)}, new long[0]);
        sender.acknowledge(first, 110);
        sender.acknowledge(first, 111);
        sender.acknowledge(first, 112);
        Check.equal(null, sender.poll(113), "duplicate SACKs do not trigger fast retransmission");
        sender.acknowledge(new SctpSack(99, 10000, new Gap[] {new Gap(2, 3)}, new long[0]), 114);
        Check.equal(null, sender.poll(115), "two distinct higher reports are insufficient");
        sender.acknowledge(new SctpSack(99, 10000, new Gap[] {new Gap(2, 4)}, new long[0]), 116);
        Check.equal(Long.valueOf(100), Long.valueOf(sender.poll(117).tsn), "third distinct report retransmits before RTO");
        Check.equal(null, sender.poll(118), "fast retransmission occurs once");
        sender.acknowledge(new SctpSack(103, 10000, new Gap[0], new long[0]), 119);
        Check.isTrue(sender.isDrained(), "full acknowledgement exits recovery");
    }

    /** Abandons every fragment of an expired message without skipping preceding reliable DATA. / 만료 메시지의 모든 조각을 포기하고 앞선 신뢰 DATA는 건너뛰지 않는다. */
    public void testTimedAbandonmentAndLostForwardAcknowledgement() {
        SctpSender sender = new SctpSender(10, 5000, 3000, 5000);
        Check.isTrue(sender.offer(0, 0, 51, false, new byte[] {9}), "preceding reliable message");
        Check.isTrue(sender.offer(2, 0, 53, false, new byte[1800], 50, -1, 100), "timed fragmented message");
        Check.equal(Long.valueOf(10), Long.valueOf(sender.poll(100).tsn), "reliable TSN sent");
        Check.equal(Long.valueOf(11), Long.valueOf(sender.poll(101).tsn), "first timed fragment sent");
        Check.equal(null, sender.pollForward(149), "message remains live before deadline");
        Check.equal(null, sender.pollForward(150), "unacknowledged reliable TSN blocks forward progress");
        Check.equal(1, sender.getBufferedBytes(), "both timed fragments reclaimed including unsent data");
        Check.equal(0, sender.pendingUserBytes(2), "abandoned unsent application bytes removed");
        sender.acknowledge(new SctpSack(10, 5000, new Gap[0], new long[0]));
        SctpForwardTsn forwarded = sender.pollForward(151);
        Check.equal(Long.valueOf(12), Long.valueOf(forwarded.cumulativeTsn), "forward point skips both fragments");
        Check.equal(2, forwarded.getStreams()[0].id, "the ordered stream is reported");
        Check.equal(0, forwarded.getStreams()[0].sequence, "the abandoned message SSN is reported");
        Check.isFalse(sender.isDrained(), "forward acknowledgement is still pending after zero payload bytes");
        Check.equal(null, sender.pollForward(1150), "forward retransmission waits for its timer");
        Check.same(forwarded, sender.pollForward(1151), "unconfirmed forward is retransmitted");
        sender.acknowledge(new SctpSack(12, 5000, new Gap[0], new long[0]));
        Check.isTrue(sender.isDrained(), "peer confirmation releases forwarded history");
        Check.equal(null, sender.pollForward(4000), "confirmed forward does not retry");
    }

    /** Honors the retry limit for an unordered message across a TSN wrap. / TSN 랩에서 비순차 메시지의 재시도 한도를 지킨다. */
    public void testRetransmissionLimitedUnorderedMessage() {
        SctpSender sender = new SctpSender(0xffffffffL, 5000, 3000, 5000);
        Check.isTrue(sender.offer(1, 0, 53, true, new byte[] {1}, -1, 1, 100), "one retransmission allowed");
        Check.isTrue(sender.offer(1, 0, 53, true, new byte[] {2}, -1, 0, 100), "zero retransmissions allowed");
        Check.equal(Long.valueOf(0xffffffffL), Long.valueOf(sender.poll(100).tsn), "initial message before wrap");
        Check.equal(Long.valueOf(0), Long.valueOf(sender.poll(101).tsn), "initial message after wrap");
        Check.equal(Long.valueOf(0xffffffffL), Long.valueOf(sender.poll(1100).tsn), "only one retry on the first message");
        Check.equal(null, sender.poll(1101), "zero-limit message is not resent");
        Check.equal(null, sender.pollForward(3099), "earlier live message prevents advancing");
        SctpForwardTsn forward = sender.pollForward(3100);
        Check.equal(Long.valueOf(0), Long.valueOf(forward.cumulativeTsn), "both expired messages are skipped across wrap");
        Check.equal(0, forward.getStreams().length, "unordered DATA does not advertise an SSN");
        Check.isFalse(sender.isFailed(), "policy abandonment is not an association failure");
    }

    /** Empty gap list for a cumulative ACK. / 누적 확인만 보낼 때 사용하는 빈 구간 배열. */
    private static final Gap[] NO_GAPS = new Gap[0];

    /** Creates the suite. / 시험 모음을 만든다. */
    public SctpSenderTest() {
    }

    /** Keeps gap-acknowledged fragments for possible receiver reneging while re-sending missing TSNs. / 수신 철회에 대비해 구간 확인한 조각을 보관하고 유실 순번을 재전송한다. */
    public void testFragmentAcknowledgementAndRetryAcrossWrap() {
        SctpSender sender = new SctpSender(0xffffffffL, 20000, 4096, 4096);
        int length = 2 * SctpSender.FRAGMENT_SIZE + 3;
        byte[] payload = new byte[length];
        payload[0] = 17;
        Check.isTrue(sender.offer(2, 7, 53, false, payload), "message fits outgoing queue");
        payload[0] = 0;
        SctpData first = sender.poll(0);
        SctpData middle = sender.poll(1);
        SctpData last = sender.poll(2);
        Check.equal(Long.valueOf(0xffffffffL), Long.valueOf(first.tsn), "first TSN");
        Check.equal(Long.valueOf(0), Long.valueOf(middle.tsn), "TSN wraps");
        Check.equal(Long.valueOf(1), Long.valueOf(last.tsn), "last TSN");
        Check.equal(SctpData.BEGIN, first.flags, "first marker");
        Check.equal(0, middle.flags, "middle marker");
        Check.equal(SctpData.END, last.flags, "last marker");
        Check.equal(7, last.streamSequence, "one SSN across all fragments");
        Check.equal(3, last.payloadSize(), "partial last fragment");
        Check.equal(17, first.getPayload()[0], "sender owns the payload");
        sender.acknowledge(sack(0xffffffffL, 4096, new Gap[] { new Gap(2, 2) }));
        Check.equal(SctpSender.FRAGMENT_SIZE + 3, sender.getBufferedBytes(), "gap ACK cannot free payload");
        Check.isTrue(sender.poll(1000) == null, "missing fragment has not yet timed out");
        Check.isTrue(sender.poll(1001) == middle, "only missing fragment retransmits");
        Check.isTrue(sender.poll(1002) == null, "gap-acknowledged chunk is not re-sent");
        sender.acknowledge(sack(0xffffffffL, 4096, NO_GAPS));
        Check.isTrue(sender.poll(1002) == null, "reneging does not acknowledge the timeout recovery packet");
        sender.acknowledge(sack(0, 4096, NO_GAPS));
        Check.isTrue(sender.poll(1003) == last, "reneged gap retransmits after timeout recovery makes progress");
        sender.acknowledge(sack(1, 4096, NO_GAPS));
        Check.equal(0, sender.getBufferedBytes(), "cumulative ACK releases every fragment");
        Check.isTrue(sender.poll(5000) == null, "no outstanding retransmissions");
    }

    /** Waits for credit and probes only after an idle retransmission interval. / 윈도를 기다리고 재전송 간격만큼 유휴 상태였을 때 진단 전송을 시작한다. */
    public void testReceiveWindowAndProbe() {
        SctpSender sender = new SctpSender(10, 1, 32, 5);
        Check.isTrue(sender.offer(0, 0, 51, true, new byte[] { 1 }), "first message accepted");
        Check.isTrue(sender.offer(0, 1, 51, false, new byte[] { 2, 3 }), "second message accepted");
        Check.isTrue(!sender.offer(0, 2, 51, false, new byte[3]), "full queue rejects the entire message");
        SctpData first = sender.poll(0);
        Check.equal(SctpData.UNORDERED | SctpData.BEGIN | SctpData.END, first.flags, "unordered complete message");
        Check.isTrue(sender.poll(1) == null, "receive window exhausted");
        sender.acknowledge(sack(10, 0, NO_GAPS));
        Check.isTrue(sender.poll(2) == null && sender.poll(1001) == null, "probe waits one RTO");
        SctpData probe = sender.poll(1002);
        Check.equal(Long.valueOf(11), Long.valueOf(probe.tsn), "one zero-window probe");
        Check.isTrue(sender.poll(1003) == null, "cannot exceed the single probe");
        Check.isTrue(sender.poll(2002) == probe, "lost probe is re-sent");
        sender.acknowledge(sack(11, 32, NO_GAPS));
        Check.equal(0, sender.getBufferedBytes(), "window update and cumulative acknowledgement");
        Check.isTrue(sender.offer(0, 2, 51, false, new byte[3]), "released reservation is available");
        Check.equal(Long.valueOf(12), Long.valueOf(sender.poll(2003).tsn), "rejected send never allocated TSNs");
    }

    /** Ignores impossible acknowledgements without releasing the send reservation. / 도달할 수 없는 확인 순번을 무시하고 송신 예약을 유지한다. */
    public void testInvalidAcknowledgementsAndTimeout() {
        SctpSender sender = new SctpSender(5, 32, 32, 32);
        sender.offer(0, 0, 51, false, new byte[] { 3 });
        SctpData data = sender.poll(0);
        sender.acknowledge(sack(7, 100, NO_GAPS));
        sender.acknowledge(sack(4, 100, new Gap[] { new Gap(2, 2) }));
        Check.equal(1, sender.getBufferedBytes(), "unsent TSNs cannot be acknowledged");
        long time = 0;
        long delay = 1000;
        // 응답이 없는 조각의 타임아웃을 따로 계산해 재전송 횟수를 확인한다.
        for (int i = 0; i < 10; i++) {
            time += delay;
            Check.isTrue(sender.poll(time) == data, "timeout returns the same DATA");
            delay = Math.min(60000, delay * 2);
        }
        Check.isTrue(sender.poll(time + delay) == null && sender.isFailed(), "unanswered DATA exhausts retransmissions");
    }

    /** Creates a SACK with no duplicate TSNs. / 중복 TSN이 없는 SACK을 만든다.
     * @param cumulative cumulative TSN / 누적 TSN
     * @param credit advertised receive window / 알린 수신 윈도
     * @param gaps received gap blocks / 수신 구간
     * @return test SACK / 시험 SACK */
    private static SctpSack sack(long cumulative, long credit, Gap[] gaps) {
        return new SctpSack(cumulative, credit, gaps, new long[0]);
    }
}
