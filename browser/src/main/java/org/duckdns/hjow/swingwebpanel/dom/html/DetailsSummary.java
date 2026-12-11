package org.duckdns.hjow.swingwebpanel.dom.html;

import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;

/** Identifies the author and default summaries of an HTML details element. / HTML details 요소의 작성자 및 기본 요약을 식별한다. */
public final class DetailsSummary {

    /** Pseudo-element of the slot for the remaining contents. / 나머지 내용을 담는 슬롯의 의사 요소. */
    public static final String CONTENT_PSEUDO = "details-content";

    /** The generated first child of the expandable content slot. / 펼침 내용 슬롯의 생성된 첫 자식. */
    public static final String CONTENT_BEFORE = CONTENT_PSEUDO + "::before";

    /** The generated last child of the expandable content slot. / 펼침 내용 슬롯의 생성된 마지막 자식. */
    public static final String CONTENT_AFTER = CONTENT_PSEUDO + "::after";

    /** The first formatted line of the content slot. / 내용 슬롯의 첫 서식 줄. */
    public static final String CONTENT_FIRST_LINE = CONTENT_PSEUDO + "::first-line";

    /** The first formatted letter of the content slot. / 내용 슬롯의 첫 서식 글자. */
    public static final String CONTENT_FIRST_LETTER = CONTENT_PSEUDO + "::first-letter";

    /** The marker of the content slot when it is a list item. / 내용 슬롯이 목록 항목일 때의 표식. */
    public static final String CONTENT_MARKER = CONTENT_PSEUDO + "::marker";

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
        if (!is(summary, "summary")) {
            return null;
        }
        Element parent = summary.getParentElement();
        return parent != null && is(parent, "details") && first(parent) == summary ? parent : null;
    }

    /** Determines whether a direct child belongs to the expandable content slot. / 직접 자식이 펼칠 내용 슬롯에 속하는지 판단한다.
     * @param child an element or text node / 요소 또는 텍스트 노드
     * @param parent its parent or null / 부모. 없으면 null
     * @return whether the child is under the content slot / 자식이 내용 슬롯에 속하는지 여부 */
    public static boolean isContentChild(Node child, Element parent) {
        return parent != null && isDetails(parent)
                && (!(child instanceof Element) || !is((Element) child, "summary") || first(parent) != child);
    }

    /** Checks whether a DOM descendant is assigned to the content rather than the summary. / DOM 자손이 요약 대신 내용 슬롯에 속하는지 확인한다.
     * @param details originating details element / 기원 details 요소
     * @param descendant possible content descendant or null / 내용 자손 후보 또는 null
     * @return whether the descendant is assigned to the content slot / 자손이 내용 슬롯에 할당되는지 여부 */
    public static boolean containsContent(Element details, Element descendant) {
        // 호스트 바로 아래로 올라가 첫 요약인지 검사한다.
        for (Element child = descendant; child != null && child != details; child = child.getParentElement()) {
            if (child.getParentElement() == details) {
                return isContentChild(child, details);
            }
        }
        return false;
    }

    /** Checks for a supported sub-pseudo-element of the slot. / 슬롯에서 지원하는 하위 의사 요소인지 검사한다.
     * @param name pseudo-element name without leading colons / 앞의 콜론을 뺀 의사 요소 이름
     * @return whether the pseudo is a child of the content slot / 내용 슬롯의 자식인지 여부 */
    public static boolean isContentChildPseudo(String name) {
        return CONTENT_BEFORE.equals(name) || CONTENT_AFTER.equals(name) || CONTENT_FIRST_LINE.equals(name)
                || CONTENT_FIRST_LETTER.equals(name) || CONTENT_MARKER.equals(name);
    }

    /** Checks for an HTML details element. / HTML details 요소인지 확인한다.
     * @param element possible details element / details 후보 요소
     * @return true for HTML details / HTML details이면 true */
    public static boolean isDetails(Element element) {
        return is(element, "details");
    }

    /** Checks whether the element owns a default summary. / 요소가 기본 요약을 가지는지 확인한다.
     * @param element possible details element / details 후보 요소
     * @return true when an author summary is absent / 작성자 요약이 없으면 true */
    public static boolean isDefault(Element element) {
        return isDetails(element) && first(element) == null;
    }

    /** Checks whether keyboard activation applies to this summary or its host. / 요약 또는 호스트에 키 활성화가 적용되는지 확인한다.
     * @param element possible author summary or details host / 작성자 요약 또는 details 호스트 후보
     * @return true for either summary control / 요약 컨트롤이면 true */
    public static boolean isTrigger(Element element) {
        return owner(element) != null || isDefault(element);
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
