package org.duckdns.hjow.swingwebpanel.media.playback;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;

/** Service implemented by the optional video module. / 선택 비디오 모듈이 구현하는 서비스. */
public interface VideoProvider {

    /** Checks a media type and its listed codecs. / 미디어 유형과 나열된 코덱을 확인한다.
     * @param type MIME type, optionally with a codecs parameter / MIME 유형 및 선택적 codecs 매개변수
     * @return empty string, maybe or probably / 빈 문자열, maybe 또는 probably
     */
    String canPlayType(String type);

    /** Opens the complete media resource on a playback thread. / 재생 스레드에서 완전한 미디어 리소스를 연다.
     * @param encoded completed resource, owned by the caller / 호출자가 소유하는 완전한 리소스
     * @return the video and its audio timeline / 영상과 오디오 시간축
     * @throws MediaException if it cannot be decoded / 복호할 수 없으면
     */
    VideoSource open(MediaData encoded) throws MediaException;
}
