package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** ICE and DTLS attributes of an independently selected JSEP section. / 독립 선택한 JSEP 섹션의 ICE 및 DTLS 속성. */
final class RtcSdpTransport {
    /** SHA-256 fingerprint length in octets. / SHA-256 지문의 바이트 길이. */
    static final int FINGERPRINT_LENGTH = 32;
    /** Media identifier of the selected section. / 선택 섹션의 미디어 식별자. */
    final String mid;
    /** ICE short-term username fragment. / ICE 단기 사용자 이름 조각. */
    final String usernameFragment;
    /** ICE short-term password. / ICE 단기 비밀번호. */
    final String password;
    /** Setup role advertised for this description. / 이 설명에 알린 설정 역할. */
    final String setup;
    /** Optional identifier of the selected DTLS connection. / 선택한 DTLS 연결의 선택 식별자. */
    final String tlsId;
    /** Initial ICE candidates in SDP order. / SDP 순서대로 읽은 초기 ICE 후보. */
    final List<IceCandidate> candidates;
    /** Whether this candidate list is complete. / 이 후보 목록이 완결됐는지 여부. */
    final boolean endOfCandidates;
    /** Whether another remote candidate may still be signaled. / 원격 후보가 더 시그널링될 수 있는지 여부. */
    final boolean awaitingCandidates;
    /** Owned SHA-256 digests of accepted DTLS identities. / 허용 DTLS 식별자의 소유한 SHA-256 다이제스트. */
    private final List<byte[]> fingerprints;

    /** Reads transport attributes with media-level scope overriding session defaults. / 미디어 범위에 세션 기본값을 덮어 전송 속성을 읽는다.
     * @param media independently selected section / 독립 선택한 섹션
     * @param session session-level attributes / 세션 수준 속성
     * @param offer true for an initial offer / 최초 제안이면 true */
    RtcSdpTransport(SdpDescription.Media media, SdpDescription.Section session, boolean offer) {
        mid = one(media, "mid");
        if (mid == null || mid.indexOf(' ') >= 0 || mid.indexOf('\t') >= 0) {
            throw new IllegalArgumentException("The media section requires a single mid");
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
        List<IceCandidate> initial = new ArrayList<IceCandidate>();
        for (String candidate : media.getAttributes("candidate")) { // 초기 후보의 선언 순서를 유지한다.
            initial.add(IceCandidate.parse(candidate));
        }
        candidates = Collections.unmodifiableList(initial);
        List<String> completion = media.getAttributes("end-of-candidates");
        if (completion.size() > 1 || (!completion.isEmpty() && completion.get(0) != null)) {
            throw new IllegalArgumentException("Invalid end-of-candidates attribute");
        }
        endOfCandidates = !completion.isEmpty();
        awaitingCandidates = !endOfCandidates && (supportsTrickle(media) || supportsTrickle(session));
    }

    /** Finds the Trickle ICE option in an SDP section. / SDP 섹션에서 Trickle ICE 옵션을 찾는다.
     * @param section session or media section / 세션 또는 미디어 섹션
     * @return whether the peer advertised Trickle / 피어가 Trickle을 알렸는지 여부 */
    private static boolean supportsTrickle(SdpDescription.Section section) {
        for (String field : section.getAttributes("ice-options")) { // SDP에 여러 옵션을 함께 기록할 수 있다.
            if (field != null && java.util.Arrays.asList(field.split("[ \t]+")).contains("trickle")) {
                return true;
            }
        }
        return false;
    }

    /** Returns independent copies of accepted certificate hashes. / 허용 인증서 해시의 독립 복사본을 반환한다.
     * @return SHA-256 digests in SDP order / SDP 순서로 정렬한 SHA-256 다이제스트 */
    byte[][] getFingerprints() {
        byte[][] result = new byte[fingerprints.size()][];
        for (int i = 0; i < result.length; i++) { // 호출자가 인증용 원본 해시를 바꿀 수 없도록 복사한다.
            result[i] = fingerprints.get(i).clone();
        }
        return result;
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
    static String one(SdpDescription.Section media, SdpDescription.Section session, String name) {
        String local = one(media, name);
        return local != null ? local : one(session, name);
    }

    /** Reads exactly one valued attribute when present. / 값 속성이 있으면 단일 값인지 검사해 읽는다.
     * @param scope SDP level / SDP 범위
     * @param name attribute name / 속성 이름
     * @return attribute value or null / 속성 값 또는 null */
    static String one(SdpDescription.Section scope, String name) {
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
