package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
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
            panel.setContent("<!doctype html><style>body{margin:0}dialog{position:absolute;margin:0;left:0;top:0;"
                    + "width:60px;height:45px;border:0;padding:0;background:#ff0000;color:#ff0000}</style>"
                    + "<dialog open closedby=closerequest>content</dialog>", "text/html");
            awaitPixel(panel, 0xFF0000);
            escape(panel);
            awaitPixel(panel, 0xFFFFFF);
        } finally {
            panel.dispose();
        }
    }

    /** Sends an Escape key press and release on the EDT. / EDT에서 Escape의 누름과 뗌을 보낸다.
     * @param panel the component / 컴포넌트
     * @throws Exception on EDT failure / EDT 실패 시 */
    private static void escape(final SwingWebPanel panel) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Delivers the two key events to the registered listener. / 등록된 리스너에 두 키 이벤트를 전달한다. */
            public void run() {
                long now = System.currentTimeMillis();
                // 실제 포커스가 없는 헤드리스 환경에서도 컴포넌트의 키 처리 진입점을 사용한다.
                for (KeyListener listener : panel.getKeyListeners()) {
                    if (listener instanceof PageKeyboard) {
                        listener.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, now, 0, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
                        listener.keyReleased(new KeyEvent(panel, KeyEvent.KEY_RELEASED, now, 0, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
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
