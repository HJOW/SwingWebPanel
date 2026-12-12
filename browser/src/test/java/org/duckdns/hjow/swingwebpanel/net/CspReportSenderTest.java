package org.duckdns.hjow.swingwebpanel.net;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;
import org.duckdns.hjow.swingwebpanel.dom.SecurityPolicyViolationEvent;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Uses loopback HTTP endpoints to verify CSP reporting transport. / 루프백 HTTP 목적지에서 CSP 보고 전송을 검증한다. */
public final class CspReportSenderTest {
    /** An executor that holds work until the test explicitly runs it. / 시험이 명시적으로 실행할 때까지 작업을 보관하는 실행기. */
    private static final class Queue implements Executor {
        /** Submitted work. / 제출한 작업. */
        private final List<Runnable> tasks = new ArrayList<Runnable>();

        /** Creates an empty executor queue. / 빈 실행기 큐를 만든다. */
        Queue() {
        }

        /** Queues work for the test. / 시험용 작업을 예약한다.
         * @param task submitted network task / 제출한 네트워크 작업 */
        public void execute(Runnable task) {
            tasks.add(task);
        }

        /** Runs all queued tasks in order. / 대기 작업을 순서대로 실행한다. */
        void drain() {
            // 제출한 순서대로 전송 작업을 실행한다.
            while (!tasks.isEmpty()) {
                tasks.remove(0).run();
            }
        }
    }

    /** Creates this suite. / 이 시험 모음을 만든다. */
    public CspReportSenderTest() {
    }

    /** Sends a legacy JSON report and refuses redirects of its reporting request.
     * 이전 JSON 보고를 보내고 보고 요청의 리디렉션을 거부한다.
     * @throws Exception on failure / 실패 시 */
    public void testLegacyPostWithSameOriginCookiesAndNoRedirect() throws Exception {
        TestHttpServer server = new TestHttpServer();
        Queue queue = new Queue();
        CookieStore cookies = new CookieStore();
        CspReportSender sender = new CspReportSender(new ResourceFetcher(null, null, null), cookies, queue);
        try {
            server.routeFixed("/report", new TestHttpServer.Response(204));
            server.routeFixed("/jump", TestHttpServer.Response.redirect(307, "/forbidden"));
            server.routeFixed("/forbidden", new TestHttpServer.Response(204));
            server.start();
            String page = server.url("/source");
            Check.isTrue(cookies.setFromScript(page, "proof=yes; Path=/"), "test receives a same-origin cookie");
            ContentSecurityPolicy csp = ContentSecurityPolicy.parse(Arrays.asList("script-src 'none' 'report-sample'; report-uri /report /jump"), page);
            ContentSecurityPolicy.Violation violation = violation(csp);
            sender.queue(violation, event(violation, page, page + "?source=1"), Origin.of(page), "swingwebpanel/report-test");
            Check.equal(0, server.count("/report"), "queuing does not perform synchronous network work");
            queue.drain();
            Check.equal(1, server.count("/report"), "the legacy report was posted");
            Check.equal(1, server.count("/jump"), "the second endpoint was attempted");
            Check.equal(0, server.count("/forbidden"), "redirect received from legacy receiver was not followed");
            TestHttpServer.Request post = server.requests().get(0);
            Check.equal("POST", post.method, "legacy method");
            Check.equal("application/csp-report", post.header("Content-Type"), "legacy MIME type");
            Check.equal("proof=yes", post.header("Cookie"), "same-origin cookie is attached");
            Check.equal("swingwebpanel/report-test", post.header("User-Agent"), "configured user agent is used");
            String json = new String(post.body, "UTF-8");
            Check.isTrue(json.startsWith("{\"csp-report\":{\"document-uri\":\"" + page + "\""), "legacy JSON wrapper");
            Check.isTrue(json.contains("\"script-sample\":\"한글\\n\\\"\""), "UTF-8 and JSON escaping");
            Check.isTrue(json.contains("\"source-file\":\"" + page + "?source=1\",\"line-number\":2,\"column-number\":6"), "source location");
        } finally {
            sender.close();
            server.stop();
        }
    }

