package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;

/**
 * Installs <code>TransformStream</code> and connects a script transformer to a writable source and readable output.
 * <p>
 * <code>TransformStream</code> 을 설치하고 스크립트 변환기의 쓰기 입력과 읽기 출력을 연결한다.
 */
final class TransformStreams {
    /** A transform pair returned to script. / 스크립트에 돌려주는 변환 쌍. */
    static final class TransformObject extends JsObject {
        /** Readable output. / 읽기 출력. */
        final ReadableStreamObject readable;
        /** Writable input. / 쓰기 입력. */
        WritableStreamObject writable;

        /** Creates a pair. / 쌍을 만든다.
         * @param proto prototype / 프로토타입
         * @param readable output / 출력
         * @param writable input / 입력 */
        TransformObject(JsObject proto, ReadableStreamObject readable) {
            super(proto);
            this.readable = readable;
        }
    }

    /** Script-visible transform controller. / 스크립트에 보이는 변환 컨트롤러. */
    static final class Controller extends JsObject {
        /** Owner transform. / 소유 변환. */
        final TransformObject owner;

        /** Creates a controller. / 컨트롤러를 만든다.
         * @param proto prototype / 프로토타입
         * @param owner owner transform / 소유 변환 */
        Controller(JsObject proto, TransformObject owner) {
            super(proto);
            this.owner = owner;
        }
    }

    /** Sink connecting writes to the transformer. / 쓰기를 변환기에 연결하는 싱크. */
    static final class Sink implements WritableStreamObject.Sink {
        /** Owner API. / 소유 API. */
        final TransformStreams api;
        /** Transform pair. / 변환 쌍. */
        final TransformObject pair;
        /** Transformer receiver. / 변환기 수신 객체. */
        final JsValue transformer;
        /** Start hook. / 시작 콜백. */
        final JsValue start;
        /** Transform hook. / 변환 콜백. */
        final JsValue transform;
        /** Flush hook. / 마침 콜백. */
        final JsValue flush;
        /** Script-visible controller. / 스크립트에 보이는 컨트롤러. */
        final Controller controller;

        /** Creates the host sink. / 호스트 싱크를 만든다.
         * @param api installer / 설치기
         * @param pair pair / 쌍
         * @param transformer callback receiver / 콜백 수신 객체
         * @param start start hook / 시작 콜백
         * @param transform transform hook / 변환 콜백
         * @param flush flush hook / 마침 콜백
         * @param controller controller / 컨트롤러 */
        Sink(TransformStreams api, TransformObject pair, JsValue transformer, JsValue start, JsValue transform, JsValue flush,
                Controller controller) {
            this.api = api;
            this.pair = pair;
            this.transformer = transformer;
            this.start = start;
            this.transform = transform;
            this.flush = flush;
            this.controller = controller;
        }

        /** Starts the transformer. / 변환기를 시작한다. */
        public JsValue start() {
            if (start.isUndefined()) {
                return Js.UNDEFINED;
            }
            try {
                return Ops.call(start, transformer, new JsValue[] { controller });
            } catch (JsException e) {
                api.fail(pair, e.getValue(api.realm));
                throw e;
            }
        }

        /** Transforms one chunk. / 청크 하나를 변환한다. */
        public JsValue write(JsValue chunk) {
            try {
                if (transform.isUndefined()) {
                    controller.owner.readable.enqueue(chunk, 1);
                    return Js.UNDEFINED;
                }
                return Ops.call(transform, transformer, new JsValue[] { chunk, controller });
            } catch (JsException e) {
                api.fail(pair, e.getValue(api.realm));
                throw e;
            }
        }

