package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.math.BigDecimal;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;

/** Installs the ECMA-402 number formatter and locale-aware number operations. / ECMA-402 수 서식기와 로케일 수 연산을 설치한다. */
final class NumberFormatBuiltins {
    /** Intrinsic used by NumberFormat and derived constructors. / NumberFormat과 파생 생성자가 사용하는 내재 객체. */
    private static final String PROTOTYPE = "%Intl.NumberFormat.prototype%";
    /** Visible CLDR placeholder for a signed or unsigned decimal quantity. / 부호가 있거나 없는 십진 수량의 CLDR 자리 표시자. */
    private static final Pattern QUANTITY = Pattern.compile("[#0,]+(?:\\.[#0]+)?");

    /** Prevents construction of the installer. / 설치기의 인스턴스 생성을 막는다. */
    private NumberFormatBuiltins() {
    }

    /** Installs the callable constructor and prototype methods. / 함수로도 호출하는 생성자와 프로토타입 메서드를 설치한다. */
    static void install(JsRealm realm, JsObject intl) {
        JsObject proto = realm.newObject();
        realm.setIntrinsic(PROTOTYPE, proto);
        NativeFunction ctor = new NativeFunction(realm, "NumberFormat", 0, new NativeFunction.Call() {
            /** Constructs a formatter through a function call. / 함수 호출로 서식기를 생성한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return create(r, r.getIntrinsic(PROTOTYPE), Js.arg(args, 0), Js.arg(args, 1));
            }
        }, new NativeFunction.Construct() {
            /** Constructs a formatter with the new target's prototype. / new 대상의 프로토타입으로 서식기를 생성한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject target) {
                return create(r, Ops.getIntrinsicPrototypeFromConstructor(r, target, PROTOTYPE), Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        ctor.defineData("prototype", proto, false, false, false);
        proto.defineBuiltin("constructor", ctor);
        proto.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl.NumberFormat"), false, false, true);
        intl.defineBuiltin("NumberFormat", ctor);
        realm.setIntrinsic("%Intl.NumberFormat%", ctor);
        realm.method(ctor, "supportedLocalesOf", 1, new NativeFunction.Call() {
            /** Filters canonical locale requests to supported locales. / 정준 로케일 요청에서 지원 로케일을 걸러낸다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return IntlServiceLocales.supported(r, Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        proto.defineAccessor("format", realm.newFunction("get format", 0, new NativeFunction.Call() {
            /** Returns the formatter's stable bound function. / 서식기에 바인딩된 동일 함수 객체를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).bound(r);
            }
        }), null, false, true);
        realm.method(proto, "formatToParts", 1, new NativeFunction.Call() {
            /** Returns the typed parts of the number. / 수를 구성하는 유형별 부분을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).format(r, Js.arg(args, 0), true);
            }
        });
        realm.method(proto, "resolvedOptions", 0, new NativeFunction.Call() {
            /** Returns the actual locale and formatting options. / 실제 로케일과 서식 옵션을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).resolved(r);
            }
        });
    }

    /** Formats an already checked Number or BigInt prototype receiver. / 타입을 확인한 Number 또는 BigInt 프로토타입 수신자를 서식화한다. */
    static JsValue format(JsRealm realm, JsValue value, JsValue locales, JsValue options) {
        return create(realm, realm.getIntrinsic(PROTOTYPE), locales, options).format(realm, value, false);
    }

    /** Resolves locale, numeric style and digit options in observable order. / 로케일과 숫자 스타일·자릿수 옵션을 관찰 가능한 순서로 결정한다. */
    private static Formatter create(JsRealm realm, JsObject prototype, JsValue locales, JsValue input) {
        Set<String> requested = IntlInstaller.canonicalList(realm, locales);
        JsObject options = input.isUndefined() ? new JsObject(null) : Ops.toObject(realm, input);
        String matching = IntlServiceLocales.option(options, "localeMatcher", "lookup|best fit", "best fit");
        LocalizedDecimal decimal = new LocalizedDecimal(IntlServiceLocales.resolveWithTag(requested, matching), options.get("numberingSystem"));
        String style = IntlServiceLocales.option(options, "style", "decimal|percent", "decimal");
        String notation = IntlServiceLocales.option(options, "notation", "standard|scientific|engineering", "standard");
        IntlNumberDigits digits = new IntlNumberDigits(options, 0, "percent".equals(style) ? 0 : 3, notation);
        IntlServiceLocales.option(options, "compactDisplay", "short|long", "short");
        String grouping = grouping(options.get("useGrouping"));
        String sign = IntlServiceLocales.option(options, "signDisplay", "auto|never|always|exceptZero|negative", "auto");
        return new Formatter(prototype, decimal, digits, style, notation, grouping, sign);
    }

    /** Resolves the string-or-boolean grouping option. / 문자열 또는 불리언인 그룹화 옵션을 결정한다. */
    private static String grouping(JsValue value) {
        if (value.isUndefined()) {
            return "auto";
        }
        if (value == Js.TRUE) {
            return "always";
        }
        if (!Ops.toBoolean(value)) {
            return null;
        }
        String text = Ops.toString(value);
        if ("true".equals(text) || "false".equals(text)) {
            return "auto";
        }
        if (text.matches("auto|always|min2")) {
            return text;
        }
        throw JsException.rangeError("Invalid number grouping: " + text);
    }

    /** Checks the initialized NumberFormat slots. / 초기화된 NumberFormat 내부 슬롯을 확인한다. */
    private static Formatter require(JsValue self) {
        if (!(self instanceof Formatter)) {
            throw JsException.typeError("Intl.NumberFormat method requires an initialized formatter");
        }
        return (Formatter) self;
    }

    /** Initialized number formatter with a lazily allocated bound function. / 필요 시 바인딩 함수를 만드는 초기화된 수 서식기. */
    private static final class Formatter extends JsObject {
        /** Localized digits, symbols and grouping patterns. / 지역화 숫자와 기호, 그룹 패턴. */
        private final LocalizedDecimal decimal;
        /** Shared digit and rounding options. / 공통 자리 및 반올림 옵션. */
        private final IntlNumberDigits digits;
        /** Numeric formatting style. / 수치 표시 스타일. */
        private final String style;
        /** Standard, scientific, or engineering notation. / 기본·과학 또는 공학 표기. */
        private final String notation;
        /** Grouping policy, or null when grouping is disabled. / 그룹 표시 정책. 그룹을 사용하지 않으면 null. */
        private final String grouping;
        /** Requested sign display. / 요청된 부호 표시 방식. */
        private final String sign;
        /** Cached bound format function. / 보관한 바인딩 서식 함수. */
        private NativeFunction bound;

        /** Retains validated options and localized number data. / 검증한 옵션과 지역 수 자료를 보관한다. */
        Formatter(JsObject prototype, LocalizedDecimal decimal, IntlNumberDigits digits, String style, String notation, String grouping, String sign) {
            super(prototype);
            this.decimal = decimal;
            this.digits = digits;
            this.style = style;
            this.notation = notation;
            this.grouping = grouping;
            this.sign = sign;
        }

        /** Returns the same bound function on successive accesses. / 여러 번 읽을 때 같은 바인딩 함수 객체를 반환한다. */
        NativeFunction bound(JsRealm realm) {
            if (bound == null) {
                bound = realm.newFunction("", 1, new NativeFunction.Call() {
                    /** Formats the mathematical value of the first argument. / 첫 인수의 수학적 값을 서식화한다. */
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        return format(r, Js.arg(args, 0), false);
                    }
                });
            }
            return bound;
        }

        /** Formats a converted mathematical value with a localized affix and notation. / 변환한 수학적 값을 지역화 접사와 표기로 서식화한다. */
        JsValue format(JsRealm realm, JsValue input, boolean asParts) {
            IntlNumberDigits.Value value = IntlNumberDigits.Value.from(input);
            BigDecimal number = value.number;
            BigDecimal rounded = null;
            int exponent = 0;
            boolean scientific = !"standard".equals(notation);
            if (number != null) {
                // 백분율은 반올림 이전에 스케일을 바꾸며 지수 표기는 반올림 자리 올림 뒤 지수를 다시 계산한다.
                number = "percent".equals(style) ? number.scaleByPowerOfTen(2) : number;
                exponent = exponent(IntlNumberDigits.magnitude(number));
                rounded = digits.round(number.scaleByPowerOfTen(-exponent), value.negative);
                if (scientific && rounded.signum() != 0) {
                    int revised = exponent(IntlNumberDigits.magnitude(rounded) + exponent);
                    if (exponent != revised) {
                        exponent = revised;
                        rounded = digits.round(number.scaleByPowerOfTen(-exponent), value.negative);
                    }
                }
            }
            boolean nan = "NaN".equals(value.special);
            boolean zero = rounded != null && rounded.signum() == 0;
            boolean minus = value.negative && !nan && !"never".equals(sign)
                    && !(zero && ("negative".equals(sign) || "exceptZero".equals(sign)));
            boolean plus = !minus && !value.negative && ("always".equals(sign) || "exceptZero".equals(sign) && !nan && !zero);
            LocalizedDecimal.Parts result = new LocalizedDecimal.Parts(realm, asParts);
            String pattern = decimal.pattern(style);
            String[] forms = (pattern == null ? "#,##0" : pattern).split(";", 2);
            String form = minus ? forms.length == 2 ? forms[1] : "-" + forms[0] : plus ? "+" + forms[0] : forms[0];
            Matcher placeholder = QUANTITY.matcher(form);
            boolean matched = placeholder.find();
            if (matched) {
                appendAffix(result, form.substring(0, placeholder.start()));
            }
            if (rounded == null) {
                result.add(nan ? "nan" : "infinity", nan ? decimal.symbol("nan", "NaN") : decimal.symbol("infinity", "∞"), null);
            } else {
                decimal.append(rounded, null, result, digits.minimumInteger(), grouping);
                if (scientific) {
                    result.add("exponentSeparator", decimal.symbol("exponential", "E"), null);
                    if (exponent < 0) {
                        appendSymbol(result, "exponentMinusSign", decimal.symbol("minusSign", "-"));
                    }
                    result.add("exponentInteger", decimal.translate(Integer.toString(Math.abs(exponent))), null);
                }
            }
            if (matched) {
                appendAffix(result, form.substring(placeholder.end()));
            }
            return result.result();
        }

        /** Computes the exponent appropriate for the configured notation. / 구성한 표기에 맞는 지수를 구한다. */
        private int exponent(int magnitude) {
            if ("engineering".equals(notation)) {
                return (int) Math.floor(magnitude / 3.0) * 3;
            }
            return "scientific".equals(notation) ? magnitude : 0;
        }

        /** Emits literal and localized symbol parts in a CLDR number affix. / CLDR 수 접사의 리터럴과 지역화 기호 부분을 추가한다. */
        private void appendAffix(LocalizedDecimal.Parts result, String affix) {
            boolean quoted = false;
            StringBuilder literal = new StringBuilder();
            for (int i = 0; i < affix.length(); i++) { // 인용된 문자를 기호 자리 표시자와 구분한다.
                char c = affix.charAt(i);
                if (c == '\'') {
                    if (i + 1 < affix.length() && affix.charAt(i + 1) == '\'') {
                        literal.append(c);
                        i++;
                    } else {
                        quoted = !quoted;
                    }
                } else if (!quoted && (c == '-' || c == '+' || c == '%')) {
                    result.add("literal", literal.toString(), null);
                    literal.setLength(0);
                    String symbol = c == '-' ? "minusSign" : c == '+' ? "plusSign" : "percentSign";
                    appendSymbol(result, symbol, decimal.symbol(symbol, Character.toString(c)));
                } else {
                    literal.append(c);
                }
            }
            result.add("literal", literal.toString(), null);
        }

        /** Treats bidirectional controls beside a symbol as separate literal parts. / 기호 옆 양방향 제어 문자를 별도의 리터럴 부분으로 취급한다. */
        private static void appendSymbol(LocalizedDecimal.Parts result, String type, String symbol) {
            int start = 0;
            int end = symbol.length();
            while (start < end && Character.getType(symbol.charAt(start)) == Character.FORMAT) { // 기호 앞의 방향 제어 문자를 분리한다.
                start++;
            }
            while (end > start && Character.getType(symbol.charAt(end - 1)) == Character.FORMAT) { // 기호 뒤의 방향 제어 문자도 분리한다.
                end--;
            }
            result.add("literal", symbol.substring(0, start), null);
            result.add(type, symbol.substring(start, end), null);
            result.add("literal", symbol.substring(end), null);
        }

        /** Exposes resolved slots in the specified property order. / 명세 프로퍼티 순서로 결정된 슬롯을 노출한다. */
        JsObject resolved(JsRealm realm) {
            JsObject result = realm.newObject();
            option(result, "locale", decimal.locale);
            option(result, "numberingSystem", decimal.numbering);
            option(result, "style", style);
            digits.resolvedDigits(result);
            result.defineData("useGrouping", grouping == null ? Js.FALSE : Js.str(grouping), true, true, true);
            option(result, "notation", notation);
            option(result, "signDisplay", sign);
            digits.resolvedRounding(result);
            return result;
        }

        /** Writes a resolved string option. / 결정된 문자열 옵션을 쓴다. */
        private static void option(JsObject options, String name, String value) {
            options.defineData(name, Js.str(value), true, true, true);
        }
    }
}
