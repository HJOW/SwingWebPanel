package org.duckdns.hjow.swingwebpanel.media.playback;

/** Optional capability for decoding compressed pictures from a live track. / 실시간 트랙의 압축 화면을 복호하는 선택 기능. */
public interface LiveVideoProvider extends VideoProvider {
    /** Creates a VP8 decoder for one independent stream. / 독립 스트림 하나의 VP8 복호기를 만든다.
     * @return decoder owned by the caller / 호출자가 소유하는 복호기 */
    LiveVideoDecoder openVp8Stream();
}
