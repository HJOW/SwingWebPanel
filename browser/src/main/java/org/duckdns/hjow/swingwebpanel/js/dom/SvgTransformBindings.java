package org.duckdns.hjow.swingwebpanel.js.dom;

import org.duckdns.hjow.swingwebpanel.dom.DomMatrix;
import org.duckdns.hjow.swingwebpanel.dom.DomPoint;
import org.duckdns.hjow.swingwebpanel.dom.DomRect;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;

/** Installs SVG transform-list views and detached SVG root value factories. / SVG 변환 목록 뷰와 SVG 루트의 분리 값 생성 메서드를 설치한다. */
final class SvgTransformBindings {
    /** SVG graphics elements exposing transform. / transform을 노출하는 SVG 그래픽 요소. */
    private static final String[] GRAPHICS = {"svg", "g", "a", "switch", "use", "image", "foreignObject", "defs", "symbol",
        "text", "tspan", "textPath", "tref", "altGlyph", "path", "rect", "circle", "ellipse", "line", "polyline", "polygon"};
    /** Mutable list view connected to the content attribute. / 콘텐츠 속성과 연결한 변경 가능 목록 뷰. */
    private final SvgTransformList base;
    /** Read-only list view of the attribute. / 속성의 읽기 전용 목록 뷰. */
    private final SvgTransformList animated;

    /** Associates list views with one element and transform attribute. / 목록 뷰를 요소와 변환 속성 하나에 연결한다. */
    SvgTransformBindings(Element owner, String attribute) {
        base = new SvgTransformList(owner, attribute, false);
        animated = new SvgTransformList(owner, attribute, true);
    }

    /** Returns the writable list view. / 쓰기 가능한 목록 뷰를 반환한다. */
    public SvgTransformList getBaseVal() {
        return base;
    }

    /** Returns the read-only list view. / 읽기 전용 목록 뷰를 반환한다. */
    public SvgTransformList getAnimVal() {
        return animated;
    }

    /** Publishes SVGTransform, SVGTransformList and their native owners. / SVGTransform, SVGTransformList 및 네이티브 소유 요소를 공개한다. */
    static void install(DomBridge bridge) {
        SvgTransformValue.install(bridge);
        SvgTransformList.install(bridge);
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Identifies the animated transform-list interface. / 애니메이션 변환 목록 인터페이스를 식별한다. */
            public String classify(Object target) {
                return target instanceof SvgTransformBindings ? "SVGAnimatedTransformList" : null;
            }
        });
        bridge.defineInterface("SVGAnimatedTransformList", null, SvgTransformBindings.class, new String[] {"a:baseVal", "a:animVal"});
        bind(bridge, "SVGGraphicsElement", "transform", GRAPHICS);
        bind(bridge, "SVGClipPathElement", "transform", "clipPath");
        bind(bridge, "SVGGradientElement", "gradientTransform", "linearGradient", "radialGradient");
        bind(bridge, "SVGPatternElement", "patternTransform", "pattern");
        installFactories(bridge);
    }

    /** Installs a shared live transform attribute accessor. / 공용 실시간 변환 속성 접근자를 설치한다. */
    private static void bind(DomBridge bridge, String type, final String attribute, String... tags) {
        SvgElementReflections.install(bridge, bridge.getInterface(type).getPrototype(), attribute, new SvgElementReflections.Reflector() {
            /** Creates transform-list views for the supplied native element. / 네이티브 요소의 변환 목록 뷰를 만든다. */
            Object make(Element owner) {
                return new SvgTransformBindings(owner, attribute);
            }
        }, tags);
    }

    /** Installs the SVG root factories that return detached objects. / 분리 객체를 생성하는 SVG 루트 메서드를 설치한다. */
    private static void installFactories(final DomBridge bridge) {
        String[] names = {"createSVGLength", "createSVGPoint", "createSVGRect", "createSVGMatrix",
            "createSVGTransform", "createSVGTransformFromMatrix"};
        JsObject root = bridge.getInterface("SVGSVGElement").getPrototype();
        for (final String name : names) { // 모든 생성 메서드가 SVG 루트 수신자를 검증한다.
            root.defineData(name, bridge.getRealm().newFunction(name, 0, new NativeFunction.Call() {
                /** Creates the named, detached SVG value. / 이름으로 지정한 분리 SVG 값을 만든다. */
                public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                    SvgElementReflections.require(receiver, "svg");
                    if ("createSVGLength".equals(name)) {
                        return bridge.toJs(new SvgAnimatedLength(null, "x", null, "0").getBaseVal());
                    }
                    if ("createSVGPoint".equals(name)) {
                        return bridge.toJs(new DomPoint(0, 0, 0, 1));
                    }
                    if ("createSVGRect".equals(name)) {
                        return bridge.toJs(new DomRect(0, 0, 0, 0));
                    }
                    if ("createSVGMatrix".equals(name)) {
                        return bridge.toJs(new DomMatrix());
                    }
                    if ("createSVGTransform".equals(name)) {
                        return bridge.toJs(new SvgTransformValue());
                    }
                    return bridge.toJs(SvgTransformValue.from(MatrixBindings.fromInit2D(Js.arg(args, 0))));
                }
            }), true, true, true);
        }
    }
}
