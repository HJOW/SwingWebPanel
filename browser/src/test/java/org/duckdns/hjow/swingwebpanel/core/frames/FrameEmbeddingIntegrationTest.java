package org.duckdns.hjow.swingwebpanel.core.frames;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises response-controlled embedding in the component. / 컴포넌트에서 응답이 제어하는 문서 삽입을 검증한다. */
public final class FrameEmbeddingIntegrationTest {
    /** Creates the test suite. / 테스트 모음을 만든다. */
    public FrameEmbeddingIntegrationTest() {
    }

    /** Verifies final headers, CSP precedence, opaque failures and a cached response after top-level navigation.
     * 최종 헤더와 CSP 우선순위, 불투명 오류 문서 및 최상위 탐색 뒤의 캐시 응답을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testFinalAndCachedHeadersControlFrameInstallation() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(450, 160);
        try {
            server.routeFixed("/cached", TestHttpServer.Response.html("<title>restricted</title><script>"
                    + "sessionStorage.restricted=window===top?'top':'nested';</script>")
                    .header("X-Frame-Options", "DENY").header("Cache-Control", "public, max-age=3600"));
            server.routeFixed("/allow", TestHttpServer.Response.html("<title>csp allowed</title>")
                    .header("X-Frame-Options", "DENY").header("Content-Security-Policy", "frame-ancestors 'self'"));
            server.routeFixed("/report", TestHttpServer.Response.html("<title>same origin allowed</title>")
                    .header("X-Frame-Options", "SAMEORIGIN").header("Content-Security-Policy-Report-Only", "frame-ancestors 'none'"));
            server.routeFixed("/hop", TestHttpServer.Response.redirect(302, "/report").header("X-Frame-Options", "DENY"));
            server.routeFixed("/restricted", TestHttpServer.Response.html("<script>sessionStorage.restricted='redirected';</script>")
                    .header("Content-Security-Policy", "frame-ancestors 'none'"));
            server.routeFixed("/deny", TestHttpServer.Response.redirect(302, "/restricted"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><iframe id='cached' src='/cached'></iframe>"
                    + "<iframe id='denied' src='/deny'></iframe>"
                    + "<iframe id='good' src='/allow'></iframe><iframe id='report' src='/hop'></iframe><script>"
                    + "document.addEventListener('securitypolicyviolation',function(e){sessionStorage.childReport=e.originalPolicy;});"
                    + "window.addEventListener('load',function(){var d=document.getElementById('denied'),c=document.getElementById('cached');"
                    + "var a=document.getElementById('good'),b=document.getElementById('report');"
                    + "sessionStorage.result=[d.contentDocument===null,c.contentDocument===null,d.contentWindow!==null,a.contentDocument.title,"
                    + "b.contentDocument.title,sessionStorage.restricted].join('|');});</script>"));
            server.start();
            panel.setPage(server.url("/cached"));
            FrameTestSupport.awaitStored(panel, "restricted", "top");
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "result", "true|true|true|csp allowed|same origin allowed|top");
            Check.equal(1, server.count("/cached"), "the previously stored response was checked without another fetch");
            Check.equal(1, server.count("/hop"), "redirect response header did not block the final document");
            Check.equal(null, FrameTestSupport.stored(panel, "childReport"), "the parent does not see response-owned embedding violations");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Requires every ancestor to be accepted for XFO and CSP, including an opaque sandbox.
     * 불투명 샌드박스를 포함한 모든 조상이 XFO와 CSP를 만족해야 하는지 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testChecksOuterAndSandboxedContainerOrigins() throws Exception {
        TestHttpServer server = new TestHttpServer();
        TestHttpServer outer = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(450, 160);
        try {
            server.routeFixed("/same", TestHttpServer.Response.html("<title>same</title><script>sessionStorage.unexpected='xfo';</script>")
                    .header("X-Frame-Options", "SAMEORIGIN"));
            server.routeFixed("/csp", TestHttpServer.Response.html("<title>restricted</title><script>"
                    + "top.postMessage('unexpected','*');sessionStorage.unexpected='csp';</script>")
                    .header("Content-Security-Policy", "frame-ancestors 'self'"));
            server.routeFixed("/middle", TestHttpServer.Response.html("<!doctype html><iframe id='x' src='/same'></iframe>"
                    + "<iframe id='c' src='/csp'></iframe><script>window.addEventListener('load',function(){"
                    + "sessionStorage.chain=[document.getElementById('x').contentDocument===null,"
                    + "document.getElementById('c').contentDocument===null,!!sessionStorage.unexpected].join('|');});</script>"));
            server.routeFixed("/sandbox", TestHttpServer.Response.html("<!doctype html><script>"
                    + "window.addEventListener('message',function(e){if(e.data==='unexpected')sessionStorage.sandboxBody='ran';"
                    + "else sessionStorage.sandboxFinished=String(!sessionStorage.sandboxBody);});</script>"
                    + "<iframe sandbox='allow-scripts' srcdoc=\"&lt;iframe src='/csp'&gt;&lt;/iframe&gt;"
                    + "&lt;script&gt;window.onload=function(){parent.postMessage('sandbox finished','*');};&lt;/script&gt;\"></iframe>"));
            server.start();
            outer.routeFixed("/top", TestHttpServer.Response.html("<!doctype html><iframe src='" + server.url("/middle") + "'></iframe>"));
            outer.start();
            panel.setPage(outer.url("/top"));
            FrameTestSupport.awaitStored(panel, "chain", "true|true|false");
            FrameTestSupport.awaitProgress(panel, 100);
            panel.setPage(server.url("/sandbox"));
            FrameTestSupport.awaitStored(panel, "sandboxFinished", "true");
            Check.equal(null, FrameTestSupport.stored(panel, "sandboxBody"), "the opaque container cannot embed a self-only response");
        } finally {
            panel.dispose();
            server.stop();
            outer.stop();
        }
    }

    /** Applies final-response policies to object documents and leaves bitmap rendering eligible.
     * object 문서에 최종 응답 정책을 적용하고 비트맵 표시는 계속 허용한다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectEmbeddingPolicyDistinguishesMarkupFromBitmap() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(450, 160);
        try {
            server.routeFixed("/allowed", TestHttpServer.Response.html("<title>allowed object</title>")
                    .header("Content-Security-Policy", "frame-ancestors 'self'").header("X-Frame-Options", "DENY"));
            server.routeFixed("/private", TestHttpServer.Response.html("<script>sessionStorage.privateBody='ran';</script>")
                    .header("Content-Security-Policy", "frame-ancestors 'none'"));
            server.routeFixed("/final", TestHttpServer.Response.redirect(302, "/private"));
            server.routeFixed("/visible", ObjectDomTest.bitmap().header("Content-Security-Policy", "frame-ancestors 'none'")
                    .header("X-Frame-Options", "DENY"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><style>body{margin:0}"
                    + "object{display:block;width:60px;height:40px}</style>"
                    + "<object id='denied' data='/final'><div style='height:18px;background:#f90'> </div></object>"
                    + "<object id='a' data='/allowed'></object><object id='b' data='/visible'></object>"
                    + "<script>var denied=document.getElementById('denied'),a=document.getElementById('a'),b=document.getElementById('b');"
                    + "var error=false,bitmap=false;denied.onerror=function(e){error=e.isTrusted;};b.onload=function(e){bitmap=e.isTrusted;};"
                    + "window.addEventListener('load',function(){sessionStorage.objectPolicy=[error,denied.contentWindow===null,"
                    + "a.contentDocument.title,bitmap,b.contentWindow===null,!!sessionStorage.privateBody].join('|');});</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "objectPolicy", "true|true|allowed object|true|true|false");
            FrameTestSupport.awaitPixel(panel, 15, 10, 0xFF9900, "blocked document displays original fallback");
            Check.equal(1, server.count("/private"), "document policy applies to the final redirected response");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
