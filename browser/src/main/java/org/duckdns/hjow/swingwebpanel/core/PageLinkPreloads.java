package org.duckdns.hjow.swingwebpanel.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.content.ContentType;
import org.duckdns.hjow.swingwebpanel.css.media.MediaEnvironment;
import org.duckdns.hjow.swingwebpanel.css.media.MediaQueryList;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.html.LinkAttributeValues;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoders;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;
import org.duckdns.hjow.swingwebpanel.net.SchemePolicy;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.OriginPolicy;
import org.duckdns.hjow.swingwebpanel.render.ImageSelection;

/** Discovers typed preload links during parsing and after document or viewport changes.
 * 파싱 중 및 문서나 뷰포트 변경 뒤 목적이 지정된 선행 링크를 찾는다. */
final class PageLinkPreloads {
    /** Maximum URL and mode combinations tracked per document. / 문서에서 추적하는 URL·모드 조합의 상한. */
    private static final int MAX_REQUESTS = 256;
    /** Maximum distinct DNS or TCP declarations promoted to workers. / 작업자에 맡길 서로 다른 DNS 또는 TCP 선언의 상한. */
    private static final int MAX_CONNECTION_HINTS = 32;
    /** Keys of hints submitted during the lifetime of the document. / 문서 수명 동안 제출한 힌트의 키. */
    private final Set<String> connectionHints = new HashSet<String>();
    /** Document queue used for link events after parser ownership returns. / 파서 소유권 반환 뒤 링크 이벤트를 보내는 문서 큐. */
    private BrowserSession session;
    /** Owning DOM. / 소유 DOM. */
    private Document document;
    /** Document resource requests and preload cache. / 문서 리소스 요청과 선행 요청 캐시. */
    private PageResources resources;
    /** Requests that another render pass from a resource worker when needed. / 필요하면 리소스 작업자가 다시 렌더링을 요청하는 콜백. */
    private volatile Runnable changed;
    /** Result per URL, destination, mode and credentials. / URL, 목적, 모드 및 자격 증명별 결과. */
    private final Map<String, Status> requests = new HashMap<String, Status>();
    /** Hint bound to each currently tracked element. / 추적 중인 요소별 힌트. */
    private Map<Element, Link> links = new LinkedHashMap<Element, Link>();
    /** Script-aware dispatcher when scripting is enabled. / 스크립트를 켰을 때 스크립트와 연동하는 디스패처. */
    private PageScripts scripts;
    /** Current screen environment. / 현재 화면 환경. */
    private MediaEnvironment media;
    /** Last scanned tree version. / 마지막으로 탐색한 트리 버전. */
    private long version = -1;
    /** Base URL used during the last scan. / 마지막 탐색에 사용한 기준 주소. */
    private String base;
    /** True when the document no longer accepts completions. / 더 이상 완료 통지를 받지 않는 문서이면 true. */
    private volatile boolean closed;

    /** Creates a link tracker for the new document. / 새 문서의 링크 추적기를 만든다.
     * @param session document queue owner / 문서 큐 소유자
     * @param document owning DOM / 소유 DOM
     * @param resources document resource service / 문서 리소스 서비스
     * @param changed callback that schedules another render / 다시 렌더링을 예약하는 콜백 */
    PageLinkPreloads(BrowserSession session, Document document, PageResources resources, Runnable changed) {
        this.session = session;
        this.document = document;
        this.resources = resources;
        this.changed = changed;
    }

    /** Transfers the hint declarations and pending responses to the new document before parsing.
     * 파싱 전에 힌트 선언과 대기 응답을 새 문서로 넘긴다.
     * @param owner document queue owner / 문서 큐 소유자
     * @param dom owning DOM / 소유 DOM
     * @param target final document resources / 최종 문서 리소스
     * @param onChanged schedules another render / 다시 렌더링을 예약하는 콜백 */
    void attach(BrowserSession owner, Document dom, PageResources target, Runnable onChanged) {
        target.adoptPreloads(resources);
        session = owner;
        document = dom;
        resources = target;
        changed = onChanged;
    }

