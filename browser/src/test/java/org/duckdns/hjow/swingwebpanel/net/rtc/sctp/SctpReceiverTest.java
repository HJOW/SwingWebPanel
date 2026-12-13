package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReceiver.Message;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpForwardTsn.Entry;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpSack.Gap;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises buffered SCTP reassembly, acknowledgements and capacity. / SCTP 버퍼 재조립, 확인 및 수신 용량을 시험한다. */
public final class SctpReceiverTest {
    /** Marks complete DATA in a single chunk. / 단일 청크로 완성되는 DATA를 표시한다. */
    private static final int COMPLETE = SctpData.BEGIN | SctpData.END;

    /** Creates the suite. / 시험 모음을 만든다. */
    public SctpReceiverTest() {
    }

    /** Reassembles reordered fragments across the TSN wrap and reports duplicate arrivals. / TSN 랩 양쪽의 재정렬 조각을 재조립하고 중복 도착을 보고한다. */
    public void testReassemblyAcrossWrapAndDuplicateSack() {
        SctpReceiver receiver = new SctpReceiver(0xffffffffL, 256, 32);
        List<Message> messages = new ArrayList<Message>();
        SctpData last = new SctpData(1, 2, 50, 53, SctpData.UNORDERED | SctpData.END, new byte[] { 3, 4 });
        receiver.receive(last, messages);
        receiver.receive(last, messages);
        SctpSack sack = receiver.acknowledge();
        Check.equal(Long.valueOf(0xfffffffeL), Long.valueOf(sack.cumulativeTsn), "gap prevents cumulative acknowledgement");
        Check.equal(3, sack.getGaps()[0].start, "offset wraps through TSN zero");
        Check.equal(Long.valueOf(1), Long.valueOf(sack.getDuplicates()[0]), "duplicate TSN");
        Check.equal(0, messages.size(), "end fragment held while start is missing");
        receiver.receive(new SctpData(0, 2, 100, 53, SctpData.UNORDERED, new byte[] { 2 }), messages);
        Gap range = receiver.acknowledge().getGaps()[0];
        Check.equal(2, range.start, "closest received offset");
        Check.equal(3, range.end, "merged receive gap");
        receiver.receive(new SctpData(0xffffffffL, 2, 0, 53, SctpData.UNORDERED | SctpData.BEGIN, new byte[] { 1 }), messages);
        Check.equal(1, messages.size(), "exactly one reassembled message");
        Message payload = messages.get(0);
        Check.equal(2, payload.stream, "message's stream");
        Check.equal(Long.valueOf(53), Long.valueOf(payload.protocol), "message's binary PPID");
        Check.isTrue(payload.unordered, "unordered message ignores differing SSNs");
        Check.isTrue(Arrays.equals(new byte[] { 1, 2, 3, 4 }, payload.bytes), "fragments in order");
        sack = receiver.acknowledge();
        Check.equal(Long.valueOf(1), Long.valueOf(sack.cumulativeTsn), "cumulative advanced past wrap");
        Check.equal(Long.valueOf(256), Long.valueOf(sack.receiveCredit), "completed message frees window");
        Check.equal(0, sack.getGaps().length, "no outstanding gaps");
        receiver.receive(last, messages);
        Check.equal(1, messages.size(), "cumulative duplicate cannot be delivered twice");
        Check.equal(1, receiver.acknowledge().getDuplicates().length, "duplication reported once");
        Check.equal(0, receiver.acknowledge().getDuplicates().length, "reported duplicates released");
    }

