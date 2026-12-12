package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceHostConnection.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunAddress;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks server address gathering with real UDP and no external service. / 외부 서비스 없이 실제 UDP로 서버 주소 수집을 확인한다. */
public final class IceStunGatheringTest {
    /** Local peer's test credentials. / 로컬 피어의 시험 인증 정보. */
    private static final IceCredentials LEFT = new IceCredentials("left01", "abcdefghijklmnopqrstuvwx");
    /** Remote peer's test credentials. / 원격 피어의 시험 인증 정보. */
    private static final IceCredentials RIGHT = new IceCredentials("right02", "ZYXWVUTSRQPONMLKJIHGFEDC");

    /** Tests a dropped request, forged source, mapped address and reuse of the host socket. / 유실한 요청, 위조 출처, 매핑 주소와 호스트 소켓 재사용을 시험한다.
     * @throws Exception on socket, wait or assertion failure / 소켓이나 대기 또는 단언 실패 시 */
    public void testGatherRetriesOnHostSocketAndLeavesItUsable() throws Exception {
        InetAddress ip = InetAddress.getByName("127.0.0.1");
        IceHostConnection candidate = new IceHostConnection(ip, LEFT);
        DatagramSocket server = new DatagramSocket(new InetSocketAddress(ip, 0));
        DatagramSocket other = new DatagramSocket(new InetSocketAddress(ip, 0));
        IceHostConnection peer = new IceHostConnection(ip, RIGHT);
        try {
            server.setSoTimeout(2000);
            FutureTask<InetSocketAddress> task = gather(candidate, server, 3500);
            DatagramPacket first = receive(server);
            Check.equal(candidate.getLocalAddress(), first.getSocketAddress(), "gather probe uses the advertised host port");
            StunMessage request = StunMessage.parse(first.getData(), first.getOffset(), first.getLength());
            Check.equal(0, request.getAttributes().size(), "there are no peer credentials in discovery");
            InetSocketAddress mapped = new InetSocketAddress("192.0.2.34", 41000);
            byte[] response = new StunMessage.Builder(StunMessage.BINDING, MessageClass.SUCCESS_RESPONSE, request.getTransactionId())
                    .add(StunAddress.XOR_MAPPED_ADDRESS, StunAddress.encodeXor(mapped, request.getTransactionId())).encode();
            other.send(new DatagramPacket(response, response.length, first.getSocketAddress()));
            DatagramPacket retry = receive(server);
            Check.equal(first.getSocketAddress(), retry.getSocketAddress(), "retry uses the same socket");
            Check.isTrue(Arrays.equals(first.getData(), retry.getData()), "same Binding identifier and bytes on retry");
            server.send(new DatagramPacket(response, response.length, retry.getSocketAddress()));
            Check.equal(mapped, task.get(2, TimeUnit.SECONDS), "the configured server supplies the mapping");
            candidate.start(RIGHT, peer.getLocalAddress(), true);
            peer.start(LEFT, candidate.getLocalAddress(), false);
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
            while (peer.getState() != State.CONNECTED && System.nanoTime() - end < 0) { // 실제 검사와 지명을 마칠 때까지 기다린다.
                Thread.sleep(15);
            }
            Check.equal(State.CONNECTED, peer.getState(), "gathering leaves the same host candidate able to nominate");
            Check.equal(first.getSocketAddress(), peer.getSelectedAddress(), "selected host address is the one probed before ICE");
        } finally {
            candidate.close();
            peer.close();
            other.close();
            server.close();
        }
    }

    /** Verifies timeout does not release the socket and closing interrupts a pending lookup. / 시간 초과 뒤 소켓이 남고 종료가 대기 중 조회를 중단하는지 검증한다.
     * @throws Exception on socket, wait or assertion failure / 소켓이나 대기 또는 단언 실패 시 */
    public void testTimeoutAndCloseReleaseGatheringReader() throws Exception {
        InetAddress ip = InetAddress.getByName("127.0.0.1");
        IceHostConnection candidate = new IceHostConnection(ip, LEFT);
        DatagramSocket server = new DatagramSocket(new InetSocketAddress(ip, 0));
        DatagramSocket pending = new DatagramSocket(new InetSocketAddress(ip, 0));
        try {
            server.setSoTimeout(2000);
            pending.setSoTimeout(2000);
            InetSocketAddress bound = candidate.getLocalAddress();
            FutureTask<InetSocketAddress> timed = gather(candidate, server, 160);
            receive(server);
            try {
                timed.get(2, TimeUnit.SECONDS);
                throw new AssertionError("Silent server supplied an address");
            } catch (ExecutionException e) {
                Check.isTrue(e.getCause() instanceof SocketTimeoutException, "gathering deadline");
            }
            Check.equal(State.NEW, candidate.getState(), "host remains available after a gathering timeout");
            // 첫 조회의 큐와 구분해 두 번째 조회가 실제 수신을 소유한 뒤에 검사를 시도한다.
            FutureTask<InetSocketAddress> ongoing = gather(candidate, pending, 3500);
            Check.equal(bound, receive(pending).getSocketAddress(), "new transaction reuses the bound port");
            try {
                candidate.start(RIGHT, (InetSocketAddress) server.getLocalSocketAddress(), true);
                throw new AssertionError("ICE check started while gathering owns receive");
            } catch (IllegalStateException expected) {
                Check.equal(State.NEW, candidate.getState(), "gathering retains reader ownership");
            }
            candidate.close();
            try {
                ongoing.get(1, TimeUnit.SECONDS);
                throw new AssertionError("Closed socket finished gathering");
            } catch (ExecutionException e) {
                Check.isTrue(e.getCause() instanceof IOException, "closure wakes the receiver");
            }
            DatagramSocket released = new DatagramSocket(bound);
            released.close();
        } finally {
            candidate.close();
            server.close();
            pending.close();
        }
    }

    /** Starts one lookup on a dedicated non-Swing thread. / Swing 이외의 전용 스레드에서 조회 하나를 시작한다.
     * @param candidate local connection / 로컬 연결
     * @param server fixture socket / 시험 서버 소켓
     * @param timeoutMs gathering deadline / 수집 기한
     * @return running task / 실행 중인 작업 */
    private static FutureTask<InetSocketAddress> gather(final IceHostConnection candidate, DatagramSocket server, final int timeoutMs) {
        final InetSocketAddress endpoint = (InetSocketAddress) server.getLocalSocketAddress();
        FutureTask<InetSocketAddress> task = new FutureTask<InetSocketAddress>(new Callable<InetSocketAddress>() {
            public InetSocketAddress call() throws IOException {
                return candidate.gatherServerReflexive(endpoint, timeoutMs);
            }
        });
        Thread worker = new Thread(task, "stun-test-gathering");
        worker.setDaemon(true);
        worker.start();
        return task;
    }

    /** Reads one request with its actual source. / 실제 출처가 있는 요청 하나를 읽는다.
     * @param socket fixture server / 시험 서버
     * @return request and its address / 요청과 그 주소
     * @throws IOException on wait or socket failure / 대기 또는 소켓 실패 시 */
    private static DatagramPacket receive(DatagramSocket socket) throws IOException {
        byte[] wire = new byte[256];
        DatagramPacket packet = new DatagramPacket(wire, wire.length);
        socket.receive(packet);
        return packet;
    }
}
