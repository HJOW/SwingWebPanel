package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequest;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.js.host.WebResponse;
import org.duckdns.hjow.swingwebpanel.net.SchemePolicy;

/**
 * <code>navigator.sendBeacon()</code> using the page's normal web-request path. A beacon is a CORS-safelisted POST with a
 * bounded body. The request is not cancelled by the page unload, so it can finish its keepalive upload after navigation.
 * <p>
 * 페이지의 일반 웹 요청 경로를 쓰는 <code>navigator.sendBeacon()</code>. beacon 은 제한된 CORS 안전 목록 POST 본문이며 페이지
 * 이동 시 취소하지 않아 keepalive 업로드가 탐색 뒤에도 끝난다.
 */
final class BeaconApi {
    /** Maximum accepted beacon body in bytes. / 허용하는 beacon 본문의 최대 바이트 수. */
    static final long MAX_BODY_BYTES = 64L * 1024L;

    /** Web APIs of the page. / 페이지의 웹 API. */
    private final WebApis api;
    /** Shared BodyInit extractor. / 공용 BodyInit 추출기. */
    private final BodyApi bodies;

    /** Creates the installer. / 설치기를 만든다.
     * @param api page APIs / 페이지 API
     * @param bodies shared body extractor / 공용 본문 추출기 */
    BeaconApi(WebApis api, BodyApi bodies) {
        this.api = api;
        this.bodies = bodies;
    }

    /** Installs the method on navigator. / navigator 에 메서드를 설치한다. */
    void install() {
        JsRealm realm = api.realm();
        JsObject global = realm.getGlobalObject();
        JsObject navigator = (JsObject) global.get("navigator");
        navigator.defineBuiltin("sendBeacon", realm.newFunction("sendBeacon", 1, new NativeFunction.Call() {
            /** Sends one keepalive POST and reports queueing acceptance. / 유지 POST 하나를 보내고 대기 성공을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return Js.bool(send(args));
            }
        }));
    }

    /** Starts the beacon request. / beacon 요청을 시작한다.
     * @param args URL and optional data / URL 과 선택 자료
     * @return true if accepted / 받아들였으면 true */
    private boolean send(JsValue[] args) {
        Natives.requireArgs(args, 1, "sendBeacon", "Navigator");
        String url;
        try {
            url = api.resolve(Natives.usv(args[0]));
        } catch (RuntimeException e) {
            throw JsException.typeError("Failed to execute 'sendBeacon': The URL is invalid.");
        }
        SchemePolicy.Kind kind = SchemePolicy.classify(url);
        if (kind != SchemePolicy.Kind.HTTP && kind != SchemePolicy.Kind.HTTPS) {
            return false;
        }
        JsValue initial = Js.arg(args, 1);
        BodyApi.BodyData body = initial.isNullOrUndefined() ? new BodyApi.BodyData(new byte[0], null) : bodies.extractUpload(initial);
        if (body.stream != null) {
            return false;
        }
        long length = body.length();
        if (length > MAX_BODY_BYTES) {
            return false;
        }
        WebRequestSource source = api.source();
        if (source == null || !api.active()) {
            return false;
        }
        WebRequest request = new WebRequest(url).setMethod("POST").setMode(WebRequest.MODE_NO_CORS)
                .setCredentials(WebRequest.CREDENTIALS_INCLUDE).setCache("no-store").setKeepalive(true)
                .setApi(WebRequest.Api.BEACON);
        body.applyTo(request, body.type);
        try {
            source.start(request, new WebRequestSource.Callback() {
                /** The beacon does not expose headers. / beacon 은 헤더를 노출하지 않는다.
                 * @param head ignored response head / 무시하는 응답 머리 */
                public void onHeaders(WebResponse head) {
                }
                /** The beacon does not expose progress. / beacon 은 진행률을 노출하지 않는다.
                 * @param loaded loaded bytes / 받은 바이트
                 * @param total total or -1 / 전체 또는 -1 */
                public void onProgress(long loaded, long total) {
                }
                /** The request completed outside the page lifetime. / 페이지 수명 밖에서 요청이 끝났다.
                 * @param response ignored response / 무시하는 응답 */
                public void onComplete(WebResponse response) {
                }
            });
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
