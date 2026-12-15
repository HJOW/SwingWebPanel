package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Entry;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Failure;

/** Implements the asynchronous virtual file writer of File API: Writer. / File API: Writer의 비동기 가상 파일 작성기를 구현한다. */
final class FileWriterApi {
    /** A writer with no started operation. / 작업을 시작하지 않은 작성기. */
    private static final int INIT = 0;
    /** A write or truncate operation in progress. / 쓰기나 절단이 진행 중인 상태. */
    private static final int WRITING = 1;
    /** The most recent writer operation has ended. / 최근 작성기 작업이 끝난 상태. */
    private static final int DONE = 2;
    /** Writer event handler names. / 작성기 이벤트 처리기 이름. */
    private static final String[] EVENTS = {"writestart", "progress", "write", "error", "abort", "writeend"};

    /** Realm services for tasks, error objects and event targets. / 작업·오류 객체·이벤트 대상에 쓰는 렐름 서비스. */
    private final WebApis api;
    /** Realm-specific file system grant. / 렐름별 파일 시스템 권한. */
    private final FileSystemApi files;

    /** Associates the writer with a realm and its file system permission. / 작성기를 렐름과 파일 시스템 권한에 연결한다. */
    FileWriterApi(WebApis api, FileSystemApi files) {
        this.api = api;
        this.files = files;
    }

