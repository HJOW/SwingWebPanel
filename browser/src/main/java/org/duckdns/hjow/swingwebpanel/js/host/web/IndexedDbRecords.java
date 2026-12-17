package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredCloneException;
import org.duckdns.hjow.swingwebpanel.js.host.web.IndexedDbApi.Names;
import org.duckdns.hjow.swingwebpanel.js.host.web.IndexedDbApi.Operation;
import org.duckdns.hjow.swingwebpanel.js.host.web.IndexedDbApi.Request;
import org.duckdns.hjow.swingwebpanel.js.host.web.IndexedDbApi.Tx;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Direction;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.IndexDefinition;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Mode;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Record;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbFailure;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbKey;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbKeyPath;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbKeyRange;

/** Implements script operations on IndexedDB object stores, indexes and cursors. / IndexedDB 객체 저장소, 인덱스 및 커서의 스크립트 연산을 구현한다. */
final class IndexedDbRecords {
    /** Request operations with matching arguments on an index or an object store. / 인덱스와 객체 저장소에서 같은 인수를 받는 요청 연산. */
    private static final String[] READS = {"get", "getKey", "getAll", "getAllKeys", "getAllRecords", "count", "openCursor", "openKeyCursor"};
    /** Web IDL required argument counts for the listed read operations. / 나열한 읽기 연산의 Web IDL 필수 인수 개수. */
    private static final int[] READ_LENGTHS = {1, 1, 0, 0, 0, 0, 0, 0};
    /** Realm and request services. / 렐름 및 요청 서비스. */
    private final IndexedDbApi api;
    /** Realm for returned objects and values. / 반환 객체와 값의 렐름. */
    private final JsRealm realm;
    /** Converter for keys and key ranges. / 키와 키 범위 변환기. */
    private final IndexedDbKeys keys;
    /** IDBObjectStore prototype. / IDBObjectStore 프로토타입. */
    private JsObject storePrototype;
    /** IDBIndex prototype. / IDBIndex 프로토타입. */
    private JsObject indexPrototype;
    /** IDBCursor prototype. / IDBCursor 프로토타입. */
    private JsObject cursorPrototype;
    /** IDBCursorWithValue prototype. / IDBCursorWithValue 프로토타입. */
    private JsObject valueCursorPrototype;

    /** Connects record bindings to the IndexedDB API of this realm. / 레코드 바인딩을 이 렐름의 IndexedDB API에 연결한다. */
    IndexedDbRecords(IndexedDbApi api) {
        this.api = api;
        realm = api.realm;
        keys = api.keys;
    }

    /** Defines the Web IDL operations and interface prototypes. / Web IDL 연산과 인터페이스 프로토타입을 정의한다. */
    void install() {
        JsObject global = realm.getGlobalObject();
        storePrototype = Natives.defineClass(realm, global, "IDBObjectStore", 0, null, null).prototype;
        indexPrototype = Natives.defineClass(realm, global, "IDBIndex", 0, null, null).prototype;
        cursorPrototype = Natives.defineClass(realm, global, "IDBCursor", 0, null, null).prototype;
        valueCursorPrototype = Natives.defineClass(realm, global, "IDBCursorWithValue", 0, cursorPrototype, null).prototype;
        for (int i = 0; i < READS.length; i++) { // 읽기 요청을 스토어와 인덱스에 공통으로 연결한다.
            Natives.method(realm, storePrototype, READS[i], READ_LENGTHS[i], this, READS[i]);
            Natives.method(realm, indexPrototype, READS[i], READ_LENGTHS[i], this, READS[i]);
        }
        Natives.accessor(realm, storePrototype, "name", this, "name", "setStoreName");
        Natives.getter(realm, storePrototype, "keyPath", this, "keyPath");
        Natives.getter(realm, storePrototype, "indexNames", this, "indexNames");
        Natives.getter(realm, storePrototype, "transaction", this, "transaction");
        Natives.getter(realm, storePrototype, "autoIncrement", this, "autoIncrement");
        Natives.method(realm, storePrototype, "add", 1, this, "add");
        Natives.method(realm, storePrototype, "put", 1, this, "put");
        Natives.method(realm, storePrototype, "delete", 1, this, "delete");
        Natives.method(realm, storePrototype, "clear", 0, this, "clear");
        Natives.method(realm, storePrototype, "createIndex", 2, this, "createIndex");
        Natives.method(realm, storePrototype, "deleteIndex", 1, this, "deleteIndex");
        Natives.method(realm, storePrototype, "index", 1, this, "index");
        Natives.accessor(realm, indexPrototype, "name", this, "name", "setIndexName");
        Natives.getter(realm, indexPrototype, "keyPath", this, "keyPath");
        Natives.getter(realm, indexPrototype, "objectStore", this, "objectStore");
        Natives.getter(realm, indexPrototype, "unique", this, "unique");
        Natives.getter(realm, indexPrototype, "multiEntry", this, "multiEntry");
        Natives.getter(realm, cursorPrototype, "source", this, "cursorSource");
        Natives.getter(realm, cursorPrototype, "direction", this, "cursorDirection");
        Natives.getter(realm, cursorPrototype, "key", this, "cursorKey");
        Natives.getter(realm, cursorPrototype, "primaryKey", this, "cursorPrimaryKey");
        Natives.getter(realm, cursorPrototype, "request", this, "cursorRequest");
        Natives.getter(realm, valueCursorPrototype, "value", this, "cursorValue");
        Natives.method(realm, cursorPrototype, "advance", 1, this, "advance");
        Natives.method(realm, cursorPrototype, "continue", 0, this, "continueCursor");
        Natives.method(realm, cursorPrototype, "continuePrimaryKey", 2, this, "continuePrimaryKey");
        Natives.method(realm, cursorPrototype, "update", 1, this, "updateCursor");
        Natives.method(realm, cursorPrototype, "delete", 0, this, "deleteCursor");
    }

