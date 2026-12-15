package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayDeque;
import java.util.Deque;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;

/**
 * Holds the state shared by a writable stream, its controller and one writer.
 * <p>
 * 쓰기 스트림, 컨트롤러와 단일 작성기가 공유하는 상태를 보관한다.
 */
final class WritableStreamObject extends JsObject {
    /**
     * The underlying sink operations used by a writable stream.
     * <p>
     * 쓰기 스트림이 사용하는 하위 싱크 동작.
     */
    interface Sink {
        /** Starts the sink. / 싱크를 시작한다. */
        JsValue start();
        /** Writes one chunk. / 청크 하나를 쓴다. */
        JsValue write(JsValue chunk);
        /** Closes the sink. / 싱크를 닫는다. */
        JsValue close();
        /** Aborts the sink. / 싱크를 중단한다. */
        JsValue abort(JsValue reason);
    }

    /**
     * A writer currently locking a stream.
     * <p>
     * 스트림을 현재 잠그고 있는 작성기.
     */
    static final class Writer extends JsObject {
        /** Locked stream, or null after release. / 잠근 스트림. 해제 뒤에는 null. */
        WritableStreamObject stream;
        /** Promise for stream closure. / 스트림 닫힘 프라미스. */
        Promises.Deferred closed;
        /** Backpressure promise. / 흐름 제어 프라미스. */
        Promises.Deferred ready;
        /** True while the current ready promise is pending. / 현재 ready 프라미스가 대기 중이면 true. */
        boolean readyPending;

        /** Constructs and locks a writer. / 작성기를 만들고 스트림을 잠근다.
         * @param prototype writer prototype / 작성기 프로토타입
         * @param stream stream to lock / 잠글 스트림 */
        Writer(JsObject prototype, WritableStreamObject stream) {
            super(prototype);
            // 작성기 하나만 스트림을 보유하므로 겹친 잠금은 원래 상태를 바꾸지 않고 거부한다.
            if (stream.writer != null) {
                throw JsException.typeError("The stream is already locked to a writer");
            }
            this.stream = stream;
            closed = stream.closedPromise();
            ready = Promises.create(stream.realm);
            if (stream.failure != null) {
                ready.reject(stream.failure);
                readyPending = true;
            } else if (stream.closeRequested || stream.closed) {
                ready.resolve(Js.UNDEFINED);
            } else if (stream.desiredNumber() > 0) {
                ready.resolve(Js.UNDEFINED);
            } else {
                readyPending = true;
            }
            stream.writer = this;
        }
    }

    /** One pending write. / 대기 중인 쓰기 하나. */
    private static final class Write {
        /** Pending chunk value. / 대기 중인 청크 값. */
        final JsValue chunk;
        /** Queue size. / 큐 크기. */
        final double size;
        /** Result promise. / 결과 프라미스. */
        final Promises.Deferred done;

        /** Creates a pending write. / 대기 쓰기를 만든다.
         * @param chunk chunk / 청크
         * @param size queue size / 큐 크기
         * @param done result / 결과 */
        Write(JsValue chunk, double size, Promises.Deferred done) {
            this.chunk = chunk;
            this.size = size;
            this.done = done;
        }
    }

    /** Realm creating promises and script objects. / 프라미스와 스크립트 객체를 만드는 렐름. */
    final JsRealm realm;
    /** Desired queue capacity. / 목표 큐 용량. */
    private final double highWaterMark;
    /** Pending writes. / 대기 쓰기. */
    private final Deque<Write> writes = new ArrayDeque<Write>();
    /** Current queued size. / 현재 큐 크기. */
    private double queueSize;
    /** Underlying sink. / 하위 싱크. */
    Sink sink;
    /** Script-visible controller, if created from a script source. / 스크립트 소스에서 만들었으면 스크립트에 보이는 컨트롤러. */
    WritableStreams.ScriptWritableController scriptController;
    /** Current writer. / 현재 작성기. */
    Writer writer;
    /** Stored error, or null. / 저장된 오류. 없으면 null. */
    JsValue failure;
    /** Close result, if closing is queued. / 닫기가 대기 중이면 결과. */
    private Promises.Deferred closeDone;
    /** Whether closing is requested. / 닫기가 요청됐는지 여부. */
    boolean closeRequested;
    /** Whether the stream is closed. / 스트림이 닫혔는지 여부. */
    boolean closed;
    /** Whether start is complete. / start가 끝났는지 여부. */
    private boolean started;
    /** Whether a sink operation is active. / 싱크 동작이 실행 중인지 여부. */
    private boolean working;
    /** Close or abort is running. / 닫기 또는 중단이 실행 중인지 여부. */
    private boolean finishing;

