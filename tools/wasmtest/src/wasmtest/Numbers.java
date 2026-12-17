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

    /** -2^63. / -2^63. */
    private static final BigInteger I64_MIN = BigInteger.valueOf(Long.MIN_VALUE);

    /** 2^32-1. / 2^32-1. */
    private static final BigInteger U32_MAX = BigInteger.valueOf(0xffffffffL);

    /** -2^31. / -2^31. */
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
        float value = Float.parseFloat(body);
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
        double value = Double.parseDouble(body);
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
        BigInteger value = parseInteger(text);
        if (value.signum() < 0 || value.compareTo(U32_MAX) > 0) {
            throw new WastParseException("Index out of range: " + text);
        }
        return value.intValue();
    }

    /**
     * Parses a signed or unsigned integer into a BigInteger.
     * 부호 있는·없는 정수를 BigInteger 로 해석한다.
     *
     * @param text literal / 리터럴
     * @return numeric value / 수 값
     */
    private static BigInteger parseInteger(String text) {
        String body = text.replace("_", "");
        boolean negative = false;
        if (body.startsWith("+")) {
            body = body.substring(1);
        } else if (body.startsWith("-")) {
            negative = true;
            body = body.substring(1);
        }
        int radix = 10;
        if (body.startsWith("0x") || body.startsWith("0X")) {
            radix = 16;
            body = body.substring(2);
        }
        if (body.length() == 0) {
            throw new WastParseException("Malformed integer: " + text);
        }
        BigInteger value;
        try {
            value = new BigInteger(body, radix);
        } catch (NumberFormatException invalid) {
            throw new WastParseException("Malformed integer: " + text);
        }
        return negative ? value.negate() : value;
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
        while (position < body.length() && isHexOrDecimalDigit(body.charAt(position), hex)) {
            position++;
            digits++;
        }
        if (position < body.length() && body.charAt(position) == '.') {
            position++;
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
