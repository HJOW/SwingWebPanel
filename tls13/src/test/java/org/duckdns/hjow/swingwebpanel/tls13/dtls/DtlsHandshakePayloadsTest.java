package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.security.SecureRandom;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.EcCurve;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.Ecdh;
import org.duckdns.hjow.swingwebpanel.tls13.x509.X509Cert;

/** Verifies DTLS Hello and authenticated key exchange payloads. / DTLS Hello와 인증 키 교환 페이로드를 검증한다. */
public final class DtlsHandshakePayloadsTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public DtlsHandshakePayloadsTest() {
    }

    /** Round-trips both Hello bodies and the repeated ClientHello's cookie. / 양쪽 Hello의 본문과 반복 ClientHello의 쿠키를 왕복한다.
     * @throws Exception on unexpected parsing errors / 예상치 못한 파싱 오류 시 */
    public void testHelloProfileExtensionsAndCookie() throws Exception {
        byte[] clientRandom = new byte[32];
        clientRandom[0] = 1;
        byte[] cookie = { 8, 9, 7, 1 };
        byte[] client = DtlsHello.client(clientRandom, cookie);
        DtlsHello decodedClient = DtlsHello.read(client, true);
        Check.isTrue(Arrays.equals(clientRandom, decodedClient.random), "client random");
        Check.isTrue(Arrays.equals(cookie, decodedClient.cookie), "challenge cookie");
        Check.isTrue(decodedClient.secureRenegotiation, "initial secure renegotiation extension");
        byte[] serverRandom = new byte[32];
        serverRandom[31] = 5;
        DtlsHello decodedServer = DtlsHello.read(DtlsHello.server(serverRandom, decodedClient), false);
        Check.isTrue(Arrays.equals(serverRandom, decodedServer.random), "server random");
        Check.equal(0, decodedServer.cookie.length, "no cookie field in ServerHello");
        Check.isTrue(decodedServer.secureRenegotiation, "known client extension acknowledged");
        byte[] noEms = DtlsHello.server(serverRandom, decodedClient);
        noEms[noEms.length - 8] = 19;
        rejectsHello(noEms, Tls13Exception.HANDSHAKE_FAILURE);
        byte[] earlier = DtlsHello.server(serverRandom, decodedClient);
        earlier[1] = (byte) 0xff;
        rejectsHello(earlier, Tls13Exception.PROTOCOL_VERSION);
    }

    /** Uses the certificate from SDP pinning to verify server and client ECDSA proof. / SDP로 고정한 인증서를 사용해 서버와 클라이언트 ECDSA 증명을 검증한다.
     * @throws Exception on unexpected signature errors / 예상치 못한 서명 오류 시 */
    public void testCertificateAndSignedKeyExchange() throws Exception {
        SecureRandom random = new SecureRandom();
        DtlsIdentity identity = new DtlsIdentity(random, System.currentTimeMillis());
        Ecdh local = new Ecdh(EcCurve.P256, random);
        Ecdh peer = new Ecdh(EcCurve.P256, random);
        try {
            byte[] cert = DtlsHandshakePayloads.readCertificates(DtlsHandshakePayloads.certificate(identity.getCertificate()))[0];
            X509Cert parsed = DtlsIdentity.readPeerCertificate(cert, new byte[][] { identity.getFingerprint() }, System.currentTimeMillis());
            byte[] clientRandom = new byte[32];
            byte[] serverRandom = new byte[32];
            random.nextBytes(clientRandom);
            random.nextBytes(serverRandom);
            byte[] serverBody = DtlsHandshakePayloads.serverKey(local.publicKey(), clientRandom, serverRandom, identity);
            byte[] serverPoint = DtlsHandshakePayloads.readServerKey(serverBody, clientRandom, serverRandom, parsed);
            byte[] clientPoint = DtlsHandshakePayloads.readClientKey(DtlsHandshakePayloads.clientKey(peer.publicKey()));
            Check.isTrue(Arrays.equals(local.sharedSecret(clientPoint), peer.sharedSecret(serverPoint)), "matching ECDHE premaster");
            DtlsHandshakePayloads.readCertificateRequest(DtlsHandshakePayloads.certificateRequest(), DtlsHello.ECDSA_SHA256);
            byte[] verify = DtlsHandshakePayloads.certificateVerify(serverBody, identity);
            DtlsHandshakePayloads.readCertificateVerify(verify, serverBody, parsed);
            serverRandom[0] ^= 1;
            try {
                DtlsHandshakePayloads.readServerKey(serverBody, clientRandom, serverRandom, parsed);
                throw new AssertionError("changed ServerHello random did not invalidate the server key proof");
            } catch (Tls13Exception expected) {
                Check.equal(Tls13Exception.DECRYPT_ERROR, expected.alert(), "randoms bound to key exchange");
            }
        } finally {
            identity.close();
            local.destroy();
            peer.destroy();
        }
    }

    /** Rejects empty certificate lists and invalid encoded curve points. / 빈 인증서 목록과 잘못된 인코딩 곡선 점을 거부한다.
     * @throws Exception on unexpected validation failure / 예상치 못한 검증 실패 시 */
    public void testInvalidCertificateListAndPoint() throws Exception {
        try {
            DtlsHandshakePayloads.readCertificates(new byte[] { 0, 0, 0 });
            throw new AssertionError("missing DTLS certificate accepted");
        } catch (Tls13Exception expected) {
            Check.equal(Tls13Exception.BAD_CERTIFICATE, expected.alert(), "mutual DTLS requires a certificate");
        }
        try {
            DtlsHandshakePayloads.readClientKey(new byte[] { 3, 4, 0, 0 });
            throw new AssertionError("invalid P-256 point accepted");
        } catch (Tls13Exception expected) {
            Check.equal(Tls13Exception.ILLEGAL_PARAMETER, expected.alert(), "invalid point rejected");
        }
    }

    /** Verifies an unsupported ServerHello produces the selected alert. / 미지원 ServerHello가 지정한 경보를 내는지 검증한다.
     * @param body invalid ServerHello body / 잘못된 ServerHello 본문
     * @param alert expected protocol alert / 기대 프로토콜 경보
     * @throws Exception when parsing differs from the expected result / 파싱 결과가 기대와 다를 때 */
    private static void rejectsHello(byte[] body, int alert) throws Exception {
        try {
            DtlsHello.read(body, false);
            throw new AssertionError("incompatible ServerHello was accepted");
        } catch (Tls13Exception expected) {
            Check.equal(alert, expected.alert(), "Hello alert");
        }
    }
}
