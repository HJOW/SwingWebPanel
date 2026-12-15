package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.crypto.EcCurve;
import org.duckdns.hjow.swingwebpanel.crypto.Ecdsa;

/** Encodes and uses validated P-256, P-384 and P-521 Web Crypto keys. / 검증된 P-256·P-384·P-521 Web Crypto 키를 부호화하고 사용한다. */
final class CryptoEc {
    /** id-ecPublicKey algorithm identifier content. / id-ecPublicKey 알고리즘 식별자의 내용. */
    private static final byte[] EC_PUBLIC_KEY = { 0x2a, (byte) 0x86, 0x48, (byte) 0xce, 0x3d, 0x02, 0x01 };

    /** A NIST curve identified by its Web Crypto name and SEC 1 OID. / Web Crypto 이름과 SEC 1 OID가 붙은 NIST 곡선. */
    enum Curve {
        /** NIST P-256. / NIST P-256 곡선. */
        P256("P-256", "ES256", EcCurve.P256, new byte[] { 0x2a, (byte) 0x86, 0x48, (byte) 0xce, 0x3d, 0x03, 0x01, 0x07 }),
        /** NIST P-384. / NIST P-384 곡선. */
        P384("P-384", "ES384", EcCurve.P384, new byte[] { 0x2b, (byte) 0x81, 0x04, 0x00, 0x22 }),
        /** NIST P-521. / NIST P-521 곡선. */
        P521("P-521", "ES512", EcCurve.P521, new byte[] { 0x2b, (byte) 0x81, 0x04, 0x00, 0x23 });

        /** Web Crypto curve identifier. / Web Crypto 곡선 식별자. */
        final String webName;
        /** JWK ECDSA algorithm identifier. / JWK ECDSA 알고리즘 식별자. */
        final String jwkSignature;
        /** Common point arithmetic. / 공용 점 연산. */
        final EcCurve arithmetic;
        /** DER object identifier contents for the named curve. / 이름 있는 곡선의 DER 객체 식별자 내용. */
        final byte[] oid;

        /** Records a curve and its standard identifiers. / 곡선과 표준 식별자를 보관한다. */
        Curve(String webName, String jwkSignature, EcCurve arithmetic, byte[] oid) {
            this.webName = webName;
            this.jwkSignature = jwkSignature;
            this.arithmetic = arithmetic;
            this.oid = oid;
        }
    }

    /** A key handle with immutable coordinates and a named curve. / 불변 좌표와 이름 있는 곡선을 지닌 키 핸들. */
    abstract static class EcKey implements Key {
        /** Serialization identifier of this Java key interface implementation. / 이 Java 키 인터페이스 구현의 직렬화 식별자. */
        private static final long serialVersionUID = 1L;
        /** Curve of the key. / 키의 곡선. */
        final Curve curve;
        /** Validated public point coordinates. / 검증한 공개 점 좌표. */
        final BigInteger[] point;

        /** Copies the two public coordinates into an immutable handle. / 공개 좌표 두 개를 불변 핸들에 복사한다. */
        EcKey(Curve curve, BigInteger[] point) {
            this.curve = curve;
            this.point = point.clone();
        }

        /** Identifies the key family for the JRE Key interface. / JRE Key 인터페이스의 키 계열을 반환한다. */
        public String getAlgorithm() {
            return "EC";
        }

        /** Encodes the public point in uncompressed form for Web Crypto raw export. / Web Crypto의 raw 내보내기용 비압축 공개 점을 반환한다. */
        byte[] raw() {
            return curve.arithmetic.encodePoint(point);
        }
    }

    /** Public EC key handle. / EC 공개 키 핸들. */
    static final class PointKey extends EcKey implements PublicKey {
        /** Serialization identifier of this Java key interface implementation. / 이 Java 키 인터페이스 구현의 직렬화 식별자. */
        private static final long serialVersionUID = 1L;

        /** Creates a public key for a validated point. / 검증한 점으로 공개 키를 만든다. */
        PointKey(Curve curve, BigInteger[] point) {
            super(curve, point);
        }

        /** Declares the SubjectPublicKeyInfo key container. / SubjectPublicKeyInfo 키 컨테이너를 명시한다. */
        public String getFormat() { return "X.509"; }

        /** Produces RFC 5480 SubjectPublicKeyInfo. / RFC 5480 SubjectPublicKeyInfo를 생성한다. */
        public byte[] getEncoded() {
            return CryptoDer.encode(CryptoDer.SEQUENCE, algorithm(curve), CryptoDer.encode(CryptoDer.BIT_STRING, new byte[1], raw()));
        }
    }

    /** Private EC key handle with a known public point. / 공개 점을 함께 보관하는 EC 개인 키 핸들. */
    static final class ScalarKey extends EcKey implements PrivateKey {
        /** Serialization identifier of this Java key interface implementation. / 이 Java 키 인터페이스 구현의 직렬화 식별자. */
        private static final long serialVersionUID = 1L;
        /** Nonzero private scalar within the group order. / 군 위수 범위의 0이 아닌 개인 스칼라. */
        final BigInteger scalar;

