package org.duckdns.hjow.swingwebpanel.core;

import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.FocusManager;
import org.duckdns.hjow.swingwebpanel.dom.KeyboardEvent;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.dom.html.DetailsSummary;
import org.duckdns.hjow.swingwebpanel.dom.html.DialogState;
import org.duckdns.hjow.swingwebpanel.dom.html.LegacyContextMenu;
import org.duckdns.hjow.swingwebpanel.layout.LayoutBox;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;

/**
 * Keyboard and focus input of the rendered component (plan items P11-01 and P11-02): AWT key events become DOM <code>keydown</code>,
 * <code>keypress</code> and <code>keyup</code> events for the element that has the focus (the body if none has it), a key that is not
 * cancelled does what the browser does (Tab moves the focus along the tab order and leaves the component after the last element, Enter
 * follows a link or presses a button, Space releases a button), and the focus of the component itself is passed on to the document so
 * that its focused element gets <code>focus</code> and <code>blur</code>. The scrolling keys are not consumed: the scroll pane that holds
 * the component handles them.
 * <p>
 * 렌더링 컴포넌트의 키보드와 포커스 입력(계획 P11-01, P11-02): AWT 키 이벤트가 포커스를 가진 요소(없으면 body)의 DOM <code>keydown</code>,
 * <code>keypress</code>, <code>keyup</code> 이벤트가 되고, 취소되지 않은 키는 브라우저가 하는 일을 한다(Tab 은 Tab 순서대로 포커스를 옮기고 마지막 요소
 * 다음에서는 컴포넌트를 떠나며, Enter 는 링크를 따라가거나 단추를 누르고, Space 는 단추를 뗀다). 컴포넌트 자신의 포커스는 문서에 전달되어 포커스를 가진
 * 요소가 <code>focus</code> 와 <code>blur</code> 를 받는다. 스크롤 키는 소비하지 않으며 컴포넌트를 담은 스크롤 창이 처리한다.
 */
public final class PageKeyboard extends KeyAdapter implements FocusListener {

    /**
     * What the DOM events need from one AWT key event, copied on the EDT.
     * <p>
     * 한 AWT 키 이벤트에서 DOM 이벤트가 필요로 하는 값. EDT 에서 복사해 둔다.
     */
    private static final class Key {
        /** The DOM key value (for example "a" or "Enter"). / DOM key 값(예: "a", "Enter"). */
        final String key;
        /** The DOM physical key. / DOM 물리적 키. */
        final String code;
        /** The DOM location. / DOM 위치. */
        final int location;
        /** The legacy key code. / 예전 키 코드. */
        final int keyCode;
        /** The legacy character code (for keypress). / 예전 문자 코드(keypress 용). */
        final int charCode;
        /** The extended modifiers. / 확장 보조 값. */
        final int modifiersEx;
        /** True if the key repeats. / 키가 반복되면 true. */
        final boolean repeat;
        /** True if an input method was composing text when the key arrived (<code>isComposing</code>). / 키가 도착했을 때 입력기가 텍스트를 조합 중이었으면 true(<code>isComposing</code>). */
        final boolean composing;
        /** The clipboard contents read on the EDT for a paste key, else null. / 붙여넣기 키에 대해 EDT 에서 읽은 클립보드 내용. 아니면 null. */
        org.duckdns.hjow.swingwebpanel.dom.ClipboardData clipboard;
        /** Input event type for an editor action to perform after DOM permission. DOM이 허용한 뒤 적용할 편집의 입력 이벤트 타입. */
        String editorEdit;
        /** The Swing selection after an input method committed text. 입력기가 글을 확정한 직후의 Swing 선택. */
        PageFormHost.CaretSnapshot committedSelection;

        /**
         * Copies the values of an AWT event.
         * <p>
         * AWT 이벤트의 값을 복사한다.
         *
         * @param e      the event / 이벤트
         * @param again  true if the key was already down / 키가 이미 눌려 있었으면 true
         * @param composing true if an input method composes text now / 입력기가 지금 텍스트를 조합 중이면 true
         */
        Key(KeyEvent e, boolean again, boolean composing) {
            int vk = e.getKeyCode();
            char ch = e.getKeyChar();
            int loc = KeyNames.location(e.getKeyLocation());
            if (e.getID() == KeyEvent.KEY_TYPED) {
                key = ch == '\r' || ch == '\n' ? "Enter" : String.valueOf(ch);
                code = "";
                keyCode = 0;
                charCode = ch == '\n' ? 13 : ch;
            } else {
                String name = KeyNames.key(vk, ch);
                // Ctrl 과 함께 누른 글자 키는 플랫폼이 제어 문자를 알리거나 문자를 알리지 않는다. 브라우저는 이때도 글자("v")를 key 로 준다(Shift 이면 대문자).
                if ("Unidentified".equals(name) && vk >= KeyEvent.VK_A && vk <= KeyEvent.VK_Z) {
                    name = String.valueOf((char) ((e.getModifiersEx() & KeyEvent.SHIFT_DOWN_MASK) != 0 ? vk : vk - 'A' + 'a'));
                }
                key = name;
                code = KeyNames.code(vk, loc);
                keyCode = KeyNames.legacyKeyCode(vk);
                charCode = 0;
            }
            location = loc;
            modifiersEx = e.getModifiersEx();
            repeat = again;
            this.composing = composing;
        }

        /**
         * Tells whether a modifier is down.
         * <p>
         * 보조 키가 눌려 있는지 알려 준다.
         *
         * @param mask the AWT extended mask / AWT 확장 마스크
         * @return true if down / 눌려 있으면 true
         */
        boolean has(int mask) {
            return (modifiersEx & mask) != 0;
        }

        /** Tests the menu key and the Shift+F10 equivalent. / 메뉴 키와 같은 동작의 Shift+F10을 검사한다.
         * @return whether the key requests a context menu / 컨텍스트 메뉴 요청인지 여부 */
        boolean contextMenu() {
            return !has(KeyEvent.CTRL_DOWN_MASK | KeyEvent.ALT_DOWN_MASK | KeyEvent.META_DOWN_MASK)
                    && ("ContextMenu".equals(key) || ("F10".equals(key) && has(KeyEvent.SHIFT_DOWN_MASK)));
        }

        /** Reads the logical alphanumeric key of the reserved access-key combination.
         * 예약한 접근 키 조합에서 논리 알파벳 또는 숫자 키를 읽는다.
         * @return shortcut character or zero / 단축키 문자 또는 0 */
        char accessKey() {
            int required = KeyEvent.ALT_DOWN_MASK | KeyEvent.SHIFT_DOWN_MASK;
            int conflicting = KeyEvent.CTRL_DOWN_MASK | KeyEvent.META_DOWN_MASK | KeyEvent.ALT_GRAPH_DOWN_MASK;
            if ((modifiersEx & (required | conflicting)) != required) {
                return 0;
            }
            return keyCode >= KeyEvent.VK_A && keyCode <= KeyEvent.VK_Z || keyCode >= KeyEvent.VK_0 && keyCode <= KeyEvent.VK_9
                    ? (char) keyCode : 0;
        }
    }

