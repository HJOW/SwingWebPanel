package org.duckdns.hjow.swingwebpanel.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.layout.MathFontData.Metric;

/**
 * Positions the base and pairs of scripts on either side of a MathML expression.
 * MathML 수식의 기반과 양쪽에 붙는 첨자 쌍을 배치한다.
 */
final class MathScripts extends MathLayout {

    /** The operand whose baseline is shared with the outer expression. 바깥 수식과 기준선을 공유하는 기반 항. */
    private final LayoutBox base;
    /** The lower and upper slots in source order, with null for an empty slot. 원문 순서의 아래·위첨자 자리. 빈 자리는 null. */
    private final List<LayoutBox> scripts;
    /** The number of postscript slots before the prescripts. 앞첨자에 앞서 나오는 뒤첨자 자리 개수. */
    private final int postEnd;
    /** The separator box or null. 구분 상자. 없으면 null. */
    private final LayoutBox marker;

    /**
     * Stores the operand boxes. 항 상자를 보관한다.
     * @param base the main operand / 기반 항
     * @param sub the lower script or null / 아래첨자. 없으면 null
     * @param sup the upper script or null / 위첨자. 없으면 null
     */
    MathScripts(LayoutBox base, LayoutBox sub, LayoutBox sup) {
        this(base, Arrays.asList(sub, sup), 2, null);
    }

    /**
     * Stores a base and all the ordered scripts. 기반과 순서가 정해진 모든 첨자를 보관한다.
     * @param base the main operand / 기반 항
     * @param scripts script pairs in source order / 원문 순서의 첨자 쌍
     * @param postEnd the number of trailing script slots / 뒤첨자 자리의 개수
     * @param marker the separator or null / 구분자. 없으면 null
     */
    private MathScripts(LayoutBox base, List<LayoutBox> scripts, int postEnd, LayoutBox marker) {
        this.base = base;
        this.scripts = scripts;
        this.postEnd = postEnd;
        this.marker = marker;
    }

    /**
     * Builds the ordered pairs around a multiscript base. 다중 첨자 기반 양쪽의 첨자 쌍을 만든다.
     * @param box a built mmultiscripts box / 생성한 mmultiscripts 상자
     * @return multiscript layout or null for invalid markup / 다중 첨자 배치. 잘못된 마크업이면 null
     */
    static MathScripts multiple(LayoutBox box) {
        LayoutBox base = null;
        LayoutBox marker = null;
        List<LayoutBox> slots = new ArrayList<LayoutBox>();
        int postEnd = 0;
        // 들여쓰기를 건너뛰고 기반과 한 개의 구분자, 구분자 양쪽의 짝수 자리만 받는다.
        for (InlineItem item : box.items) {
            if (item.kind == InlineItem.Kind.TEXT && item.text.trim().length() == 0) {
                continue;
            }
            if (item.kind != InlineItem.Kind.ATOMIC) {
                return null;
            }
            LayoutBox child = item.box;
            if (isElement(child, "mprescripts")) {
                if (base == null || marker != null || slots.size() % 2 != 0) {
                    return null;
                }
                marker = child;
                postEnd = slots.size();
            } else if (base == null) {
                base = child;
            } else {
                slots.add(isElement(child, "none") ? null : child);
            }
        }
        if (base == null || slots.size() % 2 != 0) {
            return null;
        }
        return new MathScripts(base, slots, marker == null ? slots.size() : postEnd, marker);
    }

    /** Measures the base plus the width of every script pair. 기반과 각 첨자 쌍의 너비 합을 구한다. */
    @Override
    double intrinsic(BlockLayouter layouter, LayoutBox box, boolean max) {
        double available = max ? Double.POSITIVE_INFINITY : 0;
        double width = layouter.atomicOuterWidth(base, available);
        double after = width;
        MathFontMetrics font = FontResolver.math(box.style, null);
        double gap = font.value(Metric.SPACE_AFTER_SCRIPT, box.style.fontSizePx() / 24);
        double correction = postEnd == 0 ? 0 : MathGlyphPosition.of(base).italic;
        boolean large = base.mathOperator != null && base.mathOperator.largeOperator();
        double prescriptsWidth = 0;
        // 각 뒤첨자의 보정된 끝을 포함하되 뒤 열의 시작은 두 첨자의 원래 너비로 정한다.
        for (int i = 0; i < scripts.size(); i += 2) {
            LayoutBox sub = scripts.get(i);
            LayoutBox sup = scripts.get(i + 1);
            double lower = sub == null ? 0 : layouter.atomicOuterWidth(sub, available);
            double upper = sup == null ? 0 : layouter.atomicOuterWidth(sup, available);
            double advance = Math.max(lower, upper) + gap;
            if (i < postEnd) {
                double lowerEnd = sub == null ? 0 : lower - (large ? correction : 0);
                double upperEnd = sup == null ? 0 : upper + (large ? 0 : correction);
                width = Math.max(width, after + Math.max(lowerEnd, upperEnd) + gap);
                after += advance;
            } else {
                prescriptsWidth += advance;
            }
        }
        return width + prescriptsWidth;
    }

