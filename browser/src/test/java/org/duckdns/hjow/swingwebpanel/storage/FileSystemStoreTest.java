package org.duckdns.hjow.swingwebpanel.storage;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Access;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Entry;
import org.duckdns.hjow.swingwebpanel.testing.Block;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies isolation, path handling and atomic virtual file operations. / 가상 파일의 격리와 경로 해석, 원자적 동작을 검증한다. */
public final class FileSystemStoreTest {
    /** Test origin. / 시험 오리진. */
    private static final Origin ORIGIN = Origin.of("https://first.example/");

    /** Creates a test suite. / 검증 스위트를 만든다. */
    public FileSystemStoreTest() {
    }

    /** Checks the host permission, origin partition and storage types. / 호스트 권한, 오리진 분리 및 저장 유형을 확인한다. */
    public void testPartitions() throws Exception {
        FileSystemStore store = new FileSystemStore();
        final Access first = store.access(ORIGIN);
        expect("SecurityError", new Block() {
            /** Tries to open a volume while disabled. / 비활성 상태에서 볼륨을 열려고 한다. */
            public void run() {
                first.open(FileSystemStore.TEMPORARY, 0);
            }
        });
        store.setEnabled(true);
        Entry temporary = first.open(FileSystemStore.TEMPORARY, 1).getRoot();
        Entry persistent = first.open(FileSystemStore.PERSISTENT, 1).getRoot();
        Entry other = store.access(Origin.of("https://second.example/")).open(FileSystemStore.TEMPORARY, 1).getRoot();
        temporary.lookup("unique", false, true, true).write(0, new byte[] {7});
        Check.isTrue(persistent.list().isEmpty() && other.list().isEmpty(), "an origin or storage type cannot list the other volume's file");
        Check.equal(7, first.open(FileSystemStore.TEMPORARY, 0).getRoot().lookup("unique", false, false, false).read()[0],
                "opening a volume again finds its data");
        final Access opaque = store.access(Origin.opaque());
        expect("SecurityError", new Block() {
            /** Tries to allocate storage for an opaque origin. / 불투명 오리진에 저장공간을 할당하려 시도한다. */
            public void run() {
                opaque.open(FileSystemStore.TEMPORARY, 0);
            }
        });
    }

    /** Verifies path normalization and side-effect-free lookup failures. / 경로 정규화와 부수 효과 없는 조회 실패를 검증한다. */
    public void testPathsAndExclusiveCreation() throws Exception {
        final Entry root = root(newEnabledStore());
        final Entry directory = root.lookup("folder", true, true, true);
        Entry file = directory.lookup("./name", false, true, false);
        Check.same(file, directory.lookup("../folder/name", false, false, false), "a relative path may use dot segments inside the root");
        Check.same(file, root.lookup("/folder/name", false, false, false), "absolute paths start at the volume root");
        Check.equal("/folder/name", file.getFullPath(), "file path");
        Check.same(root, root.getParent(), "the root is its own parent");
        expect("SecurityError", new Block() {
            /** Tries to escape the root. / 루트 밖으로 벗어나려고 한다. */
            public void run() {
                directory.lookup("../../outside", false, true, false);
            }
        });
        expect("NotFoundError", new Block() {
            /** Tries to create a file with an absent parent directory. / 상위 디렉터리가 없는 파일을 만들려고 한다. */
            public void run() {
                root.lookup("missing/name", false, true, false);
            }
        });
        expect("EncodingError", new Block() {
            /** Tries to use a name containing a NUL character. / NUL을 포함한 이름을 쓰려고 한다. */
            public void run() {
                root.lookup("no\0name", false, true, false);
            }
        });
        expect("PathExistsError", new Block() {
            /** Tries to create an existing file exclusively. / 기존 파일을 독점 생성하려고 한다. */
            public void run() {
                directory.lookup("name", false, true, true);
            }
        });
        Check.equal(1, root.list().size(), "failed requests do not create additional directories");
        Check.equal(1, directory.list().size(), "the original file remains alone");
    }

