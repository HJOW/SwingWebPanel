package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsBigInt;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.text.TextTransform;

/** Resolves ECMA-402 digit options and rounds exact decimal inputs. / ECMA-402 숫자 자릿수 옵션을 해석하고 정확한 십진 입력을 반올림한다. */
final class IntlNumberDigits {
    /** Minimum integer digit count. / 최소 정수 자릿수. */
    private final int minimumInteger;
    /** Minimum fraction digit count or -1 when unused. / 최소 소수 자릿수. 사용하지 않으면 -1. */
    private final int minimumFraction;
    /** Maximum fraction digit count or -1 when unused. / 최대 소수 자릿수. 사용하지 않으면 -1. */
    private final int maximumFraction;
    /** Minimum significant digit count or -1 when unused. / 최소 유효 자릿수. 사용하지 않으면 -1. */
    private final int minimumSignificant;
    /** Maximum significant digit count or -1 when unused. / 최대 유효 자릿수. 사용하지 않으면 -1. */
    private final int maximumSignificant;
    /** Numerator of the fraction rounding increment. / 소수 반올림 단위의 분자. */
    private final int increment;
    /** Requested rounding mode. / 요청한 반올림 모드. */
    private final String mode;
    /** Computed priority between fraction and significant digit strategies. / 소수 자릿수와 유효 자릿수 사이의 결정된 우선순위. */
    private final String priority;
    /** Policy for padding an integer with fractional zeros. / 정수에 소수부 0을 붙이는 정책. */
    private final String zeroDisplay;

    /** Reads digit options in specification order and checks combinations after property access. / 명세 순서로 자릿수 옵션을 읽고 프로퍼티 접근 후 조합을 검사한다. */
    IntlNumberDigits(JsObject options, int defaultMin, int defaultMax, String notation) {
        minimumInteger = numeric(options.get("minimumIntegerDigits"), 1, 21, 1);
        JsValue minimumFractionValue = options.get("minimumFractionDigits");
        JsValue maximumFractionValue = options.get("maximumFractionDigits");
        JsValue minimumSignificantValue = options.get("minimumSignificantDigits");
        JsValue maximumSignificantValue = options.get("maximumSignificantDigits");
        increment = numeric(options.get("roundingIncrement"), 1, 5000, 1);
        if (!Integer.toString(increment).matches("1|2|5|10|20|25|50|100|200|250|500|1000|2000|2500|5000")) {
            throw JsException.rangeError("Invalid rounding increment");
        }
        mode = IntlServiceLocales.option(options, "roundingMode", "ceil|floor|expand|trunc|halfCeil|halfFloor|halfExpand|halfTrunc|halfEven",
                "halfExpand");
        String requested = IntlServiceLocales.option(options, "roundingPriority", "auto|morePrecision|lessPrecision", "auto");
        zeroDisplay = IntlServiceLocales.option(options, "trailingZeroDisplay", "auto|stripIfInteger", "auto");
        boolean automatic = "auto".equals(requested);
        boolean hasSignificant = !minimumSignificantValue.isUndefined() || !maximumSignificantValue.isUndefined();
        boolean hasFraction = !minimumFractionValue.isUndefined() || !maximumFractionValue.isUndefined();
        boolean needSignificant = !automatic || hasSignificant;
        boolean needFraction = !automatic || !hasSignificant && (hasFraction || !"compact".equals(notation));
        if (!needSignificant && !needFraction) {
            // 축약 표기의 기본 동작은 정수 자리와 유효 자릿수 둘을 비교한다.
            minimumFraction = maximumFraction = 0;
            minimumSignificant = 1;
            maximumSignificant = 2;
            priority = "morePrecision";
        } else {
            priority = requested;
            minimumSignificant = needSignificant ? numeric(minimumSignificantValue, 1, 21, 1) : -1;
            maximumSignificant = needSignificant ? numeric(maximumSignificantValue, minimumSignificant, 21, 21) : -1;
            int min = needFraction ? numeric(minimumFractionValue, 0, 100, -1) : -1;
            int max = needFraction ? numeric(maximumFractionValue, 0, 100, -1) : -1;
            int maximumDefault = increment == 1 ? defaultMax : defaultMin;
            minimumFraction = needFraction ? min >= 0 ? min : max >= 0 ? Math.min(defaultMin, max) : defaultMin : -1;
            maximumFraction = needFraction ? max >= 0 ? max : Math.max(maximumDefault, minimumFraction) : -1;
            if (minimumFraction > maximumFraction) {
                throw JsException.rangeError("Minimum fraction digits exceed the maximum");
            }
        }
        if (increment != 1 && maximumSignificant >= 0) {
            throw JsException.typeError("Rounding increment requires fraction digit rounding");
        }
        if (increment != 1 && minimumFraction != maximumFraction) {
            throw JsException.rangeError("Rounding increment requires equal minimum and maximum fraction digits");
        }
    }

