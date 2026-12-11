package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Font;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.css.cascade.MathPresentationalHints;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.css.values.LengthContext;
import org.duckdns.hjow.swingwebpanel.dom.Element;

/**
 * Stretches MathML operators along the block axis while retaining the original text fragment.
 * 기존 텍스트 조각을 유지하면서 MathML 연산자를 블록 축으로 늘인다.
 */
final class MathOperatorStretch {

    /** The text-bearing operator box. 텍스트를 직접 담은 연산자 상자. */
    private final LayoutBox core;
    /** The source glyph outline from the selected font. 선택한 글꼴의 원래 글리프 윤곽. */
    private final Shape glyph;
    /** The selected font and MATH data. 선택한 글꼴과 MATH 데이터. */
    private final MathFontMetrics metrics;
    /** Glyph ID of the original character. 원래 문자의 글리프 ID. */
    private final int original;
    /** A native variant or compound outline when the font supplies one. 글꼴의 변형 또는 합성 윤곽. 없으면 null. */
    private MathGlyph chosen;
    /** Whether to balance the target around the math axis. 수학 축을 중심으로 목표 높이를 맞추는지 여부. */
    private final boolean symmetric;
    /** Distance above the alphabetic baseline. 알파벳 기준선 위까지의 거리. */
    private final double axis;
    /** Height from the top edge to the fitted baseline. 위쪽 가장자리부터 새 기준선까지의 높이. */
    private double ascent;
    /** Fitted glyph height. 배치 후 글리프 높이. */
    private double height;
    /** Inline size when stretching horizontally, NaN for a block-only operation. 가로로 늘일 때의 인라인 크기. 블록 전용이면 NaN. */
    private double inlineSize = Double.NaN;
    /** Advance width of a display-operator variant. 표시형 연산자 변형의 진행 너비. */
    private double variantWidth = Double.NaN;

    /**
     * Stores the operator's natural geometry. 연산자의 원래 기하를 보관한다.
     * @param core box with the operator text / 연산자 텍스트를 담은 상자
     * @param glyph the glyph outline / 글리프 윤곽
     * @param symmetric whether to use a symmetric target / 대칭 목표를 사용하는지 여부
     * @param axis the distance from baseline to math axis / 기준선에서 수학 축까지의 거리
     * @param metrics the selected font and data / 선택한 글꼴과 데이터
     * @param original the glyph ID of the character / 문자의 글리프 ID
     */
    private MathOperatorStretch(LayoutBox core, Shape glyph, boolean symmetric, double axis, MathFontMetrics metrics, int original) {
        this.core = core;
        this.glyph = glyph;
        this.symmetric = symmetric;
        this.axis = axis;
        this.metrics = metrics;
        this.original = original;
    }

    /**
     * Finds a drawable glyph and its fallback math axis. 그릴 글리프와 대체 수학 축을 찾는다.
     * @param core box with the operator text / 연산자 텍스트를 담은 상자
     * @param content a single code point / 코드 포인트 하나
     * @param symmetric whether to use a symmetric target / 대칭 목표를 사용하는지 여부
     * @return the operation or null when no outline is available / 늘이기 정보. 윤곽이 없으면 null
     */
    static MathOperatorStretch create(LayoutBox core, String content, boolean symmetric) {
        MathFontMetrics metrics = FontResolver.math(core.style, content);
        Font font = metrics.font;
        if (!font.canDisplay(content.codePointAt(0))) {
            return null;
        }
        GlyphVector nativeGlyph = font.createGlyphVector(FontResolver.FRC, content);
        Shape glyph = nativeGlyph.getOutline();
        if (glyph.getBounds2D().isEmpty()) {
            return null;
        }
        return new MathOperatorStretch(core, glyph, symmetric, metrics.axis(), metrics, nativeGlyph.getGlyphCode(0));
    }

