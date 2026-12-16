package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;

/** Implements the ECMA-402 duration formatter using CLDR unit, number, and list patterns. / CLDR 단위·수치·목록 패턴을 사용해 ECMA-402 기간 서식기를 구현한다. */
final class DurationFormatBuiltins {
    /** Intrinsic instance prototype. / 내재 인스턴스 프로토타입. */
    private static final String PROTOTYPE = "%Intl.DurationFormat.prototype%";
    /** Duration units in descending order. / 큰 단위부터 내림차순으로 정렬한 기간 단위. */
    private static final String[] UNITS = {"year", "month", "week", "day", "hour", "minute", "second",
        "millisecond", "microsecond", "nanosecond"};
    /** Observable duration input property order, indexed by the unit position. / 단위 위치로 표현한 관찰 가능한 기간 입력 프로퍼티 순서. */
    private static final int[] INPUT_ORDER = {3, 4, 8, 7, 5, 1, 9, 6, 2, 0};
    /** Multipliers used when checking the normalized seconds limit. / 정규화 초 한도 검증에 사용하는 환산 배수. */
    private static final BigDecimal[] SECONDS = {new BigDecimal("86400"), new BigDecimal("3600"), new BigDecimal("60"),
        BigDecimal.ONE, new BigDecimal("0.001"), new BigDecimal("0.000001"), new BigDecimal("0.000000001")};
    /** Exclusive year, month and week magnitude limit. / 연·월·주 절대값의 배타적 상한. */
    private static final BigDecimal MAX_CALENDAR_UNIT = BigDecimal.valueOf(4294967296L);
    /** Exclusive normalized seconds magnitude limit. / 정규화 초 절대값의 배타적 상한. */
    private static final BigDecimal MAX_SECONDS = BigDecimal.valueOf(9007199254740992L);

    /** Prevents construction of the installer. / 설치기의 인스턴스 생성을 막는다. */
    private DurationFormatBuiltins() {
    }

