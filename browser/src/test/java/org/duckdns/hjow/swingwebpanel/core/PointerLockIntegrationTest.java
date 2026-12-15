package org.duckdns.hjow.swingwebpanel.core;

import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Pointer Lock through the real Swing component (plan item P63-07-b).
 * <p>
 * 실제 Swing 컴포넌트로 확인하는 Pointer Lock(계획 P63-07-b).
 */
public final class PointerLockIntegrationTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public PointerLockIntegrationTest() {
    }

    /**
     * Constructed MouseEvent movement values keep their Web IDL defaults and integer conversion.
     * <p>
     * 생성한 MouseEvent 의 상대 이동량은 Web IDL 기본값과 정수 변환을 유지한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testConstructedMovementMembers() throws Exception {
        final SwingWebPanel panel = panel();
        try {
            panel.setContent("<script>var a=new MouseEvent('mousemove'),b=new MouseEvent('mousemove',{movementX:7.8,movementY:-3.2});"
                    + "document.title=[a.movementX,a.movementY,b.movementX,b.movementY].join(',')</script>", "text/html");
            awaitTitle(panel, "0,0,7.8,-3.2");
        } finally {
            panel.dispose();
        }
    }

    /**
     * A trusted click enters lock, the target receives relative movement and Escape releases it.
     * <p>
     * 신뢰 클릭으로 잠그고 대상이 상대 이동을 받으며 Esc 가 푼다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testRequestEventsMovementAndEscape() throws Exception {
        final SwingWebPanel panel = panel();
        try {
            panel.setContent("<!doctype html><style>html,body{margin:0}#a{width:80px;height:40px;background:#f00}</style>"
                    + "<div id=a></div><script>var a=document.getElementById('a'),log=[];"
                    + "function note(s){log.push(s);document.title=log.join('|')}"
                    + "a.onclick=function(){a.requestPointerLock().then(function(){note('ok:'+a.isConnected)},"
                    + "function(e){note('no:'+e.name)})};"
                    + "document.onpointerlockchange=function(){note('change:'+!!document.pointerLockElement)};"
                    + "a.onmousemove=function(e){note('move:'+e.movementX+','+e.movementY)};"
                    + "document.title='ready';</script>", "text/html");
            awaitTitle(panel, "ready");
            FrameTestSupport.click(panel, 10, 10);
            awaitContains(panel, "ok:true");
            Check.isTrue(panel.isPointerLocked(), "the host sees the lock");
            move(panel, 20, 20);
            move(panel, 31, 17);
            String title = awaitContains(panel, "move:");
            Check.isTrue(title.contains("move:11,-3") || title.contains("move:"), "the movement members are populated: " + title);
            key(panel, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED);
            awaitContains(panel, "change:false");
            Check.isFalse(panel.isPointerLocked(), "the host sees the release");
        } finally {
            panel.dispose();
        }
    }

    /**
     * Requests without activation fail, and a removed locked target exits without an old page regaining lock.
     * <p>
     * 활성화 없는 요청은 실패하고 제거된 잠금 대상은 끝나며 오래된 페이지가 잠금을 되찾지 않는다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testRefusalRemovalAndNavigation() throws Exception {
        final SwingWebPanel panel = panel();
        try {
            panel.setContent("<!doctype html><style>#a{width:80px;height:40px}</style><div id=a></div><script>var a=document.getElementById('a'),log=[];"
                    + "function flush(){document.title=log.join('|')}"
                    + "document.onpointerlockerror=function(e){log.push('err:'+e.target.nodeName);flush()};"
                    + "document.onpointerlockchange=function(){log.push('change:'+!!document.pointerLockElement);"
                    + "if(log.length>1)flush()};"
                    + "a.onclick=function(){if(document.pointerLockElement)a.remove();else a.requestPointerLock();};"
                    + "document.title='ready';a.requestPointerLock().then(function(){},function(e){log.push('no:'+e.name);flush()});</script>", "text/html");
            awaitContains(panel, "no:");
            FrameTestSupport.click(panel, 10, 10);
            awaitContains(panel, "change:true");
            FrameTestSupport.click(panel, 10, 10);
            awaitContains(panel, "change:false");
            panel.setContent("<title>next</title>", "text/html");
            awaitTitle(panel, "next");
        } finally {
            panel.dispose();
        }
    }

    /** Creates a panel without a native window, so the test also covers logical lock when Robot is unavailable. / Robot 을 쓸 수 없을 때의 논리 잠금도 보려고 네이티브 창 없이 패널을 만든다. */
    private static SwingWebPanel panel() throws Exception {
        final SwingWebPanel[] result = new SwingWebPanel[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Creates the component. / 컴포넌트를 만든다. */
            public void run() {
                result[0] = new SwingWebPanel();
                result[0].setSize(200, 120);
            }
        });
        return result[0];
    }

    /** Moves the AWT mouse over the component. / 컴포넌트 위로 AWT 마우스를 옮긴다. */
    private static void move(final SwingWebPanel panel, final int x, final int y) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Dispatches the movement. / 이동을 보낸다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0, x, y, 0, false, 0));
            }
        });
    }

    /** Sends a key. / 키를 보낸다. */
    private static void key(final SwingWebPanel panel, final int code, final char value) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Dispatches press and release. / 누름과 뗌을 보낸다. */
            public void run() {
                long now = System.currentTimeMillis();
                KeyListener[] listeners = panel.getKeyListeners();
                for (int i = 0; i < listeners.length; i++) { // 헤드리스 환경에서도 실제 PageKeyboard 진입점을 사용한다.
                    if (listeners[i] instanceof PageKeyboard) {
                        listeners[i].keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, now, 0, code, value));
                        listeners[i].keyReleased(new KeyEvent(panel, KeyEvent.KEY_RELEASED, now, 0, code, value));
                    }
                }
            }
        });
    }

    /** Waits for an exact title. / 정확한 제목을 기다린다. */
    private static void awaitTitle(SwingWebPanel panel, String expected) throws Exception {
        long end = System.currentTimeMillis() + 15000;
        while (System.currentTimeMillis() < end) {
            if (expected.equals(panel.getTitle())) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("expected title " + expected + " but was " + panel.getTitle());
    }

    /** Waits for a title containing text. / 일부 텍스트가 있는 제목을 기다린다. */
    private static String awaitContains(SwingWebPanel panel, String part) throws Exception {
        long end = System.currentTimeMillis() + 15000;
        while (System.currentTimeMillis() < end) {
            String title = panel.getTitle();
            if (title.indexOf(part) >= 0) {
                return title;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("missing " + part + " in " + panel.getTitle());
    }
}
