package org.duckdns.hjow.swingwebpanel;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellRenderer;
import org.duckdns.hjow.swingwebpanel.devtools.NetworkLog;
import org.duckdns.hjow.swingwebpanel.devtools.NetworkLog.Attempt;
import org.duckdns.hjow.swingwebpanel.devtools.NetworkLog.Record;
import org.duckdns.hjow.swingwebpanel.devtools.TextBody;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;

/** Displays logical requests, their transfer hops and bounded text previews. / 논리 요청, 전송 구간과 한도 있는 텍스트 미리보기를 표시한다. */
final class DevToolsNetwork extends JPanel {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;
    /** Label of the unfiltered request type selection. / 요청 종류를 필터링하지 않는 선택의 레이블. */
    private static final String ALL_TYPES = "All types";
    /** Bounded source of request data. / 한도가 있는 요청 기록 자료. */
    private final NetworkLog log;
    /** Request entries currently matching the filters. / 현재 필터와 일치하는 요청 항목. */
    private final RequestTable model = new RequestTable();
    /** Request table preserving start order. / 시작 순서를 보존하는 요청 표. */
    private final JTable table = new JTable(model);
    /** Available request types filter. / 사용할 수 있는 요청 종류 필터. */
    private final JComboBox types = new JComboBox();
    /** Search by URL, type or originating address. / 주소, 종류 또는 시작 주소 검색. */
    private final JTextField search = new JTextField(16);
    /** Headers and outcomes of the selected request. / 선택한 요청의 헤더와 결과. */
    private final JTextArea headers = detail("devtools-network-headers");
    /** Selected response preview. / 선택 응답 미리보기. */
    private final JTextArea preview = detail("devtools-network-preview");
    /** Selected request's timing and payload measurements. / 선택 요청의 소요 시간 및 본문 측정값. */
    private final JTextArea timing = detail("devtools-network-timing");
    /** Updates the bounded table while the window is open. / 창이 열린 동안 한도 있는 표를 갱신한다. */
    private final Timer updates;
    /** Latest full snapshot from the request observer. / 요청 관찰자의 최신 전체 스냅샷. */
    private List<Record> records = Collections.emptyList();
    /** Request type list currently present in the selector. / 선택기에 있는 현재 요청 종류 목록. */
    private Set<String> knownTypes = Collections.emptySet();
    /** Prevents filter actions while rebuilding widgets. / 위젯을 다시 만드는 동안 필터 동작을 막는다. */
    private boolean updating;
    /** Previously displayed record, to keep the selected detail from jumping. / 선택한 상세가 처음으로 돌아가지 않게 할 이전 표시 기록. */
    private Record displayed;
    /** Previously displayed response sample, if it has not been evicted. / 아직 제거되지 않은 이전 응답 미리보기. */
    private TextBody displayedBody;

