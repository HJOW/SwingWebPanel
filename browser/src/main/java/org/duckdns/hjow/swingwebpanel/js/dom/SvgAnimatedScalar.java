package org.duckdns.hjow.swingwebpanel.js.dom;

import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/** Reflects a scalar or one component of a paired SVG attribute. / 스칼라 SVG 속성이나 쌍으로 된 속성의 한 성분을 반영한다. */
final class SvgAnimatedScalar {
    /** WebIDL brands of scalar reflectors. / 스칼라 반영 객체의 WebIDL 브랜드. */
    enum Kind {
        /** SVG float value. / SVG 부동 소수점 값. */
        NUMBER("SVGAnimatedNumber"),
        /** SVG signed 32-bit value. / SVG 부호 있는 32비트 값. */
        INTEGER("SVGAnimatedInteger"),
        /** SVG boolean value. / SVG 불리언 값. */
        BOOLEAN("SVGAnimatedBoolean"),
        /** SVG keyword enumeration. / SVG 키워드 열거형. */
        ENUMERATION("SVGAnimatedEnumeration");

        /** Name of the exposed interface. / 공개 인터페이스의 이름. */
        final String interfaceName;

        /** Names the corresponding DOM interface. / 해당 DOM 인터페이스의 이름을 보관한다. */
        Kind(String interfaceName) {
            this.interfaceName = interfaceName;
        }
    }

    /** Element whose content attribute is reflected. / 콘텐츠 속성을 반영할 요소. */
    private final Element element;
    /** SVG XML attribute name. / SVG XML 속성 이름. */
    private final String attribute;
    /** Value category and associated WebIDL type. / 값 종류와 연결된 WebIDL 타입. */
    private final Kind kind;
    /** Initial scalar spelling used when the attribute is absent. / 속성이 없을 때 쓰는 기본 스칼라 표기. */
    private final String initial;
    /** The two optional pair components, identified by 0 or 1; -1 for scalar attributes. / 선택한 쌍 성분은 0 또는 1이며 스칼라 속성은 -1. */
    private final int component;
    /** Enumeration keywords in SVG numeric order, starting at 1. / SVG 숫자 순서의 열거 키워드. 순번은 1부터 시작한다. */
    private final String[] keywords;

    /** Binds an attribute value to its DOM reflector. / 속성 값을 DOM 반영 객체에 연결한다. */
    SvgAnimatedScalar(Element element, String attribute, Kind kind, String initial, int component, String[] keywords) {
        this.element = element;
        this.attribute = attribute;
        this.kind = kind;
        this.initial = initial;
        this.component = component;
        this.keywords = keywords;
    }

