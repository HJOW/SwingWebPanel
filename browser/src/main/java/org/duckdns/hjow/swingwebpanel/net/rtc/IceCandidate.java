package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.UUID;

/** An ICE candidate from SDP or the local UDP host interface. / SDP 또는 로컬 UDP 호스트 인터페이스에서 얻은 ICE 후보. */
public final class IceCandidate {
    /** Candidate attribute name including its separator. / 구분자를 포함한 후보 속성 이름. */
    private static final String PREFIX = "candidate:";
    /** Default priority for a host candidate on component one. / 첫 컴포넌트 호스트 후보의 기본 우선순위. */
    private static final int HOST_PRIORITY = (126 << 24) | (65535 << 8) | 255;
    /** Default server-reflexive priority on the first component. / 첫 컴포넌트에서 서버 반사 후보의 기본 우선순위. */
    private static final int REFLEXIVE_PRIORITY = (100 << 24) | (65535 << 8) | 255;
    /** Default relay priority on the first component. / 첫 컴포넌트에서 릴레이 후보의 기본 우선순위. */
    private static final int RELAY_PRIORITY = (65535 << 8) | 255;
    /** Hexadecimal digits for address-based host foundations. / 주소 기반 호스트 기반값에 쓰는 16진 숫자. */
    private static final String HEX = "0123456789abcdef";

    /** The normalized candidate attribute, including extension tokens. / 확장 토큰을 포함한 정규화 후보 속성. */
    private final String text;
    /** Foundation shared by candidates of the same origin. / 같은 출처의 후보가 공유하는 기반값. */
    private final String foundation;
    /** ICE component number. / ICE 컴포넌트 번호. */
    private final int component;
    /** Lowercase transport token. / 소문자 전송 토큰. */
    private final String transport;
    /** Candidate priority. / 후보 우선순위. */
    private final int priority;
    /** Candidate's numeric address or unresolved host name. / 후보의 숫자 주소 또는 미해석 호스트 이름. */
    private final String address;
    /** Socket endpoint, available without DNS only for numeric addresses. / 숫자 주소에 한해 DNS 없이 사용할 수 있는 소켓 끝점. */
    private final InetSocketAddress endpoint;
    /** Advertised transport port. / 알린 전송 포트. */
    private final int port;
    /** Lowercase candidate kind. / 소문자 후보 종류. */
    private final String type;
    /** Optional related address. / 선택적인 관련 주소. */
    private final String relatedAddress;
    /** Optional related port, with minus one for absent values. / 선택적인 관련 포트. 없으면 -1. */
    private final int relatedPort;
    /** Optional TCP connection role token. / 선택 TCP 연결 역할 토큰. */
    private final String tcpType;
    /** Discovery server URI for a local external candidate. / 로컬 외부 후보의 탐색 서버 URI. */
    private final String discoveryUri;

    /** Validates the core candidate fields and recognized extension pairs. / 후보의 필수 필드와 인식한 확장 쌍을 검증한다.
     * @param parts parsed SDP tokens / 해석한 SDP 토큰
     * @param discoveryUri optional local discovery server URI / 선택 로컬 탐색 서버 URI */
    private IceCandidate(String[] parts, String discoveryUri) {
        this.discoveryUri = discoveryUri;
        if (parts.length < 8 || (parts.length & 1) != 0 || !"typ".equals(parts[6])) {
            throw new IllegalArgumentException("Invalid ICE candidate fields");
        }
        foundation = RtcSdpTransport.iceText(parts[0], 1, "candidate foundation");
        if (foundation.length() > 32) {
            throw new IllegalArgumentException("The ICE candidate foundation exceeds 32 characters");
        }
        component = number(parts[1], 1, 256, 3);
        transport = token(parts[2]).toLowerCase(Locale.US);
        priority = number(parts[3], 1, Integer.MAX_VALUE, 10);
        address = parts[4];
        InetAddress ip = numericAddress(address);
        port = number(parts[5], 1, 65535, 5);
        endpoint = ip == null ? null : new InetSocketAddress(ip, port);
        type = token(parts[7]).toLowerCase(Locale.US);
        String related = null;
        int relatedNumber = -1;
        String tcpRole = null;
        StringBuilder serialized = new StringBuilder(PREFIX);
        for (int i = 0; i < parts.length; i++) { // 생성된 후보는 각 토큰에 한 칸만 사용하고 알 수 없는 확장도 전달한다.
            if (i > 0) {
                serialized.append(' ');
            }
            serialized.append(parts[i]);
        }
        for (int i = 8; i < parts.length; i += 2) { // 알려진 관련 주소와 포트의 중복을 검사한다.
            String key = token(parts[i]);
            String value = parts[i + 1];
            if (!value.matches("[!-~]+")) {
                throw new IllegalArgumentException("Invalid ICE candidate extension value");
            }
            if ("raddr".equals(key)) {
                if (related != null) {
                    throw new IllegalArgumentException("Duplicate related ICE candidate address");
                }
                numericAddress(value);
                related = value;
            } else if ("rport".equals(key)) {
                if (relatedNumber != -1) {
                    throw new IllegalArgumentException("Duplicate related ICE candidate port");
                }
                relatedNumber = number(value, 0, 65535, 5);
            } else if ("tcptype".equals(key)) {
                if (tcpRole != null) {
                    throw new IllegalArgumentException("Duplicate ICE TCP candidate type");
                }
                tcpRole = value;
            }
        }
        text = serialized.toString();
        relatedAddress = related;
        relatedPort = relatedNumber;
        tcpType = tcpRole;
    }

