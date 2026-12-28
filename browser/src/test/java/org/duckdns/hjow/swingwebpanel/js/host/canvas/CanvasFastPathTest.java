package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.awt.AlphaComposite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Random;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Compares the fast paths of the canvas with the general drawing path pixel by pixel, without any tolerance (plan item P67-03).
 * <p>
 * 캔버스의 빠른 경로를 일반 그리기 경로와 화소 단위로 허용 오차 없이 비교한다(계획 항목 P67-03).
 */
public class CanvasFastPathTest {

    /**
     * Width of the compared surfaces.
     * <p>
     * 비교하는 캔버스의 너비.
     */
    private static final int W = 90;

    /**
     * Height of the compared surfaces.
     * <p>
     * 비교하는 캔버스의 높이.
     */
    private static final int H = 70;

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public CanvasFastPathTest() {
    }

    /**
     * Creates a surface whose pixels have many colors and alpha values.
     * <p>
     * 여러 색과 알파 값의 화소가 있는 캔버스를 만든다.
     *
     * @param opaque true for a surface without an alpha channel / 알파 채널이 없는 캔버스이면 true
     * @return the context / 컨텍스트
     */
    private static Context2D painted(boolean opaque) {
        CanvasSurface s = new CanvasSurface(W, H, null);
        Context2D c = s.getContext();
        s.setOpaque(opaque);
        c.putImageData(noise(W, H, 5), W, H, 0, 0, 0, 0, W, H);
        return c;
    }

    /**
     * Creates RGBA bytes of a picture with opaque, transparent and translucent pixels.
     * <p>
     * 불투명, 투명, 반투명 화소가 있는 그림의 RGBA 바이트를 만든다.
     *
     * @param w    width / 너비
     * @param h    height / 높이
     * @param seed the random seed / 난수 씨앗
     * @return the bytes / 바이트
     */
    private static byte[] noise(int w, int h, long seed) {
        byte[] data = new byte[w * h * 4];
        Random random = new Random(seed);
        random.nextBytes(data);
        // 화소의 약 2/3 는 완전히 불투명하거나 투명하게 만든다.
        for (int i = 3; i < data.length; i += 4) {
            int kind = random.nextInt(3);
            data[i] = kind == 0 ? (byte) 255 : kind == 1 ? 0 : data[i];
        }
        return data;
    }

    /**
     * Creates a source picture.
     * <p>
     * 원본 그림을 만든다.
     *
     * @param w    width / 너비
     * @param h    height / 높이
     * @param seed the random seed / 난수 씨앗
     * @return the picture / 그림
     */
    private static CanvasImage picture(int w, int h, long seed) {
        CanvasSurface s = new CanvasSurface(w, h, null);
        s.getContext().putImageData(noise(w, h, seed), w, h, 0, 0, 0, 0, w, h);
        return s.image(true);
    }

    /**
     * Returns the pixels of a context as the page sees them.
     * <p>
     * 페이지가 보는 컨텍스트의 화소를 반환한다.
     *
     * @param c the context / 컨텍스트
     * @return a copy of the pixels / 화소의 복사본
     */
    private static int[] pixels(Context2D c) {
        return c.getSurface().image(true).getPixels();
    }

    /**
     * Compares two pixel arrays and names the first difference.
     * <p>
     * 두 화소 배열을 비교하고 첫 차이를 알린다.
     *
     * @param expected the pixels of the general path / 일반 경로의 화소
     * @param actual   the pixels of the fast path / 빠른 경로의 화소
     * @param what     what was drawn / 그린 것
     */
    private static void same(int[] expected, int[] actual, String what) {
        if (Arrays.equals(expected, actual)) {
            return;
        }
        // 처음 다른 화소를 찾아 알린다.
        for (int i = 0; i < expected.length; i++) {
            if (expected[i] != actual[i]) {
                Check.equal(Integer.toHexString(expected[i]), Integer.toHexString(actual[i]), what + " at " + i % W + "," + i / W);
            }
        }
        Check.equal(expected.length, actual.length, what);
    }

