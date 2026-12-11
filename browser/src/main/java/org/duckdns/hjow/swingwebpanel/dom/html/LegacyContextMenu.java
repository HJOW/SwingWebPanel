package org.duckdns.hjow.swingwebpanel.dom.html;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.DocumentFragment;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.MouseEvent;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Resolves the old HTML context-menu association and snapshots its visible entries.
 * 옛 HTML 컨텍스트 메뉴의 연결을 찾아 표시할 항목을 스냅샷으로 만든다. */
public final class LegacyContextMenu {

    /** Maximum nested menu depth used while processing page markup. / 페이지 마크업을 처리할 때 허용할 최대 메뉴 깊이. */
    private static final int MAX_DEPTH = 128;

    /** A reusable separator that carries no association with a document. / 문서와 연결되지 않은 재사용 구분선. */
    private static final Entry SEPARATOR = new Entry(Kind.SEPARATOR, null, null, null);

    /** Indicates how Swing can present an entry. / Swing에서 항목을 표시하는 방식을 나타낸다. */
    public enum Kind {
        /** Executes one command. / 명령 하나를 실행한다. */
        COMMAND,
        /** Toggles a checkmark. / 체크 표시를 전환한다. */
        CHECKBOX,
        /** Selects a choice in a group. / 그룹에서 선택지 하나를 고른다. */
        RADIO,
        /** Divides two command groups. / 두 명령 그룹을 구분한다. */
        SEPARATOR,
        /** Opens a group with its own label. / 자체 이름이 있는 그룹을 연다. */
        SUBMENU
    }

    /** A display snapshot of one menu entry, retaining its command element for later selection.
     * 나중의 선택을 위해 명령 요소를 담는 메뉴 항목 하나의 표시 스냅샷이다. */
    public static final class Entry {
        /** The presentation kind. / 표시 종류. */
        private final Kind kind;
        /** The visible label or null for a separator. / 표시 이름. 구분선은 null. */
        private final String label;
        /** The command's tooltip or null. / 명령 설명. 없으면 null. */
        private final String title;
        /** The command's icon source or null. / 명령 아이콘 출처. 없으면 null. */
        private final String icon;
        /** The current display checkmark. / 표시할 체크 상태. */
        private final boolean checked;
        /** Whether the displayed command is disabled. / 표시할 명령이 비활성인지 여부. */
        private final boolean disabled;
        /** Whether the author marked this as the default command. / 작성자가 기본 명령으로 표시했는지 여부. */
        private final boolean defaultCommand;
        /** The live command or submenu element, or null for a separator. / 실제 명령이나 하위 메뉴 요소. 구분선은 null. */
        private final Element element;
        /** Immutable entries of a submenu, empty for other kinds. / 하위 메뉴의 불변 항목. 그 밖에는 빈 목록. */
        private final List<Entry> children;

        /** Copies the facets of a displayed item. / 표시할 항목의 속성을 복사한다.
         * @param kind display kind / 표시 종류
         * @param name label or null / 표시 이름 또는 null
         * @param element command or submenu element, or null / 명령이나 하위 메뉴 요소 또는 null
         * @param children submenu contents or null / 하위 메뉴 내용 또는 null */
        private Entry(Kind kind, String name, Element element, List<Entry> children) {
            this.kind = kind;
            this.label = name;
            this.element = element;
            this.children = children == null ? Collections.<Entry>emptyList() : children;
            Element command = getCommand();
            this.title = command == null ? null : command.getAttributeNS(null, "title");
            this.icon = command == null ? null : commandIcon(command);
            this.checked = (kind == Kind.CHECKBOX || kind == Kind.RADIO) && commandChecked(command);
            this.disabled = command != null && LegacyContextMenu.isDisabled(command);
            this.defaultCommand = command != null && command.hasAttributeNS(null, "default");
        }

        /** Returns the presentation kind. / 표시 종류를 반환한다.
         * @return the kind / 종류 */
        public Kind getKind() {
            return kind;
        }

        /** Returns the visible label. / 표시할 이름을 반환한다.
         * @return label, or null for a separator / 이름. 구분선이면 null */
        public String getLabel() {
            return label;
        }

        /** Returns the tooltip of the command. / 명령 설명을 반환한다.
         * @return tooltip or null / 명령 설명 또는 null */
        public String getTitle() {
            return title;
        }

        /** Returns the icon attribute as supplied by the author. / 작성자가 지정한 아이콘 속성 값을 반환한다.
         * @return icon source or null / 아이콘 출처 또는 null */
        public String getIcon() {
            return icon;
        }

        /** Returns the copied check state. / 복사한 체크 상태를 반환한다.
         * @return whether the entry is checked / 체크했는지 여부 */
        public boolean isChecked() {
            return checked;
        }

