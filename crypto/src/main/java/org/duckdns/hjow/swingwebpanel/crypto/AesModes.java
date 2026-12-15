package org.duckdns.hjow.swingwebpanel.crypto;

import java.security.GeneralSecurityException;
import java.util.Arrays;

/** Implements the AES modes used by Web Crypto. / Web Crypto가 사용하는 AES 모드를 구현한다. */
public final class AesModes {
    /** AES block size in octets. / 옥텟 단위 AES 블록 크기. */
    private static final int BLOCK = 16;

    /** The initial 64-bit value of RFC 3394, section 2.2.3.1. / RFC 3394 2.2.3.1절의 초기 64비트 값. */
    private static final long WRAP_IV = 0xa6a6a6a6a6a6a6a6L;

    /** Uses only static operations. / 정적 연산만 사용한다. */
    private AesModes() {
    }

    /** Applies CBC with PKCS#7 padding and validates padding on decryption. / PKCS#7 패딩을 사용하는 CBC를 적용하고 복호화할 때 패딩을 검사한다. */
    public static byte[] cbc(Aes cipher, byte[] iv, byte[] input, boolean encrypt) throws GeneralSecurityException {
        if (iv.length != BLOCK || !encrypt && (input.length == 0 || input.length % BLOCK != 0)) {
            throw new GeneralSecurityException("Invalid CBC lengths");
        }
        if (encrypt) {
            int pad = BLOCK - input.length % BLOCK;
            byte[] output = Arrays.copyOf(input, input.length + pad);
            Arrays.fill(output, input.length, output.length, (byte) pad);
            byte[] previous = iv;
            int previousOffset = 0;
            // IV 또는 직전 암호문과 평문 블록을 XOR한 뒤 암호화한다.
            for (int offset = 0; offset < output.length; offset += BLOCK) {
                xor(output, offset, previous, previousOffset, BLOCK);
                cipher.encryptBlocks(output, offset, output, offset, 1);
                previous = output;
                previousOffset = offset;
            }
            return output;
        }
        byte[] output = new byte[input.length];
        cipher.decryptBlocks(input, 0, output, 0, input.length / BLOCK);
        xor(output, 0, iv, 0, BLOCK);
        // 두 번째 블록부터 원래 암호문의 이전 블록과 XOR한다.
        for (int offset = BLOCK; offset < input.length; offset += BLOCK) {
            xor(output, offset, input, offset - BLOCK, BLOCK);
        }
        int pad = output[output.length - 1] & 255;
        int invalid = ((pad - 1) >> 31) | ((BLOCK - pad) >> 31);
        // 패딩 길이 또는 첫 불일치 위치와 무관하게 마지막 블록을 모두 검사한다.
        for (int i = 0; i < BLOCK; i++) {
            int check = ~((pad - 1 - i) >> 31);
            invalid |= (output[output.length - i - 1] ^ pad) & check;
        }
        if (invalid != 0) {
            Arrays.fill(output, (byte) 0);
            throw new GeneralSecurityException("Invalid CBC padding");
        }
        byte[] plaintext = Arrays.copyOf(output, output.length - pad);
        Arrays.fill(output, (byte) 0);
        return plaintext;
    }

    /** Combines the input with AES counter blocks, preserving the bits outside the counter. / 카운터 바깥의 비트를 보존하며 AES 카운터 블록과 입력을 결합한다. */
    public static byte[] ctr(Aes cipher, byte[] counter, int counterBits, byte[] input) throws GeneralSecurityException {
        long blocks = (input.length + 15L) / BLOCK;
        if (counter.length != BLOCK || counterBits < 1 || counterBits > 128
                || counterBits < 31 && blocks > (1L << counterBits)) {
            throw new GeneralSecurityException("Invalid CTR counter or message length");
        }
        byte[] output = new byte[input.length];
        counterStream(cipher, counter.clone(), counterBits, input, output, input.length);
        return output;
    }

