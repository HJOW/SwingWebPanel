package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Map;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/**
 * CSS animations through the real component and real HTTP (plan item P10-07): an animation runs without any input (the page schedules
 * its frames and renders again), a transition that a script starts moves the painted result, the <code>animationend</code> event reaches
 * a script listener, the animations go on when JavaScript is disabled (they are CSS, not script), and the frame timer thread ends when the
 * component is disposed.
 * <p>
 * 실제 컴포넌트와 실제 HTTP 로 확인하는 CSS 애니메이션(계획 P10-07): 애니메이션은 입력 없이 실행되고(페이지가 프레임을 예약해 다시 렌더링한다), 스크립트가 시작한 전환은
 * 그려진 결과를 움직이며, <code>animationend</code> 이벤트는 스크립트 리스너에 도달하고, JavaScript 를 꺼도 애니메이션은 계속되며(CSS 이지 스크립트가 아니다),
 * 컴포넌트를 폐기하면 프레임 타이머 스레드가 끝난다.
 */
public class AnimationIntegrationTest {

    /** The page: a red 40 by 40 square that fades out in 2 s, a script listener for the end of the animation. 600 ms 에 사라지는 빨간 40x40 사각형과 애니메이션 끝의 스크립트 리스너가 있는 페이지. */
    private static final String PAGE = "<!doctype html><html><head><style>body{margin:0}"
            + "@keyframes fade{from{opacity:1} to{opacity:0}}"
            + "#a{width:40px;height:40px;background:#f00;animation:fade 2s linear forwards}</style></head><body><div id=a></div>"
            + "<script>document.getElementById('a').addEventListener('animationend',function(e){sessionStorage.setItem('ended',e.type + ':' + e.animationName + ':' + (e instanceof AnimationEvent) + ':' + (e instanceof Event) + ':' + e.elapsedTime + ':' + e.bubbles);});</script></body></html>";

    /**
     * Creates the suite (required by the runner).
     * <p>
     * 스위트를 만든다(실행기가 필요로 함).
     */
    public AnimationIntegrationTest() {
    }

