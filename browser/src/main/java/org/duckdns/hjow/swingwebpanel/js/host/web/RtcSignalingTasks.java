package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayDeque;
import java.util.concurrent.RejectedExecutionException;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.dom.DomExceptionObjects;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.SdpDescription;

/** Runs peer description changes on a document's operations chain. / 문서의 작업 체인에서 피어 설명을 변경한다. */
final class RtcSignalingTasks {
    /** Captured input and the promise returned to the caller. / 확보한 입력과 호출자에게 반환한 프라미스. */
    private static final class Operation {
        /** Whether this is a remote description. / 원격 설명인지 여부. */
        final boolean remote;
        /** Type of the description. / 설명 유형. */
        final Type type;
        /** Original SDP text. / 원본 SDP 텍스트. */
        final String sdp;
        /** Promise resolved with undefined when the operation completes. / 작업이 끝날 때 undefined로 이행할 프라미스. */
        final Promises.Deferred deferred;

        /** Captures the operation to run on the page. / 페이지에서 실행할 작업을 확보한다.
         * @param remote whether this sets the remote description / 원격 설명 설정인지 여부
         * @param type description type / 설명 유형
         * @param sdp captured content / 확보한 내용
         * @param deferred pending completion / 대기 중인 완료 정보 */
        Operation(boolean remote, Type type, String sdp, Promises.Deferred deferred) {
            this.remote = remote;
            this.type = type;
            this.sdp = sdp;
            this.deferred = deferred;
        }
    }

    /** Page owning the peer and its promises. / 피어와 프라미스를 소유하는 페이지. */
    private final PageScripts page;
    /** Target of signaling state changes. / 시그널링 상태 변경 이벤트의 대상. */
    private final EventTarget peer;
    /** Applied session state, confined to the document's tasks. / 문서 작업에서만 변경하는 세션 상태. */
    private final RtcSignalingSession session = new RtcSignalingSession();
    /** Operations waiting for the previous result, in invocation order. / 이전 결과를 기다리는 작업을 호출 순서로 보관하는 큐. */
    private final ArrayDeque<Operation> operations = new ArrayDeque<Operation>();
    /** Scheduled delivery for the head of the chain. / 체인 선두의 예약된 전달 작업. */
    private Scheduler.Handle pending;
    /** Commits one stage in a normal page task with a microtask checkpoint. / 마이크로태스크 검사점이 있는 페이지 작업에서 한 단계를 확정한다. */
    private final Runnable advance = new Runnable() {
        /** Runs the scheduled stage under the page lock. / 페이지 잠금에서 예약 단계를 실행한다. */
        public void run() {
            page.runTask(new Runnable() {
                /** Clears the scheduled handle and commits the stage. / 예약 핸들을 비우고 단계를 확정한다. */
                public void run() {
                    pending = null;
                    applyNext();
                }
            });
        }
    };

    /** Attaches a signaling chain to a document peer. / 시그널링 체인을 문서의 피어에 연결한다.
     * @param page owner document scripts / 문서의 스크립트 실행 환경
     * @param peer signaling event target / 시그널링 이벤트 대상 */
    RtcSignalingTasks(PageScripts page, EventTarget peer) {
        this.page = page;
        this.peer = peer;
    }

    /** Returns the current state visible to the peer. / 피어에 표시되는 현재 상태를 반환한다.
     * @return signaling session state / 시그널링 세션 상태 */
    State getState() {
        return session.getState();
    }

    /** Enqueues a previously captured description from a page task. / 페이지 작업에서 미리 확보한 설명을 대기열에 추가한다.
     * @param remote whether the operation came from setRemoteDescription / setRemoteDescription 작업인지 여부
     * @param type validated description type / 검증한 설명 유형
     * @param sdp captured SDP text / 확보한 SDP 텍스트
     * @return promise for the description operation / 설명 작업의 프라미스 */
    JsObject setDescription(boolean remote, Type type, String sdp) {
        if (getState() == State.CLOSED) { // 닫힌 피어로 새 작업을 받지 않는다.
            return Promises.rejected(page.getRealm(), error("InvalidStateError", "The peer is closed"));
        }
        Promises.Deferred deferred = Promises.create(page.getRealm());
        operations.add(new Operation(remote, type, sdp, deferred));
        if (operations.size() == 1) {
            schedule();
        }
        return deferred.promise;
    }

