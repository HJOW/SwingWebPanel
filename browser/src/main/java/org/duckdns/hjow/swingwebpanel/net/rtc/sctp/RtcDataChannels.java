package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.DcepMessage.Payload;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpAssociation.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReceiver.Message;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpStreamResets.Result;

/** Manages DCEP channels over one negotiated SCTP association on its owning task queue. / 소유 작업 큐에서 협상한 SCTP 연관 하나의 DCEP 채널을 관리한다. */
public final class RtcDataChannels {
    /** DCEP normal scheduling priority. / DCEP 일반 스케줄링 우선순위. */
    private static final int NORMAL_PRIORITY = 256;
    /** Number of possible stream IDs for data channels. / 데이터 채널이 사용할 수 있는 스트림 ID 수. */
    private static final int MAX_CHANNELS = 65535;

    /** Negotiated SCTP data transport. / 협상한 SCTP 데이터 전송. */
    private final RtcDataTransport transport;
    /** Active channels keyed by SCTP stream ID. / SCTP 스트림 ID에 대응하는 활성 채널. */
    private final Map<Integer, Channel> active = new HashMap<Integer, Channel>();
    /** Local requests waiting to allocate a stream or send OPEN. / 스트림 할당이나 OPEN 송신을 기다리는 로컬 요청. */
    private final List<Channel> pending = new ArrayList<Channel>();
    /** Notifications queued by a local close before the next processing turn. / 다음 처리 작업 전에 로컬 종료가 예약한 통지. */
    private final List<Notification> localEvents = new ArrayList<Notification>();

    /** Wraps the selected data route. / 선택한 데이터 경로를 감싼다.
     * @param transport negotiated SCTP route / 협상한 SCTP 경로 */
    public RtcDataChannels(RtcDataTransport transport) {
        this.transport = transport;
    }

    /** Reserves a reliable channel and prepares its DCEP metadata. / 신뢰 채널을 예약하고 DCEP 메타데이터를 준비한다.
     * @param label channel name / 채널 이름
     * @param protocol application subprotocol / 응용 하위 프로토콜
     * @param ordered whether data uses ordered delivery / 데이터가 순차 전송을 사용하는지 여부
     * @param negotiated whether both peers assign the channel out of band / 양쪽 피어가 별도 방식으로 채널을 설정하는지 여부
     * @param id explicit stream ID, or minus one for automatic assignment / 지정 스트림 ID, 자동 할당이면 -1
     * @return local channel, which opens asynchronously / 비동기로 열리는 로컬 채널 */
    public Channel open(String label, String protocol, boolean ordered, boolean negotiated, int id) {
        return open(label, protocol, ordered, negotiated, id, -1, -1);
    }

    /** Reserves a channel with an optional partial reliability policy. / 선택한 부분 신뢰 정책으로 채널을 예약한다.
     * @param label channel name / 채널 이름
     * @param protocol application subprotocol / 응용 하위 프로토콜
     * @param ordered whether data preserves stream order / 데이터가 스트림 순서를 유지하는지 여부
     * @param negotiated whether the channel is arranged out of band / 채널을 외부에서 협상했는지 여부
     * @param id explicit stream ID, or minus one for automatic assignment / 지정 스트림 ID, 자동 할당이면 -1
     * @param lifetime optional lifetime in milliseconds, or minus one / 밀리초 단위 선택 수명 또는 -1
     * @param retransmits optional retry limit, or minus one / 선택 재시도 한도 또는 -1
     * @return local channel, which opens asynchronously / 비동기로 열리는 로컬 채널 */
    public Channel open(String label, String protocol, boolean ordered, boolean negotiated, int id,
            long lifetime, long retransmits) {
        if (id < -1 || id >= MAX_CHANNELS || (negotiated && id < 0) || lookup(id) != null) {
            throw new IllegalArgumentException("Invalid or already used SCTP data channel ID");
        }
        if (lifetime < -1 || retransmits < -1 || (lifetime >= 0 && retransmits >= 0)) {
            throw new IllegalArgumentException("Invalid SCTP data channel reliability policy");
        }
        if (terminal()) {
            throw new IllegalStateException("SCTP transport is closed");
        }
        if (active.size() + pending.size() >= MAX_CHANNELS) {
            throw new IllegalStateException("SCTP data channel identifiers exhausted");
        }
        int policy = DcepMessage.RELIABLE;
        long reliability = 0;
        if (lifetime >= 0) {
            policy = DcepMessage.LIFETIME;
            reliability = lifetime;
        } else if (retransmits >= 0) {
            policy = DcepMessage.RETRANSMITS;
            reliability = retransmits;
        }
        DcepMessage metadata = new DcepMessage(label, protocol, NORMAL_PRIORITY, policy, reliability, ordered);
        byte[] opening = metadata.encodeOpen();
        if (!negotiated && opening.length > transport.getSendLimit()) {
            throw new IllegalArgumentException("DCEP OPEN exceeds the peer's message size limit");
        }
        Channel channel = new Channel(metadata, negotiated, id, negotiated ? null : opening);
        pending.add(channel);
        return channel;
    }

