package org.duckdns.hjow.swingwebpanel.js.dom;

import org.duckdns.hjow.swingwebpanel.dom.DomRectReadOnly;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;

/** SVG viewport queries and root compatibility operations. / SVG 뷰포트 조회와 루트 호환 연산. */
final class SvgViewportBindings {
    /** Millimeters per reference pixel when physical dimensions are unknown. / 기기의 물리 치수를 모를 때의 기준 픽셀당 밀리미터. */
    private static final double MILLIMETERS_PER_PIXEL = 25.4 / 96;

    /** The DOM bridge that owns element and geometry wrappers. / 요소와 기하의 래퍼를 소유한 DOM 브리지. */
    private final DomBridge bridge;
    /** The host SVG viewport measurements, when available. / 사용 가능한 경우 호스트의 SVG 뷰포트 치수. */
    private final HostEnvironment environment;

    /** Creates the bindings for one SVG realm. / 한 SVG 렐름의 바인딩을 만든다. */
    SvgViewportBindings(DomBridge bridge, HostEnvironment environment) {
        this.bridge = bridge;
        this.environment = environment;
    }

    /** Installs the legacy viewport properties and SVG 2 compatibility methods. / 레거시 뷰포트 속성과 SVG 2 호환 메서드를 설치한다. */
    void install(JsObject svgElement, JsObject graphics, JsObject root) {
        ancestor(svgElement, "viewportElement", false, false);
        ancestor(graphics, "nearestViewportElement", true, false);
        ancestor(graphics, "farthestViewportElement", true, true);
        JsRealm realm = bridge.getRealm();
        root.defineAccessor("viewport", realm.newFunction("get viewport", 0, new NativeFunction.Call() {
            /** Returns a read-only rectangle for the current viewport. / 현재 뷰포트의 읽기 전용 사각형을 반환한다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] arguments) {
                return bridge.toJs(bounds(SvgDomBindings.requireElement(self, true)));
            }
        }), null, true, true);
        for (String name : new String[] {"pixelUnitToMillimeterX", "pixelUnitToMillimeterY", "screenPixelToMillimeterX", "screenPixelToMillimeterY"}) {
            // 가로와 세로 모두 호스트의 CSS 참조 픽셀 길이를 기본으로 제공한다.
            root.defineAccessor(name, realm.newFunction("get " + name, 0, new NativeFunction.Call() {
                /** Returns the physical fallback for the reference pixel. / 기준 픽셀의 물리 길이 기본값을 반환한다. */
                public JsValue call(JsRealm realm, JsValue self, JsValue[] arguments) {
                    SvgDomBindings.requireElement(self, true);
                    return Js.num(MILLIMETERS_PER_PIXEL);
                }
            }), null, true, true);
        }
        reflect(root, "contentScriptType", "application/ecmascript");
        reflect(root, "contentStyleType", "text/css");
        root.defineData("deselectAll", realm.newFunction("deselectAll", 0, new NativeFunction.Call() {
            /** Removes all ranges from the containing document selection. / 포함 문서의 선택에서 모든 범위를 없앤다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] arguments) {
                SvgDomBindings.requireElement(self, true).getOwnerDocument().getSelection().removeAllRanges();
                return Js.UNDEFINED;
            }
        }), true, true, true);
        redraw(root, "suspendRedraw", true, true);
        redraw(root, "unsuspendRedraw", true, false);
        redraw(root, "unsuspendRedrawAll", false, false);
        redraw(root, "forceRedraw", false, false);
    }

    /** Publishes one viewport ancestor lookup. / 뷰포트 조상 조회 속성 하나를 공개한다. */
    private void ancestor(JsObject prototype, String name, final boolean graphics, final boolean farthest) {
        prototype.defineAccessor(name, bridge.getRealm().newFunction("get " + name, 0, new NativeFunction.Call() {
            /** Finds the requested viewport ancestor of a checked receiver. / 검증한 수신자의 지정된 뷰포트 조상을 구한다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] arguments) {
                Element element = SvgDomBindings.requireElement(self, false);
                if (graphics && !SvgDomBindings.isGraphics(element.getLocalName())) {
                    throw JsException.typeError("An SVGGraphicsElement is required");
                }
                if (!farthest) {
                    for (Element parent = element.getParentElement(); parent != null; parent = parent.getParentElement()) { // 뷰포트를 만든 첫 SVG 조상을 찾는다.
                        if (establishesViewport(parent)) {
                            return bridge.toJs(parent);
                        }
                    }
                    return Js.NULL;
                }
                Element outer = null;
                for (Element parent = SvgDomBindings.ownerOf(element); parent != null; parent = SvgDomBindings.ownerOf(parent)) { // 가장 바깥 svg 조상을 찾는다.
                    outer = parent;
                }
                return bridge.toJs(outer);
            }
        }), null, true, true);
    }

    /** Tests whether an SVG ancestor can establish an SVG viewport. / SVG 조상이 SVG 뷰포트를 만드는 요소인지 확인한다. */
    private static boolean establishesViewport(Element element) {
        String name = element.getLocalName();
        return Namespaces.SVG.equals(element.getNamespaceURI())
                && ("svg".equals(name) || "symbol".equals(name) || "marker".equals(name) || "pattern".equals(name) || "foreignObject".equals(name));
    }

    /** Reads the layout dimensions or resolves the nested viewport's animated lengths. / 레이아웃 치수 또는 중첩 뷰포트의 애니메이션 길이를 구한다. */
    private DomRectReadOnly bounds(Element svg) {
        if (environment != null && SvgDomBindings.ownerOf(svg) == null) {
            double[] viewport = environment.getSvgViewport(svg);
            if (viewport != null && viewport.length >= 11) {
                return new DomRectReadOnly(viewport[9], viewport[10], viewport[0], viewport[1]);
            }
        }
        return new DomRectReadOnly(length(svg, "x", "0"), length(svg, "y", "0"),
                Math.max(0, length(svg, "width", "100%")), Math.max(0, length(svg, "height", "100%")));
    }

    /** Resolves one viewport dimension in the containing coordinate system. / 포함 좌표계에서 뷰포트 치수 하나를 구한다. */
    private double length(Element svg, String name, String initial) {
        return new SvgAnimatedLength(svg, name, environment, initial).getAnimVal().getValue();
    }

    /** Reflects a legacy SVG root content type declaration. / 레거시 SVG 루트 콘텐츠 유형 선언을 반영한다. */
    private void reflect(JsObject prototype, final String name, final String initial) {
        JsRealm realm = bridge.getRealm();
        prototype.defineAccessor(name, realm.newFunction("get " + name, 0, new NativeFunction.Call() {
            /** Returns the declared content type or its default. / 선언한 콘텐츠 유형이나 기본값을 반환한다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] arguments) {
                String value = SvgDomBindings.requireElement(self, true).getAttributeNS(null, name);
                return Js.str(value == null ? initial : value);
            }
        }), realm.newFunction("set " + name, 1, new NativeFunction.Call() {
            /** Updates the attribute of this root. / 이 루트의 속성을 바꾼다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] arguments) {
                SvgDomBindings.requireElement(self, true).setAttributeNS(null, name, Ops.toString(Js.arg(arguments, 0)));
                return Js.UNDEFINED;
            }
        }), true, true);
    }

    /** Installs a deprecated redraw operation following the SVG 2 no-effect behavior. / SVG 2의 무효과 동작에 맞춰 폐기 예정인 다시 그리기 연산을 설치한다. */
    private void redraw(JsObject prototype, String name, final boolean argument, final boolean suspend) {
        prototype.defineData(name, bridge.getRealm().newFunction(name, argument ? 1 : 0, new NativeFunction.Call() {
            /** Checks the receiver and argument before returning the compatibility result. / 호환 결과를 돌려주기 전에 수신자와 인수를 검사한다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] arguments) {
                SvgDomBindings.requireElement(self, true);
                if (argument) {
                    if (arguments.length == 0) {
                        throw JsException.typeError("The redraw argument is required");
                    }
                    Ops.toUint32(arguments[0]);
                }
                return suspend ? Js.num(1) : Js.UNDEFINED;
            }
        }), true, true, true);
    }
}
