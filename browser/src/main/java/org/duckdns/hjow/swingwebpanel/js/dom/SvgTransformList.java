package org.duckdns.hjow.swingwebpanel.js.dom;

import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.DomMatrix;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.PropertyKeys;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/** A live SVG transform list reflected into a transform attribute. / 변환 속성에 반영되는 실시간 SVG 변환 목록. */
final class SvgTransformList {
    /** Element owning the XML attribute. / XML 속성을 소유한 요소. */
    private final Element element;
    /** Name of the reflected attribute. / 반영 속성 이름. */
    private final String attribute;
    /** Whether this list stands for the animated value. / 애니메이션 값을 나타내는지 여부. */
    private final boolean readOnly;
    /** Typed attached transform items. / 타입이 있는 연결 변환 항목들. */
    private final List<SvgTransformValue> items = new ArrayList<SvgTransformValue>();
    /** Most recently synchronized attribute spelling. / 최근 동기화한 속성 표기. */
    private String observed;

    /** Associates a transform list with a reflected attribute. / 변환 목록을 반영 속성과 연결한다. */
    SvgTransformList(Element element, String attribute, boolean readOnly) {
        this.element = element;
        this.attribute = attribute;
        this.readOnly = readOnly;
    }

    /** Publishes the SVGTransformList interface and indexed replacement. / SVGTransformList 인터페이스와 인덱스 교체를 공개한다. */
    static void install(final DomBridge bridge) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Chooses the SVGTransformList wrapper for a native list. / 네이티브 목록에 SVGTransformList 래퍼를 선택한다. */
            public String classify(Object target) {
                return target instanceof SvgTransformList ? "SVGTransformList" : null;
            }
        });
        JsObject prototype = bridge.defineInterface("SVGTransformList", null, SvgTransformList.class, new String[] {
            "a:length", "a:numberOfItems@Length", "m:getItem(int)", "m:clear()", "m:initialize(Object)",
            "m:insertItemBefore(Object,int)", "m:replaceItem(Object,int)", "m:removeItem(int)", "m:appendItem(Object)", "m:consolidate()"
        }).getPrototype();
        prototype.defineData("createSVGTransformFromMatrix", bridge.getRealm().newFunction("createSVGTransformFromMatrix", 0, new NativeFunction.Call() {
            /** Creates a detached 2D matrix transform without changing the list. / 목록을 변경하지 않고 분리 2D 행렬 변환을 만든다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                if (DomBridge.targetOf(receiver, SvgTransformList.class) == null) {
                    throw JsException.typeError("Illegal invocation");
                }
                return bridge.toJs(SvgTransformValue.from(MatrixBindings.fromInit2D(Js.arg(args, 0))));
            }
        }), true, true, true);
        bridge.setFactory("SVGTransformList", new DomBridge.Factory() {
            /** Creates an indexed transform list wrapper. / 인덱스로 접근하는 변환 목록 래퍼를 만든다. */
            public HostObject create(DomBridge currentBridge, JsObject currentPrototype, Object target) {
                return new IndexedList(currentBridge, currentPrototype, (SvgTransformList) target);
            }
        });
    }

    /** Returns the current number of transforms. / 현재 변환 수를 반환한다. */
    public int getLength() {
        refresh();
        return items.size();
    }

    /** Returns the retained transform at an existing index. / 존재하는 인덱스의 보유 변환을 반환한다. */
    public SvgTransformValue getItem(int index) {
        refresh();
        requireIndex(index);
        return items.get(index);
    }

    /** Detaches and removes all transforms. / 변환을 모두 분리하고 제거한다. */
    public void clear() {
        requireWritable();
        refresh();
        detachAll();
        write();
    }

    /** Replaces all list items with the provided transform. / 목록의 모든 항목을 제공한 변환으로 바꾼다. */
    public SvgTransformValue initialize(Object value) {
        SvgTransformValue item = requireTransform(value);
        requireWritable();
        refresh();
        detachAll();
        return insert(item, 0);
    }

    /** Inserts a transform at the given index, clamped to the end. / 끝 인덱스까지 제한한 위치에 변환을 삽입한다. */
    public SvgTransformValue insertItemBefore(Object value, int index) {
        SvgTransformValue item = requireTransform(value);
        requireWritable();
        refresh();
        return insert(item, index < 0 || index > items.size() ? items.size() : index);
    }

    /** Replaces an existing transform at an unsigned index. / 부호 없는 인덱스에서 기존 변환을 바꾼다. */
    public SvgTransformValue replaceItem(Object value, int index) {
        SvgTransformValue item = requireTransform(value);
        requireWritable();
        refresh();
        requireIndex(index);
        SvgTransformValue attached = attach(item);
        items.set(index, attached).list = null;
        write();
        return attached;
    }

    /** Detaches and returns an existing transform. / 기존 변환을 분리해 반환한다. */
    public SvgTransformValue removeItem(int index) {
        requireWritable();
        refresh();
        requireIndex(index);
        SvgTransformValue item = items.remove(index);
        item.list = null;
        write();
        return item;
    }

    /** Appends the provided or copied transform. / 제공하거나 복제한 변환을 끝에 추가한다. */
    public SvgTransformValue appendItem(Object value) {
        return insertItemBefore(value, -1);
    }

    /** Replaces a nonempty list with its composite affine matrix. / 비어 있지 않은 목록을 합성 아핀 행렬로 교체한다. */
    public SvgTransformValue consolidate() {
        requireWritable();
        refresh();
        if (items.isEmpty()) {
            return null;
        }
        AffineTransform matrix = new AffineTransform();
        for (SvgTransformValue transform : items) { // 그리기와 같은 순서로 각 행렬을 뒤에 곱한다.
            matrix.concatenate(transform.affine());
        }
        return initialize(SvgTransformValue.from(new DomMatrix(matrix.getScaleX(), matrix.getShearY(),
                matrix.getShearX(), matrix.getScaleY(), matrix.getTranslateX(), matrix.getTranslateY())));
    }

    /** Resynchronizes items after a direct content attribute edit. / 콘텐츠 속성을 직접 편집한 뒤 항목을 동기화한다. */
    void refresh() {
        String raw = readOnly ? SvgImage.animatedAttribute(element, attribute) : null;
        if (raw == null) {
            raw = element.getAttributeNS(null, attribute);
        }
        raw = raw == null ? "" : raw;
        if (raw.equals(observed)) {
            return;
        }
        observed = raw;
        detachAll();
        for (String spelling : SvgImage.parseTransformItems(raw)) { // 렌더러가 검증한 각 함수를 원래 타입으로 유지한다.
            SvgTransformValue item = SvgTransformValue.from(spelling);
            item.list = this;
            items.add(item);
        }
    }

    /** Writes every attached transform to the original XML attribute. / 연결된 변환을 모두 원래 XML 속성에 쓴다. */
    void write() {
        StringBuilder value = new StringBuilder();
        for (SvgTransformValue item : items) { // 규격의 함수 사이 공백으로 항목을 연결한다.
            if (value.length() > 0) {
                value.append(' ');
            }
            value.append(item.source());
        }
        observed = value.toString();
        element.setAttributeNS(null, attribute, observed);
    }

    /** Rejects mutation of the animated view and its items. / 애니메이션 뷰와 그 항목의 변경을 거부한다. */
    void requireWritable() {
        if (readOnly) {
            throw new DomException("NoModificationAllowedError", DomException.NO_MODIFICATION_ALLOWED_ERR, "Read-only SVG transform list");
        }
    }

    /** Inserts a native transform after checking its ownership. / 소유권을 확인한 후 네이티브 변환을 삽입한다. */
    private SvgTransformValue insert(SvgTransformValue item, int index) {
        SvgTransformValue value = attach(item);
        items.add(index, value);
        write();
        return value;
    }

    /** Retains a detached item and copies a transform already in a list. / 분리 항목을 사용하고 목록에 이미 있는 변환을 복제한다. */
    private SvgTransformValue attach(SvgTransformValue item) {
        item.sync();
        SvgTransformValue value = item.list == null ? item : SvgTransformValue.from(item.source());
        value.list = this;
        return value;
    }

    /** Keeps removed item values alive independently of the list. / 제거한 항목이 목록과 별개로 값을 유지하도록 한다. */
    private void detachAll() {
        for (SvgTransformValue item : items) { // 이전 항목 객체에서 소유 목록만 끊는다.
            item.list = null;
        }
        items.clear();
    }

    /** Checks that a list index is in range. / 목록 인덱스 범위를 확인한다. */
    private void requireIndex(int index) {
        if (index < 0 || index >= items.size()) {
            throw DomException.indexSize("SVG transform list index is out of range");
        }
    }

    /** Validates the item argument as an SVGTransform. / 항목 인수가 SVGTransform인지 검증한다. */
    private static SvgTransformValue requireTransform(Object transform) {
        if (!(transform instanceof SvgTransformValue)) {
            throw JsException.typeError("An SVGTransform is required");
        }
        return (SvgTransformValue) transform;
    }

    /** Exposes native list indexes using WebIDL property behavior. / WebIDL 프로퍼티 동작을 사용해 네이티브 목록 인덱스를 노출한다. */
    private static final class IndexedList extends IndexedObject {
        /** Source of the live indexed transforms. / 실시간 인덱스 변환 출처. */
        private static final Source SOURCE = new Source() {
            /** Returns the current count. / 현재 항목 수를 반환한다. */
            public int length(Object target) {
                return ((SvgTransformList) target).getLength();
            }

            /** Returns the native item for an existing index. / 존재하는 인덱스의 네이티브 항목을 반환한다. */
            public Object item(Object target, int index) {
                return ((SvgTransformList) target).getItem(index);
            }

            /** Named lookups have no SVGTransformList results. / 이름으로 조회하는 SVGTransformList 결과는 없다. */
            public Object named(Object target, String name) {
                return null;
            }
        };

        /** Wraps the native list with its registered prototype. / 네이티브 목록을 등록 프로토타입으로 감싼다. */
        IndexedList(DomBridge bridge, JsObject prototype, SvgTransformList target) {
            super(bridge, prototype, target, SOURCE);
        }

        /** Reports the indexed setter defined for the interface. / 인터페이스에 정의한 인덱스 설정자를 알린다. */
        protected boolean indexedWritable() {
            return true;
        }

        /** Dispatches indexed and ordinary writes. / 인덱스 쓰기와 일반 쓰기를 구분해 전달한다. */
        public boolean set(Object key, JsValue value, JsValue receiver) {
            long index = key instanceof String ? PropertyKeys.arrayIndex((String) key) : -1;
            return index >= 0 && receiver == this ? replace((int) index, value) : super.set(key, value, receiver);
        }

        /** Applies indexed value definitions when their attributes are compatible. / 인덱스 기술자의 프로퍼티 설정이 호환될 때 값을 적용한다. */
        public boolean defineOwnProperty(Object key, PropertyDescriptor descriptor) {
            long index = key instanceof String ? PropertyKeys.arrayIndex((String) key) : -1;
            if (index < 0) {
                return super.defineOwnProperty(key, descriptor);
            }
            return !descriptor.isAccessor() && !Boolean.FALSE.equals(descriptor.writable) && !Boolean.FALSE.equals(descriptor.enumerable)
                    && !Boolean.FALSE.equals(descriptor.configurable) && (descriptor.value == null || replace((int) index, descriptor.value));
        }

        /** Converts the supplied wrapper and reports DOM list errors. / 제공 래퍼를 변환하고 DOM 목록 오류를 전달한다. */
        private boolean replace(int index, JsValue value) {
            try {
                ((SvgTransformList) getTarget()).replaceItem(DomBridge.targetOf(value, SvgTransformValue.class), index);
                return true;
            } catch (DomException failure) {
                throw getBridge().domError(failure);
            }
        }
    }
}
