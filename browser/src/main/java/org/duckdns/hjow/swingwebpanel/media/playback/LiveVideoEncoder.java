package org.duckdns.hjow.swingwebpanel.media.playback;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Optional capability for encoding raw pictures from a live track. / 실시간 트랙의 원본 화면을 부호화하는 선택 기능. */
public interface LiveVideoEncoder extends LiveVideoProvider {
    /** Encodes a visible RGB picture as a standalone VP8 key frame. / 표시 RGB 화면을 독립 VP8 키 프레임으로 부호화한다.
     * @param picture source RGB image / 원본 RGB 이미지
     * @return one raw VP8 frame / 원본 VP8 프레임 하나
     * @throws MediaException for unsupported picture dimensions or an encoding failure / 화면 치수 미지원 또는 부호화 실패 때 발생 */
    byte[] encodeVp8(BufferedImage picture) throws MediaException;
}