    /**
     * Selects a large-operator glyph variant at its unscaled size.
     * 큰 연산자의 변형 글리프를 확대하지 않은 크기로 선택한다.
     * @param core the box owning the operator text / 연산자 텍스트를 소유한 상자
     * @param content a single operator character / 연산자 문자 하나
     * @return a sized glyph operation or null / 크기가 정해진 글리프 정보. 없으면 null
     */
    static MathOperatorStretch displayOperator(LayoutBox core, String content) {
        MathFontMetrics metrics = FontResolver.math(core.style, content);
        if (metrics.data == null || !metrics.font.canDisplay(content.codePointAt(0))) {
            return null;
        }
        Font font = metrics.font;
        float size = font.getSize2D();
        int original = font.createGlyphVector(FontResolver.FRC, content).getGlyphCode(0);
        int id = metrics.data.variant(original, false, metrics.data.displayOperatorMinHeight(size), size, true);
        if (id < 0 || id >= font.getNumGlyphs() || id == font.getMissingGlyphCode()) {
            return null;
        }
        MathGlyph variant = MathGlyph.nativeGlyph(metrics, id);
        Shape outline = variant.outline;
        Rectangle2D bounds = outline.getBounds2D();
        if (bounds.isEmpty()) {
            return null;
        }
        MathOperatorStretch result = new MathOperatorStretch(core, outline, false, metrics.axis(), metrics, original);
        result.height = bounds.getHeight();
        result.ascent = -bounds.getY();
        result.variantWidth = variant.inlineSize;
        result.chosen = variant;
        return result;
    }

    /**
     * Returns the correction and accent attachment for the shaped outline.
     * 조형한 윤곽의 기울임 보정과 장식 접점을 반환한다.
     * @return the placement metrics / 위치 치수
     */
    MathGlyphPosition position() {
        return chosen == null ? MathGlyphPosition.of(metrics, original) : chosen.position;
    }

    /**
     * Measures the nonstretching operands and relays the resulting target through each wrapper.
     * 늘이지 않는 항을 측정하고 각 바깥 상자를 통해 목표 높이를 전달한다.
     * @param layouter the block layouter / 블록 배치기
     * @param row the containing row / 포함하는 수식 행
     * @param operands atomic pieces in visual line formation order / 줄을 만드는 순서의 원자적 항
     * @param width width used to lay out the line's atomic pieces / 원자적 항에 적용한 줄 너비
     * @return whether at least one operand was laid out again / 항을 하나 이상 다시 배치했으면 true
     */
    static boolean apply(BlockLayouter layouter, LayoutBox row, List<LayoutBox> operands, double width) {
        if (row.mathOperator != null && row.node instanceof Element && !"math".equals(((Element) row.node).getLocalName())) {
            return false;
        }
        Map<LayoutBox, MathOperatorStretch> candidates = null;
        double up = 0;
        double down = 0;
        // 늘일 연산자를 구분하고 다른 항의 배치 상자에서 위아래 최대 크기를 구한다.
        for (LayoutBox operand : operands) {
            MathOperatorStretch stretch = operand.mathOperator == null ? null : operand.mathOperator.blockStretch();
            if (stretch == null) {
                double baseline = MathLayout.baseline(operand);
                up = Math.max(up, baseline + operand.marginTop);
                down = Math.max(down, operand.height - baseline + operand.marginBottom);
            } else {
                if (candidates == null) {
                    candidates = new LinkedHashMap<LayoutBox, MathOperatorStretch>();
                }
                candidates.put(operand, stretch);
            }
        }
        if (candidates == null) {
            return false;
        }
        // 각 외부 상자를 다시 배치하며 핵심 mo에만 해당 높이를 전달한다.
        for (Map.Entry<LayoutBox, MathOperatorStretch> entry : candidates.entrySet()) {
            MathOperatorStretch stretch = entry.getValue();
            stretch.target(layouter, up, down);
            stretch.relayout(layouter, entry.getKey(), width);
        }
        return true;
    }

