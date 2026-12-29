package org.duckdns.hjow.swingwebpanel.core;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameLimits;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameUrls;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.core.frames.SandboxFlags;
import org.duckdns.hjow.swingwebpanel.css.cascade.StyleResolver;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.DomMutationListener;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.HtmlObjectData;
import org.duckdns.hjow.swingwebpanel.dom.MutationRecord;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.js.host.BrowsingContext;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.render.FramePicture;
import org.duckdns.hjow.swingwebpanel.render.FrameSource;
import org.duckdns.hjow.swingwebpanel.render.ImageResource;

/**
 * The nested browsing contexts of one document: it watches the DOM for <code>iframe</code> and <code>frame</code> elements and keeps one
 * {@link FrameContext} for each connected one (HTML5 REC 2014-10-28 4.7.2: a browsing context is created when the element is inserted and
 * discarded when it is removed; changes of <code>src</code>, <code>srcdoc</code> and <code>name</code> are processed again). The set is also
 * the source of the frame pictures for the renderer and tells the page whether frames are still loading.
 * <p>
 * All work on the contexts happens on the document queue of the component, which owns every document of a page. The listener only records that
 * a scan is needed and queues it; before the page is confirmed nothing is created (the loader thread owns the tree), but the page already
 * reports pending frames so that its <code>load</code> event waits for them.
 * <p>
 * 문서 하나의 중첩된 브라우징 문맥: DOM 에서 <code>iframe</code>, <code>frame</code> 요소를 관찰하며 연결된 요소마다 {@link FrameContext} 하나를 둔다
 * (HTML5 REC 2014-10-28 4.7.2: 브라우징 문맥은 요소가 삽입될 때 만들고 제거될 때 버리며 <code>src</code>, <code>srcdoc</code>, <code>name</code>
 * 변경은 다시 처리한다). 이 집합은 렌더러에 프레임 그림을 주는 공급원이기도 하고, 프레임이 아직 로딩 중인지 페이지에 알려 준다.
 * <p>
 * 문맥에 대한 모든 작업은 한 페이지의 모든 문서를 소유한 컴포넌트의 문서 큐에서 한다. 리스너는 검사가 필요하다는 것만 기록하고 큐에 올린다. 페이지가
 * 확정되기 전에는 아무것도 만들지 않지만(로더 스레드가 트리를 소유함) 페이지는 이미 프레임이 대기 중임을 알려, 페이지의 <code>load</code> 이벤트가
 * 프레임을 기다리게 한다.
 */
final class FrameSet implements FrameSource, DomMutationListener, Runnable {

    /**
     * What all frame sets of one top-level page share: the component, the loader that reads and parses frame documents, the navigation that
     * the page belongs to, the count of frames and the cancellation of the whole tree.
     * <p>
     * 최상위 페이지 하나의 모든 프레임 집합이 공유하는 것: 컴포넌트, 프레임 문서를 읽고 파싱하는 로더, 페이지가 속한 이동, 프레임 수, 트리 전체의 취소.
     */
    static final class Tree implements CancelToken.Hook {
        /** The component state. / 컴포넌트 상태. */
        final BrowserSession session;
        /** The view that creates presentation states for documents that come without one. / 표현 상태 없이 온 문서를 위해 표현 상태를 만드는 뷰. */
        final PageView view;
        /** The loader of frame documents. / 프레임 문서의 로더. */
        final ParsingPageLoader loader;
        /** The number of the navigation of the page, which the requests of frames carry. / 페이지의 이동 번호. 프레임의 요청이 가진다. */
        final int requestId;
        /** True if the navigation of the page bypasses the caches (<code>refresh(true)</code>); the frames of the page do the same. / 페이지의 이동이 캐시를 우회하면(<code>refresh(true)</code>) true. 페이지의 프레임도 같게 한다. */
        final boolean force;
        /** Whether the tree was closed. / 트리가 닫혔는지 여부. */
        private volatile boolean closed;
        /** The number of frames of the page. / 페이지의 프레임 수. */
        private final AtomicInteger count = new AtomicInteger();
        /** Increases for every new frame in this top-level navigation. / 이 최상위 탐색에서 새 프레임을 만들 때마다 증가한다. */
        private final AtomicInteger frameNumbers = new AtomicInteger();
        /** The frame set of the top-level document. / 최상위 문서의 프레임 집합. */
        private volatile FrameSet top;
        /** The browsing context of the top-level document as the scripts see it, or null if it has no script host. / 스크립트가 보는 최상위 문서의 브라우징 문맥. 스크립트 호스트가 없으면 null. */
        private volatile BrowsingContext topContext;

        /**
         * Returns the browsing context of the top-level document.
         * <p>
         * 최상위 문서의 브라우징 문맥을 반환한다.
         *
         * @return the context or null / 문맥 또는 null
         */
        BrowsingContext topContext() {
            return topContext;
        }

