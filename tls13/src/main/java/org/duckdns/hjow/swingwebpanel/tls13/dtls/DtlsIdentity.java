package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.math.BigInteger;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.RSAKeyGenParameterSpec;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.Bytes;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.EcCurve;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.HashAlg;
import org.duckdns.hjow.swingwebpanel.tls13.proto.ByteWriter;
import org.duckdns.hjow.swingwebpanel.tls13.x509.Der;
import org.duckdns.hjow.swingwebpanel.tls13.x509.X509Cert;
import org.duckdns.hjow.swingwebpanel.tls13.x509.X509Exception;

/** A signing identity for SDP fingerprint-bound DTLS authentication. / SDP 지문으로 인증하는 DTLS용 서명 식별자. */
public final class DtlsIdentity {
    /** Lifetime of a locally generated certificate. / 로컬에서 생성한 인증서의 유효 기간. */
    private static final long VALIDITY_MS = 30L * 24 * 60 * 60 * 1000;
    /** Maximum validity of an application-generated WebRTC certificate. / 앱에서 생성한 WebRTC 인증서의 최대 유효 기간. */
    private static final long MAX_VALIDITY_MS = 365L * 24 * 60 * 60 * 1000;
    /** Milliseconds of clock difference permitted before local issuance. / 로컬 발급 전 허용할 시계 차이의 밀리초. */
    private static final long NOT_BEFORE_SKEW_MS = 5L * 60 * 1000;
    /** End boundary for RFC 5280 UTCTime encoding. / RFC 5280 UTCTime 인코딩의 종료 경계. */
    private static final long YEAR_2050 = 2524608000000L;
    /** Last second representable as an X.509 four-digit year. / X.509 네 자리 연도로 표현할 수 있는 마지막 초. */
    private static final long YEAR_9999_END = 253402300799000L;
    /** CommonName OID content. / CommonName OID 내용. */
    private static final byte[] COMMON_NAME_OID = { 0x55, 4, 3 };
    /** id-ecPublicKey OID content. / id-ecPublicKey OID 내용. */
    private static final byte[] EC_KEY_OID = { 0x2a, (byte) 0x86, 0x48, (byte) 0xce, 0x3d, 2, 1 };
    /** prime256v1 OID content. / prime256v1 OID 내용. */
    private static final byte[] P256_OID = { 0x2a, (byte) 0x86, 0x48, (byte) 0xce, 0x3d, 3, 1, 7 };
    /** ecdsa-with-SHA256 OID content. / ecdsa-with-SHA256 OID 내용. */
    private static final byte[] SIGNATURE_OID = { 0x2a, (byte) 0x86, 0x48, (byte) 0xce, 0x3d, 4, 3, 2 };
    /** sha256WithRSAEncryption OID content. / sha256WithRSAEncryption OID 내용. */
    private static final byte[] RSA_SIGNATURE_OID = { 0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 1, 1, 11 };

    /** Private EC scalar in a wipeable fixed-length representation, or null for RSA. / 지울 수 있는 고정 길이 표현의 EC 비밀 스칼라. RSA이면 null. */
    private final byte[] scalar;
    /** RSA private key when the supplied identity uses RSA. / 제공한 식별자가 RSA를 사용할 때의 RSA 개인 키. */
    private PrivateKey rsa;
    /** Cryptographic randomness for ephemeral signature nonce and blinding. / 임시 서명 nonce와 블라인딩을 위한 암호학적 난수. */
    private final SecureRandom random;
    /** DER-encoded local certificate. / DER 인코딩한 로컬 인증서. */
    private final byte[] certificate;
    /** SHA-256 fingerprint of the full DER certificate. / 전체 DER 인증서의 SHA-256 지문. */
    private final byte[] fingerprint;
    /** Requested expiration timestamp in milliseconds. / 밀리초 단위로 요청한 만료 시각. */
    private final long expires;
    /** Whether the private scalar has been released. / 비밀 스칼라가 해제됐는지 여부. */
    private boolean closed;

    /** Creates a distinct locally self-signed certificate and retains its signing key. / 서로 다른 로컬 자체 서명 인증서를 만들고 서명 키를 유지한다.
     * @param random secure random source / 안전한 난수원
     * @param nowMillis current UTC time / 현재 UTC 시각 */
    public DtlsIdentity(SecureRandom random, long nowMillis) {
        this(random, nowMillis, VALIDITY_MS);
    }

