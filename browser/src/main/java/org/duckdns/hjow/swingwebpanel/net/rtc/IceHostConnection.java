package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnRoute;

/** Checks and nominates a single UDP host pair for an ICE component. / ICE 컴포넌트의 UDP 호스트 쌍 하나를 검사하고 지명한다. */
public final class IceHostConnection {
    /** State of the locally owned candidate connection. / 로컬에서 소유하는 후보 연결의 상태. */
    public enum State {
        /** Bound with no remote signaling yet. / 원격 시그널링이 도착하기 전 연결할 주소를 확보함. */
        NEW,
        /** Exchanging checks or waiting for nomination. / 검사를 교환하거나 지명을 대기함. */
        CHECKING,
        /** The authenticated host pair has been nominated. / 인증한 호스트 쌍이 지명됨. */
        CONNECTED,
        /** The check failed or the socket stopped unexpectedly. / 검사에 실패했거나 소켓이 예기치 않게 중지됨. */
        FAILED,
        /** The owner released the connection. / 소유자가 연결을 해제함. */
        CLOSED
    }

    /** A local preference of 65535 and component ID one for peer-reflexive checks. / 피어 반사 검사에 쓰는 로컬 선호도 65535와 컴포넌트 ID 1. */
    private static final int CHECK_PRIORITY = (110 << 24) | (65535 << 8) | 255;
    /** First retransmission interval for one STUN transaction. / STUN 트랜잭션 하나의 첫 재전송 간격. */
    private static final long INITIAL_RTO_MS = 500;
    /** Maximum retransmission interval during the single host check. / 단일 호스트 검사 중 최대 재전송 간격. */
    private static final long MAX_RTO_MS = 4000;
    /** Deadline for the initial checks and nomination on a single pair. / 단일 쌍의 초기 검사와 지명에 대한 마감 시간. */
    private static final long DEFAULT_TIMEOUT_MS = 10000;
    /** Read interval while there is an outstanding check. / 진행 중인 검사가 있을 때의 읽기 간격. */
    private static final int RECEIVE_TICK_MS = 50;
    /** Maximum size of a UDP receive buffer. / UDP 수신 버퍼의 최대 크기. */
    private static final int DATAGRAM_CAPACITY = 65535;
    /** Time between new candidate checks when several pairs are available. / 후보 쌍이 여럿일 때 새 검사 사이의 시간. */
    private static final long CHECK_PACING = TimeUnit.MILLISECONDS.toNanos(50);
    /** Candidate-pair limit, including any newly authenticated address. / 새로 인증한 주소를 포함한 후보 쌍 수 한도. */
    private static final int MAX_PAIRS = 100;

    /** The socket bound to the local host candidate. / 로컬 호스트 후보에 바인딩한 소켓. */
    private final DatagramSocket socket;
    /** Address advertised as this component's candidate. / 이 컴포넌트의 후보로 알리는 주소. */
    private final InetSocketAddress localAddress;
    /** Immutable host candidate for the bound socket. / 바인딩한 소켓의 불변 호스트 후보다. */
    private final IceCandidate localCandidate;
    /** Local short-term credentials for this ICE generation. / 이 ICE 세대의 로컬 단기 인증 정보. */
    private final IceCredentials local;
    /** Stable source of transaction randomness. / 트랜잭션용 난수원. */
    private final SecureRandom random = new SecureRandom();
    /** Total time available for checks and nomination. / 검사와 지명에 제공하는 전체 시간. */
    private final long timeoutMs;
    /** Connection state published to the owner. / 소유자에게 게시한 연결 상태. */
    private volatile State state = State.NEW;
    /** Whether address gathering currently owns the socket reader. / 주소 수집이 현재 소켓 수신을 소유하는지 여부. */
    private boolean gathering;
    /** Selected direct or relayed pair, guarded by this object. / 이 객체가 보호하는 선택된 직접 또는 릴레이 후보 쌍. */
    private CandidatePair selected;
    /** Latest remote SDP checklist waiting for the receive worker. / 수신 작업을 기다리는 최신 원격 SDP 체크리스트. */
    private ChecklistUpdate remoteUpdate;
    /** Optional relay controlled by this generation's candidate socket. / 이 세대의 후보 소켓이 제어하는 선택 릴레이. */
    private TurnRoute relay;
    /** Advertised local candidate for the optional relay. / 선택 릴레이가 알리는 로컬 후보. */
    private IceCandidate relayCandidate;
    /** Whether peer datagrams must use the TURN allocation. / 피어 데이터그램에 TURN 할당을 강제할지 여부. */
    private final boolean relayOnly;
    /** Consent associated with the nominated pair. / 지명한 후보 쌍의 송신 동의. */
    private volatile IceConsent consent;
    /** ICE role retained from the authenticated nomination for a restart. / 재시작을 위해 인증한 지명에서 보존하는 ICE 역할. */
    private volatile Boolean nominatedRole;
    /** Optional security context, assigned before the receive thread starts. / 수신 스레드 시작 전에 지정하는 선택 보안 문맥. */
    private RtcDtlsTransport security;
    /** Optional RTP stream owned by this nominated route. / 이 지명 경로가 소유한 선택 RTP 스트림. */
    private RtcRtpTransport media;

    /** Binds a socket to the selected local numeric interface and a system-assigned port. / 선택한 로컬 숫자 인터페이스와 시스템 배정 포트에 소켓을 바인딩한다.
     * @param address local unicast IP address / 로컬 유니캐스트 IP 주소
     * @param credentials this generation's local credentials / 이 세대의 로컬 인증 정보
     * @throws IOException if the local address cannot be bound / 로컬 주소에 바인딩하지 못했을 때 */
    public IceHostConnection(InetAddress address, IceCredentials credentials) throws IOException {
        this(address, credentials, false);
    }

    /** Binds the candidate socket with an ICE policy. / ICE 정책을 적용해 후보 소켓을 바인딩한다.
     * @param address local unicast IP address / 로컬 유니캐스트 IP 주소
     * @param credentials generation's local credentials / 세대의 로컬 인증 정보
     * @param relayOnly whether to allow only peer traffic through TURN / TURN을 통하는 피어 트래픽만 허용할지 여부
     * @throws IOException if the local address cannot be bound / 로컬 주소에 바인딩하지 못할 때 */
    IceHostConnection(InetAddress address, IceCredentials credentials, boolean relayOnly) throws IOException {
        this(address, credentials, DEFAULT_TIMEOUT_MS, relayOnly);
    }

