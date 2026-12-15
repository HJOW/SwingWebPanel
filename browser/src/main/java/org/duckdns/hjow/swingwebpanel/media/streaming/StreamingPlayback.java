package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.BufferedPcmSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ContainerAudio;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.audio.TrackAudioMix;
import org.duckdns.hjow.swingwebpanel.media.encryption.MediaProtection;
import org.duckdns.hjow.swingwebpanel.media.playback.MediaRanges;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaBuffer.Piece;

/** Decodes MediaSource buffers on the existing player worker and maps them to one output clock.
 * 기존 재생 작업 스레드에서 MediaSource 버퍼를 복호하고 한 출력 시계에 맞춘다. */
public final class StreamingPlayback implements VideoSource, BufferedPcmSource {
    /** Stable output clock for different audio tracks and silent video. / 서로 다른 오디오 트랙과 무음 영상에 공통인 출력 시계. */
    private static final int RATE = 48000;
    /** Maximum number of output frames converted in one read. / 한 번 읽을 때 변환할 최대 출력 프레임 수. */
    private static final int BLOCK = 1024;
    /** Leading tolerance accommodating a codec's initial blocks before the first complete display frame. / 첫 완성 화면 전 초기 코덱 블록을 수용하는 선행 시간 오차. */
    private static final double LEAD = 0.05;

    /** A decoder for one independently indexed group from a SourceBuffer. / SourceBuffer의 독립 색인 그룹 하나를 복호한다. */
    private static final class Decoder {
        /** Encoded resource owned until this decoder is replaced. / 복호기를 교체할 때까지 소유하는 인코딩 리소스. */
        final MediaData data;
        /** Ordered pieces included in the decoder's current index. / 현재 복호 색인에 포함된 조각 순서. */
        final List<Piece> group;
        /** Track choices for this container group. / 컨테이너 그룹의 트랙 선택. */
        final TrackPlayback local;
        /** Optional video frame source. / 선택 영상 프레임 소스. */
        final VideoSource video;
        /** Common-rate audio mixer over this group's source, or null for silent video. / 이 그룹 소스의 공통 표본화율 믹서. 무음 영상이면 null. */
        final TrackAudioMix audio;
        /** First position of the decoder clock relative to the presentation. / 표시 시간축 기준 복호기 시계의 시작점. */
        final double origin;

        /** Owns an opened presentation group. / 연 표시 그룹을 소유한다.
         * @param data encoded media / 인코딩 미디어
         * @param group indexed fragments / 색인한 조각
         * @param local local track selection / 지역 트랙 선택
         * @param video video source if any / 영상 소스가 있는 경우 사용
         * @param audio common-rate sound source / 공통 표본화율 음성 소스
         * @param origin decoder time origin / 복호기 시각 원점 */
        Decoder(MediaData data, List<Piece> group, TrackPlayback local, VideoSource video, TrackAudioMix audio, double origin) {
            this.data = data;
            this.group = group;
            this.local = local;
            this.video = video;
            this.audio = audio;
            this.origin = origin;
        }

        /** Tests whether an already indexed resource contains the chosen piece. / 이미 색인한 리소스에 선택 조각이 있는지 확인한다.
         * @param target chosen piece / 선택 조각
         * @return true if already indexed / 이미 색인했으면 true */
        boolean contains(Piece target) {
            for (Piece piece : group) { // 표시 구간만 바뀌었으면 인코딩 색인을 재사용한다.
                if (piece.encoded == target.encoded && piece.offset == target.offset) {
                    return true;
                }
            }
            return false;
        }

        /** Releases the decoder and underlying encoded data. / 복호기와 인코딩 데이터를 해제한다. */
        void close() {
            try {
                if (audio != null) {
                    audio.close();
                } else if (video != null) {
                    video.close();
                }
            } finally {
                data.release();
            }
        }
    }

