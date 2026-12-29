package org.duckdns.hjow.swingwebpanel;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoDecoder;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoEncoder;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;

/** Chooses the system player first and retries unsupported formats on the same input.
 * 시스템 재생을 우선하고 미지원 형식만 같은 입력으로 다시 연다. */
class VideoProviders implements TrackPlayback.VideoTracks {
    /** Preferred system provider. / 우선 사용하는 시스템 공급자다. */
    private final VideoProvider system;
    /** Optional Java provider. / 선택 자바 공급자다. */
    private final VideoProvider cpu;

    /** Combines two available providers. / 사용 가능한 두 공급자를 묶는다.
     * @param system system playback / 시스템 재생
     * @param cpu Java playback / 자바 재생 */
    private VideoProviders(VideoProvider system, VideoProvider cpu) {
        this.system = system;
        this.cpu = cpu;
    }

    /** Retains the original service when there is no overlap.
     * 함께 쓰는 공급자가 없으면 원래 서비스를 유지한다.
     * @param system system playback or null / 시스템 재생 또는 null
     * @param cpu Java playback or null / 자바 재생 또는 null
     * @return selected service or null / 선택한 서비스 또는 null */
    static VideoProvider select(VideoProvider system, VideoProvider cpu) {
        if (system == null || cpu == null) {
            return system == null ? cpu : system;
        }
        // 실제 VP8 송수신이 가능한 구성에서만 해당 인터페이스를 노출한다.
        return cpu instanceof LiveVideoEncoder ? new WithLive(system, (LiveVideoEncoder) cpu)
                : new VideoProviders(system, cpu);
    }

    /** Queries installed providers in playback order. / 재생 우선순위로 설치된 공급자를 조회한다.
     * @param type MIME declaration / MIME 선언
     * @return best supported confidence / 지원 신뢰도 */
    public String canPlayType(String type) {
        String answer = system.canPlayType(type);
        if ("probably".equals(answer)) {
            return answer;
        }
        String other = cpu.canPlayType(type);
        return answer.length() == 0 || "probably".equals(other) ? other : answer;
    }

    /** Opens the default tracks. / 기본 트랙을 연다.
     * @param data original media / 원본 미디어
     * @return playback source / 재생 소스
     * @throws MediaException on playback failure / 재생 실패 시 */
    public VideoSource open(MediaData data) throws MediaException {
        return openTracks(data, null);
    }

    /** Reuses the caller-owned resource, without refetching or releasing it.
     * 호출자 소유의 리소스를 다시 요청하거나 해제하지 않고 재사용한다.
     * @param data original media / 원본 미디어
     * @param tracks selected tracks / 선택 트랙
     * @return playback source / 재생 소스
     * @throws MediaException on playback failure / 재생 실패 시 */
    public VideoSource openTracks(MediaData data, TrackPlayback tracks) throws MediaException {
        try {
            return openWith(system, data, tracks);
        } catch (MediaException failure) {
            // 손상과 권한 오류를 형식 미지원으로 간주하거나 취소된 입력을 다시 열지 않는다.
            if (failure.getKind() != MediaException.Kind.UNSUPPORTED_FORMAT) {
                throw failure;
            }
            if (Thread.currentThread().isInterrupted() || data.isReleased()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "Video load cancelled", failure);
            }
            return openWith(cpu, data, tracks);
        }
    }

    /** Forwards track selection when supported. / 트랙 선택을 지원하면 전달한다.
     * @param provider selected service / 선택한 서비스
     * @param data original media / 원본 미디어
     * @param tracks selected tracks / 선택 트랙
     * @return playback source / 재생 소스
     * @throws MediaException on playback failure / 재생 실패 시 */
    private static VideoSource openWith(VideoProvider provider, MediaData data, TrackPlayback tracks) throws MediaException {
        if (tracks != null && provider instanceof TrackPlayback.VideoTracks) {
            return ((TrackPlayback.VideoTracks) provider).openTracks(data, tracks);
        }
        return provider.open(data);
    }

    /** Preserves live VP8 paths independently of file playback. / 파일 재생과 독립적으로 실시간 VP8 경로를 보존한다. */
    private static final class WithLive extends VideoProviders implements LiveVideoEncoder {
        /** Actual VP8 service. / 실제 VP8 서비스다. */
        private final LiveVideoEncoder live;

        /** Wraps a Java video service supporting WebRTC. / WebRTC 지원 자바 비디오 서비스를 감싼다.
         * @param system system playback / 시스템 재생
         * @param live Java VP8 service / 자바 VP8 서비스 */
        WithLive(VideoProvider system, LiveVideoEncoder live) {
            super(system, live);
            this.live = live;
        }

        /** Opens a receiver. / 수신기를 연다.
         * @return independent stream decoder / 독립 스트림 복호기 */
        public LiveVideoDecoder openVp8Stream() {
            return live.openVp8Stream();
        }

        /** Encodes a picture for a live sender. / 실시간 송신에 쓸 화면을 부호화한다.
         * @param picture video frame / 영상 프레임
         * @return VP8 frame / VP8 프레임
         * @throws MediaException on failure / 실패 시 */
        public byte[] encodeVp8(BufferedImage picture) throws MediaException {
            return live.encodeVp8(picture);
        }
    }
}
