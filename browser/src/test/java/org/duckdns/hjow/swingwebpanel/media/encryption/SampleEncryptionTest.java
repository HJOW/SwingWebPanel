package org.duckdns.hjow.swingwebpanel.media.encryption;

import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks CENC and CBCS byte ranges with independently generated ciphertext. / 독립적으로 만든 암호문으로 CENC와 CBCS 바이트 범위를 검사한다. */
public class SampleEncryptionTest {
    /** AES-128 key from NIST SP 800-38A. / NIST SP 800-38A의 AES-128 키. */
    private static final byte[] KEY = hex("2b7e151628aed2a6abf7158809cf4f3c");
    /** Sample key identifier. / 표본 키 식별자. */
    private static final byte[] ID = hex("00112233445566778899aabbccddeeff");

    /** Creates the test suite. / 시험 스위트를 만든다. */
    public SampleEncryptionTest() {
    }

    /** Checks the 128-bit IV and a complete CTR sample against the NIST vector. / 128비트 IV와 CTR 표본 전체를 NIST 벡터와 대조한다. */
    public void testWholeCtrSample() throws Exception {
        byte[] iv = hex("f0f1f2f3f4f5f6f7f8f9fafbfcfdfeff");
        byte[] input = hex("874d6191b620e3261bef6864990db6ce9806f66b7970fdff8617187bb9fffdff");
        SampleEncryption metadata = new SampleEncryption("cenc", ID, iv, 0, 0, new int[0], input.length);
        byte[] plaintext = hex("6bc1bee22e409f96e93d7e117393172aae2d8a571e03ac9c9eb76fac45af8e51");
        equal(plaintext, metadata.decrypt(input, KEY), "NIST CTR vector");
        equal(ID, metadata.keyId(), "key lookup");
        metadata.keyId()[0] = 42;
        iv[0] = 42;
        equal(plaintext, metadata.decrypt(input, KEY), "owned IV");
        equal(ID, metadata.keyId(), "owned identifier");
    }

    /** Checks CTR position across clear gaps, partial spans and a 64-bit counter wrap. / 평문 간격, 부분 영역, 64비트 카운터 순환 시 CTR 위치를 확인한다. */
    public void testCtrSubsamplesAndWrap() throws Exception {
        Cipher independent = independent();
        byte[] first = hex("1122334455667788ffffffffffffffff");
        byte[] wrapped = hex("11223344556677880000000000000000");
        byte[] clear = sequence(40);
        byte[] input = clear.clone();
        byte[] stream = new byte[32];
        System.arraycopy(independent.doFinal(first), 0, stream, 0, 16);
        System.arraycopy(independent.doFinal(wrapped), 0, stream, 16, 16);
        xor(input, 3, stream, 0, 7);
        xor(input, 15, stream, 7, 25);
        SampleEncryption metadata = new SampleEncryption("cenc", ID, first, 0, 0, new int[] {3, 7, 5, 25}, 40);
        equal(clear, metadata.decrypt(input, KEY), "continuous counter across subsamples and private counter wrap");
        byte[] shortIv = Arrays.copyOf(wrapped, 8);
        byte[] shortInput = new byte[16];
        SampleEncryption shortIvMetadata = new SampleEncryption("cenc", ID, shortIv, 0, 0, new int[0], 16);
        equal(independent.doFinal(wrapped), shortIvMetadata.decrypt(shortInput, KEY), "64-bit IV zero padding");
    }

    /** Checks CBC restart, encryption pattern and remaining bytes in two protected spans. / 보호 영역 두 곳의 CBC 재시작, 암호화 패턴과 남는 바이트를 확인한다. */
    public void testCbcPattern() throws Exception {
        byte[] iv = hex("a0a1a2a3a4a5a6a7");
        byte[] clear = sequence(135);
        byte[] input = clear.clone();
        byte[] padded = Arrays.copyOf(iv, 16);
        Cipher reference = independent();
        byte[] first = encryptBlock(reference, input, 2, padded);
        encryptBlock(reference, input, 34, first);
        byte[] next = encryptBlock(reference, input, 67, padded);
        encryptBlock(reference, input, 99, next);
        byte[] original = input.clone();
        SampleEncryption metadata = new SampleEncryption("cbcs", ID, iv, 1, 1, new int[] {2, 62, 3, 68}, 135);
        equal(clear, metadata.decrypt(input, KEY), "CBCS independent subsamples and skipped blocks");
        equal(original, input, "ciphertext remains reusable");
    }

