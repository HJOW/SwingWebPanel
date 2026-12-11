package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;

/**
 * Layout of a MathML element that positions its operands outside ordinary row flow.
 * 일반 수식 행의 흐름과 다른 위치에 항을 배치하는 MathML 요소의 배치이다.
 */
abstract class MathLayout {

    /**
     * Checks a box for the given MathML element name. 상자가 주어진 MathML 요소인지 확인한다.
     * @param box a layout box / 배치 상자
     * @param name the local name / 로컬 이름
     * @return whether the box belongs to the named MathML element / 상자가 이름이 같은 MathML 요소에 속하면 true
     */
    static boolean isElement(LayoutBox box, String name) {
        if (!(box.node instanceof Element)) {
            return false;
        }
        Element e = (Element) box.node;
        return Namespaces.MATHML.equals(e.getNamespaceURI()) && name.equals(e.getLocalName());
    }

    /**
     * Checks whether a container lays its inline content out as a math row.
     * 컨테이너가 인라인 내용을 수식 행으로 배치하는지 확인한다.
     * @param box the container / 컨테이너
     * @return whether this is math flow or a math table cell / 수식 흐름 또는 수식 표 셀이면 true
     */
    static boolean isRow(LayoutBox box) {
        return Css.isMathDisplay(box.style.display()) || (box.type == LayoutBox.Type.TABLE_CELL && isElement(box, "mtd"));
    }

    /**
     * Matches a supported element and its in-flow operand count. 지원하는 요소와 정상 흐름의 항 개수를 확인한다.
     * @param box the built math box / 생성한 수식 상자
     * @return specialized layout, or null to use row flow / 수식 배치. 일반 흐름을 쓰면 null
     */
    static MathLayout of(LayoutBox box) {
        if (!(box.node instanceof Element) || !Css.isMathDisplay(box.style.display()) || box.items == null) {
            return null;
        }
        String name = ((Element) box.node).getLocalName();
        if ("mmultiscripts".equals(name)) {
            return MathScripts.multiple(box);
        }
        if ("msqrt".equals(name)) {
            LayoutBox row = new LayoutBox(LayoutBox.Type.ANONYMOUS_BLOCK, null, box.style);
            row.items = box.items;
            row.frame = box.frame;
            row.parentFrame = box.frame;
            row.decoration = box.decoration;
            return new MathRadical(row, null);
        }
        int count;
        // 필요한 항 개수는 요소마다 다르며 다른 요소의 배치는 수식 행에 맡긴다.
        boolean limits = "munder".equals(name) || "mover".equals(name) || "munderover".equals(name);
        if ("msubsup".equals(name) || "munderover".equals(name)) {
            count = 3;
        } else if (limits || "mfrac".equals(name) || "mroot".equals(name) || "msub".equals(name) || "msup".equals(name)) {
            count = 2;
        } else {
            return null;
        }
        LayoutBox[] operands = new LayoutBox[count];
        int index = 0;
        // 마크업 들여쓰기만 건너뛰고 유효한 항 이외의 내용은 일반 행에 남긴다.
        for (InlineItem item : box.items) {
            if (item.kind == InlineItem.Kind.TEXT && item.text.trim().length() == 0) {
                continue;
            }
            if (item.kind != InlineItem.Kind.ATOMIC || index == count) {
                return null;
            }
            operands[index++] = item.box;
        }
        if (index != count) {
            return null;
        }
        if ("mfrac".equals(name)) {
            return new MathFraction(operands[0], operands[1]);
        }
        if ("mroot".equals(name)) {
            return new MathRadical(operands[0], operands[1]);
        }
        LayoutBox subscript = "msup".equals(name) || "mover".equals(name) ? null : operands[1];
        LayoutBox superscript = count == 3 ? operands[2] : (subscript == null ? operands[1] : null);
        if (limits) {
            // 이동 가능한 한계를 가진 연산자는 compact 수식에서만 옆첨자 방식을 사용한다.
            MathOperatorSpacing operator = operands[0].mathOperator;
            if (operator == null || !operator.movableLimits() || !box.style.isKeyword(Prop.MATH_STYLE, "compact")) {
                return new MathLimits(operands[0], subscript, superscript);
            }
        }
        return new MathScripts(operands[0], subscript, superscript);
    }

    /**
     * Measures the intrinsic content width. 내용의 고유 너비를 구한다.
     * @param layouter the block layouter / 블록 배치기
     * @param box the enclosing math box / 바깥 수식 상자
     * @param max true for max-content, false for min-content / max-content는 true, min-content는 false
     * @return intrinsic content width / 내용의 고유 너비
     */
    abstract double intrinsic(BlockLayouter layouter, LayoutBox box, boolean max);

    /**
     * Positions the operands and sets the baseline of the enclosing box. 항을 배치하고 바깥 상자의 기준선을 설정한다.
     * @param layouter the block layouter / 블록 배치기
     * @param box the enclosing math box / 바깥 수식 상자
     * @param width the content width / 콘텐츠 너비
     * @param left the content inline origin / 콘텐츠 인라인 원점
     * @param top the content block origin / 콘텐츠 블록 원점
     * @return the height of the content / 콘텐츠 높이
     */
    abstract double layout(BlockLayouter layouter, LayoutBox box, double width, double left, double top);

    /**
     * Returns the local baseline, using the block end when it is absent.
     * 항의 자체 기준선을 반환하며 없으면 블록 끝을 사용한다.
     * @param operand the laid-out operand / 배치한 항
     * @return baseline offset in the operand / 항 안의 기준선 오프셋
     */
    static double baseline(LayoutBox operand) {
        return Double.isNaN(operand.baseline) ? operand.height : operand.baseline;
    }

    /**
     * Centers an operand's margin box and attaches it at the chosen block coordinate.
     * 항의 margin 상자를 가로 가운데에 놓고 지정한 블록 좌표에 붙인다.
     * @param box the enclosing math box / 바깥 수식 상자
     * @param operand the operand box / 항 상자
     * @param left the content inline origin / 콘텐츠 인라인 원점
     * @param width the content width / 콘텐츠 너비
     * @param y the operand's block coordinate / 항의 블록 좌표
     */
    static void center(LayoutBox box, LayoutBox operand, double left, double width, double y) {
        double marginWidth = operand.marginLeft + operand.width + operand.marginRight;
        operand.lx = left + (width - marginWidth) / 2 + operand.marginLeft;
        operand.ly = y;
        box.add(operand);
    }
}
