package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises dialog dismissal through Swing's regular input listeners. / Swing의 일반 입력 리스너를 통해 대화상자 닫기 조작을 검증한다. */
public final class DialogInteractionTest {

    /** Creates the test suite. / 시험 모음을 만든다. */
    public DialogInteractionTest() {
    }

    /** Checks the newest dialog's policy and both keyboard and cancel listener cancellation. / 마지막 대화상자의 정책, 키와 cancel 리스너의 취소를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testEscapePolicyAndCancellation() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setContent("<!doctype html><dialog id=a closedby=closerequest>first</dialog><dialog id=b closedby=none>second</dialog>"
                    + "<script>var a=document.getElementById('a'),b=document.getElementById('b'),aCount=0,bCount=0;"
                    + "var blockKey=false,blockCancel=false,step=0;"
                    + "function report(mark){document.title=mark+':'+a.open+':'+b.open+':'+aCount+':'+bCount;}"
                    + "a.oncancel=function(){aCount++};b.oncancel=function(e){bCount++;if(blockCancel)e.preventDefault();};"
                    + "addEventListener('keydown',function(e){if(blockKey&&e.key==='Escape')e.preventDefault();});"
                    + "addEventListener('keyup',function(e){if(e.key==='Escape')report('key'+(++step));});"
                    + "addEventListener('message',function(e){switch(e.data){case 'cancel':b.closedBy='closerequest';blockCancel=true;break;"
                    + "case 'keycancel':blockCancel=false;blockKey=true;break;case 'allow':blockKey=false;break;}report(e.data);});"
                    + "a.show();b.showModal();report('ready');</script>", "text/html");
            awaitTitle(panel, "ready:true:true:0:0");
            escape(panel);
            awaitTitle(panel, "key1:true:true:0:0");
            panel.postMessage("cancel");
            awaitTitle(panel, "cancel:true:true:0:0");
            escape(panel);
            awaitTitle(panel, "key2:true:true:0:1");
            panel.postMessage("keycancel");
            awaitTitle(panel, "keycancel:true:true:0:1");
            escape(panel);
            awaitTitle(panel, "key3:true:true:0:1");
            panel.postMessage("allow");
            awaitTitle(panel, "allow:true:true:0:1");
            escape(panel);
            awaitTitle(panel, "key4:true:false:0:2");
            escape(panel);
            awaitTitle(panel, "key5:false:false:1:2");
        } finally {
            panel.dispose();
        }
    }

    /** Closes a markup dialog with Escape when scripting is disabled. / 스크립트를 끄고도 Escape로 마크업 대화상자를 닫는다.
     * @throws Exception on failure / 실패 시 */
    public void testEscapeWithoutScripts() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setJavascriptEnabled(false);
            panel.setContent(dialogPage("<dialog open closedby=closerequest>content</dialog>"), "text/html");
            awaitPixel(panel, 0xFF0000);
            escape(panel);
            awaitPixel(panel, 0xFFFFFF);
        } finally {
            panel.dispose();
        }
    }

    /** Exercises an outside gesture on a modal backdrop, including cancellation. / 모달 배경막의 바깥 포인터 조작과 취소를 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testBackdropDismissalRequiresMatchingOutsideGesture() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setContent(dialogPage("<dialog id=d closedby=any>content</dialog>")
                    + "<script>var d=document.getElementById('d'),steps=0,cancels=0,block=true;"
                    + "d.oncancel=function(e){cancels++;if(block)e.preventDefault();};"
                    + "addEventListener('pointerup',function(){document.title='up'+(++steps)+':'+d.open+':'+cancels;});"
                    + "addEventListener('message',function(e){d.closedBy=e.data;block=false;document.title=e.data;});"
                    + "d.showModal();document.title='ready';</script>", "text/html");
            awaitTitle(panel, "ready");
            awaitPixel(panel, 0xFF0000);
            pointer(panel, 20, 35, 20, 35);
            awaitTitle(panel, "up1:true:0");
            pointer(panel, 20, 35, 120, 75);
            awaitTitle(panel, "up2:true:0");
            pointer(panel, 120, 75, 120, 75);
            awaitTitle(panel, "up3:true:1");
            panel.postMessage("closerequest");
            awaitTitle(panel, "closerequest");
            pointer(panel, 120, 75, 120, 75);
            awaitTitle(panel, "up4:true:1");
            panel.postMessage("any");
            awaitTitle(panel, "any");
            pointer(panel, 120, 75, 130, 75);
            awaitTitle(panel, "up5:false:2");
            awaitPixel(panel, 0xFFFFFF);
        } finally {
            panel.dispose();
        }
    }

    /** Dismisses a non-modal markup dialog via an outside click without JavaScript. / JavaScript 없이 바깥 클릭으로 마크업 비모달 대화상자를 닫는다.
     * @throws Exception on failure / 실패 시 */
    public void testOutsideDismissalWithoutScripts() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setJavascriptEnabled(false);
            panel.setContent(dialogPage("<dialog open closedby=any>content</dialog>"), "text/html");
            awaitPixel(panel, 0xFF0000);
            pointer(panel, 120, 75, 120, 75);
            awaitPixel(panel, 0xFFFFFF);
        } finally {
            panel.dispose();
        }
    }

    /** Blocks background focus and clicks even when the backdrop cannot receive pointer events. / 배경막의 포인터 이벤트를 꺼도 바깥 포커스와 클릭을 막는다.
     * @throws Exception on failure / 실패 시 */
    public void testModalBlocksBackgroundFocusAndClicks() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setContent(dialogPage("<style id=back></style><button id=b style='position:absolute;left:80px;top:10px;width:50px'>bg</button>"
                    + "<dialog id=d closedby=none>content</dialog>")
                    + "<script>var d=document.getElementById('d'),b=document.getElementById('b'),clicks=0;"
                    + "b.onclick=function(){clicks++;};d.showModal();document.title='ready';"
                    + "addEventListener('message',function(e){if(e.data==='nohit')document.getElementById('back').textContent="
                    + "'dialog::backdrop{pointer-events:none}';if(e.data==='any')d.closedBy='any';"
                    + "if(e.data==='focus')b.focus();document.title=e.data+':'+d.open+':'+clicks+':'"
                    + "+(document.elementFromPoint(100,20)===d)+':'+(document.activeElement===b);});</script>", "text/html");
            awaitTitle(panel, "ready");
            awaitPixel(panel, 0xFF0000);
            pointer(panel, 100, 20, 100, 20);
            panel.postMessage("focus");
            awaitTitle(panel, "focus:true:0:true:false");
            panel.postMessage("nohit");
            awaitTitle(panel, "nohit:true:0:true:false");
            pointer(panel, 100, 20, 100, 20);
            panel.postMessage("focus");
            awaitTitle(panel, "focus:true:0:true:false");
            panel.postMessage("any");
            awaitTitle(panel, "any:true:0:true:false");
            pointer(panel, 100, 20, 100, 20);
            panel.postMessage("closed");
            awaitTitle(panel, "closed:false:0:false:false");
            pointer(panel, 100, 20, 100, 20);
            panel.postMessage("focus");
            awaitTitle(panel, "focus:false:1:false:true");
        } finally {
            panel.dispose();
        }
    }

    /** Focuses the right control, cycles inside modals and restores nested opening focus. / 올바른 컨트롤에 포커스를 주고 모달 안에서 순환하며 중첩 열기 전 포커스를 복원한다.
     * @throws Exception on failure / 실패 시 */
    public void testModalFocusDelegationTabCycleAndRestore() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setContent(dialogPage("<button id=original>out</button><dialog id=a><input autofocus style='display:none'>"
                    + "<button id=first>1</button><button id=second autofocus>2</button></dialog><dialog id=b></dialog>")
                    + "<script>var a=document.getElementById('a'),b=document.getElementById('b'),step=0;"
                    + "function report(mark){document.title=mark+':'+document.activeElement.id;}"
                    + "addEventListener('keyup',function(){report('key'+(++step));});"
                    + "addEventListener('message',function(e){if(e.data==='nested')b.showModal();else a.close();report(e.data);});"
                    + "document.getElementById('original').focus();a.showModal();report('ready');</script>", "text/html");
            awaitTitle(panel, "ready:second");
            awaitPixel(panel, 0xFF0000);
            key(panel, KeyEvent.VK_TAB, '\t', 0);
            awaitTitle(panel, "key1:first");
            key(panel, KeyEvent.VK_TAB, '\t', KeyEvent.SHIFT_DOWN_MASK);
            awaitTitle(panel, "key2:second");
            panel.postMessage("nested");
            awaitTitle(panel, "nested:b");
            key(panel, KeyEvent.VK_TAB, '\t', 0);
            awaitTitle(panel, "key3:b");
            escape(panel);
            awaitTitle(panel, "key4:second");
            panel.postMessage("close");
            awaitTitle(panel, "close:original");
        } finally {
            panel.dispose();
        }
    }

    /** Provides a known rectangle for a dialog over a white page. / 흰 페이지 위 대화상자의 위치와 크기를 고정한다.
     * @param dialog HTML dialog markup / HTML 대화상자 마크업
     * @return the test page / 시험 페이지 */
    private static String dialogPage(String dialog) {
        return "<!doctype html><style>body{margin:0;min-height:90px}dialog{position:absolute;margin:0;left:0;top:0;"
                + "width:60px;height:45px;border:0;padding:0;background:#ff0000;color:#ff0000}</style>" + dialog;
    }

    /** Sends the pointer press and release to the Swing component. / Swing 컴포넌트에 포인터 누름과 뗌을 보낸다.
     * @param panel the component / 컴포넌트
     * @param startX press x coordinate / 누른 x 좌표
     * @param startY press y coordinate / 누른 y 좌표
     * @param endX release x coordinate / 뗀 x 좌표
     * @param endY release y coordinate / 뗀 y 좌표
     * @throws Exception on EDT failure / EDT 실패 시 */
    private static void pointer(final SwingWebPanel panel, final int startX, final int startY, final int endX, final int endY)
            throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Sends the gesture through the installed mouse listeners. / 설치된 마우스 리스너로 포인터 조작을 전달한다. */
            public void run() {
                long now = System.currentTimeMillis();
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, now, MouseEvent.BUTTON1_DOWN_MASK,
                        startX, startY, 1, false, MouseEvent.BUTTON1));
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, now, 0, endX, endY, 1, false, MouseEvent.BUTTON1));
                if (startX == endX && startY == endY) {
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, now, 0, endX, endY, 1, false, MouseEvent.BUTTON1));
                }
            }
        });
    }

    /** Sends an Escape key press and release on the EDT. / EDT에서 Escape의 누름과 뗌을 보낸다.
     * @param panel the component / 컴포넌트
     * @throws Exception on EDT failure / EDT 실패 시 */
    private static void escape(final SwingWebPanel panel) throws Exception {
        key(panel, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED, 0);
    }

    /** Sends a key press and release with the chosen modifiers. / 지정한 보조 키와 함께 키 누름과 뗌을 보낸다.
     * @param panel the component / 컴포넌트
     * @param code AWT key code / AWT 키 코드
     * @param character the key character / 키 문자
     * @param modifiers keyboard modifiers / 키보드 보조 키
     * @throws Exception on EDT failure / EDT 실패 시 */
    private static void key(final SwingWebPanel panel, final int code, final char character, final int modifiers) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Delivers the two key events to the registered listener. / 등록된 리스너에 두 키 이벤트를 전달한다. */
            public void run() {
                long now = System.currentTimeMillis();
                // 실제 포커스가 없는 헤드리스 환경에서도 컴포넌트의 키 처리 진입점을 사용한다.
                for (KeyListener listener : panel.getKeyListeners()) {
                    if (listener instanceof PageKeyboard) {
                        listener.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, now, modifiers, code, character));
                        listener.keyReleased(new KeyEvent(panel, KeyEvent.KEY_RELEASED, now, modifiers, code, character));
                    }
                }
            }
        });
    }

    /** Waits for a page-side result reported through the title. / 페이지가 제목으로 보고한 결과를 기다린다.
     * @param panel the component / 컴포넌트
     * @param expected expected title / 예상 제목
     * @throws Exception on failure / 실패 시 */
    private static void awaitTitle(SwingWebPanel panel, String expected) throws Exception {
        long until = System.nanoTime() + 5000000000L;
        // 문서 큐가 시험 키 입력을 모두 처리할 때까지 기다린다.
        while (!expected.equals(panel.getTitle()) && System.nanoTime() < until) {
            Thread.sleep(10);
        }
        Check.equal(expected, panel.getTitle(), "dialog state and cancel events");
    }

    /** Waits for the color of the dialog area in a Swing painting. / Swing으로 그린 대화상자 영역의 색을 기다린다.
     * @param panel the component / 컴포넌트
     * @param expected expected RGB value / 예상 RGB 값
     * @throws Exception on failure / 실패 시 */
    private static void awaitPixel(final SwingWebPanel panel, int expected) throws Exception {
        final int[] pixel = new int[1];
        long until = System.nanoTime() + 5000000000L;
        // 비동기 배치의 그림에서 대화상자 바탕을 확인한다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Paints the browser to an offscreen image. / 브라우저를 화면 밖 이미지로 그린다. */
                public void run() {
                    BufferedImage image = new BufferedImage(140, 90, BufferedImage.TYPE_INT_RGB);
                    panel.setSize(140, 90);
                    Graphics2D graphics = image.createGraphics();
                    try {
                        panel.paint(graphics);
                    } finally {
                        graphics.dispose();
                    }
                    pixel[0] = image.getRGB(20, 35) & 0xffffff;
                }
            });
            if (pixel[0] == expected) {
                return;
            }
            Thread.sleep(10);
        } while (System.nanoTime() < until);
        Check.equal(expected, pixel[0], "dialog pixel");
    }
}
