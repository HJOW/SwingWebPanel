package org.duckdns.hjow.swingwebpanel.js.interp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.PrivateElements;
import org.duckdns.hjow.swingwebpanel.js.ast.Node;

/**
 * Runtime storage for class fields and private elements. It is separate from ordinary object properties so private names,
 * brand checks and static private storage cannot be observed through property reflection. The elements of an instance are
 * attached to the instance itself (plan item P67-02).
 * <p>
 * 클래스 필드와 private 요소의 실행 저장소이다. 일반 객체 프로퍼티와 분리되어 private 이름, brand 검사,
 * static private 저장소를 프로퍼티 리플렉션으로 관찰할 수 없다. 인스턴스의 요소는 인스턴스 자신에 붙인다(계획 항목 P67-02).
 */
final class ClassRuntime {

    /**
     * The private elements that one class added to one object, linked to those of the other classes.
     * <p>
     * 클래스 하나가 객체 하나에 추가한 private 요소. 다른 클래스의 요소와 연결된다.
     */
    private static final class Slots extends PrivateElements {

        /**
         * The class that added the elements.
         * <p>
         * 요소를 추가한 클래스.
         */
        private final Brand brand;

        /**
         * Field values at {@link PrivateDefinition#index}; null until the field has been added.
         * <p>
         * {@link PrivateDefinition#index} 자리의 필드 값. 필드를 추가하기 전에는 null.
         */
        private final JsValue[] values;

        /**
         * Elements that another class added later, or null.
         * <p>
         * 다른 클래스가 나중에 추가한 요소. 없으면 null.
         */
        private Slots next;

        /**
         * Creates the storage of one class.
         * <p>
         * 클래스 하나의 저장소를 만든다.
         *
         * @param brand the class / 클래스
         */
        private Slots(Brand brand) {
            this.brand = brand;
            this.values = brand.instanceFields == 0 ? NO_VALUES : new JsValue[brand.instanceFields];
        }

        /**
         * Finds the storage of a class on an object.
         * <p>
         * 객체에서 클래스의 저장소를 찾는다.
         *
         * @param object the object / 객체
         * @param brand  the class / 클래스
         * @return the storage, or null if the class added nothing / 저장소. 그 클래스가 추가한 것이 없으면 null
         */
        static Slots find(JsObject object, Brand brand) {
            Slots s = (Slots) of(object);
            // 이 객체에 요소를 추가한 클래스를 차례로 비교한다.
            while (s != null && s.brand != brand) {
                s = s.next;
            }
            return s;
        }

        /**
         * Adds an empty storage for a class that has none on the object.
         * <p>
         * 객체에 저장소가 없는 클래스의 빈 저장소를 더한다.
         *
         * @param object the object / 객체
         * @param brand  the class / 클래스
         * @return the storage / 저장소
         */
        static Slots add(JsObject object, Brand brand) {
            Slots added = new Slots(brand);
            Slots s = (Slots) of(object);
            if (s == null) {
                attach(object, added);
                return added;
            }
            // 첫 저장소는 객체에 붙은 채로 두고 끝에 잇는다.
            while (s.next != null) {
                s = s.next;
            }
            s.next = added;
            return added;
        }
    }

    /**
     * Shared empty value array of classes without private instance fields.
     * <p>
     * private 인스턴스 필드가 없는 클래스가 함께 쓰는 빈 값 배열.
     */
    private static final JsValue[] NO_VALUES = new JsValue[0];

    /**
     * No instances.
     * <p>
     * 인스턴스를 만들지 않는다.
     */
    private ClassRuntime() {
    }

    /**
     * One class private environment and its ordered instance fields.
     * <p>
     * 클래스 하나의 private 환경과 순서가 있는 인스턴스 필드.
     */
    static final class Brand {

        /**
         * Enclosing lexical class brand.
         * <p>
         * 바깥 렉시컬 클래스 brand.
         */
        final Brand parent;

        /**
         * Private declarations owned by this class.
         * <p>
         * 이 클래스가 소유한 private 선언.
         */
        final Map<String, PrivateDefinition> privates = new HashMap<String, PrivateDefinition>();

        /**
         * Instance field definitions in source order.
         * <p>
         * 소스 순서의 인스턴스 필드 정의.
         */
        final List<Field> fields = new ArrayList<Field>();

        /** Whether this class declares private instance methods or accessors. / private 인스턴스 메서드나 접근자 선언 여부. */
        boolean hasInstancePrivateMethods;

