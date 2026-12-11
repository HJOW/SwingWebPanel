package org.duckdns.hjow.swingwebpanel.core;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies that document scripts consume matching preloads without evaluating the hints.
 * 문서 스크립트가 일치하는 선행 응답을 소비하고 힌트 자체는 실행하지 않는지 검증한다. */
public class PageScriptPreloadTest {
    /** Component of the current case. / 현재 사례의 컴포넌트. */
    private SwingWebPanel panel;
    /** Main document server. / 주 문서 서버. */
    private TestHttpServer server;

    /** Creates the suite. / 시험 모음을 만든다. */
    public PageScriptPreloadTest() {
    }

    /** Starts an isolated component and source server. / 독립 컴포넌트와 원본 서버를 시작한다.
     * @throws Exception if the host or server cannot start / 호스트나 서버가 시작하지 못하면 */
    public void setUp() throws Exception {
        server = new TestHttpServer();
        server.start();
        panel = WorkerTestSupport.newPanel();
    }

    /** Releases the browser and fixture. / 브라우저와 시험 자료를 해제한다. */
    public void tearDown() {
        panel.dispose();
        server.stop();
    }

    /** Checks that a parser-blocking consumer joins a pending classic script preload. / 파서를 막는 일반 스크립트 소비자가 진행 중인 선행 요청에 합류하는지 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testParserClassicConsumesPendingResponse() throws Exception {
        final CountDownLatch reached = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        server.route("/classic.js", new TestHttpServer.Handler() {
            /** Defers the response until the test observes parser ordering. / 파서 순서를 확인할 때까지 응답을 지연한다.
             * @param request observed request / 관측한 요청
             * @return response that counts execution / 실행을 세는 응답
             * @throws Exception if interrupted / 인터럽트되면 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                reached.countDown();
                release.await(20, TimeUnit.SECONDS);
                return script("sessionStorage.setItem('classic',Number(sessionStorage.getItem('classic')||0)+1);");
            }
        });
        server.routeFixed("/page", TestHttpServer.Response.html("<link rel=preload as=script type='application/javascript' href=/classic.js>"
                + "<script>sessionStorage.setItem('parsed','early');</script><script src=/classic.js></script>"
                + "<script>sessionStorage.setItem('parsed','done');</script>"));
        try {
            panel.setPage(server.url("/page"));
            Check.isTrue(reached.await(15, TimeUnit.SECONDS), "network reached preloaded script");
            Check.equal("early", WorkerTestSupport.await(panel, "parsed"), "earlier script ran ahead of held bytes");
            Check.isNull(WorkerTestSupport.value(panel, "classic"), "held preload did not execute");
            release.countDown();
            WorkerTestSupport.awaitPage(panel, server.url("/page"));
            Check.equal("done", WorkerTestSupport.value(panel, "parsed"), "parser resumed after script execution");
            Check.equal("1", WorkerTestSupport.value(panel, "classic"), "only the script element executes the response");
            Check.equal(1, server.count("/classic.js"), "no-store response is consumed without a second fetch");
        } finally {
            release.countDown();
        }
    }

    /** Checks deferred execution and the CORS script mode of an anonymous preload. / 실행 지연과 익명 선행 요청의 스크립트 CORS 모드를 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testAnonymousClassicPreloadRunsOnlyAfterScriptInsertion() throws Exception {
        TestHttpServer remote = new TestHttpServer();
        try {
            remote.routeFixed("/good.js", script("sessionStorage.setItem('execution','ran');").header("Access-Control-Allow-Origin", "*"));
            remote.start();
            String src = remote.url("/good.js");
            server.routeFixed("/page", TestHttpServer.Response.html("<link id=l rel=preload as=script crossorigin href='" + src + "'>"
                    + "<link rel=preload as=script href=/not-script type='text/css'>"
                    + "<script>document.getElementById('l').addEventListener('load',function(e){"
                    + "sessionStorage.setItem('preload',[e.isTrusted,sessionStorage.getItem('execution')].join('|'));"
                    + "var s=document.createElement('script');s.crossOrigin='anonymous';s.src='" + src + "';document.head.appendChild(s);});</script>"));
            panel.setPage(server.url("/page"));
            Check.equal("true|", WorkerTestSupport.await(panel, "preload"), "preload completion never executed the script");
            Check.equal("ran", WorkerTestSupport.await(panel, "execution"), "actual script runs using the preload");
            Check.equal(1, remote.count("/good.js"), "matching anonymous script uses one request");
            Check.notNull(remote.last("/good.js").header("Origin"), "anonymous request carries Origin");
            Check.equal(0, server.count("/not-script"), "unsupported script type is filtered");
        } finally {
            remote.stop();
        }
    }

    /** Checks that a module can use a script destination preload with matching anonymous credentials.
     * 모듈이 같은 익명 자격 증명 설정의 스크립트 목적 선행 응답을 사용할 수 있는지 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testModuleConsumesScriptDestinationPreload() throws Exception {
        server.routeFixed("/module.js", script("export const ready=42; sessionStorage.setItem('module',String(ready));"));
        server.routeFixed("/page", TestHttpServer.Response.html("<link rel=preload as=script crossorigin href=/module.js type='text/javascript'>"
                + "<script type=module src=/module.js></script>"));
        panel.setPage(server.url("/page"));
        Check.equal("42", WorkerTestSupport.await(panel, "module"), "module is parsed and evaluated as usual");
        Check.equal(1, server.count("/module.js"), "module shares the script destination preload");
    }

    /** Verifies that a classic CORS consumer of a denied preload remains unexecuted.
     * CORS를 거부당한 선행 응답을 소비하는 일반 스크립트가 실행되지 않는지 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testDeniedClassicPreloadCannotExecute() throws Exception {
        TestHttpServer remote = new TestHttpServer();
        try {
            remote.routeFixed("/denied.js", script("sessionStorage.setItem('execution','wrong');"));
            remote.start();
            String url = remote.url("/denied.js");
            server.routeFixed("/page", TestHttpServer.Response.html("<link id=l rel=preload as=script crossorigin href='" + url + "'>"
                    + "<script>document.getElementById('l').addEventListener('error',function(e){"
                    + "sessionStorage.setItem('denied',String(e.isTrusted));});</script>"
                    + "<script crossorigin src='" + url + "'></script><script>sessionStorage.setItem('parsed','done');</script>"));
            panel.setPage(server.url("/page"));
            Check.equal("true", WorkerTestSupport.await(panel, "denied"), "denial fires the link error event");
            Check.equal("done", WorkerTestSupport.value(panel, "parsed"), "the parser continued after the denied script");
            Check.isNull(WorkerTestSupport.value(panel, "execution"), "the bytes never ran");
            Check.equal(1, remote.count("/denied.js"), "matching script reuses the rejected response");
        } finally {
            remote.stop();
        }
    }

    /** Returns a JavaScript response outside the HTTP cache. / HTTP 캐시에 담기지 않는 자바스크립트 응답을 만든다.
     * @param text script source / 스크립트 원문
     * @return no-store JavaScript response / no-store 자바스크립트 응답 */
    private static TestHttpServer.Response script(String text) {
        return TestHttpServer.Response.ok("application/javascript", text).header("Cache-Control", "no-store");
    }
}
