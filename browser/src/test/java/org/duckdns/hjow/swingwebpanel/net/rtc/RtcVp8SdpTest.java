package org.duckdns.hjow.swingwebpanel.net.rtc;

import org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.Direction;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests VP8 media negotiation attributes and offer and answer directions. / VP8 미디어 협상 속성과 제안·응답 방향을 시험한다. */
public final class RtcVp8SdpTest {
    /** Required session fields shared by the tests. / 시험의 공통 필수 세션 필드. */
    private static final String SESSION = "v=0\r\no=- 1 1 IN IP4 127.0.0.1\r\ns=-\r\nc=IN IP4 0.0.0.0\r\nt=0 0\r\n";
    /** Active media with an unambiguous VP8 payload. / 명확한 VP8 페이로드가 있는 활성 미디어. */
    private static final String VP8 = "m=video 9 UDP/TLS/RTP/SAVPF 97\r\na=mid:v\r\na=rtpmap:97 VP8/90000\r\na=rtcp-mux\r\n";

    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcVp8SdpTest() {
    }

    /** Selects an offered VP8 mapping, source and independent control feedback. / 제안한 VP8 매핑의 출처와 제어 피드백을 선택한다. */
    public void testPayloadChoiceAndUnsignedPrimarySource() {
        String alternatives = VP8.replace("SAVPF 97", "SAVPF 98 97 99") + "a=rtpmap:98 H264/90000\r\n"
                + "a=rtpmap:99 vp8/90000\r\na=rtcp-fb:98 nack pli\r\na=rtcp-fb:97 nack pli\r\n"
                + "a=rtcp-rsize\r\na=ssrc:456 cname:rtx\r\na=ssrc-group:FID 4000000000 456\r\n";
        SdpDescription description = SdpDescription.parse(SESSION + "a=sendonly\r\n" + alternatives);
        RtcVp8Sdp video = RtcVp8Sdp.read(description, -1);
        Check.equal(97, video.payloadType, "first supported mapping in offered order");
        Check.equal("v", video.mid, "one video MID");
        Check.equal(Direction.SEND, video.direction, "direction inherited from session");
        Check.equal(Long.valueOf(4000000000L), Long.valueOf(video.source), "FID identifies the primary unsigned SSRC");
        Check.isTrue(video.pictureLoss && video.reducedSize, "selected mapping has PLI and reduced-size feedback");
        Check.isFalse(RtcVp8Sdp.read(description, 99).pictureLoss, "feedback is scoped to the selected payload");
    }

    /** Ignores rejected sections, unsupported codecs and absent RTCP multiplexing. / 거절한 섹션·미지원 코덱·RTCP 다중화 누락을 선택하지 않는다. */
    public void testRejectedAndUnsupportedVideo() {
        Check.equal(null, read(VP8.replace("video 9", "video 0")), "rejected media");
        Check.equal(null, read(VP8.replace("VP8/90000", "VP9/90000")), "unselected codec");
        Check.equal(null, read(VP8.replace("a=rtcp-mux\r\n", "")), "independent RTCP port unsupported");
        RtcVp8Sdp video = read(VP8 + "a=rtcp-fb:* nack pli\r\n");
        Check.equal(Long.valueOf(-1), Long.valueOf(video.source), "RTP SSRC may be unannounced");
        Check.equal(Direction.SEND_RECEIVE, video.direction, "default bidirectional media");
        Check.isTrue(video.pictureLoss, "wildcard PLI support");
    }

    /** Checks asymmetric answer direction, declined video and unsupported answer changes. / 비대칭 응답 방향, 거부한 비디오와 허용하지 않은 응답 변경을 확인한다. */
    public void testAnswerDirectionAndFeedback() {
        RtcVp8Sdp offer = read(VP8 + "a=sendonly\r\na=rtcp-fb:97 nack pli\r\n");
        Check.isTrue(RtcVp8Sdp.negotiated(offer, read(VP8 + "a=recvonly\r\n")), "receive-only answer to a send-only offer");
        Check.isFalse(RtcVp8Sdp.negotiated(offer, read(VP8 + "a=inactive\r\n")), "inactive answer");
        Check.isFalse(RtcVp8Sdp.negotiated(offer, null), "rejected answer");
        badAnswer(offer, read(VP8 + "a=sendrecv\r\n"));
        badAnswer(offer, read(VP8 + "a=recvonly\r\na=rtcp-rsize\r\n"));
        badAnswer(offer, read(VP8.replace("97", "98") + "a=recvonly\r\n"));
    }

