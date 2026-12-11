package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.css.cascade.LegacyFixture;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlMarqueeElement;
import org.duckdns.hjow.swingwebpanel.layout.LayoutResult;
import org.duckdns.hjow.swingwebpanel.render.PageRenderer;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests legacy marquee motion against a deterministic clock and CSS pixel edges.
 * 고정 시계와 CSS 픽셀 경계로 이전 marquee 이동을 시험한다. */
public class MarqueeMotionTest {
    /** Creates a suite. / 시험 모음을 만든다. */
    public MarqueeMotionTest() {
    }

    /** Samples pause, hidden layout, resumption and changed timing through the actual DOM and layout.
     * 실제 DOM과 배치에서 일시 정지, 숨김 배치, 재개 및 바뀐 간격을 계산한다. */
    public void testPresentationTracksPlaybackAndLayoutChanges() {
        LegacyFixture fixture = new LegacyFixture();
        try {
            fixture.init("<marquee id=m style='position:absolute;left:10px;top:10px' width=100 height=50 direction=right behavior=alternate"
                    + " scrollamount=10 scrolldelay=5><a id=a href='#link' style='display:block;width:10px;height:10px;background:red'></a></marquee>", "");
            HtmlMarqueeElement element = (HtmlMarqueeElement) fixture.element("m");
            LayoutResult base = fixture.render().getLayout();
            MarqueePresentation presentation = new MarqueePresentation(null);
            LayoutResult first = presentation.update(base, 100);
            Check.equal(160L, presentation.deadline(), "small author delay is clamped");
            Check.equal(first, presentation.update(base, 159), "an early wake returns the same snapshot");
            LayoutResult shifted = presentation.update(base, 160);
            Check.equal(fixture.element("a"), PageRenderer.fromLayout(shifted, null).hitTestDocument(22, 12).getLink(), "link moved 10px right");
            element.stop();
            Check.equal(shifted, presentation.update(base, 1000), "stop preserves the last position");
            Check.equal(MarqueeMotion.NO_FRAME, presentation.deadline(), "no frame during pause");
            element.setAttribute("style", "display:none");
            presentation.update(fixture.render().getLayout(), 2000);
            Check.equal(MarqueeMotion.NO_FRAME, presentation.deadline(), "no frame while hidden");
            element.setAttribute("style", "position:absolute;left:10px;top:10px");
            element.setAttribute("truespeed", "");
            base = fixture.render().getLayout();
            element.start();
            LayoutResult resumed = presentation.update(base, 3000);
            Check.equal(3005L, presentation.deadline(), "trueSpeed uses the reflected interval on resume");
            Check.equal(fixture.element("a"), PageRenderer.fromLayout(resumed, null).hitTestDocument(22, 12).getLink(), "retained position after hidden layout");
            element.setAttribute("direction", "down");
            base = fixture.render().getLayout();
            presentation.update(base, 3005);
            LayoutResult vertical = presentation.update(base, 3010);
            Check.equal(fixture.element("a"), PageRenderer.fromLayout(vertical, null).hitTestDocument(12, 22).getLink(), "new direction moves vertically");
        } finally {
            fixture.dispose();
        }
    }

    /** Checks the first position, frame delay and maximum travel in one frame.
     * 시작 위치, 프레임 간격 및 한 프레임의 최대 거리를 확인한다. */
    public void testScrollStepsUseAtMostOneFrameAtATime() {
        MarqueeMotion motion = new MarqueeMotion();
        motion.configure(null, null, 100, 0, 20);
        Check.equal(MarqueeMotion.Boundary.NONE, motion.advance(0, true, 6, 85, -1), "initial position is not a boundary event");
        Check.equal(100.0, motion.x(), "left scroll starts just outside the right edge");
        Check.equal(0.0, motion.y(), "horizontal on the default axis");
        Check.equal(85L, motion.nextFrame(), "the next frame uses the interval");
        motion.advance(84, true, 6, 85, -1);
        Check.equal(100.0, motion.x(), "no position change before the deadline");
        motion.advance(85, true, 6, 85, -1);
        Check.equal(94.0, motion.x(), "one scroll increment");
        motion.advance(1000, true, 6, 85, -1);
        Check.equal(88.0, motion.x(), "a delayed frame still moves only one increment");
        Check.equal(1085L, motion.nextFrame(), "frame spacing starts from the actual frame");
    }

    /** Distinguishes the ends of scroll and slide and covers all four physical directions.
     * scroll과 slide의 끝을 구분하며 물리 네 방향을 확인한다. */
    public void testDirectionalEndpointsAndContentEdges() {
        MarqueeMotion left = new MarqueeMotion();
        left.configure("scroll", "LEFT", 100, 10, 30);
        left.advance(0, true, 300, 5, 1);
        Check.equal(90.0, left.x(), "starting translation moves the leading edge past the viewport");
        Check.equal(MarqueeMotion.Boundary.FINISH, left.advance(5, true, 300, 5, 1), "single scroll pass ends");
        Check.equal(-10.0, left.x(), "leading edge ends flush left");

        MarqueeMotion right = new MarqueeMotion();
        right.configure("slide", "RIGHT", 100, 0, 20);
        right.advance(0, true, 300, 5, 1);
        Check.equal(-20.0, right.x(), "starts completely before the left edge");
        right.advance(5, true, 300, 5, 1);
        Check.equal(100.0, right.x(), "slide ends with the trailing edge completely outside");

        MarqueeMotion up = new MarqueeMotion();
        up.configure("slide", "up", 100, 0, 20);
        up.advance(0, true, 300, 5, 1);
        Check.equal(100.0, up.y(), "up starts at the bottom edge");
        up.advance(5, true, 300, 5, 1);
        Check.equal(-20.0, up.y(), "up slide finishes entirely above");

        MarqueeMotion down = new MarqueeMotion();
        down.configure("scroll", "down", 100, 0, 20);
        down.advance(0, true, 300, 5, 1);
        Check.equal(-20.0, down.y(), "down starts above the box");
        down.advance(5, true, 300, 5, 1);
        Check.equal(80.0, down.y(), "down scroll finishes with the bottom edge flush");
        Check.isTrue(MarqueeMotion.isVertical("UP") && MarqueeMotion.isVertical("Down"), "vertical direction helper");
        Check.isFalse(MarqueeMotion.isVertical("left"), "horizontal direction helper");
    }

