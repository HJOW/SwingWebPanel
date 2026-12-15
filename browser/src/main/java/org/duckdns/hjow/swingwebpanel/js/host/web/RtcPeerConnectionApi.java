package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventListener;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.DomExceptionObjects;
import org.duckdns.hjow.swingwebpanel.js.dom.HostObject;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoEncoder;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceHostConnection;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcAudioPacketizer;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcCertificateIdentity;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcMsid;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.G711Payload;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunServer;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnServer;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnServerCredentials;

/** Installs the document peer connection interface and the negotiated video receiver. / 문서 피어 연결 인터페이스와 협상 영상 수신기를 설치한다. */
final class RtcPeerConnectionApi {
    /** Maximum number of server inputs from a single peer configuration. / 피어 구성 하나가 입력할 수 있는 최대 서버 항목 수. */
    private static final int MAX_ICE_SERVERS = 8;
    /** Owning document's task and cleanup services. / 소유 문서의 작업·정리 서비스. */
    private final PageScripts page;
    /** Realm, stream and event wrapper services. / 렐름·스트림·이벤트 래퍼 서비스. */
    private final WebApis api;
    /** Certificate factory and selection policy for this Window. / 이 Window의 인증서 팩터리와 선택 정책. */
    private final RtcCertificateApi certificates;

    /** Captures the document on which the peers are created. / 피어를 만드는 문서를 확보한다.
     * @param page active page scripts / 활성 페이지 스크립트
     * @param api installed Window bindings / 설치한 Window 바인딩 */
    RtcPeerConnectionApi(PageScripts page, WebApis api) {
        this.page = page;
        this.api = api;
        certificates = new RtcCertificateApi(page, api);
    }

