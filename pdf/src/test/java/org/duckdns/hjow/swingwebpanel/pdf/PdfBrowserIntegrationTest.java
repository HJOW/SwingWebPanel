package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JMenuItem;
import javax.swing.JTextField;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.HyperlinkListener;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.WindowRequest;
import org.duckdns.hjow.swingwebpanel.core.BrowserSession;
import org.duckdns.hjow.swingwebpanel.core.HtmlPageDocument;
import org.duckdns.hjow.swingwebpanel.core.PageView;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.download.DownloadControl;
import org.duckdns.hjow.swingwebpanel.download.DownloadHandle;
import org.duckdns.hjow.swingwebpanel.download.DownloadRequest;
import org.duckdns.hjow.swingwebpanel.download.SwingDownloadHandler;
import org.duckdns.hjow.swingwebpanel.layout.LayoutBox;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.net.CookieStore;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Java 6 interaction and pixel checks for PDF navigation. / PDF 탐색의 Java 6 입력 및 화소 검증. */
public final class PdfBrowserIntegrationTest {
    /** Makes a test instance for discovery. / 자동 검출을 위해 시험 객체를 만든다. */
    public PdfBrowserIntegrationTest() {
    }

    /** Applies font files to navigated PDFs and nested documents, then clears the panel registration. / 탐색한 PDF와 하위 문서에 파일 글꼴을 적용하고 패널 등록을 해제한다.
     * @throws Exception if loading, painting or switching documents fails / 읽기·그리기·문서 전환 실패 시
     */
    public void testRegisteredFallbackFontInPageAndFrame() throws Exception {
        PdfFallbackFontTest.assumeNoSystemGlyph(PdfFallbackFontTest.FIRST);
        File font = PdfFallbackFontTest.face(new int[] { PdfFallbackFontTest.FIRST }, 650);
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        try {
            server.routeFixed("/font.pdf", new TestHttpServer.Response(200).bytes("application/pdf", PdfFallbackFontTest.coloredSquare()));
            server.routeFixed("/frame", TestHttpServer.Response.html("<!doctype html><iframe src='/font.pdf' style='width:300px;height:250px'></iframe>"));
            server.start();
            panel.setPdfFallbackFontFiles(font);
            panel.setPage(server.url("/font.pdf"));
            awaitPage(panel, 60, 0xff00ff);
            panel.setPage(server.url("/frame"));
            awaitFrameColor(panel, 0, 350, 0xff00ff);
            panel.setPdfModuleEnabled(false);
            panel.setPdfModuleEnabled(true);
            panel.setPage(server.url("/font.pdf"));
            BufferedImage baseline = PdfMeshTest.render(PdfFallbackFontTest.coloredSquare(), 1);
            awaitPage(panel, 60, baseline.getRGB(30, 35) & 0xffffff);
        } finally {
            panel.dispose();
            server.stop();
            font.delete();
        }
    }

    /** Snapshots the opener's file fonts in a popup and retains them through refresh. / 창을 여는 쪽의 파일 글꼴을 팝업에서 이어받아 새로고침에도 적용한다.
     * @throws Exception if the popup, page or repaint is unavailable / 팝업·쪽·다시 그리기를 사용할 수 없을 때
     */
    public void testPopupInheritsRegisteredFallbackFontSnapshot() throws Exception {
        PdfFallbackFontTest.assumeNoSystemGlyph(PdfFallbackFontTest.FIRST);
        File font = PdfFallbackFontTest.face(new int[] { PdfFallbackFontTest.FIRST }, 650);
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(
                    "<!doctype html><button id='open' onclick=\"window.open('/font.pdf','font')\">Open PDF</button>"));
            server.routeFixed("/font.pdf", new TestHttpServer.Response(200).bytes("application/pdf", PdfFallbackFontTest.coloredSquare()));
            server.start();
            panel.setPopupBlockingEnabled(false);
            panel.setPdfFallbackFontFiles(font);
            panel.setPage(server.url("/page"));
            click(panel, awaitBox(panel, "open", false));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // JavaScript의 팝업이 별도 SwingWebPanel을 생성할 때까지 기다린다.
            while (panel.popup == null && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            SwingWebPanel child = panel.popup;
            Check.isTrue(child != null, "PDF popup was created");
            awaitPage(child, 60, 0xff00ff);
            panel.setPdfFallbackFontFiles();
            child.refresh(true);
            // 기존 래스터와 별개로 새로고침의 응답까지 읽었는지 확인한다.
            deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (server.count("/font.pdf") < 2 && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            Check.isTrue(server.count("/font.pdf") >= 2, "the popup refreshed independently");
            awaitPage(child, 60, 0xff00ff);
            child.setPdfFallbackFontFiles();
            child.refresh(true);
            BufferedImage baseline = PdfMeshTest.render(PdfFallbackFontTest.coloredSquare(), 1);
            awaitPage(child, 60, baseline.getRGB(30, 35) & 0xffffff);
        } finally {
            if (panel.popup != null) {
                panel.popup.dispose();
            }
            panel.dispose();
            server.stop();
            font.delete();
        }
    }

