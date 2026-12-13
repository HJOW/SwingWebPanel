package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Font;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.Icon;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import org.duckdns.hjow.swingwebpanel.content.ContentClassifier;
import org.duckdns.hjow.swingwebpanel.content.ContentKind;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.PointerEvent;
import org.duckdns.hjow.swingwebpanel.dom.RelatedEvent;
import org.duckdns.hjow.swingwebpanel.dom.UiEvent;
import org.duckdns.hjow.swingwebpanel.dom.html.LegacyContextMenu;
import org.duckdns.hjow.swingwebpanel.js.host.BrowsingContext;
import org.duckdns.hjow.swingwebpanel.layout.LayoutBox;
import org.duckdns.hjow.swingwebpanel.net.BlobUrlStore;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;

/** Constructs author context menus on the EDT and executes their commands on the document queue.
 * 작성자 컨텍스트 메뉴를 EDT에서 만들고 명령을 문서 큐에서 실행한다. */
final class PageContextMenu implements PopupMenuListener {

    /** The component that owns the popup. / 팝업을 소유하는 컴포넌트. */
    private final JComponent component;
    /** The page and document queue. / 페이지와 문서 큐. */
    private final BrowserSession session;
    /** The rendered page and its viewport geometry. / 렌더링한 페이지와 뷰포트 기하. */
    private final PageView view;
    /** The existing activation path for links and controls. / 링크와 컨트롤의 기존 활성화 경로. */
    private final PageInput input;
    /** The host's optional menu supplier. / 호스트의 선택적 메뉴 제공자. */
    private final PageInput.ContextMenuHost host;
    /** Invalidates earlier presentations and actions. / 앞선 표시와 명령을 무효화하는 번호. */
    private final AtomicInteger generation = new AtomicInteger();
    /** The last popup while visible, accessed on the EDT only. / 표시 중인 마지막 팝업. EDT에서만 접근한다. */
    private JPopupMenu displayed;

    /** Creates the controller once for a component. / 컴포넌트에서 사용하는 제어기를 만든다.
     * @param component owning component / 소유 컴포넌트
     * @param session active page and task queue / 활성 페이지와 작업 큐
     * @param view rendered page and viewport / 렌더링한 페이지와 뷰포트
     * @param input existing link and control activation controller / 기존 링크·컨트롤 활성화 제어기
     * @param host menu supplier, or null to use only author entries / 메뉴 제공자. 작성자 항목만 쓰면 null */
    PageContextMenu(JComponent component, BrowserSession session, PageView view, PageInput input, PageInput.ContextMenuHost host) {
        this.component = component;
        this.session = session;
        this.view = view;
        this.input = input;
        this.host = host;
    }

    /** Requests the menu by keyboard, with a synthetic pointer event and a separate visual anchor.
     * 합성 포인터 이벤트와 별도 표시 위치로 키보드 메뉴를 요청한다.
     * @param snapshot the current top-level page / 현재 최상위 페이지
     * @param target focused keyboard target / 키보드 포커스 대상
     * @param shift whether Shift was pressed / Shift 누름 여부 */
    void requestFromKeyboard(PageSnapshot snapshot, Element target, boolean shift) {
        PointerEvent event = new PointerEvent("contextmenu", true, true);
        // Pointer Events에서는 포인팅 장치가 아닌 입력을 ID -1과 빈 장치 종류로 표시한다.
        event.setPointer(-1, "", false, 1, 1, 0, 0, 0, 0, 0, Math.PI / 2, 0);
        event.setModifiers(false, shift, false, false);
        event.setComposed(true);
        HtmlPageDocument top = (HtmlPageDocument) snapshot.getDocument();
        Point anchor = elementAnchor(top, target);
        FrameSet frames = top.frames();
        FrameContext frame = frames == null ? null : frames.frameOf(target.getOwnerDocument());
        request(snapshot, frame, target, event, keyboardLink(target), anchor.x, anchor.y);
    }