    /** Reserves space for missing fragments and resumes after advancing the receive window. / 누락 조각의 공간을 확보하고 수신 윈도가 진행되면 수신을 재개한다. */
    public void testReceiveCreditAndGapBounds() {
        SctpReceiver receiver = new SctpReceiver(1, 8, 5);
        List<Message> messages = new ArrayList<Message>();
        receiver.receive(new SctpData(3, 0, 1, 51, COMPLETE, new byte[] {1, 2, 3}), messages);
        receiver.receive(new SctpData(4, 0, 2, 51, COMPLETE, new byte[] {4}), messages);
        receiver.receive(new SctpData(65536, 0, 3, 51, COMPLETE, new byte[] {5}), messages);
        SctpSack sack = receiver.acknowledge();
        Check.equal(Long.valueOf(5), Long.valueOf(sack.receiveCredit), "pending fragment holds three bytes");
        Check.equal(1, sack.getGaps().length, "later fragments exceed gap credit or representation");
        Check.equal(3, sack.getGaps()[0].end, "only the admitted gap is acknowledged");
        receiver.receive(data(1, SctpData.BEGIN, 3), messages);
        Check.equal(Long.valueOf(2), Long.valueOf(receiver.acknowledge().receiveCredit), "partial message consumes advertised credit");
        receiver.receive(data(2, SctpData.END, 2), messages);
        Check.equal(2, messages.size(), "first message and buffered message emitted");
        Check.equal(5, messages.get(0).bytes.length, "message reached the configured maximum");
        receiver.receive(new SctpData(4, 0, 2, 51, COMPLETE, new byte[] {4}), messages);
        Check.equal(3, messages.size(), "retry for a fragment rejected by the previous window");
        Check.equal(Long.valueOf(8), Long.valueOf(receiver.acknowledge().receiveCredit), "all buffers released");
    }

    /** Blocks ordered data only on its stream and resets sequencing for reuse. / 순차 데이터는 해당 스트림에서만 보류하고 재사용 시 순서를 초기화한다. */
    public void testStreamOrderAndReset() {
        SctpReceiver receiver = new SctpReceiver(1, 32, 16);
        List<Message> messages = new ArrayList<Message>();
        receiver.receive(new SctpData(1, 3, 1, 51, COMPLETE, new byte[] {11}), messages);
        Check.equal(0, messages.size(), "same stream waits for its first SSN");
        Check.equal(Long.valueOf(31), Long.valueOf(receiver.acknowledge().receiveCredit), "completed but blocked message holds credit");
        receiver.receive(new SctpData(2, 5, 0, 51, COMPLETE, new byte[] {12}), messages);
        receiver.receive(new SctpData(3, 3, 99, 51, COMPLETE | SctpData.UNORDERED, new byte[] {13}), messages);
        Check.equal(5, messages.get(0).stream, "independent stream delivers while the first stream waits");
        Check.isTrue(messages.get(1).unordered, "unordered message ignores SSN even on a blocked stream");
        receiver.receive(new SctpData(4, 3, 0, 51, COMPLETE, new byte[] {10}), messages);
        Check.equal(0, messages.get(2).sequence, "missing first SSN releases the stream");
        Check.equal(1, messages.get(3).sequence, "buffered second SSN is delivered in order");
        Check.equal(Long.valueOf(32), Long.valueOf(receiver.acknowledge().receiveCredit), "drained queue releases credit");
        receiver.receive(new SctpData(5, 3, 0, 51, COMPLETE, new byte[] {14}), messages);
        Check.equal(4, messages.size(), "old SSN is not delivered again under a new TSN");
        receiver.resetStreams(new int[] {3});
        receiver.receive(new SctpData(6, 3, 0, 51, COMPLETE, new byte[] {15}), messages);
        receiver.receive(new SctpData(7, 5, 0, 51, COMPLETE, new byte[] {16}), messages);
        Check.equal(5, messages.size(), "only the reset stream can reuse SSN zero");
        Check.equal(15, messages.get(4).bytes[0], "reopened stream delivers new payload");
    }

