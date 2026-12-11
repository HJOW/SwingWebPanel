package org.duckdns.hjow.swingwebpanel.core;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.duckdns.hjow.swingwebpanel.js.host.web.SubresourceIntegrity;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Bounded document-local cache for matching preload responses, including failures.
 * 일치하는 선행 응답을 실패까지 포함해 보관하는 크기 제한 문서별 캐시. */
final class PagePreloadCache {
    /** Receives the completed response so the caller can check its fetch mode. / 호출자가 가져오기 모드를 검사할 수 있도록 완료 응답을 받는다. */
    interface Completion {
        /** Receives the response or an unexpected transport exception as null. / 응답 또는 예기치 않은 전송 예외를 뜻하는 null을 받는다.
         * @param response final response or null / 최종 응답 또는 null */
        void complete(ResourceResponse response);
    }
    /** Maximum number of unconsumed preload keys. / 소비하지 않은 선행 요청 키의 최대 수. */
    private static final int MAX_ENTRIES = 128;
    /** Maximum total size of retained response bodies. / 보관한 응답 본문의 총 크기 한도. */
    private static final long MAX_BYTES = 32L * 1024 * 1024;
    /** Worker pool used by the page resources. / 페이지 리소스의 작업자 풀. */
    private final Executor workers;
    /** Reserved preload tasks guarded by this cache. / 이 캐시로 보호하는 예약 선행 작업. */
    private final Map<String, Fetch> tasks = new LinkedHashMap<String, Fetch>();
    /** Number of bytes stored in the pending consumption map. / 소비 대기 맵에 보관한 바이트 수. */
    private long retainedBytes;
    /** Whether the page has retired. / 페이지의 폐기 여부. */
    private boolean closed;

    /** Creates an empty, inactive preload cache for one document. / 문서 하나의 비어 있는 선행 캐시를 만든다.
     * @param workers component worker pool / 컴포넌트 작업자 풀 */
    PagePreloadCache(Executor workers) {
        this.workers = workers;
    }

    /** Builds the Fetch preload key, shared by consumers with different integrity metadata. / 무결성 메타데이터가 다른 소비자가 공유하는 Fetch 선행 요청 키를 만든다.
     * @param request document subresource request / 문서 하위 리소스 요청
     * @return normalized URL, destination, request mode and credentials key / 정규화 URL, 목적, 요청 모드, 자격 증명 키 */
    private static String key(ResourceRequest request) {
        // 모듈과 CORS 일반 스크립트는 Fetch의 script 목적을 공유한다. 모듈 고유 MIME·실행 규칙은 실제 소비자가 적용한다.
        RequestPurpose purpose = request.getPurpose() == RequestPurpose.MODULE ? RequestPurpose.SCRIPT_CORS : request.getPurpose();
        return purpose + " " + request.isSendCredentials() + " " + request.isSameOriginCredentialsOnly() + " "
                + UrlUtil.stripFragment(request.getUrl());
    }

    /** Distinguishes declarations that share the Fetch key but specify different integrity sets.
     * 같은 Fetch 키에 다른 무결성 집합을 지정한 선언을 구분한다.
     * @param request declarative preload request / 선언 선행 요청
     * @return declaration key / 선언 키 */
    static String declarationKey(ResourceRequest request) {
        return key(request) + "\n" + SubresourceIntegrity.parse(request.getIntegrity()).identifier();
    }

    /** Reserves and starts a preload. / 선행 요청을 예약하고 시작한다.
     * @param request owner-cancelled resource request / 소유 문서가 취소할 수 있는 리소스 요청
     * @param fetch checked resource transport / 리소스 검사 및 전송
     * @param waiter reports arrival without touching the DOM / DOM 접근 없이 도착을 알릴 대상
     * @return true if a task was submitted / 작업이 제출되었으면 true */
    synchronized boolean start(ResourceRequest request, Callable<ResourceResponse> fetch, Completion waiter) {
        String key = key(request);
        Fetch previous = tasks.get(key);
        if (closed || (previous == null && tasks.size() >= MAX_ENTRIES)) {
            return false;
        }
        Fetch task = new Fetch(key, SubresourceIntegrity.parse(request.getIntegrity()), fetch, waiter);
        // 같은 Fetch 키의 뒤 선언은 무결성 데이터가 달라도 캐시에 남는 항목을 교체한다.
        tasks.put(key, task);
        if (previous != null) {
            retainedBytes -= previous.retained;
        }
        try {
            workers.execute(task);
            return true;
        } catch (RejectedExecutionException full) {
            if (previous == null) {
                tasks.remove(key);
            } else {
                tasks.put(key, previous);
                retainedBytes += previous.retained;
            }
            return false;
        }
    }

