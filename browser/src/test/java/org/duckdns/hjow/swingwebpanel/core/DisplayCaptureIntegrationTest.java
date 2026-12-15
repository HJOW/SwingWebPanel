package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.DisplayCaptureRequest;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.media.capture.DisplayVideoInput;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies display capture with the real EDT, browser input and Robot. / 실제 EDT, 브라우저 입력과 Robot으로 화면 캡처를 검증한다. */
public final class DisplayCaptureIntegrationTest {
    /** Creates the regression suite. / 회귀 시험 모음을 만든다. */
    public DisplayCaptureIntegrationTest() {
    }

    /** Grants only a painted fixture region and checks video, settings and navigation shutdown. / 시험 색칠 영역만 승인하고 영상·설정·탐색 종료를 확인한다.
     * @throws Exception if the fixture fails / 시험이 실패했을 때 */
    public void testRobotPanelPixelsAndTrackLifetime() throws Exception {
        requireDesktop();
        final JPanel region = new JPanel();
        final CountDownLatch ended = new CountDownLatch(1);
        SwingWebPanel panel = new SwingWebPanel() {
            /** Approves only the known, local test region. / 알려진 로컬 시험 영역만 승인한다. */
            @Override
            protected void chooseDisplayCapture(DisplayCaptureRequest request) {
                try {
                    Point location = region.getLocationOnScreen();
                    Rectangle bounds = new Rectangle(location.x + 8, location.y + 8, 80, 40);
                    request.approve(new DisplayVideoInput(region.getGraphicsConfiguration().getDevice(), bounds,
                            "Fixture", request.getWidthLimit(), request.getHeightLimit(), request.getFrameRate(),
                            new Runnable() {
                                /** Signals source closure. / 입력 종료를 알린다. */
                                public void run() {
                                    ended.countDown();
                                }
                            }));
                } catch (Exception failed) {
                    request.unreadable();
                }
            }
        };
        JFrame window = show(panel, region);
        TestHttpServer web = new TestHttpServer();
        try {
            web.routeFixed("/", TestHttpServer.Response.html("<body style='margin:0'><button id=b style='width:100px;height:45px'>Capture</button>"
                    + "<video id=v autoplay style='display:block;width:100px;height:50px'></video><script>"
                    + "const b=document.getElementById('b'),v=document.getElementById('v');"
                    + "b.onclick=()=>navigator.mediaDevices.getDisplayMedia({video:{width:40,height:40,frameRate:12},audio:true})"
                    + ".then(s=>{const t=s.getVideoTracks()[0], copy=t.clone(), settings=t.getSettings(); v.srcObject=new MediaStream([copy]);"
                    + "let remaining=100;const check=()=>{if(!v.videoWidth&&remaining-->0){setTimeout(check,25);return;}"
                    + "t.stop();sessionStorage.setItem('capture',[s.getAudioTracks().length,t.readyState,copy.readyState,settings.displaySurface,"
                    + "settings.width,settings.height,settings.frameRate,v.videoWidth].join(','));};check();})"
                    + ".catch(e=>sessionStorage.setItem('capture',e.name));document.title='ready';</script>"));
            web.start();
            panel.setPage(web.url("/"));
            awaitReady(window, panel);
            FrameTestSupport.click(panel, 25, 22);
            FrameTestSupport.awaitStored(panel, "capture", "0,ended,live,monitor,40,20,12,40");
            FrameTestSupport.awaitPixel(panel, 40, 70, 0x11CF57, "Robot video paints the test-only region");
            Check.equal(1L, ended.getCount(), "live clone keeps the display source");
            panel.setPage("about:blank");
            Check.isTrue(ended.await(8, TimeUnit.SECONDS), "navigation closes the live display source");
        } finally {
            web.stop();
            close(window, panel);
        }
    }