    /**
     * Stretches inline operators across the widest fixed-size operand of a limit or accent.
     * 한계와 장식 중 고정 크기 항의 최대 너비에 맞춰 연산자를 인라인으로 늘인다.
     * @param layouter the block layouter / 블록 배치기
     * @param available the containing box width / 포함 상자 너비
     * @param operands the already laid-out operands; absent scripts are null / 배치한 항들. 없는 첨자는 null
     */
    static void applyInline(BlockLayouter layouter, double available, LayoutBox... operands) {
        MathOperatorStretch[] stretches = new MathOperatorStretch[operands.length];
        double target = 0;
        // 늘이지 않는 항의 margin 상자 중 가장 큰 너비를 목표로 삼는다.
        for (int i = 0; i < operands.length; i++) {
            LayoutBox operand = operands[i];
            if (operand != null) {
                stretches[i] = operand.mathOperator == null ? null : operand.mathOperator.inlineStretch();
                if (stretches[i] == null) {
                    target = Math.max(target, operand.width + operand.marginLeft + operand.marginRight);
                }
            }
        }
        // 글리프가 자연 너비보다 넓어져야 할 때만 다시 배치한다.
        for (int i = 0; i < operands.length; i++) {
            MathOperatorStretch stretch = stretches[i];
            if (stretch != null) {
                LayoutBox core = stretch.core;
                double ownWidth = core.width - core.borderLeft - core.borderRight - core.paddingLeft - core.paddingRight;
                double marginWidth = operands[i].width + operands[i].marginLeft + operands[i].marginRight;
                if (target > marginWidth) {
                    double requested = ownWidth + target - marginWidth;
                    stretch.chosen = MathGlyph.stretch(stretch.metrics, stretch.original, true, requested);
                    stretch.inlineSize = stretch.chosen == null ? requested : stretch.chosen.inlineSize;
                    stretch.relayout(layouter, operands[i], available);
                }
            }
        }
    }

    /**
     * Returns an active inline width when measuring with a horizontal constraint.
     * 가로 늘이기 제약을 적용하는 동안 활성 인라인 너비를 반환한다.
     * @return target content width, or NaN for block stretching / 목표 콘텐츠 너비. 블록 늘이기에는 NaN
     */
    double inlineSize() {
        return Double.isNaN(inlineSize) ? variantWidth : inlineSize;
    }

    /**
     * Measures the largest inline advance of the source's vertical constructions.
     * 원본 글리프의 세로 기록에서 최대 인라인 진행 너비를 잰다.
     * @return preferred block-stretch width or NaN / 블록 늘이기의 선호 너비. 없으면 NaN
     */
    double preferredBlockWidth() {
        return MathGlyph.preferredWidth(metrics, original);
    }

    /**
     * Relays a constraint through the wrapper until the core operator is laid out.
     * 핵심 연산자의 배치가 완료될 때까지 바깥 상자를 통해 제약을 전달한다.
     * @param layouter the block layouter / 블록 배치기
     * @param operand the outer operator box / 바깥 연산자 상자
     * @param width the containing width / 포함 상자 너비
     */
    private void relayout(BlockLayouter layouter, LayoutBox operand, double width) {
        MathOperatorStretch old = core.mathStretch;
        core.mathStretch = this;
        try {
            layouter.layoutAtomic(operand, width);
        } finally {
            core.mathStretch = old;
        }
    }

