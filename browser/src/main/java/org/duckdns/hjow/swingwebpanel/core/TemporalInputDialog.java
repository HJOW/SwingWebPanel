package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.text.ParseException;
import java.util.Calendar;
import java.util.Locale;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.duckdns.hjow.swingwebpanel.dom.html.DateTimeSyntax;

/**
 * Swing editor for a date or time independent of a time zone. It uses the system clock only to seed an empty control.
 * <p>
 * 시간대와 독립적인 날짜 또는 시간용 Swing 편집기. 빈 입력의 초깃값에만 시스템 시계를 사용한다.
 */
final class TemporalInputDialog {

    /** The fields and their labels. 필드와 해당 라벨. */
    private final JPanel panel = new JPanel(new GridLayout(0, 2, 8, 4));

    /** Whether to use Korean labels. 한국어 라벨을 사용하면 true. */
    private final boolean korean = "ko".equals(Locale.getDefault().getLanguage());

    /** The calendar fields, if the input has a date part. 입력에 날짜 부분이 있으면 그 달력 필드. */
    private final DateFields date;

    /** The clock fields, if the input has a time part. 입력에 시간 부분이 있으면 그 시계 필드. */
    private final TimeFields time;

    /** Creates the fields with the input's canonical value or the local date or time. / 입력의 표준값이나 현지 날짜·시간으로 필드를 만든다.
     * @param type the temporal input type / 날짜·시간 계열의 입력 타입
     * @param value the current canonical value or an empty string / 현재 표준값 또는 빈 문자열 */
    TemporalInputDialog(String type, String value) {
        Calendar now = Calendar.getInstance();
        int separator = value.indexOf('T');
        String dayValue = separator < 0 ? value : value.substring(0, separator);
        String timeValue = value.substring(separator + 1);
        date = "time".equals(type) ? null : new DateFields(type, dayValue, now);
        time = "time".equals(type) || "datetime-local".equals(type) ? new TimeFields(timeValue, now) : null;
    }

    /** Shows the editor and returns the chosen value. / 편집기를 표시하고 선택한 값을 돌려준다.
     * @param owner the component under the dialog / 대화상자 아래의 컴포넌트
     * @param type the temporal input type / 날짜·시간 계열의 입력 타입
     * @param current the current input value / 현재 입력값
     * @return the chosen canonical value, or null when cancelled / 선택한 표준값. 취소하면 null */
    static String choose(Component owner, String type, String current) {
        if (GraphicsEnvironment.isHeadless()) {
            return null;
        }
        TemporalInputDialog dialog = new TemporalInputDialog(type, current);
        String title = dialog.title(type);
        Component window = SwingUtilities.getWindowAncestor(owner);
        // 확정 시 입력을 파싱하고 올바르지 않으면 값을 고칠 수 있게 편집기를 다시 연다.
        while (JOptionPane.showConfirmDialog(window, dialog.getPanel(), title, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                return dialog.value();
            } catch (ParseException e) {
                String message = dialog.korean ? "각 필드의 입력 범위를 확인하세요." : "Check the value in each field.";
                JOptionPane.showMessageDialog(window, message, title, JOptionPane.WARNING_MESSAGE);
            }
        }
        return null;
    }

    /** Returns the dialog title for the fields it contains. / 대화상자에 들어 있는 필드에 맞는 제목을 반환한다.
     * @param type the temporal input type / 날짜·시간 계열의 입력 타입
     * @return the title / 제목 */
    private String title(String type) {
        if ("week".equals(type)) {
            return korean ? "주 선택" : "Choose week";
        }
        if ("month".equals(type)) {
            return korean ? "월 선택" : "Choose month";
        }
        if ("time".equals(type)) {
            return korean ? "시간 선택" : "Choose time";
        }
        return "datetime-local".equals(type) ? (korean ? "날짜 및 시간 선택" : "Choose date and time") : (korean ? "날짜 선택" : "Choose date");
    }

