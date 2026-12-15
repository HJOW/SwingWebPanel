package org.duckdns.hjow.swingwebpanel.js.host;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.dom.ShadowRoot;
import org.duckdns.hjow.swingwebpanel.dom.ShadowSlots;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;

/** Installs script members whose dictionaries require explicit Web IDL conversion. / Web IDL 사전 변환이 필요한 스크립트 멤버를 설치한다. */
final class ShadowDomApi {
    /** Utility class. / 정적 설치 메서드 전용 클래스. */
    private ShadowDomApi() {
    }

    /** Installs shadow attachment and composed root lookup. / 섀도 루트 생성과 합성 루트 조회를 설치한다. */
    static void install(final PageScripts page, final CustomElements customElements) {
        final DomBridge bridge = page.getBridge();
        JsRealm realm = page.getRealm();
        JsObject elementProto = bridge.getInterface("Element").getPrototype();
        elementProto.defineBuiltin("attachShadow", realm.newFunction("attachShadow", 1, new NativeFunction.Call() {
            /** Creates or claims a shadow root. / 섀도 루트를 새로 만들거나 인수한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Element element = (Element) DomBridge.targetOf(self, Element.class);
                if (element == null) {
                    throw JsException.typeError("Illegal Element invocation");
                }
                JsObject options = dictionary(Js.arg(args, 0));
                boolean clonable = Ops.toBoolean(options.get("clonable"));
                boolean delegatesFocus = Ops.toBoolean(options.get("delegatesFocus"));
                JsValue modeValue = options.get("mode");
                if (modeValue.isUndefined()) {
                    throw JsException.typeError("ShadowRootInit.mode is required");
                }
                String mode = Ops.toString(modeValue);
                if (!("open".equals(mode) || "closed".equals(mode))) {
                    throw JsException.typeError("ShadowRootInit.mode: invalid enumeration value");
                }
                boolean serializable = Ops.toBoolean(options.get("serializable"));
                JsValue slotValue = options.get("slotAssignment");
                String slotAssignment = slotValue.isUndefined() ? "named" : Ops.toString(slotValue);
                if (!("named".equals(slotAssignment) || "manual".equals(slotAssignment))) {
                    throw JsException.typeError("ShadowRootInit.slotAssignment: invalid enumeration value");
                }
                if (customElements.blocksShadow(element)) {
                    throw bridge.domError(DomException.notSupported("The custom element definition disables shadow roots"));
                }
                try {
                    ShadowRoot root = element.attachShadow(mode, delegatesFocus, slotAssignment, clonable, serializable, false);
                    if (root.isConnected()) {
                        page.getEnvironment().shadowTreeChanged();
                    }
                    return bridge.wrap(root);
                } catch (DomException e) {
                    throw bridge.domError(e);
                }
            }
        }));
        JsObject nodeProto = bridge.getInterface("Node").getPrototype();
        nodeProto.defineBuiltin("getRootNode", realm.newFunction("getRootNode", 0, new NativeFunction.Call() {
            /** Resolves the selected tree root. / 선택한 트리의 루트를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Node node = (Node) DomBridge.targetOf(self, Node.class);
                if (node == null) {
                    throw JsException.typeError("Illegal Node invocation");
                }
                JsValue value = Js.arg(args, 0);
                boolean composed = !value.isNullOrUndefined() && Ops.toBoolean(dictionary(value).get("composed"));
                return bridge.wrap(node.getRootNode(composed));
            }
        }));
        installSlots(bridge, realm, page);
    }

    /** Installs assignment queries and the manual assignment operation. / 배정 조회와 수동 배정 연산을 설치한다. */
    private static void installSlots(final DomBridge bridge, JsRealm realm, final PageScripts page) {
        JsObject prototype = bridge.getInterface("HTMLSlotElement").getPrototype();
        prototype.defineBuiltin("assignedNodes", assignedNodesFunction(bridge, realm, "assignedNodes", false));
        prototype.defineBuiltin("assignedElements", assignedNodesFunction(bridge, realm, "assignedElements", true));
        prototype.defineBuiltin("assign", realm.newFunction("assign", 0, new NativeFunction.Call() {
            /** Converts all arguments before modifying manual assignments. / 수동 할당을 변경하기 전에 모든 인수를 변환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Element slot = requireSlot(self);
                List<Node> nodes = new ArrayList<Node>(args.length);
                // Element나 Text가 아닌 인수가 있으면 적용 전에 연산 전체를 중단한다.
                for (JsValue value : args) {
                    Node node = (Node) DomBridge.targetOf(value, Node.class);
                    if (!ShadowSlots.isSlottable(node)) {
                        throw JsException.typeError("HTMLSlotElement.assign requires Element or Text nodes");
                    }
                    nodes.add(node);
                }
                page.shadowSlotsChanged(ShadowSlots.assign(slot, nodes));
                return Js.UNDEFINED;
            }
        }));
    }

    /** Builds a query returning all assigned nodes or just assigned elements. / 배정된 모든 노드나 요소만 반환하는 조회를 만든다. */
    private static JsValue assignedNodesFunction(final DomBridge bridge, JsRealm realm, String name, final boolean elementsOnly) {
        return realm.newFunction(name, 0, new NativeFunction.Call() {
            /** Returns a new array with the selected assignment. / 선택한 할당을 담은 새 배열을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Element slot = requireSlot(self);
                JsValue options = Js.arg(args, 0);
                boolean flatten = !options.isNullOrUndefined() && Ops.toBoolean(dictionary(options).get("flatten"));
                List<JsValue> assigned = new ArrayList<JsValue>();
                // 요소만 요청한 경우 노드 목록에서 요소만 고른다.
                for (Node node : ShadowSlots.assignedNodes(slot, flatten)) {
                    if (!elementsOnly || node instanceof Element) {
                        assigned.add(bridge.wrap(node));
                    }
                }
                return r.newArray(assigned);
            }
        });
    }

    /** Unwraps a genuine HTML slot receiver. / 실제 HTML 슬롯 수신 객체의 래퍼를 푼다. */
    private static Element requireSlot(JsValue self) {
        Element slot = (Element) DomBridge.targetOf(self, Element.class);
        if (!ShadowSlots.isSlot(slot)) {
            throw JsException.typeError("Illegal HTMLSlotElement invocation");
        }
        return slot;
    }

    /** Converts a dictionary argument to an object. / 사전 인수를 객체로 변환한다. */
    private static JsObject dictionary(JsValue options) {
        if (!(options instanceof JsObject)) {
            throw JsException.typeError("Shadow DOM options must be an object");
        }
        return (JsObject) options;
    }
}