    /** Queues a UTF-8 string on an open channel. / 열린 채널에 UTF-8 문자열을 예약한다.
     * @param channel channel owned by this association / 이 연관이 소유한 채널
     * @param text message text / 메시지 문자열
     * @return true if all message bytes were queued / 전체 메시지 바이트를 예약했으면 true */
    public boolean send(Channel channel, String text) {
        return userSend(channel, DcepMessage.text(text));
    }

    /** Queues binary bytes on an open channel. / 열린 채널에 바이너리 바이트를 예약한다.
     * @param channel channel owned by this association / 이 연관이 소유한 채널
     * @param bytes binary message / 바이너리 메시지
     * @return true if all message bytes were queued / 전체 메시지 바이트를 예약했으면 true */
    public boolean send(Channel channel, byte[] bytes) {
        return userSend(channel, DcepMessage.binary(bytes));
    }

    /** Starts resetting a channel's SCTP streams. / 채널이 사용하는 SCTP 스트림을 재설정하기 시작한다.
     * @param channel channel owned by this transport / 이 전송이 소유한 채널 */
    public void close(Channel channel) {
        if (channel.isClosing() || channel.isClosed()) {
            return;
        }
        if (pending.remove(channel)) {
            beginClosing(channel, localEvents);
            finish(channel, localEvents);
        } else if (active.get(Integer.valueOf(channel.id)) == channel) {
            startReset(channel, localEvents);
        }
    }

    /** Returns application bytes waiting for SCTP transmission on a channel. / 채널에서 SCTP 송신을 기다리는 응용 바이트를 반환한다.
     * @param channel data channel / 데이터 채널
     * @return count of queued user bytes / 대기 사용자 바이트 수 */
    public int bufferedAmount(Channel channel) {
        return active.get(Integer.valueOf(channel.id)) == channel && !channel.isClosed()
                ? transport.pendingUserBytes(channel.id) : 0;
    }

    /** Processes DCEP operations and returns channel notifications in dispatch order. / DCEP 동작을 처리하고 전달 순서대로 채널 통지를 반환한다.
     * @param now monotonic SCTP time in milliseconds / 밀리초 단위 SCTP 단조 시각
     * @return events for the document's task queue / 문서 작업 큐에 전달할 이벤트
     * @throws IOException if the selected transport fails / 선택 전송 경로가 실패한 경우 */
    public List<Notification> update(long now) throws IOException {
        List<Notification> events = new ArrayList<Notification>();
        events.addAll(localEvents);
        localEvents.clear();
        List<Message> messages = transport.pump(now);
        if (terminal()) {
            closeAll(events);
            return events;
        }
        if (transport.getState() != State.ESTABLISHED) {
            return events;
        }
        // SCTP 스트림 수를 알게 된 다음 문서에서 먼저 예약한 로컬 요청을 적용한다.
        Iterator<Channel> next = pending.iterator();
        while (next.hasNext()) {
            if (sendOpen(next.next(), events)) {
                next.remove();
            }
        }
        // 같은 전송 작업에서 받은 데이터와 DCEP 요청의 순서를 유지한다.
        for (Message message : messages) {
            if (message.protocol == DcepMessage.PPID_DCEP) {
                receiveControl(message, events);
            } else {
                receiveUser(message, events);
            }
        }
        // 재설정 전에 실제로 수신된 데이터를 모두 게시한 뒤 채널 닫힘을 반영한다.
        for (Result reset : transport.drainResets()) {
            if (reset.streams.length == 0) {
                // 전체 스트림 재설정에서 개별 채널이 맵에서 제거될 수 있어 복사본을 순회한다.
                for (Channel channel : new ArrayList<Channel>(active.values())) {
                    applyReset(channel, reset, events);
                }
            } else {
                // 명시적으로 재설정된 스트림의 채널만 처리한다.
                for (int stream : reset.streams) {
                    Channel channel = active.get(Integer.valueOf(stream));
                    if (channel != null) {
                        applyReset(channel, reset, events);
                    }
                }
            }
        }
        return events;
    }

