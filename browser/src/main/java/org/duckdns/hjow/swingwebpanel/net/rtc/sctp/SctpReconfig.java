package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;

/** SCTP stream reset framing for a WebRTC data channel. / WebRTC 데이터 채널용 SCTP 스트림 재설정 프레이밍. */
final class SctpReconfig {
    /** RE-CONFIG chunk type negotiated in INIT or INIT ACK. / INIT 또는 INIT ACK에서 협상하는 RE-CONFIG 청크 유형. */
    static final int TYPE = 130;
    /** Supported Extensions parameter type. / 지원 확장 매개변수 유형. */
    static final int SUPPORTED_EXTENSIONS = 0x8008;
    /** Outgoing SSN Reset Request parameter type. / 송신 SSN 재설정 요청 매개변수 유형. */
    private static final int RESET_OUTGOING = 13;
    /** Re-configuration Response parameter type. / 재구성 응답 매개변수 유형. */
    private static final int RESPONSE = 16;
    /** Result code when the requested streams reset successfully. / 요청 스트림을 재설정했을 때의 결과 코드. */
    static final int PERFORMED = 1;
    /** Result code when a reset was not allowed. / 재설정을 허용하지 않을 때의 결과 코드. */
    static final int DENIED = 2;
    /** Result code when the request sequence does not match the current state. / 요청 순번이 현재 상태와 일치하지 않을 때의 결과 코드. */
    static final int BAD_SEQUENCE = 5;
    /** Result code while DATA before the reset point is still being received. / 재설정 이전 DATA를 수신 중일 때의 결과 코드. */
    static final int IN_PROGRESS = 6;
    /** Width of the mandatory reset request parameter. / 필수 재설정 요청 매개변수 크기. */
    private static final int REQUEST_HEADER = 16;
    /** Width of the ordinary response parameter. / 일반 재구성 응답 매개변수 크기. */
    private static final int RESPONSE_SIZE = 12;

    /** Keeps the wire serializer stateless. / 전송 형식 인코더를 상태 없이 유지한다. */
    private SctpReconfig() {
    }

    /** Parses one or two WebRTC stream-reset parameters. / WebRTC 스트림 재설정 매개변수 한두 개를 해석한다.
     * @param chunk RE-CONFIG chunk / RE-CONFIG 청크
     * @return reset or response parameters in their wire order / 전송 순서대로 담은 재설정 또는 응답 매개변수 */
    static List<Parameter> parse(Chunk chunk) {
        ByteBuffer bytes = ByteBuffer.wrap(chunk.getValue());
        if (chunk.getType() != TYPE || !bytes.hasRemaining()) {
            throw new IllegalArgumentException("Missing SCTP RE-CONFIG parameter");
        }
        List<Parameter> result = new ArrayList<Parameter>(2);
        boolean requestSeen = false;
        boolean responseSeen = false;
        // 일반 송신 재설정 및 응답을 읽고 중간 매개변수의 패딩을 건너뛴다.
        while (bytes.hasRemaining()) {
            if (bytes.remaining() < 4) {
                throw new IllegalArgumentException("Truncated SCTP RE-CONFIG parameter header");
            }
            int start = bytes.position();
            int type = bytes.getShort() & 0xffff;
            int length = bytes.getShort() & 0xffff;
            if (length < 4 || length - 4 > bytes.remaining()) {
                throw new IllegalArgumentException("Invalid SCTP RE-CONFIG parameter length");
            }
            if (type == RESET_OUTGOING && !requestSeen) {
                result.add(Request.parse(bytes, length));
                requestSeen = true;
            } else if (type == RESPONSE && !responseSeen) {
                result.add(Response.parse(bytes, length));
                responseSeen = true;
            } else {
                throw new IllegalArgumentException("Unsupported SCTP RE-CONFIG parameter combination");
            }
            int end = start + length;
            bytes.position(end);
            if (bytes.hasRemaining()) {
                int next = start + aligned(length);
                if (next > bytes.limit()) {
                    throw new IllegalArgumentException("Truncated SCTP RE-CONFIG parameter padding");
                }
                bytes.position(next);
            }
        }
        return result;
    }