        /** Returns the copied disabled state. / 복사한 비활성 상태를 반환한다.
         * @return whether the entry is disabled / 비활성인지 여부 */
        public boolean isDisabled() {
            return disabled;
        }

        /** Returns whether to highlight the default command. / 기본 명령을 강조할지 반환한다.
         * @return whether this is the default command / 기본 명령인지 여부 */
        public boolean isDefaultCommand() {
            return defaultCommand;
        }

        /** Returns the live command element. / 실제 명령 요소를 반환한다.
         * @return element or null for a group or separator / 요소. 하위 메뉴와 구분선은 null */
        public Element getCommand() {
            return kind == Kind.SUBMENU ? null : element;
        }

        /** Returns the element used to lay out the command or submenu as a toolbar box.
         * 명령이나 하위 메뉴를 도구 모음 상자로 배치할 때 사용하는 요소를 반환한다.
         * @return originating element or null for a separator / 기원 요소. 구분선이면 null */
        public Element getElement() {
            return element;
        }

        /** Returns the fixed contents of a submenu. / 하위 메뉴의 고정된 내용을 반환한다.
         * @return immutable list, empty for an entry with no children / 불변 목록. 자식이 없으면 빈 목록 */
        public List<Entry> getChildren() {
            return children;
        }
    }

    /** Static HTML helpers only. / 정적 HTML 도우미 전용이다. */
    private LegacyContextMenu() {
    }

    /** Finds the nearest valid association in the subject's own DOM tree. / 대상 자체의 DOM 트리에서 가장 가까운 유효한 연결을 찾는다.
     * @param subject element at which the menu was requested / 메뉴를 요청한 요소
     * @return assigned popup menu or null / 연결된 팝업 메뉴 또는 null */
    public static Element assignedMenu(Element subject) {
        Node root = subject.getRootNode();
        // 잘못된 참조를 만나면 대상의 조상에서 계속 찾는다.
        for (Element element = subject; element != null; element = element.getParentElement()) {
            String id = element.getAttributeNS(null, "contextmenu");
            if (id == null || id.length() == 0) {
                continue;
            }
            Element menu = elementById(root, id);
            if (isPopupMenu(menu)) {
                return menu;
            }
        }
        return null;
    }

    /** Whether an HTML menu declares a popup or uses the legacy default. / HTML 메뉴가 팝업을 선언하거나 옛 기본값을 쓰는지 여부.
     * @param element possible menu / 메뉴 후보
     * @return whether it represents a popup when referenced / 참조할 때 팝업을 나타내는지 여부 */
    public static boolean isPopupMenu(Element element) {
        return isMenu(element) && "context".equals(menuType(element));
    }

    /** Checks whether the node has the historical HTML menu interface. / 노드가 옛 HTML 메뉴 인터페이스인지 검사한다.
     * @param element possible menu / 메뉴 후보
     * @return whether it is an HTML menu / HTML 메뉴인지 여부 */
    public static boolean isMenu(Element element) {
        return is(element, "menu");
    }

    /** Checks whether the node has the historical HTML menuitem interface. / 노드가 옛 HTML 메뉴 항목 인터페이스인지 검사한다.
     * @param element possible menuitem / 메뉴 항목 후보
     * @return whether it is an HTML menuitem / HTML 메뉴 항목인지 여부 */
    public static boolean isMenuItem(Element element) {
        return is(element, "menuitem");
    }

    /** Checks whether the node is the command element of HTML5 Last Call. / HTML5 Last Call의 명령 요소인지 확인한다.
     * @param element possible command / 명령 후보
     * @return whether it is an HTML command / HTML command인지 여부 */
    public static boolean isHistoricalCommand(Element element) {
        return is(element, "command");
    }

    /** Checks whether the element represents a historical toolbar. / 요소가 옛 도구 모음을 나타내는지 검사한다.
     * @param element possible toolbar / 도구 모음 후보
     * @return whether it is a toolbar menu / 도구 모음 메뉴인지 여부 */
    public static boolean isToolbar(Element element) {
        return isMenu(element) && "toolbar".equals(menuType(element));
    }

    /** Checks for a named command that belongs to an on-page legacy toolbar.
     * 페이지 안의 옛 도구 모음에 속한 이름 있는 명령인지 검사한다.
     * @param element potential command / 명령 후보
     * @return whether the element is rendered as a toolbar command / 도구 모음 명령으로 표시하는지 여부 */
    public static boolean isToolbarCommand(Element element) {
        if (!isCommand(element) || element.hasAttributeNS(null, "hidden")) {
            return false;
        }
        String label = element.getAttributeNS(null, "label");
        return label != null && label.length() != 0 && toolbarOf(element) != null;
    }

