package org.duckdns.hjow.swingwebpanel.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.css.cascade.ComputedStyle;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.css.values.CssList;
import org.duckdns.hjow.swingwebpanel.css.values.CssValue;
import org.duckdns.hjow.swingwebpanel.dom.Element;

/**
 * Measures and places a group of paired ruby columns in the surrounding inline flow.
 * 주변 인라인 흐름에 들어갈 루비 열 묶음의 크기를 구하고 배치한다.
 */
final class RubyLayout {

    /** A level above the base line. 기반 줄 위의 주석 수준. */
    static final int OVER = 0;
    /** A level below the base line. 기반 줄 아래의 주석 수준. */
    static final int UNDER = 1;
    /** A vertical annotation level to the right of horizontal bases. 가로 기반 오른쪽의 세로 주석 수준. */
    static final int SIDE = 2;

    /** An internal wrap shared by the populated rows of one column. 한 열에서 내용이 있는 수준들이 공유하는 내부 줄바꿈. */
    private static final class ColumnSplit {
        /** Index of the source column. 원본 열 위치. */
        final int column;
        /** Paired fragments in line order. 줄 순서에 따른 대응 조각. */
        final List<LayoutBox> fragments;

        /**
         * Records the split so its first and last fragments can merge with neighboring columns.
         * 처음과 마지막 조각을 인접 열과 병합할 수 있도록 분리 결과를 기록한다.
         * @param column index of the source column / 원본 열 위치
         * @param fragments paired fragments in line order / 줄 순서의 대응 조각
         */
        ColumnSplit(int column, List<LayoutBox> fragments) {
            this.column = column;
            this.fragments = fragments;
        }
    }

    /** Intrinsic column boundaries and sizing information for rows that share space. 열의 고유 경계와 공간을 공유하는 수준의 크기 정보. */
    private static final class Columns {
        /** Column start and end positions. 열의 시작과 끝 위치. */
        final double[] edges;
        /** Total intrinsic widths of the shared rows, in layout order. 배치 순서의 공유 수준 고유 너비 합계. */
        final double[] mergedWidth;
        /** Alignment of each shared row, or null for an independently aligned row. 공유 수준의 정렬값. 개별 정렬이면 null. */
        final String[] mergedAlign;
        /** Direction of the shared levels, in layout order. 배치 순서로 기록하는 공유 수준의 오른쪽에서 왼쪽 방향. */
        final boolean[] mergedRtl;
        /** Width occupied to the right of each base, or null when there are no side annotations. 기반 오른쪽의 주석 폭. 옆 주석이 없으면 null. */
        final double[] sideWidths;
        /** Whether the base level's columns advance from the right. 기반 수준의 열이 오른쪽부터 진행하는지 여부. */
        final boolean rtl;

        /**
         * Allocates measurement results for a group. 묶음의 측정 결과를 담는 배열을 만든다.
         * @param count number of columns / 열의 수
         * @param levels number of levels if merging is possible, otherwise zero / 병합할 수 있을 때의 수준 수. 아니면 0
         * @param hasSide whether the group has side annotations / 이 묶음에 옆 주석이 있는지 여부
         * @param rtl whether the bases are ordered from right to left / 기반의 순서가 오른쪽에서 왼쪽인지 여부
         */
        Columns(int count, int levels, boolean hasSide, boolean rtl) {
            edges = new double[count + 1];
            mergedWidth = levels == 0 ? null : new double[levels];
            mergedAlign = levels == 0 ? null : new String[levels];
            mergedRtl = levels == 0 ? null : new boolean[levels];
            sideWidths = hasSide ? new double[count] : null;
            this.rtl = rtl;
        }

        /**
         * Gets the left edge of the selected base column. 주어진 기반 열의 왼쪽 끝을 구한다.
         * @param column the base column index / 기반 열의 위치
         * @return the left edge / 왼쪽 끝
         */
        double baseStart(int column) {
            return rtl ? edges[edges.length - 1] - edges[column + 1] : edges[column];
        }

        /**
         * Gets the end of the base column excluding its side annotations. 옆 주석을 제외한 기반 열의 끝 위치를 구한다.
         * @param column the base column index / 기반 열의 위치
         * @return the right edge of its base / 기반의 오른쪽 끝
         */
        double baseEnd(int column) {
            double edge = rtl ? edges[edges.length - 1] - edges[column] : edges[column + 1];
            return edge - (sideWidths == null ? 0 : sideWidths[column]);
        }
    }

    /** The base and annotation rows in line-over to line-under order. 줄 위쪽에서 아래쪽 순서로 정렬된 기반 및 주석 수준. */
    private final LayoutBox[][] rows;
    /** The index of the base row in layout order. 배치 순서에서 기반 수준의 위치. */
    private final int baseRow;
    /** Index of the first side annotation in the row array, or the number of rows. 수준 배열에서 첫 옆 주석의 위치. 없으면 배열 크기. */
    private final int sideStart;
    /** Maps each level in source order to its row in visual order. 원본 수준 순서를 배치 수준 위치로 대응시킨다. */
    private final int[] levelOrder;
    /** The last base box, if it may lose whitespace when the surrounding line ends. 주변 줄 끝에서 공백이 사라질 수 있는 마지막 기반 상자. */
    private final LayoutBox trailingBase;
    /** The style directly containing that base's last collapsible space, if present. 마지막 접히는 기반 공백을 직접 포함하는 상자의 스타일. 공백이 없으면 null. */
    final ComputedStyle trailingSpaceStyle;
    /** Whether this group is an inter-unit or inter-segment space. 이 묶음이 단위 또는 세그먼트 사이 공백인지 여부. */
    final boolean whitespace;
    /** Whether the outer line may trim this whitespace group. 바깥 줄에서 공백 묶음을 제거할 수 있는지 여부. */
    final boolean collapsibleGap;
    /** Whether the gap has both collapsible and preserved levels. 공백 열에 접히는 수준과 보존하는 수준이 함께 있는지 여부. */
    private final boolean mixedGap;
    /** Whether the source of the inter-segment gap contains a line break. 세그먼트 사이 공백의 원본에 줄 끝이 있는지 여부. */
    final boolean segmentBreak;
    /** The element containing the bases of these columns. 이 열들의 기반을 포함하는 요소. */
    final Element baseLevel;
    /** The wrapping style of that level. 해당 수준의 줄바꿈 스타일. */
    final ComputedStyle baseLevelStyle;
    /** Styles of the annotation containers that request width sharing, in source order. 공간 공유를 요청한 주석 컨테이너의 스타일을 원본 순서로 담는다. */
    private final ComputedStyle[] mergeStyles;
    /** The inter-unit columns of a merged group. 병합 묶음 안에서 단위 사이 공백인 열. */
    private final boolean[] spaceColumns;
    /** Explicit level decorations in source order, or null. 원본 순서의 수준별 명시적 텍스트 장식. 없으면 null. */
    private final ComputedStyle[] levelDecorations;
    /** Decoration styles inherited by the base level from ruby and nearby ancestors. 루비와 가까운 조상에서 기반 수준에 전파된 장식 스타일. */
    private final List<ComputedStyle> baseDecorations;
    /** The source segment's ordinal within the enclosing ruby element. 루비 요소 안에서 원본 세그먼트의 순서. */
    final int segmentIndex;

