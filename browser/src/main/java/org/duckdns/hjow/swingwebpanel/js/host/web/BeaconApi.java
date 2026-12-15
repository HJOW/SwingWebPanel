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
 * <code>navigator.sendBeacon()</code> using the page's normal web-request path. A beacon is a keepalive POST with a
 * bounded body. Its content type may require a CORS preflight.
 * <p>
 * 페이지의 일반 웹 요청 경로를 쓰는 <code>navigator.sendBeacon()</code>. 본문이 제한된 keepalive POST이며
 * 콘텐츠 유형에 따라 CORS 사전 요청을 보낸다.
 */
final class BeaconApi {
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
        String input = Natives.usv(args[0]);
        String url;
        try {
            url = api.resolve(input);
        } catch (IllegalArgumentException e) {
            throw JsException.typeError("Failed to execute 'sendBeacon': The URL is invalid.");
        }
        SchemePolicy.Kind kind = SchemePolicy.classify(url);
        if (kind != SchemePolicy.Kind.HTTP && kind != SchemePolicy.Kind.HTTPS) {
            throw JsException.typeError("Failed to execute 'sendBeacon': Only HTTP and HTTPS URLs are supported.");
        }
        JsValue initial = Js.arg(args, 1);
        BodyApi.BodyData body = initial.isNullOrUndefined() ? null : bodies.extractUpload(initial);
        if (body != null && body.stream != null) {
            throw JsException.typeError("Failed to execute 'sendBeacon': A ReadableStream cannot be sent with keepalive.");
        }
        WebRequestSource source = api.source();
        if (source == null || !api.active()) {
            return false;
        }
        String type = body == null ? null : body.type;
        String mode = type == null || HeaderRules.isSafelistedRequestHeader("content-type", type)
                ? WebRequest.MODE_NO_CORS : WebRequest.MODE_CORS;
        WebRequest request = new WebRequest(url).setMethod("POST").setMode(mode)
                .setCredentials(WebRequest.CREDENTIALS_INCLUDE).setCache("no-store").setKeepalive(true)
                .setApi(WebRequest.Api.BEACON);
        if (body != null) {
            body.applyTo(request, type);
        }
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
