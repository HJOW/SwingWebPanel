package org.duckdns.hjow.swingwebpanel.core;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.content.ContentType;
import org.duckdns.hjow.swingwebpanel.css.media.MediaEnvironment;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoders;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.SchemePolicy;
import org.duckdns.hjow.swingwebpanel.render.ImageSelection;

/** Discovers typed preload links during parsing and after document or viewport changes.
 * 파싱 중 및 문서나 뷰포트 변경 뒤 목적이 지정된 선행 링크를 찾는다. */
final class PageLinkPreloads {
    /** Maximum URL and mode combinations tracked per document. / 문서에서 추적하는 URL·모드 조합의 상한. */
    private static final int MAX_REQUESTS = 256;
    /** Document queue used for link events after parser ownership returns. / 파서 소유권 반환 뒤 링크 이벤트를 보내는 문서 큐. */
    private final BrowserSession session;
    /** Owning DOM. / 소유 DOM. */
    private final Document document;
    /** Document resource requests and preload cache. / 문서 리소스 요청과 선행 요청 캐시. */
    private final PageResources resources;
    /** Requests that another render pass from a resource worker when needed. / 필요하면 리소스 작업자가 다시 렌더링을 요청하는 콜백. */
    private final Runnable changed;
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

    /** Installs the script event dispatcher before ownership transfer. / 소유권 이전 전 스크립트 이벤트 디스패처를 설치한다.
     * @param scripts script host / 스크립트 호스트 */
    void setScripts(PageScripts scripts) {
        this.scripts = scripts;
    }

    /** Registers a just-inserted markup link before later parser resource requests. / 이후 파서 리소스 요청 전에 방금 삽입한 마크업 링크를 등록한다.
     * @param element parser element / 파서 요소
     * @param width screen viewport width / 화면 뷰포트 폭
     * @param height screen viewport height / 화면 뷰포트 높이 */
    void parserElement(Element element, int width, int height) {
        if (!closed && Namespaces.HTML.equals(element.getNamespaceURI()) && "link".equals(element.getLocalName())
                && ExternalLink.hasRelation(element, "preload")) {
            updateMedia(width, height);
            consider(element, links);
        }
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
        ResourceRequest request = requestFor(element);
        if (request == null) {
            return;
        }
        String key = PagePreloadCache.key(request);
        Status status = requests.get(key);
        if (status == null && requests.size() < MAX_REQUESTS) {
            final Status pending = new Status();
            status = pending;
            requests.put(key, pending);
            if (!resources.preload(request, new PageResources.PrefetchWaiter() {
                /** Records the terminal result and requests a document pass. / 완료 결과를 기록하고 문서 처리를 요청한다.
                 * @param success true for a fetched response / 응답을 가져왔으면 true */
                public void prefetchDone(boolean success) {
                    pending.result = Boolean.valueOf(success);
                    if (!closed) {
                        changed.run();
                    }
                }
            })) {
                status.result = Boolean.FALSE;
            }
        }
        if (status != null) {
            Link old = previous.get(element);
            links.put(element, old != null && old.status == status ? old : new Link(key, status));
        }
    }

    /** Resolves the requested destination and its selected request variant. / 요청 목적과 선택한 요청 변형을 해석한다.
     * @param element connected declaration / 연결된 선언
     * @return typed resource request or null / 목적별 리소스 요청 또는 null */
    private ResourceRequest requestFor(Element element) {
        if (element.getOwnerDocument() != document || !element.isConnected() || !ExternalLink.hasRelation(element, "preload")
                || !ExternalLink.matchesMedia(element, media)) {
            return null;
        }
        // 무결성 비교가 연결되기 전에는 검증을 선언한 링크를 선행 캐시에 넣지 않는다.
        String integrity = element.getAttribute("integrity");
        if (integrity != null && integrity.trim().length() != 0) {
            return null;
        }
        String destination = element.getAttribute("as");
        String type = element.getAttribute("type");
        String mime = ContentType.mimeOf(type);
        boolean unspecified = type == null || type.trim().length() == 0;
        String href = element.getAttribute("href");
        if ("image".equalsIgnoreCase(destination)) {
            if (!unspecified && !ImageDecoders.isSupportedMime(mime)) {
                return null;
            }
            ImageSelection.Choice choice = ImageSelection.selectSourceSet(href, element.getAttribute("imagesrcset"),
                    element.getAttribute("imagesizes"), media);
            href = choice == null ? null : choice.getUrl();
        }
        String url = ExternalLink.address(href, document.getBaseUri());
        if (url == null || !SchemePolicy.isFetchAllowed(url)) {
            return null;
        }
        String cors = ExternalLink.cors(element);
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
                if (request == null || !link.key.equals(PagePreloadCache.key(request))) {
                    link.eventQueued = false;
                    return;
                }
                Event event = new Event(link.status.result.booleanValue() ? "load" : "error", false, false);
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
        volatile Boolean result;

        /** Creates a pending result. / 대기 결과를 만든다. */
        Status() {
        }
    }

    /** One declaration and its event state. / 선언 한 개와 해당 이벤트 상태. */
    private static final class Link {
        /** Typed request cache key. / 목적별 요청 캐시 키. */
        final String key;
        /** Shared fetch result. / 공유 요청 결과. */
        final Status status;
        /** True when the link event was submitted. / 링크 이벤트가 제출되었으면 true. */
        boolean eventQueued;

        /** Stores the link binding. / 링크 연결을 보관한다.
         * @param key typed request key / 목적별 요청 키
         * @param status shared result / 공유 결과 */
        Link(String key, Status status) {
            this.key = key;
            this.status = status;
        }
    }
}
