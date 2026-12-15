package org.duckdns.hjow.swingwebpanel.js.dom;

import java.lang.ref.WeakReference;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.js.dom.SvgAnimatedScalar.Kind;

/** Reflects the SVG filter element and each Filter Effects Level 1 primitive interface. / SVG 필터 요소와 Filter Effects Level 1 프리미티브 인터페이스를 반영한다. */
final class SvgFilterBindings {
    /** All filter primitive and auxiliary element names, with their SVG case preserved. / SVG 대소문자를 보존한 모든 필터 프리미티브 및 보조 요소 이름. */
    private static final String[] PRIMITIVES = {"feBlend", "feColorMatrix", "feComponentTransfer", "feComposite", "feConvolveMatrix",
        "feDiffuseLighting", "feDisplacementMap", "feDropShadow", "feFlood", "feGaussianBlur", "feImage", "feMerge",
        "feMorphology", "feOffset", "feSpecularLighting", "feTile", "feTurbulence"};
    /** Color component elements that inherit a shared transfer function prototype. / 전이 함수 프로토타입을 공유하는 색상 성분 요소. */
    private static final String[] FUNCTIONS = {"feFuncR", "feFuncG", "feFuncB", "feFuncA"};
    /** Additional nodes with specialized filter members. / 전문 필터 멤버를 가진 추가 요소. */
    private static final String[] AUXILIARY = {"feMergeNode", "feDistantLight", "fePointLight", "feSpotLight"};
    /** The three edge treatment values in constant order. / 상수 순서대로 배열한 세 가지 경계 처리 값. */
    private static final String EDGE_MODES = "duplicate wrap none";
    /** Realm bridge used for native wrapper identity and error conversion. / 네이티브 래퍼 동일성과 오류 변환에 쓰는 렐름 브리지. */
    private final DomBridge bridge;
    /** The rendered viewport environment when present. / 있는 경우 렌더링 뷰포트 환경. */
    private final HostEnvironment environment;

    /** Provides filter definitions in the current realm. / 현재 렐름에 필터 정의를 제공한다. */
    SvgFilterBindings(DomBridge bridge, HostEnvironment environment) {
        this.bridge = bridge;
        this.environment = environment;
    }

    /** Finds the DOM interface for a named SVG filter element. / 이름으로 SVG 필터 요소의 DOM 인터페이스를 찾는다. */
    static String interfaceFor(String tag) {
        if ("filter".equals(tag)) {
            return "SVGFilterElement";
        }
        if (includes(PRIMITIVES, tag) || includes(FUNCTIONS, tag) || includes(AUXILIARY, tag)) {
            return "SVGFE" + tag.substring(2) + "Element";
        }
        return null;
    }

    /** Tests case-sensitive membership in the SVG element group. / 대소문자를 구분해 SVG 요소 그룹에 포함되는지 확인한다. */
    private static boolean includes(String[] names, String tag) {
        for (String name : names) { // 사양에 정의된 대소문자의 요소 이름만 허용한다.
            if (name.equals(tag)) {
                return true;
            }
        }
        return false;
    }

    /** Installs the filter prototypes, standard attributes and per-element bindings. / 필터 프로토타입과 공통 속성, 요소별 바인딩을 설치한다. */
    void install() {
        SvgAnimatedScalar.install(bridge);
        SvgAnimatedNumbers.install(bridge);
        SvgAnimatedAspectRatio.install(bridge);
        bridge.defineInterface("SVGUnitTypes", null, Object.class, constants("SVG_UNIT_TYPE_", "userSpaceOnUse objectBoundingBox"));

        define("filter", "SVGElement", constants("SVG_UNIT_TYPE_", "userSpaceOnUse objectBoundingBox"));
        installLengths("filter", "-10%", "120%");
        choices("filter", "filterUnits", "objectBoundingBox", "userSpaceOnUse objectBoundingBox");
        choices("filter", "primitiveUnits", "userSpaceOnUse", "userSpaceOnUse objectBoundingBox");
        string("filter", "href", "href");
        installStandardPrimitives();
        installBlending();
        installConvolution();
        installLight();
        installSpatial();
    }

