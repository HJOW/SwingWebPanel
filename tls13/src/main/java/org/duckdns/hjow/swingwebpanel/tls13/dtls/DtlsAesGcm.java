package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.Aead;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.AesGcm;
import org.duckdns.hjow.swingwebpanel.tls13.proto.RecordLayer;

/** One direction of DTLS 1.2 AES-128-GCM protection and replay tracking. / DTLS 1.2 AES-128-GCM 보호와 재생 추적의 한 방향. */
public final class DtlsAesGcm {
    /** Fixed portion of the AES-GCM nonce. / AES-GCM nonce의 고정 부분. */
    private static final int SALT_LENGTH = 4;
    /** Explicit nonce portion in each protected record. / 각 보호 레코드에 실리는 명시 nonce 부분. */
    private static final int EXPLICIT_LENGTH = 8;
    /** Number of recently authenticated records tracked by one bitmap. / 비트맵 하나로 추적할 최근 인증 레코드 수. */
    private static final int WINDOW_SIZE = 64;

    /** The existing Java 6-compatible AEAD primitive. / 기존 Java 6 호환 AEAD 프리미티브. */
    private final Aead cipher;
    /** Fixed nonce salt for this direction. / 이 방향의 고정 nonce salt. */
    private final byte[] salt;
    /** Cipher-state epoch for all protected records. / 보호 레코드의 암호 상태 에포크. */
    private final int epoch;
    /** Whether this instance protects outgoing records. / 이 인스턴스가 송신 레코드를 보호하는지 여부. */
    private final boolean writing;
    /** Next unsent record sequence. / 아직 송신하지 않은 다음 레코드 순번. */
    private long nextSequence;
    /** Greatest received authenticated sequence, initially absent. / 인증한 수신 순번의 최댓값. 처음에는 없다. */
    private long received = -1;
    /** Received sequences relative to the greatest authenticated sequence. / 가장 큰 인증 순번을 기준으로 수신한 순번. */
    private long bitmap;
    /** Whether the directional keys were released. / 방향별 키가 해제됐는지 여부. */
    private boolean closed;

    /** Configures directional keys for a new nonzero epoch. / 새 비영 에포크의 방향별 키를 구성한다.
     * @param key sixteen-byte AES key / 16바이트 AES 키
     * @param salt fixed four-byte nonce part / 고정 4바이트 nonce 부분
     * @param epoch protected cipher epoch / 보호 암호 에포크
     * @param writing whether to protect rather than receive records / 수신 또는 송신 레코드 보호 방향 */
    public DtlsAesGcm(byte[] key, byte[] salt, int epoch, boolean writing) {
        if (key == null || key.length != 16 || salt == null || salt.length != SALT_LENGTH || epoch <= 0 || epoch > 0xffff) {
            throw new IllegalArgumentException("Invalid DTLS AES-128-GCM key, salt or epoch");
        }
        cipher = new AesGcm(key);
        this.salt = salt.clone();
        this.epoch = epoch;
        this.writing = writing;
    }

    /** Creates the next protected write record with a never-reused explicit nonce. / 재사용하지 않는 명시 nonce를 사용해 다음 송신 보호 레코드를 만든다.
     * @param type TLS content type / TLS 내용 유형
     * @param plaintext complete record plaintext / 완전한 레코드 평문
     * @return protected record / 보호 레코드
     * @throws Tls13Exception if the epoch exhausted its sequence space / 에포크가 순번 공간을 소진하면 */
    public synchronized DtlsRecord seal(int type, byte[] plaintext) throws Tls13Exception {
        requireDirection(true);
        if (plaintext == null || plaintext.length > RecordLayer.MAX_PLAINTEXT) {
            throw new IllegalArgumentException("Invalid DTLS plaintext length");
        }
        if (nextSequence > DtlsRecord.MAX_SEQUENCE) {
            throw Tls13Exception.protocol(Tls13Exception.INTERNAL_ERROR, "DTLS write sequence exhausted");
        }
        long sequence = nextSequence++;
        long number = ((long) epoch << 48) | sequence;
        byte[] fragment = new byte[EXPLICIT_LENGTH + plaintext.length + Aead.TAG_LENGTH];
        ByteBuffer.wrap(fragment).putLong(number);
        cipher.seal(nonce(fragment), associatedData(number, type, plaintext.length), plaintext, 0, plaintext.length, fragment, EXPLICIT_LENGTH);
        return new DtlsRecord(type, DtlsRecord.VERSION_12, epoch, sequence, fragment);
    }

