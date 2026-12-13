package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpInit.Parameter;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReceiver.Message;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpStateCookie.Binding;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpStreamResets.Result;

/**
 * SCTP association for a single established DTLS path. Run all calls on the path's owner.
 * / 연결된 단일 DTLS 경로의 SCTP 연관. 경로를 소유한 스레드에서 호출한다.
 */
public final class SctpAssociation {
    /** Connection setup and shutdown states. / 연결 설정과 종료 상태. */
    public static enum State {
        /** Ready to respond to a peer's INIT. / 상대 INIT에 응답할 준비가 된 상태. */
        IDLE,
        /** An INIT was sent and awaits INIT ACK. / INIT를 보내고 INIT ACK를 기다리는 상태. */
        COOKIE_WAIT,
        /** COOKIE ECHO was sent and awaits COOKIE ACK. / COOKIE ECHO를 보내고 COOKIE ACK를 기다리는 상태. */
        COOKIE_ECHOED,
        /** Association setup has completed. / 연관 설정을 완료한 상태. */
        ESTABLISHED,
        /** An upper-layer close is waiting for outstanding DATA. / 상위의 종료 요청에서 미확인 DATA를 기다리는 상태. */
        SHUTDOWN_PENDING,
        /** A peer's shutdown request is waiting for outstanding DATA. / 상대의 종료 요청에서 미확인 DATA를 기다리는 상태. */
        SHUTDOWN_RECEIVED,
        /** A graceful shutdown request was sent. / 정상 종료 요청을 보낸 상태. */
        SHUTDOWN_SENT,
        /** Waiting for the final shutdown confirmation. / 마지막 종료 확인을 기다리는 상태. */
        SHUTDOWN_ACK_SENT,
        /** The association ended after abort or retry exhaustion. / 중단 또는 재시도 한도 소진으로 연관이 종료된 상태. */
        FAILED,
        /** The association was closed. / 연관이 닫힌 상태. */
        CLOSED
    }

    /** Advertised receive capacity in bytes. / 알리는 수신 용량의 바이트 수. */
    private static final long RECEIVE_CAPACITY = 1024 * 1024;
    /** Default user message limit before the SDP limit is applied. / SDP 한도를 적용하기 전의 기본 사용자 메시지 제한. */
    private static final int MAXIMUM_MESSAGE = 65536;
    /** Requested number of streams per direction. / 방향별 요청 스트림 수. */
    private static final int STREAM_COUNT = 65535;
    /** Setup retransmission limit. / 초기화 재전송 한도. */
    private static final int RETRY_LIMIT = 8;
    /** Outbound shutdown retransmission limit. / 종료 재전송 한도. */
    private static final int SHUTDOWN_RETRY_LIMIT = 10;
    /** Initial RTO in milliseconds. / 최초 타임아웃(밀리초). */
    private static final long INITIAL_RTO = 1000;
    /** Upper bound on retry interval in milliseconds. / 재시도 간격 한도(밀리초). */
    private static final long MAX_RTO = 60000;
    /** SCTP operation error chunk type. / SCTP 동작 오류 청크 유형. */
    private static final int ERROR = 9;
    /** Error cause for an expired state cookie. / 만료된 상태 쿠키의 오류 원인. */
    private static final int STALE_COOKIE = 3;
    /** Association abort chunk type. / 연관 중단 청크 유형. */
    private static final int ABORT = 6;
    /** Graceful shutdown request chunk type. / 정상 종료 요청 청크 유형. */
    private static final int SHUTDOWN = 7;
    /** Shutdown acknowledgement chunk type. / 종료 승인 청크 유형. */
    private static final int SHUTDOWN_ACK = 8;
    /** Final shutdown confirmation chunk type. / 마지막 종료 확인 청크 유형. */
    private static final int SHUTDOWN_COMPLETE = 14;
    /** Indicates a reflected tag in ABORT or SHUTDOWN COMPLETE. / ABORT 또는 SHUTDOWN COMPLETE에서 반사 태그를 표시한다. */
    private static final int REFLECT_TAG = 1;
    /** Stream reconfiguration extension announced in the handshake. / 초기화에서 알리는 스트림 재구성 확장. */
    private static final Parameter RECONFIG_EXTENSION =
            new Parameter(SctpInit.SUPPORTED_EXTENSIONS, new byte[] { (byte) SctpReconfig.TYPE });
    /** Partial reliability parameter announced in the handshake. / 초기화에서 알리는 부분 신뢰 매개변수. */
    private static final Parameter FORWARD_TSN_EXTENSION = new Parameter(SctpInit.FORWARD_TSN_SUPPORTED, new byte[0]);
    /** Locally negotiated SCTP port. / 협상한 로컬 SCTP 포트. */
    private final int localPort;
    /** Peer's negotiated SCTP port. / 협상한 상대 SCTP 포트. */
    private final int peerPort;
    /** Tag, initial TSN and stream limits announced by this endpoint. / 이 피어가 알린 태그·최초 TSN과 스트림 한도. */
    private final SctpInit localInit;
    /** State cookie signer for this DTLS path. / 이 DTLS 경로의 상태 쿠키 서명기. */
    private final SctpStateCookie cookies;
    /** Local negotiated maximum received message size. / 협상한 로컬 최대 수신 메시지 크기. */
    private final int receiveLimit;
    /** Effective maximum message size accepted by the peer and send buffer. / 상대와 송신 버퍼가 허용하는 최대 메시지 크기. */
    private final int sendLimit;
    /** Whether SCTP uses a selected IPv6 path. / SCTP가 선택한 IPv6 경로를 쓰는지 여부. */
    private final boolean ipv6;
    /** Current setup state. / 현재 연결 설정 상태. */
    private State state = State.IDLE;
    /** Peer tag carried in outbound SCTP packet headers. / 송신 SCTP 패킷 헤더에 넣는 상대 태그. */
    private long peerTag;
    /** Initial peer TSN. / 상대 최초 TSN. */
    private long peerInitialTsn;
    /** Peer's receive window. / 상대의 수신 윈도. */
    private long peerCredit;
    /** Negotiated outgoing streams. / 협상한 송신 스트림 수. */
    private int outboundStreams;
    /** Negotiated incoming streams. / 협상한 수신 스트림 수. */
    private int inboundStreams;
    /** Most recent control datagram retained for retransmission. / 재전송을 위해 보관한 최근 제어 데이터그램. */
    private byte[] flight;
    /** Last flight emission time on the path's monotonic clock. / 경로의 단조 시계에서 마지막 전송 시각. */
    private long sentAt;
    /** Current retry wait in milliseconds. / 현재 재전송 대기 시간(밀리초). */
    private long rto;
    /** Retransmissions of the current flight. / 현재 데이터그램의 재전송 횟수. */
    private int retries;
    /** Established association send window. / 연결된 연관의 송신 윈도. */
    private SctpSender sender;
    /** Established association receive window. / 연결된 연관의 수신 윈도. */
    private SctpReceiver receiver;
    /** Optional discovery state of the authenticated path. / 인증 경로의 선택 크기 탐색 상태. */
    private SctpPathMtu pathMtu;
    /** Peer announced support for stream reset. / 상대가 스트림 재설정을 지원한다고 알렸는지 여부. */
    private boolean peerReconfig;
    /** Whether the peer accepted the partial reliability extension. / 상대가 부분 신뢰 확장을 수락했는지 여부. */
    private boolean peerForwardTsn;
    /** Negotiated stream-reset state, if supported by both endpoints. / 양쪽이 지원하면 협상하는 스트림 재설정 상태. */
    private SctpStreamResets resets;
    /** Reset notifications waiting for the data-channel processing turn. / 데이터 채널 처리 작업을 기다리는 재설정 통지. */
    private final List<Result> resetResults = new ArrayList<Result>();

