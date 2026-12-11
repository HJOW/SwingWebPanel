package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.render.RenderTestSupport;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Tests size constraints, source mapping and pixels of stretchy MathML operators.
 * 늘어나는 MathML 연산자의 크기 제약, 원문 연결과 픽셀을 확인한다.
 */
public final class MathOperatorStretchTest {

    /** Checks that a parenthesized tall term stretches and still maps to source text. 높은 항을 감싼 괄호가 늘어나며 원문 연결이 유지되는지 확인한다. */
    public void testParenthesesStretchToTallOperand() {
        RenderedPage page = RenderTestSupport.page("<math style='font:24px monospace'><mrow>"
                + "<mo id='open' style='color:red'>(</mo><mspace id='space' height='42px' depth='33px' width='20px'/>"
                + "<mo id='close' style='color:red'>)</mo><mn>2</mn></mrow></math>", 180, 145, null);
        LayoutBox open = RenderTestSupport.box(page, "open");
        LayoutBox close = RenderTestSupport.box(page, "close");
        LayoutBox space = RenderTestSupport.box(page, "space");
        Check.near(space.getBaseline(), open.getBaseline(), 0.01, "the stretched delimiter preserves the row baseline");
        Check.near(open.getHeight(), close.getHeight(), 0.01, "opening and closing delimiters stretch symmetrically");
        Check.isTrue(open.getHeight() >= space.getHeight(), "the delimiter spans the tall operand");
        LayoutBox text = page.getLayout().getBoxes(open.getNode().getFirstChild()).get(0);
        Check.equal(1, text.getSourceEnd(), "the stretched glyph still maps to the source text");
        Check.near(open.getHeight(), text.getMathGlyphOutline().getBounds2D().getHeight(), 0.01, "the scaled outline fills the stretch box");
        BufferedImage ink = RenderTestSupport.paint(page, 180, 145);
        int coloredRows = 0;
        // 괄호의 세로 범위에서 붉은 픽셀이 있는 줄을 센다.
        for (int y = (int) open.getY(); y < Math.ceil(open.getY() + open.getHeight()); y++) {
            for (int x = (int) open.getX(); x < Math.ceil(open.getX() + open.getWidth()); x++) { // 한 줄에서 그린 픽셀을 찾는다.
                int rgb = RenderTestSupport.rgb(ink, x, y);
                if ((rgb >>> 16) > 170 && (rgb & 0xffff) < 0x443f) {
                    coloredRows++;
                    break;
                }
            }
        }
        Check.isTrue(coloredRows > 45, "red ink is painted through the stretched glyph height");
    }

    /** Checks maximum and minimum sizes, explicit disabling and wrapped operators. 최대·최소 크기, 명시적 비활성화와 포장된 연산자를 확인한다. */
    public void testSizeOverridesAndWrappedOperator() {
        LayoutResult page = LayoutTestSupport.layout("<math style='font:24px monospace'><mrow>"
                + "<mrow id='wrapped'><mo id='bounded' maxsize='28px' minsize='21px' symmetric='false'>(</mo><mtext> </mtext></mrow>"
                + "<mspace height='48px' depth='31px' width='20px'/>"
                + "<mo id='off' stretchy='false'>)</mo></mrow>"
                + "<mrow><mo id='minimum' minsize='52px'>(</mo><mn>1</mn></mrow></math>", 240);
        LayoutBox bounded = LayoutTestSupport.box(page, "bounded");
        LayoutBox off = LayoutTestSupport.box(page, "off");
        LayoutBox minimum = LayoutTestSupport.box(page, "minimum");
        Check.near(28, bounded.getHeight(), 0.01, "the core receives the wrapper's constrained stretch");
        Check.near(52, minimum.getHeight(), 0.01, "minimum size increases a small target");
        Check.isTrue(off.getHeight() < 38, "an explicitly nonstretchy operator retains its line height");
    }
}
