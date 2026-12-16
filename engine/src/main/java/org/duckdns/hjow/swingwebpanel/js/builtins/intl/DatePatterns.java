package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Selects and tokenizes LDML date and time patterns. / LDML 날짜 및 시간 패턴을 선택하고 토큰으로 나눈다. */
final class DatePatterns {
    /** Flexible interval labels in CLDR, preferring exact clock matches. / 정확한 시각 일치를 우선하는 CLDR 유연 시간대 이름. */
    private static final String[] DAY_PERIODS = {"midnight", "noon", "morning1", "morning2", "afternoon1", "afternoon2",
        "evening1", "evening2", "night1", "night2"};
    /** Calendar formatting token and its consecutive field width or literal text. / 연속 필드 너비 또는 리터럴을 가진 달력 서식 토큰. */
    static final class Token {
        /** LDML field letter, or zero for a literal. / LDML 필드 문자. 리터럴이면 0. */
        final char letter;
        /** Count of repeated field letters. / 반복하는 필드 문자 수. */
        final int width;
        /** Literal text when this is a literal token. / 리터럴 토큰이면 그 문자열. */
        final String literal;

        /** Creates a calendar field token. / 달력 필드 토큰을 만든다. */
        Token(char letter, int width) {
            this.letter = letter;
            this.width = width;
            literal = null;
        }

        /** Creates a literal token. / 리터럴 토큰을 만든다. */
        Token(String literal) {
            letter = 0;
            width = 0;
            this.literal = literal;
        }
    }

    /** Formatter locale without Unicode extensions. / 유니코드 확장을 제외한 서식기 로케일. */
    private final String locale;
    /** Calendar ID used by LDML. / LDML에서 사용하는 달력 식별자. */
    private final String calendar;

    /** Selects the locale and calendar whose patterns provide the formatting defaults. / 기본 패턴을 제공하는 로케일과 달력을 고른다. */
    DatePatterns(String locale, String calendar) {
        this.locale = locale;
        this.calendar = calendar;
    }

    /** Returns a named style pattern with Gregorian fallback for missing inherited data. / 이름 있는 스타일 패턴을 구하고 상속 자료가 없으면 그레고리력을 사용한다. */
    String style(String part, String width) {
        return calendarData("dateStylePattern", ":" + part + ":" + width);
    }

    /** Returns one calendar symbol in the requested width and context. / 요청한 너비와 문맥의 달력 기호를 구한다. */
    String symbol(String field, String context, String width, String item) {
        String suffix = ":" + field + ":" + context + ":" + width + ":" + item;
        String value = calendarData("dateSymbol", suffix);
        if (value == null && !"format".equals(context)) {
            value = calendarData("dateSymbol", ":" + field + ":format:" + width + ":" + item);
        }
        return value;
    }

    /** Returns a specific era display field. / 지정한 시대 표시 필드를 구한다. */
    String era(String field, int index, boolean gregorian) {
        String suffix = ":era:" + field + ":" + index;
        String value = gregorian ? CldrLocaleData.inherited("dateSymbol", locale, ":gregorian" + suffix) : calendarData("dateSymbol", suffix);
        if (value == null && !"eraabbr".equals(field)) {
            return era("eraabbr", index, gregorian);
        }
        return value;
    }

    /** Reads an LDML time-zone text pattern. / LDML 시간대 표시 패턴을 읽는다. */
    String zone(String field, String fallback) {
        String value = CldrLocaleData.inherited("dateZonePattern", locale, ":" + LocaleIdentifier.lowerAscii(field));
        return value == null ? fallback : value;
    }

