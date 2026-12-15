package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.Locale;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;

/** Implements Intl.Locale construction, property slots and likely-subtag transforms. / Intl.Locale 생성, 프로퍼티 슬롯 및 likelySubtags 변환을 구현한다. */
final class LocaleBuiltins {
    /** Intrinsic prototype used by construction and the transforms. / 생성과 변환에 사용하는 내장 프로토타입. */
    private static final String PROTOTYPE = "%Intl.Locale.prototype%";
    /** Unicode first-day values for the numeric constructor option. / 숫자로 지정한 생성자 옵션의 유니코드 주 시작 요일 값. */
    private static final String[] WEEKDAYS = {"sun", "mon", "tue", "wed", "thu", "fri", "sat", "sun"};

    /** Prevents instances of the static installer. / 정적 설치기의 인스턴스 생성을 막는다. */
    private LocaleBuiltins() {
    }

    /** Installs the Locale prototype and its constructor property on Intl. / Intl에 Locale 프로토타입과 생성자 프로퍼티를 설치한다. */
    static void install(JsRealm realm, JsObject intl) {
        JsObject prototype = realm.newObject();
        realm.setIntrinsic(PROTOTYPE, prototype);
        NativeFunction constructor = new NativeFunction(realm, "Locale", 1, new NativeFunction.Call() {
            /** Rejects a call without new. / new 없는 호출을 거부한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("Intl.Locale must be called with new");
            }
        }, new NativeFunction.Construct() {
            /** Coerces the tag and options and initializes the locale internal slots. / 태그와 옵션을 변환하고 로케일 내부 슬롯을 초기화한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsObject proto = Ops.getIntrinsicPrototypeFromConstructor(r, newTarget, PROTOTYPE);
                String source = IntlInstaller.tagValue(Js.arg(args, 0));
                JsValue options = Js.arg(args, 1);
                JsObject dict = options.isUndefined() ? new JsObject(null) : Ops.toObject(r, options);
                String tag = updateLanguage(IntlInstaller.canonical(source), dict);
                LocaleIdentifier.UnicodeKeywords keywords = LocaleIdentifier.unicodeKeywords(tag);
                keywords.put("ca", type(dict, "calendar"));
                keywords.put("co", type(dict, "collation"));
                keywords.put("fw", firstDay(dict));
                keywords.put("hc", choice(dict, "hourCycle", "h11|h12|h23|h24"));
                keywords.put("kf", choice(dict, "caseFirst", "upper|lower|false"));
                JsValue numeric = dict.get("numeric");
                if (!numeric.isUndefined()) {
                    keywords.put("kn", Boolean.toString(Ops.toBoolean(numeric)));
                }
                keywords.put("nu", type(dict, "numberingSystem"));
                return new LocaleObject(proto, keywords.tag());
            }
        });
        constructor.defineData("prototype", prototype, false, false, false);
        prototype.defineBuiltin("constructor", constructor);
        prototype.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl.Locale"), false, false, true);
        intl.defineBuiltin("Locale", constructor);
        realm.setIntrinsic("%Intl.Locale%", constructor);
        realm.method(prototype, "toString", 0, new NativeFunction.Call() {
            /** Returns the stored identifier without coercing the receiver. / 수신자를 변환하지 않고 저장 식별자를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return Js.str(require(self).tag);
            }
        });
        transform(realm, prototype, "maximize", true);
        transform(realm, prototype, "minimize", false);
        String[] partNames = {"baseName", "language", "script", "region", "variants"};
        for (final String name : partNames) { // 기본 로케일 부분 태그 접근자를 설치한다.
            getter(realm, prototype, name, new NativeFunction.Call() {
                /** Reads one stored part or undefined if it is absent. / 저장한 구성 요소 또는 없으면 undefined를 반환한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    return require(self).part(name);
                }
            });
        }
        String[][] fieldNames = {{"calendar", "ca"}, {"collation", "co"}, {"firstDayOfWeek", "fw"}, {"hourCycle", "hc"},
                {"caseFirst", "kf"}, {"numeric", "kn"}, {"numberingSystem", "nu"}};
        for (final String[] field : fieldNames) { // 로케일 내부 키워드 값을 접근자에서 노출한다.
            getter(realm, prototype, field[0], new NativeFunction.Call() {
                /** Returns the Unicode keyword's value after options and aliases. / 옵션과 별칭 적용 뒤의 유니코드 키워드 값을 반환한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    String value = require(self).keywords.get(field[1]);
                    if ("kn".equals(field[1])) {
                        return Js.bool("".equals(value) || "true".equals(value));
                    }
                    return value == null ? Js.UNDEFINED : Js.str(value);
                }
            });
        }
        String[] information = {"getCalendars", "getCollations", "getHourCycles", "getNumberingSystems",
            "getTimeZones", "getTextInfo", "getWeekInfo"};
        for (final String name : information) { // 로케일 정보 메서드마다 먼저 수신자의 내부 슬롯을 확인한다.
            realm.method(prototype, name, 0, new NativeFunction.Call() {
                /** Computes the requested locale information. / 요청한 로케일 정보를 계산한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    return LocaleInfo.get(r, require(self), name);
                }
            });
        }
    }

    /** Installs a branded prototype getter. / 내부 슬롯을 검사하는 프로토타입 접근자를 설치한다. */
    private static void getter(JsRealm realm, JsObject proto, String key, NativeFunction.Call callback) {
        proto.defineAccessor(key, realm.newFunction("get " + key, 0, callback), null, false, true);
    }

    /** Creates a transformation using the intrinsic Locale result prototype. / 결과에 내장 Locale 프로토타입을 사용하는 변환 메서드를 설치한다. */
    private static void transform(JsRealm realm, JsObject proto, String key, final boolean maximize) {
        realm.method(proto, key, 0, new NativeFunction.Call() {
            /** Returns a new initialized Locale with changed likely subtags. / likelySubtags를 반영한 새 Locale을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                String tag = LocaleIdentifier.likely(require(self).tag, maximize);
                return new LocaleObject(r.getIntrinsic(PROTOTYPE), LocaleIdentifier.canonicalize(tag));
            }
        });
    }

    /** Reads a branded locale receiver. / Locale 내부 슬롯이 있는 수신자를 읽는다. */
    private static LocaleObject require(JsValue value) {
        if (!(value instanceof LocaleObject)) {
            throw JsException.typeError("Intl.Locale method called on an incompatible receiver");
        }
        return (LocaleObject) value;
    }

    /** Reads an optional string from an options dictionary. / 옵션 사전에서 선택 문자열을 읽는다. */
    private static String option(JsObject dict, String name, String fallback) {
        JsValue value = dict.get(name);
        return value.isUndefined() ? fallback : Ops.toString(value);
    }

    /** Validates a Unicode extension type. / 유니코드 확장 값 문법을 검사한다. */
    private static String checkType(String name, String value) {
        if (value != null && !value.matches("[A-Za-z0-9]{3,8}(?:-[A-Za-z0-9]{3,8})*")) {
            throw JsException.rangeError("Invalid Intl.Locale option " + name + ": " + value);
        }
        return value;
    }

    /** Reads an optional Unicode type option. / 선택 유니코드 타입 옵션을 읽는다. */
    private static String type(JsObject dict, String name) {
        return checkType(name, option(dict, name, null));
    }

    /** Applies the numeric week start spellings before validating the type. / 타입 검사에 앞서 숫자로 표현한 주 시작 요일을 변환한다. */
    private static String firstDay(JsObject dict) {
        String value = option(dict, "firstDayOfWeek", null);
        if (value != null && value.length() == 1 && value.charAt(0) >= '0' && value.charAt(0) <= '7') {
            value = WEEKDAYS[value.charAt(0) - '0'];
        }
        return checkType("firstDayOfWeek", value);
    }

    /** Reads a case-sensitive option whose accepted values are a fixed enumeration. / 정해진 열거 값에서 대소문자를 구분하는 옵션을 읽는다. */
    private static String choice(JsObject dict, String name, String choices) {
        String value = option(dict, name, null);
        if (value != null && !value.matches(choices)) {
            throw JsException.rangeError("Invalid Intl.Locale option " + name + ": " + value);
        }
        return value;
    }

    /** Applies the independent language, script, region and variant options in specification order. / 명세 순서대로 언어, 문자 체계, 지역과 변형 옵션을 각각 적용한다. */
    private static String updateLanguage(String tag, JsObject dict) {
        LocaleObject previous = new LocaleObject(null, tag);
        String language = option(dict, "language", previous.base.language);
        if (!language.matches("[A-Za-z]{2,3}|[A-Za-z]{5,8}")) {
            throw JsException.rangeError("Invalid Intl.Locale language: " + language);
        }
        String script = option(dict, "script", nullable(previous.base.script));
        if (script != null && !script.matches("[A-Za-z]{4}")) {
            throw JsException.rangeError("Invalid Intl.Locale script: " + script);
        }
        String region = option(dict, "region", nullable(previous.base.region));
        if (region != null && !region.matches("[A-Za-z]{2}|[0-9]{3}")) {
            throw JsException.rangeError("Invalid Intl.Locale region: " + region);
        }
        String variants = option(dict, "variants", previous.variants());
        StringBuilder updated = new StringBuilder(language);
        if (script != null) {
            updated.append('-').append(script);
        }
        if (region != null) {
            updated.append('-').append(region);
        }
        if (variants != null) {
            String languageWithVariants = "und-" + variants;
            if (!variants.matches("(?:[0-9][A-Za-z0-9]{3}|[A-Za-z0-9]{5,8})(?:-(?:[0-9][A-Za-z0-9]{3}|[A-Za-z0-9]{5,8}))*")
                    || !LocaleIdentifier.isWellFormed(languageWithVariants)) {
                throw JsException.rangeError("Invalid Intl.Locale variants: " + variants);
            }
            updated.append('-').append(variants);
        }
        return updated.append(tag.substring(previous.base.tag().length())).toString();
    }

    /** Converts an absent base subtag to null for the option helpers. / 없는 기본 부분 태그를 옵션 도우미가 쓰는 null로 바꾼다. */
    private static String nullable(String value) {
        return value.length() == 0 ? null : value;
    }

    /** The internal slots of a branded Intl.Locale instance. / Intl.Locale 인스턴스의 내부 슬롯. */
    static final class LocaleObject extends JsObject {
        /** Stored canonical Unicode locale identifier. / 저장한 정준 유니코드 로케일 식별자. */
        final String tag;
        /** Base subtags extracted from the identifier. / 식별자에서 추출한 기본 부분 태그. */
        final LocaleBase base;
        /** Unicode keyword values extracted from the identifier. / 식별자에서 추출한 유니코드 키워드 값. */
        final Map<String, String> keywords;

        /** Initializes the locale slots and binds the chosen prototype. / 로케일 슬롯을 초기화하고 선택 프로토타입에 연결한다. */
        LocaleObject(JsObject prototype, String tag) {
            super(prototype);
            this.tag = tag;
            String[] parts = LocaleIdentifier.lowerAscii(tag).split("-");
            base = LocaleBase.parse(parts, 0, LocaleIdentifier.languageEnd(parts, 0, parts.length));
            keywords = LocaleIdentifier.unicodeKeywords(tag).values;
        }

        /** Returns the requested base name or subtag. / 요청한 기본 이름 또는 부분 태그를 반환한다. */
        JsValue part(String name) {
            String result;
            if ("baseName".equals(name)) {
                result = base.tag();
            } else if ("language".equals(name)) {
                result = base.language;
            } else if ("script".equals(name)) {
                result = base.script.length() == 0 ? null : base.script.substring(0, 1).toUpperCase(Locale.US) + base.script.substring(1);
            } else if ("region".equals(name)) {
                result = nullable(base.region.toUpperCase(Locale.US));
            } else {
                result = variants();
            }
            return result == null ? Js.UNDEFINED : Js.str(result);
        }

        /** Returns the variant subtags joined by hyphens, or null when absent. / 변형 부분 태그를 하이픈으로 연결해 반환하며 없으면 null을 반환한다. */
        String variants() {
            StringBuilder value = new StringBuilder();
            for (String variant : base.variants) { // 정규화된 변형 순서를 유지한다.
                if (value.length() != 0) {
                    value.append('-');
                }
                value.append(variant);
            }
            return nullable(value.toString());
        }
    }
}
