package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** An IndexedDB backend with isolated transaction views and ordered conflicting transactions. / 격리된 트랜잭션 뷰와 경합 순서를 제공하는 IndexedDB 저장 계층. */
public final class IdbDatabase {
    /** Transaction modes supported by the database backend. / 데이터베이스 저장 계층에서 지원하는 트랜잭션 모드. */
    public enum Mode {
        /** Reads committed data from a stable snapshot. / 안정된 스냅샷에서 확정 데이터를 읽는다. */
        READONLY,
        /** Changes one or more existing object stores. / 기존 객체 저장소 하나 이상을 변경한다. */
        READWRITE,
        /** Changes the database version and schema exclusively. / 단독으로 데이터베이스 버전과 스키마를 변경한다. */
        VERSIONCHANGE
    }

    /** Backend transaction state independent of per-task script activity. / 스크립트 작업별 활성 여부와 독립적인 저장 계층 트랜잭션 상태. */
    public enum State {
        /** Waiting for earlier transactions with overlapping scope. / 같은 스토어 범위의 앞 트랜잭션을 기다리는 중. */
        WAITING,
        /** Transaction has a stable view and may perform operations. / 안정된 뷰를 갖고 동작을 수행할 수 있는 트랜잭션. */
        STARTED,
        /** Transaction has published its changes. / 트랜잭션이 변경을 확정한 상태. */
        COMMITTED,
        /** Transaction has discarded its changes. / 트랜잭션이 변경을 폐기한 상태. */
        ABORTED
    }

    /** Owner origin of the database. / 데이터베이스의 소유 오리진. */
    private final Origin origin;
    /** Name within the origin catalog. / 오리진 카탈로그 안의 이름. */
    private final String name;
    /** Committed objects, published together at commit. / 확정 때 함께 게시하는 스토어. */
    private final Map<String, Store> committed = new TreeMap<String, Store>();
    /** Active and waiting transactions in creation order. / 생성 순서의 실행 중 및 대기 트랜잭션. */
    private final List<Transaction> live = new ArrayList<Transaction>();
    /** Current committed version, or zero before creation. / 현재 확정 버전. 생성 전에는 0. */
    private long version;
    /** Whether this backend has been removed from its catalog. / 이 저장 계층이 카탈로그에서 제거됐는지 여부. */
    private boolean invalidated;

    /** Constructs an unversioned backend belonging to one origin. / 한 오리진의 초기 버전 없는 저장 계층을 만든다. */
    IdbDatabase(Origin origin, String name) {
        this.origin = origin;
        this.name = name;
    }

    /** Returns the owner origin. / 소유 오리진을 반환한다. */
    public Origin origin() {
        return origin;
    }

    /** Returns the database name. / 데이터베이스 이름을 반환한다. */
    public String name() {
        return name;
    }

    /** Reads the committed version. / 확정 버전을 읽는다. */
    public synchronized long version() {
        return version;
    }

    /** Reads committed store names in order. / 확정 스토어 이름을 순서대로 읽는다. */
    public synchronized List<String> storeNames() {
        return new ArrayList<String>(committed.keySet());
    }

    /** Requests a scoped read or write transaction. / 범위를 지정한 읽기 또는 쓰기 트랜잭션을 요청한다. */
    public Transaction begin(Collection<String> scope, Mode mode) {
        if (mode != Mode.READONLY && mode != Mode.READWRITE || scope == null || scope.isEmpty()) {
            throw new IdbFailure("InvalidAccessError", "A scoped transaction must name at least one object store");
        }
        return enqueue(new Transaction(this, mode, new HashSet<String>(scope), 0));
    }

    /** Requests an exclusive schema upgrade transaction. / 단독 스키마 업그레이드 트랜잭션을 요청한다. */
    public Transaction upgrade(long requested) {
        if (requested <= 0) {
            throw new IdbFailure("VersionError", "An IndexedDB version must be positive");
        }
        return enqueue(new Transaction(this, Mode.VERSIONCHANGE, Collections.<String>emptySet(), requested));
    }

    /** Adds a transaction and starts any eligible request. / 트랜잭션을 등록하고 실행 가능한 요청을 시작한다. */
    private Transaction enqueue(Transaction transaction) {
        List<Runnable> notifications = new ArrayList<Runnable>();
        synchronized (this) {
            checkConnected();
            if (transaction.mode != Mode.VERSIONCHANGE && !committed.keySet().containsAll(transaction.scope)) {
                throw new IdbFailure("NotFoundError", "The transaction names a missing object store");
            }
            live.add(transaction);
            schedule(notifications);
        }
        notifyReady(notifications);
        return transaction;
    }

