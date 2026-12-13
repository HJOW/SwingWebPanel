package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpAssociation.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpInit.Parameter;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReceiver.Message;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies SCTP association opening using a monotonic test clock. / 단조 시험 시계로 SCTP 연관 설정을 검증한다. */
public final class SctpAssociationTest {
    /** Random source for independent loopback peers. / 독립 루프백 피어의 난수 공급원. */
    private final SecureRandom random = new SecureRandom();

    /** Creates the suite. / 시험 모음을 만든다. */
    public SctpAssociationTest() {
    }

    /** Changes new DATA fragment sizes only after authenticated probe acknowledgements. / 인증된 탐색 확인 이후에만 새 DATA 조각 크기를 바꾼다. */
    public void testPathProbeUpdatesNewFragmentSize() {
        SctpAssociation sender = new SctpAssociation(5000, 5001, random);
        SctpAssociation receiver = new SctpAssociation(5001, 5000, random);
        sender.enablePathProbes(random);
        open(sender, receiver);
        Check.isTrue(sender.send(1, 0, 53, false, new byte[2 * SctpSender.FRAGMENT_SIZE]), "data queued with the baseline fragment size");
        byte[] baseline = sender.poll(100);
        Check.equal(SctpPathMtu.BASE, baseline.length, "baseline probe uses its full budget");
        sender.receive(receiver.receive(baseline, 101), 102);
        byte[] larger = sender.poll(103);
        Check.isTrue(larger.length > baseline.length, "the next protected probe tries a larger size");
        sender.receive(receiver.receive(larger, 104), 105);
        Check.equal(larger.length, sender.packetSize(), "echoed probe sets current packet size");
        int newPayload = larger.length - 28;
        Check.isTrue(sender.send(2, 0, 53, false, new byte[newPayload]), "new message uses confirmed fragment size");
        Check.equal(SctpPathMtu.HEARTBEAT, first(sender.poll(106)).getType(), "a further probe can wait in flight independently");
        byte[] firstOld = sender.poll(106);
        byte[] secondOld = sender.poll(107);
        Check.equal(SctpSender.FRAGMENT_SIZE, SctpData.parse(first(firstOld)).payloadSize(), "first old TSN retains its original size");
        Check.equal(SctpSender.FRAGMENT_SIZE, SctpData.parse(first(secondOld)).payloadSize(), "second old TSN retains its original size");
        byte[] newWire = sender.poll(108);
        Check.equal(larger.length, newWire.length, "new DATA fits the larger protected packet budget");
        SctpData data = SctpData.parse(first(newWire));
        Check.equal(SctpData.BEGIN | SctpData.END, data.flags, "the larger message fits in one DATA chunk");
        List<Message> messages = new ArrayList<Message>();
        receiver.receive(firstOld, 109, messages);
        receiver.receive(secondOld, 110, messages);
        receiver.receive(newWire, 111, messages);
        Check.equal(2, messages.size(), "both sizes are received without changing the messages");
    }