    /** Publishes the native scalar interfaces with matching getter and setter brands. / 같은 브랜드의 읽기·쓰기 접근자를 가지는 스칼라 인터페이스를 공개한다. */
    static void install(final DomBridge bridge) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Classifies a scalar by its declared WebIDL type. / 선언한 WebIDL 타입에 따라 스칼라를 분류한다. */
            public String classify(Object target) {
                return target instanceof SvgAnimatedScalar ? ((SvgAnimatedScalar) target).kind.interfaceName : null;
            }
        });
        final JsRealm realm = bridge.getRealm();
        for (final Kind kind : Kind.values()) { // 타입별로 같은 이름의 접근자에 수신자 브랜드를 적용한다.
            JsObject prototype = bridge.defineInterface(kind.interfaceName, null, SvgAnimatedScalar.class, new String[0]).getPrototype();
            NativeFunction setter = realm.newFunction("set baseVal", 1, new NativeFunction.Call() {
                /** Writes the correctly branded scalar. / 브랜드가 맞는 스칼라를 변경한다. */
                public JsValue call(JsRealm r, JsValue receiver, JsValue[] args) {
                    require(receiver, kind).write(Js.arg(args, 0));
                    return Js.UNDEFINED;
                }
            });
            prototype.defineAccessor("baseVal", getter(realm, kind, "baseVal", false), setter, true, true);
            prototype.defineAccessor("animVal", getter(realm, kind, "animVal", true), null, true, true);
        }
    }

    /** Creates an accessor reading the current primitive value. / 현재 원시 값을 읽는 접근자를 만든다. */
    private static NativeFunction getter(JsRealm realm, final Kind kind, String name, final boolean animated) {
        return realm.newFunction("get " + name, 0, new NativeFunction.Call() {
            /** Reads a correctly branded live scalar value. / 브랜드가 맞는 실시간 스칼라 값을 읽는다. */
            public JsValue call(JsRealm r, JsValue receiver, JsValue[] args) {
                return require(receiver, kind).read(animated);
            }
        });
    }

    /** Checks the wrapper's scalar brand. / 래퍼의 스칼라 브랜드를 확인한다. */
    private static SvgAnimatedScalar require(JsValue receiver, Kind kind) {
        SvgAnimatedScalar value = (SvgAnimatedScalar) DomBridge.targetOf(receiver, SvgAnimatedScalar.class);
        if (value == null || value.kind != kind) {
            throw JsException.typeError("Illegal invocation");
        }
        return value;
    }

    /** Reads the live base value; animation uses this value until a timeline supplies an override. / 실시간 기본값을 읽는다. 타임라인의 재정의가 없으면 애니메이션도 이 값을 쓴다. */
    private JsValue read(boolean animated) {
        String raw = animated ? SvgImage.animatedAttribute(element, attribute) : null;
        if (raw == null) {
            raw = element.getAttributeNS(null, attribute);
        }
        if (kind == Kind.ENUMERATION) {
            String keyword = raw == null ? initial : raw.trim();
            int fallback = 0;
            for (int i = 0; i < keywords.length; i++) { // 선언 순서는 SVG 열거 상수의 숫자와 같다.
                if (keywords[i].equals(keyword)) {
                    return Js.num(i + 1);
                }
                if (keywords[i].equals(initial)) {
                    fallback = i + 1;
                }
            }
            return Js.num(fallback);
        }
        if (kind == Kind.BOOLEAN) {
            return Js.bool("true".equals(raw == null ? initial : raw.trim()));
        }
        if ("offset".equals(attribute) && "stop".equals(element.getLocalName()) && raw != null && raw.trim().endsWith("%")) {
            String percentage = raw.trim();
            double[] values = SvgImage.parseNumberValues(percentage.substring(0, percentage.length() - 1));
            if (values != null && values.length == 1) {
                return Js.num((float) (values[0] / 100));
            }
        }
        double[] values = values(raw);
        double value = values[component == 1 ? 1 : 0];
        return Js.num(kind == Kind.INTEGER ? (double) (int) value : (float) value);
    }

    /** Converts a supplied value using its SVG WebIDL type and writes it to the owning element. / SVG WebIDL 타입에 맞게 값을 변환해 소유 요소에 기록한다. */
    private void write(JsValue input) {
        String value;
        if (kind == Kind.ENUMERATION) {
            int ordinal = Ops.toUint16(input);
            if (ordinal == 0 || ordinal > keywords.length) {
                throw JsException.typeError("Unknown SVG enumeration value");
            }
            value = keywords[ordinal - 1];
        } else if (kind == Kind.BOOLEAN) {
            value = Boolean.toString(Ops.toBoolean(input));
        } else {
            double number = kind == Kind.INTEGER ? Ops.toInt32(input) : finiteFloat(input);
            if (component >= 0) {
                double[] current = values(element.getAttributeNS(null, attribute));
                current[component] = number;
                value = spell(current[0]) + " " + spell(current[1]);
            } else {
                value = spell(number);
            }
        }
        element.setAttributeNS(null, attribute, value);
    }

    /** Resolves a scalar or pair, with the first coordinate as the default second coordinate. / 스칼라 또는 쌍을 해석한다. 두 번째 좌표의 기본값은 첫 좌표다. */
    private double[] values(String raw) {
        double[] result = SvgImage.parseNumberValues(raw);
        if (result == null || result.length == 0 || result.length > (component < 0 ? 1 : 2)) {
            double fallback = initialNumber();
            return new double[] {fallback, fallback};
        }
        double first = result[0];
        return new double[] {first, result.length == 2 ? result[1] : first};
    }

    /** Reads defaults that depend on another reflected convolution value. / 다른 컨볼루션 반영 값에 좌우되는 기본값을 읽는다. */
    private double initialNumber() {
        if ("divisor".equals(attribute) && "feConvolveMatrix".equals(element.getLocalName())) {
            double[] kernel = SvgImage.parseNumberValues(element.getAttributeNS(null, "kernelMatrix"));
            double sum = 0;
            if (kernel != null) {
                for (double value : kernel) { // 커널 계수의 합을 분모 기본값으로 쓴다.
                    sum += value;
                }
            }
            return sum == 0 || Double.isInfinite(sum) ? 1 : sum;
        }
        if ("targetX".equals(attribute) || "targetY".equals(attribute)) {
            double[] order = SvgImage.parseNumberValues(element.getAttributeNS(null, "order"));
            if (order != null && order.length >= 1 && order.length <= 2) {
                return Math.floor(order["targetY".equals(attribute) && order.length == 2 ? 1 : 0] / 2);
            }
        }
        return Double.parseDouble(initial);
    }

    /** Formats a number without losing integer precision. / 정밀도를 잃지 않고 숫자를 속성 표기로 바꾼다. */
    private String spell(double value) {
        return kind == Kind.INTEGER ? Integer.toString((int) value) : Float.toString((float) value);
    }

    /** Performs the finite WebIDL float conversion used by SVG setters. / SVG 쓰기 접근자에서 사용하는 유한 WebIDL float 변환을 실행한다. */
    static float finiteFloat(JsValue value) {
        float rounded = (float) Ops.toNumber(value);
        if (Float.isNaN(rounded) || Float.isInfinite(rounded)) {
            throw JsException.typeError("SVG value must be a finite float");
        }
        return rounded;
    }

    /** Serializes a pair after validating both arguments, before modifying the attribute. / 인수 둘을 모두 검증한 뒤 쌍을 속성에 직렬화한다. */
    static void setPair(Element target, String attribute, JsValue first, JsValue second) {
        float x = finiteFloat(first);
        float y = finiteFloat(second);
        target.setAttributeNS(null, attribute, Float.toString(x) + " " + Float.toString(y));
    }
}