    /** Creates an open writable stream. / 열린 쓰기 스트림을 만든다.
     * @param realm owner realm / 소유 렐름
     * @param prototype stream prototype / 스트림 프로토타입
     * @param highWaterMark desired queue capacity / 목표 큐 용량 */
    WritableStreamObject(JsRealm realm, JsObject prototype, double highWaterMark) {
        super(prototype);
        this.realm = realm;
        this.highWaterMark = highWaterMark;
    }

    /** Returns the desired size. / 필요한 큐 크기를 반환한다.
     * @return size or null after failure / 크기. 실패 뒤에는 null */
    JsValue desiredSize() {
        return failure == null ? Js.num(closeRequested || closed ? 0 : desiredNumber()) : Js.NULL;
    }

    /** Returns the desired size as a number. / 필요한 큐 크기를 숫자로 반환한다. */
    double desiredNumber() {
        return highWaterMark - queueSize;
    }

    /** Creates the writer closure promise for the current state. / 현재 상태의 작성기 닫힘 프라미스를 만든다. */
    private Promises.Deferred closedPromise() {
        Promises.Deferred d = Promises.create(realm);
        if (failure != null) {
            d.reject(failure);
        } else if (closed) {
            d.resolve(Js.UNDEFINED);
        }
        return d;
    }

