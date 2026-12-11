package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.Icon;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.net.CookieStore;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies actual icon requests, decoding and snapshot lifetime. / 실제 아이콘 요청, 디코딩과 스냅샷 수명을 검증한다. */
public class PageLinkIconsTest {
    /** The isolated server for each case. / 사례별 독립 서버. */
    private TestHttpServer server;
    /** Owns the test document and its queue. / 시험 문서와 큐를 소유한다. */
    private BrowserSession session;
    /** Loads resources and publishes the top-level result. / 리소스를 읽고 최상위 결과를 게시한다. */
    private PageView view;

    /** Creates the suite. / 시험 모음을 만든다. */
    public PageLinkIconsTest() {
    }

    /** Prepares a real view with scripting disabled. / 스크립트를 끈 실제 뷰를 준비한다. */
    public void setUp() {
        server = new TestHttpServer();
        ResourceFetcher fetcher = new ResourceFetcher(null, FetchLimits.DEFAULT, null);
        CookieStore cookies = new CookieStore();
        ParsingPageLoader loader = new ParsingPageLoader(new NetworkPageLoader(fetcher, cookies));
        session = new BrowserSession(loader, null);
        session.setJavascriptEnabled(false);
        view = new PageView(session, new ViewMetrics(), new PageView.Host() {
            /** Accepts the asynchronous notification. / 비동기 통지를 받는다. */
            public void viewChanged() {
            }
        }, fetcher, cookies);
        loader.bindScripts(session, fetcher, cookies, view);
    }

    /** Retires the view and its server. / 뷰와 서버를 해제한다. */
    public void tearDown() {
        view.dispose();
        session.dispose();
        server.stop();
    }