    /**
     * Attaches the content boxes so the regular layout and paint walks can reach their original nodes.
     * 일반 배치 및 그리기 과정에서 원래 노드를 찾을 수 있도록 내용 상자를 붙인다.
     * @param group the parent box / 부모 상자
     * @param rows boxes by row and column / 수준 및 열별 상자
     * @param direction placement of each level relative to the base / 기반에 대한 각 수준의 배치 방향
     * @param whitespace whether the group contains only whitespace / 묶음이 공백만 포함하는지 여부
     * @param segmentBreak whether this inter-segment space includes a source line break / 이 세그먼트 사이 공백의 원본에 줄 끝이 있는지 여부
     * @param baseLevel the element containing the bases / 기반을 포함하는 요소
     * @param baseLevelStyle its computed style / 해당 요소의 계산 스타일
     * @param mergeStyles styles of levels requesting width sharing, or null / 공간을 공유하려는 수준의 스타일. 없으면 null
     * @param spaceColumns the inter-unit columns of a merged group, or null / 병합 묶음의 단위 사이 공백 열. 없으면 null
     * @param levelDecorations explicit level decoration styles in source order, or null / 원본 순서의 수준별 명시적 장식 스타일. 없으면 null
     * @param baseDecorations decoration styles propagated from the container or its ancestors / 컨테이너 또는 조상에서 기반 수준에 전파된 장식 스타일
     * @param segmentIndex the enclosing ruby segment ordinal / 바깥 루비 세그먼트의 순서
     * @param attach whether to link the cells immediately, before frame assignment / 프레임 배정 전에 지금 상자를 연결할지 여부
     */
    RubyLayout(LayoutBox group, List<LayoutBox[]> rows, int[] direction, boolean whitespace, boolean segmentBreak, Element baseLevel, ComputedStyle baseLevelStyle,
            ComputedStyle[] mergeStyles, boolean[] spaceColumns, ComputedStyle[] levelDecorations, List<ComputedStyle> baseDecorations, int segmentIndex,
            boolean attach) {
        this.whitespace = whitespace;
        this.segmentBreak = segmentBreak;
        this.baseLevel = baseLevel;
        this.baseLevelStyle = baseLevelStyle;
        this.mergeStyles = mergeStyles;
        this.spaceColumns = spaceColumns;
        this.levelDecorations = levelDecorations;
        this.baseDecorations = baseDecorations;
        this.segmentIndex = segmentIndex;
        int overCount = 0;
        int interlinearCount = rows.size();
        // 기반 위에 놓일 주석 수준의 수가 배치 순서에서 기반의 위치가 된다.
        for (int i = 1; i < direction.length; i++) {
            if (direction[i] == OVER) {
                overCount++;
            } else if (direction[i] == SIDE) {
                interlinearCount--;
            }
        }
        baseRow = overCount;
        sideStart = interlinearCount;
        this.rows = new LayoutBox[rows.size()][];
        levelOrder = new int[rows.size()];
        levelOrder[0] = baseRow;
        this.rows[baseRow] = rows.get(0);
        int over = baseRow - 1;
        int below = baseRow + 1;
        int beside = sideStart;
        // 같은 쪽에 놓이는 수준은 기반에서 바깥쪽으로 차례로 쌓는다.
        for (int i = 1; i < rows.size(); i++) {
            levelOrder[i] = direction[i] == SIDE ? beside++ : direction[i] == UNDER ? below++ : over--;
            this.rows[levelOrder[i]] = rows.get(i);
        }
        LayoutBox[] bases = this.rows[baseRow];
        ComputedStyle lastStyle = null;
        // 각 기반의 내부 줄은 끝 공백을 넘겨주고, 묶음 마지막의 공백만 바깥 줄에서 제거할 수 있다.
        for (int i = 0; !whitespace && i < bases.length; i++) {
            lastStyle = trailingSpaceIn(bases[i]);
            if (lastStyle != null) {
                bases[i].keepRubyTrailingSpace = true;
            }
        }
        trailingSpaceStyle = lastStyle;
        trailingBase = lastStyle == null ? null : bases[bases.length - 1];
        boolean collapsible = whitespace;
        boolean containsCollapsible = false;
        // 모든 수준의 공백 처리 정책을 읽는다.
        for (LayoutBox[] row : rows) {
            // 대응하는 내용이 없는 열에는 적용할 공백 정책이 없다.
            for (LayoutBox box : row) {
                if (box != null) {
                    boolean collapses = Css.collapsesSpaces(box.style);
                    collapsible &= collapses;
                    containsCollapsible |= collapses;
                }
            }
        }
        collapsibleGap = collapsible;
        mixedGap = whitespace && !collapsible && containsCollapsible;
        if (attach) {
            attachCells(group, false);
        }
    }

    /**
     * Links retained cells in source order when a group is installed into the layout tree.
     * 묶음이 배치 트리에 들어갈 때 남은 단위를 원본 순서로 연결한다.
     * @param group the group receiving the cells / 단위를 받을 묶음
     * @param trimGap whether to omit collapsible gap levels / 접힐 공백 수준을 제외할지 여부
     */
    private void attachCells(LayoutBox group, boolean trimGap) {
        group.children.clear();
        // 추측으로 잰 묶음이 채택되기 전까지는 원래 상자의 부모를 바꾸지 않는다.
        for (int index : levelOrder) {
            // 기반부터 주석까지 원본 순서로 붙인다.
            for (LayoutBox box : rows[index]) {
                if (box != null && (!trimGap || keepsSpace(box))) {
                    group.add(box);
                }
            }
        }
    }

    /**
     * Identifies the style of a collapsible space ending a base's normal inline flow.
     * 기반의 일반 인라인 흐름 끝에 있는 접히는 공백의 스타일을 찾는다.
     * @param base the base box, if present / 기반 상자 또는 null
     * @return the space's style, or null / 공백의 스타일 또는 null
     */
    private static ComputedStyle trailingSpaceIn(LayoutBox base) {
        if (base == null || base.items == null) {
            return null;
        }
        // 마지막 텍스트나 실제 줄 내용까지 서식 경계 상자를 건너뛴다.
        for (int i = base.items.size() - 1; i >= 0; i--) {
            InlineItem item = base.items.get(i);
            if (item.kind == InlineItem.Kind.TEXT && !item.text.isEmpty()) {
                char last = item.text.charAt(item.text.length() - 1);
                boolean segmentBreak = last == '\n' || last == '\r';
                boolean space = last == ' ' || last == '\t' || last == '\f'
                        || segmentBreak && !"pre-line".equals(Css.whiteSpace(item.style));
                return space && Css.collapsesSpaces(item.style) ? item.style : null;
            }
            if (item.kind == InlineItem.Kind.BREAK || item.kind == InlineItem.Kind.ATOMIC) {
                return null;
            }
        }
        return null;
    }

    /**
     * Appends only the base content for line break analysis. 줄바꿈을 판단할 때 주석을 제외하고 기반 내용만 더한다.
     * @param text destination for the base text / 기반 텍스트를 담는 곳
     */
    void appendBaseText(StringBuilder text) {
        // 걸친 주석 그룹에 기반이 여러 개 있으면 논리 순서로 이어 붙인다.
        for (int column = 0; column < rows[baseRow].length; column++) {
            appendBaseText(column, text);
        }
    }

    /**
     * Appends one column's base text for finding soft breaks across a merged group. 병합 묶음의 소프트 줄바꿈을 구하도록 열 하나의 기반 텍스트를 추가한다.
     * @param column the base column / 기반 열
     * @param text destination for the base text / 기반 텍스트를 담는 곳
     */
    void appendBaseText(int column, StringBuilder text) {
        LayoutBox base = rows[baseRow][column];
        if (base != null) {
            appendBreakText(base, text);
        }
    }