    /**
     * The Swing component that has the keyboard focus.
     * <p>
     * 키보드 포커스를 가진 Swing 컴포넌트.
     */
    private final JComponent component;

    /**
     * The session that owns the document work.
     * <p>
     * 문서 작업을 소유한 세션.
     */
    private final BrowserSession session;

    /**
     * The view whose rendering tells which elements are displayed.
     * <p>
     * 렌더링으로 어떤 요소가 표시되는지 알려 주는 뷰.
     */
    private final PageView view;

    /**
     * The pointer input, which knows how to follow a link and keeps the element state.
     * <p>
     * 링크를 따라가는 법을 알고 요소 상태를 유지하는 포인터 입력.
     */
    private final PageInput input;

    /**
     * The key codes that are down, to recognize repeats; used on the EDT only.
     * <p>
     * 반복을 알아보기 위한 눌려 있는 키 코드. EDT 에서만 쓴다.
     */
    private final Set<Integer> down = new HashSet<Integer>();

    /**
     * True while the keydown of the key that is being typed was cancelled, so that the typed character gives no keypress and no input;
     * used on the document queue only.
     * <p>
     * 입력 중인 키의 keydown 이 취소되었으면 true. 입력한 글자는 keypress 도 입력도 만들지 않는다. 문서 큐에서만 쓴다.
     */
    private boolean typedSuppressed;

    /** The special control with an accepted Space keydown, owned by the document queue. / 취소되지 않은 Space keydown의 특수 컨트롤. 문서 큐에서만 사용한다. */
    private WeakReference<Element> spaceActivation;

    /**
     * Changes the page zoom for the zoom keys, or null.
     * <p>
     * 확대 키로 페이지 확대를 바꾸는 쪽. 없으면 null.
     */
    private volatile ZoomControl zoomControl;

    /**
     * True after disposal.
     * <p>
     * 폐기 뒤에는 true.
     */
    private volatile boolean disposed;

    /**
     * True while an input method composes text (<code>isComposing</code> of the key events that arrive meanwhile); the composition handler keeps it.
     * <p>
     * 입력기가 텍스트를 조합하는 동안 true(그동안 도착하는 키 이벤트의 <code>isComposing</code>). 조합 처리기가 갱신한다.
     */
    private volatile boolean composing;

    /** The editor whose input method just committed, tracked on the EDT. EDT에서 추적하는 입력기가 방금 확정한 편집기. */
    private WeakReference<JTextComponent> committedEditor;

    /**
     * Tells the keyboard whether an input method composes text now, so that the key events that reach the page meanwhile say <code>isComposing</code>.
     * <p>
     * 입력기가 지금 텍스트를 조합하는지 키보드에 알려, 그동안 페이지에 닿는 키 이벤트가 <code>isComposing</code> 을 알리게 한다.
     *
     * @param value true while composing / 조합 중이면 true
     */
    void setComposing(boolean value) {
        setComposing(value, null);
    }

    /** Records composition and identifies a Swing editor that just finished it. / 조합 상태와 조합을 방금 마친 Swing 편집기를 기록한다.
     * @param value true while composing / 조합 중이면 true
     * @param editor the Swing editor, or null for a page editing host / Swing 편집기. 페이지 편집 호스트이면 null */
    void setComposing(boolean value, JTextComponent editor) {
        committedEditor = composing && !value && editor != null ? new WeakReference<JTextComponent>(editor) : null;
        composing = value;
    }

    /** Takes the first edited selection that follows a native composition. / 네이티브 조합에 이은 첫 편집의 선택 영역을 읽는다.
     * @param key the DOM key record / DOM 키 기록
     * @param event the AWT key event / AWT 키 이벤트 */
    private void captureCommittedSelection(Key key, KeyEvent event) {
        if (key.editorEdit == null || committedEditor == null) {
            return;
        }
        JTextComponent editor = committedEditor.get();
        committedEditor = null;
        if (editor == event.getSource()) {
            key.committedSelection = new PageFormHost.CaretSnapshot(editor.getText(), editor.getSelectionStart(), editor.getSelectionEnd());
        }
    }

    /**
     * Creates the controller and turns off the focus traversal keys of the component, so that the Tab key reaches the page.
     * <p>
     * 제어기를 만들고 Tab 키가 페이지에 닿도록 컴포넌트의 포커스 이동 키를 끈다.
     *
     * @param component the component / 컴포넌트
     * @param session   the session / 세션
     * @param view      the view / 뷰
     * @param input     the pointer input / 포인터 입력
     */
    public PageKeyboard(JComponent component, BrowserSession session, PageView view, PageInput input) {
        this.component = component;
        this.session = session;
        this.view = view;
        this.input = input;
        component.setFocusTraversalKeysEnabled(false);
    }

