package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.video.vp9.Vp9VideoFrames;

/** Plays and seeks within a WebM VP9 reference sequence. / WebM VP9 참조 시퀀스를 재생하고 탐색한다. */
final class WebmVp9Video implements WebmPictures {

    /** Shared packet index and WebM clock. / 공유 패킷 색인과 WebM 시각. */
    private final WebmVideoIndex index;
    /** Stateful decoder for the current key interval. / 현재 키 구간의 상태를 가진 복호기. */
    private Vp9VideoFrames decoder;
    /** Index of the next packet to decode. / 다음 복호 패킷 번호. */
    private int next;
    /** Last read-only image. / 마지막 읽기 전용 이미지. */
    private BufferedImage picture;

    /** Inspects all headers before offering VP9 playback to verify the source and seek points.
     * VP9 재생 전에 모든 헤더에서 소스와 탐색 지점을 검증한다.
     * @param index already indexed VP9 track / 이미 색인한 VP9 트랙
     * @throws MediaException for unsupported or invalid packets / 미지원 또는 잘못된 패킷이면
     */
    WebmVp9Video(WebmVideoIndex index) throws MediaException {
        this.index = index;
        Vp9VideoFrames.Inspector inspector = new Vp9VideoFrames.Inspector(WebmVideoIndex.LIMITS);
        for (int i = 0; i < index.track.getFrameCount(); i++) { // 참조 의존성 및 키 프레임 위치를 검사한다.
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "VP9 header inspection was cancelled");
            }
            inspector.inspect(index.read(i), index.track.isKeyFrame(i));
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

    /** Decodes the latest visible image through the requested timestamp. / 지정 시각까지 복호하여 최신 표시 화면을 가져온다. */
    public BufferedImage frameAt(long nanos) throws MediaException {
        int packet = index.packetAt(nanos);
        if (packet < 0) {
            return null;
        }
        try {
            int key = index.seekPoints[packet];
            if (decoder == null || packet < next - 1 || next < key) { // 역방향 또는 다른 키 구간으로 이동하면 참조를 재구성한다.
                decoder = new Vp9VideoFrames(WebmVideoIndex.LIMITS);
                next = key;
                picture = null;
            }
            while (next <= packet) { // 화면이 숨겨진 패킷도 참조에 사용하므로 순서대로 복호한다.
                BufferedImage decoded = decoder.decode(index.read(next++));
                if (decoded != null) {
                    picture = decoded;
                }
            }
            return picture;
        } catch (MediaException error) {
            decoder = null;
            picture = null;
            throw error;
        }
    }
}