    /**
     * Gets the boundary style after a base, using the box that contains any disappearing space.
     * 기반 뒤 경계에서 사라지는 공백을 포함한 상자의 스타일을 우선 사용한다.
     * @param column the base column / 기반 열
     * @return the applicable wrapping style / 적용되는 줄바꿈 스타일
     */
    ComputedStyle styleAfter(int column) {
        ComputedStyle spaceStyle = isSpaceColumn(column) ? null : trailingSpaceIn(rows[baseRow][column]);
        return spaceStyle == null ? baseLevelStyle : spaceStyle;
    }

    /**
     * Checks whether the column consists of inter-unit whitespace. 단위 사이 공백 열인지 확인한다.
     * @param column the column to check / 확인할 열
     * @return whether it is whitespace / 공백 열인지 여부
     */
    boolean isSpaceColumn(int column) {
        return spaceColumns != null && spaceColumns[column];
    }

    /**
     * Returns the number of columns eligible to split between bases. 기반 사이에서 나눌 수 있는 묶음의 열 수를 반환한다.
     * @return the number of columns, or zero if unsplittable / 열 수. 분리할 수 없는 묶음이면 0
     */
    int breakableColumnCount() {
        int columns = rows[baseRow].length;
        if (mergeStyles == null || columns < 2) {
            return 0;
        }
        // 실제로 여러 기반에 걸친 주석이 있으면 해당 묶음은 열 사이에서 나누지 않는다.
        for (LayoutBox[] row : rows) {
            if (row.length < columns && row[0] != null) {
                return 0;
            }
        }
        return columns;
    }

    /**
     * Reads the inline source without reintroducing hidden nodes or annotation text.
     * 숨겨진 노드나 주석을 되살리지 않고 배치 대상 인라인 원문을 읽는다.
     * @param box the source box / 원본 상자
     * @param text destination for the base text / 기반 텍스트를 담는 곳
     */
    private static void appendBreakText(LayoutBox box, StringBuilder text) {
        if (box.items != null) {
            // 글자와 줄바꿈 기회를 모으고 원자적 요소는 텍스트 흐름의 객체 문자로 나타낸다.
            for (InlineItem item : box.items) {
                if (item.kind == InlineItem.Kind.TEXT) {
                    text.append(TextTransform.apply(item.text, Css.kw(item.style, Prop.TEXT_TRANSFORM)));
                } else if (item.kind == InlineItem.Kind.BREAK) {
                    text.append('\n');
                } else if (item.kind == InlineItem.Kind.OPPORTUNITY) {
                    text.append('\u200b');
                } else if (item.kind == InlineItem.Kind.ATOMIC) {
                    if (item.box.ruby == null) {
                        text.append('\ufffc');
                    } else {
                        item.box.ruby.appendBaseText(text);
                    }
                }
            }
        } else {
            // 기반 내부에 익명 블록 상자가 있으면 그 안의 인라인 원문도 읽는다.
            for (LayoutBox child : box.children) {
                appendBreakText(child, text);
            }
        }
    }

    /**
     * Checks a keyword of the possibly combined ruby-position value. 조합일 수 있는 ruby-position 값의 키워드를 확인한다.
     * @param value the computed value / 계산한 값
     * @param keyword the keyword to find / 찾을 키워드
     * @return whether the value contains the keyword / 값에 해당 키워드가 있는지 여부
     */
    static boolean hasKeyword(CssValue value, String keyword) {
        if (value instanceof CssList) {
            // 조합 값에서 지정된 키워드를 찾는다.
            for (CssValue item : ((CssList) value).getItems()) {
                if (item.isKeyword(keyword)) {
                    return true;
                }
            }
            return false;
        }
        return value != null && value.isKeyword(keyword);
    }

    /**
     * Splits one ruby column where all populated levels have an internal soft break.
     * 내용이 있는 모든 수준에 소프트 줄바꿈 기회가 있을 때 루비 열을 나눈다.
     * @param layouter the block layouter / 블록 배치기
     * @param original the unbroken column / 줄을 나누기 전의 열
     * @param available available inline space / 사용 가능한 인라인 너비
     * @param fullWidth the unbroken column's width / 줄을 나누기 전의 열 너비
     * @return the paired fragments, or null if any level cannot wrap / 대응한 조각. 나눌 수 없는 수준이 있으면 null
     */
    List<LayoutBox> fragments(BlockLayouter layouter, LayoutBox original, double available, double fullWidth) {
        if (whitespace || rows.length < 2 || rows[baseRow].length != 1 || rows[baseRow][0] == null) {
            return null;
        }
        int count = Integer.MAX_VALUE;
        List<List<int[]>> cuts = new ArrayList<List<int[]>>(rows.length);
        // 모든 수준에서 같은 비율의 길이로 줄을 재고 부족하면 더 좁은 곳에서 소프트 줄바꿈 기회를 찾는다.
        for (int i = 0; i < rows.length; i++) {
            LayoutBox box = rows[i][0];
            if (box == null) {
                cuts.add(null);
                continue;
            }
            if (i >= sideStart || !fragmentable(box)) {
                // 글자 옆 주석과 분리할 수 없는 서식은 열 안에서 나누지 않는다.
                return null;
            }
            double room = Math.max(0, layouter.contentMax(box) * available / fullWidth);
            List<int[]> positions = layouter.inline.rubyCuts(box, room);
            if (positions.isEmpty() && room > 0) {
                positions = layouter.inline.rubyCuts(box, 0);
            }
            if (positions.isEmpty()) {
                return null;
            }
            cuts.add(positions);
            count = Math.min(count, positions.size() + 1);
        }
        List<LayoutBox> fragments = new ArrayList<LayoutBox>(count);
        int[] direction = directions();
        LayoutBox[][] splitRows = new LayoutBox[rows.length][];
        // 각 수준의 원본 흐름을 한 번만 순회하여 대응 조각들을 준비한다.
        for (int i = 0; i < rows.length; i++) {
            if (cuts.get(i) != null) {
                splitRows[i] = splitRow(rows[i][0], cuts.get(i), count);
            }
        }
        // 줄바꿈 기회가 가장 적은 수준에 조각 수를 맞추고 각 수준의 길이를 고르게 나눈다.
        for (int part = 0; part < count; part++) {
            List<LayoutBox[]> fragmentRows = new ArrayList<LayoutBox[]>(rows.length);
            // 새 조각을 만들 때 기반과 주석의 원본 순서와 노드를 보존한다.
            for (int row : levelOrder) {
                LayoutBox fragment = splitRows[row] == null ? null : splitRows[row][part];
                fragmentRows.add(new LayoutBox[] { fragment });
            }
            LayoutBox group = fragmentBox(original);
            group.ruby = new RubyLayout(group, fragmentRows, direction, false, false, baseLevel, baseLevelStyle, mergeStyles, null, levelDecorations,
                    baseDecorations, segmentIndex, true);
            fragments.add(group);
        }
        return fragments;
    }

