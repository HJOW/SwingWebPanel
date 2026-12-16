package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.util.Map;
import org.duckdns.hjow.swingwebpanel.dom.Attr;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.NamedAttributeMap;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Copies the current SVG DOM into the renderer's tree for a geometry query.
 * 기하 조회에서 현재 SVG DOM을 렌더러의 트리로 복사한다.
 */
final class SvgDomTree {

    /** The element whose geometry is needed. 기하가 필요한 요소. */
    private final Element target;
    /** Optional mapping from the snapshot to the source elements. / 스냅샷에서 원본 요소로 가는 선택적 대응표. */
    private final Map<SvgElement, Element> sources;
    /** Number of copied elements. 복사한 요소 수. */
    private int count;
    /** The renderer's counterpart of the target. 대상에 대응하는 렌더러 요소. */
    SvgElement selected;
    /** The live DOM element at the top of the copied SVG fragment. / 복사한 SVG 프래그먼트 최상위의 원본 DOM 요소. */
    Element root;

    /**
     * Selects the DOM element to track in the copy. 복사에서 추적할 DOM 요소를 지정한다.
     * @param target queried element / 조회 대상 요소
     */
    SvgDomTree(Element target) {
        this(target, null);
    }

    /** Selects the target and records source nodes when the caller needs them. / 대상을 고르고 호출자에게 필요하면 원본 노드를 기록한다. */
    SvgDomTree(Element target, Map<SvgElement, Element> sources) {
        this.target = target;
        this.sources = sources;
    }

    /**
     * Copies the surrounding SVG tree and supplies a root for a detached graphical subtree.
     * 주변 SVG 트리를 복사하고 분리된 그래픽 하위 트리에는 루트를 제공한다.
     * @return an SVG root accepted by the renderer / 렌더러가 받는 SVG 루트
     * @throws MediaException if the nesting or element budget is exceeded / 중첩 또는 요소 한도를 넘으면
     */
    SvgElement build() throws MediaException {
        root = target;
        // 같은 SVG 트리의 상위 요소까지 보존하되 HTML 부모로는 올라가지 않는다.
        for (Element parent = root.getParentElement(); parent != null && Namespaces.SVG.equals(parent.getNamespaceURI());
                parent = root.getParentElement()) {
            root = parent;
        }
        SvgElement copied = copy(root, 0);
        if (copied.is("svg")) {
            return copied;
        }
        SvgElement viewport = new SvgElement("svg", Namespaces.SVG);
        append(viewport, copied);
        return viewport;
    }

    /**
     * Copies one live node with its attributes and document-order content.
     * 실시간 노드 하나의 특성과 문서 순서의 내용을 복사한다.
     * @param from original DOM element / 원본 DOM 요소
     * @param depth depth relative to the tree root / 트리 루트에 대한 깊이
     * @return renderer element / 렌더러 요소
     * @throws MediaException if the nesting or element budget is exceeded / 중첩 또는 요소 한도를 넘으면
     */
    private SvgElement copy(Element from, int depth) throws MediaException {
        if (depth > SvgXmlParser.MAX_DEPTH || ++count > SvgXmlParser.MAX_ELEMENTS) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "the SVG DOM is too large to measure");
        }
        String namespace = from.getNamespaceURI();
        SvgElement result = new SvgElement(from.getLocalName(), namespace == null ? "" : namespace);
        if (sources != null) {
            sources.put(result, from);
        }
        if (from == target) {
            selected = result;
        }
        NamedAttributeMap attributes = from.getAttributes();
        // XML 파서와 같은 이름 공간 표기로 속성을 저장한다.
        for (int i = 0; i < attributes.getLength(); i++) {
            Attr attribute = attributes.item(i);
            String key = attributeName(attribute);
            if (key != null) {
                result.attrs.put(key, attribute.getValue());
            }
        }
        SvgViewFragment.apply(from, result);
        // 문자 노드와 자식 요소의 순서를 유지해 text와 내부 style을 보존한다.
        for (Node child = from.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element) {
                append(result, copy((Element) child, depth + 1));
            } else if (child.getNodeType() == Node.TEXT_NODE || child.getNodeType() == Node.CDATA_SECTION_NODE) {
                result.addDomText(child);
            }
        }
        return result;
    }

    /**
     * Converts a DOM attribute name to the renderer's namespace convention.
     * DOM 특성 이름을 렌더러의 이름 공간 표기로 바꾼다.
     * @param attribute the DOM attribute / DOM 특성
     * @return the renderer key, or null for a namespace declaration / 렌더러 키. 이름 공간 선언이면 null
     */
    private static String attributeName(Attr attribute) {
        String namespace = attribute.getNamespaceURI();
        String name = attribute.getLocalName();
        if (namespace == null) {
            return name;
        }
        if (Namespaces.XMLNS.equals(namespace)) {
            return null;
        }
        if (Namespaces.XML.equals(namespace)) {
            return "xml:" + name;
        }
        if (SvgXmlParser.XLINK_NS.equals(namespace)) {
            return "xlink:" + name;
        }
        return "{" + namespace + "}" + name;
    }

    /**
     * Appends a child to both of the renderer's orderings. 렌더러의 두 순서 목록에 자식을 붙인다.
     * @param parent renderer parent / 렌더러 부모
     * @param child renderer child / 렌더러 자식
     */
    private static void append(SvgElement parent, SvgElement child) {
        child.parent = parent;
        parent.children.add(child);
        parent.content.add(child);
    }
}