    /** Publishes FileWriter's EventTarget interface and methods. / FileWriter의 EventTarget 인터페이스 및 메서드를 공개한다. */
    void install() {
        DomBridge bridge = api.bridge();
        JsRealm realm = api.realm();
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Supplies the FileWriter brand for its targets. / 대상에 FileWriter 브랜드를 제공한다. */
            public String classify(Object object) {
                return object instanceof Writer ? "FileWriter" : null;
            }
        });
        DomBridge.InterfaceInfo type = bridge.defineInterface("FileWriter", "EventTarget", Writer.class, new String[0]);
        JsObject prototype = type.getPrototype();
        JsObject constructor = (JsObject) realm.getGlobalObject().get("FileWriter");
        bridge.getEventHandlers().define(prototype, Writer.class, EVENTS);
        String[] states = {"INIT", "WRITING", "DONE"};
        for (int index = 0; index < states.length; index++) { // 상태 번호를 인터페이스와 프로토타입에 공개한다.
            constructor.defineData(states[index], Js.num(index), false, true, false);
            prototype.defineData(states[index], Js.num(index), false, true, false);
        }
        Natives.getter(realm, prototype, "readyState", this, "readyState");
        Natives.getter(realm, prototype, "position", this, "position");
        Natives.getter(realm, prototype, "length", this, "length");
        Natives.getter(realm, prototype, "error", this, "error");
        Natives.method(realm, prototype, "seek", 1, this, "seek");
        Natives.method(realm, prototype, "write", 1, this, "write");
        Natives.method(realm, prototype, "truncate", 1, this, "truncate");
        Natives.method(realm, prototype, "abort", 0, this, "abort");
    }

    /** Creates an EventTarget writer for the current host realm. / 현재 호스트 렐름의 EventTarget 작성기를 만든다. */
    JsObject create(Entry target) {
        return api.bridge().wrap(new Writer(this, target));
    }

    /** Returns the current writer state number. / 현재 작성기 상태 번호를 반환한다. */
    JsValue readyState(JsValue self, JsValue[] args) {
        return Js.num(writer(self).state);
    }

    /** Returns the current writer cursor. / 현재 작성기 커서를 반환한다. */
    JsValue position(JsValue self, JsValue[] args) {
        return Js.num(writer(self).position);
    }

    /** Returns the file length observed by this writer. / 작성기가 관측한 파일 길이를 반환한다. */
    JsValue length(JsValue self, JsValue[] args) {
        return Js.num(writer(self).length);
    }

    /** Returns the latest writer error. / 최근 작성기 오류를 반환한다. */
    JsValue error(JsValue self, JsValue[] args) {
        return writer(self).error;
    }

    /** Moves the cursor within the current file length. / 현재 파일 길이 안에서 커서를 이동한다. */
    JsValue seek(JsValue self, JsValue[] args) {
        Writer writer = writer(self);
        Natives.requireArgs(args, 1, "seek", "FileWriter");
        long offset = (long) Ops.toNumber(args[0]);
        requireIdle(writer);
        try {
            writer.length = writer.file.getSize();
            writer.position = seekPosition(offset, writer.length);
        } catch (Failure failure) {
            throw api.domError(failure.getName(), failure.getMessage());
        }
        return Js.UNDEFINED;
    }

    /** Enqueues a Blob write without consuming its bytes on the caller's stack. / 호출 스택에서 바이트를 읽지 않고 Blob 쓰기를 예약한다. */
    JsValue write(JsValue self, JsValue[] args) {
        final Writer writer = writer(self);
        Natives.requireArgs(args, 1, "write", "FileWriter");
        final BlobApi.BlobObject blob = Natives.self(args[0], BlobApi.BlobObject.class);
        requireIdle(writer);
        final long total = blob.size();
        begin(writer, true, total, new Operation() {
            /** Writes a checked Blob to the virtual file. / 검증한 Blob을 가상 파일에 쓴다. */
            public void apply() throws IOException {
                if (total > FileSystemStore.VOLUME_BYTES) {
                    throw api.domError("QuotaExceededError", "The Blob exceeds the file system volume limit");
                }
                byte[] data = blob.readBytes();
                writer.position = writer.file.writeAtCursor(writer.position, data);
                writer.length = writer.file.getSize();
                writer.position = Math.min(writer.position, writer.length);
            }
        });
        return Js.UNDEFINED;
    }

    /** Enqueues a request to shorten or extend the file. / 파일을 줄이거나 늘리는 요청을 예약한다. */
    JsValue truncate(JsValue self, JsValue[] args) {
        final Writer writer = writer(self);
        Natives.requireArgs(args, 1, "truncate", "FileWriter");
        final long size = (long) Ops.toNumber(args[0]);
        requireIdle(writer);
        begin(writer, false, 0, new Operation() {
            /** Changes the file length and clips the writer cursor. / 파일 길이를 변경하고 작성기 커서를 그 안으로 제한한다. */
            public void apply() {
                writer.file.truncate(size);
                writer.length = size;
                writer.position = Math.min(writer.position, size);
            }
        });
        return Js.UNDEFINED;
    }

    /** Cancels outstanding write tasks and emits abort and writeend. / 대기 중인 쓰기 작업을 취소하고 abort 및 writeend를 보낸다. */
    JsValue abort(JsValue self, JsValue[] args) {
        Writer writer = writer(self);
        if (writer.state == WRITING) { // 번호를 바꿔 예약된 쓰기가 실행되지 않게 한다.
            long token = ++writer.epoch;
            writer.state = DONE;
            writer.error = api.domError("AbortError", "The file write was cancelled").getValue(api.realm());
            fire(writer, "abort", writer.loaded, writer.total);
            if (writer.epoch == token) { // abort 리스너가 시작한 다음 작업에는 앞 작업의 writeend를 보내지 않는다.
                fire(writer, "writeend", writer.loaded, writer.total);
            }
        }
        return Js.UNDEFINED;
    }

    /** Queues separate start and mutation tasks so writestart listeners can cancel. / writestart 리스너가 취소할 수 있게 시작과 파일 변경을 별개 작업으로 예약한다. */
    private void begin(final Writer writer, final boolean progress, long total, final Operation operation) {
        final long token = ++writer.epoch;
        writer.state = WRITING;
        writer.error = Js.NULL;
        writer.loaded = 0;
        writer.total = total;
        api.post(new Runnable() {
            /** Announces the start and schedules the file operation. / 시작을 알린 뒤 파일 동작을 예약한다. */
            public void run() {
                if (writer.epoch == token) {
                    fire(writer, "writestart", 0, writer.total);
                    api.post(new Runnable() {
                        /** Runs and reports the file operation if it remains current. / 아직 현재 작업이면 파일 동작을 실행하고 결과를 알린다. */
                        public void run() {
                            complete(writer, token, progress, operation);
                        }
                    });
                }
            }
        });
    }

    /** Commits the storage operation and dispatches its progress and terminal events. / 저장 작업을 확정하고 진행 및 완료 이벤트를 보낸다. */
    private void complete(Writer writer, long token, boolean progress, Operation operation) {
        if (writer.epoch != token) {
            return;
        }
        try {
            files.requireAccess();
            operation.apply();
        } catch (Failure failure) {
            fail(writer, token, api.domError(failure.getName(), failure.getMessage()));
            return;
        } catch (JsException failure) {
            fail(writer, token, failure);
            return;
        } catch (IOException unreadable) {
            fail(writer, token, api.domError("NotReadableError", "The Blob could not be read"));
            return;
        }
        writer.loaded = writer.total;
        if (progress) {
            fire(writer, "progress", writer.loaded, writer.total);
        }
        if (writer.epoch != token) {
            return;
        }
        writer.state = DONE;
        fire(writer, "write", writer.loaded, writer.total);
        if (writer.epoch == token) {
            fire(writer, "writeend", writer.loaded, writer.total);
        }
    }

    /** Publishes the operation error and its terminal event. / 작업 오류와 완료 이벤트를 전달한다. */
    private void fail(Writer writer, long token, JsException failure) {
        writer.state = DONE;
        writer.error = failure.getValue(api.realm());
        fire(writer, "error", writer.loaded, writer.total);
        if (writer.epoch == token) {
            fire(writer, "writeend", writer.loaded, writer.total);
        }
    }

    /** Dispatches a trusted ProgressEvent for a writer operation. / 작성기 동작의 신뢰된 ProgressEvent를 보낸다. */
    private static void fire(Writer writer, String type, long loaded, long total) {
        writer.dispatchTrustedEvent(new ProgressEvent(type, false, false, true, loaded, total));
    }

    /** Clamps a signed file offset to the file's bounds. / 부호 있는 파일 위치를 파일 범위 안으로 제한한다. */
    static long seekPosition(long offset, long length) {
        return offset < 0 ? Math.max(0, length + offset) : Math.min(offset, length);
    }

    /** Rejects a new writer operation if revoked or busy. / 권한 해제 또는 진행 중 상태에서 새 작성기 동작을 거부한다. */
    private void requireIdle(Writer writer) {
        files.requireAccess();
        if (writer.state == WRITING) {
            throw api.domError("InvalidStateError", "The FileWriter is busy");
        }
    }

    /** Gets a writer owned by this realm. / 이 렐름이 소유한 작성기를 구한다. */
    private Writer writer(JsValue self) {
        Writer target = (Writer) DomBridge.targetOf(self, Writer.class);
        if (target == null || target.api != this) {
            throw JsException.typeError("Illegal invocation");
        }
        return target;
    }

    /** One file mutation committed from the document or worker task. / 문서나 Worker의 작업으로 확정할 파일 변경 하나. */
    private interface Operation {
        /** Performs the file operation. / 파일 동작을 수행한다. */
        void apply() throws IOException;
    }

    /** Script-visible file writer EventTarget and operation state. / 스크립트에 노출하는 파일 작성기 EventTarget과 작업 상태. */
    private static final class Writer extends EventTarget {
        /** Realm bindings that created this writer. / 작성기를 만든 렐름 바인딩. */
        final FileWriterApi api;
        /** Mutable virtual file targeted by the writer. / 작성기가 대상으로 삼는 변경 가능한 가상 파일. */
        final Entry file;
        /** Current asynchronous writer phase. / 현재 비동기 작성기 단계. */
        int state = INIT;
        /** Last-known file length. / 마지막으로 확인한 파일 길이. */
        long length;
        /** Byte cursor. / 바이트 커서. */
        long position;
        /** Serial used to invalidate tasks from cancelled operations. / 취소한 작업의 대기 태스크를 무효화하는 일련번호. */
        long epoch;
        /** Bytes already written in the active operation. / 진행 중인 작업에서 이미 쓴 바이트 수. */
        long loaded;
        /** Bytes intended for the active operation. / 진행 중인 작업에서 쓰려고 한 바이트 수. */
        long total;
        /** Last write error, or null after beginning an operation. / 마지막 쓰기 오류. 작업을 시작하면 null. */
        JsValue error = Js.NULL;

        /** Starts with the byte cursor at the beginning of an active file. / 바이트 커서를 활성 파일 처음에 둔다. */
        Writer(FileWriterApi api, Entry file) {
            this.api = api;
            this.file = file;
            length = file.getSize();
        }
    }
}
