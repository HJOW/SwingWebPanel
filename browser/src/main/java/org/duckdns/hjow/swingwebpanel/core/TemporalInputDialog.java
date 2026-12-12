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

    /** Whether the fields represent a date. 필드가 날짜를 나타내면 true. */
    private final boolean date;

    /** Whether to use Korean labels. 한국어 라벨을 사용하면 true. */
    private final boolean korean = "ko".equals(Locale.getDefault().getLanguage());

    /** Year or hour. 연도 또는 시. */
    private final JSpinner first;

    /** Month or minute. 월 또는 분. */
    private final JSpinner second;

    /** Day of the month or seconds. 날짜의 일 또는 초. */
    private final JSpinner third;

    /** Millisecond editor, present only for a time. 시간에만 사용하는 밀리초 편집기. */
    private final JSpinner millis;

    /** Creates the fields with the input's canonical value or the local date or time. / 입력의 표준값이나 현지 날짜·시간으로 필드를 만든다.
     * @param date true for date and false for time / 날짜이면 true, 시간이면 false
     * @param value the current canonical value or an empty string / 현재 표준값 또는 빈 문자열 */
    TemporalInputDialog(boolean date, String value) {
        this.date = date;
        Calendar now = Calendar.getInstance();
        if (date) {
            String[] parts = value.split("-");
            int year = parts.length == 3 ? Integer.parseInt(parts[0]) : now.get(Calendar.YEAR);
            int month = parts.length == 3 ? Integer.parseInt(parts[1]) : now.get(Calendar.MONTH) + 1;
            int day = parts.length == 3 ? Integer.parseInt(parts[2]) : now.get(Calendar.DAY_OF_MONTH);
            first = field("Year", "연도", year, 1, (int) DateTimeSyntax.MAX_YEAR, "0000");
            second = field("Month", "월", month, 1, 12, "00");
            third = field("Day", "일", day, 1, DateTimeSyntax.daysInMonth(year, month), "00");
            millis = null;
            ChangeListener monthChange = new ChangeListener() {
                /** Limits the day when the selected month or year changes. / 선택한 월이나 연도가 바뀌면 일을 제한한다.
                 * @param event the change / 변경 이벤트 */
                public void stateChanged(ChangeEvent event) {
                    int max = DateTimeSyntax.daysInMonth(number(first), number(second));
                    SpinnerNumberModel dayModel = (SpinnerNumberModel) third.getModel();
                    int day = dayModel.getNumber().intValue();
                    dayModel.setMaximum(Integer.valueOf(max));
                    if (day > max) {
                        dayModel.setValue(Integer.valueOf(max));
                    }
                }
            };
            first.addChangeListener(monthChange);
            second.addChangeListener(monthChange);
        } else {
            Long parsed = DateTimeSyntax.parseTime(value);
            long time = parsed == null ? (now.get(Calendar.HOUR_OF_DAY) * 60L + now.get(Calendar.MINUTE)) * 60000L : parsed.longValue();
            first = field("Hour", "시", (int) (time / 3600000L), 0, 23, "00");
            second = field("Minute", "분", (int) (time / 60000L % 60), 0, 59, "00");
            third = field("Second", "초", (int) (time / 1000L % 60), 0, 59, "00");
            millis = field("Millisecond", "밀리초", (int) (time % 1000), 0, 999, "000");
        }
    }

    /** Shows the editor and returns the chosen value. / 편집기를 표시하고 선택한 값을 돌려준다.
     * @param owner the component under the dialog / 대화상자 아래의 컴포넌트
     * @param type date or time / 날짜 또는 시간
     * @param current the current input value / 현재 입력값
     * @return the chosen canonical value, or null when cancelled / 선택한 표준값. 취소하면 null */
    static String choose(Component owner, String type, String current) {
        if (GraphicsEnvironment.isHeadless()) {
            return null;
        }
        boolean date = "date".equals(type);
        TemporalInputDialog dialog = new TemporalInputDialog(date, current);
        String title = date ? (dialog.korean ? "날짜 선택" : "Choose date") : (dialog.korean ? "시간 선택" : "Choose time");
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
        first.commitEdit();
        second.commitEdit();
        third.commitEdit();
        if (date) {
            return padded(number(first), 4) + '-' + padded(number(second), 2) + '-' + padded(number(third), 2);
        }
        millis.commitEdit();
        long time = number(first) * 3600000L + number(second) * 60000L + number(third) * 1000L + number(millis);
        return DateTimeSyntax.formatTime(time);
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
