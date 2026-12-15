package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;

/** Implements the locale information operations from CLDR preference data. / CLDR 선호도 자료를 사용해 로케일 정보 연산을 구현한다. */
final class LocaleInfo {
    /** Matches the region prefix of a Unicode subdivision identifier. / 유니코드 하위 지역 식별자의 지역 접두어에 일치한다. */
    private static final Pattern SUBDIVISION = Pattern.compile("([a-z]{2}|[0-9]{3})[a-z0-9]{1,4}");
    /** ISO weekday names in numerical order. / 숫자 순서에 따른 ISO 요일 이름. */
    private static final String[] DAYS = {"mon", "tue", "wed", "thu", "fri", "sat", "sun"};

    /** Prevents construction of the locale data utility. / 로케일 자료 도우미의 인스턴스 생성을 막는다. */
    private LocaleInfo() {
    }

    /** Returns the locale information value for the requested method. / 요청한 메서드의 로케일 정보 값을 반환한다. */
    static JsValue get(JsRealm realm, LocaleBuiltins.LocaleObject locale, String method) {
        if ("getCalendars".equals(method)) {
            String value = keyword(locale, "ca");
            if (value == null) {
                Set<String> calendars = new LinkedHashSet<String>();
                for (String item : regionValue(locale, "calendars", "gregory").split(" ")) { // 달력 별칭을 표준 ID로 바꾸고 선호 순서를 보존한다.
                    calendars.add(alias("ca", item));
                }
                return array(realm, calendars.toArray(new String[calendars.size()]));
            }
            return array(realm, new String[] {value});
        }
        if ("getCollations".equals(method)) {
            String value = keyword(locale, "co");
            return array(realm, value == null ? collations(locale) : new String[] {value});
        }
        if ("getHourCycles".equals(method)) {
            String value = keyword(locale, "hc");
            return array(realm, value != null && value.matches("h11|h12|h23|h24")
                    ? new String[] {value} : regionValue(locale, "hours", "h23").split(" "));
        }
        if ("getNumberingSystems".equals(method)) {
            String value = keyword(locale, "nu");
            return array(realm, new String[] {value == null ? numbering(locale) : value});
        }
        if ("getTimeZones".equals(method)) {
            return zones(realm, locale.base.region);
        }
        if ("getTextInfo".equals(method)) {
            JsObject info = realm.newObject();
            String script = locale.base.script.length() == 0 ? maximal(locale).script : locale.base.script;
            String direction = CldrLocaleData.table("direction").get(script);
            info.defineData("direction", direction == null ? Js.UNDEFINED : Js.str(direction), true, true, true);
            return info;
        }
        return week(realm, locale);
    }

    /** Retains only nonempty keyword values with a well-formed Unicode type. / 문법에 맞는 비어 있지 않은 유니코드 타입만 읽는다. */
    private static String keyword(LocaleBuiltins.LocaleObject locale, String key) {
        String value = locale.keywords.get(key);
        return value == null || value.length() == 0 ? null : value;
    }

    /** Computes likely language, script and region preferences without changing the input. / 입력을 변경하지 않고 예상 언어, 문자 체계, 지역을 계산한다. */
    private static LocaleBase maximal(LocaleBuiltins.LocaleObject locale) {
        String[] parts = LocaleIdentifier.lowerAscii(LocaleIdentifier.likely(locale.tag, true)).split("-");
        return LocaleBase.parse(parts, 0, LocaleIdentifier.languageEnd(parts, 0, parts.length));
    }

    /** Obtains a canonical region from a subdivision-valued keyword. / 하위 지역 키워드에서 정준 지역을 얻는다. */
    private static String subdivision(LocaleBuiltins.LocaleObject locale, String key) {
        String value = keyword(locale, key);
        if (value == null) {
            return null;
        }
        Matcher candidate = SUBDIVISION.matcher(value);
        if (!candidate.matches()) {
            return null;
        }
        String region = candidate.group(1);
        String canonical = LocaleIdentifier.canonicalize("und-" + region);
        return LocaleIdentifier.lowerAscii(canonical.substring(canonical.lastIndexOf('-') + 1));
    }

    /** Determines the base region from explicit, subdivision, then likely subtags. / 명시 지역, 하위 지역, likelySubtags 순서로 기본 지역을 정한다. */
    private static String baseRegion(LocaleBuiltins.LocaleObject locale) {
        if (locale.base.region.length() > 0) {
            return locale.base.region;
        }
        String subdivision = subdivision(locale, "sd");
        return subdivision == null ? maximal(locale).region : subdivision;
    }

    /** Reads a regional preference with an optional regional override and worldwide default. / 지역 지정값과 전 세계 기본값을 고려해 지역 선호도를 읽는다. */
    private static String regionValue(LocaleBuiltins.LocaleObject locale, String name, String fallback) {
        Map<String, String> table = CldrLocaleData.table(name);
        String value = table.get(subdivision(locale, "rg"));
        if (value == null) {
            value = table.get(baseRegion(locale));
        }
        return value == null ? fallback : value;
    }