        /** Number of private instance fields declared by this class. / 이 클래스가 선언한 private 인스턴스 필드 수. */
        int instanceFields;

        /**
         * Class constructor that owns static private slots.
         * <p>
         * static private 슬롯을 소유하는 클래스 생성자.
         */
        ScriptFunction constructor;

        /**
         * Creates a brand.
         * <p>
         * brand 를 만든다.
         *
         * @param parent outer lexical brand / 바깥 brand
         */
        Brand(Brand parent) {
            this.parent = parent;
        }

        /**
         * Resolves a private name through the lexical class chain.
         * <p>
         * 렉시컬 클래스 체인에서 private 이름을 해석한다.
         *
         * @param name private name / private 이름
         * @return owning brand, or null / 소유 brand. 없으면 null
         */
        Brand resolve(String name) {
            Brand b = this;
            // 안쪽 클래스부터 바깥 클래스까지 같은 private 이름 선언을 찾는다.
            while (b != null) {
                if (b.privates.containsKey(name)) {
                    return b;
                }
                b = b.parent;
            }
            return null;
        }
    }

    /**
     * One evaluated instance field definition.
     * <p>
     * 평가가 끝난 인스턴스 필드 정의 하나.
     */
    static final class Field {

        /**
         * Evaluated string/symbol key, or private name.
         * <p>
         * 평가한 문자열/심볼 키 또는 private 이름.
         */
        final Object key;

        /**
         * True for a private field.
         * <p>
         * private 필드이면 true.
         */
        final boolean privateField;

        /**
         * Initializer expression, or null.
         * <p>
         * 초기화 식. 없으면 null.
         */
        final Node initializer;

        /**
         * Creates a field definition.
         * <p>
         * 필드 정의를 만든다.
         *
         * @param key          evaluated key / 평가한 키
         * @param privateField true for private / private 이면 true
         * @param initializer  initializer / 초기화 식
         */
        Field(Object key, boolean privateField, Node initializer) {
            this.key = key;
            this.privateField = privateField;
            this.initializer = initializer;
        }
    }

    /**
     * One private declaration and its shared runtime state.
     * <p>
     * private 선언 하나와 공유 실행 상태.
     */
    static final class PrivateDefinition {

        /**
         * True for static storage.
         * <p>
         * static 저장소이면 true.
         */
        final boolean staticElement;

        /**
         * Field value for static fields, or null until the field has been added to the constructor.
         * <p>
         * static 필드 값. 필드를 생성자에 추가하기 전에는 null.
         */
        JsValue staticValue;

        /**
         * Method, getter or field-present marker.
         * <p>
         * 메서드, getter 또는 필드 존재 표시.
         */
        ScriptFunction getter;

        /**
         * Setter function.
         * <p>
         * setter 함수.
         */
        ScriptFunction setter;

        /**
         * Private method function.
         * <p>
         * private 메서드 함수.
         */
        ScriptFunction method;

        /**
         * True for a private data field.
         * <p>
         * private 데이터 필드이면 true.
         */
        boolean field;

        /**
         * Position of a private instance field in the storage of its class.
         * <p>
         * 클래스 저장소에서 private 인스턴스 필드의 위치.
         */
        int index;

        /**
         * Creates a declaration.
         * <p>
         * 선언을 만든다.
         *
         * @param staticElement true for static / static 이면 true
         */
        PrivateDefinition(boolean staticElement) {
            this.staticElement = staticElement;
        }
    }

    /**
     * Adds the private methods and accessors before instance field initializers run.
     * <p>
     * 인스턴스 필드 초기화 식을 실행하기 전에 private 메서드와 접근자를 추가한다.
     *
     * @param object receiver / 수신자
     * @param brand  class brand / 클래스 brand
     */
    static void addMethods(JsObject object, Brand brand) {
        object.ensureCanAddPrivateElement();
        if (Slots.find(object, brand) != null) {
            throw JsException.typeError("Private methods already exist on this object");
        }
        Slots.add(object, brand);
    }

    /**
     * Adds an initialized private field to the receiver.
     * <p>
     * 초기화한 private 필드를 수신자에 추가한다.
     *
     * @param object receiver / 수신자
     * @param brand class brand / 클래스 brand
     * @param name field name / 필드 이름
     * @param value initialized value / 초기화한 값
     */
    static void addField(JsObject object, Brand brand, String name, JsValue value) {
        object.ensureCanAddPrivateElement();
        Slots slots = Slots.find(object, brand);
        if (slots == null) {
            slots = Slots.add(object, brand);
        }
        int index = brand.privates.get(name).index;
        if (slots.values[index] != null) {
            throw JsException.typeError("Private field '" + name + "' already exists on this object");
        }
        slots.values[index] = value;
    }

