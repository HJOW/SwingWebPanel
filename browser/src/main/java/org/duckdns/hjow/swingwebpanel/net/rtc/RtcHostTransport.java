package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoProvider;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Description;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.Direction;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.Vp8RtpAssembler;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.Vp8RtpPacketizer;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.RtcDataTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunServer;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnServerCredentials;

/** Owns one peer's local candidate socket and initiates ICE from its negotiated descriptions. / 피어의 로컬 후보 소켓을 소유하고 협상한 설명으로 ICE를 시작한다. */
public final class RtcHostTransport {
    /** Default port for the local SCTP association. / 로컬 SCTP 연결의 기본 포트. */
    private static final int SCTP_PORT = 5000;
    /** Advertised receive limit for the initial data-channel transport. / 초기 데이터 채널 전송에 알리는 수신 한도. */
    private static final int RECEIVE_LIMIT = 65536;
    /** Maximum queued send message size supported by the SCTP transport. / SCTP 전송이 지원하는 단일 송신 메시지의 최대 대기 크기. */
    private static final int SEND_LIMIT = 1024 * 1024;

    /** Local ICE candidate connection and its socket. / 로컬 ICE 후보 연결과 소켓. */
    private final IceHostConnection ice;
    /** The only local credentials owned by this transport generation. / 이 전송 세대가 소유하는 로컬 인증 정보. */
    private final IceCredentials credentials;
    /** Local SDP generator tied to the same candidate socket. / 같은 후보 소켓에 연결된 로컬 SDP 생성기. */
    private volatile RtcDataSdpWriter sdp;
    /** Configured STUN servers inherited by every restart. / 재시작할 때마다 이어받는 설정 STUN 서버. */
    private final List<StunServer> stunServers;
    /** Configured TURN alternatives inherited by every restart. / 재시작마다 이어받는 TURN 대체 서버. */
    private final List<TurnServerCredentials> turnServers;
    /** Whether to advertise and use only TURN paths. / TURN 경로만 게시하고 사용할지 여부. */
    private final boolean relayOnly;
    /** Stable DTLS identifier of this generation while SDP candidates change. / SDP 후보가 바뀌는 동안 유지하는 이 세대의 DTLS 식별자. */
    private final String tlsId;
    /** Pending server gathering owned by this generation. / 이 세대가 소유한 대기 서버 수집. */
    private FutureTask<List<IceCandidate>> gathering;
    /** Whether configured server gathering has ended. / 설정 서버의 후보 수집이 끝났는지 여부. */
    private boolean gathered;
    /** Optional DTLS protection for the candidate socket. / 후보 소켓의 선택 DTLS 보호. */
    private final RtcDtlsTransport security;
    /** Per-peer random source for negotiated SCTP identity and state cookies. / 협상한 SCTP 식별자와 쿠키를 위한 피어별 난수원. */
    private final SecureRandom random;
    /** Stable SDP origin session ID shared by this peer's generations. / 피어의 세대들이 공유하는 고정 SDP 원점 세션 ID. */
    private final long sessionId;
    /** Fingerprint used by a generation with an explicit identity. / 명시 식별자를 쓰는 세대에서 사용하는 지문. */
    private final byte[] localFingerprint;
    /** Known controlling role when the new generation restarts a previous route. / 새 세대가 이전 경로를 재시작할 때 이미 확보한 제어 역할. */
    private final Boolean retainedRole;
    /** Locally chosen RTP synchronization source. / 로컬에서 고른 RTP 동기 출처. */
    private final long mediaSource;
    /** Independent synchronization source for outgoing G.711. / 송신 G.711의 독립 동기 출처. */
    private final long audioSource;
    /** Random session-specific RTCP canonical name. / 세션별 임의 RTCP 정규 이름. */
    private final String mediaCname;
    /** VP8 stream published after successful negotiation, if any. / 협상 성공 뒤 게시한 선택 VP8 스트림. */
    private volatile RtcVp8Transport video;
    /** Audio stream published after successful negotiation, if any. / 협상 성공 뒤 게시한 선택 오디오 스트림. */
    private volatile RtcG711Transport audio;
    /** Selected media description's MID. / 선택 미디어 설명의 MID. */
    private volatile String mediaMid;
    /** Negotiated video identifier, even when it does not carry the ICE attributes. / ICE 속성을 담지 않은 경우에도 유지하는 협상 영상 식별자. */
    private volatile String videoMid;
    /** Negotiated audio identifier, even when it does not carry the ICE attributes. / ICE 속성을 담지 않은 경우에도 유지하는 협상 음성 식별자. */
    private volatile String audioMid;
    /** Negotiated remote VP8 track association if announced. / 발표된 경우의 협상 원격 VP8 트랙 연결. */
    private volatile RtcMsid remoteVideo;
    /** Negotiated remote G.711 track association if announced. / 발표된 경우의 협상 원격 G.711 트랙 연결. */
    private volatile RtcMsid remoteAudio;
    /** Single decoder worker feeding the receive track. / 수신 트랙에 공급하는 복호 작업 스레드 하나. */
    private RtcLiveVideo videoPlayback;
    /** Packetizer of the selected outgoing video source. / 선택한 비디오 송신 출처 패킷 생성기. */
    private Vp8RtpPacketizer videoPackets;
    /** Single incoming audio worker for this generation. / 현재 세대의 단일 수신 오디오 작업자. */
    private RtcLiveAudio audioPlayback;
    /** Negotiated SCTP transport, present for an authenticated data route. / 인증 데이터 경로에서 협상한 SCTP 전송. */
    private volatile RtcDataTransport data;
    /** Remote attributes identifying the ICE generation under check. / 검사 중인 ICE 세대를 식별하는 원격 속성. */
    private RtcSdpTransport remoteParameters;
    /** Initial controlling role used to order later candidate snapshots. / 후속 후보 스냅샷을 정렬할 초기 제어 역할. */
    private boolean controllingRole;

    /** Binds a local address and associates it with the fingerprint of the peer's DTLS identity. / 로컬 주소에 바인딩하고 피어 DTLS 식별자의 지문을 연결한다.
     * @param address numeric local unicast address / 숫자 로컬 유니캐스트 주소
     * @param fingerprint SHA-256 fingerprint of the local certificate / 로컬 인증서의 SHA-256 지문
     * @param random cryptographically secure random source / 암호학적으로 안전한 난수원
     * @throws IOException if the candidate socket cannot be bound / 후보 소켓에 바인딩할 수 없으면 */
    public RtcHostTransport(InetAddress address, byte[] fingerprint, SecureRandom random) throws IOException {
        this(address, fingerprint, random, null, null, Collections.<StunServer>emptyList(),
                Collections.<TurnServerCredentials>emptyList(), false);
    }

