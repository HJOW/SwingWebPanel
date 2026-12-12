package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcVp8Sdp.Direction;

/** Builds local JSEP descriptions for a single UDP transport. / UDP 전송 하나의 로컬 JSEP 설명을 만든다. */
public final class RtcDataSdpWriter {
    /** Offer media identifier allocated to the sole data association. / 단일 데이터 연결에 배정한 제안 미디어 식별자. */
    private static final String LOCAL_MID = "0";
    /** SDP default address until ICE nominates a candidate. / ICE가 후보를 지명하기 전까지의 SDP 기본 주소. */
    private static final String DEFAULT_ADDRESS = "IN IP4 0.0.0.0";
    /** Characters for uppercase hexadecimal certificate digests. / 인증서 다이제스트의 대문자 16진 문자. */
    private static final String HEX = "0123456789ABCDEF";
    /** Default dynamic payload mapping in an initial VP8 offer. / 초기 VP8 제안의 기본 동적 페이로드 매핑. */
    private static final int DEFAULT_VP8 = 96;

    /** Stable SDP session identifier across offers. / 여러 제안에서 유지하는 SDP 세션 식별자. */
    private final long sessionId;
    /** ICE username fragment from the local transport. / 로컬 전송의 ICE 사용자 이름 조각. */
    private final String usernameFragment;
    /** ICE short-term password from the local transport. / 로컬 전송의 ICE 단기 비밀번호. */
    private final String password;
    /** Local certificate fingerprint in SDP form. / SDP 형식의 로컬 인증서 지문. */
    private final String fingerprint;
    /** Local DTLS connection identifier. / 로컬 DTLS 연결 식별자. */
    private final String tlsId;
    /** Local SCTP association port. / 로컬 SCTP 연결 포트. */
    private final int sctpPort;
    /** Maximum message size the local peer is willing to receive. / 로컬 피어가 수신할 최대 메시지 크기. */
    private final int maxMessageSize;
    /** Candidate snapshot captured at creation. / 생성 시 확보한 후보 스냅샷. */
    private final List<IceCandidate> candidates;
    /** Whether the candidate snapshot completes this generation. / 후보 스냅샷이 현재 세대를 완료하는지 여부. */
    private final boolean complete;

    /** Captures the local transport parameters for offer and answer generation. / 제안과 응답 생성에 쓸 로컬 전송 매개변수를 확보한다.
     * @param sessionId nonnegative origin session identifier / 음수가 아닌 원점 세션 식별자
     * @param usernameFragment local ICE username fragment / 로컬 ICE 사용자 이름 조각
     * @param password local ICE password / 로컬 ICE 비밀번호
     * @param fingerprint SHA-256 hash of the local certificate / 로컬 인증서의 SHA-256 해시
     * @param tlsId local DTLS connection identifier / 로컬 DTLS 연결 식별자
     * @param sctpPort local nonzero SCTP port / 0이 아닌 로컬 SCTP 포트
     * @param maxMessageSize local receive limit or zero / 로컬 수신 한도 또는 0 */
    public RtcDataSdpWriter(long sessionId, String usernameFragment, String password, byte[] fingerprint, String tlsId,
            int sctpPort, int maxMessageSize) {
        this(sessionId, usernameFragment, password, fingerprint, tlsId, sctpPort, maxMessageSize, Collections.<IceCandidate>emptyList(), false);
    }

    /** Captures local transport parameters and any already gathered candidates. / 로컬 전송 매개변수와 이미 수집한 후보를 확보한다.
     * @param sessionId nonnegative origin session identifier / 음수가 아닌 원점 세션 식별자
     * @param usernameFragment local ICE username fragment / 로컬 ICE 사용자 이름 조각
     * @param password local ICE password / 로컬 ICE 비밀번호
     * @param fingerprint SHA-256 hash of the local certificate / 로컬 인증서의 SHA-256 해시
     * @param tlsId local DTLS connection identifier / 로컬 DTLS 연결 식별자
     * @param sctpPort local nonzero SCTP port / 0이 아닌 로컬 SCTP 포트
     * @param maxMessageSize local receive limit or zero / 로컬 수신 한도 또는 0
     * @param candidates gathered local ICE candidates / 수집한 로컬 ICE 후보
     * @param complete whether candidate gathering ended / 후보 수집을 끝냈는지 여부 */
    public RtcDataSdpWriter(long sessionId, String usernameFragment, String password, byte[] fingerprint, String tlsId,
            int sctpPort, int maxMessageSize, List<IceCandidate> candidates, boolean complete) {
        if (sessionId < 0 || sctpPort < 1 || sctpPort > 65535 || maxMessageSize < 0) {
            throw new IllegalArgumentException("Invalid local data channel parameters");
        }
        if (!RtcSdpTransport.validTlsId(tlsId)) {
            throw new IllegalArgumentException("Invalid DTLS connection identifier");
        }
        this.sessionId = sessionId;
        this.usernameFragment = RtcSdpTransport.iceText(usernameFragment, 4, "ice-ufrag");
        this.password = RtcSdpTransport.iceText(password, 22, "ice-pwd");
        this.fingerprint = formatFingerprint(fingerprint);
        this.tlsId = tlsId;
        this.sctpPort = sctpPort;
        this.maxMessageSize = maxMessageSize;
        this.candidates = new ArrayList<IceCandidate>(candidates);
        this.complete = complete;
    }

