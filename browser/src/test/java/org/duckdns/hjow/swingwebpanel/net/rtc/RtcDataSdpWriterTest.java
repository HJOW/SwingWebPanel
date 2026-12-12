package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.math.BigInteger;
import java.util.Collections;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests generation and application of JSEP data channel descriptions. / JSEP 데이터 채널 설명의 생성과 적용을 시험한다. */
public final class RtcDataSdpWriterTest {
    /** Identifier advertised by the synthesized DTLS endpoint. / 합성 DTLS 엔드포인트가 알리는 식별자. */
    private static final String TLS_ID = "91bbf309c0990a6bec11e38ba2933cee";
    /** Test ICE password complying with SDP character and length constraints. / SDP 문자와 길이 조건을 충족하는 ICE 시험 비밀번호. */
    private static final String PASSWORD = "mqyWsAjvtKwTGnvhPztQ9mIf";

    /** Creates the test suite. / 시험 모음을 만든다. */
    public RtcDataSdpWriterTest() {
    }

    /** Exchanges an initial offer and answer and compares the resulting transports. / 최초 제안과 응답을 교환하고 결과 전송을 비교한다. */
    public void testOfferAnswerRoundTrip() {
        byte[] digest = new byte[32];
        digest[0] = (byte) 0xab;
        digest[31] = 7;
        RtcDataSdpWriter proposer = writer(101, "offer1", digest, 5000);
        digest[0] = (byte) 0xcd;
        RtcDataSdpWriter responder = writer(107, "answer2", digest, 6000);
        String offer = proposer.createOffer(2);
        Check.isTrue(offer.startsWith("v=0\r\no=- 101 2 IN IP4 0.0.0.0\r\n"), "network line endings and session version");
        SdpDescription parsedOffer = SdpDescription.parse(offer);
        String answer = responder.createAnswer(9, parsedOffer, false);
        SdpDescription parsedAnswer = SdpDescription.parse(answer);
        RtcDataSdp offerData = RtcDataSdp.read(parsedOffer, true);
        RtcDataSdp answerData = RtcDataSdp.read(parsedAnswer, false);
        Check.equal("actpass", offerData.getSetup(), "offer DTLS role");
        Check.equal("active", answerData.getSetup(), "answer DTLS role");
        Check.equal(5000, offerData.getSctpPort(), "offerer SCTP port");
        Check.equal(6000, answerData.getSctpPort(), "answerer independent SCTP port");
        Check.equal("answer2", answerData.getUsernameFragment(), "answerer credential");
        Check.equal(TLS_ID, answerData.getTlsId(), "answer DTLS identifier");
        Check.equal(BigInteger.valueOf(131072), answerData.getMaxMessageSize(), "advertised receive limit");
        Check.equal(0xab, offerData.getFingerprints()[0][0] & 255, "constructor acquired fingerprint at creation");
        Check.equal(0xcd, answerData.getFingerprints()[0][0] & 255, "independent certificate fingerprint");
        Check.equal(Collections.singletonList("BUNDLE 0"), parsedAnswer.getSession().getAttributes("group"), "accept proposed BUNDLE");
        RtcSignalingSession session = new RtcSignalingSession();
        session.setLocal(Type.OFFER, offer);
        session.setRemote(Type.ANSWER, answer);
        Check.equal(State.STABLE, session.getState(), "generated descriptions can complete signaling");
    }

    /** Keeps rejected sections, their identifiers and order when answering a layered offer. / 여러 섹션의 제안에 응답할 때 거부 섹션과 식별자 순서를 보존한다. */
    public void testAnswerRejectsUnsupportedSections() {
        RtcDataSdpWriter proposer = writer(101, "offer1", new byte[32], 5000);
        RtcDataSdpWriter responder = writer(103, "answer2", new byte[32], 6000);
        String offer = proposer.createOffer(3).replace("a=group:BUNDLE 0\r\n", "a=group:BUNDLE v 0\r\n"
                + "m=video 9 UDP/TLS/RTP/SAVPF 96 98\r\nc=IN IP4 0.0.0.0\r\na=mid:v\r\n");
        SdpDescription parsedOffer = SdpDescription.parse(offer);
        String answer = responder.createAnswer(1, parsedOffer, true);
        SdpDescription parsedAnswer = SdpDescription.parse(answer);
        SdpDescription.Media video = parsedAnswer.getMedia().get(0);
        Check.equal(0, video.getPort(), "video rejected");
        Check.equal(Collections.singletonList("v"), video.getAttributes("mid"), "video MID retained");
        Check.equal("UDP/TLS/RTP/SAVPF", video.getProtocol(), "rejected transport retained");
        Check.equal(Collections.singletonList("96"), video.getFormats(), "one format remains for a rejected section");
        Check.equal(1, RtcDataSdp.read(parsedAnswer, false).getMediaIndex(), "data retains its section position");
        Check.equal("passive", RtcDataSdp.read(parsedAnswer, false).getSetup(), "answer can act as DTLS server");
        RtcSignalingSession session = new RtcSignalingSession();
        session.setRemote(Type.OFFER, offer);
        session.setLocal(Type.ANSWER, answer);
        Check.equal(State.STABLE, session.getState(), "rejections preserve correspondence with the offer");
    }

    /** Answers an entirely rejected association without advertising a usable transport. / 전부 거부한 연결에 사용할 전송을 알리지 않고 응답한다. */
    public void testAnswerWithoutAcceptedAssociation() {
        RtcDataSdpWriter writer = writer(101, "ice1", new byte[32], 5000);
        String offer = writer.createOffer(1).replace("sctp-port:5000", "sctp-port:0");
        SdpDescription answer = SdpDescription.parse(writer.createAnswer(2, SdpDescription.parse(offer), false));
        Check.equal(0, answer.getMedia().get(0).getPort(), "declined SCTP association");
        Check.equal(null, RtcDataSdp.read(answer, false), "no transport parameters");
        Check.equal(Collections.emptyList(), answer.getSession().getAttributes("group"), "rejected group has no association");
    }

    /** Creates a writer with different local IDs, credentials and ports. / 서로 다른 로컬 ID와 인증 정보, 포트를 사용해 작성기를 만든다.
     * @param id SDP session identity / SDP 세션 식별자
     * @param username ICE username fragment / ICE 사용자 이름 조각
     * @param digest fingerprint bytes / 지문 바이트
     * @param port SCTP port / SCTP 포트
     * @return writer for the endpoint / 엔드포인트의 작성기 */
    private static RtcDataSdpWriter writer(long id, String username, byte[] digest, int port) {
        return new RtcDataSdpWriter(id, username, PASSWORD, digest, TLS_ID, port, 131072);
    }
}
