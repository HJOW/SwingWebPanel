package org.duckdns.hjow.swingwebpanel.dom;

import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** DOM event describing a Content Security Policy violation (CSP Level 3 §5.1).
 * 콘텐츠 보안 정책 위반을 설명하는 DOM 이벤트다(CSP Level 3 §5.1). */
public final class SecurityPolicyViolationEvent extends Event {
    /** The protected document address. / 보호받는 문서의 주소. */
    private final String documentUri;
    /** The protected document referrer. / 보호받는 문서의 참조 주소. */
    private final String referrer;
    /** The blocked address or behavior name. / 차단한 주소 또는 동작의 이름. */
    private final String blockedUri;
    /** The effective directive for the blocked operation. / 차단한 동작의 실효 지시어. */
    private final String effectiveDirective;
    /** The serialized policy responsible for the violation. / 위반한 정책의 직렬화 문자열. */
    private final String originalPolicy;
    /** The source address associated with the operation. / 동작과 관련된 원문 주소. */
    private final String sourceFile;
    /** The permitted source excerpt, or an empty string. / 공개할 수 있는 원문 발췌 또는 빈 문자열. */
    private final String sample;
    /** The CSP disposition, enforce or report. / CSP 정책의 처분인 enforce 또는 report. */
    private final String disposition;
    /** The HTTP status of the protected document, or zero. / 보호받는 문서의 HTTP 상태 코드 또는 0. */
    private final int statusCode;
    /** The one-based source line, or zero. / 1부터 시작하는 원문 줄 번호 또는 0. */
    private final long lineNumber;
    /** The one-based source column, or zero. / 1부터 시작하는 원문 열 번호 또는 0. */
    private final long columnNumber;

    /** Creates an event with the specified flags and read-only violation data.
     * 지정한 이벤트 플래그와 읽기 전용 위반 정보로 이벤트를 만든다.
     * @param type event type / 이벤트 종류
     * @param bubbles whether the event bubbles / 버블링 여부
     * @param cancelable whether the event can be cancelled / 취소 가능 여부
     * @param composed whether delivery crosses shadow boundaries / Shadow DOM 경계를 지나는지 여부
     * @param documentUri protected document address / 보호받는 문서 주소
     * @param referrer protected document referrer / 보호받는 문서 참조 주소
     * @param blockedUri blocked address or behavior name / 차단 주소 또는 동작 이름
     * @param effectiveDirective effective directive / 실효 지시어
     * @param originalPolicy serialized policy / 정책 직렬화 문자열
     * @param sourceFile source address / 원문 주소
     * @param sample allowed source excerpt / 공개 가능한 원문 발췌
     * @param disposition enforce or report / enforce 또는 report
     * @param statusCode protected document HTTP status or zero / 보호받는 문서의 HTTP 상태 또는 0
     * @param lineNumber source line or zero / 원문 줄 번호 또는 0
     * @param columnNumber source column or zero / 원문 열 번호 또는 0 */
    public SecurityPolicyViolationEvent(String type, boolean bubbles, boolean cancelable, boolean composed, String documentUri,
            String referrer, String blockedUri, String effectiveDirective, String originalPolicy, String sourceFile, String sample,
            String disposition, int statusCode, long lineNumber, long columnNumber) {
        super(type, bubbles, cancelable);
        setComposed(composed);
        this.documentUri = documentUri;
        this.referrer = referrer;
        this.blockedUri = blockedUri;
        this.effectiveDirective = effectiveDirective;
        this.originalPolicy = originalPolicy;
        this.sourceFile = sourceFile;
        this.sample = sample;
        this.disposition = disposition;
        this.statusCode = statusCode;
        this.lineNumber = lineNumber;
        this.columnNumber = columnNumber;
    }

