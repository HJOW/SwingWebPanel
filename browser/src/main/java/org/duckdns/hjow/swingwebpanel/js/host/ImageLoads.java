package org.duckdns.hjow.swingwebpanel.js.host;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import org.duckdns.hjow.swingwebpanel.css.media.MediaEnvironment;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.MutationRecord;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlInputElement;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs;
import org.duckdns.hjow.swingwebpanel.render.ImageLookup;
import org.duckdns.hjow.swingwebpanel.render.ImageSelection;

/**
 * The image loading of img elements and image submit buttons (plan items P18-05, P15-04-b-2, P35-01): it chooses the source of an image
 * ({@link ImageSelection}: <code>src</code>, <code>srcset</code>, <code>sizes</code>, <code>picture</code>), asks the component to load it
 * through the {@link ImageRequestSource}, and when the load ended it tells the owner of the DOM, which fires the <code>load</code> or
 * <code>error</code> event at the element and updates <code>complete</code>, <code>naturalWidth</code>, <code>naturalHeight</code> and
 * <code>currentSrc</code>. While the document is still loading, every started image delays the window <code>load</code> event until its own
 * event fired, whether it succeeded or failed. The results are queued on the {@link ScriptLoads} of the page, so they reach the DOM owner
 * at the same safe points as the async scripts: between parser steps, while the owner waits, or as tasks of the document queue. Every method
 * except the callback of the request runs on the thread that owns the DOM of the page. The class never touches pixels; the renderer paints from
 * the same cached image.
 * <p>
 * 한 페이지의 img 요소와 이미지 제출 버튼 로딩(계획 P18-05, P15-04-b-2, P35-01): 이미지의 소스를 고르고({@link ImageSelection}: <code>src</code>,
 * <code>srcset</code>, <code>sizes</code>, <code>picture</code>), {@link ImageRequestSource} 로 컴포넌트에 로드를 요청하며, 로드가 끝나면 DOM
 * 소유자에게 알려 요소에 <code>load</code> 또는 <code>error</code> 이벤트를 보내고 <code>complete</code>, <code>naturalWidth</code>,
 * <code>naturalHeight</code>, <code>currentSrc</code> 를 갱신한다. 문서를 로딩하는 동안에는 시작한 이미지마다 성공이든 실패든 자신의 이벤트가
 * 발생할 때까지 window <code>load</code> 이벤트를 늦춘다. 결과는 페이지의 {@link ScriptLoads} 에 줄 세워지므로 async 스크립트와 같은 안전한 지점
 * (파서 단계 사이, 소유자가 기다리는 동안, 문서 큐의 작업)에서 DOM 소유자에게 전달된다. 요청의 콜백을 뺀 모든 메서드는 페이지의 DOM 을 소유한
 * 스레드에서 실행된다. 이 클래스는 픽셀을 다루지 않으며 렌더러가 같은 캐시된 이미지로 그린다.
 */
final class ImageLoads {

    /**
     * The result of one image request, handed to the owner of the DOM.
     * <p>
     * DOM 소유자에게 전달하는 이미지 요청 하나의 결과.
     */
    static final class Task {
        /** The element whose image was requested. / 이미지를 요청한 요소. */
        final Element image;
        /** The request number of the element; an older result is ignored. / 요소의 요청 번호. 오래된 결과는 무시한다. */
        final int version;
        /** The natural width in px, set before the result is queued. / 자연 너비(px). 결과를 줄 세우기 전에 정한다. */
        int width;
        /** The natural height in px, set before the result is queued. / 자연 높이(px). 결과를 줄 세우기 전에 정한다. */
        int height;
        /** The failure or null, set before the result is queued. / 실패 원인 또는 null. 결과를 줄 세우기 전에 정한다. */
        String error;
        /** The responsive replacement, or null for an ordinary image load. / 반응형 대체 후보. 일반 요청이면 null. */
        ImageSelection.Choice candidate;
        /** Publishes the loaded candidate to the renderer. / 로드한 후보를 렌더러에 게시하는 작업. */
        Runnable publish;

        /**
         * Creates a task.
         * <p>
         * 작업을 만든다.
         *
         * @param image   the element / 요소
         * @param version the request number / 요청 번호
         */
        Task(Element image, int version) {
            this.image = image;
            this.version = version;
        }
    }