    /** Confirms forwarding lost DATA, releasing ordered delivery and resetting the same stream. / 유실 DATA의 전달과 순차 메시지 해제, 같은 스트림 재설정을 확인한다. */
    public void testNegotiatePartialReliabilityAndReset() {
        SctpAssociation sender = new SctpAssociation(5000, 5001, random);
        SctpAssociation receiver = new SctpAssociation(5001, 5000, random);
        open(sender, receiver);
        Check.isTrue(sender.supportsPartialReliability() && receiver.supportsPartialReliability(),
                "active and cookie-confirmed peers agree on partial reliability");
        Check.isTrue(sender.send(3, 0, 51, false, new byte[] {1}, -1, 0, 100), "loss-tolerant message");
        Check.isTrue(sender.send(3, 1, 51, false, new byte[] {2}), "reliable message on the same stream");
        Check.equal(SctpData.TYPE, first(sender.poll(100)).getType(), "first message intentionally lost");
        List<Message> messages = new ArrayList<Message>();
        sender.receive(receiver.receive(sender.poll(101), 102, messages), 103);
        Check.equal(0, messages.size(), "order still blocks the second message");
        Check.isTrue(sender.resetStream(3), "stream reset may be requested while data is missing");
        byte[] waiting = receiver.receive(sender.poll(104), 105);
        sender.receive(waiting, 106);
        Check.isTrue(receiver.drainResets().isEmpty(), "receiver cannot finish reset before the missing TSN is forwarded");
        byte[] skip = sender.poll(1100);
        Check.equal(SctpForwardTsn.TYPE, first(skip).getType(), "retry budget generates FORWARD TSN");
        sender.receive(receiver.receive(skip, 1101, messages), 1102);
        Check.equal(1, messages.size(), "the reliable second message is released");
        Check.equal(2, messages.get(0).bytes[0], "only reliable payload reached the application");
        sender.receive(receiver.poll(1103), 1104);
        Check.isTrue(receiver.drainResets().get(0).success, "receiver reset completes after forward progress");
        Check.isTrue(sender.drainResets().get(0).success, "sender sees successful reset");
        Check.isTrue(sender.send(3, 0, 51, false, new byte[] {3}), "stream may be reused with sequence zero");
        receiver.receive(sender.poll(1105), 1106, messages);
        Check.equal(3, messages.get(1).bytes[0], "reopened stream receives its first message");
    }

    /** Keeps the shutdown flight behind an unconfirmed forward acknowledgement. / 확인되지 않은 전달 순번보다 종료 전송을 뒤로 미룬다. */
    public void testShutdownWaitsForForwardAcknowledgement() {
        SctpAssociation sender = new SctpAssociation(5000, 5001, random);
        SctpAssociation receiver = new SctpAssociation(5001, 5000, random);
        open(sender, receiver);
        Check.isTrue(sender.send(1, 0, 51, false, new byte[] {1}, 50, -1, 100), "timed message queued");
        sender.poll(100);
        Check.equal(null, sender.close(110), "shutdown must wait for outstanding TSNs");
        byte[] skip = sender.poll(150);
        Check.equal(SctpForwardTsn.TYPE, first(skip).getType(), "timeout emits the forward chunk");
        receiver.receive(skip, 151);
        Check.equal(null, sender.poll(1149), "no shutdown before forward acknowledgement");
        byte[] retry = sender.poll(1150);
        Check.isTrue(Arrays.equals(skip, retry), "lost forward acknowledgement leads to retransmission");
        sender.receive(receiver.receive(retry, 1151), 1152);
        byte[] shutdown = sender.poll(1153);
        Check.equal(7, first(shutdown).getType(), "acknowledgement releases shutdown");
        receiver.receive(sender.receive(receiver.receive(shutdown, 1154), 1155), 1156);
        Check.equal(State.CLOSED, sender.getState(), "sender closes");
        Check.equal(State.CLOSED, receiver.getState(), "receiver closes");
    }

    /** A peer omitting the extension exchanges reliable data and rejects forwarding. / 확장을 생략한 피어는 신뢰 데이터만 교환하고 전달 청크를 거부한다. */
    public void testPeerWithoutPartialReliability() {
        SctpAssociation sender = new SctpAssociation(5000, 5001, random);
        SctpAssociation receiver = new SctpAssociation(5001, 5000, random);
        SctpInit init = SctpInit.parse(first(sender.start(0)));
        List<Parameter> basic = new ArrayList<Parameter>();
        for (Parameter parameter : init.parameters) { // 기존 상대를 흉내 내기 위해 부분 신뢰 매개변수만 빼고 전송한다.
            if (parameter.type != SctpInit.FORWARD_TSN_SUPPORTED) {
                basic.add(parameter);
            }
        }
        SctpInit revised = new SctpInit(init.type, init.tag, init.receiveCredit, init.outgoingStreams,
                init.incomingStreams, init.initialTsn, basic);
        byte[] opening = SctpPacket.encode(5000, 5001, 0, Collections.singletonList(revised.encode()));
        byte[] ack = receiver.receive(opening, 1);
        SctpInit answer = SctpInit.parse(first(ack));
        Check.isFalse(answer.forwardTsnSupported, "unsupported INIT does not negotiate in INIT ACK");
        sender.receive(receiver.receive(sender.receive(ack, 2), 3), 4);
        Check.isFalse(sender.supportsPartialReliability() || receiver.supportsPartialReliability(), "neither endpoint may forward");
        Check.isFalse(sender.send(1, 0, 51, false, new byte[] {1}, -1, 1, 100), "partial reliability is rejected");
        SctpForwardTsn skip = new SctpForwardTsn(init.initialTsn, new SctpForwardTsn.Entry[0]);
        byte[] unsupported = SctpPacket.encode(5000, 5001, answer.tag, Collections.singletonList(skip.encode()));
        Chunk error = first(receiver.receive(unsupported, 101));
        Check.equal(9, error.getType(), "unnegotiated forwarding is reported by ERROR");
        Check.equal(6, error.getValue()[1], "unrecognized chunk type cause");
        Check.isTrue(sender.send(1, 0, 51, false, new byte[] {2}), "reliable traffic stays available");
        List<Message> messages = new ArrayList<Message>();
        receiver.receive(sender.poll(102), 103, messages);
        Check.equal(2, messages.get(0).bytes[0], "unnegotiated forward did not change the receive window");
    }

