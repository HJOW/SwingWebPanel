package org.duckdns.hjow.swingwebpanel.core;

import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/**
 * The Fullscreen API through the real component (plan item P63-07-a): requests need a user action, the fullscreen element fills the
 * component, <code>:fullscreen</code>, the events and the promises follow the standard, the Escape key and the host leave fullscreen,
 * and frames need permission.
 * <p>
 * 실제 컴포넌트로 확인하는 Fullscreen API(계획 P63-07-a): 요청에는 사용자 조작이 필요하고, 전체 화면 요소가 컴포넌트를 채우며,
 * <code>:fullscreen</code>·이벤트·프라미스가 표준을 따르고, Esc 키와 호스트가 전체 화면을 끝내며, 프레임에는 권한이 필요하다.
 */
public final class FullscreenIntegrationTest {

    /** A panel that records what the extension point was told. / 확장 지점에 전달된 값을 기록하는 패널. */
    private static final class RecordingPanel extends SwingWebPanel {
        /** Serialization id. / 직렬화 식별자. */
        private static final long serialVersionUID = 1L;
        /** The values of the extension point, in order. / 확장 지점이 받은 값의 순서. */
        final List<Boolean> told = Collections.synchronizedList(new ArrayList<Boolean>());

        /** Records the state. / 상태를 기록한다.
         * @param fullscreen the new state / 새 상태 */
        @Override
        protected void fullscreenChanged(boolean fullscreen) {
            told.add(Boolean.valueOf(fullscreen));
        }
    }

    /** Creates the test suite. / 시험 모음을 만든다. */
    public FullscreenIntegrationTest() {
    }