    /** Creates a request, response, or legal pair. / 요청, 응답 또는 허용된 조합을 만든다.
     * @param request outgoing stream reset request or null / 송신 스트림 재설정 요청 또는 null
     * @param response reset response or null / 재설정 응답 또는 null
     * @return SCTP RE-CONFIG chunk / SCTP RE-CONFIG 청크 */
    static Chunk encode(Request request, Response response) {
        if (request == null && response == null) {
            throw new IllegalArgumentException("Missing SCTP RE-CONFIG parameter");
        }
        int requestSize = request == null ? 0 : request.size();
        int responseSize = response == null ? 0 : RESPONSE_SIZE;
        int size = responseSize == 0 ? requestSize : aligned(requestSize) + responseSize;
        if (size > 65531) {
            throw new IllegalArgumentException("SCTP RE-CONFIG chunk too large");
        }
        ByteBuffer bytes = ByteBuffer.allocate(size);
        if (request != null) {
            request.write(bytes);
        }
        if (response != null) {
            bytes.position(aligned(requestSize));
            response.write(bytes);
        }
        return Chunk.of(TYPE, 0, bytes.array());
    }

    /** Rounds an SCTP parameter to the four-byte boundary. / SCTP 매개변수의 크기를 4바이트 경계로 올린다.
     * @param length unpadded length / 패딩 없는 길이
     * @return padded byte length / 패딩을 포함한 바이트 길이 */
    private static int aligned(int length) {
        return (length + 3) & ~3;
    }

    /** Common immutable stream reset parameter. / 불변 스트림 재설정 공통 매개변수. */
    abstract static class Parameter {
        /** Sequence number of the reset this parameter requests or answers. / 요청하거나 응답하는 재설정 순번. */
        final long sequence;

        /** Captures a checked unsigned request sequence. / 검사한 부호 없는 요청 순번을 확보한다.
         * @param sequence unsigned request sequence number / 부호 없는 요청 순번 */
        Parameter(long sequence) {
            if (sequence < 0 || sequence > 0xffffffffL) {
                throw new IllegalArgumentException("Invalid SCTP reset sequence number");
            }
            this.sequence = sequence;
        }
    }

    /** Outgoing stream reset request. / 송신 스트림 재설정 요청. */
    static final class Request extends Parameter {
        /** Most recent relevant peer reset request sequence. / 관련된 마지막 상대 재설정 요청 순번. */
        final long responseSequence;
        /** Last TSN assigned to DATA before sending this request. / 이 요청을 보내기 전에 DATA에 할당한 마지막 TSN. */
        final long lastTsn;
        /** IDs of streams to reset, or an empty list for all streams. / 재설정할 스트림 ID, 빈 목록이면 전체. */
        private final int[] streams;

        /** Constructs outgoing stream reset metadata. / 송신 스트림 재설정 메타데이터를 구성한다.
         * @param sequence request sequence number / 요청 순번
         * @param responseSequence latest relevant peer sequence / 마지막 상대 관련 순번
         * @param lastTsn last assigned DATA TSN / 마지막 DATA 할당 TSN
         * @param streams selected streams, empty to reset all / 선택한 스트림, 비어 있으면 전체 재설정 */
        Request(long sequence, long responseSequence, long lastTsn, int[] streams) {
            super(sequence);
            if (responseSequence < 0 || responseSequence > 0xffffffffL || lastTsn < 0 || lastTsn > 0xffffffffL
                    || streams == null || streams.length > (65531 - REQUEST_HEADER) / 2) {
                throw new IllegalArgumentException("Invalid SCTP stream reset request");
            }
            this.responseSequence = responseSequence;
            this.lastTsn = lastTsn;
            this.streams = streams.clone();
            // 각 ID가 16비트 SCTP 스트림 범위를 벗어나면 거부한다.
            for (int stream : streams) {
                if (stream < 0 || stream > 65535) {
                    throw new IllegalArgumentException("Invalid SCTP reset stream ID");
                }
            }
        }