    /** Both endpoints negotiate independent SCTP ports, tags and initial sequence numbers. / 양쪽이 독립 포트·태그·최초 순번을 협상한다. */
    public void testActivePassiveOpening() {
        SctpAssociation a = new SctpAssociation(5000, 5001, random);
        SctpAssociation b = new SctpAssociation(5001, 5000, random);
        byte[] init = a.start(10);
        Check.equal(State.COOKIE_WAIT, a.getState(), "INIT sent with an active timer");
        Check.equal(SctpInit.INIT, first(init).getType(), "first flight is INIT");
        byte[] initAck = b.receive(init, 11);
        Check.equal(State.IDLE, b.getState(), "INIT ACK keeps the responder stateless");
        Check.equal(SctpInit.INIT_ACK, first(initAck).getType(), "second flight is INIT ACK");
        byte[] echo = a.receive(initAck, 12);
        Check.equal(State.COOKIE_ECHOED, a.getState(), "COOKIE ECHO sent");
        byte[] ack = b.receive(echo, 13);
        Check.equal(State.ESTABLISHED, b.getState(), "responder verified the cookie");
        Check.equal(SctpInit.COOKIE_ACK, first(ack).getType(), "fourth flight is COOKIE ACK");
        Check.isTrue(a.receive(ack, 14) == null, "final acknowledgement needs no response");
        Check.equal(State.ESTABLISHED, a.getState(), "initiator received COOKIE ACK");
        Check.equal(Long.valueOf(SctpInit.parse(first(initAck)).initialTsn), Long.valueOf(a.getPeerInitialTsn()), "peer TSN");
        Check.equal(Long.valueOf(SctpInit.parse(first(init)).initialTsn), Long.valueOf(b.getPeerInitialTsn()), "local TSN at peer");
        Check.equal(65535, b.getInboundStreams(), "negotiated receive stream count");
        Check.equal(65535, a.getOutboundStreams(), "negotiated outgoing stream count");
        Check.equal(Long.valueOf(1024 * 1024), Long.valueOf(a.getPeerCredit()), "peer window");
        Check.isTrue(a.poll(100000) == null && b.poll(100000) == null, "established peers stopped setup timers");
    }

    /** Lost INIT, COOKIE ECHO and COOKIE ACK recover using the retransmission timer. / INIT·COOKIE ECHO·COOKIE ACK 유실을 재전송 타이머로 복구한다. */
    public void testOpeningRetransmitsLostFlights() {
        SctpAssociation a = new SctpAssociation(5000, 5001, random);
        SctpAssociation b = new SctpAssociation(5001, 5000, random);
        byte[] lostInit = a.start(0);
        Check.isTrue(a.poll(999) == null, "first timeout has not elapsed");
        byte[] init = a.poll(1000);
        Check.isTrue(Arrays.equals(lostInit, init), "INIT is re-sent unchanged");
        Check.isTrue(a.poll(2999) == null, "retry interval doubled");
        byte[] initAck = b.receive(init, 1003);
        byte[] lostEcho = a.receive(initAck, 1004);
        byte[] echo = a.poll(2004);
        Check.isTrue(Arrays.equals(lostEcho, echo), "COOKIE ECHO has a fresh timer");
        byte[] lostAck = b.receive(echo, 2006);
        Check.equal(State.ESTABLISHED, b.getState(), "peer waits only for incoming application data");
        byte[] repeatEcho = a.poll(4004);
        byte[] ack = b.receive(repeatEcho, 4007);
        Check.isTrue(Arrays.equals(lostAck, ack), "duplicate echo re-sends the lost acknowledgement");
        a.receive(ack, 4008);
        Check.equal(State.ESTABLISHED, a.getState(), "initiator recovered after packet losses");
        Check.isTrue(a.poll(50000) == null, "T1-cookie timer stopped");
    }

