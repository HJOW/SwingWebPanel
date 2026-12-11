package org.duckdns.hjow.swingwebpanel.dom.html;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;

/** Assigns one Alt+Shift shortcut to each eligible declaration in a document.
 * 문서의 접근 키 선언에 각각 Alt+Shift 단축키 하나를 할당한다. */
public final class AccessKeys {

    /** A previously assigned key and the exact attribute that supplied it. / 이미 할당한 키와 그 키를 지정한 원래 속성 값. */
    private static final class Binding {
        /** The source attribute, copied verbatim. / 그대로 복사한 원래 속성 값. */
        final String source;
        /** The keyboard key in uppercase ASCII. / 대문자 ASCII 키. */
        final Character key;

        /** Keeps the first assignment stable across other mutations. / 다른 DOM 변경에도 최초 할당을 유지한다.
         * @param source declaration value / 선언 값
         * @param key assigned key / 할당한 키 */
        Binding(String source, Character key) {
            this.source = source;
            this.key = key;
        }
    }

    /** Document whose tree supplies the declarations. / 선언을 찾을 트리를 소유하는 문서. */
    private final Document document;
    /** Mutation level last examined. / 마지막으로 검사한 변경 버전. */
    private long version = -1;
    /** Assigned key for each element that still declares a shortcut. / 단축키를 계속 선언하는 요소별 할당 키. */
    private Map<Element, Binding> bindings = new IdentityHashMap<Element, Binding>();
    /** Element that reserved each shortcut. / 각 단축키를 할당받은 요소. */
    private Map<Character, Element> owners = new HashMap<Character, Element>();

    /** Creates an assignment table for an owning document. / 소유 문서의 접근 키 할당표를 만든다.
     * @param document owning document / 소유 문서 */
    public AccessKeys(Document document) {
        this.document = document;
    }

    /** Returns the assigned access-key label. / 할당받은 접근 키 레이블을 반환한다.
     * @param element element whose label is read / 레이블을 읽을 요소
     * @return shortcut label, empty when unassigned / 단축키 레이블. 할당되지 않았으면 빈 문자열 */
    public String label(Element element) {
        refresh();
        Binding binding = bindings.get(element);
        return binding == null ? "" : "Alt+Shift+" + binding.key;
    }

    /** Checks for a keyboard assignment without building its displayed name. / 표시 이름을 만들지 않고 키보드 할당 여부를 확인한다.
     * @param element element to check / 검사하는 요소
     * @return whether it has an assigned key / 할당된 키가 있는지 여부 */
    public boolean hasAssignment(Element element) {
        refresh();
        return bindings.containsKey(element);
    }

    /** Finds the element that is still available for the given keyboard key. / 지정한 키로 여전히 접근할 수 있는 요소를 찾는다.
     * @param key ASCII letter or digit / ASCII 문자 또는 숫자
     * @return current target or null / 현재 대상 또는 null */
    public Element target(char key) {
        refresh();
        Element element = owners.get(Character.valueOf(canonical(key)));
        if (element == null || !available(element)) {
            return null;
        }
        Element action = LegacyContextMenu.commandTarget(element);
        return action == element || available(action) ? action : null;
    }

    /** Returns whether the current document state permits invoking a declaration.
     * 현재 문서 상태에서 해당 선언을 실행할 수 있는지 반환한다.
     * @param element declared element / 선언을 가진 요소
     * @return whether it is accessible now / 지금 접근할 수 있는지 여부 */
    private static boolean available(Element element) {
        if (!element.isConnected() || DialogState.blocks(element)
                || element instanceof HtmlListedElement && ((HtmlListedElement) element).isDisabled()) {
            return false;
        }
        String name = element.getLocalName();
        if ("input".equals(name) && "hidden".equalsIgnoreCase(element.getAttribute("type"))
                || ("command".equals(name) || "menuitem".equals(name)) && element.hasAttribute("disabled")) {
            return false;
        }
        // 숨겨졌거나 inert인 조상은 하위 선언의 단축키도 일시적으로 막는다.
        for (Element ancestor = element; ancestor != null; ancestor = ancestor.getParentElement()) {
            if (ancestor.hasAttribute("hidden") || ancestor.hasAttribute("inert")) {
                return false;
            }
        }
        return true;
    }