    /**
     * The loading state of one image element.
     * <p>
     * 이미지 요소 하나의 로딩 상태.
     */
    private static final class State {
        /** The absolute URL that is being or was requested, or null. / 요청 중이거나 요청한 절대 URL. 없으면 null. */
        String requested;
        /** The CORS mode of the last request (anonymous or use-credentials), null without a crossorigin attribute. / 마지막 요청의 CORS 모드(anonymous 또는 use-credentials). crossorigin 속성이 없으면 null. */
        String cors;
        /** The absolute URL of the current source, empty if none. / 현재 소스의 절대 URL. 없으면 빈 문자열. */
        String currentSrc = "";
        /** The density of the chosen candidate. / 선택된 후보의 밀도. */
        double density = 1;
        /** The number of the last request. / 마지막 요청의 번호. */
        int version;
        /** True while a request is out and its result was not delivered. / 요청이 나가 있고 결과가 아직 전달되지 않았으면 true. */
        boolean pending;
        /** True when the current request ended (or no request is needed). / 현재 요청이 끝났거나 요청이 필요 없으면 true. */
        boolean complete = true;
        /** True if the last request failed. / 마지막 요청이 실패했으면 true. */
        boolean broken;
        /** The last decoded width in image pixels. / 마지막으로 디코딩한 이미지 픽셀 너비. */
        int pixelWidth;
        /** The last decoded height in image pixels. / 마지막으로 디코딩한 이미지 픽셀 높이. */
        int pixelHeight;
        /** True while this image delays the window load event. / 이 이미지가 window load 이벤트를 늦추고 있으면 true. */
        boolean delaying;
        /** A viewport candidate can load while the current image stays available. / 현재 이미지를 유지하는 동안 로드하는 뷰포트 후보. */
        Task replacement;
        /** True if another viewport change happened during an image request. / 요청 도중 뷰포트가 다시 바뀌었으면 true. */
        boolean viewportChanged;
    }

    /**
     * The page that owns the images.
     * <p>
     * 이미지를 소유하는 페이지.
     */
    private final PageScripts page;

    /**
     * The result queue of the page (shared with the async scripts).
     * <p>
     * 페이지의 결과 줄(async 스크립트와 공유한다).
     */
    private final ScriptLoads loads;

    /**
     * The states by element; elements that are no longer referenced disappear.
     * <p>
     * 요소별 상태. 더 이상 참조되지 않는 요소는 사라진다.
     */
    private final Map<Element, State> states = new WeakHashMap<Element, State>();

    /** Images needing selection after the current picture edits. / 현재 picture 변경이 끝나면 후보를 고를 이미지. */
    private final Set<Element> pictureUpdates = new LinkedHashSet<Element>();

    /**
     * The number of images that delay the load event.
     * <p>
     * load 이벤트를 늦추는 이미지의 수.
     */
    private int delaying;

    /**
     * Creates the image loads of a page.
     * <p>
     * 페이지의 이미지 로딩을 만든다.
     *
     * @param page  the page / 페이지
     * @param loads the result queue of the page / 페이지의 결과 줄
     */
    ImageLoads(PageScripts page, ScriptLoads loads) {
        this.page = page;
        this.loads = loads;
    }

    /**
     * Tells whether an image still delays the load event.
     * <p>
     * 이미지가 아직 load 이벤트를 늦추고 있는지 알려 준다.
     *
     * @return true if one does / 늦추는 것이 있으면 true
     */
    boolean isDelayingLoad() {
        return delaying > 0;
    }