    /** Invalidates the database and aborts all existing transactions. / 데이터베이스를 무효화하고 기존 트랜잭션을 모두 중단한다. */
    void invalidate() {
        List<Runnable> notifications = new ArrayList<Runnable>();
        synchronized (this) {
            invalidated = true;
            committed.clear();
            version = 0;
            for (Transaction transaction : live) { // 이전 데이터베이스의 대기 및 실행 작업을 모두 중단한다.
                transaction.discard(new IdbFailure("AbortError", "The IndexedDB catalog was cleared"));
                transaction.collectReadiness(notifications);
            }
            live.clear();
        }
        notifyReady(notifications);
    }

    /** Rejects requests after the database is deleted or cleared. / 데이터베이스를 삭제하거나 정리한 뒤의 요청을 거부한다. */
    private void checkConnected() {
        if (invalidated) {
            throw new IdbFailure("InvalidStateError", "The IndexedDB backend is closed");
        }
    }

    /** Starts transactions according to scope conflicts with all earlier pending or active transactions. / 더 앞선 대기·실행 트랜잭션과 범위가 경합하는지 확인해 작업을 시작한다. */
    private void schedule(List<Runnable> notifications) {
        int index = 0;
        while (index < live.size()) { // 생성 순서와 범위를 함께 고려해 실행할 트랜잭션을 정한다.
            Transaction next = live.get(index);
            if (next.state == State.WAITING && !isBlocked(next, index)) {
                next.start();
                next.collectReadiness(notifications);
                if (next.state == State.ABORTED) {
                    live.remove(index);
                    continue;
                }
            }
            index++;
        }
    }

    /** Checks whether one of the earlier requests must finish before this transaction starts. / 앞 요청 중 이 트랜잭션보다 먼저 끝나야 할 항목이 있는지 확인한다. */
    private boolean isBlocked(Transaction candidate, int position) {
        for (int index = 0; index < position; index++) { // 앞선 대기 요청도 순서와 범위 계약에 따라 경합 대상으로 취급한다.
            Transaction earlier = live.get(index);
            if (candidate.mode == Mode.VERSIONCHANGE || earlier.mode == Mode.VERSIONCHANGE) {
                return true;
            }
            if ((candidate.mode != Mode.READONLY || earlier.mode != Mode.READONLY) && !Collections.disjoint(candidate.scope, earlier.scope)) {
                return true;
            }
        }
        return false;
    }

    /** Runs readiness notifications without holding the database lock. / 데이터베이스 잠금 없이 준비 통지를 호출한다. */
    private static void notifyReady(List<Runnable> notifications) {
        for (Runnable ready : notifications) { // 사용자 렐름에서 실행할 작업을 등록 순서대로 알린다.
            ready.run();
        }
    }

    /** An isolated transactional view of a database. / 데이터베이스의 격리된 트랜잭션 뷰. */
    public static final class Transaction {
        /** The database coordinating this transaction. / 이 트랜잭션을 조정하는 데이터베이스. */
        private final IdbDatabase database;
        /** Mode controlling scope and permitted mutations. / 범위와 허용 변경을 제어하는 모드. */
        private final Mode mode;
        /** Scope names for regular read and write transactions. / 일반 읽기·쓰기 트랜잭션의 스토어 범위. */
        private final Set<String> scope;
        /** New version requested by an upgrade, or zero for regular transactions. / 업그레이드가 요청한 새 버전. 일반 작업은 0. */
        private final long requestedVersion;
        /** The transaction's private object store map. / 트랜잭션 전용 객체 저장소 맵. */
        private final Map<String, Store> view = new TreeMap<String, Store>();
        /** State guarded by the database monitor. / 데이터베이스 모니터가 보호하는 상태. */
        private State state = State.WAITING;
        /** Abort reason, if available. / 사용 가능한 중단 원인. */
        private IdbFailure error;
        /** Start or pre-start abort notification. / 시작 또는 시작 전 중단 통지. */
        private Runnable readiness;
        /** Whether the registration slot for the readiness notification has been consumed. / 준비 통지를 등록할 수 있는 슬롯이 사용됐는지 여부. */
        private boolean registered;

        /** Stores the requested transaction without publishing its state. / 요청한 트랜잭션을 상태 공개 없이 보관한다. */
        private Transaction(IdbDatabase database, Mode mode, Set<String> scope, long requestedVersion) {
            this.database = database;
            this.mode = mode;
            this.scope = scope;
            this.requestedVersion = requestedVersion;
        }

