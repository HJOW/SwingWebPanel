package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.host.TimeRangesValue;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.playback.MediaRanges;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaBuffer;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaSegments;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaSegments.Segment;

/** Native SourceBuffer, using a worker for byte-stream framing and the page loop for publishing updates.
 * 바이트 구분은 작업 스레드에서, 갱신 공개는 문서 루프에서 하는 네이티브 SourceBuffer. */
public final class SourceBufferObject extends EventTarget {
    /** Bounded queue of coded append operations. / 인코딩 데이터 추가 작업의 유한 큐. */
    private static final ThreadPoolExecutor WORK = new ThreadPoolExecutor(2, 2, 10L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<Runnable>(8), new ThreadFactory() {
                /** Creates a background parser worker. / 백그라운드 구분 작업 스레드를 만든다.
                 * @param task pool runnable / 작업 풀 Runnable
                 * @return daemon worker / 데몬 작업 스레드 */
                public Thread newThread(Runnable task) {
                    Thread thread = new Thread(task, "swingwebpanel-media-append");
                    thread.setDaemon(true);
                    return thread;
                }
            });
    static {
        WORK.allowCoreThreadTimeOut(true);
    }

    /** Owning source. / 소유 소스. */
    private final MediaSourceObject source;
    /** Accepted coded segments and visible ranges. / 받아들인 인코딩 조각과 표시 범위. */
    final MediaBuffer media = new MediaBuffer();
    /** MIME type and codec declaration for subsequent appends. / 후속 추가에 사용할 MIME 유형과 코덱 선언. */
    private String type;
    /** Current parser; an abort replaces it so running jobs cannot modify later input. / 취소 시 교체하여 이전 작업이 새 입력을 바꾸지 못하게 하는 구분기. */
    private MediaSegments parser;
    /** Whether the buffer remains in its source. / 버퍼가 소스에 남아 있는지 여부. */
    private boolean attached = true;
    /** Whether an append or remove operation is underway. / 추가나 구간 제거가 진행 중인지 여부. */
    private boolean updating;
    /** Ticket invalidated by abort or detach. / 취소나 연결 해제 시 무효화되는 작업 번호. */
    private int generation;
    /** Currently queued or running coded append. / 현재 대기 중이거나 실행하는 데이터 추가. */
    private Future<?> job;
    /** Whether media should be appended as a sequence on the timeline. / 미디어를 시간축에 순서대로 추가할지 여부. */
    private boolean sequence;
    /** Offset applied to segment timecodes. / 세그먼트 시간에 적용할 오프셋. */
    private double offset;
    /** Inclusive start of the append window. / 추가 창의 시작 시각. */
    private double windowStart;
    /** Exclusive end of the append window. / 추가 창의 끝 시각. */
    private double windowEnd = Double.POSITIVE_INFINITY;

    /** Creates a buffer for a supported media type. / 지원 미디어 유형의 버퍼를 만든다.
     * @param source owning media source / 소유 미디어 소스
     * @param type byte-stream content type / 바이트 스트림 콘텐츠 유형 */
    SourceBufferObject(MediaSourceObject source, String type) {
        this.source = source;
        this.type = type;
        parser = newParser();
    }

    /** Returns the full declared type of this buffer. / 버퍼의 전체 선언 미디어 유형을 반환한다.
     * @return MIME type and optional codecs / MIME 유형과 선택 코덱 */
    public String contentType() {
        return type;
    }

    /** Returns an immutable snapshot of encoded ranges for the player. / 재생기에 전달할 인코딩 구간의 불변 스냅샷을 반환한다.
     * @return encoded media pieces / 인코딩 미디어 조각 */
    public List<MediaBuffer.Piece> snapshot() {
        return media.snapshot();
    }

    /** Returns the current coded time ranges. / 인코딩 데이터의 현재 시각 구간을 반환한다.
     * @return buffered ranges / 보관한 구간 */
    public MediaRanges ranges() {
        return media.buffered();
    }

    /** Returns whether an update is running. / 갱신이 진행 중인지 반환한다.
     * @return updating flag / 갱신 중 플래그 */
    public boolean isUpdating() {
        return updating;
    }

    /** Returns a time-range snapshot for scripts. / 스크립트에 시각 구간 스냅샷을 반환한다.
     * @return time ranges / 시각 구간 */
    public TimeRangesValue getBuffered() {
        requireAttached();
        return new TimeRangesValue(ranges());
    }

    /** Returns the current append mode. / 현재 추가 모드를 반환한다.
     * @return segments or sequence / segments 또는 sequence */
    public String getMode() {
        return sequence ? "sequence" : "segments";
    }

