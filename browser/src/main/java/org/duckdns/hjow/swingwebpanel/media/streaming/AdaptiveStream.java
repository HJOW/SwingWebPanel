package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.crypto.Aes;
import org.duckdns.hjow.swingwebpanel.crypto.AesModes;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.playback.MediaRanges;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaSegments.Segment;

/** Loads HLS or DASH segments into the same encoded playback input used by MediaSource. / HLS·DASH 세그먼트를 MediaSource와 같은 인코딩 재생 입력에 넣는다. */
public final class AdaptiveStream {
    /** Cap on one manifest fetched from a nested or refreshed location. / 중첩 또는 갱신 주소의 매니페스트 한도. */
    public static final int MAX_MANIFEST_BYTES = 1024 * 1024;
    /** Bound on following nested HLS master playlists. / 중첩 마스터 플레이리스트의 최대 단계. */
    private static final int MAX_PLAYLIST_LEVELS = 8;
    /** Retained content before the current read head when retiring encoded bytes. / 인코딩 바이트 정리 때 현재 읽기 위치 앞에 남길 초. */
    private static final double BACK_BUFFER = 12;
    /** Empty initialization applied to resources that can be independently decoded. / 독립 복호 가능한 리소스에 적용할 빈 초기화. */
    private static final Segment STANDALONE_HEADER = new Segment(true, Double.NaN, Double.NaN, new byte[0]);

    /** Supplies policy-checked requests, cancellation and published state notifications. / 정책 확인 요청, 취소, 공개 상태 알림을 제공한다. */
    public interface Transport {
        /** Fetches owned bytes through the document's configured transport. / 문서에 설정한 전송 경로에서 소유 바이트를 가져온다.
         * @param url requested URL / 요청 URL
         * @param offset byte range start, zero for unbounded requests / 범위 시작. 전체 응답이면 0
         * @param length byte range length, or -1 for an unbounded request / 범위 길이. 전체 응답이면 -1
         * @param limit maximum accepted byte count / 받아들일 바이트 수 한도
         * @return received body and its effective URL / 수신 본문과 최종 주소
         * @throws MediaException if the response fails or exceeds a bound / 응답에 실패하거나 한도를 넘으면 */
        Response fetch(String url, long offset, long length, int limit) throws MediaException;

        /** Returns whether the document or request was cancelled. / 문서나 요청이 취소되었는지 반환한다. */
        boolean isCancelled();

        /** Delivers the updated atomic input to the player owner. / 갱신한 원자적 입력을 재생기 소유자에게 전달한다. */
        void published(StreamingInput input);
    }

    /** One completed response needed by the adaptive stream loader. / 적응형 스트림 판독에 필요한 완성 응답 하나. */
    public static final class Response {
        /** Effective retrieval location after redirects. / 리디렉션 뒤 최종 수신 주소. */
        final String url;
        /** Owned received bytes. / 소유한 수신 바이트. */
        final byte[] bytes;

        /** Creates a response with its completed owned byte array. / 수신을 마친 소유 배열로 응답을 만든다. */
        public Response(String url, byte[] bytes) {
            this.url = url;
            this.bytes = bytes;
        }
    }

    /** Opens a transport worker's complete manifest and publishes decoded container timelines until it ends. / 전송 작업자의 완성 매니페스트를 열고 종료할 때까지 컨테이너 시간축을 공개한다.
     * @param format recognized manifest format / 인식한 매니페스트 형식
     * @param response initial manifest response / 첫 매니페스트 응답
     * @param transport policy-checked transport and notifications / 정책 검사 전송과 알림
     * @param video selected video module, or null for audio only / 선택 영상 모듈. 오디오만 사용하면 null
     * @throws MediaException on failed media loading / 미디어를 읽지 못하면 */
    public static void load(AdaptiveFormat format, Response response, Transport transport, VideoProvider video) throws MediaException {
        Loader loader = new Loader(transport, video);
        if (format == AdaptiveFormat.HLS) {
            loader.hls(response);
        } else {
            loader.dash(response);
        }
    }

