package org.duckdns.hjow.swingwebpanel.js.dom;

import java.lang.ref.WeakReference;
import java.awt.geom.Rectangle2D;
import java.util.Map;
import java.util.WeakHashMap;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.DomRect;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/**
 * SVG DOM interfaces for inline, parsed and detached element trees.
 * 인라인·파싱·분리 요소 트리를 위한 SVG DOM 인터페이스이다.
 */
final class SvgDomBindings {

    /** Names of supported primitive geometry elements and their DOM interfaces. 지원하는 기본 도형과 해당 DOM 인터페이스의 이름. */
    private static final String[][] SHAPES = {
        {"rect", "SVGRectElement"}, {"circle", "SVGCircleElement"}, {"ellipse", "SVGEllipseElement"}, {"line", "SVGLineElement"},
        {"polyline", "SVGPolylineElement"}, {"polygon", "SVGPolygonElement"}, {"path", "SVGPathElement"}
    };
    /** Group and other graphical element interfaces. 그룹과 기타 그래픽 요소의 인터페이스. */
    private static final String[][] GRAPHICS = {
        {"svg", "SVGSVGElement"}, {"g", "SVGGElement"}, {"a", "SVGAElement"}, {"switch", "SVGSwitchElement"},
        {"use", "SVGUseElement"}, {"image", "SVGImageElement"}, {"foreignObject", "SVGForeignObjectElement"}
    };

    /** Live string attribute of one SVG element. / SVG 요소 하나의 실시간 문자열 속성. */
    static final class AnimatedString {
        /** The owning SVG element. / 문자열 속성을 소유한 SVG 요소. */
        private final Element owner;
        /** The reflected attribute name. / 반영할 속성 이름. */
        private final String attribute;

        /**
         * Binds a string attribute of one element. / 요소 하나의 문자열 속성을 연결한다.
         * @param owner the SVG element / SVG 요소
         * @param attribute the content attribute / 콘텐츠 속성
         */
        AnimatedString(Element owner, String attribute) {
            this.owner = owner;
            this.attribute = attribute;
        }

        /**
         * Returns the current attribute. / 현재 속성 값을 반환한다.
         * @return the value or empty string / 값 또는 빈 문자열
         */
        public String getBaseVal() {
            String value = owner.getAttributeNS(null, attribute);
            if (value == null && "href".equals(attribute)) {
                value = owner.getAttributeNS(Namespaces.XLINK, "href");
            }
            return value == null ? "" : value;
        }

        /**
         * Sets the reflected content attribute. / 반영하는 콘텐츠 속성을 설정한다.
         * @param value the attribute string / 속성 문자열
         */
        public void setBaseVal(String value) {
            owner.setAttributeNS(null, attribute, value);
        }

