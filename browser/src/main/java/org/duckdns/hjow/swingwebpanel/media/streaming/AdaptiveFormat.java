package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Recognized manifest formats and the codecs available to their playback routes. / 인식하는 매니페스트 형식과 재생 경로에 쓸 수 있는 코덱. */
public enum AdaptiveFormat {
    /** HTTP Live Streaming playlist. / HTTP Live Streaming 플레이리스트. */
    HLS("application/vnd.apple.mpegurl"),
    /** MPEG-DASH media presentation description. / MPEG-DASH 미디어 프레젠테이션 설명. */
    DASH("application/dash+xml");

    /** Preferred MIME type for this format. / 이 형식의 기본 MIME 유형. */
    private final String mime;

    /** Stores the format's MIME type. / 형식의 MIME 유형을 보관한다. */
    AdaptiveFormat(String mime) {
        this.mime = mime;
    }

    /** Returns the preferred manifest MIME type. / 기본 매니페스트 MIME 유형을 반환한다. */
    public String mime() {
        return mime;
    }

    /** Recognizes an explicit manifest type, or a filename when a response has a generic type. / 명시적 매니페스트 유형이나 일반 응답 유형의 파일 이름을 판별한다. */
    public static AdaptiveFormat detect(String type, String address) {
        String mime = AudioDecoders.normalizeMime(type);
        if ("application/vnd.apple.mpegurl".equals(mime) || "application/x-mpegurl".equals(mime)
                || "audio/mpegurl".equals(mime) || "audio/x-mpegurl".equals(mime)) {
            return HLS;
        }
        if ("application/dash+xml".equals(mime)) {
            return DASH;
        }
        if (address == null || mime != null && !"application/octet-stream".equals(mime)
                && !"text/plain".equals(mime) && !"application/xml".equals(mime) && !"text/xml".equals(mime)) {
            return null;
        }
        String file = UrlUtil.stripFragment(address).split("\\?", 2)[0].toLowerCase(Locale.ENGLISH);
        return file.endsWith(".m3u8") ? HLS : file.endsWith(".mpd") ? DASH : null;
    }

    /** Returns the HTML type answer for a recognized manifest declaration. / 인식한 매니페스트 선언에 대한 HTML 유형 답을 반환한다. */
    public String canPlayType(String declaration, VideoProvider video) {
        String codecs = AudioDecoders.codecsParameter(declaration);
        return codecs == null ? "maybe" : supportsCodecs(codecs, video) ? "probably" : "";
    }

    /** Checks that every advertised codec has a route supported by the active deployment. / 모든 표기 코덱에 현재 배포의 실제 재생 경로가 있는지 확인한다. */
    boolean supportsCodecs(String codecs, VideoProvider video) {
        if (codecs == null || codecs.isEmpty()) {
            return codecs == null;
        }
        for (String field : codecs.split(",", -1)) { // 목록의 모든 코덱을 개별적으로 평가한다.
            String codec = field.trim().toLowerCase(Locale.ENGLISH);
            if ("flac".equals(codec) || "mp3".equals(codec)) {
                continue;
            }
            if (this == DASH && ("opus".equals(codec) || "vorbis".equals(codec)
                    || isVideoCodec(codec) && video != null && !video.canPlayType("video/webm; codecs=" + codec).isEmpty())) {
                continue;
            }
            return false;
        }
        return true;
    }

    /** Recognizes video codecs implemented by the WebM provider. / WebM 공급자가 구현하는 영상 코덱을 확인한다. */
    static boolean isVideoCodec(String codec) {
        return "vp8".equals(codec) || codec.startsWith("vp08") || "vp9".equals(codec)
                || codec.startsWith("vp09") || codec.startsWith("av01") || "av1".equals(codec);
    }
}