    /** Binds a testable host candidate that shares the same timeout mechanism. / 같은 타임아웃 메커니즘을 쓰는 시험 가능한 호스트 후보를 바인딩한다.
     * @param address local unicast IP address / 로컬 유니캐스트 IP 주소
     * @param credentials local credentials / 로컬 인증 정보
     * @param timeoutMs maximum duration of checking / 검사 최대 기간
     * @throws IOException if a socket cannot be bound / 소켓에 바인딩하지 못했을 때 */
    IceHostConnection(InetAddress address, IceCredentials credentials, long timeoutMs) throws IOException {
        this(address, credentials, timeoutMs, false);
    }

    /** Binds a candidate socket with an explicit timeout and policy. / 명시한 타임아웃과 정책으로 후보 소켓을 바인딩한다.
     * @param address local unicast IP address / 로컬 유니캐스트 IP 주소
     * @param credentials generation's local credentials / 세대의 로컬 인증 정보
     * @param timeoutMs maximum checking duration / 최대 검사 기간
     * @param relayOnly whether to allow only relayed peer traffic / 릴레이 피어 트래픽만 허용할지 여부
     * @throws IOException if a socket cannot be bound / 소켓에 바인딩하지 못할 때 */
    private IceHostConnection(InetAddress address, IceCredentials credentials, long timeoutMs, boolean relayOnly) throws IOException {
        if (address == null || address.isAnyLocalAddress() || address.isMulticastAddress() || credentials == null || timeoutMs <= 0) {
            throw new IllegalArgumentException("An ICE host candidate needs a local unicast address and credentials");
        }
        socket = new DatagramSocket(new InetSocketAddress(address, 0));
        // Windows Java 6의 IPv6 소켓 조회가 와일드카드 주소를 보고하므로 요청한 인터페이스와 실제 배정 포트를 보관한다.
        localAddress = new InetSocketAddress(address, socket.getLocalPort());
        localCandidate = IceCandidate.host(localAddress);
        local = credentials;
        this.timeoutMs = timeoutMs;
        this.relayOnly = relayOnly;
    }

    /** Returns the bound host candidate, including the selected UDP port. / 배정된 UDP 포트를 포함한 바인딩 호스트 후보를 반환한다.
     * @return stable local socket address / 고정 로컬 소켓 주소 */
    public InetSocketAddress getLocalAddress() {
        return localAddress;
    }

    /** Returns the SDP candidate for the socket owned by this session. / 이 세션이 소유한 소켓의 SDP 후보를 반환한다.
     * @return UDP host candidate with the actual bound port / 실제 바인딩 포트를 포함한 UDP 호스트 후보 */
    public IceCandidate getLocalCandidate() {
        return localCandidate;
    }

    /** Reports whether only TURN paths are allowed. / TURN 경로만 허용하는지 확인한다.
     * @return whether the generation uses relay policy / 세대의 릴레이 전용 정책 여부 */
    boolean isRelayOnly() {
        return relayOnly;
    }

    /** Returns a candidate usable to build the checklist. / 체크리스트에 사용할 수 있는 후보를 반환한다.
     * @return base or live relay candidate, or null if relaying failed / 기반 또는 활성 릴레이 후보. 릴레이에 실패했으면 null */
    synchronized IceCandidate getCheckCandidate() {
        if (!relayOnly) {
            return getLocalCandidate();
        }
        return relay != null && relay.relayed() != null ? relayCandidate : null;
    }

    /** Reports failure and releases a generation with no usable route. / 사용할 경로가 없는 세대를 실패 처리하고 해제한다. */
    void fail() {
        finish(State.FAILED);
    }

    /** Reads a STUN mapping for the same socket that will run checks, using a background caller. / 백그라운드 호출자에서 실제 검사를 실행할 같은 소켓의 STUN 매핑을 읽는다.
     * @param server configured resolved STUN server / 설정된 숫자 STUN 서버
     * @param timeoutMs maximum wait in milliseconds / 최대 대기 시간(밀리초)
     * @return the observed address and port / 관측한 주소와 포트
     * @throws IOException on unsuccessful mapping or socket closure / 매핑 실패 또는 소켓 종료 시 */
    InetSocketAddress gatherServerReflexive(InetSocketAddress server, int timeoutMs) throws IOException {
        if (!usable(server)) {
            throw new IllegalArgumentException("The STUN server and ICE candidate need the same address family");
        }
        beginGathering();
        try {
            return IceStunGathering.gather(socket, server, random, timeoutMs);
        } finally {
            finishGathering();
        }
    }

    /** Allocates and publishes one TURN candidate on the same local socket. / 같은 로컬 소켓에서 TURN 후보 하나를 할당하고 게시한다.
     * @param server configured TURN server / 설정한 TURN 서버
     * @param username TURN username / TURN 사용자 이름
     * @param password TURN password / TURN 비밀번호
     * @param uri configured discovery URI when known / 알고 있는 설정 탐색 URI
     * @return local relay candidate / 로컬 릴레이 후보
     * @throws IOException if the server does not grant a usable allocation / 서버가 사용할 수 있는 할당을 주지 않을 때 */
    IceCandidate gatherRelay(InetSocketAddress server, String username, String password, String uri) throws IOException {
        if (!usable(server)) {
            throw new IllegalArgumentException("The TURN server and ICE candidate need the same address family");
        }
        beginGathering();
        TurnRoute route = null;
        try {
            synchronized (this) {
                if (relay != null) {
                    throw new IllegalStateException("The ICE generation already owns a relay");
                }
            }
            route = TurnRoute.gather(socket, server, username, password, localAddress.getAddress().getAddress().length == 16, random);
            synchronized (this) {
                InetSocketAddress relayed = route.relayed();
                InetSocketAddress mapped = route.mapped();
                if (state != State.NEW || relayed == null || mapped == null) {
                    throw new IOException("The local TURN candidate is unavailable");
                }
                relayCandidate = IceCandidate.relayed(localAddress, relayOnly ? null : mapped, relayed, server.getAddress(), uri);
                relay = route;
                route = null;
                return relayCandidate;
            }
        } finally {
            if (route != null) {
                route.close();
            }
            finishGathering();
        }
    }

    /** Claims exclusive receive access before ICE starts. / ICE 시작 전 독점 수신 접근을 확보한다. */
    private synchronized void beginGathering() {
        if (state != State.NEW || gathering) {
            throw new IllegalStateException("The ICE socket is unavailable for gathering");
        }
        gathering = true;
    }

