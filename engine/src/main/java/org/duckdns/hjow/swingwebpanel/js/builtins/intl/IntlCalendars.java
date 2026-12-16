package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.duckdns.hjow.swingwebpanel.js.date.DateMath;

/** Converts local proleptic Gregorian dates into supported calendar years and eras. / 지역 순행 그레고리 날짜를 지원 달력의 연도 및 시대로 변환한다. */
final class IntlCalendars {
    /** Available calendar identifiers in code-unit order. / 코드 단위 순서로 정렬한 사용 가능 달력 식별자. */
    static final String[] AVAILABLE = {"buddhist", "gregory", "iso8601", "japanese", "roc"};

    /** Lazy cache of Japanese era bounds. / 필요 시 읽는 일본력 시대 경계 표. */
    private static final class Eras {
        /** Local millisecond boundary of each CLDR Japanese era. / 각 CLDR 일본력 시대가 시작하는 지역 밀리초. */
        static final NavigableMap<Double, Era> JAPANESE = japaneseEras();

        /** Prevents instantiation of the era cache. / 시대 표 인스턴스 생성을 막는다. */
        private Eras() {
        }
    }

    /** CLDR era symbol index and its first Gregorian year. / CLDR 시대 기호 색인과 시대 첫 그레고리 연도. */
    private static final class Era {
        /** Era index in the CLDR display table. / CLDR 표시 표에서의 시대 색인. */
        final int index;
        /** Gregorian year in which the era starts. / 시대가 시작하는 그레고리 연도. */
        final int firstYear;

        /** Stores the identifying fields for an era boundary. / 시대 경계를 식별하는 필드를 저장한다. */
        Era(int index, int firstYear) {
            this.index = index;
            this.firstYear = firstYear;
        }
    }

    /** Calendar fields used to format an era and a positive corresponding year. / 시대와 양수 시대 내 연도를 표시하는 데 사용하는 달력 필드. */
    static final class Year {
        /** Calendar era image index. / 달력 시대 표시 색인. */
        final int era;
        /** The year counted from the selected era's beginning. / 선택한 시대 시작부터 계산한 연도. */
        final int value;
        /** Whether era data should use Gregorian names for a pre-era Japanese date. / 일본력 시대 시작 전 날짜에서 그레고리 시대 이름을 사용할지 여부. */
        final boolean gregorianEra;

        /** Stores the era and year without preprocessing the display width. / 표시 너비를 적용하지 않은 시대와 연도를 저장한다. */
        Year(int era, int value, boolean gregorianEra) {
            this.era = era;
            this.value = value;
            this.gregorianEra = gregorianEra;
        }
    }

    /** Prevents construction of the calendar conversion utility. / 달력 변환 도우미의 인스턴스 생성을 막는다. */
    private IntlCalendars() {
    }

    /** Checks whether a calendar is available to DateTimeFormat. / DateTimeFormat에서 달력을 사용할 수 있는지 확인한다. */
    static boolean supports(String id) {
        for (String calendar : AVAILABLE) { // 실제 변환 규칙이 있는 달력 목록만 검사한다.
            if (calendar.equals(id)) {
                return true;
            }
        }
        return false;
    }

    /** Resolves an era and a year using the selected calendar's local-day boundary. / 선택한 달력의 지역 날짜 경계를 사용해 시대와 연도를 계산한다. */
    static Year year(String calendar, double local) {
        int gregorian = (int) DateMath.yearFromTime(local);
        if ("japanese".equals(calendar)) {
            Map.Entry<Double, Era> entry = Eras.JAPANESE.floorEntry(Double.valueOf(local));
            if (entry != null) {
                Era era = entry.getValue();
                return new Year(era.index, gregorian - era.firstYear + 1, false);
            }
            return new Year(gregorian > 0 ? 1 : 0, gregorian > 0 ? gregorian : 1 - gregorian, true);
        }
        if ("buddhist".equals(calendar)) {
            return new Year(0, gregorian + 543, false);
        }
        int converted = "roc".equals(calendar) ? gregorian - 1911 : gregorian;
        return new Year(converted > 0 ? 1 : 0, converted > 0 ? converted : 1 - converted, false);
    }

    /** Reads and sorts the CLDR era boundaries by local proleptic Gregorian date. / CLDR 시대 경계를 지역 순행 그레고리 날짜 순으로 읽고 정렬한다. */
    private static NavigableMap<Double, Era> japaneseEras() {
        TreeMap<Double, Era> result = new TreeMap<Double, Era>();
        for (Map.Entry<String, String> entry : CldrLocaleData.table("dateEraStart").entrySet()) { // 각 시작일을 DateMath의 지역 일수로 바꾼다.
            if (entry.getKey().startsWith("japanese:")) {
                int index = Integer.parseInt(entry.getKey().substring("japanese:".length()));
                String[] fields = entry.getValue().split("-");
                int year = Integer.parseInt(fields[0]);
                int month = Integer.parseInt(fields[1]) - 1;
                int day = Integer.parseInt(fields[2]);
                double start = DateMath.makeDay(year, month, day) * DateMath.MS_PER_DAY;
                result.put(Double.valueOf(start), new Era(index, year));
            }
        }
        return result;
    }
}
