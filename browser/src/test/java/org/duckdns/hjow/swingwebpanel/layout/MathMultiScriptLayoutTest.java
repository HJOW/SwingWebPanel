package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Verifies the script pairs and direction of MathML tensor notation.
 * MathML 텐서 표기의 첨자 쌍과 방향을 확인한다.
 */
public final class MathMultiScriptLayoutTest {

    /** Checks paired offsets, empty slots and a baseline shared across pairs. 쌍의 오프셋·빈 자리·공통 기준선을 확인한다. */
    public void testScriptsOnBothSides() {
        LayoutResult result = LayoutTestSupport.layout("<math style='font:28px monospace'><mmultiscripts id='multi'>"
                + "<mn id='base'>0</mn><mn id='post1'>12</mn><mn id='postUp1'>3</mn><none/><mn id='postUp2'>4</mn>"
                + "<mprescripts id='mark'/><mn id='pre1'>5</mn><mrow></mrow><mn id='pre2'>67</mn><mn id='preUp2'>8</mn>"
                + "</mmultiscripts></math>", 310);
        LayoutBox multi = LayoutTestSupport.box(result, "multi");
        LayoutBox base = LayoutTestSupport.box(result, "base");
        LayoutBox post1 = LayoutTestSupport.box(result, "post1");
        LayoutBox postUp1 = LayoutTestSupport.box(result, "postUp1");
        LayoutBox postUp2 = LayoutTestSupport.box(result, "postUp2");
        LayoutBox pre1 = LayoutTestSupport.box(result, "pre1");
        LayoutBox pre2 = LayoutTestSupport.box(result, "pre2");
        LayoutBox preUp2 = LayoutTestSupport.box(result, "preUp2");
        Check.near(multi.getBaseline(), base.getBaseline(), 0.01, "the expression inherits the base baseline");
        Check.isTrue(right(pre1) < pre2.getX() && right(pre2) <= base.getX() + 0.01, "prescripts occupy two ordered columns before the base");
        Check.near(right(pre2), right(preUp2), 0.01, "shorter prescripts align to the column end");
        Check.near(postUp1.getX(), post1.getX(), 0.01, "postscripts align to the column start");
        Check.isTrue(right(post1) < postUp2.getX(), "a none slot preserves the later postscript column");
        Check.near(pre1.getBaseline(), post1.getBaseline(), 0.01, "lower scripts share one baseline");
        Check.near(preUp2.getBaseline(), postUp2.getBaseline(), 0.01, "upper scripts share one baseline");
        Check.isTrue(preUp2.getY() + preUp2.getHeight() < pre2.getY(), "both scripts in a column remain clear of each other");
        Check.near(28 * 0.71, pre2.getStyle().fontSizePx(), 0.01, "prescripts use the script depth");
        Check.equal("compact", pre2.getStyle().keyword(Prop.MATH_SHIFT), "the presubscript uses compact shift");
        Check.equal("normal", preUp2.getStyle().keyword(Prop.MATH_SHIFT), "the presuperscript inherits normal shift");
        Check.near(base.getX(), LayoutTestSupport.box(result, "mark").getX(), 0.01, "the marker shares the base offset");
        Check.equal(2, result.getBoxes(pre2.getNode().getFirstChild()).get(0).getSourceEnd(), "prescript text retains the source span");
    }

    /** Checks RTL and fallback for an incomplete pair or duplicate marker. RTL과 불완전한 쌍 및 중복 구분자의 대체 행을 확인한다. */
    public void testRtlAndInvalidPairs() {
        LayoutResult result = LayoutTestSupport.layout("<math dir='rtl'><mmultiscripts><mn id='rtl'>1</mn>"
                + "<mn id='post'>2</mn><none/><mprescripts/><none/><mn id='pre'>3</mn></mmultiscripts>"
                + "<mmultiscripts id='short'><mn id='onlyBase'>0</mn><mn id='unpaired'>1</mn></mmultiscripts>"
                + "<mmultiscripts id='duplicate'><mn>0</mn><mprescripts/><mprescripts/><mn id='row'>7</mn></mmultiscripts></math>", 210);
        LayoutBox base = LayoutTestSupport.box(result, "rtl");
        Check.isTrue(right(LayoutTestSupport.box(result, "post")) < base.getX() + 0.01, "RTL postscripts are on the physical left");
        Check.isTrue(LayoutTestSupport.box(result, "pre").getX() >= right(base) - 0.01, "RTL prescripts are on the physical right");
        Check.near(LayoutTestSupport.box(result, "onlyBase").getBaseline(), LayoutTestSupport.box(result, "unpaired").getBaseline(), 0.01,
                "an unpaired script uses the row baseline");
        Check.near(LayoutTestSupport.box(result, "duplicate").getBaseline(), LayoutTestSupport.box(result, "row").getBaseline(), 0.01,
                "a duplicate marker uses ordinary row layout");
    }

    /**
     * Gets a box's physical right edge. 상자의 물리적 오른쪽 가장자리를 구한다.
     * @param box the layout box / 배치 상자
     * @return the right edge / 오른쪽 가장자리
     */
    private static double right(LayoutBox box) {
        return box.getX() + box.getWidth();
    }
}