    /** Releases exclusive receive access after candidate gathering. / 후보 수집 후 독점 수신 접근을 해제한다. */
    private synchronized void finishGathering() {
        gathering = false;
    }

    /** Returns the connection check state. / 연결 검사 상태를 반환한다.
     * @return latest state / 가장 최근 상태 */
    public State getState() {
        return state;
    }

    /** Returns the final controlling role after the first nomination. / 첫 지명 뒤 확정 제어 역할을 반환한다.
     * @return whether local is controlling, or null before nomination / 로컬이 제어 역할인지 여부, 지명 전에는 null */
    Boolean getNominatedRole() {
        return nominatedRole;
    }

    /** Returns the remote socket address after successful regular nomination. / 정규 지명이 성공한 뒤 원격 소켓 주소를 반환한다.
     * @return selected remote endpoint, or null if no pair has been selected / 선택한 원격 끝점. 쌍이 정해지지 않았으면 null */
    public synchronized InetSocketAddress getSelectedAddress() {
        return selected == null ? null : selected.endpoint;
    }

    /** Returns the local and remote candidates of the nominated route. / 지명된 경로의 로컬 후보와 원격 후보를 반환한다.
     * @return ordered local and remote candidates, or null before nomination / 순서대로 로컬 및 원격 후보. 지명 전이면 null */
    synchronized IceCandidate[] getSelectedCandidates() {
        return selected == null ? null : new IceCandidate[] {
            selected.relayed ? relayCandidate : getLocalCandidate(), selected.remote
        };
    }

    /** Reports whether the nominated local candidate uses TURN. / 지명된 로컬 후보가 TURN을 사용하는지 반환한다.
     * @return true when the selected pair uses the local relay / 선택 쌍이 로컬 릴레이를 사용하면 true */
    synchronized boolean isUsingRelay() {
        return selected != null && selected.relayed;
    }

    /** Reports the authenticated transport state after any socket cleanup finishes. / 소켓 정리가 끝난 뒤 인증 전송 상태를 반환한다.
     * @return DTLS state name or null when DTLS is absent / DTLS 상태 이름. DTLS가 없으면 null */
    synchronized String dtlsState() {
        if (security == null) {
            return null;
        }
        if (state == State.CLOSED) {
            return "closed";
        }
        return state == State.FAILED ? "failed" : security.state();
    }

    /** Attaches the peer's optional DTLS context before ICE starts. / ICE 시작 전에 피어의 선택 DTLS 문맥을 연결한다.
     * @param security initialized peer security context / 초기화한 피어 보안 문맥 */
    synchronized void attach(RtcDtlsTransport security) {
        if (state != State.NEW || this.security != null) {
            throw new IllegalStateException("DTLS must be attached once before using ICE");
        }
        this.security = security;
    }

    /** Attaches the negotiated media stream before the selected path starts checking. / 선택 경로가 검사를 시작하기 전에 협상 미디어 스트림을 연결한다.
     * @param media selected RTP stream / 선택한 RTP 스트림 */
    synchronized void attachMedia(RtcRtpTransport media) {
        if (state != State.NEW || security == null || this.media != null) {
            throw new IllegalStateException("RTP media needs one new secure ICE route");
        }
        this.media = media;
    }

    /** Sends one RTP packet after the selected route negotiates SRTP. / 선택 경로에서 SRTP를 협상한 뒤 RTP 패킷 하나를 보낸다.
     * @param plaintext complete RTP packet / 완전한 RTP 패킷
     * @throws IOException if selection, authentication or packet protection fails / 경로 선택, 인증 또는 패킷 보호에 실패할 때 */
    synchronized void sendMedia(byte[] plaintext) throws IOException {
        if (state != State.CONNECTED || media == null || !media.activate(security)) {
            throw new IOException("No authenticated RTP path is selected");
        }
        sendProtected(media.protect(plaintext));
    }

    /** Protects application data under the same lock used for incoming DTLS alerts. / 수신 DTLS 경고와 같은 잠금으로 응용 데이터를 보호한다.
     * @param plaintext complete application packet / 완전한 응용 패킷
     * @throws IOException if the selected secure association cannot send / 선택한 보안 연관이 송신할 수 없으면 */
    synchronized void sendApplication(byte[] plaintext) throws IOException {
        if (state != State.CONNECTED || security == null || !"connected".equals(security.state())) {
            throw new IOException("No authenticated DTLS application path is selected");
        }
        sendProtected(security.send(plaintext));
    }

    /** Sends a protected packet over the nominated tuple. / 지명한 주소 쌍으로 보호 패킷을 보낸다.
     * @param wire encoded protected bytes / 인코딩한 보호 바이트
     * @throws IOException if the selected path is unavailable / 선택 경로를 사용할 수 없으면 */
    synchronized void sendProtected(byte[] wire) throws IOException {
        if (state != State.CONNECTED || selected == null || security == null || !canTransmit()) {
            throw new IOException("No secure ICE route is selected");
        }
        if (!send(wire, selected)) {
            throw new IOException("The nominated relay permission is unavailable");
        }
    }

    /** Starts checks against a signaled host candidate on a background thread. / 백그라운드 스레드에서 시그널링한 호스트 후보의 검사를 시작한다.
     * @param remote remote credentials / 원격 인증 정보
     * @param peer remote numeric host endpoint / 원격 숫자 호스트 끝점
     * @param controlling whether this side performs regular nomination / 이쪽에서 정규 지명을 수행할지 여부 */
    public synchronized void start(IceCredentials remote, InetSocketAddress peer, boolean controlling) {
        if (relayOnly) {
            throw new IllegalStateException("Direct checks are disabled by ICE policy");
        }
        if (!usable(peer)) {
            throw new IllegalArgumentException("An ICE host check needs a usable remote host address");
        }
        int priority = getLocalCandidate().getPriority();
        launch(remote, Collections.singletonList(new CandidatePair(IceCandidate.host(peer), priority, false)), false, controlling, false);
    }

    /** Waits for the first authenticated Binding request when the remote candidate was signaled by name. / 원격 후보가 이름으로 시그널링됐을 때 첫 인증 Binding 요청을 기다린다.
     * @param remote remote credentials / 원격 인증 정보
     * @param controlling whether this peer nominates the learned route / 이 피어가 학습 경로를 지명할지 여부 */
    synchronized void startPeerReflexive(IceCredentials remote, boolean controlling) {
        launch(remote, Collections.<CandidatePair>emptyList(), true, controlling, false);
    }

