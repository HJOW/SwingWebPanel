package org.duckdns.hjow.swingwebpanel.net.rtc;

import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Description;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises offer/answer transitions and retention of established descriptions. / 제안·응답 전이와 기존 설명의 보존을 검사한다. */
public final class RtcSignalingSessionTest {
    /** Common session fields. / 공통 세션 필드. */
    private static final String HEADER = "v=0\no=- 16 48 IN IP4 127.0.0.1\ns= \nc=IN IP4 0.0.0.0\nt=0 0\n";
    /** One data channel media section. / 데이터 채널 미디어 섹션. */
    private static final String DATA = "m=application 9 UDP/DTLS/SCTP webrtc-datachannel\na=mid:data\na=sctp-port:5000\n";
    /** One VP8 media section. / VP8 미디어 섹션. */
    private static final String VIDEO = "m=video 9 UDP/TLS/RTP/SAVPF 96\na=mid:video\na=rtpmap:96 VP8/90000\n";
    /** Offer for an active data channel and video. / 활성 데이터 채널과 영상 제안. */
    private static final String OFFER = HEADER + DATA + VIDEO;
    /** Answer that accepts data and rejects the video. / 데이터를 수락하고 영상을 거부하는 응답. */
    private static final String ANSWER = HEADER + DATA + VIDEO.replace("video 9", "video 0");

    /** Creates the test suite. / 시험 모음을 만든다. */
    public RtcSignalingSessionTest() {
    }

    /** Negotiates the same descriptions from both ends. / 양쪽에서 같은 설명을 협상한다. */
    public void testNegotiatesBothSidesWithProvisionalAnswers() {
        RtcSignalingSession proposer = new RtcSignalingSession();
        RtcSignalingSession responder = new RtcSignalingSession();
        Check.equal(State.STABLE, proposer.getState(), "initial state");
        Check.equal(null, proposer.getLocal(), "initial local description");
        Check.equal(null, proposer.getRemote(), "initial remote description");
        proposer.setLocal(Type.OFFER, OFFER);
        responder.setRemote(Type.OFFER, OFFER);
        Check.equal(State.HAVE_LOCAL_OFFER, proposer.getState(), "proposer pending");
        Check.equal(State.HAVE_REMOTE_OFFER, responder.getState(), "responder pending");
        Check.equal(null, responder.getCurrentRemote(), "offer has not been finalized");
        Check.equal(responder.getPendingRemote(), responder.getRemote(), "effective remote description");
        proposer.setRemote(Type.PRANSWER, ANSWER);
        responder.setLocal(Type.PRANSWER, ANSWER);
        Check.equal("have-remote-pranswer", proposer.getState().getValue(), "proposer provisional state");
        Check.equal("have-local-pranswer", responder.getState().getValue(), "responder provisional state");
        Check.equal(Type.PRANSWER, proposer.getRemote().getType(), "effective provisional answer");
        Check.equal(null, proposer.getCurrentRemote(), "provisional answer does not commit");
        String finalAnswer = ANSWER.replace("\n", "\r\n");
        proposer.setRemote(Type.ANSWER, finalAnswer);
        responder.setLocal(Type.ANSWER, finalAnswer);
        Check.equal(State.STABLE, proposer.getState(), "proposer completed");
        Check.equal(State.STABLE, responder.getState(), "responder completed");
        Check.equal(null, proposer.getPendingLocal(), "cleared pending offer");
        Check.equal(null, responder.getPendingLocal(), "cleared provisional answer");
        Check.equal(OFFER, proposer.getCurrentLocal().getSdp().getText(), "retained local offer");
        Check.equal(OFFER, responder.getCurrentRemote().getSdp().getText(), "retained remote offer");
        Check.equal(finalAnswer, proposer.getCurrentRemote().getSdp().getText(), "retained original remote answer");
        Check.equal(finalAnswer, responder.getCurrentLocal().getSdp().getText(), "retained original local answer");
    }

