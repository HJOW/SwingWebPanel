package org.duckdns.hjow.swingwebpanel.dom.html;

import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;

/** Identifies the author summary of an HTML details element. / HTML details 요소의 작성자 요약을 식별한다. */
public final class DetailsSummary {

    /** Static helpers only. / 정적 도우미 전용이다. */
    private DetailsSummary() {
    }

    /** Returns the parent's first HTML summary child. / 부모의 첫 HTML summary 자식을 반환한다.
     * @param parent the details element / details 요소
     * @return the author summary or null / 작성자 요약. 없으면 null */
    public static Element first(Element parent) {
        // HTML 네임스페이스의 첫 summary 자식만 사용한다.
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element && is((Element) child, "summary")) {
                return (Element) child;
            }
        }
        return null;
    }

    /** Finds the details element whose summary is the given element. / 지정한 요소가 요약인 details 요소를 찾는다.
     * @param summary the possible author summary / 작성자 요약 후보
     * @return the owning details element or null / 소유 details 요소. 없으면 null */
    public static Element owner(Element summary) {
        Element parent = summary.getParentElement();
        return parent != null && is(summary, "summary") && is(parent, "details") && first(parent) == summary ? parent : null;
    }

    /** Switches the details element's open state. / details 요소의 열림 상태를 바꾼다.
     * @param details the details element to toggle / 상태를 바꿀 details 요소 */
    public static void toggle(Element details) {
        if (details.hasAttribute("open")) {
            details.removeAttribute("open");
        } else {
            details.setAttribute("open", "");
        }
    }

    /** Checks the element name in the HTML namespace. / HTML 네임스페이스의 요소 이름을 확인한다.
     * @param element the element / 요소
     * @param name expected local name / 예상 로컬 이름
     * @return true for that HTML element / 해당 HTML 요소이면 true */
    private static boolean is(Element element, String name) {
        return Namespaces.HTML.equals(element.getNamespaceURI()) && name.equals(element.getLocalName());
    }
}
