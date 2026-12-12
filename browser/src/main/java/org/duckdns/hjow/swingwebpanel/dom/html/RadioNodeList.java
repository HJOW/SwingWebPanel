package org.duckdns.hjow.swingwebpanel.dom.html;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.dom.NodeList;

/**
 * The <code>RadioNodeList</code> (HTML5 2014 §2.7.2.2): the live list of the controls of a form or fieldset that share an id or name. Its
 * <code>value</code> is the value of the checked radio button of the list (and setting it checks the radio button with that value).
 * <p>
 * <code>RadioNodeList</code>: form 또는 fieldset에서 id나 name을 공유하는 컨트롤의 라이브 목록. <code>value</code>는 목록에서 체크된 라디오 버튼의 값이며(값을 지정하면 그 값을 가진
 * 라디오 버튼을 체크한다).
 */
public final class RadioNodeList implements NodeList {

    /** The cached elements of the named view. / 이름 조회의 캐시된 요소. */
    private final FormElementList members;

    /**
     * Creates the list.
     * <p>
     * 목록을 만든다.
     *
     * @param owner the form or fieldset / form 또는 fieldset
     * @param controls the collection to filter / 필터링할 컬렉션
     * @param name the shared name or id / 공유하는 name 또는 id
     */
    RadioNodeList(HtmlControl owner, final FormControlsCollection controls, final String name) {
        members = new FormElementList(owner) {
            /** Computes the current controls with this name. / 이 이름에 해당하는 현재 컨트롤을 계산한다.
             * @return the matching controls / 일치하는 컨트롤 */
            protected List<Element> compute() {
                return controls.matches(name);
            }
        };
    }

    /** Returns how many controls have the shared name or id. / 이름 또는 id가 일치하는 컨트롤 수를 반환한다.
     * @return the live list length / 라이브 목록 길이 */
    public int getLength() {
        return members.getLength();
    }

    /** Returns a control by index. / 인덱스로 컨트롤을 반환한다.
     * @param index the zero-based index / 0 기반 인덱스
     * @return the control or null / 컨트롤 또는 null */
    public Element item(int index) {
        return members.item(index);
    }

    /** Returns the current matched nodes as a snapshot. / 현재 일치하는 노드의 스냅샷을 반환한다.
     * @return the matching nodes / 일치하는 노드 */
    public List<Node> toList() {
        return new ArrayList<Node>(members.current());
    }

    /**
     * Returns the <code>value</code> IDL attribute: the explicit value of the first checked radio button, or the empty string.
     * <p>
     * <code>value</code> IDL 속성을 반환한다: 목록에서 처음 체크된 라디오 버튼에 명시된 값. 없으면 빈 문자열.
     *
     * @return the value / 값
     */
    public String getValue() {
        List<Element> l = members.current();
        // 라디오 버튼 중 체크된 첫 번째의 값을 찾는다.
        for (int i = 0; i < l.size(); i++) {
            Element e = l.get(i);
            if (e instanceof HtmlInputElement && ((HtmlInputElement) e).kind() == InputKinds.RADIO && ((HtmlInputElement) e).isChecked()) {
                String value = e.getAttribute("value");
                return value == null ? "" : value;
            }
        }
        return "";
    }

    /**
     * Sets <code>value</code>: checks the first radio button whose explicit value equals the given value.
     * <p>
     * <code>value</code>를 지정한다: 명시된 값이 같은 첫 라디오 버튼을 체크한다.
     *
     * @param value the value / 값
     */
    public void setValue(String value) {
        List<Element> l = members.current();
        // 값이 같은 첫 라디오 버튼을 체크한다.
        for (int i = 0; i < l.size(); i++) {
            Element e = l.get(i);
            if (e instanceof HtmlInputElement && ((HtmlInputElement) e).kind() == InputKinds.RADIO && value.equals(e.getAttribute("value"))) {
                ((HtmlInputElement) e).setChecked(true);
                return;
            }
        }
    }
}
