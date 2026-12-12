package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunAddress;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunIntegrity;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises TURN request retries and challenges on real IPv4 loopback sockets. / 실제 IPv4 루프백 소켓에서 TURN 요청 재시도와 도전을 시험한다. */
public final class TurnTransactionTest {
    /** Builds an Allocate request independently of the negotiated credentials. / 협상 자격 증명과 별도로 Allocate 요청을 만든다. */
    private static final TurnTransaction.Request ALLOCATE = new TurnTransaction.Request() {
        /** Supplies a TURN IPv4 relay request. / TURN IPv4 릴레이 요청을 제공한다. */
        public StunMessage.Builder build(byte[] id) {
            return TurnWire.allocate(id, false);
        }
    };

    /** Drops the first request, challenges on 401 and 438, then authenticates the allocation result. / 첫 요청을 버리고 401과 438로 도전한 뒤 할당 결과를 인증한다.
     * @throws Exception for a failed loopback transaction / 루프백 트랜잭션 실패 시 */
    public void testUdpRetransmissionAndChallengeTransactions() throws Exception {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        DatagramSocket client = new DatagramSocket(new InetSocketAddress(loopback, 0));
        DatagramSocket server = new DatagramSocket(new InetSocketAddress(loopback, 0));
        DatagramSocket alternate = new DatagramSocket(new InetSocketAddress(loopback, 0));
        try {
            InetSocketAddress endpoint = (InetSocketAddress) server.getLocalSocketAddress();
            TurnAuthentication auth = new TurnAuthentication("user", "pass");
            TurnTransaction transaction = new TurnTransaction(endpoint, auth, 3, ALLOCATE, new SecureRandom(), 0, 5000);
            byte[] initial = transaction.poll(0);
            send(client, initial, endpoint);
            DatagramPacket first = receive(server);
            Check.equal(null, transaction.poll(ms(499)), "initial retransmit is paced");
            byte[] repeated = transaction.poll(ms(500));
            send(client, repeated, endpoint);
            DatagramPacket retry = receive(server);
            StunMessage original = parse(retry);
            Check.isTrue(Arrays.equals(initial, repeated), "dropped request is resent byte-for-byte");
            Check.equal(first.getSocketAddress(), retry.getSocketAddress(), "transaction keeps client tuple");
            byte[] challenge = error(original.getTransactionId(), 401, "first").encode();
            send(alternate, challenge, retry.getSocketAddress());
            consume(client, transaction, ms(510));
            Check.equal(null, transaction.poll(ms(510)), "same transaction ID from the wrong server is ignored");
            send(server, challenge, retry.getSocketAddress());
            consume(client, transaction, ms(520));
            send(client, transaction.poll(ms(520)), endpoint);
            DatagramPacket authenticated = receive(server);
            StunMessage signed = parse(authenticated);
            Check.isFalse(Arrays.equals(original.getTransactionId(), signed.getTransactionId()), "401 creates a new transaction ID");
            byte[] key = MessageDigest.getInstance("MD5").digest("user:realm:pass".getBytes("UTF-8"));
            Check.isTrue(StunIntegrity.verifyIntegrity(signed, key), "server can verify authenticated request");
            send(server, StunIntegrity.encode(error(signed.getTransactionId(), 438, "second"), key, true), authenticated.getSocketAddress());
            consume(client, transaction, ms(540));
            send(client, transaction.poll(ms(540)), endpoint);
            DatagramPacket renewed = receive(server);
            StunMessage finalRequest = parse(renewed);
            Check.isFalse(Arrays.equals(signed.getTransactionId(), finalRequest.getTransactionId()), "438 creates an independent transaction ID");
            Check.equal("second", new String(finalRequest.getAttribute(0x0015).getValue(), "UTF-8"), "reauthenticated request uses fresh nonce");
            byte[] oldResponse = StunIntegrity.encode(success(signed.getTransactionId()), key, true);
            send(server, oldResponse, renewed.getSocketAddress());
            consume(client, transaction, ms(550));
            byte[] unsignedSuccess = success(finalRequest.getTransactionId()).encode();
            send(server, unsignedSuccess, renewed.getSocketAddress());
            consume(client, transaction, ms(560));
            Check.equal(null, transaction.response(), "stale and unauthenticated Allocate success are ignored");
            send(server, StunIntegrity.encode(success(finalRequest.getTransactionId()), key, true), renewed.getSocketAddress());
            consume(client, transaction, ms(570));
            Check.equal(Long.valueOf(600), Long.valueOf(TurnWire.lifetime(auth.covered(transaction.response(), TurnWire.LIFETIME))),
                    "client reads signed allocation lifetime after valid UDP response");
        } finally {
            alternate.close();
            server.close();
            client.close();
        }
    }

