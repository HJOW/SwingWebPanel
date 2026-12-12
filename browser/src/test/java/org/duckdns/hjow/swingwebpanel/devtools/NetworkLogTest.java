package org.duckdns.hjow.swingwebpanel.devtools;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.devtools.NetworkLog.Record;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.HttpCache;
import org.duckdns.hjow.swingwebpanel.net.RequestHeaders;
import org.duckdns.hjow.swingwebpanel.net.RequestObserver;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises the diagnostic log through the public transport route. / 공개 전송 경로에서 진단 기록을 검증한다. */
public final class NetworkLogTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public NetworkLogTest() {
    }

    /** Records redirects, HTTP failures and caching without revealing credential fields. / 리디렉션, HTTP 실패와 캐시를 기록하고 자격 증명을 가린다.
     * @throws Exception if the fixture cannot start / 시험 서버를 시작할 수 없으면 */
    public void testTransportRecordsAndHeaderMasks() throws Exception {
        TestHttpServer server = new TestHttpServer();
        NetworkLog log = new NetworkLog();
        try {
            server.routeFixed("/redirect", new TestHttpServer.Response(302).header("Location", "/document"));
            server.routeFixed("/document", TestHttpServer.Response.html("<p>page</p>").header("Set-Cookie", "private=secret")
                    .header("X-Response", "visible"));
            server.routeFixed("/fresh", TestHttpServer.Response.ok("text/css", "p{}").header("Cache-Control", "max-age=300"));
            server.route("/revalidate", new TestHttpServer.Handler() {
                /** Returns a stale entry and later confirms its validator. / 만료된 저장 항목을 반환하고 이후 검증자를 확인한다.
                 * @param request incoming HTTP request / 수신 HTTP 요청
                 * @return original or revalidation response / 처음 응답 또는 재검증 응답 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    if ("\"origin-v1\"".equals(request.header("If-None-Match"))) {
                        return new TestHttpServer.Response(304).header("ETag", "\"origin-v1\"");
                    }
                    return TestHttpServer.Response.ok("text/plain", "body").header("Cache-Control", "no-cache").header("ETag", "\"origin-v1\"");
                }
            });
            server.routeFixed("/missing", new TestHttpServer.Response(404).text("text/plain", "missing"));
            server.start();

            ResourceFetcher fetcher = new ResourceFetcher(null, FetchLimits.DEFAULT, null);
            fetcher.setCache(new HttpCache());
            fetcher.setRequestObserver(log);
            RequestHeaders headers = new RequestHeaders();
            headers.addAll(Collections.singletonMap("aUtHoRiZaTiOn", "Bearer private-test-auth"));
            headers.addAll(Collections.singletonMap("Cookie", "private=secret"));
            headers.addAll(Collections.singletonMap("X-Request", "visible"));
            ResourceResponse result = fetcher.fetch(new ResourceRequest(server.url("/redirect")).setPurpose(RequestPurpose.DOCUMENT)
                    .setExtraHeaders(headers));
            Check.equal(200, result.getStatus(), "observation preserves redirect handling");
            fetcher.fetch(new ResourceRequest(server.url("/fresh")).setPurpose(RequestPurpose.STYLESHEET));
            fetcher.fetch(new ResourceRequest(server.url("/fresh")).setPurpose(RequestPurpose.STYLESHEET));
            fetcher.fetch(new ResourceRequest(server.url("/revalidate")));
            fetcher.fetch(new ResourceRequest(server.url("/revalidate")));
            fetcher.fetch(new ResourceRequest(server.url("/missing")));
            fetcher.fetch(new ResourceRequest("mailto:user@domain.invalid"));
            List<Record> records = log.snapshot();
            Check.equal(7, records.size(), "one record per logical fetch");
            Record main = records.get(0);
            Check.equal(RequestPurpose.DOCUMENT, main.purpose, "main document purpose");
            Check.equal("GET", main.method, "method");
            Check.equal(server.url("/redirect"), main.url, "request address");
            Check.equal(server.url("/document"), main.result.url, "final address");
            Check.equal(Collections.singletonList(server.url("/redirect")), main.result.redirects, "redirect chain");
            Check.equal("text/html", main.result.mime, "response MIME");
            Check.isTrue(main.result.durationNanos > 0 && main.startedMillis > 0, "start time and duration are measured");
            Check.equal((long) "<p>page</p>".length(), main.result.decodedLength, "decoded length");
            Check.equal("[redacted]", header(main.headers, "Authorization"), "authorization value masked before storage");
            Check.equal("[redacted]", header(main.headers, "Cookie"), "request cookie value masked");
            Check.equal("[redacted]", header(main.result.headers, "Set-Cookie"), "response cookie value masked");
            Check.equal("visible", header(main.headers, "X-Request"), "ordinary request header retained");
            Check.equal("visible", header(main.result.headers, "X-Response"), "ordinary response header retained");
            Check.equal(RequestPurpose.STYLESHEET, records.get(2).purpose, "subresource purpose");
            Check.isTrue(records.get(2).result.cached, "fresh cache hit");
            Check.isTrue(records.get(4).result.revalidated, "cached response revalidated with 304");
            Check.equal(404, records.get(5).result.status, "HTTP failure status");
            Check.equal(FailureKind.BLOCKED_SCHEME, records.get(6).result.failure, "pre-transport policy failure");
            fetcher.setRequestObserver(null);
            ResourceResponse detached = fetcher.fetch(new ResourceRequest(server.url("/document")));
            Check.equal(result.getBodyLength(), detached.getBodyLength(), "detaching the observer leaves the response unchanged");
            Check.equal(7, log.snapshot().size(), "a detached observer stops recording");
        } finally {
            log.close();
            server.stop();
        }
    }

    /** Bounds the model and ignores callbacks after clearing or closing. / 모델을 제한하고 지우거나 닫은 뒤의 콜백을 무시한다. */
    public void testBoundedSnapshotAndLateCompletion() {
        NetworkLog log = new NetworkLog();
        ResourceRequest request = new ResourceRequest("http://user:secret@example.invalid/resource");
        RequestObserver.Exchange oldest = log.begin(request);
        // 첫 요청이 대기 중인 동안 한도를 한 건 넘겨 가장 오래된 기록을 제거한다.
        for (int i = 0; i < 500; i++) {
            log.begin(request);
        }
        oldest.finished(null);
        List<Record> records = log.snapshot();
        Check.equal(500, records.size(), "the oldest pending row is evicted");
        Check.equal(2L, records.get(0).id, "the first retained ID");
        Check.equal("http://example.invalid/resource", records.get(0).url, "embedded user information is omitted");
        RequestObserver.Exchange after = log.begin(request);
        log.clear();
        after.finished(null);
        Check.equal(0, log.snapshot().size(), "clear invalidates pending callbacks");
        Check.equal(500, records.size(), "an earlier snapshot remains unchanged");
        log.close();
        Check.equal(null, log.begin(request), "a closed window never starts another request record");
    }

    /** Ensures a diagnostic callback cannot discard a delivered response. / 진단 콜백이 반환된 응답을 버릴 수 없음을 확인한다. */
    public void testObserverFailurePreservesResponse() {
        ResourceFetcher fetcher = new ResourceFetcher(null, FetchLimits.DEFAULT, null);
        fetcher.setRequestObserver(new RequestObserver() {
            /** Provides a deliberately failing terminal callback. / 일부러 실패하는 완료 콜백을 제공한다.
             * @param request resource being fetched / 가져오는 리소스
             * @return failing exchange / 실패하는 관찰 토큰 */
            public Exchange begin(ResourceRequest request) {
                return new Exchange() {
                    /** Simulates a diagnostic formatting error. / 진단 형식화 오류를 흉내 낸다.
                     * @param response terminal response / 최종 응답 */
                    public void finished(ResourceResponse response) {
                        throw new IllegalStateException("test diagnostic failure");
                    }
                };
            }
        });
        Check.equal(200, fetcher.fetch(new ResourceRequest("about:blank")).getStatus(), "diagnostics cannot abort the load");
    }

    /** Looks up a recorded header regardless of its original casing. / 원본 대소문자와 무관하게 기록 헤더를 찾는다.
     * @param headers possible recorded headers / 기록된 헤더 집합
     * @param name desired header name / 찾는 헤더 이름
     * @return matching header value or null / 일치하는 헤더 값 또는 null */
    private static String header(Map<String, String> headers, String name) {
        // 전송으로 받은 원래 헤더의 대소문자를 그대로 보존하므로 비교 때만 무시한다.
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (name.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }
}