    /** Assigns a stream and initiates an in-band or externally negotiated open. / 스트림을 할당하고 DCEP 또는 별도 협상 채널을 연다.
     * @param channel pending local channel / 대기 중인 로컬 채널
     * @param events channel notifications / 채널 통지
     * @return whether the pending request has been handled / 대기 요청이 처리됐는지 여부 */
    private boolean sendOpen(Channel channel, List<Notification> events) {
        if (channel.metadata.policy != DcepMessage.RELIABLE && !transport.supportsPartialReliability()) {
            fail(channel, events);
            return true;
        }
        int id = channel.id;
        int limit = transport.streamCount();
        if (id == -1) {
            id = allocate(limit);
        }
        if (id < 0 || id >= limit || (!channel.negotiated && !isLocalId(id)) || active.containsKey(Integer.valueOf(id))) {
            fail(channel, events);
            return true;
        }
        if (channel.opening != null && !transport.send(id, 0, DcepMessage.PPID_DCEP, false, channel.opening)) {
            return false;
        }
        channel.id = id;
        channel.sequence = channel.negotiated ? 0 : 1;
        channel.opening = null;
        active.put(Integer.valueOf(id), channel);
        if (channel.negotiated) {
            markOpen(channel, events);
        }
        return true;
    }

    /** Gets the next free stream with the proper local parity. / 로컬 역할의 홀짝 조건에 맞는 첫 빈 스트림을 구한다.
     * @param limit number of bidirectional streams / 양방향 스트림 수
     * @return free ID, or minus one if exhausted / 사용 가능한 ID, 없으면 -1 */
    private int allocate(int limit) {
        // DTLS 클라이언트는 짝수, 서버는 홀수 스트림을 선택한다.
        for (int id = transport.isClient() ? 0 : 1; id < limit; id += 2) {
            if (lookup(id) == null) {
                return id;
            }
        }
        return -1;
    }

    /** Finds a stream held by an active channel or a pending explicit request. / 활성 채널 또는 명시 ID 대기 요청이 점유한 스트림을 찾는다.
     * @param id stream identifier / 스트림 식별자
     * @return matching channel or null / 대응 채널 또는 null */
    private Channel lookup(int id) {
        if (id < 0) {
            return null;
        }
        Channel channel = active.get(Integer.valueOf(id));
        if (channel != null) {
            return channel;
        }
        // 아직 SCTP가 연결되지 않았어도 문서가 먼저 예약한 ID를 유지한다.
        for (Channel waiting : pending) {
            if (waiting.id == id && !waiting.isClosed()) {
                return waiting;
            }
        }
        return null;
    }

    /** Tests whether the local DTLS role is permitted to allocate an in-band ID. / 인밴드 ID가 로컬 DTLS 역할에 맞는지 검사한다.
     * @param id SCTP stream ID / SCTP 스트림 ID
     * @return true for local parity / 로컬 역할에 맞는 홀짝이면 true */
    private boolean isLocalId(int id) {
        return (id & 1) == (transport.isClient() ? 0 : 1);
    }

