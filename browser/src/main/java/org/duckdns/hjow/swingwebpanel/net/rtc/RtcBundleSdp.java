package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Selects the tagged transport of an audio/video BUNDLE. / 오디오·비디오 BUNDLE의 태그가 지정한 전송을 선택한다. */
final class RtcBundleSdp {
    /** Prevents construction of this SDP helper. / 이 SDP 보조 클래스의 생성을 막는다. */
    private RtcBundleSdp() {
    }

    /** Finds the one advertised BUNDLE containing a media identifier. / 미디어 식별자를 포함하는 하나의 BUNDLE을 찾는다.
     * @param session SDP session attributes / SDP 세션 속성
     * @param mid section identifier / 섹션 식별자
     * @return ordered members or an empty list / 정렬된 구성원 또는 빈 목록 */
    static List<String> group(SdpDescription.Section session, String mid) {
        List<String> selected = new ArrayList<String>();
        if (mid == null) {
            return selected;
        }
        for (String group : session.getAttributes("group")) { // 지정한 MID를 포함하는 정확한 토큰 집합을 찾는다.
            String[] words = RtcRtpAttributes.words(group);
            if (words.length < 2 || !"BUNDLE".equals(words[0])) {
                continue;
            }
            Set<String> members = new LinkedHashSet<String>();
            for (int i = 1; i < words.length; i++) { // 태그 선택에 쓰는 첫 항목을 보존한다.
                members.add(words[i]);
            }
            if (members.contains(mid)) {
                if (members.size() != words.length - 1 || !selected.isEmpty()) {
                    throw new IllegalArgumentException("Ambiguous SDP BUNDLE membership");
                }
                selected.addAll(members);
            }
        }
        return selected;
    }

    /** Tests whether an RTP section can join the offer's bundle. / RTP 섹션이 제안의 BUNDLE에 들어갈 수 있는지 검사한다.
     * @param description SDP description / SDP 설명
     * @param media RTP media section / RTP 미디어 섹션
     * @param bundleOnly whether to consider a bundled-only offer section / BUNDLE 전용 제안 섹션을 고려할지 여부
     * @return true for an active or eligible bundle-only port / 활성 또는 이용 가능한 BUNDLE 전용 포트이면 true */
    static boolean rtpPort(SdpDescription description, SdpDescription.Media media, boolean bundleOnly) {
        if (media.getPort() != 0) {
            return true;
        }
        if (!bundleOnly || !RtcRtpAttributes.flag(media, "bundle-only")) {
            return false;
        }
        List<String> members = group(description.getSession(), RtcSdpTransport.one(media, "mid"));
        return members.size() > 1 && !members.get(0).equals(RtcSdpTransport.one(media, "mid"));
    }

    /** Chooses a usable tag for an audio/video answer. / 오디오·비디오 응답에 쓸 수 있는 태그를 고른다.
     * @param offer original offer / 원래 제안
     * @param audio supported audio section / 지원 오디오 섹션
     * @param video supported video section / 지원 비디오 섹션
     * @return tag section index, or minus one if a common transport is unavailable / 태그 섹션 순번. 공통 전송이 없으면 -1 */
    static int offerTag(SdpDescription offer, RtcAudioSdp audio, RtcVp8Sdp video) {
        if (audio == null || video == null || audio.payloadType == video.payloadType
                || sourceCollision(audio.source, video.source)) {
            return -1;
        }
        List<String> group = group(offer.getSession(), audio.mid);
        if (!group.contains(video.mid)) {
            return -1;
        }
        for (String mid : group) { // BUNDLE 전용 포트는 독립 전송의 태그가 될 수 없다.
            int index = audio.mid.equals(mid) ? audio.index : video.mid.equals(mid) ? video.index : -1;
            if (index >= 0 && offer.getMedia().get(index).getPort() != 0) {
                return index;
            }
        }
        return -1;
    }

    /** Validates that an answer with two streams selected a common transport. / 두 스트림의 응답이 공통 전송을 선택했는지 검증한다.
     * @param offer original offer / 원래 제안
     * @param answer finalized answer / 확정 응답
     * @param audio accepted G.711 section or null / 수락한 G.711 섹션 또는 null
     * @param video accepted VP8 section or null / 수락한 VP8 섹션 또는 null
     * @return media index of the common transport or minus one for a single media section / 공통 전송의 미디어 순번. 섹션이 하나면 -1 */
    static int acceptedTag(SdpDescription offer, SdpDescription answer, RtcAudioSdp audio, RtcVp8Sdp video) {
        if (audio == null || video == null) {
            int single = audio != null ? audio.index : video != null ? video.index : -1;
            if (single >= 0 && offer.getMedia().get(single).getPort() == 0) {
                throw new IllegalArgumentException("A bundle-only section cannot be accepted by itself");
            }
            return -1;
        }
        RtcAudioSdp offeredAudio = RtcAudioSdp.offered(offer, audio);
        RtcVp8Sdp offeredVideo = RtcVp8Sdp.offered(offer, video);
        List<String> group = group(answer.getSession(), audio.mid);
        if (offerTag(offer, offeredAudio, offeredVideo) < 0 || !group.contains(video.mid)
                || sourceCollision(audio.source, video.source)) {
            throw new IllegalArgumentException("Media sections require one BUNDLE transport with distinct RTP sources and payload types");
        }
        String first = group.get(0);
        int tag = audio.mid.equals(first) ? audio.index : video.mid.equals(first) ? video.index : -1;
        if (tag < 0 || offer.getMedia().get(tag).getPort() == 0) {
            throw new IllegalArgumentException("Invalid tagged section for bundled RTP");
        }
        return tag;
    }

    /** Checks the equality of two advertised RTP sources. / 발표한 RTP 출처 둘이 같은지 검사한다.
     * @param left first SSRC or minus one / 첫 SSRC 또는 -1
     * @param right second SSRC or minus one / 두 번째 SSRC 또는 -1
     * @return true when both advertise the same source / 양쪽이 같은 출처를 발표하면 true */
    private static boolean sourceCollision(long left, long right) {
        return left != -1 && left == right;
    }

    /** Parses an active section's usable transport, finding its tag if it has no separate values. / 활성 섹션의 전송을 해석하고 독립 속성이 없으면 태그를 찾는다.
     * @param description parsed SDP / 해석된 SDP
     * @param index media section index / 미디어 섹션 순번
     * @param offer true if this is an offer / 제안이면 true
     * @return validated ICE and DTLS parameters / 검증된 ICE 및 DTLS 매개변수 */
    static RtcSdpTransport transport(SdpDescription description, int index, boolean offer) {
        SdpDescription.Section session = description.getSession();
        SdpDescription.Media media = description.getMedia().get(index);
        // 응답의 비태그 섹션은 ICE 속성을 반복할 수 있어도 DTLS 설정·인증서는 태그를 따른다.
        if (!offer || media.getPort() == 0 || RtcSdpTransport.one(media, session, "ice-ufrag") == null
                || RtcSdpTransport.one(media, session, "setup") == null) {
            List<String> group = group(session, RtcSdpTransport.one(media, "mid"));
            if (!group.isEmpty()) {
                for (SdpDescription.Media candidate : description.getMedia()) { // 포트가 열려 있는 태그 섹션만 공통 전송을 제공한다.
                    if (candidate.getPort() != 0 && candidate.getAttributes("mid").contains(group.get(0))) {
                        return new RtcSdpTransport(candidate, session, offer);
                    }
                }
            }
        }
        return new RtcSdpTransport(media, session, offer);
    }
}
