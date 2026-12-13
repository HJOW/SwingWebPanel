package org.duckdns.hjow.swingwebpanel.net.rtc;

import static org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.decimal;
import static org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.direction;
import static org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.flag;
import static org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.source;
import static org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.words;

import java.util.List;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.Direction;

/** Describes a selectable VP8 stream and its RTCP feedback in JSEP SDP. / JSEP SDP에서 선택할 수 있는 VP8 스트림과 RTCP 피드백을 설명한다. */
final class RtcVp8Sdp {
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
        return read(description, requestedPayload, false);
    }

    /** Selects a video section for independent or bundled negotiation. / 독립 또는 BUNDLE 협상에 사용할 비디오 섹션을 고른다.
     * @param description offer or answer / 제안 또는 응답
     * @param requestedPayload wanted payload type or minus one / 필요한 페이로드 유형 또는 -1
     * @param bundledOffer whether a bundle-only port is eligible / BUNDLE 전용 포트가 허용되는지 여부
     * @return supported video section or null / 지원 비디오 섹션 또는 null */
    static RtcVp8Sdp read(SdpDescription description, int requestedPayload, boolean bundledOffer) {
        List<SdpDescription.Media> media = description.getMedia();
        for (int index = 0; index < media.size(); index++) { // 지원 프로파일과 RTCP 다중화를 광고한 활성 영상만 확인한다.
            RtcVp8Sdp video = readMedia(description, index, requestedPayload, bundledOffer);
            if (video != null) {
                return video;
            }
        }
        return null;
    }

    /** Reads the format within one media section. / 미디어 섹션 하나에서 형식을 읽는다.
     * @param description offer or answer / 제안 또는 응답
     * @param index media section index / 미디어 섹션 순번
     * @param requestedPayload wanted payload type or minus one / 필요한 페이로드 유형 또는 -1
     * @param bundledOffer whether a bundle-only port is eligible / BUNDLE 전용 포트가 허용되는지 여부
     * @return supported VP8 attributes or null / 지원 VP8 속성 또는 null */
    private static RtcVp8Sdp readMedia(SdpDescription description, int index, int requestedPayload, boolean bundledOffer) {
        SdpDescription.Media section = description.getMedia().get(index);
        if (!"video".equals(section.getKind()) || !RtcRtpAttributes.PROFILE.equals(section.getProtocol())
                || !RtcBundleSdp.rtpPort(description, section, bundledOffer) || !flag(section, "rtcp-mux")) {
            return null;
        }
        for (String format : section.getFormats()) { // 피어가 m= 줄에서 선호한 페이로드 순서를 따른다.
            int payload = decimal(format, 127);
            if (payload >= 96 && (requestedPayload < 0 || payload == requestedPayload) && vp8(section, format)) {
                return new RtcVp8Sdp(index, section, description.getSession(), payload);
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
        RtcVp8Sdp proposed = offered(offer, selected);
        if (proposed == null) {
            throw new IllegalArgumentException("The VP8 answer selected an unoffered format");
        }
        return negotiated(proposed, selected) ? selected : null;
    }

    /** Reads the exact offered section matching a selected answer. / 선택 응답과 정확히 대응하는 제안 섹션을 읽는다.
     * @param offer original offer / 원래 제안
     * @param answer selected VP8 answer section / 선택한 VP8 응답 섹션
     * @return offered VP8 attributes or null / 제안한 VP8 속성 또는 null */
    static RtcVp8Sdp offered(SdpDescription offer, RtcVp8Sdp answer) {
        return answer.index >= offer.getMedia().size() ? null : readMedia(offer, answer.index, answer.payloadType, true);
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

}
