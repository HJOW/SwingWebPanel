package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SimpleTimeZone;
import java.util.TimeZone;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.datajson.DateBuiltins;
import org.duckdns.hjow.swingwebpanel.js.date.TimeZoneOffsets;

/** Resolves ECMA-402 named and fixed-offset time zones using pinned IANA rules. / 고정 IANA 규칙으로 ECMA-402 이름 및 고정 오프셋 시간대를 결정한다. */
final class IntlTimeZone {
    /** Nanoseconds in one offset minute. / 오프셋 1분의 나노초. */
    private static final long NANOS_PER_MINUTE = 60000000000L;
    /** Public time zone identifier. / 공개 시간대 식별자. */
    final String id;
    /** Zone rule provider for the selected identifier. / 선택한 식별자의 시간대 규칙 제공 객체. */
    final TimeZone rules;
    /** Bundled transition data for a named zone, or null for custom and fixed zones. / 이름 시간대의 번들 전환 자료. 사용자 지정 및 고정 시간대이면 null. */
    private final TzifRules tzif;
    /** Whether the formatter was configured with a fixed numeric offset. / 고정 수치 오프셋으로 서식기를 구성했는지 여부. */
    final boolean fixed;

    /** Immutable IANA zone entries indexed by normalized names. / 정규 이름으로 색인한 불변 IANA 시간대 항목. */
    private static final class Names {
        /** Immutable lookup entries containing raw data parsed on first use. / 처음 사용할 때 원본을 해석하는 불변 조회 항목. */
        static final Map<String, Entry> DATA = entries();
        /** Named zones for which Java supplies localized display names. / Java가 지역 표시 이름을 제공하는 이름 시간대. */
        static final java.util.Set<String> JAVA_IDS = Collections.unmodifiableSet(
                new java.util.HashSet<String>(Arrays.asList(TimeZone.getAvailableIDs())));

        /** Prevents construction of the name cache. / 이름 보관 객체의 인스턴스 생성을 막는다. */
        private Names() {
        }
    }

    /** IANA identifier with its packed TZif file and lazy parsed data. / 압축 TZif 파일과 필요 시 해석한 자료를 가진 IANA 식별자. */
    private static final class Entry {
        /** Name in the IANA case convention. / IANA 대소문자 규칙의 이름. */
        final String name;
        /** Packed transition data. / 압축해 넣은 전환 자료. */
        private final byte[] bytes;
        /** Parsed rule table, assigned at the first use. / 처음 사용 시 생성한 해석 규칙 표. */
        private TzifRules parsed;

        /** Keeps the original name and its data payload. / 원래 이름과 자료 본문을 유지한다. */
        Entry(String name, byte[] bytes) {
            this.name = name;
            this.bytes = bytes;
        }

        /** Returns immutable parsed transition data. / 해석한 불변 전환 자료를 반환한다. */
        synchronized TzifRules rules() {
            if (parsed == null) {
                try {
                    parsed = TzifRules.read(bytes);
                } catch (IOException error) {
                    throw new IllegalStateException("Invalid IANA zone data: " + name, error);
                }
            }
            return parsed;
        }
    }

    /** Associates the public name and time zone implementation. / 공개 이름과 시간대 구현을 연결한다. */
    private IntlTimeZone(String id, TimeZone rules, TzifRules tzif, boolean fixed) {
        this.id = id;
        this.rules = rules;
        this.tzif = tzif;
        this.fixed = fixed;
    }