    /** Opens a peer transport with a real signing identity from the optional TLS module. / 선택 TLS 모듈의 실제 서명 식별자로 피어 전송을 연다.
     * @param address numeric local unicast address / 숫자 로컬 유니캐스트 주소
     * @param random cryptographically secure random source / 암호학적으로 안전한 난수원
     * @throws IOException when the optional module or candidate socket cannot be opened / 선택 모듈 또는 후보 소켓을 열 수 없을 때 */
    public RtcHostTransport(InetAddress address, SecureRandom random) throws IOException {
        this(address, random, Collections.<StunServer>emptyList());
    }

    /** Opens a peer transport with deferred gathering at the configured STUN servers. / 설정한 STUN 서버의 수집을 나중에 시작하는 피어 전송을 연다.
     * @param address numeric local unicast address / 숫자 로컬 유니캐스트 주소
     * @param random cryptographically secure random source / 암호학적으로 안전한 난수원
     * @param stunServers configured UDP STUN servers / 설정한 UDP STUN 서버
     * @throws IOException when the optional module or candidate socket cannot be opened / 선택 모듈 또는 후보 소켓을 열 수 없을 때 */
    public RtcHostTransport(InetAddress address, SecureRandom random, List<StunServer> stunServers) throws IOException {
        this(address, random, stunServers, Collections.<TurnServerCredentials>emptyList());
    }

    /** Opens a peer transport with deferred STUN and TURN gathering. / STUN과 TURN 수집을 나중에 시작할 피어 전송을 연다.
     * @param address numeric local unicast address / 숫자 로컬 유니캐스트 주소
     * @param random cryptographically secure random source / 암호학적으로 안전한 난수원
     * @param stunServers configured UDP STUN servers / 설정한 UDP STUN 서버
     * @param turnServers ordered UDP TURN alternatives / 순서가 있는 UDP TURN 대체 서버
     * @throws IOException when initialization fails / 초기화에 실패할 때 */
    public RtcHostTransport(InetAddress address, SecureRandom random, List<StunServer> stunServers,
            List<TurnServerCredentials> turnServers) throws IOException {
        this(address, random, stunServers, turnServers, false);
    }

    /** Opens a peer with the chosen ICE transport policy. / 선택한 ICE 전송 정책으로 피어를 연다.
     * @param address numeric local unicast address / 숫자 로컬 유니캐스트 주소
     * @param random cryptographically secure random source / 암호학적으로 안전한 난수원
     * @param stunServers configured UDP STUN servers / 설정한 UDP STUN 서버
     * @param turnServers ordered UDP TURN alternatives / 순서 있는 UDP TURN 대체 서버
     * @param relayOnly whether to use TURN routes exclusively / TURN 경로만 사용할지 여부
     * @throws IOException when initialization fails / 초기화에 실패할 때 */
    public RtcHostTransport(InetAddress address, SecureRandom random, List<StunServer> stunServers,
            List<TurnServerCredentials> turnServers, boolean relayOnly) throws IOException {
        this(address, random, stunServers, turnServers, relayOnly, null);
    }

    /** Opens a peer using a supplied application certificate or the generated default. / 앱 인증서 또는 생성한 기본 인증서로 피어를 연다.
     * @param address local unicast candidate address / 로컬 유니캐스트 후보 주소
     * @param random secure transport random source / 전송의 안전한 난수원
     * @param stunServers ICE STUN servers / ICE STUN 서버
     * @param turnServers ICE TURN servers / ICE TURN 서버
     * @param relayOnly restrict connections to TURN relays / TURN 릴레이로 연결 제한 여부
     * @param certificate application-provided identity or null / 앱에서 제공한 식별자 또는 null
     * @throws IOException if DTLS or the local socket cannot initialize / DTLS 또는 로컬 소켓을 초기화할 수 없을 때 */
    public RtcHostTransport(InetAddress address, SecureRandom random, List<StunServer> stunServers,
            List<TurnServerCredentials> turnServers, boolean relayOnly, RtcCertificateIdentity certificate) throws IOException {
        this(address, null, random, new RtcDtlsTransport(certificate), null, stunServers, turnServers, relayOnly);
    }

    /** Creates the local candidate and its matching local SDP writer. / 로컬 후보와 대응하는 로컬 SDP 작성기를 만든다.
     * @param address requested bound address / 요청한 바인딩 주소
     * @param fingerprint explicit fingerprint, used when no security context is attached / 보안 문맥을 연결하지 않을 때 쓸 명시 지문
     * @param random secure random source / 안전한 난수원
     * @param security optional DTLS context / 선택 DTLS 문맥
     * @param previous prior ICE generation, or null for a new peer / 이전 ICE 세대, 새 피어이면 null
     * @param stunServers configured UDP STUN servers / 설정한 UDP STUN 서버
     * @param turnServers ordered UDP TURN alternatives / 순서가 있는 UDP TURN 대체 서버
     * @param relayOnly whether to use TURN routes exclusively / TURN 경로만 사용할지 여부
     * @throws IOException for socket or optional module initialization failure / 소켓 또는 선택 모듈 초기화 실패 시 */
    private RtcHostTransport(InetAddress address, byte[] fingerprint, SecureRandom random, RtcDtlsTransport security,
            RtcHostTransport previous, List<StunServer> stunServers, List<TurnServerCredentials> turnServers, boolean relayOnly)
            throws IOException {
        this.security = security;
        this.random = random;
        this.relayOnly = relayOnly;
        IceHostConnection created = null;
        boolean initialized = false;
        try {
            this.stunServers = Collections.unmodifiableList(new ArrayList<StunServer>(stunServers));
            this.turnServers = Collections.unmodifiableList(new ArrayList<TurnServerCredentials>(turnServers));
            credentials = IceCredentials.generate(random);
            sessionId = previous == null ? random.nextLong() & Long.MAX_VALUE : previous.sessionId;
            retainedRole = previous == null ? null : previous.ice.getNominatedRole();
            tlsId = IceCredentials.randomText(random, 24);
            mediaSource = previous == null ? random.nextInt() & 0xffffffffL : previous.mediaSource;
            long proposedAudio = previous == null ? random.nextInt() & 0xffffffffL : previous.audioSource;
            audioSource = proposedAudio == mediaSource ? proposedAudio ^ 1L : proposedAudio;
            mediaCname = previous == null ? IceCredentials.randomText(random, 24) : previous.mediaCname;
            created = new IceHostConnection(address, credentials, relayOnly);
            ice = created;
            localFingerprint = (security == null ? fingerprint : security.fingerprint()).clone();
            sdp = writer(relayOnly ? Collections.<IceCandidate>emptyList() : Collections.singletonList(ice.getLocalCandidate()));
            if (security != null) {
                ice.attach(security);
            }
            initialized = true;
        } finally {
            if (!initialized) { // 설명 구성에 실패했을 때 앞에서 연 소켓을 남겨 두지 않는다.
                if (created != null) {
                    created.close();
                }
                if (security != null) {
                    security.close();
                }
            }
        }
    }

