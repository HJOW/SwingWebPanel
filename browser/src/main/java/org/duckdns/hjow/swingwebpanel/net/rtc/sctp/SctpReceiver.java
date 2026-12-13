package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpSack.Gap;

/** Bounded receive window for legacy SCTP DATA fragments. / 기존 SCTP DATA 조각을 위한 유한 수신 윈도. */
final class SctpReceiver {
    /** Bit mask for modular TSN arithmetic. / TSN 모듈러 연산의 비트 마스크. */
    private static final long TSN_MASK = 0xffffffffL;
    /** Maximum representable SACK gap offset. / SACK 간격에서 표현할 수 있는 최대 오프셋. */
    private static final int MAX_GAP = 65535;
    /** Maximum number of slots occupied by out-of-order fragments. / 역순 조각이 차지할 수 있는 최대 슬롯 수. */
    private static final int MAX_PENDING = 4096;
    /** Gap plus duplicate entries fitting a conservative SACK size. / 보수적인 SACK 크기에 담을 수 있는 간격 및 중복 항목 수. */
    private static final int MAX_REPORT = 250;
    /** Maximum reported duplicates waiting for the next SACK. / 다음 SACK까지 기다리는 중복 순번의 최대 수. */
    private static final int MAX_DUPLICATES = 64;
    /** Known first and last fragment flags. / 알려진 첫·끝 조각 플래그. */
    private static final int COMPLETE = SctpData.BEGIN | SctpData.END;

    /** Receive payload capacity in bytes. / 바이트 단위 수신 페이로드 용량. */
    private final int capacity;
    /** Maximum SCTP user message size accepted locally. / 로컬에서 허용하는 SCTP 사용자 메시지 최대 크기. */
    private final int maximumMessage;
    /** Fragments received after the next missing TSN. / 다음 누락 TSN 뒤에서 도착한 조각. */
    private final Map<Long, SctpData> pending = new HashMap<Long, SctpData>();
    /** Recently seen duplicate TSNs, bounded independently of fragments. / 조각 개수와 별도로 한도를 두는 최근 중복 TSN. */
    private final List<Long> duplicates = new ArrayList<Long>();
    /** Payload bytes held by out-of-order fragments. / 역순 조각이 점유하는 페이로드 바이트 수. */
    private int pendingBytes;
    /** Completed ordered messages waiting on their own stream. / 해당 스트림의 순서를 기다리는 완성 순차 메시지. */
    private final Map<Integer, OrderedStream> streams = new HashMap<Integer, OrderedStream>();
    /** Payload held for missing stream sequence numbers. / 누락 스트림 순번으로 인해 보관하는 페이로드 바이트. */
    private int waitingBytes;
    /** Last TSN received without a preceding gap. / 앞에 간격이 없이 수신한 마지막 TSN. */
    private long cumulative;
    /** Message under construction in consecutive TSN order. / 연속 TSN 순서로 조립 중인 메시지. */
    private Assembly assembly;

    /** Creates a receiver for one association. / 연관 하나의 수신기를 만든다.
     * @param initialTsn first TSN negotiated with the peer / 상대와 협상한 첫 TSN
     * @param capacity payload capacity in bytes / 바이트 단위 페이로드 용량
     * @param maximumMessage accepted SCTP message size / 허용하는 SCTP 메시지 크기 */
    SctpReceiver(long initialTsn, int capacity, int maximumMessage) {
        if (initialTsn < 0 || initialTsn > TSN_MASK || maximumMessage < 1 || capacity < maximumMessage) {
            throw new IllegalArgumentException("Invalid SCTP receive limits");
        }
        this.cumulative = (initialTsn - 1) & TSN_MASK;
        this.capacity = capacity;
        this.maximumMessage = maximumMessage;
    }

    /** Accepts one fragment and returns newly completed messages. / 조각 하나를 받아 새로 조립된 메시지를 반환한다.
     * @param data a checked DATA chunk / 검사한 DATA 청크
     * @param completed destination for messages owned by the caller / 호출자가 소유하는 완료 메시지의 대상 */
    void receive(SctpData data, List<Message> completed) {
        long offset = distance(data.tsn);
        Long key = Long.valueOf(data.tsn);
        if (offset == 0 || offset >= 0x80000000L || pending.containsKey(key)) {
            if (duplicates.size() < MAX_DUPLICATES) {
                duplicates.add(key);
            }
            return;
        }
        if (data.payloadSize() > maximumMessage) {
            throw new IllegalArgumentException("SCTP received fragment exceeds message limit");
        }
        if (offset != 1) {
            // 누락된 순번부터 최대 크기의 메시지를 재조립할 수 있도록 용량을 남긴다.
            int reserve = maximumMessage - assembledSize();
            if (offset <= MAX_GAP && pending.size() < MAX_PENDING && data.payloadSize() <= credit() - reserve) {
                pending.put(key, data);
                pendingBytes += data.payloadSize();
            }
            return;
        }
        if (data.payloadSize() > credit()) {
            return;
        }
        // 끊겼던 연속 구간이 복구되면 버퍼에서 조각을 꺼내 순서대로 조립한다.
        consume(data, completed);
        while (true) {
            SctpData next = pending.remove(Long.valueOf((cumulative + 1) & TSN_MASK));
            if (next == null) {
                break;
            }
            pendingBytes -= next.payloadSize();
            consume(next, completed);
        }
    }

