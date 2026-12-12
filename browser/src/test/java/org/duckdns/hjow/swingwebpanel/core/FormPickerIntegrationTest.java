package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.core.FormControlIntegrationTest.Condition;
import org.duckdns.hjow.swingwebpanel.core.FormControlIntegrationTest.Fixture;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventListener;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlInputElement;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlOptionElement;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlSelectElement;
import org.duckdns.hjow.swingwebpanel.render.ControlSnapshot;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Integration tests of the controls that the mouse and the keyboard choose in (plan items P11-05 and P11-10): the drop-down list of a select
 * element, a list box, a slider, a color well and the radio buttons of a group, through the real input classes of the page, the document thread
 * and the Swing list that opens under a drop-down. The events that a browser fires (<code>input</code>, <code>change</code>) are counted.
 * <p>
 * 마우스와 키보드로 고르는 컨트롤의 통합 시험(계획 P11-05, P11-10): select 의 드롭다운 목록, 리스트 박스, 슬라이더, 색 선택 단추, 그룹의 라디오 단추를 페이지의 실제
 * 입력 클래스, 문서 스레드, 드롭다운 아래에 열리는 Swing 목록으로 확인한다. 브라우저가 발생시키는 이벤트(<code>input</code>, <code>change</code>)를 센다.
 */
public class FormPickerIntegrationTest {

    /** Text and email suggestions, including unavailable options. 텍스트 및 이메일 제안과 선택할 수 없는 option. */
    private static final String SUGGESTIONS = "<!doctype html><style>input{display:block}</style>"
            + "<input id=text list=words value=old><input id=other><input id=locked list=words readonly>"
            + "<datalist id=words><option disabled value=hidden><option value=''>empty</option>"
            + "<option id=first value=one label=First><option value=two>two</option></datalist>"
            + "<input id=mail type=email multiple list=addresses value='a@example.com,part'>"
            + "<datalist id=addresses><option value='broken address'><option value=b@example.com><option value=c@example.com></datalist>";

    /** Typed candidates and values that cannot be used in the current input. 타입별 후보와 현재 입력에 쓸 수 없는 값. */
    private static final String TYPED_SUGGESTIONS = "<!doctype html><style>input{display:block}</style>"
            + "<input id=num type=number list=nums><datalist id=nums><option value=oops><option value=2.75></datalist>"
            + "<input id=day type=date list=days><datalist id=days><option value=2026-02-29><option value=2028-02-29></datalist>"
            + "<input id=month type=month list=months><datalist id=months><option value=2026-13><option value=2026-12></datalist>"
            + "<input id=week type=week list=weeks><datalist id=weeks><option value=2026-W00><option value=2026-W50></datalist>"
            + "<input id=time type=time list=times><datalist id=times><option value=24:01><option value=16:15></datalist>"
            + "<input id=local type=datetime-local list=locals><datalist id=locals><option value=2026-12-12><option value='2026-12-12 16:15'></datalist>"
            + "<input id=range type=range min=0 max=10 step=2 value=6 list=ranges>"
            + "<datalist id=ranges><option value=100><option value=5><option value=4></datalist>"
            + "<input id=color type=color list=colors><datalist id=colors><option value='#aff'><option value='#AA00FF'></datalist>";

    /** A page with controls that are chosen in. 고르는 컨트롤이 있는 페이지. */
    private static final String PAGE = "<!doctype html><style>html,body{margin:0} select,input{font:12px monospace;margin:0;display:block}"
            + "#rg{width:100px}</style><form>"
            + "<select id=sel><option>one</option><option selected>two</option><option disabled>three</option><option>four</option></select>"
            + "<select id=lb size=3 multiple><option>a</option><option>b</option><option>c</option><option>d</option></select>"
            + "<input id=rg type=range min=0 max=100 value=0>"
            + "<input id=col type=color value='#000000'>"
            + "<input id=r1 type=radio name=r checked><input id=r2 type=radio name=r><input id=r3 type=radio name=r disabled><input id=r4 type=radio name=r>"
            + "</form>";

    /**
     * Creates the suite (required by the runner).
     * <p>
     * 스위트를 만든다(실행기가 필요로 함).
     */
    public FormPickerIntegrationTest() {
    }

    /**
     * Sends a trusted click with coordinates to an element on the document thread (as the page input does for a real click).
     * <p>
     * 실제 클릭을 페이지 입력이 하듯이 문서 스레드에서 요소에 좌표가 있는 신뢰된 클릭을 보낸다.
     *
     * @param f     the fixture / 고정 설정
     * @param id    the id of the element / 요소의 id
     * @param x     the page x / 페이지 x
     * @param y     the page y / 페이지 y
     * @param ctrl  the Ctrl key / Ctrl 키
     * @param shift the Shift key / Shift 키
     * @throws Exception on failure / 실패하면
     */
    private static void click(final Fixture f, final String id, final double x, final double y, final boolean ctrl, final boolean shift) throws Exception {
        f.onDocument(new Runnable() {
            public void run() {
                org.duckdns.hjow.swingwebpanel.dom.MouseEvent e = new org.duckdns.hjow.swingwebpanel.dom.MouseEvent("click", true, true);
                e.setCoordinates(x, y, x, y, x, y, 0, 0);
                e.setModifiers(ctrl, shift, false, false);
                f.el(id).dispatchTrustedEvent(e);
            }
        });
    }