    /** Verifies HTML token rules, same-score tree order, failures and shared image requests.
     * HTML 토큰 규칙, 동점의 트리 순서, 실패 및 공유 이미지 요청을 확인한다.
     * @throws Exception if the asynchronous fixture fails / 비동기 시험 실패 시 */
    public void testCandidateRankingAndSharedCache() throws Exception {
        server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><base href='/icons/'>"
                + "<link rel='shortcut&#9;ICON' href=first.svg sizes='32x32 16X16'>"
                + "<link rel=icon href=good.svg sizes=16x16>"
                + "<link rel=icon href=broken.svg sizes=16x16>"
                + "<link rel=icon href=unsupported.svg sizes=16x16 type=image/x-unknown>"
                + "<link rel=icon href=print.svg sizes=16x16 media=print>"
                + "<link rel=icon href=wrong.svg sizes='016x16 16x16x16'>"
                + "<link rel=icon href=vector.svg sizes=ANY>"
                + "<body><img src=good.svg alt='same source'>"));
        server.routeFixed("/icons/broken.svg", TestHttpServer.Response.ok("image/svg+xml", "not an image"));
        server.routeFixed("/icons/good.svg", svg("#f00000"));
        server.start();
        open("/page");
        awaitColor(0xfff00000);
        Check.equal(1, server.count("/icons/broken.svg"), "latest exact size tried first");
        Check.equal(1, server.count("/icons/good.svg"), "icon and image share one fetch");
        Check.equal(0, server.count("/icons/first.svg"), "earlier exact candidate unused");
        Check.equal(0, server.count("/icons/unsupported.svg"), "unsupported type is filtered");
        Check.equal(0, server.count("/icons/print.svg"), "nonmatching media is filtered");
        Check.equal(0, server.count("/icons/wrong.svg"), "invalid sizes cannot outrank an exact match");
        Check.equal(0, server.count("/icons/vector.svg"), "scalable candidate follows exact bitmap size");
    }

    /** Verifies reranking after viewport and DOM changes, with resource reuse. / 뷰포트와 DOM 변경 후 다시 고르고 리소스를 재사용하는지 확인한다.
     * @throws Exception if the asynchronous fixture fails / 비동기 시험 실패 시 */
    public void testViewportAndMutations() throws Exception {
        server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html>"
                + "<link id=regular rel=icon href=large.svg sizes=32x32>"
                + "<link id=conditional rel=icon href=small.svg sizes=any media='(max-width: 250px)'>"
                + "<link rel=icon href=mini.svg sizes=8x8>"));
        server.routeFixed("/large.svg", svg("#123400"));
        server.routeFixed("/small.svg", svg("#345600"));
        server.routeFixed("/replacement.svg", svg("#567800"));
        server.start();
        view.setViewport(500, 200);
        open("/page");
        awaitColor(0xff123400);
        view.setViewport(200, 200);
        awaitColor(0xff345600);
        session.submitDocumentTask(new Runnable() {
            /** Changes the winning link URL. / 선택한 링크 주소를 바꾼다. */
            public void run() {
                document().getDocument().getElementById("conditional").setAttribute("href", "/replacement.svg");
            }
        });
        awaitColor(0xff567800);
        session.submitDocumentTask(new Runnable() {
            /** Removes the winner so that the earlier candidate is reused. / 선택한 후보를 제거해 앞 후보가 다시 쓰이게 한다. */
            public void run() {
                Element link = document().getDocument().getElementById("conditional");
                link.getParentNode().removeChild(link);
            }
        });
        awaitColor(0xff123400);
        Check.equal(1, server.count("/large.svg"), "earlier decoded icon retained");
        Check.equal(0, server.count("/mini.svg"), "larger bitmap is preferred when no closer one applies");
    }

    /** Verifies that an old page or a frame cannot replace the current top-level icon.
     * 이전 페이지나 프레임이 현재 최상위 아이콘을 바꾸지 못하는지 확인한다.
     * @throws Exception if the asynchronous fixture fails / 비동기 시험 실패 시 */
    public void testNavigationAndFrameIsolation() throws Exception {
        final CountDownLatch requested = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        server.routeFixed("/old", TestHttpServer.Response.html("<link rel=icon href=/delayed.svg>"));
        server.route("/delayed.svg", new TestHttpServer.Handler() {
            /** Holds the old icon response until the next page is installed. / 다음 페이지 설치까지 이전 아이콘 응답을 보류한다.
             * @param request observed request / 관측한 요청
             * @return old image / 이전 이미지 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                requested.countDown();
                try {
                    release.await(25, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                return svg("#233445");
            }
        });
        server.routeFixed("/new", TestHttpServer.Response.html("<iframe src='/frame'></iframe>"));
        server.routeFixed("/frame", TestHttpServer.Response.html("<link rel=icon href=/frame.svg>"));
        server.routeFixed("/frame.svg", svg("#344556"));
        server.start();
        try {
            open("/old");
            Check.isTrue(requested.await(15, TimeUnit.SECONDS), "old page icon request reached server");
            open("/new");
        } finally {
            release.countDown();
        }
        TestSupport.settle(session);
        Check.isNull(view.getPageIcon(), "new top-level page has no icon");
        Check.equal(0, server.count("/frame.svg"), "frames do not request UI icons");
        Check.equal(0, server.count("/favicon.ico"), "no undeclared network request");
        session.clean();
        Check.isNull(view.getPageIcon(), "clean immediately invalidates any previous icon");
    }

    /** Loads and installs a response without waiting for images. / 이미지 완료를 기다리지 않고 응답을 읽어 설치한다.
     * @param path server page path / 서버 페이지 경로
     * @throws Exception if Swing fails / Swing 실패 시 */
    private void open(String path) throws Exception {
        String url = server.url(path);
        session.setPage(url);
        TestSupport.waitForPage(session, url);
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Installs the confirmed document on the EDT. / 확정 문서를 EDT에서 설치한다. */
            public void run() {
                view.pageConfirmed(session.getSnapshot());
            }
        });
    }

    /** Returns the current HTML holder on the document queue. / 문서 큐에서 현재 HTML 보관 객체를 반환한다.
     * @return current document holder / 현재 문서 보관 객체 */
    private HtmlPageDocument document() {
        return (HtmlPageDocument) session.getSnapshot().getDocument();
    }

    /** Waits for the selected source's actual first pixel. / 선택한 소스의 실제 첫 화소를 기다린다.
     * @param color expected ARGB / 기대 ARGB
     * @throws InterruptedException if the test is interrupted / 시험이 끊기면 */
    private void awaitColor(int color) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 15000;
        int last;
        // 네트워크와 문서 큐가 문서 아이콘을 게시할 때까지 확인한다.
        do {
            last = firstPixel(view.getPageIcon());
            if (last == color) {
                return;
            }
            Thread.sleep(10);
        } while (System.currentTimeMillis() < deadline);
        Check.equal(Integer.toHexString(color), Integer.toHexString(last), "selected icon pixel");
    }

    /** Paints the first pixel of the selected icon. / 선택한 아이콘의 첫 화소를 그린다.
     * @param icon current icon or null / 현재 아이콘 또는 null
     * @return its first ARGB pixel, or zero / 첫 ARGB 화소. 아이콘이 없으면 0 */
    private static int firstPixel(Icon icon) {
        if (icon == null) {
            return 0;
        }
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            icon.paintIcon(null, graphics, 0, 0);
            return image.getRGB(0, 0);
        } finally {
            graphics.dispose();
        }
    }

    /** Builds an opaque SVG fixture. / 불투명 SVG 시험 자료를 만든다.
     * @param color CSS fill color / CSS 채움 색
     * @return a decodable image response / 디코딩할 수 있는 이미지 응답 */
    private static TestHttpServer.Response svg(String color) {
        return TestHttpServer.Response.ok("image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg' width='16' height='16'>"
                + "<rect width='16' height='16' fill='" + color + "'/></svg>");
    }
}
