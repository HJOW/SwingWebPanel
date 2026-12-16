package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.text.Collator;
import java.util.Locale;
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
import org.duckdns.hjow.swingwebpanel.js.text.TextRangeException;
import org.duckdns.hjow.swingwebpanel.js.text.TextTransform;

/** Implements the Intl.Collator constructor, bound comparator and locale selection. / Intl.Collator 생성자, 바인딩 비교 함수, 로케일 선택을 구현한다. */
final class CollatorBuiltins {
    /** Intrinsic name of the ordinary instance prototype. / 일반 인스턴스 프로토타입의 내재 이름. */
    private static final String PROTOTYPE = "%Intl.Collator.prototype%";
    /** Phonebook tailoring supported by the German collator. / 독일어 비교기가 지원하는 전화번호부식 정렬. */
    static final String PHONEBOOK = "phonebk";

    /** Prevents instantiation of the installer. / 설치기의 인스턴스 생성을 막는다. */
    private CollatorBuiltins() {
    }

    /** Installs the constructor, supported locale filtering and prototype methods. / 생성자, 지원 로케일 필터 및 프로토타입 메서드를 설치한다. */
    static void install(JsRealm realm, JsObject intl) {
        JsObject prototype = realm.newObject();
        realm.setIntrinsic(PROTOTYPE, prototype);
        NativeFunction constructor = new NativeFunction(realm, "Collator", 0, new NativeFunction.Call() {
            /** Callable factory using the built-in prototype. / 내장 프로토타입을 쓰는 직접 호출 팩토리. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return create(r, r.getIntrinsic(PROTOTYPE), Js.arg(args, 0), Js.arg(args, 1));
            }
        }, new NativeFunction.Construct() {
            /** Creates initialized slots using the requested constructor prototype. / 요청한 생성자 프로토타입을 사용하여 초기화 슬롯을 만든다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                return create(r, Ops.getIntrinsicPrototypeFromConstructor(r, newTarget, PROTOTYPE), Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        constructor.defineData("prototype", prototype, false, false, false);
        prototype.defineBuiltin("constructor", constructor);
        prototype.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl.Collator"), false, false, true);
        intl.defineBuiltin("Collator", constructor);
        realm.setIntrinsic("%Intl.Collator%", constructor);
        realm.method(constructor, "supportedLocalesOf", 1, new NativeFunction.Call() {
            /** Filters canonical locale IDs using the selected matcher. / 선택한 비교 방식으로 정준 로케일 ID를 걸러낸다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return IntlServiceLocales.supported(r, Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        prototype.defineAccessor("compare", realm.newFunction("get compare", 0, new NativeFunction.Call() {
            /** Returns the cached bound compare function. / 보관한 바인딩 비교 함수를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).bound(r);
            }
        }), null, false, true);
        realm.method(prototype, "resolvedOptions", 0, new NativeFunction.Call() {
            /** Returns a fresh object containing the actual options. / 실제 옵션을 담은 새 객체를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).resolved(r);
            }
        });
    }

    /** Compares operands already coerced by String.prototype.localeCompare. / String.prototype.localeCompare에서 변환을 끝낸 피연산자를 비교한다. */
    static int compare(JsRealm realm, String left, String right, JsValue locales, JsValue options) {
        return create(realm, realm.getIntrinsic(PROTOTYPE), locales, options).compare(left, right);
    }

    /** Performs common locale and comparison option resolution. / 공통 로케일과 비교 옵션을 결정한다. */
    private static Selector create(JsRealm realm, JsObject prototype, JsValue locales, JsValue input) {
        Set<String> requested = IntlInstaller.canonicalList(realm, locales);
        JsObject options = input.isUndefined() ? new JsObject(null) : Ops.toObject(realm, input);
        String usage = IntlServiceLocales.option(options, "usage", "sort|search", "sort");
        String matching = IntlServiceLocales.option(options, "localeMatcher", "lookup|best fit", "best fit");
        IntlServiceLocales.Match match = IntlServiceLocales.resolveWithTag(requested, matching);
        Map<String, String> extensions = LocaleIdentifier.unicodeKeywords(match.requested == null ? match.locale : match.requested).values;
        JsValue collationOption = options.get("collation");
        String collation = specialization(match.locale, usage, extensions.get("co"));
        if (!collationOption.isUndefined()) {
            String choice = Ops.toString(collationOption);
            if (!choice.matches("[A-Za-z0-9]{3,8}(?:-[A-Za-z0-9]{3,8})*")) {
                throw JsException.rangeError("Invalid Intl collation: " + choice);
            }
            String supported = specialization(match.locale, usage, choice);
            if (supported != null) {
                collation = supported;
            }
        }
        JsValue numericOption = options.get("numeric");
        String kn = extensions.get("kn");
        boolean numeric = numericOption.isUndefined() ? "".equals(kn) || "true".equals(kn) : Ops.toBoolean(numericOption);
        String first = extensions.get("kf");
        if (!"lower".equals(first) && !"upper".equals(first)) {
            first = "false";
        }
        first = IntlServiceLocales.option(options, "caseFirst", "lower|upper|false", first);
        String sensitivity = IntlServiceLocales.option(options, "sensitivity", "base|accent|case|variant", "variant");
        JsValue punctuation = options.get("ignorePunctuation");
        LocaleIdentifier.UnicodeKeywords retained = LocaleIdentifier.unicodeKeywords(match.locale);
        if (collation != null && collation.equals(extensions.get("co"))) {
            retained.put("co", collation);
        }
        if (kn != null && (numeric ? "".equals(kn) || "true".equals(kn) : "false".equals(kn))) {
            retained.put("kn", Boolean.toString(numeric));
        }
        if (first.equals(extensions.get("kf"))) {
            retained.put("kf", first);
        }
        return new Selector(prototype, retained.tag(), javaLocale(match.locale), usage, collation, numeric, first, sensitivity,
                punctuation.isUndefined() ? match.locale.startsWith("th") : Ops.toBoolean(punctuation));
    }

    /** Determines whether this implementation offers the requested tailoring. / 요청한 정렬 맞춤화가 현재 구현에 있는지 확인한다. */
    private static String specialization(String locale, String usage, String value) {
        if (value != null && "sort".equals(usage) && PHONEBOOK.equals(LocaleIdentifier.lowerAscii(value))
                && (locale.equals("de") || locale.startsWith("de-"))) {
            return PHONEBOOK;
        }
        return null;
    }

    /** Builds the compatible Java locale from resolved language and explicit or likely region. / 결정한 언어와 명시·예상 지역으로 호환 Java 로케일을 만든다. */
    private static Locale javaLocale(String locale) {
        String base = LocaleIdentifier.lowerAscii(LocaleIdentifier.likely(locale, true));
        String[] parts = base.split("-");
        LocaleBase localeBase = LocaleBase.parse(parts, 0, LocaleIdentifier.languageEnd(parts, 0, parts.length));
        return new Locale(localeBase.language, localeBase.region.toUpperCase(Locale.US));
    }

    /** Reads the initialized comparator from a prototype method receiver. / 프로토타입 메서드 수신자에서 초기화된 비교기를 읽는다. */
    private static Selector require(JsValue receiver) {
        if (!(receiver instanceof Selector)) {
            throw JsException.typeError("Intl.Collator method called on an incompatible receiver");
        }
        return (Selector) receiver;
    }

    /** A locale-sensitive comparator and its resolved slots. / 로케일 비교기와 그 결정 슬롯. */
    private static final class Selector extends JsObject {
        /** Effective locale with supported requested extensions. / 지원하는 요청 확장을 포함한 적용 로케일. */
        private final String locale;
        /** Sort or search use. / 정렬 또는 검색 목적. */
        private final String usage;
        /** Collation tailoring or default. / 맞춤 정렬 방식 또는 기본값. */
        private final String collation;
        /** Whether digit runs compare by value. / 숫자 열을 숫자값으로 비교하는지 여부. */
        private final boolean numeric;
        /** Requested upper or lower case precedence. / 요청한 대문자 또는 소문자 우선순위. */
        private final String first;
        /** Selected base, accent, case or variant sensitivity. / 선택한 기본·악센트·대소문자·변형 민감도. */
        private final String sensitivity;
        /** Whether punctuation is omitted during collation. / 정렬에서 구두점을 생략하는지 여부. */
        private final boolean punctuation;
        /** Base level comparator from the JRE locale. / JRE 로케일의 기본 강도 비교기. */
        private final Collator primary;
        /** Accent level comparator from the JRE locale. / JRE 로케일의 악센트 강도 비교기. */
        private final Collator secondary;
        /** Variant level comparator from the JRE locale. / JRE 로케일의 변형 강도 비교기. */
        private final Collator tertiary;
        /** Cached anonymous JS compare function. / 저장한 익명 JS 비교 함수. */
        private JsValue compareFunction;

        /** Captures comparison settings and independent JRE comparison levels. / 비교 설정과 독립적인 JRE 비교 강도를 저장한다. */
        Selector(JsObject prototype, String locale, Locale host, String usage, String collation, boolean numeric,
                String first, String sensitivity, boolean punctuation) {
            super(prototype);
            this.locale = locale;
            this.usage = usage;
            this.collation = collation == null ? "default" : collation;
            this.numeric = numeric;
            this.first = first;
            this.sensitivity = sensitivity;
            this.punctuation = punctuation;
            primary = Collator.getInstance(host);
            primary.setDecomposition(Collator.CANONICAL_DECOMPOSITION);
            primary.setStrength(Collator.PRIMARY);
            secondary = (Collator) primary.clone();
            secondary.setStrength(Collator.SECONDARY);
            tertiary = (Collator) primary.clone();
            tertiary.setStrength(Collator.TERTIARY);
        }

        /** Returns an anonymous comparison function bound to this selector. / 이 선택기에 바인딩된 익명 비교 함수를 반환한다. */
        JsValue bound(JsRealm realm) {
            if (compareFunction == null) {
                compareFunction = realm.newFunction("", 2, new NativeFunction.Call() {
                    /** Coerces strings in left-to-right order and ignores its call receiver. / 왼쪽부터 문자열로 변환하고 호출 수신자를 무시한다. */
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        String a = Ops.toString(Js.arg(args, 0));
                        String b = Ops.toString(Js.arg(args, 1));
                        return Js.num(compare(a, b));
                    }
                });
            }
            return compareFunction;
        }

        /** Returns initialized slots in an ordinary JS object. / 초기화된 슬롯을 일반 JS 객체에 담아 반환한다. */
        JsObject resolved(JsRealm realm) {
            JsObject value = realm.newObject();
            value.defineData("locale", Js.str(locale), true, true, true);
            value.defineData("usage", Js.str(usage), true, true, true);
            value.defineData("sensitivity", Js.str(sensitivity), true, true, true);
            value.defineData("ignorePunctuation", Js.bool(punctuation), true, true, true);
            value.defineData("collation", Js.str(collation), true, true, true);
            value.defineData("numeric", Js.bool(numeric), true, true, true);
            value.defineData("caseFirst", Js.str(first), true, true, true);
            return value;
        }

        /** Compares two strings using the selected levels and numeric settings. / 선택한 강도와 숫자 설정을 적용해 두 문자열을 비교한다. */
        int compare(String firstText, String secondText) {
            String a = prepare(firstText);
            String b = prepare(secondText);
            int order = compareAt(primary, a, b);
            if (order != 0 || "base".equals(sensitivity)) {
                return Integer.signum(order);
            }
            if (!"case".equals(sensitivity)) {
                order = compareAt(secondary, a, b);
                if (order != 0 || "accent".equals(sensitivity)) {
                    return Integer.signum(order);
                }
            }
            if (!"false".equals(first) || "case".equals(sensitivity)) {
                order = compareCase(a, b, "upper".equals(first));
                if (order != 0 || "case".equals(sensitivity)) {
                    return order;
                }
            }
            return Integer.signum(compareAt(tertiary, a, b));
        }

        /** Normalizes canonical equivalents, applies phonebook tailoring and optionally removes punctuation. / 정준 동치, 전화번호부 맞춤화 및 선택 구두점 제거를 적용한다. */
        private String prepare(String text) {
            String value;
            try {
                value = TextTransform.normalize(text, null);
            } catch (TextRangeException e) {
                throw JsException.rangeError(e.getMessage());
            }
            if ("phonebk".equals(collation) || "search".equals(usage) && (locale.equals("de") || locale.startsWith("de-"))) {
                // 독일어 검색은 움라우트를 모음 두 개와 같은 기본 비교 계열에 둔다.
                value = value.replace("ä", "aë").replace("ö", "oë").replace("ü", "uë")
                        .replace("Ä", "Aë").replace("Ö", "Oë").replace("Ü", "Uë");
            }
            if (!punctuation) {
                return value;
            }
            StringBuilder result = new StringBuilder(value.length());
            for (int i = 0; i < value.length();) { // UTF-16 대리 쌍을 유지하며 구두점과 공백만 제외한다.
                int cp = value.codePointAt(i);
                i += Character.charCount(cp);
                int kind = Character.getType(cp);
                if (!Character.isSpaceChar(cp) && !Character.isWhitespace(cp)
                        && (kind < Character.DASH_PUNCTUATION || kind > Character.OTHER_PUNCTUATION)
                        && kind != Character.INITIAL_QUOTE_PUNCTUATION && kind != Character.FINAL_QUOTE_PUNCTUATION) {
                    result.appendCodePoint(cp);
                }
            }
            return result.toString();
        }

        /** Compares one collation level, replacing equal-position digit runs with exact numeric comparison. / 정렬 강도 하나를 비교하고 대응 숫자 열은 정확한 숫자값으로 비교한다. */
        private int compareAt(Collator level, String a, String b) {
            if (!numeric) {
                return level.compare(a, b);
            }
            int x = 0;
            int y = 0;
            while (x < a.length() && y < b.length()) { // 텍스트와 한 자리 이상 이어지는 숫자 열을 교대로 비교한다.
                int nextX = digitStart(a, x);
                int nextY = digitStart(b, y);
                int prefix = level.compare(a.substring(x, nextX), b.substring(y, nextY));
                if (prefix != 0) {
                    return prefix;
                }
                int endX = digitEnd(a, nextX);
                int endY = digitEnd(b, nextY);
                if (nextX == endX || nextY == endY) {
                    return nextX == endX ? nextY == endY ? 0 : -1 : 1;
                }
                String numberA = digits(a, nextX, endX);
                String numberB = digits(b, nextY, endY);
                int order = numberA.length() == numberB.length() ? numberA.compareTo(numberB) : numberA.length() - numberB.length();
                if (order != 0) {
                    return order;
                }
                x = endX;
                y = endY;
            }
            return level.compare(a.substring(x), b.substring(y));
        }
    }

    /** Finds the first decimal digit at or after the given offset. / 주어진 오프셋에서 첫 십진 숫자를 찾는다. */
    private static int digitStart(String text, int offset) {
        while (offset < text.length() && Character.digit(text.codePointAt(offset), 10) < 0) { // 숫자로 시작하는 다음 군집을 찾는다.
            offset += Character.charCount(text.codePointAt(offset));
        }
        return offset;
    }

    /** Finds the end of the consecutive decimal digit run. / 이어지는 십진 숫자 열의 끝을 찾는다. */
    private static int digitEnd(String text, int offset) {
        while (offset < text.length() && Character.digit(text.codePointAt(offset), 10) >= 0) { // 숫자 열의 보충 문자도 한 숫자로 센다.
            offset += Character.charCount(text.codePointAt(offset));
        }
        return offset;
    }

    /** Normalizes a numeric segment to ASCII without insignificant leading zeros. / 숫자 구간을 선행 0 없는 ASCII로 정규화한다. */
    private static String digits(String text, int from, int to) {
        StringBuilder digits = new StringBuilder();
        for (int i = from; i < to;) { // 유니코드 숫자를 정수 비교용 ASCII 숫자에 대응시킨다.
            int cp = text.codePointAt(i);
            int digit = Character.digit(cp, 10);
            if (digit != 0 || digits.length() != 0) {
                digits.append((char) ('0' + digit));
            }
            i += Character.charCount(cp);
        }
        return digits.toString();
    }

    /** Orders case differences left to right while ignoring uncased characters. / 대소문자 구분이 없는 문자를 건너뛰고 왼쪽부터 대소문자 순서를 비교한다. */
    private static int compareCase(String first, String second, boolean upperFirst) {
        int a = 0;
        int b = 0;
        while ((a = cased(first, a)) < first.length() && (b = cased(second, b)) < second.length()) { // 대소문자가 있는 글자끼리 대응시킨다.
            int x = first.codePointAt(a);
            int y = second.codePointAt(b);
            boolean upperX = Character.isUpperCase(x) || Character.isTitleCase(x);
            boolean upperY = Character.isUpperCase(y) || Character.isTitleCase(y);
            if (upperX != upperY) {
                return upperX == upperFirst ? -1 : 1;
            }
            a += Character.charCount(x);
            b += Character.charCount(y);
        }
        return 0;
    }

    /** Finds the next character whose case participates in a case tie break. / 대소문자 동순위 판정에 참여하는 다음 글자를 찾는다. */
    private static int cased(String text, int offset) {
        while (offset < text.length()) { // 대문자와 소문자에 도달하기 전의 숫자·기호를 건너뛴다.
            int cp = text.codePointAt(offset);
            if (Character.isLowerCase(cp) || Character.isUpperCase(cp) || Character.isTitleCase(cp)) {
                return offset;
            }
            offset += Character.charCount(cp);
        }
        return offset;
    }
}
