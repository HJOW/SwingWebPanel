package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayDeque;
import java.util.concurrent.RejectedExecutionException;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.dom.DomExceptionObjects;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoProvider;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcDataSdpWriter;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Description;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.SdpDescription;

/** Runs peer description changes on a document's operations chain. / 문서의 작업 체인에서 피어 설명을 변경한다. */
final class RtcSignalingTasks {
    /** Receives the remote track after a secure video negotiation. / 보안 영상 협상 뒤 원격 트랙을 받는다. */
    interface VideoReceiver {
        /** Delivers one new incoming video stream on the document thread. / 문서 스레드에서 새 수신 영상 스트림 하나를 전달한다.
         * @param stream stream containing the received video track / 수신 영상 트랙을 담은 스트림 */
        void received(MediaStreamApi.Stream stream);
    }

    /** The work performed at the head of the operations chain. / 작업 체인 선두에서 수행할 작업. */
    private enum Action {
        /** Generates a description from the local peer. / 로컬 피어의 설명을 생성한다. */
        CREATE,
        /** Applies a local description. / 로컬 설명을 적용한다. */
        SET_LOCAL,
        /** Applies a remote description. / 원격 설명을 적용한다. */
        SET_REMOTE
    }

    /** Captured input and the promise returned to the caller. / 확보한 입력과 호출자에게 반환한 프라미스. */
    private static final class Operation {
        /** Stage to perform on the signaling chain. / 시그널링 체인에서 수행할 단계. */
        final Action action;
        /** Type of the description. / 설명 유형. */
        final Type type;
        /** Original SDP text. / 원본 SDP 텍스트. */
        final String sdp;
        /** Promise for the result of the operation. / 작업 결과의 프라미스. */
        final Promises.Deferred deferred;

        /** Captures the operation to run on the page. / 페이지에서 실행할 작업을 확보한다.
         * @param action what the operation does / 작업 내용
         * @param type description type / 설명 유형
         * @param sdp captured content / 확보한 내용
         * @param deferred pending completion / 대기 중인 완료 정보 */
        Operation(Action action, Type type, String sdp, Promises.Deferred deferred) {
            this.action = action;
            this.type = type;
            this.sdp = sdp;
            this.deferred = deferred;
        }
    }

    /** Page owning the peer and its promises. / 피어와 프라미스를 소유하는 페이지. */
    private final PageScripts page;
    /** Target of signaling state changes. / 시그널링 상태 변경 이벤트의 대상. */
    private final EventTarget peer;
    /** Writer for this peer's local transport description. / 피어의 로컬 전송 설명 작성기. */
    private final RtcDataSdpWriter writer;
    /** The actual host transport, if the peer owns one. / 피어가 소유한 실제 호스트 전송. */
    private final RtcHostTransport transport;
    /** Applied session state, confined to the document's tasks. / 문서 작업에서만 변경하는 세션 상태. */
    private final RtcSignalingSession session;
    /** Optional owner interested in the negotiated video stream. / 협상 영상 스트림을 받는 선택 소유자. */
    private VideoReceiver videoReceiver;
    /** Whether future local offers request video reception. / 다음 로컬 제안에서 영상 수신을 요청할지 여부. */
    private boolean offerVideo;
    /** Operations waiting for the previous result, in invocation order. / 이전 결과를 기다리는 작업을 호출 순서로 보관하는 큐. */
    private final ArrayDeque<Operation> operations = new ArrayDeque<Operation>();
    /** Monotonically increasing local description version. / 단조 증가하는 로컬 설명 판번호. */
    private long version;
    /** Contents of the last generated local offer. / 최근 생성한 로컬 제안의 내용. */
    private String lastOffer;
    /** Contents of the last generated local answer. / 최근 생성한 로컬 응답의 내용. */
    private String lastAnswer;
    /** The remote offer for which the last answer was generated. / 최근 응답 생성에 사용한 원격 제안. */
    private Description answeredOffer;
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
     * @param peer signaling event target / 시그널링 이벤트 대상
     * @param writer local description writer / 로컬 설명 작성기 */
    RtcSignalingTasks(PageScripts page, EventTarget peer, RtcDataSdpWriter writer) {
        this(page, peer, writer, null);
    }