    /** Installs the peer and the video receive event interfaces. / 피어 및 비디오 수신 이벤트 인터페이스를 설치한다. */
    void install() {
        new RtcDataChannelApi(api).install();
        final DomBridge bridge = api.bridge();
        RtcTransportApi.install(bridge);
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Chooses the interface of a document RTC target. / 문서 RTC 대상의 인터페이스를 고른다.
             * @param target Java DOM object / Java DOM 객체
             * @return interface name or null / 인터페이스 이름 또는 null */
            public String classify(Object target) {
                if (target instanceof Peer) {
                    return "RTCPeerConnection";
                }
                if (target instanceof Receiver) {
                    return "RTCRtpReceiver";
                }
                if (target instanceof Sender) {
                    return "RTCRtpSender";
                }
                if (target instanceof Transceiver) {
                    return "RTCRtpTransceiver";
                }
                return target instanceof TrackEvent ? "RTCTrackEvent" : null;
            }
        });
        bridge.defineInterface("RTCRtpReceiver", null, Receiver.class, new String[] { "a:track", "a:transport" });
        bridge.defineInterface("RTCRtpSender", null, Sender.class, new String[] { "a:track", "a:transport" });
        bridge.defineInterface("RTCRtpTransceiver", null, Transceiver.class, new String[] {
                "a:mid", "a:sender", "a:receiver", "a:direction=", "a:currentDirection", "a:stopped", "m:stop()" });
        bridge.defineInterface("RTCTrackEvent", "Event", TrackEvent.class, new String[] {
                "a:receiver", "a:track", "a:streams", "a:transceiver" });
        final JsObject peer = bridge.defineInterface("RTCPeerConnection", "EventTarget", Peer.class, new String[] {
                "a:signalingState", "a:connectionState", "a:iceConnectionState", "a:iceGatheringState",
                "a:canTrickleIceCandidates", "a:sctp",
                "a:localDescription", "a:remoteDescription", "a:currentLocalDescription", "a:currentRemoteDescription",
                "a:pendingLocalDescription", "a:pendingRemoteDescription", "m:close()", "m:restartIce()",
                "m:getReceivers()", "m:getSenders()", "m:getTransceivers()" }).getPrototype();
        bridge.getEventHandlers().define(peer, Peer.class, new String[] {
                "signalingstatechange", "connectionstatechange", "iceconnectionstatechange", "icegatheringstatechange", "icecandidate", "track",
                "datachannel", "negotiationneeded" });
        JsRealm realm = api.realm();
        Natives.method(realm, peer, "createOffer", 0, this, "createOffer");
        Natives.method(realm, peer, "createAnswer", 0, this, "createAnswer");
        Natives.method(realm, peer, "createDataChannel", 1, this, "createDataChannel");
        Natives.method(realm, peer, "addTrack", 1, this, "addTrack");
        Natives.method(realm, peer, "addTransceiver", 1, this, "addTransceiver");
        Natives.method(realm, peer, "addIceCandidate", 0, this, "addIceCandidate");
        Natives.method(realm, peer, "setLocalDescription", 0, this, "setLocalDescription");
        Natives.method(realm, peer, "setRemoteDescription", 1, this, "setRemoteDescription");
        NativeFunction constructor = new NativeFunction(realm, realm.getFunctionPrototype(), "RTCPeerConnection", 0, new NativeFunction.Call() {
            /** Requires a constructor call. / 생성자 호출을 요구한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("RTCPeerConnection must be constructed with new");
            }
        }, new NativeFunction.Construct() {
            /** Opens the locally owned connection and returns its branded wrapper. / 로컬 소유 연결을 열고 브랜드가 있는 래퍼를 반환한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                IceConfiguration settings = configuration(Js.arg(args, 0));
                JsObject prototype = Ops.getPrototypeFromConstructor(r, newTarget, peer);
                HostObject wrapper = bridge.wrap(new Peer(page, api, openTransport(settings)));
                wrapper.setPrototypeOf(prototype);
                return wrapper;
            }
        });
        bridge.setConstructor("RTCPeerConnection", constructor);
        certificates.install(constructor);
    }

    /** Captures configuration before allocating the transport. / 전송을 할당하기 전에 구성을 확보한다.
     * @param value optional RTCConfiguration dictionary / 선택 RTCConfiguration 사전
     * @return parsed servers and transport policy / 해석한 서버와 전송 정책 */
    private IceConfiguration configuration(JsValue value) {
        JsObject config = dictionary(value);
        IceConfiguration parsed = new IceConfiguration();
        if (config == null) {
            return parsed;
        }
        parsed.certificate = certificates.configuration(config.get("certificates"));
        JsValue servers = config.get("iceServers");
        if (!servers.isUndefined()) {
            IteratorRecord iterator = IteratorRecord.from(api.realm(), servers);
            try {
                int remaining = MAX_ICE_SERVERS;
                int entries = 0;
                JsValue entry;
                while ((entry = iterator.stepValue()) != null) { // 서버 사전마다 하나 이상의 URI를 읽는다.
                    if (++entries > MAX_ICE_SERVERS) {
                        throw error("OperationError", "Too many ICE server entries");
                    }
                    remaining = addServers(parsed, dictionary(entry), remaining);
                }
            } catch (JsException e) {
                iterator.closeOnError();
                throw e;
            }
        }
        JsValue policy = config.get("iceTransportPolicy");
        if (!policy.isUndefined()) {
            String mode = Ops.toString(policy);
            if (!"relay".equals(mode) && !"all".equals(mode)) {
                throw JsException.typeError("Unknown ICE transport policy");
            }
            parsed.relayOnly = "relay".equals(mode);
        }
        return parsed;
    }

    /** Reads the URL union of one ICE server dictionary. / ICE 서버 사전 하나의 URL 합집합을 읽는다.
     * @param parsed ordered server configuration / 순서 있는 서버 구성
     * @param server optional server dictionary / 선택 서버 사전
     * @param remaining maximum accepted URI inputs / 받아들일 수 있는 URI 입력 수
     * @return remaining input budget / 남은 입력 수 */
    private int addServers(IceConfiguration parsed, JsObject server, int remaining) {
        JsValue password = server == null ? Js.UNDEFINED : server.get("credential");
        String credential = password.isUndefined() ? null : Ops.toString(password);
        JsValue urls = server == null ? Js.UNDEFINED : server.get("urls");
        if (urls.isUndefined()) {
            throw JsException.typeError("RTCIceServer.urls is required");
        }
        JsValue identity = server.get("username");
        String username = identity.isUndefined() ? null : Ops.toString(identity);
        if (!(urls instanceof JsObject)) {
            addServer(parsed, urls, remaining, username, credential);
            return remaining - 1;
        }
        IteratorRecord iterator = IteratorRecord.from(api.realm(), urls);
        int initial = remaining;
        try {
            JsValue url;
            while ((url = iterator.stepValue()) != null) { // URI 순서를 유지하고 같은 사전의 자격 증명을 적용한다.
                addServer(parsed, url, remaining--, username, credential);
            }
        } catch (JsException e) {
            iterator.closeOnError();
            throw e;
        }
        if (remaining == initial) {
            throw error("SyntaxError", "An ICE server requires a URL");
        }
        return remaining;
    }

    /** Parses one ICE server URL without network access. / 네트워크 접근 없이 ICE 서버 URL 하나를 해석한다.
     * @param parsed ordered server configuration / 순서 있는 서버 구성
     * @param value URI input / URI 입력
     * @param remaining current input budget / 현재 남은 입력 수
     * @param username optional TURN username / 선택 TURN 사용자 이름
     * @param credential optional TURN password / 선택 TURN 비밀번호 */
    private void addServer(IceConfiguration parsed, JsValue value, int remaining, String username, String credential) {
        if (remaining <= 0) {
            throw error("OperationError", "Too many ICE server URLs");
        }
        String uri = Natives.usv(value);
        if (uri.regionMatches(true, 0, "turn:", 0, 5) || uri.regionMatches(true, 0, "turns:", 0, 6)) {
            addTurnServer(parsed.turnServers, uri, username, credential);
            return;
        }
        if (uri.regionMatches(true, 0, "stuns:", 0, 6)) {
            throw error("NotSupportedError", "STUN over TLS is unavailable");
        }
        try {
            parsed.stunServers.add(StunServer.parse(uri));
        } catch (IllegalArgumentException e) {
            throw error("SyntaxError", e.getMessage());
        }
    }

    /** Checks a TURN URI and its password authentication fields. / TURN URI와 비밀번호 인증 필드를 검사한다.
     * @param servers ordered relay alternatives / 순서 있는 릴레이 대체 서버
     * @param uri TURN URI / TURN URI 값
     * @param username optional TURN username / 선택 TURN 사용자 이름
     * @param credential optional TURN password / 선택 TURN 비밀번호 */
    private void addTurnServer(List<TurnServerCredentials> servers, String uri, String username, String credential) {
        int queryStart = uri.indexOf('?');
        // WebRTC 구성에서 허용한 두 전송 매개변수만 받는다.
        if (queryStart >= 0 && !"?transport=udp".equals(uri.substring(queryStart))
                && !"?transport=tcp".equals(uri.substring(queryStart))) {
            throw error("SyntaxError", "Invalid TURN transport parameter");
        }
        TurnServer server;
        try {
            server = TurnServer.parse(uri);
        } catch (UnsupportedOperationException e) {
            throw error("NotSupportedError", e.getMessage());
        } catch (IllegalArgumentException e) {
            throw error("SyntaxError", e.getMessage());
        }
        try {
            servers.add(new TurnServerCredentials(server, username, credential));
        } catch (IllegalArgumentException e) {
            throw error("InvalidAccessError", e.getMessage());
        }
    }

    /** Collects server configuration before socket allocation. / 소켓을 할당하기 전에 서버 구성을 수집한다. */
    private static final class IceConfiguration {
        /** Distinct STUN endpoints in input order. / 입력 순서의 중복 없는 STUN 끝점. */
        private final Set<StunServer> stunServers = new LinkedHashSet<StunServer>();
        /** TURN alternatives with their credentials in input order. / 입력 순서의 자격 증명을 포함한 TURN 대체 서버. */
        private final List<TurnServerCredentials> turnServers = new ArrayList<TurnServerCredentials>();
        /** Whether the configuration restricts connections to TURN. / 구성이 TURN 연결만 허용하는지 여부. */
        private boolean relayOnly;
        /** Application-chosen DTLS signing identity or null for the default. / 앱이 고른 DTLS 서명 식별자. 기본값을 사용하면 null. */
        private RtcCertificateIdentity certificate;
    }

    /** Allocates local UDP and DTLS state. / 로컬 UDP 및 DTLS 상태를 할당한다.
     * @param settings configured ICE servers and policy / 설정한 ICE 서버와 정책
     * @return new peer transport / 새 피어 전송 */
    private RtcHostTransport openTransport(IceConfiguration settings) {
        if (!RtcHostTransport.isDtlsAvailable()) {
            throw error("NotSupportedError", "The optional TLS module is required by WebRTC");
        }
        try {
            return new RtcHostTransport(localAddress(), new SecureRandom(), new ArrayList<StunServer>(settings.stunServers),
                    settings.turnServers, settings.relayOnly, settings.certificate);
        } catch (IOException failure) {
            throw error("OperationError", failure.getMessage());
        }
    }

    /** Finds a usable local IPv4 host candidate without making a network request. / 외부 네트워크 요청 없이 사용할 수 있는 로컬 IPv4 호스트 후보를 찾는다.
     * @return local address for the host candidate / 호스트 후보의 로컬 주소
     * @throws IOException when local interfaces cannot be read / 로컬 인터페이스를 읽을 수 없을 때 */
    private static InetAddress localAddress() throws IOException {
        Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
        while (interfaces != null && interfaces.hasMoreElements()) { // 하나의 활성 호스트 인터페이스를 고른다.
            NetworkInterface network = interfaces.nextElement();
            if (!network.isUp() || network.isLoopback() || network.isVirtual()) {
                continue;
            }
            Enumeration<InetAddress> addresses = network.getInetAddresses();
            while (addresses.hasMoreElements()) { // 현재 ICE 경로에 맞는 숫자 IPv4 주소만 사용한다.
                InetAddress address = addresses.nextElement();
                if (address instanceof Inet4Address && !address.isAnyLocalAddress() && !address.isLinkLocalAddress()
                        && !address.isLoopbackAddress() && !address.isMulticastAddress()) {
                    return address;
                }
            }
        }
        return InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
    }

    /** Queues an SDP offer and optionally requests the receive-only video section. / SDP 제안을 예약하고 선택적으로 영상 수신 전용 섹션을 요청한다.
     * @param self peer receiver / 피어 수신 객체
     * @param args optional offer options / 선택 제안 옵션
     * @return offer Promise / 제안 프라미스 */
    JsValue createOffer(JsValue self, JsValue[] args) {
        Peer peer = peer(self);
        JsObject options = dictionary(Js.arg(args, 0));
        boolean restart = false;
        if (options != null && peer.tasks.getState() != State.CLOSED) {
            try {
                restart = Ops.toBoolean(options.get("iceRestart"));
                if (Ops.toBoolean(options.get("offerToReceiveVideo"))) {
                    peer.tasks.requestVideo();
                }
                if (Ops.toBoolean(options.get("offerToReceiveAudio"))) {
                    peer.tasks.requestAudio();
                }
            } catch (JsException error) {
                return Promises.rejected(api.realm(), error.getValue(api.realm()));
            }
        }
        return peer.tasks.createDescription(Type.OFFER, restart);
    }

    /** Adds a capture track to the next media negotiation. / 다음 미디어 협상에 캡처 트랙을 추가한다.
     * @param self peer receiver / 피어 수신 객체
     * @param args track and optionally associated streams / 트랙과 선택 연결 스트림
     * @return branded sender / 브랜드가 있는 송신기 */
    JsValue addTrack(JsValue self, JsValue[] args) {
        Peer target = peer(self);
        Natives.requireArgs(args, 1, "addTrack", "RTCPeerConnection");
        MediaStreamApi.Track track = MediaStreamApi.track(args[0]);
        List<String> streamIds = new ArrayList<String>(args.length - 1);
        for (int i = 1; i < args.length; i++) { // 선택 스트림 인수에도 MediaStream 객체 브랜드를 적용한다.
            streamIds.add(streamId(args[i]));
        }
        if (target.tasks.getState() == State.CLOSED || !"live".equals(track.getReadyState())) {
            throw error("InvalidStateError", "The peer or track is closed");
        }
        boolean audio = "audio".equals(track.getKind());
        Sender existing = target.sender(audio);
        if (existing != null && existing.track == track) {
            throw error("InvalidAccessError", "This peer already sends the track");
        }
        Transceiver transceiver = target.transceiver(track.getKind());
        if (existing != null && existing.track != null || transceiver == null && target.tasks.currentDescription(false) != null) {
            throw error("NotSupportedError", "The peer accepts one local capture track per kind before its initial negotiation");
        }
        Sender sender = existing == null ? new Sender(api, audio) : existing;
        attachTrack(target, sender, track, streamIds);
        if (existing == null) {
            target.senders.add(sender);
            target.localTransceivers.put(track.getKind(), target.localTransceiver(track.getKind(), sender, "sendrecv"));
        } else if ("recvonly".equals(transceiver.direction)) {
            transceiver.setDirection("sendrecv");
        } else if ("inactive".equals(transceiver.direction)) {
            transceiver.setDirection("sendonly");
        }
        target.mediaChanged();
        return api.bridge().wrap(sender);
    }

    /** Creates a local transceiver from a media kind or captured track. / 미디어 종류나 캡처 트랙으로 로컬 트랜시버를 만든다. */
    JsValue addTransceiver(JsValue self, JsValue[] args) {
        Peer target = peer(self);
        Natives.requireArgs(args, 1, "addTransceiver", "RTCPeerConnection");
        if (target.tasks.getState() == State.CLOSED) {
            throw error("InvalidStateError", "The peer is closed");
        }
        JsValue value = args[0];
        MediaStreamApi.Track track = value instanceof JsString ? null : MediaStreamApi.track(value);
        String kind = track == null ? Ops.toString(value) : track.getKind();
        boolean audio = "audio".equals(kind);
        if (!audio && !"video".equals(kind)) {
            throw JsException.typeError("Expected audio, video or a MediaStreamTrack");
        }
        if (!audio && !(page.getEnvironment().getVideoProvider() instanceof LiveVideoProvider)) {
            throw error("NotSupportedError", "Enable the optional video module for a video transceiver");
        }
        if (target.sender(audio) != null || target.incoming.containsKey(kind)) {
            throw error("NotSupportedError", "The peer supports one transceiver of each media kind");
        }
        JsObject options = dictionary(Js.arg(args, 1));
        JsValue configuredDirection = options == null ? Js.UNDEFINED : options.get("direction");
        String direction = configuredDirection == Js.UNDEFINED ? "sendrecv" : checkedDirection(Ops.toString(configuredDirection));
        List<String> streams = new ArrayList<String>();
        if (options != null) {
            readTransceiverInit(options, streams);
        }
        Sender sender = new Sender(api, audio);
        if (track != null) {
            if (!"live".equals(track.getReadyState())) {
                throw error("InvalidStateError", "The track has ended");
            }
            attachTrack(target, sender, track, streams);
        }
        Transceiver transceiver = target.localTransceiver(kind, sender, direction);
        target.senders.add(sender);
        target.localTransceivers.put(kind, transceiver);
        target.tasks.setTransceiverDirection(audio, direction);
        target.mediaChanged();
        return api.bridge().wrap(transceiver);
    }

    /** Reads stream associations and rejects unsupported encoding overrides. / 스트림 연결을 읽고 미지원 인코딩 설정을 거부한다. */
    private void readTransceiverInit(JsObject options, List<String> streams) {
        JsValue values = options.get("streams");
        if (values != Js.UNDEFINED) {
            IteratorRecord iterator = IteratorRecord.from(api.realm(), values);
            try {
                JsValue next;
                while ((next = iterator.stepValue()) != null) { // 연결할 스트림마다 브랜드를 확인하고 SDP ID를 기록한다.
                    streams.add(streamId(next));
                }
            } catch (JsException invalid) {
                iterator.closeOnError();
                throw invalid;
            }
        }
        JsValue encodings = options.get("sendEncodings");
        if (encodings != Js.UNDEFINED) {
            IteratorRecord iterator = IteratorRecord.from(api.realm(), encodings);
            if (iterator.stepValue() != null) {
                iterator.closeOnError();
                throw error("NotSupportedError", "Configurable RTP encodings are unavailable");
            }
        }
    }

    /** Converts an associated MediaStream wrapper to its public ID. / 연결할 MediaStream 래퍼를 공개 ID로 변환한다. */
    private static String streamId(JsValue value) {
        MediaStreamApi.Stream stream = MediaStreamApi.unwrap(value);
        if (stream == null) {
            throw JsException.typeError("An associated MediaStream is required");
        }
        return stream.getId();
    }

    /** Checks a script-provided RTP direction. / 스크립트가 제공한 RTP 방향을 검사한다. */
    private static String checkedDirection(String direction) {
        if (!"sendrecv".equals(direction) && !"recvonly".equals(direction) && !"sendonly".equals(direction)
                && !"inactive".equals(direction)) {
            throw JsException.typeError("Unknown transceiver direction");
        }
        return direction;
    }

    /** Attaches a supported local capture track and its stream information. / 지원하는 로컬 캡처 트랙과 스트림 정보를 연결한다. */
    private void attachTrack(Peer target, Sender sender, MediaStreamApi.Track track, List<String> streamIds) {
        CaptureFeed capture = track.localCapture();
        if (capture == null) {
            throw error("NotSupportedError", "This peer sends local capture tracks");
        }
        VideoProvider provider = page.getEnvironment().getVideoProvider();
        LiveVideoEncoder encoder = null;
        if (sender.audio) {
            if (!RtcAudioPacketizer.supports(capture.audioFormat)) {
                throw error("NotSupportedError", "The capture is not supported PCM audio");
            }
        } else if (provider instanceof LiveVideoEncoder) {
            encoder = (LiveVideoEncoder) provider;
        } else {
            throw error("NotSupportedError", "Enable the optional video encoder to send VP8");
        }
        try {
            sender.attach(track, capture, encoder);
            target.tasks.setSender(sender.audio, new RtcMsid(track.getId(), streamIds));
        } catch (IllegalStateException unavailable) {
            throw error("InvalidStateError", unavailable.getMessage());
        }
    }

    /** Queues an SDP answer to the pending remote offer. / 대기 중인 원격 제안에 대한 SDP 응답을 예약한다.
     * @param self peer receiver / 피어 수신 객체
     * @param args optional answer options / 선택 응답 옵션
     * @return answer Promise / 응답 프라미스 */
    JsValue createAnswer(JsValue self, JsValue[] args) {
        Peer peer = peer(self);
        dictionary(Js.arg(args, 0));
        return peer.tasks.createDescription(Type.ANSWER);
    }

    /** Captures an ICE candidate and queues it with pending signaling operations. / ICE 후보를 확보하고 대기 시그널링 작업과 함께 예약한다.
     * @param self peer receiver / 피어 수신 객체
     * @param args optional candidate dictionary or completion / 선택 후보 사전 또는 완료
     * @return completion promise / 완료 프라미스 */
    JsValue addIceCandidate(JsValue self, JsValue[] args) {
        Peer peer = peer(self);
        try {
            JsObject fields = RtcIceCandidateApi.readInit(Js.arg(args, 0));
            String text = Ops.toString(fields.get("candidate"));
            JsValue id = fields.get("sdpMid");
            JsValue number = fields.get("sdpMLineIndex");
            JsValue fragment = fields.get("usernameFragment");
            if (text.length() != 0 && id == Js.NULL && number == Js.NULL) {
                throw JsException.typeError("ICE candidate requires sdpMid or sdpMLineIndex");
            }
            return peer.tasks.addCandidate(new RtcSignalingTasks.CandidateInput(text, id == Js.NULL ? null : Ops.toString(id),
                    number == Js.NULL ? null : Integer.valueOf(Ops.toUint16(number)), fragment == Js.NULL ? null : Ops.toString(fragment)));
        } catch (JsException invalid) {
            return Promises.rejected(api.realm(), invalid.getValue(api.realm()));
        }
    }

    /** Creates a reliable data channel in the document's peer. / 문서 피어에서 신뢰 데이터 채널을 만든다.
     * @param self peer receiver / 피어 수신 객체
     * @param args channel label and optional RTCDataChannelInit / 채널 이름과 선택 RTCDataChannelInit
     * @return new RTCDataChannel / 새 RTCDataChannel */
    JsValue createDataChannel(JsValue self, JsValue[] args) {
        Peer peer = peer(self);
        Natives.requireArgs(args, 1, "createDataChannel", "RTCPeerConnection");
        String label = Natives.usv(args[0]);
        JsObject options = dictionary(Js.arg(args, 1));
        String protocol = "";
        boolean ordered = true;
        boolean negotiated = false;
        int id = -1;
        int lifetime = -1;
        int retransmits = -1;
        if (options != null) {
            JsValue selected = options.get("id");
            id = selected.isUndefined() ? -1 : Ops.toUint16(selected);
            JsValue life = options.get("maxPacketLifeTime");
            lifetime = life.isUndefined() ? -1 : Ops.toUint16(life);
            JsValue retries = options.get("maxRetransmits");
            retransmits = retries.isUndefined() ? -1 : Ops.toUint16(retries);
            negotiated = Ops.toBoolean(options.get("negotiated"));
            JsValue order = options.get("ordered");
            ordered = order.isUndefined() || Ops.toBoolean(order);
            JsValue specifiedProtocol = options.get("protocol");
            protocol = specifiedProtocol.isUndefined() ? "" : Natives.usv(specifiedProtocol);
        }
        if (Encodings.utf8(label).length > 65535 || Encodings.utf8(protocol).length > 65535) {
            throw JsException.typeError("The channel label or protocol exceeds 65535 UTF-8 bytes");
        }
        if (id == 65535 || (negotiated && id < 0)) {
            throw JsException.typeError("A negotiated channel requires a stream ID below 65535");
        }
        if (peer.tasks.getState() == State.CLOSED) {
            throw error("InvalidStateError", "The peer is closed");
        }
        if (lifetime >= 0 && retransmits >= 0) {
            throw JsException.typeError("maxPacketLifeTime and maxRetransmits cannot both be set");
        }
        if (peer.tasks.currentDescription(false) != null && peer.tasks.getTransport().getDataTransport() == null) {
            throw error("NotSupportedError", "The selected description has no data transport");
        }
        JsValue channel = peer.data.create(label, protocol, ordered, negotiated, id, lifetime, retransmits);
        peer.queueNegotiation();
        return channel;
    }

    /** Applies a generated local description on the document's operations chain. / 문서 작업 체인에서 생성한 로컬 설명을 적용한다.
     * @param self peer receiver / 피어 수신 객체
     * @param args optional local description / 선택 로컬 설명
     * @return result Promise / 결과 프라미스 */
    JsValue setLocalDescription(JsValue self, JsValue[] args) {
        return setDescription(peer(self), false, Js.arg(args, 0));
    }

    /** Queues a parsed remote description on the document's operations chain. / 문서 작업 체인에 원격 설명을 예약한다.
     * @param self peer receiver / 피어 수신 객체
     * @param args required remote description / 필수 원격 설명
     * @return result Promise / 결과 프라미스 */
    JsValue setRemoteDescription(JsValue self, JsValue[] args) {
        return setDescription(peer(self), true, Js.arg(args, 0));
    }

    /** Captures Web IDL input once before queuing the signaling operation. / 시그널링 작업을 예약하기 전에 Web IDL 입력을 한 번만 확보한다.
     * @param peer target connection / 대상 연결
     * @param remote whether the description is remote / 원격 설명 여부
     * @param value supplied description dictionary / 입력한 설명 사전
     * @return operation Promise / 작업 프라미스 */
    private JsValue setDescription(Peer peer, boolean remote, JsValue value) {
        JsObject init = dictionary(value);
        JsValue sdp = init == null ? Js.UNDEFINED : init.get("sdp");
        String text = sdp == Js.UNDEFINED ? "" : Ops.toString(sdp);
        JsValue type = init == null ? Js.UNDEFINED : init.get("type");
        Type descriptionType = (type == Js.UNDEFINED && !remote) ? null : RtcSessionDescriptionApi.descriptionType(type);
        return peer.tasks.setDescription(remote, descriptionType, text);
    }

    /** Converts optional dictionary input without accepting primitive alternatives. / 원시값을 받지 않고 선택 사전 입력을 변환한다.
     * @param value possible dictionary / 사전으로 사용할 값
     * @return dictionary object or null / 사전 객체 또는 null */
    private static JsObject dictionary(JsValue value) {
        if (value.isNullOrUndefined()) {
            return null;
        }
        if (!(value instanceof JsObject)) {
            throw JsException.typeError("A WebRTC dictionary is required");
        }
        return (JsObject) value;
    }

    /** Checks the brand of a peer method receiver. / 피어 메서드 수신 객체의 브랜드를 검사한다.
     * @param value JavaScript method receiver / JavaScript 메서드 수신 객체
     * @return native connection / 네이티브 연결 */
    private static Peer peer(JsValue value) {
        Object target = value instanceof HostObject ? ((HostObject) value).getTarget() : null;
        if (!(target instanceof Peer)) {
            throw JsException.typeError("Illegal invocation");
        }
        return (Peer) target;
    }

    /** Creates an exception in the Window's realm. / Window 렐름의 예외를 만든다.
     * @param name DOMException name / DOMException 이름
     * @param detail reason / 사유
     * @return thrown script exception / 스크립트에서 던지는 예외 */
    private JsException error(String name, String detail) {
        return new JsException(DomExceptionObjects.create(api.realm(), name, detail));
    }

    /** A local capture track with its protected sending route. / 보호 송신 경로가 있는 로컬 캡처 트랙. */
    public static final class Sender implements WebRequestSource.Call, RtcAudioPacketizer.Consumer, CaptureFeed.VideoConsumer {
        /** Silence sent in the underlying clock when the track is disabled. / 트랙이 비활성이면 같은 시계에 보내는 무음. */
        private static final short[] SILENCE = new short[G711Payload.DEFAULT_SAMPLES];
        /** Page services that track the capture subscription. / 캡처 구독을 추적하는 페이지 서비스. */
        private final WebApis api;
        /** Whether the sender belongs to an audio media section. / 이 송신기가 오디오 미디어 섹션에 속하는지 여부. */
        private final boolean audio;
        /** Captured media track. / 캡처 미디어 트랙. */
        private volatile MediaStreamApi.Track track;
        /** Device source of that track. / 트랙의 장치 출처. */
        private CaptureFeed capture;
        /** Optional VP8 encoder for a video sender. / 비디오 송신기의 선택 VP8 인코더. */
        private LiveVideoEncoder encoder;
        /** Last black frame for a disabled camera, confined to its worker. / 카메라를 끈 경우 최근 검정 화면. 해당 작업자에서만 접근한다. */
        private byte[] blackFrame;
        /** Source width of the cached black frame. / 보관한 검정 화면의 출처 너비. */
        private int blackWidth;
        /** Source height of the cached black frame. / 보관한 검정 화면의 출처 높이. */
        private int blackHeight;
        /** Authenticated sending route visible to the capture thread. / 캡처 스레드에서 볼 수 있는 인증 송신 경로. */
        private volatile RtcHostTransport route;
        /** Negotiated DTLS transport exposed to the document. / 문서에 노출하는 협상 DTLS 전송. */
        private RtcTransportApi.Dtls transport;

        /** Creates an idle sender for the chosen media kind. / 선택한 미디어 종류의 대기 송신기를 만든다.
         * @param api owning Window APIs / 소유 Window API
         * @param audio audio sender when true / true이면 오디오 송신기 */
        Sender(WebApis api, boolean audio) {
            this.api = api;
            this.audio = audio;
        }

        /** Attaches the sender to the captured source and page cancellation. / 송신기를 캡처 출처와 페이지 취소에 연결한다.
         * @param track local media track / 로컬 미디어 트랙
         * @param capture verified capture source / 검증한 캡처 출처
         * @param encoder enabled VP8 encoder for cameras, null for microphones / 카메라에 활성 VP8 인코더. 마이크는 null */
        synchronized void attach(MediaStreamApi.Track track, CaptureFeed capture, LiveVideoEncoder encoder) {
            if (audio) {
                capture.subscribeAudio(this);
            } else {
                capture.subscribeVideo(this);
            }
            this.track = track;
            this.capture = capture;
            this.encoder = encoder;
            api.track(this);
        }

        /** Returns this sender's track. / 송신기의 트랙을 반환한다.
         * @return local track / 로컬 트랙 */
        public MediaStreamApi.Track getTrack() {
            return track;
        }

        /** Returns the DTLS transport after the corresponding media section is negotiated. / 대응 미디어 섹션을 협상한 뒤 DTLS 전송을 반환한다. */
        public RtcTransportApi.Dtls getTransport() {
            return transport;
        }

        /** Publishes the active protected path. / 활성 보호 경로를 게시한다.
         * @param link current peer generation / 현재 피어 세대 */
        synchronized void useRoute(RtcTransportApi.Link link) {
            RtcHostTransport path = link.path;
            String mid = audio ? path.getAudioMid() : path.getVideoMid();
            transport = mid == null ? null : link.dtls;
            boolean sends = audio ? path.canSendAudio() : path.canSendVideo();
            route = capture != null && sends && "connected".equals(path.getDtlsState()) ? path : null;
        }

        /** Sends a captured block after successful security negotiation. / 보안 협상이 성공한 뒤 캡처 블록을 보낸다.
         * @param samples newly captured PCM / 새 캡처 PCM */
        public void audioPacket(short[] samples) {
            RtcHostTransport current = route;
            if (current == null || !"live".equals(track.getReadyState())) {
                return;
            }
            try {
                current.sendAudio(track.isEnabled() ? samples : SILENCE);
            } catch (IOException unavailable) {
                // 경로 교체 또는 종료는 문서 작업에서 반영한다.
            }
        }

        /** Encodes and sends one picture on the camera worker. / 카메라 작업자에서 화면 하나를 부호화해 송신한다.
         * @param picture immutable capture output / 불변 캡처 출력
         * @param capturedAt monotonic capture time in nanoseconds / 나노초 단위 단조 캡처 시각 */
        public void videoFrame(BufferedImage picture, long capturedAt) {
            RtcHostTransport current = route;
            if (current == null || !"live".equals(track.getReadyState())) {
                return;
            }
            try {
                boolean enabled = track.isEnabled();
                byte[] encoded = encodePicture(picture, enabled);
                // 인코딩 중 권한 있는 트랙이 꺼지거나 닫혔으면 이전 화면을 송신하지 않는다.
                if (route == current && track.isEnabled() == enabled && "live".equals(track.getReadyState())) {
                    current.sendVideoFrame(encoded, capturedAt);
                }
            } catch (MediaException unavailable) {
                // 지원하지 않는 입력 크기라면 이 화면을 건너뛰고 다음 캡처를 기다린다.
            } catch (IOException unavailable) {
                // 경로 교체 또는 종료는 문서 작업에서 반영한다.
            }
        }

        /** Encodes the capture or a dimension-matched black picture. / 캡처나 같은 치수의 검정 화면을 부호화한다.
         * @param picture current input picture / 현재 입력 화면
         * @param enabled track enabled flag / 트랙 사용 플래그
         * @return encoded VP8 picture / 압축 VP8 화면
         * @throws MediaException when the size is outside the provider's limits / 치수가 공급자 한도를 벗어나면 */
        private byte[] encodePicture(BufferedImage picture, boolean enabled) throws MediaException {
            if (enabled) {
                return encoder.encodeVp8(picture);
            }
            int width = picture.getWidth();
            int height = picture.getHeight();
            if (blackFrame == null || blackWidth != width || blackHeight != height) {
                blackFrame = encoder.encodeVp8(new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY));
                blackWidth = width;
                blackHeight = height;
            }
            return blackFrame;
        }

        /** Removes the subscription without ending the track. / 트랙을 끝내지 않고 구독을 해제한다. */
        public synchronized void cancel() {
            route = null;
            if (capture != null) {
                capture.unsubscribeAudio(this);
                capture.unsubscribeVideo(this);
                capture = null;
            }
            api.untrack(this);
        }
    }

    /** Media receiver and its stable track. / 미디어 수신기와 고정 트랙. */
    public static final class Receiver {
        /** Received MediaStreamTrack. / 수신 MediaStreamTrack. */
        private final MediaStreamApi.Track track;
        /** Protected path for the negotiated receiver. / 협상 수신기의 보호 경로. */
        private RtcTransportApi.Dtls transport;

        /** Captures the stream's track. / 스트림의 트랙을 확보한다.
         * @param track received native track / 수신한 네이티브 트랙
         * @param transport negotiated DTLS path / 협상한 DTLS 경로 */
        Receiver(MediaStreamApi.Track track, RtcTransportApi.Dtls transport) {
            this.track = track;
            this.transport = transport;
        }

        /** Returns the native track of this receiver. / 이 수신기의 네이티브 트랙을 반환한다.
         * @return received track / 수신 트랙 */
        public MediaStreamApi.Track getTrack() {
            return track;
        }

        /** Returns the receiver's negotiated DTLS transport. / 수신기의 협상 DTLS 전송을 반환한다. */
        public RtcTransportApi.Dtls getTransport() {
            return transport;
        }
    }

    /** A persistent sender and receiver together with their requested and negotiated directions. / 송수신기 및 요청·협상 방향을 가진 트랜시버. */
    public static final class Transceiver {
        /** Owning peer connection. / 소유 피어 연결. */
        private final Peer owner;
        /** Media type of the transceiver. / 트랜시버의 미디어 종류. */
        private final String kind;
        /** Sender belonging to this transceiver. / 이 트랜시버의 송신기. */
        private final Sender sender;
        /** Negotiated media identifier. / 협상 미디어 식별자. */
        private String mid;
        /** Receiver belonging to this transceiver. / 이 트랜시버의 수신기. */
        private final Receiver receiver;
        /** Requested direction before the next negotiation. / 다음 협상 전까지 요청한 방향. */
        private String direction;
        /** Negotiated direction or null before selection. / 협상한 방향. 선택 전이면 null. */
        private String currentDirection;
        /** Whether the transceiver has been permanently stopped. / 트랜시버를 영구 중지했는지 여부. */
        private boolean stopped;
        /** Streams previously announced for the receiving track. / 이 수신 트랙에 대해 이전에 발표한 스트림. */
        private List<MediaStreamApi.Stream> receivedStreams = new ArrayList<MediaStreamApi.Stream>();

        /** Owns both halves of one media section. / 미디어 섹션 하나의 송수신 양쪽을 소유한다. */
        Transceiver(Peer owner, String kind, Sender sender, Receiver receiver, String direction) {
            this.owner = owner;
            this.kind = kind;
            this.sender = sender;
            this.receiver = receiver;
            this.direction = direction;
        }

        /** Returns the media identifier. / 미디어 식별자를 반환한다.
         * @return media MID / 미디어 MID */
        public String getMid() {
            return mid;
        }

        /** Returns the persistent sender. / 같은 송신기 객체를 반환한다. */
        public Sender getSender() {
            return sender;
        }

        /** Returns the track receiver. / 트랙 수신기를 반환한다.
         * @return receiver / 수신기 */
        public Receiver getReceiver() {
            return receiver;
        }

        /** Returns the configured direction. / 구성한 방향을 반환한다.
         * @return current media direction / 현재 미디어 방향 */
        public String getDirection() {
            return stopped ? "stopped" : direction;
        }

        /** Sets the requested direction and queues the next negotiation. / 요청 방향을 정하고 다음 협상을 예약한다. */
        public void setDirection(String value) {
            String next = checkedDirection(value);
            if (stopped || owner.tasks.getState() == State.CLOSED) {
                throw owner.api.domError("InvalidStateError", "The transceiver is stopped");
            }
            if (!direction.equals(next)) {
                direction = next;
                owner.tasks.setTransceiverDirection("audio".equals(kind), next);
                owner.mediaChanged();
            }
        }

        /** Returns the direction that SDP negotiated. / SDP가 협상한 방향을 반환한다.
         * @return negotiated media direction / 협상 미디어 방향 */
        public String getCurrentDirection() {
            return stopped ? null : currentDirection;
        }

        /** Returns the terminal stopped flag. / 영구 중지 표시를 반환한다. */
        public boolean isStopped() {
            return stopped;
        }

        /** Stops both directions without stopping the sender's application track. / 앱의 송신 트랙을 중단하지 않고 양쪽 방향을 멈춘다. */
        public void stop() {
            if (!stopped && owner.tasks.getState() != State.CLOSED) {
                stopped = true;
                sender.cancel();
                receiver.getTrack().stop();
                owner.tasks.setTransceiverDirection("audio".equals(kind), "inactive");
                owner.mediaChanged();
            }
        }

        /** Records the selected section identifier and actual negotiated direction. / 선택한 섹션의 식별자와 실제 협상 방향을 기록한다. */
        void negotiated(String mid, boolean sends, boolean receives) {
            if (mid != null) {
                this.mid = mid;
                currentDirection = sends ? receives ? "sendrecv" : "sendonly" : receives ? "recvonly" : "inactive";
                if (!receives) {
                    receiver.track.detachRemoteSource();
                }
            }
        }
    }

    /** Trusted event carrying the newly negotiated remote media track. / 새로 협상한 원격 미디어 트랙을 담은 신뢰 이벤트. */
    public static final class TrackEvent extends Event {
        /** Transceiver that received the track. / 트랙을 받은 트랜시버. */
        private final Transceiver transceiver;
        /** Script stream array delivered to all listeners. / 모든 리스너에 전달하는 스크립트 스트림 배열. */
        private final JsObject streams;

        /** Captures the received track information. / 수신 트랙 정보를 확보한다.
         * @param transceiver incoming video transceiver / 수신 비디오 트랜시버
         * @param streams array of streams for this track / 이 트랙의 스트림 배열 */
        TrackEvent(Transceiver transceiver, JsObject streams) {
            super("track", false, false);
            this.transceiver = transceiver;
            this.streams = streams;
        }

        /** Returns the receiver of the event's track. / 이벤트 트랙의 수신기를 반환한다.
         * @return receiver / 수신기 */
        public Receiver getReceiver() {
            return transceiver.receiver;
        }

        /** Returns the newly available video track. / 새로 사용할 수 있는 영상 트랙을 반환한다.
         * @return track / 트랙 */
        public MediaStreamApi.Track getTrack() {
            return getReceiver().track;
        }

        /** Returns the streams associated with the track. / 트랙과 연결된 스트림을 반환한다.
         * @return stream array / 스트림 배열 */
        public JsObject getStreams() {
            return streams;
        }

        /** Returns the negotiated video transceiver. / 협상 영상 트랜시버를 반환한다.
         * @return transceiver / 트랜시버 */
        public Transceiver getTransceiver() {
            return transceiver;
        }
    }

    /** One Window peer and its document-owned signaling operations. / Window의 피어 하나와 문서 소유 시그널링 작업. */
    public static final class Peer extends EventTarget implements RtcSignalingTasks.MediaReceiver {
        /** Owning web realm services. / 소유 웹 렐름 서비스. */
        private final WebApis api;
        /** Asynchronous description operations. / 비동기 설명 작업. */
        private final RtcSignalingTasks tasks;
        /** ICE candidates and completion notifications for the applied local SDP. / 적용한 로컬 SDP의 ICE 후보와 완료 통지. */
        private final RtcLocalCandidateEvents localCandidates;
        /** Document channel controller and event targets. / 문서 채널 제어기와 이벤트 대상. */
        private final RtcDataChannelApi.Controller data;
        /** Current generation's document transport views. / 현재 세대의 문서 전송 인터페이스. */
        private RtcTransportApi.Link transportViews;
        /** Coalesces negotiationneeded for initial channels and ICE restarts. / 초기 채널·ICE 재시작의 negotiationneeded를 모은다. */
        private boolean negotiationQueued;
        /** Media receivers after negotiation, keyed by kind across ICE restarts. / 협상 이후의 미디어 수신기. ICE 재시작을 넘어 종류를 색인으로 쓴다. */
        private final Map<String, Transceiver> incoming = new LinkedHashMap<String, Transceiver>();
        /** Application-requested transceivers in registration order. / 앱에서 요청한 트랜시버를 등록한 순서대로 보관한다. */
        private final Map<String, Transceiver> localTransceivers = new LinkedHashMap<String, Transceiver>();
        /** Shared remote streams keyed by their explicitly negotiated identities. / 명시적으로 협상한 식별자별 공용 원격 스트림. */
        private final Map<String, MediaStreamApi.Stream> remoteStreams = new LinkedHashMap<String, MediaStreamApi.Stream>();
        /** Local microphone and camera senders, in registration order. / 등록 순서의 로컬 마이크·카메라 송신기. */
        private final List<Sender> senders = new ArrayList<Sender>(2);
        /** Last ICE state reported to script. / 스크립트로 마지막 전달한 ICE 상태. */
        private String lastIce = "new";
        /** Last connection state reported to script. / 스크립트로 마지막 전달한 연결 상태. */
        private String lastConnection = "new";
        /** Last gathering state reported to script. / 스크립트로 마지막 전달한 후보 수집 상태. */
        private String lastGathering = "new";
        /** Scheduled status delivery, absent when the peer is not checking. / 검사 중이 아닐 때 없는 상태 전달 예약. */
        private Scheduler.Handle timer;
        /** Reads transport states only in a document task. / 문서 작업에서만 전송 상태를 읽는다. */
        private final Runnable monitor = new Runnable() {
            /** Updates event state and schedules the next check. / 이벤트 상태를 갱신하고 다음 검사를 예약한다. */
            public void run() {
                timer = null;
                updateStates();
            }
        };

        /** Owns a new transport and subscribes to the signaling chain. / 새 전송을 소유하고 시그널링 체인을 구독한다.
         * @param page document script owner / 문서 스크립트 소유자
         * @param api Window API services / Window API 서비스
         * @param transport local peer transport / 로컬 피어 전송 */
        Peer(PageScripts page, WebApis api, RtcHostTransport transport) {
            this.api = api;
            this.data = new RtcDataChannelApi.Controller(api, this);
            tasks = new RtcSignalingTasks(page, this, transport);
            transportViews = new RtcTransportApi.Link(api, transport);
            localCandidates = new RtcLocalCandidateEvents(api, this, tasks);
            tasks.setLocalReceiver(localCandidates);
            tasks.setMediaReceiver(this);
            addEventListener("signalingstatechange", new EventListener() {
                /** Starts observing status changes after signaling advances. / 시그널링이 진행한 뒤 상태 변경 관찰을 시작한다. */
                public void handleEvent(Event event) {
                    if (timer == null) {
                        timer = Peer.this.api.postLater(monitor, 0);
                    }
                    if (tasks.wantsIceRestart()) {
                        queueNegotiation();
                    }
                }
            });
        }

        /** Returns the peer's current signaling state. / 피어의 현재 시그널링 상태를 반환한다.
         * @return signaling state string / 시그널링 상태 문자열 */
        public String getSignalingState() {
            return tasks.getState().getValue();
        }

        /** Returns the state of the ICE route. / ICE 경로 상태를 반환한다.
         * @return lower-case ICE state / 소문자 ICE 상태 */
        public String getIceConnectionState() {
            return tasks.getTransport().getIceState().name().toLowerCase(Locale.US);
        }

        /** Reports the completion of initial host candidate gathering. / 초기 호스트 후보 수집 완료 여부를 알려 준다.
         * @return ice gathering state / ICE 수집 상태 */
        public String getIceGatheringState() {
            String state = tasks.candidateGatheringState();
            return state != null ? state : tasks.description(false) == null ? "new" : "complete";
        }

        /** Returns the current remote Trickle capability. / 현재 원격 Trickle 지원 여부를 반환한다.
         * @return nullable capability flag / nullable 지원 플래그 */
        public Boolean getCanTrickleIceCandidates() {
            return tasks.canTrickleRemoteCandidates();
        }

        /** Returns the negotiated SCTP association, if data was selected. / 데이터를 협상했다면 SCTP 연관을 반환한다. */
        public RtcTransportApi.Sctp getSctp() {
            return transportViews(tasks.applicationTransport()).sctp();
        }

        /** Keeps object identity for the same route and reports termination of the replaced route. /
         * 같은 경로의 객체 정체성을 지키며 대체된 경로의 종료를 알린다. */
        private RtcTransportApi.Link transportViews(RtcHostTransport path) {
            if (transportViews.path != path) {
                final RtcTransportApi.Link previous = transportViews;
                transportViews = new RtcTransportApi.Link(api, path);
                api.postLater(new Runnable() {
                    /** Publishes the replaced transport's final state. / 대체된 전송의 최종 상태를 게시한다. */
                    public void run() {
                        previous.refresh(null);
                    }
                }, 0);
            }
            return transportViews;
        }

        /** Combines ICE and DTLS into the overall peer state. / ICE와 DTLS를 종합한 피어 상태를 반환한다.
         * @return connection state string / 연결 상태 문자열 */
        public String getConnectionState() {
            RtcHostTransport transport = tasks.getTransport();
            IceHostConnection.State ice = transport.getIceState();
            if (ice == IceHostConnection.State.CLOSED) {
                return "closed";
            }
            if (ice == IceHostConnection.State.FAILED) {
                return "failed";
            }
            if (ice == IceHostConnection.State.NEW) {
                return "new";
            }
            String dtls = transport.getDtlsState();
            return "connected".equals(dtls) || "failed".equals(dtls) || "closed".equals(dtls) ? dtls : "connecting";
        }

        /** Returns the latest local description as a branded value. / 최근 로컬 설명을 브랜드가 있는 값으로 반환한다.
         * @return local description or JavaScript null / 로컬 설명 또는 JavaScript null */
        public JsValue getLocalDescription() {
            return api.rtcDescriptions.wrap(tasks.description(false));
        }

        /** Returns the latest remote description as a branded value. / 최근 원격 설명을 브랜드가 있는 값으로 반환한다.
         * @return remote description or JavaScript null / 원격 설명 또는 JavaScript null */
        public JsValue getRemoteDescription() {
            return api.rtcDescriptions.wrap(tasks.description(true));
        }

        /** Returns the last finalized local description. / 마지막 확정 로컬 설명을 반환한다.
         * @return finalized local description or null / 확정 로컬 설명 또는 null */
        public JsValue getCurrentLocalDescription() {
            return api.rtcDescriptions.wrap(tasks.currentDescription(false));
        }

        /** Returns the last finalized remote description. / 마지막 확정 원격 설명을 반환한다.
         * @return finalized remote description or null / 확정 원격 설명 또는 null */
        public JsValue getCurrentRemoteDescription() {
            return api.rtcDescriptions.wrap(tasks.currentDescription(true));
        }

        /** Returns the uncommitted local description. / 아직 확정하지 않은 로컬 설명을 반환한다.
         * @return pending local description or null / 대기 로컬 설명 또는 null */
        public JsValue getPendingLocalDescription() {
            return api.rtcDescriptions.wrap(tasks.pendingDescription(false));
        }

        /** Returns the uncommitted remote description. / 아직 확정하지 않은 원격 설명을 반환한다.
         * @return pending remote description or null / 대기 원격 설명 또는 null */
        public JsValue getPendingRemoteDescription() {
            return api.rtcDescriptions.wrap(tasks.pendingDescription(true));
        }

        /** Returns the negotiated receiver set. / 협상한 수신기 집합을 반환한다.
         * @return independent set snapshot / 독립 집합 스냅샷 */
        public JsObject getReceivers() {
            List<JsValue> values = new ArrayList<JsValue>(localTransceivers.size() + incoming.size());
            for (Transceiver transceiver : localTransceivers.values()) { // 협상 전에도 앱이 등록한 수신기를 반환한다.
                values.add(api.bridge().wrap(transceiver.receiver));
            }
            for (Map.Entry<String, Transceiver> item : incoming.entrySet()) { // 로컬 선언이 없는 원격 수신기도 반환한다.
                if (!localTransceivers.containsKey(item.getKey())) {
                    values.add(api.bridge().wrap(item.getValue().receiver));
                }
            }
            return api.realm().newArray(values);
        }

        /** Returns the registered local senders. / 등록한 로컬 송신기를 반환한다.
         * @return independent array / 독립 배열 */
        public JsObject getSenders() {
            List<JsValue> values = new ArrayList<JsValue>(senders.size());
            for (Sender sender : senders) { // 호출 순서의 안정된 송신기 래퍼를 복사한다.
                values.add(api.bridge().wrap(sender));
            }
            return api.realm().newArray(values);
        }

        /** Finds the configured sender of a track kind. / 트랙 종류에 해당하는 구성 송신기를 찾는다.
         * @param audio whether to look for the microphone / 마이크를 검색할지 여부
         * @return registered sender or null / 등록 송신기 또는 null */
        private Sender sender(boolean audio) {
            for (Sender current : senders) { // 종류별로 한 송신기만 등록한다.
                if (current.audio == audio) {
                    return current;
                }
            }
            return null;
        }

        /** Finds the transceiver configured or created by the current media section. / 현재 미디어 섹션이 구성하거나 생성한 트랜시버를 찾는다. */
        private Transceiver transceiver(String kind) {
            Transceiver configured = localTransceivers.get(kind);
            return configured == null ? incoming.get(kind) : configured;
        }

        /** Creates a stable muted receiver and its matching application sender. / 고정된 음소거 수신기와 대응 앱 송신기를 만든다. */
        private Transceiver localTransceiver(String kind, Sender sender, String direction) {
            Receiver receiver = new Receiver(new MediaStreamApi.Track(new MediaStreamApi.Source(api, kind)), null);
            return new Transceiver(this, kind, sender, receiver, direction);
        }

        /** Returns the receiving track to bind at the selected route. / 선택한 경로에 연결할 수신 트랙을 반환한다. */
        public MediaStreamApi.Track track(boolean audio) {
            Transceiver selected = transceiver(audio ? "audio" : "video");
            return selected == null || selected.stopped ? null : selected.receiver.track;
        }

        /** Returns the negotiated transceiver set. / 협상한 트랜시버 집합을 반환한다.
         * @return independent set snapshot / 독립 집합 스냅샷 */
        public JsObject getTransceivers() {
            List<JsValue> values = new ArrayList<JsValue>(localTransceivers.size() + incoming.size());
            for (Transceiver transceiver : localTransceivers.values()) { // 앱에서 명시한 트랜시버 객체는 협상 전에도 반환한다.
                values.add(api.bridge().wrap(transceiver));
            }
            for (Map.Entry<String, Transceiver> item : incoming.entrySet()) { // 같은 미디어의 로컬 선언이 없는 수신 트랜시버를 이어 붙인다.
                if (!localTransceivers.containsKey(item.getKey())) {
                    values.add(api.bridge().wrap(item.getValue()));
                }
            }
            return api.realm().newArray(values);
        }

        /** Closes the peer and cancels any scheduled state notifications. / 피어를 닫고 예약한 상태 통지를 취소한다. */
        public void close() {
            localCandidates.close();
            data.end();
            for (Sender sender : senders) { // 피어의 각 송신 구독을 입력과 독립적으로 해제한다.
                sender.cancel();
            }
            for (Transceiver transceiver : localTransceivers.values()) { // 아직 입력에 연결하지 않은 수신 트랙을 정리한다.
                if (!transceiver.receiver.track.hasRemoteSource()) {
                    transceiver.receiver.track.stop();
                }
            }
            tasks.close();
            final RtcTransportApi.Link closed = transportViews;
            api.postLater(new Runnable() {
                /** Publishes the protocol transitions caused by close. / 종료로 인해 바뀐 프로토콜 상태를 게시한다. */
                public void run() {
                    closed.refresh(null);
                }
            }, 0);
            if (timer != null) {
                timer.cancel();
                timer = null;
            }
        }

        /** Requests fresh ICE credentials in the next local offer. / 다음 로컬 제안에서 새 ICE 인증 정보를 요청한다. */
        public void restartIce() {
            if (tasks.getState() == State.CLOSED) {
                throw api.domError("InvalidStateError", "The peer is closed");
            }
            tasks.requestIceRestart();
            queueNegotiation();
        }

        /** Queues negotiationneeded when a new offer is still needed. / 새 제안이 필요하면 negotiationneeded를 예약한다. */
        private void queueNegotiation() {
            if (negotiationQueued || tasks.getState() != State.STABLE
                    || (!tasks.wantsIceRestart() && tasks.currentDescription(false) != null)) {
                return;
            }
            negotiationQueued = true;
            api.postLater(new Runnable() {
                /** Issues the event if the peer still needs an offer. / 피어에 제안이 아직 필요하면 이벤트를 발행한다. */
                public void run() {
                    negotiationQueued = false;
                    if (tasks.getState() == State.STABLE && (tasks.wantsIceRestart() || tasks.description(false) == null)) {
                        dispatchTrustedEvent(new Event("negotiationneeded", false, false));
                    }
                }
            }, 0);
        }

        /** Requests an updated media description, retaining the existing active route until replacement. /
         * 대체 경로가 준비될 때까지 기존 경로를 유지하며 미디어 설명 변경을 요청한다. */
        private void mediaChanged() {
            if (tasks.currentDescription(false) != null) {
                tasks.requestIceRestart();
            }
            queueNegotiation();
        }

        /** Publishes an authenticated path's negotiated track to the receiving document. / 인증 경로의 협상 트랙을 수신 문서에 게시한다.
         * @param stream incoming MediaStream / 수신 MediaStream */
        public void received(MediaStreamApi.Stream stream) {
            RtcHostTransport route = tasks.getTransport();
            MediaStreamApi.Track track = stream.firstTrack();
            String kind = track.getKind();
            boolean audio = "audio".equals(kind);
            Transceiver transceiver = transceiver(kind);
            if (transceiver != null && transceiver.stopped) {
                track.stop();
                return;
            }
            String mid = audio ? route.getAudioMid() : route.getVideoMid();
            boolean sends = audio ? route.canSendAudio() : route.canSendVideo();
            if (transceiver == null) { // 해당 미디어 종류의 트랜시버를 원격 설명에서 처음 생성한다.
                Sender sender = sender(audio);
                if (sender == null) {
                    sender = new Sender(api, audio);
                    senders.add(sender);
                }
                transceiver = new Transceiver(this, kind, sender, new Receiver(track, null), sends ? "sendrecv" : "recvonly");
            }
            Receiver receiver = transceiver.receiver;
            receiver.transport = transportViews(route).dtls;
            transceiver.negotiated(mid, sends, true);
            boolean first = incoming.put(kind, transceiver) == null;
            RtcMsid association = route.getRemoteMsid(audio);
            List<MediaStreamApi.Stream> currentStreams = new ArrayList<MediaStreamApi.Stream>();
            if (association == null) {
                currentStreams.add(stream); // MSID 없는 기존 피어는 트랙별 스트림을 계속 받는다.
            } else {
                for (String id : association.getStreams()) { // 같은 협상 식별자의 오디오와 비디오가 스트림 객체 하나를 공유한다.
                    MediaStreamApi.Stream shared = remoteStreams.get(id);
                    if (shared == null) {
                        shared = new MediaStreamApi.Stream(api.bridge(), api.realm(), id);
                        remoteStreams.put(id, shared);
                    }
                    shared.add(receiver.track);
                    currentStreams.add(shared);
                }
            }
            List<MediaStreamApi.Stream> lastStreams = transceiver.receivedStreams;
            transceiver.receivedStreams = currentStreams;
            for (MediaStreamApi.Stream old : lastStreams) { // 방향 재협상에서 교체된 스트림의 구성원만 정리한다.
                if (!currentStreams.contains(old)) {
                    old.remove(receiver.track);
                    if (old.firstTrack() == null && remoteStreams.get(old.getId()) == old) {
                        remoteStreams.remove(old.getId());
                    }
                }
            }
            if (!first && currentStreams.equals(lastStreams)) {
                return;
            }
            List<JsValue> values = new ArrayList<JsValue>(currentStreams.size());
            for (MediaStreamApi.Stream current : currentStreams) { // 트랙 이벤트의 스트림 래퍼를 같은 렐름에서 가져온다.
                values.add(api.bridge().wrap(current));
            }
            JsObject streams = api.realm().newArray(values);
            for (int i = 0; i < values.size(); i++) { // 여러 이벤트 청취자가 배열 항목을 바꾸지 못하도록 읽기 전용으로 만든다.
                streams.defineData(Integer.toString(i), values.get(i), false, true, false);
            }
            streams.defineData("length", Js.num(values.size()), false, false, false);
            streams.preventExtensions();
            dispatchTrustedEvent(new TrackEvent(transceiver, streams));
        }

        /** Delivers changed state names in a script task and checks again while the route is live. / 바뀐 상태를 스크립트 작업에 전달하고 경로가 살아 있는 동안 다시 확인한다. */
        private void updateStates() {
            if (tasks.getState() == State.CLOSED) {
                return;
            }
            tasks.refreshTransport();
            if (tasks.getState() == State.CLOSED) {
                return;
            }
            String gathering = getIceGatheringState();
            if (!lastGathering.equals(gathering)) {
                lastGathering = gathering;
                dispatchTrustedEvent(new Event("icegatheringstatechange", false, false));
            }
            String ice = getIceConnectionState();
            if (tasks.getState() != State.CLOSED && !lastIce.equals(ice)) {
                lastIce = ice;
                dispatchTrustedEvent(new Event("iceconnectionstatechange", false, false));
            }
            String connection = getConnectionState();
            if (tasks.getState() != State.CLOSED && !lastConnection.equals(connection)) {
                lastConnection = connection;
                dispatchTrustedEvent(new Event("connectionstatechange", false, false));
            }
            if (tasks.getState() != State.CLOSED) {
                RtcHostTransport active = tasks.applicationTransport();
                RtcTransportApi.Link views = transportViews(active);
                data.update(active.getDataTransport());
                for (Sender sender : senders) { // 송신기마다 동일 인증 경로의 자기 종류를 사용한다.
                    sender.useRoute(views);
                }
                for (Transceiver transceiver : new ArrayList<Transceiver>(localTransceivers.values())) { // 방향 이벤트 중 등록 변경에 대비해 복사본을 사용한다.
                    boolean audio = "audio".equals(transceiver.kind);
                    String mid = audio ? active.getAudioMid() : active.getVideoMid();
                    if (mid != null) {
                        transceiver.receiver.transport = views.dtls;
                    }
                    transceiver.negotiated(mid,
                            audio ? active.canSendAudio() : active.canSendVideo(), audio ? active.canReceiveAudio() : active.canReceiveVideo());
                }
                for (Transceiver transceiver : new ArrayList<Transceiver>(incoming.values())) { // 원격 설명으로 처음 만든 수신기의 방향도 갱신한다.
                    if (!localTransceivers.containsKey(transceiver.kind)) {
                        boolean audio = "audio".equals(transceiver.kind);
                        transceiver.negotiated(audio ? active.getAudioMid() : active.getVideoMid(),
                                audio ? active.canSendAudio() : active.canSendVideo(), audio ? active.canReceiveAudio() : active.canReceiveVideo());
                    }
                }
                views.refresh(active == tasks.getTransport() ? gathering : null);
            }
            if (tasks.getState() != State.CLOSED && ("connecting".equals(connection) || "connected".equals(connection))) {
                timer = api.postLater(monitor, tasks.applicationTransport().getDataTransport() == null ? 100 : 25);
            }
        }
    }
}
