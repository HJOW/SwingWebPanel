package org.duckdns.hjow.swingwebpanel.net;

import java.io.UnsupportedEncodingException;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.duckdns.hjow.swingwebpanel.dom.SecurityPolicyViolationEvent;
import org.duckdns.hjow.swingwebpanel.js.text.JsonText;

/** Delivers CSP reports through the component's network executor. / 컴포넌트의 네트워크 실행기에서 CSP 보고를 전송한다. */
public final class CspReportSender {
    /** Shared component fetcher. / 컴포넌트 공용 가져오기 객체. */
    private final ResourceFetcher fetcher;
    /** Cookie store used only for same-origin reports. / 동일 오리진 보고에만 사용하는 쿠키 저장소. */
    private final CookieStore cookies;
    /** Bounded network executor owned by the component. / 컴포넌트가 소유한 제한 네트워크 실행기. */
    private final Executor workers;
    /** Endpoints that returned HTTP 410 for a policy, guarded by this sender. / 정책별로 HTTP 410을 응답한 목적지. 전송기가 잠근다. */
    private final WeakHashMap<Object, Set<String>> removed = new WeakHashMap<Object, Set<String>>();
    /** Current report lifetime token, guarded by this sender. / 현재 보고 수명 토큰. 전송기가 잠근다. */
    private CancelToken lifetime = new CancelToken();
    /** Whether the sender was permanently stopped, guarded by this sender. / 전송기의 영구 중지 여부. 전송기가 잠근다. */
    private boolean closed;

    /** Creates a report sender with the component's fetcher and worker executor.
     * 컴포넌트의 가져오기 객체와 작업 실행기로 보고 전송기를 만든다.
     * @param fetcher shared fetcher / 공용 가져오기 객체
     * @param cookies cookie store, or null / 쿠키 저장소 또는 null
     * @param workers executor for network work / 네트워크 작업 실행기 */
    public CspReportSender(ResourceFetcher fetcher, CookieStore cookies, Executor workers) {
        this.fetcher = fetcher;
        this.cookies = cookies;
        this.workers = workers;
    }

    /** Queues an immutable violation payload for the configured destinations.
     * 설정된 목적지에 보낼 불변 위반 페이로드의 전송을 예약한다.
     * @param violation the violated policy and report configuration / 위반 정책과 보고 설정
     * @param event already sanitized report fields / 정제한 보고 필드
     * @param origin the origin of the protected context / 보호 문맥의 오리진
     * @param userAgent component user agent / 컴포넌트 User-Agent */
    public void queue(final ContentSecurityPolicy.Violation violation, SecurityPolicyViolationEvent event, final Origin origin, final String userAgent) {
        if (violation.getReportEndpoints().isEmpty()) {
            return;
        }
        final CancelToken token;
        synchronized (this) {
            if (closed) {
                return;
            }
            token = lifetime;
        }
        final boolean modern = violation.usesReportingApi();
        final String type = modern ? "application/reports+json" : "application/csp-report";
        final String body = payload(event, modern);
        final String reportUrl = event.getDocumentUri();
        final long queuedAt = System.currentTimeMillis();
        try {
            workers.execute(new Runnable() {
                /** Sends the report to each eligible endpoint in policy order. / 정책 순서의 허용 목적지에 보고를 전송한다. */
                public void run() {
                    String message = modern ? envelope(reportUrl, body, queuedAt) : body;
                    // 취소나 410 이후의 목적지에 후속 보고를 보내지 않는다.
                    for (String endpoint : violation.getReportEndpoints()) {
                        if (!eligible(violation, endpoint, token)) {
                            continue;
                        }
                        ResourceRequest request = new ResourceRequest(endpoint).setMethod("POST").setBody(utf8(message), type)
                                .setPurpose(modern ? RequestPurpose.CSP_REPORT_CORS : RequestPurpose.CSP_REPORT).setCancelToken(token)
                                .setUserAgent(userAgent).setCookies(cookies).setInitiator(origin).setSameOriginCredentialsOnly(true);
                        ResourceResponse response = fetcher.fetch(request);
                        if (modern && response.getFailureKind() == FailureKind.NONE && response.getStatus() == 410) {
                            remove(violation, endpoint, token);
                        }
                    }
                }
            });
        } catch (RejectedExecutionException full) {
            // 컴포넌트 종료나 대기열 포화는 문서의 원래 동작에 영향을 주지 않는다.
        }
    }

    /** Cancels queued and active reports while allowing future documents to report. / 대기·전송 보고를 취소하며 이후 문서의 보고는 허용한다. */
    public void clear() {
        reset(false);
    }

    /** Permanently stops this sender and cancels pending reports. / 전송기를 영구 중지하고 대기 중인 보고를 취소한다. */
    public void close() {
        reset(true);
    }

