package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies relay controls and peer datagrams on independent UDP sockets. / 독립 UDP 소켓에서 릴레이 제어와 피어 데이터그램을 검증한다. */
public final class TurnRouteTest {
    /** Uses a live local TURN allocation to relay data to and from a separate peer. / 실제 로컬 TURN 할당으로 별도 피어와 데이터를 교환한다.
     * @throws Exception if local allocation or traffic fails / 로컬 할당 또는 통신 실패 시 */
    public void testTwoWayDatagramsAndDeallocation() throws Exception {
        TurnTestServer server = new TurnTestServer();
        InetAddress loopback = server.address().getAddress();
        DatagramSocket client = new DatagramSocket(new InetSocketAddress(loopback, 0));
        DatagramSocket peer = new DatagramSocket(new InetSocketAddress(loopback, 0));
        TurnRoute route = null;
        try {
            client.setSoTimeout(2000);
            peer.setSoTimeout(2000);
            route = TurnRoute.gather(client, server.address(), TurnTestServer.USERNAME, TurnTestServer.PASSWORD, false, new SecureRandom());
            Check.equal(2000, client.getSoTimeout(), "allocation preserves the host reader timeout");
            Check.equal(server.relayed(), route.relayed(), "actual relay socket port is advertised");
            Check.equal(client.getLocalSocketAddress(), route.mapped(), "server sees the same source port as the base client");
            InetSocketAddress peerAddress = (InetSocketAddress) peer.getLocalSocketAddress();
            byte[] out = { 1, 4, 7 };
            Check.isFalse(route.send(out, peerAddress), "initial send starts but does not bypass permission");
            Check.equal(null, route.receive(receive(client)), "CreatePermission response is handled as control");
            Check.isTrue(route.send(out, peerAddress), "Send indication after granted permission");
            DatagramPacket fromRelay = receive(peer);
            Check.equal(server.relayed(), fromRelay.getSocketAddress(), "peer receives bytes from allocated server port");
            Check.isTrue(Arrays.equals(out, Arrays.copyOf(fromRelay.getData(), fromRelay.getLength())), "peer gets unpadded application bytes");
            byte[] back = { 6, 2, 0, 8, 9 };
            peer.send(new DatagramPacket(back, back.length, server.relayed()));
            DatagramPacket fromPeer = route.receive(receive(client));
            Check.equal(peerAddress, fromPeer.getSocketAddress(), "client receives a logical datagram from the actual peer");
            Check.isTrue(Arrays.equals(back, fromPeer.getData()), "client gets the full relay data");
            route.close();
            Check.isTrue(server.awaitDeletion(), "live server authenticates the client's zero-lifetime Refresh");
            Check.isFalse(client.isClosed(), "TURN frees the allocation without closing the ICE socket");
            Check.equal(null, route.relayed(), "closed route has no candidate");
        } finally {
            if (route != null) {
                route.close();
            }
            client.close();
            peer.close();
            server.close();
        }
    }

    /** Fails a wrong password while restoring the candidate socket for another route. / 잘못된 암호 인증에 실패한 뒤 다른 경로를 위해 후보 소켓을 복원한다.
     * @throws Exception if the fixture cannot open or recover / 시험 장치를 열거나 복구할 수 없을 때 */
    public void testWrongCredentialLeavesBaseSocketAvailable() throws Exception {
        TurnTestServer server = new TurnTestServer();
        DatagramSocket client = new DatagramSocket(new InetSocketAddress(server.address().getAddress(), 0));
        try {
            client.setSoTimeout(700);
            try {
                TurnRoute.gather(client, server.address(), TurnTestServer.USERNAME, "wrong", false, new SecureRandom());
                throw new AssertionError("Incorrect TURN password accepted");
            } catch (IOException expected) {
                Check.isTrue(expected.getMessage().contains("401"), "TURN authentication error reported");
            }
            Check.equal(700, client.getSoTimeout(), "failed route restores reader timeout");
            TurnRoute route = TurnRoute.gather(client, server.address(), TurnTestServer.USERNAME, TurnTestServer.PASSWORD, false, new SecureRandom());
            try {
                Check.equal(server.relayed(), route.relayed(), "same open base socket can gather a valid relay");
            } finally {
                route.close();
            }
        } finally {
            client.close();
            server.close();
        }
    }

    /** Reads one local datagram and preserves its source. / 출처를 보존하여 로컬 데이터그램 하나를 읽는다.
     * @param socket receiving endpoint / 수신 끝점
     * @return UDP datagram / UDP 데이터그램
     * @throws IOException on timeout or socket error / 시간 초과 또는 소켓 오류 시 */
    private static DatagramPacket receive(DatagramSocket socket) throws IOException {
        byte[] buffer = new byte[1024];
        DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
        socket.receive(packet);
        return packet;
    }
}
