package org.duckdns.hjow.swingwebpanel.core;

import java.util.LinkedHashMap;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Schedules one speculative HTTP request at a time for a document. / 문서의 선행 HTTP 요청을 한 번에 하나씩 예약한다. */
final class PageLinkPrefetches implements Runnable {
    /** Maximum distinct speculative requests retained for a document. / 문서가 추적하는 서로 다른 선행 요청 상한. */
    private static final int MAX_REQUESTS = 256;
    /** Document queue used for discovery and trusted events. / 탐색과 신뢰 이벤트에 쓰는 문서 큐. */
    private final BrowserSession session;
    /** Owning DOM. / 소유 DOM. */
    private final Document document;
    /** Network access with the page's request settings and cancellation. / 페이지 요청 설정과 취소를 따르는 네트워크 접근. */
    private final PageResources resources;
    /** One result per distinct URL, CORS mode and policy. / URL·CORS 모드·정책 조합별 결과 하나. */
    private final Map<PageResources.ResourceKey, Request> requests = new LinkedHashMap<PageResources.ResourceKey, Request>();
    /** Connected elements in document order with a matching hint. / 힌트가 일치하는 연결 요소. 문서 순서로 보관한다. */
    private Map<Element, Link> links = new LinkedHashMap<Element, Link>();
    /** Script event dispatcher assigned once before document ownership is transferred. / 문서 소유권 이전 전 한 번 정하는 스크립트 이벤트 디스패처. */
    private PageScripts scripts;
    /** DOM version for the last scan. / 마지막 스캔의 DOM 버전. */
    private long version = -1;
    /** Last base address used for discovery. / 마지막 탐색에 사용한 기준 주소. */
    private String base;
    /** Whether a document task has already been accepted. / 문서 작업이 이미 제출되었는지 여부. */
    private boolean queued;
    /** Whether a request is on a worker. / 작업자에서 요청을 처리 중인지 여부. */
    private boolean fetching;
    /** Set when the owning presentation retires, including from another thread. / 다른 스레드에서 표현 상태를 폐기할 때도 설정한다. */
    private volatile boolean closed;

    /** Creates the document-owned scheduler. / 문서 소유 예약기를 만든다.
     * @param session owner of the document queue / 문서 큐 소유자
     * @param document owning DOM / 소유 DOM
     * @param resources page resource service / 페이지 리소스 서비스 */
    PageLinkPrefetches(BrowserSession session, Document document, PageResources resources) {
        this.session = session;
        this.document = document;
        this.resources = resources;
    }

    /** Provides the script event checkpoint when JavaScript is active. / 자바스크립트가 활성화되면 스크립트 이벤트 검사점을 연결한다.
     * @param scripts owning script host / 소유 스크립트 호스트 */
    void setScripts(PageScripts scripts) {
        this.scripts = scripts;
    }

    /** Schedules discovery after the renderer has requested its resources. / 렌더러가 자기 리소스를 요청한 뒤 탐색을 예약한다. */
    void schedule() {
        if (!closed && !queued && needsScan()) {
            queued = session.submitDocumentTask(this);
        }
    }

    /** Checks link-affecting document input. / 링크에 영향을 주는 문서 입력을 확인한다.
     * @return true if discovery is required / 다시 탐색해야 하면 true */
    private boolean needsScan() {
        String currentBase = document.getBaseUri();
        return version != document.getMutationVersion() || (base == null ? currentBase != null : !base.equals(currentBase));
    }

    /** Reconciles connected hints, then starts the next eligible request on a worker. / 연결된 힌트를 동기화하고 다음 요청을 작업자에 제출한다. */
    public void run() {
        queued = false;
        if (closed) {
            return;
        }
        if (needsScan()) {
            version = document.getMutationVersion();
            base = document.getBaseUri();
            Map<Element, Link> previous = links;
            links = new LinkedHashMap<Element, Link>();
            // HTML5 2014의 link, a, area를 각각 연결된 트리에서 수집한다.
            scan("link", previous);
            scan("a", previous);
            scan("area", previous);
        }
        // 완료된 요청은 먼저 통지하고 진행 가능한 요청 하나만 제출한다.
        for (Map.Entry<Element, Link> entry : links.entrySet()) {
            Element element = entry.getKey();
            Link link = entry.getValue();
            if (closed || !stillMatches(element, link.request)) {
                continue;
            }
            if (link.request.result != null) {
                deliver(element, link);
            } else if (!fetching) {
                start(link.request);
            }
        }
    }

    /** Collects the selected HTML element type without retaining detached elements. / 분리 요소를 붙잡지 않고 지정 HTML 요소 종류를 모은다.
     * @param name HTML local name / HTML 로컬 이름
     * @param previous previous connected declarations / 이전 연결 선언 */
    private void scan(String name, Map<Element, Link> previous) {
        // 같은 요청을 가리키는 요소들은 네트워크 결과를 공유하고 이벤트 상태는 각자 갖는다.
        for (Element element : document.getElementsByTagNameNS(Namespaces.HTML, name).toList()) {
            if (!ExternalLink.hasRelation(element, "prefetch")) {
                continue;
            }
            String url = address(element, base);
            if (url == null) {
                continue;
            }
            String cors = ExternalLink.cors(element);
            Link prior = previous.get(element);
            // 살아 있는 기존 힌트는 처음 선정한 정책과 응답 상태를 유지한다.
            if (prior != null && url.equals(prior.request.address) && (cors == null ? prior.request.cors == null : cors.equals(prior.request.cors))) {
                links.put(element, prior);
                continue;
            }
            ContentSecurityPolicy policy = document.getContentSecurityPolicy();
            PageResources.ResourceKey key = new PageResources.ResourceKey(cors + " " + url, policy);
            Request request = requests.get(key);
            if (request == null && requests.size() < MAX_REQUESTS) {
                request = new Request(url, cors, policy);
                requests.put(key, request);
            }
            if (request != null) {
                links.put(element, new Link(request));
            }
        }
    }

