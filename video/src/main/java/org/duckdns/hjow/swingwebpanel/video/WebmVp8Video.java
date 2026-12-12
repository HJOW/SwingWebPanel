package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8Frame;
import org.duckdns.hjow.swingwebpanel.video.vp8.Vp8VideoFrames;

/** Plays a bounded WebM VP8 sequence with key-based seeking. / 제한된 WebM VP8 구간을 키 기준으로 탐색하며 재생한다. */
final class WebmVp8Video implements WebmPictures {
    /** Shared WebM indexing and presentation clock. / 공유 WebM 색인과 표시 시계. */
    private final WebmVideoIndex index;
    /** Conversion for the track's declared color matrix. / 트랙이 선언한 색 행렬의 변환. */
    private final YuvColor color;
    /** Decoder for the current key frame interval. / 현재 키 프레임 구간의 복호기. */
    private Vp8VideoFrames decoder;
    /** Packet to decode next. / 다음에 복호할 패킷. */
    private int next;
    /** Latest visible image, or null before the first shown frame. / 마지막 표시 화면. 첫 화면 전에는 null. */
    private BufferedImage picture;

    /** Validates the WebM headers and prepares the color conversion for an SDR track. / WebM 헤더를 검증하고 SDR 트랙의 색 변환을 준비한다.
     * @param index selected VP8 track and its packet index / 선택한 VP8 트랙과 패킷 색인
     * @throws MediaException if the stream or its color format is unsupported / 스트림이나 색 형식을 지원하지 않으면 발생 */
    WebmVp8Video(WebmVideoIndex index) throws MediaException {
        this.index = index;
        int matrix = index.track.getColorMatrix();
        int transfer = index.track.getColorTransfer();
        int range = index.track.getColorRange();
        if ((matrix != 1 && matrix != 2 && matrix != 5 && matrix != 6) || range > 2 || transfer == 16 || transfer == 18) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "VP8 playback requires BT.601 or BT.709 SDR video");
        }
        color = new YuvColor(8, matrix == 1, range == 2);
        Vp8VideoFrames.Inspector inspector = new Vp8VideoFrames.Inspector(WebmVideoIndex.LIMITS);
        for (int i = 0; i < index.track.getFrameCount(); i++) { // 모든 키 위치에서 독립 복호를 시작할 수 있는지 확인한다.
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "VP8 header inspection was cancelled");
            }
            inspector.inspect(index.read(i), index.track.isKeyFrame(i));
        }
    }

    /** Returns the video duration. / 영상 길이를 반환한다. */
    public long durationNanos() {
        return index.duration;
    }

    /** Returns the timestamp of the first audio block. / 첫 오디오 블록의 시각을 반환한다. */
    public long audioStartNanos() {
        return index.audioStart;
    }

    /** Decodes through the requested point and returns the latest visible picture. / 요청 시각까지 복호한 뒤 최신 표시 화면을 반환한다. */
    public BufferedImage frameAt(long nanos) throws MediaException {
        int packet = index.packetAt(nanos);
        if (packet < 0) {
            return null;
        }
        try {
            int key = index.seekPoints[packet];
            if (decoder == null || packet < next - 1 || next < key) { // 역방향 또는 다른 구간은 해당 키에서 다시 시작한다.
                decoder = new Vp8VideoFrames(WebmVideoIndex.LIMITS);
                next = key;
                picture = null;
            }
            Vp8Frame latest = null;
            int displayWidth = 0;
            int displayHeight = 0;
            while (next <= packet) { // 숨은 참조도 순서대로 복호하고 표시할 마지막 화면만 보관한다.
                Vp8Frame frame = decoder.decode(index.read(next++));
                if (frame != null) {
                    latest = frame;
                    displayWidth = decoder.getDisplayWidth();
                    displayHeight = decoder.getDisplayHeight();
                }
            }
            if (latest != null) {
                picture = Vp8Display.image(latest, displayWidth, displayHeight, color);
            }
            return picture;
        } catch (MediaException error) {
            decoder = null;
            picture = null;
            throw error;
        }
    }
}
