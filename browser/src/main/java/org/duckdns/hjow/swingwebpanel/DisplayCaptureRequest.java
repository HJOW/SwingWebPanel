package org.duckdns.hjow.swingwebpanel;

import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Video;

/** Single-use selection request for a document's display capture. / 문서 화면 캡처의 일회성 선택 요청. */
public final class DisplayCaptureRequest {
    /** Receives either an authorized input or a rejected selection. / 허가한 입력 또는 거절된 선택을 받는다. */
    public interface Listener {
        /** Transfers the selected input, or reports denial/unavailability. / 선택한 입력을 넘기거나 거절·사용 불가를 알린다. */
        void completed(Video input, String error);
    }

    /** Requesting document's effective origin. / 요청 문서의 유효 오리진. */
    private final String origin;
    /** Requested upper width or zero when unrestricted. / 요청한 너비 상한. 제한이 없으면 0. */
    private final int width;
    /** Requested upper height or zero when unrestricted. / 요청한 높이 상한. 제한이 없으면 0. */
    private final int height;
    /** Requested frame delivery rate. / 요청한 프레임 전달 빈도. */
    private final int frameRate;
    /** The document-side completion handler. / 문서 측 완료 처리기. */
    private final Listener listener;
    /** Whether the request has been completed or cancelled. / 요청이 완료되었거나 취소되었는지. */
    private boolean closed;
    /** Whether the owner cancelled before a decision. / 결정 전에 소유자가 요청을 취소했는지. */
    private boolean cancelled;
    /** Optional host action to dismiss a pending chooser. / 대기 중인 선택 창을 닫는 선택적 호스트 동작. */
    private Runnable dismissal;
    /** Input already passed to the document, if approval won the race. / 승인 처리가 먼저 끝나서 문서에 이미 전달한 입력. */
    private Video accepted;

    /** Creates a selection request with output preferences and an asynchronous listener. / 출력 선호값과 비동기 리스너로 선택 요청을 만든다. */
    public DisplayCaptureRequest(String origin, int width, int height, int frameRate, Listener listener) {
        this.origin = origin;
        this.width = width;
        this.height = height;
        this.frameRate = frameRate;
        this.listener = listener;
    }

    /** Returns the origin to show in the picker. / 선택 창에 표시할 오리진을 반환한다. */
    public String getOrigin() { return origin; }

    /** Returns the output width limit or zero. / 출력 너비의 상한 또는 0을 반환한다. */
    public int getWidthLimit() { return width; }

    /** Returns the output height limit or zero. / 출력 높이의 상한 또는 0을 반환한다. */
    public int getHeightLimit() { return height; }

    /** Returns the requested frame rate. / 요청한 프레임 빈도를 반환한다. */
    public int getFrameRate() { return frameRate; }

    /** Returns whether the host can still offer a source. / 호스트가 아직 출처를 제공할 수 있는지 확인한다. */
    public synchronized boolean isPending() { return !closed; }

    /** Transfers an authorized video input. Optional repeated or late calls close the extra input. / 허가한 영상 입력을 넘긴다. 반복 또는 늦게 받은 입력은 닫는다. */
    public void approve(Video input) {
        if (input == null) {
            unavailable();
        } else {
            finish(input, null);
        }
    }

    /** Rejects the selection as a permission denial. / 권한 거절로 선택을 끝낸다. */
    public void reject() { finish(null, "NotAllowedError"); }

    /** Reports that a capturable display is unavailable. / 캡처할 수 있는 화면이 없음을 보고한다. */
    public void unavailable() { finish(null, "NotFoundError"); }

    /** Reports a display that could not be opened. / 화면을 열 수 없음을 보고한다. */
    public void unreadable() { finish(null, "NotReadableError"); }

    /** Sets a lightweight dismissal hook that is also invoked after a racing cancellation. / 취소가 먼저 발생해도 호출되는 가벼운 닫기 훅을 등록한다. */
    public void onCancel(Runnable hook) {
        boolean callNow;
        synchronized (this) {
            callNow = cancelled;
            if (!closed) {
                dismissal = hook;
            }
        }
        if (callNow && hook != null) {
            hook.run();
        }
    }

    /** Cancels a pending chooser after navigation or script shutdown. / 탐색 또는 스크립트 종료 뒤 선택 창을 취소한다. */
    public void cancel() {
        Runnable hook;
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            cancelled = true;
            hook = dismissal;
            dismissal = null;
        }
        if (hook != null) {
            hook.run();
        }
    }

    /** Resolves the host action once, without holding the request lock during callbacks. / 콜백 동안 요청 잠금을 유지하지 않고 호스트 동작을 한 번 완료한다. */
    private void finish(Video input, String error) {
        boolean deliver;
        boolean discard;
        synchronized (this) {
            deliver = !closed;
            discard = !deliver && input != null && input != accepted;
            if (deliver) {
                accepted = input;
            }
            closed = true;
            dismissal = null;
        }
        if (deliver) {
            listener.completed(input, error);
        } else if (discard) {
            input.close();
        }
    }
}
