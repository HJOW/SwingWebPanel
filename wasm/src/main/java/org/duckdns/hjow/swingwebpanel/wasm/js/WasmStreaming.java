package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;

/**
 * "Compile a potential WebAssembly response" (WebAssembly Web API §2). The
 * source may be a Response or a promise of one. The host adapter of the realm
 * recognises Response objects; before the body is consumed its Content-Type must
 * be exactly {@code application/wasm} (case-insensitive, surrounding HTTP
 * whitespace removed, no parameters), the response CORS-same-origin and its
 * status ok. A failure is a TypeError, and a body failure keeps its reason.
 * <p>
 * "compile a potential WebAssembly response"(WebAssembly Web API §2)다. 원본은
 * Response 또는 그 프라미스다. realm 의 호스트 어댑터가 Response 객체를 알아보며,
 * 본문을 소비하기 전에 Content-Type 이 정확히 {@code application/wasm}(대소문자
 * 무관, 앞뒤 HTTP 공백 제거, 매개변수 없음)이고 응답이 CORS-same-origin 이며 상태가
 * ok 여야 한다. 실패는 TypeError 이고 본문 실패는 그 이유를 유지한다.
 */
public final class WasmStreaming {

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WasmStreaming() {
    }

    /** Continues with the bytes of a checked response. / 검사한 응답의 바이트로 계속한다. */
    interface Consumer {
        /**
         * Continues the compilation.
         * 컴파일을 계속한다.
         *
         * @param realm realm / realm
         * @param bytes stable byte copy / 안정된 바이트 사본
         * @param result promise to settle / 결정할 프라미스
         */
        void accept(JsRealm realm, byte[] bytes, PromiseCapability result);
    }

    /**
     * Runs the streaming algorithm.
     * 스트리밍 알고리즘을 실행한다.
     *
     * @param realm    realm / realm
     * @param source   Response or promise of one / Response 또는 그 프라미스
     * @param consumer byte consumer / 바이트 소비자
     * @return result promise / 결과 프라미스
     */
    static JsValue run(final JsRealm realm, JsValue source, final Consumer consumer) {
        final PromiseCapability capability = PromiseInterop.newCapability(realm);
        try {
            // "a promise resolved with source" 가 이행된 뒤에 검사한다.
            then(realm, source, new Reaction() {
                /** Checks the response and consumes its body. / 응답을 검사하고 본문을 소비한다. */
                public void react(JsRealm r, JsValue value) {
                    consume(r, value, capability, consumer);
                }
            }, capability);
        } catch (JsException failure) {
            reject(capability, failure.getValue(realm));
        }
        return capability.getPromise();
    }

    /** Reaction to a fulfilled promise. / 이행된 프라미스에 대한 반응. */
    private interface Reaction {
        /** Handles the value. / 값을 처리한다.
         * @param realm realm / realm
         * @param value fulfillment value / 이행 값 */
        void react(JsRealm realm, JsValue value);
    }

    /** Attaches reactions; rejections and exceptions reject the result. / 반응을 연결한다. 거부와 예외는 결과를 거부한다.
     * @param realm realm / realm
     * @param promise promise / 프라미스
     * @param reaction fulfillment handler / 이행 처리기
     * @param capability result / 결과 */
    private static void then(final JsRealm realm, JsValue promise, final Reaction reaction,
            final PromiseCapability capability) {
        NativeFunction fulfilled = new NativeFunction(realm, "", 1, new NativeFunction.Call() {
            /** Runs the reaction unless the realm is gone. / realm 이 남아 있으면 반응을 실행한다. */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                if (!r.isDiscarded()) {
                    try {
                        reaction.react(r, Js.arg(args, 0));
                    } catch (JsException failure) {
                        reject(capability, failure.getValue(r));
                    }
                }
                return Js.UNDEFINED;
            }
        });
        NativeFunction rejected = new NativeFunction(realm, "", 1, new NativeFunction.Call() {
            /** Propagates the rejection reason. / 거부 이유를 전달한다. */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                if (!r.isDiscarded()) {
                    reject(capability, Js.arg(args, 0));
                }
                return Js.UNDEFINED;
            }
        });
        PromiseInterop.await(realm, promise, fulfilled, rejected);
    }

    /** Checks a response and consumes its body once. / 응답을 검사하고 본문을 한 번 소비한다.
     * @param realm realm / realm
     * @param value response value / 응답 값
     * @param capability result / 결과
     * @param consumer byte consumer / 바이트 소비자 */
    private static void consume(JsRealm realm, JsValue value, final PromiseCapability capability,
            final Consumer consumer) {
        JsRealm.WasmResponse response = check(realm, value);
        then(realm, response.arrayBuffer(), new Reaction() {
            /** Compiles the received bytes. / 받은 바이트를 컴파일한다. */
            public void react(JsRealm r, JsValue body) {
                consumer.accept(r, WasmBufferSource.copy(body), capability);
            }
        }, capability);
    }

    /**
     * Applies the response checks of the algorithm.
     * 알고리즘의 응답 검사를 적용한다.
     *
     * @param realm realm / realm
     * @param value candidate Response / Response 후보
     * @return host view / 호스트 보기
     */
    public static JsRealm.WasmResponse check(JsRealm realm, JsValue value) {
        JsRealm.WasmResponseAdapter adapter = realm.getWasmResponseAdapter();
        JsRealm.WasmResponse response = adapter == null ? null : adapter.adapt(value);
        if (response == null) {
            throw JsException.typeError("Argument is not a Response");
        }
        String mime = response.contentType();
        if (mime == null || !"application/wasm".equalsIgnoreCase(stripHttpWhitespace(mime))) {
            throw JsException.typeError("Response Content-Type is not application/wasm");
        }
        if (!response.isCorsSameOrigin()) {
            throw JsException.typeError("Response is not CORS-same-origin");
        }
        int status = response.status();
        if (status < 200 || status > 299) {
            throw JsException.typeError("Response status is not ok");
        }
        return response;
    }

    /** Removes leading and trailing HTTP tab or space bytes. / 앞뒤 HTTP 탭·공백을 제거한다.
     * @param value header value / 헤더 값
     * @return stripped value / 제거한 값 */
    private static String stripHttpWhitespace(String value) {
        int start = 0;
        int end = value.length();
        // 앞의 공백을 건너뛴다.
        while (start < end && (value.charAt(start) == ' ' || value.charAt(start) == '\t')) {
            start++;
        }
        // 뒤의 공백을 건너뛴다.
        while (end > start && (value.charAt(end - 1) == ' ' || value.charAt(end - 1) == '\t')) {
            end--;
        }
        return value.substring(start, end);
    }

    /** Rejects the result. / 결과를 거부한다.
     * @param capability result / 결과
     * @param reason reason / 이유 */
    private static void reject(PromiseCapability capability, JsValue reason) {
        Ops.call(capability.getRejectFunction(), Js.UNDEFINED, new JsValue[] { reason });
    }
}