    /** Handles reliable and ordered DCEP control. / 신뢰 순차 DCEP 제어 메시지를 처리한다.
     * @param message SCTP user message carrying DCEP / DCEP를 담은 SCTP 사용자 메시지
     * @param events channel notifications / 채널 통지 */
    private void receiveControl(Message message, List<Notification> events) {
        Channel existing = active.get(Integer.valueOf(message.stream));
        if (message.unordered) {
            if (existing != null) {
                startReset(existing, events);
            }
            return;
        }
        if (DcepMessage.isAck(message.bytes)) {
            if (existing != null && !existing.negotiated && !existing.isClosed() && !existing.isClosing() && !existing.isOpen()) {
                markOpen(existing, events);
            }
            return;
        }
        if (existing != null || isLocalId(message.stream) || lookup(message.stream) != null || message.stream >= transport.streamCount()) {
            return;
        }
        DcepMessage metadata;
        try {
            metadata = DcepMessage.parseOpen(message.bytes);
        } catch (IllegalArgumentException invalid) {
            return;
        }
        if (metadata.policy != DcepMessage.RELIABLE && !transport.supportsPartialReliability()) {
            // 협상하지 않은 부분 신뢰 요청은 응답 대신 스트림 재설정으로 종료한다.
            transport.resetStream(message.stream);
            return;
        }
        if (!transport.send(message.stream, 0, DcepMessage.PPID_DCEP, false, DcepMessage.encodeAck())) {
            return;
        }
        Channel channel = new Channel(metadata, false, message.stream, null);
        channel.sequence = 1;
        active.put(Integer.valueOf(channel.id), channel);
        channel.open = true;
        events.add(new Notification("datachannel", channel, null));
        events.add(new Notification("open", channel, null));
    }

    /** Delivers an SCTP WebRTC message to its open channel. / SCTP WebRTC 메시지를 열린 채널에 전달한다.
     * @param message complete incoming user message / 완전한 수신 사용자 메시지
     * @param events channel notifications / 채널 통지 */
    private void receiveUser(Message message, List<Notification> events) {
        Channel channel = active.get(Integer.valueOf(message.stream));
        if (channel == null || channel.isClosed() || channel.isClosing()) {
            return;
        }
        try {
            Object payload = DcepMessage.decodeUser(message.protocol, message.bytes);
            if (!channel.isOpen()) { // DCEP에서 ACK 대신 첫 사용자 메시지로 열린 상태를 확인할 수 있다.
                markOpen(channel, events);
            }
            events.add(new Notification("message", channel, payload));
        } catch (IllegalArgumentException invalid) {
            events.add(new Notification("error", channel, null));
            startReset(channel, events);
        }
    }

    /** Queues a WebRTC payload after the DCEP exchange. / DCEP 교환 이후 WebRTC 페이로드를 예약한다.
     * @param channel sending channel / 송신 채널
     * @param payload SCTP payload and protocol identifier / SCTP 페이로드와 프로토콜 식별자
     * @return whether accepted / 수락했는지 여부 */
    private boolean userSend(Channel channel, Payload payload) {
        if (channel == null || active.get(Integer.valueOf(channel.id)) != channel || !channel.isOpen()) {
            throw new IllegalStateException("SCTP data channel is not open");
        }
        boolean unordered = !channel.metadata.ordered;
        int sequence = unordered ? 0 : channel.sequence;
        if (!transport.send(channel.id, sequence, payload.ppid, unordered, payload.bytes,
                channel.getLifetime(), channel.getRetransmits(), System.nanoTime() / 1000000L)) {
            return false;
        }
        if (!unordered) {
            channel.sequence = (channel.sequence + 1) & 0xffff;
        }
        return true;
    }

    /** Checks whether the transport can no longer carry channel data. / 전송이 채널 데이터를 더 이상 운반할 수 없는지 확인한다.
     * @return true for a terminal SCTP state / SCTP 종료 상태이면 true */
    private boolean terminal() {
        State state = transport.getState();
        return state == State.CLOSED || state == State.FAILED;
    }

    /** Opens a channel and enqueues its notification. / 채널을 열고 통지를 예약한다.
     * @param channel channel being opened / 열리는 채널
     * @param events output event list / 출력 이벤트 목록 */
    private static void markOpen(Channel channel, List<Notification> events) {
        channel.open = true;
        events.add(new Notification("open", channel, null));
    }

    /** Applies one directional reset to a WebRTC channel. / 한 방향 재설정 결과를 WebRTC 채널에 반영한다.
     * @param channel affected channel / 영향받은 채널
     * @param reset incoming or outgoing reset result / 수신 또는 송신 재설정 결과
     * @param events output event list / 출력 이벤트 목록 */
    private void applyReset(Channel channel, Result reset, List<Notification> events) {
        if (channel.isClosed()) {
            return;
        }
        if (!reset.success) {
            fail(channel, events);
            return;
        }
        if (reset.incoming) {
            channel.incomingReset = true;
            startReset(channel, events);
        } else {
            channel.outgoingReset = true;
        }
        if (channel.incomingReset && channel.outgoingReset) {
            active.remove(Integer.valueOf(channel.id));
            finish(channel, events);
        }
    }

