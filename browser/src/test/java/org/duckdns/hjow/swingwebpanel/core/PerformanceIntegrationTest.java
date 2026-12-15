package org.duckdns.hjow.swingwebpanel.core;

import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/**
 * Tests <code>window.performance</code> in a real {@link SwingWebPanel} against a real local HTTP server (Navigation Timing Level 2, fetched 2026-11-17; see
 * <code>docs/progress/webapi2.md</code>): the kind of navigation that made the page (<code>navigate</code>, <code>reload</code>, <code>back_forward</code>) in the
 * navigation entry and in <code>performance.navigation</code>, and the times of the loading stages on the real clock (in order, and 0 for the network times that
 * the page cannot know). Each page appends what it saw to <code>sessionStorage</code> when its <code>load</code> event has ended.
 * <p>
 * 실제 {@link SwingWebPanel} 에서 실제 로컬 HTTP 서버를 상대로 <code>window.performance</code> 를 시험한다(Navigation Timing Level 2, 2026-11-17 조회,
 * <code>docs/progress/webapi2.md</code> 참조): 탐색 항목과 <code>performance.navigation</code> 의 페이지를 만든 이동의 종류(<code>navigate</code>, <code>reload</code>,
 * <code>back_forward</code>), 실제 시계로 잰 로딩 단계의 시각(순서대로이고 페이지가 알 수 없는 네트워크 시각은 0). 각 페이지는 <code>load</code> 이벤트가 끝나면
 * 본 것을 <code>sessionStorage</code> 에 덧붙인다.
 */
public class PerformanceIntegrationTest {

    /**
     * Creates the test (the runner needs a public constructor).
     * <p>
     * 시험을 만든다(실행기는 public 생성자가 필요하다).
     */
    public PerformanceIntegrationTest() {
    }

    /** Tests delivery of a completed navigation and a user mark in an actual page. / 실제 페이지의 완료 탐색과 사용자 마크 통지를 검증한다. */
    public void testNavigationAndMarkObserver() throws Exception {
        CustomElementsIntegrationTest.verify("<script>var seen=[],watch=new PerformanceObserver(list=>{"
                + "list.getEntries().forEach(entry=>seen.push(entry.entryType));"
                + "if(seen.includes('navigation')&&seen.includes('mark')){"
                + "var entry=performance.getEntriesByType('navigation')[0];"
                + "document.title=[seen.sort().join(','),entry.loadEventEnd>=entry.loadEventStart].join('|');}});"
                + "watch.observe({entryTypes:['mark','navigation']});performance.mark('before-load');</script>",
                "mark,navigation|true");
    }