    /** Generates an identity for a specific certificate lifetime. / 지정된 인증서 수명으로 식별자를 생성한다.
     * @param random secure random source / 안전한 난수원
     * @param nowMillis current UTC time / 현재 UTC 시각
     * @param lifetimeMillis requested lifetime in milliseconds / 밀리초 단위로 요청한 수명 */
    public DtlsIdentity(SecureRandom random, long nowMillis, long lifetimeMillis) {
        this(random, nowMillis, lifetimeMillis, false);
    }

    /** Generates an ECDSA P-256 or RSA-2048 signing identity for the specified lifetime. /
     * 지정한 수명으로 ECDSA P-256 또는 RSA-2048 서명 식별자를 생성한다.
     * @param random secure random source / 안전한 난수원
     * @param nowMillis current UTC time / 현재 UTC 시각
     * @param lifetimeMillis requested lifetime / 요청한 유효 기간
     * @param useRsa true for RSA-2048 / RSA-2048이면 true */
    public DtlsIdentity(SecureRandom random, long nowMillis, long lifetimeMillis, boolean useRsa) {
        if (random == null || lifetimeMillis < 0 || lifetimeMillis > MAX_VALIDITY_MS || nowMillis < NOT_BEFORE_SKEW_MS
                || nowMillis > YEAR_9999_END - lifetimeMillis) {
            throw new IllegalArgumentException("Invalid DTLS certificate clock or random source");
        }
        this.random = random;
        expires = nowMillis + lifetimeMillis;
        byte[] subjectPublicKey;
        if (useRsa) {
            KeyPair keys = rsaKeys(random);
            rsa = keys.getPrivate();
            scalar = null;
            subjectPublicKey = keys.getPublic().getEncoded();
        } else {
            EcCurve curve = EcCurve.P256;
            BigInteger d = scalar(random, curve.order());
            scalar = EcCurve.toFixed(d, curve.fieldBytes());
            byte[] point = curve.encodePoint(curve.multiply(d, curve.base()));
            subjectPublicKey = sequence(sequence(field(Der.OID, EC_KEY_OID), field(Der.OID, P256_OID)), bitString(point));
        }
        byte[] signed = certificateBody(subjectPublicKey, nowMillis);
        certificate = sequence(signed, signatureAlgorithm(), bitString(sign(signed)));
        fingerprint = HashAlg.SHA256.digest(certificate);
    }

    /** Creates an independent signer sharing the public certificate but not the scalar array. /
     * 공개 인증서는 공유하고 개인 스칼라 배열은 별도로 소유하는 서명기를 만든다. */
    private DtlsIdentity(DtlsIdentity identity, SecureRandom random) {
        this.random = random;
        expires = identity.expires;
        certificate = identity.certificate;
        fingerprint = identity.fingerprint;
        scalar = identity.scalar == null ? null : identity.scalar.clone();
        rsa = identity.rsa;
    }

    /** Copies the signing identity into a DTLS endpoint so that closing either signer is independent. /
     * 어느 서명기를 닫아도 서로 영향을 받지 않도록 DTLS 끝점에 서명 식별자를 복사한다. */
    synchronized DtlsIdentity copy(SecureRandom random) {
        if (closed) {
            throw new IllegalStateException("The DTLS identity has been closed");
        }
        return new DtlsIdentity(this, random);
    }

    /** Returns the WebRTC expiration time in epoch milliseconds. / 에포크 밀리초 단위의 WebRTC 만료 시각을 반환한다. */
    public long getExpires() {
        return expires;
    }

    /** Returns a copy of the certificate to transmit in a DTLS Certificate message. / DTLS Certificate 메시지에서 전송할 인증서 복사본을 반환한다.
     * @return DER certificate / DER 인증서 */
    public byte[] getCertificate() {
        return certificate.clone();
    }

    /** Returns a copy of the certificate's SHA-256 digest. / 인증서 SHA-256 다이제스트의 복사본을 반환한다.
     * @return SHA-256 fingerprint for SDP / SDP용 SHA-256 지문 */
    public byte[] getFingerprint() {
        return fingerprint.clone();
    }

