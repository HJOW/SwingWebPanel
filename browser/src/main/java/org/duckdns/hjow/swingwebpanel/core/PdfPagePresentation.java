package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.PrintRequestAttributeSet;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.content.PdfProvider;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.ElementCollection;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventListener;
import org.duckdns.hjow.swingwebpanel.dom.KeyboardEvent;
import org.duckdns.hjow.swingwebpanel.dom.MouseEvent;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlInputElement;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;
import org.duckdns.hjow.swingwebpanel.render.CanvasSource;

/** Owns the private controls, original response and page image of a generated PDF document.
 * 생성 PDF 문서의 전용 컨트롤, 원 응답과 쪽 이미지를 소유한다. */
final class PdfPagePresentation implements CanvasSource {
    /** Minimum and maximum magnifications. / 최소 및 최대 확대율. */
    private static final double MIN_ZOOM = 0.25, MAX_ZOOM = 8.0;
    /** A toolbar zoom step. / 도구 모음의 배율 단계. */
    private static final double ZOOM_STEP = 1.25;
    /** Largest accepted raster from a PDF provider. / PDF 공급자에서 받는 최대 래스터 화소 수. */
    private static final long MAX_PIXELS = 4L * 1024 * 1024;
    /** Session event queue. / 세션의 이벤트 큐. */
    private final BrowserSession session;
    /** Input and hyperlink routing. / 입력과 하이퍼링크 전달 경로. */
    private final PageView view;
    /** Layout and repaint notices. / 배치와 다시 그리기 통지 경로. */
    private final PagePresentation presentation;
    /** Generated document receiving user-agent input. / 사용자 에이전트 입력을 받는 생성 문서. */
    private final Document dom;
    /** Origin response and provider selection. / 원 응답과 선택한 공급자. */
    private final StandaloneMedia response;
    /** Frame restrictions, if the PDF is shown inside a frame. / PDF가 프레임 안에 표시될 때 적용할 프레임 제한. */
    private final FrameContext frame;
    /** Canvas that displays PDF pixels. / PDF 화소를 보여 주는 캔버스. */
    private final Element canvas;
    /** Status, total page count and password container. / 상태, 전체 쪽 수와 암호 컨테이너. */
    private final Element status, count, passwordPanel;
    /** Ordinary editable HTML controls. / 편집 가능한 일반 HTML 컨트롤. */
    private final HtmlInputElement number, password;
    /** Serializes work that reads the same PDF. / 같은 PDF를 읽는 작업을 직렬화한다. */
    private final ExecutorService worker = Executors.newSingleThreadExecutor(new ThreadFactory() {
        /** Creates a daemon only when the document opens. / 문서를 열 때만 데몬을 만든다.
         * @param work execution loop / 실행 루프
         * @return PDF worker / PDF 작업자 */
        public Thread newThread(Runnable work) {
            Thread thread = new Thread(work, "swingwebpanel-pdf-page");
            thread.setDaemon(true);
            return thread;
        }
    });
    /** Top-level snapshot against which input is valid, including for a child document. / 자식 문서에서도 입력의 유효성을 판단할 최상위 스냅샷. */
    private volatile PageSnapshot top;
    /** True as soon as the view is retired. / 뷰가 폐기되는 즉시 true. */
    private volatile boolean closed;
    /** True while the worker is trying to open the source. / 작업자가 원본을 열려고 하는 동안 true. */
    private volatile boolean opening;
    /** Source held until both the engine and outstanding saves finish, guarded by this controller. / 엔진과 진행 중인 저장이 끝날 때까지 보관하는 원본. 이 컨트롤러로 보호한다. */
    private MediaData source;
    /** Number of unclosed original response transfers, guarded by this controller. / 닫히지 않은 원본 전송 수. 이 컨트롤러로 보호한다. */
    private int saves;
    /** True once the worker has closed the engine, guarded by this controller. / 작업자가 엔진을 닫았으면 true. 이 컨트롤러로 보호한다. */
    private boolean engineClosed;
    /** True once the engine has an open, nonempty PDF for printing. / 엔진에 인쇄할 쪽이 있는 열린 PDF가 있으면 true. */
    private volatile boolean printReady;
    /** Optional open engine handle, confined to the worker. / 작업자에 한정된 선택 열린 엔진 핸들. */
    private PdfProvider.Document pdf;
    /** Latest render request, read on both queues. / 두 큐에서 읽는 최근 렌더링 요청 번호. */
    private volatile long revision;
    /** Last requested page and magnification, confined to the document queue. / 문서 큐에 한정된 마지막 요청 쪽과 배율. */
    private int page;
    /** Last requested magnification. / 마지막 요청 배율. */
    private double zoom = 1.0;
    /** Successfully opened page count. / 성공적으로 연 쪽의 수. */
    private int pages;
    /** Image of the last completed page. / 마지막으로 그리기를 끝낸 쪽의 이미지. */
    private volatile DecodedImage image;
    /** Request corresponding to the visible image on the document queue. / 문서 큐에서 보이는 이미지에 대응하는 요청 번호. */
    private long displayed;

