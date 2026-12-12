package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8Frame;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoDecoder;
import org.duckdns.hjow.swingwebpanel.video.vp8.Vp8VideoFrames;

/** Decodes a live VP8 stream with no container state. / 컨테이너 상태 없이 실시간 VP8 스트림을 복호한다. */
final class LiveVp8Video implements LiveVideoDecoder {
    /** Default VP8 SDR matrix and studio sample range. / VP8 기본 SDR 행렬과 스튜디오 표본 범위. */
    private static final YuvColor COLOR = new YuvColor(8, false, false);
    /** Decoder that owns the current reference interval. / 현재 참조 구간을 소유하는 복호기. */
    private Vp8VideoFrames decoder;
    /** Whether this instance has been released. / 이 인스턴스가 해제됐는지 여부. */
    private boolean closed;

    /** Creates an initially empty VP8 stream decoder. / 처음에 비어 있는 VP8 스트림 복호기를 만든다. */
    LiveVp8Video() {
    }

    /** Restores the reference interval at a key picture after missing or damaged input. / 입력 유실 또는 손상 뒤 키 화면에서 참조 구간을 복구한다. */
    public BufferedImage decode(byte[] encoded, boolean discontinuous) throws MediaException {
        if (closed) {
            throw new MediaException(MediaException.Kind.CANCELLED, "Live VP8 decoding has ended");
        }
        if (discontinuous) { // 프레임 단절이 확인되면 앞선 참조 화면을 사용하지 않는다.
            decoder = null;
        }
        if (encoded == null || encoded.length < 3) {
            decoder = null;
            throw new MediaException(MediaException.Kind.CORRUPT, "Missing live VP8 frame tag");
        }
        boolean key = (encoded[0] & 1) == 0;
        if (decoder == null) {
            if (!key) {
                return null;
            }
            decoder = new Vp8VideoFrames(WebmVideoIndex.LIMITS);
        }
        try {
            Vp8Frame frame = decoder.decode(encoded);
            return frame == null ? null : Vp8Display.image(frame, decoder.getDisplayWidth(), decoder.getDisplayHeight(), COLOR);
        } catch (MediaException error) {
            decoder = null;
            throw error;
        }
    }

    /** Drops all VP8 reference data and prevents further decoding. / VP8 참조 자료를 모두 버리고 추가 복호를 막는다. */
    public void close() {
        closed = true;
        decoder = null;
    }
}
