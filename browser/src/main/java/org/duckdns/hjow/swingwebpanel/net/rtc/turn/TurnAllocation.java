package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunAddress;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.Attribute;

/** Tracks one TURN UDP relay allocation on the ICE socket's clock. / ICE 소켓의 시계에서 TURN UDP 릴레이 할당 하나를 추적한다. */
final class TurnAllocation {
    /** Time budget for authentication and the Allocate or Refresh exchange. / 인증과 Allocate 또는 Refresh 교환의 기한. */
    private static final int REQUEST_TIMEOUT_MS = 4500;
    /** Preferred allocation lifetime in a regular Refresh. / 일반 Refresh에서 선호하는 할당 수명. */
    private static final long PREFERRED_LIFETIME_SECONDS = 600;
    /** Minimum gap before retrying a failed Refresh. / 실패한 Refresh를 재시도하기까지의 최소 간격. */
    private static final long REFRESH_RETRY = TimeUnit.SECONDS.toNanos(1);

    /** The endpoint owning this allocation. / 이 할당을 소유한 서버 끝점. */
    private final InetSocketAddress server;
    /** Shared credentials authenticated against the chosen server. / 선택 서버에서 인증한 공통 자격 증명. */
    private final TurnAuthentication authentication;
    /** Transaction identifier source specific to the route. / 경로별 트랜잭션 식별자 생성기. */
    private final SecureRandom random;
    /** Requested IP family of the relayed candidate. / 요청한 릴레이 후보의 IP 주소군. */
    private final boolean ipv6;
    /** Active allocation or refresh transaction. / 진행 중인 할당 또는 갱신 트랜잭션. */
    private TurnTransaction pending;
    /** Peer-facing address assigned by this allocation. / 이 할당이 배정한 피어용 주소. */
    private InetSocketAddress relayed;
    /** Client-facing address as observed by the server. / 서버가 본 클라이언트 주소. */
    private InetSocketAddress mapped;
    /** When the current grant expires on the local monotonic clock. / 로컬 단조 시계에서 현재 할당이 만료되는 시각. */
    private long expires;
    /** Time for a proactive refresh before the hard deadline. / 만료 전에 미리 갱신할 시각. */
    private long refreshAt;
    /** Whether this instance will no longer own a relay allocation. / 이 객체가 릴레이 할당을 더 이상 소유하지 않는지 여부. */
    private boolean ended;
    /** Whether the server granted an unusable relay that still needs deletion. / 서버가 사용할 수 없는 릴레이를 허용해 삭제해야 하는지 여부. */
    private boolean deleteUnusableGrant;

    /** Creates the first Allocate exchange on the owning socket's clock. / 소유 소켓 시계에서 첫 Allocate 교환을 생성한다.
     * @param server resolved TURN endpoint / 해석한 TURN 끝점
     * @param username configured user name / 설정한 사용자 이름
     * @param password configured password / 설정한 비밀번호
     * @param ipv6 whether to request an IPv6 relay / IPv6 릴레이 요청 여부
     * @param random source of transaction identifiers / 트랜잭션 식별자 생성기
     * @param now current monotonic time / 현재 단조 시각 */
    TurnAllocation(InetSocketAddress server, String username, String password, final boolean ipv6, SecureRandom random, long now) {
        this.server = server;
        this.authentication = new TurnAuthentication(username, password);
        this.ipv6 = ipv6;
        this.random = random;
        pending = new TurnTransaction(server, authentication, TurnWire.ALLOCATE, new TurnTransaction.Request() {
            /** Populates an Allocate request before signing. / 서명 전 Allocate 요청을 채운다. */
            public StunMessage.Builder build(byte[] id) {
                return TurnWire.allocate(id, ipv6);
            }
        }, random, now, REQUEST_TIMEOUT_MS);
    }

    /** Returns the known server endpoint for datagram dispatch. / 데이터그램 분배에 사용할 서버 끝점을 반환한다.
     * @return expected TURN server source and destination / 예상 TURN 서버 출처와 목적지 */
    InetSocketAddress server() {
        return server;
    }

    /** Returns the live peer-facing address at the given time. / 주어진 시각에 유효한 피어용 주소를 반환한다.
     * @param now current monotonic time / 현재 단조 시각
     * @return valid relayed address or null / 유효한 릴레이 주소. 없으면 null */
    InetSocketAddress relayed(long now) {
        return active(now) ? relayed : null;
    }

    /** Returns the address the TURN server observed for the ICE socket. / TURN 서버가 관측한 ICE 소켓의 주소를 반환한다.
     * @param now current monotonic time / 현재 단조 시각
     * @return valid mapped address or null / 유효한 매핑 주소. 없으면 null */
    InetSocketAddress mapped(long now) {
        return active(now) ? mapped : null;
    }

    /** Drives allocation transactions and expiry without owning a network thread. / 별도의 네트워크 스레드 없이 할당 트랜잭션과 만료를 처리한다.
     * @param now current monotonic time / 현재 단조 시각
     * @return next control datagram for the server or null / 서버에 보낼 다음 제어 데이터그램. 없으면 null
     * @throws IOException if the initial allocation could not be obtained / 첫 할당을 얻지 못했을 때 */
    byte[] poll(long now) throws IOException {
        if (ended || (relayed != null && !active(now))) {
            end();
            return null;
        }
        if (pending == null && now - refreshAt >= 0) {
            pending = new TurnTransaction(server, authentication, TurnWire.REFRESH, new TurnTransaction.Request() {
                /** Populates the lifetime that the client is asking to renew. / 클라이언트가 연장을 요청하는 수명을 설정한다. */
                public StunMessage.Builder build(byte[] id) {
                    return TurnWire.refresh(id, PREFERRED_LIFETIME_SECONDS);
                }
            }, random, now, REQUEST_TIMEOUT_MS);
        }
        if (pending == null) {
            return null;
        }
        try {
            return pending.poll(now);
        } catch (IOException e) {
            failed(now, e);
            return null;
        }
    }

