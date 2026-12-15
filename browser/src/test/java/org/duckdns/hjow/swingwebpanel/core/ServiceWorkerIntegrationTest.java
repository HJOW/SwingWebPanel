package org.duckdns.hjow.swingwebpanel.core;

import java.util.concurrent.atomic.AtomicInteger;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises Service Worker registration through real Swing documents and network responses. / 실제 Swing 문서와 네트워크 응답을 통해 Service Worker 등록을 검증한다. */
public final class ServiceWorkerIntegrationTest {
    /** Reports the eventual async result to the host harness. / 비동기 처리 결과를 호스트 하네스에 알린다. */
    private static final String REPORT = "<script>function report(v){sessionStorage.setItem('sw-result',String(v));}"
            + "function bad(e){report('ERR:'+e);}window.onerror=bad;</script>";

    /** Constructs the service worker test suite. / 서비스 워커 시험 스위트를 만든다. */
    public ServiceWorkerIntegrationTest() {
    }

    /** Verifies cache-backed install and activate lifetime work, scope lookup and unregister. / 캐시를 사용한 설치·활성화 수명 연장과 스코프 조회 및 등록 해제를 검증한다. */
    public void testInstallActivateAndUnregister() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/app/index", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var c=navigator.serviceWorker,out=[c instanceof ServiceWorkerContainer,c.controller===null];"
                    + "var r=await c.register('/app/sw.js');out.push(r instanceof ServiceWorkerRegistration,r.scope.indexOf('/app/')>0);"
                    + "var ready=await c.ready;out.push(r===ready,ready.active instanceof ServiceWorker,ready.active.state);"
                    + "out.push((await c.getRegistration())===r,(await c.getRegistration('/other'))===undefined,"
                    + "(await c.getRegistrations()).length);var a=await caches.match('/installed'),b=await caches.match('/activated');"
                    + "var prior=r.active;await r.update();out.push(await a.text(),await b.text(),r.active===prior,"
                    + "await r.unregister(),(await c.getRegistrations()).length);report(out.join('|'));"
                    + "})().catch(bad);</script>"));
            server.routeFixed("/app/sw.js", TestHttpServer.Response.ok("text/javascript; charset=utf-8",
                    "self.oninstall=function(e){e.waitUntil(caches.open('sw').then(c=>c.put('/installed',new Response('install'))));};"
                    + "self.onactivate=function(e){e.waitUntil(caches.open('sw').then(c=>c.put('/activated',new Response('activate'))));};"));
            server.start();
            panel.setPage(server.url("/app/index"));
            Check.equal("true|true|true|true|true|true|activated|true|true|1|install|activate|true|true|0", await(panel),
                    "registration is ready only after the activate lifetime work finishes");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Rejects invalid MIME, redirect, and maximum scopes before evaluating a worker. / 워커 평가 전에 잘못된 MIME, 리디렉션 및 최대 스코프를 거부한다. */
    public void testInvalidEntriesAndAllowedScope() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/index", TestHttpServer.Response.html(REPORT + "<script>(async function(){var c=navigator.serviceWorker,out=[];"
                    + "for(var item of [['/badmime.js','/'],['/redirect.js','/'],['/nested/sw.js','/']]){"
                    + "try{await c.register(item[0],{scope:item[1]});out.push('FAIL');}catch(e){out.push(e.name);}}"
                    + "var r=await c.register('/nested/allowed.js',{scope:'/'});out.push(r.scope===location.origin+'/');"
                    + "await c.ready;out.push((await c.getRegistrations()).length);report(out.join('|'));})().catch(bad);</script>"));
            server.routeFixed("/badmime.js", TestHttpServer.Response.ok("text/plain", "self.shouldNotRun=true;"));
            server.routeFixed("/redirect.js", new TestHttpServer.Response(302).header("Location", "/nested/allowed.js"));
            server.routeFixed("/nested/sw.js", TestHttpServer.Response.ok("text/javascript", "self.shouldNotRun=true;"));
            server.routeFixed("/nested/allowed.js", TestHttpServer.Response.ok("text/javascript", "self.allowed=true;")
                    .header("Service-Worker-Allowed", "/"));
            server.start();
            panel.setPage(server.url("/index"));
            Check.equal("TypeError|TypeError|SecurityError|true|1", await(panel), "policy failures prevent registration and response header widens the valid scope");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Serves a navigation and a fetch from the installed cache and bypasses interception for worker fetches. / 설치 캐시로 탐색과 fetch를 제공하고 워커 자신의 가져오기는 가로채기를 우회한다. */
    public void testInterceptNavigationAndControlledRequests() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/register", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var c=navigator.serviceWorker;await c.register('/offline-worker.js');await c.ready;report('registered');"
                    + "})().catch(bad);</script>"));
            String served = REPORT + "<script>(async function(){"
                    + "var saved=await fetch('/virtual-data');var forwarded=await fetch('/proxy');"
                    + "var direct=await fetch('/direct');report([navigator.serviceWorker.controller.state,await saved.text(),"
                    + "await forwarded.text(),await direct.text()].join('|'));})().catch(bad);</script>";
            String source = "self.addEventListener('install',function(e){e.waitUntil(caches.open('offline').then(async function(c){"
                    + "await c.put('/virtual-page',new Response(" + quote(served) + ",{headers:{'content-type':'text/html; charset=utf-8'}}));"
                    + "await c.put('/virtual-data',new Response('cached data'));}));});"
                    + "self.addEventListener('fetch',function(e){var url=new URL(e.request.url);"
                    + "if(url.pathname==='/virtual-page'||url.pathname==='/virtual-data')e.respondWith(caches.match(e.request));"
                    + "if(url.pathname==='/proxy')e.respondWith(fetch('/direct'));});";
            server.routeFixed("/offline-worker.js", TestHttpServer.Response.ok("text/javascript", source));
            server.routeFixed("/direct", TestHttpServer.Response.ok("text/plain", "from network"));
            server.start();
            panel.setPage(server.url("/register"));
            Check.equal("registered", await(panel), "worker ready after caching the offline assets");
            panel.setPage(server.url("/virtual-page"));
            Check.equal("activated|cached data|from network|from network", await(panel, "registered"),
                    "offline responses are used for navigation and subrequests while unhandled requests go to the network");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks independent POST bodies, immutable headers and iframe navigation. / 독립 POST 본문, 불변 헤더 및 iframe 탐색을 검증한다. */
    public void testBufferedPostAndIframe() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/register", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "await navigator.serviceWorker.register('/worker.js');await navigator.serviceWorker.ready;report('registered');"
                    + "})().catch(bad);</script>"));
            String page = REPORT + "<script>(async function(){"
                    + "var r=await fetch('/post',{method:'POST',mode:'same-origin',credentials:'omit',redirect:'error',"
                    + "headers:{'Content-Type':'application/octet-stream'},body:new Uint8Array([0,128,255])});"
                    + "var frame=document.createElement('iframe');var loaded=new Promise(resolve=>frame.onload=resolve);"
                    + "frame.src='/virtual-frame';document.body.appendChild(frame);await loaded;"
                    + "report((await r.text())+'|'+frame.contentDocument.getElementById('result').textContent);"
                    + "})().catch(bad);</script>";
            String source = "self.onfetch=function(e){var req=e.request,path=new URL(req.url).pathname;"
                    + "if(path==='/post')e.respondWith((async function(){var clone=req.clone(),immutable=false;"
                    + "try{req.headers.set('content-type','text/plain');}catch(error){immutable=error instanceof TypeError;}"
                    + "var a=Array.from(new Uint8Array(await req.arrayBuffer())).join(',');"
                    + "var b=Array.from(new Uint8Array(await clone.arrayBuffer())).join(',');"
                    + "return new Response([req.method,req.mode,req.credentials,req.redirect,req.headers.get('content-type'),"
                    + "immutable,a,b,req.bodyUsed].join('|'));})());"
                    + "if(path==='/virtual-frame')e.respondWith(new Response('<p id=result>'+req.mode+'/'+req.destination+'/'+"
                    + "req.clone().destination+'</p>',{headers:{'content-type':'text/html'}}));};";
            server.routeFixed("/page", TestHttpServer.Response.html(page));
            server.routeFixed("/worker.js", TestHttpServer.Response.ok("text/javascript", source));
            server.start();
            panel.setPage(server.url("/register"));
            Check.equal("registered", await(panel), "worker installed for the next navigation");
            panel.setPage(server.url("/page"));
            Check.equal("POST|same-origin|omit|error|application/octet-stream|true|0,128,255|0,128,255|true|navigate/iframe/iframe",
                    await(panel, "registered"), "worker receives original POST bytes and supplies the missing iframe");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks independent reader positions for replayable Blob uploads. / 반복할 수 있는 Blob 업로드의 독립 읽기 위치를 검증한다. */
    public void testReplayableUploadAndNetworkFallback() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/register", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var c=navigator.serviceWorker;await c.register('/worker.js');await c.ready;report('registered');})().catch(bad);</script>"));
            server.routeFixed("/page", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var body=new Blob(['begin-',new Uint8Array(70000),'-end'],{type:'application/octet-stream'});"
                    + "var read=await fetch('/read',{method:'POST',body:body});var echo=await fetch('/fallback',{method:'POST',body:body});"
                    + "report((await read.text())+'|'+await echo.text());})().catch(bad);</script>"));
            server.routeFixed("/worker.js", TestHttpServer.Response.ok("text/javascript", "self.onfetch=function(e){"
                    + "var path=new URL(e.request.url).pathname;"
                    + "if(path==='/read')e.respondWith((async function(){var copy=e.request.clone();"
                    + "var reader=e.request.body.getReader();var first=await reader.read();var second=await reader.read();var end=await reader.read();"
                    + "var other=await copy.text();return new Response([e.request.headers.get('content-type'),first.value.length,"
                    + "second.value.length,end.done,other.slice(0,6),other.slice(-4),e.request.bodyUsed].join(','));})());"
                    + "if(path==='/fallback')e.waitUntil(e.request.text());};"));
            server.route("/fallback", new TestHttpServer.Handler() {
                /** Verifies that the transport still sees the full upload. / 전송 계층에서 여전히 업로드 전체를 읽는지 확인한다. */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    String body = request.bodyText();
                    return TestHttpServer.Response.ok("text/plain", body.length() + "," + body.substring(0, 6)
                            + "," + body.substring(body.length() - 4));
                }
            });
            server.start();
            panel.setPage(server.url("/register"));
            Check.equal("registered", await(panel), "worker controls the next document");
            panel.setPage(server.url("/page"));
            Check.equal("application/octet-stream,65536,4474,true,begin-,-end,true|70010,begin-,-end",
                    await(panel, "registered"), "worker readers and a later network upload have independent cursors");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks incremental response delivery, client cancellation and recovery from a truncated network stream. / 응답 점진 전달, 클라이언트 취소 및 잘린 네트워크 스트림의 복구를 검증한다. */
    public void testStreamingResponsesAndRecovery() throws Exception {
        final AtomicInteger requests = new AtomicInteger();
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/register", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var c=navigator.serviceWorker;await c.register('/worker.js');await c.ready;report('registered');})().catch(bad);</script>"));
            server.routeFixed("/page", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var text=new TextDecoder(),result=[];var response=await fetch('/stream');var reader=response.body.getReader();"
                    + "result.push(response.headers.get('x-answer'),text.decode((await reader.read()).value));"
                    + "await fetch('/continue');result.push(text.decode((await reader.read()).value),(await reader.read()).done);"
                    + "var abort=new AbortController(),stall=await fetch('/stall',{signal:abort.signal});"
                    + "var input=stall.body.getReader();result.push(text.decode((await input.read()).value));"
                    + "var pending=input.read();abort.abort();try{await pending;}catch(e){result.push(e.name);}"
                    + "result.push(await(await fetch('/canceled')).text());"
                    + "try{await(await fetch('/proxy')).text();result.push('FAIL');}catch(e){result.push(e.name);}"
                    + "result.push(await(await fetch('/proxy')).text());report(result.join('|'));})().catch(bad);</script>"));
            server.routeFixed("/worker.js", TestHttpServer.Response.ok("text/javascript",
                    "var controller,complete,canceled=new Promise(r=>complete=r);var enc=new TextEncoder();"
                    + "self.onfetch=function(e){var path=new URL(e.request.url).pathname;"
                    + "if(path==='/stream')e.respondWith(new Response(new ReadableStream({start(c){controller=c;"
                    + "c.enqueue(enc.encode('first'));}}),{headers:{'x-answer':'yes'}}));"
                    + "if(path==='/continue'){controller.enqueue(enc.encode('second'));controller.close();e.respondWith(new Response('ok'));}"
                    + "if(path==='/stall')e.respondWith(new Response(new ReadableStream({start(c){c.enqueue(enc.encode('start'));},"
                    + "cancel(){complete('canceled');}})));"
                    + "if(path==='/canceled')e.respondWith(canceled.then(v=>new Response(v)));"
                    + "if(path==='/proxy')e.respondWith(fetch('/source',{cache:'no-store'}));};"));
            server.route("/source", new TestHttpServer.Handler() {
                /** Truncates only the first response and lets the next request finish. / 첫 응답만 잘라 보내고 다음 요청을 끝까지 전송한다. */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    TestHttpServer.Response response = TestHttpServer.Response.ok("text/plain", "restored");
                    return requests.incrementAndGet() == 1 ? response.truncateAt(4) : response;
                }
            });
            server.start();
            panel.setPage(server.url("/register"));
            Check.equal("registered", await(panel), "worker controls the next document");
            panel.setPage(server.url("/page"));
            Check.equal("yes|first|second|true|start|AbortError|canceled|TypeError|restored", await(panel, "registered"),
                    "headers and chunks precede worker closure, cancellation reaches the source, and retry resets a failed stream");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks cross-origin interception and preserves the headers authorized by Fetch. / 교차 오리진 가로채기에서 Fetch가 허용한 헤더만 공개하는지 검증한다. */
    public void testCrossOriginResponseFiltering() throws Exception {
        TestHttpServer local = new TestHttpServer();
        TestHttpServer remote = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            remote.routeFixed("/allowed", TestHttpServer.Response.ok("text/plain", "network")
                    .header("Access-Control-Allow-Origin", "*").header("Access-Control-Expose-Headers", "x-safe")
                    .header("x-safe", "forwarded").header("x-secret", "hidden"));
            remote.routeFixed("/blocked", TestHttpServer.Response.ok("text/plain", "unshared"));
            remote.routeFixed("/opaque", TestHttpServer.Response.ok("text/plain", "private")
                    .header("x-safe", "private").header("Vary", "*"));
            remote.start();
            String target = quote(remote.url("/"));
            local.routeFixed("/register", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var c=navigator.serviceWorker;await c.register('/worker.js');await c.ready;report('registered');})().catch(bad);</script>"));
            local.routeFixed("/page", TestHttpServer.Response.html(REPORT + "<script>(async function(){var target=" + target + ";"
                    + "async function inspect(r){return [r.type,r.status,r.headers.get('x-safe'),r.headers.get('x-secret'),await r.text()].join(',');}"
                    + "var result=[await inspect(await fetch(target+'virtual')),await inspect(await fetch(target+'virtual',{mode:'no-cors'})),"
                    + "await inspect(await fetch(target+'allowed')),await inspect(await fetch(target+'opaque',{mode:'no-cors'})),"
                    + "await inspect(await fetch('/stored',{mode:'no-cors'}))];"
                    + "for(var pair of [[target+'blocked','cors'],['/wrong-mode','same-origin'],['/stored','cors']]){"
                    + "try{await fetch(pair[0],{mode:pair[1]});result.push('FAIL');}catch(e){result.push(e.name);}}"
                    + "report(result.join('|'));})().catch(bad);</script>"));
            local.routeFixed("/worker.js", TestHttpServer.Response.ok("text/javascript", "var target=" + target + ";"
                    + "self.onfetch=function(e){var url=e.request.url;"
                    + "if(url===target+'virtual')e.respondWith(new Response('synthetic',{headers:{'x-safe':'visible','x-secret':'hidden',"
                    + "'Access-Control-Expose-Headers':'x-safe'}}));"
                    + "if(url===target+'allowed'||url===target+'blocked')e.respondWith(fetch(e.request));"
                    + "if(url===target+'opaque')e.respondWith((async function(){var reply=await fetch(e.request);"
                    + "var cache=await caches.open('opaque');await cache.put(e.request,reply.clone());return reply;})());"
                    + "if(new URL(url).pathname==='/stored')e.respondWith((async function(){var cache=await caches.open('opaque');"
                    + "return cache.match(target+'opaque');})());"
                    + "if(new URL(url).pathname==='/wrong-mode')e.respondWith(fetch(target+'allowed'));};"));
            local.start();
            panel.setPage(local.url("/register"));
            Check.equal("registered", await(panel), "worker controls the next document");
            panel.setPage(local.url("/page"));
            Check.equal("cors,200,visible,,synthetic|opaque,0,,,|cors,200,forwarded,,network|opaque,0,,,|opaque,0,,,|TypeError|TypeError|TypeError",
                    await(panel, "registered"), "synthetic and forwarded responses preserve allowed data without authorizing unshared resources");
        } finally {
            panel.dispose();
            local.stop();
            remote.stop();
        }
    }

    /** Uses worker responses for image requests without allowing canvas to read opaque network pixels. / 워커 이미지 응답을 표시하고 불투명한 원격 화소를 캔버스에 노출하지 않는지 검증한다. */
    public void testImageDestinationAndOpaquePixels() throws Exception {
        TestHttpServer local = new TestHttpServer();
        TestHttpServer remote = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            remote.routeFixed("/pixel.svg", TestHttpServer.Response.ok("image/svg+xml",
                    "<svg xmlns='http://www.w3.org/2000/svg' width='2' height='2'><rect width='2' height='2' fill='red'/></svg>"));
            remote.start();
            String target = quote(remote.url("/pixel.svg"));
            local.routeFixed("/register", TestHttpServer.Response.html(REPORT + "<script>(async function(){var c=navigator.serviceWorker;"
                    + "await c.register('/worker.js');await c.ready;report('registered');})().catch(bad);</script>"));
            local.routeFixed("/page", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "function load(url){return new Promise((resolve,reject)=>{var image=new Image();"
                    + "image.onload=()=>resolve(image);image.onerror=()=>reject(Error(url));image.src=url;});}"
                    + "var image=await load('/stored-image');var virtual=await load(" + quote(remote.url("/virtual.svg")) + ");"
                    + "var canvas=document.createElement('canvas'),ctx=canvas.getContext('2d');ctx.drawImage(image,0,0);"
                    + "var error;try{ctx.getImageData(0,0,1,1);}catch(e){error=e.name;}"
                    + "report([image.naturalWidth,virtual.naturalWidth,error].join('|'));})().catch(bad);</script>"));
            local.routeFixed("/worker.js", TestHttpServer.Response.ok("text/javascript", "self.onfetch=function(e){"
                    + "if(e.request.destination!=='image'||e.request.mode!=='no-cors')return;"
                    + "var path=new URL(e.request.url).pathname;"
                    + "if(path==='/stored-image')e.respondWith(fetch(" + target + ",{mode:'no-cors'}));"
                    + "if(path==='/virtual.svg')e.respondWith(new Response("
                    + quote("<svg xmlns='http://www.w3.org/2000/svg' width='3' height='2'/>")
                    + ",{headers:{'Content-Type':'image/svg+xml'}}));};"));
            local.start();
            panel.setPage(local.url("/register"));
            Check.equal("registered", await(panel), "worker active before creating image requests");
            panel.setPage(local.url("/page"));
            Check.equal("2|3|SecurityError", await(panel, "registered"), "image resources are displayed and keep their Fetch origin for canvas");
        } finally {
            panel.dispose();
            local.stop();
            remote.stop();
        }
    }

    /** Verifies that an update waits for the last of two controlled frames to close. / 제어하는 프레임 두 개 중 마지막 프레임이 닫힐 때까지 갱신이 대기하는지 검증한다. */
    public void testUpdateWaitsForBothClients() throws Exception {
        final AtomicInteger revision = new AtomicInteger(1);
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/app/register", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var c=navigator.serviceWorker;await c.register('/app/sw.js');await c.ready;report('registered');})().catch(bad);</script>"));
            server.route("/app/sw.js", new TestHttpServer.Handler() {
                /** Supplies one of two distinct worker script bodies. / 서로 다른 두 워커 스크립트 원문 중 하나를 제공한다. */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    return TestHttpServer.Response.ok("text/javascript", "self.revision=" + revision.get() + ";")
                            .header("Cache-Control", "no-cache");
                }
            });
            server.route("/update", new TestHttpServer.Handler() {
                /** Changes the server revision before the page requests a worker update. / 페이지가 워커 갱신을 요청하기 전에 서버 판본을 변경한다. */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    revision.set(2);
                    return TestHttpServer.Response.ok("text/plain", "ready");
                }
            });
            server.routeFixed("/app/frame", TestHttpServer.Response.html("<!doctype html><title>controlled</title>"));
            server.routeFixed("/outside", TestHttpServer.Response.html(REPORT + "<body><script>(async function(){"
                    + "function sleep(ms){return new Promise(r=>setTimeout(r,ms));}"
                    + "function frame(){return new Promise(resolve=>{var f=document.createElement('iframe');"
                    + "f.onload=()=>resolve(f);f.src='/app/frame';document.body.appendChild(f);});}"
                    + "var a=await frame(),b=await frame(),c=navigator.serviceWorker,r=await c.getRegistration('/app/frame'),prior=r.active;"
                    + "var out=[c.controller===null,!!a.contentWindow.navigator.serviceWorker.controller,!!b.contentWindow.navigator.serviceWorker.controller];"
                    + "await fetch('/update');await r.update();while(!r.waiting)await sleep(20);"
                    + "out.push(r.active===prior,r.waiting.state);a.remove();await sleep(120);"
                    + "out.push(r.active===prior,!!r.waiting);b.remove();while(r.waiting||r.active.state!=='activated')await sleep(20);"
                    + "out.push(r.active!==prior,prior.state,r.active.state);report(out.join('|'));})().catch(bad);</script>"));
            server.start();
            panel.setPage(server.url("/app/register"));
            Check.equal("registered", await(panel), "initial worker active");
            panel.setPage(server.url("/outside"));
            Check.equal("true|true|true|true|installed|true|true|true|redundant|activated", await(panel, "registered"),
                    "either controlled frame keeps the old worker active until both close");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks client claiming, same-origin enumeration, and bidirectional structured messages. / 클라이언트 제어 인수, 같은 오리진 조회 및 양방향 구조화 메시지를 검증한다. */
    public void testClientsClaimAndStructuredMessages() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String page = REPORT + "<body><script>(async function(){"
                    + "var c=navigator.serviceWorker, changes=0;c.oncontrollerchange=()=>changes++;"
                    + "var f=document.createElement('iframe');var loaded=new Promise(resolve=>f.onload=resolve);"
                    + "f.src='/uncontrolled';document.body.appendChild(f);await loaded;"
                    + "var r=await c.register('/app/sw.js');await c.ready;var buffer=new Uint8Array([4,128,255]).buffer;"
                    + "var reply=new Promise((resolve,reject)=>{c.onmessage=resolve;c.onmessageerror=reject;});"
                    + "c.startMessages();r.active.postMessage(buffer,[buffer]);var e=await reply;"
                    + "report([changes,c.controller===r.active,f.contentWindow.navigator.serviceWorker.controller===null,"
                    + "buffer.byteLength,e.isTrusted,e.source===r.active,e.origin===location.origin,"
                    + "e.data.checks.join(','),new Uint8Array(e.data.bytes).join(',')].join('|'));})().catch(bad);</script>";
            String worker = "self.onactivate=e=>e.waitUntil(clients.claim());"
                    + "self.onmessage=e=>e.waitUntil((async function(){var all=await clients.matchAll({includeUncontrolled:true});"
                    + "var controlled=await clients.matchAll();var source=await clients.get(e.source.id);"
                    + "var checks=[e instanceof ExtendableMessageEvent,e.source instanceof WindowClient,source instanceof Client,"
                    + "source.id===e.source.id,source.type,source.frameType,source.url.endsWith('/app/index'),"
                    + "all.length,controlled.length,(await clients.get('invalid'))===undefined];"
                    + "source.postMessage({checks:checks,bytes:e.data},{transfer:[e.data]});})());";
            server.routeFixed("/app/index", TestHttpServer.Response.html(page));
            server.routeFixed("/app/sw.js", TestHttpServer.Response.ok("text/javascript", worker));
            server.routeFixed("/uncontrolled", TestHttpServer.Response.html("<!doctype html><title>uncontrolled</title>"));
            server.start();
            panel.setPage(server.url("/app/index"));
            Check.equal("1|true|true|0|true|true|true|true,true,true,true,window,top-level,true,2,1,true|4,128,255",
                    await(panel), "claim stays within scope and WindowClient exchanges a transferred byte buffer");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks direct requests after navigation and the unregister grace period for a controlled document. / 문서 이동 후 워커 직접 요청과 기존 제어 문서의 등록 해제 유예를 검증한다. */
    public void testUnregisterRetainsExistingClientAndNetwork() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/setup", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var c=navigator.serviceWorker,r=await c.register('/app/sw.js');"
                    + "while(!r.active||r.active.state!=='activated')await new Promise(resolve=>setTimeout(resolve,20));"
                    + "report('registered');})().catch(bad);</script>"));
            server.routeFixed("/app/live", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var c=navigator.serviceWorker,r=await c.ready,active=c.controller,one=await fetch('/proxy');"
                    + "var removed=await r.unregister(),two=await fetch('/proxy');"
                    + "report([await one.text(),removed,(await c.getRegistration())===undefined,c.controller===active,"
                    + "active.state,await two.text()].join('|'));})().catch(bad);</script>"));
            server.routeFixed("/app/next", TestHttpServer.Response.html(REPORT + "<script>"
                    + "report(navigator.serviceWorker.controller===null?'uncontrolled':'controlled');</script>"));
            server.routeFixed("/app/sw.js", TestHttpServer.Response.ok("text/javascript",
                    "self.onfetch=e=>{if(new URL(e.request.url).pathname==='/proxy')e.respondWith(fetch('/wire'));};"));
            server.routeFixed("/wire", TestHttpServer.Response.ok("text/plain", "network"));
            server.start();
            panel.setPage(server.url("/setup"));
            Check.equal("registered", await(panel), "worker installed by an uncontrolled page");
            panel.setPage(server.url("/app/live"));
            Check.equal("network|true|true|true|activated|network", await(panel, "registered"),
                    "direct worker network remains available after its creator and registration are gone");
            panel.setPage(server.url("/app/next"));
            Check.equal("uncontrolled", await(panel, "network|true|true|true|activated|network"),
                    "removed registration does not claim a new document");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies update comparison of static dependencies and restart with the installed module graph. / 정적 의존성으로 갱신을 비교하고 설치한 모듈 그래프로 재시작하는 동작을 검증한다. */
    public void testModuleDependencyUpdateAndRestart() throws Exception {
        final AtomicInteger revision = new AtomicInteger(1);
        final AtomicInteger dependencyRequests = new AtomicInteger();
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/outside", TestHttpServer.Response.html(REPORT + "<body><script>(async function(){"
                    + "var c=navigator.serviceWorker,r=await c.register('/mod/sw.js',{type:'module',updateViaCache:'none'});"
                    + "async function active(){while(!r.active||r.active.state!=='activated'||r.installing||r.waiting)"
                    + "await new Promise(resolve=>setTimeout(resolve,15));return r.active;}"
                    + "var a=await active();await r.update();var unchanged=a===await active();"
                    + "await fetch('/revision');await r.update();var b=await active();"
                    + "var x=await caches.match('/installed-value');report([unchanged,a!==b,await x.text()].join('|'));"
                    + "})().catch(bad);</script>"));
            server.routeFixed("/mod/sw.js", TestHttpServer.Response.ok("text/javascript",
                    "import {value} from './value.js';"
                    + "self.oninstall=e=>e.waitUntil(caches.open('module-install').then(c=>c.put('/installed-value',new Response(value))));"
                    + "self.onfetch=e=>{if(new URL(e.request.url).pathname==='/value')e.respondWith(new Response(value));};"));
            server.route("/mod/value.js", new TestHttpServer.Handler() {
                /** Replaces only the imported module between updates. / 갱신 사이에 가져오는 모듈만 교체한다. */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    dependencyRequests.incrementAndGet();
                    if (revision.get() == 0) {
                        return new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.ok("text/javascript", "export const value='v" + revision.get() + "';")
                            .header("Cache-Control", "max-age=900");
                }
            });
            server.route("/revision", new TestHttpServer.Handler() {
                /** Changes the dependency without changing the cacheable entry. / 캐시 가능한 진입 파일을 바꾸지 않고 의존 파일만 변경한다. */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    revision.set(2);
                    return TestHttpServer.Response.ok("text/plain", "changed");
                }
            });
            server.routeFixed("/mod/restart", TestHttpServer.Response.html(REPORT + "<body><script>(async function(){"
                    + "await navigator.serviceWorker.ready;var result=await fetch('/value');report(await result.text());"
                    + "})().catch(bad);</script>"));
            server.start();
            panel.setPage(server.url("/outside"));
            Check.equal("true|true|v2", await(panel), "unchanged updates keep the old worker and a dependency-only change installs a new version");
            int requests = dependencyRequests.get();
            Check.equal(Integer.valueOf(3), Integer.valueOf(requests), "none checks the dependency even while cached");
            revision.set(0);
            panel.setJavascriptEnabled(false);
            panel.setJavascriptEnabled(true);
            panel.setPage(server.url("/mod/restart"));
            Check.equal("v2", await(panel, "true|true|v2"), "restart uses the installed static graph despite an unreachable dependency");
            Check.equal(Integer.valueOf(requests), Integer.valueOf(dependencyRequests.get()), "restart does not fetch an installed dependency");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Quotes the page HTML as a JavaScript string without allowing a line break inside it. / 줄바꿈 없이 페이지 HTML을 자바스크립트 문자열로 인용한다. */
    private static String quote(String text) {
        return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    /** Waits for the test page to finish or reports the timeout. / 시험 페이지가 끝날 때까지 기다리고 시간 초과를 보고한다. */
    private static String await(SwingWebPanel panel) throws Exception {
        return await(panel, null);
    }

    /** Waits until a subsequently navigated page publishes a new test result. / 다음에 탐색한 페이지가 새 시험 결과를 게시할 때까지 기다린다. */
    private static String await(SwingWebPanel panel, String previous) throws Exception {
        long deadline = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < deadline) { // 문서 작업 큐가 결과를 게시할 때까지 대기한다.
            for (StorageEntry entry : panel.getSessionStorage()) { // 검증 결과가 담긴 키를 찾는다.
                if ("sw-result".equals(entry.getKey()) && !entry.getValue().equals(previous)) {
                    return entry.getValue();
                }
            }
            Thread.sleep(20);
        }
        String content = panel.getContent();
        throw new AssertionError("Service Worker result not reported from " + panel.getPage() + " (" + panel.getStatusText() + "): "
                + content.substring(0, Math.min(160, content.length())));
    }
}
