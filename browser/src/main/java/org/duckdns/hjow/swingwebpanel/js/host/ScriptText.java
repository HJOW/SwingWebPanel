package org.duckdns.hjow.swingwebpanel.js.host;

import org.duckdns.hjow.swingwebpanel.net.CrossOriginPolicy;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;

/**
 * The text of a fetched script together with the URL that finally served it. The final URL differs from the requested one after a
 * redirect, and relative specifiers inside a module resolve against it (the module's base URL), while the module keeps the requested URL
 * as its identity in the module map.
 * <p>
 * 가져온 스크립트의 텍스트와 그것을 최종적으로 제공한 URL. 최종 URL은 리디렉션 뒤에는 요청한 URL과 다르며, 모듈 안의 상대 지정자는 이 URL
 * (모듈의 기준 URL)을 기준으로 해석한다. 모듈은 모듈 맵에서 요청한 URL을 자기 식별자로 유지한다.
 */
public final class ScriptText {

    /**
     * The script source text.
     * <p>
     * 스크립트 원문.
     */
    private final String text;

    /**
     * The URL that served the text (after redirects).
     * <p>
     * 텍스트를 제공한 URL(리디렉션 뒤).
     */
    private final String url;

    /** The final response policy used for worker entry scripts. / 워커 진입 스크립트에 쓰는 최종 응답 정책. */
    private final CrossOriginPolicy crossOriginPolicy;
    /** Effective referrer policy for descendant module fetches. / 다음 모듈 의존 요청에 적용하는 참조 정책. */
    private final String referrerPolicy;
    /** Policy established by a worker entry response, or null. / 워커 진입 응답이 정한 정책 또는 null. */
    private final ContentSecurityPolicy workerPolicy;
    /** Status of the HTTP response, or zero for other sources. / HTTP 응답 상태. 다른 원문에는 0이다. */
    private final int httpStatus;
    /** Optional maximum scope from a Service Worker entry response. / Service Worker 진입 응답의 선택 최대 스코프. */
    private final String serviceWorkerAllowed;
    /** Optional digest of the received bytes, retained for Service Worker updates. / Service Worker 갱신에 보관하는 수신 바이트의 선택 해시. */
    private final byte[] fingerprint;

    /**
     * Creates the value.
     * <p>
     * 값을 만든다.
     *
     * @param text the source text, not null / 원문(null 불가)
     * @param url  the final URL, not null / 최종 URL(null 불가)
     */
    public ScriptText(String text, String url) {
        this(text, url, CrossOriginPolicy.NONE);
    }

    /**
     * Creates a script response with the final origin policies.
     * <p>
     * 최종 오리진 정책을 담은 스크립트 응답을 만든다.
     *
     * @param text the source text / 원문
     * @param url the final URL / 최종 URL
     * @param policy the response policy / 응답 정책
     */
    public ScriptText(String text, String url, CrossOriginPolicy policy) {
        this(text, url, policy, "");
    }

    /** Creates a script response with origin and referrer policies. / 오리진과 참조 정책을 보관한 스크립트 응답을 만든다.
     * @param text source text / 원문
     * @param url final URL / 최종 URL
     * @param policy origin policies of the response / 응답의 오리진 정책
     * @param referrerPolicy effective referrer policy / 유효 참조 정책 */
    public ScriptText(String text, String url, CrossOriginPolicy policy, String referrerPolicy) {
        this(text, url, policy, referrerPolicy, null);
    }

    /** Creates a worker response with its independent policy. / 워커의 독립 정책을 포함한 응답을 만든다.
     * @param text source text / 원문
     * @param url final URL / 최종 URL
     * @param policy response origin policies / 응답의 오리진 정책
     * @param referrerPolicy effective referrer policy / 유효 참조 정책
     * @param workerPolicy policy for the worker or null / 워커의 정책 또는 null */
    public ScriptText(String text, String url, CrossOriginPolicy policy, String referrerPolicy, ContentSecurityPolicy workerPolicy) {
        this(text, url, policy, referrerPolicy, workerPolicy, 0);
    }

