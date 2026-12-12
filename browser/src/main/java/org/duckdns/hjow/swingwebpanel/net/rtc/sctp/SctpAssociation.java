package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Collections;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpInit.Parameter;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpStateCookie.Binding;

/**
 * SCTP association for a single established DTLS path. Run all calls on the path's owner.
 * / 연결된 단일 DTLS 경로의 SCTP 연관. 경로를 소유한 스레드에서 호출한다.
 */
public final class SctpAssociation {
    /** Connection setup states. / 연결 설정 상태. */
    public static enum State {
        /** Ready to respond to a peer's INIT. / 상대 INIT에 응답할 준비가 된 상태. */
        IDLE,
        /** An INIT was sent and awaits INIT ACK. / INIT를 보내고 INIT ACK를 기다리는 상태. */
        COOKIE_WAIT,
        /** COOKIE ECHO was sent and awaits COOKIE ACK. / COOKIE ECHO를 보내고 COOKIE ACK를 기다리는 상태. */
        COOKIE_ECHOED,
        /** Association setup has completed. / 연관 설정을 완료한 상태. */
        ESTABLISHED,
        /** Initialization failed after the retry limit. / 재시도 한도 뒤 초기화에 실패한 상태. */
        FAILED
    }

    /** Advertised receive capacity in bytes. / 알리는 수신 용량의 바이트 수. */
    private static final long RECEIVE_CAPACITY = 1024 * 1024;
    /** Requested number of streams per direction. / 방향별 요청 스트림 수. */
    private static final int STREAM_COUNT = 65535;
    /** Setup retransmission limit. / 초기화 재전송 한도. */
    private static final int RETRY_LIMIT = 8;
    /** Initial RTO in milliseconds. / 최초 타임아웃(밀리초). */
    private static final long INITIAL_RTO = 1000;
    /** Upper bound on retry interval in milliseconds. / 재시도 간격 한도(밀리초). */
    private static final long MAX_RTO = 60000;
    /** SCTP operation error chunk type. / SCTP 동작 오류 청크 유형. */
    private static final int ERROR = 9;
    /** Error cause for an expired state cookie. / 만료된 상태 쿠키의 오류 원인. */
    private static final int STALE_COOKIE = 3;
    /** Locally negotiated SCTP port. / 협상한 로컬 SCTP 포트. */
    private final int localPort;
    /** Peer's negotiated SCTP port. / 협상한 상대 SCTP 포트. */
    private final int peerPort;
    /** Tag, initial TSN and stream limits announced by this endpoint. / 이 피어가 알린 태그·최초 TSN과 스트림 한도. */
    private final SctpInit localInit;
    /** State cookie signer for this DTLS path. / 이 DTLS 경로의 상태 쿠키 서명기. */
    private final SctpStateCookie cookies;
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
    /** Most recent setup datagram retained for T1 retransmission. / T1 재전송을 위해 보관한 최근 연결 설정 데이터그램. */
    private byte[] flight;
    /** Last flight emission time on the path's monotonic clock. / 경로의 단조 시계에서 마지막 전송 시각. */
    private long sentAt;
    /** Current retry wait in milliseconds. / 현재 재전송 대기 시간(밀리초). */
    private long rto;
    /** Retransmissions of the current flight. / 현재 데이터그램의 재전송 횟수. */
    private int retries;

