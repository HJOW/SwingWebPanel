package org.duckdns.hjow.swingwebpanel.core;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies the public CSP settings through normal browser navigation. / 일반 브라우저 탐색으로 공개 CSP 설정을 검증한다. */
public final class HostCspSettingsTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public HostCspSettingsTest() {
    }

    /** Keeps each navigation's host policy and enforces the response's independent policy.
     * 탐색 중 호스트 정책을 보존하고 응답의 독립 정책도 강제한다.
     * @throws Exception on failure / 실패 시 */
    public void testCapturedPolicyAndReset() throws Exception {
        TestHttpServer server = new TestHttpServer();
        final SwingWebPanel panel = FrameTestSupport.newPanel(350, 130);
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        try {
            server.start();
            final TestHttpServer.Response page = TestHttpServer.Response.html("<!doctype html><script>"
                    + "function state(u){return fetch(u).then(function(){return 'allowed';},function(){return 'denied';});}"
                    + "Promise.all([state('/allowed'),state('/denied')]).then(function(a){sessionStorage.result=a.join('|');});"
                    + "</script>").header("Content-Security-Policy", "connect-src " + server.url("/allowed"))
                    .header("Cache-Control", "no-store");
            server.route("/page", new TestHttpServer.Handler() {
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    entered.countDown();
                    if (!release.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("test did not release the response");
                    }
                    return page;
                }
            });
            server.routeFixed("/allowed", TestHttpServer.Response.ok("text/plain", "yes"));
            server.routeFixed("/denied", TestHttpServer.Response.ok("text/plain", "unexpected"));
            Check.equal("", panel.getContentSecurityPolicy(), "default CSP setting");
            panel.setContentSecurityPolicy("  connect-src 'none'  ");
            Check.equal("connect-src 'none'", panel.getContentSecurityPolicy(), "normalized host CSP setting");
            panel.setPage(server.url("/page"));
            Check.isTrue(entered.await(5, TimeUnit.SECONDS), "navigation reached the response gate");
            SwingUtilities.invokeAndWait(new Runnable() {
                public void run() {
                    panel.resetContentSecurityPolicy();
                }
            });
            release.countDown();
            FrameTestSupport.awaitStored(panel, "result", "denied|denied");
            Check.equal(0, server.count("/allowed"), "started navigation retained the captured host policy");
            panel.refresh(true);
            FrameTestSupport.awaitStored(panel, "result", "allowed|denied");
            Check.equal(1, server.count("/allowed"), "the refresh uses the restored setting");
            Check.equal(0, server.count("/denied"), "the response policy still blocks its own target");
        } finally {
            release.countDown();
            panel.dispose();
            server.stop();
        }
    }

    /** Validates atomically and uses the policy for content provided directly by the host.
     * 설정을 한 번에 검증하고 호스트가 직접 제공한 콘텐츠에도 적용한다.
     * @throws Exception on failure / 실패 시 */
    public void testDirectContentAndInvalidSettings() throws Exception {
        SwingWebPanel panel = FrameTestSupport.newPanel(350, 130);
        try {
            panel.setContentSecurityPolicy("script-src 'none'");
            // 잘못된 설정은 각각 거부하며 기존 제한을 보존한다.
            for (String invalid : new String[] { null, "script-src <invalid>", "script-scr 'none'", "script-src,",
                    "script-src 'none'; script-src 'self'" }) {
                try {
                    panel.setContentSecurityPolicy(invalid);
                    throw new AssertionError("accepted invalid CSP: " + invalid);
                } catch (IllegalArgumentException expected) {
                    Check.equal("script-src 'none'", panel.getContentSecurityPolicy(), "invalid setting preserves the previous policy");
                }
            }
            panel.setContent("<!doctype html><title>blocked</title><style>body{background:#246}</style>"
                    + "<script>document.title='executed';</script>", "text/html");
            FrameTestSupport.awaitPixel(panel, 10, 10, 0x224466, "direct content loaded");
            Check.equal("blocked", panel.getTitle(), "host CSP applies to direct content");
            panel.clean();
            Check.equal("script-src 'none'", panel.getContentSecurityPolicy(), "clean preserves component configuration");
            panel.resetContentSecurityPolicy();
            Check.equal("", panel.getContentSecurityPolicy(), "reset selects the default");
        } finally {
            panel.dispose();
        }
    }

    /** Protects 103 requests, nested markup and a worker's own connections.
     * 103 요청, 중첩 마크업과 워커 자체 연결을 보호한다.
     * @throws Exception on failure / 실패 시 */
    public void testHostPolicyInEarlyRequestsFramesAndWorkers() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(350, 130);
        try {
            server.route("/page", new TestHttpServer.Handler() {
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </early.png>; rel=preload; as=image");
                    return TestHttpServer.Response.html("<!doctype html><script>"
                            + "var w=new Worker('/worker.js');w.onmessage=function(e){sessionStorage.worker=e.data;};"
                            + "</script><iframe src='/frame'></iframe>"
                            + "<iframe srcdoc=\"<script>sessionStorage.local='ran';</script>\"></iframe>"
                            + "<object type='text/html' data='/object'><p id='fallback'>fallback</p></object>");
                }
            });
            server.routeFixed("/frame", TestHttpServer.Response.html("<script>sessionStorage.frame='ran';</script>"));
            server.routeFixed("/object", TestHttpServer.Response.html("<script>sessionStorage.object='ran';</script>"));
            server.routeFixed("/worker.js", TestHttpServer.Response.ok("application/javascript", "fetch('/worker-fetch').then("
                    + "function(){postMessage('unexpected');},function(){postMessage('blocked');});")
                    .header("Content-Security-Policy", "connect-src 'self'"));
            server.start();
            panel.setContentSecurityPolicy("connect-src 'none'; frame-ancestors 'none'; img-src 'none'");
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "worker", "blocked");
            FrameTestSupport.awaitProgress(panel, 100);
            Check.equal(0, server.count("/early.png"), "the host policy prevents the early fetch");
            Check.equal(0, server.count("/worker-fetch"), "the host policy also applies to the worker's own requests");
            Check.equal(null, FrameTestSupport.stored(panel, "frame"), "remote frame was blocked by the host ancestor policy");
            Check.equal(null, FrameTestSupport.stored(panel, "local"), "srcdoc was blocked by the host ancestor policy");
            Check.equal(null, FrameTestSupport.stored(panel, "object"), "object document was blocked by the host ancestor policy");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
