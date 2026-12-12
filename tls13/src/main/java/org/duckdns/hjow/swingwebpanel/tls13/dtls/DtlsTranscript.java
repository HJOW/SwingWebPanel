package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.io.ByteArrayOutputStream;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.HashAlg;

/** Records the canonical DTLS handshake bytes used for signatures and Finished. / 서명과 Finished에 쓰는 정규 DTLS 핸드셰이크 바이트를 기록한다. */
public final class DtlsTranscript {
    /** Complete transcript in handshake order. / 핸드셰이크 순서의 완전한 트랜스크립트. */
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    /** Maximum retained transcript bytes. / 보관할 최대 트랜스크립트 바이트. */
    private final int limit;

    /** Starts an empty bounded transcript. / 빈 제한형 트랜스크립트를 시작한다.
     * @param limit maximum encoded transcript size / 최대 인코딩 트랜스크립트 크기 */
    public DtlsTranscript(int limit) {
        if (limit < DtlsHandshakeFragment.HEADER_SIZE) {
            throw new IllegalArgumentException("Invalid DTLS transcript length limit");
        }
        this.limit = limit;
    }

    /** Includes a complete handshake message with offset zero and full fragment length. / 위치 0과 전체 조각 길이의 완전한 핸드셰이크 메시지를 포함한다.
     * @param message complete accepted or sent message / 수락하거나 보낸 완전한 메시지
     * @throws Tls13Exception if the encoded transcript would exceed its limit / 인코딩한 트랜스크립트가 한도를 초과하면 */
    public void add(DtlsHandshakeFragment message) throws Tls13Exception {
        byte[] encoded = message.encode();
        if (message.getOffset() != 0 || encoded.length - DtlsHandshakeFragment.HEADER_SIZE != message.getMessageLength()) {
            throw new IllegalArgumentException("Only complete DTLS messages belong in the transcript");
        }
        if (encoded.length > limit - bytes.size()) {
            throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "DTLS handshake transcript limit exceeded");
        }
        bytes.write(encoded, 0, encoded.length);
    }

    /** Returns the canonical transcript bytes for a CertificateVerify signature. / CertificateVerify 서명용 정규 트랜스크립트 바이트를 반환한다.
     * @return independent transcript snapshot / 독립 트랜스크립트 스냅샷 */
    public byte[] snapshot() {
        return bytes.toByteArray();
    }

    /** Hashes the current transcript without consuming it. / 트랜스크립트를 소비하지 않고 현재 상태를 해시한다.
     * @return SHA-256 digest / SHA-256 다이제스트 */
    public byte[] hash() {
        return HashAlg.SHA256.digest(snapshot());
    }

    /** Excludes the preliminary handshake when restarting with a verified cookie. / 확인한 쿠키로 재시작할 때 예비 핸드셰이크를 제외한다. */
    public void reset() {
        bytes.reset();
    }
}
