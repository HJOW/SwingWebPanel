package org.duckdns.hjow.swingwebpanel.tls13.crypto;

import java.security.SecureRandom;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.Hex;
import org.duckdns.hjow.swingwebpanel.tls13.Vectors;

/**
 * Checks ML-KEM against NIST ACVP FIPS 203 key generation and decapsulation vectors.
 * <p>
 * NIST ACVP FIPS 203 키 생성과 역캡슐화 벡터로 ML-KEM을 확인한다.
 */
public class MlKemTest {

    /**
     * Creates the suite for the test runner.
     * <p>
     * 시험 실행기에 넘길 스위트를 만든다.
     */
    public MlKemTest() {
    }

    /**
     * Checks the generated keys in both parameter sets, including the serialized private material.
     * <p>
     * 두 매개변수 집합에서 생성한 키를 확인한다. 직렬화한 개인 키 자료도 비교한다.
     */
    public void testKeyGeneration() {
        List<String[]> vectors = Vectors.load("/mlkem-acvp.txt").all("keygen");
        Check.equal(8, vectors.size(), "key generation vectors");
        // 각 시험 씨앗으로 만든 공개 키와 개인 키의 다이제스트를 대조한다.
        for (String[] v : vectors) {
            MlKem kem = algorithm(v[1]);
            byte[] key = kem.keyGen(Hex.decode(v[3]), Hex.decode(v[4]));
            Check.equal(v[5], Hex.encode(HashAlg.SHA256.digest(kem.publicKey(key))), "encapsulation key " + v[2]);
            Check.equal(v[6], Hex.encode(HashAlg.SHA256.digest(key)), "decapsulation key " + v[2]);
        }
    }

    /**
     * Checks eight full shared secrets. Four independent cases exercise implicit rejection.
     * <p>
     * 공유 비밀 여덟 개의 전체 바이트를 확인한다. 그중 네 사례는 암묵적 거부다.
     */
    public void testDecapsulation() {
        List<String[]> vectors = Vectors.load("/mlkem-acvp.txt").all("decap");
        Check.equal(8, vectors.size(), "decapsulation vectors");
        // 유효한 암호문과 암묵적 거부가 필요한 암호문의 결과를 모두 비교한다.
        for (String[] v : vectors) {
            byte[] secret = algorithm(v[1]).decapsulate(Hex.decode(v[3]), Hex.decode(v[4]));
            Check.equal(v[5], Hex.encode(secret), "shared secret " + v[2]);
        }
    }

    /**
     * Checks error handling for bad lengths, damaged private material and released keys.
     * <p>
     * 길이가 틀린 입력, 손상된 개인 자료와 해제한 키의 오류 처리를 확인한다.
     */
    public void testValidationAndLifecycle() {
        MlKem kem = MlKem.ML_KEM_768;
        MlKem.KeyPair pair = kem.generate(new SecureRandom());
        try {
            Check.equal(1184, pair.encapsulationKey().length, "ML-KEM-768 public length");
            try {
                pair.decapsulate(new byte[kem.ciphertextSize() - 1]);
                Check.fail("an incorrectly sized ciphertext should be rejected");
            } catch (IllegalArgumentException expected) {
                Check.isTrue(expected.getMessage().contains("length"), "the length is rejected");
            }
        } finally {
            pair.destroy();
        }
        try {
            pair.encapsulationKey();
            Check.fail("a destroyed key should be unusable");
        } catch (IllegalStateException expected) {
            Check.isTrue(expected.getMessage().contains("destroyed"), "the released key is rejected");
        }
        byte[] damaged = kem.keyGen(new byte[32], new byte[32]);
        damaged[damaged.length - 33] ^= 1;
        try {
            kem.decapsulate(damaged, new byte[kem.ciphertextSize()]);
            Check.fail("a private key with an incorrect encapsulation key hash should be rejected");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("hash"), "the embedded hash is rejected");
        }
    }

    /**
     * Resolves the named ACVP parameter set.
     * <p>
     * ACVP 자료에서 지정한 매개변수 집합을 찾는다.
     *
     * @param name the lowercase ACVP name / 소문자 ACVP 이름
     * @return the matching parameters / 해당 매개변수
     */
    private static MlKem algorithm(String name) {
        if ("ml-kem-768".equals(name)) {
            return MlKem.ML_KEM_768;
        }
        if ("ml-kem-1024".equals(name)) {
            return MlKem.ML_KEM_1024;
        }
        throw new IllegalArgumentException("unknown ACVP parameter set " + name);
    }
}