    /** Cancels staged hints that never acquire a document. / 문서에 인계하지 않은 선행 힌트를 취소한다. */
    void discard() {
        close();
        resources.close();
    }

    /** Starts 103 Link hints before there is a DOM or a media environment.
     * DOM과 미디어 환경이 생기기 전에 103 Link 힌트를 시작한다.
     * @param hints parsed Link fields / 파싱한 Link 필드
     * @param responseUrl URL of the interim response / 정보 응답 URL
     * @param policy interim response policy or null / 정보 응답 정책 또는 null */
    void earlyHeaders(List<HttpLinkPreload> hints, String responseUrl, ContentSecurityPolicy policy) {
        // 문서가 생기기 전에는 연결 힌트와 문서 배치에 의존하지 않는 preload 매개변수를 처리한다.
        for (HttpLinkPreload hint : hints) {
            considerHeaderConnection(hint, responseUrl, policy);
            if (!hint.hasRelation("preload")) {
                continue;
            }
            ResourceRequest request = typedRequest(responseUrl, responseUrl, hint.address, hint.get("as"), hint.get("type"), hint.get("integrity"),
                    headerCors(hint), null, null, null);
            // 정보 응답 정책이 주소를 막으면 선행 항목을 만들지 않는다. 이후 문서가 자체 정책으로 판정한다.
            if (request != null && permits(policy, request)) {
                request.setContentSecurityPolicy(policy);
                register(request, PagePreloadCache.declarationKey(request));
            }
        }
    }

    /** Installs the script event dispatcher before ownership transfer. / 소유권 이전 전 스크립트 이벤트 디스패처를 설치한다.
     * @param scripts script host / 스크립트 호스트 */
    void setScripts(PageScripts scripts) {
        this.scripts = scripts;
    }

    /** Registers a connected declaration before later code can change the policy. / 후속 코드가 정책을 바꾸기 전에 연결된 선언을 등록한다.
     * @param element connected link / 연결된 링크 */
    void declarationChanged(Element element) {
        if (!closed && media != null) {
            consider(element, links);
        }
    }

    /** Starts final HTTP response hints before the parser meets elements that consume them.
     * 파서가 소비 요소를 만나기 전에 최종 HTTP 응답 힌트를 시작한다.
     * @param hints parsed final response Link fields / 파싱한 최종 응답 Link 필드
     * @param responseUrl effective response address for relative candidates / 상대 후보의 유효 응답 주소
     * @param width initial viewport width / 초기 뷰포트 폭
     * @param height initial viewport height / 초기 뷰포트 높이 */
    void parserHeaders(List<HttpLinkPreload> hints, String responseUrl, int width, int height) {
        if (closed) {
            return;
        }
        updateMedia(width, height);
        // 응답의 힌트에는 DOM 요소가 없으므로 요청에만 등록하고 이벤트를 연결하지 않는다.
        for (HttpLinkPreload hint : hints) {
            String condition = hint.get("media");
            if (condition != null && !MediaQueryList.parse(condition).matches(media)) {
                continue;
            }
            considerHeaderConnection(hint, document.getUrl(), document.getContentSecurityPolicy());
            if (!hint.hasRelation("preload")) {
                continue;
            }
            String sizes = hint.get("imagesizes");
            ResourceRequest request = typedRequest(responseUrl, document.getUrl(), hint.address, hint.get("as"), hint.get("type"), hint.get("integrity"),
                    headerCors(hint), sizes == null ? null : hint.get("imagesrcset"), sizes, hint.get("referrerpolicy"));
            if (request != null && permits(request.getContentSecurityPolicy(), request)) {
                register(request, PagePreloadCache.declarationKey(request));
            }
        }
    }

    /** Returns the defined CORS setting of a Link header parameter. / Link 헤더 매개변수의 정의된 CORS 설정을 반환한다.
     * @param hint parsed link header hint / 파싱한 링크 헤더 힌트
     * @return normalized mode or null / 정규화한 모드 또는 null */
    private static String headerCors(HttpLinkPreload hint) {
        String cors = hint.get("crossorigin");
        if (cors != null && cors.length() != 0 && !"anonymous".equalsIgnoreCase(cors) && !"use-credentials".equalsIgnoreCase(cors)) {
            return null;
        }
        return OriginPolicy.corsSettings(cors);
    }

