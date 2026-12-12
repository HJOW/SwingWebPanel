package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Collections;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpAssociation.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies SCTP association opening using a monotonic test clock. / 단조 시험 시계로 SCTP 연관 설정을 검증한다. */
public final class SctpAssociationTest {
    /** Random source for independent loopback peers. / 독립 루프백 피어의 난수 공급원. */
    private final SecureRandom random = new SecureRandom();

    /** Creates the suite. / 시험 모음을 만든다. */
    public SctpAssociationTest() {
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

    /** Returns the first control chunk of a test datagram. / 시험 데이터그램의 첫 제어 청크를 반환한다.
     * @param wire test datagram / 시험 데이터그램
     * @return first chunk / 첫 청크 */
    private static Chunk first(byte[] wire) {
        return SctpPacket.parse(wire, 0, wire.length).getChunks().get(0);
    }
}