    /** Alternates between flush edges and keeps the endpoint after the finite count.
     * 양쪽 안쪽 경계를 번갈아 움직이며 유한 횟수가 끝나면 끝 위치를 유지한다. */
    public void testFiniteAlternateBouncesAndFinishes() {
        MarqueeMotion motion = new MarqueeMotion();
        motion.configure("alternate", "left", 100, 0, 20);
        motion.advance(0, true, 100, 20, 2);
        Check.equal(80.0, motion.x(), "starts with the right content edge flush");
        Check.equal(MarqueeMotion.Boundary.BOUNCE, motion.advance(20, true, 100, 20, 2), "first edge is a bounce");
        Check.equal(0.0, motion.x(), "left edge is flush at the bounce");
        Check.equal(MarqueeMotion.Boundary.FINISH, motion.advance(40, true, 100, 20, 2), "the next pass finishes");
        Check.equal(80.0, motion.x(), "the second pass reverses");
        Check.equal(MarqueeMotion.NO_FRAME, motion.nextFrame(), "no pending frame remains at completion");
        motion.advance(100, false, 100, 20, 2);
        Check.equal(80.0, motion.x(), "stopping preserves the last visible frame");
    }

    /** Verifies finite restart and ongoing indefinite movement with no boundary event.
     * 유한 재시작 및 경계 이벤트 없이 이어지는 무한 이동을 검증한다. */
    public void testRestartAndIndefiniteAlternate() {
        MarqueeMotion scroll = new MarqueeMotion();
        scroll.configure("scroll", "left", 80, 0, 20);
        scroll.advance(0, true, 100, 5, 2);
        Check.equal(MarqueeMotion.Boundary.RESTART, scroll.advance(5, true, 100, 5, 2), "another pass can start");
        Check.equal(0.0, scroll.x(), "the final position is kept for the frame");
        scroll.advance(10, true, 100, 5, 2);
        Check.equal(80.0, scroll.x(), "the next frame is the new start");
        Check.equal(MarqueeMotion.Boundary.FINISH, scroll.advance(15, true, 100, 5, 2), "second completed pass");

        MarqueeMotion alternate = new MarqueeMotion();
        alternate.configure("alternate", "left", 100, 0, 20);
        alternate.advance(0, true, 100, 5, -1);
        Check.equal(MarqueeMotion.Boundary.NONE, alternate.advance(5, true, 100, 5, -1), "indefinite pass does not fire a boundary event");
        Check.equal(0.0, alternate.x(), "indefinite mode still reaches the far edge");
        alternate.advance(10, true, 100, 5, -1);
        Check.equal(80.0, alternate.x(), "indefinite alternate still reverses");
    }

    /** Keeps position across pause and resize while discarding elapsed suspended time.
     * 일시정지와 크기 변경에서 위치를 유지하며 정지 중 경과 시간은 반영하지 않는다. */
    public void testPauseResumeAndResize() {
        MarqueeMotion motion = new MarqueeMotion();
        motion.configure("scroll", "left", 100, 0, 20);
        motion.advance(0, true, 25, 10, 3);
        motion.advance(10, true, 25, 10, 3);
        motion.advance(100, false, 25, 10, 3);
        Check.equal(75.0, motion.x(), "paused position is unchanged");
        Check.equal(MarqueeMotion.NO_FRAME, motion.nextFrame(), "paused track schedules no frame");
        motion.advance(1000, true, 25, 10, 3);
        Check.equal(75.0, motion.x(), "resuming does not consume the paused interval");
        motion.configure("scroll", "left", 200, 0, 20);
        Check.equal(150.0, motion.x(), "resizing maps the progress to the new distance");
        motion.advance(1010, true, 25, 10, 3);
        Check.equal(125.0, motion.x(), "movement continues in the new geometry");
    }

    /** Keeps a stationary track from requesting repeated frames.
     * 움직이지 않는 트랙이 반복 프레임을 요청하지 않는지 확인한다. */
    public void testZeroDistanceAndZeroTime() {
        MarqueeMotion motion = new MarqueeMotion();
        motion.configure("alternate", "right", 100, 0, 100);
        motion.advance(0, true, 10, 0, -1);
        Check.equal(MarqueeMotion.NO_FRAME, motion.nextFrame(), "equal edges already align");
        motion.configure("alternate", "right", 110, 0, 100);
        motion.advance(0, true, 0, 0, -1);
        Check.equal(MarqueeMotion.NO_FRAME, motion.nextFrame(), "zero amount keeps the same position");
        motion.advance(0, true, 3, 0, -1);
        Check.equal(1L, motion.nextFrame(), "zero delay advances on the next clock tick");
        motion.advance(1, true, 3, 0, -1);
        Check.equal(3.0, motion.x(), "positive amount resumes movement");
    }
}