        /**
         * Creates the tree of a top-level page and ties it to the cancellation of its navigation.
         * <p>
         * 최상위 페이지의 트리를 만들고 그 이동의 취소에 묶는다.
         *
         * @param session   the component / 컴포넌트
         * @param loader    the frame document loader / 프레임 문서 로더
         * @param view      the view of the component / 컴포넌트의 뷰
         * @param requestId the navigation number / 이동 번호
         * @param token     the cancellation of the navigation / 이동의 취소
         * @param force     true if the navigation bypasses the caches / 이동이 캐시를 우회하면 true
         */
        Tree(BrowserSession session, ParsingPageLoader loader, PageView view, int requestId, CancelToken token, boolean force) {
            this.force = force;
            this.view = view;
            this.session = session;
            this.loader = loader;
            this.requestId = requestId;
            token.addHook(this);
        }

        /**
         * Reserves a frame for the page.
         * <p>
         * 페이지의 프레임 하나를 예약한다.
         *
         * @return false if the page has too many frames / 페이지에 프레임이 너무 많으면 false
         */
        boolean reserve() {
            if (count.incrementAndGet() > FrameLimits.MAX_FRAMES_PER_PAGE) {
                count.decrementAndGet();
                return false;
            }
            return true;
        }

        /** Assigns a frame number that is not recycled during this navigation. / 이 탐색 동안 재사용하지 않을 프레임 번호를 배정한다.
         * @return nonzero frame number / 0이 아닌 프레임 번호 */
        int newFrameNumber() {
            return frameNumbers.incrementAndGet();
        }

        /**
         * Gives a reserved frame back.
         * <p>
         * 예약한 프레임을 돌려준다.
         */
        void release() {
            count.decrementAndGet();
        }

        /**
         * Returns the number of frames of the page.
         * <p>
         * 페이지의 프레임 수를 반환한다.
         *
         * @return the count / 개수
         */
        int size() {
            return count.get();
        }

        /**
         * Tells whether the tree was closed.
         * <p>
         * 트리가 닫혔는지 알려 준다.
         *
         * @return true if closed / 닫혔으면 true
         */
        boolean isClosed() {
            return closed;
        }

        /**
         * Closes the whole tree when the navigation of the page is cancelled or the page is replaced.
         * <p>
         * 페이지의 이동이 취소되거나 페이지가 교체되면 트리 전체를 닫는다.
         */
        public void onCancel() {
            closed = true;
            FrameSet set = top;
            if (set != null) {
                set.close();
            }
        }
    }

    /** The data that all frames of the page share. / 페이지의 모든 프레임이 공유하는 데이터. */
    final Tree tree;

    /** The frame whose document this set belongs to, or null for the top-level document. / 이 집합이 속한 문서의 프레임. 최상위 문서이면 null. */
    final FrameContext owner;

    /** The document that is watched. / 관찰하는 문서. */
    final Document document;

    /** The presentation of the document, told when a frame changes. / 문서의 표현 상태. 프레임이 바뀌면 알린다. */
    final PagePresentation presentation;

    /** The script host of the document or null if scripts cannot run there. / 문서의 스크립트 호스트. 스크립트를 실행할 수 없으면 null. */
    final PageRuntime runtime;

    /** The contexts in tree order; guarded by this object. / 트리 순서의 문맥. 이 객체로 보호한다. */
    private final List<FrameContext> contexts = new ArrayList<FrameContext>();

    /** The contexts by element; guarded by this object. / 요소별 문맥. 이 객체로 보호한다. */
    private final Map<Element, FrameContext> byElement = new IdentityHashMap<Element, FrameContext>();

    /** The last object response evaluated for reporting on each element, guarded by this set.
     * 삽입 위반을 보고할 수 있게 평가한 요소별 마지막 object 응답. 프레임 집합으로 잠근다. */
    private final Map<Element, PageResources.ObjectDocument> reportedObjects = new WeakHashMap<Element, PageResources.ObjectDocument>();

    /** Bitmap and failed object events which are not sent by frame contexts. / 프레임 문맥이 보내지 않는 비트맵과 실패 object 이벤트. */
    private final ObjectLoadEvents objectEvents = new ObjectLoadEvents(this);

    /** True once the page was confirmed and contexts may be created. / 페이지가 확정되어 문맥을 만들 수 있게 되면 true. */
    private volatile boolean activated;

    /** True once the set was closed. / 집합이 닫히면 true. */
    private volatile boolean closed;

    /** True once the document got a frame element (before the contexts exist). / 문서에 프레임 요소가 생기면(문맥이 생기기 전에) true. */
    private volatile boolean sawFrames;

    /** True after a scan finds an object that may depend on style changes. / 검사에서 스타일에 의존하는 object를 찾았으면 true. */
    private volatile boolean sawObjects;

    /** The confirmed top-level snapshot that the scripts of the frames are validated against. / 프레임의 스크립트를 검증하는 기준인 확정된 최상위 스냅샷. */
    private volatile PageSnapshot topSnapshot;

