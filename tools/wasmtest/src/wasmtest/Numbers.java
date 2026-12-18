package wasmtest;

import java.math.BigInteger;

/**
 * Numeric literals of the WebAssembly text format (Core §6.3): decimal or
 * hexadecimal integers with optional underscores and sign, and floats with
 * decimal or hexadecimal mantissas, infinities and NaN payloads. Integer
 * values are accepted in either signed or unsigned range and normalized to
 * their bit pattern. Float literals that overflow to infinity are rejected.
 * <p>
 * WebAssembly 텍스트 형식의 숫자 리터럴(Core §6.3)이다: 선택적 밑줄·부호가 있는
 * 10진·16진 정수와, 10진·16진 가수, 무한대, NaN 페이로드가 있는 부동소수다. 정수는
 * 부호 있는·없는 범위를 모두 받아 비트 패턴으로 정규화한다. 무한대로 넘치는
 * 부동소수 리터럴은 거부한다.
 */
public final class Numbers {
    /** 2^64-1 as a decimal string. / 10진 문자열 2^64-1. */
    private static final BigInteger U64_MAX = new BigInteger("18446744073709551615");

    /** Smallest signed 64-bit value, -2^63. / 부호 있는 64비트 최솟값 -2^63. */
    private static final BigInteger I64_MIN = BigInteger.valueOf(Long.MIN_VALUE);

    /** Largest unsigned 32-bit value, 2^32-1. / 부호 없는 32비트 최댓값 2^32-1. */
    private static final BigInteger U32_MAX = BigInteger.valueOf(0xffffffffL);

    /** Smallest signed 32-bit value, -2^31. / 부호 있는 32비트 최솟값 -2^31. */
    private static final BigInteger I32_MIN = BigInteger.valueOf(Integer.MIN_VALUE);

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private Numbers() {
    }

    /**
     * Parses an i32 literal, accepting signed or unsigned range.
     * 부호 있는·없는 범위를 받아 i32 리터럴을 해석한다.
     *
     * @param text literal / 리터럴
     * @return 32-bit pattern / 32비트 패턴
     */
    public static int parseI32(String text) {
        BigInteger value = parseInteger(text);
        if (value.compareTo(I32_MIN) < 0 || value.compareTo(U32_MAX) > 0) {
            throw new WastParseException("i32 constant out of range: " + text);
        }
        return value.intValue();
    }

    /**
     * Parses an i64 literal, accepting signed or unsigned range.
     * 부호 있는·없는 범위를 받아 i64 리터럴을 해석한다.
     *
     * @param text literal / 리터럴
     * @return 64-bit pattern / 64비트 패턴
     */
    public static long parseI64(String text) {
        BigInteger value = parseInteger(text);
        if (value.compareTo(I64_MIN) < 0 || value.compareTo(U64_MAX) > 0) {
            throw new WastParseException("i64 constant out of range: " + text);
        }
        return value.longValue();
    }

    /**
     * Parses an f32 literal into raw bits.
     * f32 리터럴을 원시 비트로 해석한다.
     *
     * @param text literal / 리터럴
     * @return binary32 bits / binary32 비트
     */
    public static int parseF32Bits(String text) {
        checkUnderscores(text, text.indexOf("0x") >= 0);
        String body = text.replace("_", "");
        int sign = 0;
        if (body.startsWith("+")) {
            body = body.substring(1);
        } else if (body.startsWith("-")) {
            sign = 0x80000000;
            body = body.substring(1);
        }
        if ("inf".equals(body)) {
            return sign | 0x7f800000;
        }
        if ("nan".equals(body)) {
            return sign | 0x7fc00000;
        }
        if (body.startsWith("nan:0x")) {
            BigInteger payload = new BigInteger(body.substring(6), 16);
            if (payload.signum() <= 0 || payload.bitLength() > 23) {
                throw new WastParseException("Invalid f32 NaN payload: " + text);
            }
            return sign | 0x7f800000 | payload.intValue();
        }
        checkFloatSyntax(body, false);
        float value;
        if (body.startsWith("0x") || body.startsWith("0X")) {
            // f32 는 정확한 값을 한 번만 반올림해야 한다.
            value = roundToFloat(parseHexFloat(body));
        } else {
            value = Float.parseFloat(body);
        }
        if (Float.isInfinite(value)) {
            throw new WastParseException("f32 constant out of range: " + text);
        }
        return sign | Float.floatToRawIntBits(value);
    }

