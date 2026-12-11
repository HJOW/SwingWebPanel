package org.duckdns.hjow.swingwebpanel.tls13.x509;

import java.util.Arrays;
import java.util.Collections;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.DerWriter;
import org.duckdns.hjow.swingwebpanel.tls13.Hex;
import org.duckdns.hjow.swingwebpanel.tls13.Vectors;

/**
 * Exercises RFC 9881 parsing and path validation with certificates produced by OpenSSL.
 * <p>
 * OpenSSL에서 만든 인증서로 RFC 9881 해독과 인증서 경로 검증을 확인한다.
 */
public class MlDsaCertificateTest {

    /** The pure ML-DSA-87 public key and signature OID. / 순수 ML-DSA-87 공개 키와 서명의 OID다. */
    private static final String OID_87 = "2.16.840.1.101.3.4.3.19";

    /**
     * Creates the suite for the test runner.
     * <p>
     * 실행기에 넘길 시험 스위트를 만든다.
     */
    public MlDsaCertificateTest() {
    }

    /**
     * Validates all three leaf and issuer parameter sets, with different sets mixed in each path.
     * <p>
     * 세 가지 말단 및 발급자 매개변수 집합을 검증한다. 각 경로에는 서로 다른 집합이 들어 있다.
     *
     * @throws Exception if a certificate is unexpectedly rejected / 인증서가 예상과 다르게 거부되면
     */
    public void testMixedCertificateChains() throws Exception {
        Vectors vectors = Vectors.load("/mldsa-pkix.txt");
        Check.equal(3, vectors.all("leaf").size(), "mixed chains");
        // 각각 다른 매개변수로 발급한 말단 인증서와 루트를 검증한다.
        for (String[] vector : vectors.all("leaf")) {
            byte[] leaf = Hex.decode(vector[3]);
            byte[] issuer = Hex.decode(vectors.value("root", vector[2]));
            X509Cert cert = X509Cert.parse(leaf);
            X509Cert root = X509Cert.parse(issuer);
            long now = Math.max(cert.notBefore(), root.notBefore()) + 1000L;
            Check.equal("ML-DSA-" + vector[1], cert.key().algorithmName(), "leaf key parameter set");
            Check.equal("ML-DSA-" + vector[2], cert.signatureAlgorithm().name(), "issuer signature parameter set");
            TrustStore store = TrustStore.ofCertificates(Collections.singletonList(issuer));
            Check.equal(1, PathValidator.validate(Collections.singletonList(leaf), store, "localhost", now).size(), "trusted DNS");
            Check.equal(1, PathValidator.validate(Collections.singletonList(leaf), store, "127.0.0.1", now).size(), "trusted IP");
            reject(leaf, store, "wrong.example.test", now, X509Exception.Reason.NAME_MISMATCH);

            byte[] wrongRoot = Hex.decode(vectors.value("root", vector[1]));
            reject(leaf, TrustStore.ofCertificates(Collections.singletonList(wrongRoot)), "localhost", now,
                    X509Exception.Reason.BAD_SIGNATURE);
            byte[] changed = leaf.clone();
            changed[changed.length - 1] ^= 1;
            reject(changed, store, "localhost", now, X509Exception.Reason.BAD_SIGNATURE);
        }
    }

