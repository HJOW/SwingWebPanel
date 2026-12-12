package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.Bytes;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.HashAlg;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.Prf12;

/** Directional DTLS 1.2 AES-GCM key schedule with extended master secret. / 확장 마스터 비밀을 쓰는 DTLS 1.2 AES-GCM 방향별 키 스케줄. */
public final class DtlsKeySchedule {
    /** The full TLS 1.2 extended master secret length. / TLS 1.2 확장 마스터 비밀의 전체 길이. */
    private static final int MASTER_LENGTH = 48;
    /** Length of a handshake random. / 핸드셰이크 난수 길이. */
    private static final int RANDOM_LENGTH = 32;
    /** Length of an AES-128 key. / AES-128 키 길이. */
    private static final int KEY_LENGTH = 16;
    /** Length of a fixed AES-GCM nonce salt. / 고정 AES-GCM nonce salt 길이. */
    private static final int SALT_LENGTH = 4;
    /** Verify_data length for DTLS Finished in this cipher suite. / 이 암호 스위트 DTLS Finished의 verify_data 길이. */
    private static final int FINISHED_LENGTH = 12;
    /** Two 16-byte SRTP master keys and two 14-byte master salts. / SRTP 마스터 키 16바이트 두 개와 마스터 salt 14바이트 두 개. */
    private static final int SRTP_EXPORT_LENGTH = 60;

    /** Derived master secret retained while Finished calculation is in progress. / Finished 계산 중 유지하는 파생 마스터 비밀. */
    private final byte[] master;
    /** RFC 5705 exporter seed in client-then-server order. / 클라이언트·서버 순서의 RFC 5705 exporter 시드. */
    private final byte[] exporterSeed;
    /** Single receive context for the first protected epoch. / 첫 보호 에포크의 유일한 수신 문맥. */
    private final DtlsAesGcm read;
    /** Single send context for the first protected epoch. / 첫 보호 에포크의 유일한 송신 문맥. */
    private final DtlsAesGcm write;
    /** Whether the master secret and record keys have been closed. / 마스터 비밀과 레코드 키를 닫았는지 여부. */
    private boolean closed;

    /** Derives role-specific write and read keys for a completed ECDHE exchange. / 완료된 ECDHE 교환에서 역할별 송신·수신 키를 파생한다.
     * @param premaster shared 32-byte P-256 ECDHE value / 공유 32바이트 P-256 ECDHE 값
     * @param clientRandom ClientHello random / ClientHello 난수
     * @param serverRandom ServerHello random / ServerHello 난수
     * @param sessionHash SHA-256 transcript hash through ClientKeyExchange / ClientKeyExchange까지의 SHA-256 트랜스크립트 해시
     * @param client whether this endpoint is the DTLS client / 이 끝점이 DTLS 클라이언트인지 여부 */
    public DtlsKeySchedule(byte[] premaster, byte[] clientRandom, byte[] serverRandom, byte[] sessionHash, boolean client) {
        if (premaster.length != 32 || clientRandom.length != RANDOM_LENGTH || serverRandom.length != RANDOM_LENGTH
                || sessionHash.length != HashAlg.SHA256.length()) {
            throw new IllegalArgumentException("Invalid DTLS key schedule input length");
        }
        master = Prf12.prf(HashAlg.SHA256, premaster, "extended master secret", sessionHash, MASTER_LENGTH);
        exporterSeed = Bytes.concat(clientRandom, serverRandom);
        byte[] keyBlock = Prf12.prf(HashAlg.SHA256, master, "key expansion", Bytes.concat(serverRandom, clientRandom),
                2 * (KEY_LENGTH + SALT_LENGTH));
        try {
            write = direction(keyBlock, client, true);
            read = direction(keyBlock, !client, false);
        } finally {
            Bytes.wipe(keyBlock);
        }
    }

    /** Returns this association's existing send context without resetting its sequence. / 순번을 재설정하지 않고 연결의 기존 송신 문맥을 반환한다.
     * @return protected send context / 보호 송신 문맥 */
    public DtlsAesGcm getWrite() {
        return write;
    }

    /** Returns the existing receive context and its replay state. / 기존 수신 문맥과 재생 상태를 반환한다.
     * @return protected receive context / 보호 수신 문맥 */
    public DtlsAesGcm getRead() {
        return read;
    }

    /** Derives the Finished verification bytes for one handshake sender. / 한 핸드셰이크 송신자의 Finished 검증 바이트를 파생한다.
     * @param clientFinished true for the DTLS client message / DTLS 클라이언트 메시지면 true
     * @param transcriptHash hash of preceding canonical handshake messages / 앞서 정규화한 핸드셰이크 메시지의 해시
     * @return 12 verify_data bytes / verify_data 바이트 12개 */
    public synchronized byte[] finished(boolean clientFinished, byte[] transcriptHash) {
        if (closed) {
            throw new IllegalStateException("The DTLS key schedule is closed");
        }
        if (transcriptHash.length != HashAlg.SHA256.length()) {
            throw new IllegalArgumentException("Invalid DTLS Finished transcript hash");
        }
        return Prf12.prf(HashAlg.SHA256, master, clientFinished ? "client finished" : "server finished", transcriptHash, FINISHED_LENGTH);
    }

    /** Derives the key block for SRTP_AES128_CM_HMAC_SHA1_80 without an exporter context. / exporter 문맥 없이 SRTP_AES128_CM_HMAC_SHA1_80용 키 블록을 파생한다.
     * @return client key, server key, client salt and server salt in that order / 클라이언트 키, 서버 키, 클라이언트 salt, 서버 salt 순의 바이트 */
    synchronized byte[] exportSrtp() {
        if (closed) {
            throw new IllegalStateException("The DTLS key schedule is closed");
        }
        return Prf12.prf(HashAlg.SHA256, master, "EXTRACTOR-dtls_srtp", exporterSeed, SRTP_EXPORT_LENGTH);
    }

    /** Erases the master secret and both directional protection contexts. / 마스터 비밀과 양쪽 방향별 보호 문맥을 지운다. */
    public synchronized void close() {
        if (!closed) {
            closed = true;
            Bytes.wipe(master);
            Bytes.wipe(exporterSeed);
            write.close();
            read.close();
        }
    }

    /** Extracts the selected writer's key and salt from the TLS 1.2 key block. / TLS 1.2 키 블록에서 선택한 송신자의 키와 salt를 꺼낸다.
     * @param keyBlock complete key expansion bytes / 전체 키 확장 바이트
     * @param client uses the client_write_key and client_write_IV fields if true / true이면 클라이언트 송신 키와 IV 사용
     * @param writing whether the local context sends records / 로컬 문맥이 레코드를 송신하는지 여부
     * @return protected DTLS context for epoch one / 에포크 1의 보호 DTLS 문맥 */
    private static DtlsAesGcm direction(byte[] keyBlock, boolean client, boolean writing) {
        int keyStart = client ? 0 : KEY_LENGTH;
        int saltStart = client ? 2 * KEY_LENGTH : 2 * KEY_LENGTH + SALT_LENGTH;
        byte[] key = Arrays.copyOfRange(keyBlock, keyStart, keyStart + KEY_LENGTH);
        byte[] salt = Arrays.copyOfRange(keyBlock, saltStart, saltStart + SALT_LENGTH);
        try {
            return new DtlsAesGcm(key, salt, 1, writing);
        } finally {
            Bytes.wipe(key);
            Bytes.wipe(salt);
        }
    }
}