    /** Allocates local state without sending any datagrams. / 데이터그램을 보내지 않고 로컬 상태를 만든다.
     * @param localPort negotiated local port / 협상한 로컬 포트
     * @param peerPort negotiated peer port / 협상한 상대 포트
     * @param random random source for per-association tags and keys / 연관별 태그와 키의 난수 공급원 */
    public SctpAssociation(int localPort, int peerPort, SecureRandom random) {
        if (localPort < 1 || localPort > 65535 || peerPort < 1 || peerPort > 65535 || random == null) {
            throw new IllegalArgumentException("Invalid SCTP association parameters");
        }
        this.localPort = localPort;
        this.peerPort = peerPort;
        int tag;
        // 0은 INIT 헤더에 예약되어 있으므로 초기화 태그에 쓰지 않는다.
        do {
            tag = random.nextInt();
        } while (tag == 0);
        this.localInit = new SctpInit(SctpInit.INIT, tag & 0xffffffffL, RECEIVE_CAPACITY, STREAM_COUNT, STREAM_COUNT,
                random.nextInt() & 0xffffffffL, Collections.<Parameter>emptyList());
        byte[] key = new byte[32];
        random.nextBytes(key);
        this.cookies = new SctpStateCookie(key);
        Arrays.fill(key, (byte) 0);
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

    /** Retransmits an outstanding setup request when due. / 타임아웃된 연결 설정 요청을 재전송한다.
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return outgoing datagram, or null if none is due / 보낼 데이터그램, 없으면 null */
    public byte[] poll(long now) {
        if (flight == null || now - sentAt < rto) {
            return null;
        }
        // 전송 응답을 끝까지 받지 못하면 저장한 패킷을 지우고 설정을 종료한다.
        if (retries == RETRY_LIMIT) {
            state = State.FAILED;
            flight = null;
            return null;
        }
        retries++;
        sentAt = now;
        rto = Math.min(MAX_RTO, rto * 2);
        return flight.clone();
    }

    /** Handles one authenticated DTLS application datagram. / 인증한 DTLS 응용 데이터그램 하나를 처리한다.
     * @param wire SCTP datagram / SCTP 데이터그램
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return SCTP control reply if any / 보낼 SCTP 제어 응답, 없으면 null */
    public byte[] receive(byte[] wire, long now) {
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
                return receiveInit(first, now);
            }
            if (input.getVerificationTag() != localInit.tag) { // INIT 이외에는 로컬 태그로 도착해야 한다.
                return null;
            }
            if (first.getType() == SctpInit.INIT_ACK && state == State.COOKIE_WAIT) {
                return receiveInitAck(first, now);
            }
            if (first.getType() == SctpInit.COOKIE_ECHO) {
                return receiveEcho(input, first, now);
            }
            if (first.getType() == SctpInit.COOKIE_ACK && state == State.COOKIE_ECHOED) {
                SctpInit.checkCookieAck(first);
                establish();
            }
        } catch (IllegalArgumentException malformed) {
            // 인증된 DTLS 내부라도 손상된 SCTP 제어 패킷은 상태를 변경하지 않는다.
            return null;
        }
        return null;
    }

    /** Returns the association's current setup state. / 연관의 현재 연결 설정 상태를 반환한다.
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
        if (state == State.ESTABLISHED) {
            return null;
        }
        SctpInit init = readInit(chunk);
        int outbound = Math.min(localInit.outgoingStreams, init.incomingStreams);
        int inbound = Math.min(localInit.incomingStreams, init.outgoingStreams);
        byte[] cookie = cookies.issue(localPort, peerPort, localInit.tag, localInit.initialTsn, init, outbound, inbound, now);
        SctpInit ack = new SctpInit(SctpInit.INIT_ACK, localInit.tag, localInit.receiveCredit, outbound, inbound, localInit.initialTsn,
                Collections.singletonList(new Parameter(SctpInit.STATE_COOKIE, cookie)));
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
                Math.min(localInit.incomingStreams, init.outgoingStreams));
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
        if (state == State.ESTABLISHED) { // ACK 유실 때문에 동등한 쿠키가 다시 오면 새 연결을 만들지 않고 ACK만 다시 보낸다.
            return binding.peerTag == peerTag ? packet(peerTag, SctpInit.acknowledgeCookie()) : null;
        }
        long stale = binding.stalenessMicros();
        if (stale != 0 && binding.peerTag != peerTag) {
            byte[] cause = ByteBuffer.allocate(8).putShort((short) STALE_COOKIE).putShort((short) 8).putInt((int) stale).array();
            return packet(binding.peerTag, Chunk.of(ERROR, 0, cause));
        }
        applyPeer(binding.peerTag, binding.peerTsn, binding.peerCredit, binding.outbound, binding.inbound);
        establish();
        return packet(peerTag, SctpInit.acknowledgeCookie());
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
     * @param inbound incoming stream count / 수신 스트림 수 */
    private void applyPeer(long tag, long tsn, long credit, int outbound, int inbound) {
        this.peerTag = tag;
        this.peerInitialTsn = tsn;
        this.peerCredit = credit;
        this.outboundStreams = outbound;
        this.inboundStreams = inbound;
    }

    /** Stops the opening timer and establishes the association. / 설정 타이머를 끄고 연관을 연결 상태로 바꾼다. */
    private void establish() {
        state = State.ESTABLISHED;
        flight = null;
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
