package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Parameters for the data channel association in a JSEP description. / JSEP 설명의 데이터 채널 연결 매개변수. */
public final class RtcDataSdp {
    /** The supported unordered datagram transport profile. / 지원하는 데이터그램 전송 프로파일. */
    static final String UDP_PROFILE = "UDP/DTLS/SCTP";
    /** SDP format token for a WebRTC data channel association. / WebRTC 데이터 채널 연결의 SDP 형식 토큰. */
    static final String DATA_FORMAT = "webrtc-datachannel";
    /** RFC 8841 receive limit when absent from the description. / RFC 8841에서 설명에 생략됐을 때 수신 한도. */
    private static final BigInteger DEFAULT_MESSAGE_SIZE = BigInteger.valueOf(65536);
    /** SHA-256 fingerprint length in octets. / SHA-256 지문의 바이트 길이. */
    static final int FINGERPRINT_LENGTH = 32;

    /** Zero-based index of the offered or answered media section. / 제안하거나 응답한 미디어 섹션의 0부터 시작하는 위치. */
    private final int mediaIndex;
    /** Media section identifier. / 미디어 섹션 식별자. */
    private final String mid;
    /** ICE short-term username fragment. / ICE 단기 사용자 이름 조각. */
    private final String usernameFragment;
    /** ICE short-term password. / ICE 단기 비밀번호. */
    private final String password;
    /** SDP setup role, in wire spelling. / SDP 전송문에 표시된 setup 역할. */
    private final String setup;
    /** Optional DTLS connection identifier. / 선택적인 DTLS 연결 식별자. */
    private final String tlsId;
    /** Accepted SHA-256 peer certificate digests, owned by this object. / 이 객체가 보유한 허용 상대 인증서 SHA-256 다이제스트. */
    private final List<byte[]> fingerprints;
    /** The remote SCTP port carried by the selected media section. / 선택한 미디어 섹션이 제공한 원격 SCTP 포트. */
    private final int sctpPort;
    /** Local or remote willingness to receive messages, with zero meaning unbounded by SDP. / 로컬 또는 원격 메시지 수신 한도. 0이면 SDP가 한도를 두지 않는다. */
    private final BigInteger maxMessageSize;
    /** Initially announced ICE candidates in SDP order. / SDP 순서대로 처음 알린 ICE 후보. */
    private final List<IceCandidate> candidates;
    /** Whether the SDP carries the end of the ICE candidate list. / SDP에 ICE 후보 목록의 끝이 담겼는지 여부. */
    private final boolean endOfCandidates;

    /** Reads an active, independently negotiable data channel section. / 독립 협상이 가능하고 활성 상태인 데이터 채널 섹션을 읽는다.
     * @param index media section position / 미디어 섹션 위치
     * @param media data section / 데이터 섹션
     * @param session session-level fallbacks / 세션 범위 기본값
     * @param port validated SCTP port / 검증한 SCTP 포트
     * @param offer whether setup is being read from an offer / 제안에서 setup을 읽는지 여부 */
    private RtcDataSdp(int index, SdpDescription.Media media, SdpDescription.Section session, int port, boolean offer) {
        mediaIndex = index;
        mid = one(media, "mid");
        if (mid == null || mid.indexOf(' ') >= 0 || mid.indexOf('\t') >= 0) {
            throw new IllegalArgumentException("The data media section requires a single mid");
        }
        usernameFragment = iceText(one(media, session, "ice-ufrag"), 4, "ice-ufrag");
        password = iceText(one(media, session, "ice-pwd"), 22, "ice-pwd");
        setup = one(media, session, "setup");
        if (offer ? !"actpass".equals(setup) : !"active".equals(setup) && !"passive".equals(setup)) {
            throw new IllegalArgumentException("Invalid DTLS setup role for the description");
        }
        tlsId = one(media, session, "tls-id");
        if (tlsId != null && !validTlsId(tlsId)) {
            throw new IllegalArgumentException("Invalid DTLS connection identifier");
        }
        List<String> values = media.getAttributes("fingerprint");
        fingerprints = parseFingerprints(values.isEmpty() ? session.getAttributes("fingerprint") : values);
        sctpPort = port;
        String size = one(media, "max-message-size");
        maxMessageSize = size == null ? DEFAULT_MESSAGE_SIZE : number(size, "max-message-size");
        List<IceCandidate> initialCandidates = new ArrayList<IceCandidate>();
        for (String candidate : media.getAttributes("candidate")) { // SDP에 포함된 초기 후보 순서를 유지한다.
            initialCandidates.add(IceCandidate.parse(candidate));
        }
        candidates = Collections.unmodifiableList(initialCandidates);
        List<String> completion = media.getAttributes("end-of-candidates");
        if (completion.size() > 1 || (!completion.isEmpty() && completion.get(0) != null)) {
            throw new IllegalArgumentException("Invalid end-of-candidates attribute");
        }
        endOfCandidates = !completion.isEmpty();
    }

