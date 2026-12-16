package org.duckdns.hjow.swingwebpanel.js.dom;

import java.util.Map;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgViewFragment;

/** Script view of the legacy SVG viewport specification. / 레거시 SVG 뷰포트 명세의 스크립트 뷰. */
final class SvgCurrentView {
    /** Root element supplying the current view. / 현재 뷰를 제공하는 루트 요소. */
    private final Element root;

    /** Tracks the view associated with an SVG viewport. / SVG 뷰포트에 연결된 뷰를 추적한다. */
    SvgCurrentView(Element root) {
        this.root = root;
    }

    /** Publishes SVGViewSpec and the SVG root's view accessors. / SVGViewSpec과 SVG 루트의 뷰 접근자를 공개한다. */
    static void install(final DomBridge bridge, JsObject prototype) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Maps view values to their SVG interface. / 뷰 값을 해당 SVG 인터페이스에 대응시킨다. */
            public String classify(Object target) {
                return target instanceof SvgCurrentView ? "SVGViewSpec" : null;
            }
        });
        bridge.defineInterface("SVGViewSpec", null, SvgCurrentView.class, new String[] {
            "a:viewBox", "a:preserveAspectRatio", "a:zoomAndPan", "a:transform", "a:viewTarget",
            "a:viewBoxString", "a:preserveAspectRatioString", "a:transformString", "a:viewTargetString",
            "c:SVG_ZOOMANDPAN_UNKNOWN=0", "c:SVG_ZOOMANDPAN_DISABLE=1", "c:SVG_ZOOMANDPAN_MAGNIFY=2"});
        JsRealm realm = bridge.getRealm();
        prototype.defineAccessor("useCurrentView", realm.newFunction("get useCurrentView", 0, new NativeFunction.Call() {
            /** Reports whether the active URL selects a custom view. / 활성 URL이 사용자 지정 뷰를 선택하는지 알려 준다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] arguments) {
                Element svg = SvgDomBindings.requireElement(self, true);
                return Js.bool(!SvgViewFragment.specification(svg).isEmpty() || new SvgCurrentView(svg).target() != null);
            }
        }), null, true, true);
        SvgElementReflections.install(bridge, prototype, "currentView", new SvgElementReflections.Reflector() {
            /** Creates a live view specification for the viewport. / 뷰포트의 실시간 뷰 명세를 만든다. */
            public Object make(Element owner) {
                return new SvgCurrentView(owner);
            }
        }, "svg");
    }

    /** Returns the active viewBox in a read-only wrapper. / 활성 viewBox를 읽기 전용 래퍼로 반환한다. */
    public SvgAnimatedRect getViewBox() {
        return new SvgAnimatedRect(owner("viewBox"), true);
    }

    /** Returns the active aspect ratio in a read-only wrapper. / 활성 가로세로비를 읽기 전용 래퍼로 반환한다. */
    public SvgAnimatedAspectRatio getPreserveAspectRatio() {
        return new SvgAnimatedAspectRatio(owner("preserveAspectRatio"), true);
    }

    /** Returns the active magnification policy. / 활성 확대 정책을 반환한다. */
    public int getZoomAndPan() {
        return "disable".equals(value("zoomAndPan")) ? 1 : 2;
    }

    /** Returns the transform list for a view specification fragment, when available. / 지원하는 뷰 명세 프래그먼트의 변환 목록을 반환한다. */
    public SvgTransformList getTransform() {
        String transform = SvgViewFragment.specification(root).get("transform");
        return transform == null ? null : new SvgTransformList(specificationOwner("transform", transform), "transform", true);
    }

    /** Returns a normal element addressed inside this viewport. / 이 뷰포트 안에서 주소가 가리키는 일반 요소를 반환한다. */
    public Element getViewTarget() {
        String ids = SvgViewFragment.specification(root).get("viewTarget");
        if (ids != null) {
            String id = SvgViewFragment.firstTarget(ids);
            Element element = root.getOwnerDocument().getElementById(id);
            return element != null && Namespaces.SVG.equals(element.getNamespaceURI()) && root.contains(element) ? element : null;
        }
        Element target = target();
        return target != null && !"view".equals(target.getLocalName()) ? target : null;
    }

    /** Returns the source viewBox values. / viewBox 원본 값을 반환한다. */
    public String getViewBoxString() {
        return value("viewBox");
    }

    /** Returns the source viewport alignment. / 뷰포트 정렬 원본 값을 반환한다. */
    public String getPreserveAspectRatioString() {
        return value("preserveAspectRatio");
    }

    /** Returns the extra transform source, empty for a named or standard view. / 추가 변환 원문을 반환한다. 이름 있는 뷰와 표준 뷰는 빈 값이다. */
    public String getTransformString() {
        String value = SvgViewFragment.specification(root).get("transform");
        return value == null ? "" : value;
    }

    /** Returns the identifier of the addressed target, if any. / 주소가 가리키는 대상이 있으면 그 식별자를 반환한다. */
    public String getViewTargetString() {
        String ids = SvgViewFragment.specification(root).get("viewTarget");
        if (ids != null) {
            return ids;
        }
        Element target = getViewTarget();
        return target == null ? "" : target.getId();
    }

    /** Reads a reflected string with the empty value for omission. / 반영 문자열을 읽고 생략된 경우 빈 값을 반환한다. */
    private String value(String name) {
        String value = owner(name).getAttributeNS(null, name);
        return value == null ? "" : value;
    }

    /** Chooses the named view when it overrides the requested attribute. / 이름 있는 뷰가 요청 속성을 재정의하면 그 뷰를 선택한다. */
    private Element owner(String name) {
        Map<String, String> specification = SvgViewFragment.specification(root);
        String value = specification.get(name);
        if (value != null) {
            return specificationOwner(name, "preserveAspectRatio".equals(name) ? value.replace(',', ' ') : value);
        }
        Element view = SvgViewFragment.selected(root);
        return view != null && view.getAttributeNS(null, name) != null ? view : root;
    }

    /** Creates a private attribute carrier for existing read-only SVG value wrappers. / 기존 읽기 전용 SVG 값 래퍼에 쓸 비공개 속성 보관 요소를 만든다. */
    private static Element specificationOwner(String name, String value) {
        Document document = new Document(false, "image/svg+xml");
        Element element = document.createElementNS(Namespaces.SVG, "view");
        element.setAttributeNS(null, name, value);
        return element;
    }

    /** Finds the URL target controlled by this viewport. / 이 뷰포트가 담당하는 URL 대상을 찾는다. */
    private Element target() {
        Document document = root.getOwnerDocument();
        Element found = document == null || !root.isConnected() ? null : SvgViewFragment.target(document, document.getUrl());
        return found != null && SvgViewFragment.viewport(found) == root ? found : null;
    }
}
