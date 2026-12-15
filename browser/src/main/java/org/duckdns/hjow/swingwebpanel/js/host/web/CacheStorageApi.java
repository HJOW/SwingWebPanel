package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.IteratorHelper;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.host.web.FetchApi.RequestObject;
import org.duckdns.hjow.swingwebpanel.js.host.web.FetchApi.ResponseObject;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;
import org.duckdns.hjow.swingwebpanel.storage.CacheStorage;
import org.duckdns.hjow.swingwebpanel.storage.CacheStorage.Cache;
import org.duckdns.hjow.swingwebpanel.storage.CacheStorage.Entry;
import org.duckdns.hjow.swingwebpanel.storage.CacheStorage.Query;
import org.duckdns.hjow.swingwebpanel.storage.CacheStorage.Request;
import org.duckdns.hjow.swingwebpanel.storage.CacheStorage.Response;

/** Exposes the origin's CacheStorage and Cache promise APIs to a secure realm. / 보안 렐름에 오리진의 CacheStorage 및 Cache 프라미스 API를 노출한다. */
final class CacheStorageApi {
    /** Host events and task queue. / 호스트 이벤트와 작업 큐. */
    private final WebApis web;
    /** Realm whose promise and Fetch prototypes are used. / 프라미스 및 Fetch 프로토타입을 사용하는 렐름. */
    private final JsRealm realm;
    /** Built-in Fetch implementation for data snapshots and Cache.add operations. / 데이터 스냅샷과 Cache.add 연산을 위한 내장 Fetch 구현. */
    private final FetchApi fetch;
    /** Process-wide storage partitioned by origin. / 오리진별로 분리한 프로세스 공용 저장소. */
    private final CacheStorage storage;
    /** Security origin that owns all exposed cache handles. / 노출하는 모든 캐시 핸들을 소유한 보안 오리진. */
    private final Origin origin;
    /** Realm's CacheStorage singleton. / 렐름의 CacheStorage 싱글턴. */
    private JsObject caches;
    /** Realm's Cache interface prototype. / 렐름의 Cache 인터페이스 프로토타입. */
    private JsObject cachePrototype;

    /** Creates bindings for a validated, non-opaque storage origin. / 검증된 비불투명 저장 오리진에 바인딩을 만든다. */
    CacheStorageApi(WebApis web, FetchApi fetch, CacheStorage storage, Origin origin) {
        this.web = web;
        this.realm = web.realm();
        this.fetch = fetch;
        this.storage = storage;
        this.origin = origin;
    }

    /** Installs cache interfaces and the caches attribute. / 캐시 인터페이스 및 caches 속성을 설치한다. */
    void install() {
        JsObject global = realm.getGlobalObject();
        JsObject storagePrototype = Natives.defineClass(realm, global, "CacheStorage", 0, null, null).prototype;
        cachePrototype = Natives.defineClass(realm, global, "Cache", 0, null, null).prototype;
        caches = new JsObject(storagePrototype);
        global.defineData("caches", caches, false, true, true);
        Natives.method(realm, storagePrototype, "open", 1, this, "open");
        Natives.method(realm, storagePrototype, "has", 1, this, "has");
        Natives.method(realm, storagePrototype, "delete", 1, this, "deleteCache");
        Natives.method(realm, storagePrototype, "keys", 0, this, "cacheNames");
        Natives.method(realm, storagePrototype, "match", 1, this, "storageMatch");
        Natives.method(realm, cachePrototype, "match", 1, this, "match");
        Natives.method(realm, cachePrototype, "matchAll", 0, this, "matchAll");
        Natives.method(realm, cachePrototype, "keys", 0, this, "keys");
        Natives.method(realm, cachePrototype, "delete", 1, this, "delete");
        Natives.method(realm, cachePrototype, "put", 2, this, "put");
        Natives.method(realm, cachePrototype, "add", 1, this, "add");
        Natives.method(realm, cachePrototype, "addAll", 1, this, "addAll");
    }

    /** Checks the receiver of a CacheStorage method. / CacheStorage 메서드의 수신자를 확인한다. */
    private void requireStorage(JsValue self) {
        if (self != caches) {
            throw JsException.typeError("Illegal invocation");
        }
    }