    /**
     * Checks that a click on a drop-down opens its list under the control, that the list shows the options, and that picking a row selects the
     * option and fires <code>input</code> and <code>change</code>.
     * <p>
     * 드롭다운을 누르면 컨트롤 아래에 목록이 열리고 option 이 보이며, 행을 고르면 option 이 선택되고 <code>input</code> 과 <code>change</code> 가 발생하는지
     * 확인한다.
     *
     * @throws Exception on failure / 실패하면
     */
    public void testDropdownOpensAndPicks() throws Exception {
        final Fixture f = new Fixture();
        f.open(PAGE);
        Check.isNull(f.overlays.getPicker(), "no list before the click");
        ControlSnapshot c = f.view.getRenderedPage().getControl(f.el("sel"));
        click(f, "sel", c.getX() + 5, c.getY() + 5, false, false);
        final JList list = f.overlays.getPicker();
        Check.notNull(list, "the list is open");
        Check.equal(4, list.getModel().getSize(), "four rows");
        Check.equal(1, list.getSelectedIndex(), "the selected option is highlighted");
        double[] border = c.getBorderBox();
        Check.equal((int) Math.round(border[0]), list.getParent().getParent().getX(), "the list is under the control (x)");
        Check.equal((int) Math.round(border[1] + border[3]), list.getParent().getParent().getY(), "the list is under the control (y)");
        f.forgetEvents();
        release(list, 3);
        TestSupport.settle(f.session);
        TestSupport.flushEdt();
        Check.isNull(f.overlays.getPicker(), "the list closes after a choice");
        Check.equal("four", ((HtmlSelectElement) f.el("sel")).getValue(), "the chosen option is selected");
        Check.equal(1, f.count("input:sel"), "one input event");
        Check.equal(1, f.count("change:sel"), "one change event");
    }

