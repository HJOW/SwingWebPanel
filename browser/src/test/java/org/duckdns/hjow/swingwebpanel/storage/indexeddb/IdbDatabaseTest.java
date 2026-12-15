package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Mode;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.IndexDefinition;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Cursor;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Direction;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.State;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Transaction;
import org.duckdns.hjow.swingwebpanel.testing.Block;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises IndexedDB backend origin partitioning, rollback and transaction scheduling. / IndexedDB 저장 계층의 오리진 분리·롤백·트랜잭션 예약을 검증한다. */
public final class IdbDatabaseTest {
    /** Origin used by the main database. / 주 데이터베이스의 시험 오리진. */
    private static final Origin SITE = Origin.of("https://first.example/");
    /** One primary key shared by the test records. / 시험 레코드가 사용하는 한 기본 키. */
    private static final IdbKey KEY = IdbKey.number(1);
    /** Scope of the first object store. / 첫 번째 객체 저장소 스코프. */
    private static final List<String> FIRST = Collections.singletonList("a");
    /** Scope of the second object store. / 두 번째 객체 저장소 스코프. */
    private static final List<String> SECOND = Collections.singletonList("b");

    /** Creates a test suite. / 검증 스위트를 만든다. */
    public IdbDatabaseTest() {
    }

    /** Checks that writes wait for earlier reads and disjoint writes can commit without interference. / 쓰기가 앞선 읽기를 기다리고 다른 범위의 쓰기는 독립적으로 확정되는지 확인한다. */
    public void testScopeOrderingAndSnapshotIsolation() {
        IdbDatabase database = open(new IdbCatalog());
        Transaction read = database.begin(FIRST, Mode.READONLY);
        Transaction writer = database.begin(FIRST, Mode.READWRITE);
        Transaction disjoint = database.begin(SECOND, Mode.READWRITE);
        Transaction lateRead = database.begin(FIRST, Mode.READONLY);
        final StringBuilder ready = new StringBuilder();
        writer.whenReady(new Runnable() {
            /** Records that the writer can start. / 쓰기를 시작할 수 있음을 기록한다. */
            public void run() {
                ready.append('w');
            }
        });
        lateRead.whenReady(new Runnable() {
            /** Records that the later read can start. / 늦은 읽기를 시작할 수 있음을 기록한다. */
            public void run() {
                ready.append('r');
            }
        });
        Check.equal(State.STARTED, read.state(), "the first reader starts immediately");
        Check.equal(State.WAITING, writer.state(), "the overlapping writer waits");
        Check.equal(State.WAITING, lateRead.state(), "the later reader does not overtake a waiting writer");
        Check.equal(State.STARTED, disjoint.state(), "a disjoint writer starts immediately");
        ClonedValue second = cloned("second");
        disjoint.put("b", KEY, second, true);
        disjoint.commit();
        Check.isTrue(read.get("a", KEY) == null, "the read view did not see an early or unrelated write");
        read.commit();
        Check.equal("w", ready.toString(), "only the writer became ready after the first reader");
        ClonedValue first = cloned("first");
        writer.put("a", KEY, first, true);
        writer.commit();
        Check.equal("wr", ready.toString(), "the waiting callbacks run in conflict order");
        Check.same(first, lateRead.get("a", KEY), "the later reader sees the committed writer value");
        Transaction both = database.begin(Arrays.asList("a", "b"), Mode.READONLY);
        Check.same(second, both.get("b", KEY), "publishing a disjoint writer preserves the other committed scope");
        both.commit();
        lateRead.commit();
    }

    /** Checks that schema and record changes roll back together. / 스키마와 레코드 변경이 함께 롤백되는지 확인한다. */
    public void testUpgradeAndRollback() throws Exception {
        final IdbDatabase database = open(new IdbCatalog());
        Transaction active = database.begin(FIRST, Mode.READONLY);
        Transaction upgrade = database.upgrade(2);
        Check.equal(State.WAITING, upgrade.state(), "version changes are exclusive");
        Check.equal(1L, database.version(), "the unstarted upgrade does not change the version");
        active.commit();
        upgrade.createStore("c", IdbKeyPath.single("id"), true);
        upgrade.put("a", KEY, cloned("uncommitted"), true);
        upgrade.deleteStore("b");
        Check.equal(Arrays.asList("a", "c"), upgrade.storeNames(), "schema changes are visible only in the upgrade view");
        Check.equal(Arrays.asList("a", "b"), database.storeNames(), "the committed database keeps its former schema");
        upgrade.abort();
        Check.equal(State.ABORTED, upgrade.state(), "the upgrade aborted");
        Check.equal("AbortError", upgrade.error().getName(), "the backend retained an abort reason");
        final Transaction read = database.begin(Arrays.asList("a", "b"), Mode.READONLY);
        Check.isTrue(read.get("a", KEY) == null, "rollback left no uncommitted record");
        expect("ReadOnlyError", new Block() {
            /** Attempts a mutation through a read-only transaction. / 읽기 전용 트랜잭션으로 변경을 시도한다. */
            public void run() {
                read.put("a", KEY, cloned("unexpected"), true);
            }
        });
        read.commit();
        Transaction commit = database.upgrade(3);
        commit.createStore("c", IdbKeyPath.single("id"), true);
        commit.commit();
        Check.equal(3L, database.version(), "committing the schema updates the database version");
        Check.equal(Arrays.asList("a", "b", "c"), database.storeNames(), "committed store is now visible");
    }