        /** Returns the transaction's creation mode. / 트랜잭션 생성 모드를 반환한다. */
        public Mode mode() {
            return mode;
        }

        /** Returns the backend state under the database monitor. / 데이터베이스 모니터 안에서 저장 계층 상태를 반환한다. */
        public State state() {
            synchronized (database) {
                return state;
            }
        }

        /** Returns the abort reason, if any. / 중단 원인이 있으면 반환한다. */
        public IdbFailure error() {
            synchronized (database) {
                return error;
            }
        }

        /** Registers a single callback that may enqueue work once this request can be observed. / 이 요청을 관찰할 수 있을 때 작업을 예약하는 단일 콜백을 등록한다. */
        public void whenReady(Runnable task) {
            if (task == null) {
                throw new IllegalArgumentException("a readiness callback is required");
            }
            boolean now;
            synchronized (database) {
                if (registered) {
                    throw new IllegalStateException("a readiness callback is already registered");
                }
                registered = true;
                now = state != State.WAITING;
                if (!now) {
                    readiness = task;
                }
            }
            if (now) {
                task.run();
            }
        }

        /** Builds a transaction view from the current committed data under the database lock. / 데이터베이스 잠금 안에서 현재 확정한 데이터의 트랜잭션 뷰를 만든다. */
        private void start() {
            if (mode == Mode.VERSIONCHANGE && requestedVersion <= database.version) {
                discard(new IdbFailure("VersionError", "The requested version is no longer newer"));
                return;
            }
            Collection<String> names = mode == Mode.VERSIONCHANGE ? database.committed.keySet() : scope;
            for (String name : names) { // 쓰기 모드는 변경할 스토어를 복사하며 읽기 모드는 이전 불변 뷰를 공유한다.
                Store source = database.committed.get(name);
                if (source == null) {
                    discard(new IdbFailure("NotFoundError", "A scoped object store no longer exists"));
                    return;
                }
                view.put(name, mode == Mode.READONLY ? source : source.copy());
            }
            state = State.STARTED;
        }

        /** Removes an already registered start notification for delivery outside the lock. / 이미 등록한 시작 통지를 꺼내 잠금 밖에서 전달할 수 있게 한다. */
        private void collectReadiness(List<Runnable> notifications) {
            if (readiness != null) {
                notifications.add(readiness);
                readiness = null;
            }
        }

        /** Discards this private view and records the error under the database lock. / 데이터베이스 잠금 안에서 전용 뷰를 폐기하고 오류를 기록한다. */
        private void discard(IdbFailure reason) {
            state = State.ABORTED;
            error = reason;
            view.clear();
        }

        /** Returns the store names available in the started transaction's view. / 시작한 트랜잭션 뷰에서 접근할 수 있는 스토어 이름을 반환한다. */
        public List<String> storeNames() {
            synchronized (database) {
                requireStarted();
                return new ArrayList<String>(view.keySet());
            }
        }

        /** Resolves the key path of an object store in the current view. / 현재 뷰에 있는 객체 저장소의 키 경로를 구한다. */
        public IdbKeyPath keyPath(String name) {
            synchronized (database) {
                return store(name).path;
            }
        }

        /** Returns the key generator setting for the store. / 스토어의 키 생성기 설정을 반환한다. */
        public boolean autoIncrement(String name) {
            synchronized (database) {
                return store(name).autoIncrement;
            }
        }

        /** Creates an object store in an exclusive version change. / 단독 버전 변경 작업 안에서 객체 저장소를 만든다. */
        public void createStore(String name, IdbKeyPath path, boolean autoIncrement) {
            synchronized (database) {
                requireVersionChange();
                if (view.containsKey(name)) {
                    throw new IdbFailure("ConstraintError", "The object store already exists");
                }
                if (autoIncrement && path != null && (path.isCompound() || path.paths().get(0).length() == 0)) {
                    throw new IdbFailure("InvalidAccessError", "An auto-increment store needs a scalar nonempty or absent key path");
                }
                view.put(name, new Store(path, autoIncrement));
            }
        }

        /** Erases a store from the version change's private view. / 버전 변경 전용 뷰에서 스토어를 지운다. */
        public void deleteStore(String name) {
            synchronized (database) {
                requireVersionChange();
                store(name);
                view.remove(name);
            }
        }

        /** Reads a previously cloned value by its primary key. / 기본 키로 이미 복제한 값을 읽는다. */
        public ClonedValue get(String name, IdbKey key) {
            synchronized (database) {
                return store(name).records.get(key);
            }
        }