    /** Opens an author toolbar submenu beside its trigger. / 작성자 도구 모음의 하위 메뉴를 여는 요소 옆에 표시한다.
     * @param snapshot active page / 활성 페이지
     * @param menu submenu control and source / 하위 메뉴 컨트롤과 원본 */
    void requestFromToolbar(PageSnapshot snapshot, Element menu) {
        if (snapshot.getDocument() instanceof HtmlPageDocument) {
            Point anchor = elementAnchor((HtmlPageDocument) snapshot.getDocument(), menu);
            request(snapshot, null, menu, null, null, anchor.x, anchor.y, true);
        }
    }

    /** Resolves a link containing the focused target, if any. / 포커스 대상을 포함한 링크가 있으면 주소를 해석한다.
     * @param target focused keyboard target / 키보드 포커스 대상
     * @return resolved link or null / 링크 주소 또는 null */
    private static String keyboardLink(Element target) {
        // 포커스가 링크 내부에 있을 때 그 조상 링크를 컨텍스트 대상으로 사용한다.
        for (Element element = target; element != null; element = element.getParentElement()) {
            String name = element.getLocalName();
            if (("a".equals(name) || "area".equals(name)) && element.hasAttribute("href")) {
                return PageInput.resolve(element);
            }
        }
        return null;
    }

    /** Maps the bottom-left of the focused box through enclosing frames into component pixels.
     * 포커스 상자의 왼쪽 아래를 상위 프레임을 따라 컴포넌트 픽셀로 바꾼다.
     * @param top top-level document holder / 최상위 문서 보관자
     * @param target focused element / 포커스 요소
     * @return anchor inside the visible viewport / 보이는 뷰포트의 표시 위치 */
    private Point elementAnchor(HtmlPageDocument top, Element target) {
        RenderedPage outer = view.getRenderedPage();
        Point scroll = view.viewportPosition();
        FrameSet frames = top.frames();
        FrameContext frame = frames == null ? null : frames.frameOf(target.getOwnerDocument());
        RenderedPage rendered = frame == null ? outer : frame.lastRendered();
        LayoutBox box = firstBox(rendered, target);
        Point2D point = new Point2D.Double();
        if (box != null) {
            point.setLocation(box.getX(), box.getY() + box.getHeight());
            toViewport(box, point, frame == null ? scroll : frame.scrollPosition());
        }
        // 각 프레임 안의 점을 콘텐츠 영역에 제한하고 상위 문서의 뷰포트 위치로 바꾼다.
        while (frame != null) {
            BrowsingContext parent = frame.getParent();
            FrameContext parentFrame = parent instanceof FrameContext ? (FrameContext) parent : null;
            RenderedPage parentPage = parentFrame == null ? outer : parentFrame.lastRendered();
            LayoutBox frameBox = firstBox(parentPage, frame.getFrameElement());
            if (frameBox == null) {
                point.setLocation(0, 0);
                break;
            }
            point.setLocation(frameBox.getContentX() + clamp(point.getX(), frameBox.getContentWidth()),
                    frameBox.getContentY() + clamp(point.getY(), frameBox.getContentHeight()));
            toViewport(frameBox, point, parentFrame == null ? scroll : parentFrame.scrollPosition());
            frame = parentFrame;
        }
        double width = outer == null ? 1 : outer.getLayout().getViewportWidth();
        double height = outer == null ? 1 : outer.getLayout().getViewportHeight();
        double zoom = view.getZoom();
        return new Point((int) Math.round((scroll.x + clamp(point.getX(), width)) * zoom),
                (int) Math.round((scroll.y + clamp(point.getY(), height)) * zoom));
    }

    /** Finds the first rendered box of the element. / 요소의 첫 렌더링 상자를 찾는다.
     * @param rendered presentation or null / 화면 표시 상태 또는 null
     * @param element element to find / 찾을 요소
     * @return first box or null / 첫 상자 또는 null */
    private static LayoutBox firstBox(RenderedPage rendered, Element element) {
        List<LayoutBox> boxes = rendered == null ? Collections.<LayoutBox>emptyList() : rendered.getLayout().getBoxes(element);
        return boxes.isEmpty() ? null : boxes.get(0);
    }

