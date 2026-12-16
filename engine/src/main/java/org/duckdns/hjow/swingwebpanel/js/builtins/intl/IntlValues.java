package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;

/** Supplies the canonical identifiers supported by the installed Intl services. / 설치된 Intl 서비스가 지원하는 정준 식별자를 제공한다. */
final class IntlValues {
    /** Holds supplementary lists built only when their values are queried. / 값을 조회할 때만 만드는 보충 목록 보관 클래스. */
    private static final class Values {
        /** Currency codes with CLDR display names. / CLDR 표시 이름이 있는 통화 코드. */
        static final Set<String> CURRENCIES = Collections.unmodifiableSet(currencies());
        /** Canonical time zone identifiers with usable rules. / 사용 가능한 규칙을 가진 정준 시간대 식별자. */
        static final Set<String> ZONES = Collections.unmodifiableSet(zones());

        /** Prevents construction of the data holder. / 자료 보관 객체의 인스턴스 생성을 막는다. */
        private Values() {
        }
    }

    /** Prevents construction of the list provider. / 목록 제공 객체의 인스턴스 생성을 막는다. */
    private IntlValues() {
    }

    /** Builds a fresh sorted array of supported values for a recognized key. / 인식한 키의 지원 값으로 정렬된 새 배열을 만든다. */
    static JsValue supported(JsRealm realm, String key) {
        List<JsValue> result = new ArrayList<JsValue>();
        for (String value : select(key)) { // 내부 목록을 복사해 호출자에게 변경 가능한 새 배열을 반환한다.
            result.add(Js.str(value));
        }
        return realm.newArray(result);
    }

    /** Selects canonical identifiers in code-unit order. / 정준 식별자를 코드 단위 순서로 고른다. */
    private static Iterable<String> select(String key) {
        if ("calendar".equals(key)) {
            return Arrays.asList(IntlCalendars.AVAILABLE);
        }
        if ("collation".equals(key)) {
            return Arrays.asList(CollatorBuiltins.PHONEBOOK);
        }
        if ("currency".equals(key)) {
            return Values.CURRENCIES;
        }
        if ("numberingSystem".equals(key)) {
            return new TreeSet<String>(CldrLocaleData.table("digits").keySet());
        }
        if ("timeZone".equals(key)) {
            return Values.ZONES;
        }
        if ("unit".equals(key)) {
            return new TreeSet<String>(Arrays.asList(NumberStyle.UNITS.split("\\|")));
        }
        throw JsException.rangeError("Unknown Intl supported value key: " + key);
    }

    /** Collects currency codes for which the engine supplies localized labels. / 엔진이 지역화 이름을 제공하는 통화 코드를 모은다. */
    private static Set<String> currencies() {
        Set<String> result = new TreeSet<String>();
        for (String key : CldrLocaleData.table("numberCurrencyName").keySet()) { // 표준 통화명 행에서 ISO 세 글자 코드를 읽는다.
            int start = key.indexOf(':') + 1;
            if (key.endsWith(":default") && key.indexOf(':', start) - start == 3) {
                result.add(key.substring(start, start + 3).toUpperCase(Locale.US));
            }
        }
        return result;
    }

    /** Collects primary names for which DateTimeFormat can resolve a rule set. / DateTimeFormat에서 규칙을 구할 수 있는 대표 이름을 모은다. */
    private static Set<String> zones() {
        Set<String> result = new TreeSet<String>();
        for (String id : CldrLocaleData.table("dateZoneAlias").values()) { // 별칭이 가리키는 대표 이름만 한 번씩 모은다.
            if (IntlTimeZone.available(id)) {
                result.add(id);
            }
        }
        return result;
    }
}
