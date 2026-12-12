package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.Collections;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Description;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.Vp8RtpAssembler;

/** Owns one peer's local candidate socket and initiates ICE from its negotiated descriptions. / 피어의 로컬 후보 소켓을 소유하고 협상한 설명으로 ICE를 시작한다. */
public final class RtcHostTransport {
    /** Default port for the local SCTP association. / 로컬 SCTP 연결의 기본 포트. */
    private static final int SCTP_PORT = 5000;
    /** Advertised receive limit for the initial data-channel transport. / 초기 데이터 채널 전송에 알리는 수신 한도. */
    private static final int RECEIVE_LIMIT = 65536;

    /** Local ICE candidate connection and its socket. / 로컬 ICE 후보 연결과 소켓. */
    private final IceHostConnection ice;
    /** The only local credentials owned by this transport generation. / 이 전송 세대가 소유하는 로컬 인증 정보. */
    private final IceCredentials credentials;
    /** Local SDP generator tied to the same candidate socket. / 같은 후보 소켓에 연결된 로컬 SDP 생성기. */
    private final RtcDataSdpWriter sdp;
    /** Optional DTLS protection for the candidate socket. / 후보 소켓의 선택 DTLS 보호. */
    private final RtcDtlsTransport security;
    /** Optional selected VP8 stream on this candidate pair. / 이 후보 쌍에서 선택한 VP8 스트림. */
    private final RtcVp8Transport video;

    /** Binds a local address and associates it with the fingerprint of the peer's DTLS identity. / 로컬 주소에 바인딩하고 피어 DTLS 식별자의 지문을 연결한다.
     * @param address numeric local unicast address / 숫자 로컬 유니캐스트 주소
     * @param fingerprint SHA-256 fingerprint of the local certificate / 로컬 인증서의 SHA-256 지문
     * @param random cryptographically secure random source / 암호학적으로 안전한 난수원
     * @throws IOException if the candidate socket cannot be bound / 후보 소켓에 바인딩할 수 없으면 */
    public RtcHostTransport(InetAddress address, byte[] fingerprint, SecureRandom random) throws IOException {
        this(address, fingerprint, random, null, null);
    }

    /** Opens a peer transport with a real signing identity from the optional TLS module. / 선택 TLS 모듈의 실제 서명 식별자로 피어 전송을 연다.
     * @param address numeric local unicast address / 숫자 로컬 유니캐스트 주소
     * @param random cryptographically secure random source / 암호학적으로 안전한 난수원
     * @throws IOException when the optional module or candidate socket cannot be opened / 선택 모듈 또는 후보 소켓을 열 수 없을 때 */
    public RtcHostTransport(InetAddress address, SecureRandom random) throws IOException {
        this(address, random, null);
    }

    /** Opens a peer transport with protection for the selected media configuration. / 선택한 미디어 구성의 보호를 갖춘 피어 전송을 연다.
     * @param address numeric local unicast address / 숫자 로컬 유니캐스트 주소
     * @param random cryptographically secure random source / 암호학적으로 안전한 난수원
     * @param video optionally selected VP8 stream / 미디어를 사용할 때 선택한 VP8 스트림
     * @throws IOException when the selected module or socket cannot be opened / 선택 모듈 또는 소켓을 열 수 없을 때 */
    RtcHostTransport(InetAddress address, SecureRandom random, RtcVp8Transport video) throws IOException {
        this(address, null, random, new RtcDtlsTransport(), video);
    }