    /** Starts the ordered host checklist from a negotiated description. / 협상한 설명의 정렬 호스트 체크리스트를 시작한다.
     * @param remote remote credentials / 원격 인증 정보
     * @param checklist ordered remote host candidates / 정렬한 원격 호스트 후보
     * @param controlling whether this peer nominates the selected pair / 이 피어가 선택 쌍을 지명하는지 여부
     * @param awaitingCandidates whether the signaled list can still grow / 시그널링한 목록이 계속 늘 수 있는지 여부 */
    synchronized void start(IceCredentials remote, IceHostChecklist checklist, boolean controlling, boolean awaitingCandidates) {
        launch(remote, candidatePairs(checklist), checklist.hasPrivateHost(), controlling, awaitingCandidates);
    }

    /** Stages the full candidate snapshot for the active check worker. / 활성 검사 작업에 전체 후보 스냅샷을 예약한다.
     * @param checklist ordered remote candidate snapshot / 정렬한 원격 후보 스냅샷
     * @param awaitingCandidates whether more candidates can arrive / 후보가 더 도착할 수 있는지 여부 */
    synchronized void updateRemoteChecklist(IceHostChecklist checklist, boolean awaitingCandidates) {
        if (state == State.CHECKING) {
            remoteUpdate = new ChecklistUpdate(checklist, awaitingCandidates);
        }
    }

    /** Transfers a queued update to the network worker once. / 예약 갱신을 네트워크 작업에 한 번 전달한다.
     * @return latest queued update or null / 최근 예약 갱신 또는 null */
    private synchronized ChecklistUpdate takeRemoteUpdate() {
        ChecklistUpdate update = remoteUpdate;
        remoteUpdate = null;
        return update;
    }

    /** Builds independent direct and relayed candidate pairs. / 독립적인 직접·릴레이 후보 쌍을 만든다.
     * @param checklist eligible remote candidate snapshot / 사용할 수 있는 원격 후보 스냅샷
     * @return pair candidates owned by the caller / 호출자가 소유할 후보 쌍 */
    private List<CandidatePair> candidatePairs(IceHostChecklist checklist) {
        List<CandidatePair> pairs = new ArrayList<CandidatePair>();
        int priority = getLocalCandidate().getPriority();
        boolean canRelay = relay != null && relay.relayed() != null;
        // 같은 원격 끝점도 로컬 직접·릴레이 후보의 검사를 각각 분리한다.
        for (IceCandidate candidate : checklist.getCandidates()) {
            if (!relayOnly) {
                pairs.add(new CandidatePair(candidate, priority, false));
            }
            if (canRelay) {
                pairs.add(new CandidatePair(candidate, relayCandidate.getPriority(), true));
            }
        }
        return pairs;
    }

    /** Starts the sole worker for the known or yet-to-be-learned peer. / 알려졌거나 아직 학습해야 할 피어의 단일 작업을 시작한다.
     * @param remote remote short-term credentials / 원격 단기 인증 정보
     * @param pairs eligible remote host pairs / 가능한 원격 호스트 후보 쌍
     * @param learn whether new authenticated tuples can be learned / 새 인증 주소 쌍을 학습할 수 있는지 여부
     * @param controlling whether the local peer nominates / 로컬 피어가 지명할지 여부
     * @param awaitingCandidates whether the remote list can still grow / 원격 후보 목록이 계속 늘 수 있는지 여부 */
    private void launch(IceCredentials remote, List<CandidatePair> pairs, boolean learn, boolean controlling, boolean awaitingCandidates) {
        if (state != State.NEW || gathering) {
            throw new IllegalStateException("The ICE host connection has already been started, closed or is gathering");
        }
        if (remote == null) {
            throw new IllegalArgumentException("Missing remote ICE credentials");
        }
        Thread thread = new Thread(new CheckExchange(remote, pairs, learn, controlling, awaitingCandidates),
                "swingwebpanel-ice-" + localAddress.getPort());
        thread.setDaemon(true);
        state = State.CHECKING;
        try {
            thread.start();
        } catch (RuntimeException e) {
            finish(State.FAILED);
            throw e;
        }
    }

    /** Checks the address and family used for an ICE host pair. / ICE 호스트 쌍의 주소와 패밀리를 검사한다.
     * @param peer candidate source endpoint / 후보 출발지 끝점
     * @return true for a usable unicast UDP tuple / 사용할 수 있는 유니캐스트 UDP 끝점이면 true */
    private boolean usable(InetSocketAddress peer) {
        return peer != null && !peer.isUnresolved() && peer.getPort() != 0
                && !peer.getAddress().isAnyLocalAddress() && !peer.getAddress().isMulticastAddress()
                && !"255.255.255.255".equals(peer.getAddress().getHostAddress())
                && peer.getAddress().getAddress().length == localAddress.getAddress().getAddress().length;
    }

    /** Closes the socket and wakes checking or connected receive work. / 소켓을 닫고 검사 또는 연결 수신 작업을 깨운다. */
    public void close() {
        finish(State.CLOSED);
    }

    /** Publishes a successful selection only while checks are still active. / 검사 중인 상태에서만 성공한 선택을 게시한다.
     * @param pair authenticated local and peer pair / 인증한 로컬 및 피어 후보 쌍
     * @param fresh current consent for the same pair / 같은 후보 쌍의 현재 동의
     * @param controlling negotiated controlling role / 협상한 제어 역할 */
    private synchronized void select(CandidatePair pair, IceConsent fresh, boolean controlling) {
        if (state == State.CHECKING) {
            selected = pair;
            consent = fresh;
            nominatedRole = Boolean.valueOf(controlling);
            state = State.CONNECTED;
        }
    }

    /** Tests current consent before writing protected application or DTLS output. / 보호 응용 데이터 또는 DTLS 출력을 쓰기 전에 최신 전송 동의를 확인한다.
     * @return true while the selected pair permits sending / 선택 쌍에서 송신을 허용하는 동안 true */
    private boolean canTransmit() {
        IceConsent current = consent;
        return current != null && current.permits(System.nanoTime());
    }