        /** Decodes the remaining request fields. / 남은 요청 필드를 해석한다.
         * @param bytes buffer immediately after the TLV header / TLV 헤더 직후의 버퍼
         * @param length total parameter size / 총 매개변수 크기
         * @return decoded request / 해석한 요청 */
        private static Request parse(ByteBuffer bytes, int length) {
            if (length < REQUEST_HEADER || (length & 1) != 0) {
                throw new IllegalArgumentException("Invalid SCTP stream reset request length");
            }
            long sequence = bytes.getInt() & 0xffffffffL;
            long response = bytes.getInt() & 0xffffffffL;
            long lastTsn = bytes.getInt() & 0xffffffffL;
            int[] streams = new int[(length - REQUEST_HEADER) / 2];
            // 요청한 스트림 ID를 전송 순서대로 보존한다.
            for (int i = 0; i < streams.length; i++) {
                streams[i] = bytes.getShort() & 0xffff;
            }
            return new Request(sequence, response, lastTsn, streams);
        }

        /** Writes the outgoing reset request parameter. / 송신 재설정 요청 매개변수를 쓴다.
         * @param bytes output buffer / 출력 버퍼 */
        private void write(ByteBuffer bytes) {
            bytes.putShort((short) RESET_OUTGOING).putShort((short) size());
            bytes.putInt((int) sequence).putInt((int) responseSequence).putInt((int) lastTsn);
            // 개별 재설정 항목을 16비트 전송 순서로 기록한다.
            for (int stream : streams) {
                bytes.putShort((short) stream);
            }
        }

        /** Returns the unpadded request size including the TLV header. / TLV 헤더를 포함한 패딩 없는 요청 크기를 반환한다.
         * @return parameter length / 매개변수 길이 */
        private int size() {
            return REQUEST_HEADER + streams.length * 2;
        }

        /** Copies the stream IDs for this request. / 이 요청의 스트림 ID를 복사한다.
         * @return selected stream IDs / 선택한 스트림 ID */
        int[] getStreams() {
            return streams.clone();
        }
    }

    /** Response to an outgoing stream reset. / 송신 스트림 재설정에 대한 응답. */
    static final class Response extends Parameter {
        /** Unsigned status code. / 부호 없는 상태 코드. */
        final long code;

        /** Creates a reset response. / 재설정 응답을 만든다.
         * @param sequence corresponding request sequence / 대응 요청 순번
         * @param code unsigned result code / 부호 없는 결과 코드 */
        Response(long sequence, long code) {
            super(sequence);
            if (code < 0 || code > 0xffffffffL) {
                throw new IllegalArgumentException("Invalid SCTP reset response code");
            }
            this.code = code;
        }

        /** Parses a response without association-wide TSN resets. / 연관 전체의 TSN 재설정이 없는 응답을 해석한다.
         * @param bytes buffer after the TLV header / TLV 헤더 뒤의 버퍼
         * @param length total parameter size / 총 매개변수 크기
         * @return decoded response / 해석한 응답 */
        private static Response parse(ByteBuffer bytes, int length) {
            if (length != RESPONSE_SIZE) {
                throw new IllegalArgumentException("Invalid SCTP stream reset response length");
            }
            return new Response(bytes.getInt() & 0xffffffffL, bytes.getInt() & 0xffffffffL);
        }

        /** Writes a stream reset response. / 스트림 재설정 응답을 쓴다.
         * @param bytes output buffer / 출력 버퍼 */
        private void write(ByteBuffer bytes) {
            bytes.putShort((short) RESPONSE).putShort((short) RESPONSE_SIZE).putInt((int) sequence).putInt((int) code);
        }
    }
}
