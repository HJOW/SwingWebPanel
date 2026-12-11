package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.render.RenderTestSupport;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks positioning of MathML centered accents and movable limits.
 * 가운데에 놓는 MathML 장식과 위치를 바꾸는 한계의 배치를 확인한다.
 */
public final class MathLimitLayoutTest {

    /** Checks centering, font depths, external baseline, and source ranges. 가운데 정렬, 글꼴 깊이, 바깥 기준선과 원문 범위를 확인한다. */
    public void testDisplayLimitsAndAccents() {
        LayoutResult page = LayoutTestSupport.layout("<math display='block' style='font-size:28px'>"
                + "<munderover id='limits' accent='TRUE'><mn id='base'>11</mn><mn id='under'>987</mn><mo id='over'>^</mo></munderover>"
                + "<munder accentunder='true'><mn>1</mn><mo id='underAccent'>_</mo></munder>"
                + "<mover id='invalid'><mn id='only'>1</mn></mover></math>", 300);
        LayoutBox box = LayoutTestSupport.box(page, "limits");
        LayoutBox base = LayoutTestSupport.box(page, "base");
        LayoutBox under = LayoutTestSupport.box(page, "under");
        LayoutBox over = LayoutTestSupport.box(page, "over");
        Check.near(base.getBaseline(), box.getBaseline(), 0.01, "the base determines the external baseline");
        Check.near(center(base), center(under), 0.01, "the underscript shares the base center");
        Check.near(center(base), center(over), 0.01, "the overscript shares the base center");
        Check.isTrue(over.getY() + over.getHeight() < base.getY() && base.getY() + base.getHeight() < under.getY(), "the scripts clear the base");
        Check.near(28 * 0.71, under.getStyle().fontSizePx(), 0.01, "a normal limit is a script size");
        Check.near(28, over.getStyle().fontSizePx(), 0.01, "accent inherits the font size");
        Check.near(28, LayoutTestSupport.box(page, "underAccent").getStyle().fontSizePx(), 0.01, "accentunder inherits the size");
        Check.equal(3, page.getBoxes(under.getNode().getFirstChild()).get(0).getSourceEnd(), "script text retains its source span");
        Check.near(LayoutTestSupport.box(page, "invalid").getBaseline(), LayoutTestSupport.box(page, "only").getBaseline(), 0.01, "invalid arity falls back to a row");
    }

    /** Checks movable limits in compact math and explicit disabling. compact 수식에서 한계 이동과 명시적 비활성화를 확인한다. */
    public void testCompactMovableLimitsUseSideScripts() {
        LayoutResult page = LayoutTestSupport.layout("<math style='font-size:30px'>"
                + "<munder><mo id='sum'>&#x2211;</mo><mn id='moved'>1</mn></munder>"
                + "<munder><mo id='fixed' movablelimits='false'>&#x2211;</mo><mn id='stacked'>2</mn></munder>"
                + "<mover style='math-style:normal'><mo id='normal'>&#x2211;</mo><mn id='above'>3</mn></mover></math>", 300);
        LayoutBox sum = LayoutTestSupport.box(page, "sum");
        LayoutBox moved = LayoutTestSupport.box(page, "moved");
        Check.isTrue(moved.getX() >= sum.getX() + sum.getWidth() - 0.01, "the compact limit is beside its operator");
        Check.isTrue(moved.getBaseline() > sum.getBaseline(), "the moved limit remains a lower script");
        Check.near(center(LayoutTestSupport.box(page, "fixed")), center(LayoutTestSupport.box(page, "stacked")), 0.01, "explicit false keeps a centered limit");
        Check.near(center(LayoutTestSupport.box(page, "normal")), center(LayoutTestSupport.box(page, "above")), 0.01, "normal style keeps a centered limit");
    }

    /** Checks horizontal accent stretching, wrapped cores, and paint output. 가로 장식 늘이기와 포장된 연산자 및 픽셀 출력을 확인한다. */
    public void testInlineStretchCoversBase() {
        RenderedPage page = RenderTestSupport.page("<math style='font:28px monospace'>"
                + "<mover accent='true'><mn id='wide'>1234567</mn><mrow id='wrapped'><mo id='arrow' style='color:red'>&#x2192;</mo>"
                + "<mtext> </mtext></mrow></mover>"
                + "<munder accentunder='true'><mn id='wide2'>9876</mn><mo id='direct'>&#x2192;</mo></munder>"
                + "<mover><mn id='wide3'>4567</mn><mo id='off' stretchy='false'>&#x2192;</mo></mover></math>", 360, 140, null);
        LayoutBox wide = RenderTestSupport.box(page, "wide");
        LayoutBox wrap = RenderTestSupport.box(page, "wrapped");
        LayoutBox arrow = RenderTestSupport.box(page, "arrow");
        Check.near(wide.getWidth(), wrap.getWidth(), 0.01, "inline constraint reaches a wrapped accent");
        Check.near(wide.getWidth(), arrow.getWidth(), 0.01, "a horizontally stretched glyph covers the base");
        Check.near(center(wide), center(arrow), 0.01, "the stretched operator remains centered");
        Check.near(RenderTestSupport.box(page, "wide2").getWidth(), RenderTestSupport.box(page, "direct").getWidth(), 0.01, "the direct underscript stretches");
        Check.isTrue(RenderTestSupport.box(page, "off").getWidth() < RenderTestSupport.box(page, "wide3").getWidth(), "explicit false preserves natural width");
        LayoutBox text = page.getLayout().getBoxes(arrow.getNode().getFirstChild()).get(0);
        Check.equal(1, text.getSourceEnd(), "the stretched glyph maps to its source");
        BufferedImage image = RenderTestSupport.paint(page, 360, 140);
        int inkColumns = 0;
        // 넓어진 장식에서 붉은 획이 존재하는 열의 수를 센다.
        for (int x = (int) arrow.getX(); x < Math.ceil(arrow.getX() + arrow.getWidth()); x++) {
            for (int y = (int) arrow.getY(); y < Math.ceil(arrow.getY() + arrow.getHeight()); y++) { // 한 열에서 붉은 획을 확인한다.
                int rgb = RenderTestSupport.rgb(image, x, y);
                if ((rgb >>> 16) > 175 && (rgb & 0xffff) < 0x8080) {
                    inkColumns++;
                    break;
                }
            }
        }
        Check.isTrue(inkColumns > 60, "the red outline spans the wide accent");
    }

    /**
     * Returns the center of a box. 상자의 가운데 좌표를 구한다.
     * @param box the box to measure / 측정할 상자
     * @return its horizontal center / 가로 가운데 좌표
     */
    private static double center(LayoutBox box) {
        return box.getX() + box.getWidth() / 2;
    }
}