    /** Releases the socket and clears selection unless the owner already closed it. / 소유자가 이미 닫지 않았다면 소켓을 해제하고 선택을 비운다.
     * @param next failure or closure state / 실패 또는 종료 상태 */
    private synchronized void finish(State next) {
        if (state != State.CLOSED) {
            try {
                if (security != null) {
                    byte[][] last = security.close();
                    if (selected != null && canTransmit()) {
                        for (byte[] wire : last) { // 선택 경로가 열려 있으면 보호 종료 통지를 보낸다.
                            send(wire, selected);
                        }
                    }
                }
            } catch (IOException e) {
                // 종료 알림을 보내지 못해도 로컬 소켓은 반드시 닫는다.
            } finally {
                if (media != null) {
                    media.close();
                }
                selected = null;
                remoteUpdate = null;
                consent = null;
                if (relay != null) {
                    relay.close();
                }
                socket.close();
                state = next;
            }
        }
    }

    /** One immutable remote candidate update handed to the ICE worker. / ICE 작업에 넘기는 불변 원격 후보 갱신. */
    private static final class ChecklistUpdate {
        /** Cumulative signaled candidate list. / 누적 시그널링 후보 목록. */
        private final IceHostChecklist checklist;
        /** Whether additional candidates may arrive. / 후보가 더 도착할 수 있는지 여부. */
        private final boolean awaitingCandidates;

        /** Stores one full snapshot and its completion status. / 전체 스냅샷 하나와 완료 상태를 보관한다.
         * @param checklist cumulative checklist / 누적 체크리스트
         * @param awaitingCandidates whether more candidates can arrive / 후보가 더 도착할 수 있는지 여부 */
        ChecklistUpdate(IceHostChecklist checklist, boolean awaitingCandidates) {
            this.checklist = checklist;
            this.awaitingCandidates = awaitingCandidates;
        }
    }

    /** Sends on the exact local path of one candidate pair. / 후보 쌍 하나의 정확한 로컬 경로에서 송신한다.
     * @param wire encoded datagram / 인코딩한 데이터그램
     * @param pair destination and local route / 목적지 및 로컬 경로
     * @return true if the packet could be sent / 패킷을 보낼 수 있었으면 true
     * @throws IOException if the socket fails / 소켓 실패 시 */
    private boolean send(byte[] wire, CandidatePair pair) throws IOException {
        if (pair.relayed) {
            return relay.send(wire, pair.endpoint);
        }
        if (relayOnly) {
            return false;
        }
        socket.send(new DatagramPacket(wire, wire.length, pair.endpoint));
        return true;
    }

    /** Connectivity state of one remote tuple. / 원격 주소 쌍 하나의 연결 검사 상태. */
    private static final class CandidatePair {
        /** Signaled or authenticated remote candidate for this pair. / 이 후보 쌍의 시그널링되었거나 인증된 원격 후보. */
        final IceCandidate remote;
        /** Remote UDP endpoint. / 원격 UDP 끝점. */
        final InetSocketAddress endpoint;
        /** Priority advertised or authenticated by the peer. / 상대가 알리거나 인증한 우선순위. */
        final int priority;
        /** Local candidate priority used in the ICE pair calculation. / ICE 쌍 계산에 쓰는 로컬 후보 우선순위. */
        final int localPriority;
        /** Whether this pair sends and receives through the local TURN allocation. / 이 후보 쌍이 로컬 TURN 할당으로 송수신하는지 여부. */
        final boolean relayed;
        /** Current Binding transaction identifier. / 현재 Binding 트랜잭션 식별자. */
        byte[] transaction;
        /** Retransmittable Binding bytes. / 재전송할 Binding 바이트. */
        byte[] request;
        /** Whether an ordinary check has started. / 일반 검사를 시작했는지 여부. */
        boolean started;
        /** Whether the outgoing ordinary check succeeded. / 송신한 일반 검사에 성공했는지 여부. */
        boolean validated;
        /** Whether this outgoing check nominates the pair. / 현재 송신 검사가 쌍을 지명하는지 여부. */
        boolean nominating;
        /** Whether nomination has been authenticated. / 지명이 인증됐는지 여부. */
        boolean nominated;
        /** Whether the pair exceeded its current check budget. / 후보 쌍이 검사 시간 한도를 넘었는지 여부. */
        boolean failed;
        /** First send time for the current transaction. / 현재 트랜잭션의 최초 송신 시각. */
        long beganAt;
        /** Next retransmission time. / 다음 재전송 시각. */
        long retryAt;
        /** Current retransmission interval in milliseconds. / 현재 재전송 간격(밀리초). */
        long rtoMs;

        /** Captures the remote endpoint and priority to check. / 검사할 원격 끝점과 우선순위를 확보한다.
         * @param remote remote candidate / 원격 후보
         * @param localPriority local ICE priority / 로컬 ICE 우선순위
         * @param relayed whether this candidate uses the local TURN allocation / 로컬 TURN 할당 사용 여부 */
        CandidatePair(IceCandidate remote, int localPriority, boolean relayed) {
            this.remote = remote;
            this.endpoint = remote.getEndpoint();
            this.priority = remote.getPriority();
            this.localPriority = localPriority;
            this.relayed = relayed;
        }

        /** Removes an old role's transaction and pair state. / 이전 역할의 트랜잭션과 후보 쌍 상태를 지운다. */
        void reset() {
            transaction = null;
            request = null;
            started = false;
            validated = false;
            nominating = false;
            nominated = false;
            failed = false;
        }
    }

    /** One paced receive loop for a checklist and its nominated route. / 체크리스트 및 지명 경로를 처리하는 주기적 수신 루프. */
    private final class CheckExchange implements Runnable {
        /** Expected remote short-term credentials. / 예상 원격 단기 인증 정보. */
        private final IceCredentials remote;
        /** Candidate pairs currently known on the local interface. / 로컬 인터페이스의 현재 후보 쌍. */
        private final List<CandidatePair> pairs;
        /** Whether to learn an authenticated candidate from a hidden address. / 비공개 주소의 인증 후보를 학습할지 여부. */
        private boolean learn;
        /** Whether the remote SDP is still receiving trickled candidates. / 원격 SDP가 아직 Trickle 후보를 받는지 여부. */
        private boolean awaitingCandidates;
        /** Last time allowed for nomination after remote candidates are complete. / 원격 후보 완료 이후 지명할 수 있는 마지막 시각. */
        private long nominationDeadline;
        /** Host candidate priority for newly authenticated direct pairs. / 새로 인증한 직접 후보 쌍의 호스트 우선순위. */
        private final int hostPriority = getLocalCandidate().getPriority();
        /** Current ICE role. / 현재 ICE 역할. */
        private boolean controlling;
        /** Unsigned tiebreaker for the current role. / 현재 역할의 부호 없는 타이 브레이커. */
        private long tieBreaker = random.nextLong();
        /** Pair currently being nominated by the controlling peer. / 제어 피어가 현재 지명하는 후보 쌍. */
        private CandidatePair nomination;
        /** Pair that owns the authenticated DTLS route. / 인증 DTLS 경로를 소유하는 후보 쌍. */
        private CandidatePair connected;
        /** Earliest time for a new ordinary check. / 새 일반 검사를 시작할 수 있는 최초 시각. */
        private long nextCheckAt;

