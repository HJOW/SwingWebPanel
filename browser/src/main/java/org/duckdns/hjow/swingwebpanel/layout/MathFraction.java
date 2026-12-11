package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Font;
import org.duckdns.hjow.swingwebpanel.css.cascade.MathPresentationalHints;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.dom.Element;

/**
 * Lays out the two operands and optional rule of an mfrac box.
 * mfrac 상자의 두 항과 선택적인 분수선을 배치한다.
 */
final class MathFraction {

    /** The numerator box. 분자 상자. */
    private final LayoutBox numerator;
    /** The denominator box. 분모 상자. */
    private final LayoutBox denominator;

    /**
     * Stores the in-flow operand boxes. 정상 흐름의 항 상자를 보관한다.
     * @param numerator the first operand / 첫째 항
     * @param denominator the second operand / 둘째 항
     */
    private MathFraction(LayoutBox numerator, LayoutBox denominator) {
        this.numerator = numerator;
        this.denominator = denominator;
    }

    /**
     * Finds a two-operand fraction or leaves unsupported arity in ordinary row flow.
     * 두 항의 분수를 찾으며 항의 수가 다르면 일반 수식 행에 맡긴다.
     * @param box the built math box / 생성한 수식 상자
     * @return the fraction, or null for another box or a row fallback / 분수. 다른 상자나 대체 행이면 null
     */
    static MathFraction of(LayoutBox box) {
        if (!(box.node instanceof Element) || !Css.isMathDisplay(box.style.display())
                || !"mfrac".equals(((Element) box.node).getLocalName()) || box.items == null) {
            return null;
        }
        LayoutBox first = null;
        LayoutBox second = null;
        // 들여쓰기 공백은 건너뛰고 정상 흐름의 수식 단위 두 개가 있는지 확인한다.
        for (InlineItem item : box.items) {
            if (item.kind == InlineItem.Kind.TEXT && item.text.trim().length() == 0) {
                continue;
            }
            if (item.kind != InlineItem.Kind.ATOMIC || second != null) {
                return null;
            }
            if (first == null) {
                first = item.box;
            } else {
                second = item.box;
            }
        }
        return second == null ? null : new MathFraction(first, second);
    }

    /**
     * Measures the larger intrinsic width of the operands. 두 항에서 더 큰 고유 너비를 구한다.
     * @param layouter the block layouter / 블록 배치기
     * @param max whether to measure max-content rather than min-content / max-content 폭이면 true
     * @return content width / 콘텐츠 너비
     */
    double intrinsic(BlockLayouter layouter, boolean max) {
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
    double layout(BlockLayouter layouter, LayoutBox box, double width, double left, double top) {
        layouter.layoutAtomic(numerator, width);
        layouter.layoutAtomic(denominator, width);
        Font font = FontResolver.resolve(box.style, null);
        double naturalThickness = font.getLineMetrics("x", FontResolver.FRC).getUnderlineThickness();
        double thickness = MathPresentationalHints.fractionThickness((Element) box.node, layouter.mathLengths(box.style), naturalThickness);
        double axis = font.createGlyphVector(FontResolver.FRC, "x").getVisualBounds().getHeight() / 2;
        boolean displayStyle = box.style.isKeyword(Prop.MATH_STYLE, "normal");
        double numBaseline = baseline(numerator);
        double denBaseline = baseline(denominator);
        double numBottom = numerator.height - numBaseline + numerator.marginBottom;
        double denTop = denBaseline + denominator.marginTop;
        double up;
        double down;
        if (thickness > 0) {
            // 분수선이 있으면 선의 양쪽 여유를 확보한 위치에 항의 기준선을 둔다.
            double gap = naturalThickness * (displayStyle ? 3 : 1);
            up = Math.max(0, axis + thickness / 2 + gap + numBottom);
            down = Math.max(0, thickness / 2 + gap + denTop - axis);
        } else {
            // 선이 없는 묶음은 두 항의 여유를 위아래 이동량에 똑같이 더한다.
            double gap = naturalThickness * (displayStyle ? 7 : 3);
            up = down = Math.max(0, (gap + numBottom + denTop) / 2);
        }
        double ascent = Math.max(up + numBaseline + numerator.marginTop, -down + denTop);
        double descent = Math.max(-up + numBottom, down + denominator.height - denBaseline + denominator.marginBottom);
        if (thickness > 0) {
            ascent = Math.max(ascent, axis + thickness / 2);
            descent = Math.max(descent, -axis + thickness / 2);
        }
        box.baseline = top + ascent;
        position(box, numerator, left, width, box.baseline - up - numBaseline);
        position(box, denominator, left, width, box.baseline + down - denBaseline);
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

    /**
     * Returns the local baseline, using the block end of an operand with no own baseline.
     * 자체 기준선이 없는 항은 블록 끝을 쓰며 각 항의 지역 기준선을 반환한다.
     * @param operand the laid-out operand / 배치한 항
     * @return baseline offset in the operand / 항 안의 기준선 오프셋
     */
    private static double baseline(LayoutBox operand) {
        return Double.isNaN(operand.baseline) ? operand.height : operand.baseline;
    }

    /**
     * Centers an operand's margin box and attaches it at the chosen block coordinate.
     * 항의 margin 상자를 가로 가운데에 놓고 지정한 블록 좌표에 붙인다.
     * @param fraction the enclosing fraction box / 바깥 분수 상자
     * @param operand the operand box / 항 상자
     * @param left the content inline origin / 콘텐츠 인라인 원점
     * @param width the fraction content width / 분수 콘텐츠 너비
     * @param y the operand's block coordinate / 항의 블록 좌표
     */
    private static void position(LayoutBox fraction, LayoutBox operand, double left, double width, double y) {
        double marginWidth = operand.marginLeft + operand.width + operand.marginRight;
        operand.lx = left + (width - marginWidth) / 2 + operand.marginLeft;
        operand.ly = y;
        fraction.add(operand);
    }
}