    /**
     * Reacts to a change of the document: inserted <code>img</code> elements and <code>source</code> elements of a <code>picture</code> start
     * their load. Relevant attribute changes and changes to the source siblings in a <code>picture</code> select a new source.
     * <p>
     * 문서의 변경에 반응한다: 삽입된 <code>img</code> 요소와 <code>picture</code> 의 <code>source</code> 요소는 로드를 시작하고,
     * 관련 속성과 <code>picture</code> 안의 소스 형제가 바뀌면 새 소스를 고른다.
     *
     * @param record    the change / 변경
     * @param connected whether the target is in the document / 대상이 문서에 있는지 여부
     */
    void mutated(MutationRecord record, boolean connected) {
        if (record.getType() == MutationRecord.ATTRIBUTES && record.getTarget() instanceof Element) {
            Element element = (Element) record.getTarget();
            String name = record.getAttributeName();
            // 파서는 삽입 뒤 완성된 시작 태그로 이미지를 고른다. 스크립트로 만든 분리 이미지는 바로 처리한다.
            if (name == null || element.hasPartialInitialAttributes()) {
                return;
            }
            String lower = name.toLowerCase();
            // 이미지 소스(또는 가져오는 방식인 crossorigin)를 정하는 속성이 바뀐 경우만 다시 고른다.
            if ("src".equals(lower) || "srcset".equals(lower) || "sizes".equals(lower) || "media".equals(lower) || "type".equals(lower) || "crossorigin".equals(lower)) {
                changed(element);
            }
        } else if (record.getType() == MutationRecord.CHILD_LIST) {
            boolean picture = isHtmlTag(record.getTarget(), "picture");
            if (picture) {
                // 제거한 source 뒤의 이미지와 picture에서 분리한 img만 다시 선택한다.
                for (Node removed : record.getRemovedNodes()) {
                    if (isHtmlTag(removed, "source")) {
                        updateFollowingImages(record.getNextSibling());
                    } else if (isHtmlTag(removed, "img")) {
                        queuePictureUpdate((Element) removed);
                    }
                }
            }
            if (!connected && !picture) {
                return;
            }
            // 삽입된 하위 트리마다 img 와 picture 의 source 를 찾아 소스를 고른다.
            for (Node root : record.getAddedNodes()) {
                if (picture && isHtmlTag(root, "source")) {
                    updateFollowingImages(root.getNextSibling());
                    continue;
                }
                // 삽입된 하위 트리의 노드를 문서 순서로 훑으며 요소마다 소스를 고른다.
                for (Node n = root; n != null; n = Node.nextInTree(n, root)) {
                    if (n instanceof Element) {
                        changed((Element) n);
                    }
                }
            }
        }
    }

    /**
     * Starts the load for an element that was inserted or changed: an <code>img</code> element itself, or the <code>img</code> children of
     * the <code>picture</code> that a <code>source</code> element belongs to.
     * <p>
     * 삽입되거나 바뀐 요소의 로드를 시작한다: <code>img</code> 요소 자신, 또는 <code>source</code> 요소가 속한 <code>picture</code> 의
     * <code>img</code> 자식들.
     *
     * @param e the element / 요소
     */
    private void changed(Element e) {
        if (!Namespaces.HTML.equals(e.getNamespaceURI()) || e.getLocalName() == null) {
            return;
        }
        String tag = e.getLocalName().toLowerCase();
        if ("img".equals(tag) || ImageSelection.isSubmitImage(e)) {
            track(e);
        } else if (e instanceof HtmlInputElement) {
            // type을 바꾼 컨트롤의 예전 그림 요청은 load 이벤트를 지연시키지 않는다.
            State state = states.get(e);
            if (state != null) {
                noSource(e, state);
            }
        } else if ("source".equals(tag) && isHtmlTag(e.getParentNode(), "picture")) {
            updateFollowingImages(e.getNextSibling());
        }
    }

    /** Schedules images after the changed source. / 변경한 source 뒤의 이미지 선택을 예약한다.
     * @param first first sibling that can be affected / 영향받을 수 있는 첫 형제 */
    private void updateFollowingImages(Node first) {
        // source를 후보로 선택할 수 있는 뒤쪽 img 형제의 상태만 변경한다.
        for (Node node = first; node != null; node = node.getNextSibling()) {
            if (isHtmlTag(node, "img")) {
                queuePictureUpdate((Element) node);
            }
        }
    }

    /** Checks an element's HTML local name. / 요소의 HTML 로컬 이름을 확인한다.
     * @param node the node to check / 확인할 노드
     * @param name the HTML local name / HTML 로컬 이름
     * @return true for the given HTML element / 지정한 HTML 요소이면 true */
    private static boolean isHtmlTag(Node node, String name) {
        return node instanceof Element && Namespaces.HTML.equals(((Element) node).getNamespaceURI())
                && name.equals(((Element) node).getLocalName());
    }

