package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** Origin-partitioned catalog for the IndexedDB database backends. / IndexedDB 데이터베이스 저장 계층을 위한 오리진별 카탈로그. */
public final class IdbCatalog {
    /** Per-origin databases keyed by their case-sensitive names. / 대소문자를 구분한 이름으로 저장하는 오리진별 데이터베이스. */
    private final Map<Origin, Map<String, IdbDatabase>> origins = new HashMap<Origin, Map<String, IdbDatabase>>();
    /** Open and delete queues keyed by origin and database name. / 오리진과 데이터베이스 이름별 열기 및 삭제 큐. */
    private final Map<Origin, Map<String, IdbOpenQueue>> queues = new HashMap<Origin, Map<String, IdbOpenQueue>>();
    /** Process temporary directory, or null for an in-memory catalog. / 프로세스 임시 디렉터리이며 메모리 카탈로그이면 null. */
    private final File directory;

    /** Creates an empty in-memory catalog. / 빈 메모리 카탈로그를 만든다. */
    public IdbCatalog() {
        this(null);
    }

    /** Creates a catalog whose databases use the supplied process-specific directory. / 지정한 프로세스 전용 디렉터리를 사용하는 카탈로그를 만든다. */
    public IdbCatalog(File directory) {
        this.directory = directory;
    }

    /** Returns the request queue shared by realms of this origin. / 이 오리진의 렐름이 공유하는 요청 큐를 반환한다. */
    public synchronized IdbOpenQueue queue(Origin origin, String name) {
        requireOrigin(origin);
        Map<String, IdbOpenQueue> names = queues.get(origin);
        if (names == null) {
            names = new HashMap<String, IdbOpenQueue>();
            queues.put(origin, names);
        }
        IdbOpenQueue queue = names.get(name);
        if (queue == null) {
            queue = new IdbOpenQueue();
            names.put(name, queue);
        }
        return queue;
    }

    /** Deletes the expected backend after its open connections have closed. / 열린 연결이 종료된 뒤 지정한 저장 계층을 삭제한다. */
    public void delete(IdbDatabase database) {
        synchronized (this) {
            Map<String, IdbDatabase> names = origins.get(database.origin());
            if (names == null || names.get(database.name()) != database) {
                throw new IdbFailure("AbortError", "The database was cleared");
            }
            database.removeFile();
            names.remove(database.name());
            if (names.isEmpty()) {
                origins.remove(database.origin());
            }
        }
        database.invalidate();
    }

    /** Gets an existing backend or creates an unversioned backend for an open request. / 기존 저장 계층을 얻거나 열기 요청에 쓸 버전 없는 저장 계층을 만든다. */
    public synchronized IdbDatabase database(Origin origin, String name) {
        requireOrigin(origin);
        Map<String, IdbDatabase> databases = origins.get(origin);
        if (databases == null) {
            databases = new TreeMap<String, IdbDatabase>();
            origins.put(origin, databases);
        }
        IdbDatabase database = databases.get(name);
        if (database == null) {
            database = new IdbDatabase(origin, name, directory == null ? null : new IdbDatabaseFile(directory, origin, name));
            database.reloadIfIdle();
            databases.put(name, database);
        }
        return database;
    }

    /** Gets a backend only if the open request has not been invalidated by clearing the catalog. / 카탈로그 정리로 열기 요청이 무효화되지 않은 경우에만 저장 계층을 구한다. */
    public synchronized IdbDatabase database(Origin origin, String name, IdbOpenQueue queue, IdbOpenQueue.Request request) {
        if (!queue.isActive(request)) {
            throw new IdbFailure("AbortError", "The database request was canceled");
        }
        return database(origin, name);
    }

    /** Lists databases with a committed version, in name order. / 확정한 버전이 있는 데이터베이스를 이름 순서로 반환한다. */
    public synchronized List<IdbDatabase> versioned(Origin origin) {
        requireOrigin(origin);
        List<IdbDatabase> result = new ArrayList<IdbDatabase>();
        Map<String, IdbDatabase> databases = origins.get(origin);
        if (databases != null) {
            for (IdbDatabase database : databases.values()) { // 초기 업그레이드가 확정되기 전 데이터베이스는 목록에 넣지 않는다.
                if (database.version() > 0) {
                    result.add(database);
                }
            }
        }
        return result;
    }

    /** Drops the catalog contents and invalidates old databases and transactions. / 카탈로그를 비우고 이전 데이터베이스와 트랜잭션을 무효화한다. */
    public void clear() {
        List<IdbDatabase> old = new ArrayList<IdbDatabase>();
        synchronized (this) {
            for (Map<String, IdbDatabase> databases : origins.values()) { // 카탈로그에서 분리할 기존 데이터베이스를 모은다.
                old.addAll(databases.values());
            }
            origins.clear();
            for (Map<String, IdbOpenQueue> names : queues.values()) { // 기존 렐름의 열기 요청과 연결을 무효화한다.
                for (IdbOpenQueue queue : names.values()) { // 이 오리진 내의 모든 대기 요청을 중단한다.
                    queue.clear();
                }
            }
            queues.clear();
            for (IdbDatabase database : old) { // 새 데이터베이스가 만들어지기 전에 기존 확정 작업과 파일 쓰기를 모두 차단한다.
                database.invalidate();
            }
            if (directory != null) {
                IdbDatabaseFile.clear(directory);
            }
        }
    }

    /** Rejects storage access without a valid non-opaque origin. / 유효한 비불투명 오리진이 없는 저장소 접근을 거부한다. */
    private static void requireOrigin(Origin origin) {
        if (origin == null || origin.isOpaque()) {
            throw new IdbFailure("SecurityError", "IndexedDB is unavailable to an opaque origin");
        }
    }
}
