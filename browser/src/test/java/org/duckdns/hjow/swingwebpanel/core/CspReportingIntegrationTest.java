package org.duckdns.hjow.swingwebpanel.core;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies network reports from actual pages loaded in SwingWebPanel. / SwingWebPanel이 실제로 읽은 페이지의 네트워크 보고를 검증한다. */
public final class CspReportingIntegrationTest {
    /** Creates the reporting integration suite. / 보고 통합 시험 모음을 만든다. */
    public CspReportingIntegrationTest() {
    }

    /** Delivers both CSP report formats, even when ordinary navigation replaces their document.
     * 일반 탐색으로 문서를 교체해도 두 형식의 CSP 보고를 전달한다.
     * @throws Exception on failure / 실패 시 */
    public void testReportsFromInlineAndEvalViolationsSurviveNavigation() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(350, 130);
        try {
            server.routeFixed("/legacy", new TestHttpServer.Response(204));
            server.routeFixed("/modern", new TestHttpServer.Response(204));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><script>sessionStorage.blocked='wrong';</script>"
                    + "<script nonce='Allow'>try{eval('value=42');}catch(e){sessionStorage.outcome=e.name;}</script>")
                    .header("Content-Security-Policy", "script-src 'nonce-Allow' 'report-sample'; report-uri /legacy")
                    .header("Content-Security-Policy-Report-Only", "script-src 'nonce-Allow' 'report-sample'; report-to group")
                    .header("Reporting-Endpoints", "group=\"/modern\""));
            server.start();
            panel.setPage(server.url("/page?existing=1#fragment"));
            FrameTestSupport.awaitStored(panel, "outcome", "EvalError");
            panel.setContent("<!doctype html><style>body{margin:0;background:#046}</style><p>next</p>", "text/html");
            FrameTestSupport.awaitPixel(panel, 10, 10, 0x004466, "ordinary navigation completed");
            List<String> legacy = awaitPayloads(server, "/legacy", 2);
            List<String> modern = awaitPayloads(server, "/modern", 2);
            Check.isTrue(contains(legacy, "\"blocked-uri\":\"inline\"", "\"effective-directive\":\"script-src-elem\""), "legacy inline violation");
            Check.isTrue(contains(legacy, "\"blocked-uri\":\"eval\"", "\"script-sample\":\"value=42\""), "legacy eval violation");
            Check.isTrue(contains(modern, "\"blockedURL\":\"inline\"", "\"disposition\":\"report\""), "modern report-only inline violation");
            Check.isTrue(contains(modern, "\"blockedURL\":\"eval\"", "\"url\":\"" + server.url("/page?existing=1") + "\""), "modern eval address with the fragment removed");
            Check.equal(null, FrameTestSupport.stored(panel, "blocked"), "enforcement decision was unchanged by reporting");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Reports scriptless style and image violations before and after the component is cleaned.
     * 컴포넌트를 정리하기 전후 스크립트를 끈 문서의 스타일·이미지 위반을 보고한다.
     * @throws Exception on failure / 실패 시 */
    public void testScriptlessDocumentReportsCssAndImageViolationsAfterClean() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(320, 130);
        try {
            server.routeFixed("/reports", new TestHttpServer.Response(204));
            server.routeFixed("/probe", TestHttpServer.Response.ok("image/png", "unexpected"));
            server.routeFixed("/first", TestHttpServer.Response.html("<!doctype html><style>p{color:red}</style>"
                    + "<p style='width:45px'><img src='/probe'></p>")
                    .header("Content-Security-Policy", "style-src 'none'; img-src 'none'; report-uri /reports"));
            server.routeFixed("/next", TestHttpServer.Response.html("<!doctype html><style>p{color:green}</style><p>next</p>")
                    .header("Content-Security-Policy", "style-src 'none' 'report-sample'; report-uri /reports"));
            server.start();
            panel.setJavascriptEnabled(false);
            panel.setPage(server.url("/first"));
            List<String> first = awaitPayloads(server, "/reports", 3);
            Check.isTrue(contains(first, "\"effective-directive\":\"style-src-elem\"", "\"blocked-uri\":\"inline\""), "stylesheet violation was sent");
            Check.isTrue(contains(first, "\"effective-directive\":\"style-src-attr\"", "\"blocked-uri\":\"inline\""), "style attribute violation was sent");
            Check.isTrue(contains(first, "\"effective-directive\":\"img-src\"", server.url("/probe")), "image violation was sent");
            Check.equal(0, server.count("/probe"), "blocked image never reached its route");
            panel.clean();
            panel.setPage(server.url("/next"));
            List<String> reports = awaitPayloads(server, "/reports", 4);
            Check.isTrue(contains(reports, "\"script-sample\":\"p{color:green}\"", server.url("/next")), "a cleaned component can report again");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Reports embedding violations to the protected response's endpoints without exposing them to the parent.
     * 상위 문서에 공개하지 않은 삽입 위반을 보호 응답의 보고 목적지에 전송한다.
     * @throws Exception on failure / 실패 시 */
    public void testFinalFrameAndObjectResponseReportsDoNotLeakToTheParent() throws Exception {
        TestHttpServer parent = new TestHttpServer();
        TestHttpServer child = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(420, 175);
        try {
            child.routeFixed("/frame-report", new TestHttpServer.Response(204));
            child.routeFixed("/object-report", new TestHttpServer.Response(204));
            child.routeFixed("/modern-report", new TestHttpServer.Response(204));
            child.routeFixed("/frame", TestHttpServer.Response.html("<!doctype html><script>top.postMessage('denied-frame','*')</script>")
                    .header("Content-Security-Policy", "frame-ancestors 'none'; report-uri /frame-report"));
            child.routeFixed("/object", TestHttpServer.Response.html("<!doctype html><script>top.postMessage('denied-object','*')</script>")
                    .header("Content-Security-Policy", "frame-ancestors 'none'; report-uri /object-report"));
            child.routeFixed("/allowed", TestHttpServer.Response.html("<!doctype html><script>top.postMessage('report-only-ran','*')</script>")
                    .header("Content-Security-Policy-Report-Only", "frame-ancestors 'none'; report-to receiver")
                    .header("Reporting-Endpoints", "receiver=\"/modern-report\""));
            child.start();
            parent.routeFixed("/redirect", TestHttpServer.Response.redirect(302, child.url("/frame?final=1#hidden")));
            parent.routeFixed("/sensitive-parent", TestHttpServer.Response.html("<!doctype html><body><script>"
                    + "addEventListener('message',function(e){sessionStorage.embeddingMessage=e.data;});"
                    + "addEventListener('securitypolicyviolation',function(e){sessionStorage.embeddingLeak=e.originalPolicy;});"
                    + "</script><iframe id='blocked' width='100' height='40' src='/redirect'></iframe>"
                    + "<object id='object' width='100' height='35' type='text/html' data='" + child.url("/object") + "'>"
                    + "<span id='fallback' style='display:inline-block'>fallback</span></object>"
                    + "<iframe width='100' height='35' src='" + child.url("/allowed") + "'></iframe>"
                    + "<script>window.onload=function(){var o=document.getElementById('object');"
                    + "sessionStorage.embeddingStatus=[document.getElementById('blocked').contentDocument===null,"
                    + "o.contentWindow===null,document.getElementById('fallback').getBoundingClientRect().width>0].join('|');"
                    + "var i=0;var timer=setInterval(function(){o.style.marginLeft=(i++)+'px';getComputedStyle(o).marginLeft;"
                    + "if(i===4){clearInterval(timer);sessionStorage.embeddingLayouts='complete';}},16);};</script>"));
            parent.start();
            panel.setPage(parent.url("/sensitive-parent?hidden=1"));
            FrameTestSupport.awaitStored(panel, "embeddingStatus", "true|true|true");
            FrameTestSupport.awaitStored(panel, "embeddingMessage", "report-only-ran");
            FrameTestSupport.awaitStored(panel, "embeddingLayouts", "complete");
            List<String> frameReport = awaitPayloads(child, "/frame-report", 1);
            List<String> objectReport = awaitPayloads(child, "/object-report", 1);
            List<String> modernReport = awaitPayloads(child, "/modern-report", 1);
            Check.isTrue(contains(frameReport, "\"blocked-uri\":\"" + child.url("/frame?final=1") + "\"", "\"status-code\":200"), "response report uses the final protected frame URL and status");
            Check.isTrue(contains(objectReport, "\"document-uri\":\"" + child.url("/object") + "\"", "\"effective-directive\":\"frame-ancestors\""), "the rejected object reported its own policy");
            Check.isTrue(contains(modernReport, "\"documentURL\":\"" + child.url("/allowed") + "\"", "\"disposition\":\"report\""), "the allowed frame reported using its own group");
            Check.isFalse(contains(frameReport, "sensitive-parent", ""), "protected response payload does not expose parent address");
            Check.equal(null, FrameTestSupport.stored(panel, "embeddingLeak"), "parent did not receive violations owned by a child response");
        } finally {
            panel.dispose();
            parent.stop();
            child.stop();
        }
    }

    /** Waits for exactly the specified number of POST payloads at the path.
     * 경로에 지정한 수의 POST 페이로드가 도착할 때까지 기다린다.
     * @param server receiving HTTP server / 수신 HTTP 서버
     * @param path report endpoint path / 보고 목적지 경로
     * @param expected expected number / 기대 개수
     * @return report payloads as JSON text / JSON 텍스트 보고 페이로드
     * @throws Exception on timeout or interruption / 시간 초과 또는 인터럽트 시 */
    private static List<String> awaitPayloads(TestHttpServer server, String path, int expected) throws Exception {
        long deadline = System.currentTimeMillis() + 8000;
        // 서버가 요청 본문까지 수신할 시간을 기다린다.
        while (server.count(path) < expected && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        List<String> bodies = new ArrayList<String>();
        // 해당 경로의 POST만 역직렬화에 쓸 텍스트로 읽는다.
        for (TestHttpServer.Request request : server.requests()) {
            if (path.equals(request.path) && "POST".equals(request.method)) {
                bodies.add(new String(request.body, "UTF-8"));
            }
        }
        Check.equal(expected, bodies.size(), "report count at " + path);
        return bodies;
    }

    /** Tells whether a payload contains both specified fragments. / 두 구절이 같은 페이로드에 들어 있는지 확인한다.
     * @param bodies report payloads / 보고 페이로드
     * @param first first fragment / 첫 구절
     * @param second second fragment / 두 번째 구절
     * @return true if one payload contains both fragments / 페이로드 하나에 두 구절이 있으면 true */
    private static boolean contains(List<String> bodies, String first, String second) {
        // 두 부분이 같은 보고에 들어 있어야 한다.
        for (String body : bodies) {
            if (body.contains(first) && body.contains(second)) {
                return true;
            }
        }
        return false;
    }
}
