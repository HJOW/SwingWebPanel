package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;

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

    /** The socket bound to the local host candidate. / 로컬 호스트 후보에 바인딩한 소켓. */
    private final DatagramSocket socket;
    /** Address advertised as this component's candidate. / 이 컴포넌트의 후보로 알리는 주소. */
    private final InetSocketAddress localAddress;
    /** Local short-term credentials for this ICE generation. / 이 ICE 세대의 로컬 단기 인증 정보. */
    private final IceCredentials local;
    /** Stable source of transaction randomness. / 트랜잭션용 난수원. */
    private final SecureRandom random = new SecureRandom();
    /** Total time available for checks and nomination. / 검사와 지명에 제공하는 전체 시간. */
    private final long timeoutMs;
    /** Connection state published to the owner. / 소유자에게 게시한 연결 상태. */
    private volatile State state = State.NEW;
    /** Remote address of the selected host pair, guarded by this object. / 이 객체가 보호하는 선택된 호스트 쌍의 원격 주소. */
    private InetSocketAddress selected;
    /** Consent associated with the nominated pair. / 지명한 후보 쌍의 송신 동의. */
    private volatile IceConsent consent;
    /** Optional security context, assigned before the receive thread starts. / 수신 스레드 시작 전에 지정하는 선택 보안 문맥. */
    private RtcDtlsTransport security;
    /** Optional video state owned by this nominated route. / 이 지명 경로가 소유한 선택 비디오 상태. */
    private RtcVp8Transport video;

    /** Binds a socket to the selected local numeric interface and a system-assigned port. / 선택한 로컬 숫자 인터페이스와 시스템 배정 포트에 소켓을 바인딩한다.
     * @param address local unicast IP address / 로컬 유니캐스트 IP 주소
     * @param credentials this generation's local credentials / 이 세대의 로컬 인증 정보
     * @throws IOException if the local address cannot be bound / 로컬 주소에 바인딩하지 못했을 때 */
    public IceHostConnection(InetAddress address, IceCredentials credentials) throws IOException {
        this(address, credentials, DEFAULT_TIMEOUT_MS);
    }

    /** Binds a testable host candidate that shares the same timeout mechanism. / 같은 타임아웃 메커니즘을 쓰는 시험 가능한 호스트 후보를 바인딩한다.
     * @param address local unicast IP address / 로컬 유니캐스트 IP 주소
     * @param credentials local credentials / 로컬 인증 정보
     * @param timeoutMs maximum duration of checking / 검사 최대 기간
     * @throws IOException if a socket cannot be bound / 소켓에 바인딩하지 못했을 때 */
    IceHostConnection(InetAddress address, IceCredentials credentials, long timeoutMs) throws IOException {
        if (address == null || address.isAnyLocalAddress() || address.isMulticastAddress() || credentials == null || timeoutMs <= 0) {
            throw new IllegalArgumentException("An ICE host candidate needs a local unicast address and credentials");
        }
        socket = new DatagramSocket(new InetSocketAddress(address, 0));
        // Windows Java 6의 IPv6 소켓 조회가 와일드카드 주소를 보고하므로 요청한 인터페이스와 실제 배정 포트를 보관한다.
        localAddress = new InetSocketAddress(address, socket.getLocalPort());
        local = credentials;
        this.timeoutMs = timeoutMs;
    }

    /** Returns the bound host candidate, including the selected UDP port. / 배정된 UDP 포트를 포함한 바인딩 호스트 후보를 반환한다.
     * @return stable local socket address / 고정 로컬 소켓 주소 */
    public InetSocketAddress getLocalAddress() {
        return localAddress;
    }

    /** Returns the SDP candidate for the socket owned by this session. / 이 세션이 소유한 소켓의 SDP 후보를 반환한다.
     * @return UDP host candidate with the actual bound port / 실제 바인딩 포트를 포함한 UDP 호스트 후보 */
    public IceCandidate getLocalCandidate() {
        return IceCandidate.host(localAddress);
    }

    /** Returns the connection check state. / 연결 검사 상태를 반환한다.
     * @return latest state / 가장 최근 상태 */
    public State getState() {
        return state;
    }

    /** Returns the remote socket address after successful regular nomination. / 정규 지명이 성공한 뒤 원격 소켓 주소를 반환한다.
     * @return selected remote endpoint, or null if no pair has been selected / 선택한 원격 끝점. 쌍이 정해지지 않았으면 null */
    public synchronized InetSocketAddress getSelectedAddress() {
        return selected;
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

    /** Attaches the negotiated video stream before the selected path starts checking. / 선택 경로가 검사를 시작하기 전에 협상 영상 스트림을 연결한다.
     * @param video selected VP8 stream / 선택한 VP8 스트림 */
    synchronized void attachVideo(RtcVp8Transport video) {
        if (state != State.NEW || security == null || this.video != null) {
            throw new IllegalStateException("VP8 needs one new secure ICE route");
        }
        this.video = video;
    }

    /** Sends one VP8 packet after the selected route negotiates SRTP. / 선택 경로에서 SRTP를 협상한 뒤 VP8 패킷 하나를 보낸다.
     * @param plaintext complete VP8 RTP packet / 완전한 VP8 RTP 패킷
     * @throws IOException if selection, authentication or packet protection fails / 경로 선택, 인증 또는 패킷 보호에 실패할 때 */
    synchronized void sendVideo(byte[] plaintext) throws IOException {
        if (state != State.CONNECTED || video == null || !video.activate(security)) {
            throw new IOException("No authenticated VP8 path is selected");
        }
        sendProtected(video.protect(plaintext));
    }

    /** Sends a protected packet over the nominated tuple. / 지명한 주소 쌍으로 보호 패킷을 보낸다.
     * @param wire encoded protected bytes / 인코딩한 보호 바이트
     * @throws IOException if the selected path is unavailable / 선택 경로를 사용할 수 없으면 */
    synchronized void sendProtected(byte[] wire) throws IOException {
        if (state != State.CONNECTED || selected == null || security == null || !canTransmit()) {
            throw new IOException("No secure ICE route is selected");
        }
        socket.send(new DatagramPacket(wire, wire.length, selected));
    }

    /** Starts checks against a signaled host candidate on a background thread. / 백그라운드 스레드에서 시그널링한 호스트 후보의 검사를 시작한다.
     * @param remote remote credentials / 원격 인증 정보
     * @param peer remote numeric host endpoint / 원격 숫자 호스트 끝점
     * @param controlling whether this side performs regular nomination / 이쪽에서 정규 지명을 수행할지 여부 */
    public synchronized void start(IceCredentials remote, InetSocketAddress peer, boolean controlling) {
        if (!usable(peer)) {
            throw new IllegalArgumentException("An ICE host check needs a usable remote host address");
        }
        launch(remote, peer, controlling);
    }

    /** Waits for the first authenticated Binding request when the remote candidate was signaled by name. / 원격 후보가 이름으로 시그널링됐을 때 첫 인증 Binding 요청을 기다린다.
     * @param remote remote credentials / 원격 인증 정보
     * @param controlling whether this peer nominates the learned route / 이 피어가 학습 경로를 지명할지 여부 */
    synchronized void startPeerReflexive(IceCredentials remote, boolean controlling) {
        launch(remote, null, controlling);
    }

    /** Starts the sole worker for the known or yet-to-be-learned peer. / 알려졌거나 아직 학습해야 할 피어의 단일 작업을 시작한다.
     * @param remote remote short-term credentials / 원격 단기 인증 정보
     * @param peer known address or null to await an authenticated check / 알려진 주소 또는 인증 검사를 기다리려면 null
     * @param controlling whether the local peer nominates / 로컬 피어가 지명할지 여부 */
    private void launch(IceCredentials remote, InetSocketAddress peer, boolean controlling) {
        if (state != State.NEW) {
            throw new IllegalStateException("The ICE host connection has already been started or closed");
        }
        if (remote == null) {
            throw new IllegalArgumentException("Missing remote ICE credentials");
        }
        Thread thread = new Thread(new CheckExchange(remote, peer, controlling), "swingwebpanel-ice-" + localAddress.getPort());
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
                && peer.getAddress().getAddress().length == localAddress.getAddress().getAddress().length;
    }

    /** Closes the socket and wakes checking or connected receive work. / 소켓을 닫고 검사 또는 연결 수신 작업을 깨운다. */
    public void close() {
        finish(State.CLOSED);
    }

    /** Publishes a successful selection only while checks are still active. / 검사 중인 상태에서만 성공한 선택을 게시한다.
     * @param peer authenticated peer address / 인증한 피어 주소
     * @param fresh current consent for the same pair / 같은 후보 쌍의 현재 동의 */
    private synchronized void select(InetSocketAddress peer, IceConsent fresh) {
        if (state == State.CHECKING) {
            selected = peer;
            consent = fresh;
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
                            socket.send(new DatagramPacket(wire, wire.length, selected));
                        }
                    }
                }
            } catch (IOException e) {
                // 종료 알림을 보내지 못해도 로컬 소켓은 반드시 닫는다.
            } finally {
                if (video != null) {
                    video.close();
                }
                selected = null;
                consent = null;
                socket.close();
                state = next;
            }
        }
    }

    /** The sole receive loop for one candidate pair and its retransmissions. / 후보 쌍 하나와 재전송을 위한 단일 수신 루프. */
    private final class CheckExchange implements Runnable {
        /** The signaled remote credentials. / 시그널링한 원격 인증 정보. */
        private final IceCredentials remote;
        /** Known remote tuple or null before the first authenticated request. / 알려진 원격 끝점. 첫 인증 요청 전에는 null일 수 있다. */
        private InetSocketAddress peer;
        /** Current role for regular nomination. / 정규 지명의 현재 역할. */
        private boolean controlling;
        /** Unsigned role tiebreaker for the active checks. / 활성 검사의 부호 없는 역할 타이 브레이커. */
        private long tieBreaker = random.nextLong();
        /** ID of the outstanding request, or null after success. / 진행 중인 요청 ID. 성공 뒤에는 null. */
        private byte[] transaction;
        /** Wire bytes reused across transmissions of the same request. / 같은 요청의 재전송에 재사용하는 전송 바이트. */
        private byte[] request;
        /** Whether the outstanding request carries USE-CANDIDATE. / 대기 중인 요청이 USE-CANDIDATE를 담는지 여부. */
        private boolean nominating;
        /** Whether this peer's ordinary outgoing check was successful. / 이 피어의 일반 송신 검사가 성공했는지 여부. */
        private boolean validated;
        /** Whether an authenticated incoming nomination was observed. / 인증한 수신 지명을 관측했는지 여부. */
        private boolean nominated;
        /** Scheduled monotonic time of the next send. / 다음 송신의 예약 단조 시각. */
        private long retryAt;
        /** Retransmission interval, doubled after each send. / 송신마다 두 배로 증가하는 재전송 간격. */
        private long rtoMs;

        /** Captures the remote peer and role for this check. / 이번 검사의 원격 피어와 역할을 확보한다.
         * @param remote remote ICE credentials / 원격 ICE 인증 정보
         * @param peer candidate UDP address / 후보 UDP 주소
         * @param controlling local nomination role / 로컬 지명 역할 */
        CheckExchange(IceCredentials remote, InetSocketAddress peer, boolean controlling) {
            this.remote = remote;
            this.peer = peer;
            this.controlling = controlling;
        }

        /** Receives authenticated checks until failure or closure. / 실패하거나 닫힐 때까지 인증 검사를 수신한다. */
        public void run() {
            DatagramPacket datagram = new DatagramPacket(new byte[DATAGRAM_CAPACITY], DATAGRAM_CAPACITY);
            long started = System.nanoTime();
            try {
                socket.setSoTimeout(RECEIVE_TICK_MS);
                if (peer != null) {
                    beginTransaction(false, started);
                }
                while (state == State.CHECKING || state == State.CONNECTED) { // 연결 후에도 상대 검사의 재전송에 응답한다.
                    long now = System.nanoTime();
                    if (state == State.CHECKING && now - started >= TimeUnit.MILLISECONDS.toNanos(timeoutMs)) {
                        finish(State.FAILED);
                        return;
                    }
                    if (transaction != null && now - retryAt >= 0) { // 같은 트랜잭션은 원래 식별자와 전송 내용을 유지한다.
                        send(request);
                        retryAt = now + TimeUnit.MILLISECONDS.toNanos(rtoMs);
                        rtoMs = Math.min(MAX_RTO_MS, rtoMs * 2);
                    }
                    if (state == State.CONNECTED) {
                        IceConsent current = consent;
                        if (current == null || !current.permits(now)) {
                            finish(State.FAILED);
                            return;
                        }
                        byte[] renewal = current.poll(now);
                        if (renewal != null) {
                            send(renewal);
                        }
                        if (security != null) {
                            sendAll(security.tick());
                        }
                    }
                    datagram.setLength(DATAGRAM_CAPACITY);
                    try {
                        socket.receive(datagram);
                    } catch (SocketTimeoutException e) {
                        continue;
                    }
                    if (peer == null || peer.equals(datagram.getSocketAddress())) { // 상대를 인증한 뒤부터 정확한 주소와 포트만 허용한다.
                        handle(datagram);
                    }
                }
            } catch (IOException e) {
                // 닫힌 소켓 또는 네트워크 오류는 아래에서 상태와 자원을 정리한다.
            } finally {
                finish(State.FAILED);
            }
        }

        /** Handles STUN for a packet from the signaled peer. / 시그널링한 피어에서 온 패킷의 STUN을 처리한다.
         * @param packet source-checked datagram / 출발지를 확인한 데이터그램
         * @throws IOException if the owned socket fails / 소유한 소켓 오류 시 */
        private void handle(DatagramPacket packet) throws IOException {
            if (peer != null && packet.getLength() > 0 && security != null) {
                int first = packet.getData()[packet.getOffset()] & 0xff;
                if (first >= 20 && first <= 63) { // RFC 7983의 DTLS 범위는 STUN Binding 검사와 분리한다.
                    synchronized (IceHostConnection.this) { // 원격 종료 상태와 미디어·소켓 해제를 함께 게시한다.
                        if (state == State.CONNECTED) {
                            byte[] wire = Arrays.copyOfRange(packet.getData(), packet.getOffset(), packet.getOffset() + packet.getLength());
                            sendAll(security.receive(wire));
                            if ("closed".equals(security.state())) {
                                finish(State.CLOSED);
                            }
                        }
                    }
                    return;
                }
                if (first >= 128 && first <= 191) { // 선택한 DTLS 경로의 SRTP·SRTCP를 STUN과 분리한다.
                    if (state == State.CONNECTED && video != null && video.activate(security)) {
                        byte[] wire = Arrays.copyOfRange(packet.getData(), packet.getOffset(), packet.getOffset() + packet.getLength());
                        byte[] feedback = video.receive(wire, System.nanoTime());
                        if (feedback != null) {
                            sendProtected(feedback);
                        }
                    }
                    return;
                }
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
                    receiveCheck(incoming, (InetSocketAddress) packet.getSocketAddress());
                } else if (state == State.CONNECTED) {
                    byte[] response = IceBinding.answerConsent(message, local, remote, peer);
                    if (response != null) {
                        send(response);
                    }
                }
            } else if (transaction != null) {
                if (state == State.CHECKING && IceBinding.isRoleConflict(message, transaction, remote)) {
                    // 내 검사에 대한 인증된 487이면 역할과 타이 브레이커를 바꿔 새 요청을 보낸다.
                    changeRole(true, System.nanoTime());
                    return;
                }
                InetSocketAddress mapped = IceBinding.readSuccess(message, transaction, remote);
                if (localAddress.equals(mapped)) { // 이 단일 호스트 쌍의 매핑이 일치해야 검사를 성공으로 확정한다.
                    transaction = null;
                    request = null;
                    validated = true;
                    if (nominating) {
                        nominated = true;
                    } else if (controlling) {
                        beginTransaction(true, System.nanoTime());
                    }
                    selectIfReady();
                }
            } else if (state == State.CONNECTED) {
                IceConsent current = consent;
                if (current != null && current.receive(message, System.nanoTime())) {
                    finish(State.FAILED);
                }
            }
        }

        /** Authenticates the tuple, resolves role and answers a connectivity check. / 주소 쌍과 역할을 확정하고 연결 검사에 응답한다.
         * @param incoming authenticated request / 인증한 수신 요청
         * @param source actual UDP source / 실제 UDP 출발지
         * @throws IOException if the socket cannot send a response / 소켓이 응답을 보내지 못할 때 */
        private void receiveCheck(IceBinding.Request incoming, InetSocketAddress source) throws IOException {
            long now = System.nanoTime();
            if (peer == null) { // 인증된 출발지를 학습한 뒤 역할 충돌 응답도 이 끝점에 보낸다.
                if (!usable(source)) {
                    return;
                }
                peer = source;
                beginTransaction(false, now);
            }
            if (incoming.isControlling() == controlling) {
                long ours = tieBreaker ^ Long.MIN_VALUE;
                long theirs = incoming.getTieBreaker() ^ Long.MIN_VALUE;
                boolean switchRole = controlling ? ours < theirs : ours >= theirs;
                if (state != State.CHECKING || !switchRole) {
                    send(IceBinding.roleConflict(incoming, local));
                    return;
                }
                changeRole(false, now);
            }
            send(IceBinding.success(incoming, local, peer));
            if (!controlling && incoming.isNominated()) {
                nominated = true;
                selectIfReady();
            }
        }

        /** Changes role and invalidates transactions carrying the old role. / 역할을 바꾸고 이전 역할을 담은 트랜잭션을 무효화한다.
         * @param newTie whether the response requires a fresh tiebreaker / 응답이 새 타이 브레이커를 요구하는지 여부
         * @param now monotonic time in nanoseconds / 단조 시각(나노초) */
        private void changeRole(boolean newTie, long now) {
            controlling = !controlling;
            if (newTie) {
                tieBreaker = random.nextLong();
            }
            validated = false;
            nominated = false;
            beginTransaction(false, now);
        }

        /** Creates a fresh transaction for an ordinary or a separate nomination check. / 일반 검사 또는 별도의 지명 검사용 새 트랜잭션을 만든다.
         * @param nominate whether it carries USE-CANDIDATE / USE-CANDIDATE를 포함할지 여부
         * @param now current monotonic time / 현재 단조 시각 */
        private void beginTransaction(boolean nominate, long now) {
            transaction = new byte[StunMessage.TRANSACTION_ID_SIZE];
            random.nextBytes(transaction);
            request = IceBinding.request(transaction, local, remote, CHECK_PRIORITY, controlling, tieBreaker, nominate);
            nominating = nominate;
            retryAt = now;
            rtoMs = INITIAL_RTO_MS;
        }

        /** Publishes the selected pair after both local success and regular nomination. / 로컬 검사 성공과 정규 지명 뒤 선택한 쌍을 게시한다.
         * @throws IOException if DTLS cannot start / DTLS를 시작하지 못했을 때 */
        private void selectIfReady() throws IOException {
            if (validated && nominated && state == State.CHECKING) {
                select(peer, new IceConsent(local, remote, random, System.nanoTime()));
                if (state == State.CONNECTED && security != null) {
                    sendAll(security.start(peer));
                }
            }
        }

        /** Sends a DTLS flight on the chosen candidate's existing socket. / 선택 후보의 기존 소켓에서 DTLS 묶음을 보낸다.
         * @param packets DTLS record datagrams / DTLS 레코드 데이터그램
         * @throws IOException if the socket cannot send the flight / 소켓이 묶음을 송신할 수 없으면 */
        private void sendAll(byte[][] packets) throws IOException {
            for (byte[] wire : packets) { // 각 레코드의 데이터그램 경계를 유지한다.
                if (!canTransmit()) {
                    return;
                }
                send(wire);
            }
        }

        /** Sends bytes to the exact signaled endpoint. / 정확하게 시그널링한 끝점으로 바이트를 송신한다.
         * @param wire STUN bytes / STUN 바이트
         * @throws IOException if the endpoint cannot be reached via the socket / 소켓에서 끝점에 도달하지 못했을 때 */
        private void send(byte[] wire) throws IOException {
            socket.send(new DatagramPacket(wire, wire.length, peer));
        }
    }
}
