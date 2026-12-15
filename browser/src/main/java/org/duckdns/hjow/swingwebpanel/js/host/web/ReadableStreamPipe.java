package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;

/**
 * Pumps a readable stream into a writable stream while preserving script locks and promise ordering.
 * <p>
 * 스크립트 잠금과 프라미스 순서를 보존하며 읽기 스트림을 쓰기 스트림으로 전달한다.
 */
final class ReadableStreamPipe {
    /** Source stream. / 원본 스트림. */
    private final ReadableStreamObject source;
    /** Destination stream. / 대상 스트림. */
    private final WritableStreamObject destination;
    /** Internal source reader. / 내부 원본 리더. */
    private ReadableStreamObject.Reader reader;
    /** Internal destination writer. / 내부 대상 작성기. */
    private WritableStreamObject.Writer writer;
    /** Realm used for promises. / 프라미스에 쓰는 렐름. */
    private final JsRealm realm;
    /** Completion promise. / 완료 프라미스. */
    private final Promises.Deferred done;
    /** Do not cancel a failed source. / 실패한 원본을 취소하지 않음. */
    private final boolean preventCancel;
    /** Do not abort a failed destination. / 실패한 대상을 중단하지 않음. */
    private final boolean preventAbort;
    /** Do not close the destination at source end. / 원본 끝에서 대상을 닫지 않음. */
    private final boolean preventClose;
    /** Completion state. / 완료 상태. */
    private boolean finished;
    /** Registered abort algorithm. / 등록된 중단 알고리즘. */
    private Runnable abortStep;
    /** Abort signal. / 중단 신호. */
    private AbortSignal signal;

    /** Creates a pipe and acquires both locks. / 파이프를 만들고 양쪽 잠금을 잡는다.
     * @param streams readable installer / 읽기 스트림 설치기
     * @param writableStreams writable installer / 쓰기 스트림 설치기
     * @param source source / 원본
     * @param destination destination / 대상
     * @param preventClose preserve destination / 대상 닫기 방지
     * @param preventCancel preserve source / 원본 취소 방지
     * @param preventAbort preserve destination / 대상 중단 방지 */
    private ReadableStreamPipe(ReadableStreams streams, WritableStreams writableStreams, ReadableStreamObject source,
            WritableStreamObject destination, boolean preventClose, boolean preventCancel, boolean preventAbort) {
        this.source = source;
        this.destination = destination;
        this.realm = source.realm;
        this.preventClose = preventClose;
        this.preventCancel = preventCancel;
        this.preventAbort = preventAbort;
        done = Promises.create(realm);
        reader = new ReadableStreamObject.Reader(null, source);
        writer = writableStreams.writer(destination);
    }

    /** Starts piping and returns its promise. / 전달을 시작하고 프라미스를 반환한다.
     * @param streams readable installer / 읽기 스트림 설치기
     * @param writableStreams writable installer / 쓰기 스트림 설치기
     * @param source source / 원본
     * @param destination destination / 대상
     * @param options options object / 선택 객체
     * @return completion promise / 완료 프라미스 */
    static JsValue start(ReadableStreams streams, WritableStreams writableStreams, ReadableStreamObject source,
            WritableStreamObject destination, JsValue options) {
        boolean preventClose = option(options, "preventClose");
        boolean preventCancel = option(options, "preventCancel");
        boolean preventAbort = option(options, "preventAbort");
        final ReadableStreamPipe pipe = new ReadableStreamPipe(streams, writableStreams, source, destination, preventClose,
                preventCancel, preventAbort);
        JsValue signalValue = ReadableStreams.memberValue(options, "signal");
        if (!signalValue.isNullOrUndefined()) {
            pipe.signal = AbortApi.signalOf(signalValue);
            if (pipe.signal == null) {
                pipe.fail(org.duckdns.hjow.swingwebpanel.js.JsException.typeError("The signal must be an AbortSignal")
                        .getValue(pipe.realm), true, true);
                return pipe.done.promise;
            }
            pipe.abortStep = new Runnable() {
                public void run() {
                    pipe.fail(pipe.signal.getReason(), true, true);
                }
            };
            if (pipe.signal.isAborted()) {
                pipe.abortStep.run();
            } else {
                pipe.signal.addAlgorithm(pipe.abortStep);
                pipe.next();
            }
        } else {
            pipe.next();
        }
        return pipe.done.promise;
    }

    /** Reads the next chunk. / 다음 청크를 읽는다. */
    private void next() {
        if (finished) {
            return;
        }
        source.read(new ReadableStreamObject.ReadRequest() {
            public void onChunk(JsValue chunk) {
                write(chunk);
            }
            public void onEnd() {
                if (preventClose) {
                    succeed();
                    return;
                }
                JsValue closed = destination.close();
                PromiseInterop.await(realm, closed, realm.newFunction("", 1, new NativeFunction.Call() {
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        succeed();
                        return Js.UNDEFINED;
                    }
                }), realm.newFunction("", 1, new NativeFunction.Call() {
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        fail(Js.arg(args, 0), false, false);
                        return Js.UNDEFINED;
                    }
                }));
            }
            public void onError(JsValue reason) {
                fail(reason, false, !preventAbort);
            }
        });
    }

    /** Writes one chunk before reading the next. / 다음을 읽기 전에 청크 하나를 쓴다. */
    private void write(JsValue chunk) {
        JsValue result = destination.write(chunk, 1);
        PromiseInterop.await(realm, result, realm.newFunction("", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                next();
                return Js.UNDEFINED;
            }
        }), realm.newFunction("", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                fail(Js.arg(args, 0), !preventCancel, false);
                return Js.UNDEFINED;
            }
        }));
    }

    /** Completes and releases both sides. / 완료하고 양쪽 잠금을 해제한다. */
    private void succeed() {
        if (finished) {
            return;
        }
        finished = true;
        release();
        done.resolve(Js.UNDEFINED);
    }

    /** Fails the pipe and applies the requested cancellation policy. / 파이프를 실패로 끝내고 요청한 취소 정책을 적용한다. */
    private void fail(JsValue reason, boolean cancelSource, boolean abortDestination) {
        if (finished) {
            return;
        }
        finished = true;
        if (cancelSource && !preventCancel) {
            source.cancel(reason);
        }
        if (abortDestination && !preventAbort) {
            destination.abort(reason);
        }
        release();
        done.reject(reason);
    }

    /** Releases acquired locks and abort listener. / 잡은 잠금과 중단 리스너를 해제한다. */
    private void release() {
        if (signal != null && abortStep != null) {
            signal.removeAlgorithm(abortStep);
        }
        source.release();
        destination.release(writer);
    }

    /** Reads a boolean pipe option. / 논리 전달 옵션을 읽는다. */
    private static boolean option(JsValue options, String name) {
        return ReadableStreams.booleanMember(options, name);
    }
}