    /** Retires the current reporting lifetime without disconnecting under the sender lock.
     * 전송기 잠금 밖에서 연결을 닫도록 현재 보고 수명을 교체한다.
     * @param permanently whether to prevent later reports / 이후 보고도 금지할지 여부 */
    private void reset(boolean permanently) {
        CancelToken previous;
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = permanently;
            previous = lifetime;
            lifetime = new CancelToken();
            removed.clear();
        }
        previous.cancel();
    }

    /** Checks that the queued work and its endpoint are still eligible. / 대기 작업과 목적지가 아직 유효한지 검사한다.
     * @param violation report context / 보고 문맥
     * @param endpoint delivery address / 전송 주소
     * @param token queued lifetime / 대기 작업의 수명 토큰
     * @return true when this report may be sent / 보고를 보낼 수 있으면 true */
    private synchronized boolean eligible(ContentSecurityPolicy.Violation violation, String endpoint, CancelToken token) {
        Set<String> entries = removed.get(violation.reportingScope());
        return !closed && token == lifetime && (entries == null || !entries.contains(endpoint));
    }

    /** Records an explicit removal response for a modern endpoint. / 현대 보고 목적지의 명시적 제거 응답을 기록한다.
     * @param violation report context / 보고 문맥
     * @param endpoint delivery address / 전송 주소
     * @param token queued lifetime / 대기 작업의 수명 토큰 */
    private synchronized void remove(ContentSecurityPolicy.Violation violation, String endpoint, CancelToken token) {
        if (!eligible(violation, endpoint, token)) {
            return;
        }
        Object policy = violation.reportingScope();
        Set<String> entries = removed.get(policy);
        if (entries == null) {
            entries = new HashSet<String>();
            removed.put(policy, entries);
        }
        entries.add(endpoint);
    }

    /** Serializes the violation fields for one of the two CSP transports.
     * 두 CSP 전송 방식 중 하나로 위반 필드를 직렬화한다.
     * @param data sanitized immutable violation fields / 정제한 불변 위반 필드
     * @param modern true for a Reporting API body / Reporting API 본문이면 true
     * @return the JSON object or legacy wrapper / JSON 객체 또는 이전 형식의 래퍼 */
    private static String payload(SecurityPolicyViolationEvent data, boolean modern) {
        StringBuilder out = new StringBuilder();
        out.append(modern ? "{" : "{\"csp-report\":{");
        string(out, modern ? "documentURL" : "document-uri", data.getDocumentUri(), true);
        string(out, "referrer", data.getReferrer(), false);
        string(out, modern ? "blockedURL" : "blocked-uri", data.getBlockedUri(), false);
        string(out, modern ? "effectiveDirective" : "effective-directive", data.getEffectiveDirective(), false);
        if (!modern) {
            string(out, "violated-directive", data.getEffectiveDirective(), false);
        }
        string(out, modern ? "originalPolicy" : "original-policy", data.getOriginalPolicy(), false);
        string(out, "disposition", data.getDisposition(), false);
        string(out, modern ? "sample" : "script-sample", data.getSample(), false);
        out.append(modern ? ",\"statusCode\":" : ",\"status-code\":").append(data.getStatusCode());
        String source = data.getSourceFile();
        // 이전 보고에서는 원문 위치가 없으면 세 필드를 생략하며 현대 보고에서는 null을 쓴다.
        if (source != null && source.length() != 0) {
            string(out, modern ? "sourceFile" : "source-file", source, false);
            out.append(modern ? ",\"lineNumber\":" : ",\"line-number\":").append(data.getLineNumber());
            out.append(modern ? ",\"columnNumber\":" : ",\"column-number\":").append(data.getColumnNumber());
        } else if (modern) {
            out.append(",\"sourceFile\":null,\"lineNumber\":null,\"columnNumber\":null");
        }
        return out.append(modern ? "}" : "}}").toString();
    }

    /** Serializes a string field with correct escaping and optional initial comma.
     * 문자열 필드를 올바르게 이스케이프하고 첫 필드 이후부터 쉼표를 붙인다.
     * @param out destination / 출력 대상
     * @param key the JSON field name / JSON 필드명
     * @param value the field value / 필드 값
     * @param first true for the first field / 첫 필드이면 true */
    private static void string(StringBuilder out, String key, String value, boolean first) {
        if (!first) {
            out.append(',');
        }
        out.append('"').append(key).append("\":").append(JsonText.quoteWellFormed(value == null ? "" : value));
    }

    /** Wraps one CSP violation in a Reporting API JSON array. / CSP 위반 하나를 Reporting API JSON 배열로 감싼다.
     * @param reportUrl sanitized initiating URL / 정제한 시작 URL
     * @param body serialized violation body / 직렬화한 위반 본문
     * @param queuedAt report enqueue timestamp in milliseconds / 보고 예약 시각(밀리초)
     * @return serialized report list / 직렬화한 보고 목록 */
    private static String envelope(String reportUrl, String body, long queuedAt) {
        return "[{\"age\":" + Math.max(0L, System.currentTimeMillis() - queuedAt) + ",\"type\":\"csp-violation\",\"url\":"
                + JsonText.quoteWellFormed(reportUrl) + ",\"body\":" + body + "}]";
    }

    /** Encodes the report as UTF-8 on Java 6. / Java 6에서 보고를 UTF-8로 인코딩한다.
     * @param value serialized report / 직렬화한 보고
     * @return UTF-8 report body / UTF-8 보고 본문 */
    private static byte[] utf8(String value) {
        try {
            return value.getBytes("UTF-8");
        } catch (UnsupportedEncodingException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