    /** Reads a complete candidate attribute or the value after its prefix. / 완전한 후보 속성이나 접두부 뒤의 값을 읽는다.
     * @param line SDP candidate attribute text / SDP 후보 속성 텍스트
     * @return immutable ICE candidate / 불변 ICE 후보 */
    public static IceCandidate parse(String line) {
        return parse(line, null);
    }

    /** Reads text with the optional local discovery metadata. / 텍스트와 선택 로컬 탐색 메타데이터를 읽는다.
     * @param line SDP candidate attribute text / SDP 후보 속성 텍스트
     * @param discoveryUri optional local discovery server URI / 선택 로컬 탐색 서버 URI
     * @return immutable ICE candidate / 불변 ICE 후보 */
    private static IceCandidate parse(String line, String discoveryUri) {
        if (line == null || line.indexOf('\r') >= 0 || line.indexOf('\n') >= 0 || line.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("An ICE candidate must occupy one SDP line");
        }
        String value = line.trim();
        if (value.startsWith("a=" + PREFIX)) {
            value = value.substring(2);
        }
        if (value.startsWith(PREFIX)) {
            value = value.substring(PREFIX.length());
        }
        return new IceCandidate(value.trim().split("[ \t]+"), discoveryUri);
    }

    /** Creates a component-one UDP host candidate for a bound socket. / 바인딩한 소켓의 첫 컴포넌트 UDP 호스트 후보를 만든다.
     * @param endpoint numeric bound endpoint / 바인딩한 숫자 끝점
     * @return local ICE host candidate / 로컬 ICE 호스트 후보 */
    public static IceCandidate host(InetSocketAddress endpoint) {
        if (endpoint == null || endpoint.isUnresolved() || endpoint.getPort() == 0
                || endpoint.getAddress().isAnyLocalAddress() || endpoint.getAddress().isMulticastAddress()) {
            throw new IllegalArgumentException("An ICE host candidate needs a bound unicast endpoint");
        }
        InetAddress ip = endpoint.getAddress();
        StringBuilder foundation = new StringBuilder();
        for (byte value : ip.getAddress()) { // 같은 로컬 IP의 호스트 후보에는 같은 기반값을 준다.
            foundation.append(HEX.charAt((value & 0xff) >>> 4)).append(HEX.charAt(value & 0xf));
        }
        return parse(foundation.toString() + " 1 udp " + HOST_PRIORITY + " " + addressText(ip) + " " + endpoint.getPort() + " typ host");
    }

    /** Represents an endpoint learned from an authenticated incoming connectivity check. / 인증된 수신 연결 검사에서 학습한 끝점을 나타낸다.
     * @param endpoint verified remote socket address / 검증한 원격 소켓 주소
     * @param priority priority from the authenticated Binding request / 인증된 Binding 요청에서 받은 우선순위
     * @return peer-reflexive candidate / 피어 반사 후보 */
    static IceCandidate peerReflexive(InetSocketAddress endpoint, int priority) {
        InetAddress ip = endpoint.getAddress();
        return external("p", "prflx", priority, ip, ip, endpoint, null, null);
    }

    /** Builds a server-reflexive candidate sharing a bound candidate socket. / 바인딩한 후보 소켓을 공유하는 서버 반사 후보를 만든다.
     * @param base bound local endpoint / 바인딩한 로컬 끝점
     * @param mapped address and port observed by the STUN server / STUN 서버가 관찰한 주소와 포트
     * @param server address of the STUN server that supplied the mapping / 매핑을 알려 준 STUN 서버의 주소
     * @return mapped candidate with the related host address / 관련 호스트 주소를 담은 매핑 후보 */
    static IceCandidate serverReflexive(InetSocketAddress base, InetSocketAddress mapped, InetAddress server) {
        return serverReflexive(base, mapped, server, null);
    }