    /** Normalizes a CLDR type using the existing extension aliases. / 기존 확장 별칭으로 CLDR 타입을 정규화한다. */
    private static String alias(String key, String type) {
        String value = CldrLocaleData.table("ldmlType").get(key + ":" + type);
        return value == null ? type : value;
    }

    /** Reads inherited standard collation choices in code-unit order. / 상속한 표준 정렬 선택지를 코드 단위 순서로 읽는다. */
    private static String[] collations(LocaleBuiltins.LocaleObject locale) {
        Map<String, String> table = CldrLocaleData.table("collations");
        Set<String> values = new TreeSet<String>();
        String name = "und".equals(locale.base.language) ? "root" : LocaleIdentifier.lowerAscii(locale.base.tag());
        while (name != null) { // 현재 로케일과 상위 로케일의 정렬 식별자를 함께 모은다.
            String data = table.get(name);
            if (data != null) {
                for (String type : data.split(" ")) { // 별칭은 표준 유니코드 정렬 ID로 정규화한다.
                    values.add(alias("co", type));
                }
            }
            name = parent(name, true);
        }
        return values.toArray(new String[values.size()]);
    }

    /** Finds the default numbering system after locale inheritance. / 로케일 상속 뒤 기본 숫자 체계를 찾는다. */
    private static String numbering(LocaleBuiltins.LocaleObject locale) {
        String name = LocaleIdentifier.lowerAscii(locale.base.tag());
        Map<String, String> table = CldrLocaleData.table("numbering");
        while (name != null) { // 가장 구체적인 유효 로케일에서 값을 우선 찾는다.
            String value = table.get(name);
            if (value != null) {
                return value;
            }
            name = parent(name, false);
        }
        return "latn";
    }

    /** Applies a supplemental parent or truncates the last subtag. / 보충 자료의 상위 로케일을 적용하거나 마지막 부분 태그를 자른다. */
    private static String parent(String name, boolean collation) {
        if ("root".equals(name)) {
            return null;
        }
        String value = collation ? CldrLocaleData.table("collationParent").get(name) : null;
        if (value == null) {
            value = CldrLocaleData.table("parent").get(name);
        }
        int end = name.lastIndexOf('-');
        return value != null ? LocaleIdentifier.lowerAscii(value) : end == -1 ? "root" : name.substring(0, end);
    }

    /** Returns a new sorted time-zone list when the base tag has an explicit region. / 기본 태그에 명시 지역이 있으면 정렬한 새 시간대 목록을 반환한다. */
    private static JsValue zones(JsRealm realm, String region) {
        if (region.length() == 0) {
            return Js.UNDEFINED;
        }
        String data = CldrLocaleData.table("zones").get(region);
        if (data == null) {
            return realm.newArray();
        }
        String[] values = data.split(" ");
        Arrays.sort(values);
        return array(realm, values);
    }

    /** Calculates the first day and the inclusive weekend in ISO weekday numbers. / 주 시작일과 양 끝을 포함한 주말을 ISO 요일 번호로 계산한다. */
    private static JsValue week(JsRealm realm, LocaleBuiltins.LocaleObject locale) {
        String override = subdivision(locale, "rg");
        String region = override == null ? baseRegion(locale) : override;
        int first = day(keyword(locale, "fw"));
        if (first == 0) {
            first = override == null && "iso8601".equals(keyword(locale, "ca")) ? 1 : regionalDay("firstDay", region);
        }
        int start = regionalDay("weekendStart", region);
        int end = regionalDay("weekendEnd", region);
        List<JsValue> weekend = new ArrayList<JsValue>();
        for (int n = 1; n <= DAYS.length; n++) { // 일요일을 가로지르는 범위도 월요일부터 일요일 순으로 돌려준다.
            if (start <= end ? n >= start && n <= end : n >= start || n <= end) {
                weekend.add(Js.num(n));
            }
        }
        JsObject info = realm.newObject();
        info.defineData("firstDay", Js.num(first), true, true, true);
        info.defineData("weekend", realm.newArray(weekend), true, true, true);
        return info;
    }

    /** Reads a regional weekday and falls back to the worldwide preference. / 지역 요일 값을 읽고 없으면 전 세계 선호도를 적용한다. */
    private static int regionalDay(String table, String region) {
        Map<String, String> days = CldrLocaleData.table(table);
        String value = days.get(region);
        return day(value == null ? days.get("001") : value);
    }

    /** Converts a valid Unicode weekday to its ISO number or returns zero. / 유효한 유니코드 요일을 ISO 번호로 바꾸거나 0을 반환한다. */
    private static int day(String name) {
        for (int i = 0; i < DAYS.length; i++) { // CLDR 요일을 월요일 1부터 일요일 7까지 대응시킨다.
            if (DAYS[i].equals(name)) {
                return i + 1;
            }
        }
        return 0;
    }

    /** Copies identifiers to a new JS array in the method's caller realm. / 메서드 호출 렐름의 새 JS 배열에 식별자를 복사한다. */
    private static JsValue array(JsRealm realm, String[] values) {
        List<JsValue> elements = new ArrayList<JsValue>(values.length);
        for (String value : values) { // 자료 표의 식별자를 JS 문자열로 바꾼다.
            elements.add(Js.str(value));
        }
        return realm.newArray(elements);
    }
}
