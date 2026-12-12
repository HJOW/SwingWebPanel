package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.List;

/** Describes a selectable VP8 stream and its RTCP feedback in JSEP SDP. / JSEP SDP에서 선택할 수 있는 VP8 스트림과 RTCP 피드백을 설명한다. */
final class RtcVp8Sdp {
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

    /** Media section position. / 미디어 섹션 위치. */
    final int index;
    /** MID token of the selected section. / 선택 섹션의 MID 토큰. */
    final String mid;
    /** Selected dynamic RTP payload format. / 선택한 동적 RTP 페이로드 형식. */
    final int payloadType;
    /** Advertised media direction. / 알린 미디어 방향. */
    final Direction direction;
    /** Whether the side advertises Picture Loss Indication. / 피어가 화면 손실 알림을 제공하는지 여부. */
    final boolean pictureLoss;
    /** Whether this side uses reduced-size RTCP. / 피어가 축소 크기 RTCP를 사용하는지 여부. */
    final boolean reducedSize;
    /** First advertised primary source, or minus one when unannounced. / 처음 알린 기본 출처 또는 미공지 상태의 -1. */
    final long source;

    /** Reads media-specific attributes from an active section. / 활성 섹션의 미디어별 속성을 읽는다.
     * @param index section position / 섹션 위치
     * @param section selected video section / 선택 비디오 섹션
     * @param session enclosing SDP session / 해당 SDP 세션
     * @param payloadType preferred VP8 payload number / 선호 VP8 페이로드 번호 */
    private RtcVp8Sdp(int index, SdpDescription.Media section, SdpDescription.Section session, int payloadType) {
        this.index = index;
        this.payloadType = payloadType;
        List<String> mids = section.getAttributes("mid");
        String selected = mids.size() == 1 ? mids.get(0) : null;
        if (selected == null || selected.length() == 0 || selected.indexOf(' ') >= 0 || selected.indexOf('\t') >= 0) {
            throw new IllegalArgumentException("The VP8 video section requires a single mid");
        }
        mid = selected;
        Direction mediaDirection = direction(section);
        Direction sessionDirection = mediaDirection == null ? direction(session) : mediaDirection;
        direction = sessionDirection == null ? Direction.SEND_RECEIVE : sessionDirection;
        reducedSize = flag(section, "rtcp-rsize");
        pictureLoss = pictureLoss(section, payloadType);
        source = source(section);
    }

    /** Selects the first independently active VP8 section, optionally using the requested payload mapping. / 독립 활성 VP8 섹션 중 처음 것을 고르고 요청된 페이로드 매핑이 있으면 적용한다.
     * @param description parsed offer or answer / 해석한 제안 또는 응답
     * @param requestedPayload required mapping or minus one for peer preference / 필요한 매핑 또는 피어 선호를 사용하면 -1
     * @return selected attributes or null without supported video / 선택 속성. 지원 비디오가 없으면 null */
    static RtcVp8Sdp read(SdpDescription description, int requestedPayload) {
        List<SdpDescription.Media> media = description.getMedia();
        for (int index = 0; index < media.size(); index++) { // 지원 프로파일과 RTCP 다중화를 광고한 활성 영상만 확인한다.
            SdpDescription.Media section = media.get(index);
            if (section.getPort() == 0 || !"video".equals(section.getKind()) || !PROFILE.equals(section.getProtocol())
                    || !flag(section, "rtcp-mux")) {
                continue;
            }
            for (String format : section.getFormats()) { // 피어가 m= 줄에서 선호한 페이로드 순서를 따른다.
                int payload = decimal(format, 127);
                if (payload >= 96 && (requestedPayload < 0 || payload == requestedPayload) && vp8(section, format)) {
                    return new RtcVp8Sdp(index, section, description.getSession(), payload);
                }
            }
        }
        return null;
    }

    /** Validates that the negotiated video answer preserves the mapping and follows the offered directions. / 협상 영상 응답이 매핑을 보존하고 제안 방향을 따르는지 확인한다.
     * @param offer offered section / 제안 섹션
     * @param answer corresponding answer / 대응 응답
     * @return true if at least one video direction is negotiated / 영상 전송을 한 방향 이상 협상했으면 true */
    static boolean negotiated(RtcVp8Sdp offer, RtcVp8Sdp answer) {
        if (offer == null || answer == null) {
            return false;
        }
        if (offer.index != answer.index || !offer.mid.equals(answer.mid) || offer.payloadType != answer.payloadType
                || (answer.direction.send && !offer.direction.receive) || (answer.direction.receive && !offer.direction.send)
                || (answer.reducedSize && !offer.reducedSize) || (answer.pictureLoss && !offer.pictureLoss)) {
            throw new IllegalArgumentException("The VP8 answer does not match the offer");
        }
        return answer.direction.send || answer.direction.receive;
    }