    /** Checks for a labelled submenu exposed as a toolbar control. / 도구 모음 컨트롤로 표시할 이름 있는 하위 메뉴인지 검사한다.
     * @param element possible submenu / 하위 메뉴 후보
     * @return whether the toolbar can open it / 도구 모음에서 열 수 있는지 여부 */
    public static boolean isToolbarPopup(Element element) {
        if (!(isMenu(element) || is(element, "optgroup")) || element.hasAttributeNS(null, "hidden")) {
            return false;
        }
        String label = element.getAttributeNS(null, "label");
        return label != null && label.length() != 0 && toolbarOf(element) != null;
    }

    /** Checks for an option or toggle exposed as its own toolbar control. / 도구 모음 컨트롤로 직접 표시되는 선택지 또는 토글인지 검사한다.
     * @param element possible choice / 선택지 후보
     * @return whether it is a toolbar option / 도구 모음 선택지인지 여부 */
    public static boolean isToolbarChoice(Element element) {
        if (!(element instanceof HtmlInputElement || element instanceof HtmlOptionElement)
                || !isElementCommand(element) || element.hasAttributeNS(null, "hidden") || toolbarOf(element) == null) {
            return false;
        }
        Kind kind = commandKind(element);
        String label = commandLabel(element);
        return (kind == Kind.CHECKBOX || kind == Kind.RADIO) && label != null && label.length() != 0;
    }

    /** Returns the form choice name used in the toolbar. / 도구 모음의 폼 선택 이름을 반환한다.
     * @param choice visible toolbar option or toggle / 표시 중인 도구 모음 선택지 또는 토글
     * @return the name of the choice / 선택 이름 */
    public static String toolbarChoiceLabel(Element choice) {
        return commandLabel(choice);
    }

    /** Finds the toolbar ancestor through the historical transparent wrappers.
     * 옛 투명 래퍼를 따라 도구 모음 조상을 찾는다.
     * @param element command or submenu root / 명령 또는 하위 메뉴 요소
     * @return owning toolbar or null / 소유 도구 모음 또는 null */
    private static Element toolbarOf(Element element) {
        // 이름 있는 하위 메뉴는 별도 드롭다운을 소유하므로 직접·래퍼·이름 없는 그룹만 올라간다.
        for (Element parent = element.getParentElement(); parent != null; parent = parent.getParentElement()) {
            if (parent.hasAttributeNS(null, "hidden")) {
                break;
            }
            if (isToolbar(parent)) {
                return parent;
            }
            if (!isTransparentWrapper(parent) && !is(parent, "select")
                    && !(isMenu(parent) && !parent.hasAttributeNS(null, "label"))) {
                break;
            }
        }
        return null;
    }

    /** Applies the original command behavior to a click on its real toolbar box.
     * 실제 도구 모음 상자의 클릭에 원래 명령 동작을 적용한다.
     * @param command toolbar command / 도구 모음 명령
     * @param click existing pointer or keyboard click / 기존 포인터 또는 키보드 클릭 */
    public static void activateToolbarCommand(Element command, MouseEvent click) {
        if (!isToolbarCommand(command) || isDisabled(command)) {
            return;
        }
        boolean historical = isHistoricalCommand(command);
        if (historical) {
            applyState(command);
        }
        if (command.dispatchTrustedEvent(click) && !historical && isToolbarCommand(command) && !isDisabled(command)) {
            applyState(command);
        }
    }

    /** Returns the canonical reflected menu type, including known historical types. / 알려진 옛 타입을 포함해 정규화한 반영 메뉴 타입을 반환한다.
     * @param menu the menu element / 메뉴 요소
     * @return known type keyword or empty for an invalid value / 알려진 타입 키워드. 잘못된 값이면 빈 문자열 */
    public static String menuType(Element menu) {
        String type = menu.getAttributeNS(null, "type");
        if (type == null || "context".equalsIgnoreCase(type) || "popup".equalsIgnoreCase(type)) {
            return "context";
        }
        if ("toolbar".equalsIgnoreCase(type)) {
            return "toolbar";
        }
        return "list".equalsIgnoreCase(type) ? "list" : "";
    }

    /** Returns the canonical reflected menuitem or historical command type. / 정규화한 메뉴 항목 또는 옛 명령 타입을 반환한다.
     * @param item the menuitem or command element / 메뉴 항목 또는 명령 요소
     * @return known type keyword or empty for an invalid value / 알려진 타입 키워드. 잘못된 값이면 빈 문자열 */
    public static String itemType(Element item) {
        String type = item.getAttributeNS(null, "type");
        if (type == null || "command".equalsIgnoreCase(type)) {
            return "command";
        }
        if ("radio".equalsIgnoreCase(type)) {
            return "radio";
        }
        return "checkbox".equalsIgnoreCase(type) ? "checkbox" : "";
    }

