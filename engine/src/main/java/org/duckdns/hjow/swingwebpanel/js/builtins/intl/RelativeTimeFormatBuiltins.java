package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.math.BigDecimal;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;

/** Formats relative time units with CLDR templates and localized decimal digits. / CLDR 템플릿과 지역화 십진 숫자로 상대 시간 단위를 서식화한다. */
final class RelativeTimeFormatBuiltins {
    /** Intrinsic name of the formatter prototype. / 서식기 프로토타입의 내재 이름. */
    private static final String PROTOTYPE = "%Intl.RelativeTimeFormat.prototype%";

    /** Prevents instances of the installer. / 설치기의 인스턴스 생성을 막는다. */
    private RelativeTimeFormatBuiltins() {
    }

    /** Installs the constructor and branded formatting methods. / 생성자와 내부 슬롯을 사용하는 서식 메서드를 설치한다. */
    static void install(JsRealm realm, JsObject intl) {
        JsObject prototype = realm.newObject();
        realm.setIntrinsic(PROTOTYPE, prototype);
        NativeFunction constructor = new NativeFunction(realm, "RelativeTimeFormat", 0, new NativeFunction.Call() {
            /** Requires construction with new. / new를 통한 생성을 요구한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("Intl.RelativeTimeFormat must be called with new");
            }
        }, new NativeFunction.Construct() {
            /** Reads locale, numbering system, style and numeric mode in specification order. / 명세 순서대로 로케일, 숫자 체계, 스타일, 숫자 모드를 읽는다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsObject proto = Ops.getIntrinsicPrototypeFromConstructor(r, newTarget, PROTOTYPE);
                Set<String> locales = IntlInstaller.canonicalList(r, Js.arg(args, 0));
                JsValue input = Js.arg(args, 1);
                JsObject options = input.isUndefined() ? new JsObject(null) : Ops.toObject(r, input);
                String matcher = IntlServiceLocales.option(options, "localeMatcher", "lookup|best fit", "best fit");
                IntlServiceLocales.Match match = IntlServiceLocales.resolveWithTag(locales, matcher);
                LocalizedDecimal decimal = new LocalizedDecimal(match, options.get("numberingSystem"));
                String style = IntlServiceLocales.option(options, "style", "long|short|narrow", "long");
                String numeric = IntlServiceLocales.option(options, "numeric", "always|auto", "always");
                return new Formatter(proto, match.locale, decimal, style, numeric);
            }
        });
        constructor.defineData("prototype", prototype, false, false, false);
        prototype.defineBuiltin("constructor", constructor);
        prototype.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl.RelativeTimeFormat"), false, false, true);
        intl.defineBuiltin("RelativeTimeFormat", constructor);
        realm.setIntrinsic("%Intl.RelativeTimeFormat%", constructor);
        realm.method(constructor, "supportedLocalesOf", 1, new NativeFunction.Call() {
            /** Returns the subset of locale identifiers accepted by the matcher. / 선택 방법이 지원하는 로케일 식별자 부분집합을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return IntlServiceLocales.supported(r, Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        realm.method(prototype, "resolvedOptions", 0, new NativeFunction.Call() {
            /** Returns resolved properties in their specified order. / 결정된 프로퍼티를 정해진 순서대로 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Formatter state = require(self);
                JsObject result = r.newObject();
                result.defineData("locale", Js.str(state.decimal.locale), true, true, true);
                result.defineData("style", Js.str(state.style), true, true, true);
                result.defineData("numeric", Js.str(state.numeric), true, true, true);
                result.defineData("numberingSystem", Js.str(state.decimal.numbering), true, true, true);
                return result;
            }
        });
        addFormat(realm, prototype, "format", false);
        addFormat(realm, prototype, "formatToParts", true);
    }

    /** Installs a method whose argument conversion matches the RelativeTimeFormat operations. / RelativeTimeFormat 연산과 같은 인수 변환을 적용하는 메서드를 설치한다. */
    private static void addFormat(JsRealm realm, JsObject proto, String name, final boolean parts) {
        realm.method(proto, name, 2, new NativeFunction.Call() {
            /** Formats a finite relative number in the requested singular or plural unit. / 요청한 단수 또는 복수 단위의 유한 상대 숫자를 서식화한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Formatter state = require(self);
                double value = Ops.toNumber(Js.arg(args, 0));
                String unit = Ops.toString(Js.arg(args, 1));
                if (Double.isNaN(value) || Double.isInfinite(value)) {
                    throw JsException.rangeError("RelativeTimeFormat requires a finite number");
                }
                if (!unit.matches("(second|minute|hour|day|week|month|quarter|year)s?")) {
                    throw JsException.rangeError("Invalid relative time unit: " + unit);
                }
                return state.format(r, value, unit.endsWith("s") ? unit.substring(0, unit.length() - 1) : unit, parts);
            }
        });
    }

    /** Checks for an initialized RelativeTimeFormat receiver. / 수신자가 초기화된 RelativeTimeFormat 객체인지 검사한다. */
    private static Formatter require(JsValue value) {
        if (!(value instanceof Formatter)) {
            throw JsException.typeError("Intl.RelativeTimeFormat method called on an incompatible receiver");
        }
        return (Formatter) value;
    }

    /** Relative formatter with immutable options and locale helpers. / 불변 옵션과 로케일 도우미를 가진 상대 시간 서식기. */
    private static final class Formatter extends JsObject {
        /** Data locale used for relative templates. / 상대 템플릿에 적용하는 자료 로케일. */
        private final String locale;
        /** Localized decimal rendering. / 지역화 십진 표시. */
        private final LocalizedDecimal decimal;
        /** Long, short or narrow template width. / 긴, 짧은 또는 좁은 템플릿 길이. */
        private final String style;
        /** Whether eligible numeric values use a special relative name. / 해당 숫자 값에 특수 상대 이름을 사용하는지 여부. */
        private final String numeric;
        /** Cardinal selector for the selected locale. / 선택 로케일의 기수 선택기. */
        private final PluralRuleSet rules;
        /** Default decimal rounding options of the associated NumberFormat. / 연결된 NumberFormat의 기본 소수 반올림 설정. */
        private final IntlNumberDigits digits = new IntlNumberDigits(new JsObject(null), 0, 3, "standard");

        /** Binds the selected data locale and formatting options. / 선택한 자료 로케일과 서식 옵션을 바인딩한다. */
        Formatter(JsObject prototype, String locale, LocalizedDecimal decimal, String style, String numeric) {
            super(prototype);
            this.locale = locale;
            this.decimal = decimal;
            this.style = style;
            this.numeric = numeric;
            this.rules = new PluralRuleSet(locale, true);
        }

        /** Formats a named or numeric relative unit into the requested result shape. / 상대 단위의 이름 또는 숫자 표현을 요청한 형태로 반환한다. */
        JsValue format(JsRealm realm, double value, String unit, boolean parts) {
            LocalizedDecimal.Parts result = new LocalizedDecimal.Parts(realm, parts);
            if ("auto".equals(numeric)) {
                String named = pattern("relativeName", unit, ":" + Ops.toString(Js.num(value)));
                if (named != null) {
                    result.add("literal", named, null);
                    return result.result();
                }
            }
            String direction = Double.doubleToLongBits(value) < 0 ? "past" : "future";
            BigDecimal absolute = new BigDecimal(Ops.toString(Js.num(Math.abs(value))));
            BigDecimal rounded = digits.round(absolute, false);
            String category = rules.select(rounded, 0);
            String template = pattern("relativePattern", unit, ":" + direction + ":" + category);
            if (template == null) {
                template = pattern("relativePattern", unit, ":" + direction + ":other");
            }
            if (template == null) {
                throw new IllegalStateException("Missing CLDR relative time pattern for " + unit);
            }
            int position = template.indexOf("{0}");
            if (position == -1) {
                result.add("literal", template, null);
            } else {
                result.add("literal", template.substring(0, position), null);
                decimal.append(rounded, unit, result);
                result.add("literal", template.substring(position + 3), null);
            }
            return result.result();
        }

        /** Resolves the requested style, applying narrow-to-short and short-to-long fallback. / 요청한 스타일을 조회하며 좁은 형식은 짧은 형식, 짧은 형식은 긴 형식으로 대체한다. */
        private String pattern(String table, String unit, String suffix) {
            String value = null;
            if ("narrow".equals(style)) {
                value = CldrLocaleData.inherited(table, locale, ":" + unit + "-narrow" + suffix);
            }
            if (value == null && !"long".equals(style)) {
                value = CldrLocaleData.inherited(table, locale, ":" + unit + "-short" + suffix);
            }
            return value == null ? CldrLocaleData.inherited(table, locale, ":" + unit + suffix) : value;
        }
    }
}
