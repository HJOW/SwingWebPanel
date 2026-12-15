package org.duckdns.hjow.swingwebpanel.js.dom;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;

/** Supplies checked, identity-preserving reflection for animated SVG attributes. / 애니메이션 SVG 속성에 검증과 동일성을 갖춘 반영을 제공한다. */
final class SvgElementReflections {
    /** Factory of an attribute reflector. / 속성 반영 생성기. */
    abstract static class Reflector {
        /** Binds a new value to the owner. / 새 값을 소유 요소에 연결한다. */
        abstract Object make(Element element);
    }

    /** Provides static reflection helpers only. / 정적 반영 도우미만 제공한다. */
    private SvgElementReflections() {
    }

    /** Installs an accessor with a weak cache and exact native receiver checks. / 약한 캐시와 정확한 네이티브 수신자 확인을 쓰는 접근자를 설치한다. */
    static void install(final DomBridge bridge, JsObject prototype, String name, final Reflector factory, final String... tags) {
        final Map<Element, WeakReference<Object>> values = new WeakHashMap<Element, WeakReference<Object>>();
        prototype.defineAccessor(name, bridge.getRealm().newFunction("get " + name, 0, new NativeFunction.Call() {
            /** Returns the same reflector while an earlier wrapper is retained. / 이전 래퍼가 보유된 동안 같은 반영 객체를 반환한다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                Element element = require(receiver, tags);
                WeakReference<Object> entry = values.get(element);
                Object value = entry == null ? null : entry.get();
                if (value == null) {
                    value = factory.make(element);
                    values.put(element, new WeakReference<Object>(value));
                }
                return bridge.toJs(value);
            }
        }), null, true, true);
    }

    /** Checks a native receiver's namespace and element name. / 네이티브 수신자의 이름 공간과 요소 이름을 확인한다. */
    static Element require(JsValue receiver, String... tags) {
        Element element = (Element) DomBridge.targetOf(receiver, Element.class);
        if (element != null && Namespaces.SVG.equals(element.getNamespaceURI())) {
            for (String tag : tags) { // DOM IDL 수신자로 등록된 SVG 요소만 허용한다.
                if (tag.equals(element.getLocalName())) {
                    return element;
                }
            }
        }
        throw JsException.typeError("Illegal invocation");
    }
}