    /** Attaches a peer transport to the document and uses it for negotiation. / 피어 전송을 문서에 연결하고 협상에 사용한다.
     * @param page owner document scripts / 문서의 스크립트 실행 환경
     * @param peer signaling event target / 시그널링 이벤트 대상
     * @param transport the new peer's local transport / 새 피어의 로컬 전송 */
    RtcSignalingTasks(PageScripts page, EventTarget peer, RtcHostTransport transport) {
        this(page, peer, transport.getSdpWriter(), transport);
        page.trackRtcTransport(transport);
    }

    /** Creates the common operations chain with its owner, writer and optional transport. / 소유자, 작성기, 선택 전송으로 공통 작업 체인을 만든다.
     * @param page owner document scripts / 문서의 스크립트 실행 환경
     * @param peer signaling event target / 시그널링 이벤트 대상
     * @param writer local description writer / 로컬 설명 작성기
     * @param transport local socket owner or null / 로컬 소켓 소유자 또는 null */
    private RtcSignalingTasks(PageScripts page, EventTarget peer, RtcDataSdpWriter writer, RtcHostTransport transport) {
        this.page = page;
        this.peer = peer;
        this.writer = writer;
        this.transport = transport;
        session = new RtcSignalingSession(transport != null);
    }

    /** Returns the current state visible to the peer. / 피어에 표시되는 현재 상태를 반환한다.
     * @return signaling session state / 시그널링 세션 상태 */
    State getState() {
        return session.getState();
    }

    /** Configures the document-side video track callback. / 문서 쪽 영상 트랙 콜백을 지정한다.
     * @param receiver callback consuming negotiated video / 협상 영상을 소비하는 콜백 */
    void setVideoReceiver(VideoReceiver receiver) {
        videoReceiver = receiver;
    }

    /** Requests a receive-only video section in generated local offers. / 생성할 로컬 제안에 영상 수신 전용 섹션을 요청한다. */
    void requestVideo() {
        if (!canReceiveVideo()) {
            throw new JsException(error("NotSupportedError", "Enable the optional video module to receive VP8"));
        }
        if (!offerVideo) {
            offerVideo = true;
            lastOffer = null;
        }
    }

    /** Returns the current or pending description for one side of the negotiation. / 협상 한쪽의 현재 또는 대기 설명을 반환한다.
     * @param remote whether to return the remote description / 원격 설명을 반환할지 여부
     * @return selected side's latest description / 선택한 쪽의 최근 설명 */
    Description description(boolean remote) {
        return remote ? session.getRemote() : session.getLocal();
    }

    /** Returns the last finalized description for the selected side. / 선택한 쪽에서 마지막으로 확정한 설명을 반환한다.
     * @param remote whether to read the remote side / 원격 쪽을 읽을지 여부
     * @return finalized description or null / 확정 설명 또는 null */
    Description currentDescription(boolean remote) {
        return remote ? session.getCurrentRemote() : session.getCurrentLocal();
    }

    /** Returns the uncommitted description for the selected side. / 선택한 쪽의 아직 확정하지 않은 설명을 반환한다.
     * @param remote whether to read the remote side / 원격 쪽을 읽을지 여부
     * @return pending description or null / 대기 설명 또는 null */
    Description pendingDescription(boolean remote) {
        return remote ? session.getPendingRemote() : session.getPendingLocal();
    }

    /** Returns whether this peer can negotiate an incoming VP8 track. / 이 피어가 VP8 수신 트랙을 협상할 수 있는지 반환한다.
     * @return true with a video callback, live provider and secure route / 영상 콜백, 실시간 공급자 및 보안 경로가 있으면 true */
    private boolean canReceiveVideo() {
        return transport != null && videoReceiver != null && page.getEnvironment().getVideoProvider() instanceof LiveVideoProvider;
    }

