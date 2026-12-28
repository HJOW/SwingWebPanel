package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.html.HtmlMarkupSupport;
import org.duckdns.hjow.swingwebpanel.html.HtmlParser;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.net.CookieStore;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.render.CanvasSource;
import org.duckdns.hjow.swingwebpanel.render.DisplayCommand;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Tests that a frame in which only canvas pictures changed keeps the other display commands and looks exactly like a display list that was
 * built completely (plan item P67-04).
 * <p>
 * 캔버스의 그림만 바뀐 프레임이 다른 그림 명령을 유지하며, 전체를 만든 디스플레이 리스트와 똑같이 보이는지 확인하는 시험(계획 항목 P67-04).
 */
public class CanvasListReuseTest {

    /**
     * Width of the viewport.
     * <p>
     * 뷰포트의 너비.
     */
    private static final int W = 300;

    /**
     * Height of the viewport.
     * <p>
     * 뷰포트의 높이.
     */
    private static final int H = 200;

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public CanvasListReuseTest() {
    }

    /**
     * Pictures of canvases that a test sets.
     * <p>
     * 시험이 정하는 캔버스의 그림.
     */
    private static final class Pictures implements CanvasSource {

        /**
         * The picture of every canvas. / 캔버스마다의 그림.
         */
        private final Map<Element, DecodedImage> pictures = new IdentityHashMap<Element, DecodedImage>();

        /**
         * Creates the source without pictures.
         * <p>
         * 그림이 없는 소스를 만든다.
         */
        Pictures() {
        }

        /**
         * Sets a picture whose pixels depend on a number.
         * <p>
         * 화소가 숫자에 따라 달라지는 그림을 정한다.
         *
         * @param canvas the canvas / 캔버스
         * @param seed   the number / 숫자
         */
        void draw(Element canvas, int seed) {
            int[] px = new int[40 * 30];
            // 반투명한 화소도 있는 무늬를 만든다.
            for (int i = 0; i < px.length; i++) {
                px[i] = ((i % 7 == 0 ? 0x80 : 0xFF) << 24) | (seed * 0x3525 + i * 0x010307 & 0xFFFFFF);
            }
            pictures.put(canvas, new DecodedImage(40, 30, px));
        }

        /**
         * Returns the picture.
         * <p>
         * 그림을 반환한다.
         *
         * @param canvas the canvas / 캔버스
         * @return the picture or null / 그림 또는 null
         */
        public DecodedImage getCanvasImage(Element canvas) {
            return pictures.get(canvas);
        }
    }

    /**
     * The page under test.
     * <p>
     * 시험하는 페이지.
     */
    private PagePresentation page;

    /**
     * The pictures of the page.
     * <p>
     * 페이지의 그림.
     */
    private Pictures pictures;

    /**
     * The document of the page.
     * <p>
     * 페이지의 문서.
     */
    private Document doc;

    /**
     * Opens a page.
     * <p>
     * 페이지를 연다.
     *
     * @param body the markup / 마크업
     */
    private void open(String body) {
        doc = Document.createHtmlDocument();
        doc.setMarkupSupport(new HtmlMarkupSupport());
        doc.setUrl("http://example.test/page.html");
        new HtmlParser(doc, "<!doctype html><style>body { margin: 0; background: #eef } canvas { display: block }</style>" + body).run();
        page = new PagePresentation(doc, new PageRequestContext(null), new ResourceFetcher(null, FetchLimits.DEFAULT, null), new CookieStore(),
                new Executor() {
                    /** Runs the work at once. / 작업을 바로 실행한다. */
                    public void execute(Runnable command) {
                        command.run();
                    }
                });
        page.parsingFinished();
        pictures = new Pictures();
        page.setCanvasSource(pictures);
    }