    /** Stores the worker CSP and status with the fetched response. / 가져온 응답의 워커 CSP와 상태를 보관한다.
     * @param text source text / 원문
     * @param url final URL / 최종 URL
     * @param policy response origin policies / 응답의 오리진 정책
     * @param referrerPolicy effective referrer policy / 유효 참조 정책
     * @param workerPolicy policy for the worker or null / 워커의 정책 또는 null
     * @param httpStatus HTTP status or zero / HTTP 상태 또는 0 */
    public ScriptText(String text, String url, CrossOriginPolicy policy, String referrerPolicy, ContentSecurityPolicy workerPolicy,
            int httpStatus) {
        this(text, url, policy, referrerPolicy, workerPolicy, httpStatus, null);
    }

    /** Stores the response policies, status and optional Service Worker maximum scope. / 응답 정책과 상태 및 선택 Service Worker 최대 스코프를 저장한다. */
    public ScriptText(String text, String url, CrossOriginPolicy policy, String referrerPolicy, ContentSecurityPolicy workerPolicy,
            int httpStatus, String serviceWorkerAllowed) {
        this(text, url, policy, referrerPolicy, workerPolicy, httpStatus, serviceWorkerAllowed, null);
    }

    /** Stores all response details including an optional exact-source fingerprint. / 원본 바이트의 선택 해시와 응답 정보를 저장한다. */
    private ScriptText(String text, String url, CrossOriginPolicy policy, String referrerPolicy, ContentSecurityPolicy workerPolicy,
            int httpStatus, String serviceWorkerAllowed, byte[] fingerprint) {
        if (text == null || url == null) {
            throw new IllegalArgumentException("text and url must not be null");
        }
        this.text = text;
        this.url = url;
        this.crossOriginPolicy = policy;
        this.referrerPolicy = referrerPolicy;
        this.workerPolicy = workerPolicy;
        this.httpStatus = httpStatus;
        this.serviceWorkerAllowed = serviceWorkerAllowed;
        this.fingerprint = fingerprint;
    }

    /** Tracks source byte changes without holding an extra copy of the response body. / 응답 본문을 추가로 복사하지 않고 원본 바이트 변경을 추적한다. */
    public ScriptText withFingerprint(byte[] body) {
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(body);
            return new ScriptText(text, url, crossOriginPolicy, referrerPolicy, workerPolicy, httpStatus, serviceWorkerAllowed, hash);
        } catch (java.security.NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("Cannot identify script source bytes", unavailable);
        }
    }

    /** Compares verifiable response bytes and final URLs, falling back to decoded text if required by a test host. / 응답 바이트와 최종 URL을 비교하며 시험 호스트에서 필요하면 디코딩한 원문을 비교한다. */
    public boolean sameSource(ScriptText other) {
        return other != null && url.equals(other.url) && (fingerprint != null && other.fingerprint != null
                ? java.util.Arrays.equals(fingerprint, other.fingerprint) : text.equals(other.text));
    }

    /**
     * Returns the source text.
     * <p>
     * 원문을 반환한다.
     *
     * @return the text / 원문
     */
    public String getText() {
        return text;
    }

    /**
     * Returns the final URL.
     * <p>
     * 최종 URL을 반환한다.
     *
     * @return the URL / URL
     */
    public String getUrl() {
        return url;
    }

    /**
     * Returns the parsed policy from the final response headers.
     * <p>
     * 최종 응답 헤더에서 파싱한 정책을 반환한다.
     *
     * @return the policy / 정책
     */
    public CrossOriginPolicy getCrossOriginPolicy() {
        return crossOriginPolicy;
    }

    /** Returns the policy for requests made by this script. / 이 스크립트가 시작하는 요청의 참조 정책을 반환한다.
     * @return effective policy keyword or empty default / 유효 정책 키워드 또는 빈 기본값 */
    public String getReferrerPolicy() {
        return referrerPolicy;
    }

    /** Returns policy carried by a worker's own script response. / 워커 스크립트 응답이 전달한 정책을 반환한다.
     * @return policy or null / 정책 또는 null */
    public ContentSecurityPolicy getWorkerPolicy() {
        return workerPolicy;
    }

    /** Returns the script response's HTTP status. / 스크립트의 HTTP 응답 상태를 반환한다.
     * @return HTTP status or zero if unavailable / HTTP 상태. 확인할 수 없으면 0 */
    public int getHttpStatus() {
        return httpStatus;
    }

    /** Returns the service worker's maximum scope header or null. / Service Worker의 최대 스코프 헤더 또는 null을 반환한다. */
    public String getServiceWorkerAllowed() {
        return serviceWorkerAllowed;
    }
}
