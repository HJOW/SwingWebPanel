package org.duckdns.hjow.swingwebpanel.core;

import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.awt.dnd.DropTargetListener;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.html.FileEntry;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlInputElement;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;

/** Receives user-dropped files through AWT and delivers them on the owning document queue. / AWT로 사용자가 놓은 파일을 받아 소유 문서 큐에서 전달한다. */
final class PageFileDrop implements DropTargetListener {
    /** Session that owns the document and file reading queues. / 문서 큐와 읽기 큐를 소유한 세션. */
    private final BrowserSession session;
    /** Supplies the current rendered page. / 현재 렌더링된 페이지를 제공한다. */
    private final PageView view;
    /** Supplies frame-aware hit testing and checks page lifetime. / 프레임 좌표 조회와 페이지 수명 검사를 제공한다. */
    private final PageInput input;
    /** AWT target, absent in headless mode. / AWT 대상. 헤드리스에서는 없다. */
    private final DropTarget target;

    /** Attaches the native target. / 네이티브 드롭 대상을 설치한다.
     * @param component component receiving the native event / 네이티브 이벤트를 받는 컴포넌트
     * @param session owning browser session / 소유 브라우저 세션
     * @param view rendered page source / 렌더링된 페이지 출처
     * @param input component input handler / 컴포넌트 입력 처리기 */
    PageFileDrop(JComponent component, BrowserSession session, PageView view, PageInput input) {
        this.session = session;
        this.view = view;
        this.input = input;
        target = GraphicsEnvironment.isHeadless() ? null : new DropTarget(component, DnDConstants.ACTION_COPY, this, true);
    }

    /** Detaches the native target on the EDT. / EDT에서 네이티브 드롭 대상을 해제한다. */
    void dispose() {
        if (target != null) {
            Runnable detach = new Runnable() {
                /** Removes the component association. / 컴포넌트 연결을 제거한다. */
                public void run() {
                    target.setComponent(null);
                }
            };
            if (SwingUtilities.isEventDispatchThread()) {
                detach.run();
            } else {
                SwingUtilities.invokeLater(detach);
            }
        }
    }

    /** Negotiates a file drag entering the component. / 컴포넌트에 들어온 파일 드래그를 협상한다.
     * @param event native event / 네이티브 이벤트 */
    public void dragEnter(DropTargetDragEvent event) {
        dragOver(event);
    }

    /** Negotiates copy for file-list drags. / 파일 목록 드래그에서 복사를 협상한다.
     * @param event native event / 네이티브 이벤트 */
    public void dragOver(DropTargetDragEvent event) {
        if (supportsCopy(event.getSourceActions()) && event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            event.acceptDrag(DnDConstants.ACTION_COPY);
        } else {
            event.rejectDrag();
        }
    }

    /** Rechecks supported behavior after a native action change. / 네이티브 동작 변경 후 지원하는 동작을 다시 검사한다.
     * @param event native event / 네이티브 이벤트 */
    public void dropActionChanged(DropTargetDragEvent event) {
        dragOver(event);
    }

    /** Receives departure from the component. / 컴포넌트에서 나가는 것을 받는다.
     * @param event native event / 네이티브 이벤트 */
    public void dragExit(DropTargetEvent event) {
    }

    /** Captures file handles while the platform transfer is valid. / 플랫폼 전송이 유효한 동안 파일 참조를 확보한다.
     * @param event native event / 네이티브 이벤트 */
    public void drop(DropTargetDropEvent event) {
        // 원본 파일 이동을 요청하지 않고 AWT가 제공하는 파일 목록만 받는다.
        if (!supportsCopy(event.getSourceActions()) || !event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            event.rejectDrop();
            return;
        }
        event.acceptDrop(DnDConstants.ACTION_COPY);
        boolean queued = false;
        try {
            Object data = event.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
            if (data instanceof List<?>) {
                List<File> paths = new ArrayList<File>();
                // 전달 형식과 일치하는 실제 File 항목만 복사한다.
                for (Object item : (List<?>) data) {
                    if (item instanceof File) {
                        paths.add((File) item);
                    }
                }
                queued = !paths.isEmpty() && enqueue(event.getLocation(), paths);
            }
        } catch (UnsupportedFlavorException e) {
            // 드래그 출처가 파일 목록을 거절했다.
        } catch (IOException e) {
            // 운영체제에서 파일 목록을 받을 수 없었다.
        } finally {
            event.dropComplete(queued);
        }
    }