    /** Resolves a prefetch target that can use the HTTP cache. / HTTP 캐시를 이용할 수 있는 선행 요청 주소를 해석한다.
     * @param element connected hint element / 연결된 힌트 요소
     * @param base document base / 문서 기준 주소
     * @return fragment-free HTTP(S) address or null / 프래그먼트를 뺀 HTTP(S) 주소 또는 null */
    private static String address(Element element, String base) {
        String url = ExternalLink.address(element, base);
        String scheme = UrlUtil.getScheme(url);
        return "http".equals(scheme) || "https".equals(scheme) ? UrlUtil.stripFragment(url) : null;
    }

    /** Rechecks declarations before acting after a callback or queue delay. / 콜백이나 큐 대기 뒤 실행하기 전에 선언을 다시 확인한다.
     * @param element declaring DOM element / 선언한 DOM 요소
     * @param request selected request / 선택 요청
     * @return true if the same hint is still connected / 같은 힌트가 아직 연결되어 있으면 true */
    private boolean stillMatches(Element element, Request request) {
        String cors = ExternalLink.cors(element);
        return element.getOwnerDocument() == document && element.isConnected() && ExternalLink.hasRelation(element, "prefetch")
                && request.address.equals(address(element, document.getBaseUri())) && (cors == null ? request.cors == null : cors.equals(request.cors));
    }

    /** Submits one request and marshals the completion back to the document. / 요청 하나를 제출하고 완료를 문서 큐로 보낸다.
     * @param request selected request / 선택 요청 */
    private void start(final Request request) {
        fetching = true;
        resources.prefetch(request.address, request.cors, request.policy, new PageResources.PrefetchWaiter() {
            /** Queues the result without touching the DOM on the worker. / 작업자에서 DOM에 접근하지 않고 결과를 큐에 올린다.
             * @param success whether the response arrived without a network error / 네트워크 오류 없이 응답이 도착했는지 여부 */
            public void prefetchDone(final boolean success) {
                if (!closed) {
                    session.submitDocumentTask(new Runnable() {
                        /** Delivers the result and continues scanning. / 결과를 전달하고 탐색을 이어 간다. */
                        public void run() {
                            if (!closed) {
                                fetching = false;
                                request.result = Boolean.valueOf(success);
                                PageLinkPrefetches.this.run();
                            }
                        }
                    });
                }
            }
        });
    }

    /** Dispatches a terminal event for a live link declaration exactly once. / 연결된 link 선언에 최종 이벤트를 한 번 전달한다.
     * @param element declaring element / 선언한 요소
     * @param link per-element hint state / 요소별 힌트 상태 */
    private void deliver(Element element, Link link) {
        if (link.delivered || !"link".equals(element.getLocalName())) {
            return;
        }
        link.delivered = true;
        Event event = new Event(link.request.result.booleanValue() ? "load" : "error", false, false);
        if (scripts == null) {
            element.dispatchTrustedEvent(event);
        } else {
            scripts.dispatchTrustedEvent(element, event);
        }
    }

    /** Prevents late completion from observing the ageing DOM. / 늦은 완료가 이전 DOM을 관측하지 못하게 한다. */
    void close() {
        closed = true;
    }

    /** Metadata and a terminal result shared by duplicate declarations. / 같은 요청 선언이 공유하는 메타데이터와 최종 결과. */
    private static final class Request {
        /** Normalized HTTP address. / 정규화 HTTP 주소. */
        final String address;
        /** CORS attribute state, or null. / CORS 속성 상태 또는 null. */
        final String cors;
        /** Document policy selected for the request. / 요청에 선택한 문서 정책. */
        final ContentSecurityPolicy policy;
        /** Null until the request completes. / 요청 완료 전에는 null. */
        Boolean result;

        /** Stores a request key. / 요청 키를 보관한다.
         * @param address normalized HTTP address / 정규화 HTTP 주소
         * @param cors CORS attribute state / CORS 속성 상태
         * @param policy policy captured from the document / 문서에서 확보한 정책 */
        Request(String address, String cors, ContentSecurityPolicy policy) {
            this.address = address;
            this.cors = cors;
            this.policy = policy;
        }
    }

    /** Per-element event delivery flag for a shared request. / 공유 요청에 대한 요소별 이벤트 전달 표시. */
    private static final class Link {
        /** Referenced shared request. / 참조한 공유 요청. */
        final Request request;
        /** True once the element received its terminal event. / 요소에 최종 이벤트를 전달했으면 true. */
        boolean delivered;

        /** Binds an element to its result stream. / 요소에 해당 요청 결과를 연결한다.
         * @param request shared request / 공유 요청 */
        Link(Request request) {
            this.request = request;
        }
    }
}