    /** Returns a copy of the candidates included by this SDP writer. / 이 SDP 작성기에 포함된 후보의 복사본을 반환한다.
     * @return current candidate snapshot / 현재 후보 스냅샷 */
    List<IceCandidate> candidates() {
        return new ArrayList<IceCandidate>(candidates);
    }

    /** Generates a single data association offer with the captured candidate snapshot. / 확보한 후보 스냅샷으로 단일 데이터 연결 제안을 생성한다.
     * @param version nonnegative session description version / 음수가 아닌 세션 설명 판번호
     * @return CRLF-separated offer SDP / CRLF로 구분한 제안 SDP */
    public String createOffer(long version) {
        StringBuilder builder = start(version);
        line(builder, "a=group:BUNDLE " + LOCAL_MID);
        appendAccepted(builder, LOCAL_MID, "actpass");
        return builder.toString();
    }

    /** Answers a UDP data offer and rejects unsupported proposals in their original positions. / UDP 데이터 제안에 응답하며 미지원 제안은 원래 위치에서 거부한다.
     * @param version nonnegative session description version / 음수가 아닌 세션 설명 판번호
     * @param offer remote parsed offer / 해석한 원격 제안
     * @param passive true for a local DTLS server, false for a client / 로컬 DTLS 서버면 true, 클라이언트면 false
     * @return CRLF-separated answer SDP / CRLF로 구분한 응답 SDP */
    public String createAnswer(long version, SdpDescription offer, boolean passive) {
        RtcDataSdp data = RtcDataSdp.read(offer, true);
        StringBuilder builder = start(version);
        if (data != null && inOfferedBundle(offer.getSession(), data.getMid())) {
            line(builder, "a=group:BUNDLE " + data.getMid());
        }
        List<SdpDescription.Media> offered = offer.getMedia();
        for (int index = 0; index < offered.size(); index++) { // 원격 제안의 미디어 섹션 순서를 응답에서도 유지한다.
            if (data != null && data.getMediaIndex() == index) {
                appendAccepted(builder, data.getMid(), passive ? "passive" : "active");
            } else {
                appendRejected(builder, offered.get(index));
            }
        }
        return builder.toString();
    }

    /** Generates an independent VP8 offer on the captured transport. / 확보한 전송에서 독립 VP8 제안을 생성한다.
     * @param version session description version / 세션 설명 판번호
     * @param direction local sending and receiving permissions / 로컬 송수신 권한
     * @param source local synchronization source / 로컬 동기 출처
     * @param cname local RTCP canonical name / 로컬 RTCP 정규 이름
     * @param reducedSize whether to offer reduced-size RTCP / 축소 크기 RTCP 사용 제안 여부
     * @return CRLF-separated offer SDP / CRLF로 구분한 제안 SDP */
    String createVp8Offer(long version, Direction direction, long source, String cname, boolean reducedSize) {
        StringBuilder builder = start(version);
        line(builder, "a=group:BUNDLE " + LOCAL_MID);
        appendVideo(builder, LOCAL_MID, "actpass", DEFAULT_VP8, direction, source, cname, true, reducedSize);
        return builder.toString();
    }