    /** Sends a cross-origin modern report only after preflight and stops delivery on HTTP 410.
     * 사전 요청 허용 후에만 교차 오리진 현대 보고를 전송하며 HTTP 410으로 전송을 중지한다.
     * @throws Exception on failure / 실패 시 */
    public void testModernReportPreflightCredentialsAndEndpointRemoval() throws Exception {
        TestHttpServer server = new TestHttpServer();
        Queue queue = new Queue();
        CookieStore cookies = new CookieStore();
        CspReportSender sender = new CspReportSender(new ResourceFetcher(null, null, null), cookies, queue);
        try {
            final String page = "http://127.0.0.1:36437/source";
            final String origin = Origin.of(page).serialize();
            server.route("/modern", new TestHttpServer.Handler() {
                /** Grants preflight and removes the endpoint after the first report. / 사전 요청을 허용하고 첫 보고 이후 목적지를 제거한다.
                 * @param request received request / 받은 요청
                 * @return response for this method / 메서드에 해당하는 응답 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    return new TestHttpServer.Response("OPTIONS".equals(request.method) ? 204 : 410)
                            .header("Access-Control-Allow-Origin", origin).header("Access-Control-Allow-Methods", "POST")
                            .header("Access-Control-Allow-Headers", "content-type");
                }
            });
            server.start();
            Check.isTrue(cookies.setFromScript(server.url("/modern"), "proof=secret; Path=/"), "recipient cookie is available to check credential suppression");
            ContentSecurityPolicy policy = ContentSecurityPolicy.parse(Collections.<String>emptyList(),
                    Arrays.asList("script-src 'none'; report-to group"), Arrays.asList("group=\"" + server.url("/modern") + "\""), page);
            ContentSecurityPolicy.Violation violation = violation(policy);
            sender.queue(violation, event(violation, page, ""), Origin.of(page), "swingwebpanel/report-test");
            sender.queue(violation, event(violation, page, ""), Origin.of(page), "swingwebpanel/report-test");
            queue.drain();
            List<TestHttpServer.Request> requests = server.requests();
            Check.equal(2, requests.size(), "preflight and only one report after endpoint removal");
            Check.equal("OPTIONS", requests.get(0).method, "preflight happened first");
            Check.equal("content-type", requests.get(0).header("Access-Control-Request-Headers"), "cross-origin report media type is authorized");
            TestHttpServer.Request post = requests.get(1);
            Check.equal("POST", post.method, "modern method");
            Check.equal(null, post.header("Cookie"), "cross-origin reports omit credentials");
            Check.equal("application/reports+json", post.header("Content-Type"), "modern media type");
            String json = new String(post.body, "UTF-8");
            Check.isTrue(json.startsWith("[{\"age\":"), "modern report array");
            Check.isTrue(json.contains("\"type\":\"csp-violation\",\"url\":\"" + page + "\",\"body\":{"), "modern envelope fields");
            Check.isTrue(json.contains("\"disposition\":\"report\""), "report-only disposition");
            Check.isTrue(json.contains("\"sourceFile\":null,\"lineNumber\":null,\"columnNumber\":null"), "absent source metadata");
        } finally {
            sender.close();
            server.stop();
        }
    }

    /** Checks that an unapproved cross-origin receiver only sees the preflight.
     * 허용하지 않은 교차 오리진 수신 서버에는 사전 요청만 도착하는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testModernReportDoesNotPostAfterDeniedPreflight() throws Exception {
        TestHttpServer server = new TestHttpServer();
        Queue queue = new Queue();
        CspReportSender sender = new CspReportSender(new ResourceFetcher(null, null, null), null, queue);
        try {
            server.routeFixed("/refused", new TestHttpServer.Response(204));
            server.start();
            String page = "http://127.0.0.1:36437/source";
            ContentSecurityPolicy policy = ContentSecurityPolicy.parse(Arrays.asList("script-src 'none'; report-to denied"),
                    Collections.<String>emptyList(), Arrays.asList("denied=\"" + server.url("/refused") + "\""), page);
            ContentSecurityPolicy.Violation violation = violation(policy);
            sender.queue(violation, event(violation, page, ""), Origin.of(page), null);
            queue.drain();
            Check.equal(1, server.count("/refused"), "only preflight reaches the destination");
            Check.equal("OPTIONS", server.requests().get(0).method, "the report POST is never sent");
            Check.equal(0, server.requests().get(0).body.length, "preflight exposes no violation payload");
        } finally {
            sender.close();
            server.stop();
        }
    }

    /** Clears queued work and permits later reports until the sender is disposed.
     * 대기 작업을 정리하고 전송기 폐기 전까지 새 보고를 허용한다.
     * @throws Exception on failure / 실패 시 */
    public void testClearAndCloseCancelQueuedReports() throws Exception {
        TestHttpServer server = new TestHttpServer();
        Queue queue = new Queue();
        CspReportSender sender = new CspReportSender(new ResourceFetcher(null, null, null), null, queue);
        try {
            server.routeFixed("/report", new TestHttpServer.Response(204));
            server.start();
            String page = server.url("/source");
            Origin origin = Origin.of(page);
            ContentSecurityPolicy.Violation violation = violation(ContentSecurityPolicy.parse(Arrays.asList("script-src 'none'; report-uri /report"), page));
            sender.queue(violation, event(violation, page, ""), origin, null);
            sender.clear();
            queue.drain();
            Check.equal(0, server.count("/report"), "clear suppresses previously queued requests");
            sender.queue(violation, event(violation, page, ""), origin, null);
            queue.drain();
            Check.equal(1, server.count("/report"), "the active sender receives new reports after clear");
            sender.queue(violation, event(violation, page, ""), origin, null);
            sender.close();
            sender.queue(violation, event(violation, page, ""), origin, null);
            queue.drain();
            Check.equal(1, server.count("/report"), "close cancels queued reports and suppresses later reports");
        } finally {
            sender.close();
            server.stop();
        }
    }

    /** Obtains one violation from a simulated compilation; no source is executed.
     * 실제 코드 실행 없이 모의 컴파일 판정에서 위반 하나를 얻는다.
     * @param policy policy being exercised / 검증할 정책
     * @return emitted policy violation / 생성한 정책 위반 */
    private static ContentSecurityPolicy.Violation violation(ContentSecurityPolicy policy) {
        final List<ContentSecurityPolicy.Violation> events = new ArrayList<ContentSecurityPolicy.Violation>();
        policy.checkScriptEvaluation("한글\n\"", new ContentSecurityPolicy.ViolationListener() {
            /** Collects the result. / 결과를 수집한다.
             * @param violation violated policy / 위반한 정책 */
            public void violated(ContentSecurityPolicy.Violation violation) {
                events.add(violation);
            }
        });
        return events.get(0);
    }

    /** Supplies a sanitized violation event suitable for the sender. / 전송기에 넣을 정제한 위반 이벤트를 만든다.
     * @param violation the policy violation / 정책 위반
     * @param page the sanitized document address / 정제한 문서 주소
     * @param source optional sanitized source / 선택적으로 정제한 원문 주소
     * @return event fields for reporting / 보고용 이벤트 필드 */
    private static SecurityPolicyViolationEvent event(ContentSecurityPolicy.Violation violation, String page, String source) {
        return new SecurityPolicyViolationEvent("securitypolicyviolation", true, false, true, page, "", violation.getResource(),
                violation.getEffectiveDirective(), violation.getOriginalPolicy(), source, violation.getSample(),
                violation.isReportOnly() ? "report" : "enforce", 200, 2, 6);
    }
}
