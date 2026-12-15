package org.duckdns.hjow.swingwebpanel.storage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Origin-private Cache API storage shared by realms of a process. / 한 프로세스의 렐름이 공유하는 오리진 전용 Cache API 저장소. */
public final class CacheStorage {
    /** Maximum number of live caches in the process. / 프로세스에 살아 있을 수 있는 캐시 최대 수. */
    private static final int MAX_CACHES = 256;
    /** Maximum count of stored request and response pairs. / 저장 가능한 요청과 응답 쌍의 최대 수. */
    private static final int MAX_ENTRIES = 4096;
    /** Byte budget including request and response metadata. / 요청 및 응답 메타데이터를 포함한 바이트 예산. */
    public static final long MAX_BYTES = 64L * 1024 * 1024;
    /** Named caches in insertion order per origin. / 오리진마다 삽입 순서로 보관하는 이름 있는 캐시. */
    private final Map<Origin, Map<String, Cache>> origins = new LinkedHashMap<Origin, Map<String, Cache>>();
    /** Live handles, including detached caches removed from their namespace. / 네임스페이스에서 삭제된 캐시를 포함한 살아 있는 핸들. */
    private final Set<Cache> live = Collections.newSetFromMap(new WeakHashMap<Cache, Boolean>());

    /** Creates an empty cache namespace. / 빈 캐시 네임스페이스를 만든다. */
    public CacheStorage() {
    }

    /** Returns an ordered view of the named caches associated with the given origin. / 지정한 오리진의 이름 있는 캐시를 순서대로 반환한다. */
    public synchronized List<String> names(Origin origin) {
        Map<String, Cache> available = origins.get(origin);
        return available == null ? Collections.<String>emptyList() : new ArrayList<String>(available.keySet());
    }

    /** Looks up one cache without creating it. / 생성 없이 캐시를 조회한다. */
    public synchronized Cache find(Origin origin, String name) {
        Map<String, Cache> available = origins.get(origin);
        return available == null ? null : available.get(name);
    }

    /** Opens an existing cache or creates an empty named cache. / 기존 캐시를 열거나 이름 있는 빈 캐시를 만든다. */
    public synchronized Cache open(Origin origin, String name) {
        Cache cache = find(origin, name);
        if (cache != null) {
            return cache;
        }
        if (origin == null || origin.isOpaque()) {
            throw new IllegalArgumentException("Cache storage requires a non-opaque origin");
        }
        if (live.size() >= MAX_CACHES || name.length() > 65536) {
            throw new CacheQuotaException();
        }
        Map<String, Cache> available = origins.get(origin);
        if (available == null) {
            available = new LinkedHashMap<String, Cache>();
            origins.put(origin, available);
        }
        cache = new Cache(this, name);
        available.put(name, cache);
        live.add(cache);
        return cache;
    }

    /** Removes a named cache while retaining any existing open handles. / 열린 핸들은 유지하면서 이름 있는 캐시를 제거한다. */
    public synchronized boolean delete(Origin origin, String name) {
        Map<String, Cache> available = origins.get(origin);
        if (available == null || available.remove(name) == null) {
            return false;
        }
        if (available.isEmpty()) {
            origins.remove(origin);
        }
        return true;
    }

    /** Clears all origins and invalidates handles held before the cleanup. / 모든 오리진을 비우고 이전 핸들을 무효화한다. */
    public synchronized void clear() {
        for (Cache cache : live) { // 이름에서 분리됐더라도 살아 있는 핸들의 데이터와 쓰기 권한을 없앤다.
            cache.entries.clear();
            cache.invalidated = true;
        }
        live.clear();
        origins.clear();
    }

    /** Reports quota exhaustion without referring to script objects. / 스크립트 객체 참조 없이 할당량 초과를 알린다. */
    public static final class CacheQuotaException extends RuntimeException {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;

        /** Creates a quota error for a staged cache operation. / 준비 중인 캐시 연산에 할당량 오류를 만든다. */
        CacheQuotaException() {
            super("The Cache API storage quota was exceeded");
        }
    }

    /** Checks whether a replaced entry list fits alongside other live caches. / 교체할 항목 목록을 다른 살아 있는 캐시와 함께 저장할 수 있는지 검사한다. */
    private void checkQuota(Cache changed, List<Entry> candidate) {
        long bytes = 0;
        int count = 0;
        for (Cache cache : live) { // 같은 프로세스에 속한 살아 있는 캐시에 하나의 상한을 적용한다.
            List<Entry> items = cache == changed ? candidate : cache.entries;
            count += items.size();
            bytes += 2L * cache.name.length();
            for (Entry entry : items) { // 본문과 헤더 및 요청 데이터 사용량을 합산한다.
                bytes += entry.size();
                if (count > MAX_ENTRIES || bytes > MAX_BYTES) {
                    throw new CacheQuotaException();
                }
            }
        }
    }

