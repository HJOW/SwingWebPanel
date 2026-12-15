package org.duckdns.hjow.swingwebpanel.css.cascade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.css.selector.ShadowProjection;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.FlatTree;
import org.duckdns.hjow.swingwebpanel.dom.ShadowRoot;
import org.duckdns.hjow.swingwebpanel.dom.ShadowSlots;

/** Finds which slot or host exposes an element to a stylesheet. / 요소를 스타일 시트에 노출하는 슬롯 또는 호스트를 찾는다. */
final class ShadowStyleTargets {
    /** Utility class. / 정적 선택 대상 연산 전용 클래스. */
    private ShadowStyleTargets() {
    }

    /** Returns candidate originating elements of a slot or part projection. / 슬롯 또는 파트 대상의 기원 요소 후보를 반환한다. */
    static List<Element> origins(ShadowProjection projection, Element element, ShadowRoot scope) {
        if (projection.getSlotted() != null) {
            return scope == null ? Collections.<Element>emptyList() : slots(element, scope);
        }
        Element host = partHost(element, projection.getPartNames(), scope);
        return host == null ? Collections.<Element>emptyList() : Collections.singletonList(host);
    }

    /** Finds slots that flatten this element in the stylesheet scope. / 시트 범위에서 이 요소를 펼치는 슬롯을 찾는다. */
    private static List<Element> slots(Element element, ShadowRoot scope) {
        List<Element> origins = new ArrayList<Element>();
        Element start = ShadowSlots.assignedSlot(element, false);
        // 배정된 슬롯과 대체 콘텐츠로 그 슬롯을 포함하는 상위 슬롯을 찾는다.
        for (Element slot = start; slot != null; slot = enclosingSlot(slot)) {
            if (FlatTree.shadowRoot(slot) == scope) {
                origins.add(slot);
            }
        }
        return origins;
    }

    /** Walks to a slot that directly assigns or flattens the current slot. / 현재 슬롯을 직접 배정하거나 대체 콘텐츠로 펼치는 상위 슬롯으로 이동한다. */
    private static Element enclosingSlot(Element slot) {
        Element assigned = ShadowSlots.assignedSlot(slot, false);
        if (assigned != null) {
            return assigned;
        }
        Element parent = slot.getParentElement();
        return ShadowSlots.isSlot(parent) && FlatTree.shadowRoot(parent) != null
                && ShadowSlots.assignedNodes(parent, false).isEmpty() ? parent : null;
    }

    /** Follows exportparts through nested hosts to find a host visible in the rule scope. / exportparts로 중첩 호스트를 따라 규칙 범위의 호스트를 찾는다. */
    private static Element partHost(Element element, List<String> required, ShadowRoot scope) {
        ShadowRoot root = FlatTree.shadowRoot(element);
        String part = element.getAttributeNS(null, "part");
        if (root == null || root == scope || part == null || part.trim().length() == 0) {
            return null;
        }
        Set<String> names = new HashSet<String>();
        Collections.addAll(names, part.trim().split("[ \t\r\n\f]+"));
        // 바깥 범위의 호스트에 닿을 때까지 각 호스트의 exportparts를 적용한다.
        while (root != null && !names.isEmpty()) {
            Element host = root.getHost();
            ShadowRoot outer = FlatTree.shadowRoot(host);
            if (outer == scope) {
                return names.containsAll(required) ? host : null;
            }
            names = exported(names, host.getAttributeNS(null, "exportparts"));
            root = outer;
        }
        return null;
    }

    /** Maps current names through a host's exportparts attribute. / 호스트의 exportparts 속성으로 현재 이름을 외부 이름에 대응시킨다. */
    private static Set<String> exported(Set<String> names, String attribute) {
        if (attribute == null) {
            return Collections.emptySet();
        }
        Set<String> result = new HashSet<String>();
        // 쉼표로 구분한 매핑에서 실제로 존재하는 원본 이름만 내보낸다.
        for (String item : attribute.split(",")) {
            int colon = item.indexOf(':');
            String source = (colon < 0 ? item : item.substring(0, colon)).trim();
            String alias = colon < 0 ? source : item.substring(colon + 1).trim();
            if (names.contains(source) && alias.length() > 0 && !alias.matches(".*[:\\s].*")) {
                result.add(alias);
            }
        }
        return result;
    }
}