    /**
     * Sends <code>keydown</code> and runs the default action of the key if no listener cancelled the event.
     * <p>
     * <code>keydown</code> 을 보내고 리스너가 이벤트를 취소하지 않았으면 키의 기본 동작을 한다.
     *
     * @param event the AWT event / AWT 이벤트
     */
    public void keyPressed(KeyEvent event) {
        // 끌어다 놓기가 도는 동안 키 입력은 막는다. Esc 만 끌기를 취소한다.
        PageDragDrop dnd = input.getDragDrop();
        if (dnd.isActive()) {
            if (event.getKeyCode() == KeyEvent.VK_ESCAPE) {
                dnd.cancel();
            }
            event.consume();
            return;
        }
        boolean again = !down.add(Integer.valueOf(event.getKeyCode()));
        Key key = new Key(event, again, composing);
        // 전체 화면의 Esc 는 닫기 요청이다: 페이지에 keydown 을 보내지 않고 전체 화면을 끝낸다(HTML 표준의 close request).
        if (event.getKeyCode() == KeyEvent.VK_ESCAPE && !key.composing
                && !key.has(KeyEvent.CTRL_DOWN_MASK | KeyEvent.ALT_DOWN_MASK | KeyEvent.META_DOWN_MASK) && session.isFullscreen()) {
            session.exitFullscreen();
            event.consume();
            return;
        }
        // Esc 는 전체 화면이 없을 때 포인터 잠금의 닫기 요청이다.
        if (event.getKeyCode() == KeyEvent.VK_ESCAPE && !key.composing
                && !key.has(KeyEvent.CTRL_DOWN_MASK | KeyEvent.ALT_DOWN_MASK | KeyEvent.META_DOWN_MASK) && session.isPointerLocked()) {
            session.exitPointerLock();
            event.consume();
            return;
        }
        if (event.getSource() instanceof javax.swing.text.JTextComponent && !key.composing
                && !key.has(KeyEvent.CTRL_DOWN_MASK | KeyEvent.ALT_DOWN_MASK | KeyEvent.META_DOWN_MASK)) {
            // 삭제는 keydown 뒤, 텍스트 영역 줄바꿈은 keypress 뒤에 처리한다.
            if (event.getKeyCode() == KeyEvent.VK_BACK_SPACE || event.getKeyCode() == KeyEvent.VK_DELETE && !event.isShiftDown()) {
                key.editorEdit = event.getKeyCode() == KeyEvent.VK_BACK_SPACE ? "deleteContentBackward" : "deleteContentForward";
                event.consume();
            } else if (event.getKeyCode() == KeyEvent.VK_ENTER && event.getSource() instanceof javax.swing.JTextArea) {
                event.consume();
            }
        }
        // 컴포넌트가 스스로 명령으로 처리하는 키는 소비해, 호스트의 메뉴 단축키 같은 창 범위의 키 바인딩이 같은 일을 한 번 더 하지 않게 한다.
        if (key.contextMenu() || key.accessKey() != 0 || zoomKey(event)
                || (!(event.getSource() instanceof javax.swing.text.JTextComponent) && isCommandKey(event, input.getSelection().isEditableFocus()))) {
            event.consume();
        }
        // 붙여넣기 키이면 클립보드를 이벤트 디스패치 스레드에서 읽어 둔다(페이지가 편집 가능한 곳이면 문서 큐에서 붙여넣는다).
        if (isPasteKey(event)) {
            key.clipboard = input.getEditing().readClipboard();
        }
        // 편집 호스트에 포커스가 있으면 캐럿 키를 스크롤 창의 키 바인딩이 처리하지 않게 소비한다(캐럿만 움직인다).
        if (input.getSelection().isEditableFocus() && PageEditing.isCaretKey(key.key)) {
            event.consume();
        }
        captureCommittedSelection(key, event);
        send("keydown", key, true);
    }

    /**
     * Tells whether the page itself handles a key as a command, so that the key must not also run a key binding of the host window: the
     * copy keys (Ctrl+C, Ctrl+Insert), select all (Ctrl+A) and the paste keys everywhere, and in an editable place also cut (Ctrl+X,
     * Shift+Delete), the format keys (Ctrl+B, Ctrl+I, Ctrl+U) and undo and redo (Ctrl+Z, Ctrl+Y).
     * <p>
     * 페이지가 키를 스스로 명령으로 처리하는지, 그래서 그 키가 호스트 창의 키 바인딩까지 실행하면 안 되는지 알려 준다: 어디서나 복사 키(Ctrl+C, Ctrl+Insert), 모두
     * 선택(Ctrl+A), 붙여넣기 키이고, 편집 가능한 곳에서는 잘라내기(Ctrl+X, Shift+Delete), 서식 키(Ctrl+B, Ctrl+I, Ctrl+U), 되돌리기와 다시 하기(Ctrl+Z, Ctrl+Y)도
     * 해당한다.
     *
     * @param event    the AWT event / AWT 이벤트
     * @param editable true if the keyboard focus is in an editable place / 키보드 포커스가 편집 가능한 곳에 있으면 true
     * @return true for such a key / 그런 키이면 true
     */
    static boolean isCommandKey(KeyEvent event, boolean editable) {
        int code = event.getKeyCode();
        if (event.isAltDown() || event.isMetaDown()) {
            return false;
        }
        if (isPasteKey(event)) {
            return true;
        }
        boolean ctrl = event.isControlDown();
        if (ctrl && (code == KeyEvent.VK_C || code == KeyEvent.VK_A || code == KeyEvent.VK_INSERT) && !event.isShiftDown()) {
            return true;
        }
        if (!editable) {
            return false;
        }
        // 편집 가능한 곳의 편집 단축키: 잘라내기, 서식, 되돌리기와 다시 하기.
        if (code == KeyEvent.VK_DELETE && event.isShiftDown() && !ctrl) {
            return true;
        }
        return ctrl && (code == KeyEvent.VK_X || code == KeyEvent.VK_B || code == KeyEvent.VK_I || code == KeyEvent.VK_U || code == KeyEvent.VK_Z
                || code == KeyEvent.VK_Y);
    }

    /**
     * Tells whether a key event is the paste key: Ctrl+V or Shift+Insert.
     * <p>
     * 키 이벤트가 붙여넣기 키인지 알려 준다: Ctrl+V 또는 Shift+Insert.
     *
     * @param event the AWT event / AWT 이벤트
     * @return true for a paste key / 붙여넣기 키이면 true
     */
    private static boolean isPasteKey(KeyEvent event) {
        int code = event.getKeyCode();
        boolean ctrlV = code == KeyEvent.VK_V && event.isControlDown() && !event.isAltDown() && !event.isShiftDown();
        boolean shiftInsert = code == KeyEvent.VK_INSERT && event.isShiftDown() && !event.isControlDown() && !event.isAltDown();
        return ctrlV || shiftInsert;
    }

    /**
     * Sets the object that changes the page zoom for Ctrl+plus, Ctrl+minus and Ctrl+0 (null: these keys do nothing special).
     * <p>
     * Ctrl+플러스, Ctrl+마이너스, Ctrl+0 이 페이지 확대를 바꾸는 데 쓰는 객체를 정한다(null 이면 이 키들은 특별한 일을 하지 않는다).
     *
     * @param control the zoom control or null / 확대 제어. 없으면 null
     */
    public void setZoomControl(ZoomControl control) {
        this.zoomControl = control;
    }

    /**
     * Changes the page zoom for the zoom keys: Ctrl with plus (or equals) zooms in one step, Ctrl with minus zooms out, Ctrl with 0 restores
     * 100 percent. The key is also sent to the page as <code>keydown</code>, as for every key.
     * <p>
     * 확대 키로 페이지 확대를 바꾼다: Ctrl 과 플러스(또는 등호)는 한 단계 확대, Ctrl 과 마이너스는 축소, Ctrl 과 0 은 100 % 로 되돌린다. 다른 모든 키처럼
     * 이 키도 <code>keydown</code> 으로 페이지에 보낸다.
     *
     * @param event the AWT event / AWT 이벤트
     * @return true if the key was a zoom key and changed the zoom / 확대 키여서 확대를 바꿨으면 true
     */
    private boolean zoomKey(KeyEvent event) {
        ZoomControl zoomer = zoomControl;
        if (zoomer == null || !event.isControlDown() || event.isAltDown()) {
            return false;
        }
        int code = event.getKeyCode();
        // 플러스(등호 포함), 마이너스, 0 키를 구분해 한 단계 확대, 축소, 원래 크기로 바꾼다.
        if (code == KeyEvent.VK_PLUS || code == KeyEvent.VK_ADD || code == KeyEvent.VK_EQUALS) {
            zoomer.setZoom(PageZoom.stepUp(zoomer.getZoom()));
        } else if (code == KeyEvent.VK_MINUS || code == KeyEvent.VK_SUBTRACT) {
            zoomer.setZoom(PageZoom.stepDown(zoomer.getZoom()));
        } else if (code == KeyEvent.VK_0 || code == KeyEvent.VK_NUMPAD0) {
            zoomer.setZoom(PageZoom.DEFAULT);
        } else {
            return false;
        }
        return true;
    }

