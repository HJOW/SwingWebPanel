package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.math.BigInteger;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests the SDP that identifies and configures a UDP data channel association. / UDP 데이터 채널 연결을 식별하고 설정하는 SDP를 시험한다. */
public final class RtcDataSdpTest {
    /** Session header and inherited connection address. / 세션 헤더와 상속되는 연결 주소. */
    private static final String HEADER = "v=0\no=- 1 1 IN IP4 0.0.0.0\ns=-\nc=IN IP4 0.0.0.0\nt=0 0\n";
    /** A sample SHA-256 fingerprint used solely for parsing. / 파싱에만 사용하는 SHA-256 지문 예시. */
    private static final String DIGEST = "19:E2:1C:3B:4B:9F:81:E6:B8:5C:F4:A5:A8:D8:73:04:BB:05:2F:70:9F:04:A9:0E:05:E9:26:33:E8:70:88:A2";
    /** Parameters inherited within the SDP. / SDP에서 상속되는 매개변수. */
    private static final String TRANSPORT = "a=ice-ufrag:BGKk\na=ice-pwd:mqyWsAjvtKwTGnvhPztQ9mIf\na=setup:actpass\n"
            + "a=fingerprint:sha-256 " + DIGEST + "\na=tls-id:91bbf309c0990a6bec11e38ba2933cee\n";
    /** The selected media description. / 선택할 미디어 설명. */
    private static final String DATA = "m=application 9 UDP/DTLS/SCTP webrtc-datachannel\na=mid:data\na=sctp-port:5000\n";

    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcDataSdpTest() {
    }

    /** Reads per-media overrides, defaults and secure fingerprint copies. / 미디어의 우선 값, 기본값과 지문의 독립 복사본을 확인한다. */
    public void testTransportInheritanceAndDefaultMessageSize() {
        String sdp = HEADER + TRANSPORT + "m=video 9 UDP/TLS/RTP/SAVPF 96\na=mid:video\n" + DATA + "a=ice-ufrag:DaTa+/\n";
        RtcDataSdp data = RtcDataSdp.read(SdpDescription.parse(sdp), true);
        Check.equal(1, data.getMediaIndex(), "original section index");
        Check.equal("data", data.getMid(), "media identifier");
        Check.equal("DaTa+/", data.getUsernameFragment(), "media override");
        Check.equal("mqyWsAjvtKwTGnvhPztQ9mIf", data.getPassword(), "session password");
        Check.equal("91bbf309c0990a6bec11e38ba2933cee", data.getTlsId(), "session DTLS identifier");
        Check.equal("actpass", data.getSetup(), "initial offer");
        Check.equal(5000, data.getSctpPort(), "explicit SCTP port");
        Check.equal(BigInteger.valueOf(65536), data.getMaxMessageSize(), "omitted receive limit");
        byte[][] fingerprint = data.getFingerprints();
        Check.equal(1, fingerprint.length, "one fingerprint");
        Check.equal(0x19, fingerprint[0][0] & 255, "first digest octet");
        Check.equal(0xa2, fingerprint[0][31] & 255, "last digest octet");
        fingerprint[0][0] = 0;
        Check.equal(0x19, data.getFingerprints()[0][0] & 255, "stored digest is immutable");
    }

    /** Reads the reply's DTLS role and its independent message limit. / 응답의 DTLS 역할과 독립 메시지 한도를 읽는다. */
    public void testAnswerRolesAndExplicitMessageSizes() {
        String sdp = HEADER + TRANSPORT + DATA + "a=setup:active\na=max-message-size:0\n";
        RtcDataSdp data = RtcDataSdp.read(SdpDescription.parse(sdp), false);
        Check.equal("active", data.getSetup(), "media setup overrides session");
        Check.equal(BigInteger.ZERO, data.getMaxMessageSize(), "zero means any size");
        String larger = sdp.replace("active", "passive").replace("size:0", "size:18446744073709551615");
        data = RtcDataSdp.read(SdpDescription.parse(larger), false);
        Check.equal("passive", data.getSetup(), "answerer may be the DTLS server");
        Check.equal(new BigInteger("18446744073709551615"), data.getMaxMessageSize(), "large size does not wrap");
    }

    /** Ignores unrelated, unsupported and explicitly rejected sections. / 무관하거나 미지원이거나 명시적으로 거부한 섹션을 건너뛴다. */
    public void testNoUsableSection() {
        Check.equal(null, RtcDataSdp.read(SdpDescription.parse(HEADER), true), "no media");
        Check.equal(null, RtcDataSdp.read(SdpDescription.parse(HEADER + DATA.replace("application 9", "application 0")), true),
                "zero transport port");
        Check.equal(null, RtcDataSdp.read(SdpDescription.parse(HEADER + DATA.replace("5000", "0")), true), "zero SCTP port");
        Check.equal(null, RtcDataSdp.read(SdpDescription.parse(HEADER + DATA.replace("UDP/", "TCP/")), true), "unsupported TCP");
    }

    /** Rejects malformed values that must never reach a transport session. / 전송 세션으로 넘길 수 없는 잘못된 값을 거부한다. */
    public void testInvalidTransportAttributes() {
        String sdp = HEADER + TRANSPORT + DATA;
        rejects(sdp + "a=ice-ufrag:abc\n");
        rejects(sdp + "a=ice-pwd:not-a-legal-password-here\n");
        rejects(sdp + "a=setup:passive\n");
        rejects(sdp + "a=tls-id:short\n");
        rejects(sdp + "a=fingerprint:sha-256 FF\n");
        rejects(sdp.replace("19:E2", "19-E2"));
        rejects(sdp.replace("a=mid:data\n", ""));
        rejects(sdp + "a=sctp-port:6000\n");
        rejects(sdp.replace("a=sctp-port:5000\n", ""));
        rejects(sdp.replace(":5000", ":4294967297"));
        rejects(sdp + "a=max-message-size:-1\n");
    }

    /** Requires a negotiation error after successful SDP structure parsing. / SDP 구조 파싱이 성공한 뒤 협상 오류가 발생하는지 검사한다.
     * @param input invalid SDP negotiation values / 잘못된 SDP 협상 값 */
    private static void rejects(String input) {
        SdpDescription parsed = SdpDescription.parse(input);
        try {
            RtcDataSdp.read(parsed, true);
            throw new AssertionError("invalid transport attributes were accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "transport error has a reason");
        }
    }
}