    /** Validates a navigation manifest and detects a supported video representation. / 탐색 매니페스트를 검사하고 지원 영상 표현을 확인한다. */
    public static boolean usesVideo(AdaptiveFormat format, Response response, VideoProvider video) throws MediaException {
        if (format == AdaptiveFormat.HLS) {
            HlsManifest.parse(response.bytes, response.url);
            return false;
        }
        DashManifest parsed = DashManifest.parse(response.bytes, response.url, System.currentTimeMillis());
        if (video == null) {
            return false;
        }
        for (DashManifest.Period period : parsed.periods) { // 구간의 영상 표현을 현재 선택 모듈에 대조한다.
            for (DashManifest.Representation rep : period.representations) { // 지원 영상이 하나라도 있으면 영상 제어기를 선택한다.
                if (supportedVideo(rep, dashType(rep), video)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Prevents construction. / 객체 생성을 막는다. */
    private AdaptiveStream() {
    }

    /** Retains current state and referenced tracks for one manifest worker. / 매니페스트 작업자 하나의 현재 상태와 참조 트랙을 유지한다. */
    private static final class Loader {
        /** Owning document transport. / 소유 문서 전송 경로. */
        final Transport transport;
        /** Optional video playback provider. / 선택 영상 재생 공급자. */
        final VideoProvider video;
        /** Published timeline shared with playback. / 재생에 공유하는 공개 시간축. */
        final StreamingInput input = new StreamingInput();
        /** Stable selected track buffers ordered by their first appearance. / 처음 나타난 순서의 안정적인 트랙 버퍼. */
        final Map<String, TrackBuffer> tracks = new LinkedHashMap<String, TrackBuffer>();
        /** Last loaded DASH sequence for each representation and period. / 표현과 구간별 마지막 DASH 수신 순번. */
        final Map<String, Long> usedDash = new HashMap<String, Long>();
        /** Selected DASH representation per period and media kind. / 구간과 종류별 선택한 DASH 표현. */
        final Map<String, String> selectedDash = new HashMap<String, String>();
        /** First live DASH time used to align its moving window to the player. / 이동하는 첫 DASH 창을 재생기에 맞추기 위한 시각. */
        double dashAnchor = Double.NaN;

        /** Creates the worker with its injected transport. / 전달받은 전송 경로로 작업자를 만든다. */
        Loader(Transport transport, VideoProvider video) {
            this.transport = transport;
            this.video = video;
        }

        /** Opens an HLS Media Playlist and refreshes live declarations until ENDLIST. / HLS 미디어 목록을 열고 ENDLIST까지 실시간 선언을 갱신한다. */
        void hls(Response root) throws MediaException {
            Response response = root;
            HlsManifest playlist = HlsManifest.parse(response.bytes, response.url);
            for (int depth = 0; !playlist.variants.isEmpty(); depth++) { // 지원 변형이 가리키는 목록까지 제한된 깊이로 따라간다.
                if (depth == MAX_PLAYLIST_LEVELS) {
                    throw SegmentResource.invalid("Too many nested HLS master playlists");
                }
                response = manifest(selectHls(playlist));
                playlist = HlsManifest.parse(response.bytes, response.url);
            }
            TrackBuffer track = track("audio");
            long previous = -1;
            double clock = 0.0;
            // 새 순번만 수신하고 ENDLIST 전에는 변경 주기에 따라 같은 재생 목록을 다시 읽는다.
            while (true) {
                boolean advanced = false;
                for (HlsManifest.Segment segment : playlist.segments) { // 현재 목록에 새로 나타난 순번을 재생 순서에서 처리한다.
                    if (segment.sequence <= previous) {
                        continue;
                    }
                    checkCancelled();
                    previous = segment.sequence;
                    advanced = true;
                    if (segment.gap) {
                        // 가져올 수 없는 조각은 재생에서 생략한다.
                        continue;
                    }
                    if (segment.initialization != null) {
                        HlsManifest.Initialization init = segment.initialization;
                        track.prepare(init.resource, init.key, segment.discontinuity, "audio/mp4", segment.sequence);
                    }
                    byte[] bytes = envelope(fetch(segment.resource, MediaBuffer.MAX_BYTES).bytes, segment.key, segment.sequence);
                    if (segment.initialization == null) {
                        track.addComplete(bytes, "audio/mpeg", clock, Double.NaN);
                    } else {
                        track.addFragment(bytes, clock, Double.POSITIVE_INFINITY, true, 0);
                    }
                    clock = track.end();
                    publish(playlist.live ? Double.POSITIVE_INFINITY : Double.NaN, false);
                }
                if (!playlist.live) {
                    finish(clock);
                    return;
                }
                delay(playlist.targetDuration * (advanced ? 1.0 : 0.5));
                response = manifest(response.url);
                playlist = HlsManifest.parse(response.bytes, response.url);
                if (!playlist.variants.isEmpty()) {
                    throw SegmentResource.invalid("Live HLS Media Playlist changed to a master");
                }
            }
        }

        /** Selects the lowest supported initial variant or its default alternate audio. / 초기 지원 품질 중 최저 전송률 또는 기본 대체 오디오를 선택한다. */
        private String selectHls(HlsManifest playlist) throws MediaException {
            HlsManifest.Variant best = null;
            String chosen = null;
            for (HlsManifest.Variant variant : playlist.variants) { // AAC·영상 전용 HLS 변형은 기본 복호 경로에서 제외한다.
                if (variant.video || !AdaptiveFormat.HLS.supportsCodecs(variant.codecs, null)) {
                    continue;
                }
                if (best == null || variant.bandwidth < best.bandwidth) {
                    best = variant;
                    chosen = variant.url;
                }
            }
            if (best == null) {
                throw unsupported("HLS master has no supported FLAC or MP3 variant");
            }
            HlsManifest.Rendition explicit = null;
            for (HlsManifest.Rendition value : playlist.audio) { // 선택 변형의 그룹에서 외부 기본 오디오를 먼저 사용한다.
                if (value.group.equals(best.audioGroup) && (explicit == null || value.preferred)) {
                    explicit = value;
                    if (value.preferred) {
                        break;
                    }
                }
            }
            return explicit != null && explicit.url != null ? explicit.url : chosen;
        }

        /** Loads static or sliding-window DASH references in media time order. / 정적 또는 이동 창 DASH 참조를 미디어 시각 순서로 읽는다. */
        void dash(Response root) throws MediaException {
            Response response = root;
            // 개별 MPD의 새 구간을 읽은 뒤 동적 MPD만 수신 시각에 맞춰 갱신한다.
            while (true) {
                DashManifest mpd = DashManifest.parse(response.bytes, response.url, System.currentTimeMillis());
                boolean supported = false;
                for (DashManifest.Period period : mpd.periods) { // 각 구간의 지원 영상·오디오 트랙을 동일 시간축으로 처리한다.
                    DashManifest.Representation sound = selectDash(period, false);
                    DashManifest.Representation picture = video == null ? null : selectDash(period, true);
                    if (sound != null || picture != null) {
                        supported = true;
                        dashPeriod(mpd, period, sound, picture);
                    }
                }
                if (!supported) {
                    throw unsupported("DASH manifest has no supported representation");
                }
                if (!mpd.live) {
                    finish(duration());
                    return;
                }
                delay(mpd.updatePeriod);
                response = manifest(response.url);
            }
        }

        /** Finds a playable representation while preferring the previously selected live encoding. / 재생 가능한 표현을 찾을 때 이전에 선택한 실시간 표현을 우선한다. */
        private DashManifest.Representation selectDash(DashManifest.Period period, boolean picture) {
            String key = period.start + (picture ? "/video" : "/audio");
            String current = selectedDash.get(key);
            DashManifest.Representation best = null;
            for (DashManifest.Representation representation : period.representations) { // 지원 형식의 표현만 전송률 후보로 삼는다.
                String mime = dashType(representation);
                if (picture != mime.startsWith("video/") || !dashSupported(representation, mime, picture)) {
                    continue;
                }
                if (current != null && current.equals(representation.id)) {
                    return representation;
                }
                if (best == null || representation.bandwidth < best.bandwidth) {
                    best = representation;
                }
            }
            if (best != null) {
                selectedDash.put(key, best.id);
            }
            return best;
        }

        /** Verifies that the selected decoder handles the representation's complete MIME and codec declaration. / 선택 복호기가 표현의 MIME·코덱 선언 전체를 지원하는지 확인한다. */
        private boolean dashSupported(DashManifest.Representation rep, String mime, boolean picture) {
            String declaration = rep.codecs.isEmpty() ? mime : mime + "; codecs=" + rep.codecs;
            if (picture) {
                return supportedVideo(rep, mime, video);
            }
            return (rep.initialization == null || "audio/mp4".equals(mime) || "audio/webm".equals(mime))
                    && !AudioDecoders.canPlayType(declaration).isEmpty();
        }

        /** Expands one period from its chosen audio and video representations. / 선택 오디오·영상 표현에서 구간 하나를 확장한다. */
        private void dashPeriod(DashManifest mpd, DashManifest.Period period, DashManifest.Representation sound,
                DashManifest.Representation picture) throws MediaException {
            DashCursor audio = sound == null ? null : new DashCursor(period, sound, track("audio"));
            DashCursor frames = picture == null ? null : new DashCursor(period, picture, track("video"));
            if (Double.isNaN(dashAnchor)) {
                double first = Math.max(audio == null ? 0 : audio.nextTime(), frames == null ? 0 : frames.nextTime());
                if (Double.isInfinite(first)) {
                    return;
                }
                dashAnchor = mpd.live ? first : 0.0;
            }
            // 오디오와 영상이 모두 있을 때 더 이른 조각의 URI를 먼저 읽어 공통 재생 범위를 늘린다.
            while (true) {
                double a = audio == null ? Double.POSITIVE_INFINITY : audio.nextTime();
                double v = frames == null ? Double.POSITIVE_INFINITY : frames.nextTime();
                if (Double.isInfinite(a) && Double.isInfinite(v)) {
                    return;
                }
                DashCursor next = a <= v ? audio : frames;
                next.append(dashAnchor);
                publish(mpd.live ? Double.POSITIVE_INFINITY : mpd.duration, false);
            }
        }

        /** Cursor over not-yet-received references of one period and representation. / 구간·표현 하나의 아직 수신하지 않은 참조를 가리킨다. */
        private final class DashCursor {
            /** Owning DASH period. / 소유 DASH 구간. */
            private final DashManifest.Period period;
            /** Selected media representation. / 선택한 미디어 표현. */
            private final DashManifest.Representation representation;
            /** Existing buffer for this media kind. / 미디어 종류에 배정한 기존 버퍼. */
            private final TrackBuffer target;
            /** Sequence identity across live reloads. / 실시간 갱신에서 유지하는 순번 식별자. */
            private final String id;
            /** Next index in the current snapshot. / 현재 스냅샷의 다음 위치. */
            private int index;
            /** Whether a one-resource presentation remains to be opened. / 단일 리소스 표시가 아직 남아 있는지 여부. */
            private boolean whole;

            /** Skips sequences already published by the loader. / 작업자가 이미 공개한 순번을 건너뛴다. */
            DashCursor(DashManifest.Period period, DashManifest.Representation representation, TrackBuffer target) {
                this.period = period;
                this.representation = representation;
                this.target = target;
                id = target.name + "/" + period.start + "/" + representation.id;
                Long last = usedDash.get(id);
                whole = representation.complete != null && last == null;
                if (last != null) {
                    while (index < representation.segments.size() && representation.segments.get(index).number <= last.longValue()) {
                        index++; // 목록에서 재생기에 이미 전달한 순번을 넘긴다.
                    }
                }
            }

            /** Returns the next presentation timestamp or infinity past the snapshot. / 다음 프레젠테이션 시각 또는 스냅샷 끝이면 무한대를 반환한다. */
            double nextTime() {
                if (whole) {
                    return period.start;
                }
                return index < representation.segments.size()
                        ? representation.offset + (double) representation.segments.get(index).time / representation.timescale
                        : Double.POSITIVE_INFINITY;
            }

            /** Fetches and appends the next reference, clipping it to the containing period. / 다음 참조를 가져와 구간 범위에 맞춰 추가한다. */
            void append(double anchor) throws MediaException {
                String mime = dashType(representation);
                double end = Double.isNaN(period.duration) ? Double.POSITIVE_INFINITY : period.start + period.duration - anchor;
                if (whole) {
                    target.addComplete(fetch(representation.complete, MediaBuffer.MAX_BYTES).bytes, mime, period.start - anchor, end);
                    whole = false;
                    usedDash.put(id, Long.valueOf(0));
                    return;
                }
                DashManifest.Segment segment = representation.segments.get(index++);
                if (representation.initialization != null) {
                    target.prepare(representation.initialization, null, Double.doubleToLongBits(period.start), mime, segment.number);
                    target.addFragment(fetch(segment.resource, MediaBuffer.MAX_BYTES).bytes, Math.max(0, period.start - anchor),
                            end, false, representation.offset - anchor);
                } else {
                    double start = representation.offset + (double) segment.time / representation.timescale - anchor;
                    target.addComplete(fetch(segment.resource, MediaBuffer.MAX_BYTES).bytes, mime, start, end);
                }
                usedDash.put(id, Long.valueOf(segment.number));
            }
        }

        /** Obtains the stable buffer for this stream kind. / 스트림 종류의 안정적인 버퍼를 얻는다. */
        private TrackBuffer track(String name) {
            TrackBuffer existing = tracks.get(name);
            if (existing == null) {
                existing = new TrackBuffer(name);
                tracks.put(name, existing);
            }
            return existing;
        }

        /** Owns one routed encoded track and translates segment clocks. / 경로를 지정한 인코딩 트랙 하나를 소유하고 세그먼트 시계를 변환한다. */
        private final class TrackBuffer {
            /** Stable route name used for buffer selection. / 버퍼 선택의 안정적인 경로 이름. */
            final String name;
            /** Retained coded segments. / 보유 인코딩 세그먼트. */
            final MediaBuffer media = new MediaBuffer();
            /** Effective container type. / 적용 컨테이너 유형. */
            private String mime;
            /** Last initialization resource. / 이전 초기화 리소스. */
            private SegmentResource previous;
            /** Last encryption scope for initialization. / 이전 초기화의 암호 범위. */
            private HlsManifest.Key previousKey;
            /** Current period or discontinuity group. / 현재 구간 또는 불연속 구간 그룹. */
            private long group;
            /** Incremental container framer. / 증분 컨테이너 구분기. */
            private MediaSegments parser;

            /** Creates a track with a stable playback source buffer identity. / 재생 소스 버퍼 식별자를 유지하는 트랙을 만든다. */
            TrackBuffer(String name) {
                this.name = name;
            }

            /** Reads a changed initialization map and starts a fresh container reader. / 바뀐 초기화 맵을 읽고 새 컨테이너 판독기를 시작한다. */
            void prepare(SegmentResource resource, HlsManifest.Key key, long discontinuity, String type, long number) throws MediaException {
                if (parser != null && group == discontinuity && sameResource(previous, resource) && sameKey(previousKey, key)) {
                    return;
                }
                requireType(type);
                parser = MediaSegments.create(type.endsWith("/webm"));
                List<Segment> metadata = parser.append(envelope(fetch(resource, MediaBuffer.MAX_BYTES).bytes, key, number));
                if (metadata.size() != 1 || !metadata.get(0).initialization || parser.pendingLength() != 0) {
                    throw SegmentResource.invalid("Invalid adaptive media initialization");
                }
                add(metadata, 0, 0, Double.POSITIVE_INFINITY);
                previous = resource;
                previousKey = key;
                group = discontinuity;
            }

            /** Appends complete stream units with their mapped playback window. / 완성 스트림 단위를 대응 재생 구간에 추가한다. */
            void addFragment(byte[] bytes, double start, double end, boolean align, double offset) throws MediaException {
                List<Segment> fragments = parser.append(bytes);
                fragments.addAll(parser.end());
                if (fragments.isEmpty() || fragments.get(0).initialization) {
                    throw SegmentResource.invalid("Missing adaptive media segment");
                }
                add(fragments, align ? start - fragments.get(0).timestamp : offset, start, end);
            }

            /** Adds an independently decodable complete file, including packed HLS MP3. / 패킹된 HLS MP3를 포함해 독립적으로 복호할 수 있는 파일을 추가한다. */
            void addComplete(byte[] bytes, String type, double time, double maximum) throws MediaException {
                requireType(type);
                MediaData data = MediaData.of(bytes);
                double duration;
                try {
                    PcmSource decoder = type.startsWith("video/") ? video.open(data) : AudioDecoders.openMedia(data, type, DecodeLimits.DEFAULT);
                    try {
                        duration = (double) decoder.getFrameCount() / decoder.getSampleRate();
                    } finally {
                        decoder.close();
                    }
                } finally {
                    data.release();
                }
                if (duration <= 0) {
                    throw SegmentResource.invalid("Missing duration of standalone adaptive segment");
                }
                double limit = Double.isNaN(maximum) ? Double.POSITIVE_INFINITY : maximum;
                if (media.initialization() != STANDALONE_HEADER) {
                    add(Collections.singletonList(STANDALONE_HEADER), 0, 0, limit);
                }
                parser = null;
                add(Collections.singletonList(new Segment(false, 0, duration, bytes)), time, Math.max(0, time), limit);
            }

            /** Rejects switching to a decoder with a different media container mid-track. / 같은 트랙에서 서로 다른 컨테이너 복호기로 전환하는 것을 거부한다. */
            private void requireType(String type) throws MediaException {
                if (mime != null && !mime.equals(type)) {
                    throw unsupported("Adaptive stream changed media container");
                }
                mime = type;
            }

            /** Adds encoded data, waiting for consumption when the retained window is full. / 남은 창이 가득 찼을 때 소비를 기다리며 인코딩 데이터를 추가한다. */
            private void add(List<Segment> pieces, double translate, double start, double end) throws MediaException {
                long size = 0;
                for (Segment unit : pieces) { // 추가한 모든 단위의 인코딩 크기를 구한다.
                    size += unit.length();
                }
                if (size > MediaBuffer.MAX_BYTES || media.snapshot().isEmpty() && size + media.length() > MediaBuffer.MAX_BYTES) {
                    throw new MediaException(MediaException.Kind.TOO_LARGE, "Adaptive media segment exceeds the buffer");
                }
                while (media.length() + size > MediaBuffer.MAX_BYTES) { // 유효한 재생 데이터는 보존하고 이미 소비한 구간만 정리한다.
                    media.discardBefore(input.playhead() - BACK_BUFFER, true);
                    if (media.length() + size > MediaBuffer.MAX_BYTES && input.playhead() + 0.0001 >= end()) {
                        media.discardBefore(input.playhead() + 0.0001, false);
                        if (media.length() + size > MediaBuffer.MAX_BYTES) {
                            throw new MediaException(MediaException.Kind.TOO_LARGE, "Initialization and adaptive segment exceed the buffer");
                        }
                    }
                    if (media.length() + size > MediaBuffer.MAX_BYTES) {
                        delay(0.1);
                    }
                }
                media.add(pieces, false, translate, start, end);
            }

            /** Returns the end of visible coded media in this track. / 이 트랙의 마지막 표시 미디어 시각을 반환한다. */
            double end() {
                return rangeEnd(media.buffered());
            }
        }

        /** Publishes playable intersections with the most recent duration. / 사용 가능한 교집합과 최근 재생 길이를 공개한다. */
        private void publish(double duration, boolean ended) throws MediaException {
            checkCancelled();
            List<StreamingInput.Buffer> buffers = new ArrayList<StreamingInput.Buffer>();
            MediaRanges ranges = null;
            for (TrackBuffer track : tracks.values()) { // 준비한 각 트랙의 바이트와 범위를 재생기 스냅샷에 함께 넘긴다.
                MediaRanges available = track.media.buffered();
                if (available.size() > 0) {
                    buffers.add(new StreamingInput.Buffer(track, track.mime, track.media.snapshot()));
                }
                ranges = ranges == null ? available : intersect(ranges, available);
            }
            if (ranges != null && ranges.size() > 0) {
                input.publish(buffers, ranges, ended ? rangeEnd(ranges) : duration, ended);
                transport.published(input);
            }
        }

        /** Reports normal end or a playlist without playable media. / 정상 종료 또는 재생 미디어가 없는 목록을 보고한다. */
        private void finish(double end) throws MediaException {
            if (end <= 0) {
                throw unsupported("Adaptive playlist yielded no playable samples");
            }
            publish(end, true);
            if (!input.isEnded()) {
                throw SegmentResource.invalid("Adaptive track timelines do not overlap");
            }
        }

        /** Returns the latest buffered end of any selected track. / 선택 트랙들의 최신 버퍼 끝을 반환한다. */
        private double duration() {
            double end = 0;
            for (TrackBuffer track : tracks.values()) { // 미디어를 수신한 트랙의 범위를 합산한다.
                end = Math.max(end, track.end());
            }
            return end;
        }

        /** Fetches a bounded nested or updated playlist. / 한도가 있는 중첩 또는 갱신 플레이리스트를 가져온다. */
        private Response manifest(String url) throws MediaException {
            return fetch(new SegmentResource(url), MAX_MANIFEST_BYTES);
        }

        /** Fetches one protected or ranged resource while the request is active. / 요청이 활성일 때 보호 또는 범위 리소스 하나를 가져온다. */
        private Response fetch(SegmentResource resource, int limit) throws MediaException {
            checkCancelled();
            if (resource.length > limit) {
                throw new MediaException(MediaException.Kind.TOO_LARGE, "Adaptive resource range exceeds the buffer");
            }
            Response response = transport.fetch(resource.url, resource.start, resource.length, limit);
            checkCancelled();
            if (response.bytes.length > limit || resource.length >= 0 && response.bytes.length != resource.length) {
                throw SegmentResource.invalid("Adaptive resource byte range does not match the response");
            }
            return response;
        }

        /** Opens a complete HLS AES-128 envelope using its manifest key and explicit or implicit IV. / HLS 매니페스트 키 및 명시·암묵 IV로 AES-128 암호 외피를 해제한다. */
        private byte[] envelope(byte[] bytes, HlsManifest.Key key, long number) throws MediaException {
            if (key == null) {
                return bytes;
            }
            if (key.url == null) {
                throw unsupported("Unsupported HLS encryption method: " + key.method);
            }
            byte[] value = fetch(new SegmentResource(key.url), 16).bytes;
            if (value.length != 16) {
                throw SegmentResource.invalid("HLS requires a 16-byte identity key");
            }
            Aes cipher = new Aes(value);
            try {
                return AesModes.cbc(cipher, key.iv(number), bytes, false);
            } catch (GeneralSecurityException failure) {
                throw new MediaException(MediaException.Kind.CORRUPT, "Invalid HLS segment encryption", failure);
            } finally {
                cipher.destroy();
                Arrays.fill(value, (byte) 0);
            }
        }

        /** Allows cancellation during live reload or backpressure. / 실시간 갱신과 역압 대기 중에 취소할 수 있게 한다. */
        private void delay(double seconds) throws MediaException {
            long until = System.nanoTime() + (long) (Math.max(0.1, Math.min(60.0, seconds)) * 1000000000L);
            try {
                while (System.nanoTime() < until) { // 기다리는 동안에도 수신 요청의 취소 여부를 확인한다.
                    checkCancelled();
                    long millis = Math.max(1, (until - System.nanoTime()) / 1000000L);
                    Thread.sleep(Math.min(100, millis));
                }
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
                throw new MediaException(MediaException.Kind.CANCELLED, "Adaptive media loading was interrupted", failure);
            }
        }

        /** Stops immediately after the owner requests cancellation. / 소유자가 취소를 요청한 직후 작업을 중지한다. */
        private void checkCancelled() throws MediaException {
            if (transport.isCancelled() || Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "Adaptive media loading was cancelled");
            }
        }
    }

    /** Checks the optional decoder for a declared WebM representation. / 선언한 WebM 표현을 선택 복호기에서 지원하는지 확인한다. */
    private static boolean supportedVideo(DashManifest.Representation rep, String mime, VideoProvider video) {
        String declaration = rep.codecs.isEmpty() ? mime : mime + "; codecs=" + rep.codecs;
        return "video/webm".equals(mime) && !video.canPlayType(declaration).isEmpty();
    }

    /** Uses the declared representation MIME or infers a supported type from known codec identifiers. / 표현의 명시적 MIME 또는 알려진 코덱에서 판별한 지원 유형을 사용한다. */
    private static String dashType(DashManifest.Representation rep) {
        String type = AudioDecoders.normalizeMime(rep.mime);
        if (type != null && !type.isEmpty()) {
            return type;
        }
        if ("video".equals(rep.kind) || AdaptiveFormat.isVideoCodec(rep.codecs)) {
            return "video/webm";
        }
        return "opus".equals(rep.codecs) || "vorbis".equals(rep.codecs) ? "audio/webm" : "audio/mp4";
    }

    /** Compares the contents named by two byte range references. / 두 바이트 범위 참조가 가리키는 내용을 비교한다. */
    private static boolean sameResource(SegmentResource a, SegmentResource b) {
        return a != null && a.url.equals(b.url) && a.start == b.start && a.length == b.length;
    }

    /** Compares initialization key addressing and IVs across a live refresh. / 실시간 갱신 전후의 초기화 키 주소와 IV를 비교한다. */
    private static boolean sameKey(HlsManifest.Key a, HlsManifest.Key b) {
        return a == b || a != null && b != null && a.url != null && a.url.equals(b.url) && Arrays.equals(a.explicitIv, b.explicitIv);
    }

    /** Returns the last retained end or zero before the first segment. / 마지막으로 보유한 끝 시각, 첫 세그먼트 전에는 0을 반환한다. */
    private static double rangeEnd(MediaRanges ranges) {
        return ranges.size() == 0 ? 0 : ranges.end(ranges.size() - 1);
    }

    /** Finds ranges in which both adaptive tracks can play. / 두 적응형 트랙을 함께 재생할 수 있는 범위를 구한다. */
    private static MediaRanges intersect(MediaRanges a, MediaRanges b) {
        MediaRanges result = MediaRanges.EMPTY;
        int i = 0;
        int j = 0;
        while (i < a.size() && j < b.size()) { // 현재 구간의 교집합을 기록하고 먼저 끝난 쪽을 진행한다.
            result = result.add(Math.max(a.start(i), b.start(j)), Math.min(a.end(i), b.end(j)));
            if (a.end(i) <= b.end(j)) {
                i++;
            } else {
                j++;
            }
        }
        return result;
    }

    /** Reports that a manifest has no usable playback route. / 매니페스트에 사용할 재생 경로가 없음을 알린다. */
    private static MediaException unsupported(String message) {
        return new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, message);
    }
}
