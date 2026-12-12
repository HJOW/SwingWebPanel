package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.dtls.DtlsHandshakeSession.State;

/** Exercises two initial DTLS peers, including the protected Finished exchange. / 보호된 Finished 교환을 포함해 초기 DTLS 피어 두 개를 시험한다. */
public final class DtlsHandshakeSessionTest {
    /** One clock value for both peer certificates and record delivery. / 양쪽 피어 인증서와 레코드 전달에 사용하는 공통 시각. */
    private static final long NOW = 1780000000000L;

    /** Owns temporary identities and the two independent handshake engines. / 임시 식별자와 독립 핸드셰이크 엔진 두 개를 소유한다. */
    private static final class Peers {
        /** Test's independent secure nonce source. / 시험의 독립적인 안전한 nonce 난수원. */
        final SecureRandom random = new SecureRandom();
        /** Client endpoint certificate and key. / 클라이언트 끝점 인증서와 키. */
        final DtlsIdentity clientIdentity = new DtlsIdentity(random, NOW);
        /** Server endpoint certificate and key. / 서버 끝점 인증서와 키. */
        final DtlsIdentity serverIdentity = new DtlsIdentity(random, NOW);
        /** Local DTLS client. / 로컬 DTLS 클라이언트. */
        final DtlsHandshakeSession client;
        /** Local DTLS server. / 로컬 DTLS 서버. */
        final DtlsHandshakeSession server;

        /** Binds either the true or an intentionally different client pin. / 실제 또는 일부러 다른 클라이언트 지문을 설정한다.
         * @param wrongClientPin whether the server has an incorrect client fingerprint / 서버의 클라이언트 지문이 틀렸는지 여부 */
        Peers(boolean wrongClientPin) {
            client = new DtlsHandshakeSession(true, clientIdentity, new byte[][] { serverIdentity.getFingerprint() }, random);
            server = new DtlsHandshakeSession(false, serverIdentity,
                    new byte[][] { wrongClientPin ? new byte[32] : clientIdentity.getFingerprint() }, random);
        }

        /** Releases both signing and session keys. / 양쪽 서명 키와 세션 키를 해제한다.
         * @throws Tls13Exception on unexpected close error / 예상치 못한 닫힘 오류 시 */
        void close() throws Tls13Exception {
            try {
                client.close();
            } finally {
                try {
                    server.close();
                } finally {
                    clientIdentity.close();
                    serverIdentity.close();
                }
            }
        }
    }

    /** Creates the suite. / 시험 모음을 만든다. */
    public DtlsHandshakeSessionTest() {
    }

    /** Completes both handshakes, exchanges protected bytes and closes with close-notify. / 양쪽 핸드셰이크를 마치고 보호한 바이트를 교환한 뒤 close-notify로 닫는다.
     * @throws Exception on unexpected handshake failure / 예상치 못한 핸드셰이크 실패 시 */
    public void testPinnedPeersExchangeFinishedAndApplicationData() throws Exception {
        Peers peers = new Peers(false);
        try {
            rejectsApplication(peers.client);
            List<DtlsRecord> firstServer = firstServerFlight(peers, false);
            Check.equal(5, firstServer.size(), "server sends Hello, certificate, key, request and Done");
            Collections.reverse(firstServer);
            List<DtlsRecord> firstClient = deliver(peers.client, firstServer);
            Check.equal(5, firstClient.size(), "client sends certificate, key, proof, CCS and Finished");
            rejectsApplication(peers.client);
            List<DtlsRecord> finalServer = deliver(peers.server, firstClient);
            Check.equal(State.CONNECTED, peers.server.getState(), "server verified protected client Finished");
            Check.equal(2, finalServer.size(), "server sends CCS and protected Finished");
            Check.equal(0, deliver(peers.client, finalServer).size(), "client verifies Finished without another flight");
            Check.equal(State.CONNECTED, peers.client.getState(), "client verified protected server Finished");
            byte[] clientMessage = { 1, 4, 7, 0 };
            byte[] serverMessage = { 2, 9, 6 };
            Check.isTrue(Arrays.equals(clientMessage, peers.server.receiveApplication(peers.client.sendApplication(clientMessage))),
                    "server validates client protected payload");
            Check.isTrue(Arrays.equals(serverMessage, peers.client.receiveApplication(peers.server.sendApplication(serverMessage))),
                    "client validates server protected payload");
            List<DtlsRecord> notified = peers.server.receive(peers.client.close().encode(), NOW);
            Check.equal(State.CLOSED, peers.server.getState(), "server handles close-notify");
            Check.equal(State.CLOSED, peers.client.getState(), "client owns its closure");
            Check.equal(1, notified.size(), "server responds with close-notify");
        } finally {
            peers.close();
        }
    }

