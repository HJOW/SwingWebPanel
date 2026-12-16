package mediamatrix;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;

/** Checks CPU video playback and installed audio tracks with product JARs. / 제품 JAR에서 CPU 영상 재생과 설치된 음성 트랙을 검사한다. */
final class VideoChecks {
    /** Directory containing existing small WebM test videos. / 기존 소형 WebM 시험 영상 디렉토리. */
    private static final String FIXTURES = "video/src/test/resources/media/";
    /** VP8 test clip with a real Opus soundtrack. / 실제 Opus 음성이 있는 VP8 시험 영상. */
    private static final String VP8 = "vp8-motion-opus.webm";

    /** Utility class. / 유틸리티 클래스다. */
    private VideoChecks() {
    }

    /** Checks provider availability, VP8/VP9/AV1 frames and a browser video or its error.
     * 공급자 가용성, VP8·VP9·AV1 프레임과 브라우저 영상 또는 오류를 확인한다.
     * @param video video JAR is present / 비디오 JAR가 있으면 true
     * @param audio audio JAR is present / 오디오 JAR가 있으면 true
     * @throws Exception if a check fails / 검사 실패 시 */
    static void run(boolean video, boolean audio) throws Exception {
        MediaMatrix.check(SwingWebPanel.isVideoModuleAvailable() == video, "video provider presence");
        byte[] vp8 = MediaMatrix.fixture(FIXTURES + VP8);
        if (video) {
            TrackPlayback.VideoTracks provider = Class.forName("org.duckdns.hjow.swingwebpanel.video.WebmVideoProvider")
                    .asSubclass(TrackPlayback.VideoTracks.class).newInstance();
            frames(provider, vp8, audio, "VP8");
            frames(provider, MediaMatrix.fixture(FIXTURES + "vp9-seek-opus.webm"), audio, "VP9");
            frames(provider, MediaMatrix.fixture(FIXTURES + "av1-seek.webm"), audio, "AV1");
            MediaMatrix.check("probably".equals(provider.canPlayType("video/webm;codecs=vp8"))
                    && (provider.canPlayType("video/webm;codecs=vp8,opus").length() != 0) == audio, "video with optional audio capability");
        }
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(video);
            String url = MediaMatrix.dataUrl("video/webm", vp8);
            panel.setContent("<!doctype html><video id=v preload=auto controls></video><script>"
                    + "var v=document.getElementById('v');function report(state){document.title=[state,v.videoWidth>0,"
                    + "!!v.canPlayType('video/webm;codecs=vp8'),!!v.canPlayType('video/webm;codecs=vp9'),"
                    + "!!v.canPlayType('video/webm;codecs=av01'),!!v.canPlayType('video/mp4;codecs=hvc1'),"
                    + "!!v.canPlayType('video/webm;codecs=vp8,opus')].join(':');}"
                    + "v.onloadeddata=function(){report('frame');};v.onerror=function(){report('error'+v.error.code);};"
                    + "v.src='" + url + "';</script>", "text/html");
            MediaMatrix.title(panel, video ? "frame:true:true:true:true:false:" + audio : "error4:false:false:false:false:false:false");
        } finally {
            panel.dispose();
        }
    }

    /** Reads changing video frames, seeks, and checks the presence of sound. / 변화하는 영상 프레임을 읽고 탐색하며 음성 유무를 확인한다.
     * @param provider installed decoder provider / 설치된 복호 공급자
     * @param bytes WebM fixture / WebM 시험 자료
     * @param sound whether the fixture has decodable sound / 자료에 복호 가능한 음성이 있는지 여부
     * @param codec display name for a failed check / 검사 실패 시 표시할 코덱 이름
     * @throws Exception if the fixture fails to decode / 시험 자료를 복호하지 못하면 */
    private static void frames(TrackPlayback.VideoTracks provider, byte[] bytes, boolean sound, String codec) throws Exception {
        MediaData encoded = MediaData.of(bytes);
        try {
            TrackPlayback tracks = new TrackPlayback();
            VideoSource source = provider.openTracks(encoded, tracks);
            try {
                MediaMatrix.check(source.hasAudio() == sound && tracks.audio().isEmpty() != sound, codec + " selectable audio track");
                BufferedImage first = source.frameAt(0.1);
                BufferedImage middle = source.frameAt(0.5);
                MediaMatrix.check(first != null && middle != null && first.getWidth() > 0 && different(first, middle), codec + " CPU frames");
                source.seekToFrame(source.getSampleRate() / 10);
                byte[] samples = new byte[2048];
                int count = source.read(samples, 0, samples.length);
                boolean audible = false;
                for (int i = 0; i < count; i++) { // 복호 음성은 실제 표본을 반환하고 영상 전용 시계는 0을 반환한다.
                    audible |= samples[i] != 0;
                }
                MediaMatrix.check(count > 0 && audible == sound, codec + " seek clock and PCM");
            } finally {
                source.close();
            }
            VideoSource ordinary = provider.open(encoded);
            try {
                MediaMatrix.check(ordinary.hasAudio() == sound && ordinary.frameAt(0.1) != null, codec + " independent video path");
            } finally {
                ordinary.close();
            }
        } finally {
            encoded.release();
        }
    }

    /** Compares pixels between decoded frames. / 복호 프레임 사이의 화소를 비교한다.
     * @param first early frame / 앞 프레임
     * @param second later frame / 뒤 프레임
     * @return true if at least one pixel or dimension changes / 화소 또는 크기가 하나라도 바뀌면 true */
    private static boolean different(BufferedImage first, BufferedImage second) {
        if (first.getWidth() != second.getWidth() || first.getHeight() != second.getHeight()) {
            return true;
        }
        for (int y = 0; y < first.getHeight(); y++) { // 행 순서로 바뀐 픽셀을 찾는다.
            for (int x = 0; x < first.getWidth(); x++) { // 각 열의 실제 색을 비교한다.
                if (first.getRGB(x, y) != second.getRGB(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }
}
