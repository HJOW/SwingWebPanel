package org.duckdns.hjow.swingwebpanel.js.host;

import java.util.concurrent.RejectedExecutionException;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.SecurityPolicyViolationEvent;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** Queues document-owned CSP violation events with report-safe URLs.
 * 보고용으로 정제한 주소와 함께 문서 소유의 CSP 위반 이벤트를 예약한다. */
final class PageSecurityViolations implements ContentSecurityPolicy.ViolationListener, Document.StyleViolationListener {
    /** The protected document's script host. / 보호받는 문서의 스크립트 호스트. */
    private final PageScripts page;

    /** Uses the document task queue of the protected page. / 보호받는 페이지의 문서 작업 큐를 사용한다.
     * @param page the protected host / 보호받는 호스트 */
    PageSecurityViolations(PageScripts page) {
        this.page = page;
    }

    /** Queues a violation of a string compilation operation on the document.
     * 문자열 컴파일 동작의 위반을 문서에 전달하도록 예약한다.
     * @param violation policy violation / 정책 위반 */
    public void violated(ContentSecurityPolicy.Violation violation) {
        JsRealm realm = page.getRealm();
        enqueue(violation, null, realm.getCallSourceName(), realm.getCallLine(), realm.getCallColumn());
    }

    /** Queues an element's style violation. / 요소의 스타일 위반 이벤트를 예약한다.
     * @param element element owning the inline element or attribute source / 인라인 요소나 속성 원문의 소유 요소
     * @param violation policy violation / 정책 위반 */
    public void violated(Element element, ContentSecurityPolicy.Violation violation) {
        enqueue(violation, element, "", 0, 0);
    }

    /** Gets a listener that attempts delivery on the affected element. / 영향을 받은 요소에 전달하도록 리스너를 만든다.
     * @param element the affected element / 영향을 받은 요소
     * @return the policy listener for this element / 요소에 연결된 정책 리스너 */
    ContentSecurityPolicy.ViolationListener at(final Element element) {
        return new ContentSecurityPolicy.ViolationListener() {
            /** Queues violation delivery to the affected element. / 영향을 받은 요소에 위반 전달을 예약한다.
             * @param violation policy violation / 정책 위반 */
            public void violated(ContentSecurityPolicy.Violation violation) {
                PageSecurityViolations.this.violated(element, violation);
            }
        };
    }

    /** Captures the violation data now and queues delivery after the current document task.
     * 위반 정보를 현재 시점에 보관하고 현재 문서 작업 이후의 전달을 예약한다.
     * @param violation policy violation / 정책 위반
     * @param element affected element or null / 영향을 받은 요소 또는 null
     * @param source source address / 원문 주소
     * @param line source line or zero / 원문 줄 번호 또는 0
     * @param column source column or zero / 원문 열 번호 또는 0 */
    private void enqueue(ContentSecurityPolicy.Violation violation, final Element element, String source, int line, int column) {
        HostEnvironment environment = page.getEnvironment();
        if (page.isDisposed()) {
            return;
        }
        final Document document = page.getDocument();
        Origin origin = Origin.of(document.getOriginUrl());
        final SecurityPolicyViolationEvent event = SecurityPolicyViolationEvent.forViolation(violation, document.getUrl(),
                environment.getReferrer(), origin, source, environment.getDocumentStatus(), line, column);
        // 생성한 네트워크 보고는 문서 이벤트 수명과 별도로 컴포넌트에 맡긴다.
        if (!violation.getReportEndpoints().isEmpty()) {
            environment.reportSecurityPolicyViolation(violation, event, origin);
        }
        Scheduler queue = environment.getScheduler();
        if (queue == null) {
            return;
        }
        try {
            queue.post(new Runnable() {
                /** Delivers to the element if it is still connected to this document. / 같은 문서에 연결된 요소로 전달한다.
                 * 분리했으면 문서에 전달한다. */
                public void run() {
                    if (!page.isDisposed()) {
                        page.dispatchTrustedEvent(element != null && element.getRootNode() == document ? element : document, event);
                    }
                }
            }, 0);
        } catch (RejectedExecutionException full) {
            // 문서 큐 한도에 도달해도 본래 리소스의 허용·차단 결과는 바꾸지 않는다.
        }
    }

}
