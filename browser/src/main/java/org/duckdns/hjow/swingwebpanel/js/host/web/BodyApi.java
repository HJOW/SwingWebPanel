package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.ByteArrayOutputStream;
import java.io.UnsupportedEncodingException;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequest;
import org.duckdns.hjow.swingwebpanel.net.ContentType;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.RequestBody;

/**
 * The body support that <code>Request</code> and <code>Response</code> share (Fetch Standard, sections 5.2 and 5.3): extracting the bytes and the
 * content type from a <code>BodyInit</code> value (string, <code>Blob</code>, buffer, <code>FormData</code>, <code>URLSearchParams</code>), and the
 * <em>Body mixin</em> (<code>bodyUsed</code>, <code>text()</code>, <code>json()</code>, <code>arrayBuffer()</code>, <code>bytes()</code>, <code>blob()</code>,
 * <code>formData()</code>) that reads the body once, as a promise. When a body is buffered, the stream serves byte chunks from the same
 * immutable data and shares the body mixin's consumption state.
 * <p>
 * <code>Request</code> 와 <code>Response</code> 가 공유하는 본문 지원(Fetch 표준 5.2절, 5.3절): <code>BodyInit</code> 값(문자열, <code>Blob</code>, 버퍼,
 * <code>FormData</code>, <code>URLSearchParams</code>)에서 바이트와 콘텐츠 타입을 뽑는 일, 본문을 프라미스로 한 번 읽는 <em>Body mixin</em>
 * (<code>bodyUsed</code>, <code>text()</code>, <code>json()</code>, <code>arrayBuffer()</code>, <code>bytes()</code>, <code>blob()</code>, <code>formData()</code>).
 * 버퍼에 담긴 본문은 같은 변경 불가 데이터에서 바이트 청크를 제공하고 스트림과 body mixin이 소비 상태를 공유한다.
 */
final class BodyApi {

    /**
     * Bytes and content type of an extracted body.
     * <p>
     * 뽑아낸 본문의 바이트와 콘텐츠 타입.
     */
    static final class BodyData {
        /** The bytes. / 바이트. */
        final byte[] bytes;

        /** Repeatable bytes for a body that the transport can stream. / 전송 계층에서 스트리밍할 수 있는 반복 본문. */
        final RequestBody streaming;
        /** Script upload stream, or null. / 스크립트 업로드 스트림. 없으면 null. */
        final ReadableStreamObject stream;

        /** The content type or null. / 콘텐츠 타입 또는 null. */
        final String type;

        /**
         * Creates the pair.
         * <p>
         * 쌍을 만든다.
         *
         * @param bytes the bytes / 바이트
         * @param type  the type or null / 타입 또는 null
         */
        BodyData(byte[] bytes, String type) {
            this.bytes = bytes;
            this.streaming = null;
            this.stream = null;
            this.type = type;
        }

        /** Creates a streamed body and its content type. / 스트리밍 본문과 콘텐츠 타입을 만든다.
         * @param streaming the repeatable body / 반복 본문
         * @param type content type or null / 콘텐츠 타입 또는 null */
        BodyData(RequestBody streaming, String type) {
            this.bytes = null;
            this.streaming = streaming;
            this.stream = null;
            this.type = type;
        }

        /** Creates a script upload stream body. / 스크립트 업로드 스트림 본문을 만든다.
         * @param stream upload stream / 업로드 스트림
         * @param type content type or null / 콘텐츠 타입 또는 null */
        BodyData(ReadableStreamObject stream, String type) {
            this.bytes = null;
            this.streaming = null;
            this.stream = stream;
            this.type = type;
        }

        /** Returns exact length for upload events. / 업로드 이벤트에 사용할 정확한 길이를 반환한다.
         * @return length in bytes / 바이트 길이 */
        long length() {
            if (stream != null) {
                return -1;
            }
            return streaming == null ? bytes.length : streaming.getLength();
        }

