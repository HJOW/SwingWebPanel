package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.Direction;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.G711Payload;

/** Builds local JSEP descriptions for a single UDP transport. / UDP 전송 하나의 로컬 JSEP 설명을 만든다. */
public final class RtcDataSdpWriter {
    /** Offer media identifier allocated to the sole data association. / 단일 데이터 연결에 배정한 제안 미디어 식별자. */
    private static final String LOCAL_MID = "0";
    /** Video MID when the first slot carries bundled audio. / 첫 슬롯에서 번들 오디오를 전송할 때의 영상 MID. */
    private static final String BUNDLED_VIDEO_MID = "1";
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

    /** Generates a secure audio offer with both static G.711 numbers. / 고정 G.711 번호 두 개로 보안 오디오 제안을 만든다.
     * @param version SDP session version / SDP 세션 판번호
     * @param direction local send and receive permissions / 로컬 송수신 권한
     * @param source RTP synchronization source / RTP 동기 출처
     * @param cname local RTCP canonical name / 로컬 RTCP 정규 이름
     * @return single audio section offer / 오디오 섹션 하나의 제안 */
    String createAudioOffer(long version, Direction direction, long source, String cname) {
        StringBuilder builder = start(version);
        line(builder, "a=group:BUNDLE " + LOCAL_MID);
        appendAudio(builder, LOCAL_MID, "actpass", 0, G711Payload.PCMU, true, direction, source, cname);
        return builder.toString();
    }

    /** Answers one compatible audio section and rejects all others in place. / 호환 오디오 섹션 하나에 응답하고 나머지를 제자리에서 거부한다.
     * @param version SDP session version / SDP 세션 판번호
     * @param offer remote offer with its original media order / 원래 미디어 순서를 가진 원격 제안
     * @param passive whether DTLS uses the server role / DTLS 서버 역할 사용 여부
     * @param preferred local send and receive permissions / 로컬 송수신 권한
     * @param source RTP synchronization source / RTP 동기 출처
     * @param cname local RTCP canonical name / 로컬 RTCP 정규 이름
     * @return single audio acceptance or an all-rejected SDP / 오디오 하나를 수락하거나 모두 거부하는 SDP */
    String createAudioAnswer(long version, SdpDescription offer, boolean passive, Direction preferred, long source, String cname) {
        RtcAudioSdp selected = RtcAudioSdp.read(offer);
        StringBuilder builder = start(version);
        if (selected != null && inOfferedBundle(offer.getSession(), selected.mid)) {
            line(builder, "a=group:BUNDLE " + selected.mid);
        }
        List<SdpDescription.Media> sections = offer.getMedia();
        for (int i = 0; i < sections.size(); i++) { // 제안의 m= 줄 순서를 보존한다.
            if (selected != null && selected.index == i) {
                Direction direction = Direction.of(preferred.send && selected.direction.receive, preferred.receive && selected.direction.send);
                appendAudio(builder, selected.mid, passive ? "passive" : "active", selected.payloadType, selected.encoding,
                        false, direction, source, cname);
            } else {
                appendRejected(builder, sections.get(i));
            }
        }
        return builder.toString();
    }

    /** Offers audio and video on a single ICE and DTLS association. / 한 ICE·DTLS 연관에서 오디오와 비디오를 함께 제안한다.
     * @param version SDP session version / SDP 세션 판번호
     * @param audio local audio permissions / 로컬 오디오 권한
     * @param video local video permissions / 로컬 비디오 권한
     * @param audioSource local audio source / 로컬 오디오 출처
     * @param videoSource local video source / 로컬 비디오 출처
     * @param cname local RTCP name / 로컬 RTCP 이름
     * @return offer with one tagged path and a bundle-only video follower / 태그가 붙은 경로 하나와 BUNDLE 전용 비디오가 있는 제안 */
    String createMediaOffer(long version, Direction audio, Direction video, long audioSource, long videoSource, String cname) {
        StringBuilder builder = start(version);
        line(builder, "a=group:BUNDLE " + LOCAL_MID + " " + BUNDLED_VIDEO_MID);
        appendAudio(builder, LOCAL_MID, "actpass", 0, G711Payload.PCMU, true, audio, audioSource, cname);
        appendVideo(builder, BUNDLED_VIDEO_MID, null, DEFAULT_VP8, video, videoSource, cname, true, true, true);
        return builder.toString();
    }