    /** Validates a numeric option before rounding its integer value down. / 숫자 옵션의 범위를 판정하고 정수값으로 내림한다. */
    private static int numeric(JsValue value, int min, int max, int fallback) {
        if (value.isUndefined()) {
            return fallback;
        }
        double number = Ops.toNumber(value);
        if (Double.isNaN(number) || number < min || number > max) {
            throw JsException.rangeError("Intl digit option outside its range");
        }
        return (int) Math.floor(number);
    }

    /** Rounds an absolute decimal, using the original sign for directional modes. / 방향 반올림에 원래 부호를 적용해 절대 십진값을 반올림한다. */
    BigDecimal round(BigDecimal input, boolean negative) {
        RoundingMode rounding = roundingMode(negative);
        int magnitude = magnitude(input);
        int significantScale = maximumSignificant - 1 - magnitude;
        boolean fixed = maximumSignificant < 0 || maximumFraction >= 0
                && ("morePrecision".equals(priority) ? maximumFraction > significantScale : maximumFraction <= significantScale);
        BigDecimal result;
        int minimum;
        if (fixed) {
            BigDecimal step = BigDecimal.valueOf(increment, maximumFraction);
            result = increment == 1 ? input.setScale(maximumFraction, rounding) : input.divide(step, 0, rounding).multiply(step);
            minimum = minimumFraction;
        } else {
            result = input.setScale(significantScale, rounding);
            minimum = Math.max(0, minimumSignificant - 1 - magnitude(result));
        }
        result = result.signum() == 0 ? BigDecimal.ZERO : result.stripTrailingZeros();
        if ("stripIfInteger".equals(zeroDisplay) && result.scale() <= 0) {
            minimum = 0;
        }
        return result.setScale(Math.max(result.scale(), minimum));
    }

    /** Returns the decimal magnitude from the normalized significand and scale. / 정규화한 유효부와 스케일에서 십진 자릿수를 반환한다. */
    static int magnitude(BigDecimal value) {
        return value.signum() == 0 ? 0 : value.precision() - value.scale() - 1;
    }

    /** Returns the number of integral digits required by formatting. / 서식에 필요한 정수부 자릿수를 반환한다. */
    int minimumInteger() {
        return minimumInteger;
    }

    /** Converts a signed Intl rounding option to the equivalent unsigned mode. / 부호 있는 Intl 반올림 옵션을 동등한 절대값 모드로 바꾼다. */
    private RoundingMode roundingMode(boolean negative) {
        if ("ceil".equals(mode)) {
            return negative ? RoundingMode.DOWN : RoundingMode.UP;
        }
        if ("floor".equals(mode)) {
            return negative ? RoundingMode.UP : RoundingMode.DOWN;
        }
        if ("expand".equals(mode)) {
            return RoundingMode.UP;
        }
        if ("trunc".equals(mode)) {
            return RoundingMode.DOWN;
        }
        if ("halfCeil".equals(mode)) {
            return negative ? RoundingMode.HALF_DOWN : RoundingMode.HALF_UP;
        }
        if ("halfFloor".equals(mode)) {
            return negative ? RoundingMode.HALF_UP : RoundingMode.HALF_DOWN;
        }
        if ("halfTrunc".equals(mode)) {
            return RoundingMode.HALF_DOWN;
        }
        return "halfEven".equals(mode) ? RoundingMode.HALF_EVEN : RoundingMode.HALF_UP;
    }

