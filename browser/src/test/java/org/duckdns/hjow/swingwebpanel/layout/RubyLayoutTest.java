package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.image.BufferedImage;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.render.RenderTestSupport;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;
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
        LayoutResult result = LayoutTestSupport.layout("<ruby style='ruby-position:over'><rbc><rb id='b1'>AB</rb><rb id='b2'>CD</rb></rbc>\n"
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

    /** Checks the initial and combined alternate values and an explicitly positioned annotation container. 기본 및 조합 alternate 값과 명시적으로 위치를 정한 주석 컨테이너를 확인한다. */
    public void testPositionAndAlternateLevels() {
        LayoutResult result = LayoutTestSupport.layout("<p id='line'>x<ruby style='font-size:16px; ruby-position:alternate under'>"
                + "<rb id='base'>B</rb><rt id='under'>U</rt>"
                + "<rtc><rt id='over'>O</rt></rtc>"
                + "<rtc style='ruby-position:over'><rt id='outer'>A</rt></rtc></ruby>"
                + "<ruby><rb id='default-base'>N</rb><rt id='default-over'>O</rt><rtc><rt id='default-under'>U</rt></rtc></ruby></p>", 400);
        LayoutBox base = LayoutTestSupport.box(result, "base");
        LayoutBox over = LayoutTestSupport.box(result, "over");
        LayoutBox under = LayoutTestSupport.box(result, "under");
        LayoutBox outer = LayoutTestSupport.box(result, "outer");
        paired(base, over);
        paired(over, outer);
        paired(under, base);
        Check.isTrue(RubyLayout.hasKeyword(under.getStyle().get(Prop.RUBY_POSITION), "alternate"), "alternate survives the cascade");
        Check.isTrue(RubyLayout.hasKeyword(under.getStyle().get(Prop.RUBY_POSITION), "under"), "under survives the cascade");
        Node preceding = result.getRoot().getNode().getOwnerDocument().getElementById("line").getFirstChild();
        Check.near(result.getBoxes(preceding).get(0).getBaseline(), base.getBaseline(), 0.01, "reading on either side preserves the surrounding baseline");
        LayoutBox defaultBase = LayoutTestSupport.box(result, "default-base");
        paired(defaultBase, LayoutTestSupport.box(result, "default-over"));
        paired(LayoutTestSupport.box(result, "default-under"), defaultBase);
    }

    /** Checks line-over and line-under and the painted annotation in both vertical flows. 두 세로 쓰기 모드에서 줄 위·아래와 실제 그린 주석을 확인한다. */
    public void testVerticalPositionAndPaint() {
        // 세로 줄이 쌓이는 방향과 관계없이 주석은 글줄의 오른쪽과 왼쪽에 놓인다.
        for (String mode : new String[] {"vertical-rl", "vertical-lr"}) {
            RenderedPage page = RenderTestSupport.page("<div style='writing-mode:" + mode + ";width:150px;height:130px;font-size:24px'>"
                    + "<ruby><rb id='base'>B</rb><rtc style='ruby-position:over'><rt id='over' style='background:#ff0000;color:transparent'>UP</rt></rtc>"
                    + "<rtc style='ruby-position:under'><rt id='under' style='background:#0000ff;color:transparent'>DN</rt></rtc></ruby></div>",
                    200, 150, null);
            LayoutBox base = RenderTestSupport.box(page, "base");
            LayoutBox over = RenderTestSupport.box(page, "over");
            LayoutBox under = RenderTestSupport.box(page, "under");
            Check.isTrue(center(over) > center(base), "line-over is physically right in " + mode);
            Check.isTrue(center(under) < center(base), "line-under is physically left in " + mode);
            Check.near(base.getY() + base.getHeight() / 2, over.getY() + over.getHeight() / 2, 0.01, "vertical inline centers match");
            BufferedImage image = RenderTestSupport.paint(page, 200, 150);
            Check.equal(0xff0000, RenderTestSupport.rgb(image, (int) center(over), (int) (over.getY() + over.getHeight() / 2)), "red over annotation is painted");
            Check.equal(0x0000ff, RenderTestSupport.rgb(image, (int) center(under), (int) (under.getY() + under.getHeight() / 2)), "blue under annotation is painted");
        }
    }

    /** Checks the inter-character keyword and its over fallback in vertical writing. 세로쓰기에서 inter-character 계산값과 over 대체 배치를 확인한다. */
    public void testInterCharacterFallsBackToOverInVerticalRuby() {
        checkInterCharacterFallback("vertical-rl");
        checkInterCharacterFallback("vertical-lr");
    }

    /** Checks right-side vertical annotation text and its paint in horizontal ruby. 가로 루비 오른쪽의 세로 주석 원문과 실제 그리기를 확인한다. */
    public void testHorizontalInterCharacterAnnotation() {
        RenderedPage page = RenderTestSupport.page("<div style='font-size:20px'><ruby style='ruby-position:inter-character'>"
                + "<rb id='base'>字</rb><rt id='side' style='background:#ff0000;color:transparent'>ㄅㄆㄇ</rt></ruby></div>", 200, 150, null);
        LayoutBox base = RenderTestSupport.box(page, "base");
        LayoutBox side = RenderTestSupport.box(page, "side");
        Check.near(base.getX() + base.getWidth(), side.getX(), 0.01, "the side annotation starts at the base's right edge");
        Check.near(base.getY() + base.getHeight() / 2, side.getY() + side.getHeight() / 2, 0.01, "the vertical annotation and base share their center");
        Check.isTrue(side.getHeight() > 2 * side.getWidth(), "the upright annotation uses a vertical line");
        LayoutBox line = side.getChildren().get(0);
        LayoutBox text = line.getChildren().get(0);
        Check.equal(LayoutBox.GLYPHS_UPRIGHT, text.getGlyphMode(), "the bopomofo glyphs remain upright");
        Check.equal(3, text.getSourceEnd(), "the three glyphs retain their source range");
        BufferedImage image = RenderTestSupport.paint(page, 200, 150);
        Check.equal(0xff0000, RenderTestSupport.rgb(image, (int) center(side), (int) (side.getY() + side.getHeight() / 2)), "the right-side annotation is painted");
    }

    /** Checks that a short automatic annotation grows to the base height with start alignment. 짧은 자동 높이 주석이 기반 높이까지 늘어나고 위에서 정렬되는지 확인한다. */
    public void testInterCharacterHeightAndStart() {
        LayoutResult result = LayoutTestSupport.layout("<ruby style='ruby-position:inter-character'>"
                + "<rb id='base' style='font-size:42px'>字</rb><rt id='side' style='font-size:10px;ruby-align:start'>ㄅ</rt></ruby>", 250);
        LayoutBox base = LayoutTestSupport.box(result, "base");
        LayoutBox side = LayoutTestSupport.box(result, "side");
        LayoutBox glyph = result.getBoxes(side.getNode().getFirstChild()).get(0);
        Check.near(base.getHeight(), side.getHeight(), 0.01, "the short automatic annotation matches the base height");
        Check.near(base.getY(), side.getY(), 0.01, "start aligns the annotation at the base's top edge");
        Check.near(side.getY(), glyph.getY(), 0.01, "the glyph starts at the top of the expanded annotation");
    }

    /** Checks side annotation order, inter-base space and the choice of the preceding interlinear level. 옆 주석 순서와 기반 사이 공백, 직전 줄 위아래 수준 선택을 확인한다. */
    public void testSideLevelsRespectOtherRubyLevels() {
        LayoutResult result = LayoutTestSupport.layout("<ruby style='font-size:24px'><rbc><rb id='first'>甲</rb> <rb id='last'>乙</rb></rbc>"
                + "<rtc style='ruby-position:over'><rt id='over'>above</rt><rt>above2</rt></rtc>"
                + "<rtc style='ruby-position:inter-character;ruby-merge:merge'><rt id='side1'>ㄅ</rt><rt id='same'>乙</rt></rtc>"
                + "<rtc style='ruby-position:inter-character'><rt id='side2'>ㄆ</rt><rt>ㄇ</rt></rtc>"
                + "<rtc style='ruby-position:alternate'><rt id='alternate'>below</rt><rt>below2</rt></rtc></ruby>", 350);
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox side1 = LayoutTestSupport.box(result, "side1");
        LayoutBox side2 = LayoutTestSupport.box(result, "side2");
        LayoutBox gap = result.getBoxes(first.getNode().getNextSibling()).get(0);
        Check.near(first.getX() + first.getWidth(), side1.getX(), 0.01, "the first side level follows its base");
        Check.near(side1.getX() + side1.getWidth(), side2.getX(), 0.01, "side levels are adjacent in source order");
        Check.near(side2.getX() + side2.getWidth(), gap.getX(), 0.01, "side annotations come before the inter-base gap");
        Check.isTrue(LayoutTestSupport.box(result, "over").getY() < first.getY(), "the first interlinear reading is over");
        Check.isTrue(LayoutTestSupport.box(result, "alternate").getY() > first.getY(), "alternate follows the prior interlinear level");
        Document doc = result.getRoot().getNode().getOwnerDocument();
        Check.isTrue(result.getBoxes(doc.getElementById("same")).isEmpty(), "merge does not disable hiding on a side level");
    }

    /** Verifies a spanning side reading after the last base and its source range on a narrow line. 좁은 줄에서 걸친 옆 주석이 마지막 기반 뒤에 놓이고 원본 범위를 유지하는지 검증한다. */
    public void testSpanningSideAnnotation() {
        LayoutResult result = LayoutTestSupport.layout("<div style='width:25px;font-size:20px'><ruby>"
                + "<rbc><rb id='first'>甲</rb><rb id='last'>乙</rb></rbc><rtc id='level' style='ruby-position:inter-character'>ㄅㄆ</rtc>"
                + "</ruby></div>", 250);
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox last = LayoutTestSupport.box(result, "last");
        Node source = result.getRoot().getNode().getOwnerDocument().getElementById("level").getFirstChild();
        LayoutBox glyphs = result.getBoxes(source).get(0);
        Check.same(first.getParent(), last.getParent(), "a spanning annotation keeps both bases in one group");
        Check.near(last.getX() + last.getWidth(), glyphs.getParent().getParent().getX(), 0.01,
                "the spanning side box follows the rightmost base");
        Check.equal(2, glyphs.getSourceEnd(), "the spanning annotation retains both characters");
    }

    /** Checks segment and column order in paragraphs of both directions. 두 방향의 문단에서 세그먼트와 열 순서를 확인한다. */
    public void testRubyDirectionalSegments() {
        checkDirectionalSegments("ltr", "rtl", "ltr", new String[] {"c", "d", "b", "a"});
        checkDirectionalSegments("rtl", "ltr", "rtl", new String[] {"a", "b", "d", "c"});
    }

    /** Checks physical side placement and spanning extents inside a right-to-left group. 오른쪽에서 왼쪽인 묶음 안에서 옆 주석과 걸침 범위를 확인한다. */
    public void testRtlRubySpanningAndSide() {
        LayoutResult result = LayoutTestSupport.layout("<ruby style='direction:rtl;font-size:24px'>"
                + "<rbc><rb id='first'>甲</rb><rb id='last'>乙</rb></rbc>"
                + "<rtc id='wide' style='ruby-position:over'>entire span</rtc>"
                + "<rtc id='side' style='ruby-position:inter-character'>ㄅㄆ</rtc></ruby>", 350);
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox last = LayoutTestSupport.box(result, "last");
        Document doc = result.getRoot().getNode().getOwnerDocument();
        LayoutBox wide = result.getBoxes(doc.getElementById("wide").getFirstChild()).get(0).getParent().getParent();
        LayoutBox side = result.getBoxes(doc.getElementById("side").getFirstChild()).get(0).getParent().getParent();
        Check.isTrue(first.getX() > last.getX(), "the first logical base is at the right of the group");
        Check.same(first.getParent(), last.getParent(), "the spanning annotation keeps the bases together");
        Check.near(first.getX() + first.getWidth(), side.getX(), 0.01, "the side reading remains physically to the right");
        Check.near(last.getX(), wide.getX(), 0.01, "the upper span starts at the leftmost base");
        Check.near(side.getX(), wide.getX() + wide.getWidth(), 0.01, "the upper span excludes the outer side reading");
    }

    /** Checks that each merged annotation level orders independently of its bases. 각 병합 주석 수준이 기반과 독립적으로 정렬되는지 확인한다. */
    public void testMergedRubyLevelDirection() {
        LayoutResult result = LayoutTestSupport.layout("<ruby style='font-size:24px;direction:rtl;ruby-merge:merge'>"
                + "<rbc><rb id='first'>甲</rb><rb id='last'>乙</rb></rbc>"
                + "<rtc style='ruby-position:over;direction:ltr'><rt id='over1'>a</rt><rt id='over2'>b</rt></rtc>"
                + "<rtc style='ruby-position:under;direction:rtl'><rt id='under1'>c</rt><rt id='under2'>d</rt></rtc></ruby>", 350);
        Check.isTrue(LayoutTestSupport.box(result, "first").getX() > LayoutTestSupport.box(result, "last").getX(), "base level uses rtl");
        Check.isTrue(LayoutTestSupport.box(result, "over1").getX() < LayoutTestSupport.box(result, "over2").getX(), "the merged upper level uses ltr");
        Check.isTrue(LayoutTestSupport.box(result, "under1").getX() > LayoutTestSupport.box(result, "under2").getX(), "the merged lower level uses rtl");
    }

    /** Checks directional overrides only inside a paired base or annotation box. 방향 재정의가 대응 기반과 주석 상자 내부에 각각 적용되는지 검증한다. */
    public void testOverrideInsideRubyUnits() {
        LayoutResult result = LayoutTestSupport.layout("<ruby><rb style='direction:ltr;unicode-bidi:bidi-override'>"
                + "<span id='a'>א</span><span id='b'>ב</span></rb>"
                + "<rt style='direction:rtl;unicode-bidi:bidi-override'><span id='c'>ab</span><span id='d'>cd</span></rt></ruby>", 250);
        LayoutBox a = LayoutTestSupport.box(result, "a");
        LayoutBox b = LayoutTestSupport.box(result, "b");
        LayoutBox c = LayoutTestSupport.box(result, "c");
        LayoutBox d = LayoutTestSupport.box(result, "d");
        Check.isTrue(a.getX() < b.getX(), "the base forces its Hebrew spans to flow left to right");
        Check.isTrue(c.getX() > d.getX(), "the annotation forces its Latin spans to flow right to left");
        LayoutBox hebrew = result.getBoxes(b.getNode().getFirstChild()).get(0);
        LayoutBox latin = result.getBoxes(d.getNode().getFirstChild()).get(0);
        Check.equal(0, hebrew.getBidiLevel() & 1, "the base glyph level follows the override");
        Check.equal(1, latin.getBidiLevel() & 1, "the annotation glyph level follows the override");
        Check.equal(2, latin.getSourceEnd(), "reordering does not change the original text range");
    }

    /** Verifies character distribution in both physical axes of an RTL ruby annotation. RTL 루비 주석에서 두 물리 축의 문자 간격 배분을 검증한다. */
    public void testRtlRubyCharacterDistribution() {
        checkRtlRubyCharacterDistribution(false);
        checkRtlRubyCharacterDistribution(true);
    }

    /**
     * Checks that the last logical character appears first and adjacent to the physical start edge.
     * 마지막 논리 문자가 물리 시작 가장자리에 먼저 놓이는지 확인한다.
     * @param vertical whether to lay out the line vertically / 줄을 세로로 놓을지 여부
     */
    private static void checkRtlRubyCharacterDistribution(boolean vertical) {
        String flow = vertical ? "writing-mode:vertical-lr;width:100px;height:250px" : "width:250px";
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace;" + flow + "'>"
                + "<ruby style='ruby-align:space-between'><rb>wide base</rb>"
                + "<rt id='reading' style='direction:rtl;unicode-bidi:bidi-override;text-justify:inter-character'>AB</rt></ruby></div>", 300);
        LayoutBox reading = LayoutTestSupport.box(result, "reading");
        List<LayoutBox> text = result.getBoxes(reading.getNode().getFirstChild());
        Check.equal(2, text.size(), "RTL character distribution separates the glyphs");
        LayoutBox visualFirst = text.get(0);
        LayoutBox visualLast = text.get(1);
        Check.equal("B", visualFirst.getText(), "the second logical character is visually first");
        Check.equal(1, visualFirst.getSourceStart(), "the visual first character retains offset one");
        Check.near(vertical ? reading.getY() : reading.getX(), vertical ? visualFirst.getY() : visualFirst.getX(), 0.01,
                "the first glyph starts against the annotation edge");
        Check.near(vertical ? reading.getY() + reading.getHeight() : reading.getX() + reading.getWidth(),
                vertical ? visualLast.getY() + visualLast.getHeight() : visualLast.getX() + visualLast.getWidth(), 0.01,
                "the last glyph ends against the opposite edge");
    }

    /** Checks space-around for an annotation with Hebrew and Latin words. 히브리어와 라틴어가 섞인 주석의 space-around 간격을 확인한다. */
    public void testMixedRubyWordDistribution() {
        LayoutResult result = LayoutTestSupport.layout("<ruby style='font:20px monospace;ruby-align:space-around'>"
                + "<rb>considerably wide base</rb><rt id='row' style='direction:rtl;text-justify:inter-word'>"
                + "<span id='latin'>ab</span> <span id='hebrew'>אב</span></rt></ruby>", 450);
        LayoutBox row = LayoutTestSupport.box(result, "row");
        LayoutBox hebrew = LayoutTestSupport.box(result, "hebrew");
        LayoutBox latin = LayoutTestSupport.box(result, "latin");
        double start = hebrew.getX() - row.getX();
        double end = row.getX() + row.getWidth() - latin.getX() - latin.getWidth();
        Check.isTrue(start > 10 && end > 10, "the mixed run has extra space at both edges");
        Check.near(start, end, 0.01, "the visual edge insets are equal");
        Check.isTrue(latin.getX() - hebrew.getX() - hebrew.getWidth() > start * 2, "the visual inner gap includes the source space");
        Check.equal(2, result.getBoxes(hebrew.getNode().getFirstChild()).get(0).getSourceEnd(), "the Hebrew word keeps its source range");
    }

    /** Checks anonymous ruby generation around CSS-defined internal roles in normal inline flow. 일반 인라인 흐름의 CSS 내부 역할을 익명 루비로 묶는지 확인한다. */
    public void testAnonymousRubyContainer() {
        checkAnonymousRuby(false);
        checkAnonymousRuby(true);
    }

    /** Checks block and floated principal boxes around paired ruby. 블록과 float 주 상자 안에서 루비 대응을 확인한다. */
    public void testNonInlineRubyPrincipalBox() {
        LayoutResult result = LayoutTestSupport.layout("<div id='parent'>before<div id='block' "
                + "style='display:ruby block;width:100px;padding:8px;border:2px solid black'>甲<rt id='reading'>abc</rt></div>after</div>"
                + "<ruby id='float' style='float:left'>乙<rt id='floating-reading'>def</rt></ruby>"
                + "<ruby id='absolute' style='position:absolute;left:140px;top:22px'>丙<rt id='positioned-reading'>ghi</rt></ruby>"
                + "<div style='display:grid'><span style='display:contents'><ruby id='item'>丁<rt id='item-reading'>jkl</rt>"
                + "</ruby></span></div>", 260);
        LayoutBox block = LayoutTestSupport.box(result, "block");
        LayoutBox reading = LayoutTestSupport.box(result, "reading");
        LayoutBox base = result.getBoxes(block.getNode().getFirstChild()).get(0);
        Node parent = block.getNode().getParentNode();
        LayoutBox before = result.getBoxes(parent.getFirstChild()).get(0);
        LayoutBox after = result.getBoxes(parent.getLastChild()).get(0);
        Check.equal(LayoutBox.Type.BLOCK, block.getType(), "the principal box participates as a block");
        Check.near(120, block.getWidth(), 0.01, "principal width includes its own padding and border");
        Check.isTrue(before.getY() < block.getY() && after.getY() >= block.getY() + block.getHeight(),
                "ordinary text before and after the block has its own lines");
        Check.isTrue(base.getX() >= block.getX() + 10 && reading.getY() < base.getY(),
                "implicit base and reading stay paired inside the padded content area");
        LayoutBox floated = LayoutTestSupport.box(result, "float");
        LayoutBox floatingBase = result.getBoxes(floated.getNode().getFirstChild()).get(0);
        Check.equal(LayoutBox.FLOAT_LEFT, floated.getFloatSide(), "a ruby creates a floating principal box");
        Check.isTrue(LayoutTestSupport.box(result, "floating-reading").getY() < floatingBase.getY(),
                "the float still contains an annotation above its base");
        LayoutBox absolute = LayoutTestSupport.box(result, "absolute");
        Check.isTrue(absolute.isAbsolutelyPositioned(), "the positioned principal box stays out of flow");
        Check.near(140, absolute.getX(), 0.01, "the position applies to the principal box");
        Check.isTrue(LayoutTestSupport.box(result, "positioned-reading").getY() < result.getBoxes(absolute.getNode().getFirstChild()).get(0).getY(),
                "the positioned ruby still pairs its base and reading");
        LayoutBox item = LayoutTestSupport.box(result, "item");
        Check.isTrue(LayoutTestSupport.box(result, "item-reading").getY() < result.getBoxes(item.getNode().getFirstChild()).get(0).getY(),
                "a grid item still pairs its base and reading");
    }

    /** Checks painted decoration colors and continuity within each ruby level. 루비 수준마다 장식선의 색과 연속성을 확인한다. */
    public void testRubyLevelTextDecoration() {
        checkRubyLevelDecoration(false);
        checkRubyLevelDecoration(true);
    }

    /** Checks that an inter-character level paints its own vertical decoration on each annotation. 글자 옆 수준의 세로 장식이 각각의 주석에 그려지는지 확인한다. */
    public void testSideRubyLevelDecoration() {
        RenderedPage page = RenderTestSupport.page("<div style='font:24px monospace'><ruby>"
                + "<rb id='base' style='color:transparent'>A</rb><rb style='color:transparent'>B</rb>"
                + "<rtc style='ruby-position:inter-character;text-decoration:overline solid blue 2px'>"
                + "<rt id='first' style='color:transparent'>read</rt><rt id='second' style='color:transparent'>side</rt>"
                + "</rtc></ruby></div>", 240, 120, null);
        LayoutBox base = RenderTestSupport.box(page, "base");
        LayoutBox first = RenderTestSupport.box(page, "first");
        LayoutBox second = RenderTestSupport.box(page, "second");
        BufferedImage ink = RenderTestSupport.paint(page, 240, 120);
        int firstLine = rubyInk(ink, first, (int) (first.getY() + first.getHeight() / 2), 0x0000ff, true);
        int secondLine = rubyInk(ink, second, (int) (second.getY() + second.getHeight() / 2), 0x0000ff, true);
        Check.isTrue(firstLine >= base.getX() + base.getWidth(), "the first vertical line is alongside the first base");
        Check.isTrue(secondLine > firstLine, "the next annotation has its own vertical line");
        Check.equal(-1, rubyInk(ink, base, (int) center(base), 0x0000ff, false), "side annotation decoration stays outside its base");
    }

    /** Checks that propagated decorations cover column alignment space and local decorations cover only content. 상위 장식은 정렬 여유까지 덮고 직접 지정한 장식은 콘텐츠에만 그리는지 확인한다. */
    public void testRubyAncestorDecorationCoversBaseLevel() {
        RenderedPage page = RenderTestSupport.page("<div style='font:24px monospace'>"
                + "<span style='text-decoration:underline solid red 2px'><ruby>"
                + "<rb id='base' style='color:transparent'>A</rb><rt id='reading' style='color:transparent'>a wide annotation</rt>"
                + "</ruby></span><br><ruby><rb id='local' style='color:transparent;text-decoration:underline solid blue 2px'>B</rb>"
                + "<rt style='color:transparent'>a wide annotation</rt></ruby></div>", 240, 120, null);
        LayoutBox base = RenderTestSupport.box(page, "base");
        LayoutBox reading = RenderTestSupport.box(page, "reading");
        LayoutBox local = RenderTestSupport.box(page, "local");
        LayoutBox localText = page.getLayout().getBoxes(local.getNode().getFirstChild()).get(0);
        BufferedImage ink = RenderTestSupport.paint(page, 240, 120);
        int expanded = (int) Math.ceil(base.getX()) + 3;
        int localEdge = (int) Math.ceil(local.getX()) + 3;
        int baseLine = rubyInk(ink, base, expanded, 0xff0000, false);
        int localLine = rubyInk(ink, local, (int) center(localText), 0x0000ff, false);
        Check.isTrue(baseLine >= 0, "the ancestor underlines the extra column width");
        Check.isTrue(localLine >= 0, "the base underlines its own glyph content");
        Check.equal(0xffffff, RenderTestSupport.rgb(ink, localEdge, localLine), "the local underline stops before alignment space");
        Check.equal(-1, rubyInk(ink, reading, expanded, 0xff0000, false), "the ancestor's decoration does not transfer to the annotation");
    }

    /**
     * Checks the decoration geometry in horizontal or vertical writing.
     * 가로 또는 세로쓰기에서 장식선의 배치 좌표를 확인한다.
     * @param vertical whether to use vertical writing / 세로쓰기 사용 여부
     */
    private static void checkRubyLevelDecoration(boolean vertical) {
        String mode = vertical ? ";writing-mode:vertical-rl;height:220px" : "";
        RenderedPage page = RenderTestSupport.page("<div style='font:24px monospace" + mode + "'><ruby>"
                + "<rbc style='text-decoration:underline solid red 2px'><rb id='base' style='color:transparent'>A</rb>"
                + " <rb style='color:transparent'>B</rb></rbc>"
                + "<rtc style='text-decoration:overline solid blue 2px'><rt id='reading' style='color:transparent'>first</rt>"
                + " <rt style='color:transparent'>second</rt></rtc></ruby></div>", 240, 240, null);
        LayoutBox base = RenderTestSupport.box(page, "base");
        LayoutBox reading = RenderTestSupport.box(page, "reading");
        BufferedImage ink = RenderTestSupport.paint(page, 240, 240);
        int baseMiddle = (int) (vertical ? base.getY() + base.getHeight() / 2 : center(base));
        int gap = (int) Math.ceil(vertical ? base.getY() + base.getHeight() : base.getX() + base.getWidth()) + 1;
        int readingMiddle = (int) (vertical ? reading.getY() + reading.getHeight() / 2 : center(reading));
        int baseLine = rubyInk(ink, base, baseMiddle, 0xff0000, vertical);
        Check.isTrue(baseLine >= 0, "the base level's underline is painted");
        Check.equal(0xff0000, RenderTestSupport.rgb(ink, vertical ? baseLine : gap, vertical ? gap : baseLine),
                "the level's underline continues between its bases");
        Check.isTrue(rubyInk(ink, reading, readingMiddle, 0x0000ff, vertical) >= 0, "the annotation level's blue overline is painted");
        Check.equal(-1, rubyInk(ink, reading, readingMiddle, 0xff0000, vertical), "the base level's underline is never drawn over the annotations");
    }

    /**
     * Looks for an opaque decoration color within the block-axis extent of a ruby unit.
     * 루비 단위의 블록 축 범위에서 불투명한 장식선 색을 찾는다.
     * @param ink rendered page pixels / 렌더링한 페이지 픽셀
     * @param box base or annotation box / 기반 또는 주석 상자
     * @param inline the inline-axis pixel coordinate / 줄 축의 픽셀 위치
     * @param color the expected RGB color / 예상 RGB 색
     * @param vertical whether the line is vertical / 세로 줄인지 여부
     * @return the block-axis coordinate of the color, or -1 / 찾은 색의 블록 축 위치. 없으면 -1
     */
    private static int rubyInk(BufferedImage ink, LayoutBox box, int inline, int color, boolean vertical) {
        double start = vertical ? box.getX() : box.getY();
        double end = start + (vertical ? box.getWidth() : box.getHeight());
        // 글꼴 위치 반올림의 영향을 피하도록 상자 위아래 안쪽의 픽셀을 훑는다.
        for (int block = (int) Math.floor(start); block < (int) Math.ceil(end); block++) {
            if (RenderTestSupport.rgb(ink, vertical ? block : inline, vertical ? inline : block) == color) {
                return block;
            }
        }
        return -1;
    }

    /** Checks vertical alignment on a ruby container and on its independently aligned levels. 바깥 루비와 각 수준의 세로 기준선 정렬을 확인한다. */
    public void testRubyBaselineRelativeAlignment() {
        LayoutResult result = LayoutTestSupport.layout("<div style='font:24px monospace'><ruby style='ruby-merge:merge'>"
                + "<rb id='base' style='line-height:32px'>A</rb><rb id='up' style='line-height:32px;vertical-align:25%'>B</rb>"
                + "<rtc><rt id='task'>one</rt><rt id='down' style='vertical-align:-3px'>two</rt></rtc></ruby><br>"
                + "<span id='outside'>X</span><ruby id='raised' style='vertical-align:6px'>C<rt>read</rt></ruby>"
                + "<ruby id='top' style='vertical-align:top'>D<rt>text</rt></ruby>"
                + "<ruby id='bottom' style='vertical-align:bottom'>E<rt>label</rt></ruby></div>", 350);
        LayoutBox base = LayoutTestSupport.box(result, "base");
        LayoutBox up = LayoutTestSupport.box(result, "up");
        LayoutBox task = LayoutTestSupport.box(result, "task");
        LayoutBox down = LayoutTestSupport.box(result, "down");
        Check.near(8, base.getBaseline() - up.getBaseline(), 0.01, "base shift uses its own 32px line height");
        Check.near(3, down.getBaseline() - task.getBaseline(), 0.01, "annotation shift is independent of the base shift");
        Check.isTrue(down.getY() + down.getHeight() <= up.getY() + 0.01, "the shifted annotation and base still have separate levels");
        LayoutBox outside = result.getBoxes(LayoutTestSupport.box(result, "outside").getNode().getFirstChild()).get(0);
        LayoutBox raised = result.getBoxes(LayoutTestSupport.box(result, "raised").getNode().getFirstChild()).get(0);
        LayoutBox top = result.getBoxes(LayoutTestSupport.box(result, "top").getNode().getFirstChild()).get(0);
        LayoutBox bottom = result.getBoxes(LayoutTestSupport.box(result, "bottom").getNode().getFirstChild()).get(0);
        Check.near(6, outside.getBaseline() - raised.getBaseline(), 0.01, "the outer ruby shift is applied only once");
        Check.near(outside.getBaseline(), top.getBaseline(), 0.01, "top does not displace a ruby container");
        Check.near(outside.getBaseline(), bottom.getBaseline(), 0.01, "bottom does not displace a ruby container");
    }

    /** Checks paint and line height on ruby units and layout-only level containers. 루비 단위와 수준 컨테이너의 그리기 및 줄 높이를 확인한다. */
    public void testStyledRubyUnitAndLevel() {
        RenderedPage page = RenderTestSupport.page("<ruby style='font-size:24px'><rbc>"
                + "<rb id='base' style='vertical-align:top;line-height:32px'>A</rb>"
                + "<rb id='next' style='vertical-align:bottom;line-height:32px'>B</rb></rbc>"
                + "<rtc id='level' style='padding:60px;border:20px solid blue;background:blue'>"
                + "<rt id='reading' style='font-size:12px;line-height:100px;border:2px solid red;background:#00ff00;color:transparent'>read</rt>"
                + "<rt>other</rt></rtc></ruby>", 250, 150, null);
        LayoutBox base = RenderTestSupport.box(page, "base");
        LayoutBox next = RenderTestSupport.box(page, "next");
        LayoutBox reading = RenderTestSupport.box(page, "reading");
        Check.near(base.getBaseline(), next.getBaseline(), 0.01, "line-relative top and bottom are ignored on the bases");
        Check.isTrue(base.getHeight() >= 32, "the base keeps its line height");
        Check.isTrue(reading.getHeight() < 40, "an annotation's line-height does not enlarge its box");
        Check.isTrue(page.getLayout().getBoxes(page.getLayout().getRoot().getNode().getOwnerDocument().getElementById("level")).isEmpty(),
                "the level container adds no padded and bordered box");
        BufferedImage ink = RenderTestSupport.paint(page, 250, 150);
        Check.equal(0xff0000, RenderTestSupport.rgb(ink, (int) center(reading), (int) reading.getY() + 1), "the annotation border is drawn");
        Check.equal(0x00ff00, RenderTestSupport.rgb(ink, (int) center(reading), (int) reading.getY() + 5), "the annotation background is drawn");
    }

    /**
     * Checks pairing, drawing order and retained document nodes in an anonymous ruby.
     * 익명 루비의 대응과 실제 위치 및 보존된 문서 노드를 확인한다.
     * @param vertical whether the containing block is vertical / 포함 블록의 세로쓰기 여부
     */
    private static void checkAnonymousRuby(boolean vertical) {
        String mode = vertical ? "writing-mode:vertical-rl;width:150px;height:250px" : "width:250px";
        LayoutResult result = LayoutTestSupport.layout("<div style='font-size:24px;" + mode + "'><b id='before'>x</b>"
                + "<span id='wrap'><span style='display:ruby-base-container'><span id='base' style='display:ruby-base'>甲</span></span> "
                + "<span style='display:contents'><span style='display:ruby-text-container'>"
                + "<span id='reading' style='display:ruby-text;font-size:12px'>ㄅ</span></span></span></span>"
                + "<i id='after'>y</i></div>", 300);
        LayoutBox before = LayoutTestSupport.box(result, "before");
        LayoutBox base = LayoutTestSupport.box(result, "base");
        LayoutBox reading = LayoutTestSupport.box(result, "reading");
        LayoutBox after = LayoutTestSupport.box(result, "after");
        Check.same(base.getParent(), reading.getParent(), "the author-defined roles share an anonymous ruby group");
        Check.isTrue(vertical ? reading.getX() > base.getX() : reading.getY() < base.getY(), "the reading is placed line-over the base");
        Check.isTrue(vertical ? before.getY() < base.getY() && base.getY() < after.getY() : before.getX() < base.getX() && base.getX() < after.getX(),
                "the anonymous ruby stays between the surrounding inline content");
        Check.equal("ㄅ", reading.getNode().getTextContent(), "the source DOM annotation survives the anonymous wrapper");
        Check.equal(1, result.getBoxes(reading.getNode().getFirstChild()).get(0).getSourceEnd(), "the source range is preserved");
    }

    /**
     * Checks that bases move with their readings under independent paragraph, ruby and level directions.
     * 문단·루비·수준의 독립 방향에 따라 기반과 주석이 함께 움직이는지 확인한다.
     * @param paragraph direction of the paragraph / 문단 방향
     * @param ruby direction of the enclosing ruby / 바깥 루비 방향
     * @param second direction of the second base level / 둘째 기반 수준 방향
     * @param order expected physical order of the base IDs / 기반 ID의 예상 물리 순서
     */
    private static void checkDirectionalSegments(String paragraph, String ruby, String second, String[] order) {
        LayoutResult result = LayoutTestSupport.layout("<div style='direction:" + paragraph + ";font-size:20px'>lead "
                + "<ruby style='direction:" + ruby + "'>"
                + "<rbc><rb id='a'>甲</rb><rb id='b'>乙</rb></rbc><rtc><rt id='ar'>1</rt><rt id='br'>2</rt></rtc>"
                + "<rbc style='direction:" + second + "'><rb id='c'>丙</rb><rb id='d'>丁</rb></rbc>"
                + "<rtc><rt id='cr'>3</rt><rt id='dr'>4</rt></rtc></ruby> tail</div>", 350);
        double previous = Double.NEGATIVE_INFINITY;
        // 기대한 시각 순서로 진행하며 각 열에 원래 주석이 붙어 있는지 확인한다.
        for (String id : order) {
            LayoutBox base = LayoutTestSupport.box(result, id);
            Check.isTrue(base.getX() > previous, "visual order of " + id + " in " + paragraph + " / " + ruby + " / " + second);
            Check.same(base.getParent(), LayoutTestSupport.box(result, id + "r").getParent(), "the paired reading moves with " + id);
            previous = base.getX();
        }
    }

    /**
     * Checks that the special value puts a second reading on the same over side as the first.
     * 특수 값이 두 번째 주석도 첫 주석과 같은 줄 위쪽에 두는지 확인한다.
     * @param writingMode the containing vertical writing mode / 컨테이너의 세로 쓰기 모드
     */
    private static void checkInterCharacterFallback(String writingMode) {
        LayoutResult result = LayoutTestSupport.layout("<div style='font-size:20px;width:180px;height:120px;writing-mode:" + writingMode
                + "'><ruby><rb id='base'>甲</rb><rtc style='ruby-position:over'><rt id='first'>a</rt></rtc>"
                + "<rtc style='ruby-position:inter-character'><rt id='second'>b</rt></rtc></ruby></div>", 250);
        LayoutBox base = LayoutTestSupport.box(result, "base");
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox second = LayoutTestSupport.box(result, "second");
        Check.equal("inter-character", Css.kw(second.getStyle(), Prop.RUBY_POSITION), "the computed keyword is retained");
        Check.isTrue(first.getX() > base.getX(), "the first annotation is on the line-over side");
        Check.isTrue(second.getX() > first.getX(), "the second annotation is farther on the same over side in " + writingMode);
    }

    /** Checks that glyphs on a real under annotation reach the renderer. 줄 아래쪽에 놓인 주석의 글자가 실제로 그려지는지 확인한다. */
    public void testHorizontalAnnotationInk() {
        RenderedPage page = RenderTestSupport.page("<ruby style='font-size:40px;ruby-position:under'>"
                + "<rb id='b'>Base</rb><rt id='reading'>READ</rt></ruby>", 200, 150, null);
        LayoutBox base = RenderTestSupport.box(page, "b");
        LayoutBox reading = RenderTestSupport.box(page, "reading");
        Check.isTrue(reading.getY() >= base.getY() + base.getHeight() - 0.01, "under annotation is entirely below the base");
        BufferedImage image = RenderTestSupport.paint(page, 200, 150);
        Check.isTrue(RenderTestSupport.ink(image, (int) Math.floor(reading.getX()), (int) Math.ceil(reading.getY()),
                (int) Math.ceil(reading.getX() + reading.getWidth()), (int) Math.ceil(reading.getY() + reading.getHeight())) > 0,
                "the pixels of the reading's glyphs appear below the base");
    }

    /** Checks that source line breaks and br are suppressed only in annotation content. 원문의 줄 끝과 br이 주석 내용에서만 억제되는지 확인한다. */
    public void testAnnotationSuppressesForcedLineBreaks() {
        LayoutResult result = LayoutTestSupport.layout("<ruby><rb id='base'>A<br>B</rb>"
                + "<rt id='reading' style='white-space:pre'>one\n\nword<br>two</rt></ruby>"
                + "<ruby>C<rt><span id='nested' style='display:inline-block;white-space:pre-wrap'>up<br>down</span></rt></ruby>", 400);
        LayoutBox base = LayoutTestSupport.box(result, "base");
        LayoutBox reading = LayoutTestSupport.box(result, "reading");
        LayoutBox nested = LayoutTestSupport.box(result, "nested");
        Check.equal(2, LayoutTestSupport.lines(base).size(), "the br in the base still forces a break");
        Check.equal(1, LayoutTestSupport.lines(reading).size(), "preformatted annotation is one line");
        Check.equal("one word two", LayoutTestSupport.lineText(LayoutTestSupport.lines(reading).get(0)), "consecutive newlines collapse and br becomes a separator");
        Check.equal(1, LayoutTestSupport.lines(nested).size(), "annotation break suppression reaches nested containers");
        Check.equal("up down", LayoutTestSupport.lineText(LayoutTestSupport.lines(nested).get(0)), "nested br becomes a separator");
        Node source = reading.getNode().getFirstChild();
        Check.equal("one\n\nword", source.getNodeValue(), "source text stays in the DOM");
        Check.equal(9, result.getBoxes(source).get(result.getBoxes(source).size() - 1).getSourceEnd(), "text keeps its source offsets");
    }

    /** Checks that only the base text decides where paired columns may wrap. 대응한 열의 줄바꿈 위치를 기반 텍스트로 결정하는지 확인한다. */
    public void testColumnWrappingUsesBaseText() {
        columnWrap("蝴", "蝶", "", true, false);
        columnWrap("한", "글", "", true, false);
        columnWrap("ひ", "ら", "", true, false);
        columnWrap("蝴", "蝶", "word-break:keep-all", false, false);
        columnWrap("한", "글", "word-break:keep-all", false, false);
        columnWrap("one", "two", "", false, false);
        columnWrap("one", "two", "word-break:break-all", true, false);
        columnWrap("蝴", "蝶", "white-space:nowrap", false, false);
        columnWrap("蝴", "蝶", "", true, true);
        columnWrap("蝴", "蝶", "word-break:keep-all", false, true);
    }

    /** Checks that an annotation spanning bases still prevents a break between those bases. 여러 기반에 걸친 주석이 해당 기반 사이의 줄바꿈을 금지하는지 확인한다. */
    public void testSpanningAnnotationPreventsColumnWrap() {
        LayoutResult result = LayoutTestSupport.layout("<div style='width:30px;font-size:20px'>"
                + "<ruby><rb id='first'>蝴</rb><rb id='second'>蝶</rb><rtc>spans both</rtc></ruby></div>", 250);
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox second = LayoutTestSupport.box(result, "second");
        Check.same(first.getParent(), second.getParent(), "a single spanning annotation keeps the base columns together");
        Check.near(first.getBaseline(), second.getBaseline(), 0.01, "the spanning annotation does not allow a line break");
    }

    /** Checks matching of the white space between corresponding units, including trimming at a real line break. 대응한 단위 사이의 공백과 실제 줄바꿈 시 제거를 확인한다. */
    public void testInterLevelWhitespaceColumnsAndTrimming() {
        String markup = "<ruby><rbc id='bases'><rb id='first'>one</rb>  <rb id='second'>two</rb></rbc> \n "
                + "<rtc><rt id='a'>1</rt> <rt id='b'>2</rt></rtc></ruby>";
        LayoutResult wide = LayoutTestSupport.layout("<div style='font-size:20px;width:150px'>" + markup + "</div>", 250);
        LayoutBox first = LayoutTestSupport.box(wide, "first");
        LayoutBox second = LayoutTestSupport.box(wide, "second");
        LayoutBox before = LayoutTestSupport.box(wide, "a");
        LayoutBox after = LayoutTestSupport.box(wide, "b");
        Node baseGap = first.getNode().getNextSibling();
        Node annotationGap = before.getNode().getNextSibling();
        Check.isFalse(wide.getBoxes(baseGap).isEmpty(), "a retained inter-base gap has a box");
        Check.isFalse(wide.getBoxes(annotationGap).isEmpty(), "a retained inter-annotation gap has a box");
        LayoutBox space = wide.getBoxes(baseGap).get(0);
        LayoutBox annotationSpace = wide.getBoxes(annotationGap).get(0);
        Check.equal(" ", space.getText(), "two source spaces in the base collapse to one");
        Check.equal("  ", baseGap.getNodeValue(), "normalization preserves the source");
        Check.near(space.getX() + space.getWidth(), second.getX(), 0.01, "space takes its column width");
        Check.near(center(space), center(annotationSpace), 0.01, "matching spaces share a column");
        paired(first, before);
        paired(second, after);
        Node betweenLevels = first.getNode().getParentNode().getNextSibling();
        Check.isTrue(wide.getBoxes(betweenLevels).isEmpty(), "indentation before rtc has no box");

        LayoutResult narrow = LayoutTestSupport.layout("<div style='font-size:20px;width:45px'>" + markup + "</div>", 250);
        LayoutBox start = LayoutTestSupport.box(narrow, "first");
        LayoutBox next = LayoutTestSupport.box(narrow, "second");
        Check.isTrue(next.getBaseline() > start.getBaseline(), "space between Latin bases permits wrapping");
        Check.near(start.getX(), next.getX(), 0.01, "wrapped second base begins without indentation");
        Check.isTrue(narrow.getBoxes(start.getNode().getNextSibling()).isEmpty(), "base gap is trimmed when wrapping there");
        Check.isTrue(narrow.getBoxes(LayoutTestSupport.box(narrow, "a").getNode().getNextSibling()).isEmpty(), "annotation gap is also trimmed when wrapping there");

        LayoutResult vertical = LayoutTestSupport.layout("<div style='writing-mode:vertical-rl;font-size:20px;width:150px;height:45px'>" + markup + "</div>", 250);
        LayoutBox top = LayoutTestSupport.box(vertical, "first");
        LayoutBox newLine = LayoutTestSupport.box(vertical, "second");
        Check.isTrue(newLine.getX() < top.getX(), "space also permits wrapping in vertical writing");
        Check.near(top.getY(), newLine.getY(), 0.01, "wrapped vertical line starts without indentation");
        Check.isTrue(vertical.getBoxes(top.getNode().getNextSibling()).isEmpty(), "vertical line trims the inter-base gap");
    }

    /** Checks that spaces separate ruby segments and that annotation-only spaces do not affect breaking. 세그먼트 사이 공백과 줄바꿈에 영향을 주지 않는 주석 전용 공백을 확인한다. */
    public void testInterSegmentAndAnnotationOnlyWhitespace() {
        LayoutResult segments = LayoutTestSupport.layout("<ruby><rb id='first'>one</rb><rt id='a'>1</rt> "
                + "<rb id='second'>two</rb><rt id='b'>2</rt></ruby>", 250);
        LayoutBox first = LayoutTestSupport.box(segments, "first");
        LayoutBox second = LayoutTestSupport.box(segments, "second");
        Node space = LayoutTestSupport.box(segments, "a").getNode().getNextSibling();
        Check.isTrue(second.getX() > first.getX() + first.getWidth(), "inter-segment gap advances the second base");
        Check.equal(" ", segments.getBoxes(space).get(0).getText(), "gap keeps its own source node");

        LayoutResult annotations = LayoutTestSupport.layout("<div style='width:45px;font-size:20px'>"
                + "<ruby><rb id='first'>one</rb><rb id='second'>two</rb><rt id='a'>1</rt> <rt id='b'>2</rt></ruby></div>", 250);
        LayoutBox left = LayoutTestSupport.box(annotations, "first");
        LayoutBox right = LayoutTestSupport.box(annotations, "second");
        Check.near(left.getBaseline(), right.getBaseline(), 0.01, "annotation-only gap does not create a base wrap opportunity");
        Node gap = LayoutTestSupport.box(annotations, "a").getNode().getNextSibling();
        Check.isTrue(annotations.getBoxes(gap).get(0).getWidth() > 0, "the annotation-only space still has width");
    }

    /** Checks leading whitespace in implicit bases and the source offsets when it is extracted or collapsed. 암시적 기반 앞 공백을 나누거나 접을 때 원본 위치를 확인한다. */
    public void testImplicitBaseWhitespaceAndSegmentBreaks() {
        LayoutResult japanese = LayoutTestSupport.layout("<ruby id='jp'>屋<rt id='a'>おく</rt>\n内<rt id='b'>ない</rt> 禁<rt id='c'>きん</rt></ruby>", 400);
        Node newline = LayoutTestSupport.box(japanese, "a").getNode().getNextSibling();
        Node literal = LayoutTestSupport.box(japanese, "b").getNode().getNextSibling();
        Check.equal(1, japanese.getBoxes(newline).size(), "a Japanese inter-segment line feed has no space box");
        Check.equal("内", japanese.getBoxes(newline).get(0).getText(), "the base after the line feed remains visible");
        Check.equal(1, japanese.getBoxes(newline).get(0).getSourceStart(), "the omitted newline keeps its source position");
        Check.equal(2, japanese.getBoxes(literal).size(), "an ordinary Japanese space has its own box");
        Check.equal(" ", japanese.getBoxes(literal).get(0).getText(), "the literal space is preserved");
        Check.equal(1, japanese.getBoxes(literal).get(1).getSourceStart(), "the following base retains its source range");

        LayoutResult korean = LayoutTestSupport.layout("<ruby>한<rt id='a'>1</rt>\n글<rt>2</rt></ruby>", 400);
        Node wordSpace = LayoutTestSupport.box(korean, "a").getNode().getNextSibling();
        Check.equal(" ", korean.getBoxes(wordSpace).get(0).getText(), "Korean inter-segment line feed leaves a word separator");

        LayoutResult latin = LayoutTestSupport.layout("<div style='width:45px;font-size:20px'>"
                + "<ruby id='latin'>one<rt id='a'>1</rt> two<rt id='b'>2</rt></ruby></div>", 250);
        Node second = LayoutTestSupport.box(latin, "a").getNode().getNextSibling();
        Check.isTrue(LayoutTestSupport.box(latin, "b").getY() > LayoutTestSupport.box(latin, "a").getY(), "implicit Latin base wraps at its space");
        Check.equal(1, latin.getBoxes(second).size(), "the space is omitted at the wrap");
        Check.equal("two", latin.getBoxes(second).get(0).getText(), "the base is preserved after trimming");
    }

    /** Checks wrapping rules on a shared base level in both writing directions. 두 쓰기 방향에서 공통 기반 수준의 줄바꿈 규칙을 확인한다. */
    public void testBaseContainerWrapStyle() {
        checkBaseLevelWrap("word-break:normal", "word-break:keep-all", "蝴", "蝶", false, false);
        checkBaseLevelWrap("word-break:keep-all", "word-break:normal", "蝴", "蝶", true, true);
        checkBaseLevelWrap("white-space:normal", "white-space:nowrap", "蝴", "蝶", false, true);
        checkBaseLevelWrap("white-space:nowrap", "white-space:normal", "蝴", "蝶", true, false);
        checkBaseLevelWrap("word-break:normal", "word-break:break-all", "first", "last", true, false);
    }

    /**
     * Compares the lines of two bases sharing an explicit level. 명시적 수준을 공유하는 두 기반의 줄을 비교한다.
     * @param rubyStyle properties on the ruby container / 루비 컨테이너의 속성
     * @param levelStyle properties on the base level / 기반 수준의 속성
     * @param left text of the first base / 첫 기반의 텍스트
     * @param right text of the second base / 둘째 기반의 텍스트
     * @param wraps whether the second base wraps / 둘째 기반이 다른 줄로 가는지 여부
     * @param vertical whether to use vertical lines / 세로쓰기 사용 여부
     */
    private static void checkBaseLevelWrap(String rubyStyle, String levelStyle, String left, String right, boolean wraps, boolean vertical) {
        String size = vertical ? "writing-mode:vertical-rl;width:150px;height:48px" : "width:48px";
        LayoutResult result = LayoutTestSupport.layout("<div style='font-size:20px;" + size + "'><ruby style='" + rubyStyle
                + "'><rbc style='" + levelStyle + "'><rb id='first'>" + left + "</rb><rb id='second'>" + right
                + "</rb></rbc><rtc><rt id='a'>reading-a</rt><rt id='b'>reading-b</rt></rtc></ruby></div>", 250);
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox second = LayoutTestSupport.box(result, "second");
        Check.same(first.getParent(), LayoutTestSupport.box(result, "a").getParent(), "first reading remains with its base");
        Check.same(second.getParent(), LayoutTestSupport.box(result, "b").getParent(), "second reading remains with its base");
        Check.equal(wraps, first.getParent().getParent() != second.getParent().getParent(), "base level decides: " + levelStyle);
    }

    /** Checks that non-collapsing white-space retains every source space in a paired level. 공백을 접지 않는 설정에서 대응 수준의 원본 공백을 모두 보존하는지 확인한다. */
    public void testPreservedInterBaseWhitespace() {
        LayoutResult result = LayoutTestSupport.layout("<ruby><rbc style='white-space:pre'><rb id='first'>A</rb>   "
                + "<rb id='second'>B</rb></rbc><rtc><rt>1</rt><rt>2</rt></rtc></ruby>", 400);
        Node source = LayoutTestSupport.box(result, "first").getNode().getNextSibling();
        LayoutBox spaces = result.getBoxes(source).get(0);
        Check.equal("   ", spaces.getText(), "pre preserves all spaces between bases");
        Check.equal(3, spaces.getSourceEnd(), "the full space run is indexed");
    }

    /** Checks that each level in a shared gap keeps its own white-space policy at a wrap. 공유 공백 열에서 줄이 바뀔 때 수준별 공백 정책을 확인한다. */
    public void testMixedWhitespaceAtRubyWrap() {
        checkMixedGap(true, false);
        checkMixedGap(false, false);
        checkMixedGap(true, true);
        checkMixedGap(false, true);
    }

    /** Checks that collapsible text at the end of a base survives within the line and trims at its edge. 기반 끝의 접히는 텍스트는 줄 안에 남고 줄 가장자리에서 없어지는지 확인한다. */
    public void testTrailingSpaceInsideBase() {
        String ruby = "<ruby><rb id='one' style='white-space:normal'>one  </rb><rt>1</rt><rb id='two'>two</rb><rt>2</rt></ruby>";
        checkTrailingBase(ruby, false);
        checkTrailingBase(ruby, true);
        LayoutResult nowrap = LayoutTestSupport.layout("<div style='width:48px;font-size:20px'>"
                + ruby.replace("white-space:normal", "white-space:nowrap") + "</div>", 250);
        Check.same(LayoutTestSupport.box(nowrap, "one").getParent().getParent(), LayoutTestSupport.box(nowrap, "two").getParent().getParent(),
                "the box containing the collapsible space can forbid the break");
    }

    /** Checks soft wrapping inside matching plain-text units at all ruby levels. 모든 루비 수준에서 대응하는 텍스트 단위 내부의 소프트 줄바꿈을 확인한다. */
    public void testParallelPlainTextWrap() {
        checkParallelText("width:74px", "normal", "uno dos tres", 3);
        checkParallelText("writing-mode:vertical-lr;width:150px;height:74px", "normal", "uno dos tres", 3);
        checkParallelText("width:260px", "normal", "uno dos tres", 1);
        checkParallelText("width:74px", "nowrap", "uno dos tres", 1);
        checkParallelText("width:74px", "normal", "uncontinuoustext", 1);
    }

    /** Checks that matched fragments retain inline markup and a whole inline block. 대응 조각이 인라인 태그와 온전한 인라인 블록을 유지하는지 확인한다. */
    public void testParallelStyledWrap() {
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace;width:74px'><ruby>"
                + "<rb id='base' style='white-space:normal'><span id='paint' style='color:#ff0000'>alpha bravo</span> <b id='tail'>final</b></rb>"
                + "<rt id='reading' style='white-space:normal;font-size:12px'>one <span id='atom' style='display:inline-block;width:24px;height:8px'></span> last</rt>"
                + "</ruby></div>", 300);
        List<LayoutBox> bases = result.getBoxes(LayoutTestSupport.box(result, "base").getNode());
        List<LayoutBox> readings = result.getBoxes(LayoutTestSupport.box(result, "reading").getNode());
        Node styled = LayoutTestSupport.box(result, "paint").getNode();
        Node atom = LayoutTestSupport.box(result, "atom").getNode();
        Check.equal(3, bases.size(), "styled base splits with the annotation");
        Check.equal(3, readings.size(), "matched readings occupy three lines");
        Check.equal(2, result.getBoxes(styled).size(), "the inline span is present in both fragments it spans");
        List<LayoutBox> text = result.getBoxes(styled.getFirstChild());
        Check.equal("bravo", text.get(1).getText(), "second fragment keeps the source text");
        Check.equal(6, text.get(1).getSourceStart(), "the second fragment keeps its source offset");
        Check.equal(1, result.getBoxes(atom).size(), "the atomic span occurs once");
        Check.near(24, result.getBoxes(atom).get(0).getWidth(), 0.01, "the atomic span keeps its full width");
        Check.same(readings.get(1), result.getBoxes(atom).get(0).getParent().getParent(), "the intact inline block stays on the matched middle line");
    }

    /** Checks that a ruby may start in the remaining space of a nonempty line. 루비가 내용이 있는 줄의 남은 공간에서 시작할 수 있는지 확인한다. */
    public void testParallelWrapAfterInlineText() {
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace;width:100px'><span id='lead'>X</span> "
                + "<ruby><rb id='base' style='white-space:normal'>alpha bravo</rb>"
                + "<rt style='white-space:normal;font-size:12px'>read word</rt></ruby></div>", 300);
        List<LayoutBox> bases = result.getBoxes(LayoutTestSupport.box(result, "base").getNode());
        Check.equal(2, bases.size(), "the ruby is split across two lines");
        Check.same(LayoutTestSupport.box(result, "lead").getParent(), bases.get(0).getParent().getParent(),
                "the first base fragment fits after the existing inline text");
        Check.isTrue(bases.get(0).getParent().getParent() != bases.get(1).getParent().getParent(), "the continuation moves to the next line");
    }

    /** Checks internal wrapping before a base that must stay on the same line as the end of its neighbor. 끝과 다음 기반이 붙어 있는 루비 열의 내부 줄바꿈을 확인한다. */
    public void testParallelWrapWithJoinedColumn() {
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace;width:76px'><ruby>"
                + "<rb id='base' style='white-space:normal'>alpha bravo</rb><rt style='white-space:normal;font-size:12px'>read word</rt>"
                + "<rb id='next'>Z</rb><rt id='reading'>z</rt></ruby></div>", 300);
        List<LayoutBox> bases = result.getBoxes(LayoutTestSupport.box(result, "base").getNode());
        LayoutBox next = LayoutTestSupport.box(result, "next");
        Check.equal(2, bases.size(), "the first column can split inside its base and annotation");
        Check.same(next.getParent().getParent(), bases.get(1).getParent().getParent(), "the base remains with the end of the previous column");
        Check.isTrue(next.getX() > bases.get(1).getX(), "the next base follows the end fragment");
        Check.same(next.getParent(), LayoutTestSupport.box(result, "reading").getParent(), "the next base keeps its reading");
    }

    /** Checks that hiding preserves pairing and compares the source before CSS text processing. 숨김이 대응을 보존하고 CSS 텍스트 처리 전 원문을 비교하는지 확인한다. */
    public void testCollapsedAndIdenticalAnnotations() {
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace'><ruby>"
                + "<rb id='kana'><span>り</span></rb><rb id='collapse-base'>A</rb><rb id='hidden-base'>B</rb>"
                + "<rb id='transformed' style='text-transform:uppercase'>abc</rb><rb id='spaced'>word </rb>"
                + "<rt id='same' style='font-size:100px'><em>り</em></rt>"
                + "<rt id='collapsed' style='visibility:collapse;font-size:100px'>large reading</rt>"
                + "<rt id='hidden' style='visibility:hidden'>invisible but wide</rt>"
                + "<rt id='uppercase'>ABC</rt><rt id='unspaced'>word</rt></ruby></div>", 450);
        Document doc = result.getRoot().getNode().getOwnerDocument();
        Check.equal("り", doc.getElementById("same").getTextContent(), "the hidden annotation remains in the DOM");
        Check.isTrue(result.getBoxes(doc.getElementById("same")).isEmpty(), "an exact source match has no layout box");
        Check.isTrue(result.getBoxes(doc.getElementById("collapsed")).isEmpty(), "visibility collapse has no layout box");
        LayoutBox kana = LayoutTestSupport.box(result, "kana");
        LayoutBox after = LayoutTestSupport.box(result, "collapse-base");
        LayoutBox regular = LayoutTestSupport.box(result, "hidden-base");
        Check.near(kana.getX() + kana.getWidth(), after.getX(), 0.01, "the matching annotation adds no width");
        LayoutBox hidden = LayoutTestSupport.box(result, "hidden");
        paired(regular, hidden);
        Check.isTrue(hidden.getParent().getWidth() > kana.getParent().getWidth(), "visibility hidden still affects the column width");
        paired(LayoutTestSupport.box(result, "transformed"), LayoutTestSupport.box(result, "uppercase"));
        paired(LayoutTestSupport.box(result, "spaced"), LayoutTestSupport.box(result, "unspaced"));
    }

    /** Checks that a hidden spanning annotation does not prevent column wrapping. 숨긴 걸친 주석이 열 사이의 줄바꿈을 막지 않는지 확인한다. */
    public void testHiddenSpanningAnnotationReleasesColumns() {
        String ruby = "<ruby><rbc><rb id='first'>屋</rb><rb id='second'>内</rb></rbc><rtc id='same'>屋内</rtc></ruby>";
        LayoutResult wide = LayoutTestSupport.layout("<div style='font-size:20px;width:200px'>" + ruby + "</div>", 250);
        double firstWidth = LayoutTestSupport.box(wide, "first").getWidth();
        double secondWidth = LayoutTestSupport.box(wide, "second").getWidth();
        Check.isTrue(firstWidth > 0 && secondWidth > 0, "both bases have measurable advances");
        double narrowWidth = firstWidth + secondWidth / 2;
        LayoutResult result = LayoutTestSupport.layout("<div style='font-size:20px;width:" + narrowWidth + "px'>" + ruby + "</div>", 250);
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox second = LayoutTestSupport.box(result, "second");
        Node source = result.getRoot().getNode().getOwnerDocument().getElementById("same").getFirstChild();
        Check.isTrue(result.getBoxes(source).isEmpty(), "the matching spanning annotation is hidden");
        Check.isTrue(first.getParent().getParent() != second.getParent().getParent(), "the hidden span no longer binds its bases");
    }

    /** Checks how the annotation container's merge value controls suppression of identical readings. 주석 컨테이너의 병합값이 같은 주석의 숨김을 제어하는지 확인한다. */
    public void testMergePolicyInAnnotationLevel() {
        LayoutResult result = LayoutTestSupport.layout("<ruby><rb>same</rb><rt id='initial'>same</rt></ruby>"
                + "<ruby style='ruby-merge:merge'><rb>same</rb><rtc><rt id='merged'>same</rt></rtc></ruby>"
                + "<ruby style='ruby-merge:merge'><rb>same</rb><rtc style='ruby-merge:separate'><rt id='separate'>same</rt></rtc></ruby>"
                + "<ruby style='ruby-merge:auto'><rb>same</rb><rt id='auto'>same</rt></ruby>", 450);
        Document doc = result.getRoot().getNode().getOwnerDocument();
        Check.isTrue(result.getBoxes(doc.getElementById("initial")).isEmpty(), "separate is the initial value");
        Check.isTrue(result.getBoxes(doc.getElementById("separate")).isEmpty(), "the level can override inherited merge");
        Check.isTrue(result.getBoxes(doc.getElementById("auto")).isEmpty(), "auto may keep suppression when annotations stay separate");
        List<LayoutBox> merged = result.getBoxes(doc.getElementById("merged"));
        Check.equal(1, merged.size(), "merge preserves the matching annotation");
        Check.isTrue(merged.get(0).getWidth() > 0, "the preserved annotation participates in layout");
    }

    /** Checks width sharing by merged and automatically shared levels on a single line. 한 줄에서 병합 및 자동 공유 수준의 너비 공유를 확인한다. */
    public void testMergedAnnotationSharesWidth() {
        double separate = mergedWidth("separate");
        double merged = mergedWidth("merge");
        double automatic = mergedWidth("auto");
        Check.isTrue(separate > merged + 50, "merging lets a long reading use the adjacent base's spare width");
        Check.near(merged, automatic, 0.01, "auto shares space when a reading is wider than its own base");
    }

    /** Checks that either overhang value keeps annotations inside their columns. 두 겹침 지정값에서 주석이 열 안에 놓이는지 확인한다. */
    public void testRubyOverhangKeepsAnnotationsWithinLine() {
        checkRubyOverhang("auto", false);
        checkRubyOverhang("none", false);
        checkRubyOverhang("auto", true);
        checkRubyOverhang("none", true);
    }

    /**
     * Checks a long annotation before other text, leaving the neighboring advances disjoint.
     * 주변 글자가 뒤따르는 긴 주석을 배치하여 서로의 인라인 영역을 침범하지 않는지 확인한다.
     * @param value the ruby-overhang policy / ruby-overhang 정책
     * @param vertical whether the line is vertical / 세로 줄인지 여부
     */
    private static void checkRubyOverhang(String value, boolean vertical) {
        String size = vertical ? "writing-mode:vertical-rl;width:160px;height:220px" : "width:220px";
        LayoutResult result = LayoutTestSupport.layout("<div id='line' style='font:20px monospace;" + size + "'>"
                + "<ruby style='ruby-overhang:" + value + "'>x<rt id='reading'>a long reading</rt></ruby>"
                + "<span id='next'>tail</span></div>", 300);
        LayoutBox line = LayoutTestSupport.box(result, "line");
        LayoutBox reading = LayoutTestSupport.box(result, "reading");
        LayoutBox next = LayoutTestSupport.box(result, "next");
        double start = vertical ? reading.getY() : reading.getX();
        double end = start + (vertical ? reading.getHeight() : reading.getWidth());
        Check.isTrue(start >= (vertical ? line.getY() : line.getX()) - 0.01, "the long annotation stays inside the line start");
        Check.isTrue(end <= (vertical ? next.getY() : next.getX()) + 0.01, "the long annotation never intrudes into adjacent text");
    }

    /** Checks internal wraps with merged and automatically shared annotations. 병합 및 자동 공유 주석의 열 내부 줄바꿈을 확인한다. */
    public void testMergedAnnotationWrapsInsideJoinedColumn() {
        checkMergedInternalWrap("width:84px", "merge", "normal", 2);
        checkMergedInternalWrap("width:84px", "auto", "normal", 2);
        checkMergedInternalWrap("width:84px", "merge", "nowrap", 1);
        checkMergedInternalWrap("writing-mode:vertical-rl;width:160px;height:84px", "merge", "normal", 2);
    }

    /**
     * Verifies that a wrap inside a shared group preserves both adjacent boundaries.
     * 폭을 공유하는 묶음 안에서 나누면서 양쪽 열 경계를 유지하는지 검증한다.
     * @param size dimensions and writing mode of the containing block / 포함 블록의 치수와 쓰기 모드
     * @param merge the annotation level's sharing policy / 주석 수준의 공유 정책
     * @param annotationSpace white-space of the middle reading / 가운데 주석의 white-space
     * @param count the expected number of middle fragments / 가운데 조각의 예상 수
     */
    private static void checkMergedInternalWrap(String size, String merge, String annotationSpace, int count) {
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace;" + size + "'><ruby style='ruby-merge:" + merge + "'>"
                + "<rb id='lead'>X</rb><rb id='middle' style='white-space:normal'>alpha bravo</rb><rb id='tail'>Z</rb>"
                + "<rtc><rt id='lead-reading'>x</rt><rt id='middle-reading' style='white-space:" + annotationSpace
                + ";font-size:12px'>read word</rt><rt id='tail-reading'>z</rt></rtc></ruby></div>", 300);
        LayoutBox lead = LayoutTestSupport.box(result, "lead");
        LayoutBox tail = LayoutTestSupport.box(result, "tail");
        List<LayoutBox> bases = result.getBoxes(LayoutTestSupport.box(result, "middle").getNode());
        List<LayoutBox> readings = result.getBoxes(LayoutTestSupport.box(result, "middle-reading").getNode());
        Check.equal(count, bases.size(), "a shared column splits only where the reading can also split");
        Check.equal(count, readings.size(), "the corresponding reading stays with the base fragments");
        Check.same(lead.getParent(), bases.get(0).getParent(), "the first part stays with the joined preceding base");
        Check.same(tail.getParent(), bases.get(count - 1).getParent(), "the last part stays with the joined following base");
        Check.same(lead.getParent(), LayoutTestSupport.box(result, "lead-reading").getParent(), "the leading reading stays in its group");
        Check.same(tail.getParent(), LayoutTestSupport.box(result, "tail-reading").getParent(), "the trailing reading stays in its group");
        // 각 조각은 독립적으로 병합하고 원본 단위끼리는 같은 줄에 둔다.
        for (int i = 0; i < count; i++) {
            Check.same(bases.get(i).getParent(), readings.get(i).getParent(), "each reading fragment stays with its base fragment");
        }
        if (count > 1) {
            List<LayoutBox> source = result.getBoxes(bases.get(0).getNode().getFirstChild());
            Check.equal(6, source.get(1).getSourceStart(), "the second base word retains its source start");
            Check.equal(11, source.get(1).getSourceEnd(), "the second base word retains its source end");
        }
    }

    /** Verifies that each line independently merges the readings of the bases on that line. 각 줄이 그 줄에 있는 기반의 주석만 병합하는지 검증한다. */
    public void testMergedAnnotationWrapsByColumn() {
        LayoutResult horizontal = mergedWrapLayout("width:300px", "normal");
        LayoutResult vertical = mergedWrapLayout("writing-mode:vertical-rl;width:150px;height:300px", "normal");
        double h1 = LayoutTestSupport.box(horizontal, "first").getWidth();
        double h2 = LayoutTestSupport.box(horizontal, "second").getWidth();
        double h3 = LayoutTestSupport.box(horizontal, "third").getWidth();
        double v1 = LayoutTestSupport.box(vertical, "first").getHeight();
        double v2 = LayoutTestSupport.box(vertical, "second").getHeight();
        double v3 = LayoutTestSupport.box(vertical, "third").getHeight();
        Check.isTrue(h1 > 0 && h2 > 0 && h3 > 0 && v1 > 0 && v2 > 0 && v3 > 0, "the base columns have measurable advances");
        double horizontalWidth = h1 + h2 + h3 / 2;
        double verticalHeight = v1 + v2 + v3 / 2;
        checkMergedWrap("width:" + horizontalWidth + "px", "normal", true);
        checkMergedWrap("writing-mode:vertical-rl;width:150px;height:" + verticalHeight + "px", "normal", true);
        checkMergedWrap("width:" + (h1 + h2 + h3 + 5) + "px", "normal", false);
        checkMergedWrap("width:" + horizontalWidth + "px", "keep-all", false);
    }

    /**
     * Lays out the same merged ruby input with the given dimensions and break policy.
     * <p>
     * 같은 병합 루비 입력을 지정한 크기와 줄바꿈 정책으로 배치한다.
     *
     * @param size dimensions and writing mode / 치수와 쓰기 모드
     * @param wordBreak break policy of the bases / 기반의 줄바꿈 정책
     * @return layout result / 배치 결과
     */
    private static LayoutResult mergedWrapLayout(String size, String wordBreak) {
        return LayoutTestSupport.layout("<div style='font-size:20px;" + size + "'><ruby style='ruby-merge:merge'>"
                + "<rbc style='word-break:" + wordBreak + "'><rb id='first'>甲</rb><rb id='second'>乙</rb><rb id='third'>丙</rb></rbc>"
                + "<rtc style='ruby-align:center'><rt id='a'>1</rt><rt id='b'>2</rt><rt id='c'>3</rt></rtc></ruby></div>", 250);
    }

    /**
     * Compares groups and source ranges before and after a merge break. 병합 줄바꿈 전후 묶음과 원본 범위를 비교한다.
     * @param size dimensions and writing mode of the surrounding block / 주변 블록의 치수와 쓰기 모드
     * @param wordBreak word-break of the base level / 기반 수준의 word-break
     * @param wraps whether the third column is on a new line / 세 번째 열이 다음 줄에 놓여야 하는지 여부
     */
    private static void checkMergedWrap(String size, String wordBreak, boolean wraps) {
        LayoutResult result = mergedWrapLayout(size, wordBreak);
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox second = LayoutTestSupport.box(result, "second");
        LayoutBox third = LayoutTestSupport.box(result, "third");
        Check.same(first.getParent(), second.getParent(), "the first two columns merge in one fragment");
        Check.equal(wraps, first.getParent().getParent() != third.getParent().getParent(), "only legal column edges divide the lines");
        Check.same(first.getParent(), LayoutTestSupport.box(result, "a").getParent(), "the first reading belongs to the first fragment");
        Check.same(second.getParent(), LayoutTestSupport.box(result, "b").getParent(), "the second reading stays with its base");
        LayoutBox last = LayoutTestSupport.box(result, "c");
        Check.same(third.getParent(), last.getParent(), "the third annotation belongs to the fragment of its own base");
        Check.equal(1, result.getBoxes(last.getNode().getFirstChild()).get(0).getSourceEnd(), "the reading retains its original extent");
    }

    /** Ensures a collapsible gap in a merged group has no source box at a line end. 병합 묶음에서 줄 끝에 오는 접힐 공백의 상자가 없는지 확인한다. */
    public void testMergedAnnotationTrimsWrappedGap() {
        String source = "<ruby style='ruby-merge:merge;font:20px monospace'><rbc style='word-break:break-all'>"
                + "<rb id='a'>A</rb><rb id='b'>B</rb> <rb id='c'>C</rb></rbc><rtc><rt>1</rt><rt>2</rt> <rt>3</rt></rtc></ruby>";
        LayoutResult wide = LayoutTestSupport.layout("<div style='width:100px'>" + source + "</div>", 250);
        Node gap = LayoutTestSupport.box(wide, "b").getNode().getNextSibling();
        Check.isFalse(wide.getBoxes(gap).isEmpty(), "the gap is rendered when the merge fits on a line");
        LayoutResult narrow = LayoutTestSupport.layout("<div style='width:34px'>" + source + "</div>", 250);
        LayoutBox b = LayoutTestSupport.box(narrow, "b");
        Check.isTrue(b.getParent().getParent() != LayoutTestSupport.box(narrow, "c").getParent().getParent(), "the merge wraps at the gap");
        Check.isTrue(narrow.getBoxes(b.getNode().getNextSibling()).isEmpty(), "the gap disappears at the end of the first fragment");
    }

    /**
     * Measures the span of two bases with one variable and one independent annotation level.
     * 병합값을 바꾸는 주석 수준과 독립한 다른 수준이 있는 두 기반의 폭을 잰다.
     * @param policy ruby-merge of the first level / 첫 수준의 ruby-merge
     * @return the combined inline width / 합친 인라인 너비
     */
    private static double mergedWidth(String policy) {
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace;width:500px'><ruby>"
                + "<rbc><rb id='first'>WWWWWWWW</rb><rb id='last'>B</rb></rbc>"
                + "<rtc style='ruby-merge:" + policy + ";ruby-position:over;ruby-align:center'>"
                + "<rt id='short' style='font-size:20px'>x</rt><rt id='long' style='font-size:20px'>readingxxy</rt></rtc>"
                + "<rtc style='ruby-merge:separate;ruby-position:under'><rt id='below1'>1</rt><rt id='below2'>2</rt></rtc>"
                + "</ruby></div>", 550);
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox last = LayoutTestSupport.box(result, "last");
        LayoutBox shortReading = LayoutTestSupport.box(result, "short");
        LayoutBox longReading = LayoutTestSupport.box(result, "long");
        Check.near(center(first), center(LayoutTestSupport.box(result, "below1")), 0.01, "the independent first reading keeps its column");
        Check.near(center(last), center(LayoutTestSupport.box(result, "below2")), 0.01, "the independent last reading keeps its column");
        if (!"separate".equals(policy)) {
            Check.isTrue(longReading.getX() < last.getX(), "the merged reading extends over the preceding base");
            Check.near(shortReading.getX() + shortReading.getWidth(), longReading.getX(), 0.01, "merged readings occupy a contiguous run");
            Check.equal("readingxxy", longReading.getNode().getTextContent(), "the shared reading uses its original DOM node");
        }
        return last.getX() + last.getWidth() - first.getX();
    }

    /** Checks whitespace next to a suppressed annotation in horizontal and vertical flow. 가로·세로 흐름에서 숨긴 주석에 이웃하는 공백을 확인한다. */
    public void testWhitespaceAtHiddenAnnotationBoundary() {
        checkHiddenGap(false, false);
        checkHiddenGap(true, false);
        checkHiddenGap(false, true);
        checkHiddenGap(true, true);
    }

    /** Checks ruby-align inheritance and content alignment in horizontal and vertical columns. 가로·세로 열에서 ruby-align 상속과 내용 정렬을 확인한다. */
    public void testRubyAlignStartAndCenter() {
        checkRubyAlign(false);
        checkRubyAlign(true);
    }

    /** Checks distribution between words, around their edges, and when justification is disabled. 단어 사이와 양 끝의 간격 배분 및 양쪽 정렬을 끈 경우를 확인한다. */
    public void testRubySpacingModes() {
        checkRubySpacing("space-between", false, true);
        checkRubySpacing("space-between", true, true);
        checkRubySpacing("space-around", false, true);
        checkRubySpacing("space-around", true, true);
        checkRubySpacing("space-around", false, false);
    }

    /** Verifies a character justification opportunity on a ruby row's final line. 루비 수준의 마지막 줄에서 글자 사이 양쪽 정렬 기회를 검증한다. */
    public void testRubyCharacterDistribution() {
        LayoutResult result = LayoutTestSupport.layout("<ruby style='font:20px monospace;ruby-align:space-between'>"
                + "<rb>considerably wide base</rb><rt id='reading' style='text-justify:inter-character'>AB</rt></ruby>", 400);
        LayoutBox reading = LayoutTestSupport.box(result, "reading");
        List<LayoutBox> fragments = result.getBoxes(reading.getNode().getFirstChild());
        Check.equal(2, fragments.size(), "inter-character provides a gap between the two glyphs");
        Check.near(reading.getX(), fragments.get(0).getX(), 0.01, "first glyph starts at the annotation edge");
        Check.near(reading.getX() + reading.getWidth(), fragments.get(1).getX() + fragments.get(1).getWidth(), 0.01,
                "last glyph ends at the annotation edge");
        Check.equal(1, fragments.get(1).getSourceStart(), "distribution keeps the second glyph's original position");
    }

    /**
     * Compares space at each edge and between annotation words. 주석의 양 끝과 단어 사이 간격을 비교한다.
     * @param alignment ruby-align value / ruby-align 값
     * @param vertical whether to use vertical lines / 세로쓰기 사용 여부
     * @param justify whether there is a word justification opportunity / 단어 사이 양쪽 정렬을 허용하는지 여부
     */
    private static void checkRubySpacing(String alignment, boolean vertical, boolean justify) {
        String direction = vertical ? "writing-mode:vertical-lr;width:150px;height:400px" : "width:400px";
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace;" + direction + "'>"
                + "<ruby style='ruby-align:" + alignment + "'><rb>considerably wide base</rb><rt id='row' style='text-justify:"
                + (justify ? "inter-word" : "none") + "'><span id='first'>read</span> <span id='last'>word</span></rt></ruby></div>", 450);
        LayoutBox row = LayoutTestSupport.box(result, "row");
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox last = LayoutTestSupport.box(result, "last");
        double start = vertical ? first.getY() - row.getY() : first.getX() - row.getX();
        double end = vertical ? row.getY() + row.getHeight() - last.getY() - last.getHeight()
                : row.getX() + row.getWidth() - last.getX() - last.getWidth();
        double internal = vertical ? last.getY() - first.getY() - first.getHeight() : last.getX() - first.getX() - first.getWidth();
        Check.near(start, end, 0.01, "the edge insets are equal");
        if (justify && "space-between".equals(alignment)) {
            Check.near(0, start, 0.01, "space-between places the words against the edges");
            Check.isTrue(internal > 100, "the empty inline space goes between the words");
        } else if (justify) {
            Check.isTrue(start > 10, "space-around keeps some space at the edges");
            Check.isTrue(internal > 2 * start, "the inner gap also includes the source space");
        } else {
            Check.isTrue(start > 10, "no justification opportunities centers the content");
            Check.isTrue(internal < 10, "the original space between words is not expanded");
        }
        Check.equal(4, result.getBoxes(last.getNode().getFirstChild()).get(0).getSourceEnd(), "distribution preserves source offsets");
    }

    /**
     * Compares the layout of identical columns with different alignments. 정렬값이 다른 동일한 열의 배치를 비교한다.
     * @param vertical whether to use vertical flow / 세로쓰기 사용 여부
     */
    private static void checkRubyAlign(boolean vertical) {
        String direction = vertical ? "writing-mode:vertical-rl;width:150px;height:350px" : "width:350px";
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace;ruby-align:start;" + direction + "'>"
                + "<ruby><rb>wide base</rb><rt id='start'>x</rt></ruby>"
                + "<ruby><rb>wide base</rb><rt id='center' style='ruby-align:center'>x</rt></ruby>"
                + "<ruby><rb>wide base</rb><rt id='invalid' style='ruby-align:bogus'>x</rt></ruby></div>", 400);
        LayoutBox start = LayoutTestSupport.box(result, "start");
        LayoutBox center = LayoutTestSupport.box(result, "center");
        LayoutBox invalid = LayoutTestSupport.box(result, "invalid");
        Check.equal("start", Css.kw(start.getStyle(), Prop.RUBY_ALIGN), "ruby-align inherits from the outer block");
        Check.equal("center", Css.kw(center.getStyle(), Prop.RUBY_ALIGN), "an annotation can override its alignment");
        Check.equal("start", Css.kw(invalid.getStyle(), Prop.RUBY_ALIGN), "an invalid alignment leaves inheritance in effect");
        LayoutBox firstGlyph = result.getBoxes(start.getNode().getFirstChild()).get(0);
        LayoutBox centeredGlyph = result.getBoxes(center.getNode().getFirstChild()).get(0);
        double startExtent = vertical ? start.getHeight() : start.getWidth();
        double centerExtent = vertical ? center.getHeight() : center.getWidth();
        Check.near(startExtent, centerExtent, 0.01, "alignment does not change the annotation box extent");
        Check.near(vertical ? start.getY() : start.getX(), vertical ? firstGlyph.getY() : firstGlyph.getX(), 0.01, "start puts the glyph at the inline start");
        double inset = vertical ? centeredGlyph.getY() - center.getY() : centeredGlyph.getX() - center.getX();
        double glyphExtent = vertical ? centeredGlyph.getHeight() : centeredGlyph.getWidth();
        Check.isTrue(inset > 10, "the centered glyph is inset from the inline start");
        Check.near((centerExtent - glyphExtent) / 2, inset, 0.01, "center gives equal insets on both sides");
    }

    /**
     * Compares the annotation gap at a hidden position with gaps in the base and visible annotation levels.
     * 숨긴 위치의 주석 공백을 기반 수준 및 보이는 주석의 공백과 비교한다.
     * @param vertical whether the enclosing line is vertical / 바깥 줄이 세로인지 여부
     * @param preserve whether the annotation preserves spaces / 주석이 공백을 보존하는지 여부
     */
    private static void checkHiddenGap(boolean vertical, boolean preserve) {
        String direction = vertical ? "writing-mode:vertical-rl;width:150px;height:220px" : "width:220px";
        String whiteSpace = preserve ? "pre-wrap" : "normal";
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace;" + direction + "'><ruby>"
                + "<rbc><rb id='first'>A</rb> <rb>B</rb> <rb>C</rb> <rb>D</rb></rbc>"
                + "<rtc style='white-space:" + whiteSpace + "'><rt id='a'>1</rt>   <rt id='b'>B</rt>   <rt id='c'>3</rt>   <rt>4</rt></rtc>"
                + "</ruby></div>", 250);
        Document doc = result.getRoot().getNode().getOwnerDocument();
        Node before = doc.getElementById("a").getNextSibling();
        Node after = doc.getElementById("b").getNextSibling();
        Node adjacent = doc.getElementById("c").getNextSibling();
        Check.isTrue(result.getBoxes(doc.getElementById("b")).isEmpty(), "the matching annotation is suppressed");
        Check.isFalse(result.getBoxes(doc.getElementById("first").getNextSibling()).isEmpty(), "the base gap is independent");
        Check.isFalse(result.getBoxes(adjacent).isEmpty(), "visible annotations keep the space between them");
        Check.equal(preserve, !result.getBoxes(before).isEmpty(), "space before the hidden annotation follows its own policy");
        Check.equal(preserve, !result.getBoxes(after).isEmpty(), "space after the hidden annotation follows its own policy");
        if (preserve) {
            LayoutBox gap = result.getBoxes(before).get(0);
            LayoutBox next = result.getBoxes(after).get(0);
            Check.equal(3, gap.getSourceEnd(), "all spaces remain in the source range");
            Check.near(vertical ? gap.getHeight() : gap.getWidth(), vertical ? next.getHeight() : next.getWidth(), 0.01,
                    "preserved gaps have the same extent on both sides");
        }
    }

    /**
     * Verifies synchronized fragments for a base and two annotation levels. 기반과 두 주석 수준의 조각이 함께 배치되는지 확인한다.
     * @param size dimensions and writing mode of the surrounding block / 주변 블록의 치수와 쓰기 모드
     * @param annotationSpace white-space of the second annotation / 둘째 주석의 white-space
     * @param secondReading text of the second annotation / 둘째 주석의 텍스트
     * @param count expected number of each unit's fragments / 각 단위의 예상 조각 수
     */
    private static void checkParallelText(String size, String annotationSpace, String secondReading, int count) {
        LayoutResult result = LayoutTestSupport.layout("<div style='font:20px monospace;" + size + "'><ruby>"
                + "<rb id='base' style='white-space:normal'>alpha bravo final</rb>"
                + "<rtc><rt id='upper' style='white-space:normal;font-size:12px'>read each word</rt></rtc>"
                + "<rtc style='ruby-position:under'><rt id='lower' style='white-space:" + annotationSpace + ";font-size:12px'>"
                + secondReading + "</rt></rtc></ruby></div>", 300);
        List<LayoutBox> bases = result.getBoxes(LayoutTestSupport.box(result, "base").getNode());
        List<LayoutBox> upper = result.getBoxes(LayoutTestSupport.box(result, "upper").getNode());
        List<LayoutBox> lower = result.getBoxes(LayoutTestSupport.box(result, "lower").getNode());
        Check.equal(count, bases.size(), "base fragments in " + size);
        Check.equal(count, upper.size(), "upper fragments match the base");
        Check.equal(count, lower.size(), "lower fragments match the base");
        // 각 줄 조각을 같은 기반 묶음에 붙이고 원본 문자의 범위를 확인한다.
        for (int i = 0; i < count; i++) {
            Check.same(bases.get(i).getParent(), upper.get(i).getParent(), "upper annotation stays with its part of the base");
            Check.same(bases.get(i).getParent(), lower.get(i).getParent(), "lower annotation stays with its part of the base");
        }
        if (count > 1) {
            List<LayoutBox> text = result.getBoxes(bases.get(0).getNode().getFirstChild());
            Check.equal(count, text.size(), "each base word appears once");
            Check.equal("alpha", text.get(0).getText(), "first word stays intact");
            Check.equal(6, text.get(1).getSourceStart(), "middle word retains its source start");
            Check.equal(17, text.get(2).getSourceEnd(), "last word retains its source end");
        }
    }

    /**
     * Compares the same base at the middle and end of a line. 같은 기반을 줄 중간과 끝에서 비교한다.
     * @param ruby the ruby markup / 루비 마크업
     * @param vertical whether to use vertical lines / 세로쓰기 사용 여부
     */
    private static void checkTrailingBase(String ruby, boolean vertical) {
        String wideSize = vertical ? "writing-mode:vertical-rl;width:150px;height:140px" : "width:140px";
        String narrowSize = wideSize.replace("140px", "48px");
        LayoutResult wide = LayoutTestSupport.layout("<div style='font-size:20px;" + wideSize + "'>" + ruby + "</div>", 250);
        LayoutBox one = LayoutTestSupport.box(wide, "one");
        Node raw = one.getNode().getFirstChild();
        LayoutBox fragment = wide.getBoxes(raw).get(0);
        Check.equal("one  ", raw.getNodeValue(), "the original text keeps its two spaces");
        Check.equal("one ", fragment.getText(), "a single space is visible within the line");
        Check.equal(4, fragment.getSourceEnd(), "the visible space comes from the original text range");

        LayoutResult narrow = LayoutTestSupport.layout("<div style='font-size:20px;" + narrowSize + "'>" + ruby + "</div>", 250);
        LayoutBox first = LayoutTestSupport.box(narrow, "one");
        LayoutBox second = LayoutTestSupport.box(narrow, "two");
        Check.isTrue(first.getParent().getParent() != second.getParent().getParent(), "the space allows a wrap between bases");
        LayoutBox trimmed = narrow.getBoxes(first.getNode().getFirstChild()).get(0);
        Check.equal("one", trimmed.getText(), "the line-edge space is removed inside the base");
        Check.equal(3, trimmed.getSourceEnd(), "the trimmed fragment excludes the original space");
        Check.isTrue((vertical ? first.getHeight() : first.getWidth()) < (vertical ? one.getHeight() : one.getWidth()), "the base uses its trimmed size");
    }

    /**
     * Lays out a paired gap with a different white-space value on each level. 각 수준의 white-space 값이 다른 공백 열을 배치한다.
     * @param preserveBase whether the base level keeps spaces / 기반 수준이 공백을 보존하는지 여부
     * @param vertical whether to use vertical lines / 세로쓰기 사용 여부
     */
    private static void checkMixedGap(boolean preserveBase, boolean vertical) {
        String baseSpace = preserveBase ? "pre-wrap" : "normal";
        String annotationSpace = preserveBase ? "normal;font-size:96px" : "pre-wrap";
        String size = vertical ? "writing-mode:vertical-rl;width:150px;height:48px" : "width:48px";
        LayoutResult result = LayoutTestSupport.layout("<div style='font-size:20px;" + size + "'><ruby><rbc style='white-space:"
                + baseSpace + "'><rb id='first'>one</rb>   <rb id='second'>two</rb></rbc><rtc style='white-space:"
                + annotationSpace + "'><rt id='a' style='font-size:10px'>1</rt>   <rt id='b' style='font-size:10px'>2</rt></rtc></ruby></div>", 250);
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox second = LayoutTestSupport.box(result, "second");
        Check.isTrue(first.getParent().getParent() != second.getParent().getParent(), "bases wrap at the shared gap");
        Node baseGap = first.getNode().getNextSibling();
        Node annotationGap = LayoutTestSupport.box(result, "a").getNode().getNextSibling();
        Check.isTrue(result.getBoxes(preserveBase ? annotationGap : baseGap).isEmpty(), "collapsing level loses its gap");
        LayoutBox retained = result.getBoxes(preserveBase ? baseGap : annotationGap).get(0);
        Check.equal("   ", retained.getText(), "preserving level keeps all three spaces");
        Check.equal(3, retained.getSourceEnd(), "the preserved boxes use the entire original gap");
        double advance = vertical ? retained.getHeight() : retained.getWidth();
        LayoutBox column = retained.getParent().getParent().getParent();
        Check.isTrue(advance > 0, "the preserved gap has inline extent");
        Check.near(advance, vertical ? column.getHeight() : column.getWidth(), 0.01, "gap width is remeasured without the collapsed row");
    }

    /**
     * Lays out two columns where both together exceed the line, then compares their containing lines.
     * 한 줄에 두 열이 모두 들어가지 않는 경우를 배치하고 열이 속한 줄을 비교한다.
     * @param left first base text / 첫 기반 텍스트
     * @param right second base text / 둘째 기반 텍스트
     * @param style properties on the ruby container / 루비 컨테이너의 스타일
     * @param wraps expected wrap between the columns / 열 사이에서 줄이 나뉘어야 하는지 여부
     * @param vertical true for a vertical line / 세로 줄인지 여부
     */
    private static void columnWrap(String left, String right, String style, boolean wraps, boolean vertical) {
        String boxStyle = vertical ? "writing-mode:vertical-rl;width:150px;height:40px" : "width:40px";
        LayoutResult result = LayoutTestSupport.layout("<div style='font-size:20px;" + boxStyle + "'><ruby style='" + style + "'>"
                + "<rb id='first'>" + left + "</rb><rt id='a'>read-a</rt><rb id='second'>" + right + "</rb><rt id='b'>read-b</rt></ruby></div>", 250);
        LayoutBox first = LayoutTestSupport.box(result, "first");
        LayoutBox second = LayoutTestSupport.box(result, "second");
        LayoutBox line = first.getParent().getParent();
        Check.same(first.getParent(), LayoutTestSupport.box(result, "a").getParent(), "first reading remains with its base");
        Check.same(second.getParent(), LayoutTestSupport.box(result, "b").getParent(), "second reading remains with its base");
        Check.equal(wraps, line != second.getParent().getParent(), "wrap from " + left + " to " + right + " in " + boxStyle + " under " + style);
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
