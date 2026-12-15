package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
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
import org.duckdns.hjow.swingwebpanel.net.rtc.IceHostConnection;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcDataSdpWriter;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcMsid;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Description;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.SdpDescription;

/** Runs peer description changes on a document's operations chain. / 문서의 작업 체인에서 피어 설명을 변경한다. */
final class RtcSignalingTasks {
    /** Delay before checking a background candidate collection again. / 백그라운드 후보 수집을 다시 확인하기까지의 지연. */
    private static final int GATHERING_POLL_MS = 25;
    /** Receives the remote track after a secure media negotiation. / 보안 미디어 협상 뒤 원격 트랙을 받는다. */
    interface MediaReceiver {
        /** Selects the already exposed track for this kind, if any. / 해당 종류에 이미 노출한 트랙이 있으면 선택한다. */
        MediaStreamApi.Track track(boolean audio);
        /** Delivers one new incoming media stream on the document thread. / 문서 스레드에서 새 수신 미디어 스트림 하나를 전달한다.
         * @param stream stream containing the received track / 수신 트랙을 담은 스트림 */
        void received(MediaStreamApi.Stream stream);
    }

    /** Receives applied local descriptions for candidate delivery. / 후보 전달에 필요한 적용 로컬 설명을 받는다. */
    interface LocalDescriptionReceiver {
        /** Queues candidate delivery with the generation used to write SDP. / SDP를 작성한 세대의 후보 전달을 예약한다.
         * @param description applied local description / 적용한 로컬 설명
         * @param generation generator for the description / 설명을 생성한 세대 */
        void applied(Description description, RtcHostTransport generation);
    }

    /** The work performed at the head of the operations chain. / 작업 체인 선두에서 수행할 작업. */
    private enum Action {
        /** Generates a description from the local peer. / 로컬 피어의 설명을 생성한다. */
        CREATE,
        /** Applies a local description. / 로컬 설명을 적용한다. */
        SET_LOCAL,
        /** Applies a remote description. / 원격 설명을 적용한다. */
        SET_REMOTE,
        /** Adds a candidate to the effective remote description. / 적용 원격 설명에 후보를 추가한다. */
        ADD_CANDIDATE
    }

    /** Captured identity and text from a candidate dictionary. / 후보 사전에서 확보한 식별자와 텍스트. */
    static final class CandidateInput {
        /** Candidate attribute or empty completion. / 후보 속성 또는 빈 완료. */
        final String text;
        /** Optional media identifier. / 선택 미디어 식별자. */
        final String mid;
        /** Optional media line index. / 선택 미디어 줄 색인. */
        final Integer index;
        /** Optional remote ICE username fragment. / 선택 원격 ICE 사용자 이름 조각. */
        final String username;

        /** Keeps a candidate independent from later script mutations. / 이후 스크립트 변경과 독립적으로 후보를 보관한다.
         * @param text candidate attribute or empty completion / 후보 속성 또는 빈 완료
         * @param mid optional media identifier / 선택 미디어 식별자
         * @param index optional media line index / 선택 미디어 줄 색인
         * @param username optional ICE fragment / 선택 ICE 조각 */
        CandidateInput(String text, String mid, Integer index, String username) {
            this.text = text;
            this.mid = mid;
            this.index = index;
            this.username = username;
        }
    }

    /** Captured input and the promise returned to the caller. / 확보한 입력과 호출자에게 반환한 프라미스. */
    private static final class Operation {
        /** Stage to perform on the signaling chain. / 시그널링 체인에서 수행할 단계. */
        final Action action;
        /** Type of the description. / 설명 유형. */
        final Type type;
        /** Original SDP text. / 원본 SDP 텍스트. */
        final String sdp;
        /** Whether this offer requests an ICE restart. / 이 제안이 ICE 재시작을 요청하는지 여부. */
        final boolean restartIce;
        /** Candidate input for remote updates. / 원격 갱신에 사용할 후보 입력. */
        final CandidateInput candidate;
        /** Promise for the result of the operation. / 작업 결과의 프라미스. */
        final Promises.Deferred deferred;

