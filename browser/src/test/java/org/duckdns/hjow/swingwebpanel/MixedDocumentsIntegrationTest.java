package org.duckdns.hjow.swingwebpanel;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collection;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/**
 * Mixed documents run through the real component (plan item P20-11): a modern HTML5 page with inline SVG and MathML, a legacy table with
 * presentational attributes, a form, an <code>iframe</code> with <code>srcdoc</code>, plug-in elements with fallback content and a
 * <code>video</code>; a page in quirks mode with the obsolete elements and attributes; XHTML with SVG; the document modes of the old DOCTYPEs;
 * a <code>frameset</code>; and the plug-in elements <code>applet</code> and <code>embed</code>. Every page runs a script that stores what the DOM
 * reports in <code>sessionStorage</code>, and the test also checks pixels that the component paints and that the source returned by
 * <code>getContent()</code> is the markup that was set.
 * <p>
 * 실제 컴포넌트로 실행하는 혼합 문서(계획 P20-11): 인라인 SVG 와 MathML 이 있는 현대 HTML5 페이지, 표현 속성이 있는 옛 표, 폼, <code>srcdoc</code> 가 있는
 * <code>iframe</code>, 대체 내용이 있는 플러그인 요소, <code>video</code>; 폐기된 요소와 속성이 있는 호환 모드 페이지; SVG 가 든 XHTML; 옛 DOCTYPE 의
 * 문서 모드; <code>frameset</code>; 플러그인 요소 <code>applet</code> 과 <code>embed</code>. 모든 페이지는 DOM 이 알려 주는 것을 <code>sessionStorage</code> 에
 * 저장하는 스크립트를 실행하고, 시험은 컴포넌트가 그린 화소와 <code>getContent()</code> 가 돌려주는 원문이 설정한 마크업인지도 확인한다.
 */
public class MixedDocumentsIntegrationTest {

    /**
     * The component of the case.
     * <p>
     * 사례의 컴포넌트.
     */
    private SwingWebPanel panel;

    /**
     * The test server for the frameset.
     * <p>
     * frameset 용 시험 서버.
     */
    private TestHttpServer server;

    /**
     * Creates the suite (required by the runner).
     * <p>
     * 스위트를 만든다(실행기가 필요로 함).
     */
    public MixedDocumentsIntegrationTest() {
    }