    /** Schedules one selection for each affected image after the current script. / 현재 스크립트가 끝나면 영향받은 이미지마다 한 번씩 후보를 고른다.
     * @param image the affected image / 영향받은 이미지 */
    private void queuePictureUpdate(Element image) {
        boolean needsJob = pictureUpdates.isEmpty();
        pictureUpdates.add(image);
        if (needsJob) {
            PromiseJobs.enqueue(page.getRealm(), new Runnable() {
                /** Applies the final source selection. / 최종 소스 선택을 적용한다. */
                public void run() {
                    List<Element> pending = new ArrayList<Element>(pictureUpdates);
                    pictureUpdates.clear();
                    // 한 작업에서 같은 picture를 여러 번 바꿔도 최종 소스만 요청한다.
                    for (Element affected : pending) {
                        track(affected);
                    }
                }
            });
        }
    }

    /**
     * Chooses the source of an image element and loads it unless the same URL is already loading or loaded.
     * <p>
     * 이미지 요소의 소스를 고르고, 같은 URL 을 이미 로딩 중이거나 로드했으면 아니면 로드한다.
     *
     * @param img the element / 요소
     */
    void track(Element img) {
        if (page.isDisposedPage()) {
            return;
        }
        State s = states.get(img);
        if (s == null) {
            s = new State();
            states.put(img, s);
        }
        s.replacement = null;
        s.viewportChanged = false;
        ImageSelection.Choice choice = select(img);
        if (choice == null) {
            noSource(img, s);
            return;
        }
        String url = choice.getUrl();
        ImageRequestSource source = page.getEnvironment().getImageRequestSource();
        publishChoice(img, isResponsive(img) ? choice : null, source);
        // 같은 URL 이 이미 요청되었으면(로딩 중이거나 끝남) 다시 요청하지 않는다. 밀도만 갱신한다.
        String cors = ImageLookup.corsMode(img);
        if (url.equals(s.requested) && !s.broken && (cors == null ? s.cors == null : cors.equals(s.cors))) {
            s.density = choice.getDensity();
            return;
        }
        s.version++;
        s.requested = url;
        s.cors = cors;
        s.currentSrc = url;
        s.density = choice.getDensity();
        s.pending = source != null;
        s.complete = false;
        s.broken = false;
        s.pixelWidth = 0;
        s.pixelHeight = 0;
        if (source == null) {
            // 이미지 서비스가 없는 호스트는 로드하지 않는다(완료되지 않은 채로 남는다).
            return;
        }
        // 문서를 로딩하는 동안 시작한 이미지는 자신의 이벤트가 발생할 때까지 load 이벤트를 늦춘다.
        if (!page.isLoadFired() && !s.delaying) {
            s.delaying = true;
            delaying++;
        }
        final Task task = new Task(img, s.version);
        final ScriptLoads.Load load = loads.beginExternal(task);
        ImageRequestSource.Callback callback = new ImageRequestSource.Callback() {
                /**
                 * Records the result and queues it for the owner of the DOM (may run on any thread).
                 * <p>
                 * 결과를 기록하고 DOM 소유자에게 줄 세운다(어느 스레드에서나 실행될 수 있다).
                 *
                 * @param width  the natural width / 자연 너비
                 * @param height the natural height / 자연 높이
                 * @param error  the failure or null / 실패 원인 또는 null
                 */
                public void done(int width, int height, String error) {
                    task.width = width;
                    task.height = height;
                    task.error = error;
                    loads.finishExternal(load, null);
                }
        };
        try {
            // crossorigin 속성이 있고 서비스가 CORS 모드를 알면 그 모드로, 아니면 일반 이미지로 요청한다.
            if (source instanceof CorsImageRequestSource.ElementAware) {
                ((CorsImageRequestSource.ElementAware) source).request(img, url, cors, callback);
            } else if (cors != null && source instanceof CorsImageRequestSource) {
                ((CorsImageRequestSource) source).request(url, cors, callback);
            } else {
                source.request(url, callback);
            }
        } catch (RuntimeException e) {
            // 서비스가 요청을 받지 못하면 실패로 끝낸다.
            task.error = String.valueOf(e);
            loads.finishExternal(load, new IOException(task.error));
        }
    }

