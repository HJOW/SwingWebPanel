package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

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
    /** Immediate disposal guard for calls from any thread. / 모든 스레드에서 호출하는 즉시 폐기 검사. */
    private volatile boolean disposed;

    /** Generation selected by the event thread and read by callers submitting passwords. / 이벤트 스레드가 정하고 암호 제출 호출자가 읽는 원본의 세대. */
    private volatile long generation;
    /** Source for the current document or password retry, owned by the event thread. / 이벤트 스레드가 소유하는 현재 문서 또는 암호 재시도 원본. */
    private PdfViewerSource source;
    /** File owned by the current document while open. / 현재 문서가 열려 있는 동안 소유하는 파일. */
    private PdfFile file;
    /** Renderer belonging to the current file. / 현재 파일의 렌더러. */
    private PdfPageRenderer renderer;
    /** Parsed optional page labels for the current file. / 현재 파일에서 읽은 선택 쪽 레이블. */
    private PdfPageLabels labels;
    /** Current open task owned by the event thread. / 이벤트 스레드가 소유하는 현재 열기 작업. */
    private Future<?> opening;
    /** Owned password copy even if its open task is cancelled before it starts. / 열기 작업이 시작 전에 취소되어도 소유하는 암호 사본. */
    private char[] pendingPassword;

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
        add(statusLabel, BorderLayout.CENTER);
        add(passwordPanel, BorderLayout.SOUTH);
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

    /** Cancels pending work and releases this viewer's document and worker. / 대기 작업을 취소하고 뷰어의 문서와 작업 스레드를 해제한다. */
    public synchronized void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        onEdt(new Runnable() {
            /** Releases the document and password controls on the EDT. / EDT에서 문서와 암호 컨트롤을 해제한다. */
            public void run() {
                generation++;
                cancelOpening();
                releaseSource();
                worker.shutdownNow();
                publishPages(0, 0);
                setStatus(Status.DISPOSED, "");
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
        onEdt(new Runnable() {
            /** Updates source ownership before scheduling the open operation. / 열기 작업을 예약하기 전에 원본 소유권을 갱신한다. */
            public void run() {
                if (!disposed) {
                    long ticket = ++generation;
                    cancelOpening();
                    releaseSource();
                    source = selected;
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
        pendingPassword = secret;
        opening = worker.submit(new Runnable() {
            /** Opens the source and delivers an EDT-owned result. / 원본을 열고 EDT가 소유할 결과를 전달한다. */
            public void run() {
                open(ticket, selected, secret);
            }
        });
        setStatus(Status.LOADING, "Opening PDF...");
    }

    /** Opens the file and metadata off the event thread. / 이벤트 스레드 밖에서 파일과 메타데이터를 연다.
     * @param ticket source generation / 원본 세대
     * @param selected selected source / 선택한 원본
     * @param secret viewer-owned password copy / 뷰어가 소유한 암호 사본
     */
    private void open(long ticket, PdfViewerSource selected, char[] secret) {
        PdfViewerSource prepared = selected;
        PdfFile opened = null;
        PdfPageRenderer ready = null;
        PdfPageLabels metadata = null;
        IOException failure = null;
        try {
            prepared = selected.prepare();
            opened = prepared.open(secret);
            ready = new PdfPageRenderer(opened);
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
                    file = opened;
                    renderer = ready;
                    labels = metadata;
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
        firePropertyChange(PROPERTY_PAGE_COUNT, oldCount, count);
        firePropertyChange(PROPERTY_PAGE_NUMBER, oldPage, page);
    }

    /** Updates the visible message, password prompt and status property. / 보이는 메시지·암호 입력·상태 속성을 갱신한다.
     * @param next new document status / 새 문서 상태
     * @param message display message / 표시 메시지
     */
    private void setStatus(Status next, String message) {
        Status previous = status;
        statusText = message == null ? "" : message;
        status = next;
        statusLabel.setText(statusText);
        passwordPanel.setVisible(next == Status.PASSWORD_REQUIRED);
        if (next == Status.PASSWORD_REQUIRED) {
            passwordField.requestFocusInWindow();
        }
        firePropertyChange(PROPERTY_STATUS, previous, next);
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
        close(file);
        file = null;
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
