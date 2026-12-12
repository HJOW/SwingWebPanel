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
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.FileReadLimits;
import org.duckdns.hjow.swingwebpanel.dom.ClipboardData;
import org.duckdns.hjow.swingwebpanel.dom.DragEvent;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.html.FileEntry;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlInputElement;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;

/** Receives user-dropped files through AWT and delivers them on the owning document queue. / AWT로 사용자가 놓은 파일을 받아 소유 문서 큐에서 전달한다. */
final class PageFileDrop implements DropTargetListener {
    /** Component whose coordinates the native events use. / 네이티브 이벤트가 좌표 기준으로 삼는 컴포넌트. */
    private final JComponent component;
    /** Session that owns the document and file reading queues. / 문서 큐와 읽기 큐를 소유한 세션. */
    private final BrowserSession session;
    /** Supplies the current rendered page. / 현재 렌더링된 페이지를 제공한다. */
    private final PageView view;
    /** Supplies frame-aware hit testing and checks page lifetime. / 프레임 좌표 조회와 페이지 수명 검사를 제공한다. */
    private final PageInput input;
    /** AWT target, absent in headless mode. / AWT 대상. 헤드리스에서는 없다. */
    private final DropTarget target;
    /** Gesture at the AWT boundary, changed by native callbacks. / 네이티브 콜백이 바꾸는 AWT 경계의 드래그. */
    private Drag drag;

    /** Tracks one native gesture across the platform and document queues. / 플랫폼 큐와 문서 큐의 네이티브 드래그 하나를 추적한다. */
    private static final class Drag {
        /** Top-level page present when the gesture entered. / 드래그가 들어왔을 때의 최상위 페이지. */
        final PageSnapshot snapshot;
        /** The navigation number at entry. / 드래그가 들어왔을 때의 탐색 번호. */
        final long navigation;
        /** Most recent pending move, under this object's monitor. / 이 객체의 모니터로 보호하는 최근 대기 이동. */
        PageInput.Pointer pending;
        /** Previous hover on the document thread. / 문서 스레드에서의 이전 호버. */
        Hover hover;

        /** Captures the identity of the active document. / 활성 문서의 동일성을 확보한다.
         * @param session owning session / 소유 세션 */
        Drag(BrowserSession session) {
            snapshot = session.getSnapshot();
            navigation = session.getNavigationCount();
        }
    }

    /** An element hit with its frame and coordinates. / 요소와 프레임 및 좌표의 히트 결과. */
    private static final class Hover {
        /** Hit document and layout location. / 맞은 문서와 배치 위치. */
        final PageInput.Located location;
        /** Hit element. / 맞은 요소. */
        final Element element;
        /** Native coordinates converted to a page pointer. / 페이지 포인터로 변환한 네이티브 좌표. */
        final PageInput.Pointer pointer;

        /** Captures the recipient and event coordinates. / 받는 요소와 이벤트 좌표를 확보한다.
         * @param location hit location / 히트 위치
         * @param element hit element / 맞은 요소
         * @param pointer pointer data / 포인터 데이터 */
        Hover(PageInput.Located location, Element element, PageInput.Pointer pointer) {
            this.location = location;
            this.element = element;
            this.pointer = pointer;
        }

        /** Checks whether the original document and element still own the drop. / 원래 문서와 요소가 아직 드롭을 소유하는지 확인한다.
         * @return true for a connected target in the same active document / 같은 활성 문서에 연결된 대상이면 true */
        boolean live() {
            FrameContext frame = location.frame;
            return (frame == null || (!frame.isClosed() && frame.page() == location.doc))
                    && element.isConnected() && element.getOwnerDocument() == location.doc.getDocument();
        }

