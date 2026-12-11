package org.duckdns.hjow.swingwebpanel.layout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.css.cascade.ComputedStyle;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.dom.Text;

/**
 * Forms ruby segments and pairs their bases and annotation levels (CSS Ruby 1 sections 2.2 and 2.3).
 * CSS Ruby 1의 2.2절과 2.3절에 따라 루비 세그먼트를 만들고 기반과 주석 수준을 대응시킨다.
 */
final class RubyPairing {

    /** Explicit or anonymous content in one base or annotation box. 기반이나 주석 상자 하나의 명시적 또는 익명 내용. */
    static final class Unit {
        /** The explicit box's element or null for an anonymous box. 명시적 상자의 요소. 익명 상자이면 null. */
        final Element element;
        /** The element supplying inherited properties of the anonymous box. 익명 상자에 상속 속성을 주는 요소. */
        final Element container;
        /** The source nodes of the anonymous box. 익명 상자의 원본 노드. */
        final List<Node> nodes;
        /** Whether this is an anonymous whitespace run. 이 단위가 익명 공백 묶음인지 여부. */
        final boolean whitespace;
        /** Offset within the first source text node. 첫 원본 텍스트 노드 안에서의 시작 위치. */
        final int start;
        /** End offset within the last source text node, or -1 to keep it in full. 마지막 원본 텍스트 노드 안에서의 끝 위치. 전체를 쓰면 -1. */
        final int end;
        /** Whether this annotation remains paired but contributes no layout box. 대응은 유지하지만 배치 상자가 없는 주석인지 여부. */
        boolean hidden;

        /**
         * Records a box without modifying its source nodes. 원본 노드를 변경하지 않고 상자를 기록한다.
         * @param element explicit box element, if any / 명시적 상자의 요소 또는 null
         * @param container the parent ruby level or ruby element / 부모 루비 수준 또는 루비 요소
         * @param nodes anonymous contents, if any / 익명 내용 또는 null
         */
        Unit(Element element, Element container, List<Node> nodes) {
            this(element, container, nodes, 0, -1, element == null && blank(nodes));
        }

        /**
         * Records a source range when anonymous text is divided between a base and a space.
         * 익명 텍스트가 기반과 공백으로 나뉘면 원본 범위를 기록한다.
         * @param element explicit box element, if any / 명시적 상자의 요소 또는 null
         * @param container the parent ruby level or ruby element / 부모 루비 수준 또는 루비 요소
         * @param nodes the original nodes in this range / 이 범위의 원본 노드
         * @param start offset in the first text node / 첫 텍스트 노드 안의 시작 위치
         * @param end offset in the last text node, or -1 / 마지막 텍스트 노드 안의 끝 위치 또는 -1
         * @param whitespace whether this part is all whitespace / 공백으로만 이루어졌는지 여부
         */
        Unit(Element element, Element container, List<Node> nodes, int start, int end, boolean whitespace) {
            this.element = element;
            this.container = container;
            this.nodes = nodes;
            this.start = start;
            this.end = end;
            this.whitespace = whitespace;
        }

        /**
         * Reads the included part of a source text node. 원본 텍스트 노드에서 이 단위에 포함되는 텍스트를 읽는다.
         * @param index index in the source node list / 원본 노드 목록 안에서의 위치
         * @return the included text / 이 단위에 포함되는 텍스트
         */
        String text(int index) {
            String data = ((Text) nodes.get(index)).getData();
            return data.substring(index == 0 ? start : 0, index == nodes.size() - 1 && end >= 0 ? end : data.length());
        }

        /**
         * Gets the unit's original text without applying text transformation or whitespace processing.
         * 텍스트 변환과 공백 처리 전의 원본 단위 문자열을 구한다.
         * @return the source text of the explicit or anonymous unit / 명시적 또는 익명 단위의 원본 텍스트
         */
        String rawText() {
            if (element != null) {
                return element.getTextContent();
            }
            StringBuilder raw = new StringBuilder();
            // 익명 단위는 원문 노드 전체가 아닌 실제로 대응에 포함된 텍스트 범위만 읽는다.
            for (int i = 0; i < nodes.size(); i++) {
                Node node = nodes.get(i);
                if (node instanceof Text) {
                    raw.append(text(i));
                } else if (node instanceof Element) {
                    raw.append(node.getTextContent());
                }
            }
            return raw.toString();
        }

