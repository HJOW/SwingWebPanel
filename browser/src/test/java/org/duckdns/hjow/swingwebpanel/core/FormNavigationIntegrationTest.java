package org.duckdns.hjow.swingwebpanel.core;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.html.FileEntry;
import org.duckdns.hjow.swingwebpanel.dom.html.FormHost;
import org.duckdns.hjow.swingwebpanel.dom.html.FormSubmission;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlFormElement;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlInputElement;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;
import org.duckdns.hjow.swingwebpanel.testing.TestSsl;

/**
 * The navigation that a form submission asks for, through the real component and real HTTP (plan items P11-06, P19-07, P19-01, P19-02, the
 * form part of P15-08-c-2): a <code>GET</code> form goes to the address with the encoded query, a <code>POST</code> form sends its body,
 * the page that answers a <code>POST</code> is shown again from its stored source by the history (the form is never sent twice by a
 * history move), a refresh sends the form again only after the user agreed, a <code>POST</code> that ends in a redirect leaves an ordinary
 * page, and the response of a form that must be saved as a file also asks first. The form host of the page is a small test host that
 * hands the submission to the session, as the component's own form host does.
 * <p>
 * 폼 제출이 요구하는 이동을 실제 컴포넌트와 실제 HTTP 로 확인하는 시험(계획 P11-06, P19-07, P19-01, P19-02, P15-08-c-2 의 폼 부분):
 * <code>GET</code> 폼은 인코딩한 쿼리가 붙은 주소로 가고, <code>POST</code> 폼은 본문을 보내며, <code>POST</code> 에 응답한 페이지는 이력이 저장한
 * 원문으로 다시 보여 주고(이력 이동은 폼을 두 번 보내지 않는다), 새로고침은 사용자가 동의한 뒤에만 폼을 다시 보내고, 리디렉션으로 끝나는
 * <code>POST</code> 는 일반 페이지를 남기며, 파일로 저장해야 하는 폼의 응답도 먼저 묻는다. 페이지의 폼 호스트는 컴포넌트 자신의 폼 호스트처럼 제출을
 * 세션에 넘기는 작은 시험용 호스트이다.
 */
public class FormNavigationIntegrationTest {

    /**
     * Panels created by the case.
     * <p>
     * 사례가 만든 패널.
     */
    private final List<SwingWebPanel> panels = new ArrayList<SwingWebPanel>();

    /**
     * Server of the case.
     * <p>
     * 사례의 서버.
     */
    private TestHttpServer server;

    /**
     * What the confirmer answers.
     * <p>
     * 확인기가 대답할 값.
     */
    private volatile boolean answer;

    /**
     * The addresses that the confirmer was asked about.
     * <p>
     * 확인기가 질문받은 주소.
     */
    private final List<String> asked = new ArrayList<String>();

    /**
     * Counts the answers of <code>/order</code>.
     * <p>
     * <code>/order</code> 의 응답 수를 센다.
     */
    private final AtomicInteger orders = new AtomicInteger();

    /**
     * Creates the suite (required by the runner).
     * <p>
     * 스위트를 만든다(실행기가 필요로 함).
     */
    public FormNavigationIntegrationTest() {
    }

