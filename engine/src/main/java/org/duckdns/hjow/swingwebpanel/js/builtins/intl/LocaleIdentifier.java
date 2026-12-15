package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.HashSet;
import java.util.Set;

/**
 * Checks the well-formed locale tag syntax used by ECMA-402 before applying CLDR aliases.
 * <p>CLDR 별칭을 적용하기 전에 ECMA-402의 로케일 태그 문법에 맞는지 확인한다.
 */
final class LocaleIdentifier {
    /** Prevents instances of the static grammar checker. / 정적 문법 검사기의 인스턴스 생성을 막는다. */
    private LocaleIdentifier() {
    }

    /** Returns whether the input matches ECMA-402 IsWellFormedLanguageTag. / 입력이 ECMA-402 IsWellFormedLanguageTag에 맞는지 반환한다. */
    static boolean isWellFormed(String input) {
        if (input == null) {
            return false;
        }
        String[] parts = lowerAscii(input).split("-", -1);
        // 사설 확장까지 포함하여 모든 부분의 허용 길이와 ASCII 범위를 한 번 검사한다.
        for (String part : parts) {
            if (part.length() < 1 || part.length() > 8 || !all(part, false)) {
                return false;
            }
        }
        int next = languageEnd(parts, 0, parts.length);
        if (next < 0) {
            return false;
        }
        Set<String> extensions = new HashSet<String>();
        while (next < parts.length) { // 싱글턴의 중복을 검사하고 확장별 구문을 판정한다.
            String singleton = parts[next++];
            if (singleton.length() != 1 || !extensions.add(singleton) || next == parts.length) {
                return false;
            }
            if ("x".equals(singleton)) { // 사설 확장 안에서는 한 글자도 일반 부분 태그다.
                return true;
            }
            int end = next;
            while (end < parts.length && parts[end].length() != 1) { // 다음 확장 싱글턴까지 탐색한다.
                end++;
            }
            if (end == next || "u".equals(singleton) && !unicodeExtension(parts, next, end)
                    || "t".equals(singleton) && !transformExtension(parts, next, end)) {
                return false;
            }
            next = end;
        }
        return true;
    }

    /** Reads the language core up to an extension or a transformed field. / 확장이나 변환 필드 앞까지 언어 코어를 읽는다. */
    private static int languageEnd(String[] parts, int start, int limit) {
        String language = parts[start];
        if (language.length() < 2 || language.length() == 4 || !all(language, true)) {
            return -1;
        }
        int next = start + 1;
        if (next < limit && parts[next].length() == 4 && all(parts[next], true)) {
            next++;
        }
        if (next < limit && isRegion(parts[next])) {
            next++;
        }
        Set<String> variants = new HashSet<String>();
        while (next < limit && isVariant(parts[next])) { // 지역 뒤에 이어지는 변형만 수집하고 중복을 거부한다.
            if (!variants.add(parts[next++])) {
                return -1;
            }
        }
        return next;
    }

    /** Checks a Unicode region code. / 유니코드 지역 코드를 검사한다. */
    private static boolean isRegion(String part) {
        return part.length() == 2 && all(part, true) || part.length() == 3
                && isDigit(part.charAt(0)) && isDigit(part.charAt(1)) && isDigit(part.charAt(2));
    }

    /** Checks a variant whose shape permits four characters only when it starts with a digit. / 네 글자 변형은 첫 글자가 숫자인 경우에만 허용한다. */
    private static boolean isVariant(String part) {
        return part.length() >= 5 || part.length() == 4 && isDigit(part.charAt(0));
    }

    /** Checks an extension's two-character Unicode keys; duplicates are canonicalized later. / 확장의 두 글자 유니코드 키를 검사하며 중복은 정규화에서 처리한다. */
    private static boolean unicodeExtension(String[] parts, int start, int end) {
        for (int i = start; i < end; i++) { // 두 글자인 부분은 키이므로 둘째 글자가 문자여야 한다.
            if (parts[i].length() == 2 && !isLetter(parts[i].charAt(1))) {
                return false;
            }
        }
        return true;
    }

    /** Checks the optional transformed language and the nonempty values following each transform key. / 선택 변환 언어와 각 변환 키 뒤의 비어 있지 않은 값을 검사한다. */
    private static boolean transformExtension(String[] parts, int start, int end) {
        int next = isTransformKey(parts[start]) ? start : languageEnd(parts, start, end);
        if (next < 0) {
            return false;
        }
        while (next < end) { // 각 필드는 변환 키와 세 글자 이상인 값 하나 이상으로 구성된다.
            if (!isTransformKey(parts[next++])) {
                return false;
            }
            int value = next;
            while (next < end && parts[next].length() >= 3) { // 같은 필드에 속한 값 부분을 소비한다.
                next++;
            }
            if (next == value) {
                return false;
            }
        }
        return true;
    }

    /** Checks the letter-digit shape of a transform key. / 변환 키가 문자와 숫자 순서인지 확인한다. */
    private static boolean isTransformKey(String part) {
        return part.length() == 2 && isLetter(part.charAt(0)) && isDigit(part.charAt(1));
    }

    /** Checks every code unit against ASCII letters or letters and digits. / 코드 단위마다 ASCII 문자 또는 문자와 숫자에 속하는지 검사한다. */
    private static boolean all(String part, boolean lettersOnly) {
        for (int i = 0; i < part.length(); i++) { // 비 ASCII 문자가 Unicode 대소문자 변환으로 허용되는 일을 막는다.
            char c = part.charAt(i);
            if (!isLetter(c) && (lettersOnly || !isDigit(c))) {
                return false;
            }
        }
        return true;
    }

    /** Checks a lower-case ASCII letter. / ASCII 소문자인지 확인한다. */
    private static boolean isLetter(char c) {
        return c >= 'a' && c <= 'z';
    }

    /** Checks an ASCII decimal digit. / ASCII 십진 숫자인지 확인한다. */
    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    /** Lowercases only ASCII letters without depending on the Java default locale. / Java 기본 로케일과 무관하게 ASCII 문자만 소문자로 바꾼다. */
    private static String lowerAscii(String text) {
        char[] chars = text.toCharArray();
        for (int i = 0; i < chars.length; i++) { // ASCII 대문자만 같은 위치의 소문자로 바꾼다.
            if (chars[i] >= 'A' && chars[i] <= 'Z') {
                chars[i] = (char) (chars[i] + ('a' - 'A'));
            }
        }
        return new String(chars);
    }
}
