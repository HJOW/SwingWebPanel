package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;

/** Key derivation over byte arrays using the standard JRE HMAC provider. / JRE 표준 HMAC 공급자로 바이트 배열을 키 파생하는 연산. */
final class CryptoDerivation {
    /** Uses only static operations. / 정적 연산만 사용한다. */
    private CryptoDerivation() {
    }

    /** Implements extract and expand from RFC 5869 §2. / RFC 5869 2절의 추출과 확장을 구현한다. */
    static byte[] hkdf(String hash, byte[] key, byte[] salt, byte[] info, int length) throws GeneralSecurityException {
        Mac extract = CryptoApi.hmac(hash, salt);
        if (length > 255 * extract.getMacLength()) {
            throw new GeneralSecurityException("HKDF output is longer than 255 hash blocks");
        }
        byte[] prk = extract.doFinal(key);
        byte[] block = new byte[0];
        try {
            Mac expand = CryptoApi.hmac(hash, prk);
            byte[] output = new byte[length];
            int start = 0;
            // 이전 블록, info, 블록 번호에 대한 HMAC을 계산하고 요청한 길이까지만 복사한다.
            for (int number = 1; start < length; number++) {
                expand.update(block);
                expand.update(info);
                expand.update((byte) number);
                Arrays.fill(block, (byte) 0);
                block = expand.doFinal();
                int copied = Math.min(block.length, length - start);
                System.arraycopy(block, 0, output, start, copied);
                start += copied;
            }
            return output;
        } finally {
            Arrays.fill(block, (byte) 0);
            Arrays.fill(prk, (byte) 0);
        }
    }

    /** Implements RFC 8018 §5.2 without converting arbitrary password bytes to characters. / 임의 암호 바이트를 문자로 바꾸지 않고 RFC 8018 5.2절을 구현한다. */
    static byte[] pbkdf2(String hash, byte[] password, byte[] salt, long iterations, int length, WebApis owner)
            throws GeneralSecurityException {
        Mac prf = CryptoApi.hmac(hash, password);
        byte[] output = new byte[length];
        byte[] u = new byte[prf.getMacLength()];
        byte[] block = new byte[u.length];
        long start = System.nanoTime();
        long allowance = TimeUnit.MILLISECONDS.toNanos(HostEnvironment.DEFAULT_TASK_TIME_LIMIT_MILLIS);
        int offset = 0;
        try {
            // 각 블록은 salt와 빅 엔디안 블록 번호의 HMAC으로 시작한다.
            for (int number = 1; offset < length; number++) {
                checkWork(owner, start, allowance);
                prf.update(salt);
                prf.update((byte) (number >>> 24));
                prf.update((byte) (number >>> 16));
                prf.update((byte) (number >>> 8));
                prf.update((byte) number);
                prf.doFinal(u, 0);
                System.arraycopy(u, 0, block, 0, u.length);
                // 새 U를 같은 버퍼에 채우고 T에 XOR한다. 긴 작업은 문서 수명과 실행 시간을 확인한다.
                for (long round = 1; round < iterations; round++) {
                    if ((round & 1023) == 0) {
                        checkWork(owner, start, allowance);
                    }
                    prf.update(u);
                    prf.doFinal(u, 0);
                    // 새 U의 모든 바이트를 현재 블록에 누적한다.
                    for (int i = 0; i < u.length; i++) {
                        block[i] ^= u[i];
                    }
                }
                int copied = Math.min(block.length, length - offset);
                System.arraycopy(block, 0, output, offset, copied);
                offset += copied;
            }
            return output;
        } finally {
            Arrays.fill(u, (byte) 0);
            Arrays.fill(block, (byte) 0);
        }
    }

    /** Cancels long derivations when the context is gone or the task has exhausted its time. / 문맥이 사라지거나 작업 시간이 소진되면 긴 키 파생을 중단한다. */
    private static void checkWork(WebApis owner, long start, long allowance) throws GeneralSecurityException {
        if (!owner.active() || System.nanoTime() - start >= allowance) {
            throw new GeneralSecurityException("Key derivation stopped");
        }
    }
}