    /** Allocates local state without sending any datagrams. / 데이터그램을 보내지 않고 로컬 상태를 만든다.
     * @param localPort negotiated local port / 협상한 로컬 포트
     * @param peerPort negotiated peer port / 협상한 상대 포트
     * @param random random source for per-association tags and keys / 연관별 태그와 키의 난수 공급원 */
    public SctpAssociation(int localPort, int peerPort, SecureRandom random) {
        this(localPort, peerPort, MAXIMUM_MESSAGE, MAXIMUM_MESSAGE, random);
    }

    /** Creates state with the negotiated SDP message limits. / 협상한 SDP 메시지 한도로 상태를 만든다.
     * @param localPort negotiated local port / 협상한 로컬 포트
     * @param peerPort negotiated peer port / 협상한 상대 포트
     * @param receiveLimit effective receive message limit / 실제 수신 메시지 한도
     * @param sendLimit effective send message limit / 실제 송신 메시지 한도
     * @param random random source / 난수 공급원 */
    SctpAssociation(int localPort, int peerPort, int receiveLimit, int sendLimit, SecureRandom random) {
        this(localPort, peerPort, receiveLimit, sendLimit, random, false);
    }

    /** Creates state with negotiated limits and the selected address family. / 협상 한도와 선택 주소군으로 상태를 만든다.
     * @param localPort negotiated local port / 협상한 로컬 포트
     * @param peerPort negotiated peer port / 협상한 상대 포트
     * @param receiveLimit effective receive message limit / 실제 수신 메시지 한도
     * @param sendLimit effective send message limit / 실제 송신 메시지 한도
     * @param random random source / 난수 공급원
     * @param ipv6 whether the route uses IPv6 / IPv6 경로인지 여부 */
    SctpAssociation(int localPort, int peerPort, int receiveLimit, int sendLimit, SecureRandom random, boolean ipv6) {
        if (localPort < 1 || localPort > 65535 || peerPort < 1 || peerPort > 65535 || random == null
                || receiveLimit < 1 || receiveLimit > RECEIVE_CAPACITY || sendLimit < 1 || sendLimit > RECEIVE_CAPACITY) {
            throw new IllegalArgumentException("Invalid SCTP association parameters");
        }
        this.localPort = localPort;
        this.peerPort = peerPort;
        this.receiveLimit = receiveLimit;
        this.sendLimit = sendLimit;
        this.ipv6 = ipv6;
        int tag;
        // 0은 INIT 헤더에 예약되어 있으므로 초기화 태그에 쓰지 않는다.
        do {
            tag = random.nextInt();
        } while (tag == 0);
        this.localInit = new SctpInit(SctpInit.INIT, tag & 0xffffffffL, RECEIVE_CAPACITY, STREAM_COUNT, STREAM_COUNT,
                random.nextInt() & 0xffffffffL, Arrays.asList(RECONFIG_EXTENSION, FORWARD_TSN_EXTENSION));
        byte[] key = new byte[32];
        random.nextBytes(key);
        this.cookies = new SctpStateCookie(key);
        Arrays.fill(key, (byte) 0);
    }