    /** Tests terminal authentication rejection and the overall retry deadline. / 최종 인증 거부와 재시도의 전체 기한을 시험한다.
     * @throws Exception if the test inputs cannot be built / 시험 입력을 만들 수 없을 때 */
    public void testAuthenticationRejectionAndDeadline() throws Exception {
        InetSocketAddress server = new InetSocketAddress("127.0.0.1", 3478);
        TurnTransaction transaction = new TurnTransaction(server, new TurnAuthentication("user", "wrong"), 3, ALLOCATE, new SecureRandom(), 0, 1000);
        byte[] first = transaction.poll(0);
        StunMessage unauthenticated = StunMessage.parse(first, 0, first.length);
        byte[] response = error(unauthenticated.getTransactionId(), 401, "initial").encode();
        transaction.receive(server, StunMessage.parse(response, 0, response.length), ms(1));
        byte[] newRequest = transaction.poll(ms(1));
        StunMessage signed = StunMessage.parse(newRequest, 0, newRequest.length);
        byte[] rejected = error(signed.getTransactionId(), 401, "invalid").encode();
        try {
            transaction.receive(server, StunMessage.parse(rejected, 0, rejected.length), ms(2));
            throw new AssertionError("Repeated 401 accepted");
        } catch (IOException expected) {
            Check.isTrue(expected.getMessage().contains("401"), "rejected credentials surface the status");
        }
        TurnTransaction silent = new TurnTransaction(server, new TurnAuthentication("user", "pass"), 3, ALLOCATE, new SecureRandom(), 0, 300);
        Check.isTrue(silent.poll(0) != null, "starts a silent transaction");
        try {
            silent.poll(ms(300));
            throw new AssertionError("Expired timeout permits retry");
        } catch (SocketTimeoutException expected) {
            Check.equal(null, silent.response(), "timeout produces no result");
        }
    }

    /** Constructs an unauthenticated error with a server challenge. / 서버 도전이 있는 미인증 오류 작성기를 만든다.
     * @param id transaction identifier / 트랜잭션 식별자
     * @param status error code / 오류 코드
     * @param nonce new nonce from server / 서버의 새 nonce
     * @return error builder, optionally signed by the fixture / 시험에서 선택 서명을 할 오류 작성기 */
    private static StunMessage.Builder error(byte[] id, int status, String nonce) {
        return new StunMessage.Builder(3, MessageClass.ERROR_RESPONSE, id)
                .add(0x0009, new byte[] { 0, 0, (byte) (status / 100), (byte) (status % 100) })
                .add(0x0014, "realm".getBytes(TurnProfile.UTF8)).add(0x0015, nonce.getBytes(TurnProfile.UTF8));
    }

    /** Creates an Allocate success response fixture. / Allocate 성공 응답 시험 자료를 만든다.
     * @param id transaction identifier / 트랜잭션 식별자
     * @return fields before integrity encoding / 무결성을 붙이기 전 필드 */
    private static StunMessage.Builder success(byte[] id) {
        return new StunMessage.Builder(3, MessageClass.SUCCESS_RESPONSE, id)
                .add(0x000d, new byte[] { 0, 0, 2, 88 })
                .add(0x0016, StunAddress.encodeXor(new InetSocketAddress("192.0.2.3", 41000), id))
                .add(0x0020, StunAddress.encodeXor(new InetSocketAddress("192.0.2.4", 42000), id));
    }

    /** Sends one wire message to the configured UDP destination. / 설정한 UDP 목적지에 전송 메시지 하나를 보낸다.
     * @param socket sending socket / 송신 소켓
     * @param wire packet payload / 패킷 페이로드
     * @param destination packet destination / 패킷 목적지
     * @throws IOException on socket failure / 소켓 실패 시 */
    private static void send(DatagramSocket socket, byte[] wire, java.net.SocketAddress destination) throws IOException {
        socket.send(new DatagramPacket(wire, wire.length, destination));
    }

    /** Reads a UDP datagram and its source. / UDP 데이터그램과 출처를 읽는다.
     * @param socket receiving socket / 수신 소켓
     * @return received packet / 수신 패킷
     * @throws IOException on socket or wait failure / 소켓 또는 대기 실패 시 */
    private static DatagramPacket receive(DatagramSocket socket) throws IOException {
        socket.setSoTimeout(2000);
        byte[] bytes = new byte[1024];
        DatagramPacket packet = new DatagramPacket(bytes, bytes.length);
        socket.receive(packet);
        return packet;
    }

    /** Passes a real UDP response to the transaction engine. / 실제 UDP 응답을 트랜잭션 처리기에 전달한다.
     * @param socket client endpoint / 클라이언트 끝점
     * @param transaction active exchange / 진행 중인 교환
     * @param now monotonic fixture time / 시험용 단조 시각
     * @throws IOException on packet or TURN failure / 패킷 또는 TURN 실패 시 */
    private static void consume(DatagramSocket socket, TurnTransaction transaction, long now) throws IOException {
        DatagramPacket packet = receive(socket);
        transaction.receive((InetSocketAddress) packet.getSocketAddress(), parse(packet), now);
    }

    /** Parses the exact received extent. / 수신한 정확한 범위를 해석한다.
     * @param packet received packet / 수신 패킷
     * @return parsed STUN frame / 해석한 STUN 프레임 */
    private static StunMessage parse(DatagramPacket packet) {
        return StunMessage.parse(packet.getData(), packet.getOffset(), packet.getLength());
    }

    /** Converts fixture milliseconds to nanoseconds. / 시험 밀리초를 나노초로 변환한다.
     * @param value fixture milliseconds / 시험 밀리초
     * @return monotonic fixture time / 시험용 단조 시각 */
    private static long ms(long value) {
        return TimeUnit.MILLISECONDS.toNanos(value);
    }
}