    /** Prepares controls during parsing. The source is acquired only after confirmation.
     * 파싱 중 컨트롤을 준비하고 확정 뒤에 원본을 인수한다.
     * @param session browser session / 브라우저 세션
     * @param view component view / 컴포넌트 뷰
     * @param presentation rendering state / 렌더링 상태
     * @param dom generated document / 생성 문서
     * @param response original response and provider / 원 응답과 공급자
     * @param frame owning browsing frame, or null / 소유 브라우징 프레임 또는 null
     */
    PdfPagePresentation(BrowserSession session, PageView view, PagePresentation presentation, Document dom, StandaloneMedia response,
            FrameContext frame) {
        this.session = session;
        this.view = view;
        this.presentation = presentation;
        this.dom = dom;
        this.response = response;
        this.frame = frame;
        canvas = dom.getElementById(PdfGeneratedDocument.VIEW);
        status = dom.getElementById(PdfGeneratedDocument.STATUS);
        count = dom.getElementById(PdfGeneratedDocument.COUNT);
        passwordPanel = dom.getElementById(PdfGeneratedDocument.PASSWORD_PANEL);
        number = (HtmlInputElement) dom.getElementById(PdfGeneratedDocument.PAGE);
        password = (HtmlInputElement) dom.getElementById(PdfGeneratedDocument.PASSWORD);
        bindControls();
    }

    /** Connects trusted clicks and ordinary editor Enter presses. / 신뢰 클릭과 일반 편집기의 Enter 누름을 연결한다. */
    private void bindControls() {
        ElementCollection buttons = dom.getElementsByTagName("button");
        // 생성 문서의 단추만 사용자 에이전트 동작에 연결한다.
        for (int i = 0; i < buttons.getLength(); i++) {
            final Element button = buttons.item(i);
            final String action = button.getAttribute(PdfGeneratedDocument.ACTION);
            button.addEventListener("click", new EventListener() {
                /** Dispatches a trusted toolbar activation. / 신뢰 도구 모음 활성화를 전달한다.
                 * @param event click event / 클릭 이벤트 */
                public void handleEvent(Event event) {
                    if (event.isTrusted() && live()) {
                        toolbar(action);
                    }
                }
            });
        }
        EventListener editor = new EventListener() {
            /** Submits an edited page or password on Enter. / Enter로 편집한 쪽이나 암호를 제출한다.
             * @param event keyboard event / 키보드 이벤트 */
            public void handleEvent(Event event) {
                if (event.isTrusted() && live() && event instanceof KeyboardEvent
                        && "Enter".equals(((KeyboardEvent) event).getKey())) {
                    event.preventDefault();
                    if (event.getTarget() == password) {
                        unlock();
                    } else {
                        select(number.getValue().trim());
                    }
                }
            }
        };
        number.addEventListener("keydown", editor);
        password.addEventListener("keydown", editor);
        canvas.addEventListener("click", new EventListener() {
            /** Looks up an annotation under a trusted PDF click. / 신뢰 PDF 클릭 아래 주석을 조회한다.
             * @param event click event / 클릭 이벤트 */
            public void handleEvent(Event event) {
                if (event.isTrusted() && live() && event instanceof MouseEvent && image != null && displayed == revision) {
                    MouseEvent mouse = (MouseEvent) event;
                    follow(mouse.getOffsetX(), mouse.getOffsetY());
                }
            }
        });
    }

