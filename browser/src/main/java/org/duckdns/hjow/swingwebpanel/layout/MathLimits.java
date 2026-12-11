package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Font;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.dom.Element;

/**
 * Positions MathML overscripts and underscripts about a shared center.
 * MathML 위·아래첨자를 같은 가로 중심에 배치한다.
 */
final class MathLimits extends MathLayout {

    /** The operand that defines the common baseline. 공통 기준선을 정하는 기반 항. */
    private final LayoutBox base;
    /** The centered underscript or null. 가운데에 놓을 아래첨자. 없으면 null. */
    private final LayoutBox under;
    /** The centered overscript or null. 가운데에 놓을 위첨자. 없으면 null. */
    private final LayoutBox over;

    /** Margin-box geometry relative to the base center. 기반 중심을 기준으로 한 margin 상자의 기하. */
    private static final class Placement {
        /** Start of the base margin box. 기반 margin 상자 시작점. */
        final double base;
        /** Start of the underscript margin box. 아래첨자 margin 상자 시작점. */
        final double under;
        /** Start of the overscript margin box. 위첨자 margin 상자 시작점. */
        final double over;
        /** Left edge of the union. 전체 왼쪽 가장자리. */
        final double left;
        /** Total width. 전체 너비. */
        final double width;

        /**
         * Measures the union of the positioned margin boxes. margin 상자를 배치한 전체 범위를 구한다.
         * @param baseWidth base margin width / 기반의 margin 너비
         * @param underWidth underscript margin width / 아래첨자의 margin 너비
         * @param overWidth overscript margin width / 위첨자의 margin 너비
         * @param accent overscript attachment from its left margin edge / 왼쪽 margin 변부터 잰 위첨자의 장식 접점
         * @param correction signed half of the large operator's italic correction / 큰 연산자의 부호 있는 기울임 보정 절반
         */
        Placement(double baseWidth, double underWidth, double overWidth, double accent, double correction) {
            base = -baseWidth / 2;
            under = underWidth > 0 ? -underWidth / 2 - correction : 0;
            over = overWidth > 0 ? -accent + correction : 0;
            left = Math.min(base, Math.min(under, over));
            double right = Math.max(base + baseWidth, Math.max(under + underWidth, over + overWidth));
            width = right - left;
        }
    }

    /**
     * Stores the base and optional scripts. 기반과 선택적 첨자를 보관한다.
     * @param base the main operand / 기반 항
     * @param under underscript or null / 아래첨자. 없으면 null
     * @param over overscript or null / 위첨자. 없으면 null
     */
    MathLimits(LayoutBox base, LayoutBox under, LayoutBox over) {
        this.base = base;
        this.under = under;
        this.over = over;
    }

    /** Measures the horizontal extent of the adjusted operands. 위치를 보정한 항의 가로 범위를 구한다. */
    @Override
    double intrinsic(BlockLayouter layouter, LayoutBox box, boolean max) {
        double available = max ? Double.POSITIVE_INFINITY : 0;
        double above = over == null ? 0 : layouter.atomicOuterWidth(over, available);
        double below = under == null ? 0 : layouter.atomicOuterWidth(under, available);
        double baseWidth = layouter.atomicOuterWidth(base, available);
        return new Placement(baseWidth, below, above, attachment(above, false), correction(box, false)).width;
    }

