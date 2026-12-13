package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.List;

/** Applies SDP transitions to one peer's signaling session. / 한 피어의 시그널링 세션에 SDP 상태 전이를 적용한다. */
public final class RtcSignalingSession {
    /** WebRTC signaling states. / WebRTC 시그널링 상태. */
    public enum State {
        /** No negotiation is pending. / 진행 중인 협상이 없다. */
        STABLE("stable"),
        /** The local offer awaits an answer. / 로컬 제안이 응답을 기다린다. */
        HAVE_LOCAL_OFFER("have-local-offer"),
        /** The remote offer awaits an answer. / 원격 제안이 응답을 기다린다. */
        HAVE_REMOTE_OFFER("have-remote-offer"),
        /** A local provisional answer is pending. / 로컬 잠정 응답이 대기 중이다. */
        HAVE_LOCAL_PRANSWER("have-local-pranswer"),
        /** A remote provisional answer is pending. / 원격 잠정 응답이 대기 중이다. */
        HAVE_REMOTE_PRANSWER("have-remote-pranswer"),
        /** The peer has closed. / 피어가 종료됐다. */
        CLOSED("closed");

        /** Spelling of the signaling state in the Web API. / 웹 API의 시그널링 상태 문자열. */
        private final String value;

        /** Stores the Web API value. / 웹 API 값을 저장한다.
         * @param value Web API state string / 웹 API 상태 문자열 */
        State(String value) {
            this.value = value;
        }

        /** Returns the Web API state string. / 웹 API 상태 문자열을 반환한다.
         * @return Web API state / 웹 API 상태 */
        public String getValue() {
            return value;
        }
    }

    /** The operation carried by a session description. / 세션 설명이 지정하는 작업. */
    public enum Type {
        /** Opens or replaces an offer. / 제안을 시작하거나 교체한다. */
        OFFER("offer"),
        /** Applies a provisional answer. / 잠정 응답을 적용한다. */
        PRANSWER("pranswer"),
        /** Finalizes the negotiation. / 협상을 확정한다. */
        ANSWER("answer"),
        /** Abandons a pending offer. / 대기 중인 제안을 취소한다. */
        ROLLBACK("rollback");

        /** Spelling of the description type in the Web API. / 웹 API의 설명 유형 문자열. */
        private final String value;

        /** Stores the Web API value. / 웹 API 값을 저장한다.
         * @param value Web API type string / 웹 API 유형 문자열 */
        Type(String value) {
            this.value = value;
        }

        /** Returns the Web API description type string. / 웹 API에서는 설명 유형 문자열을 반환한다.
         * @return Web API type / 웹 API 유형 */
        public String getValue() {
            return value;
        }
    }

    /** An immutable SDP description that has been applied. / 적용한 불변 SDP 설명. */
    public static final class Description {
        /** Negotiation purpose of the description. / 설명의 협상 목적. */
        private final Type type;
        /** Parsed session description. / 해석한 세션 설명. */
        private final SdpDescription sdp;

        /** Holds a validated description. / 검증된 설명을 보관한다.
         * @param type negotiation operation / 협상 작업
         * @param sdp parsed description / 해석한 설명 */
        private Description(Type type, SdpDescription sdp) {
            this.type = type;
            this.sdp = sdp;
        }

        /** Identifies an offer, provisional answer or final answer. / 제안, 잠정 응답 또는 최종 응답을 식별한다.
         * @return description type / 설명 유형 */
        public Type getType() {
            return type;
        }

        /** Returns the captured original and parsed fields. / 확보한 원문과 해석된 필드를 반환한다.
         * @return parsed description / 해석한 설명 */
        public SdpDescription getSdp() {
            return sdp;
        }
    }

    /** A parsed response cannot be applied to the offered media sections. / 해석한 응답을 제안한 미디어 섹션에 적용할 수 없다. */
    public static final class NegotiationException extends IllegalArgumentException {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;

        /** Names the incompatibility with the offer. / 제안과 맞지 않는 이유를 지정한다.
         * @param reason mismatch reason / 불일치 이유 */
        private NegotiationException(String reason) {
            super(reason);
        }
    }

