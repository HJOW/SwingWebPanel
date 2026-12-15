package org.duckdns.hjow.swingwebpanel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A one-time request to share or save an account, carrying only consent UI information. /
 * 동의 화면에 필요한 정보만 전달하는 일회성 계정 공유·저장 요청. */
public final class CredentialRequest {
    /** Completion callback that receives the selected index or decline. / 선택 번호 또는 거절을 받는 완료 콜백. */
    public interface Listener {
        /** Reports the user's decision. / 사용자가 내린 결정을 알린다.
         * @param index zero-based account index, or minus one for decline / 0부터 세는 계정 번호. 거절이면 -1 */
        void completed(int index);
    }

    /** Origin to display in the consent interface. / 동의 화면에 표시할 오리진. */
    private final String origin;
    /** Whether the prompt confirms an update rather than choosing an account. / 계정 선택 대신 저장 변경을 확인하는지 여부. */
    private final boolean storing;
    /** Account labels with no password information. / 암호 정보를 포함하지 않은 계정 레이블. */
    private final List<String> choices;
    /** Document callback for the consent result. / 동의 결과의 문서 콜백. */
    private final Listener listener;
    /** Whether a decision or cancellation already took effect. / 결정 또는 취소가 이미 적용됐는지 여부. */
    private boolean closed;
    /** Whether the origin document cancelled before completion. / 발급 문서가 완료 전에 취소했는지 여부. */
    private boolean cancelled;
    /** Optional action for dismissing the host's dialog. / 호스트 대화 상자를 닫는 선택 동작. */
    private Runnable dismissal;

    /** Creates a request with immutable display labels. / 변경할 수 없는 표시용 레이블로 요청을 만든다. */
    public CredentialRequest(String origin, boolean storing, List<String> choices, Listener listener) {
        this.origin = origin;
        this.storing = storing;
        this.choices = Collections.unmodifiableList(new ArrayList<String>(choices));
        this.listener = listener;
    }

    /** Returns the site to which consent will apply. / 이 동의가 적용되는 사이트를 반환한다. */
    public String getOrigin() { return origin; }

    /** Reports whether the site is requesting permission to save an account. / 사이트가 계정 저장 동의를 요청하는지 알려준다. */
    public boolean isStoring() { return storing; }

    /** Returns the available account labels in selection order. / 선택 순서에 따라 사용할 수 있는 계정 레이블을 반환한다. */
    public List<String> getChoices() { return choices; }

    /** Returns whether the consent request is still active. / 동의 요청이 아직 활성 상태인지 확인한다. */
    public synchronized boolean isPending() { return !closed; }

    /** Approves the account at the specified index. / 해당 번호의 계정을 승인한다. */
    public void approve(int index) {
        if (index < 0 || index >= choices.size()) {
            throw new IllegalArgumentException("Invalid credential choice");
        }
        complete(index);
    }

    /** Declines this account action. / 이 계정 동작을 거절한다. */
    public void reject() { complete(-1); }

    /** Registers a dismissal callback, also handling a preceding navigation cancellation. / 대화 상자 닫기 콜백을 등록하고 앞서 발생한 탐색 취소도 처리한다. */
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

    /** Dismisses the pending request without delivering an account. / 계정을 전달하지 않고 대기 요청을 닫는다. */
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

    /** Settles the consent request once and outside its lock. / 요청 잠금 밖에서 동의 요청을 한 번 확정한다. */
    private void complete(int index) {
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            dismissal = null;
        }
        listener.completed(index);
    }
}