    /** Cancels the real chooser without approving a monitor. / 모니터를 승인하지 않고 실제 선택 창을 취소한다.
     * @throws Exception if the fixture fails / 시험이 실패했을 때 */
    public void testPickerRequiresSelectionAndDeniesOnCancel() throws Exception {
        requireDesktop();
        SwingWebPanel panel = new SwingWebPanel();
        final JFrame window = show(panel, new JPanel());
        TestHttpServer web = new TestHttpServer();
        try {
            web.routeFixed("/", TestHttpServer.Response.html("<body style='margin:0'><button id=b style='width:100px;height:45px'>Capture</button>"
                    + "<script>document.getElementById('b').onclick=()=>navigator.mediaDevices.getDisplayMedia()"
                    + ".catch(e=>sessionStorage.setItem('denied',e.name));document.title='ready';</script>"));
            web.start();
            panel.setPage(web.url("/"));
            awaitReady(window, panel);
            FrameTestSupport.click(panel, 25, 22);
            final boolean[] cancelled = new boolean[1];
            long deadline = System.currentTimeMillis() + 8000L;
            // 실제 동의 창이 EDT에 나타나면 공유 버튼 상태를 확인한 뒤 취소를 누른다.
            while (!cancelled[0] && System.currentTimeMillis() < deadline) {
                SwingUtilities.invokeAndWait(new Runnable() {
                    /** Checks and cancels this document's chooser. / 이 문서의 선택 창을 확인하고 취소한다. */
                    public void run() {
                        Window[] windows = Window.getWindows();
                        for (Window item : windows) { // 시험 컴포넌트가 소유한 표시 창만 처리한다.
                            if (item instanceof JDialog && item.getOwner() == window && item.isShowing()
                                    && "Share a screen".equals(((JDialog) item).getTitle())) {
                                Check.isTrue(!button((Container) item, "Share screen").isEnabled(), "screen is not preselected");
                                button((Container) item, "Cancel").doClick(0);
                                cancelled[0] = true;
                                return;
                            }
                        }
                    }
                });
                if (!cancelled[0]) {
                    Thread.sleep(25L);
                }
            }
            Check.isTrue(cancelled[0], "the chooser became visible");
            FrameTestSupport.awaitStored(panel, "denied", "NotAllowedError");
        } finally {
            web.stop();
            close(window, panel);
        }
    }

    /** Skips GUI tests when the runner has no interactive desktop. / 대화형 데스크톱이 없는 실행기에서 GUI 시험을 건너뛴다. */
    private static void requireDesktop() {
        if (GraphicsEnvironment.isHeadless() || !Boolean.getBoolean("swp.test.realPointer")) {
            Check.skip("Run with -Dswp.test.realPointer=true on an interactive desktop");
        }
    }

    /** Shows a local browser and a test-color region. / 로컬 브라우저와 시험 색 영역을 표시한다. */
    private static JFrame show(final SwingWebPanel panel, final JPanel region) throws Exception {
        final JFrame[] result = new JFrame[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Places both test components in a visible window. / 보이는 창에 두 시험 컴포넌트를 배치한다. */
            public void run() {
                JFrame window = new JFrame("Display capture fixture");
                window.setLayout(null);
                window.setBounds(180, 120, 480, 300);
                window.setAlwaysOnTop(true);
                panel.setBounds(0, 0, 450, 170);
                region.setBounds(15, 180, 120, 65);
                region.setBackground(new Color(17, 207, 87));
                window.add(panel);
                window.add(region);
                window.setVisible(true);
                window.toFront();
                result[0] = window;
            }
        });
        return result[0];
    }

    /** Waits for the real focused window and loaded script. / 포커스를 가진 실제 창과 로드한 스크립트를 기다린다. */
    private static void awaitReady(JFrame window, SwingWebPanel panel) throws Exception {
        long deadline = System.currentTimeMillis() + 8000L;
        while (System.currentTimeMillis() < deadline) { // 화면과 문서가 모두 입력을 받을 수 있을 때 누른다.
            if (window.isFocused() && "ready".equals(panel.getTitle())) {
                return;
            }
            Thread.sleep(25L);
        }
        throw new AssertionError("display capture fixture is not focused and ready");
    }

    /** Finds a named control within a dialog. / 대화 상자에서 지정한 이름의 버튼을 찾는다. */
    private static JButton button(Container parent, String label) {
        for (Component child : parent.getComponents()) { // 해당 창의 실제 컨트롤 트리에서만 찾는다.
            if (child instanceof JButton && label.equals(((JButton) child).getText())) {
                return (JButton) child;
            }
            if (child instanceof Container) {
                JButton found = button((Container) child, label);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** Releases both browser resources and the test window. / 브라우저 자원과 시험 창을 해제한다. */
    private static void close(final JFrame window, SwingWebPanel panel) throws Exception {
        panel.dispose();
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Closes the test frame. / 시험 창을 닫는다. */
            public void run() {
                window.dispose();
            }
        });
    }
}
