package org.duckdns.hjow.swingwebpanel.core;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Tests actual image preload consumption and event ordering. / 실제 이미지 선행 응답 소비와 이벤트 순서를 검증한다. */
public class PageImagePreloadTest {
    /** Main page server. / 주 문서 서버. */
    private TestHttpServer server;
    /** Current browser component. / 현재 브라우저 컴포넌트. */
    private SwingWebPanel panel;

    /** Creates the suite. / 시험 모음을 만든다. */
    public PageImagePreloadTest() {
    }

    /** Creates an isolated host and server. / 독립 호스트와 서버를 만든다.
     * @throws Exception if the fixture cannot start / 시험 환경이 시작하지 못하면 */
    public void setUp() throws Exception {
        server = new TestHttpServer();
        server.start();
        panel = WorkerTestSupport.newPanel();
    }

    /** Releases all pending work and closes the server. / 대기 작업을 해제하고 서버를 닫는다. */
    public void tearDown() {
        panel.dispose();
        server.stop();
    }

    /** A responsive image and its preload share one pending no-store response. / 반응형 이미지와 선행 요청이 진행 중인 no-store 응답 하나를 공유한다.
     * @throws Exception if the asynchronous fixture fails / 비동기 시험 실패 시 */
    public void testResponsiveImageUsesOnePendingResponse() throws Exception {
        final CountDownLatch reached = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        server.route("/chosen.svg", new TestHttpServer.Handler() {
            /** Keeps the preload in flight until the regular image is present. / 일반 이미지가 생길 때까지 선행 요청을 보류한다.
             * @param request observed request / 관측한 요청
             * @return SVG response with HTTP no-store / HTTP no-store인 SVG 응답 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                reached.countDown();
                try {
                    release.await(25, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                return image();
            }
        });
        server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><title>responsive</title>"
                + "<link rel=preload as=image id=l type='image/svg+xml' href=/fallback.svg "
                + "imagesrcset='/chosen.svg 200w, /large.svg 400w' imagesizes=150px>"
                + "<link rel=preload as=image href=/print.svg media=print>"
                + "<link rel=preload as=image href=/unsupported.svg type=application/x-unknown>"
                + "<img id=i src=/fallback.svg srcset='/chosen.svg 200w, /large.svg 400w' sizes=150px>"
                + "<script>" + record("l") + record("i") + "sessionStorage.setItem('parsed','yes');</script>"));
        try {
            panel.setPage(server.url("/page"));
            Check.isTrue(reached.await(15, TimeUnit.SECONDS), "responsive preload arrived");
            Check.equal("yes", WorkerTestSupport.await(panel, "parsed"), "parser continued before the response");
            release.countDown();
            Check.equal("load:true", WorkerTestSupport.await(panel, "l"), "preload load event");
            Check.equal("load:true", WorkerTestSupport.await(panel, "i"), "image consumes the response");
            Check.equal(1, server.count("/chosen.svg"), "no-store response is reused within this document");
            Check.equal(0, server.count("/large.svg"), "unselected size not requested");
            Check.equal(0, server.count("/fallback.svg"), "fallback not requested");
            Check.equal(0, server.count("/print.svg"), "media filter");
            Check.equal(0, server.count("/unsupported.svg"), "MIME filter");
        } finally {
            release.countDown();
        }
    }

    /** Preload does not block window load and a connected dynamic declaration is processed. / 선행 요청은 window load를 막지 않으며 연결된 동적 선언을 처리한다.
     * @throws Exception if the asynchronous fixture fails / 비동기 시험 실패 시 */
    public void testUnusedPreloadAndDynamicImage() throws Exception {
        final CountDownLatch reached = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        server.routeFixed("/changed.svg", image());
        server.route("/held.svg", new TestHttpServer.Handler() {
            /** Delays an unused preload until window load has been observed. / window load를 확인할 때까지 쓰이지 않는 선행 요청을 늦춘다.
             * @param request observed request / 관측한 요청
             * @return delayed SVG response / 지연 SVG 응답 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                reached.countDown();
                try {
                    release.await(25, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                return image();
            }
        });
        server.routeFixed("/page", TestHttpServer.Response.html("<link id=h rel=preload as=image href=/held.svg><script>"
                + record("h") + "window.addEventListener('load',function(){"
                + "var d=document.createElement('link');d.id='d';d.relList.add('preload');d.as='IMAGE';"
                + "d.href='/changed.svg';d.referrerPolicy='NO-REFERRER';d.fetchPriority='HIGH';"
                + "document.head.appendChild(d);" + record("d") + "sessionStorage.setItem('window','ready');});</script>"));
        try {
            panel.setPage(server.url("/page"));
            Check.isTrue(reached.await(15, TimeUnit.SECONDS), "unused preload started");
            Check.equal("ready", WorkerTestSupport.await(panel, "window"), "document load is independent");
            Check.equal("load:true", WorkerTestSupport.await(panel, "d"), "dynamic link fetched while earlier preload was held");
            Check.isNull(WorkerTestSupport.value(panel, "h"), "held link has no terminal event yet");
            release.countDown();
            Check.equal("load:true", WorkerTestSupport.await(panel, "h"), "held link eventually finishes");
            Check.equal(1, server.count("/changed.svg"), "dynamic hint requested once");
            Check.isNull(server.last("/changed.svg").header("Referer"), "dynamic reflected referrer policy takes effect");
        } finally {
            release.countDown();
        }
    }

    /** Checks that anonymous failure is reused by its matching consumer while another mode uses its own request.
     * 익명 실패는 일치하는 소비자가 재사용하고 다른 모드는 독립 요청을 쓰는지 확인한다.
     * @throws Exception if the asynchronous fixture fails / 비동기 시험 실패 시 */
    public void testCorsFailureCachedOnlyForMatchingMode() throws Exception {
        TestHttpServer cdn = new TestHttpServer();
        try {
            cdn.routeFixed("/image.svg", image());
            cdn.start();
            String url = cdn.url("/image.svg");
            server.routeFixed("/page", TestHttpServer.Response.html("<script>"
                    + "function capture(e){if(e.target.id){sessionStorage.setItem(e.target.id,e.type+':'+e.isTrusted);}}"
                    + "document.addEventListener('load',capture,true);document.addEventListener('error',capture,true);</script>"
                    + "<link id=l rel=preload as=image crossorigin href='" + url
                    + "'><img id=i crossorigin src='" + url + "'><img id=n src='" + url + "'>"));
            panel.setPage(server.url("/page"));
            Check.equal("error:true", WorkerTestSupport.await(panel, "l"), "cross-origin preload reports CORS failure");
            Check.equal("error:true", WorkerTestSupport.await(panel, "i"), "matching image consumes the failed preload");
            Check.equal("load:true", WorkerTestSupport.await(panel, "n"), "plain image keeps normal no-CORS behavior");
            Check.equal(2, cdn.count("/image.svg"), "one request for each mode");
        } finally {
            cdn.stop();
        }
    }

    /** Builds an SVG fixture outside the HTTP cache. / HTTP 캐시에 담기지 않는 SVG 시험 자료를 만든다.
     * @return a small SVG response / 작은 SVG 응답 */
    private static TestHttpServer.Response image() {
        return TestHttpServer.Response.ok("image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg' width='9' height='9'>"
                + "<rect width='9' height='9' fill='#113355'/></svg>").header("Cache-Control", "no-store");
    }

    /** Observes the terminal event from an element in session storage. / 요소의 최종 이벤트를 세션 저장소에 기록한다.
     * @param id element ID / 요소 ID
     * @return observation script / 관찰 스크립트 */
    private static String record(String id) {
        return "(function(e){function save(v){sessionStorage.setItem('" + id + "',v.type+':'+v.isTrusted);}"
                + "e.addEventListener('load',save);e.addEventListener('error',save);})(document.getElementById('" + id + "'));";
    }
}
