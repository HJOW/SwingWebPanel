package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.HashMap;
import java.util.HashSet;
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
        rangeMethod(realm, proto, "formatRange", false);
        rangeMethod(realm, proto, "formatRangeToParts", true);
    }

    /** Installs a date range method with mandatory date-value endpoints. / 날짜 끝값을 반드시 받는 날짜 범위 메서드를 설치한다. */
    private static void rangeMethod(JsRealm realm, JsObject proto, String method, final boolean parts) {
        realm.method(proto, method, 2, new NativeFunction.Call() {
            /** Converts both endpoints and formats the range. / 두 끝값을 변환하고 범위를 표시한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Formatter formatter = require(self);
                JsValue first = Js.arg(args, 0);
                JsValue last = Js.arg(args, 1);
                if (first.isUndefined() || last.isUndefined()) {
                    throw JsException.typeError("A date range requires both endpoints");
                }
                double start = Ops.toNumber(first);
                double end = Ops.toNumber(last);
                return formatter.range(r, clipped(start), clipped(end), parts);
            }
        });
    }

    /** Formats a Date prototype receiver using the particular method's default fields. / Date 프로토타입 수신자를 메서드별 기본 필드로 표시한다. */
    static JsValue formatDate(JsRealm realm, double time, JsValue locales, JsValue options, boolean date, boolean clock) {
        if (Double.isNaN(time)) {
            return Js.str("Invalid Date");
        }
        return create(realm, realm.getIntrinsic(PROTOTYPE), locales, options, date, clock, false).format(realm, time, false);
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
        return create(realm, prototype, locales, input, true, false, true);
    }

    /** Resolves date options for a constructor or a Date prototype formatting method. / 생성자 또는 Date 프로토타입 서식 메서드의 날짜 옵션을 결정한다. */
    private static Formatter create(JsRealm realm, JsObject prototype, JsValue locales, JsValue input,
            boolean includeDate, boolean includeTime, boolean anyStyle) {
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
        if (!anyStyle && (!includeDate && dateStyle != null || !includeTime && timeStyle != null)) {
            throw JsException.typeError("The Date method does not accept that date-time style");
        }
        char hour = cycle.equals("h11") ? 'K' : cycle.equals("h12") ? 'h' : cycle.equals("h24") ? 'k' : 'H';
        if (timeFields.containsKey("dayPeriod") && timeFields.containsKey("hour") && !DatePatterns.isTwelveHour(hour)) {
            timeFields.remove("dayPeriod");
        }
        String pattern;
        if (dateStyle != null || timeStyle != null) {
            String date = dateStyle == null ? "" : patterns.style("date", dateStyle);
            String time = timeStyle == null ? "" : timeStyle(patterns, timeStyle, hour);
            pattern = patterns.join(date, time, dateStyle == null ? timeStyle : dateStyle, true);
        } else {
            boolean defaults = anyStyle || includeDate && includeTime ? dateFields.isEmpty() && timeFields.isEmpty()
                    : includeDate ? dateFields.isEmpty() : timeFields.isEmpty();
            if (defaults) {
                if (includeDate) {
                    dateFields.put("year", "numeric");
                    dateFields.put("month", "numeric");
                    dateFields.put("day", "numeric");
                }
                if (includeTime) {
                    timeFields.put("hour", "numeric");
                    timeFields.put("minute", "numeric");
                    timeFields.put("second", "numeric");
                }
            }
            if (dateFields.containsKey("year") && ("japanese".equals(calendar) || "roc".equals(calendar)) && !dateFields.containsKey("era")) {
                // 시대가 바뀌면 연도가 다시 시작하므로 연도만 요청해도 구분할 시대를 포함한다.
                dateFields.put("era", "short");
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
        if (IntlCalendars.supports(option)) {
            return option;
        }
        if (IntlCalendars.supports(extension)) {
            return extension;
        }
        String preferences = CldrLocaleData.table("calendars").get(region);
        if (preferences != null) {
            for (String name : preferences.split(" ")) { // 지역 선호도에서 첫 번째 구현 달력을 고른다.
                if (IntlCalendars.supports(name)) {
                    return name;
                }
                if ("gregorian".equals(name)) {
                    return "gregory";
                }
            }
        }
        return "gregory";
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
        return clipped(value.isUndefined() ? System.currentTimeMillis() : Ops.toNumber(value));
    }

    /** Clips a numeric time value and rejects times outside Date's range. / 수치 시간값을 자르고 Date 범위 바깥 시각을 거부한다. */
    private static double clipped(double input) {
        double time = DateMath.timeClip(input);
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
            double local = zone.local(value);
            IntlCalendars.Year year = IntlCalendars.year(calendar, local);
            for (DatePatterns.Token token : pattern) { // 문서 순서대로 리터럴과 날짜·시간 필드를 출력한다.
                String field = DatePatterns.field(token.letter);
                if (token.letter == 'F') {
                    result.add("literal", digits.symbol("decimal", "."), null);
                } else if (token.letter == 0) {
                    result.add("literal", token.literal, null);
                } else if (field.length() != 0) {
                    result.add(partName(field), value(token, local, value, year), null);
                }
            }
        }

        /** Formats a date range with shared fields, using localized interval patterns when present. / 지역 범위 패턴이 있으면 이를 사용해 날짜 범위와 공유 필드를 표시한다. */
        JsValue range(JsRealm realm, double start, double end, boolean parts) {
            LocalizedDecimal.Parts left = new LocalizedDecimal.Parts(realm, true);
            LocalizedDecimal.Parts right = new LocalizedDecimal.Parts(realm, true);
            LocalizedDecimal.Parts result = new LocalizedDecimal.Parts(realm, parts);
            partition(left, start);
            partition(right, end);
            if (left.asText().equals(right.asText())) {
                result.addAll(left, "shared");
            } else if (!appendInterval(result, start, end)) {
                String template = data.style("range", "default");
                if (template == null) {
                    template = "{0} – {1}";
                }
                appendDefaultRange(result, template, left, right);
            }
            return result.result();
        }

        /** Uses the interval skeleton matching the largest changed calendar field. / 차이가 가장 큰 달력 필드에 일치하는 범위 스켈레톤을 사용한다. */
        private boolean appendInterval(LocalizedDecimal.Parts result, double start, double end) {
            double left = zone.local(start);
            double right = zone.local(end);
            IntlCalendars.Year first = IntlCalendars.year(calendar, left);
            IntlCalendars.Year last = IntlCalendars.year(calendar, right);
            String difference = first.era != last.era ? "G" : first.value != last.value ? "y"
                    : DateMath.monthFromTime(left) != DateMath.monthFromTime(right) ? "M"
                    : DateMath.dateFromTime(left) != DateMath.dateFromTime(right) ? "d"
                    : DateMath.hourFromTime(left) != DateMath.hourFromTime(right) ? "h"
                    : DateMath.minFromTime(left) != DateMath.minFromTime(right) ? "m"
                    : DateMath.secFromTime(left) != DateMath.secFromTime(right) ? "s" : "S";
            if ("h".equals(difference) && (DateMath.hourFromTime(left) < 12) != (DateMath.hourFromTime(right) < 12)
                    && ("h12".equals(cycle) || "h11".equals(cycle))) {
                difference = "a";
            } else if ("h".equals(difference) && ("h23".equals(cycle) || "h24".equals(cycle))) {
                difference = "H";
            }
            String chosen = data.range(pattern, difference);
            if (chosen == null) {
                return false;
            }
            List<DatePatterns.Token> interval = DatePatterns.parse(chosen);
            Map<String, Integer> counts = new HashMap<String, Integer>();
            int split = interval.size();
            for (int i = 0; i < interval.size(); i++) { // 처음 반복하는 필드 위치에서 두 시점의 범위를 나눈다.
                DatePatterns.Token token = interval.get(i);
                String field = DatePatterns.field(token.letter);
                if (field.length() != 0) {
                    Integer old = counts.get(field);
                    counts.put(field, Integer.valueOf(old == null ? 1 : old.intValue() + 1));
                    if (old != null) {
                        split = Math.min(split, i);
                    }
                }
            }
            if (split == interval.size() || !counts.keySet().containsAll(DatePatterns.fields(pattern).keySet())) {
                return false;
            }
            Set<String> seen = new HashSet<String>();
            String precedingSource = "shared";
            for (int i = 0; i < interval.size(); i++) { // 양쪽에 있는 필드에 시작·끝 출처를 붙이고 나머지는 공유한다.
                DatePatterns.Token token = interval.get(i);
                String field = DatePatterns.field(token.letter);
                if (token.letter == 0) {
                    String source = "shared";
                    if (i + 1 < interval.size()) {
                        String next = DatePatterns.field(interval.get(i + 1).letter);
                        if (counts.containsKey(next) && counts.get(next).intValue() > 1) {
                            String nextSource = seen.contains(next) ? "endRange" : "startRange";
                            if (nextSource.equals(precedingSource)) {
                                source = nextSource;
                            }
                        }
                    }
                    result.add("literal", token.literal, null, source);
                } else if (field.length() != 0) {
                    boolean unique = counts.get(field).intValue() == 1;
                    boolean fromStart = seen.add(field);
                    DatePatterns.Token adjusted = intervalWidth(token, field);
                    precedingSource = unique ? "shared" : fromStart ? "startRange" : "endRange";
                    result.add(partName(field), value(adjusted, fromStart ? left : right, fromStart ? start : end,
                            fromStart ? first : last), null, precedingSource);
                }
            }
            return true;
        }

        /** Returns the public part name for a pattern field. / 패턴 필드의 공개 부분 이름을 반환한다. */
        private static String partName(String field) {
            return "fractionalSecondDigits".equals(field) ? "fractionalSecond" : field;
        }

        /** Applies the formatter's explicit display width to compatible range fields. / 호환 범위 필드에 서식기의 명시 표시 너비를 적용한다. */
        private DatePatterns.Token intervalWidth(DatePatterns.Token token, String field) {
            for (DatePatterns.Token original : pattern) { // 원 패턴의 대응 필드가 있으면 같은 표시 너비를 사용한다.
                if (field.equals(DatePatterns.field(original.letter))) {
                    return new DatePatterns.Token("hour".equals(field) ? original.letter : token.letter, original.width);
                }
            }
            return token;
        }

        /** Writes the endpoints in the order required by the locale's fallback template. / 로케일의 기본 템플릿 순서대로 두 끝값을 쓴다. */
        private static void appendDefaultRange(LocalizedDecimal.Parts result, String template, LocalizedDecimal.Parts left,
                LocalizedDecimal.Parts right) {
            int from = 0;
            for (int i = 0; i < template.length() - 2; i++) { // 조합 템플릿의 두 자리 표시자를 각 끝값으로 바꾼다.
                if (template.charAt(i) == '{' && template.charAt(i + 2) == '}') {
                    char index = template.charAt(i + 1);
                    if (index == '0' || index == '1') {
                        result.add("literal", template.substring(from, i), null, "shared");
                        result.addAll(index == '0' ? left : right, index == '0' ? "startRange" : "endRange");
                        from = i + 3;
                        i += 2;
                    }
                }
            }
            result.add("literal", template.substring(from), null, "shared");
        }

        /** Formats one LDML pattern field using DateMath and localized symbols. / DateMath와 지역 기호로 LDML 패턴 필드 하나를 표시한다. */
        private String value(DatePatterns.Token token, double local, double utc, IntlCalendars.Year year) {
            int width = token.width;
            int hour = (int) DateMath.hourFromTime(local);
            switch (token.letter) {
            case 'G':
                return symbol(data.era(width == 5 ? "eranarrow" : width == 4 ? "eranames" : "eraabbr", year.era, year.gregorianEra),
                        year.era > 0 ? "AD" : "BC");
            case 'y': case 'u': case 'U': case 'r':
                if ("japanese".equals(calendar) && !year.gregorianEra && year.value == 1 && width == 1 && "ja".equals(javaLocale.getLanguage())) {
                    return "元";
                }
                return number(width == 2 ? year.value % 100 : year.value, width == 2 ? 2 : 1);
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
                String desired = token.letter == 'a' ? period : data.dayPeriod((int) DateMath.timeWithinDay(local), token.letter == 'b');
                return symbol(data.symbol("dayperiod", "format", width(width), desired),
                        symbol(data.symbol("dayperiod", "format", width(width), period), hour < 12 ? "AM" : "PM"));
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

        /** Selects the time zone name or formats its offset. / 시간대 이름을 고르거나 오프셋을 서식화한다. */
        private String zoneName(int width, double instant) {
            boolean offset = zone.fixed || "shortOffset".equals(zoneName) || "longOffset".equals(zoneName);
            boolean longName = zoneName == null ? width >= 4 : zoneName.startsWith("long");
            if (!offset) {
                if ("UTC".equals(CldrLocaleData.table("dateZoneAlias").get(LocaleIdentifier.lowerAscii(zone.id)))
                        && "en".equals(javaLocale.getLanguage())) {
                    return longName ? "Coordinated Universal Time" : "UTC";
                }
                if (zone.rules != null) {
                    boolean dst = !zoneNameIsGeneric() && zone.daylight(instant);
                    return zone.rules.getDisplayName(dst, longName ? TimeZone.LONG : TimeZone.SHORT, javaLocale);
                }
                String abbreviation = zone.abbreviation(instant);
                if (!longName && abbreviation != null && abbreviation.matches("[A-Za-z]{2,}")) {
                    return abbreviation;
                }
            }
            int minutes = zone.offset(instant) / 60000;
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

        /** Formats an integer with localized digits and a minimum width. / 정수를 지역 숫자와 최소 너비로 표시한다. */
        private String number(int value, int width) {
            String text = Integer.toString(Math.abs(value));
            if (width > text.length()) {
                text = "000000000".substring(0, Math.min(9, width - text.length())) + text;
            }
            return value < 0 ? digits.symbol("minusSign", "-") + digits.translate(text) : digits.translate(text);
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
