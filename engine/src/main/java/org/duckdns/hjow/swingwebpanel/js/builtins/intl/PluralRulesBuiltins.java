package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;

/** Installs Intl.PluralRules and connects decimal rounding to the locale rule set. / Intl.PluralRules를 설치하고 십진 반올림을 로케일별 규칙과 연결한다. */
final class PluralRulesBuiltins {
    /** Intrinsic name of the instance prototype. / 인스턴스 프로토타입의 내재 이름. */
    private static final String PROTOTYPE = "%Intl.PluralRules.prototype%";

    /** Prevents construction of the installer utility. / 설치 도우미의 인스턴스 생성을 막는다. */
    private PluralRulesBuiltins() {
    }

    /** Installs the constructor, static filter and all prototype methods. / 생성자, 정적 필터 및 프로토타입 메서드를 설치한다. */
    static void install(JsRealm realm, JsObject intl) {
        JsObject prototype = realm.newObject();
        realm.setIntrinsic(PROTOTYPE, prototype);
        NativeFunction constructor = new NativeFunction(realm, "PluralRules", 0, new NativeFunction.Call() {
            /** Requires construction through new. / new를 통한 생성을 요구한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("Intl.PluralRules must be called with new");
            }
        }, new NativeFunction.Construct() {
            /** Resolves locale, type, notation and numeric options. / 로케일, 유형, 표기 및 숫자 옵션을 결정한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsObject proto = Ops.getIntrinsicPrototypeFromConstructor(r, newTarget, PROTOTYPE);
                Set<String> locales = IntlInstaller.canonicalList(r, Js.arg(args, 0));
                JsValue input = Js.arg(args, 1);
                JsObject options = input.isUndefined() ? new JsObject(null) : Ops.toObject(r, input);
                String matcher = IntlServiceLocales.option(options, "localeMatcher", "lookup|best fit", "best fit");
                String locale = IntlServiceLocales.resolve(locales, matcher);
                String type = IntlServiceLocales.option(options, "type", "cardinal|ordinal", "cardinal");
                String notation = IntlServiceLocales.option(options, "notation", "standard|scientific|engineering|compact", "standard");
                String display = IntlServiceLocales.option(options, "compactDisplay", "short|long", "short");
                return new Selector(proto, locale, type, notation, display, new IntlNumberDigits(options, 0, 3, notation));
            }
        });
        constructor.defineData("prototype", prototype, false, false, false);
        prototype.defineBuiltin("constructor", constructor);
        prototype.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl.PluralRules"), false, false, true);
        intl.defineBuiltin("PluralRules", constructor);
        realm.setIntrinsic("%Intl.PluralRules%", constructor);
        realm.method(constructor, "supportedLocalesOf", 1, new NativeFunction.Call() {
            /** Returns the subset of supported canonical locale identifiers. / 지원하는 정준 로케일 식별자의 부분집합을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return IntlServiceLocales.supported(r, Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        realm.method(prototype, "resolvedOptions", 0, new NativeFunction.Call() {
            /** Returns current formatting slots in a new ordinary object. / 현재 서식 슬롯을 새 일반 객체에 담아 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).resolved(r);
            }
        });
        realm.method(prototype, "select", 1, new NativeFunction.Call() {
            /** Selects the category of a formatted numeric input. / 서식이 적용된 숫자 입력의 범주를 선택한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Selector selector = require(self);
                return Js.str(selector.select(IntlNumberDigits.Value.from(Js.arg(args, 0))).category);
            }
        });
        realm.method(prototype, "selectRange", 2, new NativeFunction.Call() {
            /** Resolves the plural category of two formatted endpoints. / 서식이 적용된 양 끝의 구간 복수형 범주를 결정한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Selector selector = require(self);
                JsValue first = Js.arg(args, 0);
                JsValue second = Js.arg(args, 1);
                if (first.isUndefined() || second.isUndefined()) {
                    throw JsException.typeError("Intl.PluralRules.selectRange requires two endpoints");
                }
                IntlNumberDigits.Value start = IntlNumberDigits.Value.from(first);
                IntlNumberDigits.Value end = IntlNumberDigits.Value.from(second);
                if ("NaN".equals(start.special) || "NaN".equals(end.special)) {
                    throw JsException.rangeError("Plural range endpoints must not be NaN");
                }
                Selection a = selector.select(start);
                Selection b = selector.select(end);
                return Js.str(a.sameText(b) ? a.category : selector.rules.range(a.category, b.category));
            }
        });
    }

    /** Checks the receiver for an initialized PluralRules object. / 수신자가 초기화된 PluralRules 객체인지 검사한다. */
    private static Selector require(JsValue value) {
        if (!(value instanceof Selector)) {
            throw JsException.typeError("Intl.PluralRules method called on an incompatible receiver");
        }
        return (Selector) value;
    }

    /** An initialized selector and its immutable locale and number options. / 초기화한 선택기와 불변 로케일·숫자 옵션. */
    private static final class Selector extends JsObject {
        /** Resolved canonical locale ID. / 결정된 정준 로케일 식별자. */
        private final String locale;
        /** Cardinal or ordinal rule type. / 기수 또는 서수 규칙 유형. */
        private final String type;
        /** Number notation. / 숫자 표기. */
        private final String notation;
        /** Width of the compact display when selected. / 축약을 선택했을 때 축약 표시 길이. */
        private final String display;
        /** Numeric rounding and padding decisions. / 숫자 반올림 및 패딩 설정. */
        private final IntlNumberDigits digits;
        /** CLDR rules for this locale. / 이 로케일의 CLDR 규칙. */
        private final PluralRuleSet rules;

        /** Stores the immutable interpretation of the constructor options. / 생성자 옵션을 해석한 불변 값을 보관한다. */
        Selector(JsObject prototype, String locale, String type, String notation, String display, IntlNumberDigits digits) {
            super(prototype);
            this.locale = locale;
            this.type = type;
            this.notation = notation;
            this.display = display;
            this.digits = digits;
            this.rules = new PluralRuleSet(locale, "cardinal".equals(type));
        }

        /** Rounds the mathematical input and obtains its plural category. / 수학적 입력을 반올림하고 복수형 범주를 얻는다. */
        Selection select(IntlNumberDigits.Value value) {
            if (value.number == null) {
                return new Selection("other", value.special, 0);
            }
            int exponent = "compact".equals(notation) ? compactExponent(IntlNumberDigits.magnitude(value.number)) : 0;
            BigDecimal rounded = digits.round(value.number.scaleByPowerOfTen(-exponent), value.negative);
            if ("compact".equals(notation) && rounded.signum() != 0) {
                int afterRounding = compactExponent(IntlNumberDigits.magnitude(rounded) + exponent);
                if (afterRounding != exponent) {
                    // 반올림으로 다음 축약 단계에 도달하면 원래 값에서 새 단계로 다시 계산한다.
                    exponent = afterRounding;
                    rounded = digits.round(value.number.scaleByPowerOfTen(-exponent), value.negative);
                }
            }
            return new Selection(rules.select(rounded, exponent), rounded.toPlainString(), exponent);
        }

        /** Looks up a compact divisor after applying the decimal pattern's locale inheritance. / 십진 패턴의 로케일 상속을 적용해 축약 나눗셈 지수를 조회한다. */
        private int compactExponent(int magnitude) {
            if (magnitude < 3) {
                return 0;
            }
            Map<String, String> table = CldrLocaleData.table("compactExponent");
            String name = LocaleIdentifier.lowerAscii(locale);
            int top = Math.min(24, magnitude);
            for (int power = top; power >= 3; power--) { // 자료의 상한을 넘는 수는 사용 가능한 가장 높은 축약 패턴을 따른다.
                String current = name;
                while (current != null) { // 요청 로케일부터 상위 로케일까지 같은 자릿수의 패턴을 찾는다.
                    String exponent = table.get(current + ":" + display + ":" + power);
                    if (exponent != null) {
                        return Integer.parseInt(exponent);
                    }
                    current = CldrLocaleData.parent(current, false);
                }
            }
            return 0;
        }

        /** Returns a fresh object and array containing the resolved format options. / 결정한 서식 옵션을 새 객체와 배열에 담아 반환한다. */
        JsObject resolved(JsRealm realm) {
            JsObject result = realm.newObject();
            result.defineData("locale", Js.str(locale), true, true, true);
            result.defineData("type", Js.str(type), true, true, true);
            result.defineData("notation", Js.str(notation), true, true, true);
            if ("compact".equals(notation)) {
                result.defineData("compactDisplay", Js.str(display), true, true, true);
            }
            digits.resolvedDigits(result);
            String[] categories = rules.categories();
            JsValue[] values = new JsValue[categories.length];
            for (int i = 0; i < categories.length; i++) { // 각 범주를 순서대로 새 배열에 복사한다.
                values[i] = Js.str(categories[i]);
            }
            result.defineData("pluralCategories", realm.newArray(values), true, true, true);
            digits.resolvedRounding(result);
            return result;
        }
    }

    /** Category and formatted identity of a number. / 수의 범주와 서식 비교에 사용하는 식별 자료. */
    private static final class Selection {
        /** Resolved cardinal or ordinal category. / 결정한 기수 또는 서수 범주. */
        private final String category;
        /** Formatted magnitude without localized glyphs. / 로케일 글리프를 입히기 전의 숫자 서식. */
        private final String text;
        /** Compact exponent used in the format. / 서식에 사용한 축약 지수. */
        private final int exponent;

        /** Records a selected category and range equality data. / 선택한 범주와 구간의 동일성 판정 자료를 보관한다. */
        Selection(String category, String text, int exponent) {
            this.category = category;
            this.text = text;
            this.exponent = exponent;
        }

        /** Compares two formatted endpoints. / 서식이 적용된 두 끝 값을 비교한다. */
        boolean sameText(Selection other) {
            return exponent == other.exponent && text.equals(other.text);
        }
    }
}