        /** Applies the body without reading a streamed payload. / 스트리밍 데이터를 읽지 않고 요청에 본문을 적용한다.
         * @param request outgoing request / 보낼 요청
         * @param contentType resolved request content type / 최종 요청 콘텐츠 타입 */
        void applyTo(WebRequest request, String contentType) {
            if (streaming == null) {
                request.setBody(bytes, contentType);
            } else {
                request.setStreamingBody(streaming, contentType);
            }
        }

    }

    /** Completion of script upload-stream buffering. / 스크립트 업로드 스트림 버퍼링 완료. */
    interface UploadReady {
        /** Continues with a byte representation or reports the stream error. / 바이트 표현으로 계속하거나 스트림 오류를 알린다.
         * @param bytes buffered bytes, or null / 버퍼 바이트 또는 null
         * @param error failure, or null / 실패 값 또는 null */
        void ready(byte[] bytes, JsValue error);
    }

    /**
     * The common base of <code>Request</code> and <code>Response</code> objects: their headers and the body that can be read once.
     * <p>
     * <code>Request</code> 와 <code>Response</code> 객체의 공통 기반: 헤더와 한 번 읽을 수 있는 본문.
     */
    static class BodyObject extends JsObject {
        /** The body bytes, or null if there is no body. / 본문 바이트. 본문이 없으면 null. */
        byte[] body;

        /** Immutable body sent directly by the transport. / 전송 계층이 직접 보내는 변경 불가 본문. */
        RequestBody streaming;

        /** Stream exposed by the body getter, created on demand for repeatable data. / 본문 게터가 노출하는 스트림. 반복 가능한 자료에서는 필요할 때 만든다. */
        ReadableStreamObject stream;

        /** True after the body was read. / 본문을 읽은 뒤에는 true. */
        boolean used;

        /** The headers. / 헤더. */
        HeadersApi.HeadersObject headers;

        /**
         * Creates the object.
         * <p>
         * 객체를 만든다.
         *
         * @param proto the prototype / 프로토타입
         */
        BodyObject(JsObject proto) {
            super(proto);
        }

        /** Checks for source bytes that can be read independently of the exposed stream. / 노출한 스트림과 독립적으로 읽을 수 있는 본문인지 확인한다.
         * @return true if there is a repeatable body / 반복 가능한 본문이 있으면 true */
        boolean hasRepeatableBody() {
            return body != null || streaming != null;
        }

        /**
         * Tells whether the body cannot be read any more.
         * <p>
         * 본문을 더 읽을 수 없는지 알려 준다.
         *
         * @return true if the body was used or is locked / 본문이 사용됐거나 잠겨 있으면 true
         */
        boolean unusable() {
            return used || (stream != null && (stream.disturbed || stream.reader != null));
        }
    }

    /** The page APIs. / 페이지 API. */
    private final WebApis api;

    /**
     * Gathers the input chunks for a one-shot Body mixin conversion.
     * <p>
     * 한 번 실행하는 body mixin 변환에 쓸 입력 청크를 모은다.
     */
    private final class Collector extends BodyStreamReader {
        /** Body whose headers provide the conversion metadata. / 변환에 필요한 정보를 헤더로 제공하는 본문. */
        private final BodyObject body;
        /** Body mixin conversion to apply. / 적용할 body mixin 변환. */
        private final int kind;
        /** Bounded aggregate body buffer. / 크기를 제한한 전체 본문 버퍼. */
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        /** Pending result of the conversion. / 변환의 대기 결과. */
        final Promises.Deferred result;

        /**
         * Locks the body stream for full consumption.
         * <p>
         * 전체 소비를 위해 본문 스트림을 잠근다.
         *
         * @param body stream-owning body / 스트림을 소유한 본문
         * @param kind requested conversion / 요청한 변환
         */
        Collector(BodyObject body, int kind) {
            super(api.streams, body.stream);
            this.body = body;
            this.kind = kind;
            result = Promises.create(api.realm());
        }

