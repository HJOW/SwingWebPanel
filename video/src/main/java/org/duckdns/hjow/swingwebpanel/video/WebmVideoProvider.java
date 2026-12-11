package org.duckdns.hjow.swingwebpanel.video;

import java.io.IOException;
import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;

/** Entry point loaded by the browser when video playback is enabled. / 영상 재생 활성화 시 브라우저가 로드하는 진입점. */
public final class WebmVideoProvider implements VideoProvider {

    /** Creates the provider using the shared pure Java decoders. / 공용 순수 Java 복호기를 사용하는 공급자를 만든다. */
    public WebmVideoProvider() {
    }

    /** Checks WebM and supported codec strings. / WebM과 지원 코덱 문자열을 확인한다. */
    public String canPlayType(String type) {
        if (!"video/webm".equals(AudioDecoders.normalizeMime(type))) {
            return "";
        }
        String codecs = AudioDecoders.codecsParameter(type);
        if (codecs == null || codecs.trim().length() == 0) {
            return "maybe";
        }
        boolean video = false;
        for (String value : codecs.split(",", -1)) { // 나열된 영상과 음성 코덱을 확인한다.
            String codec = value.trim().toLowerCase(Locale.ENGLISH);
            if ("av01".equals(codec) || codec.matches("av01\\.0\\.[0-9]{2}[mh]\\.08(\\.[01]\\.11[0-3]\\.[0-9]{2}\\.[0-9]{2}\\.[0-9]{2}\\.[01])?")) {
                if (video) {
                    return "";
                }
                video = true;
            } else if (!"opus".equals(codec) && !"vorbis".equals(codec)) {
                return "";
            }
        }
        return video ? "probably" : "maybe";
    }

    /** Opens the video and optionally its supported audio track. / 영상과 선택적으로 그 지원 오디오 트랙을 연다. */
    public VideoSource open(MediaData encoded) throws MediaException {
        ByteSource input;
        try {
            input = encoded.open();
        } catch (IOException error) {
            throw new MediaException(MediaException.Kind.ACCESS_FAILED, "cannot open WebM video", error);
        }
        PcmSource audio = null;
        boolean success = false;
        try {
            WebmAv1Video video = new WebmAv1Video(input);
            if (video.audioStartNanos() != Long.MIN_VALUE) {
                audio = AudioDecoders.openMedia(encoded, "audio/webm", DecodeLimits.DEFAULT);
            }
            VideoSource result = new WebmVideoSource(input, video, audio);
            success = true;
            return result;
        } finally {
            // 생성 도중 실패하면 아직 반환하지 않은 입력과 오디오를 닫는다.
            if (!success) {
                try {
                    if (audio != null) {
                        audio.close();
                    }
                } finally {
                    input.close();
                }
            }
        }
    }
}
