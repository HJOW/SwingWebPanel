package org.duckdns.hjow.swingwebpanel;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.event.TreeSelectionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import org.duckdns.hjow.swingwebpanel.core.BrowserSession;
import org.duckdns.hjow.swingwebpanel.core.PageSnapshot;
import org.duckdns.hjow.swingwebpanel.devtools.NetworkLog;
import org.duckdns.hjow.swingwebpanel.devtools.SourceArchive;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Selects and searches sources collected by the open developer window. / 열린 개발자 창이 모은 원문을 선택하고 검색한다. */
final class DevToolsSources extends JPanel {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;
    /** Maximum number of all-file search matches shown. / 모든 파일 검색에서 표시하는 결과의 최대 개수. */
    private static final int MAX_MATCHES = 200;
    /** Active browser whose main document is always available. / 최상위 문서를 항상 읽을 수 있는 활성 브라우저. */
    private final BrowserSession session;
    /** Bounded archive of received sources. / 수신 원문의 한도 있는 보관함. */
    private final NetworkLog network;
    /** File navigator by frame, origin and path. / 프레임, 오리진과 경로별 파일 탐색기. */
    private final JTree files = new JTree();
    /** Shared source view container. / 공통 원문 보기 컨테이너. */
    private final JPanel reader = new JPanel(new BorderLayout());
    /** Displays the selected source address or truncation status. / 선택한 원문 주소 또는 생략 표시. */
    private final JLabel sourceStatus = new JLabel();
    /** Query for all received files. / 수신 파일 전체 검색어. */
    private final JTextField query = new JTextField(13);
    /** Destination line in the active source. / 현재 원문에서 이동할 줄. */
    private final JTextField line = new JTextField(4);
    /** Search output ordered by file and line. / 파일·줄 순서의 검색 결과. */
    private final DefaultListModel matches = new DefaultListModel();
    /** All-file search result list. / 모든 파일의 검색 결과 목록. */
    private final JList results = new JList(matches);
    /** Source updater, used only while the window is present. / 창이 있는 동안만 작동하는 원문 갱신기. */
    private final Timer update;
    /** Most recent source archive snapshot. / 가장 최근 원문 보관함 스냅샷. */
    private List<SourceArchive.Entry> archive;
    /** Last committed main document included in the tree. / 탐색기에 넣은 마지막 확정 최상위 문서. */
    private PageSnapshot rootPage;
    /** Active file in the navigator. / 탐색기의 활성 파일. */
    private FileItem chosen;
    /** Current source viewer, with its own indexed text and search. / 독립적인 텍스트 색인과 검색이 있는 현재 원문 보기. */
    private SourceView shown;
    /** Most recent all-file search worker. / 가장 최근 모든 파일 검색 작업자. */
    private SwingWorker<List<Match>, Void> searching;