    /**
     * A click makes an element fill the component with the specified events, and Escape ends it without a key event in the page.
     * <p>
     * 클릭으로 요소가 컴포넌트를 채우고 규정된 이벤트가 발생하며, Esc 는 페이지에 키 이벤트를 보내지 않고 끝낸다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testRequestEventsPaintingAndEscape() throws Exception {
        final RecordingPanel panel = panel(200, 120);
        final List<Boolean> properties = Collections.synchronizedList(new ArrayList<Boolean>());
        try {
            panel.addPropertyChangeListener(SwingWebPanel.PROPERTY_FULLSCREEN, new PropertyChangeListener() {
                /** Records the property values. / 속성 값을 기록한다.
                 * @param event the change / 변경 */
                public void propertyChange(PropertyChangeEvent event) {
                    properties.add((Boolean) event.getNewValue());
                }
            });
            panel.setContent("<!doctype html><style>html,body{margin:0;background:#fff}#box{width:60px;height:30px;background:#f00}</style>"
                    + "<div id=box onfullscreenchange=\"attribute=true\"></div>"
                    + "<script>var attribute=false,box=document.getElementById('box'),log=[];"
                    + "function note(s){log.push(s);document.title=log.join('|');}"
                    + "document.addEventListener('fullscreenchange',function(e){var f=document.fullscreenElement;"
                    + "note('doc:'+(f?f.id:'none')+':'+(e.target===box)+':'+e.bubbles+e.composed+e.isTrusted);});"
                    + "box.addEventListener('fullscreenchange',function(){note('box:'+box.matches(':fullscreen')+box.matches(':modal'));});"
                    + "box.onclick=function(){box.requestFullscreen().then(function(){note('ok:'+document.fullscreen);},"
                    + "function(e){note('no:'+e.name);});};"
                    + "addEventListener('keydown',function(e){note('key:'+e.key);});"
                    + "addEventListener('keyup',function(e){if(e.key!=='Escape')note('attr:'+attribute);});note('ready');</script>", "text/html");
            awaitTitle(panel, "ready");
            FrameTestSupport.awaitPixel(panel, 10, 10, 0xFF0000, "before the request");
            FrameTestSupport.awaitPixel(panel, 150, 100, 0xFFFFFF, "outside the box");
            FrameTestSupport.click(panel, 10, 10);
            awaitTitle(panel, "ready|ok:true|box:truetrue|doc:box:true:truetruetrue");
            FrameTestSupport.awaitPixel(panel, 150, 100, 0xFF0000, "the element fills the component");
            FrameTestSupport.awaitPixel(panel, 199, 119, 0xFF0000, "the last pixel");
            awaitState(panel, true);
            escape(panel);
            // Esc 의 keydown 은 페이지에 가지 않고, keyup 만 남는다(콘텐츠 속성 처리기는 실행되지 않는다).
            awaitLog(panel, "|box:falsefalse|doc:none:true:truetruetrue");
            Check.isTrue(!panel.getTitle().contains("key:"), "no keydown for Escape: " + panel.getTitle());
            FrameTestSupport.awaitPixel(panel, 150, 100, 0xFFFFFF, "back to the page");
            awaitState(panel, false);
            Check.equal("[true, false]", panel.told.toString(), "extension point");
            Check.equal("[true, false]", properties.toString(), "property changes");
            // 전체 화면이 아닐 때의 키는 평소처럼 keydown 이 간다.
            key(panel, KeyEvent.VK_A, 'a');
            awaitTitle(panel, "ready|ok:true|box:truetrue|doc:box:true:truetruetrue|box:falsefalse|doc:none:true:truetruetrue|key:a|attr:false");
        } finally {
            panel.dispose();
        }
    }

    /**
     * Requests without a user action, of a dialog, of a detached element or with bad options fail with a <code>TypeError</code> and the
     * <code>fullscreenerror</code> event, and <code>exitFullscreen()</code> outside fullscreen fails.
     * <p>
     * 사용자 조작이 없거나, 대화상자·분리된 요소이거나, 옵션이 잘못된 요청은 <code>TypeError</code> 와 <code>fullscreenerror</code> 로 실패하고,
     * 전체 화면이 아닐 때의 <code>exitFullscreen()</code> 도 실패한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testRefusedRequests() throws Exception {
        final RecordingPanel panel = panel(200, 120);
        try {
            panel.setContent("<!doctype html><div id=box>x</div><dialog id=dlg open>d</dialog><script>var out=[],errors=[];"
                    + "var box=document.getElementById('box'),dlg=document.getElementById('dlg');"
                    + "document.onfullscreenerror=function(e){errors.push(e.target.id||e.target.nodeName);};"
                    + "function attempt(name,p){return p.then(function(){out.push(name+':ok')},function(e){out.push(name+':'+e.name)});}"
                    + "attempt('gesture',box.requestFullscreen())"
                    + ".then(function(){return attempt('exit',document.exitFullscreen());})"
                    + ".then(function(){return attempt('ui',box.requestFullscreen({navigationUI:'bad'}));})"
                    + ".then(function(){return attempt('lock',box.requestFullscreen({keyboardLock:'all'}));})"
                    + ".then(function(){return attempt('options',box.requestFullscreen(1));})"
                    + ".then(function(){return attempt('dialog',dlg.requestFullscreen());})"
                    + ".then(function(){return attempt('detached',document.createElement('div').requestFullscreen());})"
                    + ".then(function(){setTimeout(function(){document.title=out.join(',')+';'+errors.sort().join(',')+';'"
                    + "+document.fullscreenEnabled+document.fullscreen+(document.fullscreenElement===null)+typeof document.onfullscreenchange;},100);});"
                    + "</script>", "text/html");
            awaitTitle(panel, "gesture:TypeError,exit:TypeError,ui:TypeError,lock:TypeError,options:TypeError,dialog:TypeError,"
                    + "detached:TypeError;#document,box,dlg;truefalsetrueobject");
            awaitState(panel, false);
            Check.equal("[]", panel.told.toString(), "nothing was told");
        } finally {
            panel.dispose();
        }
    }

    /**
     * Fullscreen elements stack: leaving returns to the previous one; a removed element ends it; the root element can be fullscreen;
     * the host can end it.
     * <p>
     * 전체 화면 요소는 겹쳐 쌓인다: 끝내면 앞 요소로 돌아간다. 제거된 요소는 끝난다. 루트 요소도 전체 화면이 될 수 있다. 호스트가 끝낼 수 있다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testStackRemovalRootAndHostExit() throws Exception {
        final RecordingPanel panel = panel(200, 120);
        try {
            panel.setContent("<!doctype html><html id=root><style>html,body{margin:0;height:100%}html{background:#fff}#a{width:80px;height:40px;background:#f00}"
                    + "#b{width:20px;height:20px;background:#00f}:root:fullscreen{background:#0f0}</style>"
                    + "<div id=a><div id=b></div></div><script>var step=0,a=document.getElementById('a'),b=document.getElementById('b');"
                    + "document.onfullscreenchange=function(){var f=document.fullscreenElement;document.title=step+':'+(f?f.id:'none');};"
                    + "document.onclick=function(){step++;if(step===1)a.requestFullscreen();else if(step===2)b.requestFullscreen();"
                    + "else if(step===3)document.exitFullscreen();else if(step===4)a.remove();"
                    + "else document.documentElement.requestFullscreen();};document.title='ready';</script>", "text/html");
            awaitTitle(panel, "ready");
            FrameTestSupport.click(panel, 10, 10);
            awaitTitle(panel, "1:a");
            FrameTestSupport.awaitPixel(panel, 150, 100, 0xFF0000, "a fills the component");
            FrameTestSupport.click(panel, 10, 10);
            awaitTitle(panel, "2:b");
            FrameTestSupport.awaitPixel(panel, 150, 100, 0x0000FF, "b is above a");
            FrameTestSupport.click(panel, 150, 100);
            awaitTitle(panel, "3:a");
            FrameTestSupport.awaitPixel(panel, 150, 100, 0xFF0000, "back to a");
            awaitState(panel, true);
            FrameTestSupport.click(panel, 150, 100);
            awaitTitle(panel, "4:none");
            FrameTestSupport.awaitPixel(panel, 150, 100, 0xFFFFFF, "the removed element left");
            awaitState(panel, false);
            FrameTestSupport.click(panel, 150, 100);
            awaitTitle(panel, "5:root");
            awaitState(panel, true);
            FrameTestSupport.awaitPixel(panel, 150, 100, 0x00FF00, "the root element matches :fullscreen and stays in the flow");
            panel.exitFullscreen();
            awaitTitle(panel, "5:none");
            awaitState(panel, false);
            Check.equal("[true, false, true, false]", panel.told.toString(), "extension point");
        } finally {
            panel.dispose();
        }
    }

    /**
     * A navigation, disabling JavaScript and <code>clean()</code> end fullscreen and tell the host.
     * <p>
     * 이동, JavaScript 끄기, <code>clean()</code> 은 전체 화면을 끝내고 호스트에 알린다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testLeavingThePageEndsFullscreen() throws Exception {
        final RecordingPanel panel = panel(200, 120);
        try {
            panel.setContent(leavingPage(1), "text/html");
            awaitTitle(panel, "ready1");
            FrameTestSupport.click(panel, 10, 10);
            awaitState(panel, true);
            panel.setContent("<title>next</title><style>body{margin:0;background:#fff}</style>", "text/html");
            awaitTitle(panel, "next");
            awaitState(panel, false);
            panel.setContent(leavingPage(2), "text/html");
            awaitTitle(panel, "ready2");
            FrameTestSupport.click(panel, 10, 10);
            awaitState(panel, true);
            FrameTestSupport.awaitPixel(panel, 150, 100, 0xFF0000, "fullscreen again");
            panel.setJavascriptEnabled(false);
            awaitState(panel, false);
            FrameTestSupport.awaitPixel(panel, 150, 100, 0xFFFFFF, "scripts off leaves fullscreen");
            panel.setJavascriptEnabled(true);
            panel.setContent(leavingPage(3), "text/html");
            awaitTitle(panel, "ready3");
            FrameTestSupport.click(panel, 10, 10);
            awaitState(panel, true);
            panel.clean();
            awaitState(panel, false);
            Check.equal("[true, false, true, false, true, false]", panel.told.toString(), "extension point");
        } finally {
            panel.dispose();
        }
    }

    /**
     * An element of a frame makes the frame fullscreen in its parent; Escape and <code>exitFullscreen()</code> of the child leave both.
     * <p>
     * 프레임의 요소는 부모에서 프레임을 전체 화면으로 만든다. Esc 와 자식의 <code>exitFullscreen()</code> 은 둘 다 끝낸다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testFramePropagatesToItsParent() throws Exception {
        final RecordingPanel panel = panel(200, 120);
        TestHttpServer server = new TestHttpServer();
        try {
            // 같은 오리진의 문서 사이에서만 부모의 함수를 부를 수 있으므로 실제 HTTP 페이지로 시험한다.
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><style>html,body{margin:0;background:#fff}iframe{border:0;width:100px;height:60px;display:block}</style>"
                    + "<script>var log=[];function note(s){log.push(s);document.title=log.join('|');}"
                    + "document.onfullscreenchange=function(){var f=document.fullscreenElement;note('parent:'+(f?f.id:'none'));};</script>"
                    + "<iframe id=f srcdoc=\"<body style='margin:0;background:#fff'><div id=d style='width:50px;height:20px;background:#00f'></div>"
                    + "<script>var d=document.getElementById('d');document.onfullscreenchange=function(){"
                    + "parent.note('child:'+(document.fullscreenElement?'d':'none'));};document.onclick=function(){"
                    + "if(document.fullscreenElement)document.exitFullscreen();else d.requestFullscreen();};parent.note('ready');</script>\"></iframe>"));
            server.start();
            panel.setPage(server.url("/page"));
            awaitTitle(panel, "ready");
            FrameTestSupport.awaitPixel(panel, 10, 10, 0x0000FF, "the frame shows");
            FrameTestSupport.click(panel, 10, 10);
            awaitTitle(panel, "ready|parent:f|child:d");
            FrameTestSupport.awaitPixel(panel, 150, 100, 0x0000FF, "the element of the frame fills the component");
            escape(panel);
            awaitTitle(panel, "ready|parent:f|child:d|parent:none|child:none");
            FrameTestSupport.awaitPixel(panel, 150, 100, 0xFFFFFF, "left");
            FrameTestSupport.awaitPixel(panel, 10, 10, 0x0000FF, "the frame shows again");
            FrameTestSupport.click(panel, 10, 10);
            awaitTitle(panel, "ready|parent:f|child:d|parent:none|child:none|parent:f|child:d");
            FrameTestSupport.click(panel, 150, 100);
            awaitTitle(panel, "ready|parent:f|child:d|parent:none|child:none|parent:f|child:d|parent:none|child:none");
            awaitState(panel, false);
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /**
     * A cross-origin frame needs <code>allowfullscreen</code> or <code>allow="fullscreen"</code>, and the <code>Permissions-Policy</code>
     * header can forbid fullscreen.
     * <p>
     * 교차 오리진 프레임에는 <code>allowfullscreen</code> 이나 <code>allow="fullscreen"</code> 이 필요하고, <code>Permissions-Policy</code> 헤더는
     * 전체 화면을 금지할 수 있다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testFramePermissions() throws Exception {
        TestHttpServer server = new TestHttpServer();
        final RecordingPanel panel = panel(300, 200);
        try {
            server.routeFixed("/child", TestHttpServer.Response.html("<script>parent.postMessage(location.hash+':'+document.fullscreenEnabled,'*')</script>"));
            server.routeFixed("/denied", TestHttpServer.Response.html("<script>document.title=document.fullscreenEnabled+''</script>")
                    .header("Permissions-Policy", "fullscreen=()"));
            server.start();
            String child = server.url("/child").replace("localhost", "127.0.0.1");
            server.routeFixed("/page", TestHttpServer.Response.html("<script>var seen=[];addEventListener('message',function(e){seen.push(e.data);"
                    + "if(seen.length===4)document.title=seen.sort().join(',');});</script>"
                    + "<iframe src=\"" + child + "#plain\"></iframe>"
                    + "<iframe src=\"" + child + "#old\" allowfullscreen></iframe>"
                    + "<iframe src=\"" + child + "#new\" allow=\"fullscreen\"></iframe>"
                    + "<iframe src=\"" + child + "#off\" allow=\"fullscreen 'self'\" allowfullscreen></iframe>"));
            panel.setPage(server.url("/page"));
            awaitTitle(panel, "#new:true,#off:false,#old:true,#plain:false");
            panel.setPage(server.url("/denied"));
            awaitTitle(panel, "false");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Builds a page whose element goes fullscreen when it is clicked; the title tells which load it is. / 클릭하면 요소가 전체 화면이 되는 페이지. 제목이 몇 번째 로드인지 알려 준다.
     * @param load the number of the load / 로드 번호
     * @return the page / 페이지 */
    private static String leavingPage(int load) {
        return "<!doctype html><style>body{margin:0;background:#fff}#a{width:80px;height:40px;background:#f00}</style>"
                + "<div id=a onclick=\"this.requestFullscreen()\"></div><script>document.title='ready" + load + "';</script>";
    }

    /** Creates a sized recording panel on the EDT. / EDT에서 크기를 정한 기록 패널을 만든다.
     * @param width the width / 너비
     * @param height the height / 높이
     * @return the panel / 패널
     * @throws Exception on EDT failure / EDT 실패 시 */
    private static RecordingPanel panel(final int width, final int height) throws Exception {
        final RecordingPanel[] result = new RecordingPanel[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Creates the panel. / 패널을 만든다. */
            public void run() {
                result[0] = new RecordingPanel();
                result[0].setSize(width, height);
            }
        });
        return result[0];
    }

    /** Sends an Escape key press and release. / Escape 의 누름과 뗌을 보낸다.
     * @param panel the component / 컴포넌트
     * @throws Exception on EDT failure / EDT 실패 시 */
    private static void escape(SwingWebPanel panel) throws Exception {
        key(panel, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED);
    }

    /** Sends a key press and release to the keyboard listener of the component. / 컴포넌트의 키 리스너에 누름과 뗌을 보낸다.
     * @param panel the component / 컴포넌트
     * @param code AWT key code / AWT 키 코드
     * @param character the key character / 키 문자
     * @throws Exception on EDT failure / EDT 실패 시 */
    private static void key(final SwingWebPanel panel, final int code, final char character) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Delivers the two events. / 두 이벤트를 전달한다. */
            public void run() {
                long now = System.currentTimeMillis();
                // 헤드리스 환경에서도 컴포넌트의 키 처리 진입점을 사용한다.
                for (KeyListener listener : panel.getKeyListeners()) {
                    if (listener instanceof PageKeyboard) {
                        listener.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, now, 0, code, character));
                        listener.keyReleased(new KeyEvent(panel, KeyEvent.KEY_RELEASED, now, 0, code, character));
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
        long until = System.nanoTime() + 20000000000L;
        // 문서 작업이 끝나 제목이 바뀔 때까지 기다린다.
        while (!expected.equals(panel.getTitle()) && System.nanoTime() < until) {
            Thread.sleep(10);
        }
        Check.equal(expected, panel.getTitle(), "page log");
    }

    /** Waits until the title contains a text. / 제목에 글이 포함될 때까지 기다린다.
     * @param panel the component / 컴포넌트
     * @param part expected part / 예상 부분
     * @throws Exception on failure / 실패 시 */
    private static void awaitLog(SwingWebPanel panel, String part) throws Exception {
        long until = System.nanoTime() + 20000000000L;
        // 문서 작업이 끝날 때까지 기다린다.
        while (!panel.getTitle().contains(part) && System.nanoTime() < until) {
            Thread.sleep(10);
        }
        Check.isTrue(panel.getTitle().contains(part), "expected " + part + " in " + panel.getTitle());
    }

    /** Waits for the fullscreen state of the component, including the announcement on the EDT. / EDT 통지를 포함한 컴포넌트의 전체 화면 상태를 기다린다.
     * @param panel the component / 컴포넌트
     * @param expected expected state / 예상 상태
     * @throws Exception on failure / 실패 시 */
    private static void awaitState(final RecordingPanel panel, boolean expected) throws Exception {
        long until = System.nanoTime() + 20000000000L;
        // 상태가 바뀌고 확장 지점까지 알려질 때까지 기다린다.
        while (System.nanoTime() < until) {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Lets queued announcements run. / 예약한 알림이 실행되게 한다. */
                public void run() {
                }
            });
            boolean told = !panel.told.isEmpty() && panel.told.get(panel.told.size() - 1).booleanValue();
            if (panel.isFullscreen() == expected && told == expected) {
                return;
            }
            Thread.sleep(10);
        }
        Check.equal(Boolean.valueOf(expected), Boolean.valueOf(panel.isFullscreen()), "fullscreen state, told " + panel.told);
    }
}
