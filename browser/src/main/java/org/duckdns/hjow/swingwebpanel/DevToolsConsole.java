package org.duckdns.hjow.swingwebpanel;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import org.duckdns.hjow.swingwebpanel.ConsoleEvent.Level;
import org.duckdns.hjow.swingwebpanel.core.DevToolsEvaluation;
import org.duckdns.hjow.swingwebpanel.core.DevToolsEvaluation.Target;
import org.duckdns.hjow.swingwebpanel.devtools.ConsoleValue;

/** Shows the browser's console messages in an open developer window. / 열린 개발자 창에 브라우저 콘솔 메시지를 표시한다. */
final class DevToolsConsole extends JPanel implements ConsoleListener {
    /** Displays the source location of one log entry. / 콘솔 항목 하나의 원문 위치를 표시한다. */
    interface SourceLink {
        /** Selects the file and indicated line. / 파일과 가리키는 줄을 선택한다.
         * @param event originating console event / 원래 콘솔 이벤트 */
        void open(ConsoleEvent event);
    }

    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;
    /** Maximum number of console messages held. / 보관할 콘솔 메시지 수의 한도. */
    private static final int MAX_EVENTS = 500;
    /** Messages from the browser in delivery order. / 브라우저에서 전달한 순서의 메시지. */
    private final List<ConsoleEvent> events = new ArrayList<ConsoleEvent>();
    /** Filtered console message model. / 필터를 적용한 콘솔 메시지 모델. */
    private final DefaultListModel visible = new DefaultListModel();
    /** Console message list. / 콘솔 메시지 목록. */
    private final JList list = new JList(visible);
    /** Level selection, with all levels as its first entry. / 첫 번째에 모든 수준이 있는 수준 선택기. */
    private final JComboBox levels = new JComboBox();
    /** Console text search filter. / 콘솔 텍스트 검색 필터. */
    private final JTextField search = new JTextField(16);
    /** Keeps logs across top-level navigations when selected. / 선택하면 최상위 탐색을 바꿔도 기록을 보존한다. */
    private final JCheckBox preserve = new JCheckBox("Preserve log");
    /** Current selectable documents. / 현재 선택할 수 있는 문서. */
    private final JComboBox documents = new JComboBox();
    /** Single-line expression entered by the user. / 사용자가 입력한 한 줄 식. */
    private final JTextField expression = new JTextField();
    /** Latest evaluation result tree. / 최근 실행 결과 트리. */
    private final JTree resultTree = new JTree(new DefaultMutableTreeNode(""));
    /** Browser evaluator for the document queue. / 문서 대기열의 브라우저 평가기. */
    private final DevToolsEvaluation evaluation;
    /** Refresh timer while the developer dialog is visible. / 개발자 창을 표시하는 동안의 갱신 타이머. */
    private final Timer updates;
    /** Version used to discard results after a new action or close. / 다른 작업이나 폐기 뒤 결과를 버리는 데 사용하는 버전. */
    private int resultVersion;