    /** Updates screen media used by hints. / 힌트에 적용할 화면 미디어를 갱신한다.
     * @param width viewport width / 뷰포트 폭
     * @param height viewport height / 뷰포트 높이
     * @return true when media changed / 미디어가 바뀌면 true */
    private boolean updateMedia(int width, int height) {
        if (media != null && media.getWidth() == width && media.getHeight() == height) {
            return false;
        }
        media = new MediaEnvironment(width, height);
        media.setScripting(document.isScriptingEnabled());
        return true;
    }

    /** Reconciles dynamic links, then queues their terminal events. / 동적 링크를 동기화하고 최종 이벤트를 예약한다.
     * @param width viewport width / 뷰포트 폭
     * @param height viewport height / 뷰포트 높이 */
    void update(int width, int height) {
        if (closed) {
            return;
        }
        String nextBase = document.getBaseUri();
        if (updateMedia(width, height) || version != document.getMutationVersion()
                || (base == null ? nextBase != null : !base.equals(nextBase))) {
            version = document.getMutationVersion();
            base = nextBase;
            Map<Element, Link> previous = links;
            links = new LinkedHashMap<Element, Link>();
            // 연결되어 있는 선행 링크만 추적하고 유지된 선언은 이벤트 중복을 막는다.
            for (Element element : document.getElementsByTagNameNS(Namespaces.HTML, "link").toList()) {
                consider(element, previous);
            }
        }
        // 파싱 소유권 이전 후에만 호출되므로 DOM 이벤트를 문서 큐에 올릴 수 있다.
        for (Map.Entry<Element, Link> entry : links.entrySet()) {
            Link link = entry.getValue();
            if (!link.eventQueued && link.status.result != null) {
                queueEvent(entry.getKey(), link);
            }
        }
    }

    /** Records one eligible hint and starts its request once. / 적용 가능한 힌트 하나를 기록하고 요청을 한 번 시작한다.
     * @param element linked element / 링크 요소
     * @param previous earlier bindings / 앞서 연결한 힌트 */
    private void consider(Element element, Map<Element, Link> previous) {
        if (element.getOwnerDocument() == document && element.isConnected() && ExternalLink.matchesMedia(element, media)) {
            boolean tcp = ExternalLink.hasRelation(element, "preconnect");
            if (tcp || ExternalLink.hasRelation(element, "dns-prefetch")) {
                String address = ExternalLink.address(element.getAttribute("href"), document.getBaseUri());
                considerConnection(address, document.getUrl(), ExternalLink.cors(element), tcp, document.getContentSecurityPolicy());
            }
        }
        ResourceRequest request = requestFor(element);
        if (request == null) {
            links.remove(element);
            return;
        }
        String preloadKey = PagePreloadCache.declarationKey(request);
        String key = eventKey(preloadKey, element);
        Link old = previous.get(element);
        if (old != null && old.key.equals(key)) {
            links.put(element, old);
            return;
        }
        // 최종 문서가 막은 선언은 독립적으로 오류를 보내고 다른 선언에서 쓸 선행 상태는 교체하지 않는다.
        Status status;
        if (permits(request.getContentSecurityPolicy(), request)) {
            status = register(request, preloadKey);
        } else {
            request.checkCspAddress(request.getUrl(), false);
            status = new Status(new Outcome(null));
        }
        if (status != null) {
            links.put(element, new Link(key, request, status));
        }
    }

    /** Handles DNS and TCP Link headers using the effective page address. / 유효한 페이지 주소로 DNS 및 TCP Link 헤더를 처리한다. */
    private void considerHeaderConnection(HttpLinkPreload hint, String page, ContentSecurityPolicy policy) {
        boolean tcp = hint.hasRelation("preconnect");
        if (tcp || hint.hasRelation("dns-prefetch")) {
            considerConnection(hint.address, page, headerCors(hint), tcp, policy);
        }
    }