    /** Simultaneous opening ends with both peers established once. / 동시 시작에서 양쪽이 하나씩 연관을 확정한다. */
    public void testSimultaneousInit() {
        SctpAssociation a = new SctpAssociation(5000, 5001, random);
        SctpAssociation b = new SctpAssociation(5001, 5000, random);
        byte[] aInit = a.start(0);
        byte[] bInit = b.start(0);
        byte[] aAck = a.receive(bInit, 1);
        byte[] bAck = b.receive(aInit, 2);
        Check.equal(State.COOKIE_WAIT, a.getState(), "answer does not advance active setup");
        Check.equal(Long.valueOf(SctpInit.parse(first(aInit)).tag), Long.valueOf(SctpInit.parse(first(aAck)).tag), "original local tag");
        byte[] aEcho = a.receive(bAck, 3);
        byte[] bEcho = b.receive(aAck, 4);
        byte[] aCookieAck = a.receive(bEcho, 5);
        byte[] bCookieAck = b.receive(aEcho, 6);
        Check.equal(State.ESTABLISHED, a.getState(), "A established by simultaneous COOKIE ECHO");
        Check.equal(State.ESTABLISHED, b.getState(), "B established by simultaneous COOKIE ECHO");
        Check.isTrue(a.receive(bCookieAck, 7) == null && b.receive(aCookieAck, 8) == null, "late COOKIE ACK ignored");
        Check.isTrue(a.poll(3000) == null && b.poll(3000) == null, "overlapping opens stopped both timers");
    }

    /** Wrong tags and stale cookies cannot establish an association. / 잘못된 태그와 만료된 쿠키를 사용하면 연관을 연결할 수 없다. */
    public void testRejectsMismatchedPacketsAndReportsStaleCookie() {
        SctpAssociation a = new SctpAssociation(5000, 5001, random);
        SctpAssociation b = new SctpAssociation(5001, 5000, random);
        byte[] initAck = b.receive(a.start(0), 1);
        SctpPacket packet = SctpPacket.parse(initAck, 0, initAck.length);
        long tag = packet.getVerificationTag();
        byte[] badTag = SctpPacket.encode(5001, 5000, (tag + 1) & 0xffffffffL, packet.getChunks());
        Check.isTrue(a.receive(badTag, 2) == null, "reject incorrect verification tag");
        byte[] badPort = SctpPacket.encode(5010, 5000, tag, packet.getChunks());
        Check.isTrue(a.receive(badPort, 2) == null, "reject wrong source port");
        Check.equal(State.COOKIE_WAIT, a.getState(), "bad reply leaves active timer running");
        byte[] echo = a.receive(initAck, 3);
        SctpPacket echoPacket = SctpPacket.parse(echo, 0, echo.length);
        byte[] tampered = first(echo).getValue();
        tampered[2] ^= 1;
        byte[] badCookie = SctpPacket.encode(5000, 5001, echoPacket.getVerificationTag(),
                Collections.singletonList(Chunk.of(SctpInit.COOKIE_ECHO, 0, tampered)));
        Check.isTrue(b.receive(badCookie, 4) == null, "invalid cookie MAC is silently discarded");
        Chunk error = first(b.receive(echo, SctpStateCookie.LIFETIME_MILLIS + 2));
        Check.equal(9, error.getType(), "SCTP operation ERROR");
        Check.isTrue(Arrays.equals(new byte[] { 0, 3, 0, 8, 0, 0, 3, (byte) 232 }, error.getValue()), "staleness error cause");
        Check.equal(State.IDLE, b.getState(), "expired cookie does not establish");
    }

