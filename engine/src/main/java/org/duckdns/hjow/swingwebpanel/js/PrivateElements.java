package org.duckdns.hjow.swingwebpanel.js;

/**
 * Private class elements (ECMA-262 [[PrivateElements]]) attached to one object (plan item P67-02). The interpreter defines the
 * contents in a subclass. The elements belong to their object, so objects of different realms share nothing and an element
 * that refers back to its object does not keep it alive.
 * <p>
 * Only subclasses can read or attach elements; hosts and built-ins have no access. An object is used by one thread at a time,
 * so there is no synchronization.
 * <p>
 * 객체 하나에 붙는 private 클래스 요소(ECMA-262 [[PrivateElements]], 계획 항목 P67-02). 내용은 인터프리터의 하위 클래스가 정한다. 요소는 자기
 * 객체에 속하므로 서로 다른 realm 의 객체는 아무것도 공유하지 않으며, 객체를 되가리키는 요소가 그 객체를 살려 두지 않는다.
 * <p>
 * 하위 클래스만 요소를 읽거나 붙일 수 있고 호스트와 내장 객체는 접근할 수 없다. 객체는 한 번에 한 스레드가 쓰므로 동기화하지 않는다.
 */
public abstract class PrivateElements {

    /**
     * The shape root that {@link JsObject} keeps here when the object also is a prototype.
     * <p>
     * 객체가 프로토타입이기도 할 때 {@link JsObject} 가 여기에 두는 shape 의 뿌리.
     */
    Shape childRoot;

    /**
     * Creates elements that are not attached yet.
     * <p>
     * 아직 붙이지 않은 요소를 만든다.
     */
    protected PrivateElements() {
    }

    /**
     * Returns the elements attached to an object.
     * <p>
     * 객체에 붙은 요소를 반환한다.
     *
     * @param object the object / 객체
     * @return the elements, or null if there are none / 요소. 없으면 null
     */
    protected static PrivateElements of(JsObject object) {
        return object.privateElements();
    }

    /**
     * Attaches elements to an object that has none.
     * <p>
     * 요소가 없는 객체에 요소를 붙인다.
     *
     * @param object   the object / 객체
     * @param elements the elements / 요소
     */
    protected static void attach(JsObject object, PrivateElements elements) {
        object.attachPrivateElements(elements);
    }
}
