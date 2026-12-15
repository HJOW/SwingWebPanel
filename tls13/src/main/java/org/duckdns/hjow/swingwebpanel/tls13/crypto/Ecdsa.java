package org.duckdns.hjow.swingwebpanel.tls13.crypto;

import java.math.BigInteger;

/** TLS facade for the shared ECDSA signature verification. / 공용 ECDSA 서명 검증을 쓰는 TLS 인터페이스. */
public final class Ecdsa {
    /** Uses only the static verifier. / 정적 검증 함수만 사용한다. */
    private Ecdsa() {
    }

    /** Verifies a hash and signature on the TLS NIST curve. / TLS NIST 곡선에서 해시와 서명을 검증한다. */
    public static boolean verify(EcCurve curve, BigInteger[] q, byte[] hash, BigInteger r, BigInteger s) {
        return org.duckdns.hjow.swingwebpanel.crypto.Ecdsa.verify(curve.common(), q, hash, r, s);
    }
}
