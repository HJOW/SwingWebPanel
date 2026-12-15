package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoDecoder;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoEncoder;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;
import org.duckdns.hjow.swingwebpanel.video.vp8.Vp8KeyFrameEncoder;

/** Entry point loaded by the browser when video playback is enabled. / 영상 재생 활성화 시 브라우저가 로드하는 진입점. */
public final class WebmVideoProvider implements LiveVideoEncoder {

    /** Creates the provider using the shared pure Java decoders. / 공용 순수 Java 복호기를 사용하는 공급자를 만든다. */
    public WebmVideoProvider() {
    }

    /** Opens a VP8 decoder for one live track. / 실시간 트랙 하나의 VP8 복호기를 연다.
     * @return decoder with independent references / 참조가 독립된 복호기 */
    public LiveVideoDecoder openVp8Stream() {
        return new LiveVp8Video();
    }

    /** Encodes one RGB picture without requiring a previous picture. / 앞 화면 없이 RGB 화면 하나를 부호화한다.
     * @param picture RGB image from the video source / 영상 출처에서 받은 RGB 이미지
     * @return one VP8 key frame / VP8 키 프레임 하나
     * @throws MediaException if the picture exceeds encoder limits / 화면이 인코더 한도를 초과하면 발생 */
    public byte[] encodeVp8(BufferedImage picture) throws MediaException {
        return Vp8KeyFrameEncoder.encode(picture);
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
        String result = "";
        for (String value : codecs.split(",", -1)) { // 나열된 영상과 음성 코덱을 확인한다.
            String codec = value.trim().toLowerCase(Locale.ENGLISH);
            String capability = videoCapability(codec);
            if (capability.length() != 0) {
                if (result.length() != 0) {
                    return "";
                }
                result = capability;
            } else if (!"opus".equals(codec) && !"vorbis".equals(codec)) {
                return "";
            }
        }
        return result.length() == 0 ? "maybe" : result;
    }

    /** Maps a video codec string to the advertised support level. / 영상 코덱 문자열을 지원 수준으로 바꾼다.
     * @param codec normalized codec / 정규화한 코덱
     * @return empty if unsupported, otherwise maybe or probably / 미지원이면 빈 문자열, 아니면 maybe 또는 probably
     */
    private static String videoCapability(String codec) {
        if ("vp8".equals(codec) || "vp8.0".equals(codec)) {
            return "probably";
        }
        if ("av01".equals(codec)
                || codec.matches("av01\\.0\\.[0-9]{2}[mh]\\.(08|10)(\\.[01]\\.11[0-3]\\.[0-9]{2}\\.[0-9]{2}\\.[0-9]{2}\\.[01])?")) {
            String[] fields = codec.split("\\.");
            return fields.length > 7 && ("16".equals(fields[7]) || "18".equals(fields[7])) ? "" : "probably";
        }
        // WebM의 레거시 별칭은 Chromium과 같이 VP9 Profile 0을 가정한다.
        if ("vp9".equals(codec) || "vp9.0".equals(codec)) {
            return "probably";
        }
        // 프로파일·레벨·비트 깊이가 생략된 ISO BMFF 코드만으로는 확정하지 않는다.
        if ("vp09".equals(codec)) {
            return "maybe";
        }
        if (codec.matches("vp09\\.(00\\.[0-9]{2}\\.08|02\\.[0-9]{2}\\.(10|12))"
                + "(\\.0[01]\\.[0-9]{2}\\.[0-9]{2}\\.[0-9]{2}\\.0[01])?")) {
            String[] fields = codec.split("\\.");
            // 전송 특성을 명시한 후보 중 PQ와 HLG는 SDR 표시의 대상에서 제외한다.
            return fields.length > 6 && ("16".equals(fields[6]) || "18".equals(fields[6])) ? "" : "maybe";
        }
        return "";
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
            WebmVideoIndex index = new WebmVideoIndex(input, null);
            String codec = index.track.getCodecId();
            WebmPictures video;
            if ("V_VP8".equals(codec)) {
                video = new WebmVp8Video(index);
            } else if ("V_AV1".equals(codec)) {
                video = new WebmAv1Video(index);
            } else {
                video = new WebmVp9Video(index);
            }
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