        /** Flushes and closes the readable side. / 마치고 읽기 쪽을 닫는다. */
        public JsValue close() {
            if (flush.isUndefined()) {
                pair.readable.close();
                return Js.UNDEFINED;
            }
            final Promises.Deferred done = Promises.create(api.realm);
            try {
                JsValue result = Ops.call(flush, transformer, new JsValue[] { controller });
                PromiseInterop.await(api.realm, result, api.realm.newFunction("", 1, new NativeFunction.Call() {
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        pair.readable.close();
                        done.resolve(Js.UNDEFINED);
                        return Js.UNDEFINED;
                    }
                }), api.realm.newFunction("", 1, new NativeFunction.Call() {
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        JsValue reason = Js.arg(args, 0);
                        api.fail(pair, reason);
                        done.reject(reason);
                        return Js.UNDEFINED;
                    }
                }));
            } catch (JsException e) {
                api.fail(pair, e.getValue(api.realm));
                done.reject(e.getValue(api.realm));
            }
            return done.promise;
        }

        /** Aborts the readable side. / 읽기 쪽을 중단한다. */
        public JsValue abort(JsValue reason) {
            pair.readable.error(reason);
            return Promises.resolved(api.realm, Js.UNDEFINED);
        }
    }

    /** Realm used by script objects. / 스크립트 객체가 쓰는 렐름. */
    final JsRealm realm;
    /** Readable stream installer. / 읽기 스트림 설치기. */
    private final ReadableStreams readableStreams;
    /** Writable stream installer. / 쓰기 스트림 설치기. */
    private final WritableStreams writableStreams;
    /** TransformStream prototype. / TransformStream 프로토타입. */
    private JsObject transformPrototype;
    /** Controller prototype. / 컨트롤러 프로토타입. */
    private JsObject controllerPrototype;

    /** Creates the installer. / 설치기를 만든다.
     * @param realm owner realm / 소유 렐름
     * @param readableStreams readable streams / 읽기 스트림
     * @param writableStreams writable streams / 쓰기 스트림 */
    TransformStreams(JsRealm realm, ReadableStreams readableStreams, WritableStreams writableStreams) {
        this.realm = realm;
        this.readableStreams = readableStreams;
        this.writableStreams = writableStreams;
    }

    /** Installs the interfaces. / 인터페이스를 설치한다.
     * @param global global object / 전역 객체 */
    void install(JsObject global) {
        transformPrototype = Natives.defineClass(realm, global, "TransformStream", 0, null, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                return constructScript(Ops.getPrototypeFromConstructor(r, newTarget, transformPrototype), Js.arg(args, 0),
                        Js.arg(args, 1), Js.arg(args, 2));
            }
        }).prototype;
        controllerPrototype = Natives.defineClass(realm, global, "TransformStreamDefaultController", 0, null, null).prototype;
        Natives.getter(realm, transformPrototype, "readable", this, "readable");
        Natives.getter(realm, transformPrototype, "writable", this, "writable");
        Natives.getter(realm, controllerPrototype, "desiredSize", this, "desiredSize");
        Natives.method(realm, controllerPrototype, "enqueue", 1, this, "enqueue");
        Natives.method(realm, controllerPrototype, "error", 1, this, "error");
        Natives.method(realm, controllerPrototype, "terminate", 0, this, "terminate");
    }

    /** Creates a transform from a script transformer. / 스크립트 변환기에서 변환을 만든다. */
    private TransformObject constructScript(JsObject proto, JsValue transformer, JsValue writableStrategy, JsValue readableStrategy) {
        if (transformer.isUndefined()) {
            transformer = realm.newObject();
        }
        if (!transformer.isObject()) {
            throw JsException.typeError("The transformer must be an object");
        }
        return create(proto, transformer, callback(transformer, "start"), callback(transformer, "transform"), callback(transformer, "flush"),
                highWaterMark(writableStrategy, 1), highWaterMark(readableStrategy, 0));
    }

    /** Creates a host-owned transform. / 호스트 소유의 변환을 만든다.
     * @param transformer callback receiver / 콜백 수신 객체
     * @param start start callback / 시작 콜백
     * @param transform transform callback / 변환 콜백
     * @param flush flush callback / 마침 콜백
     * @return transform pair / 변환 쌍 */
    TransformObject create(JsValue transformer, JsValue start, JsValue transform, JsValue flush) {
        return create(null, transformer, start, transform, flush, 1, 0);
    }

    /** Creates a transform pair. / 변환 쌍을 만든다. */
    private TransformObject create(JsObject proto, JsValue transformer, JsValue start, JsValue transform, JsValue flush,
            double writableHighWaterMark, double readableHighWaterMark) {
        ReadableStreamObject readable = readableStreams.host(readableHighWaterMark);
        TransformObject pair = new TransformObject(proto == null ? transformPrototype : proto, readable);
        Controller controller = new Controller(controllerPrototype, pair);
        Sink sink = new Sink(this, pair, transformer, start, transform, flush, controller);
        pair.writable = writableStreams.host(sink, writableHighWaterMark);
        return pair;
    }

    /** Fails both sides of a transform. / 변환 양쪽을 실패로 만든다. */
    void fail(TransformObject pair, JsValue reason) {
        pair.readable.error(reason);
        pair.writable.error(reason);
    }

    /** Returns an option high-water mark. / 선택 한도의 목표 큐 크기를 반환한다. */
    private static double highWaterMark(JsValue strategy, double fallback) {
        JsValue mark = member(strategy, "highWaterMark");
        if (mark.isUndefined()) {
            return fallback;
        }
        double n = Ops.toNumber(mark);
        if (Double.isNaN(n) || n < 0) {
            throw JsException.rangeError("The stream highWaterMark must be nonnegative");
        }
        return n;
    }

    /** Reads a callback. / 콜백을 읽는다. */
    private static JsValue callback(JsValue value, String name) {
        JsValue result = member(value, name);
        if (!result.isUndefined() && !result.isCallable()) {
            throw JsException.typeError("Transformer callback " + name + " must be callable");
        }
        return result;
    }

    /** Reads an option member. / 선택 멤버를 읽는다. */
    private static JsValue member(JsValue value, String name) {
        if (value.isNullOrUndefined()) {
            return Js.UNDEFINED;
        }
        if (!value.isObject()) {
            throw JsException.typeError("Stream options must be an object");
        }
        return ((JsObject) value).get(name);
    }

    /** Returns the readable half. / 읽기 쪽을 반환한다. */
    JsValue readable(JsValue self, JsValue[] args) {
        return Natives.self(self, TransformObject.class).readable;
    }

    /** Returns the writable half. / 쓰기 쪽을 반환한다. */
    JsValue writable(JsValue self, JsValue[] args) {
        return Natives.self(self, TransformObject.class).writable;
    }

    /** Returns readable backpressure. / 읽기 흐름 제어 상태를 반환한다. */
    JsValue desiredSize(JsValue self, JsValue[] args) {
        return Natives.self(self, Controller.class).owner.readable.desiredSize();
    }

    /** Enqueues transformed output. / 변환한 출력을 넣는다. */
    JsValue enqueue(JsValue self, JsValue[] args) {
        Natives.self(self, Controller.class).owner.readable.enqueue(Js.arg(args, 0), 1);
        return Js.UNDEFINED;
    }

    /** Errors both halves. / 양쪽을 오류로 만든다. */
    JsValue error(JsValue self, JsValue[] args) {
        fail(Natives.self(self, Controller.class).owner, Js.arg(args, 0));
        return Js.UNDEFINED;
    }

    /** Terminates the transform. / 변환을 끝낸다. */
    JsValue terminate(JsValue self, JsValue[] args) {
        Controller c = Natives.self(self, Controller.class);
        c.owner.readable.close();
        c.owner.writable.error(JsException.typeError("The transform was terminated").getValue(realm));
        return Js.UNDEFINED;
    }
}