    /**
     * Paints a page.
     * <p>
     * 페이지를 그린다.
     *
     * @param rendered the page / 페이지
     * @return the pixels / 화소
     */
    private static int[] paint(RenderedPage rendered) {
        BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            rendered.paint(g, new Rectangle(0, 0, W, H), 0, 0);
        } finally {
            g.dispose();
        }
        return image.getRGB(0, 0, W, H, null, 0, W);
    }

    /**
     * Counts the commands that two pages share.
     * <p>
     * 두 페이지가 공유하는 명령의 수를 센다.
     *
     * @param a a page / 페이지
     * @param b another page / 다른 페이지
     * @return the number / 수
     */
    private static int shared(RenderedPage a, RenderedPage b) {
        List<DisplayCommand> first = a.getDisplayList().getCommands();
        List<DisplayCommand> second = b.getDisplayList().getCommands();
        int n = 0;
        // 같은 자리에 같은 객체가 있는지 본다.
        for (int i = 0; i < Math.min(first.size(), second.size()); i++) {
            if (first.get(i) == second.get(i)) {
                n++;
            }
        }
        return n;
    }

    /**
     * Changes pictures several times and compares every result with a complete build.
     * <p>
     * 그림을 여러 번 바꾸며 결과를 매번 전체를 만든 결과와 비교한다.
     *
     * @param what     name of the case / 사례 이름
     * @param body     the markup / 마크업
     * @param reusable true if the other commands must be kept / 다른 명령을 유지해야 하면 true
     */
    private void compare(String what, String body, boolean reusable) {
        open(body);
        try {
            List<Element> canvases = new java.util.ArrayList<Element>();
            org.duckdns.hjow.swingwebpanel.dom.ElementCollection found = doc.getElementsByTagName("canvas");
            // 모든 캔버스에 첫 그림을 둔다.
            for (int i = 0; i < found.getLength(); i++) {
                canvases.add(found.item(i));
                pictures.draw(canvases.get(i), i);
            }
            RenderedPage last = page.render(W, H);
            // 캔버스를 하나씩 차례로 바꾸고 마지막에는 모두 바꾼다.
            for (int round = 0; round <= canvases.size(); round++) {
                int[] before = paint(last);
                int changed = 0;
                // 이번 차례의 캔버스에 새 그림을 둔다.
                for (int i = 0; i < canvases.size(); i++) {
                    if (round == i || round == canvases.size()) {
                        pictures.draw(canvases.get(i), 100 * (round + 1) + i);
                        changed++;
                    }
                }
                page.canvasPictureChanged();
                RenderedPage next = page.render(W, H);
                Check.isTrue(next != last, what + ": a new rendering");
                Check.isTrue(next.getLayout() == last.getLayout(), what + ": the same layout");
                if (reusable) {
                    Check.equal(last.getDisplayList().size() - changed, shared(last, next), what + ": shared commands");
                    Check.isTrue(next.getHitTester() == last.getHitTester(), what + ": the same hit tester");
                } else {
                    Check.equal(0, shared(last, next), what + ": built completely");
                }
                Check.isTrue(java.util.Arrays.equals(before, paint(last)), what + ": the published page did not change");
                int[] reused = paint(next);
                Check.isTrue(!java.util.Arrays.equals(before, reused), what + ": the picture changed");
                page.canvasChanged();
                RenderedPage complete = page.render(W, H);
                Check.equal(0, shared(next, complete), what + ": complete build");
                Check.isTrue(java.util.Arrays.equals(paint(complete), reused), what + ": same pixels as a complete build in round " + round);
                last = complete;
            }
            page.canvasPictureChanged();
            Check.equal(reusable, page.render(W, H) == last, what + ": the same page if no shown picture changed");
        } finally {
            page.retire();
        }
    }

    /**
     * Pages whose canvases are painted by their own commands, inside groups of every kind as well.
     * <p>
     * 캔버스를 자신의 명령이 그리는 페이지. 여러 종류의 그룹 안에 있는 경우도 포함한다.
     */
    public void testReusedLists() {
        String canvas = "<canvas width=40 height=30></canvas>";
        compare("two canvases", canvas + "<p>text <b>bold</b></p>" + canvas, true);
        compare("scaled with border", "<canvas width=40 height=30 style='width: 90px; border: 3px dashed red; background: gold'></canvas>", true);
        compare("overlap", "<div style='position: relative'>" + canvas + "<div style='position: absolute; left: 10px; top: 5px; width: 20px;"
                + " height: 90px; background: rgba(0, 200, 0, .5)'></div><canvas width=40 height=30 style='position: absolute; left: 20px; top: 9px;"
                + " z-index: -1'></canvas></div>", true);
        compare("opacity", "<div style='opacity: .5'>" + canvas + "<p>x</p></div>", true);
        compare("transform", "<div style='transform: rotate(20deg) scale(1.5); width: 60px; margin: 40px'>" + canvas + "</div>", true);
        compare("filter", "<div style='filter: blur(2px) invert(1)'>" + canvas + "</div>" + canvas, true);
        compare("backdrop", canvas + "<div style='margin-top: -20px; width: 50px; height: 30px; backdrop-filter: invert(1)'></div>", true);
        compare("blend", "<div style='mix-blend-mode: multiply'>" + canvas + "</div>", true);
        compare("clip", "<div style='width: 25px; height: 25px; overflow: hidden; border-radius: 9px'>" + canvas + "</div>", true);
        compare("mask", "<div style='width: 60px; clip-path: circle(14px at 20px 15px)'>" + canvas + "</div>", true);
        compare("fixed and sticky", "<div style='position: fixed; left: 50px; top: 50px'>" + canvas + "</div><div style='position: sticky; top: 3px'>"
                + canvas + "</div>", true);
        compare("control and picture", canvas + "<input value=abc><button>go</button><svg width=30 height=20><rect width=9 height=9 /></svg>", true);
    }

    /**
     * Pages in which a canvas is part of other commands or time passes in the list are built completely.
     * <p>
     * 캔버스가 다른 명령의 일부이거나 목록 안에 시간이 흐르는 페이지는 전체를 만든다.
     */
    public void testCompleteBuilds() {
        compare("element()", "<canvas id=c width=40 height=30></canvas><div style='width: 90px; height: 60px; background: element(#c)'></div>", false);
        compare("animated SVG", "<canvas width=40 height=30></canvas><svg width=60 height=20><rect width=9 height=9><animate attributeName=x"
                + " from=0 to=50 dur=9000000s /></rect></svg>", false);
    }

    /**
     * A canvas that gets its first picture or loses its picture changes the commands, and an empty canvas does not prevent the reuse.
     * <p>
     * 첫 그림을 얻거나 그림을 잃은 캔버스는 명령을 바꾸며, 빈 캔버스가 있어도 나머지를 다시 쓸 수 있다.
     */
    public void testFirstAndLostPicture() {
        open("<canvas id=a width=40 height=30></canvas><canvas id=b width=40 height=30></canvas><p>text</p>");
        try {
            Element a = doc.getElementById("a");
            Element b = doc.getElementById("b");
            pictures.draw(a, 1);
            RenderedPage first = page.render(W, H);
            pictures.draw(a, 2);
            page.canvasPictureChanged();
            RenderedPage second = page.render(W, H);
            Check.equal(first.getDisplayList().size() - 1, shared(first, second), "reused beside an empty canvas");
            pictures.draw(b, 3);
            page.canvasPictureChanged();
            RenderedPage third = page.render(W, H);
            Check.equal(second.getDisplayList().size() + 1, third.getDisplayList().size(), "a command for the first picture");
            pictures.pictures.remove(a);
            page.canvasPictureChanged();
            RenderedPage fourth = page.render(W, H);
            Check.equal(third.getDisplayList().size() - 1, fourth.getDisplayList().size(), "no command without a picture");
        } finally {
            page.retire();
        }
    }

    /**
     * Other changes in the same frame win over the reuse: a changed DOM, a moved marquee and a general request to paint again.
     * <p>
     * 같은 프레임의 다른 변경이 재사용보다 우선한다: 바뀐 DOM, 움직인 marquee, 일반적인 다시 그리기 요청.
     *
     * @throws Exception if interrupted / 인터럽트되면
     */
    public void testOtherChangesInTheSameFrame() throws Exception {
        open("<canvas id=a width=40 height=30></canvas><p id=p>text</p><marquee scrolldelay=60 scrollamount=5>moving</marquee>");
        try {
            Element a = doc.getElementById("a");
            pictures.draw(a, 1);
            RenderedPage first = page.render(W, H);
            pictures.draw(a, 2);
            page.canvasPictureChanged();
            doc.getElementById("p").setTextContent("changed");
            RenderedPage second = page.render(W, H);
            Check.isTrue(second.getLayout() != first.getLayout(), "the page was laid out again");
            Thread.sleep(200);
            pictures.draw(a, 3);
            page.canvasPictureChanged();
            RenderedPage third = page.render(W, H);
            Check.isTrue(third.getLayout() != second.getLayout(), "the marquee moved");
            Check.equal(0, shared(second, third), "built completely");
            pictures.draw(a, 4);
            page.canvasPictureChanged();
            page.canvasChanged();
            Check.equal(0, shared(third, page.render(W, H)), "a general request builds completely");
        } finally {
            page.retire();
        }
    }
}
