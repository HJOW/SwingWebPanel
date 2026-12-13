package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.nio.ByteBuffer;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;

/** An SCTP Partial Reliability Forward Cumulative TSN chunk. / SCTP 부분 신뢰의 전달 누적 TSN 청크. */
final class SctpForwardTsn {
    /** FORWARD TSN chunk type assigned by RFC 3758. / RFC 3758의 FORWARD TSN 청크 유형. */
    static final int TYPE = 192;
    /** Length of the new cumulative TSN field in octets. / 새 누적 TSN 필드의 바이트 길이. */
    private static final int TSN_SIZE = 4;
    /** Length of each skipped stream and sequence pair. / 생략한 스트림과 순번 쌍의 길이. */
    private static final int ENTRY_SIZE = 4;
    /** Maximum number of stream entries fitting the SCTP chunk. / SCTP 청크에 담을 수 있는 최대 스트림 항목 수. */
    private static final int MAX_ENTRIES = (65535 - 4 - TSN_SIZE) / ENTRY_SIZE;

    /** Cumulative TSN after accounting for abandoned chunks. / 포기한 청크를 반영한 뒤의 누적 TSN. */
    final long cumulativeTsn;
    /** Skipped ordered stream sequence numbers. / 생략한 순차 스트림 순번. */
    private final Entry[] streams;

    /** Captures a chunk that advances the receiver's cumulative TSN. / 수신자의 누적 TSN을 진행시키는 청크를 보관한다.
     * @param cumulativeTsn unsigned new cumulative TSN / 부호 없는 새 누적 TSN
     * @param streams optionally skipped ordered stream sequences / 생략된 순차 스트림 순번 목록 */
    SctpForwardTsn(long cumulativeTsn, Entry[] streams) {
        if (cumulativeTsn < 0 || cumulativeTsn > 0xffffffffL || streams == null || streams.length > MAX_ENTRIES) {
            throw new IllegalArgumentException("Invalid SCTP FORWARD TSN");
        }
        this.cumulativeTsn = cumulativeTsn;
        this.streams = streams.clone();
        for (Entry stream : this.streams) { // 생성 후 인코딩하기 전에 목록에 빈 항목이 없는지 확인한다.
            if (stream == null) {
                throw new IllegalArgumentException("Missing SCTP FORWARD TSN stream");
            }
        }
    }

    /** Reads the TSN and stream pairs, ignoring reserved flags. / 예약 플래그를 무시하고 TSN과 스트림 쌍을 읽는다.
     * @param chunk incoming FORWARD TSN chunk / 수신 FORWARD TSN 청크
     * @return checked cumulative TSN and streams / 검사한 누적 TSN과 스트림 */
    static SctpForwardTsn parse(Chunk chunk) {
        byte[] value = chunk.getValue();
        if (chunk.getType() != TYPE || value.length < TSN_SIZE || (value.length - TSN_SIZE) % ENTRY_SIZE != 0) {
            throw new IllegalArgumentException("Invalid SCTP FORWARD TSN length or type");
        }
        ByteBuffer input = ByteBuffer.wrap(value);
        long cumulativeTsn = input.getInt() & 0xffffffffL;
        Entry[] entries = new Entry[input.remaining() / ENTRY_SIZE];
        for (int i = 0; i < entries.length; i++) { // 스트림 ID와 순번을 각 16비트 부호 없는 값으로 읽는다.
            entries[i] = new Entry(input.getShort() & 0xffff, input.getShort() & 0xffff);
        }
        return new SctpForwardTsn(cumulativeTsn, entries);
    }

    /** Writes the forward TSN with zero reserved flags. / 예약 플래그를 0으로 설정하고 전달 TSN을 쓴다.
     * @return encoded SCTP chunk / 인코딩한 SCTP 청크 */
    Chunk encode() {
        ByteBuffer output = ByteBuffer.allocate(TSN_SIZE + ENTRY_SIZE * streams.length);
        output.putInt((int) cumulativeTsn);
        for (Entry stream : streams) { // 전송 순서를 유지해 스트림 항목 쌍을 기록한다.
            output.putShort((short) stream.id).putShort((short) stream.sequence);
        }
        return Chunk.of(TYPE, 0, output.array());
    }

    /** Returns the skipped streams in their wire order. / 생략한 스트림을 전송 순서로 반환한다.
     * @return independent array of immutable entries / 불변 항목으로 구성한 독립 배열 */
    Entry[] getStreams() {
        return streams.clone();
    }

    /** Highest skipped ordered sequence for one stream. / 스트림 하나의 생략한 최대 순차 순번. */
    static final class Entry {
        /** Unsigned stream identifier. / 부호 없는 스트림 식별자. */
        final int id;
        /** Unsigned stream sequence number. / 부호 없는 스트림 순번. */
        final int sequence;

        /** Stores an unsigned stream identifier and sequence. / 부호 없는 스트림 식별자와 순번을 보관한다.
         * @param id stream identifier / 스트림 식별자
         * @param sequence highest skipped sequence / 생략한 최대 순번 */
        Entry(int id, int sequence) {
            if (id < 0 || id > 65535 || sequence < 0 || sequence > 65535) {
                throw new IllegalArgumentException("Invalid SCTP FORWARD TSN stream");
            }
            this.id = id;
            this.sequence = sequence;
        }
    }
}