    /**
     * Starts the component and the server.
     * <p>
     * 컴포넌트와 서버를 시작한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void setUp() throws Exception {
        server = new TestHttpServer();
        server.routeFixed("/frames", TestHttpServer.Response.html("<!doctype html><html><head><title>fs</title></head>"
                + "<frameset cols=\"50%,50%\" onload=\"sessionStorage.setItem('fs', window.length + ':' + frames[0].document.body.textContent + ':' "
                + "+ frames[1].document.body.textContent + ':' + document.getElementsByTagName('frame').length)\">"
                + "<frame src=\"/left\" name=\"l\"><frame src=\"/right\" name=\"r\"><noframes><body>no frames here</body></noframes></frameset></html>"));
        server.routeFixed("/left", TestHttpServer.Response.html("<body style=\"margin:0;background:#ff0000\">left</body>"));
        server.routeFixed("/right", TestHttpServer.Response.html("<body style=\"margin:0;background:#0000ff\">right</body>"));
        server.start();
        final SwingWebPanel[] holder = new SwingWebPanel[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /**
             * Creates the component on the EDT.
             * <p>
             * EDT 에서 컴포넌트를 만든다.
             */
            public void run() {
                holder[0] = new SwingWebPanel();
                holder[0].setSize(400, 300);
            }
        });
        panel = holder[0];
    }

    /**
     * Disposes the component and stops the server.
     * <p>
     * 컴포넌트를 폐기하고 서버를 멈춘다.
     */
    public void tearDown() {
        panel.dispose();
        server.stop();
    }

    /**
     * Serves a page of the given content type from the test server and opens it in the component (pages with a web address have an origin, so
     * the script may use <code>sessionStorage</code>).
     * <p>
     * 주어진 콘텐츠 종류의 페이지를 시험 서버에서 내려주고 컴포넌트에서 연다(웹 주소가 있는 페이지는 오리진이 있으므로 스크립트가
     * <code>sessionStorage</code> 를 쓸 수 있다).
     *
     * @param path the path / 경로
     * @param type the content type / 콘텐츠 종류
     * @param body the source / 원문
     */
    private void open(String path, String type, String body) {
        server.routeFixed(path, TestHttpServer.Response.ok(type, body));
        panel.setPage(server.url(path));
    }

    /**
     * Returns a value of the session storage by key, or null.
     * <p>
     * 세션 저장소에서 키로 값을 찾는다. 없으면 null.
     *
     * @param key the key / 키
     * @return the value or null / 값 또는 null
     */
    private String session(String key) {
        Collection<StorageEntry> entries = panel.getSessionStorage();
        // 항목 중 키가 같은 것의 값을 돌려준다.
        for (StorageEntry e : entries) {
            if (key.equals(e.getKey())) {
                return e.getValue();
            }
        }
        return null;
    }

    /**
     * Waits until the script of the page stored a value, and returns it.
     * <p>
     * 페이지의 스크립트가 값을 저장할 때까지 기다리고 그 값을 반환한다.
     *
     * @param key the key / 키
     * @return the value / 값
     * @throws Exception if interrupted / 인터럽트되면
     */
    private String await(String key) throws Exception {
        long end = System.currentTimeMillis() + 30000;
        // 스크립트가 값을 저장할 때까지 짧게 쉬며 기다린다.
        while (session(key) == null && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Check.notNull(session(key), "the script stored " + key);
        return session(key);
    }

    /**
     * Paints the component on the EDT and waits until a pixel has a color.
     * <p>
     * 컴포넌트를 EDT 에서 그리고 화소가 어떤 색이 될 때까지 기다린다.
     *
     * @param x       x / x
     * @param y       y / y
     * @param rgb     the expected color / 기대한 색
     * @param message the message of a failure / 실패 메시지
     * @throws Exception if interrupted / 인터럽트되면
     */
    private void awaitPixel(int x, int y, int rgb, String message) throws Exception {
        long end = System.currentTimeMillis() + 30000;
        int actual = 0;
        // 문서 작업과 EDT 게시가 끝날 때까지 짧게 쉬며 그려진 화소를 확인한다.
        do {
            final BufferedImage[] image = new BufferedImage[1];
            SwingUtilities.invokeAndWait(new Runnable() {
                /**
                 * Paints into an image without a native window.
                 * <p>
                 * 네이티브 창 없이 이미지에 그린다.
                 */
                public void run() {
                    image[0] = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = image[0].createGraphics();
                    try {
                        panel.paint(g);
                    } finally {
                        g.dispose();
                    }
                }
            });
            actual = image[0].getRGB(x, y) & 0xFFFFFF;
            if (actual == rgb) {
                return;
            }
            Thread.sleep(15);
        } while (System.currentTimeMillis() < end);
        Check.equal(Integer.toHexString(rgb), Integer.toHexString(actual), message);
    }

    /**
     * The script of every page: it stores the values that the page reports and, last, <code>done</code>.
     * <p>
     * 모든 페이지의 스크립트: 페이지가 알려 주는 값을 저장하고 마지막에 <code>done</code> 을 저장한다.
     */
    private static final String REPORT = "<script>window.onerror = function (m) { sessionStorage.setItem('error', String(m)); };"
            + "function put(k, v) { sessionStorage.setItem(k, String(v)); }</script>";

    /**
     * A modern HTML5 page with inline SVG, MathML, a legacy table, a form, an iframe, plug-in elements and a video: the script sees the right
     * interfaces, the component paints the SVG with the pixels of its shapes, and the markup is returned unchanged.
     * <p>
     * 인라인 SVG, MathML, 옛 표, 폼, iframe, 플러그인 요소, 비디오가 있는 현대 HTML5 페이지: 스크립트가 올바른 인터페이스를 보고, 컴포넌트가 SVG 를 도형의
     * 화소로 그리며, 마크업이 그대로 반환된다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testModernPageWithSvgAndMathMl() throws Exception {
        String html = "<!doctype html><html><head><meta charset=\"utf-8\"><title>mix</title><style>body{margin:0}"
                + "#box{position:absolute;left:0;top:0;width:60px;height:30px;background:#00ff00}</style></head><body>"
                + "<svg id=\"s\" width=\"100\" height=\"60\" style=\"position:absolute;left:100px;top:0\">"
                + "<rect width=\"100\" height=\"60\" fill=\"#ff0000\"></rect><circle cx=\"50\" cy=\"30\" r=\"10\" fill=\"#0000ff\"></circle></svg>"
                + "<math id=\"m\" style=\"position:absolute;left:0;top:100px\"><mi>x</mi><mo>+</mo><mn>1</mn></math><div id=\"box\"></div>"
                + "<table id=\"t\" border=\"1\" cellpadding=\"4\" bgcolor=\"#ffff00\" style=\"position:absolute;left:0;top:140px\"><tr><td>a</td><td>b</td></tr></table>"
                + "<form id=\"f\" action=\"/x\"><input name=\"q\" value=\"1\"><select name=\"s\"><option>o</option></select></form>"
                + "<iframe id=\"fr\" srcdoc=\"&lt;p id=in&gt;inner&lt;/p&gt;\" style=\"position:absolute;left:200px;top:100px;width:100px;height:40px;border:0\"></iframe>"
                + "<object id=\"ob\" data=\"/missing.swf\" style=\"position:absolute;left:0;top:200px\"><span id=\"fb\">fallback text</span></object>"
                + "<video id=\"vd\" width=\"80\" height=\"40\" style=\"position:absolute;left:200px;top:200px\"></video>"
                + REPORT + "<script>window.onload = function () { var s = document.getElementById('s'), m = document.getElementById('m'), t = document.getElementById('t'),"
                + " f = document.getElementById('f'), fr = document.getElementById('fr');"
                + "put('compat', document.compatMode); put('svg', [s.namespaceURI, s.localName, Object.prototype.toString.call(s), s.querySelectorAll('circle').length, "
                + "s.querySelector('rect').namespaceURI].join('|'));"
                + "put('math', [m.namespaceURI, m.textContent, m.firstElementChild.localName].join('|'));"
                + "put('table', [t.rows.length, t.rows[0].cells.length, t.border, t.bgColor, t.cellPadding, getComputedStyle(t).backgroundColor].join('|'));"
                + "put('form', [f.elements.length, f.elements.q.value, f.elements.s.options.length].join('|'));"
                + "put('frame', fr.contentDocument.getElementById('in').textContent);"
                + "put('fallback', document.getElementById('fb').getBoundingClientRect().width > 0);"
                + "put('video', [document.getElementById('vd').getBoundingClientRect().width, document.getElementById('vd').getBoundingClientRect().height].join('x'));"
                + "put('done', '1'); };</script></body></html>";
        open("/modern", "text/html; charset=UTF-8", html);
        await("done");
        Check.isNull(session("error"), "the page raised an error: " + session("error"));
        Check.equal("CSS1Compat", session("compat"), "the HTML5 doctype gives standards mode");
        Check.equal("http://www.w3.org/2000/svg|svg|[object SVGSVGElement]|1|http://www.w3.org/2000/svg", session("svg"), "the inline SVG root has its specialized interface");
        Check.equal("http://www.w3.org/1998/Math/MathML|x+1|mi", session("math"), "inline MathML elements are in the MathML namespace");
        Check.equal("1|2|1|#ffff00|4|rgb(255, 255, 0)", session("table"), "the legacy table attributes reach the DOM and the style");
        Check.equal("2|1|1", session("form"), "the form elements");
        Check.equal("inner", session("frame"), "the srcdoc document of the iframe");
        Check.equal("true", session("fallback"), "the fallback content of an object without a usable resource is laid out");
        Check.equal("80x40", session("video"), "the video keeps its place and size");
        awaitPixel(10, 10, 0x00FF00, "the green box");
        awaitPixel(110, 10, 0xFF0000, "the red rectangle of the inline SVG");
        awaitPixel(150, 30, 0x0000FF, "the blue circle of the inline SVG");
        Check.equal(html, panel.getContent(), "getContent() returns the markup that was set");
    }

    /**
     * Checks that a viewBox base-value mutation repaints the inline SVG.
     * viewBox 기본값을 변경하면 인라인 SVG를 다시 그리는지 확인한다.
     * @throws Exception on page or EDT failure / 페이지 또는 EDT 실패 시
     */
    public void testSvgViewBoxMutationRepaints() throws Exception {
        String html = "<!doctype html><body style='margin:0'><svg id='icon' width='40' height='20' viewBox='0 0 40 20'>"
                + "<rect width='10' height='20' fill='#ff0000'/><rect x='20' width='10' height='20' fill='#0000ff'/></svg>"
                + REPORT + "<script>window.onload=function(){document.body.addEventListener('click',function(){"
                + "var svg=document.getElementById('icon');svg.viewBox.baseVal.x=20;put('view',svg.getAttribute('viewBox'));});put('done','1');};</script>";
        open("/viewbox", "text/html; charset=UTF-8", html);
        await("done");
        awaitPixel(5, 5, 0xff0000, "initial viewBox shows the red rectangle at the origin");
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Clicks the visible SVG. 보이는 SVG를 클릭한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false, MouseEvent.BUTTON1));
            }
        });
        Check.equal("20 0 40 20", await("view"), "the base rectangle setter changed the content attribute");
        awaitPixel(5, 5, 0x0000ff, "the changed viewBox moves the blue rectangle to the origin");
    }

    /**
     * Checks an SVG length against page font metrics and the inline renderer.
     * SVG 길이를 페이지 글꼴 치수와 인라인 렌더러에서 확인한다.
     * @throws Exception on page or EDT failure / 페이지 또는 EDT 실패 시
     */
    public void testSvgRootLengthChangesTheRenderedSize() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='icon' style='font-size:20px' x='2em' width='40' height='20'>"
                + "<rect width='100%' height='100%' fill='#00ff00'/></svg>" + REPORT
                + "<script>window.onload=function(){var svg=document.getElementById('icon');put('font-length',svg.x.baseVal.value);"
                + "document.body.addEventListener('click',function(){svg.width.baseVal.value=80;put('changed-width',svg.getAttribute('width'));});put('done','1');};</script>";
        open("/svg-length", "text/html; charset=UTF-8", html);
        await("done");
        Check.equal("40", await("font-length"), "relative units use the element's computed font size");
        awaitPixel(5, 5, 0x00ff00, "the initial SVG is visible");
        awaitPixel(60, 5, 0xffffff, "the initial SVG does not cover the extra width");
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Clicks the visible SVG. 보이는 SVG를 클릭한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false, MouseEvent.BUTTON1));
            }
        });
        Check.equal("80", await("changed-width"), "the SVGLength changed the width attribute");
        awaitPixel(60, 5, 0x00ff00, "the enlarged SVG paints over the extra width");
    }

    /** Checks that mutating inline foreignObject geometry repaints the embedded HTML. / 인라인 foreignObject의 기하를 바꾸면 삽입 HTML을 다시 그리는지 확인한다. */
    public void testSvgForeignObjectRepaintsEmbeddedHtml() throws Exception {
        // 글자가 배경의 검사 화소를 가리지 않도록 배치에는 남기고 색만 투명하게 한다.
        String html = "<!doctype html><body style='margin:0;background:white'><svg width='60' height='20'>"
                + "<foreignObject id='embedded' x='4' y='2' width='20' height='16'>"
                + "<div style='background:#00ff00;color:transparent;width:100%;height:100%'>hi</div></foreignObject></svg>" + REPORT
                + "<script>window.onload=function(){document.body.onclick=function(){var o=document.getElementById('embedded');"
                + "o.width.baseVal.value=50;put('new-width',o.getBBox().width);};put('done','1');};</script>";
        open("/svg-foreign-object", "text/html; charset=UTF-8", html);
        await("done");
        awaitPixel(16, 10, 0x00ff00, "initial foreignObject HTML background");
        awaitPixel(42, 10, 0xffffff, "initial foreignObject width");
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Requests the inline SVG change. / 인라인 SVG 변경을 요청한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                        16, 10, 1, false, MouseEvent.BUTTON1));
            }
        });
        Check.equal("50", await("new-width"), "getBBox observes the reflected width immediately");
        awaitPixel(42, 10, 0x00ff00, "embedded HTML grows along with the SVG region");
    }

    /** Checks that changing a filter reflection moves the painted pixels. / 필터 반영 값을 바꾸면 그려진 화소가 이동하는지 확인한다. */
    public void testSvgFilterAnimatedOffsetRepaints() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg width='60' height='20'>"
                + "<filter id='filter' filterUnits='userSpaceOnUse' x='0' y='0' width='60' height='20'>"
                + "<feOffset id='offset' dx='0'/></filter><rect width='12' height='10' fill='red' filter='url(#filter)'/></svg>" + REPORT
                + "<script>window.onload=function(){document.body.onclick=function(){var e=document.getElementById('offset');"
                + "e.dx.baseVal=20;put('dx',e.dx.animVal);};put('done','1');};</script>";
        open("/svg-filter-offset", "text/html; charset=UTF-8", html);
        await("done");
        awaitPixel(4, 4, 0xff0000, "unshifted filtered rectangle");
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Mutates the filter on the painted SVG. / 그려진 SVG의 필터를 바꾼다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                        4, 4, 1, false, MouseEvent.BUTTON1));
            }
        });
        Check.equal("20", await("dx"), "animated view exposes the new filter offset");
        awaitPixel(4, 4, 0xffffff, "the old location clears");
        awaitPixel(24, 4, 0xff0000, "filtered pixels move to the new location");
    }

    /** Compares a screen CTM with the Swing painting of an embedded SVG. / 삽입 SVG의 화면 CTM을 Swing 그림과 대조한다. */
    public void testSvgScreenMatrixIncludesHtmlTransform() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><div "
                + "style='position:absolute;left:10px;top:8px;transform:translate(7px,3px)'>"
                + "<svg width='80' height='40' viewBox='0 0 40 20'><g transform='translate(3 4)'>"
                + "<rect id='r' width='10' height='8' fill='red'/></g></svg></div>" + REPORT
                + "<script>window.onload=function(){var r=document.getElementById('r'),s=r.getScreenCTM(),l=r.getCTM();"
                + "put('mat',[l.a,l.d,l.e,l.f,s.a,s.d,s.e,s.f].join(','));};</script>";
        open("/svg-screen-matrix", "text/html; charset=UTF-8", html);
        Check.equal("2,2,6,8,2,2,23,19", await("mat"), "viewport and screen coordinate matrices");
        awaitPixel(27, 23, 0xff0000, "SVG content paints where the screen matrix places it");
    }

    /** Confirms that adding a transform through the DOM moves the actual rasterized SVG. / DOM에서 변환을 추가하면 실제 SVG 화소가 이동하는지 확인한다. */
    public void testSvgTransformListMutationRepaints() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='60' height='20'>"
                + "<rect id='r' width='12' height='10' fill='red'/></svg>" + REPORT
                + "<script>window.onload=function(){document.body.onclick=function(){var r=document.getElementById('r');"
                + "var t=document.getElementById('s').createSVGTransform();t.setTranslate(20,0);"
                + "r.transform.baseVal.appendItem(t);put('translated',r.getCTM().e);};put('ready','1');};</script>";
        open("/svg-transform-list", "text/html; charset=UTF-8", html);
        await("ready");
        awaitPixel(4, 4, 0xff0000, "untranslated SVG rectangle");
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Requests the viewport change by clicking in the image. / 이미지 안을 눌러 뷰포트 변경을 요청한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                        4, 4, 1, false, MouseEvent.BUTTON1));
            }
        });
        Check.equal("20", await("translated"), "list modification is visible to the coordinate query");
        awaitPixel(4, 4, 0xffffff, "the old location clears after the list edit");
        awaitPixel(24, 4, 0xff0000, "transformed rectangle moves in Swing");
    }

    /** Checks that changing the SVG viewport's scale and point repaints the actual Swing component. / SVG 뷰포트 배율과 점의 변경이 Swing 컴포넌트에 그려지는지 확인한다. */
    public void testSvgCurrentScaleAndTranslateRepaint() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='60' height='30' viewBox='0 0 30 15'>"
                + "<rect id='r' width='5' height='5' fill='red'/><svg id='n' x='10' y='5'/></svg>" + REPORT
                + "<script>window.onload=function(){document.body.onclick=function(){"
                + "var s=document.getElementById('s'),n=document.getElementById('n'),r=document.getElementById('r');"
                + "var p=s.currentTranslate,kind='';n.currentScale=9;try{n.currentTranslate.x=10}catch(e){kind=e.name}"
                + "s.currentScale=1.5;p.x=20;p.y=6;var m=r.getCTM();"
                + "put('zoom',[m.a,m.e,m.f,p===s.currentTranslate,s.currentScale,n.currentScale,n.currentTranslate.x,kind,"
                + "s.hasAttribute('transform')].join());};put('ready','1');};</script>";
        open("/svg-current-scale", "text/html; charset=UTF-8", html);
        await("ready");
        awaitPixel(4, 4, 0xff0000, "initial rectangle");
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Triggers the scripted viewport change. / 스크립트의 뷰포트 변경을 실행한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                        4, 4, 1, false, MouseEvent.BUTTON1));
            }
        });
        Check.equal("3,20,6,true,1.5,1,0,NoModificationAllowedError,false", await("zoom"), "viewport change affects the matrix and live point");
        awaitPixel(4, 4, 0xffffff, "the old location is cleared");
        awaitPixel(32, 12, 0xff0000, "the rectangle is larger and panned in both axes");
        awaitPixel(37, 12, 0xffffff, "the new rectangle ends at its transformed edge");
    }

    /** Confirms that selecting and clearing a named view updates geometry and Swing pixels. / 이름 있는 뷰를 선택하고 해제할 때 기하와 Swing 화소가 갱신되는지 확인한다. */
    public void testSvgNamedViewRepaints() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='60' height='30' viewBox='0 0 60 30'>"
                + "<view id='detail' viewBox='30 0 30 15' zoomAndPan='disable'/><rect id='r' x='34' y='2' width='5' height='5' fill='red'/></svg>"
                + REPORT + "<script>window.onload=function(){var s=document.getElementById('s'),r=document.getElementById('r'),v=s.currentView;"
                + "document.body.onclick=function(){location.hash=location.hash?'':'detail';};"
                + "window.onhashchange=function(){var label=location.hash?'selected':'cleared',err='';"
                + "try{v.viewBox.baseVal.x=18}catch(e){err=e.name}"
                + "put(label,[s.useCurrentView,v===s.currentView,v.viewBox.baseVal.x,v.zoomAndPan,r.getCTM().a,r.getCTM().e,"
                + "s.viewBox.baseVal.x,err].join());};put('ready','1');};</script>";
        open("/svg-named-view", "text/html; charset=UTF-8", html);
        await("ready");
        awaitPixel(36, 4, 0xff0000, "original SVG view");
        clickSvgViewPage();
        Check.equal("true,true,30,1,2,-60,0,NoModificationAllowedError", await("selected"), "named view controls read-only values and geometry");
        awaitPixel(36, 4, 0xffffff, "old SVG view clears");
        awaitPixel(11, 7, 0xff0000, "named view brings the rectangle into the magnified area");
        clickSvgViewPage();
        Check.equal("false,true,0,2,1,0,0,NoModificationAllowedError", await("cleared"), "ending the fragment restores the standard view");
        awaitPixel(36, 4, 0xff0000, "restored SVG view");
    }

    /** Dispatches the click used to switch URL views. / URL 뷰를 바꾸는 클릭을 전달한다. */
    private void clickSvgViewPage() throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Clicks the SVG page while leaving the viewport unchanged. / 뷰포트 크기를 유지한 채 SVG 페이지를 누른다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                        4, 4, 1, false, MouseEvent.BUTTON1));
            }
        });
    }

    /** Samples several SVG animation elements with controlled seeks and compares Swing pixels. / 탐색으로 여러 SVG 애니메이션 요소를 표본화하고 Swing 화소를 대조한다. */
    public void testSvgSmilSamplesRepaint() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='75' height='30'>"
                + "<rect id='r' x='0' y='0' width='10' height='10' fill='red'>"
                + "<animate attributeName='x' from='0' to='40' dur='1s' repeatCount='2' fill='freeze'/>"
                + "<set attributeName='fill' to='blue' begin='0.5s' dur='1s'/></rect>"
                + "<rect id='g' y='16' width='10' height='10' fill='green'>"
                + "<animateTransform attributeName='transform' type='translate' from='0 0' to='40 0' dur='2s' fill='freeze'/>"
                + "</rect></svg>" + REPORT + "<script>var s=document.getElementById('s');s.pauseAnimations();s.setCurrentTime(0);"
                + "window.onload=function(){var i=0,r=document.getElementById('r'),g=document.getElementById('g');"
                + "document.body.onclick=function(){i++;s.setCurrentTime(i===1?.75:i===2?1.25:2);"
                + "put('step'+i,[r.getBBox().x,r.x.baseVal.value,r.x.animVal.value,r.getAttribute('fill'),g.getCTM().e,"
                + "g.transform.animVal.getItem(0).matrix.e].join());};put('ready','1');};</script>";
        open("/svg-smil-samples", "text/html; charset=UTF-8", html);
        await("ready");
        awaitPixel(5, 5, 0xff0000, "initial SVG geometry and fill");
        clickSvgViewPage();
        Check.equal("30,0,30,red,15,15", await("step1"), "geometry queries and animated DOM values are sampled while base values are preserved");
        awaitPixel(35, 5, 0x0000ff, "the set element temporarily supplies the paint");
        awaitPixel(19, 20, 0x008000, "the transform animation has moved the green rectangle");
        clickSvgViewPage();
        Check.equal("10,0,10,red,25,25", await("step2"), "the second repeat uses its own elapsed time");
        awaitPixel(15, 5, 0x0000ff, "the discrete value is still active");
        clickSvgViewPage();
        Check.equal("40,0,40,red,40,40", await("step3"), "freeze keeps the sample at the last interval boundary");
        awaitPixel(45, 5, 0xff0000, "the discrete fill was removed after its duration");
    }

    /** Verifies that a future animation starts without user input and can be paused and sought afterwards. / 사용자 입력 없이 예약 애니메이션이 시작되고 뒤에 정지·탐색할 수 있는지 확인한다. */
    public void testSvgSmilSchedulesFrames() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='65' height='20'>"
                + "<rect id='r' width='8' height='10' fill='red'><animate attributeName='x' from='0' to='40' begin='0.5s' dur='1s' fill='freeze'/>"
                + "</rect></svg>" + REPORT + "<script>window.onload=function(){"
                + "document.body.onclick=function(){var s=document.getElementById('s'),r=document.getElementById('r');"
                + "s.pauseAnimations();s.setCurrentTime(0.75);put('paused',[r.x.animVal.value,s.getCurrentTime(),s.animationsPaused()].join());};"
                + "put('ready','1');};</script>";
        open("/svg-smil-frames", "text/html; charset=UTF-8", html);
        await("ready");
        awaitPixel(4, 4, 0xff0000, "first SVG frame before the delayed interval");
        awaitPixel(44, 4, 0xff0000, "the finite animation completed and repainted without input");
        clickSvgViewPage();
        Check.equal("10,0.75,true", await("paused"), "a paused seek updates animVal and holds time");
        awaitPixel(14, 4, 0xff0000, "the paused seek updates the frame");
    }

    /** Tests scripted start and end offsets, restart policy and seeking backward. / 스크립트 시작·종료 오프셋, 재시작 정책과 되감기를 검사한다. */
    public void testSvgSmilScriptedIntervalRepaint() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='60' height='20'>"
                + "<rect id='r' width='8' height='10' fill='red'>"
                + "<animate id='a' attributeName='x' from='0' to='40' begin='indefinite' dur='2s' restart='never' fill='freeze'/>"
                + "</rect></svg>" + REPORT + "<script>var s=document.getElementById('s');s.pauseAnimations();"
                + "window.onload=function(){var a=document.getElementById('a'),r=document.getElementById('r'),i=0;"
                + "a.beginElementAt(0.5);a.endElementAt(1.25);"
                + "document.body.onclick=function(){i++;s.setCurrentTime(i===1?1:i===2?1.5:0.75);"
                + "var start='';try{start=a.getStartTime()}catch(e){start=e.name}"
                + "if(i===1)a.beginElementAt(0.125);if(i===2)a.beginElement();"
                + "put('interval'+i,[r.x.animVal.value,start].join());};put('ready',a.getStartTime());};</script>";
        open("/svg-smil-interval", "text/html; charset=UTF-8", html);
        Check.equal("0.5", await("ready"), "the scheduled begin time is exposed before it is reached");
        awaitPixel(4, 4, 0xff0000, "before the scripted interval");
        clickSvgViewPage();
        Check.equal("10,0.5", await("interval1"), "the first scripted interval is sampled");
        awaitPixel(14, 4, 0xff0000, "the active SVG sample");
        clickSvgViewPage();
        Check.equal("15,InvalidStateError", await("interval2"), "the ended interval is frozen and restart is rejected");
        awaitPixel(20, 4, 0xff0000, "the frozen sample uses the scripted end time");
        clickSvgViewPage();
        Check.equal("5,0.5", await("interval3"), "backward seeking restores the earlier interval sample");
        awaitPixel(7, 4, 0xff0000, "the earlier SVG sample is visible");
    }

    /** Checks that SVG motion preserves the authored transform and follows the linked path's tangent. / SVG 모션이 작성자 변환을 보존하고 연결 경로의 접선을 따르는지 확인한다. */
    public void testSvgSmilMotionRepaint() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='90' height='75'>"
                + "<defs><path id='route' d='M10 10H30V40'/></defs>"
                + "<rect id='r' width='8' height='5' fill='red' transform='scale(1.5)'>"
                + "<animateMotion dur='2s' rotate='auto' fill='freeze'><mpath href='#route'/></animateMotion></rect>"
                + "<rect id='g' y='60' width='8' height='8' fill='green'>"
                + "<animate attributeName='x' values='0;5;25' keyTimes='0;0.5;1' dur='2s' fill='freeze'/></rect>"
                + "<rect id='paced' y='46' width='8' height='8' fill='black'><animate attributeName='x' values='0;10;50' calcMode='paced' dur='2s'/></rect>"
                + "<rect id='spline' y='36' width='8' height='8' fill='purple'>"
                + "<animate attributeName='x' from='0' to='40' calcMode='spline' keySplines='0.5 0 0.5 0' dur='2s'/></rect></svg>"
                + REPORT + "<script>var s=document.getElementById('s');s.pauseAnimations();s.setCurrentTime(0);"
                + "window.onload=function(){document.body.onclick=function(){s.setCurrentTime(1);var d=document,r=d.getElementById('r'),"
                + "g=d.getElementById('g'),m=r.getCTM();put('motion',[Math.round(m.a),m.b,m.e,m.f,r.transform.baseVal.length,"
                + "r.transform.baseVal.getItem(0).matrix.a,g.x.animVal.value,Math.round(d.getElementById('paced').x.animVal.value),"
                + "Math.round(d.getElementById('spline').x.animVal.value)].join());};put('ready','1');};</script>";
        open("/svg-smil-motion", "text/html; charset=UTF-8", html);
        await("ready");
        awaitPixel(18, 18, 0xff0000, "the motion begins at the referenced path origin");
        clickSvgViewPage();
        Check.equal("0,1.5,45,22.5,1,1.5,5,25,5", await("motion"), "motion, keyed values, paced lengths and splines agree with DOM geometry");
        awaitPixel(41, 28, 0xff0000, "the red rectangle is rotated into the path direction");
        awaitPixel(9, 64, 0x008000, "the green rectangle uses the middle keyed value");
        awaitPixel(29, 50, 0x000000, "the paced rectangle travels half the total distance");
        awaitPixel(9, 40, 0x800080, "the spline rectangle stays near the beginning of its range");
    }

    /** Checks repeat accumulation, by animation, and interval composition order. / 반복 누적, by 애니메이션과 시작 시각의 합성 순서를 확인한다. */
    public void testSvgSmilAccumulationAndComposition() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='95' height='72'>"
                + "<rect id='r' x='5' width='6' height='6' fill='red'>"
                + "<animate attributeName='x' from='10' to='20' dur='1s' repeatCount='2' additive='sum' accumulate='sum' fill='freeze'/></rect>"
                + "<rect id='t' x='2' y='3' width='2' height='2' fill='blue' transform='translate(3 5)'>"
                + "<animateTransform attributeName='transform' type='scale' from='2' to='3' dur='1s' repeatCount='2'"
                + " accumulate='sum' additive='sum' fill='freeze'/></rect>"
                + "<rect id='m' y='40' width='6' height='6' fill='green'>"
                + "<animateMotion path='M5 0H15' dur='1s' repeatCount='2' accumulate='sum' fill='freeze'/></rect>"
                + "<rect id='p' x='5' y='52' width='6' height='6' fill='purple'>"
                + "<animate attributeName='x' by='20' begin='1s' dur='1s' fill='freeze'/>"
                + "<animate attributeName='x' values='10;30' dur='2s' fill='freeze'/></rect>"
                + "</svg>" + REPORT + "<script>var s=document.getElementById('s'),step=0;s.pauseAnimations();"
                + "s.setCurrentTime(1.5);function read(){var r=document.getElementById('r'),t=document.getElementById('t').getCTM(),"
                + "m=document.getElementById('m').getCTM(),p=document.getElementById('p');return "
                + "[r.x.animVal.value,r.x.baseVal.value,t.a,t.e,m.e,p.x.animVal.value].join();}"
                + "window.onload=function(){put('active',read());document.body.onclick=function(){"
                + "s.setCurrentTime(step++===0?2:1);put('sample'+step,read());};};</script>";
        open("/svg-smil-accumulate", "text/html; charset=UTF-8", html);
        Check.equal("40,5,5.5,3,25,35", await("active"), "partial repeat adds the preceding end value and the authored base");
        awaitPixel(42, 3, 0xff0000, "the additive numeric sample moves painted geometry");
        awaitPixel(27, 43, 0x008000, "the accumulated motion endpoint offsets the next repeat");
        awaitPixel(37, 55, 0x800080, "the later start is applied after an earlier start declared later");
        clickSvgViewPage();
        Check.equal("45,5,6,3,30,50", await("sample1"), "the final frozen sample counts only the preceding iterations");
        awaitPixel(48, 3, 0xff0000, "the final accumulated value remains painted");
        clickSvgViewPage();
        Check.equal("35,5,5,3,20,20", await("sample2"), "at a repeat boundary the new sample uses its initial value");
    }

    /** Checks path operands, point lists, and motion keys without explicit keyPoints. / 경로 피연산자, 점 목록과 keyPoints를 생략한 모션 키를 확인한다. */
    public void testSvgSmilPathAndImplicitKeys() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='130' height='88'>"
                + "<path id='outline' d='M0 0H8V8H0Z' fill='red'>"
                + "<animate attributeName='d' values='M0 0H8V8H0Z;M60 0H68V8H60z' dur='2s'/></path>"
                + "<polygon id='p' points='0,14 8,14 4,22' fill='blue'>"
                + "<animate attributeName='points' from='0,14 8,14 4,22' to='60,14 68,14 64,22' dur='2s'/></polygon>"
                + "<rect id='l' width='5' height='5' y='30' fill='green'>"
                + "<animate attributeName='x' from='0px' to='1in' dur='2s'/></rect>"
                + "<rect id='m' width='5' height='5' y='43' fill='purple'>"
                + "<animateMotion path='M0 0H10H110' calcMode='linear' keyTimes='0;0.25;1' dur='2s'/></rect>"
                + "<rect id='d' width='5' height='5' y='56' fill='black'>"
                + "<animateMotion values='0,0;10,0;110,0' calcMode='discrete' dur='2s'/></rect></svg>"
                + REPORT + "<script>var s=document.getElementById('s');s.pauseAnimations();s.setCurrentTime(0);"
                + "window.onload=function(){put('ready','1');document.body.onclick=function(){s.setCurrentTime(1);"
                + "function by(id){return document.getElementById(id);}"
                + "put('sample',[by('outline').getBBox().x,by('p').getBBox().x,by('l').x.animVal.value,"
                + "Math.round(by('m').getCTM().e),by('d').getCTM().e].join());};};</script>";
        open("/svg-smil-path-keys", "text/html; charset=UTF-8", html);
        await("ready");
        clickSvgViewPage();
        Check.equal("30,30,48,43,10", await("sample"), "the coordinate queries use matching path operands and authored motion keys");
        awaitPixel(33, 3, 0xff0000, "interpolated SVG path operands move the painted shape");
        awaitPixel(34, 16, 0x0000ff, "matching polygon coordinates are interpolated as pairs");
        awaitPixel(50, 32, 0x008000, "absolute lengths are converted to shared user units");
        awaitPixel(45, 45, 0x800080, "linear key time is assigned to the authored short segment");
        awaitPixel(12, 58, 0x000000, "discrete motion holds the selected authored position");
    }

    /** Checks viewport-relative SVG interpolation and a zero-duration motion jump. / 뷰포트 상대 SVG 보간과 시간 없는 모션 경로 점프를 확인한다. */
    public void testSvgSmilViewportLengthsAndMotionJump() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' viewBox='0 0 100 60' width='100' height='60'>"
                + "<rect id='r' y='0' width='8' height='7' fill='red'>"
                + "<animate attributeName='x' from='10%' to='20px' dur='2s'/>"
                + "<animate attributeName='y' from='1em' to='50%' dur='2s'/></rect>"
                + "<rect id='m' y='40' width='6' height='6' fill='green'>"
                + "<animateMotion path='M0 0H10M40 0H50' dur='2s'/></rect></svg>"
                + REPORT + "<script>var s=document.getElementById('s');s.pauseAnimations();s.setCurrentTime(0);"
                + "window.onload=function(){put('ready','1');document.body.onclick=function(){s.setCurrentTime(1);"
                + "var r=document.getElementById('r'),m=document.getElementById('m');"
                + "put('sample',[r.x.animVal.value,r.y.animVal.value,m.getCTM().e].join());};};</script>";
        open("/svg-smil-viewport-jump", "text/html; charset=UTF-8", html);
        await("ready");
        awaitPixel(12, 18, 0xff0000, "the initial em-based position uses the SVG font context");
        clickSvgViewPage();
        Check.equal("15,23,40", await("sample"), "mixed viewport and font units and the motion jump share the time sample");
        awaitPixel(17, 26, 0xff0000, "separate viewport axes produce the interpolated red rectangle position");
        awaitPixel(43, 42, 0x008000, "the path jumps to the start of the next subpath");
    }

    /** Checks handler attributes, duration bounds, and access-key activation on a real Swing page. / 실제 Swing 페이지의 핸들러 속성·지속 시간 상하한 및 접근 키 시작을 확인한다. */
    public void testSvgSmilBoundsHandlersAndAccessKey() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='100' height='50'>"
                + "<rect id='r' x='2' width='7' height='8' fill='red'>"
                + "<animate id='a' attributeName='x' from='10' to='30' dur='1s' min='2s'"
                + " onbegin=\"sessionStorage.setItem('begin',event.type)\"/></rect>"
                + "<rect id='b' x='5' y='15' width='7' height='8' fill='blue'>"
                + "<animate attributeName='x' from='10' to='30' dur='1s' max='0.5s' fill='freeze'/></rect>"
                + "<rect id='c' x='5' y='30' width='7' height='8' fill='green'>"
                + "<set id='key' begin='accessKey(k)' attributeName='x' to='40' dur='1s' fill='freeze'/></rect>"
                + "</svg>" + REPORT + "<script>var step=0;var s=document.getElementById('s');s.pauseAnimations();s.setCurrentTime(0);"
                + "window.onload=function(){var a=document.getElementById('a'),k=document.getElementById('key');"
                + "a.onend=function(e){put('end',e.type+':'+s.getCurrentTime());};k.onbegin=function(e){put('access',e.isTrusted);};"
                + "document.dispatchEvent(new KeyboardEvent('keydown',{key:'k',bubbles:true}));"
                + "document.body.onclick=function(){s.setCurrentTime(step++===0?1.5:2);var d=document;"
                + "put('sample'+step,[d.getElementById('r').x.animVal.value,d.getElementById('b').x.animVal.value,"
                + "d.getElementById('c').x.animVal.value].join());};put('ready','1');};</script>";
        open("/svg-smil-bounds-handlers", "text/html; charset=UTF-8", html);
        await("ready");
        Check.equal("beginEvent", await("begin"), "the SVG onbegin content attribute receives the trusted time event");
        clickSvgViewPage();
        Check.equal("2,20,5", await("sample1"), "min holds the interval without repeating its effect and max freezes the shortened sample");
        awaitPixel(21, 19, 0x0000ff, "a frozen value uses progress at the maximum duration");
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Sends a normal key press from the component's Swing listener. / 컴포넌트 Swing 리스너에 일반 키 누름을 전달한다. */
            public void run() {
                KeyEvent event = new KeyEvent(panel, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_K, 'k');
                for (KeyListener listener : panel.getKeyListeners()) { // 포커스 창 없이 평소 키 입력 경로를 실행한다.
                    listener.keyPressed(event);
                }
            }
        });
        Check.equal("true", await("access"), "only the trusted key starts the access-key timed animation");
        awaitPixel(42, 33, 0x008000, "the access-key interval paints the new position");
        clickSvgViewPage();
        Check.equal("2,20,40", await("sample2"), "the timed access key remains active across the seek");
        Check.equal("endEvent:2", await("end"), "the IDL onend handler fires at the active minimum duration");
    }

    /** Checks trusted SVG TimeEvents at the beginning, repeat and end of an interval. / 구간의 시작·반복·종료에 신뢰된 SVG TimeEvent가 오는지 확인한다. */
    public void testSvgSmilTimeEvents() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='60' height='20'>"
                + "<rect width='8' height='10' fill='red'><animate id='a' attributeName='x' from='0' to='20' begin='0.25s' dur='0.5s' repeatCount='2'/>"
                + "</rect></svg>" + REPORT + "<script>var s=document.getElementById('s');s.pauseAnimations();"
                + "window.onload=function(){var a=document.getElementById('a'),i=0,events=[];"
                + "var e=document.createEvent('TimeEvent');e.initTimeEvent('sample',null,7);"
                + "put('custom',[e instanceof TimeEvent,e.detail,e.bubbles,e.cancelable].join());"
                + "function report(e){events.push([e.type,e.detail,e.isTrusted,e.bubbles,e.cancelable,e instanceof TimeEvent].join(':'));"
                + "put('events'+events.length,events.join(','));}"
                + "a.addEventListener('beginEvent',report);a.addEventListener('repeatEvent',report);a.addEventListener('endEvent',report);"
                + "document.body.onclick=function(){s.setCurrentTime([0.3,0.8,1.3][i++]);};put('ready','1');};</script>";
        open("/svg-smil-events", "text/html; charset=UTF-8", html);
        await("ready");
        Check.equal("true,7,false,false", await("custom"), "legacy TimeEvent initializer and prototype");
        clickSvgViewPage();
        Check.equal("beginEvent:0:true:false:false:true", await("events1"), "active begin event");
        clickSvgViewPage();
        Check.equal("beginEvent:0:true:false:false:true,repeatEvent:1:true:false:false:true", await("events2"), "first repeat detail");
        clickSvgViewPage();
        Check.equal("beginEvent:0:true:false:false:true,repeatEvent:1:true:false:false:true,endEvent:0:true:false:false:true",
                await("events3"), "finite interval ends without another repeat");
    }

    /** Checks an event-based start followed by a synchronized interval dependency. / 이벤트 기준 시작과 뒤따르는 동기 기준 구간 의존을 확인한다. */
    public void testSvgSmilEventAndSyncbase() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='60' height='32'>"
                + "<rect id='red' width='8' height='10' fill='red'><animate id='a' attributeName='x' from='0' to='20' "
                + "begin='trigger.click+0.25s' dur='0.5s' fill='freeze'/></rect>"
                + "<rect id='blue' width='8' height='10' y='16' fill='blue'><animate id='b' attributeName='x' from='0' to='20' "
                + "begin='a.end+0.125s' dur='0.5s' fill='freeze'/></rect></svg><button id='trigger' style='position:absolute;top:100px'>start</button>"
                + REPORT + "<script>var s=document.getElementById('s');s.pauseAnimations();"
                + "window.onload=function(){var d=document,a=d.getElementById('a'),b=d.getElementById('b'),button=d.getElementById('trigger'),i=0;"
                + "a.addEventListener('endEvent',()=>setTimeout(()=>put('sync',b.getStartTime()),0));"
                + "document.body.onclick=function(e){if(e.target===button)return;i++;if(i===1)button.click();"
                + "s.setCurrentTime([0.375,0.8,1][i-1]);put('link'+i,[d.getElementById('red').x.animVal.value,"
                + "d.getElementById('blue').x.animVal.value].join());};put('ready','1');};</script>";
        open("/svg-smil-syncbase", "text/html; charset=UTF-8", html);
        await("ready");
        clickSvgViewPage();
        Check.equal("5,0", await("link1"), "the button event starts the first animation after its offset");
        awaitPixel(9, 4, 0xff0000, "the event-based sample is visible");
        clickSvgViewPage();
        Check.equal("20,0", await("link2"), "the dependent interval waits for the synchronized end offset");
        Check.equal("0.875", await("sync"), "syncbase uses the exact endpoint rather than the event delivery time");
        clickSvgViewPage();
        Check.equal("20,5", await("link3"), "the dependent interval is sampled relative to the endpoint");
        awaitPixel(9, 20, 0x0000ff, "the dependent SVG sample repaints");
    }

    /** Confirms that assigning a native marker angle changes its painted orientation. / 네이티브 마커 각도를 지정하면 그리기 방향이 바뀌는지 확인한다. */
    public void testSvgMarkerAngleRepaints() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg id='s' width='48' height='40'>"
                + "<defs><marker id='m' markerUnits='userSpaceOnUse' markerWidth='10' markerHeight='10' "
                + "viewBox='0 0 10 10'><rect x='1' y='1' width='6' height='3' fill='red'/></marker></defs>"
                + "<path d='M10 20 L20 20' fill='none' stroke='blue' marker-end='url(#m)'/></svg>" + REPORT
                + "<script>window.onload=function(){document.body.onclick=function(){var m=document.getElementById('m');"
                + "var a=document.getElementById('s').createSVGAngle();a.value=90;m.setOrientToAngle(a);"
                + "put('orientation',m.orientAngle.animVal.value);};put('ready','1');};</script>";
        open("/svg-marker-orient", "text/html; charset=UTF-8", html);
        await("ready");
        awaitPixel(23, 22, 0xff0000, "initial marker extends right");
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Clicks to change marker orientation. / 마커 방향을 변경하도록 클릭한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                        23, 22, 1, false, MouseEvent.BUTTON1));
            }
        });
        Check.equal("90", await("orientation"), "reflected angle");
        awaitPixel(18, 23, 0xff0000, "rotated marker extends down");
        awaitPixel(23, 22, 0xffffff, "the old marker orientation clears");
    }

    /** Checks that editing the live point list changes painted SVG geometry. / 실시간 점 목록을 편집하면 SVG의 그려진 기하가 바뀌는지 확인한다. */
    public void testSvgPointListRepaints() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><svg width='60' height='24'>"
                + "<polygon id='p' points='0,0 15,0 15,15 0,15' fill='blue'/></svg>" + REPORT
                + "<script>window.onload=function(){document.body.onclick=function(){var p=document.getElementById('p');"
                + "p.points[1].x=34;p.points[2].x=34;put('extent',p.getBBox().width);};put('ready','1');};</script>";
        open("/svg-points", "text/html; charset=UTF-8", html);
        await("ready");
        awaitPixel(7, 7, 0x0000ff, "initial polygon");
        awaitPixel(28, 7, 0xffffff, "initial polygon does not extend to the target point");
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Clicks the polygon to edit its control points. / 다각형을 눌러 제어점을 편집한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                        7, 7, 1, false, MouseEvent.BUTTON1));
            }
        });
        Check.equal("34", await("extent"), "the renderer uses the new point positions");
        awaitPixel(28, 7, 0x0000ff, "the polygon repaints at its new width");
    }

    /** Checks that an inline SVG's own CSS transform is applied once by its layout box. / 인라인 SVG의 자체 CSS 변환을 레이아웃 상자가 한 번만 적용하는지 확인한다. */
    public void testSvgRootCssTransformAppliesOnce() throws Exception {
        String html = "<!doctype html><body style='margin:0;background:white'><div style='transform:translateX(5px)'>"
                + "<svg width='100' height='24' transform='translate(50 0)' style='transform:translateX(20px)'>"
                + "<rect id='r' width='10' height='10' fill='red'/></svg></div>" + REPORT
                + "<script>window.onload=function(){put('origin',document.getElementById('r').getScreenCTM().e);};</script>";
        open("/svg-root-css", "text/html; charset=UTF-8", html);
        Check.equal("25", await("origin"), "screen coordinates count the own CSS transform and the host ancestor once each");
        awaitPixel(29, 5, 0xff0000, "the shape is painted at its CSS origin");
        awaitPixel(49, 5, 0xffffff, "there is no duplicate translation in the SVG rasterizer");
        awaitPixel(79, 5, 0xffffff, "the presentation transform does not override the CSS property");
    }

    /** Checks that the outer SVG viewport reports its live CSS content size. / 바깥 SVG 뷰포트가 실제 CSS 콘텐츠 치수를 반환하는지 확인한다. */
    public void testSvgViewportReadsHostLayout() throws Exception {
        String html = "<!doctype html><body style='margin:0'><svg id='s' width='2' height='3' style='width:70px;height:32px;margin-left:9px'>"
                + "<rect width='20' height='15' fill='green'/></svg>" + REPORT
                + "<script>window.onload=function(){var v=document.getElementById('s').viewport;put('size',[v.x,v.width,v.height].join('|'));};</script>";
        open("/svg-viewport", "text/html; charset=UTF-8", html);
        Check.equal("9|70|32", await("size"), "the viewport uses CSS layout rather than its intrinsic attributes");
    }

    /**
     * Checks SVG element style, data, focus and event handling on a published page.
     * 게시된 페이지에서 SVG 요소의 스타일, 데이터, 포커스와 이벤트를 확인한다.
     * @throws Exception on page or EDT failure / 페이지 또는 EDT 실패 시
     */
    public void testSvgElementMixins() throws Exception {
        String html = "<!doctype html><body style='margin:0'><svg width='40' height='20'>"
                + "<rect id='r' width='40' height='20' fill='currentColor' color='#ff0000'/></svg>"
                + REPORT + "<script>window.onload=function(){var rect=document.getElementById('r');"
                + "rect.tabIndex=2;rect.focus();put('focused',document.activeElement===rect);rect.blur();"
                + "rect.onclick=function(){rect.dataset.colour='blue';rect.style.color='#0000ff';};"
                + "rect.dispatchEvent(new Event('click'));put('svg-mixins',[rect.getAttribute('tabindex'),rect.getAttribute('data-colour'),"
                + "!!rect.style.getPropertyValue('color'),document.activeElement!==rect].join('|'));put('done','1');};</script>";
        open("/svg-mixins", "text/html; charset=UTF-8", html);
        await("done");
        Check.equal("true", await("focused"), "an SVG with tabindex can receive focus");
        Check.equal("2|blue|true|true", await("svg-mixins"), "SVG style, dataset, event handler and blur are connected");
        awaitPixel(5, 5, 0x0000ff, "the SVG element's inline style is painted");
    }

    /**
     * Checks the MathML interface and a rendered mutation triggered by a real Swing click.
     * MathML 인터페이스와 Swing 클릭으로 일어난 변경의 화면 결과를 확인한다.
     * @throws Exception if loading, painting or dispatching fails / 로딩·그리기·전달 도중 실패하면
     */
    public void testMathElementEventsAndDynamicGeometry() throws Exception {
        String html = "<!doctype html><body style='margin:0'>"
                + "<math style='position:absolute;left:2px;top:2px'><mspace id='gap' width='20px' height='18px'"
                + " mathbackground='#ff0000' data-state='old'/></math>" + REPORT
                + "<script>window.onload=function(){var e=document.getElementById('gap'), m=document.createElementNS(e.namespaceURI,'mi');"
                + "put('math-interface',[typeof MathMLElement,Object.prototype.toString.call(e),e instanceof Element,e instanceof HTMLElement].join('|'));"
                + "if(typeof MathMLElement!=='function')return;"
                + "e.tabIndex=3;e.focus();put('math-mixins',[e instanceof MathMLElement,m instanceof MathMLElement,e.dataset.state,"
                + "e.getAttribute('tabindex'),document.activeElement===e].join('|'));e.blur();"
                + "e.onclick=function(){e.dataset.state='new';e.style.backgroundColor='#0000ff';e.setAttribute('width','55px');"
                + "put('math-click',[e.getAttribute('data-state'),e.getAttribute('width')].join('|'));};"
                + "put('math-ready',1);};</script>";
        open("/math-dom", "text/html; charset=UTF-8", html);
        Check.equal("function|[object MathMLElement]|true|false", await("math-interface"), "MathML has its own Element interface");
        Check.equal("true|true|old|3|true", await("math-mixins"), "parsed and created elements expose the mixins");
        await("math-ready");
        awaitPixel(8, 8, 0xff0000, "the initial red space is published");
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Dispatches a click inside the original box. 원래 상자 안에 클릭을 전달한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 8, 8, 1, false, MouseEvent.BUTTON1));
            }
        });
        Check.equal("new|55px", await("math-click"), "the MathML event handler updated the element");
        awaitPixel(42, 8, 0x0000ff, "the changed style and width are painted beyond the original box");
        Check.isNull(session("error"), "the MathML handlers finish without errors");
        Check.equal(html, panel.getContent(), "getContent retains the received markup");
    }

    /**
     * A page in quirks mode (no DOCTYPE) with the obsolete elements and attributes: body colours, <code>center</code>, <code>font</code>, a table
     * of full width and an image that cannot be loaded (its alt text is shown).
     * <p>
     * 호환 모드(DOCTYPE 없음)의 페이지와 폐기된 요소, 속성: body 색, <code>center</code>, <code>font</code>, 전체 너비의 표, 읽을 수 없는 이미지(alt 텍스트를 보임).
     *
     * @throws Exception on failure / 실패 시
     */
    public void testQuirksPageWithObsoleteElements() throws Exception {
        String html = "<html><head><title>old</title></head><body bgcolor=\"#0000ff\" text=\"#ffffff\" link=\"#00ff00\">"
                + "<center id=\"c\"><font id=\"fo\" color=\"red\" size=\"5\">hello</font></center>"
                + "<table id=\"t\" width=\"100%\"><tr><td id=\"td\" align=\"right\">x</td></tr></table>"
                + "<img id=\"im\" src=\"/none.png\" alt=\"gone\" width=\"40\" height=\"20\">"
                + REPORT + "<script>window.onload = function () { var fo = document.getElementById('fo'), td = document.getElementById('td');"
                + "put('compat', document.compatMode);"
                + "put('body', [document.body.bgColor, document.fgColor, document.linkColor, getComputedStyle(document.body).backgroundColor].join('|'));"
                + "put('font', [getComputedStyle(fo).color, getComputedStyle(fo).fontSize].join('|'));"
                + "put('center', getComputedStyle(document.getElementById('c')).textAlign);"
                + "put('cell', getComputedStyle(td).textAlign);"
                + "put('width', document.getElementById('t').getBoundingClientRect().width);"
                + "put('done', '1'); };</script></body></html>";
        open("/quirks", "text/html; charset=UTF-8", html);
        await("done");
        Check.isNull(session("error"), "the page raised an error: " + session("error"));
        Check.equal("BackCompat", session("compat"), "a page without DOCTYPE is in quirks mode");
        Check.equal("#0000ff|#ffffff|#00ff00|rgb(0, 0, 255)", session("body"), "the body colour attributes and the colour attributes of the document");
        Check.equal("rgb(255, 0, 0)|24px", session("font"), "font color and size 5");
        Check.equal("center", session("center"), "center aligns its text");
        Check.equal("right", session("cell"), "the align attribute of a cell");
        Check.equal("384", session("width"), "a table of width 100 percent fills the viewport inside the 8 pixel margins of the body");
        awaitPixel(390, 290, 0x0000FF, "the bgcolor of the body paints the canvas");
        Check.equal(html, panel.getContent(), "getContent() returns the markup that was set");
    }

    /**
     * XHTML with an SVG: the namespaces, the content type and the painted shape.
     * <p>
     * SVG 가 있는 XHTML: 네임스페이스, 콘텐츠 종류, 그려진 도형.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testXhtmlWithSvg() throws Exception {
        String xhtml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>x</title>"
                + "<script type=\"text/javascript\"><![CDATA[window.onload = function () { sessionStorage.setItem('xhtml', [document.contentType, "
                + "document.documentElement.namespaceURI, document.documentElement.localName, document.getElementsByTagName('svg')[0].namespaceURI, "
                + "document.compatMode].join('|')); sessionStorage.setItem('done', '1'); };]]></script></head>"
                + "<body style=\"margin:0\"><svg xmlns=\"http://www.w3.org/2000/svg\" width=\"40\" height=\"40\"><rect width=\"40\" height=\"40\" fill=\"#00ff00\"/></svg></body></html>";
        open("/xhtml", "application/xhtml+xml; charset=UTF-8", xhtml);
        await("done");
        Check.equal("application/xhtml+xml|http://www.w3.org/1999/xhtml|html|http://www.w3.org/2000/svg|CSS1Compat", session("xhtml"),
                "the XHTML document and its SVG");
        // 페이지 스크립트의 저장소 기록은 Swing에 문서가 게시되기 전에도 읽을 수 있다.
        awaitPixel(10, 10, 0x00FF00, "the SVG rectangle in the XHTML document");
        Check.equal(xhtml, panel.getContent(), "getContent() returns the XHTML source");
    }

    /**
     * The document modes of the old DOCTYPEs: HTML 2.0 and 3.2 and the transitional types without a system identifier are quirks, the
     * transitional types with a system identifier are limited quirks (standards for the script), the strict types are standards.
     * <p>
     * 옛 DOCTYPE 의 문서 모드: HTML 2.0, 3.2 와 시스템 식별자 없는 transitional 은 호환, 시스템 식별자가 있는 transitional 은 제한 호환(스크립트에는 표준), strict 는
     * 표준이다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testOldDoctypeModes() throws Exception {
        String[][] cases = {
            { "<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 3.2 Final//EN\">", "BackCompat" },
            { "<!DOCTYPE HTML PUBLIC \"-//IETF//DTD HTML 2.0//EN\">", "BackCompat" },
            { "<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 4.01 Transitional//EN\">", "BackCompat" },
            { "<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 4.01 Transitional//EN\" \"http://www.w3.org/TR/html4/loose.dtd\">", "CSS1Compat" },
            { "<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 4.01//EN\" \"http://www.w3.org/TR/html4/strict.dtd\">", "CSS1Compat" },
            { "<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.0 Transitional//EN\" \"http://www.w3.org/TR/xhtml1/DTD/xhtml1-transitional.dtd\">", "CSS1Compat" },
            { "<!DOCTYPE html>", "CSS1Compat" },
            { "", "BackCompat" } };
        // 종류마다 페이지를 새로 설정하고 스크립트가 보고하는 compatMode 를 확인한다.
        for (int i = 0; i < cases.length; i++) {
            open("/mode" + i, "text/html; charset=UTF-8", cases[i][0] + "<html><body><script>sessionStorage.setItem('mode" + i + "', document.compatMode);</script></body></html>");
            Check.equal(cases[i][1], await("mode" + i), "the document mode of " + cases[i][0]);
        }
    }

    /**
     * A frameset with two frames and <code>noframes</code>: both documents load into their own browsing contexts, the script of the frameset
     * reads them, the pixels of both are painted and the <code>noframes</code> content is not shown.
     * <p>
     * 프레임 둘과 <code>noframes</code> 가 있는 frameset: 두 문서가 각자의 브라우징 문맥에 읽히고, frameset 의 스크립트가 그것을 읽으며, 둘의 화소가 그려지고
     * <code>noframes</code> 내용은 보이지 않는다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testFrameset() throws Exception {
        panel.setPage(server.url("/frames"));
        Check.equal("2:left:right:2", await("fs"), "the frames of the frameset and their documents");
        awaitPixel(20, 150, 0xFF0000, "the left frame");
        awaitPixel(380, 150, 0x0000FF, "the right frame");
    }

    /**
     * The plug-in elements <code>applet</code> and <code>embed</code> do not run anything: the fallback content of the applet is laid out
     * and the embed keeps its size.
     * <p>
     * 플러그인 요소 <code>applet</code> 과 <code>embed</code> 는 아무것도 실행하지 않는다: applet 의 대체 내용은 배치되고 embed 는 크기를 유지한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testPluginElementsShowFallback() throws Exception {
        String html = "<!doctype html><body style=\"margin:0\"><applet id=\"ap\" code=\"X.class\" width=\"100\" height=\"30\"><span id=\"af\">applet fallback</span></applet>"
                + "<embed id=\"em\" src=\"/x.swf\" type=\"application/x-shockwave-flash\" width=\"50\" height=\"20\" style=\"position:absolute;left:0;top:100px\">"
                + "<object id=\"ob\" data=\"/x.bin\" style=\"position:absolute;left:0;top:140px;width:50px;height:20px\"><param name=\"p\" value=\"1\"></object>"
                + REPORT + "<script>window.onload = function () { put('applet', document.getElementById('af').getBoundingClientRect().width > 0); "
                + "var r = document.getElementById('em').getBoundingClientRect(); put('embed', r.width + 'x' + r.height); put('done', '1'); };</script></body>";
        open("/plugins", "text/html; charset=UTF-8", html);
        await("done");
        Check.isNull(session("error"), "the page raised an error: " + session("error"));
        Check.equal("true", session("applet"), "the fallback content of the applet");
        Check.equal("50x20", session("embed"), "the embed keeps its size");
        awaitPixel(25, 102, 0xF4F4F4, "the embed shows the notice of an unsupported plug-in");
        awaitPixel(25, 142, 0xF4F4F4, "an object without fallback content shows the notice of an unsupported plug-in");
    }

    /** Encodes a solid test image with the given natural dimensions. / 지정한 고유 치수로 단색 시험 이미지를 인코딩한다.
     * @param width natural image width / 이미지 고유 너비
     * @param height natural image height / 이미지 고유 높이
     * @param rgb sample color / 화소 색
     * @return the image response / 이미지 응답
     * @throws IOException if PNG encoding fails / PNG 인코딩에 실패하면 */
    private static TestHttpServer.Response objectBitmap(int width, int height, int rgb) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D painter = image.createGraphics();
        try {
            painter.setColor(new java.awt.Color(rgb));
            painter.fillRect(0, 0, width, height);
        } finally {
            painter.dispose();
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Check.isTrue(ImageIO.write(image, "png", bytes), "PNG test writer is available");
        return new TestHttpServer.Response(200).bytes("image/png", bytes.toByteArray()).header("Cache-Control", "no-store");
    }

    /** Checks pending fallback, intrinsic dimensions and CSS-sized flex and grid items with JavaScript disabled.
     * <p>JavaScript를 끈 상태에서 대기 중인 대체 콘텐츠, 고유 치수 및 CSS 크기의 플렉스·그리드 항목을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectImagesAndFallbackWithoutJavaScript() throws Exception {
        final CountDownLatch naturalRequested = new CountDownLatch(1);
        final CountDownLatch sendImage = new CountDownLatch(1);
        final TestHttpServer.Response natural = objectBitmap(25, 12, 0x00ff00);
        server.route("/natural.png", new TestHttpServer.Handler() {
            /** Sends the natural-size image after the pending fallback is checked. / 대기 중 대체 내용 확인 후 고유 크기의 이미지를 보낸다.
             * @param request received request / 받은 요청
             * @return delayed image / 지연된 이미지
             * @throws Exception if interrupted / 인터럽트 시 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                naturalRequested.countDown();
                sendImage.await(20, TimeUnit.SECONDS);
                return natural;
            }
        });
        server.routeFixed("/styled.png", objectBitmap(8, 4, 0xff0000));
        server.routeFixed("/broken-object", new TestHttpServer.Response(404).text("text/plain", "missing"));
        panel.setJavascriptEnabled(false);
        String html = "<!doctype html><body style='margin:0;background:white'>"
                + "<style>.fallback{display:block;width:70px;height:25px;background:#ffff00}</style>"
                + "<object data='natural.png' style='position:absolute;left:10px;top:10px'><span class='fallback'></span></object>"
                + "<div style='display:flex;position:absolute;left:100px;top:10px'>"
                + "<object data='/styled.png' type='image/png' typemustmatch width='60' height='20' style='width:45px'>"
                + "<span class='fallback'></span></object></div>"
                + "<div style='display:grid;position:absolute;left:160px;top:10px'>"
                + "<object data='/styled.png' style='width:32px;height:16px'><span class='fallback'></span></object></div>"
                + "<object data='/broken-object' style='position:absolute;left:10px;top:65px'><span class='fallback'></span></object>"
                + "<object data='/hidden-object' style='display:none'><span class='fallback'></span></object>";
        try {
            open("/object-images", "text/html", html);
            Check.isTrue(naturalRequested.await(10, TimeUnit.SECONDS), "natural image request started");
            awaitPixel(50, 15, 0xffff00, "fallback is visible while the bitmap is held back");
            Check.equal(1, server.count("/natural.png"), "one request for the pending relative source");
            sendImage.countDown();
            awaitPixel(34, 21, 0x00ff00, "last pixel at the intrinsic width and height");
            awaitPixel(35, 21, 0xffffff, "outside the intrinsic width and no painted fallback");
            awaitPixel(34, 22, 0xffffff, "outside the intrinsic height");
            awaitPixel(144, 29, 0xff0000, "CSS width and HTML height size the flex item bitmap");
            awaitPixel(145, 29, 0xffffff, "author CSS wins over the HTML width hint");
            awaitPixel(191, 25, 0xff0000, "grid item displays the bitmap in its authored size");
            awaitPixel(192, 25, 0xffffff, "outside grid item bitmap");
            awaitPixel(50, 70, 0xffff00, "HTTP failure leaves fallback visible");
            Check.equal(1, server.count("/natural.png"), "repaint and relayout keep the document's decoded image");
            Check.equal(1, server.count("/broken-object"), "failed object request finishes once");
            Check.equal(0, server.count("/hidden-object"), "unrendered object makes no request");
            Check.equal(html, panel.getContent(), "the original fallback markup remains in page source");
        } finally {
            sendImage.countDown();
        }
    }

    /** Checks that a superseded object download cannot replace the current picture or fallback.
     * <p>이전 object 다운로드가 현재 그림이나 대체 콘텐츠를 덮어쓸 수 없는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testObjectDataAndTypeChangeDuringDownload() throws Exception {
        final CountDownLatch firstRequested = new CountDownLatch(1);
        final CountDownLatch sendFirst = new CountDownLatch(1);
        final CountDownLatch newRequests = new CountDownLatch(2);
        final TestHttpServer.Response first = objectBitmap(15, 15, 0xff0000);
        server.route("/old-object", new TestHttpServer.Handler() {
            /** Waits until the DOM is changed before returning the first picture. / DOM 변경 뒤에 첫 그림을 반환한다.
             * @param request received request / 받은 요청
             * @return original picture / 원래 그림
             * @throws Exception if interrupted / 인터럽트 시 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) throws Exception {
                firstRequested.countDown();
                sendFirst.await(20, TimeUnit.SECONDS);
                return first;
            }
        });
        final TestHttpServer.Response next = objectBitmap(15, 15, 0x0000ff);
        server.route("/new-object", new TestHttpServer.Handler() {
            /** Records each reevaluation of the second picture. / 두 번째 그림을 다시 판정할 때마다 기록한다.
             * @param request received request / 받은 요청
             * @return second picture / 두 번째 그림 */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                newRequests.countDown();
                return next;
            }
        });
        String html = "<!doctype html><body style='margin:0;background:white'>"
                + "<object id='picture' data='/old-object' style='position:absolute;left:10px;top:10px'>"
                + "<span id='original' style='display:block;width:45px;height:20px;background:#ffff00'></span></object>"
                + "<div id='button' style='position:absolute;left:100px;top:10px;width:25px;height:15px;background:#00ff00'></div>"
                + REPORT + "<script>var pic=document.getElementById('picture'), stage=0;"
                + "document.getElementById('button').onclick=function(){stage++;"
                + "if(stage===1)pic.setAttribute('data','/new-object');"
                + "if(stage===2){pic.setAttribute('type','image/gif');pic.setAttribute('typemustmatch','');}"
                + "if(stage===3)pic.remove();put('object-stage-'+stage, !!document.getElementById('original'));};</script>";
        try {
            open("/changing-object", "text/html", html);
            Check.isTrue(firstRequested.await(10, TimeUnit.SECONDS), "original request started");
            awaitPixel(106, 15, 0x00ff00, "click target was published");
            awaitPixel(15, 15, 0xffff00, "initial fallback is visible");
            clickObjectControl();
            Check.equal("true", await("object-stage-1"), "changing data keeps the original fallback node");
            awaitPixel(15, 15, 0x0000ff, "new URL supplies the displayed image");
            clickObjectControl();
            Check.equal("true", await("object-stage-2"), "fallback node remains after a type mutation");
            Check.isTrue(newRequests.await(10, TimeUnit.SECONDS), "matching mode change requested a new response");
            awaitPixel(15, 15, 0xffff00, "required type mismatch restores fallback");
            sendFirst.countDown();
            clickObjectControl();
            Check.equal("false", await("object-stage-3"), "removing the object detaches its fallback subtree");
            awaitPixel(15, 15, 0xffffff, "removed picture and fallback do not paint");
            Check.equal(1, server.count("/old-object"), "superseded URL does not restart");
            Check.equal(2, server.count("/new-object"), "different matching mode reevaluates a no-store response");
            Check.isNull(session("error"), "object mutations raised no script error");
        } finally {
            sendFirst.countDown();
        }
    }

    /** Clicks the control used by the object mutation test. / object 변경 시험의 컨트롤을 클릭한다.
     * @throws Exception when event delivery fails / 이벤트 전달에 실패하면 */
    private void clickObjectControl() throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Dispatches the click on the EDT. / 클릭을 EDT에 전달한다. */
            public void run() {
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 106, 15,
                        1, false, MouseEvent.BUTTON1));
            }
        });
    }
}
