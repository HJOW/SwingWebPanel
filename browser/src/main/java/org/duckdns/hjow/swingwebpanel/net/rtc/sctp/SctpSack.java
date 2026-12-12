package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.nio.ByteBuffer;

import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;

/** An SCTP SACK mapping received TSNs to an updated receive window. / 수신 TSN과 갱신한 수신 윈도를 표현하는 SCTP SACK. */
final class SctpSack {
    /** Selective acknowledgement chunk type. / 선택 확인 청크 유형. */
    static final int TYPE = 3;
    /** Bytes before gap and duplicate entries. / 간격·중복 항목 앞의 바이트 수. */
    private static final int FIXED_SIZE = 12;
    /** Maximum total entries in a single SACK chunk. / 단일 SACK 청크의 최대 항목 수. */
    private static final int MAX_ENTRIES = (65535 - 4 - FIXED_SIZE) / 4;

    /** Latest consecutively received TSN. / 연속 수신한 마지막 TSN. */
    final long cumulativeTsn;
    /** Advertised receive capacity in bytes. / 알린 수신 용량의 바이트 수. */
    final long receiveCredit;
    /** Further received intervals as offsets from the cumulative TSN. / 누적 TSN을 기준으로 한 추가 수신 구간. */
    private final Gap[] gaps;
    /** Duplicate transmission sequence numbers. / 중복 전송 순번. */
    private final long[] duplicates;

    /** Constructs an immutable acknowledgement. / 불변 확인 응답을 만든다.
     * @param cumulativeTsn latest consecutively received TSN / 연속 수신한 마지막 TSN
     * @param receiveCredit advertised receive capacity / 알린 수신 용량
     * @param gaps additional received ranges / 추가 수신 구간
     * @param duplicates received duplicate TSNs / 수신한 중복 TSN */
    SctpSack(long cumulativeTsn, long receiveCredit, Gap[] gaps, long[] duplicates) {
        if (cumulativeTsn < 0 || cumulativeTsn > 0xffffffffL || receiveCredit < 0 || receiveCredit > 0xffffffffL
                || gaps == null || duplicates == null || gaps.length > MAX_ENTRIES || duplicates.length > MAX_ENTRIES - gaps.length) {
            throw new IllegalArgumentException("Invalid SCTP SACK");
        }
        this.cumulativeTsn = cumulativeTsn;
        this.receiveCredit = receiveCredit;
        this.gaps = gaps.clone();
        this.duplicates = duplicates.clone();
        // 부호 없는 범위 밖의 중복 TSN은 쓰지 않는다.
        for (long duplicate : this.duplicates) {
            if (duplicate < 0 || duplicate > 0xffffffffL) {
                throw new IllegalArgumentException("Invalid SCTP duplicate TSN");
            }
        }
        // 확인 범위는 손상 없이 개별 구간으로 보존한다.
        for (Gap gap : this.gaps) {
            if (gap == null) {
                throw new IllegalArgumentException("Missing SCTP acknowledgement gap");
            }
        }
    }

    /** Reads a selective acknowledgement. / 선택 확인 응답을 읽는다.
     * @param chunk incoming SACK chunk / 수신 SACK 청크
     * @return parsed SACK / 읽은 SACK */
    static SctpSack parse(Chunk chunk) {
        byte[] value = chunk.getValue();
        if (chunk.getType() != TYPE || value.length < FIXED_SIZE) {
            throw new IllegalArgumentException("Invalid SCTP SACK");
        }
        ByteBuffer input = ByteBuffer.wrap(value);
        long cumulativeTsn = input.getInt() & 0xffffffffL;
        long receiveCredit = input.getInt() & 0xffffffffL;
        int gapCount = input.getShort() & 0xffff;
        int duplicateCount = input.getShort() & 0xffff;
        if (input.remaining() != 4 * (gapCount + duplicateCount)) {
            throw new IllegalArgumentException("Unexpected SCTP SACK length");
        }
        Gap[] gaps = new Gap[gapCount];
        long[] duplicates = new long[duplicateCount];
        // 송신자가 알린 순서대로 구간과 중복 TSN을 읽는다.
        for (int i = 0; i < gaps.length; i++) {
            gaps[i] = new Gap(input.getShort() & 0xffff, input.getShort() & 0xffff);
        }
        // 중복 TSN을 부호 없는 32비트 순번으로 읽는다.
        for (int i = 0; i < duplicates.length; i++) {
            duplicates[i] = input.getInt() & 0xffffffffL;
        }
        return new SctpSack(cumulativeTsn, receiveCredit, gaps, duplicates);
    }

    /** Writes the window and acknowledgement blocks. / 윈도와 확인 응답 블록을 쓴다.
     * @return SCTP SACK chunk / SCTP SACK 청크 */
    Chunk encode() {
        ByteBuffer buffer = ByteBuffer.allocate(FIXED_SIZE + 4 * (gaps.length + duplicates.length));
        buffer.putInt((int) cumulativeTsn).putInt((int) receiveCredit);
        buffer.putShort((short) gaps.length).putShort((short) duplicates.length);
        // 블록을 먼저 쓰고 그 뒤에 중복 순번을 쓴다.
        for (Gap gap : gaps) {
            buffer.putShort((short) gap.start).putShort((short) gap.end);
        }
        // 중복 순번을 32비트 전송 순서로 기록한다.
        for (long duplicate : duplicates) {
            buffer.putInt((int) duplicate);
        }
        return Chunk.of(TYPE, 0, buffer.array());
    }

    /** Returns a copy of the acknowledgement block array. / 확인 응답 블록 배열의 복사본을 반환한다.
     * @return immutable gaps in their wire order / 전송 순서대로 담은 불변 구간 */
    Gap[] getGaps() {
        return gaps.clone();
    }

    /** Returns a copy of the duplicate TSN array. / 중복 TSN 배열의 복사본을 반환한다.
     * @return duplicate TSNs / 중복 TSN */
    long[] getDuplicates() {
        return duplicates.clone();
    }

    /** Inclusive start and end offsets of a received interval. / 수신 구간 시작·끝의 포함 오프셋. */
    static final class Gap {
        /** First received offset after the cumulative TSN. / 누적 TSN 뒤의 첫 수신 오프셋. */
        final int start;
        /** Last received offset after the cumulative TSN. / 누적 TSN 뒤의 마지막 수신 오프셋. */
        final int end;

        /** Constructs a received interval. / 수신 구간을 구성한다.
         * @param start inclusive start offset / 시작 포함 오프셋
         * @param end inclusive end offset / 끝 포함 오프셋 */
        Gap(int start, int end) {
            if (start < 1 || start > end || end > 65535) {
                throw new IllegalArgumentException("Invalid SCTP acknowledgement gap");
            }
            this.start = start;
            this.end = end;
        }
    }
}
