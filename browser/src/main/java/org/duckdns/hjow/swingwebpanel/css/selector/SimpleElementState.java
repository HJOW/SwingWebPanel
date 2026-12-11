package org.duckdns.hjow.swingwebpanel.css.selector;

import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.dom.html.DetailsSummary;

/**
 * A small mutable {@link ElementState}: the host sets which element is hovered, active, focused and which one is the fragment target. It
 * answers <code>:focus-within</code> from the focused element's ancestry and leaves everything else <code>UNKNOWN</code>. The element
 * references are held strongly, so clear them (or drop this object) when the page is replaced.
 * <p>
 * 작은 가변 {@link ElementState}: 호스트가 마우스가 올라간 요소, 활성 요소, 포커스 요소, 프래그먼트 대상 요소를 설정한다. <code>:focus-within</code> 은
 * 포커스 요소의 조상으로 답하고 나머지는 <code>UNKNOWN</code> 으로 둔다. 요소 참조를 강하게 쥐므로 페이지를 바꿀 때 지우거나 이 객체를 버려야 한다.
 */
public final class SimpleElementState implements ElementState {

    /** Hovered element. / 마우스가 올라간 요소. */
    private volatile Element hover;

    /** Innermost content pseudo-element under the pointer, by owner. / 포인터 아래 가장 안쪽 내용 의사 요소의 소유자. */
    private volatile Element hoverSlot;

    /** Active element. / 활성 요소. */
    private volatile Element active;

    /** Innermost content pseudo-element under the pressed pointer, by owner. / 누른 포인터 아래 가장 안쪽 내용 의사 요소의 소유자. */
    private volatile Element activeSlot;

    /** Focused element. / 포커스를 가진 요소. */
    private volatile Element focus;

    /** Whether the focus should show a focus ring (<code>:focus-visible</code>). / 포커스 링을 보여야 하는지(<code>:focus-visible</code>). */
    private volatile boolean focusVisible = true;

    /** Fragment target element. / 프래그먼트 대상 요소. */
    private volatile Element target;

    /**
     * Sets the hovered element; its ancestors are hovered too.
     * <p>
     * 마우스가 올라간 요소를 설정한다. 그 조상도 hover 상태이다.
     *
     * @param e element or null / 요소 또는 null
     */
    public void setHover(Element e) {
        setHover(e, null);
    }

    /** Records the hovered element and its explicit content slot hit. / 호버 요소와 실제 내용 슬롯 히트를 기록한다.
     * @param e DOM target or null / DOM 대상 또는 null
     * @param slotOwner owner of the hit content pseudo box or null / 히트한 내용 의사 상자의 소유자 또는 null */
    public void setHover(Element e, Element slotOwner) {
        hover = e;
        hoverSlot = slotOwner;
    }

    /**
     * Sets the active element; its ancestors are active too.
     * <p>
     * 활성 요소를 설정한다. 그 조상도 active 상태이다.
     *
     * @param e element or null / 요소 또는 null
     */
    public void setActive(Element e) {
        setActive(e, null);
    }

    /** Records the pressed element and its explicit content slot hit. / 눌린 요소와 실제 내용 슬롯 히트를 기록한다.
     * @param e DOM target or null / DOM 대상 또는 null
     * @param slotOwner owner of the hit content pseudo box or null / 히트한 내용 의사 상자의 소유자 또는 null */
    public void setActive(Element e, Element slotOwner) {
        active = e;
        activeSlot = slotOwner;
    }

    /** Checks pointer state on the slot itself or one of its assigned descendants. / 슬롯 자체 또는 슬롯에 할당된 자손의 포인터 상태를 확인한다.
     * @param host originating details element / 기원 details 요소
     * @param id hover or active pseudo-class / 호버 또는 활성 의사 클래스
     * @return whether the pointer state matches the content slot / 포인터 상태가 내용 슬롯에 일치하는지 여부 */
    public boolean matchesDetailsPointer(Element host, int id) {
        Element slot = id == PseudoClasses.HOVER ? hoverSlot : activeSlot;
        Element element = id == PseudoClasses.HOVER ? hover : active;
        return slot == host || DetailsSummary.containsContent(host, slot == null ? element : slot);
    }

    /**
     * Sets the focused element.
     * <p>
     * 포커스를 가진 요소를 설정한다.
     *
     * @param e element or null / 요소 또는 null
     */
    public void setFocus(Element e) {
        focus = e;
    }

    /**
     * Sets whether the focus is keyboard-like (<code>:focus-visible</code>).
     * <p>
     * 포커스가 키보드 방식인지(<code>:focus-visible</code>) 설정한다.
     *
     * @param visible true to match :focus-visible / :focus-visible 과 일치하게 하려면 true
     */
    public void setFocusVisible(boolean visible) {
        focusVisible = visible;
    }

    /**
     * Sets the fragment target element.
     * <p>
     * 프래그먼트 대상 요소를 설정한다.
     *
     * @param e element or null / 요소 또는 null
     */
    public void setTarget(Element e) {
        target = e;
    }

    /**
     * Tells whether an element is the given element or one of its ancestors.
     * <p>
     * 요소가 주어진 요소이거나 그 조상인지 알려 준다.
     *
     * @param e     candidate / 후보
     * @param leaf  the deepest element or null / 가장 깊은 요소 또는 null
     * @return true if e is leaf or contains it / e 가 leaf 이거나 leaf 를 포함하면 true
     */
    private static boolean isInclusiveAncestor(Element e, Element leaf) {
        Node n = leaf;
        // 가장 깊은 요소에서 위로 올라가며 e 를 찾는다.
        while (n != null) {
            if (n == e) {
                return true;
            }
            n = n.getParentNode();
        }
        return false;
    }

    /**
     * Answers a pseudo-class.
     * <p>
     * 의사 클래스에 답한다.
     *
     * @param element       the element / 요소
     * @param pseudoClassId pseudo-class id / 의사 클래스 id
     * @return TRUE, FALSE or UNKNOWN / TRUE, FALSE 또는 UNKNOWN
     */
    public int get(Element element, int pseudoClassId) {
        switch (pseudoClassId) {
        case PseudoClasses.HOVER:
            return isInclusiveAncestor(element, hover) ? TRUE : FALSE;
        case PseudoClasses.ACTIVE:
            return isInclusiveAncestor(element, active) ? TRUE : FALSE;
        case PseudoClasses.FOCUS:
            return element == focus ? TRUE : FALSE;
        case PseudoClasses.FOCUS_VISIBLE:
            return element == focus && focusVisible ? TRUE : FALSE;
        case PseudoClasses.FOCUS_WITHIN:
            return isInclusiveAncestor(element, focus) ? TRUE : FALSE;
        case PseudoClasses.TARGET:
            return element == target ? TRUE : FALSE;
        default:
            return UNKNOWN;
        }
    }
}
