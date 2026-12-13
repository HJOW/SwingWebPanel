package org.duckdns.hjow.swingwebpanel.js.host.web;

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
            throw resultApi.domError("NotFoundError", "No matching capture source is available");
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
}