    /** Starts the sink before processing queued writes. / 대기 쓰기를 처리하기 전에 싱크를 시작한다. */
    void start() {
        if (sink == null) {
            started = true;
            pump();
            return;
        }
        JsValue result;
        try {
            result = sink.start();
        } catch (JsException e) {
            error(e.getValue(realm));
            return;
        }
        PromiseInterop.await(realm, result, realm.newFunction("", 1, new NativeFunction.Call() {
            /** Continues writes after start. / start 뒤 쓰기를 계속한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                started = true;
                pump();
                return Js.UNDEFINED;
            }
        }), realm.newFunction("", 1, new NativeFunction.Call() {
            /** Records a failed start. / 실패한 start를 기록한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                error(Js.arg(args, 0));
                return Js.UNDEFINED;
            }
        }));
    }

    /** Queues one write from a writer. / 작성기의 쓰기 하나를 큐에 넣는다.
     * @param chunk chunk / 청크
     * @param size queue size / 큐 크기
     * @return write promise / 쓰기 프라미스 */
    JsValue write(JsValue chunk, double size) {
        Promises.Deferred d = Promises.create(realm);
        if (failure != null) {
            d.reject(failure);
            return d.promise;
        }
        if (closeRequested || closed) {
            d.reject(JsException.typeError("The stream is closing or closed").getValue(realm));
            return d.promise;
        }
        writes.addLast(new Write(chunk, size, d));
        queueSize += size;
        updateReady();
        pump();
        return d.promise;
    }

    /** Queues a close operation. / 닫기 동작을 큐에 넣는다.
     * @return close promise / 닫기 프라미스 */
    JsValue close() {
        if (failure != null) {
            return Promises.rejected(realm, failure);
        }
        if (closeRequested || closed) {
            return closed ? Promises.resolved(realm, Js.UNDEFINED) : closeDone.promise;
        }
        closeRequested = true;
        closeDone = Promises.create(realm);
        updateReady();
        pump();
        return closeDone.promise;
    }

    /** Aborts a writable stream and calls the sink. / 쓰기 스트림을 중단하고 싱크를 부른다.
     * @param reason abort reason / 중단 이유
     * @return abort promise / 중단 프라미스 */
    JsValue abort(JsValue reason) {
        if (closed) {
            return Promises.resolved(realm, Js.UNDEFINED);
        }
        if (failure != null) {
            return Promises.rejected(realm, failure);
        }
        final JsValue failureReason = reason;
        error(reason);
        if (sink == null) {
            return Promises.resolved(realm, Js.UNDEFINED);
        }
        try {
            JsValue result = sink.abort(failureReason);
            final Promises.Deferred done = Promises.create(realm);
            PromiseInterop.await(realm, result, realm.newFunction("", 1, new NativeFunction.Call() {
                /** Resolves abort after sink cleanup. / 싱크 정리 뒤 중단을 이행한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    done.resolve(Js.UNDEFINED);
                    return Js.UNDEFINED;
                }
            }), realm.newFunction("", 1, new NativeFunction.Call() {
                /** Reports failed abort cleanup. / 실패한 중단 정리를 보고한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    done.reject(Js.arg(args, 0));
                    return Js.UNDEFINED;
                }
            }));
            return done.promise;
        } catch (JsException e) {
            return Promises.rejected(realm, e.getValue(realm));
        }
    }

    /** Errors the stream and pending operations. / 스트림과 대기 동작을 오류로 확정한다.
     * @param reason error / 오류 */
    void error(JsValue reason) {
        if (failure != null || closed) {
            return;
        }
        failure = reason;
        // 오류가 난 뒤의 대기 쓰기는 순서대로 거부하고 더 실행하지 않는다.
        while (!writes.isEmpty()) {
            writes.removeFirst().done.reject(reason);
        }
        queueSize = 0;
        if (closeDone != null) {
            closeDone.reject(reason);
        }
        if (writer != null) {
            writer.closed.reject(reason);
            writer.ready.reject(reason);
            writer.readyPending = true;
        }
    }

    /** Releases a writer lock. / 작성기 잠금을 해제한다. */
    void release(Writer owner) {
        if (writer != owner || owner.stream == null) {
            return;
        }
        if (!writes.isEmpty() || working || finishing || (closeRequested && !closed)) {
            throw JsException.typeError("Cannot release a writer with pending operations");
        }
        owner.stream = null;
        writer = null;
        owner.closed = Promises.create(realm);
        owner.closed.reject(JsException.typeError("The writer lock was released").getValue(realm));
        owner.ready = Promises.create(realm);
        owner.ready.reject(JsException.typeError("The writer lock was released").getValue(realm));
    }

    /** Advances one sink operation at a time. / 싱크 동작을 한 번에 하나씩 진행한다. */
    private void pump() {
        if (!started || working || failure != null || finishing) {
            return;
        }
        if (!writes.isEmpty()) {
            final Write next = writes.getFirst();
            working = true;
            JsValue operation;
            try {
                operation = sink == null ? Js.UNDEFINED : sink.write(next.chunk);
            } catch (JsException e) {
                working = false;
                error(e.getValue(realm));
                return;
            }
            PromiseInterop.await(realm, operation, realm.newFunction("", 1, new NativeFunction.Call() {
                /** Finishes one write and continues. / 쓰기 하나를 끝내고 계속한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    working = false;
                    writes.removeFirst();
                    queueSize = Math.max(0, queueSize - next.size);
                    next.done.resolve(Js.UNDEFINED);
                    updateReady();
                    pump();
                    return Js.UNDEFINED;
                }
            }), realm.newFunction("", 1, new NativeFunction.Call() {
                /** Errors the stream when a write rejects. / 쓰기가 거부되면 스트림에 오류를 지정한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    working = false;
                    error(Js.arg(args, 0));
                    return Js.UNDEFINED;
                }
            }));
            return;
        }
        if (closeRequested) {
            finishing = true;
            JsValue operation;
            try {
                operation = sink == null ? Js.UNDEFINED : sink.close();
            } catch (JsException e) {
                finishing = false;
                error(e.getValue(realm));
                return;
            }
            PromiseInterop.await(realm, operation, realm.newFunction("", 1, new NativeFunction.Call() {
                /** Completes close. / 닫기를 끝낸다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    finishing = false;
                    closed = true;
                    closeDone.resolve(Js.UNDEFINED);
                    if (writer != null) {
                        writer.closed.resolve(Js.UNDEFINED);
                    }
                    return Js.UNDEFINED;
                }
            }), realm.newFunction("", 1, new NativeFunction.Call() {
                /** Errors close. / 닫기를 오류로 확정한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    finishing = false;
                    error(Js.arg(args, 0));
                    return Js.UNDEFINED;
                }
            }));
        }
    }

    /** Updates or replaces the writer backpressure promise. / 작성기 흐름 제어 프라미스를 갱신하거나 교체한다. */
    private void updateReady() {
        if (writer == null || failure != null || closed) {
            return;
        }
        if (closeRequested || desiredNumber() > 0) {
            if (writer.readyPending) {
                writer.ready.resolve(Js.UNDEFINED);
                writer.readyPending = false;
            }
        } else if (!writer.readyPending) {
            writer.ready = Promises.create(realm);
            writer.readyPending = true;
        }
    }
}
