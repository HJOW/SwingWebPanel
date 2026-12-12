package org.duckdns.hjow.swingwebpanel.core;

import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.js.host.web.SubresourceIntegrity;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises inline Content Security Policy with real response headers. / 실제 응답 헤더로 인라인 콘텐츠 보안 정책을 검증한다. */
public final class InlineCspIntegrationTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public InlineCspIntegrationTest() {
    }

    /** Exercises resource and frame CSP reporting, URL sanitization and report-only fetch behavior.
     * 리소스·프레임의 CSP 보고, URL 정제 및 보고 전용 정책의 가져오기 동작을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testFetchAndFramePolicyViolationsUseReportSafeAddresses() throws Exception {
        TestHttpServer own = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(380, 150);
        try {
            other.routeFixed("/private", TestHttpServer.Response.html("<!doctype html><script>sessionStorage.foreign='ran'</script>"));
            other.start();
            own.routeFixed("/jump", TestHttpServer.Response.redirect(302, other.url("/private?private=do-not-show#fragment")));
            own.routeFixed("/img", TestHttpServer.Response.ok("image/gif", "unusable image"));
            own.routeFixed("/text", TestHttpServer.Response.ok("text/plain", "visible"));
            String page = "<!doctype html><body><script>var events=[];document.addEventListener('securitypolicyviolation',function(e){"
                    + "var target=e.target===document?'document':e.target.id;"
                    + "events.push([target,e.effectiveDirective,e.disposition,e.blockedURI,e.sample].join('|'));"
                    + "sessionStorage.fetchViolations='['+events.slice().sort().join(', ')+']';});"
                    + "fetch('/text?show=1#fragment').then(function(response){return response.text();})"
                    + ".then(function(text){sessionStorage.reportOnlyFetch=text;});</script>"
                    + "<img src='/img?show=2#fragment'><iframe id='frame' src='/jump#fragment'></iframe>";
            own.routeFixed("/page", TestHttpServer.Response.html(page)
                    .header("Content-Security-Policy", "frame-src 'self'; img-src 'self'; connect-src 'self'")
                    .header("Content-Security-Policy-Report-Only", "frame-src 'none'; img-src 'none'; connect-src 'none'"));
            own.start();
            panel.setPage(own.url("/page"));
            String foreign = Origin.of(other.url("/private")).serialize();
            FrameTestSupport.awaitStored(panel, "reportOnlyFetch", "visible");
            String[] expected = { "document|connect-src|report|" + own.url("/text?show=1") + "|",
                "document|img-src|report|" + own.url("/img?show=2") + "|", "frame|frame-src|enforce|" + foreign + "|",
                "frame|frame-src|report|" + foreign + "|", "frame|frame-src|report|" + own.url("/jump") + "|" };
            Arrays.sort(expected);
            FrameTestSupport.awaitStored(panel, "fetchViolations", Arrays.toString(expected));
            Check.equal(0, other.count("/private"), "enforced frame directive stops cross-origin redirect before contacting it");
            Check.equal(1, own.count("/img"), "report-only image request was sent");
        } finally {
            panel.dispose();
            own.stop();
            other.stop();
        }
    }

    /** Confirms a cancelled document cannot deliver violation callbacks from old requests.
     * 취소한 문서의 이전 요청에서 정책 위반 콜백이 전달되지 않는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testReplacedDocumentCancelsPendingRequestViolation() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(360, 130);
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch replied = new CountDownLatch(1);
        try {
            server.route("/hold", new TestHttpServer.Handler() {
                /** Sends a redirect only after navigation replaced the request owner. / 요청 소유 문서를 교체한 뒤 리디렉션 응답을 보낸다.
                 * @param request the incoming request / 들어온 요청
                 * @return redirect response / 리디렉션 응답
                 * @throws Exception on interruption / 인터럽트 시 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    entered.countDown();
                    release.await(10, TimeUnit.SECONDS);
                    replied.countDown();
                    return TestHttpServer.Response.redirect(302, server.url("/denied").replace("localhost", "127.0.0.1"));
                }
            });
            server.routeFixed("/denied", TestHttpServer.Response.ok("text/plain", "never requested"));
            server.routeFixed("/old", TestHttpServer.Response.html("<!doctype html><script>"
                    + "addEventListener('securitypolicyviolation',function(){sessionStorage.cancelledViolation='old';});fetch('/hold');</script>")
                    .header("Content-Security-Policy", "connect-src 'self'"));
            server.routeFixed("/new", TestHttpServer.Response.html("<!doctype html><style>body{margin:0;background:#045}</style><script>"
                    + "addEventListener('securitypolicyviolation',function(){sessionStorage.cancelledViolation='new';});"
                    + "sessionStorage.replacement='active';</script>"));
            server.start();
            panel.setPage(server.url("/old"));
            Check.isTrue(entered.await(8, TimeUnit.SECONDS), "old fetch entered the server");
            panel.setPage(server.url("/new"));
            FrameTestSupport.awaitStored(panel, "replacement", "active");
            FrameTestSupport.awaitPixel(panel, 10, 10, 0x004455, "the replacement is active before releasing the old request");
            release.countDown();
            Check.isTrue(replied.await(8, TimeUnit.SECONDS), "old server handler was released");
            Check.equal(null, FrameTestSupport.stored(panel, "cancelledViolation"), "the old request does not deliver an event in either document");
            Check.equal(0, server.count("/denied"), "the cancelled request does not follow its redirect");
        } finally {
            release.countDown();
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies trusted violation events for inline code, event attributes and string execution.
     * 인라인 코드, 이벤트 속성 및 문자열 실행의 신뢰 가능한 위반 이벤트를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testScriptPolicyViolationsAreDeliveredAsDocumentTasks() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(380, 150);
        try {
            String body = "<!doctype html><body><script nonce='Allowed'>var outcomes=[],inTask=false,rows=[];"
                    + "document.addEventListener('securitypolicyviolation',function(e){"
                    + "var target=e.target===document?'document':e.target.id;"
                    + "rows.push([target,e.effectiveDirective,e.disposition,e.blockedURI,!!e.sample].join(':'));"
                    + "if(e.disposition==='report' && e.effectiveDirective==='script-src' && e.sample==='2+3')"
                    + "sessionStorage.evalSource=[e.sourceFile,e.lineNumber>0,e.columnNumber>0].join('|');"
                    + "sessionStorage.violationFlags=[e instanceof SecurityPolicyViolationEvent,e.isTrusted,e.bubbles,e.composed,"
                    + "e.cancelable,e.statusCode,e.documentURI].join('|');"
                    + "if(inTask)sessionStorage.violationSynchronous='yes';"
                    + "sessionStorage.violations=rows.slice().sort().join('|');});</script>"
                    + "<script id='reported' nonce='Extra'>outcomes.push('ran')</script>"
                    + "<script id='blocked'>outcomes.push('failed')</script>"
                    + "<button id='click' onclick=\"outcomes.push('handler')\">click</button>"
                    + "<script nonce='Allowed'>inTask=true;var s=document.createElement('script');s.id='removed';"
                    + "s.textContent=\"outcomes.push('removed')\";document.body.appendChild(s);s.remove();"
                    + "document.getElementById('click').click();try{eval('2+3');}catch(e){outcomes.push(e.name);};"
                    + "outcomes.push(setTimeout('2+4',0));Promise.resolve().then(function(){inTask=false;});"
                    + "sessionStorage.violationOutcome=outcomes.join('|');</script>";
            server.routeFixed("/violations", TestHttpServer.Response.html(body)
                    .header("Content-Security-Policy", "script-src 'nonce-Allowed' 'nonce-Extra'")
                    .header("Content-Security-Policy-Report-Only", "script-src 'nonce-Allowed' 'report-sample'"));
            server.start();
            panel.setPage(server.url("/violations#fragment"));
            FrameTestSupport.awaitStored(panel, "violationOutcome", "ran|EvalError|0");
            FrameTestSupport.awaitStored(panel, "violations", "blocked:script-src-elem:enforce:inline:false|blocked:script-src-elem:report:inline:true|"
                    + "click:script-src-attr:enforce:inline:false|click:script-src-attr:report:inline:true|"
                    + "document:script-src-elem:enforce:inline:false|document:script-src-elem:report:inline:true|"
                    + "document:script-src:enforce:eval:false|document:script-src:enforce:eval:false|"
                    + "document:script-src:report:eval:true|document:script-src:report:eval:true|reported:script-src-elem:report:inline:true");
            FrameTestSupport.awaitStored(panel, "violationFlags", "true|true|true|true|false|200|" + server.url("/violations"));
            FrameTestSupport.awaitStored(panel, "evalSource", server.url("/violations") + "|true|true");
            Check.equal(null, FrameTestSupport.stored(panel, "violationSynchronous"), "events ran after the originating task's microtasks");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Tests report-only inheritance and non-blocking behavior in a local srcdoc document.
     * 로컬 srcdoc 문서에서 보고 전용 정책의 상속 및 실행 허용을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testLocalFrameReportsInheritedPolicyWithoutBlocking() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(380, 150);
        try {
            String srcdoc = "&lt;body&gt;&lt;script nonce='Allow'&gt;document.addEventListener('securitypolicyviolation',function(e){"
                    + "sessionStorage.inheritedReport=[e.disposition,e.blockedURI,e.target.id,e.documentURI,e.sample].join('|');});&lt;/script&gt;"
                    + "&lt;script id='run'&gt;sessionStorage.inheritedScript='ran';&lt;/script&gt;";
            server.routeFixed("/local-report", TestHttpServer.Response.html("<!doctype html><iframe srcdoc=\"" + srcdoc + "\"></iframe>")
                    .header("Content-Security-Policy-Report-Only", "script-src 'nonce-Allow' 'report-sample'"));
            server.start();
            panel.setPage(server.url("/local-report"));
            FrameTestSupport.awaitStored(panel, "inheritedScript", "ran");
            FrameTestSupport.awaitStored(panel, "inheritedReport", "report|inline|run|about|sessionStorage.inheritedScript='ran';");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies style events and makes sure style collection and SVG drawing do not repeat them.
     * 스타일 이벤트를 검증하고 시트 수집과 SVG 그리기가 같은 이벤트를 반복하지 않는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testStylePolicyViolationsAreNotRepeatedByLayout() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(320, 150);
        try {
            String body = "<!doctype html><body><script>var counts={}; document.addEventListener('securitypolicyviolation',function(e){"
                    + "var key=[e.target===document?'document':e.target.id,e.disposition,e.effectiveDirective].join(':');"
                    + "counts[key]=(counts[key]||0)+1;sessionStorage.styleViolations=Object.keys(counts).sort().map(function(k){return k+'='+counts[k];}).join('|');"
                    + "if(e.target===document&&e.disposition==='report')sessionStorage.cssSample=e.sample;});</script>"
                    + "<style id='blocked'>#probe{background:#d00}</style>"
                    + "<style id='allowed' nonce='Allow'>body{margin:0}#probe{height:25px;width:65px}</style>"
                    + "<div id='probe' style='background:#d00'></div><svg width='60' height='35'><style id='vector'>rect{fill:#d00}</style>"
                    + "<rect id='shape' width='60' height='35' style='fill:#d00'/></svg>"
                    + "<script>window.onload=function(){var e=document.getElementById('probe');"
                    + "for(var i=0;i<4;i++){getComputedStyle(e).width;document.getElementById('allowed').sheet;}"
                    + "e.setAttribute('style','background:#d00');try{e.style.cssText='width: 12px';}catch(err){sessionStorage.cssError=err.name;}"
                    + "e.style.background='#060';};</script>";
            server.routeFixed("/style-violations", TestHttpServer.Response.html(body)
                    .header("Content-Security-Policy", "style-src 'nonce-Allow'; style-src-attr 'none'")
                    .header("Content-Security-Policy-Report-Only", "style-src 'report-sample'"));
            server.start();
            panel.setPage(server.url("/style-violations"));
            FrameTestSupport.awaitStored(panel, "cssError", "SecurityError");
            FrameTestSupport.awaitPixel(panel, 15, 10, 0x006600, "allowed stylesheet and CSS property edit affect rendering");
            FrameTestSupport.awaitPixel(panel, 20, 45, 0x000000, "blocked SVG styling does not affect drawing");
            FrameTestSupport.awaitStored(panel, "cssSample", "width: 12px");
            FrameTestSupport.awaitStored(panel, "styleViolations", "allowed:report:style-src-elem=1|blocked:enforce:style-src-elem=1|"
                    + "blocked:report:style-src-elem=1|document:enforce:style-src=1|document:report:style-src=1|"
                    + "probe:enforce:style-src-attr=2|probe:report:style-src-attr=2|shape:enforce:style-src-attr=1|"
                    + "shape:report:style-src-attr=1|vector:enforce:style-src-elem=1|vector:report:style-src-elem=1");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Exercises all script-supplied string compilation entry points and normal callbacks.
     * 스크립트 제공 문자열을 컴파일하는 모든 진입점과 일반 콜백을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testScriptStringCompilationUsesTheGlobalDirective() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(380, 150);
        try {
            String body = "<!doctype html><script nonce='Allowed'>"
                    + "function result(f){try{return f();}catch(e){return e instanceof EvalError ? e.name : 'wrong-'+e.name;}}"
                    + "var o={}; var callbacks=[function(){return eval('2+3');},function(){return (0,eval)('3+4');},"
                    + "function(){return Function('return 9')();},"
                    + "function(){return typeof new ((function*(){}).constructor)('yield 11');},"
                    + "function(){return typeof (async function(){}).constructor('return 12');},"
                    + "function(){return typeof new ((async function*(){}).constructor)('yield 13');}];"
                    + "sessionStorage.evalResult=callbacks.map(result).concat([eval(o)===o,(0,eval)(o)===o,location.pathname]).join('|');"
                    + "var conversions=0;var id=setTimeout({toString:function(){conversions++;return \"sessionStorage.timeout='yes'\";}},0);"
                    + "var repeat=setInterval(\"sessionStorage.interval='yes'\",0);"
                    + "setTimeout(function(){clearInterval(repeat);sessionStorage.timerResult="
                    + "[id>0,repeat>0,conversions,!!sessionStorage.timeout,!!sessionStorage.interval,location.pathname].join('|');},25);</script>";
            server.routeFixed("/deny", TestHttpServer.Response.html(body).header("Content-Security-Policy",
                    "default-src 'none'; script-src-elem 'nonce-Allowed' 'unsafe-eval'"));
            server.routeFixed("/allow", TestHttpServer.Response.html(body).header("Content-Security-Policy",
                    "default-src 'none'; script-src 'nonce-Allowed' 'UNSAFE-EVAL'; script-src-attr 'none'"));
            server.routeFixed("/multiple", TestHttpServer.Response.html(body).header("Content-Security-Policy",
                    "script-src 'nonce-Allowed' 'unsafe-eval', script-src 'nonce-Allowed' 'wasm-unsafe-eval'"));
            server.start();
            panel.setPage(server.url("/deny"));
            String denied = "EvalError|EvalError|EvalError|EvalError|EvalError|EvalError|true|true";
            FrameTestSupport.awaitStored(panel, "evalResult", denied + "|/deny");
            FrameTestSupport.awaitStored(panel, "timerResult", "false|false|1|false|false|/deny");
            panel.setPage(server.url("/multiple"));
            FrameTestSupport.awaitStored(panel, "evalResult", denied + "|/multiple");
            FrameTestSupport.awaitStored(panel, "timerResult", "false|false|1|false|false|/multiple");
            panel.setPage(server.url("/allow"));
            FrameTestSupport.awaitStored(panel, "evalResult", "5|7|9|function|function|function|true|true|/allow");
            FrameTestSupport.awaitStored(panel, "timerResult", "true|true|1|true|true|/allow");
        } finally {
            panel.dispose();
            server.stop();
        }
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

    /** Verifies the style element policy during parsing and during nonce and text changes.
     * 파싱 중 및 nonce·텍스트 변경 후의 style 요소 정책을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testStyleElementsCheckNonceAndHashBeforeAssociation() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(410, 170);
        try {
            String hashed = "\n#probe{color:#008800}\n";
            server.routeFixed("/ignored.css", new TestHttpServer.Response(200).text("text/css", "body{background:#f00}"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><style>@import '/ignored.css';</style>"
                    + "<style id='hashed'>" + hashed + "</style>"
                    + "<style id='dynamic'>#probe{color:#0000aa}</style><div id='probe'>text</div>"
                    + "<script>window.onload=function(){var probe=document.getElementById('probe'),"
                    + "s=document.getElementById('dynamic'),h=document.getElementById('hashed');"
                    + "var before=getComputedStyle(probe).color, beforeSheet=s.sheet===null;"
                    + "s.setAttribute('nonce','Allowed');var granted=getComputedStyle(probe).color,grantedSheet=s.sheet!==null;"
                    + "s.removeAttribute('nonce');var revoked=getComputedStyle(probe).color,revokedSheet=s.sheet===null;"
                    + "h.textContent='#probe{color:#ff0000}';var mutated=getComputedStyle(probe).color;"
                    + "sessionStorage.styleSheetPolicy=[before,beforeSheet,granted,grantedSheet,revoked,revokedSheet,mutated].join('|');};</script>")
                    .header("Content-Security-Policy", "style-src 'self' 'nonce-Allowed' 'sha256-"
                            + SubresourceIntegrity.inlineDigest("sha256", hashed) + "'"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "styleSheetPolicy", "rgb(0, 136, 0)|true|rgb(0, 0, 170)|true|rgb(0, 136, 0)|true|rgb(0, 0, 0)");
            Check.equal(0, server.count("/ignored.css"), "blocked style never processes an import");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks style element CSP in actual rendering with JavaScript disabled.
     * JavaScript를 끈 실제 렌더링에서 style 요소 CSP를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testStyleElementPolicyWorksWithoutScripts() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 160);
        try {
            panel.setJavascriptEnabled(false);
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><style nonce='Allowed'>body{margin:0}"
                    + "#probe{width:45px;height:30px;background:#093}</style>"
                    + "<style>#probe{background:#d00}</style><div id='probe'></div>")
                    .header("Content-Security-Policy", "style-src 'nonce-Allowed'"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitPixel(panel, 10, 10, 0x009933, "only the permitted style sheet is visible");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Distinguishes text supplied through the style attribute from applied CSSOM declarations.
     * style 속성으로 넣은 텍스트와 적용하는 CSSOM 선언을 구분한다.
     * @throws Exception on failure / 실패 시 */
    public void testStyleAttributePolicyAndCssomEdits() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(410, 170);
        try {
            String allowed = "color:#080";
            String blocked = "color:#f00;width:133px";
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><div id='blocked' style=\"" + blocked + "\">b</div>"
                    + "<div id='allowed' style=\"" + allowed + "\">a</div>"
                    + "<script>window.onload=function(){var b=document.getElementById('blocked'),a=document.getElementById('allowed');"
                    + "var out=[getComputedStyle(b).color,b.getAttribute('style'),b.style.length,getComputedStyle(a).color];"
                    + "b.style.color='#00f';out.push(getComputedStyle(b).color,b.style.width);"
                    + "b.setAttribute('style',b.getAttribute('style'));out.push(getComputedStyle(b).color);"
                    + "a.getAttributeNode('style').value='color:#f00';out.push(getComputedStyle(a).color);"
                    + "a.style.cssText='color:#650';out.push(getComputedStyle(a).color);"
                    + "a.removeAttribute('style');out.push(getComputedStyle(a).color);"
                    + "sessionStorage.styleAttrPolicy=out.join('|');};</script>")
                    .header("Content-Security-Policy", "style-src-attr 'unsafe-hashes' 'sha256-"
                            + SubresourceIntegrity.inlineDigest("sha256", allowed) + "'"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "styleAttrPolicy", "rgb(0, 0, 0)|" + blocked + "|0|rgb(0, 136, 0)|rgb(0, 0, 255)||"
                    + "rgb(0, 0, 0)|rgb(0, 0, 0)|rgb(102, 85, 0)|rgb(0, 0, 0)");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Tests CSSOM rules and declaration strings independently of individual property edits.
     * CSSOM 규칙·선언 문자열과 개별 속성 편집을 각각 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testCssomStringEvaluationUsesTheGlobalStyleDirective() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(410, 170);
        try {
            String body = "<!doctype html><style id='sheet' nonce='Allowed'>#probe{color:#008800}"
                    + "@media all{#probe{height:10px}}@keyframes change{from{opacity:1}}@page :left{size:a4}</style>"
                    + "<div id='probe'>probe</div><script nonce='Allowed'>"
                    + "var e=document.getElementById('probe'),sheet=document.getElementById('sheet').sheet;"
                    + "var r=sheet.cssRules[0],g=sheet.cssRules[1],k=sheet.cssRules[2],p=sheet.cssRules[3];"
                    + "var own=new CSSStyleSheet(), results=[];"
                    + "function test(f){try{f();results.push('ok');}catch(error){results.push(error.name);}}"
                    + "test(function(){e.style.cssText='width:18px';});"
                    + "test(function(){e.style='width:19px';});"
                    + "test(function(){r.style.cssText='color:red';});"
                    + "test(function(){r.style='color:orange';});"
                    + "test(function(){r.selectorText='#other';});"
                    + "test(function(){p.selectorText=':right';});"
                    + "test(function(){g.insertRule('b{color:blue}',1);});"
                    + "test(function(){k.appendRule('to{opacity:0}');});"
                    + "test(function(){sheet.insertRule('b{margin:0}',4);});"
                    + "test(function(){sheet.addRule('b','padding:0');});"
                    + "test(function(){own.replaceSync('div{margin:0}');});"
                    + "e.style.setProperty('color','#0000ff');r.style.paddingLeft='3px';"
                    + "function finish(value){results.push(value, r.selectorText, p.selectorText, sheet.cssRules.length,"
                    + "g.cssRules.length,k.cssRules.length,own.cssRules.length,e.style.width,getComputedStyle(e).color,r.style.paddingLeft);"
                    + "sessionStorage.cssStrings=results.join('|');}"
                    + "own.replace('h1{margin:0}').then(function(){finish('ok');},function(error){finish(error.name);});</script>";
            server.routeFixed("/denied-css", TestHttpServer.Response.html(body).header("Content-Security-Policy",
                    "default-src 'none'; script-src 'nonce-Allowed' 'unsafe-eval'; style-src-elem 'nonce-Allowed' 'unsafe-eval'"));
            server.routeFixed("/allowed-css", TestHttpServer.Response.html(body).header("Content-Security-Policy",
                    "default-src 'none'; script-src 'nonce-Allowed'; style-src 'nonce-Allowed' 'unsafe-eval'; style-src-attr 'none'"));
            server.start();
            panel.setPage(server.url("/denied-css"));
            FrameTestSupport.awaitStored(panel, "cssStrings", "SecurityError|SecurityError|SecurityError|SecurityError|SecurityError|SecurityError|"
                    + "SecurityError|SecurityError|SecurityError|SecurityError|SecurityError|SecurityError|#probe|:left|4|1|1|0||rgb(0, 0, 255)|3px");
            panel.setPage(server.url("/allowed-css"));
            FrameTestSupport.awaitStored(panel, "cssStrings", "ok|ok|ok|ok|ok|ok|ok|ok|ok|ok|ok|ok|#other|:right|6|2|2|1|19px|rgb(0, 0, 255)|3px");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Applies style CSP when SVG markup is serialized for drawing.
     * 그리기 위해 SVG 마크업을 직렬화할 때 스타일 CSP를 적용한다.
     * @throws Exception on failure / 실패 시 */
    public void testSvgRenderingKeepsOnlyPermittedStyles() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(300, 100);
        try {
            String style = "<style nonce='Allowed'>rect{fill:#093}</style><style>rect{fill:#00f}</style>"
                    + "<rect id='shape' width='60' height='40' style='fill:#d00'/>";
            server.routeFixed("/vector", new TestHttpServer.Response(200).text("image/svg+xml",
                    "<svg xmlns='http://www.w3.org/2000/svg' width='60' height='40'>" + style + "</svg>")
                    .header("Content-Security-Policy", "style-src 'nonce-Allowed'"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><style nonce='Allowed'>body{margin:0}"
                    + "svg,object{position:absolute;display:block;top:0}object{left:80px}</style><body>"
                    + "<svg width='60' height='40'>" + style + "</svg>"
                    + "<object id='external' width='60' height='40' data='/vector'></object>"
                    + "<script>window.onload=function(){var doc=document.getElementById('external').contentDocument;"
                    + "sessionStorage.svgStyleSource=doc.getElementById('shape').getAttribute('style');};</script>")
                    .header("Content-Security-Policy", "style-src 'nonce-Allowed'"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitPixel(panel, 20, 20, 0x009933, "inline SVG uses its only permitted stylesheet");
            FrameTestSupport.awaitPixel(panel, 100, 20, 0x009933, "SVG document uses its own policy");
            FrameTestSupport.awaitStored(panel, "svgStyleSource", "fill:#d00");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies inherited policy on srcdoc and a blank child written by its parent.
     * srcdoc 및 부모가 작성한 빈 하위 문서의 상속 정책을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testLocalFrameDocumentsInheritInlinePolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(360, 180);
        try {
            String srcdoc = "&lt;style nonce='Allowed'&gt;body{margin:0}div{height:32px;background:#080}&lt;/style&gt;"
                    + "&lt;style&gt;div{background:#f00}&lt;/style&gt;&lt;div&gt;&lt;/div&gt;"
                    + "&lt;script&gt;sessionStorage.srcdocDenied='ran';&lt;/script&gt;"
                    + "&lt;script nonce='Allowed'&gt;sessionStorage.srcdocAllowed='ran';&lt;/script&gt;";
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><style nonce='Allowed'>body{margin:0}iframe{display:block;border:0}</style>"
                    + "<iframe srcdoc=\"" + srcdoc + "\" width='65' height='40'></iframe>"
                    + "<iframe id='blank' width='65' height='40'></iframe>"
                    + "<script nonce='Allowed'>window.onload=function(){var d=document.getElementById('blank').contentDocument;"
                    + "d.open();d.write(\"<script>sessionStorage.blankDenied='ran';<\\/script>"
                    + "<script nonce='Allowed'>sessionStorage.blankAllowed='ran';<\\/script>\");d.close();"
                    + "sessionStorage.inherited=[sessionStorage.srcdocAllowed,!!sessionStorage.srcdocDenied,"
                    + "sessionStorage.blankAllowed,!!sessionStorage.blankDenied].join('|');};</script>")
                    .header("Content-Security-Policy", "script-src 'nonce-Allowed'; style-src 'nonce-Allowed'"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "inherited", "ran|false|ran|false");
            FrameTestSupport.awaitPixel(panel, 15, 15, 0x008800, "srcdoc also inherits the style policy");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies policy inheritance when the page loads blob documents in frame and object contexts.
     * 페이지가 프레임과 object 문맥에 blob 문서를 읽을 때 정책 상속을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testBlobFrameAndObjectInheritInitiatingPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(360, 180);
        try {
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><iframe id='frame'></iframe><object id='object'></object>"
                    + "<script nonce='Allowed'>function uri(key){var html=\"<script>sessionStorage.localDenied='ran';<\\/script>"
                    + "<script nonce='Allowed'>sessionStorage[\"+JSON.stringify(key)+\"]=String(!sessionStorage.localDenied);<\\/script>\";"
                    + "return URL.createObjectURL(new Blob([html],{type:'text/html'}));}"
                    + "window.onload=function(){document.getElementById('frame').src=uri('blobFrame');"
                    + "document.getElementById('object').data=uri('blobObject');};</script>")
                    .header("Content-Security-Policy", "script-src 'nonce-Allowed'"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "blobFrame", "true");
            FrameTestSupport.awaitStored(panel, "blobObject", "true");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Uses the navigating document's CSP even when a different same-origin document created the blob URL.
     * 같은 오리진의 다른 문서가 blob URL을 만들었을 때도 탐색 시작 문서의 CSP를 사용한다.
     * @throws Exception on failure / 실패 시 */
    public void testTopLevelBlobUsesInitiatorRatherThanCreatorPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(360, 180);
        try {
            server.routeFixed("/creator", TestHttpServer.Response.html("<script nonce='Creator'>var html="
                    + "\"<script nonce='Creator'>sessionStorage.blobCreator='ran';<\\/script>"
                    + "<script nonce='Initiator'>sessionStorage.blobInitiator=String(!sessionStorage.blobCreator);<\\/script>\";"
                    + "window.createdUrl=URL.createObjectURL(new Blob([html],{type:'text/html'}));</script>")
                    .header("Content-Security-Policy", "script-src 'nonce-Creator'"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><iframe id='creator' src='/creator'></iframe>"
                    + "<script nonce='Initiator'>window.onload=function(){location.href=document.getElementById('creator').contentWindow.createdUrl;};</script>")
                    .header("Content-Security-Policy", "script-src 'nonce-Initiator'"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "blobInitiator", "true");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