    /** Streaming input published by the page. / 문서가 공개한 스트리밍 입력. */
    private final StreamingInput inputs;
    /** Enabled video provider for an HTML video element. / HTML 비디오 요소의 활성 영상 공급자. */
    private final TrackPlayback.VideoTracks videoProvider;
    /** HTML media track catalog and selection. / HTML 미디어 트랙 목록 및 선택 상태. */
    private final TrackPlayback global;
    /** Player limits applied to ordinary decoders. / 보통 복호기에 적용하는 재생기 한도. */
    private final DecodeLimits limits;
    /** Cached input decoder for each active SourceBuffer. / 활성 SourceBuffer마다 캐시한 입력 복호기. */
    private final Map<Object, Decoder> decoders = new HashMap<Object, Decoder>();
    /** Track catalogs from the first decoded group of each current buffer. / 현재 버퍼별 첫 복호 그룹의 트랙 목록. */
    private final Map<Object, List<TrackPlayback.Track>> catalogs = new HashMap<Object, List<TrackPlayback.Track>>();
    /** Optional protection callbacks shared by the buffer decoders. / 버퍼 복호기가 공유하는 선택적 보호 콜백. */
    private final MediaProtection protection;
    /** Most recent source snapshot examined on the player thread. / 재생 스레드에서 마지막으로 검사한 소스 스냅샷. */
    private StreamingInput.State observed;
    /** Current output frame. / 현재 출력 프레임. */
    private volatile long position;
    /** Whether the source has an audio output. / 소스에서 오디오 출력을 사용하는지 여부. */
    private volatile boolean hasAudio;
    /** Reusable mix of a single coded time range. / 인코딩 시간 구간 하나의 공통 합산 버퍼. */
    private final int[] samples = new int[BLOCK * 2];
    /** Temporary decoded PCM for one buffer. / 버퍼 하나의 임시 복호 PCM. */
    private final byte[] scratch = new byte[BLOCK * 4];

    /** Opens streaming playback from the first available coded range. / 첫 인코딩 구간에서 스트리밍 재생을 시작한다.
     * @param inputs live presentation input / 실시간 표시 입력
     * @param provider optional video provider / 선택 영상 공급자
     * @param global track state exposed to HTML / HTML에 노출하는 트랙 상태
     * @param limits decoder limits / 복호기 한도
     * @throws MediaException when the initial media cannot be opened / 초기 미디어를 열 수 없으면 */
    public StreamingPlayback(StreamingInput inputs, TrackPlayback.VideoTracks provider, TrackPlayback global, DecodeLimits limits)
            throws MediaException {
        this(inputs, provider, global, limits, null);
    }

    /** Opens an appended timeline with key and initialization data callbacks. / 키와 초기화 데이터 콜백으로 추가 재생 시간축을 연다.
     * @param inputs stream snapshots / 스트림 스냅샷
     * @param provider optional video provider / 선택 영상 공급자
     * @param global shared track selections / 공유 트랙 선택
     * @param limits decoder limits / 복호 한도
     * @param protection optional protection callbacks / 선택 보호 콜백
     * @throws MediaException when the first snapshot cannot be opened / 첫 스냅샷을 열 수 없으면 */
    public StreamingPlayback(StreamingInput inputs, TrackPlayback.VideoTracks provider, TrackPlayback global, DecodeLimits limits,
            MediaProtection protection) throws MediaException {
        this.protection = protection;
        this.inputs = inputs;
        this.videoProvider = provider;
        this.global = global;
        this.limits = limits;
        boolean success = false;
        try {
            update();
            success = true;
        } finally {
            if (!success) {
                close();
            }
        }
    }

    /** Returns the fixed common sample rate. / 공통 고정 표본화율을 반환한다.
     * @return audio sample rate / 오디오 표본화율 */
    public int getSampleRate() {
        return RATE;
    }

    /** Uses stereo for all inputs to allow later track changes. / 나중의 트랙 변경을 위해 모든 입력을 스테레오로 처리한다.
     * @return two channels / 두 채널 */
    public int getChannels() {
        return 2;
    }

    /** Uses the final timeline only after end of stream. / 스트림 종료 뒤 최종 시간축 길이를 반환한다.
     * @return known frame count, otherwise -1 / 알려진 프레임 수 또는 -1 */
    public long getFrameCount() {
        StreamingInput.State state = inputs.state();
        return state.ended ? Math.max(0L, Math.round(state.duration * RATE)) : -1;
    }

    /** Reports that indexed retained ranges can be sought. / 색인해 보관한 범위를 탐색할 수 있음을 알린다.
     * @return true / true */
    public boolean isSeekable() {
        return true;
    }