    /** Creates sanitized fields for a DOM or network report from a browser policy violation.
     * 브라우저 정책 위반으로부터 정제한 DOM 또는 네트워크 보고 필드를 만든다.
     * @param violation policy violation / 정책 위반
     * @param documentUrl protected document or response URL / 보호하는 문서 또는 응답 URL
     * @param referrer protected document referrer / 보호 문서의 참조 주소
     * @param documentOrigin origin of the reporting context / 보고 문맥의 오리진
     * @param source source URL, or null when unavailable / 원문 URL. 알 수 없으면 null
     * @param status protected document response code / 보호 문서 응답 상태 코드
     * @param line source line or zero / 원문 줄 번호 또는 0
     * @param column source column or zero / 원문 열 번호 또는 0
     * @return event data for sending or dispatch / 전송 또는 전달할 이벤트 자료 */
    public static SecurityPolicyViolationEvent forViolation(ContentSecurityPolicy.Violation violation, String documentUrl,
            String referrer, Origin documentOrigin, String source, int status, int line, int column) {
        boolean sameOrigin = source != null && documentOrigin.isSameOrigin(Origin.of(source));
        return new SecurityPolicyViolationEvent("securitypolicyviolation", true, false, true, stripUrl(documentUrl), stripUrl(referrer),
                blockedResource(documentOrigin, violation.getResource()), violation.getEffectiveDirective(), violation.getOriginalPolicy(),
                sameOrigin ? stripUrl(source) : "", violation.getSample(), violation.isReportOnly() ? "report" : "enforce", status,
                sameOrigin ? line : 0, sameOrigin ? column : 0);
    }

    /** Keeps a same-origin request URL and limits cross-origin requests to their origin.
     * 같은 오리진의 요청 URL을 유지하며 교차 오리진 요청은 오리진까지 공개한다.
     * @param documentOrigin the protected document origin / 보호하는 문서 오리진
     * @param resource a URL or an inline operation marker / URL 또는 인라인 연산 표시
     * @return the report-safe blocked resource / 보고용 차단 리소스 */
    private static String blockedResource(Origin documentOrigin, String resource) {
        String scheme = UrlUtil.getScheme(resource);
        if (scheme == null) {
            return resource;
        }
        // 교차 오리진 리디렉션 주소의 경로와 질의를 공개하지 않는다.
        if ("http".equals(scheme) || "https".equals(scheme)) {
            Origin target = Origin.of(resource);
            if (!documentOrigin.isSameOrigin(target)) {
                return target.isOpaque() ? "" : target.serialize();
            }
        }
        return stripUrl(resource);
    }

    /** Strips credentials and fragments from HTTP(S) addresses; serializes other URLs by scheme alone.
     * HTTP(S) 주소에서 자격 증명과 프래그먼트를 빼며 다른 URL은 스킴만 기록한다.
     * @param address input address / 입력 주소
     * @return an address for the report, or an empty string / 보고용 주소 또는 빈 문자열 */
    private static String stripUrl(String address) {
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

    /** Returns the protected document address. / 보호받는 문서 주소를 반환한다.
     * @return the address / 주소 */
    public String getDocumentUri() {
        return documentUri;
    }

    /** Returns the protected document referrer. / 보호받는 문서 참조 주소를 반환한다.
     * @return the referrer / 참조 주소 */
    public String getReferrer() {
        return referrer;
    }

    /** Returns the blocked address or behavior name. / 차단 주소 또는 동작 이름을 반환한다.
     * @return the blocked resource / 차단 리소스 */
    public String getBlockedUri() {
        return blockedUri;
    }

    /** Returns the effective directive. / 실효 지시어를 반환한다.
     * @return the directive name / 지시어 이름 */
    public String getEffectiveDirective() {
        return effectiveDirective;
    }

    /** Returns the specified policy text. / 정책 문자열을 반환한다.
     * @return the serialized policy / 직렬화한 정책 */
    public String getOriginalPolicy() {
        return originalPolicy;
    }

    /** Returns the source address. / 원문 주소를 반환한다.
     * @return the address / 주소 */
    public String getSourceFile() {
        return sourceFile;
    }

    /** Returns the available source excerpt. / 공개 가능한 원문 발췌를 반환한다.
     * @return the sample / 발췌 문자열 */
    public String getSample() {
        return sample;
    }

    /** Returns the disposition of the violated policy. / 위반한 정책의 처분을 반환한다.
     * @return enforce or report / enforce 또는 report */
    public String getDisposition() {
        return disposition;
    }

    /** Returns the protected document status. / 보호받는 문서의 상태를 반환한다.
     * @return the status code / 상태 코드 */
    public int getStatusCode() {
        return statusCode;
    }

    /** Returns the source line. / 원문 줄 번호를 반환한다.
     * @return the line or zero / 줄 번호 또는 0 */
    public long getLineNumber() {
        return lineNumber;
    }

    /** Returns the source column. / 원문 열 번호를 반환한다.
     * @return the column or zero / 열 번호 또는 0 */
    public long getColumnNumber() {
        return columnNumber;
    }
}
