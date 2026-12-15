package org.duckdns.hjow.swingwebpanel.js.host;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.dom.TrackEvent;
import org.duckdns.hjow.swingwebpanel.js.host.web.MediaStreamApi.Track;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;

/**
 * Live audio and video track lists for one media element. Public views are read by the DOM bridge.
 * 미디어 요소 하나의 살아 있는 오디오·비디오 트랙 목록. DOM 브리지가 공개 뷰를 읽는다.
 */
public final class PlaybackTracks {
    /** Element-owned audio list. / 요소가 보유하는 오디오 목록. */
    final AudioList audio;

    /** Element-owned video list. / 요소가 보유하는 비디오 목록. */
    final VideoList video;

    /** Last stream membership reflected by these lists. / 두 목록에 마지막으로 반영한 스트림 구성원. */
    private List<Track> streamMembers;

    /** Creates persistent list objects for the element. / 요소에 지속적으로 연결되는 목록 객체를 만든다.
     * @param media media element state / 미디어 요소 상태 */
    PlaybackTracks(MediaElements.Media media) {
        audio = new AudioList(media);
        video = new VideoList(media);
    }

    /** Forgets resource-specific tracks without sending removal events. / 제거 이벤트 없이 리소스의 트랙을 잊는다. */
    void reset() {
        streamMembers = null;
        audio.clear();
        video.clear();
    }

    /** Publishes tracks from a successfully opened file. / 정상적으로 연 파일의 트랙을 공개한다.
     * @param playback the file player's track state / 파일 재생기의 트랙 상태 */
    void loadFile(TrackPlayback playback) {
        audio.updateFile(playback.tracks(), false);
        video.updateFile(playback.tracks(), true);
    }

    /** Updates decoder selection from the HTML lists. / HTML 목록의 선택을 복호기에 반영한다.
     * @param playback the file player's track state / 파일 재생기의 트랙 상태 */
    void apply(TrackPlayback playback) {
        Set<String> enabled = new HashSet<String>();
        for (Item track : audio.items) { // 켠 오디오의 ID만 공통 재생 시간축에 넘긴다.
            if (track.active) {
                enabled.add(track.getId());
            }
        }
        Item selected = video.item(video.getSelectedIndex());
        playback.choose(enabled, selected == null ? null : selected.getId());
    }

    /** Reflects membership of an assigned media stream. / 할당한 미디어 스트림의 구성원을 반영한다.
     * @param members ordered track set / 순서 있는 트랙 집합 */
    void updateStream(List<Track> members) {
        if (streamMembers == members) { // 화면 프레임만 갱신된 경우 인덱스나 트랙 목록을 바꾸지 않는다.
            return;
        }
        streamMembers = members;
        audio.removeMissing(members);
        video.removeMissing(members);
        for (Track track : members) { // 스트림이 새로 제공한 트랙을 종류별 목록에 넣는다.
            if ("audio".equals(track.getKind())) {
                if (audio.getTrackById(track.getId()) == null) {
                    audio.add(new Audio(track.getId(), "", track.getLabel(), "", track, true));
                }
            } else if (video.getTrackById(track.getId()) == null) {
                video.add(new Video(track.getId(), "", track.getLabel(), "", track, video.getSelectedIndex() < 0));
            }
        }
    }

    /** Common read-only metadata and list membership of one track. / 트랙 하나의 공통 읽기 전용 메타데이터와 목록 소속. */
    public abstract static class Item {
        /** Identifier assigned by the resource. / 리소스가 지정한 식별자. */
        private final String id;
        /** Semantic role in the presentation. / 표시에서 맡는 역할. */
        private final String kind;
        /** Human-readable track name. / 사람이 읽는 트랙 이름. */
        private final String label;
        /** BCP 47 language tag or empty string. / BCP 47 언어 태그 또는 빈 문자열. */
        private final String language;
        /** Original live track, if assigned by a MediaStream. / MediaStream이 제공했다면 원본 실시간 트랙. */
        final Track live;
        /** Current owner, cleared when the track leaves the list. / 현재 소유 목록이며 목록에서 빠지면 지운다. */
        TrackList list;
        /** Whether this track is enabled or selected. / 트랙이 활성화되거나 선택됐는지 여부. */
        boolean active;

        /** Creates the common track state. / 공통 트랙 상태를 만든다.
         * @param id resource identifier / 리소스 식별자
         * @param kind semantic role / 트랙의 역할
         * @param label display name / 표시 이름
         * @param language language tag / 언어 태그
         * @param live original live track or null / 실시간 원본 트랙 또는 null
         * @param active initial selection / 초기 선택 */
        Item(String id, String kind, String label, String language, Track live, boolean active) {
            this.id = id;
            this.kind = kind;
            this.label = label;
            this.language = language;
            this.live = live;
            this.active = active;
        }

