package org.duckdns.hjow.swingwebpanel.js.dom;

import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.dom.SvgAnimatedScalar.Kind;
import org.duckdns.hjow.swingwebpanel.js.dom.SvgElementReflections.Reflector;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;

/** Defines SVG element types and their reflected scalar geometry and presentation attributes. / SVG 요소 타입과 기하 및 표현 스칼라 속성의 반영을 정의한다. */
final class SvgMoreElements {
    /** Element name, interface name and parent. / 요소 이름, 인터페이스 이름과 부모. */
    private static final String[][] ELEMENTS = {
        {"defs", "SVGDefsElement", "SVGGraphicsElement"}, {"desc", "SVGDescElement", "SVGElement"},
        {"title", "SVGTitleElement", "SVGElement"}, {"metadata", "SVGMetadataElement", "SVGElement"},
        {"symbol", "SVGSymbolElement", "SVGGraphicsElement"}, {"marker", "SVGMarkerElement", "SVGElement"},
        {"linearGradient", "SVGLinearGradientElement", "SVGGradientElement"}, {"radialGradient", "SVGRadialGradientElement", "SVGGradientElement"},
        {"stop", "SVGStopElement", "SVGElement"}, {"pattern", "SVGPatternElement", "SVGElement"}, {"clipPath", "SVGClipPathElement", "SVGElement"},
        {"mask", "SVGMaskElement", "SVGElement"}, {"view", "SVGViewElement", "SVGElement"},
        {"script", "SVGScriptElement", "SVGElement"}, {"style", "SVGStyleElement", "SVGElement"},
        {"text", "SVGTextElement", "SVGTextPositioningElement"}, {"tspan", "SVGTSpanElement", "SVGTextPositioningElement"},
        {"textPath", "SVGTextPathElement", "SVGTextContentElement"}, {"tref", "SVGTRefElement", "SVGTextPositioningElement"},
        {"altGlyph", "SVGAltGlyphElement", "SVGTextPositioningElement"}, {"altGlyphDef", "SVGAltGlyphDefElement", "SVGElement"},
        {"altGlyphItem", "SVGAltGlyphItemElement", "SVGElement"}, {"glyphRef", "SVGGlyphRefElement", "SVGElement"},
        {"cursor", "SVGCursorElement", "SVGElement"}, {"color-profile", "SVGColorProfileElement", "SVGElement"},
        {"animate", "SVGAnimateElement", "SVGAnimationElement"}, {"animateColor", "SVGAnimateColorElement", "SVGAnimationElement"},
        {"animateMotion", "SVGAnimateMotionElement", "SVGAnimationElement"}, {"animateTransform", "SVGAnimateTransformElement", "SVGAnimationElement"},
        {"set", "SVGSetElement", "SVGAnimationElement"}, {"mpath", "SVGMPathElement", "SVGElement"},
        {"font", "SVGFontElement", "SVGElement"}, {"glyph", "SVGGlyphElement", "SVGElement"}, {"missing-glyph", "SVGMissingGlyphElement", "SVGElement"},
        {"hkern", "SVGHKernElement", "SVGElement"}, {"vkern", "SVGVKernElement", "SVGElement"}, {"font-face", "SVGFontFaceElement", "SVGElement"},
        {"font-face-src", "SVGFontFaceSrcElement", "SVGElement"}, {"font-face-uri", "SVGFontFaceUriElement", "SVGElement"},
        {"font-face-format", "SVGFontFaceFormatElement", "SVGElement"}, {"font-face-name", "SVGFontFaceNameElement", "SVGElement"}
    };
    /** Unit keywords in SVGUnitTypes ordering. / SVGUnitTypes 순서의 단위 키워드. */
    private static final String UNITS = "userSpaceOnUse objectBoundingBox";
    /** Gradient elements to which the shared typed properties apply. / 공용 타입 속성을 적용할 그라디언트 요소. */
    private static final String[] GRADIENTS = {"linearGradient", "radialGradient"};
    /** Text elements to which text measurement settings apply. / 텍스트 측정 설정을 적용할 텍스트 요소. */
    private static final String[] TEXT = {"text", "tspan", "textPath", "tref", "altGlyph"};
    /** DOM bridge of the owning realm. / 소유 렐름의 DOM 브리지. */
    private final DomBridge bridge;
    /** Layout environment for percentage and font units. / 백분율과 글꼴 단위의 배치 환경. */
    private final HostEnvironment environment;

    /** Associates the bindings with a document realm. / 바인딩을 문서 렐름과 연결한다. */
    SvgMoreElements(DomBridge bridge, HostEnvironment environment) {
        this.bridge = bridge;
        this.environment = environment;
    }

