package org.duckdns.hjow.swingwebpanel.crypto;

import java.math.BigInteger;
import java.security.SecureRandom;

/**
 * ECDSA signing and signature verification on NIST curves. The caller supplies the hash and reads or writes the signature's r and s.
 * <p>
 * NIST 곡선의 ECDSA 서명 및 검증. 호출자가 메시지의 해시를 구하고 서명의 r과 s를 읽거나 기록한다.
 */
public final class Ecdsa {

    /**
     * Private constructor: static helper class.
     * <p>
     * 비공개 생성자: 정적 도우미 클래스이다.
     */
    private Ecdsa() {
    }

    /**
     * Verifies a signature.
     * <p>
     * 서명을 검증한다.
     *
     * @param curve the curve of the key / 키의 곡선
     * @param q     the public point {x, y}, already validated to be on the curve / 공개 점 {x, y}. 곡선 위에 있음을 이미 검증한 것
     * @param hash  the hash of the message / 메시지의 해시
     * @param r     the first signature value / 서명의 첫 값
     * @param s     the second signature value / 서명의 둘째 값
     * @return true if the signature is valid / 서명이 유효하면 true
     */
    public static boolean verify(EcCurve curve, BigInteger[] q, byte[] hash, BigInteger r, BigInteger s) {
        BigInteger n = curve.order();
        if (r.signum() <= 0 || s.signum() <= 0 || r.compareTo(n) >= 0 || s.compareTo(n) >= 0) {
            return false;
        }
        if (q == null || !curve.isOnCurve(q[0], q[1])) {
            return false;
        }
        BigInteger e = hashInteger(hash, n);
        BigInteger w = s.modInverse(n);
        BigInteger u1 = e.multiply(w).mod(n);
        BigInteger u2 = r.multiply(w).mod(n);
        BigInteger[] point = curve.multiplyTwo(u1, u2, q);
        return point != null && point[0].mod(n).equals(r);
    }

    /** Signs a hash and returns r and s, using fresh nonces and blinding for the private arithmetic. / 새 논스와 개인 산술의 블라인딩을 이용해 해시에 서명하고 r·s를 반환한다. */
    public static BigInteger[] sign(EcCurve curve, BigInteger privateKey, byte[] hash, SecureRandom random) {
        BigInteger n = curve.order();
        BigInteger e = hashInteger(hash, n);
        // r 또는 s가 0이면 새 논스로 다시 계산한다.
        while (true) {
            BigInteger nonce = EcCurve.randomPositive(n, random);
            BigInteger r = curve.multiplySecret(nonce, curve.base(), random)[0].mod(n);
            BigInteger mask = EcCurve.randomPositive(n, random);
            BigInteger inverse = nonce.multiply(mask).mod(n).modInverse(n).multiply(mask).mod(n);
            BigInteger blindedKey = privateKey.add(n.multiply(new BigInteger(128, random).setBit(128)));
            BigInteger s = inverse.multiply(e.add(r.multiply(blindedKey))).mod(n);
            if (r.signum() != 0 && s.signum() != 0) {
                return new BigInteger[] { r, s };
            }
        }
    }

    /** Interprets the leftmost hash bits required by the order. / 위수에 맞춰 해시의 왼쪽 비트를 정수로 해석한다. */
    private static BigInteger hashInteger(byte[] hash, BigInteger order) {
        BigInteger e = new BigInteger(1, hash);
        int extra = hash.length * 8 - order.bitLength();
        return extra > 0 ? e.shiftRight(extra) : e;
    }
}
