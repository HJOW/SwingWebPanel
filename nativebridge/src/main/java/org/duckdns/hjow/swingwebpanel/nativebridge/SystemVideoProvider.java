package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;

/** Matches installed decoders to container and codec declarations.
 * 설치한 디코더와 컨테이너 및 코덱 선언을 대조한다. */
final class SystemVideoProvider implements TrackPlayback.VideoTracks {
    /** H.264 registration bit. / H.264 등록 비트다. */
    static final int AVC = 1;
    /** H.265 registration bit. / H.265 등록 비트다. */
    static final int HEVC = 2;
    /** VP8 registration bit. / VP8 등록 비트다. */
    static final int VP8 = 4;
    /** VP9 registration bit. / VP9 등록 비트다. */
    static final int VP9 = 8;
    /** AV1 registration bit. / AV1 등록 비트다. */
    static final int AV1 = 16;
    /** AAC registration bit. / AAC 등록 비트다. */
    static final int AAC = 32;
    /** Opus registration bit. / Opus 등록 비트다. */
    static final int OPUS = 64;
    /** Vorbis registration bit. / Vorbis 등록 비트다. */
    static final int VORBIS = 128;
    /** MP3 registration bit. / MP3 등록 비트다. */
    static final int MP3 = 256;
    /** FLAC registration bit. / FLAC 등록 비트다. */
    static final int FLAC = 512;
    /** Video subtypes in WebM. / WebM에 쓰는 비디오 형식이다. */
    private static final int WEBM = VP8 | VP9 | AV1;
    /** Video subtypes in MP4. / MP4에 쓰는 비디오 형식이다. */
    private static final int MP4 = AVC | HEVC | AV1 | VP9;
    /** GStreamer demultiplexer registration bits. / GStreamer 컨테이너 분리기 등록 비트다. */
    private static final int ISO_DEMUX = 1024, WEBM_DEMUX = 2048;
    /** Registration snapshot for this process. / 프로세스에서 확인한 등록 상태다. */
    private final int installed;

    /** Creates a provider from an explicit registration set.
     * 확인한 등록 정보로 공급자를 생성한다.
     * @param flags decoder bits / 디코더 비트 */
    SystemVideoProvider(int flags) {
        // Media Foundation은 컨테이너 처리 여부를 실제 열기에서 확인한다.
        installed = (flags & (ISO_DEMUX | WEBM_DEMUX)) == 0 ? flags | ISO_DEMUX | WEBM_DEMUX : flags;
    }

    /** Queries the native layer lazily. / 필요할 때 네이티브 계층을 조회한다.
     * @return usable provider or null / 가용 공급자 또는 null */
    static SystemVideoProvider create() {
        SystemVideoProvider provider = new SystemVideoProvider(NativeBridgeLoader.decoderFlags());
        return provider.canPlayType("video/mp4").length() + provider.canPlayType("video/webm").length() > 0
                ? provider : null;
    }

    /** Parses a single declared codec, keeping unknown profiles unsupported.
     * 선언한 코덱 하나를 판정하고 미지의 프로파일을 제외한다.
     * @param value normalized codec / 정규화한 코덱
     * @param mp4 ISO media container / ISO 미디어 컨테이너 여부
     * @return registration bit or zero / 등록 비트 또는 0 */
    private static int codec(String value, boolean mp4) {
        if (mp4) {
            if (value.matches("avc[13]([.](42|4d|58|64)[0-9a-f]{4})?")) return AVC;
            if (value.matches("(hvc1|hev1)([.][12][.][0-9a-f]{1,8}[.][lh][0-9]{1,3}([.][0-9a-f]{1,2}){0,6})?")) return HEVC;
            if (value.matches("mp4a[.]40[.](2|5|29)")) return AAC;
            if ("mp4a.6b".equals(value) || "mp3".equals(value)) return MP3;
            if ("flac".equals(value)) return FLAC;
        } else {
            if ("vp8".equals(value) || "vp8.0".equals(value)) return VP8;
            if ("vp9".equals(value) || "vp9.0".equals(value)) return VP9;
            if ("vorbis".equals(value)) return VORBIS;
        }
        if ("opus".equals(value)) return OPUS;
        if ("vp09".equals(value)) return VP9;
        if ("av01".equals(value)) return AV1;
        // RGB 출력은 SDR이다. PQ·HLG와 프로파일에 맞지 않는 비트 깊이를 광고하지 않는다.
        if (value.matches("vp09[.](00[.][0-9]{2}[.]08|02[.][0-9]{2}[.](10|12))"
                + "([.]0[01][.][0-9]{2}[.][0-9]{2}[.][0-9]{2}[.]0[01])?")) {
            String[] fields = value.split("[.]");
            return fields.length > 6 && hdr(fields[6]) ? 0 : VP9;
        }
        if (value.matches("av01[.]0[.][0-9]{2}[mh][.](08|10)"
                + "([.][01][.]11[0-3][.][0-9]{2}[.][0-9]{2}[.][0-9]{2}[.][01])?")) {
            String[] fields = value.split("[.]");
            return fields.length > 7 && hdr(fields[7]) ? 0 : AV1;
        }
        return 0;
    }

    /** Checks the declared transfer characteristic. / 선언한 전달 특성을 확인한다.
     * @param transfer transfer code / 전달 특성 코드
     * @return true for PQ and HLG / PQ·HLG인 경우 참 */
    private static boolean hdr(String transfer) {
        return "16".equals(transfer) || "18".equals(transfer);
    }

    /** Reports tentative support until the system accepts the actual source.
     * 시스템이 실제 소스를 열기 전까지는 가능성만 표시한다. */
    public String canPlayType(String type) {
        String mime = AudioDecoders.normalizeMime(type);
        boolean mp4 = "video/mp4".equals(mime);
        if (!mp4 && !"video/webm".equals(mime)) return "";
        int allowed = mp4 ? MP4 : WEBM;
        if ((installed & (mp4 ? ISO_DEMUX : WEBM_DEMUX)) == 0 || (installed & allowed) == 0) return "";
        String codecs = AudioDecoders.codecsParameter(type);
        if (codecs == null || codecs.trim().length() == 0) return "maybe";
        int seen = 0;
        // 영상과 음성 중 하나라도 선언과 맞지 않으면 해당 조합을 광고하지 않는다.
        for (String item : codecs.split(",", -1)) {
            int bit = codec(item.trim().toLowerCase(Locale.ENGLISH), mp4);
            if ((installed & bit) == 0 || ((bit & allowed) != 0 && (seen & allowed) != 0)) return "";
            seen |= bit;
        }
        return (seen & allowed) != 0 ? "maybe" : "";
    }

    /** Opens local bytes without fetching another URL. / 주소를 다시 요청하지 않고 받은 바이트를 연다. */
    public VideoSource open(MediaData encoded) throws MediaException {
        return SystemVideoSource.open(encoded);
    }

    /** Opens a native video and publishes the selectable tracks.
     * 시스템 영상을 열고 선택 가능한 트랙을 공개한다.
     * @param encoded input data / 입력 자료
     * @param tracks playback selection / 재생 선택
     * @return native video source / 시스템 비디오 소스
     * @throws MediaException on invalid media / 미디어 오류 시 */
    public VideoSource openTracks(MediaData encoded, TrackPlayback tracks) throws MediaException {
        return SystemVideoSource.open(encoded, tracks);
    }
}