    /** Builds the file tree, source viewer and all-file query. / 파일 트리, 원문 보기, 전체 파일 검색을 구성한다.
     * @param session inspected browser session / 조사하는 브라우저 세션
     * @param network archive owner / 보관함 소유자 */
    DevToolsSources(BrowserSession session, NetworkLog network) {
        super(new BorderLayout());
        this.session = session;
        this.network = network;
        files.setName("devtools-sources-tree");
        files.setRootVisible(false);
        results.setName("devtools-sources-matches");
        query.setName("devtools-sources-query");
        line.setName("devtools-sources-line");
        query.getAccessibleContext().setAccessibleName("Search all sources");
        line.getAccessibleContext().setAccessibleName("Source line number");
        sourceStatus.putClientProperty("html.disable", Boolean.TRUE);

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEADING));
        JButton find = new JButton("Find all");
        JButton jump = new JButton("Go to line");
        bar.add(query);
        bar.add(find);
        bar.add(line);
        bar.add(jump);
        add(bar, BorderLayout.NORTH);
        JSplitPane navigator = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(files), new JScrollPane(results));
        navigator.setResizeWeight(0.72);
        navigator.setPreferredSize(new Dimension(230, 300));
        JPanel source = new JPanel(new BorderLayout());
        source.add(sourceStatus, BorderLayout.NORTH);
        source.add(reader, BorderLayout.CENTER);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, navigator, source);
        split.setResizeWeight(0.25);
        add(split, BorderLayout.CENTER);

        files.addTreeSelectionListener(new TreeSelectionListener() {
            /** Shows the selected file. / 선택한 파일을 표시한다.
             * @param event selection event / 선택 이벤트 */
            public void valueChanged(TreeSelectionEvent event) {
                Object selection = files.getLastSelectedPathComponent();
                Object item = selection == null ? null : ((DefaultMutableTreeNode) selection).getUserObject();
                if (item instanceof FileItem) {
                    showFile((FileItem) item);
                }
            }
        });
        results.addListSelectionListener(new ListSelectionListener() {
            /** Navigates to a file and line from the all-file results. / 전체 검색 결과에서 파일과 줄로 이동한다.
             * @param event selection event / 선택 이벤트 */
            public void valueChanged(ListSelectionEvent event) {
                Match match = (Match) results.getSelectedValue();
                if (!event.getValueIsAdjusting() && match != null) {
                    select(match.file, match.line);
                }
            }
        });
        ActionListener allFiles = new ActionListener() {
            /** Starts all-file search on explicit user input. / 사용자가 입력하면 전체 파일을 검색한다.
             * @param event action event / 동작 이벤트 */
            public void actionPerformed(ActionEvent event) {
                searchAll();
            }
        };
        find.addActionListener(allFiles);
        query.addActionListener(allFiles);
        ActionListener go = new ActionListener() {
            /** Applies the entered line number. / 입력한 줄 번호를 적용한다.
             * @param event action event / 동작 이벤트 */
            public void actionPerformed(ActionEvent event) {
                if (shown != null) {
                    try {
                        shown.goToLine(Integer.parseInt(line.getText().trim()));
                    } catch (NumberFormatException ignored) {
                        line.selectAll();
                    }
                }
            }
        };
        jump.addActionListener(go);
        line.addActionListener(go);
        update = new Timer(300, new ActionListener() {
            /** Refreshes the current source tree. / 현재 원문 트리를 갱신한다.
             * @param event timer event / 타이머 이벤트 */
            public void actionPerformed(ActionEvent event) {
                refresh();
            }
        });
    }

    /** Loads the first source and updates while visible. / 첫 원문을 불러오고 표시되는 동안 갱신한다. */
    void start() {
        refresh();
        update.start();
    }

    /** Stops background work when the dialog closes. / 대화상자를 닫으면 백그라운드 작업을 중지한다. */
    void stop() {
        update.stop();
        cancelSearch();
        matches.clear();
        removeViewer();
    }

    /** Reveals a console source location in the tree. / 콘솔의 원문 위치를 탐색기에서 연다.
     * @param address script or document address / 스크립트 또는 문서 주소
     * @param document document URL for disambiguating script loads / 스크립트 요청을 구분할 문서 주소
     * @param row one-based line or zero / 1부터 시작하는 줄 번호 또는 0
     * @return true if the source is in the current tree / 원문이 현재 트리에 있으면 true */
    boolean showLocation(String address, String document, int row) {
        refresh();
        FileItem found = null;
        // 같은 스크립트의 여러 사본이 있으면 메시지를 낸 문서부터 고른다.
        for (FileItem file : currentFiles()) {
            if (file.url.equals(address)) {
                found = file;
                if (file.documentUrl.equals(document)) {
                    break;
                }
            }
        }
        if (found == null) {
            sourceStatus.setText("Source unavailable: " + address);
            return false;
        }
        select(found, row);
        return true;
    }

    /** Rebuilds the navigator only when entries change. / 항목이 바뀐 경우에만 탐색기를 다시 만든다. */
    private void refresh() {
        PageSnapshot page = session.getSnapshot();
        List<SourceArchive.Entry> snapshot = network.sources();
        if (page == rootPage && snapshot.equals(archive)) {
            return;
        }
        if (page != rootPage) {
            cancelSearch();
            matches.clear();
        }
        rootPage = page;
        archive = snapshot;
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("Sources");
        FileItem main = new FileItem(page);
        addFile(root, main);
        // 네트워크가 보관한 파일은 최상위 원문과 겹치지 않는 한 탐색기에 추가한다.
        for (SourceArchive.Entry entry : snapshot) {
            if (entry.document == null || entry.document.frame != 0 || !page.getUrl().equals(entry.url)) {
                addFile(root, new FileItem(entry));
            }
        }
        files.setModel(new DefaultTreeModel(root));
        select(chosen == null ? main : chosen, 0);
        if (files.getSelectionPath() == null) {
            select(main, 0);
        }
    }

    /** Adds one file under its frame, origin and path folders. / 프레임·오리진·경로 폴더 아래에 파일 하나를 놓는다.
     * @param root root node / 최상위 노드
     * @param file source file / 원문 파일 */
    private static void addFile(DefaultMutableTreeNode root, FileItem file) {
        DefaultMutableTreeNode parent = folder(root, file.frame == 0 ? "Top" : "Frame " + file.frame);
        String name = file.url;
        try {
            UrlUtil.Parts address = UrlUtil.parse(file.url);
            String origin = address.host == null || address.host.length() == 0 ? address.scheme + ":"
                    : address.scheme + "://" + address.host + (address.port < 0 ? "" : ":" + address.port);
            parent = folder(parent, origin);
            String[] parts = address.path.split("/");
            // 경로의 마지막 이름 앞에 있는 구성 요소를 디렉터리로 만든다.
            for (int i = 0; i + 1 < parts.length; i++) {
                if (parts[i].length() > 0) {
                    parent = folder(parent, parts[i]);
                }
            }
            if (parts.length > 0 && parts[parts.length - 1].length() > 0) {
                name = parts[parts.length - 1] + (address.query == null ? "" : "?" + address.query);
            }
        } catch (IllegalArgumentException ignored) {
            // 해석할 수 없는 주소도 전체 문자열 그대로 파일 이름에 표시한다.
        }
        file.name = name;
        parent.add(new DefaultMutableTreeNode(file));
    }

    /** Finds or creates a folder. / 폴더를 찾거나 만든다.
     * @param parent containing node / 부모 노드
     * @param label folder name / 폴더 이름
     * @return existing or created folder / 기존 또는 생성한 폴더 */
    private static DefaultMutableTreeNode folder(DefaultMutableTreeNode parent, String label) {
        // 형제 중 이미 만든 폴더가 있으면 같은 폴더에 소스를 추가한다.
        for (int i = 0; i < parent.getChildCount(); i++) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) parent.getChildAt(i);
            if (label.equals(node.getUserObject())) {
                return node;
            }
        }
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(label);
        parent.add(node);
        return node;
    }

    /** Reads the current source file nodes in tree order. / 현재 원문 파일 노드를 트리 순서로 읽는다.
     * @return source files / 원문 파일 */
    private List<FileItem> currentFiles() {
        List<FileItem> entries = new ArrayList<FileItem>();
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) files.getModel().getRoot();
        Enumeration<?> walk = root.preorderEnumeration();
        // 구조 폴더는 건너뛰고 검색할 원문만 수집한다.
        while (walk.hasMoreElements()) {
            Object value = ((DefaultMutableTreeNode) walk.nextElement()).getUserObject();
            if (value instanceof FileItem) {
                entries.add((FileItem) value);
            }
        }
        return entries;
    }

    /** Selects a matching file and optionally reveals a line. / 일치하는 파일을 선택하고 필요하면 줄을 표시한다.
     * @param file source file information / 원문 파일 정보
     * @param row destination line, or zero / 이동할 줄 또는 0 */
    private void select(FileItem file, int row) {
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) files.getModel().getRoot();
        Enumeration<?> walk = root.preorderEnumeration();
        // 새 스냅샷에도 같은 파일이 있는지 확인한 뒤 트리 위치를 복원한다.
        while (walk.hasMoreElements()) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) walk.nextElement();
            Object value = node.getUserObject();
            if (value instanceof FileItem && ((FileItem) value).same(file)) {
                TreePath path = new TreePath(node.getPath());
                files.setSelectionPath(path);
                files.scrollPathToVisible(path);
                if (shown != null) {
                    shown.goToLine(row);
                }
                return;
            }
        }
    }

    /** Installs the existing P57 source viewer for a captured file. / 캡처한 파일에 기존 P57 원문 보기를 설치한다.
     * @param item selected source descriptor / 선택한 원문 정보 */
    private void showFile(FileItem item) {
        if (shown != null && chosen != null && item.same(chosen)) {
            return;
        }
        removeViewer();
        chosen = item;
        shown = new SourceView(item.text());
        reader.add(shown, BorderLayout.CENTER);
        sourceStatus.setText(item.url + (item.remote != null && item.remote.source.truncated ? "  (truncated)" : ""));
        reader.revalidate();
        reader.repaint();
    }

    /** Releases the old source view and its workers. / 이전 원문 보기와 그 작업자를 해제한다. */
    private void removeViewer() {
        if (shown != null) {
            shown.close();
            reader.remove(shown);
            shown = null;
        }
    }

    /** Cancels the previous query and searches a snapshot off the EDT. / 이전 검색을 취소하고 EDT 밖에서 스냅샷을 검색한다. */
    private void searchAll() {
        cancelSearch();
        matches.clear();
        final String term = query.getText();
        if (term.length() == 0) {
            return;
        }
        final List<FileItem> snapshot = currentFiles();
        searching = new SwingWorker<List<Match>, Void>() {
            /** Runs the shared literal matcher across each captured source. / 캡처한 각 원문에 공통 리터럴 검색을 실행한다.
             * @return bounded match results / 한도가 있는 일치 결과
             * @throws InterruptedException if cancelled / 검색을 취소하면 */
            protected List<Match> doInBackground() throws InterruptedException {
                List<Match> found = new ArrayList<Match>();
                // 현재 스냅샷을 순서대로 검색하며 합계 한도에 도달하면 끝낸다.
                for (FileItem file : snapshot) {
                    SourceText text = new SourceText(file.text());
                    SourceText.Matches results = text.find(term, false, MAX_MATCHES - found.size());
                    // 결과의 오프셋을 사용자에게 표시할 줄 번호로 바꾼다.
                    for (int i = 0; i < results.size(); i++) {
                        found.add(new Match(file, text.lineAt(results.start(i))));
                    }
                    if (found.size() >= MAX_MATCHES) {
                        break;
                    }
                }
                return found;
            }

            /** Publishes results only if the query is still current. / 검색이 여전히 현재일 때만 결과를 표시한다. */
            protected void done() {
                if (searching != this) {
                    return;
                }
                searching = null;
                try {
                    // EDT에서 선택할 수 있도록 한도가 있는 검색 결과를 붙인다.
                    for (Match match : get()) {
                        matches.addElement(match);
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failed) {
                    sourceStatus.setText("Source search failed.");
                }
            }
        };
        searching.execute();
    }

    /** Cancels the outstanding cross-source search. / 진행 중인 전체 원문 검색을 취소한다. */
    private void cancelSearch() {
        if (searching != null) {
            searching.cancel(true);
            searching = null;
        }
    }

    /** Either the current main document or one file retained in the archive. / 현재 최상위 문서 또는 보관함의 파일 하나. */
    private static final class FileItem {
        /** Source URL. / 원문 주소. */
        private final String url;
        /** Document using this source. / 이 원문을 사용하는 문서. */
        private final String documentUrl;
        /** Frame grouping key. / 프레임 그룹 키. */
        private final int frame;
        /** Main document snapshot when applicable. / 해당하는 경우 최상위 문서 스냅샷. */
        private final PageSnapshot main;
        /** Archive entry when applicable. / 해당하는 경우 원문 보관 항목. */
        private final SourceArchive.Entry remote;
        /** Final filename included in the tree. / 트리에 표시할 최종 파일 이름. */
        private String name;

        /** Uses the browser's received top-level source. / 브라우저가 수신한 최상위 원문을 사용한다.
         * @param page current committed page / 현재 확정 페이지 */
        FileItem(PageSnapshot page) {
            main = page;
            remote = null;
            url = page.getUrl();
            documentUrl = url;
            frame = 0;
        }

        /** Uses an archived subresource or frame document. / 보관한 하위 리소스나 프레임 문서를 사용한다.
         * @param entry archived text file / 보관한 텍스트 파일 */
        FileItem(SourceArchive.Entry entry) {
            main = null;
            remote = entry;
            url = entry.url;
            documentUrl = entry.document == null ? "" : entry.document.url;
            frame = entry.document == null ? 0 : entry.document.frame;
        }

        /** Returns the received text for display. / 표시할 수신 문구를 반환한다.
         * @return intact source or a bounded prefix / 전체 원문 또는 제한한 앞부분 */
        String text() {
            return main == null ? remote.source.getText() : main.getContent();
        }

        /** Compares source snapshots across tree rebuilds. / 트리를 다시 만들 때 원문 스냅샷을 비교한다.
         * @param other other source descriptor / 비교할 원문 정보
         * @return true for the same live captured file / 같은 원문 캡처이면 true */
        boolean same(FileItem other) {
            return main == other.main && remote == other.remote;
        }

        /** Returns the file label for the tree. / 트리에 표시할 파일 레이블을 반환한다.
         * @return visible file name / 표시 파일명 */
        public String toString() {
            return name;
        }
    }

    /** A match location inside a retained file. / 보관한 파일 안의 검색 결과 위치. */
    private static final class Match {
        /** Source containing the match. / 검색 결과가 있는 원문. */
        private final FileItem file;
        /** One-based matching line. / 1부터 시작하는 일치 줄 번호. */
        private final int line;

        /** Captures a search result. / 검색 결과를 보관한다.
         * @param file matched file / 일치하는 파일
         * @param line line of the match / 일치하는 줄 */
        Match(FileItem file, int line) {
            this.file = file;
            this.line = line;
        }

        /** Returns the visible match label. / 화면에서의 검색 결과 레이블을 반환한다.
         * @return file and line / 파일 이름과 줄 번호 */
        public String toString() {
            return file.name + ":" + line;
        }
    }
}