    /** Query flags controlling URL parameters, method and Vary matching. / URL 매개변수, 메서드, Vary 비교를 제어하는 조회 플래그. */
    public static final class Query {
        /** Ignores the URL query string. / URL 질의 문자열을 무시한다. */
        final boolean ignoreSearch;
        /** Includes a non-GET query request. / GET이 아닌 조회 요청을 포함한다. */
        final boolean ignoreMethod;
        /** Ignores the cached response's Vary header. / 캐시 응답의 Vary 헤더를 무시한다. */
        final boolean ignoreVary;

        /** Records the query flags converted by the caller. / 호출자가 변환한 조회 플래그를 보관한다. */
        public Query(boolean ignoreSearch, boolean ignoreMethod, boolean ignoreVary) {
            this.ignoreSearch = ignoreSearch;
            this.ignoreMethod = ignoreMethod;
            this.ignoreVary = ignoreVary;
        }
    }

    /** Immutable metadata for one cache key or query Request. / 캐시 키 또는 조회 Request 하나의 불변 메타데이터. */
    public static final class Request {
        /** Target URL with its fragment removed. / 프래그먼트를 제거한 대상 URL. */
        public final String url;
        /** Request method. / 요청 메서드. */
        public final String method;
        /** Detached header pairs in Fetch header-list order. / Fetch 헤더 목록 순서의 분리된 헤더 쌍. */
        private final List<String[]> headers;
        /** Referrer, policy, mode, credentials, cache and redirect metadata. / 참조자, 정책, 모드, 자격 증명, 캐시 및 리디렉션 메타데이터. */
        private final String[] attributes;
        /** Keepalive setting for the original request. / 본래 요청의 keepalive 설정. */
        public final boolean keepAlive;

        /** Captures an already validated request without retaining its realm. / 이미 검증된 요청을 그 렐름을 보유하지 않고 기록한다. */
        public Request(String url, String method, List<String[]> headers, String[] attributes, boolean keepAlive) {
            this.url = UrlUtil.stripFragment(url);
            this.method = method;
            this.headers = copyHeaders(headers);
            this.attributes = attributes.clone();
            this.keepAlive = keepAlive;
        }

        /** Copies header pairs for constructing another request in a realm. / 다른 렐름에 요청을 만들 수 있게 헤더 쌍을 복사한다. */
        public List<String[]> headers() {
            return copyHeaders(headers);
        }

        /** Returns the detached request settings. / 분리한 요청 설정을 반환한다. */
        public String[] attributes() {
            return attributes.clone();
        }

        /** Counts allocated request metadata. / 요청 메타데이터의 할당 크기를 센다. */
        long size() {
            long units = url.length() + (long) method.length();
            for (String attribute : attributes) { // 요청 설정의 문자열 길이를 누적한다.
                units += attribute.length();
            }
            return 64 + units * 2 + headerSize(headers);
        }
    }

    /** Immutable snapshot of a consumed Fetch response. / 소비한 Fetch 응답의 불변 스냅샷. */
    public static final class Response {
        /** Response type as exposed by Fetch. / Fetch가 노출하는 응답 종류. */
        public final String type;
        /** Final URL string when exposed by Fetch. / Fetch가 노출하는 경우 최종 URL 문자열. */
        public final String url;
        /** HTTP status code visible to the caller. / 호출자에게 보이는 HTTP 상태 코드. */
        public final int status;
        /** HTTP status reason when exposed. / 노출한 HTTP 상태 사유. */
        public final String statusText;
        /** Whether Fetch followed a redirect. / Fetch가 리디렉션을 따랐는지 여부. */
        public final boolean redirected;
        /** Guard of the response's header list. / 응답 헤더 목록의 보호 모드. */
        public final String guard;
        /** Response headers in Fetch header-list order. / Fetch 헤더 목록 순서의 응답 헤더. */
        private final List<String[]> headers;
        /** Body bytes, or null for a response without a body. / 본문 바이트. 본문이 없으면 null. */
        private final byte[] bytes;
        /** Native network response kept separately from visible opaque fields. / 공개 불투명 필드와 별개로 보관하는 네이티브 네트워크 응답. */
        public final org.duckdns.hjow.swingwebpanel.net.ResourceResponse opaqueSource;

