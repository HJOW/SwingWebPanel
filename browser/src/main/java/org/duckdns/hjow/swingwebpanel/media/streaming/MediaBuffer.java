package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.media.playback.MediaRanges;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaSegments.Segment;

/** Owns the encoded segments and visible coded intervals of a SourceBuffer.
 * SourceBuffer에 저장한 인코딩 세그먼트와 화면에 제공할 인코딩 구간을 관리한다. */
public final class MediaBuffer {
    /** Encoded bytes retained by one source buffer. / 소스 버퍼 하나가 보관할 최대 인코딩 바이트. */
    public static final int MAX_BYTES = 32 * 1024 * 1024;

    /** Immutable coded segment and its mapped output intervals. / 불변 인코딩 세그먼트와 대응되는 출력 구간. */
    public static final class Piece {
        /** Initialization record that applies to this segment. / 이 세그먼트에 적용하는 초기화 레코드. */
        public final Segment initialization;
        /** Encoded segment. / 인코딩 세그먼트. */
        public final Segment encoded;
        /** Timeline translation applied at append time. / 추가 시 설정한 시간축 이동 값. */
        public final double offset;
        /** Visible intervals following append-window and removal rules. / 추가 창과 삭제를 적용한 표시 구간. */
        public final MediaRanges ranges;

        /** Captures the encoded bytes and placement for frame processing. / 프레임 처리용 인코딩 바이트와 위치를 저장한다.
         * @param initialization required initialization / 필요한 초기화
         * @param encoded media segment / 미디어 세그먼트
         * @param offset timeline translation / 시간축 이동
         * @param ranges visible ranges / 표시 구간 */
        Piece(Segment initialization, Segment encoded, double offset, MediaRanges ranges) {
            this.initialization = initialization;
            this.encoded = encoded;
            this.offset = offset;
            this.ranges = ranges;
        }
    }

    /** Most recent initialization accepted by the source buffer. / 소스 버퍼가 받은 최근 초기화. */
    private Segment initialization;
    /** Encoded fragments kept in append order. / 추가 순서대로 보관한 인코딩 조각. */
    private final List<Piece> pieces = new ArrayList<Piece>();
    /** Current normalized presentation intervals. / 현재 정규화한 표시 시간 구간. */
    private MediaRanges visible = MediaRanges.EMPTY;
    /** Running encoded byte count. / 누적 인코딩 바이트 수. */
    private int bytes;
    /** Sequence-mode position for the next segment. / 순서 모드에서 다음 세그먼트를 놓을 위치. */
    private double sequenceEnd = Double.NaN;

    /** Returns the number of accepted bytes. / 받아들인 바이트 수를 반환한다.
     * @return encoded byte count / 인코딩 바이트 수 */
    public int length() {
        return bytes;
    }

    /** Returns the latest accepted initialization, if present. / 받아들인 최근 초기화가 있으면 반환한다.
     * @return latest metadata or null / 최근 메타데이터 또는 null */
    public Segment initialization() {
        return initialization;
    }

    /** Returns an immutable snapshot of media segments. / 미디어 세그먼트의 불변 스냅샷을 반환한다.
     * @return ordered immutable pieces / 순서가 있는 불변 조각 */
    public List<Piece> snapshot() {
        return Collections.unmodifiableList(new ArrayList<Piece>(pieces));
    }

    /** Adds accepted byte-stream units and maps their intervals onto the playback timeline.
     * 받아들인 바이트 스트림 단위를 놓고 구간을 재생 시간축에 대응시킨다.
     * @param segments complete units from the byte-stream parser / 구분기의 완성 쓰기 단위
     * @param sequence whether to append media units consecutively / 미디어 단위를 연속 재생 시각에 놓을지 여부
     * @param offset segment timestamp offset or starting position in sequence mode / 세그먼트 시각 오프셋 또는 순서 모드 시작점
     * @param windowStart start of the append window / 추가 창 시작
     * @param windowEnd end of the append window / 추가 창 끝 */
    public void add(List<Segment> segments, boolean sequence, double offset, double windowStart, double windowEnd) {
        for (Segment segment : segments) { // 들어온 순서대로 초기화 레코드와 시각이 있는 미디어 단위를 저장한다.
            bytes += segment.length();
            if (segment.initialization) {
                initialization = segment;
                continue;
            }
            double translation = offset;
            if (sequence) {
                translation = (Double.isNaN(sequenceEnd) ? offset : sequenceEnd) - segment.timestamp;
                sequenceEnd = segment.endTimestamp + translation;
            }
            double start = Math.max(windowStart, segment.timestamp + translation);
            double end = Math.min(windowEnd, segment.endTimestamp + translation);
            if (start < end && visible.size() != 0 && visible.end(visible.size() - 1) > start) {
                remove(start, end);
            }
            pieces.add(new Piece(initialization, segment, translation, MediaRanges.of(start, end)));
            visible = visible.add(start, end);
        }
    }

