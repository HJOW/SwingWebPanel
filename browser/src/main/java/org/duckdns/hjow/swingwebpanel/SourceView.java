package org.duckdns.hjow.swingwebpanel;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.CaretEvent;
import javax.swing.event.CaretListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultEditorKit;
import javax.swing.text.DefaultHighlighter;
import org.duckdns.hjow.swingwebpanel.download.SafeFiles;

/**
 * A reusable read-only source view. Its Swing document contains only the displayed slice.
 * 재사용 가능한 읽기 전용 소스 보기. Swing 문서에는 표시하는 원문 구간만 넣는다.
 */
final class SourceView extends JPanel {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;
    /** Original text for copy and export. / 복사·저장할 원문. */
    private final String source;
    /** Text component showing the current span. / 현재 구간을 표시하는 텍스트 컴포넌트. */
    private final JTextArea area = new JTextArea();
    /** Search input. / 검색 입력란. */
    private final JTextField query = new JTextField(16);
    /** Match case option. / 대소문자 구분 선택. */
    private final JCheckBox matchCase = new JCheckBox(text("Match case", "대소문자 구분"));
    /** Match count and current result. / 일치 개수와 현재 결과. */
    private final JLabel result = new JLabel();
    /** Displayed span number. / 현재 표시 구간 번호. */
    private final JLabel position = new JLabel();
    /** Button to go to the preceding span. / 이전 표시 구간 단추. */
    private final JButton previousSpan = new JButton(text("Previous section", "이전 구간"));
    /** Button to go to the next span. / 다음 표시 구간 단추. */
    private final JButton nextSpan = new JButton(text("Next section", "다음 구간"));
    /** Scroll pane for the visible source and line numbers. / 원문과 줄 번호의 스크롤 창. */
    private final JScrollPane scroll = new JScrollPane(area);
    /** Line number gutter aligned to the view. / 원문 표시와 정렬된 줄 번호 영역. */
    private final LineNumbers numbers = new LineNumbers();
    /** Starts a new search after edits settle. / 입력을 마치면 새 검색을 시작하는 타이머. */
    private final Timer followTyping;
    /** Pending indexing task, if any. / 진행 중인 구간 색인 작업. */
    private SwingWorker<SourceText, Void> indexing;
    /** Most recent literal search, if still running. / 진행 중인 최신 리터럴 검색. */
    private SwingWorker<SourceText.Matches, Void> searching;
    /** Source index, once ready. / 준비된 원문 색인. */
    private SourceText model;
    /** Results for the current query. / 현재 검색어의 결과. */
    private SourceText.Matches matches;
    /** The current result index, or -1. / 현재 일치 번호. 없으면 -1. */
    private int match = -1;
    /** Current display span. / 현재 표시 구간. */
    private int span = -1;
    /** Whole source selection, even when some spans are off screen. / 화면 밖 구간까지 포함하는 전체 원문 선택. */
    private boolean fullSelection;
    /** Requested source line while the background index is being built. / 백그라운드 색인 중 요청한 원문 줄 번호. */
    private int pendingLine;
    /** Whether the owner released this view. / 소유자가 이 보기를 해제했는지 여부. */
    private boolean closed;
    /** Current search highlight handle. / 현재 검색 강조 표시 식별자. */
    private Object highlight;