    /** Returns the next output frame. / 다음 출력 프레임을 반환한다.
     * @return frame position / 프레임 위치 */
    public long getPosition() {
        return position;
    }

    /** Moves the clock; track cursors follow on demand. / 시계를 옮긴다. 트랙 판독기는 필요할 때 따라간다.
     * @param frame requested position / 요청 위치 */
    public void seekToFrame(long frame) {
        long total = getFrameCount();
        position = Math.max(0, total < 0 ? frame : Math.min(total, frame));
        inputs.consumed((double) position / RATE);
    }

    /** Returns the contiguous buffered end at the current position. / 현재 위치부터 연속해서 보관한 프레임의 끝을 반환한다.
     * @return buffered end frame / 버퍼 끝 프레임 */
    public long getBufferedFrames() {
        return rangeEnd(inputs.state(), position);
    }

    /** Starts decoding whenever at least one frame is ready. / 프레임 하나 이상이 준비되면 복호를 시작한다.
     * @return one frame / 프레임 하나 */
    public int getDecodeBlockFrames() {
        return 1;
    }

    /** Returns whether the requested frame can be read or is at a final EOF. / 요청 프레임을 읽을 수 있거나 최종 파일 끝인지 확인한다.
     * @param frame requested position / 요청 위치
     * @return true if no new append is required / 데이터 추가가 필요하지 않으면 true */
    public boolean canRead(long frame) {
        StreamingInput.State state = inputs.state();
        return rangeEnd(state, frame) > frame || state.ended && frame >= Math.round(state.duration * RATE);
    }

    /** Reports whether the currently opened source contains audio. / 현재 연 소스에 오디오가 포함됐는지 반환한다.
     * @return true when audio can be sent to the device / 장치에 음성을 보내야 하면 true */
    public boolean hasAudio() {
        return hasAudio;
    }

    /** Mixes active encoded groups over the next visible time interval. / 다음 표시 구간에서 활성 인코딩 그룹을 합산한다.
     * @param target output interleaved PCM16 / 출력 인터리브 PCM16
     * @param offset byte offset / 바이트 위치
     * @param length maximum output bytes / 최대 출력 바이트 수
     * @return bytes written or -1 at final end / 기록 바이트 수 또는 최종 끝이면 -1
     * @throws MediaException if a decoder fails / 복호기가 실패하면 */
    public int read(byte[] target, int offset, int length) throws MediaException {
        StreamingInput.State state = update();
        long end = rangeEnd(state, position);
        if (end <= position) {
            return state.ended && position >= Math.round(state.duration * RATE) ? -1 : 0;
        }
        int count = (int) Math.min(end - position, Math.min(BLOCK, length / 4));
        double time = (double) position / RATE;
        for (StreamingInput.Buffer buffer : state.buffers) { // 각 버퍼의 데이터 교체 경계에서 현재 읽기 블록을 자른다.
            int i = pieceAt(buffer, time);
            if (i >= 0) {
                count = limitCount(count, buffer.pieces.get(i).ranges, time, position);
            }
        }
        Arrays.fill(samples, 0, count * 2, 0);
        for (StreamingInput.Buffer buffer : state.buffers) { // 현재 위치의 모든 활성 오디오 출력을 합친다.
            int i = pieceAt(buffer, time);
            if (i >= 0) {
                mix(decoder(buffer, i), time, count);
            }
        }
        for (int i = 0; i < count * 2; i++) { // 합산 표본을 PCM16으로 제한해 출력한다.
            int sample = Math.max(-32768, Math.min(32767, samples[i]));
            target[offset++] = (byte) sample;
            target[offset++] = (byte) (sample >> 8);
        }
        position += count;
        inputs.consumed((double) position / RATE);
        return count * 4;
    }

