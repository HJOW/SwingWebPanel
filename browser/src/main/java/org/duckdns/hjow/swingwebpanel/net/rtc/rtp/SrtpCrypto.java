package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Holds directional AES-CM/HMAC-SHA1 session keys. / 방향별 AES-CM/HMAC-SHA1 세션 키를 보관한다. */
final class SrtpCrypto {
    /** AES-128 key length. / AES-128 키 길이. */
    private static final int KEY_BYTES = 16;
    /** SRTP session and master salt length. / SRTP 세션·마스터 솔트 길이. */
    private static final int SALT_BYTES = 14;
    /** Required authentication tag length in bytes. / 필요한 인증 태그의 바이트 길이. */
    static final int TAG_BYTES = 10;
    /** Session encryption key. / 세션 암호화 키. */
    private final byte[] encryption;
    /** Session authentication key. / 세션 인증 키. */
    private final byte[] authentication;
    /** Session IV salt. / 세션 IV 솔트. */
    private final byte[] salt;

    /** Derives a packet family's keys using a fixed zero derivation rate. / 고정된 파생률 0으로 패킷 계열의 키를 파생한다.
     * @param masterKey 16-byte directional master key / 16바이트 방향별 마스터 키
     * @param masterSalt 14-byte directional master salt / 14바이트 방향별 마스터 솔트
     * @param firstLabel encryption key's RFC 3711 label / 암호화 키의 RFC 3711 레이블
     * @throws IOException if a required JCE primitive is unavailable / 필요한 JCE 알고리즘을 사용할 수 없을 때 */
    SrtpCrypto(byte[] masterKey, byte[] masterSalt, int firstLabel) throws IOException {
        if (masterKey == null || masterKey.length != KEY_BYTES || masterSalt == null || masterSalt.length != SALT_BYTES) {
            throw new IllegalArgumentException("Invalid SRTP key or salt length");
        }
        encryption = derive(masterKey, masterSalt, firstLabel, KEY_BYTES);
        authentication = derive(masterKey, masterSalt, firstLabel + 1, 20);
        salt = derive(masterKey, masterSalt, firstLabel + 2, SALT_BYTES);
    }

    /** Computes a key using the RFC 3711 AES-CM pseudorandom function. / RFC 3711 AES-CM 의사 난수 함수로 키를 계산한다.
     * @param key master AES key / 마스터 AES 키
     * @param salt master salt / 마스터 솔트
     * @param label key purpose identifier / 키 용도 식별자
     * @param length output length in bytes / 출력 바이트 길이
     * @return derived bytes / 파생 바이트
     * @throws IOException if AES cannot run / AES를 실행할 수 없을 때 */
    static byte[] derive(byte[] key, byte[] salt, int label, int length) throws IOException {
        byte[] iv = Arrays.copyOf(salt, KEY_BYTES);
        iv[7] ^= (byte) label;
        return counterCipher(key, iv, new byte[length], 0, length);
    }

    /** Applies the stream cipher to a payload of one datagram. / 한 데이터그램의 페이로드에 스트림 암호를 적용한다.
     * @param ssrc synchronization source / 동기 출처
     * @param index packet index / 패킷 인덱스
     * @param packet packet bytes / 패킷 바이트
     * @param offset first protected byte / 첫 보호 바이트 위치
     * @param length number of protected bytes / 보호 바이트 개수
     * @throws IOException if encryption or decryption fails / 암호화 또는 복호화가 실패할 때 */
    void crypt(long ssrc, long index, byte[] packet, int offset, int length) throws IOException {
        byte[] iv = Arrays.copyOf(salt, KEY_BYTES);
        // 48비트 패킷 인덱스를 IV의 바이트 위치 8–13에 넣는다.
        for (int i = 0; i < 6; i++) {
            iv[13 - i] ^= (byte) (index >>> (8 * i));
        }
        // SSRC를 IV의 바이트 위치 4–7에 넣는다.
        for (int i = 0; i < 4; i++) {
            iv[7 - i] ^= (byte) (ssrc >>> (8 * i));
        }
        byte[] result = counterCipher(encryption, iv, packet, offset, length);
        System.arraycopy(result, 0, packet, offset, length);
    }

    /** Forms a truncated SHA-1 HMAC over the authenticated bytes and optional rollover counter. / 인증 바이트와 선택적 순번 넘김 횟수의 SHA-1 HMAC을 잘라 만든다.
     * @param packet packet bytes / 패킷 바이트
     * @param length authenticated byte count / 인증할 바이트 개수
     * @param rollover unsigned counter or negative if absent / 부호 없는 횟수 또는 생략 시 음수
     * @return ten-byte tag / 10바이트 태그
     * @throws IOException if the authentication primitive fails / 인증 알고리즘이 실패할 때 */
    byte[] tag(byte[] packet, int length, long rollover) throws IOException {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(authentication, "HmacSHA1"));
            mac.update(packet, 0, length);
            if (rollover >= 0) { // SRTP에만 4바이트 ROC를 추가로 인증한다.
                // ROC를 최상위 바이트부터 HMAC에 넣는다.
                for (int shift = 24; shift >= 0; shift -= 8) {
                    mac.update((byte) (rollover >>> shift));
                }
            }
            return Arrays.copyOf(mac.doFinal(), TAG_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IOException("SRTP authentication unavailable", e);
        }
    }

    /** Clears the session key arrays. / 세션 키 배열을 지운다. */
    void clear() {
        Arrays.fill(encryption, (byte) 0);
        Arrays.fill(authentication, (byte) 0);
        Arrays.fill(salt, (byte) 0);
    }

    /** Applies AES in counter mode to the specified range. / 해당 범위에 카운터 모드 AES를 적용한다.
     * @param key AES key / AES 키
     * @param iv initial counter / 초기 카운터
     * @param input input bytes / 입력 바이트
     * @param offset input offset / 입력 위치
     * @param length input length / 입력 길이
     * @return transformed bytes / 변환한 바이트
     * @throws IOException if the cipher fails / 암호 실행이 실패할 때 */
    private static byte[] counterCipher(byte[] key, byte[] iv, byte[] input, int offset, int length) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance("AES/CTR/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
            return cipher.doFinal(input, offset, length);
        } catch (GeneralSecurityException e) {
            throw new IOException("SRTP AES counter mode unavailable", e);
        }
    }
}
