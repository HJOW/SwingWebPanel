package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.ErrorEvent;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.DomExceptionObjects;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.web.BlobApi.BlobObject;
import org.duckdns.hjow.swingwebpanel.js.host.web.MediaStreamApi.Stream;
import org.duckdns.hjow.swingwebpanel.js.host.web.MediaStreamApi.Track;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoEncoder;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcAudioPacketizer;

/** Implements the Window MediaRecorder and BlobEvent interfaces. / Window MediaRecorder 및 BlobEvent 인터페이스를 구현한다. */
final class MediaRecorderApi {
    /** Current document and installed web API environment. / 현재 문서 및 설치 웹 API 환경. */
    private final PageScripts page;
    /** Web API thread and Blob helpers. / 웹 API 스레드 및 Blob 도우미. */
    private final WebApis web;

    /** Creates a recorder installer for one document. / 문서 하나의 녹음기 설치기를 만든다. */
    MediaRecorderApi(PageScripts page, WebApis web) {
        this.page = page;
        this.web = web;
    }

    /** Publishes the recorder and recording event brands and methods. / 녹음기와 녹음 이벤트의 브랜드 및 메서드를 공개한다. */
    void install() {
        final DomBridge bridge = web.bridge();
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Classifies the native recording interfaces before generic EventTarget. / 일반 EventTarget보다 먼저 네이티브 녹음 인터페이스를 분류한다. */
            public String classify(Object target) {
                return target instanceof Recorder ? "MediaRecorder" : target instanceof RecordedBlob ? "BlobEvent" : null;
            }
        });
        final DomBridge.InterfaceInfo info = bridge.defineInterface("MediaRecorder", "EventTarget", Recorder.class,
                new String[] {"a:stream", "a:mimeType", "a:state", "a:audioBitsPerSecond", "a:videoBitsPerSecond", "a:audioBitrateMode"});
        final JsObject prototype = info.getPrototype();
        bridge.getEventHandlers().define(prototype, Recorder.class,
                new String[] {"start", "stop", "pause", "resume", "dataavailable", "error"});
        JsRealm realm = web.realm();
        NativeFunction constructor = new NativeFunction(realm, bridge.getInterface("EventTarget").getConstructor(), "MediaRecorder", 1,
                new NativeFunction.Call() {
                    /** Rejects invoking the constructor as a plain function. / 생성자를 일반 함수로 호출하는 것을 거부한다. */
                    public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                        throw JsException.typeError("MediaRecorder requires new");
                    }
                }, new NativeFunction.Construct() {
                    /** Creates a recorder from a native stream and optional dictionary. / 네이티브 스트림과 선택 사전으로 녹음기를 만든다. */
                    public JsObject construct(JsRealm realm, JsValue[] args, JsObject target) {
                        Stream stream = MediaStreamApi.unwrap(Js.arg(args, 0));
                        if (stream == null) {
                            throw JsException.typeError("MediaRecorder requires a MediaStream");
                        }
                        JsValue option = Js.arg(args, 1);
                        if (!option.isNull() && !option.isUndefined() && !(option instanceof JsObject)) {
                            throw JsException.typeError("Invalid MediaRecorder options");
                        }
                        JsObject options = option instanceof JsObject ? (JsObject) option : null;
                        String mime = optionString(options, "mimeType", "");
                        String mode = optionString(options, "audioBitrateMode", "variable");
                        if (!"variable".equals(mode) && !"constant".equals(mode)) {
                            throw JsException.typeError("Invalid MediaRecorder audioBitrateMode");
                        }
                        if (!mime.isEmpty() && RecorderFormat.explicit(mime, video() != null) == null) {
                            throw bridge.domError(DomException.notSupported("Unsupported MediaRecorder MIME type"));
                        }
                        Recorder recorder = new Recorder(stream, mime, options, mode);
                        JsObject result = bridge.wrap(recorder);
                        result.setPrototypeOf(Ops.getPrototypeFromConstructor(realm, target, prototype));
                        return result;
                    }
                });
        bridge.setConstructor("MediaRecorder", constructor);
        Natives.method(realm, constructor, "isTypeSupported", 1, this, "isTypeSupported");
        Natives.method(realm, prototype, "start", 0, this, "start");
        Natives.method(realm, prototype, "stop", 0, this, "stop");
        Natives.method(realm, prototype, "pause", 0, this, "pause");
        Natives.method(realm, prototype, "resume", 0, this, "resume");
        Natives.method(realm, prototype, "requestData", 0, this, "requestData");
        installBlobEvent(bridge);
    }

    /** Publishes the BlobEvent constructor using the existing Blob type. / 기존 Blob 유형을 사용해 BlobEvent 생성자를 공개한다. */
    private void installBlobEvent(final DomBridge bridge) {
        final DomBridge.InterfaceInfo info = bridge.defineInterface("BlobEvent", "Event", RecordedBlob.class,
                new String[] {"a:data", "a:timecode"});
        NativeFunction constructor = new NativeFunction(web.realm(), bridge.getInterface("Event").getConstructor(), "BlobEvent", 2,
                new NativeFunction.Call() {
                    /** Rejects a call without new. / new 없는 호출을 거부한다. */
                    public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                        throw JsException.typeError("BlobEvent requires new");
                    }
                }, new NativeFunction.Construct() {
                    /** Creates a JS-visible recording event. / JavaScript에서 볼 수 있는 녹음 이벤트를 만든다. */
                    public JsObject construct(JsRealm realm, JsValue[] args, JsObject target) {
                        if (args.length < 2 || !(args[1] instanceof JsObject)) {
                            throw JsException.typeError("BlobEvent requires a data dictionary");
                        }
                        JsObject options = (JsObject) args[1];
                        JsValue blob = options.get("data");
                        if (!(blob instanceof BlobObject)) {
                            throw JsException.typeError("BlobEvent data must be a Blob");
                        }
                        JsValue time = options.get("timecode");
                        double timecode = time.isUndefined() ? Double.NaN : Ops.toNumber(time);
                        if (!time.isUndefined() && (Double.isNaN(timecode) || Double.isInfinite(timecode))) {
                            throw JsException.typeError("BlobEvent timecode must be finite");
                        }
                        RecordedBlob event = new RecordedBlob(Ops.toString(args[0]), Ops.toBoolean(options.get("bubbles")),
                                Ops.toBoolean(options.get("cancelable")), (BlobObject) blob, timecode);
                        JsObject result = bridge.wrap(event);
                        result.setPrototypeOf(Ops.getPrototypeFromConstructor(realm, target, info.getPrototype()));
                        return result;
                    }
                });
        bridge.setConstructor("BlobEvent", constructor);
    }

    /** Tests a container and codec request using the active modules. / 현재 모듈에서 컨테이너 및 코덱 요청을 검사한다. */
    JsValue isTypeSupported(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 1, "isTypeSupported", "MediaRecorder");
        String type = Ops.toString(args[0]);
        return Js.bool(type.isEmpty() || RecorderFormat.explicit(type, video() != null) != null);
    }

    /** Starts a native recording session. / 네이티브 녹음 세션을 시작한다. */
    JsValue start(JsValue self, JsValue[] args) {
        JsValue timeslice = Js.arg(args, 0);
        recorder(self).start(timeslice.isUndefined() ? -1 : Math.max(20L, Ops.toUint32(timeslice)));
        return Js.UNDEFINED;
    }

    /** Stops data capture and schedules the last data and stop events. / 캡처를 멈추고 마지막 데이터와 정지 이벤트를 예약한다. */
    JsValue stop(JsValue self, JsValue[] args) {
        recorder(self).stop();
        return Js.UNDEFINED;
    }

    /** Pauses the current recording without closing any source tracks. / 출처 트랙을 닫지 않고 현재 녹음을 일시정지한다. */
    JsValue pause(JsValue self, JsValue[] args) {
        recorder(self).pause(true);
        return Js.UNDEFINED;
    }

    /** Resumes a paused recording. / 일시정지된 녹음을 재개한다. */
    JsValue resume(JsValue self, JsValue[] args) {
        recorder(self).pause(false);
        return Js.UNDEFINED;
    }

    /** Requests the currently gathered data as a Blob. / 현재 모은 데이터를 Blob으로 요청한다. */
    JsValue requestData(JsValue self, JsValue[] args) {
        Recorder value = recorder(self);
        value.requireActive();
        value.active.requestData();
        return Js.UNDEFINED;
    }

    /** Gets the optional VP8 encoder for the calling document. / 호출 문서의 선택 VP8 인코더를 얻는다. */
    private LiveVideoEncoder video() {
        VideoProvider provider = page.getEnvironment().getVideoProvider();
        return provider instanceof LiveVideoEncoder ? (LiveVideoEncoder) provider : null;
    }

    /** Validates a branded recorder receiver. / 브랜드가 있는 녹음기 수신자를 검사한다. */
    private static Recorder recorder(JsValue self) {
        Recorder value = (Recorder) DomBridge.targetOf(self, Recorder.class);
        if (value == null) {
            throw JsException.typeError("Illegal MediaRecorder invocation");
        }
        return value;
    }

    /** Reads a dictionary string with an explicit default. / 명시적 기본값이 있는 사전 문자열을 읽는다. */
    private static String optionString(JsObject options, String name, String fallback) {
        JsValue value = options == null ? Js.UNDEFINED : options.get(name);
        return value.isUndefined() ? fallback : Ops.toString(value);
    }

    /** Reads a bitrate hint or the selected fallback. / 비트율 힌트 또는 선택한 기본값을 읽는다. */
    private static long bitrate(JsObject options, String name, long fallback) {
        JsValue value = options == null ? Js.UNDEFINED : options.get(name);
        return value.isUndefined() ? fallback : Ops.toUint32(value);
    }

    /** Native MediaRecorder object with document-thread-owned state. / 문서 스레드가 상태를 소유하는 네이티브 MediaRecorder 객체. */
    public final class Recorder extends EventTarget {
        /** Original MediaStream object returned by the stream accessor. / stream 접근자가 반환하는 원래 MediaStream 객체. */
        private final Stream stream;
        /** MIME declaration supplied at construction. / 생성할 때 제공한 MIME 선언. */
        private final String requestedMime;
        /** Hint for encoding audio bitrate. / 오디오 인코딩 비트율 힌트. */
        private final long audioRequested;
        /** Hint for encoding video bitrate. / 영상 인코딩 비트율 힌트. */
        private final long videoRequested;
        /** Total video and audio bitrate hint if selected. / 선택적으로 지정한 전체 영상·오디오 비트율 힌트. */
        private final long totalRequested;
        /** Audio bitrate mode requested at construction. / 생성 시 요청한 오디오 비트율 모드. */
        private final String requestedMode;
        /** MIME type currently reported to script. / 스크립트에 현재 알린 MIME 유형. */
        private String mime;
        /** Current MediaRecorder state. / 현재 MediaRecorder 상태. */
        private String state = "inactive";
        /** Current bitrate hint for audio. / 현재 오디오 비트율 힌트. */
        private long audioBits;
        /** Current bitrate hint for video. / 현재 영상 비트율 힌트. */
        private long videoBits;
        /** Selected audio bitrate mode. / 선택 오디오 비트율 모드. */
        private String mode = "variable";
        /** Active capture session if recording or paused. / 녹음 중 또는 일시정지 중인 활성 캡처 세션. */
        private RecordingSession active;
        /** Last started session for preserving final event ordering across a restart. / 재시작 간 마지막 이벤트 순서를 유지할 최근 시작 세션. */
        private RecordingSession latest;

        /** Captures construction options and the stream object. / 생성 옵션과 스트림 객체를 보관한다. */
        Recorder(Stream stream, String mime, JsObject options, String requestedMode) {
            this.stream = stream;
            this.mime = mime;
            this.requestedMime = mime;
            this.requestedMode = requestedMode;
            audioRequested = bitrate(options, "audioBitsPerSecond", 128000);
            videoRequested = bitrate(options, "videoBitsPerSecond", 2500000);
            totalRequested = bitrate(options, "bitsPerSecond", -1);
            audioBits = audioRequested;
            videoBits = videoRequested;
        }

        /** Gets the original stream. / 원래 스트림을 반환한다. */
        public Stream getStream() {
            return stream;
        }

        /** Gets the configured or selected MIME type. / 설정한 또는 선택한 MIME 유형을 반환한다. */
        public String getMimeType() {
            return mime;
        }

        /** Gets the capture state. / 캡처 상태를 반환한다. */
        public String getState() {
            return state;
        }

        /** Gets the selected aggregate audio bitrate hint. / 선택한 전체 오디오 비트율 힌트를 반환한다. */
        public long getAudioBitsPerSecond() {
            return audioBits;
        }

        /** Gets the selected aggregate video bitrate hint. / 선택한 전체 영상 비트율 힌트를 반환한다. */
        public long getVideoBitsPerSecond() {
            return videoBits;
        }

        /** Gets the supported audio bitrate mode. / 지원 오디오 비트율 모드를 반환한다. */
        public String getAudioBitrateMode() {
            return mode;
        }

        /** Validates all current live tracks and starts a new encoder session. / 현재의 모든 실시간 트랙을 검증하고 새 인코딩 세션을 시작한다. */
        void start(long timeslice) {
            if (active != null) {
                throw web.bridge().domError(DomException.invalidState("MediaRecorder is already active"));
            }
            List<Track> tracks = new ArrayList<Track>();
            int audio = 0;
            int picture = 0;
            for (Track track : stream.trackSnapshot()) { // 시작 시 살아 있는 트랙 모두의 종류와 PCM 능력을 확인한다.
                if (!"live".equals(track.getReadyState())) {
                    continue;
                }
                if ("video".equals(track.getKind())) {
                    picture++;
                } else {
                    CaptureFeed source = track.localCapture();
                    if (source != null && !RtcAudioPacketizer.supports(source.audioFormat)) {
                        throw web.bridge().domError(DomException.notSupported("Unsupported MediaRecorder PCM input"));
                    }
                    audio++;
                }
                tracks.add(track);
            }
            LiveVideoEncoder encoder = video();
            RecorderFormat format = requestedMime.isEmpty() ? RecorderFormat.defaultFormat(picture != 0, encoder != null)
                    : RecorderFormat.explicit(requestedMime, encoder != null);
            if (format == null || tracks.isEmpty() || tracks.size() > RecordingSession.MAX_TRACKS
                    || picture > 0 && !format.video || audio > 0 && !format.audio || format.ogg && audio > 1) {
                throw web.bridge().domError(DomException.notSupported("Unsupported MediaRecorder track set"));
            }
            setBitrates(audio, picture);
            // FLAC verbatim은 입력 PCM 크기를 유지하며 Vorbis는 가변 잔차를 사용한다.
            mode = format.flac && "constant".equals(requestedMode) ? "constant" : "variable";
            mime = format.mime(picture != 0, audio != 0);
            active = new RecordingSession(web, stream, tracks, format, encoder, timeslice, latest, new Events(mime));
            latest = active;
            state = "recording";
            active.launch();
        }

        /** Applies per-kind or aggregate bitrate hints without enabling an absent track kind. / 없는 트랙 종류는 켜지 않은 채 종류별 또는 총 비트율 힌트를 적용한다. */
        private void setBitrates(int audio, int video) {
            audioBits = audio == 0 ? 0 : audioRequested;
            videoBits = video == 0 ? 0 : videoRequested;
            if (totalRequested >= 0) {
                audioBits = audio == 0 ? 0 : video == 0 ? totalRequested : Math.min(audioRequested, totalRequested / 2);
                videoBits = video == 0 ? 0 : totalRequested - audioBits;
            }
        }

        /** Changes to inactive immediately while the worker completes the former session. / 작업자가 이전 세션을 마치는 동안 즉시 inactive로 바꾼다. */
        void stop() {
            RecordingSession current = active;
            if (current != null) {
                active = null;
                state = "inactive";
                current.stop(null, null);
            }
        }

        /** Updates the state synchronously and queues a transition event. / 상태를 동기로 갱신하고 전환 이벤트를 예약한다. */
        void pause(boolean paused) {
            requireActive();
            String next = paused ? "paused" : "recording";
            if (!state.equals(next)) {
                state = next;
                active.pause(paused);
            }
        }

        /** Throws the required error when a command needs an active recording. / 활성 녹음이 필요한 명령을 실행할 수 없으면 오류를 발생시킨다. */
        void requireActive() {
            if (active == null) {
                throw web.bridge().domError(DomException.invalidState("MediaRecorder is inactive"));
            }
        }

        /** Uses document tasks for lifecycle events, with the session's own MIME type retained per callback. / 각 콜백의 세션 MIME 유형을 보존해 문서 작업으로 수명 이벤트를 전달한다. */
        private final class Events implements RecordingSession.Listener {
            /** Session's selected Blob type independent of rapid recorder restarts. / 녹음기를 빠르게 재시작해도 변하지 않는 세션 Blob 유형. */
            private final String blobType;

            /** Captures the selected data type. / 선택한 데이터 유형을 보관한다. */
            Events(String blobType) {
                this.blobType = blobType;
            }

            /** Queues one recording lifecycle event. / 녹음 수명 이벤트 하나를 예약한다. */
            public void stateEvent(final String name) {
                web.post(new Runnable() {
                    /** Delivers the next trusted event. / 다음 신뢰 이벤트를 전달한다. */
                    public void run() {
                        fire(new Event(name, false, false));
                    }
                });
            }

            /** Queues an owned Blob and its relative timestamp. / 소유 Blob과 그 상대 타임스탬프를 예약한다. */
            public void data(final byte[] bytes, final double timecode) {
                web.post(new Runnable() {
                    /** Delivers a dataavailable event in the owning realm. / 소유 렐름에서 dataavailable 이벤트를 전달한다. */
                    public void run() {
                        emit(bytes, timecode);
                    }
                });
            }

            /** Queues the final error, data and stop sequence. / 마지막 오류·데이터·정지 순서를 예약한다. */
            public void ended(final RecordingSession session, final byte[] bytes, final double timecode,
                    final String error, final String message) {
                web.post(new Runnable() {
                    /** Delivers the final events while leaving a newer recording active. / 더 새 녹음이 활성 상태인 채로 이전의 마지막 이벤트를 전달한다. */
                    public void run() {
                        if (active == session) {
                            active = null;
                            state = "inactive";
                        }
                        if (latest == session) {
                            latest = null;
                        }
                        if (error != null) {
                            ErrorEvent failure = new ErrorEvent("error", false, false);
                            failure.setContent(message, "", 0, 0, DomExceptionObjects.create(web.bridge(), error, message));
                            fire(failure);
                        }
                        emit(bytes, timecode);
                        fire(new Event("stop", false, false));
                    }
                });
            }

            /** Creates and dispatches one trusted Blob event. / 신뢰 Blob 이벤트 하나를 만들고 전달한다. */
            private void emit(byte[] bytes, double timecode) {
                fire(new RecordedBlob("dataavailable", false, false, web.blobs.newBlob(bytes, blobType), timecode));
            }

            /** Fires an event at this recorder on the document loop. / 문서 루프에서 이 녹음기에 이벤트를 발생시킨다. */
            private void fire(Event event) {
                page.dispatchTrustedEvent(Recorder.this, event);
            }
        }
    }

    /** A captured Blob and the first recorded media timestamp in its slice. / 캡처한 Blob과 해당 조각의 첫 미디어 기록 타임스탬프. */
    public static final class RecordedBlob extends Event {
        /** Captured Blob data. / 캡처한 Blob 데이터. */
        private final BlobObject data;
        /** Relative media time in milliseconds. / 밀리초 단위 상대 미디어 시각. */
        private final double timecode;

        /** Creates a recording data event. / 녹음 데이터 이벤트를 만든다. */
        RecordedBlob(String type, boolean bubbles, boolean cancelable, BlobObject data, double timecode) {
            super(type, bubbles, cancelable);
            this.data = data;
            this.timecode = timecode;
        }

        /** Returns the Blob whose bytes belong to this event. / 이 이벤트에 속한 바이트의 Blob을 반환한다. */
        public JsObject getData() {
            return data;
        }

        /** Returns the timestamp of the first data in the Blob. / Blob의 첫 데이터 타임스탬프를 반환한다. */
        public double getTimecode() {
            return timecode;
        }
    }
}