    /** Enables datagram sizing for an authenticated DTLS owner. / 인증 DTLS 소유자에 데이터그램 크기 탐색을 연결한다.
     * @param random secure source for probe nonces / 탐색 nonce의 안전한 난수원 */
    void enablePathProbes(SecureRandom random) {
        if (state != State.IDLE) {
            throw new IllegalStateException("SCTP path probes must be configured before opening");
        }
        pathMtu = new SctpPathMtu(random);
    }

    /** Returns the latest SCTP packet budget without DTLS overhead. / DTLS 오버헤드 전 최신 SCTP 패킷 한도를 반환한다.
     * @return complete SCTP packet bytes / 전체 SCTP 패킷 바이트 */
    int packetSize() {
        return pathMtu == null ? SctpPathMtu.BASE : pathMtu.packetSize();
    }

    /** Starts SCTP on the established DTLS path. / 연결된 DTLS 경로에서 SCTP를 시작한다.
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return outgoing INIT or null when setup already started / 전송할 INIT, 이미 설정을 시작했으면 null */
    public byte[] start(long now) {
        if (state != State.IDLE) {
            return null;
        }
        state = State.COOKIE_WAIT;
        return remember(packet(0, localInit.encode()), now);
    }

    /** Retransmits an outstanding control datagram when due. / 타임아웃된 제어 데이터그램을 재전송한다.
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return outgoing datagram, or null if none is due / 보낼 데이터그램, 없으면 null */
    public byte[] poll(long now) {
        if (flight == null) {
            return pollData(now);
        }
        if (now - sentAt < rto) {
            return null;
        }
        // 전송 응답을 끝까지 받지 못하면 저장한 패킷을 지우고 설정을 종료한다.
        int limit = state == State.SHUTDOWN_SENT || state == State.SHUTDOWN_ACK_SENT ? SHUTDOWN_RETRY_LIMIT : RETRY_LIMIT;
        if (retries == limit) {
            finish(State.FAILED);
            return null;
        }
        retries++;
        sentAt = now;
        rto = Math.min(MAX_RTO, rto * 2);
        return flight.clone();
    }

    /** Queues one user message on an open stream. / 열린 스트림에 사용자 메시지 하나를 예약한다.
     * @param stream outgoing stream / 송신 스트림
     * @param sequence message sequence on the stream / 스트림 내 메시지 순번
     * @param protocol payload protocol identifier / 페이로드 프로토콜 식별자
     * @param unordered whether the stream's ordering is disabled / 스트림 순서를 적용하지 않는지 여부
     * @param payload nonempty message bytes / 비어 있지 않은 메시지 바이트
     * @return whether the association accepted the complete message / 연관이 메시지 전체를 수락했는지 여부 */
    boolean send(int stream, int sequence, long protocol, boolean unordered, byte[] payload) {
        return send(stream, sequence, protocol, unordered, payload, -1, -1, 0);
    }

    /** Queues a message under the association's negotiated reliability policy. / 연관에서 협상한 신뢰 정책으로 메시지를 예약한다.
     * @param stream outgoing stream / 송신 스트림
     * @param sequence message sequence on the stream / 스트림 내 메시지 순번
     * @param protocol payload protocol identifier / 페이로드 프로토콜 식별자
     * @param unordered whether the stream's ordering is disabled / 스트림 순서를 적용하지 않는지 여부
     * @param payload nonempty message bytes / 비어 있지 않은 메시지 바이트
     * @param lifetime optional message lifetime in milliseconds, or minus one / 밀리초 단위 선택 메시지 수명 또는 -1
     * @param retransmits optional retry limit, or minus one / 선택 재시도 한도 또는 -1
     * @param now monotonic queue time / 단조 예약 시각
     * @return whether a complete message was queued / 완전한 메시지를 예약했는지 여부 */
    boolean send(int stream, int sequence, long protocol, boolean unordered, byte[] payload, long lifetime, long retransmits, long now) {
        if (state != State.ESTABLISHED || stream < 0 || stream >= outboundStreams) {
            return false;
        }
        if ((lifetime >= 0 || retransmits >= 0) && !peerForwardTsn) {
            return false;
        }
        return sender.offer(stream, sequence, protocol, unordered, payload, lifetime, retransmits, now);
    }