    /** Maps a point through the box transform, then accounts for scroll and fixed positioning.
     * 상자의 변환으로 점을 옮긴 다음 스크롤과 고정 배치를 반영한다.
     * @param box box defining the coordinate space / 좌표 공간을 정하는 상자
     * @param point position to update / 갱신할 위치
     * @param scroll the owning viewport scroll / 소유 뷰포트의 스크롤 */
    private static void toViewport(LayoutBox box, Point2D point, Point scroll) {
        AffineTransform transform = box.getFullTransform();
        if (transform != null) {
            transform.transform(point, point);
        }
        // 자신이나 조상이 뷰포트에 고정되었으면 그 좌표에 스크롤을 빼지 않는다.
        for (LayoutBox at = box; at != null; at = at.getParent()) {
            if (at.isFixedPosition()) {
                return;
            }
        }
        point.setLocation(point.getX() - scroll.x, point.getY() - scroll.y);
    }

    /** Keeps an anchor inside its viewport even when the focus is scrolled out. / 포커스가 스크롤 밖에 있어도 표시 위치를 뷰포트 안에 둔다.
     * @param value coordinate / 좌표
     * @param extent size along the axis / 해당 축의 크기
     * @return coordinate inside the extent / 범위 안의 좌표 */
    private static double clamp(double value, double extent) {
        return Math.max(0, Math.min(value, extent - 1));
    }

    /** Dispatches the DOM events, then forwards a fixed set of entries and a Swing component position to the EDT.
     * DOM 이벤트를 전달한 뒤 고정된 항목과 Swing 컴포넌트 위치를 EDT로 보낸다.
     * @param snapshot the current top-level page / 현재 최상위 페이지
     * @param frame frame under the pointer or focus, if any / 포인터나 포커스 대상의 프레임. 없을 수 있음
     * @param subject the requested element, if any / 요청 대상 요소. 없을 수 있음
     * @param event user context menu event, or null when there is no subject / 사용자의 컨텍스트 메뉴 이벤트. 대상이 없으면 null
     * @param link requested link address, if any / 요청 대상 링크 주소. 없을 수 있음
     * @param x component x / 컴포넌트 x
     * @param y component y / 컴포넌트 y */
    void request(PageSnapshot snapshot, FrameContext frame, Element subject, UiEvent event, String link, int x, int y) {
        request(snapshot, frame, subject, event, link, x, y, false);
    }