    /** True while a scan waits in the document queue. / 검사가 문서 큐에서 대기하는 동안 true. */
    private final AtomicBoolean scanQueued = new AtomicBoolean();

    /**
     * Creates the set of a document and starts observing it; call before the document is parsed.
     * <p>
     * 문서의 집합을 만들고 관찰을 시작한다. 문서를 파싱하기 전에 부른다.
     *
     * @param tree         the shared data / 공유 데이터
     * @param owner        the frame of the document or null / 문서의 프레임. 없으면 null
     * @param document     the document / 문서
     * @param presentation the presentation of the document / 문서의 표현 상태
     * @param runtime      the script host or null / 스크립트 호스트 또는 null
     */
    private FrameSet(Tree tree, FrameContext owner, Document document, PagePresentation presentation, PageRuntime runtime) {
        this.tree = tree;
        this.owner = owner;
        this.document = document;
        this.presentation = presentation;
        this.runtime = runtime;
    }

    /**
     * Creates the frame set of a page that is about to be parsed. The top-level document starts a new tree; the document of a frame joins the
     * tree of its parent.
     * <p>
     * 곧 파싱할 페이지의 프레임 집합을 만든다. 최상위 문서는 새 트리를 시작하고, 프레임의 문서는 부모의 트리에 들어간다.
     *
     * @param session      the component / 컴포넌트
     * @param loader       the frame document loader / 프레임 문서 로더
     * @param view         the view of the component / 컴포넌트의 뷰
     * @param request      the navigation request of the page / 페이지의 이동 요청
     * @param document     the new document / 새 문서
     * @param presentation the presentation of the document / 문서의 표현 상태
     * @param runtime      the script host or null / 스크립트 호스트 또는 null
     * @param frame        the frame of the document, or null for the top-level document / 문서의 프레임. 최상위 문서이면 null
     * @return the set / 집합
     */
    static FrameSet create(BrowserSession session, ParsingPageLoader loader, PageView view, NavigationRequest request, Document document,
            PagePresentation presentation, PageRuntime runtime, FrameContext frame) {
        Tree tree = frame != null ? frame.owner.tree : new Tree(session, loader, view, request.getId(), request.getCancelToken(), request.isForce());
        FrameSet set = new FrameSet(tree, frame, document, presentation, runtime);
        if (frame == null) {
            tree.top = set;
            tree.topContext = runtime == null ? null : runtime.getBrowsingContext();
        }
        document.addMutationListener(set);
        return set;
    }

    /**
     * Records that frame elements were inserted, removed or changed, and queues a scan.
     * <p>
     * 프레임 요소가 삽입, 제거, 변경되었음을 기록하고 검사를 예약한다.
     *
     * @param record    the change / 변경
     * @param connected true if the target is part of the document / 대상이 문서의 일부이면 true
     */
    public void mutated(MutationRecord record, boolean connected) {
        if (closed || !connected) {
            return;
        }
        boolean relevant = false;
        if (record.getType() == MutationRecord.CHILD_LIST) {
            relevant = containsFrame(record.getAddedNodes());
            if (relevant) {
                sawFrames = true;
            }
            relevant = relevant || containsFrame(record.getRemovedNodes());
            if (!relevant && sawObjects) {
                requestScan();
            }
        } else if (record.getType() == MutationRecord.ATTRIBUTES) {
            String name = record.getAttributeName();
            Node target = record.getTarget();
            if (HtmlObjectData.isObject(target)) {
                relevant = "data".equals(name) || "type".equals(name) || "typemustmatch".equals(name)
                        || "classid".equals(name) || "name".equals(name);
            } else if (isFrameElement(target)) {
                if ("src".equals(name)) {
                    FrameContext frame = contextOf((Element) target);
                    if (frame != null) frame.sourceAssigned();
                }
                relevant = "src".equals(name) || "srcdoc".equals(name) || "name".equals(name) || "sandbox".equals(name);
            } else {
                relevant = sawObjects;
            }
        } else if (sawObjects && record.getType() == MutationRecord.CHARACTER_DATA) {
            requestScan();
        }
        if (relevant) {
            // 스크립트가 프레임을 넣거나 빼면(문서 스레드) 그 자리에서 문맥을 맞춘다. 그래야 appendChild 직후에 contentWindow 가 있고 removeChild 직후에
            // 없어진다(문서의 프레임 요소가 삽입되면 브라우징 문맥이 곧바로 만들어지는 규격의 순서). 그 밖의 경우는 문서 큐에서 맞춘다.
            if (activated && record.getType() == MutationRecord.CHILD_LIST && tree.session.isDocumentThread()) {
                scan(true);
            } else {
                requestScan();
            }
        }
    }