    /**
     * Parses an f64 literal into raw bits.
     * f64 리터럴을 원시 비트로 해석한다.
     *
     * @param text literal / 리터럴
     * @return binary64 bits / binary64 비트
     */
    public static long parseF64Bits(String text) {
        checkUnderscores(text, text.indexOf("0x") >= 0);
        String body = text.replace("_", "");
        long sign = 0;
        if (body.startsWith("+")) {
            body = body.substring(1);
        } else if (body.startsWith("-")) {
            sign = Long.MIN_VALUE;
            body = body.substring(1);
        }
        if ("inf".equals(body)) {
            return sign | 0x7ff0000000000000L;
        }
        if ("nan".equals(body)) {
            return sign | 0x7ff8000000000000L;
        }
        if (body.startsWith("nan:0x")) {
            BigInteger payload = new BigInteger(body.substring(6), 16);
            if (payload.signum() <= 0 || payload.bitLength() > 52) {
                throw new WastParseException("Invalid f64 NaN payload: " + text);
            }
            return sign | 0x7ff0000000000000L | payload.longValue();
        }
        checkFloatSyntax(body, true);
        double value;
        if (body.startsWith("0x") || body.startsWith("0X")) {
            value = roundToDouble(parseHexFloat(body));
        } else {
            value = Double.parseDouble(body);
        }
        if (Double.isInfinite(value)) {
            throw new WastParseException("f64 constant out of range: " + text);
        }
        return sign | Double.doubleToRawLongBits(value);
    }

    /**
     * Parses a value type keyword into its binary code.
     * 값 타입 키워드를 바이너리 코드로 해석한다.
     *
     * @param text keyword / 키워드
     * @return binary code or -1 / 바이너리 코드 또는 -1
     */
    public static int parseValueTypeCode(String text) {
        if ("i32".equals(text)) {
            return 0x7f;
        }
        if ("i64".equals(text)) {
            return 0x7e;
        }
        if ("f32".equals(text)) {
            return 0x7d;
        }
        if ("f64".equals(text)) {
            return 0x7c;
        }
        if ("v128".equals(text)) {
            return 0x7b;
        }
        if ("funcref".equals(text)) {
            return 0x70;
        }
        if ("externref".equals(text)) {
            return 0x6f;
        }
        return -1;
    }

    /**
     * Parses an unsigned 32-bit index literal.
     * 부호 없는 32비트 인덱스 리터럴을 해석한다.
     *
     * @param text literal / 리터럴
     * @return index bits / 인덱스 비트
     */
    public static int parseIndex(String text) {
        // 인덱스는 u32 이므로 부호가 없다.
        if (text.startsWith("+") || text.startsWith("-")) {
            throw new WastParseException("Index must be unsigned: " + text);
        }
        BigInteger value = parseInteger(text);
        if (value.signum() < 0 || value.compareTo(U32_MAX) > 0) {
            throw new WastParseException("Index out of range: " + text);
        }
        return value.intValue();
    }