    /** Returns the form fields for the confirmation dialog. / 확인 대화상자에 넣을 폼 필드를 반환한다.
     * @return the panel of labelled controls / 라벨을 붙인 컨트롤 패널 */
    JPanel getPanel() {
        return panel;
    }

    /** Adds a labelled numeric field. / 라벨이 있는 숫자 필드를 추가한다.
     * @param english the English label / 영어 라벨
     * @param translated the Korean label / 한국어 라벨
     * @param value the starting number / 시작 수치
     * @param min the smallest number / 최솟값
     * @param max the largest number / 최댓값
     * @param pattern the editor's padding format / 편집기의 자릿수 서식
     * @return the control added to the panel / 패널에 추가한 컨트롤 */
    private JSpinner field(String english, String translated, int value, int min, int max, String pattern) {
        JSpinner spin = new JSpinner(new SpinnerNumberModel(value, min, max, 1));
        spin.setEditor(new JSpinner.NumberEditor(spin, pattern));
        String text = korean ? translated : english;
        JLabel label = new JLabel(text);
        label.setLabelFor(spin);
        spin.setName(english);
        spin.getAccessibleContext().setAccessibleName(text);
        panel.add(label);
        panel.add(spin);
        return spin;
    }

    /** Returns the value of a numeric editor. / 숫자 편집기의 값을 반환한다.
     * @param spin the editor / 편집기
     * @return its current integer / 현재 정수 */
    private static int number(JSpinner spin) {
        return ((Number) spin.getValue()).intValue();
    }

    /** Returns the committed HTML date or time string. / 확정한 HTML 표준 날짜 또는 시간 문자열을 반환한다.
     * @return the canonical value / 표준값
     * @throws ParseException if a number cannot be committed / 수치를 확정할 수 없으면 */
    String value() throws ParseException {
        if (date == null) {
            return time.value();
        }
        String calendar = date.value();
        return time == null ? calendar : calendar + 'T' + time.value();
    }

    /** Date, month, or ISO week fields. / 날짜, 월, 또는 ISO 주의 필드. */
    private final class DateFields implements ChangeListener {

        /** Year selector. 연도 선택기. */
        private final JSpinner year;

        /** Month selector if the input uses a month. 월을 쓰는 입력의 월 선택기. */
        private final JSpinner month;

        /** Day selector if the input uses a day. 일을 쓰는 입력의 일 선택기. */
        private final JSpinner day;

        /** ISO week selector if the input uses a week. 주를 쓰는 입력의 ISO 주 선택기. */
        private final JSpinner week;

        /** Creates the date fields for the input. / 입력 타입에 맞는 날짜 필드를 만든다.
         * @param type the temporal input type / 날짜·시간 계열의 입력 타입
         * @param value the current date part / 현재 값의 날짜 부분
         * @param now the local clock to seed empty fields / 빈 필드의 초깃값이 될 현지 시계 */
        DateFields(String type, String value, Calendar now) {
            boolean useWeek = "week".equals(type);
            if (useWeek && value.length() == 0) {
                long zone = now.get(Calendar.ZONE_OFFSET) + now.get(Calendar.DST_OFFSET);
                value = DateTimeSyntax.formatWeek(now.getTimeInMillis() + zone);
            }
            String[] parts = value.split("-");
            int initialYear = parts.length >= 2 ? Integer.parseInt(parts[0]) : now.get(Calendar.YEAR);
            year = field("Year", "연도", initialYear, 1, (int) DateTimeSyntax.MAX_YEAR, "0000");
            if (useWeek) {
                month = null;
                day = null;
                week = field("Week", "주", Integer.parseInt(parts[1].substring(1)), 1, DateTimeSyntax.weeksInYear(initialYear), "00");
            } else {
                week = null;
                int initialMonth = parts.length >= 2 ? Integer.parseInt(parts[1]) : now.get(Calendar.MONTH) + 1;
                month = field("Month", "월", initialMonth, 1, 12, "00");
                int initialDay = parts.length == 3 ? Integer.parseInt(parts[2]) : now.get(Calendar.DAY_OF_MONTH);
                day = "month".equals(type) ? null : field("Day", "일", initialDay, 1, DateTimeSyntax.daysInMonth(initialYear, initialMonth), "00");
                if (day != null) {
                    month.addChangeListener(this);
                }
            }
            if (day != null || week != null) {
                year.addChangeListener(this);
            }
        }

