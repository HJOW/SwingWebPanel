package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;

/** Tests DTLS handshake fragment boundaries and reassembly. / DTLS 핸드셰이크 조각 경계와 재조립을 시험한다. */
public final class DtlsHandshakeFragmentTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public DtlsHandshakeFragmentTest() {
    }

    /** Encodes explicit uint24 and uint16 values and parses two fragments in one record. / 명시적인 uint24·uint16 값을 쓰고 레코드 하나의 조각 두 개를 읽는다.
     * @throws Exception on unexpected decoding failure / 예상치 못한 디코딩 실패 시 */
    public void testFragmentHeaderAndRecordBoundaries() throws Exception {
        byte[] body = { 7, 8 };
        DtlsHandshakeFragment fragment = new DtlsHandshakeFragment(11, 0x10204, 0x4321, 0x10201, body);
        byte[] expected = { 11, 1, 2, 4, 0x43, 0x21, 1, 2, 1, 0, 0, 2, 7, 8 };
        body[0] = 0;
        Check.isTrue(Arrays.equals(expected, fragment.encode()), "fragment owns source and uses DTLS header");
        byte[] done = new DtlsHandshakeFragment(14, 0, 0x4322, 0, new byte[0]).encode();
        byte[] record = Arrays.copyOf(expected, expected.length + done.length);
        System.arraycopy(done, 0, record, expected.length, done.length);
        List<DtlsHandshakeFragment> decoded = DtlsHandshakeFragment.parse(record);
        Check.equal(2, decoded.size(), "two fragments in a record");
        Check.equal(0x10204, decoded.get(0).getMessageLength(), "24-bit body size");
        Check.equal(0x10201, decoded.get(0).getOffset(), "24-bit offset");
        Check.equal(0x4322, decoded.get(1).getSequence(), "empty message still has a sequence");
        Check.equal(0, decoded.get(1).getData().length, "valid empty ServerHelloDone");
        rejectsRecord(Arrays.copyOf(record, record.length - 1));
        expected[8] = 3;
        rejectsRecord(expected);
    }

    /** Reassembles packets arriving out of order with consistent overlap and duplicates. / 일관된 겹침과 중복이 있는 순서 밖 패킷을 재조립한다.
     * @throws Exception on unexpected reassembly failure / 예상치 못한 재조립 실패 시 */
    public void testOutOfOrderAndOverlappingFragments() throws Exception {
        DtlsHandshakeReassembler inbound = new DtlsHandshakeReassembler(2, 64, 128);
        inbound.offer(part(3, 0, 0));
        inbound.offer(part(2, 4, 2, 3, 4));
        inbound.offer(part(2, 4, 2, 3, 4));
        Check.equal(null, inbound.poll(), "complete future message waits for missing first bytes");
        inbound.offer(part(2, 4, 0, 1, 2, 3));
        DtlsHandshakeFragment first = inbound.poll();
        Check.equal(2, first.getSequence(), "first expected sequence completes");
        Check.equal(0, first.getOffset(), "canonical message offset");
        Check.isTrue(Arrays.equals(new byte[] { 1, 2, 3, 4 }, first.getData()), "assembled body");
        Check.equal(3, inbound.poll().getSequence(), "buffered message then emitted");
        inbound.offer(part(2, 4, 0, 1, 2, 3, 4));
        Check.equal(null, inbound.poll(), "already delivered message is ignored");
    }

    /** Rejects conflicting overlap without discarding previously accepted bytes. / 앞서 수락한 바이트를 버리지 않으면서 충돌하는 중복을 거부한다.
     * @throws Exception on unexpected reassembly failure / 예상치 못한 재조립 실패 시 */
    public void testConflictDoesNotPartiallyReplaceBody() throws Exception {
        DtlsHandshakeReassembler inbound = new DtlsHandshakeReassembler(0, 16, 32);
        inbound.offer(part(0, 5, 3, 8, 9));
        rejectsFragment(inbound, part(0, 5, 1, 1, 2, 6));
        rejectsFragment(inbound, part(0, 6, 0, 0));
        inbound.offer(part(0, 5, 0, 4, 5, 6));
        Check.isTrue(Arrays.equals(new byte[] { 4, 5, 6, 8, 9 }, inbound.poll().getData()), "conflicting fragment left no changes");
    }

    /** Enforces allocation bounds and prevents message-sequence rollover. / 할당 한도를 강제하고 메시지 순번 넘침을 방지한다.
     * @throws Exception on unexpected reassembly failure / 예상치 못한 재조립 실패 시 */
    public void testReassemblyBoundsAndSequenceEnd() throws Exception {
        DtlsHandshakeReassembler inbound = new DtlsHandshakeReassembler(65534, 4, 6);
        rejectsFragment(inbound, part(65534, 5, 0, 1));
        inbound.offer(part(65534, 4, 0, 1, 2, 3, 4));
        rejectsFragment(inbound, part(65535, 4, 0, 1));
        Check.equal(65534, inbound.poll().getSequence(), "body buffer released by delivery");
        inbound.offer(part(65535, 4, 0, 1, 2, 3, 4));
        Check.equal(65535, inbound.poll().getSequence(), "last valid sequence");
        inbound.offer(part(0, 1, 0, 1));
        Check.equal(null, inbound.poll(), "no rollover to zero");
    }

    /** Makes a synthetic Certificate fragment for the identified range. / 식별한 구간의 합성 Certificate 조각을 만든다.
     * @param sequence handshake sequence / 핸드셰이크 순번
     * @param total body size / 본문 크기
     * @param offset fragment start / 조각 시작
     * @param values fragment bytes as integers / 정수로 표현한 조각 바이트
     * @return handshake fragment / 핸드셰이크 조각 */
    private static DtlsHandshakeFragment part(int sequence, int total, int offset, int... values) {
        byte[] data = new byte[values.length];
        for (int i = 0; i < data.length; i++) { // 시험 데이터의 정수를 순서대로 바이트에 담는다.
            data[i] = (byte) values[i];
        }
        return new DtlsHandshakeFragment(11, total, sequence, offset, data);
    }

    /** Checks that malformed handshake record contents produce a decode error. / 형식이 잘못된 핸드셰이크 레코드가 디코딩 오류를 내는지 확인한다.
     * @param record record fragment bytes / 레코드 조각 바이트
     * @throws Exception for an unexpected failure / 예상치 못한 실패 시 */
    private static void rejectsRecord(byte[] record) throws Exception {
        try {
            DtlsHandshakeFragment.parse(record);
            throw new AssertionError("malformed handshake fragment was decoded");
        } catch (Tls13Exception expected) {
            Check.equal(Tls13Exception.DECODE_ERROR, expected.alert(), "malformed record decode error");
        }
    }

    /** Checks that invalid reassembly data produces a decode error. / 잘못된 재조립 데이터가 디코딩 오류를 내는지 확인한다.
     * @param inbound reassembler / 재조립기
     * @param fragment invalid or over-budget fragment / 잘못됐거나 한도를 넘는 조각
     * @throws Exception for an unexpected failure / 예상치 못한 실패 시 */
    private static void rejectsFragment(DtlsHandshakeReassembler inbound, DtlsHandshakeFragment fragment) throws Exception {
        try {
            inbound.offer(fragment);
            throw new AssertionError("invalid reassembly data was accepted");
        } catch (Tls13Exception expected) {
            Check.equal(Tls13Exception.DECODE_ERROR, expected.alert(), "reassembly decode error");
        }
    }
}