    /** Reports support promised by both endpoints during association setup. / 연관 설정에서 양쪽이 합의한 지원 여부를 반환한다.
     * @return whether FORWARD TSN can be sent and received / FORWARD TSN 송수신 가능 여부 */
    boolean supportsPartialReliability() {
        return peerForwardTsn;
    }

    /** Queues an outgoing stream reset on the negotiated extension. / 협상한 확장으로 송신 스트림 재설정을 예약한다.
     * @param stream selected outgoing stream / 선택한 송신 스트림
     * @return true if the reset was queued / 재설정을 예약했으면 true */
    boolean resetStream(int stream) {
        if (resets == null || state != State.ESTABLISHED || stream < 0 || stream >= outboundStreams) {
            return false;
        }
        resets.request(stream);
        return true;
    }

    /** Drains stream reset notifications. / 스트림 재설정 통지를 가져온다.
     * @return completed outgoing and incoming reset results / 완료한 송신 및 수신 재설정 결과 */
    List<Result> drainResets() {
        List<Result> results = new ArrayList<Result>(resetResults);
        resetResults.clear();
        return results;
    }

    /** Counts unsent application bytes belonging to a stream. / 스트림에 속한 미송신 응용 바이트를 센다.
     * @param stream outgoing stream ID / 송신 스트림 ID
     * @return queued user bytes / 대기 사용자 바이트 수 */
    int pendingUserBytes(int stream) {
        return sender == null ? 0 : sender.pendingUserBytes(stream);
    }

    /** Handles one authenticated DTLS application datagram. / 인증한 DTLS 응용 데이터그램 하나를 처리한다.
     * @param wire SCTP datagram / SCTP 데이터그램
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return SCTP control reply if any / 보낼 SCTP 제어 응답, 없으면 null */
    public byte[] receive(byte[] wire, long now) {
        return receive(wire, now, new ArrayList<Message>());
    }

    /** Handles a datagram and yields completed user messages. / 데이터그램을 처리하고 완료된 사용자 메시지를 제공한다.
     * @param wire SCTP datagram / SCTP 데이터그램
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @param completed recipient for completed messages / 완료 메시지의 대상
     * @return SCTP control reply if any / 보낼 SCTP 제어 응답, 없으면 null */
    byte[] receive(byte[] wire, long now, List<Message> completed) {
        if (wire == null || state == State.FAILED) {
            return null;
        }
        try {
            SctpPacket input = SctpPacket.parse(wire, 0, wire.length);
            if (input.getDestinationPort() != localPort || input.getSourcePort() != peerPort) {
                return null;
            }
            Chunk first = input.getChunks().get(0);
            if (first.getType() == SctpInit.INIT) { // INIT 헤더의 검증 태그는 공통 프레이밍에서 이미 0을 확인했다.
                if (state == State.SHUTDOWN_ACK_SENT) {
                    return flight.clone();
                }
                return state == State.CLOSED ? null : receiveInit(first, now);
            }
            if (!hasExpectedTag(input, first)) {
                return null;
            }
            int type = first.getType();
            if (type == SHUTDOWN || type == SHUTDOWN_ACK || type == SHUTDOWN_COMPLETE || type == ABORT) {
                return receiveShutdown(input, first, now);
            }
            if (state == State.CLOSED || state == State.SHUTDOWN_ACK_SENT) {
                return null;
            }
            if (first.getType() == SctpInit.INIT_ACK && state == State.COOKIE_WAIT) {
                return receiveInitAck(first, now);
            }
            int from = 0;
            byte[] reply = null;
            if (first.getType() == SctpInit.COOKIE_ECHO) {
                reply = receiveEcho(input, first, now);
                if (reply == null || !canReceiveData()) {
                    return reply;
                }
                from = 1;
            }
            if (first.getType() == SctpInit.COOKIE_ACK && state == State.COOKIE_ECHOED) {
                SctpInit.checkCookieAck(first);
                establish();
                from = 1;
            }
            // COOKIE ACK 직후 또는 COOKIE ECHO에 묶인 DATA도 동일한 수신 윈도로 처리한다.
            if (canReceiveData() && from < input.getChunks().size()) {
                return receiveData(input, from, reply, completed, now);
            }
            return reply;
        } catch (IllegalArgumentException malformed) {
            // 인증된 DTLS 내부라도 손상된 SCTP 제어 패킷은 상태를 변경하지 않는다.
            return null;
        }
    }

    /** Begins graceful shutdown after outgoing data has drained. / 송신 데이터의 전달이 끝나면 정상 종료를 시작한다.
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return outgoing shutdown packet or null / 송신할 종료 패킷 또는 null */
    public byte[] close(long now) {
        if (state == State.ESTABLISHED) {
            state = State.SHUTDOWN_PENDING;
            return sender.isDrained() ? pollData(now) : null;
        }
        if (state == State.IDLE || state == State.COOKIE_WAIT || state == State.COOKIE_ECHOED) {
            finish(State.CLOSED);
        }
        return null;
    }

    /** Releases control retries when the authenticated transport closes. / 인증한 전송 경로가 닫히면 제어 재시도를 해제한다. */
    public void transportClosed() {
        if (state != State.FAILED) {
            finish(State.CLOSED);
        }
    }

