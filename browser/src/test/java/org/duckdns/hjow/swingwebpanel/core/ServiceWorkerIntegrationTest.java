package org.duckdns.hjow.swingwebpanel.core;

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