        /** Takes the eligible pair list into one check loop. / 가능한 후보 쌍 목록을 하나의 검사 루프로 옮긴다.
         * @param remote remote ICE credentials / 원격 ICE 인증 정보
         * @param pairs pairs in descending priority / 내림차순 우선순위의 후보 쌍
         * @param learn whether authenticated unknown peers can be learned / 인증한 미지 후보를 학습하는지 여부
         * @param controlling initial nomination role / 초기 지명 역할
         * @param awaitingCandidates whether the signaled list can still grow / 시그널링 목록이 계속 늘 수 있는지 여부 */
        CheckExchange(IceCredentials remote, List<CandidatePair> pairs, boolean learn, boolean controlling, boolean awaitingCandidates) {
            this.remote = remote;
            this.pairs = new ArrayList<CandidatePair>(pairs);
            this.learn = learn;
            this.controlling = controlling;
            this.awaitingCandidates = awaitingCandidates;
            reorder();
            if (this.pairs.size() > MAX_PAIRS) {
                this.pairs.subList(MAX_PAIRS, this.pairs.size()).clear();
            }
        }

        /** Checks candidates or services the selected route until closed. / 종료 전까지 후보를 검사하거나 선택 경로를 처리한다. */
        public void run() {
            DatagramPacket datagram = new DatagramPacket(new byte[DATAGRAM_CAPACITY], DATAGRAM_CAPACITY);
            nextCheckAt = System.nanoTime();
            nominationDeadline = nextCheckAt + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
            try {
                socket.setSoTimeout(RECEIVE_TICK_MS);
                while (state == State.CHECKING || state == State.CONNECTED) { // 검사가 끝난 뒤에는 선택한 후보 쌍만 읽는다.
                    long now = System.nanoTime();
                    if (relay != null) {
                        relay.tick();
                        if (relayOnly && relay.relayed() == null) {
                            return;
                        }
                    }
                    if (state == State.CHECKING) {
                        acceptRemoteUpdate(now);
                        if (!awaitingCandidates && now - nominationDeadline >= 0) {
                            return;
                        }
                        tickChecks(now);
                    } else if (!tickConnected(now)) {
                        return;
                    }
                    datagram.setLength(DATAGRAM_CAPACITY);
                    try {
                        socket.receive(datagram);
                    } catch (SocketTimeoutException e) {
                        continue;
                    }
                    boolean relayed = relay != null && relay.server().equals(datagram.getSocketAddress());
                    if (relayOnly && !relayed) { // 직접 수신에서 새 피어 주소를 학습하거나 응답하지 않는다.
                        continue;
                    }
                    DatagramPacket incoming = relayed ? relay.receive(datagram) : datagram;
                    if (incoming == null) {
                        continue;
                    }
                    InetSocketAddress source = (InetSocketAddress) incoming.getSocketAddress();
                    if (connected == null ? learn || awaitingCandidates || pairAt(source, relayed) != null
                            : connected.relayed == relayed && connected.endpoint.equals(source)) {
                        handle(incoming, source, relayed);
                    }
                }
            } catch (IOException e) {
                // 닫힌 소켓 또는 네트워크 오류는 아래에서 정리한다.
            } finally {
                finish(State.FAILED);
            }
        }

        /** Adds newly signaled pairs without resetting existing checks. / 기존 검사를 초기화하지 않고 새로 시그널링한 쌍을 추가한다.
         * @param now current monotonic time / 현재 단조 시각 */
        private void acceptRemoteUpdate(long now) {
            ChecklistUpdate update = takeRemoteUpdate();
            if (update == null) {
                return;
            }
            if (awaitingCandidates && !update.awaitingCandidates) {
                nominationDeadline = now + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
            }
            awaitingCandidates = update.awaitingCandidates;
            learn |= update.checklist.hasPrivateHost();
            List<CandidatePair> added = candidatePairs(update.checklist);
            for (CandidatePair pair : added) { // 상대가 후속 SDP로 다시 보낸 끝점은 기존 검사 상태를 보존한다.
                if (pairs.size() >= MAX_PAIRS) {
                    break;
                }
                if (pairAt(pair.endpoint, pair.relayed) == null) {
                    pairs.add(pair);
                }
            }
            reorder();
        }

        /** Paces new pairs, retransmits active checks and chooses a nomination. / 새 후보 쌍을 순차 개시하고 검사 재전송과 지명을 처리한다.
         * @param now current monotonic time / 현재 단조 시각
         * @throws IOException if the socket cannot send the check / 소켓에서 검사를 보낼 수 없을 때 */
        private void tickChecks(long now) throws IOException {
            long pairBudget = TimeUnit.MILLISECONDS.toNanos(pairs.size() <= 1 ? timeoutMs : Math.min(2000, timeoutMs / 2));
            // 응답하지 않은 높은 후보 때문에 낮은 후보의 지명이 전체 제한까지 막히지 않도록 한다.
            for (CandidatePair pair : pairs) {
                long budget = pair.relayed ? Math.max(pairBudget, TimeUnit.MILLISECONDS.toNanos(Math.min(timeoutMs, 4500))) : pairBudget;
                if ((pair.relayed && relay.relayed() == null) || (pair.request != null && now - pair.beganAt >= budget)) {
                    pair.request = null;
                    pair.transaction = null;
                    pair.failed = true;
                    if (nomination == pair) {
                        nomination = null;
                    }
                }
            }
            if (controlling && nomination == null) {
                nominateHighest(now);
            }
            if (now - nextCheckAt >= 0) {
                // 한 번의 검사 처리에서 새 후보 한 개만 시작한다.
                for (CandidatePair pair : pairs) {
                    if (!pair.started && !pair.failed) {
                        beginTransaction(pair, false, now);
                        break;
                    }
                }
            }
            // 이전에 보낸 트랜잭션은 원래 ID와 데이터로 재전송한다.
            for (CandidatePair pair : pairs) {
                if (pair.request != null && now - pair.retryAt >= 0) {
                    send(pair.request, pair);
                    pair.retryAt = now + TimeUnit.MILLISECONDS.toNanos(pair.rtoMs);
                    pair.rtoMs = Math.min(MAX_RTO_MS, pair.rtoMs * 2);
                }
            }
        }