    /** Looks up an interval pattern for the full date or time skeleton and largest difference. / 전체 날짜 또는 시간 스켈레톤과 가장 큰 차이에 맞는 범위 패턴을 찾는다. */
    String range(List<Token> tokens, String difference) {
        Map<String, String> fields = fields(tokens);
        StringBuilder skeleton = new StringBuilder();
        if (fields.containsKey("era")) {
            skeleton.append('G');
        }
        if (fields.containsKey("year")) {
            skeleton.append('y');
        }
        String month = fields.get("month");
        if (month != null) {
            append(skeleton, 'M', month.equals("long") ? 4 : month.equals("short") ? 3 : month.equals("narrow") ? 5 : 1);
        }
        if (fields.containsKey("weekday")) {
            skeleton.append('E');
        }
        if (fields.containsKey("day")) {
            skeleton.append('d');
        }
        if (fields.containsKey("hour")) {
            for (Token token : tokens) { // 시각의 주기에 맞는 스켈레톤 문자 h 또는 H를 고른다.
                if ("hour".equals(field(token.letter))) {
                    skeleton.append(isTwelveHour(token.letter) ? 'h' : 'H');
                    break;
                }
            }
        }
        if (fields.containsKey("minute")) {
            skeleton.append('m');
        }
        if (fields.containsKey("second")) {
            skeleton.append('s');
        }
        if (fields.containsKey("fractionalSecondDigits")) {
            append(skeleton, 'S', Integer.parseInt(fields.get("fractionalSecondDigits")));
        }
        if (fields.containsKey("timeZoneName")) {
            skeleton.append('v');
        }
        String result = calendarData("dateInterval", ":" + skeleton + ":" + difference);
        if (result == null && "long".equals(month)) {
            result = calendarData("dateInterval", ":" + skeleton.toString().replace("MMMM", "MMM") + ":" + difference);
        }
        return result;
    }

    /** Inherits calendar data before falling back to Gregorian symbols and patterns. / 그레고리력으로 대체하기 전에 지정 달력 자료를 상속 조회한다. */
    private String calendarData(String table, String suffix) {
        String result = CldrLocaleData.inherited(table, locale, ":" + calendar + suffix);
        if (result == null && !"gregorian".equals(calendar)) {
            result = CldrLocaleData.inherited(table, locale, ":gregorian" + suffix);
        }
        return result;
    }

    /** Joins a date and time according to the locale's date-time template. / 로케일의 날짜·시간 템플릿에 따라 날짜와 시간을 합친다. */
    String join(String date, String time, String width, boolean style) {
        if (date.length() == 0 || time.length() == 0) {
            return date + time;
        }
        String template = style ? style("join-at", width) : null;
        if (template == null) {
            template = style("join", width);
        }
        return (template == null ? "{1}, {0}" : template).replace("{1}", date).replace("{0}", time);
    }

    /** Picks the closest date or time skeleton from the requested calendar and its ancestors. / 요청 달력과 조상에서 가장 가까운 날짜 또는 시간 스켈레톤을 고른다. */
    String best(Map<String, String> requested, char hour) {
        if (requested.isEmpty()) {
            return "";
        }
        if (requested.size() == 1 && requested.containsKey("dayPeriod")) {
            return adjust("B", requested, hour);
        }
        if (requested.size() == 1 && requested.containsKey("fractionalSecondDigits")) {
            return adjust("S", requested, hour);
        }
        Map<String, String> all = CldrLocaleData.table("dateSkeleton");
        String winner = null;
        int best = Integer.MIN_VALUE;
        String localeKey = LocaleIdentifier.lowerAscii(locale);
        int inheritance = 0;
        while (localeKey != null) { // 로케일 상속 순서로 후보를 대조하고 동점이면 더 구체적인 패턴을 사용한다.
            String prefix = localeKey + ":" + calendar + ":";
            String fallback = localeKey + ":gregorian:";
            for (Map.Entry<String, String> item : all.entrySet()) { // 대상 로케일과 달력의 후보만 채점한다.
                String key = item.getKey();
                if (key.startsWith(prefix) || key.startsWith(fallback)) {
                    String candidate = item.getValue();
                    Map<String, String> fields = fields(parse(candidate));
                    int score = score(requested, fields, hour, candidate) * 20 - inheritance - (key.startsWith(prefix) ? 0 : 8);
                    if (score > best) {
                        best = score;
                        winner = candidate;
                    }
                }
            }
            inheritance++;
            localeKey = CldrLocaleData.parent(localeKey, false);
        }
        return adjust(winner == null ? "" : winner, requested, hour);
    }

    /** Scores removed, added and width-different fields using basic format matching penalties. / 기본 서식 일치의 벌점으로 빠진·추가된·너비가 다른 필드를 평가한다. */
    private static int score(Map<String, String> requested, Map<String, String> fields, char hour, String candidate) {
        int score = 0;
        for (Map.Entry<String, String> entry : requested.entrySet()) { // 요청 필드가 없는 후보에는 큰 벌점을 준다.
            String value = fields.get(entry.getKey());
            score -= value == null ? "timeZoneName".equals(entry.getKey()) || "fractionalSecondDigits".equals(entry.getKey()) ? 5 : 120
                    : value.equals(entry.getValue()) ? 0 : 3;
        }
        for (String field : fields.keySet()) { // 12시간 표시의 자동 dayPeriod는 추가 필드로 세지 않는다.
            if (!requested.containsKey(field) && !("dayPeriod".equals(field) && requested.containsKey("hour") && isTwelveHour(hour))) {
                score -= 20;
            }
        }
        if (requested.containsKey("hour")) {
            for (Token token : parse(candidate)) { // h·K와 H·k의 시간 계열이 다르면 다른 후보를 우선한다.
                if ("hour".equals(field(token.letter)) && isTwelveHour(token.letter) != isTwelveHour(hour)) {
                    score -= 40;
                }
                if ((token.letter == 'b' || token.letter == 'B') && !requested.containsKey("dayPeriod")
                        || token.letter == 'a' && requested.containsKey("dayPeriod")) {
                    score -= 10;
                }
            }
        }
        return score;
    }