    /** Selects a supported, non-rejected UDP data channel section. / 지원 대상으로 거부되지 않은 UDP 데이터 채널 섹션을 고른다.
     * @param description offer or answer SDP / 제안 또는 응답 SDP
     * @param offer whether this is an initial offer / 최초 제안인지 여부
     * @return active data parameters, or null if no matching section exists / 활성 데이터 매개변수. 해당 섹션이 없으면 null
     * @throws IllegalArgumentException for malformed negotiation attributes / 협상 속성이 잘못됐을 때 */
    public static RtcDataSdp read(SdpDescription description, boolean offer) {
        List<SdpDescription.Media> sections = description.getMedia();
        for (int index = 0; index < sections.size(); index++) { // 협상할 수 있는 첫 독립 UDP 데이터 섹션을 고른다.
            SdpDescription.Media media = sections.get(index);
            if (media.getPort() != 0 && "application".equals(media.getKind()) && UDP_PROFILE.equals(media.getProtocol())
                    && media.getFormats().size() == 1 && DATA_FORMAT.equals(media.getFormats().get(0))) {
                BigInteger port = number(one(media, "sctp-port"), "sctp-port");
                if (port.signum() == 0) { // SCTP 포트 0도 연결을 거부한다.
                    continue;
                }
                if (port.bitLength() > 16) {
                    throw new IllegalArgumentException("Invalid SCTP port");
                }
                return new RtcDataSdp(index, media, description.getSession(), port.intValue(), offer);
            }
        }
        return null;
    }

    /** Returns the index of the selected section. / 선택한 섹션의 위치를 반환한다.
     * @return zero-based media section index / 0부터 시작하는 미디어 섹션 위치 */
    public int getMediaIndex() {
        return mediaIndex;
    }

    /** Returns the section identifier used in candidate signaling. / 후보 시그널링에서 쓰는 섹션 식별자를 반환한다.
     * @return media identifier / 미디어 식별자 */
    public String getMid() {
        return mid;
    }

    /** Returns the ICE username fragment. / ICE 사용자 이름 조각을 반환한다.
     * @return username fragment / 사용자 이름 조각 */
    public String getUsernameFragment() {
        return usernameFragment;
    }

    /** Returns the ICE short-term password. / ICE 단기 비밀번호를 반환한다.
     * @return ICE password / ICE 비밀번호 */
    public String getPassword() {
        return password;
    }

    /** Returns the advertised DTLS setup role. / 알린 DTLS 설정 역할을 반환한다.
     * @return actpass, active or passive / actpass, active 또는 passive */
    public String getSetup() {
        return setup;
    }

    /** Returns the DTLS session identifier supplied by the peer. / 피어가 제공한 DTLS 세션 식별자를 반환한다.
     * @return explicit identifier or null / 명시한 식별자 또는 null */
    public String getTlsId() {
        return tlsId;
    }

    /** Returns independent copies of the allowed certificate fingerprints. / 허용 인증서 지문의 독립 복사본을 반환한다.
     * @return SHA-256 digests in SDP order / SDP 순서의 SHA-256 다이제스트 */
    public byte[][] getFingerprints() {
        byte[][] result = new byte[fingerprints.size()][];
        for (int i = 0; i < result.length; i++) { // 호출자가 피어 인증용 지문을 바꿀 수 없도록 복사한다.
            result[i] = fingerprints.get(i).clone();
        }
        return result;
    }

    /** Returns the SCTP association's port. / SCTP 연결 포트를 반환한다.
     * @return SCTP port / SCTP 포트 */
    public int getSctpPort() {
        return sctpPort;
    }

    /** Returns the peer's advertised receive limit. / 피어가 알린 수신 한도를 반환한다.
     * @return maximum message size or zero / 최대 메시지 크기 또는 0 */
    public BigInteger getMaxMessageSize() {
        return maxMessageSize;
    }

    /** Returns candidates carried in the selected media description. / 선택한 미디어 설명의 후보를 반환한다.
     * @return immutable list in declaration order / 선언 순서로 된 불변 목록 */
    public List<IceCandidate> getCandidates() {
        return candidates;
    }

    /** Reports whether this description marked the candidate list complete. / 설명이 후보 목록 완료를 표시했는지 알려 준다.
     * @return true for the media-level end-of-candidates flag / 미디어 범위의 end-of-candidates 플래그가 있으면 true */
    public boolean hasEndOfCandidates() {
        return endOfCandidates;
    }

    /** Checks the text of a DTLS session identifier. / DTLS 세션 식별자의 텍스트를 검사한다.
     * @param value identifier text / 식별자 텍스트
     * @return true for RFC 8842 syntax / RFC 8842 구문이면 true */
    static boolean validTlsId(String value) {
        return value != null && value.matches("[A-Za-z0-9+/_-]{20,255}");
    }

