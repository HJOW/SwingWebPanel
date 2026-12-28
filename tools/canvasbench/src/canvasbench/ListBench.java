package canvasbench;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.css.CssEngine;
import org.duckdns.hjow.swingwebpanel.css.media.MediaEnvironment;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.html.HtmlMarkupSupport;
import org.duckdns.hjow.swingwebpanel.html.HtmlParser;
import org.duckdns.hjow.swingwebpanel.layout.LayoutResult;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.render.CanvasSource;
import org.duckdns.hjow.swingwebpanel.render.ImageResource;
import org.duckdns.hjow.swingwebpanel.render.ImageSource;
import org.duckdns.hjow.swingwebpanel.render.PageRenderer;

/**
 * Measures building the whole display list from a retained layout (plan item P67-01).
 * <p>
 * 유지한 배치에서 디스플레이 리스트 전체를 만드는 시간을 잰다(계획 항목 P67-01).
 */
final class ListBench {

    /**
     * Image source that knows the picture of one canvas only.
     * <p>
     * 캔버스 하나의 그림만 아는 이미지 소스.
     */
    private static final class Pictures implements ImageSource, CanvasSource {

        /**
         * The picture of every canvas.
         * <p>
         * 모든 캔버스의 그림.
         */
        private final DecodedImage picture = new DecodedImage(320, 200, new int[320 * 200]);

        /**
         * Creates the source.
         * <p>
         * 소스를 만든다.
         */
        Pictures() {
        }

        /**
         * No page images exist.
         * <p>
         * 페이지 이미지는 없다.
         *
         * @param absoluteUrl address / 주소
         * @return null / null
         */
        public ImageResource getImage(String absoluteUrl) {
            return null;
        }

        /**
         * No media exist.
         * <p>
         * 미디어는 없다.
         *
         * @param absoluteUrl address / 주소
         * @return null / null
         */
        public ImageResource getMedia(String absoluteUrl) {
            return null;
        }

        /**
         * Returns the picture.
         * <p>
         * 그림을 반환한다.
         *
         * @param canvas the canvas / 캔버스
         * @return the picture / 그림
         */
        public DecodedImage getCanvasImage(Element canvas) {
            return picture;
        }
    }

    /**
     * No instances.
     * <p>
     * 인스턴스를 만들지 않는다.
     */
    private ListBench() {
    }

    /**
     * Measures a page of paragraphs with one canvas.
     * <p>
     * 문단과 캔버스 하나가 있는 페이지를 잰다.
     *
     * @param paragraphs number of paragraphs / 문단 수
     * @param runs       number of measured builds / 재는 생성 횟수
     */
    static void run(int paragraphs, int runs) {
        StringBuilder html = new StringBuilder("<!doctype html><body><canvas id=c width=320 height=200></canvas>");
        // 문단을 정해진 수만큼 넣는다.
        for (int i = 0; i < paragraphs; i++) {
            html.append("<p>Paragraph <b>").append(i).append("</b> with some ordinary text.</p>");
        }
        Document doc = Document.createHtmlDocument();
        doc.setMarkupSupport(new HtmlMarkupSupport());
        doc.setUrl("http://example.test/list.html");
        new HtmlParser(doc, html.toString()).run();
        CssEngine css = new CssEngine(doc, null, new MediaEnvironment(800, 600));
        css.loadStyleSheets();
        Pictures images = new Pictures();
        LayoutResult layout = PageRenderer.layout(doc, css, images, 800, 600, null);
        double[] millis = new double[runs];
        int commands = 0;
        // 예열한 뒤 정해진 수만큼 잰다.
        for (int i = -20; i < runs; i++) {
            long begin = System.nanoTime();
            commands = PageRenderer.fromLayout(layout, images).getDisplayList().size();
            if (i >= 0) {
                millis[i] = (System.nanoTime() - begin) / 1000000.0;
            }
        }
        Arrays.sort(millis);
        System.out.println("list|paragraphs=" + paragraphs + "|commands=" + commands + "|median_ms=" + CanvasBench.decimal(millis[runs / 2])
                + "|min_ms=" + CanvasBench.decimal(millis[0]) + "|max_ms=" + CanvasBench.decimal(millis[runs - 1]));
        css.dispose();
    }
}