    /** Reads the following optional dictionary of cache query parameters. / 이어지는 선택 캐시 조회 매개변수 딕셔너리를 읽는다. */
    private static Query query(JsValue options) {
        return new Query(Ops.toBoolean(option(options, "ignoreSearch")),
                Ops.toBoolean(option(options, "ignoreMethod")), Ops.toBoolean(option(options, "ignoreVary")));
    }

    /** Reads a CacheQueryOptions member with an empty dictionary default. / 빈 딕셔너리를 기본값으로 적용하며 CacheQueryOptions 멤버를 읽는다. */
    private static JsValue option(JsValue options, String name) {
        if (options.isNullOrUndefined()) {
            return Js.UNDEFINED;
        }
        if (!(options instanceof JsObject)) {
            throw JsException.typeError("Cache query options must be an object");
        }
        return ((JsObject) options).get(name);
    }

    /** Resolves the named cache, creating it if necessary. / 이름 있는 캐시로 해결하며 필요하면 만든다. */
    JsValue open(JsValue self, JsValue[] args) {
        try {
            requireStorage(self);
            Natives.requireArgs(args, 1, "open", "CacheStorage");
            final String name = Ops.toString(args[0]);
            return task(new Operation() {
                /** Wraps the selected cache for this realm. / 선택한 캐시를 이 렐름용 래퍼로 감싼다. */
                public JsValue run() {
                    return new CacheObject(cachePrototype, storage.open(origin, name));
                }
            });
        } catch (JsException failure) {
            return rejected(failure);
        }
    }

    /** Tests whether the storage namespace currently contains a name. / 저장 네임스페이스에 현재 이름이 있는지 확인한다. */
    JsValue has(JsValue self, JsValue[] args) {
        return nameOperation(self, args, false);
    }

    /** Removes a cache name from the storage namespace. / 저장 네임스페이스에서 캐시 이름을 제거한다. */
    JsValue deleteCache(JsValue self, JsValue[] args) {
        return nameOperation(self, args, true);
    }

    /** Schedules lookup or deletion of a named cache. / 이름 있는 캐시의 조회 또는 삭제를 예약한다. */
    private JsValue nameOperation(JsValue self, JsValue[] args, final boolean remove) {
        try {
            requireStorage(self);
            Natives.requireArgs(args, 1, remove ? "delete" : "has", "CacheStorage");
            final String name = Ops.toString(args[0]);
            return task(new Operation() {
                /** Returns whether a named entry existed. / 이름 있는 항목이 있었는지 반환한다. */
                public JsValue run() {
                    return Js.bool(remove ? storage.delete(origin, name) : storage.find(origin, name) != null);
                }
            });
        } catch (JsException failure) {
            return rejected(failure);
        }
    }

    /** Lists cache names in insertion order. / 캐시 이름을 삽입 순서대로 나열한다. */
    JsValue cacheNames(JsValue self, JsValue[] args) {
        try {
            requireStorage(self);
            return task(new Operation() {
                /** Copies cache names to a realm array. / 캐시 이름을 렐름 배열로 복사한다. */
                public JsValue run() {
                    List<JsValue> names = new ArrayList<JsValue>();
                    for (String name : storage.names(origin)) { // 해당 오리진에 속한 이름만 반환한다.
                        names.add(Js.str(name));
                    }
                    return realm.newArray(names);
                }
            });
        } catch (JsException failure) {
            return rejected(failure);
        }
    }