    /** Reports if the optional TLS dependency provides a DTLS endpoint. / 선택 TLS 의존성이 DTLS 끝점을 제공하는지 확인한다.
     * @return true when an endpoint class can be loaded / 끝점 클래스를 불러올 수 있으면 true */
    public static boolean isDtlsAvailable() {
        return RtcDtlsTransport.isAvailable();
    }

    /** Returns the writer that advertises this transport's own UDP candidate. / 이 전송의 UDP 후보를 알리는 작성기를 반환한다.
     * @return immutable local SDP writer / 불변 로컬 SDP 작성기 */
    public RtcDataSdpWriter getSdpWriter() {
        return sdp;
    }

    /** Finds a local candidate including its private discovery metadata. / 비공개 탐색 메타데이터를 포함한 로컬 후보를 찾는다.
     * @param text serialized candidate with its candidate prefix / candidate 접두부가 있는 후보 문자열
     * @return matching candidate or null / 일치하는 후보 또는 null */
    public IceCandidate findLocalCandidate(String text) {
        for (IceCandidate candidate : sdp.candidates()) { // 원문이 같은 이 세대의 후보만 사용한다.
            if (candidate.getText().equals(text)) {
                return candidate;
            }
        }
        return null;
    }

    /** Gathers a TURN candidate on the current generation before generating SDP. / SDP 생성 전에 현재 세대에서 TURN 후보를 수집한다.
     * @param server resolved TURN server / 해석한 TURN 서버
     * @param username TURN username / TURN 사용자 이름
     * @param password TURN password / TURN 비밀번호
     * @return local relay candidate / 로컬 릴레이 후보
     * @throws IOException if the TURN candidate cannot be gathered / TURN 후보를 수집할 수 없을 때 */
    IceCandidate gatherRelay(InetSocketAddress server, String username, String password) throws IOException {
        IceCandidate candidate = ice.gatherRelay(server, username, password, null);
        synchronized (this) {
            List<IceCandidate> candidates = sdp.candidates();
            candidates.add(candidate);
            sdp = writer(candidates);
        }
        return candidate;
    }

    /** Triggers background server gathering or publishes a completed snapshot without blocking. / 서버 수집을 백그라운드에 요청하거나 기다리지 않고 완료 스냅샷을 게시한다.
     * @return true when local SDP can include all available candidates / 로컬 SDP에 사용 가능한 후보가 모두 있으면 true */
    public synchronized boolean gatherCandidates() {
        if ((stunServers.isEmpty() && turnServers.isEmpty()) || gathered || ice.getState() != IceHostConnection.State.NEW) {
            return true;
        }
        if (gathering == null) {
            try {
                gathering = RtcIceCandidates.submit(ice, stunServers, turnServers);
                return false;
            } catch (RejectedExecutionException e) {
                // 작업 풀에 여유가 없으면 이미 바인딩한 호스트 후보를 사용한다.
                gathered = true;
                return true;
            }
        }
        if (!gathering.isDone()) {
            return false;
        }
        try {
            List<IceCandidate> candidates = gathering.get();
            for (IceCandidate candidate : sdp.candidates()) { // 주소 탐색 전에 받은 릴레이를 STUN 결과와 함께 유지한다.
                if ("relay".equals(candidate.getType())) {
                    candidates.add(candidate);
                }
            }
            sdp = writer(candidates);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            // 수집 작업이 실패해도 기존 호스트 후보는 유지한다.
        }
        gathering = null;
        gathered = true;
        return true;
    }

    /** Returns the state of configured server gathering for this generation. / 이 세대에서 설정한 서버의 수집 상태를 반환한다.
     * @return gathering state or null for a host-only peer / 수집 상태. 호스트 전용 피어이면 null */
    public synchronized String getCandidateGatheringState() {
        return stunServers.isEmpty() && turnServers.isEmpty() ? null : gathered ? "complete" : gathering == null ? "new" : "gathering";
    }

    /** Constructs the local SDP writer with this generation's updated candidates. / 이 세대의 갱신 후보로 로컬 SDP 작성기를 구성한다.
     * @param candidates gathered candidate snapshot / 수집한 후보 스냅샷
     * @return immutable writer sharing the generation's credentials / 세대의 인증 정보를 공유하는 불변 작성기 */
    private RtcDataSdpWriter writer(List<IceCandidate> candidates) {
        return new RtcDataSdpWriter(sessionId, credentials.getUsernameFragment(), credentials.getPassword(),
                localFingerprint, tlsId, SCTP_PORT, RECEIVE_LIMIT, candidates, true);
    }

    /** Allocates a fresh ICE generation while an existing path stays active. / 기존 경로를 활성 상태로 유지하며 새 ICE 세대를 할당한다.
     * @return independent candidate socket, credentials and DTLS context / 독립 후보 소켓·인증 정보·DTLS 문맥
     * @throws IOException if the new generation cannot be created / 새 세대를 만들 수 없을 때 */
    public RtcHostTransport newGeneration() throws IOException {
        if (ice.getState() == IceHostConnection.State.CLOSED) {
            throw new IllegalStateException("The ICE generation is closed");
        }
        return new RtcHostTransport(ice.getLocalAddress().getAddress(), localFingerprint, random,
                security == null ? null : new RtcDtlsTransport(security.certificate()), this, stunServers, turnServers, relayOnly);
    }

    /** Determines whether the selected remote route's ICE credentials are replaced. / 선택한 원격 경로의 ICE 인증 정보가 교체되는지 판단한다.
     * @param old prior finalized remote description / 앞서 확정한 원격 설명
     * @param next next remote offer / 다음 원격 제안
     * @return whether both ICE credentials identify a new generation / ICE 인증 정보 두 개가 새 세대를 나타내는지 여부 */
    public boolean requestsRestart(Description old, Description next) {
        return requestsRestart(old, next == null ? null : next.getSdp(), next != null && next.getType() == Type.OFFER);
    }