    /** Last committed signaling state. / 마지막으로 확정된 시그널링 상태. */
    private State state = State.STABLE;
    /** Whether this session validates active media and data parameters. / 이 세션에서 활성 미디어 및 데이터 매개변수를 검증하는지 여부. */
    private final boolean validateTransport;
    /** Local description of the last completed transaction. / 최근 완료한 협상의 로컬 설명. */
    private Description currentLocal;
    /** Remote description of the last completed transaction. / 최근 완료한 협상의 원격 설명. */
    private Description currentRemote;
    /** Local description of the ongoing negotiation. / 진행 중인 협상의 로컬 설명. */
    private Description pendingLocal;
    /** Remote description of the ongoing negotiation. / 진행 중인 협상의 원격 설명. */
    private Description pendingRemote;

    /** Creates a stable session without descriptions. / 설명이 없는 안정 상태로 세션을 만든다. */
    public RtcSignalingSession() {
        this(false);
    }

    /** Creates a stable session for a peer that may own a data transport. / 데이터 전송을 소유할 수 있는 피어의 안정 상태 세션을 만든다.
     * @param validateTransport whether to validate active data parameters before state commits / 상태 확정 전 활성 데이터 매개변수 검증 여부 */
    public RtcSignalingSession(boolean validateTransport) {
        this.validateTransport = validateTransport;
    }

    /** Returns the signaling state. / 시그널링 상태를 반환한다.
     * @return current state / 현재 상태 */
    public synchronized State getState() {
        return state;
    }

    /** Returns the currently effective local description. / 현재 적용할 로컬 설명을 반환한다.
     * @return pending, current, or null / 대기 설명, 확정 설명 또는 null */
    public synchronized Description getLocal() {
        return pendingLocal != null ? pendingLocal : currentLocal;
    }

    /** Returns the currently effective remote description. / 현재 적용할 원격 설명을 반환한다.
     * @return pending, current, or null / 대기 설명, 확정 설명 또는 null */
    public synchronized Description getRemote() {
        return pendingRemote != null ? pendingRemote : currentRemote;
    }

    /** Reports whether the effective remote description supports Trickle ICE. / 적용 원격 설명에서 Trickle ICE 지원 여부를 반환한다.
     * @return support flag, or null before a remote description / 지원 여부. 원격 설명 전에는 null */
    public synchronized Boolean canTrickleRemoteCandidates() {
        Description remote = getRemote();
        if (remote == null) {
            return null;
        }
        if (RtcSdpTransport.supportsTrickle(remote.sdp.getSession())) {
            return Boolean.TRUE;
        }
        for (SdpDescription.Media media : remote.sdp.getMedia()) { // 미디어 수준에서 알린 지원도 반영한다.
            if (media.getPort() != 0 && RtcSdpTransport.supportsTrickle(media)) {
                return Boolean.TRUE;
            }
        }
        return Boolean.FALSE;
    }

    /** Returns the local description from the last completed negotiation. / 최근 완료한 협상의 로컬 설명을 반환한다.
     * @return current local description or null / 확정 로컬 설명 또는 null */
    public synchronized Description getCurrentLocal() {
        return currentLocal;
    }

    /** Returns the remote description from the last completed negotiation. / 최근 완료한 협상의 원격 설명을 반환한다.
     * @return current remote description or null / 확정 원격 설명 또는 null */
    public synchronized Description getCurrentRemote() {
        return currentRemote;
    }

    /** Returns the local description from the pending negotiation. / 대기 중인 협상의 로컬 설명을 반환한다.
     * @return pending local description or null / 대기 로컬 설명 또는 null */
    public synchronized Description getPendingLocal() {
        return pendingLocal;
    }

    /** Returns the remote description from the pending negotiation. / 대기 중인 협상의 원격 설명을 반환한다.
     * @return pending remote description or null / 대기 원격 설명 또는 null */
    public synchronized Description getPendingRemote() {
        return pendingRemote;
    }

    /** Reports whether the Web API must attempt a separate rollback before a remote offer. / 원격 제안 전 웹 API가 별도 롤백을 시도할지 반환한다.
     * @return whether an offer requires a rollback attempt / 제안 전 롤백 시도 여부 */
    public synchronized boolean requiresRemoteOfferRollback() {
        return state != State.STABLE && state != State.HAVE_REMOTE_OFFER && state != State.CLOSED;
    }

