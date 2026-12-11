package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.css.cascade.MathPresentationalHints;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.layout.MathFontData.Metric;

/**
 * Lays out the two operands and optional rule of an mfrac box.
 * mfrac 상자의 두 항과 선택적인 분수선을 배치한다.
 */
final class MathFraction extends MathLayout {

    /** The numerator box. 분자 상자. */
    private final LayoutBox numerator;
    /** The denominator box. 분모 상자. */
    private final LayoutBox denominator;

    /**
     * Stores the in-flow operand boxes. 정상 흐름의 항 상자를 보관한다.
     * @param numerator the first operand / 첫째 항
     * @param denominator the second operand / 둘째 항
     */
    MathFraction(LayoutBox numerator, LayoutBox denominator) {
        this.numerator = numerator;
        this.denominator = denominator;
    }

    /**
     * Measures the larger intrinsic width of the operands. 두 항에서 더 큰 고유 너비를 구한다.
     * @param layouter the block layouter / 블록 배치기
     * @param box the enclosing fraction box / 분수의 바깥 상자
     * @param max whether to measure max-content rather than min-content / max-content 폭이면 true
     * @return content width / 콘텐츠 너비
     */
    @Override
    double intrinsic(BlockLayouter layouter, LayoutBox box, boolean max) {
        double available = max ? Double.POSITIVE_INFINITY : 0;
        return Math.max(layouter.atomicOuterWidth(numerator, available), layouter.atomicOuterWidth(denominator, available));
    }

    /**
     * Positions the fraction using the font's underline thickness and x height as fallbacks for MATH constants.
     * MATH 상수의 대체값으로 글꼴의 밑줄 굵기와 x 높이를 사용해 분수를 배치한다.
     * @param layouter the block layouter / 블록 배치기
     * @param box the enclosing fraction box / 분수의 바깥 상자
     * @param width the available content width / 사용할 수 있는 콘텐츠 너비
     * @param left the content inline origin / 콘텐츠 인라인 원점
     * @param top the content block origin / 콘텐츠 블록 원점
     * @return block size of the content / 콘텐츠 블록 크기
     */
    @Override
    double layout(BlockLayouter layouter, LayoutBox box, double width, double left, double top) {
        layouter.layoutAtomic(numerator, width);
        layouter.layoutAtomic(denominator, width);
        MathFontMetrics metrics = FontResolver.math(box.style, null);
        double rule = metrics.defaultRule();
        double naturalThickness = Math.max(0, metrics.value(Metric.FRACTION_RULE_THICKNESS, rule));
        double thickness = MathPresentationalHints.fractionThickness((Element) box.node, layouter.mathLengths(box.style), naturalThickness);
        double axis = metrics.axis();
        boolean displayStyle = box.style.isKeyword(Prop.MATH_STYLE, "normal");
        double numBaseline = baseline(numerator);
        double denBaseline = baseline(denominator);
        double numBottom = numerator.height - numBaseline + numerator.marginBottom;
        double denTop = denBaseline + denominator.marginTop;
        double up;
        double down;
        if (thickness > 0) {
            // 분수선이 있으면 선의 양쪽 여유를 확보한 위치에 항의 기준선을 둔다.
            double gap = rule * (displayStyle ? 3 : 1);
            double upperGap = metrics.value(displayStyle ? Metric.FRACTION_NUM_DISPLAY_STYLE_GAP_MIN : Metric.FRACTION_NUMERATOR_GAP_MIN, gap);
            double lowerGap = metrics.value(displayStyle ? Metric.FRACTION_DENOM_DISPLAY_STYLE_GAP_MIN : Metric.FRACTION_DENOMINATOR_GAP_MIN, gap);
            double upMin = metrics.value(displayStyle ? Metric.FRACTION_NUMERATOR_DISPLAY_STYLE_SHIFT_UP : Metric.FRACTION_NUMERATOR_SHIFT_UP, 0);
            double downMin = metrics.value(displayStyle ? Metric.FRACTION_DENOMINATOR_DISPLAY_STYLE_SHIFT_DOWN : Metric.FRACTION_DENOMINATOR_SHIFT_DOWN, 0);
            up = Math.max(upMin, axis + thickness / 2 + upperGap + numBottom);
            down = Math.max(downMin, thickness / 2 + lowerGap + denTop - axis);
        } else {
            // 선이 없는 묶음은 두 항의 여유를 위아래 이동량에 똑같이 더한다.
            double gap = metrics.value(displayStyle ? Metric.STACK_DISPLAY_STYLE_GAP_MIN : Metric.STACK_GAP_MIN, rule * (displayStyle ? 7 : 3));
            up = metrics.value(displayStyle ? Metric.STACK_TOP_DISPLAY_STYLE_SHIFT_UP : Metric.STACK_TOP_SHIFT_UP, 0);
            down = metrics.value(displayStyle ? Metric.STACK_BOTTOM_DISPLAY_STYLE_SHIFT_DOWN : Metric.STACK_BOTTOM_SHIFT_DOWN, 0);
            double padding = Math.max(0, (gap + numBottom + denTop - up - down) / 2);
            up += padding;
            down += padding;
        }
        double ascent = Math.max(up + numBaseline + numerator.marginTop, -down + denTop);
        double descent = Math.max(-up + numBottom, down + denominator.height - denBaseline + denominator.marginBottom);
        if (thickness > 0) {
            ascent = Math.max(ascent, axis + thickness / 2);
            descent = Math.max(descent, -axis + thickness / 2);
        }
        box.baseline = top + ascent;
        center(box, numerator, left, width, box.baseline - up - numBaseline);
        center(box, denominator, left, width, box.baseline + down - denBaseline);
        if (thickness > 0 && width > 0) {
            LayoutBox bar = new LayoutBox(LayoutBox.Type.MATH_RULE, null, box.style);
            bar.frame = box.frame;
            bar.parentFrame = box.frame;
            bar.lx = left;
            bar.ly = box.baseline - axis - thickness / 2;
            bar.width = width;
            bar.height = thickness;
            box.add(bar);
        }
        return ascent + Math.max(0, descent);
    }

}
