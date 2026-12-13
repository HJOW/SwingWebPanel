package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.net.rtc.SdpDescription.Media;
import org.duckdns.hjow.swingwebpanel.net.rtc.SdpDescription.Section;

/** Resolves Trickle ICE attributes to media and ICE credentials. / Trickle ICE 속성의 미디어와 ICE 인증 정보를 찾는다. */
final class RtcRemoteCandidates {
    /** The candidate attribute or end-of-candidates marker. / 후보 속성 또는 수집 완료 표시. */
    private final String attribute;
    /** Sections and generation credentials resolved against the effective description. / 적용 설명에서 찾은 섹션과 세대 인증 정보. */
    private final List<Target> targets = new ArrayList<Target>();

    /** Validates media and generation metadata before editing any SDP. / SDP를 수정하기 전에 미디어와 세대 메타데이터를 검증한다.
     * @param sdp effective remote description / 현재 적용하는 원격 설명
     * @param text candidate string or empty completion / 후보 문자열 또는 빈 완료 표시
     * @param mid optional target mid / 선택 대상 미디어 ID
     * @param index media index when no mid is supplied / 미디어 ID가 없는 경우 색인
     * @param username optional ICE username fragment / 선택 ICE 사용자 이름 조각 */
    RtcRemoteCandidates(SdpDescription sdp, String text, String mid, Integer index, String username) {
        if (text == null || (text.length() != 0 && (mid == null && index == null || !text.startsWith("candidate:")))) {
            throw new IllegalArgumentException("Missing ICE candidate or media identifier");
        }
        attribute = text.length() == 0 ? "end-of-candidates" : IceCandidate.parse(text).getText();
        boolean identified = false;
        List<Media> media = sdp.getMedia();
        for (int i = 0; i < media.size(); i++) { // 미디어 ID가 있으면 그것을 사용하고 빈 완료 표시만 복수 섹션에 적용한다.
            Media section = media.get(i);
            String mediaId = first(section, "mid");
            if (mid != null ? !mid.equals(mediaId) : index != null && index.intValue() != i) {
                continue;
            }
            String fragment = credential(sdp, section, "ice-ufrag");
            if (username != null && !username.equals(fragment)) {
                continue;
            }
            identified = true;
            String password = credential(sdp, section, "ice-pwd");
            if (section.getPort() != 0 && fragment != null && password != null) {
                targets.add(new Target(mediaId, i, fragment, password));
            }
        }
        if (!identified && (mid != null || index != null || username != null || text.length() != 0)) {
            throw new IllegalArgumentException("ICE candidate does not match a remote media section and generation");
        }
    }

    /** Applies the attribute to matching media in a current or pending snapshot. / 확정 또는 대기 스냅샷의 일치 미디어에 속성을 적용한다.
     * @param sdp remote description snapshot / 원격 설명 스냅샷
     * @return updated description, or the original for an idempotent update / 갱신 설명. 변경이 없으면 원본 */
    SdpDescription applyTo(SdpDescription sdp) {
        List<Media> media = sdp.getMedia();
        boolean[] selected = new boolean[media.size()];
        for (int i = 0; i < media.size(); i++) { // 한 SDP 섹션은 동일 세대에 해당하고 아직 완료되지 않은 경우에만 바꾼다.
            Media section = media.get(i);
            if (section.getPort() == 0 || !section.getAttributes("end-of-candidates").isEmpty() || hasCandidate(section)) {
                continue;
            }
            for (Target target : targets) { // 적용 설명에서 확인한 미디어와 자격 증명만 사용한다.
                if (target.matches(sdp, section, i)) {
                    selected[i] = true;
                    break;
                }
            }
        }
        return sdp.withMediaAttribute(selected, attribute);
    }

    /** Looks for an equivalent candidate already in a section. / 섹션에 이미 들어 있는 동등한 후보를 찾는다.
     * @param section remote media section / 원격 미디어 섹션
     * @return whether the candidate already exists / 후보가 이미 있는지 여부 */
    private boolean hasCandidate(Media section) {
        if ("end-of-candidates".equals(attribute)) {
            return false;
        }
        for (String value : section.getAttributes("candidate")) { // 줄 공백 차이는 중복으로 간주한다.
            try {
                if (attribute.equals(IceCandidate.parse(value).getText())) {
                    return true;
                }
            } catch (IllegalArgumentException invalid) {
                // 지원하지 않는 미디어의 알 수 없는 후보는 새 후보와 같지 않다.
            }
        }
        return false;
    }

    /** Reads a credential inherited from the session if absent in media. / 미디어에 없으면 세션에서 상속한 인증 정보를 읽는다.
     * @param sdp containing description / 포함 설명
     * @param media target media / 대상 미디어
     * @param key attribute name / 속성 이름
     * @return media or inherited value / 미디어 또는 상속 값 */
    private static String credential(SdpDescription sdp, Media media, String key) {
        String value = first(media, key);
        return value != null ? value : first(sdp.getSession(), key);
    }

    /** Gets a single attribute if present. / 속성이 있으면 값 하나를 얻는다.
     * @param section SDP section / SDP 섹션
     * @param key attribute name / 속성 이름
     * @return first value or null / 첫 값 또는 null */
    private static String first(Section section, String key) {
        List<String> values = section.getAttributes(key);
        return values.isEmpty() ? null : values.get(0);
    }

    /** Media identity and credentials of one remote generation. / 원격 세대 한 개의 미디어 식별자와 인증 정보. */
    private static final class Target {
        /** Media identifier when supplied in SDP. / SDP에 있는 미디어 식별자. */
        private final String mid;
        /** Media index used when no identifier exists. / 식별자가 없을 때 쓰는 미디어 색인. */
        private final int index;
        /** ICE username fragment of the target generation. / 대상 세대의 ICE 사용자 이름 조각. */
        private final String username;
        /** ICE password confirming the generation identity. / 세대 정체성을 확인하는 ICE 비밀번호. */
        private final String password;

        /** Captures one active media transport identity. / 활성 미디어 전송 식별 정보를 보관한다.
         * @param mid media identifier or null / 미디어 식별자 또는 null
         * @param index media index / 미디어 색인
         * @param username ICE username fragment / ICE 사용자 이름 조각
         * @param password ICE password / ICE 비밀번호 */
        Target(String mid, int index, String username, String password) {
            this.mid = mid;
            this.index = index;
            this.username = username;
            this.password = password;
        }

        /** Checks media identity and generation without resolving candidate addresses. / 후보 주소 조회 없이 미디어 식별자와 세대를 확인한다.
         * @param sdp containing description / 포함 설명
         * @param section media section to examine / 검사할 미디어 섹션
         * @param number section index / 섹션 색인
         * @return whether this is the same ICE target / 같은 ICE 대상인지 여부 */
        boolean matches(SdpDescription sdp, Media section, int number) {
            return (mid == null ? index == number : mid.equals(first(section, "mid")))
                    && username.equals(credential(sdp, section, "ice-ufrag")) && password.equals(credential(sdp, section, "ice-pwd"));
        }
    }
}