        /** Creates a private key for a validated scalar and its computed public point. / 검증한 스칼라와 계산한 공개 점의 개인 키를 만든다. */
        ScalarKey(Curve curve, BigInteger scalar, BigInteger[] point) {
            super(curve, point);
            this.scalar = scalar;
        }

        /** Declares the PKCS#8 key container. / PKCS#8 키 컨테이너를 명시한다. */
        public String getFormat() { return "PKCS#8"; }

        /** Produces PKCS#8 PrivateKeyInfo with an RFC 5915 ECPrivateKey. / RFC 5915 ECPrivateKey가 들어 있는 PKCS#8 PrivateKeyInfo를 생성한다. */
        public byte[] getEncoded() {
            byte[] scalarBytes = EcCurve.toFixed(scalar, curve.arithmetic.fieldBytes());
            byte[] inner = CryptoDer.encode(CryptoDer.SEQUENCE, CryptoDer.encode(CryptoDer.INTEGER, new byte[] { 1 }),
                    CryptoDer.encode(CryptoDer.OCTET_STRING, scalarBytes),
                    CryptoDer.encode(0xa1, CryptoDer.encode(CryptoDer.BIT_STRING, new byte[1], raw())));
            byte[] outer = CryptoDer.encode(CryptoDer.SEQUENCE, CryptoDer.encode(CryptoDer.INTEGER, new byte[] { 0 }),
                    algorithm(curve), CryptoDer.encode(CryptoDer.OCTET_STRING, inner));
            Arrays.fill(scalarBytes, (byte) 0);
            Arrays.fill(inner, (byte) 0);
            return outer;
        }
    }

    /** Uses static operations only. / 정적 연산만 사용한다. */
    private CryptoEc() {
    }

    /** Tells whether the algorithm uses the NIST curves. / 알고리즘이 NIST 곡선을 사용하는지 반환한다. */
    static boolean supports(String name) {
        return "ECDSA".equals(name) || "ECDH".equals(name);
    }

    /** Looks up a case-sensitive named curve or returns null. / 대소문자를 구분해 곡선을 찾고 없으면 null을 반환한다. */
    static Curve curve(String name) {
        // Web Crypto의 namedCurve 이름은 ASCII 대소문자를 구분한다.
        for (Curve curve : Curve.values()) {
            if (curve.webName.equals(name)) {
                return curve;
            }
        }
        return null;
    }

    /** Creates a uniformly sampled key pair with a blinded public multiplication. / 스칼라를 균일하게 선택하고 블라인딩된 공개 점 연산으로 키 쌍을 만든다. */
    static KeyPair generate(Curve curve, SecureRandom random) {
        BigInteger scalar = EcCurve.randomPositive(curve.arithmetic.order(), random);
        BigInteger[] point = curve.arithmetic.multiplySecret(scalar, curve.arithmetic.base(), random);
        return new KeyPair(new PointKey(curve, point), new ScalarKey(curve, scalar, point));
    }

    /** Reads a SEC 1 raw point and verifies its coordinate range and curve equation. / SEC 1 원시 점을 읽고 좌표 범위와 곡선 방정식을 검사한다. */
    static PointKey importPoint(Curve curve, byte[] bytes) throws GeneralSecurityException {
        try {
            return new PointKey(curve, curve.arithmetic.decodePoint(bytes, true));
        } catch (IllegalArgumentException error) {
            throw new GeneralSecurityException("Invalid EC public point", error);
        }
    }

    /** Restores a private scalar and verifies the optional public point. / 개인 스칼라를 복원하고 선택 공개 점을 검증한다. */
    static ScalarKey importScalar(Curve curve, byte[] bytes, PointKey declared, SecureRandom random) throws GeneralSecurityException {
        if (bytes.length != curve.arithmetic.fieldBytes()) {
            throw new GeneralSecurityException("Invalid EC scalar length");
        }
        BigInteger scalar = new BigInteger(1, bytes);
        if (scalar.signum() <= 0 || scalar.compareTo(curve.arithmetic.order()) >= 0) {
            throw new GeneralSecurityException("EC scalar is outside the group order");
        }
        BigInteger[] point = curve.arithmetic.multiplySecret(scalar, curve.arithmetic.base(), random);
        if (declared != null && (declared.curve != curve || !Arrays.equals(point, declared.point))) {
            throw new GeneralSecurityException("EC public point does not match its private scalar");
        }
        return new ScalarKey(curve, scalar, point);
    }