        /** Continues reading until the stream ends. / 스트림이 끝날 때까지 계속 읽는다. */
        boolean needsData() {
            return true;
        }

        /** Adds safe-sized byte chunks to the conversion buffer. / 크기가 한도 이내인 바이트 청크를 변환 버퍼에 추가한다. */
        void accept(byte[] chunk) {
            if ((long) bytes.size() + chunk.length > FetchLimits.DEFAULT_MAX_MEMORY_BYTES) {
                throw JsException.rangeError("The body is too large to read into memory");
            }
            bytes.write(chunk, 0, chunk.length);
        }

        /** Converts the entire body or rejects on error. / 본문 전체를 변환하거나 오류로 거부한다. */
        void finish(JsValue error) {
            if (error != null) {
                result.reject(error);
                return;
            }
            try {
                result.resolve(convert(body, bytes.toByteArray(), kind));
            } catch (JsException e) {
                result.reject(e.getValue(api.realm()));
            }
        }

    }

    /** Buffers one script upload stream before the repeatable network request starts. / 반복 가능한 네트워크 요청을 시작하기 전에 스크립트 업로드 스트림을 버퍼에 담는다. */
    private final class UploadCollector extends BodyStreamReader {
        /** Enclosing body. / 본문 객체. */
        private final BodyObject body;
        /** Completion target. / 완료 대상. */
        private final UploadReady ready;
        /** Bounded byte buffer. / 크기를 제한한 바이트 버퍼. */
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        /** Starts the internal reader. / 내부 리더를 시작한다.
         * @param body upload body / 업로드 본문
         * @param ready completion / 완료 */
        UploadCollector(BodyObject body, UploadReady ready) {
            super(api.streams, body.stream);
            this.body = body;
            this.ready = ready;
        }

        /** Continues while the stream remains active. / 스트림이 활성인 동안 계속한다. */
        boolean needsData() {
            return true;
        }

        /** Copies a bounded upload chunk. / 제한 안의 업로드 청크를 복사한다. */
        void accept(byte[] chunk) {
            // 업로드 스트림은 네트워크 재시도와 이력 복원을 위해 반복 가능한 표현으로 바꾸므로 메모리 한도를 넘기지 않는다.
            if ((long) bytes.size() + chunk.length > FetchLimits.DEFAULT_MAX_MEMORY_BYTES) {
                throw JsException.rangeError("A ReadableStream request body is too large to buffer");
            }
            bytes.write(chunk, 0, chunk.length);
        }

        /** Stores the immutable bytes and continues the fetch. / 변경 불가 바이트를 보관하고 fetch를 계속한다. */
        void finish(JsValue error) {
            if (error == null) {
                body.body = bytes.toByteArray();
                body.streaming = null;
                ready.ready(body.body, null);
            } else {
                ready.ready(null, error);
            }
        }
    }

    /**
     * Creates the helper.
     * <p>
     * 도우미를 만든다.
     *
     * @param api the page APIs / 페이지 API
     */
    BodyApi(WebApis api) {
        this.api = api;
    }

    /**
     * Extracts the bytes and the content type of a body value: a string (also any other value, converted to a string), a
     * <code>Blob</code>, an <code>ArrayBuffer</code>, a typed array, a <code>DataView</code>, a <code>FormData</code> or a <code>URLSearchParams</code>.
     * <p>
     * 본문 값에서 바이트와 콘텐츠 타입을 뽑는다: 문자열(다른 값도 문자열로 변환), <code>Blob</code>, <code>ArrayBuffer</code>, 형식화 배열,
     * <code>DataView</code>, <code>FormData</code>, <code>URLSearchParams</code>.
     *
     * @param v the value, neither null nor undefined / 값. null 과 undefined 가 아니다
     * @return the data / 데이터
     */
    BodyData extract(JsValue v) {
        return extract(v, false);
    }