    /** Delivers complete independent messages above a gap without losing selective acknowledgements. / 간격 위 독립 완성 메시지를 전달하고 선택 확인을 유지한다. */
    public void testIndependentMessagesAboveTsnGap() {
        SctpReceiver receiver = new SctpReceiver(1, 16, 8);
        List<Message> messages = new ArrayList<Message>();
        receiver.receive(new SctpData(2, 7, 0, 51, COMPLETE, new byte[] {20}), messages);
        receiver.receive(new SctpData(3, 4, 1, 51, COMPLETE, new byte[] {21}), messages);
        receiver.receive(new SctpData(5, 4, 9, 51, SctpData.UNORDERED | SctpData.END, new byte[] {23}), messages);
        receiver.receive(new SctpData(4, 4, 0, 51, SctpData.UNORDERED | SctpData.BEGIN, new byte[] {22}), messages);
        Check.equal(2, messages.size(), "independent ordered and unordered messages bypass missing TSN");
        Check.equal(7, messages.get(0).stream, "independent ordered stream");
        Check.isTrue(Arrays.equals(new byte[] {22, 23}, messages.get(1).bytes), "gapped unordered fragments reassembled independently");
        SctpSack sack = receiver.acknowledge();
        Check.equal(Long.valueOf(0), Long.valueOf(sack.cumulativeTsn), "early delivery does not advance cumulative acknowledgement");
        Check.equal(2, sack.getGaps()[0].start, "reported gap starts at the first received TSN");
        Check.equal(5, sack.getGaps()[0].end, "reported gap includes delivered fragments");
        Check.equal(Long.valueOf(15), Long.valueOf(sack.receiveCredit), "only the ordered waiting message still uses credit");
        receiver.receive(new SctpData(4, 4, 0, 51, SctpData.UNORDERED | SctpData.BEGIN, new byte[] {22}), messages);
        Check.equal(2, messages.size(), "the acknowledged gap cannot redeliver a fragment");
        Check.equal(1, receiver.acknowledge().getDuplicates().length, "a delivered gap still reports duplicates");
        receiver.receive(new SctpData(1, 4, 0, 51, COMPLETE, new byte[] {19}), messages);
        Check.equal(4, messages.size(), "missing message releases the waiting ordered SSN");
        Check.equal(0, messages.get(2).sequence, "first ordered message");
        Check.equal(1, messages.get(3).sequence, "released ordered message");
        Check.equal(Long.valueOf(5), Long.valueOf(receiver.acknowledge().cumulativeTsn), "cumulative acknowledgement advances over old gap");
    }

    /** Allows a gap message that can be delivered without using reserve credit. / 예약 크레딧에 보관하지 않고 전달할 수 있는 간격 메시지를 받는다. */
    public void testImmediateGapDeliveryAtReservedWindow() {
        SctpReceiver receiver = new SctpReceiver(1, 4, 4);
        List<Message> messages = new ArrayList<Message>();
        receiver.receive(new SctpData(2, 2, 0, 51, COMPLETE, new byte[] {1, 2, 3, 4}), messages);
        Check.equal(1, messages.size(), "independent message uses no retained receive bytes");
        Check.equal(Long.valueOf(4), Long.valueOf(receiver.acknowledge().receiveCredit), "reserve remains available");
        receiver.receive(data(1, COMPLETE, 4), messages);
        Check.equal(2, messages.size(), "first TSN still fits completely");
    }

    /** Drops orphaned fragments at a TSN wrap and releases only the skipped stream. / TSN 랩에서 단절 조각을 버리고 생략한 스트림만 앞당긴다. */
    public void testForwardTsnDiscardsFragmentTailAndReleasesStream() {
        SctpReceiver receiver = new SctpReceiver(0xfffffffeL, 64, 16);
        List<Message> messages = new ArrayList<Message>();
        receiver.receive(new SctpData(0xfffffffeL, 2, 0, 51, SctpData.BEGIN, new byte[] {1}), messages);
        receiver.receive(new SctpData(0, 2, 0, 51, 0, new byte[] {2}), messages);
        receiver.receive(new SctpData(1, 2, 0, 51, SctpData.END, new byte[] {3}), messages);
        receiver.receive(new SctpData(2, 2, 1, 51, COMPLETE, new byte[] {4}), messages);
        receiver.receive(new SctpData(3, 5, 0, 51, COMPLETE, new byte[] {5}), messages);
        receiver.receive(new SctpData(4, 7, 1, 51, COMPLETE, new byte[] {6}), messages);
        Check.equal(1, messages.size(), "other stream delivers before forwarding");
        receiver.forward(new SctpForwardTsn(0xffffffffL, new Entry[] {new Entry(2, 0)}), messages);
        Check.equal(2, messages.size(), "only the skipped stream releases its waiting message");
        Check.equal(4, messages.get(1).bytes[0], "partial message bytes are discarded");
        SctpSack sack = receiver.acknowledge();
        Check.equal(Long.valueOf(4), Long.valueOf(sack.cumulativeTsn), "cumulative TSN advances through remaining contiguous slots");
        Check.equal(Long.valueOf(63), Long.valueOf(sack.receiveCredit), "another stream still retains exactly one byte");
        receiver.forward(new SctpForwardTsn(0xffffffffL, new Entry[] {new Entry(7, 0)}), messages);
        Check.equal(2, messages.size(), "stale forward does not move any stream cursor");
        receiver.receive(new SctpData(5, 7, 0, 51, COMPLETE, new byte[] {7}), messages);
        Check.equal(4, messages.size(), "third stream is released by its actual missing message");
    }

