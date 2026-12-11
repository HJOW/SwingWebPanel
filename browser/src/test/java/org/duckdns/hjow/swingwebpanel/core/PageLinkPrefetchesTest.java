package org.duckdns.hjow.swingwebpanel.core;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Checks speculative requests through the real parser, host and HTTP cache. / 실제 파서, 호스트와 HTTP 캐시를 통해 선행 요청을 확인한다. */
public class PageLinkPrefetchesTest {
    /** Current component. / 현재 컴포넌트. */
    private SwingWebPanel panel;
    /** Source and same-origin resource server. / 원본 문서 및 동일 오리진 리소스 서버. */
    private TestHttpServer server;

    /** Creates the suite. / 시험 모음을 만든다. */
    public PageLinkPrefetchesTest() {
    }

    /** Opens a new test component, ready to navigate. / 이동할 수 있는 새 시험 컴포넌트를 연다.
     * @throws Exception if Swing fails / Swing 실패 시 */
    public void setUp() throws Exception {
        panel = WorkerTestSupport.newPanel();
        server = new TestHttpServer();
        server.start();
    }

    /** Releases the component and server. / 컴포넌트와 서버를 해제한다. */
    public void tearDown() {
        panel.dispose();
        server.stop();
    }

    /** Verifies duplicate hints, historic anchor/area hints, and cache reuse during navigation.
     * 중복 힌트, 옛 앵커·영역 힌트와 이동 시 캐시 재사용을 검증한다.
     * @throws Exception if the asynchronous fixture fails / 비동기 시험 실패 시 */
    public void testCacheReuseAndHistoricalDeclarations() throws Exception {
        server.routeFixed("/source", TestHttpServer.Response.html("<!doctype html><title>source</title>"
                + "<link id=l rel='alternate PREFETCH' href='/target#one'><link id=m rel=prefetch href='/target#two'>"
                + "<a rel=prefetch href='/anchor'>Next</a><map name=m1><area rel=prefetch href='/area'></map>"
                + "<script>" + observe("l") + observe("m") + "</script>"));
        server.routeFixed("/target", TestHttpServer.Response.html("<title>warmed page</title>")
                .header("Cache-Control", "max-age=600").header("Vary", "Accept"));
        server.routeFixed("/anchor", TestHttpServer.Response.html("<title>anchor</title>"));
        server.routeFixed("/area", TestHttpServer.Response.html("<title>area</title>"));
        panel.setPage(server.url("/source"));
        Check.equal("load:true", WorkerTestSupport.await(panel, "l"), "first link notification");
        Check.equal("load:true", WorkerTestSupport.await(panel, "m"), "duplicate link notification");
        awaitRequest("/area");
        Check.equal(1, server.count("/anchor"), "anchor prefetches");
        Check.equal(1, server.count("/area"), "area prefetches");
        Check.equal("prefetch", header("/target", "Sec-Purpose"), "prefetch purpose is on the wire");
        Check.equal(1, server.count("/target"), "fragment variants share one fetch");
        panel.setPage(server.url("/target"));
        WorkerTestSupport.awaitPage(panel, server.url("/target"));
        Check.equal("warmed page", panel.getTitle(), "navigation gets the prefetched document");
        Check.equal(1, server.count("/target"), "navigation used matching fresh cache variant");
    }