    /** Rewrites selected field widths and inserts requested fractional seconds or zone names. / 선택 필드 너비를 고치고 요청한 소수 초·시간대 이름을 넣는다. */
    String adjust(String pattern, Map<String, String> requested, char hour) {
        StringBuilder result = new StringBuilder();
        List<Token> tokens = parse(pattern);
        Map<String, String> present = fields(tokens);
        for (int i = 0; i < tokens.size(); i++) { // 인용 리터럴을 보존하며 필드 너비와 시간 주기를 맞춘다.
            Token token = tokens.get(i);
            String name = field(token.letter);
            String width = requested.get(name);
            if (token.letter == 0) {
                quote(result, token.literal);
            } else if ("hour".equals(name)) {
                append(result, hour, width != null && "2-digit".equals(width) ? 2 : token.width);
            } else if (width != null && name.matches("minute|second") && (present.containsKey("hour")
                    || present.containsKey("minute") && present.containsKey("second"))) {
                append(result, token.letter, Math.max(2, token.width));
            } else if (width != null) {
                append(result, token.letter, fieldWidth(name, width, token.width));
            } else {
                append(result, token.letter, token.width);
            }
            if ("second".equals(name) && !present.containsKey("fractionalSecondDigits") && requested.containsKey("fractionalSecondDigits")) {
                result.append('F');
                append(result, 'S', Integer.parseInt(requested.get("fractionalSecondDigits")));
            }
        }
        if (!present.containsKey("timeZoneName") && requested.containsKey("timeZoneName")) {
            result.append(requested.get("timeZoneName").startsWith("long") ? " zzzz" : " z");
        }
        return result.toString();
    }

    /** Resolves the flexible CLDR day period of a local clock instant. / 지역 시계 시점의 유연한 CLDR 하루 시간대를 결정한다. */
    String dayPeriod(int millisOfDay, boolean exactOnly) {
        String tag = LocaleIdentifier.lowerAscii(locale);
        while (tag != null) { // 더 구체적인 로케일에 일치하는 시간대 규칙을 우선한다.
            Map<String, String> rules = CldrLocaleData.table("dateDayPeriodRule");
            for (int i = 0; i < (exactOnly ? 2 : DAY_PERIODS.length); i++) { // 자정과 정오의 정확한 시각은 범위보다 먼저 평가한다.
                String period = DAY_PERIODS[i];
                String rule = rules.get(tag + ":" + period);
                if (rule != null) {
                    int slash = rule.indexOf('/');
                    if (slash < 0) {
                        if (millisOfDay == clock(rule)) {
                            return period;
                        }
                    } else {
                        int from = clock(rule.substring(0, slash));
                        int before = clock(rule.substring(slash + 1));
                        boolean contains = from < before ? millisOfDay >= from && millisOfDay < before : millisOfDay >= from || millisOfDay < before;
                        if (contains) {
                            return period;
                        }
                    }
                }
            }
            tag = CldrLocaleData.parent(tag, false);
        }
        return millisOfDay < 43200000 ? "am" : "pm";
    }

    /** Converts a pinned CLDR clock boundary to milliseconds within the day. / 고정 CLDR 시계 경계를 하루 내 밀리초 값으로 바꾼다. */
    private static int clock(String source) {
        String[] parts = source.split(":");
        return Integer.parseInt(parts[0]) * 3600000 + Integer.parseInt(parts[1]) * 60000
                + (parts.length > 2 ? Integer.parseInt(parts[2]) * 1000 : 0);
    }

