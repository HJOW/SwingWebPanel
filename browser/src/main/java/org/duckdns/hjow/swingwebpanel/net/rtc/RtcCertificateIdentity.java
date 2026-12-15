package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.security.SecureRandom;

/** Opaque handle to a certificate signer owned by the optional DTLS implementation. / 선택 DTLS 구현이 소유한 인증서 서명기에 대한 불투명 핸들. */
public final class RtcCertificateIdentity {
    /** Optional module's signing identity class. / 선택 모듈에 있는 서명 식별자 클래스. */
    private static final String IDENTITY_CLASS = "org.duckdns.hjow.swingwebpanel.tls13.dtls.DtlsIdentity";
    /** Identity containing unexported signing material. / 외부에 공개하지 않는 서명 자료를 가진 식별자. */
    private final Object key;
    /** Public SHA-256 digest of the DER certificate. / DER 인증서의 공개 SHA-256 다이제스트. */
    private final byte[] fingerprint;
    /** Expiration time of the certificate. / 인증서 만료 시각. */
    private final long expires;
    /** Length of the public DER certificate. / 공개 DER 인증서 길이. */
    private final int encodedSize;

    /** Records the signer and its independently readable public metadata. / 서명기와 독립적으로 읽을 수 있는 공개 메타데이터를 보관한다. */
    private RtcCertificateIdentity(Object key, byte[] fingerprint, long expires, int encodedSize) {
        this.key = key;
        this.fingerprint = fingerprint;
        this.expires = expires;
        this.encodedSize = encodedSize;
    }

    /** Generates a certificate in the optional TLS implementation.
     * / 선택 TLS 구현에서 인증서를 생성한다.
     * @param now current epoch milliseconds / 현재 에포크 밀리초
     * @param lifetime certificate validity duration in milliseconds / 밀리초 단위 인증서 유효 기간
     * @param rsa whether the certificate uses the RSA-2048 configuration / 인증서가 RSA-2048 구성을 사용하는지 여부
     * @return opaque DTLS certificate identity / 불투명 DTLS 인증서 식별자
     * @throws IOException if the optional module cannot generate an identity / 선택 모듈이 식별자를 생성할 수 없을 때 */
    public static RtcCertificateIdentity generate(long now, long lifetime, boolean rsa) throws IOException {
        try {
            Class<?> identity = Class.forName(IDENTITY_CLASS);
            SecureRandom random = new SecureRandom();
            Object signer = rsa ? identity.getConstructor(SecureRandom.class, Long.TYPE, Long.TYPE, Boolean.TYPE)
                    .newInstance(random, Long.valueOf(now), Long.valueOf(lifetime), Boolean.TRUE)
                    : identity.getConstructor(SecureRandom.class, Long.TYPE, Long.TYPE)
                            .newInstance(random, Long.valueOf(now), Long.valueOf(lifetime));
            byte[] certificate = (byte[]) identity.getMethod("getCertificate").invoke(signer);
            return new RtcCertificateIdentity(signer, (byte[]) identity.getMethod("getFingerprint").invoke(signer),
                    ((Long) identity.getMethod("getExpires").invoke(signer)).longValue(), certificate.length);
        } catch (Exception e) {
            throw new IOException("Cannot generate a WebRTC certificate", e);
        } catch (LinkageError e) {
            throw new IOException("The optional WebRTC certificate implementation could not be linked", e);
        }
    }

    /** Gets the underlying signer for creating an endpoint, confined to the RTC bridge. / 끝점을 만드는 데 쓰는 실제 서명기를 RTC 연결 내부에서 조회한다. */
    Object key() {
        return key;
    }

    /** Returns a fresh copy of the public certificate digest. / 공개 인증서 다이제스트의 새 복사본을 반환한다. */
    public byte[] getFingerprint() {
        return fingerprint.clone();
    }

    /** Returns the expiration in epoch milliseconds. / 에포크 밀리초 단위의 만료 시각을 반환한다. */
    public long getExpires() {
        return expires;
    }

    /** Returns the public DER certificate size for structured clone accounting. / 구조화 복제 크기 계산에 쓸 공개 DER 인증서의 길이를 반환한다. */
    public int getEncodedSize() {
        return encodedSize;
    }

    /** Releases a signer discarded before it was delivered to the application. / 앱에 전달하기 전에 버린 서명기를 해제한다. */
    public void discard() {
        try {
            key.getClass().getMethod("close").invoke(key);
        } catch (Exception ignored) {
            // 정상적으로 전달하지 못한 식별자는 이 로직 이후 참조하지 않는다.
        }
    }
}
