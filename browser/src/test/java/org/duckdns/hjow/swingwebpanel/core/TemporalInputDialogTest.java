package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Component;
import java.text.ParseException;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises the field models of the date and time dialog. / 날짜·시간 대화상자의 필드 모델을 검증한다. */
public class TemporalInputDialogTest {

    /** Creates the test suite. / 시험 스위트를 만든다. */
    public TemporalInputDialogTest() {
    }

    /** Verifies that switching year or month updates the last day in the date UI. / 날짜 UI에서 연도 또는 월을 바꾸면 마지막 날이 함께 바뀌는지 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testDateFieldsAdjustDayForTheCalendar() throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Adjusts the spinners as the UI would. / UI에서 하듯이 스피너를 조작한다. */
            public void run() {
                TemporalInputDialog dialog = new TemporalInputDialog("date", "2024-02-29");
                JSpinner year = field(dialog, "Year");
                JSpinner month = field(dialog, "Month");
                JSpinner day = field(dialog, "Day");
                Check.equal("2024-02-29", value(dialog), "leap day is selectable");
                year.setValue(Integer.valueOf(2025));
                Check.equal("2025-02-28", value(dialog), "changing to a common year clamps the day");
                month.setValue(Integer.valueOf(12));
                day.setValue(Integer.valueOf(31));
                month.setValue(Integer.valueOf(4));
                Check.equal("2025-04-30", value(dialog), "April has thirty days");
                Check.equal(Integer.valueOf(30), ((SpinnerNumberModel) day.getModel()).getMaximum(), "day spinner has the same limit");
            }
        });
    }

    /** Verifies that time fields preserve fractions and canonicalize trailing zeros. / 시간 필드는 소수부를 보존하고 뒤쪽 0을 정리하는지 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testTimeFieldsPreserveMilliseconds() throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Edits the time with the same spinners as the dialog. / 대화상자와 같은 스피너로 시간을 편집한다. */
            public void run() {
                TemporalInputDialog dialog = new TemporalInputDialog("time", "23:59:59.005");
                Check.equal("23:59:59.005", value(dialog), "three digits preserve five milliseconds");
                field(dialog, "Millisecond").setValue(Integer.valueOf(120));
                Check.equal("23:59:59.12", value(dialog), "trailing zeros are removed");
                field(dialog, "Millisecond").setValue(Integer.valueOf(0));
                field(dialog, "Second").setValue(Integer.valueOf(0));
                Check.equal("23:59", value(dialog), "zero seconds and fraction are omitted");
            }
        });
    }

    /** Verifies month, ISO week and local date-time editing without a time-zone conversion.
     * 월, ISO 주와 지역 날짜·시간을 시간대 변환 없이 편집하는지 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testMonthWeekAndLocalFields() throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Adjusts only the fields present for each input type. / 입력 타입별로 있는 필드만 조절한다. */
            public void run() {
                TemporalInputDialog month = new TemporalInputDialog("month", "0001-09");
                field(month, "Month").setValue(Integer.valueOf(10));
                Check.equal("0001-10", value(month), "the month keeps the four-digit year");
                Check.equal(4, month.getPanel().getComponentCount(), "no day or time fields in a month");
                TemporalInputDialog week = new TemporalInputDialog("week", "2020-W53");
                field(week, "Year").setValue(Integer.valueOf(2021));
                Check.equal("2021-W52", value(week), "the ISO week is limited for the new year");
                TemporalInputDialog local = new TemporalInputDialog("datetime-local", "2024-03-10T02:30:01.005");
                Check.equal("2024-03-10T02:30:01.005", value(local), "a local wall time is preserved verbatim");
                field(local, "Minute").setValue(Integer.valueOf(32));
                Check.equal("2024-03-10T02:32:01.005", value(local), "changing the minute preserves the date and fraction");
            }
        });
    }

    /** Finds a field by its UI name. / UI 이름으로 필드를 찾는다.
     * @param dialog the dialog model / 대화상자 모델
     * @param name the expected field name / 찾을 필드 이름
     * @return the spinner / 스피너 */
    private static JSpinner field(TemporalInputDialog dialog, String name) {
        // 라벨을 건너뛰고 이름이 일치하는 스피너를 찾는다.
        for (Component component : dialog.getPanel().getComponents()) {
            if (component instanceof JSpinner && name.equals(component.getName())) {
                return (JSpinner) component;
            }
        }
        throw new AssertionError(name);
    }

    /** Reads the committed value in an EDT test. / EDT의 시험에서 확정값을 읽는다.
     * @param dialog the dialog model / 대화상자 모델
     * @return its selected value / 선택값 */
    private static String value(TemporalInputDialog dialog) {
        try {
            return dialog.value();
        } catch (ParseException e) {
            throw new AssertionError(e);
        }
    }
}