    /** Builds the request table, filters and detail tabs. / 요청 표, 필터 및 상세 탭을 만든다.
     * @param log recording attached to the inspected browser / 조사하는 브라우저에 연결된 기록 */
    DevToolsNetwork(final NetworkLog log) {
        super(new BorderLayout());
        this.log = log;
        updates = new Timer(300, new ActionListener() {
            /** Reads requests completed since the previous refresh. / 이전 갱신 이후 완료한 요청을 읽는다.
             * @param event timer event / 타이머 이벤트 */
            public void actionPerformed(ActionEvent event) {
                refresh();
            }
        });
        types.addItem(ALL_TYPES);
        types.setName("devtools-network-types");
        search.setName("devtools-network-search");
        table.setName("devtools-network-table");
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(0).setPreferredWidth(190);
        table.getColumnModel().getColumn(3).setPreferredWidth(150);
        table.getColumnModel().getColumn(6).setCellRenderer(new TimingBar());
        table.setFillsViewportHeight(true);
        search.getAccessibleContext().setAccessibleName("Filter network requests");
        types.getAccessibleContext().setAccessibleName("Request type");
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEADING));
        JButton clear = new JButton("Clear");
        clear.setName("devtools-network-clear");
        final JCheckBox preserve = new JCheckBox("Preserve log");
        preserve.setName("devtools-network-preserve");
        bar.add(types);
        bar.add(search);
        bar.add(clear);
        bar.add(preserve);
        add(bar, BorderLayout.NORTH);
        JTabbedPane details = new JTabbedPane();
        details.addTab("Headers", new JScrollPane(headers));
        details.addTab("Preview", new JScrollPane(preview));
        details.addTab("Timing", new JScrollPane(timing));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(table), details);
        split.setResizeWeight(0.58);
        add(split, BorderLayout.CENTER);

        preserve.addActionListener(new ActionListener() {
            /** Applies the log retention preference. / 로그 보존 설정을 적용한다.
             * @param event checkbox action / 확인 상자 동작 */
            public void actionPerformed(ActionEvent event) {
                log.setPreserveRequests(preserve.isSelected());
            }
        });
        clear.addActionListener(new ActionListener() {
            /** Clears the observed network rows. / 관찰한 네트워크 행을 지운다.
             * @param event button action / 단추 동작 */
            public void actionPerformed(ActionEvent event) {
                log.clearRequests();
                refresh();
            }
        });
        types.addActionListener(new ActionListener() {
            /** Applies the type filter. / 종류 필터를 적용한다.
             * @param event selector action / 선택기 동작 */
            public void actionPerformed(ActionEvent event) {
                if (!updating) {
                    filter();
                }
            }
        });
        search.getDocument().addDocumentListener(new DocumentListener() {
            /** Applies the text filter. / 텍스트 필터를 적용한다.
             * @param event changed search text / 바뀐 검색 문구 */
            public void changedUpdate(DocumentEvent event) {
                filter();
            }

            /** Updates the filter after insertion. / 입력한 뒤 필터를 갱신한다.
             * @param event inserted text / 입력한 글 */
            public void insertUpdate(DocumentEvent event) {
                filter();
            }

            /** Updates the filter after removal. / 지운 뒤 필터를 갱신한다.
             * @param event removed text / 지운 글 */
            public void removeUpdate(DocumentEvent event) {
                filter();
            }
        });
        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            /** Shows the currently selected request. / 현재 선택한 요청을 표시한다.
             * @param event selection change / 선택 변경 */
            public void valueChanged(ListSelectionEvent event) {
                if (!updating && !event.getValueIsAdjusting()) {
                    showSelection();
                }
            }
        });
    }

    /** Starts displaying current and incoming requests. / 현재 요청과 새 요청의 표시를 시작한다. */
    void start() {
        refresh();
        updates.start();
    }

    /** Stops updates and releases the view's request copies. / 갱신을 멈추고 화면의 요청 복사본을 해제한다. */
    void stop() {
        updates.stop();
        refresh();
    }

    /** Refreshes only when the filtered table can change. / 필터가 적용된 표를 바꿀 수 있을 때만 갱신한다. */
    private void refresh() {
        List<Record> current = log.snapshot();
        if (records.equals(current)) {
            return;
        }
        records = current;
        Set<String> available = new TreeSet<String>();
        // 관찰된 요청 종류로 선택기를 채우되 이전 선택을 보존한다.
        for (Record row : records) {
            available.add(row.type);
        }
        if (!knownTypes.equals(available)) {
            knownTypes = available;
            Object selected = types.getSelectedItem();
            updating = true;
            try {
                types.removeAllItems();
                types.addItem(ALL_TYPES);
                // 화면에 나타난 요청 종류만 선택 항목으로 제공한다.
                for (String kind : available) {
                    types.addItem(kind);
                }
                if (available.contains(selected)) {
                    types.setSelectedItem(selected);
                }
            } finally {
                updating = false;
            }
        }
        filter();
    }

    /** Applies both filters and restores the selected request when it remains visible. / 두 필터를 적용하고 남아 있는 요청의 선택을 복원한다. */
    private void filter() {
        Object wanted = types.getSelectedItem();
        String text = search.getText().toLowerCase(Locale.ENGLISH);
        Record selected = selected();
        List<Record> visible = new ArrayList<Record>();
        int selection = -1;
        // 일치하는 요청을 시작 순서대로 표시한다.
        for (Record row : records) {
            if ((ALL_TYPES.equals(wanted) || row.type.equals(wanted)) && matches(row, text)) {
                if (selected != null && row.id == selected.id) {
                    selection = visible.size();
                }
                visible.add(row);
            }
        }
        updating = true;
        try {
            model.update(visible);
            if (selection >= 0) {
                table.setRowSelectionInterval(selection, selection);
            }
        } finally {
            updating = false;
        }
        showSelection();
    }

    /** Returns whether a filter query matches an address or request type. / 검색 문구가 주소 또는 요청 종류와 일치하는지 확인한다.
     * @param row observed request / 관찰한 요청
     * @param text lower-case query / 소문자로 바꾼 검색 문구
     * @return true if matching / 일치하면 true */
    private static boolean matches(Record row, String text) {
        return text.length() == 0 || row.url.toLowerCase(Locale.ENGLISH).contains(text)
                || row.type.toLowerCase(Locale.ENGLISH).contains(text) || initiator(row).toLowerCase(Locale.ENGLISH).contains(text)
                || (row.result != null && row.result.url.toLowerCase(Locale.ENGLISH).contains(text));
    }

    /** Returns the selected request. / 선택한 요청을 반환한다.
     * @return current table record or null / 현재 표 기록 또는 null */
    private Record selected() {
        int row = table.getSelectedRow();
        return row < 0 || row >= model.rows.size() ? null : model.rows.get(row);
    }

    /** Shows the selected row's headers, timing and received text. / 선택한 행의 헤더, 시간과 수신 텍스트를 표시한다. */
    private void showSelection() {
        Record row = selected();
        TextBody received = row == null ? null : log.preview(row.id);
        if (row == displayed && received == displayedBody) {
            return;
        }
        displayed = row;
        displayedBody = received;
        if (row == null) {
            setDetail(headers, "");
            setDetail(preview, "");
            setDetail(timing, "");
            return;
        }
        StringBuilder head = new StringBuilder(row.method).append(' ').append(row.url).append('\n');
        head.append("Initiator: ").append(initiator(row)).append("\n\n");
        if (row.result == null) {
            appendHeaders(head, "Configured request", row.headers);
            setDetail(headers, head.toString());
            setDetail(preview, "Request pending.");
            setDetail(timing, "Request pending.");
            return;
        }
        head.append("Final address: ").append(row.result.url).append('\n');
        head.append("Status: ").append(status(row)).append("   MIME: ").append(row.result.mime).append("\n\n");
        if (row.result.failure != FailureKind.NONE) {
            head.append(row.result.failureMessage).append("\n\n");
        }
        if (row.result.attempts.isEmpty()) {
            appendHeaders(head, "Configured request", row.headers);
            appendHeaders(head, "Response", row.result.headers);
        }
        StringBuilder times = new StringBuilder("Total: ").append(milliseconds(row.result.durationNanos)).append(" ms\n");
        times.append("Decoded body: ").append(bytes(row.result.decodedLength)).append('\n');
        // 리디렉션·103·CORS 사전 요청까지 실제 교환 순서대로 자세한 정보를 표시한다.
        for (Attempt attempt : row.result.attempts) {
            String title = attempt.method + " " + attempt.url + "  " + (attempt.status == 0 ? "No response" : attempt.status);
            appendHeaders(head, title + "\nRequest", attempt.requestHeaders);
            appendHeaders(head, "Response", attempt.responseHeaders);
            times.append("\n").append(title).append("\n").append(milliseconds(attempt.durationNanos)).append(" ms   ")
                    .append(bytes(attempt.transferred)).append(" transferred   ").append(bytes(attempt.decoded)).append(" decoded\n");
        }
        setDetail(headers, head.toString());
        setDetail(timing, times.toString());
        setDetail(preview, received == null ? "No text preview available."
                : received.getText() + (received.truncated ? "\n\n[Preview truncated]" : ""));
    }

    /** Formats a named group of masked headers. / 민감한 값을 가린 헤더 그룹을 형식화한다.
     * @param text output buffer / 출력 버퍼
     * @param title group heading / 그룹 제목
     * @param fields header fields / 헤더 필드 */
    private static void appendHeaders(StringBuilder text, String title, Map<String, String> fields) {
        text.append(title).append('\n');
        // 필드 값을 원문 텍스트로 출력한다.
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            text.append(entry.getKey()).append(": ").append(entry.getValue()).append('\n');
        }
        text.append('\n');
    }

    /** Provides a readable initiator reference. / 시작자 참조를 사람이 읽을 수 있게 반환한다.
     * @param row observed request / 관찰한 요청
     * @return referring document or origin / 참조 문서 또는 오리진 */
    private static String initiator(Record row) {
        return row.referrer.length() == 0 ? (row.document == null ? row.origin : row.document.url) : row.referrer;
    }

    /** Gives the logical status and cache source. / 논리 상태와 캐시 출처를 나타낸다.
     * @param row observed request / 관찰한 요청
     * @return visible status / 표시 상태 */
    private static String status(Record row) {
        if (row.result == null) {
            return "Pending";
        }
        if (row.result.failure != FailureKind.NONE) {
            return row.result.failure.name();
        }
        if (row.result.revalidated) {
            return "304 (revalidated)";
        }
        return String.valueOf(row.result.status) + (row.result.cached ? " (cache)" : "");
    }

    /** Formats an encoded or decoded body length. / 인코딩 또는 디코딩 본문의 크기를 형식화한다.
     * @param size body bytes or -1 / 본문 바이트. 모르면 -1
     * @return number with byte unit or a dash / 바이트 단위의 수 또는 대시 */
    private static String bytes(long size) {
        return size < 0 ? "\u2014" : size + " B";
    }

    /** Converts duration to a readable fixed-precision millisecond value. / 소요 시간을 고정 정밀도의 밀리초 값으로 변환한다.
     * @param nanos elapsed nanoseconds / 소요 나노초
     * @return duration formatted in milliseconds / 밀리초로 형식화한 시간 */
    private static String milliseconds(long nanos) {
        return String.format(Locale.ENGLISH, "%.1f", Double.valueOf(nanos / 1000000.0));
    }

    /** Creates a plain read-only detail panel. / 일반 텍스트 읽기 전용 상세 화면을 만든다.
     * @param name test and accessibility identifier / 시험·접근성 식별자
     * @return configured text area / 설정한 텍스트 영역 */
    private static JTextArea detail(String name) {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setName(name);
        return area;
    }

    /** Replaces the detail text and returns its view to the beginning. / 상세 글을 교체하고 표시 위치를 처음으로 돌린다.
     * @param area detail component / 상세 컴포넌트
     * @param text new display text / 새 표시 문구 */
    private static void setDetail(JTextArea area, String text) {
        area.setText(text);
        area.setCaretPosition(0);
    }

    /** Swing table model for the current filter results. / 현재 필터 결과의 Swing 표 모델. */
    private static final class RequestTable extends AbstractTableModel {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;
        /** Requested table columns. / 요청 표의 열. */
        private final String[] columns = {"Name", "Status", "Type", "Initiator", "Size", "Time", "Timeline"};
        /** Visible rows in request start order. / 요청 시작 순서의 표시 행. */
        private List<Record> rows = Collections.emptyList();
        /** Largest duration used to scale the relative bars. / 상대 시간 막대에 쓸 가장 긴 소요 시간. */
        private long longest = 1;

        /** Replaces visible rows and calculates the display scale. / 표시 행을 교체하고 표시 배율을 계산한다.
         * @param visible filtered rows / 필터링한 행 */
        void update(List<Record> visible) {
            rows = visible;
            longest = 1;
            // 완료한 요청의 최대 시간을 표의 상대 막대 기준으로 사용한다.
            for (Record row : visible) {
                if (row.result != null) {
                    longest = Math.max(longest, row.result.durationNanos);
                }
            }
            fireTableDataChanged();
        }

        /** Returns the number of filtered rows. / 필터한 행 개수를 반환한다.
         * @return visible row count / 표시 행 개수 */
        public int getRowCount() {
            return rows.size();
        }

        /** Returns the number of request columns. / 요청 열 개수를 반환한다.
         * @return visible column count / 표시 열 개수 */
        public int getColumnCount() {
            return columns.length;
        }

        /** Returns a requested column label. / 요청한 열 레이블을 반환한다.
         * @param index selected column / 선택한 열
         * @return displayed label / 표시 레이블 */
        public String getColumnName(int index) {
            return columns[index];
        }

        /** Provides cell data for the request table. / 요청 표의 셀 데이터를 제공한다.
         * @param index visible row / 표시 행
         * @param column model column / 모델 열
         * @return cell value / 셀 값 */
        public Object getValueAt(int index, int column) {
            Record row = rows.get(index);
            switch (column) {
            case 0:
                String url = row.url;
                int point = url.indexOf('?');
                String path = point < 0 ? url : url.substring(0, point);
                int slash = path.lastIndexOf('/');
                return slash < 0 || slash + 1 == path.length() ? url : url.substring(slash + 1);
            case 1:
                return status(row);
            case 2:
                return row.type;
            case 3:
                return initiator(row);
            case 4:
                return row.result == null ? "\u2014" : bytes(row.result.decodedLength);
            case 5:
                return row.result == null ? "\u2014" : milliseconds(row.result.durationNanos) + " ms";
            case 6:
                return Integer.valueOf(row.result == null ? 0 : Math.max(2, (int) (100.0 * row.result.durationNanos / longest)));
            default:
                return "";
            }
        }
    }

    /** Paints the duration as a relative bar within the current table view. / 현재 표에서 소요 시간을 상대적인 막대로 그린다. */
    private static final class TimingBar extends JProgressBar implements TableCellRenderer {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;

        /** Configures a fixed percentage scale. / 고정 백분율 눈금을 설정한다. */
        TimingBar() {
            super(0, 100);
            setBorderPainted(false);
        }

        /** Applies the relative duration to the reused renderer. / 재사용하는 렌더러에 상대 소요 시간을 적용한다.
         * @param table owner table / 소유 표
         * @param value percent of maximum duration / 최대 소요 시간에 대한 백분율
         * @param selected whether the row is selected / 행 선택 여부
         * @param focus whether the row has focus / 행 포커스 여부
         * @param row visible row / 표시 행
         * @param column visible column / 표시 열
         * @return configured renderer / 설정한 렌더러 */
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focus, int row, int column) {
            setValue(((Integer) value).intValue());
            setBackground(selected ? table.getSelectionBackground() : table.getBackground());
            return this;
        }
    }
}
