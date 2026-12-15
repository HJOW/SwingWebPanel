package org.duckdns.hjow.swingwebpanel.media.playback;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;

/** Exchanges resource track metadata and presentation choices between the document and player.
 * 문서와 재생기 사이에 리소스의 트랙 정보와 표시 선택을 전달한다. */
public final class TrackPlayback {
    /** Optional video service that can report and switch its resource tracks. / 리소스 트랙을 열거하고 바꿀 수 있는 선택 비디오 서비스. */
    public interface VideoTracks extends VideoProvider {
        /** Opens the selected video resource and publishes the supported tracks. / 선택 영상 리소스를 열고 지원하는 트랙을 공개한다.
         * @param data caller-owned source / 호출자 소유 소스
         * @param tracks track information and selection / 트랙 정보와 선택
         * @return presentation source / 표시 미디어 소스
         * @throws MediaException if the resource cannot be opened / 리소스를 열 수 없으면 */
        VideoSource openTracks(MediaData data, TrackPlayback tracks) throws MediaException;
    }

    /** Read-only metadata about a playable track. / 재생 가능한 트랙의 읽기 전용 메타데이터. */
    public static final class Track {
        /** Resource track identifier. / 리소스 트랙 식별자. */
        public final String id;
        /** Whether the entry describes video. / 영상 트랙 정보인지 여부. */
        public final boolean video;
        /** Semantic role. / 트랙의 의미상 역할. */
        public final String kind;
        /** Human-readable title. / 사람이 읽는 제목. */
        public final String label;
        /** BCP 47 tag or empty string. / BCP 47 태그 또는 빈 문자열. */
        public final String language;
        /** Whether the entry is initially selected or enabled. / 처음 선택되거나 활성 상태인지 여부. */
        public final boolean initial;

        /** Creates the metadata record. / 메타데이터 레코드를 만든다.
         * @param id resource identifier / 리소스 식별자
         * @param video true for video / 영상인 경우 true
         * @param kind semantic role / 의미상 역할
         * @param label human-readable title / 사람이 읽는 제목
         * @param language BCP 47 tag / BCP 47 태그
         * @param initial initial selection / 초기 선택 */
        public Track(String id, boolean video, String kind, String label, String language, boolean initial) {
            this.id = id;
            this.video = video;
            this.kind = kind;
            this.label = label;
            this.language = language;
            this.initial = initial;
        }
    }

    /** Immutable list published by the decoder before reporting metadata. / 복호기가 메타데이터 알림 전에 공개하는 불변 목록. */
    private volatile List<Track> tracks = Collections.emptyList();
    /** Identifiers of enabled audio tracks. / 활성 오디오 트랙의 식별자. */
    private volatile Set<String> audio = Collections.emptySet();
    /** Identifier of the selected video track. / 선택 영상 트랙의 식별자. */
    private volatile String video;

    /** Publishes a new catalog and initial selection before playback begins. / 재생을 시작하기 전에 목록과 초기 선택을 공개한다.
     * @param values tracks in container order / 컨테이너 순서의 트랙 */
    public void publish(List<Track> values) {
        Set<String> enabled = new HashSet<String>();
        String selected = null;
        for (Track track : values) { // 컨테이너 파서가 정한 초기 표시 선택을 읽는다.
            if (track.initial) {
                if (track.video) {
                    selected = track.id;
                } else {
                    enabled.add(track.id);
                }
            }
        }
        audio = Collections.unmodifiableSet(enabled);
        video = selected;
        tracks = Collections.unmodifiableList(new ArrayList<Track>(values));
    }

    /** Returns the current immutable track catalog. / 현재 불변 트랙 목록을 반환한다.
     * @return ordered track metadata / 순서 있는 트랙 메타데이터 */
    public List<Track> tracks() {
        return tracks;
    }

    /** Updates a streaming catalog while preserving choices for existing tracks. / 스트리밍 목록을 갱신하며 기존 트랙 선택을 보존한다.
     * @param values current container metadata / 현재 컨테이너 메타데이터 */
    public synchronized void refresh(List<Track> values) {
        Set<String> previousAudio = new HashSet<String>();
        Set<String> previousVideo = new HashSet<String>();
        for (Track track : tracks) { // 유지할 수 있는 기존 선택의 식별자를 구분한다.
            (track.video ? previousVideo : previousAudio).add(track.id);
        }
        boolean keepVideo = false;
        for (Track track : values) { // 이전 영상 선택이 현재 목록에도 있는지 확인한다.
            keepVideo |= track.video && track.id.equals(video);
        }
        boolean defaultVideo = !keepVideo && (video != null || previousVideo.isEmpty());
        Set<String> enabled = new HashSet<String>();
        String selected = null;
        List<Track> next = new ArrayList<Track>();
        for (Track track : values) { // 그대로 남은 트랙은 요소의 설정을 유지하고 새 트랙에만 기본 설정을 적용한다.
            boolean initial;
            if (track.video) {
                initial = keepVideo ? track.id.equals(video) : defaultVideo && selected == null && track.initial;
                if (initial) {
                    selected = track.id;
                }
            } else {
                initial = previousAudio.contains(track.id) ? audio.contains(track.id) : track.initial;
                if (initial) {
                    enabled.add(track.id);
                }
            }
            next.add(new Track(track.id, track.video, track.kind, track.label, track.language, initial));
        }
        audio = Collections.unmodifiableSet(enabled);
        video = selected;
        tracks = Collections.unmodifiableList(next);
    }

    /** Returns the current immutable selection of audio tracks. / 현재 활성 오디오 트랙의 불변 선택을 반환한다.
     * @return enabled identifiers / 활성 식별자 */
    public Set<String> audio() {
        return audio;
    }

    /** Returns the selected video track. / 선택한 영상 트랙을 반환한다.
     * @return identifier or null / 식별자 또는 null */
    public String video() {
        return video;
    }

    /** Changes the selection for the current resource. / 현재 리소스의 선택을 바꾼다.
     * @param enabled enabled audio identifiers / 활성 오디오 식별자
     * @param selected selected video identifier or null / 선택 영상 식별자 또는 null */
    public synchronized void choose(Set<String> enabled, String selected) {
        audio = Collections.unmodifiableSet(new HashSet<String>(enabled));
        video = selected;
    }
}