    /** Extracts a body for transport, keeping file-backed values repeatable. / 파일을 사용하는 값을 반복 전송할 수 있게 유지해 본문을 뽑는다.
     * @param v body value / 본문 값
     * @return body and content type / 본문과 콘텐츠 타입 */
    BodyData extractUpload(JsValue v) {
        return extract(v, true);
    }

    /** Extracts a body in the representation supported by the caller. / 호출자가 지원하는 표현으로 본문을 뽑는다.
     * @param v body value / 본문 값
     * @param streaming whether the caller can stream a replayable body / 호출자가 반복 본문을 스트리밍할 수 있는지 여부
     * @return body and content type / 본문과 콘텐츠 타입 */
    private BodyData extract(JsValue v, boolean streaming) {
        if (v instanceof ReadableStreamObject) {
            if (streaming) {
                return new BodyData((ReadableStreamObject) v, null);
            }
            throw JsException.typeError("A ReadableStream cannot be used as a body here");
        }
        if (v instanceof BlobApi.BlobObject) {
            BlobApi.BlobObject b = (BlobApi.BlobObject) v;
            String type = b.type.length() == 0 ? null : b.type;
            return streaming ? new BodyData(b.requestBody(), type) : new BodyData(b.bytes(), type);
        }
        if (Natives.bufferSource(v, false)) {
            return new BodyData(TypedArrays.copyBytes(v), null);
        }
        if (v instanceof FormDataApi.FormDataObject) {
            String boundary = api.forms.newBoundary();
            FormDataApi.FormDataObject form = (FormDataApi.FormDataObject) v;
            String type = "multipart/form-data; boundary=" + boundary;
            return streaming ? new BodyData(FormDataApi.multipartBody(form.entries, boundary), type)
                    : new BodyData(FormDataApi.multipart(form.entries, boundary), type);
        }
        if (v instanceof SearchParamsApi.ParamsObject) {
            return new BodyData(Encodings.utf8(Encodings.formSerialize(((SearchParamsApi.ParamsObject) v).list)),
                    "application/x-www-form-urlencoded;charset=UTF-8");
        }
        return new BodyData(Encodings.utf8(Natives.usv(v)), "text/plain;charset=UTF-8");
    }

    /**
     * Installs the body mixin members on a prototype.
     * <p>
     * 프로토타입에 body mixin 멤버를 설치한다.
     *
     * @param proto the prototype of <code>Request</code> or <code>Response</code> / <code>Request</code> 나 <code>Response</code> 의 프로토타입
     */
    void installMixin(JsObject proto) {
        Natives.getter(api.realm(), proto, "body", this, "bodyStream");
        Natives.getter(api.realm(), proto, "bodyUsed", this, "bodyUsed");
        Natives.method(api.realm(), proto, "arrayBuffer", 0, this, "arrayBuffer");
        Natives.method(api.realm(), proto, "blob", 0, this, "blob");
        Natives.method(api.realm(), proto, "bytes", 0, this, "bytes");
        Natives.method(api.realm(), proto, "formData", 0, this, "formData");
        Natives.method(api.realm(), proto, "json", 0, this, "json");
        Natives.method(api.realm(), proto, "text", 0, this, "text");
    }

    /**
     * Returns the stream of a body, or null when no body exists.
     * <p>
     * 본문의 스트림을 반환한다. 본문이 없으면 null을 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the stream or null / 스트림 또는 null
     */
    JsValue bodyStream(JsValue self, JsValue[] args) {
        ReadableStreamObject stream = getOrCreateBodyStream(Natives.self(self, BodyObject.class));
        return stream == null ? Js.NULL : stream;
    }

