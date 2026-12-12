package org.duckdns.hjow.swingwebpanel;

import java.awt.Component;
import java.awt.Container;
import java.io.File;
import java.io.FileInputStream;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.download.SafeFiles;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests search and export in the reusable source view. / 재사용 가능한 소스 보기의 검색과 저장을 시험한다. */
public final class SourceViewTest {
    /** Creates this suite. / 이 시험 모음을 만든다. */
    public SourceViewTest() {
    }

    /** Navigates results in both directions, including another span. / 다른 표시 구간의 검색 결과까지 앞뒤로 이동한다.
     * @throws Exception on failure / 실패 시 */
    public void testFindAcrossSpans() throws Exception {
        final char[] middle = new char[SourceText.CHUNK_SIZE * 4];
        Arrays.fill(middle, 'x');
        final SourceView view = edt(new Callable<SourceView>() {
            /** Creates a multi-span source view. / 여러 표시 구간의 원문 보기를 만든다.
             * @return view under test / 시험할 보기 */
            public SourceView call() {
                SourceView pane = new SourceView("ALPHA\n" + new String(middle) + "\nalpha");
                ((JTextField) find(pane, "source-query")).setText("alpha");
                return pane;
            }
        });
        try {
            awaitLabel(view, "1 / 2");
            Check.equal("ALPHA", selected(view), "first match stays in the first span");
            click(view, "source-find-next");
            awaitLabel(view, "2 / 2");
            Check.equal("alpha", selected(view), "next match is shown in its later span");
            click(view, "source-find-previous");
            awaitLabel(view, "1 / 2");
            click(view, "source-find-previous");
            awaitLabel(view, "2 / 2");
            edt(new Callable<Void>() {
                /** Switches to case-sensitive search. / 대소문자 구분 찾기를 켠다.
                 * @return no result / 반환값 없음 */
                public Void call() {
                    JCheckBox matchCase = checkBox(view, SourceView.text("Match case", "대소문자 구분"));
                    Check.isTrue(matchCase != null, "match case control exists");
                    matchCase.doClick();
                    return null;
                }
            });
            awaitLabel(view, "1 / 1");
            Check.equal("alpha", selected(view), "case-sensitive query keeps only the lower-case match");
        } finally {
            close(view);
        }
    }

    /** Exports original HTML syntax, CRLF and a surrogate pair through the save helper.
     * 저장 도우미로 원래 HTML 구문, CRLF와 대리자 쌍을 내보낸다.
     * @throws Exception on failure / 실패 시 */
    public void testExportOriginalBytes() throws Exception {
        char[] padding = new char[8191];
        Arrays.fill(padding, 'x');
        String source = new String(padding) + new String(Character.toChars(0x1f600)) + "<b>한글 &amp;</b>\r\n";
        File target = File.createTempFile("source-view-", ".html");
        try {
            SafeFiles.writeUtf8(target, source);
            byte[] expected = source.getBytes("UTF-8");
            FileInputStream stream = new FileInputStream(target);
            try {
                // 변환 단위 경계의 대리자 쌍을 포함해 모든 결과 바이트를 확인한다.
                for (int i = 0; i < expected.length; i++) {
                    Check.equal(expected[i] & 255, stream.read(), "written source byte " + i);
                }
                Check.equal(-1, stream.read(), "no extra bytes were added");
            } finally {
                stream.close();
            }
        } finally {
            target.delete();
        }
    }

    /** Returns the displayed text selection. / 표시 구간에서 선택된 문자열을 반환한다.
     * @param view view under test / 시험할 보기
     * @return selection text / 선택 문자열
     * @throws Exception when the EDT operation fails / EDT 작업이 실패한 경우 */
    private static String selected(final SourceView view) throws Exception {
        return edt(new Callable<String>() {
            /** Reads the selected match. / 선택한 검색 결과를 읽는다.
             * @return selected match / 선택한 결과 */
            public String call() {
                return ((JTextArea) find(view, "source-text")).getSelectedText();
            }
        });
    }

