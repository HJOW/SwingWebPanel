package org.duckdns.hjow.swingwebpanel.tls13.proto;

import java.security.SecureRandom;
import javax.net.ssl.SSLException;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.Bytes;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.EcCurve;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.Ecdh;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.MlKem;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.X25519;

/**
 * Owns a single TLS 1.3 hybrid key share and combines its secrets in RFC 10024 wire order.
 * The ECDHE key is independent of any classical share in the same ClientHello.
 * <p>
 * TLS 1.3 하이브리드 키 공유 하나를 소유하고 RFC 10024의 순서대로 비밀을 결합한다.
 * ECDHE 키는 같은 ClientHello의 고전 키 공유와 독립이다.
 */
final class HybridKeyShare {

    /** The named group sent in the client share. / 클라이언트 키 공유에 넣은 그룹 번호다. */
    private final int group;

    /** The ML-KEM parameter set. / ML-KEM 매개변수 집합이다. */
    private final MlKem kem;

    /** Ephemeral ML-KEM key material. / 임시 ML-KEM 키 자료다. */
    private final MlKem.KeyPair key;

    /** The ECDH key for either NIST curve, or null for X25519. / NIST 곡선의 ECDH 키이며 X25519이면 null이다. */
    private final Ecdh ec;

    /** Independent X25519 scalar, or null for the NIST curves. / 독립된 X25519 스칼라이며 NIST 곡선이면 null이다. */
    private final byte[] x25519;

    /**
     * Creates the two ephemeral key pairs for the indicated hybrid group.
     * <p>
     * 지정한 하이브리드 그룹에서 사용할 임시 키 쌍 두 개를 만든다.
     *
     * @param group the wire group number / 통신에 쓰는 그룹 번호
     * @param random the secure random source / 안전한 난수원
     */
    HybridKeyShare(int group, SecureRandom random) {
        this.group = group;
        kem = group == ClientHello.GROUP_P384_MLKEM1024 ? MlKem.ML_KEM_1024 : MlKem.ML_KEM_768;
        if (group == ClientHello.GROUP_X25519_MLKEM768) {
            ec = null;
            x25519 = new byte[32];
            random.nextBytes(x25519);
        } else {
            x25519 = null;
            ec = new Ecdh(group == ClientHello.GROUP_P256_MLKEM768 ? EcCurve.P256 : EcCurve.P384, random);
        }
        key = kem.generate(random);
    }

    /**
     * Checks whether the numeric group is one of the RFC 10024 groups.
     * <p>
     * 번호가 RFC 10024의 그룹 중 하나인지 확인한다.
     *
     * @param group the wire group number / 통신에 쓰는 그룹 번호
     * @return true for an ECDHE and ML-KEM group / ECDHE와 ML-KEM을 결합한 그룹이면 true
     */
    static boolean supports(int group) {
        return group == ClientHello.GROUP_X25519_MLKEM768 || group == ClientHello.GROUP_P256_MLKEM768
                || group == ClientHello.GROUP_P384_MLKEM1024;
    }

    /**
     * Returns the wire group of this key.
     * <p>
     * 이 키의 통신 그룹 번호를 반환한다.
     *
     * @return the named group number / 그룹 번호
     */
    int group() {
        return group;
    }

    /**
     * Encodes the client key exchange value in the order of its group.
     * <p>
     * 그룹에서 정한 순서로 클라이언트 키 교환 값을 부호화한다.
     *
     * @return the client key share / 클라이언트 키 공유
     */
    byte[] publicShare() {
        byte[] classical = ec == null ? X25519.publicKey(x25519) : ec.publicKey();
        byte[] encapsulationKey = key.encapsulationKey();
        return ec == null ? Bytes.concat(encapsulationKey, classical) : Bytes.concat(classical, encapsulationKey);
    }

    /**
     * Validates the server share and derives a combined secret for the TLS key schedule.
     * <p>
     * 서버 키 공유를 검증하고 TLS 키 스케줄에 쓸 결합 비밀을 계산한다.
     *
     * @param peerShare the server key exchange field / 서버의 키 교환 필드
     * @return the two concatenated secrets / 두 비밀을 이어 붙인 값
     * @throws Tls13Exception if the server share is invalid or decapsulation fails / 서버 공유가 유효하지 않거나 역캡슐화에 실패하면
     */
    byte[] sharedSecret(byte[] peerShare) throws Tls13Exception {
        int kemSize = kem.ciphertextSize();
        int ecSize = group == ClientHello.GROUP_X25519_MLKEM768 ? 32 : group == ClientHello.GROUP_P256_MLKEM768 ? 65 : 97;
        if (peerShare.length != ecSize + kemSize) {
            throw Tls13Exception.protocol(Tls13Exception.ILLEGAL_PARAMETER, "invalid hybrid server share length");
        }
        byte[] peerPoint = Bytes.copy(peerShare, ec == null ? kemSize : 0, ecSize);
        byte[] ciphertext = Bytes.copy(peerShare, ec == null ? 0 : ecSize, kemSize);
        byte[] classical = null;
        byte[] quantum = null;
        try {
            try {
                classical = ec == null ? X25519.sharedSecret(x25519, peerPoint) : ec.sharedSecret(peerPoint);
            } catch (SSLException e) {
                throw Tls13Exception.protocol(Tls13Exception.ILLEGAL_PARAMETER, "invalid ECDHE component of hybrid share");
            }
            try {
                quantum = key.decapsulate(ciphertext);
            } catch (IllegalArgumentException e) {
                throw Tls13Exception.protocol(Tls13Exception.INTERNAL_ERROR, "ML-KEM decapsulation failed");
            } catch (IllegalStateException e) {
                throw Tls13Exception.protocol(Tls13Exception.INTERNAL_ERROR, "ML-KEM key is unavailable");
            }
            return ec == null ? Bytes.concat(quantum, classical) : Bytes.concat(classical, quantum);
        } finally {
            Bytes.wipe(classical);
            Bytes.wipe(quantum);
        }
    }

    /**
     * Wipes both private keys after selection or failure.
     * <p>
     * 협상 또는 실패 후 개인 키 두 개를 지운다.
     */
    void destroy() {
        key.destroy();
        Bytes.wipe(x25519);
        if (ec != null) {
            ec.destroy();
        }
    }
}