    /** Builds a STUN candidate with its configured discovery URI. / 설정한 탐색 URI를 포함한 STUN 후보를 만든다.
     * @param base bound local endpoint / 바인딩한 로컬 끝점
     * @param mapped server-observed endpoint / 서버가 관찰한 끝점
     * @param server responding server address / 응답한 서버 주소
     * @param uri configured STUN URI / 설정한 STUN URI
     * @return server-reflexive candidate / 서버 반사 후보 */
    static IceCandidate serverReflexive(InetSocketAddress base, InetSocketAddress mapped, InetAddress server, String uri) {
        return external("s", "srflx", REFLEXIVE_PRIORITY, base.getAddress(), server, mapped, base, uri);
    }

    /** Builds a UDP TURN relay candidate with its server-observed related endpoint. / 서버가 관측한 관련 끝점을 가진 UDP TURN 릴레이 후보를 만든다.
     * @param base bound candidate socket address / 바인딩한 후보 소켓 주소
     * @param mapped server-observed client endpoint, or null to omit related address data / 서버가 관측한 클라이언트 끝점. 관련 주소를 감추려면 null
     * @param relayed relay endpoint advertised to the peer / 피어에게 알릴 릴레이 끝점
     * @param server TURN server address / TURN 서버 주소
     * @param uri configured TURN URI when known / 알고 있는 설정 TURN URI
     * @return relay candidate with its related address / 관련 주소를 포함하는 릴레이 후보 */
    static IceCandidate relayed(InetSocketAddress base, InetSocketAddress mapped, InetSocketAddress relayed, InetAddress server, String uri) {
        return external("r", "relay", RELAY_PRIORITY, base.getAddress(), server, relayed, mapped, uri);
    }

    /** Formats a server-derived candidate and derives its foundation. / 서버에서 얻은 후보를 형식화하고 기반값을 파생한다.
     * @param prefix foundation prefix for the type / 유형 기반값 접두사
     * @param type SDP candidate type / SDP 후보 유형
     * @param priority candidate priority / 후보 우선순위
     * @param base bound local IP / 바인딩한 로컬 IP
     * @param server discovery server IP / 탐색 서버 IP
     * @param advertised advertised candidate endpoint / 알릴 후보 끝점
     * @param related optional related endpoint / 선택 관련 끝점
     * @param uri optional discovery URI / 선택 탐색 URI
     * @return generated candidate / 생성한 후보 */
    private static IceCandidate external(String prefix, String type, int priority, InetAddress base, InetAddress server,
            InetSocketAddress advertised, InetSocketAddress related, String uri) {
        byte[] baseBytes = base.getAddress();
        byte[] serverBytes = server.getAddress();
        byte[] origin = new byte[baseBytes.length + serverBytes.length];
        System.arraycopy(baseBytes, 0, origin, 0, baseBytes.length);
        System.arraycopy(serverBytes, 0, origin, baseBytes.length, serverBytes.length);
        String foundation = prefix + UUID.nameUUIDFromBytes(origin).toString().replace("-", "").substring(0, 31);
        String candidate = foundation + " 1 udp " + priority + " " + addressText(advertised.getAddress()) + " "
                + advertised.getPort() + " typ " + type;
        if (related != null) {
            candidate += " raddr " + addressText(related.getAddress()) + " rport " + related.getPort();
        }
        return parse(candidate, uri);
    }

    /** Formats a numeric address for SDP without a local IPv6 scope identifier. / 로컬 IPv6 범위 식별자 없는 숫자 SDP 주소를 만든다.
     * @param address numeric endpoint address / 숫자 끝점 주소
     * @return address literal for SDP / SDP용 주소 리터럴 */
    private static String addressText(InetAddress address) {
        String text = address.getHostAddress();
        int scope = text.indexOf('%');
        return scope < 0 ? text : text.substring(0, scope);
    }

    /** Returns the candidate attribute without the SDP a= field prefix. / SDP의 a= 필드 접두부를 제외한 후보 속성을 반환한다.
     * @return candidate attribute beginning with candidate: / candidate:로 시작하는 후보 속성 */
    public String getText() {
        return text;
    }

    /** Returns the candidate's foundation. / 후보의 기반값을 반환한다.
     * @return foundation token / 기반값 토큰 */
    public String getFoundation() {
        return foundation;
    }

    /** Returns the component number. / 컴포넌트 번호를 반환한다.
     * @return number from one to 256 / 1–256 번호 */
    public int getComponent() {
        return component;
    }

    /** Returns the normalized transport. / 정규화한 전송 프로토콜을 반환한다.
     * @return lowercase transport token / 소문자 전송 토큰 */
    public String getTransport() {
        return transport;
    }

    /** Returns the priority from signaling. / 시그널링으로 전달한 우선순위를 반환한다.
     * @return positive candidate priority / 양수 후보 우선순위 */
    public int getPriority() {
        return priority;
    }

