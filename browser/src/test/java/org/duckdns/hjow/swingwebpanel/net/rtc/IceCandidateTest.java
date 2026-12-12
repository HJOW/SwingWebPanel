package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests ICE candidate SDP and its round trip through a real host candidate. / ICE 후보 SDP와 실제 호스트 후보의 왕복을 시험한다. */
public final class IceCandidateTest {
    /** Example relay candidate with related transport and extension tokens. / 관련 전송과 확장 토큰을 가진 릴레이 후보 예시. */
    private static final String RELAY = "candidate:abc+/1 1 UDP 16777215 2001:db8::7 5578 typ relay raddr 192.0.2.1 rport 5577 network-cost 25";
    /** The password used in the local SDP round trip. / 로컬 SDP 왕복에서 쓰는 비밀번호. */
    private static final String PASSWORD = "mqyWsAjvtKwTGnvhPztQ9mIf";

    /** Creates the suite. / 시험 모음을 만든다. */
    public IceCandidateTest() {
    }

    /** Reads IPv6, related-address and extension pairs while preserving wire tokens. / 전송 토큰을 보존하면서 IPv6와 관련 주소, 확장 쌍을 읽는다. */
    public void testRelayCandidateAndUnresolvedName() {
        IceCandidate relay = IceCandidate.parse("a=" + RELAY);
        Check.equal(RELAY, relay.getText(), "extension tokens preserved");
        Check.equal("abc+/1", relay.getFoundation(), "foundation is case-sensitive");
        Check.equal("udp", relay.getTransport(), "normalized transport");
        Check.equal(1, relay.getComponent(), "component");
        Check.equal(16777215, relay.getPriority(), "numeric priority");
        Check.equal("relay", relay.getType(), "selected type");
        Check.equal("2001:db8::7", relay.getAddress(), "signaled IPv6");
        Check.equal(16, relay.getEndpoint().getAddress().getAddress().length, "numeric IPv6 endpoint");
        Check.equal(5578, relay.getPort(), "transport port");
        Check.equal("192.0.2.1", relay.getRelatedAddress(), "related IP");
        Check.equal(5577, relay.getRelatedPort(), "related port");
        IceCandidate host = IceCandidate.parse("3 1 tcp 111 abc123.local 9 typ host tcptype active");
        Check.equal("abc123.local", host.getAddress(), "name retained in a candidate");
        Check.equal(null, host.getEndpoint(), "no DNS resolution for FQDN candidates");
        Check.equal("tcp", host.getTransport(), "transport extension retained");
        Check.equal(-1, host.getRelatedPort(), "no related port in the host candidate");
    }

    /** Round-trips a bound UDP candidate and an end-of-candidates marker through a generated offer. / 바인딩 UDP 후보와 후보 완료 표시를 생성한 제안으로 왕복한다.
     * @throws Exception on unexpected socket error / 예상치 못한 소켓 오류 시 */
    public void testLocalCandidateAndEndOfCandidatesSdp() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        IceHostConnection host = new IceHostConnection(loopback, new IceCredentials("ice1", PASSWORD));
        try {
            IceCandidate candidate = host.getLocalCandidate();
            Check.equal(host.getLocalAddress(), candidate.getEndpoint(), "real bound port");
            Check.equal("7f000001", candidate.getFoundation(), "stable address foundation");
            List<IceCandidate> candidates = new ArrayList<IceCandidate>();
            candidates.add(candidate);
            RtcDataSdpWriter writer = new RtcDataSdpWriter(12, "ice1", PASSWORD, new byte[32], "0123456789abcdefghij",
                    5000, 65536, candidates, true);
            candidates.clear();
            RtcDataSdp data = RtcDataSdp.read(SdpDescription.parse(writer.createOffer(3)), true);
            Check.equal(1, data.getCandidates().size(), "captured candidate snapshot");
            Check.equal(candidate.getText(), data.getCandidates().get(0).getText(), "candidate SDP round-trip");
            Check.isTrue(data.hasEndOfCandidates(), "end-of-candidates flag");
        } finally {
            host.close();
        }
    }

    /** Rejects malformed numeric ranges and SDP injection at the parsing boundary. / 잘못된 숫자 범위와 SDP 줄 삽입을 파싱 경계에서 거부한다. */
    public void testInvalidTokensAndBounds() {
        reject(RELAY.replace("16777215", "2147483648"));
        reject(RELAY.replace("abc+/1 1", "abc+/1 257"));
        reject(RELAY.replace("2001:db8::7", "300.0.0.1"));
        reject(RELAY.replace("2001:db8::7", "2001:db8:::7"));
        reject(RELAY.replace("5578", "65536"));
        reject(RELAY + " rport 55");
        reject(RELAY + " network-id");
        reject(RELAY + "\r\na=end-of-candidates");
    }

    /** Requires invalid candidate input to fail before candidate selection. / 잘못된 후보 입력을 후보 선택 전에 거부하는지 확인한다.
     * @param text invalid candidate text / 잘못된 후보 텍스트 */
    private static void reject(String text) {
        try {
            IceCandidate.parse(text);
            throw new AssertionError("invalid candidate was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "error identifies a malformed candidate");
        }
    }
}
