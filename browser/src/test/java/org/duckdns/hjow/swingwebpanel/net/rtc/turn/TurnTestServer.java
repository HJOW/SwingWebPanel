package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunAddress;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunIntegrity;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.Attribute;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;

/** Loopback fixture implementing just one authenticated TURN allocation. / 인증한 TURN 할당 하나를 제공하는 루프백 시험 장치. */
public final class TurnTestServer {
    /** Test-only username accepted by the fixture. / 시험 장치가 허용하는 시험 전용 사용자 이름. */
    public static final String USERNAME = "user";
    /** Test-only password accepted by the fixture. / 시험 장치가 허용하는 시험 전용 암호. */
    public static final String PASSWORD = "pass";
    /** Synthetic server realm. / 시험용 서버 인증 영역. */
    private static final String REALM = "turn-loopback";
    /** Synthetic server nonce. / 시험용 서버 nonce. */
    private static final String NONCE = "loopback-challenge";
    /** Listener for client control and Send indications. / 클라이언트 제어 및 Send 통지의 수신 소켓. */
    private final DatagramSocket clientSide;
    /** Relay socket facing the remote peer. / 원격 피어와 통신하는 릴레이 소켓. */
    private final DatagramSocket peerSide;
    /** Legacy TURN key derived independently for the test client. / 시험 클라이언트와 별개로 파생한 기존 TURN 키. */
    private final byte[] key;
    /** Latch set when the server authenticates a zero-lifetime Refresh. / 서버가 수명 0인 Refresh를 인증할 때 완료하는 래치. */
    private final CountDownLatch deleted = new CountDownLatch(1);
    /** Latch set for an authenticated attempt with the wrong credentials. / 잘못된 인증 정보가 포함된 요청을 받은 경우 완료하는 래치. */
    private final CountDownLatch rejected = new CountDownLatch(1);
    /** Last valid client source, confined to the fixture thread. / 시험 스레드에서만 쓰는 최근 유효 클라이언트 출처. */
    private InetSocketAddress client;
    /** Most recent authenticated Allocate source, visible to the test. / 시험에서 조회하는 최근 인증 Allocate 출발지. */
    private volatile InetSocketAddress latestAllocation;
    /** One permitted test peer IP, confined to the fixture thread. / 시험 스레드에서만 쓰는 권한을 부여한 시험 피어 IP 하나. */
    private InetAddress permission;

    /** Binds two distinct IPv4 UDP loopback endpoints and starts serving. / 서로 다른 IPv4 UDP 루프백 끝점 두 개에 바인딩하여 응답을 시작한다.
     * @throws IOException if local ports cannot be bound / 로컬 포트에 바인딩할 수 없을 때 */
    public TurnTestServer() throws IOException {
        this(InetAddress.getByName("127.0.0.1"));
    }

