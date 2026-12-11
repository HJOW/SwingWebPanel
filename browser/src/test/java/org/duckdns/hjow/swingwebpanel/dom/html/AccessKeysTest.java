package org.duckdns.hjow.swingwebpanel.dom.html;

import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.html.HtmlParser;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks stable access-key assignment and the current ability to invoke a shortcut.
 * 접근 키의 안정적인 할당과 현재 단축키를 실행할 수 있는지 검사한다. */
public final class AccessKeysTest {

    /** Creates the access-key test suite. / 접근 키 시험 모음을 만든다. */
    public AccessKeysTest() {
    }

    /** Tries fallback tokens, avoids duplicate physical keys, and keeps existing assignments on insertion.
     * 대체 토큰을 시도하고 물리 키 중복을 피하면서 새 요소 삽입 때 기존 할당을 유지한다. */
    public void testOrderedStableAssignments() {
        Document doc = HtmlParser.parseDocument("<!doctype html><div id=group><button id=a accesskey='long &#x1f680;&#9;q'>A</button>"
                + "<button id=b accesskey='Q 7'>B</button><button id=c accesskey='q Q'>C</button></div>"
                + "<svg><a id=s accesskey=z></a></svg>");
        Element group = doc.getElementById("group");
        Element first = doc.getElementById("a");
        Element second = doc.getElementById("b");
        Element waiting = doc.getElementById("c");
        AccessKeys keys = doc.getAccessKeys();
        Check.equal("Alt+Shift+Q", keys.label(first), "skip long and unsupported supplementary tokens");
        Check.equal("Alt+Shift+7", keys.label(second), "case variants share one physical key and the next token is used");
        Check.equal("", keys.label(waiting), "no free supported token");
        Check.equal("", keys.label(doc.getElementById("s")), "the HTML attribute does not apply to SVG nodes");
        Element added = doc.createElement("button");
        added.setAttribute("accesskey", "q x");
        group.insertBefore(added, first);
        Check.equal("Alt+Shift+X", keys.label(added), "a newer element cannot take an existing shortcut");
        group.removeChild(first);
        Check.equal("", keys.label(first), "detached element has no document assignment");
        Check.same(waiting, keys.target('q'), "an unassigned element can reserve the released shortcut");
        Check.equal("Alt+Shift+7", keys.label(second), "the previous fallback stays assigned after a key is freed");
        second.setAttribute("accesskey", "K");
        Check.isNull(keys.target('7'), "attribute changes release the previous shortcut");
        Check.same(second, keys.target('k'), "the new attribute updates the shortcut");
    }

    /** Preserves a label while the element is disabled, hidden, inert or outside a modal.
     * 비활성, 숨김, inert 또는 모달 밖인 동안에도 할당된 레이블은 유지한다. */
    public void testUnavailableTargets() {
        Document doc = HtmlParser.parseDocument("<!doctype html><fieldset disabled><legend><button id=legend accesskey=l>Legend</button></legend>"
                + "<button id=button accesskey=b>Button</button></fieldset><div hidden><a accesskey=h href=#>Hidden link</a></div>"
                + "<div inert><button accesskey=i>Inert</button></div><input type=hidden accesskey=x>"
                + "<command id=command accesskey=r disabled label=Old><dialog id=modal><button id=inside accesskey=m>Modal</button></dialog>");
        AccessKeys keys = doc.getAccessKeys();
        Element button = doc.getElementById("button");
        Check.same(doc.getElementById("legend"), keys.target('l'), "a first legend is exempt from fieldset disabling");
        Check.equal("Alt+Shift+B", keys.label(button), "temporary unavailability preserves the allocation");
        Check.isNull(keys.target('b'), "disabled fieldset");
        Check.isNull(keys.target('h'), "hidden ancestor");
        Check.isNull(keys.target('i'), "inert ancestor");
        Check.isNull(keys.target('x'), "hidden input");
        Check.isNull(keys.target('r'), "disabled historical command");
        doc.getElementById("command").removeAttribute("disabled");
        Check.same(doc.getElementById("command"), keys.target('r'), "historical command can use an access key when enabled");
        Element dialog = doc.getElementById("modal");
        dialog.setAttribute("open", "");
        doc.addToTopLayer(dialog);
        Check.isNull(keys.target('l'), "modal excludes commands from the rest of the page");
        Check.same(doc.getElementById("inside"), keys.target('m'), "modal permits its own shortcut");
    }
}
