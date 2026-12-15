package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/**
 * Installs the default <code>WritableStream</code>, writer and controller interfaces (Streams Standard).
 * <p>
 * 기본 <code>WritableStream</code>, 작성기와 컨트롤러 인터페이스를 설치한다(Streams 표준).
 */
final class WritableStreams {
    /** Realm that owns the interfaces. / 인터페이스를 소유한 렐름. */
    private final JsRealm realm;
    /** Writable stream prototype. / 쓰기 스트림 프로토타입. */
    private JsObject streamPrototype;
    /** Writer prototype. / 작성기 프로토타입. */
    private JsObject writerPrototype;
    /** Controller prototype. / 컨트롤러 프로토타입. */
    private JsObject controllerPrototype;

    /** Creates an installer. / 설치기를 만든다.
     * @param realm owner realm / 소유 렐름 */
    WritableStreams(JsRealm realm) {
        this.realm = realm;
    }

    /** Installs the public interfaces. / 공개 인터페이스를 설치한다.
     * @param global global object / 전역 객체 */
    void install(JsObject global) {
        streamPrototype = Natives.defineClass(realm, global, "WritableStream", 0, null, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                return constructStream(Ops.getPrototypeFromConstructor(r, newTarget, streamPrototype), Js.arg(args, 0), Js.arg(args, 1));
            }
        }).prototype;
        writerPrototype = Natives.defineClass(realm, global, "WritableStreamDefaultWriter", 1, null, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                return new WritableStreamObject.Writer(Ops.getPrototypeFromConstructor(r, newTarget, writerPrototype),
                        Natives.self(Js.arg(args, 0), WritableStreamObject.class));
            }
        }).prototype;
        controllerPrototype = Natives.defineClass(realm, global, "WritableStreamDefaultController", 0, null, null).prototype;
        Natives.getter(realm, streamPrototype, "locked", this, "locked");
        Natives.method(realm, streamPrototype, "abort", 1, this, "abort");
        Natives.method(realm, streamPrototype, "getWriter", 0, this, "getWriter");
        Natives.getter(realm, writerPrototype, "closed", this, "closed");
        Natives.getter(realm, writerPrototype, "desiredSize", this, "desiredSize");
        Natives.getter(realm, writerPrototype, "ready", this, "ready");
        Natives.method(realm, writerPrototype, "abort", 1, this, "writerAbort");
        Natives.method(realm, writerPrototype, "close", 0, this, "writerClose");
        Natives.method(realm, writerPrototype, "releaseLock", 0, this, "releaseLock");
        Natives.method(realm, writerPrototype, "write", 1, this, "write");
        Natives.method(realm, controllerPrototype, "error", 1, this, "controllerError");
    }

    /** Creates a writable stream from script dictionaries. / 스크립트 사전에서 쓰기 스트림을 만든다. */
    private WritableStreamObject constructStream(JsObject proto, JsValue underlying, JsValue strategy) {
        if (!underlying.isUndefined() && !underlying.isObject()) {
            throw JsException.typeError("The stream underlying sink must be an object");
        }
        JsValue type = member(underlying, "type");
        if (!type.isUndefined()) {
            throw JsException.typeError("Only default writable sinks are supported");
        }
        double highWaterMark = 1;
        JsValue limit = member(strategy, "highWaterMark");
        if (!limit.isUndefined()) {
            highWaterMark = Ops.toNumber(limit);
            if (Double.isNaN(highWaterMark) || highWaterMark < 0) {
                throw JsException.rangeError("The stream highWaterMark must be nonnegative");
            }
        }
        JsValue size = callback(strategy, "size");
        WritableStreamObject stream = new WritableStreamObject(realm, proto, highWaterMark);
        ScriptWritableController controller = new ScriptWritableController(controllerPrototype, stream, size);
        stream.scriptController = controller;
        stream.sink = new ScriptWritableSink(underlying, controller, callback(underlying, "start"), callback(underlying, "write"),
                callback(underlying, "close"), callback(underlying, "abort"));
        stream.start();
        return stream;
    }

    /** Creates a stream owned by a host transform. / 호스트 변환이 소유할 스트림을 만든다.
     * @param sink host sink / 호스트 싱크
     * @param highWaterMark target queue size / 목표 큐 크기
     * @return stream / 스트림 */
    WritableStreamObject host(WritableStreamObject.Sink sink, double highWaterMark) {
        WritableStreamObject stream = new WritableStreamObject(realm, streamPrototype, highWaterMark);
        stream.sink = sink;
        stream.start();
        return stream;
    }

    /** Acquires an internal writer. / 내부 작성기를 잠근다.
     * @param stream stream / 스트림
     * @return writer / 작성기 */
    WritableStreamObject.Writer writer(WritableStreamObject stream) {
        return new WritableStreamObject.Writer(writerPrototype, stream);
    }

    /** Reads a dictionary member. / 사전 멤버를 읽는다. */
    private static JsValue member(JsValue object, String name) {
        if (object.isNullOrUndefined()) {
            return Js.UNDEFINED;
        }
        if (!object.isObject()) {
            throw JsException.typeError("Stream options must be an object");
        }
        return ((JsObject) object).get(name);
    }

    /** Reads a dictionary callback. / 사전 콜백을 읽는다. */
    private static JsValue callback(JsValue object, String name) {
        JsValue fn = member(object, name);
        if (!fn.isUndefined() && !fn.isCallable()) {
            throw JsException.typeError("Stream callback " + name + " must be callable");
        }
        return fn;
    }

    /** Returns whether the stream is locked. / 스트림의 잠금 여부를 반환한다. */
    JsValue locked(JsValue self, JsValue[] args) {
        return Js.bool(Natives.self(self, WritableStreamObject.class).writer != null);
    }

    /** Aborts an unlocked stream. / 잠기지 않은 스트림을 중단한다. */
    JsValue abort(JsValue self, JsValue[] args) {
        WritableStreamObject stream = Natives.self(self, WritableStreamObject.class);
        if (stream.writer != null) {
            return Promises.rejectedTypeError(realm, "Aborting requires an unlocked writable stream");
        }
        return stream.abort(Js.arg(args, 0));
    }

    /** Acquires a writer. / 작성기를 얻는다. */
    JsValue getWriter(JsValue self, JsValue[] args) {
        return new WritableStreamObject.Writer(writerPrototype, Natives.self(self, WritableStreamObject.class));
    }

    /** Returns the writer closure promise. / 작성기 닫힘 프라미스를 반환한다. */
    JsValue closed(JsValue self, JsValue[] args) {
        return Natives.self(self, WritableStreamObject.Writer.class).closed.promise;
    }

    /** Returns the desired queue capacity. / 필요한 큐 용량을 반환한다. */
    JsValue desiredSize(JsValue self, JsValue[] args) {
        return active(self).desiredSize();
    }

    /** Returns the writer's ready promise. / 작성기의 ready 프라미스를 반환한다. */
    JsValue ready(JsValue self, JsValue[] args) {
        return Natives.self(self, WritableStreamObject.Writer.class).ready.promise;
    }

    /** Aborts through the writer. / 작성기로 중단한다. */
    JsValue writerAbort(JsValue self, JsValue[] args) {
        return active(self).abort(Js.arg(args, 0));
    }

    /** Closes through the writer. / 작성기로 닫는다. */
    JsValue writerClose(JsValue self, JsValue[] args) {
        return active(self).close();
    }

    /** Releases the writer lock. / 작성기 잠금을 해제한다. */
    JsValue releaseLock(JsValue self, JsValue[] args) {
        WritableStreamObject.Writer writer = Natives.self(self, WritableStreamObject.Writer.class);
        if (writer.stream != null) {
            writer.stream.release(writer);
        }
        return Js.UNDEFINED;
    }

    /** Writes through the writer. / 작성기로 쓴다. */
    JsValue write(JsValue self, JsValue[] args) {
        WritableStreamObject stream = active(self);
        double measured = 1;
        // 개별 큐 크기는 스크립트 컨트롤러가 sink write 전에 계산해 보관한다.
        if (stream.scriptController != null) {
            try {
                measured = stream.scriptController.size(Js.arg(args, 0));
            } catch (JsException e) {
                JsValue reason = e.getValue(realm);
                stream.error(reason);
                return Promises.rejected(realm, reason);
            }
        }
        return stream.write(Js.arg(args, 0), measured);
    }

    /** Errors the writable stream. / 쓰기 스트림에 오류를 지정한다. */
    JsValue controllerError(JsValue self, JsValue[] args) {
        ((ScriptWritableController) Natives.self(self, ScriptWritableController.class)).stream.error(Js.arg(args, 0));
        return Js.UNDEFINED;
    }

    /** Returns the writer's active stream. / 작성기의 활성 스트림을 반환한다. */
    private WritableStreamObject active(JsValue self) {
        WritableStreamObject.Writer writer = Natives.self(self, WritableStreamObject.Writer.class);
        if (writer.stream == null) {
            throw JsException.typeError("The writer no longer owns a writable stream");
        }
        return writer.stream;
    }

    /** Script-visible writable stream controller. / 스크립트에 보이는 쓰기 스트림 컨트롤러. */
    static final class ScriptWritableController extends JsObject {
        /** Owning stream. / 소유 스트림. */
        final WritableStreamObject stream;
        /** Queue size callback. / 큐 크기 콜백. */
        private final JsValue size;

        /** Creates and registers a controller. / 컨트롤러를 만들고 등록한다.
         * @param prototype controller prototype / 컨트롤러 프로토타입
         * @param stream owner stream / 소유 스트림
         * @param size size algorithm / 크기 알고리즘 */
        ScriptWritableController(JsObject prototype, WritableStreamObject stream, JsValue size) {
            super(prototype);
            this.stream = stream;
            this.size = size;
        }

        /** Measures one chunk. / 청크 하나의 크기를 계산한다.
         * @param chunk chunk / 청크
         * @return measured size / 계산한 크기 */
        double size(JsValue chunk) {
            if (size.isUndefined()) {
                return 1;
            }
            double n = Ops.toNumber(Ops.call(size, Js.UNDEFINED, new JsValue[] { chunk }));
            if (Double.isNaN(n) || Double.isInfinite(n) || n < 0) {
                throw JsException.rangeError("The stream chunk size must be finite and nonnegative");
            }
            return n;
        }
    }
}