    /** Retrieves the author menu and marshals its popup to the EDT. / 작성자 메뉴를 구하고 팝업을 EDT로 넘긴다.
     * @param snapshot the current top-level page / 현재 최상위 페이지
     * @param frame frame under the pointer or focus, if any / 포인터나 포커스 대상의 프레임. 없을 수 있음
     * @param subject menu request target, or null / 메뉴 요청 대상 또는 null
     * @param event cancellable contextmenu event, when present / 취소 가능한 contextmenu 이벤트. 없을 수 있음
     * @param link requested link address, when present / 요청한 링크 주소. 없을 수 있음
     * @param x component x / 컴포넌트 x
     * @param y component y / 컴포넌트 y
     * @param toolbar true for a labelled toolbar menu / 이름 있는 도구 모음 메뉴이면 true */
    private void request(final PageSnapshot snapshot, final FrameContext frame, final Element subject, UiEvent event, final String link,
            final int x, final int y, final boolean toolbar) {
        final int version = generation.incrementAndGet();
        final long navigation = session.getNavigationCount();
        Element menu = null;
        List<LegacyContextMenu.Entry> entries = Collections.emptyList();
        HtmlPageDocument top = snapshot.getDocument() instanceof HtmlPageDocument
                ? (HtmlPageDocument) snapshot.getDocument() : null;
        final HtmlPageDocument owner = subject == null || top == null ? null : top.ownerOf(subject);
        final Document document = owner == null ? null : owner.getDocument();
        final PageSnapshot sourcePage = frame == null ? snapshot : frame.sourceSnapshot();
        // contextmenu 리스너가 연결을 바꿀 수 있으므로 취소 여부를 먼저 확인한 뒤 작성자 메뉴를 찾는다.
        final boolean allowed = toolbar || subject == null || PageInput.fire(snapshot, subject, event);
        if (subject != null && allowed && subject.isConnected()
                && current(snapshot, navigation, version, owner, document)) {
            menu = toolbar ? subject : LegacyContextMenu.assignedMenu(subject);
            // show 리스너의 DOM 변경까지 항목에 반영하며, 기본 동작을 막으면 작성자 항목을 제공하지 않는다.
            if (menu != null && owner != null && owner.dispatchInput(menu, new RelatedEvent("show", false, true, subject))
                    && subject.isConnected() && menu.isConnected() && (!toolbar || LegacyContextMenu.isToolbarPopup(menu))) {
                entries = LegacyContextMenu.snapshot(menu);
            }
        }
        final Element source = menu;
        final List<LegacyContextMenu.Entry> items = entries;
        final PagePresentation presentation = owner == null ? null : owner.getPresentation();
        final String base = document == null ? null : document.getBaseUri();
        SwingUtilities.invokeLater(new Runnable() {
            /** Creates and displays the popup on the EDT. / EDT에서 팝업을 만들고 표시한다. */
            public void run() {
                if (!current(snapshot, navigation, version, owner, document) || frame != null && frame.sourceSnapshot() != sourcePage) {
                    return;
                }
                JPopupMenu authorMenu = null;
                // 항목이 있는 작성자 메뉴를 만들며 이후 Swing의 선택을 문서 큐로 보낸다.
                if (!items.isEmpty()) {
                    authorMenu = new JPopupMenu();
                    populate(authorMenu, items, new CommandSink() {
                        /** Queues the selected command for the page that requested it. / 요청한 페이지에 선택한 명령을 예약한다.
                         * @param command selected command / 선택된 명령 */
                        public void choose(final Element command) {
                            session.submitDocumentTask(new Runnable() {
                                /** Checks that the page and request still own the action. / 페이지와 요청이 여전히 명령을 소유하는지 확인한다. */
                                public void run() {
                                    if (current(snapshot, navigation, version, owner, document)
                                            && (!toolbar || LegacyContextMenu.isToolbarPopup(source) && !LegacyContextMenu.isDisabled(source))) {
                                        activate(snapshot, owner, source, subject, command);
                                    }
                                }
                            });
                        }

                        /** Loads and installs an icon if this popup still owns its request.
                         * 팝업이 여전히 요청을 소유하면 아이콘을 읽어 설치한다.
                         * @param item recipient Swing menu item / 아이콘을 받을 Swing 항목
                         * @param value author icon attribute / 작성자 아이콘 속성 */
                        public void loadIcon(final JMenuItem item, String value) {
                            PageContextMenuIcons.load(presentation, base, value, new PageContextMenuIcons.Receiver() {
                                /** Installs the icon and resizes an already open popup. / 아이콘을 설치하고 이미 열린 팝업의 크기를 맞춘다.
                                 * @param icon ready image / 준비된 이미지 */
                                public void iconReady(Icon icon) {
                                    if (current(snapshot, navigation, version, owner, document)) {
                                        item.setIcon(icon);
                                        if (item.getParent() instanceof JPopupMenu && item.getParent().isVisible()) {
                                            ((JPopupMenu) item.getParent()).pack();
                                        }
                                    }
                                }
                            });
                        }
                    });
                }
                dismiss();
                // 도구 모음에서 연 드롭다운에는 작성자 명령만 둔다.
                JPopupMenu popup = toolbar || host == null ? authorMenu : host.createContextMenu(authorMenu, link, x, y);
                if (!toolbar && allowed && host != null && host.isDefaultContextMenuEnabled() && sourcePage != null) {
                    if (sourcePage.standaloneMedia() != null) {
                        popup = appendDownload(popup, snapshot, navigation, version, frame, sourcePage);
                    } else if (sourceMenuAvailable(sourcePage)) {
                        popup = appendSource(popup, snapshot, navigation, version, frame, sourcePage);
                    }
                }
                // 오프스크린 호스트에서도 항목을 만들 수 있으나 화면에 떠 있을 때만 팝업을 연다.
                if (allowed && popup != null && component.isShowing() && current(snapshot, navigation, version, owner, document)) {
                    displayed = popup;
                    popup.addPopupMenuListener(PageContextMenu.this);
                    popup.show(component, x, y);
                }
            }
        });
    }

