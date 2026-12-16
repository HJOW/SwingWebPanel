package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.net.BindException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Utilities for testing the release of UDP endpoints.
 * <p>
 * UDP 끝점의 해제를 시험하는 도우미이다.
 */
public final class UdpTestSupport {
    /** Prevents instantiation. 인스턴스 생성을 막는다. */
    private UdpTestSupport() {
    }

    /**
     * Checks that an endpoint becomes available within one second. A receive operation can briefly retain a closed socket.
     * <p>
     * 끝점을 1초 안에 다시 사용할 수 있는지 검사한다. 수신 작업이 닫힌 소켓을 잠시 유지할 수 있다.
     *
     * @param address endpoint to bind / 바인딩할 끝점
     * @throws IOException if the endpoint remains occupied or binding fails / 끝점이 계속 점유되거나 바인딩에 실패한 경우
     * @throws InterruptedException if the waiting thread is interrupted / 대기 스레드가 중단된 경우
     */
    public static void assertReleased(InetSocketAddress address) throws IOException, InterruptedException {
        long start = System.nanoTime();
        // 수신 스레드가 닫힌 소켓을 놓을 시간을 주되, 계속 점유된 포트는 실패시킨다.
        for (;;) {
            try {
                DatagramSocket rebound = new DatagramSocket(address);
                try {
                    Check.equal(address.getPort(), rebound.getLocalPort(), "released UDP port");
                } finally {
                    rebound.close();
                }
                return;
            } catch (BindException occupied) {
                if (System.nanoTime() - start >= TimeUnit.SECONDS.toNanos(1)) {
                    throw occupied;
                }
                Thread.sleep(10);
            }
        }
    }
}
