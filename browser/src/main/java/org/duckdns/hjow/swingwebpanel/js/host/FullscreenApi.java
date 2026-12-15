package org.duckdns.hjow.swingwebpanel.js.host;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;

import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.dom.MutationRecord;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;

/**
 * The Fullscreen API of a page (WHATWG Fullscreen Standard, Living Standard of 2026-11-13): <code>element.requestFullscreen()</code>,
 * <code>document.exitFullscreen()</code>, <code>document.fullscreenElement</code>, <code>document.fullscreenEnabled</code>,
 * <code>document.fullscreen</code>, the <code>fullscreenchange</code> and <code>fullscreenerror</code> events and their handler
 * attributes. An element that is fullscreen fills the viewport of the component (the host decides whether its window becomes full
 * screen too). A request needs a recent action of the user and permission of the document (the <code>fullscreen</code> permissions
 * policy feature, <code>allowfullscreen</code> or <code>allow="fullscreen"</code> for frames). Keyboard locking is not supported: the
 * options are validated and otherwise ignored, and the Escape key always leaves fullscreen.
 * <p>
 * 페이지의 Fullscreen API(WHATWG Fullscreen 표준, 2026-11-13 Living Standard): <code>element.requestFullscreen()</code>,
 * <code>document.exitFullscreen()</code>, <code>document.fullscreenElement</code>, <code>document.fullscreenEnabled</code>,
 * <code>document.fullscreen</code>, <code>fullscreenchange</code>·<code>fullscreenerror</code> 이벤트와 처리기 속성. 전체 화면 요소는 컴포넌트의
 * 뷰포트를 채운다(호스트 창도 전체 화면으로 할지는 호스트가 정한다). 요청에는 직전의 사용자 조작과 문서의 권한(<code>fullscreen</code> 권한 정책
 * 기능, 프레임은 <code>allowfullscreen</code> 또는 <code>allow="fullscreen"</code>)이 필요하다. 키보드 잠금은 지원하지 않는다: 옵션은 검사만 하고
 * 무시하며 Esc 키는 항상 전체 화면을 끝낸다.
 */
final class FullscreenApi {

    /** The events of the specification; they have handler attributes but no content attributes. / 규격의 이벤트. 처리기 IDL 속성은 있고 콘텐츠 속성은 없다. */
    static final String[] EVENTS = { "fullscreenchange", "fullscreenerror" };

    /** The page that the API belongs to. / API 가 속한 페이지. */
    private final PageScripts page;

    /** One event that has to be fired after a change. / 변경 뒤에 발생시켜야 하는 이벤트 하나. */
    private static final class Pending {
        /** The event type. / 이벤트 종류. */
        final String type;
        /** The element that the event is about. / 이벤트의 대상이 되는 요소. */
        final Element element;
        /** The document whose list the event belongs to. / 이벤트가 속한 문서. */
        final Document document;

        /**
         * Records an event.
         * <p>
         * 이벤트를 기록한다.
         *
         * @param type     the type / 종류
         * @param element  the element / 요소
         * @param document the document / 문서
         */
        Pending(String type, Element element, Document document) {
            this.type = type;
            this.element = element;
            this.document = document;
        }
    }

    /**
     * Creates the API of a page.
     * <p>
     * 페이지의 API 를 만든다.
     *
     * @param page the page / 페이지
     */
    FullscreenApi(PageScripts page) {
        this.page = page;
    }

