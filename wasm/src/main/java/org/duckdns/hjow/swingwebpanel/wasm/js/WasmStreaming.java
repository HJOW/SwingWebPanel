package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/**
 * Streaming compilation entry checks (WebAssembly Web API §2). Before a
 * Response body is consumed, its Content-Type must be exactly
 * {@code application/wasm} (case-insensitive, surrounding HTTP spaces
 * trimmed, no parameters), the response must be CORS-same-origin and its
 * status must be ok. Failures are TypeErrors.
 * <p>
 * 스트리밍 컴파일 진입 검사(WebAssembly Web API §2)다. Response 본문을 소비하기
 * 전에 Content-Type 이 정확히 {@code application/wasm}(대소문자 무관, 앞뒤 HTTP
 * 공백 제거, 매개변수 없음)이어야 하고, 응답은 CORS-same-origin 이며 상태가 ok
 * 여야 한다. 실패는 TypeError 다.
 */
public final class WasmStreaming {

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WasmStreaming() {
    }

    /**
     * Checks one Response-like value and returns it as an object.
     * Response 같은 값 하나를 검사하고 객체로 반환한다.
     *
     * @param response candidate Response
     * @return the checked response object / 검사한 응답 객체
     */
    public static JsObject checkResponse(JsValue response) {
        if (!(response instanceof JsObject)) {
            throw JsException.typeError("Argument is not a Response");
        }
        JsObject object = (JsObject) response;
        // 1. Content-Type 헤더가 정확히 application/wasm 이어야 한다.
        JsValue headersValue = object.get("headers", object);
        if (!(headersValue instanceof JsObject)) {
            throw JsException.typeError("Response has no headers");
        }
        JsObject headers = (JsObject) headersValue;
        // 실제 Headers 객체는 get 메서드로, 단순 객체는 프로퍼티로 헤더를 찾는다.
        JsValue getter = headers.get("get", headers);
        JsValue contentType = getter.isCallable()
                ? Ops.call(getter, headers, new JsValue[] { org.duckdns.hjow.swingwebpanel.js.JsString.of("content-type") })
                : headers.get("content-type", headers);
        if (contentType.isUndefined() || contentType.isNull()) {
            throw JsException.typeError("Response has no Content-Type");
        }
        String mime = Ops.toString(contentType).trim();
        if (!"application/wasm".equalsIgnoreCase(mime)) {
            // 매개변수가 붙은 MIME 은 허용하지 않는다.
            throw JsException.typeError("Response Content-Type is not application/wasm");
        }
        // 2. CORS-same-origin 이어야 한다.
        JsValue typeValue = object.get("type", object);
        String type = typeValue.isUndefined() ? "default" : Ops.toString(typeValue);
        if ("opaque".equals(type) || "error".equals(type) || "opaqueredirect".equals(type)) {
            throw JsException.typeError("Response is not CORS-same-origin");
        }
        // 3. 상태가 ok 여야 한다.
        double status = Ops.toNumber(object.get("status", object));
        if (status < 200 || status > 299) {
            throw JsException.typeError("Response status is not ok");
        }
        return object;
    }
}
