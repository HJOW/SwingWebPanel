package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunServer;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnServer;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnServerCredentials;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnTestServer;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks configured TURN gathering on local UDP sockets. / 로컬 UDP 소켓에서 설정한 TURN 수집을 검증한다. */
public final class RtcTurnGatheringTest {
    /** Uses an alternate authenticated server and gives a restart its own socket. / 인증된 대체 서버를 쓰고 재시작에 독립 소켓을 부여한다.
     * @throws Exception on a test socket or TLS error / 시험 소켓 또는 TLS 오류 시 */
    public void testAuthenticationFallbackAndRestart() throws Exception {
        requireDtls();
        TurnTestServer rejecting = new TurnTestServer();
        TurnTestServer accepting = new TurnTestServer();
        RtcHostTransport first = null;
        RtcHostTransport next = null;
        try {
            first = open(configured(rejecting.address(), "wrong"), configured(accepting.address(), TurnTestServer.PASSWORD));
            Check.isFalse(first.gatherCandidates(), "TURN server gathering starts asynchronously");
            Check.equal("gathering", first.getCandidateGatheringState(), "generation waits for the server");
            awaitCandidates(first);
            assertRelay(first, accepting);
            Check.isTrue(rejecting.rejectedAuthentication(), "first configured TURN server rejected the password");
            InetSocketAddress old = first.getLocalAddress();
            next = first.newGeneration();
            Check.isFalse(old.equals(next.getLocalAddress()), "simultaneous generations bind different ports");
            first.close();
            Check.isTrue(accepting.awaitDeletion(), "retired generation authenticated the deletion");
            assertReleased(old);
            awaitCandidates(next);
            assertRelay(next, accepting);
        } finally {
            if (next != null) {
                next.close();
            }
            if (first != null) {
                first.close();
            }
            accepting.close();
            rejecting.close();
        }
    }

    /** Closing while a server is silent stops the worker's socket. / 서버가 응답하지 않을 때 닫으면 작업 소켓을 중단한다.
     * @throws Exception if the socket cannot be opened or verified / 소켓을 열거나 검증할 수 없는 경우 */
    public void testClosingPendingGatheringReleasesSocket() throws Exception {
        requireDtls();
        DatagramSocket silent = new DatagramSocket(new InetSocketAddress("127.0.0.1", 0));
        RtcHostTransport transport = null;
        try {
            transport = open(configured((InetSocketAddress) silent.getLocalSocketAddress(), TurnTestServer.PASSWORD));
            Check.isFalse(transport.gatherCandidates(), "TURN gathering is pending");
            silent.setSoTimeout(2000);
            DatagramPacket request = new DatagramPacket(new byte[512], 512);
            silent.receive(request);
            Check.equal(transport.getLocalAddress(), request.getSocketAddress(), "TURN uses the generation's bound socket");
            transport.close();
            assertReleased((InetSocketAddress) request.getSocketAddress());
        } finally {
            if (transport != null) {
                transport.close();
            }
            silent.close();
        }
    }

    /** Connects through TURN even when a direct peer could be reached. / 직접 접근 가능한 피어에도 TURN을 통해 연결한다.
     * @throws Exception on a gathering or connection error / 수집 또는 연결 오류 시 */
    public void testRelayOnlyHidesRelatedAddressAndUsesTurn() throws Exception {
        requireDtls();
        TurnTestServer server = new TurnTestServer();
        InetAddress address = server.address().getAddress();
        RtcHostTransport left = new RtcHostTransport(address, new SecureRandom(), Collections.<StunServer>emptyList(),
                Collections.singletonList(configured(server.address(), TurnTestServer.PASSWORD)), true);
        RtcHostTransport right = new RtcHostTransport(address, new SecureRandom());
        try {
            Check.isTrue(left.getSdpWriter().candidates().isEmpty(), "no initial host candidate");
            awaitCandidates(left);
            Check.equal(1, left.getSdpWriter().candidates().size(), "one advertised relay");
            IceCandidate relay = left.getSdpWriter().candidates().get(0);
            Check.equal("relay", relay.getType(), "the one candidate is the relay");
            Check.equal(null, relay.getRelatedAddress(), "related host address is not published");
            Check.equal(-1, relay.getRelatedPort(), "related port is not published");
            RtcSignalingSession local = offerAnswer(left, right);
            RtcSignalingSession remote = new RtcSignalingSession(true);
            remote.setRemote(Type.OFFER, local.getCurrentLocal().getSdp().getText());
            remote.setLocal(Type.ANSWER, local.getCurrentRemote().getSdp().getText());
            Check.isTrue(left.connect(local.getCurrentLocal(), local.getCurrentRemote()), "relay side starts checks");
            Check.isTrue(right.connect(remote.getCurrentLocal(), remote.getCurrentRemote()), "direct peer checks the advertised relay");
            RtcSelectedDtlsTest.await(left, "connected");
            RtcSelectedDtlsTest.await(right, "connected");
            Check.isTrue(left.isUsingRelay(), "the reachable direct path was excluded");
            Check.equal(server.relayed(), right.getSelectedAddress(), "the peer sees the relay socket");
        } finally {
            left.close();
            right.close();
            server.close();
        }
    }