    /** Queries one named cache or all named caches in creation order. / 지정 캐시 하나 또는 이름 있는 모든 캐시를 생성 순서로 조회한다. */
    JsValue storageMatch(JsValue self, JsValue[] args) {
        try {
            requireStorage(self);
            Natives.requireArgs(args, 1, "match", "CacheStorage");
            final Request request = fetch.snapshotRequest(fetch.cacheRequest(args[0]));
            JsValue options = Js.arg(args, 1);
            JsValue name = option(options, "cacheName");
            final String cacheName = name.isUndefined() ? null : Ops.toString(name);
            final Query search = query(options);
            return task(new Operation() {
                /** Returns the first matching stored response, or undefined. / 처음 일치하는 저장 응답 또는 undefined를 반환한다. */
                public JsValue run() {
                    List<String> names = cacheName == null ? storage.names(origin) : Collections.singletonList(cacheName);
                    for (String item : names) { // 이름 순서대로 요청을 찾아 첫 응답에서 멈춘다.
                        Cache cache = storage.find(origin, item);
                        if (cache != null) {
                            List<Entry> matches = cache.query(request, search);
                            if (!matches.isEmpty()) {
                                return fetch.cachedResponse(matches.get(0).response);
                            }
                        }
                    }
                    return Js.UNDEFINED;
                }
            });
        } catch (JsException failure) {
            return rejected(failure);
        }
    }

    /** Queries a cache for the first matching response. / 캐시에서 처음 일치하는 응답을 조회한다. */
    JsValue match(JsValue self, JsValue[] args) {
        return queryOperation(self, args, Selection.FIRST);
    }

    /** Queries a cache for all matching responses. / 캐시에서 일치하는 모든 응답을 조회한다. */
    JsValue matchAll(JsValue self, JsValue[] args) {
        return queryOperation(self, args, Selection.ALL);
    }

    /** Queries a cache for all matching request keys. / 캐시에서 일치하는 모든 요청 키를 조회한다. */
    JsValue keys(JsValue self, JsValue[] args) {
        return queryOperation(self, args, Selection.KEYS);
    }

    /** Deletes a request and reports whether matching records were removed. / 요청을 삭제하고 일치한 레코드가 지워졌는지 반환한다. */
    JsValue delete(JsValue self, JsValue[] args) {
        return queryOperation(self, args, Selection.DELETE);
    }

    /** Supported results of a Cache query. / Cache 조회가 지원하는 결과. */
    private enum Selection {
        /** First matching response. / 처음 일치하는 응답. */
        FIRST,
        /** All matching responses. / 일치하는 모든 응답. */
        ALL,
        /** All matching requests. / 일치하는 모든 요청. */
        KEYS,
        /** Deletion flag for matching entries. / 일치한 항목의 삭제 결과. */
        DELETE
    }

    /** Converts the Web IDL query and schedules it on the storage task queue. / Web IDL 조회를 변환하고 저장 작업 큐에 예약한다. */
    private JsValue queryOperation(JsValue self, JsValue[] args, final Selection result) {
        try {
            final Cache cache = Natives.self(self, CacheObject.class).cache;
            JsValue input = Js.arg(args, 0);
            boolean required = result == Selection.FIRST || result == Selection.DELETE;
            if (required) {
                Natives.requireArgs(args, 1, result == Selection.FIRST ? "match" : "delete", "Cache");
            }
            final Request request = !required && input.isUndefined() ? null : fetch.snapshotRequest(fetch.cacheRequest(input));
            final Query search = query(Js.arg(args, 1));
            return task(new Operation() {
                /** Selects detached request or response snapshots from the cache. / 캐시에서 분리된 요청 또는 응답 스냅샷을 선택한다. */
                public JsValue run() {
                    if (result == Selection.DELETE) {
                        return Js.bool(cache.delete(request, search));
                    }
                    List<Entry> entries = cache.query(request, search);
                    if (result == Selection.FIRST) {
                        return entries.isEmpty() ? Js.UNDEFINED : fetch.cachedResponse(entries.get(0).response);
                    }
                    List<JsValue> values = new ArrayList<JsValue>(entries.size());
                    for (Entry entry : entries) { // 포함한 모든 항목을 렐름 값으로 재구성한다.
                        values.add(result == Selection.KEYS ? fetch.cachedRequest(entry.request) : fetch.cachedResponse(entry.response));
                    }
                    return realm.newArray(values);
                }
            });
        } catch (JsException failure) {
            return rejected(failure);
        }
    }

