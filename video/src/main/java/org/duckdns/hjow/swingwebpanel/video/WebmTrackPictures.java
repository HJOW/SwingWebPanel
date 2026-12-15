package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;

/** Presents the currently selected indexed WebM video track. / 색인한 WebM 트랙 중 현재 선택한 영상을 표시한다. */
final class WebmTrackPictures implements WebmPictures {
    /** Selection shared with the document thread. / 문서 스레드와 공유하는 선택 상태. */
    private final TrackPlayback selection;
    /** Codec indexes in container track order. / 컨테이너 트랙 순서의 코덱 색인. */
    private final Map<String, WebmVideoIndex> indexes = new LinkedHashMap<String, WebmVideoIndex>();
    /** Stable presentation end in nanoseconds across all available tracks. / 사용 가능한 영상 트랙 전체의 표시 종료 나노초. */
    private long duration;
    /** Identifier of the decoder currently open. / 현재 연 복호기의 트랙 식별자. */
    private String current;
    /** Decoder of the selected track. / 선택한 트랙의 복호기. */
    private WebmPictures decoder;

    /** Validates the video track timelines and appends their metadata. / 영상 트랙의 시간축을 확인하고 메타데이터를 더한다.
     * @param input borrowed encoded data / 빌린 인코딩 데이터
     * @param file parsed index / 해석한 색인
     * @param selection choices of the element / 요소가 정한 선택
     * @param catalog destination for video track metadata / 영상 메타데이터를 넣을 곳
     * @throws MediaException if no supported timeline can be opened / 지원 영상 시간축을 열 수 없으면 */
    WebmTrackPictures(ByteSource input, WebmFile file, TrackPlayback selection, List<TrackPlayback.Track> catalog) throws MediaException {
        this.selection = selection;
        String preferred = null;
        for (WebmFile.Track track : file.getTracks()) { // 선택 모듈이 재생할 수 있는 트랙에 탐색 색인을 붙인다.
            if (WebmVideoIndex.supports(track)) {
                String id = Integer.toString(track.getNumber());
                WebmVideoIndex index = new WebmVideoIndex(input, track, 0L);
                indexes.put(id, index);
                duration = Math.max(duration, index.duration);
                if (preferred == null && track.isDefaultTrack()) {
                    preferred = id;
                }
            }
        }
        if (indexes.isEmpty()) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "WebM has no supported video track");
        }
        if (preferred == null) {
            preferred = indexes.keySet().iterator().next();
        }
        for (Map.Entry<String, WebmVideoIndex> entry : indexes.entrySet()) { // 컨테이너 순서대로 영상 정보를 공개한다.
            WebmFile.Track track = entry.getValue().track;
            String id = entry.getKey();
            catalog.add(new TrackPlayback.Track(id, true, "", track.getName(), track.getLanguage(), id.equals(preferred)));
        }
    }

    /** Returns the stable end of the video timeline. / 안정적인 영상 시간축 끝을 반환한다.
     * @return duration in nanoseconds / 나노초로 표시한 재생 시간 */
    public long durationNanos() {
        return duration;
    }

    /** Reports the common audio time origin; the mixer aligns inputs individually. / 공통 오디오 시간 원점을 반환한다. 믹서가 입력별로 동기화한다.
     * @return zero nanoseconds / 0나노초 */
    public long audioStartNanos() {
        return 0L;
    }

    /** Draws the active track at the given time without changing the playback clock. / 재생 시계는 유지하며 현재 선택한 트랙에서 화면을 복호한다.
     * @param nanos presentation timestamp / 표시 타임스탬프
     * @return current image or null when no track is selected / 현재 화면 또는 선택이 비어 있으면 null
     * @throws MediaException when the decoder cannot decode the selected stream / 선택한 스트림을 복호할 수 없으면 */
    public BufferedImage frameAt(long nanos) throws MediaException {
        String selected = selection.video();
        if (selected == null) {
            current = null;
            decoder = null;
            return null;
        }
        if (!selected.equals(current)) { // 영상 트랙이 바뀌면 새 복호기의 탐색점에서 재생 위치를 찾는다.
            WebmVideoIndex index = indexes.get(selected);
            decoder = index == null ? null : WebmVideoProvider.createPictures(index);
            current = selected;
        }
        return decoder == null ? null : decoder.frameAt(nanos);
    }
}
