package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceCandidate;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceCredentials;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceHostConnection;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.RtcDataTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpAssociation;

/** WebIDL views of the ICE, DTLS and SCTP layers of one negotiated route. / 한 협상 경로의 ICE, DTLS, SCTP 계층을 제공하는 WebIDL 인터페이스. */
final class RtcTransportApi {
    /** Contains only static interface installation and implementation classes. / 정적 인터페이스 설치와 구현 클래스만 보관한다. */
    private RtcTransportApi() {
    }

    /** Installs non-constructible transport interfaces in this Window. / 이 Window에 생성할 수 없는 전송 인터페이스를 설치한다. */
    static void install(DomBridge bridge) {
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Selects the transport's script brand. / 전송의 스크립트 브랜드를 선택한다. */
            public String classify(Object target) {
                if (target instanceof Ice) {
                    return "RTCIceTransport";
                }
                if (target instanceof Dtls) {
                    return "RTCDtlsTransport";
                }
                if (target instanceof Sctp) {
                    return "RTCSctpTransport";
                }
                return target instanceof Pair ? "RTCIceCandidatePair" : null;
            }
        });
        JsObject ice = bridge.defineInterface("RTCIceTransport", "EventTarget", Ice.class, new String[] {
            "a:role", "a:component", "a:state", "a:gatheringState", "m:getLocalCandidates()", "m:getRemoteCandidates()",
            "m:getSelectedCandidatePair()", "m:getLocalParameters()", "m:getRemoteParameters()"
        }).getPrototype();
        bridge.getEventHandlers().define(ice, Ice.class, new String[] { "statechange", "gatheringstatechange", "selectedcandidatepairchange" });
        JsObject dtls = bridge.defineInterface("RTCDtlsTransport", "EventTarget", Dtls.class, new String[] {
            "a:iceTransport", "a:state", "m:getRemoteCertificates()"
        }).getPrototype();
        bridge.getEventHandlers().define(dtls, Dtls.class, new String[] { "statechange", "error" });
        JsObject sctp = bridge.defineInterface("RTCSctpTransport", "EventTarget", Sctp.class, new String[] {
            "a:transport", "a:state", "a:maxMessageSize", "a:maxChannels"
        }).getPrototype();
        bridge.getEventHandlers().define(sctp, Sctp.class, new String[] { "statechange" });
        bridge.defineInterface("RTCIceCandidatePair", null, Pair.class, new String[] { "a:local", "a:remote" });
    }

    /** Holds layer identities for one underlying transport generation. / 하나의 내부 전송 세대에 속하는 계층의 정체성을 보관한다. */
    static final class Link {
        /** ICE and DTLS route. / ICE 및 DTLS 경로. */
        final RtcHostTransport path;
        /** ICE parent of the DTLS association. / DTLS 연결의 ICE 기반 전송. */
        final Ice ice;
        /** Stable DTLS wrapper. / 이 경로의 고정 DTLS 래퍼. */
        final Dtls dtls;
        /** SCTP wrapper after data negotiation. / 데이터 협상 후의 SCTP 래퍼. */
        private Sctp sctp;

        /** Associates the lower layers with the host route. / 하위 전송을 호스트 경로에 연결한다. */
        Link(WebApis api, RtcHostTransport path) {
            this.path = path;
            ice = new Ice(api, path);
            dtls = new Dtls(api, path, ice);
        }

        /** Returns the SCTP layer if an SCTP association was negotiated. / SCTP 연관을 협상했다면 SCTP 계층을 반환한다. */
        Sctp sctp() {
            RtcDataTransport transport = path.getDataTransport();
            if (sctp == null && transport != null) {
                sctp = new Sctp(dtls, transport);
            }
            return sctp;
        }

        /** Delivers the most recent protocol transitions on the document thread. / 문서 스레드에서 가장 최근 프로토콜 전이를 전달한다. */
        void refresh(String gatheringState) {
            ice.refresh(gatheringState);
            dtls.refresh();
            Sctp association = sctp();
            if (association != null) {
                association.refresh();
            }
        }
    }

    /** An ICE component and its nominated candidate pair. / ICE 컴포넌트와 지명한 후보 쌍. */
    public static final class Ice extends EventTarget {
        /** Component's browser services. / 컴포넌트의 브라우저 서비스. */
        private final WebApis api;
        /** Source of ICE state and candidates. / ICE 상태와 후보의 출처. */
        private final RtcHostTransport path;
        /** Last delivered ICE transport state. / 마지막으로 전달한 ICE 전송 상태. */
        private String reportedState = "new";
        /** Current gathering state from signaling. / 시그널링의 현재 후보 수집 상태. */
        private String gathering = "new";
        /** Local candidate of the cached nomination. / 보관한 지명의 로컬 후보. */
        private IceCandidate selectedLocal;
        /** Remote candidate of the cached nomination. / 보관한 지명의 원격 후보. */
        private IceCandidate selectedRemote;
        /** Cached pair for the current nomination. / 현재 지명의 후보 쌍을 보관한 객체. */
        private Pair pair;
        /** Last pair reported by an event. / 이벤트로 마지막에 알린 후보 쌍. */
        private Pair reportedPair;

        /** Creates an ICE transport for the negotiated route. / 협상 경로의 ICE 전송을 만든다. */
        Ice(WebApis api, RtcHostTransport path) {
            this.api = api;
            this.path = path;
        }

        /** Gets the current ICE role; it is unknown before signaling. / 현재 ICE 역할을 반환한다. 시그널링 이전에는 알 수 없다. */
        public String getRole() {
            Boolean controlling = path.isIceControlling();
            return controlling == null ? "unknown" : controlling.booleanValue() ? "controlling" : "controlled";
        }

        /** Gets the multiplexed component identifier. / 다중화된 컴포넌트 식별자를 반환한다. */
        public String getComponent() {
            return "rtp";
        }

        /** Gets the state of connectivity and candidate checks. / 연결 및 후보 검사 상태를 반환한다. */
        public String getState() {
            IceHostConnection.State state = path.getIceState();
            if (state == IceHostConnection.State.CONNECTED && "complete".equals(gathering) && path.isRemoteGatheringComplete()) {
                return "completed";
            }
            return state.name().toLowerCase(Locale.US);
        }

        /** Gets the ICE candidate gathering state. / ICE 후보 수집 상태를 반환한다. */
        public String getGatheringState() {
            return gathering;
        }

        /** Returns the local candidates available after signaling starts. / 시그널링 이후 사용 가능한 로컬 후보를 반환한다. */
        public JsObject getLocalCandidates() {
            return "new".equals(gathering) ? api.realm().newArray(Collections.<JsValue>emptyList())
                    : candidates(path.getLocalCandidates(), path.getLocalIceCredentials(), true);
        }

        /** Returns remote candidates signaled for this generation. / 이 세대에 시그널링된 원격 후보를 반환한다. */
        public JsObject getRemoteCandidates() {
            return candidates(path.getRemoteCandidates(), path.getRemoteIceCredentials(), false);
        }

        /** Returns the selected candidate pair object. / 선택된 후보 쌍 객체를 반환한다. */
        public Pair getSelectedCandidatePair() {
            IceCandidate[] selected = path.getSelectedCandidates();
            if (selected == null) {
                pair = null;
                selectedLocal = null;
                selectedRemote = null;
            } else {
                if (selected[0] != selectedLocal || selected[1] != selectedRemote) { // 같은 지명에는 같은 후보 쌍 객체를 반환한다.
                    selectedLocal = selected[0];
                    selectedRemote = selected[1];
                    pair = new Pair(candidate(selected[0], path.getLocalIceCredentials(), true),
                            candidate(selected[1], path.getRemoteIceCredentials(), false));
                }
            }
            return pair;
        }

        /** Returns a copy of the applied local ICE parameters. / 적용한 로컬 ICE 매개변수의 복사본을 반환한다. */
        public JsValue getLocalParameters() {
            return parameters("new".equals(gathering) ? null : path.getLocalIceCredentials());
        }

        /** Returns a copy of the selected remote ICE parameters. / 선택한 원격 ICE 매개변수의 복사본을 반환한다. */
        public JsValue getRemoteParameters() {
            return parameters(path.getRemoteIceCredentials());
        }

        /** Builds the ICE credential dictionary. / ICE 인증 정보 사전을 만든다. */
        private JsValue parameters(IceCredentials credentials) {
            if (credentials == null) {
                return Js.NULL;
            }
            JsObject result = api.realm().newObject();
            result.createDataProperty("usernameFragment", Js.str(credentials.getUsernameFragment()));
            result.createDataProperty("password", Js.str(credentials.getPassword()));
            return result;
        }

        /** Wraps a candidate list in a fresh script array. / 후보 목록을 새 스크립트 배열로 감싼다. */
        private JsObject candidates(List<IceCandidate> values, IceCredentials credentials, boolean local) {
            List<JsValue> result = new ArrayList<JsValue>(values.size());
            for (IceCandidate entry : values) { // 각 후보를 이 창의 브랜드가 있는 객체로 제공한다.
                result.add(candidate(entry, credentials, local));
            }
            return api.realm().newArray(result);
        }

        /** Wraps one candidate with the relevant generation fragment. / 후보 하나를 해당 세대의 이름 조각과 함께 감싼다. */
        private JsValue candidate(IceCandidate candidate, IceCredentials credentials, boolean local) {
            return api.rtcCandidates.forTransport(candidate, credentials == null ? null : credentials.getUsernameFragment(), local);
        }

        /** Fires state and nomination changes from a document task. / 문서 작업에서 상태와 지명 변경을 발행한다. */
        void refresh(String nextGathering) {
            if (nextGathering != null && !gathering.equals(nextGathering)) {
                gathering = nextGathering;
                dispatchTrustedEvent(new Event("gatheringstatechange", false, false));
            }
            String state = getState();
            if (!reportedState.equals(state)) {
                reportedState = state;
                dispatchTrustedEvent(new Event("statechange", false, false));
            }
            Pair selected = getSelectedCandidatePair();
            if (selected != reportedPair) {
                reportedPair = selected;
                dispatchTrustedEvent(new Event("selectedcandidatepairchange", false, false));
            }
        }
    }

    /** Candidate pair that corresponds to one nominated route. / 지명된 경로 하나에 해당하는 후보 쌍. */
    public static final class Pair {
        /** Local candidate wrapper. / 로컬 후보 래퍼. */
        private final JsValue local;
        /** Remote candidate wrapper. / 원격 후보 래퍼. */
        private final JsValue remote;

        /** Holds the two branded candidates. / 브랜드가 있는 양쪽 후보를 보관한다. */
        Pair(JsValue local, JsValue remote) {
            this.local = local;
            this.remote = remote;
        }

        /** Gets the local candidate. / 로컬 후보를 반환한다. */
        public JsValue getLocal() { return local; }

        /** Gets the remote candidate. / 원격 후보를 반환한다. */
        public JsValue getRemote() { return remote; }
    }

    /** A DTLS association bound to the route's ICE component. / 경로의 ICE 컴포넌트에 연결한 DTLS 연관. */
    public static final class Dtls extends EventTarget {
        /** Realm used for DER ArrayBuffers. / DER ArrayBuffer에 쓰는 렐름. */
        private final WebApis api;
        /** Source of authenticated DTLS state. / 인증된 DTLS 상태의 출처. */
        private final RtcHostTransport path;
        /** Stable associated ICE transport. / 고정된 ICE 전송. */
        private final Ice ice;
        /** Last delivered DTLS state. / 마지막으로 전달한 DTLS 상태. */
        private String reported = "new";
        /** Snapshot of authenticated peer certificates. / 인증된 피어 인증서의 스냅샷. */
        private byte[][] certificates;

        /** Binds the DTLS view to the host transport and ICE view. / DTLS 인터페이스를 호스트 경로 및 ICE 인터페이스에 연결한다. */
        Dtls(WebApis api, RtcHostTransport path, Ice ice) {
            this.api = api;
            this.path = path;
            this.ice = ice;
        }

        /** Gets the associated ICE transport. / 연결된 ICE 전송을 반환한다. */
        public Ice getIceTransport() { return ice; }

        /** Gets the WebRTC state name for this association. / 이 연관의 WebRTC 상태 이름을 반환한다. */
        public String getState() {
            String state = path.getDtlsState();
            return state == null ? "new" : "handshaking".equals(state) ? "connecting" : state;
        }

        /** Returns fresh ArrayBuffers containing the authenticated remote DER certificates. / 인증된 원격 DER 인증서를 새 ArrayBuffer 배열로 반환한다. */
        public JsObject getRemoteCertificates() {
            cacheCertificates();
            List<JsValue> result = new ArrayList<JsValue>();
            if (certificates != null) {
                for (byte[] der : certificates) { // 반환한 바이트를 바꿔도 인증서 스냅샷은 바뀌지 않는다.
                    result.add(TypedArrays.newArrayBuffer(api.realm(), der.clone()));
                }
            }
            return api.realm().newArray(result);
        }

        /** Updates events and retains the authenticated peer's public chain. / 이벤트를 갱신하고 인증된 피어의 공개 체인을 보존한다. */
        void refresh() {
            String state = getState();
            cacheCertificates();
            if (!reported.equals(state)) {
                reported = state;
                dispatchTrustedEvent(new Event("statechange", false, false));
                if ("failed".equals(state)) {
                    dispatchTrustedEvent(new Event("error", false, false));
                }
            }
        }

        /** Caches the chain when DTLS has completed authentication. / DTLS가 인증을 완료하면 인증서 체인을 보관한다. */
        private void cacheCertificates() {
            if (certificates == null && "connected".equals(getState())) {
                byte[][] chain = path.getRemoteCertificates();
                if (chain.length != 0) {
                    certificates = chain;
                }
            }
        }
    }

    /** Negotiated SCTP association carried by the route's DTLS transport. / 경로의 DTLS 전송 위에서 협상한 SCTP 연관. */
    public static final class Sctp extends EventTarget {
        /** Associated DTLS transport. / 연결된 DTLS 전송. */
        private final Dtls dtls;
        /** Underlying SCTP association. / 내부 SCTP 연관. */
        private final RtcDataTransport data;
        /** Last reported WebRTC state. / 마지막으로 알린 WebRTC 상태. */
        private String reported = "connecting";
        /** Negotiated channel limit, retained once observed. / 확인한 뒤 유지하는 협상 채널 한도. */
        private Integer channels;

        /** Creates a view of the negotiated data association. / 협상한 데이터 연관의 인터페이스를 만든다. */
        Sctp(Dtls dtls, RtcDataTransport data) {
            this.dtls = dtls;
            this.data = data;
        }

        /** Gets the enclosing DTLS transport. / 상위 DTLS 전송을 반환한다. */
        public Dtls getTransport() { return dtls; }

        /** Gets the SCTP association state in WebRTC terms. / WebRTC 기준의 SCTP 연관 상태를 반환한다. */
        public String getState() {
            SctpAssociation.State state = data.getState();
            if (state == SctpAssociation.State.ESTABLISHED) {
                return "connected";
            }
            return state == SctpAssociation.State.FAILED || state == SctpAssociation.State.CLOSED ? "closed" : "connecting";
        }

        /** Gets the maximum outgoing message size in bytes. / 최대 송신 메시지 크기를 바이트 단위로 반환한다. */
        public double getMaxMessageSize() { return data.getSendLimit(); }

        /** Gets the negotiated channel count after establishment. / 연관이 설정된 뒤 협상한 채널 수를 반환한다. */
        public Integer getMaxChannels() {
            if (channels == null) {
                channels = data.getMaxChannels();
            }
            return channels;
        }

        /** Fires an event when the association transitions. / 연관 상태가 바뀌면 이벤트를 발행한다. */
        void refresh() {
            String state = getState();
            getMaxChannels();
            if (!reported.equals(state)) {
                reported = state;
                dispatchTrustedEvent(new Event("statechange", false, false));
            }
        }
    }
}