    /** Consumes the supplied response and stores a detached snapshot. / 전달받은 응답을 소비하고 분리 스냅샷을 저장한다. */
    JsValue put(JsValue self, JsValue[] args) {
        try {
            final Cache cache = Natives.self(self, CacheObject.class).cache;
            Natives.requireArgs(args, 2, "put", "Cache");
            RequestObject request = storable(args[0]);
            ResponseObject response = Natives.self(args[1], ResponseObject.class);
            final Promises.Deferred promise = Promises.create(realm);
            capture(fetch.snapshotRequest(request), response, rejection(promise), new Captured() {
                /** Commits one response snapshot to its cache. / 응답 스냅샷 하나를 캐시에 확정한다. */
                public void accept(Entry entry) {
                    commit(cache, Collections.singletonList(entry), false, promise);
                }
            });
            return promise.promise;
        } catch (JsException failure) {
            return rejected(failure);
        }
    }

    /** Fetches one successful response and stores it. / 성공 응답 하나를 Fetch하고 저장한다. */
    JsValue add(JsValue self, JsValue[] args) {
        try {
            Cache cache = Natives.self(self, CacheObject.class).cache;
            Natives.requireArgs(args, 1, "add", "Cache");
            return fetchAll(cache, Collections.singletonList(storable(args[0])));
        } catch (JsException failure) {
            return rejected(failure);
        }
    }

    /** Fetches a sequence of successful responses and stores them as one batch. / 성공 응답 시퀀스를 Fetch하고 하나의 묶음으로 저장한다. */
    JsValue addAll(JsValue self, JsValue[] args) {
        try {
            Cache cache = Natives.self(self, CacheObject.class).cache;
            Natives.requireArgs(args, 1, "addAll", "Cache");
            List<JsValue> inputs = IteratorHelper.toList(realm, args[0]);
            if (inputs.size() > 256) {
                throw web.domError("QuotaExceededError", "Too many requests in Cache.addAll");
            }
            List<RequestObject> requests = new ArrayList<RequestObject>(inputs.size());
            for (JsValue value : inputs) { // Fetch를 시작하기 전에 모든 요청 입력을 검사한다.
                requests.add(storable(value));
            }
            return fetchAll(cache, requests);
        } catch (JsException failure) {
            return rejected(failure);
        }
    }