    /** Reads SPKI or PKCS#8 including the named-curve OID and any embedded public point. / 이름 있는 곡선 OID와 포함된 공개 점을 검사하며 SPKI 또는 PKCS#8을 읽는다. */
    static EcKey importDer(Curve curve, byte[] bytes, boolean publicKey, SecureRandom random) throws GeneralSecurityException {
        CryptoDer root = new CryptoDer(bytes);
        CryptoDer sequence = root.take(CryptoDer.SEQUENCE);
        root.end();
        if (!publicKey) {
            sequence.integer(0);
        }
        CryptoDer algorithm = sequence.take(CryptoDer.SEQUENCE);
        oid(algorithm, EC_PUBLIC_KEY);
        oid(algorithm, curve.oid);
        algorithm.end();
        if (publicKey) {
            byte[] point = sequence.bitString();
            sequence.end();
            return importPoint(curve, point);
        }
        byte[] privateDer = sequence.field(CryptoDer.OCTET_STRING);
        if (sequence.nextIs(0xa0)) {
            sequence.take(0xa0);
        }
        sequence.end();
        try {
            CryptoDer privateRoot = new CryptoDer(privateDer);
            CryptoDer privateKey = privateRoot.take(CryptoDer.SEQUENCE);
            privateRoot.end();
            privateKey.integer(1);
            byte[] scalar = privateKey.field(CryptoDer.OCTET_STRING);
            try {
                if (privateKey.nextIs(0xa0)) {
                    CryptoDer parameters = privateKey.take(0xa0);
                    oid(parameters, curve.oid);
                    parameters.end();
                }
                PointKey declared = null;
                if (privateKey.nextIs(0xa1)) {
                    CryptoDer publicPoint = privateKey.take(0xa1);
                    declared = importPoint(curve, publicPoint.bitString());
                    publicPoint.end();
                }
                privateKey.end();
                return importScalar(curve, scalar, declared, random);
            } finally {
                Arrays.fill(scalar, (byte) 0);
            }
        } finally {
            Arrays.fill(privateDer, (byte) 0);
        }
    }

    /** Requires the exact algorithm or named-curve identifier. / 일치하는 알고리즘 또는 이름 있는 곡선 식별자를 검사한다. */
    private static void oid(CryptoDer der, byte[] contents) throws GeneralSecurityException {
        if (!Arrays.equals(der.field(CryptoDer.OID), contents)) {
            throw new GeneralSecurityException("ECDSA or ECDH key algorithm parameters differ");
        }
    }

    /** Produces the common AlgorithmIdentifier of SPKI and PKCS#8 EC keys. / SPKI와 PKCS#8 EC 키의 공용 AlgorithmIdentifier를 만든다. */
    private static byte[] algorithm(Curve curve) {
        return CryptoDer.encode(CryptoDer.SEQUENCE,
                CryptoDer.encode(CryptoDer.OID, EC_PUBLIC_KEY), CryptoDer.encode(CryptoDer.OID, curve.oid));
    }

    /** Signs with ECDSA and returns fixed-width r followed by fixed-width s. / ECDSA로 서명하여 고정 폭 r과 고정 폭 s를 이어 붙여 반환한다. */
    static byte[] sign(ScalarKey key, String hash, byte[] input, SecureRandom random) throws GeneralSecurityException {
        BigInteger[] parts = Ecdsa.sign(key.curve.arithmetic, key.scalar, MessageDigest.getInstance(hash).digest(input), random);
        int width = key.curve.arithmetic.fieldBytes();
        byte[] result = Arrays.copyOf(EcCurve.toFixed(parts[0], width), width * 2);
        System.arraycopy(EcCurve.toFixed(parts[1], width), 0, result, width, width);
        return result;
    }

    /** Checks a raw Web Crypto ECDSA signature with the supplied hash. / 지정한 해시로 Web Crypto 원시 ECDSA 서명을 검사한다. */
    static boolean verify(PointKey key, String hash, byte[] input, byte[] signature) throws GeneralSecurityException {
        int width = key.curve.arithmetic.fieldBytes();
        if (signature.length != width * 2) {
            return false;
        }
        BigInteger r = new BigInteger(1, Arrays.copyOf(signature, width));
        BigInteger s = new BigInteger(1, Arrays.copyOfRange(signature, width, width * 2));
        return Ecdsa.verify(key.curve.arithmetic, key.point, MessageDigest.getInstance(hash).digest(input), r, s);
    }

    /** Derives the shared x coordinate and keeps the requested high bits. / 공유 x 좌표를 파생하고 요청한 상위 비트를 보존한다. */
    static byte[] agree(ScalarKey key, PointKey peer, long length, SecureRandom random) throws GeneralSecurityException {
        EcCurve curve = key.curve.arithmetic;
        int bits = curve.fieldBytes() * 8;
        if (peer.curve != key.curve || length > bits) {
            throw new GeneralSecurityException("Incompatible ECDH key or length");
        }
        BigInteger[] point = curve.multiplySecret(key.scalar, peer.point, random);
        if (point == null) {
            throw new GeneralSecurityException("Invalid ECDH point");
        }
        byte[] full = EcCurve.toFixed(point[0], curve.fieldBytes());
        if (length < 0 || length == bits) {
            return full;
        }
        byte[] partial = Arrays.copyOf(full, (int) ((length + 7) / 8));
        int extra = (int) (length & 7);
        if (extra != 0) {
            partial[partial.length - 1] &= 0xff << (8 - extra);
        }
        Arrays.fill(full, (byte) 0);
        return partial;
    }
}