    /** Selects an independently buffered video frame at the current media time. / 현재 미디어 시각에서 독립 버퍼의 영상 화면을 선택한다.
     * @param seconds media presentation time / 미디어 표시 시각
     * @return frame or null / 화면 또는 null
     * @throws MediaException if video decoding fails / 영상 복호가 실패하면 */
    public BufferedImage frameAt(double seconds) throws MediaException {
        StreamingInput.State state = update();
        String id = global.video();
        if (id == null || videoProvider == null) {
            return null;
        }
        for (StreamingInput.Buffer buffer : state.buffers) { // 현재 영상 선택 트랙을 가지고 있는 버퍼를 찾는다.
            if (!AudioDecoders.normalizeMime(buffer.type).startsWith("video/")) {
                continue;
            }
            int i = pieceAt(buffer, seconds);
            if (i >= 0) {
                Decoder decoder = decoder(buffer, i);
                for (TrackPlayback.Track track : decoder.local.tracks()) { // 선택한 ID에 해당하는 화면만 읽는다.
                    if (track.video && track.id.equals(id)) {
                        decoder.local.choose(global.audio(), id);
                        return decoder.video.frameAt(Math.max(0.0, seconds - decoder.origin));
                    }
                }
            }
        }
        return null;
    }

    /** Releases the active decoders and temporary materializations. / 활성 복호기와 임시 구성 데이터를 해제한다. */
    public void close() {
        for (Decoder decoder : decoders.values()) { // 현재 열려 있는 파일 및 복호기를 모두 닫는다.
            decoder.close();
        }
        decoders.clear();
    }

    /** Discards decoders for removed SourceBuffers upon a new published state. / 새 공개 상태를 받으면 삭제한 SourceBuffer의 복호기를 버린다.
     * @return newest state / 최신 상태 */
    private StreamingInput.State update() throws MediaException {
        StreamingInput.State state = inputs.state();
        if (observed != state) {
            Set<Object> keys = new HashSet<Object>();
            boolean changed = false;
            for (StreamingInput.Buffer buffer : state.buffers) { // 새 스냅샷에 있는 버퍼 식별자를 모은다.
                keys.add(buffer.key);
                if (!catalogs.containsKey(buffer.key)) { // 처음 나타난 오디오·영상 버퍼에서 트랙 정보를 읽는다.
                    int first = firstPiece(buffer);
                    if (first >= 0) {
                        catalogs.put(buffer.key, decoder(buffer, first).local.tracks());
                        changed = true;
                    }
                }
            }
            Iterator<Map.Entry<Object, Decoder>> it = decoders.entrySet().iterator();
            while (it.hasNext()) { // 제거된 버퍼의 임시 미디어를 닫는다.
                Map.Entry<Object, Decoder> entry = it.next();
                if (!keys.contains(entry.getKey())) {
                    entry.getValue().close();
                    it.remove();
                    changed |= catalogs.remove(entry.getKey()) != null;
                }
            }
            if (changed) {
                updateCatalog(state);
            }
            observed = state;
        }
        return state;
    }

    /** Publishes current tracks in SourceBuffer order. / SourceBuffer 순서로 현재 트랙을 공개한다.
     * @param state current immutable snapshot / 현재 불변 스냅샷 */
    private void updateCatalog(StreamingInput.State state) {
        List<TrackPlayback.Track> catalog = new ArrayList<TrackPlayback.Track>();
        Set<String> audioIds = new HashSet<String>();
        Set<String> videoIds = new HashSet<String>();
        for (StreamingInput.Buffer buffer : state.buffers) { // 각 버퍼의 트랙을 순서대로 합친다.
            List<TrackPlayback.Track> entries = catalogs.get(buffer.key);
            if (entries != null) {
                for (TrackPlayback.Track track : entries) { // 같은 종류에서 중복된 컨테이너 식별자를 한 번만 연결한다.
                    Set<String> ids = track.video ? videoIds : audioIds;
                    if (ids.add(track.id)) {
                        catalog.add(track);
                    }
                }
            }
        }
        hasAudio = !audioIds.isEmpty();
        global.refresh(catalog);
    }

    /** Returns the first playable piece in a source buffer. / 소스 버퍼에서 재생 가능한 첫 조각을 반환한다.
     * @param buffer source buffer snapshot / 소스 버퍼 스냅샷
     * @return piece index or -1 / 조각 인덱스 또는 -1 */
    private static int firstPiece(StreamingInput.Buffer buffer) {
        for (int i = 0; i < buffer.pieces.size(); i++) { // 표시 구간을 하나 이상 가진 첫 조각을 찾는다.
            if (buffer.pieces.get(i).ranges.size() > 0) {
                return i;
            }
        }
        return -1;
    }

