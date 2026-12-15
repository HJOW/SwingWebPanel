package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.crypto.HashAlg;
import org.duckdns.hjow.swingwebpanel.tls13.dtls.DtlsHandshakeSession.State;

/** Verifies the DTLS datagram adapter over real UDP and manually scheduled retransmissions. / 실제 UDP 및 수동 재전송 예약으로 DTLS 데이터그램 어댑터를 검증한다. */
public final class DtlsDatagramEndpointTest {
    /** Test monotonic clock origin for the loopback cycle. / 루프백 순환의 시험용 단조 시각 원점. */
    private static final long ORIGIN = 1000000000L;

    /** Creates the suite. / 시험 모음을 만든다. */
    public DtlsDatagramEndpointTest() {
    }

    /** Exchanges certificate-pinned DTLS application data through actual bound sockets. / 실제 바인딩된 소켓으로 인증서를 고정한 DTLS 응용 데이터를 교환한다.
     * @throws Exception on socket or handshake failure / 소켓 또는 핸드셰이크에 실패했을 때 */
    public void testActualUdpDatagramsAndProtectedClose() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        DatagramSocket clientSocket = new DatagramSocket(new InetSocketAddress(loopback, 0));
        DatagramSocket serverSocket = new DatagramSocket(new InetSocketAddress(loopback, 0));
        DtlsDatagramEndpoint client = new DtlsDatagramEndpoint();
        DtlsDatagramEndpoint server = new DtlsDatagramEndpoint();
        try {
            clientSocket.connect(serverSocket.getLocalSocketAddress());
            serverSocket.connect(clientSocket.getLocalSocketAddress());
            clientSocket.setSoTimeout(2000);
            serverSocket.setSoTimeout(2000);
            server.start(false, new byte[][] { client.getFingerprint() }, peerBinding(clientSocket), ORIGIN);
            byte[][] outbound = client.start(true, new byte[][] { server.getFingerprint() }, peerBinding(serverSocket), ORIGIN);
            outbound = send(clientSocket, serverSocket, server, outbound); // ClientHello와 쿠키 요청.
            outbound = send(serverSocket, clientSocket, client, outbound); // 쿠키가 있는 ClientHello.
            outbound = send(clientSocket, serverSocket, server, outbound); // 서버의 인증서 비행.
            outbound = send(serverSocket, clientSocket, client, outbound); // 클라이언트 인증서와 Finished.
            Check.equal(0, client.getRemoteCertificates().length, "the server certificate is private until Finished");
            outbound = send(clientSocket, serverSocket, server, outbound); // 서버 Finished.
            send(serverSocket, clientSocket, client, outbound);
            Check.equal(State.CONNECTED, client.getState(), "DTLS client connected over UDP");
            Check.equal(State.CONNECTED, server.getState(), "DTLS server connected over UDP");
            byte[][] chain = client.getRemoteCertificates();
            Check.equal(1, chain.length, "client records the server certificate");
            Check.isTrue(Arrays.equals(HashAlg.SHA256.digest(chain[0]), server.getFingerprint()), "server DER matches the SDP pin");
            Check.isTrue(Arrays.equals(HashAlg.SHA256.digest(server.getRemoteCertificates()[0]), client.getFingerprint()),
                    "client DER matches the SDP pin");
            chain[0][0] = 0;
            Check.isTrue(Arrays.equals(HashAlg.SHA256.digest(client.getRemoteCertificates()[0]), server.getFingerprint()),
                    "a caller cannot modify the recorded certificate");
            byte[] text = { 1, 0, 9, 8, 7 };
            send(clientSocket, serverSocket, server, new byte[][] { client.sendApplication(text) });
            Check.isTrue(Arrays.equals(text, server.drainApplication()[0]), "application data recovered at recipient");
            send(serverSocket, clientSocket, client, server.close());
            Check.equal(State.CLOSED, client.getState(), "protected closure over UDP");
        } finally {
            client.close();
            server.close();
            clientSocket.close();
            serverSocket.close();
        }
    }

    /** Verifies one-second initial retransmission, exponential interval and handshake expiration. / 1초 초기 재전송과 지수 간격, 핸드셰이크 만료를 검증한다.
     * @throws Exception on unexpected retransmission failure / 예상치 못한 재전송 오류 시 */
    public void testTimerRetriesAndExpires() throws Exception {
        DtlsDatagramEndpoint client = new DtlsDatagramEndpoint();
        try {
            byte[] initial = client.start(true, new byte[][] { new byte[32] }, new byte[] { 127, 0, 0, 1, 0, 1 }, ORIGIN)[0];
            Check.equal(0, client.tick(ORIGIN + TimeUnit.MILLISECONDS.toNanos(999)).length, "no early retransmission");
            byte[] retry = client.tick(ORIGIN + TimeUnit.SECONDS.toNanos(1))[0];
            DtlsRecord first = DtlsRecord.parseDatagram(initial, 0, initial.length).get(0);
            DtlsRecord second = DtlsRecord.parseDatagram(retry, 0, retry.length).get(0);
            Check.equal(Long.valueOf(first.getSequence() + 1), Long.valueOf(second.getSequence()), "timer allocates fresh record sequence");
            Check.isTrue(Arrays.equals(first.getFragment(), second.getFragment()), "timer keeps the handshake message");
            Check.equal(0, client.tick(ORIGIN + TimeUnit.SECONDS.toNanos(2)).length, "second interval doubled");
            Check.equal(1, client.tick(ORIGIN + TimeUnit.SECONDS.toNanos(3)).length, "second retry after three total seconds");
            try {
                client.tick(ORIGIN + TimeUnit.SECONDS.toNanos(60));
                throw new AssertionError("unresponsive DTLS peer remained handshaking");
            } catch (Tls13Exception expected) {
                Check.equal(State.FAILED, client.getState(), "timeout releases failed association");
            }
        } finally {
            client.close();
        }
    }

    /** Encodes this test transport's remote identity bytes. / 이 시험 전송의 원격 식별자 바이트를 인코딩한다.
     * @param peer target socket / 대상 소켓
     * @return address-and-port bytes / 주소와 포트 바이트 */
    private static byte[] peerBinding(DatagramSocket peer) {
        return ByteBuffer.allocate(6).put(peer.getLocalAddress().getAddress()).putShort((short) peer.getLocalPort()).array();
    }

    /** Exchanges a flight through two actual UDP socket endpoints. / 실제 UDP 소켓 끝점 두 개로 메시지 묶음을 교환한다.
     * @param source sending socket / 송신 소켓
     * @param destination receiving socket / 수신 소켓
     * @param endpoint receiving DTLS session / 수신 DTLS 세션
     * @param flight outgoing DTLS datagrams / 송신 DTLS 데이터그램
     * @return output collected from the receiving endpoint / 수신 끝점에서 모은 출력
     * @throws Exception on socket or protocol error / 소켓 또는 프로토콜 오류 시 */
    private static byte[][] send(DatagramSocket source, DatagramSocket destination, DtlsDatagramEndpoint endpoint, byte[][] flight)
            throws Exception {
        List<byte[]> output = new ArrayList<byte[]>();
        byte[] buffer = new byte[2048];
        for (byte[] wire : flight) { // 실제 UDP 경계를 유지해 한 데이터그램씩 송신하고 수신한다.
            source.send(new DatagramPacket(wire, wire.length));
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            destination.receive(packet);
            byte[][] response = endpoint.receive(Arrays.copyOf(buffer, packet.getLength()), ORIGIN, System.currentTimeMillis());
            output.addAll(Arrays.asList(response));
        }
        return output.toArray(new byte[output.size()][]);
    }
}
