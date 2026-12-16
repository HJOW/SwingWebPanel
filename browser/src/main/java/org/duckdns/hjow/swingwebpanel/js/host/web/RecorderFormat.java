package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.media.OptionalMedia;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;

/** Describes MediaRecorder MIME types supported by the active modules. / 현재 모듈이 지원하는 MediaRecorder MIME 유형을 설명한다. */
final class RecorderFormat {
    /** Audio recording codecs, when installed. / 설치된 경우의 오디오 녹음 코덱. */
    static final RecordingAudioFactory AUDIO_ENCODERS = OptionalMedia.load(
            "org.duckdns.hjow.swingwebpanel.js.host.web.OptionalRecordingAudioFactory", RecordingAudioFactory.class);

    /** Whether the recorder produces Ogg pages instead of WebM clusters. / 녹음기가 Ogg 페이지를 만드는지 여부. */
    final boolean ogg;
    /** Whether a selected audio track uses lossless FLAC. / 선택 오디오 트랙이 무손실 FLAC을 사용하는지 여부. */
    final boolean flac;
    /** Whether this format permits a VP8 video track. / 이 형식에서 VP8 영상 트랙을 허용하는지 여부. */
    final boolean video;
    /** Whether this format permits audio tracks. / 이 형식에서 오디오 트랙을 허용하는지 여부. */
    final boolean audio;

    /** Stores the available codecs for one MIME declaration. / 한 MIME 선언에서 사용할 수 있는 코덱을 보관한다. */
    private RecorderFormat(boolean ogg, boolean flac, boolean video, boolean audio) {
        this.ogg = ogg;
        this.flac = flac;
        this.video = video;
        this.audio = audio;
    }

    /** Returns the format for an explicit supported declaration, or null. / 지원하는 명시 선언의 형식 또는 null을 반환한다. */
    static RecorderFormat explicit(String declaration, boolean videoAvailable) {
        String mime = AudioDecoders.normalizeMime(declaration);
        boolean video = "video/webm".equals(mime);
        boolean ogg = "audio/ogg".equals(mime);
        boolean audioAvailable = AUDIO_ENCODERS != null;
        if (video && !videoAvailable || !video && !ogg && !"audio/webm".equals(mime)) {
            return null;
        }
        String codecs = AudioDecoders.codecsParameter(declaration);
        if (codecs == null) {
            return video || audioAvailable ? new RecorderFormat(ogg, false, video, audioAvailable) : null;
        }
        boolean vp8 = false;
        boolean vorbis = false;
        boolean flac = false;
        for (String raw : codecs.split(",", -1)) { // 선언에 나열된 코덱을 컨테이너에 따라 하나씩 확인한다.
            String name = raw.trim().toLowerCase(Locale.ENGLISH);
            if ("vp8".equals(name) && video && !vp8) {
                vp8 = true;
            } else if (audioAvailable && "vorbis".equals(name) && !vorbis && !flac) {
                vorbis = true;
            } else if (audioAvailable && "flac".equals(name) && ogg && !vorbis && !flac) {
                flac = true;
            } else {
                return null;
            }
        }
        return video == vp8 && (vp8 || vorbis || flac) ? new RecorderFormat(ogg, flac, video, vorbis || flac) : null;
    }

    /** Uses installed Vorbis and VP8 encoders for the requested tracks. / 요청 트랙에 설치된 Vorbis와 VP8 인코더를 사용한다. */
    static RecorderFormat defaultFormat(boolean hasVideo, boolean videoAvailable) {
        boolean audioAvailable = AUDIO_ENCODERS != null;
        return (hasVideo ? !videoAvailable : !audioAvailable) ? null : new RecorderFormat(false, false, hasVideo, audioAvailable);
    }

    /** Returns the MIME type of the tracks recorded in this session. / 이 세션이 녹음하는 트랙의 MIME 유형을 반환한다. */
    String mime(boolean actualVideo, boolean actualAudio) {
        if (actualVideo) {
            return actualAudio ? "video/webm;codecs=vp8,vorbis" : "video/webm;codecs=vp8";
        }
        return (ogg ? "audio/ogg" : "audio/webm") + (flac ? ";codecs=flac" : ";codecs=vorbis");
    }
}