    /** Finds an SVG 1.1 or SVG 2 element interface by local name. / 로컬 이름으로 SVG 1.1 또는 SVG 2 요소 인터페이스를 찾는다. */
    static String interfaceFor(String name) {
        for (String[] element : ELEMENTS) { // 로컬 이름은 SVG 정의에 따라 대소문자를 구분한다.
            if (element[0].equals(name)) {
                return element[1];
            }
        }
        return null;
    }

    /** Tells whether the SVG element derives from SVGGraphicsElement. / SVG 요소가 SVGGraphicsElement를 상속하는지 확인한다. */
    static boolean isGraphics(String name) {
        for (String[] element : ELEMENTS) { // 이 목록의 그래픽 계층은 직접 상속하거나 공용 텍스트 인터페이스를 거친다.
            if (element[0].equals(name)) {
                return "SVGGraphicsElement".equals(element[2]) || "SVGTextContentElement".equals(element[2])
                        || "SVGTextPositioningElement".equals(element[2]);
            }
        }
        return false;
    }

    /** Installs concrete element prototypes and reflected values. / 구체 요소 프로토타입과 반영 값을 설치한다. */
    void install() {
        bridge.defineInterface("SVGGradientElement", "SVGElement", Element.class, new String[0]);
        bridge.defineInterface("SVGTextContentElement", "SVGGraphicsElement", Element.class, new String[0]);
        bridge.defineInterface("SVGTextPositioningElement", "SVGTextContentElement", Element.class, new String[0]);
        bridge.defineInterface("SVGAnimationElement", "SVGElement", Element.class, new String[0]);
        for (String[] entry : ELEMENTS) { // 그래디언트·텍스트·애니메이션의 공용 프로토타입에 하위 요소를 붙인다.
            bridge.defineInterface(entry[1], entry[2], Element.class, new String[0]);
        }
        installGeometry();
        installPaint();
        installDocumentElements();
    }

    /** Installs geometry for shapes, viewports and referenced graphical content. / 도형·뷰포트 및 참조 그래픽 콘텐츠의 기하 속성을 설치한다. */
    private void installGeometry() {
        lengths("rect", "0", "x", "y", "width", "height", "rx", "ry");
        lengths("circle", "0", "cx", "cy", "r");
        lengths("ellipse", "0", "cx", "cy", "rx", "ry");
        lengths("line", "0", "x1", "y1", "x2", "y2");
        lengths("image", "0", "x", "y", "width", "height");
        lengths("use", "0", "x", "y", "width", "height");
        lengths("cursor", "0", "x", "y");
        lengths("marker", "0", "refX", "refY");
        lengths("marker", "3", "markerWidth", "markerHeight");
        lengths("symbol", "0", "x", "y", "refX", "refY");
        lengths("symbol", "100%", "width", "height");
        lengths("textPath", "0", "startOffset");
        enumeration("SVGMarkerElement", "markerUnits", "strokeWidth", "userSpaceOnUse strokeWidth", "SVG_MARKERUNITS_", "marker");
        enumeration("SVGTextPathElement", "method", "align", "align stretch", "TEXTPATH_METHODTYPE_", "textPath");
        enumeration("SVGTextPathElement", "spacing", "exact", "auto exact", "TEXTPATH_SPACINGTYPE_", "textPath");
        enumeration("SVGTextContentElement", "lengthAdjust", "spacing", "spacing spacingAndGlyphs", "LENGTHADJUST_", TEXT);
        for (String name : new String[] {"svg", "symbol", "marker", "pattern", "view"}) { // 뷰박스 믹스인을 각 뷰포트 요소에 설치한다.
            if (!"svg".equals(name)) {
                SvgDomBindings.bindViewBox(bridge, prototype(name), name);
            }
            aspectRatio(name);
        }
        aspectRatio("image");
    }

    /** Installs paint-server and clipping attributes. / 페인트 서버와 클리핑 속성을 설치한다. */
    private void installPaint() {
        enumeration("SVGGradientElement", "gradientUnits", "objectBoundingBox", UNITS, "SVG_UNIT_TYPE_", GRADIENTS);
        enumeration("SVGGradientElement", "spreadMethod", "pad", "pad reflect repeat", "SVG_SPREADMETHOD_", GRADIENTS);
        lengths("linearGradient", "0%", "x1", "y1", "y2");
        lengths("linearGradient", "100%", "x2");
        lengths("radialGradient", "50%", "cx", "cy", "r", "fx", "fy");
        lengths("radialGradient", "0%", "fr");
        scalar("SVGStopElement", "offset", Kind.NUMBER, "0", null, "stop");
        enumeration("SVGPatternElement", "patternUnits", "objectBoundingBox", UNITS, "SVG_UNIT_TYPE_", "pattern");
        scalar("SVGPatternElement", "patternContentUnits", Kind.ENUMERATION, "userSpaceOnUse", UNITS.split(" "), "pattern");
        lengths("pattern", "0", "x", "y", "width", "height");
        enumeration("SVGClipPathElement", "clipPathUnits", "userSpaceOnUse", UNITS, "SVG_UNIT_TYPE_", "clipPath");
        enumeration("SVGMaskElement", "maskUnits", "objectBoundingBox", UNITS, "SVG_UNIT_TYPE_", "mask");
        scalar("SVGMaskElement", "maskContentUnits", Kind.ENUMERATION, "userSpaceOnUse", UNITS.split(" "), "mask");
        lengths("mask", "-10%", "x", "y");
        lengths("mask", "120%", "width", "height");
        string("SVGGradientElement", "href", "href", GRADIENTS);
    }

