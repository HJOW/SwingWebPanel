package org.duckdns.hjow.swingwebpanel.js.worker;

import org.duckdns.hjow.swingwebpanel.dom.SecurityPolicyViolationEvent;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** Delivers CSP violations using the worker's own response and event queue.
 * 워커 자신의 응답과 이벤트 대기열을 사용해 CSP 위반을 전달한다. */
final class WorkerSecurityViolations {
    /** Worker that owns the violation events. / 위반 이벤트를 소유한 워커. */
    private final WorkerScope scope;
    /** Requested address of the entry script, before any redirect. / 리디렉션 전에 요청한 진입 스크립트 주소. */
    private final String entryUrl;
    /** Final response URL of the protected script. / 보호하는 스크립트의 최종 응답 주소. */
    private final String responseUrl;
    /** Origin of the protected global. / 보호하는 전역의 오리진. */
    private final Origin origin;
    /** HTTP status of the protected response. / 보호하는 응답의 HTTP 상태. */
    private final int status;

    /** Creates a listener factory for a worker's response. / 워커 응답에 연결된 리스너 생성기를 만든다.
     * @param scope the protected worker / 보호하는 워커
     * @param entryUrl original entry address / 최초 진입 주소
     * @param responseUrl final entry address / 최종 진입 주소
     * @param status entry HTTP status or zero / 진입 HTTP 상태 또는 0 */
    WorkerSecurityViolations(WorkerScope scope, String entryUrl, String responseUrl, int status) {
        this.scope = scope;
        this.entryUrl = entryUrl;
        this.responseUrl = responseUrl;
        this.origin = Origin.of(responseUrl);
        this.status = status;
    }

    /** Captures the script position on the worker thread before a request can leave it.
     * 요청이 워커 스레드를 벗어나기 전에 스크립트 위치를 확보한다.
     * @return listener with the captured source location / 원문 위치를 확보한 리스너 */
    ContentSecurityPolicy.ViolationListener capture() {
        JsRealm realm = scope.getRealm();
        String source = realm.getCallSourceName();
        final String sourceFile = responseUrl.equals(source) ? entryUrl : source;
        final int line = realm.getCallLine();
        final int column = realm.getCallColumn();
        return new ContentSecurityPolicy.ViolationListener() {
            public void violated(ContentSecurityPolicy.Violation violation) {
                enqueue(violation, sourceFile, line, column);
            }
        };
    }

    /** Passes safe report fields to transport and queues the corresponding worker event.
     * 주소를 정제해 보고 전송에 넘기고 워커 이벤트를 예약한다.
     * @param violation violated policy and resource / 위반한 정책과 리소스
     * @param sourceFile requested source address if available / 요청한 원문 주소
     * @param line source line or zero / 원문 줄 번호 또는 0
     * @param column source column or zero / 원문 열 번호 또는 0 */
    private void enqueue(ContentSecurityPolicy.Violation violation, String sourceFile, int line, int column) {
        if (!scope.isActive()) {
            return;
        }
        final SecurityPolicyViolationEvent event = SecurityPolicyViolationEvent.forViolation(violation, responseUrl, "",
                origin, sourceFile, status, line, column);
        // 이미 수집한 보고는 컴포넌트가 전송하며 전역 이벤트는 워커 종료 시 버린다.
        if (!violation.getReportEndpoints().isEmpty()) {
            scope.getEnvironment().reportSecurityPolicyViolation(violation, event, origin);
        }
        scope.schedule(new Runnable() {
            public void run() {
                scope.getGlobal().dispatchTrustedEvent(event);
            }
        }, 0);
    }
}
