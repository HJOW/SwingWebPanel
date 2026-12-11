package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks contextual MathML operator margins in ordinary document layout.
 * 일반 문서 배치에서 문맥에 따른 MathML 연산자 간격을 확인한다.
 */
public final class MathOperatorSpacingTest {

    /** Checks prefix, infix, postfix and explicit spacing in one row. 한 행의 전위·중위·후위 연산자와 지정 간격을 확인한다. */
    public void testFormsAndExplicitSpaces() {
        LayoutResult page = LayoutTestSupport.layout("<math style='font-size:18px'><mspace width='5px'/><mrow><mtext> </mtext></mrow>"
                + "<mo id='prefix'>+</mo><mn>1</mn><mo id='binary'>+</mo><mn>2</mn>"
                + "<mo id='custom' form='InFiX' lspace='200%' rspace='2em'>+</mo><mn>3</mn>"
                + "<mo id='negative' form='prefix' lspace='-2px' rspace='auto'>+</mo><mn>4</mn>"
                + "<mo id='postfix'>!</mo></math>", 400);
        spaces(page, "prefix", 0, 0);
        spaces(page, "binary", 4, 4);
        spaces(page, "custom", 8, 36);
        spaces(page, "negative", -2, 0);
        spaces(page, "postfix", 0, 0);
    }

    /** Checks one application of operator spacing and placement on logical sides in RTL. 포장된 연산자 간격이 RTL 논리 방향에 맞게 한 번 적용되는지 확인한다. */
    public void testWrappedOperatorUsesCoreFontAndRtlSides() {
        LayoutResult page = LayoutTestSupport.layout("<math dir='rtl' style='font-size:18px'><mn>1</mn>"
                + "<msub id='script'><mrow id='row'><mo id='operator' style='font-size:10px' lspace='1em' rspace='2em'>+</mo>"
                + "<mtext> </mtext></mrow><mn>2</mn></msub>"
                + "<mfrac id='fraction'><mrow><mo id='numerator' lspace='6px' rspace='3px'>+</mo></mrow><mn>4</mn></mfrac>"
                + "<mn>3</mn></math>", 320);
        spaces(page, "script", 20, 10);
        spaces(page, "row", 0, 0);
        spaces(page, "operator", 0, 0);
        spaces(page, "fraction", 3, 6);
        spaces(page, "numerator", 0, 0);
    }

    /**
     * Checks physical margins on one operator's outer box. 연산자 바깥 상자의 물리 여백을 확인한다.
     * @param page the laid-out document / 배치한 문서
     * @param id element id / 요소 ID
     * @param left expected left margin / 기대 왼쪽 여백
     * @param right expected right margin / 기대 오른쪽 여백
     */
    private static void spaces(LayoutResult page, String id, double left, double right) {
        LayoutBox box = LayoutTestSupport.box(page, id);
        Check.near(left, box.getMarginLeft(), 0.01, id + " left margin");
        Check.near(right, box.getMarginRight(), 0.01, id + " right margin");
    }
}
