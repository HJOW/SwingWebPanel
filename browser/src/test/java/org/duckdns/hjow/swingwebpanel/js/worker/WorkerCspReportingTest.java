package org.duckdns.hjow.swingwebpanel.js.worker;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Checks the event and transport paths of worker CSP. / 워커 CSP의 이벤트와 전송 경로를 검증한다. */
public class WorkerCspReportingTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public WorkerCspReportingTest() {
    }

    /** Reports worker-owned fields and reduces cross-origin target URLs to their origins.
     * 워커 소유의 필드를 보고하고 교차 오리진 대상 주소를 오리진으로 줄인다.
     * @throws Exception on failure / 실패 시 */
    public void testWorkerReportsUseTheRequestingGlobal() throws Exception {
        TestHttpServer server = new TestHttpServer();
        TestHttpServer cross = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.start();
            cross.start();
            server.routeFixed("/start.js", TestHttpServer.Response.redirect(302, "/worker.js?own=1"));
            String script = "addEventListener('securitypolicyviolation',function(e){\n"
                    + "  postMessage({key:e.disposition+'|'+e.blockedURI,value:[e.documentURI,e.sourceFile,"
                    + "e.referrer,e.effectiveDirective,e.sample,e.statusCode,e.lineNumber>0,"
                    + "e.isTrusted,e.target===self,e instanceof SecurityPolicyViolationEvent].join('|')});\n"
                    + "});\n"
                    + "try{eval('1 + 2');}catch(e){}\n"
                    + "setTimeout('self.timerWasRun=true',0);\n"
                    + "fetch('/same?own=1#hidden').catch(function(){});\n"
                    + "fetch('" + cross.url("/cross?secret=1#hidden") + "').catch(function(){});";
            server.routeFixed("/worker.js", WorkerTestSupport.js(script)
                    .header("Content-Security-Policy", "script-src 'report-sample'; connect-src 'none'; report-uri /legacy")
                    .header("Content-Security-Policy-Report-Only", "connect-src 'none'; report-to worker")
                    .header("Reporting-Endpoints", "worker=\"/modern\""));
            server.routeFixed("/legacy", new TestHttpServer.Response(204));
            server.routeFixed("/modern", new TestHttpServer.Response(204));
            server.routeFixed("/document-reports", new TestHttpServer.Response(204));
            String launch = "sessionStorage.documentEvents='0';"
                    + "document.addEventListener('securitypolicyviolation',function(){sessionStorage.documentEvents='unexpected';});"
                    + "var w=new Worker('/start.js');w.onmessage=function(e){sessionStorage[e.data.key]=e.data.value;};";
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(launch))
                    .header("Content-Security-Policy", "worker-src 'self'; connect-src 'none'; report-uri /document-reports"));
            panel.setPage(server.url("/page"));
            String prefix = server.url("/worker.js?own=1") + "|" + server.url("/start.js") + "||";
            String crossOrigin = WorkerTestSupport.origin(cross);
            String same = server.url("/same?own=1");
            String suffix = "|200|true|true|true|true";
            String evaluation = WorkerTestSupport.await(panel, "enforce|eval");
            Check.isTrue(evaluation.equals(prefix + "script-src|1 + 2" + suffix)
                    || evaluation.equals(prefix + "script-src|self.timerWasRun=true" + suffix), "eval event fields: " + evaluation);
            Check.equal(prefix + "connect-src|" + suffix, WorkerTestSupport.await(panel, "enforce|" + same), "same-origin URL is preserved");
            Check.equal(prefix + "connect-src|" + suffix, WorkerTestSupport.await(panel, "report|" + crossOrigin),
                    "report-only event uses the worker realm and redacted URL");
            List<String> legacy = awaitReports(server, "/legacy", 4);
            List<String> modern = awaitReports(server, "/modern", 2);
            Check.isTrue(hasReport(legacy, "\"script-sample\":\"1 + 2\"", "\"blocked-uri\":\"eval\"", "\"status-code\":200"),
                    "legacy eval payload");
            Check.isTrue(hasReport(legacy, "\"script-sample\":\"self.timerWasRun=true\"", "\"blocked-uri\":\"eval\""),
                    "legacy timer payload");
            Check.isTrue(hasReport(legacy, "\"blocked-uri\":\"" + same + "\"", "\"document-uri\":\"" + server.url("/worker.js?own=1") + "\""),
                    "legacy same-origin payload");
            Check.isTrue(hasReport(modern, "\"blockedURL\":\"" + crossOrigin + "\"", "\"disposition\":\"report\""),
                    "modern cross-origin payload");
            Check.equal("0", WorkerTestSupport.value(panel, "documentEvents"), "document saw no worker violations");
            Check.equal(0, server.count("/document-reports"), "creator's reporting endpoint received nothing");
            Check.equal(0, cross.count("/cross"), "the cross-origin request was refused before contact");
        } finally {
            panel.dispose();
            cross.stop();
            server.stop();
        }
    }

    /** Drops an undelivered violation event when a worker closes in the same task.
     * 워커가 같은 작업에서 닫히면 아직 전달하지 않은 위반 이벤트를 버린다.
     * @throws Exception on failure / 실패 시 */
    public void testWorkerCloseDiscardsQueuedPolicyEvents() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/close.js", WorkerTestSupport.js("addEventListener('securitypolicyviolation',function(){postMessage('event');});"
                    + "try{eval('4');}catch(e){postMessage(e.name);}close();")
                    .header("Content-Security-Policy", "script-src 'none'; report-uri /legacy"));
            server.routeFixed("/legacy", new TestHttpServer.Response(204));
            String launch = "var w=new Worker('/close.js');w.onmessage=function(e){"
                    + "sessionStorage[e.data]='yes';};";
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(launch)));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("yes", WorkerTestSupport.await(panel, "EvalError"), "worker finished the closing task");
            Check.equal(1, awaitReports(server, "/legacy", 1).size(), "the violation generated before close was reported");
            Check.equal(null, WorkerTestSupport.value(panel, "event"), "closed worker did not dispatch the queued event");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Reports classic imports, static graph failures and dynamic worker imports independently of the document.
     * 일반 스크립트 가져오기, 정적 그래프의 실패, 동적 가져오기를 문서와 독립적으로 보고한다.
     * @throws Exception on failure / 실패 시 */
    public void testWorkerDependencyReportsUseTheWorkerPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        TestHttpServer cross = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.start();
            cross.start();
            String observe = "addEventListener('securitypolicyviolation',function(e){"
                    + "postMessage({key:e.disposition+'|'+e.blockedURI,value:[e.documentURI,e.sourceFile,"
                    + "e.effectiveDirective,e.lineNumber,e.target===self].join('|')});});\n";
            server.routeFixed("/classic.js", WorkerTestSupport.js(observe
                    + "try{importScripts('/classic-child.js');}catch(e){postMessage({key:'classic',value:e.name});}")
                    .header("Content-Security-Policy", "script-src 'none'; report-uri /classic-report"));
            server.routeFixed("/module.js", WorkerTestSupport.js("import './static-child.js';\n" + observe
                    + "setTimeout(function(){\n"
                    + "  import('" + cross.url("/private-module.js?secret=1") + "').catch(function(e){"
                    + "postMessage({key:'dynamic',value:e.name});});\n"
                    + "},0);")
                    .header("Content-Security-Policy", "script-src 'self'; report-uri /dynamic-report")
                    .header("Content-Security-Policy-Report-Only", "script-src 'none'; report-uri /report-only"));
            server.routeFixed("/static-child.js", WorkerTestSupport.js("export var value=1;"));
            server.routeFixed("/blocked.js", WorkerTestSupport.js("import './static-denied.js';")
                    .header("Content-Security-Policy", "script-src 'none'; report-uri /static-report"));
            // 각 정책의 보고를 같은 서버에서 받되 목적지별로 구분한다.
            for (String path : new String[] { "/classic-report", "/dynamic-report", "/report-only", "/static-report", "/document-report" }) {
                server.routeFixed(path, new TestHttpServer.Response(204));
            }
            String launch = "function watch(w){w.onmessage=function(e){sessionStorage[e.data.key]=e.data.value;};"
                    + "w.onerror=function(){sessionStorage.graphFailed='yes';};}"
                    + "watch(new Worker('/classic.js'));watch(new Worker('/module.js',{type:'module'}));"
                    + "watch(new Worker('/blocked.js',{type:'module'}));"
                    + "document.addEventListener('securitypolicyviolation',function(e){sessionStorage.documentBlocked=e.blockedURI;});"
                    + "fetch('/document-only').catch(function(){});";
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(launch))
                    .header("Content-Security-Policy", "worker-src 'self'; connect-src 'none'; report-uri /document-report"));
            panel.setPage(server.url("/page"));
            Check.equal("NetworkError", WorkerTestSupport.await(panel, "classic"), "classic import reports its network error");
            Check.equal(server.url("/classic.js") + "|" + server.url("/classic.js") + "|script-src-elem|2|true",
                    WorkerTestSupport.await(panel, "enforce|" + server.url("/classic-child.js")), "classic import violation event");
            Check.equal("TypeError", WorkerTestSupport.await(panel, "dynamic"), "dynamic import rejects its promise");
            String crossOrigin = WorkerTestSupport.origin(cross);
            Check.equal(server.url("/module.js") + "|" + server.url("/module.js") + "|script-src-elem|4|true",
                    WorkerTestSupport.await(panel, "enforce|" + crossOrigin), "dynamic import retains its calling line");
            Check.equal("yes", WorkerTestSupport.await(panel, "graphFailed"), "blocked static import fails startup");
            Check.equal(server.url("/document-only"), WorkerTestSupport.await(panel, "documentBlocked"), "document owns its own violation");
            Check.isTrue(hasReport(awaitReports(server, "/classic-report", 1), server.url("/classic-child.js"), server.url("/classic.js")),
                    "classic report is sent to the worker endpoint");
            Check.isTrue(hasReport(awaitReports(server, "/static-report", 1), server.url("/static-denied.js"), server.url("/blocked.js")),
                    "static startup failure is reported even without a running global listener");
            Check.isTrue(hasReport(awaitReports(server, "/report-only", 2), server.url("/static-child.js"), "\"disposition\":\"report\""),
                    "report-only static dependency can load and report");
            Check.isTrue(hasReport(awaitReports(server, "/dynamic-report", 1), "\"blocked-uri\":\"" + crossOrigin + "\"", "\"line-number\":4"),
                    "dynamic report redacts target URL and includes the calling line");
            Check.isTrue(hasReport(awaitReports(server, "/document-report", 1), server.url("/document-only"), server.url("/page")),
                    "document endpoint received its own report only");
            Check.equal(0, cross.count("/private-module.js"), "blocked dependency made no cross-origin request");
        } finally {
            panel.dispose();
            cross.stop();
            server.stop();
        }
    }

    /** Reads report bodies recorded by the loopback server. / 루프백 서버가 기록한 보고 본문을 읽는다.
     * @param server receiving server / 수신 서버
     * @param path report endpoint / 보고 끝점
     * @param count expected number of reports / 기대 보고 수
     * @return UTF-8 payloads / UTF-8 페이로드
     * @throws Exception on failure / 실패 시 */
    private static List<String> awaitReports(TestHttpServer server, String path, int count) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        // 보고 전송 작업이 루프백 서버에 도착할 때까지 기다린다.
        while (server.count(path) < count && System.currentTimeMillis() < deadline) {
            Thread.sleep(5);
        }
        List<String> bodies = new ArrayList<String>();
        // 같은 끝점에 수신한 페이로드만 모은다.
        for (TestHttpServer.Request request : server.requests()) {
            if (path.equals(request.path)) {
                Check.equal("POST", request.method, "CSP reports use POST");
                bodies.add(new String(request.body, "UTF-8"));
            }
        }
        Check.equal(count, bodies.size(), "report count at " + path + " " + bodies);
        return bodies;
    }

    /** Checks that a report contains every expected field fragment. / 모든 기대 필드를 담은 보고가 있는지 확인한다.
     * @param bodies recorded payloads / 기록한 페이로드
     * @param fields expected JSON fragments / 기대 JSON 조각
     * @return true if a payload contains all fields / 모든 필드를 담은 페이로드가 있으면 true */
    private static boolean hasReport(List<String> bodies, String... fields) {
        // 한 페이로드 안에서만 필드를 찾는다.
        for (String body : bodies) {
            boolean matches = true;
            // 요구한 JSON 조각을 모두 확인한다.
            for (String field : fields) {
                matches &= body.contains(field);
            }
            if (matches) {
                return true;
            }
        }
        return false;
    }
}