    /** Setup fails after eight retries and cannot be reopened on the exhausted path. / 8회 재시도 후 초기화가 실패하고 소진한 경로를 다시 열 수 없다. */
    public void testSetupRetryLimit() {
        SctpAssociation peer = new SctpAssociation(5000, 5001, random);
        peer.start(0);
        long time = 0;
        long rto = 1000;
        // 타임아웃 간격이 60초에 도달할 때까지 두 배로 적용한다.
        for (int i = 0; i < 8; i++) {
            time += rto;
            Check.isTrue(peer.poll(time) != null, "retry " + i);
            rto = Math.min(rto * 2, 60000);
        }
        Check.isTrue(peer.poll(time + rto) == null && peer.start(time + rto + 1) == null, "no more setup traffic");
        Check.equal(State.FAILED, peer.getState(), "setup failed");
    }

    /** Closes both endpoints after recovering a lost SHUTDOWN COMPLETE. / 유실된 SHUTDOWN COMPLETE를 복구한 뒤 양쪽 연관을 닫는다. */
    public void testShutdownRetransmitsLostCompletion() {
        SctpAssociation a = new SctpAssociation(5000, 5001, random);
        SctpAssociation b = new SctpAssociation(5001, 5000, random);
        open(a, b);
        byte[] shutdown = a.close(100);
        Check.equal(State.SHUTDOWN_SENT, a.getState(), "A sent SHUTDOWN");
        Chunk request = first(shutdown);
        Check.equal(7, request.getType(), "SHUTDOWN");
        long cumulative = java.nio.ByteBuffer.wrap(request.getValue()).getInt() & 0xffffffffL;
        Check.equal(Long.valueOf((a.getPeerInitialTsn() - 1) & 0xffffffffL), Long.valueOf(cumulative), "last consecutive TSN");
        byte[] ack = b.receive(shutdown, 101);
        Check.equal(State.SHUTDOWN_ACK_SENT, b.getState(), "B awaits confirmation");
        Check.equal(8, first(ack).getType(), "SHUTDOWN ACK");
        byte[] lostComplete = a.receive(ack, 102);
        Check.equal(State.CLOSED, a.getState(), "A closed");
        Check.equal(14, first(lostComplete).getType(), "SHUTDOWN COMPLETE");
        Check.equal(0, first(lostComplete).getFlags(), "original acknowledgement uses peer tag");
        Check.isTrue(b.poll(1100) == null, "cannot retry before T2");
        Check.isTrue(Arrays.equals(ack, b.poll(1101)), "retry acknowledgement after losing completion");
        byte[] complete = a.receive(ack, 1102);
        Check.equal(1, first(complete).getFlags(), "out-of-association confirmation reflects tag");
        b.receive(complete, 1103);
        Check.equal(State.CLOSED, b.getState(), "B accepted reflected completion");
        Check.isTrue(a.poll(100000) == null && b.poll(100000) == null, "T2 timers stopped");
    }

    /** Resolves simultaneous SHUTDOWN packets and ignores invalid terminal tags. / 동시 SHUTDOWN을 해소하고 잘못된 종료 태그를 무시한다. */
    public void testSimultaneousShutdownAndTransportClose() {
        SctpAssociation a = new SctpAssociation(5000, 5001, random);
        SctpAssociation b = new SctpAssociation(5001, 5000, random);
        open(a, b);
        byte[] aShutdown = a.close(100);
        byte[] bShutdown = b.close(101);
        byte[] aAck = a.receive(bShutdown, 102);
        byte[] bAck = b.receive(aShutdown, 103);
        Check.equal(State.SHUTDOWN_ACK_SENT, a.getState(), "A reconciles simultaneous close");
        Check.equal(State.SHUTDOWN_ACK_SENT, b.getState(), "B reconciles simultaneous close");
        byte[] aDone = a.receive(bAck, 104);
        byte[] bDone = b.receive(aAck, 105);
        Check.equal(State.CLOSED, a.getState(), "A finished simultaneous close");
        Check.equal(State.CLOSED, b.getState(), "B finished simultaneous close");
        Check.equal(14, first(aDone).getType(), "A sent completion");
        Check.equal(14, first(bDone).getType(), "B sent completion");
        SctpAssociation starting = new SctpAssociation(5000, 5001, random);
        starting.start(1);
        starting.transportClosed();
        Check.isTrue(starting.poll(3000) == null, "path closure releases a pending flight");
        Check.equal(State.CLOSED, starting.getState(), "closing transport during setup");
    }

