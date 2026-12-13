package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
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

/** Connects secure Window media requests with the owning document's capture policy. / 보안 Window의 미디어 요청을 문서의 캡처 정책에 연결한다. */
public final class MediaDevicesApi {
    /** The non-constructible script MediaDevices object. / 스크립트에서 생성할 수 없는 MediaDevices 객체. */
    public static final class Devices extends EventTarget {
        /** API associated with the receiver's Window. / 수신 객체가 속한 Window의 API. */
        private final MediaDevicesApi owner;

        /** Creates the single object for the Window. / Window에 하나만 존재하는 객체를 만든다.
         * @param owner object controlling this Window's capture state / 이 Window의 캡처 상태를 제어하는 객체 */
        private Devices(MediaDevicesApi owner) {
            this.owner = owner;
        }
    }

    /** Document that owns this object's grants and jobs. / 객체의 권한과 작업을 소유하는 문서. */
    private final PageScripts page;
    /** Web APIs used to schedule work and settle promises. / 작업 예약과 프라미스 확정에 쓰는 웹 API. */
    private final WebApis api;

    /** Installs the branded object in the secure navigator. / 보안 navigator에 브랜드가 있는 객체를 설치한다.
     * @param page owning document / 소유 문서
     * @param api installed Window APIs / 설치한 Window API
     * @param navigator secure navigator / 보안 navigator */
    MediaDevicesApi(PageScripts page, WebApis api, JsObject navigator) {
        this.page = page;
        this.api = api;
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
        navigator.defineData("mediaDevices", bridge.wrap(new Devices(this)), false, true, true);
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
                            result.resolve(api.bridge().wrap(api.mediaStreams.capture(inputs)));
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