    /** Checks whether this document's received text can be viewed from its context menu.
     * 현재 문서의 수신 원문을 컨텍스트 메뉴에서 열 수 있는지 확인한다.
     * @param source candidate document snapshot / 대상 문서 스냅샷
     * @return true if this context gets a source entry / 원문 보기 항목을 넣으면 true */
    private boolean sourceMenuAvailable(PageSnapshot source) {
        if (source.getKind() == PageKind.MEDIA) {
            return false;
        }
        ContentKind kind = ContentClassifier.kindOfMime(source.getMimeType());
        return kind == ContentKind.HTML || kind == ContentKind.XHTML || kind == ContentKind.PLAIN_TEXT || kind == ContentKind.MARKDOWN;
    }

    /** Adds a guarded command for the received source. / 현재 대상에만 실행되는 수신 원문 보기 명령을 추가한다.
     * @param popup existing popup, if any / 기존 팝업. 없을 수 있음
     * @param top current top-level snapshot / 현재 최상위 스냅샷
     * @param navigation expected top-level navigation number / 기대 최상위 이동 번호
     * @param version expected menu request number / 기대 메뉴 요청 번호
     * @param frame frame owning the request, if any / 요청 소유 프레임. 없을 수 있음
     * @param source requested document source / 요청한 문서의 원문
     * @return popup containing a source command / 원문 보기 명령을 담은 팝업 */
    private JPopupMenu appendSource(JPopupMenu popup, final PageSnapshot top, final long navigation, final int version,
            final FrameContext frame, final PageSnapshot source) {
        JPopupMenu menu = beforeDefaultItem(popup);
        JMenuItem item = new JMenuItem("ko".equals(Locale.getDefault().getLanguage()) ? "소스 보기" : "View Source");
        item.setName("view-source");
        item.addActionListener(new ActionListener() {
            /** Opens only the source still associated with the visible menu. / 메뉴의 대상이 그대로일 때만 원문을 연다.
             * @param event Swing selection / Swing 선택 */
            public void actionPerformed(ActionEvent event) {
                if (current(top, navigation, version, null, null) && (frame == null || frame.sourceSnapshot() == source)) {
                    host.showSource(source.getUrl(), source.getMimeType(), source.getContent());
                }
            }
        });
        menu.add(item);
        return menu;
    }

    /** Adds the standalone media download action to the popup.
     * 독립 미디어 문서의 다운로드 명령을 팝업에 추가한다.
     * @param popup existing menu, if any / 기존 팝업. 없을 수 있음
     * @param top active top-level document / 활성 최상위 문서
     * @param navigation expected navigation count / 기대 이동 번호
     * @param version expected menu request number / 기대 메뉴 요청 번호
     * @param frame frame that owns the media, if any / 미디어를 소유한 프레임. 없을 수 있음
     * @param source standalone media snapshot / 독립 미디어 스냅샷
     * @return menu with the download action / 다운로드 명령을 포함한 팝업 */
    private JPopupMenu appendDownload(JPopupMenu popup, final PageSnapshot top, final long navigation, final int version,
            final FrameContext frame, final PageSnapshot source) {
        JPopupMenu menu = beforeDefaultItem(popup);
        final StandaloneMedia media = source.standaloneMedia();
        PageDocument page = source.getDocument();
        final BlobUrlStore.Entry blob = page instanceof HtmlPageDocument ? ((HtmlPageDocument) page).requests.documentMedia : null;
        final PdfPagePresentation pdf = page instanceof HtmlPageDocument ? ((HtmlPageDocument) page).pdf() : null;
        JMenuItem item = new JMenuItem("ko".equals(Locale.getDefault().getLanguage()) ? "다운로드" : "Download");
        item.setName("download-media");
        item.addActionListener(new ActionListener() {
            /** Saves the media if the owning browsing context still shows it. / 소유 문맥이 여전히 미디어를 표시하면 저장한다.
             * @param event Swing selection / Swing 선택 */
            public void actionPerformed(ActionEvent event) {
                if (current(top, navigation, version, null, null) && (frame == null || frame.sourceSnapshot() == source)) {
                    if (pdf != null) {
                        pdf.save();
                    } else {
                        session.downloadMedia(top, media, blob);
                    }
                }
            }
        });
        menu.add(item);
        if (pdf != null) {
            JMenuItem print = new JMenuItem("ko".equals(Locale.getDefault().getLanguage()) ? "인쇄" : "Print");
            print.setName("print-pdf");
            print.addActionListener(new ActionListener() {
                /** Prints the PDF associated with the still-visible context. / 여전히 보이는 문맥의 PDF를 인쇄한다.
                 * @param event Swing selection / Swing 선택 */
                public void actionPerformed(ActionEvent event) {
                    if (current(top, navigation, version, null, null) && (frame == null || frame.sourceSnapshot() == source)) {
                        pdf.print(null, null, true);
                    }
                }
            });
            menu.add(print);
        }
        return menu;
    }