    /**
     * Sends <code>keypress</code> for a key that produces a character.
     * <p>
     * 글자를 만드는 키에는 <code>keypress</code> 를 보낸다.
     *
     * @param event the AWT event / AWT 이벤트
     */
    public void keyTyped(KeyEvent event) {
        if (input.getDragDrop().isActive()) {
            return;
        }
        char ch = event.getKeyChar();
        // 제어 문자(Enter 와 탭 제외)는 글자가 아니므로 keypress 를 보내지 않는다. Ctrl 이나 Alt 조합도 글자가 아니다(Ctrl 과 Alt 가 함께이면 AltGr 로 만든 글자이다).
        boolean altGr = event.isControlDown() && event.isAltDown();
        if (ch == KeyEvent.CHAR_UNDEFINED || (ch < 32 && ch != '\r' && ch != '\n') || ch == 127 || ((event.isControlDown() || event.isAltDown()) && !altGr)) {
            return;
        }
        Key key = new Key(event, false, composing);
        // 일반 문자는 Swing의 즉시 삽입 대신 문서 큐에서 keydown과 keypress의 허용 여부를 먼저 확인한다.
        if (event.getSource() instanceof javax.swing.text.JTextComponent && !key.composing && !event.isMetaDown()) {
            if (!Character.isISOControl(ch)) {
                key.editorEdit = "insertText";
                event.consume();
            } else if ((ch == '\r' || ch == '\n') && event.getSource() instanceof javax.swing.JTextArea && !event.isControlDown() && !event.isAltDown()) {
                key.editorEdit = "insertLineBreak";
                event.consume();
            }
        }
        captureCommittedSelection(key, event);
        send("keypress", key, true);
    }

    /**
     * Sends <code>keyup</code> and runs the default action that a key has when it is released (Space on a button).
     * <p>
     * <code>keyup</code> 을 보내고 키를 뗄 때 하는 기본 동작(단추의 Space)을 한다.
     *
     * @param event the AWT event / AWT 이벤트
     */
    public void keyReleased(KeyEvent event) {
        down.remove(Integer.valueOf(event.getKeyCode()));
        send("keyup", new Key(event, false, composing), true);
    }

    /**
     * Tells the document that the component gained the keyboard focus: the focused element gets <code>focus</code>.
     * <p>
     * 컴포넌트가 키보드 포커스를 얻었음을 문서에 알린다. 포커스를 가진 요소가 <code>focus</code> 를 받는다.
     *
     * @param event the AWT event / AWT 이벤트
     */
    public void focusGained(FocusEvent event) {
        // 페이지와 그 위의 편집기 사이에서 포커스가 옮겨 가는 것은 창 포커스의 변화가 아니다.
        if (insidePage(event.getOppositeComponent())) {
            return;
        }
        windowFocus(true);
    }

    /**
     * Tells the document that the component lost the keyboard focus: the focused element gets <code>blur</code> and keeps being the
     * focused element.
     * <p>
     * 컴포넌트가 키보드 포커스를 잃었음을 문서에 알린다. 포커스를 가진 요소가 <code>blur</code> 를 받고 계속 포커스를 가진 요소로 남는다.
     *
     * @param event the AWT event / AWT 이벤트
     */
    public void focusLost(FocusEvent event) {
        // 포커스가 페이지의 편집기로 옮겨 가는 것은 창 포커스를 잃는 것이 아니다.
        if (insidePage(event.getOppositeComponent())) {
            return;
        }
        down.clear();
        // 끌기 중에 창이 포커스를 잃으면(다른 창으로 전환) 끌기는 취소된다.
        input.getDragDrop().cancel();
        windowFocus(false);
    }

    /**
     * Tells whether a component is the page component or one of its children (an editor of a form control).
     * <p>
     * 컴포넌트가 페이지 컴포넌트이거나 그 자식(폼 컨트롤의 편집기)인지 알려 준다.
     *
     * @param c the component, may be null / 컴포넌트. null 가능
     * @return true if it belongs to the page / 페이지에 속하면 true
     */
    private boolean insidePage(java.awt.Component c) {
        return c != null && (c == component || SwingUtilities.isDescendingFrom(c, component));
    }

    /**
     * Permanently stops the keyboard input.
     * <p>
     * 키보드 입력을 영구히 멈춘다.
     */
    public void dispose() {
        disposed = true;
    }

    /**
     * Queues the focus change of the component for the document.
     * <p>
     * 컴포넌트의 포커스 변화를 문서에 전달하도록 예약한다.
     *
     * @param gained true if the component gained the focus / 포커스를 얻었으면 true
     */
    private void windowFocus(final boolean gained) {
        if (disposed) {
            return;
        }
        final PageSnapshot snapshot = session.getSnapshot();
        session.submitDocumentTask(new Runnable() {
            /** Sends the events on the document queue. / 문서 큐에서 이벤트를 보낸다. */
            public void run() {
                if (!gained) {
                    spaceActivation = null;
                }
                Document doc = topDocument(snapshot);
                if (doc == null) {
                    return;
                }
                doc.setWindowFocused(gained);
                // window 의 focus 는 요소의 focus 보다 먼저, window 의 blur 는 요소의 blur 보다 나중에 간다(HTML 의 포커스 갱신 순서: 가장 바깥의 window 가 가장 먼저 얻고 가장 나중에 잃는다).
                HtmlPageDocument top = snapshot.getDocument() instanceof HtmlPageDocument ? (HtmlPageDocument) snapshot.getDocument() : null;
                if (gained && top != null) {
                    top.windowFocus(true);
                }
                FocusManager.windowFocusChanged(doc, gained);
                if (!gained && top != null) {
                    top.windowFocus(false);
                }
                // 키보드 포커스를 가진 프레임의 문서도 창 포커스를 함께 얻고 잃는다.
                Document inFrame = document(snapshot);
                if (inFrame != null && inFrame != doc) {
                    inFrame.setWindowFocused(gained);
                    FocusManager.windowFocusChanged(inFrame, gained);
                }
                input.focusChanged(snapshot);
            }
        });
    }

