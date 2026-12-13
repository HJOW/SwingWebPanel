package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** A UDP STUN server URI without a DNS lookup. / DNS 조회 없이 확보한 UDP STUN 서버 URI. */
public final class StunServer {
    /** Default UDP port specified in RFC 7064. / RFC 7064가 정한 기본 UDP 포트. */
    private static final int DEFAULT_PORT = 3478;
    /** Lowercase server host or bracketed numeric IPv6 address. / 소문자 서버 호스트 또는 대괄호 안 숫자 IPv6 주소. */
    private final String host;
    /** UDP destination port. / UDP 대상 포트. */
    private final int port;
    /** Original configured discovery URI. / 설정한 탐색 URI 원문. */
    private final String uri;

    /** Captures validated server fields. / 검증한 서버 필드를 확보한다.
     * @param host validated host / 검증한 호스트
     * @param port effective UDP port / 적용할 UDP 포트
     * @param uri original configured URI / 설정 URI 원문 */
    private StunServer(String host, int port, String uri) {
        this.host = host.toLowerCase(Locale.US);
        this.port = port;
        this.uri = uri;
    }

    /** Reads a stun URI in the RFC 7064 host and optional port form. / RFC 7064의 호스트와 선택 포트 형식인 stun URI를 읽는다.
     * @param text configured STUN URI / 설정한 STUN URI
     * @return parsed UDP STUN server / 해석한 UDP STUN 서버
     * @throws IllegalArgumentException for unsupported syntax or port / 지원하지 않는 구문이거나 포트가 잘못된 경우 */
    public static StunServer parse(String text) {
        if (text == null || text.length() > 1024 || !text.regionMatches(true, 0, "stun:", 0, 5)) {
            throw new IllegalArgumentException("Expected a UDP stun URI");
        }
        String authority = text.substring(5);
        try {
            // Java URI의 authority 구문 검사만 사용하며 여기에서 이름을 해석하지 않는다.
            URI uri = new URI("stun://" + authority).parseServerAuthority();
            int port = uri.getPort();
            if (uri.getHost() == null || !authority.equals(uri.getRawAuthority()) || uri.getRawUserInfo() != null
                    || authority.endsWith(":") || port == 0 || port > 65535 || uri.getHost().indexOf('%') >= 0) {
                throw new IllegalArgumentException("Invalid UDP STUN server address");
            }
            return new StunServer(uri.getHost(), port < 0 ? DEFAULT_PORT : port, text);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid UDP STUN server address", e);
        }
    }

    /** Returns the host suitable for deferred DNS resolution. / 나중에 DNS로 해석할 호스트를 반환한다.
     * @return host name or numeric address / 호스트 이름 또는 숫자 주소 */
    public String getHost() {
        return host;
    }

    /** Returns the selected UDP port. / 선택한 UDP 포트를 반환한다.
     * @return explicit or default port / 명시했거나 기본으로 적용한 포트 */
    public int getPort() {
        return port;
    }

    /** Returns the original discovery URI. / 원래 탐색 URI를 반환한다.
     * @return configured STUN URI / 설정한 STUN URI */
    public String getUri() {
        return uri;
    }

    /** Compares endpoints without contacting DNS. / DNS 조회 없이 끝점을 비교한다.
     * @param other other server definition / 비교할 다른 서버 정의
     * @return true for the same normalized host and port / 정규화한 호스트와 포트가 같으면 true */
    @Override
    public boolean equals(Object other) {
        if (!(other instanceof StunServer)) {
            return false;
        }
        StunServer server = (StunServer) other;
        return port == server.port && host.equals(server.host);
    }

    /** Hashes the normalized endpoint. / 정규화한 끝점의 해시를 구한다.
     * @return hash of the host and port / 호스트와 포트의 해시 */
    @Override
    public int hashCode() {
        return 31 * host.hashCode() + port;
    }
}