    /** Lays out and places the operands using fallbacks for unavailable MATH constants. MATH 상수의 대체값으로 항의 크기와 위치를 계산한다. */
    @Override
    double layout(BlockLayouter layouter, LayoutBox box, double width, double left, double top) {
        layouter.layoutAtomic(base, width);
        double baseAscent = ascent(base);
        double baseDescent = descent(base);
        MathFontMetrics font = FontResolver.math(box.style, null);
        double xHeight = font.xHeight();
        double rule = font.defaultRule();
        boolean compact = box.style.isKeyword(Prop.MATH_SHIFT, "compact");
        double shift = font.value(compact ? Metric.SUPERSCRIPT_SHIFT_UP_CRAMPED : Metric.SUPERSCRIPT_SHIFT_UP, compact ? 0.75 * xHeight : xHeight);
        double subMin = font.value(Metric.SUBSCRIPT_SHIFT_DOWN, xHeight / 2);
        double subTop = font.value(Metric.SUBSCRIPT_TOP_MAX, 0.8 * xHeight);
        double subDrop = font.value(Metric.SUBSCRIPT_BASELINE_DROP_MIN, rule);
        double supBottom = font.value(Metric.SUPERSCRIPT_BOTTOM_MIN, xHeight / 4);
        double supDrop = font.value(Metric.SUPERSCRIPT_BASELINE_DROP_MAX, xHeight);
        double pairGap = font.value(Metric.SUB_SUPERSCRIPT_GAP_MIN, 4 * rule);
        double pairBottom = font.value(Metric.SUPERSCRIPT_BOTTOM_MAX_WITH_SUBSCRIPT, 0.8 * xHeight);
        double down = 0;
        double up = 0;
        double prescriptsWidth = 0;
        double gap = font.value(Metric.SPACE_AFTER_SCRIPT, box.style.fontSizePx() / 24);
        // 각 열을 독립적으로 측정한 뒤 모든 열에 쓸 위아래 이동량의 최댓값을 고른다.
        for (int i = 0; i < scripts.size(); i += 2) {
            LayoutBox sub = scripts.get(i);
            LayoutBox sup = scripts.get(i + 1);
            double subShift = 0;
            double superShift = 0;
            if (sub != null) {
                layouter.layoutAtomic(sub, width);
                subShift = Math.max(subMin, Math.max(ascent(sub) - subTop, baseDescent + subDrop));
            }
            if (sup != null) {
                layouter.layoutAtomic(sup, width);
                superShift = Math.max(shift, Math.max(descent(sup) + supBottom, baseAscent - supDrop));
            }
            if (sub != null && sup != null) {
                // 첨자 사이 간격이 작으면 위첨자를 허용 범위까지 올리고 나머지는 아래첨자를 내린다.
                double missing = pairGap - (superShift - descent(sup) + subShift - ascent(sub));
                if (missing > 0) {
                    double rise = Math.max(0, Math.min(missing, pairBottom - (superShift - descent(sup))));
                    superShift += rise;
                    subShift += missing - rise;
                }
            }
            up = Math.max(up, superShift);
            down = Math.max(down, subShift);
            if (i >= postEnd) {
                prescriptsWidth += Math.max(marginWidth(sub), marginWidth(sup)) + gap;
            }
        }
        double above = baseAscent;
        double below = baseDescent;
        // 공통 이동량을 적용한 뒤 바깥 수식의 높이와 기준선을 얻는다.
        for (int i = 0; i < scripts.size(); i++) {
            LayoutBox script = scripts.get(i);
            if (script != null) {
                double offset = i % 2 == 0 ? down : -up;
                above = Math.max(above, ascent(script) - offset);
                below = Math.max(below, descent(script) + offset);
            }
        }
        box.baseline = top + above;
        boolean rtl = box.style.isKeyword(Prop.DIRECTION, "rtl");
        position(box, base, rtl, width, left, prescriptsWidth, box.baseline);
        double after = prescriptsWidth + marginWidth(base);
        double before = 0;
        double correction = postEnd == 0 ? 0 : MathGlyphPosition.of(base).italic;
        boolean large = base.mathOperator != null && base.mathOperator.largeOperator();
        double lowerOffset = large ? -correction : 0;
        double upperOffset = large ? 0 : correction;
        // 뒤첨자에는 글리프 보정을 적용하고 앞첨자는 쌍의 인라인 끝을 맞춘다.
        for (int i = 0; i < scripts.size(); i += 2) {
            if (i == postEnd && marker != null) {
                layouter.layoutAtomic(marker, width);
                position(box, marker, rtl, width, left, prescriptsWidth, box.baseline);
            }
            LayoutBox sub = scripts.get(i);
            LayoutBox sup = scripts.get(i + 1);
            double pairWidth = Math.max(marginWidth(sub), marginWidth(sup));
            if (i < postEnd) {
                position(box, sub, rtl, width, left, after + lowerOffset, box.baseline + down);
                position(box, sup, rtl, width, left, after + upperOffset, box.baseline - up);
                after += pairWidth + gap;
            } else {
                before += pairWidth + gap;
                position(box, sub, rtl, width, left, before - marginWidth(sub), box.baseline + down);
                position(box, sup, rtl, width, left, before - marginWidth(sup), box.baseline - up);
            }
        }
        if (postEnd == scripts.size() && marker != null) {
            layouter.layoutAtomic(marker, width);
            position(box, marker, rtl, width, left, prescriptsWidth, box.baseline);
        }
        return above + below;
    }

    /**
     * Returns the width of the margin box, or zero for an empty script slot.
     * margin 상자의 너비를 반환한다. 빈 첨자 자리이면 0이다.
     * @param operand an operand or null / 항. 없으면 null
     * @return its margin-box width / margin 상자 너비
     */
    private static double marginWidth(LayoutBox operand) {
        return operand == null ? 0 : operand.marginLeft + operand.width + operand.marginRight;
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
