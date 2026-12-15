package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.playback.MediaRanges;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaSegments.Segment;

/** Native MediaSource with a per-document lifetime and one attached presentation.
 * 문서 수명과 연결한 표시 대상 하나를 가진 네이티브 MediaSource. */
public final class MediaSourceObject extends EventTarget {
    /** Upper bound of independent SourceBuffers in one presentation. / 표시 하나에 받을 독립 SourceBuffer의 최대 수. */
    private static final int MAX_BUFFERS = 4;

    /** Media element callbacks for changes and end-of-stream failures. / 상태 변경과 스트림 종료 실패를 받을 미디어 요소. */
    public interface Attachment {
        /** Notifies the element of buffer, duration or end-of-stream changes. / 버퍼·길이·스트림 종료 변경을 요소에 알린다. */
        void changed();

        /** Reports a network or decoding error to the attached element. / 연결 요소에 네트워크나 복호 오류를 알린다.
         * @param reason end-of-stream error kind / 스트림 종료 오류 종류 */
        void failed(String reason);

        /** Receives newly accepted protection metadata for a segment. / 새로 받아들인 세그먼트의 보호 메타데이터를 처리한다. */
        void protectedSegment(Segment segment);
    }

    /** Owning instance of the Window bindings. / Window 바인딩의 소유 인스턴스. */
    final MediaSourceApi api;
    /** All buffers, in creation order. / 생성 순서의 전체 버퍼. */
    private final SourceBufferList buffers = new SourceBufferList();
    /** Buffers that have an accepted initialization segment. / 초기화 세그먼트를 받은 버퍼. */
    private final SourceBufferList active = new SourceBufferList();
    /** Current presentation attachment. / 현재 연결한 표시 대상. */
    private Attachment attachment;
    /** Web-visible state of the source. / 웹에서 관찰할 수 있는 소스 상태. */
    private String state = "closed";
    /** Duration, known after the initial append. / 처음 추가한 뒤에 알 수 있는 재생 시간. */
    private double duration = Double.NaN;
    /** Optional application-provided live seek range. / 애플리케이션이 제공한 선택 실시간 탐색 구간. */
    private MediaRanges liveSeekable = MediaRanges.EMPTY;

    /** Creates a detached source. / 아직 연결하지 않은 소스를 만든다.
     * @param api realm bindings / 렐름 바인딩 */
    MediaSourceObject(MediaSourceApi api) {
        this.api = api;
    }

    /** Returns the live list of all source buffers. / 전체 소스 버퍼의 살아 있는 목록을 반환한다.
     * @return persistent list / 고정 목록 객체 */
    public SourceBufferList getSourceBuffers() {
        return buffers;
    }

    /** Returns the live list of active source buffers. / 활성 소스 버퍼의 살아 있는 목록을 반환한다.
     * @return persistent active list / 고정 활성 목록 객체 */
    public SourceBufferList getActiveSourceBuffers() {
        return active;
    }

    /** Returns closed, open or ended. / closed, open, ended 중 현재 값을 반환한다.
     * @return current source state / 현재 소스 상태 */
    public String getReadyState() {
        return state;
    }

    /** Returns the current duration. / 현재 재생 시간을 반환한다.
     * @return seconds, infinity or NaN / 초, 무한대 또는 NaN */
    public double getDuration() {
        return duration;
    }

    /** Changes duration and clips retained presentation ranges. / 재생 시간을 변경하고 보관한 표시 구간을 제한한다.
     * @param value requested duration / 요청 재생 시간 */
    public void setDuration(double value) {
        if (Double.isNaN(value) || value < 0) {
            throw JsException.typeError("MediaSource duration must be nonnegative");
        }
        checkOpenAndIdle();
        if (value < duration) {
            for (SourceBufferObject buffer : buffers.values) { // 새 길이 뒤의 표시 구간을 모든 버퍼에서 지운다.
                buffer.media.remove(value, Double.POSITIVE_INFINITY);
            }
        }
        duration = value;
        notifyAttachment();
    }

    /** Adds a source buffer for a supported byte-stream format. / 지원 바이트 스트림 형식의 소스 버퍼를 추가한다.
     * @param type MIME type and optional codecs / MIME 유형과 선택 코덱
     * @return an empty source buffer / 빈 소스 버퍼 */
    public SourceBufferObject addSourceBuffer(String type) {
        if (type.length() == 0) {
            throw JsException.typeError("SourceBuffer media type is empty");
        }
        if (!api.supports(type)) {
            throw DomException.notSupported("Unsupported media byte stream type");
        }
        requireOpen(false);
        if (buffers.getLength() >= MAX_BUFFERS) {
            throw new DomException("QuotaExceededError", DomException.QUOTA_EXCEEDED_ERR, "Too many SourceBuffers");
        }
        SourceBufferObject buffer = new SourceBufferObject(this, type);
        buffers.values.add(buffer);
        queue(buffers, "addsourcebuffer");
        return buffer;
    }