    /** Reads a single valued attribute, preferring the media scope over the session. / 미디어 범위를 세션보다 우선해 단일 값 속성을 읽는다.
     * @param media media scope / 미디어 범위
     * @param session session scope / 세션 범위
     * @param name attribute name / 속성 이름
     * @return attribute value or null / 속성 값 또는 null */
    private static String one(SdpDescription.Section media, SdpDescription.Section session, String name) {
        String local = one(media, name);
        return local != null ? local : one(session, name);
    }

    /** Reads exactly one valued attribute when present. / 값 속성이 있으면 단일 값인지 검사해 읽는다.
     * @param scope SDP level / SDP 범위
     * @param name attribute name / 속성 이름
     * @return attribute value or null / 속성 값 또는 null */
    private static String one(SdpDescription.Section scope, String name) {
        List<String> values = scope.getAttributes(name);
        if (values.isEmpty()) {
            return null;
        }
        String value = values.get(0);
        if (values.size() != 1 || value == null || value.length() == 0) {
            throw new IllegalArgumentException("Invalid SDP attribute " + name);
        }
        return value;
    }

    /** Validates an ICE credential without normalizing any of its characters. / ICE 인증 정보의 문자를 변환하지 않고 검증한다.
     * @param value advertised value / 알린 값
     * @param minimum minimum length / 최소 길이
     * @param name attribute name / 속성 이름
     * @return original value / 원본 값 */
    static String iceText(String value, int minimum, String name) {
        if (value == null || value.length() < minimum || value.length() > 256) {
            throw new IllegalArgumentException("Invalid length for " + name);
        }
        for (int i = 0; i < value.length(); i++) { // RFC 8839의 ASCII 문자 집합만 사용한다.
            char c = value.charAt(i);
            if (!((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '+' || c == '/')) {
                throw new IllegalArgumentException("Invalid character in " + name);
            }
        }
        return value;
    }

    /** Parses an unsigned decimal attribute with no locale-specific digits. / 지역별 숫자 없이 부호 없는 10진 속성을 읽는다.
     * @param value attribute value / 속성 값
     * @param name attribute name / 속성 이름
     * @return nonnegative integer / 음수가 아닌 정수 */
    private static BigInteger number(String value, String name) {
        if (value == null || value.length() == 0) {
            throw new IllegalArgumentException("Missing SDP attribute " + name);
        }
        for (int i = 0; i < value.length(); i++) { // 빈 값·부호·공백과 ASCII 바깥 숫자를 거부한다.
            if (value.charAt(i) < '0' || value.charAt(i) > '9') {
                throw new IllegalArgumentException("Invalid number for " + name);
            }
        }
        return new BigInteger(value);
    }

    /** Decodes the offered SHA-256 certificate fingerprints. / 제안된 SHA-256 인증서 지문을 복호한다.
     * @param values SDP fingerprint values / SDP 지문 값
     * @return decoded digests / 복호한 다이제스트 */
    private static List<byte[]> parseFingerprints(List<String> values) {
        List<byte[]> parsed = new ArrayList<byte[]>();
        for (String value : values) { // 다른 해시를 병행 광고하더라도 지원하는 SHA-256 지문을 모두 확보한다.
            String[] parts = value == null ? new String[0] : value.split("[ \t]+");
            if (parts.length != 2) {
                throw new IllegalArgumentException("Malformed DTLS fingerprint");
            }
            if ("sha-256".equalsIgnoreCase(parts[0])) {
                parsed.add(sha256(parts[1]));
            }
        }
        if (parsed.isEmpty()) {
            throw new IllegalArgumentException("A SHA-256 DTLS fingerprint is required");
        }
        return parsed;
    }

    /** Converts the SDP colon-separated SHA-256 value to bytes. / SDP의 콜론 구분 SHA-256 값을 바이트로 변환한다.
     * @param value SDP digest text / SDP 다이제스트 문자열
     * @return decoded bytes / 변환된 바이트 */
    private static byte[] sha256(String value) {
        if (value.length() != FINGERPRINT_LENGTH * 3 - 1) {
            throw new IllegalArgumentException("Incorrect SHA-256 fingerprint length");
        }
        byte[] bytes = new byte[FINGERPRINT_LENGTH];
        for (int i = 0; i < bytes.length; i++) { // 구분자와 두 자리 16진 숫자를 바이트마다 확인한다.
            int offset = i * 3;
            int high = hex(value.charAt(offset));
            int low = hex(value.charAt(offset + 1));
            if (high < 0 || low < 0 || (i > 0 && value.charAt(offset - 1) != ':')) {
                throw new IllegalArgumentException("Malformed SHA-256 fingerprint");
            }
            bytes[i] = (byte) ((high << 4) | low);
        }
        return bytes;
    }

    /** Converts one ASCII hexadecimal digit. / ASCII 16진 숫자 한 자리를 변환한다.
     * @param value hexadecimal digit / 16진 숫자
     * @return digit value or minus one / 숫자 값 또는 -1 */
    private static int hex(char value) {
        return value <= 127 ? Character.digit(value, 16) : -1;
    }
}