    /** Resets the next sequence group's starting time. / 다음 순서 그룹의 시작 시각을 초기화한다. */
    public void resetSequence() {
        sequenceEnd = Double.NaN;
    }

    /** Returns the buffered time intervals after removal and clipping. / 삭제와 창 제한을 반영한 버퍼 시간 구간을 반환한다.
     * @return normalized ranges / 정규화된 구간 */
    public MediaRanges buffered() {
        return visible;
    }

    /** Removes presentation intervals while preserving encoded prediction references. / 인코딩된 예측 참조를 유지하며 표시 시간 구간을 제거한다.
     * @param start first removed time / 제거 시작 시각
     * @param end exclusive end of removal / 제거 끝 시각 */
    public void remove(double start, double end) {
        MediaRanges remaining = MediaRanges.EMPTY;
        for (int i = 0; i < pieces.size(); i++) { // 조각의 표시 구간을 제거 범위 앞뒤로 자른다.
            Piece piece = pieces.get(i);
            MediaRanges keep = MediaRanges.EMPTY;
            for (int j = 0; j < piece.ranges.size(); j++) { // 각 구간에서 남길 양쪽 부분을 계산한다.
                double low = piece.ranges.start(j);
                double high = piece.ranges.end(j);
                keep = keep.add(low, Math.min(high, start)).add(Math.max(low, end), high);
            }
            pieces.set(i, new Piece(piece.initialization, piece.encoded, piece.offset, keep));
            for (int j = 0; j < keep.size(); j++) { // 남은 표시 구간을 읽기용 목록에도 반영한다.
                remaining = remaining.add(keep.start(j), keep.end(j));
            }
        }
        visible = remaining;
    }

    /** Evicts played adaptive segments, retaining the nearest predecessor for prediction. / 재생을 마친 적응형 세그먼트를 비우되 최근 예측 참조 하나를 남긴다. */
    void discardBefore(double time, boolean keepPredecessor) {
        int discard = 0;
        int behind = keepPredecessor ? 1 : 0;
        while (discard + behind < pieces.size()) { // 확정 재생 시각보다 앞서 끝나는 조각만 제거 후보로 고른다.
            Piece next = pieces.get(discard + behind);
            if (next.encoded.endTimestamp + next.offset > time) {
                break;
            }
            discard++;
        }
        if (discard > 0) {
            pieces.subList(0, discard).clear();
            MediaRanges ranges = MediaRanges.EMPTY;
            java.util.Set<Segment> headers = new java.util.HashSet<Segment>();
            headers.add(initialization);
            bytes = initialization == null ? 0 : initialization.length();
            for (Piece piece : pieces) { // 남은 조각과 각 초기화의 실제 메모리 범위를 다시 계산한다.
                bytes += piece.encoded.length();
                if (piece.initialization != null && headers.add(piece.initialization)) {
                    bytes += piece.initialization.length();
                }
                for (int i = 0; i < piece.ranges.size(); i++) { // 남은 구간의 표시 시간축을 다시 만든다.
                    ranges = ranges.add(piece.ranges.start(i), piece.ranges.end(i));
                }
            }
            visible = ranges;
        }
    }

    /** Drops the reference to all retained bytes. / 보관한 모든 바이트의 참조를 버린다. */
    public void clear() {
        initialization = null;
        pieces.clear();
        visible = MediaRanges.EMPTY;
        bytes = 0;
        resetSequence();
    }

    /** Reconstructs one encoded group with the referenced initialization segment.
     * 초기화 세그먼트를 사용해 인코딩 그룹 하나를 다시 구성한다.
     * @param group fragments from one initialization / 같은 초기화를 사용하는 조각
     * @return owned encoded resource / 소유하는 인코딩 리소스
     * @throws MediaException for an unreadable spool or mismatched initialization / 스풀을 읽을 수 없거나 초기화가 일치하지 않으면 */
    public static MediaData assemble(List<Piece> group) throws MediaException {
        if (group.isEmpty()) {
            throw MediaSegments.invalid("the source buffer has no media segments");
        }
        Segment header = group.get(0).initialization;
        MediaSpool spool = new MediaSpool();
        try {
            header.writeTo(spool);
            for (Piece piece : group) { // 하나의 디코더가 읽을 수 있는 초기화·미디어 순서로 기록한다.
                if (piece.initialization != header) {
                    throw MediaSegments.invalid("media segments use incompatible initialization groups");
                }
                piece.encoded.writeTo(spool);
            }
            return spool.finish();
        } catch (IOException e) {
            throw new MediaException(MediaException.Kind.ACCESS_FAILED, "cannot open the appended media data", e);
        } finally {
            spool.discard();
        }
    }
}