    /**
     * Starts the server of a case.
     * <p>
     * 사례의 서버를 시작한다.
     *
     * @throws Exception if the server cannot start / 서버를 시작할 수 없으면
     */
    public void setUp() throws Exception {
        server = new TestHttpServer();
        server.routeFixed("/form", TestHttpServer.Response.html("<!doctype html><html><body>"
                + "<form id=g action=\"/search\" method=get><input name=q value=\"한글 a&amp;b\"><input name=n value=\"1+1\"></form>"
                + "<form id=p action=\"/order\" method=post><input name=item value=pen><input name=note value=\"한글\"></form>"
                + "<form id=m action=\"/order\" method=post enctype=\"multipart/form-data\"><input name=a value=1></form>"
                + "<form id=l action=\"/order\" method=post enctype=\"multipart/form-data\"><input id=file type=file name=file></form>"
                + "<form id=r action=\"/redirect\" method=post><input name=x value=1></form>"
                + "<form id=d action=\"/export\" method=post><input name=k value=v></form>"
                + "<form id=f action=\"classpath://org/duckdns/hjow/swingwebpanel/testdata/hello.html\" method=post><input name=k value=v></form>"
                + "</body></html>"));
        server.route("/search", new TestHttpServer.Handler() {
            /**
             * Shows the query.
             * <p>
             * 쿼리를 보여 준다.
             *
             * @param request the request / 요청
             * @return the page / 페이지
             */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                return TestHttpServer.Response.html("<p id=r>" + request.method + " " + request.query + "</p>");
            }
        });
        server.route("/order", new TestHttpServer.Handler() {
            /**
             * Answers with a counter, so that a second send is visible in the page.
             * <p>
             * 두 번째 전송이 페이지에 보이도록 카운터와 함께 응답한다.
             *
             * @param request the request / 요청
             * @return the page / 페이지
             */
            public TestHttpServer.Response handle(TestHttpServer.Request request) {
                int n = orders.incrementAndGet();
                return TestHttpServer.Response.html("<p>order " + n + " " + request.method + "</p>");
            }
        });
        server.routeFixed("/redirect", new TestHttpServer.Response(303).header("Location", "/done"));
        server.routeFixed("/done", TestHttpServer.Response.html("<p>done</p>"));
        server.routeFixed("/export", new TestHttpServer.Response(200).bytes("application/zip", new byte[] {1, 2, 3, 4})
                .header("Content-Disposition", "attachment; filename=\"out.zip\""));
        server.start();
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
     * Reads the session of a component (the component does not expose it).
     * <p>
     * 컴포넌트의 세션을 읽는다(컴포넌트가 노출하지 않는다).
     *
     * @param panel the component / 컴포넌트
     * @return the session / 세션
     * @throws Exception if the field cannot be read / 필드를 읽을 수 없으면
     */
    private static BrowserSession sessionOf(SwingWebPanel panel) throws Exception {
        Field f = SwingWebPanel.class.getDeclaredField("session");
        f.setAccessible(true);
        return (BrowserSession) f.get(panel);
    }

    /**
     * Creates a component whose confirmer answers with {@link #answer} and records the questions.
     * <p>
     * 확인기가 {@link #answer} 로 대답하고 질문을 기록하는 컴포넌트를 만든다.
     *
     * @return the component / 컴포넌트
     * @throws Exception on failure / 실패 시
     */
    private SwingWebPanel panel() throws Exception {
        SwingWebPanel p = new SwingWebPanel();
        panels.add(p);
        sessionOf(p).setResubmitConfirmer(new ResubmitConfirmer() {
            /**
             * Records the question and answers.
             * <p>
             * 질문을 기록하고 대답한다.
             *
             * @param url the address / 주소
             * @return the prepared answer / 준비한 대답
             */
            public boolean confirmResubmit(String url) {
                synchronized (asked) {
                    asked.add(url);
                }
                return answer;
            }
        });
        return p;
    }

