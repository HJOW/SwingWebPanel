package org.duckdns.hjow.swingwebpanel.core;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies browser connection hints against real loopback sockets. / 실제 루프백 소켓에서 브라우저 연결 힌트를 검증한다. */
public final class ConnectionHintIntegrationTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public ConnectionHintIntegrationTest() {
    }

    /** Checks dynamic link attachment and connection reuse. / 동적 링크 연결과 소켓 재사용을 확인한다. */
    public void testPreconnectFromMarkup() throws Exception {
        verifyPreconnect(false);
    }

    /** Checks final Link header parsing and connection reuse. / 최종 Link 헤더 파싱과 연결 재사용을 확인한다. */
    public void testPreconnectFromHeader() throws Exception {
        verifyPreconnect(true);
    }

    /** Checks that an informational Link header can connect before the final response. / 정보 응답 Link 헤더가 최종 응답 전에 연결하는지 확인한다. */
    public void testEarlyHintConnectsBeforeFinalResponse() throws Exception {
        TestHttpServer origin = new TestHttpServer();
        ServerSocket target = socket();
        final CountDownLatch connected = new CountDownLatch(1);
        final String hint = "Link: <http://127.0.0.1:" + target.getLocalPort() + ">; rel=preconnect";
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            origin.route("/page", new TestHttpServer.Handler() {
                /** Sends 103 and holds the final response until TCP has connected. / 103을 보내고 TCP가 연결될 때까지 최종 응답을 보류한다. */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", hint);
                    return connected.await(10, TimeUnit.SECONDS) ? TestHttpServer.Response.html("<title>connected</title>")
                            : new TestHttpServer.Response(500);
                }
            });
            origin.start();
            panel.setPage(origin.url("/page"));
            Socket accepted = target.accept();
            try {
                connected.countDown();
                awaitTitle(panel, "connected");
                panel.clean();
                accepted.setSoTimeout(4000);
                Check.equal(-1, accepted.getInputStream().read(), "navigation closes the unused connection without sending HTTP data");
                long by = System.currentTimeMillis() + 4000;
                // 작업 목록이 비면 예약 만료 스레드가 끝날 때까지 기다린다.
                while (preconnectTimerAlive() && System.currentTimeMillis() < by) {
                    Thread.sleep(10);
                }
                Check.isFalse(preconnectTimerAlive(), "the last reservation releases the timer thread");
            } finally {
                accepted.close();
            }
        } finally {
            connected.countDown();
            panel.dispose();
            target.close();
            origin.stop();
        }
    }

    /** Tests whether a preconnect timer thread remains alive. / 사전 연결 타이머 스레드가 남아 있는지 확인한다. */
    private static boolean preconnectTimerAlive() {
        // 실제 자바 타이머의 수명을 확인한다.
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.isAlive() && "swingwebpanel-preconnect-expiry".equals(thread.getName())) {
                return true;
            }
        }
        return false;
    }

    /** Accepts a silent connection, then lets the page send its first request through it. / 데이터 없는 연결을 받고 페이지가 첫 요청을 그 연결로 보내도록 한다. */
    private static void verifyPreconnect(boolean header) throws Exception {
        TestHttpServer origin = new TestHttpServer();
        ServerSocket target = socket();
        final CountDownLatch gate = new CountDownLatch(1);
        String address = "http://127.0.0.1:" + target.getLocalPort();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            origin.route("/gate", new TestHttpServer.Handler() {
                /** Holds the resource fetch until the speculative socket has been checked. / 사전 연결을 확인할 때까지 리소스 가져오기를 보류한다. */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    return new TestHttpServer.Response(gate.await(10, TimeUnit.SECONDS) ? 200 : 500);
                }
            });
            String dynamic = header ? "" : "link.rel='PRECONNECT';link.crossOrigin='anonymous';link.href='" + address + "/ignored';";
            TestHttpServer.Response page = TestHttpServer.Response.html("<!doctype html><title>waiting</title><script>"
                    + "var link=document.createElement('link');document.head.appendChild(link);" + dynamic
                    + "window.onload=()=>{document.title=link.relList.supports('preconnect')&&link.relList.supports('DNS-PREFETCH')?'ready':'missing';"
                    + "fetch('/gate').then(()=>fetch('" + address + "/asset',{mode:'no-cors'})).then(()=>{document.title='received';},"
                    + "e=>{document.title='failed:'+e.name;});};</script>");
            if (header) {
                page.header("Link", "<" + address + "/ignored>; rel=PRECONNECT; crossorigin=anonymous");
            }
            origin.routeFixed("/page", page);
            origin.start();
            panel.setPage(origin.url("/page"));
            Socket accepted = target.accept();
            try {
                awaitTitle(panel, "ready");
                accepted.setSoTimeout(150);
                try {
                    Check.fail("a hint must not write HTTP data: " + accepted.getInputStream().read());
                } catch (SocketTimeoutException expected) {
                    // 힌트는 HTTP를 보내지 않으므로 서버가 페이지 요청을 허용할 때까지 조용하다.
                }
                accepted.setSoTimeout(7000);
                gate.countDown();
                BufferedReader in = new BufferedReader(new InputStreamReader(accepted.getInputStream(), "US-ASCII"));
                Check.equal("GET /asset HTTP/1.1", in.readLine(), "first request reused the preconnected socket");
                // 본문 없는 GET 헤더 끝까지 받은 뒤 응답을 보낸다.
                for (String line = in.readLine(); line != null && line.length() != 0; line = in.readLine()) {
                    // 이 시험에서는 요청 경로와 소켓 재사용만 검사한다.
                }
                OutputStream out = accepted.getOutputStream();
                out.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".getBytes("US-ASCII"));
                out.flush();
                awaitTitle(panel, "received");
            } finally {
                accepted.close();
            }
        } finally {
            gate.countDown();
            panel.dispose();
            target.close();
            origin.stop();
        }
    }

    /** Verifies that a DNS-only hint and a CSP-blocked preconnect never open TCP. / DNS 전용 힌트와 CSP로 금지한 사전 연결이 TCP를 열지 않는지 확인한다. */
    public void testDnsHintAndBlockedPreconnectDoNotConnect() throws Exception {
        TestHttpServer origin = new TestHttpServer();
        ServerSocket target = socket();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            String address = "http://localhost:" + target.getLocalPort();
            origin.routeFixed("/dns", TestHttpServer.Response.html("<!doctype html><link rel=dns-prefetch href='" + address + "'>"
                    + "<script>window.onload=()=>{document.title='DNS loaded'};</script>"));
            origin.routeFixed("/blocked", TestHttpServer.Response.html("<!doctype html><link rel=preconnect href='" + address + "'>"
                    + "<script>window.onload=()=>{document.title='blocked loaded'};</script>")
                    .header("Content-Security-Policy", "connect-src 'none'"));
            origin.start();
            panel.setPage(origin.url("/dns"));
            awaitTitle(panel, "DNS loaded");
            assertNoConnection(target, "a DNS hint must not open TCP");
            panel.setPage(origin.url("/blocked"));
            awaitTitle(panel, "blocked loaded");
            assertNoConnection(target, "a CSP-blocked hint must not open TCP");
        } finally {
            panel.dispose();
            target.close();
            origin.stop();
        }
    }

    /** Checks that the page did not open a TCP connection. / 페이지가 TCP 연결을 열지 않았는지 확인한다. */
    private static void assertNoConnection(ServerSocket target, String message) throws Exception {
        target.setSoTimeout(500);
        try {
            Socket unexpected = target.accept();
            unexpected.close();
            Check.fail(message);
        } catch (SocketTimeoutException expected) {
            // 로드가 끝난 뒤에도 TCP 연결을 받지 않았다.
        }
    }

    /** Binds a loopback socket with a test deadline. / 시험 제한 시간을 둔 루프백 소켓을 연다. */
    private static ServerSocket socket() throws Exception {
        ServerSocket target = new ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"));
        target.setSoTimeout(10000);
        return target;
    }

    /** Waits for the test document's visible title. / 시험 문서의 제목을 기다린다. */
    private static void awaitTitle(SwingWebPanel panel, String expected) throws Exception {
        long deadline = System.currentTimeMillis() + 7000;
        // 스크립트가 작업 결과를 제목으로 알릴 때까지 기다린다.
        while (!expected.equals(panel.getTitle()) && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        Check.equal(expected, panel.getTitle(), "connection hint page result");
    }
}