    /** Checks whole-block CBC without PKCS padding and preserves the partial tail. / PKCS 패딩 없는 CBC 전체 블록과 남은 부분을 확인한다. */
    public void testWholeCbcSample() throws Exception {
        byte[] iv = hex("000102030405060708090a0b0c0d0e0f");
        byte[] input = hex("7649abac8119b246cee98e9b12e9197d5086cb9b507219ee95db113a917678b2abcd");
        byte[] clear = hex("6bc1bee22e409f96e93d7e117393172aae2d8a571e03ac9c9eb76fac45af8e51abcd");
        equal(clear, new SampleEncryption("cbcs", ID, iv, 0, 0, new int[0], 34).decrypt(input, KEY),
                "NIST CBC vector with clear tail");
    }

    /** Distinguishes a retryable missing key from inconsistent sizes and auxiliary byte counts. / 이후 재시도할 키 누락과 크기·보조 바이트 수 오류를 구분한다. */
    public void testRejectedMetadataAndMissingKey() throws Exception {
        SampleEncryption metadata = new SampleEncryption("cbcs", ID, ID, 0, 0, new int[0], 18);
        try {
            metadata.decrypt(new byte[18], null);
            throw new AssertionError("Missing media key accepted");
        } catch (MediaException failure) {
            Check.equal(MediaException.Kind.KEY_REQUIRED, failure.getKind(), "retryable missing key");
        }
        try {
            metadata.decrypt(new byte[17], KEY);
            throw new AssertionError("Truncated sample accepted");
        } catch (MediaException failure) {
            Check.equal(MediaException.Kind.CORRUPT, failure.getKind(), "sample length");
        }
        int[][] rejected = {{1, Integer.MAX_VALUE}, {1, 5}, {0, 0, 18, 0}, {18}, {-1, 19}};
        // 크기를 넘거나 일부만 설명하는 보호 구간과 잘못된 쌍을 거부한다.
        for (int[] extent : rejected) {
            try {
                new SampleEncryption("cenc", ID, ID, 0, 0, extent, 18);
                throw new AssertionError("Invalid byte ranges accepted");
            } catch (MediaException failure) {
                Check.equal(MediaException.Kind.CORRUPT, failure.getKind(), "invalid subsample");
            }
        }
    }

    /** Opens a JRE encryption oracle for test fixture generation. / 시험 표본을 생성할 JRE 암호기를 연다. */
    private static Cipher independent() throws Exception {
        Cipher result = Cipher.getInstance("AES/ECB/NoPadding");
        result.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(KEY, "AES"));
        return result;
    }

    /** Encrypts a single CBC test block using the JRE provider. / JRE 구현으로 CBC 시험 블록 하나를 암호화한다. */
    private static byte[] encryptBlock(Cipher cipher, byte[] data, int offset, byte[] previous) throws Exception {
        byte[] block = Arrays.copyOfRange(data, offset, offset + 16);
        xor(block, 0, previous, 0, 16);
        byte[] encrypted = cipher.doFinal(block);
        System.arraycopy(encrypted, 0, data, offset, 16);
        return encrypted;
    }

    /** Combines byte slices for reference ciphertext. / 참조 암호문에 사용할 바이트 구간을 합친다. */
    private static void xor(byte[] target, int offset, byte[] mask, int start, int length) {
        // 지정된 길이의 각 바이트에 마스크를 적용한다.
        for (int i = 0; i < length; i++) {
            target[offset + i] ^= mask[start + i];
        }
    }

    /** Makes deterministic plaintext containing distinct bytes. / 서로 다른 바이트를 담은 결정적 평문을 만든다. */
    private static byte[] sequence(int length) {
        byte[] data = new byte[length];
        // 모든 위치의 바이트를 그 위치 번호로 채운다.
        for (int i = 0; i < length; i++) {
            data[i] = (byte) i;
        }
        return data;
    }

    /** Converts a reference vector to bytes. / 참조 벡터를 바이트로 변환한다. */
    private static byte[] hex(String value) {
        byte[] data = new byte[value.length() / 2];
        // 16진수 두 자리씩 한 바이트로 읽는다.
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        }
        return data;
    }

    /** Checks byte-for-byte equality. / 바이트 단위 일치를 확인한다. */
    private static void equal(byte[] expected, byte[] actual, String description) {
        Check.isTrue(Arrays.equals(expected, actual), description);
    }
}
