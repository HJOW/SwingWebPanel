package org.duckdns.hjow.swingwebpanel.dom.html;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.DocumentFragment;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventListener;
import org.duckdns.hjow.swingwebpanel.dom.MouseEvent;
import org.duckdns.hjow.swingwebpanel.dom.html.LegacyContextMenu.Entry;
import org.duckdns.hjow.swingwebpanel.dom.html.LegacyContextMenu.Kind;
import org.duckdns.hjow.swingwebpanel.html.HtmlParser;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests the context menu's tree association and fixed presentation. / 컨텍스트 메뉴의 트리 연결과 고정 표시 내용을 시험한다. */
public class LegacyContextMenuTest {

    /** Creates the suite. / 스위트를 만든다. */
    public LegacyContextMenuTest() {
    }

    /** Checks duplicate IDs, invalid types, missing values and separate document trees. / 중복 ID, 잘못된 타입, 기본값과 서로 다른 트리를 검사한다. */
    public void testAssignedMenu() {
        Document doc = HtmlParser.parseDocument("<!doctype html><div id=dupe></div><menu id=dupe type=context></menu>"
                + "<menu id=toolbar type=toolbar></menu><menu id=ancestor type=PoPuP></menu><menu id=plain></menu>"
                + "<div contextmenu=ancestor><span id=x contextmenu=dupe></span><span id=y contextmenu=toolbar></span>"
                + "<span id=z contextmenu=plain></span></div><p id=none contextmenu='wrong'></p>");
        Check.same(doc.getElementById("ancestor"), LegacyContextMenu.assignedMenu(doc.getElementById("x")), "a duplicate uses the first node, then tries the parent");
        Check.same(doc.getElementById("ancestor"), LegacyContextMenu.assignedMenu(doc.getElementById("y")), "an older toolbar is not a popup");
        Check.same(doc.getElementById("plain"), LegacyContextMenu.assignedMenu(doc.getElementById("z")), "an omitted menu type has the legacy popup default");
        Check.isNull(LegacyContextMenu.assignedMenu(doc.getElementById("none")), "unresolved id has no menu");
        DocumentFragment fragment = doc.createDocumentFragment();
        Element detached = doc.createElement("a");
        detached.setAttribute("contextmenu", "ancestor");
        fragment.appendChild(detached);
        Check.isNull(LegacyContextMenu.assignedMenu(detached), "a detached fragment cannot use the document's menu");
        Element sameTree = doc.createElement("menu");
        sameTree.setAttribute("id", "ancestor");
        fragment.appendChild(sameTree);
        Check.same(sameTree, LegacyContextMenu.assignedMenu(detached), "a matching menu in the same fragment is found");
    }

