package org.duckdns.hjow.swingwebpanel.net;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.core.Version;

/**
 * Describes one resource request for {@link ResourceFetcher}: method, URL, optional body, the component's User-Agent and
 * extra headers, its {@link CookieStore}, cache mode, purpose, cancellation token, referrer and initiating origin.
 * All setters return the request for chaining. The fetch layer never changes a request.
 * <p>
 * Use: <code>new ResourceRequest("http://host/").setUserAgent(ua).setCookies(store).setPurpose(RequestPurpose.DOCUMENT)</code>.
 * <p>
 * {@link ResourceFetcher} 에 줄 리소스 요청 하나를 기술한다. 메서드, URL, 선택적 본문, 컴포넌트의 User-Agent 와 추가 헤더,
 * {@link CookieStore}, 캐시 모드, 목적, 취소 토큰, 참조 페이지, 요청을 일으킨 오리진을 가진다. 모든 setter 는 연쇄 호출을 위해
 * 요청 자신을 돌려준다. 가져오기 계층은 요청을 바꾸지 않는다.
 * <p>
 * 사용: <code>new ResourceRequest("http://host/").setUserAgent(ua).setCookies(store).setPurpose(RequestPurpose.DOCUMENT)</code>.
 */
public final class ResourceRequest {
    /** Whether a worker's own network request must bypass Service Worker interception. / 워커 자신의 네트워크 요청이 Service Worker 가로채기를 우회하는지 여부. */
    private boolean skipServiceWorker;

    /** Marks a request that must go directly to the resource loader. / 리소스 로더로 직접 보내야 할 요청을 표시한다. */
    public ResourceRequest setSkipServiceWorker(boolean skip) {
        skipServiceWorker = skip;
        return this;
    }

    /** Returns whether Service Worker interception is disabled for this request. / 이 요청에 Service Worker 가로채기가 비활성인지 반환한다. */
    public boolean isSkipServiceWorker() {
        return skipServiceWorker;
    }

    /**
     * The default User-Agent when none is set (same as the component default).
     * <p>
     * 지정하지 않았을 때의 기본 User-Agent(컴포넌트 기본값과 같음).
     */
    public static final String DEFAULT_USER_AGENT = Version.DEFAULT_USER_AGENT;

    /**
     * Cache behaviour requested for this fetch.
     * <p>
     * 이 가져오기에 요청하는 캐시 동작.
     */
    public enum CacheMode {
        /**
         * Normal HTTP caching rules.
         * <p>
         * 일반 HTTP 캐시 규칙.
         */
        DEFAULT,
        /**
         * Bypass every cache (<code>Cache-Control: no-cache</code>, <code>Pragma: no-cache</code>).
         * <p>
         * 모든 캐시를 우회한다(<code>Cache-Control: no-cache</code>, <code>Pragma: no-cache</code>).
         */
        FORCE_RELOAD,
        /**
         * Prefer a stored copy even when it is stale (history navigation: back and forward); a response that the cache may not store
         * (<code>no-store</code>) or that is missing is fetched from the network.
         * <p>
         * 오래된 저장본이라도 우선 쓴다(이력 이동: 뒤로/앞으로 가기). 캐시가 저장할 수 없는 응답(<code>no-store</code>)이나 저장본이 없으면 네트워크에서 가져온다.
         */
        PREFER_CACHE
    }

    /**
     * Absolute request URL.
     * <p>
     * 절대 요청 URL.
     */
    private final String url;
    /**
     * HTTP method.
     * <p>
     * HTTP 메서드.
     */
    private String method = "GET";
    /**
     * Request body or null.
     * <p>
     * 요청 본문 또는 null.
     */
    private byte[] body;

    /** A streaming request body when bytes are supplied on demand. / 바이트를 필요할 때 제공하는 스트리밍 요청 본문. */
    private RequestBody streamingBody;
    /**
     * Content-Type of the body.
     * <p>
     * 본문의 Content-Type.
     */
    private String bodyContentType;

