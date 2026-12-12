package org.duckdns.hjow.swingwebpanel.core;

import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies final HTTP Link declarations across parsing and document reuse. / 파싱과 문서 재사용을 거치는 최종 HTTP Link 선언을 확인한다. */
public class HttpLinkPreloadTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public HttpLinkPreloadTest() {
    }

    /** Applies the source and redirect response policies to separate preload hops.
     * 출발 정책과 리디렉션 응답 정책을 선행 요청의 각 구간에 적용한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testPreloadReferrerPolicyIsRecomputedAfterRedirect() throws Exception {
        TestHttpServer page = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(300, 140);
        try {
            page.start();
            other.start();
            page.routeFixed("/private/page", TestHttpServer.Response.html("<!doctype html><head>"
                    + "<link rel='preload' as='image' href='/default-hop' onload=\"sessionStorage.firstHop='loaded'\">"
                    + "<link rel='preload' as='image' href='/restricted-hop' onload=\"sessionStorage.secondHop='loaded'\">"));
            page.routeFixed("/default-hop", TestHttpServer.Response.redirect(302, other.url("/default.png")));
            page.routeFixed("/restricted-hop", TestHttpServer.Response.redirect(302, other.url("/restricted.png"))
                    .header("Referrer-Policy", "unsafe-url, no-referrer, unrecognized"));
            other.routeFixed("/default.png", TestHttpServer.Response.ok("image/png", "default"));
            other.routeFixed("/restricted.png", TestHttpServer.Response.ok("image/png", "restricted"));
            panel.setPage(page.url("/private/page#fragment"));
            FrameTestSupport.awaitStored(panel, "firstHop", "loaded");
            FrameTestSupport.awaitStored(panel, "secondHop", "loaded");
            Check.equal(page.url("/private/page"), page.last("/default-hop").header("Referer"), "same-origin receives the full sanitized URL");
            Check.equal(page.url("/"), other.last("/default.png").header("Referer"), "default policy sends only the origin after a cross-origin redirect");
            Check.isNull(other.last("/restricted.png").header("Referer"), "redirect response replaces the policy for the next request");
        } finally {
            panel.dispose();
            page.stop();
            other.stop();
        }
    }

    /** Parses repeated header fields, preserving quoted separators and the first relation. / 반복 헤더를 읽고 인용된 구분자와 첫 관계를 보존한다. */
    public void testHeaderFieldSyntax() {
        List<HttpLinkPreload> hints = HttpLinkPreload.parse(Arrays.asList(
                "</x,y>; REL=\"preload alternate\"; as=script; rel=prefetch; title=\"a\\\";b,c\", </img>; rel=preload; as=image",
                "</ignored>; rel=preload; anchor=\"/elsewhere\", </future>; rel=prefetch",
                "</bad>; rel=preload; title=\"unterminated",
                "<relative.css>; rel=preload; as=style; type=\"text/css; charset=utf-8\""), "http://example.test/dir/page");
        Check.equal(3, hints.size(), "accepted valid links across fields");
        Check.equal("http://example.test/x,y", hints.get(0).address, "comma belongs to the target URI");
        Check.equal("a\";b,c", hints.get(0).get("title"), "quoted pair and separators preserved");
        Check.equal("preload alternate", hints.get(0).get("rel"), "first relation parameter");
        Check.equal("http://example.test/img", hints.get(1).address, "next link begins outside quotes");
        Check.equal("http://example.test/dir/relative.css", hints.get(2).address, "relative to the response address");
        Check.equal("text/css; charset=utf-8", hints.get(2).get("type"), "quoted MIME parameters");
    }

    /** Checks that a header preload starts before scripts and is independent of the markup's base element.
     * 헤더 선행 요청이 스크립트 전에 시작되고 마크업의 base 요소와 독립적인지 확인한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testHeaderPreloadUsesResponseBaseAndReferrerPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            String html = "<base href='/other/'><script src=/dir/logic.js></script>"
                    + "<script>sessionStorage.setItem('links',document.getElementsByTagName('link').length);</script>";
            server.routeFixed("/dir/page", TestHttpServer.Response.html(html)
                    .header("Link", "<logic.js>; rel=preload; as=script; type=\"application/javascript\"; referrerpolicy=no-referrer"
                            + ", <print.svg>; rel=preload; as=image; media=print")
                    .header("Link", "<future>; rel=prefetch, <wrong.js>; rel=preload; as=script; type=text/css"));
            server.routeFixed("/dir/logic.js", TestHttpServer.Response.ok("application/javascript", "sessionStorage.setItem('logic','used');")
                    .header("Cache-Control", "no-store"));
            server.start();
            panel.setPage(server.url("/dir/page"));
            Check.equal("used", WorkerTestSupport.await(panel, "logic"), "classic script consumes the header preload");
            Check.equal("0", WorkerTestSupport.await(panel, "links"), "headers create no synthetic DOM link");
            Check.equal(1, server.count("/dir/logic.js"), "one no-store script request");
            Check.isNull(server.last("/dir/logic.js").header("Referer"), "header policy strips referrer");
            Check.equal(0, server.count("/other/logic.js"), "body base cannot change the link context");
            Check.equal(0, server.count("/dir/print.svg"), "nonmatching media is skipped");
            Check.equal(0, server.count("/dir/future"), "prefetch has no Link header processing");
            Check.equal(0, server.count("/dir/wrong.js"), "unsupported MIME is ignored");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** An HTTP responsive image hint is consumed by rendering with JavaScript disabled.
     * 자바스크립트를 끈 경우 HTTP 반응형 이미지 힌트를 렌더러가 소비한다.
     * @throws Exception on fixture failure / 시험 환경 실패 시 */
    public void testResponsiveImageHeaderWithoutScripting() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(300, 160);
        try {
            server.routeFixed("/page", TestHttpServer.Response.html("<style>body{margin:0}</style>"
                    + "<img src=/large.svg srcset='/small.svg 100w, /large.svg 300w' sizes=80px width=32 height=32>")
                    .header("Link", "</large.svg>; rel=preload; as=image; imagesrcset=\"/small.svg 100w, /large.svg 300w\"; imagesizes=80px"));
            server.routeFixed("/small.svg", TestHttpServer.Response.ok("image/svg+xml",
                    "<svg xmlns='http://www.w3.org/2000/svg' width='100' height='100'>"
                    + "<rect width='100' height='100' fill='#345678'/></svg>").header("Cache-Control", "no-store"));
            server.start();
            panel.setJavascriptEnabled(false);
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitPixel(panel, 6, 6, 0x345678, "decoded preloaded SVG paints");
            Check.equal(1, server.count("/small.svg"), "responsive preload and image use one fetch");
            Check.equal(0, server.count("/large.svg"), "other size is not fetched");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