    /**
     * Applies one of the numbered drawing states. State 0 to 9 allow the fast paths for suitable rectangles, the others do not.
     * <p>
     * 번호가 붙은 그리기 상태 중 하나를 적용한다. 0~9 는 알맞은 사각형에 빠른 경로를 허용하고 나머지는 허용하지 않는다.
     *
     * @param c the context / 컨텍스트
     * @param n the number / 번호
     */
    private static void state(Context2D c, int n) {
        switch (n) {
        case 1:
            c.translate(7, -3);
            break;
        case 2:
            c.translate(80, 60);
            c.scale(-1, -1);
            break;
        case 3:
            c.scale(2, 0.5);
            break;
        case 4:
            c.beginPath();
            c.rect(10, 8, 40, 30);
            c.clip(false);
            break;
        case 5:
            c.beginPath();
            c.rect(200, 200, 5, 5);
            c.clip(false);
            break;
        case 6:
            c.translate(5, 5);
            c.beginPath();
            c.rect(-20, 3, 300, 300);
            c.clip(true);
            break;
        case 7:
            c.setShadowColor(0xFF000000);
            break;
        case 8:
            c.translate(0.5, 0.25);
            break;
        case 9:
            c.scale(0, 1);
            break;
        case 10:
            c.rotate(0.3);
            break;
        case 11:
            c.rotate(Math.PI / 2);
            break;
        case 12:
            c.beginPath();
            c.arc(40, 30, 25, 0, 7, false);
            c.clip(false);
            break;
        case 13:
            c.setGlobalAlpha(0.5);
            break;
        case 14:
            c.setShadowColor(0x80203040);
            c.setShadowBlur(4);
            c.setShadowOffsetX(3);
            break;
        case 15:
            c.setFilter("blur(1px)");
            break;
        case 16:
            c.setGlobalCompositeOperation("copy");
            break;
        case 17:
            c.setGlobalCompositeOperation("multiply");
            break;
        case 18:
            c.setGlobalCompositeOperation("destination-out");
            break;
        case 19:
            c.setGlobalCompositeOperation("lighter");
            break;
        default:
            break;
        }
    }

    /**
     * Number of states of {@link #state(Context2D, int)}.
     * <p>
     * {@link #state(Context2D, int)} 의 상태 수.
     */
    private static final int STATES = 20;

    /**
     * Rectangles with whole, fractional, negative, empty and distant edges.
     * <p>
     * 정수, 소수, 음수, 빈, 먼 변을 가진 사각형들.
     */
    private static final double[][] RECTS = { { 3, 4, 20, 15 }, { 0, 0, W, H }, { -10, -10, 30, 25 }, { 60, 50, 100, 100 }, { 40, 30, -20, -10 },
        { 5.5, 6, 10, 10 }, { 5, 6.25, 10.5, 10 }, { 12, 12, 1, 1 }, { 12, 12, 0.5, 7 }, { 1000, 1000, 5, 5 }, { -30000, 10, 60000, 5 },
        { -1e7, 20, 2e7, 5 }, { 1.0000001, 2, 9, 9 }, { 30, 40, 6, 0.0001 } };

    /**
     * <code>fillRect</code> paints the same pixels as filling a path with the same rectangle.
     * <p>
     * <code>fillRect</code> 는 같은 사각형의 경로를 채우는 것과 같은 화소를 칠한다.
     */
    public void testFillRect() {
        int[] colors = { 0xFF3366CC, 0x80FF2010, 0x01FFFFFF, 0x00123456 };
        // 상태, 사각형, 색의 모든 조합을 두 경로로 그린다.
        for (int n = 0; n < STATES; n++) {
            // 사각형마다 비교한다.
            for (int r = 0; r < RECTS.length; r++) {
                // 색마다 새 캔버스 한 쌍을 쓴다.
                for (int k = 0; k < colors.length; k++) {
                    double[] b = RECTS[r];
                    Context2D fast = painted(k == 1);
                    Context2D slow = painted(k == 1);
                    fast.setFillStyle(Integer.valueOf(colors[k]));
                    slow.setFillStyle(Integer.valueOf(colors[k]));
                    state(fast, n);
                    state(slow, n);
                    fast.fillRect(b[0], b[1], b[2], b[3]);
                    slow.beginPath();
                    slow.rect(b[0], b[1], b[2], b[3]);
                    slow.fill(false);
                    same(pixels(slow), pixels(fast), "fillRect state " + n + " rectangle " + r + " color " + k);
                }
            }
        }
    }