    /** Performs authenticated encryption or opens a GCM message without releasing unauthenticated plaintext. / GCM 인증 암호화를 수행하거나 인증을 마친 뒤 복호 결과를 반환한다. */
    public static byte[] gcm(Aes cipher, byte[] iv, byte[] aad, int tagLength, byte[] input, boolean encrypt)
            throws GeneralSecurityException {
        if (iv.length == 0 || tagLength != 4 && tagLength != 8 && (tagLength < 12 || tagLength > BLOCK)
                || !encrypt && input.length < tagLength) {
            throw new GeneralSecurityException("Invalid GCM parameters");
        }
        byte[] h = new byte[BLOCK];
        cipher.encryptBlocks(h, 0, h, 0, 1);
        Ghash ghash = new Ghash(h);
        Arrays.fill(h, (byte) 0);
        try {
            byte[] initial;
            // 96비트 IV는 직접 사용하고 다른 길이에는 규격의 GHASH 길이 블록을 적용한다.
            if (iv.length == 12) {
                initial = Arrays.copyOf(iv, BLOCK);
                initial[BLOCK - 1] = 1;
            } else {
                ghash.update(iv, 0, iv.length);
                initial = ghash.finish(0, iv.length);
            }
            byte[] counter = initial.clone();
            increment(counter, 32);
            int length = encrypt ? input.length : input.length - tagLength;
            if (encrypt) {
                byte[] result = new byte[length + tagLength];
                counterStream(cipher, counter, 32, input, result, length);
                byte[] tag = tag(cipher, ghash, initial, aad, result, length);
                System.arraycopy(tag, 0, result, length, tagLength);
                return result;
            }
            byte[] tag = tag(cipher, ghash, initial, aad, input, length);
            // GCM은 성공한 태그에 대해서만 평문을 계산한다.
            if (!matches(tag, input, length, tagLength)) {
                throw new GeneralSecurityException("Authentication failed");
            }
            byte[] output = new byte[length];
            counterStream(cipher, counter, 32, input, output, length);
            return output;
        } finally {
            ghash.destroy();
        }
    }

    /** Produces the GCM authenticator from the associated data, ciphertext and initial counter. / 연관 데이터, 암호문과 초기 카운터로 GCM 인증 태그를 만든다. */
    private static byte[] tag(Aes cipher, Ghash ghash, byte[] initial, byte[] aad, byte[] ciphertext, int length) {
        ghash.update(aad, 0, aad.length);
        ghash.update(ciphertext, 0, length);
        byte[] tag = ghash.finish(aad.length, length);
        cipher.encryptBlocks(initial, 0, initial, 0, 1);
        xor(tag, 0, initial, 0, BLOCK);
        return tag;
    }

