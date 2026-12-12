package org.duckdns.hjow.swingwebpanel.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.ScriptExecutionPolicy;
import org.duckdns.hjow.swingwebpanel.ScriptExecutionPolicy.Mode;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Tests host-based script configuration and its browser integration. / 호스트별 스크립트 설정 및 브라우저 연동을 검증한다. */
public final class ScriptExecutionPolicyTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public ScriptExecutionPolicyTest() {
    }

    /** Verifies defensive copying, address normalization and exact matching.
     * 방어적 복사, 주소 정규화와 정확한 호스트 일치를 검증한다. */
    public void testHostNormalizationAndCopy() {
        List<String> input = new ArrayList<String>(Arrays.asList("EXAMPLE.org.", "bücher.example", "127.0.0.1", "[::1]", "example.org"));
        ScriptExecutionPolicy allowed = new ScriptExecutionPolicy(Mode.ALLOW_LIST, input);
        input.clear();
        Check.equal(4, allowed.getAllowedHosts().size(), "normalized list is copied and deduplicated");
        Check.isTrue(allowed.permits("https://example.org:8080/path"), "domain is case normalized and independent of port");
        Check.isTrue(allowed.permits("https://bücher.example/"), "Unicode domain is allowed");
        Check.isTrue(allowed.permits("https://xn--bcher-kva.example/"), "ASCII form of the same domain is allowed");
        Check.isTrue(allowed.permits("http://127.0.0.1/"), "IPv4 literal is allowed");
        Check.isTrue(allowed.permits("http://[0:0:0:0:0:0:0:1]:81/"), "equivalent IPv6 literal is allowed");
        Check.isFalse(allowed.permits("https://sub.example.org/"), "a domain does not include subdomains");
        Check.isFalse(allowed.permits("https://example.org@other.example/"), "user information is not the host");
        Check.isFalse(allowed.permits("about:blank"), "a hostless address needs an inherited allowed origin");
        try {
            allowed.getAllowedHosts().clear();
            throw new AssertionError("allowed hosts were mutable");
        } catch (UnsupportedOperationException expected) {
            Check.equal(4, allowed.getAllowedHosts().size(), "the public list remains immutable");
        }
        // 주소, 포트, 와일드카드, 구역 지정 IPv6 및 잘못된 IP를 거부한다.
        for (String invalid : new String[] { null, "", "https://a.example", "a.example:8080", "*.example.org", "x/y",
                "user@example.org", "[::1%lo]", "[1]", "256.0.0.1", "127.1" }) {
            try {
                new ScriptExecutionPolicy(Mode.ALLOW_LIST, Collections.singletonList(invalid));
                throw new AssertionError("accepted invalid host: " + invalid);
            } catch (IllegalArgumentException expected) {
                // 유효하지 않은 설정은 인스턴스를 만들지 않는다.
            }
        }
    }

    /** Checks the final address, inherited local frames and independent nested documents.
     * 최종 주소, 로컬 프레임의 오리진 상속과 중첩 문서의 독립 판정을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testRedirectAndNestedHostPolicies() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 200);
        try {
            server.start();
            String denied = server.url("/denied").replace("localhost", "127.0.0.1");
            server.routeFixed("/redirect", TestHttpServer.Response.redirect(302, denied));
            server.routeFixed("/denied", TestHttpServer.Response.html("<!doctype html><title>denied</title>"
                    + "<script>document.title='unexpected';sessionStorage.remote='unexpected';</script>"
                    + "<noscript><p>fallback</p></noscript>"));
            server.routeFixed("/nested", TestHttpServer.Response.html("<!doctype html><script>sessionStorage.nested='ready';</script>"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><script>sessionStorage.opener='ready';</script>"
                    + "<iframe src='/nested'></iframe><iframe src='" + denied + "'></iframe>"
                    + "<iframe srcdoc=\"<script>sessionStorage.local='ready';</script>\"></iframe>"
                    + "<script>var w=new Worker('/worker.js');w.onmessage=function(e){sessionStorage.worker=e.data;};</script>"));
            server.routeFixed("/worker.js", TestHttpServer.Response.ok("application/javascript", "postMessage('ready');"));
            panel.setScriptExecutionPolicy(new ScriptExecutionPolicy(Mode.ALLOW_LIST, Collections.singletonList("localhost")));
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "opener", "ready");
            FrameTestSupport.awaitStored(panel, "nested", "ready");
            FrameTestSupport.awaitStored(panel, "local", "ready");
            FrameTestSupport.awaitStored(panel, "worker", "ready");
            FrameTestSupport.awaitProgress(panel, 100);
            Check.equal(null, FrameTestSupport.stored(panel, "remote"), "the unlisted frame did not run");
            panel.setPage(server.url("/redirect"));
            FrameTestSupport.awaitProgress(panel, 100);
            Check.equal(denied, panel.getPage(), "navigation followed the redirect");
            Check.equal("denied", panel.getTitle(), "the final host determined script permissions");
            Check.equal(null, FrameTestSupport.stored(panel, "remote"), "the redirected document did not run");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Stops existing worker work and honors the separate JavaScript switch.
     * 실행 중인 워커 작업을 중단하고 별도의 JavaScript 활성 설정을 따른다.
     * @throws Exception on failure / 실패 시 */
    public void testBlockAllStopsWorkersAndJavascriptSwitchWins() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 200);
        final CountDownLatch firstTick = new CountDownLatch(1);
        try {
            server.routeFixed("/worker.js", TestHttpServer.Response.ok("application/javascript",
                    "postMessage('ready');setInterval(function(){fetch('/tick').catch(function(){});},30);"));
            server.route("/tick", new TestHttpServer.Handler() {
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    firstTick.countDown();
                    return TestHttpServer.Response.ok("text/plain", "tick").header("Cache-Control", "no-store");
                }
            });
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><title>static</title>"
                    + "<script>document.title='active';var w=new Worker('/worker.js');w.onmessage=function(e){sessionStorage.running=e.data;};</script>"));
            server.routeFixed("/next", TestHttpServer.Response.html("<!doctype html><title>switch</title><script>document.title='unexpected';</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "running", "ready");
            Check.isTrue(firstTick.await(5, TimeUnit.SECONDS), "worker connectivity was active before blocking");
            panel.setScriptExecutionPolicy(new ScriptExecutionPolicy(Mode.BLOCK_ALL, Collections.<String>emptyList()));
            // 취소 직전에 보낸 요청이 서버에 등록될 기회를 준 뒤 새 요청이 없는지 확인한다.
            Thread.sleep(150);
            int stopped = server.count("/tick");
            Thread.sleep(150);
            Check.equal(stopped, server.count("/tick"), "blocked parent cancelled its running worker");
            panel.refresh(true);
            FrameTestSupport.awaitProgress(panel, 100);
            Check.equal("static", panel.getTitle(), "block-all mode prevents script execution on a subsequent navigation");
            Check.equal(1, server.count("/worker.js"), "block-all mode prevents creating another worker");
            panel.setJavascriptEnabled(false);
            panel.setScriptExecutionPolicy(new ScriptExecutionPolicy(Mode.ALLOW_LIST, Collections.singletonList("localhost")));
            panel.setPage(server.url("/next"));
            FrameTestSupport.awaitProgress(panel, 100);
            Check.equal("switch", panel.getTitle(), "manual JavaScript off still wins over the allow list");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
