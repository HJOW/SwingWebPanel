package org.duckdns.hjow.swingwebpanel.js.dom;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.PropertyKeys;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/** Implements the shared SVG list operations for live attributes. / 실시간 속성에 공통 SVG 목록 연산을 구현한다. */
abstract class SvgReflectedList<T> {
    /** Owner of the reflected content attribute. / 반영 콘텐츠 속성의 소유 요소. */
    final Element owner;
    /** Reflected XML attribute name. / 반영 XML 속성 이름. */
    final String attribute;
    /** True for the read-only animated view. / 읽기 전용 애니메이션 뷰이면 true. */
    private final boolean readOnly;
    /** Java type used to validate operation arguments. / 연산 인수를 검증하는 Java 타입. */
    private final Class<T> itemType;
    /** Items with their list association in declaration order. / 선언 순서대로 목록에 연결된 항목. */
    private final List<T> items = new ArrayList<T>();
    /** Synchronized spelling of the attribute. / 동기화한 속성 표기. */
    private String observed;

    /** Binds a typed list to an element attribute. / 타입이 있는 목록을 요소 속성에 연결한다. */
    SvgReflectedList(Element owner, String attribute, boolean readOnly, Class<T> itemType) {
        this.owner = owner;
        this.attribute = attribute;
        this.readOnly = readOnly;
        this.itemType = itemType;
    }

    /** Installs a native list interface and an indexed wrapper used by the SVG list APIs. / SVG 목록 API의 네이티브 인터페이스와 인덱스 래퍼를 설치한다. */
    static void install(DomBridge bridge, String name, Class<?> type) {
        bridge.defineInterface(name, null, type, new String[] {"a:length", "a:numberOfItems@Length", "m:getItem(int)", "m:clear()",
            "m:initialize(Object)", "m:insertItemBefore(Object,int)", "m:replaceItem(Object,int)", "m:removeItem(int)", "m:appendItem(Object)"});
        bridge.setFactory(name, new DomBridge.Factory() {
            /** Wraps a native list with its indexed WebIDL access. / 네이티브 목록을 인덱스 WebIDL 접근으로 감싼다. */
            public HostObject create(DomBridge b, JsObject prototype, Object target) {
                return new Wrapper(b, prototype, (SvgReflectedList<?>) target);
            }
        });
    }

    /** Gets the count of live items. / 실시간 항목 수를 반환한다. */
    public int getLength() {
        refresh();
        return items.size();
    }

    /** Returns the live object currently at the index. / 해당 인덱스의 현재 실시간 객체를 반환한다. */
    public T getItem(int index) {
        refresh();
        requireIndex(index);
        return items.get(index);
    }

    /** Removes every item and clears the content attribute value. / 모든 항목을 제거하고 콘텐츠 속성 값을 지운다. */
    public void clear() {
        requireWritable();
        refresh();
        detachAll();
        write();
    }

    /** Replaces all items with one supplied value. / 모든 항목을 제공한 값 하나로 바꾼다. */
    public T initialize(Object value) {
        T checked = requireType(value);
        requireWritable();
        refresh();
        detachAll();
        return insert(checked, 0);
    }

    /** Inserts an item at the given unsigned index or at the end. / 부호 없는 지정 인덱스 또는 목록 끝에 항목을 삽입한다. */
    public T insertItemBefore(Object value, int index) {
        T checked = requireType(value);
        requireWritable();
        refresh();
        return insert(checked, index < 0 || index > items.size() ? items.size() : index);
    }

    /** Replaces an existing item. / 기존 항목 하나를 바꾼다. */
    public T replaceItem(Object value, int index) {
        T checked = requireType(value);
        requireWritable();
        refresh();
        requireIndex(index);
        T attached = attach(checked);
        detach(items.set(index, attached));
        write();
        return attached;
    }

    /** Detaches and returns an existing item. / 기존 항목을 분리해 반환한다. */
    public T removeItem(int index) {
        requireWritable();
        refresh();
        requireIndex(index);
        T removed = items.remove(index);
        detach(removed);
        write();
        return removed;
    }

    /** Appends an item to the end. / 끝에 항목을 추가한다. */
    public T appendItem(Object value) {
        return insertItemBefore(value, -1);
    }

    /** Refreshes the list if a direct DOM mutation changed the attribute. / DOM 직접 변경으로 속성이 달라졌으면 목록을 갱신한다. */
    final void refresh() {
        String current = readOnly ? SvgImage.animatedAttribute(owner, attribute) : null;
        if (current == null) {
            current = owner.getAttributeNS(null, attribute);
        }
        current = current == null ? "" : current;
        if (current.equals(observed)) {
            return;
        }
        observed = current;
        List<T> parsed = parse(current);
        if (readOnly && parsed.size() == items.size()) {
            for (int i = 0; i < parsed.size(); i++) { // 같은 길이의 목록을 표본화할 때 기존 읽기 전용 항목을 갱신한다.
                update(items.get(i), parsed.get(i));
            }
            return;
        }
        detachAll();
        for (T item : parsed) { // 해석한 항목을 목록에 순서대로 붙인다.
            items.add(attach(item));
        }
    }