    /** Mode supplied by a scripted Fetch request. / 스크립트 Fetch 요청이 지정한 모드. */
    private String fetchMode;
    /** Redirect option supplied by a scripted Fetch request. / 스크립트 Fetch 요청이 지정한 리디렉션 옵션. */
    private String fetchRedirect;
    /** Navigation element's Fetch destination when it differs from document. / 탐색 요소의 Fetch 대상이 document와 다를 때의 값. */
    private String navigationDestination;
    /**
     * User-Agent value.
     * <p>
     * User-Agent 헤더에 보낼 값.
     */
    private String userAgent = DEFAULT_USER_AGENT;
    /**
     * Extra headers of the component (may be null).
     * <p>
     * 컴포넌트의 추가 헤더(null 가능).
     */
    private RequestHeaders extraHeaders;
    /**
     * Cookie store of the component (may be null: no cookies).
     * <p>
     * 컴포넌트의 쿠키 저장소(null 이면 쿠키 없음).
     */
    private CookieStore cookies;
    /**
     * Cache mode.
     * <p>
     * 캐시 모드.
     */
    private CacheMode cacheMode = CacheMode.DEFAULT;
    /** Subresource integrity metadata, empty when absent. / 하위 리소스 무결성 메타데이터. 없으면 빈 문자열. */
    private String integrity = "";
    /** Optional CSP of the requesting environment. / 요청 환경의 선택 CSP. */
    private ContentSecurityPolicy contentSecurityPolicy;
    /** Optional listener and per-attempt URI reporting state. / 선택 리스너 및 시도별 URL 보고 상태. */
    private CspReports cspReports;
    /** CSP nonce on the request's markup, if present. / 요청 마크업에 있는 CSP nonce. */
    private String nonce;
    /** Whether the HTML parser inserted this request's script. / 이 요청의 스크립트를 HTML 파서가 삽입했는지 여부. */
    private boolean parserInserted;
    /**
     * Request purpose.
     * <p>
     * 요청 목적.
     */
    private RequestPurpose purpose = RequestPurpose.OTHER;
    /** Embedder policy of the initiator. / 시작 문서의 삽입 정책. */
    private CrossOriginPolicy.Embedder embedderPolicy = CrossOriginPolicy.Embedder.UNSAFE_NONE;
    /** The container's origin when this navigates a child frame. / 하위 프레임을 이동할 때 컨테이너의 오리진. */
    private Origin embedderOrigin;
    /**
     * Cancellation token.
     * <p>
     * 취소 토큰.
     */
    private CancelToken cancelToken = new CancelToken();
    /**
     * URL of the referring page or null.
     * <p>
     * 참조 페이지 URL 또는 null.
     */
    private String referrer;

    /** Document identity for optional diagnostics. / 선택적 진단을 위한 문서 식별자. */
    private RequestDocument requestDocument;

    /** Optional source label distinguishing uses of shared transport. / 공용 전송의 용도를 구분하는 선택적 출처 이름. */
    private String requestSource;
    /** Redirect-aware referrer policy, null for the legacy behavior. / 리디렉션 참조 정책. 기존 동작이면 null. */
    private String referrerPolicy;
    /**
     * Origin of the initiating document or null.
     * <p>
     * 요청을 일으킨 문서의 오리진 또는 null.
     */
    private Origin initiator;
    /**
     * Progress listener or null.
     * <p>
     * 진행 리스너 또는 null.
     */
    private ProgressListener progressListener;
    /**
     * Whether cookies are attached and stored (credentials mode "include").
     * <p>
     * 쿠키를 붙이고 저장할지 여부(자격 증명 모드 "include").
     */
    private boolean sendCredentials = true;
    /**
     * Whether the cookies are limited to the hops (the first request and every redirect target) that have the initiator's origin
     * (credentials mode "same-origin": a redirect to another origin gets and stores no cookies).
     * <p>
     * 쿠키를 시작한 오리진과 같은 오리진의 구간(첫 요청과 모든 리디렉션 대상)으로 제한할지 여부(자격 증명 모드 "same-origin": 다른 오리진으로 리디렉션되면
     * 쿠키를 받지도 저장하지도 않는다).
     */
    private boolean sameOriginCredentialsOnly;
    /**
     * The headers that the page wrote itself (with the <code>Content-Type</code> of its body): only these decide whether a cross-origin
     * request needs a CORS preflight, because the additional headers of the component are not written by the page. Null means that the page
     * wrote none.
     * <p>
     * 페이지가 직접 쓴 헤더(본문의 <code>Content-Type</code> 포함). 교차 오리진 요청에 CORS 사전 요청이 필요한지는 이것만으로 정한다. 컴포넌트의 추가
     * 헤더는 페이지가 쓴 것이 아니기 때문이다. null 이면 페이지가 쓴 헤더가 없다.
     */
    private Map<String, String> corsAuthorHeaders;
    /**
     * The read timeout of the connection in milliseconds, or -1 for the limit of the request layer.
     * <p>
     * 연결의 읽기 제한 시간(밀리초). -1 이면 요청 계층의 제한을 쓴다.
     */
    private int readTimeoutMs = -1;
    /**
     * True for a response that stays open for long and is read while it arrives (an event stream).
     * <p>
     * 오래 열려 있고 도착하는 대로 읽는 응답(이벤트 스트림)이면 true.
     */
    private boolean streaming;

    /** Requesting environment of an object URL. / 객체 URL의 요청 환경. */
    private BlobUrlStore.Scope blobUrlScope;
    /** Entry resolved before a route that may unload its creator. / 생성자 언로드가 가능한 경로 이전에 조회한 항목. */
    private BlobUrlStore.Entry blobUrlEntry;

    /** Shares report de-duplication across conditional copies and stages of one fetch.
     * 단일 가져오기의 조건부 복사본과 여러 단계에서 보고 중복 방지 상태를 공유한다. */
    private static final class CspReports {
        /** Listener of the requesting environment. / 요청 환경의 리스너. */
        private final ContentSecurityPolicy.ViolationListener listener;
        /** True after the outer network fetch opened an independent scope. / 외부 가져오기가 독립 범위를 시작했으면 true. */
        private final boolean scoped;
        /** Address checks already presented for reporting. / 이미 보고에 사용한 주소 검사. */
        private final Set<String> checked = new HashSet<String>();