    /** Stacks the scripts with font-relative fallback clearances. 글꼴에 상대적인 대체 간격을 적용해 첨자를 쌓는다. */
    @Override
    double layout(BlockLayouter layouter, LayoutBox box, double width, double left, double top) {
        layouter.layoutAtomic(base, width);
        if (over != null) {
            layouter.layoutAtomic(over, width);
        }
        if (under != null) {
            layouter.layoutAtomic(under, width);
        }
        MathOperatorStretch.applyInline(layouter, width, base, under, over);
        double above = marginWidth(over);
        Placement placement = new Placement(marginWidth(base), marginWidth(under), above, attachment(above, true), correction(box, true));
        double center = left + (width - placement.width) / 2 - placement.left;
        Font font = FontResolver.resolve(box.style, "x");
        double rule = font.getLineMetrics("x", FontResolver.FRC).getUnderlineThickness();
        double baseTop = top + base.marginTop;
        Element node = (Element) box.node;
        if (over != null) {
            // 장식은 한계보다 가까이 두며 양쪽 margin을 포함한 높이로 자리를 만든다.
            double gap = "true".equalsIgnoreCase(node.getAttributeNS(null, "accent")) ? rule : 3 * rule;
            baseTop += over.marginTop + over.height + over.marginBottom + gap;
        }
        box.baseline = baseTop + baseline(base);
        place(box, base, center + placement.base, baseTop);
        double bottom = baseTop + base.height + base.marginBottom;
        if (under != null) {
            // 아래첨자는 기반의 아래쪽 가장자리에서 간격을 둔 뒤 가운데에 붙인다.
            double gap = "true".equalsIgnoreCase(node.getAttributeNS(null, "accentunder")) ? rule : 3 * rule;
            place(box, under, center + placement.under, bottom + gap + under.marginTop);
            bottom += gap + under.marginTop + under.height + under.marginBottom;
        }
        if (over != null) {
            place(box, over, center + placement.over, top + over.marginTop);
        }
        return bottom - top;
    }

    /**
     * Finds the contact point inside the overscript margin box. 위첨자의 margin 상자 안에서 접점을 구한다.
     * @param width the overscript margin width / 위첨자의 margin 너비
     * @param laidOut whether the text fragment is available / 텍스트 조각을 이미 배치했는지 여부
     * @return distance from the left margin edge / 왼쪽 margin 변부터 잰 거리
     */
    private double attachment(double width, boolean laidOut) {
        if (over == null) {
            return 0;
        }
        LayoutBox fragment = laidOut ? MathGlyphPosition.fragment(over) : null;
        double value = fragment != null && fragment.mathGlyphPosition != null
                ? fragment.mathGlyphPosition.topAccent : MathGlyphPosition.of(over).topAccent;
        if (Double.isNaN(value)) {
            return width / 2;
        }
        if (fragment == null) {
            return over.marginLeft + over.borderLeft + over.paddingLeft + value;
        }
        // 글리프 좌표에 감싼 상자의 위치를 더해 위첨자 margin 변을 기준으로 바꾼다.
        for (LayoutBox child = fragment; child != null && child != over; child = child.parent) {
            value += child.lx;
        }
        return over.marginLeft + value;
    }

    /**
     * Resolves the half correction that shifts limits in opposite directions.
     * 위아래 한계를 반대 방향으로 옮기는 기울임 보정 절반을 계산한다.
     * @param box the limits box / 한계 상자
     * @param laidOut whether the text fragment is available / 텍스트 조각을 이미 배치했는지 여부
     * @return signed half correction / 부호 있는 보정 절반
     */
    private double correction(LayoutBox box, boolean laidOut) {
        if (base.mathOperator == null || !base.mathOperator.largeOperator()) {
            return 0;
        }
        LayoutBox fragment = laidOut ? MathGlyphPosition.fragment(base) : null;
        MathGlyphPosition position = fragment != null ? fragment.mathGlyphPosition : null;
        double value = position == null ? MathGlyphPosition.of(base).italic : position.italic;
        return (box.style.isKeyword(Prop.DIRECTION, "rtl") ? -0.5 : 0.5) * value;
    }

    /**
     * Returns an operand's margin width. 항의 margin 너비를 반환한다.
     * @param box operand or null / 항. 없으면 null
     * @return the width, or zero for an absent operand / 너비. 항이 없으면 0
     */
    private static double marginWidth(LayoutBox box) {
        return box == null ? 0 : box.marginLeft + box.width + box.marginRight;
    }

    /**
     * Attaches one operand at the positioned margin edge and the specified top.
     * 지정한 margin 변과 위쪽 좌표에 항을 붙인다.
     * @param box the limits box / 한계 상자
     * @param operand the positioned child / 배치 대상 자식
     * @param x the physical start of its margin box / margin 상자의 물리적 시작 좌표
     * @param y the top of its border box / border 상자의 위쪽 좌표
     */
    private static void place(LayoutBox box, LayoutBox operand, double x, double y) {
        operand.lx = x + operand.marginLeft;
        operand.ly = y;
        box.add(operand);
    }
}
