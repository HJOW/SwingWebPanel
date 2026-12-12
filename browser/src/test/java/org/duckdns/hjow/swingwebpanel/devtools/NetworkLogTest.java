package org.duckdns.hjow.swingwebpanel.devtools;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.devtools.NetworkLog.Attempt;
import org.duckdns.hjow.swingwebpanel.devtools.NetworkLog.Record;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.HttpCache;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.RequestDocument;
import org.duckdns.hjow.swingwebpanel.net.RequestHeaders;
import org.duckdns.hjow.swingwebpanel.net.RequestObserver;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;
import org.duckdns.hjow.swingwebpanel.net.ResponseHandler;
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
            Check.equal(2, main.result.attempts.size(), "redirect generates two transport attempts");
            Check.equal(302, main.result.attempts.get(0).status, "recorded redirect status");
            Check.equal("gzip, deflate", header(main.result.attempts.get(0).requestHeaders, "Accept-Encoding"), "the configured transport headers are recorded");
            Check.equal("[redacted]", header(main.result.attempts.get(0).requestHeaders, "Authorization"), "authorization is masked in the per-hop request");
            Check.equal("[redacted]", header(main.result.attempts.get(1).responseHeaders, "Set-Cookie"), "cookies are masked in the per-hop result");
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
            Check.equal(0, records.get(2).result.attempts.size(), "a cache hit does not send a request");
            Check.isTrue(records.get(4).result.revalidated, "cached response revalidated with 304");
            Attempt revalidate = records.get(4).result.attempts.get(0);
            Check.equal(304, revalidate.status, "conditional transport status");
            Check.equal("\"origin-v1\"", header(revalidate.requestHeaders, "If-None-Match"), "the actual validator is observed");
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

    /** Separates compressed payload counts, cancellation and blocked requests. / 압축 전송 바이트와 취소 및 차단 요청을 구분한다.
     * @throws Exception if the fixture cannot start / 시험 서버를 시작할 수 없으면 */
    public void testCompressedPayloadAndBlockedRequests() throws Exception {
        TestHttpServer server = new TestHttpServer();
        NetworkLog log = new NetworkLog();
        try {
            byte[] text = new byte[4096];
            java.util.Arrays.fill(text, (byte) 'a');
            server.routeFixed("/encoded.txt", new TestHttpServer.Response(200).bytes("text/plain", text).gzip());
            server.start();
            ResourceFetcher fetcher = new ResourceFetcher(null, FetchLimits.DEFAULT, null);
            fetcher.setRequestObserver(log);
            String address = server.url("/encoded.txt");
            ResourceResponse delivered = fetcher.fetch(new ResourceRequest(address));
            CancelToken cancelled = new CancelToken();
            cancelled.cancel();
            fetcher.fetch(new ResourceRequest(address).setCancelToken(cancelled));
            ContentSecurityPolicy block = ContentSecurityPolicy.parse(Collections.singletonList("default-src 'none'"), server.url("/"));
            fetcher.fetch(new ResourceRequest(address).setPurpose(RequestPurpose.IMAGE).setContentSecurityPolicy(block));
            List<Record> records = log.snapshot();
            Attempt transfer = records.get(0).result.attempts.get(0);
            Check.equal((long) text.length, delivered.getBodyLength(), "the observed response still contains the decoded body");
            Check.equal((long) text.length, transfer.decoded, "decoded count");
            Check.equal(delivered.getDeclaredLength(), transfer.transferred, "payload count matches the compressed bytes sent");
            Check.isTrue(transfer.transferred > 0 && transfer.transferred < transfer.decoded, "gzip changed the payload size");
            Check.equal(FailureKind.CANCELLED, records.get(1).result.failure, "cancelled before sending");
            Check.equal(FailureKind.BLOCKED_CONTENT_SECURITY_POLICY, records.get(2).result.failure, "CSP failure is distinct from cancellation");
            Check.equal(0, records.get(1).result.attempts.size(), "no network attempt on early cancellation");
            Check.equal(0, records.get(2).result.attempts.size(), "no network attempt on CSP failure");
            Check.equal(1, server.count("/encoded.txt"), "only the legitimate fetch reached the server");
        } finally {
            log.close();
            server.stop();
        }
    }

    /** Records 103 and preflight heads without consuming the final response. / 최종 응답을 소비하지 않고 103과 사전 요청 헤더를 기록한다.
     * @throws Exception if the fixture cannot start / 시험 서버를 시작할 수 없으면 */
    public void testInformationalAndCorsPreflightResponses() throws Exception {
        TestHttpServer server = new TestHttpServer();
        NetworkLog log = new NetworkLog();
        try {
            server.route("/hints", new TestHttpServer.Handler() {
                /** Sends an interim preload hint before the final body. / 최종 본문 전에 선행 요청 정보를 보낸다.
                 * @param request incoming HTTP request / 수신 HTTP 요청
                 * @return final HTML response / 최종 HTML 응답
                 * @throws Exception if sending the hint fails / 정보 응답을 보내지 못하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </style.css>; rel=preload; as=style", "Set-Cookie: private=value");
                    return TestHttpServer.Response.html("<p>final</p>");
                }
            });
            final String origin = "http://origin.invalid";
            server.route("/cors", new TestHttpServer.Handler() {
                /** Accepts a cross-origin PUT after its preflight. / 사전 요청 뒤의 교차 오리진 PUT을 허용한다.
                 * @param request incoming HTTP request / 수신 HTTP 요청
                 * @return CORS response / CORS 응답 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    if ("OPTIONS".equals(request.method)) {
                        return new TestHttpServer.Response(204).header("Access-Control-Allow-Origin", origin)
                                .header("Access-Control-Allow-Methods", "PUT");
                    }
                    return TestHttpServer.Response.ok("text/plain", "allowed").header("Access-Control-Allow-Origin", origin);
                }
            });
            server.start();
            ResourceFetcher fetcher = new ResourceFetcher(null, FetchLimits.DEFAULT, null);
            fetcher.setRequestObserver(log);
            final List<ResourceResponse> hints = new java.util.ArrayList<ResourceResponse>();
            ResourceResponse main = fetcher.fetch(new ResourceRequest(server.url("/hints")).setPurpose(RequestPurpose.DOCUMENT),
                    new ResponseHandler.EarlyHintsObserver() {
                        /** Receives the original hint along the existing observer path. / 기존 관찰 경로로 원래의 정보 응답을 받는다.
                         * @param head interim headers / 정보 응답 헤더 */
                        public void onEarlyHints(ResourceResponse head) {
                            hints.add(head);
                        }

                        /** Accepts an origin change notification. / 오리진 변경 알림을 받는다. */
                        public void onEarlyHintsOriginChanged() {
                        }

                        /** Uses the ordinary buffered response body. / 일반 메모리 응답 본문을 사용한다.
                         * @param head final response head / 최종 응답 헤더
                         * @return null for buffered input / 메모리에 받기 위한 null */
                        public OutputStream onResponse(ResourceResponse head) {
                            return null;
                        }
                    });
            Check.equal(200, main.getStatus(), "final navigation status");
            Check.equal(1, hints.size(), "the existing hint handler still received the 103");
            Record navigation = log.snapshot().get(0);
            Check.equal(2, navigation.result.attempts.size(), "interim and final responses are recorded separately");
            Attempt interim = navigation.result.attempts.get(0);
            Check.equal(103, interim.status, "informational status");
            Check.contains(header(interim.responseHeaders, "Link"), "style.css", "interim response preserves its Link");
            Check.equal("[redacted]", header(interim.responseHeaders, "Set-Cookie"), "interim cookies are masked");
            Check.equal(200, navigation.result.attempts.get(1).status, "final response remains separate");

            ResourceResponse allowed = fetcher.fetch(new ResourceRequest(server.url("/cors")).setPurpose(RequestPurpose.XHR).setMethod("PUT")
                    .setInitiator(Origin.of(origin)).setSendCredentials(false));
            Check.equal(200, allowed.getStatus(), "preflight permits the real request");
            Record cors = log.snapshot().get(1);
            Check.equal(2, cors.result.attempts.size(), "both preflight and actual request are captured");
            Attempt preflight = cors.result.attempts.get(0);
            Check.equal("OPTIONS", preflight.method, "preflight method recorded");
            Check.equal(204, preflight.status, "preflight status recorded");
            Check.equal("PUT", header(preflight.requestHeaders, "Access-Control-Request-Method"), "observed requested method");
            Check.equal("PUT", cors.result.attempts.get(1).method, "real method follows allowed preflight");
        } finally {
            log.close();
            server.stop();
        }
    }

    /** Keeps bounded text previews for memory, stream and cache transfers. / 메모리·스트림·캐시 전송의 텍스트 미리보기를 제한해 보관한다.
     * @throws Exception if the fixture or decoding fails / 시험이나 디코딩이 실패하면 */
    public void testTextPreviewBoundsAndStreamDelivery() throws Exception {
        TestHttpServer server = new TestHttpServer();
        NetworkLog log = new NetworkLog();
        try {
            byte[] content = new byte[128 * 1024];
            Arrays.fill(content, (byte) 'x');
            byte[] prefix = "한글 원문\n".getBytes("UTF-8");
            System.arraycopy(prefix, 0, content, 0, prefix.length);
            server.routeFixed("/stream.txt", new TestHttpServer.Response(200).bytes("text/plain; charset=UTF-8", content).gzip());
            server.routeFixed("/cache.txt", new TestHttpServer.Response(200).bytes("text/plain; charset=UTF-8", content)
                    .header("Cache-Control", "max-age=300"));
            server.routeFixed("/binary", new TestHttpServer.Response(200).bytes("application/octet-stream", content));
            server.start();
            ResourceFetcher fetcher = new ResourceFetcher(null, FetchLimits.DEFAULT, null);
            fetcher.setCache(new HttpCache());
            fetcher.setRequestObserver(log);
            final ByteArrayOutputStream saved = new ByteArrayOutputStream();
            ResponseHandler sink = new ResponseHandler() {
                /** Receives every decoded byte for the user of the response. / 응답 사용자가 사용할 디코딩 바이트를 전부 받는다.
                 * @param head received headers / 받은 헤더
                 * @return byte sink / 바이트 수신기 */
                public OutputStream onResponse(ResourceResponse head) {
                    return saved;
                }
            };
            fetcher.fetch(new ResourceRequest(server.url("/stream.txt")), sink);
            Check.isTrue(Arrays.equals(content, saved.toByteArray()), "the streamed preview does not shorten or alter the real transfer");
            checkPreview(log.preview(log.snapshot().get(0).id));
            String cached = server.url("/cache.txt");
            fetcher.fetch(new ResourceRequest(cached));
            checkPreview(log.preview(log.snapshot().get(1).id));
            saved.reset();
            fetcher.fetch(new ResourceRequest(cached), sink);
            Check.isTrue(Arrays.equals(content, saved.toByteArray()), "cached content arrives whole through the streamed sink");
            checkPreview(log.preview(log.snapshot().get(2).id));
            fetcher.fetch(new ResourceRequest(server.url("/binary")));
            Check.equal(null, log.preview(log.snapshot().get(3).id), "binary content has metadata only");
            // 캐시 요청으로 큰 미리보기를 더 만들어 전체 바이트 한도를 넘긴다.
            for (int i = 0; i < 130; i++) {
                fetcher.fetch(new ResourceRequest(cached));
            }
            List<Record> records = log.snapshot();
            Check.equal(134, records.size(), "body eviction does not delete header records");
            Check.equal(null, log.preview(records.get(0).id), "old preview is evicted at the global budget");
            checkPreview(log.preview(records.get(records.size() - 1).id));
            Check.equal(1, server.count("/cache.txt"), "diagnostics did not bypass the cache");
            log.clear();
            Check.equal(null, log.preview(records.get(records.size() - 1).id), "clear frees the retained body");
        } finally {
            log.close();
            server.stop();
        }
    }

    /** Retains original source by navigation with independent file and body limits. / 탐색별 원문을 독립된 파일 및 본문 한도로 보관한다.
     * @throws Exception if decoding or the fixture fails / 디코딩이나 시험이 실패하면 */
    public void testSourceArchiveScopeAndLimits() throws Exception {
        TestHttpServer server = new TestHttpServer();
        NetworkLog log = new NetworkLog();
        try {
            byte[] css = new byte[1024 * 1024 + 1];
            Arrays.fill(css, (byte) ' ');
            byte[] code = "@charset \"UTF-8\"; /*한글*/".getBytes("UTF-8");
            System.arraycopy(code, 0, css, 0, code.length);
            server.routeFixed("/page", TestHttpServer.Response.html("<p id='before'>original</p>"));
            server.routeFixed("/style.css", new TestHttpServer.Response(200).bytes("text/css", css));
            server.routeFixed("/script/*", TestHttpServer.Response.ok("text/javascript", "/* original script */"));
            server.routeFixed("/text", TestHttpServer.Response.ok("text/plain", "XHR preview only"));
            server.start();
            ResourceFetcher fetcher = new ResourceFetcher(null, FetchLimits.DEFAULT, null);
            fetcher.setRequestObserver(log);
            RequestDocument page = new RequestDocument(1, 0, 0, server.url("/page"));
            fetcher.fetch(new ResourceRequest(page.url).setPurpose(RequestPurpose.DOCUMENT).setRequestDocument(page));
            fetcher.fetch(new ResourceRequest(server.url("/style.css")).setPurpose(RequestPurpose.STYLESHEET).setRequestDocument(page));
            fetcher.fetch(new ResourceRequest(server.url("/text")).setPurpose(RequestPurpose.XHR).setRequestDocument(page));
            Check.equal(2, log.sources().size(), "only document and stylesheet go to Sources");
            Check.equal("<p id='before'>original</p>", log.sources().get(0).source.getText(), "received document is retained verbatim");
            TextBody style = log.sources().get(1).source;
            Check.equal(1024 * 1024, style.size(), "a source may be larger than the Network preview");
            Check.isTrue(style.truncated, "oversized source is marked as incomplete");
            Check.isTrue(style.getText().startsWith("@charset \"UTF-8\"; /*한글*/"), "CSS charset declaration is applied");
            log.clearRequests();
            Check.equal(2, log.sources().size(), "clearing Network retains the Sources files");
            log.setSourceNavigation(2);
            Check.equal(0, log.sources().size(), "new navigation clears old source files");
            fetcher.fetch(new ResourceRequest(server.url("/style.css")).setPurpose(RequestPurpose.STYLESHEET).setRequestDocument(page));
            Check.equal(0, log.sources().size(), "old frame and document results are not archived in the new scope");
            RequestDocument current = new RequestDocument(2, 0, 0, server.url("/page"));
            // 같은 요청 정책으로 고유 주소를 129개 읽어 원문 보관 개수 한도를 검증한다.
            for (int i = 0; i < 129; i++) {
                fetcher.fetch(new ResourceRequest(server.url("/script/" + i)).setPurpose(RequestPurpose.SCRIPT).setRequestDocument(current));
            }
            List<SourceArchive.Entry> latest = log.sources();
            Check.equal(128, latest.size(), "the archive retains at most 128 files");
            Check.equal(server.url("/script/1"), latest.get(0).url, "the oldest source is evicted");
            log.close();
            Check.equal(0, log.sources().size(), "closing the tools clears source bytes");
        } finally {
            log.close();
            server.stop();
        }
    }

    /** Checks the Unicode prefix and the per-request byte limit. / 유니코드 앞부분과 요청당 바이트 한도를 확인한다.
     * @param body retained preview / 보관한 미리보기 */
    private static void checkPreview(TextBody body) {
        Check.notNull(body, "the text preview is available");
        Check.equal(64 * 1024, body.size(), "preview byte limit");
        Check.isTrue(body.truncated, "preview records that content was omitted");
        Check.isTrue(body.getText().startsWith("한글 원문\n"), "declared UTF-8 text is decoded for display");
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