        /** Takes a detached snapshot suitable for use by a different realm. / 다른 렐름에서 쓸 수 있는 분리 스냅샷을 만든다. */
        public Response(String type, String url, int status, String statusText, boolean redirected, String guard,
                List<String[]> headers, byte[] bytes) {
            this(type, url, status, statusText, redirected, guard, headers, bytes, null);
        }

        /** Preserves a filtered response along with its hidden, forwarding-only data. / 필터된 응답과 숨겨진 전달 전용 자료를 보관한다. */
        public Response(String type, String url, int status, String statusText, boolean redirected, String guard,
                List<String[]> headers, byte[] bytes, org.duckdns.hjow.swingwebpanel.net.ResourceResponse opaqueSource) {
            this.type = type;
            this.url = url;
            this.status = status;
            this.statusText = statusText;
            this.redirected = redirected;
            this.guard = guard;
            this.headers = copyHeaders(headers);
            this.bytes = bytes == null ? null : bytes.clone();
            this.opaqueSource = opaqueSource;
        }

        /** Copies response headers for a new Fetch response. / 새 Fetch 응답용으로 응답 헤더를 복사한다. */
        public List<String[]> headers() {
            return copyHeaders(headers);
        }

        /** Copies the bytes for a new, unlocked body. / 아직 잠기지 않은 새 본문의 바이트를 복사한다. */
        public byte[] bytes() {
            return bytes == null ? null : bytes.clone();
        }

        /** Returns the combined Vary header. / 합친 Vary 헤더를 반환한다. */
        public String vary() {
            return header(headers, "vary");
        }

        /** Counts allocated response bytes and metadata. / 응답 바이트와 메타데이터의 할당 크기를 센다. */
        long size() {
            // 숨긴 바이트 수를 할당량 차이로 유추하지 못하도록 불투명한 응답에는 고정 크기를 적용한다.
            return opaqueSource != null ? org.duckdns.hjow.swingwebpanel.net.FetchLimits.DEFAULT_MAX_MEMORY_BYTES
                    : 64 + 2L * (url.length() + statusText.length() + type.length()) + headerSize(headers) + (bytes == null ? 0 : bytes.length);
        }
    }

    /** Stored request and paired response. / 저장한 요청과 대응 응답. */
    public static final class Entry {
        /** Stored request metadata. / 저장한 요청 메타데이터. */
        public final Request request;
        /** Stored response snapshot. / 저장한 응답 스냅샷. */
        public final Response response;

        /** Pairs two detached snapshots. / 분리한 스냅샷 두 개를 짝짓는다. */
        public Entry(Request request, Response response) {
            this.request = request;
            this.response = response;
        }

        /** Counts the bytes associated with this entry. / 항목과 연결된 바이트 수를 센다. */
        public long size() {
            return request.size() + response.size();
        }
    }

    /** One cache handle with serialized queries and writes. / 조회와 쓰기를 직렬화하는 캐시 핸들 하나. */
    public static final class Cache {
        /** Complete match flags for cache puts. / 캐시 기록에서 사용하는 완전 일치 플래그. */
        private static final Query EXACT = new Query(false, false, false);
        /** Storage coordinating atomic operations across realms. / 렐름 사이에서 원자적 연산을 조정하는 저장소. */
        private final CacheStorage owner;
        /** Name charge retained while this cache still has a handle. / 캐시 핸들이 살아 있는 동안 드는 이름 사용량. */
        final String name;
        /** Entries in operation order. / 연산 순서에 따른 항목. */
        private List<Entry> entries = new ArrayList<Entry>();
        /** Whether user-requested storage clearing revoked the handle. / 사용자 요청에 따른 저장소 정리가 핸들을 회수했는지 여부. */
        private boolean invalidated;

        /** Creates a cache with no entries. / 항목이 없는 캐시를 만든다. */
        private Cache(CacheStorage owner, String name) {
            this.owner = owner;
            this.name = name;
        }

        /** Copies all matching entries in insertion order. / 삽입 순서대로 일치하는 항목을 복사한다. */
        public List<Entry> query(Request request, Query options) {
            synchronized (owner) {
                List<Entry> result = new ArrayList<Entry>();
                for (Entry entry : entries) { // 일치 여부를 항목별로 확인한다.
                    if (matches(entry, request, options)) {
                        result.add(entry);
                    }
                }
                return result;
            }
        }

        /** Removes matching entries and reports whether there was a match. / 일치한 항목을 제거하고 일치 항목이 있었는지 반환한다. */
        public boolean delete(Request request, Query options) {
            synchronized (owner) {
                return remove(entries, request, options);
            }
        }