    /**
     * Parses a hexadecimal float exactly. The binary exponent is optional in
     * the text format, unlike Java's parser, so the exact value is built as a
     * BigDecimal and rounded once by its double conversion.
     * 16진 부동소수를 정확히 해석한다. 텍스트 형식은 Java 해석기와 달리 2진 지수를
     * 생략할 수 있으므로, 정확한 값을 BigDecimal 로 만들고 double 변환에서 한 번만
     * 반올림한다.
     *
     * @param body literal starting with 0x / 0x 로 시작하는 리터럴
     * @return exact value / 정확한 값
     */
    private static java.math.BigDecimal parseHexFloat(String body) {
        String digits = body.substring(2);
        int exponent = 0;
        int exponentIndex = -1;
        // 16진 부동소수에서 지수 표시 p 의 위치를 찾는다.
        for (int index = 0; index < digits.length(); index++) {
            char c = digits.charAt(index);
            if (c == 'p' || c == 'P') {
                exponentIndex = index;
                break;
            }
        }
        if (exponentIndex >= 0) {
            String exponentText = digits.substring(exponentIndex + 1);
            if (exponentText.startsWith("+")) {
                exponentText = exponentText.substring(1);
            }
            try {
                exponent = Integer.parseInt(exponentText);
            } catch (NumberFormatException huge) {
                throw new WastParseException("Float exponent out of range: " + body);
            }
            digits = digits.substring(0, exponentIndex);
        }
        int dot = digits.indexOf('.');
        int fraction = 0;
        if (dot >= 0) {
            fraction = digits.length() - dot - 1;
            digits = digits.substring(0, dot) + digits.substring(dot + 1);
        }
        java.math.BigInteger mantissa = new java.math.BigInteger(digits, 16);
        int binaryExponent = exponent - 4 * fraction;
        java.math.BigDecimal value = new java.math.BigDecimal(mantissa);
        if (binaryExponent >= 0) {
            value = value.multiply(new java.math.BigDecimal(java.math.BigInteger.ONE.shiftLeft(binaryExponent)));
        } else {
            value = value.divide(new java.math.BigDecimal(java.math.BigInteger.ONE.shiftLeft(-binaryExponent)));
        }
        return value;
    }

    /**
     * Rounds an exact decimal value to the nearest binary32 value, ties to even.
     * 정확한 10진 값을 가장 가까운 binary32 값으로 반올림한다(짝수 선호).
     *
     * @param exact exact value / 정확한 값
     * @return rounded float / 반올림한 float
     */
    private static float roundToFloat(java.math.BigDecimal exact) {
        return Float.intBitsToFloat((int) roundToBinary(exact, 24, 8, -126, 127));
    }

    /**
     * Rounds an exact decimal value to the nearest binary64 value, ties to even.
     * 정확한 10진 값을 가장 가까운 binary64 값으로 반올림한다(짝수 선호).
     *
     * @param exact exact value / 정확한 값
     * @return rounded double / 반올림한 double
     */
    private static double roundToDouble(java.math.BigDecimal exact) {
        return Double.longBitsToDouble(roundToBinary(exact, 53, 11, -1022, 1023));
    }

