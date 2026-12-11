package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Layout cases for MathML in a real HTML document.
 * 실제 HTML 문서의 MathML 배치 시험이다.
 */
public final class MathLayoutTest {

    /** Checks a math row, math annotations and the surrounding alphabetic baseline. 수식 행과 주석 및 주변 글의 기준선을 확인한다. */
    public void testInlineMathRowAndSemantics() {
        LayoutResult result = LayoutTestSupport.layout("<p style='font-size:20px'><span id='prefix'>before</span> "
                + "<math id='math'><semantics><mrow id='row'><mi id='variable'>x</mi><mo id='plus'>+</mo><mn id='number'>1</mn></mrow>"
                + "<annotation id='annotation'>x+1</annotation></semantics></math> <span id='suffix'>after</span></p>", 300);
        LayoutBox math = LayoutTestSupport.box(result, "math");
        LayoutBox row = LayoutTestSupport.box(result, "row");
        LayoutBox variable = LayoutTestSupport.box(result, "variable");
        LayoutBox plus = LayoutTestSupport.box(result, "plus");
        LayoutBox number = LayoutTestSupport.box(result, "number");
        LayoutBox prefix = LayoutTestSupport.box(result, "prefix");
        LayoutBox suffix = LayoutTestSupport.box(result, "suffix");
        Check.equal("inline math", math.getStyle().display(), "the formula has an inline math display");
        Check.equal("block math", row.getStyle().display(), "row elements have an internal math display");
        Check.near(prefix.getBaseline(), variable.getBaseline(), 0.01, "the equation shares the text baseline");
        Check.near(variable.getBaseline(), number.getBaseline(), 0.01, "all tokens share a baseline");
        Check.isTrue(variable.getX() < plus.getX() && plus.getX() < number.getX(), "tokens flow along the row");
        Check.isTrue(suffix.getX() >= math.getX() + math.getWidth(), "the formula participates atomically in the enclosing line");
        Document doc = math.getNode().getOwnerDocument();
        Element annotation = doc.getElementById("annotation");
        Check.equal(Namespaces.MATHML, annotation.getNamespaceURI(), "the parser preserves the annotation namespace");
        Check.equal("x+1", annotation.getTextContent(), "the hidden annotation remains in the DOM");
        Check.isTrue(result.getBoxes(annotation).isEmpty(), "the annotation is excluded from layout");
        Check.equal(1, result.getBoxes(number.getNode().getFirstChild()).get(0).getSourceEnd(), "the number keeps its source range");
    }

    /** Checks block formula centering and the fallback displays of ordinary HTML. 블록 수식의 가운데 정렬과 일반 HTML의 대응 표시를 확인한다. */
    public void testBlockMathAndOutsideDisplay() {
        LayoutResult result = LayoutTestSupport.layout("<div id='frame' style='width:160px'>"
                + "<span id='before' style='display:math inline'>before</span>"
                + "<math id='formula' display='BLOCK'><maction><mn id='shown'>1</mn><mn id='hidden'>2</mn></maction></math>"
                + "<span id='after' style='display:block math'>after</span></div>", 240);
        LayoutBox formula = LayoutTestSupport.box(result, "formula");
        LayoutBox first = LayoutTestSupport.box(result, "before");
        LayoutBox last = LayoutTestSupport.box(result, "after");
        LayoutBox shown = LayoutTestSupport.box(result, "shown");
        Check.equal("block math", formula.getStyle().display(), "the display attribute selects block math case-insensitively");
        Check.equal("inline", first.getStyle().display(), "the math display on an ordinary inline falls back to inline flow");
        Check.equal("block", last.getStyle().display(), "the math display on an ordinary block falls back to block flow");
        Check.isTrue(first.getY() < formula.getY() && last.getY() >= formula.getY() + formula.getHeight(), "block math is on its own line");
        Check.near(formula.getX() + formula.getWidth() / 2, shown.getX() + shown.getWidth() / 2, 0.01, "the equation is centered");
        Check.isTrue(result.getBoxes(formula.getNode().getOwnerDocument().getElementById("hidden")).isEmpty(), "only the first action child is shown");
    }

    /** Checks that math rows stay intact even when the author allows white-space wrapping. 작성자가 공백 줄바꿈을 허용해도 수식 행이 나뉘지 않는지 확인한다. */
    public void testMathRowsDoNotWrap() {
        LayoutResult result = LayoutTestSupport.layout("<math id='formula' style='width:24px;font-size:20px;white-space:normal'>"
                + "<mn id='a'>123</mn><mo>+</mo><mn id='b'>456</mn></math>", 180);
        LayoutBox formula = LayoutTestSupport.box(result, "formula");
        LayoutBox first = LayoutTestSupport.box(result, "a");
        LayoutBox last = LayoutTestSupport.box(result, "b");
        Check.near(24, formula.getContentWidth(), 0.01, "the formula retains the specified content width");
        Check.near(first.getBaseline(), last.getBaseline(), 0.01, "the overwide formula stays on one baseline");
        Check.isTrue(last.getX() > formula.getX() + formula.getWidth(), "the additional tokens may overflow instead of wrapping");
    }
}
