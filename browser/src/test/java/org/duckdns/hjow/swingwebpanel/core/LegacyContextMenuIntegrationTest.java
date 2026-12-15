package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.Icon;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JDialog;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises the legacy author menu through Swing and the document queue.
 * Swing과 문서 큐를 통해 옛 작성자 메뉴를 검증한다. */
public final class LegacyContextMenuIntegrationTest {

    /** Gives the subject a fixed rectangle and a color to detect when layout is ready. / 대상에 고정된 사각형과 배치 준비를 판별할 색을 준다. */
    private static final String SUBJECT = "<!doctype html><style>body{margin:0}"
            + "#target{width:100px;height:60px;background:#ff0000}</style><div id=target></div>";
    /** Allows a cold parser and renderer to start under concurrent regression runs. / 다른 회귀 시험이 돌아도 첫 파서와 렌더러가 시작할 시간을 준다. */
    private static final long READY_NANOS = TimeUnit.SECONDS.toNanos(15);

    /** Observes menus at the hosting callback without needing a display. / 화면 없이 호스트 콜백에서 메뉴를 관찰한다. */
    private static final class Panel extends SwingWebPanel {
        /** Serialization identifier. / 직렬화 식별자. */
        private static final long serialVersionUID = 1L;
        /** Last author's menu, possibly null. / 마지막 작성자 메뉴. null일 수 있다. */
        volatile JPopupMenu popup;
        /** Number of requests received by the EDT. / EDT에서 받은 요청 수. */
        volatile int requests;
        /** Last x coordinate in Swing pixels. / Swing 픽셀에서 마지막 x 좌표. */
        int x;
        /** Last y coordinate in Swing pixels. / Swing 픽셀에서 마지막 y 좌표. */
        int y;
        /** Provides an invoker that is showing through Swing's headless popup factory. / 헤드리스 팝업 팩터리에 표시 중인 호출자를 제공한다. */
        boolean showing;
        /** Enables the built-in entries for tests that need them. / 기본 항목을 확인하는 시험에서 활성화한다. */
        boolean defaultEntries;
        /** Original selected by the most recent source action. / 마지막 원문 보기 명령이 선택한 원문. */
        String source;
        /** Number of source factory calls. / 원문 창 생성 메서드 호출 횟수. */
        int sourceRequests;

        /** Creates the panel using its normal parser and scripts. / 일반 파서와 스크립트를 이용하는 패널을 만든다. */
        Panel() {
            super();
        }

        /** Records the constructed Swing popup. / 생성된 Swing 팝업을 기록한다.
         * @param authorMenu author popup or null / 작성자 팝업 또는 null
         * @param x component x / 컴포넌트 x
         * @param y component y / 컴포넌트 y
         * @return the author popup / 작성자 팝업 */
        protected JPopupMenu createContextMenu(JPopupMenu authorMenu, int x, int y) {
            Check.isTrue(SwingUtilities.isEventDispatchThread(), "popup is created on the EDT");
            this.x = x;
            this.y = y;
            popup = defaultEntries && authorMenu == null ? new JPopupMenu() : authorMenu;
            requests++;
            return popup;
        }

        /** Keeps the specific assertions in this suite scoped to author actions.
         * 이 시험 모음에서 작성자 명령을 독립적으로 확인한다.
         * @return true for tests of built-in actions / 기본 명령 시험이면 true */
        protected boolean isDefaultContextMenuEnabled() {
            return defaultEntries;
        }

        /** Captures the original selected by a menu action. / 메뉴 명령이 선택한 원문을 기록한다.
         * @param owner Swing owner / Swing 소유 창
         * @param url committed address / 확정 주소
         * @param mime media type / MIME 타입
         * @param original received original / 수신 원문
         * @return null to keep this input test windowless / 이 입력 시험에서 창을 생략하므로 null */
        protected JDialog createSourceWindow(Window owner, String url, String mime, String original) {
            source = original;
            sourceRequests++;
            return null;
        }

        /** Reports whether Swing can show a popup on the test invoker. / Swing이 시험 호출자에 팝업을 띄울 수 있는지 반환한다.
         * @return whether the invoker is showing / 호출자의 표시 여부 */
        public boolean isShowing() {
            return showing || super.isShowing();
        }

        /** Gives the headless popup factory a fixed anchor. / 헤드리스 팝업 팩터리에 고정된 기준 좌표를 제공한다.
         * @return screen location of the component / 컴포넌트의 화면 좌표 */
        public Point getLocationOnScreen() {
            return showing ? new Point(10, 10) : super.getLocationOnScreen();
        }
    }

    /** Creates the integration test suite. / 통합 시험 모음을 만든다. */
    public LegacyContextMenuIntegrationTest() {
    }

