package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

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

    /** Creates an empty in-memory catalog. / 빈 메모리 카탈로그를 만든다. */
    public IdbCatalog() {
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
            database = new IdbDatabase(origin, name);
            databases.put(name, database);
        }
        return database;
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
            queues.clear();
        }
        for (IdbDatabase database : old) { // 호출자 작업 통지를 카탈로그 잠금 밖으로 보낸다.
            database.invalidate();
        }
    }

    /** Rejects storage access without a valid non-opaque origin. / 유효한 비불투명 오리진이 없는 저장소 접근을 거부한다. */
    private static void requireOrigin(Origin origin) {
        if (origin == null || origin.isOpaque()) {
            throw new IdbFailure("SecurityError", "IndexedDB is unavailable to an opaque origin");
        }
    }
}