    /** Selects and resolves a candidate using the viewport of the image's page. / 이미지 페이지의 뷰포트를 사용해 후보를 골라 주소를 해석한다.
     * @param image the image element / 이미지 요소
     * @return the resolved choice, or null / 해석한 선택 또는 null */
    private ImageSelection.Choice select(Element image) {
        HostEnvironment host = page.getEnvironment();
        ImageSelection.Choice choice = ImageSelection.select(image, new MediaEnvironment(host.getViewportWidth(), host.getViewportHeight()));
        return choice == null ? null : new ImageSelection.Choice(ImageLookup.resolve(image, choice.getUrl()), choice.getDensity());
    }

    /** Checks whether an image uses viewport-dependent source selection. / 이미지가 뷰포트에 따른 후보 선택을 쓰는지 확인한다.
     * @param image the image element / 이미지 요소
     * @return true for img with srcset or in picture / srcset이나 picture를 쓰는 img이면 true */
    private static boolean isResponsive(Element image) {
        return isHtmlTag(image, "img") && (image.hasAttribute("srcset") || isHtmlTag(image.getParentNode(), "picture"));
    }

    /** Shares the active choice with the renderer when supported by the host. / 호스트가 지원하면 현재 선택을 렌더러와 공유한다.
     * @param image image element / 이미지 요소
     * @param choice active choice or null / 현재 선택 또는 null
     * @param source the load service / 로드 서비스 */
    private static void publishChoice(Element image, ImageSelection.Choice choice, ImageRequestSource source) {
        if (source instanceof CorsImageRequestSource.Responsive) {
            ((CorsImageRequestSource.Responsive) source).selectChoice(image, choice);
        }
    }

    /** Re-evaluates responsive images after a viewport change. / 뷰포트 변경 뒤 반응형 이미지 후보를 다시 평가한다. */
    void viewportChanged() {
        // 문서에 연결된 반응형 이미지만 현재 뷰포트의 영향을 받는다.
        for (Map.Entry<Element, State> entry : states.entrySet()) {
            Element image = entry.getKey();
            if (image != null && image.isConnected() && isResponsive(image)) {
                updateResponsive(image, entry.getValue());
            }
        }
    }

    /** Starts a replacement while leaving the active request in place. / 현재 요청을 유지하면서 대체 후보 요청을 시작한다.
     * @param image image element / 이미지 요소
     * @param state current state / 현재 상태 */
    private void updateResponsive(final Element image, State state) {
        if (!state.complete || state.replacement != null) {
            // 앞선 요청 중에는 뷰포트가 바뀐 사실을 남기고 결과가 오면 최종 후보를 다시 고른다.
            state.viewportChanged = true;
            return;
        }
        ImageSelection.Choice choice = select(image);
        ImageRequestSource source = page.getEnvironment().getImageRequestSource();
        if (choice == null || source == null || (choice.getUrl().equals(state.requested) && choice.getDensity() == state.density)) {
            return;
        }
        final Task task = new Task(image, state.version);
        task.candidate = choice;
        state.replacement = task;
        final ScriptLoads.Load load = loads.beginExternal(task);
        if (choice.getUrl().equals(state.requested) && !state.broken) {
            // 선택 주소가 같으면 원본 픽셀을 다시 쓰고 새 밀도만 다음 이미지 작업에서 적용한다.
            task.width = state.pixelWidth;
            task.height = state.pixelHeight;
            loads.finishExternal(load, null);
            return;
        }
        final CorsImageRequestSource.Responsive.CandidateCallback callback = new CorsImageRequestSource.Responsive.CandidateCallback() {
            /** Records the candidate without attaching it to the element. / 후보를 요소에 연결하지 않고 결과를 기록한다.
             * @param width decoded width / 디코딩 너비
             * @param height decoded height / 디코딩 높이
             * @param error error or null / 오류 또는 null
             * @param publish completed resource binding or null / 완료한 리소스 연결 또는 null */
            public void done(int width, int height, String error, Runnable publish) {
                task.width = width;
                task.height = height;
                task.error = error;
                task.publish = publish;
                loads.finishExternal(load, null);
            }
        };
        try {
            if (source instanceof CorsImageRequestSource.Responsive) {
                ((CorsImageRequestSource.Responsive) source).requestCandidate(image, choice, state.cors, callback);
            } else {
                ImageRequestSource.Callback result = new ImageRequestSource.Callback() {
                    /** Records a result from a host without a separate renderer binding. / 렌더러 연결이 없는 호스트의 결과를 기록한다.
                     * @param width decoded width / 디코딩 너비
                     * @param height decoded height / 디코딩 높이
                     * @param error error or null / 오류 또는 null */
                    public void done(int width, int height, String error) {
                        callback.done(width, height, error, null);
                    }
                };
                if (state.cors != null && source instanceof CorsImageRequestSource) {
                    ((CorsImageRequestSource) source).request(choice.getUrl(), state.cors, result);
                } else {
                    source.request(choice.getUrl(), result);
                }
            }
        } catch (RuntimeException e) {
            callback.done(0, 0, String.valueOf(e), null);
        }
    }