    /** Creates the local candidate and its matching local SDP writer. / 로컬 후보와 대응하는 로컬 SDP 작성기를 만든다.
     * @param address requested bound address / 요청한 바인딩 주소
     * @param fingerprint explicit fingerprint, used when no security context is attached / 보안 문맥을 연결하지 않을 때 쓸 명시 지문
     * @param random secure random source / 안전한 난수원
     * @param security optional DTLS context / 선택 DTLS 문맥
     * @param video optional selected video transport / 선택한 경우의 비디오 전송
     * @throws IOException for socket or optional module initialization failure / 소켓 또는 선택 모듈 초기화 실패 시 */
    private RtcHostTransport(InetAddress address, byte[] fingerprint, SecureRandom random, RtcDtlsTransport security,
            RtcVp8Transport video) throws IOException {
        this.security = security;
        this.video = video;
        IceHostConnection created = null;
        boolean initialized = false;
        try {
            credentials = IceCredentials.generate(random);
            long sessionId = random.nextLong() & Long.MAX_VALUE;
            String tlsId = IceCredentials.randomText(random, 24);
            created = new IceHostConnection(address, credentials);
            ice = created;
            byte[] actual = security == null ? fingerprint : security.fingerprint();
            sdp = new RtcDataSdpWriter(sessionId, credentials.getUsernameFragment(), credentials.getPassword(),
                    actual, tlsId, SCTP_PORT, RECEIVE_LIMIT, Collections.singletonList(ice.getLocalCandidate()), true);
            if (security != null) {
                ice.attach(security, video);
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
        RtcDataSdp localData = RtcDataSdp.read(local.getSdp(), localOffer);
        RtcDataSdp remoteData = RtcDataSdp.read(remote.getSdp(), remoteOffer);
        if (localData == null || remoteData == null) { // 응답으로 거부한 데이터 연결에는 UDP 검사를 보내지 않는다.
            return false;
        }
        if (!credentials.getUsernameFragment().equals(localData.getUsernameFragment())
                || !credentials.getPassword().equals(localData.getPassword()) || !localData.getMid().equals(remoteData.getMid())) {
            throw new IllegalArgumentException("Negotiated SDP does not belong to this ICE transport");
        }
        IceCandidate best = null;
        int addressSize = ice.getLocalAddress().getAddress().getAddress().length;
        for (IceCandidate candidate : remoteData.getCandidates()) { // 현 단계의 단일 호스트 검사와 맞는 후보를 SDP 우선순위로 고른다.
            InetSocketAddress endpoint = candidate.getEndpoint();
            if ("udp".equals(candidate.getTransport()) && "host".equals(candidate.getType()) && candidate.getComponent() == 1 && endpoint != null
                    && !endpoint.getAddress().isAnyLocalAddress() && !endpoint.getAddress().isMulticastAddress()
                    && endpoint.getAddress().getAddress().length == addressSize && (best == null || candidate.getPriority() > best.getPriority())) {
                best = candidate;
            }
        }
        if (best == null) {
            return false;
        }
        IceCredentials peer = new IceCredentials(remoteData.getUsernameFragment(), remoteData.getPassword());
        if (security != null) {
            boolean active = localOffer ? "passive".equals(remoteData.getSetup()) : "active".equals(localData.getSetup());
            security.prepare(active, remoteData.getFingerprints(), video != null);
        }
        ice.start(peer, best.getEndpoint(), localOffer || !remote.getSdp().getSession().getAttributes("ice-lite").isEmpty());
        return true;
    }

    /** Gets the underlying ICE state. / 내부 ICE의 상태를 반환한다.
     * @return current ICE host check state / 현재 ICE 호스트 검사 상태 */
    public IceHostConnection.State getIceState() {
        return ice.getState();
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

    /** Returns the security association state independently of ICE checks. / ICE 검사와는 별도로 보안 연결 상태를 반환한다.
     * @return DTLS state or null when no security module is attached / DTLS 상태. 보안 모듈을 연결하지 않았으면 null */
    public String getDtlsState() {
        return ice.dtlsState();
    }

    /** Sends one application packet through the authenticated selected path. / 인증된 선택 경로로 응용 패킷 하나를 보낸다.
     * @param plaintext upper-layer packet / 상위 계층 패킷
     * @throws IOException on encryption or socket failure / 암호화 또는 소켓 실패 시 */
    public void sendApplication(byte[] plaintext) throws IOException {
        if (security == null) {
            throw new IllegalStateException("This ICE transport has no DTLS context");
        }
        ice.sendProtected(security.send(plaintext));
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
        ice.sendVideo(packet);
    }

    /** Drains encoded pictures for the optional video provider. / 선택 비디오 공급자에 전달할 압축 화면을 가져온다.
     * @return completed pictures in media order / 미디어 순서의 완성 화면 */
    Vp8RtpAssembler.Frame[] drainVideo() {
        return video == null ? new Vp8RtpAssembler.Frame[0] : video.drainFrames();
    }

    /** Consumes an authenticated request that the local encoder should send a key picture. / 로컬 인코더가 키 화면을 보내 달라는 인증 요청을 소비한다.
     * @return true if a request was waiting / 대기하던 요청이 있으면 true */
    boolean consumePictureLoss() {
        return video != null && video.consumePictureLoss();
    }

    /** Releases the peer generation's socket. / 피어 세대의 소켓을 해제한다. */
    public synchronized void close() {
        ice.close();
    }
}