    /** Applies mutations made by both events and dispatches a real Swing item selection.
     * 두 이벤트에서 수정한 내용을 반영하고 실제 Swing 항목 선택을 전달한다.
     * @throws Exception on failure / 실패 시 */
    public void testPointerEventsAndMenuSelection() throws Exception {
        Panel panel = new Panel();
        try {
            panel.setZoom(1.5);
            panel.setContent(SUBJECT + "<menu type=context id=menu><menuitem id=check type=checkbox label=Before>"
                    + "<hr><menu label=Group><menuitem type=radio checked disabled label=Choice></menu></menu>"
                    + "<script>var target=document.getElementById('target'),menu=document.getElementById('menu'),"
                    + "check=document.getElementById('check'),base='';"
                    + "target.oncontextmenu=function(e){base=[e instanceof MouseEvent,e.isTrusted,e.bubbles,e.cancelable,e.clientX,e.clientY].join(':');"
                    + "target.setAttribute('contextmenu','menu');};"
                    + "menu.onshow=function(e){base+='|'+[e instanceof RelatedEvent,e.isTrusted,e.relatedTarget===target,e.cancelable,e.bubbles].join(':');"
                    + "check.label='After';check.title='Hint';document.title=base;};"
                    + "check.onclick=function(e){var hit=[e.relatedTarget===target,e.isTrusted,check.checked].join(':');"
                    + "Promise.resolve().then(function(){document.title=hit+':'+check.checked;});};</script>", "text/html");
            awaitPaint(panel);
            pointer(panel, 42, 30, false);
            awaitRequests(panel, 1);
            awaitTitle(panel, "true:true:true:true:28:20|true:true:true:true:false");
            Check.equal(42, panel.x, "popup x is in Swing pixels");
            Check.equal(30, panel.y, "popup y is in Swing pixels");
            Check.equal(3, panel.popup.getComponentCount(), "author item, separator, submenu");
            JCheckBoxMenuItem check = (JCheckBoxMenuItem) panel.popup.getComponent(0);
            Check.equal("After", check.getText(), "show listener updates the displayed label");
            Check.equal("Hint", check.getToolTipText(), "note appears as the Swing tooltip");
            Check.isTrue(!check.isSelected() && !panel.popup.isVisible(), "starts unchecked and does not show offscreen");
            JMenu submenu = (JMenu) panel.popup.getComponent(2);
            JRadioButtonMenuItem radio = (JRadioButtonMenuItem) submenu.getItem(0);
            Check.isTrue(radio.isSelected() && !radio.isEnabled(), "nested checked disabled radio");
            choose(check);
            awaitTitle(panel, "true:true:false:true");
        } finally {
            panel.dispose();
        }
    }

