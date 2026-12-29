package org.duckdns.hjow.swingwebpanel;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoDecoder;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoEncoder;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.video.WebmVideoProvider;

/** Runs the bridge routing policy with real WebM frames. / 실제 WebM 프레임으로 브리지 선택 정책을 검증한다. */
public final class VideoProvidersTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public VideoProvidersTest() { }

    /** Records calls while delegating successful playback to an actual decoder.
     * 호출을 기록하고 성공 경로는 실제 디코더에 위임한다. */
    private static final class Recording implements VideoProvider {
        /** Requested failure or null. / 발생시킬 오류 또는 null이다. */
        private MediaException.Kind failure;
        /** Open count. / 열기 횟수다. */
        private int count;
        /** Last resource. / 마지막 입력이다. */
        private MediaData last;

        /** Creates the probe. / 기록 공급자를 만든다. */
        Recording() { }

        /** Reports one overlapping format. / 중복 지원 형식 하나를 보고한다.
         * @param type declared type / 선언 형식
         * @return confidence / 지원 신뢰도 */
        public String canPlayType(String type) {
            return type.startsWith("video/mp4") ? "probably" : "maybe";
        }

        /** Records the resource and simulates a provider result. / 리소스를 기록하고 공급자 결과를 재현한다.
         * @param input original media / 원본 미디어
         * @return video source / 영상 소스
         * @throws MediaException on failure / 실패 시 */
        public VideoSource open(MediaData input) throws MediaException {
            count++;
            last = input;
            if (failure != null) {
                throw new MediaException(failure, "test");
            }
            return new WebmVideoProvider().open(input);
        }
    }

    /** Loads the two-track fixture. / 두 트랙 표본을 읽는다.
     * @return in-memory input / 메모리 입력
     * @throws Exception on fixture error / 자료 오류 시 */
    private static MediaData sample() throws Exception {
        InputStream in = VideoProvidersTest.class.getResourceAsStream("/media/selectable-vp8.webm");
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] bytes = new byte[1024];
            int n;
            // 표본이 끝날 때까지 읽는다.
            while ((n = in.read(bytes)) != -1) {
                out.write(bytes, 0, n);
            }
            return MediaData.of(out.toByteArray());
        } finally {
            in.close();
        }
    }

    /** Verifies one retry on unsupported format and none on other failures.
     * 형식 미지원만 한 번 재시도하고 다른 오류는 전달하는지 확인한다.
     * @throws Exception on unexpected failure / 예상 밖 실패 시 */
    public void testBridgeSelection() throws Exception {
        Recording system = new Recording();
        Recording cpu = new Recording();
        Check.isNull(VideoProviders.select(null, null), "none");
        Check.isTrue(VideoProviders.select(null, cpu) == cpu, "Java only");
        Check.isTrue(VideoProviders.select(system, null) == system, "system only");
        VideoProvider provider = VideoProviders.select(system, cpu);
        Check.isFalse(provider instanceof LiveVideoEncoder, "no fabricated codec");
        MediaData data = sample();
        try {
            provider.open(data).close();
            Check.equal(1, system.count, "system first");
            Check.equal(0, cpu.count, "no duplicate decoding");
            system.failure = MediaException.Kind.UNSUPPORTED_FORMAT;
            provider.open(data).close();
            Check.isTrue(system.last == data && cpu.last == data, "same resource");
            Check.equal(1, cpu.count, "single retry");
            // 미지원 이외의 오류는 어느 것도 CPU로 재시도하지 않는다.
            for (MediaException.Kind kind : MediaException.Kind.values()) {
                if (kind != MediaException.Kind.UNSUPPORTED_FORMAT) {
                    system.failure = kind;
                    try {
                        provider.open(data);
                        Check.fail("missing " + kind);
                    } catch (MediaException failure) {
                        Check.equal(kind, failure.getKind(), "preserve failure");
                    }
                }
            }
            system.failure = MediaException.Kind.UNSUPPORTED_FORMAT;
            data.release();
            try {
                provider.open(data);
                Check.fail("released input");
            } catch (MediaException cancelled) {
                Check.equal(MediaException.Kind.CANCELLED, cancelled.getKind(), "released during system open");
            }
            Check.equal(1, cpu.count, "unchanged retry count");
        } finally {
            data.release();
        }
    }

    /** Retains selectable tracks and live VP8 encoding/decoding.
     * 트랙 선택과 실시간 VP8 부호화·복호 기능을 유지한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeLiveAndTracks() throws Exception {
        Recording system = new Recording();
        system.failure = MediaException.Kind.UNSUPPORTED_FORMAT;
        VideoProvider combined = VideoProviders.select(system, new WebmVideoProvider());
        Check.equal("probably", combined.canPlayType("video/mp4"), "system confidence");
        Check.equal("probably", combined.canPlayType("video/webm; codecs=vp8"), "CPU confidence");
        TrackPlayback tracks = new TrackPlayback();
        MediaData data = sample();
        try {
            VideoSource source = ((TrackPlayback.VideoTracks) combined).openTracks(data, tracks);
            try {
                Check.notNull(source.frameAt(0), "first frame");
                Check.isTrue(tracks.tracks().size() >= 2, "alternate tracks");
            } finally {
                source.close();
            }
        } finally {
            data.release();
        }
        LiveVideoEncoder live = (LiveVideoEncoder) combined;
        LiveVideoDecoder stream = live.openVp8Stream();
        try {
            byte[] frame = live.encodeVp8(new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB));
            Check.equal(16, stream.decode(frame, true).getWidth(), "live frame");
        } finally {
            stream.close();
        }
    }
}