    /** Resolves the selected option or uses the realm's configured default zone. / 선택한 옵션을 결정하거나 렐름에 구성한 기본 시간대를 사용한다. */
    static IntlTimeZone select(JsRealm realm, JsValue option) {
        if (option.isUndefined()) {
            TimeZone system = DateBuiltins.getTimeZone(realm);
            String canonical = CldrLocaleData.table("dateZoneAlias").get(LocaleIdentifier.lowerAscii(system.getID()));
            Entry found = Names.DATA.get(LocaleIdentifier.lowerAscii(canonical == null ? system.getID() : canonical));
            if (found != null) {
                return new IntlTimeZone(found.name, javaNames(found.name), found.rules(), false);
            }
            int minutes = system.getRawOffset() / 60000;
            return system.useDaylightTime() ? new IntlTimeZone(system.getID(), (TimeZone) system.clone(), null, false) : fixed(minutes);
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
        Entry found = Names.DATA.get(lower);
        if (found == null) {
            throw JsException.rangeError("Unsupported time zone: " + name);
        }
        return new IntlTimeZone(found.name, javaNames(found.name), found.rules(), false);
    }

    /** Creates a canonical signed hour-and-minute fixed offset. / 정준 부호 및 시·분 형태의 고정 오프셋을 만든다. */
    private static IntlTimeZone fixed(int minutes) {
        int magnitude = Math.abs(minutes);
        String id = (minutes < 0 ? "-" : "+") + two(magnitude / 60) + ":" + two(magnitude % 60);
        return new IntlTimeZone(id, new SimpleTimeZone(minutes * 60000, id), null, true);
    }

    /** Pads a time component to two ASCII digits. / 시간 구성 요소를 ASCII 두 자리로 채운다. */
    static String two(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }

    /** Finds a JRE source of translated zone names, leaving offset rules to the IANA data. / 이름 번역용 JRE 자료를 찾되 오프셋 규칙은 IANA 자료를 사용한다. */
    private static TimeZone javaNames(String name) {
        if (Names.JAVA_IDS.contains(name)) {
            return TimeZone.getTimeZone(name);
        }
        String id = CldrLocaleData.table("dateZoneAlias").get(LocaleIdentifier.lowerAscii(name));
        return id != null && Names.JAVA_IDS.contains(id) ? TimeZone.getTimeZone(id) : null;
    }

    /** Converts an instant to local time using bundled rules when available. / 번들 규칙이 있으면 이를 사용하여 시점을 지역 시간으로 바꾼다. */
    double local(double millis) {
        return millis + offset(millis);
    }

    /** Returns the total offset in milliseconds at the requested instant. / 요청 시점에 적용하는 전체 밀리초 오프셋을 반환한다. */
    int offset(double millis) {
        return tzif == null ? rules.getOffset((long) millis) : tzif.type(millis).offset * 1000;
    }

    /** Checks for daylight time using the same rule source as the offset. / 오프셋과 같은 규칙으로 일광 절약 시간 여부를 확인한다. */
    boolean daylight(double millis) {
        return tzif == null ? rules.inDaylightTime(new Date((long) millis)) : tzif.type(millis).daylight;
    }

    /** Returns the IANA abbreviation when there is no translated display name. / 번역 표시 이름이 없을 때 IANA 약어를 반환한다. */
    String abbreviation(double millis) {
        return tzif == null ? null : tzif.type(millis).abbreviation;
    }

    /** Loads the bounded, packaged TZif data entries. / 크기가 제한된 패키지 TZif 자료 항목을 읽는다. */
    private static Map<String, Entry> entries() {
        InputStream resource = IntlTimeZone.class.getResourceAsStream("tzif-2026c.zip");
        if (resource == null) {
            throw new IllegalStateException("Missing packaged IANA time zone data");
        }
        Map<String, Entry> result = new LinkedHashMap<String, Entry>();
        ZipInputStream archive = new ZipInputStream(resource);
        try {
            ZipEntry zip;
            byte[] buffer = new byte[4096];
            while ((zip = archive.getNextEntry()) != null) { // 배포 자료 압축의 각 IANA 이름을 대소문자 무시 색인에 넣는다.
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                int count;
                while ((count = archive.read(buffer)) >= 0) { // 손상 자료가 과도한 메모리를 쓰지 않도록 크기를 제한한다.
                    if (bytes.size() + count > 200000) {
                        throw new IOException("Oversized zone entry");
                    }
                    bytes.write(buffer, 0, count);
                }
                String name = zip.getName();
                result.put(LocaleIdentifier.lowerAscii(name), new Entry(name, bytes.toByteArray()));
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot load IANA time zone data", error);
        } finally {
            try {
                archive.close();
            } catch (IOException ignored) {
                // 이미 읽은 메모리 자료는 스트림 종료 오류와 독립적이다.
            }
        }
        return Collections.unmodifiableMap(result);
    }

    /** Checks whether an identifier maps to a rule set available at runtime. / 식별자가 실행 환경 규칙에 대응하는지 확인한다. */
    static boolean available(String name) {
        return Names.DATA.containsKey(LocaleIdentifier.lowerAscii(name));
    }
}