    /** Accepts a control response if it belongs to this server and outstanding transaction. / 이 서버와 대기 트랜잭션에 속하는 제어 응답을 받아들인다.
     * @param source datagram source / 데이터그램 출처
     * @param response parsed STUN message / 해석한 STUN 메시지
     * @param now current monotonic time / 현재 단조 시각
     * @throws IOException if the initial allocation response fails / 첫 할당 응답에 실패했을 때 */
    void receive(InetSocketAddress source, StunMessage response, long now) throws IOException {
        if (ended || pending == null || (relayed != null && !active(now))) {
            return;
        }
        try {
            pending.receive(source, response, now);
            StunMessage accepted = pending.response();
            if (accepted != null) {
                long lifetime = TurnWire.lifetime(authentication.covered(accepted, TurnWire.LIFETIME));
                deleteUnusableGrant = relayed == null && lifetime > 0;
                applyLifetime(accepted, lifetime, now);
                deleteUnusableGrant = false;
            }
        } catch (IllegalArgumentException e) {
            failed(now, new IOException("Invalid authenticated TURN allocation response", e));
        } catch (IOException e) {
            failed(now, e);
        }
    }

    /** Closes the local allocation and generates a best-effort authenticated delete request. / 로컬 할당을 닫고 인증한 삭제 요청을 만들어 보낼 수 있게 한다.
     * @param now current monotonic time / 현재 단조 시각
     * @return one Refresh with lifetime zero, or null when no grant is live / 수명이 0인 Refresh 하나. 유효한 할당이 없으면 null */
    byte[] close(long now) {
        boolean notify = active(now) || deleteUnusableGrant;
        deleteUnusableGrant = false;
        end();
        if (!notify) {
            return null;
        }
        byte[] id = new byte[StunMessage.TRANSACTION_ID_SIZE];
        random.nextBytes(id);
        return authentication.encode(TurnWire.refresh(id, 0));
    }

    /** Commits the lifetime and the authenticated relay addresses provided by the server. / 서버가 인증한 릴레이 주소와 수명을 확정한다.
     * @param response authenticated success response / 인증 성공 응답
     * @param lifetime number of seconds granted / 허용한 시간(초)
     * @param now current monotonic time / 현재 단조 시각 */
    private void applyLifetime(StunMessage response, long lifetime, long now) {
        if (lifetime == 0) {
            if (relayed == null) {
                throw new IllegalArgumentException("TURN Allocate contains zero lifetime");
            }
            end();
            return;
        }
        if (relayed == null) { // 두 필수 주소가 유효해질 때까지 할당을 게시하지 않는다.
            InetSocketAddress relay = address(response, TurnWire.XOR_RELAYED_ADDRESS);
            InetSocketAddress client = address(response, StunAddress.XOR_MAPPED_ADDRESS);
            if ((relay.getAddress().getAddress().length == 16) != ipv6) {
                throw new IllegalArgumentException("TURN relay has an unexpected address family");
            }
            relayed = relay;
            mapped = client;
        }
        long duration = TimeUnit.SECONDS.toNanos(lifetime);
        expires = now + duration;
        refreshAt = now + duration - duration / 4;
        pending = null;
    }

    /** Reads a concrete address from an authenticated attribute. / 인증 속성에서 구체적인 주소를 읽는다.
     * @param response authenticated TURN response / 인증 TURN 응답
     * @param type required address attribute / 필수 주소 속성
     * @return decoded unicast endpoint / 해석한 유니캐스트 끝점 */
    private InetSocketAddress address(StunMessage response, int type) {
        Attribute attribute = authentication.covered(response, type);
        if (attribute == null) {
            throw new IllegalArgumentException("TURN response omitted a signed address");
        }
        InetSocketAddress endpoint = StunAddress.decodeXor(attribute.getValue(), response.getTransactionId());
        InetAddress ip = endpoint.getAddress();
        if (endpoint.getPort() == 0 || ip.isAnyLocalAddress() || ip.isMulticastAddress() || "255.255.255.255".equals(ip.getHostAddress())) {
            throw new IllegalArgumentException("TURN response contains a non-unicast address");
        }
        return endpoint;
    }

    /** Tests the hard lifetime of an authenticated allocation. / 인증 할당의 확정 만료 기한을 검사한다.
     * @param now current monotonic time / 현재 단조 시각
     * @return true if the relay is established and still live / 릴레이가 확정되어 아직 살아 있으면 true */
    private boolean active(long now) {
        return !ended && relayed != null && now - expires < 0;
    }

    /** Drops an unsuccessful request, retaining only a still-live previous grant. / 실패한 요청을 폐기하되 살아 있는 이전 할당은 유지한다.
     * @param now current monotonic time / 현재 단조 시각
     * @param failure failure reported by the transaction / 트랜잭션이 보고한 실패
     * @throws IOException when the initial allocation failed / 첫 할당이 실패했을 때 */
    private void failed(long now, IOException failure) throws IOException {
        pending = null;
        if (!active(now)) {
            end();
            throw failure;
        }
        // 갱신이 실패해도 기존 할당의 만료보다 오래 쓸 수는 없다.
        refreshAt = now + REFRESH_RETRY;
    }

    /** Clears all local allocation state permanently. / 모든 로컬 할당 상태를 영구히 지운다. */
    private void end() {
        ended = true;
        pending = null;
        relayed = null;
        mapped = null;
    }
}
