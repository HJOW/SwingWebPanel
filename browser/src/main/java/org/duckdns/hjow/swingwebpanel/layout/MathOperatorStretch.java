package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.css.cascade.MathPresentationalHints;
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
    /** Whether to balance the target around the math axis. 수학 축을 중심으로 목표 높이를 맞추는지 여부. */
    private final boolean symmetric;
    /** Distance above the alphabetic baseline. 알파벳 기준선 위까지의 거리. */
    private final double axis;
    /** Height from the top edge to the fitted baseline. 위쪽 가장자리부터 새 기준선까지의 높이. */
    private double ascent;
    /** Fitted glyph height. 배치 후 글리프 높이. */
    private double height;

    /**
     * Stores the operator's natural geometry. 연산자의 원래 기하를 보관한다.
     * @param core box with the operator text / 연산자 텍스트를 담은 상자
     * @param glyph the glyph outline / 글리프 윤곽
     * @param symmetric whether to use a symmetric target / 대칭 목표를 사용하는지 여부
     * @param axis the distance from baseline to math axis / 기준선에서 수학 축까지의 거리
     */
    private MathOperatorStretch(LayoutBox core, Shape glyph, boolean symmetric, double axis) {
        this.core = core;
        this.glyph = glyph;
        this.symmetric = symmetric;
        this.axis = axis;
    }

    /**
     * Finds a drawable glyph and its fallback math axis. 그릴 글리프와 대체 수학 축을 찾는다.
     * @param core box with the operator text / 연산자 텍스트를 담은 상자
     * @param content a single code point / 코드 포인트 하나
     * @param symmetric whether to use a symmetric target / 대칭 목표를 사용하는지 여부
     * @return the operation or null when no outline is available / 늘이기 정보. 윤곽이 없으면 null
     */
    static MathOperatorStretch create(LayoutBox core, String content, boolean symmetric) {
        Font font = FontResolver.resolve(core.style, content);
        if (!font.canDisplay(content.codePointAt(0))) {
            return null;
        }
        Shape glyph = font.createGlyphVector(FontResolver.FRC, content).getOutline();
        if (glyph.getBounds2D().isEmpty()) {
            return null;
        }
        double axis = font.createGlyphVector(FontResolver.FRC, "x").getVisualBounds().getHeight() / 2;
        return new MathOperatorStretch(core, glyph, symmetric, axis);
    }

    /**
     * Measures the nonstretching operands and relays the resulting target through each wrapper.
     * 늘이지 않는 항을 측정하고 각 바깥 상자를 통해 목표 높이를 전달한다.
     * @param layouter the block layouter / 블록 배치기
     * @param row the containing row / 포함하는 수식 행
     * @param operands atomic pieces in visual line formation order / 줄을 만드는 순서의 원자적 항
     * @param width width used to lay out the line's atomic pieces / 원자적 항에 적용한 줄 너비
     */
    static void apply(BlockLayouter layouter, LayoutBox row, List<LayoutBox> operands, double width) {
        if (row.mathOperator != null && row.node instanceof Element && !"math".equals(((Element) row.node).getLocalName())) {
            return;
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
            return;
        }
        // 각 외부 상자를 다시 배치하며 핵심 mo에만 해당 높이를 전달한다.
        for (Map.Entry<LayoutBox, MathOperatorStretch> entry : candidates.entrySet()) {
            MathOperatorStretch stretch = entry.getValue();
            stretch.target(layouter, up, down);
            LayoutBox core = stretch.core;
            core.mathStretch = stretch;
            try {
                layouter.layoutAtomic(entry.getKey(), width);
            } finally {
                core.mathStretch = null;
            }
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
    }

    /**
     * Fits the existing single-character fragment to the target while preserving its node and offsets.
     * 원래 한 글자 조각의 노드와 원문 범위를 유지하며 목표 크기에 맞춘다.
     * @param fallback the normal token height / 일반 토큰의 높이
     * @return resulting token content height / 계산한 토큰 내용의 높이
     */
    double fit(double fallback) {
        if (core.children.size() != 1) {
            return fallback;
        }
        LayoutBox line = core.children.get(0);
        if (line.type != LayoutBox.Type.LINE || line.children.size() != 1) {
            return fallback;
        }
        LayoutBox text = line.children.get(0);
        if (text.type != LayoutBox.Type.TEXT) {
            return fallback;
        }
        Rectangle2D bounds = glyph.getBounds2D();
        AffineTransform transform = AffineTransform.getScaleInstance(1, height / bounds.getHeight());
        transform.translate(0, -bounds.getY());
        text.mathGlyph = transform.createTransformedShape(glyph);
        text.ly = 0;
        text.height = line.height = height;
        text.ascent = text.baseline = line.baseline = ascent;
        text.descent = height - ascent;
        return height;
    }
}
