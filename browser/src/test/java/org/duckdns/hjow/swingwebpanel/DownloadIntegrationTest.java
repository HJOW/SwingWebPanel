package org.duckdns.hjow.swingwebpanel;

import java.io.File;
import java.io.IOException;
import java.awt.Graphics2D;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.download.DownloadControl;
import org.duckdns.hjow.swingwebpanel.download.DownloadHandle;
import org.duckdns.hjow.swingwebpanel.download.DownloadRequest;
import org.duckdns.hjow.swingwebpanel.download.DownloadState;
import org.duckdns.hjow.swingwebpanel.media.audio.testkit.AudioKit;
import org.duckdns.hjow.swingwebpanel.render.MediaControls;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/**
 * The download popup of the component (plan items P01-18 and P11-09 at the component level): a response that is an attachment or cannot be
 * shown opens a popup through the overridable <code>createDownloadPopup</code>, the file is saved in the directory that the host chose,
 * the page, the history, the source and the progress do not change, and <code>clean</code> cancels a transfer that is still running.
 * <p>
 * 컴포넌트의 다운로드 팝업(컴포넌트 수준의 계획 P01-18, P11-09): 응답이 첨부 파일이거나 보여 줄 수 없으면 재정의 가능한
 * <code>createDownloadPopup</code> 으로 팝업이 열리고, 파일은 호스트가 고른 디렉터리에 저장되며, 페이지, 이력, 원문, 진행률은 바뀌지 않고,
 * <code>clean</code> 은 아직 진행 중인 전송을 취소한다.
 */
public class DownloadIntegrationTest {

    /**
     * A popup that records what the manager tells it.
     * <p>
     * 관리자가 알려 주는 것을 기록하는 팝업.
     */
    private static final class RecordingPopup implements DownloadHandle {
        /**
         * The request that the popup belongs to.
         * <p>
         * 팝업이 속한 요청.
         */
        final DownloadRequest request;

        /**
         * The control for cancelling.
         * <p>
         * 취소를 위한 제어 객체.
         */
        final DownloadControl control;

        /**
         * The last state.
         * <p>
         * 마지막 상태.
         */
        volatile DownloadState state;

        /**
         * The last target shown.
         * <p>
         * 마지막으로 보여 준 대상.
         */
        volatile File target;

        /**
         * True after the popup was closed by the manager.
         * <p>
         * 관리자가 팝업을 닫은 뒤 true.
         */
        volatile boolean closed;

        /**
         * Counts down when the transfer reached a final state.
         * <p>
         * 전송이 최종 상태에 이르면 줄어든다.
         */
        final CountDownLatch finished = new CountDownLatch(1);

        /**
         * Creates the record.
         * <p>
         * 기록을 만든다.
         *
         * @param request the request / 요청
         * @param control the control / 제어 객체
         */
        RecordingPopup(DownloadRequest request, DownloadControl control) {
            this.request = request;
            this.control = control;
        }

        /**
         * Records the target.
         * <p>
         * 대상을 기록한다.
         *
         * @param t the target / 대상
         */
        public void setTarget(File t) {
            target = t;
        }

        /**
         * Ignores progress.
         * <p>
         * 진행을 무시한다.
         *
         * @param done  bytes done / 받은 바이트
         * @param total the total / 전체
         */
        public void setProgress(long done, long total) {
        }

        /**
         * Records the state and releases the waiting test at a final state.
         * <p>
         * 상태를 기록하고 최종 상태이면 기다리는 시험을 풀어 준다.
         *
         * @param s the state / 상태
         * @param m the message / 메시지
         */
        public void setState(DownloadState s, String m) {
            state = s;
            if (s == DownloadState.COMPLETED || s == DownloadState.FAILED || s == DownloadState.CANCELLED) {
                finished.countDown();
            }
        }

        /**
         * Keeps the target.
         * <p>
         * 대상을 유지한다.
         *
         * @param current the current target / 현재 대상
         * @return the same target / 같은 대상
         */
        public File chooseTarget(File current) {
            return current;
        }

        /**
         * Agrees to replace a file.
         * <p>
         * 파일 교체에 동의한다.
         *
         * @param existing the existing file / 이미 있는 파일
         * @return true / true
         */
        public boolean confirmOverwrite(File existing) {
            return true;
        }

