package org.duckdns.hjow.swingwebpanel.js.dom;

import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlOptionElement;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlOptionsCollection;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyKeys;

/** HTML5 2014 callable wrapper for the named form and option collections.
 * HTML5 2014에서 이름으로 조회할 수 있는 폼 및 option 컬렉션의 호출 가능한 래퍼. */
final class FormCollectionObject extends IndexedObject {

    /** The mutable collection when this object wraps a select's options. / select의 option을 래핑할 때 수정 가능한 컬렉션. */
    private final HtmlOptionsCollection options;

    /** Wraps a form or option collection. / 폼 또는 option 컬렉션을 래핑한다.
     * @param bridge the owning bridge / 소유하는 브리지
     * @param prototype the prototype / 프로토타입
     * @param collection the target collection / 대상 컬렉션
     * @param reader the index and name source / 인덱스와 이름 공급자 */
    FormCollectionObject(DomBridge bridge, JsObject prototype, Object collection, Source reader) {
        super(bridge, prototype, collection, reader);
        options = collection instanceof HtmlOptionsCollection ? (HtmlOptionsCollection) collection : null;
    }

    /** Reports legacy call support. / 레거시 직접 호출 지원 여부를 알려 준다.
     * @return true / true */
    public boolean isCallable() {
        return true;
    }

    /** Looks up the first argument as a collection name. / 첫 인수를 컬렉션 이름으로 조회한다.
     * @param receiver the call receiver / 호출 수신자
     * @param args the call arguments / 호출 인수
     * @return the named element or list, or null / 이름이 같은 목록이나 요소 또는 null */
    public JsValue call(JsValue receiver, JsValue[] args) {
        if (args.length == 0) {
            throw JsException.typeError("A collection name is required");
        }
        return getBridge().toJs(namedItem(Ops.toString(args[0])));
    }

    /** Only the options collection has an indexed setter. / 옵션 컬렉션만 인덱스 setter가 있다.
     * @return whether this collection contains options / option 컬렉션이면 true */
    protected boolean indexedWritable() {
        return options != null;
    }

    /** Keeps a named item from shadowing interface members. / 이름이 같은 항목이 인터페이스 멤버를 가리지 않게 한다.
     * @param name the property name / 프로퍼티 이름
     * @return whether the name can be exposed / 이름을 노출할 수 있으면 true */
    protected boolean exposesName(String name) {
        // length나 item과 같은 프로토타입 멤버가 있으면 이름 프로퍼티를 숨긴다.
        for (JsObject proto = getPrototypeOf(); proto != null; proto = proto.getPrototypeOf()) {
            if (proto.getOwnProperty(name) != null) {
                return false;
            }
        }
        return true;
    }

    /** Sets an indexed option or delegates an ordinary property assignment. / 인덱스에 option을 놓거나 일반 프로퍼티 대입으로 넘긴다.
     * @param key the property key / 프로퍼티 키
     * @param value the assigned value / 대입 값
     * @param receiver the receiver of the assignment / 대입 수신자
     * @return whether the assignment succeeded / 대입이 성공했으면 true */
    public boolean set(Object key, JsValue value, JsValue receiver) {
        long index = key instanceof String ? PropertyKeys.arrayIndex((String) key) : -1;
        if (options == null || receiver != this || index < 0) {
            return super.set(key, value, receiver);
        }
        HtmlOptionElement option = null;
        if (!value.isNull() && !value.isUndefined()) {
            option = (HtmlOptionElement) DomBridge.targetOf(value, HtmlOptionElement.class);
            if (option == null) {
                throw JsException.typeError("The indexed value must be an HTMLOptionElement or null");
            }
        }
        // Java의 인덱스 범위를 넘는 위치를 null로 지우면 바꿀 항목이 없다.
        if (index > Integer.MAX_VALUE && option == null) {
            return true;
        }
        try {
            if (index > Integer.MAX_VALUE) {
                throw DomException.indexSize("Option index exceeds the supported range");
            }
            options.setItem((int) index, option);
        } catch (DomException e) {
            throw getBridge().domError(e);
        }
        return true;
    }
}
