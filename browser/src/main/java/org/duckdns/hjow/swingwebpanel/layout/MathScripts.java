package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Font;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;

/**
 * Positions the base and one or two postscripts of a MathML script expression.
 * MathML 뒤첨자 수식의 기반과 하나 또는 두 개의 첨자를 배치한다.
 */
final class MathScripts extends MathLayout {

    /** The operand whose baseline is shared with the outer expression. 바깥 수식과 기준선을 공유하는 기반 항. */
    private final LayoutBox base;
    /** The lower postscript, when present. 아래첨자. 없으면 null. */
    private final LayoutBox sub;
    /** The upper postscript, when present. 위첨자. 없으면 null. */
    private final LayoutBox sup;

    /**
     * Stores the operand boxes. 항 상자를 보관한다.
     * @param base the main operand / 기반 항
     * @param sub the lower script or null / 아래첨자. 없으면 null
     * @param sup the upper script or null / 위첨자. 없으면 null
     */
    MathScripts(LayoutBox base, LayoutBox sub, LayoutBox sup) {
        this.base = base;
        this.sub = sub;
        this.sup = sup;
    }

    /** Measures the base plus the wider of the scripts. 기반과 넓은 첨자의 너비 합을 구한다. */
    @Override
    double intrinsic(BlockLayouter layouter, LayoutBox box, boolean max) {
        double available = max ? Double.POSITIVE_INFINITY : 0;
        double lower = sub == null ? 0 : layouter.atomicOuterWidth(sub, available);
        double upper = sup == null ? 0 : layouter.atomicOuterWidth(sup, available);
        return layouter.atomicOuterWidth(base, available) + Math.max(lower, upper) + box.style.fontSizePx() / 24;
    }

    /** Lays out and places the operands using fallbacks for unavailable MATH constants. MATH 상수의 대체값으로 항의 크기와 위치를 계산한다. */
    @Override
    double layout(BlockLayouter layouter, LayoutBox box, double width, double left, double top) {
        layouter.layoutAtomic(base, width);
        double baseAscent = ascent(base);
        double baseDescent = descent(base);
        Font font = FontResolver.resolve(box.style, null);
        double xHeight = font.createGlyphVector(FontResolver.FRC, "x").getVisualBounds().getHeight();
        double rule = font.getLineMetrics("x", FontResolver.FRC).getUnderlineThickness();
        double down = 0;
        double up = 0;
        if (sub != null) {
            // 아래첨자의 윗부분이 기준선 근처의 허용 높이를 넘지 않도록 내린다.
            layouter.layoutAtomic(sub, width);
            down = Math.max(xHeight / 2, Math.max(ascent(sub) - 0.8 * xHeight, baseDescent + rule));
        }
        if (sup != null) {
            // 위첨자가 최소 높이와 기반의 윗부분에서 정한 이동량을 만족하도록 올린다.
            layouter.layoutAtomic(sup, width);
            double shift = box.style.isKeyword(Prop.MATH_SHIFT, "compact") ? 0.75 * xHeight : xHeight;
            up = Math.max(shift, Math.max(descent(sup) + xHeight / 4, baseAscent - xHeight));
        }
        if (sub != null && sup != null) {
            // 첨자 사이 간격이 작으면 위첨자를 허용 범위까지 올리고 나머지는 아래첨자를 내린다.
            double missing = 4 * rule - (up - descent(sup) + down - ascent(sub));
            if (missing > 0) {
                double rise = Math.max(0, Math.min(missing, 0.8 * xHeight - (up - descent(sup))));
                up += rise;
                down += missing - rise;
            }
        }
        double ascent = Math.max(baseAscent, Math.max(ascent(sub) - down, ascent(sup) + up));
        double descent = Math.max(baseDescent, Math.max(descent(sub) + down, descent(sup) - up));
        box.baseline = top + ascent;
        boolean rtl = box.style.isKeyword(Prop.DIRECTION, "rtl");
        double afterBase = base.marginLeft + base.width + base.marginRight;
        position(box, base, rtl, width, left, 0, box.baseline);
        position(box, sub, rtl, width, left, afterBase, box.baseline + down);
        position(box, sup, rtl, width, left, afterBase, box.baseline - up);
        return ascent + descent;
    }

    /**
     * Returns the space from the upper margin edge to an operand's baseline. 위쪽 margin 가장자리부터 항의 기준선까지의 높이를 반환한다.
     * @param operand a laid-out operand or null / 배치한 항. 없으면 null
     * @return its ascent / 기준선 위쪽 높이
     */
    private static double ascent(LayoutBox operand) {
        return operand == null ? 0 : operand.marginTop + baseline(operand);
    }

    /**
     * Returns the space from an operand's baseline to its lower margin edge. 항의 기준선부터 아래쪽 margin 가장자리까지의 높이를 반환한다.
     * @param operand a laid-out operand or null / 배치한 항. 없으면 null
     * @return its descent / 기준선 아래쪽 높이
     */
    private static double descent(LayoutBox operand) {
        return operand == null ? 0 : operand.height - baseline(operand) + operand.marginBottom;
    }

    /**
     * Attaches an operand at the specified logical offset and shifted baseline. 논리 오프셋과 이동된 기준선에 항을 배치한다.
     * @param box the enclosing math box / 바깥 수식 상자
     * @param operand the operand or null / 항. 없으면 null
     * @param rtl whether inline start is on the right / 오른쪽에서 수식을 시작하는지 여부
     * @param width the enclosing content width / 바깥 콘텐츠 너비
     * @param left the left content edge / 왼쪽 콘텐츠 가장자리
     * @param offset the margin box offset from inline start / 인라인 시작점에서 margin 상자까지의 오프셋
     * @param baseline the shifted baseline in the parent / 부모 안에서 이동한 기준선
     */
    private static void position(LayoutBox box, LayoutBox operand, boolean rtl, double width, double left, double offset, double baseline) {
        if (operand != null) {
            operand.lx = left + (rtl ? width - offset - operand.marginRight - operand.width : offset + operand.marginLeft);
            operand.ly = baseline - baseline(operand);
            box.add(operand);
        }
    }
}