    /**
     * Returns the DOM document of a page that is still the current one, or null.
     * <p>
     * 아직 현재인 페이지의 DOM 문서를 반환한다. 아니면 null.
     *
     * @param snapshot the page / 페이지
     * @return the document or null / 문서. 없으면 null
     */
    private Document document(PageSnapshot snapshot) {
        if (disposed || session.isDisposed() || session.getSnapshot() != snapshot || !(snapshot.getDocument() instanceof HtmlPageDocument)) {
            return null;
        }
        HtmlPageDocument top = (HtmlPageDocument) snapshot.getDocument();
        FrameSet roots = top.frames();
        FrameContext focused = roots == null ? null : roots.focusedFrame();
        Document blockedAt = null;
        // 포커스를 가진 프레임의 조상 문서가 모달로 그 프레임을 가리면 해당 조상 문서가 키를 받는다.
        for (FrameContext frame = focused; frame != null; frame = frame.owner.owner) {
            if (DialogState.blocks(frame.element)) {
                blockedAt = frame.element.getOwnerDocument();
            }
        }
        if (blockedAt != null) {
            return blockedAt;
        }
        HtmlPageDocument focusedPage = focused == null ? null : focused.page();
        // 프레임 안을 클릭한 뒤에는 키보드 입력을 그 프레임의 문서가 받는다.
        return focusedPage != null && focusedPage.getDocument() != null ? focusedPage.getDocument() : top.getDocument();
    }

    /**
     * Returns the DOM document of the top-level page, whatever frame has the keyboard focus.
     * <p>
     * 어느 프레임이 키보드 포커스를 가졌든 최상위 페이지의 DOM 문서를 반환한다.
     *
     * @param snapshot the page / 페이지
     * @return the document or null / 문서. 없으면 null
     */
    private Document topDocument(PageSnapshot snapshot) {
        if (disposed || session.isDisposed() || session.getSnapshot() != snapshot || !(snapshot.getDocument() instanceof HtmlPageDocument)) {
            return null;
        }
        return ((HtmlPageDocument) snapshot.getDocument()).getDocument();
    }

    /**
     * Returns the element that has the keyboard focus in a document, else the body (the document element if there is no body), or null.
     * <p>
     * 문서에서 키보드 포커스를 가진 요소를 반환한다. 없으면 body(body 가 없으면 문서 요소). 그것도 없으면 null.
     *
     * @param doc the document / 문서
     * @return the element or null / 요소. 없으면 null
     */
    private static Element focusedOrBody(Document doc) {
        Element target = FocusManager.getFocused(doc);
        Element modal = doc.getBlockingDialog();
        if (modal != null && !modal.contains(target)) {
            return modal;
        }
        if (target == null) {
            // 포커스를 가진 요소가 없으면 키 이벤트는 body(없으면 문서 요소)로 간다.
            target = PageInput.bodyOrRoot(doc);
        }
        return target;
    }

    /**
     * What to do for the element that has the keyboard focus (see {@link #queueForFocused}).
     * <p>
     * 키보드 포커스를 가진 요소에 대해 할 일({@link #queueForFocused} 참조).
     */
    interface FocusedTask {
        /**
         * Runs on the document queue.
         * <p>
         * 문서 큐에서 실행된다.
         *
         * @param snapshot the page / 페이지
         * @param doc      the document that has the keyboard focus (a frame's, if a frame has it) / 키보드 포커스를 가진 문서(프레임이 가졌으면 그 프레임의 것)
         * @param target   the focused element, else the body / 포커스를 가진 요소. 없으면 body
         */
        void run(PageSnapshot snapshot, Document doc, Element target);
    }

    /**
     * Queues a task on the document queue for the element that has the keyboard focus, if the page is still the current one when it runs
     * (the input method uses this for the text that it composes).
     * <p>
     * 키보드 포커스를 가진 요소에 대한 일을 문서 큐에 예약한다. 실행할 때 페이지가 아직 현재일 때만 실행한다(입력기가 조합하는 텍스트에 쓴다).
     *
     * @param snapshot the page when the input happened / 입력이 일어난 때의 페이지
     * @param task     the task / 할 일
     */
    void queueForFocused(final PageSnapshot snapshot, final FocusedTask task) {
        if (disposed) {
            return;
        }
        session.submitDocumentTask(new Runnable() {
            /** Finds the focused element and runs the task on the document queue. / 문서 큐에서 포커스를 가진 요소를 찾아 일을 실행한다. */
            public void run() {
                Document doc = document(snapshot);
                Element target = doc == null ? null : focusedOrBody(doc);
                if (target != null) {
                    task.run(snapshot, doc, target);
                }
            }
        });
    }

    /** The edit command that copies the selection. / 선택을 복사하는 편집 명령. */
    public static final String COMMAND_COPY = "copy";

    /** The edit command that cuts the selection of an editable place. / 편집 가능한 곳의 선택을 잘라내는 편집 명령. */
    public static final String COMMAND_CUT = "cut";

    /** The edit command that pastes the clipboard into an editable place. / 편집 가능한 곳에 클립보드를 붙여넣는 편집 명령. */
    public static final String COMMAND_PASTE = "paste";

    /** The edit command that selects everything. / 모두 선택하는 편집 명령. */
    public static final String COMMAND_SELECT_ALL = "selectAll";

    /**
     * Runs an edit command of the host (a menu item, a tool bar button) on the page, as the matching key does, but without sending key
     * events to the page: the clipboard events (<code>copy</code>, <code>cut</code>, <code>paste</code>) are still sent. Call it on the
     * event dispatch thread (the clipboard is read there for a paste); the command itself runs on the document queue for the element
     * that has the keyboard focus. Text controls of forms have an editor of their own and are not handled here.
     * <p>
     * 호스트의 편집 명령(메뉴 항목, 도구 모음 단추)을 해당 키와 같게 페이지에서 실행하되 페이지에 키 이벤트는 보내지 않는다. 클립보드 이벤트(<code>copy</code>,
     * <code>cut</code>, <code>paste</code>)는 그대로 보낸다. 이벤트 디스패치 스레드에서 부른다(붙여넣기의 클립보드를 거기서 읽는다). 명령 자체는 문서 큐에서 키보드
     * 포커스를 가진 요소에 대해 실행한다. 폼의 텍스트 컨트롤은 자기 편집기가 있어 여기서 다루지 않는다.
     *
     * @param command one of the <code>COMMAND_</code> constants / <code>COMMAND_</code> 상수 가운데 하나
     */
    public void editCommand(final String command) {
        if (disposed) {
            return;
        }
        final org.duckdns.hjow.swingwebpanel.dom.ClipboardData clipboard = COMMAND_PASTE.equals(command) ? input.getEditing().readClipboard() : null;
        queueForFocused(session.getSnapshot(), new FocusedTask() {
            /** Runs the command for the focused element. / 포커스를 가진 요소에 명령을 실행한다. */
            public void run(PageSnapshot snapshot, Document doc, Element target) {
                if (session.getSnapshot() != snapshot) {
                    return;
                }
                PageEditing editing = input.getEditing();
                boolean control = isFormControl(target) || PageFormHost.isTextControl(target);
                // 명령마다 해당 키의 기본 동작과 같은 일을 한다. 편집 호스트 안이면 편집이 처리한다.
                if (COMMAND_COPY.equals(command)) {
                    input.getSelection().copy(snapshot);
                } else if (COMMAND_PASTE.equals(command)) {
                    if (!control) {
                        editing.paste(snapshot, doc, target, clipboard);
                    }
                } else if (COMMAND_CUT.equals(command)) {
                    if (!control) {
                        editing.keyDown(snapshot, doc, target, "x", 'X', true, false, false, false);
                    }
                } else if (COMMAND_SELECT_ALL.equals(command)) {
                    if (control || !editing.keyDown(snapshot, doc, target, "a", 'A', true, false, false, false)) {
                        input.getSelection().selectAll(snapshot);
                    }
                }
            }
        });
    }

