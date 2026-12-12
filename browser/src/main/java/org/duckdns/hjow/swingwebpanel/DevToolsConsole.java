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
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.duckdns.hjow.swingwebpanel.ConsoleEvent.Level;

/** Shows the browser's console messages in an open developer window. / 열린 개발자 창에 브라우저 콘솔 메시지를 표시한다. */
final class DevToolsConsole extends JPanel implements ConsoleListener {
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

    /** Builds the console list and filtering controls. / 콘솔 목록과 필터 조작부를 만든다. */
    DevToolsConsole() {
        super(new BorderLayout());
        levels.setName("devtools-console-level");
        search.setName("devtools-console-search");
        preserve.setName("devtools-console-preserve");
        list.setName("devtools-console-output");
        levels.getAccessibleContext().setAccessibleName("Console level");
        search.getAccessibleContext().setAccessibleName("Filter console messages");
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
        add(bar, BorderLayout.NORTH);
        add(new JScrollPane(list), BorderLayout.CENTER);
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
        if (!preserve.isSelected()) {
            clearMessages();
        }
    }

    /** Clears both the backing messages and displayed rows. / 보관한 메시지와 표시하는 행을 모두 지운다. */
    void clearMessages() {
        events.clear();
        visible.clear();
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