    /** Checks immutable entry facets, submenu labels, flattening and separator cleanup. / 불변 항목의 속성, 하위 메뉴 이름, 그룹 펼치기와 구분선 정리를 검사한다. */
    public void testSnapshot() {
        Document doc = HtmlParser.parseDocument("<!doctype html><menu id=m type=context><hr>"
                + "<menuitem id=toggle type=checkbox label='Toggle' checked default title='Hint' icon='a.png'></menuitem><hr><hr>"
                + "<menuitem hidden label='Invisible'></menuitem><menuitem label=''></menuitem>"
                + "<menu inert><menuitem type=RADIO label='Choice'></menuitem></menu>"
                + "<menu label='More'><hr><menuitem label='Open' disabled></menuitem><hr></menu>"
                + "<menu label=''><menuitem label='Invisible group'></menuitem></menu><hr></menu>");
        List<Entry> entries = LegacyContextMenu.snapshot(doc.getElementById("m"));
        Check.equal(5, entries.size(), "one check, one radio and one submenu with separators between them");
        Entry toggle = entries.get(0);
        Check.equal(Kind.CHECKBOX, toggle.getKind(), "checkbox kind");
        Check.equal("Toggle", toggle.getLabel(), "label");
        Check.equal("Hint", toggle.getTitle(), "tooltip");
        Check.equal("a.png", toggle.getIcon(), "icon source");
        Check.isTrue(toggle.isDefaultCommand() && toggle.isChecked(), "default mark and checked state");
        Check.equal(Kind.SEPARATOR, entries.get(1).getKind(), "adjacent separators collapse");
        Check.equal(Kind.RADIO, entries.get(2).getKind(), "unnamed menu is flattened");
        Check.isTrue(entries.get(2).isDisabled(), "inert ancestor disables the radio command");
        Check.equal(Kind.SEPARATOR, entries.get(3).getKind(), "the flattened group ends with a separator");
        Entry more = entries.get(4);
        Check.equal(Kind.SUBMENU, more.getKind(), "labeled menu is nested");
        Check.equal("More", more.getLabel(), "submenu label");
        Check.equal(1, more.getChildren().size(), "submenus drop their leading and trailing separators");
        Check.isTrue(more.getChildren().get(0).isDisabled(), "the nested command has its own disabled state");
        Element live = doc.getElementById("toggle");
        live.removeAttribute("checked");
        live.setAttribute("label", "Changed");
        Check.same(live, toggle.getCommand(), "activation can still validate the live target");
        Check.equal("Toggle", toggle.getLabel(), "the visible label remains fixed");
        Check.isTrue(toggle.isChecked(), "the visible checkmark remains fixed");
        try {
            entries.clear();
            Check.fail("the menu view should be immutable");
        } catch (UnsupportedOperationException expected) {
            // DOM이 바뀔 때까지 공개 목록 자체가 바뀔 수 없는지 확인했다.
        }
    }

    /** Handles links, buttons and the transparent list and label wrappers of the historical menu.
     * 옛 메뉴의 링크, 단추와 목록·레이블 투명 래퍼를 처리한다. */
    public void testHistoricalLinkAndButtonFacets() {
        Document doc = HtmlParser.parseDocument("<!doctype html><div id=subject contextmenu=old></div>"
                + "<menu id=old type=context><li><a id=link href=/next title=Hint><img src=first.png><img src=later.png>Go</a></li>"
                + "<label><button id=button disabled>Run</button></label><div><a href=/ignored>Ignored</a></div><li hidden><button>Hidden</button></li></menu>"
                + "<menu id=plain><a href=/ignored>Ignored</a><menuitem label=Modern></menu>");
        Element menu = doc.getElementById("old");
        Element subject = doc.getElementById("subject");
        Element link = doc.getElementById("link");
        Element button = doc.getElementById("button");
        List<Entry> entries = LegacyContextMenu.snapshot(menu);
        Check.equal(2, entries.size(), "only the recognized wrappers expose commands");
        Entry first = entries.get(0);
        Check.equal("Go", first.getLabel(), "link label comes from its text");
        Check.equal("Hint", first.getTitle(), "the native hint is copied");
        Check.equal("first.png", first.getIcon(), "the first descendant image supplies the icon");
        Check.isTrue(LegacyContextMenu.canActivate(menu, subject, link), "a wrapped link belongs to the popup");
        Check.isTrue(entries.get(1).isDisabled(), "the native button state is copied");
        Check.isFalse(LegacyContextMenu.canActivate(menu, subject, button), "disabled button cannot activate");
        button.removeAttribute("disabled");
        Check.isTrue(LegacyContextMenu.canActivate(menu, subject, button), "clearing disabled takes effect on selection");
        link.setAttribute("hidden", "");
        Check.isFalse(LegacyContextMenu.canActivate(menu, subject, link), "a newly hidden command cannot activate");
        Check.equal("Modern", LegacyContextMenu.snapshot(doc.getElementById("plain")).get(0).getLabel(),
                "the default menu form uses the HTML 5.1 item generator");
    }