    /** Accepts one compatible VP8 section and preserves the order of unsupported sections. / 호환 VP8 섹션 하나를 수락하고 미지원 섹션의 순서를 보존한다.
     * @param version session description version / 세션 설명 판번호
     * @param offer remote parsed offer / 해석한 원격 제안
     * @param passive whether this side uses the server DTLS role / 이쪽이 DTLS 서버 역할을 사용할지 여부
     * @param preferred initial local video permissions / 최초 로컬 영상 권한
     * @param source local synchronization source / 로컬 동기 출처
     * @param cname local RTCP canonical name / 로컬 RTCP 정규 이름
     * @return CRLF-separated answer SDP / CRLF로 구분한 응답 SDP */
    String createVp8Answer(long version, SdpDescription offer, boolean passive, Direction preferred, long source, String cname) {
        RtcVp8Sdp video = RtcVp8Sdp.read(offer, -1);
        StringBuilder builder = start(version);
        if (video != null && inOfferedBundle(offer.getSession(), video.mid)) {
            line(builder, "a=group:BUNDLE " + video.mid);
        }
        List<SdpDescription.Media> sections = offer.getMedia();
        for (int i = 0; i < sections.size(); i++) { // 응답은 받았던 m= 줄의 순서를 따른다.
            if (video != null && video.index == i) {
                Direction direction = Direction.of(preferred.send && video.direction.receive, preferred.receive && video.direction.send);
                appendVideo(builder, video.mid, passive ? "passive" : "active", video.payloadType, direction, source, cname,
                        video.pictureLoss, video.reducedSize);
            } else {
                appendRejected(builder, sections.get(i));
            }
        }
        return builder.toString();
    }

    /** Emits a secure bundled-capable VP8 section with its transport attributes. / 전송 속성을 포함한 번들 가능 보안 VP8 섹션을 쓴다.
     * @param builder SDP being generated / 생성 중인 SDP
     * @param mid media identifier / 미디어 식별자
     * @param setup SDP DTLS role / SDP DTLS 역할
     * @param payload negotiated VP8 type / 협상 VP8 유형
     * @param direction sending and receiving permissions / 송수신 권한
     * @param source local synchronization source / 로컬 동기 출처
     * @param cname local RTCP canonical name / 로컬 RTCP 정규 이름
     * @param pli whether picture loss feedback is enabled / 화면 손실 피드백 활성 여부
     * @param reducedSize whether to advertise reduced-size RTCP / 축소 크기 RTCP를 알릴지 여부 */
    private void appendVideo(StringBuilder builder, String mid, String setup, int payload, Direction direction, long source,
            String cname, boolean pli, boolean reducedSize) {
        line(builder, "m=video 9 " + RtcVp8Sdp.PROFILE + " " + payload);
        appendTransport(builder, mid, setup);
        line(builder, "a=" + direction.attribute);
        line(builder, "a=rtcp-mux");
        if (reducedSize) {
            line(builder, "a=rtcp-rsize");
        }
        line(builder, "a=rtpmap:" + payload + " VP8/90000");
        if (pli) {
            line(builder, "a=rtcp-fb:" + payload + " nack pli");
        }
        if (direction.send) {
            line(builder, "a=ssrc:" + source + " cname:" + cname);
        }
        appendCandidates(builder);
    }

    /** Writes common session-level origin and ICE options. / 세션 수준 공통 원점과 ICE 옵션을 쓴다.
     * @param version session description version / 세션 설명 판번호
     * @return the builder with session fields / 세션 필드를 담은 빌더 */
    private StringBuilder start(long version) {
        if (version < 0) {
            throw new IllegalArgumentException("Invalid SDP version");
        }
        StringBuilder builder = new StringBuilder(512);
        line(builder, "v=0");
        line(builder, "o=- " + sessionId + " " + version + " " + DEFAULT_ADDRESS);
        line(builder, "s=-");
        line(builder, "t=0 0");
        line(builder, "a=ice-options:trickle");
        return builder;
    }

    /** Writes the selected section and all of its local transport attributes. / 선택한 섹션과 모든 로컬 전송 속성을 쓴다.
     * @param builder SDP being generated / 생성 중인 SDP
     * @param mid media section identifier / 미디어 섹션 식별자
     * @param setup SDP DTLS role / SDP DTLS 역할 */
    private void appendAccepted(StringBuilder builder, String mid, String setup) {
        line(builder, "m=application 9 " + RtcDataSdp.UDP_PROFILE + " " + RtcDataSdp.DATA_FORMAT);
        appendTransport(builder, mid, setup);
        line(builder, "a=sctp-port:" + sctpPort);
        line(builder, "a=max-message-size:" + maxMessageSize);
        appendCandidates(builder);
    }