        /** Maintains consent and DTLS timers on the selected tuple. / 선택한 주소 쌍의 전송 동의와 DTLS 타이머를 적용한다.
         * @param now current monotonic time / 현재 단조 시각
         * @return true while the connection is allowed to continue / 연결을 유지할 수 있으면 true
         * @throws IOException if the socket or DTLS fails / 소켓 또는 DTLS 실패 시 */
        private boolean tickConnected(long now) throws IOException {
            IceConsent current = consent;
            if (current == null || !current.permits(now) || (connected.relayed && relay.relayed() == null)) {
                return false;
            }
            byte[] renewal = current.poll(now);
            if (renewal != null) {
                send(renewal, connected);
            }
            if (security != null) {
                sendAll(security.tick());
            }
            return true;
        }

        /** Handles protocol data from an eligible or selected address. / 검사 가능하거나 선택한 주소의 프로토콜 데이터를 처리한다.
         * @param packet received datagram / 수신 데이터그램
         * @param source observed source UDP address / 관측한 UDP 출발지
         * @param relayed whether the packet arrived through the local relay / 로컬 릴레이를 통해 수신했는지 여부
         * @throws IOException if the owned socket fails / 소유 소켓 오류 시 */
        private void handle(DatagramPacket packet, InetSocketAddress source, boolean relayed) throws IOException {
            if (handleProtected(packet)) {
                return;
            }
            StunMessage message;
            try {
                message = StunMessage.parse(packet.getData(), packet.getOffset(), packet.getLength());
            } catch (IllegalArgumentException e) {
                return;
            }
            if (message.getMessageClass() == StunMessage.MessageClass.REQUEST) {
                IceBinding.Request incoming = IceBinding.readRequest(message, local, remote);
                if (incoming != null) {
                    receiveCheck(incoming, source, relayed);
                } else if (state == State.CONNECTED) {
                    byte[] response = IceBinding.answerConsent(message, local, remote, source);
                    if (response != null) {
                        send(response, connected);
                    }
                }
            } else if (state == State.CHECKING) {
                receiveCheckResponse(message, pairAt(source, relayed));
            } else if (state == State.CONNECTED) {
                IceConsent current = consent;
                if (current != null && current.receive(message, System.nanoTime())) {
                    finish(State.FAILED);
                }
            }
        }

        /** Handles the DTLS or SRTP range on the already selected route. / 선택한 경로에서 DTLS 또는 SRTP 범위의 패킷을 처리한다.
         * @param packet received UDP datagram / 수신한 UDP 데이터그램
         * @return true if the datagram was recognized as a protected type / 보호 전송 유형으로 식별됐으면 true
         * @throws IOException when protection or the socket fails / 보호 처리 또는 소켓 실패 시 */
        private boolean handleProtected(DatagramPacket packet) throws IOException {
            if (connected == null || packet.getLength() == 0 || security == null) {
                return false;
            }
            int first = packet.getData()[packet.getOffset()] & 0xff;
            if (first >= 20 && first <= 63) { // RFC 7983의 DTLS 범위는 STUN Binding 검사와 분리한다.
                synchronized (IceHostConnection.this) {
                    if (state == State.CONNECTED) {
                        byte[] wire = Arrays.copyOfRange(packet.getData(), packet.getOffset(), packet.getOffset() + packet.getLength());
                        sendAll(security.receive(wire));
                        String securityState = security.state();
                        if ("closed".equals(securityState)) {
                            finish(State.CLOSED);
                        }
                    }
                }
                return true;
            }
            if (first >= 128 && first <= 191) { // 같은 쌍의 SRTP 및 SRTCP를 STUN과 분리한다.
                if (state == State.CONNECTED && media != null && media.activate(security)) {
                    byte[] wire = Arrays.copyOfRange(packet.getData(), packet.getOffset(), packet.getOffset() + packet.getLength());
                    byte[] feedback = media.receive(wire, System.nanoTime());
                    if (feedback != null) {
                        sendProtected(feedback);
                    }
                }
                return true;
            }
            return false;
        }

        /** Authenticates the tuple and answers a connectivity check. / 주소 쌍을 인증하고 연결 검사에 응답한다.
         * @param incoming authenticated request / 인증한 수신 요청
         * @param source actual UDP source / 실제 UDP 출발지
         * @param relayed whether the packet used the local relay / 패킷이 로컬 릴레이를 사용했는지 여부
         * @throws IOException if the socket cannot send a response / 소켓이 응답을 보내지 못할 때 */
        private void receiveCheck(IceBinding.Request incoming, InetSocketAddress source, boolean relayed) throws IOException {
            CandidatePair pair = pairAt(source, relayed);
            long now = System.nanoTime();
            if (pair == null) {
                // 가려진 주소를 알린 후보는 인증된 Binding으로만 새 주소를 학습한다.
                if ((!learn && !awaitingCandidates) || state != State.CHECKING || !usable(source) || pairs.size() >= MAX_PAIRS) {
                    return;
                }
                int priority = relayed ? relayCandidate.getPriority() : hostPriority;
                pair = new CandidatePair(IceCandidate.peerReflexive(source, incoming.getPriority()), priority, relayed);
                pairs.add(pair);
                reorder();
            }
            if (incoming.isControlling() == controlling) {
                long ours = tieBreaker ^ Long.MIN_VALUE;
                long theirs = incoming.getTieBreaker() ^ Long.MIN_VALUE;
                boolean switchRole = controlling ? ours < theirs : ours >= theirs;
                if (state != State.CHECKING || !switchRole) {
                    send(IceBinding.roleConflict(incoming, local), pair);
                    return;
                }
                changeRole(false, now);
            }
            send(IceBinding.success(incoming, local, source), pair);
            if (state == State.CHECKING) {
                if (!controlling && incoming.isNominated()) {
                    pair.nominated = true;
                }
                if (!pair.started || pair.failed) { // 응답한 후보는 대기 중인 일반 검사보다 먼저 검사한다.
                    pair.failed = false;
                    beginTransaction(pair, false, now);
                }
                selectIfReady(pair);
            }
        }

