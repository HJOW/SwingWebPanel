package org.duckdns.hjow.swingwebpanel.js.dom;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.PropertyKeys;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/** Reflects number lists with mutable base items and read-only animated views. / 변경 가능한 기본 항목과 읽기 전용 애니메이션 뷰로 숫자 목록을 반영한다. */
final class SvgAnimatedNumbers {
    /** Base list associated with the owning attribute. / 소유 속성에 연결한 기본 목록. */
    private final Numbers base;
    /** Read-only list associated with the same attribute. / 같은 속성에 연결한 읽기 전용 목록. */
    private final Numbers animated;

    /** Creates both list views for a numeric SVG attribute. / 숫자 SVG 속성의 두 목록 뷰를 만든다. */
    SvgAnimatedNumbers(Element owner, String attribute) {
        base = new Numbers(owner, attribute, false);
        animated = new Numbers(owner, attribute, true);
    }

    /** Returns the writable list view. / 쓰기 가능한 목록 뷰를 반환한다. */
    public Numbers getBaseVal() {
        return base;
    }

    /** Returns the read-only list view. / 읽기 전용 목록 뷰를 반환한다. */
    public Numbers getAnimVal() {
        return animated;
    }

    /** Defines number and list wrappers with live indexed access. / 실시간 인덱스 접근을 포함해 숫자와 목록 래퍼를 정의한다. */
    static void install(final DomBridge bridge) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Finds the SVG number interface for a Java reflector. / Java 반영 객체의 SVG 숫자 인터페이스를 찾는다. */
            public String classify(Object target) {
                if (target instanceof SvgAnimatedNumbers) {
                    return "SVGAnimatedNumberList";
                }
                if (target instanceof Numbers) {
                    return "SVGNumberList";
                }
                return target instanceof NumberValue ? "SVGNumber" : null;
            }
        });
        bridge.defineInterface("SVGNumber", null, NumberValue.class, new String[] {"a:value="});
        bridge.defineInterface("SVGAnimatedNumberList", null, SvgAnimatedNumbers.class, new String[] {"a:baseVal", "a:animVal"});
        bridge.defineInterface("SVGNumberList", null, Numbers.class, new String[] {"a:length", "a:numberOfItems@Length",
            "m:clear()", "m:initialize(Object)", "m:getItem(int)", "m:insertItemBefore(Object,int)", "m:replaceItem(Object,int)",
            "m:removeItem(int)", "m:appendItem(Object)"});
        bridge.setFactory("SVGNumberList", new DomBridge.Factory() {
            /** Creates a wrapper with WebIDL indexed writes. / WebIDL 인덱스 쓰기를 지원하는 래퍼를 만든다. */
            public HostObject create(DomBridge currentBridge, JsObject prototype, Object target) {
                return new NumberListObject(currentBridge, prototype, (Numbers) target);
            }
        });
        JsObject svg = bridge.getInterface("SVGSVGElement").getPrototype();
        svg.defineData("createSVGNumber", bridge.getRealm().newFunction("createSVGNumber", 0, new NativeFunction.Call() {
            /** Creates a detached zero-valued number from an SVG root. / SVG 루트에서 값이 0인 분리 숫자를 만든다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                Element root = (Element) DomBridge.targetOf(receiver, Element.class);
                if (root == null || !Namespaces.SVG.equals(root.getNamespaceURI()) || !"svg".equals(root.getLocalName())) {
                    throw JsException.typeError("Illegal invocation");
                }
                return bridge.toJs(new NumberValue(0, null));
            }
        }), true, true, true);
    }

    /** Stores one SVG number, either detached or associated with its list. / 분리 상태이거나 목록에 속한 SVG 숫자 하나를 저장한다. */
    static final class NumberValue {
        /** Current number in WebIDL float precision. / WebIDL float 정밀도의 현재 숫자. */
        private float value;
        /** List holding this item, or null after detachment. / 항목을 보관하는 목록. 분리되면 null. */
        private Numbers list;

        /** Captures the numeric value and its optional list. / 숫자 값과 선택 목록을 보관한다. */
        NumberValue(float value, Numbers list) {
            this.value = value;
            this.list = list;
        }

        /** Reads the live number, detaching after external attribute replacement. / 외부 속성 교체 후 분리하고 실시간 숫자를 읽는다. */
        public double getValue() {
            if (list != null) {
                list.refresh();
            }
            return value;
        }

        /** Updates the number and its reflected attribute when attached. / 숫자와 연결된 반영 속성을 변경한다. */
        public void setValue(double updated) {
            if (list != null) {
                list.refresh();
            }
            if (list != null) {
                list.requireWritable();
            }
            float rounded = (float) updated;
            if (Float.isNaN(rounded) || Float.isInfinite(rounded)) {
                throw JsException.typeError("SVGNumber must be finite");
            }
            value = rounded;
            if (list != null) {
                list.write();
            }
        }
    }

    /** Maintains identity of retained number objects until the attribute is rewritten. / 속성이 다시 쓰일 때까지 보유한 숫자 객체의 동일성을 유지한다. */
    static final class Numbers {
        /** Identity matrix fallback used by feColorMatrix. / feColorMatrix가 기본으로 쓰는 항등 행렬. */
        private static final String IDENTITY_MATRIX = "1 0 0 0 0 0 1 0 0 0 0 0 1 0 0 0 0 0 1 0";
        /** Owning element. / 소유 요소. */
        private final Element element;
        /** Reflected XML attribute. / 반영 XML 속성. */
        private final String attribute;
        /** Whether this is the animated view. / 애니메이션 뷰인지 여부. */
        private final boolean readOnly;
        /** Attached live numbers in order. / 순서대로 연결된 실시간 숫자. */
        private final List<NumberValue> items = new ArrayList<NumberValue>();
        /** Last reflected value after applying defaults. / 기본값을 반영한 최근 속성 값. */
        private String observed;

        /** Associates one list view with an element and its attribute. / 목록 뷰 하나를 요소 및 속성과 연결한다. */
        Numbers(Element element, String attribute, boolean readOnly) {
            this.element = element;
            this.attribute = attribute;
            this.readOnly = readOnly;
        }

        /** Returns the number of values after synchronization. / 동기화 뒤 목록의 값 수를 반환한다. */
        public int getLength() {
            refresh();
            return items.size();
        }

        /** Reads a live item, using the unsigned DOM index. / DOM의 부호 없는 인덱스로 실시간 항목을 읽는다. */
        public NumberValue getItem(int index) {
            refresh();
            requireIndex(index);
            return items.get(index);
        }

        /** Clears and detaches the list's former items. / 목록을 지우고 기존 항목을 분리한다. */
        public void clear() {
            requireWritable();
            refresh();
            detachAll();
            write();
        }

        /** Replaces the list with one number. / 목록을 숫자 하나로 바꾼다. */
        public NumberValue initialize(Object value) {
            NumberValue newItem = requireNumber(value);
            requireWritable();
            refresh();
            detachAll();
            return insert(newItem, 0);
        }

        /** Inserts a number at the requested position or at the end. / 요청한 위치나 목록 끝에 숫자를 삽입한다. */
        public NumberValue insertItemBefore(Object value, int index) {
            NumberValue newItem = requireNumber(value);
            requireWritable();
            refresh();
            return insert(newItem, index < 0 || index > items.size() ? items.size() : index);
        }

        /** Replaces an existing item with a new or copied number. / 기존 항목을 새 숫자나 복제한 숫자로 교체한다. */
        public NumberValue replaceItem(Object value, int index) {
            NumberValue newItem = requireNumber(value);
            requireWritable();
            refresh();
            requireIndex(index);
            NumberValue attached = attach(newItem);
            items.set(index, attached).list = null;
            write();
            return attached;
        }

        /** Detaches and returns one item. / 항목 하나를 분리해 반환한다. */
        public NumberValue removeItem(int index) {
            requireWritable();
            refresh();
            requireIndex(index);
            NumberValue value = items.remove(index);
            value.list = null;
            write();
            return value;
        }

        /** Appends an SVG number to the end of the list. / SVG 숫자를 목록 끝에 추가한다. */
        public NumberValue appendItem(Object value) {
            return insertItemBefore(value, -1);
        }

        /** Synchronizes the list after a direct XML attribute update. / XML 속성을 직접 바꾼 뒤 목록을 동기화한다. */
        void refresh() {
            String raw = element.getAttributeNS(null, attribute);
            if (raw == null && "values".equals(attribute) && "feColorMatrix".equals(element.getLocalName())) {
                String mode = element.getAttributeNS(null, "type");
                raw = "saturate".equals(mode) ? "1" : "hueRotate".equals(mode) ? "0"
                        : "luminanceToAlpha".equals(mode) ? "" : IDENTITY_MATRIX;
            }
            if (raw == null) {
                raw = "";
            }
            if (raw.equals(observed)) {
                return;
            }
            observed = raw;
            detachAll();
            double[] parsed = SvgImage.parseNumberValues(raw);
            if (parsed != null) {
                for (double value : parsed) { // 파싱한 값을 순서대로 SVGNumber 객체로 연결한다.
                    items.add(new NumberValue((float) value, this));
                }
            }
        }

        /** Serializes the current items to the attribute without detaching them. / 현재 항목을 분리하지 않고 속성에 직렬화한다. */
        void write() {
            StringBuilder text = new StringBuilder();
            for (NumberValue number : items) { // 항목 사이에 공백 하나를 넣는다.
                if (text.length() > 0) {
                    text.append(' ');
                }
                text.append(Float.toString(number.value));
            }
            observed = text.toString();
            element.setAttributeNS(null, attribute, observed);
        }

        /** Rejects writes to the animated view or its attached numbers. / 애니메이션 뷰와 연결된 숫자의 쓰기를 거부한다. */
        void requireWritable() {
            if (readOnly) {
                throw new DomException("NoModificationAllowedError", DomException.NO_MODIFICATION_ALLOWED_ERR, "Read-only SVG number list");
            }
        }

        /** Releases the old objects while preserving their numeric values. / 기존 객체의 숫자 값을 보존하면서 분리한다. */
        private void detachAll() {
            for (NumberValue number : items) { // 보유 중인 래퍼가 다른 값을 가리키지 않게 한다.
                number.list = null;
            }
            items.clear();
        }

        /** Attaches a detached or copied item at a valid position. / 유효한 위치에 분리 또는 복제한 항목을 붙인다. */
        private NumberValue insert(NumberValue number, int index) {
            NumberValue attached = attach(number);
            items.add(index, attached);
            write();
            return attached;
        }

        /** Copies a number already attached to any list. / 다른 목록에 이미 연결된 숫자를 복제한다. */
        private NumberValue attach(NumberValue number) {
            float value = (float) number.getValue();
            NumberValue attached = number.list == null ? number : new NumberValue(value, this);
            attached.list = this;
            return attached;
        }

        /** Checks an index before accessing an item. / 항목 접근 전 인덱스를 확인한다. */
        private void requireIndex(int index) {
            if (index < 0 || index >= items.size()) {
                throw DomException.indexSize("SVG number list index is out of range");
            }
        }

        /** Validates the argument's SVGNumber brand. / 인수의 SVGNumber 브랜드를 검증한다. */
        private static NumberValue requireNumber(Object value) {
            if (!(value instanceof NumberValue)) {
                throw JsException.typeError("An SVGNumber is required");
            }
            return (NumberValue) value;
        }
    }

    /** Connects JavaScript indexed properties to the same checked list operations. / JavaScript 인덱스 프로퍼티를 동일한 검증 목록 연산에 연결한다. */
    private static final class NumberListObject extends IndexedObject {
        /** Numeric-only property source for both list views. / 두 목록 뷰에 쓸 숫자 인덱스 전용 출처. */
        private static final IndexedObject.Source SOURCE = new IndexedObject.Source() {
            /** Returns the live size. / 실시간 길이를 반환한다. */
            public int length(Object target) {
                return ((Numbers) target).getLength();
            }

            /** Returns a live indexed SVGNumber. / 인덱스의 실시간 SVGNumber를 반환한다. */
            public Object item(Object target, int index) {
                return ((Numbers) target).getItem(index);
            }

            /** Returns no match for named lookups. / 이름 조회 결과는 항상 없다. */
            public Object named(Object target, String name) {
                return null;
            }
        };

        /** Wraps the reflected list. / 반영 목록을 감싼다. */
        NumberListObject(DomBridge bridge, JsObject prototype, Numbers list) {
            super(bridge, prototype, list, SOURCE);
        }

        /** Reports that this interface has an indexed setter. / 이 인터페이스에 인덱스 쓰기 접근자가 있음을 알린다. */
        protected boolean indexedWritable() {
            return true;
        }

        /** Replaces an indexed item or delegates an ordinary property write. / 인덱스 항목을 교체하거나 일반 프로퍼티 쓰기를 위임한다. */
        public boolean set(Object key, JsValue value, JsValue receiver) {
            long index = key instanceof String ? PropertyKeys.arrayIndex((String) key) : -1;
            if (index >= 0 && receiver == this) {
                return replace(value, (int) index);
            }
            return super.set(key, value, receiver);
        }

        /** Applies legacy indexed property definitions as list replacements. / 레거시 인덱스 프로퍼티 정의를 목록 교체로 적용한다. */
        public boolean defineOwnProperty(Object key, PropertyDescriptor descriptor) {
            long index = key instanceof String ? PropertyKeys.arrayIndex((String) key) : -1;
            if (index < 0) {
                return super.defineOwnProperty(key, descriptor);
            }
            return !descriptor.isAccessor() && !Boolean.FALSE.equals(descriptor.writable) && !Boolean.FALSE.equals(descriptor.enumerable)
                    && !Boolean.FALSE.equals(descriptor.configurable) && (descriptor.value == null || replace(descriptor.value, (int) index));
        }

        /** Converts wrapper arguments and translates list failures to the owning realm. / 래퍼 인수를 변환하고 목록 오류를 소유 렐름으로 전달한다. */
        private boolean replace(JsValue value, int index) {
            try {
                ((Numbers) getTarget()).replaceItem(DomBridge.targetOf(value, NumberValue.class), index);
                return true;
            } catch (DomException failure) {
                throw getBridge().domError(failure);
            }
        }
    }
}
