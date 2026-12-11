package org.duckdns.hjow.swingwebpanel.tls13.crypto;

import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.Hex;
import org.duckdns.hjow.swingwebpanel.tls13.Vectors;

/**
 * Tests FIPS 204 pure ML-DSA with NIST ACVP cases and malformed encodings.
 * <p>
 * NIST ACVP 사례와 잘못된 부호화로 FIPS 204 순수 ML-DSA를 검증한다.
 */
public class MlDsaTest {

    /**
     * Creates the suite for the test runner.
     * <p>
     * 실행기에 넘길 시험 스위트를 만든다.
     */
    public MlDsaTest() {
    }

    /**
     * Checks ACVP validation cases for all three sets, including a 255-byte context.
     * <p>
     * 255바이트 컨텍스트를 포함해 세 집합의 ACVP 검증 사례를 확인한다.
     */
    public void testAcvpSignatures() {
        List<String[]> vectors = Vectors.load("/mldsa-acvp.txt").all();
        Check.equal(12, vectors.size(), "ACVP signature cases");
        // NIST가 독립적으로 만든 유효·무효 서명 각각의 결과를 확인한다.
        for (String[] v : vectors) {
            MlDsa algorithm = algorithm(v[0]);
            byte[] key = bytes(v[3]);
            byte[] context = bytes(v[4]);
            byte[] message = bytes(v[5]);
            byte[] signature = bytes(v[6]);
            Check.equal(algorithm.publicKeySize(), key.length, v[0] + " key length");
            Check.equal(algorithm.signatureSize(), signature.length, v[0] + " signature length");
            Check.equal(Boolean.valueOf(v[2]), Boolean.valueOf(algorithm.verify(key, message, context, signature)), v[0] + " tc " + v[1]);
        }
    }

    /**
     * Checks that verification rejects a changed message, context, key length or signature encoding.
     * <p>
     * 바꾼 메시지, 컨텍스트, 키 길이 또는 서명 부호화를 거부하는지 확인한다.
     */
    public void testChangedInputs() {
        String[] vector = Vectors.load("/mldsa-acvp.txt").all("ML-DSA-44", "3").get(0);
        MlDsa algorithm = MlDsa.ML_DSA_44;
        byte[] key = bytes(vector[3]);
        byte[] context = bytes(vector[4]);
        byte[] message = bytes(vector[5]);
        byte[] signature = bytes(vector[6]);

        message[0] ^= 1;
        Check.isFalse(algorithm.verify(key, message, context, signature), "changed message");
        message[0] ^= 1;
        context[0] ^= 1;
        Check.isFalse(algorithm.verify(key, message, context, signature), "changed context");
        context[0] ^= 1;
        Check.isFalse(algorithm.verify(key, message, signature), "omitting the required context");
        Check.isFalse(algorithm.verify(key, message, new byte[256], signature), "context too long");
        Check.isFalse(algorithm.verify(new byte[key.length - 1], message, context, signature), "truncated key");
        Check.isFalse(algorithm.verify(key, message, context, new byte[signature.length + 1]), "extra signature byte");

        byte[] wrong = signature.clone();
        wrong[wrong.length - 1] = 81;
        Check.isFalse(algorithm.verify(key, message, context, wrong), "hint count exceeds omega");
        wrong = signature.clone();
        int hintOffset = wrong.length - 84;
        wrong[hintOffset] = 3;
        wrong[hintOffset + 1] = 3;
        wrong[hintOffset + 80] = 2;
        Check.isFalse(algorithm.verify(key, message, context, wrong), "duplicate hint index");
        wrong = signature.clone();
        wrong[32] = 0;
        wrong[33] = 0;
        wrong[34] &= (byte) 0xfc;
        Check.isFalse(algorithm.verify(key, message, context, wrong), "response coefficient exceeds norm bound");
    }

    /**
     * Resolves the NIST parameter set name.
     * <p>
     * NIST 자료에 적힌 매개변수 집합 이름을 해석한다.
     *
     * @param name the vector parameter set / 자료의 매개변수 집합
     * @return the corresponding ML-DSA verifier / 해당 ML-DSA 검증기
     */
    private static MlDsa algorithm(String name) {
        if ("ML-DSA-44".equals(name)) {
            return MlDsa.ML_DSA_44;
        }
        if ("ML-DSA-65".equals(name)) {
            return MlDsa.ML_DSA_65;
        }
        if ("ML-DSA-87".equals(name)) {
            return MlDsa.ML_DSA_87;
        }
        throw new IllegalArgumentException("unknown ML-DSA parameter set " + name);
    }

    /**
     * Decodes a vector field that is hexadecimal or a dash for an empty array.
     * <p>
     * 16진수 자료 또는 빈 배열을 나타내는 대시를 읽는다.
     *
     * @param field the whitespace-delimited field / 공백으로 나눈 필드
     * @return the field bytes / 필드의 바이트
     */
    private static byte[] bytes(String field) {
        return "-".equals(field) ? new byte[0] : Hex.decode(field);
    }
}