    /** Takes the response and starts opening it off the document and Swing queues. / 응답을 인수해 문서 및 Swing 큐 밖에서 연다.
     * @param snapshot confirmed top-level page / 확정 최상위 쪽 */
    synchronized void start(PageSnapshot snapshot) {
        if (!closed && top == null) {
            top = snapshot;
            source = response.take(response.address);
            open(null);
        }
    }

    /** Checks that the captured snapshot still accepts this controller's work. / 보관한 스냅샷이 계속 이 컨트롤러의 작업을 받는지 확인한다.
     * @return true for a live controller / 살아 있는 컨트롤러면 true */
    private boolean live() {
        return !closed && top != null && session.getSnapshot() == top;
    }

    /** Starts a password attempt or the initial open. / 암호 입력 시도 또는 첫 열기를 시작한다.
     * @param secret disposable password or null / 폐기할 암호 또는 null */
    private synchronized void open(final char[] secret) {
        if (closed || opening) {
            clear(secret);
            return;
        }
        opening = true;
        worker.execute(new Runnable() {
            /** Parses and authenticates the PDF, then publishes the outcome. / PDF를 파싱하고 인증한 뒤 결과를 게시한다. */
            public void run() {
                try {
                    if (closed) {
                        return;
                    }
                    if (source == null) {
                        throw new IOException("PDF response is unavailable");
                    }
                    pdf = response.pdf.open(source, secret);
                    final int size = pdf.getPageCount();
                    printReady = size > 0;
                    post(new Runnable() {
                        /** Announces the page count and requests page one. / 쪽 수를 알리고 첫 쪽을 요청한다. */
                        public void run() {
                            opening = false;
                            pages = size;
                            passwordPanel.setAttribute("hidden", "");
                            count.setTextContent(" / " + pages);
                            if (pages > 0) {
                                render(0, zoom);
                            } else {
                                status.setTextContent("PDF has no pages");
                            }
                        }
                    });
                } catch (final IOException error) {
                    post(new Runnable() {
                        /** Shows an open failure and a password editor when appropriate. / 열기 실패와 필요한 때의 암호 편집기를 표시한다. */
                        public void run() {
                            opening = false;
                            boolean encrypted = error instanceof PdfProvider.PasswordRequired;
                            if (encrypted) {
                                passwordPanel.removeAttribute("hidden");
                            }
                            status.setTextContent(encrypted ? "PDF password required" : "Cannot open PDF: " + error.getMessage());
                        }
                    });
                } finally {
                    clear(secret);
                }
            }
        });
    }

    /** Clears a temporary password after opening. / 열기를 마친 뒤 임시 암호를 지운다.
     * @param secret disposable password or null / 폐기할 암호 또는 null */
    private static void clear(char[] secret) {
        if (secret != null) {
            Arrays.fill(secret, '\0');
        }
    }

    /** Tries the editor's password and clears the field. / 편집기의 암호를 시도하고 입력란을 지운다. */
    private void unlock() {
        if (!opening && !passwordPanel.hasAttribute("hidden")) {
            char[] secret = password.getValue().toCharArray();
            password.setValue("");
            open(secret);
        }
    }

    /** Applies an in-document toolbar action. / 문서 내부의 도구 모음 동작을 적용한다.
     * @param action generated action identifier / 생성 동작 식별자 */
    private void toolbar(String action) {
        if ("unlock".equals(action)) {
            unlock();
        } else if ("save".equals(action)) {
            save();
        } else if ("print".equals(action)) {
            print(null, null, true);
        } else if (pages > 0) {
            if ("previous".equals(action)) {
                render(Math.max(0, page - 1), zoom);
            } else if ("next".equals(action)) {
                render(Math.min(pages - 1, page + 1), zoom);
            } else if ("smaller".equals(action)) {
                render(page, Math.max(MIN_ZOOM, zoom / ZOOM_STEP));
            } else if ("larger".equals(action)) {
                render(page, Math.min(MAX_ZOOM, zoom * ZOOM_STEP));
            }
        }
    }

