package org.duckdns.hjow.swingwebpanel.js.worker;

import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies URL and maximum scope restrictions for service worker registration. / Service Worker 등록의 URL 및 최대 스코프 제약을 검증한다. */
public final class ServiceWorkerScopePolicyTest {
    /** Client base URL with a non-root script directory. / 루트와 다른 스크립트 디렉터리를 가진 클라이언트 기준 URL. */
    private static final String BASE = "https://example.test/app/index.html";
    /** Tuple origin of the client. / 클라이언트의 튜플 오리진. */
    private static final Origin ORIGIN = Origin.of(BASE);

    /** Creates the test suite. / 시험 스위트를 만든다. */
    public ServiceWorkerScopePolicyTest() {
    }

    /** Tests resolution, default scoping and parsed response overrides. / URL 해석, 기본 스코프 및 해석한 응답 재정의를 검증한다. */
    public void testScopeAndAllowedHeader() {
        ServiceWorkerScopePolicy initial = ServiceWorkerScopePolicy.resolve(ORIGIN, BASE, "lib/worker.js#entry", null);
        Check.equal("https://example.test/app/lib/worker.js", initial.script, "script resolution discards fragments");
        Check.equal("https://example.test/app/lib/", initial.scope, "scope defaults to the script directory");
        initial.checkResponse(initial.script, null, false);
        Check.isTrue(initial.covers("https://example.test:443/app/lib/next?query#fragment"), "scope matches canonical same-origin URLs");
        Check.isTrue(!initial.covers("https://other.test/app/lib/next"), "another origin cannot match");
        Check.isTrue(!initial.covers("https://example.test/app/library/next"), "directory scope does not match a sibling");
        ServiceWorkerScopePolicy wider = ServiceWorkerScopePolicy.resolve(ORIGIN, BASE, "lib/worker.js", "/app/#ignored");
        wider.checkResponse(wider.script, "../", false);
        try {
            wider.checkResponse(wider.script, null, false);
            throw new AssertionError("Scope widened without an allowing header");
        } catch (ServiceWorkerScopePolicy.Rejection expected) {
            Check.equal("SecurityError", expected.name, "maximum scope violation");
        }
        try {
            wider.checkResponse(wider.script, "https://other.test/", false);
            throw new AssertionError("A foreign response scope was accepted");
        } catch (ServiceWorkerScopePolicy.Rejection expected) {
            Check.equal("SecurityError", expected.name, "maximum scope must be same-origin");
        }
        try {
            wider.checkResponse(wider.script, "/", true);
            throw new AssertionError("A redirected entry was accepted");
        } catch (ServiceWorkerScopePolicy.Rejection expected) {
            Check.equal("SecurityError", expected.name, "script redirects are refused");
        }
    }

    /** Rejects encoded slashes, foreign registrations and non-HTTP schemes before fetching a script. / 스크립트를 가져오기 전에 인코딩한 슬래시, 외부 등록과 HTTP 이외의 스킴을 거부한다. */
    public void testInvalidInputs() {
        reject(ORIGIN, "blob:https://example.test/1", null, "TypeError");
        reject(ORIGIN, "/app/a%2Fb.js", null, "TypeError");
        reject(ORIGIN, "/app/worker.js", "/%5C/", "TypeError");
        reject(ORIGIN, "https://other.test/worker.js", null, "SecurityError");
        reject(ORIGIN, "/app/worker.js", "https://other.test/", "SecurityError");
        reject(Origin.of("http://example.test/app/"), "/app/worker.js", null, "SecurityError");
        ServiceWorkerScopePolicy local = ServiceWorkerScopePolicy.resolve(Origin.of("http://localhost:8080/app"),
                "http://localhost:8080/app", "/worker.js", null);
        Check.isTrue(local.covers("http://localhost:8080/"), "loopback HTTP is a trustworthy registration address");
    }

    /** Verifies that the Service Worker request purpose refuses HTTP redirects at the request layer. / Service Worker 요청 목적이 요청 계층에서 HTTP 리디렉션을 거부하는지 검증한다. */
    public void testScriptNetworkRedirectIsNotFollowed() throws Exception {
        TestHttpServer server = new TestHttpServer();
        try {
            server.routeFixed("/sw.js", new TestHttpServer.Response(302).header("Location", "/redirected.js"));
            server.routeFixed("/redirected.js", TestHttpServer.Response.ok("text/javascript", "self.ready=true;"));
            server.start();
            ResourceFetcher fetcher = new ResourceFetcher(null, FetchLimits.DEFAULT, null);
            String url = server.url("/sw.js");
            ResourceResponse redirected = fetcher.fetch(new ResourceRequest(url).setInitiator(Origin.of(url))
                    .setPurpose(RequestPurpose.SERVICE_WORKER_SCRIPT));
            Check.isTrue(redirected.isError(), "a Service Worker entry cannot follow redirects");
            ResourceResponse classic = fetcher.fetch(new ResourceRequest(url).setInitiator(Origin.of(url)).setPurpose(RequestPurpose.WORKER_SCRIPT));
            Check.equal(server.url("/redirected.js"), classic.getFinalUrl(), "ordinary classic workers retain their redirect behavior");
        } finally {
            server.stop();
        }
    }

    /** Checks the Web API error classification for a rejected registration. / 거부된 등록의 웹 API 오류 분류를 확인한다. */
    private static void reject(Origin origin, String script, String scope, String name) {
        try {
            ServiceWorkerScopePolicy.resolve(origin, BASE, script, scope);
        } catch (ServiceWorkerScopePolicy.Rejection rejected) {
            Check.equal(name, rejected.name, "registration URL error");
            return;
        }
        throw new AssertionError("The invalid registration was accepted");
    }
}
