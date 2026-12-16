package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.js.BuiltinInstaller;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsSymbol;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;
import org.duckdns.hjow.swingwebpanel.js.text.TextTransform;

/** Installs the realm's internationalization namespace and language tag operations. / 렐름의 국제화 이름 공간과 언어 태그 연산을 설치한다. */
public final class IntlInstaller implements BuiltinInstaller {
    /** Intl namespace with its per-realm private legacy-construction symbol. / 렐름별 레거시 생성 기호를 가진 Intl 이름 공간. */
    private static final class Namespace extends JsObject {
        /** Own key shared by legacy Intl constructors in this realm. / 이 렐름의 레거시 Intl 생성자가 공유하는 자체 키. */
        final JsSymbol fallback = new JsSymbol("IntlLegacyConstructedSymbol");

        /** Creates the Intl namespace with the ordinary Object prototype. / 일반 Object 프로토타입으로 Intl 이름 공간을 생성한다. */
        Namespace(JsObject prototype) {
            super(prototype);
        }
    }

    /** Creates the installer for StandardBuiltins. / StandardBuiltins가 사용할 설치기를 만든다. */
    public IntlInstaller() {
    }

    /** Creates Intl and installs its verified locale operations. / Intl을 만들고 검증한 로케일 연산을 설치한다. */
    public void install(JsRealm realm) {
        JsObject intl = new Namespace(realm.getObjectPrototype());
        intl.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl"), false, false, true);
        realm.getGlobalObject().defineBuiltin("Intl", intl);
        realm.setIntrinsic("%Intl%", intl);
        realm.method(intl, "getCanonicalLocales", 1, new NativeFunction.Call() {
            /** Returns a fresh array of canonical locale tags. / 정준 로케일 태그를 새 배열에 담아 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Set<String> tags = canonicalList(r, Js.arg(args, 0));
                JsValue[] values = new JsValue[tags.size()];
                int index = 0;
                for (String tag : tags) { // 언어 우선순위 목록의 첫 등장 순서를 유지한다.
                    values[index++] = Js.str(tag);
                }
                return r.newArray(values);
            }
        });
        realm.method(intl, "supportedValuesOf", 1, new NativeFunction.Call() {
            /** Returns the sorted canonical values of the requested Intl key. / 요청한 Intl 키의 정렬된 정준 값을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return IntlValues.supported(r, Ops.toString(Js.arg(args, 0)));
            }
        });
        LocaleBuiltins.install(realm, intl);
        ListFormatBuiltins.install(realm, intl);
        PluralRulesBuiltins.install(realm, intl);
        RelativeTimeFormatBuiltins.install(realm, intl);
        CollatorBuiltins.install(realm, intl);
        SegmenterBuiltins.install(realm, intl);
        NumberFormatBuiltins.install(realm, intl);
        DisplayNamesBuiltins.install(realm, intl);
        DateTimeFormatBuiltins.install(realm, intl);
        DurationFormatBuiltins.install(realm, intl);
    }

    /** Compares strings using the locale and collation options of String.prototype.localeCompare. / String.prototype.localeCompare의 옵션으로 문자열을 비교한다. */
    public static int compareStrings(JsRealm realm, String left, String right, JsValue locales, JsValue options) {
        return CollatorBuiltins.compare(realm, left, right, locales, options);
    }

    /** Applies Unicode case mappings for the first canonical request or the default locale. / 첫 정준 요청이나 기본 로케일에 맞는 유니코드 대소문자 변환을 적용한다. */
    public static String localeCase(JsRealm realm, String text, JsValue locales, boolean upper) {
        Set<String> requested = canonicalList(realm, locales);
        String locale = requested.isEmpty() ? Locale.getDefault().getLanguage() : requested.iterator().next();
        int separator = locale.indexOf('-');
        return TextTransform.localeCase(text, separator < 0 ? locale : locale.substring(0, separator), upper);
    }

    /** Formats an unboxed Number or BigInt with the prototype method's locale arguments. / 원시 Number 또는 BigInt에 프로토타입 메서드의 로케일 인수를 적용한다. */
    public static JsValue formatNumber(JsRealm realm, JsValue number, JsValue locales, JsValue options) {
        return NumberFormatBuiltins.format(realm, number, locales, options);
    }

    /** Formats a Date receiver with method-specific default date and time fields. / 메서드에 맞는 기본 날짜·시간 필드로 Date 수신자를 표시한다. */
    public static JsValue formatDate(JsRealm realm, double millis, JsValue locales, JsValue options, boolean date, boolean time) {
        return DateTimeFormatBuiltins.formatDate(realm, millis, locales, options, date, time);
    }

    /** Returns the shared fallback symbol used by legacy Intl constructors. / 레거시 Intl 생성자가 공유하는 대체 기호를 반환한다. */
    static JsSymbol fallbackSymbol(JsRealm realm) {
        return ((Namespace) realm.getIntrinsic("%Intl%")).fallback;
    }

    /** Reads a tag from a String or an initialized Locale or converts another Object to String. / 문자열이나 초기화된 Locale에서 태그를 읽거나 다른 객체를 문자열로 바꾼다. */
    static String tagValue(JsValue value) {
        if (value instanceof LocaleBuiltins.LocaleObject) {
            return ((LocaleBuiltins.LocaleObject) value).tag;
        }
        if (!(value instanceof JsString) && !(value instanceof JsObject)) {
            throw JsException.typeError("A locale identifier must be a string or an object");
        }
        return Ops.toString(value);
    }

    /** Performs CanonicalizeLocaleList with observable array-like property access. / 유사 배열의 관찰 가능한 프로퍼티 접근과 함께 CanonicalizeLocaleList를 수행한다. */
    static Set<String> canonicalList(JsRealm realm, JsValue value) {
        Set<String> list = new LinkedHashSet<String>();
        if (value.isUndefined()) {
            return list;
        }
        if (value instanceof JsString || value instanceof LocaleBuiltins.LocaleObject) {
            list.add(canonical(tagValue(value)));
            return list;
        }
        JsObject items = Ops.toObject(realm, value);
        long length = (long) Ops.lengthOf(items);
        for (long index = 0; index < length; index++) { // 존재 확인 뒤에 값을 읽고 매우 큰 목록도 실행 한도를 적용한다.
            realm.getLimits().tick();
            String name = Long.toString(index);
            if (items.hasProperty(name)) {
                list.add(canonical(tagValue(items.get(name))));
            }
        }
        return list;
    }

    /** Validates locale syntax and returns the canonical locale ID. / 로케일 문법을 검사하고 정준 로케일 ID를 반환한다. */
    static String canonical(String tag) {
        if (!LocaleIdentifier.isWellFormed(tag)) {
            throw JsException.rangeError("Invalid locale identifier: " + tag);
        }
        return LocaleIdentifier.canonicalize(tag);
    }
}