    /** Validates an incoming offer before committing it to the signaling state. / 수신 제안을 시그널링 상태로 확정하기 전에 검증한다.
     * @param old prior finalized description / 이전 확정 설명
     * @param next parsed remote SDP / 해석한 원격 SDP
     * @param offer whether the new SDP is an offer / 새 SDP가 제안인지 여부
     * @return whether the changed credentials identify a restart / 바뀐 인증 정보가 재시작을 나타내는지 여부 */
    public boolean requestsRestart(Description old, SdpDescription next, boolean offer) {
        RtcSdpTransport before = routeParameters(old);
        RtcSdpTransport after = routeParameters(next, offer);
        if (before == null || after == null || !before.mid.equals(after.mid)) {
            return false;
        }
        boolean usernameChanged = !before.usernameFragment.equals(after.usernameFragment);
        boolean passwordChanged = !before.password.equals(after.password);
        if (usernameChanged != passwordChanged) {
            throw new IllegalArgumentException("ICE restart requires both a new username fragment and password");
        }
        return usernameChanged;
    }

    /** Reads transport parameters for the media already selected by this peer. / 이 피어가 선택한 미디어의 전송 속성을 읽는다.
     * @param description input SDP description or null / 입력 SDP 설명 또는 null
     * @return corresponding route or null / 대응하는 전송 속성 또는 null */
    private RtcSdpTransport routeParameters(Description description) {
        return description == null ? null : routeParameters(description.getSdp(), description.getType() == Type.OFFER);
    }

    /** Reads the applicable media transport from an SDP that is being validated. / 검증하는 SDP에서 해당 미디어의 전송 설명을 읽는다.
     * @param session parsed SDP or null / 해석한 SDP 또는 null
     * @param offer whether the given SDP is an offer / SDP가 제안인지 여부
     * @return corresponding route or null / 대응하는 전송 속성 또는 null */
    private RtcSdpTransport routeParameters(SdpDescription session, boolean offer) {
        if (session == null) {
            return null;
        }
        String selectedMid = mediaMid;
        if (selectedMid == null) {
            RtcDataSdp dataSection = RtcDataSdp.read(session, offer);
            return dataSection == null ? null : dataSection.transport;
        }
        // 이미 협상한 RTP 섹션과 같은 식별자를 사용하는 활성 섹션의 인증 정보만 비교한다.
        for (SdpDescription.Media media : session.getMedia()) {
            if (media.getPort() > 0 && media.getAttributes("mid").contains(selectedMid)) {
                return new RtcSdpTransport(media, session.getSession(), offer);
            }
        }
        return null;
    }

    /** Creates a local VP8 offer using this candidate's real identity and address. / 이 후보의 실제 식별자와 주소로 로컬 VP8 제안을 만든다.
     * @param version session description version / 세션 설명 판번호
     * @param send whether the local peer is willing to send video / 로컬 피어의 비디오 송신 의사
     * @param receive whether the local peer is willing to receive video / 로컬 피어의 비디오 수신 의사
     * @param reducedSize whether to offer reduced-size RTCP / 축소 크기 RTCP를 제안할지 여부
     * @return SDP for a single VP8 section / VP8 섹션 하나의 SDP */
    public String createVideoOffer(long version, boolean send, boolean receive, boolean reducedSize) {
        return sdp.createVp8Offer(version, Direction.of(send, receive), mediaSource, mediaCname, reducedSize);
    }

    /** Answers a compatible VP8 offer on this candidate. / 이 후보에서 호환 VP8 제안에 응답한다.
     * @param version session description version / 세션 설명 판번호
     * @param offer parsed remote SDP / 해석한 원격 SDP
     * @param passive whether the local peer is the DTLS server / 로컬 피어가 DTLS 서버인지 여부
     * @param send whether the local peer is willing to send video / 로컬 피어의 비디오 송신 의사
     * @param receive whether the local peer is willing to receive video / 로컬 피어의 비디오 수신 의사
     * @return SDP accepting one supported video section / 지원 영상 섹션 하나를 수락하는 SDP */
    public String createVideoAnswer(long version, SdpDescription offer, boolean passive, boolean send, boolean receive) {
        return sdp.createVp8Answer(version, offer, passive, Direction.of(send, receive), mediaSource, mediaCname);
    }

    /** Reports if the offered VP8 can be sent or received locally. / 제안한 VP8을 로컬에서 송신하거나 수신할 수 있는지 알려 준다.
     * @param offer remote offer / 원격 제안
     * @param send whether local video can be sent / 로컬 비디오를 송신할 수 있는지 여부
     * @param receive whether local video can be received / 로컬 비디오를 수신할 수 있는지 여부
     * @return true when a VP8 direction is compatible / 호환되는 VP8 방향이 있으면 true */
    public static boolean offersVideo(SdpDescription offer, boolean send, boolean receive) {
        RtcVp8Sdp video = RtcVp8Sdp.read(offer, -1);
        return video != null && (send && video.direction.receive || receive && video.direction.send);
    }

    /** Reports if the remote offer has a compatible active G.711 section. / 원격 제안에 호환 활성 G.711 섹션이 있는지 알려 준다.
     * @param offer remote offer / 원격 제안
     * @return true if some audio direction can be negotiated / 오디오 방향을 하나 이상 협상할 수 있으면 true */
    public static boolean offersAudio(SdpDescription offer) {
        RtcAudioSdp candidate = RtcAudioSdp.read(offer);
        return candidate != null && (candidate.direction.send || candidate.direction.receive);
    }

    /** Creates an audio offer using this candidate's identity and port. / 이 후보의 식별자와 포트로 오디오 제안을 만든다.
     * @param version SDP session version / SDP 세션 판번호
     * @param send whether the local peer intends to send audio / 로컬 피어의 오디오 송신 의사
     * @param receive whether the local peer intends to receive audio / 로컬 피어의 오디오 수신 의사
     * @return SDP with a single audio media section / 오디오 미디어 섹션 하나의 SDP */
    public String createAudioOffer(long version, boolean send, boolean receive) {
        return sdp.createAudioOffer(version, Direction.of(send, receive), audioSource, mediaCname);
    }

    /** Answers a compatible offer with the local audio directions. / 로컬 오디오 방향으로 호환 제안에 응답한다.
     * @param version SDP session version / SDP 세션 판번호
     * @param offer parsed remote offer / 해석한 원격 제안
     * @param passive whether to select the DTLS server role / DTLS 서버 역할 선택 여부
     * @param send whether candidate audio may be sent / 후보 오디오 송신 가능 여부
     * @param receive whether candidate audio may be received / 후보 오디오 수신 가능 여부
     * @return SDP preserving the offer's section order / 제안 섹션 순서를 유지하는 SDP */
    public String createAudioAnswer(long version, SdpDescription offer, boolean passive, boolean send, boolean receive) {
        return sdp.createAudioAnswer(version, offer, passive, Direction.of(send, receive), audioSource, mediaCname);
    }

