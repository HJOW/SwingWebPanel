package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Tests WebGL through actual script execution and Swing painting.
 * 실제 스크립트 실행과 Swing 그리기를 통해 WebGL을 시험한다. */
public final class WebGLPageTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public WebGLPageTest() { }

    /** Loads a document and waits for its script result. / 문서를 열고 스크립트 결과를 기다린다.
     * @param panel component / 컴포넌트
     * @param script script source / 스크립트 원문
     * @return reported title / 보고한 제목
     * @throws Exception on interruption / 중단 시 */
    private static String run(SwingWebPanel panel, String script) throws Exception {
        String page = "<!doctype html><style>body{margin:0}canvas{display:block}</style>"
                + "<canvas width=120 height=80 id=c></canvas><script>try{var c=document.getElementById('c');"
                + script + "}catch(e){document.title='error '+e}</script>";
        panel.setContent(page, "text/html");
        long until = System.currentTimeMillis() + 10000;
        // 다른 문서의 결과를 가져오지 않도록 원문을 함께 확인한다.
        while (System.currentTimeMillis() < until) {
            if (page.equals(panel.getContent()) && panel.getTitle().length() > 0) break;
            Thread.sleep(10);
        }
        if (panel.getTitle().length() == 0) System.out.println("Loaded=" + page.equals(panel.getContent())
                + " GPU=" + SystemGraphics.count() + " status=" + panel.getStatusText() + " content=" + panel.getContent());
        return panel.getTitle();
    }

    /** Paints the current component. / 현재 컴포넌트를 그린다.
     * @param panel component / 컴포넌트
     * @return rendered image / 그린 이미지
     * @throws Exception on paint errors / 그리기 오류 시 */
    private static BufferedImage paint(final SwingWebPanel panel) throws Exception {
        final BufferedImage image = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                panel.setSize(320, 240);
                Graphics2D g = image.createGraphics();
                try {
                    panel.paint(g);
                } finally {
                    g.dispose();
                }
            }
        });
        return image;
    }

    /** Checks that retired documents release devices. / 폐기한 문서가 장치를 해제하는지 확인한다.
     * @param count original count / 초기 개수
     * @throws Exception on interruption / 중단 시 */
    private static void drained(int count) throws Exception {
        long until = System.currentTimeMillis() + 5000;
        // 문서 정리 및 GPU 소유 스레드의 비동기 종료를 기다린다.
        while (SystemGraphics.count() != count && System.currentTimeMillis() < until) Thread.sleep(10);
        Check.equal(count, SystemGraphics.count(), "released after navigation");
    }

    /** Checks a dedicated worker's independent canvas and release on termination.
     * 전용 워커의 독립 캔버스와 종료 시 해제를 확인한다.
     * @throws Exception on load failure / 로딩 실패 시 */
    public void testBridgeWebGLWorker() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer server = new TestHttpServer();
        try {
            server.routeFixed("/w.js", TestHttpServer.Response.ok("application/javascript",
                    "var c=new OffscreenCanvas(9,5),d=new OffscreenCanvas(9,5),g=c.getContext('webgl'),ctx=d.getContext('2d');"
                    + "if(g){g.clearColor(1,0,0,1);g.clear(g.COLOR_BUFFER_BIT);ctx.drawImage(c,0,0)}"
                    + "else{ctx.fillStyle='red';ctx.fillRect(0,0,9,5)}"
                    + "postMessage([!!g,typeof WebGLRenderingContext,typeof document,typeof CanvasRenderingContext2D,"
                    + "ctx.getImageData(2,2,1,1).data[0]].join(','));"));
            String html = "<script>var w=new Worker('/w.js');w.onmessage=function(e){document.title=e.data;w.terminate()};"
                    + "w.onerror=function(e){document.title='error '+e.message}</script>";
            server.routeFixed("/disabled", TestHttpServer.Response.html(html));
            server.routeFixed("/enabled", TestHttpServer.Response.html(html));
            server.start();
            // 같은 스크립트를 두 번 읽고 소유 패널의 권한에 따른 차이를 확인한다.
            for (int i = 0; i < 2; i++) {
                panel.setNativeBridgeEnabled(i == 1);
                String url = server.url(i == 1 ? "/enabled" : "/disabled");
                panel.setPage(url);
                long end = System.currentTimeMillis() + 6000;
                // 문서가 확정되고 워커의 보고가 도착할 때까지 기다린다.
                while ((!url.equals(panel.getPage()) || panel.getTitle().length() == 0)
                        && System.currentTimeMillis() < end) Thread.sleep(10);
                String absent = "false,undefined,undefined,undefined,255";
                if (i == 1 && absent.equals(panel.getTitle()) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                    if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                    Check.skip("No worker GPU");
                }
                Check.equal(i == 0 ? absent : "true,function,undefined,undefined,255", panel.getTitle(), url);
                drained(initial);
            }
        } finally {
            panel.disposeKeepingStorage();
            server.stop();
            drained(initial);
        }
    }

    /** Displays an accelerated frame transferred from a dedicated worker.
     * 전용 워커로 전달한 표면의 가속 프레임을 표시한다.
     * @throws Exception on load failure / 로딩 실패 시 */
    public void testBridgeWebGLTransfer() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer server = new TestHttpServer();
        try {
            paint(panel);
            server.routeFixed("/w.js", TestHttpServer.Response.ok("application/javascript",
                    "var gl;onmessage=function(e){var c=e.data;gl=c.getContext('webgl');if(!gl){postMessage('absent');return}"
                    + "gl.clearColor(0,1,0,1);gl.clear(gl.COLOR_BUFFER_BIT);"
                    + "try{postMessage(c,[c])}catch(x){postMessage([x.name,gl.canvas===c,c.width,e.ports.length].join(','))}}"));
            server.routeFixed("/page", TestHttpServer.Response.html("<canvas id=c width=120 height=80></canvas>"
                    + "<script>var w=new Worker('/w.js'),o=document.getElementById('c').transferControlToOffscreen();"
                    + "w.onmessage=function(e){document.title=e.data+','+o.width};w.onerror=function(e){document.title=e.message};"
                    + "w.postMessage(o,[o])</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            long until = System.currentTimeMillis() + 6000;
            // 원래 요소의 스냅샷이 워커의 지우기 명령을 반영할 때까지 기다린다.
            while (panel.getTitle().length() == 0 && System.currentTimeMillis() < until) Thread.sleep(10);
            if ("absent,0".equals(panel.getTitle()) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No worker GPU");
            }
            Check.equal("InvalidStateError,true,120,0,0", panel.getTitle(), "detachment");
            // 첫 그리기 이전에는 이전 페이지가 남아 있을 수 있다.
            while (paint(panel).getRGB(60, 40) != 0xff00ff00 && System.currentTimeMillis() < until) Thread.sleep(10);
            Check.equal(0xff00ff00, paint(panel).getRGB(60, 40), "transferred output");
            panel.clean();
            drained(initial);
        } finally {
            panel.disposeKeepingStorage();
            server.stop();
            drained(initial);
        }
    }

    /** Exercises both canvas types, settings and script-visible pixels.
     * 두 캔버스 형식과 설정, 스크립트에서 보는 화소를 시험한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLPage() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        panel.addConsoleListener(new org.duckdns.hjow.swingwebpanel.ConsoleListener() {
            /** Reports script diagnostics. / 스크립트 진단을 출력한다. */
            public void consoleMessage(org.duckdns.hjow.swingwebpanel.ConsoleEvent event) {
                System.out.println(event.getMessage());
            }
        });
        try {
            paint(panel);
            panel.setNativeBridgeEnabled(false);
            String off = "document.title=[typeof WebGLRenderingContext,c.getContext('webgl')===null,"
                    + "!!c.getContext('2d'),typeof navigator.gpu].join(',')";
            Check.equal("undefined,true,true,undefined", run(panel, off), "disabled");
            panel.setNativeBridgeEnabled(true);
            String result = run(panel, "var gl=c.getContext('experimental-webgl',{preserveDrawingBuffer:true});"
                    + "if(!gl){document.title='absent:'+typeof WebGLRenderingContext}else{"
                    + "var o=new OffscreenCanvas(5,3),g=o.getContext('webgl',{alpha:false});"
                    + "var a=gl.getContextAttributes();a.alpha=false;"
                    + "gl.clearColor(1,0,0,1);gl.clear(gl.COLOR_BUFFER_BIT);"
                    + "gl.scissor(0,0,120,40);gl.enable(gl.SCISSOR_TEST);gl.clearColor(0,0,1,1);gl.clear(16384);"
                    + "g.clearColor(0,1,0,0);g.clear(g.COLOR_BUFFER_BIT);"
                    + "var d=document.createElement('canvas'),ctx=d.getContext('2d');ctx.drawImage(o,0,0);"
                    + "var b=document.createElement('canvas');b.getContext('bitmaprenderer');"
                    + "if(!(gl instanceof WebGLRenderingContext&&gl===c.getContext('webgl')&&gl.canvas===c&&"
                    + "gl.getContextAttributes().alpha&&gl.getContextAttributes().preserveDrawingBuffer&&"
                    + "gl.isEnabled(gl.SCISSOR_TEST)&&!gl.isContextLost()&&!c.getContext('2d')&&!c.getContext('bitmaprenderer')"
                    + "&&!b.getContext('webgl')&&!d.getContext('webgl')&&g.canvas===o&&!o.getContext('2d')"
                    + "&&!g.getContextAttributes().alpha))document.title='bad mode';"
                    + "else{gl.scissor(0,0,-1,1);document.title=[gl.drawingBufferWidth,gl.drawingBufferHeight,"
                    + "ctx.getImageData(1,1,1,1).data[1],gl.getError(),gl.getError(),typeof navigator.gpu].join(',')}}");
            if ("absent:undefined".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No hardware context");
            }
            Check.equal("120,80,255,1281,0,undefined", result, "script result");
            BufferedImage image;
            long deadline = System.currentTimeMillis() + 4000;
            // 제목 확정과 EDT의 새 디스플레이 리스트 게시 사이에 이전 프레임이 보일 수 있다.
            do {
                image = paint(panel);
                if (image.getRGB(50, 20) == 0xffff0000 && image.getRGB(50, 60) == 0xff0000ff) break;
                Thread.sleep(10);
            } while (System.currentTimeMillis() < deadline);
            Check.equal(0xffff0000, image.getRGB(50, 20), "red above");
            Check.equal(0xff0000ff, image.getRGB(50, 60), "blue below");
            panel.setNativeBridgeEnabled(false);
            Check.equal("undefined,true,true,undefined", run(panel, off), "new document disabled");
            drained(initial);
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }
}
