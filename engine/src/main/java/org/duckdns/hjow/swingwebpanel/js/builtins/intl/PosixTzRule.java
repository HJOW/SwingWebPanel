package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.duckdns.hjow.swingwebpanel.js.date.DateMath;

/** Resolves the recurring POSIX rule stored in the TZif footer. / TZif 끝에 있는 POSIX 반복 시간대 규칙을 해석한다. */
final class PosixTzRule {
    /** An alphabetic or bracketed POSIX zone abbreviation. / 문자 또는 꺾쇠 괄호 POSIX 시간대 약어. */
    private static final String NAME = "[A-Za-z]{3,}|<[A-Za-z0-9+\\-]{3,}>";
    /** A signed hours, minutes and seconds field. / 부호가 있는 시·분·초를 가진 필드. */
    private static final String TIME = "[+-]?[0-9]{1,3}(?::[0-5][0-9](?::[0-5][0-9])?)?";
    /** Time-zone footer with optional daylight offset and date rules. / 선택 일광 절약 오프셋 및 날짜 규칙이 있는 시간대 끝 데이터. */
    private static final Pattern FOOTER = Pattern.compile("(" + NAME + ")(" + TIME + ")(?:(" + NAME + ")(" + TIME
            + ")?(?:,([^,]+),([^,]+))?)?");
    /** Month-week-weekday, Julian day, or day-of-year transition selector and wall time. / 월·주·요일, 율리우스 일 또는 연도 내 일수 및 시계 시간 전환 선택자. */
    private static final Pattern TRANSITION = Pattern.compile("(M[0-9]{1,2}\\.[1-5]\\.[0-6]|J?[0-9]{1,3})(?:/(" + TIME + ")([wsugz])?)?");
    /** Standard-time data outside the daylight interval. / 일광 절약 구간 바깥에서 쓰는 표준시 자료. */
    private final TzifRules.LocalType standard;
    /** Daylight-time data in the daylight interval, or null for fixed zones. / 일광 절약 구간 자료. 고정 시간대이면 null. */
    private final TzifRules.LocalType daylight;
    /** Transition into daylight time. / 일광 절약 시간으로 전환하는 규칙. */
    private final Transition start;
    /** Transition out of daylight time. / 일광 절약 시간에서 나오는 규칙. */
    private final Transition end;

    /** Stores the offset types and transition selectors. / 오프셋 유형과 전환 선택자를 저장한다. */
    private PosixTzRule(TzifRules.LocalType standard, TzifRules.LocalType daylight, Transition start, Transition end) {
        this.standard = standard;
        this.daylight = daylight;
        this.start = start;
        this.end = end;
    }

    /** Parses a string according to the TZif POSIX footer grammar. / TZif POSIX 끝 데이터 문법에 따라 문자열을 해석한다. */
    static PosixTzRule parse(String text) {
        Matcher match = FOOTER.matcher(text);
        if (!match.matches()) {
            return null;
        }
        int standardOffset = -seconds(match.group(2));
        TzifRules.LocalType standard = new TzifRules.LocalType(standardOffset, false, name(match.group(1)));
        if (match.group(3) == null) {
            return new PosixTzRule(standard, null, null, null);
        }
        int daylightOffset = match.group(4) == null ? standardOffset + 3600 : -seconds(match.group(4));
        TzifRules.LocalType daylight = new TzifRules.LocalType(daylightOffset, true, name(match.group(3)));
        Transition start = Transition.parse(match.group(5));
        Transition end = Transition.parse(match.group(6));
        return start == null || end == null ? null : new PosixTzRule(standard, daylight, start, end);
    }

    /** Resolves the applicable type at the given epoch second. / 주어진 에포크 초에 적용할 유형을 구한다. */
    TzifRules.LocalType type(long time) {
        if (daylight == null) {
            return standard;
        }
        int year = (int) DateMath.yearFromTime((time + standard.offset) * 1000.0);
        long entering = start.epochSeconds(year, standard.offset, standard.offset);
        long leaving = end.epochSeconds(year, standard.offset, daylight.offset);
        boolean summer = entering < leaving ? time >= entering && time < leaving : time >= entering || time < leaving;
        return summer ? daylight : standard;
    }

    /** Removes brackets around an extended abbreviation. / 확장 약어 둘레의 꺾쇠 괄호를 없앤다. */
    private static String name(String token) {
        return token.charAt(0) == '<' ? token.substring(1, token.length() - 1) : token;
    }

    /** Converts a signed POSIX hours/minutes/seconds value to seconds. / 부호 있는 시·분·초 POSIX 값을 초로 바꾼다. */
    private static int seconds(String time) {
        int sign = time.startsWith("-") ? -1 : 1;
        String[] values = (time.startsWith("-") || time.startsWith("+") ? time.substring(1) : time).split(":");
        int total = Integer.parseInt(values[0]) * 3600;
        if (values.length >= 2) {
            total += Integer.parseInt(values[1]) * 60;
        }
        if (values.length == 3) {
            total += Integer.parseInt(values[2]);
        }
        return sign * total;
    }

    /** One annual transition, expressed in wall, standard or UTC time. / 시계 시간·표준시 또는 UTC로 표현한 연례 전환 하나. */
    private static final class Transition {
        /** POSIX day selector. / POSIX 날짜 선택자. */
        final String day;
        /** Offset within or near the selected day. / 선택 날짜 안 또는 근처의 밀리초 오프셋을 나타내는 초. */
        final int seconds;
        /** Clock convention or w for local wall time. / 시계 규칙. 지역 시계 시간이면 w. */
        final String clock;

        /** Stores a validated POSIX transition. / 검증한 POSIX 전환을 저장한다. */
        Transition(String day, int seconds, String clock) {
            this.day = day;
            this.seconds = seconds;
            this.clock = clock;
        }

        /** Parses an annual transition selector. / 연례 전환 선택자를 해석한다. */
        static Transition parse(String source) {
            if (source == null) {
                return null;
            }
            Matcher match = TRANSITION.matcher(source);
            if (!match.matches()) {
                return null;
            }
            String time = match.group(2);
            return new Transition(match.group(1), time == null ? 7200 : seconds(time), match.group(3) == null ? "w" : match.group(3));
        }

        /** Evaluates the selector as a UTC epoch second in the requested year. / 요청 연도의 UTC 에포크 초로 날짜 선택자를 계산한다. */
        long epochSeconds(int year, int standard, int wall) {
            double start;
            if (day.startsWith("M")) {
                String[] fields = day.substring(1).split("\\.");
                int month = Integer.parseInt(fields[0]) - 1;
                int week = Integer.parseInt(fields[1]);
                int weekday = Integer.parseInt(fields[2]);
                double first = DateMath.makeDay(year, month, 1);
                int firstWeekday = (int) DateMath.weekDay(first * DateMath.MS_PER_DAY);
                start = first + (weekday + 7 - firstWeekday) % 7 + (week - 1) * 7;
                if (start >= DateMath.makeDay(year, month + 1, 1)) {
                    start -= 7;
                }
            } else {
                boolean julian = day.startsWith("J");
                int dayNumber = Integer.parseInt(julian ? day.substring(1) : day);
                start = DateMath.dayFromYear(year) + dayNumber - (julian ? 1 : 0);
                if (julian && dayNumber >= 60 && DateMath.daysInYear(year) == 366) {
                    start++;
                }
            }
            int offset = "s".equals(clock) ? standard : "w".equals(clock) ? wall : 0;
            return (long) start * 86400L + seconds - offset;
        }
    }
}