    /** Offers incoming G.711 and VP8 on a single route with independently enabled senders. / 한 경로에서 G.711·VP8을 수신하도록 제안하고 각 송신기를 독립 활성화한다.
     * @param version SDP version / SDP 판번호
     * @param sendAudio whether to send local audio / 로컬 오디오 송신 여부
     * @param sendVideo whether to send local video / 로컬 비디오 송신 여부
     * @return proposed bundled SDP / 제안하는 번들 SDP */
    public String createMediaOffer(long version, boolean sendAudio, boolean sendVideo) {
        return createMediaOffer(version, sendAudio, true, sendVideo, true);
    }

    /** Creates a bundled offer with independent media directions. / 미디어별 독립 방향을 가진 번들 제안을 만든다. */
    public String createMediaOffer(long version, boolean sendAudio, boolean receiveAudio, boolean sendVideo, boolean receiveVideo) {
        return sdp.createMediaOffer(version, Direction.of(sendAudio, receiveAudio), Direction.of(sendVideo, receiveVideo),
                audioSource, mediaSource, mediaCname);
    }

    /** Answers a supported audio/video offer on its common tagged path. / 지원 오디오·비디오 제안에 공통 태그 경로로 응답한다.
     * @param version SDP version / SDP 판번호
     * @param offer parsed remote offer / 해석 원격 제안
     * @param passive whether DTLS uses the server role / DTLS 서버 역할 여부
     * @param sendAudio whether to send local audio / 로컬 오디오 송신 여부
     * @param sendVideo whether to send local video / 로컬 비디오 송신 여부
     * @return accepted bundled SDP or null for incompatible sections / 수락한 번들 SDP. 호환 섹션이 없으면 null */
    public String createMediaAnswer(long version, SdpDescription offer, boolean passive, boolean sendAudio, boolean sendVideo) {
        return createMediaAnswer(version, offer, passive, sendAudio, true, sendVideo, true);
    }

    /** Answers bundled audio and video according to their separate local directions. / 번들 오디오와 비디오의 독립 로컬 방향대로 응답한다. */
    public String createMediaAnswer(long version, SdpDescription offer, boolean passive, boolean sendAudio, boolean receiveAudio,
            boolean sendVideo, boolean receiveVideo) {
        return sdp.createMediaAnswer(version, offer, passive, Direction.of(sendAudio, receiveAudio), Direction.of(sendVideo, receiveVideo),
                audioSource, mediaSource, mediaCname);
    }

    /** Starts an initial host check when complementary final descriptions supply a compatible candidate. / 서로 대응하는 최종 설명의 호환 후보로 초기 호스트 검사를 시작한다.
     * @param local finalized local description / 확정 로컬 설명
     * @param remote finalized remote description / 확정 원격 설명
     * @return true if a connectivity check started / 연결 검사를 시작했으면 true */
    public synchronized boolean connect(Description local, Description remote) {
        if (ice.getState() != IceHostConnection.State.NEW || local == null || remote == null) {
            return false;
        }
        boolean localOffer = local.getType() == Type.OFFER && remote.getType() == Type.ANSWER;
        boolean remoteOffer = remote.getType() == Type.OFFER && local.getType() == Type.ANSWER;
        if (!localOffer && !remoteOffer) {
            throw new IllegalArgumentException("ICE needs a final offer and answer");
        }
        SdpDescription offer = (localOffer ? local : remote).getSdp();
        SdpDescription answer = (localOffer ? remote : local).getSdp();
        RtcVp8Sdp accepted = RtcVp8Sdp.accepted(offer, answer);
        RtcAudioSdp acceptedAudio = RtcAudioSdp.accepted(offer, answer);
        boolean controlling = !remote.getSdp().getSession().getAttributes("ice-lite").isEmpty()
                || (retainedRole == null ? localOffer : retainedRole.booleanValue());
        if (accepted != null || acceptedAudio != null) {
            if (security == null) {
                return false;
            }
            int tag = RtcBundleSdp.acceptedTag(offer, answer, acceptedAudio, accepted);
            int section = tag >= 0 ? tag : accepted != null ? accepted.index : acceptedAudio.index;
            RtcSdpTransport left = RtcBundleSdp.transport(local.getSdp(), section, localOffer);
            RtcSdpTransport right = RtcBundleSdp.transport(remote.getSdp(), section, remoteOffer);
            RtcVp8Transport selectedVideo = accepted == null ? null : prepareVideo(offer, accepted, localOffer, tag >= 0);
            RtcG711Transport selectedAudio = acceptedAudio == null ? null : prepareAudio(offer, acceptedAudio, localOffer);
            RtcMsid videoAssociation = accepted == null ? null : RtcMsid.read(remote.getSdp(), accepted.index);
            RtcMsid audioAssociation = acceptedAudio == null ? null : RtcMsid.read(remote.getSdp(), acceptedAudio.index);
            RtcRtpTransport media = tag >= 0 ? new RtcBundledMedia(selectedAudio, selectedVideo)
                    : selectedVideo != null ? selectedVideo : selectedAudio;
            if (!begin(left, right, localOffer, controlling, media)) {
                return false;
            }
            if (ice.getState() == IceHostConnection.State.FAILED) { // 검증할 후보 경로가 없으면 미디어를 게시하지 않는다.
                return true;
            }
            videoMid = accepted == null ? null : accepted.mid;
            audioMid = acceptedAudio == null ? null : acceptedAudio.mid;
            remoteVideo = videoAssociation;
            remoteAudio = audioAssociation;
            video = selectedVideo;
            audio = selectedAudio;
            return true;
        }
        RtcDataSdp localData = RtcDataSdp.read(local.getSdp(), localOffer);
        RtcDataSdp remoteData = RtcDataSdp.read(remote.getSdp(), remoteOffer);
        if (localData == null || remoteData == null || !begin(localData.transport, remoteData.transport, localOffer, controlling, null)) {
            return false;
        }
        if (security != null && ice.getState() != IceHostConnection.State.FAILED) { // 인증 경로가 있는 데이터 섹션에만 SCTP 연관을 준비한다.
            boolean client = usesActiveDtls(localData.transport, remoteData.transport, localOffer);
            data = new RtcDataTransport(this, client, localData.getSctpPort(), remoteData.getSctpPort(),
                    messageLimit(localData.getMaxMessageSize(), RECEIVE_LIMIT), messageLimit(remoteData.getMaxMessageSize(), SEND_LIMIT), random);
        }
        return true;
    }

