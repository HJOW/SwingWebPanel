package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.security.GeneralSecurityException;
import org.duckdns.hjow.swingwebpanel.crypto.Aes;
import org.duckdns.hjow.swingwebpanel.crypto.AesModes;

/** AES mode and captured parameters of a Web Crypto operation. / Web Crypto 연산의 AES 모드와 복사된 매개변수. */
final class CryptoAes {
    /** Registered AES algorithm. / 등록된 AES 알고리즘. */
    final String name;
    /** IV or counter snapshot, or null for AES-KW. / IV 또는 카운터 복사본. AES-KW이면 null. */
    private final byte[] iv;
    /** GCM additional authenticated data, or null for other modes. / GCM 추가 인증 데이터. 다른 모드는 null. */
    private final byte[] aad;
    /** Number of counter bits for CTR or tag bytes for GCM. / CTR의 카운터 비트 수 또는 GCM의 태그 바이트 수. */
    private final int width;

    /** Records parameters that are safe to use outside the script context. / 스크립트 문맥 밖에서 안전하게 쓸 수 있는 매개변수를 보관한다. */
    CryptoAes(String name, byte[] iv, byte[] aad, int width) {
        this.name = name;
        this.iv = iv;
        this.aad = aad;
        this.width = width;
    }

    /** Returns whether the given name identifies an AES mode. / 지정한 이름이 AES 모드의 식별자인지 반환한다. */
    static boolean supports(String name) {
        return "AES-CBC".equals(name) || "AES-CTR".equals(name) || "AES-GCM".equals(name) || "AES-KW".equals(name);
    }

    /** Returns whether the key length is one of the supported AES lengths. / 키 비트 길이가 AES의 세 길이 중 하나인지 반환한다. */
    static boolean validKeyLength(long bits) {
        return bits == 128 || bits == 192 || bits == 256;
    }

    /** Applies the AES mode and erases its expanded key after use. / AES 모드를 적용하고 사용한 확장 키를 지운다. */
    byte[] run(byte[] key, byte[] input, boolean encrypt) throws GeneralSecurityException {
        Aes cipher = new Aes(key);
        try {
            // 정규화된 알고리즘 식별자를 공용 블록 모드에 연결한다.
            if ("AES-CBC".equals(name)) {
                return AesModes.cbc(cipher, iv, input, encrypt);
            }
            if ("AES-CTR".equals(name)) {
                return AesModes.ctr(cipher, iv, width, input);
            }
            if ("AES-GCM".equals(name)) {
                return AesModes.gcm(cipher, iv, aad, width, input, encrypt);
            }
            return AesModes.keyWrap(cipher, input, encrypt);
        } finally {
            cipher.destroy();
        }
    }
}
