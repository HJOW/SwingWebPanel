package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.Collections;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.IndexDefinition;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Mode;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbDatabase.Transaction;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies persisted IndexedDB snapshots, rollback, corruption and clearing. / IndexedDB 지속 스냅샷과 롤백, 손상 및 정리를 검증한다. */
public final class IndexedDbPersistenceTest {
    /** Test origin with a tuple partition. / 튜플 영역을 가진 시험 오리진. */
    private static final Origin ORIGIN = Origin.of("https://example.test");
    /** Scope for the object store fixtures. / 객체 저장소 시험 자료의 스코프. */
    private static final java.util.List<String> SCOPE = Collections.singletonList("s");
    /** Creates the focused test suite. / 집중 검증 스위트를 만든다. */
    public IndexedDbPersistenceTest() {
    }

    /** Verifies schema, generated key sequence and derived index after a disk reload and aborted write. / 파일을 다시 읽고 쓰기를 중단한 뒤 스키마와 생성 키의 순서, 보조 인덱스를 확인한다. */
    public void testReloadSnapshotAndClear() throws Exception {
        File location = File.createTempFile("swp-idb-", ".test");
        Check.isTrue(location.delete(), "test location starts without a directory");
        IdbCatalog catalog = new IdbCatalog(location);
        IdbCatalog recovered = new IdbCatalog(location);
        JsRealm realm = JsRealm.create();
        try {
            IdbDatabase original = catalog.database(ORIGIN, "db");
            Transaction schema = original.upgrade(3);
            schema.createStore("s", null, true);
            schema.createIndex("s", new IndexDefinition("i", IdbKeyPath.single("name"), true, false),
                    Collections.<IdbKey, java.util.List<IdbKey>>emptyMap());
            IdbKey primary = IdbKey.number(19);
            IdbKey index = IdbKey.string("index");
            schema.put("s", primary, StructuredClone.serialize(realm, Js.str("first")), false,
                    Collections.singletonMap("i", Collections.singletonList(index)));
            schema.commit();
            Transaction aborted = original.begin(SCOPE, Mode.READWRITE);
            aborted.put("s", IdbKey.number(99), StructuredClone.serialize(realm, Js.str("not committed")), false);
            aborted.abort();
            IdbDatabase reloaded = recovered.database(ORIGIN, "db");
            Check.equal(3L, reloaded.version(), "the committed version is recovered");
            Transaction read = reloaded.begin(SCOPE, Mode.READWRITE);
            Check.equal(IdbKey.number(20), read.nextKey("s"), "the next generated key is restored and ignores aborted writes");
            Check.equal(primary, read.indexPrimaryKey("s", "i", index), "the index key and primary key are restored");
            Check.equal(Js.str("first"), StructuredClone.deserialize(realm, read.get("s", primary)), "the stored value is restored");
            read.commit();
            Check.equal(0L, recovered.database(Origin.of("https://other.test"), "db").version(), "a name from another origin is separate");
            recovered.clear();
            Check.isTrue(!location.exists(), "clearing storage removes its snapshot directory");
            original.reloadIfIdle();
            Check.equal(0L, original.version(), "external deletion is observed when the snapshot is reopened");
        } finally {
            recovered.clear();
            catalog.clear();
            location.delete();
        }
    }

    /** Rejects a corrupted file and keeps the committed view unchanged when saving fails. / 손상 파일을 거부하고 저장 실패 시 확정 뷰를 그대로 유지한다. */
    public void testChecksumAndWriteFailure() throws Exception {
        File location = File.createTempFile("swp-idb-", ".test");
        Check.isTrue(location.delete(), "test location is available");
        IdbCatalog catalog = new IdbCatalog(location);
        try {
            IdbDatabase database = catalog.database(ORIGIN, "db");
            Transaction schema = database.upgrade(1);
            schema.createStore("s", null, false);
            schema.commit();
            File[] snapshots = location.listFiles();
            Check.isTrue(snapshots != null && snapshots.length == 1, "a clean commit leaves one file");
            RandomAccessFile bad = new RandomAccessFile(snapshots[0], "rw");
            try {
                bad.seek(bad.length() - 1);
                int last = bad.readUnsignedByte();
                bad.seek(bad.length() - 1);
                bad.write(last ^ 1);
            } finally {
                bad.close();
            }
            database.reloadIfIdle();
            Check.equal(0L, database.version(), "a bad checksum resets the stored database");
            Check.isTrue(!snapshots[0].exists() && location.delete(), "the corrupt file was removed");
            Check.isTrue(location.createNewFile(), "a non-directory prevents publishing a replacement");
            Transaction failed = database.upgrade(2);
            failed.createStore("s", null, false);
            try {
                failed.commit();
                throw new AssertionError("Unwritable IndexedDB file commit succeeded");
            } catch (IdbFailure error) {
                Check.equal("UnknownError", error.getName(), "a failed snapshot reports a transaction error");
            }
            Check.equal(0L, database.version(), "an unwritable store did not publish a new version");
        } finally {
            catalog.clear();
            location.delete();
        }
    }
}
