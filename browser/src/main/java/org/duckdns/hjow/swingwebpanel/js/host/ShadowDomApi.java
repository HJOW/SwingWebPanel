package org.duckdns.hjow.swingwebpanel.js.host;

import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Node;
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
                    return bridge.wrap(element.attachShadow(mode, delegatesFocus, slotAssignment, clonable, serializable, false));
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
    }

    /** Converts a dictionary argument to an object. / 사전 인수를 객체로 변환한다. */
    private static JsObject dictionary(JsValue options) {
        if (!(options instanceof JsObject)) {
            throw JsException.typeError("Shadow DOM options must be an object");
        }
        return (JsObject) options;
    }
}
