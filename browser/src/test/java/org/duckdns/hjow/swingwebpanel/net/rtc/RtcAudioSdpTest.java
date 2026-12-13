package org.duckdns.hjow.swingwebpanel.net.rtc;

import org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.Direction;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.G711Payload;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests G.711 mapping and offer/answer semantics. / G.711 매핑과 제안·응답 의미를 시험한다. */
public final class RtcAudioSdpTest {
    /** Required minimal session lines. / 시험에 필요한 최소 세션 줄. */
    private static final String SESSION = "v=0\r\no=- 1 1 IN IP4 127.0.0.1\r\ns=-\r\nc=IN IP4 0.0.0.0\r\nt=0 0\r\n";
    /** Audio proposal that prefers a dynamic A-law payload after an unsupported codec. / 미지원 코덱 다음으로 동적 A-law를 선호하는 오디오 제안. */
    private static final String AUDIO = "m=audio 9 UDP/TLS/RTP/SAVPF 111 98 0 8\r\na=mid:a\r\na=rtcp-mux\r\n"
            + "a=rtpmap:111 opus/48000/2\r\na=rtpmap:98 PCMA/8000/1\r\na=sendonly\r\na=ssrc:4026531840 cname:peer\r\n";
    /** Example connection identifier supported by the writer. / 작성기가 지원하는 시험 연결 식별자. */
    private static final String TLS_ID = "0123456789ABCDEF0123456789ABCDEF";

    /** Creates the audio SDP test suite. / 오디오 SDP 시험 모음을 만든다. */
    public RtcAudioSdpTest() {
    }

    /** Tests dynamic preference, static fallback and invalid audio layouts. / 동적 선호, 고정 대체 및 유효하지 않은 오디오 구성을 시험한다. */
    public void testSelectsMonoG711() {
        RtcAudioSdp chosen = read(AUDIO);
        Check.equal(G711Payload.PCMA, chosen.encoding, "dynamic mono A-law preferred");
        Check.equal(98, chosen.payloadType, "uses offered dynamic number");
        Check.equal(Direction.SEND, chosen.direction, "offer direction");
        Check.equal(Long.valueOf(4026531840L), Long.valueOf(chosen.source), "unsigned SSRC");
        Check.equal(G711Payload.PCMU, read(AUDIO.replace("8000/1", "8000/2")).encoding, "stereo mapping gives way to static PCMU");
        Check.equal(null, read(AUDIO.replace("a=rtcp-mux\r\n", "")), "requires multiplexed control");
        Check.equal(null, read(AUDIO.replace("audio 9", "audio 0")), "rejected audio is inactive");
    }

    /** Tests the local writer and validates transport and codec before committing an answer. / 로컬 작성기와 응답 확정 전 전송·코덱 검사를 시험한다. */
    public void testRoundTripAndAnswerErrors() {
        RtcDataSdpWriter writer = new RtcDataSdpWriter(10, "audio", "abcdefghijklmnopqrstuv", new byte[32], TLS_ID, 5000, 65536);
        String plain = writer.createAudioOffer(1, Direction.SEND, 70, "local");
        Check.isTrue(plain.contains("0 8\r\n") && plain.contains("a=rtpmap:8 PCMA/8000"), "offer advertises both G.711 mappings");
        SdpDescription offer = SdpDescription.parse(plain);
        String rendered = writer.createAudioAnswer(2, offer, false, Direction.SEND_RECEIVE, 90, "responder");
        RtcAudioSdp selected = RtcAudioSdp.accepted(offer, SdpDescription.parse(rendered));
        Check.equal(Direction.RECEIVE, selected.direction, "send-only offer gets receive-only answer");
        Check.equal(G711Payload.PCMU, selected.encoding, "answer uses the first supported mapping");
        RtcSignalingSession session = new RtcSignalingSession(true);
        session.setLocal(Type.OFFER, plain);
        try {
            session.setRemote(Type.ANSWER, rendered.replace("a=recvonly", "a=sendonly"));
            throw new AssertionError("Accepted incompatible audio direction");
        } catch (IllegalArgumentException expected) {
            Check.equal(State.HAVE_LOCAL_OFFER, session.getState(), "invalid direction leaves the negotiation pending");
        }
        session.setRemote(Type.ANSWER, rendered);
        Check.equal(State.STABLE, session.getState(), "valid audio answer committed");
        String mixed = SESSION + "a=group:BUNDLE v a\r\nm=video 9 UDP/TLS/RTP/SAVPF 96\r\na=mid:v\r\n" + AUDIO;
        SdpDescription mixedOffer = SdpDescription.parse(mixed);
        SdpDescription mixedAnswer = SdpDescription.parse(writer.createAudioAnswer(3, mixedOffer, false, Direction.RECEIVE, 90, "r"));
        Check.equal(0, mixedAnswer.getMedia().get(0).getPort(), "other section is rejected in place");
        Check.equal(98, RtcAudioSdp.accepted(mixedOffer, mixedAnswer).payloadType, "dynamic audio mapping survives");
    }

    /** Adds the required fixture session before inspecting one audio section. / 오디오 섹션 하나를 검사하기 전에 필수 세션을 붙인다.
     * @param media section text / 섹션 원문
     * @return selected audio or null / 선택 오디오 또는 null */
    private static RtcAudioSdp read(String media) {
        return RtcAudioSdp.read(SdpDescription.parse(SESSION + media));
    }
}