    /** Applies a locally generated description or an explicit rollback. / 로컬에서 생성한 설명 또는 명시적 롤백을 적용한다.
     * @param type description type / 설명 유형
     * @param sdp original SDP text, ignored for rollback / 원본 SDP 텍스트. 롤백에서는 사용하지 않는다 */
    public synchronized void setLocal(Type type, String sdp) {
        apply(false, type, sdp);
    }

    /** Applies a remote description or an explicit rollback. / 원격 설명 또는 명시적 롤백을 적용한다.
     * @param type description type / 설명 유형
     * @param sdp original SDP text, ignored for rollback / 원본 SDP 텍스트. 롤백에서는 사용하지 않는다 */
    public synchronized void setRemote(Type type, String sdp) {
        apply(true, type, sdp);
    }

    /** Adds a candidate or completion to matching remote generations. / 일치하는 원격 세대에 후보 또는 완료를 추가한다.
     * @param candidate candidate text or empty completion marker / 후보 텍스트 또는 빈 완료 표시
     * @param mid optional media identifier / 선택 미디어 식별자
     * @param index optional media index used without a mid / 미디어 식별자가 없을 때 쓰는 선택 색인
     * @param username optional ICE username fragment / 선택 ICE 사용자 이름 조각
     * @throws IllegalStateException if closed or no remote description exists / 닫혔거나 원격 설명이 없을 때
     * @throws IllegalArgumentException if the candidate is invalid or identifies an unknown target / 후보가 잘못되었거나 대상을 알 수 없을 때 */
    public synchronized void addRemoteCandidate(String candidate, String mid, Integer index, String username) {
        Description effective = getRemote();
        if (state == State.CLOSED || effective == null) {
            throw new IllegalStateException("ICE candidates require an open peer with a remote description");
        }
        RtcRemoteCandidates update = new RtcRemoteCandidates(effective.sdp, candidate, mid, index, username);
        Description nextPending = update(pendingRemote, update);
        Description nextCurrent = update(currentRemote, update);
        pendingRemote = nextPending;
        currentRemote = nextCurrent;
    }

    /** Replaces a description only when a matching media section changed. / 일치 미디어 섹션이 바뀐 경우에만 설명을 교체한다.
     * @param remote stored remote description or null / 보관된 원격 설명 또는 null
     * @param candidate validated candidate update / 검증한 후보 갱신
     * @return updated or unchanged description / 갱신 또는 기존 설명 */
    private static Description update(Description remote, RtcRemoteCandidates candidate) {
        if (remote == null) {
            return null;
        }
        SdpDescription sdp = candidate.applyTo(remote.sdp);
        return sdp == remote.sdp ? remote : new Description(remote.type, sdp);
    }

    /** Closes negotiation and retains the last description values for reads. / 협상을 닫고 조회할 마지막 설명 값들을 유지한다. */
    public synchronized void close() {
        state = State.CLOSED;
    }

    /** Validates the transition before applying any parsed SDP fields. / 전이를 검증한 뒤 해석한 SDP 필드를 적용한다.
     * @param remote whether the input is remote / 원격에서 받은 입력인지 여부
     * @param type description type / 설명 유형
     * @param sdp original SDP text / 원본 SDP 텍스트 */
    private void apply(boolean remote, Type type, String sdp) {
        if (type == null) {
            throw new IllegalArgumentException("Missing SDP type");
        }
        if (type == Type.ROLLBACK) { // WebRTC 1.0의 명시적 롤백 허용 상태를 적용한다.
            if (state != State.HAVE_LOCAL_OFFER && state != State.HAVE_REMOTE_OFFER) {
                throw invalidState(type);
            }
            finishNegotiation();
            return;
        }
        State offerState = remote ? State.HAVE_REMOTE_OFFER : State.HAVE_LOCAL_OFFER;
        if (type == Type.OFFER) { // 제안을 설정한 쪽에서만 진행 중인 제안을 교체할 수 있다.
            if (state != State.STABLE && state != offerState) {
                throw invalidState(type);
            }
            setPending(remote, parse(type, sdp));
            state = offerState;
            return;
        }
        State expectedOffer = remote ? State.HAVE_LOCAL_OFFER : State.HAVE_REMOTE_OFFER;
        State provisional = remote ? State.HAVE_REMOTE_PRANSWER : State.HAVE_LOCAL_PRANSWER;
        if (state != expectedOffer && state != provisional) { // 응답은 반대쪽의 제안을 필요로 한다.
            throw invalidState(type);
        }
        Description offer = remote ? pendingLocal : pendingRemote;
        Description answer = parse(type, sdp);
        validateAnswer(offer.sdp, answer.sdp);
        if (validateTransport) {
            RtcVp8Sdp video = RtcVp8Sdp.accepted(offer.sdp, answer.sdp);
            RtcAudioSdp audio = RtcAudioSdp.accepted(offer.sdp, answer.sdp);
            RtcBundleSdp.acceptedTag(offer.sdp, answer.sdp, audio, video);
        }
        setPending(remote, answer);
        if (type == Type.PRANSWER) { // 잠정 응답은 이전에 완료된 설명을 교체하지 않는다.
            state = provisional;
        } else {
            currentLocal = pendingLocal;
            currentRemote = pendingRemote;
            finishNegotiation();
        }
    }

