package org.duckdns.hjow.swingwebpanel.dom;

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