    /** Gets the stream, creating a reader source for repeatable bytes first if necessary. / 필요하면 반복 본문용 소스를 만들고 스트림을 반환한다.
     * @param body request or response body / 요청 또는 응답 본문
     * @return body stream or null / 본문 스트림 또는 null */
    private ReadableStreamObject getOrCreateBodyStream(BodyObject body) {
        if (body.stream == null && body.hasRepeatableBody()) {
            body.stream = body.streaming == null ? api.streams.buffered(body.body, body.used)
                    : api.streams.replayable(body.streaming, body.used);
        }
        return body.stream;
    }

    /**
     * Marks a repeatable body as consumed through the body mixin or handed over to a request.
     * <p>
     * 반복 가능한 본문을 body mixin에서 소비했거나 요청으로 넘겼다고 표시한다.
     *
     * @param body the enclosing request or response / 본문을 가진 요청 또는 응답
     */
    void consumeRepeatable(BodyObject body) {
        if (body.hasRepeatableBody()) {
            body.used = true;
            if (body.stream != null) {
                api.streams.consumeBuffered(body.stream);
            }
        }
    }

    /**
     * Clones an unused body. An already exposed stream stays locked as the source of the two independent branches.
     * <p>
     * 사용하지 않은 본문을 복제한다. 노출했던 스트림은 두 개의 독립적인 갈래에 대한 원본으로 잠긴다.
     *
     * @param original the original body / 원본 본문
     * @param copy the copy that receives the other branch / 다른 갈래를 받는 복제본
     */
    void cloneBody(BodyObject original, BodyObject copy) {
        copy.body = original.body;
        copy.streaming = original.streaming;
        if (original.stream == null) {
            return;
        }

        // 변경 불가 본문은 갈래마다 독립적으로 읽을 수 있으므로 청크를 복제 대기열에 쌓지 않는다.
        if (original.hasRepeatableBody()) {
            api.streams.lock(original.stream);
            original.stream = null;
        } else {
            BodyStreamTee tee = new BodyStreamTee(api.streams, original.stream);
            original.stream = tee.first.stream;
            copy.stream = tee.second.stream;
        }
    }

    /** Buffers a consumed upload stream for the repeatable network request. / 반복 가능한 네트워크 요청을 위해 소비한 업로드 스트림을 버퍼링한다.
     * @param body upload body / 업로드 본문
     * @param ready completion / 완료 */
    void bufferUpload(BodyObject body, UploadReady ready) {
        if (body.stream == null || body.stream.disturbed || body.stream.reader != null) {
            ready.ready(null, JsException.typeError("Cannot read the request body stream").getValue(api.realm()));
            return;
        }
        body.used = true;
        UploadCollector collector = new UploadCollector(body, ready);
        collector.request();
    }

    /**
     * Returns <code>bodyUsed</code>.
     * <p>
     * <code>bodyUsed</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return true if the body was read / 본문을 읽었으면 true
     */
    JsValue bodyUsed(JsValue self, JsValue[] args) {
        BodyObject o = Natives.self(self, BodyObject.class);
        return Js.bool(o.used || (o.stream != null && o.stream.disturbed));
    }

    /**
     * Implements <code>arrayBuffer()</code>.
     * <p>
     * <code>arrayBuffer()</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return a promise / 프라미스
     */
    JsValue arrayBuffer(JsValue self, JsValue[] args) {
        return consume(self, 2);
    }

    /**
     * Implements <code>blob()</code>.
     * <p>
     * <code>blob()</code> 을 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return a promise / 프라미스
     */
    JsValue blob(JsValue self, JsValue[] args) {
        return consume(self, 3);
    }

    /**
     * Implements <code>bytes()</code>.
     * <p>
     * <code>bytes()</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return a promise / 프라미스
     */
    JsValue bytes(JsValue self, JsValue[] args) {
        return consume(self, 4);
    }

    /**
     * Implements <code>formData()</code>.
     * <p>
     * <code>formData()</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return a promise / 프라미스
     */
    JsValue formData(JsValue self, JsValue[] args) {
        return consume(self, 5);
    }

