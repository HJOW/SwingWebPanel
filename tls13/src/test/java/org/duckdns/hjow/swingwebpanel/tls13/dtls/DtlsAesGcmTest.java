package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.Hex;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.proto.RecordLayer;

/** Exercises authenticated DTLS record protection and its replay window. / DTLS 레코드 보호의 인증과 재생 창을 시험한다. */
public final class DtlsAesGcmTest {
    /** Hex AES-128 test key. / 16진 AES-128 시험 키. */
    private static final byte[] KEY = Hex.decode("000102030405060708090a0b0c0d0e0f");
    /** Hex fixed nonce salt. / 16진 고정 nonce salt. */
    private static final byte[] SALT = Hex.decode("10203040");
    /** Plaintext for the independent .NET AES-GCM comparison. / 독립 .NET AES-GCM 비교에 쓰는 평문. */
    private static final byte[] TEXT = Hex.decode("746573742064617461");

    /** Creates the suite. / 시험 모음을 만든다. */
    public DtlsAesGcmTest() {
    }

    /** Compares encrypted bytes to an independent AES-GCM result. / 암호화 바이트를 독립 AES-GCM 결과와 비교한다.
     * @throws Exception on unexpected authentication failure / 예상치 못한 인증 오류 시 */
    public void testIndependentRecordVector() throws Exception {
        DtlsAesGcm write = new DtlsAesGcm(KEY, SALT, 1, true);
        DtlsAesGcm read = new DtlsAesGcm(KEY, SALT, 1, false);
        try {
            DtlsRecord record = write.seal(RecordLayer.APPLICATION_DATA, TEXT);
            byte[] expected = Hex.decode("0001000000000000350db66565541f5490d710ccf0e956b88818ec2ff243318532");
            Check.isTrue(Arrays.equals(expected, record.getFragment()), "explicit nonce, ciphertext and tag");
            Check.isTrue(Arrays.equals(TEXT, read.open(record)), "authenticated GCM plaintext");
            Check.equal(null, read.open(record), "authenticated duplicate is dropped");
        } finally {
            write.close();
            read.close();
        }
    }

    /** Accepts authenticated reordering and discards duplicate and stale sequences. / 인증된 순서 뒤바뀜을 허용하고 중복·오래된 순번을 버린다.
     * @throws Exception on unexpected authentication failure / 예상치 못한 인증 오류 시 */
    public void testReorderedRecordsAndWindowEdge() throws Exception {
        DtlsAesGcm write = new DtlsAesGcm(KEY, SALT, 2, true);
        DtlsAesGcm read = new DtlsAesGcm(KEY, SALT, 2, false);
        try {
            DtlsRecord[] packets = new DtlsRecord[66];
            for (int i = 0; i < packets.length; i++) { // 한 수신 창보다 큰 범위의 보호 레코드를 만든다.
                packets[i] = write.seal(RecordLayer.APPLICATION_DATA, new byte[] { (byte) i });
            }
            Check.equal(65, read.open(packets[65])[0] & 0xff, "new highest sequence");
            Check.equal(2, read.open(packets[2])[0] & 0xff, "last valid point of the receive window");
            Check.equal(null, read.open(packets[2]), "duplicate of a reordered record");
            Check.equal(null, read.open(packets[1]), "one before the receive window");
            Check.equal(64, read.open(packets[64])[0] & 0xff, "another unseen recent sequence");
        } finally {
            write.close();
            read.close();
        }
    }

    /** Keeps the replay state unchanged when authentication fails. / 인증에 실패해도 재생 추적 상태를 바꾸지 않는다.
     * @throws Exception on unexpected authentication failure / 예상치 못한 인증 오류 시 */
    public void testTamperingAndWrongEpochDoNotAdvanceWindow() throws Exception {
        DtlsAesGcm write = new DtlsAesGcm(KEY, SALT, 1, true);
        DtlsAesGcm read = new DtlsAesGcm(KEY, SALT, 1, false);
        try {
            DtlsRecord original = write.seal(RecordLayer.HANDSHAKE, TEXT);
            rejects(read, new DtlsRecord(RecordLayer.HANDSHAKE, DtlsRecord.VERSION_12, 1, 4000, original.getFragment()));
            rejects(read, new DtlsRecord(RecordLayer.ALERT, DtlsRecord.VERSION_12, 1, 0, original.getFragment()));
            Check.equal(null, read.open(new DtlsRecord(RecordLayer.HANDSHAKE, DtlsRecord.VERSION_12, 2, 0, original.getFragment())),
                    "different key epoch is not consumed");
            byte[] modified = original.getFragment();
            modified[modified.length - 1] ^= 1;
            rejects(read, new DtlsRecord(RecordLayer.HANDSHAKE, DtlsRecord.VERSION_12, 1, 0, modified));
            Check.isTrue(Arrays.equals(TEXT, read.open(original)), "original record remains eligible");
        } finally {
            write.close();
            read.close();
        }
    }

    /** Prevents seal and open use after the epoch keys are released. / 에포크 키를 해제한 뒤 암호화·복호화 사용을 방지한다.
     * @throws Exception on unexpected failure / 예상치 못한 실패 시 */
    public void testCloseReleasesDirectionalContext() throws Exception {
        DtlsAesGcm write = new DtlsAesGcm(KEY, SALT, 1, true);
        write.close();
        write.close();
        try {
            write.seal(RecordLayer.APPLICATION_DATA, TEXT);
            throw new AssertionError("closed GCM writer still active");
        } catch (IllegalStateException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "closed direction rejected");
        }
    }

    /** Requires authentication failure for altered local test data. / 변경된 로컬 시험 데이터에 대해 인증 실패를 요구한다.
     * @param read protected receive state / 보호 수신 상태
     * @param record invalid record / 잘못된 레코드
     * @throws Exception on other errors / 다른 오류가 발생한 경우 */
    private static void rejects(DtlsAesGcm read, DtlsRecord record) throws Exception {
        try {
            read.open(record);
            throw new AssertionError("altered protected record was accepted");
        } catch (Tls13Exception expected) {
            Check.equal(Tls13Exception.BAD_RECORD_MAC, expected.alert(), "authentication failure");
        }
    }
}