    /** Checks whether a platform drag supports copy. / 플랫폼 드래그가 복사를 지원하는지 확인한다.
     * @param actions platform source mask / 플랫폼 출처 동작 비트
     * @return true if copy is available / 복사를 사용할 수 있으면 true */
    private static boolean supportsCopy(int actions) {
        return (actions & DnDConstants.ACTION_COPY) != 0;
    }

    /** Queues the drop without reading files on the platform callback thread. / 플랫폼 콜백 스레드에서 파일을 읽지 않고 드롭을 예약한다.
     * @param point native component coordinates / 네이티브 컴포넌트 좌표
     * @param paths dropped file handles / 놓은 파일 참조
     * @return whether the document task was queued / 문서 작업이 예약되었는지 여부 */
    private boolean enqueue(Point point, final List<File> paths) {
        final PageSnapshot snapshot = session.getSnapshot();
        final long navigation = session.getNavigationCount();
        double zoom = view.getZoom();
        final int x = (int) Math.round(point.x / zoom);
        final int y = (int) Math.round(point.y / zoom);
        return session.submitDocumentTask(new Runnable() {
            /** Resolves the file input without exposing any paths to the document. / 문서에 경로를 노출하지 않고 파일 입력란을 찾는다. */
            public void run() {
                RenderedPage rendered = view.getRenderedPage();
                if (rendered == null || !current(snapshot, navigation)) {
                    return;
                }
                PageInput.Located hit = input.locate(snapshot, rendered, x, y);
                Element element = hit.hit.getElement();
                if (hit.bar != FrameContext.BAR_NONE || !(element instanceof HtmlInputElement)) {
                    return;
                }
                HtmlInputElement control = (HtmlInputElement) element;
                if (control.acceptsFileDrop()) {
                    read(snapshot, navigation, hit, control, paths);
                }
            }
        });
    }

    /** Checks navigation and component lifetime before using an input target. / 입력 대상을 쓰기 전에 탐색과 컴포넌트 수명을 확인한다.
     * @param snapshot page at the drop / 드롭 시 페이지
     * @param navigation navigation count at the drop / 드롭 시 탐색 번호
     * @return whether the drop still belongs to the active page / 드롭이 아직 활성 페이지에 속하는지 여부 */
    private boolean current(PageSnapshot snapshot, long navigation) {
        return input.current(snapshot) && navigation == session.getNavigationCount();
    }

    /** Reads on a loader thread and rechecks the target on the document queue. / 로더 스레드에서 읽고 문서 큐에서 대상을 다시 확인한다.
     * @param snapshot page at the drop / 드롭 시 페이지
     * @param navigation navigation count at the drop / 드롭 시 탐색 번호
     * @param hit original hit including any containing frame / 포함하는 프레임이 있는 원래 히트
     * @param control file input / 파일 입력란
     * @param paths dropped file handles / 놓은 파일 참조 */
    private void read(final PageSnapshot snapshot, final long navigation, final PageInput.Located hit,
            final HtmlInputElement control, final List<File> paths) {
        final boolean multiple = control.hasAttribute("multiple");
        session.submitRead(new Runnable() {
            /** Reads the file snapshots needed for this drop. / 드롭에 필요한 파일 스냅샷을 읽는다. */
            public void run() {
                if (!current(snapshot, navigation)) {
                    return;
                }
                final List<FileEntry> files = PageFormHost.readFiles(paths, multiple, PageFormHost.MAX_FILE_BYTES);
                session.submitDocumentTask(new Runnable() {
                    /** Selects files only in the document that accepted the drop. / 드롭을 받은 문서 안에서만 파일을 선택한다. */
                    public void run() {
                        if (current(snapshot, navigation) && (hit.frame == null || hit.frame.page() == hit.doc)
                                && control.getOwnerDocument() == hit.doc.getDocument()) {
                            hit.doc.runInputTask(new Runnable() {
                                /** Applies the form default and runs its script checkpoint. / 폼 기본 동작과 스크립트 체크포인트를 실행한다. */
                                public void run() {
                                    control.selectDroppedFiles(files);
                                }
                            });
                        }
                    }
                });
            }
        });
    }
}
