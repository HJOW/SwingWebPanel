package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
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
     * Implements {@code WebAssembly.compileStreaming(source)} (WebAssembly Web
     * API §2): waits for the source, checks the Response, consumes its body
     * once and compiles the bytes. Every failure rejects the returned promise.
     * {@code WebAssembly.compileStreaming(source)}(WebAssembly Web API §2)를
     * 구현한다: 원본을 기다리고, 응답을 검사하고, 본문을 한 번 소비하고, 바이트를
     * 컴파일한다. 모든 실패는 반환한 promise 를 거부한다.
     *
     * @param realm     realm / realm
     * @param source    Response or Promise of one / Response 또는 그 Promise
     * @param prototype Module.prototype for the result
     * @return promise of a Module / Module 의 promise
     */
    public static JsValue compileStreaming(final JsRealm realm, JsValue source, final JsObject prototype) {
        return streaming(realm, source, new StreamCompiler() {
            public JsValue compile(JsRealm r, byte[] bytes) {
                return WasmNamespace.compileModule(r, bytes, prototype);
            }
        });
    }

    /**
     * Turns the bytes of a checked Response into a JS result.
     * 검사한 Response 의 바이트를 JS 결과로 바꾼다.
     */
    public interface StreamCompiler {
        /**
         * Compiles or instantiates the bytes.
         * 바이트를 컴파일하거나 인스턴스화한다.
         *
         * @param realm realm / realm
         * @param bytes stable byte copy / 안정된 바이트 사본
         * @return the JS result / JS 결과
         */
        JsValue compile(JsRealm realm, byte[] bytes);
    }

    /**
     * Runs the streaming response algorithm with a pluggable byte consumer
     * (WebAssembly Web API §2). A discarded realm stops the completion.
     * 바꿀 수 있는 바이트 소비자로 스트리밍 응답 알고리즘을 실행한다
     * (WebAssembly Web API §2). 폐기된 realm 은 완료 작업을 멈춘다.
     *
     * @param realm    realm / realm
     * @param source   Response or Promise of one / Response 또는 그 Promise
     * @param compiler byte consumer / 바이트 소비자
     * @return promise of the consumer result / 소비자 결과의 promise
     */
    public static JsValue streaming(final JsRealm realm, JsValue source, final StreamCompiler compiler) {
        final org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability capability =
                org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop.newCapability(realm);
        if (isThenable(realm, source)) {
            org.duckdns.hjow.swingwebpanel.js.NativeFunction fulfilled =
                    new org.duckdns.hjow.swingwebpanel.js.NativeFunction(realm, "", 1,
                            new org.duckdns.hjow.swingwebpanel.js.NativeFunction.Call() {
                        public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                            start(r, org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0), capability, compiler);
                            return org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED;
                        }
                    });
            org.duckdns.hjow.swingwebpanel.js.NativeFunction rejected =
                    new org.duckdns.hjow.swingwebpanel.js.NativeFunction(realm, "", 1,
                            new org.duckdns.hjow.swingwebpanel.js.NativeFunction.Call() {
                        public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                            if (!r.isDiscarded()) {
                                reject(r, capability, org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0));
                            }
                            return org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED;
                        }
                    });
            Ops.invoke(realm, source, "then", new JsValue[] { fulfilled, rejected });
        } else {
            start(realm, source, capability, compiler);
        }
        return capability.getPromise();
    }

    /**
     * Checks the response and starts consuming its body.
     * 응답을 검사하고 본문 소비를 시작한다.
     *
     * @param realm      realm / realm
     * @param source     Response value / Response 값
     * @param capability result promise
     * @param compiler   byte consumer / 바이트 소비자
     */
    private static void start(final JsRealm realm, JsValue source,
            final org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability capability,
            final StreamCompiler compiler) {
        if (realm.isDiscarded()) {
            // 폐기된 realm 에서는 완료 작업을 시작하지 않는다.
            return;
        }
        try {
            JsObject response = checkResponse(source);
            JsValue body = Ops.invoke(realm, response, "arrayBuffer", new JsValue[0]);
            org.duckdns.hjow.swingwebpanel.js.NativeFunction fulfilled =
                    new org.duckdns.hjow.swingwebpanel.js.NativeFunction(realm, "", 1,
                            new org.duckdns.hjow.swingwebpanel.js.NativeFunction.Call() {
                        public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                            if (r.isDiscarded()) {
                                return org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED;
                            }
                            try {
                                byte[] bytes = WasmBufferSource.copy(org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0));
                                JsValue module = compiler.compile(r, bytes);
                                Ops.call(capability.getResolveFunction(),
                                        org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED, new JsValue[] { module });
                            } catch (org.duckdns.hjow.swingwebpanel.js.JsException failure) {
                                reject(r, capability, failure.getValue(r));
                            }
                            return org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED;
                        }
                    });
            org.duckdns.hjow.swingwebpanel.js.NativeFunction rejected =
                    new org.duckdns.hjow.swingwebpanel.js.NativeFunction(realm, "", 1,
                            new org.duckdns.hjow.swingwebpanel.js.NativeFunction.Call() {
                        public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                            if (!r.isDiscarded()) {
                                reject(r, capability, org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0));
                            }
                            return org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED;
                        }
                    });
            Ops.invoke(realm, body, "then", new JsValue[] { fulfilled, rejected });
        } catch (org.duckdns.hjow.swingwebpanel.js.JsException failure) {
            reject(realm, capability, failure.getValue(realm));
        }
    }

    /**
     * Rejects the result promise with one reason.
     * 결과 promise 를 이유와 함께 거부한다.
     *
     * @param realm      realm / realm
     * @param capability result promise
     * @param reason     rejection reason / 거부 이유
     */
    private static void reject(JsRealm realm,
            org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability capability, JsValue reason) {
        Ops.call(capability.getRejectFunction(), org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED,
                new JsValue[] { reason });
    }

    /**
     * Tells whether a value is a thenable.
     * 값이 thenable 인지 알려 준다.
     *
     * @param realm realm / realm
     * @param value value / 값
     * @return true when it has a callable then
     */
    private static boolean isThenable(JsRealm realm, JsValue value) {
        if (!(value instanceof JsObject)) {
            return false;
        }
        JsObject object = (JsObject) value;
        return object.get("then", object).isCallable();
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
