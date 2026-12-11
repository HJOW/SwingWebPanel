package org.duckdns.hjow.swingwebpanel.core.frames;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Tests the DOM and task behavior of HTMLObjectElement. / HTMLObjectElement의 DOM 및 작업 동작을 검증한다. */
public final class ObjectDomTest {
    /** Creates the test suite. / 테스트 모음을 만든다. */
    public ObjectDomTest() {
    }

    /** Encodes a small bitmap for the object requests. / object 요청에 사용할 작은 비트맵을 인코딩한다.
     * @return a PNG response / PNG 응답
     * @throws IOException if encoding fails / 인코딩에 실패하면 */
    static TestHttpServer.Response bitmap() throws IOException {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0x44cc66);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Check.isTrue(ImageIO.write(image, "PNG", bytes), "PNG fixture encoded");
        return new TestHttpServer.Response(200).bytes("image/png", bytes.toByteArray());
    }

    /** Verifies the two getters for child documents, bitmaps and fallback, including cross-origin restrictions.
     * 교차 오리진 제한을 포함하여 하위 문서, 비트맵 및 대체 콘텐츠의 두 접근자를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectWindowAndDocumentByOriginAndRepresentation() throws Exception {
        TestHttpServer server = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(520, 250);
        try {
            other.routeFixed("/outside", TestHttpServer.Response.html("<title>remote</title>"));
            other.start();
            server.routeFixed("/inside", new TestHttpServer.Response(200).text("application/xhtml+xml",
                    "<html xmlns='http://www.w3.org/1999/xhtml'><head><title>local XHTML</title></head><body><p>child</p></body></html>"));
            server.routeFixed("/bitmap", bitmap());
            server.routeFixed("/bad", new TestHttpServer.Response(404).text("text/html", "missing"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html>"
                    + "<object id='same' data='/inside' width='90' height='45'></object>"
                    + "<object id='cross' data='" + other.url("/outside") + "' width='90' height='45'></object>"
                    + "<object id='bitmap' data='/bitmap' width='30' height='30'></object>"
                    + "<object id='missing' data='/bad'>fallback</object>"
                    + "<script>window.addEventListener('load',function(){"
                    + "var a=document.getElementById('same'), b=document.getElementById('cross');"
                    + "var c=document.getElementById('bitmap'), d=document.getElementById('missing');"
                    + "var z=document.createElement('object'), denied='', brand='';"
                    + "try{b.contentWindow.document}catch(e){denied=e.name}"
                    + "try{Object.getOwnPropertyDescriptor(HTMLObjectElement.prototype,'contentDocument').get.call(document.body)}catch(e){brand=e.name}"
                    + "sessionStorage.dom=[a.contentDocument.title,a.contentDocument===a.contentWindow.document,"
                    + "a.contentWindow===frames[0],b.contentWindow===frames[1],b.contentDocument===null,denied,"
                    + "c.contentDocument===null,c.contentWindow===null,d.contentDocument===null,d.contentWindow===null,"
                    + "z.contentDocument===null,z.contentWindow===null,brand].join('|');});</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "dom", "local XHTML|true|true|true|true|SecurityError|true|true|true|true|true|true|TypeError");
        } finally {
            panel.dispose();
            server.stop();
            other.stop();
        }
    }

    /** Waits for trusted events on bitmaps, documents and fallback before the parent load.
     * 부모 load 전에 비트맵, 문서와 대체 콘텐츠의 신뢰된 이벤트를 기다린다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectTerminalEventsAndChangeToFallback() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(480, 250);
        try {
            server.routeFixed("/inside", TestHttpServer.Response.html("<title>child</title><p>loaded"));
            server.routeFixed("/bitmap", bitmap());
            server.routeFixed("/bad", new TestHttpServer.Response(404).text("text/html", "missing"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html>"
                    + "<object id='doc' data='/inside' width='90' height='45'>fallback</object>"
                    + "<object id='pic' data='/bitmap' width='30' height='30'></object>"
                    + "<object id='bad' data='/bad'>unavailable</object><object id='absent'>fallback</object>"
                    + "<script>var flags={}, doc=document.getElementById('doc'), pic=document.getElementById('pic'),"
                    + "bad=document.getElementById('bad'), absent=document.getElementById('absent'), saved;"
                    + "pic.onload=function(e){flags.pic=(flags.pic||0)+1; flags.picTrusted=e.isTrusted&&!e.bubbles&&this.contentWindow===null;};"
                    + "doc.onload=function(e){flags.doc=e.isTrusted&&this.contentDocument.title==='child';saved=this.contentWindow;};"
                    + "bad.onerror=function(e){flags.bad=e.isTrusted&&!e.bubbles;};"
                    + "absent.onerror=function(){flags.absent=true;};"
                    + "doc.onerror=function(e){sessionStorage.changed=[e.isTrusted,doc.contentWindow===null,saved.closed].join('|');};"
                    + "window.addEventListener('load',function(){sessionStorage.events=[flags.pic,flags.picTrusted,flags.doc,"
                    + "flags.bad,!!flags.absent].join('|');doc.data='/bad';pic.name='renamed';"
                    + "setTimeout(function(){sessionStorage.bitmapCount=flags.pic;},150);});</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "events", "1|true|true|true|false");
            FrameTestSupport.awaitStored(panel, "changed", "true|true|true");
            FrameTestSupport.awaitStored(panel, "bitmapCount", "1");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Skips hidden and source-less objects while completing the parent load with a base element.
     * base를 포함한 부모 문서의 load를 완료하면서 숨겨진 object와 주소 없는 object를 건너뛴다.
     * @throws Exception on failure / 실패 시 */
    public void testUnrenderedObjectsDoNotPreventDocumentLoad() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(420, 180);
        try {
            server.routeFixed("/embed/child", TestHttpServer.Response.html("<title>made visible</title>"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><base href='/embed/'>"
                    + "<style>.hidden{display:none}</style><div class='hidden' id='container'>"
                    + "<object id='nested' data='child'></object></div><object>no source</object>"
                    + "<script>var container=document.getElementById('container'), child=document.getElementById('nested');"
                    + "child.onload=function(){sessionStorage.visible=child.contentDocument.title;};"
                    + "window.onload=function(){sessionStorage.initial=String(child.contentWindow===null);};"
                    + "document.body.onclick=function(){container.className='';};</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "initial", "true");
            Check.equal(0, server.count("/embed/child"), "hidden object did not request its payload");
            FrameTestSupport.click(panel, 20, 15);
            FrameTestSupport.awaitStored(panel, "visible", "made visible");
            Check.equal(1, server.count("/embed/child"), "the visible object resolves its relative address");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
