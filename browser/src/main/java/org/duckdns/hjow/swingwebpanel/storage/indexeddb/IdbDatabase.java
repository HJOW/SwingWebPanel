package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue;
import org.duckdns.hjow.swingwebpanel.js.host.structured.CloneStorageFormat;
import org.duckdns.hjow.swingwebpanel.js.host.structured.CloneStorageFormat.Handles;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** An IndexedDB backend with isolated transaction views and ordered conflicting transactions. / 격리된 트랜잭션 뷰와 경합 순서를 제공하는 IndexedDB 저장 계층. */
public final class IdbDatabase {
    /** Maximum usable automatic key, including the integer 2^53. / 정수 2^53을 포함한 최대 자동 생성 키. */
    private static final long MAX_GENERATED_KEY = 9007199254740992L;
    /** Logical storage limit of one database in bytes. / 데이터베이스 하나의 논리 저장 한도(바이트). */
    private static final long MAX_DATABASE_BYTES = 64L * 1024 * 1024;
    /** Limit on the total number of records in one database. / 데이터베이스 전체 레코드 수의 한도. */
    private static final int MAX_RECORDS = 100000;
    /** Limit of the object store count in one database. / 데이터베이스 하나에 들어갈 수 있는 객체 저장소 수. */
    private static final int MAX_STORES = 1024;
    /** Limit of the index count in one object store. / 객체 저장소 하나에 들어갈 수 있는 인덱스 수. */
    private static final int MAX_INDEXES = 128;
    /** Maximum array key nesting read from a storage file. / 저장 파일에서 읽는 배열 키 중첩 최대값. */
    private static final int KEY_DEPTH = 128;
    /** Maximum number of parts in a persisted compound key or key path. / 기록한 복합 키 또는 키 경로의 조각 최대 개수. */
    private static final int KEY_PARTS = 65536;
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

    /** IndexedDB direction flags controlling key order and duplicate handling. / 키 순서와 중복 처리를 정하는 IndexedDB 방향 플래그. */
    public enum Direction {
        /** Ascending index and primary keys. / 인덱스 키와 기본 키 오름차순. */
        NEXT(false, false),
        /** Ascending keys with one entry per index key. / 각 인덱스 키에서 한 항목만 고르는 오름차순. */
        NEXT_UNIQUE(false, true),
        /** Descending index and primary keys. / 인덱스 키와 기본 키 내림차순. */
        PREV(true, false),
        /** Descending keys with one entry per index key. / 각 인덱스 키에서 한 항목만 고르는 내림차순. */
        PREV_UNIQUE(true, true);

        /** Whether keys are scanned from high to low. / 키를 높은 값부터 읽는지 여부. */
        final boolean reverse;
        /** Whether only the lowest primary key for an index key is visited. / 인덱스 키마다 가장 낮은 기본 키만 읽는지 여부. */
        final boolean unique;

        /** Creates one of the four supported direction combinations. / 지원되는 네 가지 방향 조합 하나를 만든다. */
        Direction(boolean reverse, boolean unique) {
            this.reverse = reverse;
            this.unique = unique;
        }
    }

    /** A selected object store record and its cursor keys. / 선택한 객체 저장소 레코드와 해당 커서 키. */
    public static final class Record {
        /** Source key, which can be an index key. / 소스 키. 인덱스 키가 될 수 있다. */
        public final IdbKey key;
        /** Primary key of the selected record. / 선택 레코드의 기본 키. */
        public final IdbKey primaryKey;
        /** Immutable cloned record value. / 불변 복제 레코드 값. */
        public final ClonedValue value;

        /** Captures the current cursor record without sharing mutable script values. / 가변 스크립트 값을 공유하지 않고 현재 커서 레코드를 기록한다. */
        Record(IdbKey key, IdbKey primaryKey, ClonedValue value) {
            this.key = key;
            this.primaryKey = primaryKey;
            this.value = value;
        }
    }

    /** Immutable index definition used to extract index keys before saving a record. / 레코드 저장 전에 인덱스 키를 추출하는 데 쓰는 불변 인덱스 정의. */
    public static final class IndexDefinition {
        /** Index name within one object store. / 객체 저장소 하나 안의 인덱스 이름. */
        public final String name;
        /** Path used to derive index keys. / 인덱스 키를 추출할 경로. */
        public final IdbKeyPath keyPath;
        /** Whether another primary key may share an index key. / 다른 기본 키가 같은 인덱스 키를 사용하지 못하게 할지 여부. */
        public final boolean unique;
        /** Whether an array supplies several index keys. / 배열이 인덱스 키 여러 개를 만드는지 여부. */
        public final boolean multiEntry;

        /** Specifies an index definition. / 인덱스 정의를 지정한다. */
        public IndexDefinition(String name, IdbKeyPath keyPath, boolean unique, boolean multiEntry) {
            if (keyPath == null || keyPath.isCompound() && multiEntry) {
                throw new IdbFailure("InvalidAccessError", "A multiEntry index cannot use a compound key path");
            }
            this.name = name;
            this.keyPath = keyPath;
            this.unique = unique;
            this.multiEntry = multiEntry;
        }
    }