    /** Runs the Fetch calls, retaining results in input order for an atomic cache batch. / Fetch 호출을 실행하고 원자적 캐시 묶음 기록을 위해 결과를 입력 순서로 보관한다. */
    private JsValue fetchAll(final Cache cache, List<RequestObject> requests) {
        final Promises.Deferred promise = Promises.create(realm);
        if (requests.isEmpty()) {
            promise.resolve(Js.UNDEFINED);
            return promise.promise;
        }
        final Batch batch = new Batch(cache, promise, requests.size());
        for (int i = 0; i < requests.size(); i++) { // 네트워크 완료 순서와 입력 순서를 분리해 관리한다.
            final int index = i;
            RequestObject input = requests.get(i);
            final Request snapshot = fetch.snapshotRequest(input);
            PromiseInterop.await(realm, fetch.fetch(Js.UNDEFINED, new JsValue[] {input}), realm.newFunction("", 1, new NativeFunction.Call() {
                /** Reads the successful response snapshot for this batch slot. / 배치 슬롯에 해당하는 성공 응답 스냅샷을 읽는다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    if (batch.failed) {
                        return Js.UNDEFINED;
                    }
                    try {
                        ResponseObject response = Natives.self(Js.arg(args, 0), ResponseObject.class);
                        if (response.status < 200 || response.status > 299) {
                            throw JsException.typeError("Cache.addAll requires successful HTTP responses");
                        }
                        capture(snapshot, response, batch.rejection, new Captured() {
                            /** Records the result in the batch's original request order. / 배치의 원래 요청 순서에 결과를 기록한다. */
                            public void accept(Entry entry) {
                                batch.record(index, entry);
                            }
                        });
                    } catch (JsException failure) {
                        batch.fail(failure.getValue(r));
                    }
                    return Js.UNDEFINED;
                }
            }), batch.rejection);
        }
        return promise.promise;
    }

    /** Converts a put input and enforces the GET and HTTP(S) storage constraints. / 기록 입력을 변환하고 GET 및 HTTP(S) 저장 제약을 확인한다. */
    private RequestObject storable(JsValue value) {
        RequestObject request = fetch.cacheRequest(value);
        String scheme = UrlUtil.getScheme(request.url);
        if (!"GET".equals(request.method) || !"http".equals(scheme) && !"https".equals(scheme)) {
            throw JsException.typeError("Cache storage requires an HTTP or HTTPS GET request");
        }
        return request;
    }

    /** Snapshots response metadata before consuming the original response's body. / 원래 응답 본문을 소비하기 전에 응답 메타데이터를 기록한다. */
    private void capture(final Request request, ResponseObject response, JsValue rejected, final Captured write) {
        String vary = response.headers.get("vary");
        if (response.status == 206 || wildcard(vary) || response.unusable()) {
            throw JsException.typeError("A partial, unusable or wildcard Vary response cannot be cached");
        }
        final Response metadata = new Response(response.type, response.url, response.status, response.statusText, response.redirected,
                response.headers.guard, response.headers.list, null, response.opaqueSource);
        if (!response.hasRepeatableBody() && response.stream == null) {
            write.accept(new Entry(request, metadata));
            return;
        }
        PromiseInterop.await(realm, fetch.readCacheBody(response), realm.newFunction("", 1, new NativeFunction.Call() {
            /** Saves the captured Fetch metadata and fully consumed bytes. / 기록한 Fetch 메타데이터와 전부 읽은 바이트를 저장한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                byte[] bytes = TypedArrays.copyBytes(Js.arg(args, 0));
                Response snapshot = new Response(metadata.type, metadata.url, metadata.status, metadata.statusText, metadata.redirected,
                        metadata.guard, metadata.headers(), bytes);
                write.accept(new Entry(request, snapshot));
                return Js.UNDEFINED;
            }
        }), rejected);
    }

    /** Builds the rejection callback for an independent Cache.put operation. / 독립 Cache.put 연산의 거부 콜백을 만든다. */
    private JsValue rejection(final Promises.Deferred promise) {
        return realm.newFunction("", 1, new NativeFunction.Call() {
            /** Rejects a write when response consumption failed. / 응답 읽기가 실패하면 기록을 거부한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                promise.reject(Js.arg(args, 0));
                return Js.UNDEFINED;
            }
        });
    }

    /** Checks for a wildcard value in a Vary field. / Vary 헤더의 와일드카드 값을 검사한다. */
    private static boolean wildcard(String vary) {
        if (vary != null) {
            for (String name : vary.split(",")) { // 공백을 제거한 각 헤더 이름에서 와일드카드를 검사한다.
                if ("*".equals(name.trim())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Places the actual cache mutation on the owning realm's asynchronous task queue. / 실제 캐시 변경을 소유 렐름의 비동기 작업 큐에 배치한다. */
    private void commit(final Cache cache, final List<Entry> entries, final boolean batch, Promises.Deferred promise) {
        post(promise, new Operation() {
            /** Applies the entries atomically and resolves after publication. / 항목을 원자적으로 적용하고 게시 후 완료한다. */
            public JsValue run() {
                cache.put(entries, batch);
                return Js.UNDEFINED;
            }
        });
    }

    /** Creates a promise associated with a storage task that runs in this realm. / 이 렐름에서 실행할 저장 작업에 연결된 프라미스를 만든다. */
    private JsValue task(Operation operation) {
        Promises.Deferred promise = Promises.create(realm);
        post(promise, operation);
        return promise.promise;
    }

    /** Posts a storage action and translates backing failures to script exceptions. / 저장 작업을 예약하고 저장 계층 오류를 스크립트 예외로 바꾼다. */
    private void post(final Promises.Deferred promise, final Operation operation) {
        web.post(new Runnable() {
            /** Resolves or rejects a single cache promise on the owner thread. / 소유 스레드에서 캐시 프라미스 하나를 완료하거나 거부한다. */
            public void run() {
                try {
                    promise.resolve(operation.run());
                } catch (CacheStorage.CacheQuotaException failure) {
                    promise.reject(web.domError("QuotaExceededError", failure.getMessage()).getValue(realm));
                } catch (IllegalArgumentException failure) {
                    promise.reject(web.domError("InvalidStateError", failure.getMessage()).getValue(realm));
                } catch (IllegalStateException failure) {
                    promise.reject(web.domError("InvalidStateError", failure.getMessage()).getValue(realm));
                } catch (JsException failure) {
                    promise.reject(failure.getValue(realm));
                }
            }
        });
    }

    /** Converts an argument or receiver exception to a rejected promise. / 인수 또는 수신자 예외를 거부된 프라미스로 바꾼다. */
    private JsValue rejected(JsException error) {
        return Promises.rejected(realm, error.getValue(realm));
    }

    /** Operation completed by an asynchronous cache task. / 비동기 캐시 작업에서 마치는 연산. */
    private interface Operation {
        /** Executes the storage operation. / 저장 연산을 실행한다. */
        JsValue run();
    }

    /** Continuation receiving a completed cache entry. / 완성한 캐시 항목을 받는 이어짐. */
    private interface Captured {
        /** Handles the immutable request-response pair. / 불변 요청·응답 쌍을 처리한다. */
        void accept(Entry entry);
    }

    /** Cache handle exposed to script, branded by the Java wrapper. / Java 래퍼의 브랜드로 스크립트에 노출한 캐시 핸들. */
    private static final class CacheObject extends JsObject {
        /** Realm-independent handle. / 렐름 독립 핸들. */
        final Cache cache;

        /** Wraps a cache with the current realm's prototype. / 현재 렐름의 프로토타입으로 캐시를 감싼다. */
        CacheObject(JsObject prototype, Cache cache) {
            super(prototype);
            this.cache = cache;
        }
    }

    /** Tracks one atomic batch while network and body reads settle. / 네트워크 및 본문 읽기 완료를 기다리는 원자적 배치를 추적한다. */
    private final class Batch {
        /** Cache receiving the whole batch. / 전체 배치를 받는 캐시. */
        final Cache cache;
        /** Promise resolved only after publishing all entries. / 모든 항목을 게시한 뒤 완료하는 프라미스. */
        final Promises.Deferred promise;
        /** Snapshots at their original input positions. / 원래 입력 위치에 저장하는 스냅샷. */
        final Entry[] entries;
        /** Outstanding successful results needed for commit. / 확정에 필요한 성공 결과의 남은 수. */
        int waiting;
        /** Whether any member failed. / 어떤 항목이 실패했는지 여부. */
        boolean failed;
        /** Bytes retained before batch publication. / 배치 게시 전에 보관한 바이트 수. */
        long size;
        /** Callback used for a failed fetch. / Fetch 실패에 사용하는 콜백. */
        final JsValue rejection;

        /** Allocates a finite list of batch slots. / 개수가 제한된 배치 슬롯을 할당한다. */
        Batch(Cache cache, Promises.Deferred promise, int count) {
            this.cache = cache;
            this.promise = promise;
            entries = new Entry[count];
            waiting = count;
            rejection = realm.newFunction("", 1, new NativeFunction.Call() {
                /** Marks the whole batch as failed. / 배치 전체를 실패로 표시한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    fail(Js.arg(args, 0));
                    return Js.UNDEFINED;
                }
            });
        }

        /** Collects one result and commits only when all are available. / 결과 하나를 모으고 모든 결과가 확보된 뒤에만 확정한다. */
        void record(int index, Entry entry) {
            if (failed) {
                return;
            }
            size += entry.size();
            if (size > CacheStorage.MAX_BYTES) {
                fail(web.domError("QuotaExceededError", "The Cache.addAll batch is larger than the storage quota").getValue(realm));
                return;
            }
            entries[index] = entry;
            if (--waiting == 0) {
                commit(cache, java.util.Arrays.asList(entries), true, promise);
            }
        }

        /** Rejects the batch without publishing a subset of successful responses. / 성공한 일부 응답을 게시하지 않고 배치를 거부한다. */
        void fail(JsValue reason) {
            failed = true;
            java.util.Arrays.fill(entries, null);
            promise.reject(reason);
        }
    }
}
