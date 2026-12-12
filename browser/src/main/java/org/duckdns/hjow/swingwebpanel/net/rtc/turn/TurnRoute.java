package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnWire.PeerDatagram;

/** Sends and receives TURN relay data on the ICE generation's shared UDP socket. / ICE 세대의 공유 UDP 소켓에서 TURN 릴레이를 송수신한다. */
public final class TurnRoute {
    /** Maximum pause between control service ticks while allocating. / 할당 중 제어 처리 사이의 최대 대기. */
    private static final int TICK_MS = 50;
    /** Buffer sufficient for full UDP datagrams. / 전체 UDP 데이터그램을 받을 수 있는 버퍼 크기. */
    private static final int DATAGRAM_SIZE = 65535;

    /** Base UDP socket owned by the caller. / 호출자가 소유하는 기반 UDP 소켓. */
    private final DatagramSocket socket;
    /** Relay allocation, permissions and timers. / 릴레이 할당, 권한과 타이머. */
    private final TurnAllocation allocation;

    /** Captures the socket and its authenticated TURN state. / 소켓과 인증한 TURN 상태를 확보한다.
     * @param socket generation's open UDP socket / 세대의 열린 UDP 소켓
     * @param allocation state for the negotiated TURN server / 협상 TURN 서버 상태 */
    private TurnRoute(DatagramSocket socket, TurnAllocation allocation) {
        this.socket = socket;
        this.allocation = allocation;
    }

    /** Gathers one UDP relay while the caller owns the sole socket reader off the document thread. / 호출자가 문서 스레드 밖에서 소켓 수신을 독점한 동안 UDP 릴레이 하나를 수집한다.
     * @param socket unconnected, bound UDP socket / 연결되지 않은 바인딩 UDP 소켓
     * @param server resolved TURN server endpoint / 해석한 TURN 서버 끝점
     * @param username long-term username / 장기 인증 사용자 이름
     * @param password long-term password / 장기 인증 비밀번호
     * @param ipv6 whether to request an IPv6 relay / IPv6 릴레이를 요청할지 여부
     * @param random cryptographically secure random generator / 암호학적으로 안전한 난수 생성기
     * @return authenticated relay using the same socket / 같은 소켓을 쓰는 인증 릴레이
     * @throws IOException if authentication, allocation or the socket fails / 인증, 할당 또는 소켓에 실패할 때 */
    public static TurnRoute gather(DatagramSocket socket, InetSocketAddress server, String username, String password,
            boolean ipv6, SecureRandom random) throws IOException {
        if (socket.isConnected() || !socket.isBound()) {
            throw new IllegalArgumentException("TURN needs a bound unconnected datagram socket");
        }
        int previousTimeout = socket.getSoTimeout();
        TurnRoute route = new TurnRoute(socket, new TurnAllocation(server, username, password, ipv6, random, System.nanoTime()));
        boolean success = false;
        try {
            socket.setSoTimeout(TICK_MS);
            byte[] bytes = new byte[DATAGRAM_SIZE];
            DatagramPacket input = new DatagramPacket(bytes, bytes.length);
            while (route.relayed() == null) { // 짧은 수신 주기마다 기한과 재전송을 처리한다.
                if (Thread.currentThread().isInterrupted()) {
                    throw new IOException("TURN gathering canceled");
                }
                route.tick();
                input.setLength(bytes.length);
                try {
                    socket.receive(input);
                    route.receive(input);
                } catch (SocketTimeoutException e) {
                    // 수신 대기가 끝나면 제어 트랜잭션을 다시 진행한다.
                }
            }
            success = true;
            return route;
        } finally {
            if (!success) {
                route.close();
            }
            if (!socket.isClosed()) {
                socket.setSoTimeout(previousTimeout);
            }
        }
    }

    /** Returns the TURN control endpoint used for packet demultiplexing. / 패킷 구분에 사용하는 TURN 제어 끝점을 반환한다.
     * @return numeric UDP server address / 숫자 UDP 서버 주소 */
    public InetSocketAddress server() {
        return allocation.server();
    }

