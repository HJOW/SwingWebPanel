package org.duckdns.hjow.swingwebpanel.dom;

import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Resolves the external source of an HTML object element. / HTML object 요소의 외부 원본을 해석한다. */
public final class HtmlObjectData {
    /** Restricts this class to static helpers. / 정적 도우미 클래스로 제한한다. */
    private HtmlObjectData() {
    }

    /** Tests the HTML element type independently of foreign elements with the same name.
     * 이름이 같은 외부 네임스페이스 요소와 구별하여 HTML 요소 유형을 검사한다.
     * @param node candidate node / 후보 노드
     * @return true for an HTML object / HTML object이면 true */
    public static boolean isObject(Node node) {
        return node instanceof Element && "object".equals(((Element) node).getLocalName())
                && Namespaces.HTML.equals(((Element) node).getNamespaceURI());
    }

    /** Resolves a nonempty data attribute against the owner document's current base.
     * 비어 있지 않은 data 속성을 소유 문서의 현재 기준 주소로 해석한다.
     * @param element HTML object element / HTML object 요소
     * @return the URL, a failed reference for invalid input, or null for no fetch / URL, 잘못된 참조 또는 요청하지 않으면 null */
    public static String address(Element element) {
        String data = element.getAttribute("data");
        // 데이터가 없거나 기존 플러그인 식별자가 있으면 대체 내용만 사용한다.
        if (data == null || data.trim().length() == 0 || element.hasAttribute("classid")) {
            return null;
        }
        String reference = data.trim();
        Document document = element.getOwnerDocument();
        try {
            return UrlUtil.resolve(document == null ? null : document.getBaseUri(), reference);
        } catch (IllegalArgumentException e) {
            return reference;
        }
    }
}