    /**
     * Tells whether a node is an <code>iframe</code> or <code>frame</code> element.
     * <p>
     * 노드가 <code>iframe</code> 또는 <code>frame</code> 요소인지 알려 준다.
     *
     * @param node the node / 노드
     * @return true for a frame element / 프레임 요소이면 true
     */
    private static boolean isFrameElement(Node node) {
        if (!(node instanceof Element)) {
            return false;
        }
        String name = ((Element) node).getLocalName();
        return "iframe".equals(name) || "frame".equals(name);
    }

    /**
     * Tells whether one of the nodes is a frame element or contains one.
     * <p>
     * 노드 중 하나가 프레임 요소이거나 프레임 요소를 포함하는지 알려 준다.
     *
     * @param nodes the nodes / 노드
     * @return true if a frame element is involved / 프레임 요소가 관련되면 true
     */
    private static boolean containsFrame(List<Node> nodes) {
        // 추가되거나 제거된 노드와 그 자손에서 프레임 요소를 찾는다.
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            if (isFrameElement(n) || HtmlObjectData.isObject(n)) {
                return true;
            }
            if (n instanceof Element && (((Element) n).getElementsByTagName("iframe").toList().size() > 0
                    || ((Element) n).getElementsByTagName("frame").toList().size() > 0
                    || ((Element) n).getElementsByTagName("object").toList().size() > 0)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Queues a scan on the document queue (after the page was confirmed).
     * <p>
     * 검사를 문서 큐에 올린다(페이지가 확정된 뒤).
     */
    private void requestScan() {
        if (!activated || closed) {
            return;
        }
        if (scanQueued.compareAndSet(false, true) && !tree.session.submitDocumentTask(this)) {
            scanQueued.set(false);
        }
    }

    /** Queues a scan after an object request publishes its result. / object 요청이 결과를 게시한 뒤 검사를 예약한다. */
    void objectResponseReady() {
        requestScan();
    }

    /** Rechecks object eligibility after stylesheet or viewport changes. / 스타일시트나 뷰포트가 바뀐 뒤 object 표시 가능 여부를 다시 검사한다. */
    void stylesChanged() {
        if (sawObjects) {
            requestScan();
        }
    }

    /**
     * Runs the queued scan.
     * <p>
     * 예약된 검사를 실행한다.
     */
    public void run() {
        scanQueued.set(false);
        if (!closed) {
            scan(false);
        }
    }

    /**
     * Allows contexts once the page was confirmed and creates those of the frame elements that are already in the document.
     * <p>
     * 페이지가 확정되면 문맥을 만들 수 있게 하고 이미 문서에 있는 프레임 요소의 문맥을 만든다.
     *
     * @param top the confirmed snapshot of the top-level document / 확정된 최상위 문서의 스냅샷
     */
    void activate(PageSnapshot top) {
        topSnapshot = top;
        activated = true;
        // 확정 전에 생긴 프레임 요소가 있으면 문서 큐에서 문맥을 만든다.
        if (sawFrames) {
            requestScan();
        }
    }

    /**
     * Makes the contexts match the frame elements that are connected to the document: a context is created for a new element, discarded
     * for a removed one, and an existing one processes changed attributes. Call it on the document queue.
     * <p>
     * 문서에 연결된 프레임 요소와 문맥을 맞춘다: 새 요소에는 문맥을 만들고, 제거된 요소의 문맥은 버리고, 기존 문맥은 바뀐 속성을 처리한다. 문서 큐에서 부른다.
     *
     * @param inline true when called from inside the DOM change that caused it (a script is running): documents that would be parsed now
     *               (<code>srcdoc</code>) are built after the script returns / 그것을 일으킨 DOM 변경 안에서 부르면(스크립트 실행 중) true. 지금 파싱해야 할
     *               문서(<code>srcdoc</code>)는 스크립트가 돌아온 뒤에 만든다
     */
    private void scan(boolean inline) {
        Map<Element, PageResources.ObjectDocument> objects = new IdentityHashMap<Element, PageResources.ObjectDocument>();
        List<ObjectLoadEvents.Result> completed = new ArrayList<ObjectLoadEvents.Result>();
        List<Element> elements = frameElements(objects, completed);
        Map<Element, Boolean> selected = new IdentityHashMap<Element, Boolean>();
        // 현재 탐색 목록을 요소 동일성으로 조회할 수 있게 한다.
        for (int i = 0; i < elements.size(); i++) {
            selected.put(elements.get(i), Boolean.TRUE);
        }
        List<FrameContext> gone = new ArrayList<FrameContext>();
        List<FrameContext> created = new ArrayList<FrameContext>();
        List<FrameContext> kept = new ArrayList<FrameContext>();
        synchronized (this) {
            if (closed) {
                return;
            }
            // 문서에서 사라진 요소의 문맥을 찾는다.
            for (int i = 0; i < contexts.size(); i++) {
                FrameContext c = contexts.get(i);
                if (!selected.containsKey(c.element)) {
                    gone.add(c);
                } else {
                    kept.add(c);
                }
            }
            // 사라진 요소의 문맥은 목록에서 뺀다.
            for (int i = 0; i < gone.size(); i++) {
                contexts.remove(gone.get(i));
                byElement.remove(gone.get(i).element);
            }
            contexts.clear();
            // 새 문맥 및 기존 문맥을 문서 순서로 보관한다.
            for (int i = 0; i < elements.size(); i++) {
                Element e = elements.get(i);
                FrameContext c = byElement.get(e);
                if (c == null && tree.reserve()) {
                    c = new FrameContext(this, e);
                    byElement.put(e, c);
                    created.add(c);
                }
                if (c != null) {
                    contexts.add(c);
                }
            }
        }
        objectEvents.update(completed);
        // 잠금 밖에서 문맥의 로드를 시작하거나 정리한다(스크립트와 이벤트가 실행될 수 있다).
        for (int i = 0; i < gone.size(); i++) {
            gone.get(i).destroy();
        }
        // 기존 문맥은 바뀐 속성을 다시 처리한다.
        for (int i = 0; i < kept.size(); i++) {
            FrameContext c = kept.get(i);
            c.attributesChanged();
            if (objects.containsKey(c.element)) {
                c.showObject(objects.get(c.element), inline);
            }
        }
        // 새 문맥은 로드를 시작한다.
        for (int i = 0; i < created.size(); i++) {
            FrameContext c = created.get(i);
            if (objects.containsKey(c.element)) {
                c.showObject(objects.get(c.element), inline);
            } else {
                c.start(inline);
            }
        }
        framesChanged();
        presentation.frameStateChanged(includesObject(created) || includesObject(gone));
    }

    /**
     * Tells the scripts of the document that its frames changed (created, discarded, renamed), so that <code>window[0]</code>,
     * <code>window[name]</code> and <code>length</code> follow.
     * <p>
     * 문서의 스크립트에 프레임이 바뀌었음(생성, 폐기, 이름 변경)을 알려 <code>window[0]</code>, <code>window[name]</code>, <code>length</code> 가
     * 따라가게 한다.
     */
    void framesChanged() {
        PageRuntime r = runtime;
        if (r != null && r.scripts() != null && !closed) {
            r.scripts().framesChanged();
        }
    }

    /**
     * Collects the frame elements that are part of the document.
     * <p>
     * 문서의 일부인 프레임 요소를 모은다.
     *
     * @param objects receives object document sources / object 문서 원문을 받을 맵
     * @param completed receives object bitmap and failure results / object의 비트맵과 실패 결과를 받을 목록
     * @return frame elements in document order / 문서 순서대로 프레임 요소
     */
    private List<Element> frameElements(Map<Element, PageResources.ObjectDocument> objects, List<ObjectLoadEvents.Result> completed) {
        List<Element> out = new ArrayList<Element>();
        PageResources resources = presentation.objectResources();
        List<String> ancestors = ancestorUrls();
        List<Origin> origins = null;
        StyleResolver styles = null;
        boolean skipChildren = false;
        // 트리 순서대로 선택해 외부 콘텐츠가 차지한 object의 대체 하위 트리를 건너뛴다.
        for (Node cursor = document.getFirstChild(); cursor != null; cursor = nextNode(cursor, skipChildren)) {
            skipChildren = false;
            if (HtmlObjectData.isObject(cursor)) {
                sawObjects = true;
                Element element = (Element) cursor;
                String url = HtmlObjectData.address(element);
                if (url == null || FrameUrls.isLoop(url, ancestors)) {
                    continue;
                }
                if (styles == null) {
                    styles = presentation.styleResolver(owner == null ? tree.view.viewportWidth() : owner.viewportWidth(),
                            owner == null ? tree.view.viewportHeight() : owner.viewportHeight());
                }
                if (!isObjectEligible(element, styles)) {
                    continue;
                }
                String type = element.getAttribute("type");
                boolean match = element.hasAttribute("typemustmatch");
                ImageResource image = resources.getObjectImage(element, url, type, match);
                PageResources.ObjectDocument source = resources.getObjectDocument(element, url, type, match);
                if (source != null && origins == null) {
                    origins = ancestorOrigins();
                }
                // 같은 응답이 비트맵 대신 문서로 선택될 때에만 최종 응답의 삽입 정책을 적용한다.
                if (source != null && depth() < FrameLimits.MAX_DEPTH && !FrameUrls.isLoop(source.source.getUrl(), ancestors)
                        && objectResponsePermitted(element, source, origins)) {
                    objects.put(element, source);
                    out.add(element);
                    skipChildren = true;
                } else {
                    ImageResource.State state = image.getState();
                    // 문서를 선택하지 않은 완료 결과는 프레임과 별도로 요소에 통지한다.
                    if (state != ImageResource.State.PENDING) {
                        completed.add(new ObjectLoadEvents.Result(element, url, type, match, state == ImageResource.State.LOADED));
                    }
                    skipChildren = state != ImageResource.State.FAILED;
                }
            } else if (isFrameElement(cursor)) {
                out.add((Element) cursor);
            }
        }
        return out;
    }

    /** Checks the object response against all active ancestors and reports once per element and response.
     * object 응답을 활성 조상 전체와 대조하고 요소와 응답의 조합마다 한 번 보고한다.
     * @param element embedding object element / 삽입하는 object 요소
     * @param response document response stored by the resource loader / 리소스 로더가 보관한 문서 응답
     * @param ancestors active ancestors / 활성 조상
     * @return true if the response may be displayed / 응답을 표시할 수 있으면 true */
    private boolean objectResponsePermitted(Element element, PageResources.ObjectDocument response, List<Origin> ancestors) {
        String address = response.source.getUrl();
        Origin origin = FrameUrls.ABOUT_BLANK.equals(address) ? Origin.of(document.getOriginUrl()) : Origin.of(address);
        ContentSecurityPolicy policy = ContentSecurityPolicy.withHostPolicy(null, presentation.hostContentSecurityPolicy, address,
                effectiveFlags().allowsSameOrigin() ? origin : Origin.opaque());
        // 거부된 object 문서의 컨텍스트를 만들기 전에 작성자의 대체 콘텐츠가 선택되게 한다.
        if (policy != null && !policy.checkFrameAncestors(ancestors, address, null)) {
            return false;
        }
        boolean first;
        synchronized (this) {
            // 레이아웃에 따라 스캔이 반복되어도 동일 응답의 위반은 중복 전송하지 않는다.
            first = !closed && reportedObjects.put(element, response) != response;
        }
        if (first) {
            return response.embeddingPolicy.check(ancestors, tree.view.embeddingCspReports(response.source.getStatusCode(), tree.session.requestUserAgent()));
        }
        return response.embeddingPolicy.permits(ancestors);
    }

    /** Checks whether an object can display external content in its surrounding tree.
     * object가 현재 트리에서 외부 콘텐츠를 표시할 수 있는지 확인한다.
     * @param element the object / object 요소
     * @param styles current computed styles / 현재 계산 스타일
     * @return true if the object is eligible / 외부 콘텐츠 표시가 가능하면 true */
    private static boolean isObjectEligible(Element element, StyleResolver styles) {
        if (styles == null) {
            return false;
        }
        // 요소 및 조상에서 배치를 막는 display 값과 미디어 요소를 찾는다.
        for (Element e = element; e != null; e = e.getParentElement()) {
            String name = e.getLocalName();
            if ("none".equals(styles.getComputedStyle(e).display()) || e != element && ("audio".equals(name) || "video".equals(name))) {
                return false;
            }
        }
        return !"contents".equals(styles.getComputedStyle(element).display());
    }

    /** Advances through the DOM without walking a selected object's fallback children.
     * 외부 콘텐츠가 선택된 object의 대체 자식을 건너뛰어 DOM을 순회한다.
     * @param node current node / 현재 노드
     * @param skipChildren true to skip the subtree / 하위 트리를 건너뛰면 true
     * @return next node or null / 다음 노드 또는 null */
    private static Node nextNode(Node node, boolean skipChildren) {
        if (!skipChildren && node.getFirstChild() != null) {
            return node.getFirstChild();
        }
        // 현재 노드 뒤에 형제가 없으면 형제가 있는 조상까지 올라간다.
        while (node != null && node.getNextSibling() == null) {
            node = node.getParentNode();
        }
        return node == null ? null : node.getNextSibling();
    }

    /** Tests if a retired list includes an object, whose layout must be recomputed.
     * 배치를 다시 계산해야 하는 object가 폐기 목록에 있는지 확인한다.
     * @param frames retired contexts / 폐기할 문맥
     * @return true if an object context was removed / object 문맥이 제거됐으면 true */
    private static boolean includesObject(List<FrameContext> frames) {
        // 레이아웃 형태가 바뀌는 object 문맥을 찾는다.
        for (int i = 0; i < frames.size(); i++) {
            if (HtmlObjectData.isObject(frames.get(i).element)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the picture of the frame of an element for the renderer.
     * <p>
     * 렌더러를 위해 요소의 프레임 그림을 반환한다.
     *
     * @param frameElement the iframe or frame element / iframe 또는 frame 요소
     * @param width        the width of the content box / 콘텐츠 상자의 너비
     * @param height       the height of the content box / 콘텐츠 상자의 높이
     * @return the picture or null if the element has no context / 그림. 요소에 문맥이 없으면 null
     */
    public FramePicture getFrame(Element frameElement, double width, double height) {
        FrameContext context = contextOf(frameElement);
        return context == null ? null : context.picture(width, height, true);
    }

    /** Renders a frame for printing without updating the live viewport. / 화면 뷰포트를 갱신하지 않고 인쇄용 프레임을 그린다.
     * @param element the frame element / 프레임 요소
     * @param width content box width / 콘텐츠 상자 너비
     * @param height content box height / 콘텐츠 상자 높이
     * @return preview or null / 미리보기 또는 null */
    FramePicture getFrameForPrint(Element element, double width, double height) {
        FrameContext context = contextOf(element);
        return context == null ? null : context.picture(width, height, false);
    }

    /**
     * Returns the context of a frame element.
     * <p>
     * 프레임 요소의 문맥을 반환한다.
     *
     * @param element the element / 요소
     * @return the context or null / 문맥 또는 null
     */
    synchronized FrameContext contextOf(Element element) {
        return element == null ? null : byElement.get(element);
    }

    /**
     * Returns a copy of the contexts in tree order.
     * <p>
     * 트리 순서의 문맥 복사본을 반환한다.
     *
     * @return the contexts / 문맥
     */
    synchronized List<FrameContext> contexts() {
        return new ArrayList<FrameContext>(contexts);
    }

    /**
     * Finds the page document that belongs to a DOM document among the frames of this set, at any depth.
     * <p>
     * 이 집합의 프레임(어느 깊이든)에서 DOM 문서에 속한 페이지 문서를 찾는다.
     *
     * @param dom the DOM document / DOM 문서
     * @return the page document or null / 페이지 문서 또는 null
     */
    HtmlPageDocument documentFor(Document dom) {
        List<FrameContext> list = contexts();
        // 프레임의 문서와 그 안의 프레임을 깊이 우선으로 찾는다.
        for (int i = 0; i < list.size(); i++) {
            HtmlPageDocument page = list.get(i).page();
            if (page == null) {
                continue;
            }
            if (page.getDocument() == dom) {
                return page;
            }
            FrameSet inner = page.frames();
            HtmlPageDocument found = inner == null ? null : inner.documentFor(dom);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * Finds the frame that a DOM document is the document of, at any depth below this set.
     * <p>
     * 이 집합 아래(어느 깊이든)에서 DOM 문서가 문서인 프레임을 찾는다.
     *
     * @param dom the DOM document / DOM 문서
     * @return the frame or null / 프레임 또는 null
     */
    FrameContext frameOf(Document dom) {
        List<FrameContext> list = contexts();
        // 프레임과 그 안의 프레임을 깊이 우선으로 찾는다.
        for (int i = 0; i < list.size(); i++) {
            FrameContext c = list.get(i);
            HtmlPageDocument page = c.page();
            if (page == null) {
                continue;
            }
            if (page.getDocument() == dom) {
                return c;
            }
            FrameSet inner = page.frames();
            FrameContext found = inner == null ? null : inner.frameOf(dom);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * Tells whether frames of this document are still loading or about to be created, so that the page must not report that it finished.
     * <p>
     * 이 문서의 프레임이 아직 로딩 중이거나 곧 만들어질 것인지 알려 준다. 그러면 페이지는 끝났다고 알리면 안 된다.
     *
     * @return true while a frame is pending / 프레임이 대기 중이면 true
     */
    boolean hasPending() {
        if (closed) {
            return false;
        }
        // 확정 전에는 프레임 요소가 보이기만 해도 대기 중이다(문맥은 확정 뒤에 만든다).
        if (!activated) {
            return sawFrames;
        }
        if (scanQueued.get() || objectEvents.hasPending()) {
            return true;
        }
        List<FrameContext> list = contexts();
        // 문맥 중 로딩이 끝나지 않은 것이 있는지 확인한다.
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).isPending()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns how many frames finished and how many exist, for the progress of the page.
     * <p>
     * 페이지의 진행률을 위해 프레임이 몇 개 끝났고 몇 개 있는지 반환한다.
     *
     * @return {finished, started} / {끝난 수, 시작한 수}
     */
    int[] activity() {
        List<FrameContext> list = contexts();
        int finished = 0;
        // 로딩이 끝난 문맥을 센다.
        for (int i = 0; i < list.size(); i++) {
            if (!list.get(i).isPending()) {
                finished++;
            }
        }
        int started = list.size();
        // 아직 문맥을 만들지 못한 프레임 요소가 있으면 하나가 끝나지 않은 것으로 센다.
        if (list.isEmpty() && hasPending()) {
            started = 1;
        }
        return new int[] { finished, started };
    }

    /**
     * Returns the sandboxing flags that frames of this document inherit.
     * <p>
     * 이 문서의 프레임이 물려받는 샌드박스 플래그를 반환한다.
     *
     * @return the flags / 플래그
     */
    SandboxFlags effectiveFlags() {
        return owner == null ? SandboxFlags.NONE : owner.flags();
    }

    /** The frame whose document has the keyboard focus (kept in the frame set of the top-level document), or null for the top-level document. / 문서가 키보드 포커스를 가진 프레임(최상위 문서의 프레임 집합에 둔다). 최상위 문서이면 null. */
    private volatile FrameContext focusedFrame;

    /**
     * Records which frame has the keyboard focus after a click: key events go to its document until a click lands elsewhere.
     * <p>
     * 클릭 뒤에 어느 프레임이 키보드 포커스를 갖는지 기록한다: 다른 곳을 클릭하기 전까지 키 이벤트는 그 프레임의 문서로 간다.
     *
     * @param frame the frame, or null for the top-level document / 프레임. 최상위 문서이면 null
     */
    void setFocusedFrame(FrameContext frame) {
        rootSet().focusedFrame = frame;
    }

    /**
     * Returns the frame whose document has the keyboard focus.
     * <p>
     * 문서가 키보드 포커스를 가진 프레임을 반환한다.
     *
     * @return the frame or null for the top-level document / 프레임. 최상위 문서이면 null
     */
    FrameContext focusedFrame() {
        FrameContext f = rootSet().focusedFrame;
        return f != null && !f.isDestroyed() ? f : null;
    }

    /**
     * Returns the frame set of the top-level document of the page, where names of browsing contexts are looked up.
     * <p>
     * 페이지의 최상위 문서의 프레임 집합을 반환한다. 브라우징 문맥의 이름은 여기서부터 찾는다.
     *
     * @return the root set / 루트 집합
     */
    FrameSet rootSet() {
        FrameSet top = tree.top;
        return top == null ? this : top;
    }

    /**
     * Returns the nesting level of the document of this set: 0 for the top-level document.
     * <p>
     * 이 집합의 문서의 중첩 단계를 반환한다. 최상위 문서는 0.
     *
     * @return the level / 단계
     */
    int depth() {
        return owner == null ? 0 : owner.depth;
    }

    /**
     * Returns the addresses of the documents of this set and of all its ancestors, nearest first (the documents that a frame of this set must
     * not load again).
     * <p>
     * 이 집합의 문서와 모든 조상 문서의 주소를 가까운 것부터 반환한다(이 집합의 프레임이 다시 로드하면 안 되는 문서).
     *
     * @return the addresses / 주소
     */
    List<String> ancestorUrls() {
        List<String> out = new ArrayList<String>();
        FrameSet s = this;
        // 이 문서에서 최상위 문서까지 올라가며 주소를 모은다.
        while (s != null) {
            out.add(s.document.getUrl());
            s = s.owner == null ? null : s.owner.owner;
        }
        return out;
    }

    /** Captures active container origins, including inherited and sandboxed origins.
     * 상속·샌드박스 오리진을 포함한 활성 컨테이너 오리진을 복사한다.
     * @return origins from the parent document to the top-level document / 부모 문서부터 최상위 문서까지의 오리진 */
    List<Origin> ancestorOrigins() {
        List<Origin> result = new ArrayList<Origin>();
        // 문서 주소 대신 실제 오리진을 사용하여 샌드박스와 상속을 반영한다.
        for (FrameSet set = this; set != null; set = set.owner == null ? null : set.owner.owner) {
            result.add(Origin.of(set.document.getOriginUrl()));
        }
        return result;
    }

    /**
     * Returns the address of the network document that this set belongs to: the address of its document, or the one of the nearest ancestor
     * when the document is <code>about:blank</code> or <code>about:srcdoc</code>. The navigation policy of frames uses it.
     * <p>
     * 이 집합이 속한 네트워크 문서의 주소를 반환한다: 문서의 주소, 문서가 <code>about:blank</code> 나 <code>about:srcdoc</code> 이면 가장 가까운 조상의
     * 주소. 프레임의 이동 정책이 쓴다.
     *
     * @return the address / 주소
     */
    String sourceUrl() {
        String u = document.getUrl();
        if (u != null && !u.startsWith("about:") || owner == null) {
            return u;
        }
        return owner.owner.sourceUrl();
    }

    /**
     * Returns the snapshot of the top-level page that the scripts of frames are validated against.
     * <p>
     * 프레임의 스크립트를 검증하는 기준인 최상위 페이지의 스냅샷을 반환한다.
     *
     * @return the snapshot or null before confirmation / 스냅샷. 확정 전이면 null
     */
    PageSnapshot topSnapshot() {
        return topSnapshot;
    }

    /**
     * Discards all contexts: requests are cancelled, scripts and presentations are released, nested frames are closed. Safe from any thread
     * and repeatable.
     * <p>
     * 모든 문맥을 버린다: 요청을 취소하고 스크립트와 표현 상태를 해제하며 중첩된 프레임을 닫는다. 어느 스레드에서나 안전하며 반복해도 된다.
     */
    void close() {
        if (closed) {
            return;
        }
        closed = true;
        List<FrameContext> copy;
        synchronized (this) {
            copy = new ArrayList<FrameContext>(contexts);
            contexts.clear();
            byElement.clear();
            reportedObjects.clear();
        }
        // 문맥을 하나씩 버린다.
        for (int i = 0; i < copy.size(); i++) {
            copy.get(i).destroy();
        }
    }

    /**
     * Tells whether the set was closed.
     * <p>
     * 집합이 닫혔는지 알려 준다.
     *
     * @return true if closed / 닫혔으면 true
     */
    boolean isClosed() {
        return closed;
    }
}