    /** Returns the association's current state. / 연관의 현재 상태를 반환한다.
     * @return current state / 현재 상태 */
    public State getState() {
        return state;
    }

    /** Returns the peer's starting TSN after initial negotiation. / 초기 협상으로 확보한 상대 최초 TSN을 반환한다.
     * @return starting TSN / 최초 TSN */
    long getPeerInitialTsn() {
        return peerInitialTsn;
    }

    /** Returns the peer's initial receive window. / 상대의 초기 수신 윈도를 반환한다.
     * @return receive capacity / 수신 용량 */
    long getPeerCredit() {
        return peerCredit;
    }

    /** Returns the negotiated number of outgoing streams. / 협상된 송신 스트림 수를 반환한다.
     * @return outgoing stream count / 송신 스트림 수 */
    int getOutboundStreams() {
        return outboundStreams;
    }

    /** Returns the negotiated number of incoming streams. / 협상된 수신 스트림 수를 반환한다.
     * @return incoming stream count / 수신 스트림 수 */
    int getInboundStreams() {
        return inboundStreams;
    }

    /** Generates INIT ACK without advancing a pending active opening. / 진행 중인 능동 연결 상태를 그대로 두고 INIT ACK를 만든다.
     * @param chunk incoming INIT / 수신 INIT
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return INIT ACK, or null if already connected / INIT ACK, 이미 연결됐으면 null */
    private byte[] receiveInit(Chunk chunk, long now) {
        if (receiver != null) {
            return null;
        }
        SctpInit init = readInit(chunk);
        int outbound = Math.min(localInit.outgoingStreams, init.incomingStreams);
        int inbound = Math.min(localInit.incomingStreams, init.outgoingStreams);
        byte[] cookie = cookies.issue(localPort, peerPort, localInit.tag, localInit.initialTsn, init, outbound, inbound, now);
        List<Parameter> parameters = new ArrayList<Parameter>();
        parameters.add(new Parameter(SctpInit.STATE_COOKIE, cookie));
        parameters.add(RECONFIG_EXTENSION);
        if (init.forwardTsnSupported) {
            parameters.add(FORWARD_TSN_EXTENSION);
        }
        SctpInit ack = new SctpInit(SctpInit.INIT_ACK, localInit.tag, localInit.receiveCredit, outbound, inbound, localInit.initialTsn, parameters);
        return packet(init.tag, ack.encode());
    }

    /** Starts the cookie echo flight. / 쿠키 응답 데이터그램 전송을 시작한다.
     * @param chunk incoming INIT ACK / 수신 INIT ACK
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return COOKIE ECHO datagram / COOKIE ECHO 데이터그램 */
    private byte[] receiveInitAck(Chunk chunk, long now) {
        SctpInit init = readInit(chunk);
        byte[] echo = packet(init.tag, init.echo());
        applyPeer(init.tag, init.initialTsn, init.receiveCredit, Math.min(localInit.outgoingStreams, init.incomingStreams),
                Math.min(localInit.incomingStreams, init.outgoingStreams), init.supports(SctpReconfig.TYPE), init.forwardTsnSupported);
        state = State.COOKIE_ECHOED;
        return remember(echo, now);
    }

    /** Answers a valid COOKIE ECHO and resolves simultaneous initiation. / 유효한 COOKIE ECHO에 응답하고 동시 시작을 해소한다.
     * @param input SCTP packet carrying the echo / 쿠키 응답을 담은 SCTP 패킷
     * @param chunk first COOKIE ECHO chunk / 첫 COOKIE ECHO 청크
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return COOKIE ACK or stale-cookie error, or null to discard / COOKIE ACK 또는 만료 오류, 버리면 null */
    private byte[] receiveEcho(SctpPacket input, Chunk chunk, long now) {
        Binding binding = cookies.verify(SctpInit.readEcho(chunk), input, now);
        if (binding == null) {
            return null;
        }
        if (receiver != null) { // ACK 유실 때문에 동등한 쿠키가 다시 오면 새 연결을 만들지 않고 ACK만 다시 보낸다.
            return binding.peerTag == peerTag ? packet(peerTag, SctpInit.acknowledgeCookie()) : null;
        }
        long stale = binding.stalenessMicros();
        if (stale != 0 && binding.peerTag != peerTag) {
            byte[] cause = ByteBuffer.allocate(8).putShort((short) STALE_COOKIE).putShort((short) 8).putInt((int) stale).array();
            return packet(binding.peerTag, Chunk.of(ERROR, 0, cause));
        }
        applyPeer(binding.peerTag, binding.peerTsn, binding.peerCredit, binding.outbound, binding.inbound,
                binding.peerReconfig, binding.peerForwardTsn);
        establish();
        return packet(peerTag, SctpInit.acknowledgeCookie());
    }

    /** Returns whether this state permits receiving DATA and SACK. / 현재 상태에 DATA와 SACK을 받을 수 있는지 반환한다.
     * @return true while receive buffers are open / 수신 버퍼가 열려 있으면 true */
    private boolean canReceiveData() {
        return receiver != null && state != State.SHUTDOWN_ACK_SENT;
    }

