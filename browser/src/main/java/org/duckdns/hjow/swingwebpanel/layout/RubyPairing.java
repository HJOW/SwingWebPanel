package org.duckdns.hjow.swingwebpanel.layout;

import java.util.ArrayList;
import java.util.List;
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

        /**
         * Records a box without modifying its source nodes. 원본 노드를 변경하지 않고 상자를 기록한다.
         * @param element explicit box element, if any / 명시적 상자의 요소 또는 null
         * @param container the parent ruby level or ruby element / 부모 루비 수준 또는 루비 요소
         * @param nodes anonymous contents, if any / 익명 내용 또는 null
         */
        Unit(Element element, Element container, List<Node> nodes) {
            this.element = element;
            this.container = container;
            this.nodes = nodes;
        }
    }

    /** The annotation container and its units. 주석 컨테이너와 그 주석 단위. */
    static final class Level {
        /** The real container, or the owner of an anonymous container. 명시적 컨테이너 또는 익명 컨테이너의 부모 요소. */
        final Element container;
        /** Annotations in their source order. 원본 순서의 주석 단위. */
        final List<Unit> units;

        /**
         * Records a level and its source. 주석 수준과 그 원본을 기록한다.
         * @param container the element supplying its style / 스타일을 제공하는 요소
         * @param units annotations in this level / 이 수준의 주석 단위
         */
        Level(Element container, List<Unit> units) {
            this.container = container;
            this.units = units;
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

    /** Bases and successive annotation levels paired by their ordinal within a segment. 세그먼트에서 순서로 대응하는 기반과 여러 주석 수준. */
    static final class Segment {
        /** The ordered bases, including anonymous empty bases for excess annotations. 기반 순서. 남는 주석에 대응하는 익명 빈 기반을 포함한다. */
        final List<Unit> bases = new ArrayList<Unit>();
        /** The annotation rows, each with a unit per column or a single spanning unit. 열당 하나의 주석 또는 여러 열을 덮는 주석 하나가 있는 수준 목록. */
        final List<Level> levels = new ArrayList<Level>();
        /** Whether any annotation in this segment covers all of its bases. 세그먼트의 모든 기반에 걸친 주석이 있는지 여부. */
        boolean spans;

        /** Pads missing bases and records whether an anonymous annotation spans the segment. 빠진 기반을 채우고 세그먼트에 걸치는 익명 주석이 있는지 기록한다. */
        void pair() {
            int count = bases.size();
            // 기반보다 주석이 많을 때 대응할 수 있도록 가장 긴 수준의 길이까지 확보한다.
            for (Level level : levels) {
                count = Math.max(count, level.units.size());
                spans |= level.spans();
            }
            // 원본 기반이 부족한 열은 익명 빈 기반으로 남긴다.
            while (bases.size() < count) {
                bases.add(null);
            }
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
        List<Unit> units = units(ruby, depth);
        List<Segment> result = new ArrayList<Segment>();
        Segment segment = new Segment();
        List<Unit> annotations = null;
        // 연속된 기반과 rt를 각각 묶으며 명시적 수준 컨테이너는 각각 독립된 묶음을 만든다.
        for (Unit unit : units) {
            String role = role(unit.element);
            if ("ruby-text".equals(role)) {
                if (annotations == null) {
                    annotations = new ArrayList<Unit>();
                    segment.levels.add(new Level(ruby, annotations));
                }
                annotations.add(unit);
                continue;
            }
            annotations = null;
            if ("ruby-text-container".equals(role)) {
                segment.levels.add(new Level(unit.element, units(unit.element, depth + 1)));
                continue;
            }
            // 주석 다음의 기반, 명시적 기반 컨테이너, 또는 명시적 기반 컨테이너 다음의 기반은 새 세그먼트를 시작한다.
            if (!segment.levels.isEmpty() || (!segment.bases.isEmpty() && ("ruby-base-container".equals(role)
                    || segment.bases.get(0).container != ruby))) {
                append(result, segment);
                segment = new Segment();
            }
            if ("ruby-base-container".equals(role)) {
                segment.bases.addAll(units(unit.element, depth + 1));
            } else {
                segment.bases.add(unit);
            }
        }
        append(result, segment);
        return result;
    }

    /**
     * Pairs a segment and keeps it if it has columns. 세그먼트를 대응시키고 열이 있으면 결과에 넣는다.
     * @param result destination / 결과 목록
     * @param segment the current segment / 현재 세그먼트
     */
    private static void append(List<Segment> result, Segment segment) {
        segment.pair();
        if (!segment.bases.isEmpty()) {
            result.add(segment);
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
        List<Unit> units = new ArrayList<Unit>();
        List<Node> anonymous = new ArrayList<Node>();
        String containerRole = role(container);
        // 정상 역할의 상자마다 익명 단위를 닫는다. 다른 내용은 같은 익명 단위에 계속 넣는다.
        for (Node node : children) {
            Element element = node instanceof Element ? (Element) node : null;
            String display = role(element);
            if (!internal(display, containerRole)) {
                anonymous.add(node);
                continue;
            }
            if (!blank(anonymous)) {
                units.add(new Unit(null, container, anonymous));
            }
            anonymous = new ArrayList<Node>();
            units.add(new Unit(element, container, null));
        }
        if (!blank(anonymous)) {
            units.add(new Unit(null, container, anonymous));
        }
        return units;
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
