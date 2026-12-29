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
        transfer("webgl");
    }

    /** Checks an accelerated WebGL 2 worker after transferring the canvas.
     * 캔버스를 전송한 뒤 가속 WebGL 2 워커를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Transfer() throws Exception {
        transfer("webgl2");
    }

    /** Checks that a failed ES 3 request leaves the canvas unclaimed.
     * ES 3 요청 실패 후 캔버스 종류가 아직 정해지지 않았는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Fallback() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String script = "var a=c.getContext('webgl2'),b=c.getContext('webgl'),d=c.getContext('2d');"
                    + "document.title=[!!a,!!b,!!d,typeof WebGL2RenderingContext].join(',')";
            panel.setNativeBridgeEnabled(false);
            Check.equal("false,false,true,undefined", run(panel, script), "disabled");
            panel.setNativeBridgeEnabled(true);
            String result = run(panel, "/* enabled */" + script);
            String gpu = System.getProperty("swp.test.gpu", "");
            if ("es2".equals(gpu)) Check.equal("false,true,false,undefined", result, "ES 2 fallback");
            else if ("reject".equals(gpu)) Check.equal("false,false,true,undefined", result, "no acceleration");
            else if ("hardware".equals(gpu)) Check.equal("true,false,false,function", result, "ES 3 selected");
            else Check.isTrue("false,false,true,undefined".equals(result) || "false,true,false,undefined".equals(result)
                    || "true,false,false,function".equals(result), "exclusive canvas mode " + result);
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks one transferred surface and its visible pixels. / 전송한 표면 하나와 표시 화소를 확인한다.
     * @param id WebGL context identifier / WebGL 컨텍스트 식별자
     * @throws Exception on failure / 실패 시 */
    private static void transfer(String id) throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer server = new TestHttpServer();
        try {
            paint(panel);
            server.routeFixed("/w.js", TestHttpServer.Response.ok("application/javascript",
                    "var gl;onmessage=function(e){var c=e.data;gl=c.getContext('" + id + "');if(!gl){postMessage('absent');return}"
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

    /** Clicks in the first canvas while the document stays loaded. / 문서를 유지한 상태에서 첫 캔버스를 클릭한다.
     * @param panel browser / 브라우저
     * @param previous previous title / 이전 제목
     * @return updated title / 새 제목
     * @throws Exception on event errors / 이벤트 오류 시 */
    private static String click(final SwingWebPanel panel, String previous) throws Exception {
        paint(panel);
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Delivers one browser click. / 브라우저 클릭 한 건을 전달한다. */
            public void run() {
                panel.dispatchEvent(new java.awt.event.MouseEvent(panel, java.awt.event.MouseEvent.MOUSE_CLICKED,
                        System.currentTimeMillis(), 0, 45, 40, 1, false, 1));
            }
        });
        long end = System.currentTimeMillis() + 4000;
        // 문서 스레드에서 클릭을 처리할 때까지 기다린다.
        while (previous.equals(panel.getTitle()) && System.currentTimeMillis() < end) Thread.sleep(10);
        return panel.getTitle();
    }

    /** Exercises device pressure across the two owners of a dedicated worker.
     * 문서와 전용 워커 사이에서 양방향 장치 회수를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLWorkerEviction() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer server = new TestHttpServer();
        try {
            paint(panel);
            String fill = "var a=[];function fill(){for(var i=0;i<16;i++){"
                    + "var g=new OffscreenCanvas(2,2).getContext('webgl');if(!g)break;a.push(g)}}";
            server.routeFixed("/worker", TestHttpServer.Response.ok("application/javascript", fill
                    + "fill();postMessage(a.length);onmessage=function(){postMessage([a[0].isContextLost(),"
                    + "a[0].getError()===37442,a[0].getError()===0,a[15].isContextLost()].join(','))}"));
            server.routeFixed("/page", TestHttpServer.Response.html("<script>" + fill
                    + "fill();if(!a.length)document.title='absent';else{var w=new Worker('/worker'),s='';"
                    + "w.onmessage=function(e){if(s){document.title=s+e.data;w.terminate();return}"
                    + "s=[a.length,a[0].isContextLost(),a[15].isContextLost(),e.data].join(',')+':';"
                    + "a.push(new OffscreenCanvas(2,2).getContext('webgl'));w.postMessage(1)}}</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            long end = System.currentTimeMillis() + 15000;
            // 양방향 회수와 응답을 기다린다.
            while (panel.getTitle().length() == 0 && System.currentTimeMillis() < end) Thread.sleep(10);
            if ("absent".equals(panel.getTitle()) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("16,true,true,16:true,true,true,false", panel.getTitle(), "shared queue and one loss error");
            drained(initial + 1);
        } finally {
            panel.disposeKeepingStorage();
            server.stop();
            drained(initial);
        }
    }



    /** Verifies that context pressure cannot evict another panel or its worker.
     * 컨텍스트 한도를 소진해도 다른 패널과 그 워커를 회수하지 않는지 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLEviction() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        SwingWebPanel other = new SwingWebPanel();
        TestHttpServer server = new TestHttpServer();
        try {
            paint(panel);
            paint(other);
            server.routeFixed("/worker", TestHttpServer.Response.ok("application/javascript",
                    "var w=new OffscreenCanvas(2,2).getContext('webgl');onmessage=function(){postMessage(w&&!w.isContextLost())}"));
            server.routeFixed("/page", TestHttpServer.Response.html("<style>body{margin:0}</style><canvas id=c></canvas>"
                    + "<script>var g=document.getElementById('c').getContext('webgl'),i=0,w=new Worker('/worker');"
                    + "w.onmessage=function(e){document.title=(!g?'absent':(++i)+':'+!g.isContextLost()+':'+e.data)};"
                    + "document.onclick=function(){w.postMessage(1)};w.postMessage(1)</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            long end = System.currentTimeMillis() + 8000;
            // 워커와 페이지의 두 컨텍스트가 모두 준비된 뒤 장치 한도를 소진한다.
            while (panel.getTitle().length() == 0 && System.currentTimeMillis() < end) Thread.sleep(10);
            if ("absent".equals(panel.getTitle()) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("1:true:true", panel.getTitle(), "initial contexts");
            String result = run(other, "var a=[],lost=0;function loss(){lost++}"
                    + "for(var i=0;i<21;i++){var d=document.createElement('canvas');d.width=d.height=2;"
                    + "d.addEventListener('webglcontextlost',loss);document.body.appendChild(d);"
                    + "var g=d.getContext('webgl');if(!g)break;a.push(g);g.clear(g.COLOR_BUFFER_BIT)}"
                    + "setTimeout(function(){document.title=[a.length,a[0].isContextLost(),"
                    + "a[a.length-1].isContextLost(),lost>0].join(',')},50)");
            Check.equal("21,true,false,true", result, "evict within document");
            Check.isTrue(SystemGraphics.count() <= 16, "device limit");
            Check.equal("2:true:true", click(panel, "1:true:true"), "other panel and worker");
            other.disposeKeepingStorage();
            drained(initial + 2);
        } finally {
            other.disposeKeepingStorage();
            panel.disposeKeepingStorage();
            server.stop();
            drained(initial);
        }
    }



    /** Checks option conversion, panel isolation, shutdown and simulated device loss.
     * 속성 변환, 패널 격리, 종료와 모의 장치 손실을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLPolicy() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        SwingWebPanel other = new SwingWebPanel();
        try {
            paint(panel);
            paint(other);
            String first = run(panel, "var bad=false;try{c.getContext('webgl',{powerPreference:'wrong'})}"
                    + "catch(e){bad=e.name==='TypeError'}"
                    + "var g=c.getContext('webgl'),d=document.createElement('canvas');"
                    + "if(!g)document.title='absent';else{document.title=bad?'ready':'option error';"
                    + "c.onclick=function(){g.clearColor(1,0,0,1);g.clear(16384);"
                    + "document.title=[g===c.getContext('webgl'),!g.isContextLost(),!!d.getContext('webgl')].join(',')}}");
            if ("absent".equals(first) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("ready", first, "invalid option does not choose a mode");
            panel.setNativeBridgeEnabled(false);
            Check.equal("true,true,false", click(panel, first), "only new devices blocked");
            panel.setNativeBridgeEnabled(true);
            Check.equal("true,true,true", click(panel, "true,true,false"), "re-enabled");
            // 다른 문서에서 한도를 넘겨도 첫 문서의 두 장치는 계속 살아 있어야 한다.
            for (int i = 0; i < 4; i++) {
                String state = run(other, "var d=new OffscreenCanvas(5,5),g=d.getContext('webgl');"
                        + "var t=c.getContext('2d');t.fillStyle='blue';t.fillRect(0,0,60,60);"
                        + "d.width=4294967296;document.title=[g.isContextLost(),g.drawingBufferWidth,"
                        + "t.getImageData(1,1,1,1).data[2]," + i + "].join(',')");
                Check.equal("true,0,255," + i, state, "isolated resource rejection");
                Check.equal("running" + i, run(other, "var g=c.getContext('webgl'),i=0;"
                        + "function frame(){c.width=100+(i++%2);g.clearColor(0,1,0,1);g.clear(16384);"
                        + "document.title='running" + i + "';requestAnimationFrame(frame)}frame()"), "resizing");
                if (i % 2 == 0) other.clean();
                else other.setPage("about:blank");
                drained(initial + 2);
                Check.equal(0xffff0000, paint(panel).getRGB(45, 40), "unaffected context");
            }
            panel.clean();
            drained(initial);
        } finally {
            panel.disposeKeepingStorage();
            other.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Keeps a real video open across GPU loss and disposal on another panel.
     * 다른 패널의 장치 손실과 폐기 중 실제 비디오를 유지한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLMedia() throws Exception {
        java.io.File file = new java.io.File("build/fixtures", "colors-vp8.webm");
        SystemVideoProvider video = SystemVideoProvider.create();
        if (!file.isFile() || video == null || video.canPlayType("video/webm; codecs=vp8").length() == 0) {
            Check.skip("Requires system VP8 and colors-vp8.webm");
        }
        int initial = SystemGraphics.count();
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel player = new SwingWebPanel();
        try {
            paint(player);
            player.setVideoModuleEnabled(true);
            byte[] bytes = NativeLibraryImage.read(new java.io.FileInputStream(file));
            server.routeFixed("/v", new TestHttpServer.Response(200).bytes("video/webm", bytes));
            server.routeFixed("/p", TestHttpServer.Response.html("<style>body{margin:0}</style>"
                    + "<canvas id=c width=120 height=80></canvas><video id=v></video>"
                    + "<script>var v=document.getElementById('v'),c=document.getElementById('c'),d=c.getContext('2d');"
                    + "v.onloadeddata=function(){document.title='loaded'};c.onclick=function(){v.currentTime=1.5};"
                    + "v.onseeked=function(){d.drawImage(v,0,0);document.title=d.getImageData(30,30,1,1).data[2]>200?'blue':'wrong'};"
                    + "v.onerror=function(){document.title='error'};v.src='/v'</script>"));
            server.start();
            player.setPage(server.url("/p"));
            long until = System.currentTimeMillis() + 8000;
            // 첫 프레임을 받은 후에만 설정을 바꾼다.
            while (player.getTitle().length() == 0 && System.currentTimeMillis() < until) Thread.sleep(10);
            Check.equal("loaded", player.getTitle(), "video before device loss");
            player.setNativeBridgeEnabled(false);
            // 새 패널을 폐기할 때 이전 영상의 공급자와 버퍼는 유지되어야 한다.
            for (int i = 0; i < 3; i++) {
                SwingWebPanel tab = new SwingWebPanel();
                try {
                    String state = run(tab, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                            + "var x=new OffscreenCanvas(6,7),other=x.getContext('webgl');x.height=4294967296;"
                            + "document.title=other.isContextLost()&&!g.isContextLost()?'lost':'failed'}");
                    if ("absent".equals(state) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                        Check.skip("No hardware device");
                    }
                    Check.equal("lost", state, "single device loss");
                } finally {
                    tab.disposeKeepingStorage();
                }
                drained(initial);
            }
            Check.equal("blue", click(player, "loaded"), "existing video can seek and draw");
            Check.equal(1, server.count("/v"), "no media reload");
        } finally {
            player.disposeKeepingStorage();
            server.stop();
        }
    }

    /** Compiles and links real shaders, including invalid source and foreign handles.
     * 실제 셰이더의 컴파일과 링크, 잘못된 소스와 다른 컨텍스트의 핸들을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLPrograms() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + "function compile(stage,text){var s=g.createShader(stage);g.shaderSource(s,text);g.compileShader(s);return s}"
                    + "var source='attribute vec2 a;void main(){gl_Position=vec4(a,0.0,1.0);}';"
                    + "var v=compile(g.VERTEX_SHADER,source),f=compile(g.FRAGMENT_SHADER,"
                    + "'precision mediump float;void main(){gl_FragColor=vec4(1.0,0.0,0.0,1.0);}');"
                    + "var bad=compile(g.VERTEX_SHADER,'void main(){gl_Position=missing;}');"
                    + "var p=g.createProgram();g.attachShader(p,v);g.attachShader(p,f);g.bindAttribLocation(p,2,'a');g.linkProgram(p);"
                    + "if(!g.getProgramParameter(p,g.LINK_STATUS))throw Error([g.getShaderInfoLog(v),g.getShaderInfoLog(f),g.getProgramInfoLog(p)]);"
                    + "g.useProgram(p);var ok=g.isShader(v)&&g.isProgram(p)&&v instanceof WebGLShader&&p instanceof WebGLProgram"
                    + "&&g.getShaderParameter(v,g.COMPILE_STATUS)&&g.getShaderSource(v)===source"
                    + "&&g.getParameter(g.CURRENT_PROGRAM)===p&&g.getAttachedShaders(p)[0]===v"
                    + "&&!g.getShaderParameter(bad,g.COMPILE_STATUS)&&g.getShaderInfoLog(bad).length>0;"
                    + "var a=g.getAttribLocation(p,'a'),h=new OffscreenCanvas(2,2).getContext('webgl');"
                    + "h.useProgram(p);var foreign=h.getError();g.deleteShader(v);g.deleteShader(v);"
                    + "var pending=g.getShaderParameter(v,g.DELETE_STATUS);g.detachShader(p,v);g.compileShader(v);"
                    + "var gone=g.getError();g.deleteProgram(p);g.useProgram(null);"
                    + "var q=g.createProgram();g.attachShader(q,bad);g.linkProgram(q);"
                    + "document.title=[ok,a,foreign,pending,gone,g.isProgram(p),g.getProgramParameter(q,g.LINK_STATUS),"
                    + "g.getProgramInfoLog(q).length>0,g.getError()].join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("true,2,1282,true,1281,false,false,true,0", result, "program state");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Tests the bounded shader subset before driver compilation.
     * 드라이버 컴파일 전 셰이더 입력 제한을 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLShaderBounds() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + "var s=g.createShader(g.VERTEX_SHADER);function check(x){g.shaderSource(s,x);g.compileShader(s);"
                    + "return g.getShaderParameter(s,g.COMPILE_STATUS)?1:g.getShaderInfoLog(s).length?0:2}"
                    + "function ref(i){return check('uniform vec4 a[2];uniform int j;void main(){gl_Position=a['+i+'];}')}"
                    + "var good='void main(){gl_Position=vec4(1.);}',r=[ref('1'),ref('2'),ref('j'),ref('j++'),ref('9999999999999'),"
                    + "ref('-1'),ref('0 /* ignored ] */'),check('#define X 1\\n'+good),check('/*'+good),"
                    + "check('#define X 1\\n#define X 2\\n'+good),check('#define X 257\\nuniform vec4 u[X];'+good),"
                    + "check('#define X(t) t\\n'+good),check('#define X(t) t\\nX('+good+')'),"
                    + "check('#define X(t) t\\nX('+good+',0)'),check('#define X(t,t) t\\n'+good),"
                    + "check('#define X(t) X(t)\\nX('+good+')'),check('#define X(t) t\\nX('+good),"
                    + "check('#define X(t) t\\nvoid main(){X(while)(true){}}'),"
                    + "check('#define X(t) t\\n#define Y(a, b) vec4(a,b)\\nvoid main(){gl_Position=X(Y(\\nvec2(1,0),vec2(0,1)));}'),"
                    + "check('#define A B\\n#define B 1\\n#define A /*x\\ny*/ B\\nvoid main(){gl_Position=vec4(A);}'),"
                    + "check('#define A(x) x\\n#define A( x ) x\\n'+good),check('#define A(x) x\\n#define A(y) y\\n'+good),"
                    + "check('#define V (X + 1)\\n#define V (X+ 1)\\n'+good),check('#define A B\\n#define B A\\nA '+good),"
                    + "check('#define FLAG 2\\n#if defined(FLAG) && (FLAG << 2 + 1) == 16 && (5 % 2 == 1)\\n'+good+'\\n#endif'),"
                    + "check('#if 1 || NO_SUCH\\n'+good+'\\n#endif'),check('#if 0 && (1/0)\\nbad\\n#else\\n'+good+'\\n#endif'),"
                    + "check('#if 1 / 0\\n'+good+'\\n#endif'),check('#if X + 1\\n'+good+'\\n#endif'),"
                    + "check('#if ++1\\n'+good+'\\n#endif'),check('#if 1 || (1+)\\n'+good+'\\n#endif'),"
                    + "check('#define GL_ES 2\\n'+good),"
                    + "check('uniform float webgl_test;'+good),check('void main(){(})'),"
                    + "check('x;'.repeat(32768)+good),check(good),"
                    + "check('#version 100\\n#ifdef GL_ES\\n#ifdef GL_FRAGMENT_PRECISION_HIGH\\n'+good+'\\n#else\\n'+good+'\\n#endif\\n#else\\nbad\\n#endif'),"
                    + "check('#ifndef GL_ES\\nbad\\n#else\\n'+good+'\\n#endif'),check('#ifdef GL_ES\\n'+good),"
                    + "check('#ifdef GL_ES\\n'+good+'\\n#else\\n#else\\n#endif'),check('#ifdef UNKNOWN\\nbad\\n#endif\\n'+good),"
                    + "check('#define N 0x1F\\n#if 0\\n한글\\n#elif N == 31\\n'+good+'\\n#else\\nbad\\n#endif'),"
                    + "check('#define X\\n#undef X\\n#if !defined(X)\\n'+good+'\\n#endif'),"
                    + "check('#define W while\\nvoid main(){W(true){}}'),check('#extension GL_fake : require\\n'+good),"
                    + "check('#if 1\\n한글\\n#endif\\n'+good),check('#if __VERSION__ == 100\\n'+good+'\\n#endif'),"
                    + "ref('(2,1)'),ref('int(max(-2.0,1.0))'),ref('(j++,1)'),ref('int(min(3.0,2.0))'),ref('(1,2,0'),"
                    + "check('#line (17+2) 3\\n#if __LINE__ == 19 && __FILE__ == 3\\n'+good+'\\n#endif'),"
                    + "check('#pragma unknown(token)\\n'+good),check('#line 1 2 3\\n'+good),check('#line 1.2\\n'+good),"
                    + "g.getError()];document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("1,0,1,0,0,0,1,1,0,0,0,1,1,0,0,0,0,0,1,1,1,0,0,0,1,1,1,0,0,0,0,0,0,0,0,1,1,1,0,0,1,1,1,0,0,0,1,1,1,0,0,0,1,1,0,0,0", result, "shader limits");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks fixed loop bounds and rejects mutation of the loop counter.
     * 고정 반복 범위와 제어 변수 수정 거부를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLLoops() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + "var s=g.createShader(g.VERTEX_SHADER);function ok(loop){"
                    + "g.shaderSource(s,'uniform int n; void main(){float x=0.;'+loop+'gl_Position=vec4(x);}');"
                    + "g.compileShader(s);return g.getShaderParameter(s,g.COMPILE_STATUS)?1:0}"
                    + "document.title=[ok('for(int i=0;i<4;++i){x+=float(i);}'),"
                    + "ok('for(int i=3;i>=0;i--){x+=float(i);}'),ok('for(int i=0;i<4;i++){i=0;}'),"
                    + "ok('for(int i=0;i<4;i--){x+=1.;}'),ok('for(int i=0;i<9999;i++){x+=1.;}'),"
                    + "ok('for(int i=0;i<n;i++){x+=1.;}'),ok('while(true){x+=1.;}'),"
                    + "ok('float b[4];for(int j=0;j<4;j++){b[j]=float(j);}x=b[3];'),"
                    + "ok('float b[4];for(int j=0;j<5;j++){b[j]=float(j);}x=b[3];'),"
                    + "ok('for(int i=0;i<4;i++){for(int j=0;j<3;j++){if(i==j)continue;x+=float(i+j);}}'),"
                    + "ok('for(int i=0;i<60;i++){for(int j=0;j<60;j++){x+=1.;}}'),"
                    + "ok('for(float i=0.;i<3.;i++)x+=i;'),ok('for(float i=0.;i<3.;i++)i=0.;'),"
                    + "ok('const int n2=2;float b[n2];for(int j=1;j<=n2;++j){if(j>1)break;b[j-1]=float(j);}x=b[0];'),"
                    + "ok('for(int i=0;i<1+1;i++){for(int j=0;j<4;j++){i++;}}'),g.getError()].join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("1,1,0,0,0,0,0,1,0,1,0,1,0,1,0,0", result, "loops");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Compares two real GPU draws and invalid buffer boundaries.
     * 실제 GPU 그리기 두 방식과 잘못된 버퍼 경계를 대조한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLDraw() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            paint(panel);
            String result = run(panel, "var g=c.getContext('webgl',{preserveDrawingBuffer:true});if(!g)document.title='absent';else{"
                    + "var p=g.createProgram();function stage(k,t){var s=g.createShader(k);g.shaderSource(s,t);g.compileShader(s);"
                    + "if(!g.getShaderParameter(s,g.COMPILE_STATUS))throw Error(g.getShaderInfoLog(s));g.attachShader(p,s)}"
                    + "stage(g.VERTEX_SHADER,'attribute vec2 a;void main(){gl_Position=vec4(a,0.,1.);}');"
                    + "stage(g.FRAGMENT_SHADER,'precision mediump float;void main(){gl_FragColor=vec4(1.,0.,1.,1.);}');"
                    + "g.linkProgram(p);g.useProgram(p);var loc=g.getAttribLocation(p,'a'),b=g.createBuffer(),t=g.ARRAY_BUFFER;"
                    + "g.bindBuffer(t,b);g.bufferData(t,24,g.STATIC_DRAW);"
                    + "var data=new Float32Array([25,-.8,-.8,.8,-.8,0,.8,35]);g.bufferSubData(t,0,data.subarray(1,7));"
                    + "g.vertexAttribPointer(loc,2,g.FLOAT,false,0,0);g.enableVertexAttribArray(loc);g.viewport(0,0,120,80);"
                    + "var d=new OffscreenCanvas(120,80).getContext('2d');function sample(){d.clearRect(0,0,120,80);"
                    + "d.drawImage(c,0,0);return d.getImageData(60,40,1,1).data.join('.')}"
                    + "g.drawArrays(g.TRIANGLES,0,3);var r=[sample(),g.getError(),g.getBufferParameter(t,g.BUFFER_SIZE),"
                    + "g.getVertexAttrib(loc,g.VERTEX_ATTRIB_ARRAY_BUFFER_BINDING)===b];"
                    + "g.clearColor(0,0,0,1);g.clear(g.COLOR_BUFFER_BIT);g.drawArrays(g.TRIANGLES,1,3);r.push(g.getError(),sample());"
                    + "var e=g.createBuffer(),et=g.ELEMENT_ARRAY_BUFFER;g.bindBuffer(et,e);"
                    + "g.bufferData(et,new Uint16Array([9,0,1,2]),g.DYNAMIC_DRAW);"
                    + "g.drawElements(g.TRIANGLES,3,g.UNSIGNED_SHORT,0);r.push(g.getError());"
                    + "g.drawElements(g.TRIANGLES,3,g.UNSIGNED_SHORT,1);r.push(g.getError());"
                    + "g.drawElements(g.TRIANGLES,3,g.UNSIGNED_SHORT,4);r.push(g.getError());"
                    + "g.drawElements(g.TRIANGLES,3,g.UNSIGNED_SHORT,2);r.push(g.getError(),sample());"
                    + "g.bufferSubData(et,8,new Uint8Array([1]));r.push(g.getError());"
                    + "g.deleteBuffer(b);g.drawElements(g.TRIANGLES,3,g.UNSIGNED_SHORT,2);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("255.0.255.255,0,24,true,1282,0.0.0.255,1282,1282,1282,0,255.0.255.255,1281,1282", result, "triangle");
            long until = System.currentTimeMillis() + 3000;
            // EDT에 새 스냅샷이 게시될 때까지 기다린다.
            while (paint(panel).getRGB(60, 40) != 0xffff00ff && System.currentTimeMillis() < until) Thread.sleep(10);
            BufferedImage image = paint(panel);
            Check.equal(0xffff00ff, image.getRGB(60, 40), "inside");
            Check.equal(0xff000000, image.getRGB(5, 5), "outside");
            Check.equal(0xff000000, image.getRGB(30, 20), "narrow top");
            Check.equal(0xffff00ff, image.getRGB(30, 65), "wide bottom");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks uniform indexing at both edges and independent nested field locations.
     * uniform 양 끝의 변수 인덱스 접근과 중첩 필드 위치의 독립성을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLUniformArrays() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + "var p=g.createProgram();function stage(k,t){var s=g.createShader(k);g.shaderSource(s,t);"
                    + "g.compileShader(s);if(!g.getShaderParameter(s,g.COMPILE_STATUS))throw g.getShaderInfoLog(s);g.attachShader(p,s)}"
                    + "stage(g.VERTEX_SHADER,'attribute vec2 a;uniform int i;uniform vec4 v[2];varying lowp vec4 t;"
                    + "void main(){gl_Position=vec4(a,0.,1.);t=v[i];}');"
                    + "stage(g.FRAGMENT_SHADER,'precision mediump float;struct S{vec4 x[2];};uniform S u[2];"
                    + "varying lowp vec4 t;void main(){gl_FragColor=t+u[0].x[1]+u[1].x[1];}');"
                    + "g.bindAttribLocation(p,0,'a');g.linkProgram(p);g.useProgram(p);var b=g.createBuffer();"
                    + "g.bindBuffer(g.ARRAY_BUFFER,b);g.bufferData(g.ARRAY_BUFFER,new Float32Array([-1,-1,3,-1,-1,3]),g.STATIC_DRAW);"
                    + "g.enableVertexAttribArray(0);g.vertexAttribPointer(0,2,g.FLOAT,false,0,0);"
                    + "function loc(k){return g.getUniformLocation(p,k)}g.uniform4fv(loc('v'),[1,0,0,1,0,1,0,1]);"
                    + "g.uniform4f(loc('u[0].x[1]'),0,0,0.5,0);g.uniform4f(loc('u[1].x[1]'),0,0,0.5,0);"
                    + "function pixel(i){g.uniform1i(loc('i'),i);g.drawArrays(g.TRIANGLES,0,3);var d=new Uint8Array(4);"
                    + "g.readPixels(1,1,1,1,g.RGBA,g.UNSIGNED_BYTE,d);return d.join('.')}"
                    + "document.title=[pixel(-5),pixel(1),pixel(8),loc('v[2]')===null,g.getParameter(g.MAX_VERTEX_UNIFORM_VECTORS)<=256,"
                    + "g.getParameter(g.MAX_FRAGMENT_UNIFORM_VECTORS)<=256,g.getError()].join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("255.0.255.255,0.255.255.255,0.255.255.255,true,true,true,0", result, "uniform arrays");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks uniforms through both driver readback and transformed pixels.
     * 드라이버에서 되읽은 값과 변환한 화소로 uniform을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLUniforms() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl',{preserveDrawingBuffer:true});if(!g)document.title='absent';else{"
                    + "var p=g.createProgram();function stage(k,t){var s=g.createShader(k);g.shaderSource(s,t);g.compileShader(s);"
                    + "if(!g.getShaderParameter(s,g.COMPILE_STATUS))throw Error(g.getShaderInfoLog(s));g.attachShader(p,s)}"
                    + "stage(g.VERTEX_SHADER,'attribute vec2 a;uniform mat4 m;void main(){gl_Position=m*vec4(a,0.,1.);}');"
                    + "stage(g.FRAGMENT_SHADER,'precision mediump float;uniform vec4 tint;uniform int show;"
                    + "void main(){gl_FragColor=show==1?tint:vec4(0.);}');"
                    + "g.linkProgram(p);g.useProgram(p);var loc=g.getAttribLocation(p,'a'),b=g.createBuffer();"
                    + "g.bindBuffer(g.ARRAY_BUFFER,b);g.bufferData(g.ARRAY_BUFFER,new Float32Array([-.4,-.8,.4,-.8,0,.8]),g.STATIC_DRAW);"
                    + "g.vertexAttribPointer(loc,2,g.FLOAT,false,0,0);g.enableVertexAttribArray(loc);"
                    + "var m=g.getUniformLocation(p,'m'),t=g.getUniformLocation(p,'tint'),i=g.getUniformLocation(p,'show');"
                    + "var matrix=new Float32Array([1,0,0,0,0,1,0,0,0,0,1,0,.5,0,0,1]);"
                    + "g.uniformMatrix4fv(m,false,matrix);g.uniform4fv(t,[0,1,1,1]);g.uniform1i(i,1);"
                    + "g.drawArrays(4,0,3);var d=new OffscreenCanvas(120,80).getContext('2d');d.drawImage(c,0,0);"
                    + "var a=g.getActiveAttrib(p,0),u=g.getActiveUniform(p,0);var r=[g.getError(),"
                    + "a.name,a.type===g.FLOAT_VEC2,u instanceof WebGLActiveInfo,g.getProgramParameter(p,g.ACTIVE_UNIFORMS),"
                    + "m instanceof WebGLUniformLocation,g.getUniform(p,m)[12],g.getUniform(p,t).join('.'),g.getUniform(p,i),"
                    + "d.getImageData(90,40,1,1).data.join('.'),d.getImageData(60,40,1,1).data[3]];"
                    + "g.uniformMatrix4fv(m,true,matrix);r.push(g.getError());g.linkProgram(p);g.uniform4f(t,0,0,0,1);"
                    + "r.push(g.getError());document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("0,a,true,true,3,true,0.5,0.1.1.1,1,0.255.255.255,0,1281,1282", result, "uniforms");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Verifies packing, clipping, original RGBA and PNG output.
     * 행 정렬과 잘림, 원래 RGBA 및 PNG 출력을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLPixels() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "c.width=2;c.height=2;var g=c.getContext('webgl',{preserveDrawingBuffer:true});"
                    + "if(!g)document.title='absent';else{"
                    + "g.clearColor(1,0,0,1);g.clear(g.COLOR_BUFFER_BIT);g.enable(g.SCISSOR_TEST);"
                    + "g.scissor(0,0,2,1);g.clearColor(0,.5,0,.5);g.clear(g.COLOR_BUFFER_BIT);"
                    + "var out=new Uint8Array(32);out.fill(42);g.pixelStorei(g.PACK_ALIGNMENT,8);"
                    + "g.readPixels(-1,0,3,2,g.RGBA,g.UNSIGNED_BYTE,out.subarray(2,30));"
                    + "var r=[g.getError(),out[1],out[2],out[5],out.slice(6,10).join('.'),out[14],out[17],out[18],"
                    + "out.slice(22,26).join('.'),out[30],c.toDataURL().indexOf('data:image/png;base64,')===0];"
                    + "g.readPixels(0,0,3,2,g.RGBA,g.UNSIGNED_BYTE,out.subarray(2,29));r.push(g.getError(),out[6]);"
                    + "g.pixelStorei(g.PACK_ALIGNMENT,3);r.push(g.getError(),g.getParameter(g.PACK_ALIGNMENT));"
                    + "g.readPixels(2147483647,0,1,1,g.RGBA,g.UNSIGNED_BYTE,out);r.push(out.slice(0,4).join('.'));"
                    + "g.readPixels(0,0,2147483647,2147483647,g.RGBA,g.UNSIGNED_BYTE,out);r.push(g.getError());"
                    + "g.readPixels(0,-1,1,2,g.RGBA,g.UNSIGNED_BYTE,out);r.push(out[0],out.slice(8,12).join('.'));"
                    + "g.readPixels(0,0,0,1,g.RGBA,g.UNSIGNED_BYTE,new Uint8Array(0));r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("0,42,42,42,0.128.0.128,42,42,42,255.0.0.255,42,true,1282,0,1281,8,42.42.42.42,1282,42,0.128.0.128,0", result, "readPixels");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks actual depth and stencil storage before and after resizing.
     * 크기 변경 전후의 깊이와 스텐실 저장 공간을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLDefaultStorage() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl',{alpha:false,stencil:true});"
                    + "if(!g)document.title='absent';else{var o=g.getContextAttributes();"
                    + "var r=[o.depth,o.stencil,g.getParameter(g.DEPTH_BITS)>=16,g.getParameter(g.STENCIL_BITS),"
                    + "g.getParameter(g.ALPHA_BITS)];g.clearColor(1,0,0,0);g.clear(0x4500);"
                    + "g.enable(g.SCISSOR_TEST);g.scissor(0,0,1,1);c.width=8;g.clear(0x4500);"
                    + "var a=new Uint8Array(8);g.readPixels(0,0,2,1,g.RGBA,g.UNSIGNED_BYTE,a);"
                    + "r.push(g.getError(),a.join('.'),g.getParameter(g.STENCIL_BITS));"
                    + "var h=new OffscreenCanvas(2,2).getContext('webgl',{depth:false});"
                    + "r.push(h.getContextAttributes().depth,h.getParameter(h.DEPTH_BITS),h.getParameter(h.STENCIL_BITS));"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("true,true,true,8,0,0,255.0.0.255.0.0.0.255,8,false,0,0", result, "default storage");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks bounded WebGL allocation without changing requested dimensions.
     * 요청한 크기 변경 없이 제한한 WebGL 장치 할당을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLScaledBuffer() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "c.width=20000;c.height=500;var g=c.getContext('webgl');"
                    + "if(!g)document.title='absent';else{var r=[c.width,c.height,g.drawingBufferWidth,g.drawingBufferHeight,"
                    + "g.getParameter(g.VIEWPORT).join('.')];g.clearColor(0,1,0,1);g.clear(g.COLOR_BUFFER_BIT);"
                    + "var a=new Uint8Array(8);g.readPixels(4095,101,2,1,g.RGBA,g.UNSIGNED_BYTE,a);r.push(a.join('.'));"
                    + "c.width=12;c.height=8;r.push(g.drawingBufferWidth,g.drawingBufferHeight,g.getError());"
                    + "var o=new OffscreenCanvas(5,20000),h=o.getContext('webgl');"
                    + "r.push(o.height,h.drawingBufferHeight,h.drawingBufferWidth,h.isContextLost());document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("20000,500,4096,102,0.0.4096.102,0.255.0.255.0.0.0.0,12,8,0,20000,4096,1,false", result, "scaled buffer");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks that compositing leaves the Swing image, user FBO and masks intact.
     * 합성 후 Swing 그림, 사용자 FBO와 쓰기 마스크가 보존되는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLComposite() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            paint(panel);
            String result = run(panel, "var g=c.getContext('webgl',{stencil:true});"
                    + "if(!g)document.title='absent';else{var b=new Uint8Array(4),r=[];"
                    + "function read(){g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,b);r.push(b.join('.'))}"
                    + "g.clearColor(1,0,0,1);g.clear(0x4500);read();"
                    + "g.colorMask(false,false,false,false);g.depthMask(false);g.stencilMask(0);"
                    + "var f=g.createFramebuffer();g.bindFramebuffer(g.FRAMEBUFFER,f);"
                    + "Promise.resolve().then(readMask);function readMask(){r.push(g.getParameter(g.FRAMEBUFFER_BINDING)===f)}"
                    + "requestAnimationFrame(function(){requestAnimationFrame(function(){"
                    + "readMask();g.bindFramebuffer(g.FRAMEBUFFER,null);read();"
                    + "var a=document.createElement('canvas').getContext('2d');a.drawImage(c,0,0);"
                    + "r.push(a.getImageData(0,0,1,1).data[3],g.getParameter(g.COLOR_WRITEMASK)[0],"
                    + "g.getParameter(g.DEPTH_WRITEMASK),g.getParameter(g.STENCIL_WRITEMASK),g.getError());"
                    + "document.title=r.join(',')})})}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("255.0.0.255,true,true,0.0.0.0,0,false,false,0,0", result, "composited buffer");
            Check.equal(0xffff0000, paint(panel).getRGB(50, 40), "published red frame");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks offscreen attachment validity, separate storage and default restoration.
     * 화면 밖 버퍼의 연결 상태와 분리된 저장 공간, 기본 대상 복구를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLFramebuffer() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "c.width=2;c.height=2;var g=c.getContext('webgl',{alpha:false});"
                    + "if(!g)document.title='absent';else{var F=g.FRAMEBUFFER,R=g.RENDERBUFFER,T=g.TEXTURE_2D,C=g.COLOR_ATTACHMENT0,"
                    + "f=g.createFramebuffer(),z=g.createRenderbuffer(),t=g.createTexture(),a=new Uint8Array(64);"
                    + "function status(){return g.checkFramebufferStatus(F)}function read(){g.readPixels(0,0,4,4,g.RGBA,g.UNSIGNED_BYTE,a);"
                    + "return a.slice(60).join('.')}function clear(r,b){g.clearColor(r,0,b,1);g.clear(0x4500)}"
                    + "clear(1,0);var v=[g.isFramebuffer(f)];g.bindFramebuffer(F,f);v.push(g.isFramebuffer(f),status()==g.FRAMEBUFFER_INCOMPLETE_MISSING_ATTACHMENT);"
                    + "clear(0,1);a.fill(33);v.push(g.getError(),read(),g.getError());"
                    + "g.bindTexture(T,t);g.texImage2D(T,0,g.RGBA,4,4,0,g.RGBA,g.UNSIGNED_BYTE,null);"
                    + "g.framebufferTexture2D(F,C,T,t,0);v.push(status()==g.FRAMEBUFFER_COMPLETE,read(),"
                    + "g.getFramebufferAttachmentParameter(F,C,g.FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)===t);"
                    + "g.bindRenderbuffer(R,z);g.renderbufferStorage(R,g.DEPTH_STENCIL,4,3);"
                    + "g.framebufferRenderbuffer(F,g.DEPTH_STENCIL_ATTACHMENT,R,z);v.push(status()==g.FRAMEBUFFER_INCOMPLETE_DIMENSIONS);"
                    + "g.renderbufferStorage(R,g.DEPTH_STENCIL,4,4);v.push(status()==g.FRAMEBUFFER_COMPLETE,"
                    + "g.getRenderbufferParameter(R,g.RENDERBUFFER_STENCIL_SIZE));clear(0,1);v.push(read());"
                    + "var d=new OffscreenCanvas(2,2).getContext('2d');d.drawImage(c,0,0);v.push(d.getImageData(0,0,1,1).data.join('.'));"
                    + "c.height=3;v.push(g.getParameter(g.FRAMEBUFFER_BINDING)===f,g.getParameter(g.RENDERBUFFER_BINDING)===z,read());"
                    + "g.deleteRenderbuffer(z);g.deleteTexture(t);v.push(status()==g.FRAMEBUFFER_INCOMPLETE_MISSING_ATTACHMENT);"
                    + "var b=g.createRenderbuffer();g.bindRenderbuffer(R,b);g.enable(g.SCISSOR_TEST);g.scissor(0,0,1,1);"
                    + "g.renderbufferStorage(R,g.RGBA4,4,4);g.framebufferRenderbuffer(F,C,R,b);v.push(read());"
                    + "g.disable(g.SCISSOR_TEST);clear(1,1);v.push(read());g.deleteFramebuffer(f);"
                    + "g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,a);v.push(g.getParameter(g.FRAMEBUFFER_BINDING)===null,"
                    + "a.slice(0,4).join('.'),g.isFramebuffer(f),g.getError());document.title=v.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("false,true,true,1286,33.33.33.33,1286,true,0.0.0.0,true,true,true,8,0.0.255.255,255.0.0.255,"
                    + "true,true,0.0.255.255,true,0.0.0.0,255.0.255.255,true,0.0.0.255,false,0", result, "framebuffer");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Builds a triangle with adjustable color and depth. / 색과 깊이를 바꿀 수 있는 삼각형을 준비한다. */
    private static final String LAYERS = "var p=g.createProgram();function stage(k,t){var s=g.createShader(k);g.shaderSource(s,t);g.compileShader(s);"
            + "if(!g.getShaderParameter(s,g.COMPILE_STATUS))throw Error(g.getShaderInfoLog(s));g.attachShader(p,s)}"
            + "stage(g.VERTEX_SHADER,'attribute vec2 pos;uniform float z;void main(){gl_Position=vec4(pos,z,1.);}');"
            + "stage(g.FRAGMENT_SHADER,'precision mediump float;uniform vec4 paint;void main(){gl_FragColor=paint;}');"
            + "g.linkProgram(p);g.useProgram(p);var a=g.getAttribLocation(p,'pos');g.bindBuffer(g.ARRAY_BUFFER,g.createBuffer());"
            + "g.bufferData(g.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,0,1]),g.STATIC_DRAW);"
            + "g.vertexAttribPointer(a,2,g.FLOAT,false,0,0);g.enableVertexAttribArray(a);"
            + "var z=g.getUniformLocation(p,'z'),paint=g.getUniformLocation(p,'paint');"
            + "function draw(d,x,y,b,t){g.uniform1f(z,d);g.uniform4f(paint,x,y,b,t);g.drawArrays(g.TRIANGLES,0,3)}"
            + "function pixel(){var bytes=new Uint8Array(4);g.readPixels(60,40,1,1,g.RGBA,g.UNSIGNED_BYTE,bytes);return bytes.join('.')}";

    /** Checks name translation across pre-link binding and active variable queries.
     * 링크 전 속성 지정과 활성 변수 조회에서 이름 치환을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLShaderNames() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + "var p=g.createProgram();function add(k,t){var s=g.createShader(k);g.shaderSource(s,t);"
                    + "g.compileShader(s);g.attachShader(p,s);return g.getShaderSource(s)==t}"
                    + "g.bindAttribLocation(p,3,'uint');var same=add(g.VERTEX_SHADER,'attribute vec4 uint;"
                    + "void main(){gl_Position=uint*length(uint);}');add(g.FRAGMENT_SHADER,'precision mediump float;"
                    + "struct S{vec4 X__Xu;};uniform S buffer;void main(){gl_FragColor=buffer.X__Xu;}');"
                    + "g.linkProgram(p);g.useProgram(p);var u=g.getUniformLocation(p,'buffer.X__Xu');"
                    + "g.uniform4f(u,1,2,3,4);document.title=[same,g.getActiveAttrib(p,0).name,g.getAttribLocation(p,'uint'),"
                    + "g.getAttribLocation(p,'webgl_Nuint'),g.getActiveUniform(p,0).name,g.getUniform(p,u)[2],"
                    + "g.getUniformLocation(p,'webgl_Nbuffer.X__Xu')===null,g.getError()].join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("true,uint,3,-1,buffer.X__Xu,3,true,0", result, "public shader names");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Links alternating stages to check qualifier lifetime and rejected redeclarations.
     * 한정자의 수명과 재선언 거부를 확인하려고 셰이더 단계를 번갈아 링크한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLStageDeclarations() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + "function stage(k,t){var s=g.createShader(k);g.shaderSource(s,t);g.compileShader(s);return s}"
                    + "function pair(q,r,u){var p=g.createProgram();var v=stage(g.VERTEX_SHADER,q+'varying mediump vec4 a;"
                    + "uniform '+u+' vec4 b;void main(){a=b;gl_Position=b;}');"
                    + "var f=stage(g.FRAGMENT_SHADER,'precision mediump float;'+r+'varying mediump vec4 a;"
                    + "uniform mediump vec4 b;void main(){gl_FragColor=a+b;}');g.attachShader(p,v);g.attachShader(p,f);"
                    + "g.linkProgram(p);return g.getProgramParameter(p,g.LINK_STATUS)?1:0}"
                    + "function bad(body){var s=stage(g.VERTEX_SHADER,body+'void main(){gl_Position=vec4(0.);}');"
                    + "return g.getShaderParameter(s,g.COMPILE_STATUS)?1:0}"
                    + "var inv='invariant ',mid='mediump';document.title=[pair('','',mid),pair('',inv,mid),"
                    + "pair('#pragma STDGL invariant(all)\\n',inv,mid),pair('','',mid),pair('','','highp'),"
                    + "bad('int f(int x){int x=3;return x;}'),bad('struct S{int n;};S a;S b=+a;'),g.getError()].join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("1,0,1,1,0,0,0,0", result, "shader declarations");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks zero initialization and global evaluation order on consecutive draws.
     * 연속 그리기에서 영 초기화와 전역 변수 계산 순서를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLInitialization() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String program = LAYERS.replace("void main(){gl_FragColor=paint;}",
                    "struct S{vec4 a[2];};S state;vec4 raw=paint;vec4 copy=raw+state.a[0];"
                    + "void main(){vec4 values[2],first=values[1];struct {float f;} local;"
                    + "gl_FragColor=copy+first+vec4(local.f)+state.a[1];}");
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + program + "draw(0,1,0,0,1);var v=pixel();draw(0,0,1,0,1);document.title=v+','+pixel()+','+g.getError()}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("255.0.0.255,0.255.0.255,0", result, "private initialization per invocation");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Moves a triangle through three animation frames and checks the displayed final frame.
     * 애니메이션 세 프레임 동안 삼각형을 움직이고 마지막 표시 화면을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLAnimation() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            paint(panel);
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + LAYERS
                    + "var i=0,r=[],last=-1;function frame(t){"
                    + "if(!(t>last)){document.title='frame clock '+last+' '+t;return}last=t;"
                    + "g.viewport(i*40-40,0,120,80);draw(0,1,0,0,1);"
                    + "var b=new Uint8Array(4);for(var x=20;x<120;x+=40){"
                    + "g.readPixels(x,40,1,1,g.RGBA,g.UNSIGNED_BYTE,b);r.push(b[0])}"
                    + "if(++i<3)requestAnimationFrame(frame);else document.title=r.join('.')+':'+g.getError()}"
                    + "requestAnimationFrame(frame)}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("255.0.0.0.255.0.0.0.255:0", result, "moving triangle");
            BufferedImage image = paint(panel);
            long deadline = System.currentTimeMillis() + 3000;
            // 제목 변경과 렌더러의 마지막 그림 반영은 별도 EDT 작업으로 도착할 수 있다.
            while (image.getRGB(100, 40) != 0xffff0000 && System.currentTimeMillis() < deadline) {
                Thread.sleep(10);
                image = paint(panel);
            }
            Check.equal(0xffff0000, image.getRGB(100, 40), "last triangle position");
            Check.isTrue(image.getRGB(20, 40) != 0xffff0000, "no stale triangle");
            panel.setPage("about:blank");
            drained(initial);
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks WebGL 2 vertex array identity and lifetime across restoration.
     * WebGL 2 정점 배열의 형식과 복원 전후의 수명을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2VertexArray() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + LAYERS
                    + "var o=g.createVertexArray(),r=[o instanceof WebGLVertexArrayObject,!g.isVertexArray(o),"
                    + "g.getExtension('OES_vertex_array_object')===null,g.getSupportedExtensions().indexOf('OES_vertex_array_object')<0];"
                    + "g.bindVertexArray(o);var b=g.createBuffer();g.bindBuffer(g.ELEMENT_ARRAY_BUFFER,b);"
                    + "r.push(g.isVertexArray(o),g.getParameter(g.VERTEX_ARRAY_BINDING)===o);g.bindVertexArray(null);"
                    + "draw(0,1,0,0,1);r.push(pixel(),g.getParameter(g.ELEMENT_ARRAY_BUFFER_BINDING)===null);"
                    + "g.bindVertexArray(o);r.push(g.getParameter(g.ELEMENT_ARRAY_BUFFER_BINDING)===b);g.deleteVertexArray(o);"
                    + "r.push(g.getParameter(g.VERTEX_ARRAY_BINDING)===null,!g.isVertexArray(o));g.bindVertexArray(o);r.push(g.getError());"
                    + "var h=new OffscreenCanvas(1,1).getContext('webgl2');o=g.createVertexArray();g.bindVertexArray(o);"
                    + "h.bindVertexArray(o);r.push(h.getError());var l=g.getExtension('WEBGL_lose_context'),s=g.createSampler();g.bindSampler(0,s);"
                    + "c.addEventListener('webglcontextlost',function(v){v.preventDefault();setTimeout(function(){l.restoreContext()},0)});"
                    + "c.addEventListener('webglcontextrestored',function(){r.push(g.isSampler(s),g.getParameter(g.SAMPLER_BINDING)===null);"
                    + "g.bindSampler(0,s);r.push(g.getError(),g.isVertexArray(o));g.bindVertexArray(o);"
                    + "r.push(g.getError());document.title=r.join(',')});l.loseContext()}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,true,true,true,true,255.0.0.255,true,true,true,true,1282,1282,false,true,1282,false,1282", result, "core vertex arrays");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks array-local pointers, shared values and extension renewal on restore.
     * 배열별 포인터와 공유 값, 복원 뒤 확장의 갱신을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLVertexArray() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + LAYERS
                    + "var e=g.getExtension('oes_vertex_array_object'),o=e.createVertexArrayOES(),r=[e.isVertexArrayOES(o)];"
                    + "e.bindVertexArrayOES(o);r.push(e.isVertexArrayOES(o),g.getVertexAttrib(a,g.VERTEX_ATTRIB_ARRAY_ENABLED));"
                    + "g.vertexAttrib1f(a,0.5);var b=g.createBuffer();g.bindBuffer(g.ELEMENT_ARRAY_BUFFER,b);"
                    + "e.bindVertexArrayOES(null);r.push(g.getVertexAttrib(a,g.CURRENT_VERTEX_ATTRIB)[0],"
                    + "g.getParameter(g.ELEMENT_ARRAY_BUFFER_BINDING)===null);draw(0,1,0,0,1);r.push(pixel());"
                    + "e.bindVertexArrayOES(o);r.push(g.getParameter(g.ELEMENT_ARRAY_BUFFER_BINDING)===b);"
                    + "var l=g.getExtension('WEBGL_lose_context');"
                    + "c.addEventListener('webglcontextlost',function(v){v.preventDefault();setTimeout(function(){l.restoreContext()},0)});"
                    + "c.addEventListener('webglcontextrestored',function(){var n=g.getExtension('OES_vertex_array_object');"
                    + "r.push(e!==n,n.isVertexArrayOES(o));n.bindVertexArrayOES(o);r.push(g.getError());"
                    + "document.title=r.join(',')});l.loseContext()}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("false,true,false,0.5,true,255.0.0.255,true,true,false,1282", result, "vertex array state");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks depth comparison, winding, stencil and resize with masks.
     * 깊이 판정, 면 방향, 스텐실과 쓰기 제한 중 크기 변경을 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLDepth() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl',{stencil:true});if(!g)document.title='absent';else{"
                    + LAYERS
                    + "g.enable(g.DEPTH_TEST);draw(-.5,1,0,0,1);draw(.5,0,0,1,1);var v=[pixel()];"
                    + "g.depthFunc(g.GREATER);draw(.5,0,0,1,1);v.push(pixel());g.disable(g.DEPTH_TEST);"
                    + "g.enable(g.CULL_FACE);g.frontFace(g.CW);g.cullFace(g.BACK);draw(0,1,1,0,1);v.push(pixel());"
                    + "g.frontFace(g.CCW);g.enable(g.STENCIL_TEST);g.stencilFunc(g.ALWAYS,3,255);g.stencilOp(g.KEEP,g.KEEP,g.REPLACE);"
                    + "g.colorMask(false,false,false,false);draw(0,1,1,1,1);v.push(pixel());g.colorMask(true,true,true,true);"
                    + "g.stencilOp(g.KEEP,g.KEEP,g.KEEP);g.stencilFunc(g.EQUAL,2,255);draw(0,1,1,0,1);v.push(pixel());"
                    + "g.stencilFunc(g.EQUAL,3,255);draw(0,0,1,0,1);v.push(pixel(),g.getError());"
                    + "g.stencilMaskSeparate(g.FRONT,1);draw(0,1,1,1,1);v.push(g.getError());"
                    + "g.clearDepth(0);g.clearStencil(3);g.stencilMask(0);g.depthMask(false);g.colorMask(true,false,true,true);"
                    + "g.depthRange(.25,.75);c.width=121;v.push(pixel(),g.getParameter(g.COLOR_WRITEMASK).join('.'),"
                    + "g.getParameter(g.DEPTH_RANGE).join('.'),g.getParameter(g.STENCIL_BACK_REF),g.getParameter(g.DEPTH_WRITEMASK));"
                    + "g.enable(g.DEPTH_TEST);g.depthFunc(g.LESS);g.stencilFunc(g.EQUAL,0,255);draw(0,1,1,1,1);v.push(pixel(),g.getError());"
                    + "g.depthRange(1,0);v.push(g.getError());g.depthFunc(0);v.push(g.getError(),g.getParameter(g.DEPTH_FUNC)==g.LESS);"
                    + "document.title=v.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("255.0.0.255,0.0.255.255,0.0.255.255,0.0.255.255,0.0.255.255,0.255.0.255,0,1282,"
                    + "0.0.0.0,true.false.true.true,0.25.0.75,3,false,255.0.255.255,0,1282,1280,true", result, "depth");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks blend factors and equations, line width, hints, and sample coverage.
     * 혼합 계수와 연산, 선 너비, 힌트와 표본 적용 범위를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLBlend() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + LAYERS
                    + "var v=[g.isEnabled(g.DITHER),g.isEnabled(g.BLEND)];g.disable(g.DITHER);g.enable(g.BLEND);"
                    + "g.clearColor(0,0,1,1);g.clear(g.COLOR_BUFFER_BIT);"
                    + "g.blendFuncSeparate(g.SRC_ALPHA,g.ONE_MINUS_SRC_ALPHA,g.ZERO,g.ONE);draw(0,1,0,0,.5);"
                    + "var q=pixel().split('.');v.push(Math.abs(q[0]-128)<=1&&q[1]==0&&Math.abs(q[2]-128)<=1&&q[3]==255);"
                    + "g.blendFunc(g.ONE,g.ONE);g.blendEquationSeparate(g.FUNC_REVERSE_SUBTRACT,g.FUNC_ADD);"
                    + "draw(0,1,0,1,1);v.push(pixel(),g.getParameter(g.BLEND_SRC_RGB),g.getParameter(g.BLEND_EQUATION_ALPHA)==g.FUNC_ADD);"
                    + "g.blendFunc(g.CONSTANT_ALPHA,g.CONSTANT_COLOR);v.push(g.getError());g.blendEquation(0);v.push(g.getError());"
                    + "g.blendColor(2,-1,.25,1);g.blendEquation(g.FUNC_ADD);g.blendFunc(g.CONSTANT_COLOR,g.ZERO);"
                    + "draw(0,1,1,0,1);g.flush();g.finish();v.push(pixel(),g.getParameter(g.BLEND_COLOR).join('/'));"
                    + "g.sampleCoverage(.5,true);g.polygonOffset(1,-2);g.hint(g.GENERATE_MIPMAP_HINT,g.NICEST);g.lineWidth(1);"
                    + "c.width=130;v.push(g.getParameter(g.SAMPLE_COVERAGE_INVERT),g.getParameter(g.SAMPLE_COVERAGE_VALUE),"
                    + "g.getParameter(g.POLYGON_OFFSET_UNITS),g.getParameter(g.GENERATE_MIPMAP_HINT)==g.NICEST,"
                    + "g.getParameter(g.ALIASED_LINE_WIDTH_RANGE)[1]>=1,g.getParameter(g.LINE_WIDTH),g.getError());"
                    + "g.lineWidth(0);v.push(g.getError());document.title=v.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("true,false,true,0.0.0.255,1,true,1282,1280,255.0.0.255,1/0/0.25/1,true,0.5,-2,true,true,1,0,1281",
                    result, "blend");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Creates an ES 3 program using the supplied fragment body and reads its center.
     * 지정한 프래그먼트 본문으로 ES 3 프로그램을 만들고 중앙 화소를 읽는다. */
    private static final String PROGRAM2 = "function program(g,src){var p=g.createProgram();function add(k,t){var s=g.createShader(k);"
            + "g.shaderSource(s,'#version 300 es\\n'+t);g.compileShader(s);if(!g.getShaderParameter(s,g.COMPILE_STATUS))"
            + "throw Error(g.getShaderInfoLog(s));g.attachShader(p,s)}"
            + "add(g.VERTEX_SHADER,'layout(location=0) in vec2 pos;void main(){gl_Position=vec4(pos,0.,1.);}');"
            + "add(g.FRAGMENT_SHADER,'precision highp float;precision highp int;layout(location=0) out vec4 color;'+src);"
            + "g.linkProgram(p);if(!g.getProgramParameter(p,g.LINK_STATUS))throw Error(g.getProgramInfoLog(p));g.useProgram(p);"
            + "g.bindBuffer(g.ARRAY_BUFFER,g.createBuffer());g.bufferData(g.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,0,1]),g.STATIC_DRAW);"
            + "g.vertexAttribPointer(0,2,g.FLOAT,false,0,0);g.enableVertexAttribArray(0);return p}"
            + "function pixel(){var v=new Uint8Array(4);g.drawArrays(g.TRIANGLES,0,3);"
            + "g.readPixels(60,40,1,1,g.RGBA,g.UNSIGNED_BYTE,v);return v.join('.')}";



    /** Verifies source ranges in units of elements.
     * 원소 단위 uniform 입력 구간을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2UniformRange() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "function sample(g){"+ LAYERS
                    + "var v=new Float32Array([7,7,1,0,0,1,7]).subarray(1,7);g.uniform4fv(paint,v,1,4);"
                    + "var r=[g.getError(),g.getUniform(p,paint).join('.')];g.uniform4fv(paint,[9,0,1,0,1],1,0);"
                    + "g.drawArrays(g.TRIANGLES,0,3);r.push(g.getError(),pixel());"
                    + "g.uniform4fv(paint,v,-1,4);r.push(g.getError());g.uniform4fv(paint,v,3,4);r.push(g.getError());"
                    + "g.uniform4fv(paint,v,4294967297,4);r.push(g.getError());g.uniform4fv(paint,v,6);r.push(g.getError());"
                    + "g.uniform4fv(paint,[0,0,1,1],1,1);r.push(g.getError(),g.getUniform(p,paint).join('.'));return r}"
                    + "var r=sample(g),h=document.createElement('canvas').getContext('webgl');r.push(sample(h).slice(-2).join('/'));"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0,1.0.0.1,0,0.255.0.255,1281,1281,1281,1281,1281,0.1.0.1,0/0.0.1.1", result, "UniformRange");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks unsigned values across the JNI boundary.
     * JNI 경계 양쪽의 부호 없는 정수 값을 비교한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Unsigned() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var src='uniform uvec4 v;uniform uint n;void main(){color=n==4294967295u?vec4(v):vec4(0.);}';"
                    + "var p=program(g,src),n=g.getUniformLocation(p,'n'),v=g.getUniformLocation(p,'v');"
                    + "g.uniform1ui(n,-1);g.uniform4ui(v,1,-1,2147483648,0);var a=g.getUniform(p,v);"
                    + "var r=[g.getUniform(p,n),a instanceof Uint32Array,a.join('.'),g.getError()];"
                    + "g.uniform4uiv(v,new Uint32Array([6,1,0,1,1,6]),1,4);r.push(pixel(),g.getError());"
                    + "g.uniform1i(n,4);r.push(g.getError());g.uniform2ui(n,4,5);r.push(g.getError());"
                    + "var h=new OffscreenCanvas(1,1).getContext('webgl2');program(h,src);h.uniform1ui(n,1);r.push(h.getError());"
                    + "r.push(g.UNSIGNED_INT_VEC4,typeof WebGLRenderingContext.prototype.uniform1ui,g.getUniform(p,n));"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("4294967295,true,1.4294967295.2147483648.0,0,255.0.255.255,0,1282,1282,1282,36296,undefined,4294967295", result, "Unsigned");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks all rectangular shapes, transpose and mismatches.
     * 직사각 행렬 여섯 가지와 전치 및 형식 불일치를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Matrix() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],dims=['2x3','2x4','3x2','3x4','4x2','4x3'];for(var i=0;i<6;i++){"
                    + "var d=dims[i],w=+d[0],h=+d[2],src='uniform mat'+d+' m;void main(){color=vec4(m[0][0],m[1][0]/2.,0.,1.);}';"
                    + "var p=program(g,src),m=g.getUniformLocation(p,'m'),fn='uniformMatrix'+d+'fv',v=[0],out=[];"
                    + "for(var j=1;j<=w*h;j++)v.push(j);for(var x=0;x<w;x++)for(var y=0;y<h;y++)out.push(y*w+x+1);"
                    + "g[fn](m,true,v,1);var a=g.getUniform(p,m);r.push(a instanceof Float32Array&&a.join()==out.join()"
                    + "&&g.getActiveUniform(p,0).type==g['FLOAT_MAT'+d]&&pixel()=='255.255.0.255'&&g.getError()==0);"
                    + "g[fn](m,false,v,0,w*h);if(g.getUniform(p,m).join()!=v.slice(0,-1).join())throw Error(d);}"
                    + "g.uniformMatrix4x3fv(m,false,[1]);r.push(g.getError());g.uniformMatrix3x4fv(m,false,v,1);r.push(g.getError());"
                    + "g.uniformMatrix4x3fv(null,true,v,1);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,true,true,true,true,1281,1282,0", result, "Matrix");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks linked input and fragment output locations.
     * 링크한 입력과 프래그먼트 출력 위치를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Locations() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'layout(location=2) out vec4 alt;void main(){alt=vec4(1.);color=vec4(0.);}');"
                    + "var r=[g.getAttribLocation(p,'pos'),g.getActiveAttrib(p,0).name,g.getFragDataLocation(p,'alt'),"
                    + "g.getFragDataLocation(p,'missing'),g.getError(),g.getFragDataLocation(g.createProgram(),'alt'),g.getError(),"
                    + "typeof WebGLRenderingContext.prototype.getFragDataLocation];"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0,pos,2,-1,0,-1,1282,undefined", result, "Locations");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Compares ES 3 resource constants with their public values.
     * ES 3 자원 상수와 공개 조회값을 비교한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Limits() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "function get(key){return g.getParameter(g[key])}var expr=['gl_MaxVertexOutputVectors=='+get('MAX_VERTEX_OUTPUT_COMPONENTS')/4,"
                    + "'gl_MaxFragmentInputVectors=='+get('MAX_FRAGMENT_INPUT_COMPONENTS')/4,'gl_MaxDrawBuffers=='+get('MAX_DRAW_BUFFERS'),"
                    + "'gl_MaxVertexUniformVectors=='+get('MAX_VERTEX_UNIFORM_COMPONENTS')/4,"
                    + "'gl_MaxFragmentUniformVectors=='+get('MAX_FRAGMENT_UNIFORM_COMPONENTS')/4,"
                    + "'gl_MinProgramTexelOffset=='+get('MIN_PROGRAM_TEXEL_OFFSET'),'gl_MaxProgramTexelOffset=='+get('MAX_PROGRAM_TEXEL_OFFSET')];"
                    + "program(g,'void main(){color=('+expr.join('&&')+')?vec4(1.):vec4(0.);}');"
                    + "var r=[pixel(),get('MAX_DRAW_BUFFERS')>=4,get('MAX_COLOR_ATTACHMENTS')>=4,get('MAX_VARYING_COMPONENTS')>=60,"
                    + "get('MAX_VERTEX_OUTPUT_COMPONENTS')>=64,get('MAX_FRAGMENT_INPUT_COMPONENTS')>=60,g.getError()];"
                    + "var h=new OffscreenCanvas(1,1).getContext('webgl');r.push(h.getParameter(g.MAX_DRAW_BUFFERS)===null,h.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("255.255.255.255,true,true,true,true,true,0,true,1280", result, "Limits");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks the unsigned sentinel, the timeout and the two prototypes.
     * 무부호 특수값과 만료 시간 및 두 버전의 프로토타입을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Constants() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[g.INVALID_INDEX,WebGL2RenderingContext.INVALID_INDEX,g.TIMEOUT_IGNORED,WebGL2RenderingContext.TIMEOUT_IGNORED,"
                    + "WebGL2RenderingContext.prototype.RGBA8,g.DRAW_BUFFER15,g.COLOR_ATTACHMENT15,"
                    + "typeof WebGLRenderingContext.prototype.RGBA8,typeof WebGLRenderingContext.INVALID_INDEX];"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("4294967295,4294967295,-1,-1,32856,34868,36079,undefined,undefined", result, "Constants");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks discard, derivative quality, blend equations and large device limits.
     * 래스터 폐기와 미분 품질, 혼합식 및 큰 장치 한도를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2State() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'void main(){color=vec4(0.,1.,1.,1.);}');g.clearColor(1,0,0,1);g.clear(g.COLOR_BUFFER_BIT);"
                    + "var d=g.RASTERIZER_DISCARD,h=g.FRAGMENT_SHADER_DERIVATIVE_HINT,r=[g.isEnabled(d),g.getParameter(h)];"
                    + "g.enable(d);r.push(g.getParameter(d),pixel());g.disable(d);r.push(pixel());"
                    + "g.hint(h,g.NICEST);g.blendEquationSeparate(g.MIN,g.MAX);r.push(g.getParameter(h),g.getParameter(g.BLEND_EQUATION_RGB),"
                    + "g.getParameter(g.BLEND_EQUATION_ALPHA),g.getParameter(g.MAX_ELEMENT_INDEX)>=16777215,g.getParameter(g.MAX_UNIFORM_BLOCK_SIZE)>=16384,"
                    + "g.getParameter(g.MAX_TEXTURE_LOD_BIAS)>=2,g.getError());var f=new OffscreenCanvas(1,1).getContext('webgl');"
                    + "f.enable(d);r.push(f.getError());f.hint(h,g.FASTEST);r.push(f.getError());f.blendEquation(g.MAX);r.push(f.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("false,4352,true,255.0.0.255,0.255.255.255,4354,32775,32776,true,true,true,0,1280,1280,1280", result, "State");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Compares signed and unsigned vertex constants with captured integer pointers.
     * 정점의 부호 있는 상수·부호 없는 상수와 배열에 저장된 정수 포인터를 대조한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2IntegerInputs() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2.replace("in vec2 pos;", "in vec2 pos;layout(location=1) in uint key;layout(location=2) in int polarity;")
                            .replace("vec4(pos,0.,1.)", "vec4(pos,key==4294967295u&&polarity<0?0.:2.,1.)")
                    + "var p=program(g,'void main(){color=vec4(0.,1.,0.,1.);}');"
                    + "var r=[];g.vertexAttribI4i(2,-2,0,0,1);g.vertexAttribI4ui(1,-1,2,3,4);"
                    + "var u=g.getVertexAttrib(1,g.CURRENT_VERTEX_ATTRIB);r.push(u instanceof Uint32Array,u[0],pixel(),g.getError());"
                    + "g.vertexAttribI4iv(2,new Int32Array([-3,4,5,1]));r.push(g.getVertexAttrib(2,g.CURRENT_VERTEX_ATTRIB) instanceof Int32Array);"
                    + "g.bindBuffer(g.ARRAY_BUFFER,g.createBuffer());g.bufferData(g.ARRAY_BUFFER,new Uint32Array([-1,-1,-1]),g.STATIC_DRAW);"
                    + "g.enableVertexAttribArray(1);g.vertexAttribIPointer(1,1,g.INT,0,0);g.drawArrays(g.TRIANGLES,0,3);r.push(g.getError());"
                    + "g.vertexAttribIPointer(1,1,g.UNSIGNED_INT,0,0);g.clear(g.COLOR_BUFFER_BIT);r.push(pixel(),g.getError(),"
                    + "g.getVertexAttrib(1,g.VERTEX_ATTRIB_ARRAY_INTEGER));g.vertexAttribIPointer(1,1,g.FLOAT,0,0);r.push(g.getError());"
                    + "g.disableVertexAttribArray(1);g.vertexAttrib4f(1,0,0,0,0);g.drawArrays(g.TRIANGLES,0,3);r.push(g.getError());"
                    + "g.vertexAttribI4uiv(1,[-1,2,3,4]);r.push(pixel(),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,4294967295,0.255.0.255,0,true,1282,0.255.0.255,0,true,1280,1282,0.255.0.255,0", result, "IntegerInputs");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks half floats and packed normalized 2/10/10/10 vertices.
     * 반정밀도 실수와 압축된 정규화 2/10/10/10 정점을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Packed() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2.replace("in vec2 pos;", "in vec2 pos;layout(location=1) in vec4 rgb;out vec4 paint;")
                            .replace("gl_Position=", "paint=rgb;gl_Position=")
                    + "var p=program(g,'in vec4 paint;void main(){color=paint;}'),r=[],u=g.UNSIGNED_INT_2_10_10_10_REV;"
                    + "g.bindBuffer(g.ARRAY_BUFFER,g.createBuffer());g.enableVertexAttribArray(1);"
                    + "function draw(t,v){g.bufferData(g.ARRAY_BUFFER,new Uint32Array([v,v,v]),g.STATIC_DRAW);"
                    + "g.vertexAttribPointer(1,4,t,true,0,0);r.push(pixel(),g.getError())}"
                    + "draw(u,0xc00003ff);draw(g.INT_2_10_10_10_REV,0x4007fc00);"
                    + "g.bufferData(g.ARRAY_BUFFER,new Uint16Array([0,0,15360,0,0,15360,0,0,15360]),g.STATIC_DRAW);"
                    + "g.vertexAttribPointer(1,3,g.HALF_FLOAT,false,0,0);r.push(pixel(),g.getError());"
                    + "g.vertexAttribPointer(1,3,u,false,0,0);r.push(g.getError());g.vertexAttribPointer(1,4,u,false,0,2);r.push(g.getError());"
                    + "g.vertexAttribIPointer(1,4,u,0,0);r.push(g.getError());g.vertexAttribIPointer(1,2,g.HALF_FLOAT,0,0);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("255.0.0.255,0,0.255.0.255,0,0.0.255.255,0,1282,1282,1280,1280", result, "Packed");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks built-in vertex IDs without an application attribute buffer.
     * 사용자 속성 버퍼 없이 내장 정점 ID를 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Identifiers() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2.replace("layout(location=0) in vec2 pos;", "")
                            .replace("vec4(pos,0.,1.)", "vec4(gl_VertexID==1?3.:-1.,gl_VertexID==2?3.:-1.,0.,1.)")
                    + "var p=program(g,'void main(){color=vec4(0.,1.,0.,1.);}');g.disableVertexAttribArray(0);"
                    + "var n=g.getProgramParameter(p,g.ACTIVE_ATTRIBUTES),r=[g.getAttribLocation(p,'gl_VertexID'),"
                    + "n===0||n===1&&g.getActiveAttrib(p,0).name==='gl_VertexID',pixel(),g.getError()];"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("-1,true,0.255.0.255,0", result, "Identifiers");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks array-local divisors and bounds for both instanced calls.
     * 두 인스턴스 그리기 호출에서 배열별 제수와 범위를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Instances() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2.replace("in vec2 pos;", "in vec2 pos;layout(location=1) in float delta;flat out int id;")
                            .replace("gl_Position=vec4(pos,", "id=gl_InstanceID;gl_Position=vec4(pos.x*.5+delta,pos.y,")
                    + "var p=program(g,'flat in int id;void main(){color=id==0?vec4(1,0,0,1):vec4(0,1,0,1);}');"
                    + "g.bindBuffer(g.ARRAY_BUFFER,g.createBuffer());g.bufferData(g.ARRAY_BUFFER,new Float32Array([-.5,.5]),g.STATIC_DRAW);"
                    + "g.vertexAttribPointer(1,1,g.FLOAT,false,0,0);g.enableVertexAttribArray(1);g.vertexAttribDivisor(1,1);"
                    + "function read(x){var v=new Uint8Array(4);g.readPixels(x,40,1,1,g.RGBA,g.UNSIGNED_BYTE,v);return v.join('.')}"
                    + "g.drawArraysInstanced(g.TRIANGLES,0,3,2);var r=[g.getError(),read(30),read(90)];"
                    + "g.bindVertexArray(g.createVertexArray());r.push(g.getVertexAttrib(1,g.VERTEX_ATTRIB_ARRAY_DIVISOR));"
                    + "g.vertexAttribDivisor(1,-1);r.push(g.getVertexAttrib(1,g.VERTEX_ATTRIB_ARRAY_DIVISOR));g.bindVertexArray(null);"
                    + "g.bindBuffer(g.ELEMENT_ARRAY_BUFFER,g.createBuffer());g.bufferData(g.ELEMENT_ARRAY_BUFFER,new Uint8Array([0,1,2]),g.STATIC_DRAW);"
                    + "g.clear(g.COLOR_BUFFER_BIT);g.drawElementsInstanced(g.TRIANGLES,3,g.UNSIGNED_BYTE,0,2);r.push(g.getError(),read(30),read(90));"
                    + "g.drawArraysInstanced(4,0,3,3);r.push(g.getError());g.vertexAttribDivisor(1,2);g.drawArraysInstanced(4,0,3,3);"
                    + "r.push(g.getError());g.drawArraysInstanced(4,0,999,0);r.push(g.getError());g.drawArraysInstanced(4,0,3,-1);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0,255.0.0.255,0.255.0.255,0,4294967295,0,255.0.0.255,0.255.0.255,1282,0,0,1281", result, "Instances");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks fixed restart indices, truncated buffers and reversed ranges.
     * 고정 재시작 인덱스와 잘린 버퍼, 역순 범위를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Range() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'void main(){color=vec4(1.,1.,0.,1.);}'),r=[];g.bindBuffer(g.ELEMENT_ARRAY_BUFFER,g.createBuffer());"
                    + "function run(A,t){g.clear(g.COLOR_BUFFER_BIT);g.bufferData(g.ELEMENT_ARRAY_BUFFER,new A([1,2,-1,0,1,2]),g.STATIC_DRAW);"
                    + "g.drawRangeElements(g.TRIANGLES,0,2,6,t,0);var v=new Uint8Array(4);g.readPixels(60,40,1,1,g.RGBA,g.UNSIGNED_BYTE,v);"
                    + "r.push(v.join('.'),g.getError());g.drawElements(g.TRIANGLES,7,t,0);r.push(g.getError())}"
                    + "run(Uint8Array,g.UNSIGNED_BYTE);run(Uint16Array,g.UNSIGNED_SHORT);run(Uint32Array,g.UNSIGNED_INT);"
                    + "g.drawRangeElements(4,2,1,3,g.UNSIGNED_INT,12);r.push(g.getError());g.drawElements(4,3,g.UNSIGNED_INT,2);r.push(g.getError());"
                    + "g.bufferData(g.ELEMENT_ARRAY_BUFFER,new Uint32Array([0,1,4294967294]),g.STATIC_DRAW);"
                    + "g.drawRangeElements(4,0,2,3,g.UNSIGNED_INT,0);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("255.255.0.255,0,1282,255.255.0.255,0,1282,255.255.0.255,0,1282,1281,1282,1282", result, "Range");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Verifies copy restrictions and refresh of previously uploaded vertex data.
     * 복사 제한과 이미 올린 정점 자료의 갱신을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Copy() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'void main(){color=vec4(1.,0.,0.,1.);}'),r=[pixel()],a=g.getParameter(g.ARRAY_BUFFER_BINDING);"
                    + "var rd=g.COPY_READ_BUFFER,wr=g.COPY_WRITE_BUFFER,b=g.createBuffer();g.bindBuffer(rd,b);g.bindBuffer(wr,a);"
                    + "g.bufferData(rd,24,g.DYNAMIC_COPY);g.copyBufferSubData(rd,wr,0,0,24);g.clear(g.COLOR_BUFFER_BIT);"
                    + "r.push(pixel(),g.getBufferParameter(rd,g.BUFFER_SIZE),g.getBufferParameter(rd,g.BUFFER_USAGE)==g.DYNAMIC_COPY,g.getError());"
                    + "g.bindBuffer(wr,b);g.copyBufferSubData(rd,wr,0,4,8);r.push(g.getError());g.copyBufferSubData(rd,wr,0,8,8);r.push(g.getError());"
                    + "g.bindBuffer(g.ELEMENT_ARRAY_BUFFER,b);r.push(g.getError());g.bindBuffer(g.PIXEL_PACK_BUFFER,b);"
                    + "r.push(g.getParameter(g.PIXEL_PACK_BUFFER_BINDING)===b);g.deleteBuffer(b);"
                    + "r.push(g.getParameter(rd)===null,g.getParameter(wr)===null,g.getParameter(g.PIXEL_PACK_BUFFER_BINDING)===null,g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("255.0.0.255,0.0.0.0,24,true,0,1281,0,1282,true,true,true,true,0", result, "Copy");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks typed subviews, byte views and untouched destinations after an error.
     * 형식 배열과 바이트 뷰 구간 및 오류 뒤 대상 보존을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2SubData() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var a=g.ARRAY_BUFFER,r=[],b=g.createBuffer();g.bindBuffer(a,b);var v=new Uint16Array([7,9,20,30,40,50]);"
                    + "g.bufferData(a,v.subarray(1),g.STREAM_COPY,1,3);var x=new Uint16Array(6);x.fill(5);"
                    + "g.getBufferSubData(a,0,x.subarray(1,5),1,3);r.push(x.join('.'),g.getError());"
                    + "var view=new DataView(v.buffer,2,8);g.bufferSubData(a,2,view,6,0);g.getBufferSubData(a,0,new DataView(x.buffer,2,8),2,6);"
                    + "r.push(x.join('.'),g.getError());g.bufferData(a,v,g.STATIC_DRAW,4,3);r.push(g.getError(),g.getBufferParameter(a,g.BUFFER_SIZE));"
                    + "g.getBufferSubData(a,2,x,3,3);r.push(g.getError(),x.join('.'));g.bufferSubData(a,6,v,6);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("5.5.20.30.40.5,0,5.5.20.40.40.5,0,1281,6,1281,5.5.20.40.40.5,0", result, "SubData");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks aligned ranges and RGB storage after deleting a pixel buffer.
     * 픽셀 버퍼 삭제 뒤 정렬된 구간과 RGB 저장 형식을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Bindings() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + SAMPLER
                    + "var u=g.UNIFORM_BUFFER,b=g.createBuffer(),f=g.TRANSFORM_FEEDBACK_BUFFER,align=g.getParameter(g.UNIFORM_BUFFER_OFFSET_ALIGNMENT);"
                    + "g.bindBuffer(g.PIXEL_UNPACK_BUFFER,b);g.bindBufferRange(u,1,b,align,16);var r=[g.getIndexedParameter(g.UNIFORM_BUFFER_BINDING,1)===b,"
                    + "g.getIndexedParameter(g.UNIFORM_BUFFER_START,1)==align,g.getIndexedParameter(g.UNIFORM_BUFFER_SIZE,1),g.getError()];"
                    + "g.bindBufferRange(f,1,b,2,8);r.push(g.getError());g.bindBufferRange(f,1,b,4,5);r.push(g.getError());"
                    + "g.bindBufferBase(u,g.getParameter(g.MAX_UNIFORM_BUFFER_BINDINGS),b);r.push(g.getError());"
                    + "g.deleteBuffer(b);r.push(g.getIndexedParameter(g.UNIFORM_BUFFER_BINDING,1)===null,g.getParameter(g.PIXEL_UNPACK_BUFFER_BINDING)===null);"
                    + "g.texImage2D(t,0,g.RGBA8,1,1,0,rgba,byteType,new Uint8Array([255,0,255,255]));r.push(sample(),g.getError());"
                    + "g.texImage2D(t,0,g.RGB8,1,1,0,g.RGB,byteType,new Uint8Array([0,255,0]));r.push(sample(),g.getError());"
                    + "g.texImage2D(t,0,g.RGBA8,1,1,0,g.RGB,byteType,null);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,16,0,1281,1281,1281,true,true,255.0.255.255,0,0.255.0.255,0,1282", result, "Bindings");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks block names, layout, references and invalid indices.
     * 블록 이름과 배치, 단계별 참조와 잘못된 색인을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2BlockQuery() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'layout(std140) uniform Paint {vec4 a;vec4 b;};void main(){color=a+b;}');"
                    + "var n=g.getUniformBlockIndex(p,'Paint'),ids=g.getUniformIndices(p,['a','b','absent']);"
                    + "function block(k){return g.getActiveUniformBlockParameter(p,n,k)}"
                    + "var r=[g.getProgramParameter(p,g.ACTIVE_UNIFORM_BLOCKS),g.getActiveUniformBlockName(p,n),block(g.UNIFORM_BLOCK_DATA_SIZE),"
                    + "block(g.UNIFORM_BLOCK_REFERENCED_BY_VERTEX_SHADER),block(g.UNIFORM_BLOCK_REFERENCED_BY_FRAGMENT_SHADER),"
                    + "block(g.UNIFORM_BLOCK_ACTIVE_UNIFORM_INDICES) instanceof Uint32Array,block(g.UNIFORM_BLOCK_ACTIVE_UNIFORMS),"
                    + "g.getActiveUniforms(p,ids.slice(0,2),g.UNIFORM_OFFSET).join('.'),ids[2],g.getUniformBlockIndex(p,'absent'),g.getError()];"
                    + "r.push(g.getActiveUniforms(p,[99],g.UNIFORM_TYPE)===null,g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("1,Paint,32,false,true,true,2,0.16,4294967295,4294967295,0,true,1281", result, "BlockQuery");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Links an explicitly qualified block with a matching default layout.
     * 명시한 배치와 기본 배치가 같은 블록을 링크한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Std140() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2.replace("in vec2 pos;", "in vec2 pos;layout(std140) uniform Tint {highp vec4 tone;};")
                            .replace("vec4(pos,0.,1.)", "vec4(pos,tone.x,1.)")
                    + "var p=program(g,'uniform Tint {highp vec4 tone;};void main(){color=tone;}');"
                    + "var i=g.getUniformBlockIndex(p,'Tint'),r=[g.getActiveUniformBlockParameter(p,i,g.UNIFORM_BLOCK_REFERENCED_BY_VERTEX_SHADER),"
                    + "g.getActiveUniformBlockParameter(p,i,g.UNIFORM_BLOCK_REFERENCED_BY_FRAGMENT_SHADER),g.getError()];"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,0", result, "Std140");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Builds a two-output vertex shader. / 두 값을 출력하는 정점 셰이더를 만든다. */
    private static final String CAPTURE = "function build(names,mode){var p=g.createProgram();function add(k,t){var s=g.createShader(k);"
            + "g.shaderSource(s,'#version 300 es\\n'+t);g.compileShader(s);if(!g.getShaderParameter(s,g.COMPILE_STATUS))"
            + "throw Error(g.getShaderInfoLog(s));g.attachShader(p,s)}"
            + "add(g.VERTEX_SHADER,'out vec2 pair;out float unit;void main(){float x=float(gl_VertexID);"
            + "pair=vec2(x,x+1.);unit=x+2.;gl_Position=vec4(0.,0.,0.,1.);gl_PointSize=1.;}');"
            + "add(g.FRAGMENT_SHADER,'precision highp float;out vec4 c;void main(){c=vec4(1.);}');"
            + "g.transformFeedbackVaryings(p,names,mode);g.linkProgram(p);return p}var r=[];";



    /** Checks indexed storage, updates and binding reset on relink.
     * 색인 저장소와 값 변경, 재링크 시 바인딩 초기화를 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2BlockDraw() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'layout(std140) uniform Paint {vec4 tone;};void main(){color=tone;}');var r=[],n=g.getUniformBlockIndex(p,'Paint');"
                    + "g.uniformBlockBinding(p,n,3);g.drawArrays(4,0,3);r.push(g.getError());var b=g.createBuffer(),t=g.UNIFORM_BUFFER;"
                    + "g.bindBufferBase(t,3,b);g.drawArrays(4,0,3);r.push(g.getError());g.bufferData(t,12,g.DYNAMIC_DRAW);"
                    + "g.drawArrays(4,0,3);r.push(g.getError());g.bufferData(t,new Float32Array([0,1,0,1]),g.DYNAMIC_DRAW);r.push(pixel());"
                    + "var a=g.getParameter(g.UNIFORM_BUFFER_OFFSET_ALIGNMENT);g.bufferData(t,a+16,g.DYNAMIC_DRAW);"
                    + "g.bindBufferRange(t,3,b,a,16);g.bufferSubData(t,a,new Float32Array([1,0,0,1]));r.push(pixel());"
                    + "g.bufferSubData(t,a,new Float32Array([0,0,1,1]));r.push(pixel(),g.getError());g.linkProgram(p);"
                    + "r.push(g.getActiveUniformBlockParameter(p,0,g.UNIFORM_BLOCK_BINDING));g.drawArrays(4,0,3);r.push(g.getError());"
                    + "g.bindBufferRange(t,0,b,a,16);r.push(pixel());g.deleteBuffer(b);g.drawArrays(4,0,3);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("1282,1282,1282,0.255.0.255,255.0.0.255,0.0.255.255,0,0,1282,0.0.255.255,1282", result, "BlockDraw");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks varying queries after relinking.
     * 재링크 후의 출력 변수 질의를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2FeedbackOutputs() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + CAPTURE
                    + "var p=build(['pair','unit'],g.SEPARATE_ATTRIBS),a=g.getTransformFeedbackVarying(p,0);"
                    + "r.push(g.getProgramParameter(p,g.LINK_STATUS),g.getProgramParameter(p,g.TRANSFORM_FEEDBACK_VARYINGS),"
                    + "g.getProgramParameter(p,g.TRANSFORM_FEEDBACK_BUFFER_MODE),a instanceof WebGLActiveInfo,a.name,a.type,a.size);"
                    + "r.push(g.getTransformFeedbackVarying(p,2)===null,g.getError());"
                    + "g.transformFeedbackVaryings(p,['unit'],g.INTERLEAVED_ATTRIBS);g.linkProgram(p);"
                    + "r.push(g.getProgramParameter(p,g.TRANSFORM_FEEDBACK_BUFFER_MODE),g.getTransformFeedbackVarying(p,0).name);"
                    + "g.transformFeedbackVaryings(p,['missing'],g.INTERLEAVED_ATTRIBS);g.linkProgram(p);"
                    + "r.push(g.getProgramParameter(p,g.LINK_STATUS),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,2,35981,true,pair,35664,1,true,1281,35980,unit,false,0", result, "FeedbackOutputs");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks paused object bindings, program locks and deletion.
     * 일시정지한 객체의 바인딩과 프로그램 변경 제한, 삭제를 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2FeedbackState() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + CAPTURE
                    + "var p=build(['unit'],g.SEPARATE_ATTRIBS),f=g.createTransformFeedback(),t=g.TRANSFORM_FEEDBACK,"
                    + "u=g.TRANSFORM_FEEDBACK_BUFFER,b=g.createBuffer();g.useProgram(p);r.push(f instanceof WebGLTransformFeedback,g.isTransformFeedback(f));"
                    + "g.bindTransformFeedback(t,f);g.bindBufferBase(u,0,b);g.bufferData(u,64,g.DYNAMIC_DRAW);g.beginTransformFeedback(0);"
                    + "r.push(g.isTransformFeedback(f),g.getParameter(g.TRANSFORM_FEEDBACK_ACTIVE),g.getError());"
                    + "g.useProgram(null);r.push(g.getError());g.deleteTransformFeedback(f);r.push(g.getError());"
                    + "g.pauseTransformFeedback();r.push(g.getParameter(g.TRANSFORM_FEEDBACK_PAUSED));g.bindTransformFeedback(t,null);"
                    + "r.push(g.getIndexedParameter(g.TRANSFORM_FEEDBACK_BUFFER_BINDING,0)===null,g.getError());"
                    + "g.bufferData(u,8,g.DYNAMIC_DRAW);r.push(g.getError());g.linkProgram(p);r.push(g.getError());"
                    + "g.bindTransformFeedback(t,f);g.resumeTransformFeedback();g.endTransformFeedback();g.bindTransformFeedback(t,null);"
                    + "g.deleteBuffer(b);g.bindTransformFeedback(t,f);r.push(g.getIndexedParameter(g.TRANSFORM_FEEDBACK_BUFFER_BINDING,0)===b);"
                    + "g.deleteTransformFeedback(f);r.push(g.isTransformFeedback(f),g.getParameter(g.TRANSFORM_FEEDBACK_BINDING)===null,g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,false,true,true,0,1282,1282,true,true,0,1282,1282,true,false,true,0", result, "FeedbackState");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks GPU capture after a pause with explicit offset and guard words.
     * 일시정지 후 GPU 출력과 구간 양 끝의 보호 값을 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2FeedbackDraw() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + CAPTURE
                    + "var p=build(['pair','unit'],g.INTERLEAVED_ATTRIBS),t=g.TRANSFORM_FEEDBACK_BUFFER,b=g.createBuffer();g.useProgram(p);"
                    + "g.bindBufferRange(t,0,b,4,36);g.bufferData(t,new Float32Array([7,0,0,0,0,0,0,0,0,0,9]),g.DYNAMIC_COPY);"
                    + "g.enable(g.RASTERIZER_DISCARD);g.beginTransformFeedback(0);g.drawArrays(0,1,1);g.pauseTransformFeedback();"
                    + "g.drawArrays(0,5,1);g.resumeTransformFeedback();g.drawArraysInstanced(0,2,1,2);r.push(g.getError());"
                    + "g.drawArrays(0,6,1);r.push(g.getError());g.endTransformFeedback();var v=new Float32Array(11);"
                    + "g.getBufferSubData(t,0,v);r.push(v.join('.'),g.getError());"
                    + "p=build(['pair','unit'],g.SEPARATE_ATTRIBS);g.useProgram(p);var d=g.createBuffer();g.bindBufferBase(t,1,d);"
                    + "g.bufferData(t,8,g.STREAM_READ);g.beginTransformFeedback(0);g.drawArrays(0,4,2);g.endTransformFeedback();"
                    + "v=new Float32Array(2);g.getBufferSubData(t,0,v);r.push(v.join('.'),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0,1282,7.1.2.3.2.3.4.2.3.4.9,0,6.7,0", result, "FeedbackDraw");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks separated vertex components across instances.
     * 여러 인스턴스의 분리된 정점 성분을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2FeedbackStride() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + CAPTURE
                    + "var p=build(['pair','unit'],g.SEPARATE_ATTRIBS),t=g.TRANSFORM_FEEDBACK_BUFFER,b=g.createBuffer(),d=g.createBuffer();g.useProgram(p);"
                    + "g.bindBufferBase(t,0,b);g.bufferData(t,32,g.DYNAMIC_COPY);g.bindBufferBase(t,1,d);g.bufferData(t,16,g.STREAM_READ);"
                    + "g.enable(g.RASTERIZER_DISCARD);g.beginTransformFeedback(0);g.drawArraysInstanced(0,2,2,2);g.endTransformFeedback();"
                    + "var v=new Float32Array(4);g.getBufferSubData(t,0,v);r.push(v.join('.'));g.bindBuffer(t,b);"
                    + "v=new Float32Array(8);g.getBufferSubData(t,0,v);r.push(v.join('.'),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("4.5.4.5,2.3.3.4.2.3.3.4,0", result, "FeedbackStride");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks consecutive vector outputs.
     * 연속된 벡터 출력을 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2FeedbackSingle() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + CAPTURE
                    + "var p=build(['pair'],g.SEPARATE_ATTRIBS),t=g.TRANSFORM_FEEDBACK_BUFFER,b=g.createBuffer();g.useProgram(p);"
                    + "g.bindBufferBase(t,0,b);g.bufferData(t,32,g.DYNAMIC_COPY);"
                    + "g.enable(g.RASTERIZER_DISCARD);g.beginTransformFeedback(0);g.drawArrays(0,2,4);g.endTransformFeedback();"
                    + "var v=new Float32Array(8);g.getBufferSubData(t,0,v);r.push(v.join('.'),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("2.3.3.4.4.5.5.6,0", result, "FeedbackSingle");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks line vector outputs.
     * 선 단위의 벡터 출력을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2FeedbackLines() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + CAPTURE
                    + "var p=build(['pair'],g.SEPARATE_ATTRIBS),t=g.TRANSFORM_FEEDBACK_BUFFER,b=g.createBuffer();g.useProgram(p);"
                    + "g.bindBufferBase(t,0,b);g.bufferData(t,32,g.DYNAMIC_COPY);"
                    + "g.enable(g.RASTERIZER_DISCARD);g.beginTransformFeedback(1);g.drawArrays(1,2,4);g.endTransformFeedback();"
                    + "var v=new Float32Array(8);g.getBufferSubData(t,0,v);r.push(v.join('.'),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("2.3.3.4.4.5.5.6,0", result, "FeedbackLines");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks visible odd point sets with bounded vertex slots.
     * 크기가 제한된 입력으로 홀수 개 점의 화면과 기록을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2FeedbackVisible() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'void main(){color=vec4(1.,0.,0.,1.);}'),t=g.TRANSFORM_FEEDBACK_BUFFER;"
                    + "var s=g.getAttachedShaders(p)[0];if(g.getShaderParameter(s,g.SHADER_TYPE)!=g.VERTEX_SHADER)s=g.getAttachedShaders(p)[1];"
                    + "g.shaderSource(s,'#version 300 es\\nlayout(location=0) in vec2 pos;out vec2 pair;void main(){pair=pos;"
                    + "gl_Position=vec4(0.,0.,0.,1.);gl_PointSize=4.;}');g.compileShader(s);g.transformFeedbackVaryings(p,['pair'],g.INTERLEAVED_ATTRIBS);"
                    + "g.linkProgram(p);g.useProgram(p);g.bindBufferBase(t,0,g.createBuffer());g.bufferData(t,24,g.STREAM_READ);"
                    + "g.beginTransformFeedback(0);g.drawArrays(0,0,3);g.endTransformFeedback();var v=new Float32Array(6);"
                    + "g.getBufferSubData(t,0,v);var c1=new Uint8Array(4);g.readPixels(60,40,1,1,g.RGBA,g.UNSIGNED_BYTE,c1);"
                    + "r.push(v.join('.'),c1.join('.'),g.isEnabled(g.RASTERIZER_DISCARD),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("-1.-1.1.-1.0.1,255.0.0.255,false,0", result, "FeedbackVisible");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks pack row pitch and destination byte guards.
     * 읽기 행 간격과 출력 구간 바깥의 보호 값을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Pack() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],t=g.PIXEL_PACK_BUFFER,b=g.createBuffer(),v=new Uint8Array(48);"
                    + "g.clearColor(1,0,0,1);g.clear(g.COLOR_BUFFER_BIT);g.pixelStorei(g.PACK_ALIGNMENT,8);g.pixelStorei(g.PACK_ROW_LENGTH,3);"
                    + "g.pixelStorei(g.PACK_SKIP_ROWS,1);g.pixelStorei(g.PACK_SKIP_PIXELS,1);g.readPixels(0,0,2,2,g.RGBA,g.UNSIGNED_BYTE,v,2);"
                    + "r.push(g.getError(),v[21],v[22],v[29],v[30],v[38],v[45],v[46]);g.bindBuffer(t,b);g.bufferData(t,45,g.STREAM_READ);"
                    + "g.readPixels(0,0,2,2,g.RGBA,g.UNSIGNED_BYTE,2);r.push(g.getError());g.bufferData(t,48,g.STREAM_READ);"
                    + "g.readPixels(0,0,2,2,g.RGBA,g.UNSIGNED_BYTE,1);g.getBufferSubData(t,0,v);r.push(g.getError(),v[20],v[21],v[28],v[29],v[37],v[44],v[45]);"
                    + "g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,v);r.push(g.getError());g.pixelStorei(g.PACK_SKIP_ROWS,-1);"
                    + "r.push(g.getError(),g.getParameter(g.PACK_SKIP_ROWS));g.pixelStorei(g.PACK_SKIP_ROWS,2147483647);"
                    + "g.readPixels(0,0,2,2,g.RGBA,g.UNSIGNED_BYTE,0);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0,0,255,255,0,255,255,0,1282,0,0,255,255,0,255,255,0,1282,1281,1,1282", result, "Pack");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks row selection in views, pixel buffers and DOM inputs.
     * 뷰·픽셀 버퍼·DOM 입력의 행 선택을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Unpack() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],t=g.TEXTURE_2D,p=g.PIXEL_UNPACK_BUFFER,b=g.createBuffer(),x=g.createTexture(),v=new Uint8Array(21);"
                    + "v.set([1,2,3,255],17);g.bindTexture(t,x);g.pixelStorei(g.UNPACK_ROW_LENGTH,3);g.pixelStorei(g.UNPACK_SKIP_ROWS,1);"
                    + "g.pixelStorei(g.UNPACK_SKIP_PIXELS,1);g.texImage2D(t,0,g.RGBA8,1,1,0,g.RGBA,g.UNSIGNED_BYTE,v,1);"
                    + "g.bindFramebuffer(g.FRAMEBUFFER,g.createFramebuffer());g.framebufferTexture2D(g.FRAMEBUFFER,g.COLOR_ATTACHMENT0,t,x,0);"
                    + "function read(){var q=new Uint8Array(4);g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,q);r.push(q.join('.'),g.getError())}read();"
                    + "g.bindBuffer(p,b);v[17]=5;g.bufferData(p,v,g.STATIC_DRAW);g.texSubImage2D(t,0,0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,1);read();"
                    + "g.texSubImage2D(t,0,0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,2);r.push(g.getError());g.pixelStorei(g.UNPACK_FLIP_Y_WEBGL,1);"
                    + "g.texImage2D(t,0,g.RGBA8,1,1,0,g.RGBA,g.UNSIGNED_BYTE,1);r.push(g.getError());g.bindBuffer(p,null);"
                    + "var q=document.createElement('canvas').getContext('2d').createImageData(2,2);q.data.set([7,3,2,255],4);"
                    + "g.texImage2D(t,0,g.RGBA8,1,1,0,g.RGBA,g.UNSIGNED_BYTE,q);read();"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("1.2.3.255,0,5.2.3.255,0,1282,1282,7.3.2.255,0", result, "Unpack");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks sRGB sampling and mipmaps on an odd-sized texture.
     * 홀수 크기 텍스처의 sRGB 표본과 밉맵을 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2SrgbNpot() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'uniform sampler2D tex;void main(){color=texture(tex,vec2(1.5));}');"
                    + "var r=[],t=g.TEXTURE_2D,b=g.createTexture(),v=new Uint8Array(60);for(var i=0;i<60;i+=4)v.set([128,0,255,255],i);"
                    + "g.bindTexture(t,b);g.texImage2D(t,0,g.SRGB8_ALPHA8,3,5,0,g.RGBA,g.UNSIGNED_BYTE,v);g.generateMipmap(t);"
                    + "var q=pixel().split('.');r.push(Math.abs(q[0]-55)<=1,q[1],q[2],q[3],g.getError());"
                    + "g.bindFramebuffer(g.FRAMEBUFFER,g.createFramebuffer());g.framebufferTexture2D(g.FRAMEBUFFER,g.COLOR_ATTACHMENT0,t,b,0);"
                    + "r.push(g.getFramebufferAttachmentParameter(g.FRAMEBUFFER,g.COLOR_ATTACHMENT0,g.FRAMEBUFFER_ATTACHMENT_COLOR_ENCODING)===g.SRGB);"
                    + "g.bindRenderbuffer(g.RENDERBUFFER,g.createRenderbuffer());g.renderbufferStorage(g.RENDERBUFFER,g.RGB8,3,5);"
                    + "r.push(g.getRenderbufferParameter(g.RENDERBUFFER,g.RENDERBUFFER_INTERNAL_FORMAT)===g.RGB8,g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,0,255,255,0,true,true,0", result, "SrgbNpot");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Samples normalized and floating point texture formats.
     * 정규화와 실수 저장 형식의 텍스처 표본을 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2FloatFormats() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'uniform highp sampler2D tex;void main(){color=texture(tex,vec2(.5));}'),t=g.TEXTURE_2D;"
                    + "g.bindTexture(t,g.createTexture());g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST);g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.NEAREST);"
                    + "function test(i,f,k,v){g.texImage2D(t,0,i,1,1,0,f,k,v);r.push(pixel(),g.getError())}"
                    + "r.push(g.getExtension('OES_texture_float')===null);test(g.R8,g.RED,g.UNSIGNED_BYTE,new Uint8Array([45]));"
                    + "test(g.RG8_SNORM,g.RG,g.BYTE,new Int8Array([-127,127]));test(g.RGBA16F,g.RGBA,g.HALF_FLOAT,new Uint16Array([15360,0,0,15360]));"
                    + "g.texSubImage2D(t,0,0,0,1,1,g.RGBA,g.FLOAT,new Float32Array([0,1,0,1]));r.push(pixel(),g.getError());"
                    + "test(g.RGB32F,g.RGB,g.FLOAT,new Float32Array([0,0,1]));var v=document.createElement('canvas').getContext('2d').createImageData(1,1);"
                    + "v.data.set([64,128,255,255]);test(g.RG16F,g.RG,g.HALF_FLOAT,v);"
                    + "g.texImage2D(t,0,g.RGBA32F,1,1,0,g.RGBA,g.UNSIGNED_BYTE,null);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,45.0.0.255,0,0.255.0.255,0,255.0.0.255,0,0.255.0.255,0,0.0.255.255,0,64.128.0.255,0,1282", result, "FloatFormats");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Samples packed normalized and float inputs.
     * 압축 정규화 및 실수 입력을 표본으로 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2PackedTexels() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'uniform highp sampler2D s;void main(){color=texture(s,vec2(.5));}'),r=[],t=g.TEXTURE_2D;"
                    + "g.bindTexture(t,g.createTexture());g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST);g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.NEAREST);"
                    + "function test(i,f,k,v){g.texImage2D(t,0,i,1,1,0,f,k,v);r.push(pixel(),g.getError())}"
                    + "test(g.RGB565,g.RGB,g.UNSIGNED_SHORT_5_6_5,new Uint16Array([63488]));"
                    + "test(g.RGBA4,g.RGBA,g.UNSIGNED_SHORT_4_4_4_4,new Uint16Array([3855]));"
                    + "test(g.RGB5_A1,g.RGBA,g.UNSIGNED_SHORT_5_5_5_1,new Uint16Array([63]));"
                    + "test(g.RGB10_A2,g.RGBA,g.UNSIGNED_INT_2_10_10_10_REV,new Uint32Array([0xc00003ff]));"
                    + "test(g.R11F_G11F_B10F,g.RGB,g.UNSIGNED_INT_10F_11F_11F_REV,new Uint32Array([960]));"
                    + "test(g.RGB9_E5,g.RGB,g.FLOAT,new Float32Array([0,1,0]));"
                    + "g.texImage2D(t,0,g.RGB9_E5,1,1,0,g.RGB,g.UNSIGNED_BYTE,null);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("255.0.0.255,0,0.255.0.255,0,0.0.255.255,0,255.0.0.255,0,255.0.0.255,0,0.255.0.255,0,1282", result, "PackedTexels");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks signed and unsigned attachments and readback offsets.
     * 부호별 색상 연결과 읽기 위치를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2IntegerRead() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],t=g.TEXTURE_2D,f=g.FRAMEBUFFER,v=new Int32Array(6),a=new Uint32Array(6);g.bindTexture(t,g.createTexture());"
                    + "g.bindFramebuffer(f,g.createFramebuffer());g.texImage2D(t,0,g.RGBA8I,1,1,0,g.RGBA_INTEGER,g.BYTE,null);"
                    + "g.framebufferTexture2D(f,g.COLOR_ATTACHMENT0,t,g.getParameter(g.TEXTURE_BINDING_2D),0);g.clearBufferiv(g.COLOR,0,[7,-127,1,2,3],1);"
                    + "g.readPixels(0,0,1,1,g.RGBA_INTEGER,g.INT,v,1);r.push(v.join('.'),g.getError());"
                    + "g.readPixels(0,0,1,1,g.RGBA_INTEGER,g.INT,a);r.push(g.getError());"
                    + "g.texImage2D(t,0,g.RG32UI,1,1,0,g.RG_INTEGER,g.UNSIGNED_INT,null);g.clearBufferuiv(g.COLOR,0,[4294967295,99,0,0]);"
                    + "var b=g.PIXEL_PACK_BUFFER;g.bindBuffer(b,g.createBuffer());g.bufferData(b,24,g.STATIC_READ);"
                    + "g.readPixels(0,0,1,1,g.RGBA_INTEGER,g.UNSIGNED_INT,4);g.getBufferSubData(b,0,a);r.push(a.join('.'),g.getError());"
                    + "g.clearBufferfv(g.COLOR,0,[0,0,0,1]);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0.-127.1.2.3.0,0,1282,0.4294967295.99.0.1.0,0,1282", result, "IntegerRead");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks signed sampling, unit aliasing and filter restrictions.
     * 부호 있는 표본과 단위 충돌, 필터 제한을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2IntegerSampler() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'uniform highp isampler2D s;void main(){color=vec4(-float(texture(s,vec2(.5)).r)/64.,0.,0.,1.);}');"
                    + "var r=[],t=g.TEXTURE_2D;g.bindTexture(t,g.createTexture());g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST);"
                    + "g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.NEAREST);g.texParameteri(t,g.TEXTURE_BASE_LEVEL,1);"
                    + "g.texImage2D(t,1,g.R8I,1,1,0,g.RED_INTEGER,g.BYTE,new Int8Array([-64]));r.push(pixel(),g.getError());"
                    + "g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.LINEAR);r.push(pixel(),g.getError());g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.NEAREST);"
                    + "g.texImage2D(t,1,g.R8UI,1,1,0,g.RED_INTEGER,g.UNSIGNED_BYTE,null);g.drawArrays(4,0,3);r.push(g.getError());"
                    + "p=program(g,'uniform highp usampler2D u;uniform highp sampler2D v;void main(){color=texture(v,vec2(.5))+vec4(texture(u,vec2(.5)));}');"
                    + "g.drawArrays(4,0,3);r.push(g.getError());g.uniform1i(g.getUniformLocation(p,'v'),1);g.drawArrays(4,0,3);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("255.0.0.255,0,0.0.0.255,0,1282,1282,0", result, "IntegerSampler");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks floating depth uploads and subimages without altering caller memory.
     * 호출자 메모리를 보존하며 실수 깊이의 전체와 부분 전송을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2DepthClamp() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'uniform highp sampler2D s;void main(){"
                    + "float a=texelFetch(s,ivec2(0,0),0).r,b=texelFetch(s,ivec2(1,0),0).r;"
                    + "color=vec4(a==0.?1.:0.,b==1.?1.:0.,b==.5?1.:0.,1.);}');"
                    + "var t=g.TEXTURE_2D,d=g.DEPTH_COMPONENT,v=new Float32Array([-2,3,.5]);"
                    + "g.bindTexture(t,g.createTexture());g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST);"
                    + "g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.NEAREST);"
                    + "g.texImage2D(t,0,g.DEPTH_COMPONENT32F,2,1,0,d,g.FLOAT,v);r.push(pixel(),g.getError());"
                    + "g.texSubImage2D(t,0,1,0,1,1,d,g.FLOAT,v,2);r.push(pixel(),g.getError());"
                    + "g.bindBuffer(g.PIXEL_UNPACK_BUFFER,g.createBuffer());g.bufferData(g.PIXEL_UNPACK_BUFFER,v,g.STATIC_DRAW);"
                    + "g.texSubImage2D(t,0,1,0,1,1,d,g.FLOAT,4);r.push(pixel(),g.getError());"
                    + "var a=new Float32Array(3);g.getBufferSubData(g.PIXEL_UNPACK_BUFFER,0,a);"
                    + "r.push(a.join('/'),v.join('/'),g.getError());document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("255.255.0.255,0,255.0.255.255,0,255.255.0.255,0,-2/3/0.5,-2/3/0.5,0", result, "DepthClamp");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks packed depth, stencil and shadow reference limits.
     * 깊이와 스텐실 비트 배치 및 그림자 기준값의 범위를 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2DepthPacked() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'uniform highp sampler2DShadow s;void main(){color=vec4("
                    + "texture(s,vec3(.5,.5,1.1)),texture(s,vec3(.5,.5,-.1)),texture(s,vec3(.5)),1.);}');"
                    + "var t=g.TEXTURE_2D;g.bindTexture(t,g.createTexture());"
                    + "g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST_MIPMAP_NEAREST);g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.NEAREST);"
                    + "g.texParameteri(t,g.TEXTURE_COMPARE_MODE,g.COMPARE_REF_TO_TEXTURE);"
                    + "function check(d){g.texParameteri(t,g.TEXTURE_COMPARE_FUNC,d?g.LEQUAL:g.LESS);"
                    + "g.texImage2D(t,0,g.DEPTH_COMPONENT16,1,1,0,g.DEPTH_COMPONENT,g.UNSIGNED_SHORT,new Uint16Array([65535*d]));r.push(pixel(),g.getError());"
                    + "g.texImage2D(t,0,g.DEPTH_COMPONENT24,1,1,0,g.DEPTH_COMPONENT,g.UNSIGNED_INT,new Uint32Array([4294967295*d]));r.push(pixel(),g.getError());"
                    + "g.texImage2D(t,0,g.DEPTH24_STENCIL8,1,1,0,g.DEPTH_STENCIL,g.UNSIGNED_INT_24_8,new Uint32Array([d?0xffffff00:255]));r.push(pixel(),g.getError());"
                    + "g.texImage2D(t,0,g.DEPTH_COMPONENT32F,1,1,0,g.DEPTH_COMPONENT,g.FLOAT,new Float32Array([d]));r.push(pixel(),g.getError());}"
                    + "check(1);check(0);document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("255.255.255.255,0,255.255.255.255,0,255.255.255.255,0,0.255.255.255,0,"
                    + "0.0.0.255,0,0.0.0.255,0,0.0.0.255,0,0.255.0.255,0", result, "DepthPacked");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks stencil preservation and depth updates with scissor enabled.
     * 가위 검사 상태에서 부분 갱신한 깊이와 스텐실 보존을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2DepthStencilUpdate() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],t=g.TEXTURE_2D,d=g.createTexture(),f=g.FRAMEBUFFER,h=g.createFramebuffer();"
                    + "program(g,'void main(){color=vec4(0.,1.,0.,1.);}');g.bindTexture(t,d);"
                    + "g.texImage2D(t,0,g.DEPTH24_STENCIL8,120,80,0,g.DEPTH_STENCIL,g.UNSIGNED_INT_24_8,null);"
                    + "g.bindFramebuffer(f,h);g.framebufferTexture2D(f,g.DEPTH_STENCIL_ATTACHMENT,t,d,0);"
                    + "g.bindRenderbuffer(g.RENDERBUFFER,g.createRenderbuffer());g.renderbufferStorage(g.RENDERBUFFER,g.RGBA8,120,80);"
                    + "g.framebufferRenderbuffer(f,g.COLOR_ATTACHMENT0,g.RENDERBUFFER,g.getParameter(g.RENDERBUFFER_BINDING));"
                    + "g.enable(g.SCISSOR_TEST);g.scissor(0,0,1,1);var a=new Uint32Array([0x4000006d]);"
                    + "g.texSubImage2D(t,0,60,40,1,1,g.DEPTH_STENCIL,g.UNSIGNED_INT_24_8,a);"
                    + "r.push(g.getError(),g.isEnabled(g.SCISSOR_TEST),g.getParameter(g.TEXTURE_BINDING_2D)===d,"
                    + "g.getParameter(g.READ_FRAMEBUFFER_BINDING)===h,g.getParameter(g.DRAW_FRAMEBUFFER_BINDING)===h,a[0]===0x4000006d);"
                    + "g.disable(g.SCISSOR_TEST);g.enable(g.DEPTH_TEST);g.depthFunc(g.GREATER);g.depthMask(false);"
                    + "g.enable(g.STENCIL_TEST);g.stencilFunc(g.EQUAL,109,255);r.push(pixel(),g.getError());"
                    + "g.clearColor(0,0,0,1);g.clear(g.COLOR_BUFFER_BIT);g.stencilFunc(g.EQUAL,108,255);r.push(pixel(),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0,true,true,true,true,true,0.255.0.255,0,0.0.0.255,0", result, "DepthStencilUpdate");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks linear depth comparisons without the floating color extension.
     * 실수 색상 확장 없이 깊이 비교의 선형 필터를 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2DepthLinear() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'uniform highp sampler2DShadow s;void main(){color=vec4(0.,texture(s,vec3(.5)),0.,1.);}');"
                    + "var t=g.TEXTURE_2D;g.bindTexture(t,g.createTexture());"
                    + "g.texImage2D(t,0,g.DEPTH_COMPONENT32F,1,1,0,g.DEPTH_COMPONENT,g.FLOAT,new Float32Array([.5]));"
                    + "g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST_MIPMAP_NEAREST);g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.LINEAR);"
                    + "g.texParameteri(t,g.TEXTURE_COMPARE_MODE,g.COMPARE_REF_TO_TEXTURE);r.push(pixel(),g.getError());"
                    + "g.texParameteri(t,g.TEXTURE_COMPARE_FUNC,g.LESS);r.push(pixel(),g.getError());"
                    + "var sampler=g.createSampler();g.samplerParameteri(sampler,g.TEXTURE_COMPARE_MODE,g.COMPARE_REF_TO_TEXTURE);"
                    + "g.samplerParameteri(sampler,g.TEXTURE_MIN_FILTER,g.LINEAR);g.bindSampler(0,sampler);r.push(pixel(),g.getError());"
                    + "g.bindSampler(0,null);g.texParameteri(t,g.TEXTURE_COMPARE_MODE,g.NONE);"
                    + "program(g,'uniform highp sampler2D s;void main(){color=vec4(texture(s,vec2(.5)).r,0.,0.,1.);}');"
                    + "r.push(pixel(),g.getError());document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0.255.0.255,0,0.0.0.255,0,0.255.0.255,0,0.0.0.255,0", result, "DepthLinear");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks depth samples and shadow comparisons.
     * 깊이 표본과 그림자 비교를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2DepthSample() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'uniform highp sampler2D s;void main(){color=vec4(texture(s,vec2(.5)).r,0.,0.,1.);}');"
                    + "var t=g.TEXTURE_2D;g.bindTexture(t,g.createTexture());g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST);"
                    + "g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.NEAREST);g.texImage2D(t,0,g.DEPTH_COMPONENT16,1,1,0,g.DEPTH_COMPONENT,g.UNSIGNED_SHORT,new Uint16Array([65535]));"
                    + "r.push(pixel(),g.getError());g.texParameteri(t,g.TEXTURE_COMPARE_MODE,g.COMPARE_REF_TO_TEXTURE);g.drawArrays(4,0,3);r.push(g.getError());"
                    + "p=program(g,'uniform highp sampler2DShadow s;void main(){color=vec4(0.,texture(s,vec3(.5)),0.,1.);}');"
                    + "r.push(pixel(),g.getError());g.texParameteri(t,g.TEXTURE_COMPARE_FUNC,g.GREATER);r.push(pixel(),g.getError());"
                    + "g.texImage2D(t,0,g.DEPTH32F_STENCIL8,1,1,0,g.DEPTH_STENCIL,g.FLOAT_32_UNSIGNED_INT_24_8_REV,null);r.push(g.getError());"
                    + "g.texImage2D(t,0,g.DEPTH32F_STENCIL8,1,1,0,g.DEPTH_STENCIL,g.FLOAT_32_UNSIGNED_INT_24_8_REV,new Uint32Array(2));r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("255.0.0.255,0,1282,0.255.0.255,0,0.0.0.255,0,0,1282", result, "DepthSample");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks combined texture lifetime, depth writes and feedback.
     * 결합 텍스처의 수명과 깊이 쓰기, 피드백을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2DepthAttach() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'uniform highp sampler2D s;void main(){color=vec4(texture(s,vec2(.5)).r,0.,0.,1.);}'),r=[],"
                    + "t=g.TEXTURE_2D,f=g.FRAMEBUFFER,d=g.createTexture(),q=g.DEPTH_STENCIL_ATTACHMENT;g.bindTexture(t,d);"
                    + "g.texImage2D(t,0,g.DEPTH24_STENCIL8,8,8,0,g.DEPTH_STENCIL,g.UNSIGNED_INT_24_8,null);"
                    + "g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST);g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.NEAREST);"
                    + "var h=g.createFramebuffer();g.bindFramebuffer(f,h);g.framebufferTexture2D(f,q,t,d,0);"
                    + "r.push(g.checkFramebufferStatus(f)===g.FRAMEBUFFER_COMPLETE,g.getFramebufferAttachmentParameter(f,g.STENCIL_ATTACHMENT,g.FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)===d,g.getError());"
                    + "g.clearBufferfi(g.DEPTH_STENCIL,0,1,0);g.drawArrays(4,0,3);r.push(g.getError());g.bindFramebuffer(f,null);r.push(pixel(),g.getError());"
                    + "g.bindFramebuffer(f,h);g.deleteTexture(d);r.push(g.checkFramebufferStatus(f)===g.FRAMEBUFFER_INCOMPLETE_MISSING_ATTACHMENT);"
                    + "g.bindRenderbuffer(g.RENDERBUFFER,g.createRenderbuffer());g.renderbufferStorage(g.RENDERBUFFER,g.DEPTH_COMPONENT24,8,8);"
                    + "g.framebufferRenderbuffer(f,g.DEPTH_ATTACHMENT,g.RENDERBUFFER,g.getParameter(g.RENDERBUFFER_BINDING));"
                    + "r.push(g.checkFramebufferStatus(f)===g.FRAMEBUFFER_COMPLETE,g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,0,1282,255.0.0.255,0,true,true,0", result, "DepthAttach");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks slice strides, subimage bounds, mip levels and buffer offsets.
     * 층 간격과 부분 영역, 밉 단계와 버퍼 위치를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Volume() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],u=g.UNSIGNED_BYTE,f=g.RGBA,b=g.PIXEL_UNPACK_BUFFER;"
                    + "function check(t,s,z,k){var a=g.createTexture(),v=new Uint8Array(49);g.bindTexture(t,a);"
                    + "program(g,'uniform highp '+s+' tex;void main(){color=texture(tex,vec3(.5,.5,'+z+'));}');"
                    + "g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.NEAREST);g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST);"
                    + "v.set([255,0,0,255],29);v.set([0,255,0,255],45);r.push(g.getParameter(k)===a);"
                    + "function skip(n){g.pixelStorei(g.UNPACK_ROW_LENGTH,n*2);g.pixelStorei(g.UNPACK_IMAGE_HEIGHT,n*2);"
                    + "g.pixelStorei(g.UNPACK_SKIP_ROWS,n);g.pixelStorei(g.UNPACK_SKIP_IMAGES,n);g.pixelStorei(g.UNPACK_SKIP_PIXELS,n)}"
                    + "skip(1);g.texImage3D(t,0,g.RGBA8,1,1,2,0,f,u,v,1);r.push(g.getError(),pixel());"
                    + "g.texImage3D(t,0,g.RGBA8,1,1,2,0,f,u,v,2);r.push(g.getError());"
                    + "g.pixelStorei(g.UNPACK_IMAGE_HEIGHT,2147483647);g.pixelStorei(g.UNPACK_SKIP_IMAGES,2147483647);"
                    + "g.texImage3D(t,0,g.RGBA8,1,1,2,0,f,u,v);r.push(g.getError());skip(0);"
                    + "g.bindBuffer(b,g.createBuffer());g.bufferData(b,v,g.STATIC_DRAW);g.texSubImage3D(t,0,0,0,1,1,1,1,f,u,29);"
                    + "g.bindBuffer(b,null);g.generateMipmap(t);g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST_MIPMAP_NEAREST);"
                    + "r.push(pixel(),g.getError());g.texSubImage3D(t,0,0,0,2,1,1,1,f,u,v);r.push(g.getError());"
                    + "g.deleteTexture(a);r.push(g.getParameter(k)===null)}check(g.TEXTURE_3D,'sampler3D','.75',g.TEXTURE_BINDING_3D);"
                    + "check(g.TEXTURE_2D_ARRAY,'sampler2DArray','1.',g.TEXTURE_BINDING_2D_ARRAY);"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,0,0.255.0.255,1282,1282,255.0.0.255,0,1281,true,true,0,0.255.0.255,1282,1282,255.0.0.255,0,1281,true", result, "Volume");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Reads individual array layers from a flipped or unflipped canvas.
     * 원본과 상하 반전 캔버스의 배열 층을 개별로 읽는다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2VolumeLayers() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],t=g.TEXTURE_2D_ARRAY,f=g.FRAMEBUFFER,k=g.COLOR_ATTACHMENT0,v=new Uint8Array(4);"
                    + "var a=document.createElement('canvas');a.width=2;a.height=6;var q=a.getContext('2d');"
                    + "q.fillStyle='#ff0000';q.fillRect(1,2,1,1);q.fillStyle='#00ff00';q.fillRect(1,4,1,1);"
                    + "var b=g.createTexture();g.bindTexture(t,b);g.bindFramebuffer(f,g.createFramebuffer());"
                    + "g.pixelStorei(g.UNPACK_SKIP_PIXELS,1);g.pixelStorei(g.UNPACK_SKIP_IMAGES,1);g.pixelStorei(g.UNPACK_IMAGE_HEIGHT,2);"
                    + "function read(i){g.framebufferTextureLayer(f,k,b,0,i);g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,v);"
                    + "r.push(g.getFramebufferAttachmentParameter(f,k,g.FRAMEBUFFER_ATTACHMENT_TEXTURE_LAYER),v.join('.'),g.getError())}"
                    + "g.texImage3D(t,0,g.RGBA8,1,1,2,0,g.RGBA,g.UNSIGNED_BYTE,a);read(0);read(1);"
                    + "g.pixelStorei(g.UNPACK_FLIP_Y_WEBGL,true);g.pixelStorei(g.UNPACK_SKIP_ROWS,1);g.pixelStorei(g.UNPACK_SKIP_IMAGES,0);"
                    + "g.texSubImage3D(t,0,0,0,0,1,1,2,g.RGBA,g.UNSIGNED_BYTE,a);read(0);read(1);"
                    + "g.framebufferTextureLayer(f,k,b,0,2);r.push(g.checkFramebufferStatus(f)===g.FRAMEBUFFER_INCOMPLETE_ATTACHMENT);"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0,255.0.0.255,0,1,0.255.0.255,0,0,0.255.0.255,0,1,255.0.0.255,0,true", result, "VolumeLayers");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks immutable mip allocation and protected redefinition.
     * 불변 단계의 초기값과 재정의 금지 및 부분 갱신을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Storage() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],a=g.TEXTURE_2D_ARRAY,t=g.TEXTURE_2D,k=g.COLOR_ATTACHMENT0,f=g.FRAMEBUFFER,v=new Uint8Array(4);"
                    + "var b=g.createTexture();g.bindTexture(a,b);g.texStorage3D(a,2,g.RGBA8,2,2,4);"
                    + "r.push(g.getTexParameter(a,g.TEXTURE_IMMUTABLE_FORMAT),g.getTexParameter(a,g.TEXTURE_IMMUTABLE_LEVELS),g.getError());"
                    + "g.texStorage3D(a,1,g.R8,1,1,1);r.push(g.getError());g.texImage3D(a,0,g.RGBA8,1,1,1,0,g.RGBA,g.UNSIGNED_BYTE,null);r.push(g.getError());"
                    + "g.bindFramebuffer(f,g.createFramebuffer());function read(){g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,v);r.push(v.join('.'),g.getError())}"
                    + "g.framebufferTextureLayer(f,k,b,1,3);read();g.texSubImage3D(a,1,0,0,3,1,1,1,g.RGBA,g.UNSIGNED_BYTE,new Uint8Array([9,8,7,6]));read();"
                    + "g.framebufferTextureLayer(f,k,b,1,2);read();b=g.createTexture();g.bindTexture(t,b);g.texStorage2D(t,1,g.RGBA8,4,4);"
                    + "g.framebufferTexture2D(f,k,t,b,0);read();g.copyTexImage2D(t,0,g.RGBA,0,0,1,1,0);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,2,0,1282,1282,0.0.0.0,0,9.8.7.6,0,0.0.0.0,0,0.0.0.0,0,1282", result, "Storage");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Copies one array layer to another and checks feedback errors.
     * 다른 배열 층으로 복사하고 같은 층으로의 피드백 오류를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2CopyLayer() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],a=g.TEXTURE_2D_ARRAY,t=g.TEXTURE_2D,k=g.COLOR_ATTACHMENT0,f=g.FRAMEBUFFER,v=new Uint8Array(4);"
                    + "var b=g.createTexture();g.bindTexture(a,b);g.texStorage3D(a,2,g.RGBA8,2,2,2);"
                    + "g.bindFramebuffer(f,g.createFramebuffer());g.framebufferTextureLayer(f,k,b,0,0);"
                    + "g.clearColor(1,0,1,1);g.clear(g.COLOR_BUFFER_BIT);g.copyTexSubImage3D(a,0,0,0,0,0,0,2,2);r.push(g.getError());"
                    + "g.copyTexSubImage3D(a,0,0,0,1,0,0,2,2);g.framebufferTextureLayer(f,k,b,0,1);"
                    + "function read(){g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,v);r.push(v.join('.'),g.getError())}read();"
                    + "b=g.createTexture();g.bindTexture(t,b);g.copyTexImage2D(t,0,g.RGBA8,0,0,2,2,0);g.framebufferTexture2D(f,k,t,b,0);read();"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("1282,255.0.255.255,0,255.0.255.255,0", result, "CopyLayer");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks sampler overrides on mip-incomplete textures.
     * 밉 단계가 부족한 텍스처에서 샘플러 설정의 우선순위를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Sampler() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var s=g.createSampler(),t=g.TEXTURE_2D,r=[s instanceof WebGLSampler,g.isSampler(s)];"
                    + "program(g,'uniform highp sampler2D tex;void main(){color=texture(tex,vec2(.25));}');"
                    + "var v=new Uint8Array(16);v.set([0,255,0,255]);g.bindTexture(t,g.createTexture());"
                    + "g.texImage2D(t,0,g.RGBA8,2,2,0,g.RGBA,g.UNSIGNED_BYTE,v);r.push(pixel());"
                    + "g.texParameterf(t,g.TEXTURE_MIN_LOD,-3.5);g.samplerParameterf(s,g.TEXTURE_MIN_LOD,-4.5);"
                    + "g.samplerParameteri(s,g.TEXTURE_MIN_FILTER,g.NEAREST);g.bindSampler(0,s);"
                    + "r.push(pixel(),g.getTexParameter(t,g.TEXTURE_MIN_LOD),g.getSamplerParameter(s,g.TEXTURE_MIN_LOD));"
                    + "g.deleteSampler(s);r.push(pixel(),g.getParameter(g.SAMPLER_BINDING)===null,g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,0.0.0.255,0.255.0.255,-3.5,-4.5,0.0.0.255,true,0", result, "Sampler");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks independent read and draw targets during compositing, resize and deletion.
     * 합성·크기 변경·삭제 시 읽기와 그리기 대상의 독립성을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2SplitFrames() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],t=g.TEXTURE_2D,k=g.COLOR_ATTACHMENT0,d=g.DRAW_FRAMEBUFFER,f=g.READ_FRAMEBUFFER,v=new Uint8Array(4);"
                    + "function make(p){var a=g.createFramebuffer();g.bindFramebuffer(p,a);var b=g.createTexture();g.bindTexture(t,b);"
                    + "g.texStorage2D(t,1,g.RGBA8,2,2);g.framebufferTexture2D(p,k,t,b,0);"
                    + "r.push(g.getFramebufferAttachmentParameter(p,k,g.FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)===b);return a}"
                    + "function read(){g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,v);r.push(v.join('.'),g.getError())}"
                    + "var a=make(f),b=make(d);g.clearColor(1,0,0,1);g.clear(g.COLOR_BUFFER_BIT);read();"
                    + "g.bindFramebuffer(f,b);g.bindFramebuffer(d,a);g.clearColor(0,1,0,1);g.clear(g.COLOR_BUFFER_BIT);read();"
                    + "c.width=124;read();g.bindFramebuffer(f,a);read();g.bindFramebuffer(d,null);"
                    + "g.clearColor(0,0,1,1);g.clear(g.COLOR_BUFFER_BIT);var q=document.createElement('canvas').getContext('2d');"
                    + "q.drawImage(c,0,0);r.push(q.getImageData(0,0,1,1).data.join('.'));read();g.bindFramebuffer(d,b);g.deleteFramebuffer(a);"
                    + "r.push(g.getParameter(g.READ_FRAMEBUFFER_BINDING)===null,g.getParameter(g.DRAW_FRAMEBUFFER_BINDING)===b,g.getError());"
                    + "g.bindFramebuffer(f,b);read();g.deleteFramebuffer(b);r.push(g.getParameter(g.FRAMEBUFFER_BINDING)===null,g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,0.0.0.0,0,255.0.0.255,0,255.0.0.255,0,0.255.0.255,0,0.0.255.255,0.255.0.255,0,true,true,0,255.0.0.255,0,true,0", result, "SplitFrames");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Reads two fragment results and keeps selections local to each framebuffer.
     * 두 조각 출력과 프레임버퍼별 읽기·쓰기 선택을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2MultiOutput() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],t=g.TEXTURE_2D,f=g.FRAMEBUFFER,k=g.COLOR_ATTACHMENT0,v=new Uint8Array(4);"
                    + "program(g,'layout(location=1) out vec4 other;void main(){color=vec4(1,0,0,1);other=vec4(0,1,0,1);}');"
                    + "var b=g.createFramebuffer();g.bindFramebuffer(f,b);for(var i=0;i<2;i++){var a=g.createTexture();g.bindTexture(t,a);"
                    + "g.texStorage2D(t,1,g.RGBA8,120,80);g.framebufferTexture2D(f,k+i,t,a,0)}g.drawBuffers([k,k+1]);"
                    + "r.push(g.getParameter(g.DRAW_BUFFER1)===k+1,pixel());g.readBuffer(k+1);r.push(pixel(),g.getError());"
                    + "g.drawBuffers([0,k+1]);g.clearColor(0,0,1,1);g.clear(g.COLOR_BUFFER_BIT);"
                    + "function read(){g.readPixels(60,40,1,1,g.RGBA,g.UNSIGNED_BYTE,v);r.push(v.join('.'),g.getError())}read();"
                    + "g.bindFramebuffer(f,null);r.push(g.getParameter(g.DRAW_BUFFER0)===g.BACK,g.getParameter(g.READ_BUFFER)===g.BACK);"
                    + "g.drawBuffers([0]);g.readBuffer(0);g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,v);r.push(g.getError());"
                    + "g.bindFramebuffer(f,b);r.push(g.getParameter(g.DRAW_BUFFER0),g.getParameter(g.READ_BUFFER)===k+1);g.readBuffer(k);read();"
                    + "g.deleteFramebuffer(b);r.push(g.getParameter(g.DRAW_BUFFER0),g.getParameter(g.READ_BUFFER));"
                    + "g.drawBuffers([g.BACK]);g.readBuffer(g.BACK);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,255.0.0.255,0.255.0.255,0,0.0.255.255,0,true,true,1282,0,true,255.0.0.255,0,0,0,0", result, "MultiOutput");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks default and user framebuffer attachment parameters.
     * 기본·사용자 프레임버퍼의 연결 매개변수를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Attachment() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],f=g.FRAMEBUFFER,k=g.COLOR_ATTACHMENT0,b=g.BACK;"
                    + "function get(p,x){return g.getFramebufferAttachmentParameter(f,p,g['FRAMEBUFFER_ATTACHMENT_'+x])}"
                    + "r.push(get(b,'OBJECT_TYPE')===g.FRAMEBUFFER_DEFAULT,get(b,'RED_SIZE'),get(b,'COMPONENT_TYPE')===g.UNSIGNED_NORMALIZED,g.getError());"
                    + "g.bindFramebuffer(f,g.createFramebuffer());r.push(get(k,'OBJECT_NAME')===null,g.getError(),get(k,'RED_SIZE')===null,g.getError());"
                    + "var t=g.createTexture();g.bindTexture(g.TEXTURE_2D,t);g.texStorage2D(g.TEXTURE_2D,1,g.SRGB8_ALPHA8,2,2);"
                    + "g.framebufferTexture2D(f,k,g.TEXTURE_2D,t,0);r.push(get(k,'OBJECT_NAME')===t,get(k,'COLOR_ENCODING')===g.SRGB,get(k,'ALPHA_SIZE'),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,8,true,0,true,0,true,1282,true,true,8,0", result, "Attachment");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks sample allocation, mismatches and direct read rejection.
     * 표본 할당과 불일치 및 직접 읽기 거부를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Samples() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],f=g.FRAMEBUFFER,k=g.COLOR_ATTACHMENT0,t=g.RENDERBUFFER,b=g.createRenderbuffer(),a=g.RGBA8;"
                    + "var v=g.getInternalformatParameter(t,a,g.SAMPLES);r.push(v instanceof Int32Array,v[0]>=4,g.getInternalformatParameter(t,g.RGBA8UI,g.SAMPLES).length);"
                    + "g.bindFramebuffer(f,g.createFramebuffer());g.bindRenderbuffer(t,b);g.renderbufferStorageMultisample(t,1,a,4,4);"
                    + "var n=g.getRenderbufferParameter(t,g.RENDERBUFFER_SAMPLES);g.framebufferRenderbuffer(f,k,t,b);"
                    + "r.push(n>0,g.getParameter(g.SAMPLES)===n,g.getParameter(g.SAMPLE_BUFFERS),g.checkFramebufferStatus(f)===g.FRAMEBUFFER_COMPLETE,g.getError());"
                    + "g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,new Uint8Array(4));r.push(g.getError());"
                    + "g.renderbufferStorageMultisample(t,4,a,4096,4096);r.push(g.getError(),g.getRenderbufferParameter(t,g.RENDERBUFFER_WIDTH));"
                    + "g.renderbufferStorageMultisample(t,1,g.RGBA8UI,4,4);r.push(g.getError());"
                    + "b=g.createRenderbuffer();g.bindRenderbuffer(t,b);g.renderbufferStorage(t,g.DEPTH_COMPONENT16,4,4);"
                    + "g.framebufferRenderbuffer(f,g.DEPTH_ATTACHMENT,t,b);r.push(g.checkFramebufferStatus(f)===g.FRAMEBUFFER_INCOMPLETE_MULTISAMPLE,g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,0,true,true,1,true,0,1282,1285,4,1282,true,0", result, "Samples");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks color resolve with ignored write masks and prohibited copies.
     * 쓰기 마스크를 무시하는 색상 합성과 금지되는 복사를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Blit() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2',{antialias:false});if(!g)document.title='absent';else{"
                    + "var r=[],a=g.READ_FRAMEBUFFER,d=g.DRAW_FRAMEBUFFER,t=g.RENDERBUFFER,k=g.COLOR_ATTACHMENT0,v=new Uint8Array(4);"
                    + "function make(n){var b=g.createFramebuffer();g.bindFramebuffer(d,b);g.bindRenderbuffer(t,g.createRenderbuffer());"
                    + "g.renderbufferStorageMultisample(t,n,g.RGBA8,4,4);g.framebufferRenderbuffer(d,k,t,g.getParameter(g.RENDERBUFFER_BINDING));return b}"
                    + "var src=make(4);g.clearColor(0,1,1,1);g.clear(g.COLOR_BUFFER_BIT);g.bindFramebuffer(a,src);var dst=make(0);"
                    + "function blit(x){g.blitFramebuffer(0,0,4,4,0,0,x,4,g.COLOR_BUFFER_BIT,g.NEAREST);r.push(g.getError())}"
                    + "g.colorMask(false,false,false,false);blit(3);blit(4);g.bindFramebuffer(a,dst);blit(4);"
                    + "g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,v);r.push(v.join('.'),g.getError());"
                    + "g.bindFramebuffer(d,null);blit(4);g.bindFramebuffer(a,null);g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,v);r.push(v.join('.'),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("1282,0,1282,0.255.255.255,0,0,0.255.255.255,0", result, "Blit");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks discard hint validation and retained initialized color.
     * 버리기 힌트 검증과 초기화된 색상 유지를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Invalidate() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],f=g.FRAMEBUFFER,t=g.TEXTURE_2D,k=g.COLOR_ATTACHMENT0;"
                    + "g.invalidateFramebuffer(f,[g.COLOR,g.DEPTH]);r.push(g.getError());g.invalidateFramebuffer(f,[k]);r.push(g.getError());"
                    + "g.bindFramebuffer(f,g.createFramebuffer());g.bindTexture(t,g.createTexture());g.texStorage2D(t,1,g.RGBA8,2,2);"
                    + "g.framebufferTexture2D(f,k,t,g.getParameter(g.TEXTURE_BINDING_2D),0);g.clearColor(1,1,0,1);g.clear(g.COLOR_BUFFER_BIT);"
                    + "g.invalidateSubFramebuffer(f,[k],0,0,1,-1);r.push(g.getError());g.invalidateSubFramebuffer(f,[k],-1,-1,2,2);"
                    + "var v=new Uint8Array(4);g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,v);r.push(v.join('.'),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0,1280,1281,255.255.0.255,0", result, "Invalidate");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks hardware coverage and resolved reads after resizing.
     * 하드웨어 가장자리 표본과 크기 변경 후 합성한 화소를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Antialias() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[g.getContextAttributes().antialias,g.getParameter(g.SAMPLES)>=4,g.getParameter(g.SAMPLE_BUFFERS)];"
                    + "program(g,'void main(){color=vec4(1,0,0,1);}');r.push(pixel());var v=new Uint8Array(120*80*4);"
                    + "g.readPixels(0,0,120,80,g.RGBA,g.UNSIGNED_BYTE,v);var n=0;for(var i=3;i<v.length;i+=4)if(v[i]>0&&v[i]<255)n++;r.push(n>0);"
                    + "c.width=122;g.clearColor(0,1,0,1);g.clear(g.COLOR_BUFFER_BIT);g.enable(g.SCISSOR_TEST);g.scissor(0,0,1,1);"
                    + "var a=new Uint8Array(4);g.readPixels(40,40,1,1,g.RGBA,g.UNSIGNED_BYTE,a);r.push(a.join('.'),g.getError());"
                    + "var t=g.TEXTURE_2D;g.bindTexture(t,g.createTexture());g.copyTexImage2D(t,0,g.RGBA8,30,30,4,4,0);"
                    + "g.bindFramebuffer(g.READ_FRAMEBUFFER,g.createFramebuffer());g.framebufferTexture2D(g.READ_FRAMEBUFFER,g.COLOR_ATTACHMENT0,t,g.getParameter(g.TEXTURE_BINDING_2D),0);"
                    + "g.readPixels(2,2,1,1,g.RGBA,g.UNSIGNED_BYTE,a);r.push(a.join('.'),g.getError());"
                    + "g.blitFramebuffer(0,0,4,4,0,0,4,4,g.COLOR_BUFFER_BIT,g.NEAREST);r.push(g.getError());"
                    + "var h=new OffscreenCanvas(1,1).getContext('webgl2',{antialias:false});r.push(h.getContextAttributes().antialias,h.getParameter(h.SAMPLES));"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,1,255.0.0.255,true,0.255.0.255,0,0.255.0.255,0,1282,false,0", result, "Antialias");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks captured bytes and primitive counts after the same fence.
     * 같은 동기화 지점 뒤에 기록된 바이트와 기본 요소 개수를 대조한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2CaptureSync() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + CAPTURE
                    + "var p=build(['pair'],g.INTERLEAVED_ATTRIBS),t=g.TRANSFORM_FEEDBACK_BUFFER,b=g.createBuffer();g.useProgram(p);"
                    + "g.bindBufferBase(t,0,b);g.bufferData(t,24,g.DYNAMIC_COPY);g.enable(g.RASTERIZER_DISCARD);"
                    + "var q=g.createQuery(),o=g.createQuery(),k=g.TRANSFORM_FEEDBACK_PRIMITIVES_WRITTEN,a=g.ANY_SAMPLES_PASSED;"
                    + "g.beginQuery(k,q);g.beginQuery(a,o);g.beginTransformFeedback(0);g.drawArrays(0,2,3);g.endTransformFeedback();"
                    + "g.endQuery(a);g.endQuery(k);g.bindBufferBase(t,0,null);g.bindBuffer(g.COPY_READ_BUFFER,b);"
                    + "var d=g.COPY_WRITE_BUFFER;g.bindBuffer(d,g.createBuffer());g.bufferData(d,24,g.STREAM_READ);"
                    + "g.copyBufferSubData(g.COPY_READ_BUFFER,d,0,0,24);var s=g.fenceSync(g.SYNC_GPU_COMMANDS_COMPLETE,0);"
                    + "r.push(g.getError(),g.getQueryParameter(q,g.QUERY_RESULT_AVAILABLE));"
                    + "function poll(){if(g.clientWaitSync(s,0,0)===g.TIMEOUT_EXPIRED||!g.getQueryParameter(q,g.QUERY_RESULT_AVAILABLE)"
                    + "||!g.getQueryParameter(o,g.QUERY_RESULT_AVAILABLE)){setTimeout(poll,5);return}"
                    + "var v=new Float32Array(6);g.getBufferSubData(d,0,v);r.push(g.getQueryParameter(q,g.QUERY_RESULT),"
                    + "g.getQueryParameter(o,g.QUERY_RESULT),v.join('.'),g.getError());document.title=r.join(',')}setTimeout(poll,5);}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0,false,3,0,2.3.3.4.4.5,0", result, "CaptureSync");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Verifies both WebGL resource hierarchies and invalidation across context generations.
     * 두 버전의 WebGL 자원 계층과 문맥 세대 사이의 무효화를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2ResourceLifetime() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],h=new OffscreenCanvas(5,5).getContext('webgl');"
                    + "r.push(h.createBuffer() instanceof WebGLObject,!(g instanceof WebGLRenderingContext),"
                    + "Object.getPrototypeOf(g)===WebGL2RenderingContext.prototype);"
                    + "var promoted=['OES_vertex_array_object','OES_texture_float','OES_texture_half_float','EXT_sRGB',"
                    + "'ANGLE_instanced_arrays','WEBGL_draw_buffers','WEBGL_depth_texture','OES_element_index_uint'];"
                    + "r.push(promoted.every(function(n){return g.getSupportedExtensions().indexOf(n)<0&&g.getExtension(n)===null}));"
                    + "var names=['Buffer','Framebuffer','Program','Renderbuffer','Shader','Texture','Query','Sampler','Sync',"
                    + "'TransformFeedback','VertexArray'];function resources(){return names.map(function(k){"
                    + "var x=k==='Sync'?g.fenceSync(g.SYNC_GPU_COMMANDS_COMPLETE,0):k==='Shader'?g.createShader(g.VERTEX_SHADER):g['create'+k]();"
                    + "if(k==='Buffer')g.bindBuffer(g.ARRAY_BUFFER,x);if(k==='Framebuffer')g.bindFramebuffer(g.FRAMEBUFFER,x);"
                    + "if(k==='Renderbuffer')g.bindRenderbuffer(g.RENDERBUFFER,x);if(k==='Texture')g.bindTexture(g.TEXTURE_2D,x);"
                    + "if(k==='Query'){g.beginQuery(g.ANY_SAMPLES_PASSED,x);g.endQuery(g.ANY_SAMPLES_PASSED)}"
                    + "if(k==='TransformFeedback')g.bindTransformFeedback(g.TRANSFORM_FEEDBACK,x);if(k==='VertexArray')g.bindVertexArray(x);"
                    + "return x})}function valid(a,b){return a.every(function(x,i){return g['is'+names[i]](x)===b})}"
                    + "var first=resources();r.push(first.every(function(x,i){var n='WebGL'+names[i]+(i===10?'Object':'');"
                    + "return x instanceof WebGLObject&&x instanceof self[n]&&Object.getPrototypeOf(self[n].prototype)===WebGLObject.prototype"
                    + "&&Object.prototype.toString.call(x)==='[object '+n+']'}),valid(first,true),g.getError());"
                    + "first.forEach(function(x,i){g['delete'+names[i]](x)});r.push(valid(first,false),g.getError());"
                    + "var old=resources(),l=g.getExtension('WEBGL_lose_context');"
                    + "c.addEventListener('webglcontextlost',function(e){e.preventDefault();r.push(valid(old,false));"
                    + "setTimeout(function(){l.restoreContext()},0)});c.addEventListener('webglcontextrestored',function(){"
                    + "r.push(valid(old,false),valid(resources(),true),g.getError());document.title=r.join(',')});l.loseContext()}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,true,true,true,true,0,true,0,true,true,true,0", result, "ResourceLifetime");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Verifies program collection, shared shader lifetime and the live object limit.
     * 프로그램 수거, 공유 셰이더 수명과 생존 객체 한도를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2ProgramReclaim() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var keep=[],s=g.createShader(g.VERTEX_SHADER),r=[];"
                    + "for(var i=0;i<2047;i++){keep.push(g.createProgram());if(i<2)g.attachShader(keep[i],s)}"
                    + "g.deleteShader(s);r.push(g.getError(),g.createProgram()===null,g.getError());"
                    + "keep[0].cycle=keep[0];keep[0]=null;document.title='collect';"
                    + "function verify(){var x=g.createShader(g.FRAGMENT_SHADER),e=g.getError();"
                    + "if(e===g.OUT_OF_MEMORY){setTimeout(verify,100);return}"
                    + "r.push(e,g.isShader(s),g.getAttachedShaders(keep[1])[0]===s,g.createProgram()===null,g.getError());"
                    + "g.detachShader(keep[1],s);g.deleteShader(s);r.push(g.isShader(s),!!g.createProgram(),g.getError());"
                    + "g.deleteShader(x);g.deleteShader(x);g.deleteProgram(keep[1]);g.deleteProgram(keep[1]);"
                    + "r.push(!!g.createProgram(),!!g.createProgram(),g.getError());document.title=r.join(',')}"
                    + "setTimeout(verify,100)}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            long end = System.currentTimeMillis() + 5000;
            // 시험에서만 수거를 유도하며 스크립트가 잡은 두 번째 프로그램과 연결은 보존한다.
            while ("collect".equals(panel.getTitle()) && System.currentTimeMillis() < end) {
                System.gc();
                Thread.sleep(100);
            }
            Check.equal("0,true,1285,0,true,true,true,1285,false,true,0,true,true,0", panel.getTitle(), "ProgramReclaim");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks that only live buffers consume the context budget after collection.
     * 수거 뒤에는 살아 있는 버퍼만 컨텍스트 예산에 포함하는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2BufferReclaim() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var t=g.ARRAY_BUFFER,n=16777216,r=[],keep=[];function create(size){var b=g.createBuffer();"
                    + "g.bindBuffer(t,b);g.bufferData(t,size,g.STATIC_DRAW);return b}"
                    + "create(n);g.vertexAttribPointer(0,4,g.FLOAT,false,0,0);keep.push(create(n),create(n),create(n));"
                    + "r.push(g.getError());var next=create(4);r.push(g.getError());keep.pop();document.title='collect';"
                    + "function verify(){g.bufferData(t,n,g.STATIC_DRAW);var e=g.getError();"
                    + "if(e==g.OUT_OF_MEMORY){setTimeout(verify,100);return}r.push(e,g.getBufferParameter(t,g.BUFFER_SIZE)==n);"
                    + "create(4);r.push(g.getError());g.deleteBuffer(next);create(n);r.push(g.getError());document.title=r.join(',')}"
                    + "setTimeout(verify,100)}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            long end = System.currentTimeMillis() + 5000;
            // 시험에서만 수거를 유도하며 현재 정점 배열이 잡고 있는 첫 버퍼는 유지한다.
            while ("collect".equals(panel.getTitle()) && System.currentTimeMillis() < end) {
                System.gc();
                Thread.sleep(100);
            }
            Check.equal("0,1285,0,true,1285,0", panel.getTitle(), "BufferReclaim");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks that unreachable textures return storage while attached images stay alive.
     * 도달하지 못하는 텍스처의 예약량 회수와 연결된 이미지의 생존을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2TextureReclaim() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var t=g.TEXTURE_2D,f=g.FRAMEBUFFER,r=[],keep=[];"
                    + "function allocate(){var x=g.createTexture();g.bindTexture(t,x);g.texStorage2D(t,1,g.RGBA8,2048,2048);return x}"
                    + "g.bindFramebuffer(f,g.createFramebuffer());g.framebufferTexture2D(f,g.COLOR_ATTACHMENT0,t,allocate(),0);"
                    + "keep.push(allocate(),allocate());allocate();r.push(g.getError());g.activeTexture(g.TEXTURE1);"
                    + "g.bindTexture(t,g.createTexture());g.texStorage2D(t,1,g.RGBA8,2,2);r.push(g.getError());"
                    + "keep.pop();document.title='collect';function verify(){g.texStorage2D(t,1,g.RGBA8,2048,2048);var e=g.getError();"
                    + "if(e===g.OUT_OF_MEMORY){setTimeout(verify,50);return}r.push(e,g.checkFramebufferStatus(f)===g.FRAMEBUFFER_COMPLETE);"
                    + "g.activeTexture(g.TEXTURE0);r.push(g.isTexture(g.getParameter(g.TEXTURE_BINDING_2D)),g.isTexture(keep[0]));"
                    + "g.activeTexture(g.TEXTURE2);allocate();r.push(g.getError());document.title=r.join(',')}setTimeout(verify,50)}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            long end = System.currentTimeMillis() + 5000;
            // 시험에서만 수거를 유도하며 실제 제품은 참조 큐를 비울 뿐이다.
            while ("collect".equals(panel.getTitle()) && System.currentTimeMillis() < end) {
                System.gc();
                Thread.sleep(100);
            }
            Check.equal("0,1285,0,true,true,true,1285", panel.getTitle(), "TextureReclaim");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks document teardown after detached canvas elements become collectible.
     * 분리된 캔버스 요소의 수거 뒤에도 문서 폐기로 장치가 닫히는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLDetachedDisposal() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var handles=[];function detached(){var c=document.createElement('canvas');"
                    + "var g=c.getContext('webgl');if(g)handles.push(g.createTexture())}"
                    + "for(var i=0;i<6;i++)detached();document.title='count'+handles.length");
            if ("count0".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No GPU");
            Check.equal("count6", result, "detached contexts");
            // 요소만 수거하고 문서를 폐기한 뒤에는 GC를 따로 요청하지 않는다.
            System.gc();
            Thread.sleep(150);
            System.gc();
            Thread.sleep(150);
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks fence lifetime, nonblocking polls and invalid waits.
     * 동기화 지점의 수명과 비차단 조회, 잘못된 대기를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Sync() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var k=g.SYNC_GPU_COMMANDS_COMPLETE,s=g.fenceSync(k,0),t=g.SYNC_STATUS,r=[s instanceof WebGLSync,g.isSync(s)];"
                    + "g.finish();g.waitSync(s,0,g.TIMEOUT_IGNORED);r.push(g.getError(),g.getSyncParameter(s,t)===g.UNSIGNALED,"
                    + "g.clientWaitSync(s,1,0)===g.TIMEOUT_EXPIRED,g.getError(),g.clientWaitSync(s,0,1)===g.WAIT_FAILED,g.getError());"
                    + "g.waitSync(s,0,0);r.push(g.getError());g.clientWaitSync(s,2,0);r.push(g.getError());"
                    + "function poll(){if(g.clientWaitSync(s,0,0)===g.TIMEOUT_EXPIRED){setTimeout(poll,5);return}"
                    + "r.push(g.getSyncParameter(s,t)===g.SIGNALED,g.clientWaitSync(s,0,0)===g.ALREADY_SIGNALED);"
                    + "g.deleteSync(s);g.deleteSync(s);r.push(g.isSync(s),g.getError());s=g.fenceSync(k,0);"
                    + "var l=g.getExtension('WEBGL_lose_context');c.addEventListener('webglcontextlost',function(e){"
                    + "e.preventDefault();r.push(g.clientWaitSync(s,0,0)===g.WAIT_FAILED);setTimeout(function(){l.restoreContext()},0)});"
                    + "c.addEventListener('webglcontextrestored',function(){r.push(g.isSync(s));g.waitSync(s,0,-1);"
                    + "r.push(g.getError(),g.isSync(g.fenceSync(k,0)));document.title=r.join(',')});l.loseContext()}setTimeout(poll,5);}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,0,true,true,0,true,1282,1281,1282,true,true,false,0,true,false,1282,true", result, "Sync");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks task-local availability and visibility results across frames.
     * 작업별 가용성과 다음 작업에서 확인하는 가시성 결과를 시험한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Query() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var q=g.createQuery(),k=g.ANY_SAMPLES_PASSED,a=g.QUERY_RESULT_AVAILABLE,r=[q instanceof WebGLQuery,g.isQuery(q)];"
                    + "program(g,'void main(){color=vec4(1.);}');g.beginQuery(k,q);g.drawArrays(g.TRIANGLES,0,3);g.endQuery(k);g.finish();"
                    + "r.push(g.getQueryParameter(q,a),g.getQueryParameter(q,a),g.getError());"
                    + "function poll(){if(!g.getQueryParameter(q,a)){setTimeout(poll,5);return}r.push(g.getQueryParameter(q,g.QUERY_RESULT)>0);"
                    + "g.beginQuery(k,q);g.deleteQuery(q);r.push(g.getQuery(k,g.CURRENT_QUERY)===null,g.isQuery(q),g.getError());"
                    + "q=g.createQuery();g.beginQuery(k,q);g.endQuery(k);var l=g.getExtension('WEBGL_lose_context');"
                    + "c.addEventListener('webglcontextlost',function(e){e.preventDefault();setTimeout(function(){l.restoreContext()},0)});"
                    + "c.addEventListener('webglcontextrestored',function(){r.push(g.isQuery(q));g.beginQuery(k,q);r.push(g.getError());"
                    + "document.title=r.join(',')});l.loseContext()}setTimeout(poll,5);}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,false,false,false,0,true,true,false,0,false,1282", result, "Query");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks unsupported compressed formats and unpack buffer overloads.
     * 미지원 압축 형식과 픽셀 언팩 버퍼 오버로드를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Compressed() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],a=g.TEXTURE_2D_ARRAY,v=new Uint8Array(8),t=g.PIXEL_UNPACK_BUFFER;"
                    + "r.push(g.getParameter(g.COMPRESSED_TEXTURE_FORMATS).length,typeof new OffscreenCanvas(2,2).getContext('webgl').compressedTexImage3D);"
                    + "try{g.compressedTexImage3D(a,0,0x9274,4,4,1,0,null)}catch(e){r.push(e.name)}"
                    + "g.compressedTexImage3D(a,0,0x9274,4,4,1,0,8,null);r.push(g.getError());"
                    + "g.compressedTexSubImage3D(a,0,0,0,0,4,4,1,0x9274,v,0,8);r.push(g.getError());"
                    + "g.bindBuffer(t,g.createBuffer());g.bufferData(t,v,g.STATIC_DRAW);"
                    + "g.compressedTexImage2D(g.TEXTURE_2D,0,0x9274,4,4,0,v);r.push(g.getError());"
                    + "g.compressedTexImage3D(a,0,0x9274,4,4,1,0,8,0);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0,undefined,TypeError,1282,1280,1282,1280", result, "Compressed");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks ES 3 physical line splicing before comment and macro processing.
     * ES 3의 주석과 매크로 처리 전 물리 줄 연결을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Preprocessor() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],s=g.createShader(g.VERTEX_SHADER),v='#version 300 es\\n',e='#extension all : disable\\n',"
                    + "n=String.fromCharCode(92),j=n+'\\n';function test(t){g.shaderSource(s,v+t);g.compileShader(s);"
                    + "r.push(g.getShaderParameter(s,g.COMPILE_STATUS))}var body='void main(){gl_Position=vec4(0.);}';"
                    + "test(e+'#def'+j+'ine X(x) '+j+'(x)\\nvoid main(){gl_Pos'+j+'ition=X(vec4(0.));}');"
                    + "test('float x;\\n'+e+body);test('#define A a '+n+' b\\n'+body);test('#define A a '+n+' b\\nA\\n'+body);"
                    + "test('/'+j+'/ comment'+j+'not code\\n#if __LINE__!=5\\n#error wrong line\\n#endif\\n'+body);"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,false,true,false,true", result, "Preprocessor");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks implicit array dimensions, constructor reads and oversized arrays.
     * 암시적 배열 길이와 생성자 읽기, 한도 초과 배열 거부를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2ArraySizes() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'uniform ivec2 u;void main(){float[] x=float[](1.,0.);float[] y=x;"
                    + "float[1+1+1] a;float[a.length()] b;float v=float[](0.,1.,0.)[u.x+1];color=vec4(y[1],v,b[2],1.);}');"
                    + "g.uniform2i(g.getUniformLocation(p,'u'),0,0);r.push(pixel(),g.getError());"
                    + "function check(a){var s=g.createShader(g.VERTEX_SHADER);g.shaderSource(s,'#version 300 es\\nvoid main(){'+a+'gl_Position=vec4(1.);}');"
                    + "g.compileShader(s);r.push(g.getShaderParameter(s,g.COMPILE_STATUS))}"
                    + "check('int[] a=int[]('+new Array(258).join('1,').slice(0,-1)+');');check('float[255+2] a;');"
                    + "check('float[] y;');check('int x=int[](1,2)[3];');"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0.255.0.255,0,false,false,false,false", result, "ArraySizes");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks ES 3 invariance and uniform block precision across stages.
     * ES 3 불변 지정과 단계 간 uniform 블록의 정밀도를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Qualifiers() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[];function compile(stage,src){var s=g.createShader(stage);g.shaderSource(s,'#version 300 es\\n'+src);"
                    + "g.compileShader(s);r.push(g.getShaderParameter(s,g.COMPILE_STATUS));return s}"
                    + "var v=compile(g.VERTEX_SHADER,'invariant smooth centroid out lowp float x;uniform B{mediump vec4 a;};"
                    + "void main(){gl_Position=a;x=1.;}');function test(p){var f=compile(g.FRAGMENT_SHADER,"
                    + "'smooth centroid in lowp float x;uniform B{'+p+' vec4 a;};out highp vec4 y;void main(){y=a*x;}');"
                    + "var h=g.createProgram();g.attachShader(h,v);g.attachShader(h,f);g.linkProgram(h);r.push(g.getProgramParameter(h,g.LINK_STATUS))}"
                    + "test('mediump');test('highp');compile(g.FRAGMENT_SHADER,'#pragma STDGL invariant(all)\\nvoid main(){}');"
                    + "compile(g.FRAGMENT_SHADER,'invariant in lowp float x;void main(){}');"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,true,true,false,false,false", result, "Qualifiers");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks ES 3 loop side effects, short circuits, returns and the shared budget.
     * ES 3 반복문의 부작용과 단락 평가, 반환, 공통 실행 한도를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2DynamicLoops() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'uniform int n;int f(){int k=0;while(bool ok=(k<n)){++k;if(k<2)continue;return k;}return 0;}"
                    + "void main(){int i=0;int x=0;do{x++;}while(i++<1);for(;i<n&&x++>0;){i++;}while(i++<n) x++;"
                    + "color=vec4(float(f()-2),float(x-2),float(i-4),1.);}');g.uniform1i(g.getUniformLocation(p,'n'),3);r.push(pixel(),g.getError());"
                    + "p=program(g,'uniform int n;void main(){int i=0;while(i<n){i++;}color=vec4(0.,float(i==3072),0.,1.);}');"
                    + "g.uniform1i(g.getUniformLocation(p,'n'),10000);r.push(pixel(),g.getError());"
                    + "p=program(g,'uniform int start;int count(int i,int n){bool once=false;while(true){"
                    + "bool more=once;if(!more){more=i<3;i=i+1;}bool done=!more;if(done){break;}once=false;n++;}"
                    + "return n;}void main(){color=vec4(0.,float(count(start,start)==3),0.,1.);}');"
                    + "g.uniform1i(g.getUniformLocation(p,'start'),0);r.push(pixel(),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0.255.0.255,0,0.255.0.255,0,0.255.0.255,0", result, "DynamicLoops");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks float to level conversion and immutable RGB8 storage.
     * 실수 단계의 반올림과 불변 RGB8 저장 크기를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2LevelRounding() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],t=g.TEXTURE_2D_ARRAY,b=g.TEXTURE_BASE_LEVEL,m=g.TEXTURE_MAX_LEVEL,u=g.createTexture();"
                    + "g.bindTexture(t,u);g.texParameterf(t,b,2.75);g.texParameterf(t,m,5.55);"
                    + "r.push(g.getTexParameter(t,b),g.getTexParameter(t,m),g.getError());g.texParameterf(t,b,-0.25);"
                    + "g.texStorage3D(t,8,g.RGB8,256,256,256);r.push(g.getTexParameter(t,g.TEXTURE_IMMUTABLE_LEVELS),g.getError());"
                    + "g.deleteTexture(u);"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("3,6,0,8,0", result, "LevelRounding");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks error precedence for undersized uploads and invalid enum combinations.
     * 부족한 업로드 자료와 열거값 조합의 오류 순서를 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2TextureValidation() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],t=g.TEXTURE_2D_ARRAY,u=g.TEXTURE_2D,v=new Uint8Array(4);g.bindTexture(t,g.createTexture());"
                    + "g.texImage3D(t,0,g.RGBA8,512,512,128,0,g.RGBA,g.UNSIGNED_BYTE,v);r.push(g.getError());"
                    + "g.texImage3D(t,0,g.RGBA8,1,1,1,0,g.RG8,g.UNSIGNED_BYTE,v);r.push(g.getError());"
                    + "g.bindTexture(u,g.createTexture());g.texImage2D(u,0,g.RGBA,1,1,0,g.RGBA,g.FLOAT,null);r.push(g.getError());"
                    + "g.texImage2D(u,0,g.RGBA,1,1,0,g.RGBA,12345,null);r.push(g.getError());"
                    + "g.texImage2D(u,0,g.RGBA8,1,1,0,g.RGBA,g.UNSIGNED_BYTE,v);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("1282,1280,1282,1280,0", result, "TextureValidation");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks image availability and uploaded pixels before and after the load event.
     * 이미지 로드 이벤트 전후의 사용 가능 상태와 업로드 화소를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLImageReady() throws Exception {
        int initial = SystemGraphics.count();
        // WebGL 두 버전에서 준비되지 않은 이미지와 로드 완료된 원본을 대조한다.
        for (int version = 1; version <= 2; version++) {
            SwingWebPanel panel = new SwingWebPanel();
            try {
                String result = run(panel, "var g=c.getContext('" + (version == 1 ? "webgl" : "webgl2") + "');"
                        + "if(!g)document.title='absent';else{var s=document.createElement('canvas'),i=new Image(),r=[];"
                        + "s.width=s.height=2;var d=s.getContext('2d');d.fillStyle='red';d.fillRect(0,0,2,2);"
                        + "g.bindTexture(g.TEXTURE_2D,g.createTexture());g.bindFramebuffer(g.FRAMEBUFFER,g.createFramebuffer());"
                        + "function upload(v){g.texImage2D(g.TEXTURE_2D,0,g.RGBA,g.RGBA,g.UNSIGNED_BYTE,v);r.push(g.getError())}"
                        + "function read(v){upload(v);g.framebufferTexture2D(g.FRAMEBUFFER,g.COLOR_ATTACHMENT0,g.TEXTURE_2D,"
                        + "g.getParameter(g.TEXTURE_BINDING_2D),0);var a=new Uint8Array(4);"
                        + "g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,a);r.push(a.join('.'),g.getError())}"
                        + "i.onload=function(){r.push(i.complete,i.naturalWidth);read(i);d.drawImage(i,0,0);read(s);document.title=r.join(',')};"
                        + "i.onerror=function(){document.title='image error'};i.src=s.toDataURL();d.clearRect(0,0,2,2);"
                        + "r.push(i.complete);upload(i)}");
                if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES device");
                Check.equal("false,1281,true,2,0,255.0.0.255,0,0,255.0.0.255,0", result, "image readiness " + version);
            } finally {
                panel.disposeKeepingStorage();
                drained(initial);
            }
        }
    }



    /** Checks masked integer color attachments and query errors.
     * 정수 색상 연결의 활성 상태와 질의 오류를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2ClearInteger() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],f=g.FRAMEBUFFER,a=g.COLOR_ATTACHMENT1,b=g.RENDERBUFFER;"
                    + "function query(t){g.getFramebufferAttachmentParameter(f,t,0);r.push(g.getError())}"
                    + "query(g.BACK);g.bindFramebuffer(f,g.createFramebuffer());query(a);"
                    + "g.getActiveUniformBlockName(g.createProgram(),0);r.push(g.getError());"
                    + "g.bindRenderbuffer(b,g.createRenderbuffer());g.renderbufferStorage(b,g.RGBA8UI,2,2);"
                    + "g.framebufferRenderbuffer(f,a,b,g.getParameter(g.RENDERBUFFER_BINDING));"
                    + "g.drawBuffers([0,a]);r.push(g.getError());g.clear(g.COLOR_BUFFER_BIT);r.push(g.getError());"
                    + "g.clear(g.DEPTH_BUFFER_BIT);r.push(g.getError());g.clearBufferuiv(g.COLOR,1,[1,2,3,4]);r.push(g.getError());"
                    + "g.drawBuffers([0,0]);g.clear(g.COLOR_BUFFER_BIT);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("1280,1280,1282,0,1282,0,0,0", result, "ClearInteger");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Tests derivative-based filtering with a nonzero base level.
     * 기준 단계가 0이 아닐 때 미분값으로 선택한 축소 필터 화소를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2PartialMip() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[];c.width=2;c.height=2;g.viewport(0,0,2,2);"
                    + SAMPLER.replace("pos;void main(){", "pos;varying vec2 uv;void main(){uv=pos*.5+.5;")
                        .replace("tex;void main()", "tex;varying vec2 uv;void main()").replace("vec2(0.25,0.25)", "uv")
                        .replace("1,-1,0,1", "3,-1,-1,3").replace("60,40", "0,0")
                    + "function mip(b){g.bindTexture(t,g.createTexture());for(var j=0;j<3;j++){"
                    + "var w=8>>j,d=new Uint8Array(w*w*4);for(var i=0;i<d.length;i+=4)d[i+j]=d[i+3]=255;"
                    + "g.texImage2D(t,b+j,rgba,w,w,0,rgba,byteType,d)}"
                    + "g.texParameteri(t,g.TEXTURE_BASE_LEVEL,b);g.texParameteri(t,g.TEXTURE_MAX_LEVEL,b+2);"
                    + "g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.LINEAR_MIPMAP_LINEAR);g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.LINEAR);"
                    + "r.push(sample(),g.getError());g.generateMipmap(t);r.push(sample(),g.getError())}mip(0);mip(2);"
                    + "var orig=g.getParameter(g.TEXTURE_BINDING_2D),f=g.createFramebuffer(),other=g.createTexture();"
                    + "g.bindTexture(t,other);g.texImage2D(t,0,rgba,1,1,0,rgba,byteType,new Uint8Array([17,8,3,255]));"
                    + "g.bindFramebuffer(g.READ_FRAMEBUFFER,f);g.framebufferTexture2D(g.READ_FRAMEBUFFER,g.COLOR_ATTACHMENT0,t,other,0);"
                    + "g.bindTexture(t,orig);g.activeTexture(g.TEXTURE1);r.push(sample(),g.getParameter(g.ACTIVE_TEXTURE)==g.TEXTURE1);"
                    + "g.activeTexture(g.TEXTURE0);r.push(g.getTexParameter(t,g.TEXTURE_BASE_LEVEL),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0.0.255.255,0,255.0.0.255,0,0.0.255.255,0,255.0.0.255,0,17.8.3.255,true,2,0", result, "PartialMip");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks array, structure and void operands and legal scalar expressions.
     * 배열·구조체·void 피연산자와 허용되는 스칼라 식을 대조한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2OperatorTypes() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[];function compile(expr){var s=g.createShader(g.VERTEX_SHADER);"
                    + "g.shaderSource(s,'#version 300 es\\nstruct A{int v[2];};struct B{A inner;};void f(){}void main(){'"
                    + "+expr+'gl_Position=vec4(1.);}');g.compileShader(s);r.push(g.getShaderParameter(s,g.COMPILE_STATUS))}"
                    + "compile('float a[2];float b[2]=true?a:a;');compile('B a;B b=(1,a);');compile('true?f():f();');"
                    + "compile('const int n=(0,1);');compile('float a[(1,2)];');"
                    + "compile('float a[2];float f1=true?a[0]:a[1];');compile('const vec2 c=vec2(0.,1.);float t=(c.x,c.y);');"
                    + "compile('B b;int a=true?b.inner.v[0]:b.inner.v[1];');r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("false,false,false,false,false,true,true,true,0", result, "OperatorTypes");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Verifies bounded subscript reads and single evaluation on writes.
     * 동적 첨자 읽기 범위와 쓰기에서의 한 번 평가를 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2VectorGuard() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'uniform int i;uniform uint j;int calls=0;int index(){calls++;return i;}"
                    + "void main(){mat2x3 m=mat2x3(0.);m[index()][j]=1.;vec2 v=vec2(0.);v[i]=m[0][2];"
                    + "color=vec4(float(calls-1),v[0],v[1],1.);}');"
                    + "g.uniform1i(g.getUniformLocation(p,'i'),-9);g.uniform1ui(g.getUniformLocation(p,'j'),4294967295);"
                    + "r.push(pixel(),g.getError());function test(expr){var s=g.createShader(g.VERTEX_SHADER);"
                    + "g.shaderSource(s,'#version 300 es\\nuniform int i;void main(){'+expr+'gl_Position=vec4(1.);}');"
                    + "g.compileShader(s);r.push(g.getShaderParameter(s,g.COMPILE_STATUS))}"
                    + "test('vec2 v;float f=v[-1];');test('vec2 v;float f=v[2];');test('vec2 v[2];vec2 f=v[i];');"
                    + "test('vec2 v;float a[2];float f=v[int(a[i])];');test('vec2 v;v[webgl_at2(i)]=1.;');"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0.255.0.255,0,false,false,true,true,false", result, "VectorGuard");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks an indexed vector in a constant switch label and a dynamic expression.
     * switch의 상수 레이블과 동적 식에 쓴 벡터 첨자를 대조한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2ConstantCase() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'uniform int key;void main(){const ivec3 values=ivec3(4,5,6);"
                    + "const int index=1+int(false);color=vec4(1.,0.,0.,1.);switch(key){case values[index]:"
                    + "color=vec4(0.,float(values[key-5]-3),0.,1.);break;default:break;}}');"
                    + "g.uniform1i(g.getUniformLocation(p,'key'),5);r.push(pixel(),g.getError());"
                    + "g.uniform1i(g.getUniformLocation(p,'key'),6);r.push(pixel(),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0.255.0.255,0,255.0.0.255,0", result, "ConstantCase");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Tests saturation factors and unsized format sample queries.
     * 알파 포화 혼합 인자와 크기 없는 형식의 표본 수를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2BlendQueries() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],s=g.SRC_ALPHA_SATURATE;g.blendFuncSeparate(0,s,0,s);"
                    + "r.push(g.getParameter(g.BLEND_DST_RGB)==s,g.getParameter(g.BLEND_DST_ALPHA)==s,g.getError());"
                    + "function samples(f){return g.getInternalformatParameter(g.RENDERBUFFER,f,g.SAMPLES)}"
                    + "r.push(samples(g.RGB).join()==samples(g.RGB8).join(),samples(g.RGBA).join()==samples(g.RGBA8).join(),"
                    + "samples(g.RGB)!==samples(g.RGB),g.getError());"
                    + "var h=document.createElement('canvas').getContext('webgl');h.blendFunc(0,h.SRC_ALPHA_SATURATE);r.push(h.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,0,true,true,true,0,1280", result, "BlendQueries");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Tests invalid default names, attachment ranges, and reserved wait flags.
     * 기본 연결 이름, 장치 한도 밖의 연결과 대기 플래그 오류를 대조한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2AttachmentErrors() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[],f=g.FRAMEBUFFER,k=g.COLOR_ATTACHMENT0,s=g.fenceSync(g.SYNC_GPU_COMMANDS_COMPLETE,0);"
                    + "g.getFramebufferAttachmentParameter(f,g.BACK,g.FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);r.push(g.getError());"
                    + "g.bindFramebuffer(f,g.createFramebuffer());g.drawBuffers([k,g.DEPTH_ATTACHMENT]);r.push(g.getError());"
                    + "g.drawBuffers([g.BACK]);r.push(g.getError());var a=k+g.getParameter(g.MAX_COLOR_ATTACHMENTS);"
                    + "g.invalidateFramebuffer(f,[a]);r.push(g.getError());g.invalidateSubFramebuffer(f,[a],0,0,3,3);"
                    + "r.push(g.getError());g.invalidateFramebuffer(f,[g.BACK]);r.push(g.getError());"
                    + "r.push(g.clientWaitSync(s,4,0)==g.WAIT_FAILED,g.getError());g.deleteSync(s);"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("1280,1280,1282,1282,1282,1280,true,1282", result, "AttachmentErrors");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Validates undefined storage and empty draws to incomplete targets.
     * 미정의 저장 형식과 불완전한 대상에 대한 빈 그리기를 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2EmptyDraw() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'void main(){color=vec4(0.);}'),a=g.TEXTURE_2D,b=g.TEXTURE_3D;"
                    + "g.bindTexture(a,g.createTexture());g.bindTexture(b,g.createTexture());"
                    + "g.texImage2D(a,0,0,1,1,0,g.RGBA,g.UNSIGNED_BYTE,null);r.push(g.getError());"
                    + "g.texImage3D(b,0,0,1,1,1,0,g.RGBA,g.UNSIGNED_BYTE,null);r.push(g.getError());"
                    + "g.bindBuffer(g.ELEMENT_ARRAY_BUFFER,g.createBuffer());g.bindFramebuffer(g.FRAMEBUFFER,g.createFramebuffer());"
                    + "g.drawElements(g.TRIANGLES,0,g.UNSIGNED_BYTE,0);r.push(g.getError());"
                    + "g.drawElementsInstanced(g.POINTS,0,g.UNSIGNED_BYTE,0,1);r.push(g.getError());"
                    + "g.drawRangeElements(g.POINTS,0,0,0,g.UNSIGNED_BYTE,0);r.push(g.getError());"
                    + "g.bindFramebuffer(g.FRAMEBUFFER,null);g.drawElements(g.TRIANGLES,0,g.UNSIGNED_BYTE,0);r.push(g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("1281,1281,1286,1286,1286,0", result, "EmptyDraw");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Compares the field following a nested boolean array with its rendered value.
     * 중첩 부울 배열 다음에 있는 필드의 조회값과 실제 렌더링을 비교한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2BooleanRecord() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'struct A{bvec4 flags;bool valid;};struct B{A list[2];};"
                    + "struct C{bvec4 head;B item;bool flag;};uniform C data;"
                    + "void main(){color=vec4(data.flag?1.:0.,float(data.item.list[1].flags.z),float(data.item.list[0].valid),1.);}');"
                    + "var l=g.getUniformLocation(p,'data.flag');g.uniform1f(l,-0.5);"
                    + "g.uniform4i(g.getUniformLocation(p,'data.item.list[1].flags'),0,0,1,0);"
                    + "g.uniform1i(g.getUniformLocation(p,'data.item.list[0].valid'),1);"
                    + "r.push(g.getUniform(p,l),pixel());g.uniform1i(l,0);r.push(g.getUniform(p,l),pixel());"
                    + "var hidden=false;for(var j=0;j<g.getProgramParameter(p,g.ACTIVE_UNIFORMS);j++)"
                    + "if(g.getActiveUniform(p,j).name.indexOf('webgl_')>=0)hidden=true;r.push(hidden,g.getError());"
                    + "program(g,'struct A{bvec4 flags;bool valid;};uniform bool ok;void main(){A v[2];"
                    + "v[0]=A(bvec4(false),ok);color=vec4(float(v[0].valid));}');r.push(pixel(),g.getError());"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,255.255.255.255,false,0.255.255.255,false,0,0.0.0.0,0", result, "BooleanRecord");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Separates invalid query names from valid queries on missing attachments.
     * 잘못된 조회 이름과 유효한 이름으로 빈 연결을 조회하는 경우를 구분한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2MissingAttachment() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var r=[];function inspect(t){g.bindFramebuffer(t,g.createFramebuffer());"
                    + "function query(a,k){var x=g.getFramebufferAttachmentParameter(t,a,k);r.push(x===null&&g.getError())}"
                    + "query(g.COLOR_ATTACHMENT0,g.FRAMEBUFFER_RED_SIZE);query(g.DEPTH_ATTACHMENT,g.FRAMEBUFFER_DEPTH_SIZE);"
                    + "query(g.COLOR_ATTACHMENT0,g.FRAMEBUFFER_ATTACHMENT_RED_SIZE);"
                    + "query(g.DEPTH_ATTACHMENT,g.FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE);"
                    + "query(g.COLOR_ATTACHMENT0,g.FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)}"
                    + "inspect(g.READ_FRAMEBUFFER);inspect(g.DRAW_FRAMEBUFFER);document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("1280,1280,1282,1282,0,1280,1280,1282,1282,0", result, "MissingAttachment");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks texture offset limits in coordinates with nested constructors.
     * 중첩 생성자가 있는 좌표에서 텍스처 오프셋 경계를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2TexelBounds() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var lo=g.getParameter(g.MIN_PROGRAM_TEXEL_OFFSET),hi=g.getParameter(g.MAX_PROGRAM_TEXEL_OFFSET);"
                    + "function check(expr){var s=g.createShader(g.FRAGMENT_SHADER);"
                    + "g.shaderSource(s,'#version 300 es\\nprecision highp float;uniform sampler2D t;out vec4 c;void main(){c='+expr+';}');"
                    + "g.compileShader(s);return g.getShaderParameter(s,g.COMPILE_STATUS)}"
                    + "var start='textureOffset(t,vec2(0.,1.),ivec2(';document.title=["
                    + "check(start+lo+','+hi+'))'),check(start+(lo-1)+',0))'),check(start+'0,'+(hi+1)+'))'),"
                    + "check('texelFetchOffset(t,ivec2(0),0,ivec2(gl_MaxProgramTexelOffset+1))'),"
                    + "check('textureLodOffset(t,vec2(0.),0.,ivec2(gl_MinProgramTexelOffset-1))'),"
                    + "check('textureGradOffset(t,vec2(0.),vec2(0.),vec2(0.),ivec2(0))'),g.getError()].join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,false,false,false,false,true,0", result, "TexelBounds");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks nested member bounds even when two fields share a name.
     * 두 필드의 이름이 같아도 중첩한 배열 각각의 첨자 범위를 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2ArrayFields() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var p=program(g,'struct A{vec4 b[2];};struct B{A b[3];};uniform int i;uniform int j;"
                    + "void main(){B s[2];s[i+1].b[j].b[i]=vec4(0.,1.,0.,1.);"
                    + "s[0].b[2].b[1]=vec4(1.);color=s[2-j].b[j*j].b[i+1];}');"
                    + "g.uniform1i(g.getUniformLocation(p,'i'),-4);g.uniform1i(g.getUniformLocation(p,'j'),5);"
                    + "document.title=pixel()+','+g.getError()}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0.255.0.255,0", result, "ArrayFields");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks bounds for fixed array variables and sampler restrictions.
     * 길이가 고정된 배열의 변수 첨자와 샘플러 제약을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2ArrayGuard() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + PROGRAM2
                    + "var r=[],p=program(g,'uniform int low;uniform uint high;uniform vec4 colors[4];"
                    + "void main(){vec4 work[3];work[low]=colors[high];work[high]=vec4(1.,0.,0.,0.);color=work[0]+work[1];}');"
                    + "g.uniform1i(g.getUniformLocation(p,'low'),-3);g.uniform1ui(g.getUniformLocation(p,'high'),99);"
                    + "g.uniform4f(g.getUniformLocation(p,'colors[3]'),0,1,0,1);r.push(pixel(),g.getError());"
                    + "var s=g.createShader(g.FRAGMENT_SHADER);g.shaderSource(s,'#version 300 es\\nprecision highp float;"
                    + "uniform sampler2D tex[4];uniform int index;out vec4 c;void main(){c=texture(tex[index],vec2(0.));}');"
                    + "g.compileShader(s);r.push(g.getShaderParameter(s,g.COMPILE_STATUS));"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("0.255.0.255,0,false", result, "ArrayGuard");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Exercises GLSL ES 3 inputs, flat integer outputs, version macros and mixed-version rejection.
     * GLSL ES 3 입력·정수 출력·버전 매크로와 버전 혼합 거부를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Shader() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "function sh(gl,stage,src){var s=gl.createShader(stage);gl.shaderSource(s,src);gl.compileShader(s);return s}"
                    + "function ok(gl,s){return gl.getShaderParameter(s,gl.COMPILE_STATUS)}"
                    + "function pair(a,b){var p=g.createProgram();g.attachShader(p,a);g.attachShader(p,b);g.linkProgram(p);return p}"
                    + "var v=g.VERTEX_SHADER,f=g.FRAGMENT_SHADER,pre='#version 300 es\\n#if __VERSION__ != 300\\n#error version\\n#endif\\n';"
                    + "var vs=pre+'layout(location=2) in vec2 pos;flat out highp uint u;void main(){uint zero;u=zero+3u;gl_Position=vec4(pos,0.,1.);}';"
                    + "var fs=pre+'precision highp float;flat in highp uint u;out vec4 frag;void main(){frag=vec4(0.,float(u)/3.,0.,1.);}';"
                    + "var a=sh(g,v,vs),b=sh(g,f,fs),p=pair(a,b);if(!g.getProgramParameter(p,g.LINK_STATUS))"
                    + "throw Error(g.getShaderInfoLog(a)+'/'+g.getShaderInfoLog(b)+'/'+g.getProgramInfoLog(p));"
                    + "var h=new OffscreenCanvas(2,2).getContext('webgl'),r=[!ok(h,sh(h,v,vs)),!ok(g,sh(g,v,'\\n'+vs)),"
                    + "!ok(g,sh(g,v,pre+'attribute vec2 a;void main(){gl_Position=vec4(a,0.,1.);}'))];"
                    + "var old=sh(g,f,'void main(){gl_FragColor=vec4(1.);}');r.push(ok(g,old),!g.getProgramParameter(pair(a,old),g.LINK_STATUS));"
                    + "g.useProgram(p);var loc=g.getAttribLocation(p,'pos');r.push(loc);g.bindBuffer(g.ARRAY_BUFFER,g.createBuffer());"
                    + "g.bufferData(g.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,0,1]),g.STATIC_DRAW);"
                    + "g.enableVertexAttribArray(loc);g.vertexAttribPointer(loc,2,g.FLOAT,false,0,0);g.drawArrays(g.TRIANGLES,0,3);"
                    + "var px=new Uint8Array(4);g.readPixels(60,40,1,1,g.RGBA,g.UNSIGNED_BYTE,px);"
                    + "r.push(px.join('.'),g.getError());document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No ES 3 device");
            Check.equal("true,true,true,true,true,2,0.255.0.255,0", result, "ES 3 shader");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Verifies WebGL 2 identity, exclusivity, accelerated pixels and restoration.
     * WebGL 2의 객체 식별·독점·가속 화소와 복원을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGL2Context() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl2');if(!g)document.title='absent';else{"
                    + "var a=new OffscreenCanvas(4,3),h=a.getContext('webgl'),b=new OffscreenCanvas(8,3),k=b.getContext('webgl2');"
                    + "var r=[g instanceof WebGL2RenderingContext,!(g instanceof WebGLRenderingContext),"
                    + "h instanceof WebGLRenderingContext,!(h instanceof WebGL2RenderingContext),g.canvas===c,k.canvas===b,"
                    + "g===c.getContext('webgl2'),c.getContext('webgl')===null,c.getContext('2d')===null,a.getContext('webgl2')===null,"
                    + "b.getContext('experimental-webgl')===null,g.getParameter(g.VERSION).indexOf('WebGL 2.0')===0,"
                    + "k.getParameter(k.SHADING_LANGUAGE_VERSION).indexOf('WebGL GLSL ES 3.00')===0];"
                    + "try{g.clear.call(h,0);r.push(false)}catch(e){r.push(e instanceof TypeError)}"
                    + "function pixel(x){var p=new Uint8Array(4);x.readPixels(0,0,1,1,x.RGBA,x.UNSIGNED_BYTE,p);return p.join('.')}"
                    + "function fill(x,t){x.clearColor(t,1-t,0,1);x.clear(x.COLOR_BUFFER_BIT);return pixel(x)}"
                    + "r.push(g.drawingBufferWidth,k.drawingBufferHeight,fill(g,1),fill(k,0));"
                    + "c.width=17;r.push(g.drawingBufferWidth,pixel(g));var ext=g.getExtension('WEBGL_lose_context');"
                    + "c.addEventListener('webglcontextlost',function(e){e.preventDefault();setTimeout(function(){ext.restoreContext()},0)});"
                    + "c.addEventListener('webglcontextrestored',function(){r.push(g===c.getContext('webgl2'),fill(g,0),g.getError());"
                    + "document.title=r.join(',')});ext.loseContext()}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No ES 3 hardware");
            }
            Check.equal("true,true,true,true,true,true,true,true,true,true,true,true,true,true,120,3,255.0.0.255,0.255.0.255,"
                    + "17,0.0.0.0,true,0.255.0.255,0", result, "WebGL 2 context");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Checks asynchronous WebGL loss, restoration and invalidated device names.
     * 비동기 WebGL 손실·복원 및 장치 이름 무효화를 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLLoss() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl',{stencil:true});if(!g)document.title='absent';else{"
                    + "var ext=g.getExtension('webgl_lose_context'),old=g.createTexture(),b=g.createBuffer(),p=g.createProgram();"
                    + "g.bindTexture(g.TEXTURE_2D,old);g.bindBuffer(g.ARRAY_BUFFER,b);g.enable(g.BLEND);"
                    + "var v=[g.getSupportedExtensions().slice(0,2).join('.'),ext===g.getExtension('WEBGL_lose_context'),"
                    + "g.getExtension('unknown')===null,new WebGLContextEvent('a',{statusMessage:'ok'}).statusMessage];"
                    + "c.addEventListener('webglcontextlost',function(e){v.push(e instanceof WebGLContextEvent,e.isTrusted,"
                    + "e.cancelable,e.target===c,e.statusMessage==='');e.preventDefault();ext.restoreContext();v.push(g.getError());"
                    + "setTimeout(function(){ext.restoreContext();v.push(g.isContextLost())},0)});"
                    + "c.addEventListener('webglcontextrestored',function(e){try{v.push(!g.isContextLost(),g===c.getContext('webgl'),"
                    + "g.getContextAttributes().stencil,ext===g.getExtension('WEBGL_lose_context'),g.isEnabled(g.BLEND),"
                    + "g.isTexture(old),g.isBuffer(b),g.isProgram(p));g.bindTexture(g.TEXTURE_2D,old);v.push(g.getError());"
                    + "g.bindBuffer(g.ARRAY_BUFFER,b);v.push(g.getError());g.useProgram(p);v.push(g.getError());g.bindBuffer(g.ARRAY_BUFFER,dead);v.push(g.getError());"
                    + "g.clearColor(0,1,0,1);g.clear(g.COLOR_BUFFER_BIT);var a=new Uint8Array(4);"
                    + "g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,a);v.push(a.join('.'),g.getError());document.title=v.join(',')"
                    + "}catch(x){document.title='restore '+x}});ext.loseContext();v.push(g.isContextLost(),g.getError(),g.getError(),"
                    + "g.drawingBufferWidth,g.getParameter(g.BLEND)===null);var dead=g.createBuffer();v.push(dead instanceof WebGLBuffer,!g.isBuffer(dead));"
                    + "setTimeout(function(){if(!document.title)document.title='timeout '+v.join(',')},4000)}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("WEBGL_lose_context.OES_vertex_array_object,true,true,ok,true,37442,0,0,true,true,true,true,true,true,true,true,1282,true,"
                    + "true,true,true,true,false,false,false,false,1282,1282,1282,1282,0.255.0.255,0", result, "loss");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks real resize failure, automatic recovery, and uncanceled worker loss.
     * 워커의 실제 크기 변경 실패와 자동 복원, 취소하지 않은 손실을 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLLossWorker() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer server = new TestHttpServer();
        try {
            server.routeFixed("/loss.js", TestHttpServer.Response.ok("application/javascript",
                    "var c=new OffscreenCanvas(5,5),g=c.getContext('webgl');if(!g)postMessage('absent');else{"
                    + "var v=[],x=g.getExtension('WEBGL_lose_context'),first=true;"
                    + "c.addEventListener('webglcontextlost',function(e){v.push(e instanceof WebGLContextEvent,g.isContextLost(),g.getError());"
                    + "if(first){first=false;e.preventDefault();c.width=5}else setTimeout(function(){x.restoreContext();"
                    + "v.push(g.getError(),g.isContextLost());postMessage(v.join(','))},0)});"
                    + "c.addEventListener('webglcontextrestored',function(){g.clearColor(0,0,1,1);g.clear(g.COLOR_BUFFER_BIT);"
                    + "var a=new Uint8Array(4);g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,a);"
                    + "v.push(g.drawingBufferWidth,a.join('.'));x.loseContext()});c.width=4294967296;v.push(g.drawingBufferWidth)}"));
            server.routeFixed("/worker-loss", TestHttpServer.Response.html("<script>var w=new Worker('/loss.js');"
                    + "w.onmessage=function(e){document.title=e.data;w.terminate()};w.onerror=function(e){document.title='error '+e.message}</script>"));
            server.start();
            panel.setPage(server.url("/worker-loss"));
            long end = System.currentTimeMillis() + 8000;
            // 복원 후 두 번째 손실의 복원 거부까지 기다린다.
            while (panel.getTitle().length() == 0 && System.currentTimeMillis() < end) Thread.sleep(10);
            String result = panel.getTitle();
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No worker GPU");
            }
            Check.equal("0,true,true,37442,5,0.0.255.255,true,true,37442,1282,true", result, "worker loss");
        } finally {
            panel.disposeKeepingStorage();
            server.stop();
            drained(initial);
        }
    }

    /** Rejects oversized numeric lengths and cross-context names without touching live bindings.
     * 과도한 길이와 다른 컨텍스트의 이름을 현재 바인딩 변경 없이 거부한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLBounds() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + LAYERS
                    + "var r=[],n=0,h=new OffscreenCanvas(3,2).getContext('webgl');"
                    + "g.uniform4fv(paint,{length:4294967300,get 0(){n++;return 1}});r.push(g.getError(),n);"
                    + "g.uniform4fv(paint,{length:2147483648});r.push(g.getError());"
                    + "g.bufferData(g.ARRAY_BUFFER,16777217,g.STATIC_DRAW);r.push(g.getError(),g.getBufferParameter(g.ARRAY_BUFFER,g.BUFFER_SIZE));"
                    + "g.bufferSubData(g.ARRAY_BUFFER,4294967296,new Uint8Array(1));r.push(g.getError());"
                    + "[Infinity,-Infinity,NaN,-.9,Math.pow(2,64),-1].forEach(function(o){"
                    + "g.bufferSubData(g.ARRAY_BUFFER,o,new Uint8Array(1));r.push(g.getError())});"
                    + "g.drawArrays(g.TRIANGLES,2147483647,2);r.push(g.getError());"
                    + "g.bindFramebuffer(g.FRAMEBUFFER,h.createFramebuffer());r.push(g.getError());"
                    + "g.bindRenderbuffer(g.RENDERBUFFER,h.createRenderbuffer());r.push(g.getError());"
                    + "g.bindTexture(g.TEXTURE_2D,h.createTexture());r.push(g.getError());"
                    + "var b=g.createRenderbuffer();g.bindRenderbuffer(g.RENDERBUFFER,b);"
                    + "g.renderbufferStorage(g.RENDERBUFFER,g.RGBA4,2147483647,2147483647);r.push(g.getError());"
                    + "g.deleteRenderbuffer(b);g.bindRenderbuffer(g.RENDERBUFFER,b);r.push(g.getError());"
                    + "draw(0,1,0,1,1);r.push(pixel(),g.getError());document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("1281,0,1281,1285,24,1281,0,0,0,0,0,1281,1281,1282,1282,1282,1281,1282,255.0.255.255,0", result, "limits");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Verifies real constant attribute output and device precision queries.
     * 상수 정점 속성의 실제 출력과 장치 정밀도 조회를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLConstants() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + "var p=g.createProgram();function stage(k,t){var s=g.createShader(k);g.shaderSource(s,t);g.compileShader(s);"
                    + "if(!g.getShaderParameter(s,g.COMPILE_STATUS))throw Error(g.getShaderInfoLog(s));g.attachShader(p,s)}"
                    + "stage(g.VERTEX_SHADER,'attribute vec2 a;attribute vec4 b;varying mediump vec4 v;void main(){gl_Position=vec4(a,0.,1.);v=b;}');"
                    + "stage(g.FRAGMENT_SHADER,'precision mediump float;varying mediump vec4 v;void main(){gl_FragColor=v;}');"
                    + "g.linkProgram(p);g.useProgram(p);var a=g.getAttribLocation(p,'a'),b=g.getAttribLocation(p,'b');"
                    + "g.bindBuffer(g.ARRAY_BUFFER,g.createBuffer());g.bufferData(g.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,0,1]),g.STATIC_DRAW);"
                    + "g.vertexAttribPointer(a,2,g.FLOAT,false,0,0);g.enableVertexAttribArray(a);"
                    + "g.vertexAttrib3fv(b,new Float32Array([1,1,0]));g.drawArrays(g.TRIANGLES,0,3);var bytes=new Uint8Array(4);"
                    + "g.readPixels(60,40,1,1,g.RGBA,g.UNSIGNED_BYTE,bytes);var v=[bytes.join('.'),g.getVertexAttrib(b,g.CURRENT_VERTEX_ATTRIB).join('.')];"
                    + "g.vertexAttrib1f(b,.5);v.push(g.getVertexAttrib(b,g.CURRENT_VERTEX_ATTRIB).join('/'));"
                    + "var q=g.getShaderPrecisionFormat(g.VERTEX_SHADER,g.HIGH_FLOAT);"
                    + "v.push(q instanceof WebGLShaderPrecisionFormat,q.rangeMax>=62,q.precision>=16,g.getError());"
                    + "g.vertexAttrib4fv(b,[1,2]);v.push(g.getError());document.title=v.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("255.255.0.255,1.1.0.1,0.5/0/0/1,true,true,true,0,1281", result, "constant vertex");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Builds a texture sampler for an interior pixel. / 내부 화소에 쓸 텍스처 샘플러를 만든다. */
    private static final String SAMPLER = "var p=g.createProgram();function stage(k,t){var s=g.createShader(k);g.shaderSource(s,t);g.compileShader(s);"
            + "if(!g.getShaderParameter(s,g.COMPILE_STATUS))throw Error(g.getShaderInfoLog(s));g.attachShader(p,s)}"
            + "stage(g.VERTEX_SHADER,'attribute vec2 pos;void main(){gl_Position=vec4(pos,0.,1.);}');"
            + "stage(g.FRAGMENT_SHADER,'precision mediump float;uniform sampler2D tex;"
            + "void main(){gl_FragColor=texture2D(tex,vec2(0.25,0.25));}');"
            + "g.linkProgram(p);g.useProgram(p);var a=g.getAttribLocation(p,'pos');g.bindBuffer(g.ARRAY_BUFFER,g.createBuffer());"
            + "g.bufferData(g.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,0,1]),g.STATIC_DRAW);"
            + "g.vertexAttribPointer(a,2,g.FLOAT,false,0,0);g.enableVertexAttribArray(a);"
            + "var t=g.TEXTURE_2D,k=g.createTexture(),rgba=g.RGBA,byteType=g.UNSIGNED_BYTE;g.bindTexture(t,k);"
            + "g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.NEAREST);g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.NEAREST);"
            + "g.texParameteri(t,g.TEXTURE_WRAP_S,g.CLAMP_TO_EDGE);g.texParameteri(t,g.TEXTURE_WRAP_T,g.CLAMP_TO_EDGE);"
            + "function sample(){g.drawArrays(g.TRIANGLES,0,3);var px=new Uint8Array(4);g.readPixels(60,40,1,1,rgba,byteType,px);"
            + "return px.join('.')}";

    /** Verifies sRGB texture decoding and texture and renderbuffer attachment encodings.
     * sRGB 텍스처 복호와 텍스처·렌더버퍼 연결점의 색 부호화를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLSrgb() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + SAMPLER
                    + "var r=[],u=new Uint8Array([127,127,127,255]),f=g.FRAMEBUFFER,rb=g.RENDERBUFFER,slot=g.COLOR_ATTACHMENT0;"
                    + "g.texImage2D(t,0,0x8c42,1,1,0,0x8c42,byteType,u);r.push(g.getError());"
                    + "var e=g.getExtension('EXT_sRGB');if(!e)document.title='unsupported:'+r;else{"
                    + "r.push(e===g.getExtension('ext_srgb'));var fmt=e.SRGB_ALPHA_EXT;"
                    + "g.texImage2D(t,0,fmt,1,1,0,fmt,byteType,u);r.push(sample());g.generateMipmap(t);r.push(g.getError());"
                    + "g.texSubImage2D(t,0,0,0,1,1,fmt,byteType,new Uint8Array([0,255,0,255]));r.push(sample());"
                    + "g.bindFramebuffer(f,g.createFramebuffer());g.framebufferTexture2D(f,slot,t,k,0);"
                    + "function check(){r.push(g.checkFramebufferStatus(f)===g.FRAMEBUFFER_COMPLETE,"
                    + "g.getFramebufferAttachmentParameter(f,slot,e.FRAMEBUFFER_ATTACHMENT_COLOR_ENCODING_EXT)===e.SRGB_EXT)}"
                    + "check();var b=g.createRenderbuffer();g.bindRenderbuffer(rb,b);g.renderbufferStorage(rb,e.SRGB8_ALPHA8_EXT,2,2);"
                    + "g.framebufferRenderbuffer(f,slot,rb,b);check();r.push(g.getError());document.title=r.join(',')}}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) Check.skip("No GPU");
            if ("unsupported:1280".equals(result)) Check.skip("No sRGB storage");
            Check.equal("1280,true,54.54.54.255,1282,0.255.0.255,true,true,true,true,0", result, "sRGB");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Verifies separately allocated cube faces and partial updates after completion.
     * 개별 할당한 큐브 면과 완성된 뒤의 부분 갱신을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLCubeFaces() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + "var t=g.TEXTURE_CUBE_MAP,f=g.TEXTURE_CUBE_MAP_NEGATIVE_Z,r=g.RGBA,u=g.UNSIGNED_BYTE,b=g.FRAMEBUFFER;"
                    + "g.bindTexture(t,g.createTexture());var tex=g.getParameter(g.TEXTURE_BINDING_CUBE_MAP);"
                    + "g.texImage2D(f,0,r,2,2,0,r,u,null);var a=new Uint8Array(16);a[0]=255;a[3]=255;"
                    + "g.texSubImage2D(f,0,0,0,2,2,r,u,a);g.bindFramebuffer(b,g.createFramebuffer());"
                    + "g.framebufferTexture2D(b,g.COLOR_ATTACHMENT0,f,tex,0);var v=[g.getError(),"
                    + "g.checkFramebufferStatus(b)===g.FRAMEBUFFER_INCOMPLETE_ATTACHMENT];"
                    + "for(var i=1;i<6;i++)g.texImage2D(f-i,0,r,2,2,0,r,u,null);"
                    + "v.push(g.checkFramebufferStatus(b)===g.FRAMEBUFFER_COMPLETE);"
                    + "g.texSubImage2D(f,0,1,0,1,1,r,u,new Uint8Array([0,255,0,255]));"
                    + "var p=new Uint8Array(8);g.readPixels(0,0,2,1,r,u,p);v.push(p.join('.'),g.getError());"
                    + "document.title=v.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("0,true,true,255.0.0.255.0.255.0.255,0", result, "cube attachment and updates");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Unpacks premultiplied arrays without changing the source buffer.
     * 선곱 배열을 원본 버퍼 변경 없이 읽는다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLPackedArrays() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + SAMPLER
                    + "g.pixelStorei(g.UNPACK_PREMULTIPLY_ALPHA_WEBGL,true);"
                    + "function load(type,a){g.texImage2D(t,0,rgba,1,1,0,rgba,type,a);return sample()}"
                    + "var a=new Uint16Array([0,0xf008,0xfffe]);var b=new Uint8ClampedArray([255,0,0,128]);"
                    + "document.title=[load(g.UNSIGNED_SHORT_4_4_4_4,a.subarray(1,2)),"
                    + "load(g.UNSIGNED_SHORT_5_5_5_1,a.subarray(2)),load(byteType,b),a.join('.'),b.join('.'),g.getError()].join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("136.0.0.136,0.0.0.0,128.0.0.128,0.61448.65534,255.0.0.128,0", result, "packed uploads");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks alpha and orientation after transferring an ImageBitmap to a worker.
     * 워커로 전송한 ImageBitmap의 알파와 방향을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLBitmapOptions() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer server = new TestHttpServer();
        try {
            server.routeFixed("/bitmap.js", TestHttpServer.Response.ok("application/javascript",
                    "onmessage=function(e){try{var g=new OffscreenCanvas(120,80).getContext('webgl');"
                    + "if(!g){postMessage('absent');return}" + SAMPLER
                    + "function put(b){g.texImage2D(t,0,rgba,rgba,byteType,b);b.close();return sample()}"
                    + "g.pixelStorei(g.UNPACK_FLIP_Y_WEBGL,true);g.pixelStorei(g.UNPACK_PREMULTIPLY_ALPHA_WEBGL,true);"
                    + "var first=put(e.data[0]);g.pixelStorei(g.UNPACK_PREMULTIPLY_ALPHA_WEBGL,false);"
                    + "postMessage([first,put(e.data[1]),g.getError()].join(','))}catch(x){postMessage(String(x))}}"));
            server.routeFixed("/page", TestHttpServer.Response.html("<script>var w=new Worker('/bitmap.js');"
                    + "w.onmessage=function(e){document.title=e.data};w.onerror=function(e){document.title=e.message};"
                    + "var d=new ImageData(new Uint8ClampedArray([200,40,0,0,0,200,40,128]),1,2);"
                    + "Promise.all([createImageBitmap(d,{premultiplyAlpha:'none'}),"
                    + "createImageBitmap(d,{imageOrientation:'flipY',premultiplyAlpha:'premultiply'})])"
                    + ".then(function(a){w.postMessage(a,[a[0],a[1]])},function(x){document.title=String(x)})</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            long until = System.currentTimeMillis() + 10000;
            // 전송한 두 비트맵을 같은 문맥에서 읽을 때까지 기다린다.
            while (panel.getTitle().length() == 0 && System.currentTimeMillis() < until) Thread.sleep(10);
            if ("absent".equals(panel.getTitle()) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No worker GPU");
            }
            Check.equal("200.40.0.0,0.100.20.128,0", panel.getTitle(), "worker bitmap options");
        } finally {
            panel.disposeKeepingStorage();
            server.stop();
            drained(initial);
        }
    }

    /** Checks device-specific float textures and opt-in linear filtering.
     * 장치별 실수 텍스처와 선택적 선형 필터링을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLFloatTexture() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + SAMPLER
                    + "function upload(v){g.texImage2D(t,0,rgba,1,1,0,rgba,g.FLOAT,v);return g.getError()}"
                    + "var r=[upload(null)],e=g.getExtension('OES_texture_float');"
                    + "if(!e){document.title='unsupported:'+r[0]+':'+upload(null)}else{"
                    + "for(var i=0;i<5;i++){var fmt=[rgba,g.RGB,g.LUMINANCE,g.ALPHA,g.LUMINANCE_ALPHA][i];"
                    + "g.texImage2D(t,0,fmt,2,2,0,fmt,g.FLOAT,new Float32Array([16,12,4,4,8][i]));r.push(g.getError())}"
                    + "r.push(e===g.getExtension('oes_texture_float'),upload(new Uint8Array(16)),"
                    + "upload(new Float32Array([1,0,0,1])),sample());"
                    + "var d=document.createElement('canvas');d.width=d.height=1;var a=d.getContext('2d');"
                    + "a.fillStyle='#00ff00';a.fillRect(0,0,1,1);g.texSubImage2D(t,0,0,0,rgba,g.FLOAT,d);r.push(sample());"
                    + "g.texParameteri(t,g.TEXTURE_MAG_FILTER,g.LINEAR);r.push(sample());"
                    + "var l=g.getExtension('OES_texture_float_linear');r.push(sample()===(l?'0.255.0.255':'0.0.0.255'),"
                    + "upload(null),sample(),g.getError());document.title=r.join(',')}}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            if ("unsupported:1280:1280".equals(result)) Check.skip("No float texture support");
            Check.equal("1280,0,0,0,0,0,true,1282,0,255.0.0.255,0.255.0.255,0.0.0.255,true,0,0.0.0.0,0", result, "float textures");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }



    /** Compares incomplete textures, active sampler feedback and restored bindings.
     * 미완성 텍스처, 활성 샘플러 피드백과 바인딩 복구를 비교한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLSampler() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + SAMPLER
                    + "var a=new Uint8Array(36);for(var i=0;i<36;i+=4){a[i]=255;a[i+3]=255}"
                    + "g.texImage2D(t,0,rgba,3,3,0,rgba,byteType,a);var v=[sample()];"
                    + "g.texParameteri(t,g.TEXTURE_WRAP_T,g.REPEAT);g.activeTexture(g.TEXTURE1);v.push(sample(),"
                    + "g.getParameter(g.ACTIVE_TEXTURE)==g.TEXTURE1);g.activeTexture(g.TEXTURE0);"
                    + "v.push(g.getParameter(g.TEXTURE_BINDING_2D)===k);g.texParameteri(t,g.TEXTURE_WRAP_T,g.CLAMP_TO_EDGE);v.push(sample());"
                    + "g.texImage2D(t,0,rgba,2,2,0,rgba,byteType,a);g.texParameteri(t,g.TEXTURE_MIN_FILTER,g.LINEAR_MIPMAP_LINEAR);"
                    + "v.push(sample());g.generateMipmap(t);v.push(sample(),g.getError());"
                    + "var loc=g.getUniformLocation(p,'tex');g.uniform1i(loc,g.getParameter(g.MAX_COMBINED_TEXTURE_IMAGE_UNITS));"
                    + "v.push(g.getError(),g.getUniform(p,loc));var f=g.createFramebuffer();g.bindFramebuffer(g.FRAMEBUFFER,f);"
                    + "g.framebufferTexture2D(g.FRAMEBUFFER,g.COLOR_ATTACHMENT0,t,k,0);g.viewport(0,0,2,2);g.drawArrays(g.TRIANGLES,0,3);"
                    + "v.push(g.getError());var px=new Uint8Array(4);g.readPixels(0,0,1,1,rgba,byteType,px);v.push(px.join('.'));"
                    + "g.uniform1i(loc,1);g.drawArrays(g.TRIANGLES,0,3);v.push(g.getError());"
                    + "g.bindFramebuffer(g.FRAMEBUFFER,null);g.viewport(0,0,120,80);g.uniform1i(loc,0);"
                    + "v.push(sample(),g.getError());document.title=v.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("255.0.0.255,0.0.0.255,true,true,255.0.0.255,0.0.0.255,255.0.0.255,0,1281,0,1282,255.0.0.255,0,0.0.0.255,0",
                    result, "sampler checks");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks clipped copies, preserved texels, aliasing and unavailable compression.
     * 잘린 복사와 유지된 화소, 피드백과 압축 미지원을 검사한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLCopy() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "c.width=2;c.height=2;var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + "var f=g.createFramebuffer(),t=g.createTexture(),T=g.TEXTURE_2D,F=g.FRAMEBUFFER;"
                    + "function read(){g.bindFramebuffer(F,f);g.framebufferTexture2D(F,g.COLOR_ATTACHMENT0,T,t,0);"
                    + "var a=new Uint8Array(12);g.readPixels(0,0,3,1,g.RGBA,g.UNSIGNED_BYTE,a);return a.join('.')}"
                    + "g.bindTexture(T,t);g.clearColor(1,0,0,1);g.clear(g.COLOR_BUFFER_BIT);g.copyTexImage2D(T,0,g.RGBA,-1,0,3,1,0);"
                    + "var v=[read(),g.getError()];g.copyTexSubImage2D(T,0,0,0,0,0,1,1);v.push(g.getError());"
                    + "g.bindFramebuffer(F,null);g.clearColor(0,1,0,1);g.clear(g.COLOR_BUFFER_BIT);"
                    + "g.copyTexSubImage2D(T,0,0,0,1,0,3,1);g.copyTexSubImage2D(T,0,0,0,2147483647,0,3,1);"
                    + "v.push(read(),g.getError());g.bindFramebuffer(F,null);g.copyTexSubImage2D(T,0,2,0,0,0,2,1);v.push(g.getError());"
                    + "g.compressedTexImage2D(T,0,0x83f0,4,4,0,new Uint8Array(8));v.push(g.getError(),"
                    + "g.getParameter(g.COMPRESSED_TEXTURE_FORMATS).length);document.title=v.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("0.0.0.0.255.0.0.255.255.0.0.255,0,1282,0.255.0.255.255.0.0.255.255.0.0.255,0,1281,1280,0",
                    result, "texture copies");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks null stores, partial rows, 2D and cube mipmaps, and DOM source conversion.
     * 빈 저장소, 부분 행, 2D와 큐브 밉맵, DOM 원본 변환을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLTextures() throws Exception {
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String result = run(panel, "var g=c.getContext('webgl');if(!g)document.title='absent';else{"
                    + SAMPLER
                    + "g.texImage2D(t,0,rgba,2,2,0,rgba,byteType,null);var r=[sample(),g.getError()];"
                    + "g.texSubImage2D(t,0,0,0,1,1,rgba,byteType,new Uint8Array([255,0,0,255]));"
                    + "r.push(sample());g.generateMipmap(t);r.push(g.getError(),g.getTexParameter(t,g.TEXTURE_MIN_FILTER)===g.NEAREST);"
                    + "g.texSubImage2D(t,0,1,1,2,2,rgba,byteType,null);r.push(g.getError());"
                    + "g.texImage2D(t,0,rgba,2,2,0,rgba,byteType,new Uint8Array(15));r.push(g.getError(),sample());"
                    + "var d=new OffscreenCanvas(2,2),ctx=d.getContext('2d');ctx.fillStyle='blue';ctx.fillRect(0,0,2,1);"
                    + "ctx.fillStyle='lime';ctx.fillRect(0,1,2,1);g.texImage2D(t,0,rgba,rgba,byteType,d);r.push(sample());"
                    + "g.pixelStorei(g.UNPACK_FLIP_Y_WEBGL,true);g.texImage2D(t,0,rgba,rgba,byteType,d);r.push(sample());"
                    + "g.pixelStorei(g.UNPACK_PREMULTIPLY_ALPHA_WEBGL,true);"
                    + "var im=ctx.createImageData(1,1);im.data.set([255,0,0,128]);g.texImage2D(t,0,rgba,rgba,byteType,im);r.push(sample());"
                    + "g.activeTexture(g.TEXTURE1);var cube=g.createTexture();g.bindTexture(g.TEXTURE_CUBE_MAP,cube);"
                    + "for(var i=0;i<6;i++)g.texImage2D(g.TEXTURE_CUBE_MAP_POSITIVE_X+i,0,rgba,2,2,0,rgba,byteType,null);"
                    + "g.generateMipmap(g.TEXTURE_CUBE_MAP);r.push(g.getError(),g.getParameter(g.TEXTURE_BINDING_CUBE_MAP)===cube);"
                    + "g.deleteTexture(k);g.activeTexture(g.TEXTURE0);r.push(!g.isTexture(k),g.getParameter(g.TEXTURE_BINDING_2D)===null);"
                    + "document.title=r.join(',')}");
            if ("absent".equals(result) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
                Check.skip("No accelerated device");
            }
            Check.equal("0.0.0.0,0,255.0.0.255,0,true,1281,1282,255.0.0.255,0.0.255.255,0.255.0.255,128.0.0.128,0,true,true,true",
                    result, "texture samples");
        } finally {
            panel.disposeKeepingStorage();
            drained(initial);
        }
    }

    /** Checks image and video origin checks before driver uploads.
     * 드라이버 업로드 전에 이미지와 비디오의 출처를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebGLTextureOrigins() throws Exception {
        java.io.File file = new java.io.File("build/fixtures", "colors-vp8.webm");
        SystemVideoProvider video = SystemVideoProvider.create();
        if (!file.isFile() || video == null || video.canPlayType("video/webm; codecs=vp8").length() == 0) {
            Check.skip("Requires system VP8 and colors-vp8.webm");
        }
        int initial = SystemGraphics.count();
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer home = new TestHttpServer(), other = new TestHttpServer();
        try {
            panel.setVideoModuleEnabled(true);
            byte[] movie = NativeLibraryImage.read(new java.io.FileInputStream(file));
            BufferedImage png = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
            png.setRGB(0, 0, 0xffff0000);
            java.io.ByteArrayOutputStream encoded = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(png, "png", encoded);
            // 다른 오리진에서도 같은 자료를 제공해 출처 차이만 비교한다.
            for (TestHttpServer server : new TestHttpServer[] { home, other }) {
                server.routeFixed("/i", new TestHttpServer.Response(200).bytes("image/png", encoded.toByteArray()));
                server.routeFixed("/v", new TestHttpServer.Response(200).bytes("video/webm", movie));
            }
            other.start();
            home.routeFixed("/p", TestHttpServer.Response.html("<canvas width=120 height=80 id=c></canvas>"
                    + "<img id=i><video id=v></video><script>var g=document.getElementById('c').getContext('webgl');"
                    + "if(!g)document.title='absent';else{" + SAMPLER
                    + "var img=document.getElementById('i'),vid=document.getElementById('v'),r=[];"
                    + "function upload(o){try{g.texImage2D(t,0,rgba,rgba,byteType,o);"
                    + "return Number(sample().split('.')[0])>200?'red':'wrong'}catch(e){return e.name}}"
                    + "img.onerror=vid.onerror=function(){document.title='load error'};"
                    + "img.onload=function(){r.push(upload(img));if(r.length===1)img.src='" + other.url("/i") + "';"
                    + "else vid.src='/v'};vid.onloadeddata=function(){r.push(upload(vid));"
                    + "if(r.length===3)vid.src='" + other.url("/v") + "';else document.title=r.join(',')};"
                    + "img.src='/i'}</script>"));
            home.start();
            panel.setPage(home.url("/p"));
            long until = System.currentTimeMillis() + 8000;
            // 네 개 리소스의 순차 로딩을 기다린다.
            while (panel.getTitle().length() == 0 && System.currentTimeMillis() < until) Thread.sleep(20);
            if ("absent".equals(panel.getTitle()) && !"hardware".equals(System.getProperty("swp.test.gpu"))) {
                Check.skip("No accelerated device");
            }
            Check.equal("red,SecurityError,red,SecurityError", panel.getTitle(),
                    "upload origins " + home.count("/i") + "/" + other.count("/i") + "/" + home.count("/v") + "/" + other.count("/v"));
        } finally {
            panel.disposeKeepingStorage();
            home.stop();
            other.stop();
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
