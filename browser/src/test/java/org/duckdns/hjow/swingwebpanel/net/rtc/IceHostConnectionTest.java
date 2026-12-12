package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.InetAddress;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceHostConnection.State;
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

    /** Exchanges ordinary and nomination checks over a given loopback address. / 주어진 루프백 주소에서 일반 검사와 지명 검사를 교환한다.
     * @param loopback local numeric loopback address / 로컬 숫자 루프백 주소
     * @throws Exception on socket or wait failure / 소켓 또는 대기에 실패했을 때 */
    private static void connected(InetAddress loopback) throws Exception {
        IceHostConnection left = new IceHostConnection(loopback, LEFT);
        try {
            IceHostConnection right = new IceHostConnection(loopback, RIGHT);
            try {
                Check.isFalse(left.getLocalAddress().equals(right.getLocalAddress()), "two actual UDP endpoints");
                Check.equal(null, left.getSelectedAddress(), "no pair before signaling");
                left.start(RIGHT, right.getLocalAddress(), true);
                right.start(LEFT, left.getLocalAddress(), false);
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