    /** Verifies origin partitions and clearing while operations are outstanding. / 대기 작업이 있는 상태의 초기화와 오리진 분리를 검증한다. */
    public void testCatalogClearingAndOriginIsolation() throws Exception {
        final IdbCatalog catalog = new IdbCatalog();
        final IdbDatabase database = open(catalog);
        Origin other = Origin.of("https://second.example/");
        IdbDatabase separate = catalog.database(other, database.name());
        Check.equal(0L, separate.version(), "same name does not share state across origins");
        Check.equal(0, catalog.versioned(other).size(), "uncommitted versions are omitted from the catalog listing");
        Check.equal(1, catalog.versioned(SITE).size(), "only the versioned database is listed");
        final Transaction read = database.begin(FIRST, Mode.READONLY);
        Transaction queued = database.begin(FIRST, Mode.READWRITE);
        final StringBuilder ended = new StringBuilder();
        queued.whenReady(new Runnable() {
            /** Records that the queued request can now observe its abort. / 대기 요청이 중단을 관찰할 수 있게 된 것을 기록한다. */
            public void run() {
                ended.append('a');
            }
        });
        catalog.clear();
        Check.equal(State.ABORTED, queued.state(), "clearing aborts waiting transactions");
        Check.equal("a", ended.toString(), "an aborted waiting transaction is reported exactly once");
        expect("TransactionInactiveError", new Block() {
            /** Tries to read through the old transaction. / 이전 트랜잭션에서 읽으려고 한다. */
            public void run() {
                read.get("a", KEY);
            }
        });
        Check.equal(0L, catalog.database(SITE, database.name()).version(), "a new backend starts empty after clear");
        expect("SecurityError", new Block() {
            /** Tries to open a database in an opaque origin. / 불투명 오리진에서 데이터베이스를 열려고 한다. */
            public void run() {
                catalog.database(Origin.opaque(), "hidden");
            }
        });
    }

    /** Checks atomic secondary index entries and unique constraints. / 보조 인덱스 항목의 원자성과 고유 제약을 확인한다. */
    public void testIndexWritesAndRollback() throws Exception {
        IdbDatabase database = open(new IdbCatalog());
        Transaction schema = database.upgrade(2);
        schema.createIndex("a", new IndexDefinition("index", IdbKeyPath.single("tag"), true, false),
                Collections.<IdbKey, List<IdbKey>>emptyMap());
        schema.commit();
        final Transaction writer = database.begin(FIRST, Mode.READWRITE);
        final IdbKey blue = IdbKey.string("blue");
        final IdbKey red = IdbKey.string("red");
        final IdbKey second = IdbKey.number(2);
        ClonedValue original = cloned("original");
        writer.put("a", KEY, original, false, indexKey(blue));
        writer.put("a", second, cloned("other"), false, indexKey(red));
        expect("ConstraintError", new Block() {
            /** Attempts to replace a record with another record's unique index key. / 다른 레코드의 고유 인덱스 키로 레코드를 교체하려고 한다. */
            public void run() {
                writer.put("a", KEY, cloned("conflict"), true, indexKey(red));
            }
        });
        Check.same(original, writer.get("a", KEY), "the rejected replacement preserves the value");
        Check.equal(KEY, writer.indexPrimaryKey("a", "index", blue), "the rejected replacement keeps the original index key");
        Check.equal(second, writer.indexPrimaryKey("a", "index", red), "the other record retains its index key");
        writer.delete("a", new IdbKeyRange(second, second, false, false));
        writer.put("a", KEY, cloned("replacement"), true, indexKey(red));
        Check.isTrue(writer.indexPrimaryKey("a", "index", blue) == null, "the successful replacement removes the former index entry");
        writer.commit();
        Transaction rolledBack = database.begin(FIRST, Mode.READWRITE);
        rolledBack.delete("a", IdbKeyRange.ALL);
        rolledBack.abort();
        Transaction reader = database.begin(FIRST, Mode.READONLY);
        Check.equal(KEY, reader.indexPrimaryKey("a", "index", red), "abort restores index entries together with records");
        reader.commit();
    }

