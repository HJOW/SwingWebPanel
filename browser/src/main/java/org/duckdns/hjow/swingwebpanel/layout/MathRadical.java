package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;

/**
 * Lays out a square root or a root with an index. 제곱근 또는 지수가 있는 근호를 배치한다.
 */
final class MathRadical extends MathLayout {

    /** The radicand or anonymous row of radicands. 피제곱항 또는 여러 항을 담은 익명 행. */
    private final LayoutBox base;
    /** The root index, null for a square root. 근호의 지수. 제곱근이면 null. */
    private final LayoutBox index;

    /**
     * Stores the operands. 항을 보관한다.
     * @param base the radicand or row / 피제곱항 또는 익명 행
     * @param index the degree or null / 지수. 제곱근이면 null
     */
    MathRadical(LayoutBox base, LayoutBox index) {
        this.base = base;
        this.index = index;
    }

    /** Measures the base, radical and any index. 기반 항, 근호, 지수의 너비를 구한다. */
    @Override
    double intrinsic(BlockLayouter layouter, LayoutBox box, boolean max) {
        double available = max ? Double.POSITIVE_INFINITY : 0;
        double baseWidth = index == null ? (max ? layouter.contentMax(base) : layouter.contentMin(base))
                : layouter.atomicOuterWidth(base, available);
        double em = box.style.fontSizePx();
        double degree = index == null ? 0 : beforeRadical(layouter.atomicOuterWidth(index, available), em);
        return baseWidth + outline(box).getBounds2D().getWidth() + degree;
    }

    /** Preserves the radicand baseline and stretches the fallback surd beside the bar. 기반 항의 기준선을 유지하고 덮개선 옆에서 근호를 늘인다. */
    @Override
    double layout(BlockLayouter layouter, LayoutBox box, double width, double left, double top) {
        double em = box.style.fontSizePx();
        Shape outline = outline(box);
        Rectangle2D bounds = outline.getBounds2D();
        double radicalWidth = bounds.getWidth();
        double degreeOffset = 0;
        if (index == null) {
            // msqrt의 피제곱항들은 하나의 익명 행으로 배치하며 행 자체의 배경은 그리지 않는다.
            base.width = Math.max(0, width - radicalWidth);
            base.height = layouter.layoutFlowContent(base, base.width);
            base.baseline = BlockLayouter.lastBaseline(base);
        } else {
            // mroot의 두 항은 각자 독립된 상자로 배치한다.
            layouter.layoutAtomic(index, width);
            degreeOffset = beforeRadical(index.marginLeft + index.width + index.marginRight, em);
            layouter.layoutAtomic(base, Math.max(0, width - radicalWidth - degreeOffset));
        }

        Font font = FontResolver.resolve(box.style, "x");
        double rule = Math.max(0.01, font.getLineMetrics("x", FontResolver.FRC).getUnderlineThickness());
        double xHeight = font.createGlyphVector(FontResolver.FRC, "x").getVisualBounds().getHeight();
        double gap = box.style.isKeyword(Prop.MATH_STYLE, "compact") ? 1.25 * rule : rule + xHeight / 4;
        double baseBaseline = baseline(base);
        double upper = baseBaseline + base.marginTop + gap + rule;
        double lower = base.height - baseBaseline + base.marginBottom;
        double indexRise = 0;
        double ascender = upper + rule;
        if (index != null) {
            // 덮개선이 있는 근호의 아래에서 60% 올라간 지점에 지수의 아래 margin 가장자리를 맞춘다.
            indexRise = 0.6 * (ascender + lower) - lower + index.marginBottom + index.height - baseline(index);
            ascender = Math.max(ascender, indexRise + index.marginTop + baseline(index));
        }

        box.baseline = top + ascender;
        boolean rtl = box.style.isKeyword(Prop.DIRECTION, "rtl");
        double baseWidth = base.width + base.marginLeft + base.marginRight;
        double barY = box.baseline - upper;
        double radicalX = rtl ? left + width - degreeOffset - radicalWidth : left + degreeOffset;
        double baseX = rtl ? radicalX - baseWidth : radicalX + radicalWidth;
        base.lx = baseX + base.marginLeft;
        base.ly = box.baseline - baseBaseline;
        box.add(base);
        if (index != null) {
            index.lx = rtl ? left + width - 5 * em / 18 - index.marginRight - index.width : left + 5 * em / 18 + index.marginLeft;
            index.ly = box.baseline - indexRise - baseline(index);
            box.add(index);
        }

        LayoutBox surd = part(box, LayoutBox.Type.MATH_GLYPH, radicalX, barY, radicalWidth, upper + lower);
        AffineTransform transform = new AffineTransform();
        transform.translate(rtl ? radicalWidth : 0, 0);
        transform.scale(rtl ? -1 : 1, surd.height / bounds.getHeight());
        transform.translate(-bounds.getX(), -bounds.getY());
        surd.mathGlyph = transform.createTransformedShape(outline);
        if (baseWidth > 0) {
            // 모서리의 안티앨리어싱 틈을 피하도록 두 그리기 명령을 조금 겹친다.
            double join = Math.min(radicalWidth, rule / 2);
            part(box, LayoutBox.Type.MATH_RULE, rtl ? baseX : baseX - join, barY, baseWidth + join, rule);
        }
        return ascender + Math.max(0, lower);
    }