    /** Returns the stable store handle in a transaction. / 트랜잭션에서 같은 스토어 핸들을 반환한다. */
    Store store(Tx tx, String name) {
        Store store = tx.stores.get(name);
        if (store == null) {
            try {
                store = new Store(tx, name);
                tx.stores.put(name, store);
            } catch (IdbFailure failure) {
                throw api.error(failure);
            }
        }
        return store;
    }

    /** Invalidates handles belonging to a deleted store. / 삭제한 스토어의 핸들을 무효화한다. */
    void removeStore(Tx tx, String name) {
        Store store = tx.stores.remove(name);
        if (store != null) {
            store.deleted = true;
        }
    }

    /** Returns the store or index name. / 스토어 또는 인덱스 이름을 반환한다. */
    JsValue name(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, Source.class).name);
    }

    /** Renames a store and keeps already-returned handles bound to its schema identity. / 스토어 이름을 바꾸며 이미 반환한 핸들을 해당 스키마 식별성에 연결해 둔다. */
    JsValue setStoreName(JsValue self, JsValue[] args) {
        Store store = Natives.self(self, Store.class);
        String name = Ops.toString(Js.arg(args, 0));
        store.requireUpgrade();
        try {
            store.tx.prepareBeforeSchema();
            store.tx.backend.renameStore(store.name, name);
            store.tx.stores.remove(store.name);
            store.name = name;
            store.tx.stores.put(name, store);
            store.tx.schemaChanged();
        } catch (IdbFailure failure) {
            throw api.error(failure);
        }
        return Js.UNDEFINED;
    }

    /** Renames an index while keeping its cursor positions and object identity. / 커서의 위치와 객체 식별성을 유지하며 인덱스 이름을 바꾼다. */
    JsValue setIndexName(JsValue self, JsValue[] args) {
        Index index = Natives.self(self, Index.class);
        String name = Ops.toString(Js.arg(args, 0));
        Store store = index.store;
        store.requireUpgrade();
        index.check();
        try {
            store.tx.prepareBeforeSchema();
            store.tx.backend.renameIndex(store.name, index.name, name);
            store.indexes.remove(index.name);
            index.name = name;
            store.indexes.put(name, index);
            store.indexNames.replace(store.indexes.keySet());
        } catch (IdbFailure failure) {
            throw api.error(failure);
        }
        return Js.UNDEFINED;
    }

    /** Returns the key path declared by the source. / 소스에 선언한 키 경로를 반환한다. */
    JsValue keyPath(JsValue self, JsValue[] args) {
        return keys.pathValue(Natives.self(self, Source.class).path);
    }

    /** Returns the list of the store's indexes. / 스토어의 인덱스 목록을 반환한다. */
    JsValue indexNames(JsValue self, JsValue[] args) {
        return Natives.self(self, Store.class).indexNames;
    }

    /** Returns the transaction that owns an object store handle. / 객체 저장소 핸들을 소유한 트랜잭션을 반환한다. */
    JsValue transaction(JsValue self, JsValue[] args) {
        return api.wrap(Natives.self(self, Store.class).tx);
    }

    /** Returns whether the store generates new keys. / 스토어가 새 키를 생성하는지 반환한다. */
    JsValue autoIncrement(JsValue self, JsValue[] args) {
        return Js.bool(Natives.self(self, Store.class).auto);
    }

    /** Returns the index's owning object store. / 인덱스를 소유한 객체 저장소를 반환한다. */
    JsValue objectStore(JsValue self, JsValue[] args) {
        return Natives.self(self, Index.class).store;
    }

    /** Reports whether an index enforces uniqueness. / 인덱스가 고유 키 제약을 적용하는지 알린다. */
    JsValue unique(JsValue self, JsValue[] args) {
        return Js.bool(Natives.self(self, Index.class).definition.unique);
    }

    /** Reports whether an index can extract more than one key from an array. / 인덱스가 배열에서 여러 키를 추출할 수 있는지 알린다. */
    JsValue multiEntry(JsValue self, JsValue[] args) {
        return Js.bool(Natives.self(self, Index.class).definition.multiEntry);
    }

    /** Looks up an index on the object store. / 객체 저장소의 인덱스를 찾는다. */
    JsValue index(JsValue self, JsValue[] args) {
        Store store = Natives.self(self, Store.class);
        Natives.requireArgs(args, 1, "index", "IDBObjectStore");
        String name = Ops.toString(args[0]);
        store.check();
        if (store.tx.finished || store.tx.committing) {
            throw api.web.domError("InvalidStateError", "The transaction has finished");
        }
        Index index = store.indexes.get(name);
        if (index == null) {
            throw api.web.domError("NotFoundError", "The named index does not exist");
        }
        return index;
    }

    /** Creates an index and derives its entries from existing cloned values. / 인덱스를 만들고 기존 복제 값에서 항목을 추출한다. */
    JsValue createIndex(JsValue self, JsValue[] args) {
        Store store = Natives.self(self, Store.class);
        Natives.requireArgs(args, 2, "createIndex", "IDBObjectStore");
        String name = Ops.toString(args[0]);
        IdbKeyPath path = keys.keyPath(args[1].isNullOrUndefined() ? Js.str(Ops.toString(args[1])) : args[1]);
        JsValue options = Js.arg(args, 2);
        boolean unique = Ops.toBoolean(IndexedDbApi.option(options, "unique"));
        boolean multi = Ops.toBoolean(IndexedDbApi.option(options, "multiEntry"));
        store.requireUpgrade();
        if (store.indexes.containsKey(name)) {
            throw api.web.domError("ConstraintError", "An index already uses that name");
        }
        try {
            IndexDefinition definition = new IndexDefinition(name, path, unique, multi);
            store.tx.prepareBeforeSchema();
            Map<IdbKey, List<IdbKey>> initial = new HashMap<IdbKey, List<IdbKey>>();
            for (Map.Entry<IdbKey, ClonedValue> current : store.tx.backend.records(store.name).entrySet()) { // 확정된 트랜잭션 뷰에서 기존 레코드 키를 계산한다.
                List<IdbKey> indexKeys = indexKeys(restore(current.getValue()), definition);
                if (!indexKeys.isEmpty()) {
                    initial.put(current.getKey(), indexKeys);
                }
            }
            try {
                store.tx.backend.createIndex(store.name, definition, initial);
            } catch (IdbFailure existingKey) {
                if (!"ConstraintError".equals(existingKey.getName())) {
                    throw existingKey;
                }
                // 기존 데이터의 중복으로 생긴 오류는 이전 요청 이벤트 뒤에 업그레이드를 중단한다.
                store.tx.backend.createIndex(store.name, definition, Collections.<IdbKey, List<IdbKey>>emptyMap());
                store.tx.failSchema(api.error(existingKey));
            }
            Index index = new Index(store, definition);
            store.indexes.put(name, index);
            store.indexNames.replace(store.indexes.keySet());
            return index;
        } catch (IdbFailure failure) {
            throw api.error(failure);
        }
    }

    /** Removes an index and invalidates its handle. / 인덱스를 제거하고 해당 핸들을 무효화한다. */
    JsValue deleteIndex(JsValue self, JsValue[] args) {
        Store store = Natives.self(self, Store.class);
        Natives.requireArgs(args, 1, "deleteIndex", "IDBObjectStore");
        String name = Ops.toString(args[0]);
        store.requireUpgrade();
        try {
            store.tx.prepareBeforeSchema();
            store.tx.backend.deleteIndex(store.name, name);
            store.indexes.remove(name).deleted = true;
            store.indexNames.replace(store.indexes.keySet());
        } catch (IdbFailure failure) {
            throw api.error(failure);
        }
        return Js.UNDEFINED;
    }

    /** Adds a cloned record, with a constraint error if the key is present. / 복제 레코드를 추가하고 키가 이미 있으면 제약 오류를 발생시킨다. */
    JsValue add(JsValue self, JsValue[] args) {
        return save(Natives.self(self, Store.class), args, false);
    }

    /** Writes a cloned record, overwriting an existing record with the same key. / 복제 레코드를 쓰고 동일한 키의 기존 레코드를 덮어쓴다. */
    JsValue put(JsValue self, JsValue[] args) {
        return save(Natives.self(self, Store.class), args, true);
    }

    /** Clones a record synchronously and queues its write in transaction order. / 레코드를 동기로 복제하고 트랜잭션 순서에 쓰기를 예약한다. */
    private JsValue save(final Store store, JsValue[] args, final boolean overwrite) {
        Natives.requireArgs(args, 1, overwrite ? "put" : "add", "IDBObjectStore");
        store.requireWritable();
        JsValue supplied = Js.arg(args, 1);
        if (store.path != null && !supplied.isUndefined()) {
            throw api.web.domError("DataError", "An inline-key object store does not accept an explicit key");
        }
        IdbKey explicit = supplied.isUndefined() ? null : keys.requireKey(supplied);
        if (store.path == null && explicit == null && !store.auto) {
            throw api.web.domError("DataError", "The object store requires a key");
        }
        final ClonedValue snapshot = snapshot(args[0]);
        final JsValue copied = restore(snapshot);
        IdbKey primary = explicit;
        if (store.path != null) {
            JsValue derived = keys.evaluatePath(copied, store.path);
            if (derived != null) {
                primary = keys.requireKey(derived);
            } else if (!store.auto || !keys.canInject(copied, store.path)) {
                throw api.web.domError("DataError", "The value does not supply the required inline key");
            }
        }
        final IdbKey original = primary;
        return store.tx.enqueue(store, new Operation() {
            /** Inserts the generated key if needed, derives index keys, and commits the record to the transaction view. / 필요한 생성 키를 넣고 인덱스 키를 추출한 뒤 레코드를 트랜잭션 뷰에 기록한다. */
            public JsValue apply() {
                store.check();
                IdbKey key = original == null ? store.tx.backend.nextKey(store.name) : original;
                ClonedValue value = snapshot;
                if (original == null && store.path != null) {
                    keys.inject(copied, store.path, key);
                    value = snapshot(copied);
                }
                store.tx.backend.put(store.name, key, value, overwrite, indexEntries(store, copied));
                return keys.value(key);
            }
        });
    }

    /** Converts the cloned record's paths to index keys. / 복제 레코드의 경로를 인덱스 키로 변환한다. */
    private Map<String, List<IdbKey>> indexEntries(Store store, JsValue copied) {
        Map<String, List<IdbKey>> entries = new HashMap<String, List<IdbKey>>();
        for (Index index : store.indexes.values()) { // 유지되는 각 인덱스의 경로에서 키를 계산한다.
            entries.put(index.name, indexKeys(copied, index.definition));
        }
        return entries;
    }

    /** Extracts zero, one or multiple keys for an index. / 인덱스의 키를 없거나 한 개 또는 여러 개로 추출한다. */
    private List<IdbKey> indexKeys(JsValue record, IndexDefinition index) {
        JsValue extracted = keys.evaluatePath(record, index.keyPath);
        IdbKey key = extracted == null ? null : index.multiEntry ? IndexedDbKeys.convertMultiEntry(extracted) : IndexedDbKeys.convert(extracted);
        if (key == null) {
            return Collections.emptyList();
        }
        return index.multiEntry && key.kind() == IdbKey.Kind.ARRAY ? key.arrayValue() : Collections.singletonList(key);
    }

    /** Clones a value for storage without transferring anything. / 어떤 자료도 전송하지 않고 저장용 값을 복제한다. */
    private ClonedValue snapshot(JsValue value) {
        try {
            return StructuredClone.serializeForStorage(realm, value, StructuredClone.DEFAULT_MAX_BYTES);
        } catch (StructuredCloneException failure) {
            throw api.web.domError("DataCloneError", failure.getMessage());
        }
    }

    /** Restores a value as an independent graph in the requesting realm. / 요청 렐름에 값을 독립 그래프로 복원한다. */
    private JsValue restore(ClonedValue value) {
        try {
            return value == null ? Js.UNDEFINED : StructuredClone.deserialize(realm, value);
        } catch (StructuredCloneException failure) {
            throw api.web.domError("DataCloneError", failure.getMessage());
        }
    }

    /** Queues removal of a key or a range of keys. / 키 또는 키 범위 제거를 예약한다. */
    JsValue delete(JsValue self, JsValue[] args) {
        Store store = Natives.self(self, Store.class);
        Natives.requireArgs(args, 1, "delete", "IDBObjectStore");
        store.requireWritable();
        return remove(store, keys.query(args[0], false));
    }

    /** Queues removal of all records. / 모든 레코드 제거를 예약한다. */
    JsValue clear(JsValue self, JsValue[] args) {
        Store store = Natives.self(self, Store.class);
        store.requireWritable();
        return remove(store, IdbKeyRange.ALL);
    }

    /** Queues a range deletion in backend request order. / 저장 계층 요청 순서로 범위 삭제를 예약한다. */
    private JsValue remove(final Store store, final IdbKeyRange range) {
        return store.tx.enqueue(store, new Operation() {
            /** Removes selected records and their index entries. / 선택 레코드와 해당 인덱스 항목을 제거한다. */
            public JsValue apply() {
                store.check();
                store.tx.backend.delete(store.name, range);
                return Js.UNDEFINED;
            }
        });
    }

    /** Reads the first matching record value. / 범위에 맞는 첫 레코드 값을 읽는다. */
    JsValue get(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 1, "get", "IDBObjectStore or IDBIndex");
        return single(Natives.self(self, Source.class), args[0], false);
    }

    /** Reads the first matching primary key. / 범위에 맞는 첫 기본 키를 읽는다. */
    JsValue getKey(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 1, "getKey", "IDBObjectStore or IDBIndex");
        return single(Natives.self(self, Source.class), args[0], true);
    }

    /** Queues a first-match query with no result when the range has no record. / 범위에 맞는 레코드가 없으면 결과 없는 첫 일치 조회를 예약한다. */
    private JsValue single(final Source source, JsValue query, final boolean keyOnly) {
        source.requireActive();
        final IdbKeyRange range = keys.query(query, false);
        return source.owner().tx.enqueue(source, new Operation() {
            /** Returns the key or a detached value of the first matching record. / 범위에 맞는 첫 레코드의 키 또는 분리된 값을 반환한다. */
            public JsValue apply() {
                Record record = source.cursor(range, Direction.NEXT).next();
                return record == null ? Js.UNDEFINED : keyOnly ? keys.value(record.primaryKey) : restore(record.value);
            }
        });
    }

    /** Reads all selected record values. / 선택한 레코드 값을 모두 읽는다. */
    JsValue getAll(JsValue self, JsValue[] args) {
        return bulk(Natives.self(self, Source.class), args, Bulk.VALUES);
    }

    /** Reads all selected primary keys. / 선택한 기본 키를 모두 읽는다. */
    JsValue getAllKeys(JsValue self, JsValue[] args) {
        return bulk(Natives.self(self, Source.class), args, Bulk.KEYS);
    }

    /** Reads all selected records with their index key, primary key and value. / 인덱스 키, 기본 키, 값을 포함해 선택 레코드를 읽는다. */
    JsValue getAllRecords(JsValue self, JsValue[] args) {
        return bulk(Natives.self(self, Source.class), args, Bulk.RECORDS);
    }

    /** Chooses the shape of each bulk result. / 대량 조회의 개별 결과 모양을 정한다. */
    private enum Bulk {
        /** Cloned record values. / 복제 레코드 값. */
        VALUES,
        /** Primary keys. / 기본 키. */
        KEYS,
        /** Objects containing keys and a value. / 키와 값을 담은 객체. */
        RECORDS
    }

    /** Queues a bulk query over the requested range, direction and maximum count. / 요청한 범위, 방향, 최대 개수로 대량 조회를 예약한다. */
    private JsValue bulk(final Source source, JsValue[] args, final Bulk type) {
        source.requireActive();
        JsValue query = Js.arg(args, 0);
        JsValue count = Js.arg(args, 1);
        JsValue dir = Js.UNDEFINED;
        if (type == Bulk.RECORDS || query instanceof JsObject && !keys.isRange(query) && IndexedDbKeys.convert(query) == null) {
            count = IndexedDbApi.option(query, "count");
            dir = IndexedDbApi.option(query, "direction");
            query = IndexedDbApi.option(query, "query");
        }
        final IdbKeyRange range = keys.query(query, true);
        final Direction direction = direction(dir);
        final long limit = count.isUndefined() ? 0 : asCount(count);
        return source.owner().tx.enqueue(source, new Operation() {
            /** Copies found records into an array in traversal order. / 찾은 레코드를 탐색 순서로 배열에 복사한다. */
            public JsValue apply() {
                List<JsValue> result = new ArrayList<JsValue>();
                IdbDatabase.Cursor cursor = source.cursor(range, direction);
                for (Record record = cursor.next(); record != null; record = cursor.next()) { // 범위를 순회하되 지정한 최대 개수에 도달하면 멈춘다.
                    result.add(bulkRecord(record, type));
                    if (limit != 0 && result.size() >= limit) {
                        break;
                    }
                }
                return realm.newArray(result);
            }
        });
    }

    /** Maps one stored record to its requested bulk representation. / 보관 레코드 하나를 요청한 대량 조회 표현으로 변환한다. */
    private JsValue bulkRecord(Record record, Bulk type) {
        if (type == Bulk.VALUES) {
            return restore(record.value);
        }
        if (type == Bulk.KEYS) {
            return keys.value(record.primaryKey);
        }
        JsObject result = realm.newObject();
        result.createDataProperty("key", keys.value(record.key));
        result.createDataProperty("primaryKey", keys.value(record.primaryKey));
        result.createDataProperty("value", restore(record.value));
        return result;
    }

    /** Queues a count of records in the selected range. / 선택 범위의 레코드 수를 세는 요청을 예약한다. */
    JsValue count(JsValue self, JsValue[] args) {
        final Source source = Natives.self(self, Source.class);
        source.requireActive();
        final IdbKeyRange range = keys.query(Js.arg(args, 0), true);
        return source.owner().tx.enqueue(source, new Operation() {
            /** Counts the actual index entries or object store records. / 실제 인덱스 항목 또는 객체 저장소 레코드 수를 센다. */
            public JsValue apply() {
                source.check();
                Store store = source.owner();
                return Js.num(store.tx.backend.count(store.name, source.indexName(), range));
            }
        });
    }

    /** Queues creation of an IDBCursorWithValue. / IDBCursorWithValue 생성을 예약한다. */
    JsValue openCursor(JsValue self, JsValue[] args) {
        return startCursor(Natives.self(self, Source.class), args, false);
    }

    /** Queues creation of a key-only IDBCursor. / 키 전용 IDBCursor 생성을 예약한다. */
    JsValue openKeyCursor(JsValue self, JsValue[] args) {
        return startCursor(Natives.self(self, Source.class), args, true);
    }

    /** Creates a reusable request and initializes its cursor when the request runs. / 재사용 요청을 만든 뒤 실행 시 커서를 초기화한다. */
    private JsValue startCursor(final Source source, JsValue[] args, final boolean onlyKeys) {
        source.requireActive();
        final IdbKeyRange range = keys.query(Js.arg(args, 0), true);
        final Direction direction = direction(Js.arg(args, 1));
        Tx tx = source.owner().tx;
        final Request request = new Request("IDBRequest", tx, source);
        tx.enqueue(request, new Operation() {
            /** Retrieves the first matching record and exposes the cursor if present. / 첫 일치 레코드를 조회하고 존재하면 커서를 공개한다. */
            public JsValue apply() {
                Cursor cursor = new Cursor(source, request, direction, source.cursor(range, direction), onlyKeys);
                return cursor.move(cursor.backend.next());
            }
        });
        return api.wrap(request);
    }

    /** Returns the cursor's object store or index. / 커서의 객체 저장소 또는 인덱스를 반환한다. */
    JsValue cursorSource(JsValue self, JsValue[] args) {
        return Natives.self(self, Cursor.class).source;
    }

    /** Returns the traversal direction. / 순회 방향을 반환한다. */
    JsValue cursorDirection(JsValue self, JsValue[] args) {
        return Js.str(directionName(Natives.self(self, Cursor.class).direction));
    }

    /** Returns the current cursor key. / 현재 커서 키를 반환한다. */
    JsValue cursorKey(JsValue self, JsValue[] args) {
        return Natives.self(self, Cursor.class).key;
    }

    /** Returns the current cursor primary key. / 현재 커서 기본 키를 반환한다. */
    JsValue cursorPrimaryKey(JsValue self, JsValue[] args) {
        return Natives.self(self, Cursor.class).primaryKey;
    }

    /** Returns the request reused for cursor iteration. / 커서 순회에서 재사용하는 요청을 반환한다. */
    JsValue cursorRequest(JsValue self, JsValue[] args) {
        return api.wrap(Natives.self(self, Cursor.class).request);
    }

    /** Returns the current record value on a value cursor. / 값 커서의 현재 레코드 값을 반환한다. */
    JsValue cursorValue(JsValue self, JsValue[] args) {
        Cursor cursor = Natives.self(self, Cursor.class);
        if (cursor.onlyKeys) {
            throw JsException.typeError("Illegal invocation");
        }
        return cursor.value;
    }

    /** Queues a positive number of steps on the cursor's reusable request. / 커서의 재사용 요청에 양수 단계 이동을 예약한다. */
    JsValue advance(JsValue self, JsValue[] args) {
        Cursor cursor = Natives.self(self, Cursor.class);
        Natives.requireArgs(args, 1, "advance", "IDBCursor");
        long count = asCount(args[0]);
        if (count == 0) {
            throw JsException.typeError("The cursor advance count must be positive");
        }
        cursor.requirePosition();
        return iterate(cursor, count, null, null);
    }

    /** Queues one step or a move to a key strictly ahead of the cursor. / 한 단계 또는 커서 앞쪽 키로 이동을 예약한다. */
    JsValue continueCursor(JsValue self, JsValue[] args) {
        Cursor cursor = Natives.self(self, Cursor.class);
        cursor.requirePosition();
        JsValue query = Js.arg(args, 0);
        IdbKey key = query.isUndefined() ? null : keys.requireKey(query);
        if (key != null && !cursor.ahead(key, cursor.record.key)) {
            throw api.web.domError("DataError", "The cursor key must be ahead of its position");
        }
        return iterate(cursor, 1, key, null);
    }

    /** Queues a move to a strictly later index-key and primary-key pair. / 뒤쪽의 인덱스 키와 기본 키 쌍으로 이동을 예약한다. */
    JsValue continuePrimaryKey(JsValue self, JsValue[] args) {
        Cursor cursor = Natives.self(self, Cursor.class);
        Natives.requireArgs(args, 2, "continuePrimaryKey", "IDBCursor");
        cursor.requirePosition();
        if (!(cursor.source instanceof Index) || cursor.direction == Direction.NEXT_UNIQUE || cursor.direction == Direction.PREV_UNIQUE) {
            throw api.web.domError("InvalidAccessError", "The cursor must traverse a non-unique index direction");
        }
        IdbKey key = keys.requireKey(args[0]);
        IdbKey primary = keys.requireKey(args[1]);
        if (!cursor.ahead(key, cursor.record.key) && (!key.equals(cursor.record.key) || !cursor.ahead(primary, cursor.record.primaryKey))) {
            throw api.web.domError("DataError", "The cursor key pair must be ahead of its position");
        }
        return iterate(cursor, 1, key, primary);
    }

    /** Marks the cursor busy and queues traversal. / 커서를 사용 중으로 표시하고 순회를 예약한다. */
    private JsValue iterate(final Cursor cursor, final long count, final IdbKey key, final IdbKey primary) {
        cursor.request.tx.enqueue(cursor.request, new Operation() {
            /** Moves the backend once and synchronizes the exposed cursor properties. / 저장 계층 커서를 한 번 옮기고 공개 커서 속성을 동기화한다. */
            public JsValue apply() {
                cursor.source.check();
                Record record = key == null ? cursor.backend.advance(count)
                        : primary == null ? cursor.backend.continueTo(key) : cursor.backend.continuePrimaryKey(key, primary);
                return cursor.move(record);
            }
        });
        cursor.positioned = false;
        return Js.UNDEFINED;
    }

    /** Queues updating the current record without changing its primary key. / 기본 키를 바꾸지 않고 현재 레코드 갱신을 예약한다. */
    JsValue updateCursor(JsValue self, JsValue[] args) {
        final Cursor cursor = Natives.self(self, Cursor.class);
        Natives.requireArgs(args, 1, "update", "IDBCursor");
        final Store store = cursor.writableStore();
        final IdbKey primary = cursor.record.primaryKey;
        final ClonedValue value = snapshot(args[0]);
        final JsValue copied = restore(value);
        if (store.path != null) {
            JsValue derived = keys.evaluatePath(copied, store.path);
            if (derived == null || !primary.equals(IndexedDbKeys.convert(derived))) {
                throw api.web.domError("DataError", "Updating via a cursor cannot change the primary key");
            }
        }
        return store.tx.enqueue(cursor, new Operation() {
            /** Replaces the captured primary record and its index entries. / 기록해 둔 기본 레코드와 해당 인덱스 항목을 교체한다. */
            public JsValue apply() {
                cursor.source.check();
                store.tx.backend.put(store.name, primary, value, true, indexEntries(store, copied));
                return keys.value(primary);
            }
        });
    }

    /** Queues deletion of the current record without moving the cursor. / 커서를 옮기지 않고 현재 레코드 삭제를 예약한다. */
    JsValue deleteCursor(JsValue self, JsValue[] args) {
        final Cursor cursor = Natives.self(self, Cursor.class);
        final Store store = cursor.writableStore();
        IdbKey key = cursor.record.primaryKey;
        final IdbKeyRange range = new IdbKeyRange(key, key, false, false);
        return store.tx.enqueue(cursor, new Operation() {
            /** Removes the captured record and its index entries. / 기록해 둔 레코드와 해당 인덱스 항목을 제거한다. */
            public JsValue apply() {
                cursor.source.check();
                store.tx.backend.delete(store.name, range);
                return Js.UNDEFINED;
            }
        });
    }

    /** Converts an enforced-range unsigned long. / 범위를 강제하는 부호 없는 long을 변환한다. */
    private static long asCount(JsValue value) {
        double n = Ops.toNumber(value);
        double integer = n < 0 ? Math.ceil(n) : Math.floor(n);
        if (!(integer >= 0 && integer <= 4294967295d)) {
            throw JsException.typeError("The count is outside the unsigned long range");
        }
        return (long) integer;
    }

    /** Converts the IDBCursorDirection enum. / IDBCursorDirection 열거형을 변환한다. */
    private static Direction direction(JsValue value) {
        if (value.isUndefined()) {
            return Direction.NEXT;
        }
        String name = Ops.toString(value);
        for (Direction direction : Direction.values()) { // Web IDL 열거형 문자열은 대소문자를 구분한다.
            if (directionName(direction).equals(name)) {
                return direction;
            }
        }
        throw JsException.typeError("Invalid IndexedDB cursor direction");
    }

    /** Maps a backend direction to its case-sensitive Web IDL spelling. / 저장 계층 방향을 대소문자를 구분한 Web IDL 이름으로 바꾼다. */
    private static String directionName(Direction direction) {
        return direction.name().replace("_", "").toLowerCase(java.util.Locale.ENGLISH);
    }

    /** Base handle for object stores and indexes. / 객체 저장소와 인덱스의 공통 핸들. */
    private abstract class Source extends JsObject {
        /** Source's currently assigned name. / 현재 할당한 소스 이름. */
        String name;
        /** Source's declared key path. / 소스에 선언한 키 경로. */
        final IdbKeyPath path;
        /** Whether the schema removed this handle's source. / 스키마가 이 핸들의 소스를 삭제했는지 여부. */
        boolean deleted;

        /** Creates a source with its realm prototype and key path. / 렐름 프로토타입과 키 경로를 가진 소스를 만든다. */
        Source(JsObject prototype, String name, IdbKeyPath path) {
            super(prototype);
            this.name = name;
            this.path = path;
        }

        /** Returns the source's object store. / 소스의 객체 저장소를 반환한다. */
        abstract Store owner();

        /** Returns the index name, or null if sourced directly from a store. / 인덱스 이름을 반환하며 스토어가 직접 소스이면 null이다. */
        abstract String indexName();

        /** Rejects use of a deleted schema object. / 삭제한 스키마 객체 사용을 거부한다. */
        void check() {
            if (deleted || owner().deleted) {
                throw api.web.domError("InvalidStateError", "The IndexedDB source was deleted");
            }
        }

        /** Checks schema and transaction liveness for a new request. / 새 요청에 필요한 스키마 및 트랜잭션 활성 상태를 확인한다. */
        void requireActive() {
            check();
            owner().tx.requireActive();
        }

        /** Creates the storage cursor when the queued operation runs. / 예약한 연산이 실행될 때 저장 계층 커서를 만든다. */
        IdbDatabase.Cursor cursor(IdbKeyRange range, Direction direction) {
            check();
            Store store = owner();
            return store.tx.backend.cursor(store.name, indexName(), range, direction);
        }
    }

    /** Stable object store handle in a single transaction. / 트랜잭션 하나에서 동일하게 유지하는 객체 저장소 핸들. */
    final class Store extends Source {
        /** Transaction to which the handle belongs. / 핸들이 속한 트랜잭션. */
        final Tx tx;
        /** Whether missing keys may be generated. / 없는 키를 생성할 수 있는지 여부. */
        final boolean auto;
        /** Known index handles, keyed by name. / 이름으로 관리하는 인덱스 핸들. */
        final Map<String, Index> indexes = new HashMap<String, Index>();
        /** Live list of index names of this store. / 이 스토어의 살아 있는 인덱스 이름 목록. */
        final Names indexNames;

        /** Captures the store's schema and its owning transaction. / 스토어 스키마와 소유 트랜잭션을 기록한다. */
        Store(Tx tx, String name) {
            super(storePrototype, name, tx.backend.keyPath(name));
            this.tx = tx;
            auto = tx.backend.autoIncrement(name);
            for (IndexDefinition definition : tx.backend.indexes(name)) { // 트랜잭션에서 보이는 인덱스 정의를 동일한 핸들로 감싼다.
                indexes.put(definition.name, new Index(this, definition));
            }
            indexNames = api.names(indexes.keySet());
        }

        /** Returns the owning store itself. / 소유 스토어 자체를 반환한다. */
        Store owner() {
            return this;
        }

        /** Indicates that traversal is directly over the store's primary keys. / 스토어 기본 키를 직접 순회함을 알린다. */
        String indexName() {
            return null;
        }

        /** Rejects writes on read-only transactions as well as inactive or deleted stores. / 비활성·삭제된 스토어와 읽기 전용 트랜잭션에서 쓰기를 거부한다. */
        void requireWritable() {
            requireActive();
            if (tx.backend.mode() == Mode.READONLY) {
                throw api.web.domError("ReadOnlyError", "The transaction is read-only");
            }
        }

        /** Rejects schema changes outside an active version change transaction. / 활성 버전 변경 트랜잭션 밖에서 스키마 변경을 거부한다. */
        void requireUpgrade() {
            if (tx.backend.mode() != Mode.VERSIONCHANGE) {
                throw api.web.domError("InvalidStateError", "A version change transaction is required");
            }
            requireActive();
        }
    }

    /** Stable index handle in an object store. / 객체 저장소 안에서 동일하게 유지하는 인덱스 핸들. */
    private final class Index extends Source {
        /** Object store that owns this index. / 이 인덱스를 소유한 객체 저장소. */
        final Store store;
        /** Properties controlling index key extraction. / 인덱스 키 추출을 제어하는 속성. */
        final IndexDefinition definition;

        /** Wraps an immutable index definition. / 불변 인덱스 정의를 감싼다. */
        Index(Store store, IndexDefinition definition) {
            super(indexPrototype, definition.name, definition.keyPath);
            this.store = store;
            this.definition = definition;
        }

        /** Returns the indexed object store. / 인덱싱한 객체 저장소를 반환한다. */
        Store owner() {
            return store;
        }

        /** Returns the name of the traversed index. / 순회할 인덱스 이름을 반환한다. */
        String indexName() {
            return name;
        }
    }

    /** A reusable script cursor with its current exposed keys and value. / 현재 공개 키와 값을 보관하는 재사용 스크립트 커서. */
    private final class Cursor extends JsObject {
        /** Store or index that opened the cursor. / 커서를 연 스토어 또는 인덱스. */
        final Source source;
        /** Request used to dispatch each traversal result. / 순회 결과마다 보내는 데 쓰는 요청. */
        final Request request;
        /** Traversal order. / 순회 순서. */
        final Direction direction;
        /** Cursor over the transaction's storage view. / 트랜잭션 저장 계층 뷰의 커서. */
        final IdbDatabase.Cursor backend;
        /** Whether record values are excluded from this cursor. / 이 커서에서 레코드 값을 제외하는지 여부. */
        final boolean onlyKeys;
        /** Whether a current value can be acted on. / 현재 값에 대해 연산할 수 있는지 여부. */
        boolean positioned;
        /** Current record or null at the end of traversal. / 현재 레코드이며 순회가 끝났으면 null. */
        Record record;
        /** Current exposed index or store key. / 현재 공개된 인덱스 또는 스토어 키. */
        JsValue key = Js.UNDEFINED;
        /** Current exposed primary key. / 현재 공개된 기본 키. */
        JsValue primaryKey = Js.UNDEFINED;
        /** Current exposed record value. / 현재 공개된 레코드 값. */
        JsValue value = Js.UNDEFINED;

        /** Creates an unpositioned cursor with the key-only or value prototype. / 키 전용 또는 값 프로토타입으로 아직 위치가 없는 커서를 만든다. */
        Cursor(Source source, Request request, Direction direction, IdbDatabase.Cursor backend, boolean onlyKeys) {
            super(onlyKeys ? cursorPrototype : valueCursorPrototype);
            this.source = source;
            this.request = request;
            this.direction = direction;
            this.backend = backend;
            this.onlyKeys = onlyKeys;
        }

        /** Updates the cursor's exposed snapshot and returns it or null after exhaustion. / 커서의 공개 스냅샷을 갱신하고 이 커서 또는 순회 완료 뒤 null을 반환한다. */
        JsValue move(Record next) {
            record = next;
            positioned = next != null;
            if (!positioned) {
                return Js.NULL;
            }
            key = keys.value(next.key);
            primaryKey = keys.value(next.primaryKey);
            value = onlyKeys ? Js.UNDEFINED : restore(next.value);
            return this;
        }

        /** Rejects access after traversal has ended or before a pending move has completed. / 순회가 끝났거나 지연 이동이 끝나기 전에 연산을 거부한다. */
        void requirePosition() {
            source.requireActive();
            if (!positioned) {
                throw api.web.domError("InvalidStateError", "The cursor has no current record");
            }
        }

        /** Checks that a value cursor is positioned in a writable transaction. / 값 커서가 쓰기 가능 트랜잭션에서 위치를 가졌는지 확인한다. */
        Store writableStore() {
            requirePosition();
            Store store = source.owner();
            store.requireWritable();
            if (onlyKeys) {
                throw api.web.domError("InvalidStateError", "The cursor does not have a record value");
            }
            return store;
        }

        /** Tests whether a key is strictly ahead in the current direction. / 키가 현재 방향으로 더 앞쪽에 있는지 검사한다. */
        boolean ahead(IdbKey candidate, IdbKey current) {
            int order = candidate.compareTo(current);
            return direction == Direction.NEXT || direction == Direction.NEXT_UNIQUE ? order > 0 : order < 0;
        }
    }
}
