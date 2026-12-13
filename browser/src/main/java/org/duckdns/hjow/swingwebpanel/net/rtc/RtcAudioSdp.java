package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.List;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcRtpAttributes.Direction;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.G711Payload;

/** Selects a mono G.711 audio section in WebRTC SDP. / WebRTC SDP에서 모노 G.711 오디오 섹션을 고른다. */
final class RtcAudioSdp {
    /** Selected media section index. / 선택 미디어 섹션 순번. */
    final int index;
    /** Identifier of that media section. / 미디어 섹션 식별자. */
    final String mid;
    /** Negotiated RTP payload number. / 협상 RTP 페이로드 번호. */
    final int payloadType;
    /** Encoding selected for the payload. / 페이로드에 선택한 부호화. */
    final G711Payload encoding;
    /** Announced local send and receive permissions. / 알린 로컬 송수신 권한. */
    final Direction direction;
    /** Announced source identifier or minus one if absent. / 알린 출처 식별자. 없으면 -1. */
    final long source;

    /** Reads the common attributes of the selected encoding. / 선택 부호화의 공통 속성을 읽는다.
     * @param index media section index / 미디어 섹션 순번
     * @param media selected section / 선택 섹션
     * @param session enclosing session / 상위 세션
     * @param payloadType RTP payload number / RTP 페이로드 번호
     * @param encoding G.711 encoding / G.711 부호화 */
    private RtcAudioSdp(int index, SdpDescription.Media media, SdpDescription.Section session, int payloadType, G711Payload encoding) {
        this.index = index;
        List<String> mids = media.getAttributes("mid");
        String selected = mids.size() == 1 ? mids.get(0) : null;
        if (selected == null || selected.length() == 0 || selected.indexOf(' ') >= 0 || selected.indexOf('\t') >= 0) {
            throw new IllegalArgumentException("The audio section requires a single mid");
        }
        mid = selected;
        this.payloadType = payloadType;
        this.encoding = encoding;
        Direction mediaDirection = RtcRtpAttributes.direction(media);
        Direction announced = mediaDirection == null ? RtcRtpAttributes.direction(session) : mediaDirection;
        direction = announced == null ? Direction.SEND_RECEIVE : announced;
        source = RtcRtpAttributes.source(media);
    }

    /** Finds the first compatible secure audio section. / 처음 호환되는 보안 오디오 섹션을 찾는다.
     * @param description offer or answer / 제안 또는 응답
     * @return selected attributes or null without such a section / 선택 속성, 해당 섹션이 없으면 null */
    static RtcAudioSdp read(SdpDescription description) {
        return read(description, false);
    }

    /** Selects an audio section for independent or bundled negotiation. / 독립 또는 BUNDLE 협상에 사용할 오디오 섹션을 고른다.
     * @param description offer or answer / 제안 또는 응답
     * @param bundledOffer whether to allow bundle-only ports / BUNDLE 전용 포트의 허용 여부
     * @return supported audio section or null / 지원 오디오 섹션 또는 null */
    static RtcAudioSdp read(SdpDescription description, boolean bundledOffer) {
        // 처음 호환되는 활성 오디오 섹션에서 피어의 페이로드 선호 순서를 사용한다.
        for (int i = 0; i < description.getMedia().size(); i++) {
            RtcAudioSdp audio = readMedia(description, i, -1, bundledOffer);
            if (audio != null) {
                return audio;
            }
        }
        return null;
    }

    /** Matches an active answer's codec, index and permissions to the offer. / 활성 응답의 코덱·위치·권한을 제안과 대조한다.
     * @param offer original offer / 원래 제안
     * @param answer response description / 응답 설명
     * @return negotiated response or null without audio / 협상한 응답, 오디오가 없으면 null */
    static RtcAudioSdp accepted(SdpDescription offer, SdpDescription answer) {
        RtcAudioSdp selected = read(answer);
        if (selected == null) {
            return null;
        }
        RtcAudioSdp proposed = offered(offer, selected);
        if (proposed == null || !selected.mid.equals(proposed.mid) || selected.encoding != proposed.encoding
                || (selected.direction.send && !proposed.direction.receive)
                || (selected.direction.receive && !proposed.direction.send)) {
            throw new IllegalArgumentException("The G.711 answer does not match the offer");
        }
        return selected.direction.send || selected.direction.receive ? selected : null;
    }