    /** Detaches and removes one buffer. / 버퍼 하나를 연결 해제하고 삭제한다.
     * @param buffer buffer to remove / 제거할 버퍼 */
    public void removeSourceBuffer(Object buffer) {
        if (!(buffer instanceof SourceBufferObject)) {
            throw JsException.typeError("Expected a SourceBuffer");
        }
        if (!buffers.values.remove(buffer)) {
            throw DomException.notFound("SourceBuffer does not belong to this MediaSource");
        }
        SourceBufferObject sourceBuffer = (SourceBufferObject) buffer;
        sourceBuffer.detach();
        if (active.values.remove(buffer)) {
            queue(active, "removesourcebuffer");
        }
        queue(buffers, "removesourcebuffer");
        notifyAttachment();
    }

    /** Finalizes the source or reports an explicit media error. / 소스를 마무리하거나 명시적 미디어 오류를 알린다.
     * @param reason optional network or decode error / 선택 network 또는 decode 오류 */
    public void endOfStream(String reason) {
        if (reason != null && !"network".equals(reason) && !"decode".equals(reason)) {
            throw JsException.typeError("Invalid end-of-stream error");
        }
        checkOpenAndIdle();
        String error = reason;
        if (error == null) {
            try {
                for (SourceBufferObject buffer : buffers.values) { // 길이 미정인 마지막 미디어 단위도 처리한다.
                    buffer.finish();
                }
            } catch (MediaException e) {
                error = "decode";
            }
        }
        end(error);
    }

    /** Stores an application-provided range for live seeking. / 앱이 제공한 실시간 탐색 범위를 저장한다.
     * @param start start time / 시작 시각
     * @param end end time / 끝 시각 */
    public void setLiveSeekableRange(double start, double end) {
        requireOpen(false);
        if (Double.isNaN(start) || Double.isNaN(end) || Double.isInfinite(start) || Double.isInfinite(end) || start < 0 || start > end) {
            throw JsException.typeError("Invalid live seekable range");
        }
        liveSeekable = MediaRanges.of(start, end);
        notifyAttachment();
    }

    /** Clears the application-provided live seek range. / 앱이 제공한 실시간 탐색 범위를 지운다. */
    public void clearLiveSeekableRange() {
        requireOpen(false);
        liveSeekable = MediaRanges.EMPTY;
        notifyAttachment();
    }

    /** Returns the application's live seek range. / 앱의 실시간 탐색 범위를 반환한다.
     * @return normalized ranges / 정규화 구간 */
    public MediaRanges liveSeekable() {
        return liveSeekable;
    }

    /** Attaches one media element and opens the source. / 미디어 요소 하나를 연결하고 소스를 연다.
     * @param target new media element attachment / 새 미디어 요소 연결
     * @return true if this source was available / 소스를 사용할 수 있었으면 true */
    public boolean attach(Attachment target) {
        if (attachment != null || !api.web.active()) {
            return false;
        }
        attachment = target;
        state = "open";
        queue(this, "sourceopen");
        return true;
    }

    /** Closes and clears the source after the element selects another resource. / 요소가 다른 리소스를 선택한 뒤 소스를 닫고 비운다.
     * @param target attachment being released / 해제할 연결 */
    public void detach(Attachment target) {
        if (attachment != target) {
            return;
        }
        attachment = null;
        state = "closed";
        duration = Double.NaN;
        liveSeekable = MediaRanges.EMPTY;
        for (SourceBufferObject buffer : buffers.values) { // 대기하는 갱신을 취소하고 각 버퍼를 비운다.
            buffer.detach();
        }
        if (!active.values.isEmpty()) {
            active.values.clear();
            queue(active, "removesourcebuffer");
        }
        if (!buffers.values.isEmpty()) {
            buffers.values.clear();
            queue(buffers, "removesourcebuffer");
        }
        queue(this, "sourceclose");
    }

    /** Returns the current source buffers for media playback. / 미디어 재생에 사용할 현재 소스 버퍼를 반환한다.
     * @return independent list in source order / 소스 순서의 독립 목록 */
    public List<SourceBufferObject> playbackBuffers() {
        return new ArrayList<SourceBufferObject>(active.values);
    }

    /** Returns the intersection of active buffered time intervals. / 활성 버퍼 시간 범위들의 교집합을 반환한다.
     * @return element buffered ranges / 요소의 버퍼 범위 */
    public MediaRanges buffered() {
        if (active.values.isEmpty()) {
            return MediaRanges.EMPTY;
        }
        MediaRanges result = active.values.get(0).ranges();
        for (int i = 1; i < active.values.size() && result.size() != 0; i++) { // 동시에 재생할 수 있는 범위만 남긴다.
            MediaRanges other = active.values.get(i).ranges();
            MediaRanges common = MediaRanges.EMPTY;
            for (int left = 0; left < result.size(); left++) { // 현재 교집합의 각 구간을 다음 버퍼와 비교한다.
                for (int right = 0; right < other.size(); right++) { // 두 구간에서 겹치는 부분을 더한다.
                    common = common.add(Math.max(result.start(left), other.start(right)), Math.min(result.end(left), other.end(right)));
                }
            }
            result = common;
        }
        return result;
    }