    /** Reads the element-valued IDL reflection without ancestor lookup. / 조상 탐색 없이 요소를 값으로 갖는 IDL 반영값을 읽는다.
     * @param subject element whose attribute is reflected / 속성을 반영할 요소
     * @return the referenced HTML menu or null / 참조한 HTML 메뉴 또는 null */
    public static Element reflectedMenu(Element subject) {
        String id = subject.getAttributeNS(null, "contextmenu");
        Element candidate = id == null || id.length() == 0 ? null : elementById(subject.getRootNode(), id);
        return isMenu(candidate) ? candidate : null;
    }

    /** Reflects a menu through its unambiguous ID in the same tree. / 같은 트리의 처음 일치하는 ID로 메뉴를 반영한다.
     * @param subject element whose attribute is reflected / 속성을 반영할 요소
     * @param menu HTML menu or null / HTML 메뉴 또는 null */
    public static void reflectMenu(Element subject, Element menu) {
        Node root = subject.getRootNode();
        String id = menu == null ? null : menu.getAttributeNS(null, "id");
        // 분리된 메뉴, ID 없는 메뉴, 뒤쪽에 있는 중복 ID는 빈 참조를 반영한다.
        boolean identifiable = id != null && id.length() > 0 && root == menu.getRootNode() && elementById(root, id) == menu;
        subject.setAttributeNS(null, "contextmenu", identifiable ? id : "");
    }

    /** Snapshots the visible entries of an author menu. / 작성자 메뉴에서 표시할 항목의 스냅샷을 만든다.
     * @param menu assigned menu / 연결된 메뉴 요소
     * @return immutable entries in display order / 불변 표시 순서 목록 */
    public static List<Entry> snapshot(Element menu) {
        return menu.hasAttributeNS(null, "hidden") ? Collections.<Entry>emptyList() : snapshot(menu, allowsLegacyItems(menu), 0);
    }

    /** Copies one menu list and removes its trailing separator. / 메뉴 목록 하나를 복사하고 끝 구분선을 제거한다.
     * @param menu current menu element / 현재 메뉴 요소
     * @param legacy whether the root includes historical elements / 루트가 옛 요소를 포함하는지 여부
     * @param depth nesting depth / 중첩 깊이
     * @return immutable entries / 불변 항목 */
    private static List<Entry> snapshot(Element menu, boolean legacy, int depth) {
        List<Entry> entries = new ArrayList<Entry>();
        appendChildren(menu, entries, legacy, depth);
        if (!entries.isEmpty() && entries.get(entries.size() - 1) == SEPARATOR) {
            entries.remove(entries.size() - 1);
        }
        return Collections.unmodifiableList(entries);
    }

    /** Appends the children of one menu in tree order. / 메뉴 하나의 자식을 트리 순서로 덧붙인다.
     * @param menu current menu element / 현재 메뉴 요소
     * @param entries output list / 출력 목록
     * @param legacy whether to include historical command sources / 옛 명령 출처를 포함하는지 여부
     * @param depth nesting depth / 중첩 깊이 */
    private static void appendChildren(Element menu, List<Entry> entries, boolean legacy, int depth) {
        if (depth >= MAX_DEPTH) {
            return;
        }
        // 명령과 하위 메뉴를 표시하며 옛 메뉴는 투명 래퍼의 자식도 순서대로 방문한다.
        for (Element child = menu.getFirstElementChild(); child != null; child = child.getNextElementSibling()) {
            if (child.hasAttributeNS(null, "hidden")) {
                continue;
            }
            if (isCommand(child) || legacy && isElementCommand(child)) {
                String label = commandLabel(child);
                if (label != null && label.length() > 0) {
                    entries.add(new Entry(commandKind(child), label, child, null));
                }
            } else if (legacy && isTransparentWrapper(child)) {
                appendChildren(child, entries, true, depth + 1);
            } else if (is(child, "hr") || legacy && isOptionSeparator(child)) {
                separator(entries);
            } else if (legacy && is(child, "select")) {
                separator(entries);
                appendChildren(child, entries, true, depth + 1);
                separator(entries);
            } else if (isMenu(child) || legacy && is(child, "optgroup")) {
                String label = child.getAttributeNS(null, "label");
                if (label == null && isMenu(child)) {
                    separator(entries);
                    appendChildren(child, entries, legacy, depth + 1);
                    separator(entries);
                } else if (label != null && label.length() > 0) {
                    entries.add(new Entry(Kind.SUBMENU, label, child, snapshot(child, legacy, depth + 1)));
                }
            }
        }
    }