    /**
     * Implements <code>json()</code>.
     * <p>
     * <code>json()</code> 을 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return a promise / 프라미스
     */
    JsValue json(JsValue self, JsValue[] args) {
        return consume(self, 1);
    }

    /**
     * Implements <code>text()</code>.
     * <p>
     * <code>text()</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return a promise / 프라미스
     */
    JsValue text(JsValue self, JsValue[] args) {
        return consume(self, 0);
    }

    /**
     * The "consume body" algorithm: reads the body once and converts it.
     * <p>
     * "consume body" 알고리즘: 본문을 한 번 읽어 변환한다.
     *
     * @param self this value / this 값
     * @param kind 0 text, 1 json, 2 arrayBuffer, 3 blob, 4 bytes, 5 formData / 0 text, 1 json, 2 arrayBuffer, 3 blob, 4 bytes, 5 formData
     * @return the promise / 프라미스
     */
    JsValue consume(JsValue self, int kind) {
        if (!(self instanceof BodyObject)) {
            return Promises.rejectedTypeError(api.realm(), "Illegal invocation");
        }
        BodyObject o = (BodyObject) self;
        if (o.unusable()) {
            return Promises.rejectedTypeError(api.realm(), "Failed to execute body method: body stream is locked or disturbed");
        }
        // 이미 전체 읽기 한도를 넘은 것으로 확인되면 파일을 열기 전에 소비를 확정한다.
        if (o.streaming != null && o.streaming.getLength() > FetchLimits.DEFAULT_MAX_MEMORY_BYTES) {
            consumeRepeatable(o);
            return Promises.rejected(api.realm(), JsException.rangeError("The body is too large to read into memory").getValue(api.realm()));
        }
        // 본문 변환을 요청한 경우에만 스트림의 모든 청크를 모은다.
        if (o.streaming != null || (o.body == null && o.stream != null)) {
            getOrCreateBodyStream(o);
            Collector collector = new Collector(o, kind);
            collector.request();
            return collector.result.promise;
        }
        consumeRepeatable(o);
        byte[] bytes = o.body == null ? new byte[0] : o.body;
        try {
            return Promises.resolved(api.realm(), convert(o, bytes, kind));
        } catch (JsException e) {
            return Promises.rejected(api.realm(), e.getValue(api.realm()));
        }
    }

    /**
     * Converts body bytes to the requested form.
     * <p>
     * 본문 바이트를 요청한 형태로 바꾼다.
     *
     * @param o     the object (for its content type) / 객체(콘텐츠 타입용)
     * @param bytes the bytes / 바이트
     * @param kind  the kind of {@link #consume} / {@link #consume} 의 종류
     * @return the script value / 스크립트 값
     */
    private JsValue convert(BodyObject o, byte[] bytes, int kind) {
        switch (kind) {
        case 0:
            return Js.str(Encodings.utf8Decode(bytes));
        case 1:
            return parseJson(Js.str(Encodings.utf8Decode(bytes)));
        case 2:
            return TypedArrays.newArrayBufferCopy(api.realm(), bytes, 0, bytes.length);
        case 3:
            return api.blobs.newBlob(bytes, mimeOf(o));
        case 4:
            return TypedArrays.newUint8Array(api.realm(), bytes.clone());
        default:
            return formDataOf(o, bytes);
        }
    }

    /**
     * Parses JSON text with the realm's own <code>JSON.parse</code>.
     * <p>
     * realm 자신의 <code>JSON.parse</code> 로 JSON 텍스트를 해석한다.
     *
     * @param text the text / 텍스트
     * @return the parsed value / 해석한 값
     */
    private JsValue parseJson(JsValue text) {
        return Ops.invoke(api.realm(), api.realm().getIntrinsic("%JSON%"), "parse", new JsValue[] { text });
    }