    /** Checks generated keys across deletion, ordinary numeric insertion and rollback. / 삭제·일반 숫자키 입력·롤백에서 자동 생성 키를 확인한다. */
    public void testGeneratedKeysAreTransactional() throws Exception {
        IdbDatabase database = open(new IdbCatalog());
        Transaction schema = database.upgrade(2);
        schema.createStore("keys", null, true);
        schema.commit();
        List<String> scope = Collections.singletonList("keys");
        Transaction first = database.begin(scope, Mode.READWRITE);
        Check.equal(KEY, first.nextKey("keys"), "the first generated key is one");
        first.put("keys", KEY, cloned("one"), false);
        first.put("keys", IdbKey.number(22.75), cloned("explicit"), false);
        Check.equal(IdbKey.number(23), first.nextKey("keys"), "the next generated key follows a large fractional primary key");
        first.delete("keys", IdbKeyRange.ALL);
        first.commit();
        Transaction aborted = database.begin(scope, Mode.READWRITE);
        Check.equal(IdbKey.number(23), aborted.nextKey("keys"), "deleting every record does not reset the generator");
        aborted.put("keys", IdbKey.number(999), cloned("discarded"), false);
        aborted.abort();
        final Transaction writer = database.begin(scope, Mode.READWRITE);
        Check.equal(IdbKey.number(23), writer.nextKey("keys"), "abort rolls back generator changes");
        writer.put("keys", IdbKey.number(Double.POSITIVE_INFINITY), cloned("infinite"), true);
        expect("ConstraintError", new Block() {
            /** Tries to generate a key after exhausting the key generator. / 키 생성기를 다 쓴 뒤 키 생성을 시도한다. */
            public void run() {
                writer.nextKey("keys");
            }
        });
        writer.commit();
    }

    /** Checks that disjoint transactions cannot combine into an over-quota commit. / 다른 범위 트랜잭션의 동시 확정으로 전체 한도를 넘길 수 없는지 확인한다. */
    public void testCombinedCommitQuota() throws Exception {
        final IdbDatabase database = open(new IdbCatalog());
        Transaction first = database.begin(FIRST, Mode.READWRITE);
        final Transaction second = database.begin(SECOND, Mode.READWRITE);
        char[] text = new char[4 * 1024 * 1024];
        final ClonedValue big = StructuredClone.serialize(null, Js.str(new String(text)), 20L * 1024 * 1024, null);
        for (int i = 0; i < 5; i++) { // 트랜잭션별로는 한도 안이고 합치면 초과하는 논리 크기의 레코드를 넣는다.
            first.put("a", IdbKey.number(i), big, true);
            second.put("b", IdbKey.number(i), big, true);
        }
        first.commit();
        expect("QuotaExceededError", new Block() {
            /** Attempts the commit after the disjoint transaction has increased database usage. / 다른 범위 트랜잭션이 사용량을 늘린 뒤 커밋을 시도한다. */
            public void run() {
                second.commit();
            }
        });
        Check.equal(State.ABORTED, second.state(), "the over-quota commit aborts its transaction");
        Transaction read = database.begin(Arrays.asList("a", "b"), Mode.READONLY);
        Check.equal(5, read.records("a").size(), "the first transaction remains committed");
        Check.isTrue(read.records("b").isEmpty(), "the aborted transaction published no records");
        read.commit();
    }