    /** Creates a view and starts indexing without blocking the EDT. / EDT를 막지 않고 보기를 만들고 원문 색인을 시작한다.
     * @param source original text / 원문 */
    SourceView(String source) {
        super(new BorderLayout());
        this.source = source;
        setName("source-view");
        area.setName("source-text");
        area.setEditable(false);
        area.setTabSize(4);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        query.setName("source-query");
        result.setName("source-result");
        position.setName("source-position");
        scroll.setRowHeaderView(numbers);
        add(searchBar(), BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
        add(commandBar(), BorderLayout.SOUTH);
        previousSpan.setVisible(false);
        nextSpan.setVisible(false);
        followTyping = new Timer(180, new ActionListener() {
            /** Starts the settled query. / 입력을 마친 검색어로 검색한다.
             * @param e timer event / 타이머 이벤트 */
            public void actionPerformed(ActionEvent e) {
                startSearch();
            }
        });
        followTyping.setRepeats(false);
        wireSearch();
        wireSelection();
        indexSource();
    }

    /** Builds the search toolbar. / 검색 도구 모음을 만든다.
     * @return search controls / 검색 컨트롤 */
    private JPanel searchBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEADING));
        JLabel label = new JLabel(text("Find", "찾기"));
        label.setLabelFor(query);
        bar.add(label);
        bar.add(query);
        bar.add(matchCase);
        bar.add(findButton(text("Previous", "이전"), -1));
        bar.add(findButton(text("Next", "다음"), 1));
        bar.add(result);
        return bar;
    }

    /** Builds and binds a result navigation button. / 일치 결과 이동 단추를 만들고 동작을 연결한다.
     * @param label action text / 동작 문구
     * @param direction +1 for next, -1 for previous / 다음이면 +1, 이전이면 -1
     * @return navigation button / 이동 단추 */
    private JButton findButton(String label, final int direction) {
        JButton button = new JButton(label);
        button.setName(direction < 0 ? "source-find-previous" : "source-find-next");
        button.addActionListener(new ActionListener() {
            /** Updates the active match. / 현재 검색 결과를 이동한다.
             * @param e click event / 클릭 이벤트 */
            public void actionPerformed(ActionEvent e) {
                navigateMatches(direction);
            }
        });
        return button;
    }

    /** Creates the source display and file actions. / 원문 표시와 파일 명령을 만든다.
     * @return command toolbar / 명령 도구 모음 */
    private JPanel commandBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEADING));
        final JCheckBox wrap = new JCheckBox(text("Wrap lines", "자동 줄바꿈"));
        wrap.setName("source-wrap");
        wrap.addActionListener(new ActionListener() {
            /** Changes wrapping and aligns the line number gutter. / 줄바꿈을 바꾸고 줄 번호를 다시 맞춘다.
             * @param e click event / 클릭 이벤트 */
            public void actionPerformed(ActionEvent e) {
                area.setLineWrap(wrap.isSelected());
                numbers.revalidate();
                numbers.repaint();
            }
        });
        bar.add(wrap);
        bar.add(previousSpan);
        bar.add(nextSpan);
        bar.add(position);
        previousSpan.addActionListener(new ActionListener() {
            /** Shows the previous span. / 이전 구간을 표시한다.
             * @param e click event / 클릭 이벤트 */
            public void actionPerformed(ActionEvent e) {
                showSpan(span - 1);
            }
        });
        nextSpan.addActionListener(new ActionListener() {
            /** Shows the next span. / 다음 구간을 표시한다.
             * @param e click event / 클릭 이벤트 */
            public void actionPerformed(ActionEvent e) {
                showSpan(span + 1);
            }
        });
        bar.add(new JButton(new AbstractAction(text("Copy", "복사")) {
            /** Copies the current selection. / 현재 선택을 복사한다.
             * @param e click event / 클릭 이벤트 */
            public void actionPerformed(ActionEvent e) {
                copy();
            }
        }));
        bar.add(new JButton(new AbstractAction(text("Select All", "모두 선택")) {
            /** Selects the original source. / 원문 전체를 선택한다.
             * @param e click event / 클릭 이벤트 */
            public void actionPerformed(ActionEvent e) {
                selectAllSource();
            }
        }));
        bar.add(new JButton(new AbstractAction(text("Save", "저장")) {
            /** Opens the source export chooser. / 원문 저장 위치를 선택한다.
             * @param e click event / 클릭 이벤트 */
            public void actionPerformed(ActionEvent e) {
                chooseSave();
            }
        }));
        return bar;
    }

    /** Coordinates document edits, Return, and the case option. / 검색어 편집·Enter·대소문자 옵션을 연결한다. */
    private void wireSearch() {
        query.getDocument().addDocumentListener(new DocumentListener() {
            /** Invalidates results after text entry. / 문자 입력 후 결과를 무효화한다.
             * @param e document change / 문서 변경 */
            public void insertUpdate(DocumentEvent e) {
                queueSearch();
            }
            /** Invalidates results after deletion. / 문자 삭제 후 결과를 무효화한다.
             * @param e document change / 문서 변경 */
            public void removeUpdate(DocumentEvent e) {
                queueSearch();
            }
            /** Handles document attribute changes. / 문서 속성 변경을 처리한다.
             * @param e document change / 문서 변경 */
            public void changedUpdate(DocumentEvent e) {
                queueSearch();
            }
        });
        query.addActionListener(new ActionListener() {
            /** Selects the next result, starting a pending search immediately. / 대기 중인 검색을 시작하거나 다음 결과를 선택한다.
             * @param e field action / 입력란 동작 */
            public void actionPerformed(ActionEvent e) {
                navigateMatches(1);
            }
        });
        matchCase.addActionListener(new ActionListener() {
            /** Repeats the query with different case matching. / 대소문자 옵션을 바꿔 다시 찾는다.
             * @param e option action / 옵션 동작 */
            public void actionPerformed(ActionEvent e) {
                queueSearch();
            }
        });
    }

    /** Makes the usual selection and copy keys work across spans. / 표준 선택·복사 키를 원문 전체에서도 사용할 수 있게 한다. */
    private void wireSelection() {
        area.addCaretListener(new CaretListener() {
            /** Clears whole-source selection on a manual selection change. / 선택 범위가 바뀌면 원문 전체 선택을 해제한다.
             * @param e caret change / 커서 변경 */
            public void caretUpdate(CaretEvent e) {
                fullSelection = false;
            }
        });
        area.getActionMap().put(DefaultEditorKit.selectAllAction, new AbstractAction() {
            /** Selects the original source. / 원문 전체를 선택한다.
             * @param e key action / 키 동작 */
            public void actionPerformed(ActionEvent e) {
                selectAllSource();
            }
        });
        area.getActionMap().put(DefaultEditorKit.copyAction, new AbstractAction() {
            /** Copies the current selection. / 현재 선택을 복사한다.
             * @param e key action / 키 동작 */
            public void actionPerformed(ActionEvent e) {
                copy();
            }
        });
    }

    /** Indexes the source outside the EDT. / EDT 밖에서 원문을 색인한다. */
    private void indexSource() {
        indexing = new SwingWorker<SourceText, Void>() {
            /** Builds the source index. / 원문 구간을 색인한다.
             * @return source index / 원문 색인
             * @throws InterruptedException if indexing was cancelled / 색인 작업이 취소된 경우 */
            protected SourceText doInBackground() throws InterruptedException {
                return new SourceText(source);
            }
            /** Displays the initial span when the index is ready. / 색인이 준비되면 첫 구간을 표시한다. */
            protected void done() {
                if (indexing != this) {
                    return;
                }
                indexing = null;
                try {
                    model = get();
                    showSpan(0);
                    if (pendingLine > 0) {
                        goToLine(pendingLine);
                    }
                    startSearch();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    result.setText(text("Source unavailable", "원문을 표시할 수 없습니다"));
                }
            }
        };
        indexing.execute();
    }

    /** Shows a given original-source line, deferring until indexing completes. / 색인이 완료되면 지정한 원문 줄을 표시한다.
     * @param line one-based source line / 1부터 시작하는 원문 줄 번호 */
    void goToLine(int line) {
        if (line <= 0 || closed) {
            return;
        }
        if (model == null) {
            pendingLine = line;
            return;
        }
        pendingLine = 0;
        int offset = model.offsetForLine(line);
        showSpan(model.chunkAt(offset));
        int local = offset - model.chunk(span).start;
        area.setCaretPosition(local);
        try {
            Rectangle bounds = area.modelToView(local);
            if (bounds != null) {
                area.scrollRectToVisible(bounds);
            }
        } catch (BadLocationException ignored) {
            // 뷰포트가 아직 배치되지 않았다면 캐럿 위치만 유지한다.
        }
    }

    /** Displays one valid span. / 유효한 표시 구간 하나를 연다.
     * @param index zero-based display span / 0부터 시작하는 구간 번호 */
    private void showSpan(int index) {
        if (model == null || index < 0 || index >= model.chunkCount() || span == index) {
            return;
        }
        clearHighlight();
        span = index;
        fullSelection = false;
        area.setText(model.read(model.chunk(span)));
        area.setCaretPosition(0);
        scroll.getViewport().setViewPosition(new Point());
        boolean multiple = model.chunkCount() > 1;
        previousSpan.setVisible(multiple);
        nextSpan.setVisible(multiple);
        previousSpan.setEnabled(span > 0);
        nextSpan.setEnabled(span + 1 < model.chunkCount());
        position.setText(multiple ? (span + 1) + " / " + model.chunkCount() : "");
        numbers.revalidate();
        numbers.repaint();
    }

    /** Clears old results and schedules an updated search. / 이전 결과를 지우고 새 검색을 예약한다. */
    private void queueSearch() {
        cancelSearch();
        matches = null;
        match = -1;
        clearHighlight();
        area.select(area.getCaretPosition(), area.getCaretPosition());
        fullSelection = false;
        result.setText("");
        followTyping.restart();
    }

    /** Starts a literal search over the original source. / 전체 원문에서 리터럴 검색을 시작한다. */
    private void startSearch() {
        followTyping.stop();
        final String term = query.getText();
        if (model == null || term.length() == 0 || closed || searching != null) {
            return;
        }
        final SourceText indexed = model;
        final boolean sensitive = matchCase.isSelected();
        final int origin = indexed.chunk(span).start + area.getCaretPosition();
        result.setText(text("Searching…", "검색 중…"));
        searching = new SwingWorker<SourceText.Matches, Void>() {
            /** Searches the source without touching Swing. / Swing에 접근하지 않고 원문을 검색한다.
             * @return literal search matches / 리터럴 검색 결과
             * @throws InterruptedException if search was cancelled / 검색이 취소된 경우 */
            protected SourceText.Matches doInBackground() throws InterruptedException {
                return indexed.find(term, sensitive);
            }
            /** Installs the results only if this is still the current query. / 여전히 현재 검색에 해당하면 결과를 반영한다. */
            protected void done() {
                if (searching != this) {
                    return;
                }
                searching = null;
                try {
                    matches = get();
                    match = matches.atOrAfter(origin);
                    displayMatch();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    result.setText(text("Search failed", "검색 실패"));
                }
            }
        };
        searching.execute();
    }

    /** Moves between matches with wraparound. / 검색 결과의 처음과 끝을 이어서 이동한다.
     * @param direction +1 for next, -1 for previous / 다음이면 +1, 이전이면 -1 */
    private void navigateMatches(int direction) {
        if (matches == null) {
            startSearch();
        } else if (matches.size() > 0) {
            match = (match + direction + matches.size()) % matches.size();
            displayMatch();
        }
    }

    /** Brings the current match into view and highlights it. / 현재 검색 결과가 있는 구간을 열고 강조한다. */
    private void displayMatch() {
        if (match < 0) {
            result.setText(text("0 matches", "일치 0개"));
            return;
        }
        int offset = matches.start(match);
        showSpan(model.chunkAt(offset));
        clearHighlight();
        SourceText.Chunk chunk = model.chunk(span);
        int start = offset - chunk.start;
        int end = start + Math.min(matches.length, chunk.end - offset);
        area.select(start, end);
        fullSelection = false;
        try {
            highlight = area.getHighlighter().addHighlight(start, end, DefaultHighlighter.DefaultPainter);
            Rectangle bounds = area.modelToView(start);
            if (bounds != null) {
                area.scrollRectToVisible(bounds);
            }
        } catch (BadLocationException e) {
            clearHighlight();
        }
        result.setText((match + 1) + " / " + matches.size());
    }

    /** Removes only the search overlay. / 검색 강조 표시만 삭제한다. */
    private void clearHighlight() {
        if (highlight != null) {
            area.getHighlighter().removeHighlight(highlight);
            highlight = null;
        }
    }

    /** Marks all spans selected. / 모든 구간을 선택 상태로 표시한다. */
    private void selectAllSource() {
        area.selectAll();
        fullSelection = true;
    }

    /** Copies either the whole original or the current Swing selection. / 전체 원문 또는 현재 Swing 선택을 복사한다. */
    private void copy() {
        if (fullSelection) {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(source), null);
        } else {
            area.copy();
        }
    }

    /** Lets the user choose an export file, then saves off the EDT. / 저장할 파일을 선택한 뒤 EDT 밖에서 원문을 저장한다. */
    private void chooseSave() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        final File file = chooser.getSelectedFile();
        if (file.exists() && JOptionPane.showConfirmDialog(this, text("Replace the existing file?", "기존 파일을 덮어쓸까요?"),
                text("Save source", "원문 저장"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        new SwingWorker<Void, Void>() {
            /** Writes the accepted selection in UTF-8. / 선택한 파일에 UTF-8로 저장한다.
             * @return no value / 반환값 없음
             * @throws java.io.IOException if saving fails / 저장 실패 시 */
            protected Void doInBackground() throws java.io.IOException {
                SafeFiles.writeUtf8(file, source);
                return null;
            }
            /** Reports a write problem if the view is still open. / 보기가 열려 있으면 쓰기 문제를 보고한다. */
            protected void done() {
                try {
                    get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    if (!closed) {
                        JOptionPane.showMessageDialog(SourceView.this, e.getCause().getMessage(),
                                text("Could not save source", "원문을 저장할 수 없습니다"), JOptionPane.ERROR_MESSAGE);
                    }
                }
            }
        }.execute();
    }

    /** Cancels display work when the owning dialog is disposed. / 소유 창이 폐기되면 표시 작업을 취소한다. */
    void close() {
        closed = true;
        followTyping.stop();
        cancelSearch();
        if (indexing != null) {
            SwingWorker<SourceText, Void> old = indexing;
            indexing = null;
            old.cancel(true);
        }
    }

    /** Cancels the outgoing query and detaches its completion. / 이전 검색과 그 완료 통지를 취소한다. */
    private void cancelSearch() {
        if (searching != null) {
            SwingWorker<SourceText.Matches, Void> old = searching;
            searching = null;
            old.cancel(true);
        }
    }

    /** Chooses the source dialog language. / 소스 보기 언어를 고른다.
     * @param english English text / 영문 문구
     * @param korean Korean text / 국문 문구
     * @return localized text / 고른 문구 */
    static String text(String english, String korean) {
        return "ko".equals(Locale.getDefault().getLanguage()) ? korean : english;
    }

    /** Paints logical line numbers beside the visible text. / 표시된 원문 옆에 논리 줄 번호를 그린다. */
    private final class LineNumbers extends JComponent {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;

        /** Identifies the gutter. / 줄 번호 영역에 이름을 붙인다. */
        LineNumbers() {
            setName("source-line-numbers");
        }

        /** Reserves width for the largest line number in this span. / 현재 구간에 필요한 줄 번호 너비를 확보한다.
         * @return gutter dimensions / 줄 번호 영역 크기 */
        public Dimension getPreferredSize() {
            int lastLine = model == null ? 1 : model.chunk(span).firstLine + area.getLineCount() - 1;
            FontMetrics metrics = getFontMetrics(area.getFont());
            return new Dimension(12 + metrics.stringWidth(String.valueOf(lastLine)), area.getPreferredSize().height);
        }

        /** Draws only visible logical lines, even in wrap mode. / 자동 줄바꿈 중에도 보이는 논리 줄 번호만 그린다.
         * @param graphics paint context / 그리기 문맥 */
        protected void paintComponent(Graphics graphics) {
            Rectangle clip = graphics.getClipBounds();
            graphics.setColor(area.getBackground());
            graphics.fillRect(clip.x, clip.y, clip.width, clip.height);
            if (model == null) {
                return;
            }
            SourceText.Chunk chunk = model.chunk(span);
            graphics.setFont(area.getFont());
            FontMetrics metrics = graphics.getFontMetrics();
            graphics.setColor(area.isEnabled() ? area.getForeground() : Color.GRAY);
            try {
                int first = area.getLineOfOffset(area.viewToModel(new Point(0, clip.y)));
                // 화면 범위를 벗어나는 줄부터는 Swing 뷰에 위치를 요청하지 않는다.
                for (int line = first; line < area.getLineCount(); line++) {
                    Rectangle row = area.modelToView(area.getLineStartOffset(line));
                    if (row == null || row.y >= clip.y + clip.height) {
                        break;
                    }
                    String label = line == 0 && chunk.continuation ? "…" : String.valueOf(chunk.firstLine + line);
                    graphics.drawString(label, getWidth() - metrics.stringWidth(label) - 6, row.y + metrics.getAscent());
                }
            } catch (BadLocationException e) {
                // 모델이 교체되는 경계에서 유효하지 않은 위치는 그리지 않는다.
            }
        }
    }
}