    /**
     * Sends a mouse release to a row of a list.
     * <p>
     * 목록의 행에 마우스 떼기를 보낸다.
     *
     * @param list the list / 목록
     * @param row  the row / 행
     * @throws Exception on failure / 실패하면
     */
    private static void release(final JList list, final int row) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                Rectangle b = list.getCellBounds(row, row);
                Point p = new Point(b.x + 5, b.y + b.height / 2);
                list.dispatchEvent(new MouseEvent(list, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, p.x, p.y, 1, false,
                        MouseEvent.BUTTON1));
            }
        });
    }

    /**
     * Checks that a disabled option cannot be picked and that a second click on the drop-down closes the list without a change.
     * <p>
     * 비활성 option 을 고를 수 없고, 드롭다운을 다시 누르면 변경 없이 목록이 닫히는지 확인한다.
     *
     * @throws Exception on failure / 실패하면
     */
    public void testDisabledOptionAndSecondClick() throws Exception {
        final Fixture f = new Fixture();
        f.open(PAGE);
        ControlSnapshot c = f.view.getRenderedPage().getControl(f.el("sel"));
        click(f, "sel", c.getX() + 5, c.getY() + 5, false, false);
        release(f.overlays.getPicker(), 2);
        TestSupport.settle(f.session);
        Check.notNull(f.overlays.getPicker(), "a disabled row cannot be picked: the list stays open");
        Check.equal("two", ((HtmlSelectElement) f.el("sel")).getValue(), "and the selection did not change");
        click(f, "sel", c.getX() + 5, c.getY() + 5, false, false);
        TestSupport.flushEdt();
        Check.isNull(f.overlays.getPicker(), "a click on the control closes the list");
        Check.equal(0, f.count("change:sel"), "without a change event");
    }

    /**
     * Checks the keys of a closed drop-down: the arrows move the selection over the options that are enabled, a letter finds an option, and
     * Enter opens the list.
     * <p>
     * 닫힌 드롭다운의 키를 확인한다: 화살표는 활성 option 위로 선택을 옮기고, 글자는 option 을 찾고, Enter 는 목록을 연다.
     *
     * @throws Exception on failure / 실패하면
     */
    public void testDropdownKeys() throws Exception {
        final Fixture f = new Fixture();
        f.open(PAGE);
        f.focus("sel");
        f.forgetEvents();
        key(f, "ArrowDown");
        Check.equal("four", ((HtmlSelectElement) f.el("sel")).getValue(), "the arrow skips the disabled option");
        Check.equal(1, f.count("change:sel"), "and fires change");
        key(f, "ArrowUp");
        Check.equal("two", ((HtmlSelectElement) f.el("sel")).getValue(), "back up");
        key(f, "Home");
        Check.equal("one", ((HtmlSelectElement) f.el("sel")).getValue(), "Home");
        key(f, "End");
        Check.equal("four", ((HtmlSelectElement) f.el("sel")).getValue(), "End");
        key(f, "o");
        Check.equal("one", ((HtmlSelectElement) f.el("sel")).getValue(), "a letter finds the option that begins with it");
        key(f, "Enter");
        TestSupport.flushEdt();
        Check.notNull(f.overlays.getPicker(), "Enter opens the list");
    }

    /** Verifies available rows, labels, mouse selection, Escape, read-only and Tab navigation.
     * 표시할 행과 라벨, 마우스 선택, Escape, 읽기 전용, Tab 이동을 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testTextSuggestionsAndFocus() throws Exception {
        final Fixture f = new Fixture();
        f.open(SUGGESTIONS);
        f.focus("text");
        key(f, "ArrowDown");
        JList list = f.overlays.getPicker();
        Check.notNull(list, "ArrowDown opens the suggestions");
        Check.equal(2, list.getModel().getSize(), "unavailable options are excluded");
        Check.equal("one  —  First", list.getModel().getElementAt(0), "row presents both value and label");
        dismiss(f, KeyEvent.VK_ESCAPE, 0);
        Check.equal("old", ((HtmlInputElement) f.el("text")).getValue(), "Escape keeps the value");
        Check.equal(0, f.count("input:text"), "Escape does not edit");
        key(f, "ArrowDown");
        release(f.overlays.getPicker(), 1);
        TestSupport.settle(f.session);
        TestSupport.flushEdt();
        HtmlInputElement input = (HtmlInputElement) f.el("text");
        Check.equal("two", input.getValue(), "mouse chooses the option value");
        Check.equal("two", f.overlays.getEditor(input).getText(), "open editor reflects the selection");
        key(f, "ArrowDown");
        dismiss(f, KeyEvent.VK_TAB, 0);
        Check.equal(1, f.count("focusin:other"), "Tab goes to the next input");
        Check.equal(1, f.count("input:text"), "one input event");
        Check.equal(1, f.count("change:text"), "change fires only once across blur");
        f.focus("locked");
        key(f, "ArrowDown");
        Check.isNull(f.overlays.getPicker(), "read-only field offers no picker");
    }

    /** Verifies that an invalid address is excluded and earlier addresses survive replacement and addition.
     * 올바르지 않은 주소를 제외하고 마지막 주소를 대체하거나 추가할 때 앞의 주소를 보존하는지 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testMultipleEmailSuggestions() throws Exception {
        final Fixture f = new Fixture();
        f.open(SUGGESTIONS);
        f.focus("mail");
        key(f, "ArrowDown");
        Check.equal(2, f.overlays.getPicker().getModel().getSize(), "invalid email is excluded");
        dismiss(f, KeyEvent.VK_ENTER, 0);
        HtmlInputElement input = (HtmlInputElement) f.el("mail");
        Check.equal("a@example.com,b@example.com", input.getValue(), "the incomplete address is replaced");
        key(f, "ArrowDown");
        dismiss(f, KeyEvent.VK_ENTER, 1);
        Check.equal("a@example.com,b@example.com,c@example.com", input.getValue(), "a completed address is appended");
        Check.equal(2, f.count("change:mail"), "one change per selection");
    }

    /** Verifies that a changed option and a cancelled beforeinput leave the original value in place.
     * option이 바뀌거나 beforeinput이 취소되면 기존 값을 유지하는지 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testSuggestionRechecksOptionAndBeforeInput() throws Exception {
        final Fixture f = new Fixture();
        f.open(SUGGESTIONS);
        f.focus("text");
        key(f, "ArrowDown");
        f.onDocument(new Runnable() {
            /** Changes an option that is already displayed. / 이미 표시한 option을 바꾼다. */
            public void run() {
                f.el("first").setAttribute("value", "changed");
                f.el("text").addEventListener("beforeinput", new EventListener() {
                    /** Cancels the replacement. / 대체 입력을 취소한다. */
                    public void handleEvent(Event event) {
                        event.preventDefault();
                    }
                }, false);
            }
        });
        dismiss(f, KeyEvent.VK_ENTER, 0);
        Check.equal("old", ((HtmlInputElement) f.el("text")).getValue(), "stale suggestion is ignored");
        key(f, "ArrowDown");
        Check.equal("changed  —  First", f.overlays.getPicker().getModel().getElementAt(0), "fresh list shows the current value");
        dismiss(f, KeyEvent.VK_ENTER, 0);
        Check.equal("old", ((HtmlInputElement) f.el("text")).getValue(), "cancelled beforeinput keeps the value");
        Check.equal(0, f.count("input:text"), "no input after cancellation");
        Check.equal(0, f.count("change:text"), "no change after cancellation");
    }

    /** Verifies typed values and alternate keyboard access to the choices. / 타입별 값과 키보드 조합으로 선택하는 동작을 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testTypedSuggestions() throws Exception {
        Fixture f = new Fixture();
        f.open(TYPED_SUGGESTIONS);
        String[] ids = { "num", "day", "month", "week", "time", "local" };
        String[] values = { "2.75", "2028-02-29", "2026-12", "2026-W50", "16:15", "2026-12-12T16:15" };
        // 각 타입에서 키보드로 목록을 열고 올바른 값만 남는지, 선택한 값과 이벤트가 반영되는지 확인한다.
        for (int i = 0; i < ids.length; i++) {
            String id = ids[i];
            f.focus(id);
            key(f, "ArrowDown", InputEvent.ALT_DOWN_MASK);
            Check.notNull(f.overlays.getPicker(), id + " offers a list");
            Check.equal(1, f.overlays.getPicker().getModel().getSize(), id + " ignores invalid candidates");
            dismiss(f, KeyEvent.VK_ENTER, 0);
            Check.equal(values[i], ((HtmlInputElement) f.el(id)).getValue(), id + " stores the selected value");
            Check.equal(1, f.count("input:" + id), id + " fires input");
            Check.equal(1, f.count("change:" + id), id + " fires change");
        }
    }

    /** Verifies arrow hit testing, slider keys and the regular color area alongside suggestions.
     * 제안 목록과 함께 화살표의 클릭 영역, 슬라이더 키와 일반 색 선택 영역을 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testRangeAndColorSuggestionArrows() throws Exception {
        Fixture f = new Fixture();
        f.open(TYPED_SUGGESTIONS);
        f.focus("range");
        key(f, "ArrowDown");
        Check.equal("4", ((HtmlInputElement) f.el("range")).getValue(), "plain Down keeps slider movement");
        key(f, "ArrowUp");
        ControlSnapshot range = f.view.getRenderedPage().getControl(f.el("range"));
        click(f, "range", range.getX() + range.getWidth() - 4, range.getY() + range.getHeight() / 2, false, false);
        Check.equal("6", ((HtmlInputElement) f.el("range")).getValue(), "opening the list does not move the slider");
        Check.equal(1, f.overlays.getPicker().getModel().getSize(), "range excludes out of bounds and off-step suggestions");
        dismiss(f, KeyEvent.VK_ENTER, 0);
        Check.equal("4", ((HtmlInputElement) f.el("range")).getValue(), "range stores the suggested positioned value");

        ControlSnapshot color = f.view.getRenderedPage().getControl(f.el("color"));
        f.pickedColor = Integer.valueOf(0x553311);
        click(f, "color", color.getX() + 1, color.getY() + color.getHeight() / 2, false, false);
        Check.equal("#553311", ((HtmlInputElement) f.el("color")).getValue(), "the swatch still opens the existing color chooser");
        click(f, "color", color.getX() + color.getWidth() - 4, color.getY() + color.getHeight() / 2, false, false);
        Check.equal(1, f.overlays.getPicker().getModel().getSize(), "only the full color value is available");
        dismiss(f, KeyEvent.VK_ENTER, 0);
        Check.equal("#aa00ff", ((HtmlInputElement) f.el("color")).getValue(), "color suggestions are normalized");
    }

    /** Verifies keyboard stepping, fractional intervals, bounds, step any, empty values and read-only fields.
     * 키보드 단계 조절, 소수 간격, 경계, step any, 빈 값과 읽기 전용 필드를 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testNumberStepperKeyboardAndBounds() throws Exception {
        final Fixture f = new Fixture();
        f.open("<!doctype html><input id=num type=number value=0.45 min=0.1 max=0.9 step=0.2>"
                + "<input id=any type=number value=1.25 step=any max=2.1>"
                + "<input id=empty type=number><input id=locked type=number value=3 readonly>");
        f.focus("num");
        final HtmlInputElement num = (HtmlInputElement) f.el("num");
        key(f, "ArrowUp");
        Check.equal("0.5", num.getValue(), "a mismatched value rounds in the requested direction");
        key(f, "ArrowDown");
        Check.equal("0.3", num.getValue(), "the next key uses the fractional step exactly");
        f.onDocument(new Runnable() {
            /** Sets a value outside the upper bound. / 최대값을 벗어난 값을 지정한다. */
            public void run() {
                num.setValue("1.95");
            }
        });
        key(f, "ArrowDown");
        key(f, "ArrowUp");
        Check.equal("0.9", num.getValue(), "the mismatch and the upper bound both apply");
        Check.equal("0.9", f.overlays.getEditor(num).getText(), "the editor follows the DOM");
        f.focus("any");
        Check.equal(3, f.count("change:num"), "the unchanged bound and subsequent blur add no events");
        Check.equal(3, f.count("input:num"), "each successful step fires input once");
        key(f, "ArrowUp");
        Check.equal("2.1", ((HtmlInputElement) f.el("any")).getValue(), "free stepping clamps at the exact bound");
        key(f, "ArrowDown");
        Check.equal("1.1", ((HtmlInputElement) f.el("any")).getValue(), "free stepping uses a unit delta without rounding");
        f.focus("empty");
        key(f, "ArrowDown");
        Check.equal("-1", ((HtmlInputElement) f.el("empty")).getValue(), "empty starts from zero");
        f.focus("locked");
        key(f, "ArrowUp");
        Check.equal("3", ((HtmlInputElement) f.el("locked")).getValue(), "read-only prevents user stepping");
    }

    /** Verifies distinct mouse targets, a cancelled DOM click and keyboard access to the same field's datalist.
     * 서로 다른 마우스 조절 영역과 DOM 클릭 취소, 같은 필드의 제안 목록을 여는 키보드를 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testNumberStepperClickWithDataList() throws Exception {
        final Fixture f = new Fixture();
        f.open(TYPED_SUGGESTIONS);
        f.focus("num");
        final HtmlInputElement input = (HtmlInputElement) f.el("num");
        ControlSnapshot c = f.view.getRenderedPage().getControl(input);
        int x = (int) (c.getX() + c.getMainWidth() + 4);
        int up = (int) (c.getY() + c.getHeight() / 4);
        int down = (int) (c.getY() + c.getHeight() * 0.75);
        pageClick(f, x, up);
        Check.equal("1", input.getValue(), "upper arrow increments");
        pageClick(f, x, down);
        Check.equal("0", input.getValue(), "lower arrow decrements");
        f.onDocument(new Runnable() {
            /** Installs the page's click cancellation. / 페이지의 클릭 취소를 등록한다. */
            public void run() {
                input.addEventListener("click", new EventListener() {
                    /** Prevents the click's default action. / 클릭의 기본 동작을 취소한다. */
                    public void handleEvent(Event event) {
                        event.preventDefault();
                    }
                }, false);
            }
        });
        pageClick(f, x, up);
        Check.equal("0", input.getValue(), "click cancellation prevents stepping");
        key(f, "ArrowDown", InputEvent.ALT_DOWN_MASK);
        dismiss(f, KeyEvent.VK_ENTER, 0);
        Check.equal("2.75", input.getValue(), "Alt+Down still offers the datalist");
    }

    /** Verifies pointer and keyboard date/time selection, cancellation and form submission.
     * 포인터와 키보드의 날짜·시간 선택, 취소 및 폼 제출을 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testDateAndTimeChooser() throws Exception {
        final Fixture f = new Fixture();
        f.open("<!doctype html><form action='http://example.test/receive'>"
                + "<input id=day name=day type=date value=2024-02-01><input id=time name=time type=time step=any value=08:30>"
                + "<input id=locked type=time readonly><input id=disabled type=date disabled><button id=send>Send</button></form>");
        final String[] choice = { "2024-02-29" };
        final String[] received = new String[2];
        f.overlays.setTemporalChooser(new ControlOverlays.TemporalChooser() {
            /** Records the request and returns the planned choice. / 요청을 기록하고 준비한 선택값을 돌려준다. */
            public String choose(String type, String current) {
                Check.isTrue(SwingUtilities.isEventDispatchThread(), "date chooser runs on the EDT");
                received[0] = type;
                received[1] = current;
                return choice[0];
            }
        });
        ControlSnapshot day = f.view.getRenderedPage().getControl(f.el("day"));
        pageClick(f, (int) (day.getX() + day.getMainWidth() + 4), (int) (day.getY() + day.getHeight() / 2));
        Check.equal("date", received[0], "date button requests a date");
        Check.equal("2024-02-01", received[1], "the chooser receives the current date");
        Check.equal("2024-02-29", ((HtmlInputElement) f.el("day")).getValue(), "the leap day is committed");
        f.focus("day");
        choice[0] = null;
        key(f, "F4");
        Check.equal(1, f.count("change:day"), "cancellation leaves the date and change count alone");
        choice[0] = "2025-02-29";
        key(f, "F4");
        Check.equal("2024-02-29", ((HtmlInputElement) f.el("day")).getValue(), "a malformed choice is ignored");
        f.focus("time");
        choice[0] = "09:35:02.015";
        key(f, "ArrowDown", InputEvent.ALT_DOWN_MASK);
        Check.equal("time", received[0], "Alt+Down opens the time chooser");
        Check.equal("08:30", received[1], "the chooser receives the current time");
        Check.equal("09:35:02.015", ((HtmlInputElement) f.el("time")).getValue(), "seconds and milliseconds stay precise");
        Check.equal(1, f.count("input:time"), "the choice fires input");
        f.focus("locked");
        key(f, "F4");
        Check.equal("08:30", received[1], "read-only field does not open the chooser");
        ControlSnapshot disabled = f.view.getRenderedPage().getControl(f.el("disabled"));
        Check.near(disabled.getWidth(), disabled.getMainWidth(), 0.01, "no chooser button for a disabled field");
        f.focus("send");
        key(f, "Enter");
        Check.equal(1, f.submissions.size(), "the form submits");
        Check.equal("http://example.test/receive?day=2024-02-29&time=09%3A35%3A02.015", f.submissions.get(0).getUrl(),
                "the form carries the canonical date and time");
    }

    /** Verifies selection and submission for the remaining temporal types. / 나머지 날짜·시간 타입의 선택과 제출을 확인한다.
     * @throws Exception on failure / 실패하면 */
    public void testMonthWeekAndLocalDateTimeChooser() throws Exception {
        final Fixture f = new Fixture();
        f.open("<!doctype html><form action='http://example.test/receive'>"
                + "<input id=month name=month type=month><input id=week name=week type=week>"
                + "<input id=local name=local type=datetime-local step=any><button id=send>Send</button></form>");
        f.overlays.setTemporalChooser(new ControlOverlays.TemporalChooser() {
            /** Provides a canonical value for the kind being edited. / 편집 중인 타입의 표준값을 제공한다. */
            public String choose(String type, String current) {
                if ("month".equals(type)) {
                    return "2027-09";
                }
                return "week".equals(type) ? "2026-W53" : "2024-03-10T02:32:01.005";
            }
        });
        String[] ids = { "month", "week", "local" };
        String[] values = { "2027-09", "2026-W53", "2024-03-10T02:32:01.005" };
        // 각 필드의 데이터 형식에 맞는 선택을 받아 DOM 값과 change에 반영한다.
        for (int i = 0; i < ids.length; i++) {
            f.focus(ids[i]);
            key(f, "F4");
            Check.equal(values[i], ((HtmlInputElement) f.el(ids[i])).getValue(), "chooser applies " + ids[i]);
            Check.equal(1, f.count("change:" + ids[i]), "one change for " + ids[i]);
        }
        f.focus("send");
        key(f, "Enter");
        Check.equal(1, f.submissions.size(), "the form submits");
        Check.equal("http://example.test/receive?month=2027-09&week=2026-W53&local=2024-03-10T02%3A32%3A01.005",
                f.submissions.get(0).getUrl(), "the form submits each canonical temporal value");
    }

    /** Clicks a coordinate through the same page input path the Swing component uses.
     * Swing 컴포넌트가 쓰는 페이지 입력 경로로 좌표를 누른다.
     * @param f the fixture / 고정 설정
     * @param x document x / 문서 x 좌표
     * @param y document y / 문서 y 좌표
     * @throws Exception on failure / 실패하면 */
    private static void pageClick(final Fixture f, final int x, final int y) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Sends a primary click through the page input. / 기본 단추 클릭을 페이지 입력으로 보낸다. */
            public void run() {
                f.input.mouseClicked(new MouseEvent(f.component, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                        x, y, 1, false, MouseEvent.BUTTON1));
            }
        });
        TestSupport.settle(f.session);
        TestSupport.flushEdt();
    }

    /** Sends a key to a picker that cannot gain native focus in headless tests. / 헤드리스 시험에서 포커스를 받을 수 없는 목록에 키를 보낸다.
     * @param f the fixture / 고정 설정
     * @param code the key code / 키 코드
     * @param row the selected row / 선택 행
     * @throws Exception on failure / 실패하면 */
    private static void dismiss(final Fixture f, final int code, final int row) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Dispatches directly to the picker's registered listeners. / 목록에 등록된 리스너에 직접 전달한다. */
            public void run() {
                JList list = f.overlays.getPicker();
                list.setSelectedIndex(row);
                KeyEvent event = new KeyEvent(list, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED);
                // 목록이 키를 소비할 때까지 등록된 리스너에 키를 보낸다.
                for (KeyListener listener : list.getKeyListeners()) {
                    listener.keyPressed(event);
                    if (event.isConsumed()) {
                        break;
                    }
                }
            }
        });
        TestSupport.settle(f.session);
        TestSupport.flushEdt();
        Check.isNull(f.overlays.getPicker(), "picker closes");
    }

    /**
     * Sends a key to the page keyboard of the focused control.
     * <p>
     * 포커스를 가진 컨트롤에 대한 페이지 키보드에 키를 보낸다.
     *
     * @param f   the fixture / 고정 설정
     * @param key the <code>key</code> value / <code>key</code> 값
     * @throws Exception on failure / 실패하면
     */
    private static void key(final Fixture f, String key) throws Exception {
        key(f, key, 0);
    }

    /** Sends a key with AWT modifiers to the page keyboard. / AWT 수정 키와 함께 페이지 키보드에 키를 보낸다.
     * @param f the fixture / 고정 설정
     * @param key the key value / 키 값
     * @param modifiers AWT extended modifiers / AWT 확장 수정 키
     * @throws Exception on failure / 실패하면 */
    private static void key(final Fixture f, String key, final int modifiers) throws Exception {
        final int vk;
        char ch = KeyEvent.CHAR_UNDEFINED;
        if ("ArrowDown".equals(key)) {
            vk = KeyEvent.VK_DOWN;
        } else if ("ArrowUp".equals(key)) {
            vk = KeyEvent.VK_UP;
        } else if ("ArrowLeft".equals(key)) {
            vk = KeyEvent.VK_LEFT;
        } else if ("ArrowRight".equals(key)) {
            vk = KeyEvent.VK_RIGHT;
        } else if ("Home".equals(key)) {
            vk = KeyEvent.VK_HOME;
        } else if ("End".equals(key)) {
            vk = KeyEvent.VK_END;
        } else if ("F4".equals(key)) {
            vk = KeyEvent.VK_F4;
        } else if ("Enter".equals(key)) {
            vk = KeyEvent.VK_ENTER;
            ch = '\n';
        } else {
            vk = Character.toUpperCase(key.charAt(0));
            ch = key.charAt(0);
        }
        final char typed = ch;
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                // AWT 는 포커스가 없는 컴포넌트의 키 이벤트를 돌려보내므로 페이지 키보드를 직접 부른다.
                f.keyboard.keyPressed(new KeyEvent(f.component, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), modifiers, vk, typed));
                f.keyboard.keyReleased(new KeyEvent(f.component, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), modifiers, vk, typed));
            }
        });
        TestSupport.settle(f.session);
        TestSupport.flushEdt();
    }

    /**
     * Checks a list box: a click chooses a row, Ctrl toggles, Shift extends the range, and every change fires <code>change</code>.
     * <p>
     * 리스트 박스를 확인한다: 클릭은 행을 고르고, Ctrl 은 토글하고, Shift 는 범위를 넓히며, 변경마다 <code>change</code> 가 발생한다.
     *
     * @throws Exception on failure / 실패하면
     */
    public void testListBoxMouse() throws Exception {
        final Fixture f = new Fixture();
        f.open(PAGE);
        ControlSnapshot c = f.view.getRenderedPage().getControl(f.el("lb"));
        double row = c.getLineHeight();
        final HtmlSelectElement lb = (HtmlSelectElement) f.el("lb");
        f.forgetEvents();
        click(f, "lb", c.getX() + 5, c.getY() + row * 0.5, false, false);
        Check.equal("a", selected(lb), "a click chooses the row");
        click(f, "lb", c.getX() + 5, c.getY() + row * 2.5, true, false);
        Check.equal("a,c", selected(lb), "Ctrl adds a row");
        click(f, "lb", c.getX() + 5, c.getY() + row * 2.5, true, false);
        Check.equal("a", selected(lb), "Ctrl on a selected row removes it");
        click(f, "lb", c.getX() + 5, c.getY() + row * 0.5, false, false);
        Check.equal("a", selected(lb), "a plain click on the only selected row changes nothing");
        click(f, "lb", c.getX() + 5, c.getY() + row * 2.5, false, true);
        Check.equal("a,b,c", selected(lb), "Shift extends from the last chosen row");
        click(f, "lb", c.getX() + 5, c.getY() + row * 1.5, false, false);
        Check.equal("b", selected(lb), "a plain click replaces the selection");
        Check.equal(5, f.count("change:lb"), "every change fired change, and none for a click that changed nothing");
    }

    /**
     * Returns the labels of the selected options of a list.
     * <p>
     * 목록에서 선택된 option 의 라벨을 반환한다.
     *
     * @param s the select element / select 요소
     * @return the labels, comma separated / 쉼표로 구분한 라벨
     */
    private static String selected(HtmlSelectElement s) {
        StringBuilder b = new StringBuilder();
        // option 을 순서대로 보며 선택된 것의 라벨을 모은다.
        for (HtmlOptionElement o : s.getOptionElements()) {
            if (o.isSelected()) {
                b.append(b.length() == 0 ? "" : ",").append(o.getLabel());
            }
        }
        return b.toString();
    }

    /**
     * Checks a slider: a press moves the thumb to the mouse, the drag follows it, the release fires <code>change</code>, and the arrow keys
     * step the value.
     * <p>
     * 슬라이더를 확인한다: 누르면 손잡이가 마우스로 옮겨지고, 끌기가 따라가며, 떼면 <code>change</code> 가 발생하고, 화살표 키는 값을 한 단계씩 바꾼다.
     *
     * @throws Exception on failure / 실패하면
     */
    public void testSlider() throws Exception {
        final Fixture f = new Fixture();
        f.open(PAGE);
        final ControlSnapshot c = f.view.getRenderedPage().getControl(f.el("rg"));
        final HtmlInputElement rg = (HtmlInputElement) f.el("rg");
        f.forgetEvents();
        f.onDocument(new Runnable() {
            public void run() {
                f.el("rg").dispatchTrustedEvent(mouse("mousedown", c.getX() + c.getWidth() / 2, c.getY() + 3, 1));
            }
        });
        Check.isTrue(Math.abs(Double.parseDouble(rg.getValue()) - 50) <= 1, "a press in the middle gives about 50, was " + rg.getValue());
        f.onDocument(new Runnable() {
            public void run() {
                f.el("rg").dispatchTrustedEvent(mouse("mousemove", c.getX() + c.getWidth() - 1, c.getY() + 3, 1));
            }
        });
        Check.equal("100", rg.getValue(), "the drag follows the mouse to the end");
        f.onDocument(new Runnable() {
            public void run() {
                f.el("rg").dispatchTrustedEvent(mouse("mouseup", c.getX() + c.getWidth() - 1, c.getY() + 3, 0));
            }
        });
        Check.equal(1, f.count("change:rg"), "the release fires change");
        Check.isTrue(f.count("input:rg") >= 2, "and the move fired input events");
        f.focus("rg");
        key(f, "ArrowLeft");
        Check.equal("99", rg.getValue(), "an arrow key steps by one");
        key(f, "Home");
        Check.equal("0", rg.getValue(), "Home goes to the minimum");
    }

    /**
     * Makes a mouse event of the page input kind.
     * <p>
     * 페이지 입력이 만드는 종류의 마우스 이벤트를 만든다.
     *
     * @param type    the event type / 이벤트 종류
     * @param x       the page x / 페이지 x
     * @param y       the page y / 페이지 y
     * @param buttons the buttons that are down / 눌려 있는 단추
     * @return the event / 이벤트
     */
    private static org.duckdns.hjow.swingwebpanel.dom.MouseEvent mouse(String type, double x, double y, int buttons) {
        org.duckdns.hjow.swingwebpanel.dom.MouseEvent e = new org.duckdns.hjow.swingwebpanel.dom.MouseEvent(type, true, true);
        e.setCoordinates(x, y, x, y, x, y, 0, 0);
        e.setButtons(0, buttons);
        return e;
    }

    /**
     * Checks a color well: the color that the chooser gives becomes the value and fires <code>input</code> and <code>change</code>, and a
     * cancelled chooser changes nothing.
     * <p>
     * 색 선택 단추를 확인한다: 선택기가 준 색이 값이 되어 <code>input</code> 과 <code>change</code> 가 발생하고, 취소하면 아무것도 바뀌지 않는다.
     *
     * @throws Exception on failure / 실패하면
     */
    public void testColorWell() throws Exception {
        final Fixture f = new Fixture();
        f.open(PAGE);
        ControlSnapshot c = f.view.getRenderedPage().getControl(f.el("col"));
        f.forgetEvents();
        f.pickedColor = null;
        click(f, "col", c.getX() + 5, c.getY() + 5, false, false);
        Check.equal("#000000", ((HtmlInputElement) f.el("col")).getValue(), "a cancelled chooser changes nothing");
        f.pickedColor = Integer.valueOf(0xFF8800);
        click(f, "col", c.getX() + 5, c.getY() + 5, false, false);
        Check.equal("#ff8800", ((HtmlInputElement) f.el("col")).getValue(), "the chosen color is the value");
        Check.equal(1, f.count("change:col"), "change was fired");
        until(f, "the swatch is drawn with the new color", new Condition() {
            public boolean holds() {
                return f.view.getRenderedPage().getControl(f.el("col")).getSwatch() == 0xFFFF8800;
            }
        });
    }

    /**
     * Waits for a condition.
     * <p>
     * 조건을 기다린다.
     *
     * @param f    the fixture / 고정 설정
     * @param what what is awaited / 기다리는 것
     * @param c    the condition / 조건
     * @throws Exception on failure / 실패하면
     */
    private static void until(Fixture f, String what, Condition c) throws Exception {
        FormControlIntegrationTest.until(what, c);
    }

    /**
     * Checks the arrow keys on radio buttons: they move to the next enabled button of the group, check it and fire <code>change</code>; the
     * disabled button is skipped and the group wraps around.
     * <p>
     * 라디오 단추의 화살표 키를 확인한다: 그룹의 다음 활성 단추로 옮기고, 체크하고, <code>change</code> 를 발생시킨다. 비활성 단추는 건너뛰고 그룹은 한 바퀴 돈다.
     *
     * @throws Exception on failure / 실패하면
     */
    public void testRadioArrowKeys() throws Exception {
        final Fixture f = new Fixture();
        f.open(PAGE);
        f.focus("r1");
        f.forgetEvents();
        key(f, "ArrowDown");
        Check.isTrue(((HtmlInputElement) f.el("r2")).isChecked(), "the next radio button is checked");
        Check.isFalse(((HtmlInputElement) f.el("r1")).isChecked(), "and the first one is not");
        Check.equal(1, f.count("change:r2"), "change was fired on the new button");
        key(f, "ArrowDown");
        Check.isTrue(((HtmlInputElement) f.el("r4")).isChecked(), "the disabled button is skipped");
        key(f, "ArrowDown");
        Check.isTrue(((HtmlInputElement) f.el("r1")).isChecked(), "the group wraps around");
        key(f, "ArrowUp");
        Check.isTrue(((HtmlInputElement) f.el("r4")).isChecked(), "ArrowUp goes backwards");
        Check.equal(r4Focus(f), "r4", "and the focus follows");
    }

    /**
     * Returns the id of the element that has the DOM focus.
     * <p>
     * DOM 포커스를 가진 요소의 id 를 반환한다.
     *
     * @param f the fixture / 고정 설정
     * @return the id / id
     */
    private static String r4Focus(Fixture f) {
        Element e = org.duckdns.hjow.swingwebpanel.dom.FocusManager.getFocused(f.document());
        return e == null ? null : e.getAttribute("id");
    }
}
