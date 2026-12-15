package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.DatagramSocket;
import java.net.InetAddress;
import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceHostConnection.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Description;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies a local UDP transport driven entirely by finalized SDP descriptions. / 확정 SDP 설명으로 동작하는 로컬 UDP 전송을 검증한다. */
public final class RtcHostTransportTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcHostTransportTest() {
    }

    /** Crosses generated SDP, starts both agents and compares selected endpoints. / 생성한 SDP를 교환하고 양쪽 에이전트를 시작해 선택 끝점을 비교한다.
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    public void testSdpOfferAnswerConnectsAdvertisedHostCandidates() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport left = new RtcHostTransport(loopback, new byte[32], random);
        try {
            RtcHostTransport right = new RtcHostTransport(loopback, new byte[32], random);
            try {
                RtcSignalingSession proposer = new RtcSignalingSession();
                RtcSignalingSession responder = new RtcSignalingSession();
                String offer = left.getSdpWriter().createOffer(1);
                proposer.setLocal(Type.OFFER, offer);
                responder.setRemote(Type.OFFER, offer);
                Check.isFalse(left.connect(proposer.getCurrentLocal(), proposer.getCurrentRemote()), "pending offer cannot open ICE");
                Check.isNull(left.getSelectedCandidates(), "no selected pair before the remote answer");
                Check.isNull(left.isIceControlling(), "role is unknown before both descriptions");
                String answer = right.getSdpWriter().createAnswer(1, SdpDescription.parse(offer), false);
                responder.setLocal(Type.ANSWER, answer);
                proposer.setRemote(Type.ANSWER, answer);
                Check.isTrue(left.connect(proposer.getCurrentLocal(), proposer.getCurrentRemote()), "offerer starts a real check");
                Check.isTrue(right.connect(responder.getCurrentLocal(), responder.getCurrentRemote()), "answerer starts a real check");
                await(left);
                await(right);
                Check.equal(right.getLocalAddress(), left.getSelectedAddress(), "SDP candidate selected by offerer");
                Check.equal(left.getLocalAddress(), right.getSelectedAddress(), "SDP candidate selected by answerer");
                Check.equal(Boolean.TRUE, left.isIceControlling(), "offerer controls the pair");
                Check.equal(Boolean.FALSE, right.isIceControlling(), "answerer is controlled");
                Check.equal(left.getLocalAddress(), left.getSelectedCandidates()[0].getEndpoint(), "selected local candidate");
                Check.equal(right.getLocalAddress(), left.getSelectedCandidates()[1].getEndpoint(), "selected remote candidate");
                Check.equal(right.getLocalIceCredentials().getUsernameFragment(), left.getRemoteIceCredentials().getUsernameFragment(),
                        "observed credentials match the answer");
                Check.equal(left.getLocalCandidates().get(0).getText(), right.getRemoteCandidates().get(0).getText(),
                        "remote candidate snapshot preserves the offer");
                Check.isFalse(left.connect(proposer.getCurrentLocal(), proposer.getCurrentRemote()), "an active generation is not started twice");
            } finally {
                right.close();
            }
        } finally {
            left.close();
        }
        assertReleased(left);
    }

    /** Leaves the transport idle when the data association was rejected. / 데이터 연결이 거부되면 전송을 대기 상태로 유지한다.
     * @throws Exception on an unexpected socket failure / 예상치 못한 소켓 실패 시 */
    public void testRejectedAssociationDoesNotStartIce() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        RtcHostTransport transport = new RtcHostTransport(loopback, new byte[32], new SecureRandom());
        try {
            RtcSignalingSession peer = new RtcSignalingSession();
            String offer = transport.getSdpWriter().createOffer(1);
            peer.setLocal(Type.OFFER, offer);
            peer.setRemote(Type.ANSWER, offer.replace("m=application 9", "m=application 0"));
            Check.isFalse(transport.connect(peer.getCurrentLocal(), peer.getCurrentRemote()), "rejected data association");
            Check.equal(State.NEW, transport.getIceState(), "no network check launched");
        } finally {
            transport.close();
        }
        assertReleased(transport);
    }

    /** Replaces both ICE credentials and the local tuple while retaining the SDP origin. / ICE 인증 정보와 로컬 주소 쌍을 교체하고 SDP 원점을 유지한다.
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    public void testRestartGenerationKeepsOriginAndValidatesCredentials() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        RtcHostTransport transport = new RtcHostTransport(loopback, new byte[32], new SecureRandom());
        try {
            RtcHostTransport replacement = transport.newGeneration();
            try {
                String initial = transport.getSdpWriter().createOffer(1);
                String renewed = replacement.getSdpWriter().createOffer(2);
                Description before = remoteOffer(initial);
                Description after = remoteOffer(renewed);
                RtcDataSdp previous = RtcDataSdp.read(before.getSdp(), true);
                RtcDataSdp next = RtcDataSdp.read(after.getSdp(), true);
                String origin = before.getSdp().getSession().getFields('o').get(0);
                String newOrigin = after.getSdp().getSession().getFields('o').get(0);
                Check.equal(origin.split(" ")[1], newOrigin.split(" ")[1], "ICE restart preserves the SDP origin ID");
                Check.equal("2", newOrigin.split(" ")[2], "SDP origin version advances");
                Check.isFalse(previous.getUsernameFragment().equals(next.getUsernameFragment()), "new ICE username fragment");
                Check.isFalse(previous.getPassword().equals(next.getPassword()), "new ICE password");
                Check.isFalse(transport.getLocalAddress().equals(replacement.getLocalAddress()), "the first socket remains bound");
                Check.isTrue(transport.requestsRestart(before, after), "both credential changes mark a restart");
                Check.isFalse(transport.requestsRestart(before, remoteOffer(transport.getSdpWriter().createOffer(3))),
                        "a new version with unchanged credentials keeps its generation");
                try {
                    transport.requestsRestart(before, remoteOffer(renewed.replace(next.getPassword(), previous.getPassword())));
                    throw new AssertionError("a single changed credential was accepted as ICE restart");
                } catch (IllegalArgumentException expected) {
                    Check.isTrue(expected.getMessage().contains("both"), "credential pair diagnostic");
                }
            } finally {
                replacement.close();
            }
            assertReleased(replacement);
            Check.equal(State.NEW, transport.getIceState(), "discarding the proposal leaves the old port owned");
        } finally {
            transport.close();
        }
        assertReleased(transport);
    }

    /** Captures a remote offer description for comparison. / 비교할 원격 제안을 확보한다.
     * @param text SDP offer text / SDP 제안 문자열
     * @return parsed remote offer / 해석한 원격 제안 */
    private static Description remoteOffer(String text) {
        RtcSignalingSession session = new RtcSignalingSession(true);
        session.setRemote(Type.OFFER, text);
        return session.getPendingRemote();
    }

    /** Waits for a nominated pair from each network thread. / 각 네트워크 스레드에서 쌍을 지명할 때까지 기다린다.
     * @param transport peer transport / 피어 전송
     * @throws InterruptedException if the test wait is interrupted / 시험 대기가 중단됐을 때 */
    private static void await(RtcHostTransport transport) throws InterruptedException {
        long start = System.nanoTime();
        while (transport.getIceState() == State.CHECKING && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5)) {
            Thread.sleep(10); // 로컬 양쪽 검사 작업에 실행 기회를 준다.
        }
        Check.equal(State.CONNECTED, transport.getIceState(), "nominated pair reaches the peer owner");
    }

    /** Checks that a closed peer has returned its local port. / 닫힌 피어가 로컬 포트를 반환했는지 검사한다.
     * @param transport closed peer transport / 닫힌 피어 전송
     * @throws Exception when the port is still occupied / 포트가 여전히 사용 중이면 */
    private static void assertReleased(RtcHostTransport transport) throws Exception {
        Check.equal(State.CLOSED, transport.getIceState(), "transport is closed");
        Check.isNull(transport.getSelectedCandidates(), "closing clears the live nomination");
        DatagramSocket rebound = new DatagramSocket(transport.getLocalAddress());
        try {
            Check.equal(transport.getLocalAddress().getPort(), rebound.getLocalPort(), "closed transport released the candidate port");
        } finally {
            rebound.close();
        }
    }
}
