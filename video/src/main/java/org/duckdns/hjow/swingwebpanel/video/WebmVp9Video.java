package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.video.vp9.Vp9IntraVideoFrames;

/** Plays the supported independently coded VP9 WebM subset. / 지원하는 독립 부호화 VP9 WebM 범위를 재생한다. */
final class WebmVp9Video implements WebmPictures {

    /** Shared packet index and WebM clock. / 공유 패킷 색인과 WebM 시각. */
    private final WebmVideoIndex index;
    /** Last decoded packet index. / 마지막으로 복호한 패킷 번호. */
    private int displayed = -1;
    /** Last read-only image. / 마지막 읽기 전용 이미지. */
    private BufferedImage picture;

    /** Inspects all headers before offering VP9 playback, so inter-coded sources can fall back during source selection.
     * 재생 전에 모든 헤더를 확인해 인터 부호화 소스를 후보 선택 단계에서 넘길 수 있게 한다.
     * @param index already indexed VP9 track / 이미 색인한 VP9 트랙
     * @throws MediaException for unsupported or invalid packets / 미지원 또는 잘못된 패킷이면
     */
    WebmVp9Video(WebmVideoIndex index) throws MediaException {
        this.index = index;
        for (int i = 0; i < index.track.getFrameCount(); i++) { // 독립 키 프레임으로 구성한 트랙인지 검사한다.
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "VP9 header inspection was cancelled");
            }
            if (!index.track.isKeyFrame(i)) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "VP9 inter frames are not yet supported");
            }
            Vp9IntraVideoFrames.validate(index.read(i), WebmVideoIndex.LIMITS);
        }
    }

    /** Returns the video length. / 영상 길이를 반환한다. */
    public long durationNanos() {
        return index.duration;
    }

    /** Returns the first audio timestamp. / 첫 오디오 시각을 반환한다. */
    public long audioStartNanos() {
        return index.audioStart;
    }

    /** Decodes the independently coded image at this point on the timeline. / 시간축의 해당 지점의 독립 부호화 화면을 복호한다. */
    public BufferedImage frameAt(long nanos) throws MediaException {
        int packet = index.packetAt(nanos);
        if (packet < 0) {
            return null;
        }
        if (packet != displayed) {
            picture = Vp9IntraVideoFrames.decode(index.read(packet), WebmVideoIndex.LIMITS);
            displayed = packet;
        }
        return picture;
    }
}