    /** Signs a handshake message with the certificate key and SHA-256. / 인증서의 키와 SHA-256으로 핸드셰이크 메시지에 서명한다.
     * @param message bytes to sign / 서명할 바이트
     * @return encoded TLS signature / 인코딩한 TLS 서명 */
    public synchronized byte[] sign(byte[] message) {
        if (closed) {
            throw new IllegalStateException("The DTLS identity has been closed");
        }
        if (rsa != null) { // RSA는 JRE 6 공개 Signature API로 PKCS#1 v1.5 서명을 계산한다.
            try {
                Signature signer = Signature.getInstance("SHA256withRSA");
                signer.initSign(rsa, random);
                signer.update(message);
                return signer.sign();
            } catch (GeneralSecurityException failure) {
                throw new IllegalStateException("Cannot sign with the DTLS RSA certificate", failure);
            }
        }
        EcCurve curve = EcCurve.P256;
        BigInteger order = curve.order();
        BigInteger d = new BigInteger(1, scalar);
        BigInteger hash = new BigInteger(1, HashAlg.SHA256.digest(message));
        for (;;) { // 모든 서명마다 새 난수 nonce를 만들고 0인 서명 성분은 다시 뽑는다.
            BigInteger k = scalar(random, order);
            BigInteger r = curve.multiply(k, curve.base())[0].mod(order);
            BigInteger blind = scalar(random, order);
            BigInteger inverse = k.multiply(blind).mod(order).modInverse(order).multiply(blind).mod(order);
            BigInteger s = inverse.multiply(hash.add(d.multiply(r))).mod(order);
            if (r.signum() != 0 && s.signum() != 0) {
                return sequence(integer(r), integer(s));
            }
        }
    }

    /** Parses the peer certificate only after matching one of the signaled SHA-256 fingerprints. / 시그널링한 SHA-256 지문과 일치한 뒤 피어 인증서를 해석한다.
     * @param certificate encoded peer certificate / 인코딩한 피어 인증서
     * @param allowed signaled SHA-256 digests / 시그널링한 SHA-256 다이제스트
     * @param nowMillis current UTC time / 현재 UTC 시각
     * @return the certificate whose key must still prove possession in the handshake / 핸드셰이크에서 키 소유를 증명해야 하는 인증서
     * @throws X509Exception for a mismatch, invalid certificate or unsupported peer key / 지문 불일치, 잘못된 인증서 또는 미지원 피어 키에 대해 */
    public static X509Cert readPeerCertificate(byte[] certificate, byte[][] allowed, long nowMillis) throws X509Exception {
        byte[] actual = HashAlg.SHA256.digest(certificate);
        boolean matched = false;
        for (byte[] digest : allowed) { // 시그널링된 대체 지문을 모두 검사한다.
            if (digest != null && digest.length == actual.length) {
                matched |= MessageDigest.isEqual(actual, digest);
            }
        }
        if (!matched) {
            throw new X509Exception(X509Exception.Reason.UNTRUSTED, "The DTLS certificate does not match the SDP fingerprint");
        }
        X509Cert peer = X509Cert.parse(certificate);
        if (nowMillis < peer.notBefore()) {
            throw new X509Exception(X509Exception.Reason.NOT_YET_VALID, "The DTLS certificate is not yet valid");
        }
        if (nowMillis > peer.notAfter()) {
            throw new X509Exception(X509Exception.Reason.EXPIRED, "The DTLS certificate has expired");
        }
        boolean supportedKey = peer.key().curve() == EcCurve.P256
                || peer.key().isRsa() && peer.key().modulus().bitLength() >= 2048 && peer.key().modulus().bitLength() <= 8192;
        if (!supportedKey) {
            throw new X509Exception(X509Exception.Reason.UNSUPPORTED_ALGORITHM, "Unsupported DTLS certificate public key");
        }
        return peer;
    }

    /** Wipes the private scalar and prevents further signing. / 비밀 스칼라를 지우고 이후 서명을 막는다. */
    public synchronized void close() {
        closed = true;
        Bytes.wipe(scalar);
        rsa = null;
    }

    /** Writes an X.509 TBSCertificate for the generated key. / 생성한 키의 X.509 TBSCertificate를 작성한다.
     * @param subjectPublicKey complete SubjectPublicKeyInfo / 완전한 SubjectPublicKeyInfo
     * @param nowMillis current UTC time / 현재 UTC 시각
     * @return DER TBSCertificate / DER TBSCertificate */
    private byte[] certificateBody(byte[] subjectPublicKey, long nowMillis) {
        BigInteger serial = new BigInteger(128, random).setBit(0);
        String commonName = new BigInteger(128, random).setBit(0).toString(16);
        byte[] name = sequence(field(Der.SET, sequence(field(Der.OID, COMMON_NAME_OID),
                field(0x0c, commonName.getBytes(Charset.forName("US-ASCII"))))));
        byte[] validity = sequence(time(nowMillis - NOT_BEFORE_SKEW_MS), time((expires + 999L) / 1000L * 1000L));
        return sequence(field(0xa0, integer(BigInteger.valueOf(2))), integer(serial), signatureAlgorithm(), name, validity, name, subjectPublicKey);
    }