    /**
     * Queues one DOM keyboard event for the focused element.
     * <p>
     * 포커스를 가진 요소에 DOM 키보드 이벤트 하나를 예약한다.
     *
     * @param type      the event type / 이벤트 종류
     * @param key       the key / 키
     * @param defaultOk true if the default action of the key may follow / 키의 기본 동작이 뒤따를 수 있으면 true
     */
    private void send(final String type, final Key key, final boolean defaultOk) {
        if (disposed) {
            return;
        }
        final PageSnapshot snapshot = session.getSnapshot();
        session.submitDocumentTask(new Runnable() {
            /** Dispatches the event and the default action on the document queue. / 문서 큐에서 이벤트와 기본 동작을 전달한다. */
            public void run() {
                Document doc = document(snapshot);
                Element target = doc == null ? null : focusedOrBody(doc);
                if (target == null) {
                    // 빈 페이지에는 기본 호스트 메뉴만 있다.
                    if ("keydown".equals(type) && defaultOk && key.contextMenu() && !key.repeat && !key.composing) {
                        input.requestEmptyContextMenu(snapshot, 0, 0);
                    }
                    return;
                }
                // keydown 을 취소했으면 그 키가 만드는 글자(keypress 와 입력)도 없다.
                if ("keypress".equals(type) && typedSuppressed) {
                    return;
                }
                KeyboardEvent event = new KeyboardEvent(type, true, true);
                event.setComposed(true);
                event.setKey(key.key, key.code, key.location, key.keyCode, key.charCode);
                event.setStates(key.repeat, key.composing);
                event.setModifiers(key.has(KeyEvent.CTRL_DOWN_MASK), key.has(KeyEvent.SHIFT_DOWN_MASK), key.has(KeyEvent.ALT_DOWN_MASK),
                        key.has(KeyEvent.META_DOWN_MASK));
                boolean allowed = PageInput.fire(snapshot, target, event, key.clipboard != null);
                boolean space = " ".equals(key.key);
                if ("keydown".equals(type)) {
                    typedSuppressed = !allowed;
                    // 새 스페이스 입력이 취소되거나 대상이 달라져도 앞의 컨트롤 누름을 이어 쓰지 않는다.
                    if (space && !key.repeat) {
                        spaceActivation = null;
                    }
                } else if ("keyup".equals(type)) {
                    typedSuppressed = false;
                }
                try {
                    if (allowed && defaultOk && session.getSnapshot() == snapshot) {
                        defaultAction(snapshot, doc, target, type, key);
                    }
                } finally {
                    if (space && "keyup".equals(type)) {
                        spaceActivation = null;
                    }
                }
            }
        });
    }

