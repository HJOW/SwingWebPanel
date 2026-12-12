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
            WorkerTestSupport.awaitPage(panel, origin.url("/end"));
            FrameTestSupport.awaitStored(panel, "early", "executed");
            Check.equal(1, origin.count("/switch.js"), "same-origin redirect preserves the staged response");

            panel.clean();
            WorkerTestSupport.awaitPage(panel, "about:blank");
            routeRedirectWithHint(origin, "/cross", origin.requests().size() + 2, other.url("/return"));
            panel.setPage(origin.url("/cross"));
            WorkerTestSupport.awaitPage(panel, origin.url("/end"));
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
            WorkerTestSupport.awaitPage(panel, server.url("/replacement"));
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

    /** Revalidates cached markup with a 304 while starting a fresh early asset before the 304 arrives.
     * 304를 받기 전에 이른 리소스를 새로 요청하고 캐시의 마크업을 304로 재검증한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testConditionalResponseDeliversHintsBeforeUsingStoredMarkup() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/switch.js", TestHttpServer.Response.ok("application/javascript", "sessionStorage.setItem('count',"
                    + "Number(sessionStorage.getItem('count'))+1)").header("Cache-Control", "no-store"));
            server.route("/page", new TestHttpServer.Handler() {
                /** Sends the same stored markup on the first visit and 103 followed by 304 on revalidation.
                 * 첫 방문에는 저장할 마크업을 보내고 재검증 때에는 103 뒤에 304를 보낸다.
                 * @param request initial or conditional navigation / 첫 탐색 또는 조건부 탐색
                 * @return response with entity or validator / 본문 또는 검증자가 있는 응답
                 * @throws Exception if sending fails / 전송에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    if ("\"page\"".equals(request.header("If-None-Match"))) {
                        request.sendInformational("103 Early Hints", "Link: </switch.js" + SCRIPT);
                        return server.awaitRequests(4, 10000) ? new TestHttpServer.Response(304).header("ETag", "\"page\"")
                                : new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.html("<script src=/switch.js></script>").header("Cache-Control", "no-cache")
                            .header("ETag", "\"page\"");
                }
            });
            server.start();
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "count", "1");
            WorkerTestSupport.awaitPage(panel, server.url("/page"));
            panel.refresh();
            FrameTestSupport.awaitStored(panel, "count", "2");
            Check.equal(2, server.count("/page"), "one conditional navigation");
            Check.equal("\"page\"", server.last("/page").header("If-None-Match"), "stored page validator was sent");
            Check.equal(2, server.count("/switch.js"), "the stored markup consumes the new no-store response once");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies a frame uses its early response on the document queue.
     * 프레임이 문서 큐에서 자기 선행 응답을 사용하는지 확인한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testFrameConsumesItsOwnEarlyResponse() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            registerScript(server, "/switch.js");
            server.routeFixed("/parent", TestHttpServer.Response.html("<iframe src=/child></iframe>"));
            server.route("/child", new TestHttpServer.Handler() {
                /** Waits for the asset before sending the frame markup. / 리소스를 기다렸다가 프레임 마크업을 보낸다.
                 * @param request frame document request / 프레임 문서 요청
                 * @return frame response / 프레임 응답
                 * @throws Exception if sending fails / 전송에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </switch.js" + SCRIPT);
                    return server.awaitRequests(3, 10000) ? TestHttpServer.Response.html("<script src=/switch.js></script>")
                            .header("Link", "</switch.js" + SCRIPT) : new TestHttpServer.Response(500);
                }
            });
            server.start();
            panel.setPage(server.url("/parent"));
            FrameTestSupport.awaitStored(panel, "early", "executed");
            Check.equal(1, server.count("/switch.js"), "frame consumes the no-store response once");
            Check.equal(server.url("/child"), server.last("/switch.js").header("Referer"), "frame's own response supplied the referrer");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Cancels a frame navigation with staged hints when its source changes.
     * 프레임 주소가 바뀌면 준비한 힌트가 있는 탐색을 취소한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testReplacedFrameDropsEarlyResponse() throws Exception {
        TestHttpServer server = new TestHttpServer();
        final CountDownLatch release = new CountDownLatch(1);
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            registerScript(server, "/switch.js");
            server.routeFixed("/parent", TestHttpServer.Response.html("<script>onmessage=function(){"
                    + "document.getElementById('frame').src='/replacement';};</script><iframe id=frame src=/child></iframe>"));
            server.routeFixed("/replacement", TestHttpServer.Response.html("<script src=/switch.js></script>"));
            server.route("/child", new TestHttpServer.Handler() {
                /** Keeps the old frame document from finishing before the host replaces it.
                 * 호스트가 바꾸기 전에 기존 프레임 문서가 완료되지 않도록 보류한다.
                 * @param request frame document request / 프레임 문서 요청
                 * @return abandoned markup / 폐기할 마크업
                 * @throws Exception if sending fails / 전송에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </switch.js" + SCRIPT);
                    release.await(15, TimeUnit.SECONDS);
                    return TestHttpServer.Response.html("abandoned frame");
                }
            });
            server.start();
            panel.setPage(server.url("/parent"));
            WorkerTestSupport.awaitPage(panel, server.url("/parent"));
            Check.isTrue(server.awaitRequests(3, 10000), "the old frame's early asset reached the server");
            panel.postMessage("replace");
            FrameTestSupport.awaitStored(panel, "early", "executed");
            Check.equal(2, server.count("/switch.js"), "replacement frame loads its own response");
            Check.equal(server.url("/replacement"), server.last("/switch.js").header("Referer"), "replacement has the new referrer");
        } finally {
            release.countDown();
            panel.dispose();
            server.stop();
        }
    }

    /** Reads an opaque frame's final document without using the response origin's speculative credentials.
     * 응답 오리진의 추측 요청 자격 증명을 쓰지 않고 불투명 프레임의 최종 문서를 읽는다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testOpaqueFrameReadsFinalResponseWithoutSpeculation() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            registerScript(server, "/switch.js");
            server.routeFixed("/parent", TestHttpServer.Response.html("<script>onmessage=function(e){"
                    + "sessionStorage.setItem(e.data,e.origin);};</script><iframe sandbox=allow-scripts src=/opaque></iframe>"));
            server.route("/opaque", new TestHttpServer.Handler() {
                /** Sends an unused speculative script link before the opaque document. / 불투명 문서에 앞서 쓰이지 않을 선행 스크립트 링크를 보낸다.
                 * @param request frame document request / 프레임 문서 요청
                 * @return opaque frame markup / 불투명 프레임 마크업
                 * @throws Exception if sending fails / 전송에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </switch.js" + SCRIPT);
                    return TestHttpServer.Response.html("<script>parent.postMessage('opaque-ready','*')</script>");
                }
            });
            server.start();
            panel.setPage(server.url("/parent"));
            FrameTestSupport.awaitStored(panel, "opaque-ready", "null");
            Check.equal(0, server.count("/switch.js"), "opaque document does not get a normal-origin speculative request");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks early policy matching before the first request and before each redirect hop.
     * 최초 요청과 각 리디렉션 구간을 보내기 전에 정보 응답 정책을 검사한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testEarlyContentSecurityPolicyControlsActualRequests() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        final TestHttpServer cross = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            registerScript(server, "/switch.js");
            registerScript(cross, "/direct.js");
            registerScript(cross, "/redirected.js");
            cross.start();
            server.routeFixed("/jump", TestHttpServer.Response.redirect(302, cross.url("/redirected.js")));
            server.routeFixed("/eventual.svg", TestHttpServer.Response.ok("image/svg+xml",
                    "<svg xmlns='http://www.w3.org/2000/svg' width='2' height='2'/>").header("Cache-Control", "no-store"));
            server.route("/csp", new TestHttpServer.Handler() {
                /** Allows local script hints and denies images and cross-origin scripts in the 103.
                 * 103의 로컬 스크립트 힌트를 허용하고 이미지 및 교차 오리진 스크립트를 거부한다.
                 * @param request main navigation / 주 탐색
                 * @return final unprotected document / 최종 정책을 지정하지 않은 문서
                 * @throws Exception if sending or waiting fails / 전송이나 대기에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Content-Security-Policy: default-src 'none'; script-src 'self'",
                            "Link: </switch.js" + SCRIPT, "Link: </jump" + SCRIPT,
                            "Link: <" + cross.url("/direct.js") + SCRIPT, "Link: </eventual.svg>; rel=preload; as=image");
                    if (!server.awaitRequests(3, 10000) || server.count("/eventual.svg") != 0) {
                        return new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.html("<link rel=preload as=script href=/jump onerror=\"sessionStorage.setItem('cross','blocked')\">"
                            + "<script src=/switch.js></script>"
                            + "<img src=/eventual.svg onload=\"sessionStorage.setItem('image','loaded')\">");
                }
            });
            server.start();
            panel.setPage(server.url("/csp"));
            FrameTestSupport.awaitStored(panel, "early", "executed");
            FrameTestSupport.awaitStored(panel, "image", "loaded");
            FrameTestSupport.awaitStored(panel, "cross", "blocked");
            Check.equal(1, server.count("/switch.js"), "the allowed early script is consumed once");
            Check.equal(1, server.count("/eventual.svg"), "the early image policy applies before the final document requests its image");
            Check.equal(1, server.count("/jump"), "same-origin initial hop was allowed");
            Check.equal(0, cross.count("/direct.js"), "disallowed direct target never receives a request");
            Check.equal(0, cross.count("/redirected.js"), "CSP stops the next hop before sending the request");
        } finally {
            panel.dispose();
            server.stop();
            cross.stop();
        }
    }

    /** Keeps valid early CSS while applying the final document's policy to every consumer.
     * 유효한 이른 CSS는 유지하고 모든 소비에는 최종 문서 정책을 적용한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testFinalContentPolicyKeepsOnlyAllowedStylesheetResponse() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        final TestHttpServer cross = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/allowed.css", TestHttpServer.Response.ok("text/css", "#probe{width:119px}").header("Cache-Control", "no-store"));
            cross.routeFixed("/blocked.css", TestHttpServer.Response.ok("text/css", "#probe{width:292px}").header("Cache-Control", "no-store"));
            cross.routeFixed("/normal.css", TestHttpServer.Response.ok("text/css", "#probe{width:313px}").header("Cache-Control", "no-store"));
            cross.start();
            server.route("/css", new TestHttpServer.Handler() {
                /** Starts two early fetches and allows only same-origin styles in the final document.
                 * 두 선행 요청을 시작하며 최종 문서에는 같은 오리진 스타일만 허용한다.
                 * @param request main navigation / 주 탐색
                 * @return final document and policy / 최종 문서와 정책
                 * @throws Exception if sending or waiting fails / 전송이나 대기에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    String blocked = cross.url("/blocked.css");
                    request.sendInformational("103 Early Hints", "Link: </allowed.css>; rel=preload; as=style",
                            "Link: <" + blocked + ">; rel=preload; as=style");
                    if (!server.awaitRequests(2, 10000) || !cross.awaitRequests(1, 10000)) {
                        return new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.html("<link rel=stylesheet href=/allowed.css><link rel=stylesheet href='" + blocked
                            + "'><link rel=stylesheet href='" + cross.url("/normal.css") + "'><div id=probe></div>"
                            + "<script>sessionStorage.setItem('width',getComputedStyle(document.getElementById('probe')).width)</script>")
                            .header("Content-Security-Policy", "style-src 'self'");
                }
            });
            server.start();
            panel.setPage(server.url("/css"));
            FrameTestSupport.awaitStored(panel, "width", "119px");
            Check.equal(1, server.count("/allowed.css"), "allowed no-store CSS is not fetched again");
            Check.equal(1, cross.count("/blocked.css"), "retained early response is not visible or requested again");
            Check.equal(0, cross.count("/normal.css"), "ordinary CSS load obeys the final policy before connecting");
        } finally {
            panel.dispose();
            server.stop();
            cross.stop();
        }
    }

    /** Checks both URLs of a previously allowed response under the final policy.
     * 앞서 허용한 응답의 최초 주소와 최종 주소를 확정 정책으로 검사한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testFinalContentPolicyChecksRedirectedPreloadAddress() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        final TestHttpServer cross = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            cross.routeFixed("/redirected.css", TestHttpServer.Response.ok("text/css", "#probe{width:213px}").header("Cache-Control", "no-store"));
            cross.start();
            server.routeFixed("/jump.css", TestHttpServer.Response.redirect(302, cross.url("/redirected.css")));
            server.routeFixed("/allowed.css", TestHttpServer.Response.ok("text/css", "#probe{width:99px}"));
            server.route("/redirect-policy", new TestHttpServer.Handler() {
                /** Waits for the cross-origin early hop before sending a restrictive final policy.
                 * 교차 오리진 선행 구간을 기다린 뒤 제한하는 최종 정책을 보낸다.
                 * @param request main navigation / 주 탐색
                 * @return final document and its policy / 최종 문서와 정책
                 * @throws Exception if sending or waiting fails / 전송이나 대기에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </jump.css>; rel=preload; as=style");
                    if (!cross.awaitRequests(1, 10000)) {
                        return new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.html("<link rel=stylesheet href=/allowed.css><link rel=stylesheet href=/jump.css>"
                            + "<div id=probe></div><script>sessionStorage.setItem('width',getComputedStyle(document.getElementById('probe')).width)</script>")
                            .header("Content-Security-Policy", "style-src 'self'");
                }
            });
            server.start();
            panel.setPage(server.url("/redirect-policy"));
            FrameTestSupport.awaitStored(panel, "width", "99px");
            Check.equal(1, server.count("/jump.css"), "the consumer checks the known redirect without requesting it again");
            Check.equal(1, cross.count("/redirected.css"), "only the early request reached this host");
        } finally {
            panel.dispose();
            server.stop();
            cross.stop();
        }
    }

    /** Checks CSP for an early Fetch response and ordinary Fetch and image requests.
     * 이른 Fetch 응답과 일반 Fetch·이미지 요청의 CSP를 확인한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testFinalContentPolicyRejectsEarlyAndOrdinaryFetch() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/early-data", TestHttpServer.Response.ok("text/plain", "early").header("Cache-Control", "no-store"));
            server.routeFixed("/ordinary", TestHttpServer.Response.ok("text/plain", "ordinary"));
            server.routeFixed("/ordinary-image", TestHttpServer.Response.ok("image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg'/>"));
            server.route("/fetch-policy", new TestHttpServer.Handler() {
                /** Makes a matching early response available under a later stricter policy.
                 * 나중에 더 제한하는 정책에서 일치 선행 응답을 받게 한다.
                 * @param request main navigation / 주 탐색
                 * @return document and policy / 문서와 정책
                 * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </early-data>; rel=preload; as=fetch; crossorigin");
                    if (!server.awaitRequests(2, 10000)) {
                        return new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.html("<script>function check(url,key){fetch(url).then(function(){"
                            + "sessionStorage.setItem(key,'resolved')},function(e){sessionStorage.setItem(key,e.name)}); }"
                            + "check('/early-data','earlyFetch');check('/ordinary','ordinaryFetch');</script>"
                            + "<img src=/ordinary-image onerror=\"sessionStorage.setItem('ordinaryImage','blocked')\">")
                            .header("Content-Security-Policy", "connect-src 'none'; img-src 'none'");
                }
            });
            server.start();
            panel.setPage(server.url("/fetch-policy"));
            FrameTestSupport.awaitStored(panel, "earlyFetch", "TypeError");
            FrameTestSupport.awaitStored(panel, "ordinaryFetch", "TypeError");
            FrameTestSupport.awaitStored(panel, "ordinaryImage", "blocked");
            Check.equal(1, server.count("/early-data"), "the final document cannot access the early response");
            Check.equal(0, server.count("/ordinary"), "the ordinary fetch is blocked before touching the network");
            Check.equal(0, server.count("/ordinary-image"), "the ordinary image is blocked before touching the network");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** A parent policy checks the frame address before any child request or hint can start.
     * 자식 요청 또는 힌트를 시작하기 전에 부모 정책으로 프레임 주소를 확인한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testFinalContentPolicyBlocksFrameBeforeRequest() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/parent-policy", TestHttpServer.Response.html("<iframe src=/blocked-frame></iframe>"
                    + "<script>onload=function(){sessionStorage.setItem('loadComplete','ready')}</script>")
                    .header("Content-Security-Policy", "frame-src 'none'"));
            server.routeFixed("/blocked-frame", TestHttpServer.Response.html("this should not be requested"));
            server.start();
            panel.setPage(server.url("/parent-policy"));
            FrameTestSupport.awaitStored(panel, "loadComplete", "ready");
            Check.equal(0, server.count("/blocked-frame"), "the frame never reaches the network");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Applies each script's nonce and parser insertion state before consuming an early response.
     * 선행 응답을 소비하기 전에 스크립트별 nonce와 파서 삽입 상태를 적용한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testFinalScriptPolicyUsesNonceAndParserMetadata() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/classic.js", TestHttpServer.Response.ok("application/javascript", "sessionStorage.setItem('classic','ran')")
                    .header("Cache-Control", "no-store"));
            server.routeFixed("/blocked.js", TestHttpServer.Response.ok("application/javascript", "sessionStorage.setItem('blocked','ran')")
                    .header("Cache-Control", "no-store"));
            server.routeFixed("/module.js", TestHttpServer.Response.ok("application/javascript", "sessionStorage.setItem('module','ran')")
                    .header("Cache-Control", "no-store"));
            server.routeFixed("/dynamic.js", TestHttpServer.Response.ok("application/javascript", "sessionStorage.setItem('dynamic','ran')")
                    .header("Cache-Control", "no-store"));
            server.route("/script-policy", new TestHttpServer.Handler() {
                /** Stages a permitted classic and a parser script that the final CSP denies.
                 * 최종 CSP가 허용할 일반 스크립트와 거부할 파서 스크립트를 준비한다.
                 * @param request main navigation / 주 탐색
                 * @return final document with different script policies / 스크립트별 정책 결과가 다른 최종 문서
                 * @throws Exception if the HTTP fixture fails / HTTP 시험 환경에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </classic.js" + SCRIPT, "Link: </blocked.js" + SCRIPT);
                    if (!server.awaitRequests(3, 10000)) {
                        return new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.html("<script nonce=valid>document.addEventListener('error',function(e){"
                            + "if(e.target.id)sessionStorage.setItem(e.target.id,e.type);},true);"
                            + "var dynamic=document.createElement('script');dynamic.src='/dynamic.js';document.head.appendChild(dynamic);</script>"
                            + "<script id=deniedClassic src=/blocked.js></script><script nonce=valid src=/classic.js></script>"
                            + "<script id=deniedModule type=module src=/module.js></script>"
                            + "<script nonce=valid type=module src=/module.js></script>")
                            .header("Content-Security-Policy", "script-src 'nonce-valid' 'strict-dynamic'");
                }
            });
            server.start();
            panel.setPage(server.url("/script-policy"));
            FrameTestSupport.awaitStored(panel, "classic", "ran");
            FrameTestSupport.awaitStored(panel, "dynamic", "ran");
            FrameTestSupport.awaitStored(panel, "module", "ran");
            FrameTestSupport.awaitStored(panel, "deniedClassic", "error");
            FrameTestSupport.awaitStored(panel, "deniedModule", "error");
            Check.isNull(WorkerTestSupport.value(panel, "blocked"), "unauthorized parser script cannot execute the early body");
            Check.equal(1, server.count("/classic.js"), "the nonce-authorized classic uses its early response once");
            Check.equal(1, server.count("/blocked.js"), "the denied classic makes no final request");
            Check.equal(1, server.count("/module.js"), "invalid module metadata cannot replace the allowed request");
            Check.equal(1, server.count("/dynamic.js"), "strict-dynamic permits the dynamic script");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Reports load or error to actual Link elements according to the final policy.
     * 실제 Link 요소에 최종 정책에 따른 load 또는 error를 알린다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testFinalContentPolicyRechecksLinkEvents() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        final TestHttpServer cross = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            String image = "<svg xmlns='http://www.w3.org/2000/svg' width='2' height='2'/>";
            server.routeFixed("/good.svg", TestHttpServer.Response.ok("image/svg+xml", image).header("Cache-Control", "no-store"));
            cross.routeFixed("/bad.svg", TestHttpServer.Response.ok("image/svg+xml", image).header("Cache-Control", "no-store"));
            cross.start();
            server.routeFixed("/jump.svg", TestHttpServer.Response.redirect(302, cross.url("/bad.svg")));
            server.route("/link-events", new TestHttpServer.Handler() {
                /** Stages two images and supplies events for their final declarations.
                 * 이미지 두 개를 준비하고 최종 선언이 이벤트를 받을 문서를 보낸다.
                 * @param request main navigation / 주 탐색
                 * @return final links and policy / 최종 링크와 정책
                 * @throws Exception if sending or waiting fails / 전송이나 대기에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </good.svg>; rel=preload; as=image",
                            "Link: </jump.svg>; rel=preload; as=image");
                    if (!server.awaitRequests(3, 10000) || !cross.awaitRequests(1, 10000)) {
                        return new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.html("<script>function record(e){if(e.target.id)"
                            + "sessionStorage.setItem(e.target.id,e.type+':'+e.isTrusted);}"
                            + "document.addEventListener('load',record,true);document.addEventListener('error',record,true);</script>"
                            + "<link id=allowed rel=preload as=image href=/good.svg><link id=redirected rel=preload as=image href=/jump.svg>"
                            + "<link id=direct rel=preload as=image href='" + cross.url("/bad.svg") + "'>")
                            .header("Content-Security-Policy", "img-src 'self'");
                }
            });
            server.start();
            panel.setPage(server.url("/link-events"));
            FrameTestSupport.awaitStored(panel, "allowed", "load:true");
            FrameTestSupport.awaitStored(panel, "redirected", "error:true");
            FrameTestSupport.awaitStored(panel, "direct", "error:true");
            Check.equal(1, server.count("/good.svg"), "allowed event observes the staged response");
            Check.equal(1, server.count("/jump.svg"), "link reports its known redirect without refetching");
            Check.equal(1, cross.count("/bad.svg"), "the final blocked links never reach the cross-origin server");
        } finally {
            panel.dispose();
            server.stop();
            cross.stop();
        }
    }

    /** Applies CSP nonce changes to a stylesheet and leaves imports to their own source checks.
     * 스타일시트의 CSP nonce 변경을 적용하고 import는 고유 소스 조건을 검사한다.
     * @throws Exception if the fixture fails / 시험 환경에서 실패하면 */
    public void testFinalStylesheetNonceChanges() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/nonce.css", TestHttpServer.Response.ok("text/css", "@import '/import.css';#probe{width:155px}")
                    .header("Cache-Control", "no-store"));
            server.routeFixed("/import.css", TestHttpServer.Response.ok("text/css", "div{height:99px}"));
            server.routeFixed("/nonce-style", TestHttpServer.Response.html("<link id=sheet rel=stylesheet nonce=valid href=/nonce.css>"
                    + "<div id=probe></div><script>var probe=document.getElementById('probe');"
                    + "sessionStorage.setItem('before',getComputedStyle(probe).width);"
                    + "onload=function(){document.getElementById('sheet').removeAttribute('nonce');"
                    + "setInterval(function(){if(getComputedStyle(probe).width!=='155px')sessionStorage.setItem('after','removed')},10);};"
                    + "</script>").header("Content-Security-Policy", "style-src 'nonce-valid'"));
            server.start();
            panel.setPage(server.url("/nonce-style"));
            FrameTestSupport.awaitStored(panel, "before", "155px");
            FrameTestSupport.awaitStored(panel, "after", "removed");
            Check.equal(1, server.count("/nonce.css"), "only the link with the valid nonce uses the stylesheet");
            Check.equal(0, server.count("/import.css"), "an import does not inherit the link's nonce");
        } finally {
            panel.dispose();
            server.stop();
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
