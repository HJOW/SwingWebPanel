package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.ArrayDeque;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReconfig.Parameter;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReconfig.Request;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReconfig.Response;

/** One association's acknowledged and retried stream reconfiguration requests. / 한 연관에서 확인 응답과 재시도를 처리하는 스트림 재구성 요청. */
final class SctpStreamResets {
    /** Unsigned mask for modular request and data sequence numbers. / 요청과 DATA 순번 연산의 부호 없는 마스크. */
    private static final long MASK = 0xffffffffL;
    /** Initial retransmission timeout in milliseconds. / 최초 재전송 타임아웃(밀리초). */
    private static final long INITIAL_RTO = 1000L;
    /** Maximum retransmission timeout in milliseconds. / 재전송 타임아웃 한도(밀리초). */
    private static final long MAX_RTO = 60000L;
    /** Number of retry attempts before reporting a failed reset. / 재설정 실패를 보고하기 전 재시도 횟수. */
    private static final int MAX_RETRIES = 10;

    /** Queue of outgoing stream IDs whose SSNs must be reset. / 송신 SSN을 재설정할 스트림 ID 대기열. */
    private final ArrayDeque<Integer> queued = new ArrayDeque<Integer>();
    /** Number of negotiated incoming SCTP streams. / 협상한 수신 SCTP 스트림 수. */
    private final int inboundStreams;
    /** Next available local reset sequence. / 다음에 할당할 로컬 재설정 순번. */
    private long nextLocal;
    /** Next expected peer request sequence. / 예상하는 다음 상대 요청 순번. */
    private long nextPeer;
    /** One outstanding local request, if any. / 아직 확인되지 않은 로컬 요청 하나. */
    private Request outgoing;
    /** Previous peer request response retained for duplicate requests. / 중복 요청에 답하기 위해 보관한 이전 상대 요청의 응답. */
    private Response previous;
    /** Peer request waiting for all earlier DATA to arrive. / 이전 DATA가 모두 오기까지 대기하는 상대 요청. */
    private Request deferred;
    /** Most recent request send or in-progress response time. / 최근 요청 전송 또는 진행 중 응답 시각. */
    private long sentAt;
    /** Current retransmission timeout. / 현재 재전송 타임아웃. */
    private long rto;
    /** Number of retries for the current local request. / 현재 로컬 요청의 재시도 횟수. */
    private int retries;

    /** Initializes request numbering from the association's initial TSNs. / 연관의 최초 TSN으로 요청 순번을 초기화한다.
     * @param localTsn local initial TSN / 로컬 최초 TSN
     * @param peerTsn peer initial TSN / 상대 최초 TSN
     * @param inboundStreams number of incoming streams / 수신 스트림 수 */
    SctpStreamResets(long localTsn, long peerTsn, int inboundStreams) {
        this.nextLocal = localTsn;
        this.nextPeer = peerTsn;
        this.inboundStreams = inboundStreams;
    }

    /** Queues an outgoing reset only once per stream. / 스트림당 송신 재설정 요청을 한 번만 예약한다.
     * @param stream outgoing stream number / 송신 스트림 번호 */
    void request(int stream) {
        Integer id = Integer.valueOf(stream);
        if ((outgoing == null || outgoing.getStreams()[0] != stream) && !queued.contains(id)) {
            queued.add(id);
        }
    }

    /** Resolves a pending peer reset or transmits one local reset request. / 대기 중인 상대 재설정을 완료하거나 로컬 재설정 요청 하나를 보낸다.
     * @param assigned last local assigned DATA TSN / 마지막 로컬 DATA 할당 TSN
     * @param cumulative last peer DATA TSN cumulatively received / 연속 수신한 마지막 상대 DATA TSN
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @param events completed reset notifications / 완료한 재설정 통지
     * @return one outgoing RE-CONFIG chunk, or null / 보낼 RE-CONFIG 청크 하나 또는 null */
    Chunk poll(long assigned, long cumulative, long now, List<Result> events) {
        if (deferred != null && !after(deferred.lastTsn, cumulative)) {
            return SctpReconfig.encode(null, completeIncoming(deferred, events));
        }
        if (outgoing != null) {
            if (now - sentAt < rto) {
                return null;
            }
            if (retries == MAX_RETRIES) {
                completeOutgoing(false, events);
                return null;
            }
            retries++;
            sentAt = now;
            rto = Math.min(rto * 2, MAX_RTO);
            return SctpReconfig.encode(outgoing, null);
        }
        Integer id = queued.poll();
        if (id == null) {
            return null;
        }
        outgoing = new Request(nextLocal, (nextPeer - 1) & MASK, assigned, new int[] { id.intValue() });
        nextLocal = (nextLocal + 1) & MASK;
        sentAt = now;
        rto = INITIAL_RTO;
        retries = 0;
        return SctpReconfig.encode(outgoing, null);
    }

    /** Accepts one peer reconfiguration chunk. / 상대 재구성 청크 하나를 처리한다.
     * @param input parsed RE-CONFIG chunk / 해석할 RE-CONFIG 청크
     * @param cumulative last continuously received DATA TSN / 연속 수신한 마지막 DATA TSN
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @param events completed reset notifications / 완료한 재설정 통지
     * @return response, or null for response-only input / 송신할 응답, 받은 청크가 응답만 담으면 null */
    Chunk receive(Chunk input, long cumulative, long now, List<Result> events) {
        Response reply = null;
        // 요청과 응답이 묶였을 수 있으므로 파싱이 끝난 모든 매개변수를 처리한다.
        for (Parameter parameter : SctpReconfig.parse(input)) {
            if (parameter instanceof Request) {
                reply = receiveRequest((Request) parameter, cumulative, events);
            } else {
                receiveResponse((Response) parameter, now, events);
            }
        }
        return reply == null ? null : SctpReconfig.encode(null, reply);
    }