    /** Parses a description and validates transport parameters before the peer commits state. / 피어 상태 확정에 앞서 설명을 읽고 전송 매개변수를 검증한다.
     * @param type negotiation purpose / 협상 목적
     * @param sdp original text / 원본 텍스트
     * @return validated description / 검증한 설명 */
    private Description parse(Type type, String sdp) {
        SdpDescription parsed = SdpDescription.parse(sdp);
        if (validateTransport) {
            boolean offer = type == Type.OFFER;
            RtcDataSdp.read(parsed, offer);
            RtcVp8Sdp video = RtcVp8Sdp.read(parsed, -1, offer);
            if (video != null) {
                RtcBundleSdp.transport(parsed, video.index, offer);
                RtcMsid.read(parsed, video.index);
            }
            RtcAudioSdp audio = RtcAudioSdp.read(parsed, offer);
            if (audio != null) {
                RtcBundleSdp.transport(parsed, audio.index, offer);
                RtcMsid.read(parsed, audio.index);
            }
        }
        return new Description(type, parsed);
    }

    /** Stores an applied pending description on its owning side. / 적용한 대기 설명을 해당 피어 쪽에 저장한다.
     * @param remote whether this is the remote side / 원격 쪽인지 여부
     * @param description pending description / 대기 설명 */
    private void setPending(boolean remote, Description description) {
        if (remote) {
            pendingRemote = description;
        } else {
            pendingLocal = description;
        }
    }

    /** Clears the pending transaction after a final answer or rollback. / 최종 응답 또는 롤백 뒤 대기 중인 협상을 비운다. */
    private void finishNegotiation() {
        pendingLocal = null;
        pendingRemote = null;
        state = State.STABLE;
    }

    /** Describes an invalid signaling operation. / 유효하지 않은 시그널링 작업을 설명한다.
     * @param type rejected description type / 거부한 설명 유형
     * @return error for the state and operation / 상태와 작업에 대한 오류 */
    private IllegalStateException invalidState(Type type) {
        return new IllegalStateException("Cannot apply " + type + " in signaling state " + state.getValue());
    }

    /** Checks matching offer and answer media sections in JSEP order. / JSEP 순서에 따라 제안과 응답의 미디어 섹션이 맞는지 검사한다.
     * @param offer proposed SDP / 제안 SDP
     * @param answer response SDP / 응답 SDP */
    private static void validateAnswer(SdpDescription offer, SdpDescription answer) {
        List<SdpDescription.Media> offered = offer.getMedia();
        List<SdpDescription.Media> answered = answer.getMedia();
        if (offered.size() != answered.size()) {
            throw new NegotiationException("Answer has a different number of media sections");
        }
        for (int i = 0; i < offered.size(); i++) { // 각 응답 섹션을 제안의 같은 위치와 비교한다.
            SdpDescription.Media source = offered.get(i);
            SdpDescription.Media target = answered.get(i);
            if (!source.getKind().equals(target.getKind()) || !source.getProtocol().equals(target.getProtocol())) {
                throw new NegotiationException("Media type or protocol differs in answer section " + (i + 1));
            }
            List<String> identifiers = source.getAttributes("mid");
            if (!identifiers.isEmpty() && !identifiers.equals(target.getAttributes("mid"))) {
                throw new NegotiationException("Media identifier differs in answer section " + (i + 1));
            }
        }
    }
}
