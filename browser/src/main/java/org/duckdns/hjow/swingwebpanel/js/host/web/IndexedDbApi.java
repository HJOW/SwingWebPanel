package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.IteratorHelper;
import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbCatalog;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Mode;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.State;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbFailure;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbKeyPath;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbOpenQueue;

/** Binds IndexedDB connections, requests and transactions to one script realm. / 한 스크립트 렐름에 IndexedDB 연결, 요청 및 트랜잭션을 바인딩한다. */
final class IndexedDbApi {
    /** Web platform services of the owning realm. / 소유 렐름의 웹 플랫폼 서비스. */
    final WebApis web;
    /** Realm used for argument conversion and returned values. / 인수 변환과 반환 값에 사용하는 렐름. */
    final JsRealm realm;
    /** IndexedDB key and range conversion for this realm. / 이 렐름의 IndexedDB 키와 범위 변환. */
    final IndexedDbKeys keys;
    /** Shared backend catalog. / 공유 저장 계층 카탈로그. */
    private final IdbCatalog catalog;
    /** Storage origin of this environment. / 이 환경의 저장소 오리진. */
    private final Origin origin;
    /** DOM wrapper and event services. / DOM 래퍼 및 이벤트 서비스. */
    private final DomBridge bridge;
    /** Script-visible object store, index and cursor bindings. / 스크립트에 표시하는 스토어, 인덱스, 커서 바인딩. */
    private final IndexedDbRecords records;
    /** Factory object used as the receiver of factory methods. / 팩토리 메서드의 수신자인 팩토리 객체. */
    private JsObject factory;
    /** Prototype of the list of names. / 이름 목록의 프로토타입. */
    private JsObject namesPrototype;
    /** Connections and pending opens, guarded by this set's monitor for realm shutdown. / 렐름 종료 시 이 집합의 모니터가 보호하는 연결 및 대기 열기 요청. */
    private final Set<Lifetime> resources = new LinkedHashSet<Lifetime>();
    /** Transactions currently active in the realm's task. / 렐름의 현재 작업에서 활성 상태인 트랜잭션. */
    private final Set<Tx> active = new LinkedHashSet<Tx>();
    /** Whether the environment has been disposed. / 환경이 폐기됐는지 여부. */
    private volatile boolean disposed;

    /** Creates bindings for a Window or Worker environment with its own origin. / 자체 오리진을 가진 Window 또는 Worker 환경에 바인딩을 만든다. */
    IndexedDbApi(WebApis web, IdbCatalog catalog, Origin origin) {
        this.web = web;
        this.realm = web.realm();
        this.bridge = web.bridge();
        this.catalog = catalog;
        this.origin = origin;
        keys = new IndexedDbKeys(bridge);
        records = new IndexedDbRecords(this);
    }