    /** Emits one DATA or starts the shutdown flight after acknowledgements drain the queue. / DATA 하나를 보내거나 확인이 모두 끝나면 종료를 시작한다.
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return outgoing DATA or control datagram / 송신 DATA 또는 제어 데이터그램 */
    private byte[] pollData(long now) {
        if (sender == null) {
            return null;
        }
        if (sender.isDrained()) {
            if (state == State.SHUTDOWN_PENDING) {
                state = State.SHUTDOWN_SENT;
                return remember(packet(peerTag, shutdownChunk()), now);
            }
            if (state == State.SHUTDOWN_RECEIVED) {
                return startShutdownAck(now);
            }
        }
        if (resets != null && state == State.ESTABLISHED) {
            int previousResets = resetResults.size();
            Chunk reset = resets.poll(sender.getLastAssignedTsn(), receiver.getCumulativeTsn(), now, resetResults);
            applyIncomingResets(previousResets);
            if (reset != null) {
                return packet(peerTag, reset);
            }
        }
        if (pathMtu != null && state == State.ESTABLISHED) {
            List<Chunk> probe = pathMtu.poll(now);
            if (!probe.isEmpty()) {
                return SctpPacket.encode(localPort, peerPort, peerTag, probe);
            }
        }
        SctpForwardTsn forward = peerForwardTsn ? sender.pollForward(now) : null;
        SctpData data = forward == null && !sender.isFailed() ? sender.poll(now) : null;
        if (sender.isFailed()) {
            byte[] abort = packet(peerTag, emptyControl(ABORT, 0));
            finish(State.FAILED);
            return abort;
        }
        return forward != null ? packet(peerTag, forward.encode()) : data == null ? null : packet(peerTag, data.encode());
    }

    /** Reads bundled DATA and SACK chunks and prepares one acknowledgement. / 묶여 온 DATA와 SACK을 읽고 확인 응답 하나를 구성한다.
     * @param input parsed datagram / 해석한 데이터그램
     * @param from first unprocessed chunk index / 처리할 첫 청크 색인
     * @param reply existing control response or null / 기존 제어 응답 또는 null
     * @param completed destination for received messages / 수신 메시지 대상
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return current response or a bundled SACK / 기존 응답 또는 SACK을 묶은 응답 */
    private byte[] receiveData(SctpPacket input, int from, byte[] reply, List<Message> completed, long now) {
        boolean acknowledge = false;
        List<Chunk> chunks = input.getChunks();
        Chunk resetReply = null;
        Chunk errorReply = null;
        Chunk heartbeatReply = null;
        // 번들의 청크는 응답이나 데이터 종류에 따라 순서대로 적용한다.
        for (int i = from; i < chunks.size(); i++) {
            Chunk chunk = chunks.get(i);
            int type = chunk.getType();
            if (type == SctpData.TYPE) {
                SctpData data = SctpData.parse(chunk);
                try {
                    receiver.receive(data, completed);
                } catch (IllegalArgumentException invalidMessage) {
                    byte[] abort = packet(peerTag, emptyControl(ABORT, 0));
                    finish(State.FAILED);
                    return abort;
                }
                acknowledge = true;
            } else if (type == SctpForwardTsn.TYPE) {
                if (peerForwardTsn) {
                    SctpForwardTsn forward = SctpForwardTsn.parse(chunk);
                    for (SctpForwardTsn.Entry entry : forward.getStreams()) { // 협상하지 않은 스트림의 순번 변경을 거부한다.
                        if (entry.id >= inboundStreams) {
                            throw new IllegalArgumentException("Unnegotiated SCTP stream in FORWARD TSN");
                        }
                    }
                    receiver.forward(forward, completed);
                    acknowledge = true;
                } else {
                    errorReply = unknownForward(chunk);
                }
            } else if (type == SctpPathMtu.HEARTBEAT) {
                heartbeatReply = SctpPathMtu.reply(chunk);
            } else if (type == SctpPathMtu.HEARTBEAT_ACK && pathMtu != null) {
                pathMtu.acknowledge(chunk, now);
                sender.setPacketSize(pathMtu.packetSize());
            } else if (type == SctpSack.TYPE) {
                sender.acknowledge(SctpSack.parse(chunk), now);
            } else if (type == SctpReconfig.TYPE && resets != null) {
                int previousResets = resetResults.size();
                resetReply = resets.receive(chunk, receiver.getCumulativeTsn(), now, resetResults);
                applyIncomingResets(previousResets);
            } else if (type == ABORT) { // ABORT 이후의 청크는 처리하지 않는다.
                finish(State.FAILED);
                return null;
            } else if (type == SHUTDOWN) {
                return receiveShutdown(input, chunk, now);
            } else if ((type & 0x80) == 0) {
                break;
            }
        }
        if (!acknowledge && resetReply == null && errorReply == null && heartbeatReply == null) {
            return reply;
        }
        if (state == State.SHUTDOWN_SENT) {
            return remember(SctpPacket.encode(localPort, peerPort, peerTag,
                    Arrays.asList(shutdownChunk(), receiver.acknowledge().encode())), now);
        }
        List<Chunk> response = reply == null ? new ArrayList<Chunk>()
                : new ArrayList<Chunk>(SctpPacket.parse(reply, 0, reply.length).getChunks());
        if (resetReply != null) {
            response.add(resetReply);
        }
        if (errorReply != null) {
            response.add(errorReply);
        }
        if (heartbeatReply != null) {
            response.add(heartbeatReply);
        }
        if (acknowledge) {
            response.add(receiver.acknowledge().encode());
        }
        return SctpPacket.encode(localPort, peerPort, peerTag, response);
    }

