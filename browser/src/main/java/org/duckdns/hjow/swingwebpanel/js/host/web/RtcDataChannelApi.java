package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.dom.MessageEvent;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.HostObject;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.RtcDataChannels;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.RtcDataChannels.Notification;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.RtcDataTransport;

/** Window bindings for SCTP data channels owned by a peer. / 피어가 소유하는 SCTP 데이터 채널의 Window 바인딩. */
final class RtcDataChannelApi {
    /** The owning web realm and document scheduler. / 소유 웹 렐름과 문서 스케줄러. */
    private final WebApis api;

    /** Creates the channel interface installer. / 채널 인터페이스 설치자를 만든다.
     * @param api Web API services / Web API 서비스 */
    RtcDataChannelApi(WebApis api) {
        this.api = api;
    }

    /** Installs the branded event, interface and send overload. / 브랜드 이벤트·인터페이스와 send 오버로드를 설치한다. */
    void install() {
        DomBridge bridge = api.bridge();
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Selects the RTC wrapper for a Java target. / Java 대상의 RTC 래퍼를 고른다.
             * @param target Java event or target / Java 이벤트 또는 대상
             * @return matching interface name or null / 대응 인터페이스 이름 또는 null */
            public String classify(Object target) {
                if (target instanceof Channel) {
                    return "RTCDataChannel";
                }
                return target instanceof ChannelEvent ? "RTCDataChannelEvent" : null;
            }
        });
        installChannelEvent(bridge);
        JsObject channel = bridge.defineInterface("RTCDataChannel", "EventTarget", Channel.class, new String[] {
                "a:id", "a:label", "a:protocol", "a:ordered", "a:negotiated", "a:readyState", "a:maxPacketLifeTime",
                "a:maxRetransmits", "a:bufferedAmount", "a:bufferedAmountLowThreshold=", "a:binaryType=", "m:close()" }).getPrototype();
        bridge.getEventHandlers().define(channel, Channel.class, new String[] {
                "open", "message", "error", "closing", "close", "bufferedamountlow" });
        Natives.method(api.realm(), channel, "send", 1, this, "send");
    }

    /** Installs the event constructor with its required channel member. / 필수 channel 멤버를 받는 이벤트 생성자를 설치한다.
     * @param bridge Web interface and wrapper support / Web 인터페이스와 래퍼 지원 */
    private void installChannelEvent(final DomBridge bridge) {
        final JsObject prototype = bridge.defineInterface("RTCDataChannelEvent", "Event", ChannelEvent.class,
                new String[] { "a:channel" }).getPrototype();
        JsRealm realm = api.realm();
        NativeFunction constructor = new NativeFunction(realm, realm.getFunctionPrototype(), "RTCDataChannelEvent", 2,
                new NativeFunction.Call() {
                    /** Requires construction. / 생성자 호출을 요구한다. */
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        throw JsException.typeError("RTCDataChannelEvent must be constructed with new");
                    }
                }, new NativeFunction.Construct() {
                    /** Creates an untrusted event with an existing channel. / 기존 채널을 포함하는 스크립트 이벤트를 만든다. */
                    public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                        Natives.requireArgs(args, 2, "constructor", "RTCDataChannelEvent");
                        String type = Ops.toString(args[0]);
                        if (!(args[1] instanceof JsObject)) {
                            throw JsException.typeError("RTCDataChannelEventInit is required");
                        }
                        JsObject init = (JsObject) args[1];
                        boolean bubbles = Ops.toBoolean(init.get("bubbles"));
                        boolean cancelable = Ops.toBoolean(init.get("cancelable"));
                        boolean composed = Ops.toBoolean(init.get("composed"));
                        ChannelEvent event = new ChannelEvent(type, brand(init.get("channel")), bubbles, cancelable);
                        event.setComposed(composed);
                        HostObject wrapped = bridge.wrap(event);
                        wrapped.setPrototypeOf(Ops.getPrototypeFromConstructor(r, newTarget, prototype));
                        return wrapped;
                    }
                });
        bridge.setConstructor("RTCDataChannelEvent", constructor);
    }

    /** Converts and queues one JavaScript user message. / 자바스크립트 사용자 메시지 하나를 변환해 예약한다.
     * @param self channel receiver / 채널 수신 객체
     * @param args required DOMString, Blob or BufferSource / 필수 DOMString, Blob 또는 BufferSource
     * @return undefined / undefined */
    JsValue send(JsValue self, JsValue[] args) {
        Channel channel = brand(self);
        Natives.requireArgs(args, 1, "send", "RTCDataChannel");
        if (!"open".equals(channel.ready)) {
            throw api.domError("InvalidStateError", "The data channel is not open");
        }
        JsValue value = args[0];
        byte[] bytes = null;
        int max = channel.owner.transport.getSendLimit();
        if (value instanceof BlobApi.BlobObject) {
            BlobApi.BlobObject blob = (BlobApi.BlobObject) value;
            if (blob.size() > max) {
                throw JsException.typeError("Data channel message exceeds the negotiated size");
            }
            try {
                bytes = blob.readBytes();
            } catch (IOException error) {
                throw api.domError("NotReadableError", error.getMessage());
            }
        } else {
            ArrayBufferObject buffer = TypedArrays.bufferOf(value);
            if (buffer != null) {
                TypedArrays.ByteView data = TypedArrays.bytesOf(value);
                if (data == null) {
                    throw JsException.typeError("RTCDataChannel requires an attached non-shared buffer");
                }
                if (data.length > max) {
                    throw JsException.typeError("Data channel message exceeds the negotiated size");
                }
                bytes = TypedArrays.copyBytes(value);
            }
        }
        RtcDataChannels owner = channel.owner.channels;
        boolean accepted;
        try {
            if (bytes != null) {
                accepted = owner.send(channel.nativeChannel, bytes);
            } else {
                accepted = owner.send(channel.nativeChannel, Natives.usv(value));
            }
        } catch (IllegalArgumentException tooLarge) {
            throw JsException.typeError("Data channel message exceeds the negotiated size");
        } catch (IllegalStateException closed) {
            throw api.domError("InvalidStateError", closed.getMessage());
        }
        if (!accepted) {
            throw api.domError("OperationError", "The data channel send buffer is full");
        }
        channel.buffered = owner.bufferedAmount(channel.nativeChannel);
        return Js.UNDEFINED;
    }

    /** Checks the RTCDataChannel brand. / RTCDataChannel 브랜드를 검사한다.
     * @param value receiver / 수신 객체
     * @return branded Java channel / 브랜드가 있는 Java 채널 */
    private static Channel brand(JsValue value) {
        Object target = value instanceof HostObject ? ((HostObject) value).getTarget() : null;
        if (!(target instanceof Channel)) {
            throw JsException.typeError("Illegal invocation");
        }
        return (Channel) target;
    }

    /** Coordinates the data channels and notifications of one document peer. / 문서 피어 한 개의 데이터 채널과 통지를 조정한다. */
    static final class Controller {
        /** Owning API and document scheduling services. / 소유 API와 문서 스케줄링 서비스. */
        private final WebApis api;
        /** Peer target receiving remote channel events. / 원격 채널 이벤트를 받는 피어 대상. */
        private final EventTarget peer;
        /** Channel requests preceding SCTP negotiation. / SCTP 협상 전의 채널 요청. */
        private final List<Channel> pending = new ArrayList<Channel>();
        /** Stable browser wrapper for each transport channel. / 전송 채널마다 유지하는 고정 브라우저 래퍼. */
        private final Map<RtcDataChannels.Channel, Channel> wrappers = new IdentityHashMap<RtcDataChannels.Channel, Channel>();
        /** The negotiated data path or null before selection. / 협상한 데이터 경로 또는 선택 전에는 null. */
        private RtcDataTransport transport;
        /** DCEP processing state once a data path is selected. / 데이터 경로 선택 후의 DCEP 처리 상태. */
        private RtcDataChannels channels;
        /** Whether peer closure has stopped all future notifications. / 피어 닫힘으로 이후 통지를 그만두었는지 여부. */
        private boolean closed;

        /** Creates a controller with no negotiated route. / 협상 경로 없는 제어기를 만든다.
         * @param api owning web realm / 소유 웹 렐름
         * @param peer peer receiving channel events / 채널 이벤트를 받는 피어 */
        Controller(WebApis api, EventTarget peer) {
            this.api = api;
            this.peer = peer;
        }

        /** Allocates a DOM channel that may wait for the first offer. / 첫 제안을 기다릴 수 있는 DOM 채널을 할당한다.
         * @param label channel label / 채널 이름
         * @param protocol application subprotocol / 응용 하위 프로토콜
         * @param ordered whether messages use stream ordering / 메시지가 스트림 순서를 사용하는지 여부
         * @param negotiated whether channel parameters are exchanged externally / 외부에서 채널 매개변수를 교환하는지 여부
         * @param id explicit stream ID or minus one / 지정 스트림 ID 또는 -1
         * @param lifetime optional lifetime in milliseconds or minus one / 밀리초 단위 선택 수명 또는 -1
         * @param retransmits optional retry limit or minus one / 선택 재시도 한도 또는 -1
         * @return branded RTCDataChannel wrapper / 브랜드가 있는 RTCDataChannel 래퍼 */
        JsValue create(String label, String protocol, boolean ordered, boolean negotiated, int id, int lifetime, int retransmits) {
            if (closed) {
                throw api.domError("InvalidStateError", "The peer is closed");
            }
            if (id >= 0) {
                // 미협상 또는 이미 연결된 채널에서 중복 예약한 스트림 ID를 검사한다.
                for (Channel existing : activeChannels()) {
                    if (!"closed".equals(existing.ready) && existing.channelId() == id) {
                        throw api.domError("OperationError", "Data channel ID is already in use");
                    }
                }
            }
            Channel channel = new Channel(this, label, protocol, ordered, negotiated, id, lifetime, retransmits);
            if (channels == null) {
                pending.add(channel);
            } else {
                try {
                    attach(channel);
                } catch (IllegalArgumentException invalid) {
                    throw api.domError("OperationError", invalid.getMessage());
                } catch (IllegalStateException unavailable) {
                    throw api.domError("InvalidStateError", unavailable.getMessage());
                }
            }
            return api.bridge().wrap(channel);
        }

        /** Updates DCEP state and queues each notification on the document. / DCEP 상태를 갱신하고 각 통지를 문서에 예약한다.
         * @param selected negotiated SCTP transport, or null / 협상한 SCTP 전송 또는 null */
        void update(RtcDataTransport selected) {
            if (closed) {
                return;
            }
            if (transport != null && transport != selected) {
                retire();
            }
            if (selected == null) {
                return;
            }
            if (channels == null) {
                transport = selected;
                channels = new RtcDataChannels(selected);
                // 시그널링 이전의 요청을 스크립트가 만든 순서로 전송에 붙인다.
                for (Channel channel : pending) {
                    try {
                        attach(channel);
                    } catch (IllegalArgumentException invalid) {
                        queue(channel, "error", null);
                        queue(channel, "close", null);
                    } catch (IllegalStateException unavailable) {
                        queue(channel, "error", null);
                        queue(channel, "close", null);
                    }
                }
                pending.clear();
            }
            try {
                List<Notification> events = channels.update(System.nanoTime() / 1000000L);
                // DCEP의 알림과 메시지를 그대로 문서 큐의 별도 작업으로 옮긴다.
                for (Notification event : events) {
                    RtcDataChannels.Channel target = event.getChannel();
                    Channel channel = wrappers.get(target);
                    if (channel == null) {
                        channel = new Channel(this, target.getLabel(), target.getProtocol(), target.isOrdered(),
                                target.isNegotiated(), target.getId(), (int) Math.min(65535, target.getLifetime()),
                                (int) Math.min(65535, target.getRetransmits()));
                        channel.nativeChannel = target;
                        wrappers.put(target, channel);
                    }
                    queue(channel, event.getType(), event.getPayload());
                }
                // 최초 송신으로 낮은 임계값을 통과한 채널에 통지한다.
                for (Channel channel : wrappers.values()) {
                    int buffered = channels.bufferedAmount(channel.nativeChannel);
                    if (channel.buffered > channel.threshold && buffered <= channel.threshold) {
                        queue(channel, "bufferedamountlow", null);
                    }
                    channel.buffered = buffered;
                }
            } catch (IOException lost) {
                transport.transportClosed();
                end();
            }
        }

        /** Closes channels whose SCTP association left the selected generation. / 선택 세대에서 교체된 SCTP 연관의 채널을 닫는다. */
        private void retire() {
            // 교체 시 열린 채널마다 종료를 예약하고 이전 전송의 래퍼 연결을 해제한다.
            for (Channel channel : wrappers.values()) {
                if (!"closed".equals(channel.ready)) {
                    channel.ready = "closing";
                    queue(channel, "close", null);
                }
            }
            wrappers.clear();
            channels = null;
            transport = null;
        }

        /** Marks all channels closed when the peer is closed. / 피어가 닫힐 때 모든 채널을 닫힘으로 바꾼다. */
        void end() {
            if (closed) {
                return;
            }
            closed = true;
            // 도착한 통지가 남아 있어도 피어가 닫힌 뒤 상태를 다시 변경하지 않는다.
            for (Channel channel : activeChannels()) {
                channel.ready = "closed";
            }
            pending.clear();
            wrappers.clear();
        }

        /** Returns a snapshot of all channels created by this peer. / 피어가 만든 모든 채널의 스냅샷을 반환한다.
         * @return local requests and bound channel wrappers / 로컬 요청 및 연결된 채널 래퍼 */
        private List<Channel> activeChannels() {
            List<Channel> result = new ArrayList<Channel>(pending);
            result.addAll(wrappers.values());
            return result;
        }

        /** Moves a local DOM request into the DCEP manager. / 로컬 DOM 요청을 DCEP 관리자에 옮긴다.
         * @param channel local DOM channel / 로컬 DOM 채널 */
        private void attach(Channel channel) {
            channel.nativeChannel = channels.open(channel.label, channel.protocol, channel.ordered, channel.negotiated,
                    channel.requestedId, channel.lifetime, channel.retransmits);
            wrappers.put(channel.nativeChannel, channel);
        }

        /** Begins closing one channel, including unbound local requests. / 연결이 없는 로컬 요청을 포함해 채널 하나의 닫힘을 시작한다.
         * @param channel closing DOM channel / 닫는 DOM 채널 */
        void close(Channel channel) {
            if ("closing".equals(channel.ready) || "closed".equals(channel.ready)) {
                return;
            }
            channel.ready = "closing";
            if (channel.nativeChannel == null) {
                pending.remove(channel);
                queue(channel, "closing", null);
                queue(channel, "close", null);
            } else {
                channels.close(channel.nativeChannel);
            }
        }

        /** Schedules a notification with its event-specific snapshot. / 이벤트별 값과 함께 통지를 예약한다.
         * @param channel destination channel / 대상 채널
         * @param type notification type / 통지 유형
         * @param data message payload or null / 메시지 페이로드 또는 null */
        private void queue(final Channel channel, final String type, final Object data) {
            api.postLater(new Runnable() {
                /** Applies readyState and dispatches the trusted DOM event. / readyState를 적용하고 신뢰 DOM 이벤트를 전달한다. */
                public void run() {
                    if (!closed) {
                        dispatch(channel, type, data);
                    }
                }
            }, 0);
        }

        /** Applies one DCEP notification in the document task. / 문서 작업에서 DCEP 통지 하나를 적용한다.
         * @param channel destination DOM channel / 대상 DOM 채널
         * @param type event name / 이벤트 이름
         * @param data message payload or null / 메시지 페이로드 또는 null */
        private void dispatch(Channel channel, String type, Object data) {
            if ("datachannel".equals(type)) {
                channel.ready = "open";
                peer.dispatchTrustedEvent(new ChannelEvent(type, channel));
                return;
            }
            if ("open".equals(type)) {
                if (!"connecting".equals(channel.ready) && !"open".equals(channel.ready)) {
                    return;
                }
                channel.ready = "open";
            } else if ("closing".equals(type)) {
                channel.ready = "closing";
            } else if ("close".equals(type)) {
                channel.ready = "closed";
                if (channel.nativeChannel != null) {
                    wrappers.remove(channel.nativeChannel);
                }
            } else if ("message".equals(type)) {
                if ("open".equals(channel.ready)) {
                    MessageEvent event = new MessageEvent(type, false, false);
                    event.setContent(toMessageValue(channel, data), "", "", null, null);
                    channel.dispatchTrustedEvent(event);
                }
                return;
            } else if ("bufferedamountlow".equals(type) && !"open".equals(channel.ready)) {
                return;
            }
            channel.dispatchTrustedEvent(new Event(type, false, false));
        }

        /** Creates a matching DOM text, Blob or ArrayBuffer message. / 대응 DOM 문자열, Blob 또는 ArrayBuffer 메시지를 만든다.
         * @param channel destination channel / 대상 채널
         * @param data SCTP message payload / SCTP 메시지 페이로드
         * @return script message value / 스크립트 메시지 값 */
        private JsValue toMessageValue(Channel channel, Object data) {
            if (data instanceof String) {
                return Js.str((String) data);
            }
            byte[] bytes = (byte[]) data;
            return "blob".equals(channel.binaryType) ? api.blobs.newBlob(bytes, "") : TypedArrays.newArrayBuffer(api.realm(), bytes);
        }
    }

    /** Script-visible channel and its standard attributes. / 스크립트에 보이는 채널과 표준 속성. */
    public static final class Channel extends EventTarget {
        /** Document peer channel controller. / 문서 피어 채널 제어기. */
        private final Controller owner;
        /** Channel label. / 채널 이름. */
        private final String label;
        /** Application protocol. / 응용 프로토콜. */
        private final String protocol;
        /** Whether application messages are ordered. / 응용 메시지의 순서 유지 여부. */
        private final boolean ordered;
        /** Whether opening is negotiated externally. / 개설이 외부에서 협상됐는지 여부. */
        private final boolean negotiated;
        /** Explicit requested stream ID, or minus one. / 명시적으로 요청한 스트림 ID, 없으면 -1. */
        private final int requestedId;
        /** Partial reliability lifetime in milliseconds, or minus one. / 밀리초 단위 부분 신뢰 수명, 지정하지 않았으면 -1. */
        private final int lifetime;
        /** Partial reliability retry limit, or minus one. / 부분 신뢰 재시도 한도, 지정하지 않았으면 -1. */
        private final int retransmits;
        /** Assigned DCEP channel, absent before the transport is selected. / 할당한 DCEP 채널, 전송 선택 전에는 없음. */
        private RtcDataChannels.Channel nativeChannel;
        /** Current observable readyState. / 현재 조회할 수 있는 readyState. */
        private String ready = "connecting";
        /** Requested representation for binary messages. / 수신 바이너리 메시지의 표현 방식. */
        private String binaryType = "blob";
        /** Application bytes pending their first send. / 최초 송신을 기다리는 응용 바이트. */
        private int buffered;
        /** Threshold for bufferedamountlow. / bufferedamountlow의 임계값. */
        private long threshold;

        /** Captures a local channel request or remote channel metadata. / 로컬 채널 요청 또는 원격 채널 메타데이터를 확보한다.
         * @param owner owning controller / 소유 제어기
         * @param label channel label / 채널 이름
         * @param protocol application subprotocol / 응용 하위 프로토콜
         * @param ordered whether messages are ordered / 메시지 순서 유지 여부
         * @param negotiated whether opened out of band / 외부 협상으로 열었는지 여부
         * @param id requested or assigned stream ID / 요청했거나 할당한 스트림 ID
         * @param lifetime optional lifetime in milliseconds or minus one / 밀리초 단위 선택 수명 또는 -1
         * @param retransmits optional retry limit or minus one / 선택 재시도 한도 또는 -1 */
        private Channel(Controller owner, String label, String protocol, boolean ordered, boolean negotiated, int id,
                int lifetime, int retransmits) {
            this.owner = owner;
            this.label = label;
            this.protocol = protocol;
            this.ordered = ordered;
            this.negotiated = negotiated;
            this.requestedId = id;
            this.lifetime = lifetime;
            this.retransmits = retransmits;
        }

        /** Returns the stream ID when available. / 사용할 수 있는 스트림 ID를 반환한다.
         * @return stream ID or null / 스트림 ID 또는 null */
        public JsValue getId() {
            int id = channelId();
            return id < 0 ? Js.NULL : Js.num(id);
        }

        /** Returns the numeric stream ID or the pending sentinel. / 숫자 스트림 ID 또는 미할당 표지를 반환한다.
         * @return stream ID or minus one / 스트림 ID 또는 -1 */
        private int channelId() {
            return nativeChannel == null ? requestedId : nativeChannel.getId();
        }

        /** Returns the channel label. / 채널 이름을 반환한다.
         * @return label / 이름 */
        public String getLabel() {
            return label;
        }

        /** Returns the application protocol. / 응용 프로토콜을 반환한다.
         * @return protocol / 프로토콜 */
        public String getProtocol() {
            return protocol;
        }

        /** Returns whether messaging is ordered. / 메시지 순서를 유지하는지 반환한다.
         * @return true for ordered delivery / 순차 전달이면 true */
        public boolean getOrdered() {
            return ordered;
        }

        /** Returns whether opening was negotiated externally. / 개설을 외부에서 협상했는지 반환한다.
         * @return true for externally negotiated channels / 외부에서 협상한 채널이면 true */
        public boolean getNegotiated() {
            return negotiated;
        }

        /** Returns the DOM state name. / DOM 상태 이름을 반환한다.
         * @return ready state / 준비 상태 */
        public String getReadyState() {
            return ready;
        }

        /** Returns the optional message lifetime. / 지정한 메시지 수명을 반환한다.
         * @return lifetime in milliseconds or null / 밀리초 단위 수명 또는 null */
        public JsValue getMaxPacketLifeTime() {
            return lifetime < 0 ? Js.NULL : Js.num(lifetime);
        }

        /** Returns the optional retransmission limit. / 지정한 재전송 한도를 반환한다.
         * @return maximum retries or null / 최대 재시도 횟수 또는 null */
        public JsValue getMaxRetransmits() {
            return retransmits < 0 ? Js.NULL : Js.num(retransmits);
        }

        /** Returns bytes awaiting their first transmission. / 최초 송신을 기다리는 바이트 수를 반환한다.
         * @return buffered application bytes / 대기 응용 바이트 수 */
        public int getBufferedAmount() {
            return buffered;
        }

        /** Returns the low-buffer event threshold. / 버퍼 감소 이벤트의 임계값을 반환한다.
         * @return threshold byte count / 임계 바이트 수 */
        public double getBufferedAmountLowThreshold() {
            return threshold;
        }

        /** Sets the threshold after unsigned-long conversion. / 부호 없는 long 변환으로 임계값을 설정한다.
         * @param value desired threshold / 원하는 임계값 */
        public void setBufferedAmountLowThreshold(double value) {
            threshold = Ops.toUint32(value);
        }

        /** Gets the receiver's binary representation. / 수신 바이너리의 표현 방식을 반환한다.
         * @return blob or arraybuffer / blob 또는 arraybuffer */
        public String getBinaryType() {
            return binaryType;
        }

        /** Sets the receiver's binary representation. / 수신 바이너리의 표현 방식을 설정한다.
         * @param value blob or arraybuffer / blob 또는 arraybuffer */
        public void setBinaryType(String value) {
            if (!"blob".equals(value) && !"arraybuffer".equals(value)) {
                throw JsException.typeError("Invalid RTCDataChannel binaryType");
            }
            binaryType = value;
        }

        /** Starts graceful closure of the channel. / 채널의 정상 종료를 시작한다. */
        public void close() {
            owner.close(this);
        }
    }

    /** A branded event carrying a remotely opened channel. / 원격 채널을 운반하는 브랜드 이벤트. */
    public static final class ChannelEvent extends Event {
        /** Newly opened channel. / 새로 열린 채널. */
        private final Channel channel;

        /** Creates the data channel event. / 데이터 채널 이벤트를 만든다.
         * @param type event type / 이벤트 유형
         * @param channel channel carrying the peer's SCTP stream / 상대 SCTP 스트림을 운반하는 채널 */
        ChannelEvent(String type, Channel channel) {
            this(type, channel, false, false);
        }

        /** Creates an event with explicit initialization flags. / 명시 초기화 플래그로 이벤트를 만든다.
         * @param type event type / 이벤트 유형
         * @param channel attached channel / 첨부 채널
         * @param bubbles whether it bubbles / 버블 여부
         * @param cancelable whether it is cancelable / 취소 가능 여부 */
        private ChannelEvent(String type, Channel channel, boolean bubbles, boolean cancelable) {
            super(type, bubbles, cancelable);
            this.channel = channel;
        }

        /** Returns the channel attached to the event. / 이벤트에 담긴 채널을 반환한다.
         * @return data channel / 데이터 채널 */
        public Channel getChannel() {
            return channel;
        }
    }
}