    /**
     * Returns the spacing occupied by a root index before the radical.
     * 근호 앞의 지수가 차지하는 간격을 계산한다.
     * @param width the degree margin-box width / 지수의 margin 상자 너비
     * @param em the font size / 글꼴 크기
     * @return the offset to the radical / 근호까지의 오프셋
     */
    private static double beforeRadical(double width, double em) {
        return 5 * em / 18 + Math.max(0, width - 10 * em / 18);
    }

    /**
     * Obtains the square-root glyph and supplies a simple outline for fonts without it.
     * 제곱근 글리프의 윤곽을 얻으며, 글리프가 없으면 간단한 윤곽을 사용한다.
     * @param box the root element box / 근호 요소 상자
     * @return an outline with nonempty bounds / 비어 있지 않은 윤곽
     */
    private static Shape outline(LayoutBox box) {
        String root = "\u221a";
        Font font = FontResolver.resolve(box.style, root);
        if (font.canDisplay(root.charAt(0))) {
            Shape shape = font.createGlyphVector(FontResolver.FRC, root).getOutline();
            if (!shape.getBounds2D().isEmpty()) {
                return shape;
            }
        }
        double em = Math.max(0.01, box.style.fontSizePx());
        Path2D.Double path = new Path2D.Double();
        path.moveTo(0, 0.6 * em);
        path.lineTo(0.15 * em, 0.52 * em);
        path.lineTo(0.32 * em, em);
        path.lineTo(0.64 * em, 0);
        path.lineTo(0.78 * em, 0);
        return new BasicStroke((float) (em / 16)).createStrokedShape(path);
    }

    /**
     * Appends a paint-only part in the enclosing frame. 바깥 프레임에 그리기 전용 부품을 붙인다.
     * @param box the enclosing root box / 바깥 근호 상자
     * @param type outline or rule box type / 윤곽 또는 선 상자 종류
     * @param x the left edge / 왼쪽 가장자리
     * @param y the top edge / 위쪽 가장자리
     * @param width the part width / 부품 너비
     * @param height the part height / 부품 높이
     * @return the appended part / 붙인 부품
     */
    private static LayoutBox part(LayoutBox box, LayoutBox.Type type, double x, double y, double width, double height) {
        LayoutBox part = new LayoutBox(type, null, box.style);
        part.frame = box.frame;
        part.parentFrame = box.frame;
        part.lx = x;
        part.ly = y;
        part.width = width;
        part.height = height;
        box.add(part);
        return part;
    }
}
