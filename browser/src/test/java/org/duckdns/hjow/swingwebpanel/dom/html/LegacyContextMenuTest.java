package org.duckdns.hjow.swingwebpanel.dom.html;

import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.DocumentFragment;
import org.duckdns.hjow.swingwebpanel.dom.Element;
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
}
