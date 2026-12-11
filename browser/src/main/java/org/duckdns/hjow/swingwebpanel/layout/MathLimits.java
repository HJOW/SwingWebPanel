package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Font;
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

    /** Measures the widest in-flow operand. 정상 흐름에서 가장 넓은 항의 너비를 구한다. */
    @Override
    double intrinsic(BlockLayouter layouter, LayoutBox box, boolean max) {
        double available = max ? Double.POSITIVE_INFINITY : 0;
        double above = over == null ? 0 : layouter.atomicOuterWidth(over, available);
        double below = under == null ? 0 : layouter.atomicOuterWidth(under, available);
        return Math.max(layouter.atomicOuterWidth(base, available), Math.max(above, below));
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
        center(box, base, left, width, baseTop);
        double bottom = baseTop + base.height + base.marginBottom;
        if (under != null) {
            // 아래첨자는 기반의 아래쪽 가장자리에서 간격을 둔 뒤 가운데에 붙인다.
            double gap = "true".equalsIgnoreCase(node.getAttributeNS(null, "accentunder")) ? rule : 3 * rule;
            center(box, under, left, width, bottom + gap + under.marginTop);
            bottom += gap + under.marginTop + under.height + under.marginBottom;
        }
        if (over != null) {
            center(box, over, left, width, top + over.marginTop);
        }
        return bottom - top;
    }
}
