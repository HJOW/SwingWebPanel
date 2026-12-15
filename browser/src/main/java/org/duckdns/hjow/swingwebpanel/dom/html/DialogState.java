package org.duckdns.hjow.swingwebpanel.dom.html;

import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.FlatTree;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;

/** The closing policy of HTML dialogs, shared by the script API and user interaction. / 스크립트 API와 사용자 조작에 공통인 HTML 대화상자의 닫기 정책. */
public final class DialogState {

    /** Static helpers only. / 정적 도우미 전용이다. */
    private DialogState() {
    }

    /** Checks for an HTML dialog element. / HTML 대화상자 요소인지 확인한다.
     * @param element possible dialog / 대화상자 후보
     * @return true for HTML dialog / HTML 대화상자이면 true */
    public static boolean isDialog(Element element) {
        return "dialog".equals(element.getLocalName()) && Namespaces.HTML.equals(element.getNamespaceURI());
    }

    /** Finds the nearest open dialog around an element. / 요소를 둘러싼 가장 가까운 열린 대화상자를 찾는다.
     * @param target the input target / 입력 대상
     * @return the dialog or null outside / 대화상자. 바깥이면 null */
    public static Element nearestOpen(Element target) {
        // 대상에서 조상으로 올라가며 열린 대화상자를 찾는다.
        for (Element element = target; element != null; element = element.getParentElement()) {
            if (isDialog(element) && element.hasAttributeNS(null, "open")) {
                return element;
            }
        }
        return null;
    }

    /** Checks whether a modal dialog blocks this element. / 모달 대화상자가 이 요소의 조작을 막는지 확인한다.
     * @param element possible input or focus target / 입력 또는 포커스 대상 후보
     * @return true when outside the active modal / 활성 모달 밖에 있으면 true */
    public static boolean blocks(Element element) {
        Element modal = element.getOwnerDocument().getBlockingDialog();
        return modal != null && !FlatTree.contains(modal, element);
    }

    /** Gets the computed close policy, including the modal default. / 모달 기본값을 포함한 닫기 정책을 구한다.
     * @param dialog HTML dialog / HTML 대화상자
     * @return any, closerequest or none / any, closerequest, none 중 하나 */
    public static String closedBy(Element dialog) {
        String value = dialog.getAttributeNS(null, "closedby");
        if (value != null) {
            String keyword = value.toLowerCase(Locale.ENGLISH);
            if ("any".equals(keyword) || "closerequest".equals(keyword) || "none".equals(keyword)) {
                return keyword;
            }
        }
        return dialog.getOwnerDocument().isInTopLayer(dialog) ? "closerequest" : "none";
    }
}
