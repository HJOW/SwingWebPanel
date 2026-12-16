package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/** Resolves the common locale inputs of the bundled internationalization services. / 번들 국제화 서비스의 공통 로케일 입력을 해석한다. */
final class IntlServiceLocales {
    /** Prevents instances of the common locale resolver. / 공통 로케일 해석기의 인스턴스 생성을 막는다. */
    private IntlServiceLocales() {
    }

    /** Accepts an options object or creates an empty dictionary for undefined. / 옵션 객체를 받으며 undefined이면 빈 사전을 만든다. */
    static JsObject options(JsValue value) {
        if (value.isUndefined()) {
            return new JsObject(null);
        }
        if (!(value instanceof JsObject)) {
            throw JsException.typeError("Intl options must be an object");
        }
        return (JsObject) value;
    }

    /** Reads a case-sensitive enumerated string or supplies its specified default. / 대소문자를 구분하는 문자열 열거 값 또는 명세 기본값을 읽는다. */
    static String option(JsObject options, String name, String choices, String fallback) {
        JsValue value = options.get(name);
        String result = value.isUndefined() ? fallback : Ops.toString(value);
        if (!result.matches(choices)) {
            throw JsException.rangeError("Invalid Intl option " + name + ": " + result);
        }
        return result;
    }

    /** Resolves the first available locale or the operating locale's default. / 사용 가능한 첫 로케일 또는 실행 환경의 기본 로케일을 결정한다. */
    static String resolve(Set<String> requested, String matcher) {
        return resolveWithTag(requested, matcher).locale;
    }

    /** Resolves the data locale and retains the matching originally requested tag. / 자료 로케일을 결정하고 일치한 원래 요청 태그를 보존한다. */
    static Match resolveWithTag(Set<String> requested, String matcher) {
        boolean bestFit = "best fit".equals(matcher);
        for (String tag : requested) { // 호출자가 나열한 우선순위 순서로 로케일을 조회한다.
            String match = match(tag, bestFit);
            if (match != null) {
                return new Match(match, tag);
            }
        }
        Locale host = Locale.getDefault();
        String tag = host.getLanguage() + (host.getCountry().length() == 0 ? "" : "-" + host.getCountry());
        String match = LocaleIdentifier.isWellFormed(tag) ? match(IntlInstaller.canonical(tag), true) : null;
        return new Match(match == null ? "en" : match, null);
    }

    /** Resolved data locale with the original match, if any. / 결정된 자료 로케일과 일치한 원래 태그. */
    static final class Match {
        /** Data locale without Unicode keyword extensions. / 유니코드 키워드 확장을 제외한 자료 로케일. */
        final String locale;
        /** First matching requested locale, or null for the default. / 처음 일치한 요청 로케일. 기본값이면 null. */
        final String requested;

        /** Stores both parts of resolved locale selection. / 로케일 선택 결과 두 값을 보관한다. */
        Match(String locale, String requested) {
            this.locale = locale;
            this.requested = requested;
        }
    }

    /** Returns the requested canonical tags supported by the selected matcher. / 선택한 조회 방식이 지원하는 요청 정준 태그를 돌려준다. */
    static JsValue supported(JsRealm realm, JsValue locales, JsValue options) {
        Set<String> requested = IntlInstaller.canonicalList(realm, locales);
        JsObject dictionary = options.isUndefined() ? new JsObject(null) : Ops.toObject(realm, options);
        boolean bestFit = "best fit".equals(option(dictionary, "localeMatcher", "lookup|best fit", "best fit"));
        List<JsValue> result = new ArrayList<JsValue>();
        for (String tag : requested) { // 선택된 언어만 원래 요청의 정준 태그 순서로 반환한다.
            if (match(tag, bestFit) != null) {
                result.add(Js.str(tag));
            }
        }
        return realm.newArray(result);
    }

    /** Checks locale availability with prefix and optionally likely-script matching. / 접두어 및 선택한 likely 문자 체계 일치로 로케일 가용성을 검사한다. */
    private static String match(String tag, boolean bestFit) {
        String base = base(tag);
        String direct = CldrLocaleData.table("locale").get(base);
        if (direct != null) {
            return IntlInstaller.canonical(direct);
        }
        if (bestFit) {
            String likely = base(LocaleIdentifier.likely(tag, true));
            String suggested = CldrLocaleData.table("locale").get(likely);
            if (suggested != null && !base.equals("und")) {
                return IntlInstaller.canonical(suggested);
            }
        }
        int last;
        // 사용 가능한 가장 가까운 상위 태그까지 오른쪽의 부분 태그를 제거한다.
        while ((last = base.lastIndexOf('-')) >= 0) {
            base = base.substring(0, last);
            String longer = CldrLocaleData.table("locale").get(base);
            if (longer != null) {
                return IntlInstaller.canonical(longer);
            }
        }
        return null;
    }

    /** Extracts the normalized language ID without extensions for data lookup. / 자료 조회용으로 확장을 제외한 정규화 언어 ID를 추출한다. */
    private static String base(String tag) {
        String[] parts = LocaleIdentifier.lowerAscii(tag).split("-");
        return LocaleIdentifier.lowerAscii(LocaleBase.parse(parts, 0, LocaleIdentifier.languageEnd(parts, 0, parts.length)).tag());
    }
}