        /** Stores a detached value at a primary key while holding the writer's view. / 쓰기 전용 뷰에서 분리된 값을 기본 키에 저장한다. */
        public void put(String name, IdbKey key, ClonedValue value, boolean overwrite) {
            synchronized (database) {
                requireWritable();
                Store store = store(name);
                if (!overwrite && store.records.containsKey(key)) {
                    throw new IdbFailure("ConstraintError", "The object store already contains the primary key");
                }
                store.records.put(key, value);
            }
        }

        /** Publishes the completed changes and releases any waiting transactions. / 완료한 변경을 확정하고 대기 트랜잭션의 실행을 허용한다. */
        public void commit() {
            List<Runnable> notifications = new ArrayList<Runnable>();
            synchronized (database) {
                requireStarted();
                if (mode == Mode.VERSIONCHANGE) { // 스키마 및 버전은 한 번에 교체한다.
                    database.committed.clear();
                    database.committed.putAll(view);
                    database.version = requestedVersion;
                } else if (mode == Mode.READWRITE) { // 경합하지 않는 동시 쓰기의 결과는 해당 스코프 밖에 있으므로 유지한다.
                    database.committed.putAll(view);
                }
                state = State.COMMITTED;
                view.clear();
                database.live.remove(this);
                database.schedule(notifications);
            }
            notifyReady(notifications);
        }

        /** Aborts a started or waiting transaction and discards its private changes. / 시작 또는 대기 중인 트랜잭션을 중단하고 전용 변경을 폐기한다. */
        public void abort() {
            List<Runnable> notifications = new ArrayList<Runnable>();
            synchronized (database) {
                if (state != State.WAITING && state != State.STARTED) {
                    throw new IdbFailure("InvalidStateError", "The transaction has already finished");
                }
                discard(new IdbFailure("AbortError", "The transaction was aborted"));
                collectReadiness(notifications);
                database.live.remove(this);
                database.schedule(notifications);
            }
            notifyReady(notifications);
        }

        /** Gets an object store in the started transaction's scope. / 시작한 트랜잭션 범위 안에서 객체 저장소를 구한다. */
        private Store store(String name) {
            requireStarted();
            Store target = view.get(name);
            if (target == null) {
                throw new IdbFailure("NotFoundError", "The object store is not in this transaction's scope");
            }
            return target;
        }

        /** Rejects an operation outside a started backend transaction. / 시작된 저장 계층 트랜잭션 밖에서 수행하는 작업을 거부한다. */
        private void requireStarted() {
            if (state != State.STARTED) {
                throw new IdbFailure("TransactionInactiveError", "The transaction is not active");
            }
        }

        /** Rejects a mutation of a read-only snapshot. / 읽기 전용 스냅샷의 변경을 거부한다. */
        private void requireWritable() {
            requireStarted();
            if (mode == Mode.READONLY) {
                throw new IdbFailure("ReadOnlyError", "This transaction is read-only");
            }
        }

        /** Rejects a schema change outside a version change. / 버전 변경 밖에서 스키마 변경을 거부한다. */
        private void requireVersionChange() {
            requireStarted();
            if (mode != Mode.VERSIONCHANGE) {
                throw new IdbFailure("InvalidStateError", "Schema changes require a version change transaction");
            }
        }
    }

    /** One store snapshot published only by the database transaction coordinator. / 데이터베이스 트랜잭션 조정자만 게시하는 스토어 스냅샷. */
    private static final class Store {
        /** The inline key definition, if one exists. / 인라인 키 정의. 없으면 null. */
        final IdbKeyPath path;
        /** Whether the store has a key generator. / 스토어에 키 생성기가 있는지 여부. */
        final boolean autoIncrement;
        /** Detached values sorted by primary key. / 기본 키 순서로 정렬한 분리 값. */
        final Map<IdbKey, ClonedValue> records = new TreeMap<IdbKey, ClonedValue>();

        /** Creates an empty object store snapshot. / 빈 객체 저장소 스냅샷을 만든다. */
        Store(IdbKeyPath path, boolean autoIncrement) {
            this.path = path;
            this.autoIncrement = autoIncrement;
        }

        /** Prepares a writable copy while sharing the immutable cloned values. / 불변 복제 값을 공유하면서 쓰기 가능한 복사본을 준비한다. */
        Store copy() {
            Store result = new Store(path, autoIncrement);
            result.records.putAll(records);
            return result;
        }
    }
}
