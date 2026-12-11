package org.duckdns.hjow.swingwebpanel.core;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventListener;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Checks Fetch and text track consumption of document preloads. / Fetch와 텍스트 트랙의 문서 선행 응답 소비를 확인한다. */
public class PageWebPreloadTest {
    /** Document host component. / 문서 호스트 컴포넌트. */
    private SwingWebPanel panel;
    /** Fixture HTTP server. / 시험 HTTP 서버. */
    private TestHttpServer server;

    /** Creates the test suite. / 시험 모음을 만든다. */
    public PageWebPreloadTest() {
    }

    /** Starts an isolated component and server. / 독립 컴포넌트와 서버를 시작한다.
     * @throws Exception if the host or server cannot start / 호스트 또는 서버가 시작하지 못하면 */
    public void setUp() throws Exception {
        server = new TestHttpServer();
        server.start();
        panel = WorkerTestSupport.newPanel();
    }

    /** Releases both fixtures. / 두 시험 자원을 해제한다. */
    public void tearDown() {
        panel.dispose();
        server.stop();
    }

    /** Checks that the default Fetch consumes its pending representation while a subsequent POST retains its own request body.
     * 기본 Fetch는 진행 중인 표현을 소비하고 뒤따르는 POST는 자신의 요청 본문을 보존하는지 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testFetchConsumesPendingResponseAndPostSendsBody() throws Exception {
        final CountDownLatch reached = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        server.route("/data", new TestHttpServer.Handler() {
            /** Keeps a preloaded GET pending and echoes an actual POST payload. / 선행 GET을 보류하고 실제 POST의 본문을 되돌린다.
             * @param request observed request / 관측한 요청
             * @return matching method response / 메서드별 응답
             * @throws Exception on interruption or decoding failure / 인터럽트나 디코딩 실패 시 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                if ("POST".equals(request.method)) {
                    return uncacheable("text/plain", new String(request.body, "UTF-8"));
                }
                reached.countDown();
                release.await(25, TimeUnit.SECONDS);
                return uncacheable("application/json", "{\"answer\":42}");
            }
        });
        server.routeFixed("/page", TestHttpServer.Response.html("<link id=l rel=preload as=fetch crossorigin href=/data>"
                + "<script>document.getElementById('l').addEventListener('load',function(e){sessionStorage.setItem('link',e.type);});"
                + "fetch('/data').then(function(r){return r.json();}).then(function(v){"
                + "sessionStorage.setItem('answer',v.answer);return fetch('/data',{method:'POST',body:'body works'});})"
                + ".then(function(r){return r.text();}).then(function(v){sessionStorage.setItem('post',v);});"
                + "sessionStorage.setItem('waiting','yes');</script>"));
        try {
            panel.setPage(server.url("/page"));
            Check.isTrue(reached.await(15, TimeUnit.SECONDS), "a request is waiting on the server");
            Check.equal("yes", WorkerTestSupport.await(panel, "waiting"), "page issued Fetch");
            Check.isNull(WorkerTestSupport.value(panel, "answer"), "held response is not exposed early");
            release.countDown();
            Check.equal("42", WorkerTestSupport.await(panel, "answer"), "buffered preload is exposed to Fetch");
            Check.equal("load", WorkerTestSupport.await(panel, "link"), "link reports its own completion");
            Check.equal("body works", WorkerTestSupport.await(panel, "post"), "POST sends its own body");
            Check.equal(2, server.count("/data"), "one preload GET and one distinct POST");
        } finally {
            release.countDown();
        }
    }

    /** Checks that changing Fetch credentials does not consume the anonymous preload. / Fetch 자격 증명을 바꾸면 익명 선행 응답을 소비하지 않는지 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testFetchOmitHasDifferentCredentials() throws Exception {
        server.route("/cookie", new TestHttpServer.Handler() {
            /** Reports whether this HTTP request carried a cookie. / 이 HTTP 요청이 쿠키를 보냈는지 알려 준다.
             * @param request observed request / 관측한 요청
             * @return cookie marker response / 쿠키 표시 응답 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                return uncacheable("text/plain", request.header("Cookie") == null ? "none" : "present");
            }
        });
        server.routeFixed("/page", TestHttpServer.Response.html("<link id=l rel=preload as=fetch href=/cookie crossorigin>"
                + "<script>document.getElementById('l').addEventListener('load',function(){"
                + "fetch('/cookie',{credentials:'omit'}).then(function(r){return r.text();}).then(function(v){sessionStorage.setItem('cookie',v);});"
                + "});</script>").header("Set-Cookie", "sid=prefetch; Path=/"));
        panel.setPage(server.url("/page"));
        Check.equal("none", WorkerTestSupport.await(panel, "cookie"), "omit Fetch sees its own cookie-free response");
        Check.equal(2, server.count("/cookie"), "credential modes do not share a preload");
        Check.contains(server.requests().get(1).header("Cookie"), "sid=prefetch", "same-origin preload sends cookie");
    }

    /** Checks that aborting a consumer leaves the document's independent link completion intact.
     * 소비자를 중단해도 문서 링크의 독립적인 완료는 유지되는지 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testAbortDoesNotCancelThePreloadLink() throws Exception {
        final CountDownLatch reached = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        server.route("/held", new TestHttpServer.Handler() {
            /** Keeps the preload pending while the consumer aborts. / 소비자가 중단하는 동안 선행 요청을 보류한다.
             * @param request observed request / 관측한 요청
             * @return fetched text / 가져온 텍스트
             * @throws Exception on interruption / 인터럽트 시 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                reached.countDown();
                release.await(25, TimeUnit.SECONDS);
                return uncacheable("text/plain", "ready");
            }
        });
        server.routeFixed("/page", TestHttpServer.Response.html("<link id=l rel=preload as=fetch crossorigin href=/held>"
                + "<script>var c=new AbortController();document.getElementById('l').addEventListener('load',function(){"
                + "sessionStorage.setItem('link','loaded');});fetch('/held',{signal:c.signal}).catch(function(e){"
                + "sessionStorage.setItem('abort',e.name);});setTimeout(function(){c.abort();},150);</script>"));
        try {
            panel.setPage(server.url("/page"));
            Check.isTrue(reached.await(15, TimeUnit.SECONDS), "shared preload is pending");
            Check.equal("AbortError", WorkerTestSupport.await(panel, "abort"), "Fetch aborts independently");
            Check.isNull(WorkerTestSupport.value(panel, "link"), "preload still waiting for bytes");
            release.countDown();
            Check.equal("loaded", WorkerTestSupport.await(panel, "link"), "preload delivers the real result");
            Check.equal(1, server.count("/held"), "aborting the consumer does not retry");
        } finally {
            release.countDown();
        }
    }

    /** Checks that a WebVTT track consumes its own CORS destination and loads its cue. / WebVTT 트랙이 같은 CORS 목적의 선행 응답을 소비하고 큐를 읽는지 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testTextTrackConsumesTypedPreload() throws Exception {
        server.routeFixed("/sub.vtt", uncacheable("text/vtt", "WEBVTT\n\n00:00:00.000 --> 00:00:01.000\ncaption\n"));
        server.routeFixed("/page", TestHttpServer.Response.html("<link rel=preload as=track href=/sub.vtt crossorigin type=text/vtt>"
                + "<link rel=preload as=track href=/wrong.vtt type=text/css>"
                + "<audio crossorigin><track id=t src=/sub.vtt default kind=subtitles></audio>"
                + "<script>var t=document.getElementById('t');t.addEventListener('load',function(){"
                + "sessionStorage.setItem('track',t.track.cues[0].text);});</script>"));
        panel.setPage(server.url("/page"));
        Check.equal("caption", WorkerTestSupport.await(panel, "track"), "preloaded WebVTT data reaches the track");
        Check.equal(1, server.count("/sub.vtt"), "one request for matching track destination");
        Check.equal(0, server.count("/wrong.vtt"), "track MIME filter");
    }

    /** Checks the same typed track path in a document with JavaScript disabled. / 자바스크립트를 끈 문서에서도 같은 목적의 트랙 경로를 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testUnscriptedTrackConsumesPendingPreload() throws Exception {
        final CountDownLatch reached = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch loaded = new CountDownLatch(1);
        server.route("/held.vtt", new TestHttpServer.Handler() {
            /** Holds the response until the Java observer is installed. / Java 관찰자를 설치할 때까지 응답을 보류한다.
             * @param request observed request / 관측한 요청
             * @return a usable WebVTT response / 사용할 수 있는 WebVTT 응답
             * @throws Exception if interrupted / 인터럽트되면 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                reached.countDown();
                release.await(25, TimeUnit.SECONDS);
                return uncacheable("text/vtt", "WEBVTT\n\n00:00:00.000 --> 00:00:01.000\ncaption\n");
            }
        });
        server.routeFixed("/page", TestHttpServer.Response.html("<link rel=preload as=track href=/held.vtt crossorigin>"
                + "<audio crossorigin><track id=t src=/held.vtt default kind=captions></audio>"));
        panel.setJavascriptEnabled(false);
        try {
            panel.setPage(server.url("/page"));
            Check.isTrue(reached.await(15, TimeUnit.SECONDS), "parser initiated the preloaded track");
            WorkerTestSupport.awaitPage(panel, server.url("/page"));
            Field field = SwingWebPanel.class.getDeclaredField("session");
            field.setAccessible(true);
            final BrowserSession session = (BrowserSession) field.get(panel);
            session.submitDocumentTask(new Runnable() {
                /** Observes the natural track event from the document thread. / 문서 스레드에서 트랙의 실제 이벤트를 관찰한다. */
                public void run() {
                    HtmlPageDocument page = (HtmlPageDocument) session.getSnapshot().getDocument();
                    Element track = page.getDocument().getElementById("t");
                    track.addEventListener("load", new EventListener() {
                        /** Records successful loading. / 로드 성공을 기록한다.
                         * @param event track event / 트랙 이벤트 */
                        public void handleEvent(Event event) {
                            loaded.countDown();
                        }
                    }, false);
                }
            });
            TestSupport.settle(session);
            release.countDown();
            Check.isTrue(loaded.await(15, TimeUnit.SECONDS), "scriptless host loaded the preloaded text track");
            Check.equal(1, server.count("/held.vtt"), "one request when scripting is disabled");
        } finally {
            release.countDown();
        }
    }

    /** Creates a response that requires the document cache to demonstrate reuse. / 재사용 확인에 문서별 캐시가 필요한 응답을 만든다.
     * @param mime response MIME type / 응답 MIME 타입
     * @param body UTF-8 response text / UTF-8 응답 문자열
     * @return response with no-store / no-store 응답 */
    private static TestHttpServer.Response uncacheable(String mime, String body) {
        return TestHttpServer.Response.ok(mime, body).header("Cache-Control", "no-store");
    }
}
