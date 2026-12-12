package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpSack.Gap;

/** A bounded SCTP DATA queue and its retransmission state. / 유한 SCTP DATA 대기열과 재전송 상태. */
final class SctpSender {
    /** Mask for 32-bit SCTP serial arithmetic. / 32비트 SCTP 순번 연산 마스크. */
    private static final long MASK = 0xffffffffL;
    /** Fragment size that fits conservative DTLS path overhead. / 보수적인 DTLS 경로 오버헤드를 포함해 보낼 수 있는 조각 크기. */
    static final int FRAGMENT_SIZE = 1100;
    /** Initial flight limit in bytes. / 초기 미확인 데이터 용량의 바이트 수. */
    private static final int INITIAL_FLIGHT = 4 * FRAGMENT_SIZE;
    /** Maximum number of queued and outstanding fragments. / 대기 및 미확인 조각의 최대 개수. */
    private static final int MAX_CHUNKS = 4096;
    /** Initial retransmission timeout in milliseconds. / 최초 재전송 타임아웃(밀리초). */
    private static final long INITIAL_RTO = 1000L;
    /** Maximum timeout in milliseconds. / 최대 재전송 타임아웃(밀리초). */
    private static final long MAX_RTO = 60000L;
    /** Maximum unanswered retransmissions per fragment. / 조각별 무응답 재전송 한도. */
    private static final int RETRANSMISSIONS = 10;

    /** Not-yet-emitted fragments in TSN order. / TSN 순번으로 보관한 미전송 조각. */
    private final ArrayDeque<SctpData> pending = new ArrayDeque<SctpData>();
    /** Emitted fragments retained until cumulatively acknowledged. / 누적 확인을 받을 때까지 보관한 송신 조각. */
    private final Map<Long, Sent> sent = new LinkedHashMap<Long, Sent>();
    /** Limit on one outgoing message. / 한 송신 메시지의 최대 크기. */
    private final int maximumMessage;
    /** Limit on the bytes reserved for queued and outstanding data. / 대기 및 미확인 데이터에 허용하는 총 바이트 크기. */
    private final int capacity;
    /** Bytes reserved for queued and outstanding data. / 대기 및 미확인 데이터가 점유하는 바이트 수. */
    private int buffered;
    /** Bytes in flight after subtracting gap acknowledgements. / 간격 확인을 고려한 미확인 전송 바이트 수. */
    private int inFlight;
    /** Last advertised window from the peer. / 상대가 마지막으로 알린 수신 윈도. */
    private long peerCredit;
    /** Next assignable TSN. / 다음에 할당할 TSN. */
    private long nextTsn;
    /** Highest TSN emitted so far. / 지금까지 보낸 마지막 TSN. */
    private long highestSent;
    /** Highest cumulatively acknowledged TSN. / 누적 확인된 마지막 TSN. */
    private long cumulativeAck;
    /** Whether a zero-window probe is waiting for its first RTO. / 수신 윈도 진단 전송의 첫 대기 중인지 여부. */
    private boolean waitingToProbe;
    /** Start of the probe delay on the transport clock. / 전송 시계에서 진단 대기를 시작한 시각. */
    private long probeSince;
    /** Whether acknowledgement retries were exhausted. / 확인 응답 재시도를 모두 소진했는지 여부. */
    private boolean failed;

    /** Creates a sender for one association. / 연관 하나의 송신기를 만든다.
     * @param initialTsn local first TSN / 로컬 최초 TSN
     * @param peerCredit initial window from the peer / 상대의 초기 수신 윈도
     * @param maximumMessage peer's bounded incoming message size / 상대의 최대 수신 메시지 크기
     * @param capacity maximum queued and outstanding payload bytes / 대기 및 미확인 페이로드의 최대 바이트 수 */
    SctpSender(long initialTsn, long peerCredit, int maximumMessage, int capacity) {
        if (initialTsn < 0 || initialTsn > MASK || peerCredit < 0 || peerCredit > MASK || maximumMessage < 1 || capacity < 1) {
            throw new IllegalArgumentException("Invalid SCTP send limits");
        }
        this.nextTsn = initialTsn;
        this.cumulativeAck = (initialTsn - 1) & MASK;
        this.highestSent = cumulativeAck;
        this.peerCredit = peerCredit;
        this.maximumMessage = maximumMessage;
        this.capacity = capacity;
    }

