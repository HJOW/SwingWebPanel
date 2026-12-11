package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Font;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.RelatedEvent;
import org.duckdns.hjow.swingwebpanel.dom.UiEvent;
import org.duckdns.hjow.swingwebpanel.dom.html.LegacyContextMenu;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;

/** Constructs author context menus on the EDT and executes their commands on the document queue.
 * 작성자 컨텍스트 메뉴를 EDT에서 만들고 명령을 문서 큐에서 실행한다. */
final class PageContextMenu implements PopupMenuListener {

    /** The component that owns the popup. / 팝업을 소유하는 컴포넌트. */
    private final JComponent component;
    /** The page and document queue. / 페이지와 문서 큐. */
    private final BrowserSession session;
    /** The host's optional menu supplier. / 호스트의 선택적 메뉴 제공자. */
    private final PageInput.ContextMenuHost host;
    /** Invalidates earlier presentations and actions. / 앞선 표시와 명령을 무효화하는 번호. */
    private final AtomicInteger generation = new AtomicInteger();
    /** The last popup while visible, accessed on the EDT only. / 표시 중인 마지막 팝업. EDT에서만 접근한다. */
    private JPopupMenu displayed;

    /** Creates the controller once for a component. / 컴포넌트에서 사용하는 제어기를 만든다.
     * @param component owning component / 소유 컴포넌트
     * @param session active page and task queue / 활성 페이지와 작업 큐
     * @param host menu supplier, or null to use only author entries / 메뉴 제공자. 작성자 항목만 쓰면 null */
    PageContextMenu(JComponent component, BrowserSession session, PageInput.ContextMenuHost host) {
        this.component = component;
        this.session = session;
        this.host = host;
    }

    /** Dispatches the DOM events, then forwards a fixed set of entries and a Swing component position to the EDT.
     * DOM 이벤트를 전달한 뒤 고정된 항목과 Swing 컴포넌트 위치를 EDT로 보낸다.
     * @param snapshot the current top-level page / 현재 최상위 페이지
     * @param subject the requested element, if any / 요청 대상 요소. 없을 수 있음
     * @param event user context menu event / 사용자의 컨텍스트 메뉴 이벤트
     * @param x component x / 컴포넌트 x
     * @param y component y / 컴포넌트 y */
    void request(final PageSnapshot snapshot, final Element subject, UiEvent event, final int x, final int y) {
        final int version = generation.incrementAndGet();
        final long navigation = session.getNavigationCount();
        Element menu = null;
        List<LegacyContextMenu.Entry> entries = Collections.emptyList();
        HtmlPageDocument top = snapshot.getDocument() instanceof HtmlPageDocument
                ? (HtmlPageDocument) snapshot.getDocument() : null;
        final HtmlPageDocument owner = subject == null || top == null ? null : top.ownerOf(subject);
        final Document document = owner == null ? null : owner.getDocument();
        // contextmenu 리스너가 연결을 바꿀 수 있으므로 취소 여부를 먼저 확인한 뒤 작성자 메뉴를 찾는다.
        if (subject != null && PageInput.fire(snapshot, subject, event) && subject.isConnected()
                && current(snapshot, navigation, version, owner, document)) {
            menu = LegacyContextMenu.assignedMenu(subject);
            // show 리스너의 DOM 변경까지 항목에 반영하며, 기본 동작을 막으면 작성자 항목을 제공하지 않는다.
            if (menu != null && owner != null && owner.dispatchInput(menu, new RelatedEvent("show", false, true, subject))
                    && subject.isConnected() && menu.isConnected()) {
                entries = LegacyContextMenu.snapshot(menu);
            }
        }
        final Element source = menu;
        final List<LegacyContextMenu.Entry> items = entries;
        SwingUtilities.invokeLater(new Runnable() {
            /** Creates and displays the popup on the EDT. / EDT에서 팝업을 만들고 표시한다. */
            public void run() {
                if (!current(snapshot, navigation, version, owner, document)) {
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
                                    if (current(snapshot, navigation, version, owner, document)) {
                                        activate(owner, source, subject, command);
                                    }
                                }
                            });
                        }
                    });
                }
                dismiss();
                JPopupMenu popup = host == null ? authorMenu : host.createContextMenu(authorMenu, x, y);
                // 오프스크린 호스트에서도 항목을 만들 수 있으나 화면에 떠 있을 때만 팝업을 연다.
                if (popup != null && component.isShowing() && current(snapshot, navigation, version, owner, document)) {
                    displayed = popup;
                    popup.addPopupMenuListener(PageContextMenu.this);
                    popup.show(component, x, y);
                }
            }
        });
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
     * @param owner command document / 명령 문서
     * @param menu popup element / 팝업 요소
     * @param subject request subject / 요청 대상
     * @param command selected item / 선택한 항목 */
    private static void activate(HtmlPageDocument owner, final Element menu, final Element subject, final Element command) {
        PageScripts scripts = owner.scripts();
        if (scripts == null) {
            LegacyContextMenu.activate(menu, subject, command);
        } else {
            scripts.runTask(new Runnable() {
                /** Delivers the click and applies the default within the same task. / 같은 작업에서 클릭을 보내고 기본 동작을 적용한다. */
                public void run() {
                    LegacyContextMenu.activate(menu, subject, command);
                }
            });
        }
    }

    /** Receives a Swing command selection. / Swing 명령 선택을 받는다. */
    private interface CommandSink {
        /** Selects the command on behalf of the user. / 사용자가 선택한 명령을 전달한다.
         * @param command chosen element / 선택한 요소 */
        void choose(Element command);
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