    /** Preserves valid reservations and assigns remaining candidates in tree order.
     * 유효한 할당을 유지하고 나머지 후보를 트리 순서대로 할당한다. */
    private void refresh() {
        long current = document.getMutationVersion();
        if (version == current) {
            return;
        }
        Map<Element, Binding> nextBindings = new IdentityHashMap<Element, Binding>();
        Map<Character, Element> nextOwners = new HashMap<Character, Element>();
        List<Element> pending = new ArrayList<Element>();
        // 이미 할당된 키를 먼저 보존하므로 뒤에서 추가한 요소가 기존 단축키를 가로채지 않는다.
        for (Node node = document.getFirstChild(); node != null; node = Node.nextInTree(node, document)) {
            if (!(node instanceof Element)) {
                continue;
            }
            Element element = (Element) node;
            if (!Namespaces.HTML.equals(element.getNamespaceURI())) {
                continue;
            }
            String source = element.getAttributeNS(null, "accesskey");
            if (source == null || source.length() == 0) {
                continue;
            }
            Binding old = bindings.get(element);
            if (old != null && source.equals(old.source)) {
                nextBindings.put(element, old);
                nextOwners.put(old.key, element);
            } else {
                pending.add(element);
            }
        }
        // 아직 키가 없는 요소에는 사용 가능한 첫 번째 토큰을 할당한다.
        for (Element element : pending) {
            String source = element.getAttributeNS(null, "accesskey");
            Character key = firstFreeKey(source, nextOwners);
            if (key != null) {
                nextOwners.put(key, element);
                nextBindings.put(element, new Binding(source, key));
            }
        }
        bindings = nextBindings;
        owners = nextOwners;
        version = current;
    }

    /** Finds the first single-character token present on the supported keyboard.
     * 단일 문자 토큰 중 지원하는 키보드에 있으며 비어 있는 첫 키를 찾는다.
     * @param value declared ordered tokens / 선언한 순서의 토큰
     * @param used keys already assigned / 이미 할당한 키
     * @return an available key or null / 사용할 수 있는 키 또는 null */
    private static Character firstFreeKey(String value, Map<Character, Element> used) {
        int end = 0;
        // HTML의 ASCII 공백을 건너뛰고 토큰의 범위를 찾는다.
        while (end < value.length()) {
            if (Namespaces.isAsciiWhitespace(value.charAt(end))) {
                end++;
                continue;
            }
            int start = end;
            // 다음 ASCII 공백 또는 값의 끝까지 현재 토큰을 읽는다.
            while (end < value.length() && !Namespaces.isAsciiWhitespace(value.charAt(end))) {
                end++;
            }
            int codePoint = value.codePointAt(start);
            if (end - start != Character.charCount(codePoint) || codePoint > 0x7f) {
                continue;
            }
            char letterOrDigit = canonical((char) codePoint);
            if (letterOrDigit != 0) {
                Character key = Character.valueOf(letterOrDigit);
                if (!used.containsKey(key)) {
                    return key;
                }
            }
        }
        return null;
    }

    /** Maps a physical alphanumeric key to its displayed form. / 알파벳 또는 숫자 키를 표시 형식으로 바꾼다.
     * @param key supplied key / 받은 키
     * @return uppercase ASCII letter or digit, or zero / 대문자 ASCII 문자나 숫자 또는 0 */
    private static char canonical(char key) {
        if (key >= 'a' && key <= 'z') {
            return (char) (key - 'a' + 'A');
        }
        return key >= 'A' && key <= 'Z' || key >= '0' && key <= '9' ? key : 0;
    }
}