        /** Validates a response for the exact source pair and active transaction. / 실제 출발지 쌍의 진행 중인 트랜잭션에 맞는 응답을 확인한다.
         * @param message parsed STUN response / 해석한 STUN 응답
         * @param pair pair matching the sender / 송신자에 대응하는 후보 쌍
         * @throws IOException if DTLS cannot start / DTLS를 시작하지 못할 때 */
        private void receiveCheckResponse(StunMessage message, CandidatePair pair) throws IOException {
            if (pair == null || pair.transaction == null) {
                return;
            }
            if (IceBinding.isRoleConflict(message, pair.transaction, remote)) {
                changeRole(true, System.nanoTime());
                return;
            }
            InetSocketAddress mapped = IceBinding.readSuccess(message, pair.transaction, remote);
            // 인증 검사의 XOR 주소가 바인딩 주소와 다르면 같은 소켓의 피어 반사 주소다.
            if (usable(mapped)) {
                pair.transaction = null;
                pair.request = null;
                pair.validated = true;
                if (pair.nominating) {
                    pair.nominated = true;
                }
                selectIfReady(pair);
            }
        }

        /** Finds the checklist pair belonging to a source. / 출발지에 대응하는 체크리스트 후보 쌍을 찾는다.
         * @param address observed remote endpoint / 관측한 원격 끝점
         * @param relayed whether the packet used the local relay / 패킷이 로컬 릴레이를 사용했는지 여부
         * @return matching pair or null / 대응 후보 쌍 또는 null */
        private CandidatePair pairAt(InetSocketAddress address, boolean relayed) {
            // 로컬 전송과 원격 IP·포트가 모두 일치해야 한다.
            for (CandidatePair pair : pairs) {
                if (pair.relayed == relayed && pair.endpoint.equals(address)) {
                    return pair;
                }
            }
            return null;
        }

        /** Nominates the highest available validated pair. / 검증을 마친 후보 중 가장 우선하는 쌍을 지명한다.
         * @param now current monotonic time / 현재 단조 시각 */
        private void nominateHighest(long now) {
            // 높은 후보의 응답을 아직 기다리면 아래 후보를 성급히 지명하지 않는다.
            for (CandidatePair pair : pairs) {
                if (!pair.failed) {
                    if (pair.validated) {
                        nomination = pair;
                        beginTransaction(pair, true, now);
                    }
                    return;
                }
            }
        }

        /** Orders candidate pairs after role changes or new candidates. / 역할 변경 또는 새 후보 뒤에 후보 쌍을 다시 정렬한다. */
        private void reorder() {
            Collections.sort(pairs, new Comparator<CandidatePair>() {
                /** Compares descending pair priority. / 후보 쌍 우선순위를 내림차순으로 비교한다.
                 * @param a first pair / 첫 후보 쌍
                 * @param b second pair / 둘째 후보 쌍
                 * @return negative if a wins / a의 우선순위가 높으면 음수 */
                public int compare(CandidatePair a, CandidatePair b) {
                    long first = IceHostChecklist.pairPriority(a.localPriority, a.priority, controlling);
                    long second = IceHostChecklist.pairPriority(b.localPriority, b.priority, controlling);
                    return first < second ? 1 : first == second ? 0 : -1;
                }
            });
        }

        /** Changes role and invalidates transactions carrying the old role. / 역할을 바꾸고 이전 역할을 담은 트랜잭션을 무효화한다.
         * @param newTie whether the response requires a fresh tiebreaker / 응답이 새 타이 브레이커를 요구하는지 여부
         * @param now monotonic time in nanoseconds / 단조 시각(나노초) */
        private void changeRole(boolean newTie, long now) {
            controlling = !controlling;
            if (newTie) {
                tieBreaker = random.nextLong();
            }
            nomination = null;
            // 이전 역할로 발급한 모든 검사 요청을 폐기한다.
            for (CandidatePair pair : pairs) {
                pair.reset();
            }
            reorder();
            nextCheckAt = now;
        }

        /** Creates an ordinary or nomination transaction for one pair. / 후보 쌍 하나의 일반 검사 또는 지명 트랜잭션을 만든다.
         * @param pair selected pair for this check / 이번 검사의 대상 쌍
         * @param nominate whether to include USE-CANDIDATE / USE-CANDIDATE 포함 여부
         * @param now current monotonic time / 현재 단조 시각 */
        private void beginTransaction(CandidatePair pair, boolean nominate, long now) {
            pair.transaction = new byte[StunMessage.TRANSACTION_ID_SIZE];
            random.nextBytes(pair.transaction);
            pair.request = IceBinding.request(pair.transaction, local, remote, CHECK_PRIORITY, controlling, tieBreaker, nominate);
            pair.started = true;
            pair.nominating = nominate;
            long scheduled = now - nextCheckAt >= 0 ? now : nextCheckAt;
            pair.beganAt = scheduled;
            pair.retryAt = scheduled;
            nextCheckAt = scheduled + CHECK_PACING;
            pair.rtoMs = INITIAL_RTO_MS;
        }

        /** Publishes the selected pair after its successful regular nomination. / 정규 지명에 성공한 후보 쌍을 게시한다.
         * @param pair candidate being considered / 확인하는 후보 쌍
         * @throws IOException if DTLS cannot start / DTLS를 시작하지 못할 때 */
        private void selectIfReady(CandidatePair pair) throws IOException {
            if (pair.validated && pair.nominated && state == State.CHECKING) {
                connected = pair;
                select(pair, new IceConsent(local, remote, random, System.nanoTime()), controlling);
                if (state == State.CONNECTED && security != null) {
                    sendAll(security.start(pair.endpoint));
                }
            }
        }

        /** Sends a protected flight on the nominated tuple. / 지명한 주소 쌍에 보호 데이터그램 묶음을 보낸다.
         * @param packets protected datagrams / 보호 데이터그램
         * @throws IOException if the socket cannot send the flight / 소켓이 데이터그램을 송신할 수 없을 때 */
        private void sendAll(byte[][] packets) throws IOException {
            for (byte[] wire : packets) { // 데이터그램 경계를 유지하고 동의가 만료되면 송신을 중단한다.
                if (!canTransmit()) {
                    return;
                }
                send(wire, connected);
            }
        }
    }
}