    /** Requests an outgoing reset once and publishes the closing transition. / 송신 재설정을 한 번 요청하고 닫히는 상태를 게시한다.
     * @param channel closing channel / 닫는 채널
     * @param events output event list / 출력 이벤트 목록 */
    private void startReset(Channel channel, List<Notification> events) {
        if (!channel.isClosing() && !channel.isClosed()) {
            beginClosing(channel, events);
            if (!transport.resetStream(channel.id)) {
                fail(channel, events);
            }
        }
    }

    /** Moves a channel out of the state that accepts user sends. / 사용자 송신을 허용하는 상태에서 채널을 벗어나게 한다.
     * @param channel closing channel / 닫는 채널
     * @param events output event list / 출력 이벤트 목록 */
    private static void beginClosing(Channel channel, List<Notification> events) {
        channel.closing = true;
        channel.open = false;
        events.add(new Notification("closing", channel, null));
    }

    /** Publishes a channel error and terminal close. / 채널 오류와 최종 닫힘을 게시한다.
     * @param channel failed channel / 실패한 채널
     * @param events output event list / 출력 이벤트 목록 */
    private static void fail(Channel channel, List<Notification> events) {
        if (!channel.isClosed()) {
            events.add(new Notification("error", channel, null));
            finish(channel, events);
        }
    }

    /** Marks an individual channel closed. / 개별 채널을 닫힘으로 표시한다.
     * @param channel closing channel / 닫는 채널
     * @param events output event list / 출력 이벤트 목록 */
    private static void finish(Channel channel, List<Notification> events) {
        if (!channel.closed) {
            channel.closed = true;
            channel.open = false;
            channel.closing = false;
            channel.opening = null;
            events.add(new Notification("close", channel, null));
        }
    }

    /** Clears active and pending channels on SCTP shutdown. / SCTP 종료 시 활성 및 대기 채널을 정리한다.
     * @param events output event list / 출력 이벤트 목록 */
    private void closeAll(List<Notification> events) {
        // 예약 중인 요청도 소유 전송 경로를 잃으면 종료한다.
        for (Channel channel : pending) {
            finish(channel, events);
        }
        // 이미 열렸던 채널을 닫고 더 이상 수신 메시지를 게시하지 않는다.
        for (Channel channel : active.values()) {
            finish(channel, events);
        }
        pending.clear();
        active.clear();
    }

    /** State of one bidirectional SCTP data channel. / 양방향 SCTP 데이터 채널 하나의 상태. */
    public static final class Channel {
        /** Channel metadata exchanged or selected externally. / 교환하거나 외부에서 지정한 채널 메타데이터. */
        private final DcepMessage metadata;
        /** Whether DCEP is bypassed by external negotiation. / 외부 협상으로 DCEP를 생략하는지 여부. */
        private final boolean negotiated;
        /** SCTP stream identifier or minus one before automatic allocation. / SCTP 스트림 ID, 자동 할당 전에는 -1. */
        private int id;
        /** Next ordered payload sequence number. / 다음 순차 페이로드 순번. */
        private int sequence;
        /** Pending DCEP OPEN bytes for a local request. / 로컬 요청의 대기 DCEP OPEN 바이트. */
        private byte[] opening;
        /** Whether user data can be sent. / 사용자 데이터를 송신할 수 있는지 여부. */
        private boolean open;
        /** Whether both direction resets are being negotiated. / 양쪽 방향의 재설정을 협상 중인지 여부. */
        private boolean closing;
        /** Whether the channel ended permanently. / 채널이 영구히 종료됐는지 여부. */
        private boolean closed;
        /** Whether the peer reset this channel's incoming stream. / 상대가 이 채널의 수신 스트림을 재설정했는지 여부. */
        private boolean incomingReset;
        /** Whether the peer confirmed this channel's outgoing reset. / 상대가 이 채널의 송신 재설정을 확인했는지 여부. */
        private boolean outgoingReset;

        /** Creates a channel with private metadata and initial state. / 개별 메타데이터와 초기 상태로 채널을 만든다.
         * @param metadata decoded or assigned DCEP metadata / 해석하거나 지정한 DCEP 메타데이터
         * @param negotiated true if arranged out of band / 외부 협상으로 정한 경우 true
         * @param id selected stream ID or minus one / 정한 스트림 ID 또는 -1
         * @param opening bytes for a pending DCEP OPEN or null / 대기 DCEP OPEN 바이트 또는 null */
        private Channel(DcepMessage metadata, boolean negotiated, int id, byte[] opening) {
            this.metadata = metadata;
            this.negotiated = negotiated;
            this.id = id;
            this.opening = opening;
        }

