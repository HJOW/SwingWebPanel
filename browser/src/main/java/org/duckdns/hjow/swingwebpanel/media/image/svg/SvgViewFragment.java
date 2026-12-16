package org.duckdns.hjow.swingwebpanel.media.image.svg;

import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Resolves named SVG views in the current document fragment. / 현재 문서 프래그먼트에서 이름 있는 SVG 뷰를 구한다. */
public final class SvgViewFragment {
    /** View attributes inherited from the viewport when a named view omits them. / 이름 있는 뷰에서 생략하면 뷰포트 값을 쓰는 속성. */
    private static final String[] ATTRIBUTES = {"viewBox", "preserveAspectRatio", "zoomAndPan"};

    /** Prevents construction. / 인스턴스 생성을 막는다. */
    private SvgViewFragment() {
    }

    /** Resolves the SVG element referenced by the URL fragment. / URL 프래그먼트가 가리키는 SVG 요소를 구한다. */
    public static Element target(Document document, String url) {
        if (document == null || url == null) {
            return null;
        }
        String fragment = UrlUtil.getFragment(url);
        if (fragment == null || fragment.length() == 0) {
            return null;
        }
        Element target = document.getElementById(UrlUtil.percentDecode(fragment));
        return target != null && Namespaces.SVG.equals(target.getNamespaceURI()) ? target : null;
    }

    /** Tells whether the URL selects a named SVG view. / URL이 이름 있는 SVG 뷰를 선택하는지 알려 준다. */
    public static boolean selectsView(Document document, String url) {
        Element element = target(document, url);
        return element != null && "view".equals(element.getLocalName()) && viewport(element) != null;
    }

    /** Finds the viewport containing the SVG element, stopping at an enclosing HTML fragment. / HTML 프래그먼트 경계까지 SVG 요소를 포함한 뷰포트를 찾는다. */
    public static Element viewport(Element element) {
        for (Element node = element.getParentElement(); node != null && Namespaces.SVG.equals(node.getNamespaceURI());
                node = node.getParentElement()) { // 가장 가까운 SVG 뷰포트를 찾는다.
            if ("svg".equals(node.getLocalName())) {
                return node;
            }
        }
        return null;
    }

    /** Reads the named view selected for this viewport. / 이 뷰포트에서 선택한 이름 있는 뷰를 읽는다. */
    public static Element selected(Element svg) {
        Document document = svg.getOwnerDocument();
        Element target = svg.isConnected() && document != null ? target(document, document.getUrl()) : null;
        return target != null && "view".equals(target.getLocalName()) && viewport(target) == svg ? target : null;
    }

    /** Applies a view to the private renderer tree without changing DOM attribute values. / DOM 속성값을 변경하지 않고 렌더러 전용 트리에 뷰를 적용한다. */
    static void apply(Element source, SvgElement copy) {
        if (!copy.is("svg")) {
            return;
        }
        Element view = selected(source);
        if (view != null) {
            for (String name : ATTRIBUTES) { // 선택 뷰에 있는 속성만 기존 뷰포트 값에 덮어쓴다.
                String value = view.getAttributeNS(null, name);
                if (value != null) {
                    copy.attrs.put(name, value);
                }
            }
        }
    }

    /** Applies a named view in a serialized DOM fragment through its nearest SVG parent. / 직렬화한 DOM 프래그먼트에서 이름 있는 뷰를 가까운 SVG 부모에 적용한다. */
    static void applySerialized(Element source, SvgElement copy) {
        Document document = source.getOwnerDocument();
        Element target = document == null ? null : target(document, document.getUrl());
        if (target == null || !"view".equals(target.getLocalName()) || !source.contains(target)) {
            return;
        }
        SvgElement node = withId(copy, target.getAttributeNS(null, "id"));
        if (node == null) {
            return;
        }
        for (SvgElement parent = node.parent; parent != null && parent.isSvg(); parent = parent.parent) { // 직렬화 사본에서 대응하는 뷰포트를 찾는다.
            if (parent.is("svg")) {
                Element viewport = viewport(target);
                if (viewport != null) {
                    apply(viewport, parent);
                }
                return;
            }
        }
    }

    /** Applies a named view selected on a standalone SVG image. / 독립 SVG 이미지에서 선택한 이름 있는 뷰를 적용한다. */
    static void applyResource(SvgElement root, String fragment) {
        SvgElement node = withId(root, fragment);
        if (node == null) {
            return;
        }
        for (SvgElement viewport = node.parent; viewport != null && viewport.isSvg(); viewport = viewport.parent) {
            // 명명된 뷰는 그 뷰를 포함하는 가장 가까운 SVG의 속성을 덮어쓴다.
            if (viewport.is("svg")) {
                for (String name : ATTRIBUTES) {
                    String value = node.attr(name);
                    if (value != null) {
                        viewport.attrs.put(name, value);
                    }
                }
                return;
            }
        }
    }

    /** Finds the first SVG node with the given ID. / 지정한 ID를 가진 첫 SVG 노드를 찾는다. */
    private static SvgElement withId(SvgElement node, String id) {
        if (id != null && id.equals(node.attr("id")) && node.is("view")) {
            return node;
        }
        for (SvgElement child : node.children) { // 문서 순서대로 일치 요소를 찾는다.
            SvgElement found = withId(child, id);
            if (found != null) {
                return found;
            }
        }
        return null;
    }
}