    /** Answers compatible audio and video with one selected BUNDLE tag. / 호환 오디오와 비디오에 BUNDLE 태그 하나로 응답한다.
     * @param version SDP session version / SDP 세션 판번호
     * @param offer original remote description / 원격 원래 설명
     * @param passive whether DTLS uses the server role / DTLS 서버 역할 사용 여부
     * @param audio local audio permissions / 로컬 오디오 권한
     * @param video local video permissions / 로컬 비디오 권한
     * @param audioSource local audio source / 로컬 오디오 출처
     * @param videoSource local video source / 로컬 비디오 출처
     * @param cname local RTCP name / 로컬 RTCP 이름
     * @return answer with both sections or null when no common route is usable / 두 섹션에 대한 응답. 공통 경로가 없으면 null */
    String createMediaAnswer(long version, SdpDescription offer, boolean passive, Direction audio, Direction video,
            long audioSource, long videoSource, String cname) {
        RtcAudioSdp offeredAudio = RtcAudioSdp.read(offer, true);
        RtcVp8Sdp offeredVideo = RtcVp8Sdp.read(offer, -1, true);
        int tag = RtcBundleSdp.offerTag(offer, offeredAudio, offeredVideo);
        if (tag < 0) {
            return null;
        }
        Direction audioAnswer = Direction.of(audio.send && offeredAudio.direction.receive, audio.receive && offeredAudio.direction.send);
        Direction videoAnswer = Direction.of(video.send && offeredVideo.direction.receive, video.receive && offeredVideo.direction.send);
        if (audioAnswer == Direction.INACTIVE || videoAnswer == Direction.INACTIVE) {
            return null;
        }
        boolean audioTagged = tag == offeredAudio.index;
        String setup = passive ? "passive" : "active";
        StringBuilder builder = start(version);
        line(builder, "a=group:BUNDLE " + (audioTagged ? offeredAudio.mid + " " + offeredVideo.mid : offeredVideo.mid + " " + offeredAudio.mid));
        List<SdpDescription.Media> sections = offer.getMedia();
        for (int i = 0; i < sections.size(); i++) { // 제안의 인덱스를 보존하고 비선택 섹션을 명시적으로 거부한다.
            if (i == offeredAudio.index) {
                appendAudio(builder, offeredAudio.mid, audioTagged ? setup : null, offeredAudio.payloadType, offeredAudio.encoding,
                        false, audioAnswer, audioSource, cname);
            } else if (i == offeredVideo.index) {
                appendVideo(builder, offeredVideo.mid, audioTagged ? null : setup, offeredVideo.payloadType, videoAnswer, videoSource,
                        cname, offeredVideo.pictureLoss, offeredVideo.reducedSize);
            } else {
                appendRejected(builder, sections.get(i));
            }
        }
        return builder.toString();
    }

    /** Writes a selected audio section and its RTP mapping. / 선택 오디오 섹션과 RTP 매핑을 쓴다.
     * @param builder SDP being generated / 생성 중인 SDP
     * @param mid media identifier / 미디어 식별자
     * @param setup DTLS role or null for a BUNDLE follower / DTLS 역할. BUNDLE의 태그 아닌 섹션이면 null
     * @param payload chosen audio payload number / 고른 오디오 페이로드 번호
     * @param encoding chosen codec / 고른 코덱
     * @param includeAlaw whether to advertise static PCMA in an offer / 제안에서 고정 PCMA도 알릴지 여부
     * @param direction send and receive permissions / 송수신 권한
     * @param source RTP synchronization source / RTP 동기 출처
     * @param cname local RTCP canonical name / 로컬 RTCP 정규 이름 */
    private void appendAudio(StringBuilder builder, String mid, String setup, int payload, G711Payload encoding, boolean includeAlaw,
            Direction direction, long source, String cname) {
        line(builder, "m=audio 9 " + RtcRtpAttributes.PROFILE + " " + payload + (includeAlaw ? " 8" : ""));
        appendRtpTransport(builder, mid, setup, false);
        line(builder, "a=" + direction.attribute);
        line(builder, "a=rtcp-mux");
        line(builder, "a=rtpmap:" + payload + " " + encoding.name() + "/" + G711Payload.CLOCK_RATE);
        if (includeAlaw) {
            line(builder, "a=rtpmap:8 PCMA/" + G711Payload.CLOCK_RATE);
        }
        if (direction.send) {
            line(builder, "a=ssrc:" + source + " cname:" + cname);
        }
        if (setup != null) {
            appendCandidates(builder);
        }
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
        appendVideo(builder, mid, setup, payload, direction, source, cname, pli, reducedSize, false);
    }

    /** Writes VP8 media with or without separately advertised transport. / 독립 전송 선언의 유무에 맞춰 VP8 미디어를 쓴다.
     * @param builder SDP being generated / 생성 중인 SDP
     * @param mid media identifier / 미디어 식별자
     * @param setup DTLS role or null for a BUNDLE follower / DTLS 역할. BUNDLE의 태그 아닌 섹션이면 null
     * @param payload negotiated VP8 type / 협상 VP8 유형
     * @param direction selected media direction / 선택한 미디어 방향
     * @param source local media source / 로컬 미디어 출처
     * @param cname local RTCP name / 로컬 RTCP 이름
     * @param pli whether picture-loss feedback is accepted / 화면 손실 피드백 수락 여부
     * @param reducedSize whether a reduced RTCP packet is accepted / 축소 RTCP 패킷 수락 여부
     * @param bundleOnly whether this is a zero-port bundle-only offer / 포트가 0인 BUNDLE 전용 제안 여부 */
    private void appendVideo(StringBuilder builder, String mid, String setup, int payload, Direction direction, long source,
            String cname, boolean pli, boolean reducedSize, boolean bundleOnly) {
        line(builder, "m=video " + (bundleOnly ? 0 : 9) + " " + RtcRtpAttributes.PROFILE + " " + payload);
        appendRtpTransport(builder, mid, setup, bundleOnly);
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
        if (setup != null) {
            appendCandidates(builder);
        }
    }

    /** Writes either a tagged RTP transport or a BUNDLE follower identifier. / 태그 RTP 전송 또는 BUNDLE의 태그 아닌 식별자를 쓴다.
     * @param builder SDP being generated / 생성 중인 SDP
     * @param mid media identifier / 미디어 식별자
     * @param setup DTLS role if the m-line advertises its own path / m 줄에 독립 경로를 알릴 때의 DTLS 역할
     * @param bundleOnly whether a zero port is intended to remain available in BUNDLE / 0 포트를 BUNDLE에서 사용할 수 있게 제안하는지 여부 */
    private void appendRtpTransport(StringBuilder builder, String mid, String setup, boolean bundleOnly) {
        if (setup != null) {
            appendTransport(builder, mid, setup);
        } else {
            line(builder, "c=" + DEFAULT_ADDRESS);
            line(builder, "a=mid:" + mid);
            if (bundleOnly) {
                line(builder, "a=bundle-only");
            }
        }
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
        return !RtcBundleSdp.group(session, mid).isEmpty();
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