    /** Advertises available payload credit and the closest receive gaps. / 사용 가능한 페이로드 용량과 가까운 수신 간격을 알린다.
     * @return selective acknowledgement snapshot / 선택 확인 응답 스냅샷 */
    SctpSack acknowledge() {
        int[] offsets = new int[pending.size()];
        int count = 0;
        // 절대 TSN을 정렬하지 않고 누적 지점 기준의 오프셋을 정렬해 랩을 처리한다.
        for (Long tsn : pending.keySet()) {
            offsets[count++] = (int) distance(tsn.longValue());
        }
        Arrays.sort(offsets);
        List<Gap> gaps = new ArrayList<Gap>();
        int index = 0;
        // 가까운 연속 오프셋을 한 구간으로 묶고 보고 크기를 제한한다.
        while (index < offsets.length && gaps.size() < MAX_REPORT) {
            int start = offsets[index++];
            int end = start;
            // 같은 구간의 연속 오프셋을 합친다.
            while (index < offsets.length && offsets[index] == end + 1) {
                end = offsets[index++];
            }
            gaps.add(new Gap(start, end));
        }
        long[] reportedDuplicates = new long[Math.min(duplicates.size(), MAX_REPORT - gaps.size())];
        // 실제로 보고한 중복 순번만 목록에서 지운다.
        for (int i = 0; i < reportedDuplicates.length; i++) {
            reportedDuplicates[i] = duplicates.get(i).longValue();
        }
        duplicates.subList(0, reportedDuplicates.length).clear();
        return new SctpSack(cumulative, credit(), gaps.toArray(new Gap[gaps.size()]), reportedDuplicates);
    }

    /** Returns the latest cumulatively received TSN. / 연속 수신한 마지막 TSN을 반환한다.
     * @return cumulative TSN / 누적 TSN */
    long getCumulativeTsn() {
        return cumulative;
    }

    /** Resets incoming sequence state after an accepted stream reset. / 수락한 스트림 재설정 뒤 수신 순번 상태를 초기화한다.
     * @param reset stream IDs, empty for every stream / 스트림 ID 목록. 비어 있으면 모든 스트림 */
    void resetStreams(int[] reset) {
        if (reset.length == 0) {
            streams.clear();
            waitingBytes = 0;
            assembly = null;
            return;
        }
        for (int id : reset) { // 선택한 스트림의 대기 목록만 해제한다.
            OrderedStream previous = streams.remove(Integer.valueOf(id));
            if (previous != null) {
                waitingBytes -= previous.waitingBytes;
            }
            if (assembly != null && assembly.stream == id) {
                assembly = null;
            }
        }
    }

    /** Returns the next payload credit after accounting for partial messages. / 일부 조립된 메시지를 반영한 남은 페이로드 용량을 반환한다.
     * @return size of the remaining advertised window in bytes / 바이트 단위 남은 광고 윈도 크기 */
    private int credit() {
        return capacity - pendingBytes - assembledSize() - waitingBytes;
    }

    /** Returns the bytes in the partial message. / 일부 조립 중인 메시지의 바이트 수를 반환한다.
     * @return byte count / 바이트 수 */
    private int assembledSize() {
        return assembly == null ? 0 : assembly.payload.size();
    }

    /** Calculates distance forward from the last cumulative TSN. / 마지막 누적 TSN에서 앞으로의 거리를 계산한다.
     * @param tsn transmission sequence number / 전송 순번
     * @return unsigned modular distance / 부호 없는 모듈러 거리 */
    private long distance(long tsn) {
        return (tsn - cumulative) & TSN_MASK;
    }

    /** Reassembles the next consecutive fragment. / 다음 연속 조각을 재조립한다.
     * @param data fragment at the next TSN / 다음 TSN의 조각
     * @param completed destination for completed messages / 완성된 메시지의 대상 */
    private void consume(SctpData data, List<Message> completed) {
        int fragments = data.flags & COMPLETE;
        if ((fragments & SctpData.BEGIN) != 0) {
            if (assembly != null) {
                throw new IllegalArgumentException("Interleaved SCTP DATA would invalidate the current message");
            }
            if (fragments == COMPLETE) {
                deliver(new Message(data.stream, data.streamSequence, data.protocol, data.flags, data.getPayload()), completed);
            } else {
                assembly = new Assembly(data);
            }
        } else { // 첫 조각과 같은 스트림 및 메시지 식별자인지 확인한 뒤에만 내용을 붙인다.
            if (assembly == null || !assembly.matches(data) || data.payloadSize() > maximumMessage - assembledSize()) {
                throw new IllegalArgumentException("Invalid SCTP fragmented message");
            }
            data.appendTo(assembly.payload);
            if ((fragments & SctpData.END) != 0) {
                deliver(new Message(assembly.stream, assembly.sequence, assembly.protocol, assembly.flags,
                        assembly.payload.toByteArray()), completed);
                assembly = null;
            }
        }
        cumulative = data.tsn;
    }