    /** Returns the TLS signature scheme for this local certificate. / 이 로컬 인증서의 TLS 서명 방식을 반환한다. */
    int scheme() {
        return scalar == null ? DtlsHello.RSA_SHA256 : DtlsHello.ECDSA_SHA256;
    }

    /** Returns the permitted TLS signature scheme for a validated remote certificate. / 검증한 원격 인증서에 허용한 TLS 서명 방식을 반환한다. */
    static int scheme(X509Cert certificate) {
        return certificate.key().isRsa() ? DtlsHello.RSA_SHA256 : DtlsHello.ECDSA_SHA256;
    }

    /** Generates the mandatory WebRTC RSA key with the Java 6 public RSA provider. / Java 6 공개 RSA 공급자로 WebRTC 필수 RSA 키를 생성한다. */
    private static KeyPair rsaKeys(SecureRandom random) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(new RSAKeyGenParameterSpec(2048, RSAKeyGenParameterSpec.F4), random);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Cannot generate a DTLS RSA certificate", failure);
        }
    }

    /** Samples an independent scalar uniformly in the valid range. / 유효 범위에서 독립 스칼라를 균일하게 뽑는다.
     * @param random secure random source / 안전한 난수원
     * @param order order of the base point / 기준점의 위수
     * @return scalar in the interval one through order minus one / 1부터 위수 빼기 1까지의 스칼라 */
    private static BigInteger scalar(SecureRandom random, BigInteger order) {
        BigInteger result;
        do { // 0이나 군 위수 이상의 값은 다시 뽑는다.
            result = new BigInteger(order.bitLength(), random);
        } while (result.signum() == 0 || result.compareTo(order) >= 0);
        return result;
    }

    /** Encodes the certificate signature algorithm identifier. / 인증서 서명 알고리즘 식별자를 인코딩한다.
     * @return DER AlgorithmIdentifier / DER AlgorithmIdentifier */
    private byte[] signatureAlgorithm() {
        return scalar == null ? sequence(field(Der.OID, RSA_SIGNATURE_OID), field(Der.NULL, new byte[0]))
                : sequence(field(Der.OID, SIGNATURE_OID));
    }

    /** Encodes an X.509 UTC or generalized time as required by its year. / 연도에 맞게 X.509 UTC 또는 일반 시각을 인코딩한다.
     * @param millis UTC timestamp / UTC 시각
     * @return DER time value / DER 시각 값 */
    private static byte[] time(long millis) {
        boolean utc = millis < YEAR_2050;
        SimpleDateFormat format = new SimpleDateFormat(utc ? "yyMMddHHmmss'Z'" : "yyyyMMddHHmmss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return field(utc ? Der.UTC_TIME : Der.GENERALIZED_TIME, format.format(new Date(millis)).getBytes(Charset.forName("US-ASCII")));
    }

    /** Writes an octet-aligned DER bit string. / 바이트에 정렬한 DER 비트 문자열을 쓴다.
     * @param data bit string contents / 비트 문자열 내용
     * @return DER BIT STRING / DER BIT STRING */
    private static byte[] bitString(byte[] data) {
        return field(Der.BIT_STRING, Bytes.concat(new byte[] { 0 }, data));
    }

    /** Writes a DER integer preserving its positive sign. / 양수 부호를 보존해 DER 정수를 쓴다.
     * @param value integer value / 정수 값
     * @return DER INTEGER / DER INTEGER */
    private static byte[] integer(BigInteger value) {
        return field(Der.INTEGER, value.toByteArray());
    }

    /** Writes a sequence of already encoded DER values. / 인코딩한 DER 값의 시퀀스를 쓴다.
     * @param values encoded member values / 인코딩한 멤버 값
     * @return DER SEQUENCE / DER SEQUENCE */
    private static byte[] sequence(byte[]... values) {
        return field(Der.SEQUENCE, Bytes.concat(values));
    }

    /** Writes a tag and a minimal DER definite length. / 태그와 최소 DER 확정 길이를 쓴다.
     * @param tag DER tag / DER 태그
     * @param contents value contents / 값 내용
     * @return complete encoded value / 완전한 인코딩 값 */
    private static byte[] field(int tag, byte[] contents) {
        int length = contents.length;
        ByteWriter result = new ByteWriter().u8(tag);
        if (length < 128) {
            result.u8(length);
        } else {
            int octets = (32 - Integer.numberOfLeadingZeros(length) + 7) / 8;
            result.u8(0x80 | octets);
            for (int i = octets - 1; i >= 0; i--) { // 상위 바이트부터 필요한 최소 길이만 쓴다.
                result.u8(length >>> (8 * i));
            }
        }
        return result.bytes(contents).toByteArray();
    }
}