    /** Prepares a menu to append a new group of default actions. / 기본 명령 그룹을 추가할 팝업을 준비한다.
     * @param popup existing menu or null / 기존 팝업 또는 null
     * @return menu with a separator if it already had entries / 기존 항목이 있으면 구분선을 넣은 팝업 */
    private static JPopupMenu beforeDefaultItem(JPopupMenu popup) {
        JPopupMenu menu = popup == null ? new JPopupMenu() : popup;
        if (menu.getComponentCount() != 0) {
            menu.addSeparator();
        }
        return menu;
    }

    /** Tests the current page and its frame without inspecting the tree on the EDT.
     * EDT에서 트리를 읽지 않고 현재 페이지와 그 프레임을 검사한다.
     * @param snapshot expected page / 기대 페이지
     * @param navigation expected navigation count / 기대 이동 번호
     * @param version expected request / 기대 요청 번호
     * @param owner owning document holder, if any / 소유 문서 보관자. 없을 수 있음
     * @param document owning document, if any / 소유 문서. 없을 수 있음
     * @return whether the menu still belongs to the active page / 활성 페이지에 여전히 속하는지 여부 */
    private boolean current(PageSnapshot snapshot, long navigation, int version, HtmlPageDocument owner, Document document) {
        return version == generation.get() && !session.isDisposed() && session.getSnapshot() == snapshot
                && session.getNavigationCount() == navigation && (owner == null || owner.getDocument() == document);
    }

    /** Runs the command and its default before the script task checkpoint. / 명령과 기본 동작을 스크립트 작업 체크포인트 전에 실행한다.
     * @param snapshot active top-level page / 활성 최상위 페이지
     * @param owner command document / 명령 문서
     * @param menu popup element / 팝업 요소
     * @param subject request subject / 요청 대상
     * @param command selected item / 선택한 항목 */
    private void activate(PageSnapshot snapshot, HtmlPageDocument owner, final Element menu, final Element subject, final Element command) {
        // 일반 HTML 명령은 기존 입력 경로에서 폼과 링크의 기본 동작까지 이어서 처리한다.
        if (LegacyContextMenu.isElementCommand(command)) {
            if (LegacyContextMenu.canActivate(menu, subject, command)) {
                input.activateMenuElement(snapshot, command);
            }
            return;
        }
        owner.runInputTask(new Runnable() {
            /** Delivers the click and applies the default within the same task. / 같은 작업에서 클릭을 보내고 기본 동작을 적용한다. */
            public void run() {
                LegacyContextMenu.activate(menu, subject, command);
            }
        });
    }

    /** Receives a Swing command selection. / Swing 명령 선택을 받는다. */
    private interface CommandSink {
        /** Selects the command on behalf of the user. / 사용자가 선택한 명령을 전달한다.
         * @param command chosen element / 선택한 요소 */
        void choose(Element command);

        /** Connects the icon of a displayed command. / 표시할 명령의 아이콘을 연결한다.
         * @param item recipient Swing menu item / 아이콘을 받을 Swing 항목
         * @param value author icon attribute / 작성자 아이콘 속성 */
        void loadIcon(JMenuItem item, String value);
    }