    /** Converts an ECMA-402 display width to a field's LDML run length. / ECMA-402 표시 너비를 필드의 LDML 반복 길이로 바꾼다. */
    private static int fieldWidth(String field, String width, int fallback) {
        if ("fractionalSecondDigits".equals(field)) {
            return Integer.parseInt(width);
        }
        if ("timeZoneName".equals(field)) {
            return width.startsWith("long") ? 4 : 1;
        }
        if ("month".equals(field) || "year".equals(field) || "day".equals(field) || "minute".equals(field) || "second".equals(field)) {
            if ("numeric".equals(width)) {
                return 1;
            }
            if ("2-digit".equals(width)) {
                return 2;
            }
        }
        if (field.matches("weekday|era|month|dayPeriod")) {
            return "narrow".equals(width) ? 5 : "long".equals(width) ? 4 : 3;
        }
        return fallback;
    }

    /** Maps parsed pattern fields to ECMA-402 option names and widths. / 파싱한 패턴 필드를 ECMA-402 옵션 이름과 너비에 대응시킨다. */
    static Map<String, String> fields(List<Token> tokens) {
        Map<String, String> result = new LinkedHashMap<String, String>();
        for (Token token : tokens) { // 같은 종류가 반복되면 마지막 서식 너비를 저장한다.
            String name = field(token.letter);
            if (name.length() != 0) {
                int width = token.width;
                String value = "fractionalSecondDigits".equals(name) ? Integer.toString(width)
                        : name.matches("dayPeriod|weekday|era") || "month".equals(name) && width > 2
                        ? width == 5 ? "narrow" : width == 4 ? "long" : "short"
                        : "timeZoneName".equals(name) ? width >= 4 ? "long" : "short" : width == 2 ? "2-digit" : "numeric";
                result.put(name, value);
            }
        }
        return result;
    }

    /** Maps an LDML pattern letter to its DateTimeFormat part. / LDML 패턴 문자를 DateTimeFormat 서식 부분에 대응시킨다. */
    static String field(char letter) {
        switch (letter) {
        case 'G': return "era";
        case 'y': case 'u': case 'U': case 'r': return "year";
        case 'M': case 'L': return "month";
        case 'd': return "day";
        case 'E': case 'e': case 'c': return "weekday";
        case 'a': case 'b': case 'B': return "dayPeriod";
        case 'h': case 'H': case 'k': case 'K': return "hour";
        case 'm': return "minute";
        case 's': return "second";
        case 'S': return "fractionalSecondDigits";
        case 'O': case 'z': case 'v': case 'V': case 'X': case 'x': case 'Z': return "timeZoneName";
        default: return "";
        }
    }

    /** Parses quoted LDML literals and repeat-count pattern runs. / 인용된 LDML 리터럴과 반복하는 패턴 문자를 해석한다. */
    static List<Token> parse(String pattern) {
        List<Token> result = new ArrayList<Token>();
        StringBuilder literal = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < pattern.length(); index++) { // 인용부의 ASCII 문자와 실제 서식 문자를 구분한다.
            char letter = pattern.charAt(index);
            if (letter == '\'') {
                if (index + 1 < pattern.length() && pattern.charAt(index + 1) == '\'') {
                    literal.append(letter);
                    index++;
                } else {
                    quoted = !quoted;
                }
            } else if (!quoted && (letter >= 'A' && letter <= 'Z' || letter >= 'a' && letter <= 'z')) {
                if (literal.length() != 0) {
                    result.add(new Token(literal.toString()));
                    literal.setLength(0);
                }
                int end = index + 1;
                while (end < pattern.length() && pattern.charAt(end) == letter) { // 한 필드에 연속으로 반복하는 문자를 셈한다.
                    end++;
                }
                result.add(new Token(letter, end - index));
                index = end - 1;
            } else {
                literal.append(letter);
            }
        }
        if (literal.length() != 0) {
            result.add(new Token(literal.toString()));
        }
        return result;
    }

    /** Returns true for the two twelve-hour LDML fields. / 두 12시간 LDML 필드인지 판단한다. */
    static boolean isTwelveHour(char letter) {
        return letter == 'h' || letter == 'K';
    }

    /** Appends a repeated field. / 반복 필드를 추가한다. */
    private static void append(StringBuilder result, char letter, int count) {
        for (int i = 0; i < count; i++) { // 요청한 너비만큼 필드 문자를 반복한다.
            result.append(letter);
        }
    }

    /** Quotes literal text for round-tripping through the LDML parser. / LDML 파서로 돌려 읽을 수 있게 리터럴을 인용한다. */
    private static void quote(StringBuilder result, String literal) {
        result.append('\'').append(literal.replace("'", "''")).append('\'');
    }
}