    /** Prepares per-source VP8 sender and receiver state. / VP8 출처별 송수신 상태를 준비한다.
     * @param offer original SDP offer / 원래 SDP 제안
     * @param accepted VP8 answer section / VP8 응답 섹션
     * @param localOffer whether this peer made the offer / 이 피어가 제안했는지 여부
     * @param bundled whether this section shares the ICE and DTLS route / 섹션이 ICE·DTLS 경로를 공유하는지 여부
     * @return negotiated video transport / 협상 비디오 전송 */
    private RtcVp8Transport prepareVideo(SdpDescription offer, RtcVp8Sdp accepted, boolean localOffer, boolean bundled) {
        RtcVp8Sdp offered = RtcVp8Sdp.offered(offer, accepted);
        RtcVp8Sdp left = localOffer ? offered : accepted;
        RtcVp8Sdp right = localOffer ? accepted : offered;
        if (left.source >= 0 && left.source != mediaSource) {
            throw new IllegalArgumentException("Negotiated video does not use the local RTP source");
        }
        return new RtcVp8Transport(mediaSource, right.source, left.payloadType, accepted.reducedSize, accepted.pictureLoss,
                left.direction.send && right.direction.receive, left.direction.receive && right.direction.send, mediaCname, bundled);
    }

    /** Prepares per-source G.711 sender and receiver state. / G.711 출처별 송수신 상태를 준비한다.
     * @param offer original SDP offer / 원래 SDP 제안
     * @param accepted audio answer section / 오디오 응답 섹션
     * @param localOffer whether this peer made the offer / 이 피어가 제안했는지 여부
     * @return negotiated audio transport / 협상 오디오 전송 */
    private RtcG711Transport prepareAudio(SdpDescription offer, RtcAudioSdp accepted, boolean localOffer) {
        RtcAudioSdp offered = RtcAudioSdp.offered(offer, accepted);
        RtcAudioSdp left = localOffer ? offered : accepted;
        RtcAudioSdp right = localOffer ? accepted : offered;
        if (left.source >= 0 && left.source != audioSource) {
            throw new IllegalArgumentException("Negotiated audio does not use the local RTP source");
        }
        return new RtcG711Transport(audioSource, right.source, accepted.payloadType, accepted.encoding,
                left.direction.send && right.direction.receive, left.direction.receive && right.direction.send,
                random.nextInt(65536), random.nextInt() & 0xffffffffL);
    }

    /** Applies the transport shared by the selected media or data section. / 선택한 미디어 또는 데이터 섹션의 전송을 적용한다.
     * @param local local transport attributes / 로컬 전송 속성
     * @param remote remote transport attributes / 원격 전송 속성
     * @param localOffer whether this peer offered the section / 이 피어가 섹션을 제안했는지 여부
     * @param controlling whether this peer nominates the candidate pair / 이 피어가 후보 쌍을 지명할지 여부
     * @param media negotiated RTP path or null / 협상한 RTP 경로 또는 null
     * @return true when a check started / 검사를 시작했으면 true */
    private boolean begin(RtcSdpTransport local, RtcSdpTransport remote, boolean localOffer, boolean controlling, RtcRtpTransport media) {
        if (!credentials.getUsernameFragment().equals(local.usernameFragment)
                || !credentials.getPassword().equals(local.password) || !local.mid.equals(remote.mid)) {
            throw new IllegalArgumentException("Negotiated SDP does not belong to this ICE transport");
        }
        IceCandidate first = ice.getCheckCandidate();
        if (first == null) { // 릴레이 할당 실패를 확정하고 직접 후보로 바꾸지 않는다.
            ice.fail();
            return true;
        }
        IceHostChecklist checklist = new IceHostChecklist(first, remote.candidates, controlling);
        List<IceCandidate> candidates = checklist.getCandidates();
        if (candidates.isEmpty() && !checklist.hasPrivateHost() && !remote.awaitingCandidates) {
            return false;
        }
        IceCredentials peer = new IceCredentials(remote.usernameFragment, remote.password);
        if (security != null) {
            boolean active = usesActiveDtls(local, remote, localOffer);
            security.prepare(active, remote.getFingerprints(), media != null);
        }
        if (media != null) {
            ice.attachMedia(media);
            mediaMid = local.mid;
        }
        ice.start(peer, checklist, controlling, remote.awaitingCandidates);
        remoteParameters = remote;
        controllingRole = controlling;
        return true;
    }

    /** Applies a finalized remote candidate snapshot to the same running ICE generation. / 확정한 원격 후보 스냅샷을 동일한 실행 ICE 세대에 적용한다.
     * @param remote updated finalized remote description / 갱신한 확정 원격 설명 */
    public synchronized void updateRemoteCandidates(Description remote) {
        IceHostConnection.State state = ice.getState();
        if (remoteParameters == null || remote == null || state != IceHostConnection.State.CHECKING
                && state != IceHostConnection.State.CONNECTED) {
            return;
        }
        IceCandidate local = ice.getCheckCandidate();
        if (local == null) {
            return;
        }
        SdpDescription sdp = remote.getSdp();
        for (SdpDescription.Media section : sdp.getMedia()) { // 실제 검사에 연결된 미디어만 갱신한다.
            if (section.getPort() != 0 && section.getAttributes("mid").contains(remoteParameters.mid)) {
                RtcSdpTransport revised = new RtcSdpTransport(section, sdp.getSession(), remote.getType() == Type.OFFER);
                if (remoteParameters.usernameFragment.equals(revised.usernameFragment)
                        && remoteParameters.password.equals(revised.password)) {
                    if (state == IceHostConnection.State.CHECKING) {
                        ice.updateRemoteChecklist(new IceHostChecklist(local, revised.candidates, controllingRole), revised.awaitingCandidates);
                    }
                    remoteParameters = revised;
                }
                return;
            }
        }
    }

    /** Identifies the active DTLS endpoint from finalized SDP. / 확정 SDP에서 능동 DTLS 끝점을 식별한다.
     * @param local local transport description / 로컬 전송 설명
     * @param remote remote transport description / 원격 전송 설명
     * @param localOffer whether local description is the offer / 로컬 설명이 제안인지 여부
     * @return true if the local peer is the DTLS client / 로컬 피어가 DTLS 클라이언트이면 true */
    private static boolean usesActiveDtls(RtcSdpTransport local, RtcSdpTransport remote, boolean localOffer) {
        return localOffer ? "passive".equals(remote.setup) : "active".equals(local.setup);
    }

    /** Applies the implementation bound to the negotiated maximum. / 협상한 최댓값에 구현 한도를 적용한다.
     * @param advertised SDP maximum or zero for unlimited / SDP 한도 또는 무제한을 나타내는 0
     * @param capacity implementation capacity in bytes / 바이트 단위 구현 한도
     * @return bounded positive message size / 구현 한도 이내의 양의 메시지 크기 */
    private static int messageLimit(BigInteger advertised, int capacity) {
        return advertised.signum() == 0 ? capacity : advertised.min(BigInteger.valueOf(capacity)).intValue();
    }

