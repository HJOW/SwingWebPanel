package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;

/**
 * The parts of Web IDL that the WebAssembly interfaces need: property
 * attributes of operations, attributes and interface objects, argument counts,
 * dictionaries and {@code [EnforceRange] unsigned long} conversion.
 * <p>
 * WebAssembly 인터페이스에 필요한 Web IDL 부분이다: 연산·속성·인터페이스 객체의
 * 프로퍼티 속성, 인수 개수, 사전, {@code [EnforceRange] unsigned long} 변환.
 */
final class WebIdl {
    /** Largest unsigned long. / unsigned long 의 최댓값. */
    private static final double MAX_UNSIGNED_LONG = 4294967295.0;

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WebIdl() {
    }

    /**
     * Defines a regular operation: writable, enumerable and configurable.
     * 일반 연산을 정의한다: 쓰기·열거·설정 가능.
     *
     * @param realm realm / realm
     * @param target object receiving the operation / 연산을 받을 객체
     * @param name operation name / 연산 이름
     * @param length number of required arguments / 필수 인수 수
     * @param call behaviour / 동작
     */
    static void operation(JsRealm realm, JsObject target, String name, int length, NativeFunction.Call call) {
        target.defineOwnProperty(name, PropertyDescriptor.data(
                new NativeFunction(realm, name, length, call), true, true, true));
    }

    /**
     * Defines an attribute accessor: enumerable and configurable.
     * 속성 접근자를 정의한다: 열거·설정 가능.
     *
     * @param realm realm / realm
     * @param target interface prototype / 인터페이스 프로토타입
     * @param name attribute name / 속성 이름
     * @param getter getter behaviour / getter 동작
     * @param setter setter behaviour, or null for a readonly attribute / setter 동작. 읽기 전용이면 null
     */
    static void attribute(JsRealm realm, JsObject target, String name, NativeFunction.Call getter,
            NativeFunction.Call setter) {
        NativeFunction get = new NativeFunction(realm, "get " + name, 0, getter);
        NativeFunction set = setter == null ? null : new NativeFunction(realm, "set " + name, 1, setter);
        target.defineOwnProperty(name, PropertyDescriptor.accessor(get, set, true, true));
    }

    /**
     * Installs an interface object on the namespace with its prototype, class string and realm intrinsic.
     * 네임스페이스에 인터페이스 객체와 프로토타입, 클래스 문자열, realm 내장 객체를 설치한다.
     *
     * @param realm realm / realm
     * @param namespace WebAssembly namespace / WebAssembly 네임스페이스
     * @param name interface name / 인터페이스 이름
     * @param length number of required constructor arguments / 생성자 필수 인수 수
     * @param construct constructor behaviour / 생성 동작
     * @return the interface prototype object / 인터페이스 프로토타입 객체
     */
    static JsObject interfaceObject(JsRealm realm, JsObject namespace, final String name, int length,
            NativeFunction.Construct construct) {
        JsObject prototype = new JsObject(realm.getObjectPrototype());
        NativeFunction constructor = new NativeFunction(realm, name, length, new NativeFunction.Call() {
            /** Rejects a call without new. / new 없는 호출을 거부한다. */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                throw JsException.typeError("WebAssembly." + name + " is a constructor and must be called with new");
            }
        }, construct);
        constructor.defineOwnProperty("prototype", PropertyDescriptor.data(prototype, false, false, false));
        prototype.defineOwnProperty("constructor", PropertyDescriptor.data(constructor, true, false, true));
        classString(prototype, "WebAssembly." + name);
        namespace.defineOwnProperty(name, PropertyDescriptor.data(constructor, true, false, true));
        realm.setIntrinsic(intrinsicName(name), prototype);
        return prototype;
    }

    /** Defines the class string of a namespace or prototype. / 네임스페이스나 프로토타입의 클래스 문자열을 정의한다.
     * @param target object / 객체
     * @param value class string / 클래스 문자열 */
    static void classString(JsObject target, String value) {
        target.defineOwnProperty(WellKnownSymbols.TO_STRING_TAG,
                PropertyDescriptor.data(JsString.of(value), false, false, true));
    }

    /** Returns the intrinsic name of an interface prototype. / 인터페이스 프로토타입의 내장 이름을 반환한다.
     * @param name interface name / 인터페이스 이름
     * @return intrinsic name / 내장 이름 */
    static String intrinsicName(String name) {
        return "%WebAssembly." + name + ".prototype%";
    }

    /** Returns the prototype for a new platform object, honouring new.target and its realm.
     * new.target 과 그 realm 을 반영해 새 플랫폼 객체의 프로토타입을 반환한다.
     * @param realm current realm / 현재 realm
     * @param newTarget new.target / new.target
     * @param name interface name / 인터페이스 이름
     * @return prototype / 프로토타입 */
    static JsObject prototypeFor(JsRealm realm, JsObject newTarget, String name) {
        return Ops.getIntrinsicPrototypeFromConstructor(realm, newTarget, intrinsicName(name));
    }

    /** Requires at least the given number of arguments. / 최소 인수 수를 요구한다.
     * @param args arguments / 인수
     * @param count required count / 필요한 수
     * @param operation operation name for the message / 메시지에 쓸 연산 이름 */
    static void require(JsValue[] args, int count, String operation) {
        if (args.length < count) {
            throw JsException.typeError(operation + " requires " + count + " argument(s)");
        }
    }

    /** Converts a dictionary argument. / 사전 인수를 변환한다.
     * @param value argument / 인수
     * @param name dictionary name for the message / 메시지에 쓸 사전 이름
     * @return the object, or null for an empty dictionary / 객체. 빈 사전이면 null */
    static JsObject dictionary(JsValue value, String name) {
        if (value.isUndefined() || value.isNull()) {
            return null;
        }
        if (!(value instanceof JsObject)) {
            throw JsException.typeError(name + " must be an object");
        }
        return (JsObject) value;
    }

    /** Reads a dictionary member. / 사전 멤버를 읽는다.
     * @param dictionary dictionary object or null / 사전 객체 또는 null
     * @param name member name / 멤버 이름
     * @return value, undefined when absent / 값. 없으면 undefined */
    static JsValue member(JsObject dictionary, String name) {
        return dictionary == null ? Js.UNDEFINED : dictionary.get(name, dictionary);
    }

    /** Applies {@code [EnforceRange] unsigned long}. / {@code [EnforceRange] unsigned long} 을 적용한다.
     * @param value value / 값
     * @param name argument name / 인수 이름
     * @return integer between 0 and 2^32-1 / 0 이상 2^32-1 이하 정수 */
    static long enforceUnsignedLong(JsValue value, String name) {
        double number = Ops.toNumber(value);
        if (Double.isNaN(number) || Double.isInfinite(number)) {
            throw JsException.typeError(name + " is not a finite number");
        }
        double integer = number < 0 ? Math.ceil(number) : Math.floor(number);
        if (integer < 0 || integer > MAX_UNSIGNED_LONG) {
            throw JsException.typeError(name + " is out of the unsigned long range");
        }
        return (long) integer;
    }
}
