package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunServer;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnServer;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnServerCredentials;

/** Gathers configured STUN mappings and a TURN relay off the document queue. / 문서 큐 밖에서 설정한 STUN 매핑과 TURN 릴레이를 수집한다. */
final class RtcIceCandidates implements Callable<List<IceCandidate>> {
    /** Time budget for UDP gathering across the active server list. / 활성 서버 목록 전체의 UDP 수집 시간 한도. */
    private static final int TOTAL_TIMEOUT = 5000;
    /** Time budget for one endpoint, allowing two retransmissions. / 재전송 두 번이 가능한 끝점별 시간 한도. */
    private static final int SERVER_TIMEOUT = 1800;
    /** Budget for starting further TURN attempts. / 후속 TURN 시도를 시작할 수 있는 시간 한도. */
    private static final int TURN_TIMEOUT = 12000;
    /** Bounded worker pool shared by peers with configured servers. / 서버를 설정한 피어가 공유하는 작업 스레드 풀. */
    private static final ThreadPoolExecutor WORKERS = new ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<Runnable>(24), new ThreadFactory() {
                /** Creates a daemon for ICE server DNS and UDP work. / ICE 서버 DNS 및 UDP용 데몬을 만든다. */
                public Thread newThread(Runnable work) {
                    Thread thread = new Thread(work, "swingwebpanel-ice-gather");
                    thread.setDaemon(true);
                    return thread;
                }
            });

    static {
        WORKERS.allowCoreThreadTimeOut(true);
    }

    /** Candidate socket owned by the gathering generation. / 수집 세대가 소유한 후보 소켓. */
    private final IceHostConnection ice;
    /** Immutable STUN server configuration for this generation. / 이 세대의 불변 STUN 서버 구성. */
    private final List<StunServer> servers;
    /** Immutable TURN server configuration for this generation. / 이 세대의 불변 TURN 서버 구성. */
    private final List<TurnServerCredentials> turnServers;

    /** Keeps the generation and its immutable configuration together. / 세대와 해당 불변 구성을 함께 보관한다.
     * @param ice generation socket owner / 세대 소켓 소유자
     * @param servers configuration that may be read off thread / 다른 스레드에서 읽을 수 있는 STUN 구성
     * @param turnServers ordered relay alternatives / 순서가 있는 릴레이 대체 서버 */
    private RtcIceCandidates(IceHostConnection ice, List<StunServer> servers, List<TurnServerCredentials> turnServers) {
        this.ice = ice;
        this.servers = servers;
        this.turnServers = turnServers;
    }

    /** Submits one independent candidate generation to the gathering worker pool. / 독립 후보 세대 하나를 수집 작업 풀에 제출한다.
     * @param ice generation socket owner / 세대 소켓 소유자
     * @param servers parsed server configuration / 해석한 서버 구성
     * @param turnServers ordered relay alternatives / 순서가 있는 릴레이 대체 서버
     * @return pending candidate list including the host address / 호스트 주소를 포함할 대기 후보 목록 */
    static FutureTask<List<IceCandidate>> submit(IceHostConnection ice, List<StunServer> servers, List<TurnServerCredentials> turnServers) {
        FutureTask<List<IceCandidate>> task = new FutureTask<List<IceCandidate>>(new RtcIceCandidates(ice, servers, turnServers));
        WORKERS.execute(task);
        return task;
    }

    /** Removes a canceled gathering task from the bounded worker queue. / 취소한 수집 작업을 제한된 작업 큐에서 제거한다.
     * @param task generation's pending lookup to cancel and remove / 취소하고 제거할 세대의 대기 조회 */
    static void cancel(FutureTask<List<IceCandidate>> task) {
        task.cancel(true);
        WORKERS.remove(task);
    }

    /** Gathers candidates using the exact base socket and excludes duplicate mapped endpoints. / 정확한 기반 소켓으로 후보를 수집하고 중복 매핑 끝점을 제외한다.
     * @return host and distinct server-reflexive candidates / 호스트와 중복 없는 서버 반사 후보 */
    public List<IceCandidate> call() {
        InetSocketAddress base = ice.getLocalAddress();
        List<IceCandidate> candidates = new ArrayList<IceCandidate>();
        if (!ice.isRelayOnly()) { // 릴레이 전용 설정에서는 직접 후보를 수집하거나 게시하지 않는다.
            candidates.add(ice.getLocalCandidate());
            gatherMappings(candidates, base);
        }
        IceCandidate relay = gatherRelay(base);
        if (relay != null) {
            candidates.add(relay);
        }
        return candidates;
    }

    /** Adds the distinct STUN mappings for this socket. / 이 소켓의 중복 없는 STUN 매핑을 추가한다.
     * @param candidates candidate list in gathering order / 수집 순서로 정렬한 후보 목록
     * @param base local bound endpoint / 바인딩한 로컬 끝점 */
    private void gatherMappings(List<IceCandidate> candidates, InetSocketAddress base) {
        Set<InetSocketAddress> usedServers = new HashSet<InetSocketAddress>();
        Set<InetSocketAddress> usedCandidates = new HashSet<InetSocketAddress>();
        usedCandidates.add(base);
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TOTAL_TIMEOUT);
        for (StunServer server : servers) { // 각 설정 서버의 DNS를 작업 스레드에서만 해석한다.
            if (!available(deadline)) {
                break;
            }
            try {
                InetAddress[] addresses = InetAddress.getAllByName(server.getHost());
                for (InetAddress address : addresses) { // 같은 주소군의 숫자 주소를 하나씩 시도한다.
                    if (!available(deadline)) {
                        return;
                    }
                    InetSocketAddress endpoint = new InetSocketAddress(address, server.getPort());
                    if (!usable(address, base) || !usedServers.add(endpoint)) {
                        continue;
                    }
                    InetSocketAddress mapped = probe(endpoint, deadline);
                    if (mapped != null && usable(mapped.getAddress(), base) && usedCandidates.add(mapped)) {
                        candidates.add(IceCandidate.serverReflexive(base, mapped, address, server.getUri()));
                    }
                }
            } catch (IOException e) {
                // 한 서버의 DNS 오류에서도 가능한 다음 주소를 시도한다.
            }
        }
    }

    /** Tries configured alternatives until one TURN allocation succeeds. / TURN 할당 하나가 성공할 때까지 설정한 대체 서버를 시도한다.
     * @param base local bound endpoint / 바인딩한 로컬 끝점
     * @return first usable relay or null / 첫 사용 가능 릴레이 또는 null */
    private IceCandidate gatherRelay(InetSocketAddress base) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TURN_TIMEOUT);
        for (TurnServerCredentials configured : turnServers) { // 인증 거부나 무응답으로 수집하지 못하면 다음 서버를 시도한다.
            if (!available(deadline)) {
                break;
            }
            TurnServer server = configured.getServer();
            try {
                for (InetAddress address : InetAddress.getAllByName(server.getHost())) { // 바인딩한 소켓과 같은 주소군만 시도한다.
                    if (!available(deadline)) {
                        return null;
                    }
                    if (usable(address, base)) {
                        try {
                            return ice.gatherRelay(new InetSocketAddress(address, server.getPort()), configured.getUsername(),
                                    configured.getPassword(), server.getUri());
                        } catch (IOException e) {
                            // 이 끝점의 실패를 다음 주소나 서버의 결과와 분리한다.
                        }
                    }
                }
            } catch (IOException e) {
                // 주소를 얻지 못한 서버는 건너뛴다.
            }
        }
        return null;
    }

    /** Sends an individual server query using the remaining generation budget. / 세대의 남은 시간 안에서 서버 질의 하나를 보낸다.
     * @param endpoint resolved server endpoint / 해석한 서버 끝점
     * @param deadline total generation deadline / 세대 전체 기한
     * @return server mapping or null on failure / 서버 매핑 주소. 실패하면 null */
    private InetSocketAddress probe(InetSocketAddress endpoint, long deadline) {
        long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
        if (remaining <= 0) {
            return null;
        }
        try {
            return ice.gatherServerReflexive(endpoint, (int) Math.min(remaining, SERVER_TIMEOUT));
        } catch (IOException e) {
            return null;
        }
    }

    /** Checks that the generation is open and still has gathering time available. / 세대가 열린 상태이며 수집할 시간이 남았는지 검사한다.
     * @param deadline generation deadline / 세대 기한
     * @return true if another lookup can be started / 다음 조회를 시작할 수 있으면 true */
    private boolean available(long deadline) {
        return !Thread.currentThread().isInterrupted() && ice.getState() == IceHostConnection.State.NEW && deadline - System.nanoTime() > 0;
    }

    /** Validates the address family and a concrete unicast destination. / 주소군과 구체적인 유니캐스트 대상을 검증한다.
     * @param address server or mapping address / 서버 또는 매핑 주소
     * @param base candidate socket base / 후보 소켓의 기반 주소
     * @return true for a concrete address usable by the base socket / 기반 소켓에서 쓸 수 있는 구체적인 주소면 true */
    private static boolean usable(InetAddress address, InetSocketAddress base) {
        return address.getAddress().length == base.getAddress().getAddress().length && !address.isAnyLocalAddress()
                && !address.isMulticastAddress() && !"255.255.255.255".equals(address.getHostAddress());
    }
}