        /** Starts an empty reporting scope. / 빈 보고 범위를 시작한다.
         * @param listener the requesting environment listener / 요청 환경 리스너
         * @param scoped whether a fetch owns the scope / 가져오기가 범위를 소유하는지 여부 */
        CspReports(ContentSecurityPolicy.ViolationListener listener, boolean scoped) {
            this.listener = listener;
            this.scoped = scoped;
        }

        /** Returns the listener for an address check when first observed. / 주소를 처음 검사할 때 리스너를 반환한다.
         * @param address normalized address / 정규화 주소
         * @param redirected whether this is a redirect target / 리디렉션 대상인지 여부
         * @return listener for this address check, or null after the first time / 이 주소 검사의 리스너. 이미 확인했으면 null */
        synchronized ContentSecurityPolicy.ViolationListener register(String address, boolean redirected) {
            return checked.add((redirected ? "1" : "0") + address) ? listener : null;
        }
    }

    /**
     * Creates a GET request.
     * <p>
     * GET 요청을 만든다.
     *
     * @param url absolute URL / 절대 URL
     */
    public ResourceRequest(String url) {
        this.url = url;
    }

    /**
     * Creates an independent copy of this request (the extra headers are copied, the cookie store, cancellation token and listeners are
     * shared). Used for conditional revalidation requests that must behave like the original.
     * <p>
     * 이 요청의 독립된 복사본을 만든다(추가 헤더는 복사하고 쿠키 저장소, 취소 토큰, 리스너는 공유한다). 원래 요청과 똑같이 동작해야 하는 조건부
     * 재검증 요청에 쓴다.
     *
     * @return the copy / 복사본
     */
    public ResourceRequest copy() {
        ResourceRequest c = new ResourceRequest(url);
        c.method = method;
        c.body = body;
        c.streamingBody = streamingBody;
        c.bodyContentType = bodyContentType;
        c.fetchMode = fetchMode;
        c.fetchRedirect = fetchRedirect;
        c.navigationDestination = navigationDestination;
        c.userAgent = userAgent;
        c.extraHeaders = extraHeaders == null ? null : extraHeaders.copy();
        c.cookies = cookies;
        c.cacheMode = cacheMode;
        c.integrity = integrity;
        c.contentSecurityPolicy = contentSecurityPolicy;
        c.cspReports = cspReports;
        c.nonce = nonce;
        c.parserInserted = parserInserted;
        c.purpose = purpose;
        c.embedderPolicy = embedderPolicy;
        c.embedderOrigin = embedderOrigin;
        c.skipServiceWorker = skipServiceWorker;
        c.cancelToken = cancelToken;
        c.referrer = referrer;
        c.requestDocument = requestDocument;
        c.timingListener = timingListener;
        c.requestSource = requestSource;
        c.referrerPolicy = referrerPolicy;
        c.initiator = initiator;
        c.progressListener = progressListener;
        c.sendCredentials = sendCredentials;
        c.sameOriginCredentialsOnly = sameOriginCredentialsOnly;
        c.corsAuthorHeaders = corsAuthorHeaders == null ? null : new LinkedHashMap<String, String>(corsAuthorHeaders);
        c.readTimeoutMs = readTimeoutMs;
        c.streaming = streaming;
        c.blobUrlScope = blobUrlScope;
        c.blobUrlEntry = blobUrlEntry;
        return c;
    }

    /**
     * Returns the URL.
     * <p>
     * URL 을 돌려준다.
     *
     * @return URL / URL
     */
    public String getUrl() {
        return url;
    }

    /** Returns the document or worker opening a blob URL. / blob URL을 여는 문서나 워커를 반환한다. */
    public BlobUrlStore.Scope getBlobUrlScope() {
        return blobUrlScope;
    }

    /**
     * Associates a blob URL request with its creating storage partition and requester origin.
     * <p>
     * blob URL 요청에 생성 환경의 저장소 파티션과 요청자 오리진을 연결한다.
     *
     * @param scope requesting environment / 요청 환경
     * @return this request / 이 요청
     */
    public ResourceRequest setBlobUrlScope(BlobUrlStore.Scope scope) {
        blobUrlScope = scope;
        return this;
    }

    /** Returns the object URL already accepted by this request. / 이 요청이 이미 받아들인 객체 URL을 반환한다. */
    BlobUrlStore.Entry getBlobUrlEntry() {
        return blobUrlEntry;
    }

    /**
     * Uses immutable bytes resolved at the start of a navigation or download.
     * <p>
     * 이동이나 다운로드가 시작할 때 조회했던 변경 불가 바이트를 사용한다.
     *
     * @param entry accepted URL entry / 받아들인 URL 항목
     * @return this request / 이 요청
     */
    public ResourceRequest setBlobUrlEntry(BlobUrlStore.Entry entry) {
        blobUrlEntry = entry;
        return this;
    }

    /**
     * Returns the method.
     * <p>
     * 메서드를 돌려준다.
     *
     * @return method / 메서드
     */
    public String getMethod() {
        return method;
    }