    /** Installs common primitive attributes and auxiliary prototypes. / 공통 프리미티브 속성과 보조 프로토타입을 설치한다. */
    private void installStandardPrimitives() {
        for (String tag : PRIMITIVES) { // 명세의 표준 프리미티브 믹스인 속성을 각 프로토타입에 제공한다.
            define(tag, "SVGElement", new String[0]);
            installLengths(tag, "0%", "100%");
            string(tag, "result", "result");
        }
        for (String tag : AUXILIARY) { // 보조 요소의 다른 상위 관계를 보존한다.
            define(tag, "SVGElement", new String[0]);
        }
        bridge.defineInterface("SVGComponentTransferFunctionElement", "SVGElement", Element.class, new String[0]);
        for (String tag : FUNCTIONS) { // R·G·B·A는 각 인터페이스이면서 공통 타입을 상속한다.
            define(tag, "SVGComponentTransferFunctionElement", new String[0]);
        }
    }

    /** Connects blending, matrix and component transfer. / 블렌딩과 행렬 및 성분 전이를 연결한다. */
    private void installBlending() {
        String blend = "normal multiply screen darken lighten overlay color-dodge color-burn hard-light soft-light difference exclusion hue saturation color luminosity";
        enumeration("feBlend", "mode", "normal", blend, "SVG_FEBLEND_MODE_");
        inputs("feBlend", true);
        enumeration("feColorMatrix", "type", "matrix", "matrix saturate hueRotate luminanceToAlpha", "SVG_FECOLORMATRIX_TYPE_");
        inputs("feColorMatrix", false);
        numberList("feColorMatrix", "values");
        inputs("feComponentTransfer", false);
        String function = "SVGComponentTransferFunctionElement";
        enumeration(function, "type", "identity", "identity table discrete linear gamma", "SVG_FECOMPONENTTRANSFER_TYPE_");
        numberList(function, "tableValues");
        numbers(function, "1", "slope", "amplitude", "exponent");
        numbers(function, "0", "intercept", "offset");
        enumeration("feComposite", "operator", "over", "over in out atop xor arithmetic", "SVG_FECOMPOSITE_OPERATOR_");
        inputs("feComposite", true);
        numbers("feComposite", "0", "k1", "k2", "k3", "k4");
    }

    /** Connects the convolution matrix and its paired integer and float members. / 컨볼루션 행렬과 정수·부동 소수점 쌍 멤버를 연결한다. */
    private void installConvolution() {
        String tag = "feConvolveMatrix";
        inputs(tag, false);
        pair(tag, "order", Kind.INTEGER, "3");
        numberList(tag, "kernelMatrix");
        numbers(tag, "0", "bias");
        numbers(tag, "1", "divisor");
        scalar(tag, "targetX", "targetX", Kind.INTEGER, "1", -1, null);
        scalar(tag, "targetY", "targetY", Kind.INTEGER, "1", -1, null);
        enumeration(tag, "edgeMode", "duplicate", EDGE_MODES, "SVG_EDGEMODE_");
        pair(tag, "kernelUnitLength", Kind.NUMBER, "0");
        scalar(tag, "preserveAlpha", "preserveAlpha", Kind.BOOLEAN, "false", -1, null);
    }

    /** Connects the light-producing nodes and lighting primitives. / 광원 노드와 조명 프리미티브를 연결한다. */
    private void installLight() {
        inputs("feDiffuseLighting", false);
        numbers("feDiffuseLighting", "1", "surfaceScale", "diffuseConstant");
        pair("feDiffuseLighting", "kernelUnitLength", Kind.NUMBER, "0");
        inputs("feSpecularLighting", false);
        numbers("feSpecularLighting", "1", "surfaceScale", "specularConstant", "specularExponent");
        pair("feSpecularLighting", "kernelUnitLength", Kind.NUMBER, "0");
        numbers("feDistantLight", "0", "azimuth", "elevation");
        numbers("fePointLight", "0", "x", "y", "z");
        numbers("feSpotLight", "0", "x", "y", "z", "pointsAtX", "pointsAtY", "pointsAtZ", "limitingConeAngle");
        numbers("feSpotLight", "1", "specularExponent");
    }