    /** Owner origin of the database. / 데이터베이스의 소유 오리진. */
    private final Origin origin;
    /** Name within the origin catalog. / 오리진 카탈로그 안의 이름. */
    private final String name;
    /** Persistence file when the catalog has a process temporary directory. / 카탈로그에 프로세스 임시 디렉터리가 있을 때 쓰는 지속 파일. */
    private final IdbDatabaseFile file;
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
        this(origin, name, null);
    }

    /** Associates the backend with an optional per-database persistence file. / 선택적인 데이터베이스별 지속 파일에 저장 계층을 연결한다. */
    IdbDatabase(Origin origin, String name, IdbDatabaseFile file) {
        this.origin = origin;
        this.name = name;
        this.file = file;
    }

    /** Restores a stored snapshot when no live transaction can observe the refresh. / 갱신을 관찰할 실행 중 트랜잭션이 없을 때 저장한 스냅샷을 복원한다. */
    public synchronized void reloadIfIdle() {
        checkConnected();
        if (file == null || !live.isEmpty()) {
            return;
        }
        final IdbDatabase loaded = new IdbDatabase(origin, name);
        try {
            file.load(origin, name, new IdbDatabaseFile.Reader() {
                /** Stages the decoded schema and records before the checksum has been verified. / 체크섬 확인 전에 복호한 스키마와 레코드를 임시 보관한다. */
                public void read(DataInputStream input, Handles handles) throws IOException {
                    loaded.readSnapshot(input, handles);
                }
            });
        } catch (IOException damaged) {
            resetDamagedFile();
            return;
        } catch (IdbFailure invalidData) {
            resetDamagedFile();
            return;
        } catch (IllegalArgumentException invalidKey) {
            resetDamagedFile();
            return;
        }
        committed.clear();
        committed.putAll(loaded.committed);
        version = loaded.version;
    }

    /** Initializes a database whose snapshot is unreadable. / 스냅샷을 읽을 수 없는 데이터베이스를 초기화한다. */
    private void resetDamagedFile() {
        try {
            file.delete();
        } catch (IOException inUse) {
            // 외부에서 파일을 열어 둔 경우 메모리를 초기화하고 다음 쓰기에서 저장 오류를 판단한다.
        }
        committed.clear();
        version = 0;
    }

    /** Deletes persisted data before its catalog entry is removed. / 카탈로그 항목을 제거하기 전에 저장 데이터를 지운다. */
    synchronized void removeFile() {
        if (file != null) {
            try {
                file.delete();
            } catch (IOException denied) {
                throw new IdbFailure("UnknownError", "The IndexedDB snapshot could not be deleted");
            }
        }
    }

    /** Saves a candidate snapshot before publication of a write transaction. / 쓰기 트랜잭션을 게시하기 전에 후보 스냅샷을 저장한다. */
    private void save(final long nextVersion, final Map<String, Store> snapshot) {
        if (file != null) {
            try {
                file.save(origin, name, new IdbDatabaseFile.Writer() {
                    /** Writes the candidate schema and records without changing the committed view. / 확정 뷰를 바꾸지 않고 후보 스키마와 레코드를 기록한다. */
                    public void write(DataOutputStream output, Handles handles) throws IOException {
                        writeSnapshot(output, handles, nextVersion, snapshot);
                    }
                });
            } catch (IOException failed) {
                throw new IdbFailure("UnknownError", "The IndexedDB snapshot could not be committed: " + failed.getMessage());
            } catch (SecurityException denied) {
                throw new IdbFailure("UnknownError", "The IndexedDB snapshot path could not be accessed");
            }
        }
    }

    /** Encodes store definitions, records, generators and derived secondary keys. / 스토어 정의, 레코드, 생성 키와 추출한 보조 키를 인코딩한다. */
    private static void writeSnapshot(DataOutputStream output, Handles handles, long version, Map<String, Store> stores) throws IOException {
        output.writeLong(version);
        output.writeInt(stores.size());
        for (Map.Entry<String, Store> entry : stores.entrySet()) { // 스토어별 스키마와 인덱스 목록 뒤에 레코드를 기록한다.
            Store store = entry.getValue();
            CloneStorageFormat.writeString(output, entry.getKey());
            writePath(output, store.path);
            output.writeBoolean(store.autoIncrement);
            output.writeLong(store.generator);
            output.writeInt(store.indexes.size());
            for (Index index : store.indexes.values()) { // 레코드가 참조할 인덱스 순서와 정의를 기록한다.
                CloneStorageFormat.writeString(output, index.definition.name);
                writePath(output, index.definition.keyPath);
                output.writeBoolean(index.definition.unique);
                output.writeBoolean(index.definition.multiEntry);
            }
            output.writeInt(store.records.size());
            for (Map.Entry<IdbKey, ClonedValue> record : store.records.entrySet()) { // 기본 키와 구조화 복제 값 뒤에 각 인덱스 키를 기록한다.
                writeKey(output, record.getKey());
                CloneStorageFormat.write(output, record.getValue(), handles);
                for (Index index : store.indexes.values()) { // 현재 기본 키에 속한 보조 키를 원래 인덱스 순서대로 기록한다.
                    Set<IdbKey> indexed = index.byPrimary.get(record.getKey());
                    output.writeInt(indexed == null ? 0 : indexed.size());
                    if (indexed != null) {
                        for (IdbKey key : indexed) { // multiEntry가 생성한 키를 빠짐없이 기록한다.
                            writeKey(output, key);
                        }
                    }
                }
            }
        }
    }

    /** Validates and stages a complete file in a separate upgrade transaction. / 별도의 업그레이드 트랜잭션에서 파일 전체를 검증하고 임시 보관한다. */
    private void readSnapshot(DataInputStream input, Handles handles) throws IOException {
        Transaction tx = upgrade(input.readLong());
        int stores = CloneStorageFormat.readLength(input, MAX_STORES, 21);
        for (int i = 0; i < stores; i++) { // 스토어마다 스키마와 레코드를 복원하고 재사용하는 트랜잭션 검사를 적용한다.
            String storeName = CloneStorageFormat.readRequiredString(input);
            IdbKeyPath path = readPath(input);
            boolean auto = input.readBoolean();
            long generator = input.readLong();
            tx.createStore(storeName, path, auto);
            List<IndexDefinition> definitions = readIndexes(input, tx, storeName);
            int records = CloneStorageFormat.readLength(input, MAX_RECORDS, 14);
            readRecords(input, handles, tx, storeName, definitions, records);
            Store store = tx.store(storeName);
            if (generator < store.generator || generator > MAX_GENERATED_KEY + 1 || !auto && generator != 1) {
                throw new IOException("Invalid IndexedDB key generator");
            }
            store.generator = generator;
        }
        tx.commit();
    }

    /** Restores the ordered index definitions before inserting records. / 레코드를 삽입하기 전에 순서가 있는 인덱스 정의를 복원한다. */
    private static List<IndexDefinition> readIndexes(DataInputStream in, Transaction tx, String name) throws IOException {
        int count = CloneStorageFormat.readLength(in, MAX_INDEXES, 10);
        List<IndexDefinition> definitions = new ArrayList<IndexDefinition>(count);
        for (int i = 0; i < count; i++) { // 파일에 선언한 순서대로 각 인덱스를 생성한다.
            IndexDefinition definition = new IndexDefinition(CloneStorageFormat.readRequiredString(in), readPath(in), in.readBoolean(),
                    in.readBoolean());
            tx.createIndex(name, definition, Collections.<IdbKey, List<IdbKey>>emptyMap());
            definitions.add(definition);
        }
        return definitions;
    }

    /** Restores records and validates their secondary keys through the backend write rules. / 레코드를 복원하고 저장 계층 쓰기 규칙으로 보조 키를 검증한다. */
    private static void readRecords(DataInputStream in, Handles handles, Transaction tx, String name,
            List<IndexDefinition> definitions, int records) throws IOException {
        for (int r = 0; r < records; r++) { // 레코드마다 기본 키와 복제 값, 보조 키 맵을 복원한다.
            IdbKey primary = readKey(in, 0);
            ClonedValue value = CloneStorageFormat.read(in, handles);
            Map<String, List<IdbKey>> extracted = new TreeMap<String, List<IdbKey>>();
            for (IndexDefinition index : definitions) { // 인덱스가 지원하는 개수와 실제 파일 크기를 함께 검사한다.
                int smaller = index.multiEntry ? KEY_PARTS : 1;
                int count = CloneStorageFormat.readLength(in, smaller, 5);
                List<IdbKey> keys = new ArrayList<IdbKey>(count);
                for (int k = 0; k < count; k++) { // 각 보조 키의 중첩과 형식을 검사한다.
                    keys.add(readKey(in, 0));
                }
                if (!keys.isEmpty()) {
                    extracted.put(index.name, keys);
                }
            }
            tx.put(name, primary, value, false, extracted);
        }
    }

    /** Writes a missing, scalar or compound key path. / 빠진 키 경로, 단일 키 경로 또는 복합 키 경로를 기록한다. */
    private static void writePath(DataOutputStream out, IdbKeyPath path) throws IOException {
        if (path == null) {
            out.writeByte(0);
        } else if (!path.isCompound()) {
            out.writeByte(1);
            CloneStorageFormat.writeString(out, path.paths().get(0));
        } else {
            out.writeByte(2);
            out.writeInt(path.paths().size());
            for (String part : path.paths()) { // 복합 경로의 조각은 선언 순서를 유지한다.
                CloneStorageFormat.writeString(out, part);
            }
        }
    }

    /** Reads a stored key path and applies the standard path validation. / 저장한 키 경로를 읽고 표준 경로 검사를 적용한다. */
    private static IdbKeyPath readPath(DataInputStream in) throws IOException {
        switch (in.readUnsignedByte()) { // 경로 종류에 맞춰 필요한 값만 읽는다.
        case 0:
            return null;
        case 1:
            return IdbKeyPath.single(CloneStorageFormat.readRequiredString(in));
        case 2:
            int count = CloneStorageFormat.readLength(in, KEY_PARTS, 4);
            List<String> parts = new ArrayList<String>(count);
            for (int i = 0; i < count; i++) { // 복합 키 경로 문자열을 선언 순서대로 읽는다.
                parts.add(CloneStorageFormat.readRequiredString(in));
            }
            return IdbKeyPath.sequence(parts);
        default:
            throw new IOException("Invalid IndexedDB key path");
        }
    }

    /** Writes a storage key with stable format tags independent of Java enum ordinals. / Java 열거 순번과 독립적인 형식 태그로 저장 키를 기록한다. */
    private static void writeKey(DataOutputStream out, IdbKey key) throws IOException {
        switch (key.kind()) { // 키 타입에 맞는 태그와 원래 값만 기록한다.
        case NUMBER:
            out.writeByte(1);
            out.writeDouble(key.numericValue());
            break;
        case DATE:
            out.writeByte(2);
            out.writeDouble(key.numericValue());
            break;
        case STRING:
            out.writeByte(3);
            CloneStorageFormat.writeString(out, key.stringValue());
            break;
        case BINARY:
            out.writeByte(4);
            CloneStorageFormat.writeBytes(out, key.binaryValue());
            break;
        case ARRAY:
            out.writeByte(5);
            out.writeInt(key.arrayValue().size());
            for (IdbKey child : key.arrayValue()) { // 배열 키의 각 하위 키를 순서대로 기록한다.
                writeKey(out, child);
            }
            break;
        default:
            throw new AssertionError(key.kind());
        }
    }

    /** Reads a tagged storage key and checks array nesting. / 태그가 있는 저장 키를 읽고 배열의 중첩을 확인한다. */
    private static IdbKey readKey(DataInputStream in, int depth) throws IOException {
        if (depth > KEY_DEPTH) {
            throw new IOException("Invalid IndexedDB key nesting");
        }
        switch (in.readUnsignedByte()) { // 파일 태그를 타입별 키 생성기로 변환한다.
        case 1:
            return IdbKey.number(in.readDouble());
        case 2:
            return IdbKey.date(in.readDouble());
        case 3:
            return IdbKey.string(CloneStorageFormat.readRequiredString(in));
        case 4:
            return IdbKey.binary(CloneStorageFormat.readBytes(in));
        case 5:
            int count = CloneStorageFormat.readLength(in, KEY_PARTS, 5);
            List<IdbKey> children = new ArrayList<IdbKey>(count);
            for (int i = 0; i < count; i++) { // 파일 범위와 중첩 깊이를 검증하며 하위 키를 읽는다.
                children.add(readKey(in, depth + 1));
            }
            return IdbKey.array(children);
        default:
            throw new IOException("Invalid IndexedDB key tag");
        }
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
            if (file != null) {
                file.forgetHandles();
            }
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
                return schema(name).path;
            }
        }

        /** Returns the key generator setting for the store. / 스토어의 키 생성기 설정을 반환한다. */
        public boolean autoIncrement(String name) {
            synchronized (database) {
                return schema(name).autoIncrement;
            }
        }

        /** Creates an object store in an exclusive version change. / 단독 버전 변경 작업 안에서 객체 저장소를 만든다. */
        public void createStore(String name, IdbKeyPath path, boolean autoIncrement) {
            synchronized (database) {
                requireVersionChange();
                if (view.containsKey(name)) {
                    throw new IdbFailure("ConstraintError", "The object store already exists");
                }
                if (view.size() >= MAX_STORES) {
                    throw new IdbFailure("QuotaExceededError", "The database has too many object stores");
                }
                if (autoIncrement && path != null && (path.isCompound() || path.paths().get(0).length() == 0)) {
                    throw new IdbFailure("InvalidAccessError", "An auto-increment store needs a scalar nonempty or absent key path");
                }
                view.put(name, new Store(name, path, autoIncrement));
            }
        }

        /** Renames an existing store while preserving its contents and cursor identity. / 기존 스토어의 내용과 커서 식별성을 보존하며 이름을 바꾼다. */
        public void renameStore(String oldName, String newName) {
            synchronized (database) {
                requireVersionChange();
                Store source = store(oldName);
                if (oldName.equals(newName)) {
                    return;
                }
                if (view.containsKey(newName)) {
                    throw new IdbFailure("ConstraintError", "An object store already uses that name");
                }
                view.remove(oldName);
                source.name = newName;
                view.put(newName, source);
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

        /** Returns a snapshot of the store's primary keys and cloned records. / 스토어의 기본 키와 복제 레코드를 스냅샷으로 반환한다. */
        public Map<IdbKey, ClonedValue> records(String name) {
            synchronized (database) {
                return new TreeMap<IdbKey, ClonedValue>(store(name).records);
            }
        }

        /** Reads the next generated key without consuming it before a successful write. / 쓰기 성공 전에 소모하지 않고 다음 생성 키를 읽는다. */
        public IdbKey nextKey(String name) {
            synchronized (database) {
                requireWritable();
                Store target = store(name);
                if (!target.autoIncrement) {
                    throw new IdbFailure("DataError", "The object store has no key generator");
                }
                if (target.generator > MAX_GENERATED_KEY) {
                    throw new IdbFailure("ConstraintError", "The object store key generator is exhausted");
                }
                return IdbKey.number(target.generator);
            }
        }

        /** Returns the definitions of a store's indexes in name order. / 스토어 인덱스의 정의를 이름 순서대로 반환한다. */
        public List<IndexDefinition> indexes(String name) {
            synchronized (database) {
                List<IndexDefinition> result = new ArrayList<IndexDefinition>();
                for (Index index : schema(name).indexes.values()) { // 복사 가능한 불변 인덱스 정의만 반환한다.
                    result.add(index.definition);
                }
                return result;
            }
        }

        /** Builds an index in the exclusive schema transaction after validating all initial records. / 초기 레코드를 모두 검증한 뒤 버전 변경 트랜잭션에서 인덱스를 만든다. */
        public void createIndex(String storeName, IndexDefinition definition, Map<IdbKey, List<IdbKey>> initial) {
            synchronized (database) {
                requireVersionChange();
                Store target = store(storeName);
                if (target.indexes.containsKey(definition.name)) {
                    throw new IdbFailure("ConstraintError", "The index already exists");
                }
                if (target.indexes.size() >= MAX_INDEXES) {
                    throw new IdbFailure("QuotaExceededError", "The object store has too many indexes");
                }
                if (!target.records.keySet().containsAll(initial.keySet())) {
                    throw new IdbFailure("DataError", "The index input names a missing record");
                }
                Index index = new Index(definition);
                for (Map.Entry<IdbKey, List<IdbKey>> record : initial.entrySet()) { // 임시 인덱스에 고유 키 조건이 맞는지 확인한 뒤 실제 뷰에 넣는다.
                    Set<IdbKey> keys = new TreeSet<IdbKey>(record.getValue());
                    index.checkKeys(record.getKey(), keys);
                    checkQuota(index.bytes + Index.bytesOf(keys), 0);
                    index.insert(record.getKey(), keys);
                }
                target.indexes.put(definition.name, index);
                target.bytes += index.bytes;
            }
        }

        /** Removes one index from the current schema. / 현재 스키마에서 인덱스 하나를 제거한다. */
        public void deleteIndex(String storeName, String name) {
            synchronized (database) {
                requireVersionChange();
                Store target = store(storeName);
                Index index = target.index(name);
                target.indexes.remove(name);
                target.bytes -= index.bytes;
            }
        }

        /** Resolves the first primary key in an index entry's ordered set. / 인덱스 버킷에서 순서상 첫 기본 키를 구한다. */
        public IdbKey indexPrimaryKey(String storeName, String indexName, IdbKey key) {
            synchronized (database) {
                TreeSet<IdbKey> found = store(storeName).index(indexName).byKey.get(key);
                return found == null ? null : found.first();
            }
        }

        /** Creates a cursor over a store or one of its indexes. / 스토어 또는 인덱스 하나의 커서를 만든다. */
        public Cursor cursor(String storeName, String indexName, IdbKeyRange range, Direction direction) {
            synchronized (database) {
                Store target = store(storeName);
                return new Cursor(this, target, indexName == null ? null : target.index(indexName), range, direction);
            }
        }

        /** Renames an index without rebuilding its ordered buckets. / 정렬된 버킷을 다시 만들지 않고 인덱스 이름을 바꾼다. */
        public void renameIndex(String storeName, String oldName, String newName) {
            synchronized (database) {
                requireVersionChange();
                Store store = store(storeName);
                Index index = store.index(oldName);
                if (oldName.equals(newName)) {
                    return;
                }
                if (store.indexes.containsKey(newName)) {
                    throw new IdbFailure("ConstraintError", "An index already uses that name");
                }
                store.indexes.remove(oldName);
                IndexDefinition old = index.definition;
                index.definition = new IndexDefinition(newName, old.keyPath, old.unique, old.multiEntry);
                store.indexes.put(newName, index);
            }
        }

        /** Counts primary records or secondary key pairs in a query range. / 조회 범위의 기본 레코드 또는 보조 키 쌍 개수를 센다. */
        public long count(String storeName, String indexName, IdbKeyRange range) {
            synchronized (database) {
                Store target = store(storeName);
                if (indexName == null) {
                    return inRange(target.records, range).size();
                }
                long result = 0;
                for (Set<IdbKey> keys : inRange(target.index(indexName).byKey, range).values()) { // 중복 인덱스 키의 각 기본 키를 센다.
                    result += keys.size();
                }
                return result;
            }
        }

        /** Stores a detached value at a primary key while holding the writer's view. / 쓰기 전용 뷰에서 분리된 값을 기본 키에 저장한다. */
        public void put(String name, IdbKey key, ClonedValue value, boolean overwrite) {
            put(name, key, value, overwrite, Collections.<String, List<IdbKey>>emptyMap());
        }

        /** Updates the cloned record, index entries and key generator atomically. / 복제 레코드, 인덱스 항목과 생성 키를 한 번에 갱신한다. */
        public void put(String name, IdbKey key, ClonedValue value, boolean overwrite, Map<String, List<IdbKey>> extracted) {
            synchronized (database) {
                requireWritable();
                Store target = store(name);
                ClonedValue existing = target.records.get(key);
                if (!overwrite && existing != null) {
                    throw new IdbFailure("ConstraintError", "The object store already contains the primary key");
                }
                if (!target.indexes.keySet().containsAll(extracted.keySet())) {
                    throw new IdbFailure("DataError", "The record input names a missing index");
                }
                long delta = existing == null ? key.estimatedBytes() + value.getSize() : value.getSize() - existing.getSize();
                Map<String, Set<IdbKey>> validated = new TreeMap<String, Set<IdbKey>>();
                for (Index index : target.indexes.values()) { // 고유 인덱스 충돌을 먼저 검사해 실패한 쓰기가 기존 레코드를 바꾸지 않도록 한다.
                    List<IdbKey> raw = extracted.get(index.definition.name);
                    Set<IdbKey> keys = raw == null ? Collections.<IdbKey>emptySet() : new TreeSet<IdbKey>(raw);
                    index.checkKeys(key, keys);
                    delta += Index.bytesOf(keys) - Index.bytesOf(index.byPrimary.get(key));
                    validated.put(index.definition.name, keys);
                }
                checkQuota(delta, existing == null ? 1 : 0);
                for (Index index : target.indexes.values()) { // 모든 검증을 마친 뒤 순방향·역방향 인덱스를 교체한다.
                    index.remove(key);
                    index.insert(key, validated.get(index.definition.name));
                }
                target.records.put(key, value);
                target.bytes += delta;
                target.updateGenerator(key);
            }
        }

        /** Removes every record in the selected range along with its index entries. / 선택 범위의 레코드와 인덱스 항목을 모두 삭제한다. */
        public void delete(String name, IdbKeyRange range) {
            synchronized (database) {
                requireWritable();
                Store target = store(name);
                List<IdbKey> remove = new ArrayList<IdbKey>(inRange(target.records, range).keySet());
                for (IdbKey key : remove) { // 저장 레코드와 모든 인덱스의 해당 기본 키를 삭제한다.
                    ClonedValue value = target.records.remove(key);
                    target.bytes -= key.estimatedBytes() + value.getSize();
                    for (Index index : target.indexes.values()) { // 삭제한 인덱스 키의 저장 용량도 회수한다.
                        target.bytes -= index.remove(key);
                    }
                }
            }
        }

        /** Checks the candidate committed state including unrelated concurrent commits. / 무관한 동시 커밋을 포함해 확정될 후보 상태를 검사한다. */
        private void checkQuota(long bytes, int records) {
            Collection<Store> values;
            if (mode == Mode.VERSIONCHANGE) {
                values = view.values();
            } else {
                List<Store> merged = new ArrayList<Store>(database.committed.size());
                for (Map.Entry<String, Store> entry : database.committed.entrySet()) { // 변경한 스코프는 전용 뷰, 나머지는 최신 확정 스토어를 사용한다.
                    Store changed = view.get(entry.getKey());
                    merged.add(changed == null ? entry.getValue() : changed);
                }
                values = merged;
            }
            for (Store store : values) { // 바이트와 레코드 개수 한도를 후보 상태에 적용한다.
                bytes += store.bytes;
                records += store.records.size();
            }
            if (bytes > MAX_DATABASE_BYTES || records > MAX_RECORDS) {
                throw new IdbFailure("QuotaExceededError", "The database storage limit was exceeded");
            }
        }

        /** Publishes the completed changes and releases any waiting transactions. / 완료한 변경을 확정하고 대기 트랜잭션의 실행을 허용한다. */
        public void commit() {
            List<Runnable> notifications = new ArrayList<Runnable>();
            IdbFailure denied = null;
            synchronized (database) {
                requireStarted();
                try {
                    if (mode != Mode.READONLY) {
                        checkQuota(0, 0);
                    }
                    if (mode == Mode.VERSIONCHANGE) { // 스키마 및 버전은 파일 쓰기 성공 후 한 번에 교체한다.
                        database.save(requestedVersion, view);
                        database.committed.clear();
                        database.committed.putAll(view);
                        database.version = requestedVersion;
                    } else if (mode == Mode.READWRITE) { // 경합하지 않는 동시 쓰기의 결과는 해당 스코프 밖에 있으므로 유지한다.
                        if (database.file != null) {
                            Map<String, Store> snapshot = new TreeMap<String, Store>(database.committed);
                            snapshot.putAll(view);
                            database.save(database.version, snapshot);
                        }
                        database.committed.putAll(view);
                    }
                    state = State.COMMITTED;
                    view.clear();
                } catch (IdbFailure quota) {
                    discard(quota);
                    denied = quota;
                }
                database.live.remove(this);
                database.schedule(notifications);
            }
            notifyReady(notifications);
            if (denied != null) {
                throw denied;
            }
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

        /** Reads schema metadata before this transaction has started when its scope is already known. / 트랜잭션 시작 전에도 정해진 범위의 스키마를 읽는다. */
        private Store schema(String name) {
            if (state == State.WAITING && scope.contains(name)) {
                Store target = database.committed.get(name);
                if (target != null) {
                    return target;
                }
            }
            return store(name);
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

    /** A transaction cursor whose key bookmarks remain valid across record mutations. / 레코드 변경 후에도 키 위치를 기억하는 트랜잭션 커서. */
    public static final class Cursor {
        /** Transaction that owns the cursor. / 커서를 소유하는 트랜잭션. */
        private final Transaction transaction;
        /** Original active store view. / 원본 활성 스토어 뷰. */
        private final Store store;
        /** Original active index view, if any. / 해당되는 경우 원본 활성 인덱스 뷰. */
        private final Index index;
        /** Range of eligible source keys. / 조회 대상 소스 키 범위. */
        private final IdbKeyRange query;
        /** Scan direction and duplicate policy. / 순회 방향과 중복 정책. */
        private final Direction direction;
        /** Last delivered row, or null before the first row or after exhaustion. / 마지막으로 전달한 행. 첫 행 앞 또는 끝난 뒤에는 null. */
        private Record current;
        /** Whether the source range has no further rows. / 소스 범위에 더 읽을 행이 없는지 여부. */
        private boolean exhausted;

        /** Binds the cursor to its live source inside a started transaction. / 시작한 트랜잭션 안에서 커서를 실시간 소스에 연결한다. */
        private Cursor(Transaction transaction, Store store, Index index, IdbKeyRange query, Direction direction) {
            this.transaction = transaction;
            this.store = store;
            this.index = index;
            this.query = query;
            this.direction = direction;
        }

        /** Gets the next matching record. / 다음으로 맞는 레코드를 얻는다. */
        public Record next() {
            return advance(1);
        }

        /** Advances over a specified number of records. / 지정한 레코드 수만큼 진행한다. */
        public Record advance(long count) {
            synchronized (transaction.database) {
                requireSource();
                if (count <= 0) {
                    throw new IllegalArgumentException("The cursor step count must be positive");
                }
                while (count-- > 0 && !exhausted) { // 범위의 끝을 지나면 큰 진행 요청도 즉시 종료한다.
                    step(null, null);
                }
                return current;
            }
        }

        /** Continues to the first qualifying key at or beyond the requested key. / 요청 키 위치 또는 이후의 첫 번째 키로 진행한다. */
        public Record continueTo(IdbKey key) {
            synchronized (transaction.database) {
                requireCurrent();
                if (!strictlyAhead(key, current.key)) {
                    throw new IdbFailure("DataError", "The requested cursor key has already been visited");
                }
                return step(key, null);
            }
        }

        /** Continues to an ordered index-key and primary-key pair. / 순서가 있는 인덱스 키와 기본 키의 쌍으로 진행한다. */
        public Record continuePrimaryKey(IdbKey key, IdbKey primaryKey) {
            synchronized (transaction.database) {
                requireCurrent();
                if (index == null || direction.unique) {
                    throw new IdbFailure("InvalidAccessError", "Only a non-unique index traversal can continue by primary key");
                }
                if (!strictlyAhead(key, current.key) && (!key.equals(current.key) || !strictlyAhead(primaryKey, current.primaryKey))) {
                    throw new IdbFailure("DataError", "The requested cursor position has already been visited");
                }
                return step(key, primaryKey);
            }
        }

        /** Updates the selected record without changing its primary key. / 기본 키를 바꾸지 않고 선택한 레코드를 갱신한다. */
        public void update(ClonedValue value, Map<String, List<IdbKey>> extracted) {
            synchronized (transaction.database) {
                requireCurrent();
                transaction.put(store.name, current.primaryKey, value, true, extracted);
            }
        }

        /** Deletes the current primary record while retaining the iteration bookmark. / 순회 위치는 유지하고 현재 기본 레코드를 삭제한다. */
        public void delete() {
            synchronized (transaction.database) {
                requireCurrent();
                transaction.delete(store.name, new IdbKeyRange(current.primaryKey, current.primaryKey, false, false));
            }
        }

        /** Computes one result using a key seek or the previous cursor bookmark. / 키 검색 또는 이전 커서 위치를 써서 레코드 하나를 구한다. */
        private Record step(IdbKey seek, IdbKey seekPrimary) {
            if (index == null) {
                NavigableMap<IdbKey, ClonedValue> keys = inRange(store.records, query);
                IdbKey key = nextKey(keys, seek);
                return remember(key, key);
            }
            NavigableMap<IdbKey, TreeSet<IdbKey>> keys = inRange(index.byKey, query);
            if (seek == null && current != null && !direction.unique) { // 동일 인덱스 키에 남은 기본 키를 먼저 방문한다.
                TreeSet<IdbKey> bucket = keys.get(current.key);
                IdbKey primary = bucket == null ? null : direction.reverse ? bucket.lower(current.primaryKey) : bucket.higher(current.primaryKey);
                if (primary != null) {
                    return remember(current.key, primary);
                }
            }
            IdbKey key = nextKey(keys, seek);
            if (key == null) {
                return remember(null, null);
            }
            if (seekPrimary != null && key.equals(seek)) { // 같은 인덱스 키의 지정 기본 키부터 시작한다.
                TreeSet<IdbKey> bucket = keys.get(key);
                IdbKey primary = direction.reverse ? bucket.floor(seekPrimary) : bucket.ceiling(seekPrimary);
                if (primary != null) {
                    return remember(key, primary);
                }
                key = direction.reverse ? keys.lowerKey(key) : keys.higherKey(key);
                if (key == null) {
                    return remember(null, null);
                }
            }
            TreeSet<IdbKey> bucket = keys.get(key);
            IdbKey primary = direction.reverse && !direction.unique ? bucket.last() : bucket.first();
            return remember(key, primary);
        }

        /** Chooses the next eligible key according to the cursor's direction. / 커서 방향에 따라 다음 후보 키를 고른다. */
        private IdbKey nextKey(NavigableMap<IdbKey, ?> keys, IdbKey seek) {
            if (seek != null) {
                return direction.reverse ? keys.floorKey(seek) : keys.ceilingKey(seek);
            }
            if (current != null) {
                return direction.reverse ? keys.lowerKey(current.key) : keys.higherKey(current.key);
            }
            if (keys.isEmpty()) {
                return null;
            }
            return direction.reverse ? keys.lastKey() : keys.firstKey();
        }

        /** Stores the cursor bookmark and record for this result. / 이 결과의 커서 위치와 레코드를 저장한다. */
        private Record remember(IdbKey key, IdbKey primary) {
            exhausted = key == null;
            current = exhausted ? null : new Record(key, primary, store.records.get(primary));
            return current;
        }

        /** Tests whether a key is strictly farther in the cursor's direction. / 키가 커서 방향으로 엄격히 더 앞에 있는지 확인한다. */
        private boolean strictlyAhead(IdbKey target, IdbKey from) {
            int compared = target.compareTo(from);
            return direction.reverse ? compared < 0 : compared > 0;
        }

        /** Checks that the transaction and source of this cursor remain live. / 트랜잭션과 커서 소스가 계속 유효한지 검사한다. */
        private void requireSource() {
            transaction.requireStarted();
            if (transaction.view.get(store.name) != store || index != null && store.indexes.get(index.definition.name) != index) {
                throw new IdbFailure("InvalidStateError", "The cursor source was deleted");
            }
        }

        /** Checks that the cursor currently refers to a delivered record. / 커서가 현재 전달된 레코드를 가리키는지 확인한다. */
        private void requireCurrent() {
            requireSource();
            if (current == null) {
                throw new IdbFailure("InvalidStateError", "The cursor has not delivered a current record");
            }
        }
    }

    /** Gets a view of the key range without copying unrelated records. / 무관한 레코드를 복사하지 않고 키 범위의 뷰를 얻는다. */
    private static <T> NavigableMap<IdbKey, T> inRange(NavigableMap<IdbKey, T> entries, IdbKeyRange range) {
        if (range.lower() == null) {
            return range.upper() == null ? entries : entries.headMap(range.upper(), !range.upperOpen());
        }
        if (range.upper() == null) {
            return entries.tailMap(range.lower(), !range.lowerOpen());
        }
        return entries.subMap(range.lower(), !range.lowerOpen(), range.upper(), !range.upperOpen());
    }

    /** One store snapshot published only by the database transaction coordinator. / 데이터베이스 트랜잭션 조정자만 게시하는 스토어 스냅샷. */
    private static final class Store {
        /** Current name in this transaction's schema. / 현재 트랜잭션 스키마에서의 이름. */
        String name;
        /** The inline key definition, if one exists. / 인라인 키 정의. 없으면 null. */
        final IdbKeyPath path;
        /** Whether the store has a key generator. / 스토어에 키 생성기가 있는지 여부. */
        final boolean autoIncrement;
        /** Detached values sorted by primary key. / 기본 키 순서로 정렬한 분리 값. */
        final NavigableMap<IdbKey, ClonedValue> records = new TreeMap<IdbKey, ClonedValue>();
        /** Index snapshots by name. / 이름별 인덱스 스냅샷. */
        final Map<String, Index> indexes = new TreeMap<String, Index>();
        /** Next usable generated numeric key. / 다음에 사용할 수 있는 자동 생성 숫자 키. */
        long generator = 1;
        /** Logical bytes occupied by records and secondary keys. / 레코드와 보조 키가 차지하는 논리 바이트. */
        long bytes;

        /** Creates an empty object store snapshot. / 빈 객체 저장소 스냅샷을 만든다. */
        Store(String name, IdbKeyPath path, boolean autoIncrement) {
            this.name = name;
            this.path = path;
            this.autoIncrement = autoIncrement;
        }

        /** Prepares a writable copy while sharing the immutable cloned values. / 불변 복제 값을 공유하면서 쓰기 가능한 복사본을 준비한다. */
        Store copy() {
            Store result = new Store(name, path, autoIncrement);
            result.records.putAll(records);
            result.generator = generator;
            result.bytes = bytes;
            for (Map.Entry<String, Index> entry : indexes.entrySet()) { // 기존 읽기 작업에 영향을 주지 않도록 인덱스 맵도 복사한다.
                result.indexes.put(entry.getKey(), entry.getValue().copy());
            }
            return result;
        }

        /** Looks up an index by its name. / 이름으로 인덱스를 구한다. */
        Index index(String name) {
            Index result = indexes.get(name);
            if (result == null) {
                throw new IdbFailure("NotFoundError", "The object store has no such index");
            }
            return result;
        }

        /** Advances the key generator for a successful numeric primary key. / 확정된 숫자 기본 키에 맞춰 키 생성기를 진행시킨다. */
        void updateGenerator(IdbKey key) {
            if (autoIncrement && key.kind() == IdbKey.Kind.NUMBER && key.numericValue() >= generator) {
                generator = (long) Math.floor(Math.min(key.numericValue(), MAX_GENERATED_KEY)) + 1;
            }
        }
    }

    /** Sorted buckets of primary keys, with a reverse map for efficient record updates. / 기본 키를 정렬한 버킷과 레코드 갱신을 위한 역방향 맵. */
    private static final class Index {
        /** Current immutable index definition. / 현재 불변 인덱스 정의. */
        IndexDefinition definition;
        /** Index keys mapped to ordered primary keys. / 인덱스 키에서 정렬한 기본 키 매핑. */
        final NavigableMap<IdbKey, TreeSet<IdbKey>> byKey = new TreeMap<IdbKey, TreeSet<IdbKey>>();
        /** Primary keys mapped back to immutable sets of index keys. / 기본 키에서 불변 인덱스 키 집합으로 역매핑. */
        final Map<IdbKey, Set<IdbKey>> byPrimary = new TreeMap<IdbKey, Set<IdbKey>>();
        /** Used bytes attributable to these secondary keys. / 보조 키 사용 바이트 수. */
        long bytes;

        /** Creates an empty index. / 빈 인덱스를 만든다. */
        Index(IndexDefinition definition) {
            this.definition = definition;
        }

        /** Copies only mutable maps and buckets into an isolated transaction. / 변경 가능한 맵과 버킷만 격리 트랜잭션에 복사한다. */
        Index copy() {
            Index result = new Index(definition);
            result.byPrimary.putAll(byPrimary);
            result.bytes = bytes;
            for (Map.Entry<IdbKey, TreeSet<IdbKey>> entry : byKey.entrySet()) { // 쓰기 작업이 볼 수 있는 기본 키 집합을 분리한다.
                result.byKey.put(entry.getKey(), new TreeSet<IdbKey>(entry.getValue()));
            }
            return result;
        }

        /** Checks for a conflicting primary key in any requested unique bucket. / 요청한 고유 버킷마다 경합하는 다른 기본 키가 있는지 검사한다. */
        void checkKeys(IdbKey primary, Set<IdbKey> next) {
            if (definition.unique) {
                for (IdbKey key : next) { // 기존 레코드 자신의 키는 고유 인덱스 충돌이 아니다.
                    TreeSet<IdbKey> bucket = byKey.get(key);
                    if (bucket != null && !bucket.first().equals(primary)) {
                        throw new IdbFailure("ConstraintError", "A unique index already contains the key");
                    }
                }
            }
        }

        /** Installs the validated index entries for a primary key. / 기본 키의 검증된 인덱스 항목을 등록한다. */
        void insert(IdbKey primary, Set<IdbKey> keys) {
            if (keys.isEmpty()) {
                return;
            }
            for (IdbKey key : keys) { // 인덱스 키마다 기본 키를 정렬된 버킷에 연결한다.
                TreeSet<IdbKey> bucket = byKey.get(key);
                if (bucket == null) {
                    bucket = new TreeSet<IdbKey>();
                    byKey.put(key, bucket);
                }
                bucket.add(primary);
            }
            byPrimary.put(primary, Collections.unmodifiableSet(keys));
            bytes += bytesOf(keys);
        }

        /** Removes all index entries for one primary key and returns the recovered bytes. / 기본 키 하나의 모든 인덱스 항목을 없애고 회수한 바이트를 반환한다. */
        long remove(IdbKey primary) {
            Set<IdbKey> keys = byPrimary.remove(primary);
            if (keys == null) {
                return 0;
            }
            for (IdbKey key : keys) { // 비어 있는 버킷을 인덱스에서 제거한다.
                TreeSet<IdbKey> bucket = byKey.get(key);
                bucket.remove(primary);
                if (bucket.isEmpty()) {
                    byKey.remove(key);
                }
            }
            long recovered = bytesOf(keys);
            bytes -= recovered;
            return recovered;
        }

        /** Estimates secondary key data and per-entry overhead. / 보조 키 데이터와 항목마다 드는 비용을 추정한다. */
        static long bytesOf(Set<IdbKey> keys) {
            long total = 0;
            if (keys != null) {
                for (IdbKey key : keys) { // 키 표현과 기본 키 참조 크기를 더한다.
                    total += key.estimatedBytes() + 8;
                }
            }
            return total;
        }
    }
}