    /** Rejects ambiguous directions, conflicting mappings and invalid source numbers. / 모호한 방향·충돌하는 매핑·잘못된 출처 번호를 거부한다. */
    public void testMalformedMediaAttributes() {
        invalid(VP8 + "a=recvonly\r\na=inactive\r\n");
        invalid(VP8 + "a=rtpmap:97 VP9/90000\r\n");
        invalid(VP8 + "a=mid:other\r\n");
        invalid(VP8 + "a=ssrc:4294967296 cname:source\r\n");
        invalid(VP8 + "a=rtcp-rsize:yes\r\n");
    }

    /** Keeps the pending offer if the VP8 answer changes direction or has invalid transport attributes. / VP8 응답의 방향이 맞지 않거나 전송 속성이 유효하지 않으면 대기 제안을 유지한다. */
    public void testVideoValidatedBeforeCommittingAnswer() {
        String tls = "a=ice-ufrag:video\r\na=ice-pwd:passwordforvideotest00\r\na=fingerprint:sha-256 "
                + "00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00\r\n";
        RtcSignalingSession session = new RtcSignalingSession(true);
        session.setLocal(Type.OFFER, SESSION + VP8 + tls + "a=setup:actpass\r\na=recvonly\r\n");
        String answer = SESSION + VP8 + tls + "a=setup:active\r\na=sendonly\r\n";
        rejectAnswer(session, answer.replace("a=setup:active", "a=setup:actpass"), "setup role checked on video");
        rejectAnswer(session, answer.replace("a=sendonly", "a=recvonly"), "incompatible answer direction");
        session.setRemote(Type.ANSWER, answer);
        Check.equal(State.STABLE, session.getState(), "a corrected answer commits");
    }

    /** Checks that rejecting an answer leaves the earlier offer intact. / 응답을 거부하면 앞선 제안이 유지되는지 검사한다.
     * @param session session under test / 시험 세션
     * @param answer invalid answer text / 잘못된 응답 원문
     * @param expected test description / 시험 설명 */
    private static void rejectAnswer(RtcSignalingSession session, String answer, String expected) {
        try {
            session.setRemote(Type.ANSWER, answer);
            throw new AssertionError(expected);
        } catch (IllegalArgumentException error) {
            Check.equal(State.HAVE_LOCAL_OFFER, session.getState(), "pending offer remains after " + expected);
            Check.equal(null, session.getCurrentLocal(), "negotiation did not publish");
        }
    }

    /** Parses the test session with one or more video attributes. / 영상 속성이 있는 시험 세션을 해석한다.
     * @param media media section text / 미디어 섹션 텍스트
     * @return selected VP8 description / 선택한 VP8 설명 */
    private static RtcVp8Sdp read(String media) {
        return RtcVp8Sdp.read(SdpDescription.parse(SESSION + media), -1);
    }

    /** Requires the selected media attributes to be invalid. / 선택 미디어 속성이 잘못됐는지 확인한다.
     * @param media malformed media section / 잘못된 미디어 섹션 */
    private static void invalid(String media) {
        try {
            read(media);
            throw new AssertionError("ambiguous VP8 video accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "invalid video SDP error");
        }
    }

    /** Requires the proposed answer to be incompatible. / 제안된 응답이 호환되지 않는지 확인한다.
     * @param offer original video offer / 원래 영상 제안
     * @param answer incompatible video answer / 호환되지 않는 영상 응답 */
    private static void badAnswer(RtcVp8Sdp offer, RtcVp8Sdp answer) {
        try {
            RtcVp8Sdp.negotiated(offer, answer);
            throw new AssertionError("incompatible video answer accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().indexOf("VP8") >= 0, "negotiation validation error");
        }
    }
}
