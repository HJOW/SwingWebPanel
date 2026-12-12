package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises meta-delivered policy through the normal browser entry point. / 일반 브라우저 진입점에서 meta 전달 정책을 검증한다. */
public final class MetaCspIntegrationTest {
    /** Creates this suite. / 시험 모음을 만든다. */
    public MetaCspIntegrationTest() {
    }

    /** Checks that the parser's meta affects subsequent scripts, handlers and CSS string evaluation.
     * 파서가 삽입한 meta가 이후 스크립트, 핸들러와 CSS 문자열 평가를 제한하는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testParserMetaUsesTheCurrentPolicyForScriptAndCssStrings() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(380, 160);
        try {
            String body = "<!doctype html><head><script>sessionStorage.beforeMeta=eval('2+3');</script>"
                    + "<meta http-equiv='content-security-policy' content=\"script-src 'nonce-Allow' 'report-sample'; style-src 'none'\">"
                    + "<script id='blocked'>sessionStorage.unexpected='script';</script></head>"
                    + "<button id='target' style='color:red' onclick=\"sessionStorage.unexpected='handler'\">read</button>"
                    + "<script nonce='Allow'>var seen=[];document.addEventListener('securitypolicyviolation',function(e){"
                    + "seen.push(e.effectiveDirective+'='+e.blockedURI);sessionStorage.metaViolations=seen.slice().sort().join('|');});"
                    + "function error(f){try{f();return 'wrong';}catch(e){return e.name;}}"
                    + "var target=document.getElementById('target');target.click();"
                    + "var evalError=error(function(){eval('2+4');});var cssError=error(function(){target.style.cssText='width:16px';});"
                    + "target.style.color='blue';setTimeout(function(){sessionStorage.metaOutcome=[evalError,cssError,"
                    + "getComputedStyle(target).color,!!sessionStorage.unexpected].join('|');},0);</script>";
            server.routeFixed("/meta", TestHttpServer.Response.html(body));
            server.start();
            panel.setPage(server.url("/meta"));
            FrameTestSupport.awaitStored(panel, "beforeMeta", "5");
            FrameTestSupport.awaitStored(panel, "metaOutcome", "EvalError|SecurityError|rgb(0, 0, 255)|false");
            FrameTestSupport.awaitStored(panel, "metaViolations", "script-src-attr=inline|script-src-elem=inline|script-src=eval|style-src-attr=inline|style-src=eval");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies that inserting a meta updates the already-running realm synchronously.
     * meta를 동적으로 삽입하면 실행 중인 realm 정책이 동기적으로 갱신되는지 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testDynamicMetaAppliesBeforeTheCurrentScriptResumes() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(320, 120);
        try {
            String body = "<!doctype html><body><div id='probe'>probe</div><script>"
                    + "var first=eval('3*5'), e=document.getElementById('probe'), m=document.createElement('meta');"
                    + "e.style.cssText='width:21px';m.setAttribute('http-equiv','content-security-policy');"
                    + "m.setAttribute('content',\"script-src 'none'; style-src 'none'\");document.head.appendChild(m);"
                    + "m.setAttribute('content',\"script-src 'unsafe-eval'; style-src 'unsafe-eval'\");m.remove();"
                    + "var result=[first];try{new Function('return 4');}catch(error){result.push(error.name);}"
                    + "try{e.style.cssText='width:34px';}catch(error){result.push(error.name);}"
                    + "result.push(e.style.width,setTimeout('3+7',0));sessionStorage.dynamicMeta=result.join('|');</script>";
            server.routeFixed("/dynamic", TestHttpServer.Response.html(body));
            server.start();
            panel.setPage(server.url("/dynamic"));
            FrameTestSupport.awaitStored(panel, "dynamicMeta", "15|EvalError|SecurityError|21px|0");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Captures the page policy when Fetch and XHR are started, even if a worker begins later.
     * 작업자가 나중에 시작하더라도 Fetch와 XHR의 호출 시점에 문서 정책을 확보하는지 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testFetchAndXhrKeepTheirStartPolicyAcrossMetaInsertion() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(330, 120);
        try {
            String body = "<!doctype html><body><script>var rows=[];document.addEventListener('securitypolicyviolation',function(e){"
                    + "rows.push(e.effectiveDirective+':'+e.blockedURI);sessionStorage.connectViolations=rows.slice().sort().join('|');});"
                    + "function request(path){return new Promise(function(resolve){var x=new XMLHttpRequest();x.open('GET',path);"
                    + "x.onload=function(){resolve(x.responseText);};x.onerror=function(){resolve('xhr-blocked');};x.send();});}"
                    + "function collect(path){return fetch(path).then(function(r){return r.text();},function(){return 'fetch-blocked';});}"
                    + "var pending=[collect('/shared'),request('/before-xhr')];"
                    + "var m=document.createElement('meta');m.setAttribute('http-equiv','content-security-policy');"
                    + "m.setAttribute('content',\"connect-src 'none'\");document.head.appendChild(m);"
                    + "pending.push(collect('/after-fetch'),request('/after-xhr'));"
                    + "Promise.all(pending).then(function(values){collect('/shared').then(function(value){"
                    + "sessionStorage.connectResult=values.concat([value]).join('|');});});</script>";
            server.routeFixed("/requests", TestHttpServer.Response.html(body));
            server.routeFixed("/shared", TestHttpServer.Response.ok("text/plain", "cache-ready").header("Cache-Control", "max-age=600"));
            server.routeFixed("/before-xhr", TestHttpServer.Response.ok("text/plain", "xhr-ready"));
            server.routeFixed("/after-fetch", TestHttpServer.Response.ok("text/plain", "unexpected"));
            server.routeFixed("/after-xhr", TestHttpServer.Response.ok("text/plain", "unexpected"));
            server.start();
            panel.setPage(server.url("/requests"));
            FrameTestSupport.awaitStored(panel, "connectResult", "cache-ready|xhr-ready|fetch-blocked|xhr-blocked|fetch-blocked");
            FrameTestSupport.awaitStored(panel, "connectViolations", "connect-src:" + server.url("/after-fetch")
                    + "|connect-src:" + server.url("/after-xhr") + "|connect-src:" + server.url("/shared"));
            Check.equal(1, server.count("/shared"), "cache reuse did not grant permission to a later request");
            Check.equal(0, server.count("/after-fetch"), "blocked Fetch was never sent");
            Check.equal(0, server.count("/after-xhr"), "blocked XHR was never sent");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
