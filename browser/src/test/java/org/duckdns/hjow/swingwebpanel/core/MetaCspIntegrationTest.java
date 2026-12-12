package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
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
}
