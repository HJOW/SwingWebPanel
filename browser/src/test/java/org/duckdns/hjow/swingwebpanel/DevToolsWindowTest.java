package org.duckdns.hjow.swingwebpanel;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComboBox;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JList;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.ConsoleEvent.Level;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises the developer tools window and console on the actual Swing event queue. / 실제 Swing 이벤트 큐에서 개발자 도구 창과 콘솔을 검증한다. */
public final class DevToolsWindowTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public DevToolsWindowTest() {
    }

    /** Validates open, close, disposal, console filtering and log preservation. / 열기·닫기·폐기와 콘솔 필터 및 로그 보존을 검증한다.
     * @throws Exception if EDT operations fail / EDT 작업이 실패하면 */
    public void testWindowLifecycleAndConsoleFilters() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            Check.skip("Opening a real diagnostic window requires a display.");
        }
        final Host browser = new Host();
        final List<Boolean> visibility = new ArrayList<Boolean>();
        browser.addPropertyChangeListener(SwingWebPanel.PROPERTY_DEV_TOOLS_OPEN, new PropertyChangeListener() {
            /** Records visibility notifications on the EDT. / EDT의 창 표시 알림을 기록한다.
             * @param event visibility change / 창 표시 변경 */
            public void propertyChange(PropertyChangeEvent event) {
                Check.isTrue(SwingUtilities.isEventDispatchThread(), "window notifications are delivered on Swing");
                visibility.add((Boolean) event.getNewValue());
            }
        });
        try {
            browser.openDevTools();
            browser.openDevTools();
            flushEdt();
            Check.isTrue(browser.isDevToolsOpen(), "the developer window opened");
            Check.equal(1, browser.windows, "repeated opens reuse the dialog");
            Check.equal(1, browser.getConsoleListeners().length, "only the active console subscribes");
            browser.setContent("<script>console.log('first message'); console.warn('warning message')</script>", "text/html");
            awaitRows(browser, 2);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Filters the actual Swing list by level and text. / 실제 Swing 목록을 수준과 텍스트로 필터링한다. */
                public void run() {
                    JComboBox level = (JComboBox) named(browser.dialog, "devtools-console-level");
                    JTextField filter = (JTextField) named(browser.dialog, "devtools-console-search");
                    level.setSelectedItem(Level.WARN);
                    Check.equal(1, rows(browser), "level filter");
                    filter.setText("first");
                    Check.equal(0, rows(browser), "search combines with the level");
                    filter.setText("WARNING");
                    Check.equal(1, rows(browser), "search ignores case");
                    ((JCheckBox) named(browser.dialog, "devtools-console-preserve")).setSelected(true);
                    level.setSelectedIndex(0);
                    filter.setText("");
                }
            });
            browser.setContent("<script>console.info('another page')</script>", "text/html");
            awaitRows(browser, 3);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Restores per-navigation console clearing. / 탐색별 콘솔 지우기를 복원한다. */
                public void run() {
                    ((JCheckBox) named(browser.dialog, "devtools-console-preserve")).setSelected(false);
                }
            });
            browser.setContent("<script>console.log('latest')</script>", "text/html");
            awaitRows(browser, 1);
            browser.clean();
            flushEdt();
            Check.isTrue(browser.isDevToolsOpen(), "clean keeps the window open");
            awaitRows(browser, 0);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Hides the modeless window through Swing. / Swing으로 비모달 창을 숨긴다. */
                public void run() {
                    browser.dialog.setVisible(false);
                }
            });
            flushEdt();
            Check.isTrue(!browser.isDevToolsOpen(), "a hidden window closes the inspection");
            Check.equal(0, browser.getConsoleListeners().length, "closing removes its listener");
            browser.openDevTools();
            flushEdt();
            Check.equal(2, browser.windows, "opening again starts a fresh window");
            awaitRows(browser, 0);
            browser.closeDevTools();
            flushEdt();
            Check.equal(4, visibility.size(), "each open and close fires once");
            browser.openDevTools();
            flushEdt();
            browser.dispose();
            flushEdt();
            Check.isTrue(!browser.dialog.isDisplayable() && !browser.isDevToolsOpen(), "disposal releases the dialog");
            Check.equal(0, browser.getConsoleListeners().length, "disposal releases the console listener");
        } finally {
            browser.dispose();
        }
    }

    /** Checks that headless operation still permits normal browser use. / 헤드리스에서도 일반 브라우저 동작을 할 수 있는지 확인한다. */
    public void testHeadlessOpenIsHarmless() {
        if (!GraphicsEnvironment.isHeadless()) {
            Check.skip("Run with -Djava.awt.headless=true for the headless scenario.");
        }
        Host browser = new Host();
        try {
            browser.openDevTools();
            Check.isTrue(!browser.isDevToolsOpen(), "there is no inspection window without a display");
            Check.equal(0, browser.windows, "the host window factory was not called");
        } finally {
            browser.dispose();
        }
    }

    /** Finds a component by its diagnostic name. / 진단 이름으로 컴포넌트를 찾는다.
     * @param root root component / 루트 컴포넌트
     * @param name expected name / 기대 이름
     * @return found component or null / 찾은 컴포넌트 또는 null */
    private static Component named(Component root, String name) {
        if (name.equals(root.getName())) {
            return root;
        }
        if (root instanceof Container) {
            // Swing 자식 트리에서 지정한 이름을 찾는다.
            for (Component child : ((Container) root).getComponents()) {
                Component found = named(child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** Inspects the filtered Swing model on the EDT. / EDT에서 필터가 적용된 Swing 모델을 검사한다.
     * @param browser test component / 시험 컴포넌트
     * @return row count / 행 수 */
    private static int rows(Host browser) {
        return ((JList) named(browser.dialog, "devtools-console-output")).getModel().getSize();
    }

    /** Waits for the expected number of displayed console messages. / 표시한 콘솔 메시지가 기대한 개수가 되기를 기다린다.
     * @param browser test component / 시험 컴포넌트
     * @param expected expected rows / 기대 행 수
     * @throws Exception if Swing or waiting fails / Swing 또는 대기가 실패하면 */
    private static void awaitRows(final Host browser, int expected) throws Exception {
        final int[] count = new int[1];
        long end = System.currentTimeMillis() + 8000;
        // 문서 작업과 콘솔 EDT 알림이 순서대로 도착하기를 기다린다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Captures the row count on the UI thread. / UI 스레드에서 행 수를 복사한다. */
                public void run() {
                    count[0] = rows(browser);
                }
            });
            if (count[0] == expected) {
                return;
            }
            Thread.sleep(10);
        } while (System.currentTimeMillis() < end);
        Check.equal(expected, count[0], "console row count");
    }

    /** Waits for queued operations on the Swing thread. / Swing 스레드에 올린 작업이 끝나기를 기다린다.
     * @throws Exception if the UI queue fails / UI 대기열이 실패하면 */
    private static void flushEdt() throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Establishes the queue boundary. / 대기열 경계를 만든다. */
            public void run() {
            }
        });
    }

    /** Hosts the default dialog and stores it for assertions. / 기본 창을 소유하고 검증할 수 있게 보관한다. */
    private static final class Host extends SwingWebPanel {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;
        /** Number of dialogs created. / 생성한 대화상자 수. */
        private int windows;
        /** Most recently created dialog. / 가장 최근에 만든 대화상자. */
        private JDialog dialog;

        /** Captures the native dialog generated by the standard factory. / 표준 팩터리에서 생성한 네이티브 창을 보관한다.
         * @param content developer panel / 개발자 도구 패널
         * @return actual dialog / 실제 대화상자 */
        protected JDialog createDevToolsWindow(Component content) {
            windows++;
            dialog = super.createDevToolsWindow(content);
            return dialog;
        }
    }
}