    /** Installs IndexedDB interfaces and the global factory. / IndexedDB 인터페이스와 전역 팩토리를 설치한다. */
    void install() {
        JsObject global = realm.getGlobalObject();
        keys.install();
        JsObject factoryPrototype = Natives.defineClass(realm, global, "IDBFactory", 0, null, null).prototype;
        factory = new JsObject(factoryPrototype);
        global.defineData("indexedDB", factory, false, true, true);
        methods(factoryPrototype, new String[] {"open", "deleteDatabase", "cmp", "databases"}, new int[] {1, 1, 2, 0});
        namesPrototype = Natives.defineClass(realm, global, "DOMStringList", 0, null, null).prototype;
        Natives.method(realm, namesPrototype, "contains", 1, this, "listContains");
        Natives.method(realm, namesPrototype, "item", 1, this, "listItem");
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Identifies IndexedDB events and event targets. / IndexedDB 이벤트 및 이벤트 대상을 식별한다. */
            public String classify(Object object) {
                if (object instanceof VersionEvent) {
                    return "IDBVersionChangeEvent";
                }
                return object instanceof Target ? ((Target) object).brand : null;
            }
        });
        JsObject req = define("IDBRequest", "EventTarget", Request.class, "success", "error");
        attributes(req, new String[] {"result", "error", "source", "transaction", "readyState"},
                new String[] {"result", "requestError", "source", "requestTransaction", "readyState"});
        define("IDBOpenDBRequest", "IDBRequest", Open.class, "blocked", "upgradeneeded");
        JsObject db = define("IDBDatabase", "EventTarget", Database.class, "abort", "close", "error", "versionchange");
        attributes(db, new String[] {"name", "version", "objectStoreNames"}, new String[] {"databaseName", "version", "databaseNames"});
        methods(db, new String[] {"close", "transaction", "createObjectStore", "deleteObjectStore"}, new int[] {0, 1, 1, 1});
        JsObject tx = define("IDBTransaction", "EventTarget", Tx.class, "abort", "complete", "error");
        attributes(tx, new String[] {"db", "error", "mode", "durability", "objectStoreNames"},
                new String[] {"transactionDb", "transactionError", "mode", "durability", "transactionNames"});
        methods(tx, new String[] {"abort", "commit", "objectStore"}, new int[] {0, 0, 1});
        JsObject event = define("IDBVersionChangeEvent", "Event", VersionEvent.class);
        attributes(event, new String[] {"oldVersion", "newVersion"}, new String[] {"oldVersion", "newVersion"});
        bridge.setConstructor("IDBVersionChangeEvent", new NativeFunction(realm, "IDBVersionChangeEvent", 1, null, new NativeFunction.Construct() {
            /** Constructs a version change event from an optional init dictionary. / 선택적인 초기화 딕셔너리로 버전 변경 이벤트를 만든다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                Natives.requireArgs(args, 1, "IDBVersionChangeEvent", "Window or WorkerGlobalScope");
                String name = Ops.toString(args[0]);
                JsValue options = Js.arg(args, 1);
                JsValue older = option(options, "oldVersion");
                JsValue newer = option(options, "newVersion");
                VersionEvent value = new VersionEvent(name, (long) Ops.toNumber(older.isUndefined() ? Js.num(0) : older),
                        newer.isNullOrUndefined() ? null : Long.valueOf((long) Ops.toNumber(newer)),
                        Ops.toBoolean(option(options, "bubbles")), Ops.toBoolean(option(options, "cancelable")));
                value.setComposed(Ops.toBoolean(option(options, "composed")));
                return bridge.wrap(value);
            }
        }));
        records.install();
    }

    /** Defines a DOM interface and its event handler properties. / DOM 인터페이스와 이벤트 처리기 속성을 정의한다. */
    private JsObject define(String name, String parent, Class<?> type, String... events) {
        JsObject prototype = bridge.defineInterface(name, parent, type, new String[0]).getPrototype();
        if (events.length != 0) {
            bridge.getEventHandlers().define(prototype, type, events);
        }
        return prototype;
    }

    /** Defines methods with their Web IDL lengths. / Web IDL 인수 개수로 메서드를 정의한다. */
    private void methods(JsObject prototype, String[] names, int[] lengths) {
        for (int i = 0; i < names.length; i++) { // 메서드 이름과 필수 인수 개수를 각각 적용한다.
            Natives.method(realm, prototype, names[i], lengths[i], this, names[i]);
        }
    }

    /** Defines read-only attributes. / 읽기 전용 속성을 정의한다. */
    private void attributes(JsObject prototype, String[] names, String[] handlers) {
        for (int i = 0; i < names.length; i++) { // 스크립트 속성을 해당 Java 처리기에 연결한다.
            Natives.getter(realm, prototype, names[i], this, handlers[i]);
        }
    }

    /** Reads a dictionary member with the Web IDL empty-dictionary default. / Web IDL 빈 딕셔너리 기본값을 적용해 멤버를 읽는다. */
    static JsValue option(JsValue options, String name) {
        if (options.isNullOrUndefined()) {
            return Js.UNDEFINED;
        }
        if (!(options instanceof JsObject)) {
            throw JsException.typeError("IndexedDB options must be an object");
        }
        return ((JsObject) options).get(name);
    }

    /** Checks the factory receiver before processing arguments. / 인수를 처리하기 전에 팩토리 수신자를 확인한다. */
    private void checkFactory(JsValue self) {
        if (self != factory) {
            throw JsException.typeError("Illegal invocation");
        }
    }

    /** Returns the backing target with its required interface brand. / 필요한 인터페이스 브랜드로 대상 객체를 반환한다. */
    private static <T> T target(JsValue self, Class<T> type) {
        Object target = DomBridge.targetOf(self, type);
        if (target == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return type.cast(target);
    }

    /** Wraps a target for script. / 스크립트용으로 대상을 감싼다. */
    JsObject wrap(Object object) {
        return bridge.wrap(object);
    }

    /** Converts a backend failure to a script exception. / 저장 계층 오류를 스크립트 예외로 바꾼다. */
    JsException error(IdbFailure failure) {
        return web.domError(failure.getName(), failure.getMessage());
    }

    /** Checks that a realm has access to storage. / 렐름이 저장소에 접근할 수 있는지 확인한다. */
    private void checkOrigin() {
        if (disposed || origin == null || origin.isOpaque()) {
            throw web.domError("SecurityError", "IndexedDB is unavailable to this environment");
        }
    }

    /** Compares two valid keys. / 유효한 키 두 개를 비교한다. */
    JsValue cmp(JsValue self, JsValue[] args) {
        checkFactory(self);
        return keys.compare(self, args);
    }

    /** Queues a database open request with a checked version. / 검증한 버전으로 데이터베이스 열기 요청을 예약한다. */
    JsValue open(JsValue self, JsValue[] args) {
        checkFactory(self);
        Natives.requireArgs(args, 1, "open", "IDBFactory");
        String name = Ops.toString(args[0]);
        JsValue arg = Js.arg(args, 1);
        long version = 0;
        if (!arg.isUndefined()) {
            double number = Math.floor(Ops.toNumber(arg));
            if (!(number >= 1 && number <= 9007199254740991d)) {
                throw JsException.typeError("IndexedDB version must be a positive safe integer");
            }
            version = (long) number;
        }
        return submit(name, version, false);
    }

    /** Queues deletion of a database. / 데이터베이스 삭제를 예약한다. */
    JsValue deleteDatabase(JsValue self, JsValue[] args) {
        checkFactory(self);
        Natives.requireArgs(args, 1, "deleteDatabase", "IDBFactory");
        return submit(Ops.toString(args[0]), 0, true);
    }

    /** Queues an open or delete request in its database's order. / 데이터베이스의 순서에 따라 열기 또는 삭제 요청을 예약한다. */
    private JsValue submit(String name, long version, boolean deleting) {
        checkOrigin();
        Open request = new Open(name, version, deleting, catalog.queue(origin, name));
        // 폐기와 요청 등록이 교차해 큐에 남지 않도록 등록과 삽입을 함께 수행한다.
        synchronized (resources) {
            if (disposed) {
                checkOrigin();
            }
            resources.add(request);
            request.queue.submit(request);
        }
        return wrap(request);
    }

    /** Resolves the versioned database list in a queued task. / 예약한 작업에서 버전이 확정된 데이터베이스 목록을 해결한다. */
    JsValue databases(JsValue self, JsValue[] args) {
        checkFactory(self);
        final PromiseCapability promise = PromiseInterop.newCapability(realm);
        if (origin == null || origin.isOpaque()) {
            promise.reject(web.domError("SecurityError", "IndexedDB is unavailable to this environment").getValue(realm));
        } else {
            web.post(new Runnable() {
                /** Copies database names and versions into a realm array. / 데이터베이스 이름과 버전을 렐름 배열로 복사한다. */
                public void run() {
                    List<JsValue> result = new ArrayList<JsValue>();
                    for (IdbDatabase database : catalog.versioned(origin)) { // 확정된 각 데이터베이스를 정보 객체로 복사한다.
                        JsObject entry = realm.newObject();
                        entry.createDataProperty("name", Js.str(database.name()));
                        entry.createDataProperty("version", Js.num(database.version()));
                        result.add(entry);
                    }
                    promise.resolve(realm.newArray(result));
                }
            });
        }
        return promise.getPromise();
    }

    /** Returns the completed request result or throws for a pending request. / 완료한 요청의 결과를 반환하고 대기 중이면 예외를 던진다. */
    JsValue result(JsValue self, JsValue[] args) {
        Request request = target(self, Request.class);
        requireDone(request);
        return request.result;
    }

    /** Returns the completed request's error. / 완료한 요청의 오류를 반환한다. */
    JsValue requestError(JsValue self, JsValue[] args) {
        Request request = target(self, Request.class);
        requireDone(request);
        return request.error;
    }

    /** Rejects access to pending request result and error. / 대기 중인 요청의 결과와 오류 접근을 거부한다. */
    private void requireDone(Request request) {
        if (!request.done) {
            throw web.domError("InvalidStateError", "The request is still pending");
        }
    }

    /** Returns the source of a data request. / 데이터 요청의 소스를 반환한다. */
    JsValue source(JsValue self, JsValue[] args) {
        return target(self, Request.class).source;
    }

    /** Returns the transaction that owns a request. / 요청을 소유한 트랜잭션을 반환한다. */
    JsValue requestTransaction(JsValue self, JsValue[] args) {
        Tx tx = target(self, Request.class).tx;
        return tx == null ? Js.NULL : wrap(tx);
    }

    /** Returns pending or done. / 대기 또는 완료 상태를 반환한다. */
    JsValue readyState(JsValue self, JsValue[] args) {
        return Js.str(target(self, Request.class).done ? "done" : "pending");
    }

    /** Returns the connection name. / 연결 이름을 반환한다. */
    JsValue databaseName(JsValue self, JsValue[] args) {
        return Js.str(target(self, Database.class).backend.name());
    }

    /** Returns the version associated with this connection. / 이 연결에 해당하는 버전을 반환한다. */
    JsValue version(JsValue self, JsValue[] args) {
        return Js.num(target(self, Database.class).version);
    }

    /** Returns the store names visible to a connection, including schema changes during upgrade. / 업그레이드 중 스키마 변경을 포함해 이 연결에 보이는 스토어 이름을 반환한다. */
    JsValue databaseNames(JsValue self, JsValue[] args) {
        return target(self, Database.class).names;
    }

    /** Returns the previous version associated with an event. / 이벤트에 해당하는 이전 버전을 반환한다. */
    JsValue oldVersion(JsValue self, JsValue[] args) {
        return Js.num(target(self, VersionEvent.class).oldVersion);
    }

    /** Returns the new version or null for deletion. / 새 버전을 반환하고 삭제이면 null을 반환한다. */
    JsValue newVersion(JsValue self, JsValue[] args) {
        Long version = target(self, VersionEvent.class).newVersion;
        return version == null ? Js.NULL : Js.num(version.longValue());
    }

    /** Marks a connection for closure once its transactions have ended. / 연결을 트랜잭션 종료 후 닫도록 표시한다. */
    JsValue close(JsValue self, JsValue[] args) {
        Database db = target(self, Database.class);
        db.closePending = true;
        db.disconnectIfIdle();
        return Js.UNDEFINED;
    }

    /** Creates a read-only or read-write transaction at the end of the connection's queue. / 연결 큐 끝에 읽기 전용 또는 읽기·쓰기 트랜잭션을 만든다. */
    JsValue transaction(JsValue self, JsValue[] args) {
        Database db = target(self, Database.class);
        Natives.requireArgs(args, 1, "transaction", "IDBDatabase");
        Set<String> scope = scope(args[0]);
        JsValue modeValue = Js.arg(args, 1);
        String mode = modeValue.isUndefined() ? "readonly" : Ops.toString(modeValue);
        if (!"readonly".equals(mode) && !"readwrite".equals(mode)) {
            throw JsException.typeError("Invalid IndexedDB transaction mode");
        }
        JsValue durabilityValue = option(Js.arg(args, 2), "durability");
        String durability = durabilityValue.isUndefined() ? "default" : Ops.toString(durabilityValue);
        if (!"default".equals(durability) && !"strict".equals(durability) && !"relaxed".equals(durability)) {
            throw JsException.typeError("Invalid IndexedDB transaction durability");
        }
        if (db.closePending || db.upgrade != null) {
            throw web.domError("InvalidStateError", "The connection is closing or upgrading");
        }
        try {
            Tx tx = db.start(db.backend.begin(scope, "readonly".equals(mode) ? Mode.READONLY : Mode.READWRITE), scope, durability, null);
            tx.watch();
            activate(tx);
            return wrap(tx);
        } catch (IdbFailure failure) {
            throw error(failure);
        }
    }

    /** Converts the store names union and removes duplicates. / 스토어 이름 합집합을 변환하고 중복을 제거한다. */
    private Set<String> scope(JsValue value) {
        Set<String> scope = new LinkedHashSet<String>();
        JsValue iterator = value instanceof JsObject ? Ops.getMethod(realm, value, WellKnownSymbols.ITERATOR) : Js.UNDEFINED;
        if (iterator.isUndefined()) {
            scope.add(Ops.toString(value));
            return scope;
        }
        IteratorRecord record = new IteratorRecord(IteratorHelper.getIteratorFromMethod(value, iterator));
        try {
            int count = 0;
            for (JsValue next = record.stepValue(); next != null; next = record.stepValue()) { // 입력 순서대로 시퀀스 원소를 DOMString으로 바꾼다.
                if (++count > 65536) {
                    throw web.domError("QuotaExceededError", "The IndexedDB store name sequence is too long");
                }
                scope.add(Ops.toString(next));
            }
        } catch (JsException failed) {
            record.closeOnError();
            throw failed;
        }
        return scope;
    }

    /** Creates an object store and returns its handle during an active upgrade. / 활성 업그레이드 중 객체 저장소를 만들고 핸들을 반환한다. */
    JsValue createObjectStore(JsValue self, JsValue[] args) {
        Database db = target(self, Database.class);
        Natives.requireArgs(args, 1, "createObjectStore", "IDBDatabase");
        String name = Ops.toString(args[0]);
        JsValue options = Js.arg(args, 1);
        IdbKeyPath keyPath = keys.keyPath(option(options, "keyPath"));
        boolean auto = Ops.toBoolean(option(options, "autoIncrement"));
        Tx tx = upgrade(db);
        try {
            tx.prepareBeforeSchema();
            tx.backend.createStore(name, keyPath, auto);
            tx.schemaChanged();
            return records.store(tx, name);
        } catch (IdbFailure failure) {
            throw error(failure);
        }
    }

    /** Deletes an object store during an active upgrade. / 활성 업그레이드 중 객체 저장소를 삭제한다. */
    JsValue deleteObjectStore(JsValue self, JsValue[] args) {
        Database db = target(self, Database.class);
        Natives.requireArgs(args, 1, "deleteObjectStore", "IDBDatabase");
        String name = Ops.toString(args[0]);
        Tx tx = upgrade(db);
        try {
            tx.prepareBeforeSchema();
            tx.backend.deleteStore(name);
            records.removeStore(tx, name);
            tx.schemaChanged();
        } catch (IdbFailure failure) {
            throw error(failure);
        }
        return Js.UNDEFINED;
    }

    /** Validates connection state for a schema operation. / 스키마 연산에 필요한 연결 상태를 확인한다. */
    private Tx upgrade(Database database) {
        if (database.upgrade == null) {
            throw web.domError("InvalidStateError", "A version change transaction is required");
        }
        database.upgrade.requireActive();
        return database.upgrade;
    }

    /** Returns the database connection that owns the transaction. / 트랜잭션을 소유하는 데이터베이스 연결을 반환한다. */
    JsValue transactionDb(JsValue self, JsValue[] args) {
        return wrap(target(self, Tx.class).db);
    }

    /** Returns the transaction error, or null while none is recorded. / 트랜잭션 오류를 반환하며 오류가 없으면 null을 반환한다. */
    JsValue transactionError(JsValue self, JsValue[] args) {
        return target(self, Tx.class).error;
    }

    /** Returns the transaction access mode. / 트랜잭션 접근 모드를 반환한다. */
    JsValue mode(JsValue self, JsValue[] args) {
        return Js.str(target(self, Tx.class).backend.mode().name().toLowerCase(java.util.Locale.ENGLISH));
    }

    /** Returns the configured durability hint. / 설정한 내구성 힌트를 반환한다. */
    JsValue durability(JsValue self, JsValue[] args) {
        return Js.str(target(self, Tx.class).durability);
    }

    /** Returns the names of the object stores within this transaction. / 트랜잭션 범위 안의 객체 저장소 이름을 반환한다. */
    JsValue transactionNames(JsValue self, JsValue[] args) {
        return target(self, Tx.class).names;
    }

    /** Returns the stable handle for a store within the transaction. / 트랜잭션 내 스토어의 동일한 핸들을 반환한다. */
    JsValue objectStore(JsValue self, JsValue[] args) {
        Tx tx = target(self, Tx.class);
        Natives.requireArgs(args, 1, "objectStore", "IDBTransaction");
        String name = Ops.toString(args[0]);
        if (tx.finished || tx.committing) {
            throw web.domError("InvalidStateError", "The transaction has finished");
        }
        if (!tx.names.values.contains(name)) {
            throw web.domError("NotFoundError", "The object store is outside the transaction's scope");
        }
        return records.store(tx, name);
    }

    /** Aborts a transaction and schedules its abort events. / 트랜잭션을 중단하고 중단 이벤트를 예약한다. */
    JsValue abort(JsValue self, JsValue[] args) {
        Tx tx = target(self, Tx.class);
        if (tx.finished || tx.committing || tx.aborting) {
            throw web.domError("InvalidStateError", "The transaction has finished");
        }
        tx.abortBackend();
        tx.schedule();
        return Js.UNDEFINED;
    }

    /** Stops accepting additional requests and commits after pending ones run. / 새 요청을 거부하고 대기 요청 실행 후 확정한다. */
    JsValue commit(JsValue self, JsValue[] args) {
        Tx tx = target(self, Tx.class);
        if (!tx.active || tx.aborting || tx.finished || tx.committing) {
            throw web.domError("InvalidStateError", "The transaction is not active");
        }
        tx.committing = true;
        tx.schedule();
        return Js.UNDEFINED;
    }

    /** Finds a string in a DOMStringList. / DOMStringList에서 문자열을 찾는다. */
    JsValue listContains(JsValue self, JsValue[] args) {
        Names names = Natives.self(self, Names.class);
        Natives.requireArgs(args, 1, "contains", "DOMStringList");
        return Js.bool(names.values.contains(Ops.toString(args[0])));
    }

    /** Returns the corresponding list item or null when out of bounds. / 이름 목록의 항목을 반환하고 범위 밖이면 null을 반환한다. */
    JsValue listItem(JsValue self, JsValue[] args) {
        Names names = Natives.self(self, Names.class);
        Natives.requireArgs(args, 1, "item", "DOMStringList");
        long index = ((long) Ops.toNumber(args[0])) & 0xffffffffL;
        return index < names.values.size() ? Js.str(names.values.get((int) index)) : Js.NULL;
    }

    /** Activates a transaction until the realm completes this task and its microtasks. / 렐름이 현재 작업과 마이크로태스크를 끝낼 때까지 트랜잭션을 활성화한다. */
    private void activate(Tx tx) {
        tx.active = true;
        active.add(tx);
    }

    /** Marks the task's transactions inactive and requests progress for them. / 현재 작업의 트랜잭션을 비활성화하고 진행을 예약한다. */
    void finishTask() {
        for (Tx tx : active) { // 이 작업에서 활성화한 트랜잭션만 비활성화한다.
            tx.active = false;
            tx.schedule();
        }
        active.clear();
    }

    /** Checks for open requests or connections before worker retirement.
     * 워커를 회수하기 전에 남아 있는 요청과 연결을 확인한다.
     * @return true while callbacks can arrive / 콜백이 도착할 수 있으면 참 */
    boolean hasResources() {
        synchronized (resources) {
            return !resources.isEmpty();
        }
    }



    /** Closes outstanding requests and connections after realm shutdown. / 렐름 종료 후 남은 열기 요청과 연결을 닫는다. */
    void dispose() {
        List<Lifetime> closing;
        synchronized (resources) {
            disposed = true;
            closing = new ArrayList<Lifetime>(resources);
            resources.clear();
        }
        for (Lifetime item : closing) { // 카탈로그 통지를 보낼 때 렐름의 수명 잠금을 쥐지 않는다.
            item.release();
        }
    }

    /** Removes a finished open request or closed connection from the realm. / 완료한 열기 요청 또는 닫힌 연결을 렐름에서 제거한다. */
    private void forget(Lifetime item) {
        synchronized (resources) {
            resources.remove(item);
        }
    }

    /** Resource to release when the Web API environment is canceled. / 웹 API 환경 취소 시 해제할 자원. */
    private interface Lifetime {
        /** Releases storage resources without executing script. / 스크립트 실행 없이 저장소 자원을 해제한다. */
        void release();
    }

    /** DOM event target with an IndexedDB interface name. / IndexedDB 인터페이스 이름을 가진 DOM 이벤트 대상. */
    private static class Target extends EventTarget {
        /** Interface to use for the script wrapper. / 스크립트 래퍼에 사용하는 인터페이스. */
        final String brand;

        /** Sets the interface for the lifetime of the target. / 대상 수명 동안 사용할 인터페이스를 설정한다. */
        Target(String brand) {
            this.brand = brand;
        }
    }

    /** Mutable state of an IDBRequest. / IDBRequest의 변경 가능한 상태. */
    static class Request extends Target {
        /** Owning transaction if present. / 요청을 소유한 트랜잭션이 있으면 그 트랜잭션. */
        Tx tx;
        /** Source object of the request. / 요청의 소스 객체. */
        final JsValue source;
        /** True once a result or error is observable. / 결과 또는 오류를 관찰할 수 있게 되면 true. */
        boolean done;
        /** Latest result value. / 최신 결과 값. */
        JsValue result = Js.UNDEFINED;
        /** Latest error value. / 최신 오류 값. */
        JsValue error = Js.NULL;

        /** Creates a pending request. / 대기 중인 요청을 만든다. */
        Request(String brand, Tx tx, JsValue source) {
            super(brand);
            this.tx = tx;
            this.source = source;
        }

        /** Sets the request result before dispatching success. / 성공 이벤트 전에 요청 결과를 설정한다. */
        void succeed(JsValue value, Event event) {
            done = true;
            result = value;
            error = Js.NULL;
            dispatchTrustedEvent(event);
        }

        /** Dispatches the error and checks whether its default action should run. / 오류를 보내고 기본 동작을 실행할지 확인한다. */
        boolean fail(JsValue value) {
            done = true;
            result = Js.UNDEFINED;
            error = value;
            RequestEvent event = new RequestEvent("error", true, true);
            boolean abort = dispatchTrustedEvent(event);
            if (event.threw && tx != null) {
                tx.abortFromListener();
                return false;
            }
            return abort;
        }

        /** Bubbles transaction request errors to the transaction. / 트랜잭션 요청 오류를 트랜잭션으로 버블링한다. */
        protected EventTarget getEventParent(Event event) {
            return tx;
        }
    }

    /** Request event that observes uncaught listener exceptions without stopping later listeners. / 후속 리스너를 막지 않고 잡히지 않은 예외를 감지하는 요청 이벤트. */
    private static class RequestEvent extends Event {
        /** Whether any script listener threw during dispatch. / 전달 중 스크립트 리스너가 예외를 던졌는지 여부. */
        boolean threw;

        /** Creates a request event. / 요청 이벤트를 만든다. */
        RequestEvent(String type, boolean bubbles, boolean cancelable) {
            super(type, bubbles, cancelable);
        }

        /** Remembers that a listener reported a script exception. / 리스너가 스크립트 예외를 보고했음을 기록한다. */
        public void listenerThrew() {
            threw = true;
        }
    }

    /** Version change event payload used by open, blocked and deletion. / 열기, 차단 및 삭제에 쓰는 버전 변경 이벤트 데이터. */
    private static final class VersionEvent extends RequestEvent {
        /** Previously committed version. / 이전에 확정된 버전. */
        final long oldVersion;
        /** Requested version or null for deletion. / 요청 버전이며 삭제이면 null. */
        final Long newVersion;

        /** Creates a version change event. / 버전 변경 이벤트를 만든다. */
        VersionEvent(String type, long oldVersion, Long newVersion, boolean bubbles, boolean cancelable) {
            super(type, bubbles, cancelable);
            this.oldVersion = oldVersion;
            this.newVersion = newVersion;
        }
    }

    /** One open or delete request in the database's shared queue. / 데이터베이스 공유 큐의 열기 또는 삭제 요청 하나. */
    private final class Open extends Request implements IdbOpenQueue.Request, Lifetime {
        /** Requested database name. / 요청한 데이터베이스 이름. */
        final String name;
        /** Requested version, or zero for the default. / 요청 버전이며 기본값이면 0. */
        final long requested;
        /** True when the request deletes the database. / 데이터베이스 삭제 요청이면 true. */
        final boolean deleting;
        /** Queue for this database name. / 이 데이터베이스 이름의 큐. */
        final IdbOpenQueue queue;
        /** Backend selected at the head of the queue. / 큐의 맨 앞에 도착한 뒤 선택한 저장 계층. */
        IdbDatabase backend;
        /** Version when the operation started. / 연산 시작 때의 버전. */
        long previous;
        /** Version for an open request. / 열기 요청의 버전. */
        long wanted;
        /** Whether this request dispatched a final event in its realm. / 요청이 자기 렐름에서 마지막 이벤트를 보냈는지 여부. */
        boolean finished;

        /** Records an open or delete request before scheduling it. / 열기 또는 삭제 요청을 예약하기 전에 보관한다. */
        Open(String name, long requested, boolean deleting, IdbOpenQueue queue) {
            super("IDBOpenDBRequest", null, Js.NULL);
            this.name = name;
            this.requested = requested;
            this.deleting = deleting;
            this.queue = queue;
        }

        /** Starts the operation in the owning realm when this request reaches the queue head. / 요청이 큐의 맨 앞에 도착했을 때 소유 렐름에서 연산을 시작한다. */
        public void post() {
            web.post(new Runnable() {
                /** Checks the current version and waits for old connections as needed. / 현재 버전을 확인하고 필요하면 기존 연결이 닫힐 때까지 기다린다. */
                public void run() {
                    begin();
                }
            });
        }

        /** Chooses the version and sends version change events before modifying a database. / 데이터베이스를 변경하기 전에 버전을 선택하고 버전 변경 이벤트를 보낸다. */
        private void begin() {
            if (!queue.isActive(this)) {
                return;
            }
            try {
                backend = catalog.database(origin, name, queue, this);
                if (queue.isDisconnected(this)) {
                    backend.reloadIfIdle();
                }
                previous = backend.version();
                wanted = requested == 0 ? Math.max(1, previous) : requested;
                if (!deleting && wanted < previous) {
                    failOpen(web.domError("VersionError", "The requested version is older than the current version"));
                    return;
                }
                if (!deleting && wanted == previous) {
                    try {
                        completeOpen(connect());
                    } catch (JsException canceled) {
                        failOpen(canceled);
                    }
                    return;
                }
                final Long change = deleting ? null : Long.valueOf(wanted);
                queue.waitForConnections(this, previous, change, new IdbOpenQueue.Task() {
                    /** Posts a blocked event after the incumbent connections have received versionchange. / 기존 연결에 versionchange가 전달된 뒤 blocked 이벤트를 예약한다. */
                    public void post() {
                        web.post(new Runnable() {
                            /** Dispatches blocked in the requesting realm. / 요청 렐름에서 blocked 이벤트를 보낸다. */
                            public void run() {
                                dispatchTrustedEvent(new VersionEvent("blocked", previous, change, false, false));
                            }
                        });
                    }
                }, new IdbOpenQueue.Task() {
                    /** Posts deletion or upgrade to the requesting realm. / 요청 렐름에 삭제 또는 업그레이드를 예약한다. */
                    public void post() {
                        web.post(new Runnable() {
                            /** Runs the operation after all old connections closed. / 기존 연결이 모두 닫힌 뒤 연산을 실행한다. */
                            public void run() {
                                change();
                            }
                        });
                    }
                });
            } catch (IdbFailure failure) {
                failOpen(error(failure));
            }
        }

        /** Deletes the backend or starts an exclusive upgrade transaction. / 저장 계층을 삭제하거나 단독 업그레이드 트랜잭션을 시작한다. */
        private void change() {
            if (!queue.isActive(this)) {
                return;
            }
            try {
                if (deleting) {
                    catalog.delete(backend);
                    finished = true;
                    try {
                        succeed(Js.UNDEFINED, new VersionEvent("success", previous, null, false, false));
                    } finally {
                        release();
                    }
                    return;
                }
                Database db = connect();
                try {
                    tx = db.start(backend.upgrade(wanted), backend.storeNames(), "default", this);
                    db.upgrade = tx;
                    tx.watch();
                } catch (IdbFailure failure) {
                    db.release();
                    throw failure;
                }
            } catch (IdbFailure failure) {
                failOpen(error(failure));
            } catch (JsException failure) {
                failOpen(failure);
            }
        }

        /** Creates and registers the new connection while this request owns the queue. / 요청이 큐를 소유할 때 새 연결을 만들고 등록한다. */
        private Database connect() {
            Database db = new Database(backend, wanted, queue);
            synchronized (resources) {
                if (disposed || !queue.connect(this, db)) {
                    throw web.domError("AbortError", "The connection request was canceled");
                }
                resources.add(db);
            }
            return db;
        }

        /** Delivers the upgradeneeded event with a visible connection and transaction. / 연결과 트랜잭션을 공개한 상태로 upgradeneeded 이벤트를 보낸다. */
        void upgradeStarted(Tx transaction) {
            result = wrap(transaction.db);
            done = true;
            VersionEvent event = new VersionEvent("upgradeneeded", previous, Long.valueOf(wanted), false, false);
            dispatchTrustedEvent(event);
            if (event.threw) {
                transaction.abortFromListener();
            }
        }

        /** Completes an open after an optional version change. / 필요에 따른 버전 변경 후 열기를 완료한다. */
        void completeOpen(Database db) {
            if (finished) {
                return;
            }
            tx = null;
            if (db.closePending) {
                failOpen(web.domError("AbortError", "The connection closed during the version change"));
                return;
            }
            finished = true;
            try {
                succeed(wrap(db), new Event("success"));
            } finally {
                release();
            }
        }

        /** Sends an open request error and releases its place in the queue. / 열기 요청 오류를 보내고 큐의 자리를 반환한다. */
        private void failOpen(JsException failure) {
            if (finished) {
                return;
            }
            finished = true;
            tx = null;
            try {
                fail(failure.getValue(realm));
            } finally {
                release();
            }
        }

        /** Removes this request from both the realm and the open queue. / 요청을 렐름과 열기 큐에서 제거한다. */
        public void release() {
            forget(this);
            queue.finish(this);
        }

        /** Schedules a host-aborted open result in the owning realm. / 열린 요청이 호스트에서 중단됐다는 결과를 소유 렐름에 예약한다. */
        public void cleared() {
            web.post(new Runnable() {
                /** Completes the pending open with an abort error if it has not already ended. / 열기 요청이 아직 끝나지 않았으면 중단 오류로 완료한다. */
                public void run() {
                    failOpen(web.domError("AbortError", "IndexedDB storage was cleared"));
                }
            });
        }
    }

    /** One live database connection, with a set of pending transactions. / 대기 트랜잭션 집합을 가진 열린 데이터베이스 연결 하나. */
    private final class Database extends Target implements IdbOpenQueue.Connection, Lifetime {
        /** The connected backend. / 연결된 저장 계층. */
        final IdbDatabase backend;
        /** Version visible to this connection. / 연결에 보이는 버전. */
        final long version;
        /** Open queue tracking this connection. / 연결을 추적하는 열기 큐. */
        final IdbOpenQueue queue;
        /** Live list of object store names. / 살아 있는 객체 저장소 이름 목록. */
        final Names names;
        /** Transactions that prevent immediate closure. / 바로 닫히는 것을 막는 트랜잭션. */
        final Set<Tx> transactions = new LinkedHashSet<Tx>();
        /** Upgrade transaction while one is in progress. / 진행 중인 업그레이드 트랜잭션. */
        Tx upgrade;
        /** True once the connection no longer accepts new transactions. / 연결이 새 트랜잭션을 받지 않으면 true. */
        volatile boolean closePending;

        /** Creates a handle for the version selected by the open operation. / 열기 연산에서 선택한 버전의 핸들을 만든다. */
        Database(IdbDatabase backend, long version, IdbOpenQueue queue) {
            super("IDBDatabase");
            this.backend = backend;
            this.version = version;
            this.queue = queue;
            names = names(backend.storeNames());
        }

        /** Adds a transaction to this connection's lifetime. / 이 연결 수명에 트랜잭션을 추가한다. */
        Tx start(IdbDatabase.Transaction backend, Collection<String> scope, String durability, Open open) {
            Tx tx = new Tx(this, backend, scope, durability, open);
            synchronized (transactions) {
                if (closePending) {
                    backend.abort();
                    throw web.domError("InvalidStateError", "The connection is closing");
                }
                transactions.add(tx);
            }
            return tx;
        }

        /** Posts versionchange to the connected realm and acknowledges dispatch. / 연결 렐름에 versionchange를 예약하고 전달 처리를 완료한다. */
        public void versionChange(final long previous, final Long wanted, final Runnable delivered) {
            web.post(new Runnable() {
                /** Skips connections already closing and always acknowledges delivery if the task runs. / 이미 닫히는 연결은 건너뛰고 작업 실행 시 전달 처리를 완료한다. */
                public void run() {
                    try {
                        if (!closePending) {
                            dispatchTrustedEvent(new VersionEvent("versionchange", previous, wanted, false, false));
                        }
                    } finally {
                        delivered.run();
                    }
                }
            });
        }

        /** Forcibly closes this connection after host storage clearing. / 호스트의 저장소 삭제 후 이 연결을 강제로 닫는다. */
        public void cleared() {
            closePending = true;
            web.post(new Runnable() {
                /** Releases the connection and notifies its script listeners. / 연결을 놓고 스크립트 리스너에 알린다. */
                public void run() {
                    release();
                    dispatchTrustedEvent(new Event("close"));
                }
            });
        }

        /** Assigns queue closure only when the set of running transactions is empty. / 실행 트랜잭션 집합이 비었을 때 큐의 연결을 종료한다. */
        void disconnectIfIdle() {
            synchronized (transactions) {
                if (!closePending || !transactions.isEmpty()) {
                    return;
                }
            }
            forget(this);
            queue.disconnect(this);
        }

        /** Aborts transactions after destruction of the owning realm and closes the connection. / 소유 렐름이 사라지면 트랜잭션을 중단하고 연결을 닫는다. */
        public void release() {
            List<Tx> aborting;
            synchronized (transactions) {
                closePending = true;
                aborting = new ArrayList<Tx>(transactions);
                transactions.clear();
            }
            for (Tx tx : aborting) { // 스크립트에는 통지하지 않고 진행 상태를 저장 계층에서 제거한다.
                tx.abortBackend();
            }
            disconnectIfIdle();
        }
    }

    /** Work queued for a transaction request. / 트랜잭션 요청을 위해 예약한 작업. */
    interface Operation {
        /** Performs one operation against the started backend. / 시작된 저장 계층에서 연산 한 개를 실행한다. */
        JsValue apply();
    }

    /** Pairs one request with its deferred storage operation. / 요청에 나중에 실행할 저장 연산을 연결한다. */
    private static final class Job {
        /** Script request to finish. / 완료할 스크립트 요청. */
        final Request request;
        /** Storage operation. / 저장 연산. */
        final Operation operation;
        /** Whether storage work already ran before a schema mutation or event dispatch. / 스키마 변경 또는 이벤트 전달 전에 저장 연산이 실행됐는지 여부. */
        boolean prepared;
        /** Operation result before delivery. / 전달하기 전의 연산 결과. */
        JsValue result;
        /** Operation error before delivery. / 전달하기 전의 연산 오류. */
        JsException failure;

        /** Creates a queued transaction job. / 대기 트랜잭션 작업을 만든다. */
        Job(Request request, Operation operation) {
            this.request = request;
            this.operation = operation;
        }
    }

    /** Script transaction whose work runs in separate realm tasks. / 렐름의 별도 작업에서 실행하는 스크립트 트랜잭션. */
    final class Tx extends Target {
        /** The connection used by the transaction. / 트랜잭션이 사용하는 연결. */
        final Database db;
        /** Transaction's storage view. / 트랜잭션의 저장 계층 뷰. */
        final IdbDatabase.Transaction backend;
        /** Name list within the transaction's scope. / 트랜잭션 범위 안의 이름 목록. */
        final Names names;
        /** Hint passed to the backing store. / 저장 계층에 전달하는 힌트. */
        final String durability;
        /** Request that initiated an upgrade. / 업그레이드를 시작한 요청. */
        final Open open;
        /** Stable object store handles belonging to this transaction. / 이 트랜잭션이 소유하는 동일한 객체 저장소 핸들. */
        final Map<String, IndexedDbRecords.Store> stores = new HashMap<String, IndexedDbRecords.Store>();
        /** Deferred operations in request order. / 요청 순서로 보관한 지연 연산. */
        private final Deque<Job> jobs = new ArrayDeque<Job>();
        /** Not-yet-applied jobs in request order. / 요청 순서의 아직 실행되지 않은 작업. */
        private final Deque<Job> unapplied = new ArrayDeque<Job>();
        /** Whether new requests are accepted in the current script task. / 현재 스크립트 작업에서 새 요청을 받을지 여부. */
        boolean active;
        /** Whether finalization was requested explicitly. / 명시적으로 완료가 요청됐는지 여부. */
        boolean committing;
        /** Whether the backend has been requested to abort. / 저장 계층의 중단을 요청했는지 여부. */
        volatile boolean aborting;
        /** Whether completion has been delivered. / 완료 통지가 전달됐는지 여부. */
        boolean finished;
        /** Whether upgradeneeded has been sent for this transaction. / 이 트랜잭션의 upgradeneeded 전달 여부. */
        boolean upgradeStarted;
        /** Whether a task is already queued on the script thread. / 스크립트 스레드에 이미 작업을 예약했는지 여부. */
        boolean scheduled;
        /** Error that caused the transaction to abort. / 트랜잭션을 중단하게 한 오류. */
        JsValue error = Js.NULL;

        /** Creates the script transaction around its independent storage view. / 독립 저장 계층 뷰를 감싼 스크립트 트랜잭션을 만든다. */
        Tx(Database db, IdbDatabase.Transaction backend, Collection<String> scope, String durability, Open open) {
            super("IDBTransaction");
            this.db = db;
            this.backend = backend;
            this.names = names(scope);
            this.durability = durability;
            this.open = open;
        }

        /** Queues a realm task when the backend gets its turn. / 저장 계층의 실행 순서가 오면 렐름 작업을 예약한다. */
        void watch() {
            backend.whenReady(new Runnable() {
                /** Transfers readiness from the backend thread to the script owner. / 저장 계층 스레드의 준비 알림을 스크립트 소유 스레드로 전달한다. */
                public void run() {
                    web.post(new Runnable() {
                        /** Schedules the transaction on its realm. / 트랜잭션을 그 렐름에서 예약한다. */
                        public void run() {
                            schedule();
                        }
                    });
                }
            });
        }

        /** Ensures requests are only added by a task in which this transaction is active. / 트랜잭션이 활성 상태인 작업에서만 요청을 추가하도록 확인한다. */
        void requireActive() {
            if (!active || committing || aborting || finished || disposed) {
                throw web.domError("TransactionInactiveError", "The transaction is not active");
            }
        }

        /** Enqueues a new request sourced from an object store, index or cursor. / 객체 저장소, 인덱스 또는 커서가 출처인 새 요청을 예약한다. */
        JsValue enqueue(JsValue source, Operation operation) {
            Request request = new Request("IDBRequest", this, source);
            enqueue(request, operation);
            return wrap(request);
        }

        /** Queues an operation on a new or reused request. / 새 요청 또는 재사용한 요청에 연산을 예약한다. */
        void enqueue(Request request, Operation operation) {
            requireActive();
            request.done = false;
            Job job = new Job(request, operation);
            jobs.addLast(job);
            unapplied.addLast(job);
        }

        /** Applies earlier requests to the private view before a schema change, deferring their events. / 스키마 변경 전에 앞선 요청을 전용 뷰에 적용하고 이벤트 전달은 미룬다. */
        void prepareBeforeSchema() {
            for (Job job = unapplied.pollFirst(); job != null; job = unapplied.pollFirst()) { // 스키마 연산 앞에 제출한 요청을 순서대로 처리한다.
                prepare(job);
            }
        }

        /** Queues a schema error that aborts the transaction after earlier request events. / 앞선 요청 이벤트 이후에 트랜잭션을 중단할 스키마 오류를 예약한다. */
        void failSchema(JsException failure) {
            Job job = new Job(null, null);
            job.failure = failure;
            job.prepared = true;
            jobs.addLast(job);
        }

        /** Runs one storage operation and captures its result for delivery. / 저장 연산 하나를 실행하고 전달할 결과를 기록한다. */
        private void prepare(Job job) {
            job.prepared = true;
            try {
                job.result = job.operation.apply();
            } catch (IdbFailure failure) {
                job.failure = error(failure);
            } catch (JsException failure) {
                job.failure = failure;
            }
        }

        /** Schedules the next storage operation or commit if no task is queued. / 대기 작업이 없으면 다음 저장 연산 또는 확정을 예약한다. */
        void schedule() {
            if (scheduled || finished || backend.state() == State.WAITING) {
                return;
            }
            scheduled = true;
            web.post(new Runnable() {
                /** Runs one transaction step as a distinct task with a microtask checkpoint. / 마이크로태스크 검사점을 갖는 별도 작업으로 트랜잭션 단계 하나를 실행한다. */
                public void run() {
                    scheduled = false;
                    step();
                }
            });
        }

        /** Dispatches the upgrade event, one request, or the commit and abort events. / 업그레이드 이벤트, 요청 하나 또는 확정과 중단 이벤트를 보낸다. */
        private void step() {
            if (backend.state() == State.ABORTED || aborting) {
                if (!aborting && backend.error() != null) {
                    error = error(backend.error()).getValue(realm);
                }
                finish(false);
                return;
            }
            if (open != null && !upgradeStarted) {
                upgradeStarted = true;
                activate(this);
                open.upgradeStarted(this);
                return;
            }
            Job job = jobs.pollFirst();
            if (job == null) {
                try {
                    backend.commit();
                } catch (IdbFailure failure) {
                    error = error(failure).getValue(realm);
                    finish(false);
                    return;
                }
                finish(true);
                return;
            }
            activate(this);
            if (!job.prepared) {
                unapplied.removeFirst();
                prepare(job);
            }
            if (job.request == null) {
                error = job.failure.getValue(realm);
                abortBackend();
            } else if (job.failure != null) {
                failRequest(job.request, job.failure);
            } else {
                RequestEvent event = new RequestEvent("success", false, false);
                job.request.succeed(job.result, event);
                if (event.threw) {
                    abortFromListener();
                }
            }
        }

        /** Aborts after a script exception escapes an IndexedDB listener. / IndexedDB 리스너에서 잡히지 않은 스크립트 예외가 발생하면 중단한다. */
        void abortFromListener() {
            if (!finished && !aborting) {
                error = web.domError("AbortError", "An IndexedDB event listener threw an exception").getValue(realm);
                abortBackend();
                schedule();
            }
        }

        /** Aborts on an uncanceled request error. / 취소되지 않은 요청 오류로 트랜잭션을 중단한다. */
        private void failRequest(Request request, JsException failure) {
            JsValue value = failure.getValue(realm);
            if (request.fail(value)) {
                error = value;
                abortBackend();
            }
        }

        /** Updates live names after a schema modification. / 스키마 변경 후 살아 있는 이름 목록을 갱신한다. */
        void schemaChanged() {
            List<String> stores = backend.storeNames();
            names.replace(stores);
            db.names.replace(stores);
        }

        /** Aborts the backend, even if it is still waiting for its turn. / 자기 차례를 기다리는 중에도 저장 계층을 중단한다. */
        void abortBackend() {
            aborting = true;
            try {
                backend.abort();
            } catch (IdbFailure alreadyFinished) {
                // 다른 스레드에서 저장 계층을 정리한 경우도 여기서 끝낸다.
            }
        }

        /** Emits terminal events, closes an aborted upgrade's connection and unblocks waiting opens. / 종료 이벤트를 보내고 실패한 업그레이드의 연결을 닫으며 대기 열기를 재개한다. */
        private void finish(boolean success) {
            finished = true;
            if (!success) {
                JsValue canceled = web.domError("AbortError", "The transaction was aborted").getValue(realm);
                for (Job job = jobs.pollFirst(); job != null; job = jobs.pollFirst()) { // 중단 시 남은 모든 요청을 AbortError로 끝낸다.
                    if (job.request != null) {
                        job.request.fail(canceled);
                    }
                }
                unapplied.clear();
            }
            if (open != null) {
                db.upgrade = null;
                if (!success) {
                    db.closePending = true;
                    db.names.replace(db.backend.storeNames());
                }
            }
            try {
                dispatchTrustedEvent(new Event(success ? "complete" : "abort", !success, false));
            } finally {
                synchronized (db.transactions) {
                    db.transactions.remove(this);
                }
                db.disconnectIfIdle();
                if (open != null) {
                    postUpgradeResult(success);
                }
            }
        }

        /** Delivers the open result in a separate task after the transaction's terminal event. / 트랜잭션 종료 이벤트 다음 별도 작업에서 열기 결과를 전달한다. */
        private void postUpgradeResult(final boolean success) {
            web.post(new Runnable() {
                /** Resolves or rejects the request with its upgrade completed. / 업그레이드가 끝난 요청을 완료하거나 거부한다. */
                public void run() {
                    if (success) {
                        open.completeOpen(db);
                    } else {
                        open.failOpen(web.domError("AbortError", "The version change transaction was aborted"));
                    }
                }
            });
        }

        /** Bubbles request errors and abort notifications to the connection. / 요청 오류와 중단 알림을 연결로 버블링한다. */
        protected EventTarget getEventParent(Event event) {
            return db;
        }
    }

    /** Creates a sorted live list of names. / 정렬된 살아 있는 이름 목록을 만든다. */
    Names names(Collection<String> names) {
        Names list = new Names(namesPrototype);
        list.replace(names);
        return list;
    }

    /** Live DOMStringList containing sorted schema names. / 정렬된 스키마 이름을 보관하는 살아 있는 DOMStringList. */
    static final class Names extends JsObject {
        /** Current lexicographically sorted names. / 사전식으로 정렬한 현재 이름. */
        List<String> values = Collections.emptyList();

        /** Creates the list with its realm prototype. / 렐름 프로토타입을 가진 목록을 만든다. */
        Names(JsObject prototype) {
            super(prototype);
        }

        /** Replaces the list contents and its indexed properties. / 목록의 내용과 인덱스 속성을 교체한다. */
        void replace(Collection<String> items) {
            int previous = values.size();
            values = new ArrayList<String>(items);
            Collections.sort(values);
            for (int i = 0; i < values.size(); i++) { // 현재 이름을 읽기 전용 인덱스 속성으로 설정한다.
                defineData(Integer.toString(i), Js.str(values.get(i)), false, true, true);
            }
            for (int i = values.size(); i < previous; i++) { // 새 목록에서 사라진 인덱스를 지운다.
                delete(Integer.toString(i));
            }
            defineData("length", Js.num(values.size()), false, false, true);
        }
    }
}