    /**
     * Does what the browser does for a key that no listener cancelled.
     * <p>
     * 어떤 리스너도 취소하지 않은 키에 브라우저가 하는 일을 한다.
     *
     * @param snapshot the page / 페이지
     * @param doc      the document / 문서
     * @param target   the element that the event went to / 이벤트를 받은 요소
     * @param type     <code>keydown</code> or <code>keyup</code> / <code>keydown</code> 또는 <code>keyup</code>
     * @param key      the key / 키
     */
    private void defaultAction(PageSnapshot snapshot, Document doc, Element target, String type, Key key) {
        if (key.editorEdit != null) {
            PageFormHost.editWithKey(target, key.editorEdit, key.key, key.committedSelection);
            return;
        }
        boolean plain = !key.has(KeyEvent.CTRL_DOWN_MASK) && !key.has(KeyEvent.ALT_DOWN_MASK) && !key.has(KeyEvent.META_DOWN_MASK);
        Object page = snapshot.getDocument();
        char access = key.accessKey();
        if ("keydown".equals(type) && access != 0) {
            // 반복이나 IME 조합 없이 허용된 키에서만 현재 문서의 단축키를 실행한다.
            if (!key.repeat && !key.composing) {
                activateAccessKey(snapshot, doc, access);
            }
            return;
        }
        // 메뉴 열기는 취소되지 않은 첫 키 누름에서만 실행한다.
        if ("keydown".equals(type) && key.contextMenu()) {
            if (!key.repeat && !key.composing && target.isConnected()) {
                input.requestKeyboardContextMenu(snapshot, target, key.has(KeyEvent.SHIFT_DOWN_MASK));
            }
            return;
        }
        // 취소되지 않은 첫 Escape 누름을 현재 문서의 열린 대화상자에 닫기 요청으로 전달한다.
        if ("keydown".equals(type) && "Escape".equals(key.key) && plain && !key.repeat && !key.composing
                && input.requestDialogClose(snapshot, doc, false)) {
            typedSuppressed = true;
            return;
        }
        // 포커스한 미디어 컨트롤에는 편집 호스트보다 먼저 취소되지 않은 전용 키를 전달한다.
        if ("keydown".equals(type) && (target.hasAudioControls() || target.hasVideoControls()) && plain && !key.has(KeyEvent.SHIFT_DOWN_MASK)
                && !key.composing && FocusManager.getFocused(doc) == target
                && input.controlMediaKey(snapshot, target, key.key, key.repeat)) {
            typedSuppressed = true;
            return;
        }
        // 편집 호스트 안의 키(글자 입력, 지우기, 캐럿 이동, 편집 단축키)와 붙여넣기는 편집이 처리한다. 폼 컨트롤은 자기 편집기가 있다.
        if (!isFormControl(target) && !PageFormHost.isTextControl(target)) {
            PageEditing editing = input.getEditing();
            boolean ctrl = key.has(KeyEvent.CTRL_DOWN_MASK);
            boolean shift = key.has(KeyEvent.SHIFT_DOWN_MASK);
            if ("keypress".equals(type)) {
                if (editing.keyPress(snapshot, doc, target, key.key, shift)) {
                    return;
                }
            } else if ("keydown".equals(type)) {
                if (key.clipboard != null) {
                    editing.paste(snapshot, doc, target, key.clipboard);
                    return;
                }
                if (editing.keyDown(snapshot, doc, target, key.key, key.keyCode, ctrl, shift, key.has(KeyEvent.ALT_DOWN_MASK), key.has(KeyEvent.META_DOWN_MASK))) {
                    return;
                }
            }
        }
        // 첫 요약과 작성자 도구 모음 명령은 Enter를 누를 때, Space는 같은 요소에서 뗄 때 클릭한다.
        if (plain && !key.composing && FocusManager.getFocused(doc) == target
                && (DetailsSummary.isTrigger(target) || LegacyContextMenu.isToolbarCommand(target) || LegacyContextMenu.isToolbarPopup(target)
                        || LegacyContextMenu.isToolbarChoice(target))) {
            if ("keydown".equals(type) && "Enter".equals(key.key)) {
                typedSuppressed = true;
                if (!key.repeat) {
                    input.clickElement(snapshot, target);
                }
                return;
            }
            if (" ".equals(key.key)) {
                if ("keydown".equals(type)) {
                    typedSuppressed = true;
                    if (!key.repeat) {
                        spaceActivation = new WeakReference<Element>(target);
                    }
                } else if ("keyup".equals(type) && spaceActivation != null && spaceActivation.get() == target) {
                    input.clickElement(snapshot, target);
                }
                return;
            }
        }
        if ("keydown".equals(type) && "Tab".equals(key.key) && plain) {
            moveFocus(snapshot, doc, !key.has(KeyEvent.SHIFT_DOWN_MASK));
        } else if ("keydown".equals(type) && "Enter".equals(key.key) && plain && (isLink(target) || isButton(target))) {
            input.clickElement(snapshot, target);
        } else if ("keydown".equals(type) && "Enter".equals(key.key) && plain && PageFormHost.isTextControl(target)) {
            // 텍스트 필드에서 Enter 는 값을 확정하고 폼을 제출한다(암묵적 제출).
            PageFormHost.enterPressed(target);
        } else if ("keyup".equals(type) && " ".equals(key.key) && plain && isToggle(target)) {
            // 스페이스 키는 체크박스와 라디오 단추를 누른다.
            input.clickElement(snapshot, target);
        } else if ("keyup".equals(type) && " ".equals(key.key) && plain && isButton(target)) {
            input.clickElement(snapshot, target);
        } else if ("keydown".equals(type) && key.has(KeyEvent.CTRL_DOWN_MASK) && !key.has(KeyEvent.ALT_DOWN_MASK) && !PageFormHost.isTextControl(target)
                && (key.keyCode == 'A' || key.keyCode == 'C' || key.keyCode == 45)) {
            // Ctrl+A 는 페이지 전체 선택, Ctrl+C 와 Ctrl+Insert 는 선택 복사이다. 텍스트 컨트롤의 편집기는 Swing 이 자기 키로 처리한다.
            if (key.keyCode == 'A') {
                input.getSelection().selectAll(snapshot);
            } else if (key.keyCode == 'C' || !key.has(KeyEvent.SHIFT_DOWN_MASK)) {
                input.getSelection().copy(snapshot);
            }
        } else if ("keydown".equals(type) && key.has(KeyEvent.SHIFT_DOWN_MASK) && !key.has(KeyEvent.ALT_DOWN_MASK) && !key.has(KeyEvent.META_DOWN_MASK)
                && selectionKey(key.key) && !isFormControl(target)) {
            // Shift+화살표, Shift+Home/End 는 선택의 focus 를 옮긴다(Ctrl 이 함께면 낱말 단위). 폼 컨트롤은 자기 키 동작을 쓴다.
            input.getSelection().extendByKey(snapshot, key.key, key.has(KeyEvent.CTRL_DOWN_MASK));
        } else if ("keydown".equals(type) && !key.has(KeyEvent.META_DOWN_MASK)) {
            // 화살표와 글자 키는 폼 컨트롤에 따라 조절·선택을 한다.
            PageFormHost.keyDown(target, key.key, key.has(KeyEvent.ALT_DOWN_MASK), key.has(KeyEvent.CTRL_DOWN_MASK), key.has(KeyEvent.SHIFT_DOWN_MASK));
        }
    }

    /** Focuses or activates the current shortcut target in the focused document.
     * 포커스된 문서의 현재 단축키 대상에 포커스를 주거나 활성화한다.
     * @param snapshot current top-level page / 현재 최상위 페이지
     * @param doc focused document / 포커스된 문서
     * @param key the reserved key / 예약 단축키 */
    private void activateAccessKey(PageSnapshot snapshot, Document doc, char key) {
        final Element target = doc.getAccessKeys().target(key);
        if (target == null) {
            return;
        }
        HtmlPageDocument top = (HtmlPageDocument) snapshot.getDocument();
        // 화면에 상자가 없는 2011년 command의 단축키도 이전 판본의 활성화 순서로 전달한다.
        if (LegacyContextMenu.isHistoricalCommand(target)) {
            top.ownerOf(target).runInputTask(new Runnable() {
                /** Runs the old command and click in the same task. / 옛 명령과 클릭을 같은 작업에서 실행한다. */
                public void run() {
                    LegacyContextMenu.activateHistoricalCommand(target);
                }
            });
            return;
        }
        FrameContext frame = top.frames() == null ? null : top.frames().frameOf(doc);
        RenderedPage page = frame == null ? view.getRenderedPage() : frame.lastRendered();
        String tag = target.getLocalName();
        if (!"area".equals(tag) && !displayed(page, target)) {
            return;
        }
        boolean focusable = FocusManager.isFocusable(target);
        long navigation = session.getNavigationCount();
        if (focusable) {
            FocusManager.focus(target, doc.isWindowFocused());
            input.focusChanged(snapshot);
        }
        // 문자 입력과 선택 목록, 단순 포커스 대상은 초점만 받고 링크·단추·체크 등의 명령은 클릭한다.
        boolean command = isLink(target) || isButton(target) || isToggle(target) || DetailsSummary.isTrigger(target)
                || "input".equals(tag) && !PageFormHost.isTextControl(target)
                || LegacyContextMenu.isToolbarPopup(target) || LegacyContextMenu.isToolbarChoice(target) || !focusable;
        if (command && input.current(snapshot) && session.getNavigationCount() == navigation && doc.getAccessKeys().target(key) == target) {
            input.clickElement(snapshot, target);
        }
    }

