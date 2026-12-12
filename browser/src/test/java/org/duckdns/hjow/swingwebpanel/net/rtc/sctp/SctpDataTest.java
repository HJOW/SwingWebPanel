package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.Arrays;
import java.util.Collections;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpSack.Gap;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises DATA and SACK wire fields. / DATA와 SACK 전송 필드를 시험한다. */
public final class SctpDataTest {
    /** Fragment with maximum TSN and stream sequence and an unsigned PPID. / 최대 TSN 및 스트림 순번, 부호 없는 PPID를 담은 조각. */
    private static final byte[] DATA = { -1, -1, -1, -1, -128, 13, -1, -1, -128, 0, 0, 53, 1, 2, 3 };
    /** SACK whose first gap wraps the cumulative TSN and advertises a zero receive window. / 첫 구간이 순번 경계를 넘고 수신 윈도가 0인 SACK. */
    private static final byte[] SACK = { -1, -1, -1, -2, 0, 0, 0, 0, 0, 2, 0, 1,
            0, 2, 0, 3, -1, -2, -1, -1, -1, -1, -1, -1 };

    /** Creates the suite. / 시험 모음을 만든다. */
    public SctpDataTest() {
    }

    /** Reads fragment flags and unsigned fields and independently copies payloads. / 조각 플래그와 부호 없는 값을 읽고 페이로드를 복사한다. */
    public void testDataFieldWidthsAndFlags() {
        SctpData data = SctpData.parse(Chunk.of(SctpData.TYPE, 0xfe, DATA));
        Check.equal(Long.valueOf(0xffffffffL), Long.valueOf(data.tsn), "unsigned TSN");
        Check.equal(Long.valueOf(0x80000035L), Long.valueOf(data.protocol), "upper bits of PPID");
        Check.equal(32781, data.stream, "unsigned stream");
        Check.equal(65535, data.streamSequence, "unsigned stream sequence");
        Check.equal(SctpData.UNORDERED | SctpData.BEGIN | SctpData.IMMEDIATE, data.flags, "first fragment and optional flags");
        Check.isTrue(Arrays.equals(DATA, data.encode().getValue()), "fixed DATA fields and payload");
        Check.equal(14, data.encode().getFlags(), "reserved flags clear on send");
        byte[] wire = SctpPacket.encode(5000, 5001, 8, Collections.singletonList(data.encode()));
        Check.equal(32, wire.length, "one byte alignment padding");
        byte[] fragment = SctpData.parse(SctpPacket.parse(wire, 0, wire.length).getChunks().get(0)).getPayload();
        Check.equal(3, fragment.length, "only three fragment bytes");
        fragment[0] = 9;
        Check.equal(1, data.getPayload()[0], "payload independent");
    }

    /** Matches the SACK wire bytes, including the largest gap offsets. / 최대 간격 오프셋을 포함한 SACK 전송 바이트를 대조한다. */
    public void testSackFieldsAndGapBeyondWrap() {
        Gap[] gaps = { new Gap(2, 3), new Gap(65534, 65535) };
        long[] duplicates = { 0xffffffffL };
        SctpSack sack = new SctpSack(0xfffffffeL, 0, gaps, duplicates);
        gaps[0] = null;
        duplicates[0] = 0;
        Check.isTrue(Arrays.equals(SACK, sack.encode().getValue()), "canonical SACK");
        SctpSack parsed = SctpSack.parse(Chunk.of(SctpSack.TYPE, 255, SACK));
        Check.equal(Long.valueOf(0xfffffffeL), Long.valueOf(parsed.cumulativeTsn), "unsigned cumulative TSN");
        Check.equal(Long.valueOf(0), Long.valueOf(parsed.receiveCredit), "closed receive window");
        Check.equal(2, parsed.getGaps()[0].start, "first received offset");
        Check.equal(65535, parsed.getGaps()[1].end, "largest end offset");
        Check.equal(Long.valueOf(0xffffffffL), Long.valueOf(parsed.getDuplicates()[0]), "unsigned duplicate TSN");
        Check.equal(0, parsed.encode().getFlags(), "reserved SACK flags clear on send");
    }

    /** Rejects empty DATA and inconsistencies in SACK offsets and lengths. / 빈 DATA와 SACK 오프셋·길이 오류를 거부한다. */
    public void testMissingUserDataAndMalformedAcknowledgements() {
        try {
            SctpData.parse(Chunk.of(SctpData.TYPE, 3, Arrays.copyOf(DATA, 12)));
            throw new AssertionError("empty SCTP DATA was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("DATA"), "DATA diagnostic");
        }
        badSack(Arrays.copyOf(SACK, SACK.length - 1));
        badSack(Arrays.copyOf(SACK, SACK.length + 4));
        byte[] bad = SACK.clone();
        bad[13] = 0;
        badSack(bad);
        bad[13] = 4;
        badSack(bad);
        bad[13] = 2;
        bad[9] = -1;
        badSack(bad);
    }

    /** Requires a malformed SACK to be rejected. / 잘못된 SACK이 거부되는지 확인한다.
     * @param bytes SACK value bytes / SACK 값 바이트 */
    private static void badSack(byte[] bytes) {
        try {
            SctpSack.parse(Chunk.of(SctpSack.TYPE, 0, bytes));
            throw new AssertionError("invalid SCTP SACK was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "SACK diagnostic");
        }
    }
}