    /** Serializes the live values to one attribute. / 실시간 값을 한 속성에 직렬화한다. */
    final void write() {
        StringBuilder output = new StringBuilder();
        for (T item : items) { // SVG 목록의 값은 공백으로 구분한다.
            if (output.length() > 0) {
                output.append(' ');
            }
            output.append(spelling(item));
        }
        observed = output.toString();
        owner.setAttributeNS(null, attribute, observed);
    }

    /** Rejects changes through the animated list and its attached values. / 애니메이션 목록과 연결된 값의 변경을 거부한다. */
    final void requireWritable() {
        if (readOnly) {
            throw new DomException("NoModificationAllowedError", DomException.NO_MODIFICATION_ALLOWED_ERR, "Read-only SVG list");
        }
    }

    /** Parses detached items in attribute order. / 속성 순서대로 분리 항목을 해석한다. */
    abstract List<T> parse(String raw);

    /** Applies a sampled value to an existing read-only list item. / 기존 읽기 전용 목록 항목에 표본값을 적용한다. */
    abstract void update(T item, T sample);

    /** Returns the SVG serial spelling of a single item. / 항목 하나의 SVG 직렬화 표기를 반환한다. */
    abstract String spelling(T item);

    /** Attaches a detached item or a copy of one already attached. / 분리 항목 또는 이미 연결된 항목의 복사본을 붙인다. */
    abstract T attach(T value);

    /** Detaches an item without altering its scalar data. / 스칼라 값을 변경하지 않고 항목을 분리한다. */
    abstract void detach(T value);

    /** Inserts an item after validation. / 검증 후 항목을 삽입한다. */
    private T insert(T value, int index) {
        T item = attach(value);
        items.add(index, item);
        write();
        return item;
    }

    /** Detaches all previously observable item objects. / 조회할 수 있었던 이전 항목 객체를 모두 분리한다. */
    private void detachAll() {
        for (T item : items) { // 현재 값을 유지하며 각 항목의 목록 연결을 끊는다.
            detach(item);
        }
        items.clear();
    }

    /** Validates an unsigned SVG list index. / 부호 없는 SVG 목록 인덱스가 유효한지 검증한다. */
    private void requireIndex(int index) {
        if (index < 0 || index >= items.size()) {
            throw DomException.indexSize("SVG list index is out of range");
        }
    }

    /** Checks a list operation's argument type. / 목록 연산 인수 타입을 확인한다. */
    private T requireType(Object item) {
        if (!itemType.isInstance(item)) {
            throw JsException.typeError("Invalid SVG list item");
        }
        return itemType.cast(item);
    }

    /** Implements indexed access to any typed reflected SVG list. / 모든 타입 있는 반영 SVG 목록에 인덱스 접근을 구현한다. */
    private static final class Wrapper extends IndexedObject {
        /** Native list's read access. / 네이티브 목록의 읽기 접근. */
        private static final Source SOURCE = new Source() {
            /** Reads the current length. / 현재 길이를 읽는다. */
            public int length(Object target) {
                return ((SvgReflectedList<?>) target).getLength();
            }

            /** Gets the current item at an index. / 인덱스의 현재 항목을 구한다. */
            public Object item(Object target, int index) {
                return ((SvgReflectedList<?>) target).getItem(index);
            }

            /** Returns no entry for a named lookup. / 이름으로 찾은 항목은 없다. */
            public Object named(Object target, String name) {
                return null;
            }
        };

        /** Wraps any reflected SVG list. / 반영 SVG 목록을 감싼다. */
        Wrapper(DomBridge bridge, JsObject prototype, SvgReflectedList<?> list) {
            super(bridge, prototype, list, SOURCE);
        }

        /** Indicates that WebIDL defines an indexed setter. / WebIDL 인덱스 설정자가 정의됨을 알린다. */
        protected boolean indexedWritable() {
            return true;
        }

        /** Replaces indexed values and forwards other assignments. / 인덱스 값을 교체하고 다른 대입은 위임한다. */
        public boolean set(Object key, JsValue value, JsValue receiver) {
            long index = key instanceof String ? PropertyKeys.arrayIndex((String) key) : -1;
            return index >= 0 && receiver == this ? replace(value, (int) index) : super.set(key, value, receiver);
        }

        /** Applies value descriptors compatible with indexed properties. / 인덱스 프로퍼티와 호환되는 값 기술자를 적용한다. */
        public boolean defineOwnProperty(Object key, PropertyDescriptor descriptor) {
            long index = key instanceof String ? PropertyKeys.arrayIndex((String) key) : -1;
            if (index < 0) {
                return super.defineOwnProperty(key, descriptor);
            }
            return !descriptor.isAccessor() && !Boolean.FALSE.equals(descriptor.writable) && !Boolean.FALSE.equals(descriptor.enumerable)
                    && !Boolean.FALSE.equals(descriptor.configurable) && (descriptor.value == null || replace(descriptor.value, (int) index));
        }

        /** Converts and applies one indexed replacement. / 인덱스 교체 값 하나를 변환해 적용한다. */
        private boolean replace(JsValue value, int index) {
            SvgReflectedList<?> list = (SvgReflectedList<?>) getTarget();
            try {
                list.replaceItem(DomBridge.targetOf(value, list.itemType), index);
                return true;
            } catch (DomException error) {
                throw getBridge().domError(error);
            }
        }
    }
}