    /** Reports an unnegotiated FORWARD TSN with SCTP cause code six. / 협상하지 않은 FORWARD TSN을 SCTP 원인 코드 6으로 보고한다.
     * @param chunk incoming unnegotiated control / 수신한 미협상 제어 청크
     * @return operation error or null for a chunk larger than a control datagram / 동작 오류. 제어 데이터그램보다 크면 null */
    private static Chunk unknownForward(Chunk chunk) {
        byte[] value = chunk.getValue();
        if (value.length > SctpSender.FRAGMENT_SIZE - 8) {
            return null;
        }
        ByteBuffer cause = ByteBuffer.allocate(8 + value.length);
        cause.putShort((short) 6).putShort((short) (8 + value.length));
        cause.put((byte) chunk.getType()).put((byte) chunk.getFlags()).putShort((short) (4 + value.length)).put(value);
        return Chunk.of(ERROR, 0, cause.array());
    }

    /** Applies newly completed incoming reset results before acknowledging the peer. / 상대에게 응답하기 전에 새 수신 재설정 완료를 적용한다.
     * @param from first result added by this operation / 이 작업에서 추가한 첫 결과 */
    private void applyIncomingResets(int from) {
        for (int i = from; i < resetResults.size(); i++) { // 이 작업에 새로 추가된 완료에만 SSN 재설정을 적용한다.
            SctpStreamResets.Result result = resetResults.get(i);
            if (result.incoming && result.success) {
                receiver.resetStreams(result.streams);
            }
        }
    }

    /** Checks local tags and the reflected-tag exceptions for terminal chunks. / 로컬 태그와 종료 청크의 반사 태그 예외를 확인한다.
     * @param input parsed SCTP packet / 해석한 SCTP 패킷
     * @param chunk first chunk / 첫 청크
     * @return whether the header has an expected tag / 예상한 헤더 태그인지 여부 */
    private boolean hasExpectedTag(SctpPacket input, Chunk chunk) {
        int type = chunk.getType();
        boolean reflected = (type == ABORT || type == SHUTDOWN_COMPLETE) && (chunk.getFlags() & REFLECT_TAG) != 0;
        return reflected ? peerTag != 0 && input.getVerificationTag() == peerTag : input.getVerificationTag() == localInit.tag;
    }

    /** Applies a terminal control chunk and sends the next shutdown flight. / 종료 제어 청크를 적용하고 다음 종료 데이터그램을 보낸다.
     * @param input parsed SCTP packet / 해석한 SCTP 패킷
     * @param chunk control chunk / 제어 청크
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return next outgoing packet or null / 다음 송신 패킷 또는 null */
    private byte[] receiveShutdown(SctpPacket input, Chunk chunk, long now) {
        switch (chunk.getType()) {
        case ABORT:
            if (state != State.IDLE && state != State.CLOSED) {
                finish(State.FAILED);
            }
            return null;
        case SHUTDOWN:
            byte[] value = chunk.getValue();
            if (value.length != 4) {
                return null;
            }
            if (state == State.ESTABLISHED || state == State.SHUTDOWN_PENDING || state == State.SHUTDOWN_SENT
                    || state == State.SHUTDOWN_RECEIVED) {
                sender.acknowledgeShutdown(ByteBuffer.wrap(value).getInt() & 0xffffffffL);
                if (sender.isDrained()) {
                    return startShutdownAck(now);
                }
                state = State.SHUTDOWN_RECEIVED;
            }
            return state == State.SHUTDOWN_ACK_SENT ? flight.clone() : null;
        case SHUTDOWN_ACK:
            if (chunk.getValue().length != 0) {
                return null;
            }
            if (state == State.SHUTDOWN_SENT || state == State.SHUTDOWN_ACK_SENT) {
                byte[] complete = packet(peerTag, emptyControl(SHUTDOWN_COMPLETE, 0));
                finish(State.CLOSED);
                return complete;
            }
            // 상대가 마지막 확인을 받지 못해 보낸 ACK에는 반사 태그로 답한다.
            if (state == State.CLOSED || state == State.COOKIE_WAIT || state == State.COOKIE_ECHOED) {
                return packet(input.getVerificationTag(), emptyControl(SHUTDOWN_COMPLETE, REFLECT_TAG));
            }
            return null;
        case SHUTDOWN_COMPLETE:
            if (state == State.SHUTDOWN_ACK_SENT && chunk.getValue().length == 0) {
                finish(State.CLOSED);
            }
            return null;
        default:
            return null;
        }
    }