    /** Binds the fixture to a local interface shared with a browser peer. / 브라우저 피어와 공유할 로컬 인터페이스에 시험 장치를 바인딩한다.
     * @param local local address to bind / 바인딩할 로컬 주소
     * @throws IOException if local ports cannot be bound / 로컬 포트에 바인딩할 수 없을 때 */
    public TurnTestServer(InetAddress local) throws IOException {
        try {
            key = MessageDigest.getInstance("MD5").digest((USERNAME + ":" + REALM + ":" + PASSWORD).getBytes(TurnProfile.UTF8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 unavailable for the turn loopback fixture", e);
        }
        clientSide = new DatagramSocket(new InetSocketAddress(local, 0));
        try {
            peerSide = new DatagramSocket(new InetSocketAddress(local, 0));
        } catch (IOException e) {
            clientSide.close();
            throw e;
        }
        Thread worker = new Thread(new Runnable() {
            public void run() {
                serve();
            }
        }, "test-turn-loopback-server");
        worker.setDaemon(true);
        worker.start();
    }

    /** Returns the fixture's TURN server endpoint. / 시험 장치의 TURN 서버 끝점을 반환한다.
     * @return server UDP endpoint / 서버 UDP 끝점 */
    public InetSocketAddress address() {
        return (InetSocketAddress) clientSide.getLocalSocketAddress();
    }

    /** Returns the separate peer-facing relay endpoint. / 피어와 통신하는 별도 릴레이 끝점을 반환한다.
     * @return peer-facing UDP address / 피어 측 UDP 주소 */
    public InetSocketAddress relayed() {
        return (InetSocketAddress) peerSide.getLocalSocketAddress();
    }

    /** Waits for an authenticated client deletion. / 인증한 클라이언트 삭제 요청을 기다린다.
     * @return true if deletion arrived within two seconds / 2초 이내에 삭제 요청이 도착하면 true
     * @throws InterruptedException if the fixture runner was interrupted / 시험 실행 스레드가 중단되면 */
    public boolean awaitDeletion() throws InterruptedException {
        return deleted.await(2, TimeUnit.SECONDS);
    }

    /** Checks whether an authentication attempt was rejected. / 인증 시도가 거부됐는지 확인한다.
     * @return whether a signed request with a wrong key arrived / 잘못된 키로 서명한 요청의 수신 여부 */
    public boolean rejectedAuthentication() {
        return rejected.getCount() == 0;
    }

    /** Returns the source of the latest authenticated Allocate. / 최근 인증 Allocate의 출발지를 반환한다.
     * @return source endpoint when one was observed / 관측한 할당이 있으면 출발지 끝점 */
    public InetSocketAddress latestAllocation() {
        return latestAllocation;
    }

    /** Closes the independent server sockets. / 독립 서버 소켓들을 닫는다. */
    public void close() {
        clientSide.close();
        peerSide.close();
    }

    /** Alternates the two loopback receive queues on one fixture thread. / 시험 스레드 하나에서 두 루프백 수신 큐를 번갈아 서비스한다. */
    private void serve() {
        try {
            clientSide.setSoTimeout(15);
            peerSide.setSoTimeout(15);
            byte[] bytes = new byte[65535];
            DatagramPacket packet = new DatagramPacket(bytes, bytes.length);
            while (!clientSide.isClosed() && !peerSide.isClosed()) { // 제어와 피어용 소켓은 따로 수신한다.
                if (read(clientSide, packet)) {
                    handleClient(packet);
                }
                if (read(peerSide, packet) && client != null && packet.getAddress().equals(permission)) {
                    byte[] id = new byte[StunMessage.TRANSACTION_ID_SIZE];
                    byte[] payload = new byte[packet.getLength()];
                    System.arraycopy(bytes, packet.getOffset(), payload, 0, payload.length);
                    StunMessage.Builder data = new StunMessage.Builder(7, MessageClass.INDICATION, id)
                            .add(0x0012, StunAddress.encodeXor((InetSocketAddress) packet.getSocketAddress(), id)).add(0x0013, payload);
                    send(clientSide, data.encode(), client);
                }
            }
        } catch (IOException e) {
            close();
        }
    }

    /** Handles TURN messages sent to the control listener. / 제어 소켓에 보낸 TURN 메시지를 처리한다.
     * @param packet client UDP datagram / 클라이언트 UDP 데이터그램
     * @throws IOException on socket error / 소켓 오류 시 */
    private void handleClient(DatagramPacket packet) throws IOException {
        StunMessage request;
        try {
            request = StunMessage.parse(packet.getData(), packet.getOffset(), packet.getLength());
        } catch (IllegalArgumentException e) {
            return;
        }
        InetSocketAddress source = (InetSocketAddress) packet.getSocketAddress();
        byte[] id = request.getTransactionId();
        if (request.getMethod() == 6 && request.getMessageClass() == MessageClass.INDICATION && source.equals(client) && permission != null) {
            Attribute payload = request.getAttribute(0x0013);
            Attribute address = request.getAttribute(0x0012);
            if (payload != null && address != null) {
                InetSocketAddress target = StunAddress.decodeXor(address.getValue(), id);
                if (permission.equals(target.getAddress())) {
                    send(peerSide, payload.getValue(), target);
                }
            }
            return;
        }
        if (request.getMessageClass() != MessageClass.REQUEST) {
            return;
        }
        if (!StunIntegrity.verifyIntegrity(request, key)) {
            if (request.getAttribute(0x0006) != null) {
                rejected.countDown();
            }
            StunMessage.Builder challenge = new StunMessage.Builder(request.getMethod(), MessageClass.ERROR_RESPONSE, id)
                    .add(0x0009, new byte[] { 0, 0, 4, 1 }).add(0x0014, REALM.getBytes(TurnProfile.UTF8))
                    .add(0x0015, NONCE.getBytes(TurnProfile.UTF8));
            send(clientSide, challenge.encode(), source);
            return;
        }
        StunMessage.Builder success = new StunMessage.Builder(request.getMethod(), MessageClass.SUCCESS_RESPONSE, id);
        switch (request.getMethod()) {
        case 3:
            client = source;
            latestAllocation = source;
            success.add(0x0016, StunAddress.encodeXor(relayed(), id)).add(0x0020, StunAddress.encodeXor(client, id))
                    .add(0x000d, ByteBuffer.allocate(4).putInt(600).array());
            break;
        case 8:
            if (!source.equals(client)) {
                return;
            }
            Attribute target = StunIntegrity.authenticatedAttribute(request, 0x0012);
            if (target == null) {
                return;
            }
            permission = StunAddress.decodeXor(target.getValue(), id).getAddress();
            break;
        case 4:
            if (!source.equals(client)) {
                return;
            }
            Attribute lifetime = StunIntegrity.authenticatedAttribute(request, 0x000d);
            if (lifetime == null) {
                return;
            }
            success.add(0x000d, lifetime.getValue());
            if (ByteBuffer.wrap(lifetime.getValue()).getInt() == 0) {
                client = null;
                permission = null;
                deleted.countDown();
            }
            break;
        default:
            return;
        }
        send(clientSide, StunIntegrity.encode(success, key, true), source);
    }

    /** Reads one packet without blocking the other receive queue indefinitely. / 다른 수신 큐를 계속 막지 않고 패킷 하나를 읽는다.
     * @param socket fixture receive endpoint / 시험 수신 끝점
     * @param packet reusable UDP packet / 다시 쓰는 UDP 패킷
     * @return true if the socket received a datagram / 소켓으로 데이터그램을 받았으면 true
     * @throws IOException on socket error / 소켓 오류 시 */
    private static boolean read(DatagramSocket socket, DatagramPacket packet) throws IOException {
        packet.setLength(packet.getData().length);
        try {
            socket.receive(packet);
            return true;
        } catch (SocketTimeoutException e) {
            return false;
        }
    }

    /** Sends exact payload bytes to a test endpoint on the same local address. / 같은 로컬 주소의 시험 끝점에 정확한 페이로드 바이트를 보낸다.
     * @param socket fixture send endpoint / 시험 송신 끝점
     * @param wire payload bytes / 페이로드 바이트
     * @param destination expected local endpoint / 예상 로컬 끝점
     * @throws IOException on socket error / 소켓 오류 시 */
    private static void send(DatagramSocket socket, byte[] wire, InetSocketAddress destination) throws IOException {
        if (destination.getAddress().equals(socket.getLocalAddress())) {
            socket.send(new DatagramPacket(wire, wire.length, destination));
        }
    }
}
