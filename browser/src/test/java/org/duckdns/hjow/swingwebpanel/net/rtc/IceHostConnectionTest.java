package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceHostConnection.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises actual loopback ICE transactions on two distinct sockets. / 별도 소켓 두 개에서 실제 ICE 루프백 트랜잭션을 시험한다. */
public final class IceHostConnectionTest {
    /** Offerer's test-only credentials. / 시험용 제안 측 인증 정보. */
    private static final IceCredentials LEFT = new IceCredentials("left01", "abcdefghijklmnopqrstuvwx");
    /** Answerer's test-only credentials. / 시험용 응답 측 인증 정보. */
    private static final IceCredentials RIGHT = new IceCredentials("right02", "ZYXWVUTSRQPONMLKJIHGFEDC");

    /** Creates the suite. / 시험 모음을 만든다. */
    public IceHostConnectionTest() {
    }

    /** Nominates a validated pair across two IPv4 hosts. / IPv4 호스트 두 개의 확인한 쌍을 지명한다.
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    public void testIpv4OrdinaryChecksAndRegularNomination() throws Exception {
        connected(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }));
    }

    /** Nominates a validated pair across two IPv6 hosts. / IPv6 호스트 두 개의 확인한 쌍을 지명한다.
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    public void testIpv6OrdinaryChecksAndRegularNomination() throws Exception {
        byte[] address = new byte[16];
        address[15] = 1;
        connected(InetAddress.getByAddress(address));
    }

    /** Resolves a collision between two controlling agents. / 두 제어 에이전트의 역할 충돌을 해소한다.
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    public void testBothCandidatesStartControlling() throws Exception {
        connected(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }), true, true);
    }

    /** Resolves a collision between two controlled agents. / 두 피제어 에이전트의 역할 충돌을 해소한다.
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    public void testBothCandidatesStartControlled() throws Exception {
        connected(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }), false, false);
    }

    /** A lower candidate that answers first does not preempt the higher candidate. / 먼저 응답한 낮은 후보가 높은 후보의 선택을 앞지르지 않는다.
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    public void testPreferredCandidateWinsDespiteEarlierLowReply() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        IceHostConnection left = new IceHostConnection(loopback, LEFT);
        IceHostConnection high = new IceHostConnection(loopback, RIGHT);
        IceHostConnection low = new IceHostConnection(loopback, RIGHT);
        try {
            IceCandidate preferred = IceCandidate.parse("pref 1 udp 300 127.0.0.1 " + high.getLocalAddress().getPort() + " typ host");
            IceCandidate alternate = IceCandidate.parse("next 1 udp 200 127.0.0.1 " + low.getLocalAddress().getPort() + " typ host");
            IceHostChecklist checklist = new IceHostChecklist(left.getLocalCandidate(), Arrays.asList(alternate, preferred), true);
            left.start(RIGHT, checklist, true, false);
            low.start(LEFT, left.getLocalAddress(), false);
            Thread.sleep(200);
            Check.equal(null, left.getSelectedAddress(), "does not nominate low candidate ahead of live higher-priority check");
            high.start(LEFT, left.getLocalAddress(), false);
            await(left, State.CONNECTED, 5000);
            await(high, State.CONNECTED, 5000);
            Check.equal(high.getLocalAddress(), left.getSelectedAddress(), "highest validated candidate won");
            Check.equal(null, low.getSelectedAddress(), "alternate never nominated");
        } finally {
            low.close();
            high.close();
            left.close();
        }
    }

    /** Learns a private host candidate only after validating its first Binding request. / 첫 Binding 요청을 검증한 뒤에만 비공개 호스트 후보를 학습한다.
     * @throws Exception on unexpected socket or wait failure / 예상치 못한 소켓 또는 대기에 실패했을 때 */
    public void testAuthenticatedPeerReflexiveDiscovery() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        IceHostConnection left = new IceHostConnection(loopback, LEFT);
        try {
            IceHostConnection right = new IceHostConnection(loopback, RIGHT);
            try {
                right.startPeerReflexive(LEFT, false);
                DatagramSocket invalid = new DatagramSocket(new InetSocketAddress(loopback, 0));
                try {
                    invalid.setSoTimeout(150);
                    IceCredentials wrong = new IceCredentials(RIGHT.getUsernameFragment(), "passwordthatdoesnotmatch");
                    byte[] wire = IceBinding.request(new byte[StunMessage.TRANSACTION_ID_SIZE], LEFT, wrong, 99, true, 5, true);
                    invalid.send(new DatagramPacket(wire, wire.length, right.getLocalAddress()));
                    try {
                        receive(invalid);
                        throw new AssertionError("the unverified source received an ICE response");
                    } catch (SocketTimeoutException expected) {
                        Check.equal(null, right.getSelectedAddress(), "invalid checks do not nominate");
                    }
                } finally {
                    invalid.close();
                }
                left.start(RIGHT, right.getLocalAddress(), true);
                await(left, State.CONNECTED, 5000);
                await(right, State.CONNECTED, 5000);
                Check.equal(left.getLocalAddress(), right.getSelectedAddress(), "only genuine Binding identifies the peer");
            } finally {
                right.close();
            }
        } finally {
            left.close();
        }
    }

    /** Discards one local check and verifies a retry preserves the transaction. / 로컬 검사 하나를 버리고 재시도에서 트랜잭션이 유지되는지 검증한다.
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    public void testRetransmitsSameTransactionAfterDroppedRequest() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        IceHostConnection connection = new IceHostConnection(loopback, LEFT);
        try {
            DatagramSocket peer = new DatagramSocket(new InetSocketAddress(loopback, 0));
            try {
                peer.setSoTimeout(3000);
                connection.start(RIGHT, (InetSocketAddress) peer.getLocalSocketAddress(), true);
                StunMessage first = receive(peer);
                StunMessage repeat = receive(peer);
                Check.isTrue(Arrays.equals(first.getEncoded(), repeat.getEncoded()), "retransmitted bytes and transaction ID unchanged");
                IceBinding.Request regular = IceBinding.readRequest(repeat, RIGHT, LEFT);
                Check.isFalse(regular.isNominated(), "ordinary check before nomination");
                reply(peer, regular, connection.getLocalAddress());
                StunMessage nominated = receive(peer);
                Check.isFalse(Arrays.equals(first.getTransactionId(), nominated.getTransactionId()), "nomination gets a separate transaction");
                Check.equal(State.CHECKING, connection.getState(), "waits for the nomination response");
                IceBinding.Request useCandidate = IceBinding.readRequest(nominated, RIGHT, LEFT);
                Check.isTrue(useCandidate.isNominated(), "controlling agent nominates after ordinary success");
                reply(peer, useCandidate, connection.getLocalAddress());
                await(connection, State.CONNECTED, 3000);
                Check.equal(peer.getLocalSocketAddress(), connection.getSelectedAddress(), "successful after a lost check");
            } finally {
                peer.close();
            }
        } finally {
            connection.close();
        }
    }

    /** Confirms a nonresponding candidate fails and the locally chosen port is released. / 응답하지 않는 후보가 실패하고 로컬 배정 포트가 해제되는지 확인한다.
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    public void testTimeoutAndRelease() throws Exception {
        silentCandidate(false);
    }

    /** Confirms explicit close wins over in-flight work and releases its port. / 명시적 닫힘이 진행 중인 작업보다 우선하며 포트를 해제하는지 확인한다.
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    public void testCloseDuringCheckReleasesSocket() throws Exception {
        silentCandidate(true);
    }

    /** Receives one check from a socket on the loopback test link. / 루프백 시험 링크의 소켓에서 연결 검사 하나를 수신한다.
     * @param peer test responder / 시험 응답자
     * @return parsed STUN message / 해석한 STUN 메시지
     * @throws Exception on a read failure / 읽기에 실패했을 때 */
    private static StunMessage receive(DatagramSocket peer) throws Exception {
        byte[] buffer = new byte[256];
        DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
        peer.receive(packet);
        return StunMessage.parse(buffer, packet.getOffset(), packet.getLength());
    }

    /** Replies to one authenticated local test check. / 인증한 로컬 시험 검사 하나에 응답한다.
     * @param peer loopback responder / 루프백 응답자
     * @param request authenticated request / 인증한 요청
     * @param endpoint local requester / 로컬 요청자
     * @throws Exception on a send failure / 송신에 실패했을 때 */
    private static void reply(DatagramSocket peer, IceBinding.Request request, InetSocketAddress endpoint) throws Exception {
        byte[] bytes = IceBinding.success(request, RIGHT, endpoint);
        peer.send(new DatagramPacket(bytes, bytes.length, endpoint));
    }

    /** Keeps a real local peer silent to distinguish timeout from explicit closure. / 실제 로컬 피어의 응답을 보류해 시간 초과와 명시적 종료를 구분한다.
     * @param close whether to close before the deadline / 마감 전에 닫을지 여부
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    private static void silentCandidate(boolean close) throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        IceHostConnection connection = new IceHostConnection(loopback, LEFT, 900);
        try {
            DatagramSocket peer = new DatagramSocket(new InetSocketAddress(loopback, 0));
            try {
                peer.setSoTimeout(3000);
                InetSocketAddress local = connection.getLocalAddress();
                connection.start(RIGHT, (InetSocketAddress) peer.getLocalSocketAddress(), false);
                receive(peer);
                if (close) { // 응답하지 않은 연결 검사 진행 중에 명시적으로 닫는다.
                    connection.close();
                }
                await(connection, close ? State.CLOSED : State.FAILED, 3000);
                Check.equal(null, connection.getSelectedAddress(), "candidate was never nominated");
                DatagramSocket rebound = new DatagramSocket(local);
                try {
                    Check.equal(local.getPort(), rebound.getLocalPort(), "owned socket was released");
                } finally {
                    rebound.close();
                }
            } finally {
                peer.close();
            }
        } finally {
            connection.close();
        }
    }

    /** Exchanges ordinary and nomination checks over a given loopback address. / 주어진 루프백 주소에서 일반 검사와 지명 검사를 교환한다.
     * @param loopback local numeric loopback address / 로컬 숫자 루프백 주소
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    private static void connected(InetAddress loopback) throws Exception {
        connected(loopback, true, false);
    }

    /** Runs two sockets from the specified starting roles. / 지정한 시작 역할로 소켓 두 개를 실행한다.
     * @param loopback local loopback address / 로컬 루프백 주소
     * @param leftControlling initial role of the left endpoint / 왼쪽 끝점의 초기 역할
     * @param rightControlling initial role of the right endpoint / 오른쪽 끝점의 초기 역할
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    private static void connected(InetAddress loopback, boolean leftControlling, boolean rightControlling) throws Exception {
        IceHostConnection left = new IceHostConnection(loopback, LEFT);
        try {
            IceHostConnection right = new IceHostConnection(loopback, RIGHT);
            try {
                Check.isFalse(left.getLocalAddress().equals(right.getLocalAddress()), "two actual UDP endpoints");
                Check.equal(null, left.getSelectedAddress(), "no pair before signaling");
                left.start(RIGHT, right.getLocalAddress(), leftControlling);
                right.start(LEFT, left.getLocalAddress(), rightControlling);
                await(left, State.CONNECTED, 5000);
                await(right, State.CONNECTED, 5000);
                Check.equal(right.getLocalAddress(), left.getSelectedAddress(), "controlling side's nominated peer");
                Check.equal(left.getLocalAddress(), right.getSelectedAddress(), "controlled side's nominated peer");
            } finally {
                right.close();
            }
        } finally {
            left.close();
        }
        Check.equal(State.CLOSED, left.getState(), "closing selected association");
        Check.equal(null, left.getSelectedAddress(), "closed state has no candidate");
    }

    /** Waits briefly for a state published by a real network thread. / 실제 네트워크 스레드가 상태를 게시할 때까지 짧게 기다린다.
     * @param connection active host check / 활성 호스트 검사
     * @param expected expected connection state / 기대 연결 상태
     * @param timeoutMs maximum wait / 최대 대기 시간
     * @throws InterruptedException when the waiting test is interrupted / 대기 시험이 중단되면 */
    private static void await(IceHostConnection connection, State expected, long timeoutMs) throws InterruptedException {
        long started = System.nanoTime();
        while (connection.getState() != expected && System.nanoTime() - started < TimeUnit.MILLISECONDS.toNanos(timeoutMs)) {
            if (connection.getState() == State.FAILED || connection.getState() == State.CLOSED) { // 다시 살아나지 않는 상태에선 기다리지 않는다.
                break;
            }
            Thread.sleep(10);
        }
        Check.equal(expected, connection.getState(), "ICE host pair state");
    }
}