    /** Changes between timestamps and append-ordered playback. / 타임스탬프 재생과 추가 순서 재생 사이를 전환한다.
     * @param mode requested enum value / 요청한 열거 값 */
    public void setMode(String mode) {
        if (!"segments".equals(mode) && !"sequence".equals(mode)) {
            throw JsException.typeError("Invalid SourceBuffer mode");
        }
        requireIdle();
        source.requireOpen(true);
        if (parser.pendingLength() != 0) {
            throw DomException.invalidState("An incomplete media unit is still being parsed");
        }
        boolean enable = "sequence".equals(mode);
        if (enable && !sequence) {
            offset = MediaSourceObject.rangeEnd(ranges());
            media.resetSequence();
        }
        sequence = enable;
    }

    /** Returns the configured timestamp offset. / 설정한 타임스탬프 오프셋을 반환한다.
     * @return seconds / 초 */
    public double getTimestampOffset() {
        return offset;
    }

    /** Sets the timestamp offset of subsequent media segments. / 후속 세그먼트의 타임스탬프 오프셋을 설정한다.
     * @param value signed offset in seconds / 초 단위 오프셋 */
    public void setTimestampOffset(double value) {
        requireFinite(value);
        requireIdle();
        source.requireOpen(true);
        if (parser.pendingLength() != 0) {
            throw DomException.invalidState("An incomplete media unit is still being parsed");
        }
        offset = value;
        media.resetSequence();
    }

    /** Returns the beginning of the append window. / 추가 창의 시작 시각을 반환한다.
     * @return seconds / 초 */
    public double getAppendWindowStart() {
        return windowStart;
    }

    /** Changes the lower bound of subsequently appended media. / 후속 추가 미디어의 시작 범위를 바꾼다.
     * @param value new start time / 새 시작 시각 */
    public void setAppendWindowStart(double value) {
        requireFinite(value);
        requireIdle();
        if (value < 0 || value >= windowEnd) {
            throw JsException.typeError("Invalid append window start");
        }
        windowStart = value;
    }

    /** Returns the end of the append window. / 추가 창의 끝 시각을 반환한다.
     * @return seconds or infinity / 초 또는 무한대 */
    public double getAppendWindowEnd() {
        return windowEnd;
    }

    /** Changes the exclusive end of subsequently appended media. / 후속 추가 미디어의 끝 범위를 바꾼다.
     * @param value new end time / 새 끝 시각 */
    public void setAppendWindowEnd(double value) {
        requireIdle();
        if (Double.isNaN(value) || value <= windowStart) {
            throw JsException.typeError("Invalid append window end");
        }
        windowEnd = value;
    }

    /** Queues a coded append using an independent copy of the caller's input. / 호출자 입력의 독립 복사본으로 데이터 추가를 예약한다.
     * @param data snapshotted BufferSource bytes / 복사한 BufferSource 바이트 */
    void append(final byte[] data) {
        requireIdle();
        source.requireOpen(true);
        if (data.length > MediaBuffer.MAX_BYTES - media.length() - parser.pendingLength()) {
            throw new DomException("QuotaExceededError", DomException.QUOTA_EXCEEDED_ERR, "SourceBuffer byte quota exceeded");
        }
        final int ticket = begin();
        final MediaSegments selected = parser;
        final String contentType = type;
        try {
            job = WORK.submit(new Runnable() {
                /** Parses encoded bytes away from the document and EDT. / 문서·EDT와 별도로 인코딩 바이트를 구분한다. */
                public void run() {
                    List<Segment> parsed = null;
                    try {
                        parsed = selected.append(data);
                        source.api.validateInitialization(parsed, contentType);
                    } catch (MediaException e) {
                        parsed = null;
                    }
                    final List<Segment> result = parsed;
                    source.api.web.post(new Runnable() {
                        /** Publishes only the currently active append. / 현재 활성 추가 작업만 공개한다. */
                        public void run() {
                            complete(ticket, result);
                        }
                    });
                }
            });
        } catch (RejectedExecutionException e) {
            failUpdate();
        }
    }

    /** Queues removal of a presentation range. / 표시 구간을 제거하는 작업을 예약한다.
     * @param start inclusive start / 제거 시작 시각
     * @param end exclusive end / 제거 끝 시각 */
    public void remove(final double start, final double end) {
        requireIdle();
        double duration = source.getDuration();
        if (!finite(start) || Double.isNaN(end) || Double.isNaN(duration) || start < 0 || start > duration || end <= start) {
            throw JsException.typeError("Invalid SourceBuffer removal range");
        }
        source.requireOpen(true);
        final int ticket = begin();
        source.api.web.post(new Runnable() {
            /** Applies removal while the buffer still owns this operation. / 버퍼가 이 작업을 소유한 동안 제거를 적용한다. */
            public void run() {
                if (ticket == generation && updating) {
                    media.remove(start, end);
                    succeed();
                }
            }
        });
    }