    /** Displays two independent PDF responses inside frames and replaces their parent.
     * 서로 독립된 PDF 응답 두 개를 프레임에 표시하고 부모 문서를 교체한다.
     * @throws Exception on loading or painting failure / 읽기 또는 그리기 실패 시 */
    public void testIndependentPdfFramesAndParentNavigation() throws Exception {
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        byte[] red = twoPages();
        byte[] blue = new String(red, "ISO-8859-1").replace("1 0 0 rg", "0 0 1 rg").getBytes("ISO-8859-1");
        String html = "<!doctype html><style>html,body{margin:0}iframe{border:0;width:300px;height:400px}</style>"
                + "<iframe src='/red.pdf'></iframe><iframe src='/blue.pdf'></iframe>";
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.routeFixed("/red.pdf", new TestHttpServer.Response(200).bytes("application/pdf", red));
            server.routeFixed("/blue.pdf", new TestHttpServer.Response(200).bytes("application/pdf", blue));
            server.start();
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 0, 300, 0xff0000);
            awaitFrameColor(panel, 300, 600, 0x0000ff);
            Check.equal(server.url("/page"), panel.getPage(), "frame PDFs leave the parent URL unchanged");
            Check.equal(html, panel.getContent(), "frame PDFs leave the parent source unchanged");
            Check.equal(Integer.valueOf(2), Integer.valueOf(panel.getHistories().size()), "frames do not add parent history");
            panel.setPage("about:blank");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 부모 문서의 교체가 확정될 때까지 기다린다.
            while (!"about:blank".equals(panel.getPage()) && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            Check.equal("about:blank", panel.getPage(), "parent navigation replaces both frame documents");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Opens and manipulates a PDF in a popup without replacing the opener.
     * 팝업에서 PDF를 열고 조작해도 창을 연 문서를 교체하지 않는다.
     * @throws Exception on loading or interaction failure / 읽기 또는 상호작용 실패 시 */
    public void testPopupInheritsPdfProviderAndKeepsOwnPage() throws Exception {
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        SwingWebPanel child = null;
        String html = "<!doctype html><button id='open' onclick=\"window.open('/child.pdf','pdf')\">Open PDF</button>";
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.routeFixed("/child.pdf", new TestHttpServer.Response(200).bytes("application/pdf", twoPages()));
            server.start();
            panel.setPopupBlockingEnabled(false);
            panel.setPage(server.url("/page"));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 부모 문서가 확정될 때까지 기다린 뒤 실제 Swing 클릭을 보낸다.
            while (!server.url("/page").equals(panel.getPage()) && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            Check.equal(server.url("/page"), panel.getPage(), "opener is loaded");
            click(panel, awaitBox(panel, "open", false));
            deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 팝업을 열라는 요청이 EDT에 전달될 때까지 기다린다.
            while (panel.popup == null && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            child = panel.popup;
            Check.isTrue(child != null, "popup is created");
            Check.isTrue(child.isPdfModuleEnabled(), "popup inherits the PDF provider");
            awaitPage(child, 100, 0xff0000);
            click(child, awaitBox(child, "next", true));
            awaitPage(child, 100, 0x0000ff);
            Check.equal(server.url("/child.pdf"), child.getPage(), "popup owns the PDF navigation");
            java.util.Vector<String> popupHistory = child.getHistories();
            child.refresh(true);
            awaitPage(child, 100, 0xff0000);
            Check.isTrue(server.count("/child.pdf") >= 2, "popup force-refresh fetches its PDF again");
            Check.equal(popupHistory, child.getHistories(), "popup refresh keeps its own history");
            child.dispose();
            child = null;
            Check.equal(server.url("/page"), panel.getPage(), "disposing popup retains opener URL");
            Check.equal(html, panel.getContent(), "disposing popup retains opener source");
            Check.equal(Integer.valueOf(2), Integer.valueOf(panel.getHistories().size()), "popup does not alter opener history");
        } finally {
            if (child != null) {
                child.dispose();
            }
            panel.dispose();
            server.stop();
        }
    }

    /** Uses a frame's PDF toolbar and force-refreshes its containing page.
     * 프레임의 PDF 도구 모음을 사용하고 포함 문서를 강제 새로고침한다.
     * @throws Exception on loading or interaction failure / 읽기 또는 상호작용 실패 시 */
    public void testPdfFrameToolbarAndForceRefresh() throws Exception {
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        String html = "<!doctype html><style>html,body{margin:0}iframe{border:0;width:600px;height:400px}</style>"
                + "<iframe src='/child.pdf'></iframe>";
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.routeFixed("/child.pdf", new TestHttpServer.Response(200).bytes("application/pdf", twoPages()));
            server.start();
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 0, 600, 0xff0000);
            click(panel, new Rectangle(40, 10, 12, 15));
            awaitFrameColor(panel, 0, 600, 0x0000ff);
            panel.refresh(true);
            awaitFrameColor(panel, 0, 600, 0xff0000);
            Check.equal(Integer.valueOf(2), Integer.valueOf(panel.getHistories().size()), "frame action and refresh preserve history");
            Check.equal(server.url("/page"), panel.getPage(), "refresh keeps the parent address");
            Check.isTrue(server.count("/child.pdf") >= 2, "force refresh fetches the PDF response again");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Edits the page label through the native input overlay inside a PDF frame.
     * PDF 프레임 안의 기본 입력 오버레이로 쪽 레이블을 편집한다.
     * @throws Exception on loading or interaction failure / 읽기 또는 상호작용 실패 시 */
    public void testPdfFramePageLabelEditor() throws Exception {
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html>"
                    + "<style>html,body{margin:0}iframe{border:0;width:600px;height:400px}</style>"
                    + "<iframe src='/child.pdf'></iframe>"));
            server.routeFixed("/child.pdf", new TestHttpServer.Response(200).bytes("application/pdf", twoPages()));
            server.start();
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 0, 600, 0xff0000);
            click(panel, frameControl(panel, "swp-pdf-number"));
            enterNumber(panel, "ii");
            awaitFrameColor(panel, 0, 600, 0x0000ff);
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Clips a frame editor at the iframe edge and removes it with the frame document.
     * 프레임 편집기를 iframe 경계에서 자르고 프레임 문서와 함께 제거한다.
     * @throws Exception on loading, input or disposal failure / 읽기, 입력 또는 폐기 실패 시 */
    public void testPdfFrameEditorClippingAndNavigation() throws Exception {
        TestHttpServer server = new TestHttpServer();
        final MenuBrowser panel = browser();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html>"
                    + "<style>html,body{margin:0}iframe{border:0;margin-left:40px;width:45px;height:400px}</style>"
                    + "<iframe src='/child.pdf'></iframe>"));
            server.routeFixed("/child.pdf", new TestHttpServer.Response(200).bytes("application/pdf", twoPages()));
            server.start();
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 40, 85, 0xff0000);
            Rectangle control = frameControl(panel, "swp-pdf-number");
            Rectangle absolute = new Rectangle(control.x + 40, control.y, control.width, control.height);
            Rectangle visible = absolute.intersection(new Rectangle(40, 0, 45, 400));
            Check.isTrue(visible.width > 0 && visible.width < absolute.width, "fixture clips the page number field");
            click(panel, visible);
            enterNumber(panel, "ii");
            awaitFrameColor(panel, 40, 85, 0x0000ff);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Verifies the Swing editor container cannot escape the frame. / Swing 편집기 컨테이너가 프레임 밖으로 나오지 않는지 확인한다. */
                public void run() {
                    JTextField editor = visibleEditor(panel);
                    Check.isTrue(editor != null, "frame editor is visible");
                    Rectangle clip = SwingUtilities.convertRectangle(editor.getParent().getParent(), editor.getParent().getBounds(), panel);
                    Check.isTrue(clip.x >= 40 && clip.x + clip.width <= 85, "editor clip stays within iframe");
                }
            });
            panel.setPage("about:blank");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 문서 교체와 EDT의 오버레이 제거가 끝날 때까지 기다린다.
            while ((!"about:blank".equals(panel.getPage()) || editorPresent(panel)) && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            Check.equal("about:blank", panel.getPage(), "parent document was replaced");
            Check.isTrue(!editorPresent(panel), "frame editor is removed after navigation");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Places an editor through two independently offset frame viewports.
     * 서로 다른 위치의 프레임 뷰포트 두 개를 거쳐 편집기를 배치한다.
     * @throws Exception on loading or interaction failure / 읽기 또는 상호작용 실패 시 */
    public void testNestedPdfFrameEditorPosition() throws Exception {
        TestHttpServer server = new TestHttpServer();
        final MenuBrowser panel = browser();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><style>html,body{margin:0}"
                    + "iframe{border:0;margin-left:30px;width:400px;height:350px}</style><div style='height:20px'></div>"
                    + "<iframe src='/outer'></iframe>"));
            server.routeFixed("/outer", TestHttpServer.Response.html("<!doctype html><style>html,body{margin:0}"
                    + "iframe{border:0;margin-left:20px;width:350px;height:300px}</style><div style='height:15px'></div>"
                    + "<iframe src='/child.pdf'></iframe>"));
            server.routeFixed("/child.pdf", new TestHttpServer.Response(200).bytes("application/pdf", twoPages()));
            server.start();
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 50, 400, 0xff0000);
            Rectangle control = frameControl(panel, "swp-pdf-number", 2);
            final Rectangle expected = new Rectangle(control.x + 50, control.y + 35, control.width, control.height);
            click(panel, expected);
            enterNumber(panel, "ii");
            awaitFrameColor(panel, 50, 400, 0x0000ff);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Confirms both frame offsets are reflected in the overlay. / 두 프레임의 이동량이 오버레이에 반영되었는지 확인한다. */
                public void run() {
                    JTextField editor = visibleEditor(panel);
                    Check.isTrue(editor != null, "nested frame editor is visible");
                    Rectangle actual = SwingUtilities.convertRectangle(editor.getParent(), editor.getBounds(), panel);
                    Check.isTrue(Math.abs(actual.x - expected.x) <= 1 && Math.abs(actual.y - expected.y) <= 1,
                            "editor uses nested frame offsets: " + actual + " expected " + expected);
                }
            });
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Hides and restores an editor as its frame viewport scrolls past it.
     * 프레임 뷰포트가 편집기를 지나 스크롤될 때 숨기고 다시 보인다.
     * @throws Exception on loading or interaction failure / 읽기 또는 상호작용 실패 시 */
    public void testFrameEditorTracksScroll() throws Exception {
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html>"
                    + "<style>html,body{margin:0}iframe{border:0;width:200px;height:100px}</style>"
                    + "<iframe src='/inner'></iframe>"));
            server.routeFixed("/inner", TestHttpServer.Response.html("<!doctype html><style>html,body{margin:0}"
                    + "input{display:block;width:100px}div{height:500px;background:#a0c020}</style>"
                    + "<input id='edit'><div></div>"));
            server.start();
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 0, 200, 0xa0c020);
            click(panel, frameControl(panel, "edit"));
            enterNumber(panel, "text");
            wheel(panel, 180, 80, 8);
            awaitEditorVisibility(panel, false);
            wheel(panel, 180, 80, -8);
            awaitEditorVisibility(panel, true);
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Removes a focused frame while leaving the containing document in place.
     * 포커스를 가진 프레임만 제거하고 포함 문서는 유지한다.
     * @throws Exception on loading or interaction failure / 읽기 또는 상호작용 실패 시 */
    public void testRemovingPdfFrameClosesItsEditor() throws Exception {
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        try {
            String html = "<!doctype html><style>html,body{margin:0}button{display:block;height:30px}"
                    + "iframe{border:0;width:600px;height:350px}</style>"
                    + "<button id='remove' onclick=\"var f=document.getElementById('f');f.parentNode.removeChild(f)\">Remove</button>"
                    + "<iframe id='f' src='/child.pdf'></iframe>";
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.routeFixed("/child.pdf", new TestHttpServer.Response(200).bytes("application/pdf", twoPages()));
            server.start();
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 0, 600, 0xff0000);
            Rectangle control = frameControl(panel, "swp-pdf-number");
            control.y += 30;
            click(panel, control);
            enterNumber(panel, "ii");
            awaitFrameColor(panel, 0, 600, 0x0000ff);
            click(panel, awaitBox(panel, "remove", false));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 제거된 프레임의 편집기가 EDT에서 폐기될 때까지 기다린다.
            while (editorPresent(panel) && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            Check.isTrue(!editorPresent(panel), "removing a frame removes its editor");
            Check.equal(server.url("/page"), panel.getPage(), "the containing page stays open");
            Check.equal(html, panel.getContent(), "the containing source remains unchanged");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Releases the first frame PDF's file spool after a different PDF is installed.
     * 프레임에 다른 PDF를 설치한 뒤 첫 PDF의 파일 스풀을 해제한다.
     * @throws Exception on loading or disposal failure / 읽기 또는 폐기 실패 시 */
    public void testReplacingFramePdfReleasesOriginalSpool() throws Exception {
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        try {
            String html = "<!doctype html><style>html,body{margin:0}button{display:block;height:30px}"
                    + "iframe{border:0;width:600px;height:350px}</style>"
                    + "<button id='replace' onclick=\"document.getElementById('f').src='/blue.pdf'\">Replace</button>"
                    + "<button id='remove' onclick=\"var f=document.getElementById('f');f.parentNode.removeChild(f)\">Remove</button>"
                    + "<iframe id='f' src='/large.pdf'></iframe>";
            byte[] blue = new String(twoPages(), "ISO-8859-1").replace("1 0 0 rg", "0 0 1 rg").getBytes("ISO-8859-1");
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.routeFixed("/large.pdf", new TestHttpServer.Response(200).bytes("application/pdf", largePdf()));
            server.routeFixed("/blue.pdf", new TestHttpServer.Response(200).bytes("application/pdf", blue));
            server.start();
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 0, 600, 0xff0000);
            Object controller = framePdfController(panel);
            Field sourceField = controller.getClass().getDeclaredField("source");
            sourceField.setAccessible(true);
            MediaData original = (MediaData) sourceField.get(controller);
            File spool = original.getFile();
            Check.isTrue(spool != null && spool.exists(), "large frame PDF owns a file spool");
            click(panel, awaitBox(panel, "replace", false));
            awaitFrameColor(panel, 0, 600, 0x0000ff);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 렌더 작업이 끝나고 이전 PDF가 원본 파일을 놓을 때까지 기다린다.
            while ((!original.isReleased() || spool.exists()) && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            Check.isTrue(original.isReleased(), "old frame response is released");
            Check.isTrue(!spool.exists(), "old frame response spool is deleted");
            Field engineField = controller.getClass().getDeclaredField("pdf");
            engineField.setAccessible(true);
            synchronized (controller) {
                Check.isNull(engineField.get(controller), "old PDF engine handle is closed");
            }
            Object second = framePdfController(panel);
            MediaData secondSource = (MediaData) sourceField.get(second);
            click(panel, awaitBox(panel, "remove", false));
            deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 남은 프레임을 제거한 뒤 두 번째 원본도 해제되는지 기다린다.
            while (!secondSource.isReleased() && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            Check.isTrue(secondSource.isReleased(), "removing the frame releases its current PDF");
            Check.equal(server.url("/page"), panel.getPage(), "frame replacement keeps the parent URL");
            Check.equal(html, panel.getContent(), "frame replacement keeps the parent source");
            Check.equal(Integer.valueOf(2), Integer.valueOf(panel.getHistories().size()), "frame replacement does not add parent history");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Tests the PDF toolbar download in both sandbox configurations.
     * 두 샌드박스 설정에서 PDF 도구 모음 다운로드를 시험한다.
     * @throws Exception on loading or transfer failure / 읽기 또는 전송 실패 시 */
    public void testSandboxedPdfFrameToolbarDownload() throws Exception {
        checkFrameToolbarDownload(false);
        checkFrameToolbarDownload(true);
    }

    /** Tests an attachment response in allowed and blocked sandboxed frames.
     * 다운로드를 허용하거나 차단한 샌드박스 프레임에서 첨부 응답을 시험한다.
     * @throws Exception on loading or transfer failure / 읽기 또는 전송 실패 시 */
    public void testSandboxedPdfFrameAttachment() throws Exception {
        checkFrameAttachment(false);
        checkFrameAttachment(true);
    }

    /** Saves the frame PDF from its context menu and rejects a stale menu after replacement.
     * 프레임 PDF를 컨텍스트 메뉴에서 저장하고 교체 뒤 오래된 메뉴는 거부한다.
     * @throws Exception on loading or transfer failure / 읽기 또는 전송 실패 시 */
    public void testPdfFrameContextMenuAndStaleAction() throws Exception {
        TestHttpServer server = new TestHttpServer();
        final MenuBrowser panel = browser();
        final File saved = File.createTempFile("swingwebpanel-frame-menu-", ".pdf");
        Check.isTrue(saved.delete(), "menu download target is initially absent");
        final CountDownLatch requested = new CountDownLatch(1);
        final AtomicInteger count = new AtomicInteger();
        SwingDownloadHandler downloads = new SwingDownloadHandler(panel, new ResourceFetcher(null, FetchLimits.DEFAULT, null),
                new CookieStore(), null) {
            /** Enables an offscreen transfer. / 화면 밖 전송을 활성화한다.
             * @return false to use the substituted popup / 대체 팝업을 사용하도록 false */
            protected boolean isHeadless() {
                return false;
            }

            /** Records the request and chooses its destination. / 요청을 기록하고 대상을 정한다.
             * @param request selected download / 선택한 다운로드
             * @param control transfer controller / 전송 컨트롤러
             * @return null for an offscreen transfer / 화면 밖 전송이므로 null */
            protected DownloadHandle createDownloadPopup(DownloadRequest request, DownloadControl control) {
                count.incrementAndGet();
                control.changeTarget(saved);
                requested.countDown();
                return null;
            }
        };
        try {
            byte[] original = twoPages();
            byte[] replacement = new String(original, "ISO-8859-1").replace("1 0 0 rg", "0 0 1 rg").getBytes("ISO-8859-1");
            String html = "<!doctype html><style>html,body{margin:0}button{display:block;height:30px}"
                    + "iframe{border:0;width:600px;height:350px}</style>"
                    + "<button id='replace' onclick=\"document.getElementById('f').src='/blue.pdf'\">Replace</button>"
                    + "<iframe id='f' src='/red.pdf'></iframe>";
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.routeFixed("/red.pdf", new TestHttpServer.Response(200).bytes("application/pdf", original));
            server.routeFixed("/blue.pdf", new TestHttpServer.Response(200).bytes("application/pdf", replacement));
            server.start();
            BrowserSession session = (BrowserSession) internal(panel, "session");
            session.setDownloadHandler(downloads);
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 0, 600, 0xff0000);
            Rectangle page = frameControl(panel, "swp-pdf-view");
            page.y += 30;
            checkPdfMenu(panel, page);
            final JMenuItem current = menuItem(panel.menu, "download-media");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Activates the visible frame download command. / 보이는 프레임 다운로드 명령을 실행한다. */
                public void run() {
                    current.doClick();
                }
            });
            Check.isTrue(requested.await(5, TimeUnit.SECONDS) && downloads.awaitIdle(5000), "menu download finishes");
            java.io.DataInputStream input = new java.io.DataInputStream(new FileInputStream(saved));
            try {
                byte[] actual = new byte[original.length];
                input.readFully(actual);
                Check.equal(Integer.valueOf(-1), Integer.valueOf(input.read()), "menu download has no extra bytes");
                Check.isTrue(Arrays.equals(original, actual), "menu downloads the original frame PDF");
            } finally {
                input.close();
            }
            panel.menu = null;
            checkPdfMenu(panel, page);
            final JMenuItem stale = menuItem(panel.menu, "download-media");
            click(panel, awaitBox(panel, "replace", false));
            awaitFrameColor(panel, 0, 600, 0x0000ff);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Attempts the command captured before frame navigation. / 프레임 이동 전에 잡아 둔 명령을 시도한다. */
                public void run() {
                    stale.doClick();
                }
            });
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Drains a possible download handoff. / 다운로드 인계가 있다면 처리한다. */
                public void run() {
                }
            });
            Check.equal(Integer.valueOf(0), Integer.valueOf(downloads.getActiveCount()), "stale frame menu starts no transfer");
            Check.equal(Integer.valueOf(1), Integer.valueOf(count.get()), "stale frame menu starts no download");
            Check.equal(server.url("/page"), panel.getPage(), "menu and frame navigation keep the parent URL");
            Check.equal(Integer.valueOf(2), Integer.valueOf(panel.getHistories().size()), "menu and frame navigation keep parent history");
        } finally {
            downloads.dispose();
            panel.dispose();
            server.stop();
            saved.delete();
        }
    }

    /** Follows internal and external PDF links inside a frame without navigating its parent.
     * 프레임의 PDF 내부·외부 링크를 따라가되 부모는 이동하지 않는다.
     * @throws Exception on loading or interaction failure / 읽기 또는 상호작용 실패 시 */
    public void testPdfFrameLinksStayInFrame() throws Exception {
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        try {
            String html = "<!doctype html><style>html,body{margin:0}iframe{border:0;width:600px;height:400px}</style>"
                    + "<iframe src='/child.pdf'></iframe>";
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.routeFixed("/child.pdf", new TestHttpServer.Response(200).bytes("application/pdf", twoPages()));
            server.start();
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 0, 600, 0xff0000);
            Rectangle page = frameControl(panel, "swp-pdf-view");
            click(panel, new Rectangle(page.x + 15, page.y + 15, 1, 1));
            awaitFrameColor(panel, 0, 600, 0x0000ff);
            click(panel, frameAction(panel, "previous"));
            awaitFrameColor(panel, 0, 600, 0xff0000);
            page = frameControl(panel, "swp-pdf-view");
            click(panel, new Rectangle(page.x + 90, page.y + 22, 1, 1));
            Object frame = frameAt(panel, 1);
            Field content = frame.getClass().getDeclaredField("content");
            content.setAccessible(true);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 외부 주석의 about:blank 이동이 해당 프레임에서 확정될 때까지 기다린다.
            while (!"about:blank".equals(((org.duckdns.hjow.swingwebpanel.core.PageSnapshot) content.get(frame)).getUrl())
                    && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            Check.equal("about:blank", ((org.duckdns.hjow.swingwebpanel.core.PageSnapshot) content.get(frame)).getUrl(),
                    "external PDF link navigates the frame");
            Check.equal(server.url("/page"), panel.getPage(), "PDF links leave the parent URL unchanged");
            Check.equal(html, panel.getContent(), "PDF links leave the parent source unchanged");
            Check.equal(Integer.valueOf(2), Integer.valueOf(panel.getHistories().size()), "PDF links leave parent history unchanged");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Finds a named command in an assembled menu. / 완성된 메뉴에서 이름이 지정된 명령을 찾는다.
     * @param menu assembled menu / 완성된 메뉴
     * @param name command name / 명령 이름
     * @return matching item / 일치하는 항목 */
    private static JMenuItem menuItem(JPopupMenu menu, String name) {
        // 이름으로 명령을 찾아 표시 언어와 무관하게 선택한다.
        for (Component item : menu.getComponents()) {
            if (item instanceof JMenuItem && name.equals(item.getName())) {
                return (JMenuItem) item;
            }
        }
        throw new AssertionError("missing menu item " + name);
    }

    /** Checks that an attachment does not replace the PDF frame. / 첨부 응답이 PDF 프레임을 교체하지 않는지 확인한다.
     * @param allowed true if the sandbox permits downloads / 샌드박스가 다운로드를 허용하면 true
     * @throws Exception on loading or transfer failure / 읽기 또는 전송 실패 시 */
    private static void checkFrameAttachment(boolean allowed) throws Exception {
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        final File saved = File.createTempFile("swingwebpanel-frame-attachment-", ".pdf");
        Check.isTrue(saved.delete(), "attachment target is initially absent");
        final CountDownLatch requested = new CountDownLatch(1);
        SwingDownloadHandler downloads = new SwingDownloadHandler(panel, new ResourceFetcher(null, FetchLimits.DEFAULT, null),
                new CookieStore(), null) {
            /** Enables the offscreen transfer. / 화면 밖 전송을 활성화한다.
             * @return false for the test popup / 시험 팝업을 위해 false */
            protected boolean isHeadless() {
                return false;
            }

            /** Records the download and selects the test destination. / 다운로드를 기록하고 시험 대상을 선택한다.
             * @param request selected download / 선택한 다운로드
             * @param control transfer controller / 전송 컨트롤러
             * @return null for an offscreen transfer / 화면 밖 전송이므로 null */
            protected DownloadHandle createDownloadPopup(DownloadRequest request, DownloadControl control) {
                control.changeTarget(saved);
                requested.countDown();
                return null;
            }
        };
        try {
            byte[] attachment = twoPages();
            String html = "<!doctype html><style>html,body{margin:0}button{display:block;height:30px}"
                    + "iframe{border:0;width:600px;height:350px}</style>"
                    + "<button id='go' onclick=\"document.getElementById('f').src='/attachment.pdf'\">Go</button>"
                    + "<iframe id='f' sandbox='" + (allowed ? "allow-downloads" : "") + "' src='/view.pdf'></iframe>";
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.routeFixed("/view.pdf", new TestHttpServer.Response(200).bytes("application/pdf", twoPages()));
            server.routeFixed("/attachment.pdf", new TestHttpServer.Response(200).bytes("application/pdf", attachment)
                    .header("Content-Disposition", "attachment; filename=copy.pdf"));
            server.start();
            BrowserSession session = (BrowserSession) internal(panel, "session");
            session.setDownloadHandler(downloads);
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 0, 600, 0xff0000);
            Object originalController = framePdfController(panel);
            click(panel, awaitBox(panel, "go", false));
            Object frame = frameAt(panel, 1);
            Field settledField = frame.getClass().getDeclaredField("settled");
            settledField.setAccessible(true);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 첨부 응답의 프레임 이동과 다운로드 판정이 완료될 때까지 기다린다.
            while ((server.count("/attachment.pdf") == 0 || !settledField.getBoolean(frame)) && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            Check.isTrue(server.count("/attachment.pdf") > 0 && settledField.getBoolean(frame), "attachment navigation settles");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Drains any queued download handoff. / 예약된 다운로드 인계를 처리한다. */
                public void run() {
                }
            });
            if (allowed) {
                Check.isTrue(requested.await(5, TimeUnit.SECONDS), "allowed attachment starts download");
                Check.isTrue(downloads.awaitIdle(5000), "attachment download finishes");
                byte[] actual = new byte[attachment.length];
                java.io.DataInputStream input = new java.io.DataInputStream(new FileInputStream(saved));
                try {
                    input.readFully(actual);
                    Check.equal(Integer.valueOf(-1), Integer.valueOf(input.read()), "attachment has no extra bytes");
                } finally {
                    input.close();
                }
                Check.isTrue(Arrays.equals(attachment, actual), "downloaded attachment bytes match");
            } else {
                Check.equal(Integer.valueOf(0), Integer.valueOf(downloads.getActiveCount()), "sandbox starts no attachment transfer");
                Check.equal(Long.valueOf(1), Long.valueOf(requested.getCount()), "sandbox blocks attachment download");
                Check.isTrue(!saved.exists(), "blocked attachment creates no file");
            }
            Check.isTrue(originalController == framePdfController(panel), "attachment keeps the existing PDF frame");
            awaitFrameColor(panel, 0, 600, 0xff0000);
            Check.equal(server.url("/page"), panel.getPage(), "attachment keeps the parent URL");
            Check.equal(html, panel.getContent(), "attachment keeps the parent source");
            Check.equal(Integer.valueOf(2), Integer.valueOf(panel.getHistories().size()), "attachment keeps parent history");
        } finally {
            downloads.dispose();
            panel.dispose();
            server.stop();
            saved.delete();
        }
    }

    /** Checks one sandbox policy against the exact displayed response. / 표시한 정확한 응답으로 샌드박스 정책 하나를 확인한다.
     * @param allowed true if the sandbox allows downloads / 샌드박스가 다운로드를 허용하면 true
     * @throws Exception on loading or transfer failure / 읽기 또는 전송 실패 시 */
    private static void checkFrameToolbarDownload(boolean allowed) throws Exception {
        TestHttpServer server = new TestHttpServer();
        MenuBrowser panel = browser();
        final File saved = File.createTempFile("swingwebpanel-frame-pdf-", ".pdf");
        Check.isTrue(saved.delete(), "download target is initially absent");
        final CountDownLatch requested = new CountDownLatch(1);
        SwingDownloadHandler downloads = new SwingDownloadHandler(panel, new ResourceFetcher(null, FetchLimits.DEFAULT, null),
                new CookieStore(), null) {
            /** Enables the transfer in headless tests. / 헤드리스 시험에서 전송을 활성화한다.
             * @return false for a substituted popup / 대체 팝업을 사용하도록 false */
            protected boolean isHeadless() {
                return false;
            }

            /** Captures the popup and chooses an isolated destination. / 팝업을 기록하고 독립된 대상을 고른다.
             * @param request selected download / 선택한 다운로드
             * @param control transfer controller / 전송 컨트롤러
             * @return null for an offscreen transfer / 화면 밖 전송이므로 null */
            protected DownloadHandle createDownloadPopup(DownloadRequest request, DownloadControl control) {
                control.changeTarget(saved);
                requested.countDown();
                return null;
            }
        };
        try {
            byte[] original = twoPages();
            String html = "<!doctype html><style>html,body{margin:0}iframe{border:0;width:600px;height:400px}</style>"
                    + "<iframe sandbox='" + (allowed ? "allow-downloads" : "") + "' src='/child.pdf'></iframe>";
            server.routeFixed("/page", TestHttpServer.Response.html(html));
            server.routeFixed("/child.pdf", new TestHttpServer.Response(200).bytes("application/pdf", original));
            server.start();
            BrowserSession session = (BrowserSession) internal(panel, "session");
            session.setDownloadHandler(downloads);
            panel.setPage(server.url("/page"));
            awaitFrameColor(panel, 0, 600, 0xff0000);
            server.routeFixed("/child.pdf", new TestHttpServer.Response(200).bytes("application/pdf", new byte[] { 1, 2, 3 }));
            click(panel, frameAction(panel, "save"));
            final CountDownLatch processed = new CountDownLatch(1);
            Check.isTrue(session.submitDocumentTask(new Runnable() {
                /** Signals after the document queue handled the click. / 문서 큐가 클릭을 처리한 뒤 알린다. */
                public void run() {
                    processed.countDown();
                }
            }), "document queue accepts a barrier");
            Check.isTrue(processed.await(5, TimeUnit.SECONDS), "frame click is processed");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Drains the earlier download handoff on the EDT. / 앞서 예약된 EDT 다운로드 인계를 처리한다. */
                public void run() {
                }
            });
            if (allowed) {
                Check.isTrue(requested.await(5, TimeUnit.SECONDS), "allowed frame starts download");
                Check.isTrue(downloads.awaitIdle(5000), "frame download finishes");
                byte[] actual = new byte[original.length];
                java.io.DataInputStream input = new java.io.DataInputStream(new FileInputStream(saved));
                try {
                    input.readFully(actual);
                    Check.equal(Integer.valueOf(-1), Integer.valueOf(input.read()), "no bytes follow the original response");
                } finally {
                    input.close();
                }
                Check.isTrue(Arrays.equals(original, actual), "frame download saves the displayed response");
            } else {
                Check.equal(Long.valueOf(1), Long.valueOf(requested.getCount()), "sandbox blocks the download popup");
                Check.isTrue(!saved.exists(), "blocked download creates no output");
            }
            Check.equal(server.url("/page"), panel.getPage(), "download keeps the parent URL");
            Check.equal(html, panel.getContent(), "download keeps the parent source");
            Check.equal(Integer.valueOf(2), Integer.valueOf(panel.getHistories().size()), "download keeps parent history");
        } finally {
            downloads.dispose();
            panel.dispose();
            server.stop();
            saved.delete();
        }
    }

    /** Builds a valid PDF containing an unreferenced large stream. / 참조되지 않는 큰 스트림을 담은 유효한 PDF를 만든다.
     * @return PDF larger than the in-memory response limit / 메모리 응답 한도를 넘는 PDF
     * @throws IOException on fixture construction failure / 시험 자료 생성 실패 시 */
    private static byte[] largePdf() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /MediaBox [0 0 100 120] /Count 1 /Kids [3 0 R] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R >>");
        int red = pdf.streamObject(4, "", "1 0 0 rg 0 0 100 120 re f".getBytes("US-ASCII"));
        int padding = pdf.streamObject(5, "", new byte[MediaSpool.MEMORY_LIMIT + 1]);
        return PdfPageContentTest.complete(pdf, root, pages, page, red, padding);
    }

    /** Reads the currently displayed frame PDF controller. / 현재 표시된 프레임 PDF 컨트롤러를 읽는다.
     * @param panel containing browser / 포함 브라우저
     * @return PDF controller / PDF 컨트롤러
     * @throws Exception on reflection failure / 리플렉션 실패 시 */
    private static Object framePdfController(SwingWebPanel panel) throws Exception {
        Object frame = frameAt(panel, 1);
        Field pageField = frame.getClass().getDeclaredField("page");
        pageField.setAccessible(true);
        HtmlPageDocument page = (HtmlPageDocument) pageField.get(frame);
        Method pdf = HtmlPageDocument.class.getDeclaredMethod("pdf");
        pdf.setAccessible(true);
        return pdf.invoke(page);
    }

    /** Sends a wheel event through the page component. / 페이지 컴포넌트에 휠 이벤트를 보낸다.
     * @param panel browser / 브라우저
     * @param x component x / 컴포넌트 x
     * @param y component y / 컴포넌트 y
     * @param units wheel rotation / 휠 회전량
     * @throws Exception on EDT failure / EDT 실패 시 */
    private static void wheel(final SwingWebPanel panel, final int x, final int y, final int units) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Dispatches the wheel gesture. / 휠 조작을 전달한다. */
            public void run() {
                panel.dispatchEvent(new java.awt.event.MouseWheelEvent(panel, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0,
                        x, y, 0, false, java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, units));
            }
        });
    }

    /** Waits for a frame editor's visibility. / 프레임 편집기의 표시 상태를 기다린다.
     * @param panel browser / 브라우저
     * @param expected expected visibility / 예상 표시 상태
     * @throws Exception on timeout or EDT failure / 시간 초과 또는 EDT 실패 시 */
    private static void awaitEditorVisibility(final SwingWebPanel panel, boolean expected) throws Exception {
        final boolean[] shown = new boolean[1];
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        // 스크롤 뒤 게시되는 새 프레임 배치를 기다린다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Samples the component visibility. / 컴포넌트의 표시 상태를 읽는다. */
                public void run() {
                    shown[0] = visibleEditor(panel) != null;
                }
            });
            if (shown[0] == expected) {
                return;
            }
            Thread.sleep(15);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("frame editor visibility expected " + expected + " but was " + shown[0]);
    }

    /** Checks for an editor, including hidden ones, on the EDT. / EDT에서 숨겨진 편집기를 포함해 있는지 확인한다.
     * @param panel containing browser / 포함 브라우저
     * @return true when an editor remains / 편집기가 남아 있으면 true
     * @throws Exception on EDT failure / EDT 실패 시 */
    private static boolean editorPresent(final SwingWebPanel panel) throws Exception {
        final boolean[] result = new boolean[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Reads the component tree on the EDT. / EDT에서 컴포넌트 트리를 읽는다. */
            public void run() {
                result[0] = containsEditor(panel);
            }
        });
        return result[0];
    }

    /** Searches a component subtree even when it is hidden. / 숨겨진 경우에도 컴포넌트 하위 트리를 찾는다.
     * @param component subtree root / 하위 트리 루트
     * @return true if a text field exists / 텍스트 필드가 있으면 true */
    private static boolean containsEditor(Component component) {
        if (component instanceof JTextField) {
            return true;
        }
        if (component instanceof Container) {
            // 자식 컨테이너 안에 남은 편집기도 검사한다.
            for (Component child : ((Container) component).getComponents()) {
                if (containsEditor(child)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Finds a generated control in the first frame's published layout. / 첫 프레임의 게시된 배치에서 생성 컨트롤을 찾는다.
     * @param panel containing browser / 포함 브라우저
     * @param id generated element ID / 생성 요소 ID
     * @return control bounds in the zero-origin frame / 원점이 0인 프레임의 컨트롤 영역
     * @throws Exception on missing layout or reflection failure / 배치가 없거나 리플렉션이 실패할 때 */
    private static Rectangle frameControl(SwingWebPanel panel, String id) throws Exception {
        return frameControl(panel, id, 1);
    }

    /** Finds a control in a chain of first-child frames. / 첫 자식 프레임의 연쇄에서 컨트롤을 찾는다.
     * @param panel containing browser / 포함 브라우저
     * @param id generated element ID / 생성 요소 ID
     * @param depth number of nested frames / 중첩 프레임 수
     * @return control bounds in its frame / 해당 프레임의 컨트롤 영역
     * @throws Exception on missing layout or reflection failure / 배치가 없거나 리플렉션이 실패할 때 */
    private static Rectangle frameControl(SwingWebPanel panel, String id, int depth) throws Exception {
        return frameElement(panel, id, depth, false);
    }

    /** Finds a PDF toolbar action in the first frame. / 첫 프레임에서 PDF 도구 모음 동작을 찾는다.
     * @param panel containing browser / 포함 브라우저
     * @param action action identifier / 동작 식별자
     * @return control bounds in its frame / 해당 프레임의 컨트롤 영역
     * @throws Exception on missing layout or reflection failure / 배치가 없거나 리플렉션이 실패할 때 */
    private static Rectangle frameAction(SwingWebPanel panel, String action) throws Exception {
        return frameElement(panel, action, 1, true);
    }

    /** Finds an element in a rendered frame. / 렌더링된 프레임의 요소를 찾는다.
     * @param panel containing browser / 포함 브라우저
     * @param name element ID or action / 요소 ID 또는 동작
     * @param depth frame nesting depth / 프레임 중첩 깊이
     * @param action true to query an action / 동작으로 조회하려면 true
     * @return bounds in the frame / 프레임 안의 영역
     * @throws Exception on missing layout or reflection failure / 배치가 없거나 리플렉션이 실패할 때 */
    private static Rectangle frameElement(SwingWebPanel panel, String name, int depth, boolean action) throws Exception {
        Object frame = frameAt(panel, depth);
        Field pageField = frame.getClass().getDeclaredField("page");
        pageField.setAccessible(true);
        HtmlPageDocument page = (HtmlPageDocument) pageField.get(frame);
        Field renderedField = frame.getClass().getDeclaredField("lastRendered");
        renderedField.setAccessible(true);
        RenderedPage rendered = (RenderedPage) renderedField.get(frame);
        Element element = action ? page.getDocument().querySelector("[data-swp-pdf-action='" + name + "']")
                : page.getDocument().getElementById(name);
        List<LayoutBox> boxes = rendered.getLayout().getBoxes(element);
        Check.isTrue(!boxes.isEmpty(), "frame control is laid out: " + name);
        LayoutBox box = boxes.get(0);
        return new Rectangle((int) box.getContentX(), (int) box.getContentY(), (int) box.getContentWidth(), (int) box.getContentHeight());
    }

    /** Reads a context in a chain of first-child frames. / 첫 자식 프레임 연쇄에서 문맥을 읽는다.
     * @param panel containing browser / 포함 브라우저
     * @param depth number of nested frames / 중첩 프레임 수
     * @return the requested context / 요청한 문맥
     * @throws Exception on reflection failure / 리플렉션 실패 시 */
    private static Object frameAt(SwingWebPanel panel, int depth) throws Exception {
        BrowserSession session = (BrowserSession) internal(panel, "session");
        HtmlPageDocument page = (HtmlPageDocument) session.getSnapshot().getDocument();
        Method frames = HtmlPageDocument.class.getDeclaredMethod("frames");
        frames.setAccessible(true);
        Object frame = null;
        // 각 문서에서 첫 프레임과 그 문서를 차례로 따라간다.
        for (int i = 0; i < depth; i++) {
            Object set = frames.invoke(page);
            Field contexts = set.getClass().getDeclaredField("contexts");
            contexts.setAccessible(true);
            frame = ((List<?>) contexts.get(set)).get(0);
            Field pageField = frame.getClass().getDeclaredField("page");
            pageField.setAccessible(true);
            page = (HtmlPageDocument) pageField.get(frame);
        }
        return frame;
    }

    /** Waits for the PDF color inside one frame's clipped area. / 프레임 클립 영역에서 PDF 색상이 나타나기를 기다린다.
     * @param panel browser to paint / 그릴 브라우저
     * @param left inclusive left edge / 포함하는 왼쪽 경계
     * @param right exclusive right edge / 제외하는 오른쪽 경계
     * @param color expected RGB / 예상 RGB
     * @throws Exception on timeout or EDT failure / 시간 초과 또는 EDT 실패 시 */
    private static void awaitFrameColor(final SwingWebPanel panel, final int left, final int right, final int color) throws Exception {
        final boolean[] found = new boolean[1];
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        // 비동기 PDF 렌더링 결과가 해당 프레임에 표시될 때까지 기다린다.
        while (!found[0] && System.nanoTime() < deadline) {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Samples the actual component paint. / 실제 컴포넌트 페인트를 표본으로 검사한다. */
                public void run() {
                    BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
                    Graphics2D graphics = image.createGraphics();
                    try {
                        panel.paint(graphics);
                    } finally {
                        graphics.dispose();
                    }
                    // 지정한 프레임 영역에서 예상 단색 페이지를 찾는다.
                    for (int y = 0; y < image.getHeight() && !found[0]; y += 5) {
                        for (int x = left; x < right; x += 5) {
                            if ((image.getRGB(x, y) & 0xffffff) == color) {
                                found[0] = true;
                                break;
                            }
                        }
                    }
                    image.flush();
                }
            });
            if (!found[0]) {
                Thread.sleep(15);
            }
        }
        Check.isTrue(found[0], "frame paints PDF color " + Integer.toHexString(color));
    }

    /** Visits a PDF with scripts disabled and uses its generated controls and links.
     * 스크립트를 끈 브라우저에서 PDF를 열고 생성 컨트롤과 링크를 사용한다.
     * @throws Exception on navigation, input or rendering failure / 탐색, 입력 또는 렌더링 실패 시 */
    public void testClickEditZoomAndFollowPdfLinks() throws Exception {
        File file = localPdf(twoPages());
        final SwingWebPanel panel = browser();
        try {
            panel.setJavascriptEnabled(false);
            panel.setPage(file.toURI().toASCIIString());
            Rectangle page = awaitPage(panel, 100, 0xff0000);
            Check.isTrue(panel.getContent().indexOf("swp-pdf-number") >= 0, "getContent returns the HTML scaffold");
            click(panel, awaitBox(panel, "next", true));
            awaitPage(panel, 100, 0x0000ff);
            click(panel, awaitBox(panel, "swp-pdf-number", false));
            enterNumber(panel, "i");
            page = awaitPage(panel, 100, 0xff0000);
            click(panel, new Rectangle(page.x + 15, page.y + 15, 1, 1));
            awaitPage(panel, 150, 0x0000ff);
            click(panel, awaitBox(panel, "larger", true));
            awaitPage(panel, 188, 0x0000ff);
            click(panel, awaitBox(panel, "previous", true));
            page = awaitPage(panel, 188, 0xff0000);
            Check.equal(Integer.valueOf(2), Integer.valueOf(panel.getHistories().size()), "PDF actions keep the navigation history unchanged");
            final CountDownLatch notified = new CountDownLatch(1);
            panel.addHyperlinkListener(new HyperlinkListener() {
                /** Records the normal Swing hyperlink notification. / 정상 Swing 하이퍼링크 통지를 기록한다.
                 * @param event delivered event / 전달된 이벤트 */
                public void hyperlinkUpdate(HyperlinkEvent event) {
                    if (event.getEventType() == HyperlinkEvent.EventType.ACTIVATED && "about:blank".equals(event.getDescription())) {
                        notified.countDown();
                    }
                }
            });
            click(panel, new Rectangle(page.x + 110, page.y + 29, 1, 1));
            Check.isTrue(notified.await(5, TimeUnit.SECONDS), "PDF external URI publishes an ordinary Swing hyperlink");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 외부 링크의 기본 이동이 현재 PDF를 교체할 때까지 기다린다.
            while (!"about:blank".equals(panel.getPage()) && System.nanoTime() < deadline) {
                Thread.sleep(15);
            }
            Check.equal("about:blank", panel.getPage(), "PDF external URI follows the navigation policy");
        } finally {
            panel.dispose();
            file.delete();
        }
    }

    /** Unlocks an encrypted document through the generated password field. / 생성 암호 필드로 암호화 문서의 잠금을 푼다.
     * @throws Exception on navigation, input or rendering failure / 탐색, 입력 또는 렌더링 실패 시 */
    public void testEncryptedPdfPasswordEditor() throws Exception {
        File file = localPdf(PdfRc4SecurityTest.fixture(3));
        SwingWebPanel panel = browser();
        try {
            panel.setPage(file.toURI().toASCIIString());
            click(panel, awaitBox(panel, "swp-pdf-password", false));
            enterNumber(panel, "owner-R3");
            awaitPage(panel, 144, 0xffffff);
            Check.equal(null, box(panel, "swp-pdf-password", false), "password panel leaves the layout after unlocking");
        } finally {
            panel.dispose();
            file.delete();
        }
    }

    /** Saves the response used to draw the PDF after its URL points to different bytes.
     * URL이 다른 바이트를 가리키게 된 뒤에도 화면을 그린 응답을 저장한다.
     * @throws Exception on navigation, input or download failure / 탐색·입력·다운로드 실패 시 */
    public void testToolbarDownloadsOriginalResponse() throws Exception {
        byte[] original = twoPages();
        File file = localPdf(original);
        final File saved = File.createTempFile("swingwebpanel-pdf-save-", ".pdf");
        Check.isTrue(saved.delete(), "download target is initially absent");
        MenuBrowser panel = browser();
        final CountDownLatch requested = new CountDownLatch(1);
        SwingDownloadHandler downloads = new SwingDownloadHandler(panel, new ResourceFetcher(null, FetchLimits.DEFAULT, null),
                new CookieStore(), null) {
            /** Enables direct download transfer in the headless test. / 헤드리스 시험에서도 다운로드 전송을 실행한다.
             * @return false to use the substituted popup / 대체 팝업을 사용하도록 false */
            protected boolean isHeadless() {
                return false;
            }

            /** Assigns a unique destination and omits the graphical popup. / 고유한 대상을 지정하고 그래픽 팝업을 생략한다.
             * @param request selected download / 선택한 다운로드
             * @param control transfer controller / 전송 컨트롤러
             * @return null since the test uses the transfer directly / 전송을 직접 사용하므로 null */
            protected DownloadHandle createDownloadPopup(DownloadRequest request, DownloadControl control) {
                control.changeTarget(saved);
                requested.countDown();
                return null;
            }
        };
        try {
            ((BrowserSession) internal(panel, "session")).setDownloadHandler(downloads);
            panel.setPage(file.toURI().toASCIIString());
            Rectangle page = awaitPage(panel, 100, 0xff0000);
            checkPdfMenu(panel, page);
            FileOutputStream replaced = new FileOutputStream(file);
            try {
                replaced.write("the underlying URL changed".getBytes("US-ASCII"));
            } finally {
                replaced.close();
            }
            click(panel, awaitBox(panel, "save", true));
            Check.isTrue(requested.await(5, TimeUnit.SECONDS), "PDF toolbar starts the shared download worker");
            Check.isTrue(downloads.awaitIdle(5000), "download worker finishes");
            Check.equal(Long.valueOf(original.length), Long.valueOf(saved.length()), "download length matches displayed PDF");
            FileInputStream input = new FileInputStream(saved);
            try {
                byte[] actual = new byte[original.length];
                new java.io.DataInputStream(input).readFully(actual);
                Check.isTrue(Arrays.equals(original, actual), "download saves the original response bytes");
            } finally {
                input.close();
            }
            Check.equal(Integer.valueOf(2), Integer.valueOf(panel.getHistories().size()), "PDF save keeps the history");
        } finally {
            downloads.dispose();
            panel.dispose();
            file.delete();
            saved.delete();
        }
    }

    /** Captures the offscreen context menu for command assertions. / 명령 검사를 위해 오프스크린 컨텍스트 메뉴를 보관한다. */
    private static final class MenuBrowser extends SwingWebPanel {
        /** Stable serialization identifier. / 안정된 직렬화 식별자. */
        private static final long serialVersionUID = 1L;
        /** Popup to which browser commands are appended on the EDT. / EDT에서 브라우저 명령을 추가할 팝업. */
        private volatile JPopupMenu menu;
        /** Opened popup retained for offscreen interaction. / 화면 밖 상호작용을 위해 보관한 팝업. */
        private volatile SwingWebPanel popup;

        /** Makes a browser with an inspectable popup. / 검사 가능한 팝업을 쓰는 브라우저를 만든다. */
        MenuBrowser() {
        }

        /** Permits a popup without creating an actual window. / 실제 창을 만들지 않고 팝업을 허용한다.
         * @return true to allow the test popup / 시험 팝업을 허용하도록 true */
        protected boolean canOpenPopupWindows() {
            return true;
        }

        /** Retains the created popup for painting and input. / 페인트와 입력을 위해 만든 팝업을 보관한다.
         * @param request opened window request / 열린 창 요청 */
        protected void openPopupWindow(WindowRequest request) {
            SwingWebPanel opened = request.getPanel();
            opened.setSize(660, 430);
            popup = opened;
        }

        /** Supplies an empty popup for the browser's default actions. / 브라우저 기본 동작을 담을 빈 팝업을 만든다.
         * @param author author-supplied menu / 작성자가 제공한 메뉴
         * @param x pointer x / 포인터 x
         * @param y pointer y / 포인터 y
         * @return popup available to the browser / 브라우저에 제공할 팝업 */
        protected JPopupMenu createContextMenu(JPopupMenu author, int x, int y) {
            menu = new JPopupMenu();
            return menu;
        }
    }

    /** Asserts the PDF commands available from a Swing right-click. / Swing 우클릭에서 제공하는 PDF 명령을 확인한다.
     * @param panel inspected browser / 검사할 브라우저
     * @param page PDF canvas bounds / PDF 캔버스 영역
     * @throws Exception if the menu is missing or the EDT fails / 메뉴가 없거나 EDT에서 실패했을 때 */
    private static void checkPdfMenu(final MenuBrowser panel, final Rectangle page) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Sends the context menu trigger through the ordinary mouse listener. / 일반 마우스 리스너로 컨텍스트 메뉴 트리거를 전달한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0,
                        page.x + 20, page.y + 20, 1, true, MouseEvent.BUTTON3));
            }
        });
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        // 문서 큐가 컨텍스트 메뉴를 만들어 EDT에 전달할 때까지 기다린다.
        while (panel.menu == null && System.nanoTime() < deadline) {
            Thread.sleep(15);
        }
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Checks both default PDF commands in the assembled popup. / 완성한 팝업에서 기본 PDF 명령 두 가지를 확인한다. */
            public void run() {
                Check.isTrue(panel.menu != null, "the PDF canvas opens the ordinary browser menu");
                boolean save = false;
                boolean print = false;
                // 명령의 표시 이름은 언어에 따라 바뀌므로 컴포넌트 이름을 확인한다.
                for (Component item : panel.menu.getComponents()) {
                    save |= "download-media".equals(item.getName());
                    print |= "print-pdf".equals(item.getName());
                }
                Check.isTrue(save && print, "PDF context menu provides Download and Print");
            }
        });
    }

    /** Keeps the original geometry and the PDF source alive during an accepted print job.
     * 접수한 인쇄 작업 동안 원 기하와 PDF 원본을 유지한다.
     * @throws Exception on navigation or print failure / 탐색 또는 인쇄 실패 시 */
    public void testPdfPrintRetainsSourceAcrossNavigation() throws Exception {
        File file = localPdf(PdfViewerOutputTest.rotated());
        SwingWebPanel panel = browser();
        PdfViewerOutputTest.FakePrintJob job = new PdfViewerOutputTest.FakePrintJob();
        try {
            panel.setPage(file.toURI().toASCIIString());
            awaitBox(panel, "swp-pdf-view", false);
            Check.isTrue(panel.printPdf(job, null, true), "host printer job is accepted for the PDF");
            Check.isTrue(job.started.await(5, TimeUnit.SECONDS), "PDF print reaches the printer worker");
            panel.dispose();
            job.go.countDown();
            Check.isTrue(job.done.await(5, TimeUnit.SECONDS), "PDF print finishes after browser disposal");
            Check.isNull(job.failure, "PDF source is retained through the print job");
            Check.isTrue(job.dialogOnEdt && job.renderOffEdt, "native dialog and printer rendering use the correct threads");
            Check.near(400, job.format.getWidth(), 0, "original rotated paper width");
            Check.near(200, job.format.getHeight(), 0, "original rotated paper height");
            Check.equal(Integer.valueOf(0xffff0000), Integer.valueOf(job.printed.getRGB(56, 30)), "PDF print annotation pixel");
        } finally {
            job.go.countDown();
            panel.dispose();
            job.printed.flush();
            file.delete();
        }
    }

    /** Creates the live browser on Swing's event dispatch thread. / Swing 이벤트 스레드에서 브라우저를 만든다.
     * @return browser using the real PDF provider / 실제 PDF 공급자를 사용하는 브라우저
     * @throws Exception on initialization failure / 초기화 실패 시 */
    private static MenuBrowser browser() throws Exception {
        final MenuBrowser[] result = new MenuBrowser[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Builds and sizes the browser. / 브라우저를 만들고 크기를 정한다. */
            public void run() {
                MenuBrowser panel = new MenuBrowser();
                panel.setSize(660, 430);
                panel.setPdfModuleEnabled(true);
                result[0] = panel;
            }
        });
        return result[0];
    }

    /** Creates an isolated local input. / 독립된 로컬 입력을 만든다.
     * @param bytes original PDF bytes / 원본 PDF 바이트
     * @return the completed PDF file / 완성한 PDF 파일
     * @throws IOException on write failure / 쓰기 실패 시 */
    private static File localPdf(byte[] bytes) throws IOException {
        File file = File.createTempFile("swingwebpanel-pdf-browser-", ".pdf");
        FileOutputStream output = new FileOutputStream(file);
        try {
            output.write(bytes);
        } finally {
            output.close();
        }
        return file;
    }

    /** Builds two pages with different colors, Roman labels and link targets. / 다른 색, 로마 숫자와 링크 목적지를 담은 두 쪽을 만든다.
     * @return complete PDF / 완성 PDF
     * @throws IOException on fixture output failure / 시험 자료 출력 실패 시 */
    private static byte[] twoPages() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R /PageLabels << /Nums [0 << /S /r >>] >> >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /MediaBox [0 0 100 120] /Count 2 /Kids [3 0 R 4 0 R] >>");
        int first = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 5 0 R /Annots [7 0 R 8 0 R] >>");
        int second = pdf.object(4, 0, "<< /Type /Page /Parent 2 0 R /Contents 6 0 R >>");
        int red = pdf.streamObject(5, "", "1 0 0 rg 0 0 100 120 re f".getBytes("US-ASCII"));
        int blue = pdf.streamObject(6, "", "0 0 1 rg 0 0 100 120 re f".getBytes("US-ASCII"));
        int internal = pdf.object(7, 0, "<< /Subtype /Link /Rect [10 95 30 115] /Dest [4 0 R /XYZ 0 120 1.5] >>");
        int external = pdf.object(8, 0, "<< /Subtype /Link /Rect [50 95 75 115] /A << /S /URI /URI (about:blank) >> >>");
        return PdfPageContentTest.complete(pdf, root, pages, first, second, red, blue, internal, external);
    }

    /** Reads an internal browser object for layout coordinate assertions. / 배치 좌표 검증을 위해 내부 브라우저 객체를 읽는다.
     * @param panel inspected browser / 검사할 브라우저
     * @param name internal field / 내부 필드
     * @return field value / 필드 값
     * @throws Exception on reflection failure / 리플렉션 실패 시 */
    private static Object internal(SwingWebPanel panel, String name) throws Exception {
        Field field = SwingWebPanel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(panel);
    }

    /** Reads the last published bounds of a generated control. / 생성 컨트롤의 마지막 게시 영역을 읽는다.
     * @param panel browser under test / 시험 브라우저
     * @param name ID or action / ID 또는 동작
     * @param action true to look for an action / 동작을 찾으려면 true
     * @return bounds or null during layout / 영역 또는 배치 중에는 null
     * @throws Exception on lookup failure / 조회 실패 시 */
    private static Rectangle box(SwingWebPanel panel, String name, boolean action) throws Exception {
        BrowserSession session = (BrowserSession) internal(panel, "session");
        PageView view = (PageView) internal(panel, "view");
        RenderedPage rendered = view.getRenderedPage();
        if (rendered == null || !(session.getSnapshot().getDocument() instanceof HtmlPageDocument)) {
            return null;
        }
        Document doc = ((HtmlPageDocument) session.getSnapshot().getDocument()).getDocument();
        if (doc == null) {
            return null;
        }
        Element element = action ? doc.querySelector("[data-swp-pdf-action='" + name + "']") : doc.getElementById(name);
        List<LayoutBox> boxes = element == null ? null : rendered.getLayout().getBoxes(element);
        if (boxes == null || boxes.isEmpty()) {
            return null;
        }
        LayoutBox box = boxes.get(0);
        return new Rectangle((int) box.getContentX(), (int) box.getContentY(), (int) Math.round(box.getContentWidth()),
                (int) Math.round(box.getContentHeight()));
    }

    /** Waits for a generated control's geometry. / 생성 컨트롤의 기하를 기다린다.
     * @param panel browser under test / 시험 브라우저
     * @param name ID or action / ID 또는 동작
     * @param action true to look for an action / 동작을 찾으려면 true
     * @return bounds / 영역
     * @throws Exception on lookup failure / 조회 실패 시 */
    private static Rectangle awaitBox(SwingWebPanel panel, String name, boolean action) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        Rectangle result;
        // 컨트롤이 포함된 배치가 게시될 때까지 기다린다.
        while ((result = box(panel, name, action)) == null && System.nanoTime() < deadline) {
            Thread.sleep(15);
        }
        Check.isTrue(result != null, "generated control is laid out: " + name);
        return result;
    }

    /** Checks the canvas extent and a painted interior pixel. / 캔버스 크기와 그린 내부 화소를 검사한다.
     * @param panel browser under test / 시험 브라우저
     * @param width expected raster display width / 예상 래스터 표시 너비
     * @param rgb expected interior RGB / 예상 내부 RGB
     * @return current page bounds / 현재 쪽 영역
     * @throws Exception on rendering timeout / 렌더링 시간 초과 시 */
    private static Rectangle awaitPage(final SwingWebPanel panel, int width, int rgb) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        final int[] actual = new int[1];
        Rectangle last = null;
        // 실제 Swing 페인트 결과에 새 쪽의 색과 크기가 함께 나올 때까지 반복한다.
        while (System.nanoTime() < deadline) {
            final Rectangle page = box(panel, "swp-pdf-view", false);
            last = page;
            if (page != null && page.width == width) {
                SwingUtilities.invokeAndWait(new Runnable() {
                    /** Samples the page interior through the component paint path. / 컴포넌트 페인트 경로로 쪽 내부를 표본으로 읽는다. */
                    public void run() {
                        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
                        Graphics2D graphics = image.createGraphics();
                        try {
                            panel.paint(graphics);
                        } finally {
                            graphics.dispose();
                        }
                        actual[0] = image.getRGB(page.x + page.width / 2, page.y + page.height / 2) & 0xffffff;
                    }
                });
                if (actual[0] == rgb) {
                    return page;
                }
            }
            Thread.sleep(15);
        }
        throw new AssertionError("PDF layout or pixel differs: expected " + width + "/" + Integer.toHexString(rgb) + ", got " + last
                + "/" + Integer.toHexString(actual[0]));
    }

    /** Sends a user's ordinary single-click gesture. / 일반 사용자 단일 클릭 조작을 보낸다.
     * @param panel target browser / 대상 브라우저
     * @param bounds click area / 클릭 영역
     * @throws Exception on EDT failure / EDT 실패 시 */
    private static void click(final SwingWebPanel panel, final Rectangle bounds) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Dispatches press, release and click through Swing. / Swing으로 누름, 뗌과 클릭을 전달한다. */
            public void run() {
                long now = System.currentTimeMillis();
                int x = bounds.x + bounds.width / 2;
                int y = bounds.y + bounds.height / 2;
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, now, MouseEvent.BUTTON1_DOWN_MASK,
                        x, y, 1, false, MouseEvent.BUTTON1));
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, now, 0, x, y, 1, false, MouseEvent.BUTTON1));
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, now, 0, x, y, 1, false, MouseEvent.BUTTON1));
            }
        });
    }

    /** Edits the native HTML input overlay and submits it with Enter. / 네이티브 HTML 입력 오버레이를 편집하고 Enter로 제출한다.
     * @param panel target browser / 대상 브라우저
     * @param text new editor contents / 새 편집기 내용
     * @throws Exception on missing editor or EDT failure / 편집기가 없거나 EDT가 실패했을 때 */
    private static void enterNumber(final SwingWebPanel panel, final String text) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        final boolean[] entered = new boolean[1];
        // 클릭 처리 뒤 실제 Swing 편집기가 설치될 때까지 기다린다.
        while (!entered[0] && System.nanoTime() < deadline) {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Enters the page label in the focused Swing editor. / 포커스한 Swing 편집기에 쪽 레이블을 입력한다. */
                public void run() {
                    // 현재 HTML 입력칸에 대응하는 한 개의 자식 편집기를 찾는다.
                    for (Component child : panel.getComponents()) {
                        final JTextField editor = visibleEditor(child);
                        if (editor != null) {
                            editor.setText(text);
                            // 편집기가 먼저 변경을 문서 큐에 올린 뒤 별도 키 조작으로 제출한다.
                            SwingUtilities.invokeLater(new Runnable() {
                                /** Sends Enter after the native editor has reported the edit. / 네이티브 편집기의 변경 통지 뒤 Enter를 보낸다. */
                                public void run() {
                                    long now = System.currentTimeMillis();
                                    // 헤드리스 환경의 키 입력은 편집기에 등록한 키 리스너로 보낸다.
                                    for (KeyListener listener : editor.getKeyListeners()) {
                                        listener.keyPressed(new KeyEvent(editor, KeyEvent.KEY_PRESSED, now, 0, KeyEvent.VK_ENTER, '\n'));
                                        listener.keyReleased(new KeyEvent(editor, KeyEvent.KEY_RELEASED, now, 0, KeyEvent.VK_ENTER, '\n'));
                                    }
                                }
                            });
                            entered[0] = true;
                            return;
                        }
                    }
                }
            });
            if (!entered[0]) {
                Thread.sleep(15);
            }
        }
        Check.isTrue(entered[0], "the ordinary HTML editor received a page label");
    }

    /** Finds a visible editor, including inside a frame clip container. / 프레임 클립 컨테이너 안을 포함해 보이는 편집기를 찾는다.
     * @param component component to inspect / 검사할 컴포넌트
     * @return editor or null / 편집기 또는 null */
    private static JTextField visibleEditor(Component component) {
        if (!component.isVisible()) {
            return null;
        }
        if (component instanceof JTextField) {
            return (JTextField) component;
        }
        if (component instanceof Container) {
            // 클립 컨테이너를 포함한 자식에서 표시 중인 편집기를 찾는다.
            for (Component child : ((Container) component).getComponents()) {
                JTextField found = visibleEditor(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