    /**
     * <code>clearRect</code> clears the same pixels as on a canvas with a hit region, which always uses the general path.
     * <p>
     * <code>clearRect</code> 는 항상 일반 경로를 쓰는, 히트 영역이 있는 캔버스에서와 같은 화소를 지운다.
     */
    public void testClearRect() {
        Document doc = Document.createHtmlDocument();
        // 상태와 사각형의 모든 조합을 두 경로로 지운다.
        for (int n = 0; n < STATES; n++) {
            for (int r = 0; r < RECTS.length; r++) {
                double[] b = RECTS[r];
                Context2D fast = painted(false);
                Context2D slow = painted(false);
                slow.getSurface().setOwner(doc.createElement("canvas"));
                slow.beginPath();
                slow.rect(0, 0, W, H);
                slow.addHitRegion("all", null);
                state(fast, n);
                state(slow, n);
                fast.clearRect(b[0], b[1], b[2], b[3]);
                slow.clearRect(b[0], b[1], b[2], b[3]);
                same(pixels(slow), pixels(fast), "clearRect state " + n + " rectangle " + r);
            }
        }
    }

    /**
     * Draws an image directly with Java2D the way the general path does.
     * <p>
     * 일반 경로가 하는 방식대로 Java2D 로 이미지를 직접 그린다.
     *
     * @param c   the context that gives the background pixels / 배경 화소를 주는 컨텍스트
     * @param img the image / 이미지
     * @param a   source and destination rectangles / 원본과 대상 사각형
     * @param tx  horizontal translation / 가로 이동
     * @param ty  vertical translation / 세로 이동
     * @param clip the clip or null / 클립 또는 null
     * @return the pixels / 화소
     */
    private static int[] reference(Context2D c, CanvasImage img, double[] a, double tx, double ty, Rectangle clip) {
        CanvasBitmap bm = new CanvasBitmap(W, H);
        System.arraycopy(pixels(c), 0, bm.pixels(), 0, W * H);
        BufferedImage bi = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        bi.setRGB(0, 0, img.getWidth(), img.getHeight(), img.getPixels(), 0, img.getWidth());
        Graphics2D g = bm.graphics();
        g.setClip(clip);
        g.setComposite(AlphaComposite.SrcOver);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        double sx0 = Math.max(0, a[0]);
        double sy0 = Math.max(0, a[1]);
        double sx1 = Math.min(img.getWidth(), a[0] + a[2]);
        double sy1 = Math.min(img.getHeight(), a[1] + a[3]);
        if (sx0 < sx1 && sy0 < sy1) {
            AffineTransform t = AffineTransform.getTranslateInstance(tx, ty);
            t.translate(a[4], a[5]);
            t.scale(a[6] / a[2], a[7] / a[3]);
            t.translate(-a[0], -a[1]);
            g.clip(t.createTransformedShape(new Rectangle2D.Double(sx0, sy0, sx1 - sx0, sy1 - sy0)));
            g.drawImage(bi, t, null);
        }
        return bm.pixels();
    }

