package org.duckdns.hjow.swingwebpanel;

import java.awt.GraphicsEnvironment;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JDialog;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.core.BrowserSession;
import org.duckdns.hjow.swingwebpanel.core.DevToolsEvaluation;
import org.duckdns.hjow.swingwebpanel.core.PageSnapshot;
import org.duckdns.hjow.swingwebpanel.devtools.NetworkLog;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;

/** Owns the current developer window and connects observability only during its lifetime. / 현재 개발자 창을 소유하고 그 수명 동안만 관찰 기능을 연결한다. */
final class DevToolsController {
    /** Browser inspected by this controller. / 이 제어기가 조사하는 브라우저. */
    private final SwingWebPanel owner;
    /** Shared transport used by the inspected browser. / 조사하는 브라우저의 공통 전송 계층. */
    private final ResourceFetcher fetcher;
    /** Expression evaluator for the browser's document queue. / 브라우저 문서 대기열의 식 평가기. */
    private final DevToolsEvaluation evaluation;
    /** Inspected page state used by Sources. / Sources에서 사용하는 조사 페이지 상태. */
    private final BrowserSession session;
    /** Currently open window, set on the EDT. / EDT에서 지정한 현재 열린 창. */
    private volatile Inspection opened;

    /** Binds a controller to the browser and its request transport. / 제어기를 브라우저 및 전송 계층에 연결한다.
     * @param owner component being inspected / 조사할 컴포넌트
     * @param fetcher browser transport / 브라우저 전송 계층
     * @param session inspected document queue / 조사하는 문서 대기열 */
    DevToolsController(SwingWebPanel owner, ResourceFetcher fetcher, BrowserSession session) {
        this.owner = owner;
        this.fetcher = fetcher;
        this.session = session;
        evaluation = new DevToolsEvaluation(session);
    }