    /** Connects the pixel displacement, blur, source, morphology and turbulence interfaces. / 화소 이동·번짐·출처·형태·난류 인터페이스를 연결한다. */
    private void installSpatial() {
        inputs("feDisplacementMap", true);
        numbers("feDisplacementMap", "0", "scale");
        enumeration("feDisplacementMap", "xChannelSelector", "A", "R G B A", "SVG_CHANNEL_");
        choices("feDisplacementMap", "yChannelSelector", "A", "R G B A");
        inputs("feDropShadow", false);
        numbers("feDropShadow", "2", "dx", "dy");
        pair("feDropShadow", "stdDeviation", Kind.NUMBER, "2");
        setStdDeviation("feDropShadow");
        inputs("feGaussianBlur", false);
        pair("feGaussianBlur", "stdDeviation", Kind.NUMBER, "0");
        enumeration("feGaussianBlur", "edgeMode", "none", EDGE_MODES, "SVG_EDGEMODE_");
        setStdDeviation("feGaussianBlur");
        string("feImage", "href", "href");
        string("feImage", "crossOrigin", "crossorigin");
        accessor("feImage", "preserveAspectRatio", new Reflector() {
            /** Creates a reflected image aspect ratio. / 반영된 이미지 가로세로비를 만든다. */
            Object make(Element element) {
                return new SvgAnimatedAspectRatio(element);
            }
        });
        inputs("feMergeNode", false);
        inputs("feMorphology", false);
        enumeration("feMorphology", "operator", "erode", "erode dilate", "SVG_MORPHOLOGY_OPERATOR_");
        pair("feMorphology", "radius", Kind.NUMBER, "0");
        inputs("feOffset", false);
        numbers("feOffset", "0", "dx", "dy");
        inputs("feTile", false);
        pair("feTurbulence", "baseFrequency", Kind.NUMBER, "0");
        scalar("feTurbulence", "numOctaves", "numOctaves", Kind.INTEGER, "1", -1, null);
        numbers("feTurbulence", "0", "seed");
        enumeration("feTurbulence", "stitchTiles", "noStitch", "stitch noStitch", "SVG_STITCHTYPE_");
        enumeration("feTurbulence", "type", "turbulence", "fractalNoise turbulence", "SVG_TURBULENCE_TYPE_");
    }

    /** Allocates a typed native prototype for an SVG filter element. / SVG 필터 요소의 타입 있는 네이티브 프로토타입을 만든다. */
    private void define(String tag, String parent, String[] constants) {
        bridge.defineInterface(interfaceFor(tag), parent, Element.class, constants);
    }

    /** Returns the registered prototype or interface. / 등록한 프로토타입의 인터페이스를 반환한다. */
    private DomBridge.InterfaceInfo info(String tag) {
        return bridge.getInterface(interfaceFor(tag) == null ? tag : interfaceFor(tag));
    }

    /** Installs either filter region or primitive subregion length members. / 필터 영역 또는 프리미티브 하위 영역 길이 멤버를 설치한다. */
    private void installLengths(String tag, String start, String extent) {
        JsObject prototype = info(tag).getPrototype();
        for (String name : new String[] {"x", "y", "width", "height"}) { // 영역의 두 축과 치수를 각각 반영한다.
            SvgDomBindings.installLength(bridge, prototype, environment, tag, name, name.length() == 1 ? start : extent);
        }
    }

    /** Installs the input attributes applicable to an element. / 요소에 해당하는 입력 속성을 설치한다. */
    private void inputs(String tag, boolean second) {
        string(tag, "in1", "in");
        if (second) {
            string(tag, "in2", "in2");
        }
    }

    /** Installs live string reflection. / 실시간 문자열 반영을 설치한다. */
    private void string(String tag, String name, final String attribute) {
        accessor(tag, name, new Reflector() {
            /** Creates the live SVG string for the attribute. / 속성의 실시간 SVG 문자열을 만든다. */
            Object make(Element element) {
                return new SvgDomBindings.AnimatedString(element, attribute);
            }
        });
    }

    /** Installs live number list reflection. / 실시간 숫자 목록 반영을 설치한다. */
    private void numberList(String tag, final String name) {
        accessor(tag, name, new Reflector() {
            /** Creates the live SVG number lists for the property. / 프로퍼티의 실시간 SVG 숫자 목록을 만든다. */
            Object make(Element element) {
                return new SvgAnimatedNumbers(element, name);
            }
        });
    }

    /** Installs scalar number attributes with a shared initial value. / 같은 기본값을 쓰는 스칼라 숫자 속성을 설치한다. */
    private void numbers(String tag, String initial, String... names) {
        for (String name : names) { // 각 숫자가 독립 XML 속성을 읽고 쓴다.
            scalar(tag, name, name, Kind.NUMBER, initial, -1, null);
        }
    }

    /** Installs X and Y accessors backed by one serialized pair. / 직렬화한 쌍 하나로 X·Y 접근자를 설치한다. */
    private void pair(String tag, String attribute, Kind kind, String initial) {
        scalar(tag, attribute + "X", attribute, kind, initial, 0, null);
        scalar(tag, attribute + "Y", attribute, kind, initial, 1, null);
    }

