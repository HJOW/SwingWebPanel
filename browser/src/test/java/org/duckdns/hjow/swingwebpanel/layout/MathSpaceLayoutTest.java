package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Layout checks for MathML presentation attributes and explicit spacing.
 * MathML 표현 속성과 명시적 공간의 배치 시험이다.
 */
public final class MathSpaceLayoutTest {

    /** Checks dimensions, the requested ascent and precedence of CSS. 크기, 요청한 ascent 및 CSS의 우선순위를 확인한다. */
    public void testSpaceWidthHeightDepth() {
        LayoutResult result = LayoutTestSupport.layout("<math style='font-size:20px'>"
                + "<mspace id='normal' width='1em' height='6px' depth='4px'/>"
                + "<mspace id='css' width='2em' height='8px' depth='3px' style='width:12px;height:16px'/>"
                + "<mspace id='invalid' width='50%' height='20%' depth='4px'/>"
                + "<mspace id='negative' width='5px' height='-2px' depth='5px'/></math>", 300);
        LayoutBox space = LayoutTestSupport.box(result, "normal");
        LayoutBox css = LayoutTestSupport.box(result, "css");
        LayoutBox invalid = LayoutTestSupport.box(result, "invalid");
        LayoutBox negative = LayoutTestSupport.box(result, "negative");
        Check.near(20, space.getContentWidth(), 0.01, "relative width uses the font size");
        Check.near(10, space.getContentHeight(), 0.01, "the two block extents are summed");
        Check.near(6, space.getBaseline() - space.getContentY(), 0.01, "height supplies the requested ascent");
        Check.near(12, css.getContentWidth(), 0.01, "author width overrides the attribute");
        Check.near(16, css.getContentHeight(), 0.01, "author height overrides the attribute sum");
        Check.near(8, css.getBaseline() - css.getContentY(), 0.01, "the height attribute still defines the ascent");
        Check.near(0, invalid.getContentWidth(), 0.01, "a percentage width attribute is ignored");
        Check.near(4, invalid.getContentHeight(), 0.01, "a percentage height attribute is ignored");
        Check.near(0, invalid.getBaseline() - invalid.getContentY(), 0.01, "the omitted ascent starts at the top");
        Check.near(3, negative.getContentHeight(), 0.01, "the signed height and depth still form the CSS height");
        Check.near(0, negative.getBaseline() - negative.getContentY(), 0.01, "requested ascent is clamped at zero");
    }

    /** Checks inherited math style attributes and rejection of non-values. 수식 표현 속성의 상속과 잘못된 값의 거부를 확인한다. */
    public void testMathPresentationAttributes() {
        LayoutResult result = LayoutTestSupport.layout("<math id='rtl' dir='RTL' mathbackground='#003366' mathcolor='red' mathsize='20px'>"
                + "<mi id='token' style='color:blue'>x</mi>"
                + "<mi id='invalid' mathcolor='white;position:absolute' mathsize='32px;position:absolute'>a</mi></math>", 300);
        LayoutBox rtl = LayoutTestSupport.box(result, "rtl");
        LayoutBox token = LayoutTestSupport.box(result, "token");
        LayoutBox invalid = LayoutTestSupport.box(result, "invalid");
        Check.equal("rtl", rtl.getStyle().keyword(Prop.DIRECTION), "the direction hint is ASCII case-insensitive");
        Check.equal(0xff003366, rtl.getStyle().color(Prop.BACKGROUND_COLOR), "the background hint is a CSS color");
        Check.equal(0xff0000ff, token.getStyle().color(Prop.COLOR), "author color overrides the inherited attribute");
        Check.equal(0xffff0000, invalid.getStyle().color(Prop.COLOR), "invalid color syntax leaves the inherited color");
        Check.near(20, invalid.getStyle().fontSizePx(), 0.01, "font size is inherited from mathsize");
        Check.equal("static", invalid.getStyle().position(), "attribute text cannot become another CSS declaration");
    }
}