    /** Tests measured bytes, the type of the initiator, and Timing-Allow-Origin on real fetches. / 실제 가져오기에서 측정 바이트·시작자 종류 및 Timing-Allow-Origin을 검증한다. */
    public void testResourceEntriesAndTimingAllowOrigin() throws Exception {
        TestHttpServer local = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            local.routeFixed("/same", TestHttpServer.Response.html("same").header("Cache-Control", "no-store"));
            other.routeFixed("/hidden", TestHttpServer.Response.html("private")
                    .header("Cache-Control", "no-store"));
            other.routeFixed("/cors", TestHttpServer.Response.html("cors").header("Access-Control-Allow-Origin", "*")
                    .header("Cache-Control", "no-store"));
            other.routeFixed("/shared", TestHttpServer.Response.html("share").header("Access-Control-Allow-Origin", "*")
                    .header("Timing-Allow-Origin", "*").header("Cache-Control", "no-store"));
            other.start();
            String cross = WorkerTestSupport.origin(other);
            local.routeFixed("/page", TestHttpServer.Response.html("<title>waiting</title><script>var seen={};"
                    + "var watch=new PerformanceObserver(list=>{list.getEntriesByType('resource').forEach(e=>seen[e.name.split('/').pop()]=e);"
                    + "if(!seen.same||!seen.hidden||!seen.shared||!seen.cors)return;var a=seen.same,b=seen.hidden,c=seen.shared,d=seen.cors;"
                    + "document.title=[a instanceof PerformanceResourceTiming,a.initiatorType,a.responseStatus,"
                    + "a.requestStart>=a.fetchStart&&a.responseStart>=a.requestStart&&a.responseEnd>=a.responseStart,a.encodedBodySize,"
                    + "a.decodedBodySize,a.transferSize,b.requestStart,b.responseStart,b.transferSize,b.encodedBodySize,b.responseStatus,"
                    + "c.responseStart>=c.fetchStart,c.encodedBodySize,c.decodedBodySize,c.responseStatus,d.responseStart,d.responseStatus,"
                    + "performance.getEntriesByType('resource').length].join('|');});"
                    + "watch.observe({type:'resource'});Promise.all([fetch('/same'),fetch('" + cross + "/hidden',{mode:'no-cors'}),"
                    + "fetch('" + cross + "/shared'),fetch('" + cross + "/cors')]);</script>"));
            local.start();
            panel.setPage(local.url("/page"));
            checkTitle(panel, "true|fetch|200|true|4|4|304|0|0|0|0|0|true|5|5|200|0|200|4");
        } finally {
            panel.dispose();
            local.stop();
            other.stop();
        }
    }

    /** Tests buffer-full notification, clearing and observer delivery. / 리소스 버퍼 부족 이벤트, 버퍼 지우기와 관찰 전달을 검증한다. */
    public void testResourceBufferFull() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/one", TestHttpServer.Response.html("one"));
            server.routeFixed("/two", TestHttpServer.Response.html("two"));
            server.routeFixed("/page", TestHttpServer.Response.html("<title>waiting</title><script>"
                    + "performance.setResourceTimingBufferSize(1);var count=0,full=false;"
                    + "performance.onresourcetimingbufferfull=e=>{full=e.isTrusted&&e.target===performance;performance.clearResourceTimings()};"
                    + "new PerformanceObserver(list=>{count+=list.getEntries().length;if(count===2){"
                    + "setTimeout(()=>{document.title=[full,count,performance.getEntriesByType('resource').map(x=>x.name.split('/').pop()).join(',')].join('|');},0);}"
                    + "}).observe({type:'resource'});fetch('/one').then(()=>fetch('/two'));</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            checkTitle(panel, "true|2|two");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Waits for a result from an asynchronous performance observer. / 비동기 성능 관찰자가 보고한 결과를 기다린다. */
    private static void checkTitle(SwingWebPanel panel, String expected) throws Exception {
        long deadline = System.currentTimeMillis() + 8000;
        // 최초 페이지 확정과 관찰자 태스크 처리가 끝날 때까지 기다린다.
        while (!expected.equals(panel.getTitle()) && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        Check.equal(expected, panel.getTitle(), "performance observer report");
    }

    /**
     * Reads what the pages reported.
     * <p>
     * 페이지가 보고한 것을 읽는다.
     *
     * @param panel the panel / 패널
     * @return the reports joined with slashes / 사선으로 이은 보고
     */
    private static String reports(SwingWebPanel panel) {
        // 복사한 저장소 항목에서 보고 키를 찾는다.
        for (StorageEntry entry : panel.getSessionStorage()) {
            if ("T".equals(entry.getKey())) {
                return entry.getValue();
            }
        }
        return "";
    }

    /**
     * Waits until the reports have a number of entries.
     * <p>
     * 보고가 주어진 개수가 될 때까지 기다린다.
     *
     * @param panel the panel / 패널
     * @param count the number of reports / 보고의 수
     * @return the reports / 보고
     * @throws Exception on interruption / 중단되면
     */
    private static String await(SwingWebPanel panel, int count) throws Exception {
        long deadline = System.currentTimeMillis() + 10000;
        String text;
        // 마감까지 보고가 쌓이기를 기다린다.
        do {
            text = reports(panel);
            if (text.length() > 0 && text.split("/").length >= count) {
                return text;
            }
            Thread.sleep(30);
        } while (System.currentTimeMillis() < deadline);
        Check.fail("the reports did not reach " + count + ": " + text);
        return text;
    }

    /**
     * The navigation entry and <code>performance.navigation</code> follow the kind of navigation that made the page, and the stages have real times in order.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testNavigationTypesAndRealStages() throws Exception {
        TestHttpServer server = new TestHttpServer();
        String page = "<!doctype html><title>t</title><p>x</p><script>window.addEventListener('load', function () { setTimeout(function () { "
                + "var n = performance.getEntriesByType('navigation')[0], t = performance.timing; "
                + "var ordered = t.navigationStart > 0 && t.domLoading >= t.navigationStart && t.domInteractive >= t.domLoading && "
                + "t.domContentLoadedEventStart >= t.domInteractive && t.domContentLoadedEventEnd >= t.domContentLoadedEventStart && "
                + "t.domComplete >= t.domContentLoadedEventEnd && t.loadEventStart >= t.domComplete && t.loadEventEnd >= t.loadEventStart; "
                + "var nets = [t.fetchStart, t.requestStart, t.responseEnd, n.fetchStart, n.responseEnd, n.redirectCount].join(','); "
                + "var mark = Math.abs(performance.now() - (Date.now() - performance.timeOrigin)) < 50; "
                + "sessionStorage.setItem('T', (sessionStorage.getItem('T') || '') + n.type + ':' + performance.navigation.type + ':' + ordered + ':' + nets + ':' + mark + '/'); }, 0); });"
                + "</" + "script>";
        server.routeFixed("/p", TestHttpServer.Response.html(page).header("Cache-Control", "no-store"));
        server.routeFixed("/q", TestHttpServer.Response.html(page).header("Cache-Control", "no-store"));
        server.start();
        final SwingWebPanel[] holder = new SwingWebPanel[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /**
             * Creates the panel.
             * <p>
             * 패널을 만든다.
             */
            public void run() {
                holder[0] = new SwingWebPanel();
                holder[0].setSize(300, 180);
            }
        });
        SwingWebPanel panel = holder[0];
        try {
            panel.setPage(server.url("/p"));
            await(panel, 1);
            panel.setPage(server.url("/q"));
            await(panel, 2);
            panel.back();
            await(panel, 3);
            panel.refresh();
            String all = await(panel, 4);
            String[] parts = all.split("/");
            String tail = ":true:0,0,0,0,0,0:true";
            Check.equal("navigate:0" + tail, parts[0], "the first navigation");
            Check.equal("navigate:0" + tail, parts[1], "the second navigation");
            Check.equal("back_forward:2" + tail, parts[2], "going back");
            Check.equal("reload:1" + tail, parts[3], "refreshing");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