    /**
     * Divides a merged group into line fragments, measuring each candidate with the annotations on that line only.
     * 후보에 들어갈 주석만으로 폭을 재면서 병합 묶음을 줄 조각으로 나눈다.
     * @param layouter the block layouter / 블록 배치기
     * @param original the unsplit group box / 나누기 전의 묶음 상자
     * @param ends legal exclusive column limits, including the end of the group / 묶음 끝을 포함한 허용 열 끝 위치
     * @param available room on the first line / 첫 줄에서 남은 너비
     * @param nextWidth room on following lines / 다음 줄에서 사용 가능한 너비
     * @return the line fragments, or null if the group stays together / 줄 조각들. 한 줄에 유지되면 null
     */
    List<LayoutBox> mergedFragments(BlockLayouter layouter, LayoutBox original, int[] ends, double available, double nextWidth) {
        List<LayoutBox> fragments = new ArrayList<LayoutBox>();
        int start = 0;
        double room = available;
        RubyLayout continuation = null;
        // 첫 줄에서 공간을 사용한 다음 각 후속 줄에 들어가는 가장 긴 열 범위를 고른다.
        for (int first = 0; first < ends.length;) {
            int fit = farthestFit(layouter, original, ends, first, start, continuation, room);
            int end = ends[fit];
            LayoutBox group = slice(original, start, end, continuation, null, true);
            ColumnSplit split = fit == first && group.ruby.edgeWidth(layouter) > room + InlineLayouter.EPS
                    ? splitColumn(layouter, original, start, end, continuation, room) : null;
            if (split == null) {
                fragments.add(group);
                start = end;
                first = fit + 1;
                continuation = null;
            } else {
                // 첫 조각은 앞 열과 병합하고, 끝 조각부터는 다음 줄의 전체 너비로 다시 잰다.
                List<LayoutBox> parts = split.fragments;
                fragments.add(split.column == start ? parts.get(0)
                        : slice(original, start, split.column + 1, continuation, parts.get(0).ruby, true));
                fragments.addAll(parts.subList(1, parts.size() - 1));
                start = split.column;
                continuation = parts.get(parts.size() - 1).ruby;
            }
            room = nextWidth;
        }
        return fragments.size() > 1 ? fragments : null;
    }

    /**
     * Looks inside an overwide interval when no legal column boundary fits.
     * 허용된 열 경계가 줄에 들어오지 않으면 너비를 넘긴 범위에서 열 내부 줄바꿈을 찾는다.
     * @param layouter the block layouter / 블록 배치기
     * @param original the unsplit group box / 나누기 전의 묶음 상자
     * @param start the first column / 첫 열
     * @param end the exclusive end / 끝 열 다음 위치
     * @param continuation a remaining fragment of the first column, or null / 첫 열의 남은 조각 또는 null
     * @param room available inline space / 사용 가능한 인라인 너비
     * @return the first synchronized split, or null / 모든 수준에서 가능한 첫 분리 결과 또는 null
     */
    private ColumnSplit splitColumn(BlockLayouter layouter, LayoutBox original, int start, int end, RubyLayout continuation, double room) {
        // 앞의 열을 같은 줄에 유지하면서 기반과 모든 주석을 함께 나눌 수 있는 열을 찾는다.
        for (int column = start; column < end; column++) {
            if (isSpaceColumn(column)) {
                continue;
            }
            double available = room;
            if (column > start) {
                RubyLayout prefix = slice(original, start, column, continuation, null, false).ruby;
                available -= prefix.measuredWidth(layouter, false);
                if (available <= InlineLayouter.EPS) {
                    break;
                }
            }
            LayoutBox single = slice(original, column, column + 1, column == start ? continuation : null, null, false);
            double width = single.ruby.measuredWidth(layouter, false);
            if (width > InlineLayouter.EPS) {
                List<LayoutBox> parts = single.ruby.fragments(layouter, single, Math.min(available, width - 1), width);
                if (parts != null) {
                    return new ColumnSplit(column, parts);
                }
            }
        }
        return null;
    }

