package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.net.ssl.SSLException;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.Bytes;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.EcCurve;
import org.duckdns.hjow.swingwebpanel.tls13.proto.ByteReader;
import org.duckdns.hjow.swingwebpanel.tls13.proto.ByteWriter;
import org.duckdns.hjow.swingwebpanel.tls13.x509.SignatureAlgorithm;
import org.duckdns.hjow.swingwebpanel.tls13.x509.X509Cert;

/** Handles DTLS certificate and P-256 handshake payloads inside complete messages. / 완전한 메시지 안의 DTLS 인증서와 P-256 핸드셰이크 페이로드를 처리한다. */
final class DtlsHandshakePayloads {
    /** Named-curve ECDHE parameter encoding. / 명명 곡선 ECDHE 매개변수 인코딩. */
    private static final int NAMED_CURVE = 3;
    /** Certificate type ecdsa_sign. / ecdsa_sign 인증서 유형. */
    private static final int ECDSA_SIGN = 64;
    /** Client certificate type for RSA signatures. / RSA 서명용 클라이언트 인증서 유형. */
    private static final int RSA_SIGN = 1;

    /** Utility class. / 유틸리티 클래스. */
    private DtlsHandshakePayloads() {
    }

    /** Encodes the local endpoint's single X.509 certificate. / 로컬 끝점의 단일 X.509 인증서를 인코딩한다.
     * @param der encoded certificate / 인코딩한 인증서
     * @return Certificate handshake body / Certificate 핸드셰이크 본문 */
    static byte[] certificate(byte[] der) {
        return new ByteWriter().vector24(new ByteWriter().vector24(der).toByteArray()).toByteArray();
    }

    /** Parses the certificate chain in wire order, beginning with the pinned end entity. / 고정할 끝점 인증서부터 전송 순서대로 인증서 체인을 해석한다.
     * @param body Certificate message body / Certificate 메시지 본문
     * @return each certificate's DER / 각 인증서의 DER
     * @throws Tls13Exception when the certificate list is absent or malformed / 인증서 목록이 없거나 형식이 잘못됐을 때 */
    static byte[][] readCertificates(byte[] body) throws Tls13Exception {
        ByteReader input = new ByteReader(body);
        ByteReader list = input.sub24();
        input.expectEnd();
        if (list.remaining() == 0) {
            throw Tls13Exception.protocol(Tls13Exception.BAD_CERTIFICATE, "DTLS requires a peer certificate");
        }
        List<byte[]> chain = new ArrayList<byte[]>();
        while (list.remaining() != 0) { // 고정 검사는 말단 인증서에 적용하되 나머지 인증서의 경계도 확인한다.
            byte[] der = list.vector24();
            if (der.length == 0) {
                throw Tls13Exception.protocol(Tls13Exception.BAD_CERTIFICATE, "Empty DTLS certificate chain entry");
            }
            chain.add(der);
        }
        return chain.toArray(new byte[chain.size()][]);
    }

    /** Encodes the server's signed ephemeral P-256 key share. / 서버가 서명한 임시 P-256 공개 키를 인코딩한다.
     * @param point encoded server public point / 인코딩한 서버 공개 점
     * @param clientRandom authenticated client random / 인증할 클라이언트 난수
     * @param serverRandom authenticated server random / 인증할 서버 난수
     * @param identity server signing identity / 서버 서명 식별자
     * @return signed ServerKeyExchange body / 서명한 ServerKeyExchange 본문 */
    static byte[] serverKey(byte[] point, byte[] clientRandom, byte[] serverRandom, DtlsIdentity identity) {
        byte[] parameters = new ByteWriter().u8(NAMED_CURVE).u16(DtlsHello.P256).vector8(point).toByteArray();
        byte[] signature = identity.sign(Bytes.concat(clientRandom, serverRandom, parameters));
        return Bytes.concat(parameters, signature(identity.scheme(), signature));
    }

    /** Verifies the server key share signature and validates its encoded P-256 point. / 서버 공개 키 서명을 검증하고 인코딩된 P-256 점을 확인한다.
     * @param body ServerKeyExchange body / ServerKeyExchange 본문
     * @param clientRandom original client random / 원래 클라이언트 난수
     * @param serverRandom original server random / 원래 서버 난수
     * @param certificate fingerprint-verified server certificate / 지문을 검증한 서버 인증서
     * @return validated server P-256 point / 검증한 서버 P-256 점
     * @throws Tls13Exception if the parameters or proof are invalid / 매개변수 또는 증명이 잘못됐을 때 */
    static byte[] readServerKey(byte[] body, byte[] clientRandom, byte[] serverRandom, X509Cert certificate) throws Tls13Exception {
        ByteReader input = new ByteReader(body);
        if (input.u8() != NAMED_CURVE || input.u16() != DtlsHello.P256) {
            throw Tls13Exception.protocol(Tls13Exception.ILLEGAL_PARAMETER, "DTLS requires a named P-256 key share");
        }
        byte[] point = input.vector8();
        byte[] parameters = Arrays.copyOf(body, body.length - input.remaining());
        verifySignature(input, certificate, Bytes.concat(clientRandom, serverRandom, parameters));
        validatePoint(point);
        return point;
    }

    /** Encodes a TLS 1.2 request supporting both certificate types. / 두 인증서 유형을 지원하는 TLS 1.2 요청을 인코딩한다.
     * @return CertificateRequest body / CertificateRequest 본문 */
    static byte[] certificateRequest() {
        return new ByteWriter().u8(2).u8(ECDSA_SIGN).u8(RSA_SIGN).u16(4).u16(DtlsHello.ECDSA_SHA256)
                .u16(DtlsHello.RSA_SHA256).u16(0).toByteArray();
    }

