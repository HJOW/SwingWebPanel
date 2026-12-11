package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks MathML table alignment, spans and the anonymous math row in a cell.
 * MathML 표의 정렬과 병합 및 셀 안의 익명 수식 행을 확인한다.
 */
public final class MathTableLayoutTest {

    /** Checks merged columns and rows, and alignment of the matrix with the surrounding line. 열·행 병합과 주변 줄의 행렬 정렬을 확인한다. */
    public void testSpansAndAxis() {
        LayoutResult result = LayoutTestSupport.layout("<p style='font:24px monospace'><span id='text'>x</span><math displaystyle='true'>"
                + "<mtable id='matrix'><mtr><mtd id='col' columnspan='2'><mn>1111</mn></mtd><mtd id='row' rowspan='2'><mn>2</mn></mtd></mtr>"
                + "<mtr id='second'><mtd id='a'><mn>3</mn></mtd><mtd id='b'><mn>4</mn></mtd></mtr></mtable></math></p>", 300);
        LayoutBox table = LayoutTestSupport.box(result, "matrix");
        LayoutBox col = LayoutTestSupport.box(result, "col");
        LayoutBox row = LayoutTestSupport.box(result, "row");
        LayoutBox a = LayoutTestSupport.box(result, "a");
        LayoutBox b = LayoutTestSupport.box(result, "b");
        LayoutBox second = LayoutTestSupport.box(result, "second");
        Check.equal(2, col.getColumnSpan(), "columnspan is recognized");
        Check.equal(2, row.getRowSpan(), "rowspan is recognized");
        Check.near(a.getX(), col.getX(), 0.01, "the spanning cell starts in the first column");
        Check.isTrue(col.getX() + col.getWidth() >= b.getX() + b.getWidth() - 0.01, "the spanning cell covers both columns below");
        Check.isTrue(row.getY() + row.getHeight() >= second.getY() + second.getHeight() - 0.01, "the spanning row cell covers the following row");
        Check.equal("compact", table.getStyle().keyword(Prop.MATH_STYLE), "the table sets compact style");
        double axis = FontResolver.resolve(table.getStyle(), "x").createGlyphVector(FontResolver.FRC, "x").getVisualBounds().getHeight() / 2;
        Check.near(table.getY() + table.getHeight() / 2 + axis, table.getBaseline(), 0.01, "the table center lies on the math axis");
        Check.near(LayoutTestSupport.box(result, "text").getBaseline(), table.getBaseline(), 0.01, "the matrix shares the surrounding baseline");
    }

    /** Checks operator spacing and stretching inside a matrix cell. 행렬 셀 안의 연산자 간격과 늘이기를 확인한다. */
    public void testCellUsesMathRow() {
        LayoutResult result = LayoutTestSupport.layout("<math style='font-size:18px'><mtable><mtr><mtd>"
                + "<mo id='open'>(</mo><mfrac id='frac'><mn id='num'>1</mn><mn>2</mn></mfrac>"
                + "<mo id='close'>)</mo><mo id='plus'>+</mo><mn>3</mn></mtd></mtr></mtable></math>", 235);
        LayoutBox open = LayoutTestSupport.box(result, "open");
        LayoutBox close = LayoutTestSupport.box(result, "close");
        LayoutBox plus = LayoutTestSupport.box(result, "plus");
        LayoutBox frac = LayoutTestSupport.box(result, "frac");
        Check.isTrue(open.getHeight() >= frac.getHeight(), "cell delimiters stretch around the fraction");
        Check.near(open.getHeight(), close.getHeight(), 0.01, "the delimiters span the same cell content");
        Check.near(4, plus.getMarginLeft(), 0.01, "the cell applies its infix spacing");
        Check.near(18 * 0.71, LayoutTestSupport.box(result, "num").getStyle().fontSizePx(), 0.01, "the fraction inherits compact matrix style");
    }
}