    /** Returns the SCTP transport for the negotiated data section. / 협상한 데이터 섹션의 SCTP 전송을 반환한다.
     * @return SCTP transport, or null before data selection / SCTP 전송, 데이터 선택 전이면 null */
    public RtcDataTransport getDataTransport() {
        return data;
    }

    /** Gets the underlying ICE state. / 내부 ICE의 상태를 반환한다.
     * @return current ICE host check state / 현재 ICE 호스트 검사 상태 */
    public IceHostConnection.State getIceState() {
        return ice.getState();
    }

    /** Returns the candidates gathered by this local generation. / 이 로컬 세대에서 수집한 후보를 반환한다.
     * @return independent snapshot of immutable candidates / 불변 후보의 독립 스냅샷 */
    public List<IceCandidate> getLocalCandidates() {
        return sdp.candidates();
    }

    /** Returns the remote candidates signaled for the selected route. / 선택 경로에 대해 시그널링된 원격 후보를 반환한다.
     * @return independent snapshot of remote candidates / 원격 후보의 독립 스냅샷 */
    public synchronized List<IceCandidate> getRemoteCandidates() {
        return remoteParameters == null ? Collections.<IceCandidate>emptyList()
                : new ArrayList<IceCandidate>(remoteParameters.candidates);
    }

    /** Returns the nominated local and remote candidates. / 지명한 로컬 및 원격 후보를 반환한다.
     * @return independent two-element array or null without a selected pair / 독립적인 두 요소 배열. 선택 쌍이 없으면 null */
    public IceCandidate[] getSelectedCandidates() {
        return ice.getSelectedCandidates();
    }

    /** Returns the local ICE credentials of this transport generation. / 이 전송 세대의 로컬 ICE 인증 정보를 반환한다. */
    public IceCredentials getLocalIceCredentials() {
        return credentials;
    }

    /** Returns the remote credentials once an ICE section is selected. / ICE 섹션 선택 후 원격 인증 정보를 반환한다. */
    public synchronized IceCredentials getRemoteIceCredentials() {
        return remoteParameters == null ? null : new IceCredentials(remoteParameters.usernameFragment, remoteParameters.password);
    }

    /** Reports whether the applied remote ICE description has finished trickling candidates. / 적용한 원격 ICE 설명에서 후보 전달을 마쳤는지 반환한다. */
    public synchronized boolean isRemoteGatheringComplete() {
        return remoteParameters != null && !remoteParameters.awaitingCandidates;
    }

    /** Returns the initial or negotiated controlling role. / 초기 또는 협상한 제어 역할을 반환한다.
     * @return controlling flag or null before the checks are configured / 제어 역할 여부. 검사 설정 전이면 null */
    public synchronized Boolean isIceControlling() {
        Boolean role = ice.getNominatedRole();
        return role != null || remoteParameters == null ? role : Boolean.valueOf(controllingRole);
    }

    /** Gets the local endpoint of the advertised candidate. / 알린 후보의 로컬 끝점을 반환한다.
     * @return local socket address / 로컬 소켓 주소 */
    public InetSocketAddress getLocalAddress() {
        return ice.getLocalAddress();
    }

    /** Gets the authenticated remote endpoint after nomination. / 지명 뒤 인증된 원격 끝점을 반환한다.
     * @return selected remote address or null / 선택한 원격 주소 또는 null */
    public InetSocketAddress getSelectedAddress() {
        return ice.getSelectedAddress();
    }

    /** Tests whether the selected local route is the TURN allocation. / 선택된 로컬 경로가 TURN 할당인지 확인한다.
     * @return true when packets leave through the local relay / 패킷이 로컬 릴레이에서 나가면 true */
    boolean isUsingRelay() {
        return ice.isUsingRelay();
    }

    /** Returns the security association state independently of ICE checks. / ICE 검사와는 별도로 보안 연결 상태를 반환한다.
     * @return DTLS state or null when no security module is attached / DTLS 상태. 보안 모듈을 연결하지 않았으면 null */
    public String getDtlsState() {
        return ice.dtlsState();
    }

    /** Copies the peer certificates available after the DTLS handshake. / DTLS 핸드셰이크를 마친 뒤 제공되는 피어 인증서를 복사한다. */
    public byte[][] getRemoteCertificates() {
        return security == null || !"connected".equals(getDtlsState()) ? new byte[0][] : security.remoteCertificates();
    }

    /** Sends one application packet through the authenticated selected path. / 인증된 선택 경로로 응용 패킷 하나를 보낸다.
     * @param plaintext upper-layer packet / 상위 계층 패킷
     * @throws IOException on encryption or socket failure / 암호화 또는 소켓 실패 시 */
    public void sendApplication(byte[] plaintext) throws IOException {
        if (security == null) {
            throw new IllegalStateException("This ICE transport has no DTLS context");
        }
        ice.sendApplication(plaintext);
    }

    /** Returns newly authenticated application payloads from the peer. / 피어에서 새로 인증한 응용 페이로드를 반환한다.
     * @return batches of complete plaintext payloads / 완전한 평문 페이로드 묶음
     * @throws IOException on provider communication failure / 공급자 연결에 실패했을 때 */
    public byte[][] drainApplication() throws IOException {
        return security == null ? new byte[0][] : security.drain();
    }

    /** Returns locally directed media keys after DTLS authenticates the selected path. / DTLS가 선택 경로를 인증한 뒤 로컬 방향별 미디어 키를 반환한다.
     * @return independent keys, or null before authentication or on data-only routes / 독립 키. 인증 전이나 데이터 전용 경로에서는 null
     * @throws IOException if key export fails / 키 내보내기에 실패할 때 */
    RtcDtlsTransport.SrtpKeys mediaKeys() throws IOException {
        return security == null ? null : security.mediaKeys();
    }

    /** Protects and sends one VP8 RTP packet. / VP8 RTP 패킷 하나를 보호해 송신한다.
     * @param packet full encoded RTP packet / 완전히 인코딩한 RTP 패킷
     * @throws IOException if the selected media connection is unavailable or cannot send / 선택 미디어 연결을 사용할 수 없거나 보낼 수 없을 때 */
    void sendVideo(byte[] packet) throws IOException {
        ice.sendMedia(packet);
    }

