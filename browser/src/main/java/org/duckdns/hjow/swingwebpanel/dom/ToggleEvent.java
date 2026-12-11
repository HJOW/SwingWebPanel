package org.duckdns.hjow.swingwebpanel.dom;

/**
 * An HTML toggle event carrying its first and final states and the initiating element, if any.
 * <p>처음과 마지막 상태 및 시작한 요소를 보관하는 HTML toggle 이벤트. 시작 요소는 없을 수 있다.
 */
public final class ToggleEvent extends Event {

    /** State before the transition. / 전환 전 상태. */
    private final String oldState;
    /** State after the transition. / 전환 후 상태. */
    private final String newState;
    /** Element that requested the transition, or null. / 전환을 요청한 요소. 없으면 null. */
    private final Element source;

    /** Creates an event with explicit states and flags. / 상태와 플래그를 지정해 이벤트를 만든다.
     * @param type event name / 이벤트 이름
     * @param bubbles whether the event bubbles / 버블링 여부
     * @param cancelable whether default can be prevented / 기본 동작 취소 가능 여부
     * @param oldState previous state / 이전 상태
     * @param newState final state / 마지막 상태
     * @param source initiating element or null / 시작 요소 또는 null */
    public ToggleEvent(String type, boolean bubbles, boolean cancelable, String oldState, String newState, Element source) {
        super(type, bubbles, cancelable);
        this.oldState = oldState;
        this.newState = newState;
        this.source = source;
    }

    /** Returns the state before the transition. / 전환 전 상태를 반환한다.
     * @return previous state / 이전 상태 */
    public String getOldState() {
        return oldState;
    }

    /** Returns the state after the transition. / 전환 후 상태를 반환한다.
     * @return final state / 마지막 상태 */
    public String getNewState() {
        return newState;
    }

    /** Returns the initiating element. / 시작 요소를 반환한다.
     * @return the element or null / 요소 또는 null */
    public Element getSource() {
        return source;
    }
}
