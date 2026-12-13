package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** A UDP TURN endpoint parsed without a DNS lookup. / DNS 조회 없이 읽은 UDP TURN 끝점. */
public final class TurnServer {
    /** Default UDP destination port from RFC 7065. / RFC 7065의 기본 UDP 대상 포트. */
    private static final int DEFAULT_PORT = 3478;
    /** DNS host or bracketed numeric IPv6 literal. / DNS 호스트 또는 대괄호 안 숫자 IPv6 리터럴. */
    private final String host;
    /** Effective UDP destination port. / 적용할 UDP 대상 포트. */
    private final int port;
    /** Original configured discovery URI. / 설정한 탐색 URI 원문. */
    private final String uri;

    /** Saves a validated endpoint. / 검증한 끝점을 보관한다.
     * @param host checked host / 검증한 호스트
     * @param port checked port / 검증한 포트
     * @param uri original configured URI / 설정 URI 원문 */
    private TurnServer(String host, int port, String uri) {
        this.host = host.toLowerCase(Locale.US);
        this.port = port;
        this.uri = uri;
    }

    /** Reads an RFC 7065 TURN URI for UDP. / RFC 7065의 UDP용 TURN URI를 읽는다.
     * @param text configured TURN URI / 설정한 TURN URI
     * @return normalized UDP destination / 정규화한 UDP 목적지
     * @throws IllegalArgumentException if the address or transport syntax is invalid / 주소나 전송 구문이 잘못된 경우
     * @throws UnsupportedOperationException if the URI calls for another transport / URI가 다른 전송 방식을 지정한 경우 */
    public static TurnServer parse(String text) {
        if (text == null || text.length() > 1024) {
            throw new IllegalArgumentException("Expected a TURN URI");
        }
        int schemeEnd = text.indexOf(':');
        String scheme = schemeEnd < 0 ? "" : text.substring(0, schemeEnd);
        boolean secure = "turns".equalsIgnoreCase(scheme);
        if (!secure && !"turn".equalsIgnoreCase(scheme)) {
            throw new IllegalArgumentException("Expected a TURN URI");
        }
        // 비계층 URI의 서버와 전송 매개변수를 직접 분리한다.
        int queryStart = text.indexOf('?', schemeEnd + 1);
        String address = text.substring(schemeEnd + 1, queryStart < 0 ? text.length() : queryStart);
        String transport = queryStart < 0 ? "" : readTransport(text.substring(queryStart + 1));
        TurnServer server = readAddress(address, text);
        // 유효한 URI의 미지원 전송과 잘못된 구문을 구분한다.
        if (secure || (transport.length() != 0 && !"udp".equalsIgnoreCase(transport))) {
            throw new UnsupportedOperationException("Only UDP TURN transport is supported");
        }
        return server;
    }

    /** Reads the single transport query field. / 단일 전송 질의 필드를 읽는다.
     * @param query TURN query without the question mark / 물음표를 뺀 TURN 질의
     * @return transport token / 전송 방식 토큰 */
    private static String readTransport(String query) {
        if (!query.regionMatches(true, 0, "transport=", 0, 10)) {
            throw new IllegalArgumentException("Invalid TURN transport parameter");
        }
        String transport = query.substring(10);
        if (!transport.matches("[a-zA-Z0-9._~-]+")) {
            throw new IllegalArgumentException("Invalid TURN transport token");
        }
        return transport;
    }

    /** Checks the isolated host and port component. / 분리한 호스트·포트 부분을 검사한다.
     * @param address host with optional port / 호스트와 선택 포트
     * @param original original configured URI / 설정 URI 원문
     * @return endpoint with a default port if needed / 생략 시 기본 포트를 적용한 끝점 */
    private static TurnServer readAddress(String address, String original) {
        try {
            // 계층 URI 파서는 전체 TURN URI 대신 이미 분리한 호스트·포트 구문에만 사용한다.
            URI uri = new URI("relay://" + address).parseServerAuthority();
            String host = uri.getHost();
            int port = uri.getPort();
            if (host == null || !address.equals(uri.getRawAuthority()) || uri.getRawUserInfo() != null
                    || address.endsWith(":") || port == 0 || port > 65535 || host.indexOf('%') >= 0) {
                throw new IllegalArgumentException("Invalid TURN server address");
            }
            return new TurnServer(host, port < 0 ? DEFAULT_PORT : port, original);
        } catch (URISyntaxException invalid) {
            throw new IllegalArgumentException("Invalid TURN server address", invalid);
        }
    }

    /** Returns the host for later resolution. / 나중에 해석할 호스트를 반환한다.
     * @return DNS name or address literal / DNS 이름 또는 주소 리터럴 */
    public String getHost() {
        return host;
    }

    /** Returns the effective UDP port. / 적용한 UDP 포트를 반환한다.
     * @return specified or default port / 명시 또는 기본 포트 */
    public int getPort() {
        return port;
    }

    /** Returns the original discovery URI. / 원래 탐색 URI를 반환한다.
     * @return configured TURN URI / 설정한 TURN URI */
    public String getUri() {
        return uri;
    }

    /** Compares normalized endpoints. / 정규화한 끝점을 비교한다.
     * @param other comparison endpoint / 비교할 끝점
     * @return whether host and port match / 호스트와 포트의 일치 여부 */
    @Override
    public boolean equals(Object other) {
        if (!(other instanceof TurnServer)) {
            return false;
        }
        TurnServer server = (TurnServer) other;
        return port == server.port && host.equals(server.host);
    }

    /** Hashes the normalized endpoint. / 정규화한 끝점의 해시를 구한다.
     * @return endpoint hash / 끝점 해시 */
    @Override
    public int hashCode() {
        return 31 * host.hashCode() + port;
    }
}