    /** Closes the chain without events or late settlements. Call from the document task. / 이벤트나 늦은 프라미스 확정 없이 체인을 닫는다. 문서 작업에서 사용한다. */
    void close() {
        session.close();
        operations.clear();
        if (pending != null) {
            pending.cancel();
            pending = null;
        }
    }

    /** Posts the next stage once, discarding obsolete tasks and rejecting an unavailable queue. / 다음 단계를 한 번 올리고 낡은 작업을 비운다. 큐를 사용할 수 없으면 거부한다. */
    private void schedule() {
        if (page.isDisposed()) {
            operations.clear();
            return;
        }
        Scheduler scheduler = page.getEnvironment().getScheduler();
        if (scheduler != null) {
            try {
                pending = scheduler.post(advance, 0);
                return;
            } catch (RejectedExecutionException e) {
                // 문서 큐가 닫혔거나 작업 한도에 도달했다.
            }
        }
        while (!operations.isEmpty()) { // 전달하지 못한 작업의 프라미스를 순서대로 거부한다.
            operations.remove().deferred.reject(error("OperationError", "The document tasks could not be scheduled"));
        }
    }

    /** Applies one stage and reports its state before settling the chain. / 한 단계를 적용하고 체인을 확정하기 전에 상태를 알린다. */
    private void applyNext() {
        if (!page.getEnvironment().isScriptingEnabled()) {
            operations.clear();
            return;
        }
        Operation operation = operations.peek();
        if (operation == null) {
            return;
        }
        State previous = getState();
        boolean rollback = operation.remote && operation.type == Type.OFFER && session.requiresRemoteOfferRollback();
        JsObject failure = null;
        try {
            if (rollback) { // 원격 제안의 암시적 롤백은 별도 문서 단계로 관측되어야 한다.
                session.setLocal(Type.ROLLBACK, "");
            } else if (operation.remote) {
                session.setRemote(operation.type, operation.sdp);
            } else {
                session.setLocal(operation.type, operation.sdp);
            }
        } catch (IllegalStateException e) {
            failure = error("InvalidStateError", e.getMessage());
        } catch (SdpDescription.SyntaxException e) {
            failure = error("OperationError", e.getMessage());
            failure.defineData("errorDetail", Js.str("sdp-syntax-error"), false, true, false);
            failure.defineData("sdpLineNumber", Js.num(e.getLineNumber()), false, true, false);
        } catch (RtcSignalingSession.NegotiationException e) {
            failure = error("OperationError", e.getMessage());
        }
        if (previous != getState()) {
            peer.dispatchTrustedEvent(new Event("signalingstatechange", false, false));
        }
        if (getState() == State.CLOSED || page.isDisposed()) { // 이벤트에서 닫았으면 이후의 확정과 전달은 중단한다.
            operations.clear();
            return;
        }
        if (rollback && failure == null) {
            schedule();
            return;
        }
        if (failure == null) {
            operation.deferred.resolve(Js.UNDEFINED);
        } else {
            operation.deferred.reject(failure);
        }
        operations.remove();
        if (!operations.isEmpty()) {
            schedule();
        }
    }

    /** Creates an error belonging to the peer's document realm. / 피어가 속한 문서 렐름의 오류를 만든다.
     * @param name DOMException name / DOMException 이름
     * @param message failure explanation / 실패 원인
     * @return the exception value / 예외 값 */
    private JsObject error(String name, String message) {
        return DomExceptionObjects.create(page.getRealm(), name, message);
    }
}