        /** Updates the day or week limit after month or year changes. / 월 또는 연도가 바뀌면 일이나 주의 최댓값을 변경한다.
         * @param event the change event / 변경 이벤트 */
        public void stateChanged(ChangeEvent event) {
            JSpinner last = week == null ? day : week;
            int max = week == null ? DateTimeSyntax.daysInMonth(number(year), number(month)) : DateTimeSyntax.weeksInYear(number(year));
            SpinnerNumberModel model = (SpinnerNumberModel) last.getModel();
            model.setMaximum(Integer.valueOf(max));
            if (number(last) > max) {
                model.setValue(Integer.valueOf(max));
            }
        }

        /** Commits and formats the date portion. / 날짜 부분을 확정하고 표준 문자열로 만든다.
         * @return the date string / 날짜 문자열
         * @throws ParseException if a field has invalid text / 필드에 잘못된 글이 있으면 */
        String value() throws ParseException {
            year.commitEdit();
            String prefix = padded(number(year), 4) + '-';
            if (week != null) {
                week.commitEdit();
                return prefix + 'W' + padded(number(week), 2);
            }
            month.commitEdit();
            String monthValue = prefix + padded(number(month), 2);
            if (day == null) {
                return monthValue;
            }
            day.commitEdit();
            return monthValue + '-' + padded(number(day), 2);
        }
    }

    /** The hour, minute, second, and millisecond fields. / 시, 분, 초와 밀리초 필드. */
    private final class TimeFields {

        /** Hour selector. 시 선택기. */
        private final JSpinner hour;

        /** Minute selector. 분 선택기. */
        private final JSpinner minute;

        /** Second selector. 초 선택기. */
        private final JSpinner second;

        /** Millisecond selector. 밀리초 선택기. */
        private final JSpinner millis;

        /** Creates time fields with the current time part or the local clock. / 현재 값의 시간 부분 또는 현지 시계 값으로 시간 필드를 만든다.
         * @param value the current time part / 현재 값의 시간 부분
         * @param now the local clock / 현지 시계 */
        TimeFields(String value, Calendar now) {
            Long parsed = DateTimeSyntax.parseTime(value);
            long start = parsed == null ? (now.get(Calendar.HOUR_OF_DAY) * 60L + now.get(Calendar.MINUTE)) * 60000L : parsed.longValue();
            hour = field("Hour", "시", (int) (start / 3600000L), 0, 23, "00");
            minute = field("Minute", "분", (int) (start / 60000L % 60), 0, 59, "00");
            second = field("Second", "초", (int) (start / 1000L % 60), 0, 59, "00");
            millis = field("Millisecond", "밀리초", (int) (start % 1000), 0, 999, "000");
        }

        /** Commits and formats the clock portion. / 시간 부분을 확정하고 표준 문자열로 만든다.
         * @return the time string / 시간 문자열
         * @throws ParseException if a field has invalid text / 필드에 잘못된 글이 있으면 */
        String value() throws ParseException {
            hour.commitEdit();
            minute.commitEdit();
            second.commitEdit();
            millis.commitEdit();
            long clock = number(hour) * 3600000L + number(minute) * 60000L + number(second) * 1000L + number(millis);
            return DateTimeSyntax.formatTime(clock);
        }
    }

    /** Pads a nonnegative number to the requested minimum width. / 음이 아닌 수에 최소 자릿수까지 0을 채운다.
     * @param value the number / 수치
     * @param width the minimum width / 최소 자릿수
     * @return the decimal string / 10진 문자열 */
    private static String padded(int value, int width) {
        String text = Integer.toString(value);
        return text.length() < width ? "0000".substring(0, width - text.length()) + text : text;
    }
}