    /** Searches the most recently appended piece at the given presentation time. / 해당 표시 시각에 마지막으로 추가된 조각을 찾는다.
     * @param buffer source buffer snapshot / 소스 버퍼 스냅샷
     * @param time media presentation time / 미디어 표시 시각
     * @return matching piece index or -1 / 일치 조각 인덱스 또는 -1 */
    private static int pieceAt(StreamingInput.Buffer buffer, double time) {
        for (int i = buffer.pieces.size() - 1; i >= 0; i--) { // 겹치는 프레임은 나중에 추가한 조각을 우선한다.
            MediaRanges ranges = buffer.pieces.get(i).ranges;
            for (int r = 0; r < ranges.size(); r++) { // 제거 동작으로 나뉜 조각의 현재 유효 구간을 검사한다.
                double start = ranges.start(r);
                if ((time + 0.5 / RATE >= start || time < LEAD && start <= LEAD) && time < ranges.end(r)) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** Finds the end frame of the buffered interval containing a position. / 현재 위치가 속한 버퍼 구간의 끝 프레임을 찾는다.
     * @param state current input ranges / 현재 입력 구간
     * @param frame output frame position / 출력 프레임 위치
     * @return end frame or the input position if absent / 끝 프레임. 버퍼에 없으면 입력 위치 */
    private static long rangeEnd(StreamingInput.State state, long frame) {
        double time = (double) frame / RATE;
        for (int i = 0; i < state.ranges.size(); i++) { // 실제로 이어지는 버퍼 구간 하나만 사용한다.
            double start = state.ranges.start(i);
            double end = state.ranges.end(i);
            if ((time + 0.5 / RATE >= start || time < LEAD && start <= LEAD) && time < end) {
                return Math.round(Math.min(end, Double.isNaN(state.duration) ? end : state.duration) * RATE);
            }
        }
        return frame;
    }

    /** Clips the audio block at the end of one visible range. / 하나의 표시 구간 끝에서 오디오 블록을 제한한다.
     * @param count requested frames / 요청 프레임 수
     * @param ranges selected piece ranges / 선택 조각의 구간
     * @param time first output time / 첫 출력 시각
     * @param frame first output frame / 첫 출력 프레임
     * @return clipped frame count / 제한한 프레임 수 */
    private static int limitCount(int count, MediaRanges ranges, double time, long frame) {
        for (int i = 0; i < ranges.size(); i++) { // 현재 표시 위치와 겹치는 구간의 끝에서 자른다.
            if (time < ranges.end(i)) {
                return (int) Math.min(count, Math.max(1L, Math.round(ranges.end(i) * RATE) - frame));
            }
        }
        return count;
    }

    /** Looks up or opens the decoder including the requested piece. / 요청 조각을 담은 복호기를 찾거나 연다.
     * @param buffer buffer snapshot / 버퍼 스냅샷
     * @param i requested piece index / 요청 조각 인덱스
     * @return source decoder / 소스 복호기
     * @throws MediaException if the group cannot be opened / 그룹을 열 수 없으면 */
    private Decoder decoder(StreamingInput.Buffer buffer, int i) throws MediaException {
        Piece piece = buffer.pieces.get(i);
        Decoder cache = decoders.get(buffer.key);
        if (cache != null && cache.contains(piece)) {
            return cache;
        }
        String mime = AudioDecoders.normalizeMime(buffer.type);
        int first = i;
        int end = i + 1;
        if (mime.endsWith("/webm")) {
            while (first > 0 && contiguous(buffer.pieces.get(first - 1), buffer.pieces.get(first))) { // 이전 클러스터의 예측과 지연 정보를 보존한다.
                first--;
            }
            while (end < buffer.pieces.size() && contiguous(buffer.pieces.get(end - 1), buffer.pieces.get(end))) { // 한 번의 색인에 이어지는 클러스터를 포함한다.
                end++;
            }
        }
        List<Piece> group = new ArrayList<Piece>(buffer.pieces.subList(first, end));
        Decoder opened = open(group, buffer.type, mime.startsWith("video/"));
        decoders.put(buffer.key, opened);
        if (cache != null) {
            cache.close();
        }
        return opened;
    }

    /** Checks whether two encoded clusters can share decoder state. / 두 인코딩 클러스터가 복호 상태를 공유할 수 있는지 확인한다.
     * @param first earlier cluster / 앞 클러스터
     * @param second later cluster / 뒤 클러스터
     * @return true for matching initialization and continuous offsets / 초기화와 시간축 오프셋이 이어지면 true */
    private static boolean contiguous(Piece first, Piece second) {
        return first.initialization == second.initialization && first.offset == second.offset
                && Math.abs(first.encoded.endTimestamp - second.encoded.timestamp) <= LEAD;
    }

    /** Opens an indexed group with the ordinary audio or optional video provider. / 일반 오디오 또는 선택 영상 공급자로 색인할 그룹을 연다.
     * @param group encoded group / 인코딩 그룹
     * @param type declared MIME type / 선언 MIME 유형
     * @param video whether a video decoder is required / 영상 복호기가 필요한지 여부
     * @return owned group decoder / 소유 그룹 복호기
     * @throws MediaException if the group is malformed or unsupported / 그룹이 손상됐거나 미지원이면 */
    private Decoder open(List<Piece> group, String type, boolean video) throws MediaException {
        MediaData data = MediaBuffer.assemble(group);
        TrackPlayback local = new TrackPlayback();
        PcmSource pcm = null;
        TrackAudioMix mix = null;
        boolean success = false;
        try {
            VideoSource images = null;
            Piece first = group.get(0);
            double base = first.offset + first.encoded.timestamp;
            if (video) {
                if (videoProvider == null) {
                    throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "streaming video requires the optional WebM provider");
                }
                images = videoProvider.openTracks(data, local);
                pcm = images;
                base = first.offset;
            } else {
                pcm = ContainerAudio.open(data, type, limits, local, protection);
            }
            if (images == null || images.hasAudio()) {
                hasAudio = true;
                TrackPlayback mixerTracks = new TrackPlayback();
                mixerTracks.choose(java.util.Collections.singleton("pcm"), null);
                mix = new TrackAudioMix(mixerTracks, RATE);
                mix.add("pcm", pcm, 0L);
            }
            Decoder result = new Decoder(data, group, local, images, mix, base);
            success = true;
            return result;
        } finally {
            if (!success) { // 열기를 중간에 실패하면 새 독립 리소스를 모두 닫는다.
                try {
                    if (pcm != null) {
                        pcm.close();
                    }
                } finally {
                    data.release();
                }
            }
        }
    }

    /** Adds this group's active PCM to the current output block. / 이 그룹의 활성 PCM을 현재 출력 블록에 더한다.
     * @param decoder opened group / 연 그룹
     * @param time first output time / 첫 출력 시각
     * @param count output frame count / 출력 프레임 수
     * @throws MediaException when decoding fails / 복호가 실패하면 */
    private void mix(Decoder decoder, double time, int count) throws MediaException {
        if (decoder.audio == null) {
            return;
        }
        Set<String> active = new HashSet<String>();
        for (TrackPlayback.Track track : decoder.local.tracks()) { // 전역 목록에서 활성으로 선택한 트랙을 지역 목록에 반영한다.
            if (!track.video && global.audio().contains(track.id)) {
                active.add(track.id);
            }
        }
        if (active.isEmpty()) {
            return;
        }
        decoder.local.choose(active, global.video());
        long local = Math.round((time - decoder.origin) * RATE);
        int leading = (int) Math.min(count, Math.max(0L, -local));
        decoder.audio.seekToFrame(Math.max(0L, local));
        int channels = decoder.audio.getChannels();
        int read = decoder.audio.read(scratch, 0, (count - leading) * channels * 2);
        for (int sample = 0, out = leading * 2; sample < read; sample += channels * 2, out += 2) { // 모노 입력은 두 출력 채널에 복제한다.
            int right = sample + (channels - 1) * 2;
            samples[out] += (short) ((scratch[sample] & 255) | (scratch[sample + 1] << 8));
            samples[out + 1] += (short) ((scratch[right] & 255) | (scratch[right + 1] << 8));
        }
    }
}