    /** Tests the rendered visibility of a keyboard target. / 키보드 대상이 그려져 보이는지 검사한다.
     * @param page last rendering of the target document / 대상 문서의 마지막 렌더링
     * @param target declared element / 단축키 선언 요소
     * @return whether the target has a visible box / 보이는 상자를 가졌는지 여부 */
    private static boolean displayed(RenderedPage page, Element target) {
        if (page != null) {
            // 여러 줄에 나뉜 요소는 보이는 상자 하나만 있어도 누를 수 있다.
            for (LayoutBox box : page.getLayout().getBoxes(target)) {
                String visibility = box.getStyle() == null ? null : box.getStyle().keyword(Prop.VISIBILITY);
                if (!"hidden".equals(visibility) && !"collapse".equals(visibility)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Tells whether a key value extends the selection together with Shift (the arrow keys, Home and End).
     * <p>
     * 키 값이 Shift 와 함께 선택을 확장하는지 알려 준다(화살표 키, Home, End).
     *
     * @param key the DOM key value / DOM key 값
     * @return true for such a key / 그런 키이면 true
     */
    private static boolean selectionKey(String key) {
        return "ArrowLeft".equals(key) || "ArrowRight".equals(key) || "ArrowUp".equals(key) || "ArrowDown".equals(key) || "Home".equals(key)
                || "End".equals(key);
    }

    /**
     * Tells whether an element is a form control that has keys of its own (a text field, a list, a button ...).
     * <p>
     * 요소가 자기 키 동작을 가진 폼 컨트롤(텍스트 필드, 목록, 단추 등)인지 알려 준다.
     *
     * @param e the element / 요소
     * @return true for a form control / 폼 컨트롤이면 true
     */
    private static boolean isFormControl(Element e) {
        String name = e.getLocalName();
        return "input".equals(name) || "textarea".equals(name) || "select".equals(name) || "button".equals(name);
    }

    /**
     * Tells whether an element is an enabled check box or radio button (the space key presses it).
     * <p>
     * 요소가 활성 체크박스나 라디오 단추인지 알려 준다(스페이스 키가 누른다).
     *
     * @param e the element / 요소
     * @return true for a check box or radio button / 체크박스나 라디오 단추이면 true
     */
    private static boolean isToggle(Element e) {
        String type = e.getAttribute("type");
        return "input".equals(e.getLocalName()) && type != null && ("checkbox".equalsIgnoreCase(type) || "radio".equalsIgnoreCase(type))
                && !e.hasAttribute("disabled");
    }

    /**
     * Tells whether an element is a link that Enter follows.
     * <p>
     * Enter 가 따라가는 링크인지 알려 준다.
     *
     * @param e the element / 요소
     * @return true for a link with <code>href</code> / <code>href</code> 가 있는 링크이면 true
     */
    private static boolean isLink(Element e) {
        return "a".equals(e.getLocalName()) && e.hasAttribute("href");
    }

    /**
     * Tells whether an element is a button that Enter and Space press.
     * <p>
     * Enter 와 Space 가 누르는 단추인지 알려 준다.
     *
     * @param e the element / 요소
     * @return true for a button / 단추이면 true
     */
    private static boolean isButton(Element e) {
        String type = e.getAttribute("type");
        boolean inputButton = "input".equals(e.getLocalName()) && type != null
                && ("button".equalsIgnoreCase(type) || "submit".equalsIgnoreCase(type) || "reset".equalsIgnoreCase(type)
                        || "image".equalsIgnoreCase(type));
        return ("button".equals(e.getLocalName()) || inputButton) && !e.hasAttribute("disabled");
    }

    /**
     * Moves the focus along the tab order, and leaves the component after the last (or before the first) element.
     * <p>
     * Tab 순서대로 포커스를 옮기고, 마지막 요소 다음(또는 첫 요소 이전)이면 컴포넌트를 떠난다.
     *
     * @param snapshot the page / 페이지
     * @param doc      the document / 문서
     * @param forward  true for Tab / Tab 이면 true
     */
    private void moveFocus(PageSnapshot snapshot, Document doc, boolean forward) {
        // 프레임 문서의 요소는 그 프레임이 그린 레이아웃으로 표시 여부를 판단한다.
        HtmlPageDocument top = (HtmlPageDocument) snapshot.getDocument();
        FrameContext inFrame = top.frames() == null ? null : top.frames().frameOf(doc);
        final RenderedPage page = inFrame != null ? inFrame.lastRendered() : view.getRenderedPage();
        FocusManager.Visibility visible = new FocusManager.Visibility() {
            /**
             * An element is displayed if the layout made a box for it.
             * <p>
             * 레이아웃이 상자를 만든 요소이면 표시되는 것이다.
             *
             * @param e the element / 요소
             * @return true if displayed / 표시되면 true
             */
            public boolean isDisplayed(Element e) {
                return page == null || !page.getLayout().getBoxes(e).isEmpty();
            }
        };
        Element next = FocusManager.next(doc, FocusManager.getFocused(doc), forward, visible);
        Element modal = doc.getBlockingDialog();
        if (next == null && modal != null) {
            // 모달의 끝에서 다시 처음으로 돌아가며, 자식이 없으면 대화상자에 포커스를 둔다.
            next = FocusManager.next(doc, null, forward, visible);
            if (next == null) {
                next = modal;
            }
        }
        if (next != null) {
            FocusManager.focus(next, doc.isWindowFocused());
            input.focusChanged(snapshot);
            return;
        }
        final boolean fwd = forward;
        SwingUtilities.invokeLater(new Runnable() {
            /** Hands the keyboard focus on to the next component of the host. / 키보드 포커스를 호스트의 다음 컴포넌트로 넘긴다. */
            public void run() {
                if (fwd) {
                    component.transferFocus();
                } else {
                    component.transferFocusBackward();
                }
            }
        });
    }

    /**
     * Returns the nearest ancestor-or-self that can have the focus (the element that a click focuses), or null.
     * <p>
     * 포커스를 가질 수 있는 가장 가까운 자기 자신 또는 조상(클릭이 포커스를 주는 요소)을 반환한다. 없으면 null.
     *
     * @param start the clicked element / 클릭한 요소
     * @return the focusable element or null / 포커스를 가질 수 있는 요소. 없으면 null
     */
    static Element focusableAncestor(Element start) {
        // 클릭한 요소에서 위로 올라가며 포커스를 가질 수 있는 첫 요소를 찾는다.
        for (Node n = start; n instanceof Element; n = n.getParentNode()) {
            if (FocusManager.isFocusable((Element) n)) {
                return (Element) n;
            }
        }
        return null;
    }
}