    /**
     * Unscaled images at whole positions are copied exactly like the general path draws them; other positions and sizes keep
     * the general path.
     * <p>
     * 정수 위치의 크기 변화 없는 이미지는 일반 경로가 그리는 것과 똑같이 복사된다. 다른 위치와 크기는 일반 경로를 유지한다.
     */
    public void testDrawImage() {
        CanvasImage img = picture(32, 24, 11);
        double[][] places = { { 0, 0, 32, 24, 10, 10, 32, 24 }, { 0, 0, 32, 24, -9, -5, 32, 24 }, { 0, 0, 32, 24, 70, 60, 32, 24 },
            { 8, 4, 16, 12, 20, 20, 16, 12 }, { -4, -6, 20, 20, 30, 15, 20, 20 }, { 20, 10, 40, 40, 5, 40, 40, 40 }, { 0, 0, 32, 24, 300, 0, 32, 24 },
            { 0, 0, 32, 24, 10.5, 10, 32, 24 }, { 0, 0, 32, 24, 10, 10, 48, 36 }, { 0.5, 0, 16, 12, 10.5, 10, 16, 12 },
            { 0, 0, 32, 24, 10, 10, 32, 23 } };
        Rectangle[] clips = { null, new Rectangle(15, 12, 30, 9), new Rectangle(80, 0, 1, 70) };
        // 위치, 이동, 클립의 모든 조합을 Java2D 로 직접 그린 결과와 비교한다.
        for (int p = 0; p < places.length; p++) {
            for (int shift = 0; shift < 3; shift++) {
                // 클립마다 새 캔버스에 그린다.
                for (int k = 0; k < clips.length; k++) {
                    double[] a = places[p];
                    Context2D c = painted(false);
                    if (clips[k] != null) {
                        c.beginPath();
                        c.rect(clips[k].x, clips[k].y, clips[k].width, clips[k].height);
                        c.clip(false);
                    }
                    double tx = shift == 0 ? 0 : shift == 1 ? 6 : 0.25;
                    double ty = shift == 0 ? 0 : -4;
                    c.translate(tx, ty);
                    int[] expected = reference(c, img, a, tx, ty, clips[k]);
                    c.drawImage(img, a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7]);
                    same(expected, pixels(c), "drawImage place " + p + " shift " + shift + " clip " + k);
                }
            }
        }
    }

    /**
     * An image drawn with alpha, a mask clip, a shadow, a filter or another operator does not use the copy, and a canvas can be
     * drawn onto itself.
     * <p>
     * 알파, 마스크 클립, 그림자, 필터, 다른 연산자로 그리는 이미지는 복사를 쓰지 않으며, 캔버스를 자기 자신에 그릴 수 있다.
     */
    public void testDrawImageStatesAndSelf() {
        CanvasImage img = picture(32, 24, 12);
        // 빠른 경로를 막는 상태마다, 소수 위치의 이동을 상쇄해 일반 경로를 강제한 결과와 비교한다.
        for (int n = 12; n < STATES; n++) {
            Context2D plain = painted(false);
            Context2D split = painted(false);
            state(plain, n);
            state(split, n);
            plain.drawImage(img, 0, 0, 32, 24, 10, 10, 32, 24);
            split.scale(0.5, 0.5);
            split.drawImage(img, 0, 0, 32, 24, 20, 20, 64, 48);
            same(pixels(split), pixels(plain), "state " + n);
        }
        Context2D c = painted(false);
        int[] before = pixels(c);
        c.setFillStyle(Integer.valueOf(0xFFFFFFFF));
        c.fillRect(0, 0, W, H);
        c.putImageData(noise(W, H, 5), W, H, 0, 0, 0, 0, W, H);
        CanvasImage self = c.getSurface().image(true);
        int[] expected = reference(c, self, new double[] { 0, 0, W, H, 3, 2, W, H }, 0, 0, null);
        c.drawImage(self, 0, 0, W, H, 3, 2, W, H);
        same(expected, pixels(c), "a canvas drawn onto itself");
        Check.isTrue(!Arrays.equals(before, pixels(c)), "the picture moved");
    }

    /**
     * A source canvas that changes after it was drawn once is drawn with its new pixels, after a resize as well, and its taint is kept.
     * <p>
     * 한 번 그린 뒤 바뀐 원본 캔버스는 새 화소로 그려지며 크기를 바꾼 뒤에도 그렇다. 오염 표시도 유지된다.
     */
    public void testChangingSource() {
        CanvasSurface source = new CanvasSurface(8, 8, null);
        Context2D sc = source.getContext();
        Context2D c = new CanvasSurface(20, 20, null).getContext();
        sc.setFillStyle(Integer.valueOf(0xFFFF0000));
        sc.fillRect(0, 0, 8, 8);
        c.drawImage(source.image(false), 0, 0, 8, 8, 0, 0, 8, 8);
        Check.equal(0xFFFF0000, pixels(c)[0], "first color");
        Check.isTrue(source.image(false) == source.image(false), "the view is reused");
        sc.setFillStyle(Integer.valueOf(0xFF00FF00));
        sc.fillRect(0, 0, 4, 8);
        c.drawImage(source.image(false), 0, 0, 8, 8, 0, 0, 8, 8);
        Check.equal(0xFF00FF00, pixels(c)[0], "second color");
        Check.equal(0xFFFF0000, pixels(c)[5], "unchanged part");
        source.resize(4, 4);
        source.getContext().setFillStyle(Integer.valueOf(0xFF0000FF));
        source.getContext().fillRect(0, 0, 4, 4);
        c.drawImage(source.image(false), 0, 0, 4, 4, 0, 0, 4, 4);
        Check.equal(0xFF0000FF, pixels(c)[0], "after a resize");
        source.getContext().drawImage(new CanvasImage(1, 1, new int[] { -1 }, false), 0, 0, 1, 1, 0, 0, 1, 1);
        Check.equal(false, source.image(false).isOriginClean(), "the view of a tainted canvas is tainted");
        Check.equal(true, c.getSurface().isOriginClean(), "the target is clean until the tainted canvas is drawn");
        c.drawImage(source.image(false), 0, 0, 1, 1, 0, 0, 1, 1);
        Check.equal(false, c.getSurface().isOriginClean(), "the copy taints the target");
    }

    /**
     * Applies a numbered combination of the text attributes.
     * <p>
     * 텍스트 속성의 번호 붙은 조합을 적용한다.
     *
     * @param c the context / 컨텍스트
     * @param n the number / 번호
     */
    private static void textState(Context2D c, int n) {
        String[] fonts = { "10px sans-serif", "14px serif", "bold 14px serif", "italic 14px monospace" };
        String[] aligns = { "start", "center", "right", "end", "left" };
        String[] baselines = { "alphabetic", "top", "middle", "bottom", "hanging", "ideographic" };
        c.setFont(c.parseFont(fonts[n % fonts.length]));
        c.setTextAlign(aligns[n % aligns.length]);
        c.setTextBaseline(baselines[n % baselines.length]);
        c.setDirection(n % 7 == 3 ? "rtl" : "ltr");
        c.setLetterSpacing(n % 9 == 4 ? "2px" : "0px");
        c.setWordSpacing(n % 11 == 5 ? "0.5em" : "0px");
        c.setFontKerning(n % 13 == 6 ? "normal" : "auto");
    }

    /**
     * Texts drawn repeatedly with changing attributes look and measure like in a new context that has nothing cached.
     * <p>
     * 속성을 바꿔 가며 되풀이해 그린 텍스트는 캐시가 빈 새 컨텍스트에서와 같은 모양과 치수를 가진다.
     */
    public void testTextCache() {
        String[] texts = { "Score: 1234", "two words", "\uD55C\uAE00 text", "", "a\tb", "\uD83D\uDE00!", "e\u0301", "\u0645\u0631\u062D" };
        double[] widths = { Double.NaN, 25, 500 };
        CanvasSurface used = new CanvasSurface(W, H, null);
        Context2D c = used.getContext();
        // 조합을 두 바퀴 돌아 두 번째에는 캐시에 있는 배치를 쓴다.
        for (int round = 0; round < 2; round++) {
            // 속성 조합마다 새 컨텍스트와 비교한다.
            for (int n = 0; n < 160; n++) {
                String text = texts[n % texts.length];
                double width = widths[n % widths.length];
                CanvasSurface fresh = new CanvasSurface(W, H, null);
                Context2D f = fresh.getContext();
                textState(c, n);
                textState(f, n);
                c.clearRect(0, 0, W, H);
                c.fillText(text, 45, 30, width);
                f.fillText(text, 45, 30, width);
                same(pixels(f), pixels(c), "text " + n + " round " + round);
                Check.equal(f.measureText(text).getWidth(), c.measureText(text).getWidth(), "width of text " + n);
            }
        }
    }

    /**
     * The outline joined from kept glyph outlines has exactly the segments and coordinates of the outline of the glyph vector.
     * <p>
     * 보관한 글리프 윤곽을 이어 붙인 윤곽은 글리프 벡터의 윤곽과 구간, 좌표가 정확히 같다.
     */
    public void testGlyphOutlines() {
        GlyphShapes shapes = new GlyphShapes();
        String[] names = { "SansSerif", "Serif", "Monospaced", "Dialog" };
        String[] texts = { "Score: 1234", "two  words", "\uD55C\uAE00 text", "AVAVA To", "\uD83D\uDE00!", "e\u0301", "1111111" };
        // 글꼴마다 확인한다.
        for (int f = 0; f < names.length; f++) {
            // 정수가 아닌 크기도 쓴다.
            for (float size = 7.3f; size < 60; size *= 1.7f) {
                Font font = new Font(names[f], f % 2 == 0 ? Font.PLAIN : Font.BOLD | Font.ITALIC, 12).deriveFont(size);
                // 두 번째 바퀴에는 보관한 윤곽을 쓴다.
                for (int n = 0; n < texts.length * 2; n++) {
                    String text = texts[n % texts.length] + n % texts.length;
                    GlyphVector gv = font.createGlyphVector(CanvasText.FRC, text);
                    samePath(gv.getOutline(0f, 0f), shapes.outline(font, gv), names[f] + " " + size + " " + text);
                }
            }
        }
        Check.equal(GlyphShapes.MAX_GLYPHS, shapes.size(), "number of outlines");
    }

    /**
     * Compares two outlines segment by segment without a tolerance.
     * <p>
     * 두 윤곽을 허용 오차 없이 구간마다 비교한다.
     *
     * @param expected the expected outline / 기대하는 윤곽
     * @param actual   the outline to check / 확인할 윤곽
     * @param label    what is compared / 비교하는 것
     */
    private static void samePath(Shape expected, Shape actual, String label) {
        PathIterator a = expected.getPathIterator(null);
        PathIterator b = actual.getPathIterator(null);
        Check.equal(a.getWindingRule(), b.getWindingRule(), "winding rule of " + label);
        double[] p = new double[6];
        double[] q = new double[6];
        // 두 윤곽을 함께 끝까지 읽는다.
        for (; !a.isDone() && !b.isDone(); a.next(), b.next()) {
            Arrays.fill(p, 0);
            Arrays.fill(q, 0);
            Check.equal(a.currentSegment(p), b.currentSegment(q), "segment of " + label);
            Check.isTrue(Arrays.equals(p, q), "coordinates of " + label);
        }
        Check.isTrue(a.isDone() && b.isDone(), "length of " + label);
    }

    /**
     * The text cache keeps a limited number of entries and drops the oldest ones.
     * <p>
     * 텍스트 캐시는 제한된 수의 항목을 보관하고 가장 오래된 것부터 버린다.
     */
    public void testTextCacheLimits() {
        TextCache cache = new TextCache();
        DrawState s = new DrawState(cache.font(CanvasFont.DEFAULT, 16));
        // 한도보다 많은 서로 다른 텍스트를 배치한다.
        for (int i = 0; i < TextCache.MAX_LAYOUTS * 2; i++) {
            cache.layout("text " + i, s, Double.NaN);
        }
        Check.equal(TextCache.MAX_LAYOUTS, cache.layoutCount(), "number of layouts");
        CanvasText.Laid last = cache.layout("text " + (TextCache.MAX_LAYOUTS * 2 - 1), s, Double.NaN);
        Check.isTrue(last == cache.layout("text " + (TextCache.MAX_LAYOUTS * 2 - 1), s, Double.NaN), "the layout is reused");
        char[] large = new char[TextCache.MAX_TEXT];
        Arrays.fill(large, 'x');
        // 긴 텍스트는 글자 수 한도에 먼저 닿는다.
        for (int i = 0; i < 40; i++) {
            large[0] = (char) ('A' + i);
            cache.layout(new String(large), s, Double.NaN);
        }
        Check.equal(TextCache.MAX_CHARS / TextCache.MAX_TEXT, cache.layoutCount(), "number of long layouts");
        int count = cache.layoutCount();
        cache.layout(new String(large) + "y", s, Double.NaN);
        Check.equal(count, cache.layoutCount(), "a longer text is not kept");
        // 한도보다 많은 글꼴을 해석한다.
        for (int i = 1; i < TextCache.MAX_FONTS * 2; i++) {
            cache.font(i + "px serif", 16);
        }
        Check.equal(TextCache.MAX_FONTS, cache.fontCount(), "number of fonts");
        Check.isTrue(cache.font("12em serif", 10) != cache.font("12em serif", 20), "the element size is part of the key");
        Check.equal(null, cache.font("no font", 16), "an invalid font");
    }

    /**
     * Compositing gives the same pixel as the reference formulas for every operator, all pairs of alpha values and random colors, and
     * source-over keeps an opaque source and any source on a transparent pixel.
     * <p>
     * 합성은 모든 연산자, 모든 알파 값 쌍, 무작위 색에 대해 기준 식과 같은 화소를 주며, source-over 는 불투명한 원본과 투명한 화소 위의 원본을
     * 그대로 둔다.
     */
    public void testComposites() {
        Random random = new Random(67);
        // 연산자마다 두 알파 값의 모든 쌍을 무작위 색으로 계산한다.
        for (int op = 0; op < 26; op++) {
            // 원본의 알파 값.
            for (int as = 0; as < 256; as++) {
                // 대상의 알파 값.
                for (int ab = 0; ab < 256; ab++) {
                    int src = (as << 24) | (random.nextInt() & 0xFFFFFF);
                    int dst = (ab << 24) | (random.nextInt() & 0xFFFFFF);
                    int expected = ReferenceComposites.apply(op, src, dst);
                    int actual = Composites.apply(op, src, dst);
                    if (expected != actual) {
                        Check.equal(Integer.toHexString(expected), Integer.toHexString(actual), Composites.name(op) + " of "
                                + Integer.toHexString(src) + " on " + Integer.toHexString(dst));
                    }
                }
            }
        }
        // 투명한 대상 위의 경로를 모든 연산자, 알파, 채널 값으로 확인한다.
        for (int op = 0; op < 26; op++) {
            // 원본의 알파와 채널 값의 모든 쌍.
            for (int n = 0; n < 65536; n++) {
                int src = (n >> 8 << 24) | (n & 0xFF) * 0x010101;
                if (ReferenceComposites.apply(op, src, 0x00345678) != Composites.apply(op, src, 0x00345678)) {
                    Check.isTrue(false, Composites.name(op) + " of " + Integer.toHexString(src) + " on a transparent pixel");
                }
            }
        }
        int[] integer = { Composites.SOURCE_OVER, Composites.parse("lighter"), Composites.parse("multiply") };
        // 정수로 계산하는 세 연산자를 원본 알파, 원본 채널, 대상 채널의 모든 조합으로 확인한다. 채널 세 개에 서로 다른 대상 값을 넣는다.
        for (int n = 0; n < 65536; n++) {
            int src = (n >> 8 << 24) | (n & 0xFF) * 0x010101;
            // 대상 채널 값을 세 개씩 묶는다.
            for (int d = 0; d < 256; d += 3) {
                int dst = 0xFF000000 | d << 16 | Math.min(255, d + 1) << 8 | Math.min(255, d + 2);
                // 연산자마다 비교한다.
                for (int k = 0; k < integer.length; k++) {
                    if (ReferenceComposites.apply(integer[k], src, dst) != Composites.apply(integer[k], src, dst)) {
                        Check.isTrue(false, Composites.name(integer[k]) + " of " + Integer.toHexString(src) + " on " + Integer.toHexString(dst));
                    }
                }
            }
        }
        int[] levels = { 0, 1, 128, 255 };
        // 채널 값이 같은 색이 많이 나오도록 네 값만 써서 채도와 휘도를 섞는 모드까지 모든 연산자를 확인한다.
        for (int op = 0; op < 26; op++) {
            // 원본과 대상의 채널 여섯 개를 두 비트씩 정한다.
            for (int n = 0; n < 4096; n++) {
                int src = 0xC0000000 | levels[n & 3] << 16 | levels[n >> 2 & 3] << 8 | levels[n >> 4 & 3];
                int dst = 0xE0000000 | levels[n >> 6 & 3] << 16 | levels[n >> 8 & 3] << 8 | levels[n >> 10 & 3];
                Check.equal(ReferenceComposites.apply(op, src, dst), Composites.apply(op, src, dst), Composites.name(op) + " of pair " + n);
            }
        }
        // 회색의 모든 채널 값과 알파 값으로 원본이 그대로 남는지 확인한다.
        for (int v = 0; v < 256; v++) {
            int grey = v * 0x010101;
            // 완전히 투명한 경우를 뺀 알파 값.
            for (int a = 1; a < 256; a++) {
                Check.equal((a << 24) | grey, ReferenceComposites.apply(0, (a << 24) | grey, 0x00FFFFFF), "on a transparent pixel");
                Check.equal(0xFF000000 | grey, ReferenceComposites.apply(0, 0xFF000000 | grey, (a << 24) | 0x123456), "opaque source");
            }
        }
    }

    /**
     * The shadow blur gives the same values as the reference, bit by bit.
     * <p>
     * 그림자 번짐은 기준과 비트 단위로 같은 값을 준다.
     */
    public void testShadowBlur() {
        Random random = new Random(68);
        double[] blurs = { 0.3, 1, 3, 7.5, 20 };
        // 크기와 번짐이 다른 배열을 두 방법으로 계산한다.
        for (int n = 0; n < 60; n++) {
            int w = 1 + random.nextInt(50);
            int h = 1 + random.nextInt(40);
            float[] a = new float[w * h];
            // 일부 화소에만 값을 넣어 빈 행과 빈 열도 만든다.
            for (int i = 0; n % 6 != 0 && i < a.length; i++) {
                a[i] = i / w % 5 == 0 || random.nextInt(4) == 0 ? 0 : random.nextInt(256);
            }
            float[] b = a.clone();
            ReferenceShadowBlur.blur(a, w, h, blurs[n % blurs.length]);
            ShadowBlur.blur(b, w, h, blurs[n % blurs.length]);
            Check.isTrue(Arrays.equals(a, b), "blur " + n + " of " + w + "x" + h);
        }
    }

    /**
     * Pixel data is read and written in whole rows only where the rectangles overlap the bitmap.
     * <p>
     * 화소 데이터는 사각형이 비트맵과 겹치는 곳에서만 행 단위로 읽고 쓴다.
     */
    public void testPixelData() {
        int max = Integer.MAX_VALUE;
        int min = Integer.MIN_VALUE;
        Context2D c = painted(false);
        int[] px = pixels(c);
        int[][] reads = { { 0, 0, W, H }, { -5, -7, 20, 20 }, { 80, 60, 30, 30 }, { 200, 5, 4, 4 }, { 5, -200, 4, 4 }, { 30, 30, -10, -20 },
            { max, max, 3, 3 }, { min, min, 3, 3 }, { min, 2, 3, 3 }, { -2, 10, W + 4, 1 } };
        // 읽는 영역마다 화소 하나씩 확인한다.
        for (int r = 0; r < reads.length; r++) {
            int x = reads[r][2] < 0 ? reads[r][0] + reads[r][2] : reads[r][0];
            int y = reads[r][3] < 0 ? reads[r][1] + reads[r][3] : reads[r][1];
            Context2D.RawImage raw = c.getImageData(reads[r][0], reads[r][1], reads[r][2], reads[r][3]);
            // 결과의 화소마다 비트맵의 화소나 투명한 검정과 비교한다.
            for (int i = 0; i < raw.width * raw.height; i++) {
                long bx = (long) x + i % raw.width;
                long by = (long) y + i / raw.width;
                int p = bx >= 0 && by >= 0 && bx < W && by < H ? px[(int) (by * W + bx)] : 0;
                int got = ((raw.data[i * 4 + 3] & 0xFF) << 24) | ((raw.data[i * 4] & 0xFF) << 16) | ((raw.data[i * 4 + 1] & 0xFF) << 8)
                        | (raw.data[i * 4 + 2] & 0xFF);
                Check.equal(p, got, "read " + r + " pixel " + i);
            }
        }
        byte[] data = noise(20, 15, 9);
        int[][] writes = { { 5, 6, 0, 0, 20, 15 }, { -7, -3, 0, 0, 20, 15 }, { 80, 60, 0, 0, 20, 15 }, { 10, 10, 5, 5, 6, 6 }, { 10, 10, 15, 12, -6, -6 },
            { 10, 10, -5, -5, 9, 9 }, { max, 0, 0, 0, 20, 15 }, { min, min, 0, 0, 20, 15 }, { 0, 0, max, max, 5, 5 }, { 0, 0, 0, 0, max, max } };
        // 쓰는 영역마다 화소 하나씩 확인한다.
        for (int n = 0; n < writes.length; n++) {
            int[] v = writes[n];
            Context2D t = painted(false);
            int[] expected = pixels(t);
            long x0 = v[4] < 0 ? (long) v[2] + v[4] : v[2];
            long y0 = v[5] < 0 ? (long) v[3] + v[5] : v[3];
            // 변경 사각형 안의 이미지 화소를 하나씩 옮긴 기대 결과를 만든다.
            for (int i = 0; i < 20 * 15; i++) {
                int ix = i % 20;
                int iy = i / 20;
                long bx = (long) v[0] + ix;
                long by = (long) v[1] + iy;
                if (ix >= x0 && iy >= y0 && ix < x0 + Math.abs((long) v[4]) && iy < y0 + Math.abs((long) v[5]) && bx >= 0 && by >= 0 && bx < W
                        && by < H) {
                    expected[(int) (by * W + bx)] = ((data[i * 4 + 3] & 0xFF) << 24) | ((data[i * 4] & 0xFF) << 16) | ((data[i * 4 + 1] & 0xFF) << 8)
                            | (data[i * 4 + 2] & 0xFF);
                }
            }
            t.putImageData(data, 20, 15, v[0], v[1], v[2], v[3], v[4], v[5]);
            same(expected, pixels(t), "write " + n);
        }
    }
}