        /** Applies a one-entry put or an atomic addAll batch. / 항목 하나 기록 또는 원자적 addAll 묶음을 적용한다. */
        public void put(List<Entry> entries, boolean batch) {
            synchronized (owner) {
                if (invalidated) {
                    throw new IllegalStateException("The cache was cleared");
                }
                List<Entry> candidate = new ArrayList<Entry>(this.entries);
                List<Entry> appended = new ArrayList<Entry>();
                for (Entry entry : entries) { // 이미 추가할 배치와 겹치면 전체 배치를 거부한다.
                    if (batch) {
                        for (Entry previous : appended) { // 같은 배치에서 앞서 보관한 요청을 확인한다.
                            if (matches(previous, entry.request, EXACT)) {
                                throw new IllegalArgumentException("Duplicate request in Cache.addAll");
                            }
                        }
                    }
                    remove(candidate, entry.request, EXACT);
                    candidate.add(entry);
                    appended.add(entry);
                }
                owner.checkQuota(this, candidate);
                this.entries = candidate;
            }
        }

        /** Removes entries from a staged or committed list. / 준비 또는 확정 목록에서 일치 항목을 제거한다. */
        private static boolean remove(List<Entry> entries, Request query, Query options) {
            boolean removed = false;
            Iterator<Entry> cursor = entries.iterator();
            while (cursor.hasNext()) { // 일치한 항목이 여러 개면 모두 제거한다.
                if (matches(cursor.next(), query, options)) {
                    cursor.remove();
                    removed = true;
                }
            }
            return removed;
        }

        /** Tests the Cache API request method, URL and Vary requirements. / Cache API의 요청 메서드, URL, Vary 조건을 검사한다. */
        private static boolean matches(Entry entry, Request query, Query options) {
            if (query == null) {
                return true;
            }
            if (!options.ignoreMethod && !"GET".equals(query.method)) {
                return false;
            }
            String left = options.ignoreSearch ? withoutSearch(entry.request.url) : entry.request.url;
            String right = options.ignoreSearch ? withoutSearch(query.url) : query.url;
            if (!left.equals(right)) {
                return false;
            }
            String vary = entry.response.vary();
            if (options.ignoreVary || vary == null) {
                return true;
            }
            for (String part : vary.split(",")) { // Vary의 각 헤더에 대해 저장 당시 요청과 조회 요청을 비교한다.
                String key = part.trim();
                String expected = header(entry.request.headers, key);
                String actual = header(query.headers, key);
                if ("*".equals(key) || (expected == null ? actual != null : !expected.equals(actual))) {
                    return false;
                }
            }
            return true;
        }
    }

    /** Removes the query component from an already fragment-free URL. / 이미 프래그먼트가 없는 URL에서 질의 구성요소를 제거한다. */
    private static String withoutSearch(String url) {
        int at = url.indexOf('?');
        return at < 0 ? url : url.substring(0, at);
    }

    /** Detaches every header pair from the realm's mutable Headers object. / 렐름의 변경 가능한 Headers 객체에서 헤더 쌍을 각각 복사한다. */
    private static List<String[]> copyHeaders(List<String[]> headers) {
        List<String[]> copy = new ArrayList<String[]>(headers.size());
        for (String[] pair : headers) { // 값 쌍마다 독립 배열을 만든다.
            copy.add(Arrays.copyOf(pair, 2));
        }
        return copy;
    }

    /** Computes a metadata charge for a header list. / 헤더 목록의 메타데이터 사용량을 계산한다. */
    private static long headerSize(List<String[]> headers) {
        long total = 0;
        for (String[] pair : headers) { // 두 문자열과 항목 오버헤드를 계산한다.
            total += 16 + 2L * (pair[0].length() + (long) pair[1].length());
        }
        return total;
    }

    /** Looks up a combined HTTP header value without preserving mutable header lists. / 변경 가능한 헤더 목록을 보존하지 않고 합친 HTTP 헤더 값을 조회한다. */
    private static String header(List<String[]> headers, String name) {
        StringBuilder combined = null;
        for (String[] pair : headers) { // 같은 이름은 원래 순서대로 쉼표로 이어 붙인다.
            if (name.equalsIgnoreCase(pair[0])) {
                if (combined == null) {
                    combined = new StringBuilder();
                } else {
                    combined.append(", ");
                }
                combined.append(pair[1]);
            }
        }
        return combined == null ? null : combined.toString();
    }
}
