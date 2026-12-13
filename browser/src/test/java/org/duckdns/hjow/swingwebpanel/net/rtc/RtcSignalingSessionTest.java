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
    /** Candidate usable in either media for these signaling tests. / 이 시그널링 시험에서 두 미디어에 쓸 수 있는 후보. */
    private static final String CANDIDATE = "candidate:one 1 udp 100 192.0.2.2 4100 typ host";
    /** A second candidate of the same media generation. / 같은 미디어 세대의 두 번째 후보. */
    private static final String SECOND = "candidate:two 1 udp 200 192.0.2.4 4200 typ host";
    /** A trickle description inheriting connection credentials in its media sections. / 미디어가 연결 인증 정보를 상속하는 Trickle 설명. */
    private static final String TRICKLE = HEADER + "a=ice-ufrag:first\na=ice-pwd:AAAAAAAAAAAAAAAAAAAAAA\n" + DATA + VIDEO;

    /** Creates the test suite. / 시험 모음을 만든다. */
    public RtcSignalingSessionTest() {
    }

    /** Adds and deduplicates candidates and marks individual or all sections complete. / 후보를 추가하고 중복을 없애며 섹션별 또는 전체 완료를 표시한다. */
    public void testTrickleCandidatesAndCompletion() {
        RtcSignalingSession peer = new RtcSignalingSession();
        String original = TRICKLE.trim().replace("\n", "\r\n");
        peer.setRemote(Type.OFFER, original);
        Description before = peer.getRemote();
        peer.addRemoteCandidate(CANDIDATE, "data", Integer.valueOf(1), "first");
        Description added = peer.getRemote();
        Check.isTrue(added.getSdp().getText().contains("a=" + CANDIDATE + "\r\nm=video"), "candidate is inserted before the next media section");
        Check.equal(original, before.getSdp().getText(), "previous remote description is immutable");
        Check.equal(1, added.getSdp().getMedia().get(0).getAttributes("candidate").size(), "mid is selected before the index");
        Check.equal(0, added.getSdp().getMedia().get(1).getAttributes("candidate").size(), "other media stays untouched");
        peer.addRemoteCandidate(CANDIDATE.replace(" 1 ", "  1 "), "data", null, null);
        Check.same(added, peer.getRemote(), "spacing does not create a duplicate candidate");
        peer.addRemoteCandidate("", "data", null, "first");
        Description completedData = peer.getRemote();
        peer.addRemoteCandidate(SECOND, "data", null, "first");
        Check.same(completedData, peer.getRemote(), "media ignores candidates after its end marker");
        peer.addRemoteCandidate(SECOND, null, Integer.valueOf(1), "first");
        peer.addRemoteCandidate("", null, null, "first");
        String finalText = peer.getRemote().getSdp().getText();
        Check.isTrue(finalText.endsWith("\r\na=" + SECOND + "\r\na=end-of-candidates\r\n"), "last media uses the original separators");
        Check.equal(1, peer.getRemote().getSdp().getMedia().get(0).getAttributes("end-of-candidates").size(), "first completion is not duplicated");
        Check.equal(1, peer.getRemote().getSdp().getMedia().get(1).getAttributes("end-of-candidates").size(), "second media is complete");
    }

    /** Applies changes to the matching generation through negotiation and rollback. / 협상과 롤백에서 일치 세대에만 변경을 적용한다. */
    public void testTrickleGenerationAndRollback() {
        RtcSignalingSession peer = new RtcSignalingSession();
        try {
            peer.addRemoteCandidate(CANDIDATE, "data", null, null);
            throw new AssertionError("a candidate was accepted without a remote description");
        } catch (IllegalStateException expected) {
            Check.equal(State.STABLE, peer.getState(), "state without a description");
        }
        peer.setRemote(Type.OFFER, TRICKLE);
        peer.setLocal(Type.ANSWER, ANSWER);
        peer.setRemote(Type.OFFER, TRICKLE.replace("16 48", "16 49"));
        peer.addRemoteCandidate(CANDIDATE, "data", null, "first");
        Check.isTrue(peer.getCurrentRemote().getSdp().getText().contains(CANDIDATE), "same generation updates the current snapshot");
        Check.isTrue(peer.getPendingRemote().getSdp().getText().contains(CANDIDATE), "same generation updates the pending snapshot");
        peer.setRemote(Type.ROLLBACK, "");
        String restart = TRICKLE.replace("first", "next").replace("AAAAAAAAAAAAAAAAAAAAAA", "BBBBBBBBBBBBBBBBBBBBBB");
        peer.setRemote(Type.OFFER, restart);
        rejectCandidate(peer, CANDIDATE, "data", null, "first");
        rejectCandidate(peer, SECOND, "missing", Integer.valueOf(0), "next");
        rejectCandidate(peer, SECOND, null, Integer.valueOf(2), "next");
        rejectCandidate(peer, "malformed", "data", null, "next");
        peer.addRemoteCandidate(SECOND, "data", null, "next");
        Check.isTrue(peer.getPendingRemote().getSdp().getText().contains(SECOND), "new candidate belongs to the restarted offer");
        Check.isFalse(peer.getCurrentRemote().getSdp().getText().contains(SECOND), "old generation excludes the restarted candidate");
        peer.setRemote(Type.ROLLBACK, "");
        Check.isTrue(peer.getRemote().getSdp().getText().contains(CANDIDATE), "rollback restores the earlier generation");
        Check.isFalse(peer.getRemote().getSdp().getText().contains(SECOND), "rollback discards restarted candidates");
    }

    /** Checks that an invalid candidate cannot change remote descriptions. / 잘못된 후보가 원격 설명을 변경하지 않는지 확인한다.
     * @param peer active signaling session / 활성 시그널링 세션
     * @param candidate candidate text / 후보 텍스트
     * @param mid optional media identifier / 선택 미디어 식별자
     * @param index optional media line index / 선택 미디어 줄 색인
     * @param username optionally explicit generation fragment / 선택 명시 세대 조각 */
    private static void rejectCandidate(RtcSignalingSession peer, String candidate, String mid, Integer index, String username) {
        Description before = peer.getRemote();
        try {
            peer.addRemoteCandidate(candidate, mid, index, username);
            throw new AssertionError("invalid remote candidate was added");
        } catch (IllegalArgumentException expected) {
            Check.same(before, peer.getRemote(), "rejection preserves the remote description");
        }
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