    /**
     * Finds the farthest legal end that fits, using at least the first unbreakable part to make progress.
     * 너비에 맞는 가장 먼 허용 경계를 찾고 최소한 첫 번째 분리 불가 부분은 사용한다.
     * @param layouter the block layouter / 블록 배치기
     * @param original the unsplit group box / 나누기 전의 묶음 상자
     * @param ends permitted column boundaries / 허용 열 경계
     * @param first index of the first legal end / 첫 허용 경계의 배열 위치
     * @param start the starting column / 시작 열
     * @param continuation a remaining fragment of the first column, or null / 첫 열의 남은 조각 또는 null
     * @param room available inline width / 사용 가능한 인라인 너비
     * @return index of the selected end / 선택한 끝 경계의 배열 위치
     */
    private int farthestFit(BlockLayouter layouter, LayoutBox original, int[] ends, int first, int start, RubyLayout continuation, double room) {
        int low = first;
        int high = first + 1;
        // 멀리 있는 경계를 바로 재지 않고 적합한 범위를 배수로 넓혀 좁은 줄의 측정 비용을 줄인다.
        while (high < ends.length && slice(original, start, ends[high], continuation, null, true).ruby.edgeWidth(layouter) <= room + InlineLayouter.EPS) {
            low = high;
            high = (int) Math.min(ends.length, first + 2L * (high - first));
        }
        // 적합한 경계와 들어가지 않는 경계 사이에서 마지막 적합 위치를 찾는다.
        while (high - low > 1) {
            int middle = low + (high - low) / 2;
            if (slice(original, start, ends[middle], continuation, null, true).ruby.edgeWidth(layouter) <= room + InlineLayouter.EPS) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return low;
    }

    /**
     * Creates an unlinked candidate fragment without altering the source cells' layout parents.
     * 원본 단위의 배치 부모를 바꾸지 않고 연결 전 후보 조각을 만든다.
     * @param original the unsplit group box / 나누기 전의 묶음 상자
     * @param start the first retained column / 처음 남기는 열
     * @param limit the exclusive last column / 마지막 열 뒤의 위치
     * @param firstPart replacement for the first column, or null / 첫 열을 대신할 조각 또는 null
     * @param lastPart replacement for the last column, or null / 끝 열을 대신할 조각 또는 null
     * @param trimGap whether to omit collapsible whitespace at a break / 줄 끝의 접히는 공백을 뺄지 여부
     * @return a group containing the selected columns / 선택한 열을 담은 묶음
     */
    private LayoutBox slice(LayoutBox original, int start, int limit, RubyLayout firstPart, RubyLayout lastPart, boolean trimGap) {
        int count = rows[baseRow].length;
        int end = limit;
        // 줄 끝에서 모든 수준이 접히는 공백 열은 아예 분리 묶음에서 빼고 남은 열로 크기를 구한다.
        while (trimGap && limit < count && end > start + 1 && isSpaceColumn(end - 1) && !preservesGap(end - 1)) {
            end--;
        }
        List<LayoutBox[]> parts = new ArrayList<LayoutBox[]>(rows.length);
        // 모든 수준에서 같은 열 범위를 고른다. 숨은 걸친 주석에는 배치할 상자가 없다.
        for (int level : levelOrder) {
            LayoutBox[] part = rows[level].length == count ? Arrays.copyOfRange(rows[level], start, end) : new LayoutBox[end - start];
            if (firstPart != null) {
                part[0] = firstPart.rows[level][0];
            }
            if (lastPart != null) {
                part[part.length - 1] = lastPart.rows[level][0];
            }
            // 남는 혼합 공백 열에서는 접히는 수준의 상자만 제외한다.
            for (int i = end - 1; trimGap && limit < count && i >= start && isSpaceColumn(i); i--) {
                if (!keepsSpace(part[i - start])) {
                    part[i - start] = null;
                }
            }
            parts.add(part);
        }
        boolean[] spaces = spaceColumns == null ? null : Arrays.copyOfRange(spaceColumns, start, end);
        LayoutBox group = fragmentBox(original);
        group.ruby = new RubyLayout(group, parts, directions(), false, false, baseLevel, baseLevelStyle, mergeStyles, spaces, levelDecorations,
                baseDecorations, segmentIndex, false);
        return group;
    }

    /**
     * Checks whether the whitespace column has at least one preserving level. 공백 열에 보존 수준이 있는지 확인한다.
     * @param column the whitespace column / 공백 열
     * @return true if some part of the gap remains at a line end / 줄 끝에서도 공백의 일부가 남으면 true
     */
    private boolean preservesGap(int column) {
        // 접히지 않는 수준이 하나라도 있으면 그 수준의 공백은 남는다.
        for (LayoutBox[] row : rows) {
            if (row.length == rows[baseRow].length && keepsSpace(row[column])) {
                return true;
            }
        }
        return false;
    }

    /**
     * Reconstructs the original placement sides in source order. 주석 수준의 원래 배치 방향을 원본 순서대로 복원한다.
     * @return where each level is placed around the base / 기반에 대한 각 수준의 배치 방향
     */
    private int[] directions() {
        int[] direction = new int[rows.length];
        // 기반 이후의 각 주석 수준에서 실제 배치 방향을 읽는다.
        for (int i = 1; i < rows.length; i++) {
            direction[i] = levelOrder[i] >= sideStart ? SIDE : levelOrder[i] > baseRow ? UNDER : OVER;
        }
        return direction;
    }

    /**
     * Checks whether the unit can split independently of positioned or nested formatting contexts.
     * 위치 지정이나 중첩 인라인 서식 문맥의 영향 없이 단위를 나눌 수 있는지 확인한다.
     * @param box the base or annotation unit / 기반 또는 주석 단위
     * @return whether the normal inline probe can split it / 일반 인라인 탐색으로 단위를 나눌 수 있는지 여부
     */
    private static boolean fragmentable(LayoutBox box) {
        if (box.orthRoot || box.items == null) {
            return false;
        }
        // 흐름 밖의 항목과 안쪽 루비의 원자적 배치는 이 단위에서 별도로 나누지 않는다.
        for (InlineItem item : box.items) {
            if (item.kind == InlineItem.Kind.ABS || item.kind == InlineItem.Kind.FLOAT
                    || (item.kind == InlineItem.Kind.ATOMIC && item.box.ruby != null)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Copies box properties used by ruby layout before computing a fragment's geometry.
     * 조각의 기하를 구하기 전에 루비 배치가 사용하는 상자 속성을 복사한다.
     * @param original the unsplit box / 나누기 전의 상자
     * @return an empty box with the same source and style / 같은 원본과 스타일을 가진 빈 상자
     */
    private static LayoutBox fragmentBox(LayoutBox original) {
        LayoutBox box = new LayoutBox(original.type, original.node, original.style);
        box.frame = original.frame;
        box.parentFrame = original.parentFrame;
        box.inlineLevel = original.inlineLevel;
        box.rubyAnnotation = original.rubyAnnotation;
        box.rubyAlignmentParent = original.rubyAlignmentParent;
        box.bfcRoot = original.bfcRoot;
        box.decoration = original.decoration;
        box.posKind = original.posKind;
        box.hasZ = original.hasZ;
        box.zIndex = original.zIndex;
        return box;
    }

    /**
     * Divides a row into independently formatted ranges while keeping its open inline elements around each range.
     * 수준을 따로 배치할 범위로 나누고 각 범위를 둘러싼 인라인 요소를 이어 붙인다.
     * @param original the unit before splitting / 분리 전 단위 상자
     * @param cuts soft break boundaries / 소프트 줄바꿈 경계
     * @param count total number of fragments / 전체 조각 수
     * @return the unit fragments in logical order / 논리 순서의 단위 조각들
     */
    private static LayoutBox[] splitRow(LayoutBox original, List<int[]> cuts, int count) {
        LayoutBox[] fragments = new LayoutBox[count];
        List<LayoutBox> open = new ArrayList<LayoutBox>();
        int[] start = { 0, 0 };
        // 수준의 각 조각에 실제 항목과 이어지는 인라인 시작·끝을 넣는다.
        for (int part = 0; part < count; part++) {
            int number = (int) ((part + 1) * (cuts.size() + 1L) / count);
            int[] end = part + 1 == count ? new int[] { original.items.size(), 0 } : cuts.get(number - 1);
            LayoutBox fragment = fragmentBox(original);
            fragment.items = new ArrayList<InlineItem>();
            // 이전 줄에서 열렸던 인라인 요소를 시작 가장자리 없이 다시 연다.
            for (LayoutBox box : open) {
                fragment.items.add(inlineBoundary(InlineItem.Kind.OPEN, box));
            }
            appendItems(original.items, fragment.items, open, start, end);
            // 다음 줄에 이어지는 요소는 끝 가장자리 없이 닫는다.
            for (int i = open.size() - 1; i >= 0; i--) {
                fragment.items.add(inlineBoundary(InlineItem.Kind.CLOSE, open.get(i)));
            }
            fragments[part] = fragment;
            start = end;
        }
        return fragments;
    }

    /**
     * Appends the items within a fragment and tracks which inline elements continue into the next fragment.
     * 조각 범위의 항목을 추가하고 다음 조각에 이어지는 인라인 요소를 기록한다.
     * @param source source inline items / 원본 인라인 항목
     * @param target items in the current fragment / 현재 조각의 항목
     * @param open inline elements that are still open / 아직 열려 있는 인라인 요소
     * @param start fragment start boundary / 조각 시작 경계
     * @param end fragment end boundary / 조각 끝 경계
     */
    private static void appendItems(List<InlineItem> source, List<InlineItem> target, List<LayoutBox> open, int[] start, int[] end) {
        // 시작 항목에 앞 조각의 텍스트가 있으면 나머지만 복사한다. 원자적 항목은 통째로 옮긴다.
        for (int i = start[0]; i < end[0]; i++) {
            InlineItem item = source.get(i).copy();
            if (i == start[0] && start[1] > 0) {
                item.text = item.text.substring(start[1]);
                item.srcOffset += start[1];
            }
            target.add(item);
            if (item.kind == InlineItem.Kind.OPEN) {
                open.add(item.box);
            } else if (item.kind == InlineItem.Kind.CLOSE && !open.isEmpty()) {
                open.remove(open.size() - 1);
            }
        }
        if (end[1] > 0) {
            int offset = start[0] == end[0] ? start[1] : 0;
            InlineItem item = source.get(end[0]).copy();
            item.text = item.text.substring(offset, end[1]);
            item.srcOffset += offset;
            target.add(item);
        }
    }

    /**
     * Creates a continuation marker for an inline element split across ruby fragments.
     * 루비 조각을 넘어 이어지는 인라인 요소의 경계 항목을 만든다.
     * @param kind opening or closing marker / 시작 또는 끝 항목
     * @param box the original inline element / 원래 인라인 요소
     * @return a continuation item without a margin, border, or padding edge / 바깥 여백·테두리·안쪽 여백을 반복하지 않는 경계 항목
     */
    private static InlineItem inlineBoundary(InlineItem.Kind kind, LayoutBox box) {
        InlineItem item = new InlineItem(kind);
        item.box = box;
        return item;
    }

    /**
     * Computes column boundaries using each column's widest box and any spanning annotations.
     * 각 열의 가장 넓은 상자와 여러 열에 걸친 주석의 너비로 열 경계를 계산한다.
     * @param layouter the block layouter / 블록 배치기
     * @param trim whether to omit the collapsible levels of a gap / 공백 열에서 접히는 수준을 제외할지 여부
     * @return the column boundaries and widths of the merged levels / 열 경계와 병합 수준의 너비
     */
    private Columns measure(BlockLayouter layouter, boolean trim) {
        int count = rows[baseRow].length;
        double[] baseWidths = mergeStyles == null || count < 2 ? null : new double[count];
        boolean rtl = "rtl".equals(Css.kw(baseLevelStyle, Prop.DIRECTION));
        Columns metrics = new Columns(count, baseWidths == null ? 0 : rows.length, sideStart < rows.length, rtl);
        double[] positions = metrics.edges;
        int rightmost = rtl ? 0 : count - 1;
        double spanWidth = 0;
        // 한 열의 너비는 대응하는 기반과 주석 중 가장 넓은 상자의 너비이다.
        for (int source = 0; source < rows.length; source++) {
            int level = levelOrder[source];
            LayoutBox[] row = rows[level];
            if (level >= sideStart) {
                // 옆 주석은 대응 기반의 열 폭에 포함하지 않고 기반 다음의 별도 공간을 차지한다.
                for (int i = 0; i < row.length; i++) {
                    int column = row.length < count ? rightmost : i;
                    metrics.sideWidths[column] += outerWidth(layouter, row[i], false);
                }
                continue;
            }
            if (row.length < count) {
                spanWidth = Math.max(spanWidth, outerWidth(layouter, row[0], false));
                continue;
            }
            ComputedStyle merging = baseWidths == null ? null : mergeStyles[source];
            if (merging != null && measureSharedLevel(layouter, trim, metrics, level, row, baseWidths, merging)) {
                // 병합 수준은 각 열 대신 묶음 전체에 필요한 너비를 정한다.
                spanWidth = Math.max(spanWidth, metrics.mergedWidth[level]);
                continue;
            }
            // 같은 열에서 각 수준의 너비를 비교한다.
            for (int i = 0; i < count; i++) {
                if (!trim || !mixedGap || keepsSpace(row[i])) {
                    double width = outerWidth(layouter, row[i], trim);
                    positions[i + 1] = Math.max(positions[i + 1], width);
                    if (baseWidths != null && level == baseRow) {
                        baseWidths[i] = width;
                    }
                }
            }
        }
        double total = 0;
        // 열 너비를 합하여 걸친 주석을 수용하는 데 필요한 여유를 구한다.
        for (int i = 1; i <= count; i++) {
            total += positions[i];
            if (metrics.sideWidths != null && i - 1 != rightmost) {
                // 여러 열에 걸치는 주석은 기반 사이의 옆 주석 공간까지 사용한다.
                total += metrics.sideWidths[i - 1];
            }
        }
        double extra = Math.max(0, spanWidth - total) / count;
        // 걸친 주석이 열 전체보다 넓으면 필요한 공간을 열에 나누어 배정한다.
        for (int i = 1; i <= count; i++) {
            positions[i] += positions[i - 1] + extra + (metrics.sideWidths == null ? 0 : metrics.sideWidths[i - 1]);
        }
        return metrics;
    }

    /**
     * Measures a merged level, or decides that an automatic level can stay separate.
     * 병합 수준의 폭을 재거나 자동 수준을 분리 상태로 둘 수 있는지 판단한다.
     * @param layouter the block layouter / 블록 배치기
     * @param trim whether the enclosing line ends at the group / 바깥 줄이 이 묶음에서 끝나는지 여부
     * @param metrics the measurements being filled / 채울 측정 결과
     * @param level the visual index of this annotation level / 주석 수준의 배치 순서 위치
     * @param row the annotation boxes / 주석 상자
     * @param baseWidths intrinsic widths of the paired bases / 대응 기반의 고유 너비
     * @param style the annotation container style / 주석 컨테이너의 스타일
     * @return true if this row shares space / 이 수준이 공간을 공유하면 true
     */
    private boolean measureSharedLevel(BlockLayouter layouter, boolean trim, Columns metrics, int level, LayoutBox[] row, double[] baseWidths, ComputedStyle style) {
        boolean share = "merge".equals(Css.kw(style, Prop.RUBY_MERGE));
        double width = 0;
        // auto는 대응 기반보다 넓은 주석이 하나라도 있을 때 병합한다.
        for (int i = 0; i < row.length; i++) {
            double advance = outerWidth(layouter, row[i], trim);
            width += advance;
            share |= advance > baseWidths[i];
        }
        if (share) {
            metrics.mergedWidth[level] = width;
            metrics.mergedAlign[level] = Css.kw(style, Prop.RUBY_ALIGN);
            metrics.mergedRtl[level] = "rtl".equals(Css.kw(style, Prop.DIRECTION));
        }
        return share;
    }

    /**
     * Measures one unit at its unwrapped width. 한 단위를 줄을 나누지 않은 너비로 잰다.
     * @param layouter the block layouter / 블록 배치기
     * @param box the unit, or null / 단위 상자 또는 null
     * @param trim whether the enclosing line ends at this group / 바깥 줄이 이 묶음에서 끝나는지 여부
     * @return the margin-box width / 마진 상자 너비
     */
    private double outerWidth(BlockLayouter layouter, LayoutBox box, boolean trim) {
        if (box == null) {
            return 0;
        }
        layouter.edges(box, Double.NaN);
        return contentWidth(layouter, box, trim) + BlockLayouter.hExtras(box) + box.marginLeft + box.marginRight;
    }

    /**
     * Measures the unit in the requested edge state without replacing its normal intrinsic size.
     * 단위의 일반 고유 크기는 유지하고 요청한 줄 가장자리 상태의 너비를 잰다.
     * @param layouter the block layouter / 블록 배치기
     * @param box the base or annotation box / 기반 또는 주석 상자
     * @param trim whether the enclosing line ends at this group / 바깥 줄이 이 묶음에서 끝나는지 여부
     * @return the content width / 내용 너비
     */
    private double contentWidth(BlockLayouter layouter, LayoutBox box, boolean trim) {
        if (!trim || box != trailingBase) {
            return layouter.contentMax(box);
        }
        box.keepRubyTrailingSpace = false;
        try {
            return layouter.inline.widest(box, Double.POSITIVE_INFINITY);
        } finally {
            box.keepRubyTrailingSpace = true;
        }
    }

    /**
     * Returns the group's width for intrinsic inline measurement. 인라인 고유 크기를 잴 때 묶음의 너비를 반환한다.
     * @param layouter the block layouter / 블록 배치기
     * @return the group's inline width / 묶음의 인라인 너비
     */
    double width(BlockLayouter layouter) {
        double[] positions = measure(layouter, false).edges;
        return positions[positions.length - 1];
    }

    /**
     * Tells whether this gap needs to be rebuilt with just its preserved levels at a line edge.
     * 줄 가장자리에서 보존 수준만으로 공백 열을 다시 배치해야 하는지 확인한다.
     * @return whether both white-space policies are present / 두 공백 정책이 함께 있는지 여부
     */
    boolean hasMixedGap() {
        return mixedGap;
    }

    /**
     * Tells whether a trimmed mixed gap still contains a base-level space. 접힌 혼합 공백에 기반 수준의 공백이 남는지 확인한다.
     * @return whether the base gap preserves spaces / 기반 공백이 보존되는지 여부
     */
    boolean keepsBaseGap() {
        return keepsSpace(rows[baseRow][0]);
    }

    /**
     * Measures the group after edge whitespace is trimmed. 줄 가장자리 공백을 접은 묶음의 너비를 구한다.
     * @param layouter the block layouter / 블록 배치기
     * @return the visible width at the line edge / 줄 가장자리에서 보이는 너비
     */
    double edgeWidth(BlockLayouter layouter) {
        return measuredWidth(layouter, true);
    }

    /**
     * Measures a candidate with the requested handling of edge whitespace. 가장자리 공백 처리 방법에 맞춰 후보 폭을 잰다.
     * @param layouter the block layouter / 블록 배치기
     * @param trim whether the candidate ends a line that trims spaces / 후보가 공백을 접는 줄 끝인지 여부
     * @return inline width / 인라인 너비
     */
    private double measuredWidth(BlockLayouter layouter, boolean trim) {
        double[] positions = measure(layouter, trim).edges;
        return positions[positions.length - 1];
    }

    /**
     * Checks whether one row contains preserved spaces. 한 수준의 공백이 보존되는지 확인한다.
     * @param box the whitespace box for the row / 해당 수준의 공백 상자
     * @return true for a populated row that preserves spaces / 내용이 있으며 공백을 보존하는 수준이면 true
     */
    private static boolean keepsSpace(LayoutBox box) {
        return box != null && !Css.collapsesSpaces(box.style);
    }

    /**
     * Places the rows and uses the base row's baseline for alignment with the enclosing line.
     * 각 수준을 배치하고 기반 수준의 기준선으로 바깥 줄에 정렬한다.
     * @param layouter the block layouter / 블록 배치기
     * @param group the outer box of the paired group / 대응 묶음의 바깥 상자
     */
    void layout(BlockLayouter layouter, LayoutBox group) {
        layout(layouter, group, false);
    }

    /**
     * Lays out a ruby group, optionally omitting the collapsible levels of a shared gap.
     * 루비 묶음을 배치한다. 공유 공백 열에서는 접히는 수준을 제외할 수 있다.
     * @param layouter the block layouter / 블록 배치기
     * @param group the outer box of the paired group / 대응 묶음의 바깥 상자
     * @param trim whether to trim whitespace at the line edge / 줄 가장자리에서 공백을 접을지 여부
     */
    void layout(BlockLayouter layouter, LayoutBox group, boolean trim) {
        boolean trimGap = trim && mixedGap;
        attachCells(group, trimGap);
        Columns metrics = measure(layouter, trim);
        double[] positions = metrics.edges;
        int count = positions.length - 1;
        int rightmost = metrics.rtl ? 0 : count - 1;
        group.width = positions[count];
        double[] decorationBaselines = levelDecorations == null && baseDecorations.isEmpty() ? null : new double[sideStart];
        double top = 0;
        // 줄 위쪽 주석, 기반, 줄 아래쪽 주석 순서로 배치한다.
        for (int level = 0; level < sideStart; level++) {
            LayoutBox[] row = rows[level];
            double above = 0;
            double below = 0;
            String mergedAlign = metrics.mergedAlign == null ? null : metrics.mergedAlign[level];
            boolean mergedRtl = mergedAlign != null && metrics.mergedRtl[level];
            double gap = 0;
            double cursor = 0;
            if (mergedAlign != null) {
                int units = 0;
                // 실제 주석 사이에만 추가 간격을 배분한다.
                for (LayoutBox box : row) {
                    if (box != null) {
                        units++;
                    }
                }
                double extra = Math.max(0, metrics.baseEnd(rightmost) - metrics.mergedWidth[level]);
                if ("space-between".equals(mergedAlign) && units > 1) {
                    gap = extra / (units - 1);
                } else if ("space-around".equals(mergedAlign) && units > 0) {
                    gap = extra / units;
                    cursor = gap / 2;
                } else if (!"start".equals(mergedAlign)) {
                    cursor = extra / 2;
                } else if (mergedRtl) {
                    cursor = extra;
                }
            }
            // 수준 안의 상자를 재고 같은 기준선 위·아래에 필요한 최대 공간을 구한다.
            for (int order = 0; order < row.length; order++) {
                int i = mergedRtl ? row.length - 1 - order : order;
                LayoutBox box = row[i];
                if (box == null || (trimGap && !keepsSpace(box))) {
                    continue;
                }
                double left = row.length < count ? 0 : metrics.baseStart(i);
                double right = metrics.baseEnd(row.length < count ? rightmost : i);
                double content = contentWidth(layouter, box, trim);
                double edges = BlockLayouter.hExtras(box) + box.marginLeft + box.marginRight;
                if (mergedAlign != null) {
                    // 병합한 각 주석의 원래 폭을 유지하고 다음 주석과 같은 수준에 이어 붙인다.
                    left = cursor;
                    right = cursor + content + edges;
                    cursor = right + gap;
                } else if (!whitespace) {
                    // 기반과 개별 주석의 내용은 할당된 열의 여유 공간 안에서 정렬한다.
                    content = Math.max(content, right - left - edges);
                }
                double width = content + edges;
                boolean trimBase = trim && box == trailingBase;
                if (trimBase) {
                    box.keepRubyTrailingSpace = false;
                }
                try {
                    layouter.finish(box, content, Double.NaN, null);
                } finally {
                    if (trimBase) {
                        box.keepRubyTrailingSpace = true;
                    }
                }
                double baseline = BlockLayouter.firstBaseline(box);
                box.baseline = Double.isNaN(baseline) ? box.height : baseline;
                box.lx = left + (right - left - width) / 2 + box.marginLeft;
                // 수준의 기준선을 원점으로 삼아 단위가 올라가거나 내려간 양도 줄 공간에 포함한다.
                box.ly = -box.baseline - baselineShift(box);
                above = Math.max(above, box.marginTop - box.ly);
                below = Math.max(below, box.height + box.ly + box.marginBottom);
            }
            double baseline = top + above;
            // 각 단위의 상대 이동을 유지하면서 공통 기준선을 실제 위치로 옮긴다.
            for (LayoutBox box : row) {
                if (box != null && (!trimGap || keepsSpace(box))) {
                    box.ly += baseline;
                }
            }
            if (decorationBaselines != null) {
                decorationBaselines[level] = baseline;
            }
            if (level == baseRow) {
                group.baseline = baseline;
            }
            top = baseline + below;
        }
        group.height = top;
        if (decorationBaselines != null) {
            addLevelDecorations(group, metrics, decorationBaselines, trimGap);
        }
        if (metrics.sideWidths != null) {
            layoutSides(layouter, group, metrics);
        }
        if (group.frame == Css.FRAME_VLR) {
            // vertical-lr의 자식 상자 변환은 블록 시작(왼쪽)이 원점이지만 루비의 줄 위쪽은 오른쪽이다.
            for (LayoutBox box : group.children) {
                box.ly = top - box.ly - box.height;
            }
        }
    }

    /**
     * Resolves the baseline-relative shift of an authored ruby unit in its level's font metrics.
     * 명시적 루비 단위의 기준선 상대 이동을 해당 수준의 글꼴 메트릭으로 계산한다.
     * @param box the measured base or annotation / 크기를 잰 기반 또는 주석
     * @return the upward baseline shift / 기준선의 위쪽 이동량
     */
    private static double baselineShift(LayoutBox box) {
        ComputedStyle parent = box.rubyAlignmentParent;
        String align = Css.kw(box.style, Prop.VERTICAL_ALIGN);
        if (parent == null || "baseline".equals(align) || "top".equals(align) || "bottom".equals(align)) {
            return 0;
        }
        double[] parentFont = FontResolver.metrics(FontResolver.resolve(parent, null));
        double lineHeight = box.style.lineHeightPx();
        if (Double.isNaN(lineHeight)) {
            // normal은 단위 글꼴의 높이를 백분율 기준으로 쓴다.
            double[] font = FontResolver.metrics(FontResolver.resolve(box.style, null));
            lineHeight = font[0] + font[1] + font[2];
        }
        return InlineLayouter.alignment(box.style, box.baseline, box.baseline - box.height, parentFont[0], parentFont[1], parent.fontSizePx(),
                lineHeight)[0];
    }

    /**
     * Attaches paint-only lines covering decorated interlinear levels without changing the dimensions of the group.
     * 묶음의 치수를 바꾸지 않고 장식을 지정한 줄 위·아래 수준 전체에 그리기 전용 선을 붙인다.
     * @param group the paired group / 대응 묶음
     * @param columns measured base column edges / 측정한 기반 열 경계
     * @param baselines fixed baselines of the interlinear levels / 줄 위와 아래 수준의 기준선
     * @param trimGap whether collapsed gap boxes were omitted / 접힌 공백 상자를 뺐는지 여부
     */
    private void addLevelDecorations(LayoutBox group, Columns columns, double[] baselines, boolean trimGap) {
        // 같은 수준에 놓인 단위 사이를 포함해 원래 선의 시작과 끝을 정한다.
        for (int source = 0; source < levelOrder.length; source++) {
            ComputedStyle style = levelDecorations == null ? null : levelDecorations[source];
            boolean propagate = source == 0 && !baseDecorations.isEmpty();
            int level = levelOrder[source];
            if ((style == null && !propagate) || level >= sideStart) {
                continue;
            }
            double start = Double.POSITIVE_INFINITY;
            double end = Double.NEGATIVE_INFINITY;
            double baseline = baselines[level];
            double ascent = 0;
            double descent = 0;
            // 주석이 숨겨졌거나 줄 끝에서 접혔으면 장식 범위에 넣지 않는다.
            for (LayoutBox box : rows[level]) {
                if (box != null && (!trimGap || keepsSpace(box))) {
                    start = Math.min(start, box.lx);
                    end = Math.max(end, box.lx + box.width);
                    double[] metrics = FontResolver.metrics(FontResolver.resolve(box.style, null));
                    ascent = Math.max(ascent, metrics[0]);
                    descent = Math.max(descent, metrics[1]);
                }
            }
            if (end <= start) {
                continue;
            }
            if (propagate) {
                // 상위 장식은 할당한 기반 폭을 덮고 별도 열인 글자 옆 주석의 폭은 비운다.
                for (ComputedStyle ancestor : baseDecorations) {
                    if (columns.sideWidths == null) {
                        addDecorationLine(group, ancestor, 0, group.width, baseline, ascent, descent);
                    } else {
                        // 옆 주석이 끼는 열의 장식은 개별 기반 끝까지만 긋는다.
                        for (int i = 0; i < rows[baseRow].length; i++) {
                            addDecorationLine(group, ancestor, columns.baseStart(i), columns.baseEnd(i), baseline, ascent, descent);
                        }
                    }
                }
            }
            if (style != null) {
                addDecorationLine(group, style, start, end, baseline, ascent, descent);
            }
        }
    }

    /**
     * Attaches a text-decoration line to a ruby group or a side annotation. 루비 묶음이나 옆 주석에 텍스트 장식선을 붙인다.
     * @param group the paired group or a side annotation / 대응 묶음 또는 옆 주석
     * @param style the source of the decoration / 장식의 원본 스타일
     * @param start the start coordinate along the line / 줄 축의 시작 위치
     * @param end the end coordinate along the line / 줄 축의 끝 위치
     * @param baseline the block-axis baseline / 블록 축의 기준선
     * @param ascent the decorated row's ascent / 장식할 수준의 ascent
     * @param descent the decorated row's descent / 장식할 수준의 descent
     */
    static void addDecorationLine(LayoutBox group, ComputedStyle style, double start, double end, double baseline, double ascent, double descent) {
        if (end <= start) {
            return;
        }
        LayoutBox line = new LayoutBox(LayoutBox.Type.RUBY_DECORATION, null, style);
        line.frame = group.frame;
        line.parentFrame = group.frame;
        line.decoration = Css.decoration(style);
        line.font = FontResolver.resolve(style, null);
        line.ascent = ascent;
        line.descent = descent;
        line.lx = start;
        line.ly = baseline - ascent;
        line.width = end - start;
        line.height = ascent + descent;
        line.baseline = ascent;
        group.add(line);
    }

    /**
     * Places vertical annotations to the right of their horizontal bases and includes any additional line height.
     * 세로 주석을 가로 기반 오른쪽에 배치하고 추가로 필요한 줄 높이를 반영한다.
     * @param layouter the block layouter / 블록 배치기
     * @param group the ruby group / 루비 묶음
     * @param metrics the measured columns / 측정한 열
     */
    private void layoutSides(BlockLayouter layouter, LayoutBox group, Columns metrics) {
        int count = rows[baseRow].length;
        int rightmost = metrics.rtl ? 0 : count - 1;
        double[] cursor = new double[count];
        // 각 기반의 오른쪽 끝부터 그 기반에 붙는 주석을 순서대로 놓는다.
        for (int i = 0; i < count; i++) {
            cursor[i] = metrics.baseEnd(i);
        }
        double top = 0;
        double bottom = group.height;
        // 옆 주석 수준은 원본 순서를 유지한다.
        for (int source = 1; source < levelOrder.length; source++) {
            int level = levelOrder[source];
            if (level < sideStart) {
                continue;
            }
            LayoutBox[] row = rows[level];
            ComputedStyle decoration = levelDecorations == null ? null : levelDecorations[source];
            // 걸친 주석은 덮는 기반 중 가장 오른쪽에 놓는다.
            for (int i = 0; i < row.length; i++) {
                LayoutBox box = row[i];
                if (box == null) {
                    continue;
                }
                int column = row.length < count ? rightmost : i;
                LayoutBox base = rows[baseRow][column];
                double baseTop = base == null ? group.baseline : base.ly + base.borderTop + base.paddingTop;
                double baseHeight = base == null ? 0 : Math.max(0, base.height - BlockLayouter.vExtras(base));
                layouter.orthogonal.layoutRubyAnnotation(box, baseHeight, decoration);
                double height = Math.max(0, box.height - BlockLayouter.vExtras(box));
                double inset = "start".equals(Css.kw(box.style, Prop.RUBY_ALIGN)) ? 0 : (baseHeight - height) / 2;
                box.lx = cursor[column] + box.marginLeft;
                box.ly = baseTop + inset - box.borderTop - box.paddingTop;
                cursor[column] += box.marginLeft + box.width + box.marginRight;
                top = Math.min(top, box.ly - box.marginTop);
                bottom = Math.max(bottom, box.ly + box.height + box.marginBottom);
            }
        }
        group.height = bottom - top;
        group.baseline -= top;
        if (top < 0) {
            // 큰 옆 주석이 위로 튀어나오면 묶음 원점을 새 위쪽 경계로 옮긴다.
            for (LayoutBox box : group.children) {
                box.ly -= top;
            }
        }
    }
}