    /** Refuses an authenticated handshake whose client certificate differs from SDP. / 클라이언트 인증서가 SDP와 다른 인증 핸드셰이크를 거부한다.
     * @throws Exception on unexpected handshake result / 예상치 못한 핸드셰이크 결과 시 */
    public void testWrongClientFingerprintHaltsBeforeFinished() throws Exception {
        Peers peers = new Peers(true);
        try {
            List<DtlsRecord> firstServer = firstServerFlight(peers, false);
            List<DtlsRecord> firstClient = deliver(peers.client, firstServer);
            try {
                deliver(peers.server, firstClient);
                throw new AssertionError("unmatched SDP fingerprint was accepted");
            } catch (Tls13Exception e) {
                Check.equal(Tls13Exception.BAD_CERTIFICATE, e.alert(), "fingerprint mismatch fails authentication");
            }
            Check.equal(State.FAILED, peers.server.getState(), "no secure association with the unmatched certificate");
            Check.equal(State.HANDSHAKING, peers.client.getState(), "client cannot complete without peer Finished");
            rejectsApplication(peers.server);
        } finally {
            peers.close();
        }
    }

    /** Recovers from a changed cookie and authenticates the retried handshake transcript. / 바뀐 쿠키에서 복구하고 재시도한 핸드셰이크 트랜스크립트를 인증한다.
     * @throws Exception on unexpected handshake or cookie failure / 예상치 못한 핸드셰이크나 쿠키 실패 시 */
    public void testChangedCookieIsChallengedAgain() throws Exception {
        Peers peers = new Peers(false);
        try {
            List<DtlsRecord> firstServer = firstServerFlight(peers, true);
            List<DtlsRecord> firstClient = deliver(peers.client, firstServer);
            deliver(peers.client, deliver(peers.server, firstClient));
            Check.equal(State.CONNECTED, peers.client.getState(), "cookie retry omitted earlier Hellos from transcript");
            Check.equal(State.CONNECTED, peers.server.getState(), "server completed after repeated challenge");
        } finally {
            peers.close();
        }
    }

    /** Recovers from a lost verification challenge and final server flight using fresh record sequences. / 새 레코드 순번으로 유실된 검증 요청과 마지막 서버 묶음을 복구한다.
     * @throws Exception on unexpected handshake or record failure / 예상치 못한 핸드셰이크 또는 레코드 실패 시 */
    public void testFlightsRetransmitWithFreshRecordSequences() throws Exception {
        Peers peers = new Peers(false);
        try {
            peers.server.start();
            List<DtlsRecord> initial = peers.client.start();
            deliver(peers.server, initial); // 처음 받은 쿠키 요청은 전송 중 유실시킨다.
            List<DtlsRecord> repeatedHello = peers.client.retransmit();
            Check.isTrue(repeatedHello.get(0).getSequence() > initial.get(0).getSequence(), "new record sequence for retried Hello");
            Check.isTrue(Arrays.equals(initial.get(0).getFragment(), repeatedHello.get(0).getFragment()), "same Hello message sequence on retry");
            List<DtlsRecord> challenge = deliver(peers.server, repeatedHello);
            Check.equal(1, challenge.size(), "same cookie requested again");
            List<DtlsRecord> firstServer = deliver(peers.server, deliver(peers.client, challenge));
            List<DtlsRecord> repeatedServer = peers.server.retransmit();
            Check.equal(firstServer.size(), repeatedServer.size(), "entire initial server flight retained");
            for (int i = 0; i < firstServer.size(); i++) { // 원래 핸드셰이크 페이로드를 보존하고 새 레코드 순번을 붙인다.
                Check.isTrue(Arrays.equals(firstServer.get(i).getFragment(), repeatedServer.get(i).getFragment()), "same handshake content");
                Check.isTrue(firstServer.get(i).getSequence() < repeatedServer.get(i).getSequence(), "fresh sequence in epoch zero");
            }
            List<DtlsRecord> firstClient = deliver(peers.client, repeatedServer);
            List<DtlsRecord> lastServer = deliver(peers.server, firstClient); // 서버 Finished 묶음도 한 번 유실시킨다.
            Check.equal(State.HANDSHAKING, peers.client.getState(), "client waits for the lost server Finished");
            List<DtlsRecord> retriedClient = peers.client.retransmit();
            int last = retriedClient.size() - 1;
            Check.isTrue(retriedClient.get(last).getSequence() > firstClient.get(last).getSequence(), "fresh protected sequence");
            Check.isFalse(Arrays.equals(retriedClient.get(last).getFragment(), firstClient.get(last).getFragment()), "new nonce and authentication tag");
            List<DtlsRecord> retransmittedFinish = deliver(peers.server, retriedClient);
            Check.equal(lastServer.size(), retransmittedFinish.size(), "completed server resends confirmation");
            Check.isTrue(retransmittedFinish.get(1).getSequence() > lastServer.get(1).getSequence(), "fresh protected server sequence");
            deliver(peers.client, retransmittedFinish);
            Check.equal(State.CONNECTED, peers.client.getState(), "both Finished recover despite dropped flights");
            peers.server.receiveApplication(peers.client.sendApplication(new byte[] { 6 }));
            Check.equal(0, peers.server.retransmit().size(), "authenticated application data finishes retransmission retention");
        } finally {
            peers.close();
        }
    }