    /**
     * Handles an element without a usable source: the image is complete and empty; an <code>src</code> attribute that is present but empty
     * is an error.
     * <p>
     * 쓸 수 있는 소스가 없는 요소를 처리한다: 이미지는 완료되고 비어 있다. 속성이 있으나 비어 있는 <code>src</code> 는 오류이다.
     *
     * @param img the element / 요소
     * @param s   its state / 상태
     */
    private void noSource(Element img, State s) {
        if (s.requested != null) {
            ImageRequestSource source = page.getEnvironment().getImageRequestSource();
            if (source instanceof CorsImageRequestSource.ElementAware) {
                ((CorsImageRequestSource.ElementAware) source).clear(img);
            }
        }
        s.version++;
        s.requested = null;
        s.currentSrc = "";
        s.pending = false;
        s.complete = true;
        s.broken = false;
        s.pixelWidth = 0;
        s.pixelHeight = 0;
        if (s.delaying) {
            s.delaying = false;
            delaying--;
        }
        String src = img.getAttribute("src");
        // src 속성이 있는데 비어 있으면 error 이벤트를 올린다(소스를 비운 경우도 포함).
        if (!(img instanceof HtmlInputElement) && src != null && src.trim().length() == 0 && !img.hasAttribute("srcset")) {
            Task task = new Task(img, s.version);
            task.error = "empty src";
            s.pending = true;
            s.complete = false;
            ScriptLoads.Load load = loads.beginExternal(task);
            loads.finishExternal(load, null);
        }
    }

    /**
     * Applies a result that reached the owner of the DOM: updates the state and fires <code>load</code> or <code>error</code>. A result of an
     * older request is dropped. The window load event is released after the element event.
     * <p>
     * DOM 소유자에게 도착한 결과를 적용한다: 상태를 갱신하고 <code>load</code> 또는 <code>error</code> 를 발생시킨다. 오래된 요청의 결과는 버린다.
     * window load 이벤트는 요소의 이벤트 뒤에 풀어 준다.
     *
     * @param task the result / 결과
     */
    void deliver(Task task) {
        State s = states.get(task.image);
        if (s == null || s.version != task.version || page.isDisposedPage()) {
            return;
        }
        if (task.candidate != null) {
            deliverResponsive(task, s);
            return;
        }
        s.pending = false;
        s.complete = true;
        boolean ok = task.error == null;
        s.broken = !ok;
        s.pixelWidth = ok ? task.width : 0;
        s.pixelHeight = ok ? task.height : 0;
        page.fireImageEvent(task.image, ok ? "load" : "error");
        if (s.version == task.version && s.delaying) { // 이벤트 처리기가 새 이미지를 요청하면 그 결과가 load를 풀어 준다.
            s.delaying = false;
            delaying--;
        }
        if (s.viewportChanged && task.image.isConnected() && isResponsive(task.image)) {
            s.viewportChanged = false;
            updateResponsive(task.image, s);
        }
    }

