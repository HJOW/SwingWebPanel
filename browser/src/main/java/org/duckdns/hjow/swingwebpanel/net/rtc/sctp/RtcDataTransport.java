package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpAssociation.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReceiver.Message;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpStreamResets.Result;

/** Runs a negotiated SCTP association over the selected ICE and DTLS path. / 선택 ICE·DTLS 경로에서 협상한 SCTP 연관을 실행한다. */
public final class RtcDataTransport {
    /** Maximum datagrams emitted in one processing turn. / 한 처리 작업에서 내보내는 데이터그램의 최대 개수. */
    private static final int BURST_LIMIT = 4;

    /** Authenticated peer transport. / 인증된 피어 전송. */
    private final RtcHostTransport path;
    /** SCTP association bound to the negotiated description. / 협상한 설명에 연결한 SCTP 연관. */
    private final SctpAssociation association;
    /** Whether this endpoint is the DTLS client. / 로컬 끝점이 DTLS 클라이언트인지 여부. */
    private final boolean client;
    /** Largest supported outgoing user message in bytes. / 지원하는 송신 사용자 메시지의 최대 바이트 크기. */
    private final int sendLimit;
    /** Whether the owner has started opening the association. / 소유자가 SCTP 연관 설정을 시작했는지 여부. */
    private boolean started;

    /** Attaches an idle SCTP association to a selected data-only route. / 선택한 데이터 전용 경로에 유휴 SCTP 연관을 연결한다.
     * @param path owning ICE and DTLS peer transport / 소유한 ICE 및 DTLS 피어 전송
     * @param client local negotiated DTLS role / 협상한 로컬 DTLS 역할이 클라이언트인지 여부
     * @param localPort local SCTP port / 로컬 SCTP 포트
     * @param remotePort remote SCTP port / 원격 SCTP 포트
     * @param receiveLimit effective receive message limit / 실제 수신 메시지 한도
     * @param sendLimit effective send message limit / 실제 송신 메시지 한도
     * @param random random source for association credentials / 연관 자격 증명의 난수 공급원 */
    public RtcDataTransport(RtcHostTransport path, boolean client, int localPort, int remotePort, int receiveLimit,
            int sendLimit, SecureRandom random) {
        this.path = path;
        this.client = client;
        this.sendLimit = sendLimit;
        boolean ipv6 = path.getLocalAddress().getAddress().getAddress().length == 16;
        this.association = new SctpAssociation(localPort, remotePort, receiveLimit, sendLimit, random, ipv6);
        this.association.enablePathProbes(random);
    }

    /** Reports the local DTLS role for selecting DCEP stream identifiers. / DCEP 스트림 식별자 선택에 쓰는 로컬 DTLS 역할을 반환한다.
     * @return true for the DTLS client / DTLS 클라이언트이면 true */
    public boolean isClient() {
        return client;
    }

    /** Returns the negotiated and locally supported send limit. / 협상과 로컬 지원 범위를 함께 반영한 송신 한도를 반환한다.
     * @return maximum message bytes / 최대 메시지 바이트 수 */
    public int getSendLimit() {
        return sendLimit;
    }

    /** Runs one SCTP processing turn and returns complete messages. / SCTP 처리 작업 한 번을 실행하고 완성 메시지를 반환한다.
     * @param now monotonic SCTP time in milliseconds / 밀리초 단위 SCTP 단조 시각
     * @return newly delivered SCTP user messages / 새로 전달된 SCTP 사용자 메시지
     * @throws IOException if the DTLS transport fails / DTLS 전송이 실패한 경우 */
    synchronized List<Message> pump(long now) throws IOException {
        List<Message> received = new ArrayList<Message>();
        String security = path.getDtlsState();
        if ("closed".equals(security) || "failed".equals(security)) {
            association.transportClosed();
        }
        if (!"connected".equals(security) || association.getState() == State.CLOSED || association.getState() == State.FAILED) {
            return received;
        }
        if (!started) { // SCTP는 선택한 DTLS 경로에서 인증이 끝난 뒤에 시작한다.
            started = true;
            emit(association.start(now));
        }
        // 인증을 통과한 응용 데이터그램만 SCTP에 전달한다.
        for (byte[] packet : path.drainApplication()) {
            emit(association.receive(packet, now, received));
        }
        // 한 번의 펌프가 문서의 다른 작업을 오래 막지 않도록 송신량을 제한한다.
        for (int i = 0; i < BURST_LIMIT; i++) {
            byte[] packet = association.poll(now);
            if (packet == null) {
                break;
            }
            emit(packet);
        }
        return received;
    }

    /** Queues a message on the established SCTP stream. / 연관에 연결된 SCTP 스트림에 메시지를 예약한다.
     * @param stream stream identifier / 스트림 식별자
     * @param sequence stream sequence number / 스트림 순번
     * @param ppid user protocol identifier / 사용자 프로토콜 식별자
     * @param unordered whether ordering is disabled / 순차 전달을 적용하지 않는지 여부
     * @param bytes nonempty payload / 비어 있지 않은 페이로드
     * @return whether accepted into the send queue / 송신 대기열에 수락했는지 여부 */
    synchronized boolean send(int stream, int sequence, long ppid, boolean unordered, byte[] bytes) {
        return association.send(stream, sequence, ppid, unordered, bytes);
    }

