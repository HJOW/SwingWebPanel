package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Checks the well-formed locale tag syntax used by ECMA-402 before applying CLDR aliases.
 * <p>CLDR 별칭을 적용하기 전에 ECMA-402의 로케일 태그 문법에 맞는지 확인한다.
 */
final class LocaleIdentifier {
    /** Prevents instances of the static grammar checker. / 정적 문법 검사기의 인스턴스 생성을 막는다. */
    private LocaleIdentifier() {
    }

    /** Returns the canonical tag and extensions after the caller has checked validity. / 호출자가 유효성을 확인한 뒤 정준 태그와 확장 문자열을 반환한다. */
    static String canonicalize(String input) {
        String[] parts = lowerAscii(input).split("-");
        int core = languageEnd(parts, 0, parts.length);
        LocaleBase base = LocaleBase.parse(parts, 0, core).canonical();
        Map<String, String> extensions = new TreeMap<String, String>();
        int next = core;
        while (next < parts.length) { // 사설 사용을 만나기 전까지 확장을 분리해 키 순서로 기록한다.
            String singleton = parts[next++];
            int end = next;
            while (end < parts.length && ("x".equals(singleton) || parts[end].length() != 1)) { // 이 확장에 속한 부분 태그의 끝을 찾는다.
                end++;
            }
            String value;
            if ("u".equals(singleton)) {
                value = canonicalUnicode(parts, next, end);
            } else if ("t".equals(singleton)) {
                value = canonicalTransform(parts, next, end);
            } else {
                value = join(parts, next, end);
            }
            extensions.put(singleton, value);
            next = end;
        }
        StringBuilder result = new StringBuilder(base.tag());
        for (Map.Entry<String, String> extension : extensions.entrySet()) { // 사설 사용은 뒤의 별도 블록에서 마지막에 덧붙인다.
            if (!"x".equals(extension.getKey())) {
                result.append('-').append(extension.getKey()).append('-').append(extension.getValue());
            }
        }
        if (extensions.containsKey("x")) {
            result.append("-x-").append(extensions.get("x"));
        }
        return result.toString();
    }

    /** Changes only the already canonicalized tag's language, script and region. / 정준 태그의 언어, 문자 체계와 지역만 바꾼다. */
    static String likely(String canonical, boolean maximize) {
        String[] parts = lowerAscii(canonical).split("-");
        int core = languageEnd(parts, 0, parts.length);
        LocaleBase base = LocaleBase.parse(parts, 0, core);
        LocaleBase updated = maximize ? base.maximize() : base.minimize();
        return updated.tag() + (core == parts.length ? "" : "-" + join(parts, core, parts.length));
    }

    /** Reads the Unicode extension of a canonical tag and the span to replace when adding options. / 정준 태그의 유니코드 확장과 옵션을 적용할 때 바꿀 범위를 읽는다. */
    static UnicodeKeywords unicodeKeywords(String canonical) {
        return new UnicodeKeywords(canonical);
    }

    /** A canonical tag's Unicode attributes and keywords, editable by the Intl.Locale constructor. / 정준 태그에서 Intl.Locale 생성자가 편집할 수 있는 유니코드 속성과 키워드. */
    static final class UnicodeKeywords {
        /** Keywords in canonical key order. / 정준 키 순서의 키워드. */
        final Map<String, String> values = new TreeMap<String, String>();
        /** Unicode attributes preceding the first keyword. / 첫 키워드 앞에 있는 유니코드 속성. */
        private final List<String> attributes = new ArrayList<String>();
        /** Tag with the Unicode extension removed. / 유니코드 확장을 제거한 태그. */
        private final String withoutUnicode;

        /** Removes only the real Unicode extension, even if private use mentions the letter u. / 사설 확장에 문자 u가 있어도 실제 유니코드 확장만 제거한다. */
        UnicodeKeywords(String tag) {
            String[] parts = tag.split("-");
            int next = 0;
            while (next < parts.length && !"u".equals(parts[next]) && !"x".equals(parts[next])) { // 사설 사용 시작 이후는 탐색하지 않는다.
                next++;
            }
            if (next == parts.length || !"u".equals(parts[next])) {
                withoutUnicode = tag;
                return;
            }
            int start = next++;
            int end = next;
            while (end < parts.length && parts[end].length() > 1) { // 유니코드 확장의 마지막 부분 태그를 찾는다.
                end++;
            }
            withoutUnicode = join(parts, 0, start) + (end == parts.length ? "" : "-" + join(parts, end, parts.length));
            while (next < end && parts[next].length() >= 3) { // 첫 키 전의 속성을 유지한다.
                attributes.add(parts[next++]);
            }
            while (next < end) { // 두 글자 키마다 값 전체를 연결한다.
                String key = parts[next++];
                int from = next;
                while (next < end && parts[next].length() >= 3) { // 다음 키를 만날 때까지 값을 읽는다.
                    next++;
                }
                values.put(key, join(parts, from, next));
            }
        }

        /** Replaces a keyword with its canonical value. / 키워드를 정준 값으로 교체한다. */
        void put(String key, String value) {
            if (value != null) {
                String type = canonicalType(key, lowerAscii(value));
                values.put(key, "true".equals(type) ? "" : type);
            }
        }