    /** Accepts only an ABORT bound to the connection or the reflected tag. / 연결에 속한 태그 또는 반사 태그의 ABORT만 수용한다. */
    public void testAbortRequiresExpectedTag() {
        SctpAssociation a = new SctpAssociation(5000, 5001, random);
        SctpAssociation b = new SctpAssociation(5001, 5000, random);
        open(a, b);
        byte[] outgoing = a.close(100);
        long bTag = SctpPacket.parse(outgoing, 0, outgoing.length).getVerificationTag();
        Chunk abort = Chunk.of(6, 1, new byte[0]);
        byte[] wrong = SctpPacket.encode(5001, 5000, (bTag + 1) & 0xffffffffL, Collections.singletonList(abort));
        Check.isTrue(a.receive(wrong, 101) == null, "no response to a wrong-tag ABORT");
        Check.equal(State.SHUTDOWN_SENT, a.getState(), "wrong-tag ABORT ignored");
        byte[] reflected = SctpPacket.encode(5001, 5000, bTag, Collections.singletonList(abort));
        Check.isTrue(a.receive(reflected, 102) == null, "accepted ABORT has no acknowledgement");
        Check.equal(State.FAILED, a.getState(), "reflected peer tag accepted");
        Check.isTrue(a.poll(10000) == null, "ABORT releases pending shutdown flight");
    }

    /** Repairs a fragmented message before allowing the local shutdown to start. / 조각 메시지를 복구한 뒤에만 로컬 정상 종료를 시작한다. */
    public void testDataRecoveryBeforeShutdown() {
        SctpAssociation a = new SctpAssociation(5000, 5001, random);
        SctpAssociation b = new SctpAssociation(5001, 5000, random);
        open(a, b);
        byte[] payload = new byte[SctpSender.FRAGMENT_SIZE * 2 + 1];
        payload[0] = 5;
        payload[payload.length - 1] = 6;
        Check.isTrue(a.send(2, 0, 53, false, payload), "first ordered DATA queued on an established stream");
        byte[] lost = a.poll(100);
        byte[] middle = a.poll(101);
        byte[] last = a.poll(102);
        List<Message> messages = new ArrayList<Message>();
        a.receive(b.receive(last, 103, messages), 104);
        a.receive(b.receive(middle, 105, messages), 106);
        Check.equal(0, messages.size(), "missing first fragment prevents delivery");
        Check.isTrue(a.close(107) == null, "shutdown waits for outstanding DATA");
        Check.equal(State.SHUTDOWN_PENDING, a.getState(), "A is draining skipped DATA");
        Check.isTrue(!a.send(2, 1, 51, false, new byte[] { 1 }), "closing association refuses new DATA");
        byte[] retry = a.poll(1100);
        Check.isTrue(Arrays.equals(lost, retry), "only the lost fragment is retransmitted");
        a.receive(b.receive(retry, 1101, messages), 1102);
        Check.equal(1, messages.size(), "one complete message");
        Check.isTrue(Arrays.equals(payload, messages.get(0).bytes), "all received message bytes");
        b.receive(retry, 1103, messages);
        Check.equal(1, messages.size(), "replayed SCTP DATA is not delivered");
        byte[] shutdown = a.poll(1104);
        Check.equal(7, first(shutdown).getType(), "drain releases SHUTDOWN");
        byte[] complete = a.receive(b.receive(shutdown, 1105), 1106);
        b.receive(complete, 1107);
        Check.equal(State.CLOSED, a.getState(), "sender closed");
        Check.equal(State.CLOSED, b.getState(), "recipient closed");
    }

