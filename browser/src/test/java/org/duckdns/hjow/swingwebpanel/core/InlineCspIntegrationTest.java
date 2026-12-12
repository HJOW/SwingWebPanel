package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.js.host.web.SubresourceIntegrity;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises inline Content Security Policy with real response headers. / 실제 응답 헤더로 인라인 콘텐츠 보안 정책을 검증한다. */
public final class InlineCspIntegrationTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public InlineCspIntegrationTest() {
    }

    /** Checks parser and dynamic scripts, modules, eligible nonce, hashes and external scripts.
     * 파서·동적 스크립트, 모듈, 적용 가능한 nonce, 해시와 외부 스크립트를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testInlineScriptsMeetTheFinalPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(500, 230);
        try {
            String hashed = " \nsessionStorage.hashed='ran';\n ";
            server.routeFixed("/external.js", new TestHttpServer.Response(200).text("text/javascript", "sessionStorage.external='ran';"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><body><script>sessionStorage.denied='ran';</script>"
                    + "<script nonce='Allowed' class='one' class='two'>sessionStorage.duplicate='ran';</script>"
                    + "<script>" + hashed + "</script>"
                    + "<script type='module'>sessionStorage.deniedModule='ran';</script>"
                    + "<script type='module' nonce='Allowed'>sessionStorage.module='ran';</script>"
                    + "<script src='/external.js'></script>"
                    + "<script nonce='Allowed'>function insert(code,nonce,module){var s=document.createElement('script');"
                    + "if(nonce)s.setAttribute('nonce',nonce);if(module)s.type='module';s.textContent=code;document.body.appendChild(s);}"
                    + "insert(\"sessionStorage.dynamicDenied='ran'\",null,false);"
                    + "insert(\"sessionStorage.dynamic='ran'\",'Allowed',false);"
                    + "insert(\"sessionStorage.dynamicModule='ran'\",'Allowed',true);"
                    + "window.onload=function(){sessionStorage.result=[!!sessionStorage.denied,!!sessionStorage.duplicate,"
                    + "sessionStorage.hashed,!!sessionStorage.deniedModule,sessionStorage.module,"
                    + "sessionStorage.external,!!sessionStorage.dynamicDenied,sessionStorage.dynamic,sessionStorage.dynamicModule].join('|');};</script>")
                    .header("Content-Security-Policy", "script-src 'self' 'nonce-Allowed' 'sha256-"
                            + SubresourceIntegrity.inlineDigest("sha256", hashed) + "'"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "result", "false|false|ran|false|ran|ran|false|ran|ran");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks that the XHTML and SVG parsers use the response policy of the document they create.
     * XHTML 및 SVG 파서가 생성한 문서의 응답 정책을 검사하는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testInlinePolicyAppliesToXhtmlAndSvgDocuments() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(410, 170);
        try {
            server.routeFixed("/vector", new TestHttpServer.Response(200).text("image/svg+xml",
                    "<svg xmlns='http://www.w3.org/2000/svg'><script>sessionStorage.svgDenied='ran';</script>"
                    + "<script nonce='Allowed'>sessionStorage.svgAllowed='ran';</script></svg>")
                    .header("Content-Security-Policy", "script-src 'nonce-Allowed'"));
            server.routeFixed("/xml", new TestHttpServer.Response(200).text("application/xhtml+xml",
                    "<html xmlns='http://www.w3.org/1999/xhtml'><head><title>XHTML</title></head><body>"
                    + "<script>sessionStorage.xmlDenied='ran';</script><object data='/vector' width='50' height='50'/>"
                    + "<script nonce='Allowed'>window.onload=function(){sessionStorage.xmlResult=[!!sessionStorage.xmlDenied,"
                    + "!!sessionStorage.svgDenied,sessionStorage.svgAllowed].join('|');};</script></body></html>")
                    .header("Content-Security-Policy", "script-src 'nonce-Allowed'"));
            server.start();
            panel.setPage(server.url("/xml"));
            FrameTestSupport.awaitStored(panel, "xmlResult", "false|false|ran");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks event attribute hashes without changing explicit JavaScript listeners.
     * 이벤트 콘텐츠 속성 해시를 확인하고 JavaScript로 등록한 리스너를 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testInlineEventHandlersFollowAttributePolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(410, 170);
        try {
            String allowed = "window.allowed=(window.allowed||0)+1";
            String denied = "window.denied=true";
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><button id='allow' onclick=\"" + allowed + "\">allow</button>"
                    + "<button id='deny' nonce='Allowed' onclick=\"" + denied + "\">deny</button>"
                    + "<script nonce='Allowed'>window.onload=function(){var a=document.getElementById('allow'),b=document.getElementById('deny');"
                    + "var reflected=b.getAttribute('onclick'),blocked=b.onclick===null;b.click();a.click();"
                    + "b.setAttribute('onclick',a.getAttribute('onclick'));b.click();"
                    + "b.removeAttribute('onclick');b.addEventListener('click',function(){window.listenerCount=(window.listenerCount||0)+1;});"
                    + "b.onclick=function(){window.assigned=(window.assigned||0)+1;};b.click();"
                    + "sessionStorage.handlers=[blocked,reflected,!!window.denied,allowed,listenerCount,assigned].join('|');};</script>")
                    .header("Content-Security-Policy", "script-src 'nonce-Allowed'; script-src-attr 'unsafe-hashes' 'sha256-"
                            + SubresourceIntegrity.inlineDigest("sha256", allowed) + "'"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "handlers", "true|" + denied + "|false|2|1|1");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
