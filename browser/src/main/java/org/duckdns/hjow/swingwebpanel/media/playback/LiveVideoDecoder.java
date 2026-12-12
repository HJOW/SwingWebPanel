package org.duckdns.hjow.swingwebpanel.media.playback;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Stateful decoder of complete compressed frames, consumed by one media worker. / 미디어 작업 스레드 하나가 사용하는 완전 압축 화면 상태형 복호기. */
public interface LiveVideoDecoder {
    /** Decodes one frame in dependency order. / 참조 순서대로 프레임 하나를 복호한다.
     * @param encoded complete compressed frame / 완전한 압축 프레임
     * @param discontinuous whether preceding references are unavailable / 앞선 참조를 사용할 수 없는지 여부
     * @return visible RGB image or null when no picture can be shown / 표시할 RGB 화면. 표시할 화면이 없으면 null
     * @throws MediaException for invalid input, unavailable resources or cancellation / 입력 오류, 리소스 사용 불가 또는 취소 시 */
    BufferedImage decode(byte[] encoded, boolean discontinuous) throws MediaException;

    /** Releases this stream's decoder and reference frames. / 이 스트림의 복호기와 참조 화면을 해제한다. */
    void close();
}