    /** Delivers stranded complete messages in wrapped SSN order. / 랩을 통과하는 SSN 순서로 대기 완성 메시지를 전달한다. */
    public void testForwardTsnDeliversStrandedSsnAcrossWrap() {
        SctpReceiver receiver = new SctpReceiver(1, 32, 16);
        List<Message> messages = new ArrayList<Message>();
        receiver.forward(new SctpForwardTsn(1, new Entry[] {new Entry(7, 32767)}), messages);
        receiver.forward(new SctpForwardTsn(2, new Entry[] {new Entry(7, 65533)}), messages);
        receiver.receive(new SctpData(4, 7, 0, 51, COMPLETE, new byte[] {1}), messages);
        receiver.receive(new SctpData(5, 7, 65535, 51, COMPLETE, new byte[] {2}), messages);
        Check.equal(0, messages.size(), "stream waits for SSN 65534");
        receiver.forward(new SctpForwardTsn(3, new Entry[] {new Entry(7, 0)}), messages);
        Check.equal(2, messages.size(), "the skipped range releases arrived complete messages");
        Check.equal(65535, messages.get(0).sequence, "delivery starts before the 16-bit wrap");
        Check.equal(0, messages.get(1).sequence, "delivery continues after the wrap");
        Check.equal(Long.valueOf(32), Long.valueOf(receiver.acknowledge().receiveCredit), "stranded delivery releases window credit");
    }

    /** Rejects fragment markers and message sizes outside the negotiated bounds. / 협상 범위 밖의 조각 표시와 메시지 크기를 거부한다. */
    public void testInvalidSequenceAndSize() {
        SctpReceiver receiver = new SctpReceiver(7, 20, 5);
        List<Message> messages = new ArrayList<Message>();
        invalid(receiver, data(7, SctpData.END, 2), messages);
        invalid(receiver, data(7, COMPLETE, 6), messages);
        receiver.receive(data(7, SctpData.BEGIN, 3), messages);
        invalid(receiver, data(8, SctpData.END, 3), messages);
        invalid(receiver, new SctpData(8, 0, 1, 51, SctpData.END, new byte[] { 1 }), messages);
        invalid(receiver, data(8, COMPLETE, 1), messages);
        Check.equal(0, messages.size(), "malformed messages never delivered");
    }

    /** Constructs a sequenced fragment for stream zero. / 스트림 0의 순서 있는 조각을 만든다.
     * @param tsn transmission sequence number / 전송 순번
     * @param flags fragment flags / 조각 플래그
     * @param length simulated user payload size / 모의 사용자 페이로드 크기
     * @return test fragment / 시험 조각 */
    private static SctpData data(long tsn, int flags, int length) {
        return new SctpData(tsn, 0, 0, 51, flags, new byte[length]);
    }

    /** Requires an invalid fragment to be rejected. / 잘못된 조각을 거부하는지 확인한다.
     * @param receiver SCTP receiver / SCTP 수신기
     * @param data invalid fragment / 잘못된 조각
     * @param messages delivery list / 전달 목록 */
    private static void invalid(SctpReceiver receiver, SctpData data, List<Message> messages) {
        try {
            receiver.receive(data, messages);
            throw new AssertionError("invalid SCTP fragment was accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("SCTP"), "fragment error diagnostic");
        }
    }
}