        /** Restores the Unicode extension outside private use and canonicalizes the whole tag. / 사설 사용의 앞쪽에 유니코드 확장을 삽입하고 전체 태그를 정규화한다. */
        String tag() {
            if (attributes.isEmpty() && values.isEmpty()) {
                return canonicalize(withoutUnicode);
            }
            StringBuilder result = new StringBuilder("u");
            for (String attribute : attributes) { // 기존 속성을 유지한다.
                append(result, attribute);
            }
            for (Map.Entry<String, String> keyword : values.entrySet()) { // 값이 빈 경우 키만 넣는다.
                append(result, keyword.getKey());
                append(result, keyword.getValue());
            }
            int privateUse = withoutUnicode.indexOf("-x-");
            if (privateUse < 0) {
                return canonicalize(withoutUnicode + "-" + result);
            }
            return canonicalize(withoutUnicode.substring(0, privateUse) + "-" + result + withoutUnicode.substring(privateUse));
        }
    }

    /** Orders attributes and Unicode keywords, keeps their first occurrence and applies aliases. / 속성과 유니코드 키워드를 정렬하고 첫 등장과 별칭을 적용한다. */
    private static String canonicalUnicode(String[] parts, int start, int end) {
        Set<String> attributes = new TreeSet<String>();
        int next = start;
        while (next < end && parts[next].length() >= 3) { // 처음 키에 앞선 속성은 중복 제거한다.
            attributes.add(parts[next++]);
        }
        Map<String, String> keywords = new TreeMap<String, String>();
        while (next < end) { // 같은 키를 두 번 적으면 처음에 적은 값을 유지한다.
            String key = canonicalKey(parts[next++]);
            int valueStart = next;
            while (next < end && parts[next].length() >= 3) { // 다음 키 전까지 하나의 값을 읽는다.
                next++;
            }
            if (!keywords.containsKey(key)) {
                String value = canonicalType(key, join(parts, valueStart, next));
                keywords.put(key, "true".equals(value) ? "" : value);
            }
        }
        StringBuilder extension = new StringBuilder();
        for (String attribute : attributes) { // 속성을 키워드보다 먼저 출력한다.
            append(extension, attribute);
        }
        for (Map.Entry<String, String> keyword : keywords.entrySet()) { // 부울 true의 빈 값은 키만 출력한다.
            append(extension, keyword.getKey());
            append(extension, keyword.getValue());
        }
        return extension.toString();
    }

    /** Orders transform fields and canonicalizes the optional source language. / 변환 필드를 정렬하고 선택 원본 언어를 정규화한다. */
    private static String canonicalTransform(String[] parts, int start, int end) {
        int next = isTransformKey(parts[start]) ? start : languageEnd(parts, start, end);
        StringBuilder extension = new StringBuilder();
        if (next != start) {
            append(extension, lowerAscii(LocaleBase.parse(parts, start, next).canonical().tag()));
        }
        List<String> fields = new ArrayList<String>();
        while (next < end) { // 변환 키의 값은 true라도 반드시 남겨야 한다.
            String key = canonicalKey(parts[next++]);
            int valueStart = next;
            while (next < end && parts[next].length() >= 3) { // 다음 키 또는 변환 확장의 끝까지 읽는다.
                next++;
            }
            fields.add(key + "-" + canonicalType(key, join(parts, valueStart, next)));
        }
        Collections.sort(fields);
        for (String field : fields) { // 변환 확장에서는 중복 키를 그대로 출력한다.
            append(extension, field);
        }
        return extension.toString();
    }

    /** Replaces a standardized extension key alias if the data contains one. / 표에 있는 확장 키 별칭을 대체한다. */
    private static String canonicalKey(String key) {
        String replacement = CldrLocaleData.table("extensionKey").get(key);
        return replacement == null ? key : replacement;
    }

    /** Applies CLDR extension value and subdivision aliases. / CLDR 확장 값 및 하위 행정 구역 별칭을 적용한다. */
    private static String canonicalType(String key, String value) {
        String alias = CldrLocaleData.table("extensionType").get(key + ":" + value);
        if (alias != null) {
            value = lowerAscii(alias);
        }
        if ("rg".equals(key) || "sd".equals(key)) {
            String subdivision = CldrLocaleData.table("subdivisionAlias").get(value);
            if (subdivision != null) {
                String first = lowerAscii(subdivision.split(" ")[0]);
                return isRegion(first) ? first + "zzzz" : first;
            }
        }
        return value;
    }

    /** Joins a span of subtags. / 여러 부분 태그를 연결한다. */
    private static String join(String[] parts, int start, int end) {
        StringBuilder value = new StringBuilder();
        for (int i = start; i < end; i++) { // 빈 범위는 빈 값으로 표현한다.
            append(value, parts[i]);
        }
        return value.toString();
    }

    /** Appends a nonempty hyphen-delimited component. / 비어 있지 않은 요소를 하이픈으로 연결한다. */
    private static void append(StringBuilder value, String part) {
        if (part.length() != 0) {
            if (value.length() != 0) {
                value.append('-');
            }
            value.append(part);
        }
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
    static int languageEnd(String[] parts, int start, int limit) {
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
    static boolean isRegion(String part) {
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
    static String lowerAscii(String text) {
        char[] chars = text.toCharArray();
        for (int i = 0; i < chars.length; i++) { // ASCII 대문자만 같은 위치의 소문자로 바꾼다.
            if (chars[i] >= 'A' && chars[i] <= 'Z') {
                chars[i] = (char) (chars[i] + ('a' - 'A'));
            }
        }
        return new String(chars);
    }
}