    /** Prepares a new cumulative SHUTDOWN request. / 갱신한 누적 SHUTDOWN 요청을 구성한다.
     * @return shutdown chunk / 종료 청크 */
    private Chunk shutdownChunk() {
        byte[] value = ByteBuffer.allocate(4).putInt((int) receiver.getCumulativeTsn()).array();
        return Chunk.of(SHUTDOWN, 0, value);
    }

    /** Starts the shutdown-acknowledgement flight. / 종료 승인 데이터그램 전송을 시작한다.
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return outgoing SHUTDOWN ACK / 송신할 SHUTDOWN ACK */
    private byte[] startShutdownAck(long now) {
        state = State.SHUTDOWN_ACK_SENT;
        return remember(packet(peerTag, emptyControl(SHUTDOWN_ACK, 0)), now);
    }

    /** Makes a control chunk with no value bytes. / 값이 없는 제어 청크를 만든다.
     * @param type control chunk type / 제어 청크 유형
     * @param flags control flags / 제어 플래그
     * @return empty control chunk / 값이 빈 제어 청크 */
    private static Chunk emptyControl(int type, int flags) {
        return Chunk.of(type, flags, new byte[0]);
    }

    /** Parses initiation values allowed for SCTP over DTLS. / DTLS 위 SCTP가 허용하는 초기화 값을 읽는다.
     * @param chunk INIT or INIT ACK chunk / INIT 또는 INIT ACK 청크
     * @return supported initiation fields / 지원하는 초기화 필드 */
    private static SctpInit readInit(Chunk chunk) {
        SctpInit init = SctpInit.parse(chunk);
        // DTLS 위의 연관에는 SCTP 계층의 네트워크 주소를 연결하지 않는다.
        for (Parameter parameter : init.parameters) {
            if (parameter.type == 5 || parameter.type == 6 || parameter.type == 11
                    || (parameter.type == 12 && init.type == SctpInit.INIT)) {
                throw new IllegalArgumentException("SCTP over DTLS has no address parameters");
            }
        }
        return init;
    }

    /** Commits the negotiated peer information. / 협상한 상대 정보를 확정한다.
     * @param tag peer verification tag / 상대 검증 태그
     * @param tsn peer first TSN / 상대 최초 TSN
     * @param credit peer initial credit / 상대 초기 수신 윈도
     * @param outbound outgoing stream count / 송신 스트림 수
     * @param inbound incoming stream count / 수신 스트림 수
     * @param reconfig whether stream reset is supported / 스트림 재설정 지원 여부
     * @param forwardTsn whether the peer supports partial reliability / 상대의 부분 신뢰 지원 여부 */
    private void applyPeer(long tag, long tsn, long credit, int outbound, int inbound, boolean reconfig, boolean forwardTsn) {
        this.peerTag = tag;
        this.peerInitialTsn = tsn;
        this.peerCredit = credit;
        this.outboundStreams = outbound;
        this.inboundStreams = inbound;
        this.peerReconfig = reconfig;
        this.peerForwardTsn = forwardTsn;
    }

    /** Stops the opening timer and establishes the association. / 설정 타이머를 끄고 연관을 연결 상태로 바꾼다. */
    private void establish() {
        state = State.ESTABLISHED;
        flight = null;
        receiver = new SctpReceiver(peerInitialTsn, (int) RECEIVE_CAPACITY, receiveLimit);
        sender = new SctpSender(localInit.initialTsn, peerCredit, sendLimit, (int) RECEIVE_CAPACITY, ipv6, pathMtu);
        if (peerReconfig) {
            resets = new SctpStreamResets(localInit.initialTsn, peerInitialTsn, inboundStreams);
        }
    }

    /** Clears the pending flight and records the terminal state. / 대기한 데이터그램을 비우고 종료 상태를 기록한다.
     * @param terminal closed or failed state / 닫힘 또는 실패 상태 */
    private void finish(State terminal) {
        state = terminal;
        flight = null;
        receiver = null;
        sender = null;
        resets = null;
        peerForwardTsn = false;
    }

    /** Remembers a setup datagram for retransmission. / 초기화 데이터그램을 재전송용으로 보관한다.
     * @param outgoing outgoing datagram / 송신 데이터그램
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return independent outgoing datagram / 송신 데이터그램의 복사본 */
    private byte[] remember(byte[] outgoing, long now) {
        flight = outgoing;
        rto = INITIAL_RTO;
        retries = 0;
        sentAt = now;
        return outgoing.clone();
    }

    /** Encodes a control datagram with one chunk. / 청크 하나를 담은 제어 데이터그램을 인코딩한다.
     * @param tag header verification tag / 헤더 검증 태그
     * @param chunk control chunk / 제어 청크
     * @return encoded packet / 인코딩한 패킷 */
    private byte[] packet(long tag, Chunk chunk) {
        return SctpPacket.encode(localPort, peerPort, tag, Collections.singletonList(chunk));
    }
}
