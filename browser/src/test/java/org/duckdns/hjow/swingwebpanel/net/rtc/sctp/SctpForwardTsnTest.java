package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.Arrays;
import java.util.Collections;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpForwardTsn.Entry;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the RFC 3758 forward sequence wire format. / RFC 3758의 전달 순번 전송 형식을 검증한다. */
public final class SctpForwardTsnTest {
    /** Checks the byte vector and unsigned stream fields. / 바이트 벡터와 부호 없는 스트림 필드를 확인한다. */
    public void testForwardChunkBytes() {
        byte[] expected = {(byte) 0xc0, 0, 0, 16, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xfe,
            0, 3, 0, 5, (byte) 0xff, (byte) 0xff, (byte) 0x80, 0};
        Entry[] entries = {new Entry(3, 5), new Entry(65535, 32768)};
        SctpForwardTsn forward = new SctpForwardTsn(0xfffffffeL, entries);
        entries[0] = null;
        byte[] packet = SctpPacket.encode(5000, 5001, 11, Collections.singletonList(forward.encode()));
        Check.isTrue(Arrays.equals(expected, Arrays.copyOfRange(packet, 12, packet.length)), "RFC 3758 header and field order");
        SctpForwardTsn read = SctpForwardTsn.parse(SctpPacket.parse(packet, 0, packet.length).getChunks().get(0));
        Check.equal(Long.valueOf(0xfffffffeL), Long.valueOf(read.cumulativeTsn), "unsigned cumulative TSN");
        Check.equal(65535, read.getStreams()[1].id, "unsigned stream ID");
        Check.equal(32768, read.getStreams()[1].sequence, "unsigned SSN");
        read.getStreams()[1] = null;
        Check.equal(32768, read.getStreams()[1].sequence, "read does not expose its entry array");
    }

    /** Reads a forward TSN for unordered data and ignores received flags. / 비순차 데이터의 전달 TSN을 읽고 수신 플래그를 무시한다. */
    public void testNoStreamEntriesAndReservedFlags() {
        Chunk vector = Chunk.of(SctpForwardTsn.TYPE, 255, new byte[] {0, 0, 0, 1});
        SctpForwardTsn parsed = SctpForwardTsn.parse(vector);
        Check.equal(Long.valueOf(1), Long.valueOf(parsed.cumulativeTsn), "wrapped TSN");
        Check.equal(0, parsed.getStreams().length, "no ordered streams to report");
        Check.equal(0, parsed.encode().getFlags(), "reserved flags clear on the wire");
    }

    /** Rejects short and unaligned payloads and other types. / 짧거나 정렬이 맞지 않는 페이로드와 다른 유형을 거부한다. */
    public void testInvalidChunkExtents() {
        reject(Chunk.of(SctpForwardTsn.TYPE, 0, new byte[3]));
        reject(Chunk.of(SctpForwardTsn.TYPE, 0, new byte[7]));
        reject(Chunk.of(SctpSack.TYPE, 0, new byte[12]));
    }

    /** Asserts that the parser rejects an invalid chunk. / 파서가 잘못된 청크를 거부하는지 확인한다.
     * @param chunk malformed chunk / 잘못된 청크 */
    private static void reject(Chunk chunk) {
        try {
            SctpForwardTsn.parse(chunk);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Invalid SCTP FORWARD TSN chunk was accepted");
    }
}
