package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.content.ContentClassifier;
import org.duckdns.hjow.swingwebpanel.ScriptExecutionPolicy;
import org.duckdns.hjow.swingwebpanel.content.ContentKind;
import org.duckdns.hjow.swingwebpanel.net.BlobUrlStore;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.CrossOriginPolicy;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.RequestDocument;
import org.duckdns.hjow.swingwebpanel.net.RequestHeaders;

/**
 * Immutable request settings for subresources of one navigation. It deliberately retains no NavigationRequest, progress
 * sink, session or previous snapshot, so repeated refreshes cannot retain a chain of old pages.
 * <p>한 이동의 하위 리소스용 불변 요청 설정. 이동 요청·진행 콜백·세션·이전 스냅샷을 보관하지 않아 새로고침으로 과거 페이지가 연결되어 남지 않는다.
 */
final class PageRequestContext {
    /** User agent captured at navigation start. / 이동 시작 때의 User-Agent. */
    final String userAgent;
    /** Private copy of request headers. / 요청 헤더의 독립 복사본. */
    private final RequestHeaders headers;
    /** Bypasses caches for every resource in this navigation. / 이 이동의 모든 리소스에서 캐시를 우회한다. */
    final boolean force;
    /** The policies of the document issuing subresource requests. / 하위 리소스를 요청하는 문서의 정책. */
    final CrossOriginPolicy crossOriginPolicy;
    /** Enforced fetch policies of the requesting document. / 하위 리소스를 요청하는 문서의 가져오기 적용 정책. */
    final ContentSecurityPolicy contentSecurityPolicy;
    /** Host CSP captured with the navigation. / 탐색과 함께 확보한 호스트 CSP. */
    final String hostContentSecurityPolicy;
    /** Script execution restrictions captured with the navigation. / 탐색에 확보한 스크립트 실행 제한. */
    final ScriptExecutionPolicy scriptExecutionPolicy;
    /** Captured bytes for the generated document of a media object. / 미디어 객체의 생성 문서에 확보한 바이트. */
    final BlobUrlStore.Entry documentMedia;
    /** Original response of a standalone media document, if available. / 있으면 독립 미디어 문서의 원 응답. */
    final StandaloneMedia standaloneMedia;
    /** Document information carried by subresource requests. / 하위 리소스가 전달할 문서 정보. */
    final RequestDocument requestDocument;

    /**
     * Captures settings, using defaults for documents attached by standalone tests or custom loaders.
     * <p>설정을 복사하며 독립 시험이나 사용자 로더로 붙인 문서는 기본값을 쓴다.
     * @param request navigation request, or null / 이동 요청 또는 null
     */
    PageRequestContext(NavigationRequest request) {
        this(request, CrossOriginPolicy.NONE);
    }

    /**
     * Captures request settings and the committed response policies.
     * <p>
     * 요청 설정과 확정 응답의 정책을 복사한다.
     *
     * @param request navigation request or null / 이동 요청 또는 null
     * @param policy the parsed response policy / 응답에서 읽은 정책
     */
    PageRequestContext(NavigationRequest request, CrossOriginPolicy policy) {
        this(request, policy, null, null, request == null ? null : request.getUrl());
    }

    /** Captures the finalized document's resource settings. / 확정한 문서의 리소스 설정을 복사한다.
     * @param request navigation settings or null / 이동 설정 또는 null
     * @param snapshot page with final response headers / 최종 응답 헤더가 있는 페이지 */
    PageRequestContext(NavigationRequest request, PageSnapshot snapshot) {
        this(request, snapshot.getCrossOriginPolicy(), snapshot.getContentSecurityPolicy(), snapshot.standaloneMedia(), snapshot.getUrl());
    }

    /** Copies navigation data and both response policy types. / 이동 자료와 두 종류의 응답 정책을 복사한다.
     * @param request navigation settings or null / 이동 설정 또는 null
     * @param policy the parsed cross-origin policy / 파싱한 교차 오리진 정책
     * @param csp enforced content policy or null / 콘텐츠 적용 정책 또는 null
     * @param standaloneMedia original media response or null / 미디어 원 응답 또는 null
     * @param documentUrl address supplying diagnostics / 진단에 사용할 문서 주소 */
    private PageRequestContext(NavigationRequest request, CrossOriginPolicy policy, ContentSecurityPolicy csp,
            StandaloneMedia standaloneMedia, String documentUrl) {
        userAgent = request == null ? BrowserSession.DEFAULT_USER_AGENT : request.getUserAgent();
        headers = request == null ? new RequestHeaders() : request.getHeaders().copy();
        force = request != null && request.isForce();
        crossOriginPolicy = policy;
        contentSecurityPolicy = csp;
        this.standaloneMedia = standaloneMedia;
        requestDocument = request == null ? null : request.requestDocument(documentUrl);
        hostContentSecurityPolicy = request == null ? "" : request.getHostContentSecurityPolicy();
        scriptExecutionPolicy = request == null ? ScriptExecutionPolicy.DEFAULT : request.getScriptExecutionPolicy();
        BlobUrlStore.Entry entry = request == null ? null : request.getBlobUrlEntry();
        ContentKind kind = entry == null ? null : ContentClassifier.kindOfMime(entry.getMimeType(), standaloneMedia != null && standaloneMedia.pdf != null);
        documentMedia = kind == ContentKind.IMAGE || kind == ContentKind.AUDIO || kind == ContentKind.VIDEO || kind == ContentKind.PDF ? entry : null;
    }

    /** Combines author policies with the host setting for the actual document origin.
     * 작성자 정책과 실제 문서 오리진에 적용할 호스트 설정을 결합한다.
     * @param url document address / 문서 주소
     * @param originUrl document origin address / 문서 오리진 주소
     * @return effective CSP or null / 유효한 CSP 또는 null */
    ContentSecurityPolicy documentPolicy(String url, String originUrl) {
        return ContentSecurityPolicy.withHostPolicy(contentSecurityPolicy, hostContentSecurityPolicy, url, Origin.of(originUrl));
    }

    /** Returns a copy so request construction cannot mutate this context. / 요청 구성이 문맥을 바꾸지 않도록 복사본을 반환한다.
     * @return header copy / 헤더 복사본 */
    RequestHeaders headers() {
        return headers.copy();
    }
}
