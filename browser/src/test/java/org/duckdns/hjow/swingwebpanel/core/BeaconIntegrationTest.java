package org.duckdns.hjow.swingwebpanel.core;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/**
 * Tests navigator.sendBeacon through the common request and CSP layers (plan item P63-07-d).
 * <p>
 * 공통 요청·CSP 계층을 지나는 navigator.sendBeacon 을 시험한다(계획 P63-07-d).
 */
public final class BeaconIntegrationTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public BeaconIntegrationTest() {
    }

    /**
     * A beacon sends a POST, applies the 64 KiB queue limit and refuses unsupported schemes.
     * <p>
     * beacon 이 POST 를 보내고 64 KiB 한도를 적용하며 미지원 스킴을 거부한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testBodyLimitAndScheme() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/beacon", TestHttpServer.Response.ok("text/plain", "ok"));
            server.routeFixed("/page", TestHttpServer.Response.html("<script>var n=navigator;"
                    + "var results=[n.sendBeacon('/beacon','abc'),n.sendBeacon('/beacon',new Blob(['de'],{type:'text/plain'})),"
                    + "n.sendBeacon('/beacon',new Uint8Array(65537))];"
                    + "try{n.sendBeacon('ftp://example.com/a','x')}catch(e){results.push(e.name)}"
                    + "try{n.sendBeacon('/beacon',new ReadableStream())}catch(e){results.push(e.name)}"
                    + "document.title=results.join(',');</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            awaitTitle(panel, "true,true,false,TypeError,TypeError");
            long end = System.currentTimeMillis() + 15000;
            // 허용한 두 요청이 루프백 서버에 도착할 때까지 반복한다.
            while (server.count("/beacon") < 2 && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.equal(2, server.count("/beacon"), "only accepted requests reached the server");
            List<TestHttpServer.Request> requests = server.requests();
            String saw = "";
            // 받은 요청에서 POST beacon 만 골라 본문을 합친다.
            for (int i = 0; i < requests.size(); i++) {
                TestHttpServer.Request request = requests.get(i);
                if ("/beacon".equals(request.target) && "POST".equals(request.method)) {
                    saw += request.bodyText();
                }
            }
            Check.isTrue((saw.indexOf("abc") >= 0 && saw.indexOf("de") >= 0), "body bytes: " + saw);
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Tests the shared in-flight quota at the exact 64 KiB boundary. / 정확히 64 KiB 경계에서 공유 전송 한도를 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testSharedKeepaliveQuota() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/held", new TestHttpServer.Response(200).streamedBy(new TestHttpServer.Streamer() {
                /** Holds the first request in flight. / 첫 요청을 전송 중인 상태로 둔다. */
                public void produce(TestHttpServer.Sink sink) throws Exception {
                    release.await(10, TimeUnit.SECONDS);
                }
            }));
            server.routeFixed("/overflow", TestHttpServer.Response.ok("text/plain", "unexpected"));
            server.routeFixed("/page", TestHttpServer.Response.html("<script>"
                    + "var first=navigator.sendBeacon('/held',new Uint8Array(65536));"
                    + "var second=navigator.sendBeacon('/overflow','x');"
                    + "fetch('/overflow',{method:'POST',body:'x',keepalive:true}).then("
                    + "function(){document.title='overflow'},function(e){document.title=[first,second,e.name].join(',')})"
                    + "</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            awaitTitle(panel, "true,false,TypeError");
            Check.equal(0, server.count("/overflow"), "neither API can exceed the quota");
        } finally {
            release.countDown();
            panel.dispose();
            server.stop();
        }
    }

    /** Tests preflight for an unsafe cross-origin content type. / 교차 오리진의 안전 목록 밖 콘텐츠 유형에 대한 사전 요청을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testCrossOriginPreflight() throws Exception {
        TestHttpServer page = new TestHttpServer();
        TestHttpServer sink = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            page.start();
            sink.start();
            sink.routeFixed("/allowed", TestHttpServer.Response.ok("text/plain", "ok")
                    .header("Access-Control-Allow-Origin", page.url(""))
                    .header("Access-Control-Allow-Credentials", "true")
                    .header("Access-Control-Allow-Methods", "POST")
                    .header("Access-Control-Allow-Headers", "content-type"));
            sink.routeFixed("/denied", TestHttpServer.Response.ok("text/plain", "denied"));
            page.routeFixed("/page", TestHttpServer.Response.html("<script>"
                    + "var body=new Blob(['{}'],{type:'application/json'});"
                    + "var a=navigator.sendBeacon('" + sink.url("/allowed") + "',body);"
                    + "var b=navigator.sendBeacon('" + sink.url("/denied") + "',body);"
                    + "document.title=a+':'+b;</script>"));
            panel.setPage(page.url("/page"));
            awaitTitle(panel, "true:true");
            long end = System.currentTimeMillis() + 10000;
            // 허용 경로의 사전 요청과 POST, 거부 경로의 사전 요청이 서버에 기록될 때까지 기다린다.
            while ((sink.count("/allowed") < 2 || sink.count("/denied") < 1) && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.equal(2, sink.count("/allowed"), "preflight and POST");
            Check.equal(1, sink.count("/denied"), "denied preflight only");
            for (TestHttpServer.Request request : sink.requests()) {
                // 허용된 POST의 본문도 원래 JSON과 일치해야 한다.
                if ("POST".equals(request.method)) {
                    Check.equal("/allowed", request.target, "only the granted URL receives a POST");
                    Check.equal("{}", request.bodyText(), "beacon JSON body");
                } else {
                    Check.equal("OPTIONS", request.method, "preflight method");
                }
            }
        } finally {
            panel.dispose();
            page.stop();
            sink.stop();
        }
    }

    /**
     * A keepalive beacon keeps running after the initiating page was replaced, and CSP connect-src can still block it.
     * <p>
     * 페이지가 교체된 뒤에도 keepalive beacon 이 계속되고 CSP connect-src 는 여전히 차단한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testUnloadAndCsp() throws Exception {
        final CountDownLatch arrived = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/slow", new TestHttpServer.Response(204).streamedBy(new TestHttpServer.Streamer() {
                /** Waits after receiving the complete beacon request. / beacon 요청을 다 받은 뒤 기다린다. */
                public void produce(TestHttpServer.Sink sink) throws Exception {
                    arrived.countDown();
                    if (!release.await(15, TimeUnit.SECONDS)) {
                        throw new java.io.IOException("test did not release the beacon response");
                    }
                }
            }));
            server.routeFixed("/blocked", TestHttpServer.Response.ok("text/plain", "blocked"));
            server.routeFixed("/page", TestHttpServer.Response.html("<script>navigator.sendBeacon('/slow','kept');"
                    + "location.href='/next';</script>"));
            server.routeFixed("/next", TestHttpServer.Response.html("<title>next</title>"));
            server.routeFixed("/csp", TestHttpServer.Response.html("<script>navigator.sendBeacon('/blocked','x');"
                    + "setTimeout(function(){document.title='csp'},20)</script>")
                    .header("Content-Security-Policy", "connect-src 'none'"));
            server.start();
            panel.setPage(server.url("/page"));
            Check.isTrue(arrived.await(15, TimeUnit.SECONDS), "server accepted the beacon");
            awaitTitle(panel, "next");
            release.countDown();
            long end = System.currentTimeMillis() + 15000;
            // 응답을 풀어 준 요청이 계속 실행되었으므로 이미 받은 본문이 서버 기록에 남는다.
            while (server.count("/slow") != 1 && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            List<TestHttpServer.Request> requests = server.requests();
            boolean kept = false;
            // 새 페이지가 확정된 뒤에도 원래 요청 본문이 서버에 남았는지 확인한다.
            for (int i = 0; i < requests.size(); i++) {
                TestHttpServer.Request request = requests.get(i);
                if ("/slow".equals(request.target)) {
                    kept = "kept".equals(request.bodyText());
                }
            }
            Check.isTrue(kept, "keepalive body survived navigation");
            panel.setPage(server.url("/csp"));
            awaitTitle(panel, "csp");
            Thread.sleep(100);
            Check.equal(0, server.count("/blocked"), "CSP blocked the beacon");
        } finally {
            release.countDown();
            panel.dispose();
            server.stop();
        }
    }

    /** Waits for an exact title. / 정확한 제목을 기다린다. */
    private static void awaitTitle(SwingWebPanel panel, String expected) throws Exception {
        long end = System.currentTimeMillis() + 15000;
        // 스크립트가 전송 결과를 제목으로 게시할 때까지 반복한다.
        while (System.currentTimeMillis() < end) {
            if (expected.equals(panel.getTitle())) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("expected title " + expected + " but " + panel.getTitle());
    }
}
