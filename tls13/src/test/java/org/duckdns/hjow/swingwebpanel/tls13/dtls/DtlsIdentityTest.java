package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.security.SecureRandom;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.EcCurve;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.HashAlg;
import org.duckdns.hjow.swingwebpanel.tls13.x509.SignatureAlgorithm;
import org.duckdns.hjow.swingwebpanel.tls13.x509.X509Cert;
import org.duckdns.hjow.swingwebpanel.tls13.x509.X509Exception;

/** Tests fresh WebRTC identities, certificate parsing and SDP pinning. / 새 WebRTC 식별자, 인증서 파싱과 SDP 고정을 시험한다. */
public final class DtlsIdentityTest {
    /** Whole UTC second chosen for deterministic validity tests. / 일관된 유효 기간 시험을 위해 정한 UTC 정초. */
    private static final long NOW = 1780000000000L;
    /** Example input to the DTLS signature operation. / DTLS 서명 작업의 입력 예시. */
    private static final byte[] HANDSHAKE = { 1, 2, 3, 4, 0, 9 };

    /** Creates the suite. / 시험 모음을 만든다. */
    public DtlsIdentityTest() {
    }

    /** Checks a self-signed certificate and verifies proof-of-possession payload signatures. / 자체 서명 인증서를 검사하고 키 소유 증명의 페이로드 서명을 검증한다.
     * @throws Exception if identity parsing or signature verification fails / 식별자 파싱 또는 서명 검증이 실패하면 */
    public void testCertificateFingerprintAndHandshakeSignature() throws Exception {
        DtlsIdentity identity = new DtlsIdentity(new SecureRandom(), NOW);
        try {
            byte[] bytes = identity.getCertificate();
            byte[] expected = identity.getFingerprint();
            Check.isTrue(Arrays.equals(HashAlg.SHA256.digest(bytes), expected), "whole DER fingerprint used by SDP");
            X509Cert certificate = DtlsIdentity.readPeerCertificate(bytes, new byte[][] { new byte[32], expected }, NOW);
            Check.equal(EcCurve.P256, certificate.key().curve(), "P-256 certificate key");
            Check.isTrue(certificate.signatureAlgorithm().verify(certificate.key(), certificate.tbs(), certificate.signature()),
                    "certificate verifies using the encoded key");
            SignatureAlgorithm algorithm = SignatureAlgorithm.forTlsScheme(0x0403);
            byte[] signature = identity.sign(HANDSHAKE);
            Check.isTrue(algorithm.verify(certificate.key(), HANDSHAKE, signature), "locally generated proof of private key possession");
            Check.isFalse(algorithm.verify(certificate.key(), new byte[] { 1 }, signature), "different handshake bytes rejected");
            Check.isFalse(Arrays.equals(signature, identity.sign(HANDSHAKE)), "fresh signature nonce");
            bytes[0] = 0;
            expected[0] ^= 1;
            Check.equal(0x30, identity.getCertificate()[0] & 0xff, "caller cannot replace certificate");
            Check.isFalse(Arrays.equals(expected, identity.getFingerprint()), "caller cannot replace fingerprint");
        } finally {
            identity.close();
        }
    }

    /** Checks that wrong and expired peer certificates cannot be accepted. / 잘못됐거나 만료한 피어 인증서가 허용되지 않는지 검사한다.
     * @throws Exception on unexpected identity behavior / 예상치 못한 식별자 동작 시 */
    public void testUnmatchedExpiredAndFuturePeerCertificates() throws Exception {
        SecureRandom random = new SecureRandom();
        DtlsIdentity current = new DtlsIdentity(random, NOW);
        try {
            DtlsIdentity other = new DtlsIdentity(random, NOW);
            try {
                reject(current, other.getFingerprint(), NOW, X509Exception.Reason.UNTRUSTED);
            } finally {
                other.close();
            }
            X509Cert parsed = X509Cert.parse(current.getCertificate());
            reject(current, current.getFingerprint(), parsed.notAfter() + 1, X509Exception.Reason.EXPIRED);
            reject(current, current.getFingerprint(), parsed.notBefore() - 1, X509Exception.Reason.NOT_YET_VALID);
        } finally {
            current.close();
        }
    }

    /** Checks the 2050 time encoding transition and signing lifetime. / 2050년의 시각 인코딩 전환과 서명 수명을 검사한다.
     * @throws Exception if certificate dates are invalid / 인증서 날짜가 유효하지 않으면 */
    public void testGeneralizedCertificateDateAndClosedKey() throws Exception {
        long time = 2524608000000L;
        DtlsIdentity identity = new DtlsIdentity(new SecureRandom(), time);
        try {
            X509Cert parsed = DtlsIdentity.readPeerCertificate(identity.getCertificate(), new byte[][] { identity.getFingerprint() }, time);
            Check.isTrue(parsed.notBefore() < time && parsed.notAfter() > time, "certificate crosses the DER time boundary");
        } finally {
            identity.close();
        }
        identity.close();
        try {
            identity.sign(HANDSHAKE);
            throw new AssertionError("private key remained usable after closure");
        } catch (IllegalStateException expected) {
            Check.isTrue(expected.getMessage().length() > 0, "closed signer rejected");
        }
    }

    /** Requires the specified peer certificate rejection. / 지정된 피어 인증서 거부를 확인한다.
     * @param identity identity providing the certificate / 인증서를 주는 식별자
     * @param fingerprint signaled SHA-256 digest / 시그널링한 SHA-256 다이제스트
     * @param time test clock / 시험 시각
     * @param reason expected certificate error / 기대 인증서 오류
     * @throws Exception for unexpected verification outcomes / 예상치 못한 검증 결과 시 */
    private static void reject(DtlsIdentity identity, byte[] fingerprint, long time, X509Exception.Reason reason) throws Exception {
        try {
            DtlsIdentity.readPeerCertificate(identity.getCertificate(), new byte[][] { fingerprint }, time);
            throw new AssertionError("an invalid peer certificate was accepted");
        } catch (X509Exception expected) {
            Check.equal(reason, expected.reason(), "certificate verification failure reason");
        }
    }
}
