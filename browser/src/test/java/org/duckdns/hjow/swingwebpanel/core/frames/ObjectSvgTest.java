package org.duckdns.hjow.swingwebpanel.core.frames;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies the XML document created for an SVG object response. / SVG object 응답으로 만든 XML 문서를 검증한다. */
public final class ObjectSvgTest {
    /** Creates the test suite. / 테스트 모음을 만든다. */
    public ObjectSvgTest() {
    }

    /** Checks SVG namespace, encoding, response document type and XML error documents.
     * SVG 네임스페이스와 문자 인코딩, 응답 문서 유형과 XML 오류 문서를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testSvgObjectCreatesXmlDocument() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(360, 160);
        try {
            String svg = "<?xml version='1.0' encoding='windows-1252'?><s:svg xmlns:s='http://www.w3.org/2000/svg' width='40' height='40'>"
                    + "<s:title>café</s:title></s:svg>";
            server.routeFixed("/vector", new TestHttpServer.Response(200).bytes("image/svg+xml", svg.getBytes("windows-1252")));
            server.routeFixed("/broken", new TestHttpServer.Response(200).text("image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg'><g></svg>"));
            server.routeFixed("/wrong", new TestHttpServer.Response(200).text("image/svg+xml", "<html xmlns='http://www.w3.org/1999/xhtml'>"
                    + "<script>sessionStorage.wrongRoot='executed';</script></html>"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><object id='svg' data='/vector'></object>"
                    + "<object id='broken' data='/broken'></object><object id='wrong' data='/wrong'></object>"
                    + "<script>window.addEventListener('load',function(){var v=document.getElementById('svg').contentDocument,"
                    + " b=document.getElementById('broken').contentDocument,w=document.getElementById('wrong').contentDocument;"
                    + "sessionStorage.svg=[v.contentType,v.documentElement.localName,v.documentElement.namespaceURI,"
                    + "v.documentElement.textContent,b.contentType,w.contentType].join('|');});</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "svg", "image/svg+xml|svg|http://www.w3.org/2000/svg|café|text/html|text/html");
            Check.equal(null, FrameTestSupport.stored(panel, "wrongRoot"), "a wrong SVG root cannot execute HTML script");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Paints SVG with its document viewport, including CSS geometry and a same-origin DOM mutation.
     * SVG 문서 뷰포트에서 CSS 크기와 동일 오리진 DOM 변경을 포함해 실제로 그린다.
     * @throws Exception on failure / 실패 시 */
    public void testSvgObjectPaintsAndRepaintsItsDocument() throws Exception {
        TestHttpServer server = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 150);
        try {
            String begin = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 100 50' preserveAspectRatio='none'";
            String shape = "><rect id='shape' width='100' height='50' fill='#11aa44'/></svg>";
            server.routeFixed("/default", new TestHttpServer.Response(200).text("image/svg+xml", begin + shape));
            server.routeFixed("/css", new TestHttpServer.Response(200).text("image/svg+xml", begin
                    + " width='40' height='15' style='width:75%;height:50%'" + shape));
            server.routeFixed("/protected", new TestHttpServer.Response(200).text("image/svg+xml", begin + shape)
                    .header("Content-Security-Policy", "frame-ancestors 'none'"));
            other.routeFixed("/remote", new TestHttpServer.Response(200).text("image/svg+xml", begin + shape));
            other.start();
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><style>html,body{margin:0;background:#fff}"
                    + "object{position:absolute;display:block;top:0;width:80px;height:40px}</style>"
                    + "<object id='full' style='left:0' data='/default'></object>"
                    + "<object id='styled' style='left:90px' data='/css'></object>"
                    + "<object id='remote' style='left:180px' data='" + other.url("/remote") + "'></object>"
                    + "<object id='blocked' style='left:270px' data='/protected'><div style='height:20px;background:#f90'></div></object>"
                    + "<button id='change' style='position:absolute;left:0;top:70px;width:70px;height:25px'>change</button>"
                    + "<script>window.onload=function(){var r=document.getElementById('remote'), b=document.getElementById('blocked');"
                    + "sessionStorage.vectorPolicy=[r.contentDocument===null,r.contentWindow!==null,b.contentWindow===null].join('|');};"
                    + "document.getElementById('change').onclick=function(){document.getElementById('full').contentDocument"
                    + ".getElementById('shape').setAttribute('fill','#1111cc');};</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "vectorPolicy", "true|true|true");
            FrameTestSupport.awaitPixel(panel, 79, 39, 0x11AA44, "default SVG fills the viewport");
            FrameTestSupport.awaitPixel(panel, 85, 20, 0xFFFFFF, "SVG stays inside its frame");
            FrameTestSupport.awaitPixel(panel, 145, 15, 0x11AA44, "author CSS width overrides the SVG attribute");
            FrameTestSupport.awaitPixel(panel, 152, 15, 0xFFFFFF, "SVG stops at the authored width");
            FrameTestSupport.awaitPixel(panel, 105, 23, 0xFFFFFF, "SVG stops at the authored height");
            FrameTestSupport.awaitPixel(panel, 220, 20, 0x11AA44, "a cross-origin SVG can display");
            FrameTestSupport.awaitPixel(panel, 280, 10, 0xFF9900, "blocked SVG gets its original fallback");
            FrameTestSupport.click(panel, 15, 80);
            FrameTestSupport.awaitPixel(panel, 70, 20, 0x1111CC, "same-origin SVG DOM changes repaint");
        } finally {
            panel.dispose();
            server.stop();
            other.stop();
        }
    }
}