        /**
         * Tells whether this whitespace contains a source segment break. 원본 공백에 세그먼트 줄바꿈이 있는지 확인한다.
         * @return true if the source contains a carriage return or line feed / 원본에 CR이나 LF가 있으면 true
         */
        boolean hasSegmentBreak() {
            // 원본 범위의 공백에 한자·가나 사이에서 접힐 줄 끝이 있는지 본다.
            for (int i = 0; i < nodes.size(); i++) {
                String text = text(i);
                if (text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0) {
                    return true;
                }
            }
            return false;
        }
    }

    /** A base or annotation level with separate entries for its inter-unit whitespace. 단위 사이의 공백을 별도로 기록하는 기반 또는 주석 수준. */
    static final class Level {
        /** The real container, or the owner of an anonymous container. 명시적 컨테이너 또는 익명 컨테이너의 부모 요소. */
        final Element container;
        /** Bases or annotations in source order, excluding inter-unit whitespace. 원본 순서의 기반 또는 주석. 단위 사이 공백은 제외한다. */
        final List<Unit> units = new ArrayList<Unit>();
        /** Whitespace following a normal unit, keyed by its zero-based ordinal. 일반 단위 뒤의 공백. 앞 단위의 0부터 시작하는 순서가 키이다. */
        final Map<Integer, Unit> spaces = new HashMap<Integer, Unit>();

        /**
         * Records a level and its source. 주석 수준과 그 원본을 기록한다.
         * @param container the element supplying its style / 스타일을 제공하는 요소
         */
        Level(Element container) {
            this.container = container;
        }

        /**
         * Adds an ordinary unit or remembers whitespace after the previous unit.
         * 일반 단위를 더하거나 앞 단위 뒤 공백을 따로 기억한다.
         * @param unit the box being added / 더하는 상자
         */
        void add(Unit unit) {
            if (unit.whitespace && !units.isEmpty()) {
                spaces.put(Integer.valueOf(units.size() - 1), unit);
            } else {
                units.add(unit);
            }
        }

        /**
         * Reads the unit occupying a paired column, if any. 대응한 열에 놓일 단위가 있으면 읽는다.
         * @param column the column of the paired segment / 대응한 세그먼트의 열
         * @return an existing unit or null for an empty slot / 기존 단위. 빈 자리이면 null
         */
        Unit at(Column column) {
            if (column.whitespace) {
                return spaces.get(Integer.valueOf(column.ordinal));
            }
            return column.ordinal < units.size() ? units.get(column.ordinal) : null;
        }

        /**
         * Tells whether this level consists of an anonymous annotation covering the whole segment.
         * 이 수준이 세그먼트 전체를 덮는 익명 주석 하나로 구성되는지 알려 준다.
         * @return true for a spanning level / 걸친 주석 수준이면 true
         */
        boolean spans() {
            return units.size() == 1 && units.get(0).element == null;
        }
    }

    /** A paired position, either a normal column or the whitespace after it. 일반 열 또는 그 뒤 공백을 가리키는 대응 위치. */
    static final class Column {
        /** The index among normal units. 일반 단위 사이에서의 순서. */
        final int ordinal;
        /** True for the whitespace after this index. 이 순서의 단위 뒤 공백이면 true. */
        final boolean whitespace;

        /**
         * Records a position among the units. 단위 사이의 위치를 기록한다.
         * @param ordinal index of this or the preceding normal unit / 이 열 또는 앞 일반 단위의 순서
         * @param whitespace true for the space after that unit / 해당 단위 뒤 공백이면 true
         */
        Column(int ordinal, boolean whitespace) {
            this.ordinal = ordinal;
            this.whitespace = whitespace;
        }
    }

    /** Bases and successive annotation levels paired by their ordinal within a segment. 세그먼트에서 순서로 대응하는 기반과 여러 주석 수준. */
    static final class Segment {
        /** The ordered bases, including anonymous empty bases for excess annotations. 기반 순서. 남는 주석에 대응하는 익명 빈 기반을 포함한다. */
        final Level bases;
        /** The annotation rows, each with a unit per column or a single spanning unit. 열당 하나의 주석 또는 여러 열을 덮는 주석 하나가 있는 수준 목록. */
        final List<Level> levels = new ArrayList<Level>();
        /** Whether any annotation in this segment covers all of its bases. 세그먼트의 모든 기반에 걸친 주석이 있는지 여부. */
        boolean spans;
        /** True when the segment is inter-segment whitespace. 세그먼트 자체가 세그먼트 사이 공백이면 true. */
        boolean interSegmentSpace;
        /** Paired positions including matching whitespace across levels. 수준 사이의 공백 대응을 포함한 열 위치. */
        final List<Column> columns = new ArrayList<Column>();

