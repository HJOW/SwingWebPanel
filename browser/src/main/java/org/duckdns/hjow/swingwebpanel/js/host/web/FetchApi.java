package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequest;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.js.host.WebResponse;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/**
 * Installs the Fetch API (Fetch Standard, section 5): the global <code>fetch()</code> function and the <code>Request</code> and
 * <code>Response</code> interfaces with their Body mixin. <code>fetch()</code> builds a <code>Request</code>, hands a {@link WebRequest} to the
 * component's request layer (which applies User-Agent, extra headers, cookies by the credentials mode, the SSL hook, the scheme
 * policy, the HTTP cache and the same-origin policy with CORS) and resolves its promise with a <code>Response</code> after the
 * filtered HTTP headers arrive. Other resource kinds and integrity-checked responses may be buffered. It rejects with a
 * <code>TypeError</code> for a network error and with the signal's reason when an
 * <code>AbortSignal</code> aborts. A non-simple cross-origin request uses the request layer's CORS preflight. A request stream
 * with <code>duplex: "half"</code> is buffered up to 16 MiB before upload. A response can expose its bytes as a
 * <code>ReadableStream</code>. <code>keepalive</code> retains a repeatable request across navigation. Options
 * <code>redirect: "manual"</code> and <code>cache: "only-if-cached"</code> are rejected.
 * <p>
 * Fetch API 를 설치한다(Fetch 표준 5절): 전역 <code>fetch()</code> 함수와 Body mixin 을 가진 <code>Request</code>, <code>Response</code> 인터페이스.
 * <code>fetch()</code> 는 <code>Request</code> 를 만들고 컴포넌트의 요청 계층에 {@link WebRequest} 를 넘기며(요청 계층이 User-Agent, 추가 헤더, 자격 증명
 * 모드에 따른 쿠키, SSL 훅, 스킴 정책, HTTP 캐시, CORS 를 포함한 동일 출처 정책을 적용한다) 걸러진 HTTP 응답의 헤더가 도착하면 <code>Response</code>로
 * 이행한다. 다른 리소스 또는 무결성 검사 응답은 버퍼에 담을 수 있다. 네트워크 오류에는 <code>TypeError</code>로, 신호 중단에는 그 이유로 거부한다. 단순하지 않은 교차 오리진 요청은 CORS
 * 사전 요청으로 미리 알린다. 지원하지 않는 것은 무시하지 않고 솔직하게 알린다: <code>redirect: "manual"</code>, <code>cache: "only-if-cached"</code>.
 * <code>ReadableStream</code> 요청 본문은 <code>duplex: "half"</code> 와 함께 받아 16 MiB까지 반복 가능한 바이트로 먼저 모은다. 받은 응답 바이트는
 * <code>ReadableStream</code>으로 노출할 수 있다. <code>keepalive</code>는 반복 가능한 요청을 페이지 이동 뒤에도 유지한다.
 */
final class FetchApi {

    /**
     * The script object of a <code>Request</code>.
     * <p>
     * <code>Request</code> 의 스크립트 객체.
     */
    static final class RequestObject extends BodyApi.BodyObject {
        /** The absolute URL. / 절대 URL. */
        String url = "";

        /** The method. / 메서드. */
        String method = "GET";

        /** The mode: cors, same-origin or no-cors. / 모드: cors, same-origin, no-cors. */
        String mode = "cors";

        /** Fetch destination of an intercepted navigation, or empty for script requests. / 가로챈 탐색의 Fetch 대상이며 스크립트 요청이면 빈 문자열. */
        String destination = "";

        /** The credentials mode. / 자격 증명 모드. */
        String credentials = "same-origin";

        /** The cache mode. / 캐시 모드. */
        String cache = "default";

        /** The redirect mode. / 리디렉션 모드. */
        String redirect = "follow";

        /** The referrer: "client", "no-referrer" or a URL. / 참조: "client", "no-referrer" 또는 URL. */
        String referrer = "client";

        /** The referrer policy or "". / 참조 정책 또는 "". */
        String referrerPolicy = "";

        /** The integrity metadata. / 무결성 메타데이터. */
        String integrity = "";

        /** The keepalive flag. / keepalive 표시. */
        boolean keepalive;

        /** The signal. / 신호. */
        AbortSignal signal;

        /**
         * Creates an object.
         * <p>
         * 객체를 만든다.
         *
         * @param proto the prototype / 프로토타입
         */
        RequestObject(JsObject proto) {
            super(proto);
        }

    }

    /** Checks the upload duplex token. / 업로드 duplex 토큰을 확인한다.
     * @param value dictionary value / 사전 값
     * @return true for half-duplex / half-duplex 이면 true */
    private static boolean isHalfDuplex(JsValue value) {
        return !value.isUndefined() && "half".equals(Ops.toString(value));
    }

    /**
     * The script object of a <code>Response</code>.
     * <p>
     * <code>Response</code> 의 스크립트 객체.
     */
    static final class ResponseObject extends BodyApi.BodyObject {
        /** The response type. / 응답 종류. */
        String type = "default";
        /** Native response data kept beyond the script-visible opaque response. / 스크립트에 보이는 불투명 응답 외부에 보관하는 네이티브 응답 자료. */
        org.duckdns.hjow.swingwebpanel.net.ResourceResponse opaqueSource;

        /** The URL or "". / URL 또는 "". */
        String url = "";

        /** True if redirected. / 리디렉션되었으면 true. */
        boolean redirected;

        /** The status. / 상태. */
        int status = 200;

        /** The reason phrase. / 이유 문구. */
        String statusText = "";

        /**
         * Creates an object.
         * <p>
         * 객체를 만든다.
         *
         * @param proto the prototype / 프로토타입
         */
        ResponseObject(JsObject proto) {
            super(proto);
        }
    }

    /**
     * One running <code>fetch()</code> call: the promise, the request and the way to cancel it.
     * <p>
     * 실행 중인 <code>fetch()</code> 호출 하나: 프라미스, 요청, 취소 방법.
     */
    private final class Pending implements WebRequestSource.BodyCallback, ReadableStreamObject.Source {
        /** The promise. / 프라미스. */
        final Promises.Deferred deferred;

        /** The request object. / 요청 객체. */
        final RequestObject request;

        /** The network call. / 네트워크 호출. */
        WebRequestSource.Call call;

        /** The abort algorithm registered on the signal. / 신호에 등록한 중단 알고리즘. */
        Runnable abortStep;

        /** True after the request ends or is cancelled. / 요청이 끝나거나 취소되면 true. */
        volatile boolean done;

        /** Body stream once the response has been exposed on the realm thread. / 렐름 스레드에서 응답을 노출한 뒤의 본문 스트림. */
        ReadableStreamObject stream;

        /** Protects byte batches handed over from the request thread. / 요청 스레드가 넘기는 바이트 묶음을 보호한다. */
        private final Object bodyLock = new Object();
        /** Bytes awaiting one scheduled body task, guarded by bodyLock. / 한 본문 작업이 처리할 대기 바이트. bodyLock으로 보호한다. */
        private Deque<byte[]> chunks = new ArrayDeque<byte[]>();