    /** Filters and schedules a connection hint without making a fetch. / 연결 힌트를 선별해 가져오기 요청 없이 예약한다. */
    private void considerConnection(String address, String page, String cors, boolean tcp, ContentSecurityPolicy policy) {
        if (address == null || connectionHints.size() >= MAX_CONNECTION_HINTS) {
            return;
        }
        Origin source = Origin.of(page);
        Origin target = Origin.of(address);
        String scheme = target.getScheme();
        if (source.isOpaque() || target.isOpaque() || !("http".equals(scheme) || "https".equals(scheme))) {
            return;
        }
        ResourceRequest policyRequest = new ResourceRequest(address).setPurpose(RequestPurpose.XHR).setInitiator(source);
        if (!permits(policy, policyRequest)) {
            return;
        }
        boolean credentials = cors == null || "use-credentials".equals(cors) || source.isSameOrigin(target);
        String key = tcp ? "tcp " + target.serialize() + ' ' + credentials : "dns " + target.getHost();
        if (!connectionHints.contains(key) && resources.warmConnection(address, source, credentials, tcp)) {
            connectionHints.add(key);
        }
    }

    /** Checks a declaration against the policy before it is added to the shared preload cache.
     * 공유 선행 응답 캐시에 등록하기 전에 선언을 정책으로 검사한다.
     * @param policy the applicable policy or null / 적용 정책 또는 null
     * @param request typed preload request / 목적별 선행 요청
     * @return true when the declaration is allowed / 선언이 허용되면 true */
    private static boolean permits(ContentSecurityPolicy policy, ResourceRequest request) {
        return policy == null || policy.permits(request, request.getUrl(), false);
    }

    /** Distinguishes a changed nonce without incorporating later policy changes.
     * 이후 정책 변경의 영향 없이 nonce 변경을 구분한다.
     * @param preloadKey shared response key / 공유 응답 키
     * @param element link element / 링크 요소
     * @return event binding key / 이벤트 연결 키 */
    private static String eventKey(String preloadKey, Element element) {
        String nonce = element.getAttribute("nonce");
        return nonce == null ? preloadKey : preloadKey + "\n" + nonce;
    }

    /** Starts an eligible request once for all corresponding declarations. / 적용 가능한 요청을 같은 선언 전체에 대해 한 번 시작한다.
     * @param request configured preload / 설정한 선행 요청
     * @param key matching key / 일치 키
     * @return shared status or null when the per-document limit is reached / 공유 상태. 문서별 상한에 도달하면 null */
    private Status register(ResourceRequest request, String key) {
        Status status = requests.get(key);
        if (status == null && requests.size() < MAX_REQUESTS) {
            final Status pending = new Status(null);
            status = pending;
            requests.put(key, pending);
            if (!resources.preload(request, new PagePreloadCache.Completion() {
                /** Records the terminal result and requests a document pass. / 완료 결과를 기록하고 문서 처리를 요청한다.
                 * @param response completed response or null / 완료 응답 또는 null */
                public void complete(ResourceResponse response) {
                    pending.result = new Outcome(response);
                    Runnable notify = changed;
                    if (!closed && notify != null) {
                        notify.run();
                    }
                }
            })) {
                status.result = new Outcome(null);
            }
        }
        return status;
    }

    /** Resolves the requested destination and its selected request variant. / 요청 목적과 선택한 요청 변형을 해석한다.
     * @param element connected declaration / 연결된 선언
     * @return typed resource request or null / 목적별 리소스 요청 또는 null */
    private ResourceRequest requestFor(Element element) {
        if (element.getOwnerDocument() != document || !element.isConnected() || !ExternalLink.hasRelation(element, "preload")
                || !ExternalLink.matchesMedia(element, media)) {
            return null;
        }
        ResourceRequest request = typedRequest(document.getBaseUri(), document.getUrl(), element.getAttribute("href"), element.getAttribute("as"),
                element.getAttribute("type"),
                element.getAttribute("integrity"), ExternalLink.cors(element), element.getAttribute("imagesrcset"),
                element.getAttribute("imagesizes"), element.getAttribute("referrerpolicy"));
        return request == null ? null : request.setCspMetadata(element.getAttribute("nonce"), false);
    }