    /**
     * Returns the MIME type for <code>blob()</code>: the Content-Type of the headers in the serialized form, or "".
     * <p>
     * <code>blob()</code> 의 MIME 타입을 반환한다: 헤더의 Content-Type 을 직렬화한 형태 또는 "".
     *
     * @param o the object / 객체
     * @return the type / 타입
     */
    static String mimeOf(BodyObject o) {
        String raw = o.headers == null ? null : o.headers.get("content-type");
        if (raw == null) {
            return "";
        }
        ContentType ct = ContentType.parse(raw);
        if (ct.getMime() == null || ct.getMime().length() == 0) {
            return "";
        }
        return ct.getCharset() == null ? ct.getMime() : ct.getMime() + ";charset=" + ct.getCharset().toLowerCase();
    }

    /**
     * Parses a body as form data according to its content type.
     * <p>
     * 본문을 콘텐츠 타입에 따라 폼 데이터로 해석한다.
     *
     * @param o     the object / 객체
     * @param bytes the bytes / 바이트
     * @return a <code>FormData</code> object / <code>FormData</code> 객체
     */
    private JsValue formDataOf(BodyObject o, byte[] bytes) {
        String raw = o.headers == null ? null : o.headers.get("content-type");
        ContentType ct = ContentType.parse(raw == null ? "" : raw);
        FormDataApi.FormDataObject f = api.forms.create();
        if ("multipart/form-data".equals(ct.getMime())) {
            String boundary = boundaryOf(raw);
            if (boundary == null || !parseMultipart(bytes, boundary, f.entries)) {
                throw JsException.typeError("Failed to fetch: could not parse the multipart body");
            }
        } else if ("application/x-www-form-urlencoded".equals(ct.getMime())) {
            List<String[]> pairs = Encodings.formParse(Encodings.utf8Decode(bytes));
            // 해석한 쌍을 문자열 항목으로 옮긴다.
            for (int i = 0; i < pairs.size(); i++) {
                f.entries.add(new Object[] { pairs.get(i)[0], pairs.get(i)[1] });
            }
        } else {
            throw JsException.typeError("Failed to fetch: the content type is neither multipart/form-data nor "
                    + "application/x-www-form-urlencoded");
        }
        return f;
    }

    /**
     * Extracts the <code>boundary</code> parameter of a multipart content type.
     * <p>
     * multipart 콘텐츠 타입의 <code>boundary</code> 매개변수를 뽑는다.
     *
     * @param contentType the header value / 헤더 값
     * @return the boundary or null / 경계 또는 null
     */
    private static String boundaryOf(String contentType) {
        String lower = contentType.toLowerCase();
        int at = lower.indexOf("boundary=");
        if (at < 0) {
            return null;
        }
        String rest = contentType.substring(at + "boundary=".length()).trim();
        if (rest.startsWith("\"")) {
            int end = rest.indexOf('"', 1);
            return end < 0 ? null : rest.substring(1, end);
        }
        int semi = rest.indexOf(';');
        String b = semi < 0 ? rest : rest.substring(0, semi);
        return b.trim().length() == 0 ? null : b.trim();
    }

    /**
     * Parses a <code>multipart/form-data</code> body into entries.
     * <p>
     * <code>multipart/form-data</code> 본문을 항목으로 해석한다.
     *
     * @param bytes    the body / 본문
     * @param boundary the boundary / 경계
     * @param out      receives the entries / 항목을 받는다
     * @return false if the body is malformed / 본문이 올바르지 않으면 false
     */
    private boolean parseMultipart(byte[] bytes, String boundary, List<Object[]> out) {
        String all;
        try {
            all = new String(bytes, "ISO-8859-1");
        } catch (UnsupportedEncodingException e) {
            return false;
        }
        String delimiter = "--" + boundary;
        int pos = all.indexOf(delimiter);
        if (pos < 0) {
            return false;
        }
        // 구분자마다 그 뒤의 부분을 읽는다. 마지막 구분자("--")를 만나면 정상 종료이다.
        while (true) {
            pos += delimiter.length();
            if (all.startsWith("--", pos)) {
                return true;
            }
            if (!all.startsWith("\r\n", pos)) {
                return false;
            }
            pos += 2;
            int headerEnd = all.indexOf("\r\n\r\n", pos);
            if (headerEnd < 0) {
                return false;
            }
            String headerText = all.substring(pos, headerEnd);
            int contentStart = headerEnd + 4;
            int next = all.indexOf("\r\n" + delimiter, contentStart);
            if (next < 0) {
                return false;
            }
            addPart(headerText, bytes, contentStart, next, out);
            pos = next + 2;
        }
    }

