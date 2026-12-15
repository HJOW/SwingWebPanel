package org.duckdns.hjow.swingwebpanel.js.host;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.dom.Attr;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.MutationRecord;
import org.duckdns.hjow.swingwebpanel.dom.NamedAttributeMap;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.js.IteratorHelper;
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
import org.duckdns.hjow.swingwebpanel.js.dom.DomInterfaces;
import org.duckdns.hjow.swingwebpanel.js.dom.HostObject;

/** Custom element registration, construction and upgrade for one page. / 페이지의 맞춤 요소 등록, 생성 및 업그레이드. */
final class CustomElements {
    /** Owning page. / 소유 페이지. */
    private final PageScripts page;
    /** Definitions indexed by registration name. / 등록 이름으로 찾는 정의. */
    private final Map<String, Definition> names = new HashMap<String, Definition>();
    /** Definitions indexed by constructor identity. / 생성자 동일성으로 찾는 정의. */
    private final Map<JsObject, Definition> constructors = new IdentityHashMap<JsObject, Definition>();
    /** Pending whenDefined promises. / 완료를 기다리는 whenDefined 프라미스. */
    private final Map<String, PromiseCapability> pending = new HashMap<String, PromiseCapability>();
    /** Whether definition lookup is currently reading author properties. / 정의 중 작성자의 속성을 읽는 중인지 여부. */
    private boolean defining;
    /** Registry instance used by the owning Window. / 소유 Window의 레지스트리 객체. */
    private JsObject registry;
    /** Reactions collected by the current DOM operation. / 현재 DOM 연산이 모으는 반응. */
    private List<Runnable> currentReactions;
    /** Fallback queue for changes outside a script DOM operation. / 스크립트 DOM 연산 밖의 변경에 사용하는 보조 큐. */
    private final Deque<Runnable> backupReactions = new ArrayDeque<Runnable>();
    /** Whether a backup checkpoint is scheduled or running. / 보조 큐의 검사점이 예정되었거나 실행 중인지 여부. */
    private boolean backupScheduled;

    /** Creates a registry for the page. / 페이지의 레지스트리를 만든다.
     * @param page owning page / 소유 페이지 */
    CustomElements(PageScripts page) {
        this.page = page;
    }