    /**
     * Sets the method (GET, HEAD, POST, PUT, PATCH, DELETE or OPTIONS; PATCH is sent over the socket connection because the JRE refuses it).
     * <p>
     * 메서드를 지정한다(GET, HEAD, POST, PUT, PATCH, DELETE, OPTIONS. PATCH 는 JRE 가 거부하므로 소켓 연결로 보낸다).
     *
     * @param m method name / 메서드 이름
     * @return this / 자기 자신
     * @throws IllegalArgumentException for other methods / 다른 메서드이면
     */
    public ResourceRequest setMethod(String m) {
        if (m == null) {
            throw new IllegalArgumentException("method is null");
        }
        String u = m.toUpperCase();
        if (!("GET".equals(u) || "HEAD".equals(u) || "POST".equals(u) || "PUT".equals(u) || "PATCH".equals(u) || "DELETE".equals(u) || "OPTIONS".equals(u))) {
            throw new IllegalArgumentException("unsupported method: " + m);
        }
        this.method = u;
        return this;
    }

    /**
     * Returns the buffered body; the streaming source is accessed separately.
     * <p>
     * 버퍼에 보관한 본문을 돌려준다. 스트리밍 원본은 별도로 조회한다.
     *
     * @return buffered bytes or null / 버퍼에 보관한 바이트 또는 null
     */
    public byte[] getBody() {
        return body;
    }

    /**
     * Returns the body Content-Type.
     * <p>
     * 본문의 Content-Type 을 돌려준다.
     *
     * @return content type or null / Content-Type 또는 null
     */
    public String getBodyContentType() {
        return bodyContentType;
    }

    /** Retains Fetch API options when bridging to the native request. / 호스트 요청으로 바꿀 때 Fetch API 옵션을 보존한다. */
    public ResourceRequest setFetchOptions(String mode, String redirect) {
        fetchMode = mode;
        fetchRedirect = redirect;
        return this;
    }

    /** Returns the scripted request's mode, or null for an internal request. / 스크립트 요청의 모드를 반환하며 내부 요청이면 null을 반환한다. */
    public String getFetchMode() {
        return fetchMode;
    }

    /** Returns the scripted request's redirect mode, or null for an internal request. / 스크립트 요청의 리디렉션 모드를 반환하며 내부 요청이면 null을 반환한다. */
    public String getFetchRedirect() {
        return fetchRedirect;
    }

    /** Records whether a frame navigation targets a frame or iframe. / 프레임 탐색의 대상이 frame인지 iframe인지 기록한다. */
    public ResourceRequest setNavigationDestination(String destination) {
        navigationDestination = destination;
        return this;
    }

    /** Returns the Fetch navigation destination, or the empty string for subresources. / Fetch 탐색 대상을 반환하며 하위 리소스면 빈 문자열을 반환한다. */
    public String getNavigationDestination() {
        if (navigationDestination != null) {
            return navigationDestination;
        }
        return purpose == RequestPurpose.DOCUMENT ? "document" : "";
    }

    /** Returns the mode used when dispatching an interceptable request to a worker. / 가로챌 요청을 워커에 전달할 때 쓰는 모드를 반환한다. */
    public String getServiceWorkerMode() {
        if (getNavigationDestination().length() != 0) {
            return "navigate";
        }
        if (fetchMode != null) {
            return fetchMode;
        }
        switch (purpose) {
        case IMAGE:
        case SCRIPT:
        case STYLESHEET:
        case AUDIO:
        case TRACK:
            return "no-cors";
        default:
            return null;
        }
    }

    /** Returns the JS Request destination for a resource with a concrete HTML consumer. / 구체적인 HTML 소비자가 있는 리소스의 JS Request 대상을 반환한다. */
    public String getServiceWorkerDestination() {
        switch (purpose) {
        case IMAGE:
        case IMAGE_CORS:
            return "image";
        case SCRIPT:
        case SCRIPT_CORS:
        case MODULE:
            return "script";
        case STYLESHEET:
        case STYLESHEET_CORS:
            return "style";
        case AUDIO:
            return "audio";
        case TRACK:
        case TRACK_CORS:
            return "track";
        case FONT:
        case FONT_NO_CORS:
            return "font";
        default:
            return getNavigationDestination();
        }
    }

    /**
     * Sets the request body and its Content-Type.
     * <p>
     * 요청 본문과 Content-Type 을 지정한다.
     *
     * @param data        body bytes or null / 본문 바이트 또는 null
     * @param contentType Content-Type value / Content-Type 값
     * @return this / 자기 자신
     */
    public ResourceRequest setBody(byte[] data, String contentType) {
        this.body = data;
        this.streamingBody = null;
        this.bodyContentType = contentType;
        return this;
    }

    /** Sets a repeatable request body without allocating an array. / 배열을 할당하지 않고 반복 가능한 요청 본문을 설정한다.
     * @param data request body or null / 요청 본문 또는 null
     * @param contentType media type / 미디어 타입
     * @return this request / 이 요청 */
    public ResourceRequest setStreamingBody(RequestBody data, String contentType) {
        this.body = null;
        this.streamingBody = data;
        this.bodyContentType = contentType;
        return this;
    }