        /**
         * Starts a segment with the given base level. 지정한 기반 수준으로 세그먼트를 시작한다.
         * @param owner the base level's element or the ruby container / 기반 수준 요소 또는 루비 컨테이너
         */
        Segment(Element owner) {
            bases = new Level(owner);
        }

        /** Pairs units and their whitespace by ordinal, including columns with a missing base. 빠진 기반이 있는 열도 포함해 단위와 공백을 차례로 대응시킨다. */
        void pair() {
            int count = bases.units.size();
            // 기반보다 주석이 많을 때 대응할 수 있도록 가장 긴 수준의 길이까지 확보한다.
            for (Level level : levels) {
                count = Math.max(count, level.units.size());
            }
            // 대응 열 사이에 어느 수준이라도 공백이 있으면 별도 열로 만들며 일반 단위의 순서는 그대로 둔다.
            for (int i = 0; i < count; i++) {
                columns.add(new Column(i, false));
                if (hasSpaceAfter(i)) {
                    columns.add(new Column(i, true));
                }
            }
        }

        /**
         * Tells whether any level supplies whitespace after the given normal column.
         * 지정한 일반 열 뒤에 어느 수준에서든 공백을 제공하는지 확인한다.
         * @param ordinal the normal column index / 일반 열 순서
         * @return true if a whitespace column is needed / 공백 열이 필요하면 true
         */
        private boolean hasSpaceAfter(int ordinal) {
            Integer key = Integer.valueOf(ordinal);
            if (bases.spaces.containsKey(key)) {
                return true;
            }
            // 기반에 공백이 없더라도 주석 수준의 공백을 같은 열 위치에 대응시킨다.
            for (Level level : levels) {
                if (level.spaces.containsKey(key)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Supplies CSS display roles for normalization. 정규화를 위해 CSS display 역할을 제공한다. */
    private final StyleSource styles;

    /**
     * Creates a matcher for the current style tree. 현재 스타일 트리의 대응 관계를 구하는 객체를 만든다.
     * @param styles source of computed display values / 계산한 display 값의 원본
     */
    RubyPairing(StyleSource styles) {
        this.styles = styles;
    }

    /**
     * Finds base runs and annotation levels beneath an element with display ruby.
     * display가 ruby인 요소의 기반 묶음과 주석 수준을 찾는다.
     * @param ruby the ruby container / 루비 컨테이너
     * @param depth the current box depth / 현재 상자 깊이
     * @return the paired segments in source order / 원본 순서대로 대응한 세그먼트
     */
    List<Segment> segments(Element ruby, int depth) {
        return segments(ruby, units(ruby, depth), depth);
    }

    /**
     * Pairs a run of internal boxes wrapped in an anonymous ruby container. 익명 루비 컨테이너가 감싸는 내부 상자 묶음을 대응시킨다.
     * @param owner the element supplying inherited styles / 상속 스타일을 주는 요소
     * @param nodes the internal boxes and their intervening whitespace / 내부 상자와 그 사이 공백
     * @param depth the current box depth / 현재 상자 깊이
     * @return the ruby segments in source order / 원본 순서의 루비 세그먼트
     */
    List<Segment> anonymous(Element owner, List<Node> nodes, int depth) {
        return segments(owner, units(owner, nodes, "ruby"), depth);
    }

    /**
     * Matches normalized units in either an authored or an anonymous ruby container.
     * 작성자 또는 익명 루비 컨테이너 안의 정규화한 단위를 대응시킨다.
     * @param ruby the element supplying inherited styles / 상속 스타일을 주는 요소
     * @param units the normalized units / 정규화한 단위
     * @param depth the current box depth / 현재 상자 깊이
     * @return the ruby segments in source order / 원본 순서의 루비 세그먼트
     */
    private List<Segment> segments(Element ruby, List<Unit> units, int depth) {
        boolean horizontal = Css.frameOf(styles.getStyle(ruby)) == Css.FRAME_H;
        List<Segment> result = new ArrayList<Segment>();
        Segment segment = new Segment(ruby);
        Level annotations = null;
        // 연속된 기반과 rt를 각각 묶으며 명시적 수준 컨테이너는 각각 독립된 묶음을 만든다.
        for (int i = 0; i < units.size(); i++) {
            Unit unit = units.get(i);
            String role = role(unit.element);
            if (unit.whitespace && i > 0 && i + 1 < units.size()) {
                String previous = role(units.get(i - 1).element);
                String next = role(units.get(i + 1).element);
                // 수준 사이의 들여쓰기는 버리고 같은 수준 안의 공백만 단위 뒤에 둔다.
                if ("ruby-text-container".equals(next) || ("ruby-text".equals(next) && !"ruby-text".equals(previous))) {
                    continue;
                }
                if (annotations != null && "ruby-text".equals(next)) {
                    annotations.add(unit);
                } else if ("ruby-base-container".equals(previous) || "ruby-base-container".equals(next) || !segment.levels.isEmpty()) {
                    // 세그먼트 경계의 공백은 어느 쪽 주석 수준에도 속하지 않는다.
                    append(result, segment, horizontal);
                    Segment space = new Segment(ruby);
                    space.interSegmentSpace = true;
                    space.bases.add(unit);
                    append(result, space, horizontal);
                    segment = new Segment(ruby);
                    annotations = null;
                } else {
                    segment.bases.add(unit);
                }
                continue;
            }
            if ("ruby-text".equals(role)) {
                if (annotations == null) {
                    annotations = new Level(ruby);
                    segment.levels.add(annotations);
                }
                annotations.add(unit);
                continue;
            }
            annotations = null;
            if ("ruby-text-container".equals(role)) {
                Level level = new Level(unit.element);
                addUnits(level, unit.element, depth + 1);
                segment.levels.add(level);
                continue;
            }
            // 주석 다음의 기반, 명시적 기반 컨테이너, 또는 명시적 기반 컨테이너 다음의 기반은 새 세그먼트를 시작한다.
            if (!segment.levels.isEmpty() || (!segment.bases.units.isEmpty() && ("ruby-base-container".equals(role)
                    || segment.bases.container != ruby))) {
                append(result, segment, horizontal);
                segment = new Segment(ruby);
            }
            if ("ruby-base-container".equals(role)) {
                segment = new Segment(unit.element);
                addUnits(segment.bases, unit.element, depth + 1);
            } else {
                segment.bases.add(unit);
            }
        }
        append(result, segment, horizontal);
        return result;
    }

    /**
     * Pairs a segment and keeps it if it has columns. 세그먼트를 대응시키고 열이 있으면 결과에 넣는다.
     * @param result destination / 결과 목록
     * @param segment the current segment / 현재 세그먼트
     * @param horizontal whether the enclosing ruby is horizontal / 바깥 루비가 가로쓰기인지 여부
     */
    private void append(List<Segment> result, Segment segment, boolean horizontal) {
        segment.pair();
        if (!segment.columns.isEmpty()) {
            hideAnnotations(segment, horizontal);
            result.add(segment);
        }
    }

    /**
     * Marks identical and collapsed annotations after pairing so that their original slots remain occupied.
     * 대응을 마친 뒤 일치하는 주석과 collapse 주석을 표시하여 원래 대응 자리를 유지한다.
     * @param segment the paired segment / 대응을 마친 세그먼트
     * @param horizontal whether the enclosing ruby is horizontal / 바깥 루비가 가로쓰기인지 여부
     */
    private void hideAnnotations(Segment segment, boolean horizontal) {
        String spanningText = null;
        // 별도 주석 수준마다 대응을 유지한 채 배치에 참여할 상자를 결정한다.
        for (Level level : segment.levels) {
            boolean spans = level.spans();
            ComputedStyle levelStyle = styles.getStyle(level.container);
            boolean interCharacter = horizontal && "inter-character".equals(Css.kw(levelStyle, Prop.RUBY_POSITION));
            if (!interCharacter && "merge".equals(Css.kw(levelStyle, Prop.RUBY_MERGE))) {
                // 병합한 수준에서는 숨김이 대응의 기하를 제거하지 않는다.
                segment.spans |= spans;
                continue;
            }
            if (spans && spanningText == null) {
                StringBuilder text = new StringBuilder();
                // 걸친 주석은 자신이 덮는 기반 수준 전체와 비교한다.
                for (Column column : segment.columns) {
                    Unit base = segment.bases.at(column);
                    if (base != null) {
                        text.append(base.rawText());
                    }
                }
                spanningText = text.toString();
            }
            // 개별 주석은 자기 순서의 기반과만 비교하고 건너뛴 자리도 순서에 포함한다.
            for (int i = 0; i < level.units.size(); i++) {
                Unit unit = level.units.get(i);
                ComputedStyle style = styles.getStyle(unit.element == null ? unit.container : unit.element);
                if ("collapse".equals(Css.kw(style, Prop.VISIBILITY))) {
                    unit.hidden = true;
                } else {
                    String base = spans ? spanningText : i < segment.bases.units.size() ? segment.bases.units.get(i).rawText() : "";
                    unit.hidden = base.equals(unit.rawText());
                }
                segment.spans |= spans && !unit.hidden;
            }
            if (!level.spaces.isEmpty() && Css.collapsesSpaces(levelStyle)) {
                // 숨은 주석 양쪽의 접힐 공백은 각각 독립된 주석 흐름의 끝과 시작에 해당한다.
                for (Map.Entry<Integer, Unit> entry : level.spaces.entrySet()) {
                    int index = entry.getKey().intValue();
                    entry.getValue().hidden = level.units.get(index).hidden
                            || (index + 1 < level.units.size() && level.units.get(index + 1).hidden);
                }
            }
        }
    }

    /**
     * Collects the units of an explicit base or annotation level. 명시적 기반 또는 주석 수준의 단위를 모은다.
     * @param level the target level / 대상 수준
     * @param element the explicit container / 명시적 컨테이너
     * @param depth the current box depth / 현재 상자 깊이
     */
    private void addUnits(Level level, Element element, int depth) {
        // 일반 단위와 그 사이의 공백을 구분하여 해당 수준에 넣는다.
        for (Unit unit : units(element, depth)) {
            level.add(unit);
        }
    }

    /**
     * Wraps contiguous inline content in anonymous units and collects explicit ruby units.
     * 연속된 인라인 내용을 익명 단위로 감싸고 명시적 루비 단위를 모은다.
     * @param container the ruby or level box / 루비 또는 수준 상자
     * @param depth the current box depth / 현재 상자 깊이
     * @return boxes in order / 순서대로 모은 상자
     */
    private List<Unit> units(Element container, int depth) {
        List<Node> children = new ArrayList<Node>();
        visibleChildren(children, container, depth);
        String display = role(container);
        return units(container, children, "block ruby".equals(display) ? "ruby" : display);
    }

    /**
     * Normalizes the children of a ruby role, using the parent element only for inherited values.
     * 부모 요소에서 상속값을 받으며 루비 역할의 자식을 정규화한다.
     * @param container the owner of inherited styles / 상속 스타일의 부모 요소
     * @param children the participating child nodes / 참여하는 자식 노드
     * @param containerRole display role of this actual or anonymous container / 실제 또는 익명 컨테이너의 표시 역할
     * @return the normalized units / 정규화한 단위
     */
    private List<Unit> units(Element container, List<Node> children, String containerRole) {
        List<Unit> units = new ArrayList<Unit>();
        List<Node> anonymous = new ArrayList<Node>();
        // 정상 역할의 상자마다 익명 단위를 닫는다. 다른 내용은 같은 익명 단위에 계속 넣는다.
        for (Node node : children) {
            Element element = node instanceof Element ? (Element) node : null;
            String display = role(element);
            if (!internal(display, containerRole)) {
                anonymous.add(node);
                continue;
            }
            addAnonymous(units, container, anonymous, containerRole);
            anonymous = new ArrayList<Node>();
            units.add(new Unit(element, container, null));
        }
        addAnonymous(units, container, anonymous, containerRole);
        // 수준의 앞뒤 공백은 안쪽의 다른 단위가 있을 때 버린다.
        if (units.size() > 1 && units.get(units.size() - 1).whitespace) {
            units.remove(units.size() - 1);
        }
        if (units.size() > 1 && units.get(0).whitespace) {
            units.remove(0);
        }
        return units;
    }

    /**
     * Adds an anonymous unit and separates its leading inter-segment whitespace when it follows an annotation level.
     * 주석 수준을 뒤따르는 익명 단위를 더할 때 앞쪽의 세그먼트 사이 공백을 분리한다.
     * @param units the destination / 결과 목록
     * @param container the owner of the anonymous unit / 익명 단위의 부모
     * @param nodes the original inline run / 원본 인라인 묶음
     * @param containerRole the ruby role of the unit's container / 단위 컨테이너의 루비 역할
     */
    private void addAnonymous(List<Unit> units, Element container, List<Node> nodes, String containerRole) {
        if (nodes.isEmpty()) {
            return;
        }
        Unit anonymous = new Unit(null, container, nodes);
        String previous = units.isEmpty() ? "" : role(units.get(units.size() - 1).element);
        if (!anonymous.whitespace && "ruby".equals(containerRole) && ("ruby-text".equals(previous) || "ruby-text-container".equals(previous))) {
            // 주석 뒤의 텍스트 시작에서 공백만 찾되 같은 원본 텍스트 노드의 위치를 보존한다.
            for (int i = 0; i < nodes.size(); i++) {
                Node node = nodes.get(i);
                String text = node instanceof Text ? ((Text) node).getData() : "";
                int start = 0;
                // 이 노드의 공백으로 된 접두사를 찾는다.
                while (start < text.length() && BoxBuilder.isDocumentWhitespace(text.charAt(start))) {
                    start++;
                }
                if (node instanceof Text && start == text.length()) {
                    continue;
                }
                if (i > 0 || start > 0) {
                    int gapEnd = i + (start > 0 ? 1 : 0);
                    units.add(new Unit(null, container, nodes.subList(0, gapEnd), 0, start > 0 ? start : -1, true));
                    anonymous = new Unit(null, container, nodes.subList(i, nodes.size()), start, -1, false);
                }
                break;
            }
        }
        units.add(anonymous);
    }

    /**
     * Collects box-producing children, flattening display contents. display:contents를 펼쳐 상자를 만드는 자식들을 모은다.
     * @param children destination / 결과 목록
     * @param parent the current DOM element / 현재 DOM 요소
     * @param depth the current box depth / 현재 상자 깊이
     */
    private void visibleChildren(List<Node> children, Element parent, int depth) {
        if (depth >= BoxBuilder.MAX_DEPTH) {
            return;
        }
        // 표시할 요소와 텍스트를 모으고 display:contents의 자식은 부모 수준에서 처리한다.
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element) {
                String display = role((Element) node);
                if ("contents".equals(display)) {
                    visibleChildren(children, (Element) node, depth + 1);
                } else if (!"none".equals(display)) {
                    children.add(node);
                }
            } else if (node instanceof Text) {
                children.add(node);
            }
        }
    }

    /**
     * Checks whether an internal ruby box belongs directly in this level. 내부 루비 상자가 현재 수준의 직접 자식인지 확인한다.
     * @param display the child's display value / 자식의 display 값
     * @param container the owner's display value / 부모의 display 값
     * @return true for recognized internal boxes / 내부 상자를 인식했으면 true
     */
    private static boolean internal(String display, String container) {
        if ("ruby-base-container".equals(container)) {
            return "ruby-base".equals(display);
        }
        if ("ruby-text-container".equals(container)) {
            return "ruby-text".equals(display);
        }
        return "ruby-base".equals(display) || "ruby-text".equals(display) || "ruby-base-container".equals(display)
                || "ruby-text-container".equals(display);
    }

    /**
     * Checks whether anonymous contents consist solely of document whitespace. 익명 내용이 문서 공백만으로 이루어졌는지 확인한다.
     * @param nodes the contents / 내용
     * @return true for empty or whitespace-only content / 비었거나 공백뿐이면 true
     */
    private static boolean blank(List<Node> nodes) {
        // 익명 묶음 안에 요소나 공백 아닌 문자가 하나라도 있는지 확인한다.
        for (Node node : nodes) {
            if (!BoxBuilder.isBlankText(node)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Reads the CSS display role of an element. 요소의 CSS display 역할을 읽는다.
     * @param element a real element or null / 실제 요소 또는 null
     * @return the computed display value or an empty string / 계산한 display 값 또는 빈 문자열
     */
    private String role(Element element) {
        return element == null ? "" : styles.getStyle(element).display();
    }
}
