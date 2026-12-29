package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.WindowRequest;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Validates media documents on the real Swing painting path.
 * 실제 Swing 그리기 경로에서 미디어 문서를 검증한다. */
public final class SystemDocumentsTest {
    /** Creates the suite. / 시험 모음을 생성한다. */
    public SystemDocumentsTest() { }

    /** Holds an actual popup panel without creating a separate top-level window.
     * 별도 최상위 창을 띄우지 않고 실제 팝업 패널을 보관한다. */
    private static final class Host extends SwingWebPanel {
        /** Created on the event thread. / 이벤트 스레드에서 생성한다. */
        volatile SwingWebPanel popup;

        /** Permits the test page to open a child. / 시험 페이지의 자식 창 생성을 허용한다. */
        protected boolean canOpenPopupWindows() { return true; }

        /** Retains the panel supplied by the browser. / 브라우저가 제공한 패널을 보관한다.
         * @param request child window / 자식 창 */
        protected void openPopupWindow(WindowRequest request) { popup = request.getPanel(); }
    }

    /** Paints the panel and returns a pixel inside the video.
     * 패널을 그리고 영상 내부 화소를 반환한다.
     * @param panel document panel / 문서 패널
     * @return center pixel / 중앙 화소
     * @throws Exception on paint errors / 그리기 오류 시 */
    private static int pixel(final SwingWebPanel panel) throws Exception {
        final BufferedImage bitmap = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                panel.setSize(320, 240);
                Graphics2D g = bitmap.createGraphics();
                try {
                    panel.paint(g);
                } finally {
                    g.dispose();
                }
            }
        });
        return bitmap.getRGB(72, 36);
    }

    /** Waits for a red video frame in the actual document.
     * 실제 문서에 빨간 영상 프레임이 나타나기를 기다린다.
     * @param panel target panel / 대상 패널
     * @param server local test server / 지역 시험 서버
     * @param path media address / 미디어 경로
     * @throws Exception on load errors / 로딩 오류 시 */
    private static void picture(SwingWebPanel panel, TestHttpServer server, String path) throws Exception {
        long end = System.currentTimeMillis() + 10000;
        int value;
        // 네트워크 요청부터 영상 합성까지 기다린다.
        do {
            value = pixel(panel);
            String expected = server.url(path.startsWith("/nested") ? "/page" : path);
            if (expected.equals(panel.getPage()) && ((value >> 16) & 255) > 210 && ((value >> 8) & 255) < 48
                    && (value & 255) < 48 && server.count(path) == 1) return;
            Thread.sleep(25);
        } while (System.currentTimeMillis() < end);
        Check.fail(path + " requests=" + server.count(path) + " pixel=" + Integer.toHexString(value)
                + " status=" + panel.getStatusText() + " title=" + panel.getTitle());
    }

    /** Checks top-level, frame and popup navigation for a single resource.
     * 한 리소스를 최상위 문서, 프레임, 팝업에서 확인한다.
     * @param name fixture name / 표본 이름
     * @param mime response type / 응답 형식
     * @throws Exception on server errors / 서버 오류 시 */
    private static void documents(String name, String mime) throws Exception {
        File file = new File("build/fixtures", name);
        SystemVideoProvider provider = SystemVideoProvider.create();
        if (!file.isFile() || provider == null || provider.canPlayType(mime).length() == 0) {
            Check.skip("Requires system support and " + name);
        }
        byte[] bytes = NativeLibraryImage.read(new FileInputStream(file));
        Host panel = new Host();
        TestHttpServer server = new TestHttpServer();
        String suffix = name.substring(name.indexOf('.'));
        String direct = "/direct" + suffix, nested = "/nested" + suffix, popup = "/popup" + suffix;
        try {
            // 각 응답은 캐시를 금지하고 실제 요청 수로 중복 취득을 검출한다.
            for (String path : new String[] { direct, nested, popup }) {
                server.routeFixed(path, new TestHttpServer.Response(200).bytes(mime, bytes).header("Cache-Control", "no-store"));
            }
            server.routeFixed("/page", TestHttpServer.Response.html("<body style='margin:0'>"
                    + "<iframe src='" + nested + "' style='width:300px;height:190px'></iframe>"
                    + "<script>window.open('" + popup + "')</script></body>"));
            server.start();
            panel.setPopupBlockingEnabled(false);
            panel.setVideoModuleEnabled(true);
            panel.setPage(server.url(direct));
            picture(panel, server, direct);
            panel.setPage(server.url("/page"));
            picture(panel, server, nested);
            long end = System.currentTimeMillis() + 6000;
            // 자식 패널 생성 요청의 이벤트 전달을 기다린다.
            while (panel.popup == null && System.currentTimeMillis() < end) Thread.sleep(20);
            Check.notNull(panel.popup, "popup created");
            Check.isTrue(panel.popup.isVideoModuleEnabled() && panel.popup.isNativeBridgeEnabled(), "inherited options");
            picture(panel.popup, server, popup);
            panel.clean();
            picture(panel.popup, server, popup);
            Check.equal(1, server.count(direct), "direct transfer");
            Check.equal(1, server.count(nested), "frame transfer");
            Check.equal(1, server.count(popup), "popup transfer");
        } finally {
            if (panel.popup != null) panel.popup.disposeKeepingStorage();
            panel.dispose();
            server.stop();
        }
    }

    /** Opens a local AVC sample. / 로컬 AVC 표본을 연다.
     * @throws Exception on media errors / 미디어 오류 시 */
    public void testBridgeDocumentsAvc() throws Exception {
        documents("colors.mp4", "video/mp4; codecs=avc1.42E01E");
    }

    /** Opens a local WebM sample. / 로컬 WebM 표본을 연다.
     * @throws Exception on media errors / 미디어 오류 시 */
    public void testBridgeDocumentsWebm() throws Exception {
        documents("colors-vp8.webm", "video/webm; codecs=vp8");
    }
}