    /** Checks activation ordering, related target and cancellation for a checkbox command.
     * 체크박스 명령의 활성화 순서와 관련 대상 및 취소를 확인한다. */
    public void testCheckboxActivation() {
        Document doc = HtmlParser.parseDocument("<!doctype html><div id=subject contextmenu=menu></div>"
                + "<menu type=context id=menu><menuitem id=toggle type=checkbox label=toggle></menu>");
        Element subject = doc.getElementById("subject");
        Element menu = doc.getElementById("menu");
        final Element toggle = doc.getElementById("toggle");
        final List<String> checkedBefore = new ArrayList<String>();
        final List<MouseEvent> clicks = new ArrayList<MouseEvent>();
        final boolean[] cancel = { false };
        toggle.addEventListener("click", new EventListener() {
            /** Captures the event and optionally cancels activation. / 이벤트를 기록하고 선택적으로 활성화를 취소한다. */
            public void handleEvent(Event e) {
                clicks.add((MouseEvent) e);
                checkedBefore.add(toggle.getAttributeNS(null, "checked"));
                if (cancel[0]) {
                    e.preventDefault();
                }
            }
        }, false);
        Check.isTrue(LegacyContextMenu.activate(menu, subject, toggle), "a user can choose the enabled checkbox");
        Check.isTrue(clicks.get(0).isTrusted(), "the menu selection is trusted");
        Check.same(subject, clicks.get(0).getRelatedTarget(), "click relates to the menu subject");
        Check.isNull(checkedBefore.get(0), "the listener sees the state before the default action");
        Check.equal("checked", toggle.getAttributeNS(null, "checked"), "the uncanceled action checks the command");
        cancel[0] = true;
        Check.isFalse(LegacyContextMenu.activate(menu, subject, toggle), "cancel suppresses the action");
        Check.isTrue(toggle.hasAttribute("checked"), "canceled action preserves the checked state");
        cancel[0] = false;
        Check.isTrue(LegacyContextMenu.activate(menu, subject, toggle), "the next uncanceled activation works");
        Check.isFalse(toggle.hasAttribute("checked"), "the checkbox toggles back");
        toggle.dispatchEvent(new MouseEvent("click", true, true));
        Check.isFalse(toggle.hasAttribute("checked"), "a directly dispatched event does not select the command");
        toggle.setAttribute("disabled", "");
        Check.isFalse(LegacyContextMenu.activate(menu, subject, toggle), "disabled commands are ignored before dispatch");
        Check.equal(4, clicks.size(), "disabled activation sent no click");
    }

    /** Checks radio grouping by sibling parent and exact group name, and rejects stale entries.
     * 라디오 그룹의 형제 범위와 이름 일치를 검사하고 오래된 항목을 거부한다. */
    public void testRadioActivationAndStaleCommand() {
        Document doc = HtmlParser.parseDocument("<!doctype html><div id=subject contextmenu=menu></div>"
                + "<menu type=context id=menu><menuitem id=old type=radio radiogroup=g label=old checked>"
                + "<menuitem id=new type=radio radiogroup=g label=new><menuitem id=other type=radio radiogroup=G label=other checked>"
                + "<menu label=sub><menuitem id=nested type=radio radiogroup=g label=nested checked></menu></menu>");
        Element subject = doc.getElementById("subject");
        Element menu = doc.getElementById("menu");
        Element choice = doc.getElementById("new");
        Check.isTrue(LegacyContextMenu.activate(menu, subject, choice), "the new radio is selected");
        Check.isTrue(choice.hasAttribute("checked"), "radio is checked");
        Check.isFalse(doc.getElementById("old").hasAttribute("checked"), "only the matching sibling is unchecked");
        Check.isTrue(doc.getElementById("other").hasAttribute("checked"), "group names are case-sensitive");
        Check.isTrue(doc.getElementById("nested").hasAttribute("checked"), "the nested group's selection is independent");
        menu.getParentNode().removeChild(menu);
        Check.isFalse(LegacyContextMenu.activate(menu, subject, choice), "a command from a removed popup is stale");
    }
}