    /** Fails negotiation when the configured relay denies allocation. / 설정 릴레이가 할당을 거부하면 협상을 실패 처리한다.
     * @throws Exception on a gathering or socket error / 수집 또는 소켓 오류 시 */
    public void testRelayOnlyDoesNotFallBackToHost() throws Exception {
        requireDtls();
        TurnTestServer server = new TurnTestServer();
        InetAddress address = server.address().getAddress();
        RtcHostTransport left = new RtcHostTransport(address, new SecureRandom(), Collections.<StunServer>emptyList(),
                Collections.singletonList(configured(server.address(), "wrong")), true);
        RtcHostTransport right = new RtcHostTransport(address, new SecureRandom());
        try {
            awaitCandidates(left);
            Check.isTrue(server.rejectedAuthentication(), "the server denied allocation");
            Check.isTrue(left.getSdpWriter().candidates().isEmpty(), "failed relay gathering reveals no host");
            RtcSignalingSession local = offerAnswer(left, right);
            Check.isTrue(left.connect(local.getCurrentLocal(), local.getCurrentRemote()), "policy failure is recorded on the chosen generation");
            Check.equal(IceHostConnection.State.FAILED, left.getIceState(), "no host fallback");
            RtcSelectedDtlsTest.await(left, "failed");
            assertReleased(left.getLocalAddress());
        } finally {
            left.close();
            right.close();
            server.close();
        }
    }

    /** Applies an offer and answer to the first peer's negotiation. / 첫 피어의 협상에 제안과 응답을 적용한다.
     * @param left offerer / 제안자
     * @param right answerer / 응답자
     * @return finalized local negotiation / 확정한 로컬 협상 */
    private static RtcSignalingSession offerAnswer(RtcHostTransport left, RtcHostTransport right) {
        RtcSignalingSession local = new RtcSignalingSession(true);
        String offer = left.getSdpWriter().createOffer(1);
        local.setLocal(Type.OFFER, offer);
        local.setRemote(Type.ANSWER, right.getSdpWriter().createAnswer(1, SdpDescription.parse(offer), false));
        return local;
    }

    /** Opens an IPv4 loopback ICE generation with the provided server order. / 지정한 서버 순서로 IPv4 루프백 ICE 세대를 연다.
     * @param servers ordered TURN servers / 순서 있는 TURN 서버
     * @return configured generation / 설정한 세대
     * @throws Exception if the generation cannot be opened / 세대를 열 수 없을 때 */
    private static RtcHostTransport open(TurnServerCredentials... servers) throws Exception {
        return new RtcHostTransport(InetAddress.getByName("127.0.0.1"), new SecureRandom(),
                Collections.<StunServer>emptyList(), Arrays.asList(servers));
    }

    /** Forms configuration for a numeric test endpoint. / 숫자 시험 끝점의 구성을 만든다.
     * @param address UDP server address / UDP 서버 주소
     * @param password password to try / 시도할 비밀번호
     * @return configured server and credentials / 설정한 서버와 인증 정보 */
    private static TurnServerCredentials configured(InetSocketAddress address, String password) {
        TurnServer server = TurnServer.parse("turn:" + address.getAddress().getHostAddress() + ":" + address.getPort());
        return new TurnServerCredentials(server, TurnTestServer.USERNAME, password);
    }

    /** Publishes the completed candidate list within a test timeout. / 시험 제한 시간 안에 완료한 후보 목록을 게시한다.
     * @param transport generation to poll / 조회할 세대
     * @throws InterruptedException if the test thread stops / 시험 스레드가 중단되면 */
    private static void awaitCandidates(RtcHostTransport transport) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (!transport.gatherCandidates() && deadline - System.nanoTime() > 0) { // 완료 스냅샷을 게시할 때까지 확인한다.
            Thread.sleep(10);
        }
        Check.equal("complete", transport.getCandidateGatheringState(), "gathering ended");
    }

    /** Checks the advertised relay and related endpoint. / 게시한 릴레이와 관련 끝점을 확인한다.
     * @param transport completed generation / 완료한 세대
     * @param server server that granted the relay / 릴레이를 할당한 서버 */
    private static void assertRelay(RtcHostTransport transport, TurnTestServer server) {
        Check.equal(2, transport.getSdpWriter().candidates().size(), "one host and one TURN candidate");
        IceCandidate relay = transport.getSdpWriter().candidates().get(1);
        Check.equal("relay", relay.getType(), "TURN candidate type");
        Check.equal(server.relayed(), relay.getEndpoint(), "successful server's relayed endpoint");
        Check.isTrue(relay.getText().endsWith("rport " + transport.getLocalAddress().getPort()), "current generation's observed port");
    }

    /** Verifies that the closed generation's port can be bound again. / 닫힌 세대의 포트에 다시 바인딩할 수 있는지 확인한다.
     * @param address released address / 해제한 주소
     * @throws Exception if the address is still held / 주소를 아직 점유하고 있으면 */
    private static void assertReleased(InetSocketAddress address) throws Exception {
        DatagramSocket rebound = new DatagramSocket(address);
        rebound.close();
    }

    /** Requires the optional TLS module on the test class path. / 시험 클래스 경로에 선택 TLS 모듈을 요구한다. */
    private static void requireDtls() {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional TLS module is needed for an ICE generation");
        }
    }
}
