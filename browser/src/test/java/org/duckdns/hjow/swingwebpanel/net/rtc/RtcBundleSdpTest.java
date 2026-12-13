package org.duckdns.hjow.swingwebpanel.net.rtc;

import org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.Direction;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the shared SDP transport and its audio/video ownership. / SDP 공통 전송과 오디오·비디오 소유권을 검증한다. */
public final class RtcBundleSdpTest {
    /** Sample DTLS association identifier. / 시험 DTLS 연관 식별자. */
    private static final String TLS_ID = "abcdefghijklmnopqrstuvwxyz";

    /** Creates the negotiation suite. / 협상 시험 모음을 만든다. */
    public RtcBundleSdpTest() {
    }

    /** Negotiates a bundle-only offer and a non-tagged answer through JSEP state. / JSEP 상태를 통해 BUNDLE 전용 제안과 태그 없는 팔로워 응답을 협상한다. */
    public void testTagSuppliesBothDirections() {
        RtcDataSdpWriter left = writer("left");
        RtcDataSdpWriter right = writer("right");
        String offerText = left.createMediaOffer(1, Direction.SEND_RECEIVE, Direction.SEND, 123, 456, "left");
        SdpDescription offer = SdpDescription.parse(offerText);
        Check.equal(0, offer.getMedia().get(1).getPort(), "video is bundle-only");
        Check.isTrue(RtcRtpAttributes.flag(offer.getMedia().get(1), "bundle-only"), "video was offered rather than disabled");
        Check.equal("0", RtcBundleSdp.transport(offer, 1, true).mid, "bundle-only offer uses audio ICE attributes");
        String answerText = right.createMediaAnswer(1, offer, false, Direction.SEND_RECEIVE, Direction.SEND_RECEIVE, 321, 654, "right");
        SdpDescription answer = SdpDescription.parse(answerText);
        RtcAudioSdp audio = RtcAudioSdp.accepted(offer, answer);
        RtcVp8Sdp video = RtcVp8Sdp.accepted(offer, answer);
        Check.equal(0, RtcBundleSdp.acceptedTag(offer, answer, audio, video), "both use the tagged audio transport");
        Check.equal(Direction.SEND_RECEIVE, audio.direction, "audio remains two-way");
        Check.equal(Direction.RECEIVE, video.direction, "video remains receive-only relative to the offer");
        Check.equal("right", RtcBundleSdp.transport(answer, 1, false).usernameFragment, "follower reads answerer credentials from tag");
        Check.equal(null, RtcSdpTransport.one(answer.getMedia().get(1), "ice-ufrag"), "a single path is advertised");
        RtcSignalingSession session = new RtcSignalingSession(true);
        session.setLocal(Type.OFFER, offerText);
        session.setRemote(Type.ANSWER, answerText);
        Check.equal(State.STABLE, session.getState(), "valid answer commits both media sections");
        String repeatedIce = answerText.replace("a=mid:1\r\n", "a=ice-ufrag:right\r\na=ice-pwd:0123456789012345678901\r\na=mid:1\r\n");
        session.setLocal(Type.OFFER, offerText);
        session.setRemote(Type.ANSWER, repeatedIce);
        Check.equal(State.STABLE, session.getState(), "a follower repeating ICE attributes inherits the tagged DTLS setup");
    }

    /** Keeps independent or conflicting media out of the common transport. / 독립적이거나 충돌하는 미디어를 공통 전송에서 제외한다. */
    public void testRejectsIncompatibleBundling() {
        RtcDataSdpWriter left = writer("left");
        RtcDataSdpWriter right = writer("right");
        String text = left.createMediaOffer(1, Direction.SEND_RECEIVE, Direction.SEND_RECEIVE, 11, 22, "left");
        SdpDescription plain = SdpDescription.parse(text.replace("a=group:BUNDLE 0 1\r\n", ""));
        Check.equal(null, right.createMediaAnswer(1, plain, false, Direction.SEND_RECEIVE, Direction.SEND_RECEIVE, 33, 44, "right"),
                "an unbundled offer cannot allocate two routes");
        SdpDescription samePayload = SdpDescription.parse(text.replace("SAVPF 0 8", "SAVPF 96 8").replace("rtpmap:0 PCMU", "rtpmap:96 PCMU"));
        Check.equal(null, right.createMediaAnswer(1, samePayload, false, Direction.SEND_RECEIVE, Direction.SEND_RECEIVE, 33, 44, "right"),
                "a conflicting dynamic mapping is not bundled");
        SdpDescription sameSource = SdpDescription.parse(text.replace("a=ssrc:22", "a=ssrc:11"));
        Check.equal(null, right.createMediaAnswer(1, sameSource, false, Direction.SEND_RECEIVE, Direction.SEND_RECEIVE, 33, 44, "right"),
                "cannot share a primary source under the same keys");
        SdpDescription offer = SdpDescription.parse(text);
        String valid = right.createMediaAnswer(1, offer, false, Direction.SEND_RECEIVE, Direction.SEND_RECEIVE, 33, 44, "right");
        RtcSignalingSession session = new RtcSignalingSession(true);
        session.setLocal(Type.OFFER, text);
        try {
            session.setRemote(Type.ANSWER, valid.replace("a=group:BUNDLE 0 1", "a=group:BUNDLE 0"));
            throw new AssertionError("Accepted a video follower without a transport");
        } catch (IllegalArgumentException expected) {
            Check.equal(State.HAVE_LOCAL_OFFER, session.getState(), "invalid answer leaves the offer pending");
        }
    }

    /** Creates a local SDP writer with stable parameters. / 고정 매개변수로 로컬 SDP 작성기를 만든다.
     * @param username ICE username fragment / ICE 사용자 이름 조각
     * @return SDP writer for the fixture / 시험용 SDP 작성기 */
    private static RtcDataSdpWriter writer(String username) {
        return new RtcDataSdpWriter(17, username, "0123456789012345678901", new byte[32], TLS_ID, 5000, 65536);
    }
}