    /** Confirms Vary on the purpose header prevents replacing a normal navigation response with a prefetch variant.
     * 목적 헤더에 대한 Vary가 탐색 응답을 선행 요청 변형으로 대체하지 않도록 확인한다.
     * @throws Exception if the asynchronous fixture fails / 비동기 시험 실패 시 */
    public void testVarySeparatesPrefetchAndNavigation() throws Exception {
        server.routeFixed("/source", TestHttpServer.Response.html("<link id=v rel=prefetch href=/variant>"
                + "<script>" + observe("v") + "</script>"));
        server.route("/variant", new TestHttpServer.Handler() {
            /** Returns the representation for the purpose on the wire. / 실제 요청 목적에 맞는 표현을 반환한다.
             * @param request observed request / 관측한 요청
             * @return purpose-specific representation / 목적별 표현 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                String title = request.header("Sec-Purpose") == null ? "navigation" : "prefetch";
                return TestHttpServer.Response.html("<title>" + title + "</title>")
                        .header("Cache-Control", "max-age=600").header("Vary", "Sec-Purpose");
            }
        });
        panel.setPage(server.url("/source"));
        Check.equal("load:true", WorkerTestSupport.await(panel, "v"), "speculative representation fetched");
        panel.setPage(server.url("/variant"));
        WorkerTestSupport.awaitPage(panel, server.url("/variant"));
        Check.equal("navigation", panel.getTitle(), "navigation gets its own representation");
        Check.equal(2, server.count("/variant"), "Vary causes a second network request");
    }

    /** Verifies transport failures, CORS rejection and dynamic href changes. / 요청 전송 실패, CORS 거부, 동적 href 변경을 확인한다.
     * @throws Exception if the asynchronous fixture fails / 비동기 시험 실패 시 */
    public void testFailureCorsAndDynamicLink() throws Exception {
        TestHttpServer remote = new TestHttpServer();
        try {
            remote.routeFixed("/cors", TestHttpServer.Response.ok("text/plain", "denied"));
            remote.routeFixed("/approved", TestHttpServer.Response.ok("text/plain", "approved").header("Access-Control-Allow-Origin", "*"));
            remote.start();
            server.routeFixed("/source", TestHttpServer.Response.html("<!doctype html><link id=bad rel=prefetch href=/truncated>"
                    + "<link id=cors rel=prefetch crossorigin href='" + remote.url("/cors") + "'>"
                    + "<script>" + observe("bad") + "var c=document.getElementById('cors');"
                    + "c.addEventListener('error',function(e){sessionStorage.setItem('corsError',String(e.isTrusted));"
                    + "c.href='" + remote.url("/approved") + "';});"
                    + "c.addEventListener('load',function(e){sessionStorage.setItem('cors',e.type+':'+e.isTrusted);});</script>"));
            server.routeFixed("/truncated", TestHttpServer.Response.ok("text/plain", "missing remainder").truncateAt(1));
            panel.setPage(server.url("/source"));
            Check.equal("error:true", WorkerTestSupport.await(panel, "bad"), "truncated HTTP body reports a trusted error");
            Check.equal("load:true", WorkerTestSupport.await(panel, "cors"), "changed href loads after rejection");
            Check.equal("true", WorkerTestSupport.value(panel, "corsError"), "CORS denial dispatches error");
            Check.equal(1, remote.count("/cors"), "denied hint is requested once");
            Check.equal(1, remote.count("/approved"), "changed hint is requested once");
            Check.equal(server.url(""), header(remote, "/approved", "Origin"), "anonymous hint sends origin");
            Check.isNull(header(remote, "/approved", "Cookie"), "anonymous cross-origin hint omits cookies");
        } finally {
            remote.stop();
        }
    }

    /** Verifies that a speculative request does not hold window load and that clean drops pending and cached work.
     * 선행 요청이 window load를 기다리게 하지 않으며 clean이 대기 및 캐시 작업을 삭제하는지 검증한다.
     * @throws Exception if the asynchronous fixture fails / 비동기 시험 실패 시 */
    public void testLoadAndCleanWithPendingRequest() throws Exception {
        final CountDownLatch reached = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        server.routeFixed("/source", TestHttpServer.Response.html("<!doctype html><link rel=prefetch href=/held>"
                + "<link rel=prefetch href=/queued><script>window.addEventListener('load',function(){sessionStorage.setItem('window','ready');});</script>"));
        server.route("/held", new TestHttpServer.Handler() {
            /** Holds the speculative request while the page completes and is cleared. / 페이지 완료와 정리까지 선행 요청을 보류한다.
             * @param request observed request / 관측한 요청
             * @return cacheable response / 캐시할 수 있는 응답 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                if (request.header("Sec-Purpose") != null) {
                    reached.countDown();
                    try {
                        release.await(25, TimeUnit.SECONDS);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
                return TestHttpServer.Response.html("<title>held</title>").header("Cache-Control", "max-age=600");
            }
        });
        try {
            panel.setPage(server.url("/source"));
            Check.isTrue(reached.await(15, TimeUnit.SECONDS), "speculative request reached the server");
            Check.equal("ready", WorkerTestSupport.await(panel, "window"), "window load ignores the held prefetch");
            panel.clean();
            release.countDown();
            panel.setPage(server.url("/held"));
            WorkerTestSupport.awaitPage(panel, server.url("/held"));
            Check.equal(2, server.count("/held"), "clean prevented old response from warming cache");
            Check.equal(0, server.count("/queued"), "expired document never sends next hint");
        } finally {
            release.countDown();
        }
    }

    /** Generates a trusted event observer with a result available to Java. / Java가 조회할 수 있는 결과를 남기는 신뢰 이벤트 관찰자를 만든다.
     * @param id link element ID / 링크 요소 ID
     * @return the script fragment / 스크립트 조각 */
    private static String observe(String id) {
        return "(function(e){function record(v){sessionStorage.setItem('" + id + "',v.type+':'+v.isTrusted);}"
                + "e.addEventListener('load',record);e.addEventListener('error',record);})(document.getElementById('" + id + "'));";
    }

    /** Waits for a resource reached by an old declaration. / 옛 선언이 요청한 리소스가 서버에 닿을 때까지 기다린다.
     * @param path expected request path / 기대 경로
     * @throws InterruptedException if interrupted / 인터럽트되면 */
    private void awaitRequest(String path) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 15000;
        // 직렬로 보낸 힌트 요청이 서버에 도착할 때까지 기다린다.
        while (server.count(path) == 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        Check.equal(1, server.count(path), "expected speculative request " + path);
    }

    /** Reads a recorded header from the source server. / 원본 서버에 기록된 헤더를 읽는다.
     * @param path requested path / 요청 경로
     * @param name header name / 헤더 이름
     * @return value if sent / 보낸 경우 그 값 */
    private String header(String path, String name) {
        return header(server, path, name);
    }

    /** Reads the recorded header for the first request to an address. / 주소의 첫 요청에서 기록한 헤더를 읽는다.
     * @param from recording server / 기록한 서버
     * @param path requested path / 요청 경로
     * @param name header name / 헤더 이름
     * @return value if sent / 보낸 경우 그 값 */
    private static String header(TestHttpServer from, String path, String name) {
        // 기록에서 경로가 일치하는 첫 요청을 찾는다.
        for (TestHttpServer.Request request : from.requests()) {
            if (path.equals(request.path)) {
                return request.header(name);
            }
        }
        return null;
    }
}
