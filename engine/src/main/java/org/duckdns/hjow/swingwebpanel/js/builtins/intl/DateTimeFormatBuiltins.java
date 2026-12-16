package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;
import org.duckdns.hjow.swingwebpanel.js.date.DateMath;

/** Implements the DateTimeFormat constructor and localized date-time partitions. / DateTimeFormat 생성자와 지역화 날짜·시간 부분을 구현한다. */
final class DateTimeFormatBuiltins {
    /** DateTimeFormat prototype intrinsic. / DateTimeFormat 프로토타입 내재 객체. */
    private static final String PROTOTYPE = "%Intl.DateTimeFormat.prototype%";
    /** Calendars with conversion rules provided here. / 여기에서 날짜 변환 규칙을 제공하는 달력. */
    static final String[] CALENDARS = {"buddhist", "gregory", "iso8601", "roc"};
    /** Weekday abbreviations used as stable CLDR keys. / 고정 CLDR 키로 사용하는 요일 약어. */
    private static final String[] WEEKDAYS = {"sun", "mon", "tue", "wed", "thu", "fri", "sat"};

    /** Prevents instantiation of the installer. / 설치기의 인스턴스 생성을 막는다. */
    private DateTimeFormatBuiltins() {
    }

    /** Installs the callable constructor, bound formatting getter and branded methods. / 함수 호출형 생성자와 바인딩 서식 getter 및 슬롯 메서드를 설치한다. */
    static void install(JsRealm realm, JsObject intl) {
        JsObject proto = realm.newObject();
        realm.setIntrinsic(PROTOTYPE, proto);
        NativeFunction constructor = new NativeFunction(realm, "DateTimeFormat", 0, new NativeFunction.Call() {
            /** Constructs a formatter or initializes a compatible legacy receiver. / 서식기를 만들거나 호환 레거시 수신자를 초기화한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Formatter formatter = create(r, r.getIntrinsic(PROTOTYPE), Js.arg(args, 0), Js.arg(args, 1));
                if (Ops.ordinaryHasInstance(r.getIntrinsic("%Intl.DateTimeFormat%"), self)) {
                    JsObject receiver = (JsObject) self;
                    receiver.definePropertyOrThrow(IntlInstaller.fallbackSymbol(r), PropertyDescriptor.data(formatter, false, false, false));
                    return receiver;
                }
                return formatter;
            }
        }, new NativeFunction.Construct() {
            /** Creates a formatter with the requested constructor prototype. / 요청한 생성자 프로토타입으로 서식기를 만든다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject target) {
                return create(r, Ops.getIntrinsicPrototypeFromConstructor(r, target, PROTOTYPE), Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        constructor.defineData("prototype", proto, false, false, false);
        proto.defineBuiltin("constructor", constructor);
        proto.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl.DateTimeFormat"), false, false, true);
        intl.defineBuiltin("DateTimeFormat", constructor);
        realm.setIntrinsic("%Intl.DateTimeFormat%", constructor);
        realm.method(constructor, "supportedLocalesOf", 1, new NativeFunction.Call() {
            /** Filters requested locales by the selected matcher. / 선택한 로케일 매처로 요청을 거른다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return IntlServiceLocales.supported(r, Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        proto.defineAccessor("format", realm.newFunction("get format", 0, new NativeFunction.Call() {
            /** Gets the formatter's cached bound function. / 보관한 바인딩 서식 함수를 구한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return unwrap(r, self).bound(r);
            }
        }), null, false, true);
        realm.method(proto, "formatToParts", 1, new NativeFunction.Call() {
            /** Returns the typed parts of a represented instant. / 나타낸 시점의 유형별 서식 부분을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).format(r, date(Js.arg(args, 0)), true);
            }
        });
        realm.method(proto, "resolvedOptions", 0, new NativeFunction.Call() {
            /** Exposes the resolved initial options and pattern fields. / 결정된 초기 옵션과 패턴 필드를 노출한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return unwrap(r, self).resolved(r);
            }
        });
    }

    /** Validates formatter slots, requiring an actual instance. / 실제 인스턴스의 서식기 슬롯을 검증한다. */
    private static Formatter require(JsValue self) {
        if (!(self instanceof Formatter)) {
            throw JsException.typeError("Intl.DateTimeFormat method requires an initialized formatter");
        }
        return (Formatter) self;
    }

    /** Unwraps an optional legacy formatter where the API permits it. / API에서 허용하는 경우 선택 레거시 서식기의 내부 값을 꺼낸다. */
    private static Formatter unwrap(JsRealm realm, JsValue self) {
        if (!(self instanceof Formatter) && Ops.ordinaryHasInstance(realm.getIntrinsic("%Intl.DateTimeFormat%"), self)) {
            return require(((JsObject) self).get(IntlInstaller.fallbackSymbol(realm)));
        }
        return require(self);
    }

    /** Resolves locale options, effective time rules, and the requested date-time pattern. / 로케일 옵션과 적용 시간 규칙·요청 날짜 시간 패턴을 결정한다. */
    private static Formatter create(JsRealm realm, JsObject prototype, JsValue locales, JsValue input) {
        Set<String> requestedLocales = IntlInstaller.canonicalList(realm, locales);
        JsObject options = input.isUndefined() ? new JsObject(null) : Ops.toObject(realm, input);
        String matcher = IntlServiceLocales.option(options, "localeMatcher", "lookup|best fit", "best fit");
        IntlServiceLocales.Match match = IntlServiceLocales.resolveWithTag(requestedLocales, matcher);
        String calendarOption = unicodeType(options.get("calendar"));
        LocalizedDecimal numbers = new LocalizedDecimal(match, options.get("numberingSystem"));
        JsValue hour12 = options.get("hour12");
        String hourCycleOption = optional(options, "hourCycle", "h11|h12|h23|h24");
        LocaleIdentifier.UnicodeKeywords requested = LocaleIdentifier.unicodeKeywords(match.requested == null ? match.locale : match.requested);
        LocaleIdentifier.UnicodeKeywords resolved = LocaleIdentifier.unicodeKeywords(numbers.locale);
        String region = region(match.locale);
        String calendarRequest = requested.values.get("ca");
        String calendar = calendar(calendarOption, calendarRequest, region);
        if (calendar.equals(calendarRequest)) {
            resolved.put("ca", calendar);
        }
        String cycleExtension = requested.values.get("hc");
        String cycle = hourCycle(region, hour12, hourCycleOption, cycleExtension);
        if (hour12.isUndefined() && cycle.equals(cycleExtension)) {
            resolved.put("hc", cycle);
        }
        IntlTimeZone zone = IntlTimeZone.select(realm, options.get("timeZone"));
        DatePatterns patterns = new DatePatterns(match.locale, "gregory".equals(calendar) || "iso8601".equals(calendar) ? "gregorian" : calendar);
        Map<String, String> dateFields = new LinkedHashMap<String, String>();
        Map<String, String> timeFields = new LinkedHashMap<String, String>();
        option(options, dateFields, "weekday", "long|short|narrow");
        option(options, dateFields, "era", "long|short|narrow");
        option(options, dateFields, "year", "numeric|2-digit");
        option(options, dateFields, "month", "numeric|2-digit|long|short|narrow");
        option(options, dateFields, "day", "numeric|2-digit");
        option(options, timeFields, "dayPeriod", "long|short|narrow");
        option(options, timeFields, "hour", "numeric|2-digit");
        option(options, timeFields, "minute", "numeric|2-digit");
        option(options, timeFields, "second", "numeric|2-digit");
        JsValue fractions = options.get("fractionalSecondDigits");
        if (!fractions.isUndefined()) {
            double value = Ops.toNumber(fractions);
            if (!(value >= 1 && value <= 3)) {
                throw JsException.rangeError("Invalid fractionalSecondDigits: " + value);
            }
            timeFields.put("fractionalSecondDigits", Integer.toString((int) value));
        }
        option(options, timeFields, "timeZoneName", "long|short|shortOffset|longOffset|shortGeneric|longGeneric");
        IntlServiceLocales.option(options, "formatMatcher", "basic|best fit", "best fit");
        String dateStyle = optional(options, "dateStyle", "full|long|medium|short");
        String timeStyle = optional(options, "timeStyle", "full|long|medium|short");
        if ((dateStyle != null || timeStyle != null) && (!dateFields.isEmpty() || !timeFields.isEmpty())) {
            throw JsException.typeError("Date and time styles cannot be combined with explicit fields");
        }
        char hour = cycle.equals("h11") ? 'K' : cycle.equals("h12") ? 'h' : cycle.equals("h24") ? 'k' : 'H';
        String pattern;
        if (dateStyle != null || timeStyle != null) {
            String date = dateStyle == null ? "" : patterns.style("date", dateStyle);
            String time = timeStyle == null ? "" : timeStyle(patterns, timeStyle, hour);
            pattern = patterns.join(date, time, dateStyle == null ? timeStyle : dateStyle, true);
        } else {
            if (dateFields.isEmpty() && timeFields.isEmpty()) {
                dateFields.put("year", "numeric");
                dateFields.put("month", "numeric");
                dateFields.put("day", "numeric");
            }
            String date = patterns.best(dateFields, hour);
            String time = patterns.best(timeFields, hour);
            pattern = patterns.join(date, time, "medium", false);
        }
        List<DatePatterns.Token> tokens = DatePatterns.parse(pattern);
        return new Formatter(prototype, resolved.tag(), match.locale, numbers, zone, calendar, cycle, patterns, tokens,
                dateStyle, timeStyle, timeFields.get("timeZoneName"));
    }

    /** Resolves a style's pattern to the requested hour cycle, preserving the style's remaining fields. / 스타일의 나머지 필드를 유지하며 요청 시간 주기에 맞춘다. */
    private static String timeStyle(DatePatterns patterns, String style, char hour) {
        String value = patterns.style("time", style);
        List<DatePatterns.Token> tokens = DatePatterns.parse(value);
        boolean twelve = false;
        for (DatePatterns.Token token : tokens) { // 스타일 패턴에 이미 적용된 시간 계열을 알아낸다.
            if ("hour".equals(DatePatterns.field(token.letter))) {
                twelve = DatePatterns.isTwelveHour(token.letter);
            }
        }
        Map<String, String> fields = DatePatterns.fields(tokens);
        if (twelve != DatePatterns.isTwelveHour(hour)) {
            fields.remove("dayPeriod");
            return patterns.best(fields, hour);
        }
        return patterns.adjust(value, new LinkedHashMap<String, String>(), hour);
    }

    /** Reads and validates an optional string-valued option. / 선택 문자열 옵션을 읽고 검증한다. */
    private static String optional(JsObject options, String name, String allowed) {
        JsValue input = options.get(name);
        if (input.isUndefined()) {
            return null;
        }
        String value = Ops.toString(input);
        if (!value.matches(allowed)) {
            throw JsException.rangeError("Invalid Intl option " + name + ": " + value);
        }
        return value;
    }

    /** Reads a date component option into its ordered request map. / 날짜 구성 요소 옵션을 순서 있는 요청 맵에 읽어 넣는다. */
    private static void option(JsObject options, Map<String, String> fields, String key, String allowed) {
        String value = optional(options, key, allowed);
        if (value != null) {
            fields.put(key, value);
        }
    }

    /** Validates a Unicode locale type, preserving whether it was omitted. / 생략 여부를 보존하며 유니코드 로케일 타입을 검증한다. */
    private static String unicodeType(JsValue value) {
        if (value.isUndefined()) {
            return null;
        }
        String name = Ops.toString(value);
        if (!name.matches("[A-Za-z0-9]{3,8}(?:-[A-Za-z0-9]{3,8})*")) {
            throw JsException.rangeError("Invalid calendar identifier: " + name);
        }
        return LocaleIdentifier.lowerAscii(name);
    }

    /** Chooses an implemented calendar from options, extensions, or territory preferences. / 옵션·확장·지역 선호도에서 구현한 달력을 선택한다. */
    private static String calendar(String option, String extension, String region) {
        if (supportedCalendar(option)) {
            return option;
        }
        if (supportedCalendar(extension)) {
            return extension;
        }
        String preferences = CldrLocaleData.table("calendars").get(region);
        if (preferences != null) {
            for (String name : preferences.split(" ")) { // 지역 선호도에서 첫 번째 구현 달력을 고른다.
                if (supportedCalendar(name)) {
                    return name;
                }
                if ("gregorian".equals(name)) {
                    return "gregory";
                }
            }
        }
        return "gregory";
    }

    /** Reports whether the formatter implements the requested calendar's date conversion. / 요청 달력의 날짜 변환이 구현되어 있는지 확인한다. */
    private static boolean supportedCalendar(String name) {
        return name != null && name.matches("buddhist|gregory|iso8601|roc");
    }

    /** Gets the locale's likely region for calendar and hour cycle preferences. / 달력·시간 주기 선호도에 필요한 로케일의 예상 지역을 구한다. */
    private static String region(String locale) {
        String[] parts = LocaleIdentifier.lowerAscii(LocaleIdentifier.likely(locale, true)).split("-");
        return LocaleBase.parse(parts, 0, LocaleIdentifier.languageEnd(parts, 0, parts.length)).region;
    }

    /** Chooses a specific hour cycle after applying hour12 and hourCycle precedence. / hour12·hourCycle 우선순위에 따라 시간 주기를 정한다. */
    private static String hourCycle(String region, JsValue twelve, String option, String extension) {
        String preferred = CldrLocaleData.table("hours").get(region);
        String[] values = (preferred == null ? "h23 h12" : preferred).split(" ");
        if (!twelve.isUndefined()) {
            boolean useTwelve = Ops.toBoolean(twelve);
            for (String value : values) { // 원하는 계열에서 지역 첫 선호 주기를 선택한다.
                if (useTwelve == (value.equals("h11") || value.equals("h12"))) {
                    return value;
                }
            }
            return useTwelve ? "h12" : "h23";
        }
        if (option != null) {
            return option;
        }
        return extension != null && extension.matches("h11|h12|h23|h24") ? extension : values[0];
    }

    /** Converts a timestamp with Date's time range, defaulting to the present instant. / 현재 시점을 기본으로 Date 시간 범위에 맞게 값을 변환한다. */
    private static double date(JsValue value) {
        double time = DateMath.timeClip(value.isUndefined() ? System.currentTimeMillis() : Ops.toNumber(value));
        if (Double.isNaN(time)) {
            throw JsException.rangeError("Invalid time value");
        }
        return time;
    }

    /** An initialized DateTimeFormat with the complete effective pattern. / 최종 적용 패턴을 보유한 초기화된 DateTimeFormat. */
    private static final class Formatter extends JsObject {
        /** Effective locale including retained extensions. / 유지한 확장을 포함한 적용 로케일. */
        private final String locale;
        /** Java locale used for JRE-backed time zone names. / JRE 시간대 이름에 사용한 Java 로케일. */
        private final Locale javaLocale;
        /** Resolved digit table. / 결정한 숫자 표. */
        private final LocalizedDecimal digits;
        /** Effective time zone and identifier. / 적용 시간대와 식별자. */
        private final IntlTimeZone zone;
        /** Calendar identifier and conversion rules. / 달력 식별자와 변환 규칙. */
        private final String calendar;
        /** Hour cycle selected by options and locale preferences. / 옵션과 로케일 선호도로 고른 시간 주기. */
        private final String cycle;
        /** CLDR source of calendar symbols. / 달력 기호의 CLDR 자료. */
        private final DatePatterns data;
        /** Resolved patterns and their fields. / 결정한 패턴과 필드. */
        private final List<DatePatterns.Token> pattern;
        /** Selected date style, if used. / 사용하는 경우 선택한 날짜 스타일. */
        private final String dateStyle;
        /** Selected time style, if used. / 사용하는 경우 선택한 시간 스타일. */
        private final String timeStyle;
        /** Requested time zone display name type. / 요청한 시간대 표시 이름 유형. */
        private final String zoneName;
        /** Lazily initialized bound format function. / 필요할 때 초기화하는 바인딩 서식 함수. */
        private NativeFunction bound;

        /** Retains the resolved options and calendar pattern. / 결정 옵션과 달력 패턴을 보관한다. */
        Formatter(JsObject prototype, String locale, String dataLocale, LocalizedDecimal digits, IntlTimeZone zone, String calendar,
                String cycle, DatePatterns data, List<DatePatterns.Token> pattern, String dateStyle, String timeStyle, String zoneName) {
            super(prototype);
            this.locale = locale;
            javaLocale = new Locale(dataLocale.split("-")[0], region(dataLocale).toUpperCase(Locale.US));
            this.digits = digits;
            this.zone = zone;
            this.calendar = calendar;
            this.cycle = cycle;
            this.data = data;
            this.pattern = pattern;
            this.dateStyle = dateStyle;
            this.timeStyle = timeStyle;
            this.zoneName = zoneName;
        }

        /** Gets the stable bound format function. / 동일한 바인딩 서식 함수를 구한다. */
        NativeFunction bound(JsRealm realm) {
            if (bound == null) {
                bound = realm.newFunction("", 1, new NativeFunction.Call() {
                    /** Converts the argument and formats the selected instant. / 인수를 변환해 선택한 시점을 서식화한다. */
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        return format(r, date(Js.arg(args, 0)), false);
                    }
                });
            }
            return bound;
        }

        /** Applies the date, time, and time zone pattern to an instant. / 시점에 날짜·시간 및 시간대 패턴을 적용한다. */
        JsValue format(JsRealm realm, double value, boolean parts) {
            LocalizedDecimal.Parts result = new LocalizedDecimal.Parts(realm, parts);
            partition(result, value);
            return result.result();
        }

        /** Populates typed parts for the local fields of an instant. / 시점의 지역 필드로 유형별 부분을 채운다. */
        private void partition(LocalizedDecimal.Parts result, double value) {
            double local = DateMath.localTime(value, zone.rules);
            for (DatePatterns.Token token : pattern) { // 문서 순서대로 리터럴과 날짜·시간 필드를 출력한다.
                String field = DatePatterns.field(token.letter);
                if (token.letter == 'F') {
                    result.add("literal", digits.symbol("decimal", "."), null);
                } else if (token.letter == 0) {
                    result.add("literal", token.literal, null);
                } else if (field.length() != 0) {
                    result.add(field, value(token, local, value), null);
                }
            }
        }

        /** Formats one LDML pattern field using DateMath and localized symbols. / DateMath와 지역 기호로 LDML 패턴 필드 하나를 표시한다. */
        private String value(DatePatterns.Token token, double local, double utc) {
            int width = token.width;
            int hour = (int) DateMath.hourFromTime(local);
            switch (token.letter) {
            case 'G':
                return symbol(data.era(width == 5 ? "eranarrow" : width == 4 ? "eranames" : "eraabbr", year(local) > 0 ? 1 : 0),
                        year(local) > 0 ? "AD" : "BC");
            case 'y': case 'u': case 'U': case 'r':
                int year = year(local);
                int inEra = year > 0 ? year : 1 - year;
                return number(width == 2 ? inEra % 100 : inEra, width == 2 ? 2 : 1);
            case 'M': case 'L':
                int month = (int) DateMath.monthFromTime(local) + 1;
                return width <= 2 ? number(month, width) : symbol(data.symbol("month", token.letter == 'L' ? "stand-alone" : "format",
                        width(width), Integer.toString(month)), number(month, 1));
            case 'd':
                return number((int) DateMath.dateFromTime(local), width);
            case 'E': case 'e': case 'c':
                String day = WEEKDAYS[(int) DateMath.weekDay(local)];
                return symbol(data.symbol("day", token.letter == 'c' ? "stand-alone" : "format", width(width), day), day);
            case 'a': case 'b': case 'B':
                String period = hour < 12 ? "am" : "pm";
                return symbol(data.symbol("dayperiod", "format", width(width), period), hour < 12 ? "AM" : "PM");
            case 'h': return number(hour % 12 == 0 ? 12 : hour % 12, width);
            case 'K': return number(hour % 12, width);
            case 'k': return number(hour == 0 ? 24 : hour, width);
            case 'H': return number(hour, width);
            case 'm': return number((int) DateMath.minFromTime(local), width);
            case 's': return number((int) DateMath.secFromTime(local), width);
            case 'S':
                String millis = Integer.toString(1000 + (int) DateMath.msFromTime(local));
                return digits.translate(millis.substring(1, 1 + Math.min(3, width)));
            default: return zoneName(width, utc);
            }
        }

        /** Converts the Gregorian year to the requested calendar year. / 그레고리 연도를 요청 달력의 연도로 변환한다. */
        private int year(double value) {
            int year = (int) DateMath.yearFromTime(value);
            return "buddhist".equals(calendar) ? year + 543 : "roc".equals(calendar) ? year - 1911 : year;
        }

        /** Selects the time zone name or formats its offset. / 시간대 이름을 고르거나 오프셋을 서식화한다. */
        private String zoneName(int width, double instant) {
            boolean offset = zone.fixed || "shortOffset".equals(zoneName) || "longOffset".equals(zoneName);
            boolean longName = zoneName == null ? width >= 4 : zoneName.startsWith("long");
            if (!offset) {
                boolean dst = !zoneNameIsGeneric() && zone.rules.inDaylightTime(new Date((long) instant));
                return zone.rules.getDisplayName(dst, longName ? TimeZone.LONG : TimeZone.SHORT, javaLocale);
            }
            int minutes = (int) (DateMath.localTZA(instant, true, zone.rules) / DateMath.MS_PER_MINUTE);
            if (minutes == 0) {
                return data.zone("gmtZeroFormat", "GMT");
            }
            int magnitude = Math.abs(minutes);
            String offsetNumber = number(magnitude / 60, longName ? 2 : 1);
            if (longName || magnitude % 60 != 0) {
                offsetNumber += ":" + number(magnitude % 60, 2);
            }
            return data.zone("gmtFormat", "GMT{0}").replace("{0}", (minutes < 0 ? "-" : "+") + offsetNumber);
        }

        /** Tells whether the formatter requested a season-independent time zone name. / 계절에 따라 바뀌지 않는 시간대 이름을 요청했는지 판단한다. */
        private boolean zoneNameIsGeneric() {
            return zoneName != null && zoneName.endsWith("Generic");
        }

        /** Formats a nonnegative integer with localized digits and a minimum width. / 음이 아닌 정수를 지역 숫자와 최소 너비로 표시한다. */
        private String number(int value, int width) {
            String text = Integer.toString(value);
            if (width > text.length()) {
                text = "000000000".substring(0, Math.min(9, width - text.length())) + text;
            }
            return digits.translate(text);
        }

        /** Converts a field width to a CLDR symbol width. / 필드 너비를 CLDR 기호 너비로 바꾼다. */
        private static String width(int width) {
            return width == 5 ? "narrow" : width == 4 ? "wide" : "abbreviated";
        }

        /** Returns a found symbol or a readable fallback. / 찾은 기호 또는 읽을 수 있는 대체 값을 반환한다. */
        private static String symbol(String value, String fallback) {
            return value == null ? fallback : value;
        }

        /** Exposes the resolved calendar, time zone and formatting options. / 결정한 달력과 시간대 및 서식 옵션을 노출한다. */
        JsObject resolved(JsRealm realm) {
            JsObject result = realm.newObject();
            result.createDataProperty("locale", Js.str(locale));
            result.createDataProperty("calendar", Js.str(calendar));
            result.createDataProperty("numberingSystem", Js.str(digits.numbering));
            result.createDataProperty("timeZone", Js.str(zone.id));
            Map<String, String> fields = DatePatterns.fields(pattern);
            if (fields.containsKey("hour")) {
                result.createDataProperty("hourCycle", Js.str(cycle));
                result.createDataProperty("hour12", Js.bool("h11".equals(cycle) || "h12".equals(cycle)));
            }
            if (dateStyle != null || timeStyle != null) {
                if (dateStyle != null) {
                    result.createDataProperty("dateStyle", Js.str(dateStyle));
                }
                if (timeStyle != null) {
                    result.createDataProperty("timeStyle", Js.str(timeStyle));
                }
                return result;
            }
            for (String field : new String[] {"weekday", "era", "year", "month", "day", "dayPeriod", "hour", "minute", "second",
                    "fractionalSecondDigits", "timeZoneName"}) { // 명세 프로퍼티 순서에 따라 사용한 구성 요소만 공개한다.
                String value = fields.get(field);
                if (value != null) {
                    result.createDataProperty(field, field.equals("fractionalSecondDigits") ? Js.num(Integer.parseInt(value))
                            : Js.str("timeZoneName".equals(field) && zoneName != null ? zoneName : value));
                }
            }
            return result;
        }
    }
}