    /** Builds the console list, expression input and filtering controls. / 콘솔 목록, 식 입력과 필터 조작부를 만든다.
     * @param evaluation evaluates expressions in the inspected browser / 조사하는 브라우저에서 식을 평가하는 객체
     * @param source opens locations from console messages / 콘솔 메시지의 원문 위치를 여는 동작 */
    DevToolsConsole(DevToolsEvaluation evaluation, final SourceLink source) {
        super(new BorderLayout());
        this.evaluation = evaluation;
        updates = new Timer(300, new ActionListener() {
            /** Refreshes available frame documents. / 사용할 수 있는 프레임 문서를 갱신한다.
             * @param event timer event / 타이머 이벤트 */
            public void actionPerformed(ActionEvent event) {
                refreshTargets();
            }
        });
        levels.setName("devtools-console-level");
        search.setName("devtools-console-search");
        preserve.setName("devtools-console-preserve");
        list.setName("devtools-console-output");
        documents.setName("devtools-console-documents");
        expression.setName("devtools-console-expression");
        resultTree.setName("devtools-console-result");
        levels.getAccessibleContext().setAccessibleName("Console level");
        search.getAccessibleContext().setAccessibleName("Filter console messages");
        documents.getAccessibleContext().setAccessibleName("Evaluation document");
        expression.getAccessibleContext().setAccessibleName("JavaScript expression");
        resultTree.getAccessibleContext().setAccessibleName("Evaluation result");
        levels.addItem("All levels");
        // 콘솔 이벤트의 모든 표시 수준을 선택 항목으로 제공한다.
        for (Level level : Level.values()) {
            levels.addItem(level);
        }
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new DefaultListCellRenderer() {
            /** Serialization version. / 직렬화 버전. */
            private static final long serialVersionUID = 1L;

            /** Displays a message with its severity and location. / 메시지와 함께 심각도와 위치를 표시한다.
             * @param view owner list / 소유 목록
             * @param value console event / 콘솔 이벤트
             * @param index visible row index / 표시하는 행 번호
             * @param selected whether the row is selected / 행이 선택됐는지 여부
             * @param focus whether the row has focus / 행이 포커스를 가졌는지 여부
             * @return rendered label / 그린 레이블 */
            public Component getListCellRendererComponent(JList view, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(view, value, index, selected, focus);
                putClientProperty("html.disable", Boolean.TRUE);
                setText(format((ConsoleEvent) value));
                return this;
            }
        });
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEADING));
        JButton clear = new JButton("Clear");
        clear.setName("devtools-console-clear");
        bar.add(levels);
        bar.add(search);
        bar.add(clear);
        bar.add(preserve);
        final JButton showSource = new JButton("Show source");
        showSource.setName("devtools-console-source");
        showSource.setEnabled(false);
        bar.add(showSource);
        list.addListSelectionListener(new ListSelectionListener() {
            /** Enables the jump if the selected entry has an address. / 선택한 로그에 주소가 있으면 이동을 켠다.
             * @param event list selection event / 목록 선택 이벤트 */
            public void valueChanged(ListSelectionEvent event) {
                ConsoleEvent selected = (ConsoleEvent) list.getSelectedValue();
                showSource.setEnabled(selected != null && (selected.getScriptUrl().length() != 0 || selected.getDocumentUrl().length() != 0));
            }
        });
        showSource.addActionListener(new ActionListener() {
            /** Opens the selected source location. / 선택한 원문 위치를 연다.
             * @param action button action / 버튼 동작 */
            public void actionPerformed(ActionEvent action) {
                ConsoleEvent event = (ConsoleEvent) list.getSelectedValue();
                if (event != null) {
                    source.open(event);
                }
            }
        });
        add(bar, BorderLayout.NORTH);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(list), new JScrollPane(resultTree));
        split.setResizeWeight(0.72);
        add(split, BorderLayout.CENTER);
        JPanel command = new JPanel(new BorderLayout(6, 0));
        JButton evaluate = new JButton("Evaluate");
        evaluate.setName("devtools-console-evaluate");
        command.add(documents, BorderLayout.WEST);
        command.add(expression, BorderLayout.CENTER);
        command.add(evaluate, BorderLayout.EAST);
        add(command, BorderLayout.SOUTH);
        documents.setPrototypeDisplayValue("Frame 000  https://example.invalid");
        ActionListener runExpression = new ActionListener() {
            /** Submits the entered JavaScript expression. / 입력한 JavaScript 식을 제출한다.
             * @param event input or button action / 입력 또는 버튼 동작 */
            public void actionPerformed(ActionEvent event) {
                evaluateExpression();
            }
        };
        evaluate.addActionListener(runExpression);
        expression.addActionListener(runExpression);
        levels.addActionListener(new ActionListener() {
            /** Applies the selected level filter. / 선택한 수준 필터를 적용한다.
             * @param event selection event / 선택 이벤트 */
            public void actionPerformed(ActionEvent event) {
                filter();
            }
        });
        search.getDocument().addDocumentListener(new DocumentListener() {
            /** Applies the changed search string. / 변경한 검색 문자열을 적용한다.
             * @param event document event / 문서 이벤트 */
            public void changedUpdate(DocumentEvent event) {
                filter();
            }

            /** Filters after entering search text. / 검색 문구를 입력하면 필터링한다.
             * @param event document event / 문서 이벤트 */
            public void insertUpdate(DocumentEvent event) {
                filter();
            }

            /** Filters after deleting search text. / 검색 문구를 지우면 필터링한다.
             * @param event document event / 문서 이벤트 */
            public void removeUpdate(DocumentEvent event) {
                filter();
            }
        });
        clear.addActionListener(new ActionListener() {
            /** Clears the session's console log. / 세션의 콘솔 기록을 지운다.
             * @param event button action / 버튼 동작 */
            public void actionPerformed(ActionEvent event) {
                clearMessages();
            }
        });
    }

    /** Refreshes targets while the window remains open. / 창이 열려 있는 동안 평가 대상을 갱신한다. */
    void start() {
        refreshTargets();
        updates.start();
    }

    /** Stops updates and drops queued evaluation results. / 갱신을 멈추고 대기 중인 결과를 버린다. */
    void stop() {
        updates.stop();
        resultVersion++;
    }

    /** Refreshes the selected document without replacing unmodified choices. / 바뀌지 않은 선택지는 교체하지 않고 문서 목록을 갱신한다. */
    private void refreshTargets() {
        List<Target> current = evaluation.targets();
        boolean same = documents.getItemCount() == current.size();
        // 목록 길이가 같더라도 프레임 안의 문서 탐색으로 선택지가 바뀔 수 있다.
        for (int i = 0; same && i < current.size(); i++) {
            Target prior = (Target) documents.getItemAt(i);
            same = current.get(i).sameDocument(prior) && current.get(i).toString().equals(prior.toString());
        }
        if (same) {
            return;
        }
        Target selected = (Target) documents.getSelectedItem();
        documents.removeAllItems();
        // 선택한 문서가 새 목록에도 살아 있으면 선택을 되살린다.
        for (Target item : current) {
            documents.addItem(item);
            if (item.sameDocument(selected)) {
                documents.setSelectedItem(item);
            }
        }
    }

    /** Evaluates the expression and updates the bounded tree on Swing. / 식을 평가하고 Swing에서 한도가 있는 트리를 갱신한다. */
    private void evaluateExpression() {
        String entered = expression.getText();
        if (entered.trim().length() == 0) {
            return;
        }
        final int ticket = ++resultVersion;
        showValue(ConsoleValue.message("Evaluating\u2026"));
        evaluation.evaluate((Target) documents.getSelectedItem(), entered, new DevToolsEvaluation.Result() {
            /** Accepts only the most recent result. / 가장 최근 결과만 받는다.
             * @param value immutable evaluation result / 불변 평가 결과 */
            public void completed(ConsoleValue value) {
                if (ticket == resultVersion) {
                    showValue(value);
                }
            }
        });
    }

    /** Installs the preview tree and shows the immediate properties. / 미리보기 트리를 설치하고 직접 프로퍼티를 표시한다.
     * @param value current result / 현재 결과 */
    private void showValue(ConsoleValue value) {
        resultTree.setModel(new DefaultTreeModel(treeNode(value)));
        resultTree.expandRow(0);
    }

    /** Converts the immutable data into an expandable Swing tree. / 불변 데이터를 펼칠 수 있는 Swing 트리로 변환한다.
     * @param value immutable tree node / 불변 트리 노드
     * @return Swing tree node / Swing 트리 노드 */
    private static DefaultMutableTreeNode treeNode(ConsoleValue value) {
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(value.label);
        // 검사 모델에서 이미 제한한 깊이와 개수만큼 Swing 노드를 만든다.
        for (ConsoleValue child : value.children) {
            node.add(treeNode(child));
        }
        return node;
    }

    /** Adds an event on the browser's notification thread. / 브라우저 통지 스레드에서 이벤트를 추가한다.
     * @param event console event dispatched on the EDT / EDT에서 전달된 콘솔 이벤트 */
    public void consoleMessage(ConsoleEvent event) {
        if (events.size() >= MAX_EVENTS) {
            visible.removeElement(events.remove(0));
        }
        events.add(event);
        if (matches(event, levels.getSelectedItem(), searchText())) {
            visible.addElement(event);
        }
    }

    /** Moves to a new top-level navigation. / 새 최상위 탐색으로 이동한다. */
    void navigationStarted() {
        resultVersion++;
        if (!preserve.isSelected()) {
            clearMessages();
        }
    }

    /** Clears both the backing messages and displayed rows. / 보관한 메시지와 표시하는 행을 모두 지운다. */
    void clearMessages() {
        events.clear();
        visible.clear();
        resultVersion++;
        showValue(ConsoleValue.message(""));
    }

    /** Filters the list from the retained events. / 보관한 이벤트로 목록을 필터링한다. */
    private void filter() {
        Object level = levels.getSelectedItem();
        String text = searchText();
        visible.clear();
        // 시간 순서와 이벤트 객체를 유지하면서 화면에 들어갈 행만 고른다.
        for (ConsoleEvent event : events) {
            if (matches(event, level, text)) {
                visible.addElement(event);
            }
        }
    }

    /** Normalizes the user query for a case-insensitive match. / 대소문자와 무관하게 비교할 검색 문구를 만든다.
     * @return lower-case search text / 소문자로 바꾼 검색 문구 */
    private String searchText() {
        return search.getText().toLowerCase(Locale.ENGLISH);
    }

    /** Tests both the severity and the rendered text. / 심각도와 표시 문구를 모두 비교한다.
     * @param event console event / 콘솔 이벤트
     * @param level optional selected severity / 선택적 심각도
     * @param text case-insensitive query / 대소문자와 무관한 검색 문구
     * @return true if it may be displayed / 표시해도 되면 true */
    private static boolean matches(ConsoleEvent event, Object level, String text) {
        return (!(level instanceof Level) || event.getLevel() == level)
                && (text.length() == 0 || format(event).toLowerCase(Locale.ENGLISH).indexOf(text) >= 0);
    }

    /** Formats one console entry for display and search. / 표시와 검색에 쓸 콘솔 항목 하나의 형식을 정한다.
     * @param event console event / 콘솔 이벤트
     * @return display line / 표시 문구 */
    private static String format(ConsoleEvent event) {
        String source = event.getScriptUrl();
        String location = source.length() == 0 ? "" : "  (" + source
                + (event.getLineNumber() > 0 ? ":" + event.getLineNumber() : "") + ")";
        return "[" + event.getLevel() + "] " + event.getMessage() + location;
    }
}
