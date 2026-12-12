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
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.tree.TreeModel;
import org.duckdns.hjow.swingwebpanel.ConsoleEvent.Level;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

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

    /** Evaluates on the selected frame and copies object values without invoking accessors or proxy traps.
     * 선택한 프레임에서 평가하고 접근자나 프록시 트랩을 실행하지 않으면서 객체 값을 복사한다.
     * @throws Exception if UI or evaluation fails / UI나 평가가 실패하면 */
    public void testConsoleEvaluationAndFrameSelection() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            Check.skip("Evaluating from the console window requires a display.");
        }
        Host browser = new Host();
        try {
            browser.openDevTools();
            browser.setContent("<title>Top page</title><script>window.getterReads=0</script>"
                    + "<iframe srcdoc='<title>Child page</title><p>frame body</p>'></iframe>", "text/html");
            awaitDocuments(browser, 2);
            evaluate(browser, 0, "({inner:{number:8},get secret(){getterReads++;return 4;}})");
            awaitResult(browser, "secret: [Accessor]");
            awaitResult(browser, "number: 8");
            evaluate(browser, 0, "new Proxy({}, {ownKeys: function(){ getterReads++; return []; }})");
            awaitResult(browser, "Proxy");
            evaluate(browser, 0, "getterReads");
            awaitResult(browser, "0");
            evaluate(browser, 1, "document.title");
            awaitResult(browser, "\"Child page\"");
            evaluate(browser, 0, "(function(){while(true){} })()");
            awaitResult(browser, "limit exceeded");
            browser.setContent("<title>Replacement</title><p>new tree</p>", "text/html");
            awaitDocuments(browser, 1);
            evaluate(browser, 0, "document.title");
            awaitResult(browser, "\"Replacement\"");
            browser.setJavascriptEnabled(false);
            evaluate(browser, 0, "7");
            awaitResult(browser, "JavaScript is unavailable");
        } finally {
            browser.dispose();
            flushEdt();
        }
    }

    /** Links console locations and all-file search results to received source lines. / 콘솔 위치와 전체 파일 검색 결과를 수신 원문의 줄로 연결한다.
     * @throws Exception if the fixture or GUI operation fails / 시험 또는 GUI 작업이 실패하면 */
    public void testSourcesSearchAndConsoleLink() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            Check.skip("Sources navigation in a Swing dialog requires a display.");
        }
        final Host browser = new Host();
        TestHttpServer server = new TestHttpServer();
        final String script = "// script header\n// original needle\nconsole.warn('source jump');\ndocument.title='changed';";
        String css = "/* original needle */\np { color: red; }";
        try {
            server.routeFixed("/page", TestHttpServer.Response.html("<title>Received title</title><link rel='stylesheet' href='/styles/a.css'>"
                    + "<script src='/code/nested/app.js'></script><p>page</p>"));
            server.routeFixed("/styles/a.css", TestHttpServer.Response.ok("text/css; charset=UTF-8", css));
            server.routeFixed("/code/nested/app.js", TestHttpServer.Response.ok("text/javascript; charset=UTF-8", script));
            server.start();
            browser.openDevTools();
            flushEdt();
            browser.setPage(server.url("/page"));
            awaitRows(browser, 1);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Opens Sources from its actual console location button. / 실제 콘솔 위치 버튼으로 Sources를 연다. */
                public void run() {
                    ((JList) named(browser.dialog, "devtools-console-output")).setSelectedIndex(0);
                    ((JButton) named(browser.dialog, "devtools-console-source")).doClick();
                }
            });
            awaitSource(browser, script);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Checks the emitting line, then runs the all-file query. / 메시지를 낸 줄을 확인하고 전체 파일을 검색한다. */
                public void run() {
                    JTabbedPane tabs = (JTabbedPane) browser.dialog.getContentPane().getComponent(0);
                    Check.equal("Sources", tabs.getTitleAt(tabs.getSelectedIndex()), "console shows the matching Sources tab");
                    JTextArea area = (JTextArea) named(browser.dialog, "source-text");
                    Check.equal(script.indexOf("console.warn"), area.getCaretPosition(), "console message selects the received script line");
                    JTextField search = (JTextField) named(browser.dialog, "devtools-sources-query");
                    search.setText("original needle");
                    search.postActionEvent();
                }
            });
            final int[] count = new int[1];
            long end = System.currentTimeMillis() + 8000;
            // 전체 검색이 스크립트와 CSS의 원문을 찾을 때까지 기다린다.
            do {
                SwingUtilities.invokeAndWait(new Runnable() {
                    /** Reads result count on the UI thread. / UI 스레드에서 결과 수를 읽는다. */
                    public void run() {
                        count[0] = ((JList) named(browser.dialog, "devtools-sources-matches")).getModel().getSize();
                    }
                });
                if (count[0] < 2) {
                    Thread.sleep(10);
                }
            } while (count[0] < 2 && System.currentTimeMillis() < end);
            Check.equal(2, count[0], "all-file search finds the script and stylesheet");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Selects the stylesheet search result from the Swing list model. / Swing 목록에서 스타일시트 검색 결과를 고른다. */
                public void run() {
                    JList results = (JList) named(browser.dialog, "devtools-sources-matches");
                    int stylesheet = results.getModel().getElementAt(0).toString().startsWith("a.css") ? 0 : 1;
                    results.setSelectedIndex(stylesheet);
                }
            });
            awaitSource(browser, css);
        } finally {
            browser.dispose();
            server.stop();
            flushEdt();
        }
    }

    /** Shows request filtering, response details, redaction and log retention in the Network tab. / Network 탭의 요청 필터, 응답 상세, 값 가리기와 기록 보존을 검증한다.
     * @throws Exception if the fixture or native window fails / 시험 또는 네이티브 창이 실패하면 */
    public void testNetworkPanelDetailsAndPreserve() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            Check.skip("Network diagnostics in a Swing dialog require a display.");
        }
        final Host browser = new Host();
        TestHttpServer server = new TestHttpServer();
        try {
            server.routeFixed("/jump", new TestHttpServer.Response(302).header("Location", "/page"));
            server.routeFixed("/page", TestHttpServer.Response.html("<script>fetch('/data.json');</script>")
                    .header("Set-Cookie", "private=secret; Path=/"));
            server.routeFixed("/data.json", TestHttpServer.Response.ok("application/json", "{\"label\":\"한글\"}"));
            server.routeFixed("/next", TestHttpServer.Response.html("<p>next</p>"));
            server.routeFixed("/fresh", TestHttpServer.Response.html("<p>fresh</p>"));
            server.start();
            browser.openDevTools();
            flushEdt();
            browser.setPage(server.url("/jump"));
            awaitNetworkRows(browser, 2);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Chooses the Network tab and selects the recorded Fetch request. / Network 탭에서 기록한 Fetch 요청을 고른다. */
                public void run() {
                    JTabbedPane tabs = (JTabbedPane) browser.dialog.getContentPane().getComponent(0);
                    tabs.setSelectedIndex(tabs.indexOfTab("Network"));
                    JComboBox types = (JComboBox) named(browser.dialog, "devtools-network-types");
                    types.setSelectedItem("FETCH");
                    JTable table = (JTable) named(browser.dialog, "devtools-network-table");
                    Check.equal(1, table.getRowCount(), "type filter keeps the Fetch row");
                    Check.equal("data.json", table.getValueAt(0, 0), "request name");
                    table.setRowSelectionInterval(0, 0);
                }
            });
            awaitNetworkDetail(browser, "devtools-network-preview", "한글");
            awaitNetworkDetail(browser, "devtools-network-headers", "[redacted]");
            awaitNetworkDetail(browser, "devtools-network-timing", "transferred");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Tests URL search and enables persistence for the next navigation. / URL 검색을 확인하고 다음 탐색에 기록 보존을 켠다. */
                public void run() {
                    JTable table = (JTable) named(browser.dialog, "devtools-network-table");
                    JTextField filter = (JTextField) named(browser.dialog, "devtools-network-search");
                    filter.setText("not-present");
                    Check.equal(0, table.getRowCount(), "text filter excludes a nonmatching request");
                    filter.setText("");
                    ((JComboBox) named(browser.dialog, "devtools-network-types")).setSelectedIndex(0);
                    ((JCheckBox) named(browser.dialog, "devtools-network-preserve")).doClick();
                }
            });
            browser.setPage(server.url("/next"));
            awaitNetworkRows(browser, 3);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Restores per-navigation retention. / 탐색별 보존 설정을 복원한다. */
                public void run() {
                    ((JCheckBox) named(browser.dialog, "devtools-network-preserve")).doClick();
                }
            });
            browser.setPage(server.url("/fresh"));
            awaitNetworkRows(browser, 1);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Clears the remaining Network rows. / 남은 네트워크 행을 지운다. */
                public void run() {
                    ((JButton) named(browser.dialog, "devtools-network-clear")).doClick();
                    Check.equal(0, ((JTable) named(browser.dialog, "devtools-network-table")).getRowCount(), "clear empties the network table");
                }
            });
            browser.closeDevTools();
            flushEdt();
            browser.setPage(server.url("/page"));
            long limit = System.currentTimeMillis() + 8000;
            // 창이 닫힌 동안 페이지 요청이 실제로 끝나기를 기다린다.
            while (server.count("/data.json") < 2 && System.currentTimeMillis() < limit) {
                Thread.sleep(10);
            }
            Check.equal(2, server.count("/data.json"), "the browser fetched again while the tools were closed");
            browser.openDevTools();
            awaitNetworkRows(browser, 0);
        } finally {
            browser.dispose();
            server.stop();
            flushEdt();
        }
    }

    /** Waits for the requested number of Network rows. / 요청한 개수만큼 Network 행이 생기기를 기다린다.
     * @param browser test host / 시험 호스트
     * @param expected expected row count / 기대 행 수
     * @throws Exception if Swing or waiting fails / Swing 작업이나 대기에 실패하면 */
    private static void awaitNetworkRows(final Host browser, int expected) throws Exception {
        final int[] count = new int[1];
        long end = System.currentTimeMillis() + 10000;
        // 네트워크 모델의 주기적 갱신과 EDT 표 표시를 기다린다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Reads the filtered Network row count. / 필터링한 Network 행 수를 읽는다. */
                public void run() {
                    JTable view = browser.dialog == null ? null : (JTable) named(browser.dialog, "devtools-network-table");
                    count[0] = view == null ? -1 : view.getRowCount();
                }
            });
            if (count[0] == expected) {
                return;
            }
            Thread.sleep(10);
        } while (System.currentTimeMillis() < end);
        Check.equal(expected, count[0], "network row count");
    }

    /** Waits until the selected request has a displayed detail. / 선택 요청의 상세가 화면에 표시되기를 기다린다.
     * @param browser test host / 시험 호스트
     * @param component text area name / 텍스트 영역 이름
     * @param expected expected text fragment / 기대 문구
     * @throws Exception if Swing or waiting fails / Swing 작업이나 대기에 실패하면 */
    private static void awaitNetworkDetail(final Host browser, final String component, String expected) throws Exception {
        final String[] detail = new String[1];
        long end = System.currentTimeMillis() + 8000;
        // 선택한 요청이 아직 대기 중이면 완료된 상세가 도착할 때까지 기다린다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Reads the detail text from Swing. / Swing에서 상세 문구를 읽는다. */
                public void run() {
                    detail[0] = ((JTextArea) named(browser.dialog, component)).getText();
                }
            });
            if (detail[0].contains(expected)) {
                return;
            }
            Thread.sleep(10);
        } while (System.currentTimeMillis() < end);
        Check.contains(detail[0], expected, component);
    }

    /** Waits for the displayed source text to finish indexing. / 표시할 원문의 색인 작업이 끝나기를 기다린다.
     * @param browser test component / 시험 컴포넌트
     * @param expected received text / 기대 수신 문구
     * @throws Exception if Swing or waiting fails / Swing 작업이나 대기에 실패하면 */
    private static void awaitSource(final Host browser, String expected) throws Exception {
        final String[] display = new String[1];
        long end = System.currentTimeMillis() + 8000;
        // 백그라운드 색인과 선택한 파일 변경이 화면에 올 때까지 기다린다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Reads the current source editor's text. / 현재 원문 편집기의 문구를 읽는다. */
                public void run() {
                    JTextArea area = (JTextArea) named(browser.dialog, "source-text");
                    display[0] = area == null ? "" : area.getText();
                }
            });
            if (expected.equals(display[0])) {
                return;
            }
            Thread.sleep(10);
        } while (System.currentTimeMillis() < end);
        Check.equal(expected, display[0], "received source");
    }

    /** Enters an expression in a selected console context. / 선택한 콘솔 문맥에 식을 입력한다.
     * @param browser developer window host / 개발자 창 호스트
     * @param selection document index / 문서 번호
     * @param source script input / 스크립트 입력
     * @throws Exception if EDT operations fail / EDT 작업이 실패하면 */
    private static void evaluate(final Host browser, final int selection, final String source) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Enters the expression and dispatches Enter. / 식을 입력하고 Enter를 전달한다. */
            public void run() {
                ((JComboBox) named(browser.dialog, "devtools-console-documents")).setSelectedIndex(selection);
                JTextField input = (JTextField) named(browser.dialog, "devtools-console-expression");
                input.setText(source);
                input.postActionEvent();
            }
        });
    }

    /** Waits for the expected live document list. / 기대한 활성 문서 목록을 기다린다.
     * @param browser developer window host / 개발자 창 호스트
     * @param expected expected count / 기대 개수
     * @throws Exception if EDT operations fail / EDT 작업이 실패하면 */
    private static void awaitDocuments(final Host browser, int expected) throws Exception {
        final int[] count = new int[1];
        long end = System.currentTimeMillis() + 10000;
        // 수신과 프레임 확정이 끝나면 조작부의 문서 목록을 갱신한다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Reads the current document selection on the EDT. / EDT에서 현재 문서 목록을 읽는다. */
                public void run() {
                    count[0] = browser.dialog == null ? 0 : ((JComboBox) named(browser.dialog, "devtools-console-documents")).getItemCount();
                }
            });
            if (count[0] == expected) {
                return;
            }
            Thread.sleep(10);
        } while (System.currentTimeMillis() < end);
        Check.equal(expected, count[0], "live console targets");
    }

    /** Waits for a matching label anywhere in the result tree. / 결과 트리 전체에서 일치하는 레이블을 기다린다.
     * @param browser developer window host / 개발자 창 호스트
     * @param text expected label fragment / 기대 문자열
     * @throws Exception if EDT operations fail / EDT 작업이 실패하면 */
    private static void awaitResult(final Host browser, final String text) throws Exception {
        final boolean[] matched = new boolean[1];
        final String[] root = new String[1];
        long end = System.currentTimeMillis() + 8000;
        // 스크립트 평가와 Swing 통지가 끝날 때까지 직전 결과 대신 새 노드를 기다린다.
        do {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Reads the Swing result model. / Swing 결과 모델을 읽는다. */
                public void run() {
                    TreeModel model = ((JTree) named(browser.dialog, "devtools-console-result")).getModel();
                    root[0] = String.valueOf(model.getRoot());
                    matched[0] = treeContains(model, model.getRoot(), text);
                }
            });
            if (matched[0]) {
                return;
            }
            Thread.sleep(10);
        } while (System.currentTimeMillis() < end);
        throw new AssertionError("Expected result " + text + " but the tree root was " + root[0]);
    }

    /** Checks for a value in a result tree. / 결과 트리에 값이 있는지 확인한다.
     * @param model result model / 결과 모델
     * @param node current node / 현재 노드
     * @param text expected text / 기대 문구
     * @return true if the value is in the subtree / 하위 트리에 값이 있으면 true */
    private static boolean treeContains(TreeModel model, Object node, String text) {
        if (node.toString().contains(text)) {
            return true;
        }
        // 펼친 화면에 아직 보이지 않는 하위 프로퍼티까지 검사한다.
        for (int i = 0; i < model.getChildCount(node); i++) {
            if (treeContains(model, model.getChild(node, i), text)) {
                return true;
            }
        }
        return false;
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

        /** Limits infinite test expressions to one second. / 무한 시험 식을 1초로 제한한다.
         * @param url current document address / 현재 문서 주소
         * @return time limit in milliseconds / 밀리초 기준 시간 한도 */
        protected long getScriptTaskTimeLimitMillis(String url) {
            return 1000;
        }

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