    /** Installs the registry, HTML superclass constructor and Document creation operations. / 레지스트리, HTML 상위 생성자와 Document 생성 멤버를 설치한다. */
    void install() {
        final DomBridge bridge = page.getBridge();
        final JsRealm realm = page.getRealm();
        final JsObject global = realm.getGlobalObject();
        bridge.setReactionBoundary(new DomBridge.ReactionBoundary() {
            /** Starts a reaction queue for a script DOM operation. / 스크립트 DOM 연산에 쓸 반응 큐를 시작한다. */
            public Runnable begin() {
                return constructors.isEmpty() ? null : beginReactions();
            }
        });
        JsObject proto = bridge.defineInterface("CustomElementRegistry", null, CustomElements.class, new String[0]).getPrototype();
        registry = new JsObject(proto);
        global.defineData("customElements", registry, false, true, true);
        proto.defineBuiltin("define", realm.newFunction("define", 2, new NativeFunction.Call() {
            /** Registers a constructor. / 생성자를 등록한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                checkRegistry(self);
                define(Ops.toString(Js.arg(args, 0)), Js.arg(args, 1), Js.arg(args, 2));
                return Js.UNDEFINED;
            }
        }));
        proto.defineBuiltin("get", realm.newFunction("get", 1, new NativeFunction.Call() {
            /** Returns the registered constructor. / 등록한 생성자를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                checkRegistry(self);
                Definition def = names.get(Ops.toString(Js.arg(args, 0)));
                return def == null ? Js.UNDEFINED : def.constructor;
            }
        }));
        proto.defineBuiltin("getName", realm.newFunction("getName", 1, new NativeFunction.Call() {
            /** Finds a constructor's registry name. / 생성자의 등록 이름을 찾는다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                checkRegistry(self);
                JsValue value = Js.arg(args, 0);
                if (!Ops.isConstructor(value)) {
                    throw JsException.typeError("Expected a custom element constructor");
                }
                Definition def = constructors.get(value);
                return def == null ? Js.NULL : Js.str(def.name);
            }
        }));
        proto.defineBuiltin("whenDefined", realm.newFunction("whenDefined", 1, new NativeFunction.Call() {
            /** Returns a promise for the constructor. / 생성자를 돌려줄 프라미스를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                checkRegistry(self);
                String name = Ops.toString(Js.arg(args, 0));
                PromiseCapability result = pending.get(name);
                if (result == null) {
                    result = PromiseInterop.newCapability(r);
                    Definition def = names.get(name);
                    if (!Element.isValidCustomElementName(name)) {
                        result.reject(bridge.domError(DomException.syntax("Invalid custom element name")).getValue(r));
                    } else if (def == null) {
                        pending.put(name, result);
                    } else {
                        result.resolve(def.constructor);
                    }
                }
                return result.getPromise();
            }
        }));
        proto.defineBuiltin("upgrade", realm.newFunction("upgrade", 1, new NativeFunction.Call() {
            /** Upgrades the elements in a subtree. / 하위 트리의 요소를 업그레이드한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                checkRegistry(self);
                Node root = (Node) DomBridge.targetOf(Js.arg(args, 0), Node.class);
                if (root == null) {
                    throw JsException.typeError("Expected a Node to upgrade");
                }
                upgradeTree(root);
                return Js.UNDEFINED;
            }
        }));
        Set<String> installed = new HashSet<String>();
        installHtmlConstructor("HTMLElement", installed);
        // HTML 인터페이스를 상위 인터페이스부터 대체해 정적 프로토타입 체인을 보존한다.
        for (String name : DomInterfaces.htmlElementInterfaces()) {
            installHtmlConstructor(name, installed);
        }
        installCreate(bridge.getInterface("Document").getPrototype(), realm, false);
        installCreate(bridge.getInterface("Document").getPrototype(), realm, true);
    }

    /** Installs a native superclass constructor for the given HTML interface. / HTML 인터페이스의 네이티브 상위 생성자를 설치한다.
     * @param name interface name / 인터페이스 이름
     * @param installed constructors already replaced / 대체한 생성자 이름 */
    private void installHtmlConstructor(final String name, Set<String> installed) {
        if (!installed.add(name)) {
            return;
        }
        DomBridge bridge = page.getBridge();
        JsRealm realm = page.getRealm();
        JsObject parent = realm.getFunctionPrototype();
        if (!"HTMLElement".equals(name)) {
            JsObject parentProto = bridge.getInterface(name).getPrototype().getPrototypeOf();
            String parentName = Ops.toString(((JsObject) parentProto.get("constructor")).get("name"));
            installHtmlConstructor(parentName, installed);
            parent = (JsObject) parentProto.get("constructor");
        }
        bridge.setConstructor(name, new NativeFunction(realm, parent, name, 0,
                new NativeFunction.Call() {
                    /** Rejects a call without construction. / 생성 없이 부르는 호출을 거부한다. */
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        throw JsException.typeError(name + " requires construction");
                    }
                }, new NativeFunction.Construct() {
                    /** Supplies the element to a registered subclass's super call. / 등록한 하위 클래스의 super 호출에 요소를 준다. */
                    public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                        return constructElement(newTarget, name);
                    }
                }));
    }

    /** Validates the registry receiver. / 레지스트리 수신자를 검사한다.
     * @param self receiver / 수신자 */
    private void checkRegistry(JsValue self) {
        if (self != registry) {
            throw JsException.typeError("Illegal CustomElementRegistry invocation");
        }
    }

    /** Installs a creation entry point that can run a constructor synchronously. / 생성자를 동기 실행할 수 있는 생성 진입점을 설치한다.
     * @param prototype Document prototype / Document 프로토타입
     * @param realm script realm / 스크립트 렐름
     * @param namespaced whether the call provides a namespace / 이름공간 인수 여부 */
    private void installCreate(JsObject prototype, JsRealm realm, final boolean namespaced) {
        final String method = namespaced ? "createElementNS" : "createElement";
        prototype.defineBuiltin(method, realm.newFunction(method, namespaced ? 2 : 1, new NativeFunction.Call() {
            /** Creates a native node and applies a registered definition. / 네이티브 노드를 만든 뒤 등록된 정의를 적용한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Document document = (Document) DomBridge.targetOf(self, Document.class);
                if (document == null || args.length < (namespaced ? 2 : 1)) {
                    throw JsException.typeError("Invalid call to Document." + method);
                }
                Element element;
                try {
                    if (namespaced) {
                        String ns = args[0].isNullOrUndefined() ? null : Ops.toString(args[0]);
                        element = document.createElementNS(ns, Ops.toString(args[1]));
                    } else {
                        element = document.createElement(Ops.toString(args[0]));
                    }
                } catch (DomException e) {
                    throw page.getBridge().domError(e);
                }
                JsValue options = Js.arg(args, namespaced ? 2 : 1);
                JsValue is = options instanceof JsObject ? ((JsObject) options).get("is") : options;
                if (!is.isNullOrUndefined() && Namespaces.HTML.equals(element.getNamespaceURI())) {
                    element.setCustomElementIs(Ops.toString(is));
                }
                Definition def = definitionFor(element);
                if (def != null && document == page.getDocument()) {
                    element = upgradeNew(element, def);
                }
                return page.getBridge().wrap(element);
            }
        }));
    }

    /** Upgrades a new parser element before its attributes are set. / 속성을 지정하기 전 새 파서 요소를 업그레이드한다.
     * @param element detached parser element / 분리 상태의 파서 요소
     * @return node for the parser to insert / 파서가 삽입할 노드 */
    Element parserElementCreated(final Element element) {
        if (names.isEmpty()) {
            return element;
        }
        final Definition definition = definitionFor(element);
        if (definition == null) {
            return element;
        }
        final Element[] result = { element };
        page.runTask(new Runnable() {
            /** Runs construction with the page's script limits. / 페이지의 스크립트 한도를 적용해 생성한다. */
            public void run() { result[0] = upgradeNew(element, definition); }
        });
        return result[0];
    }

    /** Drains parser mutations at the insertion boundary of a custom element. / 맞춤 요소의 파서 삽입 경계에서 변경 반응을 전달한다.
     * @param element inserted parser element / 삽입한 파서 요소 */
    void parserElementInserted(Element element) {
        State state = (State) element.getCustomElementState();
        if (state != null && state.ready) {
            page.runTask(new Runnable() {
                /** Reaches the page's normal microtask checkpoint. / 페이지의 일반 마이크로태스크 검사점에 도달한다. */
                public void run() {
                }
            });
        }
    }

    /** Constructs a newly created node or supplies a clean failed node. / 새 노드를 생성하거나 깨끗한 실패 노드를 제공한다.
     * @param element newly created element / 새로 만든 요소
     * @param def applicable definition / 적용할 정의
     * @return upgraded or failed element / 업그레이드 또는 실패 요소 */
    private Element upgradeNew(Element element, Definition def) {
        upgrade(element, def, def.name.equals(def.local));
        if (((State) element.getCustomElementState()).ready) {
            return element;
        }
        Element replacement = element.getOwnerDocument().createElementInternal(element.getNamespaceURI(), element.getPrefix(), element.getLocalName());
        replacement.setCustomElementIs(element.getCustomElementIs());
        HostObject wrapper = page.getBridge().wrap(replacement);
        if (def.name.equals(def.local)) {
            wrapper.setPrototypeOf(page.getBridge().getInterface("HTMLUnknownElement").getPrototype());
        }
        replacement.setCustomElementState(new State(def, wrapper));
        return replacement;
    }

    /** Registers the name and stores the callbacks as observed at definition time. / 이름을 등록하고 정의 시점의 콜백을 저장한다.
     * @param name custom element name / 맞춤 요소 이름
     * @param candidate author constructor / 작성자의 생성자
     * @param options definition options / 정의 옵션 */
    private void define(String name, JsValue candidate, JsValue options) {
        DomBridge bridge = page.getBridge();
        if (!Ops.isConstructor(candidate)) {
            throw JsException.typeError("Expected a custom element constructor");
        }
        if (!Element.isValidCustomElementName(name)) {
            throw bridge.domError(DomException.syntax("Invalid custom element name: " + name));
        }
        if (defining || names.containsKey(name) || constructors.containsKey(candidate)) {
            throw bridge.domError(DomException.notSupported("The custom element is already defined or being defined"));
        }
        JsValue parent = options instanceof JsObject ? ((JsObject) options).get("extends") : Js.UNDEFINED;
        String local = parent.isUndefined() ? name : Ops.toString(parent);
        String iface = parent.isUndefined() ? "HTMLElement" : DomInterfaces.knownHtmlInterface(local);
        if (iface == null || !parent.isUndefined() && Element.isValidCustomElementName(local)) {
            throw bridge.domError(DomException.notSupported("Unknown or invalid HTML element to extend: " + local));
        }
        JsObject ctor = (JsObject) candidate;
        Definition def;
        defining = true;
        try {
            JsValue prototype = ctor.get("prototype");
            if (!(prototype instanceof JsObject)) {
                throw JsException.typeError("Custom element constructor has no prototype object");
            }
            def = new Definition(name, local, iface, ctor, (JsObject) prototype);
        } finally {
            defining = false;
        }
        names.put(name, def);
        constructors.put(ctor, def);
        upgradeTree(page.getDocument());
        PromiseCapability promise = pending.remove(name);
        if (promise != null) {
            promise.resolve(ctor);
        }
    }

    /** Handles HTMLElement construction for a defined subclass. / 정의된 하위 클래스의 HTMLElement 생성을 처리한다.
     * @param newTarget actual constructor / 실제 생성자
     * @param iface HTML superclass interface / HTML 상위 인터페이스
     * @return element wrapper / 요소 래퍼 */
    private HostObject constructElement(JsObject newTarget, String iface) {
        Definition def = constructors.get(newTarget);
        if (def == null || !iface.equals(def.iface)) {
            throw JsException.typeError("Illegal " + iface + " constructor");
        }
        State state = def.constructing;
        if (state == null) {
            Element element = page.getDocument().createElement(def.local);
            if (!def.name.equals(def.local)) {
                element.setCustomElementIs(def.name);
            }
            HostObject wrapper = page.getBridge().wrap(element);
            state = new State(def, wrapper);
            state.ready = true;
            element.setCustomElementState(state);
        } else if (state.superCalled) {
            throw page.getBridge().domError(DomException.invalidState("HTMLElement was already constructed"));
        }
        state.superCalled = true;
        state.wrapper.setPrototypeOf(Ops.getPrototypeFromConstructor(page.getRealm(), newTarget,
                page.getBridge().getInterface(iface).getPrototype()));
        return state.wrapper;
    }

    /** Finds the definition applicable to an uncustomized element. / 아직 맞춤 상태가 없는 요소에 적용 가능한 정의를 찾는다.
     * @param element candidate / 후보 요소
     * @return applicable definition or null / 적용할 정의 또는 null */
    private Definition definitionFor(Element element) {
        return element.getCustomElementState() == null ? registeredDefinition(element) : null;
    }

    /** Looks up the element's registered name and local name. / 요소의 등록 이름과 로컬 이름으로 정의를 찾는다. */
    private Definition registeredDefinition(Element element) {
        if (!Namespaces.HTML.equals(element.getNamespaceURI())) {
            return null;
        }
        String local = element.getLocalName();
        Definition def = names.get(Element.isValidCustomElementName(local) ? local : element.getCustomElementIs());
        return def != null && def.local.equals(local) ? def : null;
    }

    /** Tests whether the registered definition prevents a shadow root. / 등록한 정의가 섀도 루트를 금지하는지 확인한다. */
    boolean blocksShadow(Element element) {
        Element.CustomElementState state = element.getCustomElementState();
        Definition definition = state instanceof State ? ((State) state).def : registeredDefinition(element);
        return definition != null && definition.noShadow;
    }

    /** Upgrades a stable tree-order list, allowing constructors to edit the tree. / 생성자가 트리를 바꿀 수 있도록 고정한 트리 순서 목록을 업그레이드한다.
     * @param root subtree root / 하위 트리 루트 */
    private void upgradeTree(Node root) {
        List<Element> eligible = new ArrayList<Element>();
        // 업그레이드 전에 후보를 순서대로 확보한다.
        for (Node n = root; n != null; n = Node.nextInShadowIncludingTree(n, root)) {
            if (n instanceof Element && definitionFor((Element) n) != null) {
                eligible.add((Element) n);
            }
        }
        // 앞선 생성자가 이미 업그레이드한 후보는 건너뛴다.
        for (Element element : eligible) {
            Definition def = definitionFor(element);
            if (def != null) {
                upgrade(element, def, false);
            }
        }
    }

    /** Runs the definition's constructor against an existing node. / 기존 노드를 대상으로 정의의 생성자를 실행한다.
     * @param element node to upgrade / 업그레이드 대상 노드
     * @param def registered definition / 등록한 정의
     * @param fresh whether the element is being created by Document / Document가 새 요소를 생성 중인지 여부 */
    private void upgrade(Element element, Definition def, boolean fresh) {
        DomBridge bridge = page.getBridge();
        State state = new State(def, bridge.wrap(element));
        element.setCustomElementState(state);
        State previous = def.constructing;
        def.constructing = state;
        JsObject oldProto = state.wrapper.getPrototypeOf();
        try {
            JsObject result = Ops.construct(def.constructor, Js.NO_ARGS);
            if (result != state.wrapper || !state.superCalled) {
                throw JsException.typeError("Custom element constructor returned a different object");
            }
            if (fresh && (element.getParentNode() != null || element.getFirstChild() != null || element.getAttributes().getLength() != 0)) {
                throw bridge.domError(DomException.notSupported("A new custom element must be empty and detached"));
            }
            state.ready = true;
        } catch (JsException e) {
            state.wrapper.setPrototypeOf(oldProto);
            page.reportError(e);
        } finally {
            def.constructing = previous;
        }
        if (!state.ready) {
            return;
        }
        Runnable finish = beginReactions();
        try {
            NamedAttributeMap attrs = element.getAttributes();
            // 업그레이드 시 이미 있던 관찰 속성을 연결 완료보다 앞서 통지한다.
            for (int i = 0; i < attrs.getLength(); i++) {
                Attr a = attrs.item(i);
                attribute(state, a.getLocalName(), null, a.getValue(), a.getNamespaceURI());
            }
            if (element.isConnected()) {
                enqueue(state, def.connected, Js.NO_ARGS);
            }
        } finally {
            finish.run();
        }
    }

    /** Captures reactions for a document change. / 문서 변경에 해당하는 맞춤 요소 반응을 기록한다.
     * @param record mutation / DOM 변경
     * @param connected whether the mutation occurred in a connected tree / 연결된 트리의 변경인지 여부 */
    void mutated(MutationRecord record, boolean connected) {
        if (constructors.isEmpty()) {
            return;
        }
        if (record.getType() == MutationRecord.ATTRIBUTES && record.getTarget() instanceof Element) {
            Element element = (Element) record.getTarget();
            State state = (State) element.getCustomElementState();
            if (state != null && state.ready) {
                String name = record.getAttributeName();
                String ns = record.getAttributeNamespace();
                attribute(state, name, record.getOldValue(), element.getAttributeNS(ns, name), ns);
            }
        } else if (record.getType() == MutationRecord.CHILD_LIST && connected) {
            treeConnection(record.getRemovedNodes(), false);
            treeConnection(record.getAddedNodes(), true);
        }
    }

    /** Records connection changes for the inclusive descendants. / 루트를 포함한 자손의 연결 상태 변경을 기록한다.
     * @param roots changed roots / 변경한 루트
     * @param added true for insertion / 삽입이면 true */
    private void treeConnection(List<Node> roots, boolean added) {
        // 추가되거나 제거된 루트 각각의 하위 트리를 순서대로 방문한다.
        for (Node root : roots) {
            for (Node n = root; n != null; n = Node.nextInShadowIncludingTree(n, root)) {
                if (!(n instanceof Element)) {
                    continue;
                }
                final Element element = (Element) n;
                State state = (State) element.getCustomElementState();
                if (state != null && state.ready) {
                    enqueue(state, added ? state.def.connected : state.def.disconnected, Js.NO_ARGS);
                } else if (added && definitionFor(element) != null) {
                    submitReaction(new Runnable() {
                        /** Applies the definition when the DOM operation finishes. / DOM 연산이 끝나면 정의를 적용한다. */
                        public void run() {
                            Definition def = definitionFor(element);
                            if (def != null) {
                                upgrade(element, def, false);
                            }
                        }
                    });
                }
            }
        }
    }

    /** Queues an observed attribute change with the original values. / 관찰 속성의 변경을 당시 값과 함께 예약한다.
     * @param state custom element state / 맞춤 요소 상태
     * @param name attribute local name / 속성 로컬 이름
     * @param old old value / 이전 값
     * @param value new value / 새 값
     * @param ns namespace / 이름공간 */
    private void attribute(State state, String name, String old, String value, String ns) {
        if (state.def.observed.contains(name)) {
            DomBridge bridge = page.getBridge();
            enqueue(state, state.def.attribute, new JsValue[] { Js.str(name), bridge.toJs(old), bridge.toJs(value), bridge.toJs(ns) });
        }
    }

    /** Queues a lifecycle reaction after the mutation. / DOM 변경 뒤 생명 주기 반응을 예약한다.
     * @param state custom element state / 맞춤 요소 상태
     * @param callback registered callback / 등록된 콜백
     * @param args callback arguments / 콜백 인수 */
    private void enqueue(final State state, final JsValue callback, final JsValue[] args) {
        if (callback.isUndefined()) {
            return;
        }
        state.reactions.addLast(new Runnable() {
            /** Invokes the lifecycle callback and reports script errors. / 생명 주기 콜백을 실행하고 스크립트 오류를 보고한다. */
            public void run() {
                try {
                    Ops.call(callback, state.wrapper, args);
                } catch (JsException e) {
                    page.reportError(e);
                }
            }
        });
        submitReaction(state.deliverReactions);
    }

    /** Dispatches a reaction with the current DOM operation or on the backup queue. / 현재 DOM 연산 또는 보조 큐에 반응을 등록한다.
     * @param reaction the queued reaction / 예약할 반응 */
    private void submitReaction(Runnable reaction) {
        if (currentReactions != null) {
            currentReactions.add(reaction);
            return;
        }
        backupReactions.addLast(reaction);
        if (backupScheduled) {
            return;
        }
        backupScheduled = true;
        page.getRealm().enqueueJob(new Runnable() {
            /** Flushes the backup queue in one microtask. / 한 마이크로태스크에서 보조 큐를 처리한다. */
            public void run() {
                try {
                    // 콜백 중에 보조 큐에 추가된 요소도 같은 검사점에서 처리한다.
                    while (!backupReactions.isEmpty()) {
                        backupReactions.removeFirst().run();
                    }
                } finally {
                    backupScheduled = false;
                }
            }
        });
    }

    /** Opens a nested DOM reaction scope. / 중첩 가능한 DOM 반응 범위를 연다.
     * @return operation that closes and processes the scope / 범위를 닫고 처리하는 동작 */
    private Runnable beginReactions() {
        final List<Runnable> previous = currentReactions;
        final List<Runnable> queue = new ArrayList<Runnable>();
        currentReactions = queue;
        return new Runnable() {
            /** Processes reactions after restoring the caller's scope. / 호출자의 범위를 복구하고 반응을 처리한다. */
            public void run() {
                currentReactions = previous;
                // DOM 연산이 끝나면 호출자에게 반환하기 전에 반응을 순서대로 수행한다.
                for (Runnable reaction : queue) {
                    reaction.run();
                }
            }
        };
    }

    /** Gets a callable lifecycle callback or the absent value. / 호출 가능한 생명 주기 콜백 또는 생략 값을 얻는다.
     * @param proto constructor prototype / 생성자 프로토타입
     * @param name callback name / 콜백 이름
     * @return callback value / 콜백 값 */
    private static JsValue callback(JsObject proto, String name) {
        JsValue value = proto.get(name);
        if (!value.isUndefined() && !value.isCallable()) {
            throw JsException.typeError(name + " is not callable");
        }
        return value;
    }

    /** Definition data captured for one name. / 한 이름의 정의 자료. */
    private final class Definition {
        /** Registration name. / 등록 이름. */
        final String name;
        /** Underlying local name, which differs for customized built-ins. / 기저 로컬 이름. 내장 확장이면 등록 이름과 다르다. */
        final String local;
        /** HTML superclass interface selected by the local name. / 로컬 이름이 선택한 HTML 상위 인터페이스. */
        final String iface;
        /** Author constructor. / 작성자 생성자. */
        final JsObject constructor;
        /** Callback after connection. / 연결 뒤 콜백. */
        final JsValue connected;
        /** Callback after removal. / 제거 뒤 콜백. */
        final JsValue disconnected;
        /** Callback after document adoption. / 문서 입양 뒤 콜백. */
        final JsValue adopted;
        /** Callback for an observed attribute. / 관찰 속성 콜백. */
        final JsValue attribute;
        /** Attribute local names captured at definition time. / 정의 때 저장한 로컬 속성 이름. */
        final Set<String> observed = new HashSet<String>();
        /** Whether the constructor disables shadow attachment. / 생성자가 섀도 루트 생성을 금지하는지 여부. */
        final boolean noShadow;
        /** Candidate supplied by an in-progress upgrade. / 업그레이드 중 제공한 후보. */
        State constructing;

        /** Captures the definition and its observable properties. / 정의와 정의의 관찰 가능한 속성을 보관한다. */
        Definition(String name, String local, String iface, JsObject ctor, JsObject proto) {
            this.name = name;
            this.local = local;
            this.iface = iface;
            constructor = ctor;
            connected = callback(proto, "connectedCallback");
            disconnected = callback(proto, "disconnectedCallback");
            adopted = callback(proto, "adoptedCallback");
            attribute = callback(proto, "attributeChangedCallback");
            if (!attribute.isUndefined()) {
                JsValue list = ctor.get("observedAttributes");
                if (!list.isUndefined()) {
                    JsObject iterator = IteratorHelper.getIterator(page.getRealm(), list);
                    // 작성자가 제공한 순회 값 각각을 속성 이름으로 변환한다.
                    for (JsObject item = IteratorHelper.step(iterator); item != null; item = IteratorHelper.step(iterator)) {
                        observed.add(Ops.toString(IteratorHelper.value(item)));
                    }
                }
            }
            boolean disablesShadow = false;
            JsValue features = ctor.get("disabledFeatures");
            if (!features.isUndefined()) {
                JsObject values = IteratorHelper.getIterator(page.getRealm(), features);
                // 비활성 기능 목록을 끝까지 변환하며 섀도 루트가 금지되었는지 확인한다.
                for (JsObject value = IteratorHelper.step(values); value != null; value = IteratorHelper.step(values)) {
                    if ("shadow".equals(Ops.toString(IteratorHelper.value(value)))) {
                        disablesShadow = true;
                    }
                }
            }
            noShadow = disablesShadow;
        }
    }

    /** Lifetime state retained by an element, including script-defined own properties. / 요소가 유지하는 상태와 스크립트가 정의한 자체 속성. */
    private final class State implements Element.CustomElementState {
        /** Registered definition. / 등록한 정의. */
        final Definition def;
        /** Stable wrapper of this element. / 이 요소의 안정적인 래퍼. */
        final HostObject wrapper;
        /** Whether the superclass has been called. / 상위 생성자 호출 여부. */
        boolean superCalled;
        /** Whether lifecycle reactions can run. / 생명 주기 반응 실행 여부. */
        boolean ready;
        /** Reactions already queued for this element across operation scopes. / 연산 범위에 걸쳐 이 요소에 예약된 반응. */
        final Deque<Runnable> reactions = new ArrayDeque<Runnable>();
        /** Drains this element's reactions when it is reached in an operation queue. / 연산 큐에서 이 요소 차례에 반응을 전달한다. */
        final Runnable deliverReactions = new Runnable() {
            /** Keeps pending reactions ahead of newer reentrant ones. / 대기 중인 반응을 새로운 재진입 반응보다 먼저 전달한다. */
            public void run() {
                // 재진입 연산에서 같은 요소를 처리해도 오래된 반응을 먼저 꺼낸다.
                while (!reactions.isEmpty()) {
                    reactions.removeFirst().run();
                }
            }
        };

        /** Binds definition and element identity. / 정의와 요소의 동일성을 연결한다. */
        State(Definition def, HostObject wrapper) {
            this.def = def;
            this.wrapper = wrapper;
        }

        /** Queues the adopted callback in the owning realm. / 소유 렐름에 입양 콜백을 올린다. */
        public void adopted(Document oldDocument, Document newDocument) {
            if (ready && !def.adopted.isUndefined()) {
                DomBridge bridge = page.getBridge();
                enqueue(this, def.adopted, new JsValue[] { bridge.toJs(oldDocument), bridge.toJs(newDocument) });
            }
        }
    }
}
