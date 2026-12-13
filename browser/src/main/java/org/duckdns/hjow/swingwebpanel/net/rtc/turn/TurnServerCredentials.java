package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

/** An immutable TURN server and long-term credentials. / 불변 TURN 서버와 장기 인증 정보. */
public final class TurnServerCredentials {
    /** UDP endpoint from configuration. / 구성에서 읽은 UDP 끝점. */
    private final TurnServer server;
    /** Prepared TURN username. / 전처리한 TURN 사용자 이름. */
    private final String username;
    /** Prepared TURN password. / 전처리한 TURN 비밀번호. */
    private final String password;

    /** Validates the credentials before gathering runs. / 수집이 실행되기 전에 인증 정보를 검증한다.
     * @param server configured endpoint / 설정한 끝점
     * @param username long-term username / 장기 인증 사용자 이름
     * @param password long-term password / 장기 인증 비밀번호 */
    public TurnServerCredentials(TurnServer server, String username, String password) {
        if (server == null) {
            throw new IllegalArgumentException("A TURN server is required");
        }
        this.server = server;
        this.username = TurnProfile.prepare(username, 508);
        this.password = TurnProfile.prepare(password, 1024);
    }

    /** Returns the configured endpoint. / 설정한 끝점을 반환한다.
     * @return UDP TURN server / UDP TURN 서버 */
    public TurnServer getServer() {
        return server;
    }

    /** Returns the prepared username for authentication. / 인증에 사용할 전처리한 사용자 이름을 반환한다.
     * @return TURN username / TURN 사용자 이름 */
    public String getUsername() {
        return username;
    }

    /** Returns the prepared password for authentication. / 인증에 사용할 전처리한 비밀번호를 반환한다.
     * @return TURN password / TURN 비밀번호 */
    public String getPassword() {
        return password;
    }
}
