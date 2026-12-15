package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.playback.MediaRanges;

/** Immutable encoded snapshots delivered from MediaSource to one playback thread.
 * MediaSource에서 재생 스레드 하나로 전달하는 불변 인코딩 스냅샷. */
public final class StreamingInput {
    /** One SourceBuffer and its encoded pieces, in append order. / 한 SourceBuffer와 추가 순서의 인코딩 조각. */
    public static final class Buffer {
        /** SourceBuffer identity, stable across snapshots. / 스냅샷 사이에서 고정된 SourceBuffer 식별자. */
        final Object key;
        /** Container MIME and codec declaration. / 컨테이너 MIME 유형과 코덱 선언. */
        final String type;
        /** Encoded pieces accepted from the document. / 문서가 받아들인 인코딩 조각. */
        final List<MediaBuffer.Piece> pieces;

        /** Creates an independent playback input snapshot. / 독립 재생 입력 스냅샷을 만든다.
         * @param key source buffer identifier / 소스 버퍼 식별자
         * @param type container type / 컨테이너 유형
         * @param pieces immutable buffer snapshot / 불변 버퍼 스냅샷 */
        public Buffer(Object key, String type, List<MediaBuffer.Piece> pieces) {
            this.key = key;
            this.type = type;
            this.pieces = pieces;
        }
    }

    /** Values published together to the playback thread. / 재생 스레드에 함께 공개하는 값. */
    static final class State {
        /** Available source buffers. / 사용 가능한 소스 버퍼. */
        final List<Buffer> buffers;
        /** Common buffered range. / 공통 버퍼 범위. */
        final MediaRanges ranges;
        /** Current declared duration. / 현재 선언한 재생 시간. */
        final double duration;
        /** Whether the source has reached its normal end. / 소스가 정상 종료했는지 여부. */
        final boolean ended;

        /** Constructs an immutable presentation snapshot. / 불변 표시 스냅샷을 생성한다.
         * @param buffers source buffers / 소스 버퍼
         * @param ranges shared coded ranges / 공통 인코딩 범위
         * @param duration declared duration / 선언 재생 시간
         * @param ended normal end flag / 정상 종료 플래그 */
        State(List<Buffer> buffers, MediaRanges ranges, double duration, boolean ended) {
            this.buffers = Collections.unmodifiableList(new ArrayList<Buffer>(buffers));
            this.ranges = ranges;
            this.duration = duration;
            this.ended = ended;
        }
    }

    /** Current atomic snapshot. / 현재 원자적 스냅샷. */
    private volatile State state = new State(Collections.<Buffer>emptyList(), MediaRanges.EMPTY, Double.NaN, false);

    /** Publishes a new set of encoded bytes and presentation ranges. / 인코딩 바이트와 표시 구간의 새 상태를 공개한다.
     * @param buffers accepted source buffer snapshots / 받아들인 소스 버퍼 스냅샷
     * @param ranges shared coded ranges / 공통 인코딩 범위
     * @param duration declared duration / 선언 재생 시간
     * @param ended normal end flag / 정상 종료 플래그 */
    public void publish(List<Buffer> buffers, MediaRanges ranges, double duration, boolean ended) {
        state = new State(buffers, ranges, duration, ended);
    }

    /** Returns the latest atomic presentation snapshot. / 최근 원자적 표시 스냅샷을 반환한다.
     * @return current state / 현재 상태 */
    State state() {
        return state;
    }
}