    /** Waits for the search result count to reach the expected state. / 검색 결과 표시가 기대 상태가 될 때까지 기다린다.
     * @param view view under test / 시험할 보기
     * @param expected expected result text / 기대하는 결과 문구
     * @throws Exception on failure / 실패 시 */
    private static void awaitLabel(final SourceView view, String expected) throws Exception {
        long stop = System.currentTimeMillis() + 5000;
        String actual;
        // EDT 바깥에서 잠시 기다려 검색 작업과 완료 알림을 모두 처리할 수 있게 한다.
        do {
            actual = edt(new Callable<String>() {
                /** Reads result text on the EDT. / EDT에서 검색 결과를 읽는다.
                 * @return result text / 결과 문구 */
                public String call() {
                    return ((JLabel) find(view, "source-result")).getText();
                }
            });
            if (expected.equals(actual)) {
                return;
            }
            Thread.sleep(20);
        } while (System.currentTimeMillis() < stop);
        Check.equal(expected, actual, "settled search result count");
    }

    /** Clicks one named button. / 이름으로 찾은 단추를 클릭한다.
     * @param view view under test / 시험할 보기
     * @param name button name / 단추 이름
     * @throws Exception if the EDT action fails / EDT 동작이 실패한 경우 */
    private static void click(final SourceView view, final String name) throws Exception {
        edt(new Callable<Void>() {
            /** Clicks the button. / 단추를 누른다.
             * @return no result / 반환값 없음 */
            public Void call() {
                ((JButton) find(view, name)).doClick(0);
                return null;
            }
        });
    }

    /** Releases the source view on the EDT. / EDT에서 원문 보기를 해제한다.
     * @param view view under test / 시험할 보기
     * @throws Exception if the EDT action fails / EDT 동작이 실패한 경우 */
    private static void close(final SourceView view) throws Exception {
        edt(new Callable<Void>() {
            /** Releases the view. / 원문 보기를 해제한다.
             * @return no result / 반환값 없음 */
            public Void call() {
                view.close();
                return null;
            }
        });
    }

    /** Finds the named descendant of a Swing container. / Swing 컨테이너에서 이름으로 하위 부품을 찾는다.
     * @param component root component / 탐색 시작점
     * @param name desired name / 찾을 이름
     * @return matching component or null / 같은 이름의 부품. 없으면 null */
    private static Component find(Component component, String name) {
        if (name.equals(component.getName())) {
            return component;
        }
        if (component instanceof Container) {
            // 직계 자식부터 내려가 일치한 부품을 한 개 반환한다.
            for (Component child : ((Container) component).getComponents()) {
                Component found = find(child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** Finds a checkbox by its caption. / 문구로 체크 상자를 찾는다.
     * @param component root component / 탐색 시작점
     * @param caption desired caption / 찾을 문구
     * @return matching checkbox or null / 같은 문구의 체크 상자. 없으면 null */
    private static JCheckBox checkBox(Component component, String caption) {
        if (component instanceof JCheckBox && caption.equals(((JCheckBox) component).getText())) {
            return (JCheckBox) component;
        }
        if (component instanceof Container) {
            // 검색 도구 모음에 놓인 체크 상자까지 자식 부품을 순서대로 찾는다.
            for (Component child : ((Container) component).getComponents()) {
                JCheckBox found = checkBox(child, caption);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** Runs a Swing action and returns its outcome. / EDT에서 Swing 동작을 실행하고 결과를 반환한다.
     * @param callable action / 실행할 동작
     * @param <T> result type / 결과 타입
     * @return result value / 결과값
     * @throws Exception if the action fails / 동작이 실패한 경우 */
    private static <T> T edt(Callable<T> callable) throws Exception {
        FutureTask<T> task = new FutureTask<T>(callable);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
}