        /** Captures the operation to run on the page. / 페이지에서 실행할 작업을 확보한다.
         * @param action what the operation does / 작업 내용
         * @param type description type / 설명 유형
         * @param sdp captured content / 확보한 내용
         * @param restartIce whether the offer requests an ICE restart / 제안이 ICE 재시작을 요청하는지 여부
         * @param candidate input for an add candidate operation / 후보 추가 작업의 입력
         * @param deferred pending completion / 대기 중인 완료 정보 */
        Operation(Action action, Type type, String sdp, boolean restartIce, CandidateInput candidate, Promises.Deferred deferred) {
            this.action = action;
            this.type = type;
            this.sdp = sdp;
            this.restartIce = restartIce;
            this.candidate = candidate;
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
    private RtcHostTransport transport;
    /** Tentative fresh generation created for an unconfirmed restart. / 확정 전 재시작에 사용하는 임시 새 세대. */
    private RtcHostTransport proposal;
    /** Prior authenticated route retained until the fresh generation connects. / 새 세대가 연결될 때까지 유지하는 이전 인증 경로. */
    private RtcHostTransport retiring;
    /** Transport that generated the last local offer. / 최근 로컬 제안을 생성한 전송. */
    private RtcHostTransport offerGeneration;
    /** Transport used by the applied pending local offer. / 적용한 대기 로컬 제안이 사용하는 전송. */
    private RtcHostTransport pendingOfferGeneration;
    /** Transport that generated the latest answer. / 최근 응답을 생성한 전송. */
    private RtcHostTransport answerGeneration;
    /** Restart request surviving rollback until a fresh local description is accepted. / 새 로컬 설명이 수락되기까지 롤백을 넘어 유지하는 재시작 요청. */
    private boolean restartRequested;
    /** Whether the newly committed generation still needs to deliver its media track. / 새로 확정한 세대가 아직 미디어 트랙을 전달해야 하는지 여부. */
    private boolean waitingForReplacement;
    /** Applied session state, confined to the document's tasks. / 문서 작업에서만 변경하는 세션 상태. */
    private final RtcSignalingSession session;
    /** Optional owner interested in the negotiated stream. / 협상 스트림을 받는 선택 소유자. */
    private MediaReceiver mediaReceiver;
    /** Optional receiver of applied local descriptions. / 적용한 로컬 설명의 선택 수신자. */
    private LocalDescriptionReceiver localReceiver;
    /** Whether future local offers request video reception. / 다음 로컬 제안에서 영상 수신을 요청할지 여부. */
    private boolean offerVideo;
    /** Local video sender identity if attached. / 연결한 경우의 로컬 비디오 송신 식별자. */
    private RtcMsid videoSender;
    /** Local audio sender identity if attached. / 연결한 경우의 로컬 오디오 송신 식별자. */
    private RtcMsid audioSender;
    /** Whether future offers explicitly ask for incoming audio. / 다음 제안에서 오디오 수신을 명시적으로 요청할지 여부. */
    private boolean offerAudio;
    /** Explicit audio transceiver direction when attached. / 연결한 오디오 트랜시버의 명시적 방향. */
    private String audioDirection;
    /** Explicit video transceiver direction when attached. / 연결한 비디오 트랜시버의 명시적 방향. */
    private String videoDirection;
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

    /** Returns the Trickle capability of the applied remote description. / 적용 원격 설명의 Trickle 지원 여부를 반환한다.
     * @return support flag, or null before signaling / 지원 여부. 시그널링 전에는 null */
    Boolean canTrickleRemoteCandidates() {
        return session.canTrickleRemoteCandidates();
    }

    /** Sets the observer of applied descriptions. / 적용한 설명의 관찰자를 지정한다.
     * @param receiver local candidate delivery observer / 로컬 후보 전달 관찰자 */
    void setLocalReceiver(LocalDescriptionReceiver receiver) {
        localReceiver = receiver;
    }

    /** Returns the transport associated with the latest finalized descriptions. / 최근 확정 설명과 연결된 전송을 반환한다.
     * @return current or connecting transport / 현재 연결되었거나 연결 중인 전송 */
    RtcHostTransport getTransport() {
        return transport;
    }

    /** Returns the state of the most recent local candidate generation. / 가장 최근 로컬 후보 세대의 수집 상태를 반환한다.
     * @return ICE gathering state or null when host gathering is handled by applying SDP / ICE 수집 상태. SDP를 적용할 때 호스트 수집을 처리하면 null */
    String candidateGatheringState() {
        RtcHostTransport gathering = proposal == null ? transport : proposal;
        return gathering == null ? null : gathering.getCandidateGatheringState();
    }

    /** Returns the usable document route while a replacement connects. / 대체 세대가 연결되는 동안 문서가 이용할 수 있는 경로를 반환한다.
     * @return existing or newly authenticated route / 기존 경로 또는 새로 인증한 경로 */
    RtcHostTransport applicationTransport() {
        return retiring == null ? transport : retiring;
    }

    /** Remembers a WebRTC restart request until a fresh generation is committed. / 새 세대가 확정될 때까지 WebRTC 재시작 요청을 보관한다. */
    void requestIceRestart() {
        restartRequested = true;
        lastOffer = null;
    }

    /** Reports whether a persistent new offer is needed. / 계속 유지할 새 제안이 필요한지 알려 준다.
     * @return true while restartIce is pending / restartIce가 대기 중이면 true */
    boolean wantsIceRestart() {
        return restartRequested;
    }

    /** Publishes a fresh negotiated route after authentication and retires the old route. / 인증 후 새 협상 경로를 게시하고 이전 경로를 해제한다. */
    void refreshTransport() {
        if (!waitingForReplacement || transport == null) {
            return;
        }
        if (connected(transport)) {
            waitingForReplacement = false;
            releaseRetiring();
            publishMedia();
        } else if (transport.getIceState() == IceHostConnection.State.FAILED || transport.getIceState() == IceHostConnection.State.CLOSED
                || "failed".equals(transport.getDtlsState()) || "closed".equals(transport.getDtlsState())) {
            waitingForReplacement = false;
            releaseRetiring();
        }
    }

    /** Configures the document-side media track callback. / 문서 쪽 미디어 트랙 콜백을 지정한다.
     * @param receiver callback consuming negotiated media / 협상 미디어를 소비하는 콜백 */
    void setMediaReceiver(MediaReceiver receiver) {
        mediaReceiver = receiver;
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

    /** Includes the direction and identity of an attached source. / 연결한 출처의 송신 방향과 식별자를 포함한다.
     * @param audio whether the attached source is audio / 연결 출처가 오디오인지 여부
     * @param association identifiers of the sending track and its streams / 송신 트랙과 연결 스트림의 식별 정보 */
    void setSender(boolean audio, RtcMsid association) {
        if (audio) {
            audioSender = association;
        } else {
            videoSender = association;
        }
        lastOffer = null;
        lastAnswer = null;
    }

    /** Applies an explicit transceiver direction to the next local description. / 다음 로컬 설명에 트랜시버의 명시적 방향을 적용한다. */
    void setTransceiverDirection(boolean audio, String direction) {
        if (audio) {
            audioDirection = direction;
        } else {
            videoDirection = direction;
        }
        lastOffer = null;
        lastAnswer = null;
    }

    /** Includes an incoming audio direction in subsequent offers. / 이후 제안에 오디오 수신 방향을 포함한다. */
    void requestAudio() {
        if (!offerAudio) {
            offerAudio = true;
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
        return transport != null && mediaReceiver != null && page.getEnvironment().getVideoProvider() instanceof LiveVideoProvider;
    }

    /** Queues an explicit createOffer or createAnswer operation. / 명시적 createOffer 또는 createAnswer 작업을 대기열에 추가한다.
     * @param type offer or answer / 제안 또는 응답
     * @return promise for the new description dictionary / 새 설명 사전의 프라미스 */
    JsObject createDescription(Type type) {
        return createDescription(type, false);
    }

    /** Queues generation with an optional per-offer ICE restart. / 제안별 ICE 재시작 옵션과 함께 설명 생성을 예약한다.
     * @param type offer or answer / 제안 또는 응답
     * @param restartIce whether this offer requests fresh credentials / 제안에서 새 인증 정보를 요청하는지 여부
     * @return promise for the new description / 새 설명의 프라미스 */
    JsObject createDescription(Type type, boolean restartIce) {
        return enqueue(Action.CREATE, type, "", restartIce, null);
    }

    /** Enqueues a previously captured description from a page task. / 페이지 작업에서 미리 확보한 설명을 대기열에 추가한다.
     * @param remote whether the operation came from setRemoteDescription / setRemoteDescription 작업인지 여부
     * @param type validated description type, or null for inferred local type / 검증한 설명 유형. 로컬 유형을 추론할 때는 null
     * @param sdp captured SDP text or empty string for local generation / 확보한 SDP 텍스트. 로컬 생성은 빈 문자열
     * @return promise for the description operation / 설명 작업의 프라미스 */
    JsObject setDescription(boolean remote, Type type, String sdp) {
        return enqueue(remote ? Action.SET_REMOTE : Action.SET_LOCAL, type, sdp, false, null);
    }

    /** Enqueues a candidate behind prior description changes. / 앞선 설명 변경 뒤에 후보를 예약한다.
     * @param candidate captured candidate dictionary / 확보한 후보 사전
     * @return completion promise / 완료 프라미스 */
    JsObject addCandidate(CandidateInput candidate) {
        return enqueue(Action.ADD_CANDIDATE, null, null, false, candidate);
    }

    /** Appends a single operation and wakes the document queue when necessary. / 작업 하나를 추가하고 필요하면 문서 큐를 깨운다.
     * @param action operation kind / 작업 종류
     * @param type description type / 설명 유형
     * @param sdp captured text / 확보한 텍스트
     * @param restartIce optional per-offer restart / 선택 제안별 재시작
     * @param candidate input for a remote candidate update / 원격 후보 갱신의 입력
     * @return promise for the operation / 작업 프라미스 */
    private JsObject enqueue(Action action, Type type, String sdp, boolean restartIce, CandidateInput candidate) {
        if (getState() == State.CLOSED) { // 닫힌 피어로 새 작업을 받지 않는다.
            return Promises.rejected(page.getRealm(), error("InvalidStateError", "The peer is closed"));
        }
        Promises.Deferred deferred = Promises.create(page.getRealm());
        operations.add(new Operation(action, type, sdp, restartIce, candidate, deferred));
        if (operations.size() == 1) {
            schedule();
        }
        return deferred.promise;
    }

    /** Closes the chain without events or late settlements. Call from the document task. / 이벤트나 늦은 프라미스 확정 없이 체인을 닫는다. 문서 작업에서 사용한다. */
    void close() {
        session.close();
        clearGenerated();
        discardProposal();
        releaseRetiring();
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
        schedule(0);
    }

    /** Posts a document operation at the given delay. / 주어진 지연 뒤 문서 작업을 예약한다.
     * @param delayMs milliseconds before the next attempt / 다음 시도 전 대기 시간(밀리초) */
    private void schedule(int delayMs) {
        if (page.isDisposed()) {
            operations.clear();
            return;
        }
        Scheduler scheduler = page.getEnvironment().getScheduler();
        if (scheduler != null) {
            try {
                pending = scheduler.post(advance, delayMs);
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
                clearGenerated();
                discardProposal();
            } else if (operation.action == Action.SET_REMOTE) {
                if (operation.type == Type.OFFER && transport != null && session.getCurrentRemote() != null) {
                    transport.requestsRestart(session.getCurrentRemote(), SdpDescription.parse(operation.sdp), true);
                }
                session.setRemote(operation.type, operation.sdp);
                if (operation.type == Type.ANSWER) {
                    finishNegotiation(pendingOfferGeneration);
                } else if (operation.type == Type.OFFER || operation.type == Type.ROLLBACK) {
                    clearGenerated();
                    discardProposal();
                }
            } else if (operation.action == Action.ADD_CANDIDATE) {
                applyRemoteCandidate(operation.candidate);
            } else if (operation.action == Action.CREATE) {
                String local = generate(operation.type, operation.restartIce);
                if (local == null) {
                    schedule(GATHERING_POLL_MS);
                    return;
                }
                JsObject description = page.getRealm().newObject();
                description.createDataProperty("type", Js.str(operation.type.getValue()));
                description.createDataProperty("sdp", Js.str(local));
                result = description;
            } else if (!applyLocal(operation.type, operation.sdp)) {
                schedule(GATHERING_POLL_MS);
                return;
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
     * @param restartIce whether this offer requested fresh credentials / 제안이 새 인증 정보를 요청하는지 여부
     * @return local SDP text or null while candidate gathering is pending / 로컬 SDP 텍스트. 후보 수집 대기 중에는 null */
    private String generate(Type type, boolean restartIce) {
        boolean videoAvailable = canReceiveVideo();
        boolean sendAudio = audioDirection == null ? audioSender != null : sends(audioDirection);
        boolean sendVideo = videoAvailable && (videoDirection == null ? videoSender != null : sends(videoDirection));
        boolean receiveAudio = audioDirection == null || receives(audioDirection);
        boolean receiveVideo = videoAvailable && (videoDirection == null || receives(videoDirection));
        if (type == Type.OFFER) {
            boolean restart = restartIce || restartRequested || (proposal != null && pendingOfferGeneration == proposal);
            offerGeneration = transport != null && restart ? freshGeneration() : transport;
            if (offerGeneration != null && !offerGeneration.gatherCandidates()) {
                return null;
            }
            boolean includeAudio = offerGeneration != null && (sendAudio || offerAudio || audioDirection != null);
            boolean includeVideo = videoAvailable && (sendVideo || offerVideo || videoDirection != null);
            if (includeAudio && includeVideo) {
                lastOffer = offerGeneration.createMediaOffer(++version, sendAudio, receiveAudio, sendVideo, receiveVideo);
            } else if (includeAudio) {
                lastOffer = offerGeneration.createAudioOffer(++version, sendAudio, receiveAudio);
            } else if (includeVideo) {
                lastOffer = offerGeneration.createVideoOffer(++version, sendVideo, receiveVideo, true);
            } else {
                lastOffer = writerFor(offerGeneration).createOffer(++version);
            }
            lastOffer = describeTracks(lastOffer);
            return lastOffer;
        }
        Description remoteOffer = session.getPendingRemote();
        if (remoteOffer == null || remoteOffer.getType() != Type.OFFER) { // 응답을 생성하려면 상대 제안이 대기 중이어야 한다.
            throw new IllegalStateException("There is no pending remote offer");
        }
        answerGeneration = transport != null && transport.requestsRestart(session.getCurrentRemote(), remoteOffer)
                ? freshGeneration() : transport;
        if (answerGeneration != null && !answerGeneration.gatherCandidates()) {
            return null;
        }
        // 재시작에서 유지하던 DTLS 역할은 새 답변에서도 가능한 경우 재사용한다.
        boolean passive = answerGeneration != null && answerGeneration != transport && usePassiveDtls();
        SdpDescription remoteSdp = remoteOffer.getSdp();
        if (answerGeneration != null && videoAvailable) {
            String bundled = answerGeneration.createMediaAnswer(version + 1, remoteSdp, passive, sendAudio, receiveAudio, sendVideo, receiveVideo);
            if (bundled != null) {
                version++;
                lastAnswer = describeTracks(bundled);
                answeredOffer = remoteOffer;
                return lastAnswer;
            }
        }
        boolean acceptsAudio = answerGeneration != null && RtcHostTransport.offersAudio(remoteSdp);
        boolean acceptsVideo = RtcHostTransport.offersVideo(remoteSdp, sendVideo, receiveVideo);
        if (acceptsAudio && (sendAudio || !acceptsVideo || offerAudio && !sendVideo)) {
            lastAnswer = answerGeneration.createAudioAnswer(++version, remoteSdp, passive, sendAudio, receiveAudio);
        } else if (acceptsVideo) {
            lastAnswer = answerGeneration.createVideoAnswer(++version, remoteSdp, passive, sendVideo, receiveVideo);
        } else {
            lastAnswer = writerFor(answerGeneration).createAnswer(++version, remoteSdp, passive);
        }
        lastAnswer = describeTracks(lastAnswer);
        answeredOffer = remoteOffer;
        return lastAnswer;
    }

    /** Tests whether a transceiver direction permits sending. / 트랜시버 방향이 송신을 허용하는지 확인한다. */
    private static boolean sends(String direction) {
        return "sendrecv".equals(direction) || "sendonly".equals(direction);
    }

    /** Tests whether a transceiver direction permits receiving. / 트랜시버 방향이 수신을 허용하는지 확인한다. */
    private static boolean receives(String direction) {
        return "sendrecv".equals(direction) || "recvonly".equals(direction);
    }

    /** Applies media stream identifiers to sending sections of the local description. / 로컬 설명의 송신 섹션에 미디어 스트림 식별자를 적용한다.
     * @param sdp locally generated description / 로컬에서 생성한 설명
     * @return description with locally attached track associations / 로컬 연결 트랙 정보를 포함한 설명 */
    private String describeTracks(String sdp) {
        String audio = audioSender == null ? sdp : audioSender.apply(sdp, "audio");
        return videoSender == null ? audio : videoSender.apply(audio, "video");
    }

    /** Updates the remote snapshots and passes changes for the active route to ICE. / 원격 스냅샷을 갱신하고 활성 경로의 변경을 ICE에 전달한다.
     * @param candidate captured candidate or completion / 확보한 후보 또는 완료 */
    private void applyRemoteCandidate(CandidateInput candidate) {
        Description previous = session.getCurrentRemote();
        session.addRemoteCandidate(candidate.text, candidate.mid, candidate.index, candidate.username);
        Description current = session.getCurrentRemote();
        if (transport != null && previous != current) {
            transport.updateRemoteCandidates(current);
        }
    }

    /** Applies SDP generated by this peer or generates an omitted local description. / 이 피어가 생성한 SDP를 적용하거나 생략된 로컬 설명을 생성한다.
     * @param requested explicit type or null to infer it / 명시 유형. 추론할 때는 null
     * @param text supplied or absent SDP text / 입력하거나 생략한 SDP 텍스트
     * @return true after applying the description, or false while gathering / 설명 적용 후 true. 후보 수집 중에는 false */
    private boolean applyLocal(Type requested, String text) {
        State state = getState();
        Type type = requested;
        if (type == null) { // 유형 생략의 기본값은 호출 시점이 아닌 작업을 적용할 때 정한다.
            type = state == State.STABLE || state == State.HAVE_LOCAL_OFFER || state == State.HAVE_REMOTE_PRANSWER ? Type.OFFER : Type.ANSWER;
        }
        if (type == Type.ROLLBACK) {
            session.setLocal(type, "");
            clearGenerated();
            discardProposal();
            return true;
        }
        String generated = type == Type.OFFER ? lastOffer : lastAnswer;
        if (text.length() != 0 && !text.equals(generated)) { // 외부 편집본과 다른 피어가 생성한 SDP를 적용하지 않는다.
            throw new JsException(error("InvalidModificationError", "The local SDP differs from the last generated description"));
        }
        if (text.length() == 0 && (generated == null || (type != Type.OFFER && answeredOffer != session.getPendingRemote()))) {
            generated = generate(type, false);
            if (generated == null) {
                return false;
            }
        }
        session.setLocal(type, generated);
        RtcHostTransport applied = type == Type.OFFER ? offerGeneration : answerGeneration;
        if (type == Type.ANSWER) {
            finishNegotiation(answerGeneration);
        } else if (type == Type.OFFER) {
            pendingOfferGeneration = offerGeneration;
        }
        if (localReceiver != null && applied != null) {
            localReceiver.applied(session.getLocal(), applied);
        }
        return true;
    }

    /** Starts the selected transport only after the negotiated descriptions are final. / 협상 설명이 확정된 뒤에만 선택 전송을 시작한다.
     * @param chosen transport negotiated by the completed offer or answer / 완료한 제안 또는 응답이 협상한 전송 */
    private void finishNegotiation(RtcHostTransport chosen) {
        clearGenerated();
        if (chosen == null || !chosen.connect(session.getCurrentLocal(), session.getCurrentRemote())) {
            discardProposal();
            return;
        }
        if (chosen == proposal) {
            RtcHostTransport previous = transport;
            transport = chosen;
            proposal = null;
            restartRequested = false;
            waitingForReplacement = true;
            if (connected(previous)) {
                releaseRetiring();
                retiring = previous;
            } else {
                page.releaseRtcTransport(previous);
            }
            return;
        }
        discardProposal();
        publishMedia();
    }

    /** Publishes the incoming track for the active transport. / 활성 전송의 수신 트랙을 게시한다. */
    private void publishMedia() {
        if (mediaReceiver == null || transport == null) {
            return;
        }
        MediaStreamApi.Stream audio = page.receiveRtcAudio(transport, mediaReceiver.track(true));
        if (audio != null) {
            mediaReceiver.received(audio);
        }
        if (session.getState() != State.CLOSED && transport != null) { // 오디오 이벤트에서 피어를 닫을 수 있다.
            MediaStreamApi.Stream video = page.receiveRtcVideo(transport, mediaReceiver.track(false));
            if (video != null) {
                mediaReceiver.received(video);
            }
        }
    }

    /** Allocates a provisional fresh generation and registers it for disposal. / 임시 새 세대를 할당하고 문서 폐기에 등록한다.
     * @return tentative generation / 임시 새 세대 */
    private RtcHostTransport freshGeneration() {
        if (proposal == null) {
            try {
                proposal = transport.newGeneration();
                page.trackRtcTransport(proposal);
            } catch (IOException unavailable) {
                throw new JsException(error("OperationError", unavailable.getMessage()));
            }
        }
        return proposal;
    }

    /** Closes an unaccepted generation. / 수락되지 않은 세대를 닫는다. */
    private void discardProposal() {
        if (proposal != null) {
            page.releaseRtcTransport(proposal);
            proposal = null;
        }
    }

    /** Releases the replaced transport after switching routes or closing the peer. / 경로 전환 또는 피어 종료 후 대체된 전송을 해제한다. */
    private void releaseRetiring() {
        if (retiring != null) {
            page.releaseRtcTransport(retiring);
            retiring = null;
        }
    }

    /** Returns whether a transport completed ICE and, when present, DTLS. / 전송이 ICE와 가능한 경우 DTLS를 완료했는지 반환한다.
     * @param value transport to check / 확인할 전송
     * @return true for an authenticated or plain nominated route / 인증했거나 평문으로 지명한 경로이면 true */
    private static boolean connected(RtcHostTransport value) {
        if (value == null || value.getIceState() != IceHostConnection.State.CONNECTED) {
            return false;
        }
        String dtls = value.getDtlsState();
        return dtls == null || "connected".equals(dtls);
    }

    /** Determines the previous local DTLS role from the finalized descriptions. / 확정 설명에서 이전 로컬 DTLS 역할을 알아낸다.
     * @return true when the prior local side was passive / 이전 로컬 쪽이 수동이었으면 true */
    private boolean usePassiveDtls() {
        Description local = session.getCurrentLocal();
        Description remote = session.getCurrentRemote();
        if (local == null || remote == null) {
            return false;
        }
        Description priorAnswer = local.getType() == Type.ANSWER ? local : remote;
        boolean localAnswered = priorAnswer == local;
        // 현재 구현에서 활성 경로는 한 미디어 섹션에 있고 setup 속성을 그 위치에 둘 수 있다.
        for (SdpDescription.Media media : priorAnswer.getSdp().getMedia()) {
            if (media.getPort() > 0 && !media.getAttributes("setup").isEmpty()) {
                return media.getAttributes("setup").contains(localAnswered ? "passive" : "active");
            }
        }
        return priorAnswer.getSdp().getSession().getAttributes("setup").contains(localAnswered ? "passive" : "active");
    }

    /** Gets a proposal's writer or the signaling-only test writer. / 제안의 작성기 또는 시그널링 전용 작성기를 반환한다.
     * @param owner transport for the generated SDP / 생성 SDP의 전송
     * @return corresponding writer / 대응 작성기 */
    private RtcDataSdpWriter writerFor(RtcHostTransport owner) {
        return owner == null ? writer : owner.getSdpWriter();
    }

    /** Forgets generated descriptions after negotiation completes or the peer closes. / 협상 완료 또는 피어 닫힘 뒤 생성한 설명을 비운다. */
    private void clearGenerated() {
        lastOffer = null;
        lastAnswer = null;
        answeredOffer = null;
        offerGeneration = null;
        answerGeneration = null;
        pendingOfferGeneration = null;
    }

    /** Creates an error belonging to the peer's document realm. / 피어가 속한 문서 렐름의 오류를 만든다.
     * @param name DOMException name / DOMException 이름
     * @param message failure explanation / 실패 원인
     * @return the exception value / 예외 값 */
    private JsObject error(String name, String message) {
        return DomExceptionObjects.create(page.getRealm(), name, message);
    }
}
