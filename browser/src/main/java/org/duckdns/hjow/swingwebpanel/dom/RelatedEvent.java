package org.duckdns.hjow.swingwebpanel.dom;

/** An HTML event associated with another target, such as the subject of a context menu.
 * 컨텍스트 메뉴의 요청 대상처럼 다른 대상과 연결된 HTML 이벤트이다. */
public final class RelatedEvent extends Event {

    /** The other target supplied during initialization. / 초기화할 때 지정한 다른 대상. */
    private final EventTarget relatedTarget;

    /** Creates an event with its related target. / 관련 대상과 함께 이벤트를 만든다.
     * @param type event name / 이벤트 이름
     * @param bubbles whether the event bubbles / 버블링 여부
     * @param cancelable whether the default can be canceled / 기본 동작을 취소할 수 있는지 여부
     * @param relatedTarget the other event target, or null / 관련 대상 또는 null */
    public RelatedEvent(String type, boolean bubbles, boolean cancelable, EventTarget relatedTarget) {
        super(type, bubbles, cancelable);
        this.relatedTarget = relatedTarget;
    }

    /** Returns the other target supplied when this event was created. / 이벤트를 만들 때 지정한 관련 대상을 반환한다.
     * @return related target or null / 관련 대상 또는 null */
    public EventTarget getRelatedTarget() {
        return relatedTarget;
    }
}