    /** Recursively populates a Swing popup from entries read on the document queue. / 문서 큐에서 읽은 항목으로 Swing 팝업을 재귀 구성한다.
     * @param popup destination popup / 대상 팝업
     * @param entries fixed items / 고정된 항목
     * @param sink recipient of commands / 명령 수신자 */
    private static void populate(JPopupMenu popup, List<LegacyContextMenu.Entry> entries, final CommandSink sink) {
        // 문서 큐에서 정리한 순서대로 항목과 구분선을 추가한다.
        for (final LegacyContextMenu.Entry entry : entries) {
            JMenuItem item;
            switch (entry.getKind()) {
            case SEPARATOR:
                popup.addSeparator();
                continue;
            case SUBMENU:
                JMenu submenu = new JMenu(entry.getLabel());
                populate(submenu.getPopupMenu(), entry.getChildren(), sink);
                popup.add(submenu);
                continue;
            case CHECKBOX:
                item = new JCheckBoxMenuItem(entry.getLabel(), entry.isChecked());
                break;
            case RADIO:
                item = new JRadioButtonMenuItem(entry.getLabel(), entry.isChecked());
                break;
            default:
                item = new JMenuItem(entry.getLabel());
                break;
            }
            item.setEnabled(!entry.isDisabled());
            item.setToolTipText(entry.getTitle());
            Font font = item.getFont();
            if (entry.isDefaultCommand() && font != null) {
                item.setFont(font.deriveFont(font.getStyle() | Font.BOLD));
            }
            item.addActionListener(new java.awt.event.ActionListener() {
                /** Forwards the Swing selection. / Swing 선택을 전달한다.
                 * @param event Swing action / Swing 동작 */
                public void actionPerformed(java.awt.event.ActionEvent event) {
                    sink.choose(entry.getCommand());
                }
            });
            popup.add(item);
            if (entry.getIcon() != null) {
                sink.loadIcon(item, entry.getIcon());
            }
        }
    }

    /** Invalidates pending actions and closes the current popup. / 대기 중인 명령을 무효화하고 현재 팝업을 닫는다. */
    void reset() {
        generation.incrementAndGet();
        if (SwingUtilities.isEventDispatchThread()) {
            dismiss();
        } else {
            SwingUtilities.invokeLater(new Runnable() {
                /** Dismisses a popup before subsequent presentation requests are served. / 이후 표시 요청을 처리하기 전에 팝업을 닫는다. */
                public void run() {
                    dismiss();
                }
            });
        }
    }

    /** Hides the old popup and removes the lifetime listener on the EDT. / EDT에서 이전 팝업을 숨기고 수명 리스너를 제거한다. */
    private void dismiss() {
        if (displayed != null) {
            JPopupMenu popup = displayed;
            forget(popup);
            popup.setVisible(false);
        }
    }

    /** Drops the popup without affecting a new one. / 새로운 팝업에 영향을 주지 않고 기존 팝업 참조를 제거한다.
     * @param source popup that is closing / 닫히는 팝업 */
    private void forget(JPopupMenu source) {
        if (displayed == source) {
            displayed = null;
            source.removePopupMenuListener(this);
        }
    }

    /** Keeps the active popup while it opens. / 팝업이 열리는 동안 활성 참조를 유지한다.
     * @param event Swing popup event / Swing 팝업 이벤트 */
    public void popupMenuWillBecomeVisible(PopupMenuEvent event) {
    }

    /** Releases the popup after a normal Swing dismissal. / Swing이 정상적으로 팝업을 닫으면 참조를 해제한다.
     * @param event Swing popup event / Swing 팝업 이벤트 */
    public void popupMenuWillBecomeInvisible(PopupMenuEvent event) {
        forget((JPopupMenu) event.getSource());
    }

    /** Releases the popup after Swing cancellation. / Swing에서 취소한 팝업의 참조를 해제한다.
     * @param event Swing popup event / Swing 팝업 이벤트 */
    public void popupMenuCanceled(PopupMenuEvent event) {
        forget((JPopupMenu) event.getSource());
    }
}