    /** Returns a source for a streaming upload. / 스트리밍 업로드 원본을 반환한다.
     * @return request body source or null / 요청 본문 원본 또는 null */
    public RequestBody getStreamingBody() {
        return streamingBody;
    }

    /**
     * Returns the User-Agent.
     * <p>
     * User-Agent 를 돌려준다.
     *
     * @return User-Agent / User-Agent
     */
    public String getUserAgent() {
        return userAgent;
    }

    /**
     * Sets the User-Agent (null or empty restores the default).
     * <p>
     * User-Agent 를 지정한다(null 이나 빈 문자열이면 기본값).
     *
     * @param ua User-Agent / User-Agent
     * @return this / 자기 자신
     */
    public ResourceRequest setUserAgent(String ua) {
        this.userAgent = (ua == null || ua.length() == 0) ? DEFAULT_USER_AGENT : ua;
        return this;
    }

    /**
     * Returns the extra headers or null.
     * <p>
     * 추가 헤더를 돌려준다. 없으면 null.
     *
     * @return headers / 헤더
     */
    public RequestHeaders getExtraHeaders() {
        return extraHeaders;
    }

    /**
     * Sets the extra headers (they are copied when the request is executed).
     * <p>
     * 추가 헤더를 지정한다(요청 실행 시 복사해서 쓴다).
     *
     * @param h headers or null / 헤더 또는 null
     * @return this / 자기 자신
     */
    public ResourceRequest setExtraHeaders(RequestHeaders h) {
        this.extraHeaders = h;
        return this;
    }

    /**
     * Returns the cookie store or null.
     * <p>
     * 쿠키 저장소를 돌려준다. 없으면 null.
     *
     * @return store / 저장소
     */
    public CookieStore getCookies() {
        return cookies;
    }

    /**
     * Sets the cookie store.
     * <p>
     * 쿠키 저장소를 지정한다.
     *
     * @param c store or null / 저장소 또는 null
     * @return this / 자기 자신
     */
    public ResourceRequest setCookies(CookieStore c) {
        this.cookies = c;
        return this;
    }

    /**
     * Returns the cache mode.
     * <p>
     * 캐시 모드를 돌려준다.
     *
     * @return mode / 모드
     */
    public CacheMode getCacheMode() {
        return cacheMode;
    }

    /**
     * Sets the cache mode.
     * <p>
     * 캐시 모드를 지정한다.
     *
     * @param mode mode / 모드
     * @return this / 자기 자신
     */
    public ResourceRequest setCacheMode(CacheMode mode) {
        this.cacheMode = mode == null ? CacheMode.DEFAULT : mode;
        return this;
    }

    /** Returns metadata used to validate and match a preload. / 검증과 선행 응답 일치 확인에 사용하는 메타데이터를 반환한다.
     * @return integrity text or empty string / 무결성 문자열 또는 빈 문자열 */
    public String getIntegrity() {
        return integrity;
    }

    /** Stores request integrity metadata for the resource consumer. / 리소스 소비자의 요청 무결성 메타데이터를 보관한다.
     * @param integrity declared metadata or null / 선언 메타데이터 또는 null
     * @return this request / 이 요청 */
    public ResourceRequest setIntegrity(String integrity) {
        this.integrity = integrity == null ? "" : integrity;
        return this;
    }

    /** Returns the request's policy, or null when unrestricted. / 요청 정책 또는 제한이 없으면 null을 반환한다.
     * @return source policy or null / 소스 정책 또는 null */
    public ContentSecurityPolicy getContentSecurityPolicy() {
        return contentSecurityPolicy;
    }

    /** Associates the request with the document's CSP. / 요청을 문서 CSP와 연결한다.
     * @param policy enforced policy or null / 적용 정책 또는 null
     * @return this request / 이 요청 */
    public ResourceRequest setContentSecurityPolicy(ContentSecurityPolicy policy) {
        contentSecurityPolicy = policy;
        return this;
    }

    /** Receives individual CSP fetch violations while the request is active.
     * 요청 중에 가져오기 관련 CSP 정책 위반을 전달한다.
     * @param listener optional violation callback / 선택 위반 콜백
     * @return this request / 이 요청 */
    public ResourceRequest setCspViolationListener(ContentSecurityPolicy.ViolationListener listener) {
        cspReports = listener == null ? null : new CspReports(listener, false);
        return this;
    }

    /** Opens an independent reporting scope for a top-level fetch or reuses the active outer scope.
     * 외부 가져오기의 독립 보고 범위를 시작하거나 기존 외부 범위를 재사용한다.
     * @param outer true when this is the outer request entry point / 외부 요청 진입점이면 true
     * @return request used for this fetch / 이 가져오기가 사용할 요청 */
    ResourceRequest withCspFetchScope(boolean outer) {
        if (cspReports == null || (!outer && cspReports.scoped)) {
            return this;
        }
        ResourceRequest attempt = copy();
        attempt.cspReports = new CspReports(cspReports.listener, true);
        return attempt;
    }