    /** Queues an explicit createOffer or createAnswer operation. / 명시적 createOffer 또는 createAnswer 작업을 대기열에 추가한다.
     * @param type offer or answer / 제안 또는 응답
     * @return promise for the new description dictionary / 새 설명 사전의 프라미스 */
    JsObject createDescription(Type type) {
        return enqueue(Action.CREATE, type, "");
    }

    /** Enqueues a previously captured description from a page task. / 페이지 작업에서 미리 확보한 설명을 대기열에 추가한다.
     * @param remote whether the operation came from setRemoteDescription / setRemoteDescription 작업인지 여부
     * @param type validated description type, or null for inferred local type / 검증한 설명 유형. 로컬 유형을 추론할 때는 null
     * @param sdp captured SDP text or empty string for local generation / 확보한 SDP 텍스트. 로컬 생성은 빈 문자열
     * @return promise for the description operation / 설명 작업의 프라미스 */
    JsObject setDescription(boolean remote, Type type, String sdp) {
        return enqueue(remote ? Action.SET_REMOTE : Action.SET_LOCAL, type, sdp);
    }

    /** Appends a single operation and wakes the document queue when necessary. / 작업 하나를 추가하고 필요하면 문서 큐를 깨운다.
     * @param action operation kind / 작업 종류
     * @param type description type / 설명 유형
     * @param sdp captured text / 확보한 텍스트
     * @return promise for the operation / 작업 프라미스 */
    private JsObject enqueue(Action action, Type type, String sdp) {
        if (getState() == State.CLOSED) { // 닫힌 피어로 새 작업을 받지 않는다.
            return Promises.rejected(page.getRealm(), error("InvalidStateError", "The peer is closed"));
        }
        Promises.Deferred deferred = Promises.create(page.getRealm());
        operations.add(new Operation(action, type, sdp, deferred));
        if (operations.size() == 1) {
            schedule();
        }
        return deferred.promise;
    }

    /** Closes the chain without events or late settlements. Call from the document task. / 이벤트나 늦은 프라미스 확정 없이 체인을 닫는다. 문서 작업에서 사용한다. */
    void close() {
        session.close();
        clearGenerated();
        operations.clear();
        if (transport != null) {
            page.releaseRtcTransport(transport);
        }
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
        boolean rollback = operation.action == Action.SET_REMOTE && operation.type == Type.OFFER && session.requiresRemoteOfferRollback();
        JsValue failure = null;
        JsValue result = Js.UNDEFINED;
        try {
            if (rollback) { // 원격 제안의 암시적 롤백은 별도 문서 단계로 관측되어야 한다.
                session.setLocal(Type.ROLLBACK, "");
            } else if (operation.action == Action.SET_REMOTE) {
                session.setRemote(operation.type, operation.sdp);
                if (operation.type == Type.ANSWER) {
                    finishNegotiation();
                }
            } else if (operation.action == Action.CREATE) {
                JsObject description = page.getRealm().newObject();
                description.createDataProperty("type", Js.str(operation.type.getValue()));
                description.createDataProperty("sdp", Js.str(generate(operation.type)));
                result = description;
            } else {
                applyLocal(operation.type, operation.sdp);
            }
        } catch (JsException e) {
            failure = e.getValue(page.getRealm());
        } catch (IllegalStateException e) {
            failure = error("InvalidStateError", e.getMessage());
        } catch (SdpDescription.SyntaxException e) {
            failure = RtcErrorApi.syntaxError(page.getRealm(), e.getMessage(), e.getLineNumber());
        } catch (IllegalArgumentException e) {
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
            operation.deferred.resolve(result);
        } else {
            operation.deferred.reject(failure);
        }
        operations.remove();
        if (!operations.isEmpty()) {
            schedule();
        }
    }