    /** Configures a preload from eligible markup or header options. / 적용 가능한 마크업 또는 헤더 옵션으로 선행 요청을 구성한다.
     * @param base source URL for relative addresses / 상대 주소의 기준 URL
     * @param page origin and referrer address / 오리진과 참조 주소
     * @param href default target address / 기본 대상 주소
     * @param destination destination keyword / 목적 키워드
     * @param type advisory MIME type / 참고 MIME 타입
     * @param integrity integrity metadata / 무결성 메타데이터
     * @param cors normalized CORS state / 정규화 CORS 상태
     * @param srcset responsive image candidates / 반응형 이미지 후보
     * @param sizes responsive image sizes / 반응형 이미지 크기
     * @param referrerPolicy optional referrer policy / 선택 참조 정책
     * @return request or null / 요청 또는 null */
    private ResourceRequest typedRequest(String base, String page, String href, String destination, String type, String integrity, String cors,
            String srcset, String sizes, String referrerPolicy) {
        String mime = ContentType.mimeOf(type);
        boolean unspecified = type == null || type.trim().length() == 0;
        if ("image".equalsIgnoreCase(destination)) {
            if (!unspecified && !ImageDecoders.isSupportedMime(mime)) {
                return null;
            }
            if (media != null) {
                ImageSelection.Choice choice = ImageSelection.selectSourceSet(href, srcset, sizes, media);
                href = choice == null ? null : choice.getUrl();
            }
        }
        String url = ExternalLink.address(href, base);
        if (url == null || !SchemePolicy.isFetchAllowed(url)) {
            return null;
        }
        ResourceRequest request = forDestination(destination, mime, unspecified, url, cors);
        if (request != null) {
            request.setReferrer(page).setReferrerPolicy(LinkAttributeValues.referrerPolicy(referrerPolicy)).setIntegrity(integrity);
        }
        return request;
    }

    /** Selects the ordinary request builder for a supported preload destination. / 지원 선행 요청 목적에 맞는 일반 요청 생성기를 고른다.
     * @param destination destination keyword / 목적 키워드
     * @param mime MIME type essence / MIME 타입 본질 값
     * @param unspecified whether the author omitted the MIME hint / 작성자가 MIME 힌트를 생략했는지 여부
     * @param url chosen absolute address / 선택한 절대 주소
     * @param cors normalized CORS state / 정규화 CORS 상태
     * @return the request or null / 요청 또는 null */
    private ResourceRequest forDestination(String destination, String mime, boolean unspecified, String url, String cors) {
        if ("image".equalsIgnoreCase(destination)) {
            return resources.imageRequest(url, cors);
        }
        if ("style".equalsIgnoreCase(destination) && (unspecified || "text/css".equals(mime))) {
            return resources.stylesheetRequest(url, cors);
        }
        if ("font".equalsIgnoreCase(destination) && (unspecified || fontType(mime))) {
            return resources.fontRequest(url, cors);
        }
        if ("script".equalsIgnoreCase(destination) && (unspecified || PageScripts.isJavaScriptMimeType(mime))) {
            return resources.scriptPreloadRequest(url, cors);
        }
        if ("fetch".equalsIgnoreCase(destination)) {
            return resources.webPreloadRequest(url, false, cors);
        }
        if ("track".equalsIgnoreCase(destination) && (unspecified || "text/vtt".equals(mime))) {
            return resources.webPreloadRequest(url, true, cors);
        }
        return null;
    }

    /** Recognizes font types the CSS font loader can use. / CSS 글꼴 로더에서 사용할 수 있는 글꼴 타입을 확인한다.
     * @param mime normalized MIME type / 정규화한 MIME 타입
     * @return true for a supported font container / 지원하는 글꼴 컨테이너면 true */
    private static boolean fontType(String mime) {
        return "font/ttf".equals(mime) || "font/otf".equals(mime) || "font/sfnt".equals(mime)
                || "font/woff".equals(mime) || "font/woff2".equals(mime) || "application/font-sfnt".equals(mime)
                || "application/font-woff".equals(mime) || "application/x-font-ttf".equals(mime) || "application/x-font-opentype".equals(mime);
    }

