package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises the legacy author menu through Swing and the document queue.
 * Swing과 문서 큐를 통해 옛 작성자 메뉴를 검증한다. */
public final class LegacyContextMenuIntegrationTest {

    /** Gives the subject a fixed rectangle and a color to detect when layout is ready. / 대상에 고정된 사각형과 배치 준비를 판별할 색을 준다. */
    private static final String SUBJECT = "<!doctype html><style>body{margin:0}"
            + "#target{width:100px;height:60px;background:#ff0000}</style><div id=target></div>";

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
            popup = authorMenu;
            requests++;
            return authorMenu;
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
        final BufferedImage image = new BufferedImage(240, 140, BufferedImage.TYPE_INT_RGB);
        long until = System.nanoTime() + 5000000000L;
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
            if (image.getRGB(20, 20) == 0xffff0000) {
                return;
            }
            Thread.sleep(10);
        } while (System.nanoTime() < until);
        Check.equal(0xffff0000, image.getRGB(20, 20), "the context-menu subject is rendered");
    }

    /** Waits for the EDT to receive the popup. / EDT가 팝업을 받을 때까지 기다린다.
     * @param panel test panel / 시험 패널
     * @param count expected requests / 예상 요청 수
     * @throws Exception on failure / 실패 시 */
    private static void awaitRequests(Panel panel, int count) throws Exception {
        long until = System.nanoTime() + 5000000000L;
        // 문서 큐에서 EDT로 보낸 요청이 도착할 때까지 기다린다.
        while (panel.requests < count && System.nanoTime() < until) {
            Thread.sleep(10);
        }
        Check.equal(count, panel.requests, "popup requests");
    }

    /** Waits for script results reported through the title. / 제목으로 보고되는 스크립트 결과를 기다린다.
     * @param panel browser component / 브라우저 컴포넌트
     * @param expected expected title / 예상 제목
     * @throws Exception on failure / 실패 시 */
    private static void awaitTitle(Panel panel, String expected) throws Exception {
        long until = System.nanoTime() + 5000000000L;
        // 문서 작업과 제목 갱신이 끝날 때까지 기다린다.
        while (!expected.equals(panel.getTitle()) && System.nanoTime() < until) {
            Thread.sleep(10);
        }
        Check.equal(expected, panel.getTitle(), "page-reported event result");
    }
}
