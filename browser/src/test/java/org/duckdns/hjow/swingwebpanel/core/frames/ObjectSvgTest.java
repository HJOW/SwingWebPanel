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
}
