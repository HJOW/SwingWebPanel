package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.DisplayCaptureRequest;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.HostObject;
import org.duckdns.hjow.swingwebpanel.js.host.BrowsingContext;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Input;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Video;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** Connects secure Window media requests with the owning document's capture policy. / 보안 Window의 미디어 요청을 문서의 캡처 정책에 연결한다. */
public final class MediaDevicesApi {
    /** Recognized constraints inspected for forbidden min and exact requirements. / 금지된 min·exact를 검사하는 인식 가능한 제약. */
    private static final String[] DISPLAY_CONSTRAINTS = { "width", "height", "aspectRatio", "frameRate", "resizeMode",
        "displaySurface", "cursor", "sampleRate", "sampleSize", "channelCount", "echoCancellation", "autoGainControl",
        "noiseSuppression", "latency", "deviceId", "groupId", "restrictOwnAudio", "suppressLocalAudioPlayback" };

    /** The non-constructible script MediaDevices object. / 스크립트에서 생성할 수 없는 MediaDevices 객체. */
    public static final class Devices extends EventTarget {
        /** API associated with the receiver's Window. / 수신 객체가 속한 Window의 API. */
        private final MediaDevicesApi owner;

        /** Creates the single object for the Window. / Window에 하나만 존재하는 객체를 만든다.
         * @param owner object controlling this Window's capture state / 이 Window의 캡처 상태를 제어하는 객체 */
        private Devices(MediaDevicesApi owner) {
            this.owner = owner;
        }

        /** Begins watching while a devicechange listener is registered. / 장치 변경 리스너가 등록되면 감시를 시작한다. */
        @Override
        protected void listenerAdded(String type) {
            if ("devicechange".equals(type)) {
                owner.enumeration.watch();
            }
        }
    }

    /** Document that owns this object's grants and jobs. / 객체의 권한과 작업을 소유하는 문서. */
    private final PageScripts page;
    /** Web APIs used to schedule work and settle promises. / 작업 예약과 프라미스 확정에 쓰는 웹 API. */
    private final WebApis api;
    /** Device discovery and document-local information exposure. / 장치 탐색과 문서 단위 정보 공개. */
    private final MediaDeviceEnumeration enumeration;

