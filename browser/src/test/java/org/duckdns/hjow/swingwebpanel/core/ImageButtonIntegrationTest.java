package org.duckdns.hjow.swingwebpanel.core;

import java.awt.event.MouseEvent;
import java.awt.event.KeyEvent;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/**
 * The image button (<code>&lt;input type="image"&gt;</code>) of old forms through the real component and real HTTP (plan item
 * P07-07-c, LEG-14; HTML5 REC 2014-10-28 section 4.10.7.1.19 and the construction of the form data set): a click on the image submits the
 * form with the position of the click as <code>name.x</code> and <code>name.y</code> (<code>x</code> and <code>y</code> without a
 * name), and the other fields of the form.
 * <p>
 * 옛 폼의 이미지 버튼(<code>&lt;input type="image"&gt;</code>)을 실제 컴포넌트와 실제 HTTP 로 확인한다(계획 P07-07-c, LEG-14, HTML5 REC 2014-10-28 §4.10.7.1.19 와 폼 데이터
 * 집합 구성): 이미지를 클릭하면 클릭 위치가 <code>name.x</code>, <code>name.y</code>(이름이 없으면 <code>x</code>, <code>y</code>)로 폼과 함께 제출되며 폼의 다른 필드도 함께 간다.
 */
public class ImageButtonIntegrationTest {

    /**
     * The test server.
     * <p>
     * 시험 서버.
     */
    private TestHttpServer server;

    /**
     * The components of the case.
     * <p>
     * 사례의 컴포넌트.
     */
    private final List<SwingWebPanel> panels = new ArrayList<SwingWebPanel>();

    /**
     * Creates the suite (required by the runner).
     * <p>
     * 스위트를 만든다(실행기가 필요로 함).
     */
    public ImageButtonIntegrationTest() {
    }

    /**
     * Starts the server with the page and the picture.
     * <p>
     * 페이지와 그림이 있는 서버를 시작한다.
     *
     * @throws IOException on failure / 실패 시
     */
    public void setUp() throws IOException {
        server = new TestHttpServer();
        server.start();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BufferedImage image = new BufferedImage(100, 50, BufferedImage.TYPE_INT_RGB);
        image.setRGB(18, 11, 0xff1565c0);
        ImageIO.write(image, "png", out);
        server.routeFixed("/pic.png", new TestHttpServer.Response(200).bytes("image/png", out.toByteArray()));
        server.routeFixed("/form", TestHttpServer.Response.html("<!doctype html><style>html,body{margin:0}</style>"
                + "<form action=\"/named\" method=\"get\"><input type=\"hidden\" name=\"h\" value=\"1\">"
                + "<input type=\"image\" name=\"go\" src=\"/pic.png\" alt=\"Go\" style=\"position:absolute;left:10px;top:20px;width:100px;height:50px;padding:4px\"></form>"
                + "<form action=\"/unnamed\" method=\"get\"><input type=\"image\" src=\"/pic.png\" alt=\"Go\" style=\"position:absolute;left:10px;top:120px;width:100px;height:50px\"></form>"));
        server.routeFixed("/named", TestHttpServer.Response.html("<p>named</p>"));
        server.routeFixed("/unnamed", TestHttpServer.Response.html("<p>unnamed</p>"));
        server.routeFixed("/visual", TestHttpServer.Response.html("<!doctype html><style>body{margin:0; background:white}</style>"
                + "<input id='image' type='image' src='/pic.png' alt='Go'><script>var order='';"
                + "image.onload=function(){order='image';};window.onload=function(){var r=image.getBoundingClientRect();"
                + "document.title=order+',window:'+r.width+'x'+r.height;};</script>"));
        server.routeFixed("/change", TestHttpServer.Response.html("<!doctype html><input id='image' alt='Go' width='160' height='40'>"
                + "<script>var image=document.getElementById('image'),order='';image.onload=function(){order='image';image.src='/not-an-image';};"
                + "image.onerror=function(){order+=',error';};window.onload=function(){document.title=order+',window';};"
                + "image.src='/pic.png';image.type='image';</script>"));
        server.routeFixed("/not-an-image", TestHttpServer.Response.html("<p>not a picture</p>"));
        server.routeFixed("/dimensions", TestHttpServer.Response.html("<!doctype html>"
                + "<input id='shown' type='image' src='/pic.png' width='120' height='70' style='width:80px;height:30px;padding:3px'>"
                + "<input id='hiddenImage' type='image' src='/pic.png' width='10' style='display:none'>"
                + "<input id='invalid' type='image' src='/not-an-image' width='55' height='20'>"
                + "<script>window.onload=function(){var a=document.getElementById('shown'),b=document.getElementById('hiddenImage'),"
                + "c=document.getElementById('invalid');a.width=140;"
                + "document.title=[a.width,a.height,a.getAttribute('width'),b.width,b.height,c.width,c.height].join(',');};</script>"));
        server.routeFixed("/broken-button", TestHttpServer.Response.html("<!doctype html><style>body{margin:0}</style>"
                + "<form action='/unnamed'><input type='image' src='/not-an-image' alt='Go'"
                + " style='position:absolute;left:10px;top:20px;width:100px;height:50px'></form>"));
        server.routeFixed("/programmatic", TestHttpServer.Response.html("<!doctype html>"
                + "<form action='/unnamed'><input id='image' type='image' src='/pic.png'></form>"
                + "<script>window.onload=function(){document.getElementById('image').click();};</script>"));
        server.routeFixed("/keyboard", TestHttpServer.Response.html("<!doctype html>"
                + "<form action='/unnamed'><input id='image' type='image' src='/pic.png'></form>"
                + "<script>window.onload=function(){document.getElementById('image').focus();document.title='focused';};</script>"));
    }