    /** Checks a visited address against the request policy. / 방문한 주소를 요청 정책과 대조한다.
     * @param address fetched address / 가져올 주소
     * @param redirected whether this is a redirect target / 리디렉션 대상인지 여부
     * @return true if the enforced policies allow the address / 강제 정책들이 허용하면 true */
    public boolean checkCspAddress(String address, boolean redirected) {
        return contentSecurityPolicy == null || contentSecurityPolicy.checkRequest(this, address, redirected, cspListenerFor(address, redirected));
    }

    /** Returns the reporting listener for a logical visit while the attempt is active.
     * 활성 시도 중 논리적 주소 방문의 보고 리스너를 반환한다.
     * @param address fetched address / 가져올 주소
     * @param redirected whether this is a redirect target / 리디렉션 대상인지 여부
     * @return the listener or null when reporting is unnecessary / 리스너. 보고가 필요 없으면 null */
    ContentSecurityPolicy.ViolationListener cspListenerFor(String address, boolean redirected) {
        if (cspReports == null || cancelToken.isCancelled()) {
            return null;
        }
        try {
            return cspReports.register(UrlUtil.stripFragment(UrlUtil.normalize(address)), redirected);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    /** Returns the markup's CSP nonce. / 마크업 CSP nonce를 반환한다.
     * @return nonce or null / nonce 또는 null */
    String getNonce() {
        return nonce;
    }

    /** Tells whether the parser inserted the script. / 파서가 스크립트를 삽입했는지 알려 준다.
     * @return true for parser-inserted markup / 파서가 삽입한 마크업이면 true */
    boolean isParserInserted() {
        return parserInserted;
    }

    /** Supplies markup metadata for external CSP checks. / 외부 CSP 검사에 마크업 메타데이터를 제공한다.
     * @param nonce markup's nonce attribute or null / 마크업 nonce 속성 또는 null
     * @param parserInserted whether the parser inserted the script / 파서가 스크립트를 삽입했는지 여부
     * @return this request / 이 요청 */
    public ResourceRequest setCspMetadata(String nonce, boolean parserInserted) {
        this.nonce = nonce;
        this.parserInserted = parserInserted;
        return this;
    }

    /**
     * Returns the purpose.
     * <p>
     * 목적을 돌려준다.
     *
     * @return purpose / 목적
     */
    public RequestPurpose getPurpose() {
        return purpose;
    }

    /**
     * Returns the effective embedder policy of the requester.
     * <p>
     * 요청자가 적용하는 삽입 정책을 반환한다.
     *
     * @return the policy / 정책
     */
    public CrossOriginPolicy.Embedder getEmbedderPolicy() {
        return embedderPolicy;
    }

    /**
     * Sets the initiator's policy for resource access and credential processing.
     * <p>
     * 리소스 접근과 자격 증명 처리에 적용할 시작 문서의 정책을 설정한다.
     *
     * @param policy the initiator's embedder policy / 시작 문서의 삽입 정책
     * @return this request / 이 요청
     */
    public ResourceRequest setEmbedderPolicy(CrossOriginPolicy.Embedder policy) {
        embedderPolicy = policy == null ? CrossOriginPolicy.Embedder.UNSAFE_NONE : policy;
        return this;
    }

    /**
     * Returns the origin used in a CORP decision, including the container origin of a frame navigation.
     * <p>
     * 프레임 이동이면 컨테이너 오리진을 포함하여 CORP 판정에 사용할 오리진을 반환한다.
     *
     * @return the policy origin or null / 정책 오리진 또는 null
     */
    Origin embedderOrigin() {
        return embedderOrigin == null ? initiator : embedderOrigin;
    }

    /**
     * Sets the embedding document's origin for a child navigation.
     * <p>
     * 하위 이동에 적용할 컨테이너 문서의 오리진을 설정한다.
     *
     * @param origin the container's origin / 컨테이너의 오리진
     * @return this request / 이 요청
     */
    public ResourceRequest setEmbedderOrigin(Origin origin) {
        embedderOrigin = origin;
        return this;
    }

    /**
     * Sets the purpose.
     * <p>
     * 목적을 지정한다.
     *
     * @param p purpose / 목적
     * @return this / 자기 자신
     */
    public ResourceRequest setPurpose(RequestPurpose p) {
        this.purpose = p == null ? RequestPurpose.OTHER : p;
        return this;
    }

    /**
     * Returns the cancellation token (never null).
     * <p>
     * 취소 토큰을 돌려준다(null 이 아님).
     *
     * @return token / 토큰
     */
    public CancelToken getCancelToken() {
        return cancelToken;
    }

    /**
     * Sets the cancellation token.
     * <p>
     * 취소 토큰을 지정한다.
     *
     * @param t token / 토큰
     * @return this / 자기 자신
     */
    public ResourceRequest setCancelToken(CancelToken t) {
        this.cancelToken = t == null ? new CancelToken() : t;
        return this;
    }

    /**
     * Returns the referrer URL or null.
     * <p>
     * 참조 URL 을 돌려준다. 없으면 null.
     *
     * @return referrer / 참조 URL
     */
    public String getReferrer() {
        return referrer;
    }

    /** Returns the associated document identity, when assigned. / 지정된 경우 연결된 문서 식별자를 반환한다.
     * @return document metadata or null / 문서 메타데이터 또는 null */
    public RequestDocument getRequestDocument() {
        return requestDocument;
    }

    /** Receives this resource's performance entry, when requested by the document. / 문서가 요청한 리소스 성능 항목을 받을 리스너. */
    private ResourceTiming.Listener timingListener;

    /** Returns the optional resource timing listener. / 선택적인 리소스 시간 리스너를 반환한다. */
    ResourceTiming.Listener getTimingListener() {
        return timingListener;
    }

    /** Associates the resource fetch with a performance timeline. / 리소스 가져오기를 성능 타임라인과 연결한다. */
    public ResourceRequest setTimingListener(ResourceTiming.Listener listener) {
        timingListener = listener;
        return this;
    }

    /** Associates a document with this request for diagnostics. / 진단을 위해 요청을 문서에 연결한다.
     * @param document document metadata or null / 문서 메타데이터 또는 null
     * @return this request / 이 요청 */
    public ResourceRequest setRequestDocument(RequestDocument document) {
        requestDocument = document;
        return this;
    }

    /** Returns the source label when a request has more than one potential initiator type. / 여러 시작자 종류의 요청이면 출처 이름을 돌려준다.
     * @return source label or null / 출처 이름 또는 null */
    public String getRequestSource() {
        return requestSource;
    }

    /** Sets the source label used by diagnostics without changing request policy. / 요청 정책을 바꾸지 않고 진단에 사용할 출처 이름을 설정한다.
     * @param value optional source label / 선택적 출처 이름
     * @return this request / 이 요청 */
    public ResourceRequest setRequestSource(String value) {
        requestSource = value;
        return this;
    }

    /**
     * Sets the referrer (the fragment is removed and nothing is sent when going from https to http).
     * <p>
     * 참조 URL 을 지정한다(프래그먼트는 제거하며 https 에서 http 로 갈 때는 보내지 않는다).
     *
     * @param r referrer URL or null / 참조 URL 또는 null
     * @return this / 자기 자신
     */
    public ResourceRequest setReferrer(String r) {
        this.referrer = r;
        return this;
    }

    /** Sets a policy that is applied separately to each hop. / 각 구간에 따로 적용할 정책을 설정한다.
     * @param policy keyword, empty for the default or null for the legacy behavior / 키워드. 기본값이면 빈 문자열, 기존 동작이면 null
     * @return this request / 이 요청 */
    public ResourceRequest setReferrerPolicy(String policy) {
        referrerPolicy = policy == null ? null : ReferrerPolicy.keyword(policy);
        return this;
    }

    /** Returns the request's redirect-aware referrer policy. / 요청의 리디렉션 참조 정책을 반환한다.
     * @return policy keyword, empty default, or null / 정책 키워드, 빈 기본값 또는 null */
    String getReferrerPolicy() {
        return referrerPolicy;
    }

    /**
     * Returns the initiator origin or null.
     * <p>
     * 요청한 오리진을 돌려준다. 없으면 null.
     *
     * @return origin / 오리진
     */
    public Origin getInitiator() {
        return initiator;
    }

    /**
     * Sets the origin of the initiating document (used for the <code>Origin</code> header of XHR/font requests).
     * <p>
     * 요청을 일으킨 문서의 오리진을 지정한다(XHR/글꼴 요청의 <code>Origin</code> 헤더에 쓴다).
     *
     * @param o origin or null / 오리진 또는 null
     * @return this / 자기 자신
     */
    public ResourceRequest setInitiator(Origin o) {
        this.initiator = o;
        return this;
    }

    /**
     * Returns the progress listener or null.
     * <p>
     * 진행 리스너를 돌려준다. 없으면 null.
     *
     * @return listener / 리스너
     */
    public ProgressListener getProgressListener() {
        return progressListener;
    }

    /**
     * Sets the progress listener.
     * <p>
     * 진행 리스너를 지정한다.
     *
     * @param l listener or null / 리스너 또는 null
     * @return this / 자기 자신
     */
    public ResourceRequest setProgressListener(ProgressListener l) {
        this.progressListener = l;
        return this;
    }

    /**
     * Tells whether cookies are attached to requests and stored from responses.
     * <p>
     * 요청에 쿠키를 붙이고 응답의 쿠키를 저장하는지 알려 준다.
     *
     * @return true if credentials are sent / 자격 증명을 보내면 true
     */
    public boolean isSendCredentials() {
        return sendCredentials;
    }

    /**
     * Sets whether cookies are attached and stored (false for cross-origin XHR without withCredentials).
     * <p>
     * 쿠키를 붙이고 저장할지 지정한다(withCredentials 없는 교차 오리진 XHR 은 false).
     *
     * @param send true to use cookies / 쿠키를 쓰려면 true
     * @return this / 자기 자신
     */
    public ResourceRequest setSendCredentials(boolean send) {
        this.sendCredentials = send;
        return this;
    }

    /**
     * Tells whether cookies are limited to hops with the initiator's origin.
     * <p>
     * 쿠키가 시작한 오리진과 같은 오리진의 구간으로 제한되는지 알려 준다.
     *
     * @return true for credentials mode "same-origin" / 자격 증명 모드 "same-origin" 이면 true
     */
    public boolean isSameOriginCredentialsOnly() {
        return sameOriginCredentialsOnly;
    }

    /**
     * Limits the cookies to hops that have the initiator's origin (see {@link #isSameOriginCredentialsOnly()}); it needs an initiator, a
     * request without one never sends cookies in this mode.
     * <p>
     * 쿠키를 시작한 오리진과 같은 오리진의 구간으로 제한한다({@link #isSameOriginCredentialsOnly()} 참조). 시작한 오리진이 필요하며 이 모드에서 그것이 없는
     * 요청은 쿠키를 보내지 않는다.
     *
     * @param only true to limit the cookies / 쿠키를 제한하려면 true
     * @return this / 자기 자신
     */
    public ResourceRequest setSameOriginCredentialsOnly(boolean only) {
        this.sameOriginCredentialsOnly = only;
        return this;
    }

    /**
     * Returns the headers that the page wrote itself, which decide whether a cross-origin request needs a CORS preflight.
     * <p>
     * 페이지가 직접 쓴 헤더를 반환한다. 교차 오리진 요청에 CORS 사전 요청이 필요한지를 이것이 정한다.
     *
     * @return a copy of the headers (the <code>Content-Type</code> of the body is included), empty if the page wrote none / 헤더의 복사본(본문의 <code>Content-Type</code> 포함). 없으면 빈 맵
     */
    public Map<String, String> getCorsAuthorHeaders() {
        return corsAuthorHeaders == null ? new LinkedHashMap<String, String>() : new LinkedHashMap<String, String>(corsAuthorHeaders);
    }

    /**
     * Sets the headers that the page wrote itself (see {@link #getCorsAuthorHeaders()}). The additional headers of the component are not
     * counted: they are sent, but they never make a request need a preflight.
     * <p>
     * 페이지가 직접 쓴 헤더를 정한다({@link #getCorsAuthorHeaders()} 참조). 컴포넌트의 추가 헤더는 세지 않는다. 보내기는 하지만 그것 때문에 사전 요청이
     * 필요해지지는 않는다.
     *
     * @param headers the headers or null for none / 헤더. 없으면 null
     * @return this / 자기 자신
     */
    public ResourceRequest setCorsAuthorHeaders(Map<String, String> headers) {
        this.corsAuthorHeaders = headers == null ? null : new LinkedHashMap<String, String>(headers);
        return this;
    }

    /**
     * Returns the read timeout that this request asks for.
     * <p>
     * 이 요청이 요구하는 읽기 제한 시간을 반환한다.
     *
     * @return the milliseconds, or -1 for the limit of the request layer / 밀리초. -1 이면 요청 계층의 제한
     */
    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    /**
     * Sets the read timeout of this request, for a response that stays open for long and is silent between its pieces (an event stream).
     * The connect timeout and the other limits stay those of the request layer.
     * <p>
     * 이 요청의 읽기 제한 시간을 정한다. 오래 열려 있고 조각 사이에 조용한 응답(이벤트 스트림)을 위한 것이다. 연결 제한 시간과 다른 제한은 요청 계층의
     * 것을 그대로 쓴다.
     *
     * @param ms the milliseconds (0 means no timeout), or -1 for the limit of the request layer / 밀리초(0 은 제한 없음). -1 이면 요청 계층의 제한
     * @return this / 자기 자신
     */
    public ResourceRequest setReadTimeoutMs(int ms) {
        this.readTimeoutMs = ms;
        return this;
    }

    /**
     * Tells whether this request is for a response that stays open for long (an event stream).
     * <p>
     * 이 요청이 오래 열려 있는 응답(이벤트 스트림)을 위한 것인지 알려 준다.
     *
     * @return true for a stream / 스트림이면 true
     */
    public boolean isStreaming() {
        return streaming;
    }

    /**
     * Marks this request as one for a response that stays open for long. The request layer then uses its own socket connection (which can be
     * closed at once, even while a thread waits for the next piece of data) instead of the connection of the JRE (which cannot be closed while
     * another thread waits in a read of it), unless a proxy applies to the URL.
     * <p>
     * 이 요청을 오래 열려 있는 응답을 위한 것으로 표시한다. 그러면 요청 계층은 JRE 의 연결(다른 스레드가 읽기를 기다리는 동안에는 닫을 수 없다) 대신 자체
     * 소켓 연결(다음 데이터를 기다리는 스레드가 있어도 곧바로 닫을 수 있다)을 쓴다. URL 에 프록시가 적용되면 그렇지 않다.
     *
     * @param value true for a stream / 스트림이면 true
     * @return this / 자기 자신
     */
    public ResourceRequest setStreaming(boolean value) {
        this.streaming = value;
        return this;
    }
}
