package org.duckdns.hjow.swingwebpanel.core.frames;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises object image map hits through actual component input. / 실제 컴포넌트 입력으로 object 이미지 맵 판정을 검증한다. */
public final class ObjectImageMapTest {
    /** Creates the test suite. / 테스트 모음을 만든다. */
    public ObjectImageMapTest() {
    }

    /** Only the bitmap representation responds to the parent image map.
     * 비트맵으로 표시할 때만 부모 문서의 이미지 맵을 적용한다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectImageMapAppliesOnlyToBitmapContent() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(240, 100);
        try {
            server.routeFixed("/bitmap", ObjectDomTest.bitmap());
            server.routeFixed("/inner", TestHttpServer.Response.html("<!doctype html><body style='margin:0'>"
                    + "<a href='/next' style='display:block;height:40px;background:#0a0'></a>"));
            server.routeFixed("/next", TestHttpServer.Response.html("<!doctype html><body style='margin:0'>"
                    + "<div style='height:40px;background:#00f'></div>"));
            server.routeFixed("/bad", new TestHttpServer.Response(404).text("text/html", "missing"));
            server.routeFixed("/mapped", TestHttpServer.Response.html("<!doctype html><body style='margin:0'>"
                    + "<div style='height:45px;background:#c0c'>mapped</div>"));
            String page = "<!doctype html><style>body{margin:0}object{position:absolute;top:10px;width:40px;height:40px}</style>"
                    + "<object id='bitmap' data='/bitmap' usemap='#shared' style='left:10px;padding:4px;background:#ccc'></object>"
                    + "<object id='doc' data='/inner' usemap='#shared' style='left:70px'></object>"
                    + "<object id='failed' data='/bad' usemap='#shared' style='left:130px'><a id='fallback' href='/fallback' "
                    + "style='display:block;height:40px;background:#fc0'>fallback</a></object>"
                    + "<map name='shared'><area shape='rect' coords='-4,-4,40,40' href='/mapped'></map>"
                    + "<script>window.addEventListener('load',function(){sessionStorage.ready=document.getElementById('bitmap').useMap;});"
                    + "document.querySelector('area').onclick=function(e){sessionStorage.hit=e.target.tagName;};"
                    + "document.getElementById('bitmap').onclick=function(){sessionStorage.padding='object';};"
                    + "document.getElementById('fallback').onclick=function(e){e.preventDefault();sessionStorage.fallback=e.target.id;};</script>";
            server.routeFixed("/page", TestHttpServer.Response.html(page));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "ready", "#shared");
            FrameTestSupport.awaitPixel(panel, 80, 30, 0x00AA00, "document object in parent");
            FrameTestSupport.click(panel, 80, 20);
            FrameTestSupport.awaitPixel(panel, 80, 30, 0x0000FF, "document receives its own link click");
            FrameTestSupport.click(panel, 145, 28);
            FrameTestSupport.awaitStored(panel, "fallback", "fallback");
            FrameTestSupport.click(panel, 12, 12);
            FrameTestSupport.awaitStored(panel, "padding", "object");
            Check.equal(null, FrameTestSupport.stored(panel, "hit"), "document, fallback and padding do not hit the map");
            FrameTestSupport.click(panel, 20, 20);
            FrameTestSupport.awaitStored(panel, "hit", "AREA");
            FrameTestSupport.awaitPixel(panel, 20, 35, 0xCC00CC, "the area link navigates the parent document");
            Check.equal(server.url("/mapped"), panel.getPage(), "the area link becomes the visible page");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