    /** Checks cancellation at each event, duplicate triggers, and a synthetic RelatedEvent.
     * 두 이벤트의 취소, 중복 팝업 트리거와 합성 RelatedEvent를 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testCancellationAndDuplicateTrigger() throws Exception {
        Panel panel = new Panel();
        try {
            panel.setContent(SUBJECT + "<menu type=context id=menu><menuitem label=Available></menu>"
                    + "<script>var target=document.getElementById('target'),menu=document.getElementById('menu'),n=0,s=0;"
                    + "var e=new RelatedEvent('manual',{relatedTarget:target,bubbles:true,composed:true});"
                    + "document.title=[e.relatedTarget===target,e.bubbles,e.composed,e.cancelable,e.isTrusted,new RelatedEvent('plain').relatedTarget===null].join(':');"
                    + "target.setAttribute('contextmenu','menu');target.oncontextmenu=function(e){document.title='request'+(++n);if(n===1)e.preventDefault();};"
                    + "menu.onshow=function(e){document.title='show'+(++s);if(s===1)e.preventDefault();};</script>", "text/html");
            awaitPaint(panel);
            awaitTitle(panel, "true:true:true:false:false:true");
            pointer(panel, 24, 20, true);
            awaitRequests(panel, 1);
            awaitTitle(panel, "request1");
            Check.equal(null, panel.popup, "contextmenu cancellation skips show");
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 2);
            awaitTitle(panel, "show1");
            Check.equal(null, panel.popup, "show cancellation suppresses author items");
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 3);
            awaitTitle(panel, "show2");
            Check.equal("Available", ((JMenuItem) panel.popup.getComponent(0)).getText(), "later allowed request");
        } finally {
            panel.dispose();
        }
    }

    /** Preserves author entries and suppresses the browser popup only for a cancelled contextmenu.
     * 작성자 항목을 유지하고 contextmenu가 취소되면 브라우저 팝업을 표시하지 않는다.
     * @throws Exception on failure / 실패 시 */
    public void testDefaultSourceWithAuthorAndCancellation() throws Exception {
        final Panel panel = new Panel();
        panel.defaultEntries = true;
        try {
            panel.setContent(SUBJECT + "<menu type=context id=menu><menuitem label=Author></menu>"
                    + "<script>var n=0,target=document.getElementById('target'),menu=document.getElementById('menu');"
                    + "target.setAttribute('contextmenu','menu');target.oncontextmenu=function(e){if(++n===1)e.preventDefault()};"
                    + "menu.onshow=function(e){if(n===2)e.preventDefault()};</script>", "text/html");
            awaitPaint(panel);
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 1);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Checks that a prevented event never adds the source item. / 취소한 이벤트에 원문 보기 항목을 넣지 않는지 확인한다. */
                public void run() {
                    Check.equal(0, panel.popup.getComponentCount(), "cancelled contextmenu has no browser actions");
                }
            });
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 2);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Keeps the browser item when only author show was prevented. / 작성자 show만 취소되면 원문 보기를 제공한다. */
                public void run() {
                    Check.equal(1, panel.popup.getComponentCount(), "author show cancellation leaves the default item");
                    Check.notNull(sourceItem(panel.popup), "view source is the default item");
                }
            });
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 3);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Verifies author and browser entries share a popup. / 작성자와 브라우저 항목이 팝업을 공유하는지 확인한다. */
                public void run() {
                    Check.equal("Author", ((JMenuItem) panel.popup.getComponent(0)).getText(), "author entry stays in its popup");
                    Check.notNull(sourceItem(panel.popup), "the default source entry appears in the same popup");
                }
            });
        } finally {
            panel.dispose();
        }
    }

    /** Provides a source action on displayed plain text. / 평문 콘텐츠에도 소스 보기 항목을 제공한다.
     * @throws Exception on failure / 실패 시 */
    public void testPlainTextSourceMenu() throws Exception {
        final Panel panel = new Panel();
        panel.defaultEntries = true;
        final String original = "<b>literal</b>\r\nCSV,row";
        try {
            panel.setContent(original, "text/plain");
            long until = System.nanoTime() + READY_NANOS;
            // 평문 페이지의 확정 후 실제 AWT 팝업 트리거를 전달한다.
            while (!original.equals(panel.getContent()) && System.nanoTime() < until) {
                Thread.sleep(10);
            }
            Check.equal(original, panel.getContent(), "the plain text page is committed");
            pointer(panel, 20, 20, false);
            awaitRequests(panel, 1);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Selects the plain text original. / 평문 원문을 선택한다. */
                public void run() {
                    JMenuItem item = sourceItem(panel.popup);
                    Check.notNull(item, "plain text exposes view source");
                    if (!GraphicsEnvironment.isHeadless()) {
                        item.doClick(0);
                        Check.equal(original, panel.source, "the action sends the plain original");
                    }
                }
            });
        } finally {
            panel.dispose();
        }
    }

    /** Selects frame source with the pointer and keyboard and rejects an obsolete menu.
     * 포인터와 키보드로 프레임 원문을 선택하고 오래된 메뉴 명령을 거부한다.
     * @throws Exception on failure / 실패 시 */
    public void testFrameSourceAndStaleMenu() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            Check.skip("source factory needs a display");
        }
        final Panel panel = new Panel();
        panel.defaultEntries = true;
        final String child = "<!doctype html><style>body{margin:0}#child{position:absolute;left:7px;top:8px;"
                + "width:70px;height:30px;background:red}</style><div tabindex=0 id=child>Frame original</div>";
        try {
            panel.setContent("<!doctype html><style>body{margin:0}iframe{position:absolute;left:40px;top:25px;"
                    + "border:4px solid;width:154px;height:98px}</style><iframe srcdoc=\"" + child + "\"></iframe>", "text/html");
            awaitPaint(panel, 55, 44);
            pointer(panel, 55, 44, false);
            awaitRequests(panel, 1);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Selects the source command under the mouse. / 마우스 아래 문서의 원문 보기를 선택한다. */
                public void run() {
                    sourceItem(panel.popup).doClick(0);
                    Check.equal(child, panel.source, "the frame original is sent to the source window");
                    long now = System.currentTimeMillis();
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, now, MouseEvent.BUTTON1_DOWN_MASK,
                            55, 44, 1, false, MouseEvent.BUTTON1));
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, now, 0, 55, 44, 1, false, MouseEvent.BUTTON1));
                }
            });
            key(panel, KeyEvent.VK_F10, KeyEvent.SHIFT_DOWN_MASK, false);
            awaitRequests(panel, 2);
            final JMenuItem[] previous = new JMenuItem[1];
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Selects frame source again from Shift+F10. / Shift+F10 메뉴에서 프레임 원문을 다시 선택한다. */
                public void run() {
                    previous[0] = sourceItem(panel.popup);
                    previous[0].doClick(0);
                    Check.equal(child, panel.source, "keyboard request uses the focused frame");
                    Check.equal(2, panel.sourceRequests, "two source requests were handled");
                }
            });
            panel.setContent("<title>New page</title>", "text/html");
            awaitTitle(panel, "New page");
            choose(previous[0]);
            Check.equal(2, panel.sourceRequests, "old actions cannot open a previous document");
        } finally {
            panel.dispose();
        }
    }

    /** Finds the Swing action for received source. / 수신 원문을 여는 Swing 명령을 찾는다.
     * @param popup menu to inspect / 검사할 메뉴
     * @return browser source item or null / 브라우저 원문 항목 또는 null */
    private static JMenuItem sourceItem(JPopupMenu popup) {
        // 팝업의 작성자 항목과 구분선 사이에서 이름으로 기본 명령을 찾는다.
        for (java.awt.Component item : popup.getComponents()) {
            if ("view-source".equals(item.getName())) {
                return (JMenuItem) item;
            }
        }
        return null;
    }

    /** Rejects an earlier Swing selection in the same page and after document replacement.
     * 같은 페이지의 이전 선택과 문서 교체 전 선택을 거부한다.
     * @throws Exception on failure / 실패 시 */
    public void testStaleSelection() throws Exception {
        Panel panel = new Panel();
        try {
            panel.setContent(SUBJECT + "<menu type=context id=menu><menuitem label=Count onclick=\"document.title=++window.count\"></menu>"
                    + "<script>window.count=0;document.title='ready';document.getElementById('target').setAttribute('contextmenu','menu');</script>", "text/html");
            awaitPaint(panel);
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 1);
            JMenuItem first = (JMenuItem) panel.popup.getComponent(0);
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 2);
            JMenuItem second = (JMenuItem) panel.popup.getComponent(0);
            choose(first);
            choose(second);
            awaitTitle(panel, "1");
            panel.setContent("<!doctype html><title>replacement</title>", "text/html");
            awaitTitle(panel, "replacement");
            choose(second);
            Check.equal("replacement", panel.getTitle(), "old selection cannot affect the replacement");
        } finally {
            panel.dispose();
        }
    }

    /** Opens the markup-only menu and closes it when the page is cleaned. / 마크업 메뉴를 열고 페이지를 비울 때 닫는다.
     * @throws Exception on failure / 실패 시 */
    public void testPopupLifetimeWithoutScripts() throws Exception {
        final Panel panel = new Panel();
        try {
            panel.setJavascriptEnabled(false);
            panel.setContent(SUBJECT.replace("id=target", "id=target contextmenu=menu")
                    + "<menu type=context id=menu><menuitem label=Markup></menu>", "text/html");
            awaitPaint(panel);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Makes the next popup use Swing's display path. / 다음 팝업이 Swing 표시 경로를 거치게 한다. */
                public void run() {
                    panel.showing = true;
                }
            });
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 1);
            final JPopupMenu shown = panel.popup;
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Checks the displayed popup and clears the owning panel. / 표시되는 팝업을 확인하고 소유 패널을 비운다. */
                public void run() {
                    Check.isTrue(shown.isVisible(), "Swing displays the accepted popup on a showing invoker");
                    Check.same(panel, shown.getInvoker(), "the panel owns the visible popup");
                    panel.clean();
                    Check.isFalse(shown.isVisible(), "clean closes the active Swing popup");
                }
            });
        } finally {
            panel.dispose();
        }
    }

    /** Requests the focused menu with both keyboard shortcuts and checks placement, modifier state and cancellation.
     * 두 키보드 단축키로 포커스 메뉴를 요청하고 위치, 보조 키 상태와 취소를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testKeyboardContextMenu() throws Exception {
        Panel panel = new Panel();
        try {
            panel.setZoom(1.5);
            panel.setContent(SUBJECT.replace("id=target", "id=target tabindex=0 contextmenu=menu")
                    + "<style>#target{margin-left:10px;margin-top:10px}</style>"
                    + "<menu type=context id=menu><menuitem label=Keyboard></menu>"
                    + "<script>var target=document.getElementById('target'),count=0;"
                    + "target.onkeydown=function(e){if(e.key==='ContextMenu')e.preventDefault();};"
                    + "target.onkeyup=function(){document.title=count?document.title+':released':'canceled';};"
                    + "target.oncontextmenu=function(e){document.title=[++count,e.pointerId,e.pointerType,e.isTrusted,e.shiftKey,e.target===target].join(':');};"
                    + "addEventListener('message',function(){target.focus();document.title=document.activeElement===target?'focused':'failed';});</script>", "text/html");
            awaitPaint(panel);
            panel.postMessage("focus");
            awaitTitle(panel, "focused");
            key(panel, KeyEvent.VK_CONTEXT_MENU, 0, false);
            awaitTitle(panel, "canceled");
            Check.equal(0, panel.requests, "canceled keydown never requests a menu");
            key(panel, KeyEvent.VK_F10, KeyEvent.SHIFT_DOWN_MASK, true);
            awaitRequests(panel, 1);
            awaitTitle(panel, "1:-1::true:true:true:released");
            Check.equal(15, panel.x, "focused box left after zoom");
            Check.equal(105, panel.y, "focused box bottom after zoom");
            panel.setContent(SUBJECT.replace("id=target", "id=target tabindex=0 contextmenu=menu")
                    + "<title>second-ready</title><menu type=context id=menu><menuitem label=MenuKey></menu>"
                    + "<script>var target=document.getElementById('target');"
                    + "addEventListener('message',function(){target.focus();document.title='second';});</script>", "text/html");
            awaitTitle(panel, "second-ready");
            awaitPaint(panel);
            panel.postMessage("focus");
            awaitTitle(panel, "second");
            key(panel, KeyEvent.VK_CONTEXT_MENU, 0, false);
            awaitRequests(panel, 2);
            Check.equal("MenuKey", ((JMenuItem) panel.popup.getComponent(0)).getText(), "dedicated menu key opens the focused menu");
        } finally {
            panel.dispose();
        }
    }

    /** Positions a keyboard menu inside a frame in outer component coordinates.
     * 프레임 안의 키보드 메뉴를 바깥 컴포넌트 좌표에 배치한다.
     * @throws Exception on failure / 실패 시 */
    public void testKeyboardContextMenuInFrame() throws Exception {
        final Panel panel = new Panel();
        try {
            panel.setContent("<!doctype html><style>body{margin:0}iframe{position:absolute;left:40px;top:25px;border:4px solid;width:154px;height:98px}</style>"
                    + "<iframe srcdoc=\"<!doctype html><style>body{margin:0}#child{position:absolute;left:7px;top:8px;width:70px;height:30px;background:red}</style>"
                    + "<div tabindex=0 id=child contextmenu=menu></div><menu type=context id=menu><menuitem label=Frame></menu>\"></iframe>", "text/html");
            awaitPaint(panel, 55, 44);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Focuses the frame element through the normal pointer listener. / 일반 포인터 리스너로 프레임 안 요소에 포커스를 둔다. */
                public void run() {
                    long now = System.currentTimeMillis();
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, now, MouseEvent.BUTTON1_DOWN_MASK,
                            55, 44, 1, false, MouseEvent.BUTTON1));
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, now, 0, 55, 44, 1, false, MouseEvent.BUTTON1));
                }
            });
            key(panel, KeyEvent.VK_CONTEXT_MENU, 0, false);
            awaitRequests(panel, 1);
            Check.equal("Frame", ((JMenuItem) panel.popup.getComponent(0)).getText(), "the frame supplies its own menu");
            Check.equal(51, panel.x, "frame content offset plus focus left");
            Check.equal(67, panel.y, "frame content offset plus focus bottom");
        } finally {
            panel.dispose();
        }
    }

    /** Requests images through the page cache and installs them without delaying menu selection.
     * 페이지 캐시로 이미지를 요청하고 메뉴 선택을 지연시키지 않으면서 아이콘을 설치한다.
     * @throws Exception on failure / 실패 시 */
    public void testAsynchronousMenuIcons() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        final CountDownLatch fetched = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch missing = new CountDownLatch(1);
        final AtomicInteger reads = new AtomicInteger();
        final String[] agent = new String[1];
        final Panel panel = new Panel();
        try {
            server.routeFixed("/menus/page", new TestHttpServer.Response(200).text("text/html",
                    SUBJECT.replace("id=target", "id=target contextmenu=menu")
                    + "<title>Ready</title><menu type=context id=menu><menuitem label=Image icon=' icon.svg ' onclick=\"document.title='chosen'\">"
                    + "<menuitem label=Duplicate icon=icon.svg><menuitem label=Missing icon=missing.svg>"
                    + "<menuitem label=Blocked icon='data:image/svg+xml,%3Csvg%20xmlns=%22http://www.w3.org/2000/svg%22/%3E'></menu>"));
            server.route("/menus/icon.svg", new TestHttpServer.Handler() {
                /** Blocks the image until the menu has already been used. / 메뉴를 이미 사용할 때까지 이미지 응답을 지연한다.
                 * @param request incoming request / 수신 요청
                 * @return a 32 by 16 SVG / 32 곱하기 16 SVG
                 * @throws Exception when interrupted / 인터럽트 시 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                    reads.incrementAndGet();
                    agent[0] = request.header("User-Agent");
                    fetched.countDown();
                    release.await(30, TimeUnit.SECONDS);
                    return new TestHttpServer.Response(200).text("image/svg+xml",
                            "<svg xmlns='http://www.w3.org/2000/svg' width='32' height='16'><rect width='32' height='16' fill='#0080ff'/></svg>");
                }
            });
            server.route("/menus/missing.svg", new TestHttpServer.Handler() {
                /** Reports that the image does not exist. / 이미지가 없음을 응답한다.
                 * @param request incoming request / 수신 요청
                 * @return missing image response / 이미지 없음 응답 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    missing.countDown();
                    return new TestHttpServer.Response(404).text("text/plain", "missing");
                }
            });
            server.start();
            panel.setUserAgent("LegacyMenuIconTest/1");
            panel.setPage(server.url("/menus/page"));
            awaitTitle(panel, "Ready");
            awaitPaint(panel);
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 1);
            Check.isTrue(fetched.await(5, TimeUnit.SECONDS), "relative SVG is being requested");
            Check.isTrue(missing.await(5, TimeUnit.SECONDS), "missing icon is being requested");
            final JMenuItem image = (JMenuItem) panel.popup.getComponent(0);
            Check.isNull(image.getIcon(), "the menu appears while the image is still pending");
            choose(image);
            awaitTitle(panel, "chosen");
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 2);
            release.countDown();
            awaitIcon((JMenuItem) panel.popup.getComponent(1));
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Checks dimensions, pixels, fallback labels and request sharing. / 치수, 픽셀, 실패 시 이름과 요청 공유를 확인한다. */
                public void run() {
                    Check.isNull(image.getIcon(), "a new request prevents a late update to the earlier popup");
                    JMenuItem loaded = (JMenuItem) panel.popup.getComponent(0);
                    Icon icon = loaded.getIcon();
                    Check.notNull(icon, "the first entry shares the completed image");
                    Check.equal(16, icon.getIconWidth(), "maximum icon width");
                    Check.equal(8, icon.getIconHeight(), "the aspect ratio is retained");
                    BufferedImage bitmap = new BufferedImage(16, 8, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D graphics = bitmap.createGraphics();
                    try {
                        icon.paintIcon(loaded, graphics, 0, 0);
                    } finally {
                        graphics.dispose();
                    }
                    Check.equal(0xff0080ff, bitmap.getRGB(8, 4), "decoded SVG pixels are visible");
                    JMenuItem unavailable = (JMenuItem) panel.popup.getComponent(2);
                    Check.isNull(unavailable.getIcon(), "failed request preserves the text-only entry");
                    Check.equal("Missing", unavailable.getText(), "the label survives an icon failure");
                    Check.isNull(((JMenuItem) panel.popup.getComponent(3)).getIcon(), "disallowed scheme has no icon");
                }
            });
            Check.equal(1, reads.get(), "repeated icons share the document resource");
            Check.equal(Version.userAgent("LegacyMenuIconTest/1"), agent[0], "the icon request uses page request settings");
        } finally {
            release.countDown();
            panel.dispose();
            server.stop();
        }
    }

    /** Selects an HTML5 Last Call command alongside HTML 5.1 menu items with their different state timing.
     * HTML5 Last Call 명령을 HTML 5.1 항목과 함께 선택해 서로 다른 상태 갱신 시점을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testHistoricalCommandActivation() throws Exception {
        Panel panel = new Panel();
        try {
            panel.setContent(SUBJECT.replace("id=target", "id=target contextmenu=menu")
                    + "<menu type=popup id=menu><command id=old type=checkbox label='Old check'>"
                    + "<command id=previous type=radio radiogroup=g checked label='Old selected'>"
                    + "<command id=next type=radio radiogroup=g label='Old choice'>"
                    + "<menuitem id=modern type=radio radiogroup=g checked label='New selected'>"
                    + "<command id=blocked disabled label='Unavailable'></menu>"
                    + "<script>var old=document.getElementById('old'),previous=document.getElementById('previous'),next=document.getElementById('next'),"
                    + "modern=document.getElementById('modern');"
                    + "old.onclick=function(e){document.title='old:'+old.checked;e.preventDefault();};"
                    + "next.onclick=function(){document.title=[previous.checked,next.checked,modern.checked].join(':');};</script>", "text/html");
            awaitPaint(panel);
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 1);
            Check.isFalse(((JMenuItem) panel.popup.getComponent(4)).isEnabled(), "disabled old command is visible and unavailable");
            choose((JMenuItem) panel.popup.getComponent(0));
            awaitTitle(panel, "old:true");
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 2);
            Check.isTrue(((JCheckBoxMenuItem) panel.popup.getComponent(0)).isSelected(), "old state survives click cancellation");
            choose((JMenuItem) panel.popup.getComponent(2));
            awaitTitle(panel, "false:true:true");
        } finally {
            panel.dispose();
        }
    }

    /** Uses ordinary HTML navigation and form activation from a historical menu.
     * 옛 메뉴에서 일반 HTML 링크 이동과 폼 활성화를 사용한다.
     * @throws Exception on failure / 실패 시 */
    public void testHistoricalElementCommands() throws Exception {
        final TestHttpServer server = new TestHttpServer();
        Panel panel = new Panel();
        try {
            server.routeFixed("/menu", new TestHttpServer.Response(200).text("text/html",
                    SUBJECT.replace("id=target", "id=target contextmenu=menu") + "<title>Legacy form</title>"
                    + "<form><input id=field value=original><menu type=popup id=menu>"
                    + "<label><button id=reset type=reset>Reset form</button></label><li><a href=/next>Follow link</a></li></menu></form>"
                    + "<script>var field=document.getElementById('field');field.value='changed';"
                    + "document.getElementById('reset').onclick=function(){Promise.resolve().then(function(){document.title='reset:'+field.value;});};</script>"));
            server.routeFixed("/next", new TestHttpServer.Response(200).text("text/html", "<!doctype html><title>Navigated</title>"));
            server.start();
            panel.setPage(server.url("/menu"));
            awaitTitle(panel, "Legacy form");
            awaitPaint(panel);
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 1);
            JMenuItem reset = (JMenuItem) panel.popup.getComponent(0);
            Check.equal("Reset form", reset.getText(), "the wrapped reset button is offered by its text");
            choose(reset);
            awaitTitle(panel, "reset:original");
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 2);
            JMenuItem link = (JMenuItem) panel.popup.getComponent(1);
            Check.equal("Follow link", link.getText(), "the wrapped hyperlink is offered by its text");
            choose(link);
            awaitTitle(panel, "Navigated");
            Check.equal(server.url("/next"), panel.getPage(), "the usual link action changes the active page");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Maps historical form commands to the native input and select default actions.
     * 옛 폼 명령을 기본 input과 select 동작에 연결한다.
     * @throws Exception on failure / 실패 시 */
    public void testHistoricalFormChoicesInMenu() throws Exception {
        Panel panel = new Panel();
        try {
            panel.setContent(SUBJECT.replace("id=target", "id=target contextmenu=menu")
                    + "<menu type=context id=menu><label><input id=check type=checkbox>Toggle input</label>"
                    + "<select id=single><option selected value=alpha>Alpha</option><option disabled value=''>---</option>"
                    + "<optgroup label=Group><option disabled value=off>Disabled</option><option label=Beta value=beta>Source</option></optgroup></select>"
                    + "<menu label=Extra><select id=multi multiple><option value=one selected>One</option><option value=two selected>Two</option></select></menu>"
                    + "</menu><script>var c=document.getElementById('check'),s=document.getElementById('single'),m=document.getElementById('multi'),flow='';"
                    + "c.onchange=function(){document.title='check:'+c.checked};"
                    + "s.oninput=function(){flow='input:'+s.value;};s.onchange=function(){document.title=flow+'|change:'+s.value;};"
                    + "m.oninput=function(){flow='input:'+m.options[0].selected+':'+m.options[1].selected;};"
                    + "m.onchange=function(){document.title=flow+'|change';};</script>", "text/html");
            awaitPaint(panel);
            pointer(panel, 24, 20, false);
            awaitRequests(panel, 1);
            JCheckBoxMenuItem check = (JCheckBoxMenuItem) panel.popup.getComponent(0);
            Check.equal("Toggle input", check.getText(), "checkbox name comes from its associated label");
            Check.isFalse(check.isSelected(), "unchecked native input");
            Check.isTrue(panel.popup.getComponent(1) instanceof JPopupMenu.Separator, "a select is placed after a separator");
            JRadioButtonMenuItem first = (JRadioButtonMenuItem) panel.popup.getComponent(2);
            Check.equal("Alpha", first.getText(), "single select choice uses radio");
            Check.isTrue(first.isSelected(), "selected option is checked");
            Check.isTrue(panel.popup.getComponent(3) instanceof JPopupMenu.Separator, "disabled dashed empty option is a separator");
            choose(check);
            awaitTitle(panel, "check:true");

            pointer(panel, 24, 20, false);
            awaitRequests(panel, 2);
            JMenu group = (JMenu) panel.popup.getComponent(4);
            Check.equal("Group", group.getText(), "option group becomes a submenu");
            Check.isFalse(group.getItem(0).isEnabled(), "disabled option is shown in its group");
            Check.equal("Beta", group.getItem(1).getText(), "explicit option label is used");
            choose(group.getItem(1));
            awaitTitle(panel, "input:beta|change:beta");

            pointer(panel, 24, 20, false);
            awaitRequests(panel, 3);
            first = (JRadioButtonMenuItem) panel.popup.getComponent(2);
            Check.isFalse(first.isSelected(), "a new single choice clears the former selection");
            JMenu extra = (JMenu) panel.popup.getComponent(6);
            JCheckBoxMenuItem second = (JCheckBoxMenuItem) extra.getItem(1);
            Check.isTrue(second.isSelected(), "multiple options are independent checked items");
            choose(second);
            awaitTitle(panel, "input:true:false|change");
        } finally {
            panel.dispose();
        }
    }

    /** Opens only author commands from a labelled toolbar submenu and observes its cancellation.
     * 이름 있는 도구 모음 하위 메뉴에서 작성자 명령을 열고 취소를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testToolbarDropdown() throws Exception {
        final Panel panel = new Panel();
        try {
            panel.setContent(SUBJECT + "<menu type=toolbar style='position:absolute;left:10px;top:8px;margin:0;padding:0'>"
                    + "<menu id=drop label=Tools style='width:65px;height:19px;margin:0;padding:0;border:0'>"
                    + "<command label=Disabled disabled><button id=button onclick=\"document.title='selected:'+ ++used\">Action</button></menu></menu>"
                    + "<script>var drop=document.getElementById('drop'),n=0,used=0,block=true;"
                    + "drop.onshow=function(e){document.title='show:'+ ++n+':'+(e instanceof RelatedEvent && e.isTrusted);if(block)e.preventDefault();};"
                    + "addEventListener('message',function(e){"
                    + "if(e.data==='hide'){drop.label='';document.title='hidden';return;}"
                    + "if(e.data==='report'){document.title='reported:'+used;return;}"
                    + "block=false;drop.focus();document.title=document.activeElement===drop?'focused':'failed';});</script>", "text/html");
            awaitPaint(panel, 90, 45);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Enables normal popup display on the headless test invoker. / 헤드리스 시험 호출자에 일반 팝업 표시를 허용한다. */
                public void run() {
                    panel.showing = true;
                    long now = System.currentTimeMillis();
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, now, MouseEvent.BUTTON1_DOWN_MASK,
                            20, 12, 1, false, MouseEvent.BUTTON1));
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, now, 0, 20, 12, 1, false, MouseEvent.BUTTON1));
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, now, 0, 20, 12, 1, false, MouseEvent.BUTTON1));
                }
            });
            awaitTitle(panel, "show:1:true");
            panel.postMessage("allow");
            awaitTitle(panel, "focused");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Reads the cancelled popup state after the first gesture settled. / 첫 조작이 끝난 뒤 취소된 팝업 상태를 읽는다. */
                public void run() {
                    Check.isNull(visiblePopup(panel), "canceled show has no visible popup");
                }
            });
            key(panel, KeyEvent.VK_ENTER, 0, false);
            awaitTitle(panel, "show:2:true");
            final JPopupMenu popup = awaitPopup(panel);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Checks the real dropdown contents and selects its command. / 실제 드롭다운 항목을 확인하고 명령을 선택한다. */
                public void run() {
                    Check.same(panel, popup.getInvoker(), "the toolbar popup is anchored to the page component");
                    Check.equal(2, popup.getComponentCount(), "the toolbar popup has author commands");
                    Check.isFalse(((JMenuItem) popup.getComponent(0)).isEnabled(), "disabled item cannot be selected");
                    Check.equal("Action", ((JMenuItem) popup.getComponent(1)).getText(), "ordinary button is offered by the legacy submenu");
                    Check.equal(0, panel.requests, "browser context menu hook is not used for toolbar dropdowns");
                    ((JMenuItem) popup.getComponent(1)).doClick(0);
                }
            });
            awaitTitle(panel, "selected:1");
            panel.postMessage("hide");
            awaitTitle(panel, "hidden");
            choose((JMenuItem) popup.getComponent(1));
            panel.postMessage("report");
            awaitTitle(panel, "reported:1");
            panel.setContent("<!doctype html><title>Replacement</title>", "text/html");
            awaitTitle(panel, "Replacement");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Confirms the old popup has closed. / 이전 팝업이 닫혔는지 확인한다. */
                public void run() {
                    Check.isFalse(popup.isVisible(), "the toolbar dropdown closes on page replacement");
                }
            });
        } finally {
            panel.dispose();
        }
    }

    /** Opens a select's labeled group from the toolbar and commits its native selected value.
     * 도구 모음에서 select의 이름 있는 그룹을 열어 기본 선택값을 확정한다.
     * @throws Exception on failure / 실패 시 */
    public void testToolbarOptionGroupDropdown() throws Exception {
        final Panel panel = new Panel();
        try {
            panel.setContent(SUBJECT + "<menu type=toolbar><select id=select><optgroup id=group label=Choices>"
                    + "<option value=a>Alpha</option><option value=b>Beta</option></optgroup></select></menu>"
                    + "<script>var s=document.getElementById('select'),g=document.getElementById('group');"
                    + "addEventListener('message',function(){g.focus();document.title=document.activeElement===g?'focused':'failed';});"
                    + "s.onchange=function(){document.title=s.value;};</script>", "text/html");
            awaitPaint(panel);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Enables the test's Swing popup display. / 시험에서 Swing 팝업 표시를 허용한다. */
                public void run() {
                    panel.showing = true;
                }
            });
            panel.postMessage("focus");
            awaitTitle(panel, "focused");
            key(panel, KeyEvent.VK_ENTER, 0, false);
            final JPopupMenu popup = awaitPopup(panel);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Confirms the radio choices and picks the second one. / 라디오 선택지를 확인하고 두 번째를 고른다. */
                public void run() {
                    Check.isTrue(((JRadioButtonMenuItem) popup.getComponent(0)).isSelected(), "the selected option is marked");
                    JMenuItem second = (JMenuItem) popup.getComponent(1);
                    Check.equal("Beta", second.getText(), "the DOM option is a dropdown command");
                    second.doClick(0);
                }
            });
            awaitTitle(panel, "b");
        } finally {
            panel.dispose();
        }
    }

    /** Returns the visible popup attached to the given invoker, on the EDT. / EDT에서 해당 호출자에 붙은 팝업을 반환한다.
     * @param panel popup invoker / 팝업 호출자
     * @return visible popup or null / 표시 중인 팝업 또는 null */
    private static JPopupMenu visiblePopup(Panel panel) {
        MenuElement[] path = MenuSelectionManager.defaultManager().getSelectedPath();
        if (path.length > 0 && path[0] instanceof JPopupMenu) {
            JPopupMenu popup = (JPopupMenu) path[0];
            if (popup.getInvoker() == panel && popup.isVisible()) {
                return popup;
            }
        }
        return null;
    }

    /** Waits until Swing shows a popup for the component. / Swing이 컴포넌트의 팝업을 표시할 때까지 기다린다.
     * @param panel popup invoker / 팝업 호출자
     * @return visible popup / 표시 중인 팝업
     * @throws Exception on failure / 실패 시 */
    private static JPopupMenu awaitPopup(final Panel panel) throws Exception {
        final JPopupMenu[] found = new JPopupMenu[1];
        long until = System.nanoTime() + READY_NANOS;
        // 문서 큐의 show 이후 Swing 메뉴를 확인한다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Finds the active popup on the EDT. / EDT에서 활성 팝업을 찾는다. */
                public void run() {
                    found[0] = visiblePopup(panel);
                }
            });
            if (found[0] != null) {
                return found[0];
            }
            Thread.sleep(10);
        } while (System.nanoTime() < until);
        Check.notNull(found[0], "the toolbar popup is visible");
        return found[0];
    }

    /** Sends a real component popup gesture. / 실제 컴포넌트 팝업 조작을 보낸다.
     * @param panel Swing event source / Swing 이벤트 출처
     * @param x component x / 컴포넌트 x
     * @param y component y / 컴포넌트 y
     * @param pressTrigger report the trigger on press as well as release / 뗄 때와 함께 누를 때도 팝업 요청
     * @throws Exception if EDT processing fails / EDT 처리 실패 시 */
    private static void pointer(final Panel panel, final int x, final int y, final boolean pressTrigger) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Dispatches mouse press and release on the EDT. / EDT에서 마우스 누름과 뗌을 보낸다. */
            public void run() {
                long now = System.currentTimeMillis();
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, now, MouseEvent.BUTTON3_DOWN_MASK,
                        x, y, 1, pressTrigger, MouseEvent.BUTTON3));
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, now, 0, x, y, 1, true, MouseEvent.BUTTON3));
            }
        });
    }

    /** Sends a key gesture through the component's installed keyboard controller.
     * 컴포넌트에 설치된 키보드 제어기에 키 조작을 보낸다.
     * @param panel browser component / 브라우저 컴포넌트
     * @param code AWT key code / AWT 키 코드
     * @param modifiers AWT modifier mask / AWT 보조 키 마스크
     * @param repeat whether to send a repeat before release / 떼기 전에 반복 입력을 보낼지 여부
     * @throws Exception if EDT processing fails / EDT 처리 실패 시 */
    private static void key(final Panel panel, final int code, final int modifiers, final boolean repeat) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Dispatches the key press and release and checks host consumption. / 키 누름과 뗌을 전달하고 호스트 단축키 소비를 확인한다. */
            public void run() {
                long now = System.currentTimeMillis();
                // 헤드리스 환경에서는 시스템 포커스 없이 설치된 리스너에 전달한다.
                for (KeyListener listener : panel.getKeyListeners()) {
                    if (listener instanceof PageKeyboard) {
                        KeyEvent press = new KeyEvent(panel, KeyEvent.KEY_PRESSED, now, modifiers, code, KeyEvent.CHAR_UNDEFINED);
                        listener.keyPressed(press);
                        if (code == KeyEvent.VK_CONTEXT_MENU || code == KeyEvent.VK_F10) {
                            Check.isTrue(press.isConsumed(), "a context-menu gesture is consumed at the component");
                        }
                        if (repeat) {
                            listener.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, now + 1, modifiers, code, KeyEvent.CHAR_UNDEFINED));
                        }
                        listener.keyReleased(new KeyEvent(panel, KeyEvent.KEY_RELEASED, now + 2, modifiers, code, KeyEvent.CHAR_UNDEFINED));
                    }
                }
            }
        });
    }

    /** Invokes the real Swing menu action on the EDT. / EDT에서 실제 Swing 메뉴 동작을 호출한다.
     * @param item menu item to select / 선택할 메뉴 항목
     * @throws Exception if EDT processing fails / EDT 처리 실패 시 */
    private static void choose(final JMenuItem item) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Selects the item. / 항목을 선택한다. */
            public void run() {
                item.doClick(0);
            }
        });
    }

    /** Waits for the rendered subject before sending input. / 입력을 보내기 전에 그려진 대상을 기다린다.
     * @param panel browser component / 브라우저 컴포넌트
     * @throws Exception on failure / 실패 시 */
    private static void awaitPaint(final Panel panel) throws Exception {
        awaitPaint(panel, 20, 20);
    }

    /** Waits until the specified component point paints the red subject. / 지정한 컴포넌트 지점이 붉게 그려질 때까지 기다린다.
     * @param panel browser component / 브라우저 컴포넌트
     * @param x sample x / 표본 x
     * @param y sample y / 표본 y
     * @throws Exception on failure / 실패 시 */
    private static void awaitPaint(final Panel panel, int x, int y) throws Exception {
        final BufferedImage image = new BufferedImage(240, 140, BufferedImage.TYPE_INT_RGB);
        long until = System.nanoTime() + READY_NANOS;
        // 비동기 렌더링 결과의 대상 색상을 확인한다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Paints to an offscreen image. / 화면 밖 이미지에 그린다. */
                public void run() {
                    panel.setSize(image.getWidth(), image.getHeight());
                    Graphics2D graphics = image.createGraphics();
                    try {
                        panel.paint(graphics);
                    } finally {
                        graphics.dispose();
                    }
                }
            });
            if (image.getRGB(x, y) == 0xffff0000) {
                return;
            }
            Thread.sleep(10);
        } while (System.nanoTime() < until);
        Check.equal(0xffff0000, image.getRGB(x, y), "the context-menu subject is rendered");
    }

    /** Waits for the EDT to receive the popup. / EDT가 팝업을 받을 때까지 기다린다.
     * @param panel test panel / 시험 패널
     * @param count expected requests / 예상 요청 수
     * @throws Exception on failure / 실패 시 */
    private static void awaitRequests(Panel panel, int count) throws Exception {
        long until = System.nanoTime() + READY_NANOS;
        // 문서 큐에서 EDT로 보낸 요청이 도착할 때까지 기다린다.
        while (panel.requests < count && System.nanoTime() < until) {
            Thread.sleep(10);
        }
        Check.equal(count, panel.requests, "popup requests");
    }

    /** Waits for the EDT to install a decoded icon. / EDT가 디코딩한 아이콘을 설치할 때까지 기다린다.
     * @param item Swing item receiving the icon / 아이콘을 받을 Swing 항목
     * @throws Exception on failure / 실패 시 */
    private static void awaitIcon(final JMenuItem item) throws Exception {
        final Icon[] icon = new Icon[1];
        long until = System.nanoTime() + READY_NANOS;
        // 리소스 작업자가 끝나면 EDT에서 설치한 아이콘을 읽는다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Reads the current Swing icon. / 현재 Swing 아이콘을 읽는다. */
                public void run() {
                    icon[0] = item.getIcon();
                }
            });
            if (icon[0] != null) {
                return;
            }
            Thread.sleep(10);
        } while (System.nanoTime() < until);
        Check.notNull(icon[0], "decoded icon installed on the Swing item");
    }

    /** Waits for script results reported through the title. / 제목으로 보고되는 스크립트 결과를 기다린다.
     * @param panel browser component / 브라우저 컴포넌트
     * @param expected expected title / 예상 제목
     * @throws Exception on failure / 실패 시 */
    private static void awaitTitle(Panel panel, String expected) throws Exception {
        long until = System.nanoTime() + READY_NANOS;
        // 문서 작업과 제목 갱신이 끝날 때까지 기다린다.
        while (!expected.equals(panel.getTitle()) && System.nanoTime() < until) {
            Thread.sleep(10);
        }
        Check.equal(expected, panel.getTitle(), "page-reported event result");
    }
}
