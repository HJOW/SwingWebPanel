package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Mode;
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
