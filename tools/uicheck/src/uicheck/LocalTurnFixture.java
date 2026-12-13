package uicheck;

import java.net.InetAddress;
import java.net.InetSocketAddress;

/** Runs the browser module's single-allocation TURN fixture for a local UI check. / 로컬 UI 확인을 위해 브라우저 모듈의 단일 할당 TURN 시험 서버를 실행한다. */
public final class LocalTurnFixture {
    /** Class name loaded only when this fixture tool is used. / 이 시험 도구를 사용할 때만 불러오는 클래스 이름. */
    private static final String FIXTURE = "org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnTestServer";

    /** Prevents construction of the command-line entry point. / 명령행 진입점의 인스턴스 생성을 막는다. */
    private LocalTurnFixture() {
    }

    /** Runs the fixture for the requested number of seconds and verifies allocation and deletion. / 지정한 초 동안 서버를 실행하고 할당과 삭제를 확인한다.
     * @param args numeric local IPv4 address and duration in seconds / 숫자 로컬 IPv4 주소와 실행 초
     * @throws Exception if the fixture cannot bind or verify a client / 서버를 바인딩하거나 클라이언트를 확인할 수 없을 때 */
    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].matches("[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+")) {
            throw new IllegalArgumentException("Usage: LocalTurnFixture LOCAL_IPV4 SECONDS");
        }
        int seconds = Integer.parseInt(args[1]);
        if (seconds < 1 || seconds > 120) {
            throw new IllegalArgumentException("Fixture duration must be between 1 and 120 seconds");
        }
        Class<?> type = Class.forName(FIXTURE);
        Object fixture = type.getConstructor(InetAddress.class).newInstance(InetAddress.getByName(args[0]));
        try {
            InetSocketAddress address = (InetSocketAddress) type.getMethod("address").invoke(fixture);
            System.out.println("[turn] " + address.getAddress().getHostAddress() + ":" + address.getPort());
            Thread.sleep(seconds * 1000L);
            Object source = type.getMethod("latestAllocation").invoke(fixture);
            if (source == null || !Boolean.TRUE.equals(type.getMethod("awaitDeletion").invoke(fixture))) {
                throw new IllegalStateException("No completed allocation and deletion at the local fixture");
            }
            System.out.println("[turn] authenticated allocation and deletion verified");
        } finally {
            type.getMethod("close").invoke(fixture);
        }
    }
}
