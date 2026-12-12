package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.Hex;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.HashAlg;
import org.duckdns.hjow.swingwebpanel.tls13.proto.RecordLayer;

/** Tests the canonical DTLS transcript, Finished derivation and directional keys. / 정규 DTLS 트랜스크립트와 Finished 파생·방향별 키를 시험한다. */
public final class DtlsKeyScheduleTest {
    /** Session hash used in an independent HMAC-SHA256 reference. / 독립 HMAC-SHA256 참조에 쓰는 세션 해시. */
    private static final byte[] SESSION_HASH = Hex.decode("1f4b0826f26587f87e0220523a6c8e3614687009c1f1d9b38d7a07fe177982a2");

    /** Creates the suite. / 시험 모음을 만든다. */
    public DtlsKeyScheduleTest() {
    }

    /** Matches independent Finished and encrypted key schedule outputs. / 독립 Finished 및 키 스케줄 암호화 출력과 대조한다.
     * @throws Exception on unexpected key or record error / 예상치 못한 키 또는 레코드 오류 시 */
    public void testIndependentExtendedMasterAndDirectionalKeys() throws Exception {
        DtlsKeySchedule client = new DtlsKeySchedule(incrementing(0), incrementing(32), incrementing(64), SESSION_HASH, true);
        DtlsKeySchedule server = new DtlsKeySchedule(incrementing(0), incrementing(32), incrementing(64), SESSION_HASH, false);
        try {
            Check.equal("ae61bb96cf2330200e252a16", Hex.encode(client.finished(true, SESSION_HASH)), "independent client Finished");
            Check.equal("1fb96d649dc3ece531640911", Hex.encode(server.finished(false, SESSION_HASH)), "independent server Finished");
            Check.equal("7969abcc6006bb036eae6a4b8c1be09da1e9598423a4dafed11c40c9daf1d81d65dd07d30160e269c4858cb7717d65ed5bc496cc1a77399487be6882",
                    Hex.encode(client.exportSrtp()), "independent DTLS-SRTP exporter output");
            Check.isTrue(Arrays.equals(client.exportSrtp(), server.exportSrtp()), "both roles derive the same ordered SRTP key block");
            byte[] application = Hex.decode("1299");
            DtlsRecord fromClient = client.getWrite().seal(RecordLayer.APPLICATION_DATA, application);
            Check.equal("00010000000000009a20793464070a45e5bf0ab4ee3d3fc7066f", Hex.encode(fromClient.getFragment()),
                    "key-block order and nonce salt match independent AES-GCM");
            Check.isTrue(Arrays.equals(application, server.getRead().open(fromClient)), "server uses the client write keys for reading");
            DtlsRecord fromServer = server.getWrite().seal(RecordLayer.APPLICATION_DATA, application);
            Check.isTrue(Arrays.equals(application, client.getRead().open(fromServer)), "client uses the server write keys for reading");
            Check.isFalse(Arrays.equals(fromClient.getFragment(), fromServer.getFragment()), "independent role key material");
            Check.equal(Long.valueOf(1), Long.valueOf(client.getWrite().seal(RecordLayer.APPLICATION_DATA, application).getSequence()),
                    "further calls do not reinstantiate encryption or reset the nonce");
        } finally {
            client.close();
            server.close();
        }
    }

    /** Hashes a reassembled message exactly once and excludes the pre-cookie transcript. / 재조립한 메시지를 한 번 해시하고 쿠키 교환 전 트랜스크립트를 제외한다.
     * @throws Exception on unexpected transcript error / 예상치 못한 트랜스크립트 오류 시 */
    public void testTranscriptCanonicalOrderAndCookieReset() throws Exception {
        DtlsTranscript transcript = new DtlsTranscript(64);
        transcript.add(new DtlsHandshakeFragment(1, 1, 0, 0, new byte[] { 12 }));
        transcript.reset();
        DtlsHandshakeReassembler reassembly = new DtlsHandshakeReassembler(1, 32, 64);
        reassembly.offer(new DtlsHandshakeFragment(1, 4, 1, 2, new byte[] { 8, 9 }));
        reassembly.offer(new DtlsHandshakeFragment(1, 4, 1, 0, new byte[] { 6, 7 }));
        transcript.add(reassembly.poll());
        byte[] canonical = Hex.decode("01000004000100000000000406070809");
        Check.isTrue(Arrays.equals(canonical, transcript.snapshot()), "canonical header before hashing");
        Check.isTrue(Arrays.equals(HashAlg.SHA256.digest(canonical), transcript.hash()), "transcript hash equals complete DTLS handshake bytes");
    }

    /** Rejects incomplete transcripts, keeps earlier messages and closes the key schedule. / 불완전한 트랜스크립트를 거부해 앞선 메시지를 유지하고 키 스케줄을 닫는다.
     * @throws Exception on unexpected transcript error / 예상치 못한 트랜스크립트 오류 시 */
    public void testTranscriptCapacityAndKeyScheduleClosure() throws Exception {
        DtlsTranscript transcript = new DtlsTranscript(15);
        try {
            transcript.add(new DtlsHandshakeFragment(1, 3, 0, 0, new byte[] { 1, 2 }));
            throw new AssertionError("incomplete DTLS handshake message was accepted");
        } catch (IllegalArgumentException expected) {
            Check.equal(0, transcript.snapshot().length, "incomplete message does not extend transcript");
        }
        transcript.add(new DtlsHandshakeFragment(1, 3, 0, 0, new byte[] { 1, 2, 3 }));
        try {
            transcript.add(new DtlsHandshakeFragment(14, 0, 1, 0, new byte[0]));
            throw new AssertionError("transcript exceeded its limit");
        } catch (Tls13Exception expected) {
            Check.equal(15, transcript.snapshot().length, "capacity error retains earlier messages");
        }
        DtlsKeySchedule server = new DtlsKeySchedule(incrementing(0), incrementing(32), incrementing(64), SESSION_HASH, false);
        server.close();
        try {
            server.finished(false, SESSION_HASH);
            throw new AssertionError("closed key schedule still computes Finished");
        } catch (IllegalStateException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "closed secret cannot be used");
        }
    }

    /** Makes a contiguous range of 32 test bytes. / 시험용으로 연속 바이트 32개를 만든다.
     * @param start first byte value / 첫 바이트 값
     * @return incrementing test input / 증가하는 시험 입력 */
    private static byte[] incrementing(int start) {
        byte[] values = new byte[32];
        for (int i = 0; i < values.length; i++) { // 고정 비교 벡터의 다음 바이트를 채운다.
            values[i] = (byte) (start + i);
        }
        return values;
    }
}