    /** Opens an ended source again before a permitted append or other mutator. / 허용된 데이터 추가나 변경을 하기 전에 종료 소스를 다시 연다.
     * @param reopen whether an ended source can be reopened / 종료 소스를 다시 열 수 있는지 여부 */
    void requireOpen(boolean reopen) {
        if (reopen && "ended".equals(state)) {
            state = "open";
            queue(this, "sourceopen");
        }
        if (!"open".equals(state)) {
            throw DomException.invalidState("MediaSource is not open");
        }
    }

    /** Activates a buffer with a validated initialization and updates duration. / 초기화를 검증한 버퍼를 활성화하고 길이를 갱신한다.
     * @param buffer updated source buffer / 갱신한 소스 버퍼 */
    void accepted(SourceBufferObject buffer) {
        if (buffer.media.initialization() != null && !active.values.contains(buffer)) {
            int index = buffers.values.indexOf(buffer);
            int at = 0;
            while (at < active.getLength() && buffers.values.indexOf(active.item(at)) < index) { // 전체 버퍼 순서에 맞춰 활성 목록에 넣는다.
                at++;
            }
            active.values.add(at, buffer);
            queue(active, "addsourcebuffer");
            if (Double.isNaN(duration)) {
                duration = Double.POSITIVE_INFINITY;
            }
        }
        double end = rangeEnd(buffer.ranges());
        if (end > duration) {
            duration = end;
        }
        notifyAttachment();
    }

    /** Reports protection before accepted coded ranges become available to the player. / 인코딩 범위를 재생기에 공개하기 전에 보호 정보를 전달한다. */
    void reportProtection(List<Segment> segments) {
        Attachment owner = attachment;
        if (owner == null) {
            return;
        }
        for (Segment segment : segments) { // 갱신이 완료된 보호 세그먼트만 연결 요소에 전달한다.
            if (segment.hasProtection()) {
                owner.protectedSegment(segment);
            }
        }
    }

    /** Transfers a parsing error into end-of-stream state. / 구분 오류를 스트림 종료 상태에 반영한다. */
    void appendError() {
        end("decode");
    }

    /** Delivers a media event in the owning document loop. / 소유 문서 작업에서 미디어 이벤트를 전달한다.
     * @param target event target / 이벤트 대상
     * @param type event name / 이벤트 이름 */
    void queue(final EventTarget target, final String type) {
        api.web.post(new Runnable() {
            /** Delivers the next trusted media event. / 다음 신뢰 미디어 이벤트를 전달한다. */
            public void run() {
                api.page.dispatchTrustedEvent(target, new Event(type, false, false));
            }
        });
    }

    /** Notifies the currently attached element. / 현재 연결한 요소에 변경을 알린다. */
    void notifyAttachment() {
        if (attachment != null) {
            attachment.changed();
        }
    }

    /** Updates the end state and notifies the element. / 종료 상태를 갱신하고 요소에 알린다.
     * @param error error kind or null for normal completion / 오류 종류 또는 정상 완료이면 null */
    private void end(String error) {
        state = "ended";
        if (error == null) {
            double end = 0.0;
            for (SourceBufferObject buffer : active.values) { // 모든 활성 범위의 가장 늦은 시각을 최종 길이로 정한다.
                end = Math.max(end, rangeEnd(buffer.ranges()));
            }
            duration = end;
        }
        queue(this, "sourceended");
        if (attachment != null) {
            if (error == null) {
                attachment.changed();
            } else {
                attachment.failed(error);
            }
        }
    }

    /** Rejects operations that require the open state and idle buffers. / 개방 상태와 유휴 버퍼가 필요한 연산을 검사한다. */
    private void checkOpenAndIdle() {
        requireOpen(false);
        for (SourceBufferObject buffer : buffers.values) { // 갱신 중인 버퍼가 있으면 작업을 거부한다.
            if (buffer.isUpdating()) {
                throw DomException.invalidState("A SourceBuffer is updating");
            }
        }
    }

    /** Returns the right endpoint of a normalized range list. / 정규화 구간 목록의 오른쪽 끝을 반환한다.
     * @param ranges time ranges / 시각 구간
     * @return end in seconds or zero / 초 단위 끝 시각 또는 0 */
    static double rangeEnd(MediaRanges ranges) {
        return ranges.size() == 0 ? 0.0 : ranges.end(ranges.size() - 1);
    }

    /** Live indexed list of media source buffers. / 미디어 소스 버퍼를 인덱스로 읽는 살아 있는 목록. */
    public static final class SourceBufferList extends EventTarget {
        /** Buffers in the order reported to scripts. / 스크립트에 노출하는 버퍼의 순서. */
        final List<SourceBufferObject> values = new ArrayList<SourceBufferObject>();

        /** Returns the number of source buffers. / 소스 버퍼의 수를 반환한다.
         * @return list length / 목록 길이 */
        public int getLength() {
            return values.size();
        }

        /** Returns the current buffer at an index. / 인덱스에 해당하는 현재 버퍼를 반환한다.
         * @param index list index / 목록 인덱스
         * @return matching buffer or null / 해당 버퍼 또는 null */
        SourceBufferObject item(int index) {
            return index >= 0 && index < values.size() ? values.get(index) : null;
        }
    }
}