    /**
     * Creates the component on the EDT.
     * <p>
     * EDT 에서 컴포넌트를 만든다.
     *
     * @return the component / 컴포넌트
     * @throws Exception if the EDT fails / EDT 가 실패하면
     */
    private static SwingWebPanel newPanel() throws Exception {
        final SwingWebPanel[] result = new SwingWebPanel[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /**
             * Creates the component.
             * <p>
             * 컴포넌트를 만든다.
             */
            public void run() {
                result[0] = new SwingWebPanel();
                result[0].setSize(200, 100);
            }
        });
        return result[0];
    }

    /**
     * Paints the component and returns the color of a pixel inside the square.
     * <p>
     * 컴포넌트를 그리고 사각형 안 한 픽셀의 색을 반환한다.
     *
     * @param panel the component / 컴포넌트
     * @return 0xRRGGBB / 0xRRGGBB
     * @throws Exception if the EDT fails / EDT 가 실패하면
     */
    private static int pixel(final SwingWebPanel panel) throws Exception {
        final BufferedImage img = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(new Runnable() {
            /**
             * Paints the component on a white image.
             * <p>
             * 흰 이미지에 컴포넌트를 그린다.
             */
            public void run() {
                Graphics2D g = img.createGraphics();
                try {
                    g.setColor(Color.WHITE);
                    g.fillRect(0, 0, 200, 100);
                    panel.paint(g);
                } finally {
                    g.dispose();
                }
            }
        });
        return img.getRGB(20, 20) & 0xFFFFFF;
    }

    /**
     * Waits until the component confirmed a page.
     * <p>
     * 컴포넌트가 페이지를 확정할 때까지 기다린다.
     *
     * @param panel the component / 컴포넌트
     * @param url   the URL / URL
     * @throws Exception if interrupted / 인터럽트되면
     */
    private static void awaitPage(SwingWebPanel panel, String url) throws Exception {
        long end = System.currentTimeMillis() + 60000;
        // 페이지가 확정될 때까지 짧게 쉬며 확인한다.
        while (!url.equals(panel.getPage()) && System.currentTimeMillis() < end) {
            Thread.sleep(5);
        }
        Check.equal(url, panel.getPage(), "confirmed page");
    }

    /**
     * Reads a value of the session storage of the component.
     * <p>
     * 컴포넌트의 sessionStorage 값을 읽는다.
     *
     * @param panel the component / 컴포넌트
     * @param key   the key / 키
     * @return the value or null / 값 또는 null
     */
    private static String stored(SwingWebPanel panel, String key) {
        // 복사한 저장소 항목에서 키를 찾는다.
        for (StorageEntry entry : panel.getSessionStorage()) {
            if (key.equals(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * Counts the threads of the animation frame timers that are alive.
     * <p>
     * 살아 있는 애니메이션 프레임 타이머 스레드의 수를 센다.
     *
     * @return the count / 수
     */
    private static int frameThreads() {
        int n = 0;
        // 모든 스레드에서 프레임 타이머 스레드를 센다.
        for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
            if ("swingwebpanel-animation".equals(e.getKey().getName()) && e.getKey().isAlive()) {
                n++;
            }
        }
        return n;
    }

    /**
     * A fade animation runs by itself: the square is red at first, the colors in between are pink and it ends white (opacity 0 on white),
     * a script listener gets <code>animationend</code>, and after the disposal no frame timer thread is left.
     * <p>
     * 사라지는 애니메이션이 스스로 실행된다: 사각형은 처음에 빨갛고 중간은 분홍이며 흰색(흰 바탕 위의 불투명도 0)으로 끝나고, 스크립트 리스너가
     * <code>animationend</code> 를 받으며, 폐기한 뒤에는 프레임 타이머 스레드가 남지 않는다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testAnimationRunsByItselfAndEndsWithAnEvent() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(PAGE));
            server.start();
            panel.setPage(server.url("/page"));
            awaitPage(panel, server.url("/page"));
            long end = System.currentTimeMillis() + 30000;
            boolean pink = false;
            int last = pixel(panel);
            // 페이지가 처음 그려져 사각형이 보일 때까지(흰색이 아닐 때까지) 기다린다.
            while (last == 0xFFFFFF && System.currentTimeMillis() < end) {
                Thread.sleep(5);
                last = pixel(panel);
            }
            Check.isTrue(last != 0xFFFFFF, "the square was painted at first");
            // 사각형이 흰색이 될 때까지 다시 그리며 중간 색(분홍)을 거쳤는지 본다.
            while (last != 0xFFFFFF && System.currentTimeMillis() < end) {
                int g = (last >> 8) & 0xFF;
                if ((last >> 16) == 0xFF && g > 0x20 && g < 0xE0) {
                    pink = true;
                }
                Thread.sleep(15);
                last = pixel(panel);
            }
            Check.equal(0xFFFFFF, last, "the square faded out by itself (no input)");
            Check.isTrue(pink, "a color between red and white was painted on the way");
            long wait = System.currentTimeMillis() + 10000;
            // 스크립트 리스너가 animationend 를 받을 때까지 짧게 쉬며 확인한다.
            while (stored(panel, "ended") == null && System.currentTimeMillis() < wait) {
                Thread.sleep(10);
            }
            Check.equal("animationend:fade:true:true:2:true", stored(panel, "ended"), "the script listener got the end event as an AnimationEvent with its properties");
            Check.equal(PAGE, panel.getContent(), "the received source is unchanged");
        } finally {
            panel.dispose();
            server.stop();
        }
        long gone = System.currentTimeMillis() + 10000;
        // 폐기한 뒤 프레임 타이머 스레드가 끝날 때까지 짧게 쉬며 확인한다.
        while (frameThreads() > 0 && System.currentTimeMillis() < gone) {
            Thread.sleep(20);
        }
        Check.equal(0, frameThreads(), "no frame timer thread is left after the disposal");
    }

    /**
     * The same animation with JavaScript disabled: CSS animations are not scripts, so the square still fades out; the script of the page
     * does not run.
     * <p>
     * JavaScript 를 끈 같은 애니메이션: CSS 애니메이션은 스크립트가 아니므로 사각형은 여전히 사라지고 페이지의 스크립트는 실행되지 않는다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testAnimationContinuesWithJavascriptDisabled() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            panel.setJavascriptEnabled(false);
            server.routeFixed("/page", TestHttpServer.Response.html(PAGE));
            server.start();
            panel.setPage(server.url("/page"));
            awaitPage(panel, server.url("/page"));
            long end = System.currentTimeMillis() + 30000;
            int last = pixel(panel);
            // 페이지가 처음 그려져 사각형이 보일 때까지(흰색이 아닐 때까지) 기다린다.
            while (last == 0xFFFFFF && System.currentTimeMillis() < end) {
                Thread.sleep(5);
                last = pixel(panel);
            }
            Check.isTrue(last != 0xFFFFFF, "the square was painted at first");
            // 사각형이 흰색이 될 때까지 다시 그린다.
            while (last != 0xFFFFFF && System.currentTimeMillis() < end) {
                Thread.sleep(15);
                last = pixel(panel);
            }
            Check.equal(0xFFFFFF, last, "the CSS animation runs with JavaScript disabled");
            Check.isNull(stored(panel, "ended"), "the script did not run");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** A real click wakes a stopped marquee; completing its finite loop releases the idle timer.
     * 실제 클릭이 멈춰 있는 marquee를 깨우고 유한 반복을 마치면 유휴 타이머를 해제한다.
     * @throws Exception on EDT or asynchronous rendering failure / EDT 또는 비동기 그리기 실패 시 */
    public void testMarqueeStartWakesIdlePresentation() throws Exception {
        final SwingWebPanel panel = newPanel();
        try {
            panel.setContent("<!doctype html><style>html,body{margin:0}</style>"
                    + "<marquee id=m style='position:absolute;left:10px;top:10px' width=100 height=20 behavior=alternate direction=right"
                    + " bgcolor=#00ff00 loop=1 scrollamount=30 scrolldelay=100><div style='width:20px;height:20px;background:#ff0000'></div></marquee>"
                    + "<button style='position:absolute;left:10px;top:50px;width:60px;height:30px'"
                    + " onclick=\"document.getElementById('m').start()\">Start</button>"
                    + "<script>document.getElementById('m').stop();</script>", "text/html");
            awaitPage(panel, "about:text");
            long limit = System.currentTimeMillis() + 15000;
            int color = pixel(panel);
            // 정지 상태의 빨간 콘텐츠가 최초 위치에 게시될 때까지 기다린다.
            while (color != 0xFF0000 && System.currentTimeMillis() < limit) {
                Thread.sleep(10);
                color = pixel(panel);
            }
            Check.equal(0xFF0000, color, "initially stopped content remains at the original position");
            Check.equal(0, frameThreads(), "a stopped marquee has no frame timer");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Clicks the start button through the browser component. / 브라우저 컴포넌트로 시작 단추를 클릭한다. */
                public void run() {
                    panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 20, 60, 1, false, MouseEvent.BUTTON1));
                }
            });
            limit = System.currentTimeMillis() + 15000;
            // 콘텐츠가 떠난 뒤 초록색 바탕이 남고 마지막 이동 뒤 예약 스레드도 없어야 한다.
            do {
                Thread.sleep(10);
                color = pixel(panel);
            } while ((color != 0x00FF00 || frameThreads() != 0) && System.currentTimeMillis() < limit);
            Check.equal(0x00FF00, color, "start wakes the renderer and moves the content");
            Check.equal(0, frameThreads(), "finite completion releases the idle timer before disposal");
        } finally {
            panel.dispose();
        }
    }

    /** Creation, restart, bounce and finish are trusted tasks; clicking the final visual link follows its moved position.
     * 생성·재시작·반전·완료는 신뢰된 작업이며 최종 화면의 링크를 클릭하면 옮긴 위치에서 이동한다.
     * @throws Exception on EDT, network or asynchronous rendering failure / EDT, 네트워크, 비동기 그리기 실패 시 */
    public void testMarqueeTrustedEventsAndMovedLink() throws Exception {
        TestHttpServer server = new TestHttpServer();
        final SwingWebPanel panel = newPanel();
        try {
            String events = " onstart='record(event)' onbounce='record(event)' onfinish='record(event)' ";
            String style = " style='position:absolute;left:10px;top:10px' width=100 height=20 bgcolor=#00ff00";
            String shortPass = " scrollamount=200 scrolldelay=40 truespeed direction=right ";
            String script = "<script>function record(e){var k=e.target.id;var s=sessionStorage.getItem(k)||'';"
                    + "sessionStorage.setItem(k,s+e.type.charAt(0)+Number(e.isTrusted)+Number(e.bubbles)+Number(e.cancelable));"
                    + "Promise.resolve().then(function(){sessionStorage.setItem(k,sessionStorage.getItem(k)+'.');});}"
                    + "var detached=document.createElement('marquee');detached.id='detached';detached.onstart=record;"
                    + "var copy=document.getElementById('alt').cloneNode(false);copy.id='copy';copy.onstart=record;"
                    + "document.getElementById('alt').addEventListener('finish',function(){var fresh=document.createElement('marquee');"
                    + "fresh.id='fresh';fresh.addEventListener('start',record);});</script>";
            server.routeFixed("/motion", TestHttpServer.Response.html("<!doctype html><style>html,body{margin:0}</style>"
                    + "<marquee id=link" + style + shortPass + "loop=2" + events
                    + " onclick=\"sessionStorage.setItem('clicked',event.target.id)\">"
                    + "<a id=moved href='/target' style='display:block;width:20px;height:20px;background:#ff0000'>Go</a></marquee>"
                    + "<marquee id=alt behavior=alternate loop=2 width=100" + shortPass + events + ">Text</marquee>"
                    + "<marquee id=infinite behavior=alternate width=100" + shortPass + events + ">Text</marquee>"
                    + "<marquee id=slow loop=1 scrolldelay=120000" + events + ">Text</marquee>"
                    + "<iframe style='position:absolute;top:60px;left:0;border:0' src='/child'></iframe>" + script));
            server.routeFixed("/child", TestHttpServer.Response.html("<!doctype html><marquee id=frame loop=1" + shortPass
                    + " onstart=\"sessionStorage.setItem('frameStart',String(event.isTrusted))\""
                    + " onfinish=\"sessionStorage.setItem('frameFinish',String(event.isTrusted))\">Child</marquee>"));
            server.routeFixed("/target", TestHttpServer.Response.html("<!doctype html><title>Moved link</title><p>Navigation arrived</p>"));
            server.start();
            panel.setPage(server.url("/motion"));
            awaitPage(panel, server.url("/motion"));
            awaitStored(panel, "link", "s100.s100.f100.");
            awaitStored(panel, "alt", "s100.b100.f100.");
            awaitStored(panel, "fresh", "s100.");
            awaitStored(panel, "detached", "s100.");
            awaitStored(panel, "copy", "s100.");
            awaitStored(panel, "frameStart", "true");
            awaitStored(panel, "frameFinish", "true");
            Check.equal("s100.", stored(panel, "infinite"), "infinite replay emits only the creation event");
            clickMarqueeLink(panel, 20);
            awaitStored(panel, "clicked", "link");
            Check.equal(server.url("/motion"), panel.getPage(), "the link's natural position no longer navigates");
            clickMarqueeLink(panel, 95);
            awaitPage(panel, server.url("/target"));
            Check.equal("moved", stored(panel, "clicked"), "the moved anchor received the click");
            Check.equal("s100.", stored(panel, "slow"), "leaving cancels the still pending finite cycle");
            long limit = System.currentTimeMillis() + 10000;
            // 문서를 떠나면 무한 반복과 먼 시각의 예약 프레임도 함께 사라진다.
            while (frameThreads() != 0 && System.currentTimeMillis() < limit) {
                Thread.sleep(10);
            }
            Check.equal(0, frameThreads(), "navigation releases the previous document's timers");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Clicks the moving link's row at a document coordinate in panel pixels. / 옮기는 링크가 있는 줄의 패널 픽셀 좌표를 클릭한다.
     * @param panel browser component / 브라우저 컴포넌트
     * @param x horizontal click location / 가로 클릭 위치
     * @throws Exception if EDT processing fails / EDT 처리 실패 시 */
    private static void clickMarqueeLink(final SwingWebPanel panel, final int x) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Delivers the click to the real Swing listener. / 실제 Swing 리스너에 클릭을 전달한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, x, 20, 1, false, MouseEvent.BUTTON1));
            }
        });
    }

    /** Waits for a script's observable result. / 스크립트의 관찰 가능한 결과를 기다린다.
     * @param panel component / 컴포넌트
     * @param key storage key / 저장 키
     * @param expected expected value / 기대 값
     * @throws Exception if waiting is interrupted / 기다리는 동안 인터럽트되면 */
    private static void awaitStored(SwingWebPanel panel, String key, String expected) throws Exception {
        long limit = System.currentTimeMillis() + 10000;
        String value;
        // 끝난 이벤트 작업과 마이크로태스크의 저장 값이 게시되기를 기다린다.
        do {
            value = stored(panel, key);
            if (expected.equals(value)) {
                return;
            }
            Thread.sleep(10);
        } while (System.currentTimeMillis() < limit);
        Check.equal(expected, value, key + " event sequence");
    }
}
