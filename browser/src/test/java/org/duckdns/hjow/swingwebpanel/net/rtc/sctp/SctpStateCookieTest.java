package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.Collections;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpInit.Parameter;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpStateCookie.Binding;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises a path-bound SCTP state cookie and its monotonic lifetime. / 경로에 연결한 SCTP 상태 쿠키와 단조 유효 기간을 시험한다. */
public final class SctpStateCookieTest {
    /** Nonzero tag issued by the responder. / 응답자가 발급한 0이 아닌 태그. */
    private static final long LOCAL_TAG = 0xfedcba98L;
    /** Initiator's state before stream negotiation. / 스트림 협상 전 시작자의 상태. */
    private static final SctpInit PEER_INIT = new SctpInit(SctpInit.INIT, 0xbadcafeL, 2000, 8, 15, 0xfffffffeL,
            Collections.<Parameter>emptyList());

    /** Creates the suite. / 시험 모음을 만든다. */
    public SctpStateCookieTest() {
    }

    /** Preserves unsigned state through INIT ACK, COOKIE ECHO and authentication. / INIT ACK, COOKIE ECHO와 인증 과정에서 부호 없는 상태를 보존한다. */
    public void testCookieRestoresAssociationValuesAndExpiry() {
        SctpStateCookie issuer = new SctpStateCookie(new byte[32]);
        byte[] cookie = issuer.issue(5000, 5001, LOCAL_TAG, 0xfedf00dL, PEER_INIT, 15, 8, -2000);
        SctpInit ack = new SctpInit(SctpInit.INIT_ACK, LOCAL_TAG, 16000, 15, 8, 0xfedf00dL,
                Collections.singletonList(new Parameter(SctpInit.STATE_COOKIE, cookie)));
        byte[] echoed = SctpInit.readEcho(SctpInit.parse(ack.encode()).echo());
        SctpPacket packet = echo(echoed, 5000, 5001, LOCAL_TAG);
        Binding state = issuer.verify(echoed, packet, SctpStateCookie.LIFETIME_MILLIS - 2000);
        Check.equal(Long.valueOf(LOCAL_TAG), Long.valueOf(state.localTag), "local tag");
        Check.equal(Long.valueOf(PEER_INIT.tag), Long.valueOf(state.peerTag), "peer tag");
        Check.equal(Long.valueOf(0xfedf00dL), Long.valueOf(state.localTsn), "local initial TSN");
        Check.equal(Long.valueOf(PEER_INIT.initialTsn), Long.valueOf(state.peerTsn), "peer initial TSN");
        Check.equal(Long.valueOf(PEER_INIT.receiveCredit), Long.valueOf(state.peerCredit), "peer credit");
        Check.equal(15, state.outbound, "outbound streams");
        Check.equal(8, state.inbound, "inbound streams");
        Check.equal(Long.valueOf(0), Long.valueOf(state.stalenessMicros()), "exact expiration boundary");
        Binding stale = issuer.verify(echoed, packet, SctpStateCookie.LIFETIME_MILLIS - 1999);
        Check.equal(Long.valueOf(1000), Long.valueOf(stale.stalenessMicros()), "stale error uses microseconds");
        Binding veryOld = issuer.verify(echoed, packet, SctpStateCookie.LIFETIME_MILLIS + 10000000);
        Check.equal(Long.valueOf(0xffffffffL), Long.valueOf(veryOld.stalenessMicros()), "stale error has a 32-bit bound");
    }

    /** Rejects each altered byte, other keys, wrong ports and wrong verification tags. / 각 바이트의 변조, 다른 키와 잘못된 포트·검증 태그를 거부한다. */
    public void testCookieChecksIntegrityAndPath() {
        byte[] key = new byte[32];
        key[12] = 54;
        SctpStateCookie issuer = new SctpStateCookie(key);
        byte[] cookie = issuer.issue(5000, 5001, LOCAL_TAG, 3, PEER_INIT, 2, 3, 10);
        SctpPacket packet = echo(cookie, 5000, 5001, LOCAL_TAG);
        // 서명과 본문의 모든 위치에 단일 비트 오류를 적용한다.
        for (int i = 0; i < cookie.length; i++) {
            byte[] changed = cookie.clone();
            changed[i] ^= 1;
            Check.isTrue(issuer.verify(changed, packet, 11) == null, "tampered cookie byte " + i);
        }
        key[12] = 55;
        Check.isTrue(new SctpStateCookie(key).verify(cookie, packet, 11) == null, "different path key");
        Check.isTrue(issuer.verify(cookie, packet, 11) != null, "issuer copied the key");
        Check.isTrue(issuer.verify(cookie, packet, 9) == null, "cookie from the future");
        Check.isTrue(issuer.verify(cookie, echo(cookie, 5002, 5001, LOCAL_TAG), 11) == null, "wrong local port");
        Check.isTrue(issuer.verify(cookie, echo(cookie, 5000, 5002, LOCAL_TAG), 11) == null, "wrong remote port");
        Check.isTrue(issuer.verify(cookie, echo(cookie, 5000, 5001, LOCAL_TAG + 1), 11) == null, "wrong tag");
    }

    /** Builds a parsed COOKIE ECHO packet with selected ports and tag. / 선택한 포트와 태그의 COOKIE ECHO 패킷을 만들고 읽는다.
     * @param cookie echoed cookie / 되돌려 보낸 쿠키
     * @param localPort packet destination / 패킷 수신 포트
     * @param peerPort packet source / 패킷 송신 포트
     * @param tag packet verification tag / 패킷 검증 태그
     * @return decoded packet / 해석한 패킷 */
    private static SctpPacket echo(byte[] cookie, int localPort, int peerPort, long tag) {
        byte[] wire = SctpPacket.encode(peerPort, localPort, tag, Collections.singletonList(Chunk.of(SctpInit.COOKIE_ECHO, 0, cookie)));
        return SctpPacket.parse(wire, 0, wire.length);
    }
}