    /** Installs the branded object in the secure navigator. / 보안 navigator에 브랜드가 있는 객체를 설치한다.
     * @param page owning document / 소유 문서
     * @param api installed Window APIs / 설치한 Window API
     * @param navigator secure navigator / 보안 navigator */
    MediaDevicesApi(PageScripts page, WebApis api, JsObject navigator) {
        this.page = page;
        this.api = api;
        Devices devices = new Devices(this);
        enumeration = new MediaDeviceEnumeration(page, api, devices);
        DomBridge bridge = api.bridge();
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Finds the script brand of the capture service. / 캡처 서비스의 스크립트 브랜드를 판별한다.
             * @param target wrapped Java object / 감싼 Java 객체
             * @return matching brand or null / 일치하는 브랜드 또는 null */
            public String classify(Object target) {
                return target instanceof Devices ? "MediaDevices" : null;
            }
        });
        JsObject prototype = bridge.defineInterface("MediaDevices", "EventTarget", Devices.class, new String[0]).getPrototype();
        Natives.method(api.realm(), prototype, "getUserMedia", 0, this, "getUserMedia");
        Natives.method(api.realm(), prototype, "getDisplayMedia", 0, this, "getDisplayMedia");
        Natives.method(api.realm(), prototype, "enumerateDevices", 0, this, "enumerateDevices");
        bridge.getEventHandlers().define(prototype, Devices.class, new String[] { "devicechange" });
        navigator.defineData("mediaDevices", bridge.wrap(devices), false, true, true);
    }

    /** Starts enumeration for the receiver and settles the result in the calling realm. / 수신 객체의 장치를 열거하고 호출 렐름에서 결과를 확정한다. */
    JsValue enumerateDevices(JsValue self, JsValue[] args) {
        Object receiver = self instanceof HostObject ? ((HostObject) self).getTarget() : null;
        if (!(receiver instanceof Devices)) {
            return Promises.rejected(api.realm(), JsException.typeError("Illegal invocation").getValue(api.realm()));
        }
        return ((Devices) receiver).owner.enumeration.enumerate(api);
    }

    /** Validates the capture request and returns its promise. / 캡처 요청을 검증하고 프라미스를 반환한다.
     * @param self method receiver / 메서드 수신 객체
     * @param args optional constraints dictionary / 선택 제약 사전
     * @return result promise in the caller's realm / 호출 렐름의 결과 프라미스 */
    JsValue getUserMedia(JsValue self, JsValue[] args) {
        Object receiver = self instanceof HostObject ? ((HostObject) self).getTarget() : null;
        if (!(receiver instanceof Devices)) {
            return Promises.rejected(api.realm(), JsException.typeError("Illegal invocation").getValue(api.realm()));
        }
        return ((Devices) receiver).owner.request(Js.arg(args, 0), api);
    }

    /** Requests consent to capture a display from the receiver's Window. / 수신 객체의 Window에서 화면 캡처 동의를 요청한다. */
    JsValue getDisplayMedia(JsValue self, JsValue[] args) {
        Object receiver = self instanceof HostObject ? ((HostObject) self).getTarget() : null;
        if (!(receiver instanceof Devices)) {
            return Promises.rejected(api.realm(), JsException.typeError("Illegal invocation").getValue(api.realm()));
        }
        return ((Devices) receiver).owner.displayRequest(Js.arg(args, 0), api);
    }

    /** Checks display capture permissions and schedules a per-request source selection. / 화면 캡처 권한을 검사하고 요청마다 출처 선택을 예약한다. */
    private JsValue displayRequest(JsValue value, WebApis resultApi) {
        try {
            if (!value.isObject() && !value.isNull() && !value.isUndefined()) {
                throw JsException.typeError("DisplayMediaStreamOptions must be a dictionary");
            }
            JsObject options = value.isObject() ? (JsObject) value : resultApi.realm().newObject();
            JsValue video = options.get("video");
            if (video != Js.UNDEFINED && !requested(video)) {
                throw JsException.typeError("Display capture requires video");
            }
            JsObject constraints = displayConstraints(video);
            displayConstraints(options.get("audio"));
            // 사용자 활성화와 포커스가 있는 문서에서만 선택 창을 요청할 수 있다.
            if (!isActiveDocument() || !page.getEnvironment().hasTransientUserActivation() || !page.getEnvironment().isDisplayCaptureFocused()) {
                throw resultApi.domError("InvalidStateError", "Display capture requires a focused document and a user gesture");
            }
            if (!page.getEnvironment().allowsDisplayCapture()) {
                throw resultApi.domError("NotAllowedError", "Display capture is disallowed by the permissions policy");
            }
            int width = displayLimit(constraints, "width", 0);
            int height = displayLimit(constraints, "height", 0);
            int rate = Math.min(30, displayLimit(constraints, "frameRate", 15));
            Promises.Deferred result = Promises.create(resultApi.realm());
            new DisplayOpen(width, height, rate, resultApi, result).start();
            return result.promise;
        } catch (JsException error) {
            return Promises.rejected(resultApi.realm(), error.getValue(resultApi.realm()));
        }
    }

    /** Accepts basic preferences and rejects constraints that force a preselected source. / 기본 선호값을 수용하고 출처를 미리 강제할 수 있는 제약은 거부한다. */
    private static JsObject displayConstraints(JsValue value) {
        if (!value.isObject()) {
            return null;
        }
        JsObject constraints = (JsObject) value;
        if (constraints.get("advanced") != Js.UNDEFINED) {
            throw JsException.typeError("Display capture does not accept advanced constraints");
        }
        // 화면 선택을 강제하는 min과 exact는 인식되는 제약마다 검사한다.
        for (String name : DISPLAY_CONSTRAINTS) {
            JsValue field = constraints.get(name);
            if (field instanceof JsObject && (((JsObject) field).get("min") != Js.UNDEFINED
                    || ((JsObject) field).get("exact") != Js.UNDEFINED)) {
                throw JsException.typeError("Display capture does not accept min or exact");
            }
        }
        return constraints;
    }

    /** Takes a positive numeric preference, limited by a supplied maximum when present. / 양수 선호값을 읽고 최대값이 지정되면 적용한다. */
    private int displayLimit(JsObject video, String name, int fallback) {
        if (video == null) {
            return fallback;
        }
        JsValue value = video.get(name);
        if (value instanceof JsObject) {
            JsObject range = (JsObject) value;
            double max = displayNumber(range.get("max"), Double.POSITIVE_INFINITY);
            double ideal = displayNumber(range.get("ideal"), fallback > 0 ? fallback : max);
            return Double.isInfinite(max) && Double.isInfinite(ideal) ? fallback : (int) Math.min(max, ideal);
        }
        return (int) displayNumber(value, fallback);
    }

    /** Resolves an explicitly supplied finite display constraint. / 명시한 유한 화면 제약값을 해석한다. */
    private double displayNumber(JsValue value, double fallback) {
        if (value == Js.UNDEFINED) {
            return fallback;
        }
        double number = Ops.toNumber(value);
        if (Double.isNaN(number) || Double.isInfinite(number) || number < 1 || number > Integer.MAX_VALUE) {
            throw api.domError("OverconstrainedError", "Display size and frame rate require a positive value");
        }
        return number;
    }

    /** Owns the one-time picker and any approved input until the stream takes it. / 스트림에 입력을 넘길 때까지 일회성 선택 창과 승인 입력을 소유한다. */
    private final class DisplayOpen implements DisplayCaptureRequest.Listener, WebRequestSource.Call {
        /** Pending chooser associated with the initiating document. / 시작 문서의 대기 중인 선택 창. */
        private final DisplayCaptureRequest request;
        /** The caller's context for Promise settlement. / 프라미스를 확정하는 호출자 문맥. */
        private final WebApis resultApi;
        /** Pending Promise from getDisplayMedia. / getDisplayMedia가 반환한 대기 프라미스. */
        private final Promises.Deferred result;
        /** Source owned here until passed to the MediaStream. / MediaStream에 넘기기 전까지 소유하는 입력. */
        private Video pending;
        /** Whether cancellation or delivery has taken ownership. / 취소 또는 전달이 소유권을 가져갔는지 여부. */
        private boolean finished;

        /** Records the consent request and caller. / 동의 요청과 호출자를 보관한다. */
        DisplayOpen(int width, int height, int rate, WebApis resultApi, Promises.Deferred result) {
            this.resultApi = resultApi;
            this.result = result;
            request = new DisplayCaptureRequest(Origin.of(page.getDocument().getOriginUrl()).serialize(), width, height, rate, this);
        }

        /** Registers lifecycle ownership before presenting the selector. / 선택 창을 표시하기 전에 수명 소유권을 등록한다. */
        void start() {
            api.track(this);
            if (request.isPending()) {
                page.getEnvironment().chooseDisplayCapture(request);
            }
        }

        /** Receives a decision from Swing or a host selection thread. / Swing 또는 호스트 선택 스레드에서 결정을 받는다. */
        public void completed(Video input, final String error) {
            boolean accept;
            synchronized (this) {
                accept = !finished;
                if (accept) {
                    pending = input;
                }
            }
            if (!accept) {
                closeDisplay(input);
                return;
            }
            api.post(new Runnable() {
                /** Creates or rejects the stream on the document task queue. / 문서 작업 큐에서 스트림을 만들거나 거부한다. */
                public void run() {
                    deliver(error);
                }
            });
        }

        /** Rechecks the document and transfers any approved input. / 문서 상태를 다시 확인한 뒤 승인 입력을 넘긴다. */
        private void deliver(String error) {
            Video input;
            synchronized (this) {
                if (finished) {
                    return;
                }
                input = finish();
            }
            if (error != null || !isActiveDocument() || !resultApi.active()) {
                closeDisplay(input);
                settle(null, error == null ? "AbortError" : error);
                return;
            }
            try {
                JsValue stream = api.bridge().wrap(api.mediaStreams.capture(Collections.<Input>singletonList(input)));
                settle(stream, null);
            } catch (RuntimeException failed) {
                closeDisplay(input);
                settle(null, "NotReadableError");
            }
        }

        /** Completes the caller's Promise in its own context. / 호출자 프라미스를 해당 문맥에서 완료한다. */
        private void settle(final JsValue stream, final String error) {
            resultApi.post(new Runnable() {
                /** Delivers the stream value or permission error. / 스트림 값 또는 권한 오류를 전달한다. */
                public void run() {
                    if (error == null) {
                        result.resolve(stream);
                    } else {
                        result.reject(resultApi.domError(error, "Display capture failed").getValue(resultApi.realm()));
                    }
                }
            });
        }

        /** Removes page tracking and transfers the input while holding the request lock. / 요청 잠금을 유지하며 페이지 추적을 해제하고 입력을 넘긴다. */
        private Video finish() {
            finished = true;
            api.untrack(this);
            Video video = pending;
            pending = null;
            return video;
        }

        /** Closes the picker and any input acquired before navigation. / 탐색 전에 연 선택 창과 승인 입력을 닫는다. */
        public void cancel() {
            Video input;
            synchronized (this) {
                if (finished) {
                    return;
                }
                input = finish();
            }
            try {
                request.cancel();
            } finally {
                closeDisplay(input);
            }
        }
    }

    /** Closes an input that was never handed to a stream. / 스트림으로 넘기지 않은 입력을 닫는다. */
    private static void closeDisplay(Video input) {
        if (input != null) {
            input.close();
        }
    }

    /** Processes the constraints in the receiver's document. / 수신 객체의 문서에서 제약 사전을 처리한다.
     * @param value optional constraints dictionary / 선택 제약 사전
     * @param resultApi realm in which the returned promise settles / 결과 프라미스가 확정될 렐름
     * @return result promise for the requesting document / 요청 문서의 결과 프라미스 */
    private JsValue request(JsValue value, WebApis resultApi) {
        try {
            if (!value.isObject() && !value.isNull() && !value.isUndefined()) {
                throw JsException.typeError("MediaStreamConstraints must be a dictionary");
            }
            JsObject constraints = value.isObject() ? (JsObject) value : resultApi.realm().newObject();
            boolean microphone = requested(constraints.get("audio"));
            boolean camera = requested(constraints.get("video"));
            if (!camera && !microphone) {
                throw JsException.typeError("Request audio, video, or both");
            }
            if (!isActiveDocument()) {
                throw resultApi.domError("InvalidStateError", "The document is not fully active");
            }
            if (!page.getEnvironment().allowsMediaCapture(camera, microphone)) {
                throw resultApi.domError("NotAllowedError", "The document has no grant for the requested capture");
            }
            MediaCaptureProvider provider = page.getEnvironment().getMediaCaptureProvider();
            if (provider == null) {
                throw resultApi.domError("NotFoundError", "No matching capture source is available");
            }
            Promises.Deferred result = Promises.create(resultApi.realm());
            new OpenRequest(provider, camera, microphone, resultApi, result).start();
            return result.promise;
        } catch (JsException error) {
            return Promises.rejected(resultApi.realm(), error.getValue(resultApi.realm()));
        }
    }

    /** Tests the boolean or constraints dictionary of one media kind. / 한 미디어 종류의 불리언 또는 제약 사전을 검사한다.
     * @param value converted dictionary member input / 변환할 사전 구성원 입력
     * @return true if the kind was requested / 종류를 요청했으면 true */
    private static boolean requested(JsValue value) {
        return value.isObject() || Ops.toBoolean(value);
    }

    /** Checks that this document currently owns its browsing context. / 이 문서가 현재 자기 브라우징 문맥을 소유하는지 확인한다.
     * @return true while requests can run for the active document / 활성 문서에서 요청을 실행할 수 있으면 true */
    private boolean isActiveDocument() {
        BrowsingContext context = page.getEnvironment().getBrowsingContext();
        return api.active() && (context == null || context.getMessageScripts() == page);
    }

    /** Opens requested devices away from the document thread and owns them until delivery. / 문서 스레드 밖에서 요청 장치를 열고 전달할 때까지 소유한다. */
    private final class OpenRequest implements Runnable, WebRequestSource.Call {
        /** Provider selected by the granted request. / 권한을 받은 요청이 고른 공급자. */
        private final MediaCaptureProvider provider;
        /** Whether to open a camera. / 카메라 개방 여부. */
        private final boolean camera;
        /** Whether to open a microphone. / 마이크 개방 여부. */
        private final boolean microphone;
        /** Object holding the promise's realm. / 프라미스 렐름을 보관한 객체. */
        private final WebApis resultApi;
        /** Request completion promise. / 요청 완료 프라미스. */
        private final Promises.Deferred result;
        /** Inputs owned until capture is handed to the tracks. / 트랙에 캡처를 넘기기 전까지 소유하는 입력. */
        private final List<Input> opened = new ArrayList<Input>(2);
        /** Device-opening thread, interrupted if the document becomes inactive. / 문서가 비활성이 되면 중단되는 장치 개방 스레드. */
        private final Thread worker;
        /** Whether the request handed off ownership or was cancelled. / 요청이 소유권을 넘겼거나 취소됐는지 여부. */
        private volatile boolean finished;

        /** Records a granted device request before starting it. / 허용된 장치 요청을 시작 전에 보관한다.
         * @param provider selected source provider / 고른 출처 공급자
         * @param camera whether to open video / 비디오 개방 여부
         * @param microphone whether to open audio / 오디오 개방 여부
         * @param resultApi realm of the result promise / 결과 프라미스 렐름
         * @param result pending result / 대기 결과 */
        OpenRequest(MediaCaptureProvider provider, boolean camera, boolean microphone, WebApis resultApi, Promises.Deferred result) {
            this.provider = provider;
            this.camera = camera;
            this.microphone = microphone;
            this.result = result;
            this.resultApi = resultApi;
            worker = new Thread(this, "swingwebpanel-capture-open");
            worker.setDaemon(true);
        }

        /** Registers the request with the page and starts its worker. / 요청을 페이지에 등록하고 작업자를 시작한다. */
        void start() {
            api.track(this);
            if (!finished) {
                worker.start();
            }
        }

        /** Opens requested devices in order, keeping any partial result cancelable. / 부분 결과를 취소할 수 있게 유지하며 요청한 장치를 순서대로 연다. */
        public void run() {
            try {
                if (microphone) {
                    open(false);
                }
                if (camera) {
                    open(true);
                }
                deliver(null, null);
            } catch (SecurityException denied) {
                deliver("NotAllowedError", "The host denied capture");
            } catch (IOException unavailable) {
                deliver("NotReadableError", "The capture device could not be opened");
            } catch (RuntimeException unavailable) {
                deliver("NotReadableError", "The capture source failed");
            }
        }

        /** Opens one input and registers its lifetime even if cancellation races with the provider. / 취소와 공급자가 경합해도 입력 하나를 열고 수명을 등록한다.
         * @param video true for video, false for audio / 비디오면 true, 오디오면 false
         * @throws IOException if the provider cannot open a device / 공급자가 장치를 열 수 없을 때 */
        private void open(boolean video) throws IOException {
            if (finished) {
                return;
            }
            if (!page.getEnvironment().allowsMediaCapture(camera, microphone)) {
                throw new SecurityException("Media capture grant changed");
            }
            Input input = video ? provider.openVideo() : provider.openAudio();
            if (input == null) {
                return;
            }
            synchronized (opened) {
                if (!finished) {
                    opened.add(input);
                    return;
                }
            }
            input.close();
        }

        /** Schedules device delivery on the requesting document. / 요청 문서에 장치 전달을 예약한다.
         * @param error error name or null for an open result / 오류 이름 또는 개방 결과이면 null
         * @param detail error text or null / 오류 문구 또는 null */
        private void deliver(final String error, final String detail) {
            api.post(new Runnable() {
                /** Rechecks the document and transfers ownership to the stream. / 문서를 다시 확인하고 소유권을 스트림에 넘긴다. */
                public void run() {
                    List<Input> inputs = finish();
                    if (inputs == null) {
                        return;
                    }
                    if (error != null) {
                        reject(error, detail);
                    } else if (!isActiveDocument()) {
                        reject("AbortError", "The document became inactive");
                    } else if (!page.getEnvironment().allowsMediaCapture(camera, microphone)) {
                        reject("NotAllowedError", "The capture grant changed");
                    } else if (inputs.size() != (camera && microphone ? 2 : 1)) {
                        reject("NotFoundError", "No matching capture source is available");
                    } else {
                        try {
                            MediaStreamApi.Stream stream = api.mediaStreams.capture(inputs);
                            enumeration.captured(camera, microphone);
                            result.resolve(api.bridge().wrap(stream));
                            return;
                        } catch (RuntimeException failed) {
                            reject("NotReadableError", "The capture source failed");
                        }
                    }
                    closeInputs(inputs);
                }
            });
        }

        /** Sends the promise rejection if its realm is still active. / 해당 렐름이 활성 상태이면 프라미스를 거부한다.
         * @param name DOMException name / DOMException 이름
         * @param detail error message / 오류 문구 */
        private void reject(final String name, final String detail) {
            resultApi.post(new Runnable() {
                /** Settles the caller's promise. / 호출자의 프라미스를 확정한다. */
                public void run() {
                    result.reject(resultApi.domError(name, detail).getValue(resultApi.realm()));
                }
            });
        }

        /** Unregisters the request and takes any devices that it had opened. / 요청 등록을 해제하고 이미 열었던 장치를 넘겨받는다.
         * @return device list or null if another thread finished first / 장치 목록, 다른 스레드가 먼저 완료했으면 null */
        private List<Input> finish() {
            List<Input> inputs;
            synchronized (opened) {
                if (finished) {
                    return null;
                }
                finished = true;
                inputs = new ArrayList<Input>(opened);
                opened.clear();
            }
            api.untrack(this);
            return inputs;
        }

        /** Cancels the pending open and releases every input already obtained. / 대기 중인 개방을 취소하고 이미 받은 입력을 모두 해제한다. */
        public void cancel() {
            List<Input> inputs = finish();
            if (inputs != null) {
                worker.interrupt();
                closeInputs(inputs);
                reject("AbortError", "The capture request was cancelled");
            }
        }
    }

    /** Releases the device list even if a provider fails when closing one. / 공급자가 장치 하나를 닫지 못해도 전체 장치 목록을 해제한다.
     * @param inputs list to close / 닫을 장치 목록 */
    private static void closeInputs(List<Input> inputs) {
        // 앞선 장치의 닫기 오류가 뒤 장치의 해제를 막지 않도록 한다.
        for (Input input : inputs) {
            try {
                input.close();
            } catch (RuntimeException ignored) {
                // 공급자가 이미 닫힌 장치를 보고해도 나머지를 닫는다.
            }
        }
    }
}