    /** Writes the local transport attributes common to application and media sections. / 앱과 미디어 섹션의 공통 로컬 전송 속성을 쓴다.
     * @param builder SDP being generated / 생성 중인 SDP
     * @param mid media section identifier / 미디어 섹션 식별자
     * @param setup SDP DTLS role / SDP DTLS 역할 */
    private void appendTransport(StringBuilder builder, String mid, String setup) {
        line(builder, "c=" + DEFAULT_ADDRESS);
        line(builder, "a=mid:" + mid);
        line(builder, "a=ice-ufrag:" + usernameFragment);
        line(builder, "a=ice-pwd:" + password);
        line(builder, "a=fingerprint:sha-256 " + fingerprint);
        line(builder, "a=setup:" + setup);
        line(builder, "a=tls-id:" + tlsId);
    }

    /** Appends the ICE candidate snapshot at the end of its section. / 섹션의 끝에 ICE 후보 스냅샷을 넣는다.
     * @param builder SDP being generated / 생성 중인 SDP */
    private void appendCandidates(StringBuilder builder) {
        for (IceCandidate candidate : candidates) { // 이미 수집한 후보를 SDP에 넣고 이후 Trickle 후보와 구분한다.
            line(builder, "a=" + candidate.getText());
        }
        if (complete) {
            line(builder, "a=end-of-candidates");
        }
    }

    /** Keeps the offered media type, protocol, one format and its identifier on rejection. / 거부 시 제안의 미디어 유형·프로토콜·형식 하나·식별자를 유지한다.
     * @param builder SDP being generated / 생성 중인 SDP
     * @param media rejected offer section / 거부하는 제안 섹션 */
    private static void appendRejected(StringBuilder builder, SdpDescription.Media media) {
        line(builder, "m=" + media.getKind() + " 0 " + media.getProtocol() + " " + media.getFormats().get(0));
        line(builder, "c=" + DEFAULT_ADDRESS);
        List<String> mids = media.getAttributes("mid");
        if (!mids.isEmpty()) {
            String value = mids.get(0);
            if (mids.size() != 1 || value == null || value.length() == 0 || value.indexOf(' ') >= 0 || value.indexOf('\t') >= 0) {
                throw new IllegalArgumentException("Invalid mid in a rejected media section");
            }
            line(builder, "a=mid:" + value);
        }
    }

    /** Tests whether the remote offered BUNDLE for the selected MID. / 원격에서 선택 MID에 BUNDLE을 제안했는지 검사한다.
     * @param session session attributes / 세션 속성
     * @param mid selected media identifier / 선택한 미디어 식별자
     * @return true if the mid belongs to an offered BUNDLE group / MID가 제안된 BUNDLE 그룹에 있으면 true */
    private static boolean inOfferedBundle(SdpDescription.Section session, String mid) {
        for (String group : session.getAttributes("group")) { // 동일한 그룹 의미에 속한 MID를 토큰 단위로 비교한다.
            if (group == null) {
                continue;
            }
            String[] members = group.split("[ \t]+");
            if (members.length > 1 && "BUNDLE".equals(members[0])) {
                for (int i = 1; i < members.length; i++) { // 부분 문자열로 같은 식별자로 오인하지 않는다.
                    if (mid.equals(members[i])) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Formats the local certificate digest using SDP's hex-pair notation. / 로컬 인증서 다이제스트를 SDP의 16진 바이트 표기로 만든다.
     * @param bytes SHA-256 digest / SHA-256 다이제스트
     * @return colon-delimited octets / 콜론으로 구분한 바이트 */
    private static String formatFingerprint(byte[] bytes) {
        if (bytes == null || bytes.length != RtcSdpTransport.FINGERPRINT_LENGTH) {
            throw new IllegalArgumentException("Invalid SHA-256 fingerprint");
        }
        StringBuilder builder = new StringBuilder(bytes.length * 3 - 1);
        for (int i = 0; i < bytes.length; i++) { // 각 바이트에 두 자리 대문자 16진 표기를 쓴다.
            if (i != 0) {
                builder.append(':');
            }
            int value = bytes[i] & 255;
            builder.append(HEX.charAt(value >>> 4));
            builder.append(HEX.charAt(value & 15));
        }
        return builder.toString();
    }

    /** Adds one SDP line with its network line separator. / SDP의 네트워크 줄 구분자와 함께 한 줄을 추가한다.
     * @param builder SDP being generated / 생성 중인 SDP
     * @param value SDP line / SDP 줄 */
    private static void line(StringBuilder builder, String value) {
        builder.append(value).append("\r\n");
    }
}