    /**
     * Releases the components and the server.
     * <p>
     * 컴포넌트와 서버를 해제한다.
     */
    public void tearDown() {
        // 만든 패널을 모두 폐기한다.
        for (SwingWebPanel p : panels) {
            p.dispose();
        }
        server.stop();
    }

    /**
     * Opens the page and clicks a point.
     * <p>
     * 페이지를 열고 한 점을 클릭한다.
     *
     * @param x the x of the click / 클릭의 x
     * @param y the y of the click / 클릭의 y
     * @throws Exception on failure / 실패 시
     */
    private void openAndClick(final int x, final int y) throws Exception {
        openAndClick("/form", x, y);
    }

    /** Opens the selected form and clicks its button. / 지정한 폼을 열어 버튼을 클릭한다.
     * @param route test page route / 시험 페이지 경로
     * @param x horizontal position / 가로 위치
     * @param y vertical position / 세로 위치
     * @throws Exception on failure / 실패 시
     */
    private void openAndClick(String route, final int x, final int y) throws Exception {
        final SwingWebPanel panel = new SwingWebPanel();
        panels.add(panel);
        panel.setPage(server.url(route));
        long end = System.currentTimeMillis() + 30000;
        // 페이지가 확정될 때까지 기다린다. 이 사례의 버튼은 CSS로 크기를 지정한다.
        while (!server.url(route).equals(panel.getPage()) && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Thread.sleep(600);
        SwingUtilities.invokeAndWait(new Runnable() {
            /**
             * Dispatches the click.
             * <p>
             * 클릭을 전달한다.
             */
            public void run() {
                panel.setSize(300, 300);
                panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, x, y, 1, false, MouseEvent.BUTTON1));
            }
        });
        waitForSubmission();
    }

    /** Awaits the application's form request. / 애플리케이션의 폼 요청을 기다린다.
     * @throws InterruptedException when waiting is interrupted / 기다리는 중 인터럽트되면
     */
    private void waitForSubmission() throws InterruptedException {
        long end = System.currentTimeMillis() + 10000;
        // 폼 제출이 서버에 도착할 때까지 기다린다.
        while (server.count("/named") + server.count("/unnamed") < 1 && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
    }

    /**
     * Returns the query of the last request of a path.
     * <p>
     * 경로의 마지막 요청의 쿼리를 반환한다.
     *
     * @param path the path / 경로
     * @return the query, or null if there was no request / 쿼리. 요청이 없으면 null
     */
    private String queryOf(String path) {
        String found = null;
        // 요청을 훑으며 경로가 같은 마지막 것의 쿼리를 찾는다.
        for (TestHttpServer.Request r : server.requests()) {
            if (path.equals(r.path)) {
                found = r.query;
            }
        }
        return found;
    }

    /**
     * A click on a named image button submits <code>name.x</code> and <code>name.y</code> after the other fields, relative to the image.
     * <p>
     * 이름이 있는 이미지 버튼의 클릭은 이미지 기준 <code>name.x</code>, <code>name.y</code> 를 다른 필드 뒤에 제출한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testNamedImageButton() throws Exception {
        openAndClick(10 + 4 + 37, 20 + 4 + 12);
        Check.equal("h=1&go.x=37&go.y=12", queryOf("/named"), "the fields and the position of the click");
        Check.equal(0, server.count("/unnamed"), "the other form was not submitted");
    }

    /**
     * A click on an image button without a name submits <code>x</code> and <code>y</code>.
     * <p>
     * 이름이 없는 이미지 버튼의 클릭은 <code>x</code>, <code>y</code> 를 제출한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testUnnamedImageButton() throws Exception {
        openAndClick(10 + 5, 120 + 49);
        Check.equal("x=5&y=49", queryOf("/unnamed"), "x and y");
    }

    /** Checks natural size, image pixels and the order of input load and window load.
     * 고유 크기, 이미지 화소 및 input load와 window load의 순서를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testImagePaintingAndLoadOrder() throws Exception {
        final SwingWebPanel panel = new SwingWebPanel();
        panels.add(panel);
        panel.setPage(server.url("/visual"));
        waitForTitle(panel, "image,window:100x50");
        BufferedImage view = new BufferedImage(300, 180, BufferedImage.TYPE_INT_RGB);
        final BufferedImage destination = view;
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Paints the actual component on the EDT. / EDT에서 실제 컴포넌트를 그린다. */
            public void run() {
                panel.setSize(300, 180);
                Graphics2D g = destination.createGraphics();
                try {
                    panel.paint(g);
                } finally {
                    g.dispose();
                }
            }
        });
        Check.equal(0xff1565c0, view.getRGB(18, 11), "the decoded image pixel reached the input");
        Check.equal(1, server.count("/pic.png"), "layout and script share the decoded input image");
    }

    /** Verifies dynamic image state selection and failure after a source change.
     * 동적 이미지 버튼 상태 선택과 소스를 변경한 뒤의 오류를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testImageTypeAndFailedSourceChange() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        panels.add(panel);
        panel.setPage(server.url("/change"));
        waitForTitle(panel, "image,error,window");
        Check.equal(1, server.count("/pic.png"), "type change starts the image request");
        Check.equal(1, server.count("/not-an-image"), "the replacement image failed once");
    }

    /** Checks CSS and natural image dimensions on the input IDL, including reflection on assignment. / input IDL의 CSS·고유 이미지 크기와 대입 반영을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testImageDimensionIdl() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        panels.add(panel);
        panel.setPage(server.url("/dimensions"));
        waitForTitle(panel, "80,30,140,100,50,0,0");
    }

    /** A failed image submits the default origin even if the fallback was clicked away from its corner. / 실패한 이미지의 대체 영역을 클릭하면 기본 원점을 제출한다.
     * @throws Exception on failure / 실패 시
     */
    public void testBrokenImageSubmitsOrigin() throws Exception {
        openAndClick("/broken-button", 50, 45);
        Check.equal("x=0&y=0", queryOf("/unnamed"), "a fallback submitter uses the origin");
    }

    /** Activating an available image without a pointing coordinate submits the origin. / 위치를 지정하지 않고 이미지를 활성화하면 원점을 제출한다.
     * @throws Exception on failure / 실패 시
     */
    public void testProgrammaticImageSubmitsOrigin() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        panels.add(panel);
        panel.setPage(server.url("/programmatic"));
        waitForSubmission();
        Check.equal("x=0&y=0", queryOf("/unnamed"), "coordinate-free activation uses the origin");
    }

    /** Checks that keyboard activation submits the image at the origin. / 키보드 활성화가 이미지의 원점을 제출하는지 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testKeyboardImageSubmitsOrigin() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        panels.add(panel);
        panel.setPage(server.url("/keyboard"));
        waitForTitle(panel, "focused");
        EditingFixture.keyEvent(panel, KeyEvent.KEY_PRESSED, KeyEvent.VK_ENTER, '\n', 0);
        EditingFixture.keyEvent(panel, KeyEvent.KEY_RELEASED, KeyEvent.VK_ENTER, '\n', 0);
        waitForSubmission();
        Check.equal("x=0&y=0", queryOf("/unnamed"), "keyboard activation uses the origin");
    }

    /** Waits for the document test script to publish its result. / 문서의 시험 스크립트가 결과를 알릴 때까지 기다린다.
     * @param panel loaded component / 페이지를 연 컴포넌트
     * @param expected expected document title / 예상 문서 제목
     * @throws InterruptedException if interrupted / 대기 중 인터럽트되면
     */
    private static void waitForTitle(SwingWebPanel panel, String expected) throws InterruptedException {
        long end = System.currentTimeMillis() + 10000;
        while (!expected.equals(panel.getTitle()) && System.currentTimeMillis() < end) { // 문서 큐의 이미지 콜백과 load를 기다린다.
            Thread.sleep(15);
        }
        Check.equal(expected, panel.getTitle(), "asynchronous image state");
    }
}