        /** Returns the control that can accept the file input default. / 파일 입력 기본 동작을 받는 컨트롤을 반환한다.
         * @return editable file input or null / 편집 가능한 파일 입력란 또는 null */
        HtmlInputElement fileInput() {
            if (element instanceof HtmlInputElement && ((HtmlInputElement) element).acceptsFileDrop()) {
                return (HtmlInputElement) element;
            }
            return null;
        }
    }

    /** Attaches the native target. / 네이티브 드롭 대상을 설치한다.
     * @param component component receiving the native event / 네이티브 이벤트를 받는 컴포넌트
     * @param session owning browser session / 소유 브라우저 세션
     * @param view rendered page source / 렌더링된 페이지 출처
     * @param input component input handler / 컴포넌트 입력 처리기 */
    PageFileDrop(JComponent component, BrowserSession session, PageView view, PageInput input) {
        this.component = component;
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
                    drag = null;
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
        drag = new Drag(session);
        dragOver(event);
    }

    /** Negotiates copy for file-list drags. / 파일 목록 드래그에서 복사를 협상한다.
     * @param event native event / 네이티브 이벤트 */
    public void dragOver(DropTargetDragEvent event) {
        if (supportsCopy(event.getSourceActions()) && event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            event.acceptDrag(DnDConstants.ACTION_COPY);
            if (drag != null && current(drag)) {
                queueHover(drag, pointer(event.getLocation()));
            }
        } else {
            event.rejectDrag();
            dragExit(event);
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
        final Drag active = drag;
        drag = null;
        if (active != null) {
            session.submitDocumentTask(new Runnable() {
                /** Ends the protected hover on the document thread. / 문서 스레드에서 보호 모드 호버를 끝낸다. */
                public void run() {
                    leave(active, null);
                }
            });
        }
    }

    /** Captures file handles while the platform transfer is valid. / 플랫폼 전송이 유효한 동안 파일 참조를 확보한다.
     * @param event native event / 네이티브 이벤트 */
    public void drop(DropTargetDropEvent event) {
        // 원본 파일 이동을 요청하지 않고 AWT가 제공하는 파일 목록만 받는다.
        if (!supportsCopy(event.getSourceActions()) || !event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            dragExit(event);
            event.rejectDrop();
            return;
        }
        Drag active = drag == null ? new Drag(session) : drag;
        drag = null;
        if (!current(active)) {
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
                queued = !paths.isEmpty() && enqueue(active, pointer(event.getLocation()), paths);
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

    /** Converts an AWT drop position to the pointer coordinates used by DOM input. / AWT 위치를 DOM 입력의 포인터 좌표로 변환한다.
     * @param point native component coordinates / 네이티브 컴포넌트 좌표
     * @return pointer with page zoom applied / 페이지 확대가 적용된 포인터 */
    private PageInput.Pointer pointer(Point point) {
        Point screen = new Point(point);
        if (component.isShowing()) {
            SwingUtilities.convertPointToScreen(screen, component);
        }
        MouseEvent event = new MouseEvent(component, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0,
                point.x, point.y, screen.x, screen.y, 0, false, MouseEvent.NOBUTTON);
        return new PageInput.Pointer(event, view.getZoom());
    }

    /** Coalesces pending native movement while document script is busy. / 문서 스크립트가 실행되는 동안 대기 중인 네이티브 이동을 합친다.
     * @param active the gesture / 드래그
     * @param pointer latest position / 최근 위치 */
    private void queueHover(final Drag active, PageInput.Pointer pointer) {
        synchronized (active) {
            boolean queued = active.pending != null;
            active.pending = pointer;
            if (queued) {
                return;
            }
        }
        session.submitDocumentTask(new Runnable() {
            /** Sends hover events at the most recent position. / 가장 최근 위치에 호버 이벤트를 보낸다. */
            public void run() {
                PageInput.Pointer latest;
                synchronized (active) {
                    latest = active.pending;
                    active.pending = null;
                }
                hover(active, latest);
            }
        });
    }

    /** Queues the drop without reading files on the platform callback thread. / 플랫폼 콜백 스레드에서 파일을 읽지 않고 드롭을 예약한다.
     * @param active the gesture / 드래그
     * @param pointer final pointer position / 마지막 포인터 위치
     * @param paths dropped file handles / 놓은 파일 참조
     * @return whether the document task was queued / 문서 작업이 예약되었는지 여부 */
    private boolean enqueue(final Drag active, final PageInput.Pointer pointer, final List<File> paths) {
        final FileReadLimits limits = session.getFileReadLimits();
        return session.submitDocumentTask(new Runnable() {
            /** Checks the real drop position before reading file contents. / 파일을 읽기 전에 실제 드롭 위치를 검사한다. */
            public void run() {
                if (hover(active, pointer)) {
                    read(active, active.hover, paths, limits);
                    active.hover = null;
                } else {
                    leave(active, null);
                }
            }
        });
    }

    /** Checks navigation and component lifetime before using an input target. / 입력 대상을 쓰기 전에 탐색과 컴포넌트 수명을 확인한다.
     * @param active the gesture / 드래그
     * @return whether the drop still belongs to the active page / 드롭이 아직 활성 페이지에 속하는지 여부 */
    private boolean current(Drag active) {
        return input.current(active.snapshot) && active.navigation == session.getNavigationCount();
    }

    /** Updates the target and decides whether the DOM can receive a copy. / 대상을 갱신하고 DOM이 복사를 받을 수 있는지 정한다.
     * @param active the gesture / 드래그
     * @param pointer current pointer / 현재 포인터
     * @return whether the hovered element accepts the drop / 호버 요소가 드롭을 받는지 여부 */
    private boolean hover(Drag active, PageInput.Pointer pointer) {
        RenderedPage rendered = view.getRenderedPage();
        if (rendered == null || !current(active)) {
            return false;
        }
        PageInput.Located location = input.locate(active.snapshot, rendered, pointer.x, pointer.y);
        Element element = location.hit.getElement();
        if (location.doc == null || location.bar != FrameContext.BAR_NONE || element == null || !element.isConnected()) {
            leave(active, null);
            return false;
        }
        Hover hit = new Hover(location, element, pointer);
        // 새 대상에 들어가는 이벤트를 보낸 후 이전 대상에서 나간다.
        if (active.hover == null || active.hover.element != element) {
            fire(hit, "dragenter", null, protectedData("copy"));
            leave(active, hit);
        }
        active.hover = hit;
        if (!current(active) || !hit.live()) {
            return false;
        }
        ClipboardData data = protectedData("copy");
        boolean defaultAction = fire(hit, "dragover", null, data);
        // 스크립트는 dragover를 취소해 받으며, 파일 입력란에는 폼 기본 동작이 있다.
        return current(active) && hit.live() && (defaultAction ? hit.fileInput() != null : "copy".equals(data.getDropEffect()));
    }

    /** Ends the last hover and sends a protected leave event when the previous target is still live. / 마지막 호버를 끝내고 원래 대상이 유효하면 보호 모드 leave를 보낸다.
     * @param active the gesture / 드래그
     * @param next the next hover or null / 다음 호버 또는 null */
    private void leave(Drag active, Hover next) {
        Hover previous = active.hover;
        active.hover = null;
        if (previous != null && current(active) && previous.live()) {
            // 다른 프레임의 요소를 relatedTarget으로 노출하지 않는다.
            Element related = next != null && next.location.doc == previous.location.doc ? next.element : null;
            fire(previous, "dragleave", related, protectedData("none"));
        }
    }

    /** Builds a protected view showing that the platform offers files. / 플랫폼이 파일을 제공한다는 보호 모드 뷰를 만든다.
     * @param effect proposed drop effect / 제안한 드롭 효과
     * @return protected data transfer / 보호 모드 데이터 전달 객체 */
    private static ClipboardData protectedData(String effect) {
        ClipboardData data = new ClipboardData();
        data.putFile(null);
        data.forceEffectAllowed("copy");
        data.setDropEffect(effect);
        data.setMode(ClipboardData.PROTECTED);
        return data;
    }

    /** Sends one trusted drag event and disconnects its transfer before queued JavaScript jobs. / 신뢰된 드래그 이벤트를 보내고 JavaScript 예약 작업 전 전송 연결을 끊는다.
     * @param hit the receiving element and coordinates / 받는 요소와 좌표
     * @param type DOM event type / DOM 이벤트 종류
     * @param related other target or null / 상대 대상 또는 null
     * @param data event data transfer / 이벤트 데이터 전달 객체
     * @return true if the event was not canceled / 이벤트를 취소하지 않았으면 true */
    private boolean fire(final Hover hit, String type, Element related, final ClipboardData data) {
        final DragEvent event = new DragEvent(type, true, !"dragleave".equals(type));
        event.setComposed(true);
        input.fillMouse(event, hit.pointer, hit.location, related, 0, 0);
        event.setDataTransfer(data);
        final boolean[] allowed = { true };
        hit.location.doc.runInputTask(new Runnable() {
            /** Dispatches and detaches the store before the task checkpoint. / 작업 체크포인트 전에 이벤트를 보내고 저장소를 분리한다. */
            public void run() {
                try {
                    allowed[0] = hit.element.dispatchTrustedEvent(event);
                } finally {
                    data.disable();
                }
            }
        });
        return allowed[0];
    }

    /** Reads on a loader thread and rechecks the target on the document queue. / 로더 스레드에서 읽고 문서 큐에서 대상을 다시 확인한다.
     * @param active the gesture / 드래그
     * @param hit original hit including any containing frame / 포함하는 프레임이 있는 원래 히트
     * @param paths dropped file handles / 놓은 파일 참조
     * @param limits settings captured at the drop / 드롭 시 확보한 설정 */
    private void read(final Drag active, final Hover hit, final List<File> paths, final FileReadLimits limits) {
        session.submitRead(new Runnable() {
            /** Reads the file snapshots needed for this drop. / 드롭에 필요한 파일 스냅샷을 읽는다. */
            public void run() {
                if (!current(active)) {
                    return;
                }
                final List<FileEntry> files = PageFormHost.readFiles(paths, true, limits.getMaxFileBytes(), limits.getMaxDropBytes());
                session.submitDocumentTask(new Runnable() {
                    /** Publishes the files only to the document that accepted the drop. / 드롭을 받은 문서에만 파일을 게시한다. */
                    public void run() {
                        if (current(active) && hit.live() && !files.isEmpty()) {
                            deliver(active, hit, files);
                        }
                    }
                });
            }
        });
    }

    /** Dispatches a read-only drop and applies the native file input default when allowed. / 읽기 전용 드롭을 보내고 허용하면 파일 입력의 기본 동작을 적용한다.
     * @param active the gesture / 드래그
     * @param hit original recipient / 원래 받는 요소
     * @param files read file snapshots / 읽은 파일 스냅샷 */
    private void deliver(Drag active, Hover hit, final List<FileEntry> files) {
        final HtmlInputElement control = hit.fileInput();
        ClipboardData data = new ClipboardData();
        data.forceEffectAllowed("copy");
        data.setDropEffect("copy");
        data.setMode(ClipboardData.READ_ONLY);
        // 실제 파일은 승인된 drop 이벤트의 읽기 전용 저장소에만 넣는다.
        for (FileEntry file : files) {
            data.putFile(file);
        }
        if (fire(hit, "drop", null, data) && control != null && current(active) && hit.live()) {
            hit.location.doc.runInputTask(new Runnable() {
                /** Applies the control's file selection and form events. / 컨트롤의 파일 선택과 폼 이벤트를 적용한다. */
                public void run() {
                    control.selectDroppedFiles(files);
                }
            });
        }
    }
}
