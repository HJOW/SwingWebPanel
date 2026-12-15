package org.duckdns.hjow.swingwebpanel.tls13.crypto;

import java.math.BigInteger;
import javax.net.ssl.SSLException;

/** Adapts the common NIST curves to the TLS public interface and point encoding rules. / 공용 NIST 곡선을 TLS 공개 인터페이스와 점 부호화 규칙에 연결한다. */
public final class EcCurve {
    /** TLS group secp256r1. / TLS 그룹 secp256r1. */
    public static final EcCurve P256 = new EcCurve(org.duckdns.hjow.swingwebpanel.crypto.EcCurve.P256);
    /** TLS group secp384r1. / TLS 그룹 secp384r1. */
    public static final EcCurve P384 = new EcCurve(org.duckdns.hjow.swingwebpanel.crypto.EcCurve.P384);
    /** TLS group secp521r1. / TLS 그룹 secp521r1. */
    public static final EcCurve P521 = new EcCurve(org.duckdns.hjow.swingwebpanel.crypto.EcCurve.P521);
    /** Underlying common curve. / 기반 공용 곡선. */
    private final org.duckdns.hjow.swingwebpanel.crypto.EcCurve curve;

    /** Wraps a single named curve. / 이름 있는 곡선 하나를 감싼다. */
    private EcCurve(org.duckdns.hjow.swingwebpanel.crypto.EcCurve curve) {
        this.curve = curve;
    }

    /** Returns the common curve for verification. / 서명 검증에 쓸 공용 곡선을 반환한다. */
    org.duckdns.hjow.swingwebpanel.crypto.EcCurve common() {
        return curve;
    }

    /** Returns the SEC curve name. / SEC 곡선 이름을 반환한다. */
    public String name() { return curve.name(); }

    /** Returns the TLS NamedGroup code point. / TLS NamedGroup 번호를 반환한다. */
    public int group() { return curve.group(); }

    /** Returns the coordinate byte size. / 좌표의 바이트 길이를 반환한다. */
    public int fieldBytes() { return curve.fieldBytes(); }

    /** Returns the base point's order. / 기준점의 위수를 반환한다. */
    public BigInteger order() { return curve.order(); }

    /** Copies the base point coordinates. / 기준점의 좌표를 복사한다. */
    public BigInteger[] base() { return curve.base(); }

    /** Checks the range and equation of an affine point. / 아핀 점의 좌표 범위와 방정식을 검사한다. */
    public boolean isOnCurve(BigInteger x, BigInteger y) { return curve.isOnCurve(x, y); }

    /** Decodes a validated, uncompressed TLS point or raises an SSL error. / TLS의 검증된 비압축 점을 읽거나 SSL 오류를 보고한다. */
    public BigInteger[] decodePoint(byte[] bytes) throws SSLException {
        try {
            return curve.decodePoint(bytes);
        } catch (IllegalArgumentException e) {
            throw new SSLException(e.getMessage());
        }
    }

    /** Encodes the coordinates as an uncompressed TLS point. / 좌표를 TLS 비압축 점으로 부호화한다. */
    public byte[] encodePoint(BigInteger[] point) { return curve.encodePoint(point); }

    /** Encodes a coordinate with the specified number of bytes. / 지정한 바이트 길이로 좌표를 부호화한다. */
    public static byte[] toFixed(BigInteger value, int length) {
        return org.duckdns.hjow.swingwebpanel.crypto.EcCurve.toFixed(value, length);
    }

    /** Multiplies an affine point by a scalar. / 아핀 점을 스칼라와 곱한다. */
    public BigInteger[] multiply(BigInteger scalar, BigInteger[] point) { return curve.multiply(scalar, point); }

    /** Computes a linear combination of the base point and a supplied point. / 기준점과 지정한 점의 선형 결합을 계산한다. */
    public BigInteger[] multiplyTwo(BigInteger u1, BigInteger u2, BigInteger[] point) { return curve.multiplyTwo(u1, u2, point); }
}
