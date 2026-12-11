package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.css.cascade.ComputedStyle;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Tests inherited MathML styles and depth through normal document layout.
 * 일반 문서 배치에서 수식 스타일과 깊이의 상속을 시험한다.
 */
public final class MathDepthLayoutTest {

    /** Checks nested fractions in inline and display math. 인라인 수식과 블록 수식에서 중첩 분수를 확인한다. */
    public void testFractionChildrenUseInheritedMathStyle() {
        String fraction = "<mfrac><mfrac id='nested'><mn id='inner'>12</mn><mn>3</mn></mfrac><mn>4</mn></mfrac>";
        LayoutResult inline = LayoutTestSupport.layout("<math style='font-size:32px'>" + fraction + "</math>", 240);
        LayoutResult display = LayoutTestSupport.layout("<math display='block' style='font-size:32px'>" + fraction + "</math>", 240);
        checkDepth(inline, "nested", "compact", 1, 32 * 0.71);
        checkDepth(inline, "inner", "compact", 2, 32 * 0.71 * 0.71);
        checkDepth(display, "nested", "compact", 0, 32);
        checkDepth(display, "inner", "compact", 1, 32 * 0.71);
        LayoutBox small = LayoutTestSupport.box(inline, "nested");
        LayoutBox large = LayoutTestSupport.box(display, "nested");
        Check.isTrue(small.getWidth() < large.getWidth() && small.getHeight() < large.getHeight(), "compacted terms reduce both dimensions");
    }

    /** Checks signed and absolute depth hints, author CSS, and invalid values. 상대·절대 깊이 힌트와 작성자 CSS, 잘못된 값을 확인한다. */
    public void testScriptLevelAndAuthorCss() {
        LayoutResult result = LayoutTestSupport.layout("<math style='font-size:32px'>"
                + "<mrow id='base' scriptlevel='+1' displaystyle='TrUe'>"
                + "<mn id='inherit'>1</mn><mn id='smaller' scriptlevel='+1'>2</mn><mn id='larger' scriptlevel='-1'>3</mn>"
                + "<mn id='absolute' scriptlevel='0'>4</mn>"
                + "<mn id='override' scriptlevel='5' displaystyle='true' style='math-depth:add(calc(2 - 1)); math-style:compact; font-size:19px'>5</mn>"
                + "<mn id='invalid' scriptlevel='2; color:red' style='math-depth:add(1.5)'>6</mn>"
                + "<mn id='auto' style='math-depth:auto-add; math-style:compact'>7</mn></mrow></math>", 340);
        checkDepth(result, "base", "normal", 1, 32 * 0.71);
        checkDepth(result, "inherit", "normal", 1, 32 * 0.71);
        checkDepth(result, "smaller", "normal", 2, 32 * 0.71 * 0.71);
        checkDepth(result, "larger", "normal", 0, 32);
        checkDepth(result, "absolute", "normal", 0, 32);
        checkDepth(result, "override", "compact", 2, 19);
        checkDepth(result, "invalid", "normal", 1, 32 * 0.71);
        checkDepth(result, "auto", "compact", 1, 32 * 0.71);
    }

    /**
     * Checks the computed properties used for a rendered element.
     * 표시하는 요소에 적용된 계산 속성을 확인한다.
     * @param result the laid out document / 배치한 문서
     * @param id the element id / 요소의 ID
     * @param mode expected math-style / 기대 수식 스타일
     * @param depth expected integer depth / 기대 정수 깊이
     * @param size expected font size in pixels / 기대 글꼴 크기. 픽셀 단위
     */
    private static void checkDepth(LayoutResult result, String id, String mode, int depth, double size) {
        ComputedStyle style = LayoutTestSupport.box(result, id).getStyle();
        Check.equal(mode, style.keyword(Prop.MATH_STYLE), id + " math-style");
        Check.near(depth, style.number(Prop.MATH_DEPTH), 0, id + " math-depth");
        Check.near(size, style.fontSizePx(), 0.01, id + " font-size");
    }
}
