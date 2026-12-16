package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SimpleTimeZone;
import java.util.TimeZone;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.datajson.DateBuiltins;
import org.duckdns.hjow.swingwebpanel.js.date.TimeZoneOffsets;

/** Resolves ECMA-402 named and fixed-offset time zones using CLDR names and JRE 6 zone rules. / CLDR 이름과 JRE 6 규칙으로 ECMA-402 이름 및 고정 오프셋 시간대를 결정한다. */
final class IntlTimeZone {
    /** Nanoseconds in one offset minute. / 오프셋 1분의 나노초. */
    private static final long NANOS_PER_MINUTE = 60000000000L;
    /** Public time zone identifier. / 공개 시간대 식별자. */
    final String id;
    /** Zone rule provider for the selected identifier. / 선택한 식별자의 시간대 규칙 제공 객체. */
    final TimeZone rules;
    /** Whether the formatter was configured with a fixed numeric offset. / 고정 수치 오프셋으로 서식기를 구성했는지 여부. */
    final boolean fixed;

    /** Built-in name aliases resolved against the installed zone rules. / 설치된 시간대 규칙에서 해석할 내장 이름 별칭. */
    private static final class Names {
        /** Java zone identifier indexed by each lower-case canonical name and alias. / 소문자 대표 이름과 별칭으로 색인한 Java 시간대 식별자. */
        static final Map<String, String> RULES = resolveNames();

        /** Prevents construction of the name cache. / 이름 보관 객체의 인스턴스 생성을 막는다. */
        private Names() {
        }
    }

    /** Associates the public name and time zone implementation. / 공개 이름과 시간대 구현을 연결한다. */
    private IntlTimeZone(String id, TimeZone rules, boolean fixed) {
        this.id = id;
        this.rules = rules;
        this.fixed = fixed;
    }

    /** Resolves the selected option or uses the realm's configured default zone. / 선택한 옵션을 결정하거나 렐름에 구성한 기본 시간대를 사용한다. */
    static IntlTimeZone select(JsRealm realm, JsValue option) {
        if (option.isUndefined()) {
            TimeZone system = DateBuiltins.getTimeZone(realm);
            String id = CldrLocaleData.table("dateZoneAlias").get(LocaleIdentifier.lowerAscii(system.getID()));
            if (id != null) {
                return new IntlTimeZone(id, (TimeZone) system.clone(), false);
            }
            int minutes = system.getRawOffset() / 60000;
            return system.useDaylightTime() ? new IntlTimeZone(system.getID(), (TimeZone) system.clone(), false) : fixed(minutes);
        }
        String name = Ops.toString(option);
        if (name.startsWith("+") || name.startsWith("-")) {
            // 날짜 서식 오프셋은 시·분까지만 허용한다.
            if (!name.matches("[+-](?:[0-9]{2}|[0-9]{2}:?[0-9]{2})") || !TimeZoneOffsets.isOffsetString(name)) {
                throw JsException.rangeError("Invalid time zone offset: " + name);
            }
            return fixed((int) (TimeZoneOffsets.parseNanoseconds(name) / NANOS_PER_MINUTE));
        }
        String lower = LocaleIdentifier.lowerAscii(name);
        String id = CldrLocaleData.table("dateZoneAlias").get(lower);
        String java = Names.RULES.get(lower);
        if (id == null || java == null) {
            throw JsException.rangeError("Unsupported time zone: " + name);
        }
        return new IntlTimeZone(id, TimeZone.getTimeZone(java), false);
    }

    /** Creates a canonical signed hour-and-minute fixed offset. / 정준 부호 및 시·분 형태의 고정 오프셋을 만든다. */
    private static IntlTimeZone fixed(int minutes) {
        int magnitude = Math.abs(minutes);
        String id = (minutes < 0 ? "-" : "+") + two(magnitude / 60) + ":" + two(magnitude % 60);
        return new IntlTimeZone(id, new SimpleTimeZone(minutes * 60000, id), true);
    }

    /** Pads a time component to two ASCII digits. / 시간 구성 요소를 ASCII 두 자리로 채운다. */
    static String two(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }

    /** Lists the IANA names whose rule data can actually be used on this JRE. / 이 JRE에서 시간대 규칙을 사용할 수 있는 IANA 이름을 구한다. */
    private static Map<String, String> resolveNames() {
        Map<String, String> aliases = CldrLocaleData.table("dateZoneAlias");
        Map<String, String> canonical = new LinkedHashMap<String, String>();
        for (String java : TimeZone.getAvailableIDs()) { // 런타임에서 읽을 수 있는 별칭 중 한 이름을 해당 대표 이름에 연결한다.
            String id = aliases.get(LocaleIdentifier.lowerAscii(java));
            if (id != null && (!canonical.containsKey(id) || id.equals(java))) {
                canonical.put(id, java);
            }
        }
        canonical.put("UTC", "GMT");
        Map<String, String> answer = new LinkedHashMap<String, String>();
        for (Map.Entry<String, String> alias : aliases.entrySet()) { // 사용할 규칙이 있는 대표 이름의 별칭만 노출한다.
            String java = canonical.get(alias.getValue());
            if (java != null) {
                answer.put(alias.getKey(), java);
            }
        }
        return answer;
    }

    /** Checks whether an identifier maps to a rule set available at runtime. / 식별자가 실행 환경 규칙에 대응하는지 확인한다. */
    static boolean available(String name) {
        return Names.RULES.containsKey(LocaleIdentifier.lowerAscii(name));
    }
}
