package org.duckdns.hjow.swingwebpanel.core;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies real HTTP hint timing, document reuse and navigation ownership.
 * 실제 HTTP 힌트의 시점, 문서 재사용 및 탐색 소유권을 확인한다. */
public class EarlyHintsNavigationTest {
    /** Link syntax used by the test server for script resources. / 시험 서버가 스크립트 리소스에 적용하는 Link 문법. */
    private static final String SCRIPT = ">; rel=preload; as=script";
    /** Data read after the script has actually run. / 실제로 스크립트가 실행된 뒤 읽을 데이터. */
    private static final String MARKER = "sessionStorage.setItem('early','executed');";

    /** Makes a new suite. / 새 시험 모음을 만든다. */
    public EarlyHintsNavigationTest() {
    }

    /** Starts an early asset while the final response is withheld, then consumes it once.
     * 최종 응답이 보류된 동안 먼저 리소스를 요청하고 한 번만 소비한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testEarlyAndFinalDeclarationsShareNoStoreScript() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.route("/dir/page", new TestHttpServer.Handler() {
                /** Waits until the request for the early resource arrives. / 이른 리소스의 요청이 도착할 때까지 기다린다.
                 * @param request main navigation / 주 탐색
                 * @return response with duplicate hints / 중복 힌트가 있는 응답
                 * @throws Exception if the interim response cannot be sent / 정보 응답을 보낼 수 없으면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: <logic.js" + SCRIPT,
                            "Link: <bad.js" + SCRIPT + "; type=text/css");
                    request.sendInformational("103 Early Hints", "Link: <ignored.js" + SCRIPT);
                    if (!server.awaitRequests(2, 10000)) {
                        return new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.html("<base href=/elsewhere/>"
                            + "<link rel=preload as=script href=/dir/logic.js onload=\"sessionStorage.setItem('hint','loaded')\">"
                            + "<script src=/dir/logic.js></script>").header("Link", "<logic.js" + SCRIPT);
                }
            });
            registerScript(server, "/dir/logic.js");
            server.start();
            panel.setPage(server.url("/dir/page"));
            FrameTestSupport.awaitStored(panel, "early", "executed");
            FrameTestSupport.awaitStored(panel, "hint", "loaded");
            Check.equal(1, server.count("/dir/logic.js"), "all three declarations reuse one early no-store response");
            Check.equal(0, server.count("/dir/ignored.js"), "only the first 103 is processed");
            Check.equal(0, server.count("/dir/bad.js"), "declared MIME is checked before fetching");
            Check.equal(server.url("/dir/page"), server.last("/dir/logic.js").header("Referer"), "the interim response supplies the referrer");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Keeps the initial hint across same-origin redirects but drops it across a cross-origin round trip.
     * 같은 오리진 리디렉션에서는 최초 힌트를 유지하고, 다른 오리진을 경유하여 돌아오면 폐기한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testRedirectChains() throws Exception {
        final TestHttpServer origin = new TestHttpServer();
        final TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            registerScript(origin, "/switch.js");
            origin.routeFixed("/end", TestHttpServer.Response.html("<script src=/switch.js></script>"));
            origin.start();
            other.routeFixed("/return", TestHttpServer.Response.redirect(302, origin.url("/end")));
            other.start();
            routeRedirectWithHint(origin, "/same", 2, "/end");
            panel.setPage(origin.url("/same"));
            FrameTestSupport.awaitStored(panel, "early", "executed");
            Check.equal(1, origin.count("/switch.js"), "same-origin redirect preserves the staged response");

            panel.clean();
            routeRedirectWithHint(origin, "/cross", origin.requests().size() + 2, other.url("/return"));
            panel.setPage(origin.url("/cross"));
            FrameTestSupport.awaitStored(panel, "early", "executed");
            Check.equal(3, origin.count("/switch.js"), "the returned origin cannot consume the discarded 103 response");
            Check.equal(origin.url("/end"), panel.getPage(), "round trip ends back at the original origin");
        } finally {
            panel.dispose();
            origin.stop();
            other.stop();
        }
    }

    /** Accepts a new first 103 from the next origin after abandoning the old one.
     * 이전 오리진의 힌트를 폐기한 뒤 다음 오리진에서 새 첫 103을 받는다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testRedirectTargetCanSendNewHints() throws Exception {
        TestHttpServer origin = new TestHttpServer();
        final TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            registerScript(origin, "/switch.js");
            registerScript(other, "/switch.js");
            other.route("/end", new TestHttpServer.Handler() {
                /** Requires a pre-final fetch from the redirected origin. / 이동한 오리진에서 최종 응답 전 요청을 요구한다.
                 * @param request redirected navigation / 리디렉션한 탐색
                 * @return final script consumer / 최종 스크립트 소비자
                 * @throws Exception if the server cannot send the hint / 서버가 힌트를 보낼 수 없으면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </switch.js" + SCRIPT);
                    return other.awaitRequests(2, 10000) ? TestHttpServer.Response.html("<script src=/switch.js></script>")
                            : new TestHttpServer.Response(500);
                }
            });
            other.start();
            routeRedirectWithHint(origin, "/begin", 2, other.url("/end"));
            origin.start();
            panel.setPage(origin.url("/begin"));
            FrameTestSupport.awaitStored(panel, "early", "executed");
            Check.equal(1, origin.count("/switch.js"), "old origin started the hinted load");
            Check.equal(1, other.count("/switch.js"), "next origin's 103 is consumed independently");
        } finally {
            panel.dispose();
            origin.stop();
            other.stop();
        }
    }

    /** Keeps a cancelled navigation's no-store response out of the replacement document.
     * 취소한 탐색의 no-store 응답이 교체 문서에 들어오지 않는지 확인한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testReplacementDuringHints() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        final CountDownLatch replacement = new CountDownLatch(1);
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            registerScript(server, "/switch.js");
            server.route("/early", new TestHttpServer.Handler() {
                /** Holds the abandoned final document while the replacement loads. / 교체 문서가 로드되는 동안 취소할 최종 문서를 보류한다.
                 * @param request initial navigation / 최초 탐색
                 * @return abandoned response / 취소해 폐기할 응답
                 * @throws Exception if sending fails / 전송에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </switch.js" + SCRIPT);
                    replacement.await(10, TimeUnit.SECONDS);
                    return TestHttpServer.Response.html("abandoned");
                }
            });
            server.routeFixed("/replacement", TestHttpServer.Response.html("<script src=/switch.js></script>"));
            server.start();
            panel.setPage(server.url("/early"));
            Check.isTrue(server.awaitRequests(2, 10000), "asset requested before the old final response exists");
            panel.setPage(server.url("/replacement"));
            FrameTestSupport.awaitStored(panel, "early", "executed");
            Check.equal(2, server.count("/switch.js"), "replacement fetches its own no-store response");
            Check.equal(server.url("/replacement"), panel.getPage(), "only the replacement is confirmed");
        } finally {
            replacement.countDown();
            panel.dispose();
            server.stop();
        }
    }

    /** Drops staged responses when the main connection closes before a final response.
     * 최종 응답 전에 주 연결이 닫히면 준비한 응답을 폐기한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testFailedFinalTransferDropsHints() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            registerScript(server, "/switch.js");
            server.route("/failure", new TestHttpServer.Handler() {
                /** Drops the document connection after receiving the hint's asset request. / 힌트의 리소스 요청을 받은 뒤 문서 연결을 끊는다.
                 * @param request main navigation / 주 탐색
                 * @return failure fixture / 실패 시험 응답
                 * @throws Exception if sending fails / 전송에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </switch.js" + SCRIPT);
                    TestHttpServer.Response failure = new TestHttpServer.Response(500);
                    failure.dropWithoutResponse = server.awaitRequests(2, 10000);
                    return failure;
                }
            });
            server.routeFixed("/next", TestHttpServer.Response.html("<script src=/switch.js></script>"));
            server.start();
            panel.setPage(server.url("/failure"));
            WorkerTestSupport.awaitPage(panel, server.url("/failure"));
            Check.equal(1, server.count("/switch.js"), "the failed navigation really received an early asset");
            panel.setPage(server.url("/next"));
            FrameTestSupport.awaitStored(panel, "early", "executed");
            Check.equal(2, server.count("/switch.js"), "the following navigation uses its own response");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Rejects an early response that was fetched under a different embedder policy.
     * 다른 삽입 정책으로 가져온 이른 응답을 거부한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testFinalEmbedderPolicyPreventsEarlyResponseExecution() throws Exception {
        TestHttpServer server = new TestHttpServer();
        final TestHttpServer asset = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            registerScript(asset, "/switch.js");
            asset.start();
            server.route("/document", new TestHttpServer.Handler() {
                /** Enforces cross-origin response permission in the final page. / 최종 페이지에 교차 오리진 응답 허가를 적용한다.
                 * @param request main navigation / 주 탐색
                 * @return final policy and document / 최종 정책과 문서
                 * @throws Exception if the fixture cannot send or wait / 시험에서 전송하거나 기다릴 수 없으면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    String url = asset.url("/switch.js");
                    request.sendInformational("103 Early Hints", "Link: <" + url + SCRIPT);
                    if (!asset.awaitRequests(1, 10000)) {
                        return new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.html("<script src='" + url + "'></script>"
                            + "<script>sessionStorage.setItem('after','ready')</script>")
                            .header("Cross-Origin-Embedder-Policy", "require-corp");
                }
            });
            server.start();
            panel.setPage(server.url("/document"));
            FrameTestSupport.awaitStored(panel, "after", "ready");
            Check.isNull(WorkerTestSupport.value(panel, "early"), "unpermitted cross-origin script did not execute");
            Check.equal(2, asset.count("/switch.js"), "final consumer rechecks with its own embedder policy");
        } finally {
            panel.dispose();
            server.stop();
            asset.stop();
        }
    }

    /** Registers a no-store script so the HTTP cache cannot conceal duplicate requests.
     * HTTP 캐시가 중복 요청을 숨기지 못하도록 no-store 스크립트를 등록한다.
     * @param server loopback server / 루프백 서버
     * @param path script path / 스크립트 경로 */
    private static void registerScript(TestHttpServer server, String path) {
        server.routeFixed(path, TestHttpServer.Response.ok("application/javascript", MARKER).header("Cache-Control", "no-store"));
    }

    /** Starts a script hint before sending a redirect. / 리디렉션을 보내기 전에 스크립트 힌트를 시작한다.
     * @param server loopback server / 루프백 서버
     * @param path redirect route / 리디렉션 경로
     * @param requests minimum requests before sending redirect / 리디렉션 전 필요한 최소 요청 수
     * @param target redirect destination / 리디렉션 목적지 */
    private static void routeRedirectWithHint(final TestHttpServer server, String path, final int requests, final String target) {
        server.route(path, new TestHttpServer.Handler() {
            /** Waits for the early request before redirecting. / 리디렉션하기 전에 이른 요청을 기다린다.
             * @param request current navigation hop / 현재 탐색 구간
             * @return redirect or fixture failure / 리디렉션 또는 시험 오류
             * @throws Exception if the server cannot send the hint / 서버가 힌트를 보낼 수 없으면 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                request.sendInformational("103 Early Hints", "Link: </switch.js" + SCRIPT);
                return server.awaitRequests(requests, 10000) ? TestHttpServer.Response.redirect(302, target) : new TestHttpServer.Response(500);
            }
        });
    }
}