    /** Applies each stream's sequence to a complete message. / 완성 메시지에 해당 스트림의 순번을 적용한다.
     * @param message assembled message / 조립한 메시지
     * @param completed application delivery list / 응용 전달 목록 */
    private void deliver(Message message, List<Message> completed) {
        if (message.unordered) {
            completed.add(message);
            return;
        }
        Integer id = Integer.valueOf(message.stream);
        OrderedStream stream = streams.get(id);
        if (stream == null) {
            stream = new OrderedStream();
            streams.put(id, stream);
        }
        int distance = (message.sequence - stream.next) & 0xffff;
        if (distance >= 0x8000) { // 이미 넘긴 SSN은 새 메시지로 전달하지 않는다.
            return;
        }
        if (distance != 0) {
            Integer key = Integer.valueOf(message.sequence);
            if (!stream.waiting.containsKey(key)) {
                stream.waiting.put(key, message);
                stream.waitingBytes += message.bytes.length;
                waitingBytes += message.bytes.length;
            }
            return;
        }
        completed.add(message);
        stream.next = (stream.next + 1) & 0xffff;
        Message next;
        while ((next = stream.waiting.remove(Integer.valueOf(stream.next))) != null) { // 간격 복구 뒤 같은 스트림의 순차 메시지를 꺼낸다.
            stream.next = (stream.next + 1) & 0xffff;
            stream.waitingBytes -= next.bytes.length;
            waitingBytes -= next.bytes.length;
            completed.add(next);
        }
    }

    /** Independent sequence and backlog for one incoming stream. / 수신 스트림 하나의 독립 순번과 대기 목록. */
    private static final class OrderedStream {
        /** Next ordered message sequence number. / 다음 순차 메시지 순번. */
        private int next;
        /** Complete messages following a missing sequence. / 누락 순번 뒤의 완성 메시지. */
        private final Map<Integer, Message> waiting = new HashMap<Integer, Message>();
        /** Byte credit reserved by this stream. / 이 스트림이 점유한 바이트 크레딧. */
        private int waitingBytes;
    }

    /** Partial message and identity shared by its fragments. / 조각이 공유하는 식별자와 일부 조립된 메시지. */
    private static final class Assembly {
        /** Source stream number. / 발신 스트림 번호. */
        final int stream;
        /** Sequence within the stream for ordered messages. / 순서가 있는 메시지의 스트림 내 순번. */
        final int sequence;
        /** Application protocol identifier. / 응용 프로토콜 식별자. */
        final long protocol;
        /** Unordered flag, if set. / 설정된 비순차 플래그. */
        final int flags;
        /** Consecutive message bytes. / 연속해서 받은 메시지 바이트. */
        final ByteArrayOutputStream payload;

        /** Collects the first fragment. / 첫 조각을 모은다.
         * @param first START-marked DATA chunk / 시작 표시 DATA 청크 */
        Assembly(SctpData first) {
            stream = first.stream;
            sequence = first.streamSequence;
            protocol = first.protocol;
            flags = first.flags & SctpData.UNORDERED;
            payload = new ByteArrayOutputStream(first.payloadSize());
            first.appendTo(payload);
        }

        /** Checks fragment membership, ignoring SSN for unordered messages. / 조각이 같은 메시지인지 확인하며 비순차 메시지에서는 SSN을 무시한다.
         * @param data next fragment / 다음 조각
         * @return true if the same message continues / 같은 메시지가 이어지는지 여부 */
        boolean matches(SctpData data) {
            return data.stream == stream && data.protocol == protocol && (data.flags & SctpData.UNORDERED) == flags
                    && (flags != 0 || data.streamSequence == sequence);
        }
    }

    /** Reassembled user message. / 재조립된 사용자 메시지. */
    static final class Message {
        /** Source stream number. / 발신 스트림 번호. */
        final int stream;
        /** Stream sequence number for ordered delivery. / 순서 있는 전달에 쓰는 스트림 순번. */
        final int sequence;
        /** Application protocol identifier. / 응용 프로토콜 식별자. */
        final long protocol;
        /** Whether SCTP stream ordering is disabled for the message. / 메시지가 비순차 전달인지 여부. */
        final boolean unordered;
        /** Owned user payload bytes. / 소유한 사용자 페이로드 바이트. */
        final byte[] bytes;

        /** Captures a complete message. / 완전한 메시지를 확보한다.
         * @param stream source stream number / 발신 스트림 번호
         * @param sequence stream sequence / 스트림 순번
         * @param protocol application protocol / 응용 프로토콜
         * @param flags ordering flags / 순서 플래그
         * @param bytes owned payload bytes / 소유한 페이로드 바이트 */
        Message(int stream, int sequence, long protocol, int flags, byte[] bytes) {
            this.stream = stream;
            this.sequence = sequence;
            this.protocol = protocol;
            this.unordered = (flags & SctpData.UNORDERED) != 0;
            this.bytes = bytes;
        }
    }
}