    /** Matches the answer's selected payload against the original offer before applying it. / 응답을 적용하기 전에 선택한 페이로드를 원래 제안과 대조한다.
     * @param offer original SDP offer / 원래 SDP 제안
     * @param answer SDP response / SDP 응답
     * @return accepted active VP8 section or null / 수락한 활성 VP8 섹션 또는 null */
    static RtcVp8Sdp accepted(SdpDescription offer, SdpDescription answer) {
        RtcVp8Sdp selected = read(answer, -1);
        if (selected == null) {
            return null;
        }
        RtcVp8Sdp proposed = read(offer, selected.payloadType);
        if (proposed == null) {
            throw new IllegalArgumentException("The VP8 answer selected an unoffered format");
        }
        return negotiated(proposed, selected) ? selected : null;
    }

    /** Finds a single unambiguous direction in the requested scope. / 지정 범위의 방향이 하나로 정해지는지 확인한다.
     * @param scope SDP session or media level / SDP 세션 또는 미디어 범위
     * @return explicit direction or null / 명시한 방향 또는 null */
    private static Direction direction(SdpDescription.Section scope) {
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
    private static boolean flag(SdpDescription.Section scope, String name) {
        List<String> values = scope.getAttributes(name);
        if (values.size() > 1 || (!values.isEmpty() && values.get(0) != null)) {
            throw new IllegalArgumentException("Invalid RTP flag " + name);
        }
        return !values.isEmpty();
    }

    /** Matches a payload identifier to its declared VP8 90 kHz clock mapping. / 페이로드 식별자와 선언한 VP8 90kHz 시계 매핑을 대조한다.
     * @param section video media level / 영상 미디어 범위
     * @param format payload format token / 페이로드 형식 토큰
     * @return true for a declared VP8 mapping / 선언한 VP8 매핑이면 true */
    private static boolean vp8(SdpDescription.Section section, String format) {
        String encoding = null;
        for (String attribute : section.getAttributes("rtpmap")) { // 같은 페이로드의 중복 매핑이 선택을 모호하게 만들지 않게 한다.
            String[] words = words(attribute);
            if (words.length > 0 && format.equals(words[0])) {
                if (words.length != 2 || encoding != null) {
                    throw new IllegalArgumentException("Invalid VP8 RTP payload mapping");
                }
                encoding = words[1];
            }
        }
        return "VP8/90000".equalsIgnoreCase(encoding);
    }

    /** Reads the payload-specific or wildcard picture loss feedback declaration. / 페이로드별 또는 와일드카드 화면 손실 피드백 선언을 읽는다.
     * @param section video media level / 비디오 미디어 범위
     * @param payload selected VP8 framing number / 선택 VP8 프레이밍 번호
     * @return true when nack pli was offered / nack pli를 제안했으면 true */
    private static boolean pictureLoss(SdpDescription.Section section, int payload) {
        String format = Integer.toString(payload);
        for (String attribute : section.getAttributes("rtcp-fb")) { // 다른 페이로드의 PLI는 선택 매핑에 적용하지 않는다.
            String[] words = words(attribute);
            if (words.length == 3 && (format.equals(words[0]) || "*".equals(words[0]))
                    && "nack".equals(words[1]) && "pli".equals(words[2])) {
                return true;
            }
        }
        return false;
    }

    /** Reads the first primary media source, preferring the primary source of a FID pair. / FID 쌍의 기본 출처를 우선해 처음 알린 미디어 출처를 읽는다.
     * @param section video media level / 영상 미디어 범위
     * @return primary SSRC or minus one if no source is announced / 기본 SSRC 또는 알린 출처가 없으면 -1 */
    private static long source(SdpDescription.Section section) {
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
    private static String[] words(String attribute) {
        return attribute == null ? new String[0] : attribute.split("[ \t]+");
    }

    /** Reads a bounded unsigned decimal token. / 범위가 있는 부호 없는 십진 토큰을 읽는다.
     * @param token SDP token / SDP 토큰
     * @param limit maximum accepted value / 허용 최댓값
     * @return number or minus one if invalid / 숫자 또는 잘못된 경우 -1 */
    private static int decimal(String token, int limit) {
        return (int) decimal(token, (long) limit);
    }

    /** Reads an ASCII decimal value without overflow. / 넘침 없이 ASCII 십진 값을 읽는다.
     * @param token SDP token / SDP 토큰
     * @param limit maximum accepted value / 허용 최댓값
     * @return number or minus one if invalid / 숫자 또는 잘못된 경우 -1 */
    private static long decimal(String token, long limit) {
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