    /** Opens an ordinary download for the exact PDF bytes if the frame allows downloads. / 프레임이 다운로드를 허용하면 정확한 PDF 바이트의 일반 다운로드를 연다. */
    void save() {
        final PageSnapshot expected;
        final MediaData held;
        synchronized (this) {
            if (!live() || source == null || frame != null && !frame.flags().allowsDownloads()) {
                return;
            }
            expected = top;
            held = source;
            saves++;
        }
        session.downloadMedia(expected, response, null, new DownloadRequiredException.Original() {
            /** True after this transfer has given up its own hold. / 이 전송이 원본 보관을 놓았으면 true. */
            private boolean released;

            /** Copies the original in bounded chunks, using the common download sink for cancellation. / 공통 다운로드 출력의 취소 기능을 쓰며 원본을 일정 크기씩 복사한다.
             * @param output guarded partial file / 보호된 부분 파일
             * @throws IOException if the response is truncated or the transfer fails / 응답이 잘렸거나 전송이 실패했을 때 */
            public void writeTo(OutputStream output) throws IOException {
                ByteSource input = held.open();
                try {
                    byte[] buffer = new byte[64 * 1024];
                    long offset = 0;
                    // 파일 스풀도 전체를 메모리에 올리지 않고 전송한다.
                    while (offset < input.length()) {
                        int read = input.read(offset, buffer, 0, buffer.length);
                        if (read <= 0) {
                            throw new IOException("PDF response was truncated");
                        }
                        output.write(buffer, 0, read);
                        offset += read;
                    }
                } finally {
                    input.close();
                }
            }

            /** Gives up this transfer's hold exactly once. / 이 전송의 보관을 한 번 놓는다. */
            public void close() {
                synchronized (PdfPagePresentation.this) {
                    if (!released) {
                        released = true;
                        saves--;
                        releaseSource();
                    }
                }
            }
        }, held.length());
    }