    /**
     * Rounds an exact value to an IEEE 754 binary format.
     * 정확한 값을 IEEE 754 2진 형식으로 반올림한다.
     *
     * @param exact exact value / 정확한 값
     * @param precision significand bits including the hidden bit / 숨은 비트를 포함한 유효숫자 비트
     * @param exponentBits exponent field width / 지수 필드 폭
     * @param minExponent minimum normal exponent / 최소 정규 지수
     * @param maxExponent maximum normal exponent / 최대 정규 지수
     * @return raw bits in the low bits (f32: 32 bits, f64: 64 bits) / 하위 비트의 원시 값
     */
    private static long roundToBinary(java.math.BigDecimal exact, int precision, int exponentBits,
            int minExponent, int maxExponent) {
        if (exact.signum() == 0) {
            return 0L;
        }
        boolean negative = exact.signum() < 0;
        java.math.BigDecimal value = exact.abs();
        int bias = (1 << (exponentBits - 1)) - 1;
        long signBit = 1L << (precision - 1 + exponentBits);
        if (value.compareTo(pow2(maxExponent + 1)) >= 0) {
            return signBit | (((1L << exponentBits) - 1) << (precision - 1));
        }
        int exponent = minExponent;
        if (value.compareTo(pow2(minExponent)) >= 0) {
            exponent = (int) Math.floor(Math.log(value.doubleValue()) / Math.log(2.0));
            if (exponent < minExponent) {
                exponent = minExponent;
            }
            if (exponent > maxExponent) {
                exponent = maxExponent;
            }
            // 값이 2^exponent 보다 작으면 최소 지수까지 지수를 낮춘다.
            while (exponent > minExponent && value.compareTo(pow2(exponent)) < 0) {
                exponent--;
            }
            // 값이 다음 2의 거듭제곱 이상이면 지수를 올린다.
            while (value.compareTo(pow2(exponent + 1)) >= 0) {
                exponent++;
            }
        }
        java.math.BigDecimal scale = pow2(exponent - (precision - 1));
        java.math.BigDecimal[] quotient = value.divideAndRemainder(scale);
        java.math.BigInteger q = quotient[0].toBigInteger();
        int half = quotient[1].compareTo(scale.divide(java.math.BigDecimal.valueOf(2L)));
        if (half > 0 || (half == 0 && q.testBit(0))) {
            q = q.add(java.math.BigInteger.ONE);
        }
        if (q.bitLength() == precision + 1) {
            q = q.shiftRight(1);
            exponent++;
        }
        if (exponent > maxExponent) {
            return signBit | (((1L << exponentBits) - 1) << (precision - 1));
        }
        long mantissaMask = (1L << (precision - 1)) - 1;
        long bits;
        if (q.bitLength() <= precision - 1) {
            bits = q.longValue();
        } else {
            bits = (((long) (exponent + bias)) << (precision - 1)) | (q.longValue() & mantissaMask);
        }
        return negative ? bits | signBit : bits;
    }
    /**
     * Returns an exact power of two as a BigDecimal.
     * 2의 거듭제곱을 정확한 BigDecimal 로 반환한다.
     *
     * @param exponent power / 지수
     * @return 2^exponent
     */
    private static java.math.BigDecimal pow2(int exponent) {
        if (exponent >= 0) {
            return new java.math.BigDecimal(java.math.BigInteger.ONE.shiftLeft(exponent));
        }
        return java.math.BigDecimal.ONE.divide(
                new java.math.BigDecimal(java.math.BigInteger.ONE.shiftLeft(-exponent)));
    }

    /**
     * Parses a signed or unsigned integer into a BigInteger.
     * 부호 있는·없는 정수를 BigInteger 로 해석한다.
     *
     * @param text literal / 리터럴
     * @return numeric value / 수 값
     */
    private static BigInteger parseInteger(String text) {
        checkUnderscores(text);
        String body = text.replace("_", "");
        boolean negative = false;
        if (body.startsWith("+")) {
            body = body.substring(1);
        } else if (body.startsWith("-")) {
            negative = true;
            body = body.substring(1);
        }
        int radix = 10;
        String digits = body;
        if (body.startsWith("0x") || body.startsWith("0X")) {
            radix = 16;
            digits = body.substring(2);
        }
        validateDigits(digits, radix, text);
        BigInteger value = new BigInteger(digits, radix);
        return negative ? value.negate() : value;
    }

    /**
     * Checks that every underscore sits between two hexadecimal digits.
     * 모든 밑줄이 두 16진수 사이에 있는지 확인한다.
     *
     * @param text literal / 리터럴
     */
    private static void checkUnderscores(String text) {
        checkUnderscores(text, true);
    }

    /**
     * Checks that every underscore sits between two digits of the same run.
     * In decimal floats the exponent marker e is not a digit, and in hex
     * floats the binary exponent marker p is not a digit.
     * 모든 밑줄이 같은 숫자 열의 두 숫자 사이에 있는지 확인한다. 10진 부동소수에서
     * 지수 표시 e 는 숫자가 아니고, 16진 부동소수에서 2진 지수 표시 p 는 숫자가 아니다.
     *
     * @param text literal / 리터럴
     * @param hex true for hexadecimal literals / 16진 리터럴이면 true
     */
    private static void checkUnderscores(String text, boolean hex) {
        // 모든 밑줄이 숫자 사이에 있는지 검사한다.
        for (int index = 0; index < text.length(); index++) {
            if (text.charAt(index) == '_') {
                if (index == 0 || index + 1 >= text.length()
                        || Character.digit(text.charAt(index - 1), 16) < 0
                        || Character.digit(text.charAt(index + 1), 16) < 0) {
                    throw new WastParseException("Misplaced underscore: " + text);
                }
                char before = text.charAt(index - 1);
                char after = text.charAt(index + 1);
                if (hex && (before == 'p' || before == 'P' || after == 'p' || after == 'P')) {
                    throw new WastParseException("Misplaced underscore: " + text);
                }
                if (!hex && (before == 'e' || before == 'E' || after == 'e' || after == 'E')) {
                    throw new WastParseException("Misplaced underscore: " + text);
                }
            }
        }
    }