    /** Tests the explicit historical menu forms that permit commands from ordinary elements.
     * 일반 요소를 명령으로 사용할 수 있는 명시적인 옛 메뉴 형식을 검사한다.
     * @param menu root menu / 루트 메뉴
     * @return whether the historical command constructors apply / 옛 명령 구성이 적용되는지 여부 */
    private static boolean allowsLegacyItems(Element menu) {
        return isToolbarPopup(menu) || isToolbar(menu) || isPopupMenu(menu) && menu.hasAttributeNS(null, "type");
    }

    /** Checks for a wrapper whose children are traversed without a separate menu. / 별도 메뉴를 만들지 않고 자식을 탐색하는 래퍼인지 확인한다.
     * @param element possible wrapper / 래퍼 후보
     * @return whether it transparently groups entries / 항목을 투명하게 묶는지 여부 */
    private static boolean isTransparentWrapper(Element element) {
        return is(element, "li") || is(element, "label");
    }

    /** Tests structural link and form commands of the old menu rules. / 옛 메뉴 규칙에서 링크와 폼 명령인지 검사한다.
     * @param element possible command / 명령 후보
     * @return whether it uses an existing element activation behavior / 기존 요소 활성화를 사용하는지 여부 */
    public static boolean isElementCommand(Element element) {
        if (element instanceof HtmlInputElement) {
            String type = ((HtmlInputElement) element).getType();
            return ControlDisplay.isPushButton(type) || "image".equals(type) || "checkbox".equals(type) || "radio".equals(type);
        }
        if (element instanceof HtmlOptionElement) {
            return ((HtmlOptionElement) element).getSelect() != null && !"".equals(element.getAttributeNS(null, "value"));
        }
        return is(element, "button") || is(element, "a") && element.hasAttributeNS(null, "href");
    }

    /** Returns the visible name of an old menu command. / 옛 메뉴 명령의 표시 이름을 반환한다.
     * @param command command element / 명령 요소
     * @return command label or null / 명령 이름 또는 null */
    private static String commandLabel(Element command) {
        if (isCommand(command)) {
            return command.getAttributeNS(null, "label");
        }
        if (command instanceof HtmlOptionElement) {
            return ((HtmlOptionElement) command).getLabel();
        }
        if (command instanceof HtmlInputElement) {
            HtmlInputElement input = (HtmlInputElement) command;
            String value = input.getAttributeNS(null, "value");
            String type = input.getType();
            if ("checkbox".equals(type) || "radio".equals(type)) {
                Element label = input.getLabels().item(0);
                return label != null ? label.getTextContent() : value;
            }
            return value != null ? value : ControlDisplay.buttonLabel(input);
        }
        return command.getTextContent();
    }

    /** Reads the selected state from the underlying form control or command attribute.
     * 실제 폼 컨트롤이나 명령 속성에서 선택 상태를 읽는다.
     * @param command command element / 명령 요소
     * @return whether currently checked or selected / 현재 체크 또는 선택 여부 */
    private static boolean commandChecked(Element command) {
        if (command instanceof HtmlInputElement) {
            return ((HtmlInputElement) command).isChecked();
        }
        if (command instanceof HtmlOptionElement) {
            return ((HtmlOptionElement) command).isSelected();
        }
        return command.hasAttributeNS(null, "checked");
    }