    /** Retrieves the matching offered section for an already accepted encoding. / 이미 수락한 부호화와 일치하는 제안 섹션을 가져온다.
     * @param offer original offer / 원래 제안
     * @param answer accepted section / 수락한 섹션
     * @return matching offered media / 일치하는 제안 미디어 */
    static RtcAudioSdp offered(SdpDescription offer, RtcAudioSdp answer) {
        return readMedia(offer, answer.index, answer.payloadType, true);
    }

    /** Checks one media section for a supported static or dynamic number. / 미디어 섹션 하나에서 지원 고정 또는 동적 번호를 찾는다.
     * @param description offer or answer / 제안 또는 응답
     * @param index media index / 미디어 순번
     * @param required wanted payload number or minus one / 필요한 페이로드 번호 또는 -1
     * @param bundledOffer whether a bundle-only port is eligible / BUNDLE 전용 포트가 허용되는지 여부
     * @return one selected encoding or null / 선택 부호화 하나 또는 null */
    private static RtcAudioSdp readMedia(SdpDescription description, int index, int required, boolean bundledOffer) {
        if (index >= description.getMedia().size()) {
            return null;
        }
        SdpDescription.Media media = description.getMedia().get(index);
        if (!"audio".equals(media.getKind()) || !RtcRtpAttributes.PROFILE.equals(media.getProtocol())
                || !RtcBundleSdp.rtpPort(description, media, bundledOffer)
                || !RtcRtpAttributes.flag(media, "rtcp-mux")) {
            return null;
        }
        for (String format : media.getFormats()) { // 알 수 없는 페이로드는 건너뛰고 다음 제안 값을 검사한다.
            int number = RtcRtpAttributes.decimal(format, 127);
            if (number < 0 || (required >= 0 && number != required)) {
                continue;
            }
            G711Payload selected = encoding(media, format, number);
            if (selected != null) {
                return new RtcAudioSdp(index, media, description.getSession(), number, selected);
            }
        }
        return null;
    }

    /** Reads a supported G.711 mapping rather than assuming that a dynamic number identifies a codec. / 지원 G.711 매핑으로 동적 번호의 부호화를 판별한다.
     * @param media audio section / 오디오 섹션
     * @param format payload token / 페이로드 토큰
     * @param number parsed payload number / 해석한 페이로드 번호
     * @return matching encoder or null / 일치하는 부호화 또는 null */
    private static G711Payload encoding(SdpDescription.Media media, String format, int number) {
        String mapping = null;
        for (String attribute : media.getAttributes("rtpmap")) { // 같은 번호를 두 번 매핑한 설명은 거부한다.
            String[] words = RtcRtpAttributes.words(attribute);
            if (words.length > 0 && format.equals(words[0])) {
                if (words.length != 2 || mapping != null) {
                    throw new IllegalArgumentException("Invalid audio RTP payload mapping");
                }
                mapping = words[1];
            }
        }
        for (G711Payload mode : G711Payload.values()) { // 8000 Hz 모노인 경우에만 해당 G.711 형식을 사용한다.
            if (number == mode.getStaticNumber() && mapping == null) {
                return mode;
            }
            String codec = mode.name() + "/" + G711Payload.CLOCK_RATE;
            if ((number == mode.getStaticNumber() || number >= 96)
                    && (codec.equalsIgnoreCase(mapping) || (codec + "/1").equalsIgnoreCase(mapping))) {
                return mode;
            }
        }
        return null;
    }
}
