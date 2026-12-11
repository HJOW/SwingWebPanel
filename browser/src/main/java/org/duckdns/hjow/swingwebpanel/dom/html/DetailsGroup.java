package org.duckdns.hjow.swingwebpanel.dom.html;

import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Node;

/**
 * Applies the exclusive open-state rules of an HTML details name group when the DOM changes.
 * <p>DOM이 바뀔 때 HTML details 이름 그룹의 배타적 열림 규칙을 적용한다.
 */
public final class DetailsGroup {

    /** Static helpers only. / 정적 도우미 전용이다. */
    private DetailsGroup() {
    }

    /** Applies the details attribute change steps. / details의 속성 변경 절차를 적용한다.
     * @param element the changed element / 변경한 요소
     * @param name the attribute's local name / 속성 로컬 이름
     * @param namespace the attribute namespace or null / 속성 네임스페이스 또는 null
     * @param oldValue previous value or null / 이전 값 또는 null
     * @param newValue new value or null / 새 값 또는 null */
    static void attributeChanged(Element element, String name, String namespace, String oldValue, String newValue) {
        if (namespace != null) {
            return;
        }
        if ("name".equals(name)) {
            enforce(element, false);
        } else if ("open".equals(name) && oldValue == null && newValue != null) {
            enforce(element, true);
        }
    }

    /** Runs insertion steps for newly linked details in a document or detached subtree. / 문서나 분리된 트리에 삽입된 details의 삽입 절차를 실행한다.
     * @param root the newly linked subtree / 새로 연결된 하위 트리 */
    public static void subtreeInserted(Node root) {
        // 새로 연결된 하위 트리에서 이름 그룹에 영향을 줄 수 있는 요소를 찾는다.
        for (Node node = root; node != null; node = Node.nextInTree(node, root)) {
            if (node instanceof Element && DetailsSummary.isDetails((Element) node)) {
                enforce((Element) node, false);
            }
        }
    }

    /** Closes the incumbent on opening, or closes an incoming element on insertion and renaming. / 열기 때는 기존 항목을, 삽입·이름 변경 때는 들어온 항목을 닫는다.
     * @param details the element that changed / 바뀐 요소
     * @param opening true if its open attribute was just added / open 속성을 방금 더했으면 true */
    private static void enforce(Element details, boolean opening) {
        if (!DetailsSummary.isDetails(details) || !details.hasAttributeNS(null, "open")) {
            return;
        }
        String name = details.getAttributeNS(null, "name");
        if (name == null || name.length() == 0) {
            return;
        }
        Node root = details.getRootNode();
        // 같은 트리에서 이름이 정확히 같은 열려 있는 다른 항목을 문서 순서대로 찾는다.
        for (Node node = root; node != null; node = Node.nextInTree(node, root)) {
            if (node == details || !(node instanceof Element)) {
                continue;
            }
            Element candidate = (Element) node;
            if (DetailsSummary.isDetails(candidate) && candidate.hasAttributeNS(null, "open") && name.equals(candidate.getAttributeNS(null, "name"))) {
                (opening ? candidate : details).removeAttributeNS(null, "open");
                return;
            }
        }
    }
}