    /** Retrieves a matching preload once, allowing a consumer worker to run a task still in the queue.
     * 일치하는 선행 응답을 한 번 소비한다. 작업이 큐에 있으면 소비 작업자가 직접 실행할 수 있다.
     * @param request current resource request / 현재 리소스 요청
     * @param startPending whether a caller on the resource pool must start a queued producer / 리소스 풀의 호출자가 큐의 선행 작업을 시작해야 하는지 여부
     * @return matched response or null if absent / 일치한 응답. 없으면 null
     * @throws IOException if the asynchronous request was interrupted or failed unexpectedly / 비동기 요청이 인터럽트되거나 예기치 않게 실패하면 */
    ResourceResponse consume(ResourceRequest request, boolean startPending) throws IOException {
        Fetch task;
        synchronized (this) {
            String key = key(request);
            task = tasks.get(key);
            if (task != null && SubresourceIntegrity.parse(request.getIntegrity()).permitsPreload(task.integrity)) {
                tasks.remove(key);
                retainedBytes -= task.retained;
            } else {
                task = null;
            }
        }
        if (task == null) {
            return null;
        }
        request.getCancelToken().throwIfCancelled();
        if (startPending) {
            // 같은 리소스 풀에서 기다리는 작업자들은 큐 앞의 선행 요청을 직접 시작해 교착을 피한다.
            task.run();
        }
        return task.response(request.getCancelToken());
    }

    /** Releases retained state. The page's token cancels network work. / 보관 상태를 해제한다. 페이지 토큰은 네트워크 작업을 취소한다. */
    synchronized void close() {
        closed = true;
        tasks.clear();
        retainedBytes = 0;
    }

    /** Keeps successful bodies within the retained byte budget. / 성공한 본문을 보관 바이트 제한 안에 둔다.
     * @param task completed request / 완료된 요청
     * @param response final response / 최종 응답 */
    private synchronized void retain(Fetch task, ResourceResponse response) {
        if (tasks.get(task.key) != task) {
            return;
        }
        int size = response.getBody().length;
        // 큰 본문은 진행 중인 소비에 전달할 수 있지만 남은 캐시 용량 이상은 보관하지 않는다.
        if (size > MAX_BYTES - retainedBytes) {
            tasks.remove(task.key);
        } else {
            task.retained = size;
            retainedBytes += size;
        }
    }

    /** A single fetch that can be claimed by a worker or by its first consumer. / 작업자 또는 첫 소비자가 실행할 수 있는 단일 선행 요청. */
    private final class Fetch extends FutureTask<ResourceResponse> {
        /** Matching cache key. / 일치 캐시 키. */
        final String key;
        /** Integrity metadata supplied by the declaration. / 선언이 지정한 무결성 메타데이터. */
        final SubresourceIntegrity integrity;
        /** Reserved bytes, guarded by the outer cache. / 바깥 캐시로 보호하는 예약 바이트. */
        int retained;
        /** Callback on a resource or consumer worker. / 리소스 또는 소비 작업자의 콜백. */
        private final Completion waiter;

        /** Configures a task with the usual transport. / 일반 전송 방식으로 작업을 구성한다.
         * @param key matching cache key / 일치 캐시 키
         * @param integrity declared integrity metadata / 선언한 무결성 메타데이터
         * @param fetch checked resource transport / 리소스 검사 및 전송
         * @param waiter completion callback / 완료 콜백 */
        Fetch(String key, SubresourceIntegrity integrity, Callable<ResourceResponse> fetch, Completion waiter) {
            super(fetch);
            this.key = key;
            this.integrity = integrity;
            this.waiter = waiter;
        }

        /** Accounts for the retained result and reports completion. / 보관 결과의 용량을 기록하고 완료를 알린다. */
        protected void done() {
            ResourceResponse result = null;
            try {
                result = response(null);
                retain(this, result);
            } catch (IOException failed) {
                // 전송 자체가 예외로 끝나면 실패 상태는 후속 소비에도 남는다.
            } finally {
                waiter.complete(result);
            }
        }

        /** Reads the shared terminal value and preserves interruptions. / 공유 최종 값을 읽고 인터럽트 표시를 보존한다.
         * @param consumer independent consumer cancellation, or null for an already completed task / 독립 소비 취소. 완료 작업이면 null
         * @return the resource response / 리소스 응답
         * @throws IOException if interrupted or the task threw / 인터럽트나 작업 예외가 있으면 */
        ResourceResponse response(CancelToken consumer) throws IOException {
            try {
                if (consumer == null) {
                    return get();
                }
                // 소비자가 기다리기를 그만두어도 문서의 선행 가져오기는 그대로 끝날 수 있다.
                for (;;) {
                    consumer.throwIfCancelled();
                    try {
                        return get(100, TimeUnit.MILLISECONDS);
                    } catch (TimeoutException waiting) {
                        continue;
                    }
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException("Preload interrupted");
            } catch (ExecutionException failed) {
                throw new IOException("Preload failed", failed.getCause());
            }
        }
    }
}
