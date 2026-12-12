package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies NIST block and CBC examples, plus PDF payload validation. / NIST 블록·CBC 예제와 PDF 페이로드 검사를 검증한다. */
public final class PdfAesTest {

    /** Four plaintext blocks from NIST SP 800-38A F.2. / NIST SP 800-38A F.2의 평문 블록 네 개. */
    private static final String CBC_PLAIN = "6bc1bee22e409f96e93d7e117393172aae2d8a571e03ac9c9eb76fac45af8e51"
            + "30c81c46a35ce411e5fbc1191a0a52eff69f2445df4f9b17ad2b417be66c3710";
    /** CBC initialization vector used by the NIST examples. / NIST 예제에 사용하는 CBC 초기화 벡터. */
    private static final String CBC_IV = "000102030405060708090a0b0c0d0e0f";

    /** Creates the AES test suite. / AES 시험 모음을 만든다. */
    public PdfAesTest() {
    }

    /** Checks a complete FIPS 197 block in each direction for 128- and 256-bit keys. / 128비트·256비트 키의 FIPS 197 블록을 양방향으로 대조한다.
     * @throws Exception on failure / 실패 시
     */
    public void testNistBlockExamples() throws Exception {
        block(CBC_IV, "69c4e0d86a7b0430d8cdb78070b4c55a");
        block("000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f", "8ea2b7ca516745bfeafc49904b496089");
    }

    /** Checks the NIST SP 800-38A CBC encryption and decryption examples on four blocks. / NIST SP 800-38A의 블록 네 개 CBC 암·복호 예제를 검사한다.
     * @throws Exception on failure / 실패 시
     */
    public void testNistCbcExamples() throws Exception {
        cbc("2b7e151628aed2a6abf7158809cf4f3c", "7649abac8119b246cee98e9b12e9197d5086cb9b507219ee95db113a917678b2"
                + "73bed6b8e3c1743b7116e69e222295163ff1caa1681fac09120eca307586e1a7");
        cbc("603deb1015ca71be2b73aef0857d77811f352c073b6108d72d9810a30914dff4",
                "f58c4c04d6e5f1ba779eabfb5f7bfbd69cfc4e967edb808d679f777bc6702c7d"
                + "39f23369a9d9bacfa530e26304231461b2eb05e2c39be9fcda6c19078c6a9d1b");
    }

    /** Independently checks PDF's prepended IV, partial and full padding blocks and malformed padding. / PDF 앞부분의 IV, 일부·전체 패딩 블록, 잘못된 패딩을 독립적으로 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testPdfIvAndPadding() throws Exception {
        byte[] key = hex("2b7e151628aed2a6abf7158809cf4f3c");
        byte[] iv = hex(CBC_IV);
        PdfAes aes = new PdfAes(key);
        try {
            byte[] text = "PDF AES content".getBytes("US-ASCII");
            Check.isTrue(Arrays.equals(text, aes.decryptPdf(payload(key, iv, text, true))), "partial padding block");
            Check.equal(0, aes.decryptPdf(payload(key, iv, new byte[0], true)).length, "empty plaintext with full padding block");
            byte[] invalid = new byte[16];
            invalid[15] = 2;
            reject(aes, payload(key, iv, invalid, false), "padding");
            reject(aes, new byte[17], "size");
        } finally {
            aes.destroy();
        }
    }

    /** Compares both block directions against an independent known answer. / 독립적인 기대값과 블록 암·복호를 비교한다.
     * @param key encoded AES key / 인코딩된 AES 키
     * @param expected expected ciphertext / 기대 암호문
     * @throws IOException on cancellation / 중단되었을 때
     */
    private static void block(String key, String expected) throws IOException {
        PdfAes aes = new PdfAes(hex(key));
        try {
            byte[] plain = hex("00112233445566778899aabbccddeeff");
            byte[] encrypted = hex(expected);
            Check.isTrue(Arrays.equals(encrypted, aes.block(plain, true)), "AES forward block");
            Check.isTrue(Arrays.equals(plain, aes.block(encrypted, false)), "AES inverse block");
        } finally {
            aes.destroy();
        }
    }

    /** Compares both CBC directions and uses a nonzero source offset. / CBC 양방향을 비교하고 0이 아닌 원본 시작 오프셋을 사용한다.
     * @param key encoded AES key / 인코딩된 AES 키
     * @param expected expected ciphertext / 기대 암호문
     * @throws IOException on cancellation / 중단되었을 때
     */
    private static void cbc(String key, String expected) throws IOException {
        PdfAes aes = new PdfAes(hex(key));
        try {
            byte[] plain = hex(CBC_PLAIN);
            byte[] iv = hex(CBC_IV);
            byte[] encoded = hex(expected);
            byte[] offsetSource = new byte[plain.length + 3];
            System.arraycopy(plain, 0, offsetSource, 3, plain.length);
            Check.isTrue(Arrays.equals(encoded, aes.cbc(offsetSource, 3, plain.length, iv, true)), "CBC encryption");
            Check.isTrue(Arrays.equals(plain, aes.cbc(encoded, 0, encoded.length, iv, false)), "CBC decryption");
        } finally {
            aes.destroy();
        }
    }

    /** Uses the JRE's independent JCE AES-128 to build a PDF payload. / JRE의 독립적인 JCE AES-128로 PDF 페이로드를 만든다.
     * @param key AES-128 key / AES-128 키
     * @param iv initialization vector / 초기화 벡터
     * @param plain input block or input text / 입력 블록 또는 텍스트
     * @param padded whether JCE adds and encrypts padding / JCE가 패딩을 추가해 암호화할지 여부
     * @return IV followed by ciphertext / IV 뒤에 이어진 암호문
     * @throws Exception if the provider cannot encrypt the value / 제공자가 값을 암호화하지 못했을 때
     */
    private static byte[] payload(byte[] key, byte[] iv, byte[] plain, boolean padded) throws Exception {
        Cipher cipher = Cipher.getInstance(padded ? "AES/CBC/PKCS5Padding" : "AES/CBC/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
        byte[] encrypted = cipher.doFinal(plain);
        byte[] result = Arrays.copyOf(iv, iv.length + encrypted.length);
        System.arraycopy(encrypted, 0, result, iv.length, encrypted.length);
        return result;
    }

    /** Asserts a malformed payload fails with the expected diagnostic. / 잘못된 페이로드가 지정한 진단으로 실패하는지 확인한다.
     * @param aes initialized AES engine / 키를 확장한 AES 엔진
     * @param value malformed encrypted payload / 잘못된 암호화 페이로드
     * @param diagnostic expected diagnostic fragment / 예상 진단 일부
     * @throws IOException if the test encounters another read failure / 시험에서 다른 읽기 오류가 발생했을 때
     */
    private static void reject(PdfAes aes, byte[] value, String diagnostic) throws IOException {
        try {
            aes.decryptPdf(value);
            Check.fail("Malformed PDF AES payload accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "malformed AES payload category");
            Check.contains(e.getMessage(), diagnostic, "AES diagnostic");
        }
    }

    /** Reads hexadecimal fixture bytes. / 16진 시험 바이트를 읽는다.
     * @param value hex spelling / 16진 표기
     * @return fixture bytes / 시험 바이트
     */
    private static byte[] hex(String value) {
        return PdfRc4SecurityTest.hex(value);
    }
}