        /** Returns the track ID. / 트랙 식별자를 반환한다.
         * @return resource identifier / 리소스 식별자 */
        public String getId() { return id; }

        /** Returns the role of the track. / 트랙의 역할을 반환한다.
         * @return role or empty string / 역할 또는 빈 문자열 */
        public String getKind() { return kind; }

        /** Returns the label of the track. / 트랙의 이름을 반환한다.
         * @return label or empty string / 이름 또는 빈 문자열 */
        public String getLabel() { return label; }

        /** Returns the language of the track. / 트랙의 언어를 반환한다.
         * @return language tag or empty string / 언어 태그 또는 빈 문자열 */
        public String getLanguage() { return language; }

        /** Changes the active flag and notifies the current owner. / 활성 플래그를 바꾸고 현재 소유 목록에 알린다.
         * @param value new active flag / 새 활성 플래그 */
        void activate(boolean value) {
            if (active != value) {
                active = value;
                if (list != null) {
                    list.changed(this);
                }
            }
        }
    }

    /** AudioTrack view with an independent enable flag. / 독립 활성 플래그가 있는 AudioTrack 뷰. */
    public static final class Audio extends Item {
        /** Creates an audio track. / 오디오 트랙을 만든다.
         * @param id resource identifier / 리소스 식별자
         * @param kind semantic role / 트랙의 역할
         * @param label display name / 표시 이름
         * @param language language tag / 언어 태그
         * @param live live source track / 실시간 원본 트랙
         * @param enabled initial enable flag / 초기 활성 플래그 */
        Audio(String id, String kind, String label, String language, Track live, boolean enabled) {
            super(id, kind, label, language, live, enabled);
        }

        /** Reports whether this track is audible. / 이 트랙을 재생할지 알려 준다.
         * @return current enable flag / 현재 활성 플래그 */
        public boolean isEnabled() { return active; }

        /** Enables or disables this audio track. / 오디오 트랙을 켜거나 끈다.
         * @param enabled new enable flag / 새 활성 플래그 */
        public void setEnabled(boolean enabled) { activate(enabled); }
    }

    /** VideoTrack view with exclusive selection within its list. / 목록에서 배타적으로 선택되는 VideoTrack 뷰. */
    public static final class Video extends Item {
        /** Creates a video track. / 비디오 트랙을 만든다.
         * @param id resource identifier / 리소스 식별자
         * @param kind semantic role / 트랙의 역할
         * @param label display name / 표시 이름
         * @param language language tag / 언어 태그
         * @param live live source track / 실시간 원본 트랙
         * @param selected initial selection / 초기 선택 */
        Video(String id, String kind, String label, String language, Track live, boolean selected) {
            super(id, kind, label, language, live, selected);
        }

        /** Reports the selection flag. / 선택 플래그를 반환한다.
         * @return current selection / 현재 선택 */
        public boolean isSelected() { return active; }

        /** Selects or deselects the video track. / 비디오 트랙을 선택하거나 선택을 해제한다.
         * @param selected new selection / 새 선택 */
        public void setSelected(boolean selected) { activate(selected); }
    }

    /** Shared live indexed list and track event dispatch. / 공통 살아 있는 인덱스 목록과 트랙 이벤트 전달. */
    public abstract static class TrackList extends EventTarget {
        /** Element that owns this list. / 목록을 보유하는 요소. */
        private final MediaElements.Media media;
        /** Source order of the tracks. / 소스 순서대로 보관하는 트랙. */
        final List<Item> items = new ArrayList<Item>();

        /** Creates a list for a media element. / 미디어 요소의 목록을 만든다.
         * @param media element state / 요소 상태 */
        TrackList(MediaElements.Media media) { this.media = media; }

        /** Returns the current number of tracks. / 현재 트랙 수를 반환한다.
         * @return length of this list / 목록의 길이 */
        public int getLength() { return items.size(); }

        /** Reads the live track at an index. / 현재 해당 인덱스의 트랙을 읽는다.
         * @param index track index / 트랙 인덱스
         * @return track or null / 트랙 또는 null */
        Item item(int index) { return index >= 0 && index < items.size() ? items.get(index) : null; }

        /** Finds the first matching identifier. / 일치하는 첫 번째 식별자를 찾는다.
         * @param id resource identifier / 리소스 식별자
         * @return matching track or null / 일치하는 트랙 또는 null */
        public Item getTrackById(String id) {
            for (Item track : items) { // 목록 순서대로 일치하는 식별자를 찾는다.
                if (track.getId().equals(id)) {
                    return track;
                }
            }
            return null;
        }

        /** Adds a new member and queues its track event. / 새 구성원을 추가하고 트랙 이벤트를 예약한다.
         * @param track new member / 새 구성원 */
        void add(Item track) {
            items.add(track);
            track.list = this;
            queue(new TrackEvent("addtrack", false, false, track));
        }