        /** Returns the channel name. / 채널 이름을 반환한다.
         * @return channel label / 채널 이름 */
        public String getLabel() {
            return metadata.label;
        }

        /** Returns the application protocol. / 응용 프로토콜을 반환한다.
         * @return subprotocol text / 하위 프로토콜 문자열 */
        public String getProtocol() {
            return metadata.protocol;
        }

        /** Returns whether the channel preserves stream order. / 채널이 스트림 순서를 유지하는지 반환한다.
         * @return true for ordered delivery / 순차 전달이면 true */
        public boolean isOrdered() {
            return metadata.ordered;
        }

        /** Returns the DCEP lifetime policy without narrowing the wire value. / DCEP 수명 정책의 전체 값을 반환한다.
         * @return message lifetime in milliseconds, or minus one when absent / 밀리초 단위 메시지 수명, 지정하지 않았으면 -1 */
        public long getLifetime() {
            return metadata.policy == DcepMessage.LIFETIME ? metadata.reliability : -1;
        }

        /** Returns the DCEP retransmission policy without narrowing the wire value. / DCEP 재전송 정책의 전체 값을 반환한다.
         * @return maximum retries, or minus one when absent / 최대 재시도 횟수, 지정하지 않았으면 -1 */
        public long getRetransmits() {
            return metadata.policy == DcepMessage.RETRANSMITS ? metadata.reliability : -1;
        }

        /** Returns whether channel establishment is negotiated externally. / 개설을 외부에서 협상하는지 반환한다.
         * @return true to bypass DCEP / DCEP를 생략하면 true */
        public boolean isNegotiated() {
            return negotiated;
        }

        /** Returns the assigned stream identifier. / 할당한 스트림 ID를 반환한다.
         * @return SCTP stream ID or minus one while unassigned / SCTP 스트림 ID, 미할당 시 -1 */
        public int getId() {
            return id;
        }

        /** Returns whether the channel accepts user data. / 채널이 사용자 데이터를 받는지 여부를 반환한다.
         * @return true while open / 열려 있으면 true */
        public boolean isOpen() {
            return open;
        }

        /** Returns whether data channel shutdown is in progress. / 데이터 채널 종료가 진행 중인지 반환한다.
         * @return true while closing / 닫는 중이면 true */
        public boolean isClosing() {
            return closing;
        }

        /** Returns whether the channel permanently ended. / 채널이 영구 종료됐는지 반환한다.
         * @return true after closing / 닫힌 뒤 true */
        public boolean isClosed() {
            return closed;
        }
    }

    /** A single notification for the document owning a channel. / 채널을 소유한 문서에 보낼 통지 하나. */
    public static final class Notification {
        /** Notification event type. / 통지 이벤트 유형. */
        private final String type;
        /** Target channel, or the channel carried by a datachannel event. / 대상 채널 또는 datachannel 이벤트가 운반하는 채널. */
        private final Channel channel;
        /** Message payload for message events. / message 이벤트의 페이로드. */
        private final Object payload;

        /** Captures notification data. / 통지 데이터를 확보한다.
         * @param type event name / 이벤트 이름
         * @param channel corresponding channel / 대응 채널
         * @param payload message string or binary bytes, otherwise null / 메시지 문자열·바이너리 또는 null */
        private Notification(String type, Channel channel, Object payload) {
            this.type = type;
            this.channel = channel;
            this.payload = payload;
        }

        /** Returns the event name. / 이벤트 이름을 반환한다.
         * @return name of the notification / 통지 이름 */
        public String getType() {
            return type;
        }

        /** Returns the channel associated with the event. / 이벤트에 대응하는 채널을 반환한다.
         * @return channel / 채널 */
        public Channel getChannel() {
            return channel;
        }

        /** Returns the delivered message payload, if any. / 수신한 메시지 페이로드가 있으면 반환한다.
         * @return String, independent byte array, or null / String, 바이트 배열 복사본 또는 null */
        public Object getPayload() {
            return payload instanceof byte[] ? ((byte[]) payload).clone() : payload;
        }
    }
}
