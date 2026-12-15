package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;

/** Pulls worker response bytes from the network thread one chunk at a time. / 네트워크 스레드에서 워커 응답을 한 청크씩 당겨 읽는다. */
final class ServiceWorkerBody extends InputStream implements CancelToken.Hook {
    /** Owner of the source realm and its task queue. / 소스 렐름과 작업 큐의 소유자. */
    private final WebApis web;
    /** Cancellation of the original request. / 원래 요청의 취소 신호. */
    private final CancelToken cancel;
    /** Read timeout in milliseconds. / 밀리초 단위 읽기 제한 시간. */
    private final int timeout;
    /** Locked reader on the worker realm. / 워커 렐름에서 잠근 리더. */
    private final Reader reader;
    /** Owned bytes awaiting consumption. / 소비를 기다리는 소유 바이트. */
    private byte[] chunk;
    /** Position within the pending chunk. / 대기 중인 청크 안의 위치. */
    private int offset;
    /** Whether a pull has been scheduled and has yielded no nonempty chunk. / 작업 예약 뒤 비어 있지 않은 청크를 아직 받지 못했는지 여부. */
    private boolean pending;
    /** Whether the source completed. / 소스 완료 여부. */
    private boolean ended;
    /** Whether the source errored. / 소스 오류 여부. */
    private boolean failed;
    /** Whether the consumer closed. / 소비자가 닫혔는지 여부. */
    private boolean closed;

    /** Locks the source on the worker thread and associates the request cancellation. / 워커 스레드에서 소스를 잠그고 요청 취소를 연결한다. */
    ServiceWorkerBody(WebApis web, ReadableStreamObject stream, CancelToken cancel, int timeout) {
        this.web = web;
        this.reader = new Reader(web.streams, stream);
        this.cancel = cancel;
        this.timeout = timeout;
        if (cancel != null) {
            cancel.addHook(this);
        }
    }

    /** Reads one unsigned byte or end of input. / 부호 없는 바이트 한 개 또는 입력 끝을 읽는다. */
    public int read() throws IOException {
        byte[] value = new byte[1];
        return read(value, 0, 1) < 0 ? -1 : value[0] & 255;
    }

    /** Waits for an owned byte chunk without invoking script on the network thread. / 네트워크 스레드에서 스크립트를 실행하지 않고 소유 청크를 기다린다. */
    public synchronized int read(byte[] data, int start, int length) throws IOException {
        if (length == 0) {
            return 0;
        }
        long deadline = System.nanoTime() + timeout * 1000000L;
        while (chunk == null && !ended && !closed) { // 한 청크를 예약하고 완료, 취소 또는 읽기 제한 시간까지 기다린다.
            if (!pending) {
                pending = true;
                if (web.postLater(new Runnable() {
                    /** Pulls another chunk within the worker realm. / 워커 렐름에서 청크를 하나 요청한다. */
                    public void run() {
                        reader.request();
                    }
                }, 0) == null) {
                    throw new IOException("Service Worker response source closed");
                }
            }
            long left = deadline - System.nanoTime();
            if (left <= 0) {
                throw new SocketTimeoutException("Service Worker response body timed out");
            }
            try {
                wait(Math.max(1, left / 1000000L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Service Worker response read interrupted", e);
            }
        }
        if (closed || failed) {
            throw new IOException("Service Worker response body ended with an error");
        }
        if (chunk == null) {
            return -1;
        }
        int count = Math.min(length, chunk.length - offset);
        System.arraycopy(chunk, offset, data, start, count);
        offset += count;
        if (offset == chunk.length) {
            chunk = null;
            offset = 0;
        }
        return count;
    }

    /** Wakes the consumer and releases unfinished stream work on the owner thread. / 소비자를 깨우고 소유 스레드에서 끝나지 않은 읽기를 해제한다. */
    public void close() {
        boolean unfinished;
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            chunk = null;
            unfinished = !ended;
            notifyAll();
        }
        if (cancel != null) {
            cancel.removeHook(this);
        }
        if (unfinished) {
            web.postLater(new Runnable() {
                /** Cancels the source stream in its realm. / 스트림 소스를 해당 렐름에서 취소한다. */
                public void run() {
                    JsValue reason = JsException.typeError("Service Worker response consumer closed").getValue(web.realm());
                    PromiseInterop.await(web.realm(), reader.input.cancel(reason), Js.UNDEFINED, Js.UNDEFINED);
                }
            }, 0);
        }
    }

    /** Handles original request cancellation. / 원래 요청의 취소를 처리한다. */
    public void onCancel() {
        close();
    }

    /** Validates and delivers chunks on the worker thread. / 워커 스레드에서 청크를 검증하고 전달한다. */
    private final class Reader extends BodyStreamReader {
        /** Locks the source stream. / 소스 스트림을 잠근다. */
        Reader(ReadableStreams streams, ReadableStreamObject stream) {
            super(streams, stream);
        }

        /** Allows a pull while the receiver has an empty slot. / 수신 슬롯이 비어 있으면 풀을 허용한다. */
        boolean needsData() {
            synchronized (ServiceWorkerBody.this) {
                return pending && !closed;
            }
        }

        /** Publishes the next nonempty chunk. / 다음 비어 있지 않은 청크를 게시한다. */
        void accept(byte[] bytes) {
            synchronized (ServiceWorkerBody.this) {
                if (bytes.length > 0 && !closed) {
                    chunk = bytes;
                    pending = false;
                    ServiceWorkerBody.this.notifyAll();
                }
            }
        }

        /** Publishes successful or failed completion. / 성공 또는 실패 종료를 게시한다. */
        void finish(JsValue error) {
            synchronized (ServiceWorkerBody.this) {
                ended = true;
                failed = error != null;
                ServiceWorkerBody.this.notifyAll();
            }
        }
    }
}