    /**
     * Adds one multipart part as an entry.
     * <p>
     * multipart 부분 하나를 항목으로 추가한다.
     *
     * @param headerText the part headers / 부분의 헤더
     * @param bytes      the whole body / 전체 본문
     * @param from       the first content byte / 내용의 첫 바이트
     * @param to         the end of the content / 내용의 끝
     * @param out        receives the entry / 항목을 받는다
     */
    private void addPart(String headerText, byte[] bytes, int from, int to, List<Object[]> out) {
        String name = null;
        String filename = null;
        String type = null;
        String[] lines = headerText.split("\r\n");
        // 부분의 헤더 줄에서 Content-Disposition 의 name, filename 과 Content-Type 을 찾는다.
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int colon = line.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String h = line.substring(0, colon).trim().toLowerCase();
            String v = line.substring(colon + 1).trim();
            if ("content-disposition".equals(h)) {
                name = param(v, "name");
                filename = param(v, "filename");
            } else if ("content-type".equals(h)) {
                type = v;
            }
        }
        if (name == null) {
            return;
        }
        byte[] content = new byte[to - from];
        System.arraycopy(bytes, from, content, 0, content.length);
        String decodedName = Encodings.utf8Raw(latin1Bytes(name));
        if (filename != null) {
            out.add(new Object[] { decodedName, api.blobs.newFile(content, type == null ? "text/plain" : type,
                    Encodings.utf8Raw(latin1Bytes(filename)), System.currentTimeMillis()) });
        } else {
            out.add(new Object[] { decodedName, Encodings.utf8Raw(content) });
        }
    }

    /**
     * Converts a string of Latin-1 characters back to the bytes that it stands for.
     * <p>
     * Latin-1 문자로 된 문자열을 그것이 나타내는 바이트로 되돌린다.
     *
     * @param s the string / 문자열
     * @return the bytes / 바이트
     */
    private static byte[] latin1Bytes(String s) {
        byte[] b = new byte[s.length()];
        // 문자 하나가 바이트 하나이다.
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) s.charAt(i);
        }
        return b;
    }

    /**
     * Reads a quoted parameter of a <code>Content-Disposition</code> value.
     * <p>
     * <code>Content-Disposition</code> 값의 따옴표 매개변수를 읽는다.
     *
     * @param value the header value / 헤더 값
     * @param key   the parameter name / 매개변수 이름
     * @return the unescaped value or null / 이스케이프를 푼 값 또는 null
     */
    private static String param(String value, String key) {
        String needle = key + "=\"";
        int at = -1;
        int from = 0;
        // 앞에 ';' 나 공백이 붙은 이름을 찾아 filename 안의 name 같은 오탐을 피한다.
        while (true) {
            int i = value.toLowerCase().indexOf(needle, from);
            if (i < 0) {
                break;
            }
            if (i == 0 || value.charAt(i - 1) == ' ' || value.charAt(i - 1) == ';') {
                at = i;
                break;
            }
            from = i + 1;
        }
        if (at < 0) {
            return null;
        }
        int start = at + needle.length();
        int end = value.indexOf('"', start);
        if (end < 0) {
            return null;
        }
        return value.substring(start, end).replace("%22", "\"").replace("%0D", "\r").replace("%0A", "\n");
    }
}