        /**
         * Records that the popup was closed (what a cancelling <code>clean</code> does) and releases the waiting test.
         * <p>
         * 팝업이 닫혔음을 기록하고(취소하는 <code>clean</code> 이 하는 일) 기다리는 시험을 풀어 준다.
         */
        public void dispose() {
            closed = true;
            finished.countDown();
        }
    }

    /**
     * A component whose popups and download directory are under the control of the test.
     * <p>
     * 팝업과 다운로드 디렉터리를 시험이 제어하는 컴포넌트.
     */
    private static class TestPanel extends SwingWebPanel {
        /**
         * The popups that were created.
         * <p>
         * 만들어진 팝업.
         */
        final List<RecordingPopup> popups = Collections.synchronizedList(new ArrayList<RecordingPopup>());

        /**
         * The directory for downloads.
         * <p>
         * 다운로드 디렉터리.
         */
        final File directory;

        /**
         * Creates the component.
         * <p>
         * 컴포넌트를 만든다.
         *
         * @param directory the download directory / 다운로드 디렉터리
         */
        TestPanel(File directory) {
            this.directory = directory;
        }

        /**
         * Creates a recording popup instead of a dialog.
         * <p>
         * 대화상자 대신 기록하는 팝업을 만든다.
         *
         * @param request what is downloaded / 내려받는 대상
         * @param control the control / 제어 객체
         * @return the popup / 팝업
         */
        protected DownloadHandle createDownloadPopup(DownloadRequest request, DownloadControl control) {
            RecordingPopup popup = new RecordingPopup(request, control);
            popups.add(popup);
            return popup;
        }

        /**
         * Returns the directory that the test made.
         * <p>
         * 시험이 만든 디렉터리를 반환한다.
         *
         * @return the directory / 디렉터리
         */
        protected File getDownloadDirectory() {
            return directory;
        }
    }

    /**
     * Servers started by a case, stopped in tearDown.
     * <p>
     * 사례에서 시작한 서버. tearDown 에서 중지한다.
     */
    private final List<TestHttpServer> servers = new ArrayList<TestHttpServer>();

    /**
     * Panels created by a case, disposed in tearDown.
     * <p>
     * 사례에서 만든 패널. tearDown 에서 폐기한다.
     */
    private final List<SwingWebPanel> panels = new ArrayList<SwingWebPanel>();

    /**
     * Creates the suite (required by the runner).
     * <p>
     * 스위트를 만든다(실행기가 필요로 함).
     */
    public DownloadIntegrationTest() {
    }

