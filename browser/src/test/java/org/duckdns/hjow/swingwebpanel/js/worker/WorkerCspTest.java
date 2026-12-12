package org.duckdns.hjow.swingwebpanel.js.worker;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Tests worker CSP through the browser and loopback HTTP. / 브라우저와 루프백 HTTP로 워커 CSP를 검증한다. */
public class WorkerCspTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public WorkerCspTest() {
    }

    /** Checks string compilation in classic, module and blob worker realms.
     * 일반·모듈·blob 워커 렐름의 문자열 컴파일을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testWorkerStringCompilationUsesItsOwnPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            String script = "function check(call){try{return call();}catch(e){return e.name;}}"
                    + "var results=[check(function(){return eval('1');}),check(function(){return (0,eval)('2');}),"
                    + "check(function(){return Function('return 3')();}),"
                    + "check(function(){return typeof (function*(){}).constructor('yield 4')();}),"
                    + "check(function(){return typeof (async function(){}).constructor('return 5')();}),"
                    + "check(function(){return typeof (async function*(){}).constructor('yield 6')();})];"
                    + "self.timerValue='not-run';self.conversions=0;"
                    + "var timer=setTimeout({toString:function(){self.conversions++;return 'self.timerValue=7';}},0);"
                    + "var interval=setInterval('self.intervalValue=8',0);"
                    + "setTimeout(function(){clearInterval(interval);"
                    + "postMessage(results.join('|')+'|'+(timer>0)+'|'+(interval>0)+'|'+self.timerValue+'|'+self.conversions);},30);";
            server.routeFixed("/strict.js", WorkerTestSupport.js(script)
                    .header("Content-Security-Policy", "default-src 'none'"));
            server.routeFixed("/report.js", WorkerTestSupport.js(script)
                    .header("Content-Security-Policy", "script-src 'unsafe-eval'")
                    .header("Content-Security-Policy-Report-Only", "script-src 'none'"));
            server.routeFixed("/plain.js", WorkerTestSupport.js(script));
            String launch = "function watch(worker,key){worker.onmessage=function(e){sessionStorage[key]=e.data;};}"
                    + "watch(new Worker('/strict.js',{type:'module'}),'strict');"
                    + "watch(new Worker('/report.js'),'report');watch(new Worker('/plain.js'),'plain');"
                    + "watch(new Worker(URL.createObjectURL(new Blob([\""
                    + script + "\"],{type:'text/javascript'}))),'blob');";
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><script nonce='Allow'>" + launch + "</script>")
                    .header("Content-Security-Policy", "script-src 'nonce-Allow'; worker-src 'self' blob:"));
            server.start();
            panel.setPage(server.url("/page"));
            String denied = "EvalError|EvalError|EvalError|EvalError|EvalError|EvalError|false|false|not-run|1";
            String allowed = "1|2|3|object|object|object|true|true|7|1";
            Check.equal(denied, WorkerTestSupport.await(panel, "strict"), "module worker response blocks strings");
            Check.equal(denied, WorkerTestSupport.await(panel, "blob"), "blob worker inherits the creator's restriction");
            Check.equal(allowed, WorkerTestSupport.await(panel, "report"), "report-only policy allows string compilation and execution");
            Check.equal(allowed, WorkerTestSupport.await(panel, "plain"), "headerless HTTP worker has its own empty policy");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