    /** Validates that the peer's CertificateRequest accepts the local signing identity. / 피어의 CertificateRequest가 로컬 서명 식별자를 수락하는지 검증한다.
     * @param body CertificateRequest body / CertificateRequest 본문
     * @param scheme local certificate signature scheme / 로컬 인증서 서명 방식
     * @throws Tls13Exception for an unsupported or malformed request / 미지원 또는 형식이 잘못된 요청일 때 */
    static void readCertificateRequest(byte[] body, int scheme) throws Tls13Exception {
        ByteReader input = new ByteReader(body);
        boolean present = false;
        int wanted = scheme == DtlsHello.RSA_SHA256 ? RSA_SIGN : ECDSA_SIGN;
        for (byte type : input.vector8()) { // 제안한 클라이언트 인증서의 서명 유형을 찾는다.
            present |= (type & 0xff) == wanted;
        }
        boolean sha256 = DtlsHello.contains(input.sub16(), scheme);
        ByteReader authorities = input.sub16();
        while (authorities.remaining() != 0) { // 인증 기관 이름은 로컬 자체 서명 식별자의 선택 조건에 사용하지 않는다.
            authorities.vector16();
        }
        input.expectEnd();
        if (!present || !sha256) {
            throw Tls13Exception.protocol(Tls13Exception.HANDSHAKE_FAILURE, "DTLS request does not accept the local certificate");
        }
    }

    /** Encodes a client ECDHE public point. / 클라이언트 ECDHE 공개 점을 인코딩한다.
     * @param point client P-256 point / 클라이언트 P-256 점
     * @return ClientKeyExchange body / ClientKeyExchange 본문 */
    static byte[] clientKey(byte[] point) {
        return new ByteWriter().vector8(point).toByteArray();
    }

    /** Reads the client's P-256 point and ensures it lies on the curve. / 클라이언트 P-256 점을 읽고 곡선 위의 점인지 확인한다.
     * @param body ClientKeyExchange body / ClientKeyExchange 본문
     * @return validated encoded point / 검증한 인코딩 점
     * @throws Tls13Exception for a bad key share / 잘못된 공개 키일 때 */
    static byte[] readClientKey(byte[] body) throws Tls13Exception {
        ByteReader input = new ByteReader(body);
        byte[] point = input.vector8();
        input.expectEnd();
        validatePoint(point);
        return point;
    }

    /** Encodes a CertificateVerify signature over the canonical transcript. / 정규 트랜스크립트에 대한 CertificateVerify 서명을 인코딩한다.
     * @param transcript preceding handshake messages / 앞선 핸드셰이크 메시지
     * @param identity local signing identity / 로컬 서명 식별자
     * @return CertificateVerify body / CertificateVerify 본문 */
    static byte[] certificateVerify(byte[] transcript, DtlsIdentity identity) {
        return signature(identity.scheme(), identity.sign(transcript));
    }

    /** Verifies proof that the pinned client certificate's private key signed the transcript. / 고정한 클라이언트 인증서의 비밀 키가 트랜스크립트에 서명했는지 증명한다.
     * @param body CertificateVerify body / CertificateVerify 본문
     * @param transcript preceding handshake messages / 앞선 핸드셰이크 메시지
     * @param certificate pinned client identity / 고정한 클라이언트 식별자
     * @throws Tls13Exception if proof verification fails / 증명 검증이 실패할 때 */
    static void readCertificateVerify(byte[] body, byte[] transcript, X509Cert certificate) throws Tls13Exception {
        verifySignature(new ByteReader(body), certificate, transcript);
    }

    /** Encodes the negotiated signature scheme and signature bytes. / 협상한 서명 방식과 서명 바이트를 인코딩한다.
     * @param scheme TLS signature scheme / TLS 서명 방식
     * @param value signature bytes / 서명 바이트
     * @return TLS 1.2 DigitallySigned structure / TLS 1.2 DigitallySigned 구조 */
    private static byte[] signature(int scheme, byte[] value) {
        return new ByteWriter().u16(scheme).vector16(value).toByteArray();
    }

    /** Verifies a complete DigitallySigned structure under the pinned public key. / 고정 공개 키로 완전한 DigitallySigned 구조를 검증한다.
     * @param input buffer positioned at the scheme bytes / 방식 바이트 위치의 버퍼
     * @param certificate authenticated certificate / 인증한 인증서
     * @param content authenticated bytes / 인증할 바이트
     * @throws Tls13Exception if structure or proof is invalid / 구조 또는 증명이 잘못됐을 때 */
    private static void verifySignature(ByteReader input, X509Cert certificate, byte[] content) throws Tls13Exception {
        int scheme = input.u16();
        if (scheme != DtlsIdentity.scheme(certificate)) {
            throw Tls13Exception.protocol(Tls13Exception.ILLEGAL_PARAMETER, "Unexpected DTLS signature scheme");
        }
        byte[] signature = input.vector16();
        input.expectEnd();
        if (!SignatureAlgorithm.forTlsScheme(scheme).verify(certificate.key(), content, signature)) {
            throw Tls13Exception.protocol(Tls13Exception.DECRYPT_ERROR, "DTLS handshake signature failed");
        }
    }

    /** Rejects encoded points other than uncompressed points on secp256r1. / secp256r1의 압축하지 않은 점 이외의 인코딩 점을 거부한다.
     * @param point encoded point / 인코딩한 점
     * @throws Tls13Exception for invalid or off-curve points / 잘못됐거나 곡선 밖의 점일 때 */
    private static void validatePoint(byte[] point) throws Tls13Exception {
        try {
            EcCurve.P256.decodePoint(point);
        } catch (SSLException e) {
            throw Tls13Exception.protocol(Tls13Exception.ILLEGAL_PARAMETER, "Invalid DTLS peer public point");
        }
    }
}
