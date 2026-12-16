package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.HyperlinkListener;

/** Optional Swing component for opening and displaying PDF documents. / PDF 문서를 열고 표시하는 선택형 Swing 컴포넌트. */
public class PdfViewer extends JPanel {
    /** Swing serialization identifier. / Swing 직렬화 식별자. */
    private static final long serialVersionUID = 1L;
    /** Property fired on the EDT when the document status changes. / 문서 상태가 바뀔 때 EDT에서 통지하는 속성. */
    public static final String PROPERTY_STATUS = "status";
    /** Property fired when the page count changes. / 쪽 수가 바뀔 때 통지하는 속성. */
    public static final String PROPERTY_PAGE_COUNT = "pageCount";
    /** Property fired when the current page number changes. / 현재 쪽 번호가 바뀔 때 통지하는 속성. */
    public static final String PROPERTY_PAGE_NUMBER = "pageNumber";
    /** Property fired when the effective display zoom changes. / 유효 표시 확대율이 바뀔 때 통지하는 속성. */
    public static final String PROPERTY_ZOOM = "zoom";
    /** Smallest supported numeric zoom. / 지원하는 수치 확대율의 최솟값. */
    private static final double MIN_ZOOM = .1;
    /** Largest supported numeric zoom. / 지원하는 수치 확대율의 최댓값. */
    private static final double MAX_ZOOM = 8;
    /** Name of the scrollable document card. / 스크롤 가능한 문서 카드의 이름. */
    private static final String DOCUMENT_CARD = "document";
    /** Name of the loading or status card. / 로딩 또는 상태 카드의 이름. */
    private static final String STATUS_CARD = "status";

    /** Selects how the current zoom responds to viewport changes. / 뷰포트 변경에 현재 확대율이 반응하는 방식을 선택한다. */
    private enum Fit {
        /** Use a fixed zoom. / 고정 확대율을 사용한다. */
        FIXED,
        /** Fit the selected page width. / 선택한 쪽 너비에 맞춘다. */
        WIDTH,
        /** Fit the selected page height for an internal destination. / 내부 목적지에서 선택한 쪽 높이에 맞춘다. */
        HEIGHT,
        /** Fit the full selected page. / 선택한 쪽 전체에 맞춘다. */
        PAGE
    }

    /** Lifecycle status of the selected PDF source. / 선택한 PDF 원본의 수명 상태. */
    public enum Status {
        /** No document has been selected. / 문서를 선택하지 않은 상태. */
        EMPTY,
        /** A source is being staged or opened. / 원본을 보관하거나 여는 중인 상태. */
        LOADING,
        /** The selected document is available. / 선택한 문서를 사용할 수 있는 상태. */
        READY,
        /** The source needs a valid document password. / 유효한 문서 암호가 필요한 상태. */
        PASSWORD_REQUIRED,
        /** The document could not be opened. / 문서를 열지 못한 상태. */
        ERROR,
        /** This component has released its resources. / 컴포넌트가 자원을 해제한 상태. */
        DISPOSED
    }