    /** Reserves a complete message and assigns consecutive TSNs to its fragments. / 메시지 전체를 예약하고 조각에 연속 TSN을 할당한다.
     * @param stream outgoing stream identifier / 송신 스트림 식별자
     * @param sequence stream sequence number / 스트림 순번
     * @param protocol payload protocol identifier / 페이로드 프로토콜 식별자
     * @param unordered whether ordered delivery is disabled / 비순차 전달 여부
     * @param payload nonempty message bytes / 비어 있지 않은 메시지 바이트
     * @return true if queued, false if the send queue is full / 대기열에 넣었으면 true, 용량이 없으면 false */
    boolean offer(int stream, int sequence, long protocol, boolean unordered, byte[] payload) {
        if (payload == null || payload.length == 0 || payload.length > maximumMessage || stream < 0 || stream > 65535
                || sequence < 0 || sequence > 65535 || protocol < 0 || protocol > MASK) {
            throw new IllegalArgumentException("Invalid SCTP outgoing message");
        }
        int fragments = (payload.length - 1) / FRAGMENT_SIZE + 1;
        if (failed || payload.length > capacity - buffered || fragments > MAX_CHUNKS - pending.size() - sent.size()) {
            return false;
        }
        // 메시지 전체가 대기열에 들어가는 경우에만 TSN 순서대로 조각을 배정한다.
        for (int offset = 0; offset < payload.length;) {
            int end = offset + Math.min(FRAGMENT_SIZE, payload.length - offset);
            int flags = (offset == 0 ? SctpData.BEGIN : 0) | (end == payload.length ? SctpData.END : 0);
            if (unordered) {
                flags |= SctpData.UNORDERED;
            }
            pending.add(new SctpData(nextTsn, stream, sequence, protocol, flags, Arrays.copyOfRange(payload, offset, end)));
            nextTsn = (nextTsn + 1) & MASK;
            offset = end;
        }
        buffered += payload.length;
        return true;
    }

    /** Selects the next DATA to send on the agreed transport. / 협상한 전송에서 보낼 다음 DATA를 선택한다.
     * @param now monotonic transport time in milliseconds / 밀리초 단위 단조 전송 시각
     * @return DATA to emit, or null if blocked or idle / 보낼 DATA, 대기 또는 유휴이면 null */
    SctpData poll(long now) {
        if (failed) {
            return null;
        }
        // 새 DATA에 앞서 대기 시간이 지난 미확인 조각을 다시 보낸다.
        for (Sent entry : sent.values()) {
            if (!entry.gapAcknowledged && now - entry.sentAt >= entry.rto) {
                if (entry.retries == RETRANSMISSIONS) {
                    failed = true;
                    return null;
                }
                entry.retries++;
                entry.sentAt = now;
                entry.rto = Math.min(MAX_RTO, entry.rto * 2);
                return entry.data;
            }
        }
        SctpData data = pending.peek();
        if (data == null || inFlight + data.payloadSize() > INITIAL_FLIGHT) {
            return null;
        }
        boolean probe = data.payloadSize() > peerCredit - inFlight;
        if (probe && !canProbe(now)) {
            return null;
        }
        waitingToProbe = false;
        pending.remove();
        sent.put(Long.valueOf(data.tsn), new Sent(data, now, probe));
        highestSent = data.tsn;
        inFlight += data.payloadSize();
        return data;
    }

    /** Applies a peer's cumulative and selective acknowledgements. / 상대의 누적 및 선택 확인을 적용한다.
     * @param sack parsed acknowledgement / 해석한 확인 응답 */
    void acknowledge(SctpSack sack) {
        long advance = distance(cumulativeAck, sack.cumulativeTsn);
        if (advance > distance(cumulativeAck, highestSent)) { // 이미 송신한 범위 밖의 누적 확인은 무시한다.
            return;
        }
        BitSet received = new BitSet();
        long remaining = distance(sack.cumulativeTsn, highestSent);
        int highestGap = 0;
        // 전송하지 않은 순번을 포함한 확인 응답은 상태를 바꾸지 않는다.
        for (Gap gap : sack.getGaps()) {
            if (gap.end > remaining) {
                return;
            }
            received.set(gap.start, gap.end + 1);
            highestGap = Math.max(highestGap, gap.end);
        }
        peerCredit = sack.receiveCredit;
        inFlight = 0;
        Iterator<Sent> iterator = sent.values().iterator();
        // 누적 확인된 조각만 해제한다. 선택 확인된 조각은 철회에 대비해 계속 보관한다.
        while (iterator.hasNext()) {
            Sent entry = iterator.next();
            if (distance(cumulativeAck, entry.data.tsn) <= advance) {
                buffered -= entry.data.payloadSize();
                iterator.remove();
                continue;
            }
            long offset = distance(sack.cumulativeTsn, entry.data.tsn);
            if (offset <= highestGap) {
                entry.gapAcknowledged = received.get((int) offset);
            } else if (advance != 0 || highestGap == 0) {
                entry.gapAcknowledged = false;
            }
            if (!entry.gapAcknowledged) {
                inFlight += entry.data.payloadSize();
            }
            if (entry.probe) { // 상대가 응답을 계속하는 동안 수신 용량 진단은 연결 실패로 세지 않는다.
                entry.retries = 0;
            }
        }
        cumulativeAck = sack.cumulativeTsn;
    }

