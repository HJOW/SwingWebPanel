package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.HostObject;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Display;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Input;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoProvider;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcLiveAudio;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcLiveVideo;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcMsid;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.G711Payload;

/** Provides Window's received video tracks and MediaStream track sets. / Window에 수신 영상 트랙과 MediaStream 트랙 집합을 제공한다. */
public final class MediaStreamApi {
    /** Supplies the document realm, bridge and owner-thread queue. / 문서 렐름, 연결과 소유 스레드 큐를 제공한다. */
    private final WebApis api;
    /** Stable video track and stream for each live incoming peer. / 수신 피어별 고정 영상 트랙과 스트림. */
    private final WeakHashMap<RtcHostTransport, Stream> incomingVideo = new WeakHashMap<RtcHostTransport, Stream>();
    /** Stable audio track and stream even when the peer carries video as well. / 피어가 영상도 전송할 때의 독립 고정 오디오 트랙과 스트림. */
    private final WeakHashMap<RtcHostTransport, Stream> incomingAudio = new WeakHashMap<RtcHostTransport, Stream>();

    /** Captures the document API services. / 문서 API 서비스를 확보한다.
     * @param api installed Window APIs / 설치한 Window API */
    MediaStreamApi(WebApis api) {
        this.api = api;
    }

    /** Installs the stream and track interfaces only on Window. / Window에만 스트림·트랙 인터페이스를 설치한다. */
    void install() {
        final DomBridge bridge = api.bridge();
        JsRealm realm = api.realm();
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Chooses the script interface of each media stream target. / 각 미디어 스트림 대상의 스크립트 인터페이스를 고른다.
             * @param target Java DOM target / Java DOM 대상
             * @return interface name or null / 인터페이스 이름 또는 null */
            public String classify(Object target) {
                if (target instanceof Stream) {
                    return "MediaStream";
                }
                return target instanceof Track ? "MediaStreamTrack" : null;
            }
        });
        JsObject track = bridge.defineInterface("MediaStreamTrack", "EventTarget", Track.class, new String[] {
                "a:id", "a:kind", "a:label", "a:enabled=", "a:muted", "a:readyState", "m:stop()", "m:clone()@cloneTrack",
                "m:getSettings()" }).getPrototype();
        bridge.getEventHandlers().define(track, Track.class, new String[] { "mute", "unmute", "ended" });
        final JsObject stream = bridge.defineInterface("MediaStream", "EventTarget", Stream.class, new String[] {
                "a:id", "a:active", "m:getTrackById(String)", "m:getTracks()", "m:getVideoTracks()", "m:getAudioTracks()",
                "m:clone()@cloneStream" }).getPrototype();
        bridge.getEventHandlers().define(stream, Stream.class, new String[] { "addtrack", "removetrack" });
        Natives.method(realm, stream, "addTrack", 1, this, "addTrack");
        Natives.method(realm, stream, "removeTrack", 1, this, "removeTrack");
        NativeFunction constructor = new NativeFunction(realm, realm.getFunctionPrototype(), "MediaStream", 0,
                new NativeFunction.Call() {
                    /** Requires a constructor call. / 생성자 호출을 요구한다. */
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        throw JsException.typeError("MediaStream must be constructed with new");
                    }
                }, new NativeFunction.Construct() {
                    /** Builds a stream from an existing stream or a sequence of tracks. / 기존 스트림이나 트랙 열에서 스트림을 만든다. */
                    public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                        HostObject result = bridge.wrap(create(Js.arg(args, 0)));
                        result.setPrototypeOf(Ops.getPrototypeFromConstructor(r, newTarget, stream));
                        return result;
                    }
                });
        bridge.setConstructor("MediaStream", constructor);
    }

    /** Creates a stream from its optional Web IDL constructor input. / 선택 Web IDL 생성자 입력에서 스트림을 만든다.
     * @param input undefined, stream or sequence of tracks / undefined, 스트림 또는 트랙 열
     * @return a stream with independent membership / 독립 구성원 집합이 있는 스트림 */
    private Stream create(JsValue input) {
        Stream stream = new Stream(api.bridge(), api.realm());
        if (input == Js.UNDEFINED) {
            return stream;
        }
        Stream existing = unwrap(input);
        if (existing != null) {
            for (Track track : existing.tracks) { // 기존 스트림의 트랙 객체를 이 스트림에도 등록한다.
                stream.add(track);
            }
            return stream;
        }
        IteratorRecord iterator = IteratorRecord.from(api.realm(), input);
        try {
            JsValue next;
            while ((next = iterator.stepValue()) != null) { // 반복 가능한 트랙 값에 Web IDL의 객체 타입을 적용한다.
                stream.add(track(next));
            }
        } catch (JsException error) {
            iterator.closeOnError();
            throw error;
        }
        return stream;
    }

    /** Returns the native MediaStream behind a JavaScript wrapper. / JavaScript 래퍼 뒤의 MediaStream을 반환한다.
     * @param value JavaScript value / JavaScript 값
     * @return stream or null / 스트림 또는 null */
    public static Stream unwrap(JsValue value) {
        Object target = value instanceof HostObject ? ((HostObject) value).getTarget() : null;
        return target instanceof Stream ? (Stream) target : null;
    }

    /** Returns a valid track argument or throws a Web IDL type error. / 유효한 트랙 인수를 반환하거나 Web IDL 유형 오류를 던진다.
     * @param value JavaScript track wrapper / JavaScript 트랙 래퍼
     * @return native track / 네이티브 트랙 */
    static Track track(JsValue value) {
        Object target = value instanceof HostObject ? ((HostObject) value).getTarget() : null;
        if (!(target instanceof Track)) {
            throw JsException.typeError("A MediaStreamTrack is required");
        }
        return (Track) target;
    }

    /** Adds an existing track, leaving duplicate membership unchanged. / 기존 트랙을 추가하고 중복 등록을 막는다.
     * @param self receiver / 수신 객체
     * @param args track argument / 트랙 인수
     * @return undefined / undefined */
    JsValue addTrack(JsValue self, JsValue[] args) {
        requireStream(self).add(track(Js.arg(args, 0)));
        return Js.UNDEFINED;
    }

    /** Removes an existing track without stopping its source. / 출처를 정지하지 않고 기존 트랙을 제거한다.
     * @param self receiver / 수신 객체
     * @param args track argument / 트랙 인수
     * @return undefined / undefined */
    JsValue removeTrack(JsValue self, JsValue[] args) {
        requireStream(self).remove(track(Js.arg(args, 0)));
        return Js.UNDEFINED;
    }

    /** Requires a branded stream receiver. / 브랜드가 맞는 스트림 수신 객체를 요구한다.
     * @param value method receiver / 메서드 수신 객체
     * @return unwrapped stream / 래퍼에서 꺼낸 스트림 */
    private static Stream requireStream(JsValue value) {
        Stream stream = unwrap(value);
        if (stream == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return stream;
    }

    /** Creates a MediaStream containing the negotiated peer's incoming video track. / 협상 피어의 수신 영상 트랙을 담은 MediaStream을 만든다.
     * @param transport peer transport with a receive section / 수신 섹션이 있는 피어 전송
     * @param provider enabled live video module / 활성 실시간 비디오 모듈
     * @param preferred existing receiving track or null / 기존 수신 트랙 또는 null
     * @return received track's stream / 수신 트랙의 스트림 */
    Stream receiveVideo(RtcHostTransport transport, LiveVideoProvider provider, Track preferred) {
        Stream existing = incomingVideo.get(transport);
        if (existing != null) {
            return existing;
        }
        Source source = preferred == null ? new Source(api) : preferred.source;
        Stream stream = new Stream(api.bridge(), api.realm());
        RtcMsid association = transport.getRemoteMsid(false);
        stream.add(preferred == null ? new Track(source, association == null ? null : association.getTrack()) : preferred);
        source.video = transport.openVideoPlayback(provider, source);
        incomingVideo.put(transport, stream);
        return stream;
    }

    /** Creates a MediaStream containing the remote audio track. / 원격 오디오 트랙을 담은 MediaStream을 만든다.
     * @param transport negotiated audio route / 협상 오디오 경로
     * @param preferred existing receiving track or null / 기존 수신 트랙 또는 null
     * @return received audio stream / 수신 오디오 스트림 */
    Stream receiveAudio(RtcHostTransport transport, Track preferred) {
        Stream existing = incomingAudio.get(transport);
        if (existing != null) {
            return existing;
        }
        Source source = preferred == null ? new Source(api) : preferred.source;
        Stream stream = new Stream(api.bridge(), api.realm());
        RtcMsid association = transport.getRemoteMsid(true);
        stream.add(preferred == null ? new Track(source, association == null ? null : association.getTrack()) : preferred);
        source.audio = transport.openAudioPlayback(source);
        incomingAudio.put(transport, stream);
        return stream;
    }

    /** Binds already opened inputs as one MediaStream and starts their readers. / 이미 연 입력을 MediaStream 하나로 묶고 읽기를 시작한다.
     * @param inputs granted local devices / 허용한 로컬 장치
     * @return stream whose tracks share the device lifetimes / 트랙이 장치 수명을 공유하는 스트림 */
    Stream capture(List<Input> inputs) {
        Stream stream = new Stream(api.bridge(), api.realm());
        List<CaptureFeed> feeds = new ArrayList<CaptureFeed>(inputs.size());
        // 입력의 메타데이터를 모두 확인한 후에만 캡처 스레드를 시작한다.
        for (Input input : inputs) {
            Source source = new Source(api);
            source.capture = new CaptureFeed(api, input, source);
            stream.add(new Track(source));
            feeds.add(source.capture);
        }
        try {
            for (CaptureFeed feed : feeds) { // 오디오·비디오 각 입력을 별도 작업에서 읽는다.
                feed.start();
            }
        } catch (RuntimeException failed) {
            for (CaptureFeed feed : feeds) { // 일부 작업만 시작됐어도 전체 스트림의 등록을 해제한다.
                feed.cancel();
            }
            throw failed;
        }
        return stream;
    }

    /** Shared decoder source updating track views on the owning document thread. / 소유 문서 스레드에서 트랙 뷰를 갱신하는 공용 복호 출처. */
    static final class Source implements Runnable {
        /** Page services used for thread-safe scheduling and event dispatch. / 스레드 안전 예약 및 이벤트 전달에 쓰는 페이지 서비스. */
        private final WebApis api;
        /** Explicit receive kind for a track still awaiting negotiation. / 협상을 기다리는 트랙의 명시적 수신 종류. */
        private final String receiveKind;
        /** Track views of this source. / 이 출처의 트랙 뷰. */
        private final WeakHashMap<Track, Boolean> tracks = new WeakHashMap<Track, Boolean>();
        /** Whether a snapshot delivery is already queued. / 스냅샷 전달이 이미 예약됐는지 여부. */
        private final AtomicBoolean pending = new AtomicBoolean();
        /** Live playback, assigned once on the document thread. / 문서 스레드에서 한 번 지정하는 실시간 재생. */
        private volatile RtcLiveVideo video;
        /** Remote audio source, if this track view uses one. / 트랙 뷰가 사용하고 있는 선택 원격 오디오 출처. */
        private volatile RtcLiveAudio audio;
        /** Local device reader or null for a remote stream. / 로컬 장치 읽기, 원격 스트림이면 null. */
        private CaptureFeed capture;
        /** Whether the source has delivered media. / 출처가 미디어를 전달했는지 여부. */
        private boolean seen;

        /** Creates a source before the decoder starts sending results. / 복호기가 결과를 보내기 전에 출처를 만든다.
         * @param api document APIs / 문서 API */
        Source(WebApis api) {
            this(api, null);
        }

        /** Creates a muted receiving source with a known media kind. / 미디어 종류가 정해진 음소거 수신 출처를 만든다. */
        Source(WebApis api, String receiveKind) {
            this.api = api;
            this.receiveKind = receiveKind;
        }

        /** Coalesces cross-thread frame updates for the document queue. / 다른 스레드의 화면 갱신을 문서 큐에서 한 번에 처리한다. */
        public void run() {
            if (pending.compareAndSet(false, true)) {
                api.post(new Runnable() {
                    /** Delivers the latest snapshot on the document thread. / 문서 스레드에서 최신 스냅샷을 전달한다. */
                    public void run() {
                        pending.set(false);
                        deliver();
                    }
                });
            }
        }

        /** Propagates ended/unmuted transitions and invalidates interested stream displays. / 종료·음소거 해제 전이를 전달하고 관심 스트림의 표시를 갱신한다. */
        private void deliver() {
            RtcLiveVideo current = video;
            boolean ended = capture != null ? capture.isClosed() : audio != null ? audio.isEnded() : current != null && current.isEnded();
            boolean hasData = capture != null ? capture.hasData() : audio != null ? audio.isReady() : current != null && current.getPicture() != null;
            boolean unmuted = !seen && hasData;
            seen |= unmuted;
            // 이벤트에서 다른 트랙을 복제하거나 멈출 수 있으므로 안정된 스냅샷을 순회한다.
            for (Track track : new ArrayList<Track>(tracks.keySet())) {
                if (!track.ended) {
                    if (ended) {
                        track.finish(true);
                    } else {
                        if (unmuted) {
                            track.dispatchTrustedEvent(new Event("unmute", false, false));
                        }
                        track.changed();
                    }
                }
            }
        }

        /** Detaches one track without closing the source while other tracks still need it. / 다른 트랙이 쓰는 동안 출처를 닫지 않고 트랙 하나를 분리한다.
         * @param track track being stopped / 정지 중인 트랙 */
        private void release(Track track) {
            tracks.remove(track);
            if (tracks.isEmpty()) {
                if (capture != null) {
                    capture.cancel();
                } else if (audio != null) {
                    audio.close();
                } else if (video != null) {
                    video.close();
                }
            }
        }

        /** Returns the latest picture for either kind of video source. / 두 종류의 비디오 출처에서 최신 화면을 가져온다.
         * @return picture or null if unavailable / 화면, 사용할 수 없으면 null */
        private RtcLiveVideo.Picture picture() {
            if (capture != null) {
                return capture.picture();
            }
            return video == null ? null : video.getPicture();
        }
    }

    /** One copyable view over the negotiated VP8 source. / 협상 VP8 출처를 보여 주는 복제 가능한 뷰 하나. */
    public static final class Track extends EventTarget {
        /** Track identifier generated for this view. / 이 뷰에 생성한 트랙 식별자. */
        private final String id;
        /** Shared live video source. / 공유 실시간 비디오 출처. */
        private final Source source;
        /** Streams using this object, without extending their lifetimes. / 이 객체를 쓰며 수명을 연장하지 않는 스트림들. */
        private final WeakHashMap<Stream, Boolean> streams = new WeakHashMap<Stream, Boolean>();
        /** Whether data from this view is enabled. / 이 뷰의 데이터를 사용할 수 있는지 여부. */
        private volatile boolean enabled = true;
        /** Whether this track is permanently stopped. / 이 트랙이 영구 정지됐는지 여부. */
        private volatile boolean ended;

        /** Creates and registers a live track view. / 실시간 트랙 뷰를 만들고 등록한다.
         * @param source shared source / 공유 출처 */
        Track(Source source) {
            this(source, null);
        }

        /** Creates a track with an announced or freshly generated identifier. / 알린 식별자 또는 새 식별자로 트랙을 만든다.
         * @param source shared source / 공유 출처
         * @param id announced identifier or null / 알린 식별자 또는 null */
        Track(Source source, String id) {
            this.source = source;
            this.id = id == null ? UUID.randomUUID().toString() : id;
            source.tracks.put(this, Boolean.TRUE);
        }

        /** Returns the track identifier. / 트랙 식별자를 반환한다.
         * @return stable identifier / 고정 식별자 */
        public String getId() {
            return id;
        }

        /** Returns the media kind. / 미디어 종류를 반환한다.
         * @return audio or video / audio 또는 video */
        public String getKind() {
            if (source.receiveKind != null) {
                return source.receiveKind;
            }
            return source.audio != null || (source.capture != null && source.capture.audioFormat != null) ? "audio" : "video";
        }

        /** Returns the track source label. / 트랙 출처의 이름을 반환한다.
         * @return capture label or empty string / 캡처 이름 또는 빈 문자열 */
        public String getLabel() {
            return source.capture == null ? "" : source.capture.label;
        }

        /** Returns the current enabled state. / 현재 활성 상태를 반환한다.
         * @return true unless disabled by script / 스크립트가 끄지 않았으면 true */
        public boolean isEnabled() {
            return enabled;
        }

        /** Changes the presentation of this track view. / 이 트랙 뷰의 표시를 바꾼다.
         * @param value new enabled flag / 새 활성 플래그 */
        public void setEnabled(boolean value) {
            if (enabled != value) {
                enabled = value;
                changed();
            }
        }

        /** Reports a source still waiting for the initial picture. / 아직 첫 화면을 기다리는 출처인지 알려 준다.
         * @return true while the source has not produced media / 출처가 아직 미디어를 만들지 않았으면 true */
        public boolean isMuted() {
            return !source.seen;
        }

        /** Reports whether a negotiated remote input has been attached. / 협상한 원격 입력을 연결했는지 확인한다. */
        boolean hasRemoteSource() {
            return source.audio != null || source.video != null;
        }

        /** Detaches a negotiated route while keeping this receiver and its clones live. / 협상 경로를 제거하되 이 수신 트랙과 복제는 활성 상태로 유지한다. */
        void detachRemoteSource() {
            if (hasRemoteSource()) {
                source.audio = null;
                source.video = null;
                boolean notifyMute = source.seen;
                source.seen = false;
                for (Track track : new ArrayList<Track>(source.tracks.keySet())) { // 같은 수신 출처의 모든 트랙에 비활성 방향을 반영한다.
                    if (!track.ended) {
                        if (notifyMute) {
                            track.dispatchTrustedEvent(new Event("mute", false, false));
                        }
                        track.changed();
                    }
                }
            }
        }

        /** Returns the track's lifetime state. / 트랙 수명 상태를 반환한다.
         * @return live or ended / live 또는 ended */
        public String getReadyState() {
            return ended ? "ended" : "live";
        }

        /** Gets the picture of this particular live and enabled track. / 살아 있고 활성화된 이 트랙의 화면을 반환한다.
         * @return picture or null / 화면 또는 null */
        public RtcLiveVideo.Picture videoPicture() {
            return enabled && !ended && "video".equals(getKind()) ? source.picture() : null;
        }

        /** Gets the available audio input of this track. / 이 트랙에서 사용할 수 있는 오디오 출처를 반환한다.
         * @return audio input or null / 오디오 출처 또는 null */
        public RtcLiveAudio remoteAudio() {
            return enabled && !ended ? source.audio : null;
        }

        /** Supplies the recording source even when the track must currently produce silence. / 현재 무음을 기록할 때도 트랙의 녹음 출처를 반환한다. */
        RtcLiveAudio recordingAudio() {
            return ended ? null : source.audio;
        }

        /** Returns picture geometry even when the recording track is currently disabled. / 녹화 트랙이 비활성일 때도 화면 크기 정보를 반환한다. */
        RtcLiveVideo.Picture recordingPicture() {
            return ended ? null : source.picture();
        }

        /** Looks up the capture input behind an active local track. / 활성 로컬 트랙의 캡처 입력을 찾는다.
         * @return live capture or null / 실시간 캡처 또는 null */
        CaptureFeed localCapture() {
            return ended ? null : source.capture;
        }

        /** Stops this view of the source without firing the ended event. / ended 이벤트를 보내지 않고 출처의 이 뷰를 정지한다. */
        public void stop() {
            finish(false);
        }

        /** Clones the view and preserves its enabled and ready state. / 뷰를 복제하며 활성·준비 상태를 유지한다.
         * @return independently stoppable new view / 독립적으로 정지할 수 있는 새 뷰 */
        public Track cloneTrack() {
            Track result = new Track(source);
            result.enabled = enabled;
            if (ended) {
                result.stop();
            }
            return result;
        }

        /** Returns known display, video or microphone settings. / 알려진 화면, 영상 또는 마이크 설정을 반환한다.
         * @return new settings dictionary / 새로운 설정 사전 */
        public JsObject getSettings() {
            JsObject result = source.api.realm().newObject();
            AudioFormat audio = source.capture == null ? null : source.capture.audioFormat;
            if (audio != null) {
                result.createDataProperty("sampleRate", Js.num(audio.getSampleRate()));
                result.createDataProperty("sampleSize", Js.num(audio.getSampleSizeInBits()));
                result.createDataProperty("channelCount", Js.num(audio.getChannels()));
            } else if (source.audio != null) {
                result.createDataProperty("sampleRate", Js.num(G711Payload.CLOCK_RATE));
                result.createDataProperty("sampleSize", Js.num(16));
                result.createDataProperty("channelCount", Js.num(1));
            }
            Display display = source.capture == null ? null : source.capture.display;
            RtcLiveVideo.Picture current = source.picture();
            if (display != null || current != null) {
                int width = display != null ? display.getWidth() : current.getImage().getWidth();
                int height = display != null ? display.getHeight() : current.getImage().getHeight();
                result.createDataProperty("width", Js.num(width));
                result.createDataProperty("height", Js.num(height));
                result.createDataProperty("aspectRatio", Js.num((double) width / height));
            }
            if (display != null) { // 첫 프레임이 도착하기 전에도 선택한 화면의 설정을 반환한다.
                result.createDataProperty("frameRate", Js.num(display.getFrameRate()));
                result.createDataProperty("displaySurface", Js.str(display.getDisplaySurface()));
            }
            return result;
        }

        /** Ends this view and reports an externally caused end when requested. / 이 뷰를 끝내고 외부 사유로 끝난 경우에는 종료를 알린다.
         * @param external whether the source caused this end / 출처가 이 종료를 일으켰는지 여부 */
        private void finish(boolean external) {
            if (ended) {
                return;
            }
            ended = true;
            source.release(this);
            if (external) {
                dispatchTrustedEvent(new Event("ended", false, false));
            }
            changed();
        }

        /** Notifies live views using this track. / 이 트랙을 쓰는 표시 뷰에 통지한다. */
        private void changed() {
            for (Stream stream : new ArrayList<Stream>(streams.keySet())) { // 핸들러가 구성원을 바꿀 수 있으므로 복사본을 순회한다.
                stream.changed();
            }
        }
    }

    /** MediaStream's independent set of track views and display observers. / MediaStream의 독립 트랙 뷰 집합과 표시 관찰자. */
    public static final class Stream extends EventTarget {
        /** Random stable identifier of this stream. / 이 스트림의 임의 고정 식별자. */
        private final String id;
        /** Ordered unique track objects. / 순서가 있는 고유 트랙 객체 집합. */
        private final Set<Track> tracks = new LinkedHashSet<Track>();
        /** Immutable ordered membership reused between additions and removals. / 추가나 제거 사이에 재사용하는 순서 있는 불변 목록. */
        private List<Track> snapshot = Collections.emptyList();
        /** Display observers registered on the owning document thread. / 소유 문서 스레드에서 등록한 표시 관찰자. */
        private final Set<Runnable> observers = new java.util.concurrent.CopyOnWriteArraySet<Runnable>();
        /** Bridge for returning the independent JavaScript track arrays. / 독립 JavaScript 트랙 배열을 반환할 연결. */
        private final DomBridge bridge;
        /** Document owning the arrays returned by this stream. / 이 스트림이 반환한 배열을 소유하는 문서. */
        private final JsRealm realm;

        /** Creates an empty stream in a document. / 문서에 빈 스트림을 만든다.
         * @param bridge DOM bridge / DOM 연결
         * @param realm document realm / 문서 렐름 */
        Stream(DomBridge bridge, JsRealm realm) {
            this(bridge, realm, null);
        }

        /** Creates a stream with a negotiated or freshly generated identifier. / 협상 식별자 또는 새 식별자로 스트림을 만든다.
         * @param bridge DOM bridge / DOM 연결
         * @param realm document realm / 문서 렐름
         * @param id announced stream identifier or null / 알린 스트림 식별자 또는 null */
        Stream(DomBridge bridge, JsRealm realm, String id) {
            this.bridge = bridge;
            this.realm = realm;
            this.id = id == null ? UUID.randomUUID().toString() : id;
        }

        /** Returns this stream's stable identity. / 이 스트림의 고정 식별자를 반환한다.
         * @return stream identifier / 스트림 식별자 */
        public String getId() {
            return id;
        }

        /** Reports whether the stream contains any non-ended track. / 스트림에 종료되지 않은 트랙이 있는지 확인한다.
         * @return true if any track is live / 실시간 트랙이 하나 이상이면 true */
        public boolean isActive() {
            for (Track track : tracks) { // 종료되지 않은 트랙 하나라도 있으면 스트림이 활성이다.
                if (!track.ended) {
                    return true;
                }
            }
            return false;
        }

        /** Looks up a track by its stable identifier. / 고정 식별자에 해당하는 트랙을 찾는다.
         * @param key track identifier / 트랙 식별자
         * @return matching track or null / 해당 트랙 또는 null */
        public Track getTrackById(String key) {
            for (Track track : tracks) { // 이 스트림의 구성원 중 식별자가 정확히 같은 트랙을 고른다.
                if (track.id.equals(key)) {
                    return track;
                }
            }
            return null;
        }

        /** Returns a fresh JavaScript array of the track set. / 트랙 집합의 새 JavaScript 배열을 반환한다.
         * @return current track array / 현재 트랙 배열 */
        public JsObject getTracks() {
            List<JsValue> result = new ArrayList<JsValue>();
            for (Track track : tracks) { // 이 스트림의 현재 구성원을 새 배열에 복사한다.
                result.add(bridge.wrap(track));
            }
            return realm.newArray(result);
        }

        /** Returns the immutable native membership for media element playback. / 미디어 요소 재생용으로 원본 구성원의 불변 목록을 반환한다.
         * @return ordered snapshot / 순서 있는 스냅샷 */
        public List<Track> trackSnapshot() {
            return snapshot;
        }

        /** Returns this stream's video tracks. / 이 스트림의 영상 트랙을 반환한다.
         * @return independent video track array / 독립 영상 트랙 배열 */
        public JsObject getVideoTracks() {
            return tracksOfKind("video");
        }

        /** Returns this stream's audio tracks. / 이 스트림의 음성 트랙을 반환한다.
         * @return independent audio track array / 독립 오디오 트랙 배열 */
        public JsObject getAudioTracks() {
            return tracksOfKind("audio");
        }

        /** Copies tracks of the requested kind into a new array. / 요청한 종류의 트랙을 새 배열에 복사한다.
         * @param kind track kind to retain / 남길 트랙 종류
         * @return array containing only matching tracks / 일치하는 트랙만 담은 배열 */
        private JsObject tracksOfKind(String kind) {
            List<JsValue> result = new ArrayList<JsValue>();
            for (Track track : tracks) { // 해당 미디어 종류의 트랙만 배열로 복사한다.
                if (kind.equals(track.getKind())) {
                    result.add(bridge.wrap(track));
                }
            }
            return realm.newArray(result);
        }

        /** Returns the negotiated receiver's track. / 협상 수신기의 트랙을 반환한다.
         * @return native video track or null / 네이티브 비디오 트랙 또는 null */
        Track firstTrack() {
            return tracks.isEmpty() ? null : tracks.iterator().next();
        }

        /** Creates a new stream with independently stoppable copies of the tracks. / 독립적으로 멈출 수 있는 트랙 복사본을 담은 새 스트림을 만든다.
         * @return cloned stream / 복제한 스트림 */
        public Stream cloneStream() {
            Stream result = new Stream(bridge, realm);
            for (Track track : tracks) { // 복제 스트림은 새 식별자의 트랙을 소유한다.
                result.add(track.cloneTrack());
            }
            return result;
        }

        /** Returns a picture from the first live enabled video track. / 첫 활성 사용 가능 비디오 트랙에서 화면을 반환한다.
         * @return immutable picture snapshot or null / 불변 화면 스냅샷 또는 null */
        public RtcLiveVideo.Picture getVideoPicture() {
            for (Track track : tracks) { // 구성원 순서대로 표시할 수 있는 영상 트랙을 찾는다.
                if (track.enabled && !track.ended && "video".equals(track.getKind())) {
                    return track.source.picture();
                }
            }
            return null;
        }

        /** Returns the first live enabled remote audio source. / 첫 활성 사용 가능 원격 오디오 출처를 반환한다.
         * @return audio source or null / 오디오 출처 또는 null */
        public RtcLiveAudio getRemoteAudio() {
            for (Track track : tracks) { // 표시할 수 있는 첫 원격 음성 트랙을 사용한다.
                RtcLiveAudio audio = track.remoteAudio();
                if (audio != null) {
                    return audio;
                }
            }
            return null;
        }

        /** Registers a consumer of subsequent media and membership changes. / 다음 미디어·구성원 변경을 받을 소비자를 등록한다.
         * @param observer document-thread callback / 문서 스레드 콜백 */
        public void addObserver(Runnable observer) {
            observers.add(observer);
        }

        /** Removes a previously registered display observer. / 등록한 표시 관찰자를 제거한다.
         * @param observer document-thread callback / 문서 스레드 콜백 */
        public void removeObserver(Runnable observer) {
            observers.remove(observer);
        }

        /** Adds one track to this independently mutable stream. / 독립 변경 가능한 이 스트림에 트랙 하나를 추가한다.
         * @param track existing track / 기존 트랙 */
        void add(Track track) {
            if (tracks.add(track)) {
                track.streams.put(this, Boolean.TRUE);
                snapshot = Collections.unmodifiableList(new ArrayList<Track>(tracks));
                changed();
            }
        }

        /** Removes one track from this stream. / 이 스트림에서 트랙 하나를 제거한다.
         * @param track existing track / 기존 트랙 */
        void remove(Track track) {
            if (tracks.remove(track)) {
                track.streams.remove(this);
                snapshot = Collections.unmodifiableList(new ArrayList<Track>(tracks));
                changed();
            }
        }

        /** Notifies presentation observers on the document thread. / 문서 스레드에서 표시 관찰자에 알린다. */
        private void changed() {
            for (Runnable observer : new ArrayList<Runnable>(observers)) { // 콜백에서 관찰을 해제할 수 있으므로 복사본으로 전달한다.
                observer.run();
            }
        }
    }
}