    /**
     * Installs the members on <code>Element.prototype</code> and <code>Document.prototype</code>.
     * <p>
     * <code>Element.prototype</code> 과 <code>Document.prototype</code> 에 멤버를 설치한다.
     */
    void install() {
        DomBridge bridge = page.getBridge();
        JsRealm realm = page.getRealm();
        JsObject element = bridge.getInterface("Element").getPrototype();
        JsObject document = bridge.getInterface("Document").getPrototype();
        element.defineBuiltin("requestFullscreen", realm.newFunction("requestFullscreen", 0, new NativeFunction.Call() {
            /**
             * Requests fullscreen for the element.
             * <p>
             * 요소의 전체 화면을 요청한다.
             *
             * @param r    the realm / realm
             * @param self this value / this 값
             * @param args the options / 옵션
             * @return a promise / 프라미스
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return request(r, self, Js.arg(args, 0));
            }
        }));
        document.defineBuiltin("exitFullscreen", realm.newFunction("exitFullscreen", 0, new NativeFunction.Call() {
            /**
             * Leaves fullscreen.
             * <p>
             * 전체 화면을 끝낸다.
             *
             * @param r    the realm / realm
             * @param self this value / this 값
             * @param args arguments / 인수
             * @return a promise / 프라미스
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return exitFromScript(r, self);
            }
        }));
        readOnly(document, "fullscreenEnabled", new NativeFunction.Call() {
            /**
             * Tells whether the document may use fullscreen.
             * <p>
             * 문서가 전체 화면을 쓸 수 있는지 알려 준다.
             *
             * @param r    the realm / realm
             * @param self this value / this 값
             * @param args arguments / 인수
             * @return a boolean / 불린
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                PageScripts owner = scriptsOf(document(self));
                return Js.bool(owner != null && owner.getEnvironment().allowsFullscreen());
            }
        });
        readOnly(document, "fullscreen", new NativeFunction.Call() {
            /**
             * Tells whether the document has a fullscreen element (historical).
             * <p>
             * 문서에 전체 화면 요소가 있는지 알려 준다(과거 호환).
             *
             * @param r    the realm / realm
             * @param self this value / this 값
             * @param args arguments / 인수
             * @return a boolean / 불린
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return Js.bool(document(self).getFullscreenElement() != null);
            }
        });
        readOnly(document, "fullscreenElement", new NativeFunction.Call() {
            /**
             * Returns the fullscreen element.
             * <p>
             * 전체 화면 요소를 반환한다.
             *
             * @param r    the realm / realm
             * @param self this value / this 값
             * @param args arguments / 인수
             * @return the element or null / 요소 또는 null
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Element e = document(self).getFullscreenElement();
                return e == null ? Js.NULL : page.getBridge().toJs(e);
            }
        });
        bridge.getEventHandlers().define(element, Element.class, EVENTS);
        bridge.getEventHandlers().define(document, Document.class, EVENTS);
    }

    /**
     * Defines a read-only attribute whose setter ignores the value (<code>LegacyLenientSetter</code>).
     * <p>
     * 대입을 무시하는 읽기 전용 속성을 정의한다(<code>LegacyLenientSetter</code>).
     *
     * @param proto  the prototype / 프로토타입
     * @param name   the attribute name / 속성 이름
     * @param getter the getter / 읽기
     */
    private void readOnly(JsObject proto, String name, NativeFunction.Call getter) {
        JsRealm realm = page.getRealm();
        proto.defineAccessor(name, realm.newFunction("get " + name, 0, getter), realm.newFunction("set " + name, 1, new NativeFunction.Call() {
            /**
             * Ignores the assigned value.
             * <p>
             * 대입한 값을 무시한다.
             *
             * @param r    the realm / realm
             * @param self this value / this 값
             * @param args arguments / 인수
             * @return undefined / undefined
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return Js.UNDEFINED;
            }
        }), true, true);
    }

    /**
     * Returns the receiver of a document member.
     * <p>
     * 문서 멤버의 수신자를 반환한다.
     *
     * @param self this value / this 값
     * @return the document / 문서
     */
    private static Document document(JsValue self) {
        Document d = (Document) DomBridge.targetOf(self, Document.class);
        if (d == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return d;
    }

    /**
     * Runs <code>requestFullscreen(options)</code>.
     * <p>
     * <code>requestFullscreen(options)</code> 을 실행한다.
     *
     * @param realm   the realm of the caller / 호출자의 realm
     * @param self    the receiver / 수신자
     * @param options the options / 옵션
     * @return the promise / 프라미스
     */
    private JsValue request(JsRealm realm, JsValue self, JsValue options) {
        final PromiseCapability promise = PromiseInterop.newCapability(realm);
        final Element element = (Element) DomBridge.targetOf(self, Element.class);
        if (element == null) {
            reject(realm, promise, "Illegal invocation");
            return promise.getPromise();
        }
        try {
            checkOptions(options);
        } catch (JsException e) {
            promise.reject(e.getValue(realm));
            return promise.getPromise();
        }
        final Document doc = element.getOwnerDocument();
        final PageScripts owner = scriptsOf(doc);
        if (!isActive(doc)) {
            reject(realm, promise, "The document is not fully active.");
            return promise.getPromise();
        }
        // 활성화는 다른 조건이 모두 맞을 때만 검사하며 성공하면 소비한다.
        boolean allowed = allowedKind(element) && isReady(element) && owner.getEnvironment().consumeUserActivation();
        final boolean failed = !allowed;
        final JsRealm callerRealm = realm;
        later(page, new Runnable() {
            /** Runs the parallel steps under the page lock. / 페이지 잠금 아래에서 병렬 단계를 실행한다. */
            public void run() {
                page.runTask(new Runnable() {
                    /** Applies or refuses the request. / 요청을 적용하거나 거절한다. */
                    public void run() {
                        finishRequest(callerRealm, element, doc, failed, promise);
                    }
                });
            }
        });
        return promise.getPromise();
    }

    /**
     * The parallel steps of a request: the element and the containers of its document become fullscreen, or the request fails.
     * <p>
     * 요청의 병렬 단계: 요소와 그 문서의 컨테이너들이 전체 화면이 되거나 요청이 실패한다.
     *
     * @param realm   the realm of the caller / 호출자의 realm
     * @param element the requested element / 요청한 요소
     * @param doc     the document of the element when it was requested / 요청할 때 요소의 문서
     * @param failed  true if a condition already failed / 조건이 이미 실패했으면 true
     * @param promise the promise of the request / 요청의 프라미스
     */
    private void finishRequest(JsRealm realm, Element element, Document doc, boolean failed, PromiseCapability promise) {
        List<Pending> events = new ArrayList<Pending>();
        if (failed || element.getOwnerDocument() != doc || !isReady(element)) {
            events.add(new Pending("fullscreenerror", element, doc));
            fire(events);
            reject(realm, promise, "Fullscreen request denied.");
            return;
        }
        List<Element> chain = new ArrayList<Element>();
        chain.add(element);
        // 요소의 문서에서 위로 올라가며 컨테이너(iframe 등)를 모두 모은다.
        for (Element last = element;;) {
            Element container = containerOf(last.getOwnerDocument());
            if (container == null) {
                break;
            }
            chain.add(container);
            last = container;
        }
        List<Document> changed = new ArrayList<Document>();
        // 안쪽부터 차례로 전체 화면으로 만든다. 이미 그 문서의 전체 화면 요소이면 바뀌는 것이 없다.
        for (int i = 0; i < chain.size(); i++) {
            Element e = chain.get(i);
            Document d = e.getOwnerDocument();
            if (d.getFullscreenElement() == e) {
                continue;
            }
            if (i == 0 && Namespaces.HTML.equals(e.getNamespaceURI()) && "iframe".equals(e.getLocalName())) {
                d.markIframeFullscreen(e);
            }
            d.addFullscreen(e);
            changed.add(d);
            // 이벤트는 위(최상위) 문서부터 발생시킨다.
            events.add(0, new Pending("fullscreenchange", e, d));
        }
        changed(changed);
        promise.resolve(Js.UNDEFINED);
        fire(events);
    }

    /**
     * Runs <code>document.exitFullscreen()</code>.
     * <p>
     * <code>document.exitFullscreen()</code> 을 실행한다.
     *
     * @param realm the realm of the caller / 호출자의 realm
     * @param self  the receiver / 수신자
     * @return the promise / 프라미스
     */
    private JsValue exitFromScript(JsRealm realm, JsValue self) {
        PromiseCapability promise = PromiseInterop.newCapability(realm);
        Document doc = (Document) DomBridge.targetOf(self, Document.class);
        if (doc == null || !isActive(doc) || doc.getFullscreenElement() == null) {
            reject(realm, promise, doc == null ? "Illegal invocation" : "The document is not in fullscreen.");
            return promise.getPromise();
        }
        exit(doc, promise);
        return promise.getPromise();
    }

    /**
     * Leaves fullscreen of the whole tree of documents, as the Escape key and the host do ("fully exit fullscreen"). It does nothing
     * if the document of the page is not in fullscreen.
     * <p>
     * Esc 키와 호스트처럼 문서 트리 전체의 전체 화면을 끝낸다("fully exit fullscreen"). 페이지의 문서가 전체 화면이 아니면 아무것도 하지 않는다.
     */
    void fullyExit() {
        Document doc = page.getDocument();
        Element current = doc.getFullscreenElement();
        if (current == null) {
            return;
        }
        List<Element> flagged = doc.getFullscreenFlagged();
        // 전체 화면 요소를 제외한 나머지를 먼저 끝낸다.
        for (int i = 0; i < flagged.size(); i++) {
            if (flagged.get(i) != current) {
                doc.removeFullscreen(flagged.get(i));
            }
        }
        exit(doc, null);
    }

    /**
     * The "exit fullscreen" steps of the specification.
     * <p>
     * 규격의 "exit fullscreen" 단계.
     *
     * @param requested the document / 문서
     * @param promise   the promise, or null when the host or the user asked / 프라미스. 호스트나 사용자가 요청했으면 null
     */
    private void exit(Document requested, final PromiseCapability promise) {
        Document top = topDocument(requested);
        // 최상위 문서까지 함께 끝나고 최상위 계층에 다른 전체 화면 요소가 없으면 뷰포트가 원래 상태로 돌아간다.
        final boolean resize = collect(requested).contains(top) && top.getFullscreenFlagged().size() == 1;
        final Document doc = resize ? top : requested;
        later(page, new Runnable() {
            /** Runs the parallel steps under the page lock. / 페이지 잠금 아래에서 병렬 단계를 실행한다. */
            public void run() {
                page.runTask(new Runnable() {
                    /** Unfullscreens the documents. / 문서들의 전체 화면을 끝낸다. */
                    public void run() {
                        finishExit(doc, resize, promise);
                    }
                });
            }
        });
    }

    /**
     * The parallel steps of leaving fullscreen.
     * <p>
     * 전체 화면을 끝내는 병렬 단계.
     *
     * @param doc     the document / 문서
     * @param resize  true if the viewport returns to its normal size / 뷰포트가 원래 크기로 돌아가면 true
     * @param promise the promise or null / 프라미스 또는 null
     */
    private void finishExit(Document doc, boolean resize, PromiseCapability promise) {
        List<Pending> events = new ArrayList<Pending>();
        if (doc.getFullscreenElement() != null) {
            List<Document> exitDocs = collect(doc);
            List<Document> descendants = new ArrayList<Document>();
            fullscreenDescendants(contextOf(doc), descendants);
            List<Document> changed = new ArrayList<Document>();
            // 위 문서부터 이벤트를 모으며, 컨테이너 사슬을 끝낸다.
            for (int i = 0; i < exitDocs.size(); i++) {
                Document d = exitDocs.get(i);
                Element e = d.getFullscreenElement();
                events.add(0, new Pending("fullscreenchange", e, d));
                if (resize) {
                    d.removeAllFullscreen();
                } else {
                    d.removeFullscreen(e);
                }
                changed.add(d);
            }
            // 중첩 문서는 모두 끝낸다.
            for (int i = 0; i < descendants.size(); i++) {
                Document d = descendants.get(i);
                events.add(new Pending("fullscreenchange", d.getFullscreenElement(), d));
                d.removeAllFullscreen();
                changed.add(d);
            }
            changed(changed);
        }
        if (promise != null) {
            promise.resolve(Js.UNDEFINED);
        }
        fire(events);
    }

    /**
     * Runs the removing steps after a change of the document: a fullscreen element that left the document is no longer fullscreen.
     * <p>
     * 문서가 바뀐 뒤 제거 단계를 실행한다: 문서를 떠난 전체 화면 요소는 더 이상 전체 화면이 아니다.
     *
     * @param record the change / 변경
     */
    void mutated(MutationRecord record) {
        if (record.getType() != MutationRecord.CHILD_LIST || record.getRemovedNodes().isEmpty()) {
            return;
        }
        removeLost(page.getDocument());
    }

    /**
     * Ends the fullscreen of a document that is being unloaded (a frame that navigates away), including the containers that only showed
     * it. Events are fired at the containers.
     * <p>
     * 언로드되는 문서(이동하는 프레임)의 전체 화면을 끝내며, 그 문서를 보이기만 하던 컨테이너도 끝낸다. 이벤트는 컨테이너에서 발생한다.
     *
     * @param owner     the page of the parent document / 부모 문서의 페이지
     * @param doc       the document that goes away / 사라지는 문서
     * @param container the element of the parent document that shows it / 그 문서를 보이는 부모 문서의 요소
     */
    static void unload(PageScripts owner, Document doc, Element container) {
        if (doc.getFullscreenFlagged().isEmpty() || container == null) {
            return;
        }
        doc.removeAllFullscreen();
        List<Pending> events = new ArrayList<Pending>();
        List<Document> changed = new ArrayList<Document>();
        Document parent = container.getOwnerDocument();
        // 이 컨테이너가 부모의 전체 화면 요소이고 스스로 요청한 것이 아니면 함께 끝낸다.
        if (parent.getFullscreenElement() == container && !parent.isIframeFullscreen(container)) {
            boolean alone = parent.getFullscreenFlagged().size() == 1;
            events.add(new Pending("fullscreenchange", container, parent));
            parent.removeFullscreen(container);
            changed.add(parent);
            Element next = alone ? owner.fullscreen().containerOf(parent) : null;
            // 부모가 전체 화면을 완전히 벗어나면 그 위의 컨테이너도 같은 규칙으로 끝낸다.
            while (next != null) {
                Document above = next.getOwnerDocument();
                if (above.getFullscreenElement() != next || above.isIframeFullscreen(next)) {
                    break;
                }
                boolean single = above.getFullscreenFlagged().size() == 1;
                events.add(0, new Pending("fullscreenchange", next, above));
                above.removeFullscreen(next);
                changed.add(above);
                next = single ? owner.fullscreen().containerOf(above) : null;
            }
        }
        owner.fullscreen().changed(changed);
        owner.fullscreen().fire(events);
    }

    /**
     * Ends the fullscreen of the flagged elements of a document that left it.
     * <p>
     * 문서를 떠난 전체 화면 요소의 전체 화면을 끝낸다.
     *
     * @param doc the document / 문서
     */
    private void removeLost(Document doc) {
        List<Element> flagged = doc.getFullscreenFlagged();
        if (flagged.isEmpty()) {
            return;
        }
        List<Pending> events = new ArrayList<Pending>();
        List<Document> changed = new ArrayList<Document>();
        // 문서를 떠난 요소마다 규격의 제거 단계를 적용한다.
        for (int i = 0; i < flagged.size(); i++) {
            Element node = flagged.get(i);
            if (node.isConnected() && node.getOwnerDocument() == doc) {
                continue;
            }
            if (node == doc.getFullscreenElement()) {
                List<Document> docs = collect(doc);
                events.add(new Pending("fullscreenchange", node, doc));
                doc.removeFullscreen(node);
                changed.add(doc);
                // 컨테이너가 이 요소만 보이던 경우 위 문서의 전체 화면도 끝낸다.
                for (int k = 1; k < docs.size(); k++) {
                    Document above = docs.get(k);
                    Element shown = above.getFullscreenElement();
                    if (shown != null) {
                        events.add(0, new Pending("fullscreenchange", shown, above));
                        above.removeFullscreen(shown);
                        changed.add(above);
                    }
                }
            } else {
                doc.removeFullscreen(node);
                changed.add(doc);
            }
        }
        if (!changed.isEmpty()) {
            changed(changed);
            fire(events);
        }
    }

    /**
     * Tells the environments of the documents that their fullscreen state changed, so that styles and layout are computed again and the
     * component learns about the state of its top-level document.
     * <p>
     * 문서들의 전체 화면 상태가 바뀌었음을 환경에 알려 스타일과 배치를 다시 계산하고, 컴포넌트가 최상위 문서의 상태를 알게 한다.
     *
     * @param documents the changed documents / 바뀐 문서
     */
    private void changed(List<Document> documents) {
        // 문서마다 그 문서의 스크립트 환경에 알린다.
        for (int i = 0; i < documents.size(); i++) {
            PageScripts owner = scriptsOf(documents.get(i));
            if (owner != null) {
                owner.getEnvironment().fullscreenChanged();
            }
        }
    }

    /**
     * Fires the events of a change in a later task ("run the fullscreen steps"), the topmost document first.
     * <p>
     * 변경의 이벤트를 나중 작업에서 최상위 문서부터 발생시킨다("run the fullscreen steps").
     *
     * @param events the events / 이벤트
     */
    private void fire(final List<Pending> events) {
        if (events.isEmpty()) {
            return;
        }
        final List<PageScripts> owners = new ArrayList<PageScripts>(events.size());
        // 문서가 바뀌기 전에 각 이벤트의 스크립트 환경을 확보한다.
        for (int i = 0; i < events.size(); i++) {
            owners.add(scriptsOf(events.get(i).document));
        }
        PageScripts top = scriptsOf(topDocument(page.getDocument()));
        later(top == null ? page : top, new Runnable() {
            /** Dispatches the queued events. / 예약한 이벤트를 전달한다. */
            public void run() {
                // 이벤트마다 그 문서의 스크립트 환경에서 전달한다.
                for (int i = 0; i < events.size(); i++) {
                    Pending p = events.get(i);
                    EventTarget target = p.element.isConnected() && p.element.getOwnerDocument() == p.document ? p.element : p.document;
                    Event event = new Event(p.type, true, false);
                    event.setComposed(true);
                    if (owners.get(i) == null) {
                        target.dispatchTrustedEvent(event);
                    } else {
                        owners.get(i).dispatchTrustedEvent(target, event);
                    }
                }
            }
        });
    }

    /**
     * Posts a task on the event loop of a page; runs it at once if the host has no scheduler.
     * <p>
     * 페이지의 이벤트 루프에 작업을 올린다. 호스트에 스케줄러가 없으면 곧바로 실행한다.
     *
     * @param owner the page / 페이지
     * @param task  the task / 작업
     */
    private static void later(PageScripts owner, Runnable task) {
        Scheduler scheduler = owner.getEnvironment().getScheduler();
        if (scheduler == null) {
            task.run();
            return;
        }
        try {
            scheduler.post(task, 0);
        } catch (RejectedExecutionException e) {
            // 문서가 끝나 작업을 받지 않으면 알릴 대상도 없다.
            return;
        }
    }

    /**
     * Rejects a promise with a <code>TypeError</code>.
     * <p>
     * 프라미스를 <code>TypeError</code> 로 거절한다.
     *
     * @param realm   the realm / realm
     * @param promise the promise / 프라미스
     * @param message the message / 메시지
     */
    private static void reject(JsRealm realm, PromiseCapability promise, String message) {
        promise.reject(JsException.typeError(message).getValue(realm));
    }

    /**
     * Converts and checks the <code>FullscreenOptions</code> dictionary.
     * <p>
     * <code>FullscreenOptions</code> 사전을 변환하고 검사한다.
     *
     * @param options the value / 값
     */
    private static void checkOptions(JsValue options) {
        if (options.isUndefined() || options.isNull()) {
            return;
        }
        if (!options.isObject()) {
            throw JsException.typeError("Options must be an object.");
        }
        // 사전 멤버는 이름 순서대로 읽는다.
        checkEnum((JsObject) options, "keyboardLock", "browser", "none", null);
        checkEnum((JsObject) options, "navigationUI", "auto", "show", "hide");
    }

    /**
     * Checks one enumeration member of the options.
     * <p>
     * 옵션의 열거형 멤버 하나를 검사한다.
     *
     * @param options the dictionary / 사전
     * @param name    the member / 멤버
     * @param first   an allowed value / 허용 값
     * @param second  an allowed value / 허용 값
     * @param third   an allowed value or null / 허용 값 또는 null
     */
    private static void checkEnum(JsObject options, String name, String first, String second, String third) {
        JsValue value = options.get(name);
        if (value.isUndefined()) {
            return;
        }
        String text = Ops.toString(value);
        if (!text.equals(first) && !text.equals(second) && !text.equals(third)) {
            throw JsException.typeError("Invalid " + name + " value.");
        }
    }

    /**
     * Tells whether an element of this kind may be fullscreen: an HTML element other than <code>dialog</code>, an SVG <code>svg</code>
     * or a MathML <code>math</code> element.
     * <p>
     * 이 종류의 요소가 전체 화면이 될 수 있는지 알려 준다: <code>dialog</code> 를 제외한 HTML 요소, SVG <code>svg</code>, MathML <code>math</code>.
     *
     * @param element the element / 요소
     * @return true if allowed / 허용이면 true
     */
    private static boolean allowedKind(Element element) {
        String namespace = element.getNamespaceURI();
        String local = element.getLocalName();
        if (Namespaces.HTML.equals(namespace)) {
            return !"dialog".equals(local);
        }
        return Namespaces.SVG.equals(namespace) && "svg".equals(local) || Namespaces.MATHML.equals(namespace) && "math".equals(local);
    }

    /**
     * The "fullscreen element ready check": the element is connected and its document may use fullscreen.
     * <p>
     * "fullscreen element ready check": 요소가 연결되어 있고 그 문서가 전체 화면을 쓸 수 있다.
     *
     * @param element the element / 요소
     * @return true if ready / 준비되었으면 true
     */
    private boolean isReady(Element element) {
        PageScripts owner = scriptsOf(element.getOwnerDocument());
        return element.isConnected() && owner != null && !owner.isDisposed() && owner.getEnvironment().allowsFullscreen();
    }

    /**
     * Tells whether a document is the active document of a browsing context of this window.
     * <p>
     * 문서가 이 창의 브라우징 문맥의 활성 문서인지 알려 준다.
     *
     * @param doc the document / 문서
     * @return true if active / 활성이면 true
     */
    private boolean isActive(Document doc) {
        return doc == page.getDocument() || contextOf(doc) != null;
    }

    /**
     * Finds the context that shows a document in the tree of this window.
     * <p>
     * 이 창의 트리에서 문서를 보이는 문맥을 찾는다.
     *
     * @param doc the document / 문서
     * @return the context or null / 문맥 또는 null
     */
    private BrowsingContext contextOf(Document doc) {
        BrowsingContext own = page.getEnvironment().getBrowsingContext();
        return own == null ? null : find(own.getTop(), doc);
    }

    /**
     * Searches a context and its descendants.
     * <p>
     * 문맥과 그 자손을 찾는다.
     *
     * @param context the context / 문맥
     * @param doc     the document / 문서
     * @return the context or null / 문맥 또는 null
     */
    private static BrowsingContext find(BrowsingContext context, Document doc) {
        if (context.getDocument() == doc) {
            return context;
        }
        // 자식 문맥을 차례로 찾는다.
        for (BrowsingContext child : context.getChildren()) {
            BrowsingContext found = find(child, doc);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * Returns the script environment of the active document.
     * <p>
     * 활성 문서의 스크립트 환경을 반환한다.
     *
     * @param doc the document / 문서
     * @return the environment or null / 환경 또는 null
     */
    private PageScripts scriptsOf(Document doc) {
        if (doc == page.getDocument()) {
            return page;
        }
        BrowsingContext context = contextOf(doc);
        return context == null ? null : context.getScripts();
    }

    /**
     * Returns the element of the parent document that shows a document.
     * <p>
     * 문서를 보이는 부모 문서의 요소를 반환한다.
     *
     * @param doc the document / 문서
     * @return the element, or null for a top-level document / 요소. 최상위 문서이면 null
     */
    Element containerOf(Document doc) {
        BrowsingContext context = contextOf(doc);
        return context == null || context.getParent() == null ? null : context.getFrameElement();
    }

    /**
     * Returns the top-level document of the window of a document.
     * <p>
     * 문서의 창의 최상위 문서를 반환한다.
     *
     * @param doc the document / 문서
     * @return the top-level document / 최상위 문서
     */
    private Document topDocument(Document doc) {
        Document top = doc;
        // 컨테이너를 따라 위로 올라간다.
        for (Element c = containerOf(top); c != null; c = containerOf(top)) {
            top = c.getOwnerDocument();
        }
        return top;
    }

    /**
     * The documents to unfullscreen given a document ("collect documents to unfullscreen"): the document and the containers that only
     * show its fullscreen element.
     * <p>
     * 문서가 주어졌을 때 전체 화면을 끝낼 문서("collect documents to unfullscreen"): 그 문서와, 그 문서의 전체 화면 요소를 보이기만 하는 컨테이너.
     *
     * @param doc the document / 문서
     * @return the documents, the given one first / 주어진 문서가 첫째인 문서 목록
     */
    private List<Document> collect(Document doc) {
        List<Document> docs = new ArrayList<Document>();
        docs.add(doc);
        // 마지막 문서가 요소 하나만 전체 화면인 동안 컨테이너의 문서를 더한다.
        for (Document last = doc; last.getFullscreenFlagged().size() == 1;) {
            Element container = containerOf(last);
            if (container == null || container.getOwnerDocument().isIframeFullscreen(container)) {
                break;
            }
            last = container.getOwnerDocument();
            docs.add(last);
        }
        return docs;
    }

    /**
     * Collects the descendant documents that have a fullscreen element, in tree order.
     * <p>
     * 전체 화면 요소가 있는 자손 문서를 트리 순서로 모은다.
     *
     * @param context the context of the start document, or null / 시작 문서의 문맥 또는 null
     * @param out     the result / 결과
     */
    private static void fullscreenDescendants(BrowsingContext context, List<Document> out) {
        if (context == null) {
            return;
        }
        // 자식 문맥을 차례로 살핀다.
        for (BrowsingContext child : context.getChildren()) {
            Document d = child.getDocument();
            if (d != null && d.getFullscreenElement() != null) {
                out.add(d);
            }
            fullscreenDescendants(child, out);
        }
    }
}
