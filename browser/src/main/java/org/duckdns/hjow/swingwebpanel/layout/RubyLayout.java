package org.duckdns.hjow.swingwebpanel.layout;

import java.util.List;

/**
 * Measures and places a group of paired ruby columns in the surrounding inline flow.
 * 주변 인라인 흐름에 들어갈 루비 열 묶음의 크기를 구하고 배치한다.
 */
final class RubyLayout {

    /** The base row followed by the annotation rows, nearest first. 기반 수준에 이어 가까운 순서로 배치하는 주석 수준 목록. */
    private final List<LayoutBox[]> rows;

    /**
     * Attaches the content boxes so the regular layout and paint walks can reach their original nodes.
     * 일반 배치 및 그리기 과정에서 원래 노드를 찾을 수 있도록 내용 상자를 붙인다.
     * @param group the parent box / 부모 상자
     * @param rows boxes by row and column / 수준 및 열별 상자
     */
    RubyLayout(LayoutBox group, List<LayoutBox[]> rows) {
        this.rows = rows;
        // 기반을 먼저 붙인 다음 각 주석 수준을 붙인다.
        for (LayoutBox[] row : rows) {
            // 대응하는 내용이 없는 열에는 그릴 상자가 없다.
            for (LayoutBox box : row) {
                if (box != null) {
                    group.add(box);
                }
            }
        }
    }

    /**
     * Computes column boundaries using each column's widest box and any spanning annotations.
     * 각 열의 가장 넓은 상자와 여러 열에 걸친 주석의 너비로 열 경계를 계산한다.
     * @param layouter the block layouter / 블록 배치기
     * @return the column boundaries including the total width / 전체 너비를 포함하는 열 경계
     */
    private double[] boundaries(BlockLayouter layouter) {
        int count = rows.get(0).length;
        double[] positions = new double[count + 1];
        double spanWidth = 0;
        // 한 열의 너비는 대응하는 기반과 주석 중 가장 넓은 상자의 너비이다.
        for (LayoutBox[] row : rows) {
            if (row.length < count) {
                spanWidth = Math.max(spanWidth, outerWidth(layouter, row[0]));
                continue;
            }
            // 같은 열에서 각 수준의 너비를 비교한다.
            for (int i = 0; i < count; i++) {
                positions[i + 1] = Math.max(positions[i + 1], outerWidth(layouter, row[i]));
            }
        }
        double total = 0;
        // 열 너비를 합하여 걸친 주석을 수용하는 데 필요한 여유를 구한다.
        for (int i = 1; i <= count; i++) {
            total += positions[i];
        }
        double extra = Math.max(0, spanWidth - total) / count;
        // 걸친 주석이 열 전체보다 넓으면 필요한 공간을 열에 나누어 배정한다.
        for (int i = 1; i <= count; i++) {
            positions[i] += positions[i - 1] + extra;
        }
        return positions;
    }

    /**
     * Measures one unit at its unwrapped width. 한 단위를 줄을 나누지 않은 너비로 잰다.
     * @param layouter the block layouter / 블록 배치기
     * @param box the unit, or null / 단위 상자 또는 null
     * @return the margin-box width / 마진 상자 너비
     */
    private static double outerWidth(BlockLayouter layouter, LayoutBox box) {
        if (box == null) {
            return 0;
        }
        layouter.edges(box, Double.NaN);
        return layouter.contentMax(box) + BlockLayouter.hExtras(box) + box.marginLeft + box.marginRight;
    }

    /**
     * Returns the group's width for intrinsic inline measurement. 인라인 고유 크기를 잴 때 묶음의 너비를 반환한다.
     * @param layouter the block layouter / 블록 배치기
     * @return the group's inline width / 묶음의 인라인 너비
     */
    double width(BlockLayouter layouter) {
        double[] positions = boundaries(layouter);
        return positions[positions.length - 1];
    }

    /**
     * Places the rows and uses the base row's baseline for alignment with the enclosing line.
     * 각 수준을 배치하고 기반 수준의 기준선으로 바깥 줄에 정렬한다.
     * @param layouter the block layouter / 블록 배치기
     * @param group the outer box of the paired group / 대응 묶음의 바깥 상자
     */
    void layout(BlockLayouter layouter, LayoutBox group) {
        double[] positions = boundaries(layouter);
        int count = positions.length - 1;
        group.width = positions[count];
        double top = 0;
        // 먼저 바깥쪽에 있는 주석부터 배치한 뒤 마지막에 기반을 놓는다.
        for (int level = rows.size() - 1; level >= 0; level--) {
            LayoutBox[] row = rows.get(level);
            double above = 0;
            double below = 0;
            // 수준 안의 상자를 재고 같은 기준선 위·아래에 필요한 최대 공간을 구한다.
            for (int i = 0; i < row.length; i++) {
                LayoutBox box = row[i];
                if (box == null) {
                    continue;
                }
                double left = positions[i];
                double right = positions[row.length < count ? count : i + 1];
                double width = outerWidth(layouter, box);
                layouter.finish(box, layouter.contentMax(box), Double.NaN, null);
                double baseline = BlockLayouter.firstBaseline(box);
                box.baseline = Double.isNaN(baseline) ? box.height : baseline;
                box.lx = left + (right - left - width) / 2 + box.marginLeft;
                above = Math.max(above, box.marginTop + box.baseline);
                below = Math.max(below, box.height - box.baseline + box.marginBottom);
            }
            double baseline = top + above;
            // 수준의 내용이 서로 다른 글꼴을 써도 같은 기준선을 공유하게 한다.
            for (LayoutBox box : row) {
                if (box != null) {
                    box.ly = baseline - box.baseline;
                }
            }
            if (level == 0) {
                group.baseline = baseline;
            }
            top = baseline + below;
        }
        group.height = top;
    }
}