    /**
     * Waits until the component shows an address and the load ended.
     * <p>
     * 컴포넌트가 주소를 보여 주고 로딩이 끝날 때까지 기다린다.
     *
     * @param p      the component / 컴포넌트
     * @param url    the address / 주소
     * @param source a text that the source must contain / 원문에 들어 있어야 하는 텍스트
     * @throws Exception if interrupted / 인터럽트되면
     */
    private static void await(SwingWebPanel p, String url, String source) throws Exception {
        long end = System.currentTimeMillis() + 30000;
        // 기대한 페이지가 확정되고 로딩이 끝날 때까지 짧게 쉬며 기다린다.
        while ((!url.equals(p.getPage()) || p.getProgress() != 100 || !"Done".equals(p.getStatusText()) || p.getContent().indexOf(source) < 0)
                && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Check.equal(url, p.getPage(), "page");
        Check.contains(p.getContent(), source, "source of " + url);
        Check.equal("Done", p.getStatusText(), "status");
    }

    /**
     * Loads the page with the forms and installs a form host that hands the submissions to the session.
     * <p>
     * 폼이 있는 페이지를 읽고 제출을 세션에 넘기는 폼 호스트를 설치한다.
     *
     * @param p the component / 컴포넌트
     * @throws Exception on failure / 실패 시
     */
    private void openForms(SwingWebPanel p) throws Exception {
        p.setPage(server.url("/form"));
        await(p, server.url("/form"), "id=g");
        final BrowserSession session = sessionOf(p);
        HtmlPageDocument holder = (HtmlPageDocument) session.getSnapshot().getDocument();
        holder.getDocument().setFormHost(new FormHost() {
            /**
             * Hands the submission to the session.
             * <p>
             * 제출을 세션에 넘긴다.
             *
             * @param submission the submission / 제출 정보
             * @param form       the form / 폼
             */
            public void submit(FormSubmission submission, Element form) {
                session.submitForm(submission);
            }

            /**
             * Ignored.
             * <p>
             * 무시한다.
             *
             * @param control the control / 컨트롤
             * @param message the message / 메시지
             */
            public void reportInvalid(Element control, String message) {
            }

            /**
             * Offers no file chooser.
             * <p>
             * 파일 선택기를 제공하지 않는다.
             *
             * @param input    the input / 입력
             * @param multiple several files / 여러 파일
             * @param accept   the accept attribute / accept 속성
             * @return null / null
             */
            public FileEntry[] chooseFiles(Element input, boolean multiple, String accept) {
                return null;
            }

            /**
             * Ignored.
             * <p>
             * 무시한다.
             *
             * @param element the element / 요소
             */
            public void stateChanged(Element element) {
            }
        });
    }

    /**
     * Submits a form of the page on the document queue, as the activation of a submit button does.
     * <p>
     * 제출 단추의 활성화처럼 페이지의 폼을 문서 큐에서 제출한다.
     *
     * @param p  the component / 컴포넌트
     * @param id the id of the form / 폼의 id
     * @throws Exception on failure / 실패 시
     */
    private static void submit(SwingWebPanel p, final String id) throws Exception {
        final BrowserSession session = sessionOf(p);
        final HtmlPageDocument holder = (HtmlPageDocument) session.getSnapshot().getDocument();
        Check.isTrue(session.submitDocumentTask(new Runnable() {
            /**
             * Submits the form.
             * <p>
             * 폼을 제출한다.
             */
            public void run() {
                ((HtmlFormElement) holder.getDocument().getElementById(id)).submit();
            }
        }), "the document queue accepted the task");
    }

    /**
     * A <code>GET</code> form is an ordinary navigation to the address with the encoded query (also non-ASCII text, <code>&amp;</code> and
     * a plus sign), and an entry of the history.
     * <p>
     * <code>GET</code> 폼은 인코딩한 쿼리가 붙은 주소로의 일반 이동이며(비ASCII 문자, <code>&amp;</code>, 더하기 기호 포함) 이력의 항목이다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testGetFormNavigatesWithTheQuery() throws Exception {
        SwingWebPanel p = panel();
        openForms(p);
        submit(p, "g");
        String url = server.url("/search?q=%ED%95%9C%EA%B8%80+a%26b&n=1%2B1");
        await(p, url, "GET q=%ED%95%9C%EA%B8%80+a%26b&n=1%2B1");
        Check.equal(3, p.getHistories().size(), "the form page and the answer are entries: " + p.getHistories());
        p.back();
        await(p, server.url("/form"), "id=g");
    }

    /**
     * A <code>POST</code> form sends its encoded body (the content type, the Referer and the text are checked at the server); the answer
     * is shown, and history moves show it again from the stored source without sending the form a second time.
     * <p>
     * <code>POST</code> 폼은 인코딩한 본문을 보낸다(콘텐츠 타입, Referer, 텍스트는 서버에서 확인). 응답이 보이고, 이력 이동은 폼을 두 번째로 보내지
     * 않고 저장한 원문으로 다시 보여 준다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testPostFormSendsTheBodyAndHistoryDoesNotSendItAgain() throws Exception {
        SwingWebPanel p = panel();
        openForms(p);
        submit(p, "p");
        await(p, server.url("/order"), "order 1 POST");
        TestHttpServer.Request sent = server.last("/order");
        Check.equal("POST", sent.method, "method");
        Check.equal("item=pen&note=%ED%95%9C%EA%B8%80", sent.bodyText(), "the urlencoded body in UTF-8");
        Check.contains(sent.header("Content-Type"), "application/x-www-form-urlencoded", "content type");
        Check.equal(server.url("/form"), sent.header("Referer"), "the page with the form is the referrer");
        p.back();
        await(p, server.url("/form"), "id=g");
        p.forward();
        await(p, server.url("/order"), "order 1 POST");
        Check.equal(1, orders.get(), "going forward showed the stored answer: the form was not sent again");
        Check.equal(0, asked.size(), "and nobody was asked");
        Check.equal(3, p.getHistories().size(), "the history has three entries: " + p.getHistories());
    }

    /**
     * A refresh of the answer to a <code>POST</code> sends the form again only if the user agrees: with a no (or without a confirmer) the
     * page stays and the server sees no second request, with a yes the form goes out again and the new answer replaces the page without a
     * new history entry.
     * <p>
     * <code>POST</code> 에 대한 응답의 새로고침은 사용자가 동의할 때만 폼을 다시 보낸다. 아니오(또는 확인기가 없음)이면 페이지가 그대로이고 서버는 두
     * 번째 요청을 보지 못하며, 예이면 폼이 다시 나가고 새 응답이 새 이력 항목 없이 페이지를 대신한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testRefreshOfAPostAnswerAsksTheUser() throws Exception {
        SwingWebPanel p = panel();
        openForms(p);
        submit(p, "p");
        await(p, server.url("/order"), "order 1 POST");
        answer = false;
        p.refresh();
        long end = System.currentTimeMillis() + 5000;
        // 질문이 기록될 때까지 짧게 쉬며 기다린다.
        while (asked.isEmpty() && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Check.equal(1, asked.size(), "the user was asked once");
        Check.equal(server.url("/order"), asked.get(0), "about the address of the form");
        Thread.sleep(300);
        Check.equal(1, orders.get(), "a no sends nothing");
        Check.contains(p.getContent(), "order 1", "the page stays");
        answer = true;
        p.refresh(true);
        await(p, server.url("/order"), "order 2 POST");
        Check.equal(2, orders.get(), "a yes sends the form again");
        Check.equal(3, p.getHistories().size(), "and adds no history entry");
        Check.equal("item=pen&note=%ED%95%9C%EA%B8%80", server.last("/order").bodyText(), "with the same body");
    }

    /**
     * A <code>multipart/form-data</code> form sends a multipart body with a boundary, and a <code>POST</code> that ends in a redirect
     * leaves an ordinary page: nothing is asked when it is refreshed.
     * <p>
     * <code>multipart/form-data</code> 폼은 경계가 있는 multipart 본문을 보내고, 리디렉션으로 끝나는 <code>POST</code> 는 일반 페이지를 남긴다.
     * 그 페이지를 새로고침해도 묻지 않는다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testMultipartBodyAndPostRedirectGetPage() throws Exception {
        SwingWebPanel p = panel();
        openForms(p);
        submit(p, "m");
        await(p, server.url("/order"), "order 1 POST");
        Check.contains(server.last("/order").header("Content-Type"), "multipart/form-data; boundary=", "multipart with a boundary");
        Check.contains(server.last("/order").bodyText(), "Content-Disposition: form-data; name=\"a\"", "the part");
        p.back();
        await(p, server.url("/form"), "id=g");
        openForms(p);
        submit(p, "r");
        await(p, server.url("/done"), "done");
        Check.equal("GET", server.last("/done").method, "the redirect target is requested with GET");
        answer = false;
        p.refresh();
        await(p, server.url("/done"), "done");
        Check.equal(0, asked.size(), "a page that a redirect led to is refreshed without a question");
    }

    /** Confirms the initial multipart POST on both sides of the history retention limit. / 이력 보관 한도 양쪽에서 최초 multipart POST를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testMultipartAtAndAboveHistoryLimit() throws Exception {
        SwingWebPanel p = panel();
        int overhead = postFile(p, new byte[0], 1).body.length;
        int limit = PostData.MAX_RETAINED_BYTES;
        int[] sizes = {limit - overhead - 1, limit - overhead, limit - overhead + 1, 5 * 1024 * 1024};
        // 4 MiB 직전·정확히 일치·직후의 본문과 재현용 5 MiB 파일을 각각 전송한다.
        for (int i = 0; i < sizes.length; i++) {
            byte[] bytes = new byte[sizes[i]];
            Arrays.fill(bytes, (byte) (i + 1));
            TestHttpServer.Request sent = postFile(p, bytes, i + 2);
            Check.equal(overhead + bytes.length, sent.body.length, "full multipart length");
            String contentType = sent.header("Content-Type");
            Check.contains(contentType, "multipart/form-data; boundary=", "multipart content type");
            String boundary = contentType.substring(contentType.indexOf("boundary=") + "boundary=".length());
            String end = "\r\n--" + boundary + "--\r\n";
            int start = overhead - end.length();
            Check.contains(new String(sent.body, 0, start, "ISO-8859-1"), "filename=\"payload.bin\"", "uploaded filename");
            Check.equal(end, new String(sent.body, start + bytes.length, end.length(), "ISO-8859-1"), "closing boundary");
            Check.isTrue(Arrays.equals(bytes, Arrays.copyOfRange(sent.body, start, start + bytes.length)), "exact file bytes");
            PostData stored = sessionOf(p).getSnapshot().getPost();
            Check.equal(Boolean.valueOf(sent.body.length <= limit), Boolean.valueOf(stored.isResendable()), "history limit");
            Check.equal(sent.body.length <= limit ? sent.body.length : 0, stored.getBody() == null ? 0 : stored.getBody().length,
                    "history contains only retained bytes");
        }
        p.back();
        await(p, server.url("/form"), "id=g");
        p.forward();
        await(p, server.url("/order"), "order 5 POST");
        p.refresh(true);
        Check.contains(p.getStatusText(), "too large to keep", "refresh reports that the large body cannot be resent");
        Check.equal(5, server.count("/order"), "history and refresh did not send the form again");
        Check.equal(0, asked.size(), "oversized submission has no resubmit prompt");
    }

    /** Submits selected bytes as a file through the live form. / 실제 폼으로 선택한 바이트를 파일로 제출한다.
     * @param p receiving panel / 받는 패널
     * @param bytes selected file bytes / 선택한 파일 바이트
     * @param order the response sequence / 응답 순번
     * @return the HTTP request / HTTP 요청
     * @throws Exception if the upload fails / 업로드에 실패하면 발생 */
    private TestHttpServer.Request postFile(SwingWebPanel p, byte[] bytes, int order) throws Exception {
        openForms(p);
        final BrowserSession session = sessionOf(p);
        final FileEntry file = new FileEntry("payload.bin", "application/octet-stream", 0, bytes);
        Check.isTrue(session.submitDocumentTask(new Runnable() {
            /** Selects the file and submits the form. / 파일을 선택하고 폼을 제출한다. */
            public void run() {
                HtmlPageDocument page = (HtmlPageDocument) session.getSnapshot().getDocument();
                HtmlInputElement input = (HtmlInputElement) page.getDocument().getElementById("file");
                input.setSelectedFiles(Collections.singletonList(file));
                input.getForm().submit();
            }
        }), "file submission was queued");
        await(p, server.url("/order"), "order " + order);
        TestHttpServer.Request sent = server.last("/order");
        Check.equal("POST", sent.method, "initial request method");
        return sent;
    }

    /** Streams multiple disk-backed files that do not fit in the test JVM heap. / 시험 JVM 힙에 들어가지 않는 여러 디스크 파일을 스트리밍한다.
     * @throws Exception on failure / 실패 시 */
    public void testStreamsSelectedFilesBeyondHeap() throws Exception {
        verifyStreamingUpload(false, 48 * 1024 * 1024, null);
    }

    /** Checks that the HTTPS transport can send and replay a streamed multipart body. / HTTPS 전송이 multipart 본문을 스트리밍하고 다시 보낼 수 있는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testStreamsSelectedFilesOverHttps() throws Exception {
        verifyStreamingUpload(true, 5 * 1024 * 1024, null);
    }

    /** The XHR entry point for the streaming upload fixture. / 스트리밍 업로드 시험에서 쓰는 XHR 진입점. */
    private static final String XHR_UPLOAD = "var xhr=new XMLHttpRequest(); xhr.open('POST','/redirect-upload');"
            + "xhr.upload.addEventListener('load',function(e){sessionStorage.setItem('upload-length',e.loaded+'/'+e.total);});"
            + "xhr.onload=function(){sessionStorage.setItem('upload-status',String(xhr.status));}; xhr.send(new FormData(document.forms[0]));";

    /** Streams disk-backed FormData through the XHR transport. / XHR 전송에서 디스크 파일을 담은 FormData를 스트리밍한다.
     * @throws Exception on failure / 실패 시 */
    public void testStreamsSelectedFilesWithXhrBeyondHeap() throws Exception {
        verifyStreamingUpload(false, 48 * 1024 * 1024, XHR_UPLOAD);
    }

    /** Streams XHR over HTTPS and follows an HTTP 308 replay. / HTTPS에서 XHR 본문을 스트리밍하고 HTTP 308에서 재전송한다.
     * @throws Exception on failure / 실패 시 */
    public void testStreamsSelectedFilesWithXhrOverHttps() throws Exception {
        verifyStreamingUpload(true, 5 * 1024 * 1024, XHR_UPLOAD);
    }

    /** The Fetch entry point for the streaming upload fixture. / 스트리밍 업로드 시험에서 쓰는 Fetch 진입점. */
    private static final String FETCH_UPLOAD = "var request=new Request('/redirect-upload',{method:'POST',body:new FormData(document.forms[0])});"
            + "if(document.getElementById('file').files[0].size>16*1024*1024){"
            + "request.clone().bytes().catch(function(e){sessionStorage.setItem('full-read',e.name);});"
            + "var reader=request.clone().body.getReader();reader.read().then(function(chunk){"
            + "sessionStorage.setItem('chunk-length',String(chunk.value.length));return reader.cancel();});}"
            + "fetch(request.clone()).then(function(response){sessionStorage.setItem('upload-status',String(response.status));});";

    /** Streams a cloned Fetch request with more bytes than the test heap. / 시험 힙보다 큰 복제 Fetch 요청을 스트리밍한다.
     * @throws Exception on failure / 실패 시 */
    public void testStreamsSelectedFilesWithFetchBeyondHeap() throws Exception {
        verifyStreamingUpload(false, 48 * 1024 * 1024, FETCH_UPLOAD);
    }

    /** Sends a cloned Fetch body again after an HTTPS redirect. / HTTPS 리디렉션 뒤 복제 Fetch 본문을 다시 보낸다.
     * @throws Exception on failure / 실패 시 */
    public void testStreamsSelectedFilesWithFetchOverHttps() throws Exception {
        verifyStreamingUpload(true, 5 * 1024 * 1024, FETCH_UPLOAD);
    }

    /** Verifies exact multipart data at a redirect hop and its target. / 리디렉션 구간과 대상에서 받은 multipart 바이트를 확인한다.
     * @param https whether to use HTTPS / HTTPS를 쓸지 여부
     * @param largest byte size of the largest file / 가장 큰 파일의 바이트 수
     * @param script script sending the form, or null for form navigation / 폼을 전송하는 스크립트. null이면 폼 이동
     * @throws Exception if either upload fails / 어느 업로드든 실패하면 발생 */
    private void verifyStreamingUpload(boolean https, int largest, final String script) throws Exception {
        if (https) {
            server.stop();
            server = new TestHttpServer(TestSsl.serverContext());
            server.start();
        }
        final SSLContext context = https ? TestSsl.clientContext() : null;
        SwingWebPanel p = new SwingWebPanel() {
            /** Installs the loopback certificate trust. / 루프백 인증서 신뢰를 설치한다.
             * @param connection TLS connection / TLS 연결 */
            protected void configureSsl(HttpsURLConnection connection) {
                connection.setSSLSocketFactory(context.getSocketFactory());
            }
        };
        panels.add(p);
        server.routeFixed("/stream-form", TestHttpServer.Response.html("<form action='/redirect-upload' method=post enctype='multipart/form-data'>"
                + "<input id=file type=file name=file multiple></form>"));
        server.routeFixed("/redirect-upload", TestHttpServer.Response.redirect(https && script != null ? 308 : 307, "/received"));
        server.routeFixed("/received", TestHttpServer.Response.html("<p>uploaded</p>"));
        final List<FileEntry> files = Arrays.asList(zeroFile(largest), zeroFile(2 * 1024 * 1024));
        final AtomicInteger checked = new AtomicInteger();
        final AtomicLong receivedLength = new AtomicLong();
        server.setUploadHandler(new TestHttpServer.UploadHandler() {
            /** Checks the bytes and order without buffering the request. / 요청 전체를 버퍼에 올리지 않고 파일 순서와 바이트를 확인한다.
             * @param head method and headers / 메서드와 헤더
             * @param input request body stream / 요청 본문 스트림
             * @param length declared Content-Length / 선언한 Content-Length
             * @throws IOException on invalid or incomplete data / 데이터가 틀렸거나 불완전하면 발생 */
            public void receive(TestHttpServer.Request head, InputStream input, long length) throws IOException {
                String type = head.header("Content-Type");
                Check.equal("POST", head.method, "streamed method");
                Check.contains(type, "multipart/form-data; boundary=", "streamed content type");
                String boundary = type.substring(type.indexOf("boundary=") + "boundary=".length());
                DataInputStream data = new DataInputStream(input);
                byte[] buffer = new byte[8192];
                long consumed = 0;
                // 첫 파일부터 차례로 헤더와 바이트를 검사한다.
                for (FileEntry file : files) {
                    consumed += expectWireText(data, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                            + file.getName() + "\"\r\nContent-Type: application/octet-stream\r\n\r\n");
                    long left = file.getSize();
                    // 서버도 고정 크기 버퍼로 읽어 파일 전체를 보관하지 않는다.
                    while (left > 0) {
                        int chunk = (int) Math.min(buffer.length, left);
                        data.readFully(buffer, 0, chunk);
                        // 원본 파일을 채운 0 바이트가 끝까지 유지되어야 한다.
                        for (int i = 0; i < chunk; i++) {
                            if (buffer[i] != 0) {
                                throw new IOException("Unexpected file byte");
                            }
                        }
                        left -= chunk;
                    }
                    consumed += file.getSize() + expectWireText(data, "\r\n");
                }
                consumed += expectWireText(data, "--" + boundary + "--\r\n");
                Check.equal(length, consumed, "complete body length");
                receivedLength.set(length);
                checked.incrementAndGet();
            }
        });
        p.setPage(server.url("/stream-form"));
        await(p, server.url("/stream-form"), "type=file");
        final BrowserSession session = sessionOf(p);
        Check.isTrue(session.submitDocumentTask(new Runnable() {
            /** Submits the disk-backed selections through the normal form host. / 보통 폼 호스트 경로로 디스크 선택 목록을 전송한다. */
            public void run() {
                HtmlPageDocument doc = (HtmlPageDocument) session.getSnapshot().getDocument();
                HtmlInputElement file = (HtmlInputElement) doc.getDocument().getElementById("file");
                file.setSelectedFiles(files);
                if (script == null) {
                    file.getForm().submit();
                } else {
                    doc.runtime().scripts().evaluate(script, "upload-test");
                }
            }
        }), "streamed submission was queued");
        if (script == null) {
            await(p, server.url("/received"), "uploaded");
        } else {
            FrameTestSupport.awaitStored(p, "upload-status", "200");
        }
        // XHR 경로에서는 업로드 이벤트가 보고한 길이도 실제 전송 길이와 비교한다.
        if (XHR_UPLOAD.equals(script)) {
            long length = receivedLength.get();
            Check.equal(length + "/" + length, FrameTestSupport.stored(p, "upload-length"), "upload progress uses the wire length");
        }
        // 큰 Fetch 요청은 청크로 읽을 수 있고, 전체 메모리 변환 한도는 전송과 별도로 지킨다.
        if (FETCH_UPLOAD.equals(script) && largest > 16 * 1024 * 1024) {
            FrameTestSupport.awaitStored(p, "full-read", "RangeError");
            FrameTestSupport.awaitStored(p, "chunk-length", "65536");
        }
        Check.equal(2, checked.get(), "both redirect hops received identical multipart data");
    }

    /** Captures a generated file using a fixed-size buffer. / 일정 크기 버퍼로 생성한 파일을 확보한다.
     * @param size number of zero bytes / 0 바이트의 개수
     * @return captured file / 확보한 파일
     * @throws IOException if the fixture cannot be created or captured / 시험 파일을 만들거나 확보할 수 없으면 발생 */
    private static FileEntry zeroFile(int size) throws IOException {
        File source = File.createTempFile("swingwebpanel-streamed-", ".bin");
        try {
            FileOutputStream out = new FileOutputStream(source);
            try {
                byte[] zeros = new byte[8192];
                // 필요한 길이까지 파일을 작은 블록으로 채운다.
                for (int left = size; left > 0; left -= zeros.length) {
                    out.write(zeros, 0, Math.min(left, zeros.length));
                }
            } finally {
                out.close();
            }
            FileEntry entry = FileEntry.capture(source, size);
            Check.notNull(entry, "selection was captured");
            return entry;
        } finally {
            source.delete();
        }
    }

    /** Checks only the next header or boundary bytes. / 다음 헤더나 경계 바이트만 확인한다.
     * @param input upload stream / 업로드 스트림
     * @param text expected text / 기대하는 문자열
     * @return consumed byte count / 읽은 바이트 수
     * @throws IOException if the request ends early / 요청이 중간에 끝나면 발생 */
    private static int expectWireText(DataInputStream input, String text) throws IOException {
        byte[] expected = text.getBytes("ISO-8859-1");
        byte[] actual = new byte[expected.length];
        input.readFully(actual);
        Check.isTrue(Arrays.equals(expected, actual), "wire part header and boundary");
        return actual.length;
    }

    /**
     * A form that would be sent to the class path from a network page is blocked and nothing happens; the response of a form that must be
     * saved as a file asks before the form is sent a second time for the download.
     * <p>
     * 네트워크 페이지에서 클래스패스로 보내려는 폼은 차단되어 아무 일도 일어나지 않는다. 파일로 저장해야 하는 폼의 응답은 다운로드를 위해 폼을 두 번째로
     * 보내기 전에 묻는다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testBlockedTargetAndDownloadAsksBeforeSendingAgain() throws Exception {
        SwingWebPanel p = panel();
        openForms(p);
        submit(p, "f");
        Thread.sleep(400);
        Check.equal(server.url("/form"), p.getPage(), "the blocked form changed nothing");
        // 응답이 첨부 파일인 폼: 처음 응답은 버리고 사용자가 동의하면 다운로드가 폼을 다시 보낸다.
        final List<String> saved = new ArrayList<String>();
        sessionOf(p).setDownloadHandler(new DownloadHandler() {
            /**
             * Records the download.
             * <p>
             * 다운로드를 기록한다.
             *
             * @param request  the navigation / 이동
             * @param download the response / 응답
             */
            public void downloadRequired(NavigationRequest request, DownloadRequiredException download) {
                synchronized (saved) {
                    saved.add(download.getFinalUrl() + " post=" + (request.getPost() != null));
                }
            }
        });
        answer = false;
        submit(p, "d");
        long end = System.currentTimeMillis() + 5000;
        // 질문이 기록될 때까지 짧게 쉬며 기다린다.
        while (asked.isEmpty() && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Thread.sleep(200);
        Check.equal(1, asked.size(), "the user was asked");
        Check.equal(0, saved.size(), "a no saves nothing");
        Check.equal(server.url("/form"), p.getPage(), "the page stays");
        answer = true;
        submit(p, "d");
        end = System.currentTimeMillis() + 5000;
        // 다운로드가 시작될 때까지 짧게 쉬며 기다린다.
        while (saved.isEmpty() && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Check.equal(1, saved.size(), "a yes starts the download");
        Check.contains(saved.get(0), "post=true", "of the response to the form");
        Check.equal(server.url("/form"), p.getPage(), "the page and the history stay");
    }
}