    /** Generates a local offer or answer using the state at the head of the chain. / 체인 선두 시점의 상태로 로컬 제안 또는 응답을 생성한다.
     * @param type offer or answer, including the SDP for provisional answers / 제안 또는 응답. 잠정 응답의 SDP도 포함
     * @return local SDP text / 로컬 SDP 텍스트 */
    private String generate(Type type) {
        if (type == Type.OFFER) {
            lastOffer = offerVideo && canReceiveVideo() ? transport.createVideoOffer(++version, false, true, true)
                    : writer.createOffer(++version);
            return lastOffer;
        }
        Description remoteOffer = session.getPendingRemote();
        if (remoteOffer == null || remoteOffer.getType() != Type.OFFER) { // 응답을 생성하려면 상대 제안이 대기 중이어야 한다.
            throw new IllegalStateException("There is no pending remote offer");
        }
        lastAnswer = canReceiveVideo() && RtcHostTransport.offersVideo(remoteOffer.getSdp())
                ? transport.createVideoAnswer(++version, remoteOffer.getSdp(), false, false, true)
                : writer.createAnswer(++version, remoteOffer.getSdp(), false);
        answeredOffer = remoteOffer;
        return lastAnswer;
    }

    /** Applies SDP generated by this peer or generates an omitted local description. / 이 피어가 생성한 SDP를 적용하거나 생략된 로컬 설명을 생성한다.
     * @param requested explicit type or null to infer it / 명시 유형. 추론할 때는 null
     * @param text supplied or absent SDP text / 입력하거나 생략한 SDP 텍스트 */
    private void applyLocal(Type requested, String text) {
        State state = getState();
        Type type = requested;
        if (type == null) { // 유형 생략의 기본값은 호출 시점이 아닌 작업을 적용할 때 정한다.
            type = state == State.STABLE || state == State.HAVE_LOCAL_OFFER || state == State.HAVE_REMOTE_PRANSWER ? Type.OFFER : Type.ANSWER;
        }
        if (type == Type.ROLLBACK) {
            session.setLocal(type, "");
            return;
        }
        String generated = type == Type.OFFER ? lastOffer : lastAnswer;
        if (text.length() != 0 && !text.equals(generated)) { // 외부 편집본과 다른 피어가 생성한 SDP를 적용하지 않는다.
            throw new JsException(error("InvalidModificationError", "The local SDP differs from the last generated description"));
        }
        if (text.length() == 0 && (generated == null || (type != Type.OFFER && answeredOffer != session.getPendingRemote()))) {
            generated = generate(type);
        }
        session.setLocal(type, generated);
        if (type == Type.ANSWER) {
            finishNegotiation();
        }
    }

    /** Starts a peer's owned transport only after the negotiated descriptions are final. / 협상 설명이 확정된 뒤에만 피어의 전송을 시작한다. */
    private void finishNegotiation() {
        clearGenerated();
        if (transport != null && transport.connect(session.getCurrentLocal(), session.getCurrentRemote()) && videoReceiver != null) {
            MediaStreamApi.Stream stream = page.receiveRtcVideo(transport);
            if (stream != null) {
                videoReceiver.received(stream);
            }
        }
    }

    /** Forgets generated descriptions after negotiation completes or the peer closes. / 협상 완료 또는 피어 닫힘 뒤 생성한 설명을 비운다. */
    private void clearGenerated() {
        lastOffer = null;
        lastAnswer = null;
        answeredOffer = null;
    }

    /** Creates an error belonging to the peer's document realm. / 피어가 속한 문서 렐름의 오류를 만든다.
     * @param name DOMException name / DOMException 이름
     * @param message failure explanation / 실패 원인
     * @return the exception value / 예외 값 */
    private JsObject error(String name, String message) {
        return DomExceptionObjects.create(page.getRealm(), name, message);
    }
}