    /** Applies the cumulative TSN carried by SHUTDOWN without changing the peer's window. / 상대 윈도를 바꾸지 않고 SHUTDOWN의 누적 TSN을 적용한다.
     * @param cumulative cumulative acknowledgement / 누적 확인 순번 */
    void acknowledgeShutdown(long cumulative) {
        acknowledge(new SctpSack(cumulative, peerCredit, new Gap[0], new long[0]));
    }

    /** Returns whether a probe is due with no data outstanding. / 미확인 DATA가 없고 수신 용량 진단을 보낼 시점인지 확인한다.
     * @param now monotonic transport time / 단조 전송 시각
     * @return whether one probe can be sent now / 지금 진단 전송을 한 번 할 수 있는지 여부 */
    private boolean canProbe(long now) {
        if (!sent.isEmpty()) {
            return false;
        }
        if (!waitingToProbe) {
            waitingToProbe = true;
            probeSince = now;
        }
        return now - probeSince >= INITIAL_RTO;
    }

    /** Returns the payload reservation across queued and outstanding messages. / 대기 및 미확인 메시지가 점유하는 페이로드 크기를 반환한다.
     * @return payload bytes reserved / 예약한 페이로드 바이트 수 */
    int getBufferedBytes() {
        return buffered;
    }

    /** Returns the most recent assigned TSN, including queued DATA. / 대기 DATA까지 포함해 가장 최근 할당한 TSN을 반환한다.
     * @return last assigned TSN / 마지막 할당 TSN */
    long getLastAssignedTsn() {
        return (nextTsn - 1) & MASK;
    }

    /** Counts application bytes that have not yet been sent on a stream. / 스트림에서 아직 보내지 않은 응용 데이터 바이트를 센다.
     * @param stream outgoing stream number / 송신 스트림 번호
     * @return queued user bytes / 대기 사용자 바이트 수 */
    int pendingUserBytes(int stream) {
        int bytes = 0;
        // DCEP 제어와 빈 사용자 메시지의 내부 표식은 응용 바이트 집계에서 제외한다.
        for (SctpData data : pending) {
            if (data.stream == stream && (data.protocol == DcepMessage.PPID_TEXT || data.protocol == DcepMessage.PPID_BINARY)) {
                bytes += data.payloadSize();
            }
        }
        return bytes;
    }

    /** Returns whether the peer exhausted its retry budget. / 상대가 재시도 한도를 모두 소진했는지 반환한다.
     * @return true after retry exhaustion / 재시도 소진 시 true */
    boolean isFailed() {
        return failed;
    }

    /** Calculates the forward TSN distance. / TSN이 증가하는 방향의 거리를 계산한다.
     * @param from starting TSN / 시작 TSN
     * @param to ending TSN / 끝 TSN
     * @return unsigned distance / 부호 없는 거리 */
    private static long distance(long from, long to) {
        return (to - from) & MASK;
    }

    /** A sent fragment retained for timeout or SACK reneging. / 타임아웃 또는 SACK 철회에 대비해 보관한 송신 조각. */
    private static final class Sent {
        /** Retained fragment. / 보관한 조각. */
        final SctpData data;
        /** Whether the fragment was sent as a window probe. / 수신 용량 진단용으로 보낸 조각인지 여부. */
        final boolean probe;
        /** Time of most recent emission. / 마지막 전송 시각. */
        long sentAt;
        /** Current retransmission timeout. / 현재 재전송 타임아웃. */
        long rto = INITIAL_RTO;
        /** Retry count since the first transmission. / 최초 전송 이후의 재시도 횟수. */
        int retries;
        /** Whether a SACK reported the fragment in a gap block. / SACK의 수신 구간에 포함된 조각인지 여부. */
        boolean gapAcknowledged;

        /** Tracks a newly emitted DATA chunk. / 새로 보낸 DATA 청크를 추적한다.
         * @param data emitted fragment / 전송한 조각
         * @param sentAt monotonic emission time / 단조 전송 시각
         * @param probe whether this was a window probe / 수신 용량 진단용인지 여부 */
        Sent(SctpData data, long sentAt, boolean probe) {
            this.data = data;
            this.sentAt = sentAt;
            this.probe = probe;
        }
    }
}
