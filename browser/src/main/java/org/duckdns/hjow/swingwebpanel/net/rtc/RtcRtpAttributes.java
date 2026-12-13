package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.List;

/** Reads RTP relay-independent SDP attributes. / RTP 전송에 공통인 SDP 속성을 읽는다. */
final class RtcRtpAttributes {
    /** Prevents construction of the static parser. / 정적 파서의 인스턴스화를 막는다. */
    private RtcRtpAttributes() {
    }

    /** WebRTC's secure RTP-over-DTLS UDP profile. / WebRTC의 UDP 기반 DTLS 보호 RTP 프로파일. */
    static final String PROFILE = "UDP/TLS/RTP/SAVPF";

    /** Sending and receiving permissions of an SDP media direction. / SDP 미디어 방향의 송신과 수신 권한. */
    enum Direction {
        /** Sends and receives. / 송신하고 수신한다. */
        SEND_RECEIVE("sendrecv", true, true),
        /** Sends only. / 송신만 한다. */
        SEND("sendonly", true, false),
        /** Receives only. / 수신만 한다. */
        RECEIVE("recvonly", false, true),
        /** Suspends both directions. / 양방향을 정지한다. */
        INACTIVE("inactive", false, false);

        /** SDP attribute spelling. / SDP 속성 표기. */
        final String attribute;
        /** Whether local media can be sent. / 로컬 미디어를 보낼 수 있는지 여부. */
        final boolean send;
        /** Whether remote media can be received. / 원격 미디어를 받을 수 있는지 여부. */
        final boolean receive;

        /** Captures SDP permissions. / SDP 권한을 확보한다.
         * @param attribute SDP attribute / SDP 속성
         * @param send outgoing permitted / 송신 허용 여부
         * @param receive incoming permitted / 수신 허용 여부 */
        Direction(String attribute, boolean send, boolean receive) {
            this.attribute = attribute;
            this.send = send;
            this.receive = receive;
        }

        /** Converts send and receive permissions to their SDP direction. / 송수신 권한을 해당 SDP 방향으로 변환한다.
         * @param send outgoing permitted / 송신 허용 여부
         * @param receive incoming permitted / 수신 허용 여부
         * @return the corresponding direction / 해당 방향 */
        static Direction of(boolean send, boolean receive) {
            return send ? (receive ? SEND_RECEIVE : SEND) : (receive ? RECEIVE : INACTIVE);
        }
    }

    /** Finds a single unambiguous direction in the requested scope. / 지정 범위의 방향이 하나로 정해지는지 확인한다.
     * @param scope SDP session or media level / SDP 세션 또는 미디어 범위
     * @return explicit direction or null / 명시한 방향 또는 null */
    static Direction direction(SdpDescription.Section scope) {
        Direction selected = null;
        for (Direction value : Direction.values()) { // 한 범위에서 서로 다른 방향을 동시에 광고할 수 없다.
            if (flag(scope, value.attribute)) {
                if (selected != null) {
                    throw new IllegalArgumentException("Conflicting RTP media directions");
                }
                selected = value;
            }
        }
        return selected;
    }

    /** Reads a valueless SDP flag. / 값 없는 SDP 플래그를 읽는다.
     * @param scope SDP session or media level / SDP 세션 또는 미디어 범위
     * @param name flag name / 플래그 이름
     * @return true if the attribute is present / 속성이 있으면 true */
    static boolean flag(SdpDescription.Section scope, String name) {
        List<String> values = scope.getAttributes(name);
        if (values.size() > 1 || (!values.isEmpty() && values.get(0) != null)) {
            throw new IllegalArgumentException("Invalid RTP flag " + name);
        }
        return !values.isEmpty();
    }

    /** Reads the first primary media source, preferring the primary source of a FID pair. / FID 쌍의 기본 출처를 우선해 처음 알린 미디어 출처를 읽는다.
     * @param section RTP media level / RTP 미디어 범위
     * @return primary SSRC or minus one if no source is announced / 기본 SSRC 또는 알린 출처가 없으면 -1 */
    static long source(SdpDescription.Section section) {
        for (String group : section.getAttributes("ssrc-group")) { // 재전송용 SSRC보다 FID 쌍의 첫 출처를 사용한다.
            String[] words = words(group);
            if (words.length > 0 && "FID".equals(words[0])) {
                if (words.length != 3 || decimal(words[1], 0xffffffffL) < 0 || decimal(words[2], 0xffffffffL) < 0) {
                    throw new IllegalArgumentException("Invalid RTP FID sources");
                }
                return decimal(words[1], 0xffffffffL);
            }
        }
        List<String> sources = section.getAttributes("ssrc");
        if (!sources.isEmpty()) {
            String[] words = words(sources.get(0));
            if (words.length < 2 || decimal(words[0], 0xffffffffL) < 0) {
                throw new IllegalArgumentException("Invalid RTP source identifier");
            }
            return decimal(words[0], 0xffffffffL);
        }
        return -1;
    }

    /** Splits an SDP attribute into ASCII whitespace-delimited tokens. / SDP 속성을 ASCII 공백 구분 토큰으로 나눈다.
     * @param attribute SDP attribute value / SDP 속성 값
     * @return zero or more words / 0개 이상의 단어 */
    static String[] words(String attribute) {
        return attribute == null ? new String[0] : attribute.split("[ \t]+");
    }

    /** Reads a bounded unsigned decimal token. / 범위가 있는 부호 없는 십진 토큰을 읽는다.
     * @param token SDP token / SDP 토큰
     * @param limit maximum accepted value / 허용 최댓값
     * @return number or minus one if invalid / 숫자 또는 잘못된 경우 -1 */
    static int decimal(String token, int limit) {
        return (int) decimal(token, (long) limit);
    }

    /** Reads an ASCII decimal value without overflow. / 넘침 없이 ASCII 십진 값을 읽는다.
     * @param token SDP token / SDP 토큰
     * @param limit maximum accepted value / 허용 최댓값
     * @return number or minus one if invalid / 숫자 또는 잘못된 경우 -1 */
    static long decimal(String token, long limit) {
        if (token.length() == 0) {
            return -1;
        }
        long result = 0;
        for (int i = 0; i < token.length(); i++) { // 부호나 ASCII 이외의 숫자를 거부하고 매 단계에서 한도를 검사한다.
            int digit = token.charAt(i) - '0';
            if (digit < 0 || digit > 9) {
                return -1;
            }
            result = result * 10 + digit;
            if (result > limit) {
                return -1;
            }
        }
        return result;
    }
}
