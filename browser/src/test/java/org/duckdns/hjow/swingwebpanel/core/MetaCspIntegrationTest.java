package org.duckdns.hjow.swingwebpanel.core;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.media.audio.testkit.AudioKit;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises meta-delivered policy through the normal browser entry point. / 일반 브라우저 진입점에서 meta 전달 정책을 검증한다. */
public final class MetaCspIntegrationTest {
    /** Creates this suite. / 시험 모음을 만든다. */
    public MetaCspIntegrationTest() {
    }

    /** Inherits the current policy into local nested documents while giving HTTP responses their own policies.
     * 로컬 중첩 문서에는 현재 정책을 물려주고 HTTP 응답에는 자체 정책을 사용한다.
     * @throws Exception on failure / 실패 시 */
    public void testLocalFramesAndBlobObjectsInheritActiveMeta() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(380, 165);
        try {
            String body = "<!doctype html><body><iframe id='before'></iframe><script>window.onload=function(){"
                    + "function marker(id){var denied=JSON.stringify('untrusted-'+id),status=JSON.stringify('child-'+id);"
                    + "return '<script>sessionStorage['+denied+']=true;<\\/script><script nonce=After>sessionStorage['+status"
                    + "+']=String(!!sessionStorage['+denied+']);<\\/script>';}"
                    + "function write(e,id){e.contentDocument.open();e.contentDocument.write(marker(id));e.contentDocument.close();}"
                    + "write(document.getElementById('before'),'old');"
                    + "function blob(id){return URL.createObjectURL(new Blob([marker(id)],{type:'text/html'}));}"
                    + "var frameBlob=blob('blob-frame'),objectBlob=blob('blob-object');"
                    + "var m=document.createElement('meta');m.setAttribute('http-equiv','content-security-policy');"
                    + "m.setAttribute('content',\"script-src 'nonce-After'\");document.head.appendChild(m);"
                    + "function child(tag,attr,value){var e=document.createElement(tag);e.setAttribute(attr,value);document.body.appendChild(e);}"
                    + "var blank=document.createElement('iframe');document.body.appendChild(blank);write(blank,'blank');"
                    + "child('iframe','srcdoc',marker('srcdoc'));child('iframe','src',frameBlob);"
                    + "child('object','data',objectBlob);child('iframe','src','/independent');};</script>";
            server.routeFixed("/frames-meta", TestHttpServer.Response.html(body));
            server.routeFixed("/independent", TestHttpServer.Response.html("<script>sessionStorage['child-http']='ran';</script>"));
            server.start();
            panel.setPage(server.url("/frames-meta"));
            FrameTestSupport.awaitStored(panel, "child-old", "true");
            FrameTestSupport.awaitStored(panel, "child-blank", "false");
            FrameTestSupport.awaitStored(panel, "child-srcdoc", "false");
            FrameTestSupport.awaitStored(panel, "child-blob-frame", "false");
            FrameTestSupport.awaitStored(panel, "child-blob-object", "false");
            FrameTestSupport.awaitStored(panel, "child-http", "ran");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Restores response policy and reprocesses parser meta when the page source is replayed.
     * 페이지 원문을 다시 읽을 때 응답 정책을 복원하고 파서의 meta를 다시 처리한다.
     * @throws Exception on failure / 실패 시 */
    public void testHistoryAndForcedRefreshReapplyMetaFromOriginalMarkup() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(380, 165);
        try {
            String body = "<!doctype html><head><script nonce='Allow'>"
                    + "var visit=Number(sessionStorage.visit||0)+1;sessionStorage.visit=visit;"
                    + "sessionStorage['before-'+visit]=eval('6*7');</script>"
                    + "<meta http-equiv='content-security-policy' content=\"script-src 'nonce-Allow'\">"
                    + "<script nonce='Allow'>try{eval('1');}catch(e){sessionStorage['after-'+visit]=e.name;}"
                    + "if(visit===1){var m=document.createElement('meta');m.setAttribute('http-equiv','content-security-policy');"
                    + "m.setAttribute('content',\"connect-src 'none'\");document.head.appendChild(m);}"
                    + "fetch('/connect').then(function(r){return r.text();}).then(function(text){sessionStorage['fetch-'+visit]=text;},"
                    + "function(){sessionStorage['fetch-'+visit]='blocked';});</script>";
            server.routeFixed("/history-meta", TestHttpServer.Response.html(body)
                    .header("Content-Security-Policy", "script-src 'nonce-Allow' 'unsafe-eval'").header("Cache-Control", "max-age=3600"));
            server.routeFixed("/elsewhere", TestHttpServer.Response.html("<script>sessionStorage.elsewhere='ran';</script>"));
            server.routeFixed("/connect", TestHttpServer.Response.ok("text/plain", "allowed"));
            server.start();
            panel.setPage(server.url("/history-meta"));
            FrameTestSupport.awaitStored(panel, "after-1", "EvalError");
            FrameTestSupport.awaitStored(panel, "fetch-1", "blocked");
            panel.setPage(server.url("/elsewhere"));
            FrameTestSupport.awaitStored(panel, "elsewhere", "ran");
            panel.back();
            FrameTestSupport.awaitStored(panel, "before-2", "42");
            FrameTestSupport.awaitStored(panel, "after-2", "EvalError");
            FrameTestSupport.awaitStored(panel, "fetch-2", "allowed");
            Check.equal(1, server.count("/history-meta"), "history reapplies the meta from cached response bytes");
            panel.refresh(true);
            FrameTestSupport.awaitStored(panel, "before-3", "42");
            FrameTestSupport.awaitStored(panel, "after-3", "EvalError");
            FrameTestSupport.awaitStored(panel, "fetch-3", "allowed");
            Check.equal(2, server.count("/history-meta"), "forced refresh reads the response again");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Retains a pending font or audio request while limiting new uses of the same URL.
     * 대기 중인 글꼴 또는 오디오 요청을 유지하면서 같은 URL의 새 사용을 제한한다.
     * @throws Exception on failure / 실패 시 */
    public void testPendingFontAndAudioRequestsKeepTheirStartPolicy() throws Exception {
        final byte[] font = WebFontIntegrationTest.jreFont();
        if (font == null) {
            Check.skip("the JRE has no lib/fonts/LucidaSansRegular.ttf");
            return;
        }
        final TestHttpServer server = new TestHttpServer();
        final CountDownLatch fontStarted = new CountDownLatch(1);
        final CountDownLatch releaseFont = new CountDownLatch(1);
        SwingWebPanel panel = FrameTestSupport.newPanel(370, 145);
        try {
            server.route("/font.ttf", new TestHttpServer.Handler() {
                /** Holds the first face's response until the document applies its meta. / 문서가 meta를 적용할 때까지 첫 글꼴 면의 응답을 보류한다.
                 * @param request HTTP request / HTTP 요청
                 * @return delayed font response / 지연한 글꼴 응답
                 * @throws Exception on interruption / 인터럽트 시 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    fontStarted.countDown();
                    Check.isTrue(releaseFont.await(20, TimeUnit.SECONDS), "the document should install its policy");
                    return new TestHttpServer.Response(200).bytes("font/ttf", font).header("Cache-Control", "max-age=3600");
                }
            });
            server.route("/wait-font", new TestHttpServer.Handler() {
                /** Waits for the first face request on a separate connection. / 별도 연결에서 첫 글꼴 면의 요청을 기다린다.
                 * @param request HTTP request / HTTP 요청
                 * @return completion indication / 완료 표시
                 * @throws Exception on interruption / 인터럽트 시 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    Check.isTrue(fontStarted.await(20, TimeUnit.SECONDS), "the first font should start");
                    return TestHttpServer.Response.ok("text/plain", "ready");
                }
            });
            server.routeFixed("/tone.wav", new TestHttpServer.Response(200)
                    .bytes("audio/wav", AudioKit.wav(1, 1, 8000, 16, new byte[1600], -1)).header("Cache-Control", "max-age=3600"));
            String body = "<!doctype html><head><style>@font-face {font-family:Early;src:url('/font.ttf');font-display:swap;}"
                    + "#earlyText,#lateText {display:inline-block;font-size:24px;}</style></head>"
                    + "<p><span id='earlyText' style='font-family:Early,monospace'>iiiiiiii</span></p>"
                    + "<audio src='/tone.wav' preload='metadata' onloadedmetadata=\"sessionStorage.earlyAudio='ready'\"></audio>"
                    + "<script>document.addEventListener('securitypolicyviolation',function(e){"
                    + "if(e.effectiveDirective==='font-src')sessionStorage.lateFont=e.blockedURI;});"
                    + "fetch('/wait-font').then(function(){var m=document.createElement('meta');m.setAttribute('http-equiv','content-security-policy');"
                    + "m.setAttribute('content',\"font-src 'none'; media-src 'none'\");document.head.appendChild(m);"
                    + "var late=document.createElement('style');late.textContent=\"@font-face {font-family:Late;src:url('/font.ttf');font-display:swap;}\";"
                    + "document.head.appendChild(late);var sample=document.createElement('span');sample.id='lateText';"
                    + "sample.style.fontFamily='Late,monospace';sample.textContent='iiiiiiii';document.body.appendChild(sample);"
                    + "var a=document.createElement('audio');a.onerror=function(){sessionStorage.lateAudio='blocked';};a.src='/tone.wav';document.body.appendChild(a);"
                    + "var early=document.getElementById('earlyText'),original=early.getBoundingClientRect().width;"
                    + "function poll(){var width=early.getBoundingClientRect().width;if(width===original){setTimeout(poll,10);return;}"
                    + "sessionStorage.fontWidth=[width>0,sample.getBoundingClientRect().width===original].join('|');}setTimeout(poll,10);"
                    + "sessionStorage.mediaMeta='set';});</script>";
            server.routeFixed("/fonts-media", TestHttpServer.Response.html(body));
            server.start();
            panel.setPage(server.url("/fonts-media"));
            FrameTestSupport.awaitStored(panel, "mediaMeta", "set");
            releaseFont.countDown();
            FrameTestSupport.awaitStored(panel, "lateFont", server.url("/font.ttf"));
            FrameTestSupport.awaitStored(panel, "fontWidth", "true|true");
            FrameTestSupport.awaitStored(panel, "earlyAudio", "ready");
            FrameTestSupport.awaitStored(panel, "lateAudio", "blocked");
            Check.equal(1, server.count("/font.ttf"), "only the earlier font face reaches the server");
            Check.equal(1, server.count("/tone.wav"), "only the earlier audio element reaches the server");
        } finally {
            releaseFont.countDown();
            panel.dispose();
            server.stop();
        }
    }

    /** Distinguishes fresh prefetch and dynamically submitted link declarations after meta.
     * meta 이후 새 prefetch와 동적으로 제출한 링크 선언을 구분한다.
     * @throws Exception on failure / 실패 시 */
    public void testDynamicPreloadAndNewPrefetchUseTheirOwnPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(370, 145);
        try {
            String body = "<!doctype html><body><p id='probe'>probe</p><script>"
                    + "function link(rel,href,type,ok,bad){var n=document.createElement('link');n.rel=rel;n.href=href;"
                    + "if(type)n.setAttribute('as',type);n.onload=ok;n.onerror=bad;document.head.appendChild(n);return n;}"
                    + "link('prefetch','/prefetched',null,function(){"
                    + "var s=link('stylesheet','/dynamic.css'),pre=link('preload','/dynamic.png','image',function(){sessionStorage.earlyDynamicHint='loaded';});"
                    + "var m=document.createElement('meta');m.setAttribute('http-equiv','content-security-policy');"
                    + "m.setAttribute('content',\"default-src 'none'\");document.head.appendChild(m);"
                    + "var fresh=link('stylesheet','/dynamic.css');"
                    + "link('preload','/dynamic.png','image',null,function(){sessionStorage.lateDynamicHint='blocked';});"
                    + "link('prefetch','/prefetched',null,null,function(){sessionStorage.latePrefetch='blocked';});"
                    + "function poll(){if(!s.sheet){setTimeout(poll,10);return;}sessionStorage.dynamicSheet=[!!s.sheet,!fresh.sheet,"
                    + "getComputedStyle(document.getElementById('probe')).color].join('|');}setTimeout(poll,10);});</script>";
            server.routeFixed("/dynamic-links", TestHttpServer.Response.html(body));
            server.routeFixed("/prefetched", TestHttpServer.Response.ok("text/plain", "hint").header("Cache-Control", "max-age=3600"));
            server.routeFixed("/dynamic.css", TestHttpServer.Response.ok("text/css", "#probe {color:green;}"));
            server.routeFixed("/dynamic.png", TestHttpServer.Response.ok("image/png", "hint"));
            server.start();
            panel.setPage(server.url("/dynamic-links"));
            FrameTestSupport.awaitStored(panel, "dynamicSheet", "true|true|rgb(0, 128, 0)");
            FrameTestSupport.awaitStored(panel, "earlyDynamicHint", "loaded");
            FrameTestSupport.awaitStored(panel, "lateDynamicHint", "blocked");
            FrameTestSupport.awaitStored(panel, "latePrefetch", "blocked");
            Check.equal(1, server.count("/prefetched"), "fresh prefetch is checked before reusing a completion");
            Check.equal(1, server.count("/dynamic.css"), "only the earlier stylesheet is fetched");
            Check.equal(1, server.count("/dynamic.png"), "only the earlier image preload is fetched");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Preserves accepted HTML and SVG CSS until the owning source is edited.
     * 허용한 HTML과 SVG의 CSS를 소유 원문을 편집할 때까지 보존한다.
     * @throws Exception on failure / 실패 시 */
    public void testInlineStylesKeepEarlierDecisionsAndRecheckSourceEdits() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(360, 140);
        try {
            String body = "<!doctype html><head><style id='parserStyle'>#parsed {color:red;}</style></head><body>"
                    + "<p id='parsed'>parsed</p><p id='attribute' style='color:blue'>attribute</p><p id='dynamic'>dynamic</p>"
                    + "<svg width='22' height='20' style='position:absolute;left:8px;top:80px'>"
                    + "<rect width='22' height='20' style='fill:#009966'/></svg>"
                    + "<script>var early=document.createElement('style');early.textContent=\"@import '/dynamic-import.css';\";"
                    + "document.head.appendChild(early);var m=document.createElement('meta');m.setAttribute('http-equiv','content-security-policy');"
                    + "m.setAttribute('content',\"style-src 'none'\");document.head.appendChild(m);</script>"
                    + "<style>#parsed {color:yellow;} #dynamic {color:yellow;}</style>"
                    + "<script>window.onload=function(){var parsed=document.getElementById('parsed'),attribute=document.getElementById('attribute'),"
                    + "dynamic=document.getElementById('dynamic');function color(node){return getComputedStyle(node).color;}"
                    + "sessionStorage.inlineBefore=[color(parsed),color(attribute),color(dynamic)].join('|');"
                    + "document.getElementById('parserStyle').textContent='#parsed {color:yellow;}';attribute.setAttribute('style','color:blue');"
                    + "sessionStorage.inlineAfter=[color(parsed),color(attribute),color(dynamic)].join('|');"
                    + "attribute.style.color='red';sessionStorage.inlineCssom=color(attribute);};</script>";
            server.routeFixed("/inline", TestHttpServer.Response.html(body));
            server.routeFixed("/dynamic-import.css", TestHttpServer.Response.ok("text/css", "#dynamic {color:green;}"));
            server.start();
            panel.setPage(server.url("/inline"));
            FrameTestSupport.awaitStored(panel, "inlineBefore", "rgb(255, 0, 0)|rgb(0, 0, 255)|rgb(0, 128, 0)");
            FrameTestSupport.awaitStored(panel, "inlineAfter", "rgb(0, 0, 0)|rgb(0, 0, 0)|rgb(0, 128, 0)");
            FrameTestSupport.awaitStored(panel, "inlineCssom", "rgb(255, 0, 0)");
            FrameTestSupport.awaitPixel(panel, 14, 86, 0x009966, "SVG source prepared before meta still paints");
            Check.equal(1, server.count("/dynamic-import.css"), "the detached-then-inserted style retains its import policy");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Keeps accepted image and object responses tied to the elements that selected them.
     * 허용한 이미지와 object 응답을 각 응답을 선택한 요소와 계속 연결한다.
     * @throws Exception on failure / 실패 시 */
    public void testImagesObjectsAndCanvasKeepTheSelectedResource() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(390, 165);
        try {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(7, 5, BufferedImage.TYPE_INT_RGB), "png", png);
            server.routeFixed("/pixel.png", TestHttpServer.Response.ok("image/png", "").bytes("image/png", png.toByteArray()));
            server.routeFixed("/old-object", TestHttpServer.Response.html("<p id='child'>child</p>"));
            server.routeFixed("/new.png", TestHttpServer.Response.ok("image/png", "").bytes("image/png", png.toByteArray()));
            String body = "<!doctype html><body><img id='old' src='/pixel.png'><object id='oldObject' data='/old-object'></object>"
                    + "<canvas id='canvas' width='10' height='10'></canvas><script>"
                    + "var ids=[];document.addEventListener('securitypolicyviolation',function(e){ids.push(e.effectiveDirective+'='+e.blockedURI);"
                    + "sessionStorage.imageViolations=ids.slice().sort().join('|');});"
                    + "var m=document.createElement('meta');m.setAttribute('http-equiv','content-security-policy');"
                    + "m.setAttribute('content',\"img-src 'none'; object-src 'none'\");document.head.appendChild(m);</script>"
                    + "<img id='same' src='/pixel.png' onerror=\"sessionStorage.newImage='blocked'\">"
                    + "<object id='sameObject' data='/old-object' onerror=\"sessionStorage.newObject='blocked'\"><b>fallback</b></object>"
                    + "<script>window.onload=function(){var old=document.getElementById('old'),same=document.getElementById('same'),"
                    + "o=document.getElementById('oldObject'),n=document.getElementById('sameObject'),"
                    + "ctx=document.getElementById('canvas').getContext('2d');ctx.drawImage(old,0,0);"
                    + "sessionStorage.imageDecisions=[old.naturalWidth,same.naturalWidth,ctx.getImageData(0,0,1,1).data[3],"
                    + "!!o.contentDocument.getElementById('child'),n.contentDocument===null].join('|');"
                    + "old.onerror=function(){sessionStorage.updatedImage=[old.naturalWidth,old.complete].join('|');};old.src='/new.png';};</script>";
            server.routeFixed("/images", TestHttpServer.Response.html(body));
            server.start();
            panel.setPage(server.url("/images"));
            FrameTestSupport.awaitStored(panel, "newImage", "blocked");
            FrameTestSupport.awaitStored(panel, "newObject", "blocked");
            FrameTestSupport.awaitStored(panel, "imageDecisions", "7|0|255|true|true");
            FrameTestSupport.awaitStored(panel, "updatedImage", "0|true");
            FrameTestSupport.awaitStored(panel, "imageViolations", "img-src=" + server.url("/new.png")
                    + "|img-src=" + server.url("/pixel.png") + "|object-src=" + server.url("/old-object"));
            Check.equal(1, server.count("/pixel.png"), "only the early image reached the server");
            Check.equal(1, server.count("/old-object"), "only the early object reached the server");
            Check.equal(0, server.count("/new.png"), "source changes use the active policy");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Relates stylesheet imports and preload events to the policy of each declaration.
     * 시트의 가져오기와 선행 링크 이벤트에 각 선언 시점의 정책을 적용한다.
     * @throws Exception on failure / 실패 시 */
    public void testStylesAndTypedPreloadsKeepTheirDeclarationPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(380, 135);
        try {
            String body = "<!doctype html><head><script>var violations=[];document.addEventListener('securitypolicyviolation',function(e){"
                    + "violations.push(e.effectiveDirective+'='+e.blockedURI);sessionStorage.linkViolations=violations.slice().sort().join('|');});</script>"
                    + "<link id='first' rel='stylesheet' href='/before.css'>"
                    + "<link rel='preload' as='image' href='/pre-before.png' onload=\"sessionStorage.beforeHint='loaded'\">"
                    + "<meta http-equiv='content-security-policy' content=\"style-src 'none'; img-src 'none'; font-src 'none'\">"
                    + "<link id='again' rel='stylesheet' href='/before.css'><link rel='stylesheet' href='/blocked.css'>"
                    + "<link rel='preload' as='image' href='/pre-after.png' onerror=\"sessionStorage.afterImageHint='blocked'\">"
                    + "<link rel='preload' as='font' href='/pre-after.woff' crossorigin onerror=\"sessionStorage.afterFontHint='blocked'\">"
                    + "</head><body><p id='probe'>text</p><script>window.onload=function(){sessionStorage.styleResult=["
                    + "!!document.getElementById('first').sheet,!document.getElementById('again').sheet,"
                    + "getComputedStyle(document.getElementById('probe')).color].join('|');};</script>";
            server.routeFixed("/style-and-preload", TestHttpServer.Response.html(body));
            server.routeFixed("/before.css", TestHttpServer.Response.ok("text/css", "@import '/before-import.css';"));
            server.routeFixed("/before-import.css", TestHttpServer.Response.ok("text/css", "#probe { color: red; }"));
            server.routeFixed("/blocked.css", TestHttpServer.Response.ok("text/css", "#probe { color: blue; }"));
            server.routeFixed("/pre-before.png", TestHttpServer.Response.ok("image/png", "placeholder"));
            server.start();
            panel.setPage(server.url("/style-and-preload"));
            FrameTestSupport.awaitStored(panel, "beforeHint", "loaded");
            FrameTestSupport.awaitStored(panel, "afterImageHint", "blocked");
            FrameTestSupport.awaitStored(panel, "afterFontHint", "blocked");
            FrameTestSupport.awaitStored(panel, "styleResult", "true|true|rgb(255, 0, 0)");
            FrameTestSupport.awaitStored(panel, "linkViolations", "font-src=" + server.url("/pre-after.woff")
                    + "|img-src=" + server.url("/pre-after.png") + "|style-src-elem=" + server.url("/before.css")
                    + "|style-src-elem=" + server.url("/blocked.css"));
            Check.equal(1, server.count("/before.css"), "the later stylesheet did not fetch the same address again");
            Check.equal(1, server.count("/before-import.css"), "the early sheet's import was retained");
            Check.equal(0, server.count("/blocked.css"), "late stylesheet was denied before networking");
            Check.equal(0, server.count("/pre-after.png"), "late image preload was denied before networking");
            Check.equal(0, server.count("/pre-after.woff"), "late font preload was denied before networking");
        } finally {
            panel.dispose();
            server.stop();
        }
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

    /** Applies the submission policy to classic scripts, module entries and previously loaded preload responses.
     * 일반 스크립트, 모듈 진입점 및 선행 응답의 소비에 제출 시점 정책을 적용한다.
     * @throws Exception on failure / 실패 시 */
    public void testExternalScriptsAndModuleMapUseTheirSubmissionPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(380, 135);
        try {
            server.routeFixed("/classic-first.js", TestHttpServer.Response.ok("text/javascript", "sessionStorage.classicBefore='yes'"));
            server.routeFixed("/module.js", TestHttpServer.Response.ok("text/javascript", "sessionStorage.moduleBefore='yes'; export var value=1;"));
            server.routeFixed("/classic-denied.js", TestHttpServer.Response.ok("text/javascript", "sessionStorage.classicAfter='wrong'"));
            server.routeFixed("/preload.js", TestHttpServer.Response.ok("text/javascript", "sessionStorage.preloadRan='wrong'"));
            server.routeFixed("/dynamic.js", TestHttpServer.Response.ok("text/javascript", "sessionStorage.allowedDynamic='yes'"));
            String body = "<!doctype html><head><script async src='/classic-first.js'></script>"
                    + "<script type='module' src='/module.js'></script><link rel='preload' as='script' href='/preload.js'>"
                    + "<meta http-equiv='content-security-policy' content=\"script-src 'nonce-Allow'\">"
                    + "<script id='moduleDenied' type='module' src='/module.js'></script>"
                    + "<script id='classicDenied' defer src='/classic-denied.js'></script>"
                    + "<script id='preloadDenied' defer src='/preload.js'></script></head><body>"
                    + "<script nonce='Allow'>['moduleDenied','classicDenied','preloadDenied'].forEach(function(id){"
                    + "document.getElementById(id).addEventListener('error',function(){sessionStorage[id]='blocked';});});"
                    + "var dynamic=document.createElement('script');dynamic.setAttribute('nonce','Allow');dynamic.src='/dynamic.js';"
                    + "document.body.appendChild(dynamic);window.onload=function(){sessionStorage.externalOutcome=[sessionStorage.classicBefore,"
                    + "sessionStorage.moduleBefore,sessionStorage.moduleDenied,sessionStorage.classicDenied,sessionStorage.preloadDenied,"
                    + "!sessionStorage.classicAfter,!sessionStorage.preloadRan,sessionStorage.allowedDynamic].join('|');};</script>";
            server.routeFixed("/external", TestHttpServer.Response.html(body));
            server.start();
            panel.setPage(server.url("/external"));
            FrameTestSupport.awaitStored(panel, "externalOutcome", "yes|yes|blocked|blocked|blocked|true|true|yes");
            Check.equal(0, server.count("/classic-denied.js"), "blocked classic script never reached the server");
            Check.equal(1, server.count("/module.js"), "the denied module cannot reuse the first entry load or reach the server");
            Check.equal(1, server.count("/preload.js"), "the pre-meta HTTP request is preserved but post-meta consumption is blocked");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
