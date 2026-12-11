package org.duckdns.hjow.swingwebpanel.core.frames;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises nested documents selected by HTML objects through the component. / 컴포넌트를 통해 HTML object의 중첩 문서를 검증한다. */
public final class ObjectDocumentTest {
    /** Removes margins and lets the object occupy a predictable rectangle. / 여백을 없애고 object를 일정한 사각형에 배치한다. */
    private static final String RESET = "<!doctype html><style>html,body{margin:0;background:#fff}object{display:block}</style>";

    /** Creates the test suite. / 테스트 모음을 만든다. */
    public ObjectDocumentTest() {
    }

    /** Paints a redirected document and follows its relative link within the object.
     * 리디렉션된 문서를 그리고 상대 링크를 object 안에서 이동한다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectDocumentPaintAndRelativeNavigationWithoutScripts() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(200, 160);
        try {
            panel.setJavascriptEnabled(false);
            String html = RESET + "<base href='/base/'><object data='go' width='80' height='40' "
                    + "style='width:100px'><div style='height:20px;background:#f00'></div></object>";
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.routeFixed("/base/go", TestHttpServer.Response.redirect(302, "/child/first"));
            server.routeFixed("/child/first", TestHttpServer.Response.html(RESET
                    + "<a href='next' style='display:block;width:140px;height:60px;background:#080'>next</a>")
                    .header("Cache-Control", "no-store"));
            server.routeFixed("/child/next", TestHttpServer.Response.html(RESET + "<div style='height:50px;background:#00f'></div>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitPixel(panel, 80, 20, 0x008800, "object document uses the CSS width");
            FrameTestSupport.awaitPixel(panel, 102, 20, 0xFFFFFF, "object document is clipped at the right");
            FrameTestSupport.awaitPixel(panel, 20, 42, 0xFFFFFF, "object document is clipped below");
            FrameTestSupport.click(panel, 10, 10);
            FrameTestSupport.awaitPixel(panel, 20, 20, 0x0000FF, "relative link navigates within the object");
            Check.equal(1, server.count("/child/first"), "no duplicate object request");
            Check.equal(1, server.count("/child/next"), "link resolves at the redirected URL");
            Check.equal(server.url("/page"), panel.getPage(), "component remains on the top document");
            Check.equal(html, panel.getContent(), "component preserves its original source");
            Check.equal(2, panel.getHistories().size(), "nested navigation adds no component history");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Switches to fallback on error and drops a delayed response after mutation and removal.
     * 오류가 나면 대체 콘텐츠로 바꾸고 변경·제거 뒤에 지연 응답을 버린다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectDocumentFallbackAndRemoval() throws Exception {
        final CountDownLatch requested = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(200, 160);
        try {
            server.route("/late", new TestHttpServer.Handler() {
                /** Holds an HTML response until the parent changed its data. / 부모가 data를 바꿀 때까지 HTML 응답을 보류한다.
                 * @param request received request / 받은 요청
                 * @return delayed HTML / 지연된 HTML
                 * @throws Exception if interrupted / 인터럽트되면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    requested.countDown();
                    release.await(20, TimeUnit.SECONDS);
                    return TestHttpServer.Response.html("<script>sessionStorage.late='executed'</script><body style='background:#f00'>");
                }
            });
            server.routeFixed("/ready", TestHttpServer.Response.html(RESET + "<div style='height:50px;background:#080'></div>"));
            server.routeFixed("/error", new TestHttpServer.Response(404).text("text/html", "<script>sessionStorage.late='404'</script>"));
            server.routeFixed("/page", TestHttpServer.Response.html(RESET + "<object id='o' name='child' data='/ready' width='80' height='40'>"
                    + "<div style='height:25px;background:#ff0'></div></object>"
                    + "<button id='swap' style='position:absolute;top:60px;left:0;width:60px;height:24px'>swap</button>"
                    + "<button id='drop' style='position:absolute;top:100px;left:0;width:60px;height:24px'>drop</button>"
                    + "<script>var o=document.getElementById('o'); "
                    + "document.getElementById('swap').onclick=function(){sessionStorage.old=child.document.URL;o.data='/error';};"
                    + "document.getElementById('drop').onclick=function(){o.data='/late';setTimeout(function(){o.remove();},400);};</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitPixel(panel, 15, 15, 0x008800, "initial embedded document");
            FrameTestSupport.click(panel, 15, 70);
            FrameTestSupport.awaitPixel(panel, 15, 15, 0xFFFF00, "error restores the original fallback");
            FrameTestSupport.awaitStored(panel, "old", server.url("/ready"));
            FrameTestSupport.click(panel, 15, 110);
            Check.isTrue(requested.await(10, TimeUnit.SECONDS), "replacement request started");
            FrameTestSupport.awaitPixel(panel, 15, 15, 0xFFFFFF, "removal discards the object");
            release.countDown();
            FrameTestSupport.awaitProgress(panel, 100);
            Check.equal(null, FrameTestSupport.stored(panel, "late"), "stale and failed response scripts did not run");
        } finally {
            release.countDown();
            panel.dispose();
            server.stop();
        }
    }
}
