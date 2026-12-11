package org.duckdns.hjow.swingwebpanel;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.Icon;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies the public page icon getter and notification. / 공개 페이지 아이콘 조회와 통지를 검증한다. */
public class PageIconPropertyTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public PageIconPropertyTest() {
    }

    /** Tests notification affinity and bounded rendering, followed by navigation, clean and disposal.
     * 통지 스레드와 크기를 제한한 그리기, 이동·정리·폐기를 시험한다.
     * @throws Exception if the real queues or HTTP fixture fail / 실제 큐나 HTTP 시험 실패 시 */
    public void testPageIconPropertyAndLifecycle() throws Exception {
        final SwingWebPanel panel = WorkerTestSupport.newPanel();
        final TestHttpServer server = new TestHttpServer();
        final CountDownLatch load = new CountDownLatch(1);
        final CountDownLatch clear = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final boolean[] allOnEdt = { true };
        final Icon[] changes = new Icon[2];
        panel.addPropertyChangeListener(SwingWebPanel.PROPERTY_PAGE_ICON, new PropertyChangeListener() {
            /** Records the published value and the old value of its removal. / 게시한 값과 제거될 때의 이전 값을 기록한다.
             * @param event icon property change / 아이콘 속성 변경 */
            public void propertyChange(PropertyChangeEvent event) {
                allOnEdt[0] &= SwingUtilities.isEventDispatchThread();
                if (event.getNewValue() != null) {
                    changes[0] = (Icon) event.getNewValue();
                    load.countDown();
                } else {
                    changes[1] = (Icon) event.getOldValue();
                    clear.countDown();
                }
            }
        });
        server.routeFixed("/icon.html", TestHttpServer.Response.html("<title>icon</title><link rel=icon href='/badge.svg' sizes=any>"));
        server.routeFixed("/badge.svg", TestHttpServer.Response.ok("image/svg+xml",
                "<svg xmlns='http://www.w3.org/2000/svg' width='64' height='32'>"
                + "<rect width='32' height='32' fill='#67aa34'/></svg>"));
        server.route("/next", new TestHttpServer.Handler() {
            /** Delays main-page confirmation until the old icon was observed. / 이전 아이콘 관측까지 다음 주 문서 확정을 늦춘다.
             * @param request observed request / 관측한 요청
             * @return second page, without icons / 아이콘 없는 두 번째 페이지 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                try {
                    release.await(25, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                return TestHttpServer.Response.html("<title>next</title>");
            }
        });
        try {
            server.start();
            Check.isNull(panel.getPageIcon(), "blank panel");
            panel.setPage(server.url("/icon.html"));
            Check.isTrue(load.await(15, TimeUnit.SECONDS), "EDT icon arrival");
            Icon icon = panel.getPageIcon();
            Check.same(changes[0], icon, "property and getter agree");
            Check.equal(16, icon.getIconWidth(), "bounded width");
            Check.equal(8, icon.getIconHeight(), "aspect ratio preserved");
            BufferedImage image = new BufferedImage(18, 10, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            try {
                icon.paintIcon(panel, graphics, 1, 1);
            } finally {
                graphics.dispose();
            }
            Check.equal(0xff67aa34, image.getRGB(3, 4), "icon paints at its specified position");
            Check.equal(0, image.getRGB(13, 4), "transparent part remains transparent");
            panel.setPage(server.url("/next"));
            Check.same(icon, panel.getPageIcon(), "old icon stays until next document commits");
            release.countDown();
            Check.isTrue(clear.await(15, TimeUnit.SECONDS), "EDT icon removal");
            Check.same(icon, changes[1], "clear event uses previous icon");
            Check.isNull(panel.getPageIcon(), "second page has no icon");
            Check.isTrue(allOnEdt[0], "icon changes arrive on EDT");
            panel.back();
            long deadline = System.currentTimeMillis() + 15000;
            // 이력 이동의 문서와 새 아이콘이 게시될 때까지 기다린다.
            while (panel.getPageIcon() == null && System.currentTimeMillis() < deadline) {
                Thread.sleep(10);
            }
            Check.notNull(panel.getPageIcon(), "back restored icon");
            panel.clean();
            Check.isNull(panel.getPageIcon(), "clean resets getter immediately");
            panel.dispose();
            Check.isNull(panel.getPageIcon(), "disposed getter stays empty");
            Check.equal(0, panel.getPropertyChangeListeners(SwingWebPanel.PROPERTY_PAGE_ICON).length, "dispose drops icon listeners");
        } finally {
            release.countDown();
            panel.dispose();
            server.stop();
        }
    }
}