    /** Applies a completed viewport candidate only when it still matches. / 완료된 뷰포트 후보가 아직 유효할 때만 적용한다.
     * @param task completed replacement / 완료된 대체 요청
     * @param state current state / 현재 상태 */
    private void deliverResponsive(Task task, State state) {
        if (state.replacement != task) {
            return;
        }
        state.replacement = null;
        if (!task.image.isConnected() || !isResponsive(task.image)) {
            state.viewportChanged = false;
            return;
        }
        if (state.viewportChanged) {
            state.viewportChanged = false;
            ImageSelection.Choice current = select(task.image);
            // 로드 도중 조건이 바뀐 이미지는 화면에 내보내기 전에 현재 후보와 비교한다.
            if (current == null || !current.getUrl().equals(task.candidate.getUrl()) || current.getDensity() != task.candidate.getDensity()) {
                updateResponsive(task.image, state);
                return;
            }
        }
        if (task.error != null) {
            return;
        }
        state.currentSrc = task.candidate.getUrl();
        state.requested = state.currentSrc;
        state.density = task.candidate.getDensity();
        state.pixelWidth = task.width;
        state.pixelHeight = task.height;
        state.broken = false;
        if (task.publish != null) {
            task.publish.run();
        } else {
            publishChoice(task.image, task.candidate, page.getEnvironment().getImageRequestSource());
        }
        page.getEnvironment().imageChoiceChanged();
        page.fireImageEvent(task.image, "load");
    }

    /**
     * Tells whether an image is complete (<code>HTMLImageElement.complete</code>): it has no source, or its request ended.
     * <p>
     * 이미지가 완료되었는지 알려 준다(<code>HTMLImageElement.complete</code>): 소스가 없거나 요청이 끝났다.
     *
     * @param img the element / 요소
     * @return the flag / 플래그
     */
    boolean isComplete(Element img) {
        State s = states.get(img);
        if (s != null) {
            return s.complete && s.replacement == null;
        }
        String src = img.getAttribute("src");
        String srcset = img.getAttribute("srcset");
        return (src == null || src.trim().length() == 0) && (srcset == null || srcset.trim().length() == 0);
    }

    /**
     * Returns the natural width of a loaded image in CSS px, 0 for an image that is not available.
     * <p>
     * 로드한 이미지의 자연 너비를 CSS px 로 반환한다. 이용할 수 없는 이미지는 0.
     *
     * @param img the element / 요소
     * @return the width / 너비
     */
    int naturalWidth(Element img) {
        State s = states.get(img);
        return s == null || !s.complete || s.broken ? 0 : cssPixels(s.pixelWidth, s.density);
    }

    /**
     * Returns the natural height of a loaded image in CSS px, 0 for an image that is not available.
     * <p>
     * 로드한 이미지의 자연 높이를 CSS px 로 반환한다. 이용할 수 없는 이미지는 0.
     *
     * @param img the element / 요소
     * @return the height / 높이
     */
    int naturalHeight(Element img) {
        State s = states.get(img);
        return s == null || !s.complete || s.broken ? 0 : cssPixels(s.pixelHeight, s.density);
    }

    /** Converts decoded pixels using the currently selected density. / 현재 선택한 밀도로 디코딩한 픽셀을 환산한다.
     * @param pixels the decoded size / 디코딩한 치수
     * @param density image pixels per CSS pixel / CSS 픽셀당 이미지 픽셀
     * @return size in CSS pixels / CSS 픽셀 치수 */
    private static int cssPixels(int pixels, double density) {
        return (int) Math.round(pixels / (density <= 0 ? 1 : density));
    }

    /**
     * Tells whether the last load of an image failed (the image is "broken": <code>complete</code> but without a picture).
     * <p>
     * 이미지의 마지막 로드가 실패했는지(이미지가 "깨짐": <code>complete</code> 이지만 그림이 없음) 알려 준다.
     *
     * @param img the element / 요소
     * @return true if broken / 깨졌으면 true
     */
    boolean isBroken(Element img) {
        State s = states.get(img);
        return s != null && s.complete && s.broken;
    }

    /**
     * Returns the absolute URL of the current source of an image (<code>currentSrc</code>), empty if there is none.
     * <p>
     * 이미지의 현재 소스의 절대 URL(<code>currentSrc</code>)을 반환한다. 없으면 빈 문자열.
     *
     * @param img the element / 요소
     * @return the URL / URL
     */
    String currentSrc(Element img) {
        State s = states.get(img);
        return s == null ? "" : s.currentSrc;
    }

    /**
     * Drops all states; results that arrive later are ignored.
     * <p>
     * 모든 상태를 버린다. 나중에 도착하는 결과는 무시한다.
     */
    void dispose() {
        states.clear();
        pictureUpdates.clear();
        delaying = 0;
    }
}