    /** Runs the initial cookie exchange and returns the authenticated server flight. / 초기 쿠키를 교환하고 인증한 서버 메시지 묶음을 반환한다.
     * @param peers local DTLS test endpoints / 로컬 DTLS 시험 끝점
     * @param changeCookie whether to substitute an invalid test cookie / 잘못된 시험 쿠키로 바꿀지 여부
     * @return server handshake flight / 서버 핸드셰이크 메시지 묶음
     * @throws Tls13Exception for an unexpected handshake failure / 예상치 못한 핸드셰이크 실패 시 */
    private static List<DtlsRecord> firstServerFlight(Peers peers, boolean changeCookie) throws Tls13Exception {
        Check.equal(0, peers.server.start().size(), "server initially waits for a client");
        List<DtlsRecord> challenge = deliver(peers.server, peers.client.start());
        Check.equal(1, challenge.size(), "only a small cookie challenge before server key flight");
        Check.equal(0, (int) challenge.get(0).getSequence(), "challenge mirrors the incoming record sequence");
        DtlsHandshakeFragment verify = DtlsHandshakeFragment.parse(challenge.get(0).getFragment()).get(0);
        Check.equal(DtlsHello.HELLO_VERIFY_REQUEST, verify.getType(), "DTLS cookie challenge handshake type");
        Check.equal(32, DtlsHello.readVerifyRequest(verify.getData()).length, "server issues an HMAC cookie");
        List<DtlsRecord> repeated = deliver(peers.client, challenge);
        if (changeCookie) { // 손상된 쿠키에는 서명 비행 대신 검증 요청을 다시 받아야 한다.
            DtlsRecord original = repeated.get(0);
            byte[] changed = original.getFragment();
            changed[DtlsHandshakeFragment.HEADER_SIZE + 36] ^= 1;
            DtlsRecord invalid = new DtlsRecord(original.getType(), original.getVersion(), original.getEpoch(), original.getSequence(), changed);
            challenge = peers.server.receive(invalid.encode(), NOW);
            Check.equal(1, challenge.size(), "invalid cookie produces another challenge");
            repeated = deliver(peers.client, challenge);
        }
        List<DtlsRecord> flight = deliver(peers.server, repeated);
        Check.equal(Long.valueOf(repeated.get(0).getSequence()), Long.valueOf(flight.get(0).getSequence()), "first ServerHello uses the accepted sequence");
        return flight;
    }

    /** Sends a flight's records separately, as application-owned UDP datagrams. / 메시지 묶음의 레코드를 응용이 소유한 별도 UDP 데이터그램으로 보낸다.
     * @param receiver DTLS endpoint receiving the flight / 메시지 묶음을 받는 DTLS 끝점
     * @param flight records sent by its peer / 피어에서 송신한 레코드
     * @return all resulting outbound records / 반환된 전체 송신 레코드
     * @throws Tls13Exception if the receiving endpoint reports a handshake error / 수신 끝점에서 핸드셰이크 오류가 나면 */
    private static List<DtlsRecord> deliver(DtlsHandshakeSession receiver, List<DtlsRecord> flight) throws Tls13Exception {
        List<DtlsRecord> output = new ArrayList<DtlsRecord>();
        for (DtlsRecord record : flight) { // 이 테스트에서는 각 레코드를 한 데이터그램으로 분리한다.
            output.addAll(receiver.receive(record.encode(), NOW));
        }
        return output;
    }

    /** Requires authenticated Finished before sending application data. / 응용 데이터를 전송하기 전 인증된 Finished를 요구한다.
     * @param endpoint incomplete handshake / 미완료 핸드셰이크
     * @throws Tls13Exception if an unexpected protection error occurs / 예상치 못한 보호 오류가 나면 */
    private static void rejectsApplication(DtlsHandshakeSession endpoint) throws Tls13Exception {
        try {
            endpoint.sendApplication(new byte[] { 1 });
            throw new AssertionError("application data sent before mutual Finished");
        } catch (IllegalStateException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "application data waits for authenticated handshake");
        }
    }
}
