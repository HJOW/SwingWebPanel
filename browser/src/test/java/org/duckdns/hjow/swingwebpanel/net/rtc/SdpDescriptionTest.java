package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.Arrays;
import java.util.Collections;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests SDP structure and source-preserving parsing for peer negotiation. / 피어 협상에 쓰는 SDP 구조와 원문 보존을 검증한다. */
public final class SdpDescriptionTest {
    /** Minimal session header with nontrivial identifiers. / 긴 식별자를 가진 최소 세션 헤더. */
    private static final String HEADER = "v=0\no=- 92233720368547758081 42 IN IP6 ::1\ns= \nt=0 0\n";

    /** Creates the test suite. / 시험 모음을 만든다. */
    public SdpDescriptionTest() {
    }

    /** Reads data and media sections, preserving repeated attributes and format preference. / 데이터·미디어 섹션, 반복 속성과 형식 우선순위를 보존한다. */
    public void testReadsBundledOfferAndPreservesOriginalText() {
        String text = (HEADER + "a=group:BUNDLE data video\na=ice-options:trickle\n"
                + "m=application 9 UDP/DTLS/SCTP webrtc-datachannel\nc=IN IP6 ::\na=mid:data\na=sctp-port:5000\n"
                + "m=video 9 UDP/TLS/RTP/SAVPF 96 98\nc=IN IP6 ::\na=mid:video\na=recvonly\na=rtcp-mux\n"
                + "a=rtpmap:96 VP8/90000\na=rtpmap:98 VP9/90000\na=extension:foo:bar\n").replace("\n", "\r\n");
        SdpDescription parsed = SdpDescription.parse(text);
        Check.equal(text, parsed.getText(), "original CRLF description");
        Check.equal(Collections.singletonList("BUNDLE data video"), parsed.getSession().getAttributes("group"), "session-level group");
        Check.equal(2, parsed.getMedia().size(), "sections preserve order");
        SdpDescription.Media data = parsed.getMedia().get(0);
        Check.equal("application", data.getKind(), "data section kind");
        Check.equal(9, data.getPort(), "default negotiation port");
        Check.equal(1, data.getPortCount(), "one port is implicit");
        Check.equal("UDP/DTLS/SCTP", data.getProtocol(), "data transport protocol");
        Check.equal(Collections.singletonList("webrtc-datachannel"), data.getFormats(), "data section format");
        Check.equal(Collections.singletonList("5000"), data.getAttributes("sctp-port"), "SCTP attribute");
        SdpDescription.Media video = parsed.getMedia().get(1);
        Check.equal(Arrays.asList("96", "98"), video.getFormats(), "codec preference order");
        Check.equal(Arrays.asList("96 VP8/90000", "98 VP9/90000"), video.getAttributes("rtpmap"), "repeated codec attributes");
        Check.equal(Collections.singletonList("foo:bar"), video.getAttributes("extension"), "attribute accepts subsequent colons");
        Check.equal(Collections.singletonList(null), video.getAttributes("rtcp-mux"), "property attribute has no value");
        Check.equal(Collections.emptyList(), video.getAttributes("sctp-port"), "attributes are scoped to their media line");
    }

    /** Keeps rejected sections and reports a declared port span. / 거부한 섹션을 보존하고 선언한 포트 수를 제공한다. */
    public void testKeepsRejectedMediaAndPortCount() {
        SdpDescription result = SdpDescription.parse("v=0\no=- 7 1 IN IP4 127.0.0.1\ns=video\nc=IN IP4 0.0.0.0\n"
                + "t=0 0\nm=audio 0 UDP/TLS/RTP/SAVPF 111\na=inactive\nm=video 4096/2 RTP/AVP 96");
        Check.equal(0, result.getMedia().get(0).getPort(), "rejected media keeps its section");
        Check.equal(4096, result.getMedia().get(1).getPort(), "base port of a multichannel section");
        Check.equal(2, result.getMedia().get(1).getPortCount(), "explicit port count");
    }

    /** Rejects malformed input at the affected line. / 잘못된 입력을 해당 줄에서 거부한다. */
    public void testSyntaxLineNumbers() {
        rejected("v=1\n", 1);
        rejected("v=0\no=- 92233720368547758081 bad IN IP6 ::1\n", 2);
        rejected("v=0\no=- 2 1 IN IP6 ::1\ns=\n", 3);
        rejected(HEADER + "m=video 0 UDP/TLS/RTP/SAVPF 96\n", 5);
        rejected(HEADER + "m=application 999999999999 UDP/DTLS/SCTP webrtc-datachannel\n", 5);
        rejected(HEADER + "m=video 9/0 UDP/TLS/RTP/SAVPF 96\n", 5);
        rejected(HEADER + "a=bad name:value\n", 5);
        rejected(HEADER + "a=mid:0\rbroken\n", 5);
        rejected(HEADER + "m=video 9 UDP/TLS/RTP/SAVPF 96\nc=wrong\n", 6);
        rejected(HEADER + "t=invalid 0\n", 5);
    }

    /** Verifies the parser's one-based syntax error location. / 파서의 구문 오류 줄 번호를 확인한다.
     * @param input malformed description / 잘못된 설명
     * @param line expected failure line / 기대 오류 줄 */
    private static void rejected(String input, int line) {
        try {
            SdpDescription.parse(input);
            throw new AssertionError("invalid SDP was accepted");
        } catch (SdpDescription.SyntaxException error) {
            Check.equal(line, error.getLineNumber(), "source line of the malformed field");
        }
    }
}