    /** Returns the address as advertised. / 알린 원래 주소를 반환한다.
     * @return numeric address or host name / 숫자 주소 또는 호스트 이름 */
    public String getAddress() {
        return address;
    }

    /** Returns the numeric socket endpoint without resolving names. / 이름을 조회하지 않고 숫자 소켓 끝점을 반환한다.
     * @return endpoint or null for a name requiring an ICE extension / 끝점. ICE 확장이 필요한 이름이면 null */
    public InetSocketAddress getEndpoint() {
        return endpoint;
    }

    /** Returns the advertised transport port. / 알린 전송 포트를 반환한다.
     * @return positive transport port / 양수 전송 포트 */
    public int getPort() {
        return port;
    }

    /** Returns the normalized candidate kind. / 정규화한 후보 종류를 반환한다.
     * @return lowercase type token / 소문자 유형 토큰 */
    public String getType() {
        return type;
    }

    /** Returns the advertised associated address. / 알린 관련 주소를 반환한다.
     * @return related address or null / 관련 주소 또는 null */
    public String getRelatedAddress() {
        return relatedAddress;
    }

    /** Returns the advertised associated port. / 알린 관련 포트를 반환한다.
     * @return related port or minus one / 관련 포트 또는 -1 */
    public int getRelatedPort() {
        return relatedPort;
    }

    /** Returns the optional TCP connection role. / 선택 TCP 연결 역할을 반환한다.
     * @return role token or null / 역할 토큰 또는 null */
    public String getTcpType() {
        return tcpType;
    }

    /** Returns metadata available for locally discovered candidates. / 로컬 탐색 후보의 메타데이터를 반환한다.
     * @return original discovery URI or null / 탐색 URI 원문 또는 null */
    public String getDiscoveryUri() {
        return discoveryUri;
    }

    /** Parses a decimal field with bounds before converting to int. / int로 바꾸기 전에 범위가 있는 십진 필드를 읽는다.
     * @param text input token / 입력 토큰
     * @param minimum minimum accepted value / 허용 최소값
     * @param maximum maximum accepted value / 허용 최대값
     * @param digits maximum digit count / 최대 숫자 수
     * @return integer value / 정수 값 */
    private static int number(String text, int minimum, int maximum, int digits) {
        if (text.length() == 0 || text.length() > digits) {
            throw new IllegalArgumentException("Invalid ICE decimal field");
        }
        long result = 0;
        for (int i = 0; i < text.length(); i++) { // 부호와 ASCII 바깥 숫자를 거부한다.
            int digit = text.charAt(i) - '0';
            if (digit < 0 || digit > 9) {
                throw new IllegalArgumentException("Invalid ICE decimal field");
            }
            result = result * 10 + digit;
        }
        if (result < minimum || result > maximum) {
            throw new IllegalArgumentException("ICE decimal field outside its allowed range");
        }
        return (int) result;
    }

    /** Validates a candidate token against the SDP token alphabet. / SDP 토큰 문자 집합으로 후보 토큰을 검증한다.
     * @param text input token / 입력 토큰
     * @return original token / 원본 토큰 */
    private static String token(String text) {
        if (!text.matches("[A-Za-z0-9.!%*_+~'`-]+")) {
            throw new IllegalArgumentException("Invalid ICE candidate token");
        }
        return text;
    }

    /** Reads numeric addresses without an implicit DNS lookup for candidate names. / 후보 이름의 암묵적 DNS 조회 없이 숫자 주소를 읽는다.
     * @param text IP literal or valid host name / IP 리터럴 또는 유효한 호스트 이름
     * @return numeric address, or null for a name / 숫자 주소. 이름이면 null */
    private static InetAddress numericAddress(String text) {
        try {
            if (text.indexOf(':') >= 0 && text.matches("[0-9a-fA-F:.]+")) { // 콜론이 있는 리터럴만 JRE의 IPv6 해석에 전달한다.
                return InetAddress.getByName(text);
            }
            if (text.matches("[0-9.]+")) { // IPv4의 네 십진 옥텟을 DNS 없이 조립한다.
                String[] components = text.split("\\.", -1);
                if (components.length == 4) {
                    byte[] bytes = new byte[4];
                    for (int i = 0; i < bytes.length; i++) { // 각 옥텟의 범위를 검사한다.
                        bytes[i] = (byte) number(components[i], 0, 255, 3);
                    }
                    return InetAddress.getByAddress(bytes);
                }
            } else if (text.length() <= 253 && text.matches("[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?\\.?")
                    && text.indexOf("..") < 0) {
                return null;
            }
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("Invalid ICE candidate address", e);
        }
        throw new IllegalArgumentException("Invalid ICE candidate address");
    }
}
