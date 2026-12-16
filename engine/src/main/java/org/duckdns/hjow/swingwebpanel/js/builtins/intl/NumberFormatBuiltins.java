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
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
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
                Formatter format = create(r, r.getIntrinsic(PROTOTYPE), Js.arg(args, 0), Js.arg(args, 1));
                if (Ops.ordinaryHasInstance(r.getIntrinsic("%Intl.NumberFormat%"), self)) {
                    JsObject receiver = (JsObject) self;
                    receiver.definePropertyOrThrow(IntlInstaller.fallbackSymbol(r), PropertyDescriptor.data(format, false, false, false));
                    return receiver;
                }
                return format;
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
                return unwrap(r, self).bound(r);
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
                return unwrap(r, self).resolved(r);
            }
        });
        defineRange(realm, proto, "formatRange", false);
        defineRange(realm, proto, "formatRangeToParts", true);
    }

    /** Defines a range method that requires actual formatter slots. / 실제 서식기 슬롯이 필요한 범위 메서드를 정의한다. */
    private static void defineRange(JsRealm realm, JsObject proto, String name, final boolean parts) {
        realm.method(proto, name, 2, new NativeFunction.Call() {
            /** Formats two endpoints as a range. / 두 끝값을 범위로 표시한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).range(r, Js.arg(args, 0), Js.arg(args, 1), parts);
            }
        });
    }

    /** Formats an already checked Number or BigInt prototype receiver. / 타입을 확인한 Number 또는 BigInt 프로토타입 수신자를 서식화한다. */
    static JsValue format(JsRealm realm, JsValue value, JsValue locales, JsValue options) {
        return create(realm, realm.getIntrinsic(PROTOTYPE), locales, options).format(realm, value, false);
    }

    /** Partitions an exact decimal for the duration formatter. / 기간 서식기를 위해 정확한 십진값을 구성 부분으로 나눈다. */
    static LocalizedDecimal.Parts durationParts(JsRealm realm, IntlNumberDigits.Value value, String locale, JsObject options) {
        LocalizedDecimal.Parts parts = new LocalizedDecimal.Parts(realm, true);
        create(realm, realm.getIntrinsic(PROTOTYPE), Js.str(locale), options).partition(value, parts);
        return parts;
    }

    /** Resolves locale, numeric style and digit options in observable order. / 로케일과 숫자 스타일·자릿수 옵션을 관찰 가능한 순서로 결정한다. */
    private static Formatter create(JsRealm realm, JsObject prototype, JsValue locales, JsValue input) {
        Set<String> requested = IntlInstaller.canonicalList(realm, locales);
        JsObject options = input.isUndefined() ? new JsObject(null) : Ops.toObject(realm, input);
        String matching = IntlServiceLocales.option(options, "localeMatcher", "lookup|best fit", "best fit");
        IntlServiceLocales.Match locale = IntlServiceLocales.resolveWithTag(requested, matching);
        LocalizedDecimal decimal = new LocalizedDecimal(locale, options.get("numberingSystem"));
        NumberStyle style = new NumberStyle(locale.locale, decimal.numbering, options);
        String notation = IntlServiceLocales.option(options, "notation", "standard|scientific|engineering|compact", "standard");
        boolean fixedCurrency = style.currency != null && "standard".equals(notation);
        int minimum = fixedCurrency ? style.currencyDigits() : 0;
        int maximum = "percent".equals(style.style) ? 0 : fixedCurrency ? minimum : 3;
        IntlNumberDigits digits = new IntlNumberDigits(options, minimum, maximum, notation);
        String compact = IntlServiceLocales.option(options, "compactDisplay", "short|long", "short");
        String grouping = grouping(options.get("useGrouping"), "compact".equals(notation) ? "min2" : "auto");
        String sign = IntlServiceLocales.option(options, "signDisplay", "auto|never|always|exceptZero|negative", "auto");
        return new Formatter(prototype, decimal, digits, style, notation, compact, grouping, sign,
                style.unit != null || style.currency != null || "compact".equals(notation) ? new PluralRuleSet(locale.locale, true) : null);
    }

    /** Resolves the string-or-boolean grouping option. / 문자열 또는 불리언인 그룹화 옵션을 결정한다. */
    private static String grouping(JsValue value, String fallback) {
        if (value.isUndefined()) {
            return fallback;
        }
        if (value == Js.TRUE) {
            return "always";
        }
        if (!Ops.toBoolean(value)) {
            return null;
        }
        String text = Ops.toString(value);
        if ("true".equals(text) || "false".equals(text)) {
            return fallback;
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

    /** Finds the wrapped formatter accepted by legacy format and resolvedOptions. / 레거시 format과 resolvedOptions가 받는 내부 서식기를 찾는다. */
    private static Formatter unwrap(JsRealm realm, JsValue self) {
        JsValue formatter = self;
        if (!(self instanceof Formatter) && Ops.ordinaryHasInstance(realm.getIntrinsic("%Intl.NumberFormat%"), self)) {
            formatter = ((JsObject) self).get(IntlInstaller.fallbackSymbol(realm));
        }
        return require(formatter);
    }

    /** Initialized number formatter with a lazily allocated bound function. / 필요 시 바인딩 함수를 만드는 초기화된 수 서식기. */
    private static final class Formatter extends JsObject {
        /** Localized digits, symbols and grouping patterns. / 지역화 숫자와 기호, 그룹 패턴. */
        private final LocalizedDecimal decimal;
        /** Shared digit and rounding options. / 공통 자리 및 반올림 옵션. */
        private final IntlNumberDigits digits;
        /** Numeric formatting style. / 수치 표시 스타일. */
        private final NumberStyle style;
        /** Standard, scientific, engineering, or compact notation. / 기본·과학·공학 또는 축약 표기. */
        private final String notation;
        /** Width of the selected compact notation style. / 선택한 축약 표기의 너비. */
        private final String compact;
        /** Grouping policy, or null when grouping is disabled. / 그룹 표시 정책. 그룹을 사용하지 않으면 null. */
        private final String grouping;
        /** Requested sign display. / 요청된 부호 표시 방식. */
        private final String sign;
        /** Cardinal rules for the selected locale. / 선택 로케일의 기수 규칙. */
        private final PluralRuleSet plurals;
        /** Cached bound format function. / 보관한 바인딩 서식 함수. */
        private NativeFunction bound;

        /** Retains validated options and localized number data. / 검증한 옵션과 지역 수 자료를 보관한다. */
        Formatter(JsObject prototype, LocalizedDecimal decimal, IntlNumberDigits digits, NumberStyle style, String notation,
                String compact, String grouping, String sign, PluralRuleSet plurals) {
            super(prototype);
            this.decimal = decimal;
            this.digits = digits;
            this.style = style;
            this.notation = notation;
            this.compact = compact;
            this.grouping = grouping;
            this.sign = sign;
            this.plurals = plurals;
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
            LocalizedDecimal.Parts result = new LocalizedDecimal.Parts(realm, asParts);
            partition(IntlNumberDigits.Value.from(input), result);
            return result.result();
        }

        /** Formats both endpoints and records whether each part is shared or exclusive. / 양쪽 끝값을 표시하고 부분별 공유·개별 여부를 기록한다. */
        JsValue range(JsRealm realm, JsValue first, JsValue last, boolean asParts) {
            if (first.isUndefined() || last.isUndefined()) {
                throw JsException.typeError("A number range requires both endpoints");
            }
            IntlNumberDigits.Value start = IntlNumberDigits.Value.from(first);
            IntlNumberDigits.Value end = IntlNumberDigits.Value.from(last);
            if ("NaN".equals(start.special) || "NaN".equals(end.special)) {
                throw JsException.rangeError("A number range cannot have a NaN endpoint");
            }
            LocalizedDecimal.Parts left = new LocalizedDecimal.Parts(realm, true);
            LocalizedDecimal.Parts right = new LocalizedDecimal.Parts(realm, true);
            LocalizedDecimal.Parts result = new LocalizedDecimal.Parts(realm, asParts);
            partition(start, left);
            partition(end, right);
            if (left.asText().equals(right.asText())) {
                // 같은 문자열로 반올림되면 한 번만 표시하고 근삿값과 수를 공유 부분으로 태그한다.
                result.add("approximatelySign", decimal.symbol("approximatelySign", "~"), null, "shared");
                result.addAll(left, "shared");
            } else {
                appendRange(result, left, right);
            }
            return result.result();
        }

        /** Emits endpoint fields with their common sign and trailing currency where the pattern permits. / 패턴이 허용하면 공통 부호와 후행 통화를 두 끝값과 함께 표시한다. */
        private void appendRange(LocalizedDecimal.Parts result, LocalizedDecimal.Parts left, LocalizedDecimal.Parts right) {
            String pattern = style.numbered("numberRangePattern", "");
            String separator = pattern == null ? "–" : pattern.replace("{0}", "").replace("{1}", "");
            int leading = 0;
            int trailing = 0;
            boolean duplicatedCurrencyPrefix = false;
            if (style.currency != null) {
                if ("plusSign".equals(left.field(0).type) && same(left.field(0), right.field(0))) {
                    leading = 1;
                }
                // 반복되는 통화 기호는 한쪽 부호를 공유하는 경우에만 앞에서 합친다.
                if ("currency".equals(left.field(leading).type) && same(left.field(leading), right.field(leading))) {
                    duplicatedCurrencyPrefix = leading == 0;
                    if (leading != 0) {
                        leading++;
                    }
                }
                if ("currency".equals(left.field(left.size() - 1).type) && same(left.field(left.size() - 1), right.field(right.size() - 1))) {
                    trailing = 1;
                    while (left.size() - trailing > leading + 1 && right.size() - trailing > leading + 1
                            && "literal".equals(left.field(left.size() - trailing - 1).type)
                            && same(left.field(left.size() - trailing - 1), right.field(right.size() - trailing - 1))) {
                        // 통화 기호 앞의 로케일 공백도 같은 후행 접사에 포함한다.
                        trailing++;
                    }
                }
            }
            if (duplicatedCurrencyPrefix && separator.equals("–")) {
                separator = " – ";
            }
            result.addRange(left, 0, leading, "shared");
            result.addRange(left, leading, left.size() - trailing, "startRange");
            result.add("literal", separator, null, "shared");
            result.addRange(right, leading, right.size() - trailing, "endRange");
            result.addRange(right, right.size() - trailing, right.size(), "shared");
        }

        /** Compares the type and displayed value of two number fields. / 두 수 필드 유형과 표시 값을 비교한다. */
        private static boolean same(LocalizedDecimal.Parts.Field left, LocalizedDecimal.Parts.Field right) {
            return left.type.equals(right.type) && left.value.equals(right.value);
        }

        /** Writes a mathematical value to an existing formatting result. / 수학적 값을 기존 서식 결과에 쓴다. */
        private void partition(IntlNumberDigits.Value value, LocalizedDecimal.Parts result) {
            BigDecimal number = value.number;
            BigDecimal rounded = null;
            int exponent = 0;
            int magnitude = 0;
            boolean scientific = "scientific".equals(notation) || "engineering".equals(notation);
            if (number != null) {
                // 백분율은 반올림 이전에 스케일을 바꾸며 지수 표기는 반올림 자리 올림 뒤 지수를 다시 계산한다.
                number = "percent".equals(style.style) ? number.scaleByPowerOfTen(2) : number;
                magnitude = IntlNumberDigits.magnitude(number);
                exponent = exponent(magnitude);
                rounded = digits.round(number.scaleByPowerOfTen(-exponent), value.negative);
                if (rounded.signum() != 0) {
                    magnitude = IntlNumberDigits.magnitude(rounded) + exponent;
                    int revised = exponent(magnitude);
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
            boolean plus = !minus && (nan || !value.negative) && ("always".equals(sign) || "exceptZero".equals(sign) && !nan && !zero);
            String category = rounded == null || plurals == null ? "other" : plurals.select(rounded, "compact".equals(notation) ? exponent : 0);
            String currency = style.currency == null ? null : style.currencyLabel(category);
            boolean currencyName = currency != null && "name".equals(style.currencyDisplay);
            String pattern = currency != null && !currencyName ? style.currencyPattern(currency) : decimal.pattern(style.style);
            String[] forms = (pattern == null ? "#,##0" : pattern).split(";", 2);
            String form = minus ? forms.length == 2 ? forms[1] : "-" + forms[0] : plus ? "+" + forms[0] : forms[0];
            Matcher placeholder = QUANTITY.matcher(form);
            boolean matched = placeholder.find();
            String unitPattern = style.unit != null ? style.unitPattern(category) : null;
            String namePattern = currencyName ? style.currencyNamePattern(category) : null;
            appendOuter(result, unitPattern, namePattern, currency, true);
            if (matched) {
                appendAffix(result, form.substring(0, placeholder.start()), currency);
            }
            if (rounded == null) {
                result.add(nan ? "nan" : "infinity", nan ? decimal.symbol("nan", "NaN") : decimal.symbol("infinity", "∞"), null);
            } else {
                String compactPattern = exponent > 0 && "compact".equals(notation) ? compactPattern(magnitude, category) : null;
                appendDecimal(result, rounded, compactPattern);
                if (scientific) {
                    result.add("exponentSeparator", decimal.symbol("exponential", "E"), null);
                    if (exponent < 0) {
                        appendSymbol(result, "exponentMinusSign", decimal.symbol("minusSign", "-"));
                    }
                    result.add("exponentInteger", decimal.translate(Integer.toString(Math.abs(exponent))), null);
                }
            }
            if (matched) {
                appendAffix(result, form.substring(placeholder.end()), currency);
            }
            appendOuter(result, unitPattern, namePattern, currency, false);
        }

        /** Appends a unit or currency name around the number placeholder. / 숫자 자리 앞뒤에 단위 또는 통화 이름을 추가한다. */
        private void appendOuter(LocalizedDecimal.Parts result, String unitPattern, String namePattern, String currency, boolean before) {
            if (unitPattern != null) {
                int index = unitPattern.indexOf("{0}");
                if (index >= 0) {
                    appendLabel(result, "unit", before ? unitPattern.substring(0, index) : unitPattern.substring(index + 3));
                } else if (!before) {
                    appendLabel(result, "unit", unitPattern);
                }
            } else if (namePattern != null) {
                int index = namePattern.indexOf("{0}");
                if (index >= 0) {
                    String part = before ? namePattern.substring(0, index) : namePattern.substring(index + 3);
                    appendAffix(result, part.replace("{1}", "¤"), currency);
                }
            }
        }

        /** Emits the numeric body and the localized short or long compact marker. / 숫자 본문과 지역화한 짧거나 긴 축약 표시를 추가한다. */
        private void appendDecimal(LocalizedDecimal.Parts result, BigDecimal rounded, String compactPattern) {
            Matcher marker = compactPattern == null ? null : QUANTITY.matcher(compactPattern);
            boolean hasMarker = marker != null && marker.find();
            if (hasMarker) {
                appendLabel(result, "compact", compactPattern.substring(0, marker.start()));
            }
            if (marker == null || hasMarker) {
                decimal.append(rounded, null, result, digits.minimumInteger(), grouping);
            }
            if (marker != null) {
                appendLabel(result, "compact", hasMarker ? compactPattern.substring(marker.end()) : compactPattern);
            }
        }

        /** Returns the most specific compact pattern up to the last defined magnitude. / 정의된 마지막 자릿수까지 가장 구체적인 축약 패턴을 구한다. */
        private String compactPattern(int magnitude, String category) {
            for (int power = Math.min(18, magnitude); power >= 3; power--) { // 지원하는 가장 가까운 축약 자릿수를 현재 수 크기 아래에서 찾는다.
                String pattern = compactForm(power, category);
                if (pattern != null) {
                    return pattern;
                }
            }
            return null;
        }

        /** Reads a compact pattern with short form fallback and unquotes CLDR affixes. / 짧은 형태로 대체할 수 있는 축약 패턴을 읽고 CLDR 접사의 인용을 해제한다. */
        private String compactForm(int power, String category) {
            String form = style.compactPattern(compact, power, category);
            if (form == null && "long".equals(compact)) {
                form = style.compactPattern("short", power, category);
            }
            return form == null ? null : form.replace("''", "\u0001").replace("'", "").replace("\u0001", "'");
        }

        /** Computes the exponent appropriate for the configured notation. / 구성한 표기에 맞는 지수를 구한다. */
        private int exponent(int magnitude) {
            if ("engineering".equals(notation)) {
                return (int) Math.floor(magnitude / 3.0) * 3;
            }
            if ("compact".equals(notation)) {
                for (int power = Math.min(18, magnitude); power >= 3; power--) { // 현지 최댓값보다 큰 수는 마지막 축약 단위를 그대로 사용한다.
                    String pattern = compactForm(power, "other");
                    if (pattern != null) {
                        Matcher marker = QUANTITY.matcher(pattern);
                        return !"0".equals(pattern) && marker.find() ? power + 1 - marker.group().length() : 0;
                    }
                }
            }
            return "scientific".equals(notation) ? magnitude : 0;
        }

        /** Emits literal and localized symbol parts in a CLDR number affix. / CLDR 수 접사의 리터럴과 지역화 기호 부분을 추가한다. */
        private void appendAffix(LocalizedDecimal.Parts result, String affix, String currency) {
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
                } else if (!quoted && (c == '-' || c == '+' || c == '%' || c == '¤' && currency != null)) {
                    result.add("literal", literal.toString(), null);
                    literal.setLength(0);
                    if (c == '¤') {
                        result.add("currency", currency, null);
                    } else {
                        String symbol = c == '-' ? "minusSign" : c == '+' ? "plusSign" : "percentSign";
                        appendSymbol(result, symbol, decimal.symbol(symbol, Character.toString(c)));
                    }
                } else {
                    literal.append(c);
                }
            }
            result.add("literal", literal.toString(), null);
        }

        /** Keeps spaces near labels as literal parts. / 단위나 축약 표기 주변 공백을 리터럴 부분으로 보존한다. */
        private static void appendLabel(LocalizedDecimal.Parts result, String type, String value) {
            int start = 0;
            int end = value.length();
            while (start < end && Character.isSpaceChar(value.charAt(start))) { // 단위 앞 공백을 분리한다.
                start++;
            }
            while (end > start && Character.isSpaceChar(value.charAt(end - 1))) { // 단위 뒤 공백을 분리한다.
                end--;
            }
            result.add("literal", value.substring(0, start), null);
            result.add(type, value.substring(start, end), null);
            result.add("literal", value.substring(end), null);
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
            option(result, "style", style.style);
            if (style.currency != null) {
                option(result, "currency", style.currency);
                option(result, "currencyDisplay", style.currencyDisplay);
                option(result, "currencySign", style.currencySign);
            }
            if (style.unit != null) {
                option(result, "unit", style.unit);
                option(result, "unitDisplay", style.unitDisplay);
            }
            digits.resolvedDigits(result);
            result.defineData("useGrouping", grouping == null ? Js.FALSE : Js.str(grouping), true, true, true);
            option(result, "notation", notation);
            if ("compact".equals(notation)) {
                option(result, "compactDisplay", compact);
            }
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
