package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.NativeBridges;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.CanvasGraphics;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.CanvasSurface;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises a visible scroll pane on explicit request.
 * 명시적으로 요청한 경우 실제 스크롤 창을 시험한다. */
public final class GraphicsWindowTest {
    /** Temporary test frame. / 임시 시험 창이다. */
    private JFrame frame;
    /** Visible browser. / 화면에 표시하는 브라우저다. */
    private SwingWebPanel panel;
    /** Viewport being tested. / 시험할 표시 영역이다. */
    private JViewport viewport;

    /** Creates the suite. / 시험 모음을 만든다. */
    public GraphicsWindowTest() { }

    /** Measures complete readback and EDT delivery of 320 by 240 frames.
     * 320×240 화면의 전체 판독과 EDT 전달 시간을 잰다.
     * @throws Exception on interruption / 중단 시 */
    private void measure() throws Exception {
        final CanvasSurface surface = new CanvasSurface(320, 240, null);
        try {
            CanvasGraphics graphics = surface.attachGraphics(NativeBridges.openGraphics(true, 2, 320, 240), true, false);
            Check.isTrue(graphics != null, "measurement device");
            final long[] copy = new long[1];
            long gpu = 0;
            long dispatch = 0;
            Runnable publish = new Runnable() {
                /** Copies the next frame. / 다음 화면을 복사한다. */
                public void run() {
                    long start = System.nanoTime();
                    surface.snapshot();
                    copy[0] += System.nanoTime() - start;
                }
            };
            // 처음 10회는 준비 구간으로 빼고 100회 평균을 기록한다.
            for (int i = -10; i < 100; i++) {
                if (i == 0) copy[0] = 0;
                long start = System.nanoTime();
                graphics.clear(i & 1, 0, 1, 1);
                long ready = System.nanoTime();
                SwingUtilities.invokeAndWait(publish);
                if (i >= 0) {
                    gpu += ready - start;
                    dispatch += System.nanoTime() - ready;
                }
            }
            Check.isFalse(graphics.isLost(), "device after measurement");
            System.out.println("GPU 320x240 us per frame: clear+read=" + gpu / 100000.0
                    + " EDT including snapshot=" + dispatch / 100000.0 + " snapshot=" + copy[0] / 100000.0);
        } finally {
            surface.dispose();
        }
    }

    /** Paints the actual viewport after a scroll. / 스크롤한 표시 영역을 그린다.
     * @param scale zoom factor / 배율
     * @return viewport image / 표시 영역 그림
     * @throws Exception on paint errors / 그리기 오류 시 */
    private BufferedImage snapshot(final int scale) throws Exception {
        final BufferedImage image = new BufferedImage(300, 180, BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Captures only the application viewport. / 응용 프로그램 표시 영역만 읽는다. */
            public void run() {
                Check.isTrue(viewport.isShowing(), "showing");
                viewport.setViewPosition(new Point(0, 80 * scale));
                Graphics2D g = image.createGraphics();
                try {
                    viewport.paint(g);
                } finally {
                    g.dispose();
                }
            }
        });
        return image;
    }

    /** Runs animation, clipping, overlap, zoom and scroll checks in a real window.
     * 실제 창에서 애니메이션, 잘림, 겹침, 확대와 스크롤을 확인한다.
     * @throws Exception on display failure / 표시 실패 시 */
    public void testBridgeVisibleGraphics() throws Exception {
        if (!Boolean.getBoolean("swp.test.gpuWindow")) Check.skip("Set swp.test.gpuWindow to show a window");
        try {
            measure();
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Opens a non-focusing window. / 포커스를 요청하지 않고 창을 연다. */
                public void run() {
                    panel = new SwingWebPanel();
                    frame = new JFrame("SwingWebPanel GPU");
                    frame.setFocusableWindowState(false);
                    JScrollPane pane = new JScrollPane(panel);
                    viewport = pane.getViewport();
                    frame.add(pane);
                    frame.setSize(380, 300);
                    frame.setVisible(true);
                }
            });
            panel.setContent("<!doctype html><style>body{margin:0;background:#fff}canvas{display:block}</style>"
                    + "<div style='height:100px'></div><div style='overflow:hidden;width:100px;height:60px'>"
                    + "<canvas id=c width=120 height=80></canvas></div><div style='height:800px'></div>"
                    + "<div style='position:absolute;left:20px;top:110px;width:20px;height:20px;background:#0f0'></div>"
                    + "<script>var c=document.getElementById('c'),g=c.getContext('webgl',{preserveDrawingBuffer:true}),i=0;"
                    + "function tick(){i++;g.clearColor(i%2,0,1-i%2,1);g.clear(g.COLOR_BUFFER_BIT);"
                    + "if(i<21)requestAnimationFrame(tick);else document.title='done'+i}tick()</script>", "text/html");
            long end = System.currentTimeMillis() + 10000;
            boolean red = false, blue = false;
            // 애니메이션 도중 실제 뷰포트에 두 색이 모두 보이는지 확인한다.
            while (System.currentTimeMillis() < end && !"done21".equals(panel.getTitle())) {
                int color = snapshot(1).getRGB(60, 50);
                red |= color == 0xffff0000;
                blue |= color == 0xff0000ff;
                Thread.sleep(9);
            }
            Check.equal("done21", panel.getTitle(), "animation completed");
            Check.isTrue(red && blue, "both animation colors");
            // 스크롤한 뒤 배율별로 전경과 배경 및 잘린 영역을 비교한다.
            for (int scale = 1; scale <= 2; scale++) {
                panel.setZoom(scale);
                long until = System.currentTimeMillis() + 3000;
                BufferedImage image;
                // 확대에 따른 비동기 재배치가 완료될 때까지 기다린다.
                do {
                    Thread.sleep(30);
                    image = snapshot(scale);
                } while (image.getRGB(30 * scale, 40 * scale) != 0xff00ff00 && System.currentTimeMillis() < until);
                Check.equal(0xff00ff00, image.getRGB(30 * scale, 40 * scale), "foreground");
                Check.equal(0xffff0000, image.getRGB(60 * scale, 50 * scale), "canvas");
                Check.equal(0xffffffff, image.getRGB(110 * scale, 50 * scale), "right clipped");
                Check.equal(0xffffffff, image.getRGB(60 * scale, 85 * scale), "bottom clipped");
            }
        } finally {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Releases both window and document. / 창과 문서를 모두 해제한다. */
                public void run() {
                    if (panel != null) panel.disposeKeepingStorage();
                    if (frame != null) frame.dispose();
                }
            });
        }
    }
}