    /**
     * Tests the private in operator.
     * <p>
     * private in 연산자를 검사한다.
     *
     * @param active active class brand / 실행 중 클래스 brand
     * @param name   private name / private 이름
     * @param value  candidate receiver / 후보 수신자
     * @return true when the brand is present / brand 가 있으면 true
     */
    static boolean has(Brand active, String name, JsValue value) {
        if (!(value instanceof JsObject)) {
            throw JsException.typeError("Right-hand side of private in must be an object");
        }
        Brand owner = resolve(active, name);
        return hasInstalled(owner, owner.privates.get(name), value);
    }

    /**
     * Reads a private field, method or accessor.
     * <p>
     * private 필드, 메서드, 접근자를 읽는다.
     *
     * @param active active brand / 실행 중 brand
     * @param name   private name / private 이름
     * @param receiver receiver / 수신자
     * @param callThis this value for a getter / getter this 값
     * @return value / 값
     */
    static JsValue get(Brand active, String name, JsValue receiver, JsValue callThis) {
        Brand owner = resolve(active, name);
        PrivateDefinition def = owner.privates.get(name);
        if (!hasInstalled(owner, def, receiver)) {
            throw brandError();
        }
        if (def.getter != null) {
            return def.getter.call(callThis, new JsValue[0]);
        }
        if (def.method != null) {
            return def.method;
        }
        if (def.field) {
            if (def.staticElement) {
                return def.staticValue;
            }
            return Slots.find((JsObject) receiver, owner).values[def.index];
        }
        return Js.UNDEFINED;
    }

    /**
     * Writes a private field or calls a private setter.
     * <p>
     * private 필드를 쓰거나 setter 를 호출한다.
     *
     * @param active active brand / 실행 중 brand
     * @param name private name / private 이름
     * @param receiver receiver / 수신자
     * @param callThis this value / this 값
     * @param value value to write / 쓸 값
     */
    static void put(Brand active, String name, JsValue receiver, JsValue callThis, JsValue value) {
        Brand owner = resolve(active, name);
        PrivateDefinition def = owner.privates.get(name);
        if (!hasInstalled(owner, def, receiver)) {
            throw brandError();
        }
        if (def.setter != null) {
            def.setter.call(callThis, new JsValue[] { value });
            return;
        }
        if (def.field) {
            if (def.staticElement) {
                def.staticValue = value;
            } else {
                Slots.find((JsObject) receiver, owner).values[def.index] = value;
            }
            return;
        }
        throw JsException.typeError("Private member '#" + name + "' is not writable");
    }

    /**
     * Reports whether the particular private element has been installed on the receiver.
     * <p>
     * 지정한 private 요소가 수신자에 설치되었는지 확인한다.
     *
     * @param owner class brand / 클래스 brand
     * @param def private declaration / private 선언
     * @param receiver candidate receiver / 수신자 후보
     * @return whether the private element is present / private 요소의 설치 여부
     */
    private static boolean hasInstalled(Brand owner, PrivateDefinition def, JsValue receiver) {
        if (def.staticElement) {
            // static 필드는 초기화 식이 끝나 추가되기 전에는 없는 것으로 본다.
            return receiver == owner.constructor && (!def.field || def.staticValue != null);
        }
        if (!(receiver instanceof JsObject)) {
            return false;
        }
        Slots slots = Slots.find((JsObject) receiver, owner);
        return slots != null && (!def.field || slots.values[def.index] != null);
    }

    /**
     * Resolves a declaration or throws a TypeError.
     * <p>
     * 선언을 해석하고 없으면 TypeError 를 던진다.
     */
    private static Brand resolve(Brand active, String name) {
        Brand owner = active == null ? null : active.resolve(name);
        if (owner == null) {
            throw JsException.typeError("Private name '#" + name + "' is not declared in this class");
        }
        return owner;
    }

    /**
     * Creates the private brand TypeError.
     * <p>
     * private brand TypeError 를 만든다.
     */
    private static JsException brandError() {
        return JsException.typeError("Receiver is not branded for this private member");
    }
}

