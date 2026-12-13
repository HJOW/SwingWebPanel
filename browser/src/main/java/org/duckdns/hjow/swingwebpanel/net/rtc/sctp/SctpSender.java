package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpSack.Gap;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpForwardTsn.Entry;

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
    /** Number of skipped ordered streams fitting one conservative control datagram. / 보수적인 제어 데이터그램 하나에 넣을 수 있는 생략 순차 스트림 수. */
    private static final int MAX_FORWARD_STREAMS = (FRAGMENT_SIZE - 4) / 4;

    /** Not-yet-emitted fragments in TSN order. / TSN 순번으로 보관한 미전송 조각. */
    private final ArrayDeque<Fragment> pending = new ArrayDeque<Fragment>();
    /** Emitted fragments retained until cumulatively acknowledged. / 누적 확인을 받을 때까지 보관한 송신 조각. */
    private final Map<Long, Fragment> sent = new LinkedHashMap<Long, Fragment>();
    /** Number of live partially reliable payload fragments. / 활성 부분 신뢰 페이로드 조각의 수. */
    private int partialFragments;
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
    /** The last sent FORWARD TSN, retained until the peer acknowledges it. / 상대가 확인할 때까지 보관하는 마지막 송신 FORWARD TSN. */
    private SctpForwardTsn forwardSent;
    /** Last emission time of the outstanding FORWARD TSN. / 미확인 FORWARD TSN의 마지막 송신 시각. */
    private long forwardSentAt;
    /** Retry timeout of the outstanding FORWARD TSN. / 미확인 FORWARD TSN의 재전송 타임아웃. */
    private long forwardRto;
    /** Number of timed retries of the outstanding FORWARD TSN. / 미확인 FORWARD TSN의 시간 초과 재전송 수. */
    private int forwardRetries;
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
        return offer(stream, sequence, protocol, unordered, payload, -1, -1, 0);
    }

    /** Queues a complete message with an optional partial reliability policy. / 선택 부분 신뢰 정책을 적용해 완전한 메시지를 예약한다.
     * @param stream outgoing stream identifier / 송신 스트림 식별자
     * @param sequence stream sequence number / 스트림 순번
     * @param protocol payload protocol identifier / 페이로드 프로토콜 식별자
     * @param unordered whether ordered delivery is disabled / 비순차 전달 여부
     * @param payload nonempty message bytes / 비어 있지 않은 메시지 바이트
     * @param lifetime lifetime in milliseconds or minus one / 밀리초 수명 또는 -1
     * @param retransmits retry limit or minus one / 재전송 한도 또는 -1
     * @param now monotonic queue time in milliseconds / 밀리초 단위 단조 예약 시각
     * @return whether the queue accepted the message / 대기열의 메시지 수락 여부 */
    boolean offer(int stream, int sequence, long protocol, boolean unordered, byte[] payload,
            long lifetime, long retransmits, long now) {
        if (payload == null || payload.length == 0 || payload.length > maximumMessage || stream < 0 || stream > 65535
                || sequence < 0 || sequence > 65535 || protocol < 0 || protocol > MASK
                || lifetime < -1 || lifetime > MASK || retransmits < -1 || retransmits > MASK || (lifetime >= 0 && retransmits >= 0)) {
            throw new IllegalArgumentException("Invalid SCTP outgoing message");
        }
        int fragments = (payload.length - 1) / FRAGMENT_SIZE + 1;
        if (failed || payload.length > capacity - buffered || fragments > MAX_CHUNKS - pending.size() - sent.size()) {
            return false;
        }
        Reliability policy = lifetime < 0 && retransmits < 0 ? null : new Reliability(lifetime, retransmits, now);
        // 메시지 전체가 대기열에 들어가는 경우에만 TSN 순서대로 조각을 배정한다.
        for (int offset = 0; offset < payload.length;) {
            int end = offset + Math.min(FRAGMENT_SIZE, payload.length - offset);
            int flags = (offset == 0 ? SctpData.BEGIN : 0) | (end == payload.length ? SctpData.END : 0);
            if (unordered) {
                flags |= SctpData.UNORDERED;
            }
            SctpData data = new SctpData(nextTsn, stream, sequence, protocol, flags, Arrays.copyOfRange(payload, offset, end));
            pending.add(new Fragment(data, policy));
            nextTsn = (nextTsn + 1) & MASK;
            offset = end;
        }
        buffered += payload.length;
        if (policy != null) {
            partialFragments += fragments;
        }
        return true;
    }

    /** Selects the next DATA to send on the agreed transport. / 협상한 전송에서 보낼 다음 DATA를 선택한다.
     * @param now monotonic transport time in milliseconds / 밀리초 단위 단조 전송 시각
     * @return DATA to emit, or null if blocked or idle / 보낼 DATA, 대기 또는 유휴이면 null */
    SctpData poll(long now) {
        if (failed) {
            return null;
        }
        expire(now);
        moveAbandonedHead();
        // 새 DATA에 앞서 대기 시간이 지난 미확인 조각을 다시 보낸다.
        for (Fragment entry : sent.values()) {
            if (entry.data != null && !entry.gapAcknowledged && now - entry.sentAt >= entry.rto) {
                if (entry.retries >= RETRANSMISSIONS) {
                    failed = true;
                    return null;
                }
                entry.retries++;
                entry.sentAt = now;
                entry.rto = Math.min(MAX_RTO, entry.rto * 2);
                return entry.data;
            }
        }
        Fragment first = pending.peek();
        if (first == null || inFlight + first.data.payloadSize() > INITIAL_FLIGHT) {
            return null;
        }
        SctpData data = first.data;
        boolean probe = data.payloadSize() > peerCredit - inFlight;
        if (probe && !canProbe(now)) {
            return null;
        }
        waitingToProbe = false;
        pending.remove();
        first.sentAt = now;
        first.probe = probe;
        sent.put(Long.valueOf(data.tsn), first);
        highestSent = data.tsn;
        inFlight += data.payloadSize();
        return data;
    }

    /** Selects a forward point or retransmits an unconfirmed FORWARD TSN. / 전달 지점을 선택하거나 미확인 FORWARD TSN을 재전송한다.
     * @param now monotonic transport time in milliseconds / 밀리초 단위 단조 전송 시각
     * @return forward acknowledgement control or null / 전달 확인 제어 또는 null */
    SctpForwardTsn pollForward(long now) {
        if (failed) {
            return null;
        }
        expire(now);
        moveAbandonedHead();
        if (sent.isEmpty() || sent.values().iterator().next().data != null) {
            return null;
        }
        long advanced = cumulativeAck;
        Map<Integer, Entry> streams = new LinkedHashMap<Integer, Entry>();
        for (Fragment fragment : sent.values()) { // 신뢰 데이터나 아직 전송하지 않은 간격을 넘어가면 안 된다.
            if (fragment.data != null || distance(advanced, fragment.tsn) != 1) {
                break;
            }
            if (fragment.ordered) {
                Integer stream = Integer.valueOf(fragment.stream);
                if (streams.size() == MAX_FORWARD_STREAMS && !streams.containsKey(stream)) {
                    break;
                }
                streams.put(stream, new Entry(fragment.stream, fragment.sequence));
            }
            advanced = fragment.tsn;
        }
        if (advanced == cumulativeAck) {
            return null;
        }
        if (forwardSent != null && forwardSent.cumulativeTsn == advanced) {
            if (now - forwardSentAt < forwardRto) {
                return null;
            }
            if (forwardRetries >= RETRANSMISSIONS) {
                failed = true;
                return null;
            }
            forwardRetries++;
            forwardRto = Math.min(MAX_RTO, forwardRto * 2);
        } else {
            forwardSent = new SctpForwardTsn(advanced, streams.values().toArray(new Entry[streams.size()]));
            forwardRetries = 0;
            forwardRto = INITIAL_RTO;
        }
        forwardSentAt = now;
        if (distance(cumulativeAck, advanced) > distance(cumulativeAck, highestSent)) {
            highestSent = advanced;
        }
        return forwardSent;
    }

    /** Marks all remaining fragments of an expired message abandoned. / 만료한 메시지의 남은 모든 조각을 포기 처리한다.
     * @param now monotonic transport time / 단조 전송 시각 */
    private void expire(long now) {
        if (partialFragments == 0) {
            return;
        }
        boolean expired = false;
        for (Fragment fragment : pending) { // 유효 시간이 끝난 미전송 메시지를 확인한다.
            expired |= fragment.markExpired(now, false);
        }
        for (Fragment fragment : sent.values()) { // 유효 시간과 재전송 한도를 보낸 조각에 적용한다.
            expired |= fragment.markExpired(now, true);
        }
        if (expired) {
            for (Fragment fragment : pending) { // 한 조각이 만료하면 같은 메시지의 미전송 페이로드를 모두 해제한다.
                releaseAbandoned(fragment, false);
            }
            for (Fragment fragment : sent.values()) { // 같은 메시지의 미확인 페이로드도 해제한다.
                releaseAbandoned(fragment, true);
            }
        }
    }

    /** Releases abandoned payload while remembering its TSN for the forward chunk. / 전달 청크에 넣을 TSN을 유지하며 포기 페이로드를 해제한다.
     * @param fragment fragment to inspect / 검사할 조각
     * @param emitted whether it contributed to in-flight accounting / 미확인 바이트 회계에 포함됐는지 여부 */
    private void releaseAbandoned(Fragment fragment, boolean emitted) {
        SctpData data = fragment.data;
        if (data != null && fragment.policy != null && fragment.policy.abandoned) {
            if (emitted && !fragment.gapAcknowledged) {
                inFlight -= data.payloadSize();
            }
            buffered -= data.payloadSize();
            partialFragments--;
            fragment.data = null;
        }
    }

    /** Moves discarded queued TSNs into the acknowledged serial history. / 폐기한 대기 TSN을 확인용 순번 기록에 옮긴다. */
    private void moveAbandonedHead() {
        while (!pending.isEmpty() && pending.peek().data == null) { // 연속해서 포기한 대기 조각만 전진시킨다.
            Fragment fragment = pending.remove();
            sent.put(Long.valueOf(fragment.tsn), fragment);
        }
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
        Iterator<Fragment> iterator = sent.values().iterator();
        // 누적 확인된 조각만 해제한다. 선택 확인된 조각은 철회에 대비해 계속 보관한다.
        while (iterator.hasNext()) {
            Fragment entry = iterator.next();
            if (distance(cumulativeAck, entry.tsn) <= advance) {
                if (entry.data != null) {
                    buffered -= entry.data.payloadSize();
                    if (entry.policy != null) {
                        partialFragments--;
                    }
                }
                iterator.remove();
                continue;
            }
            if (entry.data == null) {
                continue;
            }
            long offset = distance(sack.cumulativeTsn, entry.tsn);
            if (offset <= highestGap) {
                entry.gapAcknowledged = received.get((int) offset);
            } else if (advance != 0 || highestGap == 0) {
                entry.gapAcknowledged = false;
            }
            if (!entry.gapAcknowledged) {
                inFlight += entry.data.payloadSize();
            }
            if (entry.probe && entry.policy == null) { // 신뢰 전송의 수신 용량 진단은 상대가 응답하면 연결 실패로 세지 않는다.
                entry.retries = 0;
            }
        }
        if (forwardSent != null && distance(cumulativeAck, forwardSent.cumulativeTsn) <= advance) {
            forwardSent = null;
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

    /** Reports whether all assigned TSNs have been cumulatively acknowledged. / 할당한 모든 TSN의 누적 확인을 받았는지 반환한다.
     * @return true if there is no pending DATA or FORWARD TSN / 대기 DATA나 FORWARD TSN이 없으면 true */
    boolean isDrained() {
        return pending.isEmpty() && sent.isEmpty();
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
        for (Fragment fragment : pending) {
            SctpData data = fragment.data;
            if (data != null && data.stream == stream && (data.protocol == DcepMessage.PPID_TEXT || data.protocol == DcepMessage.PPID_BINARY)) {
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

    /** Message-wide expiration shared by all fragments. / 모든 조각이 공유하는 메시지 단위 만료 정보. */
    private static final class Reliability {
        /** Optional lifetime in milliseconds. / 밀리초 단위 선택 수명. */
        final long lifetime;
        /** Optional limit on retransmissions. / 선택 재전송 한도. */
        final long retransmits;
        /** Monotonic time when the message entered the queue. / 메시지가 대기열에 들어온 단조 시각. */
        final long queuedAt;
        /** Whether any fragment caused the message to be abandoned. / 조각 하나로 메시지 전체가 포기됐는지 여부. */
        boolean abandoned;

        /** Captures one outgoing policy. / 송신 정책 하나를 보관한다.
         * @param lifetime optional lifetime in milliseconds / 밀리초 단위 선택 수명
         * @param retransmits optional retry limit / 선택 재전송 한도
         * @param queuedAt monotonic queue time / 단조 예약 시각 */
        Reliability(long lifetime, long retransmits, long queuedAt) {
            this.lifetime = lifetime;
            this.retransmits = retransmits;
            this.queuedAt = queuedAt;
        }
    }

    /** Fragment state kept until the peer acknowledges its TSN. / 상대가 TSN을 확인할 때까지 보관하는 조각 상태. */
    private static final class Fragment {
        /** Retained fragment or null after abandonment. / 보관한 조각. 포기한 뒤에는 null. */
        SctpData data;
        /** Assigned transmission sequence number. / 할당한 전송 순번. */
        final long tsn;
        /** Stream identifier retained after abandoning bytes. / 바이트 포기 뒤에도 보관한 스트림 식별자. */
        final int stream;
        /** Stream sequence retained after abandoning bytes. / 바이트 포기 뒤에도 보관한 스트림 순번. */
        final int sequence;
        /** Whether to report the stream on a FORWARD TSN. / FORWARD TSN에 스트림을 보고할지 여부. */
        final boolean ordered;
        /** Shared partial reliability state, or null for reliable data. / 공유 부분 신뢰 상태. 신뢰 데이터면 null. */
        final Reliability policy;
        /** Whether the fragment was sent as a window probe. / 수신 용량 진단용으로 보낸 조각인지 여부. */
        boolean probe;
        /** Time of most recent emission. / 마지막 전송 시각. */
        long sentAt;
        /** Current retransmission timeout. / 현재 재전송 타임아웃. */
        long rto = INITIAL_RTO;
        /** Retry count since the first transmission. / 최초 전송 이후의 재시도 횟수. */
        int retries;
        /** Whether a SACK reported the fragment in a gap block. / SACK의 수신 구간에 포함된 조각인지 여부. */
        boolean gapAcknowledged;

        /** Tracks an assigned DATA fragment. / 할당한 DATA 조각을 추적한다.
         * @param data assigned fragment / 할당한 조각
         * @param policy optional partial reliability rule / 선택 부분 신뢰 규칙 */
        Fragment(SctpData data, Reliability policy) {
            this.data = data;
            tsn = data.tsn;
            stream = data.stream;
            sequence = data.streamSequence;
            ordered = (data.flags & SctpData.UNORDERED) == 0;
            this.policy = policy;
        }

        /** Flags a whole message if this fragment exceeded its policy. / 조각이 정책을 초과하면 메시지 전체에 표시한다.
         * @param now monotonic transport time / 단조 전송 시각
         * @param emitted whether the fragment has been sent / 조각을 송신했는지 여부
         * @return true if a message newly expired / 새로 만료한 메시지가 있으면 true */
        boolean markExpired(long now, boolean emitted) {
            if (data == null || policy == null || policy.abandoned) {
                return false;
            }
            if ((policy.lifetime >= 0 && now - policy.queuedAt >= policy.lifetime)
                    || (emitted && !gapAcknowledged && policy.retransmits >= 0 && retries >= policy.retransmits && now - sentAt >= rto)) {
                policy.abandoned = true;
                return true;
            }
            return false;
        }
    }
}