    /** Accepts a peer reset or defers it while earlier data is still missing. / 상대 재설정을 적용하거나 이전 데이터가 없어 보류한다.
     * @param request peer's reset request / 상대 재설정 요청
     * @param cumulative last in-order TSN / 마지막 연속 TSN
     * @param events completed reset notifications / 완료한 재설정 통지
     * @return peer response / 상대에게 보낼 응답 */
    private Response receiveRequest(Request request, long cumulative, List<Result> events) {
        if (previous != null && request.sequence == previous.sequence && request.sequence != nextPeer) {
            return previous;
        }
        if (request.sequence != nextPeer) {
            return new Response(request.sequence, SctpReconfig.BAD_SEQUENCE);
        }
        if (outgoing != null && outgoing.sequence == request.responseSequence) {
            completeOutgoing(true, events);
        }
        if (deferred != null) {
            if (after(deferred.lastTsn, cumulative)) {
                return new Response(deferred.sequence, SctpReconfig.IN_PROGRESS);
            }
            return completeIncoming(deferred, events);
        }
        // 실제로 협상되지 않은 수신 스트림에 재설정 상태를 만들지 않는다.
        for (int stream : request.getStreams()) {
            if (stream >= inboundStreams) {
                return rememberResponse(request.sequence, SctpReconfig.DENIED);
            }
        }
        if (after(request.lastTsn, cumulative)) {
            deferred = request;
            return new Response(request.sequence, SctpReconfig.IN_PROGRESS);
        }
        return completeIncoming(request, events);
    }

    /** Applies a peer response to the outstanding outgoing request. / 상대 응답을 미확인 송신 재설정 요청에 적용한다.
     * @param response received reset response / 수신한 재설정 응답
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @param events completed reset notifications / 완료한 재설정 통지 */
    private void receiveResponse(Response response, long now, List<Result> events) {
        if (outgoing == null || outgoing.sequence != response.sequence) {
            return;
        }
        if (response.code == SctpReconfig.IN_PROGRESS) {
            sentAt = now;
            return;
        }
        completeOutgoing(response.code == 0 || response.code == SctpReconfig.PERFORMED, events);
    }

    /** Completes a peer reset and records a retransmittable response. / 상대 재설정을 완료하고 재전송할 수 있는 응답을 기록한다.
     * @param request completed peer request / 완료한 상대 요청
     * @param events completed reset notifications / 완료한 재설정 통지
     * @return success response / 성공 응답 */
    private Response completeIncoming(Request request, List<Result> events) {
        deferred = null;
        events.add(new Result(true, true, request.getStreams()));
        return rememberResponse(request.sequence, SctpReconfig.PERFORMED);
    }

    /** Records the final response to the peer and advances its request sequence. / 상대 최종 응답을 저장하고 예상 요청 순번을 진행한다.
     * @param sequence peer request sequence / 상대 요청 순번
     * @param code final result code / 최종 결과 코드
     * @return response to send / 보낼 응답 */
    private Response rememberResponse(long sequence, int code) {
        nextPeer = (sequence + 1) & MASK;
        previous = new Response(sequence, code);
        return previous;
    }

    /** Ends the current local request and records its result. / 현재 로컬 요청을 끝내고 결과를 기록한다.
     * @param success whether the peer reset its receive SSN / 상대가 수신 SSN을 재설정했는지 여부
     * @param events completed reset notifications / 완료한 재설정 통지 */
    private void completeOutgoing(boolean success, List<Result> events) {
        events.add(new Result(false, success, outgoing.getStreams()));
        outgoing = null;
    }

    /** Compares two 32-bit serial numbers in the forward half-space. / 32비트 순번 두 개를 앞으로의 반쪽 범위에서 비교한다.
     * @param value candidate TSN / 비교할 TSN
     * @param reference cumulative TSN / 누적 TSN
     * @return true if candidate is after the reference / 후보가 기준 뒤에 있으면 true */
    private static boolean after(long value, long reference) {
        long distance = (value - reference) & MASK;
        return distance != 0 && distance < 0x80000000L;
    }

    /** Completed incoming or outgoing stream reset notification. / 완료한 수신 또는 송신 스트림 재설정 통지. */
    static final class Result {
        /** True for resets requested by the peer. / 상대가 요청한 재설정이면 true. */
        final boolean incoming;
        /** True for a completed reset or peer acknowledgement. / 재설정 완료 또는 상대 확인이면 true. */
        final boolean success;
        /** Affected stream IDs, empty for all incoming streams. / 적용한 스트림 ID, 빈 배열이면 모든 수신 스트림. */
        final int[] streams;

        /** Captures the result and affected streams. / 결과와 적용한 스트림을 확보한다.
         * @param incoming whether the peer initiated this reset / 상대가 재설정을 시작했는지 여부
         * @param success whether the reset completed / 재설정 완료 여부
         * @param streams owned affected stream IDs / 소유한 영향 스트림 ID */
        Result(boolean incoming, boolean success, int[] streams) {
            this.incoming = incoming;
            this.success = success;
            this.streams = streams;
        }
    }
}