    /** Appends initialized digit slots to a resolved options object. / 결정 옵션 객체에 초기화한 자릿수 슬롯을 추가한다. */
    void resolvedDigits(JsObject result) {
        result.defineData("minimumIntegerDigits", Js.num(minimumInteger), true, true, true);
        if (maximumFraction >= 0) {
            result.defineData("minimumFractionDigits", Js.num(minimumFraction), true, true, true);
            result.defineData("maximumFractionDigits", Js.num(maximumFraction), true, true, true);
        }
        if (maximumSignificant >= 0) {
            result.defineData("minimumSignificantDigits", Js.num(minimumSignificant), true, true, true);
            result.defineData("maximumSignificantDigits", Js.num(maximumSignificant), true, true, true);
        }
    }

    /** Appends the rounding options after other resolved fields. / 다른 결정 필드 뒤에 반올림 옵션을 붙인다. */
    void resolvedRounding(JsObject result) {
        result.defineData("roundingIncrement", Js.num(increment), true, true, true);
        result.defineData("roundingMode", Js.str(mode), true, true, true);
        result.defineData("roundingPriority", Js.str(priority), true, true, true);
        result.defineData("trailingZeroDisplay", Js.str(zeroDisplay), true, true, true);
    }

    /** ECMAScript Intl mathematical value, including the three nonfinite values and signed zero. / 비유한 값 세 가지 및 부호 0을 포함하는 ECMAScript Intl 수학적 값. */
    static final class Value {
        /** Exact finite data, or null for a nonfinite result. / 정확한 유한 값. 비유한 경우 null. */
        final BigDecimal number;
        /** Nonfinite value name, or null for finite input. / 비유한 값 이름. 유한 입력이면 null. */
        final String special;
        /** Whether the sign is negative, including signed zero. / 부호 있는 0을 포함하여 음수인지 여부. */
        final boolean negative;

        /** Stores a converted input at its exact decimal magnitude. / 변환한 입력을 정확한 십진 자릿수로 저장한다. */
        private Value(BigDecimal number, String special, boolean negative) {
            this.number = number;
            this.special = special;
            this.negative = negative;
        }

        /** Creates an exact finite value from duration components, including signed zero. / 부호 있는 0을 포함해 기간 필드로 정확한 유한 수를 만든다. */
        static Value exact(BigDecimal magnitude, boolean negative) {
            return new Value(magnitude, null, negative);
        }

        /** Converts a script value using its numeric primitive and preserves exact decimal string inputs. / 숫자 힌트 원시값을 얻고 정확한 십진 문자열 입력을 보존한다. */
        static Value from(JsValue value) {
            JsValue primitive = Ops.toPrimitive(value, Ops.HINT_NUMBER);
            if (primitive instanceof JsBigInt) {
                BigInteger integer = ((JsBigInt) primitive).getValue();
                return new Value(new BigDecimal(integer.abs()), null, integer.signum() < 0);
            }
            double number = Ops.toNumber(primitive);
            boolean negative = Double.doubleToLongBits(number) < 0;
            if (Double.isNaN(number) || Double.isInfinite(number)) {
                return new Value(null, Double.isNaN(number) ? "NaN" : negative ? "-Infinity" : "Infinity", negative);
            }
            if (number == 0) {
                return new Value(BigDecimal.ZERO, null, negative);
            }
            if (primitive instanceof JsString) {
                String text = TextTransform.trim(((JsString) primitive).getValue());
                if (text.startsWith("0x") || text.startsWith("0X")) {
                    return new Value(new BigDecimal(new BigInteger(text.substring(2), 16)), null, false);
                }
                if (text.startsWith("0b") || text.startsWith("0B")) {
                    return new Value(new BigDecimal(new BigInteger(text.substring(2), 2)), null, false);
                }
                if (text.startsWith("0o") || text.startsWith("0O")) {
                    return new Value(new BigDecimal(new BigInteger(text.substring(2), 8)), null, false);
                }
                return new Value(new BigDecimal(text).abs(), null, negative);
            }
            return new Value(new BigDecimal(Ops.toString(Js.num(Math.abs(number)))), null, negative);
        }
    }
}
