package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.render.RenderTestSupport;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * MathML fraction geometry and raster output.
 * MathML 분수의 기하와 래스터 출력 시험이다.
 */
public final class MathFractionLayoutTest {

    /** Checks a centered numerator and denominator and a visible fraction rule. 가운데에 놓인 분자·분모와 분수선을 확인한다. */
    public void testFractionGeometryAndRule() {
        RenderedPage page = RenderTestSupport.page("<div style='font:24px monospace'><span id='text'>x</span> "
                + "<math><mfrac id='fraction' linethickness='2px' style='color:red'>"
                + "<mn id='num' style='color:transparent'>1</mn>\n <mn id='den' style='color:transparent'>234</mn>"
                + "</mfrac></math></div>", 250, 130, null);
        LayoutBox fraction = RenderTestSupport.box(page, "fraction");
        LayoutBox num = RenderTestSupport.box(page, "num");
        LayoutBox den = RenderTestSupport.box(page, "den");
        LayoutBox text = RenderTestSupport.box(page, "text");
        Check.isTrue(num.getY() + num.getHeight() < den.getY(), "the numerator and denominator are vertically separated");
        Check.near(center(num), center(den), 0.01, "both terms share the same inline center");
        Check.near(den.getWidth(), fraction.getContentWidth(), 0.01, "the wider term defines the intrinsic content width");
        Check.near(text.getBaseline(), fraction.getBaseline(), 0.01, "the fraction uses the enclosing text baseline");
        BufferedImage ink = RenderTestSupport.paint(page, 250, 130);
        int rules = 0;
        // 분자 아래와 분모 위 사이의 픽셀에서 분수선 높이를 확인한다.
        for (int y = (int) Math.ceil(num.getY() + num.getHeight()); y < (int) Math.floor(den.getY()); y++) {
            if (RenderTestSupport.rgb(ink, (int) center(fraction), y) == 0xff0000) {
                rules++;
            }
        }
        Check.isTrue(rules >= 1 && rules <= 2, "a red rule with the requested thickness lies between the terms");
        Check.equal(3, page.getLayout().getBoxes(den.getNode().getFirstChild()).get(0).getSourceEnd(), "denominator text retains its source range");
    }

    /** Checks a barless stack and row fallback when a term is absent. 선 없는 묶음과 항이 빠진 경우의 대체 행을 확인한다. */
    public void testFractionWithoutRuleAndInvalidArity() {
        RenderedPage page = RenderTestSupport.page("<math><mfrac id='stack' linethickness='0' style='color:red'>"
                + "<mn id='one' style='color:transparent'>1</mn><mn id='two' style='color:transparent'>2</mn>"
                + "</mfrac><mfrac id='bad'><mn id='only'>3</mn></mfrac></math>", 180, 100, null);
        LayoutBox one = RenderTestSupport.box(page, "one");
        LayoutBox two = RenderTestSupport.box(page, "two");
        LayoutBox bad = RenderTestSupport.box(page, "bad");
        Check.isTrue(one.getBaseline() < two.getBaseline(), "zero thickness retains a vertical stack");
        Check.near(bad.getBaseline(), RenderTestSupport.box(page, "only").getBaseline(), 0.01, "invalid arity uses a normal row");
        BufferedImage ink = RenderTestSupport.paint(page, 180, 100);
        // 투명한 항을 그린 영역에는 선이 없는 분수의 빨간 픽셀이 생기지 않는다.
        for (int y = (int) Math.floor(one.getY()); y < (int) Math.ceil(two.getY() + two.getHeight()); y++) {
            Check.isTrue(RenderTestSupport.rgb(ink, (int) center(one), y) != 0xff0000, "zero thickness paints no red rule");
        }
    }

    /** Checks the reference thickness for a percentage. 백분율 굵기의 기준값을 확인한다. */
    public void testPercentageThicknessUsesDefaultRule() {
        String terms = "<mn>1</mn><mn>2</mn>";
        RenderedPage page = RenderTestSupport.page("<math style='font-size:32px'>"
                + "<mfrac id='normal'>" + terms + "</mfrac>"
                + "<mfrac id='double' linethickness='200%'>" + terms + "</mfrac></math>", 160, 120, null);
        double normal = ruleThickness(RenderTestSupport.box(page, "normal"));
        Check.isTrue(normal > 0, "the font supplies a nonzero default rule");
        Check.near(2 * normal, ruleThickness(RenderTestSupport.box(page, "double")), 0.01, "percentage scales the default rule");
    }

    /**
     * Finds the height of the fraction rule. 분수선의 높이를 찾는다.
     * @param box the fraction box / 분수 상자
     * @return the rule thickness, or zero if absent / 분수선 굵기. 없으면 0
     */
    private static double ruleThickness(LayoutBox box) {
        // 분수 아래의 합성 그리기 상자에서 선의 높이를 얻는다.
        for (LayoutBox child : box.getChildren()) {
            if (child.getType() == LayoutBox.Type.MATH_RULE) {
                return child.getHeight();
            }
        }
        return 0;
    }

    /**
     * Returns the horizontal center of a box. 상자의 가로 가운데 위치를 구한다.
     * @param box the measured layout box / 측정한 배치 상자
     * @return horizontal center / 가로 가운데
     */
    private static double center(LayoutBox box) {
        return box.getX() + box.getWidth() / 2;
    }
}