    /** EDT status line for load and failure details. / 로드와 실패 정보를 표시하는 EDT 상태 줄. */
    private final JLabel statusLabel = new JLabel("", SwingConstants.CENTER);
    /** Status line for an explicit output action. / 명시 출력 동작의 상태 표시줄. */
    private final JLabel outputLabel = new JLabel("", SwingConstants.CENTER);
    /** Password editor shown only for a locked document. / 잠긴 문서에서만 표시하는 암호 편집기. */
    private final JPasswordField passwordField = new JPasswordField(16);
    /** Keeps the prompt with the document instead of opening a detached dialog. / 분리 대화상자 대신 문서 안에 프롬프트를 유지한다. */
    private final JPanel passwordPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
    /** Serial document worker so engine reads for a viewer do not overlap. / 뷰어의 엔진 읽기가 겹치지 않게 하는 순차 문서 작업기. */
    private final ExecutorService worker = Executors.newSingleThreadExecutor(new ThreadFactory() {
        /** Creates the owned background worker. / 소유한 백그라운드 작업 스레드를 만든다.
         * @param task worker loop / 작업 스레드 루프
         * @return daemon thread / 데몬 스레드
         */
        public Thread newThread(Runnable task) {
            Thread thread = new Thread(task, "swingwebpanel-pdf-viewer");
            thread.setDaemon(true);
            return thread;
        }
    });
    /** Serial queue for user-authorized saves or printing without blocking viewport work. / 뷰포트 작업을 막지 않고 사용자가 요청한 저장이나 인쇄를 처리하는 순차 큐. */
    private final ExecutorService outputs = Executors.newSingleThreadExecutor(new ThreadFactory() {
        /** Creates the owned output worker. / 소유한 출력 작업 스레드를 만든다.
         * @param task output task loop / 출력 작업 루프
         * @return daemon output thread / 데몬 출력 스레드
         */
        public Thread newThread(Runnable task) {
            Thread thread = new Thread(task, "swingwebpanel-pdf-output");
            thread.setDaemon(true);
            return thread;
        }
    });
    /** Continuously stacked document pages. / 연속으로 배치한 문서 쪽. */
    private final PdfViewerCanvas canvas = new PdfViewerCanvas(worker);
    /** Scroll pane for independent document viewing. / 독립 문서 보기용 스크롤 창. */
    private final JScrollPane scroll = new JScrollPane(canvas);
    /** Switches between the status view and the scrolled document. / 상태 화면과 스크롤 문서 화면을 전환한다. */
    private final CardLayout cardLayout = new CardLayout();
    /** Central area containing document and status cards. / 문서와 상태 카드를 가진 중앙 영역. */
    private final JPanel cards = new JPanel(cardLayout);
    /** Toolbar for document navigation. / 문서 이동 도구 모음. */
    private final JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 4));
    /** Editable page number or label. / 편집할 수 있는 쪽 번호 또는 레이블. */
    private final JTextField pageField = new JTextField(5);
    /** Context menu for document surface operations. / 문서 영역 동작의 컨텍스트 메뉴. */
    private final JPopupMenu documentMenu = new JPopupMenu();
    /** Read-only document page count. / 읽기 전용 문서 쪽 수. */
    private final JLabel pageTotal = new JLabel();
    /** Applies all toolbar commands. / 모든 도구 모음 명령을 적용한다. */
    private final ActionListener navigation = new ActionListener() {
        /** Runs the command of a toolbar control. / 도구 모음 컨트롤의 명령을 실행한다.
         * @param event toolbar action / 도구 모음 동작
         */
        public void actionPerformed(ActionEvent event) {
            navigate(event.getActionCommand());
        }
    };

    /** Latest published status. / 가장 최근 확정한 상태. */
    private volatile Status status = Status.EMPTY;
    /** Latest published display message. / 가장 최근 확정한 표시 메시지. */
    private volatile String statusText = "";
    /** Published page count, zero while no PDF is ready. / 확정한 쪽 수, 준비한 PDF가 없으면 0. */
    private volatile int pageCount;
    /** Published one-based current page number. / 확정한 1부터 시작하는 현재 쪽 번호. */
    private volatile int pageNumber;
    /** Published current page label. / 확정한 현재 쪽 레이블. */
    private volatile String pageLabel = "";
    /** Published effective zoom. / 확정한 유효 확대율. */
    private volatile double zoom = 1;
    /** Immediate disposal guard for calls from any thread. / 모든 스레드에서 호출하는 즉시 폐기 검사. */
    private volatile boolean disposed;
    /** Registered outline sources for subsequently selected documents. / 이후 선택할 문서의 등록 외곽선 원본. */
    private volatile PdfFallbackFonts fallbackFonts = PdfFallbackFonts.EMPTY;

    /** Generation selected by the event thread and read by callers submitting passwords. / 이벤트 스레드가 정하고 암호 제출 호출자가 읽는 원본의 세대. */
    private volatile long generation;
    /** Source for the current document or password retry, owned by the event thread. / 이벤트 스레드가 소유하는 현재 문서 또는 암호 재시도 원본. */
    private PdfViewerSource source;
    /** Outline snapshot for the current source and its password retries. / 현재 원본과 암호 재시도에 사용하는 외곽선 구성. */
    private PdfFallbackFonts sourceFonts = PdfFallbackFonts.EMPTY;
    /** Viewer ownership of the file and backing source. / 파일과 원본에 대한 뷰어 소유권. */
    private PdfViewerDocument document;
    /** Renderer belonging to the current file. / 현재 파일의 렌더러. */
    private PdfPageRenderer renderer;
    /** Parsed optional page labels for the current file. / 현재 파일에서 읽은 선택 쪽 레이블. */
    private PdfPageLabels labels;
    /** Current open task owned by the event thread. / 이벤트 스레드가 소유하는 현재 열기 작업. */
    private Future<?> opening;
    /** Owned password copy even if its open task is cancelled before it starts. / 열기 작업이 시작 전에 취소되어도 소유하는 암호 사본. */
    private char[] pendingPassword;
    /** Current viewport scaling mode, owned by the EDT. / EDT가 소유한 현재 뷰포트 확대 방식. */
    private Fit fit = Fit.FIXED;
    /** Prevents programmatic layout changes from replacing the selected page. / 프로그램 배치 변경이 선택 쪽을 바꾸지 않게 한다. */
    private boolean adjustingView;
    /** Latest active document search. / 가장 최근에 실행 중인 문서 검색. */
    private Future<?> search;
    /** Guards search results after cancellation or a later query. / 취소나 더 최근 검색 뒤의 결과를 구분한다. */
    private int searchGeneration;
    /** Last queried text in the current document for repeated searches. / 같은 문서에서 반복 검색에 사용하는 마지막 검색 문자열. */
    private String query = "";

    /** Creates an empty PDF viewer with a document-local password prompt. / 문서 내부 암호 입력을 갖춘 빈 PDF 뷰어를 만든다. */
    public PdfViewer() {
        super(new BorderLayout());
        JButton unlock = new JButton("Open");
        ActionListener retry = new ActionListener() {
            /** Submits the password typed into this viewer. / 이 뷰어에 입력한 암호를 제출한다.
             * @param event password field or button action / 암호 입력칸 또는 단추 동작
             */
            public void actionPerformed(ActionEvent event) {
                char[] entered = passwordField.getPassword();
                passwordField.setText("");
                try {
                    if (!disposed && status == Status.PASSWORD_REQUIRED) {
                        setPassword(entered);
                    }
                } finally {
                    Arrays.fill(entered, '\0');
                }
            }
        };
        unlock.addActionListener(retry);
        passwordField.addActionListener(retry);
        passwordPanel.add(new JLabel("Password"));
        passwordPanel.add(passwordField);
        passwordPanel.add(unlock);
        passwordPanel.setVisible(false);
        initializeNavigation();
        cards.add(statusLabel, STATUS_CARD);
        cards.add(scroll, DOCUMENT_CARD);
        add(toolbar, BorderLayout.NORTH);
        add(cards, BorderLayout.CENTER);
        JPanel messages = new JPanel(new BorderLayout());
        messages.add(passwordPanel, BorderLayout.NORTH);
        messages.add(outputLabel, BorderLayout.SOUTH);
        outputLabel.setVisible(false);
        add(messages, BorderLayout.SOUTH);
    }

    /** Replaces this viewer's fallback font files for subsequent documents. / 이 뷰어가 이후에 열 문서의 대체 글꼴 파일을 교체한다.
     * Files are read synchronously. Call with no arguments to clear the registration.
     * 파일을 동기로 읽는다. 등록을 해제하려면 인수 없이 호출한다.
     * @param files single-face TrueType outline files in fallback order / 사용 순서대로 지정한 단일 TrueType 외곽선 글꼴 파일
     * @throws IOException if a file cannot be read or loaded / 파일을 읽거나 글꼴을 불러올 수 없을 때
     * @throws IllegalArgumentException for a null list, null element or too many files / 목록이나 요소가 null이거나 파일 수를 초과할 때
     * @throws IllegalStateException if the viewer is disposed / 뷰어를 폐기했을 때
     */
    public void setFallbackFontFiles(File... files) throws IOException {
        checkAlive();
        PdfFallbackFonts replacement = PdfFallbackFonts.load(files);
        synchronized (this) {
            checkAlive();
            fallbackFonts = replacement;
        }
    }

    /** Opens a PDF from a URL on the document worker. / 문서 작업 스레드에서 URL의 PDF를 연다.
     * @param url PDF document address / PDF 문서 주소
     * @throws IllegalArgumentException if the address is null / 주소가 null일 때
     * @throws IllegalStateException if this viewer is disposed / 뷰어를 폐기했을 때
     */
    public void setSource(URL url) {
        if (url == null) {
            throw new IllegalArgumentException("PDF URL is required");
        }
        select(new PdfViewerSource(url, null, null, false));
    }

    /** Opens a PDF from a local file on the document worker. / 문서 작업 스레드에서 로컬 파일의 PDF를 연다.
     * @param local PDF document file / PDF 문서 파일
     * @throws IllegalArgumentException if the file is null / 파일이 null일 때
     * @throws IllegalStateException if this viewer is disposed / 뷰어를 폐기했을 때
     */
    public void setSource(File local) {
        if (local == null) {
            throw new IllegalArgumentException("PDF file is required");
        }
        try {
            select(new PdfViewerSource(local.toURI().toURL(), local.getAbsoluteFile(), null, false));
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** Opens a defensive copy of the supplied PDF data. / 제공한 PDF 자료의 방어 사본을 연다.
     * @param bytes original byte array / 원래 바이트 배열
     * @throws IllegalArgumentException if the array is null or empty / 배열이 null이거나 비었을 때
     * @throws IllegalStateException if this viewer is disposed / 뷰어를 폐기했을 때
     */
    public void setSource(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("PDF bytes are required");
        }
        checkAlive();
        select(new PdfViewerSource(null, null, bytes.clone(), false));
    }

    /** Retries a locked document with a copied password. / 복사한 암호로 잠긴 문서를 다시 연다.
     * @param password supplied PDF password / 제공한 PDF 암호
     * @throws IllegalArgumentException if the array is null / 배열이 null일 때
     * @throws IllegalStateException if no active document is waiting for a password / 암호를 기다리는 활성 문서가 없을 때
     */
    public void setPassword(char[] password) {
        if (password == null) {
            throw new IllegalArgumentException("PDF password is required");
        }
        checkAlive();
        if (status != Status.PASSWORD_REQUIRED) {
            throw new IllegalStateException("The selected PDF is not waiting for a password.");
        }
        final char[] secret = password.clone();
        final long selectedGeneration = generation;
        onEdt(new Runnable() {
            /** Retries only while the current source is still awaiting a password. / 현재 원본이 아직 암호를 기다릴 때만 재시도한다. */
            public void run() {
                if (!disposed && status == Status.PASSWORD_REQUIRED && generation == selectedGeneration) {
                    startOpen(source, secret);
                } else {
                    Arrays.fill(secret, '\0');
                }
            }
        });
    }

    /** Returns the last document status published by the viewer. / 뷰어가 마지막으로 확정한 문서 상태를 반환한다.
     * @return document status / 문서 상태
     */
    public Status getStatus() {
        return status;
    }

    /** Returns the current status message. / 현재 상태 메시지를 반환한다.
     * @return message or empty string / 메시지 또는 빈 문자열
     */
    public String getStatusText() {
        return statusText;
    }

    /** Returns the page count of the open document. / 열린 문서의 쪽 수를 반환한다.
     * @return page count, or zero before a document is ready / 쪽 수 또는 문서 준비 전이면 0
     */
    public int getPageCount() {
        return pageCount;
    }

    /** Returns the current one-based page number. / 현재 1부터 시작하는 쪽 번호를 반환한다.
     * @return selected page or zero when none is selected / 선택 쪽 또는 선택하지 않았으면 0
     */
    public int getPageNumber() {
        return pageNumber;
    }

    /** Returns the display label of the current page. / 현재 쪽의 표시 레이블을 반환한다.
     * @return label or empty string when no page is selected / 레이블 또는 선택 쪽이 없으면 빈 문자열
     */
    public String getPageLabel() {
        return pageLabel;
    }

    /** Selects a one-based page and scrolls to it. / 1부터 시작하는 쪽을 선택해 스크롤한다.
     * @param page one-based page number / 1부터 시작하는 쪽 번호
     * @throws IllegalArgumentException if the number is out of range / 번호가 범위를 벗어났을 때
     * @throws IllegalStateException after disposal / 폐기 이후 호출 시
     */
    public void setPageNumber(final int page) {
        checkAlive();
        if (page < 1 || page > pageCount) {
            throw new IllegalArgumentException("PDF page is outside the document.");
        }
        onEdt(new Runnable() {
            /** Selects the requested page if it still belongs to the document. / 요청한 쪽이 여전히 문서에 있으면 선택한다. */
            public void run() {
                showPage(page);
            }
        });
    }

    /** Moves back one physical page when available. / 가능한 경우 물리 쪽 하나를 뒤로 이동한다. */
    public void previousPage() {
        stepPage(-1);
    }

    /** Moves forward one physical page when available. / 가능한 경우 물리 쪽 하나를 앞으로 이동한다. */
    public void nextPage() {
        stepPage(1);
    }

    /** Returns the displayed zoom, with one meaning 100 percent. / 1을 100퍼센트로 하는 표시 확대율을 반환한다.
     * @return current effective zoom / 현재 유효 확대율
     */
    public double getZoom() {
        return zoom;
    }

    /** Selects numeric zoom rather than a viewport fitting mode. / 뷰포트 맞춤을 해제하고 수치 확대율을 선택한다.
     * @param scale zoom in the inclusive range 0.1 through 8 / 0.1부터 8까지의 확대율
     * @throws IllegalArgumentException on a zoom outside the range / 확대율이 범위를 벗어났을 때
     * @throws IllegalStateException after disposal / 폐기 이후 호출 시
     */
    public void setZoom(double scale) {
        if (!(scale >= MIN_ZOOM && scale <= MAX_ZOOM)) {
            throw new IllegalArgumentException("PDF zoom must be between 0.1 and 8.");
        }
        setFit(Fit.FIXED, scale);
    }

    /** Fits the current page width to the viewport. / 현재 쪽의 너비를 뷰포트에 맞춘다. */
    public void fitWidth() {
        setFit(Fit.WIDTH, zoom);
    }

    /** Fits the current page height and width to the viewport. / 현재 쪽의 높이와 너비를 뷰포트에 맞춘다. */
    public void fitPage() {
        setFit(Fit.PAGE, zoom);
    }

    /** Saves a copy of the currently selected PDF to the given file. / 현재 선택한 PDF의 사본을 지정 파일에 저장한다.
     * @param destination output PDF file / 출력 PDF 파일
     * @throws IllegalArgumentException if the destination is null / 대상이 null일 때
     * @throws IllegalStateException after disposal or before a source is ready / 폐기했거나 원본이 준비되지 않았을 때
     */
    public void save(final File destination) {
        if (destination == null) {
            throw new IllegalArgumentException("PDF output file is required.");
        }
        checkAlive();
        if (status != Status.READY) {
            throw new IllegalStateException("No PDF is ready to save.");
        }
        onEdt(new Runnable() {
            /** Holds the selected document while writing its original bytes. / 원본 바이트를 쓰는 동안 선택 문서를 보유한다. */
            public void run() {
                if (document != null && !disposed) {
                    output(document, "Saving PDF...", "PDF saved.", new Output() {
                        /** Writes the selected PDF source. / 선택한 PDF 원본을 쓴다.
                         * @param selected retained document / 보유한 문서
                         * @throws IOException on output failure / 출력 실패 시
                         */
                        public void run(PdfViewerDocument selected) throws IOException {
                            selected.source.save(destination);
                        }
                    });
                }
            }
        });
    }

    /** Offers printing of the currently selected open PDF. / 현재 선택한 열린 PDF의 인쇄를 제시한다.
     * @throws IllegalStateException after disposal or before a PDF is ready / 폐기했거나 PDF가 준비되지 않았을 때
     */
    public void print() {
        queuePrint(null, true);
    }

    /** Prints the open PDF with a caller-configured print service. / 호출자가 설정한 인쇄 서비스로 열린 PDF를 인쇄한다.
     * The viewer owns the job until its asynchronous output finishes. / 비동기 출력이 끝날 때까지 뷰어가 작업을 소유한다.
     * @param job configured job; its Pageable is assigned by this viewer / 설정한 인쇄 작업. Pageable은 뷰어가 지정한다
     * @param dialog whether to show the job's print dialog / 인쇄 작업의 대화 상자를 표시할지 여부
     * @throws IllegalArgumentException if job is null / job이 null일 때
     * @throws IllegalStateException after disposal or before a PDF is ready / 폐기했거나 PDF가 준비되지 않았을 때 */
    public void print(PrinterJob job, boolean dialog) {
        if (job == null) {
            throw new IllegalArgumentException("Print job is required");
        }
        queuePrint(job, dialog);
    }

    /** Requests printing on the EDT with the supplied job or the default one. / 지정 또는 기본 인쇄 작업을 EDT에서 요청한다.
     * @param job configured job or null to create one / 설정한 인쇄 작업, 새로 만들면 null
     * @param dialog whether to show the print dialog / 인쇄 대화 상자 표시 여부 */
    private void queuePrint(final PrinterJob job, final boolean dialog) {
        checkAlive();
        if (status != Status.READY) {
            throw new IllegalStateException("No PDF is ready to print.");
        }
        onEdt(new Runnable() {
            /** Opens the print dialog for the selected document. / 선택 문서의 인쇄 대화상자를 연다. */
            public void run() {
                if (!disposed && document != null && pageCount != 0) {
                    printDocument(document, job, dialog);
                }
            }
        });
    }

    /** Creates the job used by the standalone viewer print dialog. / 독립 뷰어의 인쇄 대화상자에서 사용할 작업을 만든다.
     * @return print job for the current call / 현재 호출에 사용할 인쇄 작업
     */
    protected PrinterJob createPrinterJob() {
        return PrinterJob.getPrinterJob();
    }

    /** Registers a listener for external PDF link activation. / 외부 PDF 링크 활성화 리스너를 등록한다.
     * @param listener Swing hyperlink listener / Swing 하이퍼링크 리스너
     * @throws IllegalArgumentException if listener is null / 리스너가 null일 때
     * @throws IllegalStateException after disposal / 폐기 이후 호출 시
     */
    public void addHyperlinkListener(HyperlinkListener listener) {
        checkAlive();
        if (listener == null) {
            throw new IllegalArgumentException("A hyperlink listener is required.");
        }
        listenerList.add(HyperlinkListener.class, listener);
    }

    /** Removes a registration for external PDF link activation. / 외부 PDF 링크 활성화 등록을 제거한다.
     * @param listener previous Swing listener / 전에 등록한 Swing 리스너
     * @throws IllegalArgumentException if listener is null / 리스너가 null일 때
     * @throws IllegalStateException after disposal / 폐기 이후 호출 시
     */
    public void removeHyperlinkListener(HyperlinkListener listener) {
        checkAlive();
        if (listener == null) {
            throw new IllegalArgumentException("A hyperlink listener is required.");
        }
        listenerList.remove(HyperlinkListener.class, listener);
    }

    /** Finds text in the current document and reveals a matching page. / 현재 문서에서 텍스트를 찾아 일치하는 쪽을 표시한다.
     * @param text search text, matched without case / 대소문자 구분 없이 찾을 텍스트
     * @throws IllegalArgumentException if text is null or empty / 텍스트가 null이거나 비었을 때
     * @throws IllegalStateException after disposal or when no document is open / 폐기했거나 열린 문서가 없을 때
     */
    public void findText(final String text) {
        checkAlive();
        if (text == null || text.length() == 0) {
            throw new IllegalArgumentException("Search text is required.");
        }
        if (status != Status.READY) {
            throw new IllegalStateException("No PDF is ready to search.");
        }
        onEdt(new Runnable() {
            /** Queues the latest text search on the viewer worker. / 최신 텍스트 검색을 뷰어 작업 스레드에 예약한다. */
            public void run() {
                if (!disposed && pageCount > 0 && renderer != null) {
                    startSearch(text);
                }
            }
        });
    }

    /** Copies the current page's extracted text to the system clipboard when available. / 사용할 수 있으면 현재 쪽의 추출 텍스트를 시스템 클립보드에 복사한다.
     * @throws IllegalStateException after disposal or when no document is open / 폐기했거나 열린 문서가 없을 때
     */
    public void copyPageText() {
        checkAlive();
        if (status != Status.READY) {
            throw new IllegalStateException("No page is ready to copy.");
        }
        onEdt(new Runnable() {
            /** Captures the currently selected page for extraction. / 추출할 현재 선택 쪽을 보관한다. */
            public void run() {
                if (!disposed && pageNumber > 0 && renderer != null) {
                    copyText(renderer, pageNumber - 1, generation);
                }
            }
        });
    }

    /** Sends extracted text to the system clipboard. / 추출한 텍스트를 시스템 클립보드에 보낸다.
     * @param text selected page text / 선택 쪽 텍스트
     */
    protected void copyToClipboard(String text) {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
    }

    /** Queues a case-insensitive text search by physical page with wraparound. / 물리 쪽을 순환하는 대소문자 무관 텍스트 검색을 예약한다.
     * @param text requested text / 요청한 텍스트
     */
    private void startSearch(String text) {
        cancelSearch();
        final String wanted = text.toLowerCase(Locale.ROOT);
        final PdfPageRenderer current = renderer;
        final int count = pageCount;
        final int first = pageNumber - 1 + (query.equals(wanted) ? 1 : 0);
        final int sequence = searchGeneration;
        final long ticket = generation;
        query = wanted;
        search = worker.submit(new Runnable() {
            /** Visits each page at most once using the engine's text-only path. / 엔진의 텍스트 전용 경로로 각 쪽을 최대 한 번 방문한다. */
            public void run() {
                int found = 0;
                // 현재 또는 다음 쪽부터 순서대로 찾으며 문서 끝에서 처음으로 돌아온다.
                for (int i = 0; i < count && !Thread.currentThread().isInterrupted(); i++) {
                    int page = (first + i) % count;
                    try {
                        if (current.extractText(page).toLowerCase(Locale.ROOT).indexOf(wanted) >= 0) {
                            found = page + 1;
                            break;
                        }
                    } catch (IOException ignored) {
                        // 손상된 쪽 텍스트만 건너뛰고 다른 쪽은 계속 검색한다.
                    }
                }
                final int match = found;
                SwingUtilities.invokeLater(new Runnable() {
                    /** Applies the latest search result to the original document. / 원래 문서에 가장 최근 검색 결과를 적용한다. */
                    public void run() {
                        if (!disposed && ticket == generation && sequence == searchGeneration) {
                            search = null;
                            if (match == 0) {
                                report("Text not found.");
                            } else {
                                showPage(match);
                                if (!disposed && ticket == generation) {
                                    report("Found on page " + pageLabel + ".");
                                }
                            }
                        }
                    }
                });
            }
        });
        report("Searching PDF...");
    }

    /** Cancels a queued search and discards any pending result. / 예약한 검색을 취소하고 대기 결과를 버린다. */
    private void cancelSearch() {
        searchGeneration++;
        if (search != null) {
            search.cancel(true);
            search = null;
        }
    }

    /** Extracts requested page text and transfers it on the event thread. / 요청한 쪽의 텍스트를 추출해 이벤트 스레드에서 전달한다.
     * @param current captured renderer / 보관한 렌더러
     * @param page zero-based page to copy / 0부터 시작하는 복사할 쪽 번호
     * @param ticket source generation / 원본 세대
     */
    private void copyText(final PdfPageRenderer current, final int page, final long ticket) {
        worker.submit(new Runnable() {
            /** Reads the text without rasterizing the page. / 쪽을 래스터화하지 않고 텍스트를 읽는다. */
            public void run() {
                String extracted = null;
                try {
                    extracted = current.extractText(page);
                } catch (IOException ignored) {
                    // 현재 문서에서만 추출 오류를 표시하도록 결과를 EDT로 넘긴다.
                }
                final String text = extracted;
                SwingUtilities.invokeLater(new Runnable() {
                    /** Copies text only while the source is still current. / 원본이 아직 현재 문서일 때만 텍스트를 복사한다. */
                    public void run() {
                        if (!disposed && ticket == generation) {
                            if (text == null) {
                                report("Unable to read PDF page text.");
                            } else {
                                try {
                                    copyToClipboard(text);
                                    report("Page text copied.");
                                } catch (RuntimeException unavailable) {
                                    report("The clipboard is unavailable.");
                                }
                            }
                        }
                    }
                });
            }
        });
    }

    /** Prompts for a destination for the currently displayed PDF. / 현재 표시 중인 PDF의 저장 위치를 요청한다. */
    private void chooseSave() {
        if (GraphicsEnvironment.isHeadless() || document == null) {
            return;
        }
        PdfViewerDocument selected = document;
        JFileChooser chooser = new JFileChooser();
        URL location = selected.source.location;
        String suggested = location == null ? "" : new File(location.getPath()).getName();
        chooser.setSelectedFile(new File(suggested.length() == 0 ? "document.pdf" : suggested));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File destination = chooser.getSelectedFile();
            boolean allowed = !destination.exists() || JOptionPane.showConfirmDialog(this,
                    "Replace " + destination.getName() + "?", "Save PDF", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
            if (allowed && !disposed && document == selected) {
                save(destination);
            }
        }
    }

    /** Captures print settings on the EDT, then queues the generated print book. / EDT에서 인쇄 설정을 보관하고 생성한 인쇄 책자를 예약한다.
     * @param selected retained document at command activation / 명령 활성화 시점에 보유한 문서
     * @param configured print job provided by the caller or null / 호출자가 제공한 인쇄 작업 또는 null
     * @param dialog whether to show the job's native dialog / 작업의 인쇄 대화 상자를 표시할지 여부
     */
    private void printDocument(final PdfViewerDocument selected, PrinterJob configured, boolean dialog) {
        selected.retain();
        try {
            final PrinterJob job = configured == null ? createPrinterJob() : configured;
            job.setPageable(new PdfPrintBook(selected.renderer));
            if ((!dialog || job.printDialog()) && !disposed) {
                output(selected, "Printing PDF...", "PDF print job sent.", new Output() {
                    /** Prints the captured document with the configured service. / 설정한 서비스에서 보관한 문서를 인쇄한다.
                     * @param document retained source / 보유한 원본
                     * @throws PrinterException on print failure / 인쇄 실패 시
                     */
                    public void run(PdfViewerDocument document) throws PrinterException {
                        job.print();
                    }
                });
            }
        } catch (RuntimeException e) {
            report(e.getMessage() == null ? "PDF print dialog is unavailable." : e.getMessage());
        } finally {
            selected.release();
        }
    }

    /** A user-authorized output operation running with a retained document. / 보유한 문서에서 실행하는 사용자 승인 출력 작업. */
    private interface Output {
        /** Runs the output task outside the event thread. / 이벤트 스레드 밖에서 출력 작업을 실행한다.
         * @param selected retained document / 보유한 문서
         * @throws Exception when the output cannot complete / 출력을 완료할 수 없을 때
         */
        void run(PdfViewerDocument selected) throws Exception;
    }

    /** Queues an output task while retaining the document until it finishes. / 작업이 끝날 때까지 문서를 보유하며 출력 작업을 예약한다.
     * @param selected current document at invocation / 호출 시점의 현재 문서
     * @param progress status while running / 실행 중 상태
     * @param success status on success / 성공 상태
     * @param operation background output work / 백그라운드 출력 작업
     */
    private void output(final PdfViewerDocument selected, String progress, final String success, final Output operation) {
        selected.retain();
        outputs.submit(new Runnable() {
            /** Completes delivery even if the viewer switches sources. / 뷰어가 원본을 변경해도 출력을 완료한다. */
            public void run() {
                String status = success;
                try {
                    operation.run(selected);
                } catch (Exception e) {
                    status = e.getMessage() == null ? "PDF output failed." : e.getMessage();
                } finally {
                    selected.release();
                }
                final String outcome = status;
                SwingUtilities.invokeLater(new Runnable() {
                    /** Displays feedback only for the document still selected. / 계속 선택되어 있는 문서에서만 상태를 표시한다. */
                    public void run() {
                        if (!disposed && document == selected) {
                            report(outcome);
                        }
                    }
                });
            }
        });
        if (document == selected) {
            report(progress);
        }
    }

    /** Publishes a viewer message without changing the selection or scroll position. / 선택이나 스크롤을 바꾸지 않고 뷰어 메시지를 알린다.
     * @param message user-visible operation status / 사용자가 볼 수 있는 작업 상태
     */
    private void report(String message) {
        String previous = statusText;
        statusText = message;
        outputLabel.setText(message);
        outputLabel.setVisible(message.length() != 0 && status == Status.READY);
        firePropertyChange("statusText", previous, message);
    }

    /** Installs the toolbar, keyboard shortcuts and viewport listeners. / 도구 모음·키보드 단축키·뷰포트 리스너를 설치한다. */
    private void initializeNavigation() {
        toolbar.add(button("\u2039", "Previous page", "previous"));
        toolbar.add(button("\u203A", "Next page", "next"));
        pageField.getAccessibleContext().setAccessibleName("Page number or label");
        pageField.setActionCommand("page");
        pageField.addActionListener(navigation);
        toolbar.add(pageField);
        toolbar.add(pageTotal);
        toolbar.add(button("\u2212", "Zoom out", "smaller"));
        toolbar.add(button("+", "Zoom in", "larger"));
        toolbar.add(button("Fit Width", "Fit page width", "width"));
        toolbar.add(button("Fit Page", "Fit entire page", "fit"));
        toolbar.add(button("Download", "Download the original PDF", "save"));
        toolbar.add(button("Print", "Print PDF", "print"));
        menuItem("Download", "save");
        menuItem("Print", "print");
        menuItem("Copy Page Text", "copy");
        menuItem("Find", "find");
        canvas.setComponentPopupMenu(documentMenu);
        canvas.addMouseListener(new MouseAdapter() {
            /** Requests link activation after one primary click in a page. / 쪽에서 주 버튼으로 한 번 클릭한 뒤 링크 활성화를 요청한다.
             * @param event Canvas mouse event / 캔버스 마우스 이벤트
             */
            public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event) && event.getClickCount() == 1 && !event.isPopupTrigger()) {
                    clickPage(event.getPoint());
                }
            }
        });
        toolbar.setVisible(false);
        bind("PAGE_UP", "previous");
        bind("PAGE_DOWN", "next");
        bind("ctrl EQUALS", "larger");
        bind("ctrl MINUS", "smaller");
        bind("ctrl 0", "fit");
        bind("ctrl S", "save");
        bind("ctrl P", "print");
        bind("ctrl C", "copy");
        bind("ctrl F", "find");
        scroll.getViewport().addChangeListener(new ChangeListener() {
            /** Updates the current page when the viewport moves. / 뷰포트가 이동할 때 현재 쪽을 갱신한다.
             * @param event viewport state change / 뷰포트 상태 변경
             */
            public void stateChanged(ChangeEvent event) {
                if (!adjustingView && !disposed && renderer != null && status == Status.READY) {
                    Rectangle visible = scroll.getViewport().getViewRect();
                    int page = canvas.pageAt(visible.y + Math.min(24, visible.height / 3)) + 1;
                    if (page != pageNumber) {
                        publishPages(pageCount, page);
                    }
                }
            }
        });
        scroll.getViewport().addComponentListener(new ComponentAdapter() {
            /** Re-evaluates the fit mode for a new viewport size. / 새 뷰포트 크기에 맞춤 방식을 다시 적용한다.
             * @param event viewport resize / 뷰포트 크기 변경
             */
            public void componentResized(ComponentEvent event) {
                if (!disposed && fit != Fit.FIXED) {
                    updateZoom(zoom);
                }
            }
        });
    }

    /** Adds a document action to its context menu. / 문서 컨텍스트 메뉴에 동작을 추가한다.
     * @param title visible menu name / 보이는 메뉴 이름
     * @param command shared command name / 공용 명령 이름
     */
    private void menuItem(String title, String command) {
        JMenuItem item = new JMenuItem(title);
        item.setActionCommand(command);
        item.addActionListener(navigation);
        documentMenu.add(item);
    }

    /** Creates an accessible toolbar button linked to the shared commands. / 공용 명령에 연결한 접근 가능한 도구 모음 단추를 만든다.
     * @param text short visible label / 짧게 보이는 이름
     * @param description accessible label and tooltip / 접근성 이름 및 도움말
     * @param command command name / 명령 이름
     * @return configured button / 설정한 단추
     */
    private JButton button(String text, String description, String command) {
        JButton button = new JButton(text);
        button.setToolTipText(description);
        button.getAccessibleContext().setAccessibleName(description);
        button.setActionCommand(command);
        button.addActionListener(navigation);
        return button;
    }

    /** Binds a keyboard gesture to one viewer command. / 키보드 동작을 뷰어 명령 하나에 연결한다.
     * @param keys Swing keystroke spelling / Swing 키 입력 표기
     * @param command shared toolbar command / 공용 도구 모음 명령
     */
    private void bind(String keys, final String command) {
        getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(keys), command);
        getActionMap().put(command, new AbstractAction() {
            /** Serialization identifier for the Swing action. / Swing 동작의 직렬화 식별자. */
            private static final long serialVersionUID = 1L;

            /** Delivers the bound action. / 연결한 동작을 전달한다.
             * @param event keyboard action / 키보드 동작
             */
            public void actionPerformed(ActionEvent event) {
                navigate(command);
            }
        });
    }

    /** Handles a viewer navigation command from the keyboard or a toolbar control. / 키보드나 도구 모음 컨트롤에서 뷰어 이동 명령을 처리한다.
     * @param command shared command name / 공용 명령 이름
     */
    private void navigate(String command) {
        if (disposed || renderer == null || pageCount == 0) {
            return;
        }
        if ("previous".equals(command)) {
            previousPage();
        } else if ("next".equals(command)) {
            nextPage();
        } else if ("page".equals(command)) {
            inputPage();
        } else if ("fit".equals(command)) {
            fitPage();
        } else if ("width".equals(command)) {
            fitWidth();
        } else if ("larger".equals(command)) {
            setZoom(Math.min(MAX_ZOOM, zoom * 1.25));
        } else if ("smaller".equals(command)) {
            setZoom(Math.max(MIN_ZOOM, zoom / 1.25));
        } else if ("save".equals(command)) {
            chooseSave();
        } else if ("print".equals(command)) {
            print();
        } else if ("copy".equals(command)) {
            copyPageText();
        } else if ("find".equals(command) && !GraphicsEnvironment.isHeadless()) {
            String text = JOptionPane.showInputDialog(this, "Find text", query);
            if (text != null && text.length() != 0 && !disposed && status == Status.READY) {
                findText(text);
            }
        }
    }

    /** Resolves a link at a pointer position without blocking the EDT. / EDT를 막지 않고 포인터 위치의 링크를 해석한다.
     * @param point position in the scrolled canvas / 스크롤 캔버스 안의 위치
     */
    private void clickPage(Point point) {
        final PdfPageRenderer current = renderer;
        if (disposed || current == null) {
            return;
        }
        final int index = canvas.pageAt(point.y);
        if (index < 0) {
            return;
        }
        Rectangle page = canvas.pageBounds(index);
        if (!page.contains(point)) {
            return;
        }
        final int x = point.x - page.x;
        final int y = point.y - page.y;
        final double scale = canvas.displayZoom(index);
        final long ticket = generation;
        worker.submit(new Runnable() {
            /** Reads the target using the current PDF page transform. / 현재 PDF 쪽 변환을 적용해 대상을 읽는다. */
            public void run() {
                try {
                    final PdfPageRenderer.Link link = current.linkAt(index, x, y, scale);
                    if (link != null) {
                        SwingUtilities.invokeLater(new Runnable() {
                            /** Activates the link only for the original document. / 원래 문서일 때만 링크를 활성화한다. */
                            public void run() {
                                if (!disposed && ticket == generation && current == renderer) {
                                    if (link.destination != null) {
                                        goTo(link.destination);
                                    } else {
                                        externalLink(link.uri);
                                    }
                                }
                            }
                        });
                    }
                } catch (IOException ignored) {
                    // 손상되거나 교체한 문서에 대한 링크 이동은 실행하지 않는다.
                }
            }
        });
    }

    /** Sends a resolved external link to the viewer's Swing listeners. / 해석한 외부 링크를 뷰어 Swing 리스너에 보낸다.
     * @param uri external URI reference / 외부 URI 참조
     */
    private void externalLink(URI uri) {
        URL address = null;
        String description = uri.toASCIIString();
        try {
            address = new URL(source.location, description);
            description = address.toExternalForm();
        } catch (MalformedURLException ignored) {
            // 지원하지 않는 URL 핸들러에도 원래 URI를 리스너 설명으로 전달한다.
        }
        HyperlinkEvent event = new HyperlinkEvent(this, HyperlinkEvent.EventType.ACTIVATED, address, description);
        // Swing 리스너의 스냅샷에 한 번씩 활성화 이벤트를 보낸다.
        for (HyperlinkListener listener : listenerList.getListeners(HyperlinkListener.class)) {
            listener.hyperlinkUpdate(event);
        }
    }

    /** Applies an internal destination's physical page, magnification and position. / 내부 목적지의 물리 쪽·확대율·위치를 적용한다.
     * @param destination parsed PDF destination / 해석한 PDF 목적지
     */
    private void goTo(PdfNavigation.Destination destination) {
        long ticket = generation;
        Point previous = scroll.getViewport().getViewPosition();
        Rectangle old = canvas.pageBounds(pageNumber - 1);
        int dx = previous.x - old.x;
        int dy = previous.y - old.y;
        switch (destination.view) {
            case WIDTH: case CONTENT_WIDTH:
                fit = Fit.WIDTH;
                break;
            case HEIGHT: case CONTENT_HEIGHT:
                fit = Fit.HEIGHT;
                break;
            case PAGE: case CONTENT:
                fit = Fit.PAGE;
                break;
            default:
                fit = Fit.FIXED;
                break;
        }
        showPage(destination.page + 1);
        if (disposed || ticket != generation || pageNumber != destination.page + 1) {
            return;
        }
        PdfCatalog.Page page = renderer.catalog().pages().get(destination.page);
        if (destination.view == PdfNavigation.View.RECTANGLE) {
            fitRectangle(destination, page, ticket);
        } else {
            if (destination.zoom != null) {
                updateZoom(Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, destination.zoom.doubleValue())));
            }
            if (!disposed && ticket == generation && pageNumber == destination.page + 1
                    && (fit == Fit.WIDTH || fit == Fit.HEIGHT || destination.view == PdfNavigation.View.POSITION)) {
                AffineTransform transform = PdfPageRenderer.transform(page.cropBox, page.rotation, canvas.displayZoom(destination.page) * page.userUnit);
                double left = destination.left == null ? page.cropBox.left : destination.left.doubleValue();
                double top = destination.top == null ? page.cropBox.top : destination.top.doubleValue();
                Point2D anchor = transform.transform(new Point2D.Double(left, top), null);
                boolean turned = page.rotation == 90 || page.rotation == 270;
                boolean setX = turned ? destination.top != null : destination.left != null;
                boolean setY = turned ? destination.left != null : destination.top != null;
                Rectangle bounds = canvas.pageBounds(destination.page);
                moveViewport(bounds.x + (setX ? anchor.getX() : dx), bounds.y + (setY ? anchor.getY() : dy));
            }
        }
    }

    /** Fits and centers an explicit FitR rectangle in the visible viewport. / 가시 뷰포트에 명시 FitR 사각형을 맞추고 가운데 정렬한다.
     * @param destination rectangle destination / 사각형 목적지
     * @param page destination page geometry / 목적지 쪽 영역
     * @param ticket original source generation / 원래 원본 세대
     */
    private void fitRectangle(PdfNavigation.Destination destination, PdfCatalog.Page page, long ticket) {
        double left = destination.left.doubleValue();
        double bottom = destination.bottom.doubleValue();
        Rectangle2D source = new Rectangle2D.Double(left, bottom, destination.right.doubleValue() - left, destination.top.doubleValue() - bottom);
        Dimension extent = scroll.getViewport().getExtentSize();
        AffineTransform normal = PdfPageRenderer.transform(page.cropBox, page.rotation, page.userUnit);
        Rectangle2D bounds = normal.createTransformedShape(source).getBounds2D();
        double requested = Math.min(extent.width / bounds.getWidth(), extent.height / bounds.getHeight());
        updateZoom(Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, requested)));
        if (!disposed && ticket == generation && pageNumber == destination.page + 1) {
            AffineTransform transform = PdfPageRenderer.transform(page.cropBox, page.rotation, canvas.displayZoom(destination.page) * page.userUnit);
            Rectangle2D box = transform.createTransformedShape(source).getBounds2D();
            Rectangle paper = canvas.pageBounds(destination.page);
            moveViewport(paper.x + box.getCenterX() - extent.width / 2.0, paper.y + box.getCenterY() - extent.height / 2.0);
        }
    }

    /** Resolves the page editor as a physical number or a document label. / 쪽 입력칸을 물리 쪽 번호 또는 문서 레이블로 해석한다. */
    private void inputPage() {
        final String wanted = pageField.getText().trim();
        try {
            int number = Integer.parseInt(wanted);
            if (number > 0 && number <= pageCount) {
                showPage(number);
                return;
            }
        } catch (NumberFormatException ignored) {
            // 물리 번호 형식이 아니면 문서 레이블과 비교한다.
        }
        if (labels == null || wanted.length() == 0) {
            updatePageEditor();
            return;
        }
        final PdfPageLabels index = labels;
        final int count = pageCount;
        final long ticket = generation;
        worker.submit(new Runnable() {
            /** Finds the first matching document label off the EDT. / EDT 밖에서 처음 일치하는 문서 레이블을 찾는다. */
            public void run() {
                int match = 0;
                // 중복 레이블은 처음 만나는 물리 쪽을 선택한다.
                for (int page = 0; page < count && !Thread.currentThread().isInterrupted(); page++) {
                    try {
                        if (wanted.equals(index.label(page))) {
                            match = page + 1;
                            break;
                        }
                    } catch (PdfException ignored) {
                        // 한도를 넘는 레이블은 다음 쪽을 확인한다.
                    }
                }
                final int selected = match;
                SwingUtilities.invokeLater(new Runnable() {
                    /** Selects the match for the original document only. / 원래 문서에서 일치한 쪽만 선택한다. */
                    public void run() {
                        if (!disposed && ticket == generation && wanted.equals(pageField.getText().trim())) {
                            if (selected == 0) {
                                updatePageEditor();
                            } else {
                                showPage(selected);
                            }
                        }
                    }
                });
            }
        });
    }

    /** Moves one page on the event thread using the current selection. / 이벤트 스레드에서 현재 선택을 기준으로 쪽을 이동한다.
     * @param delta signed page step / 부호가 있는 이동 쪽 수
     */
    private void stepPage(final int delta) {
        checkAlive();
        onEdt(new Runnable() {
            /** Applies the step when a page is open. / 쪽이 열려 있을 때 한 칸 이동한다. */
            public void run() {
                if (pageNumber != 0) {
                    showPage(Math.max(1, Math.min(pageCount, pageNumber + delta)));
                }
            }
        });
    }

    /** Selects and reveals a physical page on the event thread. / 이벤트 스레드에서 물리 쪽을 선택하고 표시한다.
     * @param page one-based page to show / 1부터 시작하는 표시 쪽 번호
     */
    private void showPage(int page) {
        if (!disposed && renderer != null && page >= 1 && page <= pageCount) {
            long ticket = generation;
            publishPages(pageCount, page);
            if (!disposed && ticket == generation && page == pageNumber) {
                if (fit != Fit.FIXED) {
                    updateZoom(zoom);
                }
                if (!disposed && ticket == generation && page == pageNumber) {
                    reveal(page);
                }
            }
        }
    }

    /** Scrolls the viewport to the top of the selected page. / 선택한 쪽 위로 뷰포트를 스크롤한다.
     * @param page one-based page to reveal / 1부터 시작하는 표시 쪽 번호
     */
    private void reveal(int page) {
        Rectangle bounds = canvas.pageBounds(page - 1);
        moveViewport(scroll.getViewport().getViewPosition().x, bounds.y - PdfViewerCanvas.GAP);
    }

    /** Moves the viewport without replacing a selection made by a document command. / 문서 명령에서 선택한 쪽을 바꾸지 않으면서 뷰포트를 이동한다.
     * @param x requested horizontal position / 요청 가로 위치
     * @param y requested vertical position / 요청 세로 위치
     */
    private void moveViewport(double x, double y) {
        adjustingView = true;
        try {
            Dimension extent = scroll.getViewport().getExtentSize();
            Dimension preferred = canvas.getPreferredSize();
            int left = (int) Math.round(Math.max(0, Math.min(x, preferred.width - extent.width)));
            int top = (int) Math.round(Math.max(0, Math.min(y, preferred.height - extent.height)));
            scroll.getViewport().setViewPosition(new Point(left, top));
        } finally {
            adjustingView = false;
        }
    }

    /** Changes the mode and applies the effective zoom on the event thread. / 이벤트 스레드에서 방식을 바꾸고 유효 배율을 적용한다.
     * @param mode requested fit mode / 요청한 맞춤 방식
     * @param scale requested or fallback zoom / 요청 또는 기본 배율
     */
    private void setFit(final Fit mode, final double scale) {
        checkAlive();
        onEdt(new Runnable() {
            /** Commits the fit mode while the viewer remains open. / 뷰어가 열려 있을 때 맞춤 방식을 확정한다. */
            public void run() {
                if (!disposed) {
                    fit = mode;
                    updateZoom(scale);
                }
            }
        });
    }

    /** Reflows the document while retaining its selected physical page. / 선택한 물리 쪽을 유지하면서 문서를 다시 배치한다.
     * @param requested requested or fallback zoom / 요청 또는 기본 배율
     */
    private void updateZoom(double requested) {
        double previous = zoom;
        double scale = requested;
        if (renderer != null && fit != Fit.FIXED && pageNumber != 0) {
            Dimension extent = scroll.getViewport().getExtentSize();
            if (extent.width > 2 * PdfViewerCanvas.GAP && extent.height > 2 * PdfViewerCanvas.GAP) {
                Dimension page = PdfViewerCanvas.displaySize(renderer.catalog().pages().get(pageNumber - 1), 1);
                double fitWidth = (extent.width - 2 * PdfViewerCanvas.GAP) / (double) page.width;
                double fitHeight = (extent.height - 2 * PdfViewerCanvas.GAP) / (double) page.height;
                scale = fit == Fit.HEIGHT ? fitHeight : fitWidth;
                if (fit == Fit.PAGE) {
                    scale = Math.min(fitWidth, fitHeight);
                }
                scale = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, scale));
            }
        }
        zoom = scale;
        if (renderer != null && scale != previous) {
            adjustingView = true;
            try {
                canvas.configure(renderer, scale);
            } finally {
                adjustingView = false;
            }
            if (pageNumber != 0) {
                reveal(pageNumber);
            }
        }
        firePropertyChange(PROPERTY_ZOOM, previous, scale);
    }

    /** Cancels pending work and releases this viewer's document and worker. / 대기 작업을 취소하고 뷰어의 문서와 작업 스레드를 해제한다. */
    public synchronized void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        fallbackFonts = PdfFallbackFonts.EMPTY;
        onEdt(new Runnable() {
            /** Releases the document and password controls on the EDT. / EDT에서 문서와 암호 컨트롤을 해제한다. */
            public void run() {
                generation++;
                cancelOpening();
                releaseSource();
                worker.shutdownNow();
                outputs.shutdown();
                publishPages(0, 0);
                setStatus(Status.DISPOSED, "");
                // 더 이상 외부 링크를 전달하지 않으므로 사용자 등록도 함께 해제한다.
                for (HyperlinkListener listener : listenerList.getListeners(HyperlinkListener.class)) {
                    listenerList.remove(HyperlinkListener.class, listener);
                }
                removeAll();
            }
        });
    }

    /** Rejects changes to a disposed viewer. / 폐기한 뷰어의 변경을 거부한다.
     * @throws IllegalStateException after disposal / 폐기 이후 호출 시
     */
    private void checkAlive() {
        if (disposed) {
            throw new IllegalStateException("The PDF viewer is disposed.");
        }
    }

    /** Replaces the selected source and begins opening it. / 선택한 원본을 교체하고 열기를 시작한다.
     * @param selected immutable source specification / 불변 원본 지정
     */
    private void select(final PdfViewerSource selected) {
        checkAlive();
        final PdfFallbackFonts fonts = fallbackFonts;
        onEdt(new Runnable() {
            /** Updates source ownership before scheduling the open operation. / 열기 작업을 예약하기 전에 원본 소유권을 갱신한다. */
            public void run() {
                if (!disposed) {
                    long ticket = ++generation;
                    cancelOpening();
                    releaseSource();
                    source = selected;
                    sourceFonts = fonts;
                    publishPages(0, 0);
                    if (!disposed && generation == ticket) {
                        startOpen(selected, new char[0]);
                    }
                }
            }
        });
    }

    /** Schedules one source open and gives its password copy to the task. / 원본 열기 작업 하나를 예약하고 암호 사본을 작업에 전달한다.
     * @param selected active source, staged if retried / 활성 원본, 재시도에서는 이미 저장된 원본
     * @param secret viewer-owned password copy / 뷰어가 소유한 암호 사본
     */
    private void startOpen(final PdfViewerSource selected, final char[] secret) {
        final long ticket = generation;
        final PdfFallbackFonts fonts = sourceFonts;
        pendingPassword = secret;
        opening = worker.submit(new Runnable() {
            /** Opens the source and delivers an EDT-owned result. / 원본을 열고 EDT가 소유할 결과를 전달한다. */
            public void run() {
                open(ticket, selected, secret, fonts);
            }
        });
        setStatus(Status.LOADING, "Opening PDF...");
    }

    /** Opens the file and metadata off the event thread. / 이벤트 스레드 밖에서 파일과 메타데이터를 연다.
     * @param ticket source generation / 원본 세대
     * @param selected selected source / 선택한 원본
     * @param secret viewer-owned password copy / 뷰어가 소유한 암호 사본
     * @param fonts outline configuration selected with the source / 원본과 함께 선택한 외곽선 구성
     */
    private void open(long ticket, PdfViewerSource selected, char[] secret, PdfFallbackFonts fonts) {
        PdfViewerSource prepared = selected;
        PdfFile opened = null;
        PdfPageRenderer ready = null;
        PdfPageLabels metadata = null;
        IOException failure = null;
        try {
            prepared = selected.prepare();
            opened = prepared.open(secret);
            ready = new PdfPageRenderer(opened, fonts);
            try {
                metadata = ready.catalog().pageLabels();
            } catch (PdfException invalidLabels) {
                // 레이블 오류가 있어도 물리적 쪽 번호로 문서를 열 수 있다.
            }
        } catch (IOException e) {
            failure = e;
        } catch (SecurityException e) {
            failure = new IOException("Permission denied while opening the PDF.", e);
        } finally {
            Arrays.fill(secret, '\0');
        }
        complete(ticket, prepared, opened, ready, metadata, failure);
    }

    /** Adopts a result only if its source remains current. / 원본이 여전히 현재 원본일 때만 결과를 인수한다.
     * @param ticket source generation / 원본 세대
     * @param prepared opened or staged source / 열었거나 저장한 원본
     * @param opened engine file, if opened / 열었으면 엔진 파일
     * @param ready renderer, if prepared / 준비했으면 렌더러
     * @param metadata optional page label table / 선택 쪽 레이블 표
     * @param failure load failure, if any / 있으면 로드 실패
     */
    private void complete(final long ticket, final PdfViewerSource prepared, final PdfFile opened, final PdfPageRenderer ready,
            final PdfPageLabels metadata, final IOException failure) {
        SwingUtilities.invokeLater(new Runnable() {
            /** Commits the latest result or releases a discarded file. / 가장 최근 결과를 확정하거나 버린 파일을 해제한다. */
            public void run() {
                // 앞 요청이나 폐기 뒤 도착한 결과는 어떤 Swing 상태도 바꾸지 않는다.
                if (disposed || ticket != generation) {
                    close(opened);
                    prepared.release();
                    return;
                }
                opening = null;
                pendingPassword = null;
                source = prepared;
                if (failure == null) {
                    document = new PdfViewerDocument(prepared, opened, ready);
                    renderer = ready;
                    labels = metadata;
                    canvas.configure(ready, zoom);
                    publishPages(ready.pageCount(), ready.pageCount() == 0 ? 0 : 1);
                    if (ticket == generation && !disposed) {
                        setStatus(Status.READY, "");
                    }
                } else {
                    close(opened);
                    if (failure instanceof PdfException && ((PdfException) failure).getKind() == PdfException.Kind.PASSWORD_REQUIRED) {
                        setStatus(Status.PASSWORD_REQUIRED, "This PDF requires a password.");
                    } else {
                        releaseSource();
                        setStatus(Status.ERROR, failure.getMessage());
                    }
                }
            }
        });
    }

    /** Updates published page count, page number and label on the EDT. / EDT에서 확정 쪽 수·쪽 번호·레이블을 갱신한다.
     * @param count available page count / 사용 가능한 쪽 수
     * @param page one-based page number or zero / 1부터 시작하는 쪽 번호 또는 0
     */
    private void publishPages(int count, int page) {
        int oldCount = pageCount;
        int oldPage = pageNumber;
        pageCount = count;
        pageNumber = page;
        String label = page == 0 ? "" : Integer.toString(page);
        if (page != 0 && labels != null) {
            try {
                label = labels.label(page - 1);
            } catch (PdfException invalidLabel) {
                // 번호 표현이 한도를 넘으면 화면에는 물리적 번호를 유지한다.
            }
        }
        pageLabel = label;
        updatePageEditor();
        firePropertyChange(PROPERTY_PAGE_COUNT, oldCount, count);
        firePropertyChange(PROPERTY_PAGE_NUMBER, oldPage, page);
    }

    /** Updates the editable label and physical page-count indicator. / 편집 가능한 레이블과 물리 쪽 수 표시를 갱신한다. */
    private void updatePageEditor() {
        pageField.setText(pageLabel.length() == 0 && pageNumber != 0 ? Integer.toString(pageNumber) : pageLabel);
        pageTotal.setText("/ " + pageCount);
    }

    /** Updates the visible message, password prompt and status property. / 보이는 메시지·암호 입력·상태 속성을 갱신한다.
     * @param next new document status / 새 문서 상태
     * @param message display message / 표시 메시지
     */
    private void setStatus(Status next, String message) {
        Status previous = status;
        long ticket = generation;
        statusText = message == null ? "" : message;
        status = next;
        statusLabel.setText(statusText);
        outputLabel.setVisible(false);
        passwordPanel.setVisible(next == Status.PASSWORD_REQUIRED);
        boolean showingDocument = next == Status.READY && pageCount > 0;
        toolbar.setVisible(showingDocument);
        cardLayout.show(cards, showingDocument ? DOCUMENT_CARD : STATUS_CARD);
        if (showingDocument) {
            updateZoom(zoom);
            if (!disposed && ticket == generation && pageNumber != 0) {
                reveal(pageNumber);
            }
        }
        if (next == Status.PASSWORD_REQUIRED) {
            passwordField.requestFocusInWindow();
        }
        if (ticket == generation && status == next) {
            firePropertyChange(PROPERTY_STATUS, previous, next);
        }
    }

    /** Cancels the current open task and clears its password copy. / 현재 열기 작업을 취소하고 해당 암호 사본을 지운다. */
    private void cancelOpening() {
        if (opening != null) {
            opening.cancel(true);
            opening = null;
        }
        if (pendingPassword != null) {
            Arrays.fill(pendingPassword, '\0');
            pendingPassword = null;
        }
    }

    /** Closes the current engine file and releases its temporary source. / 현재 엔진 파일을 닫고 임시 원본을 해제한다. */
    private void releaseSource() {
        cancelSearch();
        query = "";
        sourceFonts = PdfFallbackFonts.EMPTY;
        canvas.configure(null, zoom);
        if (document != null) {
            document.release();
            document = null;
            source = null;
        }
        renderer = null;
        labels = null;
        if (source != null) {
            source.release();
            source = null;
        }
    }

    /** Closes an engine handle during source replacement or disposal. / 원본 교체 또는 폐기에서 엔진 핸들을 닫는다.
     * @param opened engine handle, possibly null / 엔진 핸들 또는 null
     */
    private static void close(PdfFile opened) {
        if (opened != null) {
            try {
                opened.close();
            } catch (IOException ignored) {
                // 이미 분리한 문서의 닫기 오류가 새 원본을 막지 않게 한다.
            }
        }
    }

    /** Runs a short state change on the EDT. / 짧은 상태 변경을 EDT에서 실행한다.
     * @param task state change / 상태 변경 작업
     */
    private static void onEdt(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
        } else {
            SwingUtilities.invokeLater(task);
        }
    }
}
