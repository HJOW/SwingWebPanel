package org.duckdns.hjow.swingwebpanel.core;

import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.devtools.NetworkLog;
import org.duckdns.hjow.swingwebpanel.devtools.NetworkLog.Record;
import org.duckdns.hjow.swingwebpanel.net.CookieStore;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies how document and frame identity reaches the request log. / 문서와 프레임 식별자가 요청 기록에 전달되는지 검증한다. */
public final class NetworkDocumentIntegrationTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public NetworkDocumentIntegrationTest() {
    }

    /** Differentiates identical script URLs in two same-origin frame contexts. / 같은 오리진의 두 프레임에서 동일한 스크립트 URL을 구분한다.
     * @throws Exception if the fixture fails / 시험이 실패하면 */
    public void testSharedFrameAddressHasSeparateRequestContext() throws Exception {
        TestHttpServer server = new TestHttpServer();
        ResourceFetcher fetcher = new ResourceFetcher(null, FetchLimits.DEFAULT, null);
        CookieStore cookies = new CookieStore();
        ParsingPageLoader loader = new ParsingPageLoader(new NetworkPageLoader(fetcher, cookies));
        final BrowserSession session = new BrowserSession(loader, null, cookies);
        final PageView view = new PageView(session, new ViewMetrics(), new PageView.Host() {
            /** Accepts updates while the assertions read the log. / 기록을 검증하는 동안 뷰 갱신을 받는다. */
            public void viewChanged() {
            }
        }, fetcher, cookies);
        NetworkLog log = new NetworkLog();
        try {
            server.routeFixed("/top", TestHttpServer.Response.html("<iframe src='/child'></iframe><iframe src='/child'></iframe>"));
            server.routeFixed("/child", TestHttpServer.Response.html("<script src='/shared.js'></script>"));
            server.routeFixed("/shared.js", TestHttpServer.Response.ok("text/javascript", "window.used = true"));
            server.start();
            fetcher.setRequestObserver(log);
            loader.bindScripts(session, fetcher, cookies, view);
            view.setViewport(640, 460);
            String root = server.url("/top");
            session.setPage(root);
            TestSupport.waitForPage(session, root);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Installs the root document so both child frames activate. / 두 하위 프레임을 활성화하도록 최상위 문서를 설치한다. */
                public void run() {
                    view.pageConfirmed(session.getSnapshot());
                }
            });
            List<Record> scripts;
            long end = System.currentTimeMillis() + 10000;
            // 두 프레임이 동일한 하위 스크립트를 가져올 때까지 기다린다.
            do {
                scripts = atAddress(log.snapshot(), server.url("/shared.js"));
                if (scripts.size() < 2) {
                    Thread.sleep(10);
                }
            } while (scripts.size() < 2 && System.currentTimeMillis() < end);
            Check.equal(2, scripts.size(), "both frames requested the same script");
            Record first = scripts.get(0);
            Record second = scripts.get(1);
            Check.notNull(first.document, "the frame subresource has document metadata");
            Check.notNull(second.document, "both frame subresources have document metadata");
            Check.equal(first.document.navigation, second.document.navigation, "shared top-level navigation");
            Check.isTrue(first.document.frame > 0 && second.document.frame > 0 && first.document.frame != second.document.frame,
                    "separate frame numbers for two documents at the same address");
            Check.equal(server.url("/child"), first.document.url, "first frame document address");
            Check.equal(first.document.url, second.document.url, "same frame document address is preserved");
            Check.equal(RequestPurpose.SCRIPT, first.purpose, "script request purpose");
            Record main = atAddress(log.snapshot(), root).get(0);
            Check.equal(0, main.document.frame, "main document uses frame zero");
            Check.equal(first.document.navigation, main.document.navigation, "the requests can be grouped under the main document");
            List<Record> frames = atAddress(log.snapshot(), server.url("/child"));
            Check.equal(2, frames.size(), "both frame document requests were recorded");
            // 스크립트와 같은 프레임 탐색의 주 요청을 찾아 연결된 식별자를 검증한다.
            for (Record frame : frames) {
                Record script = frame.document.frame == first.document.frame ? first : second;
                Check.equal(RequestPurpose.FRAME, frame.purpose, "frame document request purpose");
                Check.equal(script.document.frame, frame.document.frame, "main frame and subresource share an identity");
                Check.equal(script.document.frameNavigation, frame.document.frameNavigation, "shared frame navigation generation");
            }
        } finally {
            fetcher.setRequestObserver(null);
            log.close();
            view.dispose();
            session.dispose();
            server.stop();
        }
    }

    /** Selects completed records for an address. / 해당 주소의 완료 기록을 선택한다.
     * @param records snapshot entries / 스냅샷 항목
     * @param address requested URL / 요청한 URL
     * @return matching completed records / 일치하는 완료 기록 */
    private static List<Record> atAddress(List<Record> records, String address) {
        List<Record> matches = new ArrayList<Record>();
        // 진행 중인 요청은 실제 완료가 통지되기 전까지 제외한다.
        for (Record entry : records) {
            if (address.equals(entry.url) && entry.result != null) {
                matches.add(entry);
            }
        }
        return matches;
    }
}