    /** Authenticates and decrypts a protected record for this read epoch. / 이 수신 에포크의 보호 레코드를 인증하고 복호한다.
     * @param record incoming protected record / 수신 보호 레코드
     * @return plaintext bytes or null for other epochs, versions or replayed sequences / 평문 바이트. 다른 에포크·버전 또는 재생 순번이면 null
     * @throws Tls13Exception when the AEAD tag fails or the protected record is malformed / AEAD 태그 검증 실패 또는 보호 레코드 오류 시 */
    public synchronized byte[] open(DtlsRecord record) throws Tls13Exception {
        requireDirection(false);
        if (record.getEpoch() != epoch || record.getVersion() != DtlsRecord.VERSION_12 || isReplay(record.getSequence())) {
            return null;
        }
        byte[] fragment = record.getFragment();
        int length = fragment.length - EXPLICIT_LENGTH - Aead.TAG_LENGTH;
        if (length < 0 || length > RecordLayer.MAX_PLAINTEXT) {
            throw Tls13Exception.protocol(Tls13Exception.BAD_RECORD_MAC, "Invalid DTLS protected record length");
        }
        byte[] decoded = new byte[length];
        if (!cipher.open(nonce(fragment), associatedData(record.getEpochSequence(), record.getType(), length),
                fragment, EXPLICIT_LENGTH, fragment.length - EXPLICIT_LENGTH, decoded, 0)) {
            throw Tls13Exception.protocol(Tls13Exception.BAD_RECORD_MAC, "DTLS record authentication failed");
        }
        markReceived(record.getSequence()); // 인증에 성공한 경우에만 재생 창을 이동한다.
        return decoded;
    }

    /** Clears directional key data and disables this epoch. / 방향별 키 데이터를 지우고 이 에포크를 비활성화한다. */
    public synchronized void close() {
        if (!closed) {
            closed = true;
            cipher.destroy();
            Arrays.fill(salt, (byte) 0);
        }
    }

    /** Checks that an operation uses a live directional context. / 작업이 활성 방향 문맥을 사용하는지 확인한다.
     * @param write required direction, true for sealing / 필요한 방향. 암호화 시 true */
    private void requireDirection(boolean write) {
        if (closed || write != writing) {
            throw new IllegalStateException("DTLS record direction or lifetime does not match");
        }
    }

    /** Combines the fixed nonce salt with the explicit eight wire bytes. / 고정 nonce salt와 명시 전송 바이트 8개를 결합한다.
     * @param wire protected fragment with explicit nonce / 명시 nonce를 담은 보호 조각
     * @return 12-byte AES-GCM nonce / 12바이트 AES-GCM nonce */
    private byte[] nonce(byte[] wire) {
        byte[] nonce = new byte[Aead.NONCE_LENGTH];
        System.arraycopy(salt, 0, nonce, 0, SALT_LENGTH);
        System.arraycopy(wire, 0, nonce, SALT_LENGTH, EXPLICIT_LENGTH);
        return nonce;
    }

    /** Encodes the DTLS epoch and sequence plus content metadata for AEAD authentication. / AEAD 인증을 위해 DTLS 에포크·순번과 내용 메타데이터를 인코딩한다.
     * @param number combined epoch and sequence / 결합한 에포크와 순번
     * @param type TLS content type / TLS 내용 유형
     * @param length length before encryption / 암호화 전 길이
     * @return associated data bytes / 연관 데이터 바이트 */
    private static byte[] associatedData(long number, int type, int length) {
        return ByteBuffer.allocate(13).putLong(number).put((byte) type).putShort((short) DtlsRecord.VERSION_12).putShort((short) length).array();
    }

    /** Checks whether the sequence is duplicate or falls outside the receive window. / 순번이 중복되었거나 수신 창 바깥인지 확인한다.
     * @param sequence received sequence / 수신 순번
     * @return true for an old or already authenticated sequence / 오래됐거나 이미 인증한 순번이면 true */
    private boolean isReplay(long sequence) {
        if (sequence > received) {
            return false;
        }
        long distance = received - sequence;
        return distance >= WINDOW_SIZE || (bitmap & (1L << distance)) != 0;
    }

    /** Adds a successfully authenticated sequence to the receive window. / 인증이 성공한 순번을 수신 창에 추가한다.
     * @param sequence authenticated sequence / 인증된 순번 */
    private void markReceived(long sequence) {
        if (sequence > received) { // 새 최댓값을 기준으로 아직 창 안에 있는 순번을 옮긴다.
            long shift = sequence - received;
            bitmap = shift >= WINDOW_SIZE ? 1 : (bitmap << shift) | 1;
            received = sequence;
        } else {
            bitmap |= 1L << (received - sequence);
        }
    }
}
