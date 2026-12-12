package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.proto.RecordLayer;

/** Tests DTLS records fitting wholly inside each datagram. / 데이터그램마다 완전히 들어가는 DTLS 레코드를 시험한다. */
public final class DtlsRecordTest {
    /** DTLS handshake record with a legacy header version and a multibyte sequence. / 예전 헤더 버전과 여러 바이트 순번을 가진 DTLS 핸드셰이크 레코드. */
    private static final byte[] CLIENT_RECORD = { 22, (byte) 0xfe, (byte) 0xff, 0, 0, 1, 2, 3, 4, 5, 6, 0, 2, 9, 8 };

    /** Creates the suite. / 시험 모음을 만든다. */
    public DtlsRecordTest() {
    }

    /** Parses and encodes a record with explicit epoch and sequence bytes. / 명시적인 에포크·순번 바이트로 레코드를 읽고 인코딩한다.
     * @throws Exception on an unexpected framing error / 예상 밖 프레이밍 오류 시 */
    public void testExactRecordOnTheWire() throws Exception {
        DtlsRecord record = DtlsRecord.parseDatagram(CLIENT_RECORD, 0, CLIENT_RECORD.length).get(0);
        Check.equal(RecordLayer.HANDSHAKE, record.getType(), "outer content type");
        Check.equal(DtlsRecord.VERSION_10, record.getVersion(), "legacy initial record version");
        Check.equal(0, record.getEpoch(), "plaintext epoch");
        Check.equal(Long.valueOf(0x010203040506L), Long.valueOf(record.getSequence()), "48-bit explicit counter");
        Check.isTrue(Arrays.equals(CLIENT_RECORD, record.encode()), "byte-exact header and fragment");
        byte[] incoming = record.getFragment();
        incoming[0] = 0;
        Check.equal(9, record.getFragment()[0] & 0xff, "fragment held independently");
    }

    /** Reads multiple records from a nonzero receive-buffer offset. / 수신 버퍼의 0이 아닌 위치에서 레코드 여러 개를 읽는다.
     * @throws Exception on an unexpected framing error / 예상 밖 프레이밍 오류 시 */
    public void testRecordBoundariesInsideADatagram() throws Exception {
        byte[] fragment = { 5, 1, 7 };
        DtlsRecord protectedRecord = new DtlsRecord(RecordLayer.APPLICATION_DATA, DtlsRecord.VERSION_12, 65535, DtlsRecord.MAX_SEQUENCE, fragment);
        fragment[0] = 7;
        byte[] protectedBytes = protectedRecord.encode();
        byte[] buffer = new byte[7 + CLIENT_RECORD.length + protectedBytes.length];
        System.arraycopy(CLIENT_RECORD, 0, buffer, 5, CLIENT_RECORD.length);
        System.arraycopy(protectedBytes, 0, buffer, 5 + CLIENT_RECORD.length, protectedBytes.length);
        List<DtlsRecord> records = DtlsRecord.parseDatagram(buffer, 5, CLIENT_RECORD.length + protectedBytes.length);
        Check.equal(2, records.size(), "two complete datagram records");
        DtlsRecord second = records.get(1);
        Check.equal(65535, second.getEpoch(), "full unsigned epoch");
        Check.equal(Long.valueOf(DtlsRecord.MAX_SEQUENCE), Long.valueOf(second.getSequence()), "full unsigned sequence");
        Check.equal(Long.valueOf(-1L), Long.valueOf(second.getEpochSequence()), "eight sequence-and-epoch bytes for AEAD");
        buffer[5 + CLIENT_RECORD.length + DtlsRecord.HEADER_SIZE] = 0;
        Check.equal(5, second.getFragment()[0] & 255, "independent receive-buffer copy");
    }

    /** Rejects torn record headers, truncated payloads and incorrect DTLS wire versions. / 잘린 레코드 헤더·페이로드와 잘못된 DTLS 버전을 거부한다.
     * @throws Exception when the error differs from a framing error / 프레이밍과 다른 오류가 발생하면 */
    public void testTruncatedAndInvalidRecordHeaders() throws Exception {
        for (int length = 0; length < CLIENT_RECORD.length; length++) { // 모든 잘린 경계를 프레이밍 오류로 거부한다.
            rejects(Arrays.copyOf(CLIENT_RECORD, length));
        }
        rejects(Arrays.copyOf(CLIENT_RECORD, CLIENT_RECORD.length + 2));
        byte[] wrongVersion = CLIENT_RECORD.clone();
        wrongVersion[1] = 3;
        rejects(wrongVersion);
        byte[] large = CLIENT_RECORD.clone();
        large[11] = (byte) 0xff;
        rejects(large);
    }

    /** Applies distinct plaintext and protected-record limits before encoding. / 인코딩 전에 평문과 보호 레코드의 별도 한도를 적용한다.
     * @throws Exception when the permitted protected record cannot be read / 허용한 보호 레코드를 읽지 못하면 */
    public void testPlainAndEncryptedSizeLimits() throws Exception {
        byte[] protectedBody = new byte[RecordLayer.MAX_PLAINTEXT + 1];
        try {
            new DtlsRecord(RecordLayer.HANDSHAKE, DtlsRecord.VERSION_12, 0, 1, protectedBody);
            throw new AssertionError("oversized plaintext was encoded");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "invalid plaintext size");
        }
        DtlsRecord protectedRecord = new DtlsRecord(RecordLayer.HANDSHAKE, DtlsRecord.VERSION_12, 1, 1, protectedBody);
        byte[] wire = protectedRecord.encode();
        Check.equal(protectedBody.length, DtlsRecord.parseDatagram(wire, 0, wire.length).get(0).getFragment().length,
                "ciphertext bytes over plaintext limit");
    }

    /** Requires one datagram to fail DTLS framing. / 데이터그램이 DTLS 프레이밍에서 실패하는지 확인한다.
     * @param datagram bytes of a malformed record / 형식이 잘못된 레코드의 바이트
     * @throws Exception on an unexpected decoding failure / 예상치 못한 디코딩 오류 시 */
    private static void rejects(byte[] datagram) throws Exception {
        try {
            DtlsRecord.parseDatagram(datagram, 0, datagram.length);
            throw new AssertionError("malformed DTLS record was accepted");
        } catch (Tls13Exception expected) {
            Check.equal(Tls13Exception.DECODE_ERROR, expected.alert(), "decode error");
        }
    }
}