        /**
         * Creates the record.
         * <p>
         * 기록을 만든다.
         *
         * @param deferred the promise / 프라미스
         * @param request  the request / 요청
         */
        Pending(Promises.Deferred deferred, RequestObject request) {
            this.deferred = deferred;
            this.request = request;
        }

        /**
         * Ignores heads from request services that do not deliver live body chunks.
         * <p>
         * 본문 청크를 실시간으로 전달하지 않는 요청 서비스의 머리는 무시한다.
         *
         * @param head the head / 머리
         */
        public void onHeaders(WebResponse head) {
        }

        /**
         * Accepts a filtered body and queues the response before its data chunks.
         * <p>
         * 걸러진 본문을 받고 데이터 청크 전에 응답을 큐에 넣는다.
         *
         * @param head response head / 응답 머리
         * @return a body sink, or null to use buffered completion / 본문 목적지. 버퍼 완료를 사용하면 null
         */
        public OutputStream onBody(final WebResponse head) {
            // 무결성 확인이 필요한 응답은 전체 바이트를 검증한 후 노출한다.
            if (done || request.integrity.length() != 0 || "HEAD".equals(request.method) || nullBodyStatus(head.getStatus())
                    || WebResponse.TYPE_OPAQUE.equals(head.getType())) {
                return null;
            }
            api.post(new Runnable() {
                /** Exposes the response before the body has ended. / 본문이 끝나기 전에 응답을 노출한다. */
                public void run() {
                    if (!done) {
                        ResponseObject response = fromWeb(head, true);
                        stream = api.streams.incoming();
                        stream.source = Pending.this;
                        response.stream = stream;
                        deferred.resolve(response);
                    }
                }
            });
            return new OutputStream() {
                /** Queues one byte. / 바이트 하나를 큐에 넣는다. */
                public void write(int value) {
                    write(new byte[] { (byte) value }, 0, 1);
                }

                /** Copies and queues incoming bytes in order. / 도착한 바이트를 복사해 순서대로 큐에 넣는다. */
                public void write(byte[] bytes, int offset, int length) {
                    int end = offset + length;
                    // HTTP 캐시에서 받은 큰 버퍼도 일반 네트워크 읽기와 같은 크기로 나눈다.
                    for (int start = offset; start < end && !done; ) {
                        int last = start + Math.min(8192, end - start);
                        postChunk(Arrays.copyOfRange(bytes, start, last));
                        start = last;
                    }
                }
            };
        }

        /**
         * Moves decoded bytes to the realm thread before creating the script-visible array.
         * <p>
         * 스크립트에서 볼 배열을 만들기 전에 디코딩한 바이트를 렐름 스레드로 옮긴다.
         *
         * @param bytes owned chunk / 소유한 청크
         */
        private void postChunk(final byte[] bytes) {
            synchronized (bodyLock) {
                if (done) {
                    return;
                }
                // 앞 청크가 예약한 작업이 남아 있으면 같은 묶음에 추가한다.
                boolean needsTask = chunks.isEmpty();
                chunks.addLast(bytes);
                if (!needsTask) {
                    return;
                }
            }
            api.post(new Runnable() {
                /** Delivers the current batch in arrival order. / 현재 묶음을 도착 순서대로 전달한다. */
                public void run() {
                    Deque<byte[]> batch;
                    synchronized (bodyLock) {
                        batch = chunks;
                        chunks = new ArrayDeque<byte[]>();
                    }
                    // 다음 묶음은 별도 작업에서 받고 이 묶음은 순서대로 전달한다.
                    while (!batch.isEmpty() && !done && stream != null && stream.acceptsChunks()) {
                        byte[] chunk = batch.removeFirst();
                        stream.enqueue(TypedArrays.newUint8Array(api.realm(), chunk), chunk.length);
                    }
                }
            });
        }

        /** The request thread submits chunks as they arrive. / 요청 스레드가 청크를 도착하는 대로 보낸다. */
        public void request() {
        }

        /**
         * Stops the HTTP transfer on reader cancellation.
         * <p>
         * 리더를 취소하면 HTTP 전송을 중단한다.
         *
         * @param reason cancellation reason / 취소 이유
         * @return fulfilled cancellation promise / 이행된 취소 프라미스
         */
        public JsValue cancel(JsValue reason) {
            end(true);
            return Promises.resolved(api.realm(), Js.UNDEFINED);
        }

        /**
         * Detaches the signal and the request handle, optionally cancelling the transfer.
         * <p>
         * 신호와 요청 핸들을 해제하고 필요한 경우 전송을 취소한다.
         *
         * @param cancelTransfer true to abort the connection / 연결을 중단하려면 true
         */
        void end(boolean cancelTransfer) {
            done = true;
            synchronized (bodyLock) {
                chunks.clear();
            }
            request.signal.removeAlgorithm(abortStep);
            if (call != null) {
                api.untrack(call);
                if (cancelTransfer) {
                    call.cancel();
                }
                call = null;
            }
        }

        /**
         * Ignores progress.
         * <p>
         * 진행 알림은 무시한다.
         *
         * @param loaded bytes / 바이트
         * @param total  length / 길이
         */
        public void onProgress(long loaded, long total) {
        }

        /**
         * Hands the result to the page thread.
         * <p>
         * 결과를 페이지 스레드에 넘긴다.
         *
         * @param response the response / 응답
         */
        public void onComplete(final WebResponse response) {
            api.post(new Runnable() {
                public void run() {
                    finish(Pending.this, response);
                }
            });
        }
    }

    /** The page APIs. / 페이지 API. */
    private final WebApis api;

    /** The body helper. / 본문 도우미. */
    private final BodyApi bodies;

    /** The prototype of requests. / 요청의 프로토타입. */
    private JsObject requestProto;

    /** The prototype of responses. / 응답의 프로토타입. */
    private JsObject responseProto;

    /**
     * Creates the installer.
     * <p>
     * 설치기를 만든다.
     *
     * @param api the page APIs / 페이지 API
     */
    FetchApi(WebApis api) {
        this.api = api;
        this.bodies = new BodyApi(api);
    }