    /** Splits and sends one captured VP8 picture on the negotiated path. / 협상한 경로에서 캡처 VP8 화면 하나를 나누어 보낸다.
     * @param frame complete encoded picture / 완성한 압축 화면
     * @param capturedAt monotonic capture time in nanoseconds / 나노초 단위 단조 캡처 시각
     * @throws IOException if the authenticated route cannot send video / 인증 경로가 비디오를 송신할 수 없으면 */
    public synchronized void sendVideoFrame(byte[] frame, long capturedAt) throws IOException {
        if (video == null || !video.canSend() || !"connected".equals(getDtlsState())) {
            throw new IOException("No authenticated VP8 sending path");
        }
        if (videoPackets == null) {
            videoPackets = new Vp8RtpPacketizer(video.getPayloadType(), mediaSource, random.nextInt(65536),
                    random.nextInt() & 0xffffffffL, random.nextInt(32768));
        }
        for (byte[] packet : videoPackets.packetize(frame, capturedAt)) { // 같은 프레임의 조각을 순서대로 보호해 보낸다.
            ice.sendMedia(packet);
        }
    }

    /** Reports whether outgoing video was negotiated. / 비디오 송신을 협상했는지 알려 준다.
     * @return true for an open sending route / 열린 송신 경로이면 true */
    public boolean canSendVideo() {
        RtcVp8Transport current = video;
        return current != null && current.canSend();
    }

    /** Sends negotiated G.711 audio at the current RTP clock position. / 현재 RTP 시계 위치에서 협상한 G.711 오디오를 보낸다.
     * @param pcm signed mono PCM at 8000 Hz / 8000 Hz 부호 있는 모노 PCM
     * @throws IOException if the authenticated route cannot send audio / 인증 경로가 오디오를 송신할 수 없으면 */
    public synchronized void sendAudio(short[] pcm) throws IOException {
        if (audio == null || !audio.canSend() || !"connected".equals(getDtlsState())) {
            throw new IOException("No authenticated audio sending path");
        }
        ice.sendMedia(audio.packet(pcm));
    }

    /** Drains bounded received PCM blocks from the selected audio stream. / 선택 오디오 스트림에서 한정된 수신 PCM 블록을 꺼낸다.
     * @return blocks in RTP timestamp order / RTP 타임스탬프 순서의 블록 */
    public RtcAudioBlock[] drainAudio() {
        RtcG711Transport current = audio;
        return current == null ? new RtcAudioBlock[0] : current.drain();
    }

    /** Reports whether remote audio was negotiated. / 원격 오디오를 협상했는지 알려 준다.
     * @return true for an open receiving route / 열린 수신 경로이면 true */
    public boolean canReceiveAudio() {
        RtcG711Transport current = audio;
        return current != null && current.canReceive();
    }

    /** Reports whether outgoing audio was negotiated. / 오디오 송신을 협상했는지 반환한다.
     * @return true for a live sending route / 실시간 송신 경로이면 true */
    public boolean canSendAudio() {
        RtcG711Transport current = audio;
        return current != null && current.canSend();
    }

    /** Identifies the negotiated audio section. / 협상 오디오 섹션의 식별자를 반환한다.
     * @return audio MID or null before selection / 오디오 MID, 선택 전에는 null */
    public String getAudioMid() {
        return audioMid;
    }

    /** Attaches the negotiated incoming audio stream to the document. / 협상한 수신 오디오 스트림을 문서에 연결한다.
     * @param changed optional notification of stream readiness or end / 스트림 준비 또는 종료의 선택 통지
     * @return shared playback source / 공용 재생 출처 */
    public synchronized RtcLiveAudio openAudioPlayback(Runnable changed) {
        if (!canReceiveAudio()) {
            throw new IllegalStateException("No negotiated audio receive stream");
        }
        if (audioPlayback == null || audioPlayback.isEnded()) {
            audioPlayback = new RtcLiveAudio(this, changed);
        }
        return audioPlayback;
    }

    /** Drains encoded pictures for the optional video provider. / 선택 비디오 공급자에 전달할 압축 화면을 가져온다.
     * @return completed pictures in media order / 미디어 순서의 완성 화면 */
    Vp8RtpAssembler.Frame[] drainVideo() {
        return video == null ? new Vp8RtpAssembler.Frame[0] : video.drainFrames();
    }

    /** Reports whether an incoming stream is available for attaching a track. / 트랙을 연결할 수 있는 수신 스트림이 있는지 알려 준다.
     * @return true if an open receive stream was negotiated / 열린 수신 스트림을 협상했으면 true */
    public boolean canReceiveVideo() {
        RtcVp8Transport current = video;
        return current != null && current.canReceive();
    }

    /** Identifies the negotiated video section. / 협상한 영상 섹션을 식별한다.
     * @return video MID or null before selection / 영상 MID. 선택 전에는 null */
    public String getVideoMid() {
        return videoMid;
    }

    /** Returns the incoming section's explicit stream association, if signaled. / 시그널링한 수신 섹션의 명시적 스트림 연결을 반환한다.
     * @param audio whether to query the audio section / 오디오 섹션을 조회할지 여부
     * @return negotiated identity or null / 협상 식별 정보 또는 null */
    public RtcMsid getRemoteMsid(boolean audio) {
        return audio ? remoteAudio : remoteVideo;
    }

    /** Attaches the optional live decoder to this peer's negotiated incoming stream. / 이 피어가 협상한 수신 스트림에 선택 실시간 복호기를 연결한다.
     * @param provider browser's enabled video module / 브라우저에서 켠 비디오 모듈
     * @param changed optional notification that the picture or lifetime changed / 선택 화면 또는 수명 변경 통지
     * @return attached decoder and its presentation state / 연결한 복호기와 표시 상태 */
    public synchronized RtcLiveVideo openVideoPlayback(LiveVideoProvider provider, Runnable changed) {
        if (provider == null || video == null || !video.canReceive()) {
            throw new IllegalStateException("No negotiated VP8 receive stream and live provider");
        }
        if (videoPlayback == null || videoPlayback.isEnded()) {
            videoPlayback = new RtcLiveVideo(video, provider, changed);
        }
        return videoPlayback;
    }

    /** Consumes an authenticated request that the local encoder should send a key picture. / 로컬 인코더가 키 화면을 보내 달라는 인증 요청을 소비한다.
     * @return true if a request was waiting / 대기하던 요청이 있으면 true */
    boolean consumePictureLoss() {
        return video != null && video.consumePictureLoss();
    }

    /** Releases the peer generation's socket. / 피어 세대의 소켓을 해제한다. */
    public void close() {
        RtcLiveVideo playback;
        RtcLiveAudio audioOutput;
        RtcDataTransport dataTransport;
        synchronized (this) {
            if (gathering != null) {
                RtcIceCandidates.cancel(gathering);
                gathering = null;
            }
            ice.close();
            playback = videoPlayback;
            audioOutput = audioPlayback;
            dataTransport = data;
        }
        if (dataTransport != null) {
            dataTransport.transportClosed();
        }
        if (playback != null) {
            playback.close();
        }
        if (audioOutput != null) {
            audioOutput.close();
        }
    }
}