    /** Starts PDF printing and keeps the engine open through the accepted job. / PDF 인쇄를 시작하고 접수한 작업 동안 엔진을 열어 둔다.
     * @param requested host printer job, or null for the default / 호스트 인쇄 작업. 기본값은 null
     * @param attributes requested attributes or null / 요청 속성 또는 null
     * @param dialog true to ask for print settings / 인쇄 설정을 물으면 true
     * @return true if an open PDF accepted the job / 열린 PDF가 작업을 접수하면 true */
    synchronized boolean print(final PrinterJob requested, PrintRequestAttributeSet attributes, final boolean dialog) {
        if (!live() || !printReady) {
            return false;
        }
        final PrintRequestAttributeSet settings = attributes == null ? new HashPrintRequestAttributeSet()
                : new HashPrintRequestAttributeSet(attributes);
        worker.execute(new Runnable() {
            /** Prepares the job, asks on Swing when requested, and prints off Swing. / 작업을 준비하고 필요하면 Swing에서 묻고 Swing 밖에서 인쇄한다. */
            public void run() {
                try {
                    final PrinterJob job = requested == null ? PrinterJob.getPrinterJob() : requested;
                    if (requested == null) {
                        job.setJobName(response.address);
                    }
                    job.setPageable(pdf.printBook());
                    final boolean[] accepted = { !dialog };
                    if (dialog) {
                        SwingUtilities.invokeAndWait(new Runnable() {
                            /** Shows the platform print dialog. / 플랫폼 인쇄 대화 상자를 표시한다. */
                            public void run() {
                                accepted[0] = job.printDialog(settings);
                            }
                        });
                    }
                    if (accepted[0]) {
                        job.print(settings);
                    }
                } catch (PrinterException error) {
                    printFailed(error);
                } catch (RuntimeException error) {
                    printFailed(error);
                } catch (InvocationTargetException error) {
                    printFailed(error.getCause());
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        return true;
    }

    /** Posts an error visible to the PDF view. / PDF 뷰에 보이는 오류를 게시한다.
     * @param error printer or dialog failure / 인쇄 또는 창 실패 */
    private void printFailed(final Throwable error) {
        post(new Runnable() {
            /** Shows the failure beside the PDF tools. / PDF 도구 옆에 실패를 표시한다. */
            public void run() {
                status.setTextContent("Cannot print PDF: " + error.getMessage());
                status.removeAttribute("hidden");
            }
        });
    }

    /** Resolves a physical number or a displayed page label. / 물리 번호 또는 표시 쪽 레이블을 해석한다.
     * @param value trimmed editor text / 양끝 공백을 없앤 입력 문구 */
    private void select(final String value) {
        if (pages == 0) {
            return;
        }
        final long before = revision;
        final int selected = page;
        submit(new Runnable() {
            /** Looks up the label on the engine queue. / 엔진 큐에서 레이블을 조회한다. */
            public void run() {
                int match = -1;
                int total = pdf.getPageCount();
                // 현재 표시 레이블이 그대로 있으면 동일 이름의 다른 물리 쪽으로 이동하지 않는다.
                if (value.equals(pdf.getPageLabel(selected))) {
                    match = selected;
                } else {
                    try {
                        int physical = Integer.parseInt(value);
                        if (physical >= 1 && physical <= total) {
                            match = physical - 1;
                        }
                    } catch (NumberFormatException ignored) {
                        // 로마 숫자 등의 쪽 레이블도 허용한다.
                    }
                }
                // 유효한 물리 번호가 없으면 첫 번째로 일치하는 비어 있지 않은 쪽 레이블을 고른다.
                for (int i = 0; match < 0 && value.length() > 0 && i < total; i++) {
                    if (value.equals(pdf.getPageLabel(i))) {
                        match = i;
                    }
                }
                final int chosen = match;
                final String label = pdf.getPageLabel(selected);
                post(new Runnable() {
                    /** Uses the result only for the original input state. / 원래 입력 상태에 대해서만 결과를 쓴다. */
                    public void run() {
                        if (revision == before) {
                            if (chosen >= 0 && chosen != selected) {
                                render(chosen, zoom);
                            } else {
                                number.setValue(label);
                            }
                        }
                    }
                });
            }
        });
    }

    /** Enqueues a render and supersedes any pending older raster. / 렌더링을 예약하고 밀린 이전 이미지 작업을 대체한다.
     * @param index zero-based page / 0부터 시작하는 쪽
     * @param magnification requested zoom / 요청 확대율 */
    private void render(final int index, final double magnification) {
        if (index == page && magnification == zoom && image != null && displayed == revision) {
            return;
        }
        page = index;
        zoom = magnification;
        final long ticket = ++revision;
        submit(new Runnable() {
            /** Renders the most recent requested page off the DOM queue. / DOM 큐 밖에서 최근 요청 쪽을 그린다. */
            public void run() {
                if (ticket != revision) {
                    return;
                }
                try {
                    final Dimension size = pdf.getPageSize(index);
                    final String label = pdf.getPageLabel(index);
                    BufferedImage raster = pdf.render(index, magnification);
                    int w = raster.getWidth();
                    int h = raster.getHeight();
                    if ((long) w * h > MAX_PIXELS) {
                        throw new IOException("PDF page raster exceeds the display budget");
                    }
                    final DecodedImage decoded = new DecodedImage(w, h, raster.getRGB(0, 0, w, h, null, 0, w));
                    post(new Runnable() {
                        /** Publishes the image with its requested CSS extent. / 요청한 CSS 영역과 함께 이미지를 게시한다. */
                        public void run() {
                            if (ticket == revision) {
                                displayed = ticket;
                                image = decoded;
                                number.setValue(label);
                                canvas.setAttribute("width", extent(size.width, magnification));
                                canvas.setAttribute("height", extent(size.height, magnification));
                                canvas.removeAttribute("hidden");
                                status.setAttribute("hidden", "");
                                presentation.canvasChanged();
                            }
                        }
                    });
                } catch (final IOException error) {
                    post(new Runnable() {
                        /** Shows the error for the latest request. / 최근 요청의 오류를 표시한다. */
                        public void run() {
                            if (ticket == revision) {
                                image = null;
                                canvas.setAttribute("hidden", "");
                                status.setTextContent("Cannot display PDF page: " + error.getMessage());
                                status.removeAttribute("hidden");
                                presentation.canvasChanged();
                            }
                        }
                    });
                }
            }
        });
    }

    /** Formats a positive CSS canvas dimension. / 양수 CSS 캔버스 치수를 문자열로 만든다.
     * @param points cropped size at normal zoom / 일반 배율에서 크롭한 크기
     * @param zoom requested display scale / 요청 표시 배율
     * @return canvas attribute value / 캔버스 속성 값 */
    private static String extent(int points, double zoom) {
        return String.valueOf(Math.max(1L, Math.min(Integer.MAX_VALUE, Math.round(points * zoom))));
    }

    /** Resolves a click to a PDF destination using the displayed page's geometry. / 표시한 쪽의 기하로 클릭의 PDF 목적지를 해석한다.
     * @param x horizontal canvas position / 캔버스의 가로 좌표
     * @param y vertical canvas position / 캔버스의 세로 좌표 */
    private void follow(final double x, final double y) {
        final int index = page;
        final double magnification = zoom;
        final long ticket = revision;
        submit(new Runnable() {
            /** Reads an annotation on the PDF worker. / PDF 작업자에서 주석을 읽는다. */
            public void run() {
                try {
                    final PdfProvider.Target target = pdf.linkAt(index, x, y, magnification);
                    if (target != null) {
                        post(new Runnable() {
                            /** Navigates through the browser or selects an internal PDF page. / 브라우저로 이동하거나 내부 PDF 쪽을 고른다. */
                            public void run() {
                                if (ticket == revision && target.uri != null) {
                                    String url = UrlUtil.resolve(response.address, target.uri);
                                    if (url != null && !"javascript".equals(UrlUtil.getScheme(url)) && NavigationPolicy.allowed(response.address, url)) {
                                        view.followPdfLink(top, dom, url);
                                    }
                                } else if (ticket == revision && target.page >= 0 && target.page < pages) {
                                    double scale = target.zoom > 0 ? Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, target.zoom)) : zoom;
                                    render(target.page, scale);
                                }
                            }
                        });
                    }
                } catch (IOException ignored) {
                    // 읽을 수 없는 주석은 탐색 대상으로 쓰지 않는다.
                }
            }
        });
    }

    /** Submits work while retirement has yet to be queued. / 폐기 작업을 예약하기 전에 작업을 제출한다.
     * @param work serialized PDF operation / 직렬화할 PDF 작업 */
    private synchronized void submit(final Runnable work) {
        if (!closed) {
            worker.execute(new Runnable() {
                /** Drops an operation belonging to a retired page. / 폐기된 쪽에 속한 작업을 버린다. */
                public void run() {
                    if (!closed) {
                        work.run();
                    }
                }
            });
        }
    }

    /** Returns worker results to the document queue. / 작업자 결과를 문서 큐에 돌려준다.
     * @param work DOM update / DOM 갱신 */
    private void post(final Runnable work) {
        session.submitDocumentTask(new Runnable() {
            /** Drops results that outlived the current page. / 현재 쪽보다 늦게 돌아온 결과를 버린다. */
            public void run() {
                if (live()) {
                    work.run();
                }
            }
        });
    }

    /** Returns the PDF image only for the original replacement element. / 원래 대체 요소에만 PDF 이미지를 반환한다.
     * @param element canvas to paint / 그릴 캔버스
     * @return current image or null / 현재 이미지 또는 null */
    public DecodedImage getCanvasImage(Element element) {
        return element == canvas ? image : null;
    }

    /** Retires the view and releases the original source after active PDF work. / 뷰를 폐기하고 진행 중인 PDF 작업 뒤에 원본을 해제한다. */
    synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        image = null;
        if (top != null) {
            worker.execute(new Runnable() {
                /** Closes the PDF handle before deleting its spool. / 스풀을 지우기 전에 PDF 핸들을 닫는다. */
                public void run() {
                    try {
                        if (pdf != null) {
                            pdf.close();
                            pdf = null;
                        }
                    } catch (IOException ignored) {
                        // 핸들 닫기 오류 이후에도 응답을 해제한다.
                    } finally {
                        synchronized (PdfPagePresentation.this) {
                            engineClosed = true;
                            releaseSource();
                        }
                    }
                }
            });
            top = null;
        }
        worker.shutdown();
    }

    /** Releases the response when neither the engine nor a transfer uses it; called under this monitor.
     * 엔진과 전송이 원 응답을 모두 놓으면 해제한다. 이 모니터 아래에서 부른다. */
    private void releaseSource() {
        if (engineClosed && saves == 0 && source != null) {
            source.release();
            source = null;
        }
    }
}