    /** Wraps or unwraps against the fixed integrity value of RFC 3394. / RFC 3394의 고정 검증값을 사용하여 키를 래핑하거나 해제한다. */
    public static byte[] keyWrap(Aes cipher, byte[] input, boolean wrap) throws GeneralSecurityException {
        if ((input.length & 7) != 0 || input.length < (wrap ? 16 : 24)) {
            throw new GeneralSecurityException("Invalid AES-KW length");
        }
        byte[] data;
        byte[] working = new byte[BLOCK];
        if (wrap) {
            data = new byte[input.length + 8];
            System.arraycopy(input, 0, data, 8, input.length);
            BlockBytes.write64(WRAP_IV, working, 0);
            int count = input.length / 8;
            // 여섯 패스에서 R[1]부터 R[n]까지 차례로 암호화한다.
            for (int pass = 0; pass < 6; pass++) {
                // A와 다음 R을 묶고 암호문 상위 64비트에 라운드 번호를 반영한다.
                for (int block = 1; block <= count; block++) {
                    System.arraycopy(data, 8 * block, working, 8, 8);
                    cipher.encryptBlocks(working, 0, working, 0, 1);
                    long t = (long) pass * count + block;
                    BlockBytes.write64(BlockBytes.read64(working, 0) ^ t, working, 0);
                    System.arraycopy(working, 8, data, 8 * block, 8);
                }
            }
            System.arraycopy(working, 0, data, 0, 8);
            Arrays.fill(working, (byte) 0);
            return data;
        }
        data = Arrays.copyOfRange(input, 8, input.length);
        System.arraycopy(input, 0, working, 0, 8);
        int count = data.length / 8;
        // 해제는 동일한 블록과 패스를 역순으로 계산한다.
        for (int pass = 5; pass >= 0; pass--) {
            // 상위 64비트에 라운드 번호를 복원한 뒤 독립 블록을 복호화한다.
            for (int block = count; block >= 1; block--) {
                long t = (long) pass * count + block;
                BlockBytes.write64(BlockBytes.read64(working, 0) ^ t, working, 0);
                System.arraycopy(data, 8 * (block - 1), working, 8, 8);
                cipher.decryptBlocks(working, 0, working, 0, 1);
                System.arraycopy(working, 8, data, 8 * (block - 1), 8);
            }
        }
        long integrity = BlockBytes.read64(working, 0) ^ WRAP_IV;
        Arrays.fill(working, (byte) 0);
        if (integrity != 0) {
            Arrays.fill(data, (byte) 0);
            throw new GeneralSecurityException("Wrapped key integrity check failed");
        }
        return data;
    }

    /** Encrypts counters four at a time and XORs their output with the message. / 카운터 네 개씩 암호화하여 결과를 메시지와 XOR한다. */
    private static void counterStream(Aes cipher, byte[] counter, int counterBits, byte[] input, byte[] output, int length) {
        byte[] stream = new byte[4 * BLOCK];
        // 마지막 조각을 제외하고 네 카운터 블록을 한 번에 처리한다.
        for (int offset = 0; offset < length; ) {
            int count = Math.min(stream.length, length - offset);
            int blocks = (count + BLOCK - 1) / BLOCK;
            // 각 카운터 블록을 채우고 다음 카운터를 확보한다.
            for (int block = 0; block < blocks; block++) {
                System.arraycopy(counter, 0, stream, BLOCK * block, BLOCK);
                increment(counter, counterBits);
            }
            cipher.encryptBlocks(stream, 0, stream, 0, blocks);
            System.arraycopy(input, offset, output, offset, count);
            xor(output, offset, stream, 0, count);
            offset += count;
        }
        Arrays.fill(stream, (byte) 0);
    }

    /** Increments only the configured low-order bits of a big-endian counter. / 빅 엔디언 카운터에서 지정한 하위 비트만 증가시킨다. */
    private static void increment(byte[] counter, int bits) {
        int first = BLOCK - (bits + 7) / 8;
        int carry = 1;
        // 첫 카운터 옥텟 전까지 캐리를 전달한다.
        for (int i = BLOCK - 1; i > first; i--) {
            int sum = (counter[i] & 255) + carry;
            counter[i] = (byte) sum;
            carry = sum >>> 8;
        }
        int mask = 255 >>> ((8 - (bits & 7)) & 7);
        int value = counter[first] & 255;
        counter[first] = (byte) ((value & ~mask) | ((value + carry) & mask));
    }

    /** XORs one byte range into another. / 한 바이트 범위를 다른 범위에 XOR한다. */
    private static void xor(byte[] target, int offset, byte[] source, int start, int count) {
        // 지정한 구간의 각 바이트를 순서대로 합친다.
        for (int i = 0; i < count; i++) {
            target[offset + i] ^= source[start + i];
        }
    }

    /** Compares a complete tag without returning at the first mismatch. / 첫 불일치에서 멈추지 않고 태그 전부를 대조한다. */
    private static boolean matches(byte[] tag, byte[] message, int offset, int length) {
        int difference = 0;
        // 요청된 태그 길이의 모든 바이트 차이를 합산한다.
        for (int i = 0; i < length; i++) {
            difference |= tag[i] ^ message[offset + i];
        }
        return difference == 0;
    }
}
