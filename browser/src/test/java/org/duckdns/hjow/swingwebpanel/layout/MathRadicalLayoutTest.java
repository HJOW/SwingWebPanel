package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.render.RenderTestSupport;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Exercises MathML radical geometry, painting and source ranges.
 * MathML 근호의 배치·그리기와 원문 범위를 확인한다.
 */
public final class MathRadicalLayoutTest {

    /** Checks both sides of the overbar over a row with a fraction. 분수가 든 행을 덮는 근호선의 양끝을 확인한다. */
    public void testSquareRootCoversWholeRadicand() {
        RenderedPage page = RenderTestSupport.page("<div style='font:32px monospace'><span id='text'>X</span> "
                + "<math><msqrt id='sqrt' style='color:red'><mfrac id='frac' style='color:blue'><mn>1</mn><mn>2</mn></mfrac>"
                + "<mn id='second' style='color:blue'>345</mn></msqrt></math></div>", 300, 170, null);
        LayoutBox sqrt = RenderTestSupport.box(page, "sqrt");
        LayoutBox frac = RenderTestSupport.box(page, "frac");
        LayoutBox second = RenderTestSupport.box(page, "second");
        LayoutBox surd = part(sqrt, "MATH_GLYPH");
        LayoutBox bar = part(sqrt, "MATH_RULE");
        Check.near(RenderTestSupport.box(page, "text").getBaseline(), sqrt.getBaseline(), 0.01, "the radical shares the enclosing line's baseline");
        Check.near(frac.getBaseline(), second.getBaseline(), 0.01, "all radicands share one baseline");
        Check.isTrue(bar.getY() + bar.getHeight() < frac.getY(), "the bar clears the tall fraction");
        Check.isTrue(bar.getX() + bar.getWidth() >= second.getX() + second.getWidth() - 0.01, "the bar covers the entire row");
        Check.near(bar.getY(), surd.getY(), 0.01, "the surd reaches the bar");
        Check.equal(3, page.getLayout().getBoxes(second.getNode().getFirstChild()).get(0).getSourceEnd(), "the radicand retains source offsets");
        BufferedImage image = RenderTestSupport.paint(page, 300, 170);
        Check.isTrue(redPixels(image, bar) > 10, "the red bar is drawn");
        Check.isTrue(redPixels(image, surd) > 5, "the red radical outline is drawn");
    }

    /** Checks index scaling and positioning in a mirrored radical and visibility of synthetic parts. RTL 근호 지수의 크기와 위치, 합성 부품의 가시성을 확인한다. */
    public void testIndexedRootRtlAndHiddenParts() {
        RenderedPage page = RenderTestSupport.page("<math dir='rtl' style='font:36px monospace'><mroot id='root' "
                + "style='visibility:hidden;color:red'><mn id='base' style='visibility:visible;color:blue'>23</mn>"
                + "<mn id='index' style='visibility:visible;color:blue'>4</mn></mroot>"
                + "<mroot id='bad'><mn id='only'>5</mn></mroot></math>", 240, 150, null);
        LayoutBox root = RenderTestSupport.box(page, "root");
        LayoutBox base = RenderTestSupport.box(page, "base");
        LayoutBox index = RenderTestSupport.box(page, "index");
        LayoutBox surd = part(root, "MATH_GLYPH");
        LayoutBox bar = part(root, "MATH_RULE");
        Check.near(36 * 0.71 * 0.71, index.getStyle().fontSizePx(), 0.01, "the index uses two more script depth levels");
        Check.isTrue(index.getX() > base.getX(), "an RTL radical places the index toward the physical right");
        Check.isTrue(index.getBaseline() < base.getBaseline(), "the index is raised");
        Check.near(surd.getX(), bar.getX() + bar.getWidth() - Math.min(surd.getWidth(), bar.getHeight() / 2), 0.01, "the RTL bar joins the right-hand radical");
        Check.near(RenderTestSupport.box(page, "bad").getBaseline(), RenderTestSupport.box(page, "only").getBaseline(), 0.01, "an invalid root uses a row");
        BufferedImage image = RenderTestSupport.paint(page, 240, 150);
        Check.equal(0, redPixels(image, surd) + redPixels(image, bar), "hidden synthetic parts are not painted");
    }

    /** Checks a radical nested inside a fraction. 분수에 들어 있는 근호를 확인한다. */
    public void testSquareRootInNumerator() {
        RenderedPage page = RenderTestSupport.page("<math style='font:36px monospace'><mfrac id='fraction'>"
                + "<msqrt id='sqrt' style='color:red'><mn id='n' style='color:blue'>16</mn></msqrt><mn>2</mn></mfrac></math>", 150, 145, null);
        LayoutBox fraction = RenderTestSupport.box(page, "fraction");
        LayoutBox sqrt = RenderTestSupport.box(page, "sqrt");
        LayoutBox bar = part(sqrt, "MATH_RULE");
        LayoutBox surd = part(sqrt, "MATH_GLYPH");
        Check.near(sqrt.getBaseline(), RenderTestSupport.box(page, "n").getBaseline(), 0.01, "the numerator radical retains its baseline");
        Check.isTrue(sqrt.getY() + sqrt.getHeight() < part(fraction, "MATH_RULE").getY(), "the fraction rule clears the numerator");
        BufferedImage image = RenderTestSupport.paint(page, 150, 145);
        Check.isTrue(redPixels(image, bar) + redPixels(image, surd) > 10, "the nested radical is drawn");
    }

    /**
     * Finds a paint-only part of a root. 근호의 그리기 전용 부품을 찾는다.
     * @param root the root box / 근호 상자
     * @param type the name of the sought type / 찾을 부품 종류 이름
     * @return the paint-only part / 그리기 전용 부품
     */
    private static LayoutBox part(LayoutBox root, String type) {
        // 근호 바로 아래의 합성 상자를 찾는다.
        for (LayoutBox child : root.getChildren()) {
            if (child.getType().name().equals(type)) {
                return child;
            }
        }
        throw new AssertionError("missing radical part " + type);
    }

    /**
     * Counts red pixels within a paint-only part. 그리기 전용 부품의 붉은 픽셀 수를 센다.
     * @param image the painted page / 그린 페이지
     * @param part the part to sample / 측정할 부품
     * @return the red pixel count / 붉은 픽셀 개수
     */
    private static int redPixels(BufferedImage image, LayoutBox part) {
        int count = 0;
        // 안티앨리어싱된 윤곽을 포함하도록 경계 사각형의 정수 픽셀을 확인한다.
        for (int y = (int) part.getY(); y < Math.ceil(part.getY() + part.getHeight()); y++) {
            for (int x = (int) part.getX(); x < Math.ceil(part.getX() + part.getWidth()); x++) { // 이 줄의 픽셀을 확인한다.
                int rgb = RenderTestSupport.rgb(image, x, y);
                if ((rgb >>> 16) > 180 && (rgb & 0x00ffff) < 0x003f3f) {
                    count++;
                }
            }
        }
        return count;
    }
}
