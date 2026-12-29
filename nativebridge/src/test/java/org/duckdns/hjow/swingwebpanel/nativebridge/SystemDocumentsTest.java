package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.awt.Graphics2D;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import org.duckdns.hjow.swingwebpanel.download.DownloadHandle;
import org.duckdns.hjow.swingwebpanel.download.DownloadRequest;
import org.duckdns.hjow.swingwebpanel.download.DownloadControl;
import org.duckdns.hjow.swingwebpanel.download.DownloadState;
import org.duckdns.hjow.swingwebpanel.render.MediaControls;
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
        /** Private test directory. / 시험 전용 디렉터리다. */
        File directory;
        /** Saved original file. / 저장한 원본 파일이다. */
        volatile File saved;
        /** Latest download outcome. / 최근 다운로드 상태다. */
        volatile DownloadState state;

        /** Supplies a private destination. / 전용 대상 경로를 제공한다. */
        protected File getDownloadDirectory() { return directory; }

        /** Observes the ordinary download manager without displaying a dialog.
         * 대화상자를 표시하지 않고 일반 다운로드 관리자를 관찰한다.
         * @param request resource / 리소스
         * @param control transfer control / 전송 제어
         * @return observer / 관찰자 */
        protected DownloadHandle createDownloadPopup(DownloadRequest request, DownloadControl control) {
            if (directory == null) throw new AssertionError("Unexpected download");
            return new DownloadHandle() {
                /** Records the destination. / 저장 경로를 기록한다. */
                public void setTarget(File file) { saved = file; }
                /** Ignores partial progress. / 중간 진행률은 무시한다. */
                public void setProgress(long done, long total) { }
                /** Records the transfer state. / 전송 상태를 기록한다. */
                public void setState(DownloadState result, String text) { state = result; }
                /** Keeps the selected file. / 선택한 파일을 유지한다. */
                public File chooseTarget(File file) { return file; }
                /** Prevents replacement. / 덮어쓰기를 막는다. */
                public boolean confirmOverwrite(File existing) { return false; }
                /** Owns no window. / 소유한 창이 없다. */
                public void dispose() { }
            };
        }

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

    /** Exercises video snapshots, including a same-origin URL redirecting to a foreign server.
     * 같은 출처에서 외부 서버로 보내는 리디렉션을 포함해 비디오 스냅샷을 시험한다.
     * @throws Exception on load errors / 로딩 오류 시 */
    public void testBridgeDocumentsCanvas() throws Exception {
        File file = new File("build/fixtures", "colors-vp8.webm");
        SystemVideoProvider provider = SystemVideoProvider.create();
        if (!file.isFile() || provider == null || provider.canPlayType("video/webm; codecs=vp8").length() == 0) {
            Check.skip("Requires VP8 and test WebM");
        }
        byte[] data = NativeLibraryImage.read(new FileInputStream(file));
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer server = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        try {
            other.routeFixed("/other", new TestHttpServer.Response(200).bytes("video/webm", data));
            other.start();
            server.routeFixed("/same", new TestHttpServer.Response(200).bytes("video/webm", data));
            server.routeFixed("/redirect", new TestHttpServer.Response(302).header("Location", other.url("/other")));
            String[] urls = { "/same", other.url("/other"), "/redirect" };
            // 서로 다른 두 서버의 응답을 각 문서에서 새 캔버스에 그린다.
            for (int i = 0; i < urls.length; i++) {
                server.routeFixed("/test" + i, TestHttpServer.Response.html("<video id=v></video><canvas id=c></canvas><script>"
                        + "var v=document.getElementById('v'),c=document.getElementById('c'),ctx=c.getContext('2d');"
                        + "ctx.drawImage(v,0,0);var empty=ctx.getImageData(0,0,1,1).data[3];"
                        + "function sample(image){try{ctx.drawImage(image,0,0);"
                        + "return ctx.getImageData(50,30,1,1).data[0]>210?'red':'wrong'}catch(e){return e.name}}"
                        + "v.onloadeddata=function(){var first=sample(v);c.width=300;"
                        + "createImageBitmap(v).then(function(b){document.title=[empty,first,sample(b)].join(',');b.close()},"
                        + "function(e){document.title='bitmap-'+e.name})};"
                        + "v.onerror=function(){document.title='error'};v.src='" + urls[i] + "';</script>"));
            }
            server.start();
            panel.setVideoModuleEnabled(true);
            // URL 검사만으로 끝내지 않고 스크립트가 얻은 화소나 예외를 비교한다.
            for (int i = 0; i < urls.length; i++) {
                String url = server.url("/test" + i);
                panel.setPage(url);
                long end = System.currentTimeMillis() + 10000;
                // 이전 문서의 제목을 결과로 읽지 않는다.
                while ((!url.equals(panel.getPage()) || panel.getTitle().length() == 0)
                        && System.currentTimeMillis() < end) Thread.sleep(20);
                Check.equal(i == 0 ? "0,red,red" : "0,SecurityError,SecurityError", panel.getTitle(), urls[i]);
            }
        } finally {
            panel.dispose();
            server.stop();
            other.stop();
        }
    }

    /** Clicks the video download control and compares the saved bytes with the response.
     * 비디오 다운로드 컨트롤을 눌러 저장한 바이트를 응답과 대조한다.
     * @throws Exception on transfer errors / 전송 오류 시 */
    public void testBridgeDocumentsSave() throws Exception {
        // 공개 다운로드 관리자는 헤드리스에서 저장을 시작하지 않는다.
        if (java.awt.GraphicsEnvironment.isHeadless()) Check.skip("Graphical session required for downloads");
        File file = new File("build/fixtures", "colors-vp8.webm");
        SystemVideoProvider provider = SystemVideoProvider.create();
        if (!file.isFile() || provider == null || provider.canPlayType("video/webm; codecs=vp8").length() == 0) {
            Check.skip("Requires VP8 and test WebM");
        }
        byte[] bytes = NativeLibraryImage.read(new FileInputStream(file));
        TestHttpServer server = new TestHttpServer();
        final Host panel = new Host();
        panel.directory = new File(System.getProperty("java.io.tmpdir"), "swp-save-" + java.util.UUID.randomUUID());
        Check.isTrue(panel.directory.mkdir(), "temporary directory");
        try {
            server.routeFixed("/save.webm", new TestHttpServer.Response(200).bytes("video/webm", bytes)
                    .header("Cache-Control", "no-store"));
            server.routeFixed("/bad.webm", new TestHttpServer.Response(200).bytes("video/webm", new byte[] { 1, 2, 3 }));
            server.start();
            panel.setVideoModuleEnabled(true);
            panel.setPage(server.url("/save.webm"));
            picture(panel, server, "/save.webm");
            SwingUtilities.invokeAndWait(new Runnable() {
                public void run() {
                    double[] button = MediaControls.layout(300, MediaControls.VIDEO_BAR_HEIGHT, true).download;
                    int x = (int)(button[0] + button[2] / 2);
                    int y = (int)(150 - MediaControls.VIDEO_BAR_HEIGHT / 2);
                    long now = System.currentTimeMillis();
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, now,
                            InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1));
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, now, 0, x, y, 1, false, MouseEvent.BUTTON1));
                }
            });
            long end = System.currentTimeMillis() + 5000;
            // 다운로드가 끝나야 파일의 모든 바이트를 대조할 수 있다.
            while (panel.state != DownloadState.COMPLETED && System.currentTimeMillis() < end) Thread.sleep(20);
            Check.equal(DownloadState.COMPLETED, panel.state, "download state");
            Check.isTrue(java.util.Arrays.equals(bytes, NativeLibraryImage.read(new FileInputStream(panel.saved))), "saved original");
            Check.equal(server.url("/save.webm"), panel.getPage(), "no navigation");
            // P58에서 명시한 주소 저장은 사용자 요청으로 실행된다. 재생 시 1회와 다운로드 1회를 구분한다.
            Check.equal(2, server.count("/save.webm"), "playback and explicit no-store download");
            panel.setPage(server.url("/bad.webm"));
            end = System.currentTimeMillis() + 5000;
            // 손상된 입력은 기존 미지원 표시로 돌아간다.
            while (System.currentTimeMillis() < end) {
                if (server.url("/bad.webm").equals(panel.getPage()) && (pixel(panel) & 0xffffff) == 0xf4f4f4) return;
                Thread.sleep(20);
            }
            Check.fail("missing unsupported video placeholder");
        } finally {
            panel.dispose();
            server.stop();
            if (panel.saved != null && panel.directory.equals(panel.saved.getParentFile())) panel.saved.delete();
            panel.directory.delete();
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
