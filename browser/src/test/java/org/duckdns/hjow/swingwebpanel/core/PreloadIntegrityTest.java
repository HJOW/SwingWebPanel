package org.duckdns.hjow.swingwebpanel.core;

import java.util.concurrent.atomic.AtomicInteger;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies Subresource Integrity matching through the document preload cache. / 문서 선행 캐시를 거치는 하위 리소스 무결성 일치를 검증한다. */
public class PreloadIntegrityTest {
    /** SHA-256 of hello. / hello 문자열의 SHA-256 다이제스트. */
    private static final String HELLO = "sha256-LPJNul+wow4m6DsqxbninhsWHlwfp0JecwQzYpOLmCQ=";
    /** SHA-256 of world. / world 문자열의 SHA-256 다이제스트. */
    private static final String WORLD = "sha256-SG6kYiTRu0+2gPNPfJrZao8k7Ii+c+qOWmxlJg6cuKc=";
    /** HTTP fixture. / HTTP 시험 환경. */
    private TestHttpServer server;
    /** Current browser component. / 현재 브라우저 컴포넌트. */
    private SwingWebPanel panel;

    /** Creates the suite. / 시험 모음을 만든다. */
    public PreloadIntegrityTest() {
    }

    /** Opens the host and HTTP fixture. / 호스트와 HTTP 시험 환경을 연다.
     * @throws Exception on fixture startup failure / 시험 환경 시작 실패 시 */
    public void setUp() throws Exception {
        panel = WorkerTestSupport.newPanel();
        server = new TestHttpServer();
        server.start();
    }

    /** Releases the browser and server. / 브라우저와 서버를 해제한다. */
    public void tearDown() {
        panel.dispose();
        server.stop();
    }

    /** Checks equivalent recognized sets with a different token order and option spelling.
     * 토큰 순서와 옵션의 표기가 달라도 같은 지원 메타데이터 집합을 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testEquivalentMetadataConsumesHeaderPreload() throws Exception {
        server.routeFixed("/data", response("hello"));
        server.routeFixed("/page", TestHttpServer.Response.html("<script>"
                + "fetch('/data',{integrity:'sha256-AAAA?future " + HELLO + "'}).then(function(r){return r.text();})"
                + ".then(function(v){sessionStorage.setItem('data',v);});</script>")
                .header("Link", "</data>; rel=preload; as=fetch; crossorigin=anonymous; integrity=\"" + HELLO + " sha256-AAAA\""));
        panel.setPage(server.url("/page"));
        Check.equal("hello", WorkerTestSupport.await(panel, "data"), "matching SRI returns preloaded bytes");
        Check.equal(1, server.count("/data"), "ordered metadata changes do not cause another request");
    }

    /** Checks that another declaration's digest leaves the completed preload available for a later match.
     * 다른 선언의 다이제스트가 완료된 선행 응답을 이후 일치 소비에 남기는지 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testMismatchedMetadataFetchesItsOwnResponse() throws Exception {
        final AtomicInteger requests = new AtomicInteger();
        server.route("/data", new TestHttpServer.Handler() {
            /** Returns distinct bodies for the preload and the nonmatching Fetch. / 선행 요청과 일치하지 않는 Fetch에 서로 다른 본문을 준다.
             * @param request observed request / 관측한 요청
             * @return the next text body / 다음 텍스트 본문 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                return response(requests.incrementAndGet() == 1 ? "hello" : "world");
            }
        });
        server.routeFixed("/page", TestHttpServer.Response.html("<link id=l rel=preload as=fetch crossorigin href=/data integrity='" + HELLO + "'>"
                + "<script>document.getElementById('l').addEventListener('load',function(){"
                + "fetch('/data',{integrity:'" + WORLD + "'}).then(function(r){return r.text();}).then(function(v){"
                + "sessionStorage.setItem('different',v);return fetch('/data');}).then(function(r){return r.text();})"
                + ".then(function(v){sessionStorage.setItem('remaining',v);});});</script>"));
        panel.setPage(server.url("/page"));
        Check.equal("world", WorkerTestSupport.await(panel, "different"), "other integrity gets its own matching response");
        Check.equal("hello", WorkerTestSupport.await(panel, "remaining"), "a consumer without metadata can take the original preload");
        Check.equal(2, requests.get(), "only the mismatched consumer needs another request");
    }

    /** Checks that a rejected integrity result is shared even without consumer metadata, and is dropped by clean.
     * 소비자 메타데이터 없이도 무결성 거부 결과를 공유하고 clean 시 제거하는지 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testFailedPreloadRemainsFailedUntilDocumentRetires() throws Exception {
        server.routeFixed("/bad", response("tampered"));
        server.routeFixed("/page", TestHttpServer.Response.html("<link id=l rel=preload as=fetch crossorigin href=/bad integrity='" + HELLO + "'>"
                + "<script>document.getElementById('l').addEventListener('error',function(e){"
                + "sessionStorage.setItem('link',String(e.isTrusted));fetch('/bad').then(function(){sessionStorage.setItem('consumer','wrong');},"
                + "function(e){sessionStorage.setItem('consumer',e.name);});});</script>"));
        server.routeFixed("/fresh", TestHttpServer.Response.html("<script>fetch('/bad').then(function(r){return r.text();}).then(function(v){"
                + "sessionStorage.setItem('fresh',v);});</script>"));
        panel.setPage(server.url("/page"));
        Check.equal("true", WorkerTestSupport.await(panel, "link"), "invalid integrity raises a trusted link error");
        Check.equal("TypeError", WorkerTestSupport.await(panel, "consumer"), "consumer cannot bypass the failed integrity result");
        Check.equal(1, server.count("/bad"), "no fallback network request after failed integrity");
        panel.clean();
        panel.setPage(server.url("/fresh"));
        Check.equal("tampered", WorkerTestSupport.await(panel, "fresh"), "a new document owns independent requests");
        Check.equal(2, server.count("/bad"), "clean removed the old preload outcome");
    }

    /** Creates a no-store body so only document preload reuse is measured. / 문서 선행 재사용만을 측정할 no-store 본문을 만든다.
     * @param text payload / 응답 본문
     * @return HTTP text response / HTTP 텍스트 응답 */
    private static TestHttpServer.Response response(String text) {
        return TestHttpServer.Response.ok("text/plain", text).header("Cache-Control", "no-store");
    }
}