    /** Verifies cursor range limits, duplicate direction and jump by index and primary key. / 커서 범위, 중복 방향과 인덱스·기본 키를 지정한 이동을 검증한다. */
    public void testCursorDirectionsAndBounds() throws Exception {
        IdbDatabase database = open(new IdbCatalog());
        Transaction schema = database.upgrade(2);
        schema.createIndex("a", new IndexDefinition("index", IdbKeyPath.single("tag"), false, false),
                Collections.<IdbKey, List<IdbKey>>emptyMap());
        schema.commit();
        Transaction writer = database.begin(FIRST, Mode.READWRITE);
        IdbKey first = IdbKey.number(1);
        IdbKey second = IdbKey.number(2);
        IdbKey third = IdbKey.number(3);
        IdbKey fourth = IdbKey.number(4);
        IdbKey low = IdbKey.string("a");
        final IdbKey high = IdbKey.string("z");
        writer.put("a", fourth, cloned("fourth"), true, indexKey(high));
        writer.put("a", first, cloned("first"), true, indexKey(low));
        writer.put("a", third, cloned("third"), true, indexKey(high));
        writer.put("a", second, cloned("second"), true, indexKey(high));
        writer.commit();
        Transaction read = database.begin(FIRST, Mode.READONLY);
        IdbKeyRange subset = new IdbKeyRange(second, fourth, true, false);
        Cursor store = read.cursor("a", null, subset, Direction.PREV);
        Check.equal(fourth, store.next().primaryKey, "an inclusive upper bound appears first in reverse");
        Check.equal(third, store.next().primaryKey, "the next record is in descending key order");
        Check.isTrue(store.next() == null, "the exclusive lower bound is not selected");
        IdbKeyRange duplicates = new IdbKeyRange(high, high, false, false);
        Check.equal(3L, read.count("a", "index", duplicates), "index count includes all matching primary records");
        Cursor reverse = read.cursor("a", "index", duplicates, Direction.PREV);
        Check.equal(fourth, reverse.next().primaryKey, "reverse duplicate sorting uses decreasing primary keys");
        Check.equal(second, reverse.advance(2).primaryKey, "advance counts duplicate primary records");
        Cursor unique = read.cursor("a", "index", IdbKeyRange.ALL, Direction.PREV_UNIQUE);
        Check.equal(second, unique.next().primaryKey, "prevunique selects the lowest primary key for the highest index key");
        Check.equal(first, unique.next().primaryKey, "prevunique only returns one record per index key");
        final Cursor forward = read.cursor("a", "index", IdbKeyRange.ALL, Direction.NEXT);
        Check.equal(first, forward.next().primaryKey, "the lowest index key is returned first");
        Check.equal(third, forward.continuePrimaryKey(high, third).primaryKey, "a jump locates the requested index-key and primary-key pair");
        expect("DataError", new Block() {
            /** Tries to continue to the current index key without a primary key. / 기본 키 없이 현재 인덱스 키로 이동하려 한다. */
            public void run() {
                forward.continueTo(high);
            }
        });
        Check.equal(fourth, forward.next().primaryKey, "a failed jump preserves the cursor bookmark");
        read.commit();
    }

    /** Checks cursor updates and deletes while subsequent rows are selected from the live store. / 실시간 스토어를 읽는 중 커서에서 레코드 변경과 삭제를 확인한다. */
    public void testCursorMutations() {
        IdbDatabase database = open(new IdbCatalog());
        Transaction writer = database.begin(FIRST, Mode.READWRITE);
        IdbKey second = IdbKey.number(2);
        IdbKey third = IdbKey.number(3);
        writer.put("a", KEY, cloned("first"), true);
        writer.put("a", third, cloned("third"), true);
        Cursor cursor = writer.cursor("a", null, IdbKeyRange.ALL, Direction.NEXT);
        Check.equal(KEY, cursor.next().primaryKey, "the first cursor row is available");
        ClonedValue replacement = cloned("updated");
        cursor.update(replacement, Collections.<String, List<IdbKey>>emptyMap());
        Check.same(replacement, writer.get("a", KEY), "cursor update preserves the primary key");
        cursor.delete();
        writer.put("a", second, cloned("second"), true);
        Check.equal(second, cursor.next().primaryKey, "the live iteration sees a newly inserted row after the deleted bookmark");
        Check.equal(third, cursor.next().primaryKey, "iteration proceeds in key order");
        writer.commit();
    }

    /** Commits a schema with two object stores. / 객체 저장소 두 개를 포함한 스키마를 확정한다. */
    private static IdbDatabase open(IdbCatalog catalog) {
        IdbDatabase database = catalog.database(SITE, "test");
        Transaction schema = database.upgrade(1);
        schema.createStore("a", null, false);
        schema.createStore("b", null, false);
        schema.commit();
        return database;
    }

    /** Creates a detached primitive record for the backend tests. / 저장 계층 시험을 위한 분리된 원시 레코드를 만든다. */
    private static ClonedValue cloned(String value) {
        return StructuredClone.serialize(null, Js.str(value));
    }

    /** Provides one extracted key for the test's secondary index. / 시험용 보조 인덱스에 추출한 키 하나를 제공한다. */
    private static Map<String, List<IdbKey>> indexKey(IdbKey key) {
        return Collections.singletonMap("index", Collections.singletonList(key));
    }

    /** Verifies an expected backend failure name. / 예상하는 저장 계층 오류 이름을 검증한다. */
    private static void expect(String name, Block operation) throws Exception {
        try {
            operation.run();
            Check.fail("expected " + name);
        } catch (IdbFailure problem) {
            Check.equal(name, problem.getName(), "IndexedDB failure name");
        }
    }
}