        /** Removes live members missing from the stream. / 스트림에 남아 있지 않은 실시간 구성원을 제거한다.
         * @param members current stream membership / 현재 스트림 구성원 */
        void removeMissing(List<Track> members) {
            for (int i = 0; i < items.size();) { // 제거된 항목의 자리에는 다음 항목이 오므로 인덱스를 유지한다.
                Item track = items.get(i);
                if (members.contains(track.live)) {
                    i++;
                } else {
                    items.remove(i);
                    track.list = null;
                    queue(new TrackEvent("removetrack", false, false, track));
                }
            }
        }

        /** Reconciles a player's current metadata while preserving surviving track objects.
         * 재생기의 현재 메타데이터와 목록을 맞추면서 남아 있는 트랙 객체를 보존한다.
         * @param tracks player tracks / 재생기 트랙
         * @param video whether this is the video list / 영상 목록인지 여부 */
        void updateFile(List<TrackPlayback.Track> tracks, boolean video) {
            List<Item> ordered = new ArrayList<Item>();
            for (TrackPlayback.Track descriptor : tracks) { // 이 목록과 같은 종류만 컨테이너 순서대로 배치한다.
                if (descriptor.video != video) {
                    continue;
                }
                Item item = getTrackById(descriptor.id);
                if (item == null) {
                    item = video ? new Video(descriptor.id, descriptor.kind, descriptor.label, descriptor.language, null, descriptor.initial)
                            : new Audio(descriptor.id, descriptor.kind, descriptor.label, descriptor.language, null, descriptor.initial);
                    add(item);
                }
                ordered.add(item);
            }
            Iterator<Item> it = items.iterator();
            while (it.hasNext()) { // 새 목록에서 없어지는 트랙을 제거하고 이벤트를 올린다.
                Item item = it.next();
                if (!ordered.contains(item)) {
                    it.remove();
                    item.list = null;
                    queue(new TrackEvent("removetrack", false, false, item));
                }
            }
            items.clear();
            items.addAll(ordered);
        }

        /** Silently clears membership for resource replacement. / 리소스 교체 시 이벤트 없이 트랙을 제거한다. */
        void clear() {
            for (Item track : items) { // 기존 스크립트 참조에서 트랙 속성을 바꿔도 새 리소스에 영향이 없게 한다.
                track.list = null;
            }
            items.clear();
        }

        /** Reconciles selection and schedules a notification. / 선택 상태를 조정하고 변경 통지를 예약한다.
         * @param track changed member / 변경된 구성원 */
        void changed(Item track) {
            queue(new Event("change", false, false));
            media.owner().playbackTracksChanged(media);
        }

        /** Enqueues an event in the current resource's task sequence. / 현재 리소스의 작업 순서에 이벤트를 예약한다.
         * @param event event to deliver / 전달할 이벤트 */
        private void queue(final Event event) {
            media.owner().queueTask(media, new Runnable() {
                /** Delivers the trusted list event. / 신뢰되는 목록 이벤트를 전달한다. */
                public void run() {
                    media.owner().fireTrackEvent(TrackList.this, event);
                }
            }, false);
        }
    }

    /** The element's native AudioTrackList. / 요소의 AudioTrackList. */
    public static final class AudioList extends TrackList {
        /** Creates the audio list. / 오디오 목록을 만든다.
         * @param media element state / 요소 상태 */
        AudioList(MediaElements.Media media) { super(media); }
    }

    /** The element's native VideoTrackList. / 요소의 VideoTrackList. */
    public static final class VideoList extends TrackList {
        /** Creates the video list. / 비디오 목록을 만든다.
         * @param media element state / 요소 상태 */
        VideoList(MediaElements.Media media) { super(media); }

        /** Returns the single selected track's index. / 선택된 트랙 하나의 인덱스를 반환한다.
         * @return index or -1 / 인덱스 또는 -1 */
        public int getSelectedIndex() {
            for (int i = 0; i < items.size(); i++) { // 현재 표시하도록 선택한 첫 트랙을 찾는다.
                if (items.get(i).active) {
                    return i;
                }
            }
            return -1;
        }

        /** Deselects any previous video track before sending the selection change. / 선택 변경을 알리기 전에 이전 비디오 선택을 해제한다.
         * @param track changed track / 변경된 트랙 */
        @Override
        void changed(Item track) {
            if (track.active) { // 트랙 한 개만 선택 상태를 갖도록 다른 트랙을 해제한다.
                for (Item other : items) { // 이 목록에 들어 있는 대체 트랙을 훑는다.
                    if (other != track) {
                        other.active = false;
                    }
                }
            }
            super.changed(track);
        }
    }
}