    /** Receives an early DATA chunk bundled with authenticated COOKIE ECHO. / 인증한 COOKIE ECHO와 묶은 초기 DATA 청크를 수신한다. */
    public void testBundledCookieEchoAndEarlyData() {
        SctpAssociation a = new SctpAssociation(5000, 5001, random);
        SctpAssociation b = new SctpAssociation(5001, 5000, random);
        byte[] opening = a.start(1);
        byte[] echo = a.receive(b.receive(opening, 2), 3);
        SctpPacket input = SctpPacket.parse(echo, 0, echo.length);
        SctpData early = new SctpData(SctpInit.parse(first(opening)).initialTsn, 2, 0, 51,
                SctpData.BEGIN | SctpData.END, new byte[] { 'A' });
        byte[] bundle = SctpPacket.encode(input.getSourcePort(), input.getDestinationPort(), input.getVerificationTag(),
                Arrays.asList(input.getChunks().get(0), early.encode()));
        List<Message> messages = new ArrayList<Message>();
        byte[] reply = b.receive(bundle, 4, messages);
        List<Chunk> response = SctpPacket.parse(reply, 0, reply.length).getChunks();
        Check.equal(SctpInit.COOKIE_ACK, response.get(0).getType(), "COOKIE ACK precedes SACK");
        Check.equal(Long.valueOf(early.tsn), Long.valueOf(SctpSack.parse(response.get(1)).cumulativeTsn), "DATA immediately acknowledged");
        Check.equal(1, messages.size(), "one early DATA message");
        Check.equal('A', messages.get(0).bytes[0], "bundled user byte");
        b.receive(bundle, 5, messages);
        Check.equal(1, messages.size(), "echo retry cannot duplicate delivery");
    }

    /** A peer's SHUTDOWN does not discard its outstanding reply. / 상대 SHUTDOWN 뒤에도 미확인 응답을 버리지 않는다. */
    public void testShutdownReceivedDrainsPeerReply() {
        SctpAssociation a = new SctpAssociation(5000, 5001, random);
        SctpAssociation b = new SctpAssociation(5001, 5000, random);
        open(a, b);
        Check.isTrue(b.send(0, 0, 51, false, new byte[] { 42 }), "B has a queued reply");
        byte[] reply = b.poll(100);
        byte[] shutdown = a.close(101);
        Check.isTrue(b.receive(shutdown, 102) == null, "B cannot acknowledge close before its DATA");
        Check.equal(State.SHUTDOWN_RECEIVED, b.getState(), "B awaits cumulative final acknowledgement");
        byte[] resent = b.poll(1100);
        Check.isTrue(Arrays.equals(reply, resent), "outstanding reply still retransmits");
        List<Message> messages = new ArrayList<Message>();
        byte[] finalShutdown = a.receive(resent, 1101, messages);
        Check.equal(7, first(finalShutdown).getType(), "updated shutdown acknowledges last DATA");
        byte[] ack = b.receive(finalShutdown, 1102);
        Check.equal(8, first(ack).getType(), "B now acknowledges shutdown");
        b.receive(a.receive(ack, 1103), 1104);
        Check.equal(1, messages.size(), "in-flight message delivered before closing");
        Check.equal(42, messages.get(0).bytes[0], "in-flight message payload");
        Check.equal(State.CLOSED, b.getState(), "responder closed");
    }

    /** Completes a simple opening before exercising shutdown. / 종료를 시험하기 전에 간단한 연결 설정을 마친다.
     * @param a initiating association / 시작자의 연관
     * @param b responding association / 응답자의 연관 */
    private static void open(SctpAssociation a, SctpAssociation b) {
        byte[] init = a.start(0);
        byte[] ack = b.receive(init, 1);
        byte[] echo = a.receive(ack, 2);
        a.receive(b.receive(echo, 3), 4);
    }

    /** Returns the first control chunk of a test datagram. / 시험 데이터그램의 첫 제어 청크를 반환한다.
     * @param wire test datagram / 시험 데이터그램
     * @return first chunk / 첫 청크 */
    private static Chunk first(byte[] wire) {
        return SctpPacket.parse(wire, 0, wire.length).getChunks().get(0);
    }
}
