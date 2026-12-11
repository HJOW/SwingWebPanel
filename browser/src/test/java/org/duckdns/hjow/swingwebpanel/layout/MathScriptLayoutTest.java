package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.render.RenderTestSupport;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Regressions for MathML postscripts and their placement on a document line.
 * MathML 뒤첨자와 문서 줄의 기준선 배치를 확인한다.
 */
public final class MathScriptLayoutTest {

    /** Checks shared bases, a nonoverlapping script column, source offsets, and pixels. 기준선·첨자 열의 간격·원문 위치·픽셀을 확인한다. */
    public void testPairedScriptsUseOneColumn() {
        RenderedPage page = RenderTestSupport.page("<p style='font:32px monospace'><span id='text'>H</span> "
                + "<math><msubsup id='pair'><mn id='base'>0</mn>"
                + "<mn id='sub' style='color:blue'>123</mn><mn id='sup' style='color:red'>9</mn></msubsup></math></p>", 270, 150, null);
        LayoutBox pair = RenderTestSupport.box(page, "pair");
        LayoutBox base = RenderTestSupport.box(page, "base");
        LayoutBox sub = RenderTestSupport.box(page, "sub");
        LayoutBox sup = RenderTestSupport.box(page, "sup");
        Check.near(base.getBaseline(), pair.getBaseline(), 0.01, "the base defines the whole expression's baseline");
        Check.near(RenderTestSupport.box(page, "text").getBaseline(), pair.getBaseline(), 0.01, "surrounding text shares the baseline");
        Check.isTrue(sup.getBaseline() < base.getBaseline() && base.getBaseline() < sub.getBaseline(), "scripts straddle the base");
        Check.isTrue(sup.getY() + sup.getHeight() < sub.getY(), "scripts do not overlap");
        Check.near(base.getX() + base.getWidth(), sub.getX(), 0.01, "the scripts follow the base");
        Check.near(sub.getX(), sup.getX(), 0.01, "scripts share one column");
        Check.near(32 * 0.71, sub.getStyle().fontSizePx(), 0.01, "script font size scales by one depth");
        Check.equal(3, page.getLayout().getBoxes(sub.getNode().getFirstChild()).get(0).getSourceEnd(), "script text retains its source span");
        BufferedImage image = RenderTestSupport.paint(page, 270, 150);
        Check.isTrue(hasColor(image, sub, 0x0000ff), "the blue subscript is painted");
        Check.isTrue(hasColor(image, sup, 0xff0000), "the red superscript is painted");
    }

    /** Checks nested single scripts, RTL placement, and row fallback for invalid arity. 중첩된 단독 첨자, RTL 배치와 항 누락의 대체 행을 확인한다. */
    public void testNestedScriptsAndRtl() {
        LayoutResult result = LayoutTestSupport.layout("<math dir='rtl' style='font-size:24px'>"
                + "<msub id='outer'><mn id='root'>8</mn><msup id='sub'><mn id='inner'>7</mn><mn id='top'>6</mn></msup></msub>"
                + "<msup id='bad'><mn id='only'>0</mn></msup></math>", 290);
        LayoutBox root = LayoutTestSupport.box(result, "root");
        LayoutBox sub = LayoutTestSupport.box(result, "sub");
        LayoutBox inner = LayoutTestSupport.box(result, "inner");
        LayoutBox top = LayoutTestSupport.box(result, "top");
        Check.isTrue(sub.getX() + sub.getWidth() <= root.getX() + 0.01, "RTL script precedes its base physically");
        Check.isTrue(top.getX() + top.getWidth() <= inner.getX() + 0.01, "the nested superscript follows its own direction");
        Check.isTrue(root.getBaseline() < sub.getBaseline() && top.getBaseline() < inner.getBaseline(), "each script shifts relative to its own base");
        Check.near(24 * 0.71 * 0.71, top.getStyle().fontSizePx(), 0.01, "nested script depth accumulates");
        LayoutBox bad = LayoutTestSupport.box(result, "bad");
        Check.near(bad.getBaseline(), LayoutTestSupport.box(result, "only").getBaseline(), 0.01, "invalid arity uses row layout");
    }

    /** Checks computed and inherited compact shift for a superscript. 위첨자의 compact 이동값 계산과 상속을 확인한다. */
    public void testCompactMathShiftReducesSuperscriptRise() {
        LayoutResult result = LayoutTestSupport.layout("<math style='font:36px monospace'>"
                + "<msup id='normal'><mn>0</mn><mn id='upper'>2</mn></msup>"
                + "<mrow style='math-shift:compact'><msup id='compact'><mn>0</mn><mn id='lower'>2</mn></msup></mrow></math>", 240);
        LayoutBox normal = LayoutTestSupport.box(result, "normal");
        LayoutBox compact = LayoutTestSupport.box(result, "compact");
        double first = normal.getBaseline() - LayoutTestSupport.box(result, "upper").getBaseline();
        double second = compact.getBaseline() - LayoutTestSupport.box(result, "lower").getBaseline();
        Check.equal("compact", compact.getStyle().keyword(Prop.MATH_SHIFT), "the script expression inherits the shift");
        Check.isTrue(second > 0 && second < first, "compact shift brings the superscript closer to the baseline");
    }

    /**
     * Looks for an exact foreground color inside the supplied operand.
     * 항 안에서 지정한 전경색 픽셀을 찾는다.
     * @param image rasterized page / 래스터 페이지
     * @param operand operand box / 항 상자
     * @param color foreground RGB / 전경 RGB
     * @return whether the color is present / 색이 있으면 true
     */
    private static boolean hasColor(BufferedImage image, LayoutBox operand, int color) {
        // 항의 사각형 안에 그려진 픽셀만 확인한다.
        for (int y = (int) operand.getY(); y < Math.ceil(operand.getY() + operand.getHeight()); y++) {
            for (int x = (int) operand.getX(); x < Math.ceil(operand.getX() + operand.getWidth()); x++) { // 같은 줄의 픽셀을 읽는다.
                if (RenderTestSupport.rgb(image, x, y) == color) {
                    return true;
                }
            }
        }
        return false;
    }
}