    /** Returns the active relay endpoint advertised to peers. / 피어에게 알리는 활성 릴레이 끝점을 반환한다.
     * @return peer endpoint or null after expiry and closure / 피어 끝점. 만료하거나 닫혔으면 null */
    public synchronized InetSocketAddress relayed() {
        return allocation.relayed(System.nanoTime());
    }

    /** Returns the address observed by the server for the local socket. / 서버가 로컬 소켓에서 관측한 주소를 반환한다.
     * @return observed local endpoint or null after expiry and closure / 관측 로컬 끝점. 만료하거나 닫혔으면 null */
    public synchronized InetSocketAddress mapped() {
        return allocation.mapped(System.nanoTime());
    }

    /** Sends any pending allocation or permission control datagram. / 대기 중인 할당 또는 권한 제어 데이터그램을 보낸다.
     * @throws IOException if the socket or allocation fails / 소켓 또는 할당 실패 시 */
    public synchronized void tick() throws IOException {
        sendControl(allocation.poll(System.nanoTime()));
    }

    /** Relays a packet, or starts a permission request if it cannot yet send. / 패킷을 릴레이하거나 아직 보낼 수 없다면 권한 요청을 시작한다.
     * @param wire payload of the UDP datagram / UDP 데이터그램의 페이로드
     * @param peer destination of the relayed datagram / 릴레이 데이터그램 목적지
     * @return true when the datagram was forwarded to the server / 데이터그램을 서버에 전달했으면 true
     * @throws IOException if the shared socket fails / 공유 소켓 실패 시 */
    public synchronized boolean send(byte[] wire, InetSocketAddress peer) throws IOException {
        byte[] outgoing = allocation.send(peer, wire, System.nanoTime());
        if (outgoing == null) {
            tick();
            return false;
        }
        sendControl(outgoing);
        return true;
    }

    /** Turns a server Data indication into a datagram with its logical peer source. / 서버의 Data 통지를 논리 피어 출처를 가진 데이터그램으로 바꾼다.
     * @param packet received raw UDP packet / 수신한 원시 UDP 패킷
     * @return peer datagram, or null for control or rejected data / 피어 데이터그램. 제어 또는 거부한 데이터면 null
     * @throws IOException if the initial allocation fails / 첫 할당 실패 시 */
    public synchronized DatagramPacket receive(DatagramPacket packet) throws IOException {
        if (!allocation.server().equals(packet.getSocketAddress())) {
            return null;
        }
        StunMessage response;
        try {
            response = StunMessage.parse(packet.getData(), packet.getOffset(), packet.getLength());
        } catch (IllegalArgumentException e) {
            return null;
        }
        PeerDatagram incoming = allocation.receive(allocation.server(), response, System.nanoTime());
        return incoming == null ? null : new DatagramPacket(incoming.data, incoming.data.length, incoming.source);
    }

    /** Ends the allocation and attempts authenticated deletion while leaving the base UDP socket open. / 기반 UDP 소켓을 연 채 할당을 끝내고 인증 삭제를 시도한다. */
    public synchronized void close() {
        byte[] deletion = allocation.close(System.nanoTime());
        try {
            sendControl(deletion);
        } catch (IOException e) {
            // 소켓을 이미 닫았으면 서버의 할당 만료에 맡긴다.
        }
    }

    /** Sends encoded controls and indications to the configured TURN server. / 인코딩한 제어 패킷과 통지를 설정 TURN 서버로 보낸다.
     * @param wire packet bytes, or null when idle / 패킷 바이트. 대기면 null
     * @throws IOException if the socket rejects the datagram / 소켓에서 데이터그램이 거부됐을 때 */
    private void sendControl(byte[] wire) throws IOException {
        if (wire != null) {
            socket.send(new DatagramPacket(wire, wire.length, allocation.server()));
        }
    }
}