    /** Opens the existing window or creates one on the EDT. / EDT에서 기존 창을 표시하거나 새로 만든다. */
    void open() {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }
        if (SwingUtilities.isEventDispatchThread()) {
            openWindow();
        } else {
            SwingUtilities.invokeLater(new Runnable() {
                /** Opens the window on the EDT. / EDT에서 창을 연다. */
                public void run() {
                    openWindow();
                }
            });
        }
    }

    /** Checks the live state from a host thread. / 호스트 스레드에서 창의 유효 상태를 확인한다.
     * @return true while a window is attached / 창이 연결돼 있으면 true */
    boolean isOpen() {
        return opened != null;
    }

    /** Requests closing the current window on the EDT. / 현재 창을 EDT에서 닫도록 요청한다. */
    void close() {
        if (SwingUtilities.isEventDispatchThread()) {
            detach(opened);
        } else {
            SwingUtilities.invokeLater(new Runnable() {
                /** Closes the matching window. / 일치하는 창을 닫는다. */
                public void run() {
                    detach(opened);
                }
            });
        }
    }

    /** Detaches the transport immediately, then closes the Swing window. / 전송 관찰을 즉시 해제하고 Swing 창을 닫는다. */
    void dispose() {
        synchronized (this) {
            Inspection active = opened;
            if (active != null) {
                fetcher.setRequestObserver(null);
                active.network.close();
            }
        }
        close();
    }

    /** Clears the developer views while preserving the existing window. / 기존 창을 유지하며 개발자 화면의 기록을 지운다. */
    void reset() {
        final Inspection inspection = opened;
        if (inspection == null) {
            return;
        }
        inspection.network.clear();
        if (SwingUtilities.isEventDispatchThread()) {
            inspection.console.clearMessages();
        } else {
            SwingUtilities.invokeLater(new Runnable() {
                /** Clears the existing console if still attached. / 콘솔이 연결 중이면 기존 기록을 지운다. */
                public void run() {
                    if (opened == inspection) {
                        inspection.console.clearMessages();
                    }
                }
            });
        }
    }

    /** Clears non-preserved console events at a new navigation. / 새 탐색에서 보존하지 않는 콘솔 이벤트를 지운다. */
    void navigationStarted() {
        Inspection inspection = opened;
        if (inspection != null) {
            inspection.console.navigationStarted();
        }
    }

    /** Synchronizes the archive with a newly confirmed document including local content. / 로컬 원문을 포함해 새 확정 문서와 보관함을 맞춘다.
     * @param snapshot just-confirmed document / 방금 확정한 문서 */
    void documentConfirmed(PageSnapshot snapshot) {
        Inspection inspection = opened;
        if (inspection != null && session.getSnapshot() == snapshot) {
            inspection.network.setSourceNavigation(session.getConfirmedRequestId());
        }
    }

    /** Creates the dialog while keeping the inspection independent of its Swing owner. / Swing 소유 창과 조사 세션을 분리하며 대화상자를 만든다. */
    private void openWindow() {
        if (owner.isDisposed()) {
            return;
        }
        Inspection existing = opened;
        if (existing != null) {
            existing.window.toFront();
            return;
        }
        NetworkLog network = new NetworkLog();
        final JTabbedPane tabs = new JTabbedPane();
        final DevToolsSources sources = new DevToolsSources(session, network);
        DevToolsNetwork requestView = new DevToolsNetwork(network);
        DevToolsConsole console = new DevToolsConsole(evaluation, new DevToolsConsole.SourceLink() {
            /** Opens the emitting file and line in Sources. / Sources에서 로그의 파일과 줄을 연다.
             * @param event selected console event / 선택한 콘솔 이벤트 */
            public void open(ConsoleEvent event) {
                String script = event.getScriptUrl();
                String document = event.getDocumentUrl();
                sources.showLocation(script.length() == 0 ? document : script, document, event.getLineNumber());
                tabs.setSelectedComponent(sources);
            }
        });
        tabs.addTab("Console", console);
        tabs.addTab("Sources", sources);
        tabs.addTab("Network", requestView);
        JDialog window = owner.createDevToolsWindow(tabs);
        if (window == null) {
            return;
        }
        final Inspection inspection = new Inspection(window, console, sources, requestView, network);
        synchronized (this) {
            // 호스트의 창 생성 훅이 컴포넌트를 폐기할 수 있으므로 연결하기 직전에 다시 검증한다.
            if (owner.isDisposed()) {
                window.dispose();
                return;
            }
            try {
                owner.addConsoleListener(console);
            } catch (IllegalStateException disposed) {
                window.dispose();
                return;
            }
            opened = inspection;
            fetcher.setRequestObserver(inspection.network);
        }
        inspection.closedListener = new WindowAdapter() {
            /** Drops the diagnostic connection when the dialog is disposed. / 대화상자를 폐기하면 진단 연결을 해제한다.
             * @param event window event / 창 이벤트 */
            public void windowClosed(WindowEvent event) {
                detach(inspection);
            }
        };
        window.addWindowListener(inspection.closedListener);
        inspection.hiddenListener = new ComponentAdapter() {
            /** Treats a host hiding the dialog as closing developer tools. / 호스트가 대화상자를 숨기면 개발자 도구를 닫는다.
             * @param event component event / 컴포넌트 이벤트 */
            public void componentHidden(ComponentEvent event) {
                detach(inspection);
            }
        };
        window.addComponentListener(inspection.hiddenListener);
        try {
            window.setVisible(true);
            if (opened == inspection) {
                console.start();
                sources.start();
                requestView.start();
                owner.devToolsVisibilityChanged(true);
            }
        } catch (RuntimeException exception) {
            detach(inspection);
            throw exception;
        }
    }

    /** Removes the matching window and its listeners and recording state. / 일치하는 창과 리스너 및 기록 상태를 해제한다.
     * @param inspection matching open inspection / 일치하는 열린 조사 세션 */
    private void detach(Inspection inspection) {
        if (inspection == null || opened != inspection) {
            return;
        }
        synchronized (this) {
            opened = null;
            fetcher.setRequestObserver(null);
            inspection.network.close();
        }
        owner.removeConsoleListener(inspection.console);
        inspection.console.stop();
        inspection.sources.stop();
        inspection.requestView.stop();
        inspection.console.clearMessages();
        inspection.window.removeWindowListener(inspection.closedListener);
        inspection.window.removeComponentListener(inspection.hiddenListener);
        inspection.window.dispose();
        owner.devToolsVisibilityChanged(false);
    }

    /** Retains data only while one developer window remains associated. / 개발자 창 하나가 연결된 동안에만 데이터를 보관한다. */
    private static final class Inspection {
        /** Native developer window. / 네이티브 개발자 창. */
        private final JDialog window;
        /** Console event sink. / 콘솔 이벤트 수신기. */
        private final DevToolsConsole console;
        /** Source navigator owned by this inspection. / 이 조사 세션이 소유하는 원문 탐색기. */
        private final DevToolsSources sources;
        /** Request table and detail view. / 요청 표와 상세 화면. */
        private final DevToolsNetwork requestView;
        /** Optional request observer for this session. / 이 세션의 선택적 요청 관찰자. */
        private final NetworkLog network;
        /** Releases the connection on a native close. / 네이티브 창을 닫을 때 연결을 해제한다. */
        private WindowAdapter closedListener;
        /** Releases the connection if a host hides the window. / 호스트가 창을 숨길 때 연결을 해제한다. */
        private ComponentAdapter hiddenListener;

        /** Captures the open developer window and event view. / 열린 개발자 창과 이벤트 화면을 보관한다.
         * @param window modeless dialog / 비모달 대화상자
         * @param console console view / 콘솔 화면
         * @param sources source navigator / 원문 탐색기
         * @param requestView request table view / 요청 표 화면
         * @param network shared request recording and source archive / 공용 요청 기록 및 원문 보관함 */
        Inspection(JDialog window, DevToolsConsole console, DevToolsSources sources, DevToolsNetwork requestView, NetworkLog network) {
            this.window = window;
            this.console = console;
            this.sources = sources;
            this.requestView = requestView;
            this.network = network;
        }
    }
}