    /** Checks all-or-nothing writes and mutations of bounded trees. / 한도 안에서 쓰기와 트리 변경이 원자적으로 처리되는지 확인한다. */
    public void testWritesAndTreeTransfers() throws Exception {
        final Entry root = root(newEnabledStore());
        final Entry first = root.lookup("first", true, true, false);
        final Entry item = first.lookup("item", false, true, false);
        item.write(1, new byte[] {2, 3});
        item.truncate(2);
        Check.isTrue(Arrays.equals(new byte[] {0, 2}, item.read()), "writes extend with zeroes and truncation clips the data");
        expect("QuotaExceededError", new Block() {
            /** Attempts a write beyond the quota. / 최대 용량을 넘겨 쓰려고 한다. */
            public void run() {
                item.write(FileSystemStore.VOLUME_BYTES, new byte[] {1});
            }
        });
        Check.isTrue(Arrays.equals(new byte[] {0, 2}, item.read()), "the file is unchanged after a rejected write");
        expect("InvalidModificationError", new Block() {
            /** Tries to copy a directory into itself. / 디렉터리를 자기 자신 안에 복사하려 한다. */
            public void run() {
                first.transfer(first, "loop", true);
            }
        });
        Entry copied = first.transfer(root, "copy", true);
        Entry copiedItem = copied.lookup("item", false, false, false);
        item.write(0, new byte[] {5});
        Check.equal(0, copiedItem.read()[0], "the copy keeps its own logical content");
        Entry moved = item.transfer(copied, "item", false);
        Check.equal("/copy/item", moved.getFullPath(), "the replacement occupies the destination path");
        Check.isTrue(first.list().isEmpty(), "the source directory is now empty");
        copied.remove(true);
        final Entry removed = moved;
        expect("NotFoundError", new Block() {
            /** Reads an orphaned handle after recursive removal. / 재귀 제거 뒤 분리된 핸들을 읽는다. */
            public void run() {
                removed.read();
            }
        });
    }

    /** Checks that revocation and clearing affect previously acquired references. / 권한 해제와 초기화가 이미 받은 참조에 적용되는지 확인한다. */
    public void testRevocationAndClear() throws Exception {
        FileSystemStore store = newEnabledStore();
        final Entry old = root(store).lookup("old", false, true, false);
        final Access before = store.access(ORIGIN);
        store.setEnabled(false);
        expect("SecurityError", new Block() {
            /** Tries to write through a previously acquired handle. / 이전에 얻은 핸들로 쓰려고 한다. */
            public void run() {
                old.write(0, new byte[] {1});
            }
        });
        store.setEnabled(true);
        store.clear();
        expect("NotFoundError", new Block() {
            /** Tries to reuse a root access object obtained before clean. / 초기화 전에 받은 루트 접근 객체를 재사용하려고 한다. */
            public void run() {
                before.open(FileSystemStore.TEMPORARY, 0);
            }
        });
        expect("NotFoundError", new Block() {
            /** Tries to read with a stale entry reference. / 이전 항목 참조로 읽으려고 한다. */
            public void run() {
                old.read();
            }
        });
        Check.isTrue(root(store).list().isEmpty(), "clean empties the store and preserves its host setting");
    }

    /** Provides a test store with the host grant on. / 호스트 권한을 켠 시험용 저장소를 제공한다. */
    private static FileSystemStore newEnabledStore() {
        FileSystemStore result = new FileSystemStore();
        result.setEnabled(true);
        return result;
    }

    /** Opens the root for the test origin. / 시험 오리진의 루트를 연다. */
    private static Entry root(FileSystemStore store) {
        return store.access(ORIGIN).open(FileSystemStore.TEMPORARY, 0).getRoot();
    }

    /** Verifies the browser error name of a failing operation. / 실패한 연산의 브라우저 오류 이름을 검증한다. */
    private static void expect(String name, Block action) throws Exception {
        try {
            action.run();
            Check.fail("expected " + name);
        } catch (FileSystemStore.Failure problem) {
            Check.equal(name, problem.getName(), "file system error name");
        }
    }
}