    /** Queues a message with the chosen per-message reliability limits. / 정한 메시지별 신뢰 한도로 메시지를 대기열에 추가한다.
     * @param stream stream identifier / 스트림 식별자
     * @param sequence stream sequence number / 스트림 순번
     * @param ppid user protocol identifier / 사용자 프로토콜 식별자
     * @param unordered whether ordering is disabled / 순차 전달을 적용하지 않는지 여부
     * @param bytes nonempty payload / 비어 있지 않은 페이로드
     * @param lifetime optional message lifetime in milliseconds, minus one for no limit / 밀리초 단위 선택 수명. 한도가 없으면 -1
     * @param retransmits optional retry limit, minus one for no limit / 선택 재시도 한도. 한도가 없으면 -1
     * @param now monotonic enqueue time / 단조 예약 시각
     * @return whether accepted into the send queue / 송신 대기열 수락 여부 */
    synchronized boolean send(int stream, int sequence, long ppid, boolean unordered, byte[] bytes,
            long lifetime, long retransmits, long now) {
        return association.send(stream, sequence, ppid, unordered, bytes, lifetime, retransmits, now);
    }

    /** Reports whether the connected SCTP peer accepted partial reliability. / 연결한 SCTP 피어가 부분 신뢰를 수락했는지 반환한다.
     * @return true when the association has negotiated partial reliability / 연관이 부분 신뢰를 협상했으면 true */
    synchronized boolean supportsPartialReliability() {
        return association.supportsPartialReliability();
    }

    /** Reports the selected SCTP datagram budget without DTLS overhead. / DTLS 오버헤드 전 선택 SCTP 데이터그램 한도를 반환한다.
     * @return currently allowed full SCTP packet size / 현재 허용하는 전체 SCTP 패킷 크기 */
    synchronized int packetSize() {
        return association.packetSize();
    }

    /** Returns the number of bidirectional stream IDs negotiated by SCTP. / SCTP가 협상한 양방향 스트림 ID 수를 반환한다.
     * @return common stream count / 공통 스트림 수 */
    synchronized int streamCount() {
        return Math.min(association.getOutboundStreams(), association.getInboundStreams());
    }

    /** Returns the simultaneous data channel bound negotiated with the peer. / 피어와 협상한 동시 데이터 채널 한도를 반환한다.
     * @return positive bound or null before SCTP connects / 양수 한도. SCTP 연결 전이면 null */
    public synchronized Integer getMaxChannels() {
        return association.getState() == State.ESTABLISHED ? Integer.valueOf(streamCount()) : null;
    }

    /** Requests outgoing stream reset over the selected path. / 선택한 경로에서 송신 스트림 재설정을 요청한다.
     * @param stream outgoing stream to reset / 재설정할 송신 스트림
     * @return true if accepted / 수락하면 true */
    synchronized boolean resetStream(int stream) {
        return association.resetStream(stream);
    }

    /** Returns and clears incoming and outgoing reset results. / 수신 및 송신 재설정 결과를 반환하고 소비한다.
     * @return completed reset results / 완료한 재설정 결과 */
    synchronized List<Result> drainResets() {
        return association.drainResets();
    }

    /** Counts queued application bytes on an outgoing stream. / 송신 스트림에서 대기 중인 응용 바이트를 센다.
     * @param stream outgoing stream identifier / 송신 스트림 식별자
     * @return bytes waiting for their first send / 최초 송신을 기다리는 바이트 수 */
    synchronized int pendingUserBytes(int stream) {
        return association.pendingUserBytes(stream);
    }

    /** Returns the SCTP setup and shutdown state. / SCTP 설정·종료 상태를 반환한다.
     * @return present association state / 현재 연관 상태 */
    public synchronized State getState() {
        return association.getState();
    }

    /** Drops pending association data when the selected route is disposed. / 선택 경로가 폐기되면 대기 중인 연관 데이터를 버린다. */
    public synchronized void transportClosed() {
        association.transportClosed();
    }

    /** Sends a control or DATA datagram through DTLS. / 제어 또는 DATA 데이터그램을 DTLS로 보낸다.
     * @param packet complete datagram, null if idle / 완전한 데이터그램, 유휴 상태이면 null
     * @throws IOException if encryption or socket output fails / 암호화 또는 소켓 송신 실패 시 */
    private void emit(byte[] packet) throws IOException {
        if (packet != null) {
            try {
                path.sendApplication(packet);
            } catch (IOException closed) {
                String state = path.getDtlsState();
                if ("closed".equals(state) || "failed".equals(state)) {
                    // 펌프가 패킷을 고르는 사이 원격 종료 경보를 받으면 SCTP도 종료한다.
                    association.transportClosed();
                } else {
                    throw closed;
                }
            }
        }
    }
}
