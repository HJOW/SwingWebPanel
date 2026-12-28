package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.awt.Font;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Outlines of single glyphs that one drawing context used recently (plan item P67-03-c). A text that changes in every frame, such
 * as a counter, is laid out again, but most of its glyphs stand at the same places. Java 6 needs about 7 µs for each glyph outline. The
 * outlines are kept with the exact position of the glyph, so the joined outline has the same coordinates as the outline
 * that Java makes for the whole glyph vector.
 * <p>
 * 그리기 컨텍스트 하나가 최근에 쓴 글리프별 윤곽(계획 항목 P67-03-c). 점수처럼 프레임마다 바뀌는 텍스트는 다시 배치하지만 글리프 대부분은 같은
 * 자리에 있다. Java 6 은 글리프 윤곽 하나에 약 7 µs 를 쓴다. 글리프의 정확한 위치와 함께 보관하므로, 이어 붙인 윤곽은 Java 가 글리프 벡터 전체에
 * 대해 만드는 윤곽과 좌표가 같다.
 */
final class GlyphShapes {

    /**
     * Largest number of kept outlines.
     * <p>
     * 보관하는 윤곽의 최대 수.
     */
    static final int MAX_GLYPHS = 512;

    /**
     * A glyph of a font at a position.
     * <p>
     * 어떤 위치에 있는 글꼴의 글리프.
     */
    private static final class Key {

        /**
         * The font object. / 글꼴 객체.
         */
        private final Font font;

        /**
         * The glyph code. / 글리프 코드.
         */
        private final int glyph;

        /**
         * The bits of the horizontal position. / 가로 위치의 비트.
         */
        private final long x;

        /**
         * The bits of the vertical position. / 세로 위치의 비트.
         */
        private final long y;

        /**
         * Creates a key.
         * <p>
         * 키를 만든다.
         *
         * @param font  the font / 글꼴
         * @param glyph the glyph code / 글리프 코드
         * @param p     the position / 위치
         */
        Key(Font font, int glyph, Point2D p) {
            this.font = font;
            this.glyph = glyph;
            this.x = Double.doubleToLongBits(p.getX());
            this.y = Double.doubleToLongBits(p.getY());
        }

        /**
         * Compares two keys.
         * <p>
         * 두 키를 비교한다.
         *
         * @param other the other object / 다른 객체
         * @return true if they are equal / 같으면 true
         */
        public boolean equals(Object other) {
            if (!(other instanceof Key)) {
                return false;
            }
            Key k = (Key) other;
            return font == k.font && glyph == k.glyph && x == k.x && y == k.y;
        }

        /**
         * Returns the hash code.
         * <p>
         * 해시 값을 반환한다.
         *
         * @return the hash code / 해시 값
         */
        public int hashCode() {
            return ((System.identityHashCode(font) * 31 + glyph) * 31 + (int) (x ^ (x >>> 32))) * 31 + (int) (y ^ (y >>> 32));
        }
    }

    /**
     * The outlines, the least recently used one first.
     * <p>
     * 윤곽. 가장 오래전에 쓴 것이 앞에 온다.
     */
    private final Map<Key, Shape> shapes = new LinkedHashMap<Key, Shape>(64, 0.75f, true);

    /**
     * Creates an empty cache.
     * <p>
     * 빈 캐시를 만든다.
     */
    GlyphShapes() {
    }

    /**
     * Returns the outline of a glyph vector whose glyphs have no transforms of their own, like {@link GlyphVector#getOutline()}.
     * <p>
     * 글리프마다의 변환이 없는 글리프 벡터의 윤곽을 {@link GlyphVector#getOutline()} 처럼 반환한다.
     *
     * @param font the font that made the vector / 벡터를 만든 글꼴
     * @param gv   the glyph vector / 글리프 벡터
     * @return the outline / 윤곽
     */
    Shape outline(Font font, GlyphVector gv) {
        GeneralPath all = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        int count = gv.getNumGlyphs();
        // 글리프마다 보관한 윤곽을 순서대로 이어 붙인다.
        for (int i = 0; i < count; i++) {
            Key key = new Key(font, gv.getGlyphCode(i), gv.getGlyphPosition(i));
            Shape shape = shapes.get(key);
            if (shape == null) {
                shape = gv.getGlyphOutline(i);
                shapes.put(key, shape);
                // 한도를 넘으면 가장 오래전에 쓴 윤곽을 버린다.
                if (shapes.size() > MAX_GLYPHS) {
                    Iterator<Key> oldest = shapes.keySet().iterator();
                    oldest.next();
                    oldest.remove();
                }
            }
            all.append(shape.getPathIterator(null), false);
        }
        return all;
    }

    /**
     * Returns the number of kept outlines.
     * <p>
     * 보관한 윤곽의 수를 반환한다.
     *
     * @return the number / 수
     */
    int size() {
        return shapes.size();
    }
}
