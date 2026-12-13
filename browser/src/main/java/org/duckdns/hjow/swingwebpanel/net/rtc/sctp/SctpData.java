package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;

/** An SCTP DATA chunk with one message fragment. / 메시지 한 조각을 담은 SCTP DATA 청크. */
final class SctpData {
    /** DATA chunk type. / DATA 청크 유형. */
    static final int TYPE = 0;
    /** End of a fragmented message. / 분할 메시지의 끝. */
    static final int END = 1;
    /** Beginning of a fragmented message. / 분할 메시지의 시작. */
    static final int BEGIN = 2;
    /** Delivery without stream sequencing. / 스트림 순서와 무관한 전달. */
    static final int UNORDERED = 4;
    /** Request for an immediate SACK. / 즉시 SACK 요청. */
    static final int IMMEDIATE = 8;
    /** Bytes before the user payload. / 사용자 페이로드 앞의 바이트 수. */
    private static final int FIXED_SIZE = 12;
    /** Mask that excludes reserved bits. / 예약 비트를 제외하는 마스크. */
    private static final int FLAGS_MASK = BEGIN | END | UNORDERED | IMMEDIATE;

    /** Transmission sequence number. / 전송 순번. */
    final long tsn;
    /** Stream identifier. / 스트림 식별자. */
    final int stream;
    /** Sequence number in the stream. / 스트림 내 순번. */
    final int streamSequence;
    /** Payload protocol identifier. / 페이로드 프로토콜 식별자. */
    final long protocol;
    /** Flags with reserved bits removed. / 예약 비트를 뺀 플래그. */
    final int flags;
    /** Complete or fragmented message bytes. / 완전한 메시지 또는 조각의 바이트. */
    private final byte[] payload;

    /** Creates an independent DATA value. / 독립적인 DATA 값을 만든다.
     * @param tsn transmission sequence number / 전송 순번
     * @param stream stream identifier / 스트림 식별자
     * @param streamSequence stream sequence number / 스트림 순번
     * @param protocol payload protocol ID / 페이로드 프로토콜 식별자
     * @param flags DATA flags / DATA 플래그
     * @param payload nonempty message fragment / 비어 있지 않은 메시지 조각 */
    SctpData(long tsn, int stream, int streamSequence, long protocol, int flags, byte[] payload) {
        if (tsn < 0 || tsn > 0xffffffffL || stream < 0 || stream > 65535
                || streamSequence < 0 || streamSequence > 65535 || protocol < 0 || protocol > 0xffffffffL
                || payload == null || payload.length == 0 || payload.length > 65535 - FIXED_SIZE - 4) {
            throw new IllegalArgumentException("Invalid SCTP DATA");
        }
        this.tsn = tsn;
        this.stream = stream;
        this.streamSequence = streamSequence;
        this.protocol = protocol;
        this.flags = flags & FLAGS_MASK;
        this.payload = payload.clone();
    }

    /** Reads the DATA header and the nonempty message fragment. / DATA 헤더와 비어 있지 않은 메시지 조각을 읽는다.
     * @param chunk incoming DATA chunk / 수신 DATA 청크
     * @return parsed DATA / 읽은 DATA */
    static SctpData parse(Chunk chunk) {
        byte[] value = chunk.getValue();
        if (chunk.getType() != TYPE || value.length <= FIXED_SIZE) {
            throw new IllegalArgumentException("Invalid SCTP DATA");
        }
        ByteBuffer buffer = ByteBuffer.wrap(value);
        long tsn = buffer.getInt() & 0xffffffffL;
        int stream = buffer.getShort() & 0xffff;
        int streamSequence = buffer.getShort() & 0xffff;
        long protocol = buffer.getInt() & 0xffffffffL;
        return new SctpData(tsn, stream, streamSequence, protocol, chunk.getFlags(),
                Arrays.copyOfRange(value, FIXED_SIZE, value.length));
    }

    /** Writes the message fragment as a DATA chunk. / 메시지 조각을 DATA 청크로 쓴다.
     * @return SCTP DATA chunk / SCTP DATA 청크 */
    Chunk encode() {
        ByteBuffer buffer = ByteBuffer.allocate(FIXED_SIZE + payload.length);
        buffer.putInt((int) tsn).putShort((short) stream).putShort((short) streamSequence);
        buffer.putInt((int) protocol).put(payload);
        return Chunk.of(TYPE, flags, buffer.array());
    }

    /** Returns independent message bytes. / 메시지 바이트의 독립 복사본을 반환한다.
     * @return copy of the fragment / 조각의 복사본 */
    byte[] getPayload() {
        return payload.clone();
    }

    /** Returns the payload size without copying the bytes. / 바이트를 복사하지 않고 페이로드 크기를 반환한다.
     * @return user payload bytes / 사용자 페이로드 바이트 수 */
    int payloadSize() {
        return payload.length;
    }

    /** Returns the padded DATA chunk size used for congestion accounting. / 혼잡 회계에 쓰는 패딩 포함 DATA 청크 크기를 반환한다.
     * @return chunk header, metadata, padded payload size / 청크 헤더·메타데이터·패딩 포함 페이로드 크기 */
    int wireSize() {
        return FIXED_SIZE + 4 + ((payload.length + 3) & ~3);
    }

    /** Appends the fragment to an in-progress message. / 조립 중인 메시지에 조각을 붙인다.
     * @param message destination buffer / 대상 버퍼 */
    void appendTo(ByteArrayOutputStream message) {
        message.write(payload, 0, payload.length);
    }
}