    /** Abandons a revised offer and retains the previous stable pair. / 수정한 제안을 취소하고 이전 안정 상태의 설명 쌍을 보존한다. */
    public void testRollbackRestoresPreviouslyNegotiatedDescriptions() {
        RtcSignalingSession peer = new RtcSignalingSession();
        peer.setRemote(Type.OFFER, OFFER);
        peer.setLocal(Type.ANSWER, ANSWER);
        Description previousLocal = peer.getCurrentLocal();
        Description previousRemote = peer.getCurrentRemote();
        peer.setLocal(Type.OFFER, OFFER);
        peer.setLocal(Type.OFFER, OFFER.replace("16 48", "16 49"));
        Check.equal("o=- 16 49 IN IP4 127.0.0.1", peer.getLocal().getSdp().getText().split("\n")[1], "replace pending offer");
        Check.equal(previousLocal, peer.getCurrentLocal(), "last stable local retained");
        Check.equal(Boolean.TRUE, Boolean.valueOf(peer.requiresRemoteOfferRollback()), "glare requires rollback");
        peer.setRemote(Type.ROLLBACK, "ignored");
        Check.equal(State.STABLE, peer.getState(), "rolled back");
        Check.equal(null, peer.getPendingLocal(), "offer cleared");
        Check.equal(null, peer.getPendingRemote(), "remote pending cleared");
        Check.equal(previousLocal, peer.getLocal(), "previous local description effective");
        Check.equal(previousRemote, peer.getRemote(), "previous remote description effective");
        peer.setRemote(Type.OFFER, OFFER);
        Check.equal(Boolean.FALSE, Boolean.valueOf(peer.requiresRemoteOfferRollback()), "remote offer can be replaced");
        peer.setLocal(Type.ROLLBACK, "");
        Check.equal(previousRemote, peer.getRemote(), "local rollback also restores remote description");
    }

    /** Rejects incompatible and malformed answers without modifying the pending offer. / 호환되지 않거나 잘못된 응답을 거부하고 대기 제안을 보존한다. */
    public void testInvalidAnswerLeavesPendingDescriptionsIntact() {
        RtcSignalingSession peer = new RtcSignalingSession();
        peer.setLocal(Type.OFFER, OFFER);
        Description pending = peer.getPendingLocal();
        rejectedAnswer(peer, HEADER + DATA);
        rejectedAnswer(peer, HEADER + VIDEO + DATA);
        rejectedAnswer(peer, ANSWER.replace("UDP/DTLS/SCTP", "TCP/DTLS/SCTP"));
        rejectedAnswer(peer, ANSWER.replace("a=mid:video", "a=mid:other"));
        try {
            peer.setRemote(Type.ANSWER, HEADER + DATA + "broken\n");
            throw new AssertionError("malformed SDP was accepted");
        } catch (SdpDescription.SyntaxException error) {
            Check.equal(9, error.getLineNumber(), "negotiation preserves syntax location");
        }
        Check.equal(State.HAVE_LOCAL_OFFER, peer.getState(), "invalid answer has not advanced");
        Check.equal(pending, peer.getPendingLocal(), "pending offer unchanged");
        Check.equal(null, peer.getPendingRemote(), "failed answer did not become pending");
        peer.setRemote(Type.ANSWER, ANSWER);
        Check.equal(State.STABLE, peer.getState(), "recoverable with valid answer");
    }

    /** Rejects out-of-sequence operations, prohibited rollback and post-close writes. / 순서가 맞지 않거나 롤백할 수 없는 상태의 작업과 종료 후 쓰기를 거부한다. */
    public void testInvalidStateAndClose() {
        RtcSignalingSession peer = new RtcSignalingSession();
        rejectedState(peer, Type.ROLLBACK, State.STABLE);
        rejectedState(peer, Type.ANSWER, State.STABLE);
        peer.setRemote(Type.OFFER, OFFER);
        rejectedState(peer, Type.OFFER, State.HAVE_REMOTE_OFFER);
        peer.setLocal(Type.PRANSWER, ANSWER);
        rejectedState(peer, Type.ROLLBACK, State.HAVE_LOCAL_PRANSWER);
        Description pending = peer.getLocal();
        peer.close();
        peer.close();
        rejectedState(peer, Type.ANSWER, State.CLOSED);
        Check.equal(pending, peer.getLocal(), "reads remain available after close");
    }

    /** Verifies the offer/answer compatibility check. / 제안·응답 호환성 검사를 확인한다.
     * @param peer session with a pending local offer / 로컬 제안이 대기 중인 세션
     * @param answer invalid answer SDP / 잘못된 응답 SDP */
    private static void rejectedAnswer(RtcSignalingSession peer, String answer) {
        try {
            peer.setRemote(Type.ANSWER, answer);
            throw new AssertionError("incompatible answer was accepted");
        } catch (RtcSignalingSession.NegotiationException expected) {
            Check.equal(State.HAVE_LOCAL_OFFER, peer.getState(), "rejected answer retains offer state");
        }
    }

    /** Verifies that invalid state operations leave signaling unchanged. / 상태에 맞지 않는 작업이 시그널링을 바꾸지 않는지 확인한다.
     * @param peer signaling session / 시그널링 세션
     * @param type invalid local operation / 잘못된 로컬 작업
     * @param state expected unchanged state / 유지돼야 하는 상태 */
    private static void rejectedState(RtcSignalingSession peer, Type type, State state) {
        try {
            peer.setLocal(type, "");
            throw new AssertionError("invalid signaling operation was accepted");
        } catch (IllegalStateException expected) {
            Check.equal(state, peer.getState(), "rejected operation retains receiver state");
        }
    }
}