    /** Saves a standalone audio response from its controls and focused keyboard action.
     * 독립 오디오 문서를 컨트롤과 포커스된 키보드 명령으로 저장한다.
     * @throws Exception on failure / 실패 시 */
    public void testStandaloneAudioDownloadControls() throws Exception {
        File dir = tempDirectory();
        final TestPanel panel = new TestPanel(dir);
        panels.add(panel);
        TestHttpServer server = new TestHttpServer();
        servers.add(server);
        try {
            byte[] audio = AudioKit.wav(1, 1, 8000, 16, new byte[16000], -1);
            server.routeFixed("/tone.wav", new TestHttpServer.Response(200).bytes("audio/wav", audio)
                    .header("Content-Disposition", "inline; filename=stored.wav"));
            server.start();
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Configures the standalone document viewport. / 독립 문서 뷰포트를 설정한다. */
                public void run() {
                    panel.setSize(320, 120);
                }
            });
            String address = server.url("/tone.wav");
            panel.setPage(address);
            settle(panel);
            String history = panel.getHistories().toString();
            String source = panel.getContent();
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Paints the view and delivers regular AWT input at the download button. / 보기를 그리고 다운로드 단추에 AWT 입력을 보낸다. */
                public void run() {
                    BufferedImage image = new BufferedImage(320, 120, BufferedImage.TYPE_INT_RGB);
                    Graphics2D graphics = image.createGraphics();
                    try {
                        panel.paint(graphics);
                    } finally {
                        graphics.dispose();
                    }
                    double[] button = MediaControls.layout(320, 54, true).download;
                    int x = (int) (button[0] + button[2] / 2);
                    int y = 27;
                    long now = System.currentTimeMillis();
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, now, InputEvent.BUTTON1_DOWN_MASK,
                            x, y, 1, false, MouseEvent.BUTTON1));
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, now, 0, x, y, 1, false, MouseEvent.BUTTON1));
                }
            });
            awaitAudioDownload(panel, 1);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Sends D to the focused standalone audio. / 포커스된 독립 오디오에 D를 보낸다. */
                public void run() {
                    long now = System.currentTimeMillis();
                    KeyEvent press = new KeyEvent(panel, KeyEvent.KEY_PRESSED, now, 0, KeyEvent.VK_D, 'd');
                    KeyEvent release = new KeyEvent(panel, KeyEvent.KEY_RELEASED, now, 0, KeyEvent.VK_D, 'd');
                    // 컴포넌트에 등록된 키보드 경로로 두 이벤트를 전달한다.
                    for (KeyListener listener : panel.getKeyListeners()) {
                        listener.keyPressed(press);
                        listener.keyReleased(release);
                    }
                }
            });
            awaitAudioDownload(panel, 2);
            Check.equal(address, panel.getPage(), "download does not navigate");
            Check.equal(history, panel.getHistories().toString(), "download keeps session history");
            Check.equal(source, panel.getContent(), "download keeps the display source");
            Check.equal(100, panel.getProgress(), "download keeps the page progress");
            Check.isTrue(java.util.Arrays.equals(audio, read(new File(dir, "stored.wav"))), "the popup preserved the response name and bytes");
        } finally {
            panel.dispose();
            delete(dir);
        }
    }

    /** Waits for one more media download to complete. / 미디어 다운로드 하나가 더 완료될 때까지 기다린다.
     * @param panel the test panel / 시험 패널
     * @param count expected popup count / 기대 팝업 수
     * @throws Exception on failure / 실패 시 */
    private static void awaitAudioDownload(TestPanel panel, int count) throws Exception {
        long end = System.currentTimeMillis() + 5000;
        // Swing에서 공통 다운로드 팝업을 만들고 핸들을 등록할 때까지 기다린다.
        while (panel.popups.size() < count && System.currentTimeMillis() < end) {
            Thread.sleep(20);
        }
        Check.equal(count, panel.popups.size(), "the media control triggered a download popup");
        RecordingPopup popup = panel.popups.get(count - 1);
        Check.isTrue(popup.finished.await(10, TimeUnit.SECONDS), "the media transfer ended");
        Check.equal(DownloadState.COMPLETED, popup.state, "the media transfer succeeded");
    }

    /** Downloads the original of a video that can only show a placeholder.
     * 대체 표시만 가능한 비디오의 원래 파일을 다운로드한다.
     * @throws Exception on failure / 실패 시 */
    public void testUnsupportedVideoContextDownload() throws Exception {
        unsupportedVideoContextDownload(false);
    }

    /** Downloads the video of the frame under the popup trigger. / 팝업을 요청한 위치의 프레임의 비디오를 다운로드한다.
     * @throws Exception on failure / 실패 시 */
    public void testFrameVideoContextDownload() throws Exception {
        unsupportedVideoContextDownload(true);
    }

    /** Checks that a media context menu saves its own address. / 미디어 문서의 컨텍스트 메뉴가 자기 주소를 저장하는지 확인한다.
     * @param framed whether to open the video in a frame / 프레임에 영상을 열지 여부
     * @throws Exception on failure / 실패 시 */
    private void unsupportedVideoContextDownload(boolean framed) throws Exception {
        File dir = tempDirectory();
        final AtomicReference<JPopupMenu> menu = new AtomicReference<JPopupMenu>();
        final TestPanel panel = new TestPanel(dir) {
            /** Records the menu that will receive the browser defaults. / 브라우저 기본 항목을 받을 팝업을 기록한다.
             * @param author author's menu if any / 작성자 팝업. 없을 수 있음
             * @param link link address if any / 링크 주소. 없을 수 있음
             * @param x popup x / 팝업 x
             * @param y popup y / 팝업 y
             * @return shared popup / 같이 쓸 팝업 */
            protected JPopupMenu createContextMenu(JPopupMenu author, String link, int x, int y) {
                JPopupMenu result = author == null ? new JPopupMenu() : author;
                menu.set(result);
                return result;
            }
        };
        panels.add(panel);
        TestHttpServer server = new TestHttpServer();
        servers.add(server);
        try {
            String address;
            byte[] bytes = new byte[] {0, 1, 2, 3, (byte) 255};
            server.routeFixed("/unsupported.mp4", new TestHttpServer.Response(200).bytes("video/mp4", bytes));
            server.routeFixed("/parent", TestHttpServer.Response.html("<!doctype html><style>body{margin:0}iframe{border:0}</style>"
                    + "<iframe src='/unsupported.mp4' style='width:180px;height:120px' onload=\"document.title='video ready'\"></iframe>"));
            server.start();
            address = server.url(framed ? "/parent" : "/unsupported.mp4");
            panel.setPage(address);
            settle(panel);
            if (framed) {
                long stop = System.currentTimeMillis() + 8000;
                // 프레임의 응답이 확정된 뒤 프레임 영역에 입력을 보낸다.
                while (!"video ready".equals(panel.getTitle()) && System.currentTimeMillis() < stop) {
                    Thread.sleep(20);
                }
                Check.equal("video ready", panel.getTitle(), "the framed video is committed");
            }
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Sends the popup trigger to the visible media area. / 보이는 미디어 영역에 팝업 트리거를 보낸다. */
                public void run() {
                    panel.setSize(320, 180);
                    Graphics2D graphics = new BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB).createGraphics();
                    try {
                        panel.paint(graphics);
                    } finally {
                        graphics.dispose();
                    }
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0,
                            20, 25, 1, true, MouseEvent.BUTTON3));
                }
            });
            long end = System.currentTimeMillis() + 5000;
            // 브라우저가 미디어 문서의 팝업을 만드는 순간까지 기다린다.
            while (menu.get() == null && System.currentTimeMillis() < end) {
                Thread.sleep(20);
            }
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Selects Download from the default media menu. / 기본 미디어 메뉴에서 다운로드를 선택한다. */
                public void run() {
                    JPopupMenu captured = menu.get();
                    Check.notNull(captured, "the unsupported video still offers a context menu");
                    Check.equal(1, captured.getComponentCount(), "only one default action applies");
                    JMenuItem item = (JMenuItem) captured.getComponent(0);
                    Check.equal("download-media", item.getName(), "unsupported media offers Download");
                    item.doClick(0);
                }
            });
            awaitAudioDownload(panel, 1);
            Check.equal(address, panel.getPage(), "the video content keeps its page");
            Check.equal(server.url("/unsupported.mp4"), panel.popups.get(0).request.getUrl(), "the target address is the video");
            Check.isTrue(java.util.Arrays.equals(bytes, read(new File(dir, "unsupported.mp4"))), "unsupported video remains downloadable");
        } finally {
            panel.dispose();
            delete(dir);
        }
    }

    /**
     * Releases everything the case created.
     * <p>
     * 사례가 만든 것을 모두 해제한다.
     */
    public void tearDown() {
        // 만든 패널과 서버를 모두 정리한다.
        for (SwingWebPanel p : panels) {
            p.dispose();
        }
        // 시작한 서버를 모두 중지한다.
        for (TestHttpServer s : servers) {
            s.stop();
        }
    }

    /**
     * Creates a directory for one case.
     * <p>
     * 사례 하나를 위한 디렉터리를 만든다.
     *
     * @return the new directory / 새 디렉터리
     * @throws IOException if it cannot be created / 만들 수 없으면
     */
    private static File tempDirectory() throws IOException {
        File dir = File.createTempFile("swp-download-test", "");
        if (!dir.delete() || !dir.mkdir()) {
            throw new IOException("cannot create " + dir);
        }
        return dir;
    }

    /**
     * Deletes a directory with its files.
     * <p>
     * 디렉터리와 그 안의 파일을 지운다.
     *
     * @param dir the directory / 디렉터리
     */
    private static void delete(File dir) {
        File[] files = dir.listFiles();
        // 안의 파일을 먼저 지운다.
        for (int i = 0; files != null && i < files.length; i++) {
            files[i].delete();
        }
        dir.delete();
    }

    /**
     * Waits until the load finished (progress 100 and no "Loading" status).
     * <p>
     * 로딩이 끝날 때까지(진행률 100, "Loading" 상태 아님) 기다린다.
     *
     * @param p the panel / 패널
     * @throws Exception if interrupted / 인터럽트되면
     */
    private static void settle(SwingWebPanel p) throws Exception {
        long end = System.currentTimeMillis() + 60000;
        // 상태가 끝난 것으로 보일 때까지 짧게 쉬며 기다린다.
        while ((p.getProgress() != 100 || p.getStatusText().startsWith("Loading")) && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Thread.sleep(50);
    }

    /**
     * Saves a canvas through the detached-anchor flow and revokes the URL before the transfer starts.
     * <p>
     * 연결하지 않은 앵커를 통해 캔버스를 저장하며 전송 시작 전에 객체 URL을 해제한다.
     *
     * @throws Exception if saving or verifying the image fails / 이미지 저장이나 검증에 실패하면
     */
    public void testCanvasObjectDownloadSurvivesRevocation() throws Exception {
        File folder = tempDirectory();
        try {
            final CountDownLatch revoked = new CountDownLatch(1);
            TestHttpServer server = new TestHttpServer();
            servers.add(server);
            server.route("/revoked", new TestHttpServer.Handler() {
                /**
                 * Records a request made by the page only after revocation was verified.
                 * <p>
                 * 객체 URL 해제가 확인된 뒤에만 페이지가 보내는 요청을 기록한다.
                 *
                 * @param request test request / 시험 요청
                 * @return acknowledgement / 응답
                 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    revoked.countDown();
                    return new TestHttpServer.Response(204);
                }
            });
            String html = "<!doctype html><canvas id='picture' width='3' height='2'></canvas><script>"
                    + "const c=document.getElementById('picture');const x=c.getContext('2d');"
                    + "x.fillStyle='#153759';x.fillRect(0,0,3,2);"
                    + "let url;onmessage=e=>{if(e.data==='save'){c.toBlob(b=>{url=URL.createObjectURL(b);"
                    + "const a=document.createElement('a');a.href=url;a.download='screen.png';a.click();});}"
                    + "else if(e.data==='revoke'){URL.revokeObjectURL(url);"
                    + "fetch(url).catch(()=>fetch('/revoked'));}else opener.postMessage('page-active','*');};</script>";
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.start();
            TestPanel panel = new TestPanel(folder) {
                /**
                 * Holds transfer startup until the page has revoked the object URL.
                 * <p>
                 * 페이지가 객체 URL을 해제할 때까지 전송 시작을 기다린다.
                 *
                 * @param request proposed download / 시작할 다운로드
                 * @param control download control / 다운로드 제어
                 * @return recording popup / 기록 팝업
                 */
                protected DownloadHandle createDownloadPopup(DownloadRequest request, DownloadControl control) {
                    DownloadHandle popup = super.createDownloadPopup(request, control);
                    postMessage("revoke", "*");
                    try {
                        if (!revoked.await(10, TimeUnit.SECONDS)) {
                            control.cancel();
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        control.cancel();
                    }
                    return popup;
                }
            };
            panels.add(panel);
            final CountDownLatch active = new CountDownLatch(1);
            panel.addWebMessageListener(new WebMessageListener() {
                /** Records a reply from the original document. / 원래 문서가 보낸 응답을 기록한다. */
                public void messageReceived(WebMessageEvent event) {
                    if ("page-active".equals(event.getData())) {
                        active.countDown();
                    }
                }
            });
            panel.setPage(server.url("/page"));
            settle(panel);
            String history = panel.getHistories().toString();
            panel.postMessage("save", "*");
            Check.isTrue(revoked.await(12, TimeUnit.SECONDS), "the page revoked its object before the transfer");
            Check.equal(1, panel.popups.size(), "one download for the detached link");
            RecordingPopup popup = panel.popups.get(0);
            Check.isTrue(popup.finished.await(10, TimeUnit.SECONDS), "the PNG transfer finished");
            Check.equal(DownloadState.COMPLETED, popup.state, "the captured object was saved");
            File file = new File(folder, "screen.png");
            Check.equal(Long.valueOf(popup.request.getLength()), Long.valueOf(file.length()), "the exact object length was saved");
            BufferedImage image = ImageIO.read(file);
            Check.equal(3, image.getWidth(), "canvas width");
            Check.equal(2, image.getHeight(), "canvas height");
            Check.equal(0xff153759, image.getRGB(1, 1), "canvas pixel");
            panel.postMessage("ping", "*");
            Check.isTrue(active.await(10, TimeUnit.SECONDS), "the original page still processes messages");
            Check.equal(server.url("/page"), panel.getPage(), "the page address stays");
            Check.equal(html, panel.getContent(), "the page source stays");
            Check.equal(history, panel.getHistories().toString(), "the history stays");
            Check.equal(100, panel.getProgress(), "the page progress stays");
        } finally {
            delete(folder);
        }
    }

    /**
     * Downloads a binary object from an opaque page by calling the Java navigation API.
     * <p>
     * Java 이동 API를 호출하여 불투명 페이지의 바이너리 객체를 다운로드한다.
     *
     * @throws Exception if saving or verifying the file fails / 파일 저장이나 검증에 실패하면
     */
    public void testHostDownloadsBinaryObjectFromOpaquePage() throws Exception {
        File folder = tempDirectory();
        try {
            TestPanel panel = new TestPanel(folder);
            panels.add(panel);
            final AtomicReference<String> url = new AtomicReference<String>();
            final CountDownLatch ready = new CountDownLatch(1);
            final CountDownLatch cancelled = new CountDownLatch(1);
            panel.addWebMessageListener(new WebMessageListener() {
                /** Receives the URL and the result of a cancelled activation. / URL과 취소한 활성화의 결과를 받는다. */
                public void messageReceived(WebMessageEvent event) {
                    String text = (String) event.getData();
                    if ("cancelled".equals(text)) {
                        cancelled.countDown();
                    } else {
                        url.set(text);
                        ready.countDown();
                    }
                }
            });
            String html = "<!doctype html><script>const url=URL.createObjectURL(new Blob([new Uint8Array([8,0,253])]));"
                    + "onmessage=()=>{const a=document.createElement('a');a.href=url;a.download='discard.bin';"
                    + "a.onclick=e=>e.preventDefault();a.click();opener.postMessage('cancelled','*');};"
                    + "opener.postMessage(url,'*');</script>";
            panel.setContent(html, "text/html");
            Check.isTrue(ready.await(10, TimeUnit.SECONDS), "the opaque page registered a binary object");
            settle(panel);
            panel.setPage(url.get());
            long deadline = System.currentTimeMillis() + 10000;
            // Swing이 바이너리 대상 팝업을 만들 때까지 짧게 기다린다.
            while (panel.popups.isEmpty() && System.currentTimeMillis() < deadline) {
                Thread.sleep(10);
            }
            Check.equal(1, panel.popups.size(), "host navigation requested a download");
            RecordingPopup popup = panel.popups.get(0);
            Check.isTrue(popup.finished.await(10, TimeUnit.SECONDS), "the binary transfer finished");
            Check.equal(DownloadState.COMPLETED, popup.state, "the binary object was saved");
            Check.isTrue(java.util.Arrays.equals(new byte[] { 8, 0, (byte) 253 }, read(popup.target)), "the saved bytes match");
            panel.postMessage("try cancelled click", "*");
            Check.isTrue(cancelled.await(10, TimeUnit.SECONDS), "the page was active after the download");
            Check.equal(1, panel.popups.size(), "no download for the cancelled click");
            Check.equal("about:text", panel.getPage(), "the original opaque page stays");
        } finally {
            delete(folder);
        }
    }

    /**
     * P01-18, P11-09: an attachment and a response that cannot be shown each open a popup, the files are saved with the right content in
     * the directory of the host, and the page, the address, the history, the source and the progress stay as they were.
     * <p>
     * P01-18, P11-09: 첨부 파일과 보여 줄 수 없는 응답은 각각 팝업을 열고, 파일은 호스트의 디렉터리에 올바른 내용으로 저장되며, 페이지, 주소, 이력,
     * 원문, 진행률은 그대로이다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testDownloadsOpenPopupsAndLeaveThePageAlone() throws Exception {
        File dir = tempDirectory();
        try {
            TestHttpServer s = new TestHttpServer();
            s.start();
            servers.add(s);
            s.routeFixed("/page", TestHttpServer.Response.html("<p>page</p>"));
            s.routeFixed("/report.html", new TestHttpServer.Response(200).text("text/html", "<p>report</p>")
                    .header("Content-Disposition", "attachment; filename=\"report.html\""));
            byte[] data = new byte[5000];
            // 내용이 위치마다 다르도록 채운다.
            for (int i = 0; i < data.length; i++) {
                data[i] = (byte) (i * 7);
            }
            s.routeFixed("/archive.bin", new TestHttpServer.Response(200).bytes("application/octet-stream", data));
            TestPanel p = new TestPanel(dir);
            panels.add(p);
            p.setPage(s.url("/page"));
            settle(p);
            String history = p.getHistories().toString();
            p.setPage(s.url("/report.html"));
            settle(p);
            p.setPage(s.url("/archive.bin"));
            settle(p);
            long end = System.currentTimeMillis() + 30000;
            // 두 팝업이 모두 열릴 때까지 기다린다.
            while (p.popups.size() < 2 && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.equal(2, p.popups.size(), "one popup per download");
            // 팝업마다 전송이 끝나기를 기다린다.
            for (RecordingPopup popup : new ArrayList<RecordingPopup>(p.popups)) {
                Check.isTrue(popup.finished.await(30, TimeUnit.SECONDS), "the transfer of " + popup.request.getFileName() + " ended");
                Check.equal(DownloadState.COMPLETED, popup.state, "done: " + popup.request.getFileName());
            }
            Check.equal(s.url("/page"), p.getPage(), "the page address did not change");
            Check.equal("<p>page</p>", p.getContent(), "the source did not change");
            Check.equal(history, p.getHistories().toString(), "the history did not change");
            Check.equal(100, p.getProgress(), "the progress did not change");
            Check.equal("<p>report</p>", new String(read(new File(dir, "report.html")), "UTF-8"), "the attachment was saved");
            byte[] saved = read(new File(dir, "archive.bin"));
            Check.equal(data.length, saved.length, "the binary file has its size");
            // 저장된 파일의 모든 바이트가 보낸 것과 같은지 확인한다.
            for (int i = 0; i < data.length; i++) {
                if (saved[i] != data[i]) {
                    Check.fail("byte " + i + " differs");
                }
            }
            File[] left = dir.listFiles();
            Check.equal(2, left == null ? -1 : left.length, "no partial file is left behind");
        } finally {
            delete(dir);
        }
    }

    /** Drops a navigation's early response when its final response becomes an attachment.
     * 탐색의 최종 응답이 첨부 파일이면 그 탐색의 선행 응답을 폐기한다.
     * @throws Exception on fixture failure / 시험 환경에서 실패하면 */
    public void testEarlyHintsDoNotCarryIntoPageAfterDownload() throws Exception {
        File dir = tempDirectory();
        try {
            final TestHttpServer server = new TestHttpServer();
            servers.add(server);
            server.routeFixed("/before", TestHttpServer.Response.html("<title>Before</title>"));
            server.routeFixed("/next", TestHttpServer.Response.html("<title>Next</title><script src=/pre.js></script>"));
            server.routeFixed("/pre.js", TestHttpServer.Response.ok("application/javascript", "document.title='Ran';")
                    .header("Cache-Control", "no-store"));
            server.route("/file", new TestHttpServer.Handler() {
                /** Sends an informational response on both requests for the attachment.
                 * 첨부 파일에 대한 두 요청 모두에서 정보 응답을 보낸다.
                 * @param request request to the attachment / 첨부 파일 요청
                 * @return attachment response / 첨부 파일 응답
                 * @throws Exception if sending or waiting fails / 전송이나 대기에 실패하면 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    request.sendInformational("103 Early Hints", "Link: </pre.js>; rel=preload; as=script");
                    if (server.count("/file") == 1 && !server.awaitRequests(3, 10000)) {
                        return new TestHttpServer.Response(500);
                    }
                    return TestHttpServer.Response.ok("text/plain", "file").header("Content-Disposition", "attachment; filename=early.txt");
                }
            });
            server.start();
            TestPanel panel = new TestPanel(dir);
            panels.add(panel);
            panel.setPage(server.url("/before"));
            settle(panel);
            panel.setPage(server.url("/file"));
            long deadline = System.currentTimeMillis() + 30000;
            // 첨부 전송 시작을 기다린 뒤 탐색이 기존 페이지를 유지하는지 확인한다.
            while (panel.popups.isEmpty() && System.currentTimeMillis() < deadline) {
                Thread.sleep(10);
            }
            Check.equal(1, panel.popups.size(), "the final attachment goes to the download popup");
            RecordingPopup popup = panel.popups.get(0);
            Check.isTrue(popup.finished.await(30, TimeUnit.SECONDS), "download finishes");
            Check.equal(DownloadState.COMPLETED, popup.state, "the attachment was saved");
            Check.equal("file", new String(read(new File(dir, "early.txt")), "UTF-8"), "the final body follows the informational response");
            Check.equal(server.url("/before"), panel.getPage(), "attachment never replaced the document");
            Check.equal(1, server.count("/pre.js"), "the attachment's hint was requested");
            panel.setPage(server.url("/next"));
            settle(panel);
            Check.equal(server.url("/next"), panel.getPage(), "next page is confirmed");
            Check.equal(2, server.count("/pre.js"), "next page fetches its own no-store script");
        } finally {
            delete(dir);
        }
    }

    /**
     * P01-18: <code>clean</code> cancels a transfer that is still running; no file is left in the directory.
     * <p>
     * P01-18: <code>clean</code> 은 아직 진행 중인 전송을 취소한다. 디렉터리에 파일이 남지 않는다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testCleanCancelsARunningDownload() throws Exception {
        File dir = tempDirectory();
        try {
            TestHttpServer s = new TestHttpServer();
            s.start();
            servers.add(s);
            final CountDownLatch entered = new CountDownLatch(1);
            final CountDownLatch release = new CountDownLatch(1);
            s.route("/slow.bin", new TestHttpServer.Handler() {
                /**
                 * Holds the response until the test lets go.
                 * <p>
                 * 시험이 놓아 줄 때까지 응답을 붙잡는다.
                 *
                 * @param request the request / 요청
                 * @return the file / 파일
                 * @throws Exception if interrupted / 인터럽트되면
                 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    entered.countDown();
                    release.await(20, TimeUnit.SECONDS);
                    return new TestHttpServer.Response(200).bytes("application/octet-stream", new byte[1000]);
                }
            });
            TestPanel p = new TestPanel(dir);
            panels.add(p);
            p.setPage(s.url("/slow.bin"));
            Check.isTrue(entered.await(30, TimeUnit.SECONDS), "the transfer started");
            long end = System.currentTimeMillis() + 30000;
            // 팝업이 열릴 때까지 기다린다.
            while (p.popups.isEmpty() && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.equal(1, p.popups.size(), "the popup opened");
            p.clean();
            Check.isTrue(p.popups.get(0).finished.await(30, TimeUnit.SECONDS), "the popup was closed by clean");
            Check.isTrue(p.popups.get(0).closed, "clean closes the popup of a running download");
            release.countDown();
            Thread.sleep(300);
            File[] left = dir.listFiles();
            Check.equal(0, left == null ? -1 : left.length, "nothing was saved");
        } finally {
            delete(dir);
        }
    }

    /**
     * P21-03: <code>dispose</code> cancels a transfer that is still running and closes its popup; nothing is saved and the next
     * <code>dispose</code> call is harmless.
     * <p>
     * P21-03: <code>dispose</code> 는 아직 진행 중인 전송을 취소하고 팝업을 닫는다. 아무것도 저장되지 않으며 다시 부르는 <code>dispose</code> 는 해롭지 않다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testDisposeCancelsARunningDownload() throws Exception {
        File dir = tempDirectory();
        try {
            TestHttpServer s = new TestHttpServer();
            s.start();
            servers.add(s);
            final CountDownLatch entered = new CountDownLatch(1);
            final CountDownLatch release = new CountDownLatch(1);
            s.route("/slow.bin", new TestHttpServer.Handler() {
                /**
                 * Holds the response until the test lets go.
                 * <p>
                 * 시험이 놓아 줄 때까지 응답을 붙잡는다.
                 *
                 * @param request the request / 요청
                 * @return the file / 파일
                 * @throws Exception if interrupted / 인터럽트되면
                 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    entered.countDown();
                    release.await(20, TimeUnit.SECONDS);
                    return new TestHttpServer.Response(200).bytes("application/octet-stream", new byte[1000]);
                }
            });
            TestPanel p = new TestPanel(dir);
            panels.add(p);
            p.setPage(s.url("/slow.bin"));
            Check.isTrue(entered.await(30, TimeUnit.SECONDS), "the transfer started");
            long end = System.currentTimeMillis() + 30000;
            // 팝업이 열릴 때까지 기다린다.
            while (p.popups.isEmpty() && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.equal(1, p.popups.size(), "the popup opened");
            p.dispose();
            Check.isTrue(p.popups.get(0).finished.await(30, TimeUnit.SECONDS), "the popup was closed by dispose");
            Check.isTrue(p.popups.get(0).closed, "dispose closes the popup of a running download");
            p.dispose();
            release.countDown();
            Thread.sleep(300);
            File[] left = dir.listFiles();
            Check.equal(0, left == null ? -1 : left.length, "nothing was saved");
        } finally {
            delete(dir);
        }
    }

    /**
     * Reads a whole file.
     * <p>
     * 파일 전체를 읽는다.
     *
     * @param f the file / 파일
     * @return its bytes / 바이트
     * @throws IOException if it cannot be read / 읽을 수 없으면
     */
    private static byte[] read(File f) throws IOException {
        java.io.FileInputStream in = new java.io.FileInputStream(f);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            // 파일 끝까지 읽어 모은다.
            while ((n = in.read(buffer)) > 0) {
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