    /** Cancels the current append and discards incomplete parser input. / 현재 추가 작업을 취소하고 구분기의 미완성 입력을 버린다. */
    public void abort() {
        requireAttached();
        source.requireOpen(false);
        cancelUpdate();
        parser = newParser();
        Segment init = media.initialization();
        if (init != null) { // 이미 받아들인 초기화는 새 구분기에 다시 연결한다.
            try {
                parser.append(init.bytes());
            } catch (MediaException impossible) {
                throw DomException.invalidState("Cannot restore accepted media initialization");
            }
        }
        windowStart = 0.0;
        windowEnd = Double.POSITIVE_INFINITY;
    }

    /** Changes the declared format for the next initialization. / 다음 초기화부터 사용할 형식 선언을 바꾼다.
     * @param value full media type / 전체 미디어 유형 */
    public void changeType(String value) {
        requireIdle();
        if (value.length() == 0) {
            throw JsException.typeError("SourceBuffer media type is empty");
        }
        if (!source.api.supports(value)) {
            throw DomException.notSupported("Unsupported replacement byte stream type");
        }
        source.requireOpen(true);
        type = value;
        parser = newParser();
    }

    /** Commits a finite final unit before a normal end of stream. / 정상 스트림 종료 전에 마지막 단위를 확정한다.
     * @throws MediaException if the byte stream is incomplete or invalid / 바이트 스트림이 불완전하거나 올바르지 않으면 */
    void finish() throws MediaException {
        List<Segment> result = parser.end();
        source.api.validateInitialization(result, type);
        if (!result.isEmpty()) {
            media.add(result, sequence, offset, windowStart, windowEnd);
            source.accepted(this);
        }
    }

    /** Cancels the current operation and releases encoded data. / 현재 작업을 취소하고 인코딩 데이터를 해제한다. */
    void detach() {
        cancelUpdate();
        attached = false;
        parser = null;
        media.clear();
    }

    /** Creates a parser for the current container. / 현재 컨테이너의 구분기를 만든다.
     * @return empty parser / 빈 구분기 */
    private MediaSegments newParser() {
        return MediaSegments.create(AudioDecoders.normalizeMime(type).endsWith("/webm"));
    }

    /** Marks the buffer busy before scheduling work. / 작업을 예약하기 전에 버퍼를 갱신 상태로 만든다.
     * @return new update ticket / 새 갱신 번호 */
    private int begin() {
        updating = true;
        source.queue(this, "updatestart");
        return ++generation;
    }

    /** Completes one append when the parser result is current. / 구분 결과가 현재 작업이면 하나의 추가를 완료한다.
     * @param ticket update ticket / 갱신 번호
     * @param result parsed segments or null for error / 구분 세그먼트 또는 오류면 null */
    private void complete(int ticket, List<Segment> result) {
        if (!updating || ticket != generation) {
            return;
        }
        if (result == null) {
            failUpdate();
            return;
        }
        media.add(result, sequence, offset, windowStart, windowEnd);
        source.reportProtection(result);
        succeed();
    }

    /** Delivers successful update notifications in order. / 갱신 성공 알림을 순서대로 전달한다. */
    private void succeed() {
        job = null;
        updating = false;
        source.accepted(this);
        source.queue(this, "update");
        source.queue(this, "updateend");
    }

    /** Signals a failed update and a media decoding error. / 갱신 실패 및 미디어 복호 오류를 알린다. */
    private void failUpdate() {
        job = null;
        updating = false;
        parser.reset();
        source.queue(this, "error");
        source.queue(this, "updateend");
        source.appendError();
    }

    /** Cancels or invalidates the update and queues abort events. / 갱신을 취소하거나 무효화하고 중단 이벤트를 예약한다. */
    private void cancelUpdate() {
        if (updating) {
            generation++;
            updating = false;
            if (job != null) {
                job.cancel(true);
                if (job instanceof Runnable) {
                    WORK.remove((Runnable) job);
                }
                job = null;
            }
            source.queue(this, "abort");
            source.queue(this, "updateend");
        }
    }

    /** Checks whether this buffer may still be used. / 버퍼를 계속 사용할 수 있는지 확인한다. */
    private void requireAttached() {
        if (!attached) {
            throw DomException.invalidState("SourceBuffer has been removed");
        }
    }

    /** Checks that no update is running on this buffer. / 버퍼에 갱신이 실행 중인지 확인한다. */
    private void requireIdle() {
        requireAttached();
        if (updating) {
            throw DomException.invalidState("SourceBuffer is updating");
        }
    }

    /** Rejects values outside the Web IDL double range. / Web IDL double 범위를 벗어난 값을 거부한다.
     * @param value numeric input / 숫자 입력 */
    private static void requireFinite(double value) {
        if (!finite(value)) {
            throw JsException.typeError("A finite time is required");
        }
    }

    /** Tests for a finite numeric time. / 유한한 시각인지 확인한다.
     * @param value numeric input / 숫자 입력
     * @return true for finite values / 유한하면 true */
    private static boolean finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
