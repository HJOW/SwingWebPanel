package org.duckdns.hjow.swingwebpanel.js.host;

import java.util.concurrent.RejectedExecutionException;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.SecurityPolicyViolationEvent;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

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
        String source = realm.getCallSourceName();
        // 외부 오리진의 스크립트 위치는 문서 스크립트에 공개하지 않는다.
        boolean sameOrigin = Origin.of(page.getDocument().getOriginUrl()).isSameOrigin(Origin.of(source));
        enqueue(violation, null, sameOrigin ? stripUrl(source) : "", sameOrigin ? realm.getCallLine() : 0,
                sameOrigin ? realm.getCallColumn() : 0);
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
     * @param source report-safe source address / 보고용 원문 주소
     * @param line source line or zero / 원문 줄 번호 또는 0
     * @param column source column or zero / 원문 열 번호 또는 0 */
    private void enqueue(ContentSecurityPolicy.Violation violation, final Element element, String source, int line, int column) {
        HostEnvironment environment = page.getEnvironment();
        Scheduler queue = environment.getScheduler();
        // 문서 큐가 없는 테스트용 호스트나 폐기 상태에서는 DOM 작업을 예약할 수 없다.
        if (queue == null || page.isDisposed()) {
            return;
        }
        final Document document = page.getDocument();
        final SecurityPolicyViolationEvent event = new SecurityPolicyViolationEvent("securitypolicyviolation", true, false, true,
                stripUrl(document.getUrl()), stripUrl(environment.getReferrer()), blockedResource(document, violation.getResource()),
                violation.getEffectiveDirective(), violation.getOriginalPolicy(), source, violation.getSample(),
                violation.isReportOnly() ? "report" : "enforce", environment.getDocumentStatus(), line, column);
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

    /** Keeps a same-origin request URL and limits cross-origin requests to their origin.
     * 같은 오리진의 요청 URL을 유지하며 교차 오리진 요청은 오리진만 공개한다.
     * @param document the protected document / 보호받는 문서
     * @param resource a URL or an inline operation marker / URL 또는 인라인 연산 표시
     * @return the report-safe blocked resource / 보고용 차단 리소스 */
    private static String blockedResource(Document document, String resource) {
        String scheme = UrlUtil.getScheme(resource);
        if (scheme == null) {
            return resource;
        }
        // 교차 오리진 리디렉션 주소의 경로와 질의를 문서 스크립트에 공개하지 않는다.
        if ("http".equals(scheme) || "https".equals(scheme)) {
            Origin target = Origin.of(resource);
            if (!Origin.of(document.getOriginUrl()).isSameOrigin(target)) {
                return target.isOpaque() ? "" : target.serialize();
            }
        }
        return stripUrl(resource);
    }

    /** Strips credentials and fragments from HTTP(S) addresses and returns only the scheme of other URLs.
     * HTTP(S) 주소에서는 자격 증명과 프래그먼트를 제거하며 다른 URL은 스킴만 반환한다.
     * @param address input address / 입력 주소
     * @return an address safe for the report or an empty string / 보고용 주소 또는 빈 문자열 */
    static String stripUrl(String address) {
        String scheme = UrlUtil.getScheme(address);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            return scheme == null ? "" : scheme;
        }
        try {
            UrlUtil.Parts url = UrlUtil.parse(UrlUtil.normalize(address));
            return UrlUtil.toString(new UrlUtil.Parts(url.scheme, url.hasAuthority, null, url.host, url.port, url.path, url.query, null));
        } catch (IllegalArgumentException invalid) {
            return "";
        }
    }
}