    /** Installs link, stylesheet, script and legacy string reflections. / 링크·스타일시트·스크립트·레거시 문자열 반영을 설치한다. */
    private void installDocumentElements() {
        for (String name : new String[] {"a", "image", "use", "pattern", "textPath", "cursor", "tref", "altGlyph", "glyphRef", "script",
            "mpath", "font-face-uri", "color-profile"}) { // URI 참조 믹스인을 쓰는 각 요소는 href와 레거시 XLink를 읽는다.
            string(SvgDomBindings.elementInterface(name), "href", "href", name);
        }
        string("SVGAElement", "target", "target", "a");
        strings("SVGAElement", "download", "hreflang", "type", "rel");
        strings("SVGStyleElement", "type", "media", "title");
        strings("SVGScriptElement", "type", "crossOrigin");
        strings("SVGImageElement", "crossOrigin");
        strings("SVGAltGlyphElement", "glyphRef", "format");
        strings("SVGGlyphRefElement", "glyphRef", "format");
    }

    /** Returns the native prototype of a named element. / 요소 이름의 네이티브 프로토타입을 반환한다. */
    private JsObject prototype(String name) {
        return bridge.getInterface(SvgDomBindings.elementInterface(name)).getPrototype();
    }

    /** Binds one or more length attributes with identical fallback values. / 같은 기본값을 가진 길이 속성들을 연결한다. */
    private void lengths(String name, String initial, String... attributes) {
        JsObject prototype = prototype(name);
        for (String attribute : attributes) { // 각 속성을 개별 실시간 길이로 공개한다.
            SvgDomBindings.installLength(bridge, prototype, environment, name, attribute, initial);
        }
    }

    /** Installs an SVG enumeration with its symbolic constants. / SVG 열거형을 기호 상수와 함께 설치한다. */
    private void enumeration(String type, String name, String initial, String keywords, String prefix, String... tags) {
        for (String spec : SvgFilterBindings.constants(prefix, keywords)) { // 상수 이름과 값의 대응을 프로토타입·생성자에 정의한다.
            MemberInstaller.install(bridge, bridge.getInterface(type), spec);
        }
        scalar(type, name, Kind.ENUMERATION, initial, keywords.split(" "), tags);
    }

    /** Binds a live SVG scalar. / 실시간 SVG 스칼라를 연결한다. */
    private void scalar(String type, final String name, final Kind kind, final String initial, final String[] keywords, String... tags) {
        SvgElementReflections.install(bridge, bridge.getInterface(type).getPrototype(), name, new Reflector() {
            /** Makes a scalar with the correct SVG value category. / 알맞은 SVG 값 종류의 스칼라를 만든다. */
            Object make(Element owner) {
                return new SvgAnimatedScalar(owner, name, kind, initial, -1, keywords);
            }
        }, tags);
    }

    /** Binds one animated content string. / 애니메이션 콘텐츠 문자열 하나를 연결한다. */
    private void string(String type, String name, final String attribute, String... tags) {
        SvgElementReflections.install(bridge, bridge.getInterface(type).getPrototype(), name, new Reflector() {
            /** Makes the live string value. / 실시간 문자열 값을 만든다. */
            Object make(Element owner) {
                return new SvgDomBindings.AnimatedString(owner, attribute);
            }
        }, tags);
    }

    /** Installs ordinary content string reflectors. / 일반 콘텐츠 문자열 반영을 설치한다. */
    private void strings(String type, String... names) {
        for (String name : names) { // SVG 속성의 대소문자를 유지하고 crossorigin의 XML 이름을 적용한다.
            String attribute = "crossOrigin".equals(name) ? "crossorigin" : name;
            MemberInstaller.install(bridge, bridge.getInterface(type), "r:" + name + ":" + attribute + ":string");
        }
    }

    /** Installs one preserveAspectRatio reflector. / preserveAspectRatio 반영 객체 하나를 설치한다. */
    private void aspectRatio(String name) {
        SvgElementReflections.install(bridge, prototype(name), "preserveAspectRatio", new Reflector() {
            /** Makes the live viewport-alignment value. / 실시간 뷰포트 정렬 값을 만든다. */
            Object make(Element owner) {
                return new SvgAnimatedAspectRatio(owner);
            }
        }, name);
    }
}