    /**
     * Computes the requested ascent and total height from the row and size attributes.
     * 수식 행의 높이와 크기 속성에서 목표 기준선 높이와 전체 높이를 계산한다.
     * @param layouter length reference sizes / 길이 기준을 제공하는 배치기
     * @param up unconstrained ascent / 제약을 적용하기 전 위쪽 높이
     * @param down unconstrained descent / 제약을 적용하기 전 아래쪽 높이
     */
    private void target(BlockLayouter layouter, double up, double down) {
        double natural = glyph.getBounds2D().getHeight();
        LengthContext context = layouter.mathLengths(core.style);
        Element node = (Element) core.node;
        double min = Math.max(0, MathPresentationalHints.operatorLength(node, "minsize", context, natural));
        double max = Math.max(min, MathPresentationalHints.operatorLength(node, "maxsize", context, Double.POSITIVE_INFINITY));
        if (symmetric) {
            // 수학 축에서 위·아래로 같은 거리까지 늘인다.
            double radius = Math.max(up - axis, down + axis);
            up = radius + axis;
            down = radius - axis;
        }
        double sum = up + down;
        height = Math.max(min, Math.min(sum, max));
        ascent = sum <= 0 ? height / 2 + axis : Math.max(0, (up - axis) * height / sum + axis);
        chosen = MathGlyph.stretch(metrics, original, false, height);
        if (chosen != null && chosen.blockSize <= max) {
            double resolved = Math.max(height, chosen.blockSize);
            ascent += (resolved - height) / 2;
            height = resolved;
            variantWidth = Math.max(chosen.inlineSize, preferredBlockWidth());
        } else {
            chosen = null;
        }
    }

    /**
     * Fits the existing single-character fragment to the target while preserving its node and offsets.
     * 원래 한 글자 조각의 노드와 원문 범위를 유지하며 목표 크기에 맞춘다.
     * @param fallback the normal token height / 일반 토큰의 높이
     * @return resulting token content height / 계산한 토큰 내용의 높이
     */
    double fit(double fallback) {
        LayoutBox text = MathGlyphPosition.fragment(core);
        if (text == null) {
            return fallback;
        }
        LayoutBox line = text.parent;
        Shape outline = chosen == null ? glyph : chosen.outline;
        Rectangle2D bounds = outline.getBounds2D();
        text.mathGlyphPosition = position();
        if (!Double.isNaN(inlineSize)) {
            // 가로 확대는 현재 텍스트의 기준선과 세로 치수를 유지한다.
            AffineTransform transform = new AffineTransform();
            transform.translate(0, text.baseline);
            if (chosen == null) {
                transform.scale(inlineSize / bounds.getWidth(), 1);
                transform.translate(-bounds.getX(), 0);
                double attachment = (text.mathGlyphPosition.topAccent - bounds.getX()) * inlineSize / bounds.getWidth();
                text.mathGlyphPosition = new MathGlyphPosition(text.mathGlyphPosition.italic, attachment);
            }
            text.mathGlyph = transform.createTransformedShape(outline);
            replaceAdvance(text, inlineSize);
            return fallback;
        }
        AffineTransform transform = AffineTransform.getScaleInstance(1, chosen == null ? height / bounds.getHeight() : 1);
        transform.translate(0, -bounds.getY());
        text.mathGlyph = transform.createTransformedShape(outline);
        text.ly = 0;
        text.height = line.height = height;
        text.ascent = text.baseline = line.baseline = ascent;
        text.descent = height - ascent;
        if (!Double.isNaN(variantWidth)) {
            replaceAdvance(text, variantWidth);
        }
        return height;
    }

    /**
     * Changes a fragment advance without shifting the edge selected by text alignment.
     * 텍스트 정렬로 선택한 가장자리를 유지하며 텍스트 조각의 진행 너비를 바꾼다.
     * @param text the original text fragment / 원래 텍스트 조각
     * @param width the selected glyph advance / 선택한 글리프 진행 너비
     */
    private static void replaceAdvance(LayoutBox text, double width) {
        double delta = text.width - width;
        String align = text.style.keyword(Prop.TEXT_ALIGN);
        boolean rtl = text.style.isKeyword(Prop.DIRECTION, "rtl");
        if ("center".equals(align)) {
            text.lx += delta / 2;
        } else if ("right".equals(align) || (rtl && "start".equals(align)) || (!rtl && "end".equals(align))) {
            text.lx += delta;
        }
        text.width = width;
    }
}
