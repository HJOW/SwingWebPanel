package org.duckdns.hjow.swingwebpanel.js.dom;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/**
 * SVG DOM interfaces for inline, parsed and detached element trees.
 * 인라인·파싱·분리 요소 트리를 위한 SVG DOM 인터페이스이다.
 */
final class SvgDomBindings {

    /** Provides only static bindings. 정적 바인딩만 제공한다. */
    private SvgDomBindings() {
    }

    /**
     * Chooses the appropriate interface for an element in the SVG namespace.
     * SVG 이름 공간의 요소에 적합한 인터페이스를 선택한다.
     * @param element the SVG element / SVG 요소
     * @return the interface name / 인터페이스 이름
     */
    static String elementInterface(Element element) {
        return "svg".equals(element.getLocalName()) ? "SVGSVGElement" : "SVGElement";
    }

    /**
     * Installs the SVG prototypes, owner accessor and scoped lookup.
     * SVG 프로토타입, 소유 요소 접근자와 범위를 제한한 검색을 설치한다.
     * @param bridge the realm's DOM bridge / realm의 DOM 브리지
     */
    static void install(final DomBridge bridge) {
        JsRealm realm = bridge.getRealm();
        JsObject element = bridge.defineInterface("SVGElement", "Element", Element.class, new String[0]).getPrototype();
        bridge.defineInterface("SVGGraphicsElement", "SVGElement", Element.class, new String[0]);
        JsObject root = bridge.defineInterface("SVGSVGElement", "SVGGraphicsElement", Element.class, new String[0]).getPrototype();
        installViewBox(bridge, root);
        element.defineAccessor("ownerSVGElement", realm.newFunction("get ownerSVGElement", 0, new NativeFunction.Call() {
            /**
             * Returns the nearest ancestor SVG root. 가장 가까운 조상 SVG 루트를 반환한다.
             * @param r current realm / 현재 realm
             * @param self the SVG receiver / SVG 수신자
             * @param args unused arguments / 사용하지 않는 인수
             * @return the ancestor wrapper or null / 조상 래퍼. 없으면 null
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Element svg = requireElement(self, false);
                // 현재 위치를 기준으로 탐색하여 분리나 이동 이후에도 소유 SVG를 갱신한다.
                for (Element ancestor = svg.getParentElement(); ancestor != null; ancestor = ancestor.getParentElement()) {
                    if (Namespaces.SVG.equals(ancestor.getNamespaceURI()) && "svg".equals(ancestor.getLocalName())) {
                        return bridge.toJs(ancestor);
                    }
                }
                return bridge.toJs(null);
            }
        }), null, true, true);
        root.defineData("getElementById", realm.newFunction("getElementById", 1, new NativeFunction.Call() {
            /**
             * Returns the first descendant with the requested ID. 주어진 ID의 첫 후손 요소를 반환한다.
             * @param r current realm / 현재 realm
             * @param self the SVG root receiver / SVG 루트 수신자
             * @param args the required ID / 필수 ID
             * @return the result wrapper or null / 결과 래퍼. 없으면 null
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Element svg = requireElement(self, true);
                if (args.length == 0) {
                    throw JsException.typeError("getElementById requires an ID");
                }
                String id = Ops.toString(args[0]);
                if (id.length() != 0) {
                    // 루트 자신과 외부 형제는 검색에서 제외하고 겹치는 ID는 트리 순서의 첫 항을 고른다.
                    for (Node n = Node.nextInTree(svg, svg); n != null; n = Node.nextInTree(n, svg)) {
                        if (n instanceof Element && id.equals(((Element) n).getId())) {
                            return bridge.toJs(n);
                        }
                    }
                }
                return bridge.toJs(null);
            }
        }), true, true, true);
    }

    /**
     * Reflects the SVG root's viewBox while preserving live rectangle identity.
     * 실시간 사각형의 동일성을 유지하며 SVG 루트의 viewBox를 반영한다.
     * @param bridge the DOM bridge / DOM 브리지
     * @param root the SVG root prototype / SVG 루트 프로토타입
     */
    private static void installViewBox(final DomBridge bridge, JsObject root) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /**
             * Chooses the wrapper for an animated rectangle.
             * 애니메이션 사각형의 래퍼를 고른다.
             * @param object host object / 호스트 객체
             * @return interface name or null / 인터페이스 이름. 없으면 null
             */
            public String classify(Object object) {
                return object instanceof SvgAnimatedRect ? "SVGAnimatedRect" : null;
            }
        });
        bridge.defineInterface("SVGAnimatedRect", null, SvgAnimatedRect.class, new String[] {"a:baseVal", "a:animVal"});
        final Map<Element, WeakReference<SvgAnimatedRect>> rectangles = new WeakHashMap<Element, WeakReference<SvgAnimatedRect>>();
        root.defineAccessor("viewBox", bridge.getRealm().newFunction("get viewBox", 0, new NativeFunction.Call() {
            /**
             * Returns the cached reflector for this root.
             * 이 루트에 대해 캐시한 반영 객체를 반환한다.
             * @param r current realm / 현재 realm
             * @param self the SVG root receiver / SVG 루트 수신자
             * @param args unused arguments / 사용하지 않는 인수
             * @return the same animated rectangle while retained / 보유 중인 동일한 애니메이션 사각형
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Element owner = requireElement(self, true);
                WeakReference<SvgAnimatedRect> cached = rectangles.get(owner);
                SvgAnimatedRect rect = cached == null ? null : cached.get();
                // 래퍼 또는 사각형을 보유하는 동안 동일성을 유지하고 해제된 트리는 보존하지 않는다.
                if (rect == null) {
                    rect = new SvgAnimatedRect(owner);
                    rectangles.put(owner, new WeakReference<SvgAnimatedRect>(rect));
                }
                return bridge.toJs(rect);
            }
        }), null, true, true);
    }

    /**
     * Validates the host receiver and, if required, its SVG root type.
     * 호스트 수신자를 확인하고 필요한 경우 SVG 루트 타입인지 확인한다.
     * @param value receiver / 수신자
     * @param root whether the receiver must be an SVG root / SVG 루트가 필수인지 여부
     * @return the checked SVG element / 확인한 SVG 요소
     */
    private static Element requireElement(JsValue value, boolean root) {
        Element element = (Element) DomBridge.targetOf(value, Element.class);
        if (element == null || !Namespaces.SVG.equals(element.getNamespaceURI())
                || (root && !"svg".equals(element.getLocalName()))) {
            throw JsException.typeError("Illegal invocation");
        }
        return element;
    }
}