    /** Checks for the legacy dashed, disabled empty-value option separator.
     * 하이픈으로만 구성되고 비활성이며 값이 빈 옛 선택지 구분선을 검사한다.
     * @param element possible separator / 구분선 후보
     * @return whether it is a separator / 구분선인지 여부 */
    private static boolean isOptionSeparator(Element element) {
        if (!is(element, "option") || !"".equals(element.getAttributeNS(null, "value")) || !element.hasAttributeNS(null, "disabled")) {
            return false;
        }
        String text = element.getTextContent();
        // 하나 이상의 하이픈 외 다른 문자가 있으면 구분선이 아니다.
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != '-') {
                return false;
            }
        }
        return text.length() > 0;
    }

    /** Finds the icon source from the command or the link or button's first descendant image.
     * 명령 자체 또는 링크·단추의 첫 자손 이미지에서 아이콘 원본을 찾는다.
     * @param command command element / 명령 요소
     * @return icon attribute or image source, or null / 아이콘 속성이나 이미지 출처. 없으면 null */
    private static String commandIcon(Element command) {
        if (isCommand(command)) {
            return command.getAttributeNS(null, "icon");
        }
        if (command instanceof HtmlInputElement) {
            return "image".equals(((HtmlInputElement) command).getType()) ? command.getAttributeNS(null, "src") : null;
        }
        if (command instanceof HtmlOptionElement) {
            return null;
        }
        // 첫 HTML 이미지의 주소가 없으면 그 뒤의 이미지까지 찾아가지 않는다.
        for (Node child = command.getFirstChild(); child != null; child = Node.nextInTree(child, command)) {
            if (child instanceof Element && is((Element) child, "img")) {
                return ((Element) child).getAttributeNS(null, "src");
            }
        }
        return null;
    }

    /** Finds the command kind from its enumerated type. / 열거된 타입 속성에서 명령 종류를 찾는다.
     * @param command the menuitem or command element / 메뉴 항목 또는 명령 요소
     * @return command kind / 명령 종류 */
    public static Kind commandKind(Element command) {
        if (command instanceof HtmlOptionElement) {
            HtmlSelectElement select = ((HtmlOptionElement) command).getSelect();
            return select != null && select.isMultiple() ? Kind.CHECKBOX : Kind.RADIO;
        }
        String type = command instanceof HtmlInputElement ? ((HtmlInputElement) command).getType()
                : isCommand(command) ? itemType(command) : "command";
        if ("checkbox".equals(type)) {
            return Kind.CHECKBOX;
        }
        return "radio".equals(type) ? Kind.RADIO : Kind.COMMAND;
    }

    /** Invokes a command selected by the user using the activation order of its element.
     * 사용자가 선택한 명령을 요소에 해당하는 활성화 순서로 실행한다.
     * @param menu the source popup / 원본 팝업 요소
     * @param subject the element for which the menu was requested / 메뉴를 요청한 요소
     * @param command live command represented by the chosen entry / 선택 항목이 가리키는 실제 명령
     * @return whether the command's click was accepted / 명령의 클릭을 처리했는지 여부 */
    public static boolean activate(Element menu, Element subject, Element command) {
        if (!canActivate(menu, subject, command)) {
            return false;
        }
        if (isHistoricalCommand(command)) {
            return activateHistorical(command, subject);
        }
        // HTML 5.1 menuitem은 취소되지 않은 클릭이 끝난 뒤 현재 종류와 사용 가능 여부를 확인해 상태를 바꾼다.
        if (command.dispatchTrustedEvent(commandClick(subject)) && canActivate(menu, subject, command)) {
            if (isMenuItem(command)) {
                applyState(command);
            }
            return true;
        }
        return false;
    }

    /** Runs an independent historical command for its access key. / 독립된 옛 명령을 그 접근 키로 실행한다.
     * @param command historical command / 옛 명령 요소
     * @return whether a listener accepted the click / 리스너가 클릭을 허용했는지 여부 */
    public static boolean activateHistoricalCommand(Element command) {
        return isHistoricalCommand(command) && command.isConnected() && !isDisabled(command)
                && activateHistorical(command, null);
    }

    /** Supports the old standalone element's synthetic click method.
     * 옛 독립 명령 요소의 합성 클릭 메서드를 지원한다.
     * @param command historical command / 옛 명령
     * @return whether the untrusted click was accepted / 신뢰되지 않은 클릭이 허용되었는지 여부 */
    public static boolean clickHistoricalCommand(Element command) {
        if (!isHistoricalCommand(command) || command.hasAttributeNS(null, "disabled")) {
            return false;
        }
        applyState(command);
        return command.dispatchEvent(commandClick(null));
    }

    /** Applies the 2011 order in either a popup or a keyboard shortcut. / 팝업이나 키보드 단축키에서 2011년의 실행 순서를 적용한다.
     * @param command historical command / 옛 명령 요소
     * @param subject popup subject or null / 팝업 요청 대상 또는 null
     * @return whether the click was accepted / 클릭이 허용되었는지 여부 */
    private static boolean activateHistorical(Element command, Element subject) {
        // 옛 command는 click 전에 상태를 바꿔 리스너가 새 상태를 읽게 한다.
        applyState(command);
        return command.dispatchTrustedEvent(commandClick(subject));
    }

    /** Creates the trusted command event to be delivered by its DOM target. / DOM 대상이 전달할 명령 이벤트를 만든다.
     * @param subject popup subject or null / 팝업 요청 대상 또는 null
     * @return click event / 클릭 이벤트 */
    private static MouseEvent commandClick(Element subject) {
        MouseEvent click = new MouseEvent("click", true, true);
        click.setComposed(true);
        click.setRelatedTarget(subject);
        return click;
    }

    /** Applies the state change of a checkbox or radio command. / 체크박스 또는 라디오 명령의 상태를 갱신한다.
     * @param command active command / 활성 명령 요소 */
    private static void applyState(Element command) {
        Kind type = commandKind(command);
        if (type == Kind.CHECKBOX) {
            if (command.hasAttributeNS(null, "checked")) {
                command.removeAttributeNS(null, "checked");
            } else {
                command.setAttributeNS(null, "checked", "checked");
            }
        } else if (type == Kind.RADIO) {
            selectRadio(command);
        }
    }

    /** Finds either generation of the old command element. / 옛 명령 요소의 두 형태를 판별한다.
     * @param element possible command / 명령 후보
     * @return whether it defines a command / 명령을 정의하는지 여부 */
    private static boolean isCommand(Element element) {
        return isMenuItem(element) || isHistoricalCommand(element);
    }

    /** Tests whether an HTML element defines a command for the old DOM interfaces.
     * HTML 요소가 옛 DOM 인터페이스의 명령을 정의하는지 검사한다.
     * @param element candidate element / 후보 요소
     * @return whether the element defines a command / 명령을 정의하는지 여부 */
    public static boolean definesCommand(Element element) {
        return element != null && (isCommand(element) || isElementCommand(element)
                || Namespaces.HTML.equals(element.getNamespaceURI()) && element.hasAttributeNS(null, "accesskey")
                        && element.getOwnerDocument() != null && element.getOwnerDocument().getAccessKeys().hasAssignment(element));
    }

    /** Resolves the effective control of a historical label or legend access-key command.
     * 옛 label 또는 legend 접근 키 명령의 실제 컨트롤을 찾는다.
     * @param element defining element / 명령 정의 요소
     * @return the represented command or the original element / 가리키는 명령 또는 원래 요소 */
    public static Element commandTarget(Element element) {
        boolean label = element instanceof HtmlLabelElement;
        Element parent = element.getParentElement();
        boolean legend = is(element, "legend") && parent instanceof HtmlFieldSetElement;
        if (!(label || legend) || !element.hasAttributeNS(null, "accesskey")
                || !element.getOwnerDocument().getAccessKeys().hasAssignment(element)) {
            return element;
        }
        if (label) {
            Element control = ((HtmlLabelElement) element).getControl();
            return definesCommand(control) ? control : element;
        }
        // fieldset의 첫 명령을 찾되 그 legend 안의 요소와 다른 label·legend 자체는 건너뛴다.
        for (Node child = parent.getFirstChild(); child != null; child = Node.nextInTree(child, parent)) {
            if (child instanceof Element && !element.contains(child)) {
                Element candidate = (Element) child;
                if (!is(candidate, "label") && !is(candidate, "legend") && definesCommand(candidate)) {
                    return candidate;
                }
            }
        }
        return element;
    }

    /** Reads the historical command label exposed through HTMLElement.
     * HTMLElement에 노출하는 옛 명령 이름을 읽는다.
     * @param element candidate element / 후보 요소
     * @return visible label, or null if there is no command label / 표시 이름. 명령 이름이 없으면 null */
    public static String commandName(Element element) {
        if (isCommand(element) || isElementCommand(element)) {
            return commandLabel(element);
        }
        if (!definesCommand(element)) {
            return null;
        }
        if (element instanceof HtmlControl) {
            Element label = ((HtmlControl) element).getLabels().item(0);
            if (label != null) {
                return label.getTextContent();
            }
        }
        return element.getTextContent();
    }

    /** Resolves the icon URL of a structural command, where applicable.
     * 구조로 정의되는 명령의 아이콘 주소가 있으면 해석해 반환한다.
     * @param element candidate element / 후보 요소
     * @return absolute icon URL or null / 절대 아이콘 주소 또는 null */
    public static String commandIconUrl(Element element) {
        if (!(isCommand(element) || isElementCommand(element))) {
            return null;
        }
        String value = commandIcon(element);
        if (value == null || value.trim().length() == 0) {
            return null;
        }
        Document document = element.getOwnerDocument();
        try {
            return UrlUtil.resolve(document == null ? null : document.getBaseUri(), value.trim());
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    /** Reads the checked facet of a command or option. / 명령 또는 선택지의 체크 정보를 읽는다.
     * @param element possible command / 명령 후보
     * @return whether the command defines a checked state and is checked / 명령이 체크를 정의하고 실제 체크되었는지 여부 */
    public static boolean isCommandChecked(Element element) {
        return isCommand(element) && commandChecked(element) || isElementCommand(element)
                && (commandKind(element) == Kind.CHECKBOX || commandKind(element) == Kind.RADIO) && commandChecked(element);
    }

    /** Checks whether a saved menu command is still available in its source tree. / 보관한 메뉴 명령이 원본 트리에서 여전히 사용 가능한지 확인한다.
     * @param menu the original popup / 원래 팝업 요소
     * @param subject the original subject / 원래 요청 요소
     * @param command the live command / 실제 명령 요소
     * @return whether a user selection can execute the command / 사용자 선택이 명령을 실행할 수 있는지 여부 */
    public static boolean canActivate(Element menu, Element subject, Element command) {
        boolean legacy = allowsLegacyItems(menu);
        if (!(isPopupMenu(menu) || isToolbarPopup(menu)) || !(isCommand(command) || legacy && isElementCommand(command))
                || !subject.isConnected() || subject.getRootNode() != menu.getRootNode()
                || command.hasAttributeNS(null, "hidden") || isDisabled(command)) {
            return false;
        }
        String name = commandLabel(command);
        if (name == null || name.length() == 0) {
            return false;
        }
        // 현재 명령도 허용된 메뉴·래퍼를 따라 원본 메뉴까지 연결되어 있어야 한다.
        for (Element parent = command.getParentElement(); parent != null; parent = parent.getParentElement()) {
            String groupLabel = parent.getAttributeNS(null, "label");
            if (parent != menu && "".equals(groupLabel) && (isMenu(parent) || is(parent, "optgroup"))) {
                return false;
            }
            boolean formGroup = legacy && (is(parent, "select") || is(parent, "optgroup") && groupLabel != null);
            if (!(isMenu(parent) || legacy && isTransparentWrapper(parent) || formGroup) || parent.hasAttributeNS(null, "hidden")) {
                break;
            }
            if (parent == menu) {
                return true;
            }
        }
        return false;
    }

    /** Selects a radio command within its exact sibling group. / 정확히 같은 형제 그룹에서 라디오 명령을 선택한다.
     * @param command selected radio command / 선택된 라디오 명령 */
    private static void selectRadio(Element command) {
        String group = radioGroup(command);
        Node parent = command.getParentNode();
        // 같은 부모와 같은 HTML 요소 종류에서 같은 이름을 쓰는 형제의 체크를 지운다.
        for (Node node = parent == null ? null : parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element && node != command) {
                Element e = (Element) node;
                if (is(e, command.getLocalName()) && group.equals(radioGroup(e))) {
                    e.removeAttributeNS(null, "checked");
                }
            }
        }
        command.setAttributeNS(null, "checked", "checked");
    }

    /** Reads the exact radio group name, treating omission as empty. / 생략을 빈 값으로 보아 정확한 라디오 그룹 이름을 읽는다.
     * @param command menuitem element / 메뉴 항목 요소
     * @return group name, possibly empty / 그룹 이름. 빈 값일 수 있음 */
    private static String radioGroup(Element command) {
        String value = command.getAttributeNS(null, "radiogroup");
        return value == null ? "" : value;
    }

    /** Tests whether a command is currently disabled or inert. / 현재 명령이 비활성인지 검사한다.
     * @param command menuitem element / menuitem 요소
     * @return whether the command cannot be activated / 명령을 활성화할 수 없는지 여부 */
    public static boolean isDisabled(Element command) {
        if (isCommand(command) && command.hasAttributeNS(null, "disabled")
                || command instanceof HtmlListedElement && ((HtmlListedElement) command).isDisabled() || DialogState.blocks(command)) {
            return true;
        }
        if (command instanceof HtmlOptionElement) {
            HtmlOptionElement option = (HtmlOptionElement) command;
            HtmlSelectElement select = option.getSelect();
            if (option.isDisabled() || select != null && select.isDisabled()) {
                return true;
            }
        }
        // 명령의 조상에 지정한 inert도 적용한다.
        for (Element e = command; e != null; e = e.getParentElement()) {
            if (e.hasAttributeNS(null, "inert")) {
                return true;
            }
        }
        return false;
    }

    /** Appends a separator only after a displayed item. / 표시 항목 뒤에만 구분선을 덧붙인다.
     * @param entries destination list / 대상 목록 */
    private static void separator(List<Entry> entries) {
        if (!entries.isEmpty() && entries.get(entries.size() - 1) != SEPARATOR) {
            entries.add(SEPARATOR);
        }
    }

    /** Finds the first matching id in this tree. / 이 트리에서 처음 일치하는 ID를 찾는다.
     * @param root the tree root / 트리 루트
     * @param id the exact id / 정확한 ID
     * @return the first element or null / 첫 요소 또는 null */
    private static Element elementById(Node root, String id) {
        if (root instanceof Document) {
            return ((Document) root).getElementById(id);
        }
        if (root instanceof DocumentFragment) {
            return ((DocumentFragment) root).getElementById(id);
        }
        // 분리된 일반 서브트리는 루트부터 직접 순회한다.
        for (Node n = root; n != null; n = Node.nextInTree(n, root)) {
            if (n instanceof Element && id.equals(((Element) n).getAttributeNS(null, "id"))) {
                return (Element) n;
            }
        }
        return null;
    }

    /** Checks an element's name in the HTML namespace. / 요소의 HTML 네임스페이스와 이름을 검사한다.
     * @param e possible HTML element / HTML 요소 후보
     * @param name expected local name / 기대하는 로컬 이름
     * @return whether the element has that HTML name / 해당 HTML 이름과 일치하는지 여부 */
    private static boolean is(Element e, String name) {
        return e != null && Namespaces.HTML.equals(e.getNamespaceURI()) && name.equals(e.getLocalName());
    }
}