    /** Installs one typed SVG animated scalar reflection. / 타입이 있는 SVG 애니메이션 스칼라 반영을 설치한다. */
    private void scalar(String tag, String name, final String attribute, final Kind kind, final String initial, final int component,
            final String[] keywords) {
        accessor(tag, name, new Reflector() {
            /** Creates the declared kind of live scalar. / 선언한 종류의 실시간 스칼라를 만든다. */
            Object make(Element element) {
                return new SvgAnimatedScalar(element, attribute, kind, initial, component, keywords);
            }
        });
    }

    /** Installs a keyword reflector and constants on the owning interface. / 소유 인터페이스에 키워드 반영과 상수를 설치한다. */
    private void enumeration(String tag, String name, String initial, String keywords, String prefix) {
        DomBridge.InterfaceInfo type = info(tag);
        for (String spec : constants(prefix, keywords)) { // 상수를 생성자와 프로토타입에 같은 숫자로 정의한다.
            MemberInstaller.install(bridge, type, spec);
        }
        choices(tag, name, initial, keywords);
    }

    /** Installs a keyword reflector whose constants are already defined. / 상수가 이미 정의된 키워드 반영을 설치한다. */
    private void choices(String tag, String name, String initial, String keywords) {
        scalar(tag, name, name, Kind.ENUMERATION, initial, -1, keywords.split(" "));
    }

    /** Converts the ordered SVG keywords to DOM bridge constant declarations. / 순서 있는 SVG 키워드를 DOM 브리지 상수 선언으로 변환한다. */
    private static String[] constants(String prefix, String keywords) {
        String[] names = keywords.split(" ");
        String[] result = new String[names.length + 1];
        result[0] = "c:" + prefix + "UNKNOWN=0";
        for (int i = 0; i < names.length; i++) { // 숫자 0은 UNKNOWN이므로 실제 키워드는 1부터 매긴다.
            result[i + 1] = "c:" + prefix + names[i].toUpperCase(Locale.ENGLISH).replace('-', '_') + "=" + (i + 1);
        }
        return result;
    }

    /** Installs the native operation for replacing both standard deviations. / 표준편차 둘을 교체하는 네이티브 연산을 설치한다. */
    private void setStdDeviation(final String tag) {
        info(tag).getPrototype().defineData("setStdDeviation", bridge.getRealm().newFunction("setStdDeviation", 2, new NativeFunction.Call() {
            /** Converts both inputs before writing the attribute. / 속성을 쓰기 전에 인수를 둘 다 변환한다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                Element owner = require(receiver, tag);
                if (args.length < 2) {
                    throw JsException.typeError("setStdDeviation requires two values");
                }
                SvgAnimatedScalar.setPair(owner, "stdDeviation", args[0], args[1]);
                return Js.UNDEFINED;
            }
        }), true, true, true);
    }

    /** Factory of a live filter value. / 실시간 필터 값 생성기. */
    private abstract static class Reflector {
        /** Binds a new value to the owner. / 새 값을 소유 요소에 연결한다. */
        abstract Object make(Element element);
    }

    /** Installs an accessor with a weak cache for identity and a correctly branded receiver. / 동일성을 위한 약한 캐시와 알맞은 브랜드의 수신자를 갖는 접근자를 설치한다. */
    private void accessor(final String tag, String name, final Reflector factory) {
        final Map<Element, WeakReference<Object>> values = new WeakHashMap<Element, WeakReference<Object>>();
        info(tag).getPrototype().defineAccessor(name, bridge.getRealm().newFunction("get " + name, 0, new NativeFunction.Call() {
            /** Returns a stable reflector while the old wrapper is still in use. / 이전 래퍼가 쓰이는 동안 동일한 반영 객체를 돌려준다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                Element element = require(receiver, tag);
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

    /** Validates the exact SVG receiver or one of the transfer function subtypes. / 정확한 SVG 수신자나 전이 함수 하위 타입인지 검증한다. */
    private static Element require(JsValue receiver, String tag) {
        Element element = (Element) DomBridge.targetOf(receiver, Element.class);
        if (element == null || !Namespaces.SVG.equals(element.getNamespaceURI())
                || !(tag.equals(element.getLocalName()) || "SVGComponentTransferFunctionElement".equals(tag)
                        && includes(FUNCTIONS, element.getLocalName()))) {
            throw JsException.typeError("Illegal invocation");
        }
        return element;
    }
}