    /**
     * Checks the absent-parameters rule and the corrected ML-DSA-87 public key length.
     * <p>
     * 매개변수 생략 규칙과 정오표를 반영한 ML-DSA-87 공개 키 길이를 확인한다.
     *
     * @throws Exception if a supported encoding fails or a malformed one succeeds / 올바른 부호화를 거부하거나 잘못된 부호화를 허용하면
     */
    public void testAlgorithmIdentifiersAndLengths() throws Exception {
        byte[] correct = DerWriter.seq(DerWriter.oid(OID_87));
        byte[] hasNull = DerWriter.seq(DerWriter.oid(OID_87), DerWriter.nul());
        Check.equal("ML-DSA-87", publicKey(correct, 2592).algorithmName(), "correct ML-DSA-87 length");
        Check.isFalse(publicKey(DerWriter.seq(DerWriter.oid("2.16.840.1.101.3.4.3.20")), 2592).isMlDsa(), "different OID");
        expectMalformedPublicKey(correct, 2602);
        expectMalformedPublicKey(hasNull, 2592);
        try {
            SignatureAlgorithm.parse(Der.readExactly(hasNull, 0, hasNull.length));
            Check.fail("ML-DSA signature AlgorithmIdentifier with NULL was accepted");
        } catch (X509Exception e) {
            Check.equal(X509Exception.Reason.MALFORMED, e.reason(), "signature parameters were rejected");
        }
        X509Cert leaf = X509Cert.parse(Hex.decode(Vectors.load("/mldsa-pkix.txt").value("leaf", "65")));
        X509Cert issuer = X509Cert.parse(Hex.decode(Vectors.load("/mldsa-pkix.txt").value("root", "87")));
        byte[] truncated = Arrays.copyOf(leaf.signature(), leaf.signature().length - 1);
        Check.isFalse(leaf.signatureAlgorithm().verify(issuer.key(), leaf.tbs(), truncated), "signature length");
        byte[] invalidUsage = Hex.decode(Vectors.load("/mldsa-pkix.txt").value("invalid-key-usage"));
        reject(invalidUsage, TrustStore.ofCertificates(Collections.singletonList(
                Hex.decode(Vectors.load("/mldsa-pkix.txt").value("root", "65")))), "localhost", leaf.notBefore() + 60000L,
                X509Exception.Reason.KEY_USAGE);
    }

    /**
     * Builds a test SubjectPublicKeyInfo with the supplied algorithm and byte length.
     * <p>
     * 지정한 알고리즘과 바이트 길이로 시험용 SubjectPublicKeyInfo를 만든다.
     *
     * @param algorithm the encoded AlgorithmIdentifier / 부호화한 AlgorithmIdentifier
     * @param size the raw key length / 원시 키 길이
     * @return the parsed public key / 해석한 공개 키
     * @throws X509Exception if the encoding is malformed / 부호화가 잘못되었으면
     */
    private static SubjectKey publicKey(byte[] algorithm, int size) throws X509Exception {
        byte[] der = DerWriter.seq(algorithm, DerWriter.bits(new byte[size]));
        return new SubjectKey(Der.readExactly(der, 0, der.length));
    }

    /**
     * Expects public key decoding to reject a malformed identifier or key length.
     * <p>
     * 잘못된 식별자나 키 길이 때문에 공개 키 해석이 실패하는지 확인한다.
     *
     * @param algorithm the encoded AlgorithmIdentifier / 부호화한 AlgorithmIdentifier
     * @param size the raw key length / 원시 키 길이
     */
    private static void expectMalformedPublicKey(byte[] algorithm, int size) {
        try {
            publicKey(algorithm, size);
            Check.fail("malformed ML-DSA public key was accepted");
        } catch (X509Exception e) {
            Check.equal(X509Exception.Reason.MALFORMED, e.reason(), "bad public key encoding");
        }
    }

    /**
     * Expects a certificate validation failure with the indicated reason.
     * <p>
     * 지정한 이유로 인증서 검증이 실패하는지 확인한다.
     *
     * @param leaf the encoded server certificate / 부호화한 서버 인증서
     * @param store the trust store / 신뢰 저장소
     * @param host the requested host / 요청한 호스트
     * @param now the validation time / 검증 시각
     * @param reason the expected failure reason / 기대하는 실패 이유
     */
    private static void reject(byte[] leaf, TrustStore store, String host, long now, X509Exception.Reason reason) {
        try {
            PathValidator.validate(Collections.singletonList(leaf), store, host, now);
            Check.fail("invalid path was accepted for " + host + " (" + reason + ")");
        } catch (X509Exception e) {
            Check.equal(reason, e.reason(), "rejection of " + host);
        }
    }
}
