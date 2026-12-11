package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Regression cases for matching ruby bases and annotations in the normal HTML layout path.
 * 일반 HTML 배치 경로에서 루비 기반과 주석의 대응을 확인하는 회귀 시험이다.
 */
public final class RubyLayoutTest {

    /** Checks interleaved implicit bases, a grouped base, and fallback punctuation. 교대로 나오는 암시적 기반, 묶음 기반, 대체 괄호를 확인한다. */
    public void testImplicitAndGroupedBases() {
        LayoutResult result = LayoutTestSupport.layout("<p id='p'>x<ruby id='r'>日<rp id='fallback'>(</rp><rt id='a'>に</rt>"
                + "本<rt id='b'>ほん</rt></ruby><ruby id='group'>今日<rt id='c'>きょう</rt></ruby>y</p>", 400);
        Document document = result.getRoot().getNode().getOwnerDocument();
        Element ruby = document.getElementById("r");
        Node first = ruby.getFirstChild();
        Node second = document.getElementById("a").getNextSibling();
        LayoutBox base1 = result.getBoxes(first).get(0);
        LayoutBox base2 = result.getBoxes(second).get(0);
        LayoutBox group = result.getBoxes(document.getElementById("group").getFirstChild()).get(0);
        paired(base1, LayoutTestSupport.box(result, "a"));
        paired(base2, LayoutTestSupport.box(result, "b"));
        paired(group.getParent().getParent(), LayoutTestSupport.box(result, "c"));
        Check.isTrue(base2.getX() > base1.getX(), "second base follows the first ruby column");
        Check.near(base1.getBaseline(), base2.getBaseline(), 0.01, "both bases share the line baseline");
        Check.near(result.getBoxes(document.getElementById("p").getFirstChild()).get(0).getBaseline(), group.getBaseline(), 0.01,
                "base and surrounding text share the line baseline");
        Check.same(first, base1.getNode(), "base fragment uses the original DOM node");
        Node groupSource = document.getElementById("group").getFirstChild();
        Check.near(2, result.getBoxes(groupSource).get(result.getBoxes(groupSource).size() - 1).getSourceEnd(), 0,
                "the full group retains its source offsets");
        Check.isTrue(result.getBoxes(document.getElementById("fallback")).isEmpty(), "rp fallback is absent from layout");
    }

    /** Checks explicit bases, successive annotation levels, and an anonymous annotation that spans a row. 명시적 기반, 연속 주석 수준, 여러 열을 덮는 익명 주석을 확인한다. */
    public void testExplicitLevelsAndSpan() {
        LayoutResult result = LayoutTestSupport.layout("<ruby><rbc><rb id='b1'>AB</rb><rb id='b2'>CD</rb></rbc>\n"
                + "<rt id='a1'>one</rt><rt id='a2'>two</rt>\n"
                + "<rtc><rt id='c1'>1</rt><rt id='c2'>2</rt></rtc><rtc id='span'>all bases</rtc></ruby>", 400);
        LayoutBox base1 = LayoutTestSupport.box(result, "b1");
        LayoutBox base2 = LayoutTestSupport.box(result, "b2");
        LayoutBox anno1 = LayoutTestSupport.box(result, "a1");
        LayoutBox anno2 = LayoutTestSupport.box(result, "a2");
        LayoutBox next1 = LayoutTestSupport.box(result, "c1");
        LayoutBox next2 = LayoutTestSupport.box(result, "c2");
        paired(base1, anno1);
        paired(base2, anno2);
        paired(anno1, next1);
        paired(anno2, next2);
        Document document = result.getRoot().getNode().getOwnerDocument();
        LayoutBox span = result.getBoxes(document.getElementById("span").getFirstChild()).get(0);
        LayoutBox spanBox = span.getParent().getParent();
        Check.same(base1.getParent(), base2.getParent(), "the spanning annotation keeps both columns in a single group");
        Check.near(center(base1.getParent()), center(spanBox), 0.1, "anonymous annotation spans both explicit bases");
        Check.isTrue(span.getY() < next1.getY(), "the third annotation level is above the second level");
    }

    /** Checks that missing content and explicit empty units do not shift later matches. 없는 내용과 명시적 빈 단위가 뒤의 대응을 밀지 않는지 확인한다. */
    public void testEmptyAndUnpairedUnits() {
        LayoutResult result = LayoutTestSupport.layout("<ruby><rt id='only'>lead</rt><rb id='empty'></rb><rb id='base'>B</rb>"
                + "<rt id='empty-annotation'>E</rt><rt id='second'>S</rt><rt id='excess'>more</rt></ruby>"
                + "<ruby><rb id='after'>C</rb><rt></rt><rb id='bare'>D</rb></ruby>", 400);
        LayoutBox lead = LayoutTestSupport.box(result, "only");
        LayoutBox empty = LayoutTestSupport.box(result, "empty");
        LayoutBox emptyAnnotation = LayoutTestSupport.box(result, "empty-annotation");
        LayoutBox base = LayoutTestSupport.box(result, "base");
        LayoutBox second = LayoutTestSupport.box(result, "second");
        LayoutBox excess = LayoutTestSupport.box(result, "excess");
        paired(empty, emptyAnnotation);
        paired(base, second);
        Check.isTrue(center(lead) < center(emptyAnnotation), "a leading annotation has a separate anonymous base");
        Check.isTrue(center(second) < center(excess), "an excess annotation has a separate anonymous base");
        Check.isTrue(LayoutTestSupport.box(result, "bare").getX() > LayoutTestSupport.box(result, "after").getX(), "bases survive empty or missing annotations");
    }

    /**
     * Verifies a centered annotation above its paired content. 대응하는 내용 위의 중앙에 주석이 있는지 확인한다.
     * @param base the base or next lower annotation / 기반 또는 바로 아래의 주석
     * @param annotation the annotation box / 주석 상자
     */
    private static void paired(LayoutBox base, LayoutBox annotation) {
        Check.near(center(base), center(annotation), 0.1, "corresponding units share the center of the column");
        Check.isTrue(annotation.getY() < base.getY(), "annotation is above its paired unit");
    }

    /**
     * Returns the horizontal center of a layout box. 상자의 가로 중심을 반환한다.
     * @param box the layout box / 배치 상자
     * @return x of the center / 중심의 x 좌표
     */
    private static double center(LayoutBox box) {
        return box.getX() + box.getWidth() / 2;
    }
}