        /**
         * Gets the static attribute value used without animation. / 애니메이션이 없을 때 쓰는 정적 속성 값을 반환한다.
         * @return the current string / 현재 문자열
         */
        public String getAnimVal() {
            return getBaseVal();
        }
    }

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
        return elementInterface(element.getLocalName());
    }

    /** Resolves a local SVG element name to its installed interface. / SVG 로컬 요소 이름을 설치된 인터페이스로 해석한다. */
    static String elementInterface(String name) {
        // 그래픽 요소 이름은 SVG 대소문자 규칙에 따라 정확히 일치시킨다.
        for (String[] entry : GRAPHICS) {
            if (entry[0].equals(name)) {
                return entry[1];
            }
        }
        // 일반 그래픽 요소에 없으면 기하 도형 목록에서 같은 이름을 찾는다.
        for (String[] entry : SHAPES) {
            if (entry[0].equals(name)) {
                return entry[1];
            }
        }
        String filter = SvgFilterBindings.interfaceFor(name);
        if (filter != null) {
            return filter;
        }
        String declared = SvgMoreElements.interfaceFor(name);
        return declared == null ? "SVGElement" : declared;
    }

    /**
     * Installs the SVG prototypes, owner accessor and scoped lookup.
     * SVG 프로토타입, 소유 요소 접근자와 범위를 제한한 검색을 설치한다.
     * @param bridge the realm's DOM bridge / realm의 DOM 브리지
     * @param env the page's metrics or null / 페이지 치수 공급자. 없으면 null
     */
    static void install(final DomBridge bridge, HostEnvironment env) {
        JsRealm realm = bridge.getRealm();
        JsObject element = bridge.defineInterface("SVGElement", "Element", Element.class,
                new String[] {"r:tabIndex:tabindex:int-1", "r:nonce::string", "r:autofocus::bool"}).getPrototype();
        JsObject graphics = bridge.defineInterface("SVGGraphicsElement", "SVGElement", Element.class, new String[0]).getPrototype();
        bridge.defineInterface("SVGGeometryElement", "SVGGraphicsElement", Element.class, new String[0]);
        installInterfaces(bridge, "SVGGraphicsElement", GRAPHICS);
        installInterfaces(bridge, "SVGGeometryElement", SHAPES);
        JsObject root = bridge.getInterface("SVGSVGElement").getPrototype();
        installBounds(bridge, graphics);
        new SvgCoordinateQueries(bridge, env).install(graphics);
        new SvgViewportBindings(bridge, env).install(element, graphics, root);
        installClassName(bridge, element);
        installViewBox(bridge, root);
        installLengths(bridge, root, env);
        JsObject foreign = bridge.getInterface("SVGForeignObjectElement").getPrototype();
        for (String name : new String[] {"x", "y", "width", "height"}) { // HTML 콘텐츠 사각형의 실시간 SVG 치수를 반영한다.
            installLength(bridge, foreign, env, "foreignObject", name, "0");
        }
        new SvgFilterBindings(bridge, env).install();
        new SvgMoreElements(bridge, env).install();
        new SvgAnimationBindings(bridge, env).install(root);
        SvgAnimatedAngle.install(bridge);
        new SvgGeometryQueries(bridge).install();
        SvgPointList.install(bridge);
        SvgTransformBindings.install(bridge);
        new SvgTextQueries(bridge).install(env);
        element.defineAccessor("ownerSVGElement", realm.newFunction("get ownerSVGElement", 0, new NativeFunction.Call() {
            /**
             * Returns the nearest ancestor SVG root. 가장 가까운 조상 SVG 루트를 반환한다.
             * @param r current realm / 현재 realm
             * @param self the SVG receiver / SVG 수신자
             * @param args unused arguments / 사용하지 않는 인수
             * @return the ancestor wrapper or null / 조상 래퍼. 없으면 null
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return bridge.toJs(ownerOf(requireElement(self, false)));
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
     * Installs element interfaces with a common parent prototype. 같은 상위 프로토타입을 쓰는 요소 인터페이스를 설치한다.
     * @param bridge DOM bridge / DOM 브리지
     * @param parent parent prototype name / 상위 프로토타입 이름
     * @param interfaces element and interface names / 요소·인터페이스 이름
     */
    private static void installInterfaces(DomBridge bridge, String parent, String[][] interfaces) {
        // 각 SVG 이름에 해당하는 인터페이스를 같은 상위 프로토타입에 붙인다.
        for (String[] entry : interfaces) {
            bridge.defineInterface(entry[1], parent, Element.class, new String[0]);
        }
    }

    /**
     * Installs the renderer-backed bounding box query. 렌더러를 사용하는 경계 상자 조회를 설치한다.
     * @param bridge DOM bridge / DOM 브리지
     * @param graphics prototype for graphical SVG elements / 그래픽 SVG 요소의 프로토타입
     */
    private static void installBounds(final DomBridge bridge, JsObject graphics) {
        graphics.defineData("getBBox", bridge.getRealm().newFunction("getBBox", 0, new NativeFunction.Call() {
            /**
             * Returns the current object geometry in SVG user units.
             * SVG 사용자 단위의 현재 객체 기하를 반환한다.
             * @param r current realm / 현재 realm
             * @param self graphical SVG element / 그래픽 SVG 요소
             * @param args options, currently using the default object geometry / 옵션. 현재는 기본 객체 기하를 사용함
             * @return a new rectangle / 새 사각형
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Element svg = requireElement(self, false);
                if (!isGraphics(svg.getLocalName())) {
                    throw JsException.typeError("Illegal invocation");
                }
                try {
                    Rectangle2D box = SvgImage.boundsOf(svg);
                    return bridge.toJs(box == null ? new DomRect(0, 0, 0, 0) : new DomRect(box.getX(), box.getY(), box.getWidth(), box.getHeight()));
                } catch (MediaException failure) {
                    throw bridge.domError(DomException.invalidState(failure.getMessage()));
                }
            }
        }), true, true, true);
    }

    /** Identifies the SVG graphical elements by their native element type. / SVG 그래픽 요소를 네이티브 요소 타입으로 판별한다. */
    static boolean isGraphics(String name) {
        for (String[] entry : GRAPHICS) { // 그래픽 기본 인터페이스의 대상인지 확인한다.
            if (entry[0].equals(name)) {
                return true;
            }
        }
        for (String[] entry : SHAPES) { // 기하 요소도 SVGGraphicsElement를 상속한다.
            if (entry[0].equals(name)) {
                return true;
            }
        }
        return SvgMoreElements.isGraphics(name);
    }

    /**
     * Finds the nearest ancestor SVG viewport element. 가장 가까운 조상 SVG 뷰포트 요소를 찾는다.
     * @param svg the SVG element / SVG 요소
     * @return the nearest ancestor SVG root or null / 가장 가까운 조상 SVG 루트. 없으면 null
     */
    static Element ownerOf(Element svg) {
        // 현재 위치를 기준으로 탐색하여 분리나 이동 이후에도 소유 SVG를 갱신한다.
        for (Element ancestor = svg.getParentElement(); ancestor != null; ancestor = ancestor.getParentElement()) {
            if (Namespaces.SVG.equals(ancestor.getNamespaceURI()) && "svg".equals(ancestor.getLocalName())) {
                return ancestor;
            }
        }
        return null;
    }

    /**
     * Replaces the generic class string accessor with SVG's live animated string.
     * 일반 class 문자열 접근자를 SVG의 실시간 애니메이션 문자열로 바꾼다.
     * @param bridge DOM bridge / DOM 브리지
     * @param prototype SVG element prototype / SVG 요소 프로토타입
     */
    private static void installClassName(final DomBridge bridge, JsObject prototype) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /**
             * Chooses the wrapper for the class attribute. class 특성의 래퍼를 고른다.
             * @param target the host object / 호스트 객체
             * @return interface name or null / 인터페이스 이름. 없으면 null
             */
            public String classify(Object target) {
                return target instanceof AnimatedString ? "SVGAnimatedString" : null;
            }
        });
        bridge.defineInterface("SVGAnimatedString", null, AnimatedString.class, new String[] {"a:baseVal=", "a:animVal"});
        final Map<Element, WeakReference<AnimatedString>> classes = new WeakHashMap<Element, WeakReference<AnimatedString>>();
        prototype.defineAccessor("className", bridge.getRealm().newFunction("get className", 0, new NativeFunction.Call() {
            /**
             * Returns the retained animated class object. 보유 중인 애니메이션 class 객체를 반환한다.
             * @param r current realm / 현재 realm
             * @param self the SVG element receiver / SVG 요소 수신자
             * @param args unused arguments / 사용하지 않는 인수
             * @return the class reflector / class 반영 객체
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Element owner = requireElement(self, false);
                WeakReference<AnimatedString> entry = classes.get(owner);
                AnimatedString value = entry == null ? null : entry.get();
                if (value == null) {
                    value = new AnimatedString(owner, "class");
                    classes.put(owner, new WeakReference<AnimatedString>(value));
                }
                return bridge.toJs(value);
            }
        }), null, true, true);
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
        bindViewBox(bridge, root, "svg");
    }

    /** Installs viewBox reflection for an SVG element with the viewport mixin. / 뷰포트 믹스인을 쓰는 SVG 요소에 viewBox 반영을 설치한다. */
    static void bindViewBox(DomBridge bridge, JsObject prototype, String tag) {
        SvgElementReflections.install(bridge, prototype, "viewBox", new SvgElementReflections.Reflector() {
            /** Creates the live SVG viewport rectangle. / 실시간 SVG 뷰포트 사각형을 만든다. */
            Object make(Element owner) {
                return new SvgAnimatedRect(owner);
            }
        }, tag);
    }

    /**
     * Binds the four root lengths and their immutable unit constants.
     * 루트의 길이 넷과 읽기 전용 단위 상수를 연결한다.
     * @param bridge the realm's DOM bridge / realm의 DOM 브리지
     * @param prototype SVG root prototype / SVG 루트 프로토타입
     * @param env the page environment or null / 페이지 환경. 없으면 null
     */
    private static void installLengths(DomBridge bridge, JsObject prototype, HostEnvironment env) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /**
             * Chooses the wrapper for the animated length or one of its views.
             * 애니메이션 길이와 그 뷰의 래퍼를 고른다.
             * @param object host object / 호스트 객체
             * @return interface name or null / 인터페이스 이름. 없으면 null
             */
            public String classify(Object object) {
                if (object instanceof SvgAnimatedLength) {
                    return "SVGAnimatedLength";
                }
                return object instanceof SvgAnimatedLength.Value ? "SVGLength" : null;
            }
        });
        bridge.defineInterface("SVGAnimatedLength", null, SvgAnimatedLength.class, new String[] {"a:baseVal", "a:animVal"});
        bridge.defineInterface("SVGLength", null, SvgAnimatedLength.Value.class, new String[] {
            "a:unitType", "a:value=", "a:valueInSpecifiedUnits=", "a:valueAsString=",
            "m:newValueSpecifiedUnits(int,double)", "m:convertToSpecifiedUnits(int)",
            "c:SVG_LENGTHTYPE_UNKNOWN=0", "c:SVG_LENGTHTYPE_NUMBER=1", "c:SVG_LENGTHTYPE_PERCENTAGE=2",
            "c:SVG_LENGTHTYPE_EMS=3", "c:SVG_LENGTHTYPE_EXS=4", "c:SVG_LENGTHTYPE_PX=5",
            "c:SVG_LENGTHTYPE_CM=6", "c:SVG_LENGTHTYPE_MM=7", "c:SVG_LENGTHTYPE_IN=8",
            "c:SVG_LENGTHTYPE_PT=9", "c:SVG_LENGTHTYPE_PC=10"
        });
        // 네 위치와 치수에 같은 실시간 반영을 지정한다.
        for (String name : new String[] {"x", "y", "width", "height"}) {
            installLength(bridge, prototype, env, "svg", name, name.length() == 1 ? "0" : "100%");
        }
    }

    /**
     * Installs the live accessor of one SVG geometry attribute.
     * SVG 기하 특성 하나의 실시간 접근자를 설치한다.
     * @param bridge DOM bridge / DOM 브리지
     * @param prototype SVG element prototype / SVG 요소 프로토타입
     * @param env the page environment or null / 페이지 환경. 없으면 null
     * @param tag required SVG local name / 필수 SVG 로컬 이름
     * @param name the attribute name / 특성 이름
     * @param initial default length spelling / 기본 길이 표기
     */
    static void installLength(final DomBridge bridge, JsObject prototype, final HostEnvironment env, final String tag, final String name,
            final String initial) {
        final Map<Element, WeakReference<SvgAnimatedLength>> lengths = new WeakHashMap<Element, WeakReference<SvgAnimatedLength>>();
        prototype.defineAccessor(name, bridge.getRealm().newFunction("get " + name, 0, new NativeFunction.Call() {
            /**
             * Returns the retained reflector of the SVG geometry attribute.
             * SVG 기하 특성에서 보유 중인 반영 객체를 반환한다.
             * @param r current realm / 현재 realm
             * @param self the SVG root receiver / SVG 루트 수신자
             * @param args unused arguments / 사용하지 않는 인수
             * @return the animated length / 애니메이션 길이
             */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Element owner = requireElement(self, false);
                if (!tag.equals(owner.getLocalName())) {
                    throw JsException.typeError("Illegal invocation");
                }
                WeakReference<SvgAnimatedLength> entry = lengths.get(owner);
                SvgAnimatedLength length = entry == null ? null : entry.get();
                if (length == null) {
                    length = new SvgAnimatedLength(owner, name, env, initial);
                    lengths.put(owner, new WeakReference<SvgAnimatedLength>(length));
                }
                return bridge.toJs(length);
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
    static Element requireElement(JsValue value, boolean root) {
        Element element = (Element) DomBridge.targetOf(value, Element.class);
        if (element == null || !Namespaces.SVG.equals(element.getNamespaceURI())
                || (root && !"svg".equals(element.getLocalName()))) {
            throw JsException.typeError("Illegal invocation");
        }
        return element;
    }
}