    /**
     * Validates a digit run of the given radix.
     * 주어진 진법의 숫자 열을 검증한다.
     *
     * @param digits digits without underscores / 밑줄을 뺀 숫자
     * @param radix 10 or 16 / 10 또는 16
     * @param original original literal for messages / 메시지용 원본
     */
    private static void validateDigits(String digits, int radix, String original) {
        if (digits.length() == 0) {
            throw new WastParseException("Malformed integer: " + original);
        }
        // 모든 글자가 해당 진법의 숫자인지 검사한다.
        for (int index = 0; index < digits.length(); index++) {
            if (Character.digit(digits.charAt(index), radix) < 0) {
                throw new WastParseException("Malformed integer: " + original);
            }
        }
    }

    /**
     * Checks the grammar of a numeric float body so Java's parser cannot
     * accept suffixes or words the text format does not allow.
     * 숫자 부동소수 본문의 문법을 확인해, Java 해석기가 텍스트 형식에 없는 접미사나
     * 단어를 받아들이지 않게 한다.
     *
     * @param body literal without sign and underscores / 부호·밑줄을 뺀 리터럴
     * @param wide true for f64 / f64 이면 true
     */
    private static void checkFloatSyntax(String body, boolean wide) {
        int position = 0;
        boolean hex = body.startsWith("0x");
        if (hex) {
            position = 2;
        }
        int digits = 0;
        // 정수부 숫자를 건너뛰며 자릿수를 센다.
        while (position < body.length() && isHexOrDecimalDigit(body.charAt(position), hex)) {
            position++;
            digits++;
        }
        if (position < body.length() && body.charAt(position) == '.') {
            if (digits == 0) {
                throw new WastParseException("Malformed float: " + body);
            }
            position++;
            // 소수점 뒤의 숫자를 건너뛰며 자릿수에 더한다.
            while (position < body.length() && isHexOrDecimalDigit(body.charAt(position), hex)) {
                position++;
                digits++;
            }
        }
        if (digits == 0) {
            throw new WastParseException("Malformed float: " + body);
        }
        if (position < body.length() && (hex ? (body.charAt(position) == 'p' || body.charAt(position) == 'P')
                : (body.charAt(position) == 'e' || body.charAt(position) == 'E'))) {
            position++;
            if (position < body.length() && (body.charAt(position) == '+' || body.charAt(position) == '-')) {
                position++;
            }
            int exponentDigits = 0;
            // 지수부의 10진 숫자를 세어 비어 있는지 확인한다.
            while (position < body.length() && isDecimalDigit(body.charAt(position))) {
                position++;
                exponentDigits++;
            }
            if (exponentDigits == 0) {
                throw new WastParseException("Malformed float exponent: " + body);
            }
        }
        if (position != body.length()) {
            throw new WastParseException("Malformed float: " + body);
        }
    }

    /**
     * Tells whether a character is a decimal digit.
     * 문자가 10진 숫자인지 알려 준다.
     *
     * @param c character / 문자
     * @return true for 0-9 / 0-9 이면 true
     */
    private static boolean isDecimalDigit(char c) {
        return c >= '0' && c <= '9';
    }

    /**
     * Tells whether a character is a valid digit for the radix.
     * 문자가 해당 진법의 숫자인지 알려 준다.
     *
     * @param c character / 문자
     * @param hex true for hexadecimal / 16진수이면 true
     * @return true for a digit / 숫자이면 true
     */
    private static boolean isHexOrDecimalDigit(char c, boolean hex) {
        if (isDecimalDigit(c)) {
            return true;
        }
        return hex && ((c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'));
    }
}