    /** Installs the constructor, supported locale query, and formatting methods. / 생성자·지원 로케일 조회·서식 메서드를 설치한다. */
    static void install(JsRealm realm, JsObject intl) {
        JsObject proto = realm.newObject();
        realm.setIntrinsic(PROTOTYPE, proto);
        NativeFunction ctor = new NativeFunction(realm, "DurationFormat", 0, new NativeFunction.Call() {
            /** Rejects calls made without new. / new 없이 호출하면 거부한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("Intl.DurationFormat requires new");
            }
        }, new NativeFunction.Construct() {
            /** Resolves locale options and validates interacting unit styles. / 로케일 옵션을 결정하고 단위 스타일의 조합을 검증한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsObject proto = Ops.getIntrinsicPrototypeFromConstructor(r, newTarget, PROTOTYPE);
                Set<String> requested = IntlInstaller.canonicalList(r, Js.arg(args, 0));
                JsValue input = Js.arg(args, 1);
                JsObject options = input.isUndefined() ? new JsObject(null) : Ops.toObject(r, input);
                String matcher = IntlServiceLocales.option(options, "localeMatcher", "lookup|best fit", "best fit");
                IntlServiceLocales.Match locale = IntlServiceLocales.resolveWithTag(requested, matcher);
                LocalizedDecimal decimal = new LocalizedDecimal(locale, options.get("numberingSystem"));
                return new Formatter(proto, decimal, locale.locale, options);
            }
        });
        ctor.defineData("prototype", proto, false, false, false);
        proto.defineBuiltin("constructor", ctor);
        proto.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl.DurationFormat"), false, false, true);
        intl.defineBuiltin("DurationFormat", ctor);
        realm.setIntrinsic("%Intl.DurationFormat%", ctor);
        realm.method(ctor, "supportedLocalesOf", 1, new NativeFunction.Call() {
            /** Filters canonical locale tags using the available data. / 사용 가능한 자료로 정준 로케일 태그를 거른다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return IntlServiceLocales.supported(r, Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        formatMethod(realm, proto, "format", false);
        formatMethod(realm, proto, "formatToParts", true);
        realm.method(proto, "resolvedOptions", 0, new NativeFunction.Call() {
            /** Exposes the effective options of the initialized formatter. / 초기화된 서식기의 적용 옵션을 노출한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).resolved(r);
            }
        });
    }

    /** Defines text or typed-part formatting for a validated duration. / 검증한 기간의 문자열 또는 유형별 서식 메서드를 정의한다. */
    private static void formatMethod(JsRealm realm, JsObject proto, String name, final boolean parts) {
        realm.method(proto, name, 1, new NativeFunction.Call() {
            /** Formats the first argument using the initialized receiver. / 초기화된 수신자로 첫 인수를 서식화한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).format(r, new Duration(Js.arg(args, 0)), parts);
            }
        });
    }

    /** Checks the required duration formatter branding. / 기간 서식기에 필요한 내부 타입을 확인한다. */
    private static Formatter require(JsValue input) {
        if (!(input instanceof Formatter)) {
            throw JsException.typeError("Intl.DurationFormat method requires an initialized formatter");
        }
        return (Formatter) input;
    }

    /** Stores the exact integer unit values of a valid duration. / 유효한 기간의 정확한 정수 단위 값을 저장한다. */
    private static final class Duration {
        /** Unit magnitudes in calendar-to-clock order. / 달력에서 시계 순으로 배치한 단위 절대값. */
        final BigDecimal[] values = new BigDecimal[UNITS.length];
        /** Whether all nonzero units have a negative sign. / 0이 아닌 모든 단위의 부호가 음수인지 여부. */
        final boolean negative;

        /** Reads duration properties in specified order and validates the common sign and bounds. / 명세 순서로 기간 프로퍼티를 읽고 공통 부호와 범위를 검사한다. */
        Duration(JsValue input) {
            if (!(input instanceof JsObject)) {
                throw input instanceof JsString ? JsException.rangeError("Duration strings are not duration records")
                        : JsException.typeError("A duration record is required");
            }
            JsObject object = (JsObject) input;
            boolean defined = false;
            for (int index : INPUT_ORDER) { // 영문 프로퍼티 이름 순서대로 값을 읽고 정수 변환한다.
                JsValue slot = object.get(UNITS[index] + "s");
                if (slot.isUndefined()) {
                    values[index] = BigDecimal.ZERO;
                } else {
                    defined = true;
                    double value = Ops.toNumber(slot);
                    if (Double.isNaN(value) || Double.isInfinite(value) || value != Math.floor(value)) {
                        throw JsException.rangeError("Invalid duration field: " + UNITS[index]);
                    }
                    values[index] = new BigDecimal(value);
                }
            }
            if (!defined) {
                throw JsException.typeError("The duration record has no duration properties");
            }
            int sign = 0;
            BigDecimal seconds = BigDecimal.ZERO;
            for (int i = 0; i < values.length; i++) { // 부호를 검증한 후 정확한 십진 정규화 초로 한도를 판정한다.
                BigDecimal value = values[i];
                if (value.signum() != 0) {
                    if (sign != 0 && sign != value.signum()) {
                        throw JsException.rangeError("Duration fields must have the same sign");
                    }
                    sign = value.signum();
                }
                values[i] = value.abs();
                if (i < 3) {
                    if (values[i].compareTo(MAX_CALENDAR_UNIT) >= 0) {
                        throw JsException.rangeError("Calendar duration exceeds its limit");
                    }
                } else {
                    seconds = seconds.add(values[i].multiply(SECONDS[i - 3]));
                }
            }
            if (seconds.compareTo(MAX_SECONDS) >= 0) {
                throw JsException.rangeError("Duration exceeds its normalized seconds limit");
            }
            negative = sign < 0;
        }
    }

    /** Initialized duration formatter and the style of each unit. / 초기화된 기간 서식기와 단위별 스타일. */
    private static final class Formatter extends JsObject {
        /** Resolved locale and digit system. / 결정 로케일과 숫자 체계. */
        private final LocalizedDecimal decimal;
        /** Overall duration display width or digital style. / 전체 기간 표시 너비 또는 디지털 스타일. */
        private final String baseStyle;
        /** Validated style of each duration unit. / 검증한 각 기간 단위의 스타일. */
        private final String[] styles = new String[UNITS.length];
        /** Whether zero is displayed for each unit. / 각 단위가 영일 때 표시하는지 여부. */
        private final boolean[] always = new boolean[UNITS.length];
        /** Hours-to-minutes separator. / 시와 분 사이 구분자. */
        private final String hourMinute;
        /** Minutes-to-seconds separator. / 분과 초 사이 구분자. */
        private final String minuteSecond;
        /** Requested fraction width, or -1 to use the available precision. / 요청한 소수 자릿수. 가능한 정밀도를 사용하면 -1. */
        private final int fractionDigits;

        /** Reads style options and resolves digital punctuation from CLDR. / 스타일 옵션을 읽고 CLDR 디지털 구분자를 결정한다. */
        Formatter(JsObject proto, LocalizedDecimal decimal, String locale, JsObject options) {
            super(proto);
            this.decimal = decimal;
            baseStyle = IntlServiceLocales.option(options, "style", "long|short|narrow|digital", "short");
            String digital = CldrLocaleData.inherited("dateDurationPattern", locale, ":hms");
            List<DatePatterns.Token> tokens = DatePatterns.parse(digital == null ? "h:mm:ss" : digital);
            List<String> separators = new ArrayList<String>();
            boolean twoDigitHours = false;
            for (DatePatterns.Token token : tokens) { // CLDR 디지털 기간 템플릿의 시 너비와 두 구분자를 읽는다.
                if (token.letter == 'h' || token.letter == 'H') {
                    twoDigitHours = token.width == 2;
                } else if (token.letter == 0) {
                    separators.add(token.literal);
                }
            }
            hourMinute = separators.isEmpty() ? ":" : separators.get(0);
            minuteSecond = separators.size() < 2 ? hourMinute : separators.get(1);
            String previous = "";
            for (int i = 0; i < UNITS.length; i++) { // 큰 단위에서 작은 단위 순서로 스타일과 영 표시 옵션을 읽는다.
                String plural = UNITS[i] + "s";
                JsValue styleOption = options.get(plural);
                String style = styleOption.isUndefined() ? null : Ops.toString(styleOption);
                String choices = i < 4 ? "long|short|narrow" : i < 7 ? "long|short|narrow|numeric|2-digit" : "long|short|narrow|numeric";
                if (style != null && !style.matches(choices)) {
                    throw JsException.rangeError("Invalid duration style for " + plural);
                }
                boolean byDefault = true;
                if (style == null) {
                    if ("digital".equals(baseStyle)) {
                        style = i < 4 ? "short" : "numeric";
                        byDefault = i >= 4 && i <= 6;
                    } else if (numeric(previous) || "fractional".equals(previous)) {
                        style = "numeric";
                        byDefault = i == 5 || i == 6;
                    } else {
                        style = baseStyle;
                        byDefault = false;
                    }
                }
                if (i >= 7 && "numeric".equals(style)) {
                    style = "fractional";
                    byDefault = false;
                }
                always[i] = "always".equals(IntlServiceLocales.option(options, plural + "Display", "always|auto", byDefault ? "always" : "auto"));
                if ("fractional".equals(style) && always[i] || "fractional".equals(previous) && !"fractional".equals(style)
                        || numeric(previous) && !numeric(style) && !"fractional".equals(style)) {
                    throw JsException.rangeError("Conflicting duration style for " + plural);
                }
                if (i == 4 && twoDigitHours && numeric(style) || (i == 5 || i == 6) && numeric(previous)) {
                    style = "2-digit";
                }
                styles[i] = style;
                if (i >= 4 && i < 9) {
                    previous = style;
                }
            }
            JsValue option = options.get("fractionalDigits");
            double digits = option.isUndefined() ? -1 : Ops.toNumber(option);
            if (!option.isUndefined() && !(digits >= 0 && digits <= 9)) {
                throw JsException.rangeError("Invalid duration fractionalDigits");
            }
            fractionDigits = (int) Math.floor(digits);
        }

        /** Formats the labeled or digital units and joins them using the unit list pattern. / 표시 단위 또는 디지털 단위를 서식화하여 단위 목록 패턴으로 합친다. */
        JsValue format(JsRealm realm, Duration duration, boolean parts) {
            List<LocalizedDecimal.Parts> groups = new ArrayList<LocalizedDecimal.Parts>();
            boolean showSign = true;
            for (int i = 0; i < UNITS.length; i++) { // 처음 만나는 디지털 묶음 또는 소수 단위까지 일반 단위를 하나씩 처리한다.
                if (numeric(styles[i])) {
                    LocalizedDecimal.Parts clock = digital(realm, duration, i, showSign);
                    if (clock.asText().length() != 0) {
                        groups.add(clock);
                    }
                    break;
                }
                boolean fraction = i + 1 < UNITS.length && "fractional".equals(styles[i + 1]);
                BigDecimal value = fraction ? combine(duration, i) : duration.values[i];
                if (always[i] || value.signum() != 0) {
                    LocalizedDecimal.Parts unit = new LocalizedDecimal.Parts(realm, true);
                    unit.addUnit(number(realm, duration, value, i, fraction, showSign), UNITS[i]);
                    groups.add(unit);
                    showSign = false;
                }
                if (fraction) {
                    break;
                }
            }
            LocalizedDecimal.Parts result = new LocalizedDecimal.Parts(realm, parts);
            ListFormatBuiltins.appendUnitGroups(realm, decimal.locale, "digital".equals(baseStyle) ? "short" : baseStyle, groups, result);
            return result.result();
        }

        /** Emits digital clock groups with an optional significant leading sign. / 유효한 선행 부호와 함께 디지털 시계 부분을 추가한다. */
        private LocalizedDecimal.Parts digital(JsRealm realm, Duration duration, int first, boolean showSign) {
            LocalizedDecimal.Parts result = new LocalizedDecimal.Parts(realm, true);
            BigDecimal seconds = combine(duration, 6);
            boolean hours = first == 4 && (always[4] || duration.values[4].signum() != 0);
            boolean last = always[6] || seconds.signum() != 0;
            boolean minutes = first <= 5 && (hours && last || always[5] || duration.values[5].signum() != 0);
            if (hours) {
                result.addUnit(number(realm, duration, duration.values[4], 4, false, showSign), "hour");
                showSign = false;
            }
            if (minutes) {
                if (hours) {
                    result.add("literal", hourMinute, null);
                }
                result.addUnit(number(realm, duration, duration.values[5], 5, false, showSign), "minute");
                showSign = false;
            }
            if (last) {
                if (minutes) {
                    result.add("literal", minuteSecond, null);
                }
                result.addUnit(number(realm, duration, seconds, 6, true, showSign), "second");
            }
            return result;
        }

        /** Combines the subsequent fractional units without floating-point rounding. / 후속 소수 단위를 부동소수 반올림 없이 합친다. */
        private BigDecimal combine(Duration duration, int unit) {
            BigDecimal value = duration.values[unit];
            for (int i = unit + 1; i < UNITS.length && "fractional".equals(styles[i]); i++) { // 천분의 일씩 작은 단위를 정확히 더한다.
                value = value.add(duration.values[i].scaleByPowerOfTen(-3 * (i - unit)));
            }
            return value;
        }

        /** Uses NumberFormat's shared locale rules to format one duration value. / NumberFormat의 공통 로케일 규칙으로 기간 값 하나를 표시한다. */
        private LocalizedDecimal.Parts number(JsRealm realm, Duration duration, BigDecimal value, int unit, boolean fraction, boolean showSign) {
            JsObject options = new JsObject(null);
            options.createDataProperty("numberingSystem", Js.str(decimal.numbering));
            if (numeric(styles[unit])) {
                options.createDataProperty("useGrouping", Js.FALSE);
                if ("2-digit".equals(styles[unit])) {
                    options.createDataProperty("minimumIntegerDigits", Js.num(2));
                }
            } else {
                options.createDataProperty("style", Js.str("unit"));
                options.createDataProperty("unit", Js.str(UNITS[unit]));
                options.createDataProperty("unitDisplay", Js.str(styles[unit]));
            }
            if (!showSign) {
                options.createDataProperty("signDisplay", Js.str("never"));
            }
            if (fraction) {
                options.createDataProperty("maximumFractionDigits", Js.num(fractionDigits < 0 ? 9 : fractionDigits));
                if (fractionDigits >= 0) {
                    options.createDataProperty("minimumFractionDigits", Js.num(fractionDigits));
                    options.createDataProperty("roundingMode", Js.str("trunc"));
                }
            }
            return NumberFormatBuiltins.durationParts(realm, IntlNumberDigits.Value.exact(value, duration.negative), decimal.locale, options);
        }

        /** Exposes options, hiding the internal fractional unit style name. / 내부 소수 단위 스타일 이름을 변환해 결정 옵션을 공개한다. */
        JsObject resolved(JsRealm realm) {
            JsObject result = realm.newObject();
            result.createDataProperty("locale", Js.str(decimal.locale));
            result.createDataProperty("numberingSystem", Js.str(decimal.numbering));
            result.createDataProperty("style", Js.str(baseStyle));
            for (int i = 0; i < UNITS.length; i++) { // 각 단위 스타일 뒤에 같은 단위의 영 표시 옵션을 제공한다.
                String plural = UNITS[i] + "s";
                result.createDataProperty(plural, Js.str("fractional".equals(styles[i]) ? "numeric" : styles[i]));
                result.createDataProperty(plural + "Display", Js.str(always[i] ? "always" : "auto"));
            }
            if (fractionDigits >= 0) {
                result.createDataProperty("fractionalDigits", Js.num(fractionDigits));
            }
            return result;
        }

        /** Checks for one of the two digital numeric unit styles. / 두 디지털 수치 단위 스타일 중 하나인지 확인한다. */
        private static boolean numeric(String style) {
            return "numeric".equals(style) || "2-digit".equals(style);
        }
    }
}
