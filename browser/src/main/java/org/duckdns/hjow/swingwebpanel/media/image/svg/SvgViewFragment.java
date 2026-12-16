package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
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
        Element target = document.getElementById(fragmentId(UrlUtil.percentDecode(fragment)));
        return target != null && Namespaces.SVG.equals(target.getNamespaceURI()) ? target : null;
    }

    /** Tells whether the URL selects a named SVG view. / URL이 이름 있는 SVG 뷰를 선택하는지 알려 준다. */
    public static boolean selectsView(Document document, String url) {
        Element element = target(document, url);
        return (element != null && "view".equals(element.getLocalName()) && viewport(element) != null) || !parse(url).isEmpty();
    }

    /** Reads a bare ID or the XML ID form used by SVG 1.1 links. / SVG 1.1 링크의 일반 ID 또는 XML ID 형식을 읽는다. */
    private static String fragmentId(String fragment) {
        if (fragment.startsWith("xpointer(id(") && fragment.endsWith("))") && fragment.length() > 16) {
            char quote = fragment.charAt(12);
            if ((quote == '\'' || quote == '"') && fragment.charAt(fragment.length() - 3) == quote) {
                return fragment.substring(13, fragment.length() - 3);
            }
        }
        return fragment;
    }

    /** Returns the parsed SVG view specification associated with this document viewport. / 이 문서 뷰포트에 적용할 SVG 뷰 명세를 반환한다. */
    public static Map<String, String> specification(Element svg) {
        Document document = svg.getOwnerDocument();
        if (document == null || !svg.isConnected()) {
            return Collections.emptyMap();
        }
        Map<String, String> values = parse(document.getUrl());
        String name = values.get("viewTarget");
        Element target = name == null ? null : document.getElementById(firstTarget(name));
        return svg == document.getDocumentElement() || (target != null && viewport(target) == svg)
                ? values : Collections.<String, String>emptyMap();
    }

    /** Returns the first ID of an SVG viewTarget list. / SVG viewTarget 목록에서 첫 ID를 반환한다. */
    public static String firstTarget(String ids) {
        return ids.split("[,\\s]+", 2)[0];
    }

    /** Parses an SVG view specification from a possibly escaped document URL. / 이스케이프될 수 있는 문서 URL에서 SVG 뷰 명세를 해석한다. */
    private static Map<String, String> parse(String url) {
        String fragment = url == null ? null : UrlUtil.getFragment(url);
        return fragment == null ? Collections.<String, String>emptyMap() : parseSpec(UrlUtil.percentDecode(fragment));
    }

    /** Reads the five SVG 1.1 view properties with balanced parentheses and unique names. / 괄호 짝과 속성 중복을 검사하며 SVG 1.1 뷰 속성 다섯 가지를 읽는다. */
    private static Map<String, String> parseSpec(String fragment) {
        if (!fragment.startsWith("svgView(") || !fragment.endsWith(")")) {
            return Collections.emptyMap();
        }
        Map<String, String> values = new HashMap<String, String>();
        int index = 8;
        int end = fragment.length() - 1;
        while (index < end) { // 최상위 세미콜론만 뷰 속성의 구분자로 해석한다.
            int open = fragment.indexOf('(', index);
            if (open < 0 || open >= end) {
                return Collections.emptyMap();
            }
            String name = fragment.substring(index, open).trim();
            int depth = 1;
            int close = open + 1;
            for (; close < end; close++) { // transform 인수의 괄호를 포함해 현재 속성의 끝을 찾는다.
                char c = fragment.charAt(close);
                if (c == '(') {
                    depth++;
                } else if (c == ')' && --depth == 0) {
                    break;
                }
            }
            String value = fragment.substring(open + 1, close).trim();
            if (close == end || values.containsKey(name) || !valid(name, value)) {
                return Collections.emptyMap();
            }
            values.put(name, value);
            index = close + 1;
            if (index < end) {
                if (fragment.charAt(index) != ';' || ++index == end) {
                    return Collections.emptyMap();
                }
            }
        }
        return values;
    }

    /** Validates a supported view property value before any property is applied. / 속성을 적용하기 전에 지원하는 뷰 속성값을 검사한다. */
    private static boolean valid(String name, String value) {
        if ("viewBox".equals(name)) {
            return SvgImage.parseViewBoxValues(value) != null;
        }
        if ("preserveAspectRatio".equals(name)) {
            return value.matches("(?:defer\\s+)?(?:none|x(?:Min|Mid|Max)Y(?:Min|Mid|Max))(?:(?:\\s+|,)(?:meet|slice))?");
        }
        if ("zoomAndPan".equals(name)) {
            return "disable".equals(value) || "magnify".equals(value);
        }
        if ("transform".equals(name)) {
            return value.length() > 0 && SvgTransforms.parse(value, false, 0, 0) != null;
        }
        return "viewTarget".equals(name) && !value.isEmpty() && !value.contains("(") && !value.contains(")") && !value.contains(";");
    }

    /** Writes view attributes and keeps the supplemental transform separate from CSS transform. / 뷰 속성을 쓰고 추가 변환을 CSS transform과 분리해 보관한다. */
    private static void applySpec(SvgElement copy, Map<String, String> values) {
        for (String name : ATTRIBUTES) { // 뷰 명세에 지정한 속성만 기존 속성을 덮어쓴다.
            String value = values.get(name);
            if (value != null) {
                copy.attrs.put(name, "preserveAspectRatio".equals(name) ? value.replace(',', ' ') : value);
            }
        }
        String transform = values.get("transform");
        if (transform != null) {
            copy.viewTransform = SvgTransforms.parse(transform, false, 0, 0);
        }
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
        applySpec(copy, specification(source));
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
        applySpec(copy, specification(source));
        if (document == null) {
            return;
        }
        Map<String, String> values = parse(document.getUrl());
        String id = values.get("viewTarget");
        if (id != null) {
            Element target = document.getElementById(firstTarget(id));
            if (target != null && source.contains(target)) {
                SvgElement match = withId(copy, target.getId());
                SvgElement parent = svgParent(match);
                if (parent != null) {
                    applySpec(parent, values);
                }
            }
        }
        Element target = target(document, document.getUrl());
        if (target == null || !"view".equals(target.getLocalName()) || !source.contains(target)) {
            return;
        }
        SvgElement node = withId(copy, target.getAttributeNS(null, "id"));
        SvgElement parent = svgParent(node);
        Element viewport = viewport(target);
        if (parent != null && viewport != null && node.is("view")) {
            apply(viewport, parent);
        }
    }

    /** Applies a named view selected on a standalone SVG image. / 독립 SVG 이미지에서 선택한 이름 있는 뷰를 적용한다. */
    static void applyResource(SvgElement root, String fragment) {
        Map<String, String> specification = parseSpec(fragment);
        if (!specification.isEmpty()) {
            applySpec(root, specification);
            return;
        }
        SvgElement node = withId(root, fragmentId(fragment));
        if (node == null || !node.is("view")) {
            return;
        }
        SvgElement viewport = svgParent(node);
        if (viewport != null) {
            for (String name : ATTRIBUTES) { // 명명된 뷰에서 지정한 속성만 SVG 속성에 덮어쓴다.
                String value = node.attr(name);
                if (value != null) {
                    viewport.attrs.put(name, value);
                }
            }
        }
    }

    /** Finds the first SVG node with the given ID. / 지정한 ID를 가진 첫 SVG 노드를 찾는다. */
    private static SvgElement withId(SvgElement node, String id) {
        if (id != null && id.equals(node.attr("id")) && node.isSvg()) {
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

    /** Finds the nearest enclosing SVG viewport in a renderer snapshot. / 렌더러 스냅샷에서 가장 가까운 포함 SVG 뷰포트를 찾는다. */
    private static SvgElement svgParent(SvgElement node) {
        for (SvgElement parent = node == null ? null : node.parent; parent != null && parent.isSvg(); parent = parent.parent) {
            if (parent.is("svg")) { // SVG 경계를 넘지 않고 뷰포트 조상을 탐색한다.
                return parent;
            }
        }
        return null;
    }
}
