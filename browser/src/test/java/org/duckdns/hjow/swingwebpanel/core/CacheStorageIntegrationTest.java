package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Runs Cache API through real secure Swing pages and Worker scopes. / 실제 보안 Swing 페이지와 Worker 범위에서 Cache API를 검증한다. */
public final class CacheStorageIntegrationTest {
    /** Script harness recording an asynchronous result. / 비동기 결과를 기록하는 스크립트 하네스. */
    private static final String REPORT = "<script>function report(v){sessionStorage.setItem('cache-result',String(v));}"
            + "function bad(e){report('ERR:'+e);}window.onerror=bad;</script>";

    /** Creates the test suite. / 시험 스위트를 만든다. */
    public CacheStorageIntegrationTest() {
    }

    /** Exercises response snapshots, matching flags, Worker sharing and origin isolation. / 응답 스냅샷, 조회 플래그, Worker 공유 및 오리진 격리를 검증한다. */
    public void testCacheMatchingAndWorkerSharing() throws Exception {
        TestHttpServer server = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        SwingWebPanel foreign = new SwingWebPanel();
        try {
            server.routeFixed("/cache", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var out=[isSecureContext,caches instanceof CacheStorage],c=await caches.open('jobs'),"
                    + "key=new Request('/task?slot=1#bookmark',{headers:{'Accept-Language':'ko'}}),"
                    + "response=new Response('자료',{status:201,headers:{Vary:'Accept-Language','x-custom':'original'}});"
                    + "out.push(c instanceof Cache,await caches.has('jobs'));await c.put(key,response);out.push(response.bodyUsed);"
                    + "response.headers.set('x-custom','changed');var missing=await c.match('/task?slot=1');out.push(missing===undefined);"
                    + "var cached=await c.match('/task?slot=2',{ignoreVary:true,ignoreSearch:true});"
                    + "out.push(cached.status,cached.headers.get('x-custom'),await cached.text());"
                    + "var nonGet=await c.match(new Request('/task?slot=1',{method:'POST'}),{ignoreVary:true});out.push(nonGet===undefined);"
                    + "var keys=await c.keys();out.push(keys[0] instanceof Request,keys[0].url.indexOf('#')===-1,keys[0].headers.get('accept-language'));"
                    + "var worker=new Worker('/cache-worker.js');worker.onerror=function(e){bad(e.message);};"
                    + "worker.onmessage=async function(e){out.push(e.data,await caches.delete('jobs'),await caches.has('jobs'));"
                    + "out.push((await c.keys()).length,await c.delete(key),(await c.matchAll()).length);report(out.join('|'));};"
                    + "})().catch(bad);</script>"));
            server.routeFixed("/cache-worker.js", TestHttpServer.Response.ok("text/javascript; charset=UTF-8",
                    "(async function(){var hit=await caches.match('/task?slot=1',{ignoreVary:true,cacheName:'jobs'});"
                    + "postMessage(await hit.text());})().catch(e=>postMessage('ERR:'+e));"));
            other.routeFixed("/cache", TestHttpServer.Response.html(REPORT
                    + "<script>caches.has('jobs').then(report,bad);</script>"));
            server.start();
            other.start();
            panel.setPage(server.url("/cache"));
            foreign.setPage(other.url("/cache"));
            Check.equal("false", await(foreign), "other origins cannot see a cache name");
            Check.equal("true|true|true|true|true|true|201|original|자료|true|true|true|ko|자료|true|false|1|true|0",
                    await(panel), "cache matching follows request options and shares data across same-origin realms");
        } finally {
            panel.dispose();
            foreign.dispose();
            server.stop();
            other.stop();
        }
    }

    /** Verifies network-backed batching, failed puts and storage clearing. / 네트워크 기반 배치, 기록 실패 및 저장소 정리를 검증한다. */
    public void testAddAllAndClean() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/one", TestHttpServer.Response.ok("text/plain", "one"));
            server.routeFixed("/two", TestHttpServer.Response.ok("text/plain", "two"));
            server.routeFixed("/bad", new TestHttpServer.Response(404));
            server.routeFixed("/cache", TestHttpServer.Response.html(REPORT + "<script>(async function(){"
                    + "var c=await caches.open('keep'),out=[];await c.add('/one');"
                    + "try{await c.addAll(['/two','/bad']);}catch(e){out.push(e.name);}"
                    + "out.push((await c.keys()).length);try{await c.addAll(['/two','/two']);}catch(e){out.push(e.name);}"
                    + "out.push((await c.keys()).length);await c.addAll(['/one','/two']);"
                    + "var partial=new Response('x',{status:206}),wild=new Response('y',{headers:{Vary:'*'}});"
                    + "for(var x of [partial,wild]){try{await c.put('/bad',x);}catch(e){out.push(e.name,x.bodyUsed);}}"
                    + "out.push(await (await c.match('/one')).text(),await (await c.match('/two')).text());report(out.join('|'));"
                    + "})().catch(bad);</script>"));
            server.routeFixed("/probe", TestHttpServer.Response.html(REPORT + "<script>caches.has('keep').then(report,bad);</script>"));
            server.start();
            panel.setPage(server.url("/cache"));
            Check.equal("TypeError|1|InvalidStateError|1|TypeError|false|TypeError|false|one|two", await(panel), "failed batches leave any existing cache entries intact");
            panel.clean();
            panel.setPage(server.url("/probe"));
            Check.equal("false", await(panel), "clean removes the process cache namespace");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Waits for the test page to report with a finite timeout. / 시험 페이지가 보고할 때까지 제한 시간 동안 기다린다. */
    private static String await(SwingWebPanel panel) throws Exception {
        long deadline = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < deadline) { // 페이지의 비동기 작업이 완료될 때까지 기다린다.
            for (StorageEntry entry : panel.getSessionStorage()) { // 시험 결과만 읽는다.
                if ("cache-result".equals(entry.getKey())) {
                    return entry.getValue();
                }
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Cache Storage result not reported from " + panel.getPage());
    }
}