    /** Queues a link event without reentering the renderer from a script callback. / 스크립트 콜백이 렌더러에 재진입하지 않도록 링크 이벤트를 예약한다.
     * @param element link to notify / 통지할 링크
     * @param link tracked binding / 추적 중인 연결 */
    private void queueEvent(final Element element, final Link link) {
        link.eventQueued = session.submitDocumentTask(new Runnable() {
            /** Sends the event only to a declaration that is still current. / 아직 유효한 선언에만 이벤트를 보낸다. */
            public void run() {
                if (closed || links.get(element) != link) {
                    return;
                }
                ResourceRequest request = requestFor(element);
                if (request == null || !link.key.equals(eventKey(PagePreloadCache.declarationKey(request), element))) {
                    link.eventQueued = false;
                    return;
                }
                Event event = new Event(link.status.result.permits(link.request) ? "load" : "error", false, false);
                if (scripts == null) {
                    element.dispatchTrustedEvent(event);
                } else {
                    scripts.dispatchTrustedEvent(element, event);
                }
            }
        });
    }

    /** Drops pending DOM deliveries when the presentation retires. / 표현 상태가 폐기되면 대기 중인 DOM 통지를 버린다. */
    void close() {
        closed = true;
    }

    /** Request result shared by all declarations of the same typed key. / 같은 목적 키의 선언들이 공유하는 요청 결과. */
    private static final class Status {
        /** Null until the fetch completes. / 요청이 완료될 때까지 null. */
        volatile Outcome result;

        /** Creates a pending or rejected result. / 대기 또는 거부 결과를 만든다.
         * @param result null for a pending result / 대기 결과이면 null */
        Status(Outcome result) {
            this.result = result;
        }
    }

    /** Keeps the effective successful address without retaining the response bytes.
     * 응답 바이트를 보관하지 않고 성공 응답의 유효 주소만 유지한다. */
    private static final class Outcome {
        /** Effective URL on success, null on failure. / 성공 시 유효 URL. 실패 시 null. */
        private final String finalUrl;

        /** Copies the information needed to check a link's terminal event. / 링크 최종 이벤트에 필요한 정보를 복사한다.
         * @param response completed response or null / 완료 응답 또는 null */
        Outcome(ResourceResponse response) {
            finalUrl = response != null && response.getFailureKind() == FailureKind.NONE ? response.getFinalUrl() : null;
        }

        /** Applies the declaration's policy to a successful preload. / 성공한 선행 응답에 선언 당시 정책을 적용한다.
         * @param request actual declaration request / 실제 선언 요청
         * @return true if it may observe a successful result / 성공 결과를 관찰해도 되면 true */
        boolean permits(ResourceRequest request) {
            ContentSecurityPolicy policy = request.getContentSecurityPolicy();
            return finalUrl != null && (policy == null || policy.permitsResponseAddress(request, finalUrl));
        }
    }

    /** One declaration and its event state. / 선언 한 개와 해당 이벤트 상태. */
    private static final class Link {
        /** Typed request cache key. / 목적별 요청 캐시 키. */
        final String key;
        /** Request selected when this declaration was connected. / 선언이 연결될 때 선택한 요청. */
        final ResourceRequest request;
        /** Shared fetch result. / 공유 요청 결과. */
        final Status status;
        /** True when the link event was submitted. / 링크 이벤트가 제출되었으면 true. */
        boolean eventQueued;

        /** Stores the link binding. / 링크 연결을 보관한다.
         * @param key typed request key / 목적별 요청 키
         * @param request request with its initial policy / 최초 정책을 포함한 요청
         * @param status shared result / 공유 결과 */
        Link(String key, ResourceRequest request, Status status) {
            this.key = key;
            this.request = request;
            this.status = status;
        }
    }
}