    /**
     * Installs <code>Request</code>, <code>Response</code> and <code>fetch</code>.
     * <p>
     * <code>Request</code>, <code>Response</code>, <code>fetch</code> 를 설치한다.
     *
     * @param g the global object / 전역 객체
     */
    void install(JsObject g) {
        JsRealm realm = api.realm();
        Natives.ClassDef rq = Natives.defineClass(realm, g, "Request", 1, null, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                Natives.requireArgs(args, 1, "constructor", "Request");
                return newRequest(args[0], Js.arg(args, 1), Ops.getPrototypeFromConstructor(r, newTarget, requestProto));
            }
        });
        requestProto = rq.prototype;
        Natives.getter(realm, requestProto, "method", this, "requestMethod");
        Natives.getter(realm, requestProto, "url", this, "requestUrl");
        Natives.getter(realm, requestProto, "headers", this, "requestHeaders");
        Natives.getter(realm, requestProto, "destination", this, "requestDestination");
        Natives.getter(realm, requestProto, "referrer", this, "requestReferrer");
        Natives.getter(realm, requestProto, "referrerPolicy", this, "requestReferrerPolicy");
        Natives.getter(realm, requestProto, "mode", this, "requestMode");
        Natives.getter(realm, requestProto, "credentials", this, "requestCredentials");
        Natives.getter(realm, requestProto, "cache", this, "requestCache");
        Natives.getter(realm, requestProto, "redirect", this, "requestRedirect");
        Natives.getter(realm, requestProto, "integrity", this, "requestIntegrity");
        Natives.getter(realm, requestProto, "keepalive", this, "requestKeepalive");
        Natives.getter(realm, requestProto, "isReloadNavigation", this, "requestFalse");
        Natives.getter(realm, requestProto, "isHistoryNavigation", this, "requestFalse");
        Natives.getter(realm, requestProto, "signal", this, "requestSignal");
        Natives.getter(realm, requestProto, "duplex", this, "requestDuplex");
        Natives.method(realm, requestProto, "clone", 0, this, "requestClone");
        bodies.installMixin(requestProto);
        Natives.ClassDef rs = Natives.defineClass(realm, g, "Response", 0, null, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                return newResponse(Js.arg(args, 0), Js.arg(args, 1), Ops.getPrototypeFromConstructor(r, newTarget, responseProto));
            }
        });
        responseProto = rs.prototype;
        Natives.getter(realm, responseProto, "type", this, "responseType");
        Natives.getter(realm, responseProto, "url", this, "responseUrl");
        Natives.getter(realm, responseProto, "redirected", this, "responseRedirected");
        Natives.getter(realm, responseProto, "status", this, "responseStatus");
        Natives.getter(realm, responseProto, "ok", this, "responseOk");
        Natives.getter(realm, responseProto, "statusText", this, "responseStatusText");
        Natives.getter(realm, responseProto, "headers", this, "responseHeaders");
        Natives.method(realm, responseProto, "clone", 0, this, "responseClone");
        bodies.installMixin(responseProto);
        Natives.method(realm, rs.constructor, "error", 0, this, "staticError");
        Natives.method(realm, rs.constructor, "redirect", 1, this, "staticRedirect");
        Natives.method(realm, rs.constructor, "json", 1, this, "staticJson");
        g.defineBuiltin("fetch", Natives.function(realm, "fetch", 1, this, "fetch"));
    }

    // ------------------------------------------------------------------ Request

    /**
     * Reads a member of an init dictionary: undefined means "not present".
     * <p>
     * init 딕셔너리의 멤버를 읽는다. undefined 는 "없음"이다.
     *
     * @param init the dictionary object or null / 딕셔너리 객체 또는 null
     * @param key  the member name / 멤버 이름
     * @return the value, undefined if absent / 값. 없으면 undefined
     */
    private static JsValue member(JsObject init, String key) {
        return init == null ? Js.UNDEFINED : init.get(key);
    }

    /**
     * Checks an enumeration value.
     * <p>
     * 열거 값을 검사한다.
     *
     * @param v      the value / 값
     * @param name   the enumeration name for messages / 메시지용 열거 이름
     * @param allowed the allowed values / 허용 값
     * @return the string / 문자열
     */
    private static String enumValue(JsValue v, String name, String[] allowed) {
        String s = Ops.toString(v);
        // 허용 목록에 있는 값인지 확인한다.
        for (int i = 0; i < allowed.length; i++) {
            if (allowed[i].equals(s)) {
                return s;
            }
        }
        throw JsException.typeError("Failed to construct 'Request': The provided value '" + s + "' is not a valid enum value of type " + name + ".");
    }

    /**
     * Implements the <code>Request</code> constructor (Fetch Standard 5.4).
     * <p>
     * <code>Request</code> 생성자를 구현한다(Fetch 표준 5.4).
     *
     * @param input the URL or request / URL 또는 요청
     * @param init  the init dictionary / init 딕셔너리
     * @param proto the prototype / 프로토타입
     * @return the request / 요청
     */
    RequestObject newRequest(JsValue input, JsValue init, JsObject proto) {
        RequestObject r = new RequestObject(proto);
        RequestObject src = null;
        AbortSignal signal = null;
        String fallbackMode = null;
        if (input instanceof RequestObject) {
            src = (RequestObject) input;
            r.url = src.url;
            r.method = src.method;
            r.mode = src.mode;
            r.credentials = src.credentials;
            r.cache = src.cache;
            r.redirect = src.redirect;
            r.referrer = src.referrer;
            r.referrerPolicy = src.referrerPolicy;
            r.integrity = src.integrity;
            r.keepalive = src.keepalive;
            signal = src.signal;
        } else {
            String s = Natives.usv(input);
            String abs;
            UrlUtil.Parts parts;
            try {
                abs = api.resolve(s);
                parts = UrlUtil.parse(abs);
            } catch (IllegalArgumentException e) {
                throw JsException.typeError("Failed to construct 'Request': Failed to parse URL from " + s);
            }
            if (parts.userInfo != null && parts.userInfo.length() > 0) {
                throw JsException.typeError("Failed to construct 'Request': Request cannot be constructed from a URL that includes credentials: "
                        + s);
            }
            r.url = abs;
            fallbackMode = "cors";
        }
        JsObject dict = null;
        if (!init.isNullOrUndefined()) {
            if (!init.isObject()) {
                throw JsException.typeError("Failed to construct 'Request': The provided value is not of type 'RequestInit'.");
            }
            dict = (JsObject) init;
        }
        boolean initNonEmpty = false;
        String[] keys = { "method", "headers", "body", "referrer", "referrerPolicy", "mode", "credentials", "cache", "redirect", "integrity",
            "keepalive", "signal", "duplex", "priority", "window" };
        // 인식하는 멤버 중 undefined 가 아닌 것이 하나라도 있으면 init 은 비어 있지 않다.
        for (int i = 0; i < keys.length && dict != null; i++) {
            if (!dict.get(keys[i]).isUndefined()) {
                initNonEmpty = true;
            }
        }
        JsValue window = member(dict, "window");
        if (!window.isUndefined() && !window.isNull()) {
            throw JsException.typeError("Failed to construct 'Request': Window can only be null.");
        }
        if (initNonEmpty) {
            applyInit(r, dict, fallbackMode);
            JsValue sv = member(dict, "signal");
            if (!sv.isUndefined()) {
                if (sv.isNull()) {
                    signal = null;
                } else {
                    signal = AbortApi.signalOf(sv);
                    if (signal == null) {
                        throw JsException.typeError("Failed to construct 'Request': Failed to read the 'signal' property from 'RequestInit': "
                                + "Failed to convert value to 'AbortSignal'.");
                    }
                }
            }
        } else if (fallbackMode != null) {
            r.mode = fallbackMode;
        }
        List<AbortSignal> sources = new ArrayList<AbortSignal>();
        if (signal != null) {
            sources.add(signal);
        }
        r.signal = api.abort.dependent(sources);
        r.headers = api.headers.create(r.mode.equals("no-cors") ? "request-no-cors" : "request");
        if (r.mode.equals("no-cors") && !("GET".equals(r.method) || "HEAD".equals(r.method) || "POST".equals(r.method))) {
            throw JsException.typeError("Failed to construct 'Request': '" + r.method + "' is unsupported in no-cors mode.");
        }
        JsValue headersInit = member(dict, "headers");
        if (initNonEmpty) {
            if (!headersInit.isUndefined()) {
                if (headersInit instanceof HeadersApi.HeadersObject) {
                    List<String[]> l = ((HeadersApi.HeadersObject) headersInit).list;
                    // Headers 객체이면 그 목록의 헤더를 하나씩 덧붙인다.
                    for (int i = 0; i < l.size(); i++) {
                        r.headers.append(l.get(i)[0], l.get(i)[1]);
                    }
                } else {
                    api.headers.fill(r.headers, headersInit);
                }
            } else if (src != null) {
                // 새 모드가 요청 헤더에 다른 제한을 줄 수 있으므로 복사한 헤더도 새 guard 로 다시 덧붙인다.
                for (int i = 0; i < src.headers.list.size(); i++) {
                    r.headers.append(src.headers.list.get(i)[0], src.headers.list.get(i)[1]);
                }
            }
        } else if (src != null) {
            copyHeaders(src, r);
        }
        JsValue bodyInit = member(dict, "body");
        boolean hasInputBody = src != null && (src.hasRepeatableBody() || src.stream != null);
        boolean hasInitBody = initNonEmpty && !bodyInit.isNullOrUndefined();
        if ((hasInitBody || hasInputBody) && ("GET".equals(r.method) || "HEAD".equals(r.method))) {
            throw JsException.typeError("Failed to construct 'Request': Request with GET/HEAD method cannot have body.");
        }
        boolean streaming = hasInitBody ? bodyInit instanceof ReadableStreamObject
                : hasInputBody && src.stream != null && !src.hasRepeatableBody();
        if (streaming && (r.keepalive || WebRequest.MODE_NO_CORS.equals(r.mode))) {
            throw JsException.typeError("Failed to construct 'Request': ReadableStream uploads require CORS or same-origin mode and no keepalive.");
        }
        if (hasInitBody) {
            if (bodyInit instanceof ReadableStreamObject && !isHalfDuplex(member(dict, "duplex"))) {
                throw JsException.typeError("Failed to construct 'Request': duplex 'half' is required to send a ReadableStream body");
            }
            BodyApi.BodyData data = bodies.extractUpload(bodyInit);
            r.body = data.bytes;
            r.streaming = data.streaming;
            r.stream = data.stream;
            if (data.type != null && r.headers.get("content-type") == null) {
                r.headers.append("content-type", data.type);
            }
        } else if (hasInputBody) {
            if (src.unusable()) {
                throw JsException.typeError("Failed to construct 'Request': Cannot construct a Request with a Request object that has already "
                        + "been used.");
            }
            if (src.stream != null && !src.hasRepeatableBody()) {
                bodies.cloneBody(src, r);
            } else {
                r.body = src.body;
                r.streaming = src.streaming;
                bodies.consumeRepeatable(src);
            }
        }
        return r;
    }

    /** Converts a request input for Cache API operations without consuming existing Request bodies. / 기존 Request 본문을 소비하지 않고 Cache API용 요청 입력을 변환한다. */
    RequestObject cacheRequest(JsValue input) {
        return input instanceof RequestObject ? (RequestObject) input : newRequest(input, Js.UNDEFINED, requestProto);
    }

    /** Captures immutable request metadata independent of its realm. / 렐름에서 독립적인 불변 요청 메타데이터를 기록한다. */
    org.duckdns.hjow.swingwebpanel.storage.CacheStorage.Request snapshotRequest(RequestObject request) {
        return new org.duckdns.hjow.swingwebpanel.storage.CacheStorage.Request(request.url, request.method, request.headers.list,
                new String[] {request.referrer, request.referrerPolicy, request.mode, request.credentials, request.cache,
                        request.redirect, request.integrity, request.headers.guard}, request.keepalive);
    }

    /** Restores a bodyless cached request key into this realm. / 본문 없는 캐시 요청 키를 이 렐름에 복원한다. */
    RequestObject cachedRequest(org.duckdns.hjow.swingwebpanel.storage.CacheStorage.Request snapshot) {
        RequestObject request = new RequestObject(requestProto);
        String[] attributes = snapshot.attributes();
        request.url = snapshot.url;
        request.method = snapshot.method;
        request.referrer = attributes[0];
        request.referrerPolicy = attributes[1];
        request.mode = attributes[2];
        request.credentials = attributes[3];
        request.cache = attributes[4];
        request.redirect = attributes[5];
        request.integrity = attributes[6];
        request.headers = api.headers.create(snapshot.headers(), attributes[7]);
        request.keepalive = snapshot.keepAlive;
        request.signal = new AbortSignal(api);
        return request;
    }

    /** Creates the Response view used by WebAssembly streaming compilation. / WebAssembly 스트리밍 컴파일이 쓰는 Response 보기를 만든다.
     * @return adapter / 어댑터 */
    JsRealm.WasmResponseAdapter wasmResponses() {
        return new JsRealm.WasmResponseAdapter() {
            /** Returns a view of a Response of any realm. / 모든 렐름의 Response 보기를 반환한다. */
            public JsRealm.WasmResponse adapt(JsValue value) {
                if (!(value instanceof ResponseObject)) {
                    return null;
                }
                final ResponseObject response = (ResponseObject) value;
                return new JsRealm.WasmResponse() {
                    /** Returns the combined Content-Type. / 합친 Content-Type 을 반환한다. */
                    public String contentType() {
                        return response.headers.get("content-type");
                    }

                    /** Tells whether the body is readable. / 본문을 읽을 수 있는지 알려 준다. */
                    public boolean isCorsSameOrigin() {
                        return !"opaque".equals(response.type) && !"opaqueredirect".equals(response.type)
                                && !"error".equals(response.type);
                    }

                    /** Returns the HTTP status. / HTTP 상태를 반환한다. */
                    public int status() {
                        return response.status;
                    }

                    /** Consumes the body with the Fetch rules. / Fetch 규칙으로 본문을 소비한다. */
                    public JsValue arrayBuffer() {
                        return bodies.consume(response, 2);
                    }
                };
            }
        };
    }

    /** Reads a response body byte sequence for Cache.put, preserving Fetch's stream consumption rules. / Fetch 스트림 소비 규칙을 유지하며 Cache.put용 응답 바이트열을 읽는다. */
    JsValue readCacheBody(ResponseObject response) {
        return bodies.consume(response, 2);
    }

    /** Restores an independent Fetch response and body for the current realm. / 현재 렐름용으로 독립적인 Fetch 응답과 본문을 복원한다. */
    ResponseObject cachedResponse(org.duckdns.hjow.swingwebpanel.storage.CacheStorage.Response snapshot) {
        ResponseObject response = new ResponseObject(responseProto);
        response.url = snapshot.url;
        response.type = snapshot.type;
        response.status = snapshot.status;
        response.statusText = snapshot.statusText;
        response.redirected = snapshot.redirected;
        response.opaqueSource = snapshot.opaqueSource;
        response.headers = api.headers.create(snapshot.headers(), snapshot.guard);
        response.body = snapshot.bytes();
        return response;
    }

    /** Creates an immutable-header Request for a controlled resource fetch. / 제어하는 리소스 요청에 불변 헤더의 Request를 만든다. */
    RequestObject serviceWorkerRequest(org.duckdns.hjow.swingwebpanel.net.ResourceRequest source) {
        RequestObject request = newRequest(Js.str(source.getUrl()), Js.UNDEFINED, requestProto);
        request.method = source.getMethod();
        request.referrer = source.getReferrer() == null ? "no-referrer" : source.getReferrer();
        request.credentials = !source.isSendCredentials() ? "omit" : source.isSameOriginCredentialsOnly() ? "same-origin" : "include";
        request.destination = source.getServiceWorkerDestination();
        String mode = source.getServiceWorkerMode();
        if (mode != null) {
            request.mode = mode;
        }
        if ("navigate".equals(mode)) {
            request.redirect = "manual";
        } else if (source.getFetchRedirect() != null) {
            request.redirect = source.getFetchRedirect();
        }
        List<String[]> headers = new ArrayList<String[]>();
        Map<String, String> author = source.getCorsAuthorHeaders();
        boolean hasType = false;
        for (Map.Entry<String, String> header : author.entrySet()) { // 호스트의 전용 헤더를 제외하고 원래 작성자 헤더만 노출한다.
            hasType |= "content-type".equalsIgnoreCase(header.getKey());
            headers.add(new String[] {header.getKey(), header.getValue()});
        }
        if (source.getBodyContentType() != null && !hasType) {
            headers.add(new String[] {"content-type", source.getBodyContentType()});
        }
        // Worker가 본문을 읽더라도 응답을 넘겨받지 않은 요청의 원본은 계속 전송할 수 있어야 한다.
        byte[] body = source.getBody();
        request.body = body == null ? null : body.clone();
        request.streaming = source.getStreamingBody();
        request.headers = api.headers.create(headers, "immutable");
        return request;
    }

    /**
     * Copies the headers of one request to another without validation.
     * <p>
     * 요청 하나의 헤더를 검증 없이 다른 요청에 복사한다.
     *
     * @param from the source / 원본
     * @param to   the target / 대상
     */
    private static void copyHeaders(RequestObject from, RequestObject to) {
        // 헤더 목록의 항목을 복사해 서로 영향을 주지 않게 한다.
        for (int i = 0; i < from.headers.list.size(); i++) {
            to.headers.list.add(new String[] { from.headers.list.get(i)[0], from.headers.list.get(i)[1] });
        }
    }

    /**
     * Applies the members of a <code>RequestInit</code> that change the request's own fields.
     * <p>
     * 요청 자신의 필드를 바꾸는 <code>RequestInit</code> 멤버를 적용한다.
     *
     * @param r            the request / 요청
     * @param dict         the dictionary / 딕셔너리
     * @param fallbackMode the mode when init has none, or null / init 에 없을 때의 모드. 없으면 null
     */
    private void applyInit(RequestObject r, JsObject dict, String fallbackMode) {
        JsValue v = dict.get("referrer");
        if (!v.isUndefined()) {
            String ref = Natives.usv(v);
            if (ref.length() == 0) {
                r.referrer = "no-referrer";
            } else {
                String abs;
                try {
                    abs = api.resolve(ref);
                } catch (IllegalArgumentException e) {
                    throw JsException.typeError("Failed to construct 'Request': Invalid referrer URL: " + ref);
                }
                boolean sameOrigin = Origin.of(api.documentUrl()).isSameOrigin(Origin.of(abs));
                r.referrer = "about:client".equals(abs) || !sameOrigin ? "client" : abs;
            }
        }
        v = dict.get("referrerPolicy");
        if (!v.isUndefined()) {
            r.referrerPolicy = enumValue(v, "ReferrerPolicy", new String[] { "", "no-referrer", "no-referrer-when-downgrade", "same-origin",
                "origin", "strict-origin", "origin-when-cross-origin", "strict-origin-when-cross-origin", "unsafe-url" });
        }
        v = dict.get("mode");
        if (!v.isUndefined()) {
            String m = enumValue(v, "RequestMode", new String[] { "navigate", "same-origin", "no-cors", "cors" });
            if ("navigate".equals(m)) {
                throw JsException.typeError("Failed to construct 'Request': Cannot construct a Request with a RequestInit whose mode member is "
                        + "set as 'navigate'.");
            }
            r.mode = m;
        } else if (fallbackMode != null) {
            r.mode = fallbackMode;
        }
        v = dict.get("credentials");
        if (!v.isUndefined()) {
            r.credentials = enumValue(v, "RequestCredentials", new String[] { "omit", "same-origin", "include" });
        }
        v = dict.get("cache");
        if (!v.isUndefined()) {
            r.cache = enumValue(v, "RequestCache", new String[] { "default", "no-store", "reload", "no-cache", "force-cache", "only-if-cached" });
        }
        if ("only-if-cached".equals(r.cache) && !"same-origin".equals(r.mode)) {
            throw JsException.typeError("Failed to construct 'Request': 'only-if-cached' can be set only with 'same-origin' mode");
        }
        v = dict.get("redirect");
        if (!v.isUndefined()) {
            r.redirect = enumValue(v, "RequestRedirect", new String[] { "follow", "error", "manual" });
        }
        v = dict.get("integrity");
        if (!v.isUndefined()) {
            r.integrity = Ops.toString(v);
        }
        v = dict.get("keepalive");
        if (!v.isUndefined()) {
            r.keepalive = Ops.toBoolean(v);
        }
        v = dict.get("method");
        if (!v.isUndefined()) {
            String m = Natives.byteString(v, "constructor", "Request");
            if (!HeaderRules.isToken(m)) {
                throw JsException.typeError("Failed to construct 'Request': '" + m + "' is not a valid HTTP method.");
            }
            if (HeaderRules.isForbiddenMethod(m)) {
                throw JsException.typeError("Failed to construct 'Request': '" + m + "' HTTP method is unsupported.");
            }
            r.method = HeaderRules.normalizeMethod(m);
        }
        v = dict.get("duplex");
        if (!v.isUndefined()) {
            enumValue(v, "RequestDuplex", new String[] { "half" });
        }
        v = dict.get("priority");
        if (!v.isUndefined()) {
            enumValue(v, "RequestPriority", new String[] { "high", "low", "auto" });
        }
    }

    /**
     * Returns <code>request.method</code>.
     * <p>
     * <code>request.method</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the method / 메서드
     */
    JsValue requestMethod(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, RequestObject.class).method);
    }

    /**
     * Returns <code>request.url</code>.
     * <p>
     * <code>request.url</code> 을 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the URL / URL
     */
    JsValue requestUrl(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, RequestObject.class).url);
    }

    /**
     * Returns <code>request.headers</code>.
     * <p>
     * <code>request.headers</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the headers object / headers 객체
     */
    JsValue requestHeaders(JsValue self, JsValue[] args) {
        return Natives.self(self, RequestObject.class).headers;
    }

    /**
     * Returns the Fetch destination, or an empty string for a script request.
     * <p>
     * Fetch 대상을 반환한다. 스크립트 요청에는 빈 문자열을 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return destination / 대상
     */
    JsValue requestDestination(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, RequestObject.class).destination);
    }

    /**
     * Returns <code>request.referrer</code>.
     * <p>
     * <code>request.referrer</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the referrer text / 참조 문자열
     */
    JsValue requestReferrer(JsValue self, JsValue[] args) {
        String r = Natives.self(self, RequestObject.class).referrer;
        return Js.str("no-referrer".equals(r) ? "" : "client".equals(r) ? "about:client" : r);
    }

    /**
     * Returns <code>request.referrerPolicy</code>.
     * <p>
     * <code>request.referrerPolicy</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the policy / 정책
     */
    JsValue requestReferrerPolicy(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, RequestObject.class).referrerPolicy);
    }

    /**
     * Returns <code>request.mode</code>.
     * <p>
     * <code>request.mode</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the mode / 모드
     */
    JsValue requestMode(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, RequestObject.class).mode);
    }

    /**
     * Returns <code>request.credentials</code>.
     * <p>
     * <code>request.credentials</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the credentials mode / 자격 증명 모드
     */
    JsValue requestCredentials(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, RequestObject.class).credentials);
    }

    /**
     * Returns <code>request.cache</code>.
     * <p>
     * <code>request.cache</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the cache mode / 캐시 모드
     */
    JsValue requestCache(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, RequestObject.class).cache);
    }

    /**
     * Returns <code>request.redirect</code>.
     * <p>
     * <code>request.redirect</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the redirect mode / 리디렉션 모드
     */
    JsValue requestRedirect(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, RequestObject.class).redirect);
    }

    /**
     * Returns <code>request.integrity</code>.
     * <p>
     * <code>request.integrity</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the metadata / 메타데이터
     */
    JsValue requestIntegrity(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, RequestObject.class).integrity);
    }

    /**
     * Returns <code>request.keepalive</code>.
     * <p>
     * <code>request.keepalive</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the flag / 표시
     */
    JsValue requestKeepalive(JsValue self, JsValue[] args) {
        return Js.bool(Natives.self(self, RequestObject.class).keepalive);
    }

    /**
     * Returns false: a request created by a page is never a navigation request.
     * <p>
     * false 를 반환한다: 페이지가 만든 요청은 이동 요청이 아니다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return false / false
     */
    JsValue requestFalse(JsValue self, JsValue[] args) {
        Natives.self(self, RequestObject.class);
        return Js.FALSE;
    }

    /**
     * Returns <code>request.signal</code>.
     * <p>
     * <code>request.signal</code> 을 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the signal / 신호
     */
    JsValue requestSignal(JsValue self, JsValue[] args) {
        return api.bridge().toJs(Natives.self(self, RequestObject.class).signal);
    }

    /**
     * Returns <code>request.duplex</code>.
     * <p>
     * <code>request.duplex</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return "half" / "half"
     */
    JsValue requestDuplex(JsValue self, JsValue[] args) {
        Natives.self(self, RequestObject.class);
        return Js.str("half");
    }

    /**
     * Implements <code>request.clone()</code>.
     * <p>
     * <code>request.clone()</code> 을 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the copy / 복사본
     */
    JsValue requestClone(JsValue self, JsValue[] args) {
        RequestObject s = Natives.self(self, RequestObject.class);
        if (s.unusable()) {
            throw JsException.typeError("Failed to execute 'clone' on 'Request': Request body is already used");
        }
        RequestObject c = new RequestObject(requestProto);
        c.url = s.url;
        c.method = s.method;
        c.mode = s.mode;
        c.destination = s.destination;
        c.credentials = s.credentials;
        c.cache = s.cache;
        c.redirect = s.redirect;
        c.referrer = s.referrer;
        c.referrerPolicy = s.referrerPolicy;
        c.integrity = s.integrity;
        c.keepalive = s.keepalive;
        bodies.cloneBody(s, c);
        List<AbortSignal> sources = new ArrayList<AbortSignal>();
        sources.add(s.signal);
        c.signal = api.abort.dependent(sources);
        c.headers = api.headers.create(s.headers.guard);
        // 헤더 목록을 복사한다.
        for (int i = 0; i < s.headers.list.size(); i++) {
            c.headers.list.add(new String[] { s.headers.list.get(i)[0], s.headers.list.get(i)[1] });
        }
        return c;
    }

    // ------------------------------------------------------------------ Response

    /**
     * Tells whether a status is a null body status.
     * <p>
     * 상태가 본문 없는 상태인지 알려 준다.
     *
     * @param status the status / 상태
     * @return true for 101, 103, 204, 205 and 304 / 101, 103, 204, 205, 304 이면 true
     */
    private static boolean nullBodyStatus(int status) {
        return status == 101 || status == 103 || status == 204 || status == 205 || status == 304;
    }

    /**
     * Applies a <code>ResponseInit</code> (Fetch Standard "initialize a response").
     * <p>
     * <code>ResponseInit</code> 을 적용한다(Fetch 표준 "initialize a response").
     *
     * @param r    the response / 응답
     * @param init the init value / init 값
     * @param body the extracted body or null / 뽑아낸 본문 또는 null
     */
    private void initResponse(ResponseObject r, JsValue init, BodyApi.BodyData body) {
        JsObject dict = null;
        if (!init.isNullOrUndefined()) {
            if (!init.isObject()) {
                throw JsException.typeError("Failed to construct 'Response': The provided value is not of type 'ResponseInit'.");
            }
            dict = (JsObject) init;
        }
        int status = 200;
        JsValue sv = member(dict, "status");
        if (!sv.isUndefined()) {
            status = Ops.toUint16(sv);
        }
        if (status < 200 || status > 599) {
            throw JsException.rangeError("Failed to construct 'Response': The status provided (" + status + ") is outside the range [200, 599].");
        }
        String text = "";
        JsValue tv = member(dict, "statusText");
        if (!tv.isUndefined()) {
            text = Natives.byteString(tv, "constructor", "Response");
            // 이유 문구는 탭, 가시 ASCII, 확장 문자만 가질 수 있다.
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (!(c == '\t' || (c >= 0x20 && c <= 0x7E) || c >= 0x80)) {
                    throw JsException.typeError("Failed to construct 'Response': Invalid statusText");
                }
            }
        }
        r.status = status;
        r.statusText = text;
        JsValue hv = member(dict, "headers");
        if (!hv.isUndefined()) {
            if (hv instanceof HeadersApi.HeadersObject) {
                List<String[]> l = ((HeadersApi.HeadersObject) hv).list;
                // Headers 객체이면 그 목록의 헤더를 하나씩 덧붙인다.
                for (int i = 0; i < l.size(); i++) {
                    r.headers.append(l.get(i)[0], l.get(i)[1]);
                }
            } else {
                api.headers.fill(r.headers, hv);
            }
        }
        if (body != null) {
            if (nullBodyStatus(status)) {
                throw JsException.typeError("Failed to construct 'Response': Response with null body status cannot have body");
            }
            r.body = body.bytes;
            if (body.type != null && r.headers.get("content-type") == null) {
                r.headers.append("content-type", body.type);
            }
        }
    }

    /**
     * Implements the <code>Response</code> constructor.
     * <p>
     * <code>Response</code> 생성자를 구현한다.
     *
     * @param body  the body value / 본문 값
     * @param init  the init value / init 값
     * @param proto the prototype / 프로토타입
     * @return the response / 응답
     */
    private ResponseObject newResponse(JsValue body, JsValue init, JsObject proto) {
        ResponseObject r = new ResponseObject(proto);
        r.headers = api.headers.create("response");
        if (body instanceof ReadableStreamObject) {
            ReadableStreamObject stream = (ReadableStreamObject) body;
            initResponse(r, init, null);
            if (nullBodyStatus(r.status) || stream.reader != null || stream.disturbed) {
                throw JsException.typeError("Response cannot use a stream that is unavailable for the body");
            }
            r.stream = stream;
        } else {
            initResponse(r, init, body.isNullOrUndefined() ? null : bodies.extract(body));
        }
        return r;
    }

    /**
     * Creates the <code>Response</code> that <code>fetch()</code> resolves with.
     * <p>
     * <code>fetch()</code> 가 이행 값으로 주는 <code>Response</code> 를 만든다.
     *
     * @param w          the filtered web response / 걸러진 웹 응답
     * @param noBodyData true if the request was HEAD, so that no body exists / 요청이 HEAD 여서 본문이 없으면 true
     * @return the response object / 응답 객체
     */
    private ResponseObject fromWeb(WebResponse w, boolean noBodyData) {
        ResponseObject r = new ResponseObject(responseProto);
        r.type = w.getType();
        r.opaqueSource = w.getOpaqueSource();
        r.url = w.getUrl();
        r.redirected = w.isRedirected();
        r.status = w.getStatus();
        r.statusText = w.getStatusText();
        r.headers = api.headers.create(w.getHeaders(), "immutable");
        boolean none = noBodyData || nullBodyStatus(r.status) || WebResponse.TYPE_OPAQUE.equals(w.getType());
        r.body = none ? null : w.getBody();
        return r;
    }

    /**
     * Returns <code>response.type</code>.
     * <p>
     * <code>response.type</code> 을 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the type / 종류
     */
    JsValue responseType(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, ResponseObject.class).type);
    }

    /**
     * Returns <code>response.url</code>.
     * <p>
     * <code>response.url</code> 을 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the URL without the fragment / 프래그먼트 없는 URL
     */
    JsValue responseUrl(JsValue self, JsValue[] args) {
        return Js.str(UrlUtil.stripFragment(Natives.self(self, ResponseObject.class).url));
    }

    /**
     * Returns <code>response.redirected</code>.
     * <p>
     * <code>response.redirected</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the flag / 표시
     */
    JsValue responseRedirected(JsValue self, JsValue[] args) {
        return Js.bool(Natives.self(self, ResponseObject.class).redirected);
    }

    /**
     * Returns <code>response.status</code>.
     * <p>
     * <code>response.status</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the status / 상태
     */
    JsValue responseStatus(JsValue self, JsValue[] args) {
        return Js.num(Natives.self(self, ResponseObject.class).status);
    }

    /**
     * Returns <code>response.ok</code>.
     * <p>
     * <code>response.ok</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return true for 200..299 / 200..299 이면 true
     */
    JsValue responseOk(JsValue self, JsValue[] args) {
        int s = Natives.self(self, ResponseObject.class).status;
        return Js.bool(s >= 200 && s <= 299);
    }

    /**
     * Returns <code>response.statusText</code>.
     * <p>
     * <code>response.statusText</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the reason phrase / 이유 문구
     */
    JsValue responseStatusText(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, ResponseObject.class).statusText);
    }

    /**
     * Returns <code>response.headers</code>.
     * <p>
     * <code>response.headers</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the headers object / headers 객체
     */
    JsValue responseHeaders(JsValue self, JsValue[] args) {
        return Natives.self(self, ResponseObject.class).headers;
    }

    /**
     * Implements <code>response.clone()</code>.
     * <p>
     * <code>response.clone()</code> 을 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the copy / 복사본
     */
    JsValue responseClone(JsValue self, JsValue[] args) {
        ResponseObject s = Natives.self(self, ResponseObject.class);
        if (s.unusable()) {
            throw JsException.typeError("Failed to execute 'clone' on 'Response': Response body is already used");
        }
        ResponseObject c = new ResponseObject(responseProto);
        c.type = s.type;
        c.opaqueSource = s.opaqueSource;
        c.url = s.url;
        c.redirected = s.redirected;
        c.status = s.status;
        c.statusText = s.statusText;
        bodies.cloneBody(s, c);
        c.headers = api.headers.create(s.headers.guard);
        // 헤더 목록을 복사한다.
        for (int i = 0; i < s.headers.list.size(); i++) {
            c.headers.list.add(new String[] { s.headers.list.get(i)[0], s.headers.list.get(i)[1] });
        }
        return c;
    }

    /**
     * Implements <code>Response.error()</code>.
     * <p>
     * <code>Response.error()</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the network error response / 네트워크 오류 응답
     */
    JsValue staticError(JsValue self, JsValue[] args) {
        ResponseObject r = new ResponseObject(responseProto);
        r.type = "error";
        r.status = 0;
        r.headers = api.headers.create("immutable");
        return r;
    }

    /**
     * Implements <code>Response.redirect(url, status)</code>.
     * <p>
     * <code>Response.redirect(url, status)</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the redirect response / 리디렉션 응답
     */
    JsValue staticRedirect(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 1, "redirect", "Response");
        String abs;
        try {
            abs = api.resolve(Natives.usv(args[0]));
        } catch (IllegalArgumentException e) {
            throw JsException.typeError("Failed to execute 'redirect' on 'Response': Invalid URL");
        }
        int status = args.length > 1 && !args[1].isUndefined() ? Ops.toUint16(args[1]) : 302;
        if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) {
            throw JsException.rangeError("Failed to execute 'redirect' on 'Response': Invalid status code");
        }
        ResponseObject r = new ResponseObject(responseProto);
        r.status = status;
        r.headers = api.headers.create("immutable");
        r.headers.list.add(new String[] { "location", abs });
        return r;
    }

    /**
     * Implements <code>Response.json(data, init)</code>.
     * <p>
     * <code>Response.json(data, init)</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the response / 응답
     */
    JsValue staticJson(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 1, "json", "Response");
        JsValue text = Ops.invoke(api.realm(), api.realm().getIntrinsic("%JSON%"), "stringify", new JsValue[] { args[0] });
        if (text.isUndefined()) {
            throw JsException.typeError("Failed to execute 'json' on 'Response': The data is not JSON serializable");
        }
        ResponseObject r = new ResponseObject(responseProto);
        r.headers = api.headers.create("response");
        initResponse(r, Js.arg(args, 1), new BodyApi.BodyData(Encodings.utf8(Ops.toString(text)), "application/json"));
        return r;
    }

    // ------------------------------------------------------------------ fetch()

    /**
     * Implements <code>fetch(input, init)</code>.
     * <p>
     * <code>fetch(input, init)</code> 을 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the promise of a response / 응답의 프라미스
     */
    JsValue fetch(JsValue self, JsValue[] args) {
        JsRealm realm = api.realm();
        final Promises.Deferred d = Promises.create(realm);
        final RequestObject req;
        try {
            Natives.requireArgs(args, 1, "fetch", "Window");
            req = newRequest(args[0], Js.arg(args, 1), requestProto);
        } catch (JsException e) {
            d.reject(e.getValue(realm));
            return d.promise;
        }
        if (req.signal.isAborted()) {
            d.reject(req.signal.getReason());
            return d.promise;
        }
        if ("manual".equals(req.redirect)) {
            d.reject(JsException.typeError("Failed to fetch: redirect mode 'manual' is not supported").getValue(realm));
            return d.promise;
        }
        if ("only-if-cached".equals(req.cache)) {
            d.reject(JsException.typeError("Failed to fetch: cache mode 'only-if-cached' is not supported").getValue(realm));
            return d.promise;
        }
        final WebRequestSource source = api.source();
        if (source == null || api.scheduler() == null) {
            realm.getConsole().message("error", "Failed to fetch " + req.url + ": network access is not available");
            d.reject(JsException.typeError("Failed to fetch").getValue(realm));
            return d.promise;
        }
        final Pending p = new Pending(d, req);
        p.abortStep = new Runnable() {
            public void run() {
                abortFetch(p);
            }
        };
        req.signal.addAlgorithm(p.abortStep);
        if (req.stream != null && !req.hasRepeatableBody()) {
            bodies.bufferUpload(req, new BodyApi.UploadReady() {
                public void ready(byte[] bytes, JsValue error) {
                    if (p.done) {
                        return;
                    }
                    if (error != null) {
                        req.signal.removeAlgorithm(p.abortStep);
                        d.reject(error);
                    } else {
                        startFetch(source, p, d);
                    }
                }
            });
        } else {
            bodies.consumeRepeatable(req);
            startFetch(source, p, d);
        }
        return d.promise;
    }

    /** Starts the network request after a repeatable body exists. / 반복 가능한 본문이 생긴 뒤 네트워크 요청을 시작한다. */
    private void startFetch(WebRequestSource source, Pending p, Promises.Deferred d) {
        try {
            p.call = source.start(toWebRequest(p.request), p);
        } catch (RuntimeException e) {
            p.request.signal.removeAlgorithm(p.abortStep);
            api.realm().getConsole().message("error", "Failed to fetch " + p.request.url + ": " + e.getMessage());
            d.reject(JsException.typeError("Failed to fetch").getValue(api.realm()));
            return;
        }
        if (!p.request.keepalive) {
            api.track(p.call);
        }
    }

    /**
     * Builds the request for the component's request layer.
     * <p>
     * 컴포넌트의 요청 계층에 줄 요청을 만든다.
     *
     * @param r the request object / 요청 객체
     * @return the web request / 웹 요청
     */
    private WebRequest toWebRequest(RequestObject r) {
        WebRequest w = new WebRequest(r.url).setMethod(r.method).setCredentials(r.credentials).setMode(r.mode).setCache(r.cache)
                .setRedirect(r.redirect).setReferrerPolicy(r.referrerPolicy).setKeepalive(r.keepalive).setApi(WebRequest.Api.FETCH);
        w.setPreloadDestination(WebRequest.PreloadDestination.FETCH).setIntegrity(r.integrity);
        w.setReferrer("no-referrer".equals(r.referrer) ? WebRequest.REFERRER_NONE : "client".equals(r.referrer) ? WebRequest.REFERRER_CLIENT : r.referrer);
        Map<String, String[]> combined = new LinkedHashMap<String, String[]>();
        String contentType = null;
        // 같은 이름의 헤더 값은 ", " 로 합쳐 하나로 보낸다. 본문의 Content-Type 은 본문과 함께 넘긴다.
        for (int i = 0; i < r.headers.list.size(); i++) {
            String n = r.headers.list.get(i)[0];
            String v = r.headers.list.get(i)[1];
            if ("content-type".equals(n) && r.hasRepeatableBody()) {
                contentType = contentType == null ? v : contentType + ", " + v;
                continue;
            }
            String[] old = combined.get(n);
            if (old == null) {
                combined.put(n, new String[] { n, v });
            } else {
                old[1] = old[1] + ", " + v;
            }
        }
        // 합친 헤더를 요청에 옮긴다.
        for (String[] h : combined.values()) {
            w.addHeader(h[0], h[1]);
        }
        if (r.streaming == null) {
            w.setBody(r.body, contentType);
        } else {
            w.setStreamingBody(r.streaming, contentType);
        }
        return w;
    }

    /**
     * The abort step of a <code>fetch()</code>: reject the promise and cancel the network call.
     * <p>
     * <code>fetch()</code> 의 중단 단계: 프라미스를 reject 하고 네트워크 호출을 취소한다.
     *
     * @param p the call / 호출
     */
    private void abortFetch(Pending p) {
        if (p.done) {
            return;
        }
        p.end(true);
        JsValue reason = p.request.signal.getReason();
        // 헤더를 이미 전달한 경우에는 그 응답의 본문 읽기에 중단 이유를 알린다.
        if (p.stream != null) {
            p.stream.error(reason);
        } else if (p.call == null && p.request.stream != null) {
            p.request.stream.cancel(reason);
            p.deferred.reject(reason);
        } else {
            p.deferred.reject(reason);
        }
    }

    /**
     * Settles the promise of a <code>fetch()</code> when its response arrived (runs as a page task).
     * <p>
     * 응답이 도착하면 <code>fetch()</code> 의 프라미스를 확정한다(페이지 작업으로 실행).
     *
     * @param p        the call / 호출
     * @param response the filtered response / 걸러진 응답
     */
    private void finish(Pending p, WebResponse response) {
        if (p.done) {
            return;
        }
        p.end(false);
        if (response.isError()) {
            api.realm().getConsole().message("error", "Failed to fetch " + p.request.url + ": " + response.getErrorMessage());
            JsValue error = JsException.typeError("Failed to fetch").getValue(api.realm());
            if (p.stream != null) {
                p.stream.error(error);
            } else {
                p.deferred.reject(error);
            }
            return;
        }
        if (p.stream != null) {
            p.stream.close();
            return;
        }
        if (p.request.integrity.length() > 0 && (WebResponse.TYPE_OPAQUE.equals(response.getType()) || !integrityOk(p.request.integrity, response.getBody()))) {
            api.realm().getConsole().message("error", "Failed to find a valid digest in the 'integrity' attribute for resource '" + p.request.url
                    + "' with computed digest");
            p.deferred.reject(JsException.typeError("Failed to fetch").getValue(api.realm()));
            return;
        }
        p.deferred.resolve(fromWeb(response, "HEAD".equals(p.request.method)));
    }

    /**
     * Checks subresource integrity metadata (Subresource Integrity, "does response match metadataList"): the strongest of the listed
     * algorithms (sha512, sha384, sha256) is computed over the body and must equal one of the digests that name it. Metadata without a
     * recognized token always matches, as the standard says.
     * <p>
     * 하위 리소스 무결성 메타데이터를 검사한다(Subresource Integrity, "does response match metadataList"): 나열된 알고리즘 중 가장 강한 것(sha512, sha384,
     * sha256)을 본문에 대해 계산하여 그 알고리즘을 쓴 다이제스트 중 하나와 같아야 한다. 인식하는 토큰이 없는 메타데이터는 표준대로 항상 일치한다.
     *
     * @param metadata the integrity attribute value / integrity 속성 값
     * @param body     the body bytes / 본문 바이트
     * @return true if the body matches / 본문이 일치하면 true
     */
    static boolean integrityOk(String metadata, byte[] body) {
        return SubresourceIntegrity.parse(metadata).matches(body);
    }
}
